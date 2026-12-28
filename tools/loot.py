#!/usr/bin/env python3
"""Genera las tablas de loot. Uso: python3 tools/loot.py
Los objetos de mods opcionales van en etiquetas con required=false: si falta el mod, simplemente no salen."""
import json, os, shutil
D = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'data')
OUT = D + '/fallencities/loot_table/chests'
TAG = D + '/fallencities/tags/item/loot'
for p in (OUT, TAG, D + '/fallencities/loot_modifiers', D + '/fallencities/loot_table/tacz', D + '/fallencities/loot_table/plain', D + '/fallencities/loot_table/entities', D + '/neoforge/loot_modifiers'):
    shutil.rmtree(p, ignore_errors=True); os.makedirs(p)
L, F, I, S, T, CR = 'legendarysurvivaloverhaul:', 'farmersdelight:', 'immersiveengineering:', 'sophisticatedbackpacks:', 'tacz:', 'create:'

def dump(p, o):
    with open(p, 'w') as f: json.dump(o, f, ensure_ascii=False, separators=(',', ':'))

# ---- etiquetas de mods opcionales
TAGS = {
    'bandages': [L+'bandage', L+'plaster', L+'bandage', L+'healing_herbs'],
    'meds': [L+'medkit', L+'morphine', L+'tonic', L+'first_aid_supplies', L+'bandage', L+'plaster'],
    'medkit': [L+'medkit', L+'morphine', L+'first_aid_supplies'],
    'herbs': [L+'healing_herbs', L+'sun_fern_leaf', L+'ice_fern_leaf', L+'sun_fern_seeds', L+'ice_fern_seeds', L+'water_plant_seeds', L+'water_plant_bag'],
    'drinks': [L+'purified_water_bottle', L+'apple_juice', L+'melon_juice', L+'carrot_juice', L+'sweet_berries_juice', F+'apple_cider', F+'milk_bottle', F+'hot_cocoa'],
    'canteen': [L+'canteen', L+'large_canteen', L+'thermometer'],
    'thermal': [L+'heating_coat_1', L+'cooling_coat_1', L+'thermal_coat_1', L+'heating_coat_2', L+'cooling_coat_2', L+'warm_string', L+'cold_string'],
    'relics': [L+'heart_fragment', L+'heat_resistance_ring', L+'cold_resistance_ring', L+'thermal_resistance_ring'],
    'meals': [F+'chicken_sandwich', F+'hamburger', F+'egg_sandwich', F+'bacon_sandwich', F+'cooked_rice', F+'dumplings', F+'beef_stew', F+'fruit_salad', F+'honey_cookie', F+'chocolate_pie_slice', F+'dog_food'],
    'crops': [F+'cabbage', F+'tomato', F+'onion', F+'rice', F+'cabbage_seeds', F+'tomato_seeds', F+'straw', F+'canvas'],
    'knives': [F+'iron_knife', F+'flint_knife', F+'golden_knife'],
    'pots': [F+'cooking_pot', F+'skillet', F+'cutting_board'],
    'packs': [S+'backpack', S+'copper_backpack', S+'iron_backpack'],
    'packs_good': [S+'iron_backpack', S+'gold_backpack', S+'pickup_upgrade', S+'stack_upgrade_tier_1', S+'feeding_upgrade', S+'upgrade_base'],
    'ie_parts': [I+'component_iron', I+'component_steel', I+'wirecoil_copper', I+'wirecoil_electrum', I+'stick_steel', I+'ingot_steel', I+'plate_steel', I+'coal_coke', I+'treated_wood_horizontal', I+'component_electronic'],
    'ie_tools': [I+'hammer', I+'wirecutter', I+'screwdriver', I+'jerrycan', I+'axe_steel', I+'pickaxe_steel', I+'sword_steel', I+'toolbox'],
    'fuel': ['createdieselgenerators:diesel_bucket', 'createdieselgenerators:gasoline_bucket'],
    'spore': ['spore:compound', 'spore:circuit_board', 'spore:documents', 'spore:gas_mask', 'spore:ice_canister', 'spore:cdu'],
    'scg_ammo': ['scguns:compact_copper_round', 'scguns:standard_copper_round', 'scguns:shotgun_shell', 'scguns:compact_advanced_round', 'scguns:advanced_round'],
    # piezas de Aeronautics (con Simulated y Offroad); solo salen en la ciudad blanca y su geofrente
    'aero': ['aeronautics:wooden_propeller', 'aeronautics:andesite_propeller', 'aeronautics:aviators_goggles', 'aeronautics:white_envelope', 'aeronautics:adjustable_burner', 'simulated:portable_engine', 'simulated:white_portable_engine', 'simulated:gimbal_sensor', 'simulated:altitude_sensor', 'simulated:rope_winch', 'offroad:tire', 'offroad:wheel_mount'],
    'aero_top': ['aeronautics:propeller_bearing', 'aeronautics:gyroscopic_propeller_bearing', 'aeronautics:smart_propeller', 'aeronautics:levitite', 'aeronautics:pearlescent_levitite', 'simulated:gyroscopic_mechanism', 'simulated:engine_assembly', 'simulated:physics_assembler', 'simulated:swivel_bearing', 'offroad:monstrous_tire'],
    'scg_guns': ['scguns:makeshift_rifle', 'scguns:boomstick', 'scguns:combat_shotgun', 'scguns:greaser_smg', 'scguns:defender_pistol', 'scguns:m3_carabine', 'scguns:basic_turret', 'scguns:auto_turret'],
}
for k, v in TAGS.items():
    dump(f'{TAG}/{k}.json', {'values': [{'id': i, 'required': False} for i in dict.fromkeys(v)]})

# ---- lenguaje corto: 'item*peso@min-max', '#etiqueta*peso', '-*peso' = nada, '!ench', '?daño'; 'item+*peso' = sin desgaste (y, si va encantado, con más nivel)
def entry(s):
    ench = s.endswith('!'); s = s.rstrip('!')
    n = (1, 1)
    if '@' in s: s, r = s.split('@'); a = r.split('-'); n = (int(a[0]), int(a[-1]))
    w = 1
    if '*' in s: s, w = s.split('*'); w = int(w)
    if s == '-': return {'type': 'minecraft:empty', 'weight': w}
    fn = []
    new = s.endswith('+'); s = s.rstrip('+')
    if '~' in s: s, q = s.split('~'); fn.append({'function': 'minecraft:set_potion', 'id': 'minecraft:' + q})
    if n != (1, 1): fn.append({'function': 'minecraft:set_count', 'count': {'type': 'minecraft:uniform', 'min': n[0], 'max': n[1]}})
    if s[0] == '#': e = {'type': 'minecraft:tag', 'name': 'fallencities:loot/' + s[1:], 'expand': True, 'weight': w}
    else:
        e = {'type': 'minecraft:item', 'name': s if ':' in s else 'minecraft:' + s, 'weight': w}
        if not new and any(s.endswith(x) for x in ('_sword', '_pickaxe', '_axe', '_shovel', '_hoe', '_helmet', '_chestplate', '_leggings', '_boots', 'bow', 'shield', 'fishing_rod', 'shears', 'flint_and_steel')):
            fn.append({'function': 'minecraft:set_damage', 'damage': {'type': 'minecraft:uniform', 'min': .15, 'max': .85}})
    if ench: fn.append({'function': 'minecraft:enchant_with_levels', 'levels': {'type': 'minecraft:uniform', 'min': 22 if new else 8, 'max': 39 if new else 24}, 'options': '#minecraft:on_random_loot'})
    if fn: e['functions'] = fn
    return e

# La munición manda: la comida y las armas salen bastante menos que el resto. Se aplica solo a todas las tablas.
FEWER = 5  # los pesos se multiplican por esto para poder bajar los de 1
FOOD = set('''bread baked_potato dried_kelp apple cookie beetroot_soup mushroom_stew honey_bottle carrot potato pumpkin_pie cooked_beef cooked_chicken cooked_porkchop
    melon_slice sweet_berries golden_carrot cake create:bar_of_chocolate create:sweet_roll create:honeyed_apple #meals'''.split())
WEAPON = {'iron_sword', 'diamond_sword', 'bow', 'crossbow', '#scg_guns'}

def fewer(s):
    k = s.rstrip('!').split('*')[0].split('@')[0]
    e = entry(s); e['weight'] = round(e['weight'] * FEWER * (.3 if k in FOOD else .4 if k in WEAPON else 1)); return e

def pool(a, b, s):
    return {'rolls': {'type': 'minecraft:uniform', 'min': a, 'max': b} if a != b else a, 'entries': [fewer(x) for x in s.split()]}

def table(name, *pools, folder=OUT): dump(f'{folder}/{name}.json', {'type': 'minecraft:chest', 'pools': [pool(*p) for p in pools]})

JUNK = 'paper*6@1-4 string*6@1-3 glass_bottle*6 bone*4@1-2 rotten_flesh*6@1-3 stick*4@1-4 leather*3 bowl*3 '
CANNED = 'bread*8@1-3 baked_potato*6@1-4 dried_kelp*6@2-6 apple*7@1-3 cookie*5@2-6 beetroot_soup*2 mushroom_stew*2 honey_bottle*3 carrot*4@1-3 pumpkin_pie*2 '
SCRAP = 'iron_nugget*8@3-10 iron_ingot*5@1-3 copper_ingot*5@1-4 create:zinc_ingot*3@1-3 create:andesite_alloy*5@1-4 create:iron_sheet*4@1-3 create:copper_sheet*3@1-3 redstone*4@1-4 '

table('home', (2, 4, JUNK + 'candle*4@1-2 book*4 white_wool*3@1-2 clock*1 painting*2 flower_pot*2 create:experience_nugget*2@1-3'), (0, 1, CANNED + '#drinks*2 -*4'), (1, 1, '#bandages*3 torch*8@2-6 leather_boots*3 iron_sword*1 #packs*1 name_tag*1 emerald*2@1-2 -*8'))
table('kitchen', (2, 4, CANNED + 'paper*3@1-3 create:cardboard*2@1-2 #meals*2 #crops*1 sugar*3@1-3 egg*2@1-3 cooked_beef*2 cooked_chicken*3 create:bar_of_chocolate*2 create:builders_tea*2'), (1, 2, '#drinks*3 potion~water*2 glass_bottle*4@1-2 bowl*4 #knives*1 #pots*1 bucket*2 coal*4@1-3 -*3'))
table('medicine', (2, 4, '#bandages*5@1-3 #meds*3 paper*4@1-3 glass_bottle*5@1-2 honey_bottle*4 string*4@1-3 white_wool*2 potion~healing*3'), (1, 2, '#medkit*1 #herbs*2 golden_carrot*3 glistering_melon_slice*3 sugar*4@1-3 milk_bucket*2 -*5'), (0, 1, 'golden_apple*1 experience_bottle*3@1-3 potion~regeneration*2 -*6'))
table('hospital', (3, 5, '#bandages*5@1-4 #meds*4 #drinks*2 paper*3@1-3 glass_bottle*4@1-3 string*3@1-3 honey_bottle*3 potion~healing*3'), (1, 2, '#medkit*2 golden_apple*1 potion~regeneration*2 potion~strong_healing*1 glistering_melon_slice*3@1-2 golden_carrot*3@1-2 -*5'), (0, 1, '#relics*1 experience_bottle*4@1-4 -*20'))
# parques de bomberos y farmacias de hospital
table('fire', (2, 4, 'iron_axe*5 iron_shovel*3 flint_and_steel*1 bucket*4 water_bucket*3 torch*4@2-6 lead*3 ladder*3@3-8 chain*3@1-4 iron_nugget*3@3-8 bread*3@1-3 leather_helmet*2 leather_chestplate*2 leather_boots*3 #bandages*4@1-2 #drinks*3'), (1, 2, 'potion~fire_resistance*3 #medkit*2 iron_axe*2! iron_helmet*2 shield*2 spyglass*1 create:copper_backtank*1 create:copper_diving_helmet*1 create:wrench*2 #canteen*2 -*4'))
table('pharmacy', (3, 5, '#bandages*6@2-5 #meds*6@1-2 #herbs*2 glass_bottle*4@1-3 paper*2@1-3 sugar*3@1-4 honey_bottle*3 potion~healing*4'), (1, 2, '#medkit*3 potion~strong_healing*2 potion~regeneration*2 glistering_melon_slice*3@1-3 golden_apple*1 -*4'))
table('lab', (2, 4, '#spore*2 #meds*2 glass_bottle*5@1-4 redstone*4@2-6 glowstone_dust*4@1-4 gunpowder*3@1-3 blaze_powder*2 fermented_spider_eye*2 slime_ball*3@1-3 create:electron_tube*4@1-2'), (1, 2, 'experience_bottle*4@1-4 brewing_stand*1 ender_pearl*3@1-2 amethyst_shard*4@1-4 diamond*1 #relics*1 create:precision_mechanism*1 -*3'))
table('office', (2, 4, 'paper*10@2-8 book*5@1-2 ink_sac*4 feather*3 create:clipboard*3 clock*2 compass*2 map*3 create:cardboard*4@1-3 cookie*3@1-3'), (1, 1, 'gold_nugget*5@2-6 createdeco:brass_coin*4@1-6 createdeco:copper_coin*5@1-8 emerald*2 ender_pearl*1 #bandages*2 #drinks*2 -*6'))
table('electronics', (3, 5, 'redstone*7@2-8 repeater*4@1-2 comparator*3 create:electron_tube*5@1-3 create:brass_ingot*4@1-3 copper_ingot*5@1-4 quartz*4@1-4 redstone_lamp*2 daylight_detector*2 #ie_parts*1 lightning_rod*1'), (1, 1, 'create:linked_controller*1 create:redstone_link*3@1-2 create:display_link*2 create:precision_mechanism*2 observer*3 jukebox*1 #spore*1 -*4'))
table('school', (2, 4, 'paper*8@1-6 book*6@1-3 ink_sac*3 red_dye*2 blue_dye*2 yellow_dye*2 apple*5@1-2 cookie*4@1-4 writable_book*2 create:clipboard*2 clay_ball*3@1-4'), (0, 1, '#packs*3 leather_helmet*2 spyglass*1 experience_bottle*2 #bandages*2 -*4'))
table('library', (3, 5, 'book*10@1-3 paper*7@1-6 writable_book*2 map*3 candle*3 ink_sac*3'), (1, 1, 'book*2! experience_bottle*4@1-4 create:crafting_blueprint*1 -*4'))
table('police', (2, 4, 'arrow*8@3-10 leather_chestplate*3 chainmail_chestplate*3 iron_helmet*2 shield*3 iron_sword*3 crossbow*3 bow*3 handcuffs*0'.replace(' handcuffs*0', '') + ' torch*4@2-6 lead*2'), (1, 2, 'gunpowder*5@1-4 iron_ingot*4@1-3 #bandages*4 #medkit*1 #packs*1 spyglass*1 -*3'))
table('guns', (3, 5, 'arrow*8@6-16 spectral_arrow*2@2-6 crossbow*3! bow*3! gunpowder*6@2-6 iron_ingot*4@1-4 flint*3@1-4 firework_rocket*3@2-6 tnt*1'), (1, 2, 'iron_chestplate*2 iron_sword*2! shield*3 #packs_good*1 #canteen*2 -*3'))
table('storage', (2, 5, SCRAP + 'create:cardboard*5@1-4 string*4@1-4 leather*3@1-2 coal*4@1-4 oak_planks*4@4-12 glass*3@2-6 dried_kelp_block*2'), (1, 1, '#packs*1 #ie_parts*2 #drinks*2 name_tag*1 saddle*1 iron_block*1 create:super_glue*1 -*5'))
table('workshop', (3, 5, SCRAP + 'create:cogwheel*6@1-4 create:large_cogwheel*4@1-2 create:shaft*6@2-6 create:belt_connector*3@1-2 create:gearbox*2 create:fluid_pipe*3@1-4 create:andesite_casing*4@1-3 #ie_parts*1'), (1, 2, 'create:wrench*4 create:goggles*3 create:super_glue*3 create:hand_crank*3 create:mechanical_press*1 create:mechanical_mixer*1 create:mechanical_drill*2 create:mechanical_saw*2 create:brass_casing*2 create:deployer*1 #ie_tools*1 -*2'))
table('industrial', (3, 5, SCRAP + 'iron_block*1 copper_block*1 create:brass_ingot*4@1-4 create:brass_sheet*3@1-3 create:shaft*4@2-6 create:cogwheel*4@1-4 coal*5@2-8 lava_bucket*1 #ie_parts*2'), (1, 1, 'create:steam_engine*1 create:fluid_tank*3@1-3 create:mechanical_pump*2 create:encased_fan*2 create:blaze_burner*1 create:rotation_speed_controller*1 create:precision_mechanism*2 create:propeller*3 create:electron_tube*4@1-3 -*3'))
table('food', (2, 4, CANNED + 'create:cardboard*4@1-4 glass_bottle*4@1-3 paper*3@1-4 bowl*2 #meals*3 #crops*2 cooked_porkchop*3 melon_slice*4@2-5 sweet_berries*3@2-5 create:sweet_roll*2 create:honeyed_apple*1'), (1, 2, '#drinks*4 honey_bottle*3 milk_bucket*2 golden_carrot*1 cake*1 -*3'))
table('clothes', (2, 4, 'leather_helmet*4 leather_chestplate*4 leather_leggings*4 leather_boots*4 white_wool*3@1-3 string*5@1-4 leather*4@1-3 red_dye*2 blue_dye*2 create:cardboard_chestplate*1'), (1, 1, '#thermal*2 #packs*2 chainmail_leggings*1 leather_boots*2! turtle_helmet*1 -*4'))
table('tools', (2, 4, 'iron_pickaxe*4 iron_axe*4 iron_shovel*4 iron_hoe*2 shears*3 flint_and_steel*3 bucket*3 torch*6@3-10 iron_nugget*5@3-9 chain*3@1-4 ladder*4@2-8 lead*2 stick*4@2-6'), (1, 1, 'create:wrench*4 create:super_glue*3 #ie_tools*3 lantern*4 fishing_rod*3 iron_pickaxe*1! diamond_pickaxe*1 spyglass*1 compass*2 -*3'))
table('bank', (3, 5, 'gold_nugget*7@4-12 gold_ingot*5@1-4 emerald*6@1-5 createdeco:gold_coin*6@1-8 createdeco:brass_coin*6@2-10 createdeco:gold_coinstack*2 paper*4@1-5 lapis_lazuli*3@2-6'), (1, 1, 'gold_block*1 diamond*2@1-2 emerald_block*1 book*2! clock*3 name_tag*2 -*24'))
table('garage', (2, 4, SCRAP + 'black_wool*4@1-3 bucket*3 #fuel*3 create:shaft*3@1-3 create:fluid_pipe*2@1-3 coal*3@1-4 flint_and_steel*2 create:propeller*2 rail*2@2-8'), (1, 1, 'create:wrench*3 lava_bucket*1 minecart*2 #ie_tools*2 lantern*3 iron_axe*2 iron_pickaxe*2 #bandages*2 -*4'))
table('vehicle', (1, 3, JUNK + 'iron_nugget*5@2-6 bread*3 cookie*3@1-3 black_wool*3 redstone*2@1-3 map*2'), (1, 1, '#bandages*3 #drinks*3 #medkit*1 #packs*1 torch*4@1-4 compass*2 iron_axe*1 flint_and_steel*2 bucket*2 #fuel*2 #canteen*1 -*6'))
table('camp', (2, 4, CANNED + 'torch*7@2-8 coal*5@1-5 #bandages*4 #drinks*3 #meals*2 arrow*4@2-8 string*3@1-4'), (1, 2, '#medkit*2 #packs*2 #canteen*2 #herbs*3 #thermal*1 iron_sword*2 bow*2 white_bed*1 campfire*2 map*2 lantern*2 -*2'))
table('church', (2, 4, 'candle*6@1-4 book*4 bread*5@1-3 paper*4@1-3 honey_bottle*3 gold_nugget*4@2-6 bone*4@1-3 glass_bottle*3'), (1, 1, 'golden_apple*2 bell*1 totem_of_undying*1 book*2! experience_bottle*4@1-4 #herbs*3 -*8'))
table('farm', (3, 5, 'wheat*7@2-8 wheat_seeds*6@2-8 carrot*5@1-5 potato*5@1-5 beetroot_seeds*4@1-5 pumpkin_seeds*3@1-3 melon_seeds*3@1-3 bone_meal*5@2-6 hay_block*3@1-2 egg*3@1-4 #crops*4@1-3'), (1, 1, '#herbs*3 iron_hoe*3 lead*3 saddle*2 shears*3 bucket*3 name_tag*1 create:tree_fertilizer*2@1-3 leather_boots*2 -*2'))
table('military', (2, 4, 'arrow*6@6-16 gunpowder*5@2-6 iron_ingot*4@2-5 bread*4@2-4 baked_potato*4@2-5 torch*4@4-12 #bandages*5@1-3 iron_helmet*2 iron_chestplate*2 iron_leggings*2 iron_boots*2'), (1, 2, '#medkit*3 #canteen*2 #packs_good*2 crossbow*2! shield*2 spyglass*2 tnt*2@1-2 iron_sword*2! golden_apple*1 -*8'))
table('plane', (2, 4, JUNK + CANNED + 'map*3 compass*2 leather_chestplate*2 white_wool*2@1-3 string*4@2-5'), (1, 2, '#packs*2 #medkit*2 phantom_membrane*3@1-2 firework_rocket*4@2-6 create:copper_backtank*1 iron_ingot*5@2-5 emerald*3@1-4 -*8'))
table('shop_mix', (2, 5, JUNK + CANNED + 'candle*3@1-3 create:cardboard*4@1-3 leather_boots*2 book*3 torch*4@2-6 bucket*2'), (1, 1, '#drinks*4 #bandages*3 #packs*1 #meals*2 clock*2 name_tag*2 createdeco:copper_coin*3@2-8 -*4'))
table('trash', (1, 3, JUNK + 'rotten_flesh*6@1-3 poisonous_potato*4 iron_nugget*4@1-4 brown_mushroom*3 create:cardboard*3 leather_boots*1 bread*2'), (0, 1, '#bandages*2 createdeco:copper_coin*3@1-4 emerald*1 #drinks*1 -*8'))
table('metro', (2, 4, JUNK + CANNED + 'map*2 createdeco:copper_coin*4@1-6 torch*5@2-6 coal*3@1-3 rail*2@2-6'), (1, 1, 'create:track*4@4-16 create:schedule*2 create:goggles*2 #bandages*4 #packs*1 #canteen*2 lantern*3 create:conductor*0'.replace(' create:conductor*0', '') + ' -*4'))
table('sewer', (1, 3, 'rotten_flesh*6@1-4 bone*5@1-4 slime_ball*4@1-3 string*4@1-3 brown_mushroom*3@1-3 iron_nugget*4@1-5 gold_nugget*3@1-4 leather*2 lily_pad*2@1-2'), (0, 1, 'emerald*2@1-2 fishing_rod*3 iron_sword*1! #herbs*2 #bandages*2 diamond*1 heart_of_the_sea*1 nautilus_shell*2 -*6'))
table('nuclear', (3, 5, 'create:electron_tube*6@2-5 create:brass_ingot*6@2-6 create:brass_sheet*4@2-5 redstone*6@4-12 redstone_block*2@1-2 create:precision_mechanism*3 quartz*3@2-6 copper_block*2@1-2 iron_block*2 #bandages*3@1-2 #meds*2'), (1, 2, 'milk_bucket*4 potion~healing*2 golden_apple*2 diamond*3@1-2 create:brass_casing*3@1-3 create:mechanical_arm*1 create:copper_diving_helmet*2 #medkit*2 iron_helmet*3 #ie_parts*2 -*3'))
table('nuclear_core', (4, 6, 'create:precision_mechanism*6@1-3 create:electron_tube*5@3-8 create:brass_block*4@1-3 redstone_block*4@2-5 diamond*5@1-4 gold_ingot*3@2-6 glowstone*3@2-6 create:rose_quartz*3@2-6'), (1, 2, 'diamond_block*1 netherite_scrap*3@1-2 enchanted_golden_apple*1 golden_apple*4@1-2 diamond_pickaxe*2! diamond_chestplate*2! create:netherite_diving_helmet*1 create:rotation_speed_controller*2 totem_of_undying*1'), (1, 2, 'milk_bucket*4 #medkit*4 potion~strong_healing*3 potion~regeneration*3 create:copper_diving_helmet*2 create:copper_backtank*2 #relics*1'))
table('cable', (1, 1, 'create:wrench'), (1, 3, 'chain*5@2-6 torch*5@2-6 create:shaft*3@1-4 create:chain_conveyor*1 bread*4@1-3 map*2 paper*3@1-3'), (0, 1, '#thermal*2 #canteen*2 #bandages*3 -*2'))
table('lookout', (2, 4, 'spyglass*4 firework_rocket*4@3-8 bread*4@1-4 torch*4@4-10 map*3 arrow*4@4-12 coal*3@1-4'), (1, 2, 'elytra*1 golden_apple*2 diamond*2@1-2 #relics*1 #packs_good*2 #thermal*3 book*3! experience_bottle*4@2-6 iron_boots*2!'))
# refugios secretos y minas
table('bunker', (3, 5, CANNED + '#meals*3 #drinks*4 #bandages*4@1-2 torch*4@4-10 book*2 paper*3@1-4 create:electron_tube*3@1-2 redstone*3@2-6 clock*1 candle*2@1-3'), (1, 2, '#medkit*2 #canteen*2 golden_carrot*3@1-3 iron_ingot*4@2-5 create:brass_ingot*3@2-4 experience_bottle*3@1-4 potion~healing*2 #packs*1 -*4'))
table('bunker_armory', (4, 6, 'arrow*6@8-24 spectral_arrow*3@4-10 gunpowder*4@3-8 iron_ingot*4@3-7 tnt*2@1-3 #scg_ammo*4@8-20 #bandages*3@1-3'), (2, 3, 'iron_chestplate*2! iron_leggings*2! iron_helmet*2! iron_boots*2! diamond_sword*1! diamond_helmet*1! bow*2! crossbow*2! shield*2 #scg_guns*3 #packs_good*2'))
table('bunker_vault', (3, 4, 'diamond*7@2-5 emerald*4@3-9 gold_ingot*4@3-8 create:precision_mechanism*5@1-3 create:brass_ingot*4@4-10 ender_pearl*2@2-4 experience_bottle*4@4-10 create:sturdy_sheet*3@1-4'), (1, 2, 'golden_apple*6@1-3 book*5! diamond_chestplate*2! diamond_pickaxe*3! totem_of_undying*1 #relics*2 #packs_good*3 #scg_guns*2 create:netherite_backtank*1 create:extendo_grip*2 create:potato_cannon*2'), (1, 1, 'netherite_ingot*1 enchanted_golden_apple*1 diamond_block*1 netherite_scrap*3 diamond*6@2-4 create:rotation_speed_controller*3 create:mechanical_arm*3@1-2 -*4'))
table('mine', (3, 5, 'coal*7@2-8 raw_iron*6@1-6 raw_copper*6@2-7 create:raw_zinc*5@1-5 torch*6@4-12 iron_nugget*4@4-10 rail*3@3-10 cobblestone*2@4-12 bread*4@1-3 string*2@1-3'), (1, 2, 'iron_pickaxe*4 iron_shovel*3 iron_helmet*2 lantern*4 tnt*2@1-3 create:mechanical_drill*1 create:super_glue*1 create:goggles*1 bucket*2 #bandages*3 #drinks*2 -*3'))
table('mine_deep', (3, 5, 'raw_iron*5@3-7 raw_gold*5@1-5 redstone*5@3-9 lapis_lazuli*4@3-8 create:raw_zinc*4@2-6 torch*3@4-12 gunpowder*3@2-5'), (1, 2, 'diamond*4@1-2 emerald*3@1-2 iron_pickaxe*3! diamond_pickaxe*1 tnt*3@2-4 create:mechanical_drill*2@1-2 experience_bottle*3@2-5 golden_apple*1 -*3'))
table('mineshaft', (3, 5, 'coal*7@2-8 raw_iron*6@2-7 raw_copper*5@2-8 create:raw_zinc*4@1-5 torch*7@4-12 rail*6@4-16 iron_nugget*3@4-10 cobblestone*2@4-12 string*3@1-4 stick*3@2-6'), (1, 2, 'iron_pickaxe*4 iron_shovel*3 iron_helmet*2 lantern*4 minecart*4 powered_rail*3@3-9 tnt*3@1-3 create:mechanical_drill*1 create:andesite_alloy*3@2-6 name_tag*1 #bandages*3 #drinks*2 -*3'))
table('mineshaft_food', (2, 4, 'bread*8@1-4 baked_potato*6@2-6 cooked_beef*3@1-3 apple*4@1-3 dried_kelp*4@2-8 mushroom_stew*2 bowl*3@1-2 glass_bottle*3@1-3 melon_seeds*2@1-4 #drinks*5 #bandages*2'))
table('mineshaft_deep', (3, 5, 'raw_iron*5@3-8 raw_gold*5@2-6 redstone*5@4-10 lapis_lazuli*4@4-10 torch*3@4-12 gunpowder*3@2-6 create:raw_zinc*3@2-6'), (1, 2, 'diamond*4@1-3 emerald*3@1-3 diamond_pickaxe*1! tnt*3@2-4 golden_apple*2 experience_bottle*3@2-5 create:mechanical_drill*2@1-2 #medkit*2 -*3'))
table('mineshaft_town', (2, 4, 'bread*6@1-3 torch*5@3-8 coal*4@2-6 iron_nugget*3@3-9 string*2@1-3 stick*2@2-5 leather*3@1-3 glass_bottle*3@1-3 gold_nugget*3@2-6 arrow*2@3-8 #drinks*3'), (1, 2, 'iron_pickaxe*3! iron_shovel*2! lantern*3 compass*2 clock*2 map*2 saddle*1 name_tag*1 lead*2 #bandages*3 #canteen*1 -*6'))
table('mineshaft_gold', (2, 3, 'raw_gold*5@2-5 gold_nugget*6@4-12 gold_ingot*3@1-3'), (1, 1, 'golden_apple*2 spyglass*2 clock*3 diamond*1 emerald*2@1-3 golden_pickaxe*2! -*6'))

# casas de campo aisladas: el premio por llegar lejos
table('homestead', (3, 5, CANNED + '#meals*3 iron_ingot*5@2-6 torch*4@4-12 arrow*4@6-16 leather*3@2-4 gold_ingot*3@1-4 emerald*3@1-4 coal*4@3-8 create:andesite_alloy*3@2-6 golden_carrot*3@1-3'), (1, 2, '#medkit*3 #packs_good*2 #packs*3 iron_axe*3! bow*3! iron_sword*3! diamond*3@1-2 golden_apple*3 experience_bottle*4@2-6 saddle*2 spyglass*2 #canteen*2 #relics*1'), (0, 1, 'book*3! diamond_pickaxe*1 name_tag*2 create:precision_mechanism*2 #thermal*2 #ie_tools*2 -*3'))
table('survivor', (4, 6, 'arrow*6@8-24 gunpowder*4@3-8 iron_ingot*5@3-8 #bandages*5@2-4 #meals*4@1-3 bread*4@2-5 golden_carrot*3@2-4 torch*3@8-16 gold_ingot*3@2-5 cooked_beef*4@2-5'), (2, 2, '#medkit*4 #packs_good*3 crossbow*3! bow*3! iron_chestplate*3! iron_sword*3! diamond*4@1-3 golden_apple*4@1-2 experience_bottle*4@4-8 #canteen*2 shield*2 #relics*2'), (1, 1, 'diamond_sword*2! diamond_axe*2! diamond_chestplate*1 book*4! totem_of_undying*1 create:precision_mechanism*2@1-2 #thermal*2 -*3'))

# estructuras grandes y supervivientes
table('airport', (2, 4, JUNK + CANNED + '#fuel*3 map*4 compass*3 clock*3 leather_chestplate*2 leather_boots*2 white_wool*2@1-3 iron_nugget*3@2-8 createdeco:copper_coin*3@2-8'), (1, 2, '#packs*3 #bandages*3 #drinks*3 #medkit*1 firework_rocket*3@2-6 phantom_membrane*2@1-2 create:copper_backtank*1 create:propeller*3@1-2 iron_ingot*4@2-5 emerald*2@1-3 name_tag*1 -*6'))
table('harbor', (2, 4, SCRAP + 'chain*5@2-6 string*4@2-5 cod*3@1-3 dried_kelp_block*3@1-2 barrel*2 oak_planks*3@4-10 prismarine_shard*2@1-4 ink_sac*3@1-3'), (1, 2, 'fishing_rod*4 lead*3 compass*3 map*3 spyglass*2 oak_boat*2 bucket*3 nautilus_shell*2 heart_of_the_sea*1 create:propeller*2 create:copper_diving_helmet*1 create:copper_diving_boots*1 #bandages*3 #drinks*2 #packs*1 -*6'))
table('launch', (2, 4, 'iron_ingot*4@2-6 copper_ingot*3@2-6 create:electron_tube*5@1-3 create:iron_sheet*4@2-6 create:copper_sheet*3@2-5 redstone*4@2-8 quartz*3@2-6 paper*4@1-4 firework_rocket*4@2-8 gunpowder*3@2-5 #drinks*2'), (1, 2, 'create:precision_mechanism*3@1-2 create:sturdy_sheet*3@1-3 create:brass_ingot*4@2-5 spyglass*2 compass*2 clock*2 elytra*1 fire_charge*2@2-5 lava_bucket*1 experience_bottle*3@1-4 iron_helmet*2 leather_chestplate*2 #medkit*2 #relics*1 diamond*2@1-2 -*6'))
table('seabase', (2, 4, CANNED + 'dried_kelp*4@3-8 cod*2@1-3 prismarine_shard*4@2-6 prismarine_crystals*3@1-5 sea_pickle*2@1-3 glass*2@3-8 create:electron_tube*3@1-2 copper_ingot*4@2-5 redstone*3@2-6 paper*2@1-3 #drinks*3 #bandages*3@1-2'), (1, 2, 'create:copper_diving_helmet*2 create:copper_diving_boots*2 create:copper_backtank*2 nautilus_shell*4@1-2 heart_of_the_sea*1 trident*1 turtle_helmet*1 potion~water_breathing*3 potion~night_vision*2 experience_bottle*3@1-4 create:precision_mechanism*2 diamond*2@1-3 #medkit*2 #relics*1 -*5'))
table('coliseum', (2, 4, 'gold_nugget*6@3-12 iron_nugget*4@3-10 bone*5@1-4 clay_ball*3@2-6 candle*4@1-3 bread*3@1-3 string*3@1-3 leather*3@1-4 gold_ingot*3@1-3 arrow*4@4-12 brick*3@2-6 raw_gold*2@1-3'), (1, 2, 'golden_helmet*3! golden_chestplate*2! golden_sword*3! iron_sword*4! chainmail_helmet*3! chainmail_chestplate*3! shield*4 trident*1! golden_apple*3 emerald*3@1-5 diamond*2@1-3 saddle*2 bell*1 name_tag*2 potion~healing*2 book*2! experience_bottle*3@2-6 #relics*1 -*5'))
table('observatory', (2, 4, 'paper*5@1-5 glass_pane*3@1-4 redstone*4@1-6 quartz*4@1-5 amethyst_shard*4@1-4 copper_ingot*3@1-4 create:electron_tube*4@1-2 map*4 book*4@1-2 torch*3@2-6 #drinks*3'), (1, 2, 'spyglass*5 clock*3 compass*3 ender_pearl*2@1-2 create:precision_mechanism*3 create:goggles*2 firework_rocket*3@2-6 experience_bottle*4@1-4 potion~night_vision*2 book*3! diamond*2@1-2 emerald*2@1-3 #relics*1 #medkit*1 -*6'))
table('solar', (2, 4, 'copper_ingot*5@2-6 redstone*5@2-8 quartz*4@2-6 glass_pane*4@2-6 iron_nugget*4@3-8 create:copper_sheet*4@2-5 create:electron_tube*4@1-3 #ie_parts*2 #drinks*2'), (1, 2, 'redstone_block*3@1-2 daylight_detector*4@1-3 lightning_rod*2 create:precision_mechanism*2 create:wrench*2 create:goggles*2 gold_ingot*3@1-3 #ie_tools*2 iron_pickaxe*2! leather_boots*2 #bandages*2 -*6'))
table('truckstop', (2, 4, CANNED + JUNK + 'map*4 torch*4@2-8 coal*3@1-4 black_wool*2@1-3 bucket*3 createdeco:copper_coin*4@2-8 #drinks*4 #meals*2'), (1, 2, '#bandages*4 #packs*2 #canteen*2 create:wrench*2 flint_and_steel*3 compass*2 clock*2 lantern*3 iron_axe*2 leather_boots*2 lava_bucket*1 name_tag*1 emerald*2@1-3 #medkit*1 -*6'))
table('junkyard', (3, 5, SCRAP + 'waxed_exposed_copper*3@2-6 black_wool*4@1-4 chain*4@1-5 iron_bars*3@2-8 create:shaft*3@1-4 create:cogwheel*3@1-3 #ie_parts*2'), (1, 2, 'create:wrench*3 create:mechanical_press*1 create:mechanical_piston*2 create:propeller*3@1-2 create:sturdy_sheet*1@1-2 create:precision_mechanism*1 iron_block*2 copper_block*2 minecart*2 lead*2 #ie_tools*2 iron_pickaxe*2! shield*2 diamond*1 #bandages*2 -*5'))
table('waterworks', (2, 4, 'copper_ingot*5@2-6 create:copper_sheet*4@2-5 create:fluid_pipe*5@2-8 create:zinc_ingot*3@1-4 iron_nugget*4@3-8 redstone*3@1-5 clay_ball*3@2-6 slime_ball*3@1-3 glass_bottle*4@1-4 paper*3@1-4 create:electron_tube*2@1-2 #drinks*2 #meds*2'), (1, 2, 'create:mechanical_pump*3@1-2 create:fluid_tank*3@1-3 create:wrench*2 create:goggles*2 create:copper_diving_boots*1 create:copper_backtank*1 potion~water*3 potion~healing*2 #canteen*4 #bandages*3 bucket*3 fishing_rod*2 create:precision_mechanism*1 experience_bottle*3@1-3 diamond*1 -*5'))
table('theme_park', (2, 4, JUNK + 'cookie*5@2-6 honey_bottle*2 sugar*4@2-6 paper*3@1-4 red_wool*3@1-3 string*3@1-4 firework_rocket*4@1-4 createdeco:copper_coin*5@2-10 #drinks*4 #meals*3'), (1, 2, 'name_tag*3 music_disc_cat*2 music_disc_blocks*1 note_block*2 create:wrench*2 create:cogwheel*3@2-5 slime_ball*3@2-4 golden_carrot*2@1-3 emerald*2@1-3 #bandages*4 #packs*2 -*5'))
table('salt_mine', (2, 4, 'candle*5@1-4 lantern*3 torch*4@2-8 bread*3@1-3 coal*4@2-6 iron_nugget*4@3-8 rail*3@2-6 quartz*4@2-6 leather*2@1-3 #drinks*2'), (1, 2, 'iron_pickaxe*4! golden_pickaxe*2! diamond_pickaxe*1! tnt*2@1-3 golden_helmet*2! experience_bottle*3@1-4 emerald*2@1-3 diamond*1@1-2 #bandages*3 -*4'))
table('crystal_cave', (2, 4, 'amethyst_shard*6@2-8 quartz*5@2-8 torch*3@2-6 glass_bottle*2@1-3 iron_nugget*3@2-6 redstone*3@1-5 #drinks*3'), (1, 2, 'spyglass*3 iron_pickaxe*3! diamond*2@1-2 emerald*2@1-4 ender_pearl*2@1-2 experience_bottle*4@2-5 #thermal*4 #canteen*3 #bandages*3 -*4'))
table('cistern', (2, 4, 'gold_nugget*5@2-10 clay_ball*4@2-6 candle*4@1-3 cod*2@1-3 prismarine_shard*3@1-4 brick*3@2-6 string*3@1-3 glass_bottle*3@1-3 bone*3@1-3'), (1, 2, 'golden_sword*2! trident*1! nautilus_shell*3 gold_ingot*4@2-5 emerald*3@1-4 experience_bottle*3@2-5 book*2@1-2! heart_of_the_sea*1 -*5'))
table('derinkuyu', (2, 4, 'wheat*4@2-6 bread*4@1-3 clay_ball*3@2-6 candle*4@1-3 bone*4@1-4 leather*3@1-3 bowl*3@1-2 gold_nugget*3@2-8 pumpkin_seeds*2@1-4 string*3@1-3'), (1, 2, 'golden_apple*1 iron_sword*3! chainmail_chestplate*2! shield*2 gold_ingot*3@1-4 emerald*4@1-4 experience_bottle*3@2-5 book*2@1-2! saddle*2 name_tag*2 -*5'))
table('undercity', (3, 5, CANNED + JUNK + 'iron_ingot*4@2-6 gunpowder*3@2-5 bone*4@1-4 torch*4@4-10 redstone*3@2-6 lapis_lazuli*3@2-6 #bandages*4 #drinks*3'), (1, 3, 'diamond*3@1-3 golden_apple*3 echo_shard*2@1-2 iron_chestplate*3! diamond_sword*1! diamond_leggings*1! totem_of_undying*1 disc_fragment_5*1 ender_pearl*3@1-3 experience_bottle*4@3-8 obsidian*3@2-5 #medkit*3 #packs_good*2 #relics*2 -*5'))
table('greek_isles', (2, 4, 'cod*3@1-3 salmon*3@1-3 dried_kelp*3@2-6 bread*4@1-3 honey_bottle*2 string*3@1-4 blue_dye*3@1-4 blue_wool*2@1-3 candle*3@1-3 clay_ball*3@2-5 createdeco:copper_coin*3@2-8 #drinks*4 #meals*3'), (1, 2, 'fishing_rod*3! lead*2 spyglass*2 map*3 gold_ingot*2@1-3 emerald*3@1-4 nautilus_shell*2 heart_of_the_sea*1 book*2@1-2! #bandages*4 #packs*2 -*5'))
table('hold', (2, 4, CANNED + JUNK + 'torch*6@4-12 coal*4@2-6 gunpowder*4@2-5 candle*3@1-3 white_bed*2 string*3@1-4 #crops*1 #drinks*4 #bandages*5@1-2'), (1, 2, '#medkit*3 #packs*3 #canteen*3 #herbs*2 #thermal*2 spyglass*2 lantern*4 iron_ingot*5@2-6 emerald*3@1-4 experience_bottle*3@2-5 name_tag*2 shield*2 -*3'))
table('hold_armory', (3, 4, 'gunpowder*7@4-10 iron_ingot*5@3-7 copper_ingot*4@3-8 flint*3@2-5 tnt*2@1-3 #bandages*4@1-3 iron_nugget*4@6-16 shield*3 bow*2 crossbow*2'), (1, 2, 'iron_chestplate*3! iron_leggings*3! iron_helmet*3! iron_boots*3! diamond_helmet*1! #packs_good*3 #medkit*3 golden_apple*2 spyglass*2 firework_rocket*3@4-10'))

# la ciudad blanca de la meseta y, para sus cámaras selladas, lo mejor de todo el mod (poco)
table('tokyo3', (2, 3, 'paper*8@1-6 create:clipboard*2 glass_bottle*4@1-3 honey_bottle*3 bread*4@1-3 create:cardboard*3@1-3 redstone*5@2-6 quartz*5@2-8 create:electron_tube*5@1-4 create:brass_sheet*4@1-4 create:brass_ingot*4@2-5 iron_ingot*4@2-5 #drinks*3 #meals*2 clock*2 compass*2'), (1, 1, 'diamond*4@1-3 create:precision_mechanism*4@1-2 create:goggles*3 create:wrench*3 experience_bottle*4@3-8 golden_apple*3 gold_ingot*3@2-6 ender_pearl*2@1-3 create:brass_casing*3@2-4 create:sturdy_sheet*2@1-2 #medkit*2 #packs_good*2 #aero*3 -*6'), (0, 1, 'create:rotation_speed_controller*2 create:mechanical_arm*2 create:display_link*2 create:linked_controller*2 diamond_pickaxe+*1! netherite_scrap*1 -*16'))
table('tokyo3_vault', (2, 3, 'diamond*6@2-5 create:precision_mechanism*6@2-4 create:sturdy_sheet*4@2-5 create:brass_block*3@1-2 experience_bottle*4@8-16 golden_apple*4@1-3 emerald*3@4-10 create:electron_tube*4@4-8 #aero*4'), (1, 1, 'netherite_ingot*4 netherite_scrap*5@1-3 netherite_upgrade_smithing_template*3 enchanted_golden_apple*2 totem_of_undying*2 create:netherite_backtank*2 create:netherite_diving_helmet*2 create:netherite_diving_boots*2 create:mechanical_arm*3@1-2 create:rotation_speed_controller*3@1-2 create:extendo_grip*2 create:potato_cannon*1 create:wand_of_symmetry*1 create:schematicannon*1 #aero_top*3 book*3! #relics*2 -*8'), (1, 1, 'elytra+*1 netherite_chestplate+*1! netherite_pickaxe+*1! netherite_sword+*1! netherite_helmet+*1! #aero_top*2 -*19'))

# ---- TaCZ: los objetos llevan datos, así que van aparte y se suman solo si está el mod
def gun(i, w, mode='SEMI', ammo=6): return {'type': 'minecraft:item', 'name': 'tacz:modern_kinetic_gun', 'weight': w, 'functions': [{'function': 'minecraft:set_components', 'components': {'minecraft:custom_data': {'GunId': 'tacz:' + i, 'GunFireMode': mode, 'GunCurrentAmmoCount': ammo}}}]}
def ammo(i, w, a, b): return {'type': 'minecraft:item', 'name': 'tacz:ammo', 'weight': w, 'functions': [{'function': 'minecraft:set_components', 'components': {'minecraft:custom_data': {'AmmoId': 'tacz:' + i}}}, {'function': 'minecraft:set_count', 'count': {'type': 'minecraft:uniform', 'min': a, 'max': b}}]}
PIS = [gun('glock_17', 6), gun('cz75', 5, 'AUTO'), gun('p320', 4), gun('m1911', 5), gun('taurus943', 3), gun('rhino357', 2), gun('db_short', 3, ammo=2)]
LON = [gun('m870', 5, ammo=4), gun('kar98', 4, ammo=3), gun('hk_mp5a5', 4, 'AUTO', 12), gun('ump45', 4, 'AUTO', 10), gun('ak47', 3, 'AUTO', 10), gun('m16a1', 3, 'AUTO', 10), gun('m4a1', 2, 'AUTO', 10)]
MIL = [gun('m4a1', 4, 'AUTO', 20), gun('ak47', 4, 'AUTO', 20), gun('scar_l', 2, 'AUTO', 15), gun('hk416d', 2, 'AUTO', 15), gun('m700', 2, ammo=3), gun('fn_fal', 1, ammo=8), gun('m249', 1, 'AUTO', 30)]
# Solo calibres de las armas de arriba y de las que llevan los supervivientes de TaCZ NPCs
CIV = [ammo('9mm', 9, 10, 30), ammo('45acp', 7, 8, 24), ammo('12g', 6, 5, 14), ammo('22wmr', 3, 8, 20), ammo('357mag', 3, 6, 14), ammo('556x45', 3, 8, 24), ammo('762x39', 3, 8, 24), ammo('792x57', 2, 5, 12), ammo('30_06', 2, 5, 12)]
ARM = [ammo('556x45', 8, 16, 40), ammo('762x39', 7, 16, 40), ammo('9mm', 5, 16, 36), ammo('45acp', 3, 12, 28), ammo('12g', 3, 8, 16), ammo('308', 3, 8, 20), ammo('30_06', 2, 6, 14)]
def item(i, w, a, b): return entry(f'{i}*{w}@{a}-{b}')
# Sin TaCZ la munición son flechas, pólvora y, si está, la de Scorched Guns
ARR = [item('arrow', 10, 6, 16), item('gunpowder', 4, 2, 5), item('spectral_arrow', 2, 3, 8), item('#scg_ammo', 5, 6, 16)]
E = lambda w: {'type': 'minecraft:empty', 'weight': w}
WITH = {'type': 'neoforge:mod_loaded', 'modid': 'tacz'}; NONE = {'type': 'neoforge:not', 'value': WITH}
def total(l): return sum(e['weight'] for e in l)
def some(p, l): return l + ([E(round(total(l) * (1 / p - 1)))] if p < 1 else [])  # algo de la lista con probabilidad p
def rolls(a, b): return {'type': 'minecraft:uniform', 'min': a, 'max': b} if a != b else a
def tac(n, a, b, p, l, *g):
    """a-b montones de munición, cada uno con probabilidad p, y armas (probabilidad, lista)."""
    dump(f'{D}/fallencities/loot_table/tacz/{n}.json', {'neoforge:conditions': [WITH], 'type': 'minecraft:chest', 'pools': [{'rolls': rolls(a, b), 'entries': some(p, l)}] + [{'rolls': 1, 'entries': some(q, k)} for q, k in g]})
    dump(f'{D}/fallencities/loot_table/plain/{n}.json', {'neoforge:conditions': [NONE], 'type': 'minecraft:chest', 'pools': [{'rolls': 1, 'entries': some(min(1, p * (a + b) / 4), ARR)}]})
tac('few', 1, 1, .3, CIV)
tac('low', 1, 2, .85, CIV, (.02, PIS))
tac('camp', 2, 3, .9, CIV, (.05, PIS), (.015, LON))
tac('police', 2, 3, .9, CIV, (.13, PIS), (.04, LON))
tac('guns', 3, 5, 1, CIV, (.22, PIS), (.12, LON))
tac('military', 3, 4, 1, ARM, (.09, MIL))
tac('armory', 4, 6, 1, ARM + CIV, (.2, MIL), (.15, PIS))
WHERE = {'few': ['tokyo3', 'kitchen', 'food', 'office', 'school', 'library', 'medicine', 'hospital', 'pharmacy', 'church', 'trash', 'sewer', 'farm', 'electronics', 'bank', 'workshop', 'industrial', 'mine', 'mine_deep', 'mineshaft', 'mineshaft_deep', 'mineshaft_food', 'mineshaft_town', 'mineshaft_gold', 'nuclear', 'cable', 'salt_mine', 'crystal_cave', 'cistern', 'derinkuyu'],
         'low': ['fire', 'home', 'vehicle', 'garage', 'shop_mix', 'clothes', 'tools', 'storage', 'metro', 'lookout', 'plane', 'airport', 'harbor', 'bunker', 'launch', 'seabase', 'coliseum', 'observatory', 'solar', 'truckstop', 'junkyard', 'waterworks', 'theme_park', 'greek_isles', 'undercity'],
         'camp': ['camp', 'homestead', 'hold'], 'police': ['police'], 'guns': ['guns', 'survivor'], 'military': ['military', 'tokyo3_vault'], 'armory': ['bunker_armory', 'hold_armory']}
# lo que suelta un superviviente al morir: más que nada, su munición
drop = {'type': 'minecraft:entity', 'pools': [pool(0, 1, '#bandages*4 bread*3 emerald*2@1-2 iron_ingot*2@1-2 #drinks*2 -*5')]}
names = ['fallencities:tacz_drop', 'fallencities:plain_drop']
dump(f'{D}/fallencities/loot_table/entities/survivor.json', drop)
for kind, cond in (('tacz', WITH), ('plain', NONE)): dump(f'{D}/fallencities/loot_modifiers/{kind}_drop.json', {'neoforge:conditions': [cond], 'type': 'neoforge:add_table', 'conditions': [{'condition': 'neoforge:loot_table_id', 'loot_table_id': 'fallencities:entities/survivor'}], 'table': f'fallencities:{kind}/few'})
for k, v in WHERE.items():
    for t in v:
        for kind, cond in (('tacz', WITH), ('plain', NONE)):
            names.append(f'fallencities:{kind}_{t}')
            dump(f'{D}/fallencities/loot_modifiers/{kind}_{t}.json', {'neoforge:conditions': [cond], 'type': 'neoforge:add_table', 'conditions': [{'condition': 'neoforge:loot_table_id', 'loot_table_id': f'fallencities:chests/{t}'}], 'table': f'fallencities:{kind}/{k}'})
dump(f'{D}/neoforge/loot_modifiers/global_loot_modifiers.json', {'replace': False, 'entries': names})
print(len(os.listdir(OUT)), 'tablas,', len(TAGS), 'etiquetas')
