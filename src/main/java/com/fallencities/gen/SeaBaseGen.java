package com.fallencities.gen;

import com.fallencities.build.SeaBase;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import net.minecraft.core.Direction;

/** Base submarina: la principal en el centro, los módulos alrededor, los túneles de cristal, los pilares hasta el fondo y el acceso desde la superficie. */
final class SeaBaseGen {
    /** Esquina de la base principal en el plano de 160x160: su centro cae en (80, 80). */
    static final int[] MAIN = {40, 48};

    private static void plan(Pieces q, Landmarks.Spot s) {
        q.add(MAIN[0], MAIN[1], SeaBase.W, SeaBase.D, 0, Direction.NORTH, () -> SeaBase.make(s.seed, s.theme));
    }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        Pieces.of(s, q -> plan(q, s)).draw(w);
    }

    private SeaBaseGen() {}
}
