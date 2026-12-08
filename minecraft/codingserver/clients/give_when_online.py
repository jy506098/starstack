"""玩家上线后自动把末地传送门相关物资发给他（可重复运行，发过就退出）。"""
import sys, time, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from python_client import CodingCore

GIVE = [
    "mc give jy_jy minecraft:end_portal_frame 16",
    "mc give jy_jy minecraft:ender_eye 16",
    "mc give jy_jy minecraft:diamond_pickaxe[enchantments={levels:{\"minecraft:silk_touch\":1}}]",
]

def main():
    for _ in range(240):          # 最多守 1 小时
        try:
            with CodingCore() as core:
                core._readline()
                if "jy_jy" in (core.command("mc list") or ""):
                    for g in GIVE:
                        print(core.command(g), flush=True)
                    print("已发放", flush=True)
                    return
        except Exception as e:
            print("等待中:", e, flush=True)
        time.sleep(15)
    print("超时未等到玩家上线", flush=True)

if __name__ == "__main__":
    main()
