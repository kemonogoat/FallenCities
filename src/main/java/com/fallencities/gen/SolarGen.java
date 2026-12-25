package com.fallencities.gen;

import com.fallencities.build.*;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Campo solar: mesas de paneles en filas, inclinadas hacia el frente, con dos calles en cruz, inversores, baterías, subestación y centro de control. */
final class SolarGen {
    private static final int MAIN = 86, CROSS = 74, WIDE = 7;
    /** Mesa: ancho con su hueco, fondo del panel y separación entre filas. */
    private static final int TW = 16, TD = 7, PITCH = 11;

    private static void plan(Pieces q, Landmarks.Spot s) {
        Rand r = new Rand(s.seed ^ 0x501A2L);
        q.add(MAIN + 14, 9, SolarField.CTRL_W, SolarField.CTRL_D, 0, Direction.NORTH, () -> SolarField.control(s.seed ^ 1, s.theme));
        q.add(136, 9, SolarField.SUB_W, SolarField.SUB_D, 0, Direction.NORTH, () -> SolarField.substation(s.seed ^ 2, s.theme));
        q.add(s.W - 20, s.D - 21, SolarField.YARD, SolarField.YARD, 0, Direction.NORTH, () -> SolarField.yard(s.seed ^ 3, s.theme));
        for (int k = 0; k < 4; k++) { long seed = r.next(); q.add(MAIN + 12 + k * 10, 32, SolarField.INV_W, SolarField.INV_D, 0, Direction.NORTH, () -> SolarField.cabin(seed, true)); }
        for (int u : new int[]{30, 62, 112, 144}) for (int side = 0; side < 2; side++) { long seed = r.next(); q.add(u, side == 0 ? CROSS - 7 : CROSS + WIDE + 2, SolarField.INV_W, SolarField.INV_D, 0, side == 0 ? Direction.SOUTH : Direction.NORTH, () -> SolarField.cabin(seed, false)); }
        // seguidores: todos miran a la misma altura del sol, menos los atascados
        Rand f = r.fork(61);
        int tilt = f.i(1, 2);
        for (int j = 0; j < 4; j++) for (int i = 0; i < 5; i++) {
            long seed = f.next(); double k = f.d(); int state = k < .62 ? 0 : k < .8 ? 1 : k < .92 ? 2 : 3;
            q.add(9 + i * 14, CROSS + WIDE + 9 + j * 12, SolarField.TRACK_W, SolarField.TRACK_D, 0, state == 1 ? f.pick(Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH) : Direction.NORTH, () -> SolarField.tracker(seed, state, state == 1 ? 3 - tilt : tilt));
        }
        for (int[] c : new int[][]{{MAIN + 1, 22, 10}, {MAIN + 4, 52, 14}, {130, CROSS + 2, 0}, {MAIN + 1, 118, 10}, {40, CROSS + 1, 10}}) {
            long seed = r.next();
            if (r.chance(.3)) continue;
            boolean along = c[1] >= CROSS && c[1] < CROSS + WIDE; int len = c[2] < 10 ? 12 : 6;
            q.add(c[0], c[1], along ? len : 3, along ? 3 : len, 0, along ? Direction.EAST : r.chance(.5) ? Direction.NORTH : Direction.SOUTH, () -> c[2] < 10 ? Wrecks.truck(new Rand(seed), c[2]) : Wrecks.car(new Rand(seed), c[2] - 10));
        }
    }

    /** Mesa a la que pertenece la columna: {número, columna, fila de paneles}, o null. */
    private static int[] table(int u, int v) {
        boolean right = u >= MAIN, back = v >= CROSS;
        int a = right ? u - MAIN - WIDE - 3 : u - 8, b = back ? v - CROSS - WIDE - 8 : v - 9;
        if (a < 0 || b < 0 || a % TW >= TW - 2 || b % PITCH >= TD) return null;
        int i = a / TW, j = b / PITCH;
        if (i >= (right ? 5 : 4) || j >= (back ? 5 : 5) || right && !back && j < 3 || back && !right || back && i == 4 && j > 2) return null; // detrás a la izquierda, seguidores; en la esquina, la salida de la línea
        return new int[]{(right ? 100 : 0) + (back ? 50 : 0) + i * 10 + j, a % TW, b % PITCH};
    }

    private static void panels(Grounds y, int[] t) {
        long seed = y.s.seed ^ 0x9A7L;
        double state = Rand.at(seed, t[0], 1), tile = Rand.at(seed ^ 2, t[0] * 64 + t[1] / 3, t[2] / 2);
        int a = t[1], k = t[2], h = 2 + k / 2;
        boolean gone = tile < (state < .6 ? .04 : state < .75 ? .3 : .12), post = (a == 1 || a == 6 || a == 12) && (k == 2 || k == 6);
        if (state > .93) { if (post) y.set(1, "polished_deepslate_wall"); return; } // desmontada: solo quedan los pies
        if (state > .84) { // volcada
            if (!gone && y.k < .8) y.set(1, k == 3 && a % 4 == 1 ? "gray_concrete_powder" : SolarField.panel("bottom"));
            return;
        }
        if (post) for (int q = 1; q < h; q++) y.set(q, "polished_deepslate_wall");
        else if (k == 2 || k == 6) { if (gone) y.set(h, "smooth_stone_slab"); }
        if (gone && !post) return;
        boolean burnt = state > .78;
        y.set(h, burnt && y.c > .42 ? "polished_blackstone_slab[type=" + (k % 2 == 0 ? "bottom" : "top") + "]" : SolarField.panel(k % 2 == 0 ? "bottom" : "top"));
    }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        Grounds y = new Grounds(w, s, s.W / 2 - 6, s.W / 2 + 6);
        y.each(() -> {
            if (y.fence()) return;
            int u = y.u, v = y.v;
            int[] t = table(u, v);
            if (v < 4 && Math.abs(u - s.W / 2) <= 6) y.road(u - s.W / 2 + 6, v, 13);
            else if (u >= MAIN && u < MAIN + WIDE && v < s.D - 8) y.road(u - MAIN, v, WIDE);
            else if (v >= CROSS && v < CROSS + WIDE && u >= 8 && u < s.W - 8) y.road(v - CROSS, u, WIDE);
            else if (v >= 26 && v < 30 && u >= MAIN && u < 172 || u >= 112 && u < 115 && v < 11 && v > 5 || v >= 4 && v < 8 && u >= MAIN && u < 158) y.path();
            else y.wild(t == null ? .5 : .3);
            if (t != null) panels(y, t);
        });
        Pieces.of(s, q -> plan(q, s)).draw(w);
    }

    private SolarGen() {}
}
