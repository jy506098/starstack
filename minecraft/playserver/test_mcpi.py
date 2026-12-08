"""
StarStack MCPI 快速测试
连接 mc/server 的 MCPI bridge (RaspberryJuice 监听在 0.0.0.0:4711)
先在 MC 里用任意账号登录到主世界（默认 'world'），再跑这文件。

用法：
    python test_mcpi.py
    # 或指定 IP：
    MC_HOST=jy.yoliyo.cn python test_mcpi.py
"""
import os
from mcpi.minecraft import Minecraft
from mcpi import block

HOST = os.environ.get("MC_HOST", "127.0.0.1")
PORT = 4711

mc = Minecraft.create(HOST, PORT)
print(f"已连接 MCPI @ {HOST}:{PORT}")

# 玩家 ID 列表（无玩家在线会抛 RequestError）
try:
    ids = mc.getPlayerEntityIds()
    print(f"在线玩家 IDs: {ids}")
except Exception as e:
    print(f"无玩家在线（{type(e).__name__}）")
    ids = []

# 取玩家位置
for pid in ids:
    pos = mc.entity.getTilePos(pid)
    print(f"  player#{pid} @ ({int(pos.x)}, {int(pos.y)}, {int(pos.z)})")

# 放个石头在玩家脚边
if ids:
    me = ids[0]
    p = mc.entity.getTilePos(me)
    x, y, z = int(p.x) + 1, int(p.y), int(p.z) + 1
    mc.setBlock(x, y, z, block.STONE)
    print(f"放了 STONE @ ({x},{y},{z})")

# 发条消息给所有玩家
mc.postToChat("MCPI 接入测试成功！")
print("OK")