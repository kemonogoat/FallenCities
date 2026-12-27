package com.fallencities.gen;

import com.fallencities.plan.Tokyo;
import com.fallencities.plan.WorldPlan;

/** Reparte el dibujo de Tokio-3: primero el terreno (meseta y geofrente) y encima la ciudad. */
final class TokyoGen {
    static void run(W w, WorldPlan p) {
        Tokyo t = p.tokyo();
        if (t == null || !t.touches(w.x0, w.z0)) return;
        CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER | CityGen.NATURE | CityGen.UNDER);
        w.struct = com.fallencities.Struct.TOKYO3;
        TokyoGround.run(w, t, p);
        TokyoCity.run(w, t, p);
    }

    private TokyoGen() {}
}
