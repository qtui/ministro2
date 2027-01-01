#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

QT_DIR="${QT_DIR:-/opt/qt/6.7.3/android_arm64_v8a}"
ABI="${ABI:-arm64-v8a}"
LIBCXX="${LIBCXX:-}"
OUT_LIBS="${OUT_LIBS:-$ROOT/libs}"
OUT_ASSETS="${OUT_ASSETS:-$ROOT/assets/qml}"

log()  { echo "[INFO] $*"; }
warn() { echo "[WARN] $*" >&2; }
die()  { echo "[ERROR] $*" >&2; exit 1; }

usage() {
    cat <<EOF
Usage: $(basename "$0") [options]

Options:
  --qt-dir DIR       Qt for Android install dir (default: $QT_DIR)
  --abi ABI          target ABI (default: $ABI)
  --libcxx FILE      libc++_shared.so path (default: keep existing or NDK r26b)
  --libs-dir DIR     output vendor libs dir (default: Provider/libs)
  --assets-dir DIR   output QML assets dir (default: Provider/assets/qml)
  -h, --help         show this help
EOF
}

while [ $# -gt 0 ]; do
    case "$1" in
        --qt-dir) QT_DIR="${2:-}"; shift 2 ;;
        --qt-dir=*) QT_DIR="${1#*=}"; shift ;;
        --abi) ABI="${2:-}"; shift 2 ;;
        --abi=*) ABI="${1#*=}"; shift ;;
        --libcxx) LIBCXX="${2:-}"; shift 2 ;;
        --libcxx=*) LIBCXX="${1#*=}"; shift ;;
        --libs-dir) OUT_LIBS="${2:-}"; shift 2 ;;
        --libs-dir=*) OUT_LIBS="${1#*=}"; shift ;;
        --assets-dir) OUT_ASSETS="${2:-}"; shift 2 ;;
        --assets-dir=*) OUT_ASSETS="${1#*=}"; shift ;;
        -h|--help) usage; exit 0 ;;
        *) die "unknown option: $1 (use --help)" ;;
    esac
done

[ -d "$QT_DIR" ] || die "Qt dir not found: $QT_DIR"
[ -d "$QT_DIR/lib" ] || die "Qt lib dir not found: $QT_DIR/lib"
[ -d "$QT_DIR/qml" ] || die "Qt qml dir not found: $QT_DIR/qml"
[ -d "$QT_DIR/plugins" ] || die "Qt plugins dir not found: $QT_DIR/plugins"
command -v readelf >/dev/null || die "readelf not found"

if [ -z "$LIBCXX" ]; then
    if [ -e "$OUT_LIBS/libc++_shared.so" ]; then
        LIBCXX="$(readlink -f "$OUT_LIBS/libc++_shared.so")"
    elif [ -f /opt/android-ndk-r26b/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so ]; then
        LIBCXX=/opt/android-ndk-r26b/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so
    else
        die "libc++_shared.so not found; pass --libcxx FILE"
    fi
fi
[ -f "$LIBCXX" ] || die "libc++_shared.so not found: $LIBCXX"

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
CAND="$TMP/libs"
QML_MAP="$TMP/qml-map.tsv"
mkdir -p "$CAND"
: > "$QML_MAP"

link_lib() {
    local src="$1"
    local base abs
    base="$(basename "$src")"
    abs="$(readlink -f "$src")"
    if [ -e "$CAND/$base" ] || [ -L "$CAND/$base" ]; then
        die "duplicate library basename: $base"
    fi
    ln -s "$abs" "$CAND/$base"
}

log "qt dir: $QT_DIR"
log "abi: $ABI"
log "libc++_shared.so: $LIBCXX"

for f in "$QT_DIR"/lib/libQt[0-9]*_*.so; do
    [ -e "$f" ] || continue
    link_lib "$f"
done
ln -s "$LIBCXX" "$CAND/libc++_shared.so"

while IFS= read -r -d '' f; do
    link_lib "$f"
done < <(find "$QT_DIR/plugins" -type f -name '*.so' -print0 | sort -z)

while IFS= read -r -d '' f; do
    base="$(basename "$f")"
    rel="${f#"$QT_DIR/qml/"}"
    moddir="$(dirname "$rel")"
    printf '%s\t%s\n' "$moddir" "$base" >> "$QML_MAP"
    link_lib "$f"
done < <(find "$QT_DIR/qml" -type f -name '*.so' -print0 | sort -z)

is_system_lib() {
    case "$1" in
        libc.so|libm.so|libdl.so|liblog.so|libz.so) return 0 ;;
        libGLESv2.so|libEGL.so|libGLESv3.so) return 0 ;;
        libandroid.so|libjnigraphics.so|libOpenSLES.so) return 0 ;;
        libcamera2ndk.so|libmediandk.so|libaaudio.so) return 0 ;;
        libvulkan.so|libOpenMAXAL.so|libneon.so|libstdc++.so) return 0 ;;
        *) return 1 ;;
    esac
}

# Drop libraries whose DT_NEEDED dependencies are not available.
removed=1
while [ "$removed" = "1" ]; do
    removed=0
    for f in "$CAND"/*.so; do
        [ -e "$f" ] || [ -L "$f" ] || continue
        base="$(basename "$f")"
        deps="$(readelf -d "$f" 2>/dev/null | awk '/NEEDED/ {gsub(/[\[\]]/,""); print $5}')"
        for dep in $deps; do
            if ! is_system_lib "$dep" && [ ! -e "$CAND/$dep" ]; then
                warn "exclude $base (missing $dep)"
                rm -f "$f"
                removed=1
                break
            fi
        done
    done
done

mkdir -p "$OUT_LIBS"
find "$OUT_LIBS" -maxdepth 1 \( -type f -o -type l \) -name '*.so' -delete
for f in "$CAND"/*.so; do
    [ -L "$f" ] || continue
    base="$(basename "$f")"
    ln -s "$(readlink "$f")" "$OUT_LIBS/$base"
done

rm -rf "$OUT_ASSETS"
mkdir -p "$OUT_ASSETS"
cp -a "$QT_DIR/qml/." "$OUT_ASSETS/"
find "$OUT_ASSETS" -name '*.so' -delete

# Remove QML modules whose plugin .so was excluded.
while IFS=$'\t' read -r moddir base; do
    if [ ! -e "$CAND/$base" ]; then
        warn "exclude QML module $moddir (missing $base)"
        rm -rf "$OUT_ASSETS/$moddir"
    fi
done < "$QML_MAP"
find "$OUT_ASSETS" -type d -empty -delete

lib_count="$(find "$OUT_LIBS" -maxdepth 1 -type l -name '*.so' | wc -l)"
asset_count="$(find "$OUT_ASSETS" -type f | wc -l)"
log "collected libs: $lib_count -> $OUT_LIBS"
log "collected QML assets: $asset_count -> $OUT_ASSETS"
log "done"
