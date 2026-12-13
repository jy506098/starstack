"""扫描世界存档，找所有 7x7 空心黑曜石框。"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from region import World

def scan(w, x0, x1, z0, z1, y0, y1):
    # 先收集所有黑曜石坐标
    obs = set()
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if w.block(x, y, z) == 'minecraft:obsidian':
                    obs.add((x, y, z))
    rings = []
    for (x, y, z) in obs:
        # 候选：把 (x,y,z) 当作框的西北角
        ring = set()
        for i in range(7):
            ring.add((x+i, y, z)); ring.add((x+i, y, z+6))
            ring.add((x, y, z+i)); ring.add((x+6, y, z+i))
        if ring.issubset(obs):
            rings.append((x, y, z))
    # 去重（同一个框可能有多个角点入选）
    uniq = []
    for r in rings:
        if not any(abs(r[0]-u[0]) <= 6 and abs(r[1]-u[1]) <= 0 and abs(r[2]-u[2]) <= 6 for u in uniq):
            uniq.append(r)
    return uniq

if __name__ == '__main__':
    root = r'mc/playserver/world/dimensions/minecraft/overworld'
    w = World(root)
    regions = [
        ('hub  990..1020 / 990..1020 / y100..230', 990, 1020, 990, 1020, 100, 230),
        ('spawn 990..1030 / 975..1015 / y195..225', 990, 1030, 975, 1015, 195, 225),
    ]
    for label, x0, x1, z0, z1, y0, y1 in regions:
        print(f'== {label}')
        for r in scan(w, x0, x1, z0, z1, y0, y1):
            print(f'   框 NW角 x={r[0]} y={r[1]} z={r[2]}  (占 x{r[0]}..{r[0]+6}, z{r[2]}..{r[2]+6})')
