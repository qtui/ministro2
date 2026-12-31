#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

export JAVA_HOME="${JAVA_HOME:-/opt/jdk-17.0.13+11}"
export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"

SDK="$ANDROID_HOME"
BT="$SDK/build-tools/34.0.0"
PLATFORM="$SDK/platforms/android-33/android.jar"

# Qt version / provider metadata
QT_MAJOR="${QT_MAJOR:-6}"
QT_MINOR="${QT_MINOR:-7}"
QT_PATCH="${QT_PATCH:-3}"
QT_VERSION="${QT_VERSION:-${QT_MAJOR}.${QT_MINOR}.${QT_PATCH}}"
REVISION="${REVISION:-1}"
ABI="${ABI:-arm64-v8a}"

case "$ABI" in
    armeabi-v7a) ABI_ID=1 ;;
    arm64-v8a)   ABI_ID=2 ;;
    x86)         ABI_ID=3 ;;
    x86_64)      ABI_ID=4 ;;
    *) echo "ERROR: unknown ABI: $ABI" >&2; exit 1 ;;
esac

if [ "$QT_MAJOR" = "5" ]; then
    MIN_SDK="${MIN_SDK:-21}"
else
    MIN_SDK="${MIN_SDK:-23}"
fi
TARGET_SDK=24

BASE=$(( QT_MAJOR * 1000000 + QT_MINOR * 10000 + QT_PATCH * 100 + REVISION ))
VERSION_CODE=$(( BASE * 10 + ABI_ID ))
QT_VERSION_HEX=$(( (QT_MAJOR << 16) | (QT_MINOR << 8) | QT_PATCH ))

PACKAGE="org.kde.ministro.provider.qt${QT_MAJOR}_${QT_MINOR}"
NAME="qt${QT_MAJOR}_${QT_MINOR}"
VERSION_NAME="${QT_VERSION}-p${REVISION}-${ABI}"
FILE_NAME="ministro-provider-${NAME}-${ABI}.apk"
BASE_URL="${BASE_URL:-https://github.com/qtui/ministro2/releases/download/provider-index}"

APP="$ROOT/app"
SRC="$APP/src/main"
OUT="$ROOT/out"
GEN="$OUT/gen"
CLASSES="$OUT/classes"
DEX="$OUT/dex"
STAGE="$OUT/stage"
KEYSTORE="${KEYSTORE:-$ROOT/../keystore/ministro-debug.keystore}"
D8_JAR="${D8_JAR:-$(ls "$HOME"/.gradle/caches/modules-2/files-2.1/com.android.tools.build/builder/7.4.1/*/builder-7.4.1.jar 2>/dev/null | head -n1 || true)}"
LIBS_DIR="${LIBS_DIR:-$ROOT/libs/$ABI}"

fail() { echo "ERROR: $*" >&2; exit 1; }

[ -x "$JAVA_HOME/bin/java" ] || fail "Java not found at $JAVA_HOME"
[ -x "$JAVA_HOME/bin/javac" ] || fail "javac not found at $JAVA_HOME"
[ -f "$PLATFORM" ] || fail "android.jar not found at $PLATFORM"
[ -x "$BT/aapt2" ] || fail "aapt2 not found at $BT"
[ -f "$D8_JAR" ] || fail "D8 (R8 jar) not found; set D8_JAR"
[ -x "$BT/zipalign" ] || fail "zipalign not found at $BT"
[ -f "$KEYSTORE" ] || fail "keystore not found at $KEYSTORE"
[ -d "$LIBS_DIR" ] || fail "libs dir not found at $LIBS_DIR"
ls "$LIBS_DIR"/*.so >/dev/null 2>&1 || fail "no .so found in $LIBS_DIR"

rm -rf "$OUT"
mkdir -p "$GEN" "$CLASSES" "$DEX" "$STAGE/lib/$ABI" "$ROOT/../dist"

echo "==> [1/6] preparing manifest"
sed -e "s/@PACKAGE@/$PACKAGE/g" \
    -e "s/@VERSION_CODE@/$VERSION_CODE/g" \
    -e "s/@VERSION_NAME@/$VERSION_NAME/g" \
    -e "s/@MIN_SDK@/$MIN_SDK/g" \
    "$SRC/AndroidManifest.xml.in" > "$OUT/AndroidManifest.xml"

echo "==> [2/6] compiling resources"
"$BT/aapt2" compile --dir "$SRC/res" -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/resources.apk" -I "$PLATFORM" \
    --manifest "$OUT/AndroidManifest.xml" --java "$GEN" \
    --custom-package org.kde.ministro.provider \
    --min-sdk-version "$MIN_SDK" --target-sdk-version "$TARGET_SDK" \
    --auto-add-overlay "$OUT/res.zip"

echo "==> [3/6] compiling Java"
find "$SRC/java" "$GEN" -name '*.java' > "$OUT/sources.txt"
"$JAVA_HOME/bin/javac" -source 8 -target 8 -bootclasspath "$PLATFORM" \
    -classpath "$PLATFORM" -d "$CLASSES" @"$OUT/sources.txt"

echo "==> [4/6] dexing"
"$JAVA_HOME/bin/java" -cp "$D8_JAR" com.android.tools.r8.D8 \
    --release --min-api "$MIN_SDK" --lib "$PLATFORM" --output "$DEX" \
    $(find "$CLASSES" -name '*.class')

echo "==> [5/6] packaging"
cp "$OUT/resources.apk" "$OUT/unsigned.apk"
(cd "$DEX" && zip -q "$OUT/unsigned.apk" classes.dex)
cp -f "$LIBS_DIR"/*.so "$STAGE/lib/$ABI/"
(cd "$STAGE" && zip -q -r "$OUT/unsigned.apk" lib)
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

echo "==> [6/6] signing"
APK="$ROOT/../dist/$FILE_NAME"
cp -f "$OUT/aligned.apk" "$APK"
"$JAVA_HOME/bin/jarsigner" -keystore "$KEYSTORE" \
    -storepass android -keypass android \
    -sigalg SHA256withRSA -digestalg SHA-256 \
    "$APK" androiddebugkey

"$BT/aapt2" dump badging "$APK" | sed -n '1,3p'
"$JAVA_HOME/bin/jarsigner" -verify "$APK" >/dev/null && echo "signature: OK"

echo "==> writing index fragment"
SHA256=$(sha256sum "$APK" | awk '{print $1}')
SIZE=$(stat -c %s "$APK")
LIBS_JSON=""
for so in "$LIBS_DIR"/*.so; do
    base="$(basename "$so")"
    if [ -z "$LIBS_JSON" ]; then
        LIBS_JSON="    \"$base\""
    else
        LIBS_JSON="$LIBS_JSON,\n    \"$base\""
    fi
done

INDEX="$ROOT/../dist/index-${NAME}-${ABI}.json"
cat > "$INDEX" <<EOF
{
  "name": "$NAME",
  "package": "$PACKAGE",
  "qt_version": "$QT_VERSION",
  "qt_version_hex": $QT_VERSION_HEX,
  "version_code": $VERSION_CODE,
  "revision": $REVISION,
  "abi": "$ABI",
  "file_name": "$FILE_NAME",
  "download_url": "$BASE_URL/$FILE_NAME",
  "sha256": "$SHA256",
  "file_size": $SIZE,
  "libraries": [
$(printf "$LIBS_JSON")
  ]
}
EOF

echo "==> done: $APK"
echo "==> index: $INDEX"
