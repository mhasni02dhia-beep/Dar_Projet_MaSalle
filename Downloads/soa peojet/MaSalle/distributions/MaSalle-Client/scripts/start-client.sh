#!/usr/bin/env bash
# MaSalle-Client (VM2/VM3) : JavaFX distant. AUCUN serveur ni base locale.
set -euo pipefail
cd "$(dirname "$0")/.."

ENV_FILE="${1:-config/client.env}"
if [ -f "$ENV_FILE" ]; then set -a; . "$ENV_FILE"; set +a; fi

command -v java >/dev/null || { echo "Java 17+ requis"; exit 1; }

# Pointe vers VM1 ; pas localhost en mode distant
VM1="${MASALLE_SERVER_HOST:-${MASALLE_RMI_HOST:-192.168.31.195}}"
export MASALLE_SERVER_HOST="$VM1"
export MASALLE_REST_URL="${MASALLE_REST_URL:-http://$VM1:8080/api}"
export MASALLE_SOAP_URL="${MASALLE_SOAP_URL:-http://$VM1:8081/ws/reservation}"
export MASALLE_RMI_HOST="${MASALLE_RMI_HOST:-$VM1}"
export MASALLE_RMI_PORT="${MASALLE_RMI_PORT:-1099}"
export MASALLE_JMS_URL="${MASALLE_JMS_URL:-tcp://$VM1:61616}"

# Callbacks RMI : IP de CE client + port fixe (distinct si 2 clients/machine)
export MASALLE_RMI_CALLBACK_PORT="${MASALLE_RMI_CALLBACK_PORT:-1102}"
if [ -n "${MASALLE_CLIENT_HOST:-${JAVA_RMI_SERVER_HOSTNAME:-}}" ]; then
  ANNOUNCE="${MASALLE_CLIENT_HOST:-$JAVA_RMI_SERVER_HOSTNAME}"
  JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Djava.rmi.server.hostname=$ANNOUNCE"
  export JAVA_TOOL_OPTIONS
fi

# Connexion avant lancement
echo "[check] REST $MASALLE_REST_URL"
curl -fsS -m5 "$MASALLE_REST_URL/health" >/dev/null 2>&1 && echo "[OK] serveur joignable" || echo "[WARN] serveur REST pas encore joignable (verifier reseau/UFW)"
echo "[check] RMI $MASALLE_RMI_HOST:$MASALLE_RMI_PORT  JMS $MASALLE_JMS_URL  callback port $MASALLE_RMI_CALLBACK_PORT"

# PAS de serveur local, PAS de SQLite locale, PAS d'Artemis local
exec mvn -B -ntp javafx:run -DskipTests
