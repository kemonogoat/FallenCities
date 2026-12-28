#!/usr/bin/env python3
"""Cambia en los vehículos .nbt las piezas de addons que ya no se usan por las de Create y sus addons.

uso: python3 -I tools/pack/carros.py carpeta_originales carpeta_destino

Lee cada .nbt del origen que tenga piezas de fuera y escribe su versión convertida en el destino, con el mismo
nombre. No toca los originales ni los que ya no tienen nada que cambiar. Los .nbt no van en git.
"""
import gzip, io, struct, sys, os, glob, math

# ---------------------------------------------------------------- NBT con tipos: un valor es (tipo, dato)
BYTE, SHORT, INT, LONG, FLOAT, DOUBLE, BYTES, STRING, LIST, COMP, INTS, LONGS = range(1, 13)
SCALAR = {BYTE: '>b', SHORT: '>h', INT: '>i', LONG: '>q', FLOAT: '>f', DOUBLE: '>d'}


def read(path):
    f = io.BytesIO(gzip.open(path).read())

    def u(fmt):
        return struct.unpack(fmt, f.read(struct.calcsize(fmt)))[0]

    def text():
        return f.read(u('>H'))

    def val(t):
        if t in SCALAR:
            return u(SCALAR[t])
        if t == BYTES:
            return f.read(u('>i'))
        if t == STRING:
            return text().decode('utf-8', 'surrogateescape')
        if t == LIST:
            e, n = u('>b'), u('>i')
            return (e, [val(e) for _ in range(n)])
        if t == COMP:
            d = {}
            while True:
                e = u('>b')
                if e == 0:
                    return d
                k = text().decode('utf-8', 'surrogateescape')
                d[k] = (e, val(e))
        if t in (INTS, LONGS):
            n = u('>i')
            return [u('>i' if t == INTS else '>q') for _ in range(n)]
        raise ValueError('tipo %d' % t)

    t = u('>b')
    text()
    return val(t)


def write(path, root):
    f = io.BytesIO()

    def p(fmt, v):
        f.write(struct.pack(fmt, v))

    def text(s):
        b = s.encode('utf-8', 'surrogateescape')
        p('>H', len(b))
        f.write(b)

    def val(t, v):
        if t in SCALAR:
            p(SCALAR[t], v)
        elif t == BYTES:
            p('>i', len(v))
            f.write(v)
        elif t == STRING:
            text(v)
        elif t == LIST:
            p('>b', v[0])
            p('>i', len(v[1]))
            for x in v[1]:
                val(v[0], x)
        elif t == COMP:
            for k, (e, x) in v.items():
                p('>b', e)
                text(k)
                val(e, x)
            p('>b', 0)
        else:
            p('>i', len(v))
            for x in v:
                p('>i' if t == INTS else '>q', x)

    p('>b', COMP)
    text('')
    val(COMP, root)
    with open(path, 'wb') as o, gzip.GzipFile(fileobj=o, mode='wb', mtime=0, filename='') as g:
        g.write(f.getvalue())


def S(v): return (STRING, v)
def I(v): return (INT, v)
def B(v): return (BYTE, v)
def F(v): return (FLOAT, v)
def C(**kw): return (COMP, dict(kw))
def L(t, items): return (LIST, (t, items))
def get(c, k, d=None): return c[k][1] if k in c else d


# ---------------------------------------------------------------- materiales y objetos
VALIDOS = {'minecraft', 'create', 'createdeco', 'another_furniture', 'aeronautics', 'simulated', 'offroad',
           'copycats', 'create_connected', 'createdieselgenerators'}
COLORES = ['light_blue', 'light_gray', 'white', 'orange', 'magenta', 'yellow', 'lime', 'pink', 'gray', 'cyan',
           'purple', 'blue', 'brown', 'green', 'red', 'black']


def color(nombre, otro):
    n = nombre.replace('kelp', 'green')
    return next((c for c in COLORES if c in n), otro)


FIJOS = {
    'chipped:small_gray_stained_glass': 'minecraft:gray_stained_glass',
    'chipped:woven_gray_stained_glass': 'minecraft:gray_stained_glass',
    'chipped:woven_white_stained_glass': 'minecraft:white_stained_glass',
    'chipped:clear_leaded_glass': 'minecraft:glass',
    'chipped:barred_ochre_froglight': 'minecraft:ochre_froglight',
    'chipped:smooth_light_gray_concrete': 'minecraft:light_gray_concrete',
    'chipped:grill_white_concrete': 'minecraft:white_concrete',
    'createframed:black_stained_framed_glass': 'minecraft:black_stained_glass',
    'tfmg:white_caution_block': 'minecraft:white_concrete',
    'tfmg:yellow_caution_block': 'minecraft:yellow_concrete',
    's_a_b:graysteelblock': 'minecraft:gray_concrete',
    's_a_b:greensteelblock': 'minecraft:green_concrete',
    's_a_b:steelblockcoloredparade': 'minecraft:green_terracotta',
    's_a_b:whitesteelblock': 'minecraft:white_concrete',
    's_a_b:whitelightsteelblock': 'minecraft:light_gray_concrete',
    'dndecor:green_large_metal_girder': 'minecraft:green_concrete',
    'dndecor:blue_large_metal_girder': 'minecraft:blue_concrete',
}
# objetos que sirven de frecuencia en los enlaces y el mecanógrafo: cada uno a uno distinto
OBJETOS = {'tracks:small_track_drive_wheel': 'offroad:tire', 'tracks:small_suspension_track': 'offroad:small_tire'}


def material(n):
    """Bloque lleno equivalente, para copycats y marcos."""
    if n.split(':')[0] in VALIDOS:
        return n
    if n in FIJOS:
        return FIJOS[n]
    if n in CUBO:
        return CUBO[n]
    if n.startswith('railways:'):
        if 'yellow' in n:
            return 'minecraft:yellow_concrete'
        if 'black' in n:
            return 'minecraft:black_concrete'
        if 'light_gray' in n:
            return 'minecraft:light_gray_concrete'
        if 'gray' in n:
            return 'minecraft:gray_concrete'
        return 'create:industrial_iron_block'
    try:
        nuevo = bloque(n, {}, None)[0]
    except (KeyError, TypeError):
        nuevo = None
    if nuevo is None:
        raise KeyError('material sin equivalente: ' + n)
    return nuevo


def limpia(c):
    """Cambia dentro de unos datos los materiales y objetos de mods que ya no están. Devuelve False si sobra."""
    if 'Name' in c and c['Name'][0] == STRING and ':' in c['Name'][1]:
        n = c['Name'][1]
        if n.split(':')[0] not in VALIDOS:
            c['Name'] = S(material(n))
            c.pop('Properties', None)
    if 'id' in c and c['id'][0] == STRING and ('count' in c or 'Count' in c):
        n = c['id'][1]
        if n.split(':')[0] not in VALIDOS:
            nuevo = OBJETOS.get(n)
            if nuevo is None:
                try:
                    nuevo = material(n)
                except KeyError:
                    return False
            c['id'] = S(nuevo)
            c.pop('components', None)
    if 'id' in c and 'amount' in c and c['id'][1].split(':')[0] not in VALIDOS:
        c['id'] = S('createdieselgenerators:diesel')
    for k, (t, v) in list(c.items()):
        if t == COMP and not limpia(v):
            del c[k]
        elif t == LIST and v[0] == COMP:
            c[k] = (LIST, (COMP, [x for x in v[1] if limpia(x)]))
    return True


# ---------------------------------------------------------------- bloques
def props(p, *claves, **mas):
    q = {k: p[k] for k in claves if k in p}
    q.update(mas)
    return q


def eje(p):
    if 'axis' in p:
        return p['axis']
    f = p.get('facing', 'up')
    return 'x' if f in ('east', 'west') else 'z' if f in ('north', 'south') else 'y'


def copycat(mat, nombre=None):
    """Datos de un copycat de un solo material."""
    d = {'EnableCT': B(1), 'Item': C(id=S(mat['Name'][1]), count=I(1)), 'Material': (COMP, mat)}
    d['id'] = S(nombre or 'copycats:copycat')
    return d


def camo(nbt):
    c = get(nbt or {}, 'camo') or {}
    return {'Name': S(material(get(get(c, 'state', {}), 'Name', 'minecraft:gray_concrete')))}


SEIS = ('down', 'east', 'north', 'south', 'up', 'west')
CUBO = {
    'dndecor:industrial_plating_block': 'create:industrial_iron_block',
    'dndecor:andesite_sheet_metal': 'createdeco:andesite_sheet_metal',
    'dndecor:stone_metal': 'minecraft:smooth_stone',
    'dndecor:industrial_sheet_metal': 'createdeco:industrial_iron_sheet_metal',
    'tfmg:white_concrete': 'minecraft:white_concrete', 'tfmg:green_concrete': 'minecraft:green_concrete',
    'tfmg:brass_frame': 'create:brass_casing', 'tfmg:steel_casing': 'create:railway_casing',
    'tfmg:stator': 'create:andesite_casing', 'tfmg:steel_casing_cable_hub': 'create:andesite_casing',
    'tfmg:aluminum_cable_hub': 'create:andesite_casing',
    'createaddition:alternator': 'create:brass_casing', 'createaddition:modular_accumulator': 'create:brass_casing',
    'createbigcannons:cannon_mount': 'create:andesite_casing',
    'createbigcannons:fixed_cannon_mount': 'create:andesite_casing',
    'aeroengineering:engine_exhaust_cone': 'minecraft:blackstone',
    'aerocockpit:f110_engine': 'minecraft:polished_deepslate',
    'aerocockpit:fuel_port': 'minecraft:light_gray_concrete',
    'aero_no_horizon:simple_wheel': 'minecraft:black_concrete',
    'create_lnl:wheel': 'minecraft:black_concrete',
    'altitude_limiter:altitude_limiter': 'create:andesite_casing',
    'createendertransmission:energy_transmitter': 'create:andesite_casing',
    'sable_kardanwelle:cardan_connector': 'create:andesite_casing',
    'dndesires:fluid_hatch': 'create:andesite_casing',
}


def bloque(n, p, nbt):
    """(nombre, propiedades, datos) equivalentes. Nombre None: se quita."""
    corto = n.split(':')[1]
    if n in CUBO:
        return CUBO[n], {}, None

    # Create Encased: las mismas piezas existen en Create
    if n.startswith('createcasing:'):
        if 'large_cogwheel' in n:
            if 'encased' in n:
                return 'create:andesite_encased_large_cogwheel', props(p, 'axis', 'top_shaft', 'bottom_shaft'), None
            return 'create:large_cogwheel', props(p, 'axis', 'waterlogged'), None
        if 'cogwheel' in n:
            if 'encased' in n:
                return 'create:andesite_encased_cogwheel', props(p, 'axis', 'top_shaft', 'bottom_shaft'), None
            return 'create:cogwheel', props(p, 'axis', 'waterlogged'), None
        for fin, nuevo in (('chain_drive', 'create:encased_chain_drive'), ('gearshift', 'create:gearshift'),
                           ('gearbox', 'create:gearbox'), ('encased_shaft', 'create:andesite_encased_shaft'),
                           ('fluid_pipe', 'create:encased_fluid_pipe')):
            if corto.endswith(fin):
                return nuevo, p, None
    if n == 'createpropulsion:redstone_transmission':
        return 'create:gearshift', props(p, 'axis', 'powered', axis=eje(p)), None
    if n == 'createpropulsion:redstone_converter':
        return 'minecraft:gray_carpet', {}, None
    if n == 'createthrusters:physics_gantry_shaft':
        return 'create:gantry_shaft', props(p, 'facing', 'part', 'powered'), None
    if n in ('createthrusters:physics_gantry_belt_wheel', 'dndecor:orange_industrial_cogwheel'):
        return 'create:cogwheel', {'axis': eje(p), 'waterlogged': 'false'}, None
    if n == 'aeronautics_utility_objects:brass_universal_joint':
        return 'create:shaft', {'axis': eje(p), 'waterlogged': 'false'}, None
    if n == 'dndesires:omni_speed_controller':
        return 'create:gearbox', {'axis': eje(p)}, None

    # decoración
    if n.startswith('railways:'):
        if 'smokestack' in n:
            return 'minecraft:polished_basalt', {'axis': 'y'}, None
        return material(n), {}, None
    if n == 'dndecor:green_large_metal_girder':
        return 'minecraft:green_concrete', {}, None
    if n == 'dndecor:blue_large_metal_girder':
        return 'minecraft:blue_concrete', {}, None
    if n in ('dndecor:diagonal_girder', 'bits_n_bobs:girder_strut'):
        return 'create:metal_girder', {'axis': eje(p)}, None
    if n == 'dndecor:breaker_switch':
        return 'minecraft:lever', props(p, 'facing', 'powered', face=p.get('face', 'wall')), None
    if n == 'dndecor:diagonal_metal_support':
        return 'createdeco:industrial_iron_support', props(p, 'facing', 'waterlogged'), None
    if n == 'dndecor:brass_frontlight':
        return 'createdeco:yellow_brass_lamp', {'facing': p.get('facing', 'up'), 'lit': 'false'}, None
    if n == 'dndecor:copper_cross_bolt':
        f = p.get('facing', 'up')
        cara = 'floor' if f == 'up' else 'ceiling' if f == 'down' else 'wall'
        return 'minecraft:polished_blackstone_button', {'face': cara, 'facing': f if cara == 'wall' else 'north'}, None
    if n == 'chipped:small_gray_stained_glass':
        return 'minecraft:gray_stained_glass', {}, None
    if n == 'chipped:grill_white_concrete':
        return 'minecraft:white_concrete', {}, None
    if n.startswith('s_a_b:'):
        return material(n), {}, None
    if n == 'create_dragons_plus:fluid_hatch':
        return 'minecraft:iron_trapdoor', {'facing': p.get('facing', 'north'), 'half': 'bottom', 'open': 'true'}, None
    if n == 'farmersdelight:oak_cabinet':
        return 'minecraft:barrel', {'facing': p.get('facing', 'north'), 'open': 'false'}, None
    if n.startswith('interiors:') or n.startswith('bits_n_bobs:'):
        if 'cushion' in corto:
            return 'create:%s_seat' % color(corto, 'red'), {}, None  # una alfombra se caería
        return 'create:%s_seat' % color(corto, 'brown'), {}, None

    # TFMG
    if n == 'tfmg:white_concrete_stairs':
        return 'minecraft:smooth_quartz_stairs', p, None
    if n in ('tfmg:heavy_plated_door', 'tfmg:heavy_casing_door'):
        return 'minecraft:iron_door', props(p, 'facing', 'half', 'hinge', 'open', 'powered'), None
    if n == 'tfmg:steel_trapdoor':
        return 'minecraft:iron_trapdoor', p, None
    if n == 'tfmg:brass_truss':
        return 'createdeco:brass_support', {'facing': 'up'}, None
    if n == 'tfmg:steel_encased_steel_cogwheel':
        return 'create:andesite_encased_cogwheel', props(p, 'axis', 'top_shaft', 'bottom_shaft'), None
    if n == 'tfmg:large_steel_cogwheel':
        return 'create:large_cogwheel', props(p, 'axis', 'waterlogged'), None
    if n in ('tfmg:steel_pipe', 'tfmg:cast_iron_pipe'):
        return 'create:fluid_pipe', props(p, *SEIS, 'waterlogged'), None
    if n.endswith('_mechanical_pump') and n.startswith('tfmg:'):
        return 'create:mechanical_pump', props(p, 'facing', 'waterlogged'), None
    if n == 'tfmg:regular_engine':
        return 'createdieselgenerators:diesel_engine', {'facing': p.get('facing', 'north')}, None
    if n == 'tfmg:rotor':
        return 'create:shaft', {'axis': eje(p)}, None
    if n == 'tfmg:heavy_casing_encased_shaft':
        return 'create:andesite_encased_shaft', {'axis': eje(p)}, None
    if n in ('tfmg:cable_tube', 'tfmg:diagonal_cable_block'):
        return 'minecraft:chain', {'axis': eje(p)}, None
    if n in ('tfmg:light_bulb', 'tfmg:aluminum_lamp'):
        return 'createdeco:yellow_andesite_lamp', {'facing': p.get('facing', 'up'), 'lit': 'false'}, None

    # electricidad y cableado
    if n == 'createaddition:electric_motor':
        return 'simulated:red_portable_engine', {'facing': p.get('facing', 'north'), 'lit': 'false'}, \
            {'id': S('simulated:portable_engine')}  # con datos, para que Fallen Cities le ponga carbón
    if n in ('createaddition:connector', 'createaddition:redstone_relay', 'drivebywire:controller_hub'):
        return None, {}, None
    if n == 'drivebywiretypewriter:typewriter_hub':
        return 'simulated:linked_typewriter', {'facing': p.get('facing', 'north'), 'powered': 'false'}, None
    if n == 'aeroworks:control_desk':
        return 'simulated:linked_typewriter', {'facing': p.get('facing', 'north'), 'powered': 'false'}, \
            mecanografo([(65, W('lime_wool')), (68, W('red_wool')), (87, W('black_wool')), (83, W('brown_wool'))])
    if n == 'hotstuff:copycat_link_casing':
        d = {k: v for k, v in nbt.items() if k not in ('Material', 'Item', 'EnableCT', 'TrackedData', 'keepPacked')}
        d['id'] = S('create:redstone_link')
        return 'create:redstone_link', props(p, 'facing', 'powered', 'receiver'), d

    # orugas: ruedas de Aeronautics Offroad en el mismo sitio
    if n == 'tracks:track_mount':
        return 'offroad:wheel_mount', {'facing': p['facing'], 'tracks_hidden': 'false'}, rueda(nbt)

    # cañones: la silueta con bloques
    if n.startswith('createbigcannons:'):
        if 'autocannon_barrel' in corto or 'recoil_spring' in corto:
            return 'create:shaft', {'axis': eje(p), 'waterlogged': 'false'}, None
        if 'breech' in corto or corto.endswith('chamber'):
            return 'create:industrial_iron_block', {}, None
        if corto.endswith('cannon_barrel'):
            return 'minecraft:polished_basalt', {'axis': eje(p)}, None
        if corto.endswith('_shell') or corto.endswith('cartridge'):
            return 'minecraft:lightning_rod', {'facing': p.get('facing', 'up')}, None
        if 'ammo_container' in corto:
            return 'minecraft:barrel', {'facing': 'up', 'open': 'false'}, None

    # barco y submarino
    if n == 'create_submarine:floater':
        return 'minecraft:%s_concrete' % p.get('color', 'white'), {}, None
    if n == 'create_submarine:ballast_tank':
        return 'create:fluid_tank', {'bottom': 'true', 'top': 'true', 'shape': 'window'}, None
    if n == 'create_submarine:submarine_propeller':
        return 'aeronautics:andesite_propeller', {'facing': p.get('facing', 'north')}, None

    # FramedBlocks
    if n.startswith('framedblocks:'):
        f = p.get('facing', 'north')
        mat = camo(nbt)
        capas = '4' if 'divided' in corto else '2'
        return 'copycats:copycat_slope_layer', {'facing': f, 'half': 'bottom', 'layers': capas}, copycat(mat)

    # Concorde: cabina, velas y copycats de otros mods
    if n == 'aerocockpit:seat':
        return 'create:gray_seat', {}, None
    if n == 'aerocockpit:cockpit':
        return 'minecraft:lectern', {'facing': p.get('facing', 'north')}, None
    if corto in ('copycat_sail', 'copycat_symmetric_sail', 'swivel_copycat_sail', 'copycat_wing'):
        mat = dict(get(nbt or {}, 'Material', {'Name': S('minecraft:quartz_block')}))
        cara = p.get('facing') or {'x': 'east', 'y': 'up', 'z': 'south'}[p.get('axis', 'y')]
        return 'create:copycat_panel', {'facing': cara, 'waterlogged': 'false'}, copycat(mat, 'create:copycat')
    if n == 'copycatplusadditions:adv_slope_layer':
        mat = dict(get(nbt or {}, 'Material', {'Name': S('minecraft:quartz_block')}))
        return 'copycats:copycat_slope_layer', props(p, 'facing', 'half', 'layers'), copycat(mat)
    if n.startswith('sim_copycats:'):
        if corto.endswith('slab'):
            return 'copycats:copycat_slab', props(p, 'axis', 'type', 'waterlogged'), nbt
        return 'copycats:copycat_block', {}, nbt
    raise KeyError('bloque sin equivalente: ' + n)


def W(lana):
    """Frecuencia de la grúa: rueda dentada grande y lana."""
    return ('create:large_cogwheel', 'minecraft:' + lana)


def objeto(i):
    return (COMP, {} if i is None else {'id': S(i), 'count': I(1)})


def mecanografo(teclas):
    ks = [{'GLFWKey': I(k), 'FirstItem': objeto(a), 'SecondItem': objeto(b)} for k, (a, b) in teclas]
    return {'typedEntry': S(''), 'Keys': L(COMP, ks), 'id': S('simulated:linked_typewriter')}


def enlace(primero, segundo):
    return {'Transmit': I(0), 'Transmitter': B(0), 'Receive': I(0), 'ReceivedChanged': B(0),
            'LastKnownPosition': (LONG, 0), 'id': S('create:redstone_link'),
            'FrequencyFirst': objeto(primero), 'FrequencyLast': objeto(segundo), 'LinkedGauges': L(COMP, [])}


def rueda(viejo):
    goma = 'offroad:small_tire'
    d = {'CurrentStack': C(id=S(goma), count=I(1)), 'id': S('offroad:wheel_mount'),
         'ScrollValue': I(get(viejo or {}, 'ScrollValue', 16)), 'TracksVisualSuspensionHidden': B(0)}
    for k in ('TracksWheelSpring', 'TracksWheelDamping', 'TracksWheelGrip', 'TracksDriveMultiplier'):
        d[k] = F(1.0)
    for k in ('TracksHeightOffset', 'TracksLateralOffset', 'TracksLongitudinalOffset'):
        d[k] = F(0.0)
    return d


# ---------------------------------------------------------------- retoques de cada vehículo
# posición -> (bloque, propiedades, datos) o None para quitar
def receptor(mira, primero, segundo):
    return ('create:redstone_link', {'facing': mira, 'powered': 'false', 'receiver': 'true'}, enlace(primero, segundo))


# las frecuencias de cada tecla: (tecla, pareja de objetos)
TECLAS = {'W': (87, ('simulated:directional_gearshift', None)), 'S': (83, (None, 'simulated:directional_gearshift')),
          'A': (65, (None, 'offroad:wheel_mount')), 'D': (68, ('offroad:wheel_mount', None))}


def mando(mira, tecla):
    return receptor(mira, *TECLAS[tecla][1])


def teclado(mira):
    return ('simulated:linked_typewriter', {'facing': mira, 'powered': 'false'},
            mecanografo([TECLAS[k] for k in 'ADWS']))


def retoques(coche):
    """Drive-by-Wire movía estos coches con cables que no van en el .nbt: se cambian por enlaces de Create.

    Cada tecla va a un receptor junto a la caja inversora. Los que además tocan una rueda delantera se anulan con
    otro igual en la cara contraria, y la dirección queda en las ruedas traseras.
    """
    if coche.startswith('ats_lgt'):  # miran al norte; W en el lado de la caja que lo hace avanzar
        return {(3, 0, 2): mando('east', 'W'), (1, 0, 2): mando('west', 'S'),
                (3, 0, 0): mando('north', 'W'), (1, 0, 0): mando('north', 'S'),
                (3, 0, 7): mando('south', 'A'), (1, 0, 7): mando('south', 'D'),
                (2, 1, 2): teclado('south')}
    if coche.startswith(('ats_villefort', 'ats_archer')):  # igual, con los motores girando al revés
        return {(1, 0, 2): mando('west', 'W'), (3, 0, 2): mando('east', 'S'),
                (1, 0, 0): mando('north', 'W'), (3, 0, 0): mando('north', 'S'),
                (3, 0, 7): mando('south', 'A'), (1, 0, 7): mando('south', 'D'),
                (2, 1, 2): teclado('south')}
    if coche.startswith('ats_hmwv'):  # mira al sur
        losa = ('minecraft:polished_deepslate_slab', {'type': 'bottom', 'waterlogged': 'false'}, None)
        return {(4, 1, 5): mando('east', 'W'), (2, 1, 5): mando('west', 'S'),
                (4, 1, 7): mando('south', 'W'), (2, 1, 7): mando('south', 'S'),
                (2, 1, 1): mando('north', 'A'), (4, 1, 1): mando('north', 'D'),
                (3, 2, 5): teclado('north'),
                (1, 1, 3): losa, (5, 1, 3): losa}  # dos biestables sin apoyo, que se caían
    return {}


# ---------------------------------------------------------------- conversión
def signo(v, bits):
    return ((v & ((1 << bits) - 1)) ^ (1 << (bits - 1))) - (1 << (bits - 1))


def descongela(root, bloques, pal):
    """Cañones, hélices y demás van ensamblados como entidad: sus bloques vuelven a la rejilla."""
    quedan = []
    for e in root['entities'][1][1]:
        nbt = e['nbt'][1]
        if 'Contraption' not in nbt:
            quedan.append(e)
            continue
        c = get(get(nbt, 'Contraption', {}), 'Blocks', {})
        lista = get(c, 'BlockList', (0, []))[1]
        suya = get(c, 'Palette', (0, []))[1]
        base = [math.floor(v) for v in e['pos'][1][1]]
        for b in lista:
            v = get(b, 'Pos')
            x, y, z = v >> 38, signo(v, 12), signo(v >> 12, 26)
            donde = (base[0] + x, base[1] + y, base[2] + z)
            if donde in bloques:
                continue
            q = suya[get(b, 'State')]
            bloques[donde] = (get(q, 'Name'), {k: w[1] for k, w in get(q, 'Properties', {}).items()}, get(b, 'Data'))
    root['entities'] = L(COMP, quedan)


def ajeno(valor):
    """Si queda algo de fuera en unos datos."""
    t, v = valor
    if t == COMP:
        n = get(v, 'Name') if v.get('Name', (0,))[0] == STRING else None
        i = get(v, 'id') if v.get('id', (0,))[0] == STRING else None
        for x in (n, i):
            if x and ':' in x and x.split(':')[0] not in VALIDOS:
                return True
        return any(ajeno(x) for x in v.values())
    if t == LIST:
        return any(ajeno((v[0], x)) for x in v[1])
    return False


def convierte(origen, destino):
    root = read(origen)
    coche = os.path.basename(origen)[:-4].lower()
    pal = root['palette'][1][1]
    bloques = {}
    for b in root['blocks'][1][1]:
        q = pal[get(b, 'state')]
        bloques[tuple(b['pos'][1][1])] = (get(q, 'Name'), {k: w[1] for k, w in get(q, 'Properties', {}).items()},
                                          get(b, 'nbt'))
    fuera = any(n.split(':')[0] not in VALIDOS for n, _, _ in bloques.values()) or \
        ajeno(root['blocks']) or ajeno(root['entities'])
    if not fuera:
        return False
    root.pop('sub_levels', None)  # piezas sueltas de Aeronautics: con la plantilla de Minecraft no se cargan
    descongela(root, bloques, pal)
    nuevos = {}
    for pos, (n, p, nbt) in bloques.items():
        if n.split(':')[0] not in VALIDOS:
            n, p, nbt = bloque(n, p, nbt)
            if n is None:
                continue
        nuevos[pos] = (n, p, nbt)
    for pos, q in retoques(coche).items():
        if q is None:
            nuevos.pop(pos, None)
        else:
            nuevos[pos] = q

    paleta, indice, lista = [], {}, []
    for pos, (n, p, nbt) in nuevos.items():
        clave = (n, tuple(sorted(p.items())))
        if clave not in indice:
            indice[clave] = len(paleta)
            q = {'Name': S(n)}
            if p:
                q['Properties'] = (COMP, {k: S(v) for k, v in p.items()})
            paleta.append(q)
        b = {'pos': L(INT, list(pos)), 'state': I(indice[clave])}
        if nbt:
            limpia(nbt)
            b['nbt'] = (COMP, nbt)
        lista.append(b)
    root['palette'], root['blocks'] = L(COMP, paleta), L(COMP, lista)

    ent = []
    for e in root['entities'][1][1]:
        nbt = e['nbt'][1]
        if limpia(nbt) and not (get(nbt, 'id') == 'minecraft:item' and 'Item' not in nbt):
            ent.append(e)
    root['entities'] = L(COMP, ent)
    resto = sorted({q['Name'][1] for q in paleta if q['Name'][1].split(':')[0] not in VALIDOS})
    if resto or ajeno(root['blocks']) or ajeno(root['entities']):
        print('AVISO', coche, 'queda algo de fuera', resto)
    write(destino, root)
    return True


def main():
    origen, destino = sys.argv[1:3]
    os.makedirs(destino, exist_ok=True)
    n = 0
    for f in sorted(glob.glob(os.path.join(origen, '*.nbt'))):
        if convierte(f, os.path.join(destino, os.path.basename(f))):
            n += 1
    print(n, 'convertidos')


if __name__ == '__main__':
    main()
