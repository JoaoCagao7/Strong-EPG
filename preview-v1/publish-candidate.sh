#!/usr/bin/env bash
set -euo pipefail
umask 077
sdk="$ANDROID_HOME/build-tools/35.0.0"
: "${KEYSTORE_B64:?Missing Android signing key}" "${KEYSTORE_PASSWORD:?Missing signing password}"
key=$(mktemp "$RUNNER_TEMP/candidate.XXXXXX")
trap 'rm -f "$key"' EXIT
printf %s "$KEYSTORE_B64" | base64 -d > "$key"
unset KEYSTORE_B64
delivery="$PWD/preview-v1/delivery.pem"
cd "$RUNNER_TEMP"
"$sdk/zipalign" -f 4 preview-unsigned.apk candidate-aligned.apk
"$sdk/apksigner" sign --v4-signing-enabled false --ks "$key" --ks-key-alias streamnova --ks-pass env:KEYSTORE_PASSWORD --out tv.apk candidate-aligned.apk
unset KEYSTORE_PASSWORD
"$sdk/apksigner" verify --verbose --print-certs tv.apk | grep -Fx 'Signer #1 certificate SHA-256 digest: d4b04659d58c143443422061686ee829cc47744c27774d2c687f74c342a96a2a'
"$sdk/aapt" dump badging tv.apk > candidate-badging
grep -F "package: name='net.streamnova.tv.preview' versionCode='38' versionName='1.8.0-preview.1'" candidate-badging
grep '^leanback-launchable-activity:' candidate-badging
"$sdk/zipalign" -c 4 tv.apk
if [[ "${1:-}" == "--private" ]]; then
  # Only wrap a copy of this isolated preview for the current private handoff.
  cat > delivery18.pem <<'PREVIEW_CERT'
-----BEGIN CERTIFICATE-----
MIIENTCCAp2gAwIBAgIUdCor9pbCAAerJEtXmvGWB1jFeA4wDQYJKoZIhvcNAQEL
BQAwKjEoMCYGA1UEAwwfU3RyZWFtTm92YS0xLjgtcHJldmlldy1kZWxpdmVyeTAe
Fw0yNjEyMjAwNzI5MzVaFw0yNjEyMjMwNzI5MzVaMCoxKDAmBgNVBAMMH1N0cmVh
bU5vdmEtMS44LXByZXZpZXctZGVsaXZlcnkwggGiMA0GCSqGSIb3DQEBAQUAA4IB
jwAwggGKAoIBgQC/E4BZ5YA/kjlrkUnSIp44W9Uoj7PEP+qB9un8wux+w4xit71k
ProSXF6nFqj7QPZc1DpsyUJIOQVpBhFQHmiWFacROHm5W4LiZX7MyZkzJzOQaeDg
tIfC/g67gXY39BOhBiw4tfI8dwgGoI8yWKxw+IDVcUrWm1gaNImpPzT3MqfxVKLC
HZur2VQPeXBzx6pIRh9vRrWLXwU+FrAXcI3mUkWBKghfkb1IBt+Lbl403SxJqjwz
c1ljTHsyVpOklIS6SfCwGd99R5tMrB440mg11o2gVGYVctsGXHIESkEWS54o+Q4x
hijfaCxmlGkXRTLAJyo1C3XXMZCjacnmjyirukFcvPEs0oJvqvGAKp/3qB8GAxcs
VNsBCxxFoZAKktDkxnwqwZmdK1o67Q1UAhciDSE9XFXB8hjcNyjvs2IlTximNaQ3
htEPikl1ck9vJmMTYTVNYDqnKQks0O69bwSIlXm9JFV3Y6H+7RxcSqQVxUYD6XdQ
EkcFm9W31AxhL6cCAwEAAaNTMFEwHQYDVR0OBBYEFNibpzcgdlmFVKhlyUDeC0KL
oiq1MB8GA1UdIwQYMBaAFNibpzcgdlmFVKhlyUDeC0KLoiq1MA8GA1UdEwEB/wQF
MAMBAf8wDQYJKoZIhvcNAQELBQADggGBAESxmgaby2LIPH3BCzxDB7NfV+FMTnpt
UhKQeLB0kdGZrvPG4nM5QExArDHwyooGBLFE1W0zT5wUSzvwUBbYG8mpDup47KHq
tuAJmwYRT9/1OYaUL2ZQzxzvhYE0Re1ZmxzuZzGJK6S7c6ILmMaOAqPGFyXeuM0m
GW/9iS3QUDrC7qNmH68kIzq+rnSmfYJdcVQbeCFVBPAZMtWpgTmXgK5YRGwN03Qa
53NYHgUrl9fpBm5+3pc22EdXoYdlsJ+19RREB82Q/6nI1SmfhhOsXaokEFzSxzj9
PlyAbQBPHW3FqzWPIo1x7GgJWd/FiJ6qltl440kIezNxs9QMtLRisPidRtA7FBfF
PqbZWcs5YJ0VZwCvdJy1xAzPIXG4m0B5c/Bi0C3ZBnOdlCFd54qzK4UXClNWwWdR
kttUHDMmuvsH/k+V31Oltk1Tc8X7+pMSvMwdvNsOhZ9nKa21QHtyldl5ypL9xi05
EhruEnYsFw1APvFnrPhmF1z8KPa8LOiNQg==
-----END CERTIFICATE-----
PREVIEW_CERT
  openssl cms -encrypt -aes-256-cbc -binary -in tv.apk -outform DER -out signed-preview.cms "$delivery" delivery18.pem
  sha256sum tv.apk
  exit 0
fi
gh release create v1.8.0-preview1 tv.apk --repo "$GITHUB_REPOSITORY" --target "$GITHUB_SHA" --prerelease --latest=false --title "StreamNova TV 1.8.0 preview 1" --notes "StreamNova Preview for Android TV. Automatic device profiles, bounded artwork caches and guide and search optimizations. Installs separately from the regular app."
curl -fsSL --retry 4 "https://github.com/$GITHUB_REPOSITORY/releases/download/v1.8.0-preview1/tv.apk" -o public.apk
cmp tv.apk public.apk
