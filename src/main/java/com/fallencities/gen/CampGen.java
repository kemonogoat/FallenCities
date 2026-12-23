package com.fallencities.gen;

import com.fallencities.Survivors;
import com.fallencities.build.Camp;
import com.fallencities.build.Vox;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;

/** Campamento de supervivientes: el bando y el tipo salen de la semilla del sitio. */
final class CampGen {
    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        if (s.x0 > w.x0 + 15 || s.x0 + s.sizeX() <= w.x0 || s.z0 > w.z0 + 15 || s.z0 + s.sizeZ() <= w.z0) return;
        Vox v;
        synchronized (s) {
            if (s.cache == null) {
                Rand r = new Rand(s.seed);
                Survivors.Side side = Survivors.Side.pick(r);
                s.cache = Camp.make(s.W, s.D, Camp.kind(side, r), side, s.theme, r.next()).facing(s.front);
            }
            v = (Vox) s.cache;
        }
        LandmarkGen.blit(w, v, s.x0, s.g, s.z0);
    }

    private CampGen() {}
}
