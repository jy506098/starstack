"""读取 Minecraft 区域存档 (.mca) 里的方块。纯标准库。"""
import gzip, io, struct, zlib, os

TAG_END, TAG_BYTE, TAG_SHORT, TAG_INT, TAG_LONG, TAG_FLOAT, TAG_DOUBLE = 0,1,2,3,4,5,6
TAG_BYTE_ARRAY, TAG_STRING, TAG_LIST, TAG_COMPOUND, TAG_INT_ARRAY, TAG_LONG_ARRAY = 7,8,9,10,11,12

class Reader:
    def __init__(self, data): self.d = data; self.p = 0
    def u1(self): v = self.d[self.p]; self.p += 1; return v
    def i1(self): v = struct.unpack_from(">b", self.d, self.p)[0]; self.p += 1; return v
    def i2(self): v = struct.unpack_from(">h", self.d, self.p)[0]; self.p += 2; return v
    def u2(self): v = struct.unpack_from(">H", self.d, self.p)[0]; self.p += 2; return v
    def i4(self): v = struct.unpack_from(">i", self.d, self.p)[0]; self.p += 4; return v
    def i8(self): v = struct.unpack_from(">q", self.d, self.p)[0]; self.p += 8; return v
    def f4(self): v = struct.unpack_from(">f", self.d, self.p)[0]; self.p += 4; return v
    def f8(self): v = struct.unpack_from(">d", self.d, self.p)[0]; self.p += 8; return v
    def string(self):
        n = self.u2(); v = self.d[self.p:self.p+n].decode("utf-8", "replace"); self.p += n; return v
    def payload(self, t):
        if t == TAG_BYTE: return self.i1()
        if t == TAG_SHORT: return self.i2()
        if t == TAG_INT: return self.i4()
        if t == TAG_LONG: return self.i8()
        if t == TAG_FLOAT: return self.f4()
        if t == TAG_DOUBLE: return self.f8()
        if t == TAG_BYTE_ARRAY:
            n = self.i4(); v = self.d[self.p:self.p+n]; self.p += n; return v
        if t == TAG_STRING: return self.string()
        if t == TAG_LIST:
            it = self.u1(); n = self.i4()
            return [self.payload(it) for _ in range(max(0, n))]
        if t == TAG_COMPOUND:
            out = {}
            while True:
                tt = self.u1()
                if tt == TAG_END: return out
                nm = self.string()
                out[nm] = self.payload(tt)
        if t == TAG_INT_ARRAY:
            n = self.i4(); v = list(struct.unpack_from(">%di" % n, self.d, self.p)); self.p += 4*n; return v
        if t == TAG_LONG_ARRAY:
            n = self.i4(); v = list(struct.unpack_from(">%dq" % n, self.d, self.p)); self.p += 8*n; return v
        raise ValueError("bad tag %d" % t)

def read_nbt(data):
    r = Reader(data); t = r.u1(); r.string(); return r.payload(t)

class Region:
    def __init__(self, path):
        self.f = open(path, "rb"); self.hdr = self.f.read(8192)
    def chunk(self, cx, cz):
        idx = (cx & 31) + (cz & 31) * 32
        off = int.from_bytes(self.hdr[idx*4:idx*4+3], "big") * 4096
        cnt = self.hdr[idx*4+3]
        if off == 0 or cnt == 0: return None
        self.f.seek(off); ln = struct.unpack(">i", self.f.read(4))[0]; comp = self.f.read(1)[0]
        raw = self.f.read(ln - 1)
        data = zlib.decompress(raw) if comp == 2 else gzip.decompress(raw) if comp == 1 else raw
        return read_nbt(data)

def block_name(chunks, x, y, z):
    """返回 (x,y,z) 处的方块名。"""
    cx, cz = x >> 4, z >> 4
    c = chunks.get((cx, cz))
    if c is None: return None
    sy = y >> 4
    lx, ly, lz = x & 15, y & 15, z & 15
    for sec in c.get("sections", []):
        if sec.get("Y") != sy: continue
        bs = sec.get("block_states")
        if not bs: continue
        pal = bs.get("palette", [])
        data = bs.get("data")
        if not data:
            if not pal: return None
            e = pal[0]
            return (e.get("Name") or e.get("name")) if isinstance(e, dict) else e
        n = len(pal)
        bpb = max(4, (n - 1).bit_length())
        per = 64 // bpb
        idx = (ly << 8) | (lz << 4) | lx
        li = idx // per; bit = (idx % per) * bpb
        # data 在 1.16+ 是 LongArray：每个元素 8 字节 = 64 bit，跨元素按位连续
        longs = data
        raw = longs[li] if li < len(longs) else 0
        if raw < 0: raw += (1 << 64)
        val = (raw >> bit) & ((1 << bpb) - 1)
        if val < n:
            e = pal[val]
            if isinstance(e, dict):
                return e.get("Name") or e.get("name") or str(e)
            return e
        return None
    return "minecraft:air"

class World:
    def __init__(self, root):
        self.root = root; self.cache = {}
    def chunk(self, cx, cz):
        if (cx, cz) in self.cache: return self.cache[(cx, cz)]
        rx, rz = cx >> 5, cz >> 5
        path = os.path.join(self.root, "region", f"r.{rx}.{rz}.mca")
        c = None
        if os.path.exists(path):
            reg = Region(path); c = reg.chunk(cx, cz); reg.f.close()
        self.cache[(cx, cz)] = c
        return c
    def block(self, x, y, z):
        return block_name({(x >> 4, z >> 4): self.chunk(x >> 4, z >> 4)}, x, y, z)
