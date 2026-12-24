package com.fallencities.build;

import com.fallencities.util.Rand;

/** Base submarina principal, sobre pilares. La capa G es el suelo de la planta de los túneles; lo de fuera queda sin definir, que es agua. */
public final class SeaBase {
    public static final int W = 80, D = 64, G = 12, H = 21;
    private final Vox v = new Vox(W, G + H, D, G);
    private final Rand r;
    private final long s;
    private final Rooms m;

    public static Vox make(long seed, Theme th) { return new SeaBase(seed).build(); }

    private SeaBase(long seed) { r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); }

    private Vox build() {
        v.fill(0, G, 0, W - 1, G, D - 1, "smooth_stone");
        return v;
    }
}
