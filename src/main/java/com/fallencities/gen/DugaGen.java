package com.fallencities.gen;

import com.fallencities.build.*;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Radar Duga: el muro alto y, detrás, el bajo; delante, el edificio de mando en L, el cuartel y el puesto de guardia. */
final class DugaGen {
    /** Calzada de la entrada, calle transversal y v de los dos muros. */
    static final int ROAD = 135, WIDE = 9, CROSS = 49, TALL_U = 34, TALL_V = 71, LOW_U = 12, LOW_V = 95, HQ_U = 160, HQ_V = 10, HQ = 9, WING = 4;

    private static void plan(Pieces q, Landmarks.Spot s, int top) {
        Rand r = new Rand(s.seed ^ 0xD06AL);
        int tall = Math.max(38, Math.min(90, top - s.g - 12)), low = Math.min(tall / 2, 42);
        q.add(TALL_U, TALL_V, Duga.width(15, 16), Duga.DEPTH, 0, Direction.NORTH, () -> Duga.wall(s.seed ^ 1, s.theme, 15, 16, tall));
        q.add(LOW_U, LOW_V, Duga.width(14, 15), Duga.DEPTH, 0, Direction.NORTH, () -> Duga.wall(s.seed ^ 2, s.theme, 14, 15, low));
        q.add(14, 62, Duga.PYR, Duga.PYR, 0, Direction.NORTH, () -> Duga.pylon(s.seed ^ 3, tall * 7 / 10));
        q.add(8, 80, Duga.PYR, Duga.PYR, 0, Direction.NORTH, () -> Duga.pylon(s.seed ^ 4, tall / 2));
        // mando: el cuerpo largo y un ala de ladrillo por detrás, con los pasillos unidos
        q.add(HQ_U, HQ_V, Duga.wide(HQ), Duga.HOUSE_D, 0, Direction.NORTH, () -> Duga.house(s.seed ^ 5, s.theme, HQ, 3, false, 1, "office", "control", "server", "office", "office", "meeting", "office", "control", "military", "library", "kitchen", "storage", "lab", "office", "server", "bath", "class"));
        int[] w = {HQ_U + 1 + Duga.SLOT + 1 + 3 - 7, HQ_V + Duga.HOUSE_D};
        q.add(w[0], w[1], Duga.HOUSE_D, Duga.wide(WING), 0, Direction.EAST, () -> Duga.house(s.seed ^ 6, s.theme, WING, 2, true, -2, "lab", "server", "storage", "military", "workshop", "office", "lab", "bath"));
        q.add(52, 12, Duga.wide(7), Duga.HOUSE_D, 0, Direction.NORTH, () -> Duga.house(s.seed ^ 7, s.theme, 7, 2, false, -1, "bedroom", "cell", "bedroom", "bath", "armory", "bedroom", "kitchen", "cell", "military", "class"));
        q.add(ROAD - Duga.POST_W, 5, Duga.POST_W, Duga.POST_D, 0, Direction.NORTH, () -> Duga.post(s.seed ^ 8, s.theme));
        q.add(24, 24, Dish.GAR_W, Dish.GAR_D, 0, Direction.NORTH, () -> Dish.garage(s.seed ^ 9, s.theme));
        q.add(239, 91, SolarField.SUB_W, SolarField.SUB_D, 0, Direction.NORTH, () -> SolarField.substation(s.seed ^ 10, s.theme));
        for (int[] c : new int[][]{{110, 45, 2}, {118, 50, 2}, {150, 51, 0}, {60, 34, 2}, {76, 34, 2}, {146, 30, 11}, {150, 30, 14}, {215, 50, 2}}) {
            long seed = r.next();
            if (r.chance(.25)) continue;
            boolean truck = c[2] < 10;
            q.add(c[0], c[1], truck ? 12 : 3, truck ? 3 : 6, 0, truck ? r.chance(.5) ? Direction.EAST : Direction.WEST : Direction.NORTH, () -> truck ? Wrecks.truck(new Rand(seed), c[2]) : Wrecks.car(new Rand(seed), c[2] - 10));
        }
        for (int k = 0; k < 2; k++) { long seed = r.next(); q.add(66 + k * 110 + r.i(30), 56, 17, 15 + 5, 0, Direction.NORTH, () -> Duga.fallen(seed)); }
        Forest.plant(q, r, s, 700, (u, v) -> v < CROSS - 5 && v > 34 && u < ROAD - 6 && !(u > 54 && u < 96 && v < 42) || v > CROSS + 13 && v < TALL_V - 4 && (u < 58 || u > 120 && u < 168) && !(u > 8 && u < 34)
                || v < 44 && u > ROAD + 16 && u < HQ_U - 6 && v < 24 || u > HQ_U + 26 && v > HQ_V + 23 && v < CROSS - 5 || u > HQ_U + Duga.wide(HQ) + 5 && v < CROSS - 5 || u < 20 && v < 58 || u > 226 && v > 91 && u < 235 || u > 111 && u < ROAD - 6 && v > 19 && v < 44);
    }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        Grounds y = new Grounds(w, s, s.W / 2 - 6, s.W / 2 + 6);
        y.each(() -> {
            if (y.fence()) return;
            int u = y.u, v = y.v;
            if (u > ROAD && u <= ROAD + WIDE && v < CROSS) y.road(u - ROAD - 1, v, WIDE);
            else if (v >= CROSS && v < CROSS + 7 && u > 8 && u < s.W - 8) y.road(v - CROSS, u, 7);
            else if (u >= 268 && u < 274 && v >= CROSS + 7 && v < 91) y.road(u - 268, v, 6);
            else if (u > ROAD + WIDE && u < HQ_U + 45 && v >= 6 && v < 9 || u > ROAD + WIDE && u < HQ_U + 5 && v >= 28 && v < 40 || u >= 40 && u < ROAD && v >= 17 && v < 20 && !(u >= 52 && u < 111) || u >= 40 && u < 110 && v >= 8 && v < 11 || u >= 111 && u < 114 && v >= 8 && v < 20
                    || v >= 41 && v < 43 && u >= 24 && u < 112 || u >= 24 && u < 48 && v >= 18 && v < 24 || u >= 48 && u < 51 && v >= 18 && v < CROSS || u >= 139 && u < 142 && v >= CROSS + 7 && v < TALL_V + 7) y.path();
            else y.wild(v > 60 ? .75 : .55);
        });
        Pieces.of(s, q -> plan(q, s, w.max)).draw(w);
    }

    private DugaGen() {}
}
