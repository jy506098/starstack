"""读取玩家 .dat 里的最后位置。"""
import os, sys, os, gzip, glob
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from region import Reader, TAG_END

def read_nbt_gz(path):
    data = gzip.open(path, 'rb').read()
    r = Reader(data); t = r.u1(); r.string(); return r.payload(t)

for f in sorted(glob.glob(r'mc/playserver/world/players/*.dat')):
    try:
        d = read_nbt_gz(f)
        pos = d.get('Pos'); dim = d.get('Dimension')
        name = d.get('PlayerName') or d.get('Name') or ''
        if pos:
            print(f'{os.path.basename(f):40s} name={name:20s} dim={dim} pos=({pos[0]:.1f}, {pos[1]:.1f}, {pos[2]:.1f})')
    except Exception as e:
        print(f'{os.path.basename(f):40s} ERR {e}')
