"""最小 MC 登录客户端：用来探测服务器登录流程。

支持两种模式：
  * 默认：握手 + 登录包，够看服务端给什么回应
  * --encryption：完成加密握手（RSA/PKCS#1 v1.5，纯 Python 实现），
    这样服务端会去做 hasJoined 校验，可以端到端验证认证链路

用法:
    python tools/mclogin.py --host 127.0.0.1 --port 25565 --name Polaris_jy \
        [--uuid b634894c-...] [--protocol 770] [--bungee-ip 1.2.3.4] [--encryption]
"""
import argparse
import os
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


# ---------------------------------------------------------------- 纯 Python RSA

def _der_parse(data, offset=0):
    """返回 (tag, content, next_offset)。"""
    tag = data[offset]
    offset += 1
    length = data[offset]
    offset += 1
    if length & 0x80:
        n = length & 0x7F
        length = int.from_bytes(data[offset:offset + n], "big")
        offset += n
    return tag, data[offset:offset + length], offset + length


def rsa_public_key(der):
    """从 X.509 SubjectPublicKeyInfo 里取出 (n, e)。"""
    _, seq, _ = _der_parse(der)
    _, _, off = _der_parse(seq, 0)          # AlgorithmIdentifier
    tag, bitstring, _ = _der_parse(seq, off)
    inner = bitstring[1:]                    # 去掉未使用的 bit
    _, keyseq, _ = _der_parse(inner, 0)
    _, nbytes, off2 = _der_parse(keyseq, 0)
    _, ebytes, _ = _der_parse(keyseq, off2)
    return int.from_bytes(nbytes, "big"), int.from_bytes(ebytes, "big")


def rsa_encrypt(n, e, data):
    """PKCS#1 v1.5 加密。"""
    k = (n.bit_length() + 7) // 8
    if len(data) > k - 11:
        raise ValueError("数据太长")
    pad_len = k - len(data) - 3
    pad = bytearray()
    while len(pad) < pad_len:
        chunk = os.urandom(pad_len - len(pad))
        pad.extend(b for b in chunk if b != 0)
    block = b"\x00\x02" + bytes(pad[:pad_len]) + b"\x00" + data
    c = pow(int.from_bytes(block, "big"), e, n)
    return c.to_bytes(k, "big")


def read_mc_string(data, offset):
    length = 0
    shift = 0
    while True:
        b = data[offset]
        offset += 1
        length |= (b & 0x7F) << shift
        if not (b & 0x80):
            break
        shift += 7
    return data[offset:offset + length].decode("utf-8", "replace"), offset + length


def read_mc_bytes(data, offset):
    length = 0
    shift = 0
    while True:
        b = data[offset]
        offset += 1
        length |= (b & 0x7F) << shift
        if not (b & 0x80):
            break
        shift += 7
    return data[offset:offset + length], offset + length


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--host", default="127.0.0.1")
    ap.add_argument("--port", type=int, default=25566)
    ap.add_argument("--name", default="Polaris_jy")
    ap.add_argument("--uuid", default=None, help="登录包里带的 UUID（1.19+）")
    ap.add_argument("--protocol", type=int, default=770)
    ap.add_argument("--bungee-ip", default=None,
                    help="若给出，则握手 host 用 BungeeCord 转发格式 host\\0ip\\0uuid")
    ap.add_argument("--encryption", action="store_true",
                    help="完成加密握手（会触发服务端的 hasJoined 校验）")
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
                if not args.encryption:
                    print("ENC_REQ (服务器 online-mode，需要加密握手)")
                    return
                # 加密请求: serverId(string), publicKey(byte[]), verifyToken(byte[])
                server_id, off = read_mc_string(data, 0)
                pubkey, off = read_mc_bytes(data, off)
                token, off = read_mc_bytes(data, off)
                n, e = rsa_public_key(pubkey)
                secret = os.urandom(16)
                enc_secret = rsa_encrypt(n, e, secret)
                enc_token = rsa_encrypt(n, e, token)
                print("ENC_REQ serverId=%r keylen=%d -> 完成加密握手" % (server_id, len(pubkey)))
                resp = varint(0x01) + varint(len(enc_secret)) + enc_secret + varint(len(enc_token)) + enc_token
                sock.sendall(varint(len(resp)) + resp)
                continue
            if pid == 0x03:
                read_varint(sock)  # compression threshold
                print("SET_COMPRESSION")
                continue
            if pid == 0x02:
                # 1.8+ 是 16 字节 UUID；1.7.10 及以前是 UUID 字符串
                if len(data) >= 16:
                    u = uuidlib.UUID(bytes=data[:16])
                    nlen = data[16]
                    name = data[17:17 + nlen].decode("utf-8", "replace")
                else:
                    name = data.decode("utf-8", "replace")
                    u = name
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
