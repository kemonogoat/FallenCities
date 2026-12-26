package com.fallencities.gen;

import com.fallencities.Vehicles;
import com.fallencities.build.Plant;
import com.fallencities.build.WaterPlant;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;

/** Depuradora: calles, conductos y galerías salen de WaterPlant columna a columna, y balsas y edificios como piezas. */
final class WaterworksGen {
    private static void plan(Pieces q, Landmarks.Spot s, WaterPlant p) {
        for (Plant.Item i : p.items) q.add(i.u(), i.v(), i.w(), i.d(), 0, i.turn(), i.make());
        Bays.add(q.bays, s, Vehicles.STREET, 10, 17, 24, 28, 10);
        Bays.add(q.bays, s, Vehicles.STREET, 27, 17, 41, 28, 10);
    }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        WaterPlant c = new WaterPlant(s.seed, s.theme);
        Grounds y = new Grounds(w, s, s.W / 2 - 6, s.W / 2 + 6);
        y.each(() -> { if (!y.fence()) c.column(y.u, y.v, y::set); });
        Pieces.of(s, q -> plan(q, s, c)).draw(w);
    }

    private WaterworksGen() {}
}
