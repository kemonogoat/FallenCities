package com.fallencities.plan;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.lang.ref.SoftReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Archipiélago griego: relieve, calles, puentes y casas de {@link com.fallencities.Struct#GREEK_ISLES}. Función pura de la semilla del sitio.
 * Coordenadas del plano (u, v), con el frente y el puerto hacia v = 0; alturas respecto a la cota del sitio: el agua llega a -1 y 0 es la primera capa seca.
 * <p>El pueblo va en terrazas de {@link #STEP} bloques que siguen las curvas de nivel: por el centro de cada una pasa una calle llana y las escalinatas las unen.
 */
public final class Isles {
    public static final int N = 400, M = 40, G = N + 2 * M, STEP = 5;
    /** Qué es cada columna. */
    public static final byte WILD = 0, TOWN = 1, STREET = 2, STAIR = 3, HOUSE = 4, PLAZA = 5, QUAY = 6, YARD = 7, GARDEN = 8, TOP = 9, FLANK = 10, MOLE = 11;
    public enum Shape { MAIN, SLOPE, TABLE, LOW }
    /** Qué se construye en cada solar. */
    public enum Lot { CUBE, TWO, TRIPLE, VAULT, DOME, ROUND, PATIO, TAVERN, SHOP, FISHER, CHAPEL, BELL, MILL, CHURCH, LIGHTHOUSE }

    /** Isla: centro, radio y hacia dónde sube. */
    public static final class Isle {
        public final Shape shape;
        public final double cx, cz, r, ux, uz;
        final double[][] blob;
        final long s;
        /** Altura del centro e inclinación de la tapa. */
        final double mid, tilt;
        Isle parent;
        /** Hacia dónde queda, vista desde {@link #parent}: 0 = +u, 1 = +v, 2 = -u, 3 = -v. */
        int side;
        public boolean joined;
        public int side() { return side; }

        Isle(Shape shape, double cx, double cz, double r, double up, double mid, double tilt, Isle parent, int side, Rand q) {
            this.shape = shape; this.cx = cx; this.cz = cz; this.r = r; ux = Math.cos(up); uz = Math.sin(up); this.mid = mid; this.tilt = tilt; this.parent = parent; this.side = side; s = q.next();
            blob = new double[shape == Shape.MAIN ? 6 : 4][];
            blob[0] = new double[]{0, 0, r * .72};
            double a = q.d(0, 6.28);
            for (int k = 1; k < blob.length; k++) { double b = a + (k + q.d(-.25, .25)) * 6.28 / (blob.length - 1), o = r * q.d(.38, .58); blob[k] = new double[]{Math.cos(b) * o, Math.sin(b) * o, r * q.d(.34, .5)}; }
        }

        /** Distancia a la orilla, positiva dentro. */
        double coast(double u, double v) {
            double x = u - cx, z = v - cz, m = 1e9, k = r * .22;
            for (double[] b : blob) { double d = Math.hypot(x - b[0], z - b[1]) - b[2], h = Math.max(k - Math.abs(m - d), 0) / k; m = Math.min(m, d) - h * h * k * .25; }
            return -m + (Noise.n2(s, u / 26, v / 26) - .5) * r * .3 + (Noise.n2(s ^ 1, u / 11, v / 11) - .5) * 5;
        }

        /** 0 = orilla tendida, 1 = acantilado. */
        double steep(double u, double v) {
            double t = ((u - cx) * ux + (v - cz) * uz) / r;
            if (shape == Shape.TABLE) return 1;
            if (shape == Shape.LOW) return ramp((t - .35) / .4) * .45;
            return ramp((t + (Noise.n2(s ^ 2, u / 30, v / 30) - .5) * .5 - .32) / .4);
        }

        double cap(double u, double v) { return mid + tilt * ((u - cx) * ux + (v - cz) * uz) + (Noise.n2(s ^ 3, u / 48, v / 48) - .5) * 5; }

        /** Relieve sin detalle: de él salen las terrazas. */
        double soft(double u, double v, double d) {
            double k = steep(u, v);
            if (d <= 0) { double e = -d; return -(k * 2.3 * e + (1 - k) * (.42 * Math.min(e, 9) + 1.35 * Math.max(0, e - 9))); }
            double a = d * (.4 + 2.8 * k * k), b = cap(u, v), h = Math.max(4 - Math.abs(a - b), 0) / 4;
            return Math.min(a, b) - h * h;
        }
    }

    /** Puente recto: sale de (u, v) en la dirección dir; n = largo, a y b = alturas de sus dos calles, i0 e i1 = primer y último bloque fuera de sus terrazas. */
    public record Bridge(int u, int v, int dir, int n, int a, int b, int i0, int i1, int arches) {
        /** Altura del tablero a i bloques del arranque. */
        public int deck(int i) { return i < i0 ? a : i > i1 ? b : (int) Math.round(a + (b - a) * (double) (i - i0) / Math.max(1, i1 - i0)); }
        /** {avance, lado} de una columna; null si no es suya. */
        public int[] at(int x, int z) { int i = (x - u) * DX[dir] + (z - v) * DZ[dir], j = (x - u) * -DZ[dir] + (z - v) * DX[dir]; return i < 0 || i >= n || Math.abs(j) > 2 ? null : new int[]{i, j}; }
    }

    /** Solar: esquina, medidas, cota del suelo, hacia dónde mira y columna de la puerta contada desde su izquierda, mirando de frente al norte. */
    public record Plot(Lot lot, int u, int v, int w, int d, int y, int dir, int door, long seed) {}
    /** Árbol, farola y demás cosas sueltas. */
    public record Thing(String what, int u, int v, int y, long seed) {}
    /** Embarcadero de madera: arranque y largo, hacia -v. */
    public record Pier(int u, int v, int n) {}

    public static final int[] DX = {1, 0, -1, 0}, DZ = {0, 1, 0, -1};
    private static final ConcurrentHashMap<Long, SoftReference<Isles>> ALL = new ConcurrentHashMap<>();

    /** El de esa semilla. Se calcula una vez y se olvida si falta memoria. */
    public static Isles of(long seed) {
        SoftReference<Isles> r = ALL.get(seed);
        Isles p = r == null ? null : r.get();
        if (p != null) return p;
        synchronized (ALL) {
            r = ALL.get(seed); p = r == null ? null : r.get();
            if (p == null) {
                for (int k = 0; k < 9 && (p == null || !p.good); k++) { Isles q = new Isles(Rand.hash(seed, k, 0x15E5), null); if (p == null || q.score > p.score) p = q; }
                if (p.isles.stream().anyMatch(o -> !o.joined)) { Isles q = new Isles(p.seed, p); if (q.score >= p.score) p = q; } // sin las islas a las que no se llega
                p.build();
                ALL.put(seed, new SoftReference<>(p));
            }
            return p;
        }
    }

    public final long seed;
    public final List<Isle> isles = new ArrayList<>();
    public final List<Bridge> bridges = new ArrayList<>();
    public final List<Plot> plots = new ArrayList<>();
    public final List<Thing> things = new ArrayList<>();
    public final List<Pier> piers = new ArrayList<>();
    /** Relieve natural, altura final, orilla y tipo de cada columna; la isla a la que pertenece. */
    private final float[] soft = new float[G * G], h = new float[G * G], shore = new float[G * G];
    private final short[] lv = new short[G * G];
    private final byte[] kind = new byte[G * G], own = new byte[G * G];
    /** En las escaleras, hacia dónde suben. */
    private final byte[] turn = new byte[G * G];
    private final boolean[] kept = new boolean[G * G];
    /** Peñón de la iglesia: centro, radio de lo alto y altura. */
    public double kx, kz, kr;
    public int ky;
    /** Punta del embarcadero central. */
    public int dockU, dockV;
    private int score;
    private boolean good;
    /** Calle de la que sale la escalinata de la iglesia y si se llega a ella. */
    private int foot;
    private boolean summit;
    private final Rand r;

    private static double ramp(double t) { t = Math.max(0, Math.min(1, t)); return t * t * (3 - 2 * t); }

    public static int i(int u, int v) { return (v + M) * G + u + M; }

    public static boolean in(int u, int v) { return u >= -M && v >= -M && u < N + M && v < N + M; }

    /** Altura del último bloque del suelo. Fuera del plano, muy hondo. */
    public int y(int u, int v) { return in(u, v) ? lv[i(u, v)] : -200; }

    public byte kind(int u, int v) { return in(u, v) ? kind[i(u, v)] : WILD; }

    public int turn(int u, int v) { return turn[i(u, v)]; }

    /** Relieve antes de construir. */
    public int land(int u, int v) { return in(u, v) ? Math.round(h[i(u, v)]) : -200; }

    /** Distancia a la orilla, positiva tierra adentro. */
    public double shore(int u, int v) { return in(u, v) ? shore[i(u, v)] : -200; }

    /** ¿Hay que dejar libre lo de encima? Pasa un puente o es el paso de una puerta. */
    public boolean kept(int u, int v) { return in(u, v) && kept[i(u, v)]; }

    /** Con from, el mismo trazado sin las islas que en él quedaron sueltas. */
    private Isles(long seed, Isles from) {
        this.seed = seed;
        r = new Rand(seed);
        layout();
        if (from != null) for (int k = isles.size() - 1; k > 0; k--) if (!from.isles.get(k).joined) isles.remove(k);
        relief();
        terraces();
        harbour();
        if (!church()) { score = -100; return; }
        join();
        good = isles.get(0).joined && isles.stream().filter(o -> o.joined).count() >= 5 && summit;
        score = (int) isles.stream().filter(o -> o.joined).count() * 10 + (summit ? 100 : 0) - (isles.stream().allMatch(o -> o.joined) ? 0 : 5);
    }

    /** Lo que no decide si el trazado vale: plazas, solares y árboles. */
    private void build() {
        squares();
        lots();
        finish();
    }

    /* ---------- islas ---------- */

    private void layout() {
        double tilt = r.d(.29, .32);
        Isle main = new Isle(Shape.MAIN, N / 2. + r.d(-8, 8), 194 + r.d(-4, 6), r.d(88, 94), Math.PI / 2 + r.d(-.45, .45), 0, tilt, null, 0, r) ;
        main = new Isle(Shape.MAIN, main.cx, main.cz, main.r, Math.atan2(main.uz, main.ux), 24 + r.d(0, 2), tilt, null, 0, r);
        isles.add(main);
        Isle[] wing = new Isle[2];
        for (int k = 0; k < 2; k++) { // a los lados
            double q = r.d(38, 46), gap = r.d(12, 22), e = k == 0 ? 1 : -1;
            Shape s = r.chance(.5) ? Shape.SLOPE : Shape.TABLE;
            wing[k] = child(s, clamp(main.cx + e * (main.r * .98 + gap + q), q), main.cz + r.d(-20, 24), q, main, k == 0 ? 0 : 2);
        }
        double q;
        for (int k = 0; k < 4 && isles.size() < 8; k++) { // en las esquinas, colgando de las de los lados
            Isle o = wing[k & 1];
            boolean south = k > 1;
            if (r.chance(k < 2 ? 0 : .2)) continue;
            q = r.d(28, 36);
            child(south ? r.pick(Shape.TABLE, Shape.SLOPE, Shape.LOW) : r.pick(Shape.LOW, Shape.SLOPE, Shape.LOW), clamp(o.cx + r.d(-10, 10), q), clamp(o.cz + (south ? 1 : -1) * (o.r + r.d(12, 20) + q), q), q, o, south ? 1 : 3);
        }
    }

    private static double clamp(double c, double q) { return Math.max(q + 12, Math.min(N - q - 12, c)); }

    private Isle child(Shape s, double x, double z, double q, Isle parent, int side) {
        double up = side * Math.PI / 2 + r.d(-.7, .7); // da la espalda a la isla de la que cuelga: el pueblo queda del lado del puente
        int k = s == Shape.TABLE ? r.i(3, 4) : s == Shape.SLOPE ? r.i(2, 3) : 1;
        Isle o = new Isle(s, x, z, q, up, 1 + STEP * k + r.d(-1, 1.5), s == Shape.LOW ? .1 : r.d(.26, .32), parent, side, r);
        isles.add(o);
        return o;
    }

    /* ---------- relieve ---------- */

    private void relief() {
        Arrays.fill(soft, -300); Arrays.fill(h, -300); Arrays.fill(shore, -300); Arrays.fill(own, (byte) -1);
        for (int n = 0; n < isles.size(); n++) {
            Isle o = isles.get(n);
            int q = (int) (o.r * 1.3 + 46);
            for (int v = Math.max(-M, (int) o.cz - q); v < Math.min(N + M, o.cz + q); v++) for (int u = Math.max(-M, (int) o.cx - q); u < Math.min(N + M, o.cx + q); u++) {
                double d = o.coast(u, v), a = o.soft(u, v, d);
                int i = i(u, v);
                if (a <= soft[i]) continue;
                soft[i] = (float) a; shore[i] = (float) d; own[i] = (byte) n;
            }
        }
        for (int v = -M; v < N + M; v++) for (int u = -M; u < N + M; u++) { // detalle, una vez se sabe de qué isla es cada columna
                int i = i(u, v);
                if (own[i] < 0) continue;
                Isle o = isles.get(own[i]); double d = shore[i];
                double k = o.steep(u, v), rib = (Noise.n2(seed ^ 11, u / 5., v / 5.) - .5) * 4.5 * k + (Noise.n2(seed ^ 12, u / 13., v / 13.) - .5) * 7 * k; // costillas de la roca
                h[i] = (float) (o.soft(u, v, d + rib) + (Noise.n2(seed ^ 13, u / 7., v / 7.) - .5) * 2.2 + (Noise.n2(seed ^ 14, u / 19., v / 19.) - .5) * 3 * Math.min(1, Math.abs(d) / 12));
        }
        // el peñón, hacia el lado del acantilado
        Isle o = isles.get(0);
        double out = r.d(.54, .62);
        kx = o.cx + o.ux * o.r * out + r.d(-8, 8); kz = o.cz + o.uz * o.r * out; kr = 17;
        ky = (int) Math.round(Math.max(48, Math.min(60, o.cap(kx, kz) + r.d(17, 20))));
        int q = 60;
        for (int v = (int) kz - q; v <= kz + q; v++) for (int u = (int) kx - q; u <= kx + q; u++) {
            int i = i(u, v);
            double x = u - kx, z = v - kz, e = Math.hypot(x, z), side = e < 1 ? 0 : (x * o.ux + z * o.uz) / e;
            double far = e + (Noise.n2(seed ^ 21, u / 9., v / 9.) - .5) * 6 * Math.min(1, e / kr) + (Noise.n2(seed ^ 22, u / 4., v / 4.) - .5) * 2.5, slope = 2.1 + ramp((side + .5) / .8) * .8;
            double c = ky - slope * Math.max(0, far - kr - 1.5);
            if (far > kr + 1.5) c -= Math.max(0, 3 - shore[i]) * 2 * Math.min(1, (far - kr - 1.5) / 5);
            if (c > h[i]) { h[i] = (float) c; if (c > soft[i] + 2.5) kept[i] = true; }
        }
    }

    /* ---------- terrazas y calles ---------- */

    static int level(double a) { return 1 + STEP * (int) Math.round((a - 1) / STEP); }

    private double slope(int u, int v) { return Math.hypot(soft[i(u + 2, v)] - soft[i(u - 2, v)], soft[i(u, v + 2)] - soft[i(u, v - 2)]) / 4; }

    private void terraces() {
        for (int k = 0; k < lv.length; k++) lv[k] = (short) Math.round(h[k]);
        for (int v = -M + 3; v < N + M - 3; v++) for (int u = -M + 3; u < N + M - 3; u++) {
            int i = i(u, v);
            if (own[i] < 0 || kept[i] || soft[i] < 3.5 || shore[i] < 3) continue;
            double g = slope(u, v);
            if (g > .8) continue;
            kind[i] = TOWN; lv[i] = (short) level(soft[i]);
        }
        // sin flecos: fuera lo que apenas toca al resto
        for (int t = 0; t < 3; t++) { byte[] was = kind.clone(); for (int v = 0; v < N; v++) for (int u = 0; u < N; u++) if (was[i(u, v)] == TOWN) { int n = 0; for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (was[i(u + a, v + b)] == TOWN) n++; if (n < 5) wild(i(u, v)); } }
        for (int v = 0; v < N; v++) for (int u = 0; u < N; u++) street(u, v);
    }

    private void wild(int i) { kind[i] = WILD; lv[i] = (short) Math.round(h[i]); }

    private void street(int u, int v) {
        int i = i(u, v);
        if (kind[i] == TOWN && Math.abs(soft[i] - lv[i]) <= Math.max(.14, slope(u, v)) * 1.7) kind[i] = STREET;
    }

    /* ---------- puerto ---------- */

    private void harbour() {
        Isle o = isles.get(0);
        int c = (int) (o.cx - o.ux * 14 + r.d(-8, 8)), wide = 36;
        for (int v = 0; v < o.cz; v++) for (int u = c - wide - 8; u <= c + wide + 8; u++) {
            int i = i(u, v);
            if (own[i] != 0 || kind[i] != WILD || kept[i] || soft[i] >= 3.5 || soft[i] < -3.2 - Noise.n2(seed ^ 31, u / 9., 0) * 2 || Math.abs(u - c) > wide + Noise.n2(seed ^ 32, v / 6., 0) * 7) continue;
            lv[i] = 1; kind[i] = soft[i] < .2 ? QUAY : TOWN;
            if (kind[i] == TOWN) street(u, v);
        }
        for (int k = -1; k <= 1; k++) {
            int u = c + k * 19 + r.i(-2, 2), v = 0;
            while (v < o.cz && kind[i(u, v)] == WILD) v++;
            int n = k == 0 ? 27 : r.i(17, 22);
            piers.add(new Pier(u, v - 1, n));
            if (k == 0) { dockU = u; dockV = v - n + 1; }
        }
        // espigón con el faro, en arco por el lado de poniente o de levante
        int e = r.chance(.5) ? 1 : -1, u0 = c + e * (wide - 3), v0 = 0;
        while (v0 < o.cz && lv[i(u0, v0)] < 1) v0++;
        double[][] p = new double[14][];
        for (int k = 0; k < p.length; k++) { double t = k / 13.; p[k] = new double[]{u0 + e * Math.sin(t * 2.5) * 11, v0 + 5 - t * 50}; }
        double[] tip = p[13];
        for (int v = (int) tip[1] - 26; v < v0 + 8; v++) for (int u = u0 - 40; u <= u0 + 40; u++) {
            double d = 1e9, end = Math.hypot(u - tip[0], v - tip[1]);
            for (int k = 1; k < p.length; k++) d = Math.min(d, seg(u, v, p[k - 1], p[k]));
            int i = i(u, v);
            if (d < 1.9 || end < 7.3) { if (kind[i] == WILD) { kind[i] = MOLE; lv[i] = 1; } continue; }
            double a = 1.6 - (Math.min(d - 1.9, end - 7.3) + (Noise.n2(seed ^ 33, u / 3., v / 3.) - .5) * 3) * .95;
            if (kind[i] == WILD && a > h[i]) { h[i] = (float) a; lv[i] = (short) Math.round(a); }
        }
        plots.add(new Plot(Lot.LIGHTHOUSE, (int) Math.round(tip[0]) - 5, (int) Math.round(tip[1]) - 5, 11, 11, 1, 1, 5, r.next()));
    }

    private static double seg(double x, double z, double[] a, double[] b) {
        double dx = b[0] - a[0], dz = b[1] - a[1], t = Math.max(0, Math.min(1, ((x - a[0]) * dx + (z - a[1]) * dz) / (dx * dx + dz * dz)));
        return Math.hypot(x - a[0] - dx * t, z - a[1] - dz * t);
    }

    /* ---------- la iglesia y su escalinata ---------- */

    private boolean church() {
        for (int v = (int) kz - 20; v <= kz + 20; v++) for (int u = (int) kx - 20; u <= kx + 20; u++) if (Math.hypot(u - kx, v - kz) < kr + (Noise.n2(seed ^ 23, u / 7., v / 7.) - .5) * 2) { int i = i(u, v); kind[i] = TOP; lv[i] = (short) ky; }
        int best = 9999; int[] b = null;
        for (int d = 0; d < 4; d++) for (int t = -8; t <= 8; t++) {
            int u = (int) Math.round(kx) - DZ[d] * t + DX[d] * 12, v = (int) Math.round(kz) + DX[d] * t + DZ[d] * 12, n = 0;
            int cut = 0;
            while (n < 60 && lv[i(u, v)] > 0 && (kind[i(u, v)] != STREET || n <= ky - lv[i(u, v)])) { if (kind[i(u, v)] == STREET) cut++; n++; u += DX[d]; v += DZ[d]; }
            if (kind[i(u, v)] != STREET) continue;
            int drop = ky - lv[i(u, v)], spare = n - drop;
            if (spare < 1 || spare > 22) continue;
            int c = drop + spare * 3 + Math.abs(t) + cut * 9;
            if (c < best) { best = c; b = new int[]{u, v, d, n, lv[i(u, v)]}; }
        }
        if (b == null) return false;
        foot = i(b[0], b[1]);
        // de la calle hacia arriba: primero llano y luego un peldaño por bloque
        int d = b[2] + 2 & 3, flat = b[3] - (ky - b[4]);
        for (int k = 1; k <= b[3]; k++) for (int j = -3; j <= 3; j++) {
            int u = b[0] + DX[d] * k - DZ[d] * j, v = b[1] + DZ[d] * k + DX[d] * j, i = i(u, v), y = b[4] + Math.max(0, k - flat);
            if (kind[i] == STREET && k <= flat && lv[i] == y || kind[i] == TOP && y >= ky) continue;
            boolean up = k > flat;
            lv[i] = (short) (Math.abs(j) == 3 && up ? y + 1 : y); kind[i] = Math.abs(j) == 3 && up ? FLANK : up ? STAIR : STREET; turn[i] = (byte) d; kept[i] = false;
        }
        int x = (int) Math.round(kx), z = (int) Math.round(kz), f = b[2]; // la fachada mira a la escalinata
        plot(Lot.CHURCH, x - DX[f] * 5, z - DZ[f] * 5, 13, 17, f, 6);
        int e = r.chance(.5) ? 1 : -1;
        plot(Lot.BELL, x + DX[f] * 2 - DZ[f] * 11 * e, z + DZ[f] * 2 + DX[f] * 11 * e, 9, 5, f, 4);
        return true;
    }

    /** Solar en lo alto del peñón, por su centro. */
    private void plot(Lot t, int x, int z, int w, int d, int f, int door) {
        int a = (f & 1) == 0 ? d : w, b = (f & 1) == 0 ? w : d;
        for (int v = z - b / 2; v < z - b / 2 + b; v++) for (int u = x - a / 2; u < x - a / 2 + a; u++) { kind[i(u, v)] = HOUSE; lv[i(u, v)] = (short) ky; }
        plots.add(new Plot(t, x - a / 2, z - b / 2, w, d, ky, f, door, r.next()));
    }

    /* ---------- puentes y escalinatas ---------- */

    private int[] root;

    private int find(int a) { while (root[a] != a) a = root[a] = root[root[a]]; return a; }

    private void join() {
        // tramos de calle
        int[] part = new int[G * G]; Arrays.fill(part, -1);
        int n = 0;
        for (int i = 0; i < part.length; i++) if (kind[i] == STREET && part[i] < 0) flood(part, i, n++);
        root = new int[n]; for (int k = 0; k < n; k++) root[k] = k;
        for (int k = 1; k < isles.size(); k++) bridge(isles.get(k), part);
        // escalinatas: todas las posibles, barajadas; entran las que unen algo y las que quedan lejos de otra
        List<int[]> all = new ArrayList<>();
        for (int v = 1; v < N - 1; v++) for (int u = 1; u < N - 1; u++) if (kind[i(u, v)] == STREET) for (int d = 0; d < 4; d++) { int[] c = flight(u, v, d); if (c != null) all.add(c); }
        for (int k = all.size() - 1; k > 0; k--) { int j = r.i(k + 1); int[] t = all.get(k); all.set(k, all.get(j)); all.set(j, t); }
        all.sort(java.util.Comparator.comparingInt(c -> c[4])); // primero las rectas y cortas
        List<int[]> made = new ArrayList<>();
        for (int pass = 0; pass < 2; pass++) for (int[] c : all) {
            int a = part[i(c[0], c[1])], b = part[i(c[0] + DX[c[2]] * c[3], c[1] + DZ[c[2]] * c[3])];
            if (a < 0 || b < 0) continue;
            boolean need = find(a) != find(b);
            if (pass == 0 ? !need : need) continue;
            double near = 1e9; for (int[] m : made) near = Math.min(near, Math.hypot(m[0] - c[0], m[1] - c[1]) + (lv[i(m[0], m[1])] == lv[i(c[0], c[1])] ? 0 : 14));
            if (pass == 1 && near < 34) continue;
            if (flight(c[0], c[1], c[2]) == null) continue; // otra le quitó el sitio
            carve(c); made.add(c); root[find(a)] = find(b);
        }
        // lo que no se alcanza desde el puerto vuelve a ser monte
        int[] sum = new int[n];
        for (int i = 0; i < part.length; i++) if (part[i] >= 0) sum[find(part[i])]++;
        int home = find(part[near(dockU, dockV + 27)]);
        for (int i = 0; i < part.length; i++) if (part[i] >= 0) { if (find(part[i]) == home) isles.get(own[i]).joined = true; else kind[i] = TOWN; }
        isles.get(0).joined &= sum[home] > 500; summit = find(part[foot]) == home;
        lonely();
    }

    private int near(int u, int v) {
        int b = -1; double m = 1e9;
        for (int y = v - 30; y <= v + 40; y++) for (int x = u - 30; x <= u + 30; x++) if (in(x, y) && kind[i(x, y)] == STREET && Math.hypot(x - u, y - v) < m) { m = Math.hypot(x - u, y - v); b = i(x, y); }
        return b;
    }

    private void flood(int[] part, int from, int id) {
        ArrayDeque<Integer> q = new ArrayDeque<>(); q.add(from); part[from] = id;
        while (!q.isEmpty()) { int i = q.poll(); for (int k : new int[]{i - 1, i + 1, i - G, i + G}) if (k >= 0 && k < part.length && part[k] < 0 && kind[k] == STREET && lv[k] == lv[i]) { part[k] = id; q.add(k); } }
    }

    /** Las terrazas a más de unos pasos de una calle dejan de ser pueblo. */
    private void lonely() {
        int[] far = new int[G * G]; Arrays.fill(far, 99);
        ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int i = 0; i < far.length; i++) if (kind[i] == STREET || kind[i] == STAIR) { far[i] = 0; q.add(i); }
        while (!q.isEmpty()) { int i = q.poll(); if (far[i] < 11) for (int k : new int[]{i - 1, i + 1, i - G, i + G}) if (kind[k] == TOWN && far[k] == 99 && (lv[k] == lv[i] || far[i] > 0 && kind[i] == STAIR)) { far[k] = far[i] + 1; q.add(k); } }
        for (int i = 0; i < far.length; i++) if (kind[i] == TOWN && far[i] == 99) wild(i);
    }

    /** {u, v, dirección de bajada, largo, nota} de una escalinata de tres de ancho desde esa calle hasta la de más abajo; null si no cabe. */
    private int[] flight(int u, int v, int d) {
        int top = lv[i(u, v)], low = top - STEP, n = 1, edge = 0;
        if (kind[i(u + DX[d], v + DZ[d])] != TOWN) return null;
        for (; n < 30; n++) {
            int i = i(u + DX[d] * n, v + DZ[d] * n);
            if (kind[i] == STREET) { if (lv[i] != low) return null; break; }
            if (kind[i] != TOWN || kept[i] || lv[i] != top && lv[i] != low) return null;
            if (lv[i] == low && edge == 0) edge = n; else if (lv[i] == top && edge > 0) return null;
        }
        if (n == 30 || n < 7 || edge == 0) return null;
        int skew = 0;
        for (int j = -1; j <= 1; j += 2) {
            int a = 0;
            for (int k = 0; k <= n; k++) {
                int i = i(u + DX[d] * k - DZ[d] * j, v + DZ[d] * k + DX[d] * j);
                if (kept[i] || kind[i] != TOWN && kind[i] != STREET || lv[i] != top && lv[i] != low) return null;
                if (kind[i] == STREET && k > 3 && k < n - 3) return null;
                if (lv[i] == low && a == 0) a = k;
            }
            skew += Math.abs(a - edge);
        }
        return new int[]{u, v, d, n, n + skew * 3, edge};
    }

    private void carve(int[] c) {
        int d = c[2], n = c[3], top = lv[i(c[0], c[1])], s = Math.max(1, Math.min(n - STEP, c[5] - 2));
        for (int j = -1; j <= 1; j++) for (int k = 1; k < n + 3; k++) {
            int i = i(c[0] + DX[d] * k - DZ[d] * j, c[1] + DZ[d] * k + DX[d] * j);
            if (kind[i] == STREET && (k < s || k >= s + STEP) || k >= n && kind[i] != TOWN) { if (k >= n) break; continue; }
            boolean step = k >= s && k < s + STEP;
            kind[i] = step ? STAIR : STREET; lv[i] = (short) (k < s ? top : step ? top - (k - s) : top - STEP); turn[i] = (byte) (d + 2 & 3);
        }
    }

    private void bridge(Isle o, int[] part) {
        int d = o.side, a = isles.indexOf(o.parent), b = isles.indexOf(o), best = 9999;
        Bridge got = null;
        for (int t = 8; t < N - 8; t++) {
            // última calle de una isla y primera de la otra en esta línea
            int from = -1, to = -1;
            for (int k = 8; k < N - 8; k++) {
                int s = DX[d] + DZ[d] > 0 ? k : N - 1 - k, u = DX[d] != 0 ? s : t, v = DX[d] != 0 ? t : s, i = i(u, v);
                if (kind[i] != STREET) continue;
                if (own[i] == a && to < 0) from = i; else if (own[i] == b && from >= 0) { to = i; break; }
            }
            if (from < 0 || to < 0) continue;
            int u = from % G - M, v = from / G - M, n = Math.abs(to % G - M - u) + Math.abs(to / G - M - v), la = lv[from], lb = lv[to], i0 = 1, i1 = n - 1;
            if (n < 16 || n > 120) continue;
            while (i0 < n && kind[from + i0 * step(d)] == TOWN && lv[from + i0 * step(d)] == la) i0++;
            while (i1 > i0 && kind[from + i1 * step(d)] == TOWN && lv[from + i1 * step(d)] == lb) i1--;
            if ((i1 - i0) < Math.abs(la - lb) * 1.6 + 6) continue;
            Bridge q = new Bridge(u, v, d, n + 1, la, lb, i0, i1, Math.max(1, Math.round((i1 - i0) / 13f)));
            int bad = 0;
            for (int k = 1; k < n && bad < 99; k++) for (int j = -2; j <= 2; j++) {
                int i = i(u + DX[d] * k - DZ[d] * j, v + DZ[d] * k + DX[d] * j);
                if (lv[i] > q.deck(k) || kept[i]) bad = 99;
                else if (kind[i] == STREET && Math.abs(j) < 2 && k > 2 && k < n - 2) bad += lv[i] > q.deck(k) - 5 ? 99 : 1;
            }
            int c = n + Math.abs(la - lb) * 2 + bad - Math.min(la, 16);
            if (bad < 99 && c < best) { best = c; got = q; }
        }
        if (got == null) return;
        bridges.add(got);
        root[find(part[i(got.u + DX[d] * (got.n - 1), got.v + DZ[d] * (got.n - 1))])] = find(part[i(got.u, got.v)]);
        for (int k = 0; k < got.n; k++) for (int j = -2; j <= 2; j++) {
            int i = i(got.u + DX[d] * k - DZ[d] * j, got.v + DZ[d] * k + DX[d] * j);
            if (kind[i] == TOWN && (k < got.i0 || k > got.i1)) { kind[i] = STREET; part[i] = part[i(k < got.i0 ? got.u : got.u + DX[d] * (got.n - 1), k < got.i0 ? got.v : got.v + DZ[d] * (got.n - 1))]; lv[i] = (short) got.deck(k); } else if (kind[i] != STREET) kept[i] = true;
        }
    }

    private static int step(int d) { return DX[d] + DZ[d] * G; }

    /* ---------- plazas y solares ---------- */

    private void squares() {
        List<int[]> l = cells(STREET);
        List<int[]> made = new ArrayList<>();
        for (int[] c : l) {
            if (made.size() >= isles.size() + 3) break;
            boolean ok = true; for (int[] m : made) ok &= Math.hypot(m[0] - c[0], m[1] - c[1]) > 46;
            if (!ok) continue;
            int n = 0, q = own[i(c[0], c[1])] == 0 ? 7 : 5;
            for (int v = -q; v <= q; v++) for (int u = -q; u <= q; u++) if (Math.hypot(u, v) <= q + .3) { int i = i(c[0] + u, c[1] + v); if (kind[i] == TOWN && lv[i] == lv[i(c[0], c[1])] && !kept[i]) n++; }
            if (n < q * q * 1.35) continue;
            for (int v = -q; v <= q; v++) for (int u = -q; u <= q; u++) if (Math.hypot(u, v) <= q + .3) { int i = i(c[0] + u, c[1] + v); if (kind[i] == TOWN && lv[i] == lv[i(c[0], c[1])] && !kept[i]) kind[i] = PLAZA; }
            made.add(c);
        }
        for (int[] c : made) for (int k = 0; k < 30; k++) { // en cada una, un árbol en su alcorque
            int u = c[0] + r.i(-5, 5), v = c[1] + r.i(-5, 5);
            boolean ok = true; for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) ok &= kind[i(u + a, v + b)] == PLAZA;
            if (ok) { things.add(new Thing(r.chance(.6) ? "olive" : "fountain", u, v, lv[i(u, v)], r.next())); kept[i(u, v)] = true; break; }
        }
    }

    /** Columnas de ese tipo, barajadas. */
    private List<int[]> cells(byte k) {
        List<int[]> l = new ArrayList<>();
        for (int v = 4; v < N - 4; v++) for (int u = 4; u < N - 4; u++) if (kind[i(u, v)] == k) l.add(new int[]{u, v});
        for (int q = l.size() - 1; q > 0; q--) { int j = r.i(q + 1); int[] t = l.get(q); l.set(q, l.get(j)); l.set(j, t); }
        return l;
    }

    private static final int[][] SIZES = {{11, 8}, {9, 8}, {10, 7}, {8, 7}, {7, 7}, {9, 6}, {7, 6}, {6, 6}, {6, 5}, {5, 5}};

    private void lots() {
        List<int[]> l = cells(TOWN);
        // primero lo singular, con hueco de sobra entre sí
        special(l, Lot.MILL, 11, 11, 5, 5, 60, true);
        special(l, Lot.CHAPEL, 7, 10, 3, isles.size(), 55, false);
        special(l, Lot.BELL, 9, 5, 4, 3, 70, false);
        special(l, Lot.TAVERN, 11, 8, 3, 4, 50, false);
        special(l, Lot.SHOP, 8, 7, 3, 5, 45, false);
        int big = 0;
        for (int pass = 0; pass < 2; pass++) for (int[] c : l) {
            if (kind[i(c[0], c[1])] != TOWN) continue;
            int skip = pass == 0 ? r.i(5) : 3;
            boolean done = false;
            for (int k = skip; k < SIZES.length && !done; k++) for (int d = 0; d < 4 && !done; d++) {
                int w = SIZES[k][0], e = SIZES[k][1];
                done = place(null, c[0], c[1], d, w, e, r.i(1, w - 2));
            }
            if (done) big++;
        }
    }

    private void special(List<int[]> l, Lot t, int w, int d, int door, int n, double gap, boolean high) {
        List<int[]> q = new ArrayList<>(l);
        if (high) q.sort(java.util.Comparator.comparingDouble(c -> -soft[i(c[0], c[1])] - (isles.get(own[i(c[0], c[1])]).shape == Shape.LOW ? 26 : 0) - Rand.at(seed ^ 41, c[0] / 12, c[1] / 12) * 14));
        List<Plot> made = new ArrayList<>();
        for (int[] c : q) {
            if (made.size() >= n) return;
            boolean ok = true; for (Plot p : made) ok &= Math.hypot(p.u - c[0], p.v - c[1]) > gap;
            if (!ok) continue;
            for (int f = 0; f < 4; f++) if ((t != Lot.MILL || sweep(c[0], c[1], f, false)) && place(t, c[0], c[1], f, w, d, door)) { made.add(plots.get(plots.size() - 1)); if (t == Lot.MILL) sweep(c[0], c[1], f, true); break; }
        }
    }

    /** El disco de las aspas de un molino con la puerta en (u, v): ¿está despejado? Con mark, deja de jardín lo que tendría una casa demasiado alta. */
    private boolean sweep(int u, int v, int f, boolean mark) {
        int y = lv[i(u, v)];
        for (int k = -9; k <= 9; k++) for (int a = mark ? -1 : 1; a <= (mark ? 3 : 1); a++) {
            int i = i(u + DX[f] * a - DZ[f] * k, v + DZ[f] * a + DX[f] * k); double low = y + 13 - Math.sqrt(Math.max(0, 64 - k * k));
            if (mark) { if (kind[i] == TOWN && lv[i] + 8 >= low) kind[i] = GARDEN; } else if (lv[i] + 3 >= low || lv[i] + 8 >= low && kind[i] == HOUSE) return false;
        }
        return true;
    }

    /**
     * Prueba un solar cuya puerta cae en (u, v) y mira hacia f, a una calle a tres pasos como mucho. Puede comerse algo de la terraza de arriba y asomarse a la de abajo.
     * Con t nulo, el tipo se sortea.
     */
    private boolean place(Lot t, int u, int v, int f, int w, int d, int door) {
        int y = lv[i(u, v)], walk = 0;
        for (int k = 1; k <= 3 && walk == 0; k++) { int i = i(u + DX[f] * k, v + DZ[f] * k); if (lv[i] != y) return false; if (kind[i] == STREET || kind[i] == PLAZA || kind[i] == QUAY) walk = k; else if (kind[i] != TOWN && kind[i] != YARD || kept[i]) return false; }
        if (walk == 0) return false;
        int bx = -DX[f], bz = -DZ[f], sx = -DZ[f], sz = DX[f]; // hacia el fondo y hacia su derecha mirando desde la calle... la izquierda del plano girado
        int up = 0, down = 0;
        for (int a = 0; a < d; a++) for (int b = 0; b < w; b++) {
            int i = i(u + bx * a + sx * (b - door), v + bz * a + sz * (b - door));
            if (kind[i] != TOWN || kept[i]) return false;
            if (lv[i] == y + STEP) up++; else if (lv[i] == y - STEP) down++; else if (lv[i] != y) return false;
        }
        if (up > w * d * .45 || down > w * d * .3) return false;
        for (int k = 1; k < walk; k++) { int i = i(u + DX[f] * k, v + DZ[f] * k); kind[i] = YARD; kept[i] = true; }
        kept[i(u + DX[f] * walk, v + DZ[f] * walk)] = true; // sin muro ante la puerta
        int u0 = 9999, v0 = 9999;
        for (int a = 0; a < d; a++) for (int b = 0; b < w; b++) {
            int x = u + bx * a + sx * (b - door), z = v + bz * a + sz * (b - door), i = i(x, z);
            kind[i] = HOUSE; lv[i] = (short) y; u0 = Math.min(u0, x); v0 = Math.min(v0, z);
        }
        if (t == null) t = pick(w, d, y, own[i(u, v)]);
        plots.add(new Plot(t, u0, v0, w, d, y, f, door, r.next()));
        return true;
    }

    private Lot pick(int w, int d, int y, int isle) {
        if (y == 1) return r.chance(.75) && w >= 6 && d >= 6 ? Lot.FISHER : Lot.CUBE;
        if (Math.min(w, d) >= 7 && r.chance(.3)) return Lot.ROUND;
        if (w >= 9 && d >= 7) return r.pick(Lot.TRIPLE, Lot.PATIO, Lot.TWO, Lot.TRIPLE);
        if (w >= 7 && d >= 6) return r.pick(Lot.TWO, Lot.VAULT, Lot.DOME, Lot.TWO, Lot.VAULT, Lot.CUBE);
        return r.pick(Lot.CUBE, Lot.VAULT, Lot.CUBE, Lot.TWO, Lot.DOME);
    }

    private void finish() {
        for (int[] c : cells(TOWN)) { int i = i(c[0], c[1]); kind[i] = Noise.n2(seed ^ 51, c[0] / 8., c[1] / 8.) > .5 ? GARDEN : YARD; }
        List<int[]> g = cells(GARDEN), t = new ArrayList<>();
        for (int[] c : g) {
            boolean ok = !kept[i(c[0], c[1])]; for (int[] o : t) ok &= Math.hypot(o[0] - c[0], o[1] - c[1]) > 7;
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) ok &= kind[i(c[0] + a, c[1] + b)] != HOUSE && lv[i(c[0] + a, c[1] + b)] == lv[i(c[0], c[1])];
            if (!ok || t.size() > 60) continue;
            t.add(c); things.add(new Thing(r.pick("tree", "tree", "olive", "cypress"), c[0], c[1], lv[i(c[0], c[1])], r.next()));
        }
        // faroles junto a las calles, y en el muelle bultos y norays
        List<int[]> l = new ArrayList<>();
        for (byte k : new byte[]{YARD, GARDEN}) for (int[] c : cells(k)) {
            int i = i(c[0], c[1]); boolean by = false, ok = !kept[i];
            for (int d = 0; d < 4; d++) { int e = i(c[0] + DX[d], c[1] + DZ[d]); by |= kind[e] == STREET && lv[e] == lv[i]; ok &= kind[e] != STAIR && kind[e] != HOUSE; }
            for (int[] o : l) ok &= Math.hypot(o[0] - c[0], o[1] - c[1]) > 17;
            if (by && ok) { l.add(c); kept[i] = true; things.add(new Thing("lamp", c[0], c[1], lv[i], r.next())); }
        }
        l.clear();
        for (int[] c : cells(QUAY)) {
            boolean ok = l.size() < 16, edge = false;
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) { byte e = kind[i(c[0] + a, c[1] + b)]; ok &= e == QUAY || e == WILD && b < 0; edge |= e == WILD; }
            for (int[] o : l) ok &= Math.hypot(o[0] - c[0], o[1] - c[1]) > 7;
            for (Pier o : piers) ok &= Math.abs(o.u - c[0]) > 4;
            if (ok) { l.add(c); things.add(new Thing(edge ? r.pick("bollard", "lamp", "bollard") : "cargo", c[0], c[1], 1, r.next())); }
        }
    }
}
