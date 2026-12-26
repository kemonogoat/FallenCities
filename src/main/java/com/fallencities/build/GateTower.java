package com.fallencities.build;

import com.fallencities.plan.Strait;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Torre de un puente colgante: dos patas huecas y escalonadas con travesaños. x cruza la calzada (centro en {@link #X}), z va a lo largo (centro en {@link #Z}).
 * La capa 0 es lo alto del pilar. Dentro de cada pata sube una escalera de caracol de ocho bloques por vuelta: sale al pilar, a la pasarela de servicio,
 * al tablero, a los tres travesaños y a la azotea.
 */
final class GateTower {
    static final int X = 20, Z = 9;
    /** Travesaños, sobre el tablero: capa de abajo y altura de su suelo. El primero lleva la pasarela de servicio. */
    private static final int[][] BEAM = {{-14, -9}, {18, 23}, {34, 39}, {47, 52}, {59, 64}};
    private final Vox v;
    private final Rand r;
    private final long s;
    /** Capa del tablero: la altura L está en la capa up + 1 + L. */
    private final int up;

    /** up = del pilar al tablero, múltiplo de 8. */
    static Vox make(long seed, int up) { return new GateTower(seed, up).build(); }

    private GateTower(long seed, int up) { r = new Rand(seed); s = r.next(); this.up = up; v = new Vox(41, up + Strait.TALL + 9, 19, 0); }

    private void set(int a, int l, int o, BlockState b) { v.set(X + a, up + 1 + l, Z + o, b); }

    private void set(int a, int l, int o, String b) { set(a, l, o, B.s(b)); }

    private void red(int a, int l, int o) { set(a, l, o, Gate.red(s, a, l, o)); }

    /** Cara de fuera de la pata y medio fondo a cada altura. */
    private static int wide(int l) { return l < -14 ? 17 : l < 23 ? 15 : 14; }

    private static int deep(int l) { return l < -14 ? 6 : l < 23 ? 5 : l < 52 ? 4 : 3; }

    private Vox build() {
        for (int f = -1; f <= 1; f += 2) leg(f);
        for (int[] b : BEAM) beam(b[0], b[1]);
        braces();
        for (int f = -1; f <= 1; f += 2) { stairs(f); porch(f); }
        crown();
        Rooms m = new Rooms(v, r.fork(5));
        for (int f = -1; f <= 1; f += 2) {
            m.loot(X + f * 11, up + 1 - 9, Z + 3, r.pick("tools", "workshop", "storage"), Direction.NORTH);
            if (r.chance(.6)) m.loot(X + f * 11, up + 1 + 64, Z + 2, "lookout", Direction.UP);
        }
        m.spawner(X + 4, up + 1 - 9, Z + 2, Mobs.Kind.WALKERS);
        m.spawner(X - 5, up + 1 + 39, Z - 1, Mobs.Kind.WALKERS);
        Finish.connect(v);
        return v;
    }

    private void leg(int f) {
        for (int l = -up - 1; l < Strait.TALL; l++) {
            int w = wide(l), d = deep(l);
            boolean band = l == -15 || l == 22 || l == 51;
            for (int a = 10; a <= w; a++) for (int o = -d; o <= d; o++) {
                boolean in = a >= 11 && a <= 13 && Math.abs(o) <= 2, corner = (a == 10 || a == w) && Math.abs(o) == d;
                if (in) { set(f * a, l, o, l == -up - 1 ? B.s("smooth_stone") : B.AIR); continue; }
                if (corner && !band) continue; // esquinas metidas: el escalón de las torres de verdad
                if (Math.abs(o) == d && d > 3 && a == 12 && !band && Math.floorMod(l, 8) > 1) continue; // canal a lo alto de las caras
                red(f * a, l, o);
            }
            if (Math.floorMod(l, 8) >= 5 && Math.floorMod(l, 8) <= 6 && l > -up + 3 && l < 60) for (int a = 14; a <= w; a++) set(f * a, l, 0, B.AIR); // ventanas
        }
    }

    private void beam(int lo, int top) {
        int t = Math.min(4, deep(lo + 1)), h = top - lo;
        for (int a = -9; a <= 9; a++) for (int o = -t; o <= t; o++) for (int l = lo; l < top; l++) {
            boolean face = Math.abs(o) == t, inner = l > lo && l < top - 1;
            if (face && inner && a % 3 != 0) continue; // nervios
            if (!face && inner && Math.abs(o) < t - 1) continue;
            red(a, l, o);
        }
        for (int f = -1; f <= 1; f += 2) for (int o = -t + 1; o < t; o++) { // cartelas
            for (int k = 1; k <= 3; k++) for (int a = 10 - (4 - k); a <= 9; a++) red(f * a, lo - k, o);
            if (lo > 0 && top < 60) red(f * 9, top, o);
        }
        // suelo con barandilla y paso a las dos patas
        boolean front = Math.floorMod(top, 8) == 4;
        for (int a = -9; a <= 9; a++) for (int o = -t; o <= t; o += 2 * t) if (top > 0 || Math.abs(a) > 1) set(a, top, o, B.set(B.s(Works.RAIL), o < 0 ? "north" : "south", "true"));
        if (top < 60) for (int f = -1; f <= 1; f += 2) for (int l = top; l < top + 2; l++) for (int a = 9; a <= 10; a++) set(f * a, l, front ? -2 : 2, B.AIR);
        if (h > 0 && lo > 0) for (int a = -8; a <= 8; a += 8) set(a, top - 1, 0, "createdeco:yellow_industrial_iron_lamp[facing=up,lit=false]|redstone_lamp");
    }

    /** Aspas de debajo del tablero, dobles y en las dos caras. */
    private void braces() {
        int lo = -up, hi = -15, n = hi - lo;
        if (n < 6) return;
        for (int o = -4; o <= 4; o += 8) for (int l = lo; l <= hi; l++) {
            double q = -9 + 18. * (l - lo) / n, k = 18. / n / 2 + .6;
            for (int a = -9; a <= 9; a++) if (Math.abs(a - q) <= k || Math.abs(a + q) <= k) red(a, l, o);
        }
        for (int o = -3; o <= 3; o++) { red(0, (lo + hi) / 2, o); red(0, (lo + hi) / 2 + 1, o); }
    }

    /** El peldaño k de la vuelta: a, fondo, si es de paso llano, y hacia dónde sube (0 atrás, 1 adentro, 2 adelante, 3 afuera). */
    private static final int[][] RING = {{13, 1, 0, 0}, {13, 0, 0, 0}, {13, -1, 0, 0}, {13, -2, 1, 0}, {12, -2, 0, 1}, {11, -2, 1, 0}, {11, -1, 0, 2}, {11, 0, 0, 2}, {11, 1, 0, 2}, {11, 2, 1, 0}, {12, 2, 0, 3}, {13, 2, 1, 0}};

    private void stairs(int f) {
        int l = -up - 1;
        for (int o = -1; o <= 1; o++) for (int y = -up; y < Strait.TALL - 1; y++) set(f * 12, y, o, Math.floorMod(y, 16) == 6 && o == 0 ? B.s("ochre_froglight") : B.s("light_gray_concrete"));
        while (l < Strait.TALL - 1) for (int[] q : RING) {
            boolean flat = q[2] == 1;
            if (!flat) l++;
            Direction d = switch (q[3]) { case 0 -> Direction.NORTH; case 2 -> Direction.SOUTH; case 1 -> f > 0 ? Direction.WEST : Direction.EAST; default -> f > 0 ? Direction.EAST : Direction.WEST; };
            set(f * q[0], l, q[1], flat ? B.s("smooth_stone") : B.f("stone_brick_stairs", d));
        }
        // puertas hacia fuera: al pilar y a la acera
        for (int y : new int[]{-up, 0}) for (int k = 0; k < 2; k++) for (int a = 14; a <= 17; a++) set(f * a, y + k, 2, B.AIR);
        for (int a = 14; a <= 15; a++) { red(f * a, 2, 2); red(f * a, -1, 2); }
        if (r.chance(.5)) v.door(X + f * 15, up + 1, Z + 2, "iron_door", f > 0 ? Direction.EAST : Direction.WEST, true, r.chance(.5));
    }

    /** La acera rodea la pata por fuera. */
    private void porch(int f) {
        for (int o = -8; o <= 8; o++) for (int a = 11; a <= 19; a++) {
            boolean in = Math.abs(o) <= 5 && a <= 15;
            if (in) continue;
            boolean rim = a == 19 || Math.abs(o) == 8 && a >= 15;
            set(f * a, -1, o, rim || o % 4 == 0 && a > 15 ? Gate.red(s, a, -1, o) : B.mix(Gate.PAVE).at(s, a, 0, o));
            if (Math.abs(o) % 4 == 0 || rim) red(f * a, -2, o);
            if (o % 4 == 0 && a < 19) for (int k = 1; k <= 19 - a && a > 15; k++) red(f * a, -2 - k, o); // ménsulas
            for (int l = 0; l < 3; l++) set(f * a, l, o, B.AIR);
            if (rim) set(f * a, 0, o, Gate.RAIL);
        }
    }

    /** Azotea: pretil, hueco de la escalera, baliza y mástil. */
    private void crown() {
        int t = Strait.TALL, y = t - 1;
        for (int f = -1; f <= 1; f += 2) {
            for (int o = -2; o <= 2; o++) for (int a = 11; a <= 13; a++) {
                boolean hole = a == 11 || a == 12 && o == 2;
                if (!hole && !(a == 13 && o == 2)) set(f * a, y, o, "smooth_stone");
            }
            for (int o = -3; o <= 3; o++) for (int a = 10; a <= 14; a++) if (a == 14 || Math.abs(o) == 3) set(f * a, t, o, Gate.RAIL);
            for (int o = -1; o <= 1; o++) set(f * 12, t, o, o == 0 ? B.s("smooth_stone") : B.s("smooth_stone_slab"));
            for (int l = t + 1; l < t + 6; l++) set(f * 12, l, 0, l == t + 5 ? "redstone_lamp" : "iron_bars");
        }
        for (int o = -3; o <= 3; o++) for (int a = -10; a <= 10; a += 20) if (Math.abs(o) < 3) set(a, t, o, B.AIR);
    }
}
