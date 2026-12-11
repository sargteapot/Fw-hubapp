#!/usr/bin/env python3
"""Read-only audit of the exact published Hub APK, not a rebuilt substitute."""
import argparse, hashlib, pathlib, re, subprocess, tempfile, zipfile
from verify_catalogue import verify
def main():
    p=argparse.ArgumentParser()
    p.add_argument("--build-tools",type=pathlib.Path,required=True)
    p.add_argument("--tag",default="v0.5.0-alpha")
    p.add_argument("--code",type=int,default=13)
    a=p.parse_args()
    if not re.fullmatch(r"v[0-9]+\.[0-9]+\.[0-9]+-alpha(?:\.[0-9]+)?",a.tag):raise ValueError("invalid tag")
    row=dict(id="hub",repo="Fw-hubapp",tag=a.tag,asset=f"FW-Hub-{a.code}.apk",versionCode=a.code,versionName=a.tag[1:],certificateSha256="ecced7c2f0a95939ebb919cd87403dafed2fed91d59f3cf179f0acc9a174e8c2")
    app=dict(packageName="nz.co.fordwalls.hub",status="experimental")
    from verify_catalogue import request, HOSTS
    with tempfile.TemporaryDirectory() as temp:
        folder=pathlib.Path(temp)
        checked=verify(row,app,"sargteapot",a.build_tools,folder)
        apk=folder/"audit.apk"
        digest=hashlib.sha256()
        size=0
        with request(checked["apkUrl"],HOSTS) as r, apk.open("wb") as out:
            while block:=r.read(65536):
                size+=len(block)
                if size>checked["sizeBytes"]:raise ValueError("oversize")
                digest.update(block);out.write(block)
        if size!=checked["sizeBytes"] or digest.hexdigest()!=checked["sha256"]:raise ValueError("published asset changed")
        print("APK URL:",checked["apkUrl"])
        print("APK SHA256:",checked["sha256"])
        print("Size:",size)
        with zipfile.ZipFile(apk) as z:
            assert z.testzip() is None
            names=z.namelist()
            assert len(names)==len(set(names))
            assert all(not n.startswith("/") and ".." not in n.split("/") for n in names)
            print("APK ZIP integrity passed; native libraries:",[n for n in names if n.startswith("lib/")])
        def run(*args):return subprocess.check_output([str(a.build_tools/args[0]),*args[1:]],text=True)
        print(run("apksigner","verify","--verbose","--print-certs",str(apk)))
        print(run("zipalign","-c","-P","16","4",str(apk)))
        permissions=run("aapt","dump","permissions",str(apk))
        print(permissions)
        requested=set(re.findall(r"uses-permission[^:]*: name='([^']+)'",permissions))
        expected={"android.permission.INTERNET","android.permission.REQUEST_INSTALL_PACKAGES","nz.co.fordwalls.hub.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}
        if not {"android.permission.INTERNET","android.permission.REQUEST_INSTALL_PACKAGES"}<=requested or requested-expected:raise ValueError("Unexpected permission set: "+str(requested))
        badging=run("aapt","dump","badging",str(apk))
        print("\n".join(l for l in badging.splitlines() if l.startswith(("package:","sdkVersion:","targetSdkVersion:","application-debuggable"))))
        assert "targetSdkVersion:'36'" in badging
        print("Published APK identity, integrity, alignment and permission allowlist passed.")
        print("This is not a malware scan or Google classification decision.")
if __name__=="__main__":main()
