#!/usr/bin/env bash
# CI-only temporary key proves signing and fingerprint enforcement without production secrets.
set -euo pipefail
umask 077
scratch=$(mktemp -d)
trap 'rm -rf "$scratch"' EXIT
export CARTLIST_KEYSTORE_PASSWORD="$(openssl rand -hex 24)"
keytool -genkeypair -alias cartlist -keyalg RSA -keysize 2048 -validity 30 -dname "CN=Disposable Cartlist CI Test" -storetype PKCS12 -keystore "$scratch/test.p12" -storepass:env CARTLIST_KEYSTORE_PASSWORD
keytool -exportcert -alias cartlist -storetype PKCS12 -keystore "$scratch/test.p12" -storepass:env CARTLIST_KEYSTORE_PASSWORD -file "$scratch/test.der"
export CARTLIST_KEYSTORE_BASE64="$(base64 -w 0 "$scratch/test.p12")"
export CARTLIST_SIGNING_CERT_SHA256="$(sha256sum "$scratch/test.der" | cut -d ' ' -f 1)"
bash scripts/sign-release.sh "$1" "$scratch/smoke.apk"
test -s "$scratch/smoke.apk"
export CARTLIST_SIGNING_CERT_SHA256="$(printf '%064d' 0)"
if bash scripts/sign-release.sh "$1" "$scratch/rejected.apk"; then
    echo "Unexpected certificate accepted" >&2; exit 1
fi
test ! -e "$scratch/rejected.apk"
echo "Signing and wrong-certificate rejection passed. Temporary test APK discarded."
