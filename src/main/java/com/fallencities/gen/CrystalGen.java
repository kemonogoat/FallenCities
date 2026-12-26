package com.fallencities.gen;

import com.fallencities.build.Crystals;
import com.fallencities.build.Descent;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.Under;
import com.fallencities.plan.WorldPlan;
import net.minecraft.core.Direction;

/** Cueva de cristales: caseta de mina en el centro del plano, escalera y, al sur de ella, la cueva. */
final class CrystalGen {
    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        LandmarkGen.mouth(w, l, s, p, 1 + Crystals.DOOR - Descent.BOX + 3 - Descent.OX, s.D - Crystals.D - Descent.BOX - Descent.OZ, Descent.W, Descent.D);
        Pieces.of(s, q -> {
            int h = Descent.depth(s.g - Under.lowest(p.t, s) + Crystals.H - Crystals.G + 4, true), u = 1, v = s.D - Crystals.D;
            q.add(u, v, Crystals.W, Crystals.D, -h, Direction.NORTH, () -> Crystals.make(s.seed, s.theme));
            q.add(u + Crystals.DOOR - Descent.BOX + 3 - Descent.OX, v - Descent.BOX - Descent.OZ, Descent.W, Descent.D, 0, Direction.NORTH, () -> Descent.make(s.seed, h, true, s.theme));
        }).draw(w);
    }

    private CrystalGen() {}
}
