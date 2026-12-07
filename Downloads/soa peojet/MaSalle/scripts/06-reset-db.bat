@echo off
setlocal
cd /d "%~dp0.."
echo ============================================================
echo  MaSalle - reinitialisation de la base SQLite
echo  Cette operation supprime data\masalle.db (et WAL/SHM).
echo ============================================================
set /p confirm=Confirmer la suppression ? (O/N) :
if /i not "%confirm%"=="O" (
    echo Annule.
    exit /b 0
)
if exist "data\masalle.db" del /q "data\masalle.db"
if exist "data\masalle.db-wal" del /q "data\masalle.db-wal"
if exist "data\masalle.db-shm" del /q "data\masalle.db-shm"
echo [OK] Base supprimee. Elle sera recreee au prochain demarrage du serveur.
endlocal
