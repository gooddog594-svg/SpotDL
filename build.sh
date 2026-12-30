#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Set ANDROID_HOME to your installed Android SDK}"
BT="${ANDROID_HOME}/build-tools/35.0.0"
PLATFORM="${ANDROID_HOME}/platforms/android-35/android.jar"
OUT="$PWD/build"
mkdir -p "$OUT"
rm -rf "$OUT/classes" "$OUT/dex" "$OUT/testclasses"
mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/testclasses"
# Local builds use a JDK; ECJ_JAR optionally supports a JRE-only build machine.
compile(){ if [[ -n "${ECJ_JAR:-}" ]]; then java -jar "$ECJ_JAR" -17 -proc:none "$@"; else javac --release 17 "$@"; fi; }
compile -d "$OUT/testclasses" app/src/main/java/dev/medialink/app/MediaRules.java tests/MediaRulesTest.java
java -cp "$OUT/testclasses" dev.medialink.app.MediaRulesTest
"$BT/aapt2" compile --dir app/src/main/res -o "$OUT/resources.zip"
"$BT/aapt2" link -I "$PLATFORM" --manifest app/src/main/AndroidManifest.xml -o "$OUT/unsigned.apk" "$OUT/resources.zip"
# Use platform APIs plus the host Java system modules without duplicate Java packages.
cp "$PLATFORM" "$OUT/android-compile.jar"
zip -qd "$OUT/android-compile.jar" 'java/*' 'javax/*' 'module-info.class' 'jdk/*' 'org/w3c/dom/*' 'org/xml/sax/*' 2>/dev/null || true
compile -classpath "$OUT/android-compile.jar" -d "$OUT/classes" $(find app/src/main/java -name '*.java')
"$BT/d8" --min-api 29 --lib "$PLATFORM" --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
(cd "$OUT/dex" && zip -q -u "$OUT/unsigned.apk" classes.dex)
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
KEY="${MEDIALINK_KEYSTORE:-$OUT/debug.keystore}"
if [[ ! -e "$KEY" ]]; then
  keytool -genkeypair -keystore "$KEY" -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=MediaLink Local Debug,O=Development,C=GB" >/dev/null
fi
"$BT/apksigner" sign --ks "$KEY" --ks-pass pass:android --key-pass pass:android --ks-key-alias androiddebugkey --out "$OUT/MediaLink-1.1.0.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose "$OUT/MediaLink-1.1.0.apk"
"$BT/aapt" dump badging "$OUT/MediaLink-1.1.0.apk"
