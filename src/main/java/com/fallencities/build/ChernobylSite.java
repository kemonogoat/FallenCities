package com.fallencities.build;

import static com.fallencities.build.ChernobylUnits.*;
import static com.fallencities.build.Nuclear.*;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Lo que rodea a los bloques de {@link Chernobyl}: el arco, la torre sin acabar, las obras del 5 y el 6 y el cementerio de máquinas. */
final class ChernobylSite {
    private ChernobylSite() {}

    /* ---------- el arco ---------- */

    static final int AW = 96, AD = 128;
    /** Medio vano y altura de la cáscara, y de la cercha de dentro. */
    private static final double A = 63.4, H = 62, IA = 60, IH = 55, P = 2.25;

    private static double at(double a, double h, double dz) { double t = 1 - Math.pow(Math.min(1, Math.abs(dz) / a), P); return h * Math.pow(t, 1 / P); }

    /** Nave en arco de 96 de largo, liso por fuera y con cerchas por dentro. El extremo oeste tiene el portón; en el este entran los edificios. */
    static Vox arch(Rand r) {
        int g = 2, w = AW, d = AD;
        double c = (d - 1) / 2.;
        Vox v = new Vox(w, g + 68, d, g);
        long s = r.next();
        B.Mix plate = B.mix("createdeco:iron_sheet_metal|smooth_stone"), seam = B.mix("smooth_stone"), end = plate;
        BlockState frame = B.s(STEEL), web = B.s("polished_deepslate_wall"), slab = B.s("smooth_stone_slab");
        v.fill(0, 0, 0, w - 1, 0, d - 1, "stone"); v.fill(0, 1, 0, w - 1, 1, d - 1, "stone");
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix("light_gray_concrete*14,andesite*3,light_gray_concrete_powder"), s);
        for (int z = 0; z < d; z++) {
            double dz = z - c, o = at(A, H, dz), in = Math.abs(dz) < A - 2 ? at(A - 2, H - 2, dz) : 0;
            int top = (int) Math.floor(o);
            for (int x = 0; x < w; x++) {
                boolean rib = x % 12 == 0 || x == w - 1;
                for (int y = 1; y < o; y++) {
                    boolean skin = y > in;
                    if (skin) v.set(x, g + y, z, (x % 4 == 0 ? seam : plate).at(s, x, y, z));
                    else if (x > 0 && x < w - 1) v.set(x, g + y, z, B.AIR);
                    else if (x == w - 1 || Math.abs(dz) > 23.6 || y > 24) v.set(x, g + y, z, y == 25 && Math.abs(dz) < 25 || Math.abs(dz) < 25 && y < 26 ? B.s("yellow_concrete") : z % 8 == 0 || y % 12 == 0 ? frame : end.at(s, x, y, z)); // testeros
                    else v.set(x, g + y, z, B.AIR);
                }
                if (o - top > .35 && o - top < .75 && Math.abs(dz) < 48) v.set(x, g + top + 1, z, slab);
                else if (o - top >= .75) v.set(x, g + top + 1, z, (x % 4 == 0 ? seam : plate).at(s, x, top, z));
                if (rib && x > 0 && x < w - 1) { // cercha: cordón interior y montantes hasta la cáscara
                    double lo = Math.abs(dz) < IA ? at(IA, IH, dz) : 0, next = Math.abs(dz) + 1 < IA ? at(IA, IH, Math.abs(dz) + 1) : 0;
                    for (int y = Math.max(1, (int) Math.min(lo, next)); y <= lo; y++) v.set(x, g + y, z, frame);
                }
            }
        }
        // celosía entre los dos cordones y correas a lo largo
        int n = 34;
        for (int x = 12; x < w - 1; x += 12) for (int k = 0; k < n; k++) {
            double t0 = Math.PI * (k + .5) / n, t1 = Math.PI * (k + 1.5) / n;
            boolean out = (k & 1) == 0;
            double[] a = on(out ? A - 2 : IA, out ? H - 2 : IH, t0), b = on(out ? IA : A - 2, out ? IH : H - 2, t1);
            int z0 = (int) Math.round(c + a[0]), y0 = (int) Math.round(a[1]);
            for (int q = 0; q <= 28; q++) { int z = (int) Math.round(c + a[0] + (b[0] - a[0]) * q / 28), y = (int) Math.round(a[1] + (b[1] - a[1]) * q / 28); if (z0 != z && y0 != y && v.empty(x, g + y0, z)) v.set(x, g + y0, z, web); if (y > 0 && v.empty(x, g + y, z)) v.set(x, g + y, z, web); z0 = z; y0 = y; }
        }
        for (int k = 1; k < 16; k++) { double[] a = on(IA, IH, Math.PI * k / 16); int z = (int) Math.round(c + a[0]), y = (int) Math.floor(at(IA, IH, a[0])); for (int x = 1; x < w - 1; x++) if (v.empty(x, g + y, z)) v.set(x, g + y, z, girder(true)); if (k % 3 == 1) for (int x = 6; x < w - 1; x += 24) if (v.empty(x, g + y - 1, z)) v.set(x, g + y - 1, z, lamp(r, .6)); }
        // zapatas y puerta de personal al norte
        for (int z0 : new int[]{0, d - 4}) for (int x = 0; x < w; x++) for (int z = z0; z < z0 + 4; z++) for (int y = 1; y <= 2; y++) v.set(x, g + y, z, B.mix(CONC).at(s, x, y, z));
        v.fill(45, g + 1, 0, 50, g + 5, 4, B.mix(CONC), s); air(v, 46, g + 1, 0, 49, g + 4, 5);
        for (int x = 45; x <= 50; x++) v.set(x, g + 5, 0, (x & 1) == 0 ? "yellow_concrete" : "black_concrete");
        decal(v, 47, g + 4, 6, "radioactive", S_);
        // dos puentes grúa colgados del techo, para desmontar el sarcófago por dentro
        int y = 47;
        double half = IA * Math.pow(1 - Math.pow(y / IH, P), 1 / P);
        for (int x0 : new int[]{14, 62}) {
            int a = (int) Math.ceil(c - half), b = (int) Math.floor(c + half);
            v.fill(x0, g + y - 1, a, x0 + 1, g + y, b, "yellow_concrete"); for (int z = a; z <= b; z += 6) v.fill(x0, g + y - 1, z, x0 + 1, g + y - 1, z, "polished_deepslate");
            int hz = x0 == 14 ? 60 : 78, down = x0 == 14 ? 26 : 5;
            v.fill(x0 - 1, g + y - 2, hz, x0 + 2, g + y - 2, hz + 3, HULL); v.fill(x0, g + y - 2 - down, hz + 1, x0, g + y - 3, hz + 1, "chain"); v.set(x0, g + y - 3 - down, hz + 1, "iron_block");
        }
        // el testero este se abre a la cubierta de ventilación: por ahí se sale al pie de la chimenea
        air(v, w - 1, g + 24, 57, w - 1, g + 26, 58); for (int z : new int[]{56, 59}) v.fill(w - 1, g + 24, z, w - 1, g + 27, z, "yellow_concrete"); v.fill(w - 1, g + 27, 57, w - 1, g + 27, 58, "yellow_concrete");
        Rooms m = new Rooms(v, r);
        m.loot(3, g + 1, 20, "industrial"); m.loot(5, g + 1, 108, "nuclear"); m.loot(20, g + 1, 10, "workshop"); m.spawner(14, g + 1, 30, Mobs.Kind.WALKERS); m.spawner(12, g + 1, 98, Mobs.Kind.SPECIAL);
        return v;
    }

    /** Punto de la curva para el ángulo t, de 0 a pi. */
    private static double[] on(double a, double h, double t) { double c = Math.cos(t), n = Math.sin(t); return new double[]{a * Math.signum(c) * Math.pow(Math.abs(c), 2 / P), h * Math.pow(n, 2 / P)}; }

    /* ---------- torre de refrigeración a medio levantar ---------- */

    static Vox cooler(Rand r, int n) {
        Vox v = tower(r, 0, n, 100);
        long s = r.next();
        int g = v.g, c = (n - 1) / 2;
        for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) {
            double a = Math.atan2(z - c, x - c), d = Math.hypot(x - c, z - c);
            int cut = g + 44 + (int) (Math.floor(Noise.n2(s, (a + 4) * 2.2, 0) * 5) * 3 - (a > 1.2 && a < 2.1 ? 12 : 0)); // por tongadas de tres
            for (int y = g + 1; y < v.sy; y++) {
                if (y > cut && !v.empty(x, y, z)) v.set(x, y, z, y <= cut + 2 && Rand.at(s, x, z) < .5 ? "iron_bars" : "air"); // esperas de la armadura
            }
            for (int y = 0; y < g + 4; y++) if (v.get(x, y, z) != null && v.get(x, y, z).getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) v.set(x, y, z, y > g ? "air" : y < g ? "coarse_dirt" : Noise.n2(s ^ 2, x * .12, z * .12) > .72 ? "water" : Rand.at(s ^ 3, x, z) < .5 ? "gravel" : "coarse_dirt"); // nunca llegó a llenarse
        }
        // andamio en espiral por fuera del lado norte
        for (int y = 3; y < 34; y += 4) for (int x = c + 16; x <= c + 24; x++) { double q = 14.6 * 84 / 52. * Math.sqrt(1 + (y - 77.) * (y - 77.) / (59.2 * 59.2)); int z = (int) Math.round(c - Math.sqrt(Math.max(0, q * q - (x - c) * (x - c)))) - 2; for (int k = 0; k < 2; k++) if (v.empty(x, g + y, z - k) && z > 1) v.set(x, g + y, z - k, "spruce_slab"); if (x % 4 == 0 && z > 1) for (int h = 1; h <= 34; h++) if (v.empty(x, g + h, z - 1)) v.set(x, g + h, z - 1, "scaffolding[distance=0,bottom=false]"); }
        Finish.settle(v, r, 0);
        return v;
    }

    /* ---------- bloques 5 y 6 ---------- */

    /** 130 x 96: el 5 con los muros a distintas alturas, el 6 apenas en pilares, el esqueleto de su nave y tres grúas que nadie desmontó. */
    static Vox site(Rand r) {
        int g = 3, w = 130, d = 96;
        Vox v = open(w, 72, d, g);
        long s = r.next();
        Arch a = new Arch(v, r);
        a.style(Arch.CONCRETE[0], Arch.F_CONCRETE[0]);
        Rooms m = a.rooms;
        B.Mix raw = B.mix("light_gray_concrete*9,andesite*4,stone"), mud = B.mix("coarse_dirt*4,gravel*3,dirt,packed_mud"), slab = B.mix("light_gray_concrete*5,andesite*4,polished_andesite*2");
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) { v.set(x, g - 1, z, "dirt"); v.set(x, g, z, Noise.fbm(s, x * .08, z * .08) > .62 ? B.s("grass_block") : mud.at(s, x, 0, z)); }
        // bloque 5
        int x0 = 6, z0 = 6, e = 53;
        v.fill(x0, g, z0, x0 + e, g, z0 + e, slab, s);
        for (int x = 0; x <= e; x++) for (int z = 0; z <= e; z++) {
            boolean out = x == 0 || z == 0 || x == e || z == e, line = x == 16 || x == 37 || z == 16 || z == 37, post = (x % 16 % 7 == 0 || x == e) && (z % 16 % 7 == 0 || z == e);
            int h = 10 + (int) (Noise.n2(s ^ 4, (x / 6) * .37, (z / 6) * .37) * 9) * 3; // tongadas de tres
            boolean door = (x == 26 || x == 27 || z == 26 || z == 27 || x % 12 == 6 && z % 12 > 3) ;
            if (out || line) for (int y = 1; y <= Math.min(h, line ? 24 : 30); y++) { if (door && y < 5) continue; if (out && y % 9 > 3 && y % 9 < 8 && (x + z) % 6 > 1) continue; v.set(x0 + x, g + y, z0 + z, raw.at(s, x, y, z)); }
            else if (post) for (int y = 1; y <= Math.min(h, 27); y++) v.set(x0 + x, g + y, z0 + z, "smooth_stone");
            if ((out || line || post) && h < 30 && Rand.at(s ^ 5, x, z) < .4) for (int y = h + 1; y < h + 3; y++) if (v.solid(x0 + x, g + y - 1, z0 + z) || y > h + 1 && !v.empty(x0 + x, g + y - 1, z0 + z)) v.set(x0 + x, g + y, z0 + z, "iron_bars");
        }
        for (int f = 1; f <= 2; f++) for (int x = 1; x < e; x++) for (int z = 1; z < e; z++) if ((x < 16 || x > 37 || z < 16 || z > 37) && Noise.n2(s ^ (6 + f), (x / 8) * .7, (z / 8) * .7) < (f == 1 ? .72 : .5) && v.empty(x0 + x, g + f * F, z0 + z)) v.set(x0 + x, g + f * F, z0 + z, slab.at(s, x, f, z));
        ring(v, x0 + 26.5, z0 + 26.5, 8.4, 10.4, g + 1, g + 15, (x, y, z) -> z > z0 + 30 && Math.abs(x - x0 - 26.5) < 2 && y < g + 5 ? B.AIR : raw.at(s, x, y, z)); // el foso que no llegó a cargarse
        a.stairs(x0 + 3, z0 + 40, g, F); v.fill(x0 + 2, g + F, z0 + 39, x0 + 8, g + F, z0 + 39, "smooth_stone"); v.fill(x0 + 5, g + F, z0 + 40, x0 + 8, g + F, z0 + 47, slab, s);
        // bloque 6: cimientos, pilares y los primeros muros
        int b0 = 70;
        v.fill(b0, g, z0, b0 + e, g, z0 + e, slab, s);
        for (int x = 1; x <= e; x += 8) for (int z = 1; z <= e; z += 8) { int h = 4 + (int) (Rand.at(s ^ 8, x, z) * 4) * 3; v.fill(b0 + x, g + 1, z0 + z, b0 + x + 1, g + h, z0 + z + 1, raw, s); v.fill(b0 + x, g + h + 1, z0 + z, b0 + x, g + h + 2, z0 + z, "iron_bars"); }
        for (int x = 0; x <= e; x++) { int h = 1 + (int) (Noise.n2(s ^ 9, x / 7 * .6, 0) * 4) * 2; if (x < 24 || x > 29) v.fill(b0 + x, g + 1, z0, b0 + x, g + h, z0, raw, s); if (x < 40) v.fill(b0, g + 1, z0 + x, b0, g + h, z0 + x, raw, s); }
        // nave de turbinas: pórticos, la mitad sin cubrir
        for (int x = 6; x <= 122; x += 9) {
            boolean up = x < 90 || Rand.at(s ^ 10, x, 0) < .4;
            int h = up ? 21 : 6 + (int) (Rand.at(s ^ 11, x, 0) * 3) * 3;
            for (int z : new int[]{65, 90}) { v.fill(x, g + 1, z, x + 1, g + h, z + 1, raw, s); if (!up) v.fill(x, g + h + 1, z, x, g + h + 2, z, "iron_bars"); }
            if (up) { v.fill(x, g + 21, 65, x, g + 21, 91, STEEL); v.fill(x, g + 19, 67, x, g + 19, 89, girder(false)); for (int z = 68; z < 90; z += 3) v.set(x, g + 20, z, POLE); }
        }
        for (int x = 6; x < 87; x++) for (int z : new int[]{65, 73, 82, 91}) if (v.empty(x, g + 21, z)) v.set(x, g + 21, z, girder(true));
        for (int x = 6; x < 60; x++) for (int z = 65; z < 92; z++) if (Noise.n2(s ^ 12, x / 9 * .8, z / 8 * .8) < .45) v.set(x, g + 22, z, B.mix(STEEL + "*4,waxed_exposed_copper").at(s, x, 0, z));
        // materiales: paneles apilados, tubos, ferralla y casetas
        for (int k = 0; k < 9; k++) { int x = 66 + (k % 3) * 20, z = 68 + (k / 3) * 7, h = r.i(1, 4); if (k == 4) continue; v.fill(x, g + 1, z, x + 8, g + h, z + 3, B.mix(k % 2 == 0 ? "light_gray_concrete*3,smooth_stone" : "smooth_stone*2,andesite"), s); }
        for (int k = 0; k < 4; k++) v.fill(61, g + 1 + k / 3, 10 + k % 3 * 2, 61, g + 1 + k / 3, 10 + k % 3 * 2, PIPE.substring(0, PIPE.indexOf('*')));
        for (int k = 0; k < 3; k++) { int z = 8 + k * 12; v.fill(62, g + 1, z, 67, g + 3, z + 9, r.pick("light_blue_terracotta", "yellow_terracotta", "green_terracotta")); air(v, 63, g + 1, z + 1, 66, g + 2, z + 8); air(v, 64, g + 1, z, 64, g + 2, z); v.fill(62, g + 2, z + 3, 62, g + 2, z + 5, "glass_pane"); m.loot(63, g + 1, z + 8, r.pick("workshop", "camp", "storage")); m.loot(66, g + 1, z + 5, r.pick("industrial", "medicine", "workshop")); if (k != 1) m.spawner(65, g + 1, z + 6, Mobs.Kind.WALKERS); }
        m.loot(x0 + 26, g + 1, z0 + 26, "nuclear"); m.loot(x0 + 6, g + F + 1, z0 + 39, "industrial"); m.loot(x0 + 45, g + 1, z0 + 45, "workshop"); m.spawner(x0 + 30, g + 1, z0 + 26, Mobs.Kind.SPECIAL); m.spawner(b0 + 30, g + 1, 78, Mobs.Kind.WALKERS); m.spawner(30, g + 1, 78, Mobs.Kind.WALKERS); m.loot(33, g + 1, 80, "storage");
        crane(v, r, 63, 57, 54, r.i(30, 40), W); crane(v, r, 124, 34, 46, r.i(28, 36), W); crane(v, r, 3, 62, 60, r.i(34, 42), E);
        Wrecks.park(v, r, Wrecks.truck(r, 0), 100, 88, E); Wrecks.park(v, r, Wrecks.truck(r, 1), 112, 66, N);
        return v;
    }

    /** Grúa torre: mástil de celosía con escala, pluma hacia f y contrapluma. */
    private static void crane(Vox v, Rand r, int cx, int cz, int h, int reach, Direction f) {
        int g = v.g, dx = f.getStepX(), dz = f.getStepZ();
        String paint = r.pick("red_concrete", "yellow_concrete", "orange_concrete");
        v.fill(cx - 2, g, cz - 2, cx + 2, g + 1, cz + 2, "smooth_stone");
        for (int y = g + 2; y <= g + h; y++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            boolean corner = x != 0 && z != 0, brace = (y - g) % 4 == 0 && (x != 0 || z != 0);
            if (x == 0 && z == 0) v.set(cx, y, cz, "ladder[facing=north]");
            else v.set(cx + x, y, cz + z, corner || brace ? B.s(paint) : z == 1 ? B.s(paint) : B.AIR);
        }
        int top = g + h;
        v.fill(cx - 1, top + 1, cz + 1, cx + 1, top + 4, cz + 1, paint); v.fill(cx - 1, top + 1, cz - 1, cx + 1, top + 1, cz + 1, CATWALK); v.set(cx, top + 1, cz, "ladder[facing=north]");
        v.fill(cx, top + 5, cz + 1, cx, top + 9, cz + 1, paint);
        // cabina, pluma de sección triangular y contrapeso
        int bx = cx + dx * 2, bz = cz + 1 + dz * 2;
        for (int k = -13; k <= reach; k++) {
            int x = cx + dx * k, z = cz + 1 + dz * k;
            for (int side = -1; side <= 1; side += 2) { int px = x + (dz != 0 ? side : 0), pz = z + (dx != 0 ? side : 0); if (Math.abs(k) > 1) v.set(px, top + 3, pz, paint); }
            if (Math.abs(k) > 1 && k % 3 == 0) v.set(x, top + 3, z, paint);
            if (k > 1 && k < reach - 2) { v.set(x, top + 5, z, paint); if (k % 3 == 0) v.set(x, top + 4, z, "iron_bars"); }
        }
        for (int k = 1; k < 13; k++) { // tirante de la pluma, con su bajada en cada escalón
            int y = top + 9 - k / 4, x = cx + dx * k, z = cz + 1 + dz * k;
            v.set(x, y, z, k % 4 == 0 ? "chain" : "chain[axis=" + (dx != 0 ? "x" : "z") + "]"); if (k % 4 == 0) v.set(x, y + 1, z, "chain");
        }
        for (int k = 10; k <= 13; k++) for (int q = -1; q <= 1; q++) v.fill(cx - dx * k + (dz != 0 ? q : 0), top + 1, cz + 1 - dz * k + (dx != 0 ? q : 0), cx - dx * k + (dz != 0 ? q : 0), top + 3, cz + 1 - dz * k + (dx != 0 ? q : 0), "gray_concrete");
        int k = reach - r.i(5, 14), len = r.i(8, h - 30 > 8 ? h - 28 : 12);
        v.fill(cx + dx * k, top + 3 - len, cz + 1 + dz * k, cx + dx * k, top + 3, cz + 1 + dz * k, "chain"); v.set(cx + dx * k, top + 2 - len, cz + 1 + dz * k, "iron_block");
        new Rooms(v, r).loot(cx + 1, top + 2, cz, "industrial");
    }

    /* ---------- cementerio de máquinas ---------- */

    /** Lo que trabajó en la limpieza y no se pudo volver a usar: filas de camiones, autobuses, blindados y helicópteros. */
    static Vox junk(Rand r, int w, int d) {
        int g = 3;
        Vox v = open(w, 14, d, g);
        long s = r.next();
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) { double n = Noise.fbm(s, x * .09, z * .09); v.set(x, g - 1, z, "dirt"); v.set(x, g, z, B.mix(n > .56 ? "grass_block*5,moss_block" : "coarse_dirt*4,gravel*2,dirt").at(s, x, 0, z)); }
        for (int k = 0; k < 3; k++) { int hw = 21, hd = 21; Vox h = Wrecks.heli(r, hw, hd).facing(r.pick(N, E, S_, W)); v.paste(h, 4 + k * 36 + r.i(8), g - h.g, d - hd - 2); }
        for (int row = 0; row < 3; row++) for (int x = 3; x < w - 6; x += 6) {
            if (r.chance(.14) || row == 1 && x > w / 2 - 5 && x < w / 2 + 5) continue;
            double k = r.d();
            Wrecks.park(v, r, row == 2 && k < .5 || k < .15 ? Wrecks.tank(r) : k < .8 ? Wrecks.truck(r, k < .55 ? 2 : r.i(2)) : Wrecks.bus(r), x + r.i(2), 1 + row * 13, r.chance(.85) ? N : S_);
        }
        Rooms m = new Rooms(v, r);
        m.spawner(w / 2, g + 1, 18, Mobs.Kind.SPECIAL); m.spawner(10, g + 1, d - 4, Mobs.Kind.WALKERS); m.loot(w / 2 + 2, g + 1, 18, "nuclear"); m.loot(w / 2 - 2, g + 1, 20, "military");
        for (int k = 0; k < 26; k++) { int x = r.i(2, w - 3), z = r.i(2, d - 3); if (v.empty(x, g + 1, z) && v.solid(x, g, z)) v.set(x, g + 1, z, r.pick("black_wool", "waxed_oxidized_cut_copper_slab", "iron_bars", "dead_bush", "polished_blackstone_slab")); }
        return v;
    }
}
