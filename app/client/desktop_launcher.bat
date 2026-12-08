@echo off
chcp 65001 > nul
REM Windows 桌面启动器（只有 Java）：启动已安装的 StarStack 桌面应用并打开浏览器
cd /d "%~dp0"

set "APP=%LOCALAPPDATA%\Programs\StarStack\StarStack.exe"
if not exist "%APP%" set "APP=%~dp0dist\StarStack\StarStack.exe"
if not exist "%APP%" (
    echo [错误] 未找到 StarStack.exe，请先跑 build.bat 并双击 dist\INSTALL.exe
    pause & exit /b 1
)

echo [1/2] 启动后端（数据在 %LOCALAPPDATA%\StarStack\data）...
start "" "%APP%"

echo [2/2] 等待服务就绪（约 10 秒）后打开浏览器...
timeout /t 10 /nobreak >nul
start http://localhost/
echo 已打开 http://localhost/（关窗口不会关后端，卸载请跑 dist\UNINSTALL.exe）
pause
