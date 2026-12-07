@echo off
setlocal
cd /d "%~dp0.."
echo ============================================================
echo  MaSalle - interface web
echo  Le serveur doit deja etre lance (scripts\02-run-server.bat).
echo  L'interface web sera ouverte dans le navigateur.
echo ============================================================

set "URL=http://localhost:8080/"

powershell -NoProfile -Command "try { $r = Invoke-WebRequest -UseBasicParsing -TimeoutSec 3 http://localhost:8080/api/health; if ($r.StatusCode -eq 200) { Write-Host '[OK] Serveur joignable. Ouverture du navigateur...'; Start-Process 'http://localhost:8080/' } } catch { Write-Host '[ATTENTION] Serveur non joignable.'; Write-Host 'Lancez d''abord scripts\02-run-server.bat dans un autre terminal.'; exit 1 }"
if errorlevel 1 exit /b 1

endlocal
