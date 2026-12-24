package com.fallencities.gen;

import com.fallencities.Vehicles;
import com.fallencities.build.*;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Estación de lanzamiento: el suelo del recinto, columna a columna, y sus piezas. Césped cruzado por la calle principal, la transversal, caminos curvos de
 * hormigón, canales y el camino de la oruga, que va del edificio de ensamblaje a la plataforma del cohete pesado.
 */
final class LaunchGen {
    /** Esquinas de las piezas en el plano de 240x240. El centro de HEAVY y el de HALL caen en u = 60: por ahí va el camino de la oruga. */
    static final int[] HALL = {22, 16}, CONTROL = {138, 16}, HEAVY = {6, 124}, TOWER = {130, 124};
    /** Lado del plano, calle principal y su final, calle transversal, camino de la oruga y distancia de la valla al borde. */
    private static final int N = 240, MAIN = 114, MAIN_END = 233, CROSS = 100, WAY = 48, WAY_FROM = 90, WAY_TO = 123, WALL = 3;
    private static final int GRASS = 0, ROAD = 1, YELLOW = 2, WHITE = 3, PATH = 4, TRACK = 5, CURB = 6, SLAB = 7, WATER = 8, LIP = 9, PIECE = 10, JOINT = 11;
    /** Caminos de hormigón: ancho y vértices u, v. Las esquinas se redondean. */
    private static final int[][] PATHS = {
            {5, 114, 9, 76, 9, 44, 9, 12, 9, 12, 38, 12, 70, 12, 100}, {5, 125, 9, 160, 9, 196, 9, 228, 9, 228, 38, 228, 70, 228, 100}, // vuelta por detrás de los edificios
            {5, 97, 48, 104, 48, 107, 58, 114, 58}, {7, 125, 52, 138, 52}, {4, 125, 74, 131, 74, 131, 84, 138, 84},
            {4, 28, 111, 28, 117, 38, 117, 48, 117}, {4, 71, 116, 88, 116, 98, 116, 104, 111}, {8, 180, 111, 180, 124}, {4, 212, 111, 212, 118, 200, 118, 183, 118}, {4, 138, 111, 138, 117, 150, 117, 176, 117}};
    /** Canales y charcas: centro y semiejes; los canales rectos llevan un 1. */
    private static final int[][] WATERS = {{31, 95, 12, 2, 1}, {166, 95, 17, 2, 1}, {205, 95, 12, 2, 1}, {105, 29, 4, 9, 0}, {132, 30, 3, 8, 0}, {233, 215, 1, 9, 0}};
    private static final byte[] MAP = map();

    private static void plan(Pieces q, Landmarks.Spot s) {
        Rand r = new Rand(s.seed ^ 0x1A7C4L);
        for (int[] t : new int[][]{{132, 66}, {131, 92}, {18, 28}, {18, 58}, {18, 84}, {233, 24}, {233, 62}, {233, 88}, {62, 13}, {86, 4}, {160, 4}, {186, 13}, {218, 115}, {80, 95}, {92, 93}, {8, 118}, {158, 113}}) {
            long seed = r.next();
            if (r.chance(.72)) q.add(t[0] - 5, t[1] - 5, 11, 11, 0, Direction.NORTH, () -> Homes.streetTree(new Rand(seed), s.theme));
        }
        q.add(HALL[0], HALL[1], LaunchHall.W, LaunchHall.D, 0, Direction.NORTH, () -> LaunchHall.make(s.seed ^ 1, s.theme));
        q.add(CONTROL[0], CONTROL[1], LaunchControl.W, LaunchControl.D, 0, Direction.NORTH, () -> LaunchControl.make(s.seed ^ 2, s.theme));
        q.add(HEAVY[0], HEAVY[1], LaunchHeavy.W, LaunchHeavy.D, 0, Direction.NORTH, () -> LaunchHeavy.make(s.seed ^ 3, s.theme));
        q.add(TOWER[0], TOWER[1], LaunchTower.W, LaunchTower.D, 0, Direction.NORTH, () -> LaunchTower.make(s.seed ^ 4, s.theme));
        q.add(LaunchControl.GATE_U, 0, LaunchControl.GATE_W, LaunchControl.GATE_D, 0, Direction.NORTH, () -> LaunchControl.gate(s.seed ^ 5));
        q.add(100, 67, LaunchControl.YARD_W, LaunchControl.YARD_D, 0, Direction.NORTH, () -> LaunchControl.yard(s.seed ^ 6));
        q.add(LaunchControl.PIPE_U, 119, LaunchControl.PIPE_W, LaunchControl.PIPE_D, 0, Direction.NORTH, () -> LaunchControl.pipes(s.seed ^ 7));
        // restos en las calles: u, v, qué es (-1 autobús, 0 a 2 camión, de 10 en adelante coche) y hacia dónde mira
        for (int[] c : new int[][]{{115, 13, -1, 2}, {122, 17, 11, 0}, {116, 74, 14, 2}, {121, 88, 10, 0}, {150, 102, 1, 3}, {84, 107, 10, 1}, {205, 107, 0, 1}, {120, 142, 1, 0}, {116, 160, 10, 2}, {200, 103, 14, 3}}) {
            long seed = r.next();
            int du = r.i(0, 1), dv = r.i(-2, 2), n = c[2] == -1 ? 11 : c[2] >= 10 ? 6 : 12;
            if (r.chance(.15)) continue;
            Direction d = Direction.from2DDataValue(c[3]);
            boolean along = d.getAxis() == Direction.Axis.X;
            q.add(c[0] + (along ? dv : du), c[1] + (along ? du : dv), along ? n : 3, along ? 3 : n, 0, d, () -> { Rand k = new Rand(seed); return c[2] == -1 ? Wrecks.bus(k) : c[2] >= 10 ? Wrecks.car(k, c[2] - 10) : Wrecks.truck(k, c[2]); });
        }
        Bays.add(q.bays, s, Vehicles.ARMY, MAIN + 1, 30, MAIN + 10, 50, 12);
        Bays.add(q.bays, s, Vehicles.STREET, MAIN + 1, 182, MAIN + 10, 202, 12);
        Bays.add(q.bays, s, Vehicles.STREET, 18, CROSS + 1, 38, CROSS + 10, 12);
        Bays.add(q.bays, s, Vehicles.ARMY, 168, CROSS + 1, 188, CROSS + 10, 12);
    }

    static List<Bays.Bay> bays(Landmarks.Spot s) { return Pieces.of(s, q -> plan(q, s)).bays; }

    /* ---------- plano ---------- */

    private static boolean in(int u, int v, int[] a, int w, int d) { return u >= a[0] && v >= a[1] && u < a[0] + w && v < a[1] + d; }

    private static boolean piece(int u, int v) {
        return in(u, v, HALL, LaunchHall.W, LaunchHall.D) || in(u, v, CONTROL, LaunchControl.W, LaunchControl.D) || in(u, v, HEAVY, LaunchHeavy.W, LaunchHeavy.D) || in(u, v, TOWER, LaunchTower.W, LaunchTower.D);
    }

    /** Qué hay en cada columna; es igual en todas las estaciones. */
    private static byte[] map() {
        byte[] m = new byte[N * N];
        for (int[] p : PATHS) path(m, p);
        for (int v = 65; v <= 94; v++) for (int u = 98; u < MAIN; u++) m[v * N + u] = PATH; // patio de contenedores
        for (int v = 0; v < N; v++) for (int u = 0; u < N; u++) if (m[v * N + u] == PATH && (u % 8 == 0 || v % 8 == 0)) m[v * N + u] = JOINT;
        for (int[] c : WATERS) for (int v = 0; v < N; v++) for (int u = 0; u < N; u++) {
            int i = v * N + u, a = Math.abs(u - c[0]), b = Math.abs(v - c[1]);
            if (m[i] != GRASS) continue;
            if (c[4] == 1 ? a <= c[2] && b <= c[3] : Math.hypot(a / (c[2] + .5), b / (c[3] + .5)) <= 1) m[i] = WATER;
            else if (c[4] == 1 ? a <= c[2] + 1 && b <= c[3] + 1 : Math.hypot(a / (c[2] + 1.9), b / (c[3] + 1.9)) <= 1) m[i] = LIP;
        }
        for (int v = 0; v < N; v++) for (int u = 0; u < N; u++) {
            int i = v * N + u, a = u - MAIN, c = v - CROSS, w = u - WAY;
            boolean cross = c >= 0 && c < 12 && u >= 6 && u < N - 6, main = a >= 0 && a < 12 && v < MAIN_END;
            if (piece(u, v)) m[i] = PIECE;
            else if (cross && w >= 0 && w < 24) m[i] = SLAB; // la oruga cruza la calle sobre losas
            else if (w >= 0 && w < 24 && v >= WAY_FROM && v <= WAY_TO) m[i] = (byte) (w == 0 || w == 23 || w == 9 || w == 14 ? CURB : w < 9 || w > 14 ? TRACK : GRASS);
            else if (cross && main) m[i] = ROAD;
            else if (cross) m[i] = (byte) ((c == 5 || c == 6) && u % 8 < 4 ? YELLOW : (w == -3 || w == 26) && c > 0 && c < 11 || c == 0 || c == 11 ? WHITE : ROAD);
            else if (main) m[i] = (byte) ((a == 5 || a == 6) && v % 8 < 4 && (c < -4 || c > 15) ? YELLOW : (c == -3 || c == 14) && a % 3 != 0 || a == 0 || a == 11 ? WHITE : ROAD);
            else { // esquinas redondeadas del cruce
                int e = a < 0 ? -a : a - 11, f = c < 0 ? -c : c - 11;
                if (e > 0 && e < 6 && f > 0 && f < 6 && Math.hypot(6 - e, 6 - f) > 5.6) m[i] = ROAD;
            }
        }
        return m;
    }

    /** Banda de ancho p[0] por los vértices, con cada esquina convertida en curva. */
    private static void path(byte[] m, int[] p) {
        List<double[]> l = new ArrayList<>();
        for (int k = 1; k < p.length; k += 2) l.add(new double[]{p[k], p[k + 1]});
        for (int t = 0; t < 4; t++) {
            List<double[]> o = new ArrayList<>();
            o.add(l.get(0));
            for (int k = 0; k + 1 < l.size(); k++) for (double f : new double[]{.25, .75}) o.add(new double[]{l.get(k)[0] * (1 - f) + l.get(k + 1)[0] * f, l.get(k)[1] * (1 - f) + l.get(k + 1)[1] * f});
            o.add(l.get(l.size() - 1));
            l = o;
        }
        double h = p[0] / 2.0;
        for (int k = 0; k + 1 < l.size(); k++) {
            double ax = l.get(k)[0], ay = l.get(k)[1], bx = l.get(k + 1)[0] - ax, by = l.get(k + 1)[1] - ay, q = Math.max(1e-6, bx * bx + by * by);
            for (int v = (int) (Math.min(ay, ay + by) - h) - 1; v <= Math.max(ay, ay + by) + h + 1; v++) for (int u = (int) (Math.min(ax, ax + bx) - h) - 1; u <= Math.max(ax, ax + bx) + h + 1; u++) {
                if (u < 0 || v < 0 || u >= N || v >= N) continue;
                double t = Math.max(0, Math.min(1, ((u - ax) * bx + (v - ay) * by) / q));
                if (Math.hypot(u - ax - bx * t, v - ay - by * t) <= h) m[v * N + u] = PATH;
            }
        }
    }

    private static int at(int u, int v) { return u < 0 || v < 0 || u >= N || v >= N ? GRASS : MAP[v * N + u]; }

    private static boolean wall(int u, int v) {
        return Math.min(Math.min(u, v), Math.min(N - 1 - u, N - 1 - v)) == WALL && !(v == WALL && u >= LaunchControl.GATE_U + 18 && u < LaunchControl.GATE_U + 38); // ese trozo lo dibuja la puerta
    }

    /** Alto de la valla: 0 donde está caída. */
    private static int fence(long seed, int u, int v) { double n = Noise.n2(seed ^ 91, (u + v) / 7., (u - v) / 7.); return n > .9 ? 0 : n > .84 ? 2 : 4; }

    /** Farolas: 1 = poste, 2 = brazo sobre la calzada. */
    private static int lamp(int u, int v) {
        int a = u - MAIN, c = v - CROSS;
        if (v % 24 == 12 && v > 20 && v < MAIN_END && (c < -2 || c > 14)) { if (a == -1 || a == 12) return 1; if (a == 0 || a == 11) return 2; }
        if (u % 24 == 16 && (u < WAY - 2 || u > WAY + 26) && u < N - 14) { if (c == -1 || c == 12) return 1; if (c == 0 || c == 11) return 2; }
        return 0;
    }

    /* ---------- dibujo ---------- */

    /** Un bloque a h del suelo en la columna que se dibuja. */
    interface Put { void set(int h, BlockState b); }

    /** Una columna. to = casilla del plano que queda al lado según se mira en el mundo: hace falta para unir la valla. */
    static void column(Put w, long seed, Theme th, int u, int v, int x, int z, Function<Direction, int[]> to) {
        double n = Noise.fbm(seed, x * .07, z * .07), k = Rand.at(seed, x, z), c = Noise.fbm(seed ^ 5, x * .23, z * .23);
        boolean dry = th == Theme.DRY;
        int t = at(u, v);
        if (t == PIECE) return;
        if (wall(u, v)) {
            int h = fence(seed, u, v);
            boolean post = (u + v) % 6 == 0;
            w.set(0, B.mix("light_gray_concrete*3,smooth_stone*2,andesite").at(seed, x, 0, z));
            for (int y = 1; y <= h; y++) {
                BlockState b = B.s(post ? "polished_deepslate_wall" : y == 4 ? "iron_bars" : LaunchControl.FENCE);
                for (Direction d : Direction.Plane.HORIZONTAL) { int[] o = to.apply(d); if (wall(o[0], o[1]) && fence(seed, o[0], o[1]) >= y) b = B.set(b, d.getName(), post ? "low" : "true"); }
                w.set(y, b);
            }
            if (h == 4 && k < .8) w.set(5, B.s("cobweb")); // concertina
            return;
        }
        switch (t) {
            case ROAD, YELLOW, WHITE -> {
                boolean torn = c > .74;
                w.set(0, t != ROAD && k < .78 && !torn ? B.s(t == YELLOW ? "yellow_concrete" : "white_concrete") : B.mix(torn ? "gravel*3,coarse_dirt*2,cobbled_deepslate,gray_concrete_powder" : Military.ASPHALT).at(seed, x, 0, z));
                if (!dry && torn && k < .3) w.set(1, B.s("moss_carpet"));
            }
            case PATH, JOINT -> {
                w.set(0, B.mix(c > .77 ? "coarse_dirt*2,gravel*2,cobblestone" : t == JOINT ? "andesite*2,light_gray_concrete" : "smooth_stone*4,light_gray_concrete*4,polished_andesite,andesite").at(seed, x, 0, z));
                if (!dry && c > .7 && k < .25) w.set(1, B.s("moss_carpet"));
            }
            case TRACK -> w.set(0, B.mix(n > .7 ? "gravel*4,coarse_dirt*2,andesite" : "diorite*3,gravel*3,light_gray_concrete_powder*3,white_concrete_powder,andesite").at(seed, x, 0, z));
            case CURB -> w.set(0, B.mix("smooth_stone*4,light_gray_concrete*3,mossy_cobblestone").at(seed, x, 0, z));
            case SLAB -> w.set(0, v == CROSS || v == CROSS + 11 ? B.s((u + v) % 4 < 2 ? "yellow_concrete" : "black_concrete") : u % 4 == 0 || (v - CROSS) % 4 == 0 ? B.s("polished_andesite") : B.mix("smooth_stone*6,light_gray_concrete*2,stone").at(seed, x, 0, z));
            case WATER -> {
                w.set(-3, B.mix("clay*2,mud*2,packed_mud").at(seed, x, 0, z));
                for (int y = -2; y <= 0; y++) w.set(y, B.s("water"));
                if (!dry && c > .6 && k < .3) w.set(1, B.s("lily_pad"));
            }
            case LIP -> {
                boolean box = v > 90 && v < 100;
                for (int y = -2; y < 0; y++) w.set(y, B.s(box ? "smooth_stone" : "dirt"));
                w.set(0, box ? B.mix("smooth_stone*3,light_gray_concrete*3,mossy_cobblestone,andesite").at(seed, x, 0, z) : B.s(dry ? "coarse_dirt" : "grass_block"));
            }
            default -> {
                if (n > .69) w.set(0, B.mix("coarse_dirt*3,rooted_dirt,gravel").at(seed, x, 0, z));
                else if (dry) { if (k < .02) { w.set(0, B.s("coarse_dirt")); w.set(1, B.s("dead_bush")); } }
                else {
                    w.set(0, B.s("grass_block"));
                    if (c > .78 && k > .45) { w.set(1, B.s(k > .8 ? "azalea_leaves[persistent=true]" : "oak_leaves[persistent=true]")); if (k > .7 && c > .82) w.set(2, B.s("oak_leaves[persistent=true]")); }
                    else if (k < .2 + (c - .5) * .5) w.set(1, B.s(k < .02 ? "dandelion" : k < .05 ? "fern" : k < .06 ? "oxeye_daisy" : "short_grass"));
                }
            }
        }
        int l = lamp(u, v);
        if (l == 1) {
            boolean stub = Rand.at(seed ^ 77, u, v) < .2;
            w.set(0, B.s("smooth_stone")); w.set(1, B.s("polished_deepslate"));
            for (int y = 2; y <= (stub ? 3 : 7); y++) w.set(y, B.s("polished_deepslate_wall"));
        } else if (l == 2) {
            int pu = u == MAIN ? u - 1 : u == MAIN + 11 ? u + 1 : u, pv = pu != u ? v : v == CROSS ? v - 1 : v + 1;
            if (at(pu, pv) == PIECE || Rand.at(seed ^ 77, pu, pv) < .2) return;
            w.set(7, B.s("polished_deepslate_wall"));
            w.set(6, B.s("createdeco:yellow_iron_lamp[facing=down,lit=" + (k < .4) + "]|lantern[hanging=true]"));
        }
    }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int[] a = s.local(x, z);
            if (a[0] < 0 || a[1] < 0 || a[0] >= s.W || a[1] >= s.D) continue;
            int fx = x, fz = z;
            column((h, b) -> w.set(fx, s.g + h, fz, b), s.seed, s.theme, a[0], a[1], x, z, d -> s.local(fx + d.getStepX(), fz + d.getStepZ()));
        }
        Pieces.of(s, q -> plan(q, s)).draw(w);
    }

    private LaunchGen() {}
}
