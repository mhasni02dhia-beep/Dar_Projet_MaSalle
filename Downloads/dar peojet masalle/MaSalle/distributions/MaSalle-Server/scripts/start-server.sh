#!/usr/bin/env bash
# MaSalle-Server VM1 : broker + serveur central (SQLite local a VM1).
set -euo pipefail
cd "$(dirname "$0")/.."

ENV_FILE="${1:-config/server.env}"
if [ -f "$ENV_FILE" ]; then set -a; . "$ENV_FILE"; set +a; fi
# source example if no real env
if [ ! -f "$ENV_FILE" ] && [ -f config/server.env.example ]; then echo "Aucun $ENV_FILE ; copier config/server.env.example"; fi

command -v java >/dev/null || { echo "Java 17+ requis"; exit 1; }
JAVA_VER=$(java -version 2>&1 | head -1 | sed -E 's/.*version "([0-9]+).*/\1/'); echo "[check] Java $JAVA_VER"

mkdir -p "${MASALLE_DATA_DIR:-data}" logs
export MASALLE_DATA_DIR="${MASALLE_DATA_DIR:-$PWD/data}"
export MASALLE_BIND_HOST="${MASALLE_BIND_HOST:-0.0.0.0}"

# RMI : adresse annoncee = IP reelle de VM1 (jamais localhost distant)
if [ -n "${JAVA_RMI_SERVER_HOSTNAME:-}" ]; then
  JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Djava.rmi.server.hostname=${JAVA_RMI_SERVER_HOSTNAME}"
  export JAVA_TOOL_OPTIONS
fi
export MASALLE_SERVER_HOST="${MASALLE_SERVER_HOST:-localhost}"
export MASALLE_RMI_HOST="${MASALLE_RMI_HOST:-$MASALLE_SERVER_HOST}"
export MASALLE_JMS_URL="${MASALLE_JMS_URL:-tcp://${MASALLE_SERVER_HOST}:61616}"

# --- Broker Artemis (uniquement VM1) ---------------------------------
if command -v docker >/dev/null 2>&1; then
  echo "[broker] docker compose up -d artemis"
  docker compose up -d artemis || true
  for i in $(seq 1 30); do
    if (exec 3<>/dev/tcp/127.0.0.1/61616) 2>/dev/null; then exec 3>&- 3<&-; echo "[broker] 61616 pret"; break; fi
    sleep 1
  done
else
  echo "[broker] Docker absent : lancer Artemis localement sur 61616."
fi

# --- Build si necessaire --------------------------------------------
if [ ! -d target ]; then
  echo "[build] mvn clean install"
  mvn -B -ntp -DskipTests install
fi

# --- Lancement serveur (REST 8080 + SOAP 8081 + RMI 1099/1100/1101 + JMS) ----
echo "[server] REST http://${MASALLE_SERVER_HOST}:${MASALLE_REST_PORT:-8080}/api"
echo "[server] SOAP http://${MASALLE_SERVER_HOST}:${MASALLE_SOAP_PORT:-8081}/ws/reservation"
echo "[server] RMI  rmi://${MASALLE_RMI_HOST}:${MASALLE_RMI_PORT:-1099}"
echo "[server] JMS  ${MASALLE_JMS_URL}"
echo "[server] SQLite ${MASALLE_DATA_DIR}/masalle.db"
mkdir -p logs
exec mvn -B -ntp exec:exec 2>&1 | tee "logs/server.log"
