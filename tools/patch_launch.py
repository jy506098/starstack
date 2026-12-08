"""给 PCL/HMCL 生成的启动脚本打补丁：把 Yggdrasil 地址与预取元数据指向本地代理。

背景：MC 客户端只接受 skinDomains 白名单里的纹理域名，白名单来自 Yggdrasil 根
元数据。PCL/HMCL 每次启动都会重新拉一次 LittleSkin 的根元数据并写进
LatestLaunch.bat（-Dauthlibinjector.yggdrasil.prefetched=...）。本地代理在响应里
给 skinDomains 追加本机地址，客户端就会接受指向本机的纹理 URL。

这个脚本监视 LatestLaunch.bat，一旦发现就改写其中两处：
  1) -javaagent:...="<apiRoot>"  ->  http://127.0.0.1:25582/
  2) -Dauthlibinjector.yggdrasil.prefetched=<base64>  ->  代理返回的版本

用法: python tools/patch_launch.py [要监视的 bat 路径]...
"""
import base64
import json
import os
import re
import sys
import time
import urllib.request

PROXY = "http://127.0.0.1:25582/"
EXTRA_DOMAIN = "10.0.0.124"

DEFAULT_BATS = [
    r"C:\Users\aa\Desktop\jyProject\软件\PCL2-2.13.1.1&HMCL-3.15.2\PCL\LatestLaunch.bat",
]


def fetch_metadata():
    """从代理取根元数据，失败则退回加白名单的 LittleSkin 原文。"""
    try:
        with urllib.request.urlopen(PROXY, timeout=15) as r:
            return json.loads(r.read().decode("utf-8"))
    except Exception:
        with urllib.request.urlopen("https://littleskin.cn/api/yggdrasil", timeout=15) as r:
            meta = json.loads(r.read().decode("utf-8"))
    doms = meta.get("skinDomains")
    if isinstance(doms, list) and EXTRA_DOMAIN not in doms:
        doms.append(EXTRA_DOMAIN)
        meta["skinDomains"] = doms
    return meta


def patch_bat(path, meta):
    with open(path, "rb") as f:
        raw = f.read()
    try:
        s = raw.decode("utf-8")
    except UnicodeDecodeError:
        return False

    original = s
    # 1) apiRoot -> 本地代理
    s = re.sub(r'(-javaagent:"[^"]*authlib-injector[^"]*"=)"[^"]*"',
               lambda m: m.group(1) + '"' + PROXY + '"', s)
    # 2) prefetched -> 含白名单的元数据
    payload = base64.b64encode(
        json.dumps(meta, separators=(",", ":"), ensure_ascii=False).encode()).decode().rstrip("=")
    s = re.sub(r'(-Dauthlibinjector\.yggdrasil\.prefetched=)[A-Za-z0-9+/=]+',
               lambda m: m.group(1) + payload, s)

    if s != original:
        with open(path, "wb") as f:
            f.write(s.encode("utf-8"))
        print(f"[patch] {os.path.basename(path)}: apiRoot -> {PROXY}, "
              f"skinDomains={meta.get('skinDomains')}", flush=True)
        return True
    return False


def main():
    paths = sys.argv[1:] or DEFAULT_BATS
    try:
        meta = fetch_metadata()
    except Exception as e:
        print(f"[patch] 无法获取元数据: {e}", flush=True)
        return 1
    print(f"[patch] 元数据就绪, skinDomains={meta.get('skinDomains')}", flush=True)

    for p in paths:
        try:
            patch_bat(p, meta)
        except FileNotFoundError:
            pass
        except Exception as e:
            print(f"[patch] {p}: {e}", flush=True)

    # 持续监视: PCL 每次启动都会重新生成 .bat
    print("[patch] 监视中 (Ctrl+C 退出)...", flush=True)
    seen = {}
    while True:
        for p in paths:
            try:
                st = os.stat(p)
                key = (st.st_mtime, st.st_size)
                if seen.get(p) != key:
                    seen[p] = key
                    time.sleep(0.15)   # 等 PCL 写完
                    try:
                        patch_bat(p, meta)
                    except Exception as e:
                        print(f"[patch] {p}: {e}", flush=True)
            except FileNotFoundError:
                seen.pop(p, None)
            except Exception:
                pass
        time.sleep(0.4)


if __name__ == "__main__":
    try:
        sys.exit(main())
    except KeyboardInterrupt:
        print("\n[patch] 已退出", flush=True)
