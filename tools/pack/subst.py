"""Sustitutos: para cada bloque de otro mod da una cadena 'original|alternativa|...' que siempre acaba en algo de vanilla.
El juego usa el primero que exista y le copia las propiedades que admita."""
import re, functools

COLORS = 'white light_gray gray black brown red orange yellow lime green cyan light_blue blue purple magenta pink'.split()
WOODS = {k: k for k in 'oak spruce birch jungle acacia dark_oak mangrove cherry bamboo crimson warped'.split()}
WOODS |= dict(fir='spruce', maple='oak', dead='spruce', hellbark='dark_oak', palm='birch', pine='spruce', willow='oak', redwood='mangrove', umbran='dark_oak', jacaranda='birch', mahogany='mangrove', magic='warped',
              ancient='birch', azalea='oak', blossom='cherry', dark_cherry='cherry', apple='oak', empyreal='warped', treated='spruce', gibbing='dark_oak')
AF = 'another_furniture:'
# material -> (bloque, escalera, losa, muro) ; Create siempre está
def cr(n): return ('create:polished_cut_%s' % n, 'create:polished_cut_%s_stairs' % n, 'create:polished_cut_%s_slab' % n, 'create:polished_cut_%s_wall' % n)
def va(b, p=None): p = p or b; return (b, p + '_stairs', p + '_slab', p + '_wall')
MAT = [
    ('smooth_marble|marble|smooth_quartz|laboratory', ('smooth_quartz', 'smooth_quartz_stairs', 'smooth_quartz_slab', 'diorite_wall')),
    ('calcite', cr('calcite')), ('limestone|hempcrete', cr('limestone')), ('scorchia|basalt', cr('scorchia')), ('scoria', cr('scoria')), ('gneiss', cr('tuff')),
    ('slate', cr('deepslate')), ('polished_tuff', ('polished_tuff', 'polished_tuff_stairs', 'polished_tuff_slab', 'polished_tuff_wall')), ('tuff', cr('tuff')), ('diorite', cr('diorite')), ('andesite', cr('andesite')), ('granite', cr('granite')),
    ('dripstone', cr('dripstone')), ('white_sandstone', ('smooth_quartz', 'smooth_quartz_stairs', 'smooth_quartz_slab', 'diorite_wall')), ('black_sandstone|corundum|blackstone', va('polished_blackstone')),
    ('cobblestone_bricks', va('stone_bricks', 'stone_brick')), ('stone_brick', va('stone_bricks', 'stone_brick')), ('netherrack_brick', va('nether_bricks', 'nether_brick')), ('cokebrick|blastbrick', va('bricks', 'brick')),
    ('mud_brick', va('mud_bricks', 'mud_brick')), ('pearl_brick', va('stone_bricks', 'stone_brick')), ('dusk_brick', va('deepslate_bricks', 'deepslate_brick')), ('umber_brick', va('mud_bricks', 'mud_brick')),
    ('dean_brick', va('stone_bricks', 'stone_brick')), ('charcoal', ('coal_block', 'polished_blackstone_stairs', 'polished_blackstone_slab', 'blackstone_wall')),
    ('dark_concrete', cr('deepslate')), ('white_concrete_paving', cr('calcite')), ('paving|concrete_tile|concrete_brick|concrete_pillar|concrete_chiseled', cr('andesite')),
    ('beige_wallpaper', cr('limestone')), ('skyblue_tiles', ('light_blue_terracotta', 'prismarine_stairs', 'prismarine_slab', 'prismarine_wall')), ('white_tiles', cr('calcite')), ('yellow_grey_tiles', cr('dripstone')), ('_tiles', cr('andesite')),
    ('smooth_stone', ('smooth_stone', 'stone_stairs', 'smooth_stone_slab', 'andesite_wall')), ('cobblestone', va('cobblestone')), ('rock', va('cobblestone')),
    ('^(slab_|stairs_)?concrete|^larvikite|polished_larvikite', cr('andesite')), ('quartz', ('smooth_quartz', 'smooth_quartz_stairs', 'smooth_quartz_slab', 'diorite_wall')), ('^brick|_brick$', va('bricks', 'brick')), ('jasper|terracotta', cr('granite')), ('dirt_brick', va('mud_bricks', 'mud_brick')), ('^stone', ('stone', 'stone_stairs', 'stone_slab', 'cobblestone_wall')),
    ('warning_stripes', ('yellow_concrete', 'create:polished_cut_ochrum_stairs', 'create:polished_cut_ochrum_slab', 'andesite_wall')),
    ('steel|iron_plate|nickel|industrial_iron|industrial|lead|aluminum|alu_|zinc|machine_casing|reinforced_react|reinforced_turb|enriched', ('createdeco:industrial_iron_sheet_metal', 'create:polished_cut_deepslate_stairs', 'create:polished_cut_deepslate_slab', 'polished_deepslate_wall')),
    ('sheetmetal_iron|_iron', ('create:industrial_iron_block', 'create:polished_cut_andesite_stairs', 'create:polished_cut_andesite_slab', 'andesite_wall')),
    ('constantan|copper', ('waxed_cut_copper', 'waxed_cut_copper_stairs', 'waxed_cut_copper_slab', 'granite_wall')), ('electrum|brass|gold', ('create:brass_block', 'waxed_cut_copper_stairs', 'waxed_cut_copper_slab', 'granite_wall')),
]
COLMAT = dict(white='calcite', light_gray='andesite', gray='deepslate', black='scorchia', brown='dripstone', red='granite', orange='granite', yellow='ochrum', lime='veridium', green='veridium', cyan='asurine', light_blue='asurine', blue='asurine', purple='crimsite', magenta='crimsite', pink='granite')

def color(n):
    for c in sorted(COLORS, key=len, reverse=True):
        if re.search(r'(^|_)%s(_|$)' % c, n): return c
def wood(n):
    for w in sorted(WOODS, key=len, reverse=True):
        if re.search(r'(^|_|/)%s(_|$)' % w, n): return WOODS[w]
def material(n):
    c = color(n)
    if c and re.search('concrete|corrugated|sheetmetal_colored|terracotta|wool', n):
        b = c + ('_terracotta' if 'corrugated' in n and c not in ('gray', 'light_gray', 'black') else '_concrete'); m = cr(COLMAT[c]); return (b,) + m[1:]
    for k, v in MAT:
        if re.search(k, n): return v
    if c: m = cr(COLMAT[c]); return (c + '_concrete',) + m[1:]

def shaped(n):
    """Piedras, metales y maderas en cualquiera de sus formas."""
    w = wood(n)
    if re.search('vertical_slab', n):
        q = n.split('/')[-1].replace('_vertical_slab', ''); f = shaped(q + '_planks' if wood(q) else q); full = f[0] if f else None
        return [full] if full else None
    s = 3 if re.search('_wall$', n) else 1 if re.search('stairs', n) else 2 if re.search('slab|_quarter|_three_quarter|concrete_sheet|_plate_slab', n) else 0
    if re.search('hedge|leaves|leaf_carpet', n): return ['moss_carpet'] if 'carpet' in n else [(w if w in ('oak', 'spruce', 'birch', 'jungle', 'acacia', 'dark_oak') else 'oak') + '_leaves[persistent=true]']
    if re.search('glass|window', n):
        c = color(n); p = 'pane' in n
        if 'door' in n: return ['create:framed_glass_trapdoor' if 'trap' in n else 'create:framed_glass_door']
        if c in ('black', 'gray', 'brown') or 'dark' in n: return ['%s_stained_glass%s' % ('gray' if c == 'gray' else 'black' if c == 'black' else 'brown', '_pane' if p else '')]
        return ['glass_pane' if p else 'glass']
    if n.endswith('_button'): return [(w + '_button') if w else 'stone_button']
    if n.endswith('_pressure_plate'): return [(w + '_pressure_plate') if w else 'stone_pressure_plate']
    if 'trapdoor' in n: return [(w + '_trapdoor') if w else 'iron_trapdoor']
    if 'door' in n and 'doorbell' not in n: return [(w + '_door') if w else 'iron_door']
    if w:
        if 'post' in n or 'log' in n or 'pillar' in n or 'beam' in n:
            if 'post' in n: return [w + '_fence']
            return [('stripped_' if 'stripped' in n else '') + (w + '_log' if w not in ('crimson', 'warped') else w + '_stem') if w != 'bamboo' else 'bamboo_block']
        if 'gate' in n: return [w + '_fence_gate']
        if 'fence' in n or 'lattice' in n: return [w + '_fence']
        if 'bookshelf' in n: return ['bookshelf']
        if s == 3: return [w + '_fence']
        if re.search('plank|slab|stairs|paneling|_wood$', n): return [w + ('_planks', '_stairs', '_slab')[s]]
    m = material(n)
    if m and re.search('fence|bars|rail', n): return ['createdeco:industrial_iron_bars' if 'bars' in n else 'createdeco:industrial_iron_mesh_fence']
    if m and 'ladder' in n: return ['createdeco:industrial_iron_ladder']
    if m and 'scaffold' in n: return ['create:polished_cut_andesite_slab' if s == 2 else 'create:polished_cut_andesite_stairs' if s == 1 else 'createdeco:industrial_iron_support']
    return [m[s]] if m else None

def furniture(n):
    w, c = wood(n), color(n); W = w or dict(white='birch', light='birch', black='dark_oak', gray='spruce', dark='dark_oak').get(c, 'oak'); C = c or dict(spruce='brown', dark_oak='gray', birch='white').get(w, 'light_gray')
    R = lambda p: re.search(p, n)
    if R('blinds|shutter|curtain'): return [AF + W + '_shutter']
    if R('chair_mat|cushion|fluffy_carpet|ottoman|rug|doormat'): return [C + '_carpet']
    if R('floor_chair|sofa|couch'): return [AF + C + '_sofa', C + '_wool']
    if R('tall_stool|bar_stool'): return [AF + C + '_tall_stool']
    if R('stool|_seat'): return [AF + C + '_stool']
    if R('bench'): return [AF + W + '_bench']
    if R('chair'): return [AF + W + '_chair', W + '_stairs']
    if R('(coffee_|terrace_|sturdy_|iron_|trader_)?table|desk$|pedestal'): return [AF + W + '_table']
    if R('bed$|sleeping_bag|camah'): return [C + '_carpet']
    if R('crate|cardboard|box$|boxes|safe$|locker|mailbox|chest|basket|tool_box|bag$'): return ['barrel']
    if R('toilet|inodoro'): return ['quartz_stairs']
    if R('sink|basin|lavabo|(^|_)bath'): return ['cauldron']
    if R('counter|cabinetry|cabinet|drawer'): return [AF + W + '_drawer', 'barrel']
    if R('market_shelves|large_shelves|shelvel|metal.?shelves|medical_storage'): return [AF + 'spruce_drawer', 'barrel']
    if R('shelf|wall_display'): return [AF + W + '_shelf']
    if R('fridge|freezer|washing|lavadora|dishwasher|marketfridge'): return ['create:industrial_iron_block', 'iron_block']
    if R('stove|oven|grill|kitchen_stove'): return ['smoker']
    if R('vending'): return ['red_concrete']
    if R('flower_?box|planter'): return [AF + W + '_flower_box']
    if R('lamp(?!_post)|lantern|bulb'): return ['lantern']
    if R('carpet'): return [C + '_carpet']

RULES = [  # mod, patrón, sustitutos
    ('minecraft', '^grass$', ['short_grass']),
    ('quark', 'paper_wall', ['white_stained_glass_pane']), ('quark', 'bamboo_mat', ['bamboo_mosaic']), ('quark', '_ladder', ['ladder']), ('immersiveengineering|embellishcraft', 'metal_ladder|wall_ladder', ['createdeco:industrial_iron_ladder']), ('immersiveengineering', 'treated_scaffold', ['spruce_fence']), ('refurbished_furniture', 'storage_jar', ['air']),
    ('quark', 'polished_tuff', None), ('quark', 'iron_rod|chain', ['chain']), ('quark', 'crate|chest|sack', ['barrel']), ('quark', 'blaze_lantern', ['ochre_froglight']), ('quark', 'grate', ['createdeco:industrial_iron_catwalk']),
    ('buildersdelight', 'industrial_flat', ['create:industrial_iron_block']), ('buildersdelight', '^chain', ['chain']), ('buildersdelight', '^glass_pane', ['glass_pane']), ('buildersdelight', '^glass', ['glass']), ('buildersdelight', '_frame', ['spruce_fence']),
    ('simplylight', 'panel|slab', ['smooth_quartz_slab']), ('simplylight', 'illuminant.*block', ['white_concrete']), ('simplylight', 'edge|wall_lamp|lightbulb|rodlamp', ['air']), ('simplylight', 'lamp_post', ['iron_bars']),
    ('biomesoplenty', 'barley|grass|bramble$|sapling|hair|strand|tendon|blood', ['short_grass']), ('biomesoplenty', 'flesh', ['netherrack']), ('biomesoplenty', 'dried_salt', ['gravel']),
    ('embellishcraft', 'air_duct', ['create:industrial_iron_block']), ('embellishcraft', 'suspended_stairs', ['spruce_trapdoor[half=top]']),
    ('immersiveengineering', 'fluid_block|fluid_placer|conveyor|connector|wallmount|radiator|slope|^lantern|coke$', ['air']), ('immersiveengineering', 'razor_wire', ['cobweb']), ('immersiveengineering', 'metal_barrel|wooden_barrel', ['create:fluid_tank']),
    ('immersiveengineering', 'capacitor|generator|coil|engineering|charging|storage_nickel|storage_steel', ['create:industrial_iron_block']), ('immersiveengineering', '^crate', ['barrel']),
    ('immersiveengineering', 'slag_glass', ['tinted_glass']), ('immersiveengineering', 'ore_uranium', ['deepslate_emerald_ore']), ('immersiveengineering', 'grit_sand', ['sand']),
    ('immersiveengineering', '(slab_|stairs_)?concrete(_quarter|_three_quarter|_sheet)?$', None),
    ('refurbished_furniture|cfm', 'ceiling_light', ['air']), ('refurbished_furniture|cfm', 'ceiling_fan|doorbell|lightswitch|computer|plate|toaster|microwave|range_hood|cutting|frying|tv|television|workbench|recycle|cooler|modem', ['air']),
    ('refurbished_furniture|cfm|redeco', 'stepping_stones|rock_path', ['stone_pressure_plate']), ('refurbished_furniture|cfm', 'picket_fence', ['birch_fence']), ('refurbished_furniture|cfm', 'upgraded_fence|upgraded_gate', None),
    ('apocalypsenow', 'iron_grid|metal_bars', ['createdeco:industrial_iron_bars']), ('apocalypsenow', 'wire_fence|electric_fence', ['createdeco:industrial_iron_mesh_fence']), ('apocalypsenow', 'waste_barrel|petrol_barrel', ['create:fluid_tank']),
    ('apocalypsenow', 'glass_door', ['create:framed_glass_door']), ('apocalypsenow', 'iron_ladder', ['ladder']), ('apocalypsenow', 'pallet', ['spruce_slab']), ('apocalypsenow', 'sandbagsslab', ['mud_brick_slab']), ('apocalypsenow', 'sandbags', ['packed_mud']),
    ('apocalypsenow', 'trashbag|corpse|pile_of_tires', ['black_carpet']), ('apocalypsenow', 'concrete_barrier|barricade', ['andesite_wall']), ('apocalypsenow', 'reinforced_door', ['iron_door']), ('apocalypsenow', 'money', ['green_carpet']), ('apocalypsenow', '^ice', ['ice']),
    ('zombie_extreme', 'barricade', ['spruce_trapdoor[open=true]']), ('zombie_extreme', 'monitor|radio|tv|cans|body|register|lamp|spotlight|trap|birds|bucket', ['air']), ('horror_element_mod', 'blood|body|remains|soldier|hand|corpse|head|leg|entity|sign', ['air']), ('apocalypsenow', 'radio|tv|canned|plate|vending|cans|magazine', ['air']), ('zombie_extreme', 'fence', ['createdeco:industrial_iron_mesh_fence']), ('horror_element_mod', 'barricade', ['spruce_trapdoor[open=true]']),
    ('refueled', 'zebra', ['white_concrete']), ('refueled', '^post', ['iron_bars']), ('refueled', '.', ['black_concrete']),
    ('bigreactors', 'glass', ['tinted_glass']), ('bigreactors', 'fluid$', ['lime_stained_glass']), ('bigreactors', '.', ['createdeco:industrial_iron_sheet_metal']), ('refinedstorage', 'cable|grid$|transmitter|receiver|exporter|importer|detector', ['air']), ('refinedstorage', '.', ['create:industrial_iron_block']),
    ('vinery', 'grass_slab|dirt_slab|dirt_path_slab', ['mud_brick_slab']), ('vinery', 'wine_rack|barrel|press', ['barrel']), ('vinery', 'stackable_log', ['spruce_log[axis=x]']), ('vinery', 'bush|vine|leaves', ['oak_leaves[persistent=true]']), ('vinery', 'cherry_(stairs|slab|trapdoor|planks|button)', None), ('vinery', '.', ['air']),
    ('bakery', 'crate|jar$|breadbox', ['barrel']), ('bakery', 'cabinet|drawer', None), ('bakery', 'stove', ['smoker']), ('bakery', 'sink', ['cauldron']), ('bakery', '.', ['air']),
    ('securitycraft', 'reinforced_(.*)', ['\\1']), ('securitycraft', 'iron_door', ['iron_door']), ('securitycraft', '.', ['air']),
    ('moa_decor_bath', 'inodoro', ['quartz_stairs']), ('moa_decor_bath', '^lavabo', ['cauldron']), ('moa_decor_bath', 'lavadora', ['iron_block']), ('moa_decor_bath', 'esp_', ['air']), ('moa_decor_.*', 'barril', ['create:fluid_tank']), ('moa_decor_.*', 'pizarra', ['air']), ('moa_decor_.*', '.', ['air']),
    ('createbigcannons', 'traffic_cone', ['orange_candle']), ('createbigcannons', 'layer|barrel|chamber|cannon|shot|shell|breech|spring', ['createdeco:industrial_iron_support']), ('createbigcannons', 'nethersteel', ['netherite_block']),
    ('storagedrawers', '.', ['barrel']), ('trashcans', '.', ['cauldron']), ('comforts', '.', ['red_carpet']), ('rocks', '_rock|^rock', ['stone_button[face=floor]']), ('rocks|chalk|plushie_buddies|displaydelight|fastpaintings|exposure|tacz|naturalist|spore|legendary.*|slotmachinemod|wormhole|sentrymechanicalarm|create_radar|pipez|undead_revamp2|mapperbase|lost.*', '.', ['air']),
    ('justoutdoorstuffs', 'bench|sofa|chair|chaise', [AF + 'oak_bench']), ('justoutdoorstuffs', 'planter', [AF + 'oak_flower_box']), ('justoutdoorstuffs', '.', ['air']),
    ('farmersdelight', 'crate|cabinet|basket', ['barrel']), ('farmersdelight', 'stove', ['smoker']), ('farmersdelight', 'straw_bale|rice_bale', ['hay_block']), ('farmersdelight', 'rug|tatami', ['brown_carpet']), ('farmersdelight', '.', ['air']),
    ('lootr', '.', ['barrel']), ('deceasedcraft', '.', ['crying_obsidian']), ('item_scrapper', '.', ['anvil']), ('createaddition', 'barbed', ['cobweb']), ('createaddition', 'connector|relay|rod', ['air']), ('createaddition', '.', ['create:andesite_casing']),
    ('createdieselgenerators', 'canister|barrel', ['create:fluid_tank']), ('createdieselgenerators', '.', ['create:industrial_iron_block']), ('engineered_schematics|cfm_wap|animal_pen|create_central_kitchen', '.', ['air']),
]
KEEP = {'minecraft', 'create', 'createdeco', 'another_furniture'}
MISS = {}

@functools.lru_cache(None)
def chain(state):
    base, _, pr = state.partition('['); mod, name = base.split(':'); pr = '[' + pr if pr else ''
    if 'command_block' in name: return 'minecraft:air'
    if mod == 'refueled' and not name.startswith('post'): return state + '|minecraft:' + ('yellow' if 'color=yellow' in pr else 'white') + '_carpet'  # líneas pintadas
    if name.startswith('industrial_flat'):  # placa fina pegada a una cara
        return state + '|minecraft:iron_trapdoor' + ('[open=true]' if 'face=wall' in pr else '[half=top]' if 'face=ceiling' in pr else '[half=bottom]')
    if name.endswith('fancy_bed'): return state + '|minecraft:%s_bed' % (color(name) or 'white')
    if name.endswith('_couch'): c = color(name) or 'gray'; return state + '|another_furniture:%s_sofa|minecraft:%s_wool' % (c, c)
    if name.endswith('_pillow'): return state + '|minecraft:air'
    if name.endswith('_rungs'): return state + '|createdeco:industrial_iron_ladder|minecraft:ladder'
    if mod in ('minecraft', 'create', 'createdeco', 'another_furniture') and not (mod == 'minecraft' and name == 'grass'):
        if base == 'minecraft:chest' or base == 'minecraft:trapped_chest': return 'minecraft:barrel[facing=up]'
        return state
    alt = None
    if mod == 'lootr': return 'minecraft:barrel[facing=up]'
    for m, p, a in RULES:
        if re.fullmatch(m, mod) and re.search(p, name):
            alt = a if a is None else [re.sub('.*' + p + '.*', x, name) if '\\1' in x else x for x in a]; break
    if alt is None: alt = (furniture(name) if mod in ('refurbished_furniture', 'cfm', 'redeco', 'interiors', 'zombie_extreme', 'apocalypsenow', 'bakery', 'moa_decor_art', 'vinery') else None) or shaped(name) or furniture(name)
    if alt is None: MISS[base] = MISS.get(base, 0) + 1; alt = ['air']
    out = [] if mod == 'minecraft' else [state]
    for x in alt:
        x = x if ':' in x else 'minecraft:' + x
        if x == 'minecraft:quartz_stairs' and pr: x += pr
        out.append(x)
    if not out[-1].startswith('minecraft:'):
        z = out[-1]; n = z.split(':')[1].split('[')[0]
        v = 'minecraft:barrel' if 'drawer' in n or 'fluid_tank' in n else 'minecraft:' + (wood(n) or 'oak') + '_slab' if 'table' in n or 'bench' in n or 'stool' in n else None
        if v: out.append(v)
    return '|'.join(out)
