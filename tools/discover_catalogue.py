#!/usr/bin/env python3
"""Discover explicitly opted-in public apps and verify actual signed APKs."""
import argparse, base64, hashlib, json, pathlib, re, subprocess, tempfile, time
import urllib.error, urllib.parse
from verify_catalogue import ROOT, MAX, HOSTS, HEX, PART, request, parse_apk, verify

OWNER="sargteapot"
API="https://api.github.com"
PKG=re.compile(r"nz\.co\.fordwalls(?:\.[A-Za-z][A-Za-z0-9_]*)+")
ID=re.compile(r"[a-z0-9-]{1,50}")
ICON=re.compile(r"[A-Za-z0-9_-]+(?:/[A-Za-z0-9_-]+)*\.(?:png|webp|svg)")
FORBIDDEN={"transport","fw-driver","fw-dispatch","fw-apps","fw-hub","fw-hubapp","fw-downloadable"}
HUB_PIN="ecced7c2f0a95939ebb919cd87403dafed2fed91d59f3cf179f0acc9a174e8c2"

def api(path,max_bytes=4*1024*1024):
    with request(API+path,{"api.github.com"}) as r:
        data=r.read(max_bytes+1)
    if len(data)>max_bytes: raise ValueError("oversized API response")
    return json.loads(data)

def marker(repo):
    try: doc=api(f"/repos/{OWNER}/{repo}/contents/fw-app.json",65536)
    except urllib.error.HTTPError as e:
        if e.code==404:return None
        raise
    if doc.get("encoding")!="base64" or doc.get("size",0)>12000:return None
    return json.loads(base64.b64decode(doc["content"]))

def categories(value):
    if not isinstance(value,list) or len(value)>12:return ["other"]
    result=list(dict.fromkeys(t for t in value if isinstance(t,str) and re.fullmatch(r"[a-z][a-z0-9-]{0,29}",t) and t!="all"))
    return result or ["other"]

def validate_marker(m,repo):
    if not isinstance(m,dict) or m.get("schema")!=1 or m.get("publish") is not True:return None
    if repo.lower() in FORBIDDEN or not repo.lower().startswith("fw-"):return None
    if m.get("status") not in ("public","experimental"):return None
    if not ID.fullmatch(m.get("id","")) or not PKG.fullmatch(m.get("packageName","")) or not HEX.fullmatch(m.get("certificateSha256","")):return None
    if m["id"] in ("hub","driver") or m["packageName"] in ("nz.co.fordwalls.hub","nz.co.fordwalls.transportercam"):return None
    if not isinstance(m.get("name"),str) or not m["name"].startswith("FW ") or not 3<len(m["name"])<=100:return None
    if not isinstance(m.get("description"),str) or not 0<len(m["description"])<=1000:return None
    icon=m.get("iconPath","")
    if not isinstance(icon,str) or not ICON.fullmatch(icon):return None
    return dict({k:m[k] for k in ("id","name","packageName","status","description","certificateSha256","iconPath")},categories=categories(m.get("categories")))

def verified_release(repo,app,pin,r,asset,tools,folder,baseline=None):
    tag=r.get("tag_name","");name=asset.get("name","")
    if not PART.fullmatch(tag) or not PART.fullmatch(name) or not name.endswith(".apk") or re.search("debug|unsigned|unaligned",name,re.I):return None
    if asset.get("state")!="uploaded":return None
    url=f"https://github.com/{OWNER}/{repo}/releases/download/{tag}/{name}"
    size=asset.get("size",0)
    if asset.get("browser_download_url")!=url or not isinstance(size,int) or not 0<size<=MAX:return None
    file=folder/"candidate.apk"
    try:
        digest=hashlib.sha256();count=0
        with request(url,HOSTS) as response,file.open("wb") as out:
            while block:=response.read(65536):
                count+=len(block)
                if count>size:raise ValueError("oversized APK")
                digest.update(block);out.write(block)
        h=digest.hexdigest()
        if count!=size or (asset.get("digest") and asset["digest"]!="sha256:"+h):raise ValueError("APK digest/size mismatch")
        cert=subprocess.check_output([str(tools/"apksigner"),"verify","--verbose","--print-certs",str(file)],text=True)
        badging=subprocess.check_output([str(tools/"aapt"),"dump","badging",str(file)],text=True)
        match=re.search(r"^package: name='([^']+)' versionCode='(\d+)' versionName='([^']*)'",badging,re.M)
        if not match:raise ValueError("missing APK identity")
        code=int(match[2]);version=match[3]
        if repo.lower()=="fw-downloadable":
            channel,prefix=shared_channel(app,baseline)
            if tag!=channel+"-v"+version or name!=f"{prefix}-{code}.apk":raise ValueError("Shared release channel mismatch")
        if not 0<code<2**31 or not 0<len(version)<=100:raise ValueError("invalid version")
        expected={"versionCode":code,"versionName":version,"certificateSha256":pin}
        minimum=parse_apk(badging,cert,expected,app["packageName"])
        return dict(expected,apkUrl=url,sha256=h,sizeBytes=size,minSdk=minimum,notes=(r.get("body") or "")[:3000],prerelease=r.get("prerelease") is not False)
    finally:
        file.unlink(missing_ok=True)

def keep_channels(releases):
    ordered=sorted(releases,key=lambda r:r["versionCode"],reverse=True)
    selected=ordered[:3]
    stable=next((r for r in ordered if r.get("prerelease") is False and re.fullmatch(r"[0-9]+(?:\.[0-9]+){1,3}",r["versionName"])),None)
    if stable and stable not in selected:selected.append(stable)
    return selected

def shared_channel(app,baseline):
    # Only explicit, independently verified registry baselines authorize shared assets.
    if not baseline or baseline.get("repo")!="Fw-downloadable" or baseline.get("id")!=app.get("id"):raise ValueError("Unregistered shared channel")
    channel=app["id"]
    if not re.fullmatch(r"[a-z0-9][a-z0-9-]{0,49}",channel) or channel in ("collections","driver","dispatch","vault","hub"):raise ValueError("Restricted shared channel")
    if not PKG.fullmatch(app.get("packageName","")) or app.get("status") not in ("public","experimental"):raise ValueError("Invalid shared app")
    code=baseline["versionCode"];version=baseline["versionName"]
    m=re.fullmatch(r"(FW-[A-Za-z0-9-]+)-([1-9][0-9]{0,8})\.apk",baseline["asset"])
    if not m or int(m[2])!=code or baseline["tag"]!=channel+"-v"+version:raise ValueError("Invalid shared baseline")
    return channel,m[1]

def eligible_assets(repo,app,release,baseline=None):
    assets=[a for a in release.get("assets",[]) if a.get("name","").endswith(".apk") and not re.search("debug|unsigned|unaligned",a["name"],re.I)]
    if repo.lower()!="fw-downloadable":return assets
    try:channel,prefix=shared_channel(app,baseline)
    except ValueError:return []
    if not re.fullmatch(re.escape(channel)+r"-v[0-9]+(?:\.[0-9]+){1,3}(?:-[A-Za-z0-9.-]+)?",release.get("tag_name","")):return []
    return [a for a in assets if re.fullmatch(re.escape(prefix)+r"-[1-9][0-9]{0,8}\.apk",a["name"])]

def scan(repo,app,pin,tools,folder,baseline=None):
    if repo.lower()=="fw-downloadable":
        shared_channel(app,baseline)
        releases=[]
        for page in range(1,6):
            rows=api(f"/repos/{OWNER}/{repo}/releases?per_page=100&page={page}")
            releases.extend(r for r in rows if eligible_assets(repo,app,r,baseline))
            if len(rows)<100 or len(releases)>=12:break
        releases=releases[:12]
    else:releases=api(f"/repos/{OWNER}/{repo}/releases?per_page=12")
    verified={}
    if baseline and "tag" in baseline:
        exact=verify(baseline,app,OWNER,tools,folder)
        verified[exact["versionCode"]]=exact
    for r in releases:
        if r.get("draft"):continue
        choices=eligible_assets(repo,app,r,baseline)
        if len(choices)>8:raise ValueError("too many candidate APKs")
        for asset in choices:
            try:
                result=verified_release(repo,app,pin,r,asset,tools,folder,baseline)
            except (ValueError,subprocess.CalledProcessError,urllib.error.HTTPError) as e:
                print("Rejected candidate",repo,r.get("tag_name"),asset.get("name"),type(e).__name__,flush=True);continue
            if result:
                code=result["versionCode"]
                if code in verified and verified[code]["sha256"]!=result["sha256"]:raise ValueError("conflicting signed APK version")
                verified[code]=result
    return keep_channels(verified.values())

def public_repos():
    found=[]
    for page in range(1,11):
        rows=api(f"/users/{OWNER}/repos?type=owner&per_page=100&page={page}")
        for row in rows:
            if row.get("private") is False and row.get("fork") is False and not row.get("archived") and row.get("owner",{}).get("login","").lower()==OWNER and row.get("name","").lower().startswith("fw-") and row["name"].lower() not in FORBIDDEN:found.append(row)
        if len(rows)<100:return found
    raise ValueError("repository discovery pagination limit exceeded")

def main():
    p=argparse.ArgumentParser();p.add_argument("--build-tools",type=pathlib.Path,required=True);p.add_argument("--output",type=pathlib.Path,required=True);args=p.parse_args()
    seed=json.loads((ROOT/"app/src/main/assets/catalogue.json").read_text())
    reg=json.loads((ROOT/"catalogue/registry.json").read_text())
    if reg["owner"]!=OWNER:raise ValueError("owner mismatch")
    apps={a["id"]:a for a in seed["apps"]}
    overrides=json.loads((ROOT/"catalogue/discovered-categories.json").read_text())
    for app in apps.values():app["categories"]=categories(app.get("categories"))
    existing={r["id"]:r for r in reg["apps"]}
    existing["hub"]={"id":"hub","repo":"Fw-hubapp","certificateSha256":HUB_PIN,"versionCode":1}
    apps["hub"]["iconUrl"]="https://raw.githubusercontent.com/sargteapot/Fw-hubapp/477c8e22388803f4ea47001782a5f08c6fc066e9/app/src/main/assets/icons/hub.webp"
    with tempfile.TemporaryDirectory() as tmp:
        folder=pathlib.Path(tmp)
        for id,row in existing.items():
            app=apps[id];result=scan(row["repo"],app,row["certificateSha256"],args.build_tools,folder,row)
            if not result or result[0]["versionCode"]<row["versionCode"]:raise ValueError("Known app lacks its verified baseline: "+id)
            app["releases"]=result;print("Verified existing",id,result[0]["versionName"],flush=True)
        known={r["repo"].lower() for r in existing.values()}
        # Speedometer can be enabled by adding a verified marker with its existing identity.
        for row in public_repos():
            repo=row["name"]
            if repo.lower() in known:continue
            m=validate_marker(marker(repo),repo)
            if m is None:continue
            id=m["id"];prior=apps.get(id)
            if prior and (id!="speedometer" or prior["packageName"]!=m["packageName"] or repo.lower()!="fw-speedometer"):raise ValueError("duplicate app ID")
            if any(a["packageName"]==m["packageName"] and a["id"]!=id for a in apps.values()):raise ValueError("duplicate package")
            branch=urllib.parse.quote(row["default_branch"],safe="")
            revision=api(f"/repos/{OWNER}/{repo}/commits/{branch}",2*1024*1024)["sha"]
            if not re.fullmatch("[a-f0-9]{40}",revision):raise ValueError("invalid icon revision")
            icon=api(f"/repos/{OWNER}/{repo}/contents/{m['iconPath']}?ref={revision}",2*1024*1024)
            if icon.get("type")!="file" or not 0<icon.get("size",0)<=1024*1024:raise ValueError("invalid icon")
            app={k:m[k] for k in ("id","name","packageName","status","description")}
            app["categories"]=categories(overrides.get(id,m.get("categories")))
            app["iconUrl"]=f"https://raw.githubusercontent.com/{OWNER}/{repo}/{revision}/{m['iconPath']}"
            app["releases"]=scan(repo,app,m["certificateSha256"],args.build_tools,folder)
            if app["releases"]:apps[id]=app;print("Discovered",id,flush=True)
    now=int(time.time());seed.update(sequence=now,expiresAt=now+7*86400,apps=[apps["hub"]]+[a for id,a in apps.items() if id!="hub"])
    args.output.parent.mkdir(parents=True,exist_ok=True);args.output.write_text(json.dumps(seed,ensure_ascii=False,separators=(",",":"))+"\n",encoding="utf-8")
    print("Verified live catalogue payload, not yet signed",flush=True)
if __name__=="__main__":main()
