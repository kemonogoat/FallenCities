package com.fallencities.gen;

import com.fallencities.Vehicles;
import com.fallencities.plan.City;
import com.fallencities.plan.Cols;
import com.fallencities.plan.Hold;
import com.fallencities.plan.Lot;
import com.fallencities.plan.Prop;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.Arrays;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Direction;

/**
 * Grosor de arena o de nieve en cada columna alrededor de un chunk. Sale solo del plano (calles, edificios y clima), así que dos chunks vecinos
 * dan lo mismo en su borde y las dunas y los montículos siguen de uno a otro. Con margen para lo que alcanza cada paso: ver {@link Cols#M}.
 */
final class ClimateField {
    static final int N = Cols.N, NN = N * N;
    /** Al aire, pared, bajo techo, o sitio que no se toca. */
    static final byte OUT = 0, WALL = 1, IN = 2, VOID = 3;
    private static final int[] OX = {1, -1, 0, 0}, OZ = {0, 0, 1, -1};

    final Cols c;
    final City city;
    final long seed;
    final boolean snow;
    /** Hacia dónde sopla el viento: uno por ciudad. */
    final double wx, wz;
    final byte[] state = new byte[NN], sill = new byte[NN];
    /** Remate del edificio en esa columna, en altura del mundo. Muy bajo si no hay. */
    final int[] top = new int[NN];
    final boolean[] firm = new boolean[NN];
    /** Cuánto clima hay, de 0 a 1. */
    final double[] weight = new double[NN];
    /** Grosor en bloques, y tope que ponen puertas, vehículos, vías y botín. */
    final float[] t = new float[NN], cap = new float[NN];
    /** Distancia a la pared más cercana. */
    final float[] near = new float[NN];
    final Map<Lot, LotShape> lots = new IdentityHashMap<>();
    private final Map<Lot, Boolean> deep = new IdentityHashMap<>();
    private final Set<Lot> kept = new HashSet<>();
    /** Los primeros pasos a barlovento, en columnas: se piden para cada columna y redondear cada vez pesa. */
    private final int[] stepX = new int[14], stepZ = new int[14], backX = new int[14], backZ = new int[14];

    ClimateField(Cols c, City city, ClimateMap m, boolean snow) {
        this.c = c; this.city = city; this.snow = snow; seed = Rand.hash(city.seed, 0xC11A, snow ? 2 : 1);
        double a = 2 * Math.PI * Rand.at(city.seed ^ 0x71E0, 1, 1);
        wx = Math.cos(a); wz = Math.sin(a);
        for (int s = 1; s < 14; s++) { stepX[s] = (int) Math.round(wx * s); stepZ[s] = (int) Math.round(wz * s); backX[s] = (int) Math.round(-wx * s); backZ[s] = (int) Math.round(-wz * s); }
        Hold h = Hold.of(city);
        if (h != null) kept.add(h.lot);
        columns(m);
        distance();
        depth();
        limits();
        inside();
    }

    int x(int k) { return c.x0 + k % N; }

    int z(int k) { return c.z0 + k / N; }

    LotShape shape(Lot q) { return lots.computeIfAbsent(q, LotShape::of); }

    /** Edificio corriente de esa columna, o null. */
    Lot lot(int k) { return c.kind[k] == Cols.LOT && c.ref[k] instanceof Lot q && !q.empty() ? q : null; }

    boolean kept(Lot q) { return kept.contains(q); }

    private void columns(ClimateMap m) {
        float[] far = new float[NN];
        for (int k = 0; k < NN; k++) {
            int x = x(k), z = z(k);
            far[k] = c.kind[k] == Cols.NONE ? 99 : 0;
            top[k] = -9999; cap[k] = 99;
            switch (c.kind[k]) {
                case Cols.RAIL, Cols.TRESTLE, Cols.TUNNEL, Cols.TUBE -> { state[k] = VOID; cap[k] = 0; }
                case Cols.LANE, Cols.ROAD, Cols.MEDIAN -> cap[k] = 3.4f; // lomas, pero se pasa
                case Cols.BRIDGE -> cap[k] = 1.3f;
                case Cols.LOT -> {
                    Lot q = (Lot) c.ref[k];
                    if (q.type.equals("metro") || kept(q)) { state[k] = VOID; cap[k] = 0; }
                    else if (q.big != null) { if (q.big.body(x, z)) { state[k] = VOID; cap[k] = 1.5f; } }
                    else if (!q.empty()) {
                        LotShape s = shape(q);
                        int lx = x - q.x0, lz = z - q.z0;
                        if (lx >= s.sx || lz >= s.sz) break;
                        int i = lz * s.sx + lx;
                        sill[k] = s.sill[i]; firm[k] = s.firm[i];
                        if (s.top[i] > 0) top[k] = q.level + s.top[i];
                        boolean rim = lx == 0 || lz == 0 || lx == s.sx - 1 || lz == s.sz - 1;
                        state[k] = s.sill[i] == LotShape.WALL ? WALL : s.top[i] >= 3 && !rim ? IN : OUT;
                    }
                }
                default -> {}
            }
        }
        chamfer(far);
        double[] ws = m.window(c.x0, c.z0, N, snow);
        for (int k = 0; k < NN; k++) {
            int x = x(k), z = z(k);
            double w = ws[k];
            if (w <= 0) continue;
            if (w < .999) w = clamp((w - .5) * 1.7 + .5 + (Noise.fbm(seed ^ 0xED, x / 9., z / 9.) - .5) * .5);
            weight[k] = w * clamp((1.35 - city.dist(x, z)) / .25) * clamp(1 - far[k] / 15);
        }
    }

    private static double clamp(double v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    /** Distancias hasta los ceros, en dos pasadas. */
    private static void chamfer(float[] d) { spread(d, 1, null); }

    /** Deja que cada valor suba como mucho slope por bloque desde sus vecinos. Con st, las paredes cortan el paso. */
    private static void spread(float[] d, float slope, byte[] st) {
        float g = slope * 1.41f;
        for (int k = 0; k < NN; k++) {
            if (st != null && st[k] == WALL) continue;
            int x = k % N;
            if (x > 0) one(d, st, k, k - 1, slope);
            if (k >= N) { one(d, st, k, k - N, slope); if (x > 0) one(d, st, k, k - N - 1, g); if (x < N - 1) one(d, st, k, k - N + 1, g); }
        }
        for (int k = NN - 1; k >= 0; k--) {
            if (st != null && st[k] == WALL) continue;
            int x = k % N;
            if (x < N - 1) one(d, st, k, k + 1, slope);
            if (k < NN - N) { one(d, st, k, k + N, slope); if (x < N - 1) one(d, st, k, k + N + 1, g); if (x > 0) one(d, st, k, k + N - 1, g); }
        }
    }

    private static void one(float[] d, byte[] st, int k, int o, float s) { if (d[o] + s < d[k] && (st == null || st[o] != WALL)) d[k] = d[o] + s; }

    private void distance() {
        for (int k = 0; k < NN; k++) near[k] = state[k] == WALL ? 0 : 99;
        chamfer(near);
    }

    /* ---------- grosor ---------- */

    private void depth() {
        for (int k = 0; k < NN; k++) {
            if (state[k] != OUT || weight[k] <= 0) continue;
            int x = x(k), z = z(k);
            double h = snow ? blanket(x, z) : dunes(x, z);
            if (near[k] < 14) h = Math.max(h, drift(k, x, z));
            t[k] = (float) h;
        }
        heaps();
        smooth(); smooth();
        for (Lot q : lots.keySet()) if (buried(q)) bury(q);
        for (int k = 0; k < NN; k++) t[k] *= (float) weight[k];
    }

    /** Lomas atravesadas al viento, con claros. */
    private double dunes(int x, int z) {
        double a = x * wx + z * wz, b = z * wx - x * wz, bend = Noise.n2(seed ^ 1, x / 38., z / 38.) * 2.2, much = .55 + .75 * Noise.n2(seed ^ 2, x / 60., z / 60.);
        return Math.max(0, Noise.fbm(seed ^ 3, a / 13 + bend, b / 34) - .33) * 7 * much;
    }

    private double blanket(int x, int z) { return .25 + Math.max(0, Noise.fbm(seed ^ 3, x / 17., z / 17.) - .32) * 6.2; }

    /** Lo que se amontona contra las fachadas: alto a barlovento, y a sotavento una cola que muere pronto. */
    private double drift(int k, int x, int z) {
        double h = 0;
        for (int s = 1; s < 14; s++) {
            int o = at(k, stepX[s], stepZ[s]);
            if (o < 0) break;
            if (state[o] != WALL) continue;
            h = high(o) * Math.pow(1 - (s - 1) / 13., 1.35);
            break;
        }
        for (int s = 1; s < 9; s++) {
            int o = at(k, backX[s], backZ[s]);
            if (o < 0) break;
            if (state[o] != WALL) continue;
            h = Math.max(h, high(o) * .45 * (1 - (s - 1) / 8.));
            break;
        }
        // un faldón por todos los lados; la nieve, además, se amontona a trechos
        double skirt = snow ? 1.4 + 6.5 * Math.max(0, Noise.n2(seed ^ 5, x / 11., z / 11.) - .35) : 1.5 * Noise.n2(seed ^ 5, x / 9., z / 9.) + .4;
        return Math.max(h, skirt * Math.max(0, 1 - (near[k] - 1) / (snow ? 7. : 4.)));
    }

    /** Hasta dónde sube contra esa pared: a trechos el bajo, a trechos el segundo piso. Las tapias, hasta arriba. */
    private double high(int o) {
        double h = 2.4 + 8.2 * Math.pow(Noise.n2(seed ^ 4, x(o) / 24., z(o) / 24.), 1.3);
        return top[o] < -999 ? h : Math.min(h, top[o] - Math.floorDiv(c.h2[o], 2) + .6);
    }

    private int at(int k, int dx, int dz) {
        int x = k % N + dx, z = k / N + dz;
        return x < 0 || z < 0 || x >= N || z >= N ? -1 : z * N + x;
    }

    /** Montículos sueltos: grandes en plazas, patios y solares, y bajos en la calzada. */
    private void heaps() {
        int G = 22;
        for (int j = Math.floorDiv(c.z0, G); j * G < c.z0 + N; j++) for (int i = Math.floorDiv(c.x0, G); i * G < c.x0 + N; i++) {
            Rand r = new Rand(Rand.hash(seed ^ 0x4EA, i, j));
            int x = i * G + r.i(3, G - 4), z = j * G + r.i(3, G - 4), k = (z - c.z0) * N + x - c.x0;
            double R = r.d(6, 11), top = r.d(3.6, snow ? 8.5 : 6), p = r.d(), turn = r.d(0, Math.PI), flat = r.d(1, 1.6);
            if (x < c.x0 || z < c.z0 || x >= c.x0 + N || z >= c.z0 + N || p > (snow ? .7 : .45) || state[k] != OUT) continue;
            boolean way = c.kind[k] == Cols.LANE || c.kind[k] == Cols.WALK || c.kind[k] == Cols.ROAD;
            if (way) top = Math.min(3.2, top * .6);
            double ca = snow ? Math.cos(turn) : wz, sa = snow ? Math.sin(turn) : -wx;
            // solo el cuadro al que llega
            int n = (int) R;
            for (int dz = Math.max(-n, c.z0 - z); dz <= Math.min(n, c.z0 + N - 1 - z); dz++) for (int dx = Math.max(-n, c.x0 - x); dx <= Math.min(n, c.x0 + N - 1 - x); dx++) {
                int q = k + dz * N + dx;
                if (state[q] != OUT || weight[q] <= 0) continue;
                double u = (dx * ca + dz * sa) / R, v = (dz * ca - dx * sa) * flat / R, d = u * u + v * v;
                if (d < 1) t[q] = Math.max(t[q], (float) (top * (1 - d) * (1 - d) + .3));
            }
        }
    }

    /** Media de 5x5 entre las columnas al aire: se suma primero por filas y luego por columnas. */
    private void smooth() {
        double[] row = new double[NN];
        int[] many = new int[NN];
        for (int k = 0; k < NN; k++) {
            int x = k % N;
            for (int o = k - Math.min(2, x); o <= k + Math.min(2, N - 1 - x); o++) if (state[o] == OUT) { row[k] += t[o]; many[k]++; }
        }
        for (int k = 0; k < NN; k++) {
            if (state[k] != OUT) continue;
            int x = k % N, z = k / N, n = 0;
            double s = 0;
            for (int j = Math.max(0, z - 2); j <= Math.min(N - 1, z + 2); j++) { s += row[j * N + x]; n += many[j * N + x]; }
            t[k] = (float) (s / n);
        }
    }

    /** Alguna casa baja de las afueras, con la duna o la nevada hasta el tejado. */
    boolean buried(Lot q) { return deep.computeIfAbsent(q, this::sunk); }

    private boolean sunk(Lot q) {
        LotShape s = shape(q);
        return s.high >= 3 && s.high <= 15 && s.sx <= 34 && s.sz <= 34 && !kept(q) && Rand.at(q.seed ^ 0xB0D, 3, 3) < (q.type.equals("house") || q.type.equals("cabin") ? .2 : .07) && city.dist((q.x0 + q.x1) / 2., (q.z0 + q.z1) / 2.) > .5;
    }

    /** Altura de esa duna sobre el suelo en un punto de la parcela o de su alrededor. */
    double crest(Lot q, int x, int z) {
        LotShape s = shape(q);
        double w = (q.x1 - q.x0 + 1) / 2., d = (q.z1 - q.z0 + 1) / 2., half = Math.abs(wx) * w + Math.abs(wz) * d, along = (x - (q.x0 + q.x1) / 2.) * wx + (z - (q.z0 + q.z1) / 2.) * wz + half;
        double out = Math.hypot(Math.max(0, Math.max(q.x0 - x, x - q.x1)), Math.max(0, Math.max(q.z0 - z, z - q.z1)));
        return Math.min(12, s.high + .4) - Math.max(0, along - half * .5) * .3 - out * 1.05 + (Noise.n2(seed ^ 6, x / 7., z / 7.) - .5) * 1.6;
    }

    private void bury(Lot q) {
        for (int k = 0; k < NN; k++) if (state[k] == OUT) { double h = crest(q, x(k), z(k)); if (h > t[k]) t[k] = (float) h; }
    }

    /* ---------- lo que debe quedar libre ---------- */

    private void limits() {
        for (var e : lots.entrySet()) {
            Lot q = e.getKey();
            LotShape s = e.getValue();
            for (int[] b : s.keep) low(q.x0 + b[0], q.z0 + b[2], b[1] - 1);
            if (buried(q)) continue;
            // un pasillo desde la puerta hasta la calle
            Direction f = q.front;
            for (int d = -2; d < 9; d++) for (int o = -1; o <= 1; o++) {
                int x = q.x0 + s.doorX + f.getStepX() * d + f.getStepZ() * o, z = q.z0 + s.doorZ + f.getStepZ() * d + f.getStepX() * o;
                if (d < 7 || !q.has(x, z)) low(x, z, d < 1 ? .4 : .5 + d * .12);
            }
        }
        for (int k = 0; k < NN; k++) if (manhole(x(k), z(k))) cap[k] = 0;
        Set<Prop> seen = new HashSet<>();
        for (int j = c.z0 >> 4; j <= c.z0 + N - 1 >> 4; j++) for (int i = c.x0 >> 4; i <= c.x0 + N - 1 >> 4; i++) for (Prop p : city.propsAt(i, j)) {
            if (!p.type().startsWith(Vehicles.PREFIX) || !seen.add(p)) continue;
            for (int x = p.x() - 2; x < p.x() + p.w() + 2; x++) for (int z = p.z() - 2; z < p.z() + p.d() + 2; z++) low(x, z, 0);
        }
        spread(cap, .85f, state);
        for (int k = 0; k < NN; k++) t[k] = Math.min(t[k], cap[k]);
        // en ningún sitio más empinado de lo que se sube a saltos
        float[] o = t.clone();
        for (int k = 0; k < NN; k++) if (state[k] != OUT) o[k] = 99;
        spread(o, 1, state);
        for (int k = 0; k < NN; k++) if (state[k] == OUT) t[k] = Math.min(t[k], o[k]);
    }

    private void low(int x, int z, double v) {
        x -= c.x0; z -= c.z0;
        if (x >= 0 && z >= 0 && x < N && z < N) cap[z * N + x] = Math.min(cap[z * N + x], (float) v);
    }

    /** Las trampillas de las alcantarillas, donde las pone {@link SewerGen}. */
    private boolean manhole(int x, int z) {
        short a = city.ix(x), b = city.iz(z);
        if (a == Short.MIN_VALUE || b == Short.MIN_VALUE || a < 0 == b < 0) return false;
        boolean vert = a >= 0;
        int i = vert ? a : ~a, j = vert ? ~b : b, off = vert ? x - city.centerX(i) : z - city.centerZ(j);
        return Math.abs(off - 2) <= 1 && Math.abs((vert ? z : x) - (vert ? city.streetFromZ(j) : city.streetFromX(i)) - 9) <= 1 && city.sewer(vert, i, j);
    }

    /** Entra por puertas caídas y ventanas rotas, y muere a pocos bloques. */
    private void inside() {
        int[] in = new int[NN];
        int m = 0;
        for (int k = 0; k < NN; k++) if (state[k] == IN) { t[k] = 0; in[m++] = k; }
        // solo las columnas bajo techo, en los dos sentidos
        for (int n = 0; n < 3; n++) {
            for (int i = 0; i < m; i++) { int k = in[i]; if (k < N) continue; if (k % N > 0) enter(k, k - 1); enter(k, k - N); }
            for (int i = m - 1; i >= 0; i--) { int k = in[i]; if (k >= NN - N) continue; if (k % N < N - 1) enter(k, k + 1); enter(k, k + N); }
        }
    }

    private void enter(int k, int o) {
        if (state[o] == WALL || state[o] == VOID) return;
        float v = Math.min(Math.min(3.2f, cap[k]), t[o] - .5f);
        if (v > sill[k] + .15f && v > t[k]) t[k] = v;
    }
}
