@echo off
rem 06 - Arreter les services
cd /d "%~dp0.."
where docker >nul 2>nul
if %errorlevel%==0 docker compose down
echo Arret des processus Java MaSalle...
taskkill /IM java.exe /F >nul 2>nul
echo OK
