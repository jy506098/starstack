#!/usr/bin/env bash
# Unix 一键打包脚本（只有 Java，无 Python）：mvn package → jpackage app-image
# 产物: dist/StarStack/StarStack（Linux 下为可启动目录；Windows 上跑 build.bat）
set -e
cd "$(dirname "$0")"

JAVA_HOME="${JAVA_HOME:-/c/BurpSuite V2024.1.1/jdk}"

echo "[1/2] Maven 打包..."
"$JAVA_HOME/bin/java" --version >/dev/null
mvn -q -f ../../pom.xml package -DskipTests

echo "[2/2] jpackage app-image..."
rm -rf dist
"$JAVA_HOME/bin/jpackage" --type app-image --name StarStack \
  --input ../../target --main-jar starstack.jar \
  --main-class com.starstack.StarStackApplication \
  --icon ../../图标.ico --dest dist \
  --java-options "-DSTARSTACK_DATA_DIR=$HOME/.starstack/data" \
  --java-options "-Dfile.encoding=UTF-8"

echo
echo "完成！输出: dist/StarStack/"
