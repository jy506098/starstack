@echo off
chcp 65001 > nul
REM Windows 一键启动脚本（只有 Java）：直接跑 Spring Boot fat jar
cd /d "%~dp0"

set "JAVA_HOME=C:\BurpSuite V2024.1.1\jdk"
if not exist "%JAVA_HOME%\bin\java.exe" (
    echo [错误] 未找到 JDK 17: %JAVA_HOME%
    pause & exit /b 1
)

echo [1/2] 启动服务（端口 80）...
echo   留言板首页:  http://localhost/
echo   贪吃蛇联机:  ws://localhost/ws/snake
echo 按 Ctrl+C 停止服务
echo.

"%JAVA_HOME%\bin\java.exe" -Dfile.encoding=UTF-8 ^
  -DSTARSTACK_DATA_DIR="%~dp0..\..\data" ^
  -DSTARSTACK_LEGACY_DIR="%~dp0." ^
  -jar "..\..\target\starstack.jar"

pause
