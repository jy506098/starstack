#!/bin/bash
# CodingCore launcher (Linux / Git Bash).
cd "$(dirname "$0")"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
[ -x "/c/BurpSuite V2024.1.1/jdk/bin/java.exe" ] && JAVA="/c/BurpSuite V2024.1.1/jdk/bin/java.exe"
command -v java >/dev/null 2>&1 || JAVA=java

if [ ! -f out/CodingCore.class ]; then
    echo "[1/2] compiling..."
    "$JAVA" -encoding UTF-8 -d out core/CodingCore.java core/RconClient.java core/Config.java || exit 1
fi

echo "[2/2] starting CodingCore on 127.0.0.1:25580 ..."
exec "$JAVA" -Dfile.encoding=UTF-8 -cp out CodingCore
