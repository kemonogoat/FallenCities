package com.fallencities.build;

import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * Locales del centro comercial. Cada uno es un volumen con el escaparate al norte (z = 0), la capa 0 de suelo y cinco de alto,
 * que {@link Mall} gira y pega en su sitio.
 */
final class MallShops {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;

    /** Qué se vende, rótulo, color de la banda y suelo. */
    record Shop(String type, String name, String color, String floor) {}

    private static final String TILE = "polished_diorite*8,smooth_stone*4,polished_andesite", WOOD = "spruce_planks*9,stripped_spruce_wood*2,brown_concrete", OAK = "oak_planks*9,stripped_oak_wood*2,brown_concrete", DARK = "polished_deepslate*7,deepslate_tiles*3,cracked_deepslate_tiles", CLEAN = "white_concrete*7,smooth_quartz*4,light_gray_concrete*2";

    static final List<Shop> ALL = List.of(
            new Shop("shop_clothes", "MODA 90", "magenta", TILE), new Shop("toys", "JUGUETES", "yellow", "light_blue_concrete*5,yellow_concrete*2,white_concrete*2"), new Shop("pharmacy", "FARMACIA", "lime", CLEAN),
            new Shop("shop_electronics", "ELECTRO", "light_blue", CLEAN), new Shop("jewel", "JOYERIA", "purple", DARK), new Shop("bookshop", "LIBRERIA", "brown", OAK),
            new Shop("arcade", "RECREATIVOS", "purple", "black_concrete*6,purple_concrete*2,blue_concrete"), new Shop("sport", "DEPORTES", "red", "green_concrete*7,lime_concrete"), new Shop("hair", "PELUQUERIA", "pink", CLEAN),
            new Shop("diner", "BURGER DON", "orange", TILE), new Shop("music", "DISCOS", "black", WOOD), new Shop("pets", "MASCOTAS", "green", TILE),
            new Shop("home", "MUEBLES", "blue", OAK), new Shop("perfume", "PERFUMERIA", "pink", CLEAN), new Shop("shop_tools", "FERRETERIA", "yellow", "smooth_stone*7,andesite*3"),
            new Shop("gym", "GIMNASIO", "red", DARK), new Shop("gunshop", "CAZA Y PESCA", "green", WOOD), new Shop("flowers", "FLORISTERIA", "lime", "moss_block*2,polished_andesite*6,stone_bricks"),
            new Shop("shop_clothes", "ZAPATERIA", "brown", OAK), new Shop("bank", "BANCO", "blue", TILE), new Shop("diner", "CAFE LUNA", "brown", WOOD),
            new Shop("video", "VIDEOCLUB", "blue", "blue_wool*7,black_wool"), new Shop("travel", "VIAJES", "cyan", CLEAN), new Shop("optic", "OPTICA", "light_blue", CLEAN),
            new Shop("workshop", "TALLER CREATE", "orange", "smooth_stone*7,andesite*3"), new Shop("sweets", "GOLOSINAS", "pink", "pink_concrete*5,white_concrete*5"), new Shop("shop_clothes", "VAQUEROS", "blue", WOOD),
            new Shop("restaurant", "PIZZERIA ROMA", "red", "red_terracotta*6,terracotta*3"), new Shop("photo", "FOTO YA", "yellow", CLEAN), new Shop("shop_food", "PANADERIA", "yellow", OAK),
            new Shop("clocks", "RELOJERIA", "gray", DARK), new Shop("shop_electronics", "TELEFONIA", "orange", CLEAN), new Shop("bowl", "BOLERA", "purple", "gray_concrete*7,black_concrete"));

    /** Azul sin repetir hasta que se acaban: cada centro los reparte en otro orden. */
    static List<Shop> deck(Rand r) {
        List<Shop> l = new ArrayList<>(ALL);
        for (int i = l.size() - 1; i > 0; i--) java.util.Collections.swap(l, i, r.i(i + 1));
        return l;
    }

    private final Vox v;
    private final Rand r;
    private final Rooms m;

    private MallShops(int w, int d, Rand r) { v = new Vox(w, 6, d, 0); this.r = r; m = new Rooms(v, r); m.mess = .6; }

    static String band(String c) { return c + "_concrete"; }

    /** Local con sus cuatro paredes y w x d contándolas. corner = otro escaparate en el lado oeste; si el fondo da para ello, con trastienda y salida al pasillo de servicio. */
    static Vox unit(Rand r, Shop s, int w, int d, boolean corner, boolean back, B.Mix wall, long seed) {
        MallShops q = new MallShops(w, d, r);
        Vox v = q.v;
        int in = back ? d - 8 : d - 1, door = w / 2 - 1;
        v.fill(0, 0, 0, w - 1, 0, d - 1, B.mix(s.floor), seed);
        v.fill(0, 1, 0, w - 1, 5, d - 1, B.AIR);
        v.walls(0, 1, 0, w - 1, 5, d - 1, wall, seed);
        if (back) v.fill(1, 1, in, w - 2, 5, in, wall, seed);
        boolean shut = r.chance(.15);
        String pane = shut ? "iron_bars" : "glass", band = band(s.color);
        v.fill(1, 1, 0, w - 2, 3, 0, pane); v.fill(0, 4, 0, w - 1, 5, 0, band);
        v.fill(door, 1, 0, door + 1, 3, 0, B.AIR);
        q.m.keepOpen(door, 0); q.m.keepOpen(door + 1, 0);
        if (corner) {
            v.fill(0, 1, 1, 0, 3, d - 2, pane); v.fill(0, 4, 0, 0, 5, d - 1, band); v.fill(0, 1, d / 2, 0, 3, d / 2 + 1, B.AIR);
            q.m.keepOpen(0, d / 2); q.m.keepOpen(0, d / 2 + 1);
        }
        if (back) {
            for (int z : new int[]{in, d - 1}) { int x = z == in ? door + 2 : door; v.fill(x, 1, z, x + 1, 3, z, B.AIR); q.m.keepOpen(x, z); q.m.keepOpen(x + 1, z); }
            v.fill(1, 0, in, w - 2, 0, d - 1, "smooth_stone");
        }
        q.fit(s.type, 1, 1, w - 2, in - 1);
        if (back) { q.m.furnish("storage", 1, in + 1, w - 2, d - 2, 1, 5); if (r.chance(.3)) q.m.spawner(r.i(2, 4), 1, in + 3, Mobs.Kind.WALKERS); }
        return v;
    }

    /** Una planta de una tienda ancla: sala corrida con una sección por tipo y pasillos de tres entre ellas. floor = suelo de cada sección. */
    static Vox hall(Rand r, int w, int d, B.Mix floor, long seed, String... types) {
        MallShops q = new MallShops(w, d, r);
        q.v.fill(0, 0, 0, w - 1, 0, d - 1, floor, seed); q.v.fill(0, 1, 0, w - 1, 5, d - 1, B.AIR);
        int n = types.length, each = (w - 3 * (n - 1)) / n;
        for (int k = 0; k < n; k++) {
            int x0 = k * (each + 3), x1 = k == n - 1 ? w - 1 : x0 + each - 1;
            q.v.fill(x0, 0, 2, x1, 0, d - 2, band(r.pick("light_gray", "white", "light_gray", "gray")));
            q.fit(types[k], x0, 2, x1, d - 1);
        }
        return q.v;
    }

    /** Supermercado: almacén en los primeros 16 de ancho, junto al muelle; fruta, cajas, pasillos, congelados y mostrador de carne y pescado. */
    static Vox market(Rand r, int w, int d, B.Mix wall, long seed) {
        MallShops q = new MallShops(w, d, r);
        Vox v = q.v;
        v.fill(0, 0, 0, w - 1, 0, d - 1, B.mix("white_concrete*5,polished_diorite*6,smooth_stone*3"), seed); v.fill(0, 1, 0, w - 1, 5, d - 1, B.AIR);
        v.fill(0, 0, 0, 15, 0, d - 1, "smooth_stone"); v.fill(16, 1, 0, 16, 5, d - 1, wall, seed);
        for (int z : new int[]{4, d - 6}) { v.fill(16, 1, z, 16, 3, z + 1, B.AIR); q.m.keepOpen(16, z); q.m.keepOpen(16, z + 1); }
        q.m.furnish("storage", 1, 1, 15, d - 1, 1, 5);
        // congelados contra el fondo
        for (int x = 34; x < w - 20; x++) { boolean end = (x - 34) % 6 == 5; v.set(x, 1, d - 1, end ? "iron_block" : "packed_ice"); v.set(x, 2, d - 1, end ? "iron_block" : r.chance(.3) ? "snow_block" : "packed_ice"); if (!end && r.chance(.8)) { v.set(x, 1, d - 2, "smooth_quartz_slab"); } if (end) q.m.loot(x, 1, d - 2, "food", N); }
        q.m.furnish("shop_food", 33, 5, w - 18, d - 4, 1, 5);
        // fruta y verdura, en mesas de cajones
        for (int z = 5; z < d - 3; z += 4) for (int x = 19; x < 31; x += 5) for (int a = 0; a < 3; a++) for (int b = 0; b < 2; b++) if (v.empty(x + a, 1, z + b)) {
            if (r.chance(.1)) q.m.loot(x + a, 1, z + b, "food", Direction.UP); else v.set(x + a, 1, z + b, r.pick("melon", "pumpkin", "hay_block", "composter", "composter", "brown_mushroom_block", "moss_block", "spruce_planks"));
        }
        // carne y pescado: mostrador con hielo y cámara detrás
        int c = w - 14;
        for (int z = 4; z < d - 2; z++) if (z % 9 > 1) { v.set(c, 1, z, z % 9 == 2 || z % 9 == 8 ? "smooth_quartz" : "packed_ice"); if (r.chance(.4)) v.set(c, 2, z, r.pick("glass_pane", "red_carpet", "light_gray_carpet", "orange_carpet")); }
        for (int z = 5; z < d - 2; z += 4) { q.m.loot(w - 2, 1, z, r.pick("kitchen", "food"), W); v.set(w - 2, 1, z + 1, r.pick("smoker[facing=west]", "iron_block", "water_cauldron[level=1]", "crafting_table")); if (r.chance(.6)) v.set(w - 5, 1, z, "iron_block"); }
        // cajas, con su cinta y su pantalla
        for (int x = 20; x < w - 6; x += 5) if (x < w / 2 - 9 || x > w / 2 + 7) { v.fill(x, 1, 1, x, 1, 3, "smooth_quartz"); v.set(x, 1, 2, "black_concrete"); v.set(x, 2, 1, "black_stained_glass_pane"); if (r.chance(.3)) v.set(x + 1, 1, 2, "another_furniture:gray_stool|spruce_stairs"); }
        for (int k = 0; k < 7; k++) { int x = r.i(19, w - 6), z = r.i(2, d - 4); if (v.empty(x, 1, z)) v.set(x, 1, z, B.f("cauldron", N)); } // carros de la compra abandonados
        for (int x = 24; x < w - 4; x += 12) q.m.lampCeil(x, 1, d / 2, 5);
        return v;
    }

    /* ---------- surtido ---------- */

    private boolean free(int x, int z) { return v.empty(x, 1, z) && !v.empty(x, 0, z); }

    /** Lejos del escaparate y de las paredes interiores no hace falta mirar puertas: las filas empiezan en z0 + 3. */
    private void fit(String t, int x0, int z0, int x1, int z1) {
        int cx = (x0 + x1) / 2;
        switch (t) {
            case "toys" -> {
                String[] c = {"red_concrete", "yellow_concrete", "blue_concrete", "lime_concrete", "orange_wool", "pink_wool", "light_blue_wool", "note_block", "create:cardboard_block|composter"};
                racks(x0, z0 + 3, x1, z1, 4, "shop_mix", c);
                bear(cx + 2, z0 + 1);
                till(x0, z0 + 1);
            }
            case "jewel" -> {
                for (int z = z0 + 3; z + 1 <= z1 - 1; z += 4) for (int x = x0 + 2; x + 2 <= x1 - 1; x += 5) for (int a = 0; a < 3; a++) {
                    if (r.chance(.06)) { m.loot(x + a, 1, z, "bank", S); continue; }
                    v.set(x + a, 1, z, a == 1 ? "chiseled_quartz_block" : "smooth_quartz");
                    v.set(x + a, 2, z, r.pick("glass", "glass", "amethyst_cluster", "air", "gold_block", "create:rose_quartz_lamp|amethyst_block"));
                }
                wall(x0, z0 + 2, x1, z1, "bank", 2, "chiseled_quartz_block", "polished_blackstone");
            }
            case "music" -> {
                racks(x0, z0 + 3, x1, z1, 4, "shop_mix", "note_block", "jukebox", "black_wool", "bookshelf", "note_block", "chiseled_bookshelf[facing=east]");
                till(x0, z0 + 1);
            }
            case "hair" -> {
                for (int z = z0 + 2; z < z1; z += 3) for (int s = 0; s < 2; s++) {
                    int x = s == 0 ? x0 : x1; Direction f = s == 0 ? W : E;
                    if (!free(x, z)) continue;
                    v.set(x, 1, z, "smooth_quartz"); v.set(x, 2, z, "light_blue_stained_glass"); v.set(x, 3, z, "light_blue_stained_glass");
                    m.chair(x + (s == 0 ? 2 : -2), 1, z, f);
                    if (r.chance(.5) && free(x, z + 1)) v.set(x, 1, z + 1, "water_cauldron[level=" + r.i(1, 3) + "]");
                }
                wall(x0, z0 + 2, x1, z1, "home", 2, "smooth_quartz"); m.sofa(cx, 1, z1, N); till(cx - 1, z0 + 2);
            }
            case "sport" -> {
                racks(x0, z0 + 3, x1, z1, 5, "survivor", "target", "orange_wool", "white_wool", "hay_block", "create:cardboard_block|composter", "red_wool");
                wall(x0, z0 + 2, x1, z1, "camp", 1, "target", "stripped_oak_log"); till(x0, z0 + 1);
            }
            case "pets" -> {
                for (int z = z0 + 3; z + 2 < z1; z += 5) for (int x = x0 + 2; x + 2 <= x1 - 1; x += 5) for (int a = 0; a < 3; a++) for (int b = 0; b < 2; b++) {
                    boolean tank = (x + z) % 2 == 0;
                    v.set(x + a, 1, z + b, tank ? "smooth_quartz" : "hay_block");
                    v.set(x + a, 2, z + b, tank ? "glass" : r.chance(.8) ? "iron_bars" : "air");
                    if (tank) v.set(x + a, 3, z + b, "smooth_quartz_slab");
                }
                wall(x0, z0 + 2, x1, z1, "food", 3, "hay_block", "composter", "bone_block"); till(x0, z0 + 1);
            }
            case "perfume" -> {
                for (int z = z0 + 3; z < z1 - 1; z += 3) for (int x = x0 + 2; x + 1 <= x1 - 1; x += 4) for (int a = 0; a < 2; a++) { v.set(x + a, 1, z, "smooth_quartz"); if (r.chance(.75)) v.set(x + a, 2, z, r.pick("brewing_stand", "pink_candle[candles=3]", "white_candle[candles=2]", "potted_allium", "flower_pot", "purple_candle[candles=4]")); }
                wall(x0, z0 + 2, x1, z1, "medicine", 2, "pink_stained_glass", "white_concrete", "smooth_quartz"); till(x0, z0 + 1);
            }
            case "arcade" -> {
                String[] c = {"blue_glazed_terracotta", "magenta_glazed_terracotta", "cyan_glazed_terracotta", "red_glazed_terracotta"};
                for (int z = z0 + 3; z + 1 <= z1 - 1; z += 5) for (int x = x0 + 1; x <= x1 - 1; x++) if ((x - x0) % 6 != 5) for (int b = 0; b < 2; b++) {
                    if (r.chance(.12)) continue;
                    v.set(x, 1, z + b, r.pick("black_concrete", "gray_concrete")); v.set(x, 2, z + b, B.f(r.pick(c), b == 0 ? N : S));
                    if (b == 0 && r.chance(.45) && free(x, z - 1)) v.set(x, 1, z - 1, "another_furniture:black_stool|polished_blackstone_slab");
                }
                m.loot(x0, 1, z0 + 2, "electronics", E); m.loot(x1, 1, z0 + 2, "trash", W); wall(x0, z0 + 2, x1, z1, "food", 1, "smooth_quartz");
            }
            case "gym" -> {
                for (int z = z0 + 2; z + 2 <= z1; z += 4) for (int x = x0 + 1; x + 2 <= x1; x += 4) switch (r.i(4)) {
                    case 0 -> { v.set(x, 1, z, "iron_block"); v.set(x + 1, 1, z, "lightning_rod[facing=east]"); v.set(x + 2, 1, z, "iron_block"); }
                    case 1 -> { v.set(x, 1, z, "polished_blackstone_slab"); v.set(x, 1, z + 1, "polished_blackstone_slab"); v.set(x, 1, z - 1, "iron_bars"); }
                    case 2 -> { v.set(x, 1, z, "anvil"); v.set(x + 1, 1, z, B.f("another_furniture:black_stool|spruce_slab", N)); }
                    default -> { for (int a = 0; a < 2; a++) v.set(x + a, 1, z, r.pick("blue_carpet", "red_carpet")); }
                }
                wall(x0, z0 + 2, x1, z1, "home", 2, "light_blue_stained_glass", "iron_block");
            }
            case "flowers" -> {
                for (int z = z0 + 3; z < z1; z += 3) for (int x = x0 + 1; x <= x1 - 1; x++) if ((x - x0) % 5 != 4) { v.set(x, 1, z, r.pick("moss_block", "composter", "rooted_dirt", "spruce_planks")); if (r.chance(.8)) v.set(x, 2, z, r.pick("azalea", "flowering_azalea", "potted_poppy", "potted_blue_orchid", "potted_fern", "potted_allium", "oak_leaves[persistent=true]")); }
                wall(x0, z0 + 2, x1, z1, "farm", 2, "composter", "flowering_azalea_leaves[persistent=true]"); till(x0, z0 + 1);
            }
            case "home" -> {
                int k = r.i(3);
                for (int z = z0 + 2; z + 3 <= z1; z += 6) for (int x = x0 + 1; x + 3 <= x1; x += 6) switch (k++ % 3) {
                    case 0 -> { m.bed(x, 1, z + 1, N); m.bed(x + 1, 1, z + 1, N); v.set(x + 2, 1, z, B.f("another_furniture:oak_drawer|barrel", S)); v.set(x + 2, 2, z, "another_furniture:white_lamp[facing=up,lit=false,base=true]|lantern"); }
                    case 1 -> { for (int a = 0; a < 3; a++) v.set(x + a, 1, z, B.f("another_furniture:" + (z % 2 == 0 ? "red" : "blue") + "_sofa[type=" + (a == 0 ? "right" : a == 1 ? "middle" : "left") + "]|quartz_stairs", S)); m.table(x + 1, 1, z + 2); }
                    default -> { for (int a = 0; a < 2; a++) { m.table(x + a, 1, z + 1); m.chair(x + a, 1, z, S); m.chair(x + a, 1, z + 2, N); } m.onTable(x, 2, z + 1); }
                }
                wall(x0, z0 + 2, x1, z1, "home", 3, "another_furniture:oak_drawer|bookshelf", "bookshelf"); till(x0, z0 + 1);
            }
            case "video" -> { racks(x0, z0 + 3, x1, z1, 4, "electronics", "chiseled_bookshelf[facing=east]", "black_concrete", "bookshelf", "blue_concrete"); wall(x0, z0 + 2, x1, z1, "shop_mix", 1, "chiseled_bookshelf"); till(x0, z0 + 1); }
            case "sweets" -> {
                racks(x0, z0 + 3, x1, z1, 4, "food", "pink_concrete", "red_mushroom_block", "honeycomb_block", "slime_block", "magenta_concrete", "melon", "glass");
                till(x0, z0 + 1);
            }
            case "travel", "photo", "optic" -> {
                for (int z = z0 + 3; z + 1 < z1; z += 5) for (int x = x0 + 2; x + 1 <= x1 - 1; x += 5) { v.set(x, 1, z, "smooth_quartz"); v.set(x + 1, 1, z, "smooth_quartz"); if (r.chance(.7)) v.set(x, 2, z, t.equals("optic") ? "glass_pane" : "black_stained_glass_pane"); m.chair(x, 1, z + 1, N); m.chair(x + 1, 1, z - 1, S); }
                wall(x0, z0 + 2, x1, z1, t.equals("photo") ? "electronics" : t.equals("optic") ? "medicine" : "office", 2, t.equals("optic") ? "glass" : "bookshelf", "smooth_quartz"); m.sofa(cx, 1, z1, N);
            }
            case "clocks" -> {
                for (int z = z0 + 3; z < z1 - 1; z += 4) for (int x = x0 + 2; x + 1 <= x1 - 1; x += 4) { v.set(x, 1, z, "dark_oak_planks"); v.set(x, 2, z, r.pick("glass", "create:brass_block|gold_block", "create:brass_casing|smooth_stone")); v.set(x + 1, 1, z, "dark_oak_planks"); }
                wall(x0, z0 + 2, x1, z1, "workshop", 2, "stripped_dark_oak_log", "create:brass_casing|smooth_stone"); till(x0, z0 + 1);
            }
            case "bowl" -> { // pistas a lo largo, con bolos al fondo y asientos delante
                for (int x = x0 + 1; x + 2 <= x1; x += 4) {
                    v.fill(x, 0, z0 + 5, x + 1, 0, z1, "stripped_birch_wood"); v.fill(x + 2, 0, z0 + 5, x + 2, 0, z1, "black_concrete");
                    for (int a = 0; a < 2; a++) if (r.chance(.7)) v.set(x + a, 1, z1 - 1, r.chance(.6) ? "white_candle[candles=" + r.i(2, 4) + "]" : "end_rod");
                    v.set(x, 1, z0 + 3, "smooth_quartz"); if (r.chance(.6)) v.set(x + 1, 1, z0 + 2, B.f("another_furniture:red_sofa[type=single]|red_nether_brick_stairs", S));
                }
                m.loot(x0, 1, z0 + 1, "food", E); m.loot(x1, 1, z0 + 4, "trash", W);
            }
            default -> { m.furnish(t, x0, z0, x1, z1, 1, 5); return; }
        }
        m.lampCeil(cx, 1, (z0 + z1) / 2, 5);
        for (int k = (x1 - x0 + 1) * (z1 - z0 + 1) / 16; k > 0; k--) { int x = r.i(x0, x1), z = r.i(z0 + 1, z1); if (free(x, z)) v.set(x, 1, z, r.pick("cobblestone_slab", "light_gray_carpet", "cobweb", "white_carpet", "gravel", "stone_button[face=floor]", "gray_carpet")); }
    }

    /** Estanterías bajas a lo largo del local, con cortes para pasar. */
    private void racks(int x0, int z0, int x1, int z1, int step, String loot, String... stock) {
        for (int x = x0 + 2; x <= x1 - 2; x += step) for (int z = z0; z <= z1 - 1; z++) {
            if ((z - z0) % 8 > 5 || !free(x, z)) continue;
            if (r.chance(.09)) { m.loot(x, 1, z, loot, r.pick(E, W)); continue; }
            v.set(x, 1, z, r.pick(stock));
            if (r.chance(.6)) v.set(x, 2, z, r.pick(stock));
        }
    }

    /** n barriles y algo de género contra las paredes laterales y la del fondo. */
    private void wall(int x0, int z0, int x1, int z1, String loot, int n, String... stock) {
        for (int k = 0, q = 0; k < 40 && q < n + 5; k++) {
            int s = r.i(3), x = s == 0 ? x0 : s == 1 ? x1 : r.i(x0 + 1, x1 - 1), z = s == 2 ? z1 : r.i(z0, z1);
            Direction f = s == 0 ? E : s == 1 ? W : N;
            if (!free(x, z) || v.empty(x - f.getStepX(), 1, z - f.getStepZ()) && v.in(x - f.getStepX(), 1, z - f.getStepZ()) || door(x, z)) continue;
            if (q++ < n) m.loot(x, 1, z, loot, f); else { String b = r.pick(stock); v.set(x, 1, z, B.f(b, f)); if (r.chance(.5)) v.set(x, 2, z, B.f(b, f)); }
        }
    }

    /** ¿Hay un vano a menos de dos bloques? */
    private boolean door(int x, int z) {
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
            int p = x + a, q = z + b;
            if ((p == 0 || q == 0 || p == v.sx - 1 || q == v.sz - 1 || p < 0 || q < 0) && v.empty(p, 1, q)) return true;
        }
        return false;
    }

    /** Caja: mostrador de tres con timbre. */
    private void till(int x, int z) {
        for (int a = 0; a < 3; a++) if (free(x + a, z) && !door(x + a, z)) v.set(x + a, 1, z, "smooth_stone");
        if (!v.empty(x + 1, 1, z)) v.set(x + 1, 2, z, "another_furniture:service_bell|heavy_weighted_pressure_plate");
    }

    /** Oso de peluche gigante. */
    private void bear(int x, int z) {
        if (!free(x, z) || !free(x + 1, z) || door(x, z) || door(x + 1, z)) return;
        v.fill(x, 1, z, x + 1, 2, z, "brown_wool"); v.set(x, 3, z, "brown_wool"); v.set(x + 1, 3, z, "brown_wool");
    }
}
