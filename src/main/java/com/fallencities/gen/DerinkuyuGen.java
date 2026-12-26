package com.fallencities.gen;

import com.fallencities.build.Derinkuyu;
import com.fallencities.build.Vox;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.Terrain;
import com.fallencities.plan.Under;
import com.fallencities.plan.WorldPlan;

/** {@link com.fallencities.Struct#DERINKUYU}: allana la plaza de la entrada y copia la ciudad, que es un bloque macizo tallado. */
public final class DerinkuyuGen {
    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        if (!keep(w, s)) return;
        Vox v;
        synchronized (s) {
            if (s.cache == null) { int[] q = room(s, p.t, w.min); s.cache = Derinkuyu.make(s.seed, s.theme, q[0], q[1]).facing(s.front); }
            v = (Vox) s.cache;
        }
        mouth(w, s, l, p.t.sea);
        LandmarkGen.blit(w, v, s.x0, s.g, s.z0);
    }

    /** Tierra que hay que dejar encima del primer nivel y bloques que quedan hasta el fondo del mundo, desde la calle. */
    public static int[] room(Landmarks.Spot s, Terrain t, int min) { return new int[]{s.g - low(s, t) + 10, s.g - min - 6}; }

    /** ¿Toca el recinto? Junto a él tampoco se dejan geodas, fósiles, lagos ni menas, que se meterían desde el chunk vecino. */
    static boolean keep(W w, Landmarks.Spot s) {
        if (s.dist(w.x0 + 8, w.z0 + 8) > 34) return false;
        CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER | CityGen.UNDER | BunkerGen.DEEP);
        return s.x0 < w.x0 + 16 && s.x0 + s.sizeX() > w.x0 && s.z0 < w.z0 + 16 && s.z0 + s.sizeZ() > w.z0;
    }

    /** Terreno más bajo que hay encima del recinto. */
    static int low(Landmarks.Spot s, Terrain t) {
        int lo = s.g;
        for (int x = s.x0 - 8; x <= s.x0 + s.sizeX() + 8; x += 8) for (int z = s.z0 - 8; z <= s.z0 + s.sizeZ() + 8; z += 8) lo = Math.min(lo, t.near(x, z));
        return lo;
    }

    /** Plaza de la entrada, llana hasta 9 bloques del centro y unida al terreno en lo que queda hasta {@link Under#MOUTH}. */
    static void mouth(W w, Landmarks.Spot s, Outskirts.Land l, int sea) {
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int e = Math.max(Math.abs(x - s.x), Math.abs(z - s.z));
            if (e > Under.MOUTH) continue;
            int t = l.top(x, z), m = Math.max(0, e - 10) * 3;
            MastGen.level(w, l, x, z, Math.max(s.g - m, Math.min(s.g + m, t)), e < 10, sea);
        }
    }

    private DerinkuyuGen() {}
}
