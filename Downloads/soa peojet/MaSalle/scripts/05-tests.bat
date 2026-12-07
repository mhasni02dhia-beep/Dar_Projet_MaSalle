@echo off
rem 05 - Lancer tous les tests (RMI + JMS reels + integration)
cd /d "%~dp0.."
mvn -B -ntp clean test
