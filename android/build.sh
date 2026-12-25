#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
BUILD="$ROOT/build"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
BT="$SDK/build-tools/35.0.0"
PLATFORM="$SDK/platforms/android-35/android.jar"
AAPT2="$BT/aapt2"
ZIPALIGN="$BT/zipalign"
D8="$BT/d8"
APKSIGNER="$BT/apksigner"

rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/out"

"$AAPT2" compile --dir "$ROOT/res" -o "$BUILD/res.zip"
"$AAPT2" link -o "$BUILD/base.apk" -I "$PLATFORM" --manifest "$ROOT/AndroidManifest.xml" --java "$BUILD/gen" --auto-add-overlay "$BUILD/res.zip"

find "$ROOT/src" -name '*.java' > "$BUILD/sources.txt"
find "$BUILD/gen" -name '*.java' >> "$BUILD/sources.txt"
javac -source 1.8 -target 1.8 -classpath "$PLATFORM" -d "$BUILD/classes" @"$BUILD/sources.txt"

find "$BUILD/classes" -name '*.class' > "$BUILD/classes.txt"
"$D8" --lib "$PLATFORM" --min-api 21 --output "$BUILD/out" @"$BUILD/classes.txt"

cp "$BUILD/base.apk" "$BUILD/app-unaligned.apk"
( cd "$BUILD/out" && zip -u "$BUILD/app-unaligned.apk" classes.dex )
"$ZIPALIGN" -f 4 "$BUILD/app-unaligned.apk" "$BUILD/app-unsigned.apk"

KS="$BUILD/debug.keystore"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
fi
"$APKSIGNER" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android --out "$BUILD/zank-kb.apk" "$BUILD/app-unsigned.apk"
echo "Built $BUILD/zank-kb.apk"