"""Recorta edificios de un mapa de Java (1.18 o posterior, también más nuevo que 1.21.1) y los deja en un paquete local.
Uso (con un python que tenga numpy, scipy y pillow, y siempre -I):
  bake_java.py laminas <mapa> <lista> <salida_>          láminas de los recortes para mirarlos
  bake_java.py saca    <mapa> <lista> <salida.zip> <prefijo> <origen>
Cada línea: nombre x0 z0 x1 z1 frente usos botin [suelo=Y] [techo=Y] [sotano=N] [borrar=x0,z0,x1,z1,y] [arboles=no] [tierra=no] [lana=no]
Nunca copia textos, órdenes, entidades ni el contenido de los contenedores: solo bloques."""
import sys, os, re, functools, zipfile, multiprocessing as mp
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np
from scipy import ndimage
import anvil as A, subst, packfile

DROP = re.compile('sign$|command_block|barrier|^light$|structure_|jigsaw|portal|tripwire$|^fire$|^soul_fire$|^tnt$|piston|^snow$|ender_chest|shulker_box|player_(wall_)?head|spawner|vault|^redstone_wire$|repeater|comparator|sculk_s|dragon_egg|beacon|copper_golem|dried_ghast|leaf_litter|cactus_flower|eyeblossom|resin_clump|^frogspawn$|sniffer_egg|turtle_egg|test_')
KEEP = ('facing', 'half', 'shape', 'type', 'axis', 'open', 'hinge', 'part', 'face', 'layers', 'rotation', 'north', 'south', 'east', 'west', 'up', 'down', 'lit', 'hanging', 'attachment', 'candles', 'pickles', 'level', 'vertical_direction', 'thickness', 'tilt', 'berries', 'age', 'flower_amount', 'attached', 'in_wall', 'orientation', 'slot_0_occupied', 'slot_1_occupied', 'slot_2_occupied', 'slot_3_occupied', 'slot_4_occupied', 'slot_5_occupied', 'has_book', 'bottom')
FALL = {'sand': 'sandstone', 'red_sand': 'red_sandstone', 'gravel': 'coarse_dirt'}
NEW = [('^iron_chain$|copper_chain$', 'chain'), ('copper_bars$', 'iron_bars'), ('copper_lantern$', 'lantern'), ('copper_torch$', 'torch'), ('copper_wall_torch$', 'wall_torch'), ('lightning_rod$', 'lightning_rod'), ('copper_chest$', 'barrel'),
       ('^pale_oak_leaves$', 'birch_leaves'), ('^(stripped_)?pale_oak_(.*)$', r'\1birch_\2'), ('^potted_', 'potted_fern'), ('^pale_moss_carpet$', 'moss_carpet'), ('^pale_moss_block$', 'moss_block'), ('^resin_brick(.*)$', r'red_nether_brick\1'), ('^chiseled_resin|^resin_block', 'red_nether_bricks'),
       ('^(bush|firefly_bush|short_dry_grass)$', 'short_grass'), ('^tall_dry_grass$', 'dead_bush'), ('^wildflowers$', 'pink_petals'), ('^creaking_heart$', 'dark_oak_log')]

@functools.lru_cache(1)
def vanilla(): return {n[len('assets/minecraft/blockstates/'):-5] for n in zipfile.ZipFile(A.JAR).namelist() if n.startswith('assets/minecraft/blockstates/')}

@functools.lru_cache(None)
def cell(t):
    """Texto para el paquete: '' = aire."""
    base, _, pr = t.partition('['); mod, n = base.split(':')
    if DROP.search(n): return ''
    if mod == 'minecraft':
        if n in ('lava', 'lava_cauldron'): return 'minecraft:magma_block'
        if n == 'bedrock': return 'minecraft:deepslate'
        if 'chest' in n and 'chiseled' not in n: return 'minecraft:barrel[facing=up]'
        if n in FALL: return 'minecraft:' + FALL[n]
        if n.endswith('concrete_powder'): n = n[:-7]
        if n.endswith('_shelf') and n not in vanilla():
            w = subst.wood(n) or 'oak'; f = re.search('facing=(\\w+)', pr); f = f[1] if f else 'north'
            return 'another_furniture:%s_shelf[facing=%s]|minecraft:%s_trapdoor[facing=%s,open=true]' % (w, f, w, f)
        if n == 'pale_hanging_moss': return 'minecraft:cave_vines[age=25,berries=false]' if 'tip=true' in pr else 'minecraft:cave_vines_plant[berries=false]'
        if n not in vanilla():
            o = n
            for p, r in NEW:
                if re.search(p, n): n = re.sub(p, r, n) if '\\' in r else r; break
            if n not in vanilla(): subst.MISS['minecraft:' + o] = subst.MISS.get('minecraft:' + o, 0) + 1; return ''
        pr = ','.join(k for k in pr.rstrip(']').split(',') if k.split('=')[0] in KEEP and not k.endswith('=false'))
        if n.endswith('_leaves'): pr = 'persistent=true'
        if n in ('furnace', 'smoker', 'blast_furnace', 'campfire', 'soul_campfire') : pr = pr.replace('lit=true', 'lit=false')
        return 'minecraft:' + n + ('[' + pr + ']' if pr else '')
    return subst.chain(t)

SOLIDSOIL = A.SOIL

WOOL = dict(brown='spruce_planks', red='bricks', white='calcite', gray='polished_andesite', light_gray='smooth_stone', black='polished_deepslate', yellow='birch_planks', orange='granite', green='mossy_stone_bricks')
def finished(c):
    """Lana que el autor usó de marca en lo que dejó a medias -> material de obra."""
    k = re.fullmatch('minecraft:(.*)_wool', c)
    return 'minecraft:' + WOOL.get(k[1], 'polished_andesite') if k else c

KIT = dict(office=['another_furniture:spruce_table|minecraft:spruce_slab', 'another_furniture:spruce_chair|minecraft:spruce_stairs', ''], industrial=['minecraft:barrel[facing=up]', 'create:andesite_casing', 'minecraft:barrel[facing=up]'],
           libros=['minecraft:bookshelf'] * 3, food=['another_furniture:oak_shelf|minecraft:oak_slab[type=top]', 'minecraft:composter', 'minecraft:barrel[facing=up]'])
def furnish(C, g, H, x0, z0, x1, z1, kit, R):
    """Naves que el autor dejó vacías: suelo de obra bajo techado y filas de estantes o mesas, con huecos."""
    roof = {(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1) if any(C.get((x, y, z)) for y in range(g + 4, H)) and C.get((x, g + 1, z), 'x') == '' and C.get((x, g + 2, z), 'x') == ''}
    # de puertas adentro: rodeado de más techo
    ins = {(x, z) for x, z in roof if sum((x + a, z + b) in roof for a in (-1, 0, 1) for b in (-1, 0, 1)) >= 6}
    for x, z in roof:
        if (x, g, z) not in C: C[x, g, z] = 'minecraft:polished_andesite' if (x // 3 + z // 3) % 4 else 'minecraft:cracked_stone_bricks'
    use = [(x, z) for x, z in sorted(ins) if all((x + a, z + b) in ins for a in (-1, 0, 1) for b in (-1, 0, 1))]
    if len(use) < .45 * len(roof): return  # ya está amueblado
    for x, z in use:
        if (z - z0) % 5 not in (2, 3) or (x - x0) % 11 in (0, 1, 2) or R.random() < .22: continue
        a = kit[(z - z0) % 5 - 2]
        if a: C[x, g + 1, z] = a
        if a and kit[2] and (z - z0) % 5 == 2 and R.random() < .6: C[x, g + 2, z] = kit[2]

def comps(m): return ndimage.label(m)[0]

def parse(ln):
    a = ln.split(); o = dict(q.split('=', 1) for q in a[8:]); return a[0], tuple(map(int, a[1:5])), a[5], a[6], a[7], o

W = None
def init(root): global W; W = A.World(root)

def ground(x0, z0, x1, z1):
    """Moda de la altura de la calle en el anillo de alrededor."""
    r = 4; v = W.vol(x0 - r, -40, z0 - r, x1 + r, 200, z1 + r); n = W.names
    fl = A.flags(n, A.FLORA) | A.flags(n, re.compile('_log|_wood')); h = A.tops(v, fl); h[r:-r, r:-r] = -1; h = h[h > 0]
    return int(np.bincount(h).argmax()) - 40 if len(h) else 64

def cut(ln):
    name, (x0, z0, x1, z1), f, uses, loot, o = parse(ln)
    gr = int(o['suelo']) if 'suelo' in o else ground(x0, z0, x1, z1)
    lo = gr - 16; v = W.vol(x0, lo, z0, x1, 319, z1).copy(); N = W.names; g = gr - lo
    if 'techo' in o: v[int(o['techo']) - lo + 1:] = 0
    if 'borrar' in o: a, b, c, d, y = map(int, o['borrar'].split(',')); v[y - lo:, max(b, z0) - z0:d - z0 + 1, max(a, x0) - x0:c - x0 + 1] = 0
    drop = np.array([t != 'minecraft:air' and cell(t) == '' for t in N]); v[drop[v]] = 0
    leaf = A.flags(N, re.compile('_leaves$')); log = A.flags(N, re.compile('_log$|_wood$|_stem$')); vine = A.flags(N, re.compile('^vine$|^cocoa$|glow_lichen'))
    hi = int(np.nonzero((v != 0).any((1, 2)))[0].max()) + 1; v = v[:hi + 1]; hi = len(v) - 1
    if o.get('arboles') == 'no':  # quita copas y ramas por encima del suelo
        t = v[g + 1:]; t[(leaf | log)[t]] = 0
    if o.get('tierra') == 'no': t = v[g + 1:]; t[(A.flags(N, SOLIDSOIL) | (A.flags(N, A.FLORA) & ~vine))[t]] = 0  # ladera que entraba en el edificio
    # copas de árboles de fuera del recorte: hojas sin tronco dentro
    m = leaf[v] | log[v]
    if m.any():
        L = comps(m); ok = np.unique(L[log[v]]); solid = v != 0
        # también se quedan las hojas de setos y jardineras, apoyadas en algo que no es planta
        base = m.copy(); base[0] = False; base[1:] &= solid[:-1] & ~m[:-1] & ~vine[v][:-1]; ok = np.union1d(ok, np.unique(L[base & leaf[v]])); v[m & ~np.isin(L, ok) & leaf[v]] = 0
    # enredaderas sin pared al lado ni otra encima
    while 1:
        w = vine[v]; q = np.pad((v != 0) & ~w, ((0, 0), (1, 1), (1, 1))); u = np.zeros_like(w); u[:-1] = v[1:] != 0
        out = w & ~(u | q[:, 1:-1, :-2] | q[:, 1:-1, 2:] | q[:, :-2, 1:-1] | q[:, 2:, 1:-1])
        if not out.any(): break
        v[out] = 0
    # agua que se derramaría: solo se queda la que tiene fondo y paredes
    wt = A.flags(N, re.compile('^water$|seagrass|^kelp|bubble_column'))
    while 1:
        w = wt[v]; w[:g + 1] = False
        if not w.any(): break
        p = np.pad(v == 0, ((0, 0), (1, 1), (1, 1)), constant_values=True); b = np.zeros_like(w); b[1:] = v[:-1] == 0
        out = w & (b | p[:, 1:-1, :-2] | p[:, 1:-1, 2:] | p[:, :-2, 1:-1] | p[:, 2:, 1:-1])
        if not out.any(): break
        v[out] = 0
    # lo que no se apoya en nada ni toca el resto (restos de vecinos, tejados cortados)
    fl = np.array([0 if t == 'minecraft:air' else 1 for t in N], bool)[v]; L = comps(fl); keep = np.unique(L[g][fl[g]]); u, c = np.unique(L[fl], return_counts=True)
    bad = [k for k, n in zip(u, c) if k not in keep and n < 400]; v[np.isin(L, bad) & fl] = 0
    while hi > g + 2 and np.count_nonzero(v[hi]) < 1: hi -= 1
    v = v[:hi + 1]
    # sótano: capas con bastantes bloques que no son del terreno
    soil = A.flags(N, SOLIDSOIL) | A.flags(N, A.FLORA); soil[0] = True; b = 0; area = v.shape[1] * v.shape[2]
    while b < int(o.get('sotano', 9)) and b < g and np.count_nonzero(~soil[v[g - b - 1]]) > area * .15: b += 1
    return name, v[g - b:], b, gr, f, uses, loot, o

def bake(a):
    ln, pre = a; name, v, g, gr, f, uses, loot, o = cut(ln); N = W.names; H, D, Wd = v.shape
    sx, sz = max(16, Wd), max(16, D)  # la parcela mide lo justo: así las casas quedan en hilera
    px = 0 if f == 'W' else sx - Wd if f == 'E' else (sx - Wd) // 2; pz = 0 if f == 'N' else sz - D if f == 'S' else (sz - D) // 2
    soil = A.flags(N, SOLIDSOIL); turf = A.flags(N, re.compile('^(grass_block|dirt|coarse_dirt|podzol|rooted_dirt|mycelium|water|moss_block|.*seagrass|kelp.*|gravel|mud|farmland)$')); C, L = {}, {}
    for y in range(H):
        for z in range(D):
            r = v[y, z]
            for x in range(Wd):
                k = int(r[x]); p = (x + px, y, z + pz)
                if y <= g and (k and (turf if y == g else soil)[k]): continue
                if y == g and not k: continue
                c = cell(N[k]) if k else ''; c = finished(c) if o.get('lana') == 'no' else c; C[p] = c
                if c.startswith(('minecraft:barrel', 'minecraft:dispenser', 'minecraft:dropper')): C[p] = c = 'minecraft:barrel[facing=up]'; L[p] = loot
    if o.get('lana') == 'no':
        import random
        furnish(C, g, H, px, pz, px + Wd - 1, pz + D - 1, KIT['libros'] if name == 'biblioteca' else KIT['office'] if loot in ('office', 'police', 'medicine', 'home') else KIT['industrial'] if 'ind:' in uses else KIT['food'], random.Random(name))
        for p, c in C.items():
            if c.startswith('minecraft:barrel'): L[p] = loot
    # si trae pocos contenedores se añaden barriles junto a las paredes de dentro
    import random
    R = random.Random(name); want = max(2, Wd * D * (H - g) // 5 // 170); solid = lambda p: C.get(p, 'x') not in ('',) and not re.search('leaves|carpet|vine|grass|door|slab|stairs|button|glass|fern|pane|fence|flower|torch', C.get(p, 'x'))
    for _ in range(6000):
        if len(L) >= want: break
        x, y, z = R.randrange(px + 1, max(px + 2, px + Wd - 1)), R.randrange(g + 1, max(g + 2, H - 2)), R.randrange(pz + 1, max(pz + 2, pz + D - 1))
        if C.get((x, y, z)) != '' or C.get((x, y + 1, z)) != '' or not solid((x, y - 1, z)): continue
        q = [(x + 1, y, z), (x - 1, y, z), (x, y, z + 1), (x, y, z - 1)]
        if sum(map(solid, q)) == 1 and sum(C.get(k) == '' for k in q) >= 2 and not any('door' in C.get(k, '') for k in q) and any(C.get((x, y + u, z), '') for u in range(2, 7)): C[x, y, z] = 'minecraft:barrel[facing=up]'; L[x, y, z] = loot
    # solo una parte de los barriles de adorno lleva botín
    if len(L) > want * 3: L = {k: L[k] for k in sorted(R.sample(sorted(L), want * 3))}
    H += 1; n = pre + '_' + name
    m = dict(name=n, w=sx, d=sz, h=H, g=g, front=f, use={k: float(w) for k, w in (q.split(':') for q in uses.split(','))})
    return m, packfile.encode(sx, H, sz, g, C, {}, L), gr, len(L), dict(subst.MISS)

def sheet(a):
    from PIL import Image, ImageDraw
    ln, w, h = a; name, v, g, gr, f, *_ = cut(ln); t = v.copy()
    im = Image.fromarray(A.oblique(t, W.names, f)); k = min(w / im.width, (h - 14) / im.height, 2); im = im.resize((max(1, int(im.width * k)), max(1, int(im.height * k)))) ; o = Image.new('RGB', (w, h), (205, 205, 205)); o.paste(im, (0, 14))
    ImageDraw.Draw(o).text((2, 1), '%s %dx%d h%d g%d y%d %s' % (name, v.shape[2], v.shape[1], v.shape[0] - g, g, gr, f), fill=(200, 0, 0)); return o

def main(a):
    ls = [l for l in open(a[2]).read().split('\n') if l.strip() and not l.startswith('#')]
    with mp.Pool(3, init, (a[1],)) as p:
        if a[0] == 'laminas':
            from PIL import Image
            c, w, h, per = 6, int(os.environ.get("AN", 250)), int(os.environ.get("AL", 230)), 30; r = p.map(sheet, [(l, w, h) for l in ls], 2)
            for i in range(0, len(r), per):
                s = r[i:i + per]; o = Image.new('RGB', (c * w, -(-len(s) // c) * h))
                for k, q in enumerate(s): o.paste(q, (k % c * w, k // c * h))
                o.save('%s%d.png' % (a[3], i // per))
        else:
            pk = packfile.Pack(a[3], a[5] + ' (uso local, no redistribuir)'); miss = {}
            for m, d, gr, n, q in p.imap(bake, [(l, a[4]) for l in ls], 1): pk.add(m, d); miss.update(q); print('%-30s %dx%d h%d g%d %s calle %d botin %d %d KB' % (m['name'], m['w'], m['d'], m['h'], m['g'], m['front'], gr, n, len(d) // 1024))
            pk.close(); print(len(ls), 'edificios', os.path.getsize(a[3]) // 1024, 'KB; sin regla:', miss)
if __name__ == '__main__': main(sys.argv[1:])
