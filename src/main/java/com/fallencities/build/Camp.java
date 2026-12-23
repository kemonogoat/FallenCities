package com.fallencities.build;

import com.fallencities.Survivors;
import com.fallencities.Survivors.Side;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.List;
import net.minecraft.core.Direction;

/** Campamentos aislados de supervivientes: una parcela de 52x52 con la entrada al norte. El bando decide el tipo y los colores. */
public final class Camp {
    public enum Kind { TENTS, CARAVANS, PALISADE, FARM, RAIDERS }

    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    private static final int G = 4, C = 26;

    private final Vox v;
    private final Rand r;
    private final Rooms rooms;
    private final Side side;
    private final Theme th;
    private final long seed;
    private final List<int[]> posts = new java.util.ArrayList<>();

    public static Kind kind(Side s, Rand r) {
        return switch (s) {
            case PASSIVE -> r.pick(Kind.TENTS, Kind.CARAVANS, Kind.FARM);
            case NEUTRAL -> r.pick(Kind.TENTS, Kind.PALISADE, Kind.FARM, Kind.CARAVANS);
            default -> r.pick(Kind.RAIDERS, Kind.PALISADE, Kind.RAIDERS);
        };
    }

    public static Vox make(int w, int d, Kind k, Side side, Theme th, long seed) { return new Camp(w, d, side, th, seed).build(k); }

    private Camp(int w, int d, Side side, Theme th, long seed) {
        v = new Vox(w, G + 28, d, G); r = new Rand(seed); rooms = new Rooms(v, r.fork(1)); rooms.wood = Homestead.wood(th); rooms.color = side.color;
        this.side = side; this.th = th; this.seed = seed;
    }

    private Vox build(Kind k) {
        ground(k == Kind.RAIDERS);
        switch (k) {
            case TENTS -> tents();
            case CARAVANS -> caravans();
            case PALISADE -> palisade();
            case FARM -> farm();
            case RAIDERS -> raiders();
        }
        Finish.connect(v);
        people(r.fork(9));
        return v;
    }

    /* ---------- piezas ---------- */

    private void ground(boolean burnt) {
        for (int z = 1; z < v.sz - 1; z++) for (int x = 1; x < v.sx - 1; x++) {
            double q = Math.hypot(x - C, z - C) / 25 + (Noise.n2(seed, x * .16, z * .16) - .5) * .8;
            boolean path = Math.abs(x - C) < 2 && z < C;
            if (q > (burnt ? .95 : .75) && !path) continue;
            double t = Rand.at(seed, x, z);
            v.set(x, G, z, burnt ? t < .35 ? "coarse_dirt" : t < .6 ? "gravel" : t < .72 ? "basalt" : t < .8 ? "tuff" : "podzol" : t < .5 ? "coarse_dirt" : t < .75 ? "dirt_path" : t < .85 ? "gravel" : "rooted_dirt");
        }
    }

    /** Hoguera con troncos para sentarse. */
    private void fire(int x, int z, boolean big) {
        for (int k = 0; k < 9; k++) v.set(x - 1 + k % 3, G, z - 1 + k / 3, r.pick("cobblestone", "andesite", "gravel"));
        v.set(x, G + 1, z, "campfire[lit=true]");
        if (big) for (int q : new int[]{-1, 1}) { v.set(x + q, G + 1, z, "campfire[lit=" + r.chance(.5) + "]"); }
        for (int q : new int[]{-3, 3}) { v.fill(x - 1, G + 1, z + q, x + 1, G + 1, z + q, "stripped_spruce_log[axis=x]"); v.fill(x + q + Integer.signum(q), G + 1, z - 1, x + q + Integer.signum(q), G + 1, z + 1, "stripped_spruce_log[axis=z]"); }
        posts.add(new int[]{x + 2, G + 1, z + 2, 12}); posts.add(new int[]{x - 2, G + 1, z - 2, 12});
    }

    /** Pega una pieza que mira al norte girada hacia f, con su esquina en (x, z). */
    private void place(Vox p, int x, int z, Direction f) { v.paste(p.facing(f), x, G - p.g, z); }

    /** Tienda de lona de 5x7 con dos camas y a veces un barril. */
    private Vox tent(String color) {
        Vox t = new Vox(5, 6, 7, 0);
        Rooms m = new Rooms(t, r.fork(r.i(1 << 20)));
        String c = color + "_wool", u = r.pick("brown", "gray", "light_gray") + "_wool";
        for (int z = 0; z < 7; z++) for (int k = 0; k < 3; k++) { String s = z % 3 == 1 ? u : c; if (k == 2) t.set(2, 4, z, s); else { t.set(k, k + 2, z, s); t.set(4 - k, k + 2, z, s); t.set(k == 0 ? 0 : k, k + 1, z, s); t.set(4 - k, k + 1, z, s); } }
        for (int z = 0; z < 7; z++) { t.set(1, 1, z, B.AIR); t.set(3, 1, z, B.AIR); t.set(1, 2, z, z == 6 ? B.s(c) : B.AIR); t.set(3, 2, z, z == 6 ? B.s(c) : B.AIR); }
        for (int y = 1; y < 4; y++) t.set(2, y, 6, c);
        t.set(1, 1, 6, c); t.set(3, 1, 6, c);
        m.color = r.chance(.6) ? side.color : r.pick("white", "brown", "blue");
        m.bed(1, 1, 5, S); m.bed(3, 1, 5, S);
        if (r.chance(.6)) m.loot(3, 1, 2, "camp", Direction.UP); else t.set(3, 1, 2, "crafting_table");
        if (r.chance(.7)) t.set(1, 1, 2, "lantern");
        return t;
    }

    /** Caravana de 11x5 con la puerta en un costado largo (el norte). */
    private Vox caravan(String color) {
        Vox t = new Vox(12, 6, 6, 0);
        Rooms m = new Rooms(t, r.fork(r.i(1 << 20)));
        m.wood = "birch"; m.color = side.color;
        for (int x : new int[]{1, 2, 7, 8}) for (int z : new int[]{1, 5}) if (r.chance(.8)) t.set(x, 1, z, "black_concrete");
        t.fill(0, 2, 1, 10, 2, 5, "smooth_quartz");
        t.fill(1, 1, 2, 9, 1, 4, "gray_concrete");
        t.fill(0, 3, 1, 10, 4, 5, "white_concrete"); t.fill(0, 3, 1, 10, 3, 1, color + "_concrete"); t.fill(0, 3, 5, 10, 3, 5, color + "_concrete");
        t.fill(1, 3, 2, 9, 4, 4, B.AIR);
        t.fill(0, 5, 1, 10, 5, 5, "smooth_quartz_slab");
        for (int x : new int[]{2, 3, 8}) t.set(x, 4, 1, "glass_pane");
        for (int x : new int[]{2, 5, 8}) t.set(x, 4, 5, "glass_pane");
        t.set(0, 4, 3, "glass_pane"); t.set(11, 2, 3, "iron_bars");
        t.set(5, 3, 1, B.AIR); t.set(5, 4, 1, B.AIR);
        t.set(5, 2, 0, "spruce_slab[type=bottom]"); t.set(5, 1, 0, "spruce_planks"); t.set(4, 1, 0, "spruce_slab"); t.set(6, 1, 0, "spruce_slab");
        m.bed(1, 3, 2, W); m.bed(1, 3, 4, W);
        m.loot(9, 3, 4, "camp", W);
        t.set(9, 3, 2, "smoker[facing=west]"); t.set(9, 3, 3, "crafting_table"); t.set(7, 3, 4, "lantern");
        return t;
    }

    /** Torre de vigilancia de 5x5 con foco. */
    private void tower(int x, int z) {
        for (int p : new int[]{0, 4}) for (int q : new int[]{0, 4}) v.fill(x + p, G + 1, z + q, x + p, G + 11, z + q, "spruce_log");
        for (int y : new int[]{G + 3, G + 6}) for (int p : new int[]{0, 4}) { v.fill(x + 1, y, z + p, x + 3, y, z + p, "spruce_fence"); v.fill(x + p, y, z + 1, x + p, y, z + 3, "spruce_fence"); }
        v.fill(x, G + 8, z, x + 4, G + 8, z + 4, "spruce_planks");
        for (int p : new int[]{0, 4}) { v.fill(x + 1, G + 9, z + p, x + 3, G + 9, z + p, "spruce_planks"); v.fill(x + p, G + 9, z + 1, x + p, G + 9, z + 3, "spruce_planks"); }
        v.fill(x, G + 12, z, x + 4, G + 12, z + 4, "spruce_slab");
        v.fill(x + 2, G + 1, z + 2, x + 2, G + 7, z + 2, "spruce_log");
        for (int y = 1; y <= 8; y++) v.set(x + 2, G + y, z + 3, "ladder[facing=south]");
        v.set(x + 2, G + 8, z + 2, "spruce_log");
        v.set(x + 2, G + 11, z + 2, "lantern[hanging=true]");
        v.set(x + 4, G + 10, z + 1, "ochre_froglight");
        rooms.loot(x + 1, G + 9, z + 1, "camp", Direction.UP);
        posts.add(new int[]{x + 3, G + 9, z + 2, 4});
    }

    /** Estandarte en un poste. */
    private void flag(int x, int z) { v.set(x, G + 1, z, "spruce_log"); v.fill(x, G + 2, z, x, G + 3, z, "spruce_fence"); v.set(x, G + 4, z, side.color + "_banner[rotation=8]"); }

    private void lamp(int x, int z) { if (!v.empty(x, G + 1, z)) return; v.fill(x, G + 1, z, x, G + 2, z, "spruce_fence"); v.set(x, G + 3, z, "lantern"); }

    /** Cajas, leña y barriles amontonados. */
    private void stock(int x, int z, int loot, String table) {
        for (int k = 0, n = 0; k < 9; k++) {
            int a = x + k % 3, b = z + k / 3;
            if (!v.empty(a, G + 1, b) || k == 4) continue;
            if (n < loot && k % 2 == 0) { rooms.loot(a, G + 1, b, table); n++; continue; }
            if (r.chance(.35)) continue;
            String s = r.pick("create:cardboard_block|composter", "hay_block", "spruce_planks", "stripped_oak_log[axis=x]");
            v.set(a, G + 1, b, s);
            if (r.chance(.3)) v.set(a, G + 2, b, s);
        }
    }

    /** Cerca con una entrada al norte. top = alto. */
    private void wall(int a, int b, B.Mix m, int lo, int hi, String cap) {
        for (int x = a; x <= b; x++) for (int z = a; z <= b; z++) {
            if (x != a && x != b && z != a && z != b || z == a && Math.abs(x - C) < 3) continue;
            int h = r.i(lo, hi);
            v.fill(x, G + 1, z, x, G + h, z, m, seed);
            if (cap != null && r.chance(.45)) v.set(x, G + h + 1, z, cap);
        }
        for (int x : new int[]{C - 3, C + 3}) { v.fill(x, G + 1, a, x, G + 5, a, "spruce_log"); v.set(x, G + 6, a, side.color + "_banner[rotation=8]"); }
        posts.add(new int[]{C - 4, G + 1, a + 2, 8});
    }

    /* ---------- campamentos ---------- */

    private void tents() {
        fire(C, C, true);
        String[] c = {side.color, "white", "brown", "light_gray", "blue"};
        int[][] at = {{24, 38, 0}, {24, 8, 2}, {38, 24, 3}, {8, 24, 1}, {36, 36, 0}, {10, 36, 0}};
        for (int k = 0, n = 0; k < at.length; k++) {
            if (n > 2 && r.chance(.3)) continue;
            if (k == 1) { stock(30, 10, 1, "camp"); continue; } // la entrada queda libre
            place(tent(r.pick(c)), at[k][0], at[k][1], new Direction[]{N, E, S, W}[at[k][2]]); n++;
        }
        stock(15, 14, 1, "camp"); stock(33, 16, 1, "camp");
        for (int x = 14; x < 39; x++) if (Math.abs(x - C) > 3 && r.chance(.8)) { v.set(x, G + 1, 6, r.pick("spruce_planks", "packed_mud", "stripped_spruce_log")); if (r.chance(.4)) v.set(x, G + 2, 6, "spruce_slab"); }
        flag(C - 4, 5); flag(C + 4, 5);
        for (int[] p : new int[][]{{20, 20}, {32, 33}, {20, 33}}) lamp(p[0], p[1]);
        v.set(22, G + 1, 14, "water_cauldron[level=3]");
        posts.add(new int[]{C, G + 1, 9, 10}); posts.add(new int[]{33, G + 1, 30, 10});
    }

    private void caravans() {
        fire(C, C, false);
        place(caravan(r.pick("blue", "orange", "green")), 20, 36, N);
        place(caravan(r.pick("red", "cyan", "brown")), 10, 18, E);
        place(caravan(r.pick("yellow", "light_blue", "green")), 37, 20, W);
        place(tent(side.color), 11, 34, N);
        stock(34, 11, 2, "camp"); stock(36, 38, 1, "camp");
        // ropa tendida
        for (int x : new int[]{14, 20}) v.fill(x, G + 1, 12, x, G + 3, 12, "spruce_fence");
        for (int x = 15; x < 20; x++) { v.set(x, G + 3, 12, "chain[axis=x]"); if (r.chance(.7)) v.set(x, G + 2, 12, r.pick("white", "blue", side.color) + "_stained_glass_pane[east=true,west=true]"); }
        flag(C - 5, 5); flag(C + 5, 5);
        for (int[] p : new int[][]{{21, 18}, {33, 32}, {18, 33}}) lamp(p[0], p[1]);
        posts.add(new int[]{C, G + 1, 10, 10}); posts.add(new int[]{34, G + 1, 34, 10});
    }

    private void palisade() {
        wall(5, 46, B.mix("spruce_log*4,stripped_spruce_log,oak_log"), 3, 4, "spruce_fence");
        fire(C, C, true);
        tower(7, 7); tower(40, 40);
        place(tent(side.color), 12, 32, N); place(tent(r.pick("brown", "gray")), 19, 35, N); place(tent(r.pick("brown", "white")), 38, 22, W);
        // cobertizo de la armería
        for (int x : new int[]{9, 15}) for (int z : new int[]{20, 26}) v.fill(x, G + 1, z, x, G + 3, z, "spruce_log");
        v.fill(8, G + 4, 19, 16, G + 4, 27, "spruce_slab");
        rooms.loot(9, G + 1, 22, "hold_armory", E); rooms.loot(9, G + 1, 24, "camp", E); v.set(9, G + 1, 23, "smithing_table"); v.set(9, G + 1, 21, "grindstone[face=floor,facing=east]"); v.set(12, G + 1, 20, "target");
        stock(36, 9, 2, "camp"); stock(30, 40, 1, "camp");
        for (int[] p : new int[][]{{22, 12}, {31, 12}, {20, 30}, {33, 33}}) lamp(p[0], p[1]);
        posts.add(new int[]{12, G + 1, 23, 10}); posts.add(new int[]{34, G + 1, 28, 12});
    }

    /** Granja con vallado de tablas: aprovecha las piezas de las casas de campo. */
    private void farm() {
        wall(3, 48, B.mix("spruce_planks*3,stripped_spruce_log,oak_planks,cobblestone"), 2, 3, null);
        piece("house", 14, 20, 22, 20); piece("tower", 38, 8, 7, 7); piece("well", 9, 10, 5, 5);
        piece("garden", 38, 30, 9, 9); piece("garden", 5, 42, 9, 6);
        fire(C - 1, 13, false);
        stock(33, 12, 1, "camp"); stock(6, 22, 2, "camp");
        for (int[] p : new int[][]{{21, 8}, {32, 8}, {38, 22}}) lamp(p[0], p[1]);
        posts.add(new int[]{36, G + 1, 24, 14}); posts.add(new int[]{9, G + 1, 30, 14});
    }

    private void piece(String t, int x, int z, int w, int d) {
        Vox p = Homestead.make(Homestead.Kind.FORT, new Homestead.Piece(t, x, z, w, d, true), th, Rand.hash(seed, x, z));
        v.paste(p, x, G - p.g, z);
    }

    /** Campamento quemado de saqueadores: chatarra, jaulas y alambre alrededor de una casa en ruinas. */
    private void raiders() {
        wall(5, 46, B.mix("iron_bars*3,cobblestone_wall,createdeco:industrial_iron_sheet_metal|iron_block,basalt"), 1, 2, "iron_bars");
        Vox p = Homestead.make(Homestead.Kind.BURNT, new Homestead.Piece("house", 0, 0, 22, 20, true), th, seed);
        for (int i : List.copyOf(p.tags.keySet())) { int x = i % p.sx, y = i / (p.sx * p.sz), z = i % (p.sx * p.sz) / p.sx; if (p.get(x, y, z) == B.s("spawner")) p.set(x, y, z, B.AIR); }
        v.paste(p, 22, G - p.g, 25);
        fire(C - 8, 20, true);
        tower(38, 7);
        place(tent("black"), 7, 30, E); place(tent("red"), 8, 38, E); place(tent("gray"), 36, 16, S);
        for (int k = 0; k < 2; k++) { // jaulas
            int x = 9 + k * 6, z = 10;
            v.walls(x, G + 1, z, x + 3, G + 3, z + 3, B.mix("iron_bars"), 1); v.fill(x, G + 4, z, x + 3, G + 4, z + 3, "spruce_slab"); v.set(x + 1, G + 1, z + 3, B.AIR); v.set(x + 1, G + 2, z + 3, B.AIR); v.set(x + 2, G + 1, z + 1, r.pick("hay_block", "bone_block", "skeleton_skull"));
        }
        for (int[] q : new int[][]{{C - 6, 4}, {C + 6, 4}, {20, 14}, {32, 22}}) { v.fill(q[0], G + 1, q[1], q[0], G + 2, q[1], "spruce_fence"); v.set(q[0], G + 3, q[1], r.pick("skeleton_skull", "zombie_head") + "[rotation=" + r.i(16) + "]"); }
        for (int k = 0; k < 14; k++) { int x = r.i(8, 43), z = r.i(8, 43); if (v.empty(x, G + 1, z) && Math.abs(x - C) > 3) v.set(x, G + 1, z, r.pick("cobblestone_slab", "cobweb", "gravel", "basalt", "bone_block")); }
        stock(12, 25, 1, "hold_armory"); stock(31, 11, 2, "camp"); stock(15, 40, 1, "camp");
        posts.add(new int[]{C, G + 1, 10, 12}); posts.add(new int[]{C - 5, G + 1, 27, 12}); posts.add(new int[]{34, G + 1, 14, 12});
    }

    /** De tres a ocho, en los puestos y por el suelo libre. */
    private void people(Rand r) {
        int n = r.i(side == Side.HOSTILE ? 5 : 3, 8);
        long group = Rand.hash(seed, 0x6A0, 1);
        List<int[]> at = new java.util.ArrayList<>();
        for (int[] p : posts) if (at.size() < n && v.empty(p[0], p[1], p[2]) && v.empty(p[0], p[1] + 1, p[2])) at.add(p);
        for (int t = 0; t < 400 && at.size() < n; t++) {
            int x = r.i(8, v.sx - 9), z = r.i(8, v.sz - 9);
            if (v.empty(x, G + 1, z) && v.empty(x, G + 2, z) && at.stream().noneMatch(q -> Math.abs(q[0] - x) + Math.abs(q[2] - z) < 5)) at.add(new int[]{x, G + 1, z, 14});
        }
        for (int[] p : at) v.ents.add(new Vox.Ent(p[0] + .5, p[1], p[2] + .5, Survivors.marker(side, group, r.next(), p[3])));
    }
}
