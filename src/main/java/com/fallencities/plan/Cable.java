package com.fallencities.plan;

import com.fallencities.util.Rand;

/** Teleférico de Create: une el borde de la ciudad con la montaña más cercana, sin tocar el relieve. */
public final class Cable {
    public static final int REACH = 300;
    /** Pilares: x, z, y del suelo, y del cable. El primero está en la ciudad y el último en el mirador. */
    public final int[][] p;
    public final long seed;

    private Cable(int[][] p, long seed) { this.p = p; this.seed = seed; }

    static Cable build(WorldPlan w, City c) {
        if (c == null) return null;
        Terrain t = w.t;
        Rand r = new Rand(c.seed ^ 0xCAB1E);
        double base = c.surf(c.cx, c.cz);
        java.util.List<double[]> l = new java.util.ArrayList<>();
        for (int a = 0; a < 48; a++) for (int d = c.R; d <= c.R + REACH - 60; d += 32) {
            double q = a * Math.PI / 24;
            int x = c.cx + (int) (Math.cos(q) * d), z = c.cz + (int) (Math.sin(q) * d);
            double s = t.near(x, z) - base - (d - c.R) * .06;
            if (s > 26) l.add(new double[]{s, x, z});
        }
        l.sort((p, q) -> Double.compare(q[0], p[0]));
        // la mejor cumbre a la que se llegue desde el nivel de la ciudad
        for (int i = 0; i < l.size(); i++) { Cable k = to(w, c, (int) l.get(i)[1], (int) l.get(i)[2], base, r.fork(i)); if (k != null) return k; }
        return null;
    }

    private static Cable to(WorldPlan w, City c, int bx, int bz, double base, Rand r) {
        Terrain t = w.t;
        // estación base: parcela o hueco exterior en esa dirección
        double L = Math.hypot(bx - c.cx, bz - c.cz), ux = (bx - c.cx) / L, uz = (bz - c.cz) / L;
        double s = c.R * .6;
        while (s < L && c.dist(c.cx + ux * s, c.cz + uz * s) < 1.12) s += 8;
        int x0 = c.cx + (int) (ux * s), z0 = c.cz + (int) (uz * s);
        double D = Math.hypot(bx - x0, bz - z0);
        if (D < 60) return null;
        int k = (int) Math.ceil(D / 26);
        int[][] p = new int[k + 1][];
        for (int i = 0; i <= k; i++) {
            int x = x0 + (int) Math.round((bx - x0) * i / (double) k), z = z0 + (int) Math.round((bz - z0) * i / (double) k);
            if (w.railBlocks(x, z, i == 0 || i == k ? 9 : 4)) return null; // un pilar en la vía del tren
            int g = Math.max((int) Math.round(t.at(x, z) + c.shift(x, z)), t.sea - 1);
            p[i] = new int[]{x, z, g, g + (i == 0 || i == k ? 5 : 12)};
        }
        // entre pilares el cable no puede ser demasiado empinado ni rozar el suelo
        for (int q = 0; q < 6; q++) for (int i = 0; i < k; i++) {
            int dy = p[i + 1][3] - p[i][3];
            if (dy > 20) p[i][3] = p[i + 1][3] - 20;
            if (dy < -20) p[i + 1][3] = p[i][3] - 20;
        }
        if (p[0][3] - p[0][2] > 6 || Math.abs(p[0][2] - base) > 14 || p[k][3] - p[k][2] > 7) return null; // andenes a los que no se llega
        return new Cable(p, r.next());
    }
}
