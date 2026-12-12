"""假后端：监听一个端口，把代理发来的第一个包（握手）原样打印出来。

用来确认 ViaProxy 发给后端的握手里：协议号是多少、hostname 里有没有 \0 转发数据。
用法: python tools/fakebackend.py [端口]
"""
import socket
import struct
import sys


def read_varint(sock):
    num = 0
    shift = 0
    for _ in range(5):
        b = sock.recv(1)
        if not b:
            raise EOFError
        num |= (b[0] & 0x7F) << shift
        if not (b[0] & 0x80):
            return num
        shift += 7
    return num


def read_exact(sock, n):
    buf = b""
    while len(buf) < n:
        c = sock.recv(n - len(buf))
        if not c:
            raise EOFError
        buf += c
    return buf


def main():
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 25599
    srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    srv.bind(("127.0.0.1", port))
    srv.listen(5)
    print("[fake-backend] listening on 127.0.0.1:%d" % port, flush=True)
    while True:
        conn, addr = srv.accept()
        print("[fake-backend] connection from %s" % (addr,), flush=True)
        try:
            length = read_varint(conn)
            data = read_exact(conn, length)
            pid = data[0]
            if pid == 0x00:
                # varint protocol, string host, u16 port, varint next state
                i = 1
                proto = 0
                shift = 0
                while True:
                    b = data[i]
                    i += 1
                    proto |= (b & 0x7F) << shift
                    if not (b & 0x80):
                        break
                    shift += 7
                hlen = 0
                shift = 0
                while True:
                    b = data[i]
                    i += 1
                    hlen |= (b & 0x7F) << shift
                    if not (b & 0x80):
                        break
                    shift += 7
                host = data[i:i + hlen].decode("utf-8", "replace")
                i += hlen
                port2 = struct.unpack(">H", data[i:i + 2])[0]
                i += 2
                print("[fake-backend] HANDSHAKE protocol=%d host=%r port=%d rest=%r"
                      % (proto, host, port2, data[i:]), flush=True)
            else:
                print("[fake-backend] packet id=0x%02x raw=%r" % (pid, data), flush=True)
            # 继续读下一个包（通常是登录包）
            try:
                length = read_varint(conn)
                data2 = read_exact(conn, length)
                print("[fake-backend] PACKET2 raw=%r" % (data2,), flush=True)
                if data2[0] == 0x00:
                    i = 1
                    nlen = 0
                    shift = 0
                    while True:
                        b = data2[i]
                        i += 1
                        nlen |= (b & 0x7F) << shift
                        if not (b & 0x80):
                            break
                        shift += 7
                    name = data2[i:i + nlen].decode("utf-8", "replace")
                    i += nlen
                    uuid_bytes = data2[i:i + 16]
                    print("[fake-backend] LOGIN name=%r rest=%r (uuid=%s)"
                          % (name, data2[i:], uuid_bytes.hex() if len(uuid_bytes) == 16 else "-"), flush=True)
            except Exception as e:
                print("[fake-backend] no second packet: %s" % e, flush=True)
        except EOFError:
            print("[fake-backend] closed", flush=True)
        except Exception as e:
            print("[fake-backend] error %s" % e, flush=True)
        finally:
            conn.close()


if __name__ == "__main__":
    main()
