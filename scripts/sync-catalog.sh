#!/usr/bin/env bash
# Copies the bundled fallback catalog (catalogVersion 0) and the signed test vectors from a
# local checkout of truegames-catalog into this app.
#   scripts/sync-catalog.sh [path-to-truegames-catalog]
set -euo pipefail
CAT="${1:-../truegames-catalog}"
APP="$(cd "$(dirname "$0")/.." && pwd)"
TMP="$(mktemp -d)"
(cd "$CAT" && npm ci --silent && node tools/build.mjs --fallback --out "$TMP")
DEST="$APP/app/src/main/assets/catalog"
rm -rf "$DEST" && mkdir -p "$DEST"
cp "$TMP/catalog.v1.json" "$DEST/"
cp -r "$TMP/assets" "$DEST/"
rm -rf "$APP/core/data/src/test/resources/vectors"
cp -r "$CAT/test/vectors" "$APP/core/data/src/test/resources/vectors"
rm -rf "$TMP"
echo "Fallback-Katalog und Testvektoren aktualisiert."
