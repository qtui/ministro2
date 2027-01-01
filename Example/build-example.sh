#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO="$(cd "$ROOT/.." && pwd)"

export JAVA_HOME="${JAVA_HOME:-/opt/jdk-17.0.13+11}"
export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"

SDK="$ANDROID_HOME"
BT="$SDK/build-tools/34.0.0"
PLATFORM="$SDK/platforms/android-33/android.jar"
D8_JAR="${D8_JAR:-$(ls "$HOME"/.gradle/caches/modules-2/files-2.1/com.android.tools.build/builder/7.4.1/*/builder-7.4.1.jar 2>/dev/null | head -n1 || true)}"
KEYSTORE="${KEYSTORE:-$REPO/keystore/ministro-debug.keystore}"

QT_DIR="${QT_DIR:-/opt/qt/6.7.3/android_arm64_v8a}"
QT_JAR="${QT_JAR:-$QT_DIR/jar/Qt6Android.jar}"
NDK_CXX="${NDK_CXX:-/opt/android-ndk-r25c/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android23-clang++}"
SDK_SRC="$REPO/SDK"

APP="$ROOT/app"
SRC="$APP/src/main"
OUT="$ROOT/out"
GEN="$OUT/gen"
CLASSES="$OUT/classes"
DEX="$OUT/dex"
STAGE="$OUT/stage"
OUT_DIST="$REPO/dist"
APK="$OUT_DIST/ministro-example-qt6_7-arm64-v8a.apk"

log() { echo "[INFO] $*"; }
die() { echo "[ERROR] $*" >&2; exit 1; }

case "${1:-}" in
    -h|--help)
        cat <<EOF
Usage: $(basename "$0") [options]

Options:
  --output-dir DIR   output directory, default <repo>/dist
  -h, --help         show this help
EOF
        exit 0 ;;
    --output-dir) OUT_DIST="${2:-}"; shift 2; APK="$OUT_DIST/ministro-example-qt6_7-arm64-v8a.apk" ;;
    --output-dir=*) OUT_DIST="${1#*=}"; shift; APK="$OUT_DIST/ministro-example-qt6_7-arm64-v8a.apk" ;;
    '') ;;
    *) die "unknown option: $1 (use --help)" ;;
esac

[ -x "$JAVA_HOME/bin/java" ] || die "Java not found at $JAVA_HOME"
[ -x "$JAVA_HOME/bin/javac" ] || die "javac not found at $JAVA_HOME"
[ -f "$PLATFORM" ] || die "android.jar not found at $PLATFORM"
[ -x "$BT/aapt2" ] || die "aapt2 not found at $BT"
[ -f "$D8_JAR" ] || die "D8 (R8 jar) not found; set D8_JAR"
[ -x "$BT/zipalign" ] || die "zipalign not found at $BT"
[ -f "$KEYSTORE" ] || die "keystore not found at $KEYSTORE"
[ -d "$QT_DIR" ] || die "Qt dir not found: $QT_DIR"
[ -f "$QT_JAR" ] || die "Qt Android Java jar not found: $QT_JAR"
[ -x "$NDK_CXX" ] || die "NDK compiler not found: $NDK_CXX"
[ -d "$SDK_SRC/org/kde/ministro" ] || die "SDK source not found: $SDK_SRC"

rm -rf "$OUT"
mkdir -p "$GEN" "$CLASSES" "$DEX" "$STAGE/lib/arm64-v8a" "$OUT/jni" "$OUT_DIST"

log "[1/7] compiling native example library"
"$NDK_CXX" -shared -fPIC -std=c++17 -O2 \
    -I"$QT_DIR/include" -I"$QT_DIR/include/QtCore" \
    "$SRC/jni/demo.cpp" \
    "$QT_DIR/lib/libQt6Core_arm64-v8a.so" \
    -Wl,-soname,libexample.so \
    -o "$OUT/jni/libexample.so"
log "native: $(readelf -d "$OUT/jni/libexample.so" | awk '/NEEDED/ {gsub(/[\[\]]/,""); print $5}' | tr '\n' ' ')"

log "[2/7] compiling resources"
"$BT/aapt2" compile --dir "$SRC/res" -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/resources.apk" -I "$PLATFORM" \
    --manifest "$SRC/AndroidManifest.xml" --java "$GEN" \
    --min-sdk-version 23 --target-sdk-version 24 \
    --auto-add-overlay "$OUT/res.zip"

log "[3/7] compiling Java (SDK source + example)"
find "$SDK_SRC/org/kde/ministro" "$SRC/java" "$GEN" -name '*.java' > "$OUT/sources.txt"
"$JAVA_HOME/bin/javac" -source 8 -target 8 -bootclasspath "$PLATFORM" \
    -classpath "$PLATFORM" -d "$CLASSES" @"$OUT/sources.txt"

log "[4/7] dexing (app classes + Qt6Android.jar)"
log "qt java jar: $QT_JAR"
"$JAVA_HOME/bin/java" -cp "$D8_JAR" com.android.tools.r8.D8 \
    --release --min-api 23 --lib "$PLATFORM" --output "$DEX" \
    $(find "$CLASSES" -name '*.class') "$QT_JAR"

log "[5/7] packaging"
cp "$OUT/resources.apk" "$OUT/unsigned.apk"
(cd "$DEX" && zip -q "$OUT/unsigned.apk" classes.dex)
cp -f "$OUT/jni/libexample.so" "$STAGE/lib/arm64-v8a/libexample.so"
(cd "$STAGE" && zip -q -r "$OUT/unsigned.apk" lib)
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

log "[6/7] signing with $KEYSTORE"
cp -f "$OUT/aligned.apk" "$APK"
"$JAVA_HOME/bin/jarsigner" -keystore "$KEYSTORE" \
    -storepass android -keypass android \
    -sigalg SHA256withRSA -digestalg SHA-256 \
    "$APK" androiddebugkey >/dev/null
"$JAVA_HOME/bin/jarsigner" -verify "$APK" >/dev/null || die "signature verification failed"

log "[7/7] summary"
"$BT/aapt2" dump badging "$APK" | grep -E '^(package:|sdkVersion:|targetSdkVersion:|launchable-activity:)' | while IFS= read -r line; do
    log "apk: $line"
done
log "apk: $APK"
log "apk size: $(stat -c %s "$APK")"
log "apk sha256: $(sha256sum "$APK" | awk '{print $1}')"
log "libs in apk:"
unzip -l "$APK" | awk '/lib\/.*\.so$/ {print "[INFO]   " $4}'
log "done"
