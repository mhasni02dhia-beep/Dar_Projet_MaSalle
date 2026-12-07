@echo off
setlocal
cd /d "%~dp0..\web"
call npm install || exit /b 1
if "%WEB_PORT%"=="" set WEB_PORT=5173
call npm run dev -- --port %WEB_PORT%
