package com.fallencities.plan;

import java.util.ArrayList;
import java.util.List;

/**
 * Curva de 90 grados entre dos tramos: cada vía hace dos arcos de 45 grados con una recta en diagonal en medio. Los arcos
 * ocupan como mucho 16 bloques en cada eje: Create repasa la curva desde el chunk de su extremo y así nunca sale de los vecinos.
 * Coordenadas propias: p = distancia al cruce sobre el tramo en x, q = sobre el tramo en z.
 */
public final class Bend {
    /** Cruce de las dos avenidas y lado hacia el que sale cada tramo. */
    public final int nx, nz, sx, sz, y, number;
    /** Último bloque de la curva en cada tramo. */
    public final int end;
    public final long seed;
    public final boolean intact;
    /** joined: la línea tiene estaciones a ambos lados y la vía no se corta. ended: queda justo después de la última y sí se corta. */
    public boolean joined, ended;
    public final int x0, z0, size;
    private final byte[] kind, off;
    private final short[] run;
    /** Vías: {x, z, forma}; forma 0 = en x, 1 = en z, 2 = diagonal. */
    public final List<int[]> rails = new ArrayList<>();
    public final List<Arc> arcs = new ArrayList<>();

    /** Arco entre dos vías: bloque, punto de salida y dirección de cada extremo. */
    public record Arc(int x1, int z1, double ax, double az, double ux, double uz, int x2, int z2, double bx, double bz, double vx, double vz) {}

    /** Largo de la diagonal de la vía interior; la exterior lleva 3 más. */
    static int end(int n) { return 26 + n; }

    Bend(int nx, int nz, int sx, int sz, int n, int y, long seed, int number, boolean intact) {
        this.nx = nx; this.nz = nz; this.sx = sx; this.sz = sz; this.y = y; this.seed = seed; this.number = number; this.intact = intact;
        end = end(n); size = end + 10;
        x0 = sx > 0 ? nx - 9 : nx - end; z0 = sz > 0 ? nz - 9 : nz - end;
        List<double[]> in = track(3, n), out = track(-3, n + 3);
        kind = new byte[size * size]; off = new byte[size * size]; run = new short[size * size];
        for (int p = -9; p <= end; p++) for (int q = -9; q <= end; q++) {
            double[] i = near(in, p, q), o = near(out, p, q);
            int k = at(p, q);
            if (i[0] <= 3.5 || o[0] <= 3.5 || i[0] + o[0] <= 7.2) { kind[k] = 1; off[k] = (byte) Math.max(-6, Math.min(6, Math.round((o[0] * o[0] - i[0] * i[0]) / 12.4))); }
            run[k] = (short) i[1];
        }
        for (int p = -9; p <= end; p++) for (int q = -9; q <= end; q++) {
            if (kind[at(p, q)] != 0) continue;
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (p + a >= -9 && q + b >= -9 && p + a <= end && q + b <= end && kind[at(p + a, q + b)] == 1) kind[at(p, q)] = 2;
        }
    }

    private int at(int p, int q) { return (q + 9) * size + p + 9; }

    /** 0 = nada, 1 = túnel, 2 = pared. */
    public int kind(int x, int z) { int p = (x - nx) * sx, q = (z - nz) * sz; return p < -9 || q < -9 || p > end || q > end ? 0 : kind[at(p, q)]; }

    /** Distancia al eje, positiva hacia dentro de la curva. */
    public int off(int x, int z) { return off[at((x - nx) * sx, (z - nz) * sz)]; }

    /** Avance por la curva. */
    public int run(int x, int z) { return run[at((x - nx) * sx, (z - nz) * sz)]; }

    /** Coloca una vía y devuelve su trazado, con un punto por medio bloque. t = desplazamiento de su esquina. */
    private List<double[]> track(int t, int n) {
        int s = t + 23 + n;
        List<double[]> l = new ArrayList<>();
        for (int p = end; p >= s; p--) { rails.add(new int[]{nx + sx * p, nz + sz * t, 0}); l.add(new double[]{p, t}); }
        curve(l, s - .5, t, -1, 0, t + 6.5 + n, t + 6.5, 1);
        for (int k = 0; k < n; k++) { rails.add(new int[]{nx + sx * (t + 6 + n - k), nz + sz * (t + 7 + k), 2}); l.add(new double[]{t + 6 + n - k, t + 7 + k}); }
        curve(l, t + 6.5, t + 6.5 + n, -1, 1, t, s - .5, 0);
        for (int q = s; q <= end; q++) { rails.add(new int[]{nx + sx * t, nz + sz * q, 1}); l.add(new double[]{t, q}); }
        double h = Math.sqrt(.5);
        arcs.add(arc(s, t, s - .5, t, -1, 0, t + 6 + n, t + 7, t + 6.5 + n, t + 6.5, h, -h));
        arcs.add(arc(t + 7, t + 6 + n, t + 6.5, t + 6.5 + n, -h, h, t, s, t, s - .5, 0, -1));
        return l;
    }

    private Arc arc(int p1, int q1, double a, double b, double u, double v, int p2, int q2, double c, double d, double e, double f) {
        return new Arc(nx + sx * p1, nz + sz * q1, nx + .5 + sx * a, nz + .5 + sz * b, sx * u, sz * v, nx + sx * p2, nz + sz * q2, nx + .5 + sx * c, nz + .5 + sz * d, sx * e, sz * f);
    }

    /** Arco de 45 grados con la misma fórmula que Create: el tirador mide 4/3·tan(ángulo/4) por el radio. */
    private static void curve(List<double[]> l, double p, double q, double up, double uq, double c, double d, int diag) {
        double k = 5.9, m = Math.hypot(up, uq), vp = diag == 1 ? Math.sqrt(.5) : 0, vq = diag == 1 ? -Math.sqrt(.5) : -1;
        up *= k / m; uq *= k / m; vp *= k; vq *= k;
        for (int i = 1; i < 36; i++) {
            double t = i / 36.0, s = 1 - t, A = s * s * s, B = 3 * s * s * t, C = 3 * s * t * t, D = t * t * t;
            l.add(new double[]{A * p + B * (p + up) + C * (c + vp) + D * c, A * q + B * (q + uq) + C * (d + vq) + D * d});
        }
    }

    /** {distancia, avance}. */
    private static double[] near(List<double[]> l, double p, double q) {
        double best = 1e9, run = 0, at = 0;
        double[] o = null;
        for (double[] c : l) {
            if (o != null) run += Math.hypot(c[0] - o[0], c[1] - o[1]);
            o = c;
            double d = Math.hypot(c[0] - p, c[1] - q);
            if (d < best) { best = d; at = run; }
        }
        return new double[]{best, at};
    }
}
