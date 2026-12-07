#!/usr/bin/env bash
# Serveur CORBA Python reel (omniORB). Backend MaSalle : SOAP + REST.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OMNIORB_HOME="${OMNIORB_HOME:?Definir OMNIORB_HOME}"
PYTHON="${MASALLE_PYTHON:-python3}"

export PYTHONPATH="$ROOT/corba/python-server/generated:$OMNIORB_HOME/lib/python:$OMNIORB_HOME/lib/x86_win32${PYTHONPATH:+:$PYTHONPATH}"
export PATH="$OMNIORB_HOME/bin/x86_win32:$OMNIORB_HOME/bin:$PATH"

export MASALLE_SOAP_URL="${MASALLE_SOAP_URL:-http://localhost:8081/ws/reservation}"
export MASALLE_REST_URL="${MASALLE_REST_URL:-http://localhost:8080/api}"
export MASALLE_CORBA_PORT="${MASALLE_CORBA_PORT:-2809}"
export MASALLE_CORBA_IOR_FILE="${MASALLE_CORBA_IOR_FILE:-$ROOT/MaSalle.ior}"

exec "$PYTHON" "$ROOT/corba/python-server/room_service_server.py" \
    -ORBendPoint "giop:tcp::${MASALLE_CORBA_PORT}"
