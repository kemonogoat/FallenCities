package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/**
 * Plano de una depuradora. Delante, laboratorio con su aparcamiento a la izquierda y la entrada del agua (rejas y desarenador) a la derecha; en medio, decantadores y balsas de aireación;
 * detrás, digestores y eras de fangos a un lado, y filtros, soplantes, bombas y subestación al otro. Por debajo de las calles van las galerías de tuberías, que se recorren a pie.
 */
public final class WaterPlant extends Plant {
    public static final int W = 200, D = 170;
    /** Calzadas y explanadas: {u0, v0, u1, v1}. */
    private static final int[][] ROAD = {{96, 0, 104, 163}, {6, 40, 194, 46}, {6, 108, 194, 114}, {94, 0, 106, 6}, {8, 8, 46, 36}, {20, 36, 28, 40}};
    private static final int[][] PATH = {{47, 24, 95, 26}, {105, 27, 192, 29}, {36, 47, 38, 107}, {68, 47, 70, 107}, {5, 47, 6, 107}, {71, 74, 95, 76}, {105, 72, 194, 80}, {104, 47, 106, 107}, {148, 47, 150, 107}, {5, 115, 95, 118}, {90, 131, 95, 165}, {8, 147, 95, 151}, {105, 142, 143, 145}, {105, 115, 178, 117}};
    /** Galerías: eje {u0, v0, u1, v1} y medio ancho libre. */
    private static final int[][] GALLERY = {{100, 30, 100, 155, 2}, {70, 43, 175, 43, 2}, {37, 111, 170, 111, 2}, {92, 111, 92, 117, 1}, {109, 111, 109, 118, 1}, {100, 153, 107, 153, 1}};
    /** Conductos de 2 x 2 sobre pilares: {u0, v0, u1, v1}, a siete de alto, y las bajantes de sus extremos. */
    private static final int[][] DUCT = {{36, 78, 36, 131}, {108, 26, 108, 47}, {37, 47, 109, 47}, {109, 76, 189, 76}, {148, 76, 148, 118}, {120, 142, 120, 146}}, FALL = {{36, 78}, {36, 130}, {108, 26}, {37, 47}, {109, 76}, {188, 76}, {120, 142}};
    private static final int HIGH = 6;

    private final long s;
    private final Theme th;

    public WaterPlant(long seed, Theme th) {
        s = seed ^ 0x3A7E2L; this.th = th;
        Rand r = new Rand(s);
        Direction n = Direction.NORTH;
        int k = 0, full = r.i(4), dead = r.i(4);
        for (int[] c : new int[][]{{7, 49}, {39, 49}, {7, 78}, {39, 78}}) { long q = r.next(); boolean wet = k == full || k != (full + 1) % 4 && r.chance(.6); k++; add(c[0], c[1], Waterworks.CLAR, Waterworks.CLAR, n, () -> Waterworks.clarifier(q, th, wet)); }
        k = 0;
        for (int[] c : new int[][]{{107, 50}, {151, 50}, {107, 81}, {151, 81}}) { long q = r.next(); int dry = k++ == dead ? 3 : r.i(5); add(c[0], c[1], Waterworks.BAS_W, Waterworks.BAS_D, n, () -> Waterworks.basin(q, th, dry == 3 && r(q) ? 4 : dry)); }
        long a = r.next(), b = r.next(), c = r.next(), d = r.next(), e = r.next(), f = r.next(), g = r.next(), h = r.next(), i = r.next(), j = r.next(), l = r.next(), o = r.next();
        add(52, 5, Waterworks.LAB_W, Waterworks.LAB_D, n, () -> Waterworks.lab(a, th));
        add(110, 8, Waterworks.GRIT_W, Waterworks.GRIT_D, n, () -> Waterworks.grit(b, th));
        add(161, 7, Waterworks.SCR_W, Waterworks.SCR_D, n, () -> Waterworks.screens(c, th));
        add(71, 49, Waterworks.TOW, Waterworks.TOW, n, () -> Waterworks.tower(d, th));
        add(76, 82, Waterworks.GAS, Waterworks.GAS, n, () -> Waterworks.gasholder(e, th));
        add(10, 119, Waterworks.DIG_W, Waterworks.DIG_D, n, () -> Waterworks.digesters(f, th));
        add(106, 118, Waterworks.FIL_W, Waterworks.FIL_D, n, () -> Waterworks.filters(g, th));
        add(147, 118, Waterworks.BLOW_W, Waterworks.BLOW_D, n, () -> Waterworks.blowers(h, th));
        add(179, 117, Waterworks.SILO_W, Waterworks.SILO_D, n, () -> Waterworks.silos(i, th));
        add(106, 146, Waterworks.PUMP_W, Waterworks.PUMP_D, n, () -> Waterworks.pumps(j, th));
        add(145, 141, SolarField.SUB_W, SolarField.SUB_D, n, () -> SolarField.substation(l, th));
        add(W - 20, D - 21, SolarField.YARD, SolarField.YARD, n, () -> SolarField.yard(o, th));
        for (int q = 0; q < 5; q++) { long t = r.next(); add(10 + q * 16, 152, Waterworks.BED_W, Waterworks.BED_D, n, () -> Waterworks.bed(t, th)); }
        add(100, 3, 12, 7, n, () -> Waterworks.gate(o ^ 1, th));
        // galerías: cámaras y bocas
        vault(100, 43, "NESW"); vault(100, 111, "NESW"); vault(70, 43, "NE"); vault(175, 43, "NW"); vault(37, 111, "E"); vault(170, 111, "W"); vault(100, 155, "NE");
        access(68, 24, true, true); access(173, 24, true, true); access(90, 118, false, true); access(107, 119, false, false);
        add(108, 151, Waterworks.ACC_D, Waterworks.ACC_W, Direction.WEST, () -> Waterworks.access(s ^ 77, th, false));
        // coches y árboles
        for (int q = 0; q < 9; q++) { long t = r.next(); if (r.chance(.45)) add(9 + q * 4, 9, 3, 6, r.chance(.5) ? n : Direction.SOUTH, () -> Wrecks.car(new Rand(t), (int) Math.floorMod(t, 5L))); }
        for (int[] q : new int[][]{{98, 60, 1}, {30, 41, 9}, {150, 110, 9}, {97, 126, 0}}) { long t = r.next(); if (r.chance(.75)) add(q[0], q[1], q[2] == 9 ? 12 : 3, q[2] == 9 ? 3 : 12, q[2] == 9 ? Direction.EAST : n, () -> Wrecks.truck(new Rand(t), (int) Math.floorMod(t, 3L))); }
        for (int[] q : new int[][]{{70, 95}, {84, 96}, {181, 28}, {150, 28}, {116, 29}, {44, 26}, {183, 103}}) { long t = r.next(); if (r.chance(.75)) add(q[0], q[1], 11, 11, n, () -> Waterworks.tree(t, th)); }
    }

    private static boolean r(long q) { return Math.floorMod(q, 3L) == 0; }

    private void vault(int u, int v, String ways) { int h = Waterworks.VAULT / 2; add(u - h, v - h, Waterworks.VAULT, Waterworks.VAULT, Direction.NORTH, () -> Waterworks.vault(s ^ u * 31L + v, th, ways)); }

    /** down = se baja hacia el sur. */
    private void access(int u, int v, boolean down, boolean hut) { add(u, v, Waterworks.ACC_W, Waterworks.ACC_D, down ? Direction.SOUTH : Direction.NORTH, () -> Waterworks.access(s ^ u * 37L + v, th, hut)); }

    private static boolean any(int[][] l, int u, int v) { for (int[] q : l) if (in(u, v, q[0], q[1], q[2], q[3])) return true; return false; }

    @Override public void column(int u, int v, Put p) {
        double n = Noise.fbm(s, u * .06, v * .06), c = Noise.fbm(s ^ 2, u * .2, v * .2), k = Rand.at(s, u, v);
        boolean road = any(ROAD, u, v), edge = u < 3 || v < 3 || u >= W - 3 || v >= D - 3;
        if (road) {
            boolean park = in(u, v, 8, 8, 46, 36), line = park ? (v <= 15 || v >= 30) && u % 4 == 0 : u == 100 && v % 6 < 3 && v > 8 || (v == 43 || v == 111) && u % 6 < 3 && Math.abs(u - 100) > 5;
            p.set(0, c > .72 ? B.mix("gravel*3,coarse_dirt*2").at(s, u, 0, v) : line && k < .85 ? B.s(park ? "white_concrete" : "yellow_concrete") : B.mix(LaunchControl.ASPHALT).at(s, u, 0, v));
        } else if (!edge && any(PATH, u, v)) p.set(0, B.mix(c > .7 ? "coarse_dirt*3,gravel*2,moss_block" : "smooth_stone*6,andesite,stone").at(s, u, 0, v));
        else if (th == Theme.DRY) { p.set(0, B.mix("coarse_dirt*4,sand*3,gravel,packed_mud").at(s, u, 0, v)); if (k < .03) p.set(1, B.s("dead_bush")); }
        else {
            p.set(0, B.s(n > .66 ? "coarse_dirt" : "grass_block"));
            if (c > .8 && k > .5) p.set(1, B.s("oak_leaves[persistent=true]")); else if (k < .1 + n * .4) p.set(1, B.s(k < .015 ? "oxeye_daisy" : k < .05 ? "fern" : "short_grass"));
        }
        if (!edge) { gallery(u, v, p); ducts(u, v, road, p); }
    }

    /** Galería: suelo a -8, cuatro de alto y muros de uno. En las anchas, tubos a los dos lados y tres de paso en medio. */
    private void gallery(int u, int v, Put p) {
        int inside = 0, pipe = 0; boolean wall = false;
        for (int[] g : GALLERY) {
            int h = g[4];
            if (in(u, v, g[0] - h, g[1] - h, g[2] + h, g[3] + h)) { inside++; int off = g[0] == g[2] ? Math.abs(u - g[0]) : Math.abs(v - g[1]); if (h == 2 && off == 2) pipe++; }
            else if (in(u, v, g[0] - h - 1, g[1] - h - 1, g[2] + h + 1, g[3] + h + 1)) wall = true;
        }
        if (inside == 0 && !wall) return;
        for (int h = -9; h < -1; h++) p.set(h, h < -7 || h > -4 || inside == 0 ? B.mix(Waterworks.WALL).at(s, u, h, v) : B.AIR);
        if (inside == 0) return;
        double k = Rand.at(s ^ 21, u, v);
        if (inside == 1 && pipe == 1) { // dos tubos y su soporte
            int at = u + v; for (int h : new int[]{-6, -4}) p.set(h, at % 9 == 4 ? B.s("polished_deepslate") : B.mix(Waterworks.PIPE).at(s, u, h, v));
            if (at % 9 == 4) { p.set(-7, B.s("polished_deepslate_wall")); p.set(-5, B.s("polished_deepslate_wall")); }
        } else if (k < .1) p.set(-7, B.s(k < .06 ? "moss_carpet" : "brown_carpet"));
        if (pipe == 0 && (u + v) % 11 == 0 && k > .3) p.set(-3, B.s("redstone_lamp"));
    }

    private void ducts(int u, int v, boolean road, Put p) {
        for (int[] d : DUCT) {
            boolean along = d[0] != d[2]; if (!in(u, v, d[0], d[1], d[2] + (along ? 0 : 1), d[3] + (along ? 1 : 0))) continue;
            int q = along ? u - d[0] : v - d[1];
            for (int h = 0; h < 2; h++) p.set(HIGH + h, q % 7 == 3 ? B.s("polished_deepslate") : B.mix(Waterworks.PIPE).at(s, u, h, v));
            if (q % 14 == 3 && !road) for (int h = 1; h < HIGH; h++) p.set(h, B.s(Works.HULL));
        }
        for (int[] d : FALL) if (in(u, v, d[0], d[1], d[0] + 1, d[1] + 1)) for (int h = 1; h < HIGH; h++) p.set(h, B.mix(Waterworks.PIPE).at(s, u, h, v));
    }

    public static Vox make(long seed, Theme th) { return new WaterPlant(seed, th).whole(W, D, 9, 44); }
}
