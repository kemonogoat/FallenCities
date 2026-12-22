package com.fallencities.plan;

import com.fallencities.util.Noise;

/** Autopista elevada sobre una avenida, con tramos caídos y rampas en los extremos. */
public final class Viaduct {
    public static final int TOP = 10, RAMP = 44, W = 4;
    public final City city;
    public final boolean alongX;
    public final int line, u0, u1;
    public final long seed;
    private final int base;

    Viaduct(City c, boolean alongX, int line, int u0, int u1, long seed) {
        city = c; this.alongX = alongX; this.line = line; this.u0 = u0; this.u1 = u1; this.seed = seed;
        int m = -999;
        for (int u = u0; u <= u1; u += 8) m = Math.max(m, c.axisY(alongX, line, u));
        base = m;
    }

    /** Altura de la calzada en medios bloques. */
    public int deck2(int u) {
        int e = Math.min(u - u0, u1 - u), a = city.axisY(alongX, line, u), b = base + TOP;
        double f = Math.min(1, e / (double) RAMP);
        return (int) Math.round((a + (b - a) * f) * 2);
    }

    public boolean fallen(int u) { return Math.min(u - u0, u1 - u) > RAMP && Noise.n2(seed, u / 26.0, 1) > .74; }
}
