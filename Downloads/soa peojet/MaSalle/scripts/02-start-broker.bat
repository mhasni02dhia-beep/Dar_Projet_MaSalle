@echo off
rem 02 - Demarrage du broker Apache ActiveMQ Artemis (JMS)
cd /d "%~dp0.."
where docker >nul 2>nul
if %errorlevel%==0 (
  docker compose up -d artemis
) else (
  echo Docker non trouve. Installez Artemis localement :
  echo   artemis create broker
  echo   broker/bin/artemis run   ^(port 61616, user artemis/artemis^)
)
echo Broker JMS : tcp://localhost:61616  Console : http://localhost:8161
pause
