#!/usr/bin/env bash
# Actualiza la instantánea del catálogo incluida en la APK (se usa en el primer arranque
# sin conexión). La app luego se sincroniza sola una vez al mes.
set -euo pipefail
DEST="$(cd "$(dirname "$0")/.." && pwd)/app/src/main/assets/catalog"
mkdir -p "$DEST"
declare -A SOURCES=(
  [ar]="https://iptv-org.github.io/iptv/countries/ar.m3u"
  [latam]="https://iptv-org.github.io/iptv/regions/latam.m3u"
  [index_country]="https://iptv-org.github.io/iptv/index.country.m3u"
  [index]="https://iptv-org.github.io/iptv/index.m3u"
)
for id in "${!SOURCES[@]}"; do
  tmp="$(mktemp)"
  curl -fsSL --max-time 120 --max-filesize 30000000 -o "$tmp" "${SOURCES[$id]}"
  head -c 7 "$tmp" | grep -q '#EXTM3U' || { echo "Respuesta inválida para $id" >&2; exit 1; }
  mv "$tmp" "$DEST/$id.m3u"
  echo "$id: $(grep -c '^#EXTINF' "$DEST/$id.m3u") entradas"
done
date -u +"%Y-%m-%dT%H:%M:%SZ" > "$DEST/SNAPSHOT_DATE"
