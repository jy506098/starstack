"""持久 RCON 客户端（单连接、多请求、按 request id 匹配响应）。"""
import socket, struct

class Rcon:
    def __init__(self, host='127.0.0.1', port=25575, password='starstack', timeout=20):
        self.s = socket.create_connection((host, port), timeout=timeout)
        self.s.settimeout(timeout)
        self.buf = b''
        self.next_id = 1
        self._auth(password)

    def _pack(self, rid, ptype, body):
        p = struct.pack('<i', rid) + struct.pack('<i', ptype) + body + b'\x00\x00'
        return struct.pack('<i', len(p)) + p

    def _read(self, n):
        while len(self.buf) < n:
            chunk = self.s.recv(65536)
            if not chunk: raise ConnectionError('closed')
            self.buf += chunk
        out, self.buf = self.buf[:n], self.buf[n:]
        return out

    def _pkt(self):
        n = struct.unpack('<i', self._read(4))[0]
        data = self._read(n)
        rid, ptype = struct.unpack('<ii', data[:8])
        return rid, ptype, data[8:-2].decode('utf-8', 'replace')

    def _auth(self, password):
        self.s.sendall(self._pack(1, 3, password.encode('utf-8')))
        rid, ptype, body = self._pkt()
        if rid == -1: raise PermissionError('rcon auth failed')

    def cmd(self, command):
        rid = self.next_id; self.next_id += 1
        self.s.sendall(self._pack(rid, 2, command.encode('utf-8')))
        while True:
            r_id, r_type, body = self._pkt()
            if r_id == rid:
                return body

    def close(self):
        try: self.s.close()
        except OSError: pass

    def __enter__(self): return self
    def __exit__(self, *a): self.close()
