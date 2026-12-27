#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-$HOME/workspace/tools/jdk-17.0.21.1+2}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/workspace/tools/android-sdk}"
: "${KEYSTORE_PASSWORD:?Set KEYSTORE_PASSWORD for release signing}"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$ANDROID_HOME/build-tools/34.0.0"
AJAR="$ANDROID_HOME/platforms/android-34/android.jar"
rm -rf build
mkdir -p build/classes build/dex
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/unsigned.apk -I "$AJAR" --manifest AndroidManifest.xml build/res.zip --java build/gen
find src build/gen -name '*.java' > build/sources.txt
javac -encoding UTF-8 -source 8 -target 8 -cp "$AJAR" -d build/classes @build/sources.txt
"$BT/d8" --lib "$AJAR" --min-api 28 --output build/dex $(find build/classes -name '*.class')
cp build/unsigned.apk build/withdex.apk
(cd build/dex && zip -q ../withdex.apk classes.dex)
"$BT/zipalign" -f -p 4 build/withdex.apk build/aligned.apk
if [ ! -f release.keystore ]; then
  keytool -genkeypair -v -keystore release.keystore -alias node-speed -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass "$KEYSTORE_PASSWORD" -keypass "$KEYSTORE_PASSWORD" \
    -dname 'CN=Node Speed, O=Personal, C=CN'
fi
"$BT/apksigner" sign --ks release.keystore --ks-key-alias node-speed \
  --ks-pass "pass:$KEYSTORE_PASSWORD" --key-pass "pass:$KEYSTORE_PASSWORD" \
  --out NodeSpeed-v1.0.2.apk build/aligned.apk
"$BT/apksigner" verify --verbose NodeSpeed-v1.0.2.apk
sha256sum NodeSpeed-v1.0.2.apk
