"""生成要塞清理清单：plugins/StarStackmc/structures-to-strip.txt

只列出主世界（主城）和创造一区/二区里含要塞方块的区块。
生存一区/二区保留要塞，不动。
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from scan_structures import scan  # noqa: E402

STRONGHOLD = {
    "minecraft:stone_bricks", "minecraft:mossy_stone_bricks", "minecraft:cracked_stone_bricks",
    "minecraft:chiseled_stone_bricks", "minecraft:stone_brick_stairs", "minecraft:stone_brick_slab",
    "minecraft:end_portal_frame", "minecraft:end_portal", "minecraft:nether_portal",
}

BASE = os.path.join(os.path.dirname(os.path.abspath(__file__)),
                    "..", "..", "minecraft", "playserver")
OUT = os.path.join(BASE, "plugins", "StarStackmc", "structures-to-strip.txt")

WORLDS = ["overworld", "world_creative1", "world_creative2"]


def main():
    lines = []
    for w in WORLDS:
        d = os.path.join(BASE, "world", "dimensions", "minecraft", w)
        if not os.path.isdir(d):
            continue
        hits = scan(d)
        chunks = set()
        for name, cs in hits.items():
            if name in STRONGHOLD:
                chunks |= cs
        for (cx, cz) in sorted(chunks):
            lines.append("%s %d %d" % (w, cx, cz))
        print("%s: %d 个含要塞方块的区块" % (w, len(chunks)))
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8") as f:
        f.write("# world cx cz —— 主世界/创造区要清掉的要塞区块（由 app/tools/make_strip_list.py 生成）\n")
        f.write("\n".join(lines) + "\n")
    print("已写入 %s（%d 行）" % (OUT, len(lines)))


if __name__ == "__main__":
    main()
