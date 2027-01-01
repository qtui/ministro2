#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

QSkinny_DIR="${QSkinny_DIR:-/opt/qt/qskinny-arm64}"
OUT_LIBS="${OUT_LIBS:-$ROOT/libs}"

log()  { echo "[INFO] $*"; }
die()  { echo "[ERROR] $*" >&2; exit 1; }

usage() {
    cat <<EOF
Usage: $(basename "$0") [options]

Options:
  --qskinny-dir DIR  QSkinny install dir (default: $QSkinny_DIR)
  --libs-dir DIR     output vendor libs dir (default: Provider/libs)
  -h, --help         show this help
EOF
}

while [ $# -gt 0 ]; do
    case "$1" in
        --qskinny-dir) QSkinny_DIR="${2:-}"; shift 2 ;;
        --qskinny-dir=*) QSkinny_DIR="${1#*=}"; shift ;;
        --libs-dir) OUT_LIBS="${2:-}"; shift 2 ;;
        --libs-dir=*) OUT_LIBS="${1#*=}"; shift ;;
        -h|--help) usage; exit 0 ;;
        *) die "unknown option: $1 (use --help)" ;;
    esac
done

[ -d "$QSkinny_DIR" ] || die "QSkinny dir not found: $QSkinny_DIR"
mkdir -p "$OUT_LIBS"

link_qsk() {
    local name="$1"
    local src="$2"
    [ -f "$src" ] || die "missing QSkinny library: $src"
    ln -sfn "$src" "$OUT_LIBS/$name"
    log "link: $name -> $src"
}

link_qsk libqskinny_arm64-v8a.so \
    "$QSkinny_DIR/lib/qskinny/libqskinny_arm64-v8a.so"
link_qsk libqskqmlexport_arm64-v8a.so \
    "$QSkinny_DIR/lib/qskinny/libqskqmlexport_arm64-v8a.so"
link_qsk libqskinputcontext_arm64-v8a.so \
    "$QSkinny_DIR/lib/qskinny/plugins/platforminputcontexts/libqskinputcontext_arm64-v8a.so"
link_qsk libfluent2skin_arm64-v8a.so \
    "$QSkinny_DIR/lib/qskinny/plugins/skins/libfluent2skin_arm64-v8a.so"
link_qsk libfusionskin_arm64-v8a.so \
    "$QSkinny_DIR/lib/qskinny/plugins/skins/libfusionskin_arm64-v8a.so"
link_qsk libmaterial3skin_arm64-v8a.so \
    "$QSkinny_DIR/lib/qskinny/plugins/skins/libmaterial3skin_arm64-v8a.so"

log "done"
