"""Formato del paquete: zip con index.json y un .bin por edificio.
bin (big endian): u16 sx, sy, sz, g; u16 n paleta + textos; corridas varint (índice, largo) en orden y,z,x; u32 n datos (i32 celda, texto SNBT); u32 n botín (i32 celda, texto categoría).
Índice 0 = no tocar el mundo, 1 = aire."""
import struct, zipfile, json, io

def utf(s): b = s.encode(); return struct.pack('>H', len(b)) + b
def var(n):
    o = bytearray()
    while n > 127: o.append(n & 127 | 128); n >>= 7
    o.append(n); return bytes(o)
def snbt(v):
    if isinstance(v, bool): return '1b' if v else '0b'
    if isinstance(v, dict): return '{' + ','.join(json.dumps(k) + ':' + snbt(x) for k, x in v.items()) + '}'
    if isinstance(v, list): return '[' + ','.join(snbt(x) for x in v) + ']'
    if isinstance(v, float): return repr(v) + 'd'
    if isinstance(v, int): return str(v)
    return json.dumps(v, ensure_ascii=False)

def encode(sx, sy, sz, g, cells, tags, loot):
    """cells: dict (x,y,z) con y desde 0 -> texto de bloque (cadena de alternativas) o '' = aire; ausente = no tocar."""
    pal = {None: 0, '': 1}; runs = bytearray(); last = None; n = 0
    get = cells.get
    for y in range(sy):
        for z in range(sz):
            for x in range(sx):
                c = get((x, y, z)); k = pal.get(c)
                if k is None: k = pal[c] = len(pal)
                if k == last: n += 1
                else:
                    if n: runs += var(last) + var(n)
                    last, n = k, 1
    runs += var(last) + var(n)
    i = lambda p: (p[1] * sz + p[2]) * sx + p[0]
    o = struct.pack('>HHHH', sx, sy, sz, g) + struct.pack('>H', len(pal) - 2) + b''.join(utf(p) for p in list(pal)[2:]) + struct.pack('>I', len(runs)) + bytes(runs)
    o += struct.pack('>I', len(tags)) + b''.join(struct.pack('>i', i(p)) + utf(t) for p, t in tags.items())
    o += struct.pack('>I', len(loot)) + b''.join(struct.pack('>i', i(p)) + utf(t) for p, t in loot.items())
    return o

class Pack:
    def __init__(s, path, source): s.z = zipfile.ZipFile(path, 'w', zipfile.ZIP_DEFLATED, compresslevel=9); s.items = []; s.source = source
    def add(s, meta, data): s.items.append(meta); s.z.writestr('b/' + meta['name'] + '.bin', data)
    def close(s): s.z.writestr('index.json', json.dumps({'format': 1, 'source': s.source, 'items': s.items}, indent=1)); s.z.close()
