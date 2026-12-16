"""Check that the public channel actually returns the verified signed artifact."""
import json
import base64
import os
from pathlib import Path
import sys
import time
import urllib.request

URL = "https://raw.githubusercontent.com/sargteapot/Fw-hubapp/catalogue-live/catalogue-signed.json"

def readback(expected, fetch, pause):
    # sign_catalogue.py verified the pinned signature before committing the envelope.
    # Compare both encoded strings so a stale or altered public response cannot pass.
    if set(expected) != {"payload", "signature"}:
        raise ValueError("Unexpected signed catalogue format")
    data = json.loads(base64.b64decode(expected["payload"], validate=True))
    for wait in (0, 10, 30, 60, 90, 120):
        pause(wait)
        try:
            if fetch() == expected:
                return data
            print("Waiting for the public catalogue to catch up", flush=True)
        except (OSError, ValueError) as error:
            print("Read-back unavailable:", type(error).__name__, flush=True)
    raise RuntimeError("Published catalogue could not be confirmed at the public URL")

def fetch():
    request = urllib.request.Request(URL, headers={"Cache-Control":"no-cache"})
    with urllib.request.urlopen(request, timeout=15) as response:
        return json.loads(response.read(1024*1024 + 1))

if __name__ == "__main__":
    data = readback(json.loads(Path(sys.argv[1]).read_text()), fetch, time.sleep)
    if data["expiresAt"] <= time.time():
        raise ValueError("Expired public catalogue")
    lines = ["### Public catalogue confirmed", "", "Sequence " + str(data["sequence"]), ""]
    for app in data["apps"]:
        version = str(app["releases"][0]["versionCode"]) if app["releases"] else "no public APK"
        lines.append("- " + app["id"] + " · " + version)
    print("\n".join(lines))
    if "GITHUB_STEP_SUMMARY" in os.environ:
        with open(os.environ["GITHUB_STEP_SUMMARY"],"a") as report:
            print("\n".join(lines), file=report)
