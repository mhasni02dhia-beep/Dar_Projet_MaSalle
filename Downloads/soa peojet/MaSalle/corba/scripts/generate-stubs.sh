#!/usr/bin/env bash
# Regenerer stubs + skeletons depuis corba/idl/MaSalle.idl.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OMNIORB_HOME="${OMNIORB_HOME:?Definir OMNIORB_HOME}"
JACORB_IDL_JAR="${JACORB_IDL_JAR:?Definir JACORB_IDL_JAR vers jacorb-idl-compiler-3.9.jar}"
JACORB_RUNTIME_JAR="${JACORB_RUNTIME_JAR:?Definir JACORB_RUNTIME_JAR vers jacorb-3.9.jar}"
JACORB_OMGAPI_JAR="${JACORB_OMGAPI_JAR:?Definir JACORB_OMGAPI_JAR vers jacorb-omgapi-3.9.jar}"

mkdir -p "$ROOT/corba/java-client/src/main/java" "$ROOT/corba/python-server/generated"

# Java : stubs MaSalleCORBA.* (JacORB)
java -cp "$JACORB_IDL_JAR:$JACORB_RUNTIME_JAR:$JACORB_OMGAPI_JAR" \
    org.jacorb.idl.parser -d "$ROOT/corba/java-client/src/main/java" \
    "$ROOT/corba/idl/MaSalle.idl"

# Python : MaSalle_idl.py + MaSalleCORBA + MaSalleCORBA__POA (omniORB)
PYTHONPATH="$OMNIORB_HOME/lib/python${PYTHONPATH:+:$PYTHONPATH}" \
    "$OMNIORB_HOME/bin/omniidl" -bpython -C "$ROOT/corba/python-server/generated" \
    "$ROOT/corba/idl/MaSalle.idl"
