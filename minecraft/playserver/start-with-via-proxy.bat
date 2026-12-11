@echo off
REM ===============================================================
REM StarStack MC 服务器（单端口，全版本客户端）
REM
REM   对外 25565  ViaProxy (via\ViaProxy-3.4.15-SNAPSHOT.jar)
REM                自带 ViaLegacy / ViaRewind，支持客户端 1.7.2 ~ 26.4
REM   内部 25566  Paper 26.3 (server.properties 里 server-port=25566)
REM                + ViaVersion/ViaBackwards 26.4 版 (plugins/ 下)
REM
REM   说明: Minecraft 1.0 ~ 1.6.4 (Classic/Alpha/Beta/1.0-1.6.4) 客户端
REM         不在 Via 上游支持范围内 —— ViaLegacy 官方注明「可翻译的最低客户端
REM         版本是 1.7.2」。如需支持 1.0 得自行补齐 ViaLegacy 客户端侧实现。
REM ===============================================================
title StarStack MC Server
chcp 65001 > nul
cd /d "%~dp0"

set "JAVA_EXE=C:\Program Files\Java\jdk-26.0.2.1\bin\java.exe"
if not exist "%JAVA_EXE%" (
    echo [错误] 未找到 JDK 26: %JAVA_EXE%
    pause & exit /b 1
)

set "PROXY_JAR=%~dp0via\ViaProxy-3.4.15-SNAPSHOT.jar"

REM --- 1) 先起后端 (25566, server.properties 里已配置) ---
echo [1/2] 启动 Paper 服务器 (内部 25566)...
start "Paper" /min "%JAVA_EXE%" ^
    -javaagent:authlib-injectorlittlesink.jar=https://littleskin.cn/api/yggdrasil ^
    -javaagent:authlib-injectortcscraft.jar=https://tcscraft.com/api/yggdrasil ^
    -jar server.jar nogui

REM 等后端起来
timeout /t 25 /nobreak >nul

REM --- 2) 再起 ViaProxy (对外 25565, 老客户端兼容层) ---
if exist "%PROXY_JAR%" (
    echo [2/2] 启动 ViaProxy (对外 25565, 老客户端兼容层)...
    start "ViaProxy" /min "%JAVA_EXE%" -Dviaproxy.enableViaAprilFools=false ^
        -jar "%PROXY_JAR%" cli ^
        --target-address 127.0.0.1:25566 ^
        --target-version "26.3" ^
        --bind-address 0.0.0.0:25565
) else (
    echo [警告] 找不到 ViaProxy jar: %PROXY_JAR%
    echo [警告] 只有 >= 1.7.2 的客户端能连。
)

echo.
echo 服务器已启动。客户端统一连 25565。
pause
