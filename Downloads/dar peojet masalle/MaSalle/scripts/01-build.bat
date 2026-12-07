@echo off
rem 01 - Compilation complete
cd /d "%~dp0.."
mvn -B -ntp clean install
