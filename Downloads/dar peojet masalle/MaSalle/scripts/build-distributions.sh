#!/usr/bin/env bash
# Construit MaSalle-Server (server) + MaSalle-Client (client), SANS common, + ZIP.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"; cd "$ROOT"
OUT="$ROOT/dist"; rm -rf "$OUT"; mkdir -p "$OUT"
TPL_SRV="$ROOT/distributions/MaSalle-Server"; TPL_CLI="$ROOT/distributions/MaSalle-Client"

echo "[build] mvn clean install"
mvn -B -ntp -DskipTests clean install

# ---------------- MaSalle-Server ----------------
S="$OUT/MaSalle-Server"; mkdir -p "$S"
cp "$ROOT/pom.xml" "$S/pom.xml"
python3 - "$S/pom.xml" <<'PY' 2>/dev/null || true
import sys
p=sys.argv[1]; s=open(p).read()
s=s.replace('        <module>client</module>\n','').replace('        <module>common</module>\n','')
open(p,'w').write(s)
PY
( cd "$ROOT/server" && tar --exclude='target' --exclude='.git' -cf - . ) | ( cd "$S" && mkdir -p server && cd server && tar -xf - )
# aplatir : distribution = racine serveur
mv "$S/server/"* "$S/" 2>/dev/null || true; rmdir "$S/server" 2>/dev/null || true
mkdir -p "$S/data"
cp -r "$TPL_SRV/." "$S/"
[ -f "$ROOT/docker-compose.yml" ] && cp "$ROOT/docker-compose.yml" "$S/docker-compose.yml"
cp "$ROOT/GUIDE-DEPLOIEMENT-3-VM.md" "$OUT/GUIDE-DEPLOIEMENT-3-VM.md" 2>/dev/null || true

# ---------------- MaSalle-Client ----------------
C="$OUT/MaSalle-Client"; mkdir -p "$C"
cp "$ROOT/pom.xml" "$C/pom.xml"
python3 - "$C/pom.xml" <<'PY' 2>/dev/null || true
import sys
p=sys.argv[1]; s=open(p).read()
s=s.replace('        <module>server</module>\n','').replace('        <module>common</module>\n','')
open(p,'w').write(s)
PY
( cd "$ROOT/client" && tar --exclude='target' --exclude='.git' -cf - . ) | ( cd "$C" && mkdir -p client && cd client && tar -xf - )
mv "$C/client/"* "$C/" 2>/dev/null || true; rmdir "$C/client" 2>/dev/null || true
cp -r "$TPL_CLI/." "$C/"

chmod +x "$S/scripts/"*.sh "$C/scripts/"*.sh 2>/dev/null || true
if command -v zip >/dev/null; then ( cd "$OUT" && zip -qr MaSalle-Server.zip MaSalle-Server && zip -qr MaSalle-Client.zip MaSalle-Client );
else python3 - "$OUT" <<'PY'
import shutil,sys,os
o=sys.argv[1]; shutil.make_archive(os.path.join(o,'MaSalle-Server'),'zip',o,'MaSalle-Server'); shutil.make_archive(os.path.join(o,'MaSalle-Client'),'zip',o,'MaSalle-Client')
PY
fi
cp "$OUT/MaSalle-Server.zip" "$ROOT/MaSalle-Server.zip"; cp "$OUT/MaSalle-Client.zip" "$ROOT/MaSalle-Client.zip"
echo "[done] $OUT/MaSalle-Server + MaSalle-Client (+zip) sans common"
