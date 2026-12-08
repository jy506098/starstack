#!/usr/bin/env bash
# Unix 一键启动脚本（只有 Java）：直接跑 Spring Boot fat jar
set -e
cd "$(dirname "$0")"

JAVA_HOME="${JAVA_HOME:-/c/BurpSuite V2024.1.1/jdk}"

echo "[1/2] 启动服务（端口 80）..."
echo "  留言板首页:  http://localhost/"
echo "  贪吃蛇联机:  ws://localhost/ws/snake"
echo "按 Ctrl+C 停止服务"
echo

"$JAVA_HOME/bin/java" -Dfile.encoding=UTF-8 \
  -DSTARSTACK_DATA_DIR="$(pwd)/../../data" \
  -DSTARSTACK_LEGACY_DIR="$(pwd)" \
  -jar ../../target/starstack.jar
