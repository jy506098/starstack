"""按颜色分类打印皮肤图，并给出各标准区域的平均色。"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from png_ascii import read_png

def classify(r, g, b):
    mx, mn = max(r, g, b), min(r, g, b)
    if mx < 60: return 'K'          # 黑
    if mx - mn < 28:                # 低饱和
        if mx > 205: return 'W'     # 白
        if mx > 150: return 'w'     # 浅灰
        if mx > 95:  return 'g'     # 中灰
        return 'd'                  # 深灰
    if r > b and r > g:
        if b > g + 30: return 'M'   # 洋红/紫
        return 'R'                  # 红
    if b > r and b > g:
        if r > g + 40: return 'P'   # 紫
        return 'N'                  # 蓝
    if g >= r and g >= b: return 'G'  # 绿
    return 'S'                      # 肤色/棕

path = sys.argv[1]
w, h, px = read_png(path)
print(f'{path}  {w}x{h}   分类: P=紫 M=洋红 N=蓝 W=白 K=黑 S=肤色 G=绿 .=透明')
for y in range(h):
    row = ''
    for x in range(w):
        r, g, b, a = px[y][x]
        row += '.' if a < 32 else classify(r, g, b)
    print(f'{y:2d} |{row}')

def avg(x0, x1, y0, y1, label):
    rs = gs = bs = n = 0
    for y in range(y0, y1):
        for x in range(x0, x1):
            r, g, b, a = px[y][x]
            if a >= 128:
                rs += r; gs += g; bs += b; n += 1
    if n:
        print(f'  {label:14s} 平均 RGB=({rs//n:3d},{gs//n:3d},{bs//n:3d})  透明像素={100*(1-n/((x1-x0)*(y1-y0))):.0f}%')
    else:
        print(f'  {label:14s} 全透明')

print('\n标准 64x64 皮肤区域:')
avg(8, 16, 8, 16, '头-正面')
avg(0, 8, 8, 16, '头-右')
avg(16, 24, 8, 16, '头-左')
avg(24, 32, 8, 16, '头-后')
avg(8, 16, 0, 8, '头-顶')
avg(40, 48, 8, 16, '帽层-正面')
avg(20, 28, 16, 28, '身体-正面')
avg(28, 36, 16, 28, '身体-右')
avg(4, 8, 16, 28, '右臂')
avg(44, 48, 16, 28, '左臂')
avg(4, 8, 48, 60, '右腿')
avg(20, 24, 48, 60, '左腿')
avg(20, 28, 32, 44, '身体-外套层')
