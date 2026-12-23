package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Aviones de pasajeros de 54 de largo y 49 de envergadura, con cabina e interior transitables, y aparatos pequeños. Morro al norte. */
final class Plane {
    static final int SX = 49, SZ = 56, C = 24, LEN = 54;
    /** Altura del eje sobre el suelo con el tren sacado: el piso de la cabina queda a 6, como la segunda planta de la terminal. */
    static final int UP = 8;
    private static final Direction N = Direction.NORTH, E = Direction.EAST, W = Direction.WEST;
    private static final String[][] PAINT = {{"blue_concrete", "blue"}, {"red_concrete", "red"}, {"orange_concrete", "orange"}, {"cyan_concrete", "cyan"}, {"green_concrete", "green"}, {"purple_concrete", "purple"}};

    private Plane() {}

    private static double rad(double z) { return z < 0 || z > LEN - 1 ? -1 : z < 8 ? 4.4 * Math.sqrt(1 - (8 - z) * (8 - z) / 72.) : z > 38 ? 4.4 - (z - 38) * .235 : 4.4; }

    /** El eje sube hacia la cola, como la panza de verdad. */
    private static double lift(double z) { return z > 38 ? (4.4 - rad(z)) * .8 : 0; }

    private static boolean in(int x, int y, int z) { return Math.hypot(x, y - lift(z)) <= rad(z); }

    /** Fuselaje entre las secciones a y b, con el eje en (cx, cy) y el morro en z0. wings: 1 = la del oeste, 2 = la del este. */
    private static void body(Vox v, Rand r, long s, String[] p, int cx, int cy, int z0, int a, int b, int wings, boolean fin, double holes) {
        String band = p[0], seat = "create:" + p[1] + "_seat|spruce_slab";
        Rooms m = new Rooms(v, r);
        B.Mix skin = B.mix("white_concrete*9,light_gray_concrete");
        for (int side = -1; side <= 1; side += 2) if ((wings & (side < 0 ? 1 : 2)) != 0) wing(v, s, p, cx, cy, z0, side);
        for (int z = a; z <= b; z++) for (int x = -5; x <= 5; x++) for (int y = -5; y <= 7; y++) {
            if (!in(x, y, z)) continue;
            boolean shell = !in(x - 1, y, z) || !in(x + 1, y, z) || !in(x, y - 1, z) || !in(x, y + 1, z) || !in(x, y, z - 1) || !in(x, y, z + 1);
            BlockState k;
            if (shell) {
                double h = Noise.n3(s, (cx + x) * .3, y * .3, z * .3);
                k = h > 1 - holes ? B.AIR : z < 5 && y >= 1 && y <= 2 ? B.s("gray_stained_glass") : z > 44 ? B.s(band) : y == -1 ? B.s(band) : y == 0 && z > 9 && z < 42 && z % 2 == 0 ? B.s("light_blue_stained_glass") : skin.at(s, x, y, z);
            } else k = y == -2 ? B.s(Math.abs(x) == 0 ? "gray_wool" : "light_gray_wool") : y < -2 ? r.chance(.5) ? B.s(r.pick("brown_wool", "gray_wool", "create:cardboard_block|composter")) : B.AIR : B.AIR;
            v.set(cx + x, cy + y, z0 + z, k);
        }
        int f = cy - 1;
        for (int z = a; z <= b; z++) {
            int w = z0 + z;
            if (z >= 12 && z <= 35 && z % 2 == 0) for (int x = -3; x <= 3; x++) if (x != 0 && (z > 17 || Math.abs(x) == 2) && v.empty(cx + x, f, w) && !v.empty(cx + x, f - 1, w) && r.chance(.82)) v.set(cx + x, f, w, seat);
            if (z > 11 && z < 36 && z % 2 == 1) for (int x : new int[]{-3, 3}) if (r.chance(.1)) Yard.bag(v, m, r, cx + x, f, w, "plane");
            if (z == 7 || z == 11 || z == 37 || z == 43) for (int x = -4; x <= 4; x++) for (int y = -1; y <= 4; y++) if (in(x, y, z) && v.empty(cx + x, cy + y, w) && !(x == 0 && y < 2)) v.set(cx + x, cy + y, w, "light_gray_concrete");
        }
        if (a < 5 && b > 10) { // cabina de mando y cocina delantera
            for (int x = -2; x <= 2; x++) if (!v.solid(cx + x, f, z0 + 2)) v.set(cx + x, f, z0 + 2, x == 0 ? "create:controls[facing=north]|observer" : "polished_blackstone_slab[type=top]");
            for (int x = -1; x <= 1; x += 2) v.set(cx + x, f, z0 + 4, "create:black_seat|dark_oak_slab");
            m.loot(cx + 2, f, z0 + 5, "electronics", W);
            v.set(cx + 3, f, z0 + 8, B.f("smoker", W)); m.loot(cx + 3, f, z0 + 9, "food", W);
            door(v, cx - 4, cy, z0 + 9); door(v, cx + 4, cy, z0 + 9);
            Yard.put(v, cx + 4, f, z0 + 9, "iron_bars"); Yard.put(v, cx + 4, f, z0 + 10, "iron_bars");
        }
        if (b >= 24 && a < 20) for (int side = -1; side <= 1; side += 2) { v.set(cx + 4 * side, f, z0 + 24, B.AIR); v.set(cx + 4 * side, f + 1, z0 + 24, B.AIR); v.set(cx + 3 * side, f, z0 + 24, B.AIR); m.keepOpen(cx + 4 * side, z0 + 24); }
        if (b > 44) { // aseos, cocina y botín del fondo
            v.set(cx - 2, f, z0 + 39, B.f("quartz_stairs", W)); v.set(cx + 2, f, z0 + 39, "water_cauldron[level=1]"); v.set(cx + 2, f, z0 + 41, B.f("smoker", W));
            m.loot(cx - 2, f, z0 + 42, "plane", E); m.loot(cx + 1, f, z0 + 44, "plane", N); m.loot(cx - 1, f, z0 + 45, "medicine", N);
            m.spawner(cx + 2, f, z0 + 40, Mobs.Kind.SPECIAL);
        }
        if (b > 20 && a < 14) { m.spawner(cx - 3, f, z0 + 15, Mobs.Kind.WALKERS); m.loot(cx + 3, f, z0 + 12, "plane", W); }
        if (b > 32 && a < 40) m.spawner(cx + 3, f, z0 + (a > 25 ? 38 : 31), Mobs.Kind.WALKERS);
        if (fin) {
            for (int h = 0; h <= 11; h++) for (int z = 41 + h * 4 / 5; z <= 52 + h / 4; z++) if (v.empty(cx, cy + 3 + h, z0 + z)) v.set(cx, cy + 3 + h, z0 + z, h > 7 || h % 4 == 3 ? "white_concrete" : band);
            for (int side = -1; side <= 1; side += 2) for (int x = 1; x <= 10; x++) for (int z = 45 + x / 2; z <= 52; z++) if (v.empty(cx + x * side, cy + 3, z0 + z)) v.set(cx + x * side, cy + 3, z0 + z, z == 52 ? "smooth_quartz_slab" : "white_concrete");
        }
    }

    /** Hueco de puerta de dos de largo en el costado. */
    private static void door(Vox v, int x, int cy, int z) { v.fill(x, cy - 1, z, x, cy + 1, z + 1, B.AIR); }

    private static void wing(Vox v, long s, String[] p, int cx, int cy, int z0, int side) {
        for (int x = 3; x <= 24; x++) {
            int a = 17 + (x - 3) * 11 / 20, b = 31 + x / 6, y = cy - 3 + (x > 15 ? 1 : 0);
            for (int z = a; z <= b; z++) {
                if (Rand.at(s, x * side, 5, z) < .02) continue;
                v.set(cx + x * side, y, z0 + z, z == a ? "light_gray_concrete" : z == b ? "smooth_quartz_slab[type=top]" : x % 6 == 0 ? "light_gray_concrete" : "white_concrete");
                if (x < 8 && z > a && z < b) v.set(cx + x * side, y - 1, z0 + z, "light_gray_concrete");
            }
            if (x == 24) for (int k = 1; k < 4; k++) for (int z = a + 1 + k; z <= b; z++) v.set(cx + x * side, y + k, z0 + z, p[0]);
        }
        engine(v, cx + 11 * side, cy - 5, z0 + 16, p[0]);
    }

    /** Motor de 8 de largo con el eje en (x,y). */
    private static void engine(Vox v, int x, int y, int z, String band) {
        for (int k = 0; k < 8; k++) for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
            double d = Math.hypot(a, b);
            if (d > (k > 5 ? 1.5 : 2.3) || y + b < 0) continue;
            if (d > 1.5 || k > 5) v.set(x + a, y + b, z + k, k == 0 ? B.s("light_gray_concrete") : k > 5 ? B.s("polished_blackstone") : B.s(k == 3 ? band : "white_concrete"));
            else if (k == 1) v.set(x + a, y + b, z + k, a == 0 && b == 0 ? B.f("create:encased_fan|polished_basalt", N) : B.s("iron_trapdoor[open=true,facing=south]"));
            else if (k > 1) v.set(x + a, y + b, z + k, "polished_basalt[axis=z]");
        }
    }

    /** Avión entero sobre sus ruedas. steps = con escaleras de embarque en la puerta delantera. */
    static Vox airliner(Rand r, boolean steps, double holes) {
        Vox v = new Vox(SX, UP + 18, SZ, 2);
        int g = v.g, cy = g + UP;
        long s = r.next();
        String[] p = PAINT[r.i(PAINT.length)];
        body(v, r, s, p, C, cy, 1, 0, LEN - 1, 3, true, holes);
        // tren de aterrizaje
        for (int[] q : new int[][]{{C, 8}, {C - 4, 28}, {C + 4, 28}}) {
            for (int a = -1; a <= 1; a += 2) for (int b = 0; b < (q[0] == C ? 1 : 2); b++) v.set(q[0] + a, g + 1, q[1] + b, "black_wool");
            v.set(q[0], g + 1, q[1], "polished_andesite");
            for (int k = g + 2; k < cy - 3; k++) Yard.put(v, q[0], k, q[1], "andesite_wall");
        }
        if (steps) { // escalera con ruedas que llega a la puerta del oeste
            for (int q = 9; q <= 12; q++) for (int a = 1; a <= 4; a++) if (q == 9 || q == 12) v.set(C - 5, g + a, q, "andesite_wall");
            Yard.stairs(v, C - 11, g, 10, E, 6, 2, "polished_andesite_stairs", "iron_bars");
            for (int q = 10; q <= 11; q++) v.set(C - 5, g + 6, q, "polished_andesite");
        }
        return v;
    }

    /** Puesto de embarque: pasarela desde la segunda planta de la terminal (al norte), el avión, si sigue allí, y los vehículos de pista. */
    static Vox gate(Rand r, Theme t, boolean here) {
        Vox v = here ? airliner(r, false, r.d(.08, .2)) : new Vox(SX, UP + 18, SZ, 2);
        int g = v.g, end = here ? 11 : 9;
        long s = r.next();
        B.Mix skin = B.mix(Yard.STEEL + "*5,light_gray_concrete");
        for (int z = 0; z <= end; z++) for (int x = C - 13; x <= C - 9; x++) for (int y = g + 6; y <= g + 10; y++) {
            boolean side = x == C - 13 || x == C - 9, slab = y == g + 6 || y == g + 10;
            v.set(x, y, z, slab ? skin.at(s, x, y, z) : side ? y == g + 8 && z % 3 != 0 && r.chance(.85) ? B.s("gray_stained_glass") : skin.at(s, x, y, z) : B.AIR);
        }
        if (here) for (int x = C - 13; x <= C - 5; x++) for (int z = 9; z <= 12; z++) for (int y = g + 6; y <= g + 10; y++) {
            boolean wall = z == 9 && x >= C - 9 || z == 12 || x == C - 13, slab = y == g + 6 || y == g + 10;
            v.set(x, y, z, slab || wall ? skin.at(s, x, y, z) : B.AIR);
        }
        for (int k = g + 1; k < g + 6; k++) for (int x = C - 12; x <= C - 10; x += 2) v.set(x, k, 8, Yard.girderUp());
        Rooms m = new Rooms(v, r);
        for (int k = 0; k < 3; k++) Yard.bag(v, m, r, C - 12 + 2 * r.i(2), g + 7, 2 + 2 * k, "airport");
        // carros de equipaje, cisterna y conos
        Wrecks.park(v, r, Wrecks.truck(r, 1), here ? 2 : 20, here ? 38 : 24, r.pick(N, Direction.SOUTH));
        if (r.chance(.6)) Wrecks.park(v, r, Wrecks.truck(r, 0), 36, 1, N);
        for (int k = 0, x = 14 + r.i(3), z = 40; k < 3; k++, z += 4) if (v.empty(x, g + 1, z) && v.empty(x + 1, g + 1, z + 1)) for (int a = 0; a < 2; a++) for (int b = 0; b < 3; b++) {
            v.set(x + a, g + 1, z + b, "smooth_stone_slab[type=top]"); if (r.chance(.7)) Yard.bag(v, m, r, x + a, g + 2, z + b, "airport");
        }
        m.spawner(here ? 30 : 12, g + 1, 47, Mobs.Kind.WALKERS);
        return Yard.done(v, r, t, false, .3);
    }

    /** Avión que tomó tierra sin ruedas y se partió: el morro, la cola más atrás y torcida, un ala suelta, surco quemado y fuego. */
    static Vox broken(Rand r, Theme t) {
        int w = 56, d = 74, cx = 24;
        Vox v = new Vox(w, 24, d, 3);
        int g = v.g, cy = g + 3;
        long s = r.next();
        String[] p = PAINT[r.i(PAINT.length)];
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            double q = Math.abs(x - cx - Math.max(0, z - 34) * .2) / 8. + Math.max(0, 6 - z) * .15 + Noise.fbm(s, x * .14, z * .14) * 1.3;
            if (q < 1.15) v.set(x, g, z, B.mix("coarse_dirt*3,gravel*2,cobbled_deepslate*2,blackstone,magma_block").at(s, x, 0, z));
        }
        body(v, r, s, p, cx, cy, 2, 0, 33, 1, false, .22);
        body(v, r, s ^ 3, p, cx + 9, cy, 18, 36, LEN - 1, 0, true, .22);
        // bordes rasgados: el corte no es un plano
        for (int[] q : new int[][]{{cx, 35, -1}, {cx + 9, 54, 1}}) for (int x = -5; x <= 5; x++) for (int y = -4; y <= 5; y++) for (int k = 0, n = (int) (Noise.n2(s ^ q[1], x * .6, y * .6) * 5); k < n; k++) { if (y > -2 || k == 0) v.set(q[0] + x, cy + y, q[1] + k * q[2], B.AIR); }
        v.fill(cx + 8, cy - 1, 52, cx + 10, cy + 1, 58, B.AIR); // el paso a la cola queda libre
        // el ala del este, arrancada y clavada más atrás
        for (int k = 0; k < 17; k++) for (int z = 0; z < 9 - k / 3; z++) if (r.chance(.93)) v.set(cx + 14 + k, g + 1 + (k > 11 ? 1 : 0), 24 + k / 2 + z, z == 0 ? "light_gray_concrete" : "white_concrete");
        engine(v, cx + 14, g + 2, 44, p[0]);
        Rooms m = new Rooms(v, r);
        for (int k = 0; k < 60; k++) {
            int x = cx + r.i(-10, 20), z = 36 + r.i(-6, 22);
            if (!v.in(x, g + 1, z) || !v.empty(x, g + 1, z) || Math.abs(x - cx - 9) < 2 && z > 48) continue;
            if (k < 6) m.loot(x, g + 1, z, "plane"); else if (k < 12) { v.set(x, g, z, "netherrack"); v.set(x, g + 1, z, "campfire[lit=true]"); }
            else v.set(x, g + 1, z, r.pick("white_concrete", "light_gray_concrete", "iron_bars", "light_gray_wool", "create:" + p[1] + "_seat|gray_wool", "skeleton_skull", "brown_wool", "white_carpet", "iron_trapdoor"));
        }
        for (int[] q : new int[][]{{cx - 3, 40}, {cx + 5, 46}}) { v.set(q[0], g, q[1], "hay_block"); v.set(q[0], g + 1, q[1], "campfire[lit=true,signal_fire=true]"); }
        m.spawner(cx + 1, g + 1, 42, Mobs.Kind.WALKERS); m.spawner(cx + 5, g + 1, 50, Mobs.Kind.SPECIAL);
        return Yard.done(v, r, t, false, .35);
    }

    /** Avioneta de 13x11. */
    static Vox light(Rand r) {
        Vox v = new Vox(13, 8, 11, 0);
        String c = PAINT[r.i(PAINT.length)][0];
        v.fill(5, 2, 1, 7, 2, 5, "white_concrete"); v.fill(6, 2, 2, 6, 2, 4, "light_gray_concrete");
        v.fill(5, 3, 2, 7, 3, 4, "light_blue_stained_glass"); v.set(6, 3, 3, "create:black_seat|air"); v.set(5, 3, 3, B.AIR);
        v.fill(0, 4, 2, 12, 4, 3, "white_concrete"); v.fill(0, 4, 2, 0, 4, 3, c); v.fill(12, 4, 2, 12, 4, 3, c);
        v.fill(6, 2, 6, 6, 2, 9, "white_concrete"); v.fill(6, 3, 5, 6, 3, 6, "white_concrete"); v.fill(6, 3, 9, 6, 4, 10, c);
        v.fill(4, 2, 9, 8, 2, 10, "smooth_quartz_slab");
        v.set(6, 2, 0, "grindstone[face=wall,facing=north]"); v.set(5, 1, 2, "black_wool"); v.set(7, 1, 2, "black_wool"); v.set(6, 1, 8, "andesite_wall");
        return v;
    }
}
