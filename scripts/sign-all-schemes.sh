#!/usr/bin/env bash
# Re-signs a release APK with v1 (JAR) + v2 + v3 signatures.
# AGP drops v1 when minSdk >= 24, but some OEM installers (e.g. vivo's) still reject APKs without it.
# Usage: BETTERSMS_KEYSTORE=... BETTERSMS_KEYSTORE_PASSWORD=... BETTERSMS_KEY_ALIAS=... \
#        scripts/sign-all-schemes.sh app/build/outputs/apk/release/app-release.apk out.apk
set -euo pipefail
in="$1"; out="$2"
bt="${ANDROID_HOME:?set ANDROID_HOME}/build-tools/35.0.0"
"$bt/apksigner" sign \
  --ks "$BETTERSMS_KEYSTORE" --ks-pass env:BETTERSMS_KEYSTORE_PASSWORD \
  --ks-key-alias "$BETTERSMS_KEY_ALIAS" --key-pass env:BETTERSMS_KEYSTORE_PASSWORD \
  --min-sdk-version 21 \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out "$out" "$in"
"$bt/apksigner" verify -v "$out" | grep -E "Verifies|scheme \(JAR|v2\)|v3\)"
