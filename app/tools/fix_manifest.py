"""修复 jpackage 生成的 exe：补回被图标写入覆盖的清单 XML 头。

jpackage 往 exe 里写图标时，会把嵌入的 manifest 开头那一段覆盖掉，导致
manifest 缺少 `<?xml ...?>` 声明，Windows 启动时直接报
「应用程序的并行配置不正确 / 无效的 Xml 语法」。

做法：解析 PE 的资源目录，找到 RT_MANIFEST(24) 那一项，
在它的数据前面补上 XML 声明，并把该项的长度加上。

用法: python app/tools/fix_manifest.py <StarStack.exe>
"""
import struct
import sys

DECL = b'<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\r\n'
RT_MANIFEST = 24


def sections(data):
    pe = struct.unpack_from('<I', data, 0x3C)[0]
    n = struct.unpack_from('<H', data, pe + 6)[0]
    opt = struct.unpack_from('<H', data, pe + 20)[0]
    base = pe + 24 + opt
    out = []
    for k in range(n):
        off = base + k * 40
        vsize = struct.unpack_from('<I', data, off + 8)[0]
        vaddr = struct.unpack_from('<I', data, off + 12)[0]
        praw = struct.unpack_from('<I', data, off + 16)[0]
        out.append((vaddr, max(vsize, 1), praw))
    return out


def rva_to_off(data, secs, rva):
    for vaddr, vsize, praw in secs:
        if vaddr <= rva < vaddr + vsize:
            return praw + (rva - vaddr)
    return rva


def find_manifest_entry(data, secs):
    """返回 (条目在文件中的偏移, 数据在文件中的偏移)。"""
    pe = struct.unpack_from('<I', data, 0x3C)[0]
    opt = pe + 24
    dd = opt + (0x60 if struct.unpack_from('<H', data, pe + 20)[0] == 0x20b else 0x70)
    res_rva = struct.unpack_from('<I', data, dd + 2 * 8)[0]
    if not res_rva:
        return None
    res_off = rva_to_off(data, secs, res_rva)

    def walk(rel_off, level):
        named, ids = struct.unpack_from('<HH', data, rel_off + 12)
        count = named + ids
        for i in range(count):
            e = rel_off + 16 + i * 8
            name_id = struct.unpack_from('<I', data, e)[0]
            off_to = struct.unpack_from('<I', data, e + 4)[0]
            if level == 0:
                if name_id == RT_MANIFEST and not (off_to & 0x80000000):
                    leaf = rva_to_off(data, secs, res_rva + off_to)
                    data_entry = res_off + off_to
                    return data_entry
            elif not (off_to & 0x80000000):
                sub = rva_to_off(data, secs, res_rva + off_to)
                got = walk(sub, level + 1)
                if got:
                    return got
        return None

    return walk(res_off, 0)


def fix(path):
    data = bytearray(open(path, 'rb').read())
    i = data.find(b'<assembly ')
    if i < 0:
        print('  找不到 manifest，跳过')
        return False
    if data.rfind(b'<?xml', 0, i) >= 0:
        print('  manifest 完好')
        return False

    secs = sections(data)
    entry = find_manifest_entry(data, secs)
    if entry is None:
        print('  找不到 RT_MANIFEST 资源项，跳过')
        return False

    data_rva = struct.unpack_from('<I', data, entry)[0]
    size = struct.unpack_from('<I', data, entry + 4)[0]
    data_off = rva_to_off(data, secs, data_rva)
    if data_off != i:
        print('  manifest 数据偏移对不上（%d != %d），跳过' % (data_off, i))
        return False

    data[data_off:data_off] = DECL
    struct.pack_into('<I', data, entry + 4, size + len(DECL))
    open(path, 'wb').write(data)
    print('  已补回 manifest 声明 (+%d 字节)' % len(DECL))
    return True


if __name__ == '__main__':
    for p in sys.argv[1:]:
        print(p)
        fix(p)
