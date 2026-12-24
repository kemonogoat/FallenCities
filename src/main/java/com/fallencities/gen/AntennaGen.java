package com.fallencities.gen;

import com.fallencities.build.*;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Campo de antenas: radiotelescopio al fondo, dos filas de parabólicas sobre raíles, mástil detrás y centro de control junto a la entrada. */
final class AntennaGen {
    /** Calle principal, transversal, centro de las filas de parabólicas y sus v. */
    private static final int MAIN = 96, CROSS = 34, LEFT = 30, RIGHT = 169;
    private static final int[] ROW = {58, 98, 138};

    private static void plan(Pieces q, Landmarks.Spot s) {
        Rand r = new Rand(s.seed ^ 0xA27E1AL);
        double turn = r.d(-35, 35), tilt = r.d(40, 65);
        int bad = r.i(6), half = (bad + r.i(1, 5)) % 6;
        q.add(MAIN + 3 - Antennas.BIG_X, 56, Antennas.BIG_W, Antennas.BIG_D, 0, Direction.NORTH, () -> Antennas.giant(s.seed ^ 1, s.theme));
        q.add(MAIN + 3 - Antennas.MAST / 2, 121, Antennas.MAST, Antennas.MAST, 0, Direction.NORTH, () -> Antennas.mast(s.seed ^ 2));
        q.add(110, 10, Antennas.CTRL_W, Antennas.CTRL_D, 0, Direction.NORTH, () -> Antennas.control(s.seed ^ 3, s.theme));
        for (int k = 0; k < 6; k++) {
            int state = k == bad ? 2 : k == half ? 1 : 0, u = k < 3 ? LEFT : RIGHT;
            long seed = r.next();
            q.add(u - Antennas.DISH / 2, ROW[k % 3] - Antennas.DISH / 2, Antennas.DISH, Antennas.DISH, 0, Direction.NORTH, () -> Antennas.dish(seed, s.theme, state, turn, tilt));
        }
        for (int[] c : new int[][]{{70, 14, 10}, {76, 14, 14}, {97, 24, 11}, {60, 36, 0}, {146, 15, 10}}) {
            long seed = r.next();
            if (r.chance(.25)) continue;
            boolean truck = c[2] < 10;
            q.add(c[0], c[1], truck ? 12 : 3, truck ? 3 : 6, 0, truck ? Direction.EAST : r.chance(.5) ? Direction.NORTH : Direction.SOUTH, () -> truck ? Wrecks.truck(new Rand(seed), c[2]) : Wrecks.car(new Rand(seed), c[2] - 10));
        }
    }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        Grounds y = new Grounds(w, s, MAIN - 1, MAIN + 8);
        y.each(() -> {
            if (y.fence()) return;
            int u = y.u, v = y.v, a = Math.min(Math.abs(u - LEFT), Math.abs(u - RIGHT));
            boolean track = v >= CROSS + 8 && v <= 154;
            if (u >= MAIN && u < MAIN + 8 && v < 58) y.road(u - MAIN, v, 8);
            else if (v >= CROSS && v < CROSS + 7 && u > LEFT - 8 && u < RIGHT + 8) y.road(v - CROSS, u, 7);
            else if (u >= 66 && u < 90 && v >= 11 && v < 24 || u >= 90 && u < MAIN && v >= 16 && v < 20) y.mix(0, LaunchControl.ASPHALT);
            else if (track && a == 4) { y.set(0, "smooth_stone"); y.set(1, y.c > .74 ? "air" : "polished_deepslate_slab"); } // carriles de las parabólicas
            else if (track && a < 7) { if (v % 3 == 0 && a < 6) y.set(0, "stripped_spruce_log"); else y.mix(0, "gravel*4,andesite,coarse_dirt"); }
            else if (u >= MAIN + 2 && u <= MAIN + 5 && v >= 104 && v < 142 || v >= 18 && v < 21 && u >= MAIN + 8 && u < 112) y.path();
            else y.wild(.35);
        });
        Pieces.of(s, q -> plan(q, s)).draw(w);
    }

    private AntennaGen() {}
}
