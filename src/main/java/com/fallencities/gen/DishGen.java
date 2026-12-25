package com.fallencities.gen;

import com.fallencities.build.*;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Antena gigante orientable en un claro: la antena en el centro, garaje y grupos a los lados de la entrada, subestación detrás y bosque alrededor. */
final class DishGen {
    /** Centro del pedestal, calzada de la entrada y radio de la que rodea la antena. */
    static final int C = 70, ROAD = 65, WIDE = 9, IN = 20, OUT = 27;

    private static void plan(Pieces q, Landmarks.Spot s) {
        Rand r = new Rand(s.seed ^ 0xD15BL);
        // mira hacia la entrada o hacia un lado; el eje del pedestal no se mueve
        Direction d = r.pick(Direction.NORTH, Direction.NORTH, Direction.EAST, Direction.WEST);
        int u = C - (d == Direction.NORTH ? Dish.CX : d == Direction.EAST ? Dish.D - 1 - Dish.CZ : Dish.CZ), v = C - (d == Direction.NORTH ? Dish.CZ : d == Direction.EAST ? Dish.CX : Dish.W - 1 - Dish.CX);
        boolean n = d == Direction.NORTH;
        q.add(u, v, n ? Dish.W : Dish.D, n ? Dish.D : Dish.W, 0, d, () -> Dish.make(s.seed ^ 1, s.theme));
        q.add(80, 9, Dish.GAR_W, Dish.GAR_D, 0, Direction.NORTH, () -> Dish.garage(s.seed ^ 2, s.theme));
        q.add(26, 8, Duga.wide(4), Duga.HOUSE_D, 0, Direction.NORTH, () -> Duga.house(s.seed ^ 3, s.theme, 4, 2, false, -1, "office", "bedroom", "bedroom", "kitchen", "lab", "storage", "bath", "bedroom", "meeting"));
        q.add(101, 111, SolarField.SUB_W, SolarField.SUB_D, 0, Direction.NORTH, () -> SolarField.substation(s.seed ^ 4, s.theme));
        for (int k = 0; k < 3; k++) { long seed = r.next(); q.add(88 + k * 11, 100, SolarField.INV_W, SolarField.INV_D, 0, Direction.NORTH, () -> SolarField.cabin(seed, false)); } // grupos electrógenos
        q.add(8, 118, 12, 12, 0, Direction.NORTH, () -> Dish.tanks(s.seed ^ 5));
        for (int[] c : new int[][]{{75, 14, 12}, {66, 24, 10}, {110, 14, 0}, {59, 94, 2}}) {
            long seed = r.next();
            if (r.chance(.3)) continue;
            boolean truck = c[2] < 10;
            q.add(c[0], c[1], truck ? 12 : 3, truck ? 3 : 6, 0, truck ? Direction.EAST : Direction.NORTH, () -> truck ? Wrecks.truck(new Rand(seed), c[2]) : Wrecks.car(new Rand(seed), c[2] - 10));
        }
        Forest.plant(q, r, s, 420, (a, b) -> Math.hypot(a - C, b - C) > 44 && Math.abs(a - ROAD - WIDE / 2) > 11 && !(b < 32 && a > 20 && a < 126) && !(a > 80 && b > 94) && !(a < 25 && b > 112));
    }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        Grounds y = new Grounds(w, s, s.W / 2 - 6, s.W / 2 + 6);
        y.each(() -> {
            if (y.fence()) return;
            int u = y.u, v = y.v;
            double d = Math.hypot(u - C, v - C);
            if (u > ROAD && u <= ROAD + WIDE && v < C - IN) y.road(u - ROAD - 1, v, WIDE);
            else if (d > IN && d < OUT) y.road((int) (d - IN), (int) (Math.atan2(v - C, u - C) * 24) + 96, 7);
            else if (d <= IN || v >= 26 && v < 31 && u > 40 && u < 104 || v >= 11 && v < 26 && u > ROAD + WIDE && u < 80 || u >= 116 && u < 119 && v >= 90 && v < 100 || v >= 87 && v < 91 && u >= 86 && u < 122) y.path();
            else y.wild(.6);
        });
        Pieces.of(s, q -> plan(q, s)).draw(w);
    }

    private DishGen() {}
}
