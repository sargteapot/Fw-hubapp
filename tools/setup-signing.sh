#!/usr/bin/env bash
# One-time owner-controlled signing setup for the new FW Hub Android identity.
# Does not overwrite an existing signing configuration. No private key is printed.
set -euo pipefail
set +x
umask 077
repo='sargteapot/Fw-hubapp'
alias_name='fwhub'
dir="$HOME/fw-hub-signing"
stop(){ printf '\nSTOP: %s\n' "$*" >&2; exit 1; }
for cmd in gh keytool openssl gpg tar base64 sha256sum cmp; do
  command -v "$cmd" >/dev/null || stop "Missing $cmd; install it in Termux first."
done
[[ -d "$HOME/storage/downloads" && -w "$HOME/storage/downloads" ]] || stop 'Run termux-setup-storage, allow storage access, then retry.'
gh auth status >/dev/null 2>&1 || stop 'GitHub CLI is not logged in. Use gh auth login.'
[[ "$(gh repo view "$repo" --json viewerPermission --jq .viewerPermission)" == ADMIN ]] || stop 'Repository admin access is required.'
secrets=$(gh secret list --app actions --repo "$repo")
variables=$(gh variable list --repo "$repo")
if grep -Eq '^FW_SIGNING_' <<<"$secrets" || grep -Eq '^FW_HUB_CERT_SHA256[[:space:]]' <<<"$variables"; then
  stop 'Signing configuration already exists. Recover and verify the original identity; do not overwrite it.'
fi
envs=$(gh api "repos/$repo/environments" --jq '.environments[].name')
if grep -Fxq signing <<<"$envs"; then
  envsecrets=$(gh secret list --env signing --repo "$repo")
  envvars=$(gh variable list --env signing --repo "$repo")
  if grep -Eq '^FW_SIGNING_' <<<"$envsecrets" || grep -Eq '^FW_HUB_CERT_SHA256[[:space:]]' <<<"$envvars"; then
    stop 'Signing environment already contains a signing configuration. Recover it first.'
  fi
fi
[[ -z "$(gh release list --repo "$repo" --limit 1)" ]] || stop 'Existing release found. Recover its original key first.'
mkdir -p "$dir"; chmod 700 "$dir"
key="$dir/fw-hub.p12"; pw="$dir/password.txt"
if [[ -e "$key" || -e "$pw" ]]; then
  [[ -f "$key" && -f "$pw" ]] || stop 'Partial local key material; do not regenerate it.'
  echo 'Reusing the existing local FW Hub key after validation.'
else
  openssl rand -hex 32 > "$pw"
  keytool -genkeypair -keystore "$key" -storetype PKCS12 -alias "$alias_name" -keyalg RSA -keysize 4096 -validity 36500 -dname 'CN=FW Hub,O=Ford Walls,C=NZ' -storepass:file "$pw" -keypass:file "$pw"
fi
chmod 600 "$key" "$pw"
fingerprint=$(keytool -exportcert -keystore "$key" -storetype PKCS12 -alias "$alias_name" -storepass:file "$pw" | sha256sum | cut -d ' ' -f 1)
[[ "$fingerprint" =~ ^[a-f0-9]{64}$ ]] || stop 'Cannot verify public certificate fingerprint.'
printf '\nPublic certificate SHA-256: %s\n' "$fingerprint"
# Separate recovery passphrase; never written into the archive or terminal history.
read -r -s -p 'Enter a strong recovery passphrase (save it in your password manager): ' recovery; printf '\n'
read -r -s -p 'Repeat the recovery passphrase: ' again; printf '\n'
[[ "$recovery" == "$again" && ${#recovery} -ge 12 ]] || stop 'Passphrases differ or are too short; rerun to reuse the same local key.'
unset again
archive="$HOME/storage/downloads/FW-Hub-signing-recovery-$(date +%Y%m%d-%H%M%S).tar.gpg"
[[ ! -e "$archive" ]] || stop 'Recovery archive already exists.'
checkdir=$(mktemp -d "$dir/verify.XXXXXX")
trap 'rm -rf -- "$checkdir"; unset recovery' EXIT
tar -C "$dir" -cf - fw-hub.p12 password.txt | gpg --batch --pinentry-mode loopback --passphrase-fd 3 --symmetric --cipher-algo AES256 --output "$archive" 3< <(printf '%s\n' "$recovery")
gpg --batch --pinentry-mode loopback --passphrase-fd 3 --decrypt "$archive" 3< <(printf '%s\n' "$recovery") | tar -xf - -C "$checkdir"
cmp "$key" "$checkdir/fw-hub.p12"; cmp "$pw" "$checkdir/password.txt"
rm -rf -- "$checkdir"; unset recovery
printf '\nEncrypted recovery archive verified locally:\n%s\n' "$archive"
sha256sum "$archive"
printf '\nUpload this encrypted archive to your private Google Drive signing recovery folder.\nKeep its passphrase separately in your password manager. Confirm the uploaded archive can be downloaded.\n'
read -r -p 'Type BACKEDUP only after the off-device backup is confirmed: ' confirmed
[[ "$confirmed" == BACKEDUP ]] || stop 'Backup not confirmed. Key retained locally; no GitHub signing settings were changed.'
# Recheck just before uploading. Never replace established secret names.
secrets=$(gh secret list --app actions --repo "$repo")
variables=$(gh variable list --repo "$repo")
if grep -Eq '^FW_SIGNING_' <<<"$secrets" || grep -Eq '^FW_HUB_CERT_SHA256[[:space:]]' <<<"$variables"; then stop 'Signing settings changed during setup; investigate first.'; fi
[[ -z "$(gh release list --repo "$repo" --limit 1)" ]] || stop 'Release appeared during setup; investigate first.'
base64 -w0 "$key" | gh secret set FW_SIGNING_KEYSTORE_BASE64 --app actions --repo "$repo"
tr -d '\r\n' < "$pw" | gh secret set FW_SIGNING_STORE_PASSWORD --app actions --repo "$repo"
tr -d '\r\n' < "$pw" | gh secret set FW_SIGNING_KEY_PASSWORD --app actions --repo "$repo"
printf '%s' "$alias_name" | gh secret set FW_SIGNING_KEY_ALIAS --app actions --repo "$repo"
gh variable set FW_HUB_CERT_SHA256 --body "$fingerprint" --repo "$repo"
# User requested a signed public alpha; no changes to the existing websites or apps.
gh workflow run signed-candidate.yml --repo "$repo" --ref main -f publish=true
printf '\nSigned alpha workflow requested. GitHub will only publish if signing and verification pass.\nhttps://github.com/%s/actions\n' "$repo"
