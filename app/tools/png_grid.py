"""放大皮肤图并叠加坐标网格，方便对照标准 64x64 皮肤分区。"""
import os, sys, zlib, struct
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from png_ascii import read_png
from png_zoom import write_png

src, dst = sys.argv[1], sys.argv[2]
scale = int(sys.argv[3]) if len(sys.argv) > 3 else 14
w, h, px = read_png(src)
big = []
for y in range(h * scale):
    row = []
    for x in range(w * scale):
        sx, sy = x // scale, y // scale
        r, g, b, a = px[sy][sx]
        if a < 32:
            v = 70 if (sx + sy) % 2 == 0 else 45
            row.append((v, v, v, 255))
        else:
            row.append((r, g, b, a))
    big.append(row)
# 画网格：每 8 像素一条红线，每 16 像素一条青线
for gy in range(0, h * scale, 8 * scale):
    for x in range(w * scale):
        big[gy][x] = (255, 40, 40, 255) if ((gy // scale) % 16 == 0) else (255, 140, 0, 255)
for gx in range(0, w * scale, 8 * scale):
    for y in range(h * scale):
        big[y][gx] = (0, 220, 220, 255) if ((gx // scale) % 16 == 0) else (255, 140, 0, 255)
write_png(dst, w * scale, h * scale, big)
print(f'{src} -> {dst} ({w*scale}x{h*scale}) 每格=1px 红线=8px 界线 青线=16px')
