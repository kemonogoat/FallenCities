package com.fallencities.build;

import com.fallencities.plan.Isles;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Iglesia de cúpula azul, capillas y campanarios calados de las islas griegas. Miran al norte, con el margen de {@link GreekHouse}. */
final class GreekChurch {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH;
    private static final int X = GreekHouse.SIDE, Z = GreekHouse.FRONT;
    private static final BlockState BLUE = B.s("blue_concrete");

    private static void lime(Vox v, long s, int x, int y, int z) { v.set(x + X, y, z + Z, GreekGround.white(s, x, y, z)); }

    private static void set(Vox v, int x, int y, int z, String b) { v.set(x + X, y, z + Z, b); }

    private static void box(Vox v, long s, int x0, int z0, int x1, int z1, int h) {
        for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) for (int y = 0; y <= h + 1; y++)
            if (x == x0 || x == x1 || z == z0 || z == z1 || y == h + 1) lime(v, s, x, y, z); else v.set(x + X, y, z + Z, y == 0 ? ((x + z & 1) == 0 ? B.s("calcite") : B.s("polished_andesite")) : B.AIR);
    }

    /** Media naranja hueca; con m nulo, encalada. */
    static void dome(Vox v, long s, double cx, double cz, double q, int y, double h, BlockState m) {
        for (int k = 0; k <= h + 1; k++) for (int z = (int) (cz - q - 1); z <= cz + q + 1; z++) for (int x = (int) (cx - q - 1); x <= cx + q + 1; x++) {
            double a = Math.hypot((x - cx) / q, (z - cz) / q), b = (k + .3) / h, e = Math.sqrt(a * a + b * b), in = Math.sqrt(a * a * (q / (q - 1)) * (q / (q - 1)) + b * b * (h / (h - 1)) * (h / (h - 1)));
            if (e > 1.02) continue;
            v.set(x, y + k, z, in < 1 ? B.AIR : m == null ? GreekGround.white(s, x, y + k, z) : m);
        }
    }

    private static void cross(Vox v, int x, int y, int z) {
        for (int k = 0; k < 4; k++) v.set(x, y + k, z, "quartz_pillar");
        v.set(x - 1, y + 2, z, "smooth_quartz_slab[type=top]"); v.set(x + 1, y + 2, z, "smooth_quartz_slab[type=top]");
    }

    /** 13 x 17: nave abovedada, naves laterales, ábside y cúpula sobre tambor con ventanas. */
    static Vox church(Isles.Plot p) {
        long s = p.seed(); Rand r = new Rand(s);
        Vox v = new Vox(13 + 2 * X, 28, 17 + X + Z, 0); Rooms o = new Rooms(v, r); o.wood = "birch";
        box(v, s, 0, 2, 12, 13, 4); box(v, s, 2, 0, 10, 14, 6);
        for (int z = 3; z < 13; z++) for (int x = 1; x < 12; x++) for (int y = 1; y < 5; y++) v.set(x + X, y, z + Z, (x == 2 || x == 10) && z % 4 == 1 ? B.s("quartz_pillar") : B.AIR);
        for (int z = 2; z <= 13; z++) for (int x : new int[]{0, 1, 11, 12}) if (x == 0 || x == 12 || z == 2 || z == 13) set(v, x, 6, z, "smooth_quartz_slab");
        for (int z = 13; z < 17; z++) for (int x = 2; x < 11; x++) { // ábside
            double e = Math.hypot(x - 6, z - 13);
            if (e > 3.7) continue;
            for (int y = 0; y < 6; y++) if (e > 2.7) { if (z > 13) lime(v, s, x, y, z); } else v.set(x + X, y, z + Z, y == 0 ? B.s("polished_diorite") : B.AIR);
        }
        dome(v, s, 6 + X, 13 + Z, 3.7, 6, 3.4, null);
        for (int z = 1; z < 14; z++) for (int x = 3; x < 10; x++) set(v, x, 7, z, "air");
        for (int z = 0; z <= 14; z++) for (int x = 2; x <= 10; x++) { // bóveda
            double h = 3.8 * Math.sqrt(Math.max(0, 1 - Math.pow((x - 6) / 4.6, 2))), low = 3.8 * Math.sqrt(Math.max(0, 1 - Math.pow((Math.abs(x - 6) + 1) / 4.6, 2)));
            for (int y = 0; y < Math.round(h); y++) if (z == 0 || z == 14 || y >= Math.min(Math.floor(low), Math.round(h) - 1)) lime(v, s, x, 7 + y, z); else set(v, x, 7 + y, z, "air");
        }
        for (int z = 2; z <= 12; z++) for (int x = 1; x < 12; x++) { // tambor
            double e = Math.hypot(x - 6, z - 7);
            if (e > 4.9) continue;
            boolean win = e > 3.8 && (Math.abs(x - 6) < 1 || Math.abs(z - 7) < 1 || Math.abs(Math.abs(x - 6) - Math.abs(z - 7)) < 1);
            for (int y = 7; y < 15; y++) if (e > 3.8) { if (win && y > 11 && y < 14) set(v, x, y, z, "blue_stained_glass"); else lime(v, s, x, y, z); } else set(v, x, y, z, "air");
            if (e > 3.8) set(v, x, 14, z, "smooth_quartz");
        }
        dome(v, s, 6 + X, 7 + Z, 5.1, 15, 5.6, BLUE);
        cross(v, 6 + X, 20, 7 + Z);
        // fachada: arco, rosetón y dos torrecillas
        for (int x = 5; x <= 7; x++) for (int y = 1; y < 4; y++) set(v, x, y, 0, y == 3 ? "blue_concrete" : x == 6 ? "air" : "smooth_quartz");
        v.door(6 + X, 1, Z, "warped_door", N, true, false); o.keepOpen(6 + X, Z);
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (a == 0 || b == 0) set(v, 6 + a, 7 + b, 0, "blue_stained_glass");
        for (int k = 0; k < 2; k++) {
            int x = k == 0 ? 1 : 11;
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int y = 0; y < 12; y++) if (y == 9 || y == 10) { if (a != 0 && b != 0) set(v, x + a, y, 1 + b, "quartz_pillar"); else set(v, x + a, y, 1 + b, a == 0 && b == 0 && y == 10 ? "bell[attachment=ceiling]" : "air"); } else lime(v, s, x + a, y, 1 + b);
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (a == 0 || b == 0) v.set(x + a + X, 12, 1 + b + Z, BLUE);
            v.set(x + X, 13, 1 + Z, BLUE); set(v, x, 14, 1, "diorite_wall");
        }
        for (int z = 4; z < 12; z += 2) for (int x : new int[]{0, 12}) for (int y = 2; y < 4; y++) set(v, x, y, z, "blue_stained_glass_pane");
        // dentro
        for (int z = 1; z < 13; z++) set(v, 6, 1, z, r.chance(.8) ? "blue_carpet" : "air");
        for (int z = 3; z < 11; z += 2) for (int x : new int[]{3, 4, 8, 9}) if (r.chance(.75)) set(v, x, 1, z, "birch_stairs[facing=north]");
        for (int x = 5; x <= 7; x++) set(v, x, 1, 14, x == 6 ? "chiseled_quartz_block" : "smooth_quartz_slab[type=top]");
        set(v, 6, 2, 14, "white_candle[candles=3]"); for (int y = 10; y < 19; y++) set(v, 6, y, 7, "chain"); set(v, 6, 9, 7, "createdeco:yellow_brass_lamp[facing=down,lit=false]|lantern[hanging=true]");
        o.loot(4 + X, 1, 14 + Z, "greek_isles", S); o.loot(1 + X, 1, 12 + Z, "church", Direction.UP); o.loot(11 + X, 1, 12 + Z, "greek_isles", Direction.UP);
        o.spawner(1 + X, 1, 8 + Z, Mobs.Kind.WALKERS); o.spawner(11 + X, 1, 5 + Z, Mobs.Kind.WALKERS);
        // un boquete en la nave lateral
        int hz = r.i(5, 10), side = r.chance(.5) ? 11 : 1;
        for (int x = side - 1; x <= side + 1; x++) for (int z = hz - 2; z <= hz + 2; z++) for (int y = 4; y < 7; y++) if (Math.hypot(x - side, z - hz) + r.d() < 2.2) set(v, x, y, z, "air");
        for (int z = hz - 1; z <= hz + 1; z++) if (v.empty(side + X, 1, z + Z)) set(v, side, 1, z, "diorite_slab");
        Finish.connect(v);
        return v;
    }

    /** 7 x 10: una nave con bóveda, cupulita azul y espadaña en la fachada. */
    static Vox chapel(Isles.Plot p) {
        long s = p.seed(); Rand r = new Rand(s);
        Vox v = new Vox(7 + 2 * X, 18, 10 + X + Z, 0); Rooms o = new Rooms(v, r);
        box(v, s, 0, 0, 6, 8, 3);
        for (int z = 8; z < 10; z++) for (int x = 1; x < 6; x++) if (Math.hypot(x - 3, z - 7) < 2.9) for (int y = 0; y < 5; y++) if (z == 9 || Math.abs(x - 3) == 2 || y == 4) lime(v, s, x, y, z); else set(v, x, y, z, y == 0 ? "polished_diorite" : "air");
        for (int z = 1; z < 8; z++) for (int x = 1; x < 6; x++) set(v, x, 4, z, "air");
        int[] rise = {1, 2, 3, 3, 3, 2, 1};
        for (int z = 0; z <= 8; z++) for (int x = 0; x < 7; x++) for (int y = 0; y < rise[x]; y++) if (z == 0 || z == 8 || y == rise[x] - 1) lime(v, s, x, 4 + y, z); else set(v, x, 4 + y, z, "air");
        for (int z = 2; z < 8; z++) for (int x = 0; x < 7; x++) { double e = Math.hypot(x - 3, z - 5); if (e < 2.9) for (int y = 5; y < 9; y++) if (e > 1.9) { if (y > 5 || rise[x] < 2) lime(v, s, x, y, z); if (y == 7 && (x == 3 || z == 5)) set(v, x, y, z, "blue_stained_glass"); } else set(v, x, y, z, "air"); }
        dome(v, s, 3 + X, 5 + Z, 3.1, 9, 3.2, BLUE); set(v, 3, 12, 5, "smooth_quartz"); set(v, 3, 13, 5, "diorite_wall");
        for (int x = 1; x < 6; x++) for (int y = 7; y < 12; y++) if (Math.abs(x - 3) <= (y > 10 ? 0 : y > 9 ? 1 : 2)) lime(v, s, x, y, 0);
        set(v, 3, 8, 0, "air"); set(v, 3, 9, 0, "bell[attachment=ceiling]"); set(v, 3, 12, 0, "diorite_wall");
        v.door(3 + X, 1, Z, "warped_door", N, r.chance(.6), false); set(v, 3, 3, 0, "blue_concrete"); set(v, 3, 5, 0, "blue_stained_glass_pane"); o.keepOpen(3 + X, Z);
        for (int z = 3; z < 7; z += 3) for (int x : new int[]{0, 6}) set(v, x, 2, z, "blue_stained_glass_pane");
        for (int z = 2; z < 6; z += 2) for (int x : new int[]{1, 5}) if (r.chance(.8)) set(v, x, 1, z, "birch_stairs[facing=north]");
        set(v, 3, 1, 8, "smooth_quartz_slab[type=top]"); set(v, 3, 2, 8, "white_candle[candles=2]");
        o.loot(1 + X, 1, 7 + Z, r.chance(.6) ? "greek_isles" : "church", Direction.UP); if (r.chance(.4)) o.spawner(5 + X, 1, 7 + Z, Mobs.Kind.WALKERS);
        Finish.connect(v);
        return v;
    }

    /** 9 x 5: campanario calado, como una espadaña enorme que se estrecha hacia un aro. h = alto. */
    static Vox bell(Isles.Plot p, int h) {
        long s = p.seed(); boolean big = h > 18;
        Vox v = new Vox(9 + 2 * X, h + 8, 5 + X + Z, 0);
        int b0 = (int) (h * .46), b1 = (int) (h * .66);
        for (int y = 0; y <= h; y++) {
            double t = y / (double) h, q = t < .3 ? 4 : t < .7 ? 4 - (t - .3) * 3.6 : t < .74 ? 3 : 2.2 - (t - .74) * 4;
            for (int x = 0; x < 9; x++) for (int z = 0; z < 5; z++) {
                int a = Math.abs(x - 4);
                if (a > Math.round(q) || (z == 0 || z == 4) && (y > h * .16 || y > 3 && a > 3)) continue;
                boolean gate = a <= 1 && y > 0 && y < 5 + (a == 0 ? 1 : 0), hole = a <= 1 && y >= b0 && y < b1 + (a == 0 ? 1 : 0), eye = a == 0 && y > h * .8 && y < h * .8 + 3 && big;
                if (gate || hole || eye) set(v, x, y, z, "air"); else if (y == b0 - 1 && a <= 1) set(v, x, y, z, "smooth_quartz"); else lime(v, s, x, y, z);
            }
        }
        set(v, 4, b1, 2, "bell[attachment=ceiling,facing=north]"); for (int x : new int[]{3, 5}) set(v, x, b0, 2, "warped_fence");
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) { double e = Math.hypot(a, b), m = big ? 2.6 : 1.6; if (e < m && e > m - 1.15) lime(v, s, 4 + a, h + (big ? 3 : 2) + b, 2); }
        Finish.connect(v);
        return v;
    }

    private GreekChurch() {}
}
