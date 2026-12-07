@echo off
rem Serveur CORBA Python reel (omniORB). Backend MaSalle : SOAP + REST.
setlocal
set ROOT=%~dp0..\..
if "%OMNIORB_HOME%"=="" (echo Definir OMNIORB_HOME & exit /b 1)
if "%MASALLE_PYTHON%"=="" set MASALLE_PYTHON=python

set PYTHONPATH=%ROOT%\corba\python-server\generated;%OMNIORB_HOME%\lib\python;%OMNIORB_HOME%\lib\x86_win32;%PYTHONPATH%
set PATH=%OMNIORB_HOME%\bin\x86_win32;%OMNIORB_HOME%\bin;%PATH%
if "%MASALLE_SOAP_URL%"=="" set MASALLE_SOAP_URL=http://localhost:8081/ws/reservation
if "%MASALLE_REST_URL%"=="" set MASALLE_REST_URL=http://localhost:8080/api
if "%MASALLE_CORBA_PORT%"=="" set MASALLE_CORBA_PORT=2809
if "%MASALLE_CORBA_IOR_FILE%"=="" set MASALLE_CORBA_IOR_FILE=%ROOT%\MaSalle.ior

"%MASALLE_PYTHON%" "%ROOT%\corba\python-server\room_service_server.py" -ORBendPoint giop:tcp::%MASALLE_CORBA_PORT%
