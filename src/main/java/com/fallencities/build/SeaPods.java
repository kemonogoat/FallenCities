package com.fallencities.build;

import com.fallencities.util.Rand;

/** Módulos pequeños de la base submarina y su acceso desde la superficie. La capa G es el suelo de los túneles; lo de fuera queda sin definir, que es agua. */
public final class SeaPods {
    /** Lado, capas bajo el suelo y sobre él. Las bocas de los túneles van en el centro de cada lado. */
    public static final int S = 30, G = 10, H = 19;
    public enum Kind { GREENHOUSE, LAB, QUARTERS, DOCK, REACTOR, STORE, OBSERVATORY }

    /** ports: norte, este, sur y oeste; con boca de túnel o cerrado. */
    public static Vox make(Kind k, boolean[] ports, long seed, Theme th) {
        Vox v = new Vox(S, G + H, S, G);
        v.fill(0, G, 0, S - 1, G, S - 1, "smooth_stone");
        return v;
    }

    private SeaPods() {}
}
