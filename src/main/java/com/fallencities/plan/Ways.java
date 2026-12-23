package com.fallencities.plan;

import com.fallencities.util.Memo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lo que rompe la cuadrícula: rotondas y avenidas en diagonal o en curva, dibujadas por encima de las calles. Solo guarda qué va en cada
 * columna; la altura la pone lo que haya debajo. Va en losetas de 16, casi todas vacías, así que consultarlo no cuesta nada.
 */
final class Ways {
    static final int WALK = 1, LANE = 2, RIM = 3, LAWN = 4;
    /** Medio ancho de calzada y de vía entera de una diagonal. */
    static final double LANES = 7.5, HALF = 10.5;

    /** Rotonda: centro, y radio de la isla, de la calzada y de la acera. La pequeña cabe en el cruce sin quitar nada a las esquinas. */
    record Round(int x, int z, boolean large) {
        double island() { return large ? 8.3 : 5.6; }

        double lane() { return large ? 17.5 : 13.3; }

        double walk() { return large ? 20.5 : 15.5; }

        /** Lado de la estatua que cabe en la isla. */
        int statue() { return large ? 13 : 9; }
    }

    /** Eje de una diagonal, con un punto por bloque. */
    record Line(double[] x, double[] z) {}

    final List<Round> rounds = new ArrayList<>();
    final List<Line> lines = new ArrayList<>();
    private final int bx, bz, n;
    private final int[][] tile;

    Ways(int bx, int bz, int size) { this.bx = bx >> 4; this.bz = bz >> 4; n = size / 16 + 3; tile = new int[n * n][]; }

    /** 0 = nada; si no, tipo | (separación del eje + 64) << 4 | avance << 12. */
    int at(int x, int z) {
        int i = (x >> 4) - bx, j = (z >> 4) - bz;
        if (i < 0 || j < 0 || i >= n || j >= n) return 0;
        int[] t = tile[j * n + i];
        return t == null ? 0 : t[(z & 15) << 4 | x & 15];
    }

    static int kind(int o) { return o & 15; }

    static int off(int o) { return (o >> 4 & 255) - 64; }

    static int along(int o) { return o >>> 12; }

    /** ¿Pisa algo este rectángulo? */
    boolean hits(int x0, int z0, int x1, int z1) {
        for (int j = Math.max(0, (z0 >> 4) - bz); j <= Math.min(n - 1, (z1 >> 4) - bz); j++) for (int i = Math.max(0, (x0 >> 4) - bx); i <= Math.min(n - 1, (x1 >> 4) - bx); i++) {
            int[] t = tile[j * n + i];
            if (t == null) continue;
            int X = i + bx << 4, Z = j + bz << 4;
            for (int z = Math.max(z0, Z); z <= Math.min(z1, Z + 15); z++) for (int x = Math.max(x0, X); x <= Math.min(x1, X + 15); x++) if (t[(z & 15) << 4 | x & 15] != 0) return true;
        }
        return false;
    }

    private void put(int x, int z, int o) {
        int i = (x >> 4) - bx, j = (z >> 4) - bz;
        if (i < 0 || j < 0 || i >= n || j >= n) return;
        int[] t = tile[j * n + i];
        if (t == null) t = tile[j * n + i] = new int[256];
        int k = (z & 15) << 4 | x & 15;
        if (kind(o) >= kind(t[k])) t[k] = o; // la isla manda sobre la calzada, y la calzada sobre la acera
    }

    void add(Round q) {
        rounds.add(q);
        int m = (int) Math.ceil(q.walk());
        for (int dz = -m; dz <= m; dz++) for (int dx = -m; dx <= m; dx++) {
            double d = Math.hypot(dx, dz);
            if (d <= q.walk()) put(q.x + dx, q.z + dz, (d <= q.island() - 1.1 ? LAWN : d <= q.island() ? RIM : d <= q.lane() ? LANE : WALK) | 127 << 4);
        }
    }

    void add(Line l) {
        lines.add(l);
        int m = (int) Math.ceil(HALF), len = l.x.length;
        Map<Long, double[]> best = new HashMap<>();
        for (int i = 0; i < len; i++) {
            int a = Math.max(0, i - 2), b = Math.min(len - 1, i + 2), X = (int) Math.floor(l.x[i]), Z = (int) Math.floor(l.z[i]);
            double tx = l.x[b] - l.x[a], tz = l.z[b] - l.z[a], h = Math.hypot(tx, tz);
            tx /= h; tz /= h;
            for (int dz = -m; dz <= m; dz++) for (int dx = -m; dx <= m; dx++) {
                double px = X + dx - l.x[i], pz = Z + dz - l.z[i], d = Math.hypot(px, pz);
                if (d > HALF + 1) continue;
                double[] o = best.computeIfAbsent(Memo.key(X + dx, Z + dz), k -> new double[]{99, 0, 0, 0});
                if (d < o[0]) { o[0] = d; o[1] = pz * tx - px * tz; o[2] = i; o[3] = Math.max(Math.abs(tx), Math.abs(tz)); }
            }
        }
        best.forEach((k, o) -> {
            if (Math.abs(o[1]) > HALF) return;
            int q = (int) Math.round(o[1]);
            for (int line = -4; line <= 4; line += 4) q = City.trace(o[1], q, line, o[3]);
            put(Memo.a(k), Memo.b(k), (Math.abs(o[1]) <= LANES ? LANE : WALK) | q + 64 << 4 | (int) o[2] + 8 << 12);
        });
    }
}
