package com.fallencities.plan;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Sitio de la estación de superficie de una metrópolis y recorrido de la vía que sale de ella. Se decide solo con el terreno,
 * sin planear la ciudad, para que se pueda preguntar por él desde lejos (compat/RailPlacement).
 *
 * Todo va en coordenadas propias: f = bloques hacia fuera desde la fachada, q = bloques hacia la derecha.
 * path[n] = q de la vía en f = START + n * CELL.
 */
public record Terminal(Site site, int dx, int dz, int ox, int oz, int[] path) {
    /** Fondo de la estación, el de la explanada que tiene delante, su medio ancho, y eje (q) de cada una de sus cuatro vías. */
    public static final int DEPTH = 54, FORE = 14, LEFT = -21, RIGHT = 22;
    public static final int[] BAYS = {-12, -4, 4, 12};
    /** Vía que sigue hacia el campo. */
    public static final int MAIN = 4;
    /** La playa de vías acaba en START; después van CELLS tramos de CELL bloques. */
    public static final int START = 100, CELL = 32, CELLS = 11, END = START + CELLS * CELL;
    /** Dónde se anuncia la parada a otros mods: su estación cae a este lado o al otro, siempre por delante de la vía. */
    public static final int MARK = END + 150;

    public int x(int f, int q) { return ox + f * dx - q * dz; }

    public int z(int f, int q) { return oz + f * dz + q * dx; }

    public int f(int x, int z) { return (x - ox) * dx + (z - oz) * dz; }

    public int q(int x, int z) { return (z - oz) * dx - (x - ox) * dz; }

    public int markX() { return x(MARK, path[CELLS]); }

    public int markZ() { return z(MARK, path[CELLS]); }

    /** ¿Está cerca de la estación o de la vía? */
    public boolean near(int x, int z, int m) {
        int f = f(x, z), q = q(x, z);
        if (f < -40 - m || f > END + 8 + m) return false;
        if (f <= START) return q >= LEFT - m - 4 && q <= RIGHT + m + 4;
        int n = Math.min(CELLS - 1, (f - START) / CELL);
        return q >= Math.min(path[n], path[n + 1]) - 6 - m && q <= Math.max(path[n], path[n + 1]) + 6 + m;
    }

    /** ¿Algo de radio m en (x,z) pisaría la estación, sus desvíos o la vía? Lo usa quien pone cosas en el campo. */
    public boolean blocks(int x, int z, int m) {
        int f = f(x, z), q = q(x, z);
        if (f < -40 - m || f > END + 8 + m) return false;
        if (f - m < DEPTH + 44 && q >= LEFT - m && q <= RIGHT + m) return true;
        int n = Math.max(0, Math.min(CELLS - 1, Math.floorDiv(f - START, CELL)));
        double u = Math.max(0, Math.min(1, (f - START - n * CELL) / (double) CELL));
        // la vía va en diagonal y con curvas: algo más que la distancia a la recta entre nudos
        return f + m >= DEPTH && Math.abs(q - path[n] - (path[n + 1] - path[n]) * u) <= (m + 8) * 1.15;
    }

    /* ---------- elección ---------- */

    static Terminal find(WorldPlan w, Site s) {
        if (!s.mega()) return null;
        List<double[]> l = new ArrayList<>(); // nota, dx, dz, ox, oz
        for (int k = 0; k < 4; k++) for (double p : new double[]{.24, -.24, .36, -.36, .48, -.48}) {
            int dx = k == 0 ? 1 : k == 1 ? -1 : 0, dz = k == 2 ? 1 : k == 3 ? -1 : 0, lat = (int) (Math.signum(p) * Math.max(120, Math.abs(p) * s.R()));
            int f = (int) (s.R() * 1.3);
            while (f > 0 && outside(s, dx, dz, f - 6, lat)) f -= 6;
            f += 50; // las manzanas del borde asoman un poco
            int ox = s.cx() + f * dx - lat * dz, oz = s.cz() + f * dz + lat * dx;
            double v = rough(w, s, dx, dz, ox, oz);
            if (v < 60) l.add(new double[]{v, dx, dz, ox, oz});
        }
        l.sort(Comparator.comparingDouble(a -> a[0]));
        Terminal best = null;
        double top = 1e9;
        for (double[] a : l.subList(0, Math.min(5, l.size()))) {
            int[] path = new int[CELLS + 1];
            Terminal h = new Terminal(s, (int) a[1], (int) a[2], (int) a[3], (int) a[4], path);
            double v = a[0] + h.route(w.t) * .5;
            if (v < top && !h.meets(w)) { top = v; best = h; }
        }
        return best;
    }

    private static boolean outside(Site s, int dx, int dz, int f, int lat) {
        for (int q = -36; q <= 36; q += 12) if (City.dist(s.seed(), s.R(), f * dx - (lat + q) * dz, f * dz + (lat + q) * dx) < 1) return false;
        return true;
    }

    /** Lo desigual que es el solar de la estación, y a grandes rasgos el camino. */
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
        for (int f = START; f <= END; f += 32) { int y = w.t.near(ox + f * dx, oz + f * dz); line += Math.abs(Math.max(y, w.t.sea) - last) + (y < w.t.sea ? 3 : 0); last = Math.max(y, w.t.sea); }
        return v + line * .3;
    }

    /** Elige los desvíos laterales de la vía para seguir el terreno más llano. Devuelve lo que cuesta. */
    private double route(Terrain t) {
        int J = 6, W = 2 * J + 1;
        double[][] c = new double[CELLS + 1][W];
        int[][] from = new int[CELLS + 1][W];
        for (double[] a : c) Arrays.fill(a, 1e9);
        c[0][J] = 0;
        double base = 0;
        for (int f = 0; f <= DEPTH; f += 18) base += Math.max(t.sea, t.near(x(f, 0), z(f, 0))) / 4.0;
        for (int n = 0; n < CELLS; n++) for (int j = 0; j < W; j++) if (c[n][j] < 1e8) for (int e = -2; e <= 2; e++) {
            int k = j + e;
            if (k < 0 || k >= W) continue;
            double v = Math.abs(e) * 1.2, last = -1;
            for (int i = 0; i <= 2; i++) {
                int y = t.near(x(START + n * CELL + i * 16, MAIN + (j - J) * 8 + e * 4 * i), z(START + n * CELL + i * 16, MAIN + (j - J) * 8 + e * 4 * i));
                double g = Math.max(y, t.sea);
                v += Math.abs(g - base) * .12 + (y < t.sea ? 5 : 0);
                if (last >= 0) v += Math.abs(g - last) * .7;
                last = g;
            }
            if (c[n][j] + v < c[n + 1][k]) { c[n + 1][k] = c[n][j] + v; from[n + 1][k] = j; }
        }
        int k = J;
        for (int j = 0; j < W; j++) if (c[CELLS][j] < c[CELLS][k]) k = j;
        double v = c[CELLS][k];
        for (int n = CELLS; n >= 0; n--) { path[n] = MAIN + (k - J) * 8; k = from[n][k]; }
        return v;
    }

    /** ¿Se mete en otra ciudad? */
    private boolean meets(WorldPlan w) {
        for (int f = START; f <= MARK; f += 64) {
            int x = x(f, 0), z = z(f, 0), gx = Math.floorDiv(x, w.spacing), gz = Math.floorDiv(z, w.spacing);
            if (w.tokyoNear(x, z, 80)) return true;
            for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
                Site o = w.siteAt(gx + i, gz + j);
                if (o != null && !o.equals(site) && Math.hypot(x - o.cx(), z - o.cz()) < o.R() * 1.12 + 220) return true;
            }
        }
        return false;
    }
}
