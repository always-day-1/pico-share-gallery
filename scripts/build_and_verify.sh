#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

if [[ -z "${ANDROID_HOME:-}" && -n "${ANDROID_SDK_ROOT:-}" ]]; then
    export ANDROID_HOME="$ANDROID_SDK_ROOT"
fi
if [[ -z "${ANDROID_HOME:-}" && -f "$ROOT_DIR/local.properties" ]]; then
    SDK_FROM_LOCAL="$(sed -n 's/^sdk\.dir=//p' "$ROOT_DIR/local.properties" | head -n 1)"
    if [[ -n "$SDK_FROM_LOCAL" ]]; then
        export ANDROID_HOME="$SDK_FROM_LOCAL"
    fi
fi

if [[ -n "${JAVA_HOME:-}" ]]; then
    export PATH="$JAVA_HOME/bin:$PATH"
fi
if [[ -n "${ANDROID_HOME:-}" ]]; then
    export PATH="$ANDROID_HOME/platform-tools:$PATH"
fi

BT=""
if [[ -n "${ANDROID_HOME:-}" && -d "$ANDROID_HOME/build-tools" ]]; then
    BT="$(ls -d "$ANDROID_HOME"/build-tools/* 2>/dev/null | sort -V | tail -n 1)"
fi

cd "$ROOT_DIR"

echo "=== Running Mac receiver loopback unit tests ==="
PYTHONDONTWRITEBYTECODE=1 PYTHONPATH="$ROOT_DIR/tools" python3 -m unittest discover -s "$ROOT_DIR/tools" -p 'test_*.py' -v

echo "=== Running Android unit tests, Lint, Debug & Release builds ==="
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease --console=plain

REL_SIGNED_APK="$ROOT_DIR/app/build/outputs/apk/release/app-release.apk"
REL_UNSIGNED_APK="$ROOT_DIR/app/build/outputs/apk/release/app-release-unsigned.apk"
DBG_APK="$ROOT_DIR/app/build/outputs/apk/debug/app-debug.apk"

if [[ -f "$REL_SIGNED_APK" ]]; then
    REL_APK="$REL_SIGNED_APK"
    IS_SIGNED_RELEASE=1
elif [[ -f "$REL_UNSIGNED_APK" ]]; then
    REL_APK="$REL_UNSIGNED_APK"
    IS_SIGNED_RELEASE=0
else
    echo "ERROR: No release APK found under app/build/outputs/apk/release/" >&2
    exit 1
fi

if [[ -n "$BT" && -x "$BT/apksigner" ]]; then
    if [[ "$IS_SIGNED_RELEASE" -eq 1 ]]; then
        "$BT/apksigner" verify --verbose "$REL_APK"
    else
        echo "=== Unsigned Release APK built cleanly (platform-managed signing mode) ==="
    fi
    "$BT/apksigner" verify --verbose "$DBG_APK"
fi

if [[ -n "$BT" && -x "$BT/aapt2" ]]; then
    "$BT/aapt2" dump badging "$REL_APK" | grep -E 'package:|sdkVersion:|targetSdkVersion:|application-label:|launchable-activity:|native-code:'
fi

echo "=== Verified APK outputs ==="
ls -lh "$REL_APK" "$DBG_APK"
sha256sum "$REL_APK" "$DBG_APK"
