"""协议矩阵探测：对指定端口逐个协议号发握手 + 状态请求，看服务端认哪个版本。

用法: python tools/mcmatrix.py [--host 127.0.0.1] [--port 25565]
"""
import argparse
import json
import socket
import struct
import os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mclogin import mcstring, read_exact, read_packet, read_varint, varint  # noqa: E402

# 协议号 -> 名称
PROTOCOLS = [
    # ViaLegacy 的老版本（协议号被历次复用，以 ViaLegacy 注册表为准）
    (22, "1.0"), (23, "1.1"), (29, "1.2"), (39, "1.3"), (47, "1.4"),
    (51, "1.4.6"), (60, "1.5"), (61, "1.5.2"), (62, "1.6"),
    (73, "1.6.1"), (74, "1.6.2"), (78, "1.6.4"),
    # ViaVersion 的现代版本
    (4, "1.7.2"), (5, "1.7.10"), (47, "1.8"), (107, "1.9"), (109, "1.9.4"),
    (110, "1.10.2"), (210, "1.11"), (315, "1.12"), (335, "1.12.1"),
    (340, "1.12.2"), (393, "1.13"), (404, "1.13.2"), (477, "1.14"),
    (573, "1.15"), (575, "1.15.1"), (578, "1.15.2"), (735, "1.16"),
    (755, "1.17"), (757, "1.18"), (758, "1.18.2"), (759, "1.19"),
    (761, "1.19.3"), (762, "1.19.4"), (763, "1.20"), (764, "1.20.2"),
    (766, "1.20.6"), (767, "1.21"), (769, "1.21.4"), (770, "1.21.5"),
    (772, "1.21.8"), (773, "1.21.10"), (774, "1.21.11"), (775, "26.1"),
    (776, "26.2"), (777, "26.3"), (778, "26.4"),
]


def ping(host, port, proto, timeout=8):
    try:
        sock = socket.create_connection((host, port), timeout=timeout)
        sock.settimeout(timeout)
        hs = varint(0) + varint(proto) + mcstring(host) + struct.pack(">H", port) + varint(1)
        sock.sendall(varint(len(hs)) + hs)
        sock.sendall(varint(1) + varint(0))  # status request
        pid, data = read_packet(sock)
        sock.close()
        if pid != 0x00:
            return "响应包 id=0x%02x" % pid
        body = data
        # 1.7 之前的状态包是 2 字节长度前缀，去掉后再解析
        if len(body) > 2 and body[2:3] == b"{":
            body = body[2:]
        try:
            j = json.loads(body.decode("utf-8", "replace"))
            v = j.get("version", {})
            return "OK  服务端=%s (协议 %s)" % (v.get("name"), v.get("protocol"))
        except Exception:
            return "状态包无法解析: %r" % data[:120]
    except Exception as e:
        return "失败: %s: %s" % (type(e).__name__, e)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--host", default="127.0.0.1")
    ap.add_argument("--port", type=int, default=25565)
    args = ap.parse_args()
    ok = 0
    for proto, name in PROTOCOLS:
        res = ping(args.host, args.port, proto)
        flag = "✔" if res.startswith("OK") else "✘"
        if res.startswith("OK"):
            ok += 1
        print("%s %-8s (协议 %-4s) %s" % (flag, name, proto, res))
    print("\n%d/%d 通过" % (ok, len(PROTOCOLS)))


if __name__ == "__main__":
    main()
