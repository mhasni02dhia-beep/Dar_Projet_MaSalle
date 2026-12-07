@echo off
rem Client CORBA Java 8. Prerequis : JDK 1.8, Maven compatible JDK8, serveur Python + MaSalle.
setlocal
set ROOT=%~dp0..\..
if "%JAVA8_HOME%"=="" (echo Definir JAVA8_HOME & exit /b 1)
if "%MASALLE_MAVEN%"=="" set MASALLE_MAVEN=mvn

set JAVA_HOME=%JAVA8_HOME%
set PATH=%JAVA8_HOME%\bin;%PATH%
set JAVA_TOOL_OPTIONS=%JAVA_TOOL_OPTIONS% -Dorg.omg.CORBA.ORBClass=org.jacorb.orb.ORB -Dorg.omg.CORBA.ORBSingletonClass=org.jacorb.orb.ORBSingleton

if "%MASALLE_CORBA_IOR_FILE%"=="" if "%MASALLE_CORBA_URL%"=="" set MASALLE_CORBA_IOR_FILE=%ROOT%\MaSalle.ior

cd /d "%ROOT%\corba\java-client"
call %MASALLE_MAVEN% -B -ntp -DskipTests compile exec:exec
