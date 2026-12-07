@echo off
rem Regenerer stubs + skeletons. Requis : OMNIORB_HOME, JACORB_IDL_JAR, JACORB_RUNTIME_JAR, JACORB_OMGAPI_JAR, java, omniidl.
setlocal
set ROOT=%~dp0..\..
if "%OMNIORB_HOME%"=="" (echo Definir OMNIORB_HOME & exit /b 1)
if "%JACORB_IDL_JAR%"=="" (echo Definir JACORB_IDL_JAR & exit /b 1)
if "%JACORB_RUNTIME_JAR%"=="" (echo Definir JACORB_RUNTIME_JAR & exit /b 1)
if "%JACORB_OMGAPI_JAR%"=="" (echo Definir JACORB_OMGAPI_JAR & exit /b 1)

if not exist "%ROOT%\corba\java-client\src\main\java" mkdir "%ROOT%\corba\java-client\src\main\java"
if not exist "%ROOT%\corba\python-server\generated" mkdir "%ROOT%\corba\python-server\generated"

java -cp "%JACORB_IDL_JAR%;%JACORB_RUNTIME_JAR%;%JACORB_OMGAPI_JAR%" org.jacorb.idl.parser -d "%ROOT%\corba\java-client\src\main\java" "%ROOT%\corba\idl\MaSalle.idl" || exit /b 1

set PYTHONPATH=%OMNIORB_HOME%\lib\python;%OMNIORB_HOME%\lib\x86_win32;%PYTHONPATH%
"%OMNIORB_HOME%\bin\x86_win32\omniidl.exe" -bpython -C "%ROOT%\corba\python-server\generated" "%ROOT%\corba\idl\MaSalle.idl" || exit /b 1
