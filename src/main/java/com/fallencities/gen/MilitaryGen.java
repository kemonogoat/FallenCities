package com.fallencities.gen;

import com.fallencities.Vehicles;
import com.fallencities.build.B;
import com.fallencities.build.Military;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Base militar: muro con torres y puerta, calles interiores y seis sectores, uno de ellos bombardeado. La semilla decide el reparto. */
final class MilitaryGen {
    /** Distancia del muro al borde, y esquinas de los sectores y las calles. */
    private static final int WALL = 5, RING = 11, MAIN = 85, GATE = 70;
    private static final int[] COL = {20, 98}, ROW = {19, 74, 127}, CROSS = {61, 115};
    private static final int[][] TOWERS = {{0, 0}, {171, 0}, {0, 171}, {171, 171}, {0, 86}, {171, 86}, {86, 171}};

    private static void plan(Pieces q, Landmarks.Spot s) {
        Rand r = new Rand(s.seed);
        Military.Sector[] k = Military.Sector.values();
        for (int i = k.length - 1; i > 0; i--) { int j = r.i(i + 1); var t = k[i]; k[i] = k[j]; k[j] = t; }
        int hurt = r.i(k.length);
        if (k[hurt] == Military.Sector.COMMAND) hurt = (hurt + 1) % k.length;
        for (int i = 0; i < k.length; i++) {
            var type = k[i]; boolean h = i == hurt; long seed = r.next();
            Direction turn = r.chance(.5) ? Direction.NORTH : Direction.SOUTH;
            q.add(COL[i % 2], ROW[i / 2], Military.SW, Military.SD, 0, turn, () -> Military.sector(type, h, seed, s.theme));
            if (!h) for (int[] b : bays(type)) { // en el bombardeado no queda nada entero
                int u = COL[i % 2], v = ROW[i / 2];
                // en un helipuerto, helicópteros; en el otro, cualquier aeronave
                boolean heli = type == Military.Sector.HELI;
                String kind = !heli ? Vehicles.ARMY : b[0] == 1 ? Vehicles.HELI : Vehicles.PLANE;
                double often = !heli ? 1 : b[0] == 1 ? 8 : 4;
                if (turn == Direction.NORTH) Bays.add(q.bays, s, kind, u + b[0], v + b[1], u + b[2], v + b[3], b[4], turn, often);
                else Bays.add(q.bays, s, kind, u + Military.SW - 1 - b[2], v + Military.SD - 1 - b[3], u + Military.SW - 1 - b[0], v + Military.SD - 1 - b[1], b[4], turn, often);
            }
        }
        // en las calles interiores, camino de la puerta
        for (int v : new int[]{22, 132}) Bays.add(q.bays, s, Vehicles.ARMY, MAIN, v, MAIN + 9, v + 20, 12);
        Bays.add(q.bays, s, Vehicles.ARMY, 25, CROSS[0], 45, CROSS[0] + 7, 12);
        Bays.add(q.bays, s, Vehicles.ARMY, 130, CROSS[1], 150, CROSS[1] + 7, 12);
        Bays.add(q.bays, s, Vehicles.CRANE, 32, CROSS[1], 54, CROSS[1] + 7, 24, Direction.EAST, 8);
        long g = r.next();
        q.add(GATE, 1, Military.GATE_W, Military.GATE_D, 0, Direction.NORTH, () -> Military.gate(g, s.theme));
        for (int[] t : TOWERS) { long seed = r.next(); q.add(t[0], t[1], Military.TOWER, Military.TOWER, 0, Direction.NORTH, () -> Military.tower(seed, s.theme)); }
    }

    /** Plazas de un sector mirando al norte: esquinas x, z y alto libre. Naves del taller, helipuertos y explanadas. */
    private static int[][] bays(Military.Sector k) {
        return switch (k) {
            case MOTOR -> new int[][]{{5, 8, 20, 25, 10}, {21, 8, 36, 25, 10}, {43, 0, 51, 24, 12}};
            case HELI -> new int[][]{{1, 9, 24, 34, 12}, {26, 13, 48, 35, 12}};
            case COMMAND -> new int[][]{{25, 20, 44, 37, 12}};
            case ARMORY -> new int[][]{{30, 20, 47, 37, 12}};
            case RANGE -> new int[][]{{10, 9, 27, 26, 12}};
            default -> new int[0][];
        };
    }

    static java.util.List<Bays.Bay> bays(Landmarks.Spot s) { return Pieces.of(s, q -> plan(q, s)).bays; }

    private static boolean wall(Landmarks.Spot s, int u, int v) {
        int e = Math.min(Math.min(u, v), Math.min(s.W - 1 - u, s.D - 1 - v));
        return (e == WALL || e == WALL + 1) && !(v < 20 && u >= GATE + 14 && u < GATE + 26);
    }

    /** 0 = nada, 1 = calzada, 2 = raya. */
    private static int road(Landmarks.Spot s, int u, int v) {
        int e = Math.min(Math.min(u, v), Math.min(s.W - 1 - u, s.D - 1 - v)), a = u - MAIN;
        if (a >= 0 && a < 10 && v < s.D - RING) return (a == 4 || a == 5) && v % 6 < 3 ? 2 : 1;
        for (int c : CROSS) if (v >= c && v < c + 8 && u >= RING && u < s.W - RING) return (v == c + 3 || v == c + 4) && u % 6 < 3 ? 2 : 1;
        return e >= RING && e < RING + 6 ? 1 : 0;
    }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        B.Mix asphalt = B.mix(Military.ASPHALT), torn = B.mix("gravel*3,coarse_dirt*3,gray_concrete_powder,cobbled_deepslate"), wall = B.mix(Military.WALL), worn = B.mix("coarse_dirt*3,gravel*2,dirt_path");
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int[] a = s.local(x, z);
            int u = a[0], v = a[1];
            if (u < 0 || v < 0 || u >= s.W || v >= s.D) continue;
            double n = Noise.fbm(s.seed, x * .07, z * .07), k = Rand.at(s.seed, x, z);
            int road = road(s, u, v);
            if (road > 0) w.set(x, s.g, z, road == 2 && k < .8 ? B.s("yellow_concrete") : (n > .68 ? torn : asphalt).at(s.seed, x, 0, z));
            else if (n > .62) w.set(x, s.g, z, worn.at(s.seed, x, 0, z));
            if (!wall(s, u, v)) {
                // farolas a los lados de la calle principal
                if ((u == MAIN - 2 || u == MAIN + 11) && v > 20 && v < 160 && v % 22 == 4) { for (int h = 1; h < 6; h++) w.set(x, s.g + h, z, B.s("polished_deepslate_wall")); w.set(x, s.g + 6, z, B.s("createdeco:yellow_iron_lamp[facing=up,lit=" + (k < .5) + "]|lantern")); }
                continue;
            }
            // muro de paneles con concertina; algún panel volado
            double hole = Noise.n2(s.seed ^ 91, (u + v) / 9., (u - v) / 9.);
            int h = hole > .93 ? 1 + (int) (k * 2) : hole > .88 ? 3 : 6;
            for (int y = -2; y <= h; y++) w.set(x, s.g + y, z, wall.at(s.seed, x, y, z));
            if (h < 6) continue;
            BlockState b = B.s("iron_bars");
            for (Direction d : Direction.Plane.HORIZONTAL) { int[] o = s.local(x + d.getStepX(), z + d.getStepZ()); if (wall(s, o[0], o[1])) b = B.set(b, d.getName(), "true"); }
            if (k < .93) w.set(x, s.g + 7, z, b);
        }
        Pieces.of(s, q -> plan(q, s)).draw(w);
    }

    private MilitaryGen() {}
}
