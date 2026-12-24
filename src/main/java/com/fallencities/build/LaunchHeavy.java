package com.fallencities.build;

import com.fallencities.util.Rand;

/** Plataforma del cohete pesado: loma de hormigón con foso de llamas, plataforma móvil con su torre, el cohete y tres pararrayos. La capa G es el suelo del recinto. */
public final class LaunchHeavy {
    public static final int W = 108, D = 108, G = 8, H = 124;
    private final Vox v = new Vox(W, G + H, D, G);
    private final Rand r;
    private final long s;
    private final Rooms m;

    public static Vox make(long seed, Theme th) { return new LaunchHeavy(seed).build(); }

    private LaunchHeavy(long seed) { r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); }

    private Vox build() {
        v.fill(0, G, 0, W - 1, G, D - 1, "smooth_stone");
        return v;
    }
}
