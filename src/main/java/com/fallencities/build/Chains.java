package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.world.level.block.state.BlockState;

/** Cadenas gigantes: anillos alargados y enlazados, girados 90° uno respecto al siguiente, a lo largo de cualquier recorrido. */
public final class Chains {
    public interface Put { void at(int x, int y, int z, BlockState s); }

    /** len = largo del anillo entre los ejes de sus extremos, r = del eje del anillo al de sus costados, t = medio grueso del hierro, step = de un anillo al siguiente. */
    public enum Size {
        SMALL(4, 1, .6, 3), MEDIUM(6, 2, .6, 5), LARGE(8, 3, 1.1, 6);

        public final double len, r, t, step;

        Size(double len, double r, double t, double step) { this.len = len; this.r = r; this.t = t; this.step = step; }

        /** Medio ancho, contando el grueso. */
        public double wide() { return r + t; }
    }

    /** Los anillos de canto van algo más claros: así se distinguen de los otros desde lejos. */
    private static final B.Mix[] DARK = {B.mix("create:industrial_iron_block|polished_deepslate*5,polished_deepslate*3,gray_concrete*2,createdeco:industrial_iron_sheet_metal|gray_concrete*2"), B.mix("polished_blackstone*4,black_concrete*3,polished_deepslate*2,netherite_block")};
    private static final B.Mix[] RUSTY = {B.mix("create:weathered_iron_block|brown_terracotta*5,brown_terracotta*2,waxed_exposed_copper*2,granite"), B.mix("brown_terracotta*4,packed_mud*2,create:weathered_iron_block|terracotta*2,gray_terracotta*2")};

    public static BlockState iron(long seed, int k, double rust, int x, int y, int z) {
        double n = Noise.n3(seed ^ 0x2B, x * .16, y * .16, z * .16) * .8 + Rand.at(seed ^ 0x2C, x, y, z) * .2;
        return (n < rust ? RUSTY : DARK)[k & 1].at(seed, x, y, z);
    }

    /**
     * Dibuja la cadena por una línea de puntos {x, y, z} a un bloque o menos entre sí, que debe ir en un plano vertical. rust = de 0 (hierro) a 1 (óxido).
     * Las coordenadas enteras son centros de bloque.
     */
    public static void draw(double[][] path, Size s, double rust, long seed, Put out) {
        int n = path.length;
        double[] at = new double[n];
        for (int i = 1; i < n; i++) at[i] = at[i - 1] + Math.sqrt(sq(path[i][0] - path[i - 1][0]) + sq(path[i][1] - path[i - 1][1]) + sq(path[i][2] - path[i - 1][2]));
        double dx = path[n - 1][0] - path[0][0], dz = path[n - 1][2] - path[0][2], h = Math.hypot(dx, dz);
        double[] side = h < 1.5 ? new double[]{1, 0, 0} : new double[]{-dz / h, 0, dx / h};
        double half = s.len / 2, total = at[n - 1];
        for (int k = 0; k * s.step <= total; k++) {
            double c = k * s.step;
            double[] a = point(path, at, c - half), b = point(path, at, c + half), m = point(path, at, c), d = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
            double l = Math.sqrt(sq(d[0]) + sq(d[1]) + sq(d[2]));
            if (l < .5) continue;
            for (int q = 0; q < 3; q++) d[q] /= l;
            double[] up = {side[1] * d[2] - side[2] * d[1], side[2] * d[0] - side[0] * d[2], side[0] * d[1] - side[1] * d[0]};
            boolean flat = (k & 1) == 0;
            link(Math.round(m[0]), Math.round(m[1]), Math.round(m[2]), d, flat ? side : up, flat ? up : side, s, rust, seed, k, out);
        }
    }

    private static double sq(double v) { return v * v; }

    /** Punto a esa distancia del principio; antes y después, en línea recta. */
    private static double[] point(double[][] p, double[] at, double s) {
        int n = p.length, i;
        if (s <= 0) i = 1; else if (s >= at[n - 1]) i = n - 1; else { i = java.util.Arrays.binarySearch(at, s); if (i < 0) i = -i - 1; i = Math.max(1, Math.min(n - 1, i)); }
        double w = at[i] - at[i - 1], f = w < 1e-6 ? 0 : (s - at[i - 1]) / w;
        return new double[]{p[i - 1][0] + (p[i][0] - p[i - 1][0]) * f, p[i - 1][1] + (p[i][1] - p[i - 1][1]) * f, p[i - 1][2] + (p[i][2] - p[i - 1][2]) * f};
    }

    /** Un anillo: d = a lo largo, u = a lo ancho, v = perpendicular a su plano. */
    private static void link(double cx, double cy, double cz, double[] d, double[] u, double[] v, Size z, double rust, long seed, int k, Put out) {
        double a = z.len / 2 - z.r, most = Math.max(Math.abs(d[0]), Math.max(Math.abs(d[1]), Math.abs(d[2]))), t = z.t + (most > .995 ? 0 : .27), R = z.len / 2 + t + 1;
        int m = (int) Math.ceil(R);
        for (int y = -m; y <= m; y++) for (int e = -m; e <= m; e++) for (int f = -m; f <= m; f++) {
            double n = Math.abs(e * v[0] + y * v[1] + f * v[2]);
            if (n > t) continue;
            double s = Math.max(0, Math.abs(e * d[0] + y * d[1] + f * d[2]) - a), q = e * u[0] + y * u[1] + f * u[2];
            if (Math.hypot(Math.hypot(s, q) - z.r, n) > t) continue;
            int X = (int) cx + e, Y = (int) cy + y, Z = (int) cz + f;
            out.at(X, Y, Z, iron(seed, k, rust, X, Y, Z));
        }
    }

    /** Recorrido de un punto a otro; sag = cuánto cuelga en medio de la línea recta. */
    public static double[][] hang(double x0, double y0, double z0, double x1, double y1, double z1, double sag) {
        double l = Math.sqrt(sq(x1 - x0) + sq(y1 - y0) + sq(z1 - z0)) + sag;
        int n = Math.max(2, (int) Math.ceil(l * 1.3));
        double[][] p = new double[n + 1][];
        for (int i = 0; i <= n; i++) { double f = i / (double) n; p[i] = new double[]{x0 + (x1 - x0) * f, y0 + (y1 - y0) * f - 4 * sag * f * (1 - f), z0 + (z1 - z0) * f}; }
        return p;
    }

    private Chains() {}
}
