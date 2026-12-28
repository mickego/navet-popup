#!/usr/bin/env bash
# Builds NavetPopup.apk with the Ubuntu packages:
#   android-sdk-platform-23 aapt apksigner zipalign dalvik-exchange default-jdk
set -euo pipefail
cd "$(dirname "$0")"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf build && mkdir -p build/gen build/classes build/assets
cp ../docs/guide_*.md build/assets/
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I "$JAR"
javac -nowarn -encoding utf-8 -source 8 -target 8 -bootclasspath "$JAR" -d build/classes $(find src build/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=24 --output=build/classes.dex build/classes
aapt package -f -M AndroidManifest.xml -S res -A build/assets -I "$JAR" -F build/unsigned.apk
(cd build && aapt add unsigned.apk classes.dex >/dev/null)
zipalign -f 4 build/unsigned.apk build/aligned.apk
if [ ! -f navet.keystore ] && [ -n "${CI:-}" ]; then echo "Signing key missing: add the KEYSTORE_B64 secret" >&2; exit 1; fi
[ -f navet.keystore ] || keytool -genkeypair -keystore navet.keystore -alias navet -keyalg RSA -keysize 2048 -validity 10000 -storepass navetpopup -keypass navetpopup -dname CN=NavetPopup
apksigner sign --ks navet.keystore --ks-pass pass:navetpopup --out build/NavetPopup.apk build/aligned.apk
apksigner verify build/NavetPopup.apk
