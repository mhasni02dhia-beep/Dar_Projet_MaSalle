#!/usr/bin/env bash
# Arret propre du serveur ; NE supprime PAS les donnees SQLite ni les volumes.
set -uo pipefail
cd "$(dirname "$0")/.."
echo "[stop] Arret serveur MaSalle..."
pkill -f 'com.masalle.server.ServerApp' 2>/dev/null || true
# arrêter le conteneur broker sans effacer le volume artemis-data
if command -v docker >/dev/null 2>&1; then
  docker compose stop artemis 2>/dev/null || true
fi
echo "[stop] Donnees conservees (${MASALLE_DATA_DIR:-data}). Volumes Docker conserves."
