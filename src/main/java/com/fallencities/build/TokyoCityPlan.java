package com.fallencities.build;

import com.fallencities.plan.Tokyo;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Trazado de la ciudad de la meseta: un panal de manzanas hexagonales, cuatro avenidas rectas hasta el borde, cuatro diagonales,
 * dos rondas hexagonales, estanques y el reparto de edificios. Depende solo del sitio; no toca bloques.
 * <p>
 * Las coordenadas de dentro son relativas al centro de la ciudad: u hacia el este y v hacia el sur.
 */
public final class TokyoCityPlan {
    /** Qué hay en el suelo de cada columna. */
    public static final byte LOT = 0, AVENUE = 1, STREET = 2, WALK = 3, PLAZA = 4, POND = 5, RIM = 6, HATCH = 7, FRAME = 8, EDGE = 9, BUILD = 10, OUT = 11;
    /** Radio del panal, de la plaza y medio ancho de las avenidas. */
    public static final int CELL = 27, PLAZA_R = 31, AVE = 6;

    public enum Kind { TOWER, BLOCK, ARMOR, HOUSE, HALL, MAST, SPIRE }

    /** Edificio: esquina (absoluta), medidas en planta, plantas y variante. Los iguales comparten volumen. */
    public record Bld(Kind kind, int x0, int z0, int w, int d, int floors, int variant) {
        public long key() { return (((long) kind.ordinal() << 40) | ((long) w << 32) | ((long) d << 24) | ((long) floors << 8) | variant); }
    }

    public final Tokyo t;
    public final List<Bld> all = new ArrayList<>();
    private final Map<Long, List<Bld>> chunks = new HashMap<>();
    private final byte[] code;
    private final int R, N;

    private static final Map<Long, TokyoCityPlan> CACHE = new ConcurrentHashMap<>();

    public static TokyoCityPlan of(Tokyo t) { return CACHE.computeIfAbsent(Rand.hash(t.seed, t.x, t.z, t.top), k -> new TokyoCityPlan(t)); }

    private TokyoCityPlan(Tokyo t) {
        this.t = t; R = Tokyo.R; N = 2 * R + 1;
        code = new byte[N * N];
        ground();
        ponds();
        twins();
        special();
        fill();
        for (Bld b : all)
            for (int cx = b.x0 >> 4; cx <= (b.x0 + b.w - 1) >> 4; cx++)
                for (int cz = b.z0 >> 4; cz <= (b.z0 + b.d - 1) >> 4; cz++) chunks.computeIfAbsent((long) cx << 32 | cz & 0xffffffffL, k -> new ArrayList<>()).add(b);
    }

    public List<Bld> chunk(int cx, int cz) { return chunks.getOrDefault((long) cx << 32 | cz & 0xffffffffL, List.of()); }

    /** Suelo en la columna (u, v) respecto al centro. */
    public byte at(int u, int v) { return Math.abs(u) > R || Math.abs(v) > R ? OUT : code[(v + R) * N + u + R]; }

    private void put(int u, int v, byte c) { if (Math.abs(u) <= R && Math.abs(v) <= R) code[(v + R) * N + u + R] = c; }

    /* ---------- suelo ---------- */

    /** Norma del hexágono de lados arriba y abajo: la distancia al centro a lo largo de la perpendicular al lado más cercano. */
    public static double hex(double u, double v) { return Math.max(Math.abs(v), Math.abs(u) * .8660254 + Math.abs(v) * .5); }

    /** Celda del panal que contiene el punto: centro (u, v). */
    public static int[] cell(int u, int v) {
        double q = 2. / 3 * u / CELL, r = (-u / 3. + Math.sqrt(3) / 3 * v) / CELL, s = -q - r;
        long a = Math.round(q), b = Math.round(r), c = Math.round(s);
        double da = Math.abs(a - q), db = Math.abs(b - r), dc = Math.abs(c - s);
        if (da > db && da > dc) a = -b - c; else if (db > dc) b = -a - c;
        return centre((int) a, (int) b);
    }

    private static int[] centre(int a, int b) { return new int[]{(int) Math.round(CELL * 1.5 * a), (int) Math.round(CELL * Math.sqrt(3) * (b + a / 2.))}; }

    private void ground() {
        for (int v = -R; v <= R; v++) for (int u = -R; u <= R; u++) {
            double d = Math.hypot(u, v);
            byte c = LOT;
            if (d > R + .3) c = OUT;
            else if (d > R - 2) c = EDGE;
            else if (d <= PLAZA_R) c = PLAZA;
            else {
                int au = Math.abs(u), av = Math.abs(v);
                double diag = Math.min(Math.abs(u - v), Math.abs(u + v)) * .7071, h = hex(u, v);
                int[] k = cell(u, v);
                double edge = CELL * .8660254 - hex(u - k[0], v - k[1]);
                double ave = Math.min(Math.min(au - AVE, av - AVE), diag - 4);
                double ring = Math.min(Math.abs(h - 100) - 4, Math.abs(h - 172) - 4);
                double street = Math.min(edge - 2.2, Math.min(d - PLAZA_R - 4, R - 9 - d));
                if (ave <= 0 || ring <= 0) c = AVENUE;
                else if (street <= 0) c = STREET;
                else if (ave <= 2.5 || ring <= 2.5 || street <= 2) c = WALK;
            }
            put(u, v, c);
        }
        // compuertas: una placa sobre cada edificio colgado, con su marco
        for (Tokyo.Hang h : t.hanging()) {
            int hu = h.x() - t.x, hv = h.z() - t.z, m = h.half() + 1;
            for (int b = -m; b <= m; b++) for (int a = -m; a <= m; a++) {
                if (at(hu + a, hv + b) == OUT || at(hu + a, hv + b) == PLAZA) continue;
                put(hu + a, hv + b, Math.max(Math.abs(a), Math.abs(b)) <= h.half() ? HATCH : FRAME);
            }
        }
    }

    /** Estanques hexagonales en algunas celdas del anillo medio. */
    private void ponds() {
        Rand r = new Rand(Rand.hash(t.seed, 11, 3));
        List<int[]> cells = cells(62, 165);
        int made = 0;
        for (int k = 0; k < 200 && made < 7 && !cells.isEmpty(); k++) {
            int[] c = cells.remove(r.i(cells.size()));
            int n = 0, free = 0;
            for (int v = -16; v <= 16; v++) for (int u = -18; u <= 18; u++) {
                if (hex(u, v) > 13) continue;
                n++;
                byte q = at(c[0] + u, c[1] + v);
                if (q == LOT || q == WALK || q == STREET) free++;
            }
            if (free < n * .97) continue;
            for (int v = -17; v <= 17; v++) for (int u = -19; u <= 19; u++) {
                double h = hex(u, v);
                if (h <= 11) put(c[0] + u, c[1] + v, POND);
                else if (h <= 13.2) put(c[0] + u, c[1] + v, RIM);
            }
            made++;
        }
    }

    /** Centros de celda cuya distancia al centro está entre lo y hi. */
    private List<int[]> cells(double lo, double hi) {
        List<int[]> l = new ArrayList<>();
        for (int a = -7; a <= 7; a++) for (int b = -10; b <= 10; b++) {
            int[] c = centre(a, b);
            double d = Math.hypot(c[0], c[1]);
            if (d >= lo && d <= hi) l.add(c);
        }
        return l;
    }

    /* ---------- edificios ---------- */

    /** ¿Se puede edificar en el rectángulo? strict = tampoco sobre calles ni aceras. */
    private boolean free(int u0, int v0, int w, int d, int gap, boolean strict) {
        for (int v = v0 - gap; v < v0 + d + gap; v++) for (int u = u0 - gap; u < u0 + w + gap; u++) {
            byte c = at(u, v);
            boolean inside = u >= u0 && u < u0 + w && v >= v0 && v < v0 + d;
            if (c == BUILD && (inside || gap > 0)) return false;
            if (!inside) continue;
            if (c != LOT && (strict || c != STREET && c != WALK)) return false;
        }
        return true;
    }

    private void add(Kind k, int u0, int v0, int w, int d, int floors, int variant) {
        for (int v = v0; v < v0 + d; v++) for (int u = u0; u < u0 + w; u++) put(u, v, BUILD);
        all.add(new Bld(k, t.x + u0, t.z + v0, w, d, floors, variant));
    }

    /** Alto máximo de una torre: hasta casi el límite del mundo. */
    public int skyFloors() { return Math.max(16, Math.min(34, (319 - t.top - 26) / 5)); }

    /** Las dos torres gemelas, a ambos lados de una avenida y lo más cerca posible de la plaza. */
    private void twins() {
        double best = 1e18;
        int bu = 0, bv = 0, bs = -1;
        for (int side = 0; side < 4; side++) for (int far = 56; far <= 150; far++) for (int off = 17; off <= 34; off++) {
            double s = far * 1.0 + off * 2 + side * 25;
            if (s >= best) continue;
            int[] a = turned(side, -off, -far), b = turned(side, off, -far);
            if (free(a[0] - 12, a[1] - 12, 25, 25, 0, false) && free(b[0] - 12, b[1] - 12, 25, 25, 0, false)) { best = s; bu = far; bv = off; bs = side; }
        }
        if (bs < 0) return;
        int[] a = turned(bs, -bv, -bu), b = turned(bs, bv, -bu);
        // variante: 0 y 1 con la avenida en eje x; 2 y 3 en eje z
        boolean alongX = a[1] == b[1];
        int[] w = alongX == a[0] < b[0] ? a : b, e = w == a ? b : a;
        add(Kind.SPIRE, w[0] - 12, w[1] - 12, 25, 25, skyFloors(), alongX ? 0 : 2);
        add(Kind.SPIRE, e[0] - 12, e[1] - 12, 25, 25, skyFloors(), alongX ? 1 : 3);
    }

    /** El punto (u, v) del lado norte, llevado al lado k. */
    private static int[] turned(int k, int u, int v) {
        return switch (k) { case 1 -> new int[]{-u, -v}; case 2 -> new int[]{-v, u}; case 3 -> new int[]{v, -u}; default -> new int[]{u, v}; };
    }

    /** Mástiles de lanzamiento y naves de máquinas, antes que las casas para que tengan sitio. */
    private void special() {
        Rand r = new Rand(Rand.hash(t.seed, 13, 5));
        int masts = 0, halls = 0;
        double side = r.d(0, Math.PI * 2);
        // mástiles: un grupo en un mismo barrio, más allá de la primera ronda
        for (int k = 0; k < 2500 && masts < 6; k++) {
            double ang = side + r.d(-.55, .55), d = r.d(112, 205);
            int u = (int) (Math.cos(ang) * d) - 7, v = (int) (Math.sin(ang) * d) - 7;
            if (free(u, v, 15, 15, 4, false)) { add(Kind.MAST, u, v, 15, 15, 0, masts % 2); masts++; }
        }
        for (int k = 0; k < 4000 && halls < 6; k++) {
            double ang = halls * Math.PI / 3 + r.d(-.45, .45), d = r.d(60, 168);
            int u = (int) (Math.cos(ang) * d) - 10, v = (int) (Math.sin(ang) * d) - 7;
            if (free(u, v, 21, 15, 2, false)) { add(Kind.HALL, u, v, 21, 15, 1, halls % 3); halls++; }
        }
    }

    /** El resto, manzana a manzana y de mayor a menor. */
    private void fill() {
        List<int[]> cells = cells(0, R + CELL);
        cells.sort(Comparator.<int[]>comparingDouble(c -> Math.hypot(c[0], c[1])).thenComparingInt(c -> c[0]).thenComparingInt(c -> c[1]));
        for (int[] c : cells) {
            Rand r = new Rand(Rand.hash(t.seed, c[0], c[1], 21));
            double d = Math.hypot(c[0], c[1]);
            int[] sizes = d < 100 ? new int[]{19, 17, 15, 13, 11, 9} : d < 172 ? new int[]{15, 13, 11, 9} : new int[]{9, 7};
            for (int s : sizes) {
                for (boolean found = true; found; ) {
                    found = false;
                    int best = 1 << 30, bu = 0, bv = 0;
                    for (int v = c[1] - 24; v <= c[1] + 24; v++) for (int u = c[0] - 27; u <= c[0] + 27; u++) {
                        int score = Math.abs(u - c[0]) + Math.abs(v - c[1]);
                        if (score >= best) continue;
                        int[] k = cell(u, v);
                        if (k[0] != c[0] || k[1] != c[1]) continue;
                        if (free(u - s / 2, v - s / 2, s, s, 1, true)) { best = score; bu = u - s / 2; bv = v - s / 2; found = true; }
                    }
                    if (found) place(r, Math.hypot(bu + s / 2, bv + s / 2), bu, bv, s);
                }
            }
        }
    }

    private void place(Rand r, double d, int u, int v, int s) {
        if (s <= 9) { add(Kind.HOUSE, u, v, s, s, r.chance(.6) ? 2 : 1, r.i(3)); return; }
        int floors;
        if (d < 72) floors = 14 + 3 * r.i(4);
        else if (d < 100) floors = 10 + 2 * r.i(4);
        else if (d < 140) floors = 6 + r.i(3);
        else floors = 4 + r.i(3);
        floors = Math.min(floors, skyFloors() - 6);
        if (s < 13) floors = Math.min(floors, 8);
        else if (s < 15) floors = Math.min(floors, 16);
        Kind k = s >= 13 && r.chance(.16) ? Kind.ARMOR : d < 120 ? Kind.TOWER : Kind.BLOCK;
        if (k == Kind.ARMOR) floors = Math.min(floors, 9);
        add(k, u, v, s, s, floors, r.i(k == Kind.ARMOR ? 2 : 3));
    }
}
