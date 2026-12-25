package com.fallencities.gen;

import com.fallencities.build.Waterworks;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import net.minecraft.core.Direction;

/** Depuradora: una sola pieza que ocupa el recinto entero. */
final class WaterworksGen {
    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        Pieces.of(s, q -> q.add(0, 0, Waterworks.W, Waterworks.D, 0, Direction.NORTH, () -> Waterworks.make(s.seed, s.theme))).draw(w);
    }

    private WaterworksGen() {}
}
