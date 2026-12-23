package com.fallencities.build;

import static com.fallencities.build.Nuclear.*;

import com.fallencities.FCConfig;
import com.fallencities.build.Nuclear.Kind;
import com.fallencities.build.Nuclear.Part;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Central nuclear gigante: seis torres de unos cien bloques, cuatro reactores (uno reventado) y una sala de turbinas de 254.
 * Usa las piezas de {@link Nuclear}; el patio va en losetas para que ningún volumen sea enorme.
 */
public final class NuclearGiant {
    private NuclearGiant() {}

    public static final int S = 368, GATE = 183, OUT_X = 244;
    private static final int TILE = 92, HALL_X = 57, HALL_Z = 120, UNITS = 8, TOWER = 89;
    private static final int[] REACTORS = {16, 112, 209, 305};
    private static final int REACTOR_Z = 58;
    /** Calles del recinto: x0, z0, x1, z1. */
    private static final int[][] ROADS = {{178, 0, 189, 54}, {6, 47, 361, 54}, {6, 47, 11, 182}, {356, 47, 361, 182}, {6, 107, 361, 110}, {6, 176, 361, 182}, {48, 107, 54, 182}, {313, 107, 319, 182}, {96, 176, 101, 270}, {266, 176, 271, 270}, {96, 264, 271, 270}, {160, 182, 165, 270}, {202, 182, 207, 270}};
    /** Conductos elevados de agua entre la sala de turbinas y las torres. */
    private static final int[][] WATER = {{3, 273, 364, 274}, {93, 152, 94, 274}, {273, 152, 274, 274}};
    /** Balsas de decantación, a cielo abierto. */
    private static final int[][] PONDS = {{170, 206, 197, 224}, {170, 232, 197, 250}};

    public static List<Part> parts(Rand r) {
        List<Part> l = new ArrayList<>();
        int hurt = r.i(4);
        for (int z = 0; z < S; z += TILE) for (int x = 0; x < S; x += TILE) l.add(new Part(Kind.YARD, x, z, TILE, TILE, hurt));
        l.add(new Part(Kind.GATE, 160, 3, 48, 22, 0));
        l.add(new Part(Kind.OFFICES, 104, 10, 26, 26, 3));
        l.add(new Part(Kind.OFFICES, 132, 10, 26, 26, r.i(2)));
        l.add(new Part(Kind.SUBSTATION, 212, 5, 65, 34, 0));
        l.add(new Part(Kind.SUBSTATION, 284, 5, 65, 34, 0));
        for (int k = 0; k < 4; k++) l.add(new Part(Kind.REACTOR, REACTORS[k], REACTOR_Z, 47, 47, (k > 1 ? 2 : 0) + (k == hurt ? 1 : 0)));
        l.add(new Part(Kind.TURBINES, HALL_X, HALL_Z, 6 + UNITS * 31, 32, 0));
        l.add(new Part(Kind.CONTROL, 168, 152, 31, 24, 0));
        l.add(new Part(Kind.POOL, 106, 184, 26, 26, 0));
        l.add(new Part(Kind.POOL, 235, 184, 26, 26, 0));
        l.add(new Part(Kind.STACK, 140, 190, 11, 11, 0));
        l.add(new Part(Kind.STACK, 217, 190, 11, 11, 0));
        l.add(new Part(Kind.DRUMS, 104, 214, 28, 18, 0));
        l.add(new Part(Kind.DRUMS, 104, 238, 28, 18, 0));
        l.add(new Part(Kind.TANKS, 230, 214, 32, 16, 0));
        l.add(new Part(Kind.TANKS, 230, 236, 32, 16, 0));
        l.add(new Part(Kind.WORKS, 135, 212, 22, 24, 0));
        l.add(new Part(Kind.WORKS, 135, 239, 22, 22, 2));
        l.add(new Part(Kind.WORKS, 208, 212, 22, 24, 0));
        // seis torres: una siempre caída, otra mordida y alguna que ya no está
        int[][] at = {{3, 184}, {276, 184}, {3, 275}, {94, 275}, {185, 275}, {276, 275}};
        int cut = r.i(6), bite = (cut + r.i(1, 5)) % 6, gone = r.chance(.35) ? (cut + r.i(1, 5)) % 6 : -1;
        for (int k = 0; k < 6; k++) if (k != gone) l.add(new Part(Kind.TOWER, at[k][0], at[k][1], TOWER, TOWER, k == cut ? 2 : k == bite ? 1 : 0));
        return l;
    }

    /** Como {@link Nuclear#zone}, con un radio más: donde la radiación ya mata, junto al reactor reventado. */
    public static double[] zone(Part p) {
        double x = p.x() + p.w() / 2., z = p.z() + p.d() / 2.;
        return switch (p.kind()) {
            case REACTOR -> (p.state() & 1) == 1 ? new double[]{x, 0, z, 120, 74, 30} : new double[]{x, 0, z, 46, 26, 0};
            case POOL -> new double[]{x, -4, z, 24, 13, 0};
            case DRUMS -> new double[]{x, 0, z, 18, 7, 0};
            default -> null;
        };
    }

    public static Vox make(Part p, long seed, long plant, Theme th) {
        Rand r = new Rand(seed);
        double hurt = FCConfig.RUIN.get(), green = FCConfig.GREEN.get();
        Vox v = switch (p.kind()) {
            case OFFICES -> Buildings.make("office", p.w(), p.d(), 5 + p.state(), seed, .45, th);
            case WORKS -> Buildings.make(p.state() == 0 ? "warehouse" : "containers", p.w(), p.d(), 1, seed, .45, th);
            case YARD -> finish(yard(p, plant, th), p, r, green, th);
            case GATE -> finish(gate(r), p, r, green, th);
            case TOWER -> finish(tower(r, p.state(), p.w(), r.i(94, 116)), p, r, green, th);
            case REACTOR -> finish(reactor(r, (p.state() & 1) == 1, (p.state() & 2) == 2, 34), p, r, green, th);
            case TURBINES -> finish(turbines(r, hurt, UNITS), p, r, green, th);
            default -> Nuclear.make(p, seed, th);
        };
        return v;
    }

    /* ---------- control de acceso ---------- */

    /** Marquesina sobre la calle, dos cuerpos de guardia con arcos de detección y dos torres de vigilancia. */
    private static Vox gate(Rand r) {
        int w = 48, d = 22, g = 1;
        Vox v = open(w, 22, d, g);
        long s = r.next();
        Rooms m = new Rooms(v, r);
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix("smooth_stone*3,polished_andesite*2,light_gray_concrete"), s);
        v.fill(18, g, 0, 29, g, d - 1, B.mix("gray_concrete*10,gray_concrete_powder*3,cyan_terracotta*2"), s);
        for (int z = 0; z < d; z += 4) v.fill(23, g, z, 24, g, z + 1, "yellow_concrete");
        // marquesina
        for (int x : new int[]{16, 31}) for (int z : new int[]{3, 10, 17}) v.fill(x, g + 1, z, x, g + 7, z, B.mix(CONC), s);
        v.fill(15, g + 8, 2, 32, g + 8, 18, B.mix("light_gray_concrete*5,smooth_stone"), s);
        for (int x = 15; x <= 32; x++) { v.set(x, g + 9, 2, (x & 1) == 0 ? "yellow_concrete" : "black_concrete"); v.set(x, g + 9, 18, "light_gray_concrete"); }
        for (int x : new int[]{20, 27}) for (int z : new int[]{6, 14}) v.set(x, g + 7, z, "createdeco:yellow_industrial_iron_lamp[facing=down,lit=" + r.chance(.4) + "]|lantern[hanging=true]");
        for (int x : new int[]{16, 31}) { decal(v, x, g + 3, 2, "radioactive", N); decal(v, x, g + 5, 2, "skull", N); decal(v, x, g + 4, 2, "no_entry", N); }
        // isleta y barreras: una bajada y otra partida
        v.fill(23, g + 1, 8, 24, g + 1, 12, "polished_andesite_slab");
        v.set(22, g + 1, 10, "polished_andesite"); v.set(22, g + 2, 10, "yellow_concrete");
        for (int x = 18; x < 22; x++) v.set(x, g + 2, 10, (x & 1) == 0 ? "red_concrete" : "white_concrete");
        v.set(25, g + 1, 12, "yellow_concrete"); v.set(26, g + 1, 13, "red_concrete"); v.set(27, g + 1, 13, "white_concrete");
        // cuerpos de guardia: se entra por delante, se pasa por el arco y se sale al recinto
        for (int side = 0; side < 2; side++) {
            int x0 = side == 0 ? 3 : 33, x1 = x0 + 11, z0 = 4, z1 = 16, c = x0 + 6;
            v.walls(x0, g + 1, z0, x1, g + 5, z1, B.mix(CONC), s);
            v.fill(x0, g + 6, z0, x1, g + 6, z1, B.mix("smooth_stone*3,polished_andesite"), s);
            v.fill(x0 + 1, g, z0 + 1, x1 - 1, g, z1 - 1, B.mix("white_concrete*4,light_gray_concrete*3"), s);
            for (int z : new int[]{z0, z1}) { v.fill(c - 1, g + 1, z, c, g + 3, z, B.AIR); for (int x : new int[]{x0 + 2, x1 - 2}) v.fill(x, g + 2, z, x, g + 3, z, r.chance(.5) ? "air" : "glass_pane"); }
            for (int z = z0 + 3; z < z1 - 1; z += 3) for (int x : new int[]{x0, x1}) v.fill(x, g + 2, z, x, g + 3, z, r.chance(.4) ? "air" : "glass_pane");
            for (int z : new int[]{8, 12}) { v.fill(c - 2, g + 1, z, c - 2, g + 3, z, "yellow_concrete"); v.fill(c + 1, g + 1, z, c + 1, g + 3, z, "yellow_concrete"); v.fill(c - 2, g + 4, z, c + 1, g + 4, z, "black_concrete"); v.set(c - 1, g + 5, z, "verdant_froglight"); }
            m.furnish("office", x0 + 1, z0 + 1, c - 3, z1 - 1, g + 1, 5);
            v.fill(x1 - 1, g + 1, 9, x1 - 1, g + 1, 11, "smooth_quartz"); m.chair(x1 - 2, g + 1, 10, E);
            m.loot(x1 - 1, g + 1, z0 + 1, "military"); m.loot(x1 - 1, g + 1, z1 - 1, side == 0 ? "medicine" : "nuclear");
            m.spawner(x1 - 2, g + 1, 13, side == 0 ? Mobs.Kind.WALKERS : Mobs.Kind.INFECTED_LAB);
            decal(v, c - 2, g + 3, z0 - 1, "radioactive", N); decal(v, c + 1, g + 3, z0 - 1, "warning", N);
            // torre de vigilancia
            int t = side == 0 ? 1 : w - 6, top = g + 13;
            for (int x : new int[]{t, t + 4}) for (int z : new int[]{17, 21}) v.fill(x, g + 1, z, x, top - 1, z, "create:industrial_iron_block|iron_block");
            for (int y = g + 4; y < top; y += 4) { v.fill(t, y, 17, t + 4, y, 17, girder(true)); v.fill(t, y, 21, t + 4, y, 21, girder(true)); }
            v.fill(t + 2, g + 1, 20, t + 2, top, 20, "create:andesite_ladder[facing=north]|ladder[facing=north]");
            v.fill(t + 2, g + 1, 21, t + 2, top - 1, 21, "create:industrial_iron_block|iron_block");
            v.fill(t, top, 17, t + 4, top, 21, CATWALK); v.fill(t + 2, top, 20, t + 2, top, 20, "create:andesite_ladder[facing=north]|ladder[facing=north]");
            for (int k = 0; k < 5; k++) { rail(v, t + k, top + 1, 17, N); if (k > 0 && k < 4) { rail(v, t, top + 1, 17 + k, W); rail(v, t + 4, top + 1, 17 + k, E); } }
            for (int x : new int[]{t, t + 4}) v.fill(x, top + 1, 21, x, top + 4, 21, "polished_deepslate_wall");
            v.fill(t, top + 5, 17, t + 4, top + 5, 21, B.mix(STEEL + "*4,waxed_weathered_copper"), s);
            for (int x : new int[]{t, t + 4}) v.fill(x, top + 1, 17, x, top + 4, 17, "polished_deepslate_wall");
            m.loot(t + 1, top + 1, 18, "military");
        }
        for (int k = 0; k < 7; k++) { v.set(18 + (k * 5) % 12, g + 1, 19 + (k & 1), "createdeco:industrial_iron_bars|iron_bars"); }
        Finish.blast(v, r, r.pick(18, 30), g + 9, r.i(5, 15), 3.6); Finish.settle(v, r, .4);
        return v;
    }

    /* ---------- patio ---------- */

    private static boolean in(int[][] l, int x, int z, int m) { for (int[] a : l) if (x >= a[0] - m && x <= a[2] + m && z >= a[1] - m && z <= a[3] + m) return true; return false; }

    /** Una loseta del recinto. Todo sale de la posición, no del orden, para que las juntas casen. */
    private static Vox yard(Part p, long s, Theme th) {
        int g = 3, ox = p.x(), oz = p.z(), e = S - 1, hurt = p.state();
        double bx = REACTORS[hurt] + 23.5, bz = REACTOR_Z + 23.5;
        Vox v = new Vox(TILE, 21, TILE, g);
        v.fill(0, g + 1, 0, TILE - 1, 20, TILE - 1, B.AIR);
        B.Mix asphalt = B.mix("gray_concrete*10,gray_concrete_powder*3,cyan_terracotta*2"), torn = B.mix("gravel*3,coarse_dirt*3,gray_concrete_powder,cobbled_deepslate"), slab = B.mix(CONC), wild = B.mix(th == Theme.DRY ? "coarse_dirt*3,sand*3,gravel" : "grass_block*8,coarse_dirt*2,moss_block"),
                graphite = B.mix(GRAPHITE), ash = B.mix("coarse_dirt*2,cobbled_deepslate,tuff,gravel"), rim = B.mix("smooth_stone*3,light_gray_concrete*2");
        for (int a = 0; a < TILE; a++) for (int b = 0; b < TILE; b++) {
            int x = a + ox, z = b + oz;
            double n = Noise.fbm(s, x * .07, z * .07), k = Rand.at(s, x, z);
            boolean road = in(ROADS, x, z, 0), lot = x >= 14 && x <= 100 && z >= 6 && z <= 42, pave = road || lot;
            v.set(a, g - 1, b, "dirt");
            v.set(a, g, b, pave ? n > .66 && k < (n - .6) * 4 ? torn.at(s, x, 0, z) : asphalt.at(s, x, 0, z) : n > .5 ? wild.at(s, x, 0, z) : z > 54 && z < 272 && k > (n - .3) * 3 ? slab.at(s, x, 0, z) : wild.at(s, x, 0, z));
            if (lot && x % 4 == 0 && (z < 13 || z > 19 && z < 27 || z > 34) && z != 6 && k < .85) v.set(a, g, b, "white_concrete");
            if ((x == 183 || x == 184) && z < 47 && z % 5 < 3 || (z == 50 || z == 179) && x % 6 < 3 && x > 14 && x < 354) if (k < .8) v.set(a, g, b, "yellow_concrete");
            if (in(PONDS, x, z, 1)) {
                boolean wet = in(PONDS, x, z, 0);
                v.set(a, 0, b, "polished_deepslate");
                for (int y = 1; y <= g; y++) v.set(a, y, b, wet ? y == 1 ? B.s(k < .06 ? "verdant_froglight" : k < .5 ? "mud" : "clay") : B.s("water") : rim.at(s, x, y, z));
                if (!wet && (x + z) % 9 > 1) v.set(a, g + 1, b, "createdeco:industrial_iron_bars|iron_bars");
            }
            // grafito y ceniza del reactor reventado, por media central
            double d = Math.hypot(x - bx, z - bz);
            if (in(PONDS, x, z, 1)) continue;
            if (d < 95 && k < .15 * (1 - d / 95)) { v.set(a, g + 1, b, graphite.at(s, x, 1, z)); if (k < .012) v.set(a, g, b, "magma_block"); }
            else if (d < 80 && n > .42 && k > .3 + d / 160) v.set(a, g, b, ash.at(s, x, 2, z));
        }
        fence(v, ox, oz, g, e, s);
        // vapor: de cada reactor al colector y de ahí a cada turbina; y=14 sobre el suelo, por encima de todo lo que rueda
        int y = g + 14;
        for (int k = 0; k < 4; k++) { int x = (k < 2 ? REACTORS[k] + 47 : REACTORS[k] - 2) - ox; pipe(v, x, y, REACTOR_Z + 14 - oz, x + 1, y, 113 - oz, s); }
        int c0 = REACTORS[0] + 47, c1 = REACTORS[3] - 1;
        pipe(v, c0 - ox, y, 112 - oz, c1 - ox, y + 1, 113 - oz, s);
        for (int k = 0; k < UNITS; k++) pipe(v, HALL_X + 7 + k * 31 - ox, y, 114 - oz, HALL_X + 8 + k * 31 - ox, y, HALL_Z - 1 - oz, s);
        for (int x = c0; x <= c1; x += 12) for (int z : new int[]{111, 114}) { v.fill(x - ox, g + 1, z - oz, x - ox, y + 1, z - oz, girder(false)); v.fill(x - ox, y - 1, 111 - oz, x - ox, y - 1, 114 - oz, girder(false)); }
        // agua de refrigeración, sobre pórticos de cinco de alto
        for (int[] q : WATER) {
            pipe(v, q[0] - ox, g + 6, q[1] - oz, q[2] - ox, g + 7, q[3] - oz, s);
            boolean ew = q[2] - q[0] > 9;
            for (int u = ew ? q[0] : q[1]; u <= (ew ? q[2] : q[3]); u += 10) {
                int x = ew ? u : q[0], z = ew ? q[1] : u;
                if (in(ROADS, x, z, 0)) continue;
                v.fill(x - ox, g + 1, z - oz, x + (ew ? 0 : 1) - ox, g + 5, z + (ew ? 1 : 0) - oz, B.mix(CONC), s);
            }
        }
        // vehículos, farolas, árboles, bidones y botín
        for (int row : new int[]{7, 20, 36}) for (int x = 17; x < 98; x += 4) { Rand q = new Rand(Rand.hash(s, x, row)); if (q.chance(.3)) Wrecks.park(v, q, Wrecks.anyCar(q), x - ox, row - oz, q.chance(.5) ? N : S_); }
        int[][] trucks = {{180, 30, 1}, {186, 38, 0}, {120, 49, 2}, {230, 51, 1}, {300, 48, 2}, {8, 90, 1}, {358, 130, 0}, {110, 178, 2}, {240, 178, 1}, {98, 220, 0}, {268, 200, 2}, {50, 140, 1}};
        for (int[] t : trucks) { Rand q = new Rand(Rand.hash(s, t[0], t[1])); boolean ew = t[1] > 46 && t[1] < 54 || t[1] == 178; if (q.chance(.75)) Wrecks.park(v, q, Wrecks.truck(q, t[2]), t[0] - ox, t[1] - oz, ew ? E : N); }
        for (int x = 14; x < e; x += 34) for (int z : new int[]{45, 56, 105, 183}) {
            if (in(ROADS, x, z, 0) || !v.empty(x - ox, g + 1, z - oz)) continue;
            v.fill(x - ox, g + 1, z - oz, x - ox, g + 8, z - oz, "polished_deepslate_wall"); v.set(x - ox, g + 9, z - oz, "createdeco:yellow_industrial_iron_lamp[facing=up,lit=false]|lantern");
        }
        Rand r = new Rand(Rand.hash(s, ox, oz));
        if (th != Theme.DRY) for (int k = 0; k < 26; k++) { int a = r.i(4, TILE - 5), b = r.i(4, TILE - 5); BlockState f = v.get(a, g, b); if (f != null && f.is(Blocks.GRASS_BLOCK) && v.empty(a, g + 1, b) && Math.hypot(a + ox - bx, b + oz - bz) > 60) tree(v, r, a, g, b, th); }
        Rooms m = new Rooms(v, r);
        int[][] nests = {{70, 45}, {150, 45}, {270, 45}, {330, 45}, {90, 100}, {180, 90}, {280, 100}, {30, 120}, {340, 150}, {120, 165}, {230, 165}, {150, 262}, {220, 262}, {186, 228}};
        for (int[] q : nests) if (q[0] / TILE == ox / TILE && q[1] / TILE == oz / TILE) {
            int a = q[0] - ox, b = q[1] - oz;
            m.spawner(a, g + 1, b, r.chance(.3) ? Mobs.Kind.SPECIAL : r.chance(.3) ? Mobs.Kind.INFECTED_LAB : Mobs.Kind.WALKERS);
            if (r.chance(.6)) m.loot(a + 1, g + 1, b, r.pick("nuclear", "industrial", "military", "medicine", "camp"));
            for (int k = 0; k < 4; k++) { int c = a + r.i(-3, 3), d = b + r.i(-3, 3); if (v.empty(c, g + 1, d) && v.solid(c, g, d)) v.set(c, g + 1, d, r.pick("yellow_concrete", "yellow_concrete", "waxed_exposed_copper")); }
        }
        return v;
    }

    private static void fence(Vox v, int ox, int oz, int g, int e, long s) {
        for (int k = 0; k <= e; k++) for (int side = 0; side < 4; side++) {
            int x = side < 2 ? k : side == 2 ? 0 : e, z = side == 0 ? 0 : side == 1 ? e : k;
            if (side == 0 && k >= 177 && k <= 190 || !v.in(x - ox, g, z - oz)) continue;
            double n = Noise.n2(s + side, k / 7., 0);
            if (k % 11 == 0 || k == e) v.fill(x - ox, g + 1, z - oz, x - ox, g + 6, z - oz, B.mix(CONC), s);
            else if (n < .8) { v.fill(x - ox, g + 1, z - oz, x - ox, g + (n > .68 ? 2 : 5), z - oz, "createdeco:industrial_iron_mesh_fence|iron_bars"); if (n < .6) v.set(x - ox, g + 6, z - oz, "iron_bars"); }
        }
        String[] sign = {"radioactive", "warning", "no_entry", "skull"};
        for (int k = 11; k < e; k += 22) { // miran hacia dentro: fuera del recinto no se escribe
            String t = sign[(int) (Rand.at(s, k, 7) * 4)];
            decal(v, k - ox, g + 3, 1 - oz, t, S_); decal(v, k - ox, g + 3, e - 1 - oz, "radioactive", N); decal(v, 1 - ox, g + 3, k - oz, "radioactive", E); decal(v, e - 1 - ox, g + 3, k - oz, t, W);
        }
    }
}
