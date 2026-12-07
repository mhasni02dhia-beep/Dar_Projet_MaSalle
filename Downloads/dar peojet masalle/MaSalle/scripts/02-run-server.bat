@echo off
setlocal
cd /d "%~dp0.."
echo ============================================================
echo  MaSalle - serveur REST (8080) + SOAP (8081) + RMI (1099) + SQLite
echo  Interface web : http://localhost:8080/
echo  Notifications : scripts\07-run-notification-listener.bat
echo  Ctrl+C pour arreter proprement.
echo ============================================================

rem Si l'archive vient d'etre decompressee, compiler d'abord.
if not exist "server\target\classes\com\masalle\server\ServerApp.class" (
    echo [INFO] Classes serveur absentes : compilation prealable...
    call mvn -B -ntp -pl server -am -DskipTests install
    if errorlevel 1 (
        echo.
        echo [ECHEC] La compilation prealable a echoue.
        exit /b 1
    )
)

call mvn -pl server exec:exec
if errorlevel 1 (
    echo.
    echo [ECHEC] Le serveur n'a pas pu demarrer.
    echo Verifiez que les ports 8080, 8081 et 1099 sont libres
    echo et que la compilation a bien ete effectuee ^(01-build.bat^).
    exit /b 1
)
endlocal
