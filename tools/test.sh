#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
javac -d "$tmp" app/src/main/java/nz/co/fordwalls/hub/Trust.java tests/TrustTest.java app/src/main/java/nz/co/fordwalls/hub/FeedbackReport.java tests/FeedbackReportTest.java app/src/main/java/nz/co/fordwalls/hub/ReleaseChannel.java tests/ReleaseChannelTest.java app/src/main/java/nz/co/fordwalls/hub/UpdatePolicy.java tests/UpdatePolicyTest.java app/src/main/java/nz/co/fordwalls/hub/CatalogueTimes.java tests/CatalogueTimesTest.java app/src/main/java/nz/co/fordwalls/hub/AppSearch.java tests/AppSearchTest.java
java -cp "$tmp" nz.co.fordwalls.hub.TrustTest
java -cp "$tmp" nz.co.fordwalls.hub.FeedbackReportTest
java -cp "$tmp" nz.co.fordwalls.hub.ReleaseChannelTest
java -cp "$tmp" nz.co.fordwalls.hub.UpdatePolicyTest
java -cp "$tmp" nz.co.fordwalls.hub.CatalogueTimesTest
java -cp "$tmp" nz.co.fordwalls.hub.AppSearchTest
python3 - <<'PY'
import json
p=json.load(open('app/src/main/assets/catalogue.json'))
assert p['schema']==1 and p['sequence']==0 and p['expiresAt']==0
assert len({a['id'] for a in p['apps']})==len(p['apps'])
assert len({a['packageName'] for a in p['apps']})==len(p['apps'])
assert all(not a['releases'] for a in p['apps'])
print('Offline seed checks passed; all releases disabled.')
PY
