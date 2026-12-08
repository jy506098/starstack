#!/usr/bin/env bash
# Unix 桌面启动器（只有 Java）：跑 app-image 里的启动器并开浏览器
set -e
cd "$(dirname "$0")"

APP="$(pwd)/dist/StarStack/StarStack"
if [ ! -x "$APP" ]; then
    echo "[错误] 未找到 $APP，请先跑 build.sh"
    exit 1
fi

echo "[1/2] 启动后端..."
"$APP" &

echo "[2/2] 等待服务就绪后打开浏览器..."
sleep 10
(xdg-open http://localhost/ 2>/dev/null) || true
