"""扫描世界存档，找 7x7x1 的黑曜石空心框（外环 7x7 黑曜石，内部 5x5 非黑曜石）。"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from region import World

root = r'mc/playserver/world/dimensions/minecraft/overworld'
w = World(root)

def scan_dense(center_x, center_z, radius=40, ymin=120, ymax=160):
    hits = []
    for y in range(ymin, ymax + 1):
        for cx in range(center_x - radius, center_x + radius + 1, 1):
            for cz in range(center_z - radius, center_z + radius + 1, 1):
                # 判定 7x7 空心框：四角+四边中点都是黑曜石，内部 5x5 全不是黑曜石
                pts = []
                ok = True
                ring = []
                for i in range(7):
                    ring.append((cx + i, cz))
                    ring.append((cx + i, cz + 6))
                    ring.append((cx, cz + i))
                    ring.append((cx + 6, cz + i))
                for (x, z) in set(ring):
                    if w.block(x, y, z) != 'minecraft:obsidian':
                        ok = False
                        break
                if not ok:
                    continue
                inner = all(w.block(cx + dx, y, cz + dz) != 'minecraft:obsidian'
                            for dx in range(1, 6) for dz in range(1, 6))
                if inner:
                    hits.append((cx, y, cz))
    return hits

if __name__ == '__main__':
    cx = int(sys.argv[1]) if len(sys.argv) > 1 else 1004
    cz = int(sys.argv[2]) if len(sys.argv) > 2 else 1000
    r = int(sys.argv[3]) if len(sys.argv) > 3 else 40
    hits = scan_dense(cx, cz, r)
    print(f"7x7 黑曜石空心框候选 (中心 {cx},{cz} 半径 {r}):")
    for h in hits:
        print("   x=%d y=%d z=%d" % h)
    if not hits:
        print("   （无）")
