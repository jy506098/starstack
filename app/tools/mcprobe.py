"""只读探测服务器内存中的方块类型。

原理：execute if block <pos> <type> run setblock <marker> redstone_block
每次测试前把 marker 复位成 quartz_block，否则 setblock 无变化时不会回显。
"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from rcon import Rcon

MARKER = '1000 250 996'
TYPES = ('obsidian', 'end_portal_frame', 'end_portal', 'air', 'cyan_wool',
         'cyan_concrete', 'cyan_stained_glass', 'light_blue_stained_glass',
         'glass', 'stone', 'deepslate', 'grass_block', 'sand', 'water',
         'gravel', 'bamboo', 'oak_leaves', 'sugar_cane', 'end_stone')

SHORT = {'minecraft:obsidian': 'O', 'minecraft:end_portal': 'P',
         'minecraft:end_portal_frame': 'F', 'minecraft:air': '.',
         'minecraft:cyan_wool': 'c', 'minecraft:cyan_concrete': 'C',
         'minecraft:cyan_stained_glass': 'g', 'minecraft:light_blue_stained_glass': 'b',
         'minecraft:glass': 'G', 'minecraft:stone': 's', 'minecraft:deepslate': 'd',
         'minecraft:grass_block': 'h', 'minecraft:water': '~'}


class Probe:
    def __init__(self, rcon=None):
        self.rc = rcon or Rcon()

    def block(self, x, y, z):
        for t in TYPES:
            self.rc.cmd(f'setblock {MARKER} minecraft:quartz_block')
            r = self.rc.cmd(f'execute if block {x} {y} {z} minecraft:{t} '
                            f'run setblock {MARKER} minecraft:redstone_block')
            if 'Changed' in r:
                return t
        return '?'

    def layer(self, y, x0, x1, z0, z1):
        rows = []
        for z in range(z0, z1 + 1):
            row = ''
            for x in range(x0, x1 + 1):
                row += SHORT.get('minecraft:' + self.block(x, y, z), '?')
            rows.append(row)
        return rows


if __name__ == '__main__':
    p = Probe()
    if len(sys.argv) > 1 and sys.argv[1] == 'layer':
        y, x0, x1, z0, z1 = (int(v) for v in sys.argv[2:7])
        print(f'--- y={y}  x={x0}..{x1}  z={z0}..{z1}')
        print('      ' + ''.join(str(x % 10) for x in range(x0, x1 + 1)))
        for z, row in zip(range(z0, z1 + 1), p.layer(y, x0, x1, z0, z1)):
            print(f'  z={z}: {row}')
    else:
        for arg in sys.argv[1:]:
            x, y, z = (int(v) for v in arg.split(','))
            print(f'({x},{y},{z}) = {p.block(x, y, z)}')
