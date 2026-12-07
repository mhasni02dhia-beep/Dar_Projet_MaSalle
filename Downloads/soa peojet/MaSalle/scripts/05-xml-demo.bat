@echo off
setlocal
cd /d "%~dp0.."
echo ============================================================
echo  MaSalle - demonstration XML / XSD / XPath
echo  rooms.xml + rooms.xsd + recherches XPath
echo ============================================================
call mvn -q -pl server exec:exec@xml-demo
if errorlevel 1 (
    echo.
    echo [ECHEC] La demonstration XML a echoue.
    exit /b 1
)
endlocal
