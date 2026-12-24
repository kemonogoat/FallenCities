package com.fallencities.gen;

import com.fallencities.build.Observatory;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import net.minecraft.core.Direction;

/** Observatorio: una sola pieza que ocupa el recinto entero. */
final class ObservatoryGen {
    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        Pieces.of(s, q -> q.add(0, 0, Observatory.W, Observatory.D, 0, Direction.NORTH, () -> Observatory.make(s.seed, s.theme))).draw(w);
    }

    private ObservatoryGen() {}
}
