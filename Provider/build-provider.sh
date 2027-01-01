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

log()  { echo "[INFO] $*"; }
warn() { echo "[WARN] $*" >&2; }
die()  { echo "[ERROR] $*" >&2; exit 1; }

usage() {
    cat <<EOF
Usage: $(basename "$0") [options]

Options:
  --libs DIR          directory containing Qt .so files, flat no subdirs (default: Provider/libs)
  --qt-version X.Y.Z  expected Qt version (default: auto-detect from libQt*Core)
  --revision N        provider revision, default 1
  --abi ABI           expected Android ABI (default: auto-detect from ELF; common: armeabi-v7a, arm64-v8a, x86, x86_64)
  --output-dir DIR    output directory, default <repo>/dist
  --no-index          do not regenerate providers.json
  -h, --help          show this help
EOF
}

LIBS_DIR="${LIBS_DIR:-}"
EXPECT_QT_VERSION="${QT_VERSION:-}"
EXPECT_ABI="${ABI:-}"
REVISION="${REVISION:-1}"
OUT_DIST="${OUT_DIST:-$REPO/dist}"
DO_INDEX=1

while [ $# -gt 0 ]; do
    case "$1" in
        --libs) LIBS_DIR="${2:-}"; shift 2 ;;
        --libs=*) LIBS_DIR="${1#*=}"; shift ;;
        --qt-version) EXPECT_QT_VERSION="${2:-}"; shift 2 ;;
        --qt-version=*) EXPECT_QT_VERSION="${1#*=}"; shift ;;
        --revision) REVISION="${2:-}"; shift 2 ;;
        --revision=*) REVISION="${1#*=}"; shift ;;
        --abi) EXPECT_ABI="${2:-}"; shift 2 ;;
        --abi=*) EXPECT_ABI="${1#*=}"; shift ;;
        --output-dir) OUT_DIST="${2:-}"; shift 2 ;;
        --output-dir=*) OUT_DIST="${1#*=}"; shift ;;
        --no-index) DO_INDEX=0; shift ;;
        -h|--help) usage; exit 0 ;;
        *) die "unknown option: $1 (use --help)" ;;
    esac
done

[ -x "$JAVA_HOME/bin/java" ] || die "Java not found at $JAVA_HOME"
[ -x "$JAVA_HOME/bin/javac" ] || die "javac not found at $JAVA_HOME"
[ -f "$PLATFORM" ] || die "android.jar not found at $PLATFORM"
[ -x "$BT/aapt2" ] || die "aapt2 not found at $BT"
[ -f "$D8_JAR" ] || die "D8 (R8 jar) not found; set D8_JAR"
[ -x "$BT/zipalign" ] || die "zipalign not found at $BT"
[ -f "$KEYSTORE" ] || die "keystore not found at $KEYSTORE"
command -v readelf >/dev/null || die "readelf not found"
command -v strings >/dev/null || die "strings not found"

# Default libs dir: <repo>/Provider/libs (flat, no subdirectories)
LIBS_DIR="${LIBS_DIR:-$ROOT/libs}"
[ -d "$LIBS_DIR" ] || die "libs dir not found: $LIBS_DIR"
LIBS_DIR="$(cd "$LIBS_DIR" && pwd)"
log "libs dir: $LIBS_DIR"
ls "$LIBS_DIR"/*.so >/dev/null 2>&1 || die "no .so found in $LIBS_DIR"

# Locate Qt core library (major version is arbitrary, e.g. 5, 6, 7, ...)
CORE_SO=""
for f in "$LIBS_DIR"/libQt[0-9]*Core*.so; do
    [ -e "$f" ] || continue
    base="$(basename "$f")"
    major="${base#libQt}"
    major="${major%%Core*}"
    case "$major" in
        ''|*[!0-9]*) die "unexpected Qt core filename: $base" ;;
    esac
    if [ -n "$CORE_SO" ]; then
        die "multiple Qt core libraries found: $(basename "$CORE_SO"), $base"
    fi
    CORE_SO="$f"
    QT_MAJOR="$major"
done
[ -n "$CORE_SO" ] || die "libQt<major>Core*.so not found in $LIBS_DIR"

# Auto-detect Qt version (must match major from filename)
DETECTED_VERSION="$(strings "$CORE_SO" | grep -E "^${QT_MAJOR}\.[0-9]+\.[0-9]+$" | sort -u | head -n1 || true)"
[ -n "$DETECTED_VERSION" ] || die "cannot detect Qt version from $(basename "$CORE_SO")"
QT_VERSION="$DETECTED_VERSION"
if [ -n "$EXPECT_QT_VERSION" ] && [ "$EXPECT_QT_VERSION" != "$QT_VERSION" ]; then
    die "Qt version mismatch: expected $EXPECT_QT_VERSION, detected $QT_VERSION"
fi
log "detect version: $QT_VERSION (from $(basename "$CORE_SO"))"

# Check other Qt libs for a conflicting version marker
for f in "$LIBS_DIR"/libQt[0-9]*.so; do
    [ -e "$f" ] || continue
    v="$(strings "$f" | grep -E "^${QT_MAJOR}\.[0-9]+\.[0-9]+$" | sort -u | tr '\n' ' ' | sed 's/ *$//' || true)"
    [ -n "$v" ] || continue
    for item in $v; do
        [ "$item" = "$QT_VERSION" ] || die "Qt version mismatch: $(basename "$f") has $item, expected $QT_VERSION"
    done
done
log "version check: $(basename "$CORE_SO")=$QT_VERSION, other libs consistent"

# Auto-detect arch from ELF headers
detect_elf_arch() {
    local f="$1"
    local class machine
    class="$(readelf -h "$f" 2>/dev/null | awk -F: '/Class:/ {gsub(/^ +/,"",$2); print $2}')"
    machine="$(readelf -h "$f" 2>/dev/null | awk -F: '/Machine:/ {gsub(/^ +/,"",$2); print $2}')"
    case "$machine" in
        AArch64) echo "ELF64|AArch64|arm64-v8a|aarch64" ;;
        ARM) echo "ELF32|ARM|armeabi-v7a|armv7" ;;
        "Advanced Micro Devices X86-64") echo "ELF64|X86-64|x86_64|x86_64" ;;
        "Intel 80386") echo "ELF32|I386|x86|i386" ;;
        *) echo "?|$machine|?|?" ;;
    esac
}
IFS='|' read -r _ CORE_MACHINE CORE_ABI CORE_ARCH <<<"$(detect_elf_arch "$CORE_SO")"
[ "$CORE_ABI" != "?" ] || die "unsupported ELF machine for $(basename "$CORE_SO"): $CORE_MACHINE"
log "detect arch: $CORE_ARCH ($CORE_MACHINE, from $(basename "$CORE_SO"))"
log "detect abi: $CORE_ABI"
if [ -n "$EXPECT_ABI" ] && [ "$EXPECT_ABI" != "$CORE_ABI" ]; then
    die "ABI mismatch: expected $EXPECT_ABI, detected $CORE_ABI"
fi
ABI="$CORE_ABI"

# Verify every .so has the same ELF architecture and Qt filename suffix matches
for f in "$LIBS_DIR"/*.so; do
    IFS='|' read -r _ machine abi arch <<<"$(detect_elf_arch "$f")"
    if [ "$abi" != "?" ] && [ "$abi" != "$ABI" ]; then
        die "ELF arch mismatch: $(basename "$f") is $arch ($machine), expected $ABI"
    fi
    base="$(basename "$f")"
    case "$base" in
        *"_${ABI}.so") ;;
        libQt[0-9]*_*.so)
            die "filename suffix mismatch: $base does not match detected ABI $ABI"
            ;;
    esac
done
log "arch check: all .so ELF arch and filename suffix match $ABI"

# Parse Qt version numbers
IFS='.' read -r QT_MAJOR QT_MINOR QT_PATCH <<<"$QT_VERSION"
[ -n "${QT_PATCH:-}" ] || die "unexpected Qt version format: $QT_VERSION"

case "$ABI" in
    armeabi-v7a) ABI_ID=1 ;;
    arm64-v8a)   ABI_ID=2 ;;
    x86)         ABI_ID=3 ;;
    x86_64)      ABI_ID=4 ;;
    *) die "unknown ABI: $ABI" ;;
esac

if [ "$QT_MAJOR" -le 5 ]; then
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

log "package: $PACKAGE"
log "versionName: $VERSION_NAME"
log "versionCode: $VERSION_CODE (base $BASE * 10 + abi $ABI_ID)"
log "minSdk: $MIN_SDK  targetSdk: $TARGET_SDK"
for f in "$LIBS_DIR"/*.so; do
    log "lib: $(basename "$f")"
done

APP="$ROOT/app"
SRC="$APP/src/main"
OUT="$ROOT/out"
GEN="$OUT/gen"
CLASSES="$OUT/classes"
DEX="$OUT/dex"
STAGE="$OUT/stage"

rm -rf "$OUT"
mkdir -p "$GEN" "$CLASSES" "$DEX" "$STAGE/lib/$ABI" "$OUT_DIST"

log "[1/6] preparing manifest"
sed -e "s/@PACKAGE@/$PACKAGE/g" \
    -e "s/@VERSION_CODE@/$VERSION_CODE/g" \
    -e "s/@VERSION_NAME@/$VERSION_NAME/g" \
    -e "s/@MIN_SDK@/$MIN_SDK/g" \
    "$SRC/AndroidManifest.xml.in" > "$OUT/AndroidManifest.xml"

log "[2/6] compiling resources"
"$BT/aapt2" compile --dir "$SRC/res" -o "$OUT/res.zip"
AAPT_ASSETS=()
if [ -d "$ROOT/assets" ]; then
    AAPT_ASSETS=(-A "$ROOT/assets")
    log "assets: $ROOT/assets"
fi
"$BT/aapt2" link -o "$OUT/resources.apk" -I "$PLATFORM" \
    --manifest "$OUT/AndroidManifest.xml" --java "$GEN" \
    --custom-package org.kde.ministro.provider \
    --min-sdk-version "$MIN_SDK" --target-sdk-version "$TARGET_SDK" \
    "${AAPT_ASSETS[@]}" \
    --auto-add-overlay "$OUT/res.zip"

log "[3/6] compiling Java"
find "$SRC/java" "$GEN" -name '*.java' > "$OUT/sources.txt"
"$JAVA_HOME/bin/javac" -source 8 -target 8 -bootclasspath "$PLATFORM" \
    -classpath "$PLATFORM" -d "$CLASSES" @"$OUT/sources.txt"

log "[4/6] dexing"
"$JAVA_HOME/bin/java" -cp "$D8_JAR" com.android.tools.r8.D8 \
    --release --min-api "$MIN_SDK" --lib "$PLATFORM" --output "$DEX" \
    $(find "$CLASSES" -name '*.class')

log "[5/6] packaging"
cp "$OUT/resources.apk" "$OUT/unsigned.apk"
(cd "$DEX" && zip -q "$OUT/unsigned.apk" classes.dex)
cp -f "$LIBS_DIR"/*.so "$STAGE/lib/$ABI/"
(cd "$STAGE" && zip -q -r "$OUT/unsigned.apk" lib)
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

log "[6/6] signing with $KEYSTORE"
APK="$OUT_DIST/$FILE_NAME"
cp -f "$OUT/aligned.apk" "$APK"
"$JAVA_HOME/bin/jarsigner" -keystore "$KEYSTORE" \
    -storepass android -keypass android \
    -sigalg SHA256withRSA -digestalg SHA-256 \
    "$APK" androiddebugkey >/dev/null

"$JAVA_HOME/bin/jarsigner" -verify "$APK" >/dev/null || die "signature verification failed"

"$BT/aapt2" dump badging "$APK" | grep -E '^(package:|sdkVersion:|targetSdkVersion:|launchable-activity:)' | while IFS= read -r line; do
    log "apk: $line"
done

SHA256=$(sha256sum "$APK" | awk '{print $1}')
SIZE=$(stat -c %s "$APK")
log "apk: $APK"
log "apk size: $SIZE"
log "apk sha256: $SHA256"

log "writing index fragment"
LIBS_JSON=""
for so in "$LIBS_DIR"/*.so; do
    base="$(basename "$so")"
    if [ -z "$LIBS_JSON" ]; then
        LIBS_JSON="    \"$base\""
    else
        LIBS_JSON="$LIBS_JSON,\n    \"$base\""
    fi
done

INDEX="$OUT_DIST/index-${NAME}-${ABI}.json"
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
log "index fragment: $INDEX"

if [ "$DO_INDEX" = "1" ]; then
    INDEX_DIR="$OUT_DIST" OUTPUT="$OUT_DIST/providers.json" "$ROOT/make-index.sh" >/dev/null
    COUNT="$(jq '.providers | length' "$OUT_DIST/providers.json")"
    log "providers.json: $OUT_DIST/providers.json ($COUNT provider)"
fi

log "done"
