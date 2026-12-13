"""把 PNG 解码成 ASCII art（无需第三方库）。"""
import sys, zlib, struct

def read_png(path):
    d = open(path, 'rb').read()
    assert d[:8] == b'\x89PNG\r\n\x1a\n', 'not png'
    pos = 8; idat = b''; w = h = bitd = ct = None
    plte = None; trns = None
    while pos < len(d):
        ln = struct.unpack('>I', d[pos:pos+4])[0]
        typ = d[pos+4:pos+8]; body = d[pos+8:pos+8+ln]
        if typ == b'IHDR':
            w, h, bitd, ct, comp, filt, inter = struct.unpack('>IIBBBBB', body)
        elif typ == b'PLTE': plte = body
        elif typ == b'tRNS': trns = body
        elif typ == b'IDAT': idat += body
        elif typ == b'IEND': break
        pos += 12 + ln
    raw = zlib.decompress(idat)
    ch = {0:1, 2:3, 3:1, 4:2, 6:4}[ct]
    bpp = max(1, ch * bitd // 8)
    stride = (w * ch * bitd + 7) // 8
    out = bytearray(); prev = bytearray(stride); p = 0
    for y in range(h):
        f = raw[p]; p += 1
        line = bytearray(raw[p:p+stride]); p += stride
        for i in range(stride):
            a = line[i-bpp] if i >= bpp else 0
            b = prev[i]
            c = prev[i-bpp] if i >= bpp else 0
            if f == 1: line[i] = (line[i] + a) & 255
            elif f == 2: line[i] = (line[i] + b) & 255
            elif f == 3: line[i] = (line[i] + (a+b)//2) & 255
            elif f == 4:
                pp = a + b - c
                pa, pb, pc = abs(pp-a), abs(pp-b), abs(pp-c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[i] = (line[i] + pr) & 255
        out += line; prev = line
    # 转成 RGBA 像素
    px = [[(0,0,0,0)] * w for _ in range(h)]
    for y in range(h):
        row = out[y*stride:(y+1)*stride]
        for x in range(w):
            if ct == 6: r,g,b,a = row[x*4:x*4+4]
            elif ct == 2: r,g,b,a = row[x*3:x*3+3] + (255,)
            elif ct == 3:
                i = row[x]; r,g,b = plte[i*3:i*3+3]
                a = trns[i] if trns and i < len(trns) else 255
            elif ct == 0: r=g=b=row[x]; a=255
            elif ct == 4: r=g=b=row[x*2]; a=row[x*2+1]
            px[y][x] = (r,g,b,a)
    return w, h, px

def ascii_art(path, cols=64):
    w, h, px = read_png(path)
    ramp = "@%#*+=-:. "
    out = []
    for y in range(h):
        line = ""
        for x in range(w):
            r,g,b,a = px[y][x]
            if a < 32: line += " "
            else:
                lum = (r*299 + g*587 + b*114)//1000
                line += ramp[min(len(ramp)-1, lum*(len(ramp)-1)//255)]
        out.append(line)
    return w, h, out

if __name__ == '__main__':
    w, h, art = ascii_art(sys.argv[1])
    print(f"{sys.argv[1]}: {w}x{h}")
    for i, line in enumerate(art):
        print(f"{i:2d} |{line}")
