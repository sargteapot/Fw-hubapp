# Google Play Protect review — DEFERRED
Owner decision, 2026-12-12 NZ: defer both Play Protect appeal and Android developer verification until explicitly requested. Do not submit an appeal, register an account, pay fees, or change signing keys. Continue development without bypassing Play Protect.

## Evidence
A tablet screenshot showed “Harmful app blocked” for FW Hub during a self-update. Exact affected APK version is not independently established; confirm before submitting. The classification reason is unknown.
Current audited release: FW Hub v0.5.0-alpha (versionCode 13), package nz.co.fordwalls.hub.
APK: https://github.com/sargteapot/Fw-hubapp/releases/download/v0.5.0-alpha/FW-Hub-13.apk
APK SHA-256: 2aa41ae1298050cf3c73262e8c1eb449ae0b3c4d0030292acf1abf87d1f82c6d
Signing certificate SHA-256: ecced7c2f0a95939ebb919cd87403dafed2fed91d59f3cf179f0acc9a174e8c2
Published APK audit: https://github.com/sargteapot/Fw-hubapp/actions/runs/48859897897 (passed).
Audited permissions: INTERNET, REQUEST_INSTALL_PACKAGES, app-scoped DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION. Target SDK 36. APK identity, digest, certificate, archive integrity and alignment passed. These checks are not a comprehensive malware scan and do not establish a false positive.

## Appeal draft (not submitted)
FW Hub is an independent Android application catalogue and update manager developed by Ford Walls. Its purpose is to allow users to discover, install and update official Ford Walls applications. Managed downloads are checked against approved signing certificates, package identities and SHA-256 checksums. The application catalogue is cryptographically signed. Installation requires explicit user approval through the standard Android package installer. FW Hub does not silently install applications or bypass Play Protect. The audited release does not request accessibility, SMS, contacts or location permissions. We believe the harmful application warning may be an incorrect classification and respectfully request a security review. Source and signed releases: https://github.com/sargteapot/Fw-hubapp.

## Resume checklist
- Reproduce warning with exact current APK/version and record the affected device/Android version; retain screenshot.
- Re-audit that exact release; review Google's current rules and appeal fields.
- Owner to submit at https://support.google.com/googleplay/android-developer/contact/protectappeals only when ready. Contact: jesse@fordwalls.co.nz. Website: https://apps.fordwalls.co.nz/.
- Separate deferred task: Android developer verification, https://developer.android.com/developer-verification. Outside-Play distribution via Android Developer Console; full-distribution individual account was discussed at USD 25 one-time, subject to rechecking terms and fee. No registration or payment made. Developer verification does not guarantee warning removal.
