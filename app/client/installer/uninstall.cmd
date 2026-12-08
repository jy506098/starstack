@echo off
chcp 65001 > nul
REM Run by UNINSTALL.exe: remove files, shortcuts and the registry entry.
setlocal
set "REG=HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\StarStack"

set "DEST="
for /f "tokens=1,2,*" %%a in ('reg query "%REG%" /v InstallLocation 2^>nul ^| find "InstallLocation"') do set "DEST=%%c"
if not defined DEST set "DEST=%LOCALAPPDATA%\Programs\StarStack"

echo [1/3] stopping app and removing files...
taskkill /im StarStack.exe /f >nul 2>nul
timeout /t 2 /nobreak >nul
rmdir /s /q "%DEST%"

echo [2/3] removing shortcuts...
powershell -NoProfile -Command "Remove-Item ([Environment]::GetFolderPath('Desktop')+'\StarStack.lnk') -Force -ErrorAction SilentlyContinue; Remove-Item ([Environment]::GetFolderPath('Programs')+'\StarStack') -Recurse -Force -ErrorAction SilentlyContinue"

echo [3/3] removing registry entry...
reg delete "%REG%" /f >nul

echo Done. StarStack removed from Settings > Apps.
endlocal
