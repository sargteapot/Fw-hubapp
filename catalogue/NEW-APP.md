# Automatic discovery for future FW Android apps

One public FW-prefixed owner repository is eligible only after an explicit `fw-app.json` file at its default branch, and a published APK signed by the declared permanent signer. Creating a repo alone is never consent to distribute it. Private, forked, archived and restricted repositories are not scanned for releases. FW Driver and FW Dispatch are excluded.

Example marker (replace every placeholder with independently verified facts):

```json
{
  "schema": 1,
  "publish": true,
  "id": "example",
  "name": "FW Example",
  "packageName": "nz.co.fordwalls.example",
  "status": "experimental",
  "description": "What the application does.",
  "certificateSha256": "REPLACE_WITH_PERMANENT_PUBLIC_CERTIFICATE_SHA256",
  "iconPath": "art/icon.png"
}
```

Include an actual PNG or WebP icon in the repo, use one unambiguous signed APK asset per release, and increment Android versionCode. Production distribution verifies the APK bytes, package identity, version, signer and debug flag; restricted/discontinued products must not carry public APKs. Use this convention on each future app as part of its first release, not a separate website edit.

Discovery preflight is read-only. The live signed publication workflow and consumers must be enabled and tested separately. Existing apps have independent signer pins in the Hub registry; the Speedometer marker requires its independently verified certificate. This document does not authorize publishing any private app.

## Activated workflow
The signed publisher is activated. Public owner-controlled FW repositories with a valid marker and verified APKs are discovered on the hourly scan; for private source with explicitly public binary distribution, add an approved per-app registry entry and catalogue metadata in this repository, not a Hub release request. Registry changes trigger signed publication immediately. Hub 0.5.0-alpha and newer consume the signed feed. Do not publish restricted apps or private source. No Hub rebuild is needed for catalogue-only changes.

## Search categories
Set optional `"categories": ["work", "trackers"]` in a new public app's fw-app.json, or in the catalogue seed entry for a registered app. Multiple tags are supported. Use lower-case labels such as trackers, work, fun, vehicles, finance and utilities; new lower-case hyphenated tags automatically create sections. Maximum 12 tags, each up to 30 characters. Missing/invalid tags fall back to Other; All is reserved. Existing discovered Counter and Spend have explicit presentation-only overrides in catalogue/discovered-categories.json. Category changes trigger signed publication, not APK updates. Tags do not grant access or change release eligibility.
