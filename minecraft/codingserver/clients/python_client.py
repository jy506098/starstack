#!/usr/bin/env python3
"""用 Python 控制 StarStack CodingCore。

用法:
    python python_client.py "status"
    python python_client.py "mc op jy_jy"
    python python_client.py --host 127.0.0.1 --port 25580 "give jy_jy minecraft:diamond 64"

也可以当库用:
    from python_client import CodingCore
    with CodingCore() as core:
        print(core.command("status"))
"""
import socket
import sys

# Windows 控制台默认代码页不是 UTF-8，输出中文会乱码，这里强制一下。
try:
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
except Exception:
    pass

DEFAULT_HOST = "127.0.0.1"
DEFAULT_PORT = 25580
TOKEN = ""          # 若服务端配置了 core.token，填在这里


class CodingCore:
    def __init__(self, host=DEFAULT_HOST, port=DEFAULT_PORT, token=TOKEN, timeout=15):
        self.sock = socket.create_connection((host, port), timeout=timeout)
        self.sock.settimeout(timeout)
        self.buf = b""
        self.token = token

    def _readline(self):
        while b"\n" not in self.buf:
            chunk = self.sock.recv(4096)
            if not chunk:
                raise ConnectionError("核心已断开连接")
            self.buf += chunk
        line, self.buf = self.buf.split(b"\n", 1)
        return line.decode("utf-8", "replace").rstrip("\r")

    def command(self, cmd):
        """发一条指令，返回核心的回复文本。"""
        if self.token:
            cmd = f"token={self.token} {cmd}"
        self.sock.sendall((cmd + "\n").encode("utf-8"))
        return self._readline()

    def close(self):
        try:
            self.sock.close()
        except OSError:
            pass

    def __enter__(self):
        return self

    def __exit__(self, *exc):
        self.close()


def main(argv):
    host, port, args = DEFAULT_HOST, DEFAULT_PORT, []
    i = 0
    while i < len(argv):
        if argv[i] == "--host":
            host = argv[i + 1]; i += 2
        elif argv[i] == "--port":
            port = int(argv[i + 1]); i += 2
        elif argv[i] == "--token":
            globals()["TOKEN"] = argv[i + 1]; i += 2
        else:
            args.append(argv[i]); i += 1
    if not args:
        print(__doc__)
        return 1
    with CodingCore(host, port, TOKEN) as core:
        core._readline()            # 丢掉欢迎行
        print(core.command(" ".join(args)))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
