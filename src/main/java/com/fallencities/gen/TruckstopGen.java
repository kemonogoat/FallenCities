package com.fallencities.gen;

import com.fallencities.build.Truckstop;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import net.minecraft.core.Direction;

/** Área de servicio: una sola pieza que ocupa el recinto entero. */
final class TruckstopGen {
    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        Pieces.of(s, q -> q.add(0, 0, Truckstop.W, Truckstop.D, 0, Direction.NORTH, () -> Truckstop.make(s.seed, s.theme))).draw(w);
    }

    private TruckstopGen() {}
}
