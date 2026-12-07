#!/usr/bin/env bash
# Client CORBA Java 8. Prerequis : JDK 1.8, Maven compatible JDK8, serveur Python + MaSalle.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
JAVA8_HOME="${JAVA8_HOME:?Definir JAVA8_HOME}"
MVN="${MASALLE_MAVEN:-mvn}"

export JAVA_HOME="$JAVA8_HOME"
export PATH="$JAVA8_HOME/bin:$PATH"
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dorg.omg.CORBA.ORBClass=org.jacorb.orb.ORB -Dorg.omg.CORBA.ORBSingletonClass=org.jacorb.orb.ORBSingleton"

# IOR autogenere par le serveur Python, ou MASALLE_CORBA_URL=corbaloc::IP_VM1:2809/... / IOR:...
if [ -z "${MASALLE_CORBA_IOR_FILE:-}" ] && [ -z "${MASALLE_CORBA_URL:-}" ]; then
  export MASALLE_CORBA_IOR_FILE="$ROOT/MaSalle.ior"
fi

cd "$ROOT/corba/java-client"
exec "$MVN" -B -ntp -DskipTests compile exec:exec
