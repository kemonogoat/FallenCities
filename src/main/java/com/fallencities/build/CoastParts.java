package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Piezas sueltas de la ciudad costera: iglesia, lonja, fuente, puestos, almacenes del paseo, sombrillas, casetas, barcas y árboles. El frente mira al norte. */
public final class CoastParts {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    /** Iglesia y lonja: ancho y fondo. */
    public static final int CW = 20, CD = 19, MW = 19, MD = 15;
    private static final B.Mix PLASTER = B.mix("smooth_sandstone*6,sandstone,cut_sandstone,calcite"), STONE = B.mix("stone_bricks*4,cobblestone*2,andesite,mossy_stone_bricks"), TILE = B.mix("brick_stairs*4,granite_stairs"), TILES = B.mix("bricks*4,granite");
    private static final String[] CLOTH = {"red", "blue", "orange", "yellow", "cyan", "light_blue", "lime", "pink"};

    private CoastParts() {}

    /** Muestrario de las piezas. */
    public static Vox make(long seed, Theme th) {
        Vox o = new Vox(70, 48, 44, 1);
        o.fill(0, 0, 0, 69, 1, 43, "stone_bricks");
        Rand r = new Rand(seed);
        o.paste(church(r.next(), th), 2, 1, 22); o.paste(market(r.next(), th), 26, 1, 24); o.paste(fountain(r.next(), th), 50, 1, 26);
        for (int k = 0; k < 3; k++) { o.paste(stall(r.next()), 48 + k * 7, 1, 38); o.paste(hut(r.next(), th), 2 + k * 5, 1, 12); o.paste(parasol(r.next()), 2 + k * 7, 1, 4); o.paste(boat(r.next(), k > 0), 26 + k * 7, 3, 3); o.paste(tree(r.next(), th), 48 + k * 7, 1, 4); o.paste(vault(r.next()), 48 + k * 7, 1, 15); }
        Finish.connect(o);
        return o;
    }

    /** Iglesia de una nave con la torre del reloj a su izquierda. */
    public static Vox church(long seed, Theme th) {
        Rand r = new Rand(seed);
        Vox v = new Vox(CW, 44, CD, 0);
        Arch a = new Arch(v, r);
        long s = r.next();
        int x0 = 7, x1 = CW - 1, z0 = 1, z1 = CD - 2, m = (x0 + x1) / 2;
        // nave
        v.fill(x0, 0, z0, x1, 0, z1, B.mix("polished_andesite*2,polished_diorite"), s);
        v.walls(x0, 1, z0, x1, 9, z1, PLASTER, s);
        v.walls(x0, 1, z0, x1, 1, z1, STONE, s);
        a.air(x0 + 1, 1, z0 + 1, x1 - 1, 9, z1 - 1);
        for (int k = 0; x0 - 1 + k <= x1 + 1 - k; k++) for (int z = z0 - 1; z <= z1 + 1; z++) {
            int p = x0 - 1 + k, q = x1 + 1 - k, y = 9 + k;
            if (p == q) { v.set(p, y, z, "brick_slab"); v.set(p, y - 1, z, TILES.at(s, p, y, z)); }
            else { v.set(p, y, z, B.set(TILE.at(s, p, y, z), "facing", "east")); v.set(q, y, z, B.set(TILE.at(s, q, y, z), "facing", "west")); }
            for (int x = p + 1; x < q; x++) v.set(x, y, z, z == z0 || z == z1 ? PLASTER.at(s, x, y, z) : z < z0 || z > z1 ? null : B.AIR);
        }
        for (int z = z0 + 3; z < z1 - 1; z += 4) for (int x : new int[]{x0, x1}) if (x == x1 || z > 8) { v.fill(x, 4, z, x, 7, z, r.pick("orange_stained_glass_pane", "red_stained_glass_pane", "light_blue_stained_glass_pane")); }
        // portada con rosetón
        for (int x = m - 2; x <= m + 2; x++) for (int y = 1; y <= 5; y++) v.set(x, y, z0, Math.abs(x - m) == 2 || y == 5 ? B.s("chiseled_stone_bricks") : y == 4 && Math.abs(x - m) == 1 ? B.s("stone_bricks") : B.AIR);
        v.door(m - 1, 1, z0, "dark_oak_door", N, true, false); v.door(m + 1, 1, z0, "dark_oak_door", N, true, true);
        for (int p = -1; p <= 1; p++) for (int q = -1; q <= 1; q++) v.set(m + p, 9 + q, z0, p == 0 && q == 0 ? "yellow_stained_glass" : p == 0 || q == 0 ? "red_stained_glass" : "smooth_quartz");
        // bancos, altar y barriles
        for (int z = z0 + 4; z < z1 - 5; z += 2) for (int x = x0 + 2; x < x1 - 1; x++) if (Math.abs(x - m) > 1 && r.chance(.8)) v.set(x, 1, z, B.f("spruce_stairs", N));
        v.fill(x0 + 1, 1, z1 - 4, x1 - 1, 1, z1 - 1, "polished_andesite"); v.fill(m - 1, 1, z1 - 5, m + 1, 1, z1 - 5, B.f("polished_andesite_stairs", S));
        v.fill(m - 1, 2, z1 - 3, m + 1, 2, z1 - 3, "smooth_quartz"); v.set(m - 1, 3, z1 - 3, "candle[candles=3]"); v.set(m + 1, 3, z1 - 3, "white_candle[candles=2]");
        v.fill(m, 4, z1 - 1, m, 7, z1 - 1, "stripped_dark_oak_log"); v.fill(m - 1, 6, z1 - 1, m + 1, 6, z1 - 1, "stripped_dark_oak_log[axis=x]");
        a.rooms.loot(x0 + 1, 2, z1 - 1, "church", Direction.UP); a.rooms.loot(x1 - 1, 2, z1 - 1, "church", Direction.UP); a.rooms.spawner(x1 - 2, 1, z0 + 2, Mobs.Kind.WALKERS);
        v.fill(m, 12, 8, m, 14, 8, "chain"); v.set(m, 11, 8, "lantern[hanging=true]");
        // torre: 7 x 7, con escalera de mano por dentro, reloj en las cuatro caras y campanas arriba
        int h = 27;
        v.fill(0, 0, 0, 6, 0, 6, STONE, s);
        for (int y = 1; y <= h; y++) v.walls(0, y, 0, 6, y, 6, y < 4 ? STONE : y % 9 == 0 ? B.mix("smooth_quartz") : PLASTER, s);
        a.air(1, 1, 1, 5, h, 5);
        for (int y = 9; y <= h; y += 9) v.fill(1, y, 1, 5, y, 5, "spruce_planks");
        for (int y = 1; y <= h; y++) v.set(5, y, 5, "ladder[facing=west]");
        v.set(6, 1, 4, B.AIR); v.set(6, 2, 4, B.AIR); v.set(7, 1, 4, B.AIR); v.set(7, 2, 4, B.AIR); v.fill(7, 0, 4, 7, 0, 4, "polished_andesite");
        for (int y = 5; y < 20; y += 7) { v.fill(3, y, 0, 3, y + 1, 0, "iron_bars"); v.fill(0, y, 3, 0, y + 1, 3, "iron_bars"); }
        for (int p = -2; p <= 2; p++) for (int q = -2; q <= 2; q++) if (p * p + q * q < 7) {
            String c = p * p + q * q > 3 ? "polished_blackstone" : p == 0 && q >= 0 || q == 0 && p == 1 ? "black_concrete" : "smooth_quartz";
            v.set(3 + p, 22 + q, 0, c); v.set(3 + p, 22 + q, 6, c); v.set(0, 22 + q, 3 + p, c); v.set(6, 22 + q, 3 + p, c);
        }
        a.rooms.loot(1, 10, 1, "lookout"); a.rooms.loot(1, 19, 1, r.pick("church", "tools"));
        for (int x = 0; x <= 6; x++) for (int z = 0; z <= 6; z++) if ((x == 0 || x == 6) && (z == 0 || z == 6)) v.fill(x, h + 1, z, x, h + 4, z, PLASTER, s); else if (x == 0 || x == 6 || z == 0 || z == 6) v.set(x, h + 1, z, "stone_brick_wall");
        v.fill(0, h + 5, 0, 6, h + 5, 6, "smooth_quartz"); v.fill(1, h + 5, 1, 5, h + 5, 5, "spruce_planks");
        v.set(3, h + 4, 3, "bell[attachment=ceiling]"); v.set(1, h + 4, 3, "bell[attachment=ceiling]");
        for (int k = 0; k < 4; k++) for (int x = k; x <= 6 - k; x++) for (int z = k; z <= 6 - k; z++) if (x == k || z == k || x == 6 - k || z == 6 - k) v.set(x, h + 6 + k, z, k == 3 ? B.s("bricks") : B.set(TILE.at(s, x, k, z), "facing", z == k ? "south" : z == 6 - k ? "north" : x == k ? "east" : "west"));
        v.set(3, h + 10, 3, "stone_brick_wall"); v.set(3, h + 11, 3, "lightning_rod");
        if (r.chance(.7)) { Finish.blast(v, r, r.i(x0 + 2, x1 - 1), 14, r.i(7, z1 - 3), r.d(2.5, 4)); Finish.settle(v, r, .7); }
        Finish.last(v, r, .3, th, false, .5, .8);
        return v;
    }

    /** Lonja: nave abierta sobre arcos, con mostradores de piedra, cajas y balanzas. */
    public static Vox market(long seed, Theme th) {
        Rand r = new Rand(seed);
        Vox v = new Vox(MW, 16, MD, 0);
        Rooms m = new Rooms(v, r);
        long s = r.next();
        v.fill(0, 0, 0, MW - 1, 0, MD - 1, B.mix("polished_andesite*3,andesite,stone_bricks"), s);
        for (int x = 0; x < MW; x++) for (int z = 0; z < MD; z++) {
            boolean ns = z == 1 || z == MD - 2, ew = x == 0 || x == MW - 1;
            if (z < 1 || z > MD - 2 || !ns && !ew) continue;
            int q = ns ? x % 6 : (z - 1) % 6, d = Math.min(q, 6 - q);
            for (int y = 1; y <= 6; y++) v.set(x, y, z, d == 0 || y == 6 || y == 5 && d < 3 || y == 4 && d == 1 ? (y < 2 ? STONE : y == 6 ? B.mix("smooth_quartz") : B.mix("white_terracotta*5,calcite,terracotta")).at(s, x, y, z) : B.AIR);
        }
        for (int k = 0; k <= MD / 2; k++) for (int x = 0; x < MW; x++) {
            int y = 7 + k / 2; String t = k % 2 == 0 ? "bottom" : "top";
            for (int z : new int[]{k, MD - 1 - k}) { v.set(x, y, z, r.chance(.94) ? Rand.at(s, x, y, z) < .8 ? "brick_slab[type=" + t + "]" : "granite_slab[type=" + t + "]" : "air"); if ((x == 0 || x == MW - 1) && k > 1) for (int h = 7; h < y; h++) v.set(x, h, z, "white_terracotta"); }
        }
        for (int x = 0; x < MW; x += 6) for (int z = 2; z < MD - 2; z++) v.set(x, 6, z, "stripped_spruce_log[axis=z]");
        for (int x = 3; x < MW - 3; x++) for (int z : new int[]{5, 9}) {
            if (x == 9 || r.chance(.1)) continue;
            v.set(x, 1, z, "smooth_quartz");
            double k = r.d();
            v.set(x, 2, z, k < .2 ? "light_weighted_pressure_plate" : k < .4 ? "snow[layers=2]" : k < .5 ? "blue_carpet" : k < .6 ? "sea_pickle[waterlogged=false]" : "air");
        }
        for (int k = 0; k < 9; k++) { int x = r.i(1, MW - 2), z = r.pick(3, 7, 11); if (v.empty(x, 1, z)) { if (k < 5) m.loot(x, 1, z, k < 3 ? "harbor" : "food"); else v.set(x, 1, z, r.pick("composter", "cauldron", "create:cardboard_block|composter", "cobweb")); } }
        for (int x = 3; x < MW; x += 6) { v.set(x, 5, 7, "chain"); v.set(x, 6, 7, "chain"); v.set(x, 7, 7, "chain"); v.set(x, 8, 7, "chain"); v.set(x, 9, 7, "chain"); v.set(x, 4, 7, "lantern[hanging=true]"); if (v.empty(x, 10, 7)) v.set(x, 10, 7, "brick_slab"); }
        m.spawner(9, 1, 3, Mobs.Kind.WALKERS);
        Finish.last(v, r, .3, th, false, .4, .8);
        return v;
    }

    /** Fuente de piedra con bancos y macetones. */
    public static Vox fountain(long seed, Theme th) {
        Rand r = new Rand(seed);
        Vox v = new Vox(9, 8, 9, 0);
        for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) {
            double d = Math.hypot(x - 4, z - 4);
            v.set(x, 0, z, "smooth_sandstone");
            if (d < 3.4) v.set(x, 1, z, d > 2.3 ? B.s("smooth_quartz_slab") : B.s("water"));
        }
        v.fill(4, 1, 4, 4, 3, 4, "quartz_pillar"); v.set(4, 4, 4, "chiseled_quartz_block"); v.set(4, 5, 4, "stone_brick_wall");
        for (Direction d : new Direction[]{N, S, E, W}) v.set(4 + d.getStepX(), 3, 4 + d.getStepZ(), B.f("quartz_stairs[half=top]", d.getOpposite()));
        v.set(0, 1, 4, B.f("another_furniture:oak_bench|oak_stairs", W)); v.set(8, 1, 4, B.f("another_furniture:oak_bench|oak_stairs", E));
        for (int x : new int[]{0, 8}) for (int z : new int[]{0, 8}) { v.set(x, 1, z, "terracotta"); v.set(x, 2, z, "flowering_azalea"); }
        return v;
    }

    /** Puesto de mercado con toldo. */
    public static Vox stall(long seed) {
        Rand r = new Rand(seed);
        Vox v = new Vox(5, 5, 4, 0);
        Rooms m = new Rooms(v, r);
        String c = r.pick(CLOTH);
        for (int x : new int[]{0, 4}) for (int z : new int[]{0, 3}) v.fill(x, 1, z, x, 2, z, "spruce_fence");
        for (int x = 0; x < 5; x++) for (int z = 0; z < 4; z++) if (r.chance(.88)) v.set(x, 3, z, (x & 1) == 0 ? c + "_wool" : "white_wool");
        for (int x = 1; x < 4; x++) if (r.chance(.8)) v.set(x, 1, 1, r.pick("spruce_slab[type=top]", "composter", "hay_block"));
        m.loot(2, 1, 2, r.pick("food", "farm", "home"));
        return v;
    }

    /** Lo que quedó en uno de los almacenes de debajo del paseo: siete de ancho y cuatro de fondo. */
    public static Vox vault(long seed) {
        Rand r = new Rand(seed);
        Vox v = new Vox(7, 4, 4, 0);
        Rooms m = new Rooms(v, r);
        switch (r.i(4)) {
            case 0 -> { // taller de barcas cerrado con tablones
                for (int x = 0; x < 7; x++) for (int y = 1; y <= 3; y++) v.set(x, y, 1, x == 3 && y < 3 ? B.AIR : r.chance(.85) ? B.s("spruce_planks") : B.AIR);
                m.loot(1, 1, 3, "tools"); m.loot(5, 1, 3, "harbor"); v.set(3, 1, 3, "smithing_table"); v.set(2, 1, 3, "scaffolding");
            }
            case 1 -> { m.loot(1, 1, 3, "harbor"); m.loot(1, 2, 3, "harbor"); v.set(2, 1, 3, "barrel"); v.set(5, 1, 3, "composter"); v.set(5, 1, 2, "composter"); v.fill(4, 1, 3, 6, 2, 3, r.pick("hay_block", "white_wool", "spruce_log")); }
            case 2 -> { // chiringuito
                v.fill(1, 1, 1, 5, 1, 1, "spruce_slab[type=top]"); v.set(3, 1, 1, B.AIR);
                m.loot(1, 1, 3, "food"); v.set(2, 1, 3, "smoker[facing=north]"); v.set(4, 1, 3, "water_cauldron[level=1]"); m.loot(5, 1, 3, "kitchen"); v.set(5, 2, 3, "potted_fern");
            }
            default -> { // red y remos
                for (int k = 0; k < 6; k++) v.set(r.i(7), 1 + r.i(2), 3, "cobweb");
                m.loot(3, 1, 3, r.pick("harbor", "camp")); m.bed(5, 1, 2, S); v.set(1, 1, 2, "campfire[lit=false]");
            }
        }
        if (r.chance(.3)) m.spawner(6, 1, 3, Mobs.Kind.WALKERS);
        return v;
    }

    /** Sombrilla con sus dos tumbonas. */
    public static Vox parasol(long seed) {
        Rand r = new Rand(seed);
        Vox v = new Vox(5, 5, 4, 0);
        String c = r.pick(CLOTH);
        if (r.chance(.8)) {
            v.fill(2, 1, 1, 2, 2, 1, "birch_fence");
            for (int x = 1; x <= 3; x++) for (int z = 0; z <= 2; z++) if (r.chance(.93)) v.set(x, 3, z, x == 2 || z == 1 ? c + "_wool" : "white_wool");
        } else for (int x = 1; x <= 3; x++) v.set(x, 1, 1, c + "_wool"); // caída
        for (int x : new int[]{0, 4}) if (r.chance(.8)) { v.set(x, 1, 3, "birch_stairs[facing=south]"); v.set(x, 1, 2, r.chance(.6) ? "birch_slab" : c + "_carpet"); }
        return v;
    }

    /** Caseta de baño a rayas. */
    public static Vox hut(long seed, Theme th) {
        Rand r = new Rand(seed);
        Vox v = new Vox(4, 6, 5, 0);
        String c = r.pick("light_blue", "red", "yellow", "lime", "orange");
        v.fill(0, 0, 1, 3, 0, 4, "birch_planks");
        for (int y = 1; y <= 3; y++) for (int x = 0; x < 4; x++) for (int z = 1; z <= 4; z++) v.set(x, y, z, x > 0 && x < 3 && z > 1 && z < 4 ? B.AIR : B.s(((x + z) & 1) == 0 ? c + "_concrete" : "white_concrete"));
        for (int x = 0; x < 4; x++) for (int z = 0; z < 5; z++) v.set(x, x == 0 || x == 3 ? 4 : 4, z, x == 0 ? "birch_stairs[facing=east]" : x == 3 ? "birch_stairs[facing=west]" : "birch_planks");
        v.door(1, 1, 1, "birch_door", N, r.chance(.5), false);
        Rooms m = new Rooms(v, r);
        if (r.chance(.6)) m.loot(2, 1, 3, r.pick("clothes", "camp", "food")); else v.set(2, 1, 3, "cobweb");
        return v;
    }

    /** Barca de pesca de madera, con la proa al norte. Capa 0: la del agua. */
    public static Vox boat(long seed, boolean afloat) {
        Rand r = new Rand(seed);
        Vox v = new Vox(5, 11, 11, 0);
        String hull = r.pick("spruce", "oak", "dark_oak", "mangrove", "warped"), rim = r.pick("birch", "acacia", "warped", "oak");
        for (int z = 1; z <= 10; z++) {
            int b = z == 1 ? 0 : z == 2 || z == 10 ? 1 : 2;
            for (int x = 2 - b; x <= 2 + b; x++) {
                boolean side = Math.abs(x - 2) == b || z == 10;
                if (!side || b < 2 || z == 2) v.set(x, 0, z, hull + "_planks"); else v.set(x, 0, z, B.f(hull + "_stairs[half=top]", x < 2 ? E : W));
                if (side) v.set(x, 1, z, z == 1 ? B.f(rim + "_stairs", S) : z == 10 ? B.s(rim + "_slab") : B.s(rim + "_slab")); else v.set(x, 1, z, B.AIR);
            }
        }
        v.set(2, 1, 0, rim + "_slab");
        v.fill(1, 1, 7, 3, 1, 7, hull + "_slab");
        Rooms m = new Rooms(v, r);
        if (r.chance(.55)) m.loot(2, 1, 8, "harbor"); else v.set(1, 1, 8, r.pick("composter", "cobweb", "barrel"));
        if (r.chance(.65)) {
            v.fill(2, 1, 4, 2, 8, 4, "spruce_fence"); v.set(2, 9, 4, "lightning_rod");
            if (r.chance(.5)) for (int y = 3; y <= 7; y++) for (int z = 5; z <= 5 + (8 - y) * 4 / 5; z++) if (r.chance(.85)) v.set(2, y, z, "white_wool");
        }
        if (!afloat) v.set(4, 0, 9, "cobblestone");
        return v;
    }

    /** Ciprés, olivo o pino de copa ancha. */
    public static Vox tree(long seed, Theme th) {
        Rand r = new Rand(seed);
        Vox v = new Vox(7, 14, 7, 0);
        String wood = th == Theme.COLD ? "spruce" : "oak";
        switch (r.i(3)) {
            case 0 -> {
                int h = r.i(7, 11);
                v.fill(3, 1, 3, 3, h - 1, 3, "spruce_log");
                for (int y = 2; y <= h + 1; y++) for (int x = 2; x <= 4; x++) for (int z = 2; z <= 4; z++) if ((x == 3 || z == 3) && (y < h || x == 3 && z == 3) && v.empty(x, y, z)) v.set(x, y, z, "spruce_leaves[persistent=true]");
            }
            case 1 -> {
                int h = r.i(3, 4);
                v.fill(3, 1, 3, 3, h, 3, wood + "_log");
                for (int x = 0; x < 7; x++) for (int y = h - 1; y <= h + 3; y++) for (int z = 0; z < 7; z++) if (Math.hypot(Math.hypot(x - 3, z - 3), (y - h - .6) * 1.5) < 2.4 + r.d() * .8 && v.empty(x, y, z)) v.set(x, y, z, r.chance(.8) ? wood + "_leaves[persistent=true]" : "azalea_leaves[persistent=true]");
            }
            default -> {
                int h = r.i(6, 9);
                v.fill(3, 1, 3, 3, h, 3, "spruce_log");
                for (int x = 0; x < 7; x++) for (int y = h; y <= h + 2; y++) for (int z = 0; z < 7; z++) if (Math.hypot(x - 3, z - 3) < 3.6 - (y - h) * 1.1 + r.d() * .4 && v.empty(x, y, z)) v.set(x, y, z, "spruce_leaves[persistent=true]");
            }
        }
        return v;
    }
}
