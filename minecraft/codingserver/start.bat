@echo off
title StarStack CodingCore
chcp 65001 > nul
cd /d "%~dp0"

REM CodingCore - a core server that Python / Java can control.
REM It forwards commands to the Paper server over RCON (127.0.0.1:25575).
set "JAVA_EXE=C:\BurpSuite V2024.1.1\jdk\bin\java.exe"
if not exist "%JAVA_EXE%" set "JAVA_EXE=java"

if not exist out\CodingCore.class (
    echo [1/2] compiling...
    "%JAVA_EXE%" -encoding UTF-8 -d out core\CodingCore.java core\RconClient.java core\Config.java
    if errorlevel 1 ( echo [ERR] compile failed & pause & exit /b 1 )
)

echo [2/2] starting CodingCore on 127.0.0.1:25580 ...
"%JAVA_EXE%" -Dfile.encoding=UTF-8 -cp out CodingCore
pause
