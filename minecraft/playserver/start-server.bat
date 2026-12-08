@echo off
cd /d "%~dp0"
if exist world\session.lock del world\session.lock
start "MC-Server" "C:\Program Files\Java\jdk-26.0.2.1\bin\java.exe" -javaagent:authlib-injectorlittlesink.jar=https://littleskin.cn/api/yggdrasil -javaagent:authlib-injectortcscraft.jar=https://tcsskins.tcscraft.com/api/yggdrasil -javaagent:nide8auth.jar=c85401e7c92111f18ae302222b001b2b -jar server.jar nogui