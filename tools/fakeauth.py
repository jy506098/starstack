"""假的 Yggdrasil 认证服务器：给测试用。

响应 authlib 的会话校验地址：
    GET/POST <apiRoot>/sessionserver/session/minecraft/hasJoined
返回一份带 textures 的档案，用来验证 ViaProxy 的
"LittleSkin 校验 -> 取 UUID/皮肤 -> BungeeCord 转发" 这条链路。

用法: python tools/fakeauth.py [端口] [玩家名] [uuid]
"""
import base64
import json
import sys
import urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 25596
PLAYER = sys.argv[2] if len(sys.argv) > 2 else "Polaris_jy"
PLAYER_UUID = sys.argv[3] if len(sys.argv) > 3 else "b634894c-c5b0-494e-93e0-dfc214d35936"
SKIN_URL = "http://10.0.0.124:8080/public/world-selector.png"


def textures_property():
    payload = {"textures": {"SKIN": {"url": SKIN_URL}}}
    raw = json.dumps(payload, separators=(",", ":")).encode()
    return {"name": "textures", "value": base64.b64encode(raw).decode()}


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        sys.stderr.write("[fake-auth] " + (fmt % args) + "\n")

    def _handle(self, method):
        parsed = urllib.parse.urlparse(self.path)
        query = urllib.parse.parse_qs(parsed.query)
        length = int(self.headers.get("Content-Length") or 0)
        body = self.rfile.read(length) if length else b""
        self.log_message("%s %s query=%s body=%r", method, parsed.path, query, body[:200])

        if parsed.path.endswith("/minecraft/hasJoined"):
            name = (query.get("username") or [""])[0]
            server_id = (query.get("serverId") or [""])[0]
            if name != PLAYER:
                self.log_message("  -> 204 (未知玩家 %s)", name)
                self.send_response(204)
                self.send_header("Content-Length", "0")
                self.end_headers()
                return
            profile = {
                "id": PLAYER_UUID,
                "name": PLAYER,
                "properties": [textures_property()],
            }
            data = json.dumps(profile, separators=(",", ":")).encode()
            self.log_message("  -> 200 %s serverId=%s", PLAYER, server_id[:16])
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)
            return

        data = b'{"error":"not found"}'
        self.send_response(404)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        self._handle("GET")

    def do_POST(self):
        self._handle("POST")


if __name__ == "__main__":
    srv = ThreadingHTTPServer(("127.0.0.1", PORT), Handler)
    print("[fake-auth] http://127.0.0.1:%d/api/yggdrasil (玩家 %s)" % (PORT, PLAYER), flush=True)
    srv.serve_forever()
