# StreamNova TV signed releases (v0.9 onward)

Public distribution uses permanent Android package ID **net.streamnova.tv**.
Development debug APKs use **net.streamnova.tv.dev** and different signing keys.

## One-time private setup

1. Back up the private StreamNova release keystore outside this repository. Alias: streamnova; PKCS12.
2. Repository → Settings → Secrets and variables → Actions → New repository secret.
3. Create STREAMNOVA_KEYSTORE_B64 (single-line base64 of the PKCS12 file) and STREAMNOVA_KEYSTORE_PASSWORD (keystore/private key password).
4. Never commit the keystore or secret values to GitHub code, issues, release assets, or documentation.

## Publish a signed release

1. Let the Build StreamNova TV workflow pass on the streamnova-tv-app branch for both debug and unsigned release.
2. Actions → Build StreamNova TV → Run workflow, branch streamnova-tv-app, publish_signed=true.
3. The workflow restores the key from GitHub secrets; signs, zipaligns and verifies the release APK.
4. It creates a GitHub Release and writes updates/stable.json with version, download URL and SHA-256. That metadata commit skips CI.
5. Never overwrite a published signed release; increase versionCode for future releases and use the same key.

## Installer behavior

Official signed app → Check for updates → Download & install → Android installer approval.
The update manager checks the download SHA-256, Android package identity, signer certificate and increased version number before offering installation.

The first official app can live alongside previous .dev test builds since the package IDs are different. Login and local data do not migrate from the .dev test app; future official updates preserve official app data.

## Tests before customer distribution

Test live channel playback, EPG progress and cache, category customization, remote navigation, cold-start, and actual in-app update across two correctly signed versions on a Google TV.

A successful CI build alone is not proof the app works on a physical TV.
