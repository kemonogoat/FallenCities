package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/**
 * Edificios de un pueblo minero abandonado. Con clima seco van al estilo del viejo oeste (fachadas falsas, porches de tablas,
 * depósito de agua); con frío son cabañas de troncos; el resto, de piedra y madera. Todos miran al norte y su capa g es el suelo.
 */
public final class MineTown {
    private static final Direction UP = Direction.UP, N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;

    private MineTown() {}

    /** Materiales: muro, viga (un tronco, sin eje), suelo, cimientos, madera de puertas y muebles, y tejado; paint: tablas de la fachada falsa del oeste, o null. */
    private record Look(String wall, String log, String floor, String base, String wood, String roof, String paint, boolean western, boolean cabin) {}

    /** Con qué se pintó (o no) la fachada de cada casa del oeste. */
    private static final String[] PAINT = {"birch_planks*5,stripped_birch_wood*2,oak_planks", "mangrove_planks*5,stripped_mangrove_wood,spruce_planks", "oak_planks*4,stripped_oak_wood,spruce_planks",
            "bamboo_planks*4,oak_planks*2,birch_planks", "spruce_planks*4,stripped_spruce_wood*2,oak_planks", "stripped_dark_oak_wood*3,dark_oak_planks*2,spruce_planks", "acacia_planks*3,stripped_acacia_wood*2,oak_planks"};

    private static Look look(Theme t, boolean gold, boolean red, Rand r) {
        return switch (t) {
            case DRY -> new Look(r.pick("spruce_planks*5,dark_oak_planks", "spruce_planks*4,stripped_spruce_wood", "oak_planks*3,spruce_planks*2", "dark_oak_planks*3,spruce_planks"),
                    r.pick("stripped_dark_oak_log", "stripped_spruce_log"), "spruce_planks*5,dark_oak_planks",
                    red ? "red_sandstone*3,cut_red_sandstone" : gold ? "sandstone*3,cut_sandstone" : "cobblestone*2,packed_mud,sandstone", "spruce", r.pick("dark_oak", "spruce"), r.pick(PAINT), true, false);
            case COLD -> new Look("spruce_log", "spruce_log", "spruce_planks", "cobblestone*3,stone_bricks,andesite", "spruce", r.pick("dark_oak", "dark_oak", "spruce", "cobbled_deepslate"), null, false, true);
            case LUSH -> new Look("mangrove_planks*3,jungle_planks", "stripped_jungle_log", "jungle_planks", "mossy_cobblestone*3,cobblestone", "jungle", r.pick("mangrove", "jungle", "dark_oak"), null, false, false);
            default -> new Look(r.pick("oak_planks*5,spruce_planks", "spruce_planks*4,oak_planks", "stripped_oak_wood*3,oak_planks*2"), r.pick("stripped_spruce_log", "dark_oak_log"), "spruce_planks", "cobblestone*3,stone_bricks,mossy_cobblestone", "oak", r.pick("spruce", "spruce", "dark_oak", "stone_brick"), null, false, false);
        };
    }

    /** type como en plan/Mineshafts; w = ancho de la fachada, d = fondo. */
    public static Vox make(String type, int w, int d, Theme t, boolean gold, boolean red, long seed) {
        Rand r = new Rand(seed);
        Look k = look(t, gold, red, r);
        // la taberna, siempre con la fachada más vistosa
        if (k.western && type.equals("saloon")) k = new Look(k.wall, k.log, k.floor, k.base, k.wood, k.roof, PAINT[r.i(4)], true, false);
        Vox v = switch (type) {
            case "saloon" -> saloon(r, w, d, k);
            case "store" -> store(r, w, d, k, gold);
            case "house" -> house(r, w, d, k);
            case "office" -> office(r, w, d, k, gold);
            case "bank" -> k.western ? bank(r, w, d, k, gold) : barracks(r, w, d, k);
            case "sheriff" -> k.western ? sheriff(r, w, d, k) : smithy(r, w, d, k);
            case "church" -> church(r, w, d, k);
            case "tower" -> t == Theme.DRY ? tank(r, w, d, k) : t == Theme.COLD ? woodshed(r, w, d, k) : well(r, w, d, k);
            case "stable" -> stable(r, w, d, k);
            case "headframe" -> headframe(r, w, d, k, gold);
            case "portal" -> portal(r, w, d, k);
            default -> graves(r, w, d, k);
        };
        if (type.equals("graves")) { Finish.connect(v); return v; }
        boolean house = type.equals("saloon") || type.equals("store") || type.equals("house") || type.equals("office") || type.equals("bank") || type.equals("sheriff") || type.equals("church");
        double decay = .2 * FCConfig.RUIN.get();
        Finish.last(v, r, decay, t, house, .45 + decay * .4, (house ? .5 : .35) * FCConfig.GREEN.get());
        return v;
    }

    private static Arch arch(Vox v, Rand r, Look k) {
        Arch a = new Arch(v, r);
        a.style(new Arch.Pal(k.wall, k.log, "glass_pane", k.floor, "stripped_spruce_wood", "spruce_slab"), Arch.F_BRICK[1]);
        a.rooms.wood = k.wood;
        a.rooms.mess = .45;
        return a;
    }

    /** Planta: cimientos, suelo, muros con postes en las esquinas y el interior vacío. Los troncos de las cabañas van tumbados. */
    private static void box(Arch a, Look k, int x0, int z0, int x1, int z1, int y, int h, boolean ground) {
        Vox v = a.v;
        if (ground) v.fill(x0, 0, z0, x1, y - 1, z1, B.mix(k.base), a.seed);
        v.fill(x0, y, z0, x1, y, z1, a.floor, a.seed);
        a.air(x0 + 1, y + 1, z0 + 1, x1 - 1, y + h - 1, z1 - 1);
        if (k.cabin) {
            for (int q = y + 1; q < y + h; q++) {
                for (int x = x0; x <= x1; x++) { v.set(x, q, z0, "spruce_log[axis=x]"); v.set(x, q, z1, "spruce_log[axis=x]"); }
                for (int z = z0 + 1; z < z1; z++) { v.set(x0, q, z, "spruce_log[axis=z]"); v.set(x1, q, z, "spruce_log[axis=z]"); }
            }
        } else v.walls(x0, y + 1, z0, x1, y + h - 1, z1, a.wall, a.seed);
        if (k.paint != null) v.fill(x0, y + 1, z0, x1, y + h - 1, z0, B.mix(k.paint), a.seed);
        // fuera del oeste, las casas de tablas llevan un zócalo de piedra
        else if (!k.cabin && ground) v.walls(x0, y + 1, z0, x1, y + 1, z1, B.mix(k.base), a.seed);
        v.walls(x0, y, z0, x1, y, z1, B.mix(k.base), a.seed);
        for (int x : new int[]{x0, x1}) for (int z : new int[]{z0, z1}) v.fill(x, y + 1, z, x, y + h - 1, z, B.mix(k.log), a.seed);
    }

    /** Ventana de 1x2 con contraventanas; algunas rotas o tapiadas. */
    private static void window(Arch a, Look k, int x, int y, int z, Direction f) {
        Vox v = a.v;
        Direction s = f.getClockWise();
        double q = a.r.d();
        for (int h = 2; h <= 3; h++) v.set(x, y + h, z, q < .18 ? B.AIR : q < .3 ? B.s(k.wood + "_planks") : B.s("glass_pane"));
        for (int o : new int[]{-1, 1}) {
            int ox = x + f.getStepX() + s.getStepX() * o, oz = z + f.getStepZ() + s.getStepZ() * o;
            if (v.empty(ox, y + 2, oz) && a.r.chance(.55)) for (int h = 2; h <= 3; h++) v.set(ox, y + h, oz, B.f(k.wood + "_trapdoor[open=true]", f));
        }
    }

    /** Porche de tablas delante de la fachada z0, con postes, barandilla y tejadillo. */
    private static void porch(Arch a, Look k, int x0, int x1, int z0, int y, int door0, int door1, boolean balcony) {
        Vox v = a.v;
        v.fill(x0, 0, z0 - 2, x1, y - 1, z0 - 1, B.mix(k.base), a.seed);
        v.fill(x0, y, z0 - 2, x1, y, z0 - 1, a.floor, a.seed);
        a.air(x0, y + 1, z0 - 2, x1, y + 3, z0 - 1);
        for (int x = x0; x <= x1; x++) {
            boolean post = x == x0 || x == x1 || x == door0 - 1 || x == door1 + 1;
            if (post) v.fill(x, y + 1, z0 - 2, x, y + 3, z0 - 2, k.wood + "_fence");
            else if ((x < door0 - 1 || x > door1 + 1) && a.r.chance(.8)) v.set(x, y + 1, z0 - 2, k.wood + "_fence");
        }
        if (balcony) {
            v.fill(x0, y + 4, z0 - 2, x1, y + 4, z0 - 1, a.floor, a.seed);
            for (int x = x0; x <= x1; x++) { if (a.r.chance(.92)) v.set(x, y + 5, z0 - 2, k.wood + "_fence"); }
            for (int x : new int[]{x0, x1}) v.set(x, y + 5, z0 - 1, k.wood + "_fence");
            return;
        }
        for (int x = x0 - 1; x <= x1 + 1; x++) { if (a.r.chance(.93)) v.set(x, y + 4, z0 - 2, k.roof + "_slab"); v.set(x, y + 4, z0 - 1, k.roof + "_slab[type=top]"); }
    }

    /**
     * Fachada falsa del oeste: la pared de delante sube tall bloques por encima de y, tapando el tejado. style: 0 escalonada,
     * 1 recta, 2 con el centro alzado, 3 en pico. Lleva cornisa y una tabla oscura para el rótulo.
     */
    private static void front(Arch a, Look k, int x0, int x1, int z, int y, int tall, int style) {
        Vox v = a.v;
        int half = (x1 - x0) / 2;
        B.Mix paint = B.mix(k.paint);
        for (int x = x0; x <= x1; x++) {
            int e = Math.min(x - x0, x1 - x); // de la esquina hacia dentro
            int top = switch (style) { case 0 -> tall - (e < 2 ? 2 : e < 4 && half > 4 ? 1 : 0); case 1 -> tall; case 2 -> tall - (e < half - half / 2 ? 1 : 0); default -> Math.min(tall + 1, tall - 2 + e * 3 / Math.max(1, half) + (e > half - 2 ? 1 : 0)); };
            v.fill(x, y, z, x, y + top - 1, z, paint, a.seed);
            v.set(x, y + top, z, k.roof + "_slab");
            if (style == 1 && a.r.chance(.94)) v.set(x, y + top, z - 1, k.roof + "_slab");
        }
        for (int x : new int[]{x0, x1}) v.fill(x, y, z, x, y + tall - 3, z, B.mix(k.log), a.seed);
        // la tabla del rótulo
        for (int x = x0 + 2; x <= x1 - 2; x++) v.set(x, y + 1, z, k.roof.equals("dark_oak") ? "stripped_spruce_wood" : "dark_oak_planks");
    }

    /** Cartel en la fachada, mirando a la calle. */
    private static void sign(Arch a, int x, int y, int z, String... lines) {
        a.v.set(x, y, z, B.AIR);
        a.sign(x, y, z, N, "white", false, lines);
    }

    /** Tejado: en el oeste, bajo y cayendo hacia atrás, tras la fachada falsa; en los demás, a dos aguas (along: con la cumbrera a lo largo de la calle). */
    private static void roof(Arch a, Look k, Rand r, int x0, int z0, int x1, int z1, int y, boolean along, int tall) {
        if (!k.western) { Homes.gable(a, r, x0, z0, x1, z1, y, k.roof, along); return; }
        Vox v = a.v;
        a.slab(x0, z0, x1, z1, y);
        for (int z = z0 + 1; z <= z1 + 1; z++) {
            int h = 1 + (z1 + 1 - z) / 2; // en medios bloques, sobre la cara de arriba de y
            for (int x = x0 - 1; x <= x1 + 1; x++) {
                boolean wall = x == x0 || x == x1 || z == z1;
                if (wall && z <= z1) for (int q = 0; q < h / 2; q++) v.set(x, y + 1 + q, z, a.wall.at(a.seed, x, q, z));
                if (r.chance(.97)) v.set(x, y + 1 + (h - 1) / 2, z, k.roof + ((h & 1) == 1 ? "_slab" : "_slab[type=top]"));
            }
        }
        front(a, k, x0, x1, z0, y, tall, r.i(4));
    }

    /** Dos plantas: barra, mesas y piano abajo; habitaciones arriba. */
    private static Vox saloon(Rand r, int w, int d, Look k) {
        int g = 1, H = 4, x0 = 1, x1 = w - 2, z0 = 3, z1 = d - 2, m = w / 2;
        Vox v = new Vox(w, g + 2 * H + 10, d, g);
        Arch a = arch(v, r, k);
        box(a, k, x0, z0, x1, z1, g, H, true);
        box(a, k, x0, z0, x1, z1, g + H, H, false);
        for (int f = 0; f < 2; f++) {
            int y = g + f * H;
            for (int x : f == 0 ? new int[]{x0 + 2, x1 - 2} : new int[]{x0 + 2, m - 1, m + 1, x1 - 2}) window(a, k, x, y, z0, N);
            window(a, k, x0, y, z0 + 4, W); window(a, k, x1, y, z0 + 4, E);
            window(a, k, x0 + 3, y, z1, S); window(a, k, x1 - 3, y, z1, S);
        }
        porch(a, k, x0, x1, z0, g, m - 1, m, k.western);
        // puertas batientes: dos cancelas entreabiertas
        a.air(m - 1, g + 1, z0, m, g + 2, z0);
        v.set(m - 1, g + 1, z0, k.wood + "_fence_gate[facing=north,open=true]");
        if (r.chance(.7)) v.set(m, g + 1, z0, k.wood + "_fence_gate[facing=north,open=true]");
        a.rooms.keepOpen(m, z0 + 1); a.rooms.keepOpen(m - 1, z0 + 1);
        a.stairs(x1 - 2, z0 + 1, g, H);
        // barra a la izquierda, con la estantería detrás
        for (int z = z0 + 2; z <= z1 - 2; z++) v.set(x0 + 3, g + 1, z, z == z0 + 2 ? "barrel[facing=up]" : k.wood + "_slab[type=top]");
        for (int z = z0 + 1; z <= z1 - 1; z++) {
            if (r.chance(.35)) a.rooms.loot(x0 + 1, g + 1, z, r.chance(.65) ? "mineshaft_town" : "food", E); else v.set(x0 + 1, g + 1, z, k.wood + "_planks");
            v.set(x0 + 1, g + 2, z, r.pick("air", "air", "brewing_stand", "potted_dead_bush", "candle", "flower_pot"));
            v.set(x0 + 1, g + 3, z, k.wood + "_slab[type=top]");
        }
        for (int z = z0 + 3; z <= z1 - 2; z += 2) if (r.chance(.75)) a.rooms.chair(x0 + 4, g + 1, z, W);
        // mesas
        for (int[] q : new int[][]{{m, z0 + 3}, {m + 3, z1 - 2}, {m, z1 - 2}}) {
            if (q[0] >= x1 - 2 && q[1] <= z0 + 4) continue;
            a.rooms.table(q[0], g + 1, q[1]);
            if (r.chance(.75)) a.rooms.chair(q[0] - 1, g + 1, q[1], E);
            if (r.chance(.75)) a.rooms.chair(q[0] + 1, g + 1, q[1], W);
            if (r.chance(.6)) v.set(q[0], g + 2, q[1], r.pick("candle", "white_candle[candles=2]", "flower_pot", "skeleton_skull"));
        }
        // el piano
        v.set(x1 - 1, g + 1, z1 - 2, "dark_oak_stairs[facing=east,half=top]");
        v.set(x1 - 1, g + 1, z1 - 1, "note_block");
        v.set(x1 - 1, g + 2, z1 - 2, "dark_oak_pressure_plate");
        a.rooms.chair(x1 - 2, g + 1, z1 - 2, E);
        v.set(m, g + H - 1, (z0 + z1) / 2, "lantern[hanging=true]");
        // arriba, pasillo y habitaciones
        int up = g + H, wz = z0 + 4;
        v.fill(x0 + 1, up + 1, wz, x1 - 3, up + H - 1, wz, a.inner, a.seed);
        for (int x = x0 + 4; x < x1 - 3; x += 3) v.fill(x, up + 1, wz + 1, x, up + H - 1, z1 - 1, a.inner, a.seed);
        for (int x : new int[]{x0 + 1, x0 + 5, x0 + 8}) {
            a.innerDoor(x + 1, up + 1, wz, S);
            a.rooms.bed(x, up + 1, z1 - 1, S);
            if (r.chance(.5)) a.rooms.loot(x + 1, up + 1, z1 - 1, r.chance(.5) ? "mineshaft_town" : "home");
        }
        roof(a, k, r, x0, z0, x1, z1, g + 2 * H, true, 5);
        if (k.western) { v.door(m, up + 1, z0, k.wood + "_door", N, true, false); a.rooms.keepOpen(m, z0 + 1); }
        sign(a, m, g + 2 * H + (k.western ? 1 : -1), z0 - 1, "", k.western ? "SALOON" : k.cabin ? "POSADA" : "TABERNA", "", "");
        if (r.chance(.45)) a.rooms.spawner(x0 + 2, up + 1, z0 + 2, Mobs.Kind.WALKERS);
        if (r.chance(.6)) a.graffiti(m + 2, g + 2, z0 - 1, N);
        return v;
    }

    /** Almacén: mostrador, estantes y trastienda. */
    private static Vox store(Rand r, int w, int d, Look k, boolean gold) {
        int g = 1, H = 5, x0 = 1, x1 = w - 2, z0 = 3, z1 = d - 2, m = w / 2;
        Vox v = new Vox(w, g + H + 10, d, g);
        Arch a = arch(v, r, k);
        box(a, k, x0, z0, x1, z1, g, H, true);
        for (int x : new int[]{x0 + 2, x1 - 2}) { window(a, k, x, g, z0, N); window(a, k, x, g, z1, S); }
        porch(a, k, x0, x1, z0, g, m, m, false);
        v.door(m, g + 1, z0, k.wood + "_door", N, true, false);
        a.rooms.keepOpen(m, z0 + 1);
        for (int x = x0 + 1; x <= m + 1; x++) v.set(x, g + 1, z0 + 3, k.wood + "_slab[type=top]");
        // estantes
        for (int z = z0 + 4; z <= z1 - 1; z++) for (int x : new int[]{x0 + 1, x1 - 1}) {
            if (r.chance(.3)) a.rooms.loot(x, g + 1, z, r.pick("mineshaft_town", "mineshaft_town", "tools", "food"), x == x0 + 1 ? E : W);
            else if (r.chance(.6)) v.set(x, g + 1, z, r.pick("composter", "hay_block", k.wood + "_planks", "barrel"));
            v.set(x, g + 2, z, k.wood + "_slab[type=top]");
            if (r.chance(.4)) v.set(x, g + 3, z, r.pick("flower_pot", "candle", "chain", "anvil", "lantern"));
        }
        for (int x = x0 + 4; x <= x1 - 4; x += 3) for (int z = z1 - 3; z <= z1 - 2; z++) { v.set(x, g + 1, z, r.pick("barrel", "composter", "hay_block")); if (r.chance(.4)) v.set(x, g + 2, z, r.pick("barrel", "hay_block")); }
        a.rooms.loot(x1 - 1, g + 1, z0 + 1, "mineshaft_town", W);
        v.set(m, g + H - 1, z0 + 4, "lantern[hanging=true]");
        roof(a, k, r, x0, z0, x1, z1, g + H, r.chance(.5), 4);
        sign(a, m, g + H + (k.western ? 1 : -1), z0 - 1, "", "ALMACEN", gold ? "picos y bateas" : "de la mina", "");
        // cajas en el porche
        for (int x : new int[]{x0 + 1, x1 - 1}) { v.set(x, g + 1, z0 - 1, r.pick("barrel", "composter", "hay_block")); if (r.chance(.4)) v.set(x, g + 2, z0 - 1, "barrel[facing=east]"); }
        return v;
    }

    /** Casita de una sala con porche y chimenea. */
    private static Vox house(Rand r, int w, int d, Look k) {
        int g = 1, H = 4, x0 = 1, x1 = w - 2, z0 = 3, z1 = d - 2, m = w / 2;
        Vox v = new Vox(w, g + H + 10, d, g);
        Arch a = arch(v, r, k);
        box(a, k, x0, z0, x1, z1, g, H, true);
        window(a, k, x0 + 1, g, z0, N); window(a, k, x0, g, z0 + 2, W); window(a, k, x1, g, z0 + 2, E); window(a, k, m, g, z1, S);
        porch(a, k, x0, x1, z0, g, m + 1, m + 1, false);
        v.door(m + 1, g + 1, z0, k.wood + "_door", N, r.chance(.6), false);
        a.rooms.keepOpen(m + 1, z0 + 1);
        a.rooms.bed(x0 + 1, g + 1, z1 - 1, S);
        a.rooms.loot(x0 + 2, g + 1, z1 - 1, r.chance(.5) ? "mineshaft_town" : "home", N);
        v.set(x1 - 1, g + 1, z1 - 1, "furnace[facing=north]");
        if (r.chance(.6)) v.set(x1 - 2, g + 1, z1 - 1, "crafting_table");
        a.rooms.table(x1 - 1, g + 1, z0 + 2); a.rooms.chair(x1 - 2, g + 1, z0 + 2, E);
        if (r.chance(.5)) v.set(x1 - 1, g + 2, z0 + 2, r.pick("candle", "flower_pot", "potted_dead_bush"));
        v.set(x0 + 1, g + H - 1, z0 + 1, "cobweb");
        roof(a, k, r, x0, z0, x1, z1, g + H, r.chance(.4), 3);
        // chimenea
        int up = g + H + (k.western ? 3 : 5);
        v.fill(x1 + 1, 0, z1 - 2, x1 + 1, up, z1 - 2, B.mix(k.base), a.seed);
        v.set(x1 + 1, up + 1, z1 - 2, k.western ? "red_sandstone_wall" : "cobblestone_wall");
        if (r.chance(.4)) a.rooms.spawner(x0 + 2, g + 1, z0 + 2, Mobs.Kind.WALKERS);
        if (r.chance(.3)) a.rooms.chair(x0 + 1, g + 1, z0 - 1, N);
        return v;
    }

    /** Oficina de la mina: en el oeste, donde se pesaba el oro. Caja fuerte al fondo. */
    private static Vox office(Rand r, int w, int d, Look k, boolean gold) {
        int g = 1, H = 4, x0 = 1, x1 = w - 2, z0 = 3, z1 = d - 2, m = w / 2;
        Vox v = new Vox(w, g + H + 10, d, g);
        Arch a = arch(v, r, k);
        box(a, k, x0, z0, x1, z1, g, H, true);
        window(a, k, x0 + 1, g, z0, N); window(a, k, x1 - 1, g, z0, N);
        porch(a, k, x0, x1, z0, g, m, m, false);
        v.door(m, g + 1, z0, k.wood + "_door", N, r.chance(.5), false);
        a.rooms.keepOpen(m, z0 + 1);
        // reja del despacho, con la puerta arrancada
        for (int x = x0 + 1; x < x1; x++) if (x != m) v.fill(x, g + 1, z1 - 2, x, g + 3, z1 - 2, "iron_bars");
        v.set(x0 + 1, g + 1, z0 + 1, "cartography_table"); v.set(x0 + 1, g + 1, z0 + 2, "lectern[facing=east]");
        v.set(x1 - 1, g + 1, z0 + 1, "grindstone[face=floor]");
        a.rooms.table(x1 - 1, g + 1, z0 + 2); v.set(x1 - 1, g + 2, z0 + 2, gold ? "heavy_weighted_pressure_plate" : "candle");
        v.set(x0 + 1, g + 1, z1 - 1, "iron_block");
        a.rooms.loot(x0 + 2, g + 1, z1 - 1, gold ? "mineshaft_gold" : "mineshaft_town", N);
        a.rooms.loot(x1 - 1, g + 1, z1 - 1, "mineshaft_town", N);
        v.set(m, g + H - 1, z0 + 2, "lantern[hanging=true]");
        roof(a, k, r, x0, z0, x1, z1, g + H, r.chance(.3), 4);
        sign(a, m, g + H + (k.western ? 1 : -1), z0 - 1, gold ? "ENSAYOS" : "OFICINA", gold ? "DE ORO" : "DE LA MINA", "", "");
        return v;
    }

    /** Banco del oeste: fachada de piedra con pilastras, ventanilla con reja y la cámara del oro al fondo, reventada. */
    private static Vox bank(Rand r, int w, int d, Look k, boolean gold) {
        int g = 1, H = 5, x0 = 1, x1 = w - 2, z0 = 2, z1 = d - 2, m = w / 2;
        Vox v = new Vox(w, g + H + 10, d, g);
        Look s = new Look(k.wall, k.log, "polished_andesite*3,andesite", k.base, k.wood, k.roof, k.base.contains("red") ? "cut_red_sandstone*4,smooth_red_sandstone" : "cut_sandstone*4,smooth_sandstone", true, false);
        Arch a = arch(v, r, s);
        box(a, s, x0, z0, x1, z1, g, H, true);
        String stone = k.base.contains("red") ? "red_sandstone" : "sandstone";
        for (int x : new int[]{x0, m - 2, m + 2, x1}) { v.fill(x, g + 1, z0 - 1, x, g + H - 1, z0 - 1, stone + "_wall"); v.set(x, g, z0 - 1, "smooth_" + stone); v.set(x, g + H, z0 - 1, "chiseled_" + stone); }
        for (int x = x0; x <= x1; x++) { if (v.empty(x, g + H, z0 - 1)) v.set(x, g + H, z0 - 1, "smooth_" + stone + "_slab[type=top]"); if (v.empty(x, g, z0 - 1)) v.set(x, g, z0 - 1, "smooth_" + stone); }
        for (int x : new int[]{x0 + 1, x0 + 2, x1 - 2, x1 - 1}) for (int y = 2; y <= 3; y++) v.set(x, g + y, z0, r.chance(.85) ? "iron_bars" : "air");
        v.door(m, g + 1, z0, k.wood + "_door", N, true, false);
        a.rooms.keepOpen(m, z0 + 1);
        // mostrador con reja; se pasa por un extremo
        for (int x = x0 + 1; x < x1 - 1; x++) { v.set(x, g + 1, z0 + 3, "stripped_dark_oak_wood"); v.set(x, g + 2, z0 + 3, x == m ? "air" : "iron_bars"); }
        v.set(x0 + 1, g + 1, z0 + 1, "lectern[facing=east]"); a.rooms.chair(x1 - 1, g + 1, z0 + 1, W);
        v.set(m - 1, g + 1, z0 + 4, "cartography_table"); v.set(m, g + 1, z0 + 5, "cobweb");
        // la cámara: hierro y pizarra, con un boquete en la puerta
        v.fill(x0 + 1, g + 1, z1 - 3, x1 - 1, g + H - 1, z1 - 3, B.mix("polished_deepslate*4,deepslate_bricks"), a.seed);
        for (int y = 1; y <= 2; y++) for (int x = m; x <= m + 1; x++) v.set(x, g + y, z1 - 3, "air");
        v.set(m - 1, g + 2, z1 - 4, "iron_trapdoor[facing=north,open=true]"); v.set(m + 2, g + 1, z1 - 4, "cobbled_deepslate_slab");
        for (int x = x0 + 1; x < x1; x++) if (x < m || x > m + 1) v.set(x, g + 1, z1 - 1, r.chance(.3) ? "iron_block" : "polished_deepslate");
        a.rooms.loot(x0 + 1, g + 1, z1 - 2, gold ? "mineshaft_gold" : "bank", E);
        a.rooms.loot(x1 - 1, g + 1, z1 - 2, gold ? "mineshaft_gold" : "bank", W);
        v.set(x0 + 1, g + 2, z1 - 1, gold ? "raw_gold_block" : "iron_bars");
        v.set(m, g + H - 1, z0 + 1, "lantern[hanging=true]");
        roof(a, s, r, x0, z0, x1, z1, g + H, true, 4);
        v.set(m, g + H + 1, z0 - 1, B.AIR);
        sign(a, m, g + H + 1, z0 - 1, "", "BANCO", "DE LOS MINEROS", "");
        if (r.chance(.5)) a.rooms.spawner(x1 - 1, g + 1, z0 + 4, Mobs.Kind.WALKERS);
        return v;
    }

    /** Oficina del sheriff: mesa, armero y dos calabozos. */
    private static Vox sheriff(Rand r, int w, int d, Look k) {
        int g = 1, H = 4, x0 = 1, x1 = w - 2, z0 = 3, z1 = d - 2, m = w / 2;
        Vox v = new Vox(w, g + H + 10, d, g);
        Arch a = arch(v, r, k);
        box(a, k, x0, z0, x1, z1, g, H, true);
        window(a, k, x0 + 1, g, z0, N); window(a, k, x1 - 1, g, z0, N);
        porch(a, k, x0, x1, z0, g, m, m, false);
        v.door(m, g + 1, z0, k.wood + "_door", N, r.chance(.6), false);
        a.rooms.keepOpen(m, z0 + 1);
        // calabozos, con la puerta de uno abierta
        for (int x = x0 + 1; x < x1; x++) v.fill(x, g + 1, z1 - 3, x, g + H - 1, z1 - 3, "iron_bars");
        v.fill(m, g + 1, z1 - 2, m, g + H - 1, z1 - 1, "iron_bars");
        for (int y = 1; y <= 2; y++) v.set(x0 + 2, g + y, z1 - 3, "air");
        v.door(x1 - 2, g + 1, z1 - 3, "iron_door", N, false, false);
        for (int x : new int[]{x0 + 1, x1 - 1}) { v.set(x, g + 1, z1 - 1, "spruce_slab"); v.set(x, g + 2, z1, "iron_bars"); }
        v.set(x1 - 1, g + 1, z1 - 2, "skeleton_skull"); v.set(x0 + 1, g + 1, z1 - 2, "cobweb");
        a.rooms.table(x0 + 1, g + 1, z0 + 2); v.set(x0 + 1, g + 2, z0 + 2, "candle"); a.rooms.chair(x0 + 1, g + 1, z0 + 3, N);
        a.rooms.loot(x1 - 1, g + 1, z0 + 1, r.chance(.6) ? "police" : "mineshaft_town", W);
        v.set(x1 - 1, g + 2, z0 + 1, k.wood + "_slab[type=top]");
        v.set(m, g + H - 1, z0 + 2, "lantern[hanging=true]");
        roof(a, k, r, x0, z0, x1, z1, g + H, true, 4);
        sign(a, m, g + H + 1, z0 - 1, "", "SHERIFF", "", "");
        a.v.set(x1 - 1, g + 2, z0 - 1, B.AIR);
        a.sign(x1 - 1, g + 2, z0 - 1, N, "black", false, "SE BUSCA", "vivo o muerto", "500 pepitas", "de oro");
        if (r.chance(.4)) a.rooms.chair(x0 + 1, g + 1, z0 - 1, N);
        return v;
    }

    /** Barracón de los mineros: literas a los lados y la estufa al fondo. */
    private static Vox barracks(Rand r, int w, int d, Look k) {
        int g = 1, H = 4, x0 = 1, x1 = w - 2, z0 = 3, z1 = d - 2, m = w / 2;
        Vox v = new Vox(w, g + H + 11, d, g);
        Arch a = arch(v, r, k);
        box(a, k, x0, z0, x1, z1, g, H, true);
        window(a, k, x0 + 2, g, z0, N); window(a, k, x1 - 2, g, z0, N);
        for (int z = z0 + 2; z < z1; z += 3) { window(a, k, x0, g, z, W); window(a, k, x1, g, z, E); }
        porch(a, k, x0, x1, z0, g, m, m, false);
        v.door(m, g + 1, z0, k.wood + "_door", N, r.chance(.6), false);
        a.rooms.keepOpen(m, z0 + 1);
        for (int z = z0 + 2; z < z1; z += 2) {
            a.rooms.bed(x0 + 1, g + 1, z, W); a.rooms.bed(x1 - 1, g + 1, z, E);
            if (z + 1 < z1) for (int x : new int[]{x0 + 1, x1 - 1}) if (r.chance(.4)) a.rooms.loot(x, g + 1, z + 1, r.chance(.6) ? "mineshaft_town" : "home", UP); else if (r.chance(.4)) v.set(x, g + 1, z + 1, k.wood + "_slab[type=top]");
        }
        v.set(m, g + 1, z1 - 1, "furnace[facing=north]"); v.fill(m, g + 2, z1 - 1, m, g + H - 1, z1 - 1, "cobblestone_wall");
        v.set(m, g + H - 1, z0 + 2, "lantern[hanging=true]");
        roof(a, k, r, x0, z0, x1, z1, g + H, true, 0);
        sign(a, m, g + H - 1, z0 - 1, "", "BARRACON", "de mineros", "");
        if (r.chance(.6)) a.rooms.spawner(m, g + 1, z0 + 3, Mobs.Kind.WALKERS);
        return v;
    }

    /** Herrería abierta a la calle: fragua de piedra, yunque y pilón. */
    private static Vox smithy(Rand r, int w, int d, Look k) {
        int g = 1, H = 4, x0 = 1, x1 = w - 2, z0 = 2, z1 = d - 2, m = w / 2;
        Vox v = new Vox(w, g + H + 11, d, g);
        Arch a = arch(v, r, k);
        v.fill(x0, 0, z0, x1, g, z1, B.mix("cobblestone*3,gravel,coarse_dirt"), a.seed);
        v.fill(x0, g + 1, z1, x1, g + H - 1, z1, B.mix(k.base), a.seed);
        for (int x : new int[]{x0, x1}) { v.fill(x, g + 1, z0 + 4, x, g + H - 1, z1, B.mix(k.base), a.seed); v.fill(x, g + 1, z0, x, g + H - 1, z0, B.mix(k.log), a.seed); }
        // la fragua, con su campana y su chimenea
        v.fill(m - 1, g + 1, z1 - 2, m + 1, g + 1, z1 - 1, B.mix("bricks*3,cobblestone"), a.seed);
        v.set(m, g + 1, z1 - 1, "netherrack"); v.set(m, g + 2, z1 - 1, "campfire[lit=false]");
        for (int x : new int[]{m - 1, m + 1}) v.set(x, g + 2, z1 - 1, "brick_wall");
        v.fill(m - 1, g + 3, z1 - 2, m + 1, g + 3, z1 - 1, "brick_slab[type=top]");
        v.set(m - 2, g + 1, z0 + 3, "anvil[facing=east]"); v.set(x1 - 1, g + 1, z1 - 1, "water_cauldron[level=2]"); v.set(x1 - 1, g + 1, z0 + 3, "grindstone[face=floor]");
        v.set(x0 + 1, g + 1, z1 - 1, "smithing_table"); v.set(x0 + 1, g + 1, z1 - 2, "coal_block");
        a.rooms.loot(x1 - 1, g + 1, z1 - 2, "tools", W);
        a.rooms.loot(x0 + 1, g + 1, z0 + 4, "mineshaft_town", E);
        roof(a, k, r, x0, z0, x1, z1, g + H, true, 0);
        v.fill(m, g + H, z1 - 1, m, g + H + 6, z1 - 1, "bricks");
        sign(a, m, g + H, z0 - 1, "", "HERRERIA", "", "");
        return v;
    }

    /** Capilla de una nave con campanario sobre la puerta. */
    private static Vox church(Rand r, int w, int d, Look k) {
        int g = 1, H = 5, x0 = 1, x1 = w - 2, z0 = 2, z1 = d - 2, m = w / 2;
        Look s = k.cabin ? k : new Look(k.western ? "birch_planks*5,stripped_birch_wood*2,oak_planks" : k.wall, k.log, k.floor, k.base, k.wood, k.western ? "spruce" : k.roof, null, false, false);
        Vox v = new Vox(w, g + H + 18, d, g);
        Arch a = arch(v, r, s);
        box(a, s, x0, z0, x1, z1, g, H, true);
        for (int z = z0 + 3; z < z1; z += 3) { window(a, s, x0, g, z, W); window(a, s, x1, g, z, E); }
        roof(a, s, r, x0, z0, x1, z1, g + H, false, 0);
        // campanario
        int top = g + H + 7;
        for (int y = g + H; y <= top; y++) for (int x = m - 1; x <= m + 1; x++) for (int z = z0; z <= z0 + 2; z++) {
            boolean edge = x != m || z != z0 + 1, corner = x != m && z != z0 + 1;
            if (y >= top - 2 && y < top && !corner) v.set(x, y, z, B.AIR);
            else if (edge) v.set(x, y, z, corner ? B.mix(s.log).at(a.seed, x, y, z) : a.wall.at(a.seed, x, y, z));
        }
        v.fill(m - 1, top, z0, m + 1, top, z0 + 2, full(s.roof));
        v.set(m, top - 1, z0 + 1, "bell[attachment=ceiling]"); v.set(m, top - 3, z0 + 1, a.floor.first());
        for (int x = m - 2; x <= m + 2; x++) for (int z = z0 - 1; z <= z0 + 3; z++) { int q = Math.max(Math.abs(x - m), Math.abs(z - z0 - 1)); v.set(x, top + 2 - q, z, q == 0 ? s.roof + "_slab" : q == 2 ? s.roof + "_slab[type=top]" : full(s.roof)); }
        v.fill(m, top + 2, z0 + 1, m, top + 4, z0 + 1, k.wood + "_fence");
        for (int x : new int[]{m - 1, m + 1}) v.set(x, top + 3, z0 + 1, k.wood + "_fence");
        // puerta doble, bancos y altar
        a.air(m, g + 1, z0, m, g + 2, z0);
        v.door(m, g + 1, z0, k.wood + "_door", N, true, false);
        v.set(m, g, z0 - 1, "cobblestone"); v.set(m - 1, g, z0 - 1, "cobblestone"); v.set(m + 1, g, z0 - 1, "cobblestone");
        a.rooms.keepOpen(m, z0 + 1);
        for (int z = z0 + 3; z <= z1 - 4; z += 2) for (int x = x0 + 1; x < x1; x++) if (x != m && r.chance(.85)) v.set(x, g + 1, z, B.f(k.wood + "_stairs", S));
        v.fill(x0 + 1, g + 1, z1 - 2, x1 - 1, g + 1, z1 - 1, k.wood + "_slab");
        v.set(m, g + 1, z1 - 2, "stripped_spruce_wood"); v.set(m, g + 2, z1 - 2, "candle[candles=3]");
        v.fill(m, g + 2, z1 - 1, m, g + 4, z1 - 1, k.wood + "_fence"); 
        for (int x : new int[]{m - 1, m + 1}) v.set(x, g + 3, z1 - 1, k.wood + "_fence");
        a.rooms.loot(x0 + 1, g + 1, z1 - 1, "church", N);
        if (r.chance(.5)) a.rooms.spawner(m, g + 1, z1 - 4, Mobs.Kind.WALKERS);
        return v;
    }

    /** Depósito de agua sobre patas. */
    private static Vox tank(Rand r, int w, int d, Look k) {
        int g = 1;
        Vox v = new Vox(w, 16, d, g);
        for (int x : new int[]{1, w - 2}) for (int z : new int[]{1, d - 2}) v.fill(x, 0, z, x, g + 6, z, "stripped_spruce_log");
        for (int y : new int[]{g + 3}) { for (int x = 2; x < w - 2; x++) { v.set(x, y, 1, "spruce_fence"); v.set(x, y, d - 2, "spruce_fence"); } for (int z = 2; z < d - 2; z++) { v.set(1, y, z, "spruce_fence"); v.set(w - 2, y, z, "spruce_fence"); } }
        v.fill(0, g + 7, 0, w - 1, g + 7, d - 1, "spruce_slab[type=top]");
        double cx = (w - 1) / 2.0, cz = (d - 1) / 2.0;
        for (int y = g + 7; y <= g + 11; y++) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            double q = Math.hypot(x - cx, z - cz);
            if (q > 3.1) continue;
            if (q > 2.0) v.set(x, y, z, y == g + 8 || y == g + 11 ? "stripped_dark_oak_wood" : r.chance(.08) ? "air" : "spruce_planks");
            else v.set(x, y, z, y == g + 7 ? "spruce_planks" : "air");
        }
        for (int i = 0; i < 3; i++) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) if (Math.hypot(x - cx, z - cz) <= 3.2 - i * 1.2) v.set(x, g + 12 + i, z, i == 2 ? "spruce_slab" : "dark_oak_slab[type=double]");
        for (int y = 1; y <= g + 6; y++) v.set(w / 2, y, 1, "ladder[facing=north]");
        v.fill(w / 2, 0, 2, w / 2, g + 6, 2, "stripped_spruce_log");
        return v;
    }

    /** Leñera. */
    private static Vox woodshed(Rand r, int w, int d, Look k) {
        int g = 1;
        Vox v = new Vox(w, 10, d, g);
        Arch a = arch(v, r, k);
        v.fill(1, 0, 1, w - 2, g, d - 2, B.mix("coarse_dirt,cobblestone"), a.seed);
        for (int x : new int[]{1, w - 2}) for (int z : new int[]{1, d - 2}) v.fill(x, g + 1, z, x, g + 3, z, "spruce_fence");
        for (int x = 2; x < w - 2; x++) for (int z = 3; z < d - 2; z++) for (int y = 1; y <= 3; y++) if (r.chance(.95 - y * .22)) v.set(x, g + y, z, "spruce_log[axis=z]");
        v.fill(0, g + 4, 0, w - 1, g + 4, d - 1, "dark_oak_slab");
        v.set(2, g + 1, 1, "stripped_spruce_log"); // tajo
        a.rooms.loot(w - 3, g + 1, 2, "tools");
        return v;
    }

    /** Pozo con tejadillo. */
    private static Vox well(Rand r, int w, int d, Look k) {
        int g = 4, m = w / 2;
        Vox v = new Vox(w, 11, d, g);
        B.Mix s = B.mix("cobblestone*3,mossy_cobblestone*2,stone_bricks");
        v.fill(m - 1, 0, m - 1, m + 1, g, m + 1, s, r.next());
        v.walls(m - 1, g + 1, m - 1, m + 1, g + 1, m + 1, s, 3);
        v.fill(m, 1, m, m, g - 1, m, "water");
        v.fill(m, g, m, m, g + 1, m, "air");
        for (int x : new int[]{m - 1, m + 1}) v.fill(x, g + 2, m, x, g + 3, m, k.wood + "_fence");
        for (int x = m - 2; x <= m + 2; x++) { v.set(x, g + 4, m, full(k.roof)); v.set(x, g + 4, m - 1, k.roof + "_slab"); v.set(x, g + 4, m + 1, k.roof + "_slab"); }
        v.set(m, g + 3, m, "chain");
        return v;
    }

    /** Cuadra abierta, con una carreta de toldo blanco en los pueblos del oeste. */
    private static Vox stable(Rand r, int w, int d, Look k) {
        int g = 1, x1 = w - 1;
        Vox v = new Vox(w, 10, d, g);
        Arch a = arch(v, r, k);
        v.fill(0, 0, 0, x1, g, d - 1, B.mix("coarse_dirt*3,rooted_dirt,packed_mud"), a.seed);
        for (int x : new int[]{0, x1 / 2, x1}) { v.fill(x, g + 1, 2, x, g + 3, 2, k.wood + "_fence"); v.fill(x, g + 1, d - 1, x, g + 3, d - 1, B.mix(k.log), a.seed); }
        v.fill(0, g + 1, d - 1, x1, g + 2, d - 1, a.wall, a.seed);
        for (int x : new int[]{0, x1 / 2, x1}) for (int z = 3; z < d - 1; z++) v.set(x, g + 1, z, k.wood + "_fence");
        for (int x = 0; x <= x1; x++) for (int z = 2; z < d; z++) if (r.chance(.93)) v.set(x, g + 4, z, k.roof + "_slab");
        for (int i = 0; i < 6; i++) { int x = 1 + r.i(w - 2), z = d - 3 + r.i(2); if (x != x1 / 2) v.set(x, g + 1, z, r.chance(.7) ? "hay_block" : "cauldron"); }
        a.rooms.loot(1, g + 1, d - 2, "mineshaft_town", N);
        if (k.western) { // carreta
            for (int x = 3; x <= 5; x++) { v.set(x, g + 1, 0, "spruce_slab[type=top]"); v.set(x, g + 2, 0, x == 4 ? "air" : "white_wool"); v.set(x, g + 3, 0, "white_wool"); }
            for (int x : new int[]{2, 6}) v.set(x, g + 1, 0, "spruce_trapdoor[open=true,facing=" + (x == 2 ? "west" : "east") + "]");
        }
        return v;
    }

    /** Torre de extracción: cuatro patas, la rueda arriba, la jaula colgando y montones de mineral. */
    private static Vox headframe(Rand r, int w, int d, Look k, boolean gold) {
        int g = 1, m = w / 2, mz = d / 2;
        Vox v = new Vox(w, 22, d, g);
        v.fill(1, 0, 1, w - 2, g, d - 2, B.mix("cobblestone*3,andesite,gravel"), r.next());
        legs(v, k, 1, w - 2, 1, d - 2, g + 1);
        // brocal del pozo, cegado con una reja a media altura
        v.walls(m - 1, g + 1, mz - 1, m + 1, g + 1, mz + 1, B.mix(k.base), 5);
        v.set(m, g, mz, "iron_bars"); v.set(m, g + 1, mz, "air");
        v.fill(m, g + 4, mz, m, g + 11, mz, "chain");
        v.walls(m - 1, g + 2, mz - 1, m + 1, g + 2, mz + 1, B.mix("iron_bars"), 1);
        v.set(m, g + 2, mz, "air");
        v.fill(m - 1, g + 3, mz - 1, m + 1, g + 3, mz + 1, "create:metal_scaffolding|iron_trapdoor");
        // montones: escombro y, con suerte, mineral sin refinar
        for (int i = 0; i < 9; i++) {
            int x = r.chance(.5) ? r.i(0, 1) : r.i(w - 2, w - 1), z = r.i(0, d - 1);
            if (v.empty(x, g + 1, z)) v.set(x, g + 1, z, r.pick("gravel", "cobblestone_slab", gold ? "gold_ore" : "iron_ore", gold ? "raw_gold_block" : "raw_iron_block", "coarse_dirt", "gravel", "cobbled_deepslate_slab"));
        }
        v.set(0, g + 1, mz, "barrel[facing=up]");
        Rooms rooms = new Rooms(v, r);
        rooms.loot(w - 1, g + 1, mz, "mineshaft_town", W);
        return v;
    }

    /** El castillete que abraza la trinchera de una mina en llano: patas fuera de la zanja y la rueda encima. */
    private static Vox portal(Rand r, int w, int d, Look k) {
        int g = 1, m = w / 2;
        Vox v = new Vox(w, 22, d, g);
        legs(v, k, 1, w - 2, 1, d - 2, 0);
        v.fill(m, g + 6, d / 2, m, g + 11, d / 2, "chain");
        for (int x = 1; x <= w - 2; x++) v.set(x, g + 5, 1, "stripped_spruce_log[axis=x]");
        v.set(m, g + 5, 0, B.f("spruce_wall_sign", N));
        v.tag(m, g + 5, 0, Arch.signTag("black", false, "", "MINA", "", ""));
        return v;
    }

    /** Patas que se juntan hacia arriba, con cruces, plataforma y rueda. */
    private static void legs(Vox v, Look k, int x0, int x1, int z0, int z1, int from) {
        int H = 12, g = v.g;
        String log = "stripped_spruce_log", dark = "stripped_dark_oak_log";
        for (int y = from; y <= g + H; y++) {
            int in = y > g + 8 ? 2 : y > g + 4 ? 1 : 0;
            for (int x : new int[]{x0 + in, x1 - in}) for (int z : new int[]{z0 + in, z1 - in}) {
                v.set(x, y, z, log);
                if (y == g + 5 || y == g + 9) v.set(x + (x == x0 + in ? -1 : 1), y - 1, z, "spruce_fence");
            }
        }
        for (int y : new int[]{g + 8, g + H}) {
            int in = y == g + H ? 2 : 1;
            for (int x = x0 + in; x <= x1 - in; x++) { v.set(x, y, z0 + in, dark + "[axis=x]"); v.set(x, y, z1 - in, dark + "[axis=x]"); }
            for (int z = z0 + in; z <= z1 - in; z++) { v.set(x0 + in, y, z, dark + "[axis=z]"); v.set(x1 - in, y, z, dark + "[axis=z]"); }
        }
        int mx = (x0 + x1) / 2, mz = (z0 + z1) / 2;
        for (int x = x0 + 2; x <= x1 - 2; x++) v.set(x, g + H, mz, dark + "[axis=x]");
        wheel(v, mx, g + H + 3, mz);
    }

    /** La polea grande de lo alto del castillete: un aro de 5x5 de cara a la calle, con su eje sobre dos puntales. */
    private static void wheel(Vox v, int x, int y, int z) {
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) {
            int q = i * i + j * j;
            if (q == 4 || q == 5) v.set(x + i, y + j, z, "stripped_dark_oak_wood");
            else if (q == 1) v.set(x + i, y + j, z, "iron_bars");
        }
        v.set(x, y, z, "iron_block");
        for (int o : new int[]{-1, 1}) { v.fill(x, y - 2, z + o, x, y - 1, z + o, "dark_oak_fence"); v.set(x, y, z + o, "stripped_dark_oak_log[axis=z]"); }
    }

    private static Vox graves(Rand r, int w, int d, Look k) {
        Vox v = new Vox(w, 5, d, 1);
        for (int x = 0; x < w; x += 2) for (int z = 1; z < d; z += 3) {
            if (r.chance(.2)) continue;
            v.fill(x, 1, z, x, 1, z + 1, "coarse_dirt");
            v.set(x, 2, z - 1, r.pick("cobblestone_wall", "mossy_cobblestone_wall", k.wood + "_fence", k.wood + "_fence"));
            if (r.chance(.25)) v.set(x, 2, z, r.pick("dead_bush", "skeleton_skull"));
        }
        return v;
    }

    /** El bloque entero del material de un tejado. */
    private static String full(String roof) { return roof + (roof.equals("stone_brick") ? "s" : roof.contains("deepslate") ? "" : "_planks"); }
}
