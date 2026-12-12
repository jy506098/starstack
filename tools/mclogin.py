"""最小 MC 登录客户端：用来探测服务器在离线模式下的 UUID 行为。

用法:
    python tools/mclogin.py --host 127.0.0.1 --port 25566 --name Polaris_jy \
        [--uuid b634894c-... ] [--protocol 770] [--bungee-ip 1.2.3.4]

输出:
    ENC_REQ  -> 服务器是 online-mode，要求加密（说明服务端认证链完整）
    SUCCESS  -> 登录成功，打印服务器分配的 UUID / 名字
    DISCONNECT -> 打印断开原因
"""
import argparse
import socket
import struct
import sys
import uuid as uuidlib


def varint(n):
    out = b""
    while True:
        b = n & 0x7F
        n >>= 7
        if n:
            out += bytes([b | 0x80])
        else:
            out += bytes([b])
            return out


def mcstring(s):
    b = s.encode("utf-8")
    return varint(len(b)) + b


def read_varint(sock):
    num = 0
    shift = 0
    for _ in range(5):
        data = sock.recv(1)
        if not data:
            raise EOFError("连接关闭")
        b = data[0]
        num |= (b & 0x7F) << shift
        if not (b & 0x80):
            return num
        shift += 7
    raise ValueError("varint 过长")


def read_exact(sock, n):
    buf = b""
    while len(buf) < n:
        chunk = sock.recv(n - len(buf))
        if not chunk:
            raise EOFError("连接关闭")
        buf += chunk
    return buf


def read_packet(sock):
    length = read_varint(sock)
    pid = read_varint(sock)
    return pid, read_exact(sock, length - len(varint(pid)))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--host", default="127.0.0.1")
    ap.add_argument("--port", type=int, default=25566)
    ap.add_argument("--name", default="Polaris_jy")
    ap.add_argument("--uuid", default=None, help="登录包里带的 UUID（1.19+）")
    ap.add_argument("--protocol", type=int, default=770)
    ap.add_argument("--bungee-ip", default=None,
                    help="若给出，则握手 host 用 BungeeCord 转发格式 host\\0ip\\0uuid")
    ap.add_argument("--timeout", type=float, default=15)
    args = ap.parse_args()

    sock = socket.create_connection((args.host, args.port), timeout=args.timeout)
    sock.settimeout(args.timeout)

    host_field = args.host
    if args.bungee_ip:
        uid = args.uuid or str(uuidlib.uuid3(uuidlib.NAMESPACE_DNS, "OfflinePlayer:" + args.name))
        host_field = "%s\0%s\0%s" % (args.host, args.bungee_ip, uid)

    # handshake: id=0, protocol, host, port, nextState=2(login)
    hs = varint(0) + varint(args.protocol) + mcstring(host_field) + struct.pack(">H", args.port) + varint(2)
    sock.sendall(varint(len(hs)) + hs)

    # login start: id=0, name [, uuid]
    ls = varint(0) + mcstring(args.name)
    if args.protocol >= 759:  # 1.19+ 带 UUID
        uid = args.uuid or str(uuidlib.uuid3(uuidlib.NAMESPACE_DNS, "OfflinePlayer:" + args.name))
        ls += uuidlib.UUID(uid).bytes
    sock.sendall(varint(len(ls)) + ls)

    try:
        while True:
            pid, data = read_packet(sock)
            if pid == 0x00:
                print("DISCONNECT:", data[:400].decode("utf-8", "replace"))
                return
            if pid == 0x01:
                print("ENC_REQ (服务器 online-mode，需要加密握手)")
                return
            if pid == 0x03:
                read_varint(sock)  # compression threshold
                print("SET_COMPRESSION")
                continue
            if pid == 0x02:
                u = uuidlib.UUID(bytes=data[:16])
                nlen = data[16]
                name = data[17:17 + nlen].decode("utf-8", "replace")
                print("SUCCESS uuid=%s name=%s" % (u, name))
                return
            print("packet id=0x%02x len=%d" % (pid, len(data)))
    except EOFError:
        print("连接被关闭（无响应）")
    except socket.timeout:
        print("超时")
    finally:
        sock.close()


if __name__ == "__main__":
    main()
