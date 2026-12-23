package com.fallencities.plan;

/**
 * Cuestas en escalones suaves: niveles de bloque entero y, en cada cambio, una franja de losa de un bloque.
 * Las alturas van en medios bloques: solo son impares en esas franjas.
 */
public final class Levels {
    /** Bloques entre dos cambios de nivel seguidos (la losa y al menos tres llanos). */
    public static final int RUN = 4;
    /** Largo mínimo de una loma o una hondonada; las más cortas serían dientes. */
    private static final int BUMP = 9;

    private Levels() {}

    /** Sigue un perfil con un valor por bloque de recorrido. Nunca sube ni baja más de medio bloque de golpe. */
    static int[] follow(double[] y) {
        int n = y.length, cur = (int) Math.floor(y[0] + .5), last = -99, dir = 0;
        int[] h = new int[n];
        for (int i = 0; i < n; i++) {
            double e = y[i] - cur;
            int s = e > .55 ? 1 : e < -.55 ? -1 : 0;
            if (s != 0 && i > 0 && i - last >= (s == dir ? RUN : BUMP)) { h[i] = 2 * cur + s; cur += s; last = i; dir = s; }
            else h[i] = 2 * cur;
        }
        return h;
    }

    /** Cuesta entre dos cruces: los cambios de nivel van juntos en el centro del tramo, y cada mitad queda llana a la altura de su cruce. u de 0 a len-1. */
    static int ramp(int p, int q, int u, int len) {
        int d = Math.abs(q - p), s = q > p ? 1 : -1;
        if (d == 0) return 2 * p;
        int run = Math.max(1, Math.min(RUN + 1, len / d)), from = (len - (d - 1) * run - 1) / 2;
        if (u < from) return 2 * p;
        int k = (u - from) / run;
        if (k >= d) return 2 * q;
        return 2 * (p + s * k) + ((u - from) % run == 0 ? s : 2 * s);
    }
}
