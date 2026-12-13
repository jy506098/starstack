"""从世界存档打印多层俯视图。"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from region import World

SHORT = {
    'minecraft:obsidian': 'O', 'minecraft:end_portal': 'P',
    'minecraft:end_portal_frame': 'F', 'minecraft:air': '.',
    'minecraft:cyan_wool': 'c', 'minecraft:cyan_concrete': 'C',
    'minecraft:cyan_stained_glass': 'g', 'minecraft:light_blue_stained_glass': 'b',
    'minecraft:glass': 'G', 'minecraft:stone': 's', 'minecraft:deepslate': 'd',
    'minecraft:grass_block': 'h', 'minecraft:water': '~', 'minecraft:bedrock': 'B',
    'minecraft:sand': 'S', 'minecraft:bamboo': '|', 'minecraft:sugar_cane': 'y',
    'minecraft:oak_leaves': 'L', 'minecraft:end_stone': 'E',
    'minecraft:light_blue_concrete': 'k', 'minecraft:purple_stained_glass': 'v',
    'minecraft:amethyst_block': 'A', 'minecraft:tinted_glass': 'T',
    'minecraft:glass_pane': 'p', 'minecraft:cyan_glazed_terracotta': 't',
}

def main():
    root = r'mc/playserver/world/dimensions/minecraft/overworld'
    w = World(root)
    y0, y1 = int(sys.argv[1]), int(sys.argv[2])
    x0, x1 = int(sys.argv[3]), int(sys.argv[4])
    z0, z1 = int(sys.argv[5]), int(sys.argv[6])
    for y in range(y0, y1 + 1):
        print(f'--- y={y}  x={x0}..{x1}  z={z0}..{z1}')
        print('      ' + ''.join(str(x % 10) for x in range(x0, x1 + 1)))
        for z in range(z0, z1 + 1):
            row = ''
            for x in range(x0, x1 + 1):
                row += SHORT.get(w.block(x, y, z), '?')
            print(f'  z={z}: {row}')

if __name__ == '__main__':
    main()
