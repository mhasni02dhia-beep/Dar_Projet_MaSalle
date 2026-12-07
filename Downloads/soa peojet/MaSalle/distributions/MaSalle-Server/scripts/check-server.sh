#!/usr/bin/env bash
# Verifie REST, SOAP, RMI, JMS, SQLite et affiche un etat clair.
set -uo pipefail
cd "$(dirname "$0")/.."
if [ -f config/server.env ]; then set -a; . config/server.env; set +a; fi
HOST="${MASALLE_SERVER_HOST:-127.0.0.1}"
ok() { echo "[OK]   $1"; }
ko() { echo "[FAIL] $1"; }

echo "=== check-server ($HOST) ==="

# REST
if curl -fsS -m 5 "http://$HOST:${MASALLE_REST_PORT:-8080}/api/health" >/dev/null 2>&1; then ok "REST /api/health"; else ko "REST /api/health"; fi
REST_SALLES=$(curl -fsS -m5 "http://$HOST:${MASALLE_REST_PORT:-8080}/api/rooms" 2>/dev/null | head -c 120 || true)
[ -n "$REST_SALLES" ] && ok "REST /api/rooms" || ko "REST /api/rooms"

# SOAP
if curl -fsS -m5 "http://$HOST:${MASALLE_SOAP_PORT:-8081}/ws/reservation?wsdl" 2>/dev/null | grep -q "wsdl"; then ok "SOAP WSDL"; else ko "SOAP WSDL"; fi

# RMI (port ouvert + objets sur 1100/1101 ; ici test TCP d'ouverture)
for p in "${MASALLE_RMI_PORT:-1099}" "${MASALLE_RMI_RESERVATION_PORT:-1100}" "${MASALLE_RMI_NOTIFICATION_PORT:-1101}"; do
  if (exec 3<>"/dev/tcp/$HOST/$p") 2>/dev/null; then ok "RMI port $p"; exec 3>&- 3<&-; else ko "RMI port $p"; fi
done
echo "[INFO] RMI objets : MaSalleReservationService (1100) + MaSalleNotifications (1101) ; registre 1099"

# JMS
JPORT=$(echo "${MASALLE_JMS_URL:-tcp://$HOST:61616}" | sed -E 's#.*:([0-9]+).*#\1#')
if (exec 3<>"/dev/tcp/$HOST/${JPORT:-61616}") 2>/dev/null; then ok "JMS $JPORT"; exec 3>&- 3<&-; else ko "JMS $JPORT"; fi

# SQLite
DB="${MASALLE_DATA_DIR:-data}/masalle.db"
if [ -f "$DB" ]; then ok "SQLite $DB"; else ko "SQLite $DB"; fi

echo "=== voir 'RMI/JMS/REST/SOAP' + pills UI ; tests reels sur 3 VM dans GUIDE-DEPLOIEMENT-3-VM.md ==="
