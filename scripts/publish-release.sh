#!/usr/bin/env bash
set -euo pipefail
tag="streamnova-tv-v$STREAMNOVA_VERSION"
asset="StreamNovaTV-v$STREAMNOVA_VERSION.apk"
signed="$RUNNER_TEMP/$asset"
download="https://github.com/$GITHUB_REPOSITORY/releases/download/$tag/$asset"
# Test the signed production APK before creating the public release. The existing
# workflow's Android 9 step was scoped to v1.8.0 only.
if [[ "$STREAMNOVA_VERSION" == "1.8.7" || "$STREAMNOVA_VERSION" == "1.8.8" || "$STREAMNOVA_VERSION" == "1.9.0" || "$STREAMNOVA_VERSION" == "1.9.1" || "$STREAMNOVA_VERSION" == "1.9.2" ]]; then
  javac -d "$RUNNER_TEMP" preview-v1/{PerformancePolicy,GridPolicy,MediaFields,ProviderRoute,Discovery,SeekSession}.java preview-v1/tests/{PerformanceTest,MediaFieldsTest,ProviderRouteTest,DiscoveryTest,PlaybackTest}.java
  for test in PerformanceTest MediaFieldsTest ProviderRouteTest DiscoveryTest PlaybackTest; do
    java -cp "$RUNNER_TEMP" net.streamnova.tv.$test
  done
  bash preview-v1/test-live-buffer.sh
  ROUTE_TV=true PLAYBACK_CHECK=true bash scripts/test-signed-upgrade.sh
fi
if [[ "$STREAMNOVA_VERSION" == "1.9.1" ]]; then
  # Do not publish unless Android has successfully exercised the live v2 service.
  curl -fsSL --retry 4 "https://api.github.com/repos/$GITHUB_REPOSITORY/actions/runs/52362138527" | jq -e '.head_sha == "2d2b901834a07c5279116041f7216f3dea1fa19f" and .conclusion == "success"'
fi
actual=""
if gh release view "$tag" --repo "$GITHUB_REPOSITORY" >/dev/null 2>&1; then
  # A retry may follow a successful upload. Use only the original tagged bytes.
  actual=$(git ls-remote --refs origin "refs/tags/$tag" | cut -f1)
  test "$actual" = "$GITHUB_SHA"
else
  cp "$signed" "$RUNNER_TEMP/tv.apk"
  gh release create "$tag" "$signed" "$RUNNER_TEMP/tv.apk" --repo "$GITHUB_REPOSITORY" --target "$GITHUB_SHA" \
    --title "StreamNova TV $STREAMNOVA_VERSION" --latest \
    --notes "Install on Google TV or Android TV using Downloader, or use Check for updates in StreamNova TV. See the in-app update notes for this version."
fi
curl --fail --silent --show-error --location --retry 5 --retry-all-errors \
  --proto '=https' --proto-redir '=https' "$download" -o "$RUNNER_TEMP/downloaded.apk"
bash scripts/verify-release.sh "$RUNNER_TEMP/downloaded.apk" "$STREAMNOVA_VERSION_CODE" "$STREAMNOVA_VERSION"
if [[ "$actual" == "" ]]; then cmp "$signed" "$RUNNER_TEMP/downloaded.apk"; fi
curl --fail --silent --show-error --location --retry 5 --retry-all-errors \
  --proto '=https' --proto-redir '=https' "https://github.com/$GITHUB_REPOSITORY/releases/download/$tag/tv.apk" -o "$RUNNER_TEMP/client-link.apk"
cmp "$RUNNER_TEMP/downloaded.apk" "$RUNNER_TEMP/client-link.apk"
python3 scripts/publish_update_feed.py "$STREAMNOVA_VERSION_CODE" "$STREAMNOVA_VERSION" "$tag" "$RUNNER_TEMP/downloaded.apk"
# A job can fail after publishing the manifest (for example in the emulator).
# On retry, an identical public manifest is already a completed publication.
git fetch --depth=1 --no-tags origin refs/heads/streamnova-tv-app
if git show FETCH_HEAD:updates/stable.json > "$RUNNER_TEMP/remote-feed.json" 2>/dev/null && cmp -s updates/stable.json "$RUNNER_TEMP/remote-feed.json"; then
  echo "The verified release is already in the public feed."
  exit 0
fi
git config user.name "streamnova-release-bot"
git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
git add updates/stable.json
if ! git diff --cached --quiet; then
  git commit -m "Publish signed update manifest for $STREAMNOVA_VERSION [skip ci]"
  git push origin HEAD:streamnova-tv-app
fi
