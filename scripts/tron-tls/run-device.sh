#!/usr/bin/env bash
set -euo pipefail

signed_app=${1:?debug-signed verification APK}
tests=${2:?instrumentation APK}
results=${3:?evidence directory}
: "${CODEX_ANDROID_ADB:?Run through the isolated Android test runner}"
: "${CODEX_ANDROID_SERIAL:?Run through the isolated Android test runner}"

adb() {
    timeout --kill-after=2s "${PROFPAY_ADB_TIMEOUT:-12s}" "$CODEX_ANDROID_ADB" -s "$CODEX_ANDROID_SERIAL" "$@"
}

app=com.profpay.wallet.verification
instrument=com.profpay.wallet.verification.tlscheck/com.profpay.verification.TronTlsInstrumentation
airplane=$(adb shell settings get global airplane_mode_on | tr -d '\r')
wifi=$(adb shell settings get global wifi_on | tr -d '\r')

restore() {
    adb shell am force-stop "$app" >/dev/null || true
    if [[ "$airplane" != 0 ]]; then
        adb shell cmd connectivity airplane-mode enable
    fi
    if [[ "$wifi" != 1 && "$wifi" != 2 ]]; then
        adb shell svc wifi disable
    fi
}
trap restore EXIT

mkdir -p "$results"
adb shell getprop ro.build.version.sdk > "$results/api.txt"
adb shell cmd connectivity airplane-mode disable
adb shell svc wifi enable

PROFPAY_ADB_TIMEOUT=20s adb install --no-streaming -r "$signed_app"
PROFPAY_ADB_TIMEOUT=20s adb install --no-streaming -r -t "$tests"

PROFPAY_ADB_TIMEOUT=30s adb shell am instrument -w "$instrument" | tee "$results/instrumentation.txt"
grep -qx 'INSTRUMENTATION_RESULT: wallet_tls=PASS' "$results/instrumentation.txt"
grep -qx 'INSTRUMENTATION_CODE: -1' "$results/instrumentation.txt"
