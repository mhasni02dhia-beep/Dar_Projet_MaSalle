@echo off
rem 04 - Demarrage d'un client JavaFX (lancer une 2e fenetre pour un 2e client)
cd /d "%~dp0.."
mvn -B -ntp -pl client javafx:run
