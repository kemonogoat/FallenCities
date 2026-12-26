package com.fallencities.gen;

import com.fallencities.build.Cistern;
import com.fallencities.build.Descent;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.Under;
import com.fallencities.plan.WorldPlan;
import net.minecraft.core.Direction;

/** Cisterna: la sala bajo todo el plano y la escalera por su pilar central. */
final class CisternGen {
    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        LandmarkGen.mouth(w, l, s, p, (s.W - Cistern.W) / 2 + 38 - Descent.OX, (s.D - Cistern.D) / 2 + 30 - Descent.OZ, Descent.W, Descent.D);
        Pieces.of(s, q -> {
            int h = Descent.depth(s.g - Under.lowest(p.t, s) + Cistern.H - Cistern.G + 4, false), x = (s.W - Cistern.W) / 2, z = (s.D - Cistern.D) / 2;
            q.add(x, z, Cistern.W, Cistern.D, -h, Direction.NORTH, () -> Cistern.make(s.seed, s.theme));
            q.add(x + 38 - Descent.OX, z + 30 - Descent.OZ, Descent.W, Descent.D, 0, Direction.NORTH, () -> Descent.make(s.seed, h, false, s.theme));
        }).draw(w);
    }

    private CisternGen() {}
}
