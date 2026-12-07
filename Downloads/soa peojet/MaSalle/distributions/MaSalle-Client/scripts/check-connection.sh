#!/usr/bin/env bash
# Verifie connexion distante a VM1 : REST, SOAP, JMS, RMI registre, callbacks.
set -uo pipefail
cd "$(dirname "$0")/.."
if [ -f config/client.env ]; then set -a; . config/client.env; set +a; fi
VM1="${MASALLE_SERVER_HOST:-${MASALLE_RMI_HOST:-192.168.31.195}}"
REST="${MASALLE_REST_URL:-http://$VM1:8080/api}"
SOAP="${MASALLE_SOAP_URL:-http://$VM1:8081/ws/reservation}"
JMS="${MASALLE_JMS_URL:-tcp://$VM1:61616}"
ok() { echo "[OK]   $1"; }; ko() { echo "[FAIL] $1"; }

echo "=== check-connection -> $VM1 ==="
curl -fsS -m5 "$REST/health" >/dev/null 2>&1 && ok "REST $REST" || ko "REST $REST"
curl -fsS -m5 "$SOAP?wsdl" 2>/dev/null | grep -q wsdl && ok "SOAP $SOAP" || ko "SOAP $SOAP"

RP="${MASALLE_RMI_PORT:-1099}"
if (exec 3<>"/dev/tcp/$VM1/$RP") 2>/dev/null; then ok "RMI registry $RP"; exec 3>&- 3<&-; else ko "RMI registry $RP"; fi
echo "[INFO] RMI objets serveur : 1100 reservation / 1101 notifications (ouverts sur VM1)"
JP=$(echo "$JMS" | sed -E 's#.*:([0-9]+).*#\1#')
if (exec 3<>"/dev/tcp/$VM1/${JP:-61616}") 2>/dev/null; then ok "JMS ${JP:-61616}"; exec 3>&- 3<&-; else ko "JMS ${JP:-61616}"; fi
echo "[INFO] callback RMI local : port ${MASALLE_RMI_CALLBACK_PORT:-1102}, IP ${MASALLE_CLIENT_HOST:-<auto>}"
echo "[INFO] Aucun serveur ni base locale sur ce client."
