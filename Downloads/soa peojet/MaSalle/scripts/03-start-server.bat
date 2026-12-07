@echo off
rem 03 - Demarrage du serveur MaSalle (REST + SOAP + RMI + JMS + SQLite)
cd /d "%~dp0.."
call mvn -B -ntp -DskipTests install || exit /b 1
mvn -B -ntp -pl server exec:exec
