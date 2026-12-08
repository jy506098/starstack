"""LittleSkin 元数据代理：在 skinDomains 里追加本机地址，让 MC 客户端接受
指向本机的纹理 URL。

MC 客户端（1.20.2+）用 authlib 的 isAllowedTextureDomain 校验纹理 URL 的域名，
白名单来自 Yggdrasil 根元数据的 skinDomains 字段。LittleSkin 写死为
["littleskin.cn"]，所以自定义 URL 会被客户端直接拒绝，一个请求都不会发。

这个代理把 LittleSkin 的响应原样转发，只在根元数据（GET /）里给 skinDomains
追加一个域名。客户端把 apiRoot 指向它即可。
"""
import http.server
import json
import ssl
import sys
import urllib.error
import urllib.request

UPSTREAM = "https://littleskin.cn/api/yggdrasil"
EXTRA_DOMAIN = "10.0.0.124"
PORT = 25582


class Handler(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        sys.stderr.write("[ls_proxy] " + (fmt % args) + "\n")

    def _proxy(self, method):
        path = self.path
        url = UPSTREAM + path
        length = int(self.headers.get("Content-Length") or 0)
        body = self.rfile.read(length) if length else None

        req = urllib.request.Request(url, data=body, method=method)
        for k, v in self.headers.items():
            if k.lower() in ("content-type", "accept", "user-agent"):
                req.add_header(k, v)

        try:
            with urllib.request.urlopen(req, timeout=30) as resp:
                data = resp.read()
                ctype = resp.headers.get("Content-Type", "application/json")
                status = resp.status
        except urllib.error.HTTPError as e:
            data = e.read()
            ctype = e.headers.get("Content-Type", "application/json")
            status = e.code
        except Exception as e:
            self.send_response(502)
            msg = json.dumps({"error": str(e)}).encode()
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(msg)))
            self.end_headers()
            self.wfile.write(msg)
            return

        # 只改根元数据（GET /），其它接口原样透传
        if method == "GET" and path in ("/", ""):
            try:
                j = json.loads(data.decode("utf-8"))
                domains = j.get("skinDomains")
                if isinstance(domains, list) and EXTRA_DOMAIN not in domains:
                    domains.append(EXTRA_DOMAIN)
                    j["skinDomains"] = domains
                    data = json.dumps(j, separators=(",", ":")).encode()
                    ctype = "application/json"
                    self.log_message("patched skinDomains -> %s", domains)
            except Exception as e:
                self.log_message("patch failed: %s", e)

        self.send_response(status)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        self._proxy("GET")

    def do_POST(self):
        self._proxy("POST")

    def do_PUT(self):
        self._proxy("PUT")

    def do_DELETE(self):
        self._proxy("DELETE")


if __name__ == "__main__":
    srv = http.server.ThreadingHTTPServer(("0.0.0.0", PORT), Handler)
    print(f"[ls_proxy] listening on 0.0.0.0:{PORT}, upstream={UPSTREAM}, "
          f"extra skinDomain={EXTRA_DOMAIN}", flush=True)
    srv.serve_forever()
