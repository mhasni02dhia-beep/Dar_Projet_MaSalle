@echo off
setlocal
cd /d "%~dp0.."
echo ============================================================
echo  MaSalle - tests automatises JUnit 5
echo  Bases SQLite temporaires + ports libres : aucune donnee reelle
echo  n'est modifiee.
echo ============================================================
call mvn -B -ntp test
if errorlevel 1 (
    echo.
    echo [ECHEC] Au moins un test a echoue.
    exit /b 1
)
echo.
echo [OK] Tous les tests sont passes.
endlocal
