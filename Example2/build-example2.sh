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
QT_QUICK_JAR="${QT_QUICK_JAR:-$QT_DIR/jar/Qt6AndroidQuick.jar}"
QT_APP_JAVA="${QT_APP_JAVA:-$QT_DIR/src/android/java/src/org/qtproject/qt/android/bindings/QtApplication.java}"
QTLOADER_PATCH="${QTLOADER_PATCH:-$REPO/SDK/qt/6.7.3/QtLoader.java}"
RCC="${RCC:-/opt/qt/6.7.3/gcc_64/libexec/rcc}"
MOC="${MOC:-/opt/qt/6.7.3/gcc_64/libexec/moc}"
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
APK="$OUT_DIST/ministro-example2-qt6_7-arm64-v8a.apk"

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
    --output-dir) OUT_DIST="${2:-}"; shift 2; APK="$OUT_DIST/ministro-example2-qt6_7-arm64-v8a.apk" ;;
    --output-dir=*) OUT_DIST="${1#*=}"; shift; APK="$OUT_DIST/ministro-example2-qt6_7-arm64-v8a.apk" ;;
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
[ -f "$QT_JAR" ] || die "Qt6Android.jar not found: $QT_JAR"
[ -f "$QT_QUICK_JAR" ] || die "Qt6AndroidQuick.jar not found: $QT_QUICK_JAR"
[ -f "$QT_APP_JAVA" ] || die "QtApplication.java not found: $QT_APP_JAVA"
[ -f "$QTLOADER_PATCH" ] || die "QtLoader patch not found: $QTLOADER_PATCH"
[ -x "$RCC" ] || die "rcc not found: $RCC"
[ -x "$MOC" ] || die "moc not found: $MOC"
[ -x "$NDK_CXX" ] || die "NDK compiler not found: $NDK_CXX"
[ -d "$SDK_SRC/org/kde/ministro" ] || die "SDK source not found: $SDK_SRC"

rm -rf "$OUT"
mkdir -p "$GEN" "$CLASSES" "$DEX" "$STAGE/lib/arm64-v8a" "$OUT/jni" "$OUT_DIST"

log "[1/8] compiling QML resources"
(cd "$SRC/jni" && "$RCC" --no-zstd --name example2 example2.qrc -o "$OUT/qrc_main.cpp")

log "[2/8] compiling native main library"
"$MOC" "$SRC/jni/qtinfohandler.h" -o "$OUT/moc_qtinfohandler.cpp"
"$NDK_CXX" -shared -fPIC -std=c++17 -O2 \
    -I"$SRC/jni" \
    -I"$QT_DIR/include" -I"$QT_DIR/include/QtCore" \
    -I"$QT_DIR/include/QtGui" -I"$QT_DIR/include/QtWidgets" \
    -I"$QT_DIR/include/QtQml" -I"$QT_DIR/include/QtQuick" \
    "$SRC/jni/main.cpp" "$SRC/jni/qtinfohandler.cpp" \
    "$OUT/moc_qtinfohandler.cpp" "$OUT/qrc_main.cpp" \
    "$QT_DIR/lib/libQt6Core_arm64-v8a.so" \
    "$QT_DIR/lib/libQt6Gui_arm64-v8a.so" \
    "$QT_DIR/lib/libQt6Widgets_arm64-v8a.so" \
    "$QT_DIR/lib/libQt6Qml_arm64-v8a.so" \
    "$QT_DIR/lib/libQt6Quick_arm64-v8a.so" \
    -Wl,-soname,libexample2_arm64-v8a.so \
    -o "$OUT/jni/libexample2_arm64-v8a.so"
log "native: $(readelf -d "$OUT/jni/libexample2_arm64-v8a.so" | awk '/NEEDED/ {gsub(/[\[\]]/,""); print $5}' | tr '\n' ' ')"

log "[3/8] compiling resources"
"$BT/aapt2" compile --dir "$SRC/res" -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/resources.apk" -I "$PLATFORM" \
    --manifest "$SRC/AndroidManifest.xml" --java "$GEN" \
    --min-sdk-version 23 --target-sdk-version 24 \
    --auto-add-overlay "$OUT/res.zip"

log "[4/8] compiling Java (SDK + example2 + QtApplication + patched QtLoader)"
find "$SDK_SRC/org/kde/ministro" "$SRC/java" "$GEN" -name '*.java' > "$OUT/sources.txt"
echo "$QT_APP_JAVA" >> "$OUT/sources.txt"
echo "$QTLOADER_PATCH" >> "$OUT/sources.txt"
"$JAVA_HOME/bin/javac" -source 8 -target 8 -bootclasspath "$PLATFORM" \
    -classpath "$PLATFORM:$QT_JAR:$QT_QUICK_JAR" -d "$CLASSES" @"$OUT/sources.txt"

log "[5/8] dexing (app classes + Qt Android jars, patched QtLoader)"
QT_JAR_PATCHED="$OUT/Qt6Android-patched.jar"
cp "$QT_JAR" "$QT_JAR_PATCHED"
zip -q -d "$QT_JAR_PATCHED" 'org/qtproject/qt/android/QtLoader.class'
log "qt jars: $QT_JAR_PATCHED $QT_QUICK_JAR"
"$JAVA_HOME/bin/java" -cp "$D8_JAR" com.android.tools.r8.D8 \
    --release --min-api 23 --lib "$PLATFORM" --output "$DEX" \
    $(find "$CLASSES" -name '*.class') "$QT_JAR_PATCHED" "$QT_QUICK_JAR"

log "[6/8] packaging"
cp "$OUT/resources.apk" "$OUT/unsigned.apk"
(cd "$DEX" && zip -q "$OUT/unsigned.apk" classes.dex)
cp -f "$OUT/jni/libexample2_arm64-v8a.so" "$STAGE/lib/arm64-v8a/libexample2_arm64-v8a.so"
(cd "$STAGE" && zip -q -r "$OUT/unsigned.apk" lib)
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

log "[7/8] signing with $KEYSTORE"
cp -f "$OUT/aligned.apk" "$APK"
"$JAVA_HOME/bin/jarsigner" -keystore "$KEYSTORE" \
    -storepass android -keypass android \
    -sigalg SHA256withRSA -digestalg SHA-256 \
    "$APK" androiddebugkey >/dev/null
"$JAVA_HOME/bin/jarsigner" -verify "$APK" >/dev/null || die "signature verification failed"

log "[8/8] summary"
"$BT/aapt2" dump badging "$APK" | grep -E '^(package:|sdkVersion:|targetSdkVersion:|launchable-activity:)' | while IFS= read -r line; do
    log "apk: $line"
done
log "apk: $APK"
log "apk size: $(stat -c %s "$APK")"
log "apk sha256: $(sha256sum "$APK" | awk '{print $1}')"
log "libs in apk:"
unzip -l "$APK" | awk '/lib\/.*\.so$/ {print "[INFO]   " $4}'
log "done"
