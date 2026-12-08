@echo off
REM ===========================================
REM 放行 NPC 皮肤 HTTP 服务端口 (25581)
REM 客户端要下载选择器 NPC 的皮肤，必须能访问这个端口。
REM 双击本文件，在 UAC 弹窗点"是"即可。
REM ===========================================
title StarStack - Open Skin Port 25581
chcp 65001 > nul

net session >nul 2>&1
if %errorlevel% neq 0 (
    echo [INFO] 正在请求管理员权限...
    powershell -NoProfile -Command "Start-Process -FilePath '%~f0' -Verb RunAs"
    exit /b
)

echo [1/2] 添加防火墙规则 (TCP 25581)...
netsh advfirewall firewall add rule name="StarStack Skin HTTP 25581 TCP" dir=in action=allow protocol=TCP localport=25581 profile=any

echo.
echo [2/2] 验证...
netsh advfirewall firewall show rule name="StarStack Skin HTTP 25581 TCP"

echo.
echo 完成！NPC 皮肤端口已放行，客户端现在可以下载皮肤。
echo 提示：若客户端仍显示默认皮肤，请清空客户端缓存后重进游戏。
pause
