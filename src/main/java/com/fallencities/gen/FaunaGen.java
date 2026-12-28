package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.Fauna;
import com.fallencities.plan.City;
import com.fallencities.plan.Cols;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import net.minecraft.world.level.block.state.BlockState;

/** Las cabras y los zorros árticos que ya hay al llegar a una ciudad nevada: de vez en cuando, unos pocos en una calle o un parque. */
final class FaunaGen {
    static void run(W w, WorldPlan p, City city, Cols c) {
        if (FCConfig.SNOW_FAUNA.get() == 0) return;
        Rand r = new Rand(Rand.hash(city.seed ^ 0xFA07, w.x0 >> 4, w.z0 >> 4));
        double chance = city.mega ? 1 / 60. : 1 / 30.;
        for (int kind = 0; kind < 2; kind++) {
            Rand q = r.fork(kind);
            if (!q.chance(chance) || ClimateMap.of(p, city).at(w.x0 + 8, w.z0 + 8, ClimateMap.SNOW) < .5) continue;
            int n = q.i(1, kind == 0 ? 3 : 2);
            for (int tries = 0; tries < 24 && n > 0; tries++) {
                int x = w.x0 + q.i(16), z = w.z0 + q.i(16), i = c.i(x, z), k = c.kind[i];
                if (k != Cols.LANE && k != Cols.WALK && k != Cols.GREEN && k != Cols.PLAZA && k != Cols.LAWN) continue;
                int y = floor(w, x, z, c.h2[i] / 2);
                if (y == Integer.MIN_VALUE) continue;
                w.entity(x + .5, y, z + .5, Fauna.tag(kind == 0, q));
                n--;
            }
        }
    }

    /** Dónde se está de pie cerca de la altura de la calle, o MIN_VALUE: ni en hondonadas de la grieta ni sobre coches o tejados. */
    private static int floor(W w, int x, int z, int street) {
        for (int y = street + 2; y >= street - 2; y--) {
            BlockState s = w.get(x, y, z);
            if (!W.ground(s)) continue;
            for (int j = 1; j <= 2; j++) { BlockState a = w.get(x, y + j, z); if (a.blocksMotion() || !a.getFluidState().isEmpty()) return Integer.MIN_VALUE; }
            return y + 1;
        }
        return Integer.MIN_VALUE;
    }
}
