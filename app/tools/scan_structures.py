"""扫描世界里有没有要塞 / 下界传送门遗迹 / 末地传送门。

只看每个 section 的 palette（不用解码方块数据），很快。
用法: python app/tools/scan_structures.py [世界目录 ...]
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from region import Region  # noqa: E402

TARGETS = {
    "minecraft:end_portal_frame": "末地传送门框架(要塞)",
    "minecraft:end_portal": "末地传送门方块",
    "minecraft:nether_portal": "下界传送门方块",
    "minecraft:stone_bricks": "石砖(要塞)",
    "minecraft:mossy_stone_bricks": "苔石砖(要塞)",
    "minecraft:cracked_stone_bricks": "裂纹石砖(要塞)",
    "minecraft:chiseled_stone_bricks": "錾制石砖(要塞)",
    "minecraft:stone_brick_stairs": "石砖楼梯(要塞)",
    "minecraft:stone_brick_slab": "石砖台阶(要塞)",
    "minecraft:spawner": "刷怪笼(要塞/地牢)",
    "minecraft:iron_bars": "铁栏杆(要塞)",
}


def scan(world_dir):
    region_dir = os.path.join(world_dir, "region")
    if not os.path.isdir(region_dir):
        return {}
    hits = {}
    for fn in sorted(os.listdir(region_dir)):
        if not fn.endswith(".mca"):
            continue
        path = os.path.join(region_dir, fn)
        try:
            reg = Region(path)
        except Exception:
            continue
        try:
            rx = int(fn.split(".")[1])
            rz = int(fn.split(".")[2])
        except (IndexError, ValueError):
            reg.f.close()
            continue
        for cz in range(32):
            for cx in range(32):
                try:
                    c = reg.chunk(cx, cz)
                except Exception:
                    continue
                if not c:
                    continue
                for sec in c.get("sections", []) or []:
                    bs = sec.get("block_states")
                    if not bs:
                        continue
                    for e in bs.get("palette", []) or []:
                        name = e.get("Name") if isinstance(e, dict) else e
                        if name in TARGETS:
                            key = (rx * 32 + cx, rz * 32 + cz)
                            hits.setdefault(name, set()).add(key)
        reg.f.close()
    return hits


def main():
    base = os.path.join(os.path.dirname(os.path.abspath(__file__)),
                        "..", "..", "minecraft", "playserver", "world", "dimensions", "minecraft")
    worlds = sys.argv[1:] or ["world", "world_creative1", "world_creative2"]
    for w in worlds:
        d = os.path.join(base, w)
        print("=== %s ===" % w)
        if not os.path.isdir(d):
            print("  (目录不存在)")
            continue
        hits = scan(d)
        if not hits:
            print("  没有发现要塞 / 传送门遗迹")
            continue
        for name, chunks in sorted(hits.items(), key=lambda kv: -len(kv[1])):
            sample = sorted(chunks)[:6]
            print("  %-34s %-22s 区块数=%d  例: %s" % (
                name.replace("minecraft:", ""), TARGETS[name], len(chunks), sample))


if __name__ == "__main__":
    main()
