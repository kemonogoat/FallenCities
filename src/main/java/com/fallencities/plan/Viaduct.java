package com.fallencities.plan;

import com.fallencities.util.Noise;

/** Autopista elevada sobre una avenida, con tramos caídos y rampas en los extremos. */
public final class Viaduct {
    public static final int TOP = 10, W = 4;
    private static final int RAMP = 44;
    public final City city;
    public final boolean alongX;
    public final int line, u0, u1;
    public final long seed;
    private final int[] deck;
    private final int ramp;

    Viaduct(City c, boolean alongX, int line, int u0, int u1, long seed) {
        city = c; this.alongX = alongX; this.line = line; this.u0 = u0; this.u1 = u1; this.seed = seed;
        int m = -999;
        for (int u = u0; u <= u1; u += 8) m = Math.max(m, c.axisY(alongX, line, u));
        // sube y baja en niveles enteros con una franja de losa, como las calles
        double[] y = new double[u1 - u0 + 1];
        int a = c.axisY(alongX, line, u0), b = c.axisY(alongX, line, u1), ra = Math.max(RAMP, (m + TOP - a) * 9 / 2), rb = Math.max(RAMP, (m + TOP - b) * 9 / 2);
        for (int k = 0; k < y.length; k++) {
            double p = Math.min(1, k / (double) ra), q = Math.min(1, Math.max(0, y.length - 5 - k) / (double) rb);
            y[k] = Math.max(c.axisY(alongX, line, u0 + k), Math.min(a + (m + TOP - a) * p, b + (m + TOP - b) * q));
        }
        ramp = Math.max(ra, rb);
        deck = Levels.follow(y);
    }

    /** Altura de la calzada en medios bloques. */
    public int deck2(int u) { return deck[Math.max(0, Math.min(deck.length - 1, u - u0))]; }

    /** ¿Cabe debajo algo de ese alto, sin tocar rampas, pilares ni tramos caídos? */
    public boolean clears(int x, int z, int w, int d, int h) {
        int a0 = (alongX ? z : x) - line, a1 = a0 + (alongX ? d : w) - 1, p = alongX ? x : z, q = p + (alongX ? w : d) - 1;
        if (a0 > W + 1 || a1 < -W - 1) return true;
        for (int u = Math.max(u0, p); u <= Math.min(u1, q); u++) {
            int free = Math.floorDiv(deck2(u), 2) - city.axisY(alongX, line, u) - 2; // la viga va un bloque por debajo del tablero
            if (free < Math.max(4, h) || fallen(u) || fallen(u - 3) || fallen(u + 3) || a0 <= 1 && a1 >= -1 && Math.floorMod(u - u0, 14) < 2) return false;
        }
        return true;
    }

    public boolean fallen(int u) { return Math.min(u - u0, u1 - u) > ramp && Noise.n2(seed, u / 26.0, 1) > .74; }
}
