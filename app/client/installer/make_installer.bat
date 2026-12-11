@echo off
chcp 65001 > nul
REM Build INSTALL.exe / UNINSTALL.exe with the built-in .NET Framework csc
REM (no WiX/Inno download needed). INSTALL.exe = tiny self-extracting launcher
REM with the app-image zip appended; UNINSTALL.exe = Uninstaller.exe renamed.
REM Called by build.bat. Output: ..\dist\INSTALL.exe and ..\dist\UNINSTALL.exe.
setlocal
cd /d "%~dp0"
set "DIST=%~dp0..\dist"
set "CSC=%SystemRoot%\Microsoft.NET\Framework64\v4.0.30319\csc.exe"

REM /target:winexe = Windows GUI subsystem, no console window at runtime
echo [1/4] compiling installer stubs (GUI)...
"%CSC%" /nologo /target:winexe /out:installer.exe Installer.cs /r:System.IO.Compression.dll /r:System.Core.dll /r:System.Drawing.dll /r:System.Windows.Forms.dll
if errorlevel 1 ( echo [ERR] csc Installer.cs failed & exit /b 1 )
"%CSC%" /nologo /target:winexe /out:uninstaller.exe Uninstaller.cs /r:System.Drawing.dll /r:System.Windows.Forms.dll
if errorlevel 1 ( echo [ERR] csc Uninstaller.cs failed & exit /b 1 )

echo [2/4] zipping app-image + uninstaller...
rmdir /s /q "%TEMP%\ss-zip" 2>nul
mkdir "%TEMP%\ss-zip\payload" >nul 2>nul
xcopy /e /i /q /y "%DIST%\StarStack\*" "%TEMP%\ss-zip\payload\" >nul
copy /y "%~dp0uninstaller.exe" "%TEMP%\ss-zip\payload\UNINSTALL.exe" >nul
powershell -NoProfile -Command "Compress-Archive -Path (Get-ChildItem '%TEMP%\ss-zip\payload\*') -DestinationPath '%TEMP%\ss-zip\app.zip' -Force"
if not exist "%TEMP%\ss-zip\app.zip" ( echo [ERR] zip failed & exit /b 1 )

echo [3/4] building UNINSTALL.exe...
copy /y "%~dp0uninstaller.exe" "%DIST%\UNINSTALL.exe" >nul
if not exist "%DIST%\UNINSTALL.exe" ( echo [ERR] UNINSTALL.exe failed & exit /b 1 )

echo [4/4] building INSTALL.exe (exe + zip)...
copy /b "%~dp0installer.exe" +"%TEMP%\ss-zip\app.zip" "%DIST%\INSTALL.exe" >nul
if not exist "%DIST%\INSTALL.exe" ( echo [ERR] INSTALL.exe failed & exit /b 1 )

rmdir /s /q "%TEMP%\ss-zip"
echo [OK] %DIST%\INSTALL.exe + UNINSTALL.exe
endlocal
