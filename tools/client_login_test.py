"""用真实客户端做登录测试，验证 Via 的协议翻译是否真的工作。

流程：启动指定版本的客户端 -> 连服务器 -> 看服务器日志里有没有该玩家的登录记录。
玩家名/UUID 用固定的假身份，服务器是 online-mode + LittleSkin，认证会失败，
所以只看「握手/登录协议被接受到哪一步」——服务端日志会记录
"lost connection" 或 "Disconnecting" 的原因，这足以区分：
  - "Outdated server! I'm still on X"  -> Via 没翻译该客户端协议
  - 认证失败/未知名玩家               -> 协议翻译成功，已经进到登录后阶段
"""
import json, os, subprocess, sys, time, re

MC = r'c:\Users\aa\Desktop\jyProject\软件\PCL2-2.13.1.1&HMCL-3.15.2\.minecraft'
JAVA = r'C:\Program Files\Java\jdk-26.0.2.1\bin\java.exe'
LOG = r'minecraft\playserver\logs\latest.log'


def build_cp(version):
    meta = json.load(open(os.path.join(MC, 'versions', version, f'{version}.json'), encoding='utf-8'))
    cp = [os.path.join(MC, 'versions', version, f'{version}.jar')]
    for lib in meta.get('libraries', []):
        p = lib.get('downloads', {}).get('artifact', {}).get('path')
        if p:
            cp.append(os.path.join(MC, 'libraries', p))
    return ';'.join(cp), meta.get('mainClass')


def log_size():
    try:
        return os.path.getsize(LOG)
    except OSError:
        return 0


def run_test(version, host='127.0.0.1', port=25565, name='TestProbe', wait=45):
    cp, main = build_cp(version)
    if not os.path.exists(os.path.join(MC, 'versions', version, f'{version}.json')):
        return f'{version}: 本地无此版本'
    start = log_size()
    cmd = [JAVA, '-cp', cp, main,
           '--version', version,
           '--accessToken', 'test',
           '--uuid', '00000000-0000-0000-0000-000000000001',
           '--username', name,
           '--userType', 'legacy',
           '--versionType', 'release',
           '--gameDir', os.path.join(MC, 'versions', version),
           '--server', f'{host}:{port}']
    proc = subprocess.Popen(cmd, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                            cwd=os.path.join(MC, 'versions', version))
    try:
        time.sleep(wait)
    finally:
        proc.terminate()
        try:
            proc.wait(10)
        except subprocess.TimeoutExpired:
            proc.kill()
    # 读新增日志
    with open(LOG, 'rb') as f:
        f.seek(start)
        tail = f.read().decode('utf-8', 'replace')
    interesting = []
    for line in tail.split('\n'):
        if re.search(r'(Outdated|outdated|Disconnect|lost connection|joined the game|logged in|Unknown|error)', line):
            interesting.append(line.strip()[:190])
    return f'{version}: ' + (' | '.join(interesting[:4]) if interesting else '服务器日志无相关记录')


if __name__ == '__main__':
    for v in sys.argv[1:]:
        print(run_test(v))
