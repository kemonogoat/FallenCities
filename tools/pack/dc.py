"""Lee los edificios de DeceasedCraft (formato de The Lost Cities) desde la carpeta extraída por el usuario."""
import json, os, glob, collections

AIR = 'minecraft:air'

class LC:
    def __init__(s, root):
        s.root = root + '/data/deceasedcraft/lostcities/'; s.pal = {}; s.parts = {}

    def load(s, kind, name): return json.load(open(s.root + kind + '/' + name.split(':')[-1] + '.json'))

    def palette(s, ref):
        if ref not in s.pal:
            d = {}
            for e in s.load('palettes', ref)['palette']:
                b = e.get('block') or max(e['blocks'], key=lambda k: k['random'])['block']
                d[e['char']] = (b, e.get('loot'), e.get('tag'))
            s.pal[ref] = d
        return s.pal[ref]

    def part(s, name):
        """Lista de (x, y, z, celda); celda None = aire."""
        if name not in s.parts:
            d = s.load('parts', name); p = dict(s.palette('deceasedcraft:common')); p.update(s.palette(d['refpalette']) if 'refpalette' in d else {})
            c = []
            for y, l in enumerate(d['slices']):
                l = ''.join(l)
                for i, ch in enumerate(l): q = p.get(ch); c.append((i % 16, y, i // 16, None if q and q[0].split('[')[0] in (AIR, 'minecraft:cave_air') else q))
            s.parts[name] = (len(d['slices']), c)
        return s.parts[name]

    def stack(s, name, floors, rnd):
        """Un edificio de 16x16: diccionario (x,y,z) -> celda, y = 0 en la planta baja. floors = plantas; el remate va encima."""
        b = s.load('buildings', name); out = {}
        cel = max(0, b['maxcellars'] if name.endswith('hardwarestoreie') else b['mincellars'])  # sin su sótano queda un hoyo
        fl = max(b['minfloors'], min(b['maxfloors'], floors)) if b['maxfloors'] > 0 else 1
        used = collections.Counter()
        for f in range(-cel, fl + 1):
            ok = []
            for p in b['parts']:
                top = f >= fl
                if p.get('top', False) != top or p.get('ground', False) != (f == 0) or p.get('cellar', False) != (f < 0): continue
                if 'floor' in p and p['floor'] != f: continue
                if 'range' in p:
                    a, z = map(int, p['range'].split(','))
                    if not a <= f <= z: continue
                ok.append(p['part'])
            if not ok: continue
            n = min(used[k] for k in ok); k = rnd.choice([k for k in ok if used[k] == n]); used[k] += 1
            for q, nm in enumerate([k] + [p['part'] for p in b.get('parts2', []) if p.get('inpart') == k]):
                for x, y, z, c in s.part(nm)[1]:
                    if c and c[0].startswith('minecraft:structure_void'): continue
                    if c is None:
                        if q == 0: out.setdefault((x, f * 6 + y, z), None)
                    else: out[(x, f * 6 + y, z)] = c
        return out

    def multi(s, name, floors, rnd):
        m = s.load('multibuildings', name); out = {}
        for i, col in enumerate(m['buildings']):
            for j, b in enumerate(col):
                for (x, y, z), c in s.stack(b, floors, rnd).items(): out[(x + i * 16, y, z + j * 16)] = c
        return m['dimx'] * 16, m['dimz'] * 16, out
