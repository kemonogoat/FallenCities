package com.fallencities.gen;

import com.fallencities.build.CoastHomes;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.Terrain;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;
import net.minecraft.core.Direction;

/**
 * Trazado de la ciudad costera, en el plano de su estructura (v = 0 es el mar). El puerto ocupa la esquina izquierda, a ras de la cota g; el resto sube
 * despacio en calles que siguen el terreno. A poniente del puerto, en las u negativas, la terminal de petróleo con su refinería, toda a ras de g.
 * Cada celda guarda su cota y para qué es; las casas se reparten a los dos lados de cada calle.
 */
public final class CoastPlan {
    /** Lo que la playa, el paseo y las casas se alargan a levante; y el ancho de la terminal, a poniente de u = 0. */
    static final int EAST = 72, OIL = Landmarks.OIL;
    /** Última columna + 1 de la ciudad, fondo, fila de la orilla y hondura de la dársena. */
    public static final int W = 320 + EAST, D = 280, LAND = 100, DEEP = 13;
    private static final int TW = OIL + W;
    /** Última columna y última fila de la explanada del puerto. */
    static final int PU = 155, PV = 195;
    static final byte WATER = 0, SAND = 1, QUAY = 2, PORT = 3, STREET = 4, ALLEY = 5, PLAZA = 6, YARD = 7, ROCK = 8, HOUSE = 9, WALK = 10;
    /** Calle del lateral del puerto y calle ancha que sube desde su puerta trasera. */
    static final int CU0 = 156, CU1 = 160, AV0 = 108, AV1 = 118;
    /** Plaza de la iglesia, y su sitio en ella. */
    static final int PL0 = 212, PL1 = 262, CH = 240;
    /** Paseo con arcos sobre la playa: primera columna y número de vanos de {@link #BAY}. */
    static final int ARCH = 196, BAY = 9, BAYS = 6 + EAST / BAY;
    /** Calle del faro, y desde dónde y hasta dónde va sobre el viaducto. */
    static final int LN0 = 298 + EAST, LN1 = 302 + EAST, VIA0 = 44, VIA1 = 67;
    static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, O = Direction.WEST;

    /** Casa: esquina, medidas ya giradas (con sus márgenes) y cota de su planta más baja. */
    public record Lot(int u, int v, int w, int d, int y, Direction turn, long seed, CoastHomes.Plan plan) {}

    /** Calle a lo largo de u: por dónde va, a qué cota y su medio ancho. */
    static class Way {
        final int[] mid = new int[W], lev = new int[W];
        int hw = 2, a, b;
        int hw(int u) { return hw; }
    }

    public final int[] g = new int[TW * D];
    public final byte[] k = new byte[TW * D], up = new byte[TW * D];
    /** Tablero sobre el agua (viaducto y muelle de madera): su cota, o 0. */
    public final int[] deck = new int[TW * D];
    public final List<Lot> lots = new ArrayList<>();
    /** Sitios de árboles {u, v}, de farolas y de arranque del viaducto. */
    final List<int[]> trees = new ArrayList<>(), lamps = new ArrayList<>();
    final int s, sea;
    private final Landmarks.Spot spot;
    private final long seed;
    private final Rand r;
    private final double[][] ter = new double[W / 8 + 3][D / 8 + 3];
    final Way[] way = new Way[6];

    public CoastPlan(Landmarks.Spot spot, Terrain t) {
        this.spot = spot; s = spot.g; sea = spot.sea; seed = spot.seed ^ 0xC057AL; r = new Rand(seed);
        for (int i = 0; i < ter.length; i++) for (int j = 0; j < ter[0].length; j++) {
            double q = 0;
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) { int[] p = spot.world((i - 1) * 8 + a * 14, (j - 1) * 8 + b * 14); q += t.at(p[0], p[1]); }
            ter[i][j] = q / 9;
        }
        roads();
        ground();
        blocks();
    }

    static int i(int u, int v) { return v * TW + u + OIL; }

    static boolean in(int u, int v) { return u >= -OIL && v >= 0 && u < W && v < D; }

    /** Cota de la celda; fuera del recinto, muy alta: ahí no hay cara vista. */
    int near(int u, int v) { return in(u, v) ? g[i(u, v)] : 999; }

    private double ter(int u, int v) {
        double x = u / 8. + 1, y = v / 8. + 1; int i = (int) x, j = (int) y; x -= i; y -= j;
        return (ter[i][j] * (1 - x) + ter[i + 1][j] * x) * (1 - y) + (ter[i][j + 1] * (1 - x) + ter[i + 1][j + 1] * x) * y;
    }

    private static double ease(double t) { t = Math.max(0, Math.min(1, t)); return t * t * (3 - 2 * t); }

    /** Terreno de alrededor, dentro de lo que la ciudad puede seguir. */
    private double wild(int u, int v) { return Math.max(s + 2, Math.min(s + 14, ter(u, v))); }

    /** Cota que se busca en (u,v): una loma suave que da al mar y que por detrás y por los lados se funde con el terreno. */
    private double hill(int u, int v) {
        double mid = 236 + EAST / 2.;
        double h = u < CU0 ? s + 2 + Math.max(0, v - PV) * .06 : s + 4 + Math.max(0, v - 128) * .035 + 3 * Math.exp(-(u - mid) * (u - mid) / 7200 - (v - 214.) * (v - 214) / 1500);
        double t = wild(u, v), w = v < 200 ? 0 : Math.max(ease((v - 224) / 52.), ease((u - 290 - EAST) / 30.));
        h = Math.max(h, Math.min(t, h + 3));
        return h + (t - h) * w;
    }

    /* ---------- calles ---------- */

    /** Cotas a lo largo de una línea: desde un punto fijo, un bloque cada gap como mucho y nunca en los llanos. */
    private static void walk(int[] lev, int a, int b, int from, int level, boolean[] flat, int gap, java.util.function.IntToDoubleFunction aim) {
        lev[from] = level;
        for (int d = -1; d <= 1; d += 2) for (int u = from + d, l = level, n = gap; u >= a && u <= b; u += d) {
            double q = aim.applyAsDouble(u) - l;
            if (++n > gap && Math.abs(q) >= 1 && !flat[u] && !flat[u - d]) { l += q > 0 ? 1 : -1; n = 1; }
            lev[u] = l;
        }
    }

    private final int[] lane = new int[D], side = new int[D];
    private final List<int[]> alleys = new ArrayList<>(); // {banda, u}
    private static final int[] BASE = {131, 160, 187, 214, 241, 268};
    private static final int KP = 104;
    private final Way kp = new Way();

    private void roads() {
        long sd = r.next();
        for (int k = 0; k < 6; k++) {
            final int q = k;
            Way w = way[k] = q == 0 ? new Way() { @Override int hw(int u) { return u < 252 + EAST ? 4 : 2; } } : new Way();
            w.a = k < 3 ? CU0 : 0; w.b = k == 0 ? 312 + EAST : W - 1;
            for (int u = 0; u < W; u++) {
                double e = (Noise.n2(sd, u / 46., 0) - .5) * 9 * (k == 0 ? ease((u - 170) / 20.) * ease((262 + EAST - u) / 20.) * .6 : u < CU0 ? .7 : 1);
                w.mid[u] = BASE[k] + (int) Math.round(e);
            }
        }
        // callejones: en cada banda, en sitios distintos a los de la de abajo
        for (int k = 0; k < 5; k++) {
            if (k >= 3) for (int u = 24 + (k & 1) * 16 + r.i(8); u < 96; u += r.i(36, 46)) alleys.add(new int[]{k, u});
            if (k >= 3) alleys.add(new int[]{k, 134 + (k & 1) * 6});
            if (k == 3) { alleys.add(new int[]{k, PL0 - 4}); alleys.add(new int[]{k, PL1 + 2}); alleys.add(new int[]{k, 296 + r.i(8)}); alleys.add(new int[]{k, 340 + r.i(8)}); alleys.add(new int[]{k, 180 + r.i(6)}); continue; }
            for (int u = 188 + (k % 2) * 18 + r.i(8); u < 308 + EAST; u += r.i(38, 48)) alleys.add(new int[]{k, u});
        }
        boolean[][] flat = new boolean[6][W + 1];
        for (int[] a : alleys) for (int k = a[0]; k <= a[0] + 1; k++) for (int u = a[1] - 1; u <= a[1] + 3; u++) flat[k][u] = true;
        for (int k = 0; k < 6; k++) { if (k < 4) for (int u = CU0 - 1; u <= CU1 + 1; u++) flat[k][u] = true; if (k > 2) for (int u = AV0 - 1; u <= AV1 + 1; u++) flat[k][u] = true; }
        for (int u = PL0 - 1; u <= PL1 + 1; u++) flat[3][u] = true;
        for (int u = 150; u <= 170; u++) flat[5][u] = true;
        for (int u = LN0 - 1; u <= LN1 + 1; u++) flat[0][u] = true;
        boolean[] fv = new boolean[D + 1];
        for (int k = 0; k < 4; k++) for (int v = way[k].mid[158] - way[k].hw(158) - 1; v <= way[k].mid[158] + way[k].hw(158) + 1; v++) fv[v] = true;
        java.util.function.IntBinaryOperator most = (k, u) -> (int) wild(u, 268) + (5 - k) * 10;
        walk(side, 97, D - 1, way[0].mid[158], s, fv, 2, v -> v < 136 ? s : Math.min(hill(170, Math.min(v, 214)), most.applyAsInt(3, 158)));
        walk(way[0].lev, CU0, W - 1, 158, s, flat[0], 2, u -> u < 172 ? s : u < 246 + EAST ? s + 5 : s + 7);
        for (int k = 1; k < 4; k++) {
            final int q = k; int[] low = way[k - 1].lev;
            walk(way[k].lev, way[k].a, W - 1, 158, side[way[k].mid[158]], flat[k], 3, u -> {
                double h = Math.min(hill(u, way[q].mid[u]), most.applyAsInt(q, u));
                if (u >= way[q - 1].a && u <= way[q - 1].b) h = Math.max(low[u], Math.min(low[u] + 4, h));
                return q == 3 && u < CU0 ? Math.min(h, s + 3 + Math.abs(u - 113) / 8.) : h;
            });
        }
        walk(way[5].lev, 0, W - 1, 160, spot.door, flat[5], 3, u -> hill(u, way[5].mid[u]));
        IntUnaryOperator mid = u -> { int a = way[3].lev[u], b = way[5].lev[u], h = (int) Math.round(hill(u, way[4].mid[u])), lo = Math.max(a, b) - 5, hi = Math.min(a, b) + 5; return lo > hi ? (a + b) / 2 : Math.max(lo, Math.min(hi, h)); };
        walk(way[4].lev, 0, W - 1, 160, mid.applyAsInt(160), flat[4], 3, u -> mid.applyAsInt(u));
        // promontorio: calle del faro y la calle corta que baja a la playa
        boolean[] fl = new boolean[D + 1], fk = new boolean[W + 1];
        for (int v = KP - 3; v <= KP + 3; v++) fl[v] = true;
        int v0 = way[0].mid[300 + EAST];
        for (int v = v0 - 3; v < D; v++) fl[v] = true;
        walk(lane, 28, v0, v0, way[0].lev[300 + EAST], fl, 2, v -> v > VIA1 ? s + 7 : s + 5);
        kp.hw = 1; kp.a = 254 + EAST; kp.b = LN0 - 1;
        java.util.Arrays.fill(kp.mid, KP);
        walk(kp.lev, 254 + EAST, 300 + EAST, 300 + EAST, lane[KP], fk, 3, u -> s + 7);
    }

    /* ---------- relieve ---------- */

    private void put(int u, int v, int y, byte kind) { if (in(u, v)) { g[i(u, v)] = y; k[i(u, v)] = kind; } }

    private void ground() {
        for (int u = -OIL; u < W; u++) for (int v = 0; v < D; v++) {
            if (u <= PU && v >= LAND && (v <= PV || u < 0)) { put(u, v, s, PORT); continue; }
            if (u >= CU0 && v >= way[0].mid[u] + 1 || v > PV) { // entre dos calles, a la cota de la más baja
                int q = 5;
                while (q > 0 && v < way[q].mid[u]) q--;
                int y = q == 5 ? way[5].lev[u] : Math.min(way[q + 1].lev[u], q < 3 && u < CU0 ? s : way[q].lev[Math.min(u, way[q].b)]);
                put(u, v, y, YARD);
                continue;
            }
            front(u, v);
        }
        for (Way w : way) paint(w, STREET);
        paint(kp, STREET);
        // calle del costado del puerto
        for (int v = way[0].mid[158]; v < way[3].mid[158]; v++) for (int u = CU0; u <= CU1; u++) { put(u, v, side[v], STREET); if (side[v + 1] > side[v]) up[i(u, v)] = 1; else if (side[v - 1] > side[v]) up[i(u, v)] = 3; }
        for (int u = PL0; u <= PL1; u++) for (int v = way[3].mid[u] + 3; v < way[4].mid[u] - 2; v++) put(u, v, way[3].lev[u], PLAZA);
        for (int[] a : alleys) stairs(a[1], a[1] + 2, way[a[0]].mid[a[1] + 1] + way[a[0]].hw(a[1] + 1) + 1, way[a[0] + 1].mid[a[1] + 1] - 3, way[a[0]].lev[a[1] + 1], way[a[0] + 1].lev[a[1] + 1], ALLEY);
        stairs(AV0, AV1, PV, way[3].mid[113] - 3, s, way[3].lev[113], STREET);
        for (int q = 3; q < 5; q++) stairs(AV0, AV1, way[q].mid[113] + 3, way[q + 1].mid[113] - 3, way[q].lev[113], way[q + 1].lev[113], STREET);
        for (int v = way[5].mid[160]; v < D; v++) for (int u = 154; u <= 166; u++) put(u, v, spot.door, STREET);
        // calle del faro: en tierra hasta el viaducto y otra vez en el islote
        for (int v = 31; v < way[0].mid[300 + EAST]; v++) for (int u = LN0; u <= LN1; u++) {
            byte st = (byte) (lane[v + 1] > lane[v] ? 1 : lane[v - 1] > lane[v] ? 3 : 0);
            if (v > VIA0 && v < VIA1) { deck[i(u, v)] = lane[v]; up[i(u, v)] = st; } else { put(u, v, lane[v], STREET); up[i(u, v)] = st; }
        }
        // bajadas a la playa: dos del paseo y la de la calle corta
        for (int b : STAIRS) {
            int c = ARCH + b * BAY + 1, y = way[0].lev[c + 1], e = way[0].mid[c + 1] - 5;
            for (int n = 0; n < y - s; n++) for (int u = c; u <= c + 2; u++) { put(u, e - n, y - 1 - n, ALLEY); up[i(u, e - n)] = 1; }
        }
        for (int n = 0; n < kp.lev[254 + EAST] - s + 2; n++) for (int v = KP - 1; v <= KP + 1; v++) { put(253 + EAST - n, v, kp.lev[254 + EAST] - 1 - n, ALLEY); up[i(253 + EAST - n, v)] = 2; }
        // dos muelles de madera
        for (int b = 0; b <= EAST; b += EAST) {
            for (int v = 66; v < 110; v++) for (int u = 214; u <= 216; u++) deck[i(u + b, v)] = s - 1;
            for (int u = 205; u <= 225; u++) for (int v = 66; v <= 68; v++) deck[i(u + b, v)] = s - 1;
        }
    }

    /** Vanos del paseo por los que baja una escalera a la playa. */
    static final int[] STAIRS = {3, 3 + EAST / BAY};

    /** Muelle de la lonja, playa, cala, promontorio e islote del faro. */
    private void front(int u, int v) {
        int edge = way[0].mid[Math.max(CU0, Math.min(u, 312 + EAST))];
        if (u >= CU0 && u <= 181 && v >= 97) { put(u, v, s, QUAY); return; }
        double port = sea - DEEP + (u <= PU ? Math.max(0, 6 - (LAND - v)) : 0), cove = Math.max(sea - 11, sea - 4 - Math.max(0, 100 - v) * .12), m = ease((u - 176) / 20.);
        double y = port + (cove - port) * m + (Noise.n2(seed ^ 3, u / 7., v / 7.) - .5) * 2;
        byte kind = WATER;
        if (u > 181) { double b = v >= 112 ? s : s - (112 - v) * .3; if (b > y) { y = b; kind = SAND; } }
        // roca: meseta con el borde quebrado y un islote
        double no = (Noise.fbm(seed ^ 9, u / 9., v / 9.) - .5) * 9, a = Math.max(0, Math.max(264 + EAST - u, u - 304 - EAST)), b = Math.max(0, 80 - v), d = Math.hypot(a, b) - 10 + no * .7;
        double top = lane[Math.max(VIA1, Math.min(v, edge))] - 1 + Math.max(0, no * .4), rock = d <= 0 ? top : top - d * (1.9 + Noise.n2(seed ^ 4, u / 4., v / 4.) * 1.6);
        double i = Math.hypot((u - 300 - EAST) / 1.1, v - 29) - 14 + no * .5, isle = i <= 0 ? s + 6 : s + 6 - i * 1.9;
        if (rock > y && u > 246 + EAST || isle > y) { y = Math.max(rock, isle); kind = ROCK; }
        put(u, v, (int) Math.round(y), kind);
    }

    private void paint(Way w, byte kind) {
        for (int u = w.a; u <= w.b; u++) for (int v = w.mid[u] - w.hw(u); v <= w.mid[u] + w.hw(u); v++) {
            put(u, v, w.lev[u], w == way[0] && u < 252 + EAST ? WALK : kind);
            up[i(u, v)] = (byte) (u < w.b && w.lev[u + 1] > w.lev[u] ? 2 : u > w.a && w.lev[u - 1] > w.lev[u] ? 4 : 0);
        }
    }

    /** Tramo de cuesta entre dos calles: a y b, primera y última fila; y0 e y1, cotas de las calles. */
    private void stairs(int u0, int u1, int a, int b, int y0, int y1, byte kind) {
        int n = b - a + 2, d = y1 - y0;
        for (int v = a - 1; v <= b + 1; v++) {
            int y = at(y0, d, n, v - a + 1), hi = at(y0, d, n, v - a + 2), lo = at(y0, d, n, v - a);
            for (int u = u0; u <= u1; u++) {
                if (v >= a && v <= b) put(u, v, y, kind); else if (!in(u, v) || g[i(u, v)] != y) continue;
                up[i(u, v)] = (byte) (hi > y && v <= b ? 1 : lo > y && v >= a ? 3 : v >= a && v <= b ? 0 : up[i(u, v)]);
            }
        }
    }

    private static int at(int y0, int d, int n, int q) { return y0 + (int) Math.round((double) d * Math.max(0, Math.min(n, q)) / n); }

    /* ---------- casas ---------- */

    private void blocks() {
        // tramos de cada calle libres de callejones, a cada lado
        for (int q = 0; q < 6; q++) for (int up = 0; up < 2; up++) {
            if (q == 5 && up == 1) continue;
            int band = up == 1 ? q : q - 1;
            boolean[] no = new boolean[W + 1];
            java.util.Arrays.fill(no, true);
            for (int u = 3; u < W - 3; u++) no[u] = u >= CU0 && u <= CU1 || u >= AV0 && u <= AV1 || band == 3 && u >= PL0 && u <= PL1 || band < 2 && u < CU0 || band == 2 && u < CU0 && up == 1 || band == -1 && (u < 256 + EAST || u >= LN0) || u > way[q].b;
            for (int[] a : alleys) if (a[0] == band) for (int u = a[1]; u <= a[1] + 2; u++) no[u] = true;
            for (int u = 0; u < W; u++) if (!no[u]) { int a = u; while (!no[u]) u++; row(way[q], up == 1 ? 1 : -1, a, u - 1, q, band); }
        }
        row(kp, 1, 256 + EAST, LN0 - 1, 0, -1); row(kp, -1, 262 + EAST, LN0 - 11, 0, -1);
        column(LN1 + 1, 72, 124, E); column(LN0 - 1, 72, 90, O);
        for (int n = 0; n < 1100; n++) {
            int u = r.i(3, W - 4), v = r.i(70, D - 4), i = i(u, v);
            if (k[i] != YARD && k[i] != ROCK || v < 120 && u > 290 + EAST) continue;
            boolean ok = true;
            for (int a = -2; a <= 2 && ok; a++) for (int b = -2; b <= 2 && ok; b++) ok = in(u + a, v + b) && (k[i(u + a, v + b)] == YARD || k[i(u + a, v + b)] == ROCK) && Math.abs(g[i(u + a, v + b)] - g[i]) < 2;
            for (int[] t : trees) ok &= Math.hypot(t[0] - u, t[1] - v) > 5;
            if (ok) trees.add(new int[]{u, v});
        }
    }

    private int kind(int q, int u) {
        double p = r.d();
        if (q == 0) return p < .34 ? CoastHomes.BAR : p < .52 ? CoastHomes.SHOP : p < .68 ? CoastHomes.PORCH : p < .82 ? CoastHomes.PALACE : p < .92 ? CoastHomes.HOME : CoastHomes.TERRACE;
        return p < .48 ? CoastHomes.HOME : p < .57 ? CoastHomes.TOWER : p < .66 ? CoastHomes.PORCH : p < .74 ? CoastHomes.PALACE : p < .84 ? CoastHomes.TERRACE : p < .92 ? CoastHomes.RUIN : p < .97 ? CoastHomes.SHOP : CoastHomes.BAR;
    }

    private void row(Way w, int side, int a, int b, int q, int band) {
        for (int u = a; b - u >= 6; ) {
            int kind = kind(w == kp ? 1 : q, u), len = CoastHomes.width(kind, r);
            if (b - u + 1 < len) { len = b - u + 1; if (kind == CoastHomes.PALACE && len < 11) kind = CoastHomes.HOME; if (len < 9 && kind < 4) kind = CoastHomes.HOME; } else if (b - u + 1 - len < 7 && b - u + 1 <= 13) len = b - u + 1;
            int x0 = u, x1 = u + len - 1;
            u = x1 + 1;
            int f = w.mid[x0] + side * (w.hw(x0) + 1), room = 99;
            for (int x = x0; x <= x1; x++) f = side > 0 ? Math.max(f, w.mid[x] + w.hw(x) + 1) : Math.min(f, w.mid[x] - w.hw(x) - 1);
            for (int x = x0; x <= x1; x++) {
                int o = f + side * 9; // fondo hasta la calle de al lado
                if (w == kp) o = side > 0 ? way[0].mid[x] - 13 : KP - 13;
                else if (band == -1) o = way[0].mid[x] - 12;
                else if (band == 2 && x < CU0) o = PV + 4;
                else { Way z = way[side > 0 ? band + 1 : band]; int e = z.mid[x] - side * (z.hw(x) + 1); o = f + side * ((Math.abs(e - f) + 1 - 2) / 2 - 1); }
                room = Math.min(room, Math.abs(o - f) + 1);
            }
            int d = Math.min(room, r.i(9, 11));
            double far = Math.max(Math.max(0, Math.abs((x0 + x1) / 2. - 232 - EAST / 2.) / (88 + EAST / 2.) - .55), Math.max(0, (w.mid[x0] - 220) / 60.));
            boolean bare = d < 8 || r.chance(x0 < CU0 ? .3 : .05 + .35 * Math.min(1, far));
            // donde la calle tuerce, el hueco hasta la fachada también es calle
            for (int x = x0; x <= x1; x++) for (int e = w.mid[x] + side * (w.hw(x) + 1); (f - e) * side > 0; e += side) { put(x, e, w.lev[x], STREET); up[i(x, e)] = up[i(x, w.mid[x])]; }
            int[] v = {Math.min(f, f + side * (d - 1)), Math.max(f, f + side * (d - 1))};
            // la puerta, donde la calle menos se aparte de su cota
            int door = x0 + 2, worst = 99;
            for (int n = 0; n < 6; n++) { int c = r.i(x0 + 2, x1 - 2), e = 0; for (int x = x0; x <= x1; x++) e = Math.max(e, w.lev[x] > w.lev[c] ? (w.lev[x] - w.lev[c]) * 2 : w.lev[c] - w.lev[x]); if (e < worst) { worst = e; door = c; } }
            lot(x0, v[0], x1, v[1], side > 0 ? N : S, door, w.lev[door], kind, bare, x0 == a, u > b - 6);
        }
    }

    /** Casas a un lado de la calle del faro. out = hacia dónde se alejan de ella. */
    private void column(int u, int a, int b, Direction out) {
        for (int v = a; b - v >= 6; ) {
            int kind = kind(1, u), len = Math.min(CoastHomes.width(kind, r), 9);
            if (kind == CoastHomes.PALACE) kind = CoastHomes.HOME;
            if (kind > 0 && kind < 4 && len < 9) kind = CoastHomes.HOME;
            if (b - v + 1 < len) len = b - v + 1;
            int c = v + len / 2;
            lot(out == E ? u : u - 8, v, out == E ? u + 8 : u, v + len - 1, out.getOpposite(), c, lane[c], kind, r.chance(.08), v == a, v + len > b - 6);
            v += len;
        }
    }

    private void lot(int u0, int v0, int u1, int v1, Direction face, int door, int y, int kind, boolean bare, boolean first, boolean last) {
        int low = y;
        for (int u = u0 - 1; u <= u1 + 1; u++) for (int v = v0 - 1; v <= v1 + 1; v++) if (in(u, v)) { byte q = k[i(u, v)]; if (q == YARD || q == ROCK) low = Math.min(low, Math.max(s, g[i(u, v)])); }
        if (bare) { for (int u = u0; u <= u1; u++) for (int v = v0; v <= v1; v++) put(u, v, y, YARD); return; }
        int down = Math.min(3, (y - low) / CoastHomes.H), base = y - down * CoastHomes.H, w = face.getAxis() == Direction.Axis.Z ? u1 - u0 + 1 : v1 - v0 + 1, d = face.getAxis() == Direction.Axis.Z ? v1 - v0 + 1 : u1 - u0 + 1;
        for (int u = u0; u <= u1; u++) for (int v = v0; v <= v1; v++) put(u, v, base, HOUSE);
        int c = switch (face) { case NORTH -> door - u0; case SOUTH -> u1 - door; case EAST -> door - v0; default -> v1 - door; };
        boolean turned = face == S || face == O;
        CoastHomes.Plan p = new CoastHomes.Plan(kind, w, d, down, CoastHomes.floors(kind, r), c, turned ? last : first, turned ? first : last, base - low <= 1);
        int M = CoastHomes.M;
        boolean z = face.getAxis() == Direction.Axis.Z;
        lots.add(new Lot(z ? u0 : u0 - M, z ? v0 - M : v0, z ? w : d + 2 * M, z ? d + 2 * M : w, base, face, r.next(), p));
    }
}
