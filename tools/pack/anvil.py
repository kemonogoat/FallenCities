"""Lector de mapas de Java (Anvil 1.18 en adelante) con numpy: chunks, volúmenes, planos cenitales y vistas oblicuas. Solo lee.
Los datos del mapa se tratan como datos: no se ejecuta nada suyo. Usar siempre con `python -I`."""
import struct, zlib, gzip, os, re, zipfile, functools, collections
import numpy as np

def nbt(b):
    """NBT -> dict/list; los arrays de long quedan como numpy."""
    p = 0
    U = struct.unpack_from
    def s():
        nonlocal p
        n = U('>H', b, p)[0]; p += 2 + n
        return b[p - n:p].decode('utf-8', 'replace')
    def val(t):
        nonlocal p
        if t == 8: return s()
        if t == 10:
            d = {}
            while 1:
                k = b[p]; p += 1
                if k == 0: return d
                n = s(); d[n] = val(k)
        if t == 9:
            k = b[p]; n = U('>i', b, p + 1)[0]; p += 5
            return [val(k) for _ in range(n)]
        if t in (7, 11, 12):
            n = U('>i', b, p)[0]; p += 4; w = {7: 1, 11: 4, 12: 8}[t]; p += n * w
            return np.frombuffer(b, {7: '>i1', 11: '>i4', 12: '>u8'}[t], n, p - n * w)
        f, w = {1: ('>b', 1), 2: ('>h', 2), 3: ('>i', 4), 4: ('>q', 8), 5: ('>f', 4), 6: ('>d', 8)}[t]
        p += w
        return U(f, b, p - w)[0]
    t = b[0]; p = 1; s()
    return val(t)

def text(e):
    q = e.get('Properties'); n = e['Name']
    return n + '[' + ','.join('%s=%s' % (k, q[k]) for k in sorted(q)) + ']' if q else n

class World:
    """Paleta global de textos de bloque; el 0 es aire (o chunk sin generar)."""
    Y0, Y1 = -64, 320
    def __init__(s, root): s.dir = root + '/region'; s.pal = {'minecraft:air': 0, 'minecraft:cave_air': 0, 'minecraft:void_air': 0}; s.names = ['minecraft:air']; s.f = collections.OrderedDict(); s.c = collections.OrderedDict()
    def id(s, t):
        k = s.pal.get(t)
        if k is None: k = s.pal[t] = len(s.names); s.names.append(t)
        return k
    def regions(s):
        r = []
        for n in os.listdir(s.dir):
            m = re.fullmatch(r'r\.(-?\d+)\.(-?\d+)\.mca', n)
            if m and os.path.getsize(s.dir + '/' + n) > 8192: r.append((int(m[1]), int(m[2])))
        return sorted(r)
    def raw(s, cx, cz):
        k = (cx >> 5, cz >> 5)
        if k not in s.f:
            p = '%s/r.%d.%d.mca' % (s.dir, *k); s.f[k] = open(p, 'rb').read() if os.path.exists(p) else b''
            if len(s.f) > 6: s.f.popitem(last=False)
        s.f.move_to_end(k); f = s.f[k]
        if len(f) < 8192: return None
        o = struct.unpack_from('>I', f, ((cx & 31) + (cz & 31) * 32) * 4)[0] >> 8
        if not o: return None
        n, t = struct.unpack_from('>IB', f, o * 4096); d = f[o * 4096 + 5:o * 4096 + 4 + n]
        return nbt(gzip.decompress(d) if t == 1 else zlib.decompress(d) if t == 2 else d)
    def chunk(s, cx, cz):
        """(dict sección -> uint16[16,16,16] en y,z,x, lista de entidades de bloque) o None."""
        if (cx, cz) in s.c: s.c.move_to_end((cx, cz)); return s.c[cx, cz]
        t = s.raw(cx, cz); out = None
        if t and t.get('sections'):
            sec = {}
            for q in t['sections']:
                bs = q.get('block_states')
                if not bs: continue
                pal = np.array([s.id(text(e)) for e in bs['palette']], np.uint16)
                if 'data' not in bs:
                    if pal[0]: sec[q['Y']] = np.full((16, 16, 16), pal[0], np.uint16)
                    continue
                bits = max(4, (len(pal) - 1).bit_length()); per = 64 // bits; d = bs['data'].astype(np.uint64)
                v = (d[:, None] >> (np.arange(per, dtype=np.uint64) * np.uint64(bits))) & np.uint64((1 << bits) - 1)
                sec[q['Y']] = pal[v.reshape(-1)[:4096].astype(np.int64)].reshape(16, 16, 16)
            out = (sec, t.get('block_entities', []))
        s.c[cx, cz] = out
        if len(s.c) > 600: s.c.popitem(last=False)
        return out
    def vol(s, x0, y0, z0, x1, y1, z1):
        """uint16[y,z,x], extremos incluidos."""
        a = np.zeros((y1 - y0 + 1, z1 - z0 + 1, x1 - x0 + 1), np.uint16)
        for cx in range(x0 >> 4, (x1 >> 4) + 1):
            for cz in range(z0 >> 4, (z1 >> 4) + 1):
                c = s.chunk(cx, cz)
                if not c: continue
                xa, xb, za, zb = max(x0, cx * 16), min(x1, cx * 16 + 15), max(z0, cz * 16), min(z1, cz * 16 + 15)
                for sy, b in c[0].items():
                    ya, yb = max(y0, sy * 16), min(y1, sy * 16 + 15)
                    if ya > yb: continue
                    a[ya - y0:yb - y0 + 1, za - z0:zb - z0 + 1, xa - x0:xb - x0 + 1] = b[ya & 15:(yb & 15) + 1, za & 15:(zb & 15) + 1, xa & 15:(xb & 15) + 1]
        return a
    def ents(s, x0, z0, x1, z1):
        return [e for cx in range(x0 >> 4, (x1 >> 4) + 1) for cz in range(z0 >> 4, (z1 >> 4) + 1) for e in ((s.chunk(cx, cz) or (0, []))[1]) if x0 <= e['x'] <= x1 and z0 <= e['z'] <= z1]

# ---------- colores ----------
JAR = os.path.expanduser('~/.gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar')
@functools.lru_cache(1)
def tex():
    import io
    from PIL import Image
    z = zipfile.ZipFile(JAR); out = {}
    for n in z.namelist():
        if n.startswith('assets/minecraft/textures/block/') and n.endswith('.png'):
            a = np.asarray(Image.open(io.BytesIO(z.read(n))).convert('RGBA')).reshape(-1, 4); m = a[:, 3] > 60
            if m.any(): out[n[32:-4]] = a[m, :3].mean(0)
    return out
@functools.lru_cache(None)
def color(t):
    n = t.split('[')[0].split(':')[1]; T = tex()
    if n in ('water', 'kelp', 'kelp_plant', 'seagrass', 'tall_seagrass', 'bubble_column'): return (48, 96, 176)
    if n == 'lava': return (224, 96, 16)
    if 'leaves' in n: return (48, 92, 34)
    if n in ('vine', 'grass_block', 'short_grass', 'tall_grass', 'fern', 'large_fern', 'lily_pad', 'moss_carpet') or 'bush' in n: return (106, 154, 72)
    n = n.replace('waxed_', '').replace('infested_', '').replace('petrified_', '')
    c = [n, n + '_top', n + '_side', n + '_front']
    for a in ('_stairs', '_slab', '_wall', '_fence_gate', '_fence', '_button', '_pressure_plate', '_carpet', '_pane', '_bed', '_wall_banner', '_banner', '_wall_sign', '_sign', '_wood', '_hyphae', '_shelf'):
        if n.endswith(a): b = n[:-len(a)]; c += [b, b + 's', b + '_planks', b + '_wool', b + '_block', b + '_block_side', b + '_log', b + '_top', b + '_stem', b + '_side']
    if n.startswith('smooth_'): c += [n[7:] + '_block_bottom', n[7:] + '_top', n[7:]]
    for k in c:
        if k in T: return tuple(int(v) for v in T[k])
    return (130, 130, 130)

FLORA = re.compile('leaves|(^|_)vine|short_grass|tall_grass|^grass$|fern|(^|_)bush|sapling|dandelion|poppy|tulip|lichen|dripleaf|azalea|bamboo$|sugar_cane|mushroom$|snow$|moss_carpet|leaf_litter|wildflower|roots$|petals|orchid|allium|bluet|daisy|cornflower|lily|sunflower|lilac|rose|peony')
SOIL = re.compile('^(grass_block|dirt|coarse_dirt|podzol|rooted_dirt|dirt_path|mycelium|farmland|mud|sand|red_sand|sandstone|red_sandstone|stone|deepslate|granite|diorite|andesite|tuff|calcite|gravel|clay|bedrock|water|lava|.*_ore|pointed_dripstone|dripstone_block|smooth_basalt|snow_block|kelp.*|.*seagrass|moss_block|ice|packed_ice|bubble_column|amethyst.*|.*coral.*|sea_pickle|magma_block|obsidian)$')
def name(t): return t.split('[')[0].split(':', 1)[1]
def flags(names, rx): return np.array([bool(rx.search(name(t))) for t in names])
def lut(names): return np.array([color(t) for t in names], np.uint8)

def tops(v, skip=None):
    """Índice del bloque más alto por columna (y,z,x -> z,x); -1 si no hay."""
    m = v != 0
    if skip is not None: m &= ~skip[v]
    h = v.shape[0] - 1 - m[::-1].argmax(0)
    return np.where(m.any(0), h, -1)

def shade(h, c):
    d = np.zeros(h.shape); d[1:, 1:] = h[1:, 1:] - h[:-1, :-1]
    return np.clip(c * np.clip(1 + d * .06, .45, 1.35)[..., None], 0, 255).astype(np.uint8)

def oblique(v, names, front='S', rot=False):
    """Vista axonométrica (2 px por bloque): cara de delante, cara derecha y techo. front = lado hacia el que se mira."""
    k = {'S': 0, 'E': 3, 'N': 2, 'W': 1}[front]  # gira para que ese lado quede hacia el sur
    a = np.rot90(v, k, axes=(1, 2)) if k else v
    a = a[::-1].transpose(0, 1, 2)  # y hacia abajo
    H, D, W = a.shape; L = lut(names); im = np.full(((H + D // 2 + 2) * 2, (W + D // 2 + 2) * 2, 3), 205, np.uint8)
    for z in range(D):  # de atrás hacia delante
        s = a[:, z, :]; ys, xs = np.nonzero(s)
        if not len(ys): continue
        c = L[s[ys, xs]].astype(float)
        up = np.zeros(s.shape, bool); up[1:] = s[:-1] != 0
        px = xs * 2 + (D - 1 - z); py = ys * 2 + z + 1
        top = np.clip(c * 1.12, 0, 255); face = c * .82; sd = c * .6
        u = ~up[ys, xs]
        im[py, px] = face; im[py, px + 1] = face; im[py + 1, px] = face; im[py + 1, px + 1] = face
        im[py[u] - 1, px[u] + 1] = top[u]; im[py[u] - 1, np.minimum(px[u] + 2, im.shape[1] - 1)] = top[u]
        r = np.zeros(s.shape, bool); r[:, :-1] = s[:, 1:] != 0; w = ~r[ys, xs]
        im[py[w], px[w] + 2] = sd[w]; im[py[w] - 0 + 1, px[w] + 2] = sd[w]
    return im
