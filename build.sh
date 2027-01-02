#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

export JAVA_HOME="${JAVA_HOME:-/opt/jdk-17.0.13+11}"
export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-/opt/android-ndk-r18b}"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"

SDK="$ANDROID_HOME"
BT="$SDK/build-tools/34.0.0"
PLATFORM="$SDK/platforms/android-33/android.jar"
FRAMEWORK_AIDL="$SDK/platforms/android-33/framework.aidl"
APP="$ROOT/Ministro/app"
SRC="$APP/src/main"
OUT="$ROOT/build-manual"
GEN="$OUT/gen"
CLASSES="$OUT/classes"
DEX="$OUT/dex"
KEYSTORE="$ROOT/keystore/ministro-debug.keystore"
APK="$ROOT/dist/ministro-shell-debug.apk"
D8_JAR="${D8_JAR:-$(ls "$HOME"/.gradle/caches/modules-2/files-2.1/com.android.tools.build/builder/7.4.1/*/builder-7.4.1.jar 2>/dev/null | head -n1 || true)}"

JNI_DIR="$SRC/jni"
JNI_LIBS_OUT32="$OUT/lib32"
JNI_LIBS_OUT64="$OUT/lib64"
JNI_LIBS_OUT="$OUT/lib"
JNI_OBJ_OUT="$OUT/ndk/obj"

fail() { echo "ERROR: $*" >&2; exit 1; }

[ -x "$JAVA_HOME/bin/java" ] || fail "Java not found at $JAVA_HOME"
[ -x "$JAVA_HOME/bin/javac" ] || fail "javac not found at $JAVA_HOME"
[ -f "$PLATFORM" ] || fail "android.jar not found at $PLATFORM"
[ -x "$BT/aapt2" ] || fail "aapt2 not found at $BT"
[ -f "$D8_JAR" ] || fail "D8 (R8 jar) not found; set D8_JAR"
[ -x "$BT/zipalign" ] || fail "zipalign not found at $BT"
[ -x "$ANDROID_NDK_HOME/ndk-build" ] || fail "ndk-build not found at $ANDROID_NDK_HOME"

rm -rf "$OUT"
mkdir -p "$GEN" "$CLASSES" "$DEX" "$JNI_LIBS_OUT" "$ROOT/dist"

echo "==> [1/7] preparing manifest"
# aapt2 needs the package attribute even though AGP 8 takes it from namespace.
sed 's/<manifest /<manifest package="org.kde.necessitas.ministro" /' \
    "$SRC/AndroidManifest.xml" \
  | sed 's/<application /<application android:extractNativeLibs="true" /' \
  > "$OUT/AndroidManifest.xml"

echo "==> [2/7] building libministro.so (serial)"
# 32-bit ABIs: keep compatibility with the oldest platform supported by NDK r18b (16).
"$ANDROID_NDK_HOME/ndk-build" -C "$SRC/jni" \
    APP_ABI="armeabi-v7a x86" APP_PLATFORM=android-16 \
    NDK_OUT="$JNI_OBJ_OUT" NDK_LIBS_OUT="$JNI_LIBS_OUT32" -j1
# 64-bit ABIs: API 21 is the minimum for arm64-v8a/x86_64.
"$ANDROID_NDK_HOME/ndk-build" -C "$SRC/jni" \
    APP_ABI="arm64-v8a x86_64" APP_PLATFORM=android-21 \
    NDK_OUT="$JNI_OBJ_OUT" NDK_LIBS_OUT="$JNI_LIBS_OUT64" -j1
cp -r "$JNI_LIBS_OUT32/." "$JNI_LIBS_OUT/"
cp -r "$JNI_LIBS_OUT64/." "$JNI_LIBS_OUT/"

echo "==> [3/7] generating AIDL"
"$BT/aidl" --lang=java -p "$FRAMEWORK_AIDL" -I "$SRC/aidl" -o "$GEN" \
    "$SRC/aidl/org/kde/necessitas/ministro/IMinistroCallback.aidl" \
    "$SRC/aidl/org/kde/necessitas/ministro/IMinistro.aidl"

echo "==> [4/7] compiling resources"
"$BT/aapt2" compile --dir "$SRC/res" -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/resources.apk" -I "$PLATFORM" \
    --manifest "$OUT/AndroidManifest.xml" --java "$GEN" \
    --target-sdk-version 24 --auto-add-overlay "$OUT/res.zip"

echo "==> [5/7] compiling Java"
find "$SRC/java" "$GEN" -name '*.java' > "$OUT/sources.txt"
printf '%s\n' \
    "$ROOT/SDK/org/kde/ministro/QtProvider.java" \
    "$ROOT/SDK/org/kde/ministro/QtProviderInfo.java" \
    "$ROOT/SDK/org/kde/ministro/QtProviderHealth.java" \
    "$ROOT/SDK/org/kde/ministro/QtProviderAssets.java" \
    "$ROOT/SDK/org/kde/ministro/QtProviderInfoActivity.java" \
    "$ROOT/SDK/org/kde/ministro/QtProviderReport.java" \
    "$ROOT/SDK/org/kde/ministro/QtElfInspector.java" \
    "$ROOT/SDK/org/kde/ministro/QtRuntimeCheck.java" \
    >> "$OUT/sources.txt"
"$JAVA_HOME/bin/javac" -source 8 -target 8 -bootclasspath "$PLATFORM" \
    -classpath "$PLATFORM" -d "$CLASSES" @"$OUT/sources.txt"

echo "==> [6/7] dexing"
"$JAVA_HOME/bin/java" -cp "$D8_JAR" com.android.tools.r8.D8 \
    --release --min-api 4 --lib "$PLATFORM" --output "$DEX" \
    $(find "$CLASSES" -name '*.class')

echo "==> [7/7] packaging and signing"
cp "$OUT/resources.apk" "$OUT/unsigned.apk"
(cd "$DEX" && zip -q "$OUT/unsigned.apk" classes.dex)
(cd "$OUT" && zip -q -r "$OUT/unsigned.apk" lib)
if [ -d "$SRC/assets" ]; then
    (cd "$SRC" && zip -q -r "$OUT/unsigned.apk" assets)
fi
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

if [ ! -f "$KEYSTORE" ]; then
    "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KEYSTORE" \
        -storepass android -keypass android -alias androiddebugkey \
        -dname "CN=Android Debug,O=Android,C=US" \
        -keyalg RSA -keysize 2048 -validity 10000
fi

cp -f "$OUT/aligned.apk" "$APK"
"$JAVA_HOME/bin/jarsigner" -keystore "$KEYSTORE" \
    -storepass android -keypass android \
    -sigalg SHA256withRSA -digestalg SHA-256 \
    "$APK" androiddebugkey

"$BT/aapt2" dump badging "$APK" | sed -n '1,5p'
"$JAVA_HOME/bin/jarsigner" -verify "$APK" >/dev/null && echo "signature: OK"
echo "==> done: $APK"
