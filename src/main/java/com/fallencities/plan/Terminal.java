package com.fallencities.plan;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Sitio de la estación de superficie de una metrópolis y recorrido de su vía. Cada estación tiene pareja en una metrópolis
 * vecina y entre las dos tienden la vía: cada una pone su mitad y se juntan a medio camino. Sin pareja no hay estación.
 * Se decide solo con el terreno, sin planear ciudades ni carreteras, porque lo consultan casi todas las estructuras del campo.
 *
 * Todo va en coordenadas propias: f = bloques hacia fuera desde la fachada, q = bloques hacia la derecha.
 * path[n] = q de la vía en f = START + n * CELL. mate = sitio de la estación del otro extremo.
 */
public record Terminal(Site site, Site mate, int dx, int dz, int ox, int oz, int[] path) {
    /** Fondo de la estación, el de la explanada que tiene delante, su medio ancho, y eje (q) de cada una de sus cuatro vías. */
    public static final int DEPTH = 54, FORE = 14, LEFT = -21, RIGHT = 22;
    public static final int[] BAYS = {-12, -4, 4, 12};
    /** Vía que sigue hacia el campo. */
    public static final int MAIN = 4;
    /** La playa de vías acaba en START; después van tramos de CELL bloques hasta el punto de encuentro. */
    public static final int START = 100, CELL = 32;
    /** Tramos de la media línea: ni menos que esto, para que haya sitio de cambiar de altura. */
    private static final int LEAST = 8, BAND = 4;

    public int cells() { return path.length - 1; }

    /** f del punto en que se encuentra con la media línea de la pareja. */
    public int end() { return START + cells() * CELL; }

    public int x(int f, int q) { return ox + f * dx - q * dz; }

    public int z(int f, int q) { return oz + f * dz + q * dx; }

    public int f(int x, int z) { return (x - ox) * dx + (z - oz) * dz; }

    public int q(int x, int z) { return (z - oz) * dx - (x - ox) * dz; }

    /** ¿Está cerca de la estación o de la vía? */
    public boolean near(int x, int z, int m) {
        int f = f(x, z), q = q(x, z);
        if (f < -40 - m || f > end() + 8 + m) return false;
        if (f <= START) return q >= LEFT - m - 4 && q <= RIGHT + m + 4;
        int n = Math.min(cells() - 1, (f - START) / CELL), a = Math.max(0, n - m / CELL - 1), b = Math.min(cells(), n + 1 + m / CELL + 1);
        int lo = path[a], hi = path[a];
        for (int i = a + 1; i <= b; i++) { lo = Math.min(lo, path[i]); hi = Math.max(hi, path[i]); }
        return q >= lo - 6 - m && q <= hi + 6 + m;
    }

    /** ¿Algo de radio m en (x,z) pisaría la estación, sus desvíos o la vía? Lo usa quien pone cosas en el campo. */
    public boolean blocks(int x, int z, int m) {
        int f = f(x, z), q = q(x, z);
        if (f < -40 - m || f > end() + 8 + m) return false;
        if (f - m < DEPTH + 44 && q >= LEFT - m && q <= RIGHT + m) return true;
        if (f + m < DEPTH) return false;
        // la vía va en diagonal y con curvas: algo más que la distancia a la recta entre nudos
        double reach = (m + 8) * 1.15;
        int a = Math.max(0, Math.min(cells() - 1, Math.floorDiv(f - m - START, CELL))), b = Math.max(0, Math.min(cells() - 1, Math.floorDiv(f + m - START, CELL)));
        for (int n = a; n <= b; n++) {
            double u = Math.max(0, Math.min(1, (f - START - n * CELL) / (double) CELL));
            if (Math.abs(q - path[n] - (path[n + 1] - path[n]) * u) <= reach) return true;
        }
        return false;
    }

    /* ---------- elección ---------- */

    /** Las dos estaciones de la vía entre las metrópolis a y b (a al oeste o al norte de b), o null si no cabe. */
    static Terminal[] link(WorldPlan w, Site a, Site b) {
        boolean x = a.gz() == b.gz();
        int au = x ? a.cx() : a.cz(), av = x ? a.cz() : a.cx(), bu = x ? b.cx() : b.cz(), bv = x ? b.cz() : b.cx();
        int mu = (au + bu) / 2 + (int) ((a.R() - b.R()) * .65), mv = (av + bv) / 2; // punto de encuentro
        Terminal one = side(w, a, b, x, 1, mu, mv);
        if (one == null) return null;
        Terminal two = side(w, b, a, x, -1, mu, mv);
        return two == null ? null : new Terminal[]{one, two};
    }

    /** La estación de s, que sale en sentido d por el eje x (o z) hasta (mu, mv). */
    private static Terminal side(WorldPlan w, Site s, Site mate, boolean x, int d, int mu, int mv) {
        int dx = x ? d : 0, dz = x ? 0 : d, turn = x ? d : -d, cu = x ? s.cx() : s.cz(), cv = x ? s.cz() : s.cx();
        List<double[]> l = new ArrayList<>(); // nota, ox, oz, q final, tramos
        for (double p : new double[]{.24, -.24, .36, -.36, .48, -.48}) {
            int lat = (int) (Math.signum(p) * Math.max(120, Math.abs(p) * s.R()));
            lat += Math.floorMod((mv - cv) * turn - lat - MAIN + 4, 8) - 4; // la vía solo se desplaza de 8 en 8
            int q = (mv - cv) * turn - lat, f = (int) (s.R() * 1.3);
            while (f > 0 && outside(s, dx, dz, f - 6, lat)) f -= 6;
            f += 50; // las manzanas del borde asoman un poco
            int far = (mu - cu) * d, n = Math.floorDiv(far - f - START, CELL);
            if (n < Math.max(LEAST, (Math.abs(q - MAIN) + 15) / 16 + 3)) continue;
            f = far - START - n * CELL;
            int u = cu + f * d, v = cv + lat * turn, ox = x ? u : v, oz = x ? v : u;
            double note = rough(w, s, dx, dz, ox, oz);
            if (note < 90) l.add(new double[]{note + Math.abs(q) * .02, ox, oz, q, n});
        }
        l.sort(Comparator.comparingDouble(a -> a[0]));
        for (double[] a : l.subList(0, Math.min(3, l.size()))) {
            Terminal h = new Terminal(s, mate, dx, dz, (int) a[1], (int) a[2], new int[(int) a[4] + 1]);
            if (h.route(w, (int) (a[3] - MAIN) / 8)) return h;
        }
        return null;
    }

    private static boolean outside(Site s, int dx, int dz, int f, int lat) {
        for (int q = -36; q <= 36; q += 12) if (City.dist(s.seed(), s.R(), f * dx - (lat + q) * dz, f * dz + (lat + q) * dx) < 1) return false;
        return true;
    }

    /** Lo desigual que es el solar de la estación, y a grandes rasgos la salida. */
    private static double rough(WorldPlan w, Site s, int dx, int dz, int ox, int oz) {
        double[] h = new double[35];
        int n = 0;
        double bad = 0;
        for (int f = -16; f <= 80; f += 16) for (int q = -32; q <= 32; q += 16) { int y = w.t.near(ox + f * dx - q * dz, oz + f * dz + q * dx); if (y < w.t.sea) bad += 3; h[n++] = Math.max(y, w.t.sea); }
        Arrays.sort(h, 0, n);
        double m = h[n / 2], v = 0;
        for (int i = 0; i < n; i++) v += Math.abs(h[i] - m);
        v = v / n * 3 + bad;
        double last = m, line = 0;
        for (int f = START; f <= START + LEAST * CELL; f += CELL) { int y = w.t.near(ox + f * dx, oz + f * dz); line += Math.abs(Math.max(y, w.t.sea) - last) + (y < w.t.sea ? 3 : 0); last = Math.max(y, w.t.sea); }
        return v + line * .3;
    }

    /**
     * Reparte los desplazamientos laterales hasta q = MAIN + 8 * goal siguiendo el terreno más llano, en una franja en torno a la
     * rampa directa; el último tramo va recto. false si no hay paso: se metería en una de las dos ciudades o en Tokio-3.
     */
    private boolean route(WorldPlan w, int goal) {
        int n = cells(), W = 2 * BAND + 1;
        int[] mid = new int[n + 1];
        for (int i = 0; i <= n; i++) mid[i] = (int) Math.round(goal * Math.max(0, Math.min(1, i / (double) (n - 2))));
        double[][] c = new double[n + 1][W];
        int[][] from = new int[n + 1][W];
        for (double[] a : c) Arrays.fill(a, 1e9);
        c[0][BAND] = 0;
        for (int i = 0; i < n; i++) for (int a = 0; a < W; a++) if (c[i][a] < 1e8) for (int e = -2; e <= 2; e++) {
            int j = mid[i] + a - BAND, b = j + e - mid[i + 1] + BAND;
            if (b < 0 || b >= W || i == n - 1 && e != 0) continue;
            double v = c[i][a] + Math.abs(e) * 1.2, last = -1;
            for (int k = 0; k <= 2; k++) {
                int f = START + i * CELL + k * 16, q = MAIN + j * 8 + e * 4 * k, px = x(f, q), pz = z(f, q), y = w.t.near(px, pz);
                double g = Math.max(y, w.t.sea);
                if (y < w.t.sea) v += 5;
                if (last >= 0) v += Math.abs(g - last) * .7;
                last = g;
                if (inside(site, px, pz) || inside(mate, px, pz) || w.tokyoNear(px, pz, 80)) v += 1e6;
            }
            if (v < c[i + 1][b]) { c[i + 1][b] = v; from[i + 1][b] = a; }
        }
        int a = goal - mid[n] + BAND;
        if (c[n][a] >= 1e6) return false;
        for (int i = n; i >= 0; i--) { path[i] = MAIN + (mid[i] + a - BAND) * 8; a = from[i][a]; }
        return true;
    }

    private static boolean inside(Site s, int x, int z) { return Math.abs(x - s.cx()) < s.R() * 1.4 && Math.abs(z - s.cz()) < s.R() * 1.4 && City.dist(s.seed(), s.R(), x - s.cx(), z - s.cz()) < 1.05; }
}
