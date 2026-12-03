# Android release signing and updates

## Why the signing key matters

Android permits an in-place update only when the new APK is signed by the same
certificate as the installed application (or by a valid certificate-rotation
lineage). The GitHub Release location does not determine the signing identity.

**Do not generate a new keystore for YC-Navigator 2.8.** The signing key used
for the already-published and installed v2.7 APK must be recovered and reused.
If that key is lost, Android cannot install a differently signed APK over the
existing installation; users would need to export their app data and reinstall.

## Required GitHub Actions secrets

After recovering the original v2.7 keystore, add these repository Actions
secrets:

- `ANDROID_KEYSTORE_BASE64`: base64-encoded original JKS/PKCS12 keystore.
- `ANDROID_KEYSTORE_PASSWORD`: keystore password.
- `ANDROID_KEY_ALIAS`: signing key alias.
- `ANDROID_KEY_PASSWORD`: key password.
- `ANDROID_SIGNING_CERT_SHA256`: SHA-256 fingerprint of the original v2.7
  signing certificate, hexadecimal with or without colons.

The release workflow refuses to publish unless the signing certificate matches
`ANDROID_SIGNING_CERT_SHA256`. It also checks that the tag version matches
`versionName` in `app/build.gradle.kts`.

## Publishing a release

1. Merge the reviewed application changes into `main`.
2. Confirm `versionCode` is greater than the previously published version.
3. Confirm the original signing secrets are configured.
4. Push a tag matching `versionName`, for example `v2.8`.
5. The workflow tests, signs and verifies the APK, publishes a GitHub Release,
   calculates SHA-256, and updates `version.json` on `main`.

## Update client safeguards

The app fetches `version.json` from the default branch and accepts APK URLs
only from GitHub Release download paths. Before opening Android's package
installer it checks the APK SHA-256 (when supplied), package ID, version code,
version name, and signing certificate against the installed application.
