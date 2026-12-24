#!/usr/bin/env bash
set -euo pipefail
umask 077

source_apk=${1:?unsigned verification APK}
compile_classpath=${2:?compile-only classpath for core TRON, Kotlin, Trident and gRPC}
out=${3:?new local fixture directory}
sdk=${ANDROID_SDK_ROOT:-"${ANDROID_HOME:-$HOME/Android/Sdk}"}
tools="$sdk/build-tools/36.0.0"
platform="$sdk/platforms/android-35/android.jar"
root=$(cd -- "$(dirname -- "$0")" && pwd)

app_id=$("$tools/aapt2" dump packagename "$source_apk")
[[ "$app_id" == com.profpay.wallet.verification ]]
mkdir -p "$out"
out=$(cd -- "$out" && pwd)
mkdir "$out/classes" "$out/dex"

javac --release 17 -cp "$platform:$compile_classpath" -d "$out/classes" "$root/TronTlsInstrumentation.java"
jar --create --file "$out/probe-classes.jar" -C "$out/classes" .
"$tools/d8" --min-api 29 --lib "$platform" --output "$out/dex" "$out/probe-classes.jar"
"$tools/aapt2" link -I "$platform" --manifest "$root/AndroidManifest.xml" -o "$out/tests-unsigned.apk"
zip -j -q "$out/tests-unsigned.apk" "$out/dex/classes.dex"
"$tools/zipalign" -f -p 4 "$out/tests-unsigned.apk" "$out/tests-aligned.apk"

# Один временный сертификат нужен для запуска Instrumentation в целевом приложении.
keytool -genkeypair -alias avd-fixture -keyalg RSA -keysize 2048 -validity 2 \
    -keystore "$out/fixture.p12" -storetype PKCS12 -storepass avd-fixture-only \
    -dname 'CN=ProfPay AVD test fixture'
sign() {
    "$tools/apksigner" sign --ks "$out/fixture.p12" --ks-pass pass:avd-fixture-only \
        --ks-key-alias avd-fixture --out "$2" "$1"
    "$tools/apksigner" verify "$2"
}
sign "$source_apk" "$out/verification-avd.apk"
sign "$out/tests-aligned.apk" "$out/tests-avd.apk"

python3 - "$source_apk" "$out/verification-avd.apk" <<'PYTHON'
import hashlib
import re
import sys
import zipfile


def dex_hashes(archive):
    return {
        name: hashlib.sha256(archive.read(name)).hexdigest()
        for name in archive.namelist()
        if re.fullmatch(r"classes\d*\.dex", name)
    }


with zipfile.ZipFile(sys.argv[1]) as source, zipfile.ZipFile(sys.argv[2]) as installed:
    original = dex_hashes(source)
    checked = dex_hashes(installed)
    if not original or original != checked:
        raise SystemExit("Signed verification APK contains different DEX files")

    for name, fingerprint in sorted(checked.items()):
        print(f"{name} {fingerprint}")
PYTHON
