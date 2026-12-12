"""生成安装/卸载程序的图标（.ico）——赛博朋克风格。

造型：一只**开着的**等距箱子（能看到顶面 + 左面 + 右面三个面），
箱盖翻起来立在后面；霓虹青描边 + 品红内衬。
右下角叠一个小小的客户端图标（沿用 StarStack 主图标）。

纯 Python 实现（zlib + struct），不依赖 Pillow。
用法: python tools/make_installer_icons.py
输出: app/client/installer/install.ico, app/client/installer/uninstall.ico
"""
import os
import struct
import sys
import zlib

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from png_ascii import read_png  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC_ICON = os.path.join(ROOT, "icon.ico")
OUT_DIR = os.path.join(ROOT, "app", "client", "installer")

# 普通木箱配色（非霓虹）
NEON = (0, 229, 255, 255)        # 保留但不使用
NEON_DIM = (0, 120, 150, 255)
MAGENTA = (255, 46, 154, 255)
DARK = (122, 78, 42, 255)         # 箱子左面（暗）
DARK2 = (150, 99, 55, 255)        # 箱子右面（中）
INNER = (74, 48, 27, 255)         # 箱内（更暗）
EDGE = (86, 56, 30, 255)          # 木纹描边
TOPRIM = (176, 122, 70, 255)       # 箱口边缘（亮）


# ---------------------------------------------------------------- PNG 编码

def write_png(path, width, height, rgba):
    raw = bytearray()
    for y in range(height):
        raw.append(0)
        raw += rgba[y * width * 4:(y + 1) * width * 4]

    def chunk(typ, data):
        c = struct.pack(">I", len(data)) + typ + data
        return c + struct.pack(">I", zlib.crc32(typ + data) & 0xFFFFFFFF)

    out = b"\x89PNG\r\n\x1a\n"
    out += chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
    out += chunk(b"IDAT", zlib.compress(bytes(raw), 9))
    out += chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(out)
    return out


def write_ico(path, frames):
    count = len(frames)
    header = struct.pack("<HHH", 0, 1, count)
    offset = 6 + 16 * count
    entries = b""
    blobs = b""
    for size, data in frames:
        entries += struct.pack("<BBBBHHII", size if size < 256 else 0, size if size < 256 else 0,
                               0, 0, 1, 32, len(data), offset)
        blobs += data
        offset += len(data)
    with open(path, "wb") as f:
        f.write(header + entries + blobs)


# ---------------------------------------------------------------- ICO 读取

def read_ico_frames(path):
    d = open(path, "rb").read()
    _, _, count = struct.unpack("<HHH", d[:6])
    frames = []
    for i in range(count):
        w, h, _, _, planes, bpp, size, off = struct.unpack("<BBBBHHII", d[6 + 16 * i:22 + 16 * i])
        blob = d[off:off + size]
        size_px = w if w else 256
        if blob[:8] == b"\x89PNG\r\n\x1a\n":
            tmp = os.path.join(OUT_DIR, "_frame_%d.png" % i)
            with open(tmp, "wb") as f:
                f.write(blob)
            iw, ih, px = read_png(tmp)
            os.remove(tmp)
            flat = bytearray()
            for row in px:
                for (r, g, b, a) in row:
                    flat += bytes((r, g, b, a))
            frames.append((size_px, iw, ih, bytes(flat)))
        else:
            hdr_size = struct.unpack("<I", blob[:4])[0]
            w = struct.unpack("<i", blob[4:8])[0]
            h = struct.unpack("<i", blob[8:12])[0]
            bpp = struct.unpack("<H", blob[14:16])[0]
            if h > h // 2:
                h = h // 2
            pixels = blob[hdr_size:]
            row = ((w * bpp + 31) // 32) * 4
            rgba = bytearray(w * h * 4)
            for y in range(h):
                src = (h - 1 - y) * row
                for x in range(w):
                    p = src + x * (bpp // 8)
                    b, g, r = pixels[p], pixels[p + 1], pixels[p + 2]
                    a = pixels[p + 3] if bpp == 32 else 255
                    o = (y * w + x) * 4
                    rgba[o] = r
                    rgba[o + 1] = g
                    rgba[o + 2] = b
                    rgba[o + 3] = a
            frames.append((size_px, w, h, bytes(rgba)))
    frames.sort(key=lambda f: -f[0])
    return frames


# ---------------------------------------------------------------- 绘图工具

def new_canvas(size):
    return bytearray(size * size * 4)


def put(canvas, size, x, y, rgba):
    if x < 0 or y < 0 or x >= size or y >= size:
        return
    o = (y * size + x) * 4
    canvas[o:o + 4] = rgba


def fill_poly(canvas, size, pts, color):
    """扫描线填充多边形。"""
    if not pts:
        return
    ys = [p[1] for p in pts]
    y0 = max(0, int(min(ys)))
    y1 = min(size - 1, int(max(ys)) + 1)
    n = len(pts)
    for y in range(y0, y1 + 1):
        sy = y + 0.5
        xs = []
        for i in range(n):
            ax, ay = pts[i]
            bx, by = pts[(i + 1) % n]
            if (ay <= sy < by) or (by <= sy < ay):
                t = (sy - ay) / (by - ay)
                xs.append(ax + t * (bx - ax))
        xs.sort()
        for i in range(0, len(xs) - 1, 2):
            xa = int(round(xs[i]))
            xb = int(round(xs[i + 1]))
            for x in range(max(0, xa), min(size, xb)):
                put(canvas, size, x, y, color)


def stroke_poly(canvas, size, pts, color, t=1):
    """沿多边形边描边。"""
    n = len(pts)
    for i in range(n):
        ax, ay = pts[i]
        bx, by = pts[(i + 1) % n]
        steps = int(max(abs(bx - ax), abs(by - ay)) * 2) + 1
        for s in range(steps + 1):
            x = ax + (bx - ax) * s / steps
            y = ay + (by - ay) * s / steps
            for dy in range(-t, t + 1):
                for dx in range(-t, t + 1):
                    put(canvas, size, int(round(x)) + dx, int(round(y)) + dy, color)


def draw_open_crate(canvas, size):
    """开着的等距箱子：顶面(开口/内衬) + 左面 + 右面，箱盖翻在后面。"""
    m = max(1, size // 14)
    # 箱体几何（等距）
    cx = int(size * 0.40)          # 顶面中心 x
    cy = int(size * 0.56)          # 顶面中心 y
    w = int(size * 0.30)           # 半宽
    hh = max(2, int(w * 0.5))      # 等距的半高
    h = int(size * 0.26)           # 箱体高

    top = [(cx, cy - hh), (cx + w, cy), (cx, cy + hh), (cx - w, cy)]
    left = [(cx - w, cy), (cx, cy + hh), (cx, cy + hh + h), (cx - w, cy + h)]
    right = [(cx, cy + hh), (cx + w, cy), (cx + w, cy + h), (cx, cy + hh + h)]
    inner = [(cx, cy - hh + max(1, size // 32)), (cx + w - max(1, size // 22), cy),
             (cx, cy + hh - max(1, size // 32)), (cx - w + max(1, size // 22), cy)]

    # 翻开的箱盖（后面，向左上翘起）
    lid = [(cx, cy - hh - int(size * 0.20)), (cx + w, cy - int(size * 0.10)),
           (cx, cy - int(size * 0.02)), (cx - w, cy - int(size * 0.10))]

    # 绘制顺序：盖 -> 内衬 -> 左面 -> 右面 -> 顶面框
    fill_poly(canvas, size, lid, DARK2)
    stroke_poly(canvas, size, lid, EDGE, max(1, size // 48))

    fill_poly(canvas, size, inner, INNER)

    fill_poly(canvas, size, left, DARK)
    stroke_poly(canvas, size, left, EDGE, max(1, size // 56))

    fill_poly(canvas, size, right, DARK2)
    stroke_poly(canvas, size, right, EDGE, max(1, size // 56))

    # 顶面开口的框（亮一点的木色）
    stroke_poly(canvas, size, top, TOPRIM, max(1, size // 48))
    # 箱子四周的外轮廓
    stroke_poly(canvas, size, [(cx - w, cy), (cx, cy + hh), (cx + w, cy),
                                (cx + w, cy + h), (cx, cy + hh + h), (cx - w, cy + h)],
                EDGE, max(1, size // 56))


def scale_rgba(src_w, src_h, src, dst_size):
    out = bytearray(dst_size * dst_size * 4)
    for y in range(dst_size):
        sy = y * src_h // dst_size
        for x in range(dst_size):
            sx = x * src_w // dst_size
            s = (sy * src_w + sx) * 4
            d = (y * dst_size + x) * 4
            out[d:d + 4] = src[s:s + 4]
    return bytes(out)


def composite(base, base_size, overlay, overlay_size, ox, oy):
    edge = (60, 40, 22, 255)
    for y in range(overlay_size):
        for x in range(overlay_size):
            if overlay[(y * overlay_size + x) * 4 + 3] == 0:
                continue
            for dy in (-1, 0, 1):
                for dx in (-1, 0, 1):
                    nx, ny = ox + x + dx, oy + y + dy
                    if nx < 0 or ny < 0 or nx >= base_size or ny >= base_size:
                        continue
                    if dx or dy:
                        n = overlay[((y + dy) * overlay_size + (x + dx)) * 4 + 3] if (
                            0 <= y + dy < overlay_size and 0 <= x + dx < overlay_size) else 0
                        if n == 0:
                            o = (ny * base_size + nx) * 4
                            base[o:o + 4] = edge
    for y in range(overlay_size):
        for x in range(overlay_size):
            s = (y * overlay_size + x) * 4
            if overlay[s + 3] == 0:
                continue
            nx, ny = ox + x, oy + y
            if nx < 0 or ny < 0 or nx >= base_size or ny >= base_size:
                continue
            o = (ny * base_size + nx) * 4
            base[o:o + 4] = overlay[s:s + 4]


def build_icon(size, client_rgba, client_w, client_h):
    canvas = new_canvas(size)
    draw_open_crate(canvas, size)

    ov = max(8, int(size * 0.40))
    scaled = scale_rgba(client_w, client_h, client_rgba, ov)
    ox = size - ov - max(1, size // 28)
    oy = size - ov - max(1, size // 28)
    composite(canvas, size, scaled, ov, ox, oy)
    return bytes(canvas)


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    frames = read_ico_frames(SRC_ICON)
    if not frames:
        raise SystemExit("read %s failed" % SRC_ICON)
    _, cw, ch, crgba = frames[0]
    print("client icon: %dx%d" % (cw, ch))

    sizes = [16, 24, 32, 48, 64, 128, 256]
    out = []
    tmpdir = os.path.join(OUT_DIR, "_tmp")
    os.makedirs(tmpdir, exist_ok=True)
    for s in sizes:
        rgba = build_icon(s, crgba, cw, ch)
        png = write_png(os.path.join(tmpdir, "i%d.png" % s), s, s, rgba)
        out.append((s, png))
    write_ico(os.path.join(OUT_DIR, "install.ico"), out)
    write_ico(os.path.join(OUT_DIR, "uninstall.ico"), out)
    for f in os.listdir(tmpdir):
        os.remove(os.path.join(tmpdir, f))
    os.rmdir(tmpdir)
    print("install.ico / uninstall.ico generated (%d sizes)" % len(out))


if __name__ == "__main__":
    main()
