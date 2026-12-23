"""Uso: bake_dc.py <carpeta de DeceasedCraft, DCTweaks .jar o su contenido extraído> [salida.zip o carpeta de Minecraft]. Convierte los edificios de DeceasedCraft del propio usuario en un paquete local."""
import sys, os, re, random, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import dc, subst, packfile

# distrito -> peso. core: centro; city: oficinas y pisos; shop: comercio; home: barrios; ind: industria; army: militar; wild: afueras y carretera; park
D = [('^fountain', dict(wild=1)), ('^park', dict(park=6)), ('casino|thering|timbertower|oasiscondo|verticalschool|courtyardofficetower|filmworkstower|officethefirst|taigaresidence', dict(core=10)), ('terraceplaza', dict(core=4, city=3)), ('gallery', dict(core=2, city=3)),
     ('flatmedium|flatapartment|policeapartment', dict(core=2, city=6)), ('workshop', dict(city=3, ind=3)), ('hotel', dict(core=7, city=6)), ('office', dict(core=9, city=9)), ('apartmentsmall', dict(city=8, shop=3)),
     ('hospital', dict(city=2, shop=1.5)), ('communitycenter', dict(shop=1.5, home=.8)), ('gasstation', dict(shop=1.5, home=.6, wild=3)), ('policestation|polyclinic', dict(shop=1.5, home=.6)), ('cafe|convenientstore|gunstore', dict(shop=6, city=2)),
     ('clothstore|fastfood|flowershop|hardware|sushi', dict(shop=8, city=1)), ('residentialsurvivor', dict(home=2)), ('residential', dict(home=10)), ('sunken', dict(city=2, park=6)),
     ('factory|processing|warehouse|arcfurnace|storageyard|workerquarters|pumpjack', dict(ind=9)), ('nuclearpowerplant|laboratory', dict(ind=4)), ('airforce|alien|military', dict(army=8)), ('cabin|farmhouse|campsite|planecrash|treehouse|hideout|seahouse|villager|foodtruck', dict(wild=6))]
WILD = ('cabin', 'farmhouse', 'campsite', 'hideout', 'treehouse', 'villager', 'foodtruck', 'planecrash')
FRONT = {k: f for f, l in dict(  # correcciones a mano del lado de la entrada, vistas una a una
    N='terraceplaza convenientstore policestation communitycenter', S='laboratory flowershop hardwarestoreie premiumclothstore pumpjack workshop scattered_cabin',
    E='office1a office1b policeoffice1 polyclinic', W='cafe gasstation gasstation_big gunstore restaurantsushi residentialb apartmentsmallabroken arcfurnace processingunita militarybase alienresearch scattered_cabin_2').items() for k in l.split()}
GROUND = dict(cabin2=3, campsite1=3, scattered_cabin_2=3, scattered_hideout_1=3)  # el terreno de la pieza está una capa más alto
# de mar, repetidos o casi vacíos
OUT = set('planecrash1 scattered_seahouse scattered_foodtruck_1 park_1 park_4 park_5 park_6 park_9 fountain_6 fountain_highrise_office_roadblock fountain_highrise_office_trash'.split())
LOOT = [('hospital|polyclinic', 'hospital'), ('laboratory|alien', 'lab'), ('military|airforce', 'military'), ('police', 'police'), ('gunstore', 'guns'), ('office|filmworks|courtyard', 'office'), ('school', 'school'), ('factory|warehouse|processing|arcfurnace|storageyard|pumpjack|nuclear', 'industrial'),
        ('hardware|workshop', 'tools'), ('clothstore', 'clothes'), ('fastfood|sushi|cafe|convenient', 'food'), ('gasstation', 'garage'), ('flowershop|gallery|community', 'shop_mix'), ('casino|bank', 'bank'), ('camp|cabin|hideout|treehouse|survivor', 'camp'), ('farm', 'farm'), ('plane', 'plane'), ('sunkenclub', 'food')]

def loot(name, block, y):
    b = block.split(':')[1]
    if 'policeapartment' in name and y >= 6: return 'home'
    if re.search('hospital|polyclinic|laborat|alien', name):  # los cajones de cocina hacen de muebles de consulta
        if re.search('fridge|freezer|cooler|food', b): return 'kitchen'
    elif re.search('kitchen|fridge|freezer|cooler|bread|food|canned|market', b): return 'kitchen'
    if re.search('medic|pills|locker$', b) and 'hospital' in name: return 'medicine'
    if re.search('trash|recycle', b): return 'trash'
    k = next((v for p, v in LOOT if re.search(p, name)), 'home')
    return k

def front(cells, sx, sz, g):
    s = [0.0] * 4  # N E S O
    for (x, y, z), c in cells.items():
        if not g <= y <= g + 3: continue
        d = (z, sx - 1 - x, sz - 1 - z, x)
        door = c and 'door' in c and 'trapdoor' not in c
        for k in range(4):
            if door and d[k] < 8: s[k] += 3 - d[k] * .3
            elif c == '' and d[k] == 0 and y == g + 1: s[k] += .15
    return s.index(max(s))

def jobs(src):
    lc = dc.LC(src); P = lambda d: sorted(os.listdir(lc.root + d))
    for b in P('buildings'):
        if b.startswith(('building_', 'scattered', 'villager')):
            q = lc.load('buildings', b + '/' + b)
            l = sorted({q['minfloors'], q['maxfloors']}, reverse=True)
            for k, f in enumerate(l): yield 'b', b, k, f, len(l) > 1
    for m in P('multibuildings'): yield 'm', m, 0, 99, False
    for f in ('parks', 'fountains'):
        for p in P('parts/' + f): yield 'p', f + '/' + p[:-5], 0, 0, False

LC = None
def init(src):
    global LC; LC = dc.LC(src)

def work(j):
    kind, a, k, f, two = j
    if kind == 'b': name, sx, sz, raw = a.replace('building_', '') + ('_%d' % k if k else ''), 16, 16, LC.stack(a + '/' + a, f, random.Random(a + str(k)))
    elif kind == 'm': sx, sz, raw = LC.multi(a[:-5], 99, random.Random(a)); name = a[:-5].replace('multi_', '') + ('_big' if a == 'multi_gasstation.json' else '')
    else: name, sx, sz = a.split('/')[1], 16, 16; raw = {(x, y, z): v for x, y, z, v in LC.part(a)[1] if not (v and 'structure_void' in v[0])}
    if not any(raw.values()) or name in OUT: return None
    ys = [p[1] for p, c in raw.items() if c]; y0, y1 = min(ys), max(ys)
    while y0 < 0 and all(raw.get((x, y0, z)) is None or raw[(x, y0, z)][0].split(':')[1].split('[')[0] in ('stone', 'dirt', 'deepslate', 'cobblestone', 'gravel', 'air') for x in range(sx) for z in range(sz)): y0 += 1
    y0 = max(min(y0, 0), -112)
    if any(q in name for q in WILD):  # el terreno de estos viene dentro de la pieza: se busca su superficie
        T = ('grass_block', 'dirt', 'dirt_path', 'coarse_dirt', 'farmland', 'podzol', 'sand', 'stone_bricks', 'gravel', 'rooted_dirt', 'mud')
        solid = lambda y: sum(1 for x in range(sx) for z in range(sz) if raw.get((x, y, z)) and raw[(x, y, z)][0].split(':')[1].split('[')[0] in T) / (sx * sz)
        q = max([y for y in range(0, 9) if solid(y) >= .8] or [0]); y0 = max(y0, q - 2); g = GROUND.get(name, q - y0)
    elif kind == 'p' and not name.startswith('sunken'): g = 1; y0 = -2  # la capa 0 va encima del césped
    else: g = -y0
    if name.startswith('sunken'):  # el foso queda abierto
        for x in range(sx):
            for z in range(sz):
                if any(raw.get((x, y, z)) for y in range(y0, -1)):
                    for y in range(y0, y1 + 1): raw.setdefault((x, y, z), None)
    cells, tags, lt = {}, {}, {}
    for (x, y, z), c in raw.items():
        if y < y0 or y > y1 + 1: continue
        p = (x, y - y0, z)
        if c is None or c[0].split('[')[0] in ('minecraft:air', 'minecraft:cave_air'): cells[p] = ''; continue
        b = c[0]
        if b.startswith('minecraft:chest') or b.startswith('lootr:'): b = 'minecraft:barrel[facing=up]'
        cells[p] = subst.chain(b)
        if c[1]: lt[p] = loot(name, c[0], y)
        elif c[2]: tags[p] = packfile.snbt({k: v for k, v in c[2].items() if k not in ('LootTable', 'x', 'y', 'z', 'Items')})
    fr = FRONT.get(re.sub(r'_1$', '', name)) or 'NESW'[front(cells, sx, sz, g)]
    use = next((v for q, v in D if re.search(q, name)), dict(city=1))
    if two: use = {k: v / 2 for k, v in use.items()}  # las dos alturas del mismo edificio se reparten el peso
    return dict(name=name, w=sx, d=sz, h=y1 - y0 + 1, g=g, front=fr, use=use), packfile.encode(sx, y1 - y0 + 1, sz, g, cells, tags, lt), len(lt), dict(subst.MISS)

def main(src, out):
    import multiprocessing as mp
    pk = packfile.Pack(out, 'DeceasedCraft (uso local, no redistribuir)'); miss = {}
    # los más grandes primero para repartir bien entre procesos
    js = sorted(jobs(src), key=lambda j: (j[0] != 'm', j[1])); done = []
    with mp.Pool(3, init, (src,)) as pool:
        for r in pool.imap_unordered(work, js, 1):
            if r: done.append(r); miss.update(r[3])
    for m, data, n, _ in sorted(done, key=lambda r: r[0]['name']):
        pk.add(m, data); print('%-34s %3dx%-3d h%3d g%3d %s loot %4d %s' % (m['name'], m['w'], m['d'], m['h'], m['g'], m['front'], n, m['use']))
    pk.close(); print('sin regla:', len(miss))

def source(p, tmp):
    """La carpeta con los datos de DCTweaks, saque lo que saque el usuario: ya extraída, el .jar o la instancia del modpack."""
    import zipfile
    if os.path.isdir(p):
        if os.path.isdir(os.path.join(p, 'data', 'deceasedcraft')): return p
        found = [os.path.join(r, f) for r, _, fs in os.walk(p) for f in fs if re.match(r'(?i)dctweaks.*\.jar$', f)]
        if not found: sys.exit('No encuentro DCTweaks*.jar dentro de ' + p + '. Instala DeceasedCraft y pasa la carpeta de su instancia.')
        p = max(found, key=os.path.getmtime)
    if not zipfile.is_zipfile(p): sys.exit(p + ' no es un .jar')
    print('Leyendo', p)
    with zipfile.ZipFile(p) as z: z.extractall(tmp, [n for n in z.namelist() if n.startswith('data/')])
    return tmp

if __name__ == '__main__':
    import tempfile
    if len(sys.argv) < 2: sys.exit(__doc__)
    out = sys.argv[2] if len(sys.argv) > 2 else 'deceasedcraft.zip'
    if os.path.isdir(out):  # carpeta de Minecraft o del servidor
        out = os.path.join(out, 'config', 'fallencities', 'packs', 'deceasedcraft.zip'); os.makedirs(os.path.dirname(out), exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp: main(source(sys.argv[1], tmp), out)
    print('Listo:', os.path.abspath(out))
