@echo off
setlocal
cd /d "%~dp0"
title AeroNexus - Local booking demo
set "RUNTIME=%CD%\.runtime\jdk-21.0.13.1+2-jre"
set "JAVA_EXE=%RUNTIME%\bin\java.exe"
if exist "%JAVA_EXE%" goto run
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" (
  set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
  call :verify
  if not errorlevel 1 goto run
)
set "JAVA_EXE=java.exe"
call :verify
if not errorlevel 1 goto run
echo AeroNexus requires Java 21. Java 17 can stay installed.
echo Download a local copy of Eclipse Temurin 21 for Windows x64?
echo This uses about 47 MB of internet data. No system settings will change.
choice /C YN /M "Continue"
if errorlevel 2 goto help
if not exist ".runtime" mkdir ".runtime"
set "ARCHIVE=.runtime\temurin-%RANDOM%-%RANDOM%.zip"
curl.exe --fail --location --retry 2 --output "%ARCHIVE%" "https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%%2B2/OpenJDK21U-jre_x64_windows_hotspot_21.0.13.1_2.zip"
if errorlevel 1 goto help
powershell.exe -NoProfile -Command "$ErrorActionPreference='Stop'; if ((Get-FileHash -LiteralPath $env:ARCHIVE -Algorithm SHA256).Hash -ne 'e15ee1e54a5a3b38027a09cedfa87bc3348d7dd3ce50866dd3d9671d7fffc6c1') {throw 'Checksum mismatch'}; Expand-Archive -LiteralPath $env:ARCHIVE -DestinationPath '.runtime' -Force"
if errorlevel 1 goto help
del "%ARCHIVE%"
set "JAVA_EXE=%RUNTIME%\bin\java.exe"
call :verify
if errorlevel 1 goto help
:run
if not defined PORT set "PORT=8080"
echo Starting AeroNexus. Wait for the operator login line.
echo Open http://127.0.0.1:%PORT% in your browser. Stop with Ctrl+C.
"%JAVA_EXE%" -Xmx384m -jar "AeroNexus.jar"
if errorlevel 1 pause
exit /b
:verify
"%JAVA_EXE%" -XshowSettings:properties -version 2>&1 | findstr /C:"java.specification.version = 21" >nul
exit /b %errorlevel%
:help
echo Could not start Java 21. See README.md for manual setup.
pause
exit /b 1
