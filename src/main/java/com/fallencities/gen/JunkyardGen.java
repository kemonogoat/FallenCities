package com.fallencities.gen;

import com.fallencities.build.Junkyard;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import net.minecraft.core.Direction;

/** Desguace: una sola pieza que ocupa el recinto entero. */
final class JunkyardGen {
    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        Pieces.of(s, q -> q.add(0, 0, Junkyard.W, Junkyard.D, 0, Direction.NORTH, () -> Junkyard.make(s.seed, s.theme))).draw(w);
    }

    private JunkyardGen() {}
}
