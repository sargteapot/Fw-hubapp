#!/usr/bin/env python3
"""Sign verified payload with a dedicated P-256 key; enforce trust continuity."""
import argparse,base64,json,pathlib,subprocess,tempfile,time

def run(*args):
    return subprocess.check_output(args,stderr=subprocess.PIPE)
def main():
    p=argparse.ArgumentParser()
    for name in ("payload","public-key","private-key","output","previous"):p.add_argument("--"+name,type=pathlib.Path,required=name!="previous")
    a=p.parse_args();raw=a.payload.read_bytes();new=json.loads(raw)
    if new["sequence"]>int(time.time())+60 or new["expiresAt"]!=new["sequence"]+7*86400:raise ValueError("invalid times")
    if len(raw)>700000:raise ValueError("catalogue too large")
    pin=base64.b64decode(a.public_key.read_text().strip(),validate=True)
    actual=run("openssl","pkey","-in",str(a.private_key),"-pubout","-outform","DER")
    if pin!=actual:raise ValueError("catalogue key mismatch")
    with tempfile.TemporaryDirectory() as d:
        folder=pathlib.Path(d);pub=folder/"pub.der";pub.write_bytes(pin)
        def verify(envelope):
            body=base64.b64decode(envelope["payload"],validate=True);sig=base64.b64decode(envelope["signature"],validate=True)
            payload=folder/"payload";proof=folder/"sig";payload.write_bytes(body);proof.write_bytes(sig)
            run("openssl","dgst","-sha256","-verify",str(pub),"-keyform","DER","-signature",str(proof),str(payload))
            return json.loads(body)
        if a.previous and a.previous.exists():
            old=verify(json.loads(a.previous.read_text()))
            if new["sequence"]<=old["sequence"]:raise ValueError("sequence must increase")
            former={x["packageName"]:x for x in old["apps"]}
            for app in new["apps"]:
                prior=former.get(app["packageName"])
                if not prior or not prior["releases"] or not app["releases"]:continue
                previous=prior["releases"][0];current=app["releases"][0]
                if current["certificateSha256"]!=previous["certificateSha256"]:raise ValueError("signer changed: "+app["id"])
                if current["versionCode"]<previous["versionCode"]:raise ValueError("version rollback: "+app["id"])
                if current["versionCode"]==previous["versionCode"] and current["sha256"]!=previous["sha256"]:raise ValueError("version equivocation: "+app["id"])
        signature=run("openssl","dgst","-sha256","-sign",str(a.private_key),str(a.payload))
        envelope={"payload":base64.b64encode(raw).decode(),"signature":base64.b64encode(signature).decode()}
        verify(envelope)
        a.output.parent.mkdir(parents=True,exist_ok=True);a.output.write_text(json.dumps(envelope,separators=(",",":"))+"\n")
    print("Catalogue signature and continuity verified")
if __name__=="__main__":main()
