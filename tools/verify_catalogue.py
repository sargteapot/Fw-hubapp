#!/usr/bin/env python3
"""Read-only staging verifier; never publishes, and never needs a private repo token."""
import argparse
import hashlib
import json
import os
import pathlib
import re
import subprocess
import tempfile
import time
import urllib.parse
import urllib.request
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
MAX = 250 * 1024 * 1024
HOSTS = {"github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com"}
HEX = re.compile(r"[a-f0-9]{64}")
PART = re.compile(r"[A-Za-z0-9._-]+")

def allowed(url, hosts):
    u = urllib.parse.urlsplit(url)
    return (u.scheme == "https" and u.hostname in hosts and u.port in (None, 443)
            and u.username is None and u.password is None and not u.fragment)

class GuardedRedirect(urllib.request.HTTPRedirectHandler):
    def __init__(self, hosts):
        self.hosts = hosts
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        if "api.github.com" in self.hosts or not allowed(newurl, self.hosts):
            raise ValueError("untrusted redirect")
        return super().redirect_request(req, fp, code, msg, headers, newurl)

def request(url, hosts):
    if not allowed(url, hosts):
        raise ValueError("untrusted URL")
    api = hosts == {"api.github.com"}
    headers = {"User-Agent":"FW-Hub-catalogue-verifier/1",
               "Accept":"application/vnd.github+json" if api else "application/octet-stream"}
    # Read-only Actions token is only used for API metadata; never sent to APK hosts.
    if api and os.environ.get("FW_CATALOGUE_API_TOKEN"):
        headers["Authorization"] = "Bearer " + os.environ["FW_CATALOGUE_API_TOKEN"]
    return urllib.request.build_opener(GuardedRedirect(hosts)).open(
        urllib.request.Request(url, headers=headers), timeout=45)

def parse_apk(badging, certs, expected, package):
    match = re.search(r"^package: name='([^']+)' versionCode='(\d+)' versionName='([^']*)'", badging, re.M)
    if not match or match.groups() != (package, str(expected["versionCode"]), expected["versionName"]):
        raise ValueError("APK package/version mismatch")
    if re.search(r"^application-debuggable", badging, re.M):
        raise ValueError("debuggable APK")
    pins = re.findall(r"^Signer #\d+ certificate SHA-256 digest:\s*([a-fA-F0-9]{64})\s*$", certs, re.M)
    if len(pins) != 1 or pins[0].lower() != expected["certificateSha256"]:
        raise ValueError("APK signing identity mismatch")
    sdk = re.search(r"^sdkVersion:'(\d+)'", badging, re.M)
    return int(sdk[1]) if sdk else 1

def verify(row, app, owner, tools, tmp, icon_dir=None):
    if any(not PART.fullmatch(row[k]) for k in ("repo", "tag", "asset")) or not HEX.fullmatch(row["certificateSha256"]):
        raise ValueError("invalid registry")
    if not row["asset"].endswith(".apk") or re.search("debug|unsigned|unaligned", row["asset"], re.I):
        raise ValueError("ineligible asset")
    if app["status"] not in ("public", "experimental"):
        raise ValueError("not approved for public listing")
    api = f"https://api.github.com/repos/{owner}/{row['repo']}/releases/tags/{row['tag']}"
    with request(api, {"api.github.com"}) as response:
        raw = response.read(2 * 1024 * 1024 + 1)
    if len(raw) > 2 * 1024 * 1024:
        raise ValueError("release metadata too large")
    release = json.loads(raw)
    if release.get("draft") or release.get("tag_name") != row["tag"]:
        raise ValueError("release channel mismatch")
    assets = [a for a in release["assets"] if a["name"] == row["asset"] and a.get("state") == "uploaded"]
    if len(assets) != 1:
        raise ValueError("missing or ambiguous exact APK")
    asset = assets[0]
    url = f"https://github.com/{owner}/{row['repo']}/releases/download/{row['tag']}/{row['asset']}"
    if asset["browser_download_url"] != url or not 0 < asset["size"] <= MAX:
        raise ValueError("unexpected asset URL/size")
    apk = tmp / (row["id"] + ".apk")
    digest = hashlib.sha256()
    count = 0
    with request(url, HOSTS) as response, apk.open("wb") as output:
        while block := response.read(65536):
            count += len(block)
            if count > asset["size"]:
                raise ValueError("oversize download")
            digest.update(block)
            output.write(block)
    hashval = digest.hexdigest()
    if count != asset["size"]:
        raise ValueError("truncated download")
    if asset.get("digest") and asset["digest"] != "sha256:" + hashval:
        raise ValueError("GitHub digest mismatch")
    certs = subprocess.check_output([str(tools/"apksigner"), "verify", "--verbose", "--print-certs", str(apk)], text=True)
    badging = subprocess.check_output([str(tools/"aapt"), "dump", "badging", str(apk)], text=True)
    minimum = parse_apk(badging, certs, row, app["packageName"])
    if row["id"] == "fleet" and icon_dir is not None:
        # Official artwork from the independently verified signed APK, not private source.
        with zipfile.ZipFile(apk) as archive:
            candidates = [i for i in archive.infolist() if re.fullmatch(r"res/drawable-nodpi(?:-v[0-9]+)?/fw_fleet\.png", i.filename)]
            if len(candidates)==1 and 0<candidates[0].file_size<=3*1024*1024:
                icon=archive.read(candidates[0])
                if icon.startswith(b"\x89PNG\r\n\x1a\n"):
                    icon_dir.mkdir(parents=True,exist_ok=True)
                    (icon_dir/"fleet.png").write_bytes(icon)
    apk.unlink()
    return {"versionCode":row["versionCode"],"versionName":row["versionName"],"apkUrl":url,
            "sha256":hashval,"certificateSha256":row["certificateSha256"],"sizeBytes":count,
            "minSdk":minimum,"notes":(release.get("body") or "")[:3000],"prerelease":release.get("prerelease") is not False}

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--build-tools", type=pathlib.Path, required=True)
    parser.add_argument("--output", type=pathlib.Path, required=True)
    parser.add_argument("--icon-dir", type=pathlib.Path)
    args = parser.parse_args()
    seed = json.loads((ROOT/"app/src/main/assets/catalogue.json").read_text())
    reg = json.loads((ROOT/"catalogue/registry.json").read_text())
    if reg["owner"] != "sargteapot":
        raise ValueError("unknown owner")
    apps = {a["id"]: a for a in seed["apps"]}
    seen = set()
    with tempfile.TemporaryDirectory() as folder:
        for row in reg["apps"]:
            if row["id"] in seen or row["id"] not in apps:
                raise ValueError("duplicate or unknown registry ID")
            seen.add(row["id"])
            app = apps[row["id"]]
            app["releases"] = [verify(row, app, reg["owner"], args.build_tools, pathlib.Path(folder), args.icon_dir)]
            print("Verified", app["name"], row["versionName"], flush=True)
    # Sequence must be monotonic on promotion; staging is deliberately not actionable.
    seed["sequence"] = int(time.time())
    seed["expiresAt"] = seed["sequence"] + 7 * 86400
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(seed, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("Unsigned staging payload only. No publishing or signing performed.")

if __name__ == "__main__":
    main()
