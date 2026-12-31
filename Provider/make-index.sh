#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO="$(cd "$ROOT/.." && pwd)"

INDEX_DIR="${INDEX_DIR:-$REPO/dist}"
OUTPUT="${OUTPUT:-$REPO/dist/providers.json}"
SCHEMA_VERSION="${SCHEMA_VERSION:-1}"
PROVIDER_PKG_REGEX="${PROVIDER_PKG_REGEX:-^org\.kde\.ministro\.provider\.qt[0-9]+_[0-9]+$}"
EXCLUDE_PACKAGES="${EXCLUDE_PACKAGES:-}"

fail() { echo "ERROR: $*" >&2; exit 1; }
command -v jq >/dev/null || fail "jq not found"

shopt -s nullglob
FRAGMENTS=("$INDEX_DIR"/index-*.json)
[ "${#FRAGMENTS[@]}" -gt 0 ] || fail "no index-*.json in $INDEX_DIR"

TMP="$(mktemp)"
trap 'rm -f "$TMP"' EXIT

for f in "${FRAGMENTS[@]}"; do
    pkg="$(jq -r '.package // empty' "$f")"
    [ -n "$pkg" ] || { echo "skip (no package): $f" >&2; continue; }

    if ! [[ "$pkg" =~ $PROVIDER_PKG_REGEX ]]; then
        echo "skip (not provider package): $f ($pkg)" >&2
        continue
    fi

    skip=0
    for ex in $EXCLUDE_PACKAGES; do
        [ "$pkg" = "$ex" ] && skip=1
    done
    if [ "$skip" = "1" ]; then
        echo "skip (excluded): $f ($pkg)" >&2
        continue
    fi

    for key in name package qt_version qt_version_hex version_code revision \
               abi file_name download_url sha256 file_size libraries; do
        jq -e "has(\"$key\")" "$f" >/dev/null || fail "$f: missing field $key"
    done

    jq -c '.' "$f" >> "$TMP"
done

[ -s "$TMP" ] || fail "no provider entries after filtering"

jq -s --argjson schema "$SCHEMA_VERSION" \
      --arg generated "$(date -u +%Y-%m-%dT%H:%M:%SZ)" '
  {
    schema_version: $schema,
    generated_at: $generated,
    providers: (
      . |
      sort_by([.package, .abi, -.version_code]) |
      group_by([.package, .abi]) |
      map(max_by(.version_code))
    )
  }
' "$TMP" > "$OUTPUT"

echo "written: $OUTPUT"
jq '.providers | length' "$OUTPUT" | xargs -I{} echo "providers: {}"
