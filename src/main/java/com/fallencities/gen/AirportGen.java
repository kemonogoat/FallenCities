package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.Vehicles;
import com.fallencities.build.Airport;
import com.fallencities.build.B;
import com.fallencities.build.Theme;
import com.fallencities.build.Yard;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.world.level.block.Blocks;

/** Aeropuerto gigante: pista, plataforma y valla por fórmula; los edificios los pone build/Airport. */
final class AirportGen {
    private static final B.Mix TAR = B.mix("gray_concrete*9,gray_concrete_powder,cyan_terracotta*2,polished_blackstone"), ROAD = B.mix("gray_concrete*6,gray_concrete_powder*2,light_gray_terracotta"),
            SLAB = B.mix("light_gray_concrete*12,light_gray_concrete_powder*2,andesite"), WALK = B.mix("smooth_stone*4,stone,andesite"), BREAK = B.mix("grass_block*3,coarse_dirt*2,gravel"), HOLE = B.mix("coarse_dirt*3,gravel*2,cobbled_deepslate,blackstone"),
            DRYHOLE = B.mix("coarse_dirt*4,gravel*2"), WEED = B.mix("short_grass*9,tall_grass[half=lower],fern*2,dandelion,poppy,oxeye_daisy");

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        if (s.dist(w.x0 + 8, w.z0 + 8) > 12) return;
        double ruin = FCConfig.RUIN.get(), green = FCConfig.GREEN.get() * s.theme.green;
        B.Mix crack = s.theme == Theme.DRY ? DRYHOLE : BREAK;
        for (int x = w.x0; x < w.x0 + 16; x++) for (int z = w.z0; z < w.z0 + 16; z++) {
            int[] q = s.local(x, z);
            int u = q[0], v = q[1];
            if (u < 0 || v < 0 || u >= Airport.W || v >= Airport.D) continue;
            Airport.Floor f = Airport.floor(u, v);
            boolean fence = u == 1 || v == 1 || u == Airport.W - 2 || v == Airport.D - 2;
            if (f == Airport.Floor.GRASS) {
                if (fence) fence(w, s, x, z, u, v);
                else if (w.get(x, s.g, z).is(Blocks.GRASS_BLOCK) && Rand.at(s.seed, u, 3, v) < .3 * green * Noise.n2(s.seed ^ 4, u * .06, v * .06) * 2) weed(w, s, x, z);
                continue;
            }
            // losas de hormigón cada 10, grietas que siguen el ruido y algún cráter
            double n = Math.abs(Noise.fbm(s.seed ^ 11, u * .035, v * .035) - .5), pit = pit(s.seed, u, v);
            boolean broken = n < .009 * ruin + .003 || Rand.at(s.seed, u, 7, v) < .012 * ruin;
            w.set(x, s.g - 1, z, "stone");
            if (pit < 1 && ruin > 0 && f != Airport.Floor.WALK) {
                int deep = (int) Math.round((1 - pit) * 3);
                for (int k = 0; k < deep; k++) w.set(x, s.g - k, z, B.AIR);
                w.set(x, s.g - deep, z, HOLE.at(s.seed, x, 1, z));
                continue;
            }
            if (broken) { w.set(x, s.g, z, crack.at(s.seed, x, 2, z)); if (w.get(x, s.g, z).is(Blocks.GRASS_BLOCK) && Rand.at(s.seed, x, 8, z) < .5 * green) weed(w, s, x, z); continue; }
            boolean worn = Rand.at(s.seed, u, 9, v) < .16, joint = (u % 10 == 0 || v % 10 == 0) && Rand.at(s.seed, u, 6, v) < .8;
            w.set(x, s.g, z, switch (f) {
                case RUNWAY_LINE -> worn ? TAR.at(s.seed, x, 0, z) : B.s("white_concrete");
                case RUNWAY -> Math.abs(v - Airport.AXIS) < 20 && Noise.n2(s.seed ^ 21, u * .02, v * .5) > .66 ? B.s("black_concrete") : TAR.at(s.seed, x, 0, z); // huella de los neumáticos
                case APRON_LINE -> worn ? SLAB.at(s.seed, x, 0, z) : B.s("yellow_concrete");
                case APRON -> joint ? B.s("gray_concrete") : SLAB.at(s.seed, x, 0, z);
                case ROAD_LINE -> worn ? ROAD.at(s.seed, x, 0, z) : B.s("yellow_concrete");
                case ROAD -> ROAD.at(s.seed, x, 0, z);
                default -> WALK.at(s.seed, x, 0, z);
            });
            if ((v == Airport.SIDE0 || v == Airport.SIDE1) && u % 16 == 6 && Rand.at(s.seed, u, 5, v) < .8) { w.set(x, s.g + 1, z, "andesite_wall"); w.set(x, s.g + 2, z, Rand.at(s.seed, u, 4, v) < .15 ? "sea_lantern" : "redstone_lamp"); }
            if (fence && f == Airport.Floor.WALK) for (int k = 1; k <= 4; k++) w.set(x, s.g + k, z, k == 4 ? "redstone_lamp" : "stone_bricks");
        }
        for (Yard.Part a : Yard.airport(s)) if (a.x0 < w.x0 + 16 && a.x1 >= w.x0 && a.z0 < w.z0 + 16 && a.z1 >= w.z0) LandmarkGen.blit(w, a.vox(), a.x0, s.g, a.z0);
        Bays.draw(w, s, bays(s));
    }

    /** Blindados en la explanada militar y la cuarentena; aviones en las plataformas, los hangares pequeños y el puesto sin avión; coches en los aparcamientos; helicópteros en los dos helipuertos. */
    static java.util.List<Bays.Bay> bays(Landmarks.Spot s) {
        java.util.List<Bays.Bay> l = new java.util.ArrayList<>();
        int m = Airport.MID;
        var SO = net.minecraft.core.Direction.SOUTH;
        for (int k = 0; k < Airport.BAY_N; k++) { int[] b = Airport.bay(k); Bays.add(l, s, Vehicles.ARMY, b[0], b[1], b[0] + Airport.BAY_W - 1, b[1] + Airport.BAY_D - 1, 14); }
        for (int u : new int[]{m + 10, m + 45, 640, 672}) Bays.add(l, s, Vehicles.PLANE, u, 137, u + 26, 162, 12, SO, 3);
        Bays.add(l, s, Vehicles.PLANE, 758, 104, 788, 134, 12, SO, 3);
        // el avión grande, en su plataforma y mirando a la pista; si falta, otra plaza corriente
        int x = Airport.STAND, y = Airport.STAND_V;
        if (!Bays.add(l, s, Vehicles.PLANE, x - 17, y, x + 17, 147, 20, SO, 12, true, s.g + 1)) Bays.add(l, s, Vehicles.PLANE, 796, 104, 826, 134, 12, SO, 3);
        for (int[] c : Airport.PADS) Bays.add(l, s, Vehicles.HELI, c[0] - 12, c[1] - 10, c[0] + 12, c[1] + 10, 12, net.minecraft.core.Direction.EAST, 8);
        Bays.add(l, s, Vehicles.PLANE, m + 88, 143, m + 114, 168, 12, SO, 3);
        Bays.add(l, s, Vehicles.PLANE, 720, 98, 748, 130, 7, SO, 3);
        Bays.add(l, s, Vehicles.PLANE, m + 84, 104, m + 112, 136, 7, SO, 3); // el hangar pequeño entero, por debajo de las cerchas
        int gate = m + 130 + 56 * Airport.vacant(s.seed);
        Bays.add(l, s, Vehicles.PLANE, gate + 11, 108, gate + 37, 134, 12, net.minecraft.core.Direction.NORTH, 3);
        Bays.add(l, s, Vehicles.ARMY, m + 308, 20, m + 332, 33, 12);
        for (int u : new int[]{m + 120, m + 222, 640}) for (int k : new int[]{16, 40}) Bays.add(l, s, Vehicles.STREET, u + k, 16, u + k + 19, 25, 7);
        return l;
    }

    private static void weed(W w, Landmarks.Spot s, int x, int z) {
        if (s.theme == Theme.DRY) { if (Rand.at(s.seed, x, 12, z) < .3) return; }
        var b = WEED.at(s.seed, x, 1, z);
        w.set(x, s.g + 1, z, b);
        if (b.is(Blocks.TALL_GRASS)) w.set(x, s.g + 2, z, "tall_grass[half=upper]");
    }

    /** Distancia al borde del cráter más cercano: menos de 1, dentro. */
    private static double pit(long s, int u, int v) {
        int a = Math.floorDiv(u, 48), b = Math.floorDiv(v, 48);
        double best = 9;
        for (int i = a - 1; i <= a + 1; i++) for (int j = b - 1; j <= b + 1; j++) {
            if (Rand.at(s, i, 41, j) > .3) continue;
            double x = (i + Rand.at(s, i, 42, j)) * 48, y = (j + Rand.at(s, i, 43, j)) * 48, r = 2.5 + 3.5 * Rand.at(s, i, 44, j);
            best = Math.min(best, Math.hypot(u - x, v - y) / r + (Noise.n2(s, u * .4, v * .4) - .5) * .5);
        }
        return best;
    }

    /** Malla de tres de alto con alambre encima, postes y tramos caídos. */
    private static void fence(W w, Landmarks.Spot s, int x, int z, int u, int v) {
        if (Noise.n2(s.seed ^ 31, u * .07, v * .07) > .7) return;
        boolean post = (u + v) % 6 == 0;
        for (int k = 1; k <= 3; k++) w.set(x, s.g + k, z, post ? "andesite_wall" : "createdeco:industrial_iron_mesh_fence|iron_bars");
        if (!post && Rand.at(s.seed, u, 13, v) < .3) w.set(x, s.g + 4, z, "cobweb");
    }
}
