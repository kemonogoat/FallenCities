package com.fallencities.build;

import com.fallencities.util.Rand;

/** Plataforma de la torre de celosía con brazos: el cohete plateado, su mesa, la torre y los depósitos en fila. La capa G es el suelo del recinto. */
public final class LaunchTower {
    public static final int W = 100, D = 108, G = 8, H = 116;
    private final Vox v = new Vox(W, G + H, D, G);
    private final Rand r;
    private final long s;
    private final Rooms m;

    public static Vox make(long seed, Theme th) { return new LaunchTower(seed).build(); }

    private LaunchTower(long seed) { r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); }

    private Vox build() {
        v.fill(0, G, 0, W - 1, G, D - 1, "smooth_stone");
        return v;
    }
}
