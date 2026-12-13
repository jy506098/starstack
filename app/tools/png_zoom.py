"""把 PNG 放大（最近邻）并保存，方便肉眼查看。"""
import os, sys, zlib, struct
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from png_ascii import read_png

def write_png(path, w, h, px):
    raw = b''
    for y in range(h):
        raw += b'\x00' + b''.join(struct.pack('BBBB', *px[y][x]) for x in range(w))
    def chunk(t, d):
        c = t + d
        return struct.pack('>I', len(d)) + c + struct.pack('>I', zlib.crc32(c) & 0xffffffff)
    out = b'\x89PNG\r\n\x1a\n'
    out += chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0))
    out += chunk(b'IDAT', zlib.compress(raw, 9))
    out += chunk(b'IEND', b'')
    open(path, 'wb').write(out)

if __name__ == '__main__':
    src, dst = sys.argv[1], sys.argv[2]
    scale = int(sys.argv[3]) if len(sys.argv) > 3 else 8
    w, h, px = read_png(src)
    # 棋盘格背景，方便看清透明区域
    big = []
    for y in range(h * scale):
        row = []
        for x in range(w * scale):
            sx, sy = x // scale, y // scale
            r, g, b, a = px[sy][sx]
            if a < 32:
                v = 90 if (sx + sy) % 2 == 0 else 60
                row.append((v, v, v, 255))
            else:
                row.append((r, g, b, a))
        big.append(row)
    write_png(dst, w * scale, h * scale, big)
    print(f'{src} ({w}x{h}) -> {dst} ({w*scale}x{h*scale})')
