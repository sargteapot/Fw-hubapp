# Pending FW Stock shared APK enrollment

FW Stock is approved by the owner for public binary distribution and an experimental Hub listing. Its source remains private. The listing is in the seed with no releases. Do not activate the registry baseline until the exact public release is available: the live catalogue deliberately fails closed when a registered baseline is absent.

After the verified publisher creates the release, independently verify its package nz.co.fordwalls.stock, certificate, APK and checksum, then add this baseline to catalogue/registry.json and remove this pending note. Registry changes trigger the signed catalogue publication; no Hub APK rebuild is required.

```json
{
  "id": "stock",
  "repo": "Fw-downloadable",
  "tag": "stock-v0.1.0-alpha",
  "asset": "FW-Stock-1.apk",
  "versionCode": 1,
  "versionName": "0.1.0-alpha",
  "certificateSha256": "d5bea79d0076616727012c365f3085b2aefb8cfc7b96726b728173e8dbae259f"
}
```
