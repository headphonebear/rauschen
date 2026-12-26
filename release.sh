#!/usr/bin/env bash
# Builds the official, signed APK of Rauschen and checks the signature.
#
# Needs the signing key in RAUSCHEN_KEYSTORE and its password in
# RAUSCHEN_KEYSTORE_PASSWORD, either in the environment or set by a local file
# signing.env, which git ignores.
set -euo pipefail
cd "$(dirname "$0")"

if [ -r signing.env ]; then . ./signing.env; fi
export RAUSCHEN_KEYSTORE="${RAUSCHEN_KEYSTORE:-}" RAUSCHEN_KEYSTORE_PASSWORD="${RAUSCHEN_KEYSTORE_PASSWORD:-}"
[ -r "$RAUSCHEN_KEYSTORE" ] || { echo "RAUSCHEN_KEYSTORE does not name a readable file" >&2; exit 1; }
[ -n "$RAUSCHEN_KEYSTORE_PASSWORD" ] || { echo "RAUSCHEN_KEYSTORE_PASSWORD is not set" >&2; exit 1; }

# No configuration cache and no daemon: the password must not stay anywhere.
./gradlew --no-daemon --no-configuration-cache --console=plain -q testDebugUnitTest lintRelease assembleRelease

# Every release must carry this certificate, or phones refuse the update.
CERT=ec52432e9016510a8a2f29fe125a26f516acb49fb5c01fa33ddcb7afd19d993f
SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
APK=app/build/outputs/apk/release/app-release.apk
"$SDK/build-tools/36.0.0/apksigner" verify --print-certs "$APK" 2>/dev/null | grep -q "SHA-256 digest: $CERT" \
  || { echo "Wrong signature, do not publish this APK!" >&2; exit 1; }
echo "OK: $APK"
"$SDK/build-tools/36.0.0/aapt2" dump badging "$APK" | sed -n "1s/ platformBuild.*//p"
sha256sum "$APK"
