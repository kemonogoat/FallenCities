package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Afueras: casas, granjas, cabañas y caravanas. */
public final class Homes {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;

    private Homes() {}

    private static final String[][] LOOKS = { // muro, zócalo, tejado (prefijo de escalera/losa), marco
            {"white_terracotta", "cobblestone", "spruce", "stripped_spruce_log"}, {"smooth_sandstone", "stone_bricks", "brick", "oak_log"}, {"bricks", "stone_bricks", "deepslate_tile", "smooth_stone"},
            {"birch_planks", "cobblestone", "dark_oak", "stripped_birch_log"}, {"light_blue_terracotta", "stone_bricks", "polished_blackstone_brick", "smooth_quartz"}, {"createdeco:pearl_bricks|white_concrete", "stone_bricks", "deepslate_brick", "stripped_dark_oak_log"},
            {"green_terracotta", "cobblestone", "spruce", "smooth_quartz"}, {"yellow_terracotta", "stone_bricks", "mangrove", "stripped_oak_log"}, {"white_concrete", "polished_andesite", "cobbled_deepslate", "polished_andesite"},
            {"mud_bricks", "packed_mud", "brick", "spruce_log"}, {"stripped_oak_wood", "cobblestone", "dark_oak", "oak_log"}};

    /** Casa con jardín. kind: 0 dos aguas, 1 en L con garaje, 2 moderna, 3 cabaña. */
    static Vox house(Rand r, int w, int d, int kind, double decay, Theme th) {
        int floors = kind == 3 ? 1 : r.chance(.55) ? 2 : 1, base = r.chance(.4) ? 4 : 1;
        Vox v = new Vox(w, base + 26, d, base);
        Arch a = new Arch(v, r);
        String[] k = kind == 3 ? r.pick(LOOKS[10], LOOKS[9], LOOKS[3]) : r.pick(LOOKS);
        a.style(new Arch.Pal(k[0], k[3], "glass_pane", r.pick("oak_planks", "spruce_planks", "birch_planks"), r.pick("white_terracotta", "birch_planks", "light_gray_terracotta", "stripped_birch_wood"), k[2] + "_slab"), Arch.F_BRICK[1]);
        int g = v.g, H = 4, hw = Math.min(w - 4, r.i(9, 13)), hd = Math.min(d - 9, r.i(8, 11));
        int x0 = 2 + r.i(Math.max(1, w - 4 - hw)), z0 = Math.min(d - hd - 3, r.i(5, 7)), x1 = x0 + hw - 1, z1 = z0 + hd - 1;
        boolean garage = kind == 1 && (w - x1 > 6 || x0 > 5);
        int door = r.i(x0 + 3, x1 - 3);
        yard(a, r, w, d, x0, z0, x1, z1, door, th);
        for (int f = 0; f < floors; f++) {
            int y = g + f * H;
            v.fill(x0, y, z0, x1, y, z1, a.floor, a.seed);
            a.air(x0 + 1, y + 1, z0 + 1, x1 - 1, y + H - 1, z1 - 1);
            v.walls(x0, y, z0, x1, y + H - 1, z1, a.wall, a.seed);
            if (f == 0) v.walls(x0, y, z0, x1, y, z1, B.mix(k[1]), a.seed); else v.walls(x0, y, z0, x1, y, z1, a.trim, a.seed);
            for (int cx : new int[]{x0, x1}) for (int cz : new int[]{z0, z1}) v.fill(cx, y, cz, cx, y + H - 1, cz, a.trim, a.seed);
            windows(a, r, x0, z0, x1, z1, y, kind == 2);
        }
        int wallX = x0 + Math.max(4, hw / 2 - 1), L = Arch.stairLen(H);
        for (int f = 0; f < floors; f++) {
            int y = g + f * H;
            boolean st = floors > 1 && hd >= L + 2 && x1 - 2 > wallX;
            v.fill(wallX, y + 1, z0 + 1, wallX, y + H - 1, z1 - 1, a.inner, a.seed);
            a.innerDoor(wallX, y + 1, z0 + 2 + (f == 0 ? 0 : 1), W);
            int mz = (z0 + z1) / 2;
            v.fill(x0 + 1, y + 1, mz, wallX - 1, y + H - 1, mz, a.inner, a.seed);
            a.innerDoor(r.i(x0 + 1, wallX - 1), y + 1, mz, N);
            if (f == 0 && door == wallX) door++;
            if (f == 0) { a.rooms.keepOpen(door, z0); v.door(door, g + 1, z0, r.pick("oak", "spruce", "dark_oak", "birch") + "_door", N, r.chance(.5), r.chance(.5)); }
            if (st) {
                if (f == 0) a.stairs(x1 - 2, z1 - L, y, H); else a.air(x1 - 2, y + 1, z1 - L, x1 - 1, y + H - 1, z1 - 1);
                for (int q = 0; q < L; q++) if (f > 0 && q > 0) v.set(x1 - 3, y + 1, z1 - L + q, a.rooms.wood + "_fence");
            }
            a.rooms.furnish(f == 0 ? "living" : "bedroom", wallX + 1, z0 + 1, x1 - 1, st ? z1 - L - 1 : z1 - 1, y + 1, H - 1);
            a.rooms.furnish(f == 0 ? "kitchen" : "bedroom", x0 + 1, z0 + 1, wallX - 1, mz - 1, y + 1, H - 1);
            a.rooms.furnish(f == 0 && floors == 1 ? "bedroom" : "bath", x0 + 1, mz + 1, wallX - 1, z1 - 1, y + 1, H - 1);
        }
        int top = g + floors * H;
        if (kind == 2) {
            a.slab(x0, z0, x1, z1, top);
            a.parapet(x0, z0, x1, z1, top);
            v.fill(x0 + 1, top + 1, z0 + 1, x0 + 3, top + 1, z0 + 2, "daylight_detector");
        } else gable(a, r, x0, z0, x1, z1, top, k[2], r.chance(.5));
        // porche
        for (int x = door - 2; x <= door + 2; x++) { v.set(x, g, z0 - 1, a.p.floor()); v.set(x, g, z0 - 2, a.p.floor()); v.set(x, g + 4, z0 - 1, k[2] + "_slab"); v.set(x, g + 4, z0 - 2, k[2] + "_slab"); }
        for (int x : new int[]{door - 2, door + 2}) v.fill(x, g + 1, z0 - 2, x, g + 3, z0 - 2, a.rooms.wood + "_fence");
        if (r.chance(.5)) v.set(door + 1, g + 1, z0 - 1, "another_furniture:" + a.rooms.wood + "_chair[facing=north]|flower_pot");
        a.innerDoor(r.i(x0 + 1, wallX - 1), g + 1, z1, S);
        // chimenea
        if (kind != 2 && r.chance(.6)) { v.fill(x0 - 1, g + 1, z1 - 3, x0 - 1, top + 5, z1 - 3, B.mix("bricks*3,cobblestone"), a.seed); v.set(x0, g + 1, z1 - 3, "campfire[lit=false]"); }
        if (garage) garage(a, r, x1 + 6 < w ? x1 + 1 : x0 - 5, z0 + 1, g, k);
        if (base > 1) {
            v.fill(x0, 0, z0, x1, 0, z1, "cobblestone");
            v.walls(x0, 0, z0, x1, g - 1, z1, B.mix("cobblestone*3,stone_bricks,mossy_cobblestone"), a.seed);
            a.air(x0 + 1, 1, z0 + 1, x1 - 1, g - 1, z1 - 1);
            int lx = x0 + 1, lz = z1 - 1;
            a.air(lx, g + 1, lz - 1, lx + 1, g + 2, lz); // que ningún mueble tape la trampilla
            for (int q = 1; q <= g; q++) v.set(lx, q, lz, "ladder[facing=north]");
            v.set(lx, g + 1, lz, "spruce_trapdoor[half=bottom,facing=north]");
            a.rooms.keepOpen(lx, lz);
            a.rooms.furnish(r.pick("storage", "workshop", "storage", "garage"), x0 + 2, z0 + 1, x1 - 1, z1 - 2, 1, g - 1);
            if (r.chance(.3)) a.rooms.spawner(x1 - 2, 1, z0 + 2, Mobs.Kind.WALKERS);
        }
        if (r.chance(.28)) a.rooms.spawner(x0 + 2, g + 1, z0 + 2, Mobs.Kind.WALKERS);
        if (r.chance(.25)) a.graffiti(door - 1, g + 2, z0 - 1, N);
        if (r.chance(decay * .5)) {
            if (r.chance(.3)) burn(v, r, x0, z0, x1, z1, g, top);
            else { for (int q = 0; q < 1 + r.i(2); q++) Finish.blast(v, r, r.i(x0, x1), top + r.i(-3, 4), r.i(z0, z1), r.d(2.5, 5)); Finish.settle(v, r, .5); }
            Finish.rubble(v, r, r.i(x0, x1), r.i(z0, z1), 3, 2, B.mix(k[1] + "*2,cobblestone,gravel"));
        }
        return v;
    }

    private static void windows(Arch a, Rand r, int x0, int z0, int x1, int z1, int y, boolean big) {
        int step = big ? 3 : 4, wide = big ? 2 : 1 + r.i(2);
        for (int side = 0; side < 4; side++) {
            boolean ns = side < 2;
            int from = (ns ? x0 : z0) + 2, to = (ns ? x1 : z1) - 2;
            for (int t = from; t + wide - 1 <= to; t += step) {
                boolean gone = r.chance(a.broken), board = r.chance(.12);
                for (int q = 0; q < wide; q++) for (int k = 2; k <= 3 - (big ? 0 : 0); k++) {
                    int x = ns ? t + q : side == 2 ? x0 : x1, z = ns ? side == 0 ? z0 : z1 : t + q;
                    a.v.set(x, y + k, z, board ? B.s("spruce_planks") : gone ? B.AIR : B.s(a.p.glass()));
                }
                Direction o = side == 0 ? N : side == 1 ? S : side == 2 ? W : E;
                if (!big && r.chance(.45)) {
                    int x = (ns ? t : side == 2 ? x0 : x1) + o.getStepX(), z = (ns ? side == 0 ? z0 : z1 : t) + o.getStepZ();
                    if (a.v.empty(x, y + 1, z)) a.v.set(x, y + 1, z, B.f("another_furniture:" + a.rooms.wood + "_flower_box|spruce_trapdoor[open=true]", o));
                }
            }
        }
    }

    /** Tejado a dos aguas con alero. alongX: la cumbrera va en x. */
    static void gable(Arch a, Rand r, int x0, int z0, int x1, int z1, int y, String roof, boolean alongX) {
        Vox v = a.v;
        String full = roofBlock(roof);
        int lo = alongX ? z0 - 1 : x0 - 1, hi = alongX ? z1 + 1 : x1 + 1, u0 = (alongX ? x0 : z0) - 1, u1 = (alongX ? x1 : z1) + 1;
        a.slab(x0, z0, x1, z1, y);
        for (int k = 0; lo + k <= hi - k; k++) {
            int p = lo + k, q = hi - k;
            for (int u = u0; u <= u1; u++) {
                boolean end = u == u0 + 1 || u == u1 - 1;
                if (p == q) { put(v, alongX, u, y + k, p, B.s(roof + "_slab")); if (v.in(alongX ? u : p, y + k - 1, alongX ? p : u)) put(v, alongX, u, y + k - 1, p, B.s(full)); }
                else {
                    put(v, alongX, u, y + k, p, B.f(roof + "_stairs", alongX ? S : E));
                    put(v, alongX, u, y + k, q, B.f(roof + "_stairs", alongX ? N : W));
                }
                for (int m = p + 1; m < q; m++) if (end && k > 0) put(v, alongX, u, y + k, m, m == (p + q) / 2 && k == 2 ? B.s(a.p.glass()) : a.wall.at(a.seed, u, k, m)); else if (k > 0 && u > u0 && u < u1) put(v, alongX, u, y + k, m, B.AIR);
            }
        }
        // buhardilla
        int cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
        if (Math.min(x1 - x0, z1 - z0) >= 7) { a.rooms.loot(cx, y + 1, cz, "home"); if (r.chance(.6)) v.set(cx + 1, y + 1, cz, "cobweb"); }
    }

    private static String roofBlock(String r) {
        return switch (r) { case "brick" -> "bricks"; case "stone_brick" -> "stone_bricks"; case "deepslate_tile" -> "deepslate_tiles"; case "deepslate_brick" -> "deepslate_bricks"; case "polished_blackstone_brick" -> "polished_blackstone_bricks"; case "cobbled_deepslate" -> r; default -> r + "_planks"; };
    }

    private static void put(Vox v, boolean alongX, int u, int y, int t, net.minecraft.world.level.block.state.BlockState s) { v.set(alongX ? u : t, y, alongX ? t : u, s); }

    private static void garage(Arch a, Rand r, int x, int z, int g, String[] k) {
        Vox v = a.v;
        v.fill(x, g, z, x + 4, g, z + 7, "smooth_stone");
        v.walls(x, g + 1, z, x + 4, g + 3, z + 7, a.wall, a.seed);
        a.air(x + 1, g + 1, z, x + 3, g + 3, z + 6);
        v.fill(x, g + 4, z - 1, x + 4, g + 4, z + 7, k[2] + "_slab");
        if (r.chance(.6)) v.paste(Wrecks.anyCar(r), x + 1, g, z + 1); else a.rooms.furnish("garage", x + 1, z + 1, x + 3, z + 6, g + 1, 3);
        for (int q = z - 1; q >= 0; q--) v.fill(x + 1, g, q, x + 3, g, q, B.mix("gravel*2,andesite*2,coarse_dirt"), a.seed);
    }

    private static void yard(Arch a, Rand r, int w, int d, int x0, int z0, int x1, int z1, int door, Theme th) {
        Vox v = a.v;
        int g = v.g;
        for (int z = 0; z < z0; z++) for (int q = 0; q < 2; q++) if (r.chance(.85)) v.set(door + q - (q == 1 ? 0 : 0), g, z, r.pick("cobblestone", "gravel", "andesite", "dirt_path"));
        String fence = r.pick("oak_fence", "spruce_fence", "birch_fence", "createdeco:industrial_iron_mesh_fence|iron_bars", "cobblestone_wall");
        if (r.chance(.7)) {
            for (int x = 0; x < w; x++) { if (r.chance(.9)) v.set(x, g + 1, d - 1, fence); if ((x < door - 1 || x > door + 2) && r.chance(.75)) v.set(x, g + 1, 0, fence); }
            for (int z = 0; z < d; z++) { if (r.chance(.88)) v.set(0, g + 1, z, fence); if (r.chance(.88)) v.set(w - 1, g + 1, z, fence); }
        }
        // buzón
        v.set(door + 2, g + 1, 0, "spruce_fence");
        v.set(door + 2, g + 2, 0, "create:" + r.pick("red", "blue", "white") + "_postbox[facing=north]|barrel[facing=north]");
        int bz = z1 + 2;
        if (d - bz > 5) switch (r.i(6)) {
            case 0 -> { // piscina vacía o verde
                int px = r.i(2, w - 9);
                v.fill(px, g, bz, px + 6, g, bz + 4, "smooth_quartz");
                for (int y = 0; y < 1 + Math.min(1, g); y++) v.fill(px + 1, g - y, bz + 1, px + 5, g - y, bz + 3, r.chance(.5) ? B.s("water") : B.AIR);
            }
            case 1 -> { // caseta
                int px = r.i(1, w - 6);
                v.walls(px, g + 1, bz, px + 3, g + 2, bz + 3, B.mix("spruce_planks*3,stripped_spruce_log"), a.seed);
                a.air(px + 1, g + 1, bz + 1, px + 2, g + 2, bz + 2);
                v.fill(px, g + 3, bz, px + 3, g + 3, bz + 3, "spruce_slab");
                v.door(px + 1, g + 1, bz, "spruce_door", N, true, false);
                a.rooms.loot(px + 1, g + 1, bz + 2, "garage"); a.rooms.loot(px + 2, g + 1, bz + 2, "farm");
            }
            case 2 -> { // huerto con plantas medicinales
                int px = r.i(2, w - 8);
                for (int x = 0; x < 5; x++) for (int z = 0; z < 4; z++) { v.set(px + x, g, bz + z, x == 2 ? "water" : "farmland[moisture=7]"); if (x != 2 && r.chance(.6)) v.set(px + x, g + 1, bz + z, r.pick("wheat[age=7]", "carrots[age=7]", "potatoes[age=7]", "legendarysurvivaloverhaul:water_plant_crop|beetroots[age=3]", "legendarysurvivaloverhaul:sun_fern_crop|wheat[age=5]")); }
            }
            case 3 -> { // columpio y mesa
                int px = r.i(2, w - 7);
                for (int q : new int[]{0, 4}) v.fill(px + q, g + 1, bz + 1, px + q, g + 3, bz + 1, "oak_fence");
                v.fill(px, g + 4, bz + 1, px + 4, g + 4, bz + 1, "oak_slab");
                v.set(px + 2, g + 3, bz + 1, "chain"); v.set(px + 2, g + 2, bz + 1, "oak_slab[type=top]");
                a.rooms.table(px + 5, g + 1, bz + 3); a.rooms.chair(px + 4, g + 1, bz + 3, E);
            }
            case 4 -> { // tumbas del jardín
                for (int q = 0; q < r.i(1, 4); q++) { v.set(2 + q * 2, g + 1, bz + 1, "cobblestone_wall"); v.fill(2 + q * 2, g, bz + 2, 2 + q * 2, g, bz + 3, "coarse_dirt"); if (r.chance(.5)) v.set(2 + q * 2, g + 1, bz + 2, "poppy"); }
            }
            default -> tree(v, r, r.i(3, w - 4), g + 1, bz + 2, th);
        }
        if (r.chance(.6)) tree(v, r, r.chance(.5) ? 2 : w - 3, g + 1, 2, th);
        if (r.chance(.35) && z0 >= 7) Wrecks.park(v, r, Wrecks.anyCar(r), x1 - 2 > door + 3 ? x1 - 2 : Math.max(1, x0 - 1), 1, r.pick(N, S));
    }

    /** Árbol suelto centrado en (5,5), con el tronco sobre la capa 0. */
    public static Vox streetTree(Rand r, Theme t) {
        Vox v = new Vox(11, 14, 11, 0);
        tree(v, r, 5, 1, 5, t, true);
        return v;
    }

    /** Árbol sencillo; muerto en clima seco. */
    static void tree(Vox v, Rand r, int x, int y, int z, Theme t) { tree(v, r, x, y, z, t, false); }

    /** street: copa alta y estrecha, para pasar por debajo. */
    private static void tree(Vox v, Rand r, int x, int y, int z, Theme t, boolean street) {
        if (!v.empty(x, y, z)) return;
        String wd = switch (t) { case LUSH -> "jungle"; case COLD -> "spruce"; case DRY -> "acacia"; default -> r.pick("oak", "birch", "oak", "dark_oak"); };
        boolean dead = t == Theme.DRY ? r.chance(.7) : r.chance(.18);
        int h = street ? r.i(6, 8) : r.i(4, 7);
        v.set(x, y - 1, z, "rooted_dirt");
        for (int k = 0; k < h; k++) v.set(x, y + k, z, wd + "_log");
        if (dead) { for (int k = 0; k < 3; k++) { Direction q = r.pick(N, S, E, W); if (v.empty(x + q.getStepX(), y + h - 1 - k, z + q.getStepZ())) v.set(x + q.getStepX(), y + h - 1 - k, z + q.getStepZ(), wd + "_log[axis=" + q.getAxis().getName() + "]"); } return; }
        double R = street ? r.d(1.9, 2.6) : t == Theme.COLD ? 2.2 : r.d(2.2, 3.3);
        for (int a = -4; a <= 4; a++) for (int b = -3; b <= 3; b++) for (int c = -4; c <= 4; c++) {
            double q = Math.sqrt(a * a + b * b * 1.6 + c * c);
            if (q < R - .3 + r.d() * .8 && v.empty(x + a, y + h - 1 + b, z + c) && b > (street ? -2 : -3)) v.set(x + a, y + h - 1 + b, z + c, wd + "_leaves[persistent=true]");
        }
    }

    static void burn(Vox v, Rand r, int x0, int z0, int x1, int z1, int g, int top) {
        long s = r.next();
        for (int y = g + 1; y < v.sy; y++) for (int z = z0 - 2; z <= z1 + 2; z++) for (int x = x0 - 2; x <= x1 + 2; x++) {
            if (v.empty(x, y, z)) continue;
            double n = com.fallencities.util.Noise.n3(s, x * .3, y * .3, z * .3) + (y - g) * .03;
            if (n > .72) v.set(x, y, z, B.AIR); else if (v.solid(x, y, z) && n > .3) v.set(x, y, z, r.pick("blackstone", "black_concrete", "cobbled_deepslate", "basalt", "black_terracotta"));
        }
        Finish.settle(v, r, .4);
    }

    /** Granja con granero y silo. */
    static Vox farm(Rand r, int w, int d, double decay, Theme th) {
        Vox v = new Vox(w, 24, d, 1);
        Arch a = new Arch(v, r);
        a.style(new Arch.Pal(r.pick("red_terracotta", "spruce_planks", "mangrove_planks", "bricks"), "stripped_birch_log", "glass_pane", "coarse_dirt*3,podzol", "spruce_planks", "dark_oak_slab"), Arch.F_BRICK[1]);
        int g = 1, bw = Math.min(13, w - 12), bd = Math.min(16, d - 8), x0 = 2, z0 = 5, x1 = x0 + bw - 1, z1 = z0 + bd - 1;
        v.fill(x0, g, z0, x1, g, z1, a.floor, a.seed);
        v.walls(x0, g + 1, z0, x1, g + 5, z1, a.wall, a.seed);
        a.air(x0 + 1, g + 1, z0 + 1, x1 - 1, g + 5, z1 - 1);
        int m = (x0 + x1) / 2;
        a.air(m - 1, g + 1, z0, m + 1, g + 3, z0);
        for (int q = z0 + 4; q < z1; q += 4) { v.fill(x0 + 1, g + 1, q, x0 + 3, g + 1, q, "spruce_fence"); v.fill(x1 - 3, g + 1, q, x1 - 1, g + 1, q, "spruce_fence"); }
        gable(a, r, x0, z0, x1, z1, g + 5, "dark_oak", false);
        for (int k = 0; k < 10; k++) { int x = r.i(x0 + 1, x1 - 1), z = r.i(z0 + 2, z1 - 1); if (v.empty(x, g + 1, z)) { if (r.chance(.4)) a.rooms.loot(x, g + 1, z, "farm"); else v.set(x, g + 1, z, "hay_block"); } }
        // silo
        int sx = x1 + 5, sz = z0 + 4;
        if (sx + 3 < w) for (int y = g + 1; y <= g + 12; y++) for (int p = -3; p <= 3; p++) for (int q = -3; q <= 3; q++) {
            double t = Math.hypot(p, q);
            if (t < 3.3 && t > 2.2) v.set(sx + p, y, sz + q, y % 4 == 0 ? "polished_andesite" : "createdeco:industrial_iron_sheet_metal|light_gray_concrete"); else if (t <= 2.2) v.set(sx + p, y, sz + q, y == g + 12 ? B.s("polished_andesite") : y < g + 4 ? B.s("hay_block") : B.AIR);
        }
        // campo
        for (int z = 1; z < d - 1; z++) for (int x = x1 + 2; x < w - 1; x++) if (z > sz + 4 && v.empty(x, g + 1, z)) {
            boolean water = (x - x1) % 6 == 0;
            v.set(x, g, z, water ? "water" : r.chance(.75) ? "farmland[moisture=7]" : "coarse_dirt");
            if (!water && r.chance(.45)) v.set(x, g + 1, z, v.get(x, g, z).is(net.minecraft.world.level.block.Blocks.FARMLAND) ? r.pick("wheat[age=7]", "wheat[age=4]", "potatoes[age=7]", "farmersdelight:tomatoes|carrots[age=7]") : "dead_bush");
        }
        if (r.chance(.6)) a.rooms.spawner(m, g + 1, z1 - 2, Mobs.Kind.WALKERS);
        if (r.chance(decay * .6)) { Finish.blast(v, r, r.i(x0, x1), g + 8, r.i(z0, z1), r.d(3, 6)); Finish.settle(v, r, .5); }
        return v;
    }

    /** Parque de caravanas. */
    static Vox trailers(Rand r, int w, int d, Theme th) {
        Vox v = new Vox(w, 14, d, 1);
        Arch a = new Arch(v, r);
        int g = 1;
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) if (r.chance(.4)) v.set(x, g, z, r.pick("gravel", "coarse_dirt", "gravel", "dirt_path"));
        for (int z = 2; z + 6 < d; z += 9) for (int x = 1; x + 11 < w; x += 14) {
            if (r.chance(.12)) { tree(v, r, x + 5, g + 1, z + 2, th); continue; }
            String c = r.pick("white_concrete", "light_blue_terracotta", "yellow_terracotta", "light_gray_concrete", "createdeco:industrial_iron_sheet_metal|iron_block");
            v.fill(x, g + 1, z, x + 10, g + 1, z + 4, "smooth_stone_slab[type=top]");
            v.walls(x, g + 2, z, x + 10, g + 4, z + 4, B.mix(c), a.seed);
            a.air(x + 1, g + 2, z + 1, x + 9, g + 4, z + 3);
            v.fill(x, g + 5, z, x + 10, g + 5, z + 4, "smooth_stone_slab");
            for (int q = x + 2; q < x + 10; q += 3) { v.set(q, g + 3, z, r.chance(.4) ? "air" : "glass_pane"); v.set(q, g + 3, z + 4, "glass_pane"); }
            v.door(x + 4, g + 2, z, "spruce_door", N, r.chance(.6), false);
            a.rooms.keepOpen(x + 4, z);
            v.set(x + 4, g + 1, z - 1, "spruce_stairs[facing=south]");
            a.rooms.wood = r.pick(Rooms.WOODS); a.rooms.color = r.pick(Rooms.COLORS);
            a.rooms.furnish("kitchen", x + 1, z + 1, x + 5, z + 3, g + 2, 3);
            a.rooms.furnish("bedroom", x + 6, z + 1, x + 9, z + 3, g + 2, 3);
            if (r.chance(.3)) Finish.blast(v, r, x + r.i(10), g + 4, z + 2, 2.6);
        }
        Finish.settle(v, r, .4);
        Wrecks.park(v, r, Wrecks.anyCar(r), w - 5, d - 8, N);
        if (r.chance(.6)) a.rooms.spawner(w / 2, g + 1, d - 2, Mobs.Kind.WALKERS);
        return v;
    }
}
