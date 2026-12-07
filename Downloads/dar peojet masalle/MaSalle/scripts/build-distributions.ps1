# Construit MaSalle-Server (server) + MaSalle-Client (client), SANS common, + ZIP.
$ErrorActionPreference='Stop'
$ROOT=(Resolve-Path "$PSScriptRoot\..").Path; Set-Location $ROOT
$OUT="$ROOT\dist"; if (Test-Path $OUT) { Remove-Item $OUT -Recurse -Force }
New-Item -ItemType Directory -Path "$OUT\MaSalle-Server","$OUT\MaSalle-Client" -Force | Out-Null

Write-Host "[build] mvn clean install"
& mvn -B -ntp -DskipTests clean install | Out-Null

# ---------------- MaSalle-Server ----------------
$S="$OUT\MaSalle-Server"
Copy-Item "$ROOT\distributions\MaSalle-Server\pom.xml" "$S\pom.xml"

robocopy "$ROOT\server" $S /E /XD target .git test /NJH /NJS /NP | Out-Null
# JNDI LDAP injecte dans l'artefact autonome serveur (aucune dependance masalle-common/masalle-parent en sortie).
if (Test-Path "$ROOT\jndi\src\main\java\com\masalle\jndi") {
    robocopy "$ROOT\jndi\src\main\java\com\masalle\jndi" "$S\src\main\java\com\masalle\jndi" /E /XD target .git test /NJH /NJS /NP | Out-Null
}
New-Item -ItemType Directory -Path "$S\data" -Force | Out-Null
robocopy "$ROOT\distributions\MaSalle-Server" $S /E /NJH /NJS /NP | Out-Null
if (Test-Path "$ROOT\docker-compose.yml") { Copy-Item "$ROOT\docker-compose.yml" "$S\docker-compose.yml" -Force }

# ---------------- MaSalle-Client ----------------
$C="$OUT\MaSalle-Client"
Copy-Item "$ROOT\distributions\MaSalle-Client\pom.xml" "$C\pom.xml"

robocopy "$ROOT\client" $C /E /XD target .git test /NJH /NJS /NP | Out-Null
robocopy "$ROOT\distributions\MaSalle-Client" $C /E /NJH /NJS /NP | Out-Null
# JNDI LDAP injecte dans l'artefact autonome client (aucune dependance masalle-common/masalle-parent en sortie).
if (Test-Path "$ROOT\jndi\src\main\java\com\masalle\jndi") {
    robocopy "$ROOT\jndi\src\main\java\com\masalle\jndi" "$C\src\main\java\com\masalle\jndi" /E /XD target .git test /NJH /NJS /NP | Out-Null
}

if (Test-Path "$ROOT\GUIDE-DEPLOIEMENT-3-VM.md") { Copy-Item "$ROOT\GUIDE-DEPLOIEMENT-3-VM.md" "$OUT\GUIDE-DEPLOIEMENT-3-VM.md" -Force }
Get-ChildItem $S,$C -Recurse -Directory -Filter target -ErrorAction SilentlyContinue | Remove-Item -Recurse -Force -ErrorAction SilentlyContinue

Compress-Archive -Path $S -DestinationPath "$OUT\MaSalle-Server.zip" -Force
Compress-Archive -Path $C -DestinationPath "$OUT\MaSalle-Client.zip" -Force
Copy-Item "$OUT\MaSalle-Server.zip" "$ROOT\MaSalle-Server.zip" -Force
Copy-Item "$OUT\MaSalle-Client.zip" "$ROOT\MaSalle-Client.zip" -Force
Write-Host "[done] $OUT sans common"
