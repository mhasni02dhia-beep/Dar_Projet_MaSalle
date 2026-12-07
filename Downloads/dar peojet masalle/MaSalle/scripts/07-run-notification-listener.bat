@echo off
setlocal
cd /d "%~dp0.."
echo ============================================================
echo  MaSalle - abonne RMI aux notifications
echo  Le serveur doit deja etre lance (scripts\02-run-server.bat).
echo  Ctrl+C pour quitter.
echo ============================================================

set "CLIENT_CLASS=client\target\classes\com\masalle\client\notification\NotificationConsole.class"
set "COMMON_JAR=%USERPROFILE%\.m2\repository\com\masalle\masalle-common\1.0.0\masalle-common-1.0.0.jar"
set "NEED_BUILD="
if not exist "%CLIENT_CLASS%" set "NEED_BUILD=1"
if not exist "%COMMON_JAR%" set "NEED_BUILD=1"

if defined NEED_BUILD (
    echo [INFO] Classes ou jar common absents : compilation prealable...
    call mvn -B -ntp -pl client -am -DskipTests install
    if errorlevel 1 (
        echo.
        echo [ECHEC] La compilation prealable a echoue.
        exit /b 1
    )
)

call mvn -pl client exec:exec@rmi-listener
if errorlevel 1 (
    echo.
    echo [ECHEC] Impossible de demarrer l'abonne RMI.
    echo Verifiez que le serveur est lance et que le port 1099 est libre.
    exit /b 1
)
endlocal
