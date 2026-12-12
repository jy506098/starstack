@echo off
REM ===============================================================
REM StarStack MC 服务器（单端口，全版本客户端）
REM
REM   对外 25565  ViaProxy (via\ViaProxy-3.4.15-SNAPSHOT.jar)
REM                自带 ViaLegacy / ViaRewind，支持客户端 1.0 ~ 26.4
REM   内部 25566  Paper 26.3 (server.properties 里 server-port=25566,
REM                server-ip=127.0.0.1，只监听本机)
REM
REM   认证链路：
REM     客户端 --(authlib-injector, LittleSkin)--> LittleSkin
REM     ViaProxy 用 LittleSkin 的 hasJoined 校验玩家身份，拿到真实 UUID 和皮肤，
REM     再用 BungeeCord 转发格式（host\0IP\0UUID\0属性）发给后端。
REM     后端 Paper 打开 spigot.yml 的 settings.bungeecord，信任代理转发的身份，
REM     所以玩家 UUID / 皮肤 / 白名单都与直连 LittleSkin 时一致。
REM
REM     1.0 ~ 1.6.4 的老客户端没法做 Yggdrasil 认证，按名字从白名单取 UUID 转发。
REM
REM   ViaProxy 的自定义构建源码在 ..\..\viaproxy-src\，重新构建：
REM     cd ..\..\viaproxy-src
REM     set JAVA_HOME=C:\BurpSuite V2024.1.1\jdk
REM     gradlew build -x test
REM     copy build\libs\ViaProxy-3.4.15-SNAPSHOT.jar ..\minecraft\playserver\via\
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

REM 等后端端口起来
echo     等待后端就绪...
for /l %%i in (1,1,60) do (
    netstat -ano | findstr ":25566 " | findstr "LISTENING" >nul && goto backend_ready
    timeout /t 2 /nobreak >nul
)
echo [错误] 后端 60 秒内没有起来
pause & exit /b 1

:backend_ready
echo     后端已就绪。

REM --- 2) 再起 ViaProxy (对外 25565, 全版本兼容层) ---
if exist "%PROXY_JAR%" (
    echo [2/2] 启动 ViaProxy (对外 25565, 全版本兼容层)...
    REM 在 via\ 目录里运行：代理的配置文件、白名单都在那儿
    start "ViaProxy" /min /D "%~dp0via" "%JAVA_EXE%" -Dviaproxy.enableViaAprilFools=false ^
        -jar "%PROXY_JAR%" cli ^
        --target-address 127.0.0.1:25566 ^
        --target-version "26.3" ^
        --bind-address 0.0.0.0:25565 ^
        --auth-server-url "https://littleskin.cn/api/yggdrasil" ^
        --proxy-online-mode=true ^
        --auth-method NONE
) else (
    echo [警告] 找不到 ViaProxy jar: %PROXY_JAR%
    echo [警告] 只有 >= 1.7.2 的客户端能连。
)

echo.
echo 服务器已启动。客户端统一连 25565。
pause
