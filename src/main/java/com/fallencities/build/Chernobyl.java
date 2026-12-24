package com.fallencities.build;

import static com.fallencities.build.ChernobylUnits.*;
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
 * La central de Prípiat: cuatro bloques en fila con una sola sala de turbinas, el 4 reventado bajo el sarcófago y el arco, el canal de
 * refrigeración y las obras del 5 y el 6. El plano tiene el frente al norte; el patio va en losetas y cada edificio, por su cuenta.
 */
public final class Chernobyl {
    private Chernobyl() {}

    public static final int S = 352, GATE = 183, OUT_X = 248;
    private static final int TILE = 88, CH0 = 196, CH1 = 217, CHX = 10;
    /** Esquina de cada bloque: el primero es el 4, el que reventó. */
    private static final int[] UNITS = {36, 126, 200, 272};
    private static final int UNIT_Z = 58;
    /** Centro del foso del bloque 4. */
    public static final double PIT_X = 62.5, PIT_Z = 84.5;
    /** Calles del recinto: x0, z0, x1, z1. Las dos del sur cruzan el canal en puente. */
    private static final int[][] ROADS = {{178, 0, 189, 41}, {4, 41, 347, 48}, {2, 41, 8, 187}, {339, 41, 346, 187}, {2, 180, 347, 187}, {178, 180, 185, 230}, {339, 180, 346, 230}, {4, 224, 347, 230}, {4, 104, 9, 123}};
    /** Tomas de agua entre la sala de turbinas y el canal. */
    private static final int[] WATER = {122, 214, 306};
    private static final int[][] NESTS = {{70, 45}, {150, 45}, {270, 45}, {330, 45}, {118, 60}, {190, 80}, {262, 70}, {334, 100}, {150, 176}, {60, 191}, {240, 190}, {320, 191}, {60, 227}, {150, 233}, {270, 227}, {207, 250}, {112, 300}};

    public static List<Part> parts() {
        List<Part> l = new ArrayList<>();
        for (int z = 0; z < S; z += TILE) for (int x = 0; x < S; x += TILE) l.add(new Part(Kind.YARD, x, z, TILE, TILE, 0));
        l.add(new Part(Kind.ARCH, 10, 50, ChernobylSite.AW, ChernobylSite.AD, 0)); // antes que lo que cubre
        l.add(new Part(Kind.GATE, 160, 3, 48, 22, 0));
        l.add(new Part(Kind.OFFICES, 104, 9, 48, 26, 0));
        l.add(new Part(Kind.SUBSTATION, 216, 5, 65, 34, 0));
        l.add(new Part(Kind.SUBSTATION, 284, 5, 65, 34, 0));
        for (int k = 0; k < 4; k++) l.add(new Part(Kind.UNIT, UNITS[k], UNIT_Z, 54, 54, k == 0 ? 1 : 0));
        l.add(new Part(Kind.VENT, 90, 84, 36, 28, 1));
        l.add(new Part(Kind.VENT, 254, 84, 18, 28, 0));
        l.add(new Part(Kind.SPINE, 26, 112, LONG, DEEP, 0));
        l.add(new Part(Kind.HALL, 26, 134, LONG, 34, 0));
        l.add(new Part(Kind.POOL, 12, 236, 26, 26, 0));
        l.add(new Part(Kind.TANKS, 44, 236, 32, 16, 0));
        l.add(new Part(Kind.DRUMS, 80, 236, 28, 18, 0));
        l.add(new Part(Kind.WORKS, 44, 256, 26, 24, 0));
        l.add(new Part(Kind.DRUMS, 80, 260, 28, 18, 0));
        l.add(new Part(Kind.JUNK, 6, 285, 106, 62, 0));
        l.add(new Part(Kind.COOLER, 118, 245, 85, 85, 0));
        l.add(new Part(Kind.SITE, 214, 240, 130, 96, 0));
        return l;
    }

    /** Zonas contaminadas del plano: x, altura sobre el suelo, z, y radios que debilitan, envenenan y matan. */
    public static double[][] zones() {
        return new double[][]{{PIT_X, 0, PIT_Z, 120, 74, 23}, {62, -9, 82, 40, 26, 15}, {152.5, 0, PIT_Z, 46, 24, 0}, {226.5, 0, PIT_Z, 46, 22, 0}, {298.5, 0, PIT_Z, 46, 22, 0},
                {25, -4, 249, 24, 13, 0}, {94, 0, 245, 18, 7, 0}, {94, 0, 269, 18, 7, 0}, {59, 0, 316, 40, 14, 0}};
    }

    public static Vox make(Part p, long seed, long plant, Theme th) {
        Rand r = new Rand(seed);
        return switch (p.kind()) {
            case OFFICES -> offices(p, seed, th);
            case WORKS -> Buildings.make("warehouse", p.w(), p.d(), 1, seed, .45, th);
            case YARD -> done(yard(p, plant, th), r, .5, .8, th);
            case ARCH -> done(ChernobylSite.arch(r), r, 0, 0, th); // es lo único nuevo: ni manchas ni hiedra
            case GATE -> done(gate(r), r, .7, 1, th);
            case UNIT -> done(unit(r, p.state() == 1), r, p.state() == 1 ? .15 : .35, p.state() == 1 ? 0 : .7, th);
            case VENT -> done(vent(r, p.w(), p.d(), p.state() == 1), r, .4, .4, th);
            case SPINE -> done(spine(r), r, .5, .35, th);
            case HALL -> done(hall(r, p.d()), r, .5, .5, th);
            case COOLER -> done(ChernobylSite.cooler(r, p.w()), r, .2, .6, th);
            case SITE -> done(ChernobylSite.site(r), r, .2, .9, th);
            case JUNK -> done(ChernobylSite.junk(r, p.w(), p.d()), r, .5, .9, th);
            default -> Nuclear.make(p, seed, th);
        };
    }

    /** Administración: un edificio de oficinas de los de hormigón; los de fachada de cobre o de colores no pegan aquí. */
    private static Vox offices(Part p, long seed, Theme th) {
        Vox best = null; double most = -1;
        for (int k = 0; k < 5 && most < .55; k++) {
            Vox v = Buildings.make("office", p.w(), p.d(), 4, Rand.hash(seed, k, 5), .45, th);
            int all = 0, grey = 0;
            for (int y = v.g + 2; y < v.g + 14; y++) for (int x = 0; x < v.sx; x++) for (int z = 0; z < 4; z++) {
                if (!v.solid(x, y, z)) continue;
                String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(v.get(x, y, z).getBlock()).getPath(); all++;
                if (n.contains("concrete") || n.contains("stone") || n.contains("andesite") || n.contains("calcite") || n.contains("diorite") || n.contains("quartz")) grey++;
            }
            double q = all == 0 ? 0 : (double) grey / all;
            if (q > most) { most = q; best = v; }
        }
        return best;
    }

    private static Vox done(Vox v, Rand r, double worn, double green, Theme th) {
        if (worn > 0) Finish.weather(v, r, worn);
        if (green > 0) Finish.overgrow(v, r, green * FCConfig.GREEN.get(), th);
        Finish.connect(v);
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

    private static boolean road(int x, int z) { for (int[] a : ROADS) if (x >= a[0] && x <= a[2] && z >= a[1] && z <= a[3]) return true; return false; }

    private static boolean water(int x, int z) { return x > CHX && x < S - 1 - 3 && z > CH0 && z < CH1; }

    /** Muros del canal: los dos lados y los extremos. */
    private static boolean bank(int x, int z) { return x >= CHX && x <= S - 4 && z >= CH0 && z <= CH1 && !water(x, z); }

    /** ¿Lo ocupa algún edificio? Con margen m. */
    private static boolean built(int x, int z, int m) {
        for (Part p : ALL) if (p.kind() != Kind.YARD && x >= p.x() - m && x < p.x() + p.w() + m && z >= p.z() - m && z < p.z() + p.d() + m) return true;
        return false;
    }

    private static final List<Part> ALL = parts();
    /** Letras del monumento, cinco de ancho: central nuclear de Chernóbil, como lo ponía en su entrada. */
    private static final String[][] WORD = {{"#...#", "#...#", "#...#", ".####", "....#", "....#", "....#"}, {".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"}, {"####.", "....#", "....#", ".####", "....#", "....#", "####."}, {".####", "#....", "#....", "#....", "#....", "#....", ".####"}};

    /** Una loseta del recinto. Todo sale de la posición, no del orden, para que las juntas casen. */
    private static Vox yard(Part p, long s, Theme th) {
        int g = 7, ox = p.x(), oz = p.z(), e = S - 1, H = 26;
        Vox v = new Vox(TILE, H, TILE, g);
        v.fill(0, g + 1, 0, TILE - 1, H - 1, TILE - 1, B.AIR);
        B.Mix asphalt = B.mix("gray_concrete*10,gray_concrete_powder*3,cyan_terracotta*2"), torn = B.mix("gravel*3,coarse_dirt*3,gray_concrete_powder,cobbled_deepslate"), slab = B.mix(CONC), wild = B.mix(th == Theme.DRY ? "coarse_dirt*3,sand*3,gravel" : "grass_block*8,coarse_dirt*2,moss_block"),
                graphite = B.mix(GRAPHITE), ash = B.mix("coarse_dirt*2,cobbled_deepslate,tuff,gravel"), wall = B.mix("smooth_stone*3,light_gray_concrete*2,andesite");
        for (int a = 0; a < TILE; a++) for (int b = 0; b < TILE; b++) {
            int x = a + ox, z = b + oz;
            double n = Noise.fbm(s, x * .07, z * .07), k = Rand.at(s, x, z), d = Math.hypot(x - PIT_X, z - PIT_Z);
            boolean road = road(x, z), lot = x >= 12 && x <= 98 && z >= 14 && z <= 37, square = x >= 40 && x <= 104 && z >= 2 && z < 14 || x > 98 && x < 178 && z < 38, pave = road || lot;
            boolean wet = water(x, z), side = bank(x, z);
            if (wet || side) { // cajón de hormigón: el agua queda un bloque por debajo del borde y no puede salirse
                v.set(a, 0, b, "polished_deepslate");
                for (int y = 1; y <= g; y++) v.set(a, y, b, side ? wall.at(s, x, y, z) : y == 1 ? B.s(k < .4 ? "mud" : k < .7 ? "clay" : "gravel") : y < g ? B.s("water") : B.AIR);
                if (road) { v.set(a, g, b, asphalt.at(s, x, 0, z)); if (z % 7 == 0) for (int y = 1; y < g; y++) v.set(a, y, b, wall.at(s, x, y, z)); if (x == 178 || x == 185 || x == 339 || x == 346) v.set(a, g + 1, b, z % 4 == 0 ? "smooth_stone" : "createdeco:industrial_iron_bars|iron_bars"); }
                else if (side && k > .12) v.set(a, g + 1, b, "createdeco:industrial_iron_bars|iron_bars");
                else if (wet && th != Theme.DRY && n > .6 && k < .25) v.set(a, g, b, "lily_pad");
                continue;
            }
            v.set(a, g - 1, b, "dirt");
            v.set(a, g, b, pave ? n > .66 && k < (n - .6) * 4 ? torn.at(s, x, 0, z) : asphalt.at(s, x, 0, z) : square ? slab.at(s, x, 0, z) : n > .5 ? wild.at(s, x, 0, z) : z > 48 && z < 236 && k > (n - .3) * 3 ? slab.at(s, x, 0, z) : wild.at(s, x, 0, z));
            if (lot && x % 4 == 0 && (z < 20 || z > 31) && k < .85) v.set(a, g, b, "white_concrete");
            if (((x == 183 || x == 184) && z < 41 || x == 182 && z > 187 && z < 224) && z % 5 < 3 || (z == 45 || z == 183 || z == 227) && x % 6 < 3 && x > 14 && x < 336) if (k < .8) v.set(a, g, b, "yellow_concrete");
            // grafito y ceniza alrededor del bloque 4
            if (d < 95 && k < .11 * (1 - d / 95) && !built(x, z, 0)) { v.set(a, g + 1, b, graphite.at(s, x, 1, z)); if (k < .006) v.set(a, g, b, "magma_block"); }
            else if (d < 105 && n > .42 && k > .3 + d / 180) v.set(a, g, b, ash.at(s, x, 2, z));
        }
        fence(v, ox, oz, g, e, s);
        monument(v, ox, oz, g, s);
        transformers(v, ox, oz, g, s);
        // agua de refrigeración: sale por el muro sur de la nave, cruza la calle por alto y baja al canal
        for (int x : WATER) {
            pipe(v, x - ox, g + 7, 168 - oz, x + 1 - ox, g + 8, 199 - oz, s); pipe(v, x - ox, g - 2, 198 - oz, x + 1 - ox, g + 6, 199 - oz, s);
            for (int z : new int[]{178, 189}) for (int q = x - 1; q <= x + 2; q += 3) v.fill(q - ox, g + 1, z - oz, q - ox, g + 8, z - oz, B.mix(CONC), s);
            for (int z : new int[]{178, 189}) v.fill(x - 1 - ox, g + 6, z - oz, x + 2 - ox, g + 6, z - oz, B.mix(CONC), s);
        }
        // vehículos, farolas, árboles y nidos
        for (int row : new int[]{14, 32}) for (int x = 13; x < 96; x += 4) { Rand q = new Rand(Rand.hash(s, x, row)); if (q.chance(.38)) Wrecks.park(v, q, Wrecks.anyCar(q), x - ox, row - oz, q.chance(.5) ? N : S_); }
        int[][] trucks = {{180, 27, 1}, {186, 32, 0}, {120, 43, 2}, {232, 45, 1}, {300, 43, 2}, {4, 70, 2}, {341, 130, 0}, {110, 182, 2}, {250, 184, 1}, {180, 204, 2}, {60, 226, 2}, {288, 225, 0}};
        for (int[] t : trucks) { Rand q = new Rand(Rand.hash(s, t[0], t[1])); boolean ew = t[1] > 41 && t[1] < 48 || t[1] > 180 && t[1] < 187 || t[1] > 223; if (q.chance(.8)) Wrecks.park(v, q, Wrecks.truck(q, t[2]), t[0] - ox, t[1] - oz, ew ? E : N); }
        for (int x = 14; x < e; x += 34) for (int z : new int[]{39, 49, 188, 222}) {
            if (road(x, z) || built(x, z, 0) || !v.empty(x - ox, g + 1, z - oz)) continue;
            v.fill(x - ox, g + 1, z - oz, x - ox, g + 8, z - oz, "polished_deepslate_wall"); v.set(x - ox, g + 9, z - oz, "createdeco:yellow_industrial_iron_lamp[facing=up,lit=false]|lantern");
        }
        Rand r = new Rand(Rand.hash(s, ox, oz));
        for (int k = 0; k < 60; k++) { // cerca del reactor los árboles murieron en pie; lejos han vuelto a crecer
            int a = r.i(4, TILE - 5), b = r.i(4, TILE - 5), x = a + ox, z = b + oz;
            BlockState f = v.solid(a, g, b) ? v.get(a, g, b) : null;
            double d = Math.hypot(x - PIT_X, z - PIT_Z);
            if (f == null || road(x, z) || built(x, z, 3) || !v.empty(a, g + 1, b)) continue;
            if (d < 165) { if (z > 187 || z < 40 && x < 100) dead(v, r, a, g, b); }
            else if (th != Theme.DRY && f.is(Blocks.GRASS_BLOCK)) tree(v, r, a, g, b, th);
        }
        Rooms m = new Rooms(v, r);
        for (int[] q : NESTS) if (q[0] / TILE == ox / TILE && q[1] / TILE == oz / TILE) {
            int a = q[0] - ox, b = q[1] - oz;
            m.spawner(a, g + 1, b, r.chance(.3) ? Mobs.Kind.SPECIAL : r.chance(.3) ? Mobs.Kind.INFECTED_LAB : Mobs.Kind.WALKERS);
            if (r.chance(.6)) m.loot(a + 1, g + 1, b, r.pick("nuclear", "industrial", "military", "medicine", "camp"));
            for (int k = 0; k < 4; k++) { int c = a + r.i(-3, 3), d = b + r.i(-3, 3); if (v.empty(c, g + 1, d) && v.solid(c, g, d)) v.set(c, g + 1, d, r.pick("yellow_concrete", "yellow_concrete", "waxed_exposed_copper")); }
        }
        return v;
    }

    /** Pino quemado por la radiación: tronco pelado y cuatro ramas. */
    private static void dead(Vox v, Rand r, int x, int g, int z) {
        int h = r.i(4, 8);
        v.fill(x, g + 1, z, x, g + h, z, r.chance(.5) ? "spruce_log" : "stripped_spruce_wood");
        for (int k = 0; k < 4; k++) { var d = r.pick(N, S_, E, W); int y = g + r.i(3, h); if (v.empty(x + d.getStepX(), y, z + d.getStepZ())) v.set(x + d.getStepX(), y, z + d.getStepZ(), r.chance(.4) ? B.s("spruce_fence") : B.set(B.s("spruce_log"), "axis", d.getStepX() != 0 ? "x" : "z")); }
        v.set(x, g, z, "podzol");
    }

    /** El rótulo de la entrada, en letras cirílicas de siete de alto sobre un zócalo, y la placa a los que apagaron el incendio. */
    private static void monument(Vox v, int ox, int oz, int g, long s) {
        int z = 4 - oz, right = 71;
        for (int x = 46; x <= 73; x++) for (int q = -1; q <= 1; q++) v.set(x - ox, g + 1, z + q, q == 0 ? B.mix("smooth_stone*3,polished_andesite").at(s, x, 1, q) : B.s("smooth_stone_slab"));
        for (int x = 46; x <= 73; x++) v.set(x - ox, g + 2, z, "polished_andesite");
        for (int c = 0; c < 4; c++) for (int q = 0; q < 7; q++) for (int k = 0; k < 5; k++) if (WORD[c][q].charAt(k) == '#') v.set(right - c * 7 - k - ox, g + 9 - q, z, "red_concrete"); // se lee desde el norte
        // quien mira el arco: pedestal con dos manos que sostienen la chimenea
        int x = 86 - ox, b = 8 - oz;
        v.fill(x - 2, g + 1, b - 2, x + 2, g + 1, b + 2, "polished_andesite"); v.fill(x - 1, g + 2, b - 1, x + 1, g + 3, b + 1, "polished_deepslate"); v.fill(x, g + 4, b, x, g + 5, b, "light_gray_concrete");
        for (int q = 0; q < 4; q++) v.set(x, g + 6 + q, b, (q & 1) == 0 ? "red_concrete" : "white_concrete");
        for (int q = -1; q <= 1; q += 2) { v.fill(x + q, g + 4, b, x + q, g + 6, b, "polished_andesite"); v.set(x + q, g + 4, b, "smooth_stone"); }
    }

    /** Transformadores al sur de la sala de turbinas, uno por grupo, entre muros cortafuegos. */
    private static void transformers(Vox v, int ox, int oz, int g, long s) {
        for (int n = 2; n < 8; n++) {
            int x = 41 + n * 37 - ox, z = 170 - oz;
            for (int q : WATER) if (Math.abs(q - (x + ox + 3)) < 9) x += q > x + ox + 3 ? -6 : 6;
            v.fill(x - 1, g, z, x + 8, g, z + 6, B.mix(CONC), s);
            v.fill(x + 1, g + 1, z + 1, x + 6, g + 4, z + 4, B.mix("create:weathered_iron_block|gray_concrete*4,gray_concrete"), s);
            for (int q = x + 1; q <= x + 6; q += 2) { v.fill(q, g + 1, z + 5, q, g + 3, z + 5, BARS); v.set(q, g + 5, z + 2, "waxed_copper_block"); v.set(q, g + 6, z + 2, "quartz_pillar"); v.set(q, g + 7, z + 2, "lightning_rod"); }
            v.fill(x + 9, g + 1, z, x + 9, g + 6, z + 6, B.mix(CONC), s);
            decal(v, x + 2, g + 3, z + 5, "electrical", S_);
        }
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
