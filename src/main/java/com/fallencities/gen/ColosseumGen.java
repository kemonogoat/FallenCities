package com.fallencities.gen;

import com.fallencities.build.*;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Coliseo en el desierto: el anfiteatro, el arco de la entrada, una avenida de columnas y el empedrado medio enterrado. */
final class ColosseumGen {
    private static final int U = 6, V = 38, MID = 91;

    private static void plan(Pieces q, Landmarks.Spot s) {
        Rand r = new Rand(s.seed ^ 0xC0150L);
        q.add(U, V, Colosseum.W, Colosseum.D, 0, Direction.NORTH, () -> Colosseum.make(s.seed ^ 1, s.theme));
        q.add(MID - Colosseum.ARCH_W / 2, 9, Colosseum.ARCH_W, Colosseum.ARCH_D, 0, Direction.NORTH, () -> Colosseum.arch(s.seed ^ 2));
        for (int[] c : new int[][]{{40, 14, -1}, {50, 10, 10}, {136, 12, 11}, {128, 18, 14}}) { // autobús de turistas y coches
            long seed = r.next();
            if (r.chance(.2)) continue;
            q.add(c[0], c[1], 3, c[2] < 0 ? 11 : 6, 0, r.chance(.5) ? Direction.NORTH : Direction.SOUTH, () -> c[2] < 0 ? Wrecks.bus(new Rand(seed)) : Wrecks.car(new Rand(seed), c[2] - 10));
        }
    }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        Grounds y = new Grounds(w, s, 0, 0);
        String lime = "create:cut_limestone|smooth_sandstone", pave = "create:cut_limestone_bricks|sandstone*4," + lime + "*3,packed_mud,smooth_sandstone,sand*3";
        y.each(() -> {
            int a = Math.abs(y.u - MID), e = Math.min(Math.min(y.u, y.v), Math.min(s.W - 1 - y.u, s.D - 1 - y.v));
            double far = Math.hypot((y.u - MID) / 90., (y.v - V - 71) / 76.);
            boolean way = a <= 8 && y.v < V + 6;
            if (way || far < 1.04 && far > .8 && y.c < .62 && e > 2) y.mix(0, pave);
            else if (y.n > .56 && e > 3 && far > 1.04) { // dunas bajas; las de dentro las pone Colosseum, que sabe dónde hay suelo
                double h = (y.n - .56) * 16 * Math.min(1, (e - 3) / 8.);
                for (int q = 1; q <= h; q++) y.set(q, q < h - 1 ? "sandstone" : "sand");
            } else if (y.k < .006) y.set(1, "dead_bush");
            // avenida: una columna cada seis, a los dos lados; casi todas partidas
            int i = Math.floorMod(y.v - 2, 6);
            if (a >= 10 && a <= 12 && y.v > 21 && y.v < V - 1) {
                int t = 2 + (int) (Rand.at(s.seed ^ 7, y.u > MID ? 1 : 0, (y.v - 2) / 6) * 9);
                if (i < 3) y.set(1, "create:polished_cut_limestone|cut_sandstone");
                if (i == 1 && a == 11) { for (int q = 2; q <= t; q++) y.set(q, "create:limestone_pillar[axis=y]|sandstone"); if (t > 8) y.set(t + 1, "create:polished_cut_limestone|cut_sandstone"); }
            }
        });
        Pieces.of(s, q -> plan(q, s)).draw(w);
    }

    private ColosseumGen() {}
}
