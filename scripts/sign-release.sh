#!/usr/bin/env bash
# Sign a freshly built unsigned APK, never accepting a replacement certificate.
set -euo pipefail
umask 077
if [[ $# != 2 ]]; then echo "Usage: sign-release.sh unsigned.apk output.apk" >&2; exit 2; fi
: "${CARTLIST_KEYSTORE_BASE64:?Configure CARTLIST_KEYSTORE_BASE64 in repository Actions secrets}"
: "${CARTLIST_KEYSTORE_PASSWORD:?Configure CARTLIST_KEYSTORE_PASSWORD in repository Actions secrets}"
: "${CARTLIST_SIGNING_CERT_SHA256:?Configure CARTLIST_SIGNING_CERT_SHA256 in repository Actions variables}"
: "${ANDROID_HOME:?Android SDK required}"
tools="$ANDROID_HOME/build-tools/34.0.0"
expected=$(printf '%s' "$CARTLIST_SIGNING_CERT_SHA256" | tr -d ':[:space:]' | tr '[:upper:]' '[:lower:]')
[[ "$expected" =~ ^[[:xdigit:]]{64}$ ]] || { echo "Expected SHA-256 signing certificate fingerprint is invalid." >&2; exit 1; }
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
printf '%s' "$CARTLIST_KEYSTORE_BASE64" | base64 --decode > "$tmp/cartlist.p12"
# Check the public cert before signing, then check the actual APK signer.
keytool -exportcert -alias cartlist -storetype PKCS12 -keystore "$tmp/cartlist.p12" -storepass:env CARTLIST_KEYSTORE_PASSWORD -file "$tmp/cert.der"
actual=$(sha256sum "$tmp/cert.der" | cut -d ' ' -f 1)
[[ "$actual" == "$expected" ]] || { echo "Signing certificate mismatch; release blocked." >&2; exit 1; }
"$tools/zipalign" -p -f 4 "$1" "$tmp/aligned.apk"
"$tools/apksigner" sign --ks "$tmp/cartlist.p12" --ks-type PKCS12 --ks-key-alias cartlist --ks-pass env:CARTLIST_KEYSTORE_PASSWORD --key-pass env:CARTLIST_KEYSTORE_PASSWORD --out "$tmp/signed.apk" "$tmp/aligned.apk"
"$tools/zipalign" -c -p 4 "$tmp/signed.apk"
report=$("$tools/apksigner" verify --verbose --print-certs "$tmp/signed.apk")
printf '%s\n' "$report"
actual=$(printf '%s\n' "$report" | sed -n 's/^Signer #1 certificate SHA-256 digest: //p' | tr '[:upper:]' '[:lower:]')
[[ "$actual" == "$expected" ]] || { echo "APK verification fingerprint mismatch; release blocked." >&2; exit 1; }
mv "$tmp/signed.apk" "$2"
