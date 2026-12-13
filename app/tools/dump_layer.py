"""打印世界某一层的俯视图。"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from region import World

SHORT = {
    'minecraft:obsidian': 'O', 'minecraft:end_portal': 'P',
    'minecraft:end_portal_frame': 'F', 'minecraft:air': '.',
    'minecraft:cyan_wool': 'c', 'minecraft:cyan_concrete': 'C',
    'minecraft:cyan_stained_glass': 'g', 'minecraft:light_blue_stained_glass': 'b',
    'minecraft:glass': 'G', 'minecraft:water': '~', 'minecraft:deepslate': 'd',
    'minecraft:stone': 's', 'minecraft:grass_block': 'h',
}

def dump(w, y, x0, x1, z0, z1):
    print(f"--- y={y}  x={x0}..{x1}  z={z0}..{z1}")
    print("      " + "".join(str(x % 10) for x in range(x0, x1 + 1)))
    for z in range(z0, z1 + 1):
        row = ""
        for x in range(x0, x1 + 1):
            b = w.block(x, y, z)
            row += SHORT.get(b, "?")
        print(f"  z={z}: {row}")
    print("  O=黑曜石 P=末地传送门 F=传送门框架 .=空气 c=青羊毛 C=青混凝土 g=青玻璃 b=淡蓝玻璃 G=玻璃")

if __name__ == '__main__':
    root = r'mc/playserver/world/dimensions/minecraft/overworld'
    w = World(root)
    y = int(sys.argv[1]); x0 = int(sys.argv[2]); x1 = int(sys.argv[3])
    z0 = int(sys.argv[4]); z1 = int(sys.argv[5])
    dump(w, y, x0, x1, z0, z1)
