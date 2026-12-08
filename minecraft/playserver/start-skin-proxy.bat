@echo off
REM ===========================================
REM StarStack 皮肤代理 —— 让 MC 客户端接受指向本机的纹理 URL
REM
REM 背景：MC 客户端（1.20.2+）只接受 skinDomains 白名单里的纹理域名，
REM 白名单来自 Yggdrasil 根元数据。LittleSkin 写死为 ["littleskin.cn"]，
REM 所以指向本机的纹理 URL 会被客户端直接拒绝，一个请求都不会发。
REM
REM 这个脚本做两件事：
REM   1) 起 LittleSkin 元数据代理 (25582)，在 skinDomains 里追加本机地址
REM   2) 监视 PCL/HMCL 生成的启动脚本，把 apiRoot 指向代理并注入白名单
REM
REM 需要 Python 3 在 PATH 里。两个进程都在后台跑，Ctrl+C 或关窗口即停。
REM ===========================================
title StarStack - Skin Proxy
chcp 65001 > nul
cd /d "%~dp0\..\.."

set "PROXY_DIR=%~dp0..\..\tools"
if not exist "%PROXY_DIR%\ls_proxy.py" (
    echo [错误] 找不到 %PROXY_DIR%\ls_proxy.py
    pause & exit /b 1
)

where python >nul 2>&1
if errorlevel 1 (
    echo [错误] 未找到 python，请先安装 Python 3 或加入 PATH
    pause & exit /b 1
)

echo [1/2] 启动 LittleSkin 元数据代理 (25582)...
start "StarStack Skin Proxy" /min python "%PROXY_DIR%\ls_proxy.py"

echo [2/2] 启动启动脚本补丁器...
python "%PROXY_DIR%\patch_launch.py"

pause
