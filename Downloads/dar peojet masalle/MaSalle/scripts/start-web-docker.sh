#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
docker compose up -d masalle-server masalle-web artemis
# Si votre conteneur broker existant s'appelle masalle-artemis déjà lancé,
# utilisez simplement : docker compose up -d masalle-server masalle-web
