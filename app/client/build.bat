@echo off
chcp 65001 > nul
REM Windows build script (Java only):
REM   [1] mvn package  ->  ..\web\target\starstack.jar (Spring Boot fat jar)
REM   [2] jpackage --type app-image -> dist\StarStack\StarStack.exe
REM       (bundles its own JRE, so end users do NOT need Java installed)
REM   [3] installer\make_installer.bat -> dist\INSTALL.exe + dist\UNINSTALL.exe
REM
REM Notes:
REM   - jpackage corrupts the exe's embedded manifest when it writes the icon
REM     (the XML declaration gets overwritten) -> tools\fix_manifest.py repairs it.
REM   - the window icon is app\icon.png (a PNG inside the app-image).
setlocal
cd /d "%~dp0"

set "JAVA_HOME=C:\BurpSuite V2024.1.1\jdk"
set "MVN=C:\Users\aa\tools\apache-maven-3.9.9\bin\mvn.cmd"
if not exist "%JAVA_HOME%\bin\jpackage.exe" (
    echo [ERROR] jpackage not found: %JAVA_HOME%
    pause & exit /b 1
)

echo [1/3] Maven package (Spring Boot fat jar)...
call "%MVN%" -q -f ..\web\pom.xml package -DskipTests
if errorlevel 1 ( echo [ERROR] mvn package failed & pause & exit /b 1 )

echo [2/3] jpackage app-image (icon = iocn\icon.ico)...
rmdir /s /q dist 2>nul
"%JAVA_HOME%\bin\jpackage.exe" --type app-image --name StarStack ^
  --input ..\web\target --main-jar starstack.jar ^
  --main-class org.springframework.boot.loader.launch.JarLauncher ^
  --icon ..\..\iocn\icon.ico --dest dist ^
  --java-options "-Dstarstack.desktop=true" ^
  --java-options "-Dfile.encoding=UTF-8"
if errorlevel 1 ( echo [ERROR] jpackage failed & pause & exit /b 1 )

python ..\tools\fix_manifest.py dist\StarStack\StarStack.exe
copy /y ..\..\iocn\icon.png dist\StarStack\app\icon.png >nul

echo [3/3] Building INSTALL.exe / UNINSTALL.exe ...
call installer\make_installer.bat
if errorlevel 1 ( echo [ERROR] installer build failed & pause & exit /b 1 )

echo.
echo Done.
echo   Install: dist\INSTALL.exe    Uninstall: dist\UNINSTALL.exe
endlocal & pause
