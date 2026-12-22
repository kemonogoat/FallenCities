"""Uso: python3 -I bake_bedrock.py <mapa/db> <lista.txt> <salida.zip>
Recorta edificios de un mundo de Minecraft BEDROCK del propio usuario y los deja en un paquete local (mismo formato que Mapa.saca).
Solo lee: trae su propio lector de LevelDB (sst con zlib) y de subchunks, sin dependencias. Las listas llevan una línea por edificio:
nombre x0 z0 x1 z1 frente usos botin [suelo=Y] [techo=Y] [mella=lado por el que se corta un edificio más largo]"""
import sys, os, re, zlib, struct, bisect, collections, array, json, random, zipfile

# ---------- LevelDB (solo lectura) ----------

def uv(b, p):
    r = s = 0
    while 1:
        c = b[p]; p += 1; r |= (c & 127) << s; s += 7
        if c < 128: return r, p

def block(f, o, n):
    f.seek(o); d = f.read(n + 5); t = d[n]; d = d[:n]
    return d if t == 0 else zlib.decompress(d, -15) if t == 4 else zlib.decompress(d)

def entries(b):
    n = struct.unpack_from('<I', b, len(b) - 4)[0]; end = len(b) - 4 - 4 * n; p = 0; k = b''
    while p < end:
        s, p = uv(b, p); u, p = uv(b, p); v, p = uv(b, p); k = k[:s] + b[p:p + u]; p += u; yield k, b[p:p + v]; p += v

def ik(k): return k[:-8], int.from_bytes(k[-8:], 'little')

class DB:
    def __init__(s, d, cache=24):
        s.t = []; s.mem = {}; s.c = collections.OrderedDict(); s.nc = cache
        for n in sorted(os.listdir(d)):
            p = os.path.join(d, n)
            if n.endswith('.ldb'):
                f = open(p, 'rb'); f.seek(-48, 2); x = f.read(48); q = 0
                for _ in range(2): _, q = uv(x, q)
                o, q = uv(x, q); z, q = uv(x, q); ks = []; hs = []
                for k, v in entries(block(f, o, z)): a, i = uv(v, 0); b, i = uv(v, i); ks.append(ik(k)[0]); hs.append((a, b))
                s.t.append((ik(next(entries(block(f, *hs[0])))[0])[0], ks[-1], ks, hs, f))
            elif n.endswith('.log'): s.log(open(p, 'rb').read())

    def log(s, d):
        p = 0; rec = b''
        while p + 7 <= len(d):
            if 32768 - p % 32768 < 7: p += 32768 - p % 32768; continue
            n, t = struct.unpack_from('<HB', d, p + 4)
            if t == 0 and n == 0: break
            rec += d[p + 7:p + 7 + n]; p += 7 + n
            if t in (1, 4):
                q = 12
                for _ in range(struct.unpack_from('<I', rec, 8)[0]):
                    y = rec[q]; q += 1; l, q = uv(rec, q); k = rec[q:q + l]; q += l; v = None
                    if y: l, q = uv(rec, q); v = rec[q:q + l]; q += l
                    s.mem[k] = v
                rec = b''

    def blk(s, i, j):
        k = (i, j)
        if k in s.c: s.c.move_to_end(k); return s.c[k]
        t = s.t[i]; r = {}
        for a, v in entries(block(t[4], *t[3][j])):
            u, q = ik(a)
            if u not in r or r[u][0] < q: r[u] = (q, v)
        s.c[k] = r
        if len(s.c) > s.nc: s.c.popitem(0)
        return r

    def get(s, k):
        """Valor con el número de secuencia más alto; None si no existe o está borrado."""
        if k in s.mem: return s.mem[k]
        b = None
        for i, t in enumerate(s.t):
            if t[0] <= k <= t[1]:
                j0 = bisect.bisect_left(t[2], k)
                for j in range(j0, min(len(t[2]), j0 + 2)):
                    e = s.blk(i, j).get(k)
                    if e and (b is None or e[0] > b[0]): b = e
        return b[1] if b and b[0] & 255 else None

# ---------- subchunks ----------

def nbt(b, p):
    """Compuesto raíz en little endian -> (dict, posición)."""
    def s(p): n = struct.unpack_from('<H', b, p)[0]; return b[p + 2:p + 2 + n].decode('utf8', 'replace'), p + 2 + n
    N = {1: '<b', 2: '<h', 3: '<i', 4: '<q', 5: '<f', 6: '<d'}
    def v(t, p):
        if t in N: return struct.unpack_from(N[t], b, p)[0], p + struct.calcsize(N[t])
        if t == 8: return s(p)
        if t == 9:
            e = b[p]; n = struct.unpack_from('<i', b, p + 1)[0]; p += 5; l = []
            for _ in range(n): x, p = v(e, p); l.append(x)
            return l, p
        if t == 10:
            d = {}
            while 1:
                t = b[p]; p += 1
                if t == 0: return d, p
                k, p = s(p); d[k], p = v(t, p)
        if t in (7, 11, 12): return None, p + 4 + struct.unpack_from('<i', b, p)[0] * {7: 1, 11: 4, 12: 8}[t]
        raise ValueError(t)
    t = b[p]; _, p = s(p + 1); return v(t, p)

def sub(v):
    """Capa de bloques de un subchunk -> (paleta [(nombre, estados)], 4096 índices en orden x,z,y). La segunda capa es solo agua."""
    if not v or v[0] not in (1, 8, 9): return None
    p = 1 if v[0] == 1 else 2 + (v[0] == 9)
    if v[0] != 1 and v[1] == 0: return None
    b = v[p] >> 1; p += 1; n = 1
    if b:
        k = 32 // b; m = (4095 + k) // k; w = array.array('I', v[p:p + 4 * m]); p += 4 * m
        if sys.byteorder == 'big': w.byteswap()
        q = (1 << b) - 1; sh = [j * b for j in range(k)]; ix = []
        for a in w: ix += [a >> s & q for s in sh]
        n = struct.unpack_from('<i', v, p)[0]; p += 4
    else:
        ix = bytes(4096)
        if v[p] != 10: p += 4
    pal = []
    for _ in range(n): d, p = nbt(v, p); pal.append((d['name'], tuple(sorted(d.get('states', {}).items()))))
    return pal, ix

# ---------- Bedrock -> Java 1.21.1 ----------

REN = dict(waterlily='lily_pad', web='cobweb', reeds='sugar_cane', grass_path='dirt_path', hardened_clay='terracotta', deadbush='dead_bush', mob_spawner='spawner', dirt_with_roots='rooted_dirt', magma='magma_block', melon_block='melon',
           lit_redstone_ore='redstone_ore', lit_deepslate_redstone_ore='deepslate_redstone_ore', trapdoor='oak_trapdoor', wooden_door='oak_door', wooden_button='oak_button', wooden_pressure_plate='oak_pressure_plate', small_dripleaf_block='small_dripleaf',
           stone_stairs='cobblestone_stairs', normal_stone_stairs='stone_stairs', normal_stone_slab='stone_slab', iron_chain='chain', waxed_copper='waxed_copper_block', azalea_leaves_flowered='flowering_azalea_leaves', trip_wire='tripwire', bubble_column='water', wall_banner='white_wall_banner',
           cave_vines_body_with_berries='cave_vines_plant', cave_vines_head_with_berries='cave_vines', short_dry_grass='short_grass', tall_dry_grass='short_grass', bush='short_grass', firefly_bush='short_grass', cactus_flower='', leaf_litter='', wildflowers='dandelion')
F6 = ('down', 'up', 'north', 'south', 'west', 'east')
OPP = dict(north='south', south='north', east='west', west='east')
LEFT = dict(north='west', west='south', south='east', east='north')
DIR = ('south', 'west', 'north', 'east')     # "direction" de camas, calabazas, trípodes...
STAIR = ('east', 'west', 'south', 'north')   # weirdo_direction y trampillas
RAIL = ('north_south', 'east_west', 'ascending_east', 'ascending_west', 'ascending_north', 'ascending_south', 'south_east', 'south_west', 'north_west', 'north_east')
CONN = {'none': 'none', 'short': 'low', 'tall': 'tall'}

def tr(name, st):
    """Texto de Java, '' = aire, None = no se sabe traducir (se cuenta aparte)."""
    ns, n = name.split(':', 1)
    if ns != 'minecraft': return None
    s = {k.split(':')[-1]: v for k, v in st}; o = {}; pop = lambda k, d=None: s.pop(k, d); tf = lambda v: 'true' if v else 'false'
    if n in ('air', 'structure_void', 'light_block', 'barrier', 'invisible_bedrock', 'info_update', 'reserved6'): return ''
    if 'double_slab' in n: n = n.replace('double_slab', 'slab'); o['type'] = 'double'; pop('vertical_half')
    b = REN.get(n, n)
    if not b: return ''
    if b in ('short_grass', 'dandelion'): s.clear()
    for k in ('update_bit', 'infiniburn_bit', 'deprecated', 'covered_bit', 'occupied_bit', 'drag_down', 'stability_check', 'stability'): pop(k)
    if 'pillar_axis' in s: o['axis'] = pop('pillar_axis')
    if 'vertical_half' in s: o['type'] = pop('vertical_half')
    if 'weirdo_direction' in s: o['facing'] = STAIR[pop('weirdo_direction')]; o['half'] = 'top' if pop('upside_down_bit') else 'bottom'
    if b.endswith('trapdoor'): o['facing'] = STAIR[pop('direction')]; o['half'] = 'top' if pop('upside_down_bit') else 'bottom'; o['open'] = tf(pop('open_bit'))
    elif b.endswith('_door'):
        # en Bedrock la dirección está girada un cuarto respecto a Java
        o['facing'] = LEFT[pop('cardinal_direction')]; o['half'] = 'upper' if pop('upper_block_bit') else 'lower'; o['hinge'] = 'right' if pop('door_hinge_bit') else 'left'; o['open'] = tf(pop('open_bit'))
    elif b == 'small_dripleaf': o['half'] = 'upper' if pop('upper_block_bit') else 'lower'
    elif 'upper_block_bit' in s: o['half'] = 'upper' if pop('upper_block_bit') else 'lower'
    elif 'upside_down_bit' in s: o['half'] = 'top' if pop('upside_down_bit') else 'bottom'
    if 'wall_post_bit' in s:
        o['up'] = tf(pop('wall_post_bit'))
        for d in OPP: o[d] = CONN[pop('wall_connection_type_' + d)]
    if 'persistent_bit' in s: pop('persistent_bit'); o['persistent'] = 'true'
    if n == 'vine':
        m = pop('vine_direction_bits'); o.update({d: tf(m >> i & 1) for i, d in enumerate(DIR)}); o['up'] = tf(m == 0)
    if 'multi_face_direction_bits' in s:
        m = pop('multi_face_direction_bits'); o.update({d: tf(m >> i & 1) for i, d in enumerate(('down', 'up', 'south', 'west', 'north', 'east'))})
    if 'torch_facing_direction' in s:
        d = pop('torch_facing_direction')
        if d in OPP: b = b.replace('torch', 'wall_torch'); o['facing'] = OPP[d]
    if 'facing_direction' in s:
        d = F6[pop('facing_direction')]
        if b.endswith('_button'): o['face'] = {'down': 'ceiling', 'up': 'floor'}.get(d, 'wall'); d = 'north' if d in ('down', 'up') else d
        if b != 'melon_stem': o['facing'] = d
    if 'block_face' in s: o['facing'] = pop('block_face')
    if 'coral_direction' in s: o['facing'] = ('west', 'east', 'north', 'south')[pop('coral_direction')]
    if b == 'bed': b = 'red_bed'; o['part'] = 'head' if pop('head_piece_bit') else 'foot'
    if b == 'chiseled_bookshelf': m = pop('books_stored'); o.update({'slot_%d_occupied' % i: tf(m >> i & 1) for i in range(6)})
    if 'cardinal_direction' in s: o['facing'] = pop('cardinal_direction')
    if 'direction' in s: o['facing'] = DIR[pop('direction')]
    if b == 'decorated_pot': o['facing'] = OPP[o['facing']]
    if b == 'small_dripleaf' or b == 'big_dripleaf':
        if pop('big_dripleaf_head', 1) == 0: b = 'big_dripleaf_stem'; pop('big_dripleaf_tilt')
        elif b == 'big_dripleaf': o['tilt'] = pop('big_dripleaf_tilt')
    if 'button_pressed_bit' in s: o['powered'] = tf(pop('button_pressed_bit'))
    if 'open_bit' in s: o['open'] = tf(pop('open_bit'))
    if 'triggered_bit' in s: o['triggered'] = tf(pop('triggered_bit'))
    if 'toggle_bit' in s: o['enabled'] = tf(not pop('toggle_bit'))
    if 'powered_bit' in s: o['powered'] = tf(pop('powered_bit'))
    if 'lit' in s: o['lit'] = tf(pop('lit'))
    if 'candles' in s: o['candles'] = pop('candles') + 1
    if 'cluster_count' in s: o['pickles'] = pop('cluster_count') + 1; pop('dead_bit')
    if 'coral_fan_direction' in s: pop('coral_fan_direction')
    if 'rail_direction' in s: o['shape'] = RAIL[pop('rail_direction')]
    if 'liquid_depth' in s: o['level'] = pop('liquid_depth')
    if b == 'snow_layer': b = 'snow'; o['layers'] = pop('height') + 1
    if 'kelp_age' in s: o['age'] = pop('kelp_age')
    if b in ('kelp', 'seagrass', 'tall_seagrass'):
        k = pop('sea_grass_type', '')
        if k.startswith('double'): b = 'tall_seagrass'; o['half'] = 'upper' if k.endswith('top') else 'lower'
    if 'growing_plant_age' in s:
        a = pop('growing_plant_age'); o['berries'] = tf('berries' in n)
        if b == 'cave_vines': o['age'] = a
    if b == 'pointed_dripstone': o['vertical_direction'] = 'down' if pop('hanging') else 'up'; t = pop('dripstone_thickness'); o['thickness'] = {'merge': 'tip_merge'}.get(t, t)
    if b == 'farmland': o['moisture'] = pop('moisturized_amount')
    if b in ('wheat', 'melon_stem'): o['age'] = pop('growth')
    if b == 'sweet_berry_bush': o['age'] = min(3, pop('growth') // 2 if s['growth'] > 3 else pop('growth'))
    if b in ('sugar_cane', 'cactus', 'cocoa'): o['age'] = pop('age')
    if 'age_bit' in s and 'sapling' in b: o['stage'] = pop('age_bit')
    if b == 'bamboo': o['stage'] = pop('age_bit'); o['leaves'] = pop('bamboo_leaf_size').replace('_leaves', '').replace('no', 'none'); o['age'] = int(pop('bamboo_stalk_thickness') == 'thick')
    if 'huge_mushroom_bits' in s:
        m = pop('huge_mushroom_bits'); on = {0: '', 1: 'unw', 2: 'un', 3: 'une', 4: 'uw', 5: 'u', 6: 'ue', 7: 'usw', 8: 'us', 9: 'use', 10: 'nsew', 14: 'udnsew', 15: 'udnsew'}[m]; o.update({d: tf(d[0] in on) for d in F6})
    if b == 'grass_block': o['snowy'] = 'false'
    if b in ('vault', 'trial_spawner', 'suspicious_sand', 'suspicious_gravel', 'sculk_sensor', 'sculk_catalyst', 'bee_nest', 'tripwire', 'tripwire_hook', 'oak_pressure_plate', 'infested_deepslate'): s.clear()
    if s: LEFTOVER[n + ' ' + ','.join(s)] += 1
    return 'minecraft:' + b + ('[' + ','.join('%s=%s' % e for e in sorted(o.items())) + ']' if o else '')
LEFTOVER = collections.Counter(); UNKNOWN = collections.Counter()

# ---------- mundo ----------

class World:
    """Volúmenes de índices a World.S (textos de Java; 0 = aire)."""
    def __init__(s, db): s.db = DB(db); s.S = ['']; s.I = {'': 0}; s.T = {}; s.unk = {}

    def id(s, p):
        k = s.T.get(p)
        if k is None:
            t = tr(*p)
            if t is None: t = ''; s.unk[p] = 1
            k = s.I.get(t)
            if k is None: k = s.I[t] = len(s.S); s.S.append(t)
            s.T[p] = k
        return k

    def load(s, x0, y0, z0, x1, y1, z1):
        """Caja con extremos incluidos -> array('H') en orden y,z,x."""
        sx, sy, sz = x1 - x0 + 1, y1 - y0 + 1, z1 - z0 + 1; a = array.array('H', bytes(2 * sx * sy * sz))
        for cx in range(x0 >> 4, (x1 >> 4) + 1):
            for cz in range(z0 >> 4, (z1 >> 4) + 1):
                for cy in range(y0 >> 4, (y1 >> 4) + 1):
                    v = s.db.get(struct.pack('<iiBb', cx, cz, 47, cy)); r = v and sub(v)
                    if not r: continue
                    ids = [s.id(p) for p in r[0]]
                    if not any(ids) and not any(p in s.unk for p in r[0]): continue
                    ix = r[1]; ys = range(max(y0, cy * 16), min(y1, cy * 16 + 15) + 1)
                    for x in range(max(x0, cx * 16), min(x1, cx * 16 + 15) + 1):
                        for z in range(max(z0, cz * 16), min(z1, cz * 16 + 15) + 1):
                            b = (x & 15) << 8 | (z & 15) << 4; o = ((ys[0] - y0) * sz + z - z0) * sx + x - x0
                            for y in ys:
                                k = ix[b | y & 15]
                                if ids[k]: a[o] = ids[k]
                                elif r[0][k] in s.unk: UNKNOWN[r[0][k]] += 1
                                o += sx * sz
        return a

# ---------- recorte ----------

SOIL = set('grass_block dirt coarse_dirt podzol sand rooted_dirt clay gravel sandstone red_sand mycelium mud farmland dirt_path snow_block magma_block'.split())
ROCK = set('stone granite diorite andesite deepslate tuff bedrock calcite smooth_basalt dripstone_block pointed_dripstone cobblestone obsidian infested_stone'.split())
WET = ('water', 'kelp', 'seagrass', 'lava', 'lily_pad', 'sugar_cane', 'sea_pickle', 'coral', 'bubble')
PLANT = re.compile('grass$|fern$|tulip$|dandelion|azure_bluet|poppy|orchid|daisy|cornflower|peony|rose_bush|sapling|berry_bush|dead_bush|mushroom$|azalea$|dripleaf|moss_carpet|^wheat|melon_stem|candle|^snow$')
BAN = ('command_block', 'structure_', 'jigsaw', 'portal', 'tripwire', 'piston', 'ender_chest', 'shulker_box', 'vault')
THIN = re.compile('stairs|slab|wall|fence|pane|vine|torch|door|ladder|chain|bars|carpet|cobweb|button|lichen|blossom|candle|rail|pot$|head$|skull|banner|bed$|lantern|hopper')

def name(t): return t[10:].split('[')[0]
def full(t): n = name(t); return bool(t) and not (THIN.search(n) and 'type=double' not in t) and not PLANT.search(n) and not any(w in n for w in WET)
def cell(t):
    n = name(t)
    if any(w in n for w in BAN) or n in ('fire', 'tnt', 'snow'): return ''
    if n == 'bedrock': return 'minecraft:deepslate'
    if n in ('yellow_wool', 'white_concrete'): return 'minecraft:stone_bricks'  # relleno de trabajo que el autor dejó a la vista
    if n.endswith('_ore'): return 'minecraft:stone'
    if 'chest' in n: return 'minecraft:barrel[facing=up]'
    return t

def var(n):
    o = bytearray()
    while n > 127: o.append(n & 127 | 128); n >>= 7
    o.append(n); return bytes(o)

def encode(S, a, sx, sy, sz, g, loot):
    """a: índices a S con S[0] = no tocar y S[1] = aire."""
    pal = {0: 0, 1: 1}; txt = []; runs = bytearray(); last = -1; n = 0
    for k in a:
        if k == last: n += 1; continue
        if n: runs += var(pal[last]) + var(n)
        if k not in pal: pal[k] = len(pal); txt.append(S[k])
        last = k; n = 1
    runs += var(pal[last]) + var(n); utf = lambda s: struct.pack('>H', len(s.encode())) + s.encode()
    return struct.pack('>5H', sx, sy, sz, g, len(txt)) + b''.join(map(utf, txt)) + struct.pack('>I', len(runs)) + bytes(runs) + struct.pack('>I', 0) + struct.pack('>I', len(loot)) + b''.join(struct.pack('>i', i) + utf(t) for i, t in sorted(loot.items()))

def saca(W, ln):
    q = ln.split(); nom, (x0, z0, x1, z1), side, use, kind = q[0], map(int, q[1:5]), q[5], q[6], q[7]; op = dict(e.split('=') for e in q[8:] if '=' in e)
    gr = int(op['suelo']); y1 = int(op.get('techo', 318)); w0, d0 = x1 - x0 + 1, z1 - z0 + 1
    src = W.load(x0, gr, z0, x1, y1, z1); h0 = y1 - gr + 1; L = w0 * d0
    # clases por estado
    N = [name(t) for t in W.S]; wet = [any(w in n for w in WET) for n in N]; soil = [n in SOIL for n in N]; rock = [n in ROCK or n.endswith('_ore') for n in N]; moss = [n == 'moss_block' for n in N]
    plant = [bool(n) and bool(PLANT.search(n)) for n in N]; log = [n.endswith(('_log', '_wood', '_fence')) and not n.startswith('stripped') for n in N]; leaf = [n.endswith('leaves') for n in N]
    # huella de la obra: fuera de ella (y de dos bloques de margen para lo que cuelga) no queda nada
    work = [any(w in n for w in ('brick', '_stairs', '_slab', '_wall', 'polished')) for n in N]; foot = {i % L for i in range(L, len(src)) if work[src[i]]}
    base = {i % L for i in range(min(len(src), 9 * L)) if work[src[i]]}
    # más lo que queda encerrado entre muros: suelos interiores de musgo o piedra
    rx, rz = {}, {}
    for i in base: x, z = i % w0, i // w0; q = rx.setdefault(z, [x, x]); q[0] = min(q[0], x); q[1] = max(q[1], x); q = rz.setdefault(x, [z, z]); q[0] = min(q[0], z); q[1] = max(q[1], z)
    base |= {z * w0 + x for z in rx for x in range(rx[z][0], rx[z][1] + 1) if x in rz and rz[x][0] <= z <= rz[x][1]}
    near = bytearray(L)
    for i in foot:
        for dz in range(-2, 3):
            for dx in range(-2, 3):
                if 0 <= i % w0 + dx < w0 and 0 <= i // w0 + dz < d0: near[i + dz * w0 + dx] = 1
    # 1) agua fuera; el terreno que se comía las plantas bajas, también
    dug = bytearray(len(src)); low = min(h0, 18); soft = lambda k: k == 0 or wet[k] or plant[k] or log[k] or leaf[k]
    for i in range(L):
        y = 1
        while y < low:
            k = src[y * L + i]
            if not (soil[k] or rock[k] or moss[k]): y += 1; continue
            y2 = y
            while y2 < h0 and (soil[src[y2 * L + i]] or rock[src[y2 * L + i]] or moss[src[y2 * L + i]]): y2 += 1
            run = range(y, y2); dirt = [u for u in run if soil[src[u * L + i]]]; b = src[(y - 1) * L + i]; end = y2 >= h0 or soft(src[y2 * L + i])
            if dirt:
                u0 = y if y == 1 and not work[b] else dirt[0]; u1 = y2 if end else dirt[-1] + 1
                for u in range(u0, u1): src[u * L + i] = 0; dug[u * L + i] = 1
            elif y == 1 and end and not work[b]:  # roca o musgo del cerro, sin obra debajo
                for u in run: src[u * L + i] = 0; dug[u * L + i] = 1
            y = y2
    # 2) árboles que crecían en ese terreno o fuera de la huella
    st = [i for i in range(L, len(src)) if log[src[i]] and (not near[i % L] or dug[i - L] or i < 2 * L and (soil[src[i - L]] or moss[src[i - L]]))]; gone = {i: 0 for i in st}
    for i in range(L, len(src)):
        if wet[src[i]] or not near[i % L] and not log[src[i]] and not leaf[src[i]]: src[i] = 0
    while st:
        nx = []
        for i in st:
            d = gone[i]; X = i % L % w0; Z = i % L // w0
            for dy in (-1, 0, 1):
                for dz in (-1, 0, 1):
                    for dx in (-1, 0, 1):
                        if not (0 <= X + dx < w0 and 0 <= Z + dz < d0): continue
                        j = i + dy * L + dz * w0 + dx
                        if j < L or j >= len(src) or j in gone: continue
                        k = src[j]
                        if log[k]: gone[j] = 0; nx.append(j)
                        elif leaf[k] and d < 5: gone[j] = d + 1; nx.append(j)
        st = nx
    for i in gone: src[i] = 0
    for i in range(L, len(src)):
        if src[i] and not near[i % L]: src[i] = 0
    if 'mella' in op:  # el recorte parte un edificio largo: el corte se deja roto, no plano
        r = random.Random(nom); G = [[r.random() for _ in range(40)] for _ in range(80)]
        for i in range(len(src)):
            if not src[i]: continue
            X, Z, y = i % L % w0, i % L // w0, i // L; v, u = {'N': (Z, X), 'S': (d0 - 1 - Z, X), 'W': (X, Z), 'E': (w0 - 1 - X, Z)}[op['mella']]
            if v > 16: continue
            a0, b0 = u / 6, y / 6; p, q0 = int(a0), int(b0); a0 -= p; b0 -= q0
            if v < 14 * (G[p][q0] * (1 - a0) * (1 - b0) + G[p + 1][q0] * a0 * (1 - b0) + G[p][q0 + 1] * (1 - a0) * b0 + G[p + 1][q0 + 1] * a0 * b0) + y * .12: src[i] = 0
    # 3) plantas sin apoyo
    for i in range(L, len(src)):
        if plant[src[i]]:
            b = src[i - L]
            if b == 0 or i < 2 * L and (soil[b] or i % L not in base) or wet[b]: src[i] = 0
    # 4) trozos que no llegan al suelo o que no llevan obra (edificios vecinos, copas cortadas, matas sueltas)
    seen = bytearray(len(src)); loose = 0
    for i0 in range(len(src)):
        if seen[i0] or not src[i0]: continue
        st = [i0]; seen[i0] = 1; part = array.array('I'); ok = False
        while st:
            i = st.pop(); X = i % L % w0; Z = i % L // w0; part.append(i); ok = ok or bool(work[src[i]])
            for dy in (-1, 0, 1):
                for dz in (-1, 0, 1):
                    for dx in (-1, 0, 1):
                        if not (0 <= X + dx < w0 and 0 <= Z + dz < d0): continue
                        j = i + dy * L + dz * w0 + dx
                        if 0 <= j < len(src) and not seen[j] and src[j]: seen[j] = 1; st.append(j)
        if not ok or i0 >= 2 * L:  # se recorre de abajo arriba: i0 es su celda más baja
            loose += len(part)
            for i in part: src[i] = 0
    tp = max(i for i in range(len(src)) if src[i]) // L
    # 5) al volumen final, con la fachada en el borde de la calle
    sx, sz = -(-w0 // 16) * 16, -(-d0 // 16) * 16; px = {'W': 0, 'E': sx - w0}.get(side, (sx - w0) // 2); pz = {'N': 0, 'S': sz - d0}.get(side, (sz - d0) // 2)
    sy = tp + 2; lay = sx * sz; S = [None, '']; I = {None: 0, '': 1}; T = []
    for t in W.S:
        c = cell(t)
        if c not in I: I[c] = len(S); S.append(c)
        T.append(I[c])
    a = array.array('H', bytes(2 * lay * sy)); loot = {}
    for y in range(sy):
        for z in range(d0):
            o = (y * sz + z + pz) * sx + px; p = (y * d0 + z) * w0
            for x in range(w0):
                k = src[p + x] if y < h0 else 0
                if y == 0 and (k == 0 or soil[k] or wet[k] or plant[k] or log[k] or leaf[k] or rock[k] and N[k] not in ('stone', 'andesite', 'cobblestone') or z * w0 + x not in base): continue
                a[o + x] = T[k]
                if S[T[k]].startswith(('minecraft:barrel', 'minecraft:dispenser', 'minecraft:dropper')): loot[o + x] = kind
    # 6) barriles junto a las paredes de dentro si trae pocos
    F = [True] + [full(t) for t in S[1:]]; LF = [bool(t) and 'leaves' in t for t in S]; DR = [bool(t) and 'door' in t for t in S]; BAR = I.setdefault('minecraft:barrel[facing=up]', len(S))
    if BAR == len(S): S.append('minecraft:barrel[facing=up]'); F.append(True); LF.append(False); DR.append(False)
    r = random.Random(nom); want = min(200, max(3, w0 * d0 * tp // 850)); orig = len(loot)
    for _ in range(40000):
        if len(loot) >= want: break
        x, z, y = r.randrange(2, sx - 2), r.randrange(2, sz - 2), r.randrange(1, max(2, sy - 4)); i = (y * sz + z) * sx + x
        if a[i] != 1 or a[i + lay] != 1 or not F[a[i - lay]] or LF[a[i - lay]]: continue
        if not any(F[a[i + u * lay]] for u in range(2, 7) if y + u < sy): continue
        w = [a[i + d] for d in (1, -1, sx, -sx)]
        if sum(F[k] for k in w) == 1 and sum(k == 1 for k in w) >= 2 and not any(DR[k] for k in w): a[i] = BAR; loot[i] = kind
    meta = dict(name='bedrock_' + nom, w=sx, d=sz, h=sy, g=0, front=side, use={u.split(':')[0]: int(u.split(':')[1]) for u in use.split(',')})
    # huecos por los que se entra desde cada lado (con un escalón como mucho); sin ninguno en la fachada, se abre un boquete
    solid = [k > 1 and F[k] for k in range(len(S))]; door = {}; hole = ''
    lane = lambda s, u, v: (v if s == 'N' else sz - 1 - v) * sx + u + lay if s in 'NS' else u * sx + (v if s == 'W' else sx - 1 - v) + lay
    def ways(s):
        n = 0; U = range(3, (sx if s in 'NS' else sz) - 3)
        wall = min((v for u in U for v in range((sz if s in 'NS' else sx) // 2) if solid[a[lane(s, u, v)]] or solid[a[lane(s, u, v) + lay]]), default=0)
        for u in U:
            for v in range((sz if s in 'NS' else sx) // 2):
                i = lane(s, u, v)
                if solid[a[i + lay]] or solid[a[i]] and solid[a[i + 2 * lay]]: break
                if v > wall + 1 and any(solid[a[i + j * lay]] for j in range(2, 15) if j + 2 < sy): n += 1; break
        return n
    for s in 'NESW': door[s] = ways(s)
    if not door[side]:
        W0 = sx if side in 'NS' else sz; dep = (sz if side in 'NS' else sx) // 2; best = None
        for u in sorted(range(4, W0 - 5), key=lambda u: abs(u - W0 // 2)):
            t = next((v for v in range(dep) if solid[a[lane(side, u, v) + lay]]), None)
            if t is None: continue
            e = next((v for v in range(t, dep) if all(not solid[a[lane(side, u + d, v) + j * lay]] for d in (0, 1) for j in (0, 1))), None)
            if e is not None and (best is None or e - t < best[2] - best[1]): best = (u, t, e)
        if best:
            u, t, e = best; hole = ' boquete %d' % (e - t)
            for v in range(max(0, t - 2), e):
                for d, h in ((-1, 2), (0, 3), (1, 3), (2, 1)):
                    for j in range(h):
                        i = lane(side, u + d, v) + j * lay
                        if a[i] > 1: a[i] = 1; loot.pop(i, None)
            door[side] = ways(side)
    print('%-24s %3dx%-3d h%3d calle %d botin %d (%d propios) sueltos %d arboles %d huecos %s frente %s%s' % (meta['name'], sx, sz, sy, gr, len(loot), orig, loose, len(gone), door, side, hole), flush=True)
    return meta, encode(S, a, sx, sy, sz, 0, loot)

def main(db, lst, out):
    W = World(db); items = []
    with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for ln in open(lst, encoding='utf8'):
            if ln.strip() and not ln.startswith('#'): m, b = saca(W, ln); items.append(m); z.writestr('b/' + m['name'] + '.bin', b)
        z.writestr('index.json', json.dumps({'format': 1, 'source': 'Bedrock (uso local, no redistribuir)', 'items': items}, indent=1))
    print(len(items), 'edificios | sin traducir:', dict(UNKNOWN) or 0, '| estados sin usar:', dict(LEFTOVER) or 0)

if __name__ == '__main__': main(*sys.argv[1:4])
