package com.fallencities.gen;

import com.fallencities.Vehicles;
import com.fallencities.build.Plant;
import com.fallencities.build.SolarPlant;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;

/** Central solar: el suelo, los paneles y los espejos salen de SolarPlant columna a columna, y los edificios como piezas. */
final class SolarGen {
    private static void plan(Pieces q, Landmarks.Spot s, SolarPlant p) {
        for (Plant.Item i : p.items) q.add(i.u(), i.v(), i.w(), i.d(), 0, i.turn(), i.make());
        Bays.add(q.bays, s, Vehicles.STREET, 129, 6, 141, 25, 10);
        Bays.add(q.bays, s, Vehicles.STREET, 190, 12, 209, 22, 10);
    }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        SolarPlant c = new SolarPlant(s.seed, s.theme);
        Grounds y = new Grounds(w, s, s.W / 2 - 6, s.W / 2 + 6);
        y.each(() -> { if (!y.fence()) c.column(y.u, y.v, y::set); });
        Pieces.of(s, q -> plan(q, s, c)).draw(w);
    }

    private SolarGen() {}
}
