#!/usr/bin/env bash
# Run once, locally, using the repository owner's already authenticated gh.
set -euo pipefail
set +x
umask 077
repo=sargteapot/Fw-hubapp
keydir="$HOME/fw-hub-catalogue-signing"
for tool in gh openssl base64; do command -v "$tool" >/dev/null || { echo "Missing $tool; install it before retrying."; exit 1; }; done
gh auth status >/dev/null 2>&1 || { echo "Existing GitHub CLI login required."; exit 1; }
remote=$(gh api "repos/$repo/git/trees/main?recursive=1" --jq 'if .truncated then error("Truncated tree") else .tree[] | select(.path=="catalogue/public-key.der.b64") | .sha end')
if [ -n "$remote" ]; then echo "Catalogue public key already exists. Refusing to replace it."; exit 1; fi
secrets=$(gh api "repos/$repo/actions/secrets" --paginate --jq '.secrets[].name')
if printf '%s\n' "$secrets" | grep -Fxq FW_CATALOGUE_SIGNING_KEY; then
  echo "Catalogue secret already exists. Refusing to replace it. Recover the matching public key from the original local key directory."; exit 1
fi
mkdir -p "$keydir"
chmod 700 "$keydir"
key="$keydir/catalogue-signing.pem"
if [ -e "$key" ]; then
  echo "Reusing the existing local catalogue key."
  test -f "$key" && test ! -L "$key"
else
  (set -C; openssl genpkey -algorithm EC -pkeyopt ec_paramgen_curve:P-256 > "$key")
fi
chmod 600 "$key"
openssl pkey -in "$key" -check -noout >/dev/null
openssl pkey -in "$key" -pubout -outform DER | base64 | tr -d '\n' > "$keydir/public-key.der.b64"
printf '\n' >> "$keydir/public-key.der.b64"
# Secret is transmitted by the authenticated CLI, never printed or committed.
gh secret set FW_CATALOGUE_SIGNING_KEY --repo "$repo" < "$key"
encoded=$(base64 < "$keydir/public-key.der.b64" | tr -d '\n')
gh api --method PUT "repos/$repo/contents/catalogue/public-key.der.b64" \
  -f message="Activate dedicated live catalogue signing public key" -f branch=main -f content="$encoded" --jq '.commit.sha'
echo "Catalogue public key committed; signed publication workflow triggered."
echo "Keep the private key in $keydir backed up securely, separate from APK signing."
echo "No private key was committed. The developer must verify the first publication before releasing the enabled Hub."
