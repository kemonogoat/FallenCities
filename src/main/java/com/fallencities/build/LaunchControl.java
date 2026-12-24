package com.fallencities.build;

import com.fallencities.util.Rand;

/** Centro de control y edificios de servicio. La capa G es el suelo del recinto. */
public final class LaunchControl {
    public static final int W = 84, D = 74, G = 12, H = 50;
    private final Vox v = new Vox(W, G + H, D, G);
    private final Rand r;
    private final long s;
    private final Rooms m;

    public static Vox make(long seed, Theme th) { return new LaunchControl(seed).build(); }

    private LaunchControl(long seed) { r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); }

    private Vox build() {
        v.fill(0, G, 0, W - 1, G, D - 1, "smooth_stone");
        return v;
    }
}
