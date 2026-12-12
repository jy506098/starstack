@echo on
chcp 65001 > nul
REM Windows 一键打包脚本（只有 Java，无 Python）：
REM   [1] mvn package  → ..\..\target\starstack.jar (Spring Boot fat jar)
REM   [2] jpackage --type app-image → dist\StarStack\StarStack.exe（自带精简 runtime）
REM       桌面模式: -Dstarstack.desktop=true → 真正的桌面窗口，不是开浏览器
REM   [3] IExpress 生成 dist\INSTALL.exe / dist\UNINSTALL.exe（装完在 设置→应用 里可见）
setlocal
cd /d "%~dp0"

set "JAVA_HOME=C:\BurpSuite V2024.1.1\jdk"
set "MVN=C:\Users\aa\tools\apache-maven-3.9.9\bin\mvn.cmd"
if not exist "%JAVA_HOME%\bin\jpackage.exe" (
    echo [错误] 未找到 JDK 17: %JAVA_HOME%
    pause & exit /b 1
)

echo [1/3] Maven 打包（Spring Boot fat jar）...
call "%MVN%" -q -f ..\..\pom.xml package -DskipTests
if errorlevel 1 ( echo [错误] mvn package 失败 & pause & exit /b 1 )

REM Icon path must stay ASCII: jpackage's JVM decodes args with the system
REM codepage (GBK), so a UTF-8 filename like 图标.ico gets mangled and the
REM tool reports "icon file not found" (and leaves a 0-byte junk file).
echo [2/3] jpackage app-image (icon = icon.ico)...
rmdir /s /q dist 2>nul
"%JAVA_HOME%\bin\jpackage.exe" --type app-image --name StarStack ^
  --input ..\..\target --main-jar starstack.jar ^
  --main-class org.springframework.boot.loader.launch.JarLauncher ^
  --icon ..\..\icon.ico --dest dist ^
  --java-options "-Dstarstack.desktop=true" ^
  --java-options "-Dfile.encoding=UTF-8"
if errorlevel 1 ( echo [错误] jpackage 失败 & pause & exit /b 1 )

echo [3/3] 生成 INSTALL.exe / UNINSTALL.exe ...
call installer\make_installer.bat
if errorlevel 1 ( echo [错误] 安装包生成失败 & pause & exit /b 1 )

echo.
echo 完成！
echo   安装: dist\INSTALL.exe   卸载: dist\UNINSTALL.exe
echo   装完后在 设置 → 应用 → 已安装的应用 里能看到 "StarStack"
endlocal & pause
