# Live catalogue activation

Canonical endpoint: https://raw.githubusercontent.com/sargteapot/Fw-hubapp/catalogue-live/catalogue-signed.json

The publisher scans owner-controlled public repositories for explicit fw-app.json opt-in and verified releases. The public catalogue is signed using a dedicated P-256 key, separate from permanent Android signing. It publishes only a signed envelope on a separate branch, hourly and on explicit request. Consumer applications verify the pinned public SPKI key, expiry and monotonic sequence. The same envelope is intended for the website; website activation is gated on successful publication and signature verification. No private APKs or secrets are included.

First activation requires the owner to provision a dedicated catalogue signing secret (FW_CATALOGUE_SIGNING_KEY) and commit its corresponding public key to catalogue/public-key.der.b64. Do not commit the private key or rotate an existing key. A future signed Hub build embeds the public key. Routine new app registration does not require any additional secret provisioning for Hub.

Use NEW-APP.md for future Android app developers. New releases are discovered from the approved app identity, not filenames; version and certificate are verified from actual APK bytes. Speedometer remains non-actionable until its independent signer pin is confirmed. Driver remains restricted.

## One-time owner activation
Run `bash tools/setup-catalogue-signing.sh` from a trusted local environment with an existing authenticated GitHub CLI. The script creates a separate P-256 key locally, refuses to overwrite an existing remote secret or public key, uploads only the secret through `gh secret set`, and commits only the public key. It retains the private key locally for secure backup. After the first signed publication succeeds, verify the signature and build one Hub release embedding the key; connect the website only after verification. If the secret upload succeeds but the public-key commit fails, recover the public key from the existing local key; do not generate or rotate another key. No APK signing credentials are used.

## Activation checkpoint
Owner provisioned the dedicated key and public pin in commit 3a5f38f61bca3b82fc2bd40272597dd65ea40c77. First publication run 48799678863 completed successfully; signed envelope available on catalogue-live. Hub 0.5.0-alpha enables that public key and verifies the real feed during the release build. Future registry or catalogue seed changes trigger signed publication; public opt-in repositories are discovered on scheduled runs. Keep source repositories private where required; shared binary repositories must use explicitly reviewed registry entries. New catalogue entries do not require another Hub APK. Direct release checks are limited to identities in the current authenticated catalogue, with fresh trust required. Preserve the separate catalogue signing key and APK signing key.
