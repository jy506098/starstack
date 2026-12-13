"""打印某列的方块列表。"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from region import World
w = World(r'mc/playserver/world/dimensions/minecraft/overworld')
for arg in sys.argv[1:]:
    x, z = (int(v) for v in arg.split(','))
    print(f'--- 列 x={x} z={z}')
    for y in range(125, 148):
        b = w.block(x, y, z)
        if b != 'minecraft:air':
            print(f'    y={y}: {b}')
