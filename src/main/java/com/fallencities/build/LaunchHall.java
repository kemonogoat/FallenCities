package com.fallencities.build;

import com.fallencities.util.Rand;

/** Edificio de ensamblaje, con la puerta alta al sur, hacia la plataforma. La capa G es el suelo del recinto. */
public final class LaunchHall {
    public static final int W = 76, D = 74, G = 6, H = 84;
    private final Vox v = new Vox(W, G + H, D, G);
    private final Rand r;
    private final long s;
    private final Rooms m;

    public static Vox make(long seed, Theme th) { return new LaunchHall(seed).build(); }

    private LaunchHall(long seed) { r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); }

    private Vox build() {
        v.fill(0, G, 0, W - 1, G, D - 1, "smooth_stone");
        return v;
    }
}
