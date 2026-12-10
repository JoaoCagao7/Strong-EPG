# Signed Android releases

The permanent Android package is `net.streamnova.tv`. Its signing certificate SHA-256 is `d4b04659d58c143443422061686ee829cc47744c27774d2c687f74c342a96a2a`. GitHub Actions uses the repository secrets `STREAMNOVA_KEYSTORE_B64` and `STREAMNOVA_KEYSTORE_PASSWORD` to open alias `streamnova` in the PKCS12 keystore. Keep the original signing kit in the owner's private backup.

Publish bug fixes and incremental improvements directly to the stable channel after testing. Use the separate preview app for major updates.

## Publish from the app branch

1. Increase the version code and name, update the release notes and test the development build.
2. On `streamnova-tv-app`, publish with a commit whose subject is exactly `release: publish StreamNova TV v<VERSION_NAME>`. Normal branch pushes only validate the build. Where manual dispatch is available, selecting the app branch and enabling `publish_signed` runs the same release steps.
3. CI verifies APK alignment, signer, TV launcher, release package, version and absence of the debuggable flag. It publishes the latest public GitHub release, fetches the public APK anonymously, verifies it again and writes its SHA-256 and URL to `updates/stable.json` on the app branch.
4. CI then exercises the production update checker, download and Android installer on a disposable Android TV emulator. It compares the installed APK to the public download and checks that synthetic category preferences and the Android app UID survived. For version code 9, CI creates a private lower-version fixture from the same source. Subsequent runs use the previous published APK.
5. For major updates, use the preview to record physical Google TV results for remote navigation, cold start, EPG progress, category editing and playback before customer rollout. An emulator pass is recorded separately from a physical test.

## Installation and updates

Use the release asset's direct HTTPS download URL in Downloader. The official app installs alongside the old `net.streamnova.tv.dev` test package. Sign in once in the official app. For subsequent official releases choose **Check for updates**, then **Download & install**. Allow StreamNova TV to install apps when Android prompts, and approve the installer. Android requires the same package and signing identity for an in-place update.

## Recovery

A commit with subject `release-qa <VERSION_NAME>` on the app branch retests the immutable download without publishing. CI checks that the Android sources still match the release tag. It uses a loopback IPTV fixture to save a favourite and verifies the cached login and favourite after the in-app update. Rerun a failed job at its original commit. A previously uploaded release for that source revision is verified and reused. Keep all published APKs and tags immutable. If a published version needs a fix, publish the correction under a higher version code and the same key. For a failed emulator test, inspect the failing screen or assertion before customer rollout.

## 1.0 candidate and promotion

The candidate installs over the earlier preview using the permanent signing identity. Its application ID is `net.streamnova.tv.preview`. A candidate validation run exercises a loopback provider and saves actual Android TV screen captures. The release step verifies the signer, package and version, then compares the public APK with the signed file. Its tag is separate from the stable feed.

For a production build, assemble the v0.9 source in workflow order and apply `python3 preview-v1/apply.py StreamNovaTV --production` exactly once before Gradle. This selects `net.streamnova.tv`, the production version name and the stable updater. Test the signed in-place upgrade from v0.9 and validate the public APK before switching the stable feed. The candidate package and production package have separate app data. For major updates, assess artwork, channel changes, provider feeds, VOD playback and remote navigation on physical Google TV before promotion.

Starting with 1.1.1, share the stable Downloader URL with customers.

https://github.com/JoaoCagao7/Strong-EPG/releases/latest/download/tv.apk

Stable releases upload identical versioned and short-name APKs. The manifest references the versioned asset for immutable checksum verification. Preview releases do not become the latest stable release. A customer using StreamNova Preview installs StreamNova TV once and signs in under the production package.


The 1.2.0 validation path includes a signed in-place install over the previous stable APK, Android TV remote navigation through a 15,004-channel fixture, decoder fallback, movie and episode history, and a movie scene change to check the actual resume position. The post-publication check uses the prior public app to download the update, invokes the Android installer and compares the installed APK bytes with the release asset.
