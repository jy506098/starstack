#!/bin/bash
# Rebuild StarStackmc plugin (default package) against the live server's
# Paper 26.4 jars, then stage the new .class files into jar-rebuild/classes
# and repack StarStack.jar.
set -e
PLUGIN_DIR="C:/Users/aa/Desktop/jyProject/StarStack/minecraft/plugin"
SERVER="C:/Users/aa/Desktop/jyProject/StarStack/minecraft/playserver"
JAVA26="/c/Program Files/Java/jdk-26.0.2.1/bin"
LIB="$SERVER/bundler/libraries"
CP="lib/paper-api-26.4.build.53-alpha.jar"
CP="$CP;lib/adventure-api-5.2.0.jar"
CP="$CP;lib/adventure-key-5.2.0.jar"
CP="$CP;$LIB/guava-33.6.0-jre.jar"
CP="$CP;$LIB/bungeecord-chat-1.21-R0.4.jar"
CP="$CP;$LIB/gson-2.14.0.jar"
CP="$CP;$LIB/authlib-9.0.75.jar"
CP="$CP;$LIB/brigadier-1.3.10.jar"
CP="$CP;$LIB/datafixerupper-10.0.21.jar"
CP="$CP;$LIB/fastutil-8.5.18.jar"
CP="$CP;$LIB/jspecify-1.0.0.jar"
CP="$CP;lib/server-26.4.jar"
CP="$CP;$SERVER/versions/26.4/paper-26.4.jar"
for j in "$LIB"/netty-*.jar; do CP="$CP;$j"; done
CP="$CP;$HOME/.m2/repository/org/jetbrains/annotations-java5/24.1.0/annotations-java5-24.1.0.jar"
CP="$CP;jar-rebuild/classes"

rm -rf build
mkdir -p build
"$JAVA26/javac.exe" --release 21 --add-modules ALL-MODULE-PATH -encoding UTF-8 \
    -cp "$CP" -d build \
    StarStack.java SkinsRestorerBridge.java LittleSkin.java Worlds.java WorldRules.java MenuKit.java OneBlock.java AiJudge.java FakePlayerNPC.java SkinHttpServer.java

cp -f build/StarStack*.class build/Worlds*.class build/WorldRules*.class build/MenuKit*.class build/OneBlock*.class build/LittleSkin*.class \
      build/AiJudge*.class build/SkinsRestorerBridge*.class build/FakePlayerNPC*.class \
      build/SkinHttpServer*.class \
      jar-rebuild/classes/
cp -f plugin.yml jar-rebuild/classes/
cd jar-rebuild/classes
rm -f ../StarStack-new.jar
"$JAVA26/jar.exe" cf ../StarStack-new.jar .
cd ../..
echo "[OK] jar-rebuild/StarStack-new.jar"
