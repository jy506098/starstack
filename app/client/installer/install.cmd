@echo off
chcp 65001 > nul
REM Run by INSTALL.exe (IExpress self-extractor) from a temp dir:
REM extract app-image to %LOCALAPPDATA%\Programs\StarStack, create shortcuts,
REM write the HKCU Uninstall entry so Settings > Apps shows "StarStack".
setlocal
set "SRC=%~dp0"
set "DEST=%LOCALAPPDATA%\Programs\StarStack"

echo [1/4] extracting app...
rmdir /s /q "%TEMP%\ss-ex" 2>nul
powershell -NoProfile -Command "Expand-Archive -LiteralPath '%SRC%StarStack-app.zip' -DestinationPath '%TEMP%\ss-ex' -Force"
rmdir /s /q "%DEST%" 2>nul
mkdir "%DEST%" >nul 2>nul
xcopy /e /i /q /y "%TEMP%\ss-ex\StarStack\*" "%DEST%\" >nul
rmdir /s /q "%TEMP%\ss-ex"
copy /y "%SRC%UNINSTALL.exe" "%DEST%\UNINSTALL.exe" >nul

echo [2/4] creating shortcuts...
powershell -NoProfile -Command "$ws=New-Object -ComObject WScript.Shell; foreach($d in @([Environment]::GetFolderPath('Desktop'), [Environment]::GetFolderPath('Programs')+'\StarStack')){ New-Item $d -ItemType Directory -Force | Out-Null; $s=$ws.CreateShortcut($d+'\StarStack.lnk'); $s.TargetPath='%DEST%\StarStack.exe'; $s.WorkingDirectory='%DEST%'; $s.Save() }"

echo [3/4] writing registry (visible in Settings > Apps)...
set "REG=HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\StarStack"
for /f "delims=" %%s in ('powershell -NoProfile -Command "[int]((Get-ChildItem '%DEST%' -Recurse -File | Measure-Object Length -Sum).Sum/1KB)"') do set "SIZE=%%s"
reg add "%REG%" /v DisplayName      /t REG_SZ /d "StarStack" /f >nul
reg add "%REG%" /v DisplayVersion   /t REG_SZ /d "1.0.0" /f >nul
reg add "%REG%" /v Publisher        /t REG_SZ /d "StarStack" /f >nul
reg add "%REG%" /v DisplayIcon      /t REG_SZ /d "%DEST%\StarStack.exe,0" /f >nul
reg add "%REG%" /v UninstallString  /t REG_SZ /d "\"%DEST%\UNINSTALL.exe\"" /f >nul
reg add "%REG%" /v InstallLocation  /t REG_SZ /d "%DEST%" /f >nul
reg add "%REG%" /v NoModify         /t REG_DWORD /d 1 /f >nul
reg add "%REG%" /v NoRepair         /t REG_DWORD /d 1 /f >nul
reg add "%REG%" /v EstimatedSize    /t REG_DWORD /d "%SIZE%" /f >nul

echo [4/4] done. "StarStack" now shows in Settings > Apps.
endlocal
