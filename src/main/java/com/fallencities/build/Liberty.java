package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Isla de la Estatua de la Libertad, con el frente (y el embarcadero) al norte. Alturas sobre el nivel del mar: jardines GROUND, terraza del fuerte TERRACE,
 * pies de la estatua FEET. Una sola escalera sube desde el vestíbulo hasta la corona.
 */
public final class Liberty {
    public static final int S = 150, C = 75, GROUND = 4, TERRACE = 12, FEET = 36, CROWN = FEET + 48;
    /** Lado del volumen de la estatua, su centro y su primera capa. */
    public static final int FS = 47, FC_ = 23;
    /** Capa de la isla que queda a la altura de los jardines. */
    private static final int G = 3;
    private static final Direction N = Direction.NORTH, S_ = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    private static final String GRANITE = "stone_bricks*6,andesite*2,polished_andesite*2,cracked_stone_bricks", PEDESTAL = "smooth_sandstone*7,cut_sandstone*3,birch_planks,sandstone*2",
            COPPER = "waxed_oxidized_copper*9,waxed_oxidized_cut_copper*2,waxed_weathered_copper", TRUSS = "createdeco:industrial_iron_sheet_metal|iron_block", STAIR = "stone_brick_stairs", STEP = "polished_deepslate_stairs";

    private Liberty() {}

    /** Distancia a la orilla de la isla: negativa dentro. (x,z) desde el centro. */
    public static double shore(long seed, double x, double z) {
        double a = Math.atan2(z, x), r = 61 + 3 * Math.cos(2 * a) + (Noise.n2(seed ^ 0x15, Math.cos(a) * 3 + 9, Math.sin(a) * 3 + 9) - .5) * 6;
        double pier = Math.max(Math.abs(x) - 7, Math.max(-z - 74, z)); // embarcadero
        return Math.min(Math.hypot(x, z) - r, pier);
    }

    /** Muro del fuerte: estrella de once puntas. Negativo dentro. */
    private static double star(double x, double z) {
        double a = (Math.atan2(z, x) / Math.PI + 1) * 5.5 + .25, t = Math.abs(a - Math.floor(a) - .5) * 2;
        return Math.hypot(x, z) - (34 + 11 * t);
    }

    /* ---------- isla ---------- */

    public static Vox island(long seed, Theme th) {
        Rand r = new Rand(seed);
        Vox v = new Vox(S, G + 24, S, G);
        long s = r.next();
        B.Mix wall = B.mix(GRANITE), path = B.mix("stone_bricks*4,andesite*2,cobblestone,gravel,mossy_stone_bricks"), lawn = B.mix("grass_block*8,moss_block,coarse_dirt,rooted_dirt");
        int t = G + TERRACE - GROUND;
        for (int z = 0; z < S; z++) for (int x = 0; x < S; x++) {
            int dx = x - C, dz = z - C;
            double e = shore(seed, dx, dz), f = star(dx, dz), d = Math.hypot(dx, dz);
            if (e > 0) continue;
            v.fill(x, G + 1, z, x, v.sy - 1, z, B.AIR);
            boolean pier = Math.abs(dx) <= 7 && dz < -56;
            for (int y = 0; y < G; y++) v.set(x, y, z, e > -2.5 ? wall.at(s, x, y, z) : B.s("stone"));
            if (pier) { v.set(x, G - 1, z, path.at(s, x, 1, z)); v.set(x, G, z, B.AIR); if (dz == -57) v.set(x, G, z, "stone_brick_stairs[facing=south]"); if (e > -1 && (x + z) % 4 == 0) v.set(x, G, z, "polished_deepslate_wall"); continue; }
            boolean walk = Math.abs(dx) <= 4 && dz < 0 || Math.abs(d - 51) < 2.2 || Math.abs(dx) <= 2 && dz > 0;
            v.set(x, G, z, e > -2.2 || walk ? path.at(s, x, 2, z) : lawn.at(s, x, 2, z));
            if (e > -1.2 && !(Math.abs(dx) <= 5 && dz < 0) && Rand.at(s, x >> 2, z >> 2) < .86) v.set(x, G + 1, z, "stone_brick_wall");
            if (f > 0) {
                double k = Rand.at(s ^ 7, x, z);
                if (!walk && e < -3 && k < .12 * FCConfig.GREEN.get()) v.set(x, G + 1, z, k < .07 ? "short_grass" : k < .1 ? "fern" : "oxeye_daisy");
                // seto comido por los años
                if (Math.abs(d - 55) < .7 && Noise.n2(s, x * .2, z * .2) > .38 && Math.abs(dx) > 6) v.fill(x, G + 1, z, x, G + 1 + (Rand.at(s, x, z) < .4 ? 1 : 0), z, "oak_leaves[persistent=true]");
                continue;
            }
            for (int y = G + 1; y < t; y++) v.set(x, y, z, f > -3 ? wall.at(s, x, y, z) : B.s("stone"));
            boolean cap = f > -1.6;
            v.set(x, t, z, cap ? wall.at(s, x, t, z) : path.at(s, x, 9, z));
            if (cap) { v.set(x, t + 1, z, wall.at(s, x, t + 1, z)); if (((int) Math.floor(Math.atan2(dz, dx) * 28) & 1) == 0) v.set(x, t + 2, z, "stone_brick_slab"); }
            else if (d > 20 && Noise.n2(s ^ 5, x * .13, z * .13) > .55) v.set(x, t, z, lawn.at(s, x, 9, z));
        }
        Arch a = new Arch(v, r);
        a.rooms.wood = "dark_oak";
        a.rooms.mess = .5;
        // túnel de entrada, vestíbulo y dos salas de museo
        int y = G + 1;
        hall(v, s, C - 14, C - 14, C + 14, C + 14, y, 6);
        hall(v, s, C - 2, C - 46, C + 2, C - 15, y, 4);
        for (int z = 0; z < S; z++) for (int x = C - 3; x <= C + 3; x++) if (star(x - C, z - C) > 0 && z < C) for (int h = y; h < t; h++) v.set(x, h, z, B.AIR);
        hall(v, s, C - 28, C - 9, C - 17, C + 9, y, 5);
        hall(v, s, C + 17, C - 9, C + 28, C + 9, y, 5);
        for (int k = -1; k <= 1; k += 2) for (int q = 15; q <= 16; q++) { int x = C + k * q; v.fill(x, y, C - 1, x, y + 2, C + 1, B.AIR); v.fill(x, y - 1, C - 1, x, y - 1, C + 1, "polished_andesite"); a.rooms.keepOpen(x, C); }
        for (int x = C - 11; x <= C + 11; x += 22) for (int z = C - 11; z <= C + 11; z += 11) if (z != C) { v.fill(x, y, z, x, y + 5, z, "polished_andesite"); v.set(x, y, z, "chiseled_stone_bricks"); }
        museum(v, a, r, C - 28, C - 9, C - 17, C + 9, y);
        museum(v, a, r, C + 17, C - 9, C + 28, C + 9, y);
        // taquillas y bancos del vestíbulo
        for (int x = C - 10; x <= C - 6; x++) v.set(x, y, C - 9, "dark_oak_slab[type=top]");
        for (int x = C + 6; x <= C + 10; x++) v.set(x, y, C - 9, "dark_oak_slab[type=top]");
        a.rooms.loot(C - 12, y, C - 12, "office"); a.rooms.loot(C + 13, y, C + 13, "survivor"); a.rooms.loot(C - 13, y, C + 13, "camp");
        a.rooms.spawner(C + 8, y, C + 9, Mobs.Kind.WALKERS); a.rooms.spawner(C - 9, y, C + 9, Mobs.Kind.WALKERS);
        a.sign(C - 4, y + 2, entry(v, C - 4, y + 2), N, "white", false, "LIBERTAD", "ILUMINANDO", "EL MUNDO", "MUSEO");
        // la antorcha original, en el vestíbulo
        for (int k = 0; k < 3; k++) v.fill(C - 1 + (k == 2 ? -1 : 0), y + k, C + 9 - (k == 2 ? 1 : 0), C + 1 + (k == 2 ? 1 : 0), y + k, C + 11, "waxed_weathered_cut_copper");
        v.fill(C, y + 3, C + 10, C, y + 4, C + 10, "yellow_stained_glass");
        // escalera hasta la terraza
        Works.flights(v, C - 4, C - 2, G, 2, 4, true, STAIR, "polished_andesite");
        // jardines: árboles, bancos y farolas
        for (int k = 0; k < 26; k++) {
            double q = r.d(0, Math.PI * 2), d = r.d(48, 57);
            int x = (int) (C + Math.cos(q) * d), z = (int) (C + Math.sin(q) * d);
            if (Math.abs(x - C) < 8 || !v.empty(x, y, z) || v.get(x, G, z) == null || shore(seed, x - C, z - C) > -5) continue;
            tree(v, r, x, y, z, th);
        }
        for (int z = C - 54; z < C - 44; z += 5) for (int k = -1; k <= 1; k += 2) { Works.lamp(v, C + 6 * k, y, z, 3, r.chance(.15)); v.set(C + 6 * k, y, z + 2, B.f("spruce_stairs", k > 0 ? E : W)); }
        // mástil junto a la entrada
        for (int h = 0; h < 14; h++) v.set(C + 10, y + h, C - 50, h == 0 ? "smooth_stone" : "iron_bars");
        Finish.weather(v, r, .7);
        Finish.overgrow(v, r, .9 * FCConfig.GREEN.get(), th);
        Finish.connect(v);
        return v;
    }

    private static int entry(Vox v, int x, int y) { for (int z = 0; z < C; z++) if (v.solid(x, y, z)) return z - 1; return 1; }

    private static void hall(Vox v, long s, int x0, int z0, int x1, int z1, int y, int h) {
        for (int x = x0 - 1; x <= x1 + 1; x++) for (int z = z0 - 1; z <= z1 + 1; z++) for (int q = y - 1; q <= y + h; q++) {
            if (!v.solid(x, q, z) && q >= y) continue;
            boolean in = x >= x0 && x <= x1 && z >= z0 && z <= z1;
            if (in && q >= y && q < y + h) v.set(x, q, z, B.AIR);
            else if (in) v.set(x, q, z, q < y ? (x + z) % 2 == 0 ? "polished_andesite" : "smooth_stone" : "stone_bricks");
            else v.set(x, q, z, B.mix("smooth_sandstone*6,cut_sandstone").at(s, x, q, z));
        }
    }

    /** Vitrinas con lo poco que queda, bustos y un mostrador. */
    private static void museum(Vox v, Arch a, Rand r, int x0, int z0, int x1, int z1, int y) {
        for (int x = x0 + 2; x <= x1 - 2; x += 4) for (int z = z0 + 2; z <= z1 - 2; z += 4) {
            if (Math.abs(z - C) < 2) continue;
            double k = r.d();
            if (k < .5) { v.set(x, y, z, "polished_diorite"); if (r.chance(.4)) a.rooms.loot(x, y + 1, z, r.pick("library", "bank", "lookout")); else v.set(x, y + 1, z, r.pick("glass", "skeleton_skull", "waxed_oxidized_cut_copper", "decorated_pot")); }
            else if (k < .8) { v.set(x, y, z, "chiseled_stone_bricks"); v.set(x, y + 1, z, "stone_brick_wall"); v.set(x, y + 2, z, r.pick("carved_pumpkin", "skeleton_skull", "waxed_oxidized_copper")); }
            else v.set(x, y, z, "cobweb");
        }
        a.rooms.spawner(x0 + 1, y, z1 - 1, Mobs.Kind.WALKERS);
        a.rooms.loot(x1 - 1, y, z1, "library"); a.rooms.loot(x0 + 1, y, z0, "medicine");
        v.set(x0 + 5, y + 4, C, "lantern[hanging=true]");
    }

    private static void tree(Vox v, Rand r, int x, int y, int z, Theme th) {
        String k = th == Theme.LUSH ? "jungle" : th == Theme.COLD ? "spruce" : r.chance(.3) ? "birch" : "oak";
        int h = r.i(4, 6);
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) for (int q = -1; q <= 3; q++)
            if (a * a + b * b + q * q * 2 < 8 + r.d() * 4 && v.empty(x + a, y + h + q, z + b) && v.in(x + a, y + h + q, z + b)) v.set(x + a, y + h + q, z + b, k + "_leaves[persistent=true]");
        v.fill(x, y, z, x, y + h, z, k + "_log");
    }

    /* ---------- pedestal y estatua ---------- */

    /** Radio de la túnica por alturas: {altura, ancho, fondo}. */
    private static final double[][] ROBE = {{0, 10.6, 9.6}, {4, 10.2, 9.2}, {14, 9.2, 8.4}, {26, 8.4, 7.4}, {31, 8.9, 7.2}, {35.5, 9.4, 6.7}, {38, 8.2, 5.8}, {40, 5.6, 4.8}, {43, 3.6, 4}};

    private static double[] robe(double h) {
        for (int k = 1; k < ROBE.length; k++) if (h <= ROBE[k][0]) {
            double[] a = ROBE[k - 1], b = ROBE[k];
            double t = (h - a[0]) / (b[0] - a[0]);
            return new double[]{a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
        }
        return new double[]{0, 0};
    }

    private static boolean rod(double x, double y, double z, double ax, double ay, double az, double bx, double by, double bz, double ra, double rb) {
        double dx = bx - ax, dy = by - ay, dz = bz - az, t = Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy + (z - az) * dz) / (dx * dx + dy * dy + dz * dz)));
        double q = Math.sqrt((x - ax - dx * t) * (x - ax - dx * t) + (y - ay - dy * t) * (y - ay - dy * t) + (z - az - dz * t) * (z - az - dz * t));
        return q <= ra + (rb - ra) * t;
    }

    private static boolean ball(double x, double y, double z, double rx, double ry, double rz) { return x * x / (rx * rx) + y * y / (ry * ry) + z * z / (rz * rz) <= 1; }

    /** ¿Hay estatua en (x,h,z)? Mira al norte (z negativo); h = altura sobre los pies. Sin los rayos ni la tablilla. */
    private static boolean figure(int x, int h, int z) {
        if (h < 0) return false;
        if (h <= 43) {
            double[] q = robe(h);
            double a = Math.atan2(z / q[1], x / q[0]), fall = Math.min(1, Math.max(0, (40 - h) / 14.));
            double k = 1 + fall * (.075 * Math.sin(a * 12 + Math.sin(h * .13 + a) * 1.3) + .03 * Math.sin(a * 5 + h * .1)); // pliegues
            // manto cruzado del hombro izquierdo a la cadera derecha, con el borde más bajo por un lado
            double hem = 17 + x * .75 + 1.5 * Math.sin(a * 6);
            if (h > hem && h < 40) k += .1 + (z < 0 && Math.abs(h - (31 - x * .95)) < 2.6 ? .1 : 0) + .035 * Math.sin((h + x * .9) * 1.6);
            // la rodilla derecha adelantada
            if (z < 0 && h < 24) k += .1 * Math.max(0, 1 - Math.hypot((x - 4) / 4., (h - 14) / 10.));
            if (Math.hypot(x / q[0], z / q[1]) <= k) return true;
        }
        if (h >= 38 && h < 49 && ball(x, 0, z - (h > 42 ? 1.2 : .9), 5.5, 1, h > 42 ? 5.6 : 5)) return true; // cuello y pelo recogido
        if (ball(x, h - 47.5, z + .3, 6.3, 8, 6.7)) return true;
        if (h >= 46 && h < 51 && ball(x, h - 47.5, z - 3.5, 5.4, 4.6, 5)) return true; // moño
        // brazo de la antorcha con la manga caída, y el de la tablilla
        return rod(x, h, z, 6.5, 36, 0, 12, 47, -1, 3.8, 3.2) || rod(x, h, z, 12, 47, -1, 13.5, 60, -2, 3, 2.1) || h < 49 && rod(x, h, z, 10, 43, 0, 11.5, 36, 1.5, 3, 1.2)
                || rod(x, h, z, -7, 35, 0, -11, 28, -2, 3.5, 3.3) || rod(x, h, z, -11, 28, -2, -10, 27, -8, 3, 2);
    }

    /** Del suelo de la terraza (capa 0) a la llama. */
    public static Vox statue(long seed, Theme th) {
        Rand r = new Rand(seed ^ 0x57A7);
        int f = FEET - TERRACE, c = FC_;
        Vox v = new Vox(FS, f + 76, FS, 0);
        long s = r.next();
        pedestal(v, r, s, f);
        B.Mix skin = B.mix(COPPER), dark = B.mix("waxed_weathered_copper*2,dark_prismarine,waxed_weathered_cut_copper");
        for (int h = 0; h < 64; h++) for (int z = -c; z <= c; z++) for (int x = -c; x <= c; x++) {
            if (!figure(x, h, z)) continue;
            boolean in = figure(x, h + 1, z) && figure(x, h - 1, z);
            for (int a = -1; a <= 1 && in; a++) for (int b = -1; b <= 1; b++) in &= figure(x + a, h, z + b);
            if (h == 0) { v.set(x + c, f, z + c, TRUSS); continue; }
            double a = Math.atan2(z, x);
            v.set(x + c, f + h, z + c, in ? B.AIR : (Noise.n2(s, a * 7 + x * .1, h / 17.) > .69 ? dark : skin).at(s, x, h, z)); // chorretones
        }
        face(v, f, c, s);
        crown(v, f, c, s, r);
        torch(v, f, c, s);
        tablet(v, f, c, s, skin, dark);
        inside(v, r, f, c);
        // ruina ligera: planchas arrancadas donde no estorban a la escalera
        double q = r.d(.4, 1.2);
        hole(v, s, c + Math.cos(q) * 9, f + r.i(9, 13), c + Math.sin(q) * 8, 3.6);
        hole(v, s + 1, c - Math.cos(q + .6) * 9, f + r.i(19, 24), c - Math.sin(q - .4) * 8, 2.8);
        hole(v, s + 2, c + 12, f + 50, c - 4, 2.2);
        Finish.weather(v, r, .5);
        Finish.overgrow(v, r, .25 * FCConfig.GREEN.get(), th);
        Finish.connect(v);
        return v;
    }

    private static void hole(Vox v, long s, double cx, double cy, double cz, double rad) {
        for (int y = (int) (cy - 5); y <= cy + 5; y++) for (int z = (int) (cz - 5); z <= cz + 5; z++) for (int x = (int) (cx - 5); x <= cx + 5; x++) {
            BlockState b = v.get(x, y, z);
            if (b == null || b.isAir() || !net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath().contains("copper") && !b.is(net.minecraft.world.level.block.Blocks.DARK_PRISMARINE)) continue;
            double d = Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy) + (z - cz) * (z - cz));
            if (d < rad * (.65 + .7 * Noise.n3(s, x * .4, y * .4, z * .4))) v.set(x, y, z, B.AIR);
        }
    }

    private static void pedestal(Vox v, Rand r, long s, int f) {
        int c = FC_;
        B.Mix wall = B.mix(PEDESTAL), base = B.mix(GRANITE);
        for (int z = 0; z < FS; z++) for (int x = 0; x < FS; x++) {
            int m = Math.max(Math.abs(x - c), Math.abs(z - c)), n = Math.min(Math.abs(x - c), Math.abs(z - c));
            if (m > 14) continue;
            v.set(x, 0, z, "polished_andesite");
            for (int y = 1; y <= f; y++) {
                int half = y <= 2 ? 13 : y <= 4 ? 12 : y >= f - 5 && y <= f - 4 ? 12 : y == f - 6 ? 11 : y > f - 4 ? 10 : 11;
                boolean in = m <= 7 && y < f, bay = y >= 9 && y <= 16 && n <= 5 && m >= 9;
                if (m > half) continue;
                if (in) v.set(x, y, z, B.AIR);
                else if (bay && m >= 10) v.set(x, y, z, m == 11 && (n == 2 || n == 5) ? B.s("quartz_pillar") : B.AIR); // galería con columnas
                else if (y <= 4) v.set(x, y, z, base.at(s, x, y, z));
                else v.set(x, y, z, y % 6 == 5 && m == half ? B.s("smooth_sandstone_stairs[half=top,facing=" + side(x - c, z - c).getOpposite().getName() + "]") : wall.at(s, x, y, z));
                if (y == f - 4 && m == 12) v.set(x, y + 1, z, "sandstone_wall");
                if (y == 8 && m <= 11 || y == f - 8 && m <= 8) if (m <= 7) v.set(x, y, z, "spruce_planks");
            }
            if (m == 11 && n % 5 == 0 && n > 5) for (int y = 5; y < f - 6; y++) v.set(x, y, z, "chiseled_sandstone");
        }
        // plantas interiores (0, 8, 16 y mirador en 20)
        v.fill(c - 7, 16, c - 7, c + 7, 16, c + 7, "spruce_planks"); v.fill(c - 7, f - 4, c - 7, c + 7, f - 4, c + 7, "polished_andesite");
        for (Direction d : Direction.Plane.HORIZONTAL) for (int q = 7; q <= 13; q++) for (int i = -1; i <= 1; i++) {
            int x = c + d.getStepX() * q + d.getClockWise().getStepX() * i, z = c + d.getStepZ() * q + d.getClockWise().getStepZ() * i;
            for (int y = 1; y <= 3; y++) if (q > 7) v.set(x, y, z, B.AIR);
            if (q > 7 && q < 12) { v.set(x, f - 3, z, B.AIR); v.set(x, f - 2, z, B.AIR); }
            if (q > 7 && q <= 11) for (int y = 9; y <= 11; y++) v.set(x, y, z, q == 11 ? B.s(RAILING) : B.AIR);
            if (q == 11) { v.set(x, 10, z, B.AIR); v.set(x, 11, z, B.AIR); }
        }
        Rooms m = new Rooms(v, r);
        m.wood = "dark_oak";
        for (int y : new int[]{1, 9, 17}) {
            for (int k = 0; k < 5; k++) { int x = c + (r.chance(.5) ? -1 : 1) * r.i(4, 6), z = c + (r.chance(.5) ? -1 : 1) * r.i(4, 6); if (v.empty(x, y, z)) { if (k < 2) m.loot(x, y, z, r.pick("library", "office", "lookout", "camp")); else v.set(x, y, z, r.pick("polished_diorite", "decorated_pot", "cobweb", "stone_brick_wall")); } }
            m.spawner(c + (r.chance(.5) ? -6 : 6), y, c + 6, Mobs.Kind.WALKERS);
        }
    }

    private static final String RAILING = "stone_brick_wall";

    private static Direction side(int x, int z) { return Math.abs(x) > Math.abs(z) ? x > 0 ? E : W : z > 0 ? S_ : N; }

    /** Rasgos: cejas, ojos, nariz y boca sobre la cara. */
    private static void face(Vox v, int f, int c, long s) {
        for (int x = -5; x <= 5; x++) for (int h = 39; h <= 49; h++) {
            int z = c - 9;
            while (z < c && v.empty(x + c, f + h, z)) z++;
            if (z >= c) continue;
            int a = Math.abs(x);
            if ((h == 45 || h == 46) && a >= 2 && a <= 3) v.set(x + c, f + h, z, h == 46 ? "gray_concrete" : "dark_prismarine");
            if (h == 47 && a >= 1 && a <= 4) v.set(x + c, f + h, z - 1, "waxed_oxidized_cut_copper_slab[type=top]");
            if (x == 0 && h >= 43 && h <= 46) v.set(c, f + h, z - 1, h == 43 ? "waxed_oxidized_copper" : h == 44 ? "waxed_oxidized_copper" : "waxed_oxidized_cut_copper_stairs[facing=south]");
            if (h == 41 && a <= 1) v.set(x + c, f + h, z, "dark_prismarine");
            if (h == 40 && a <= 1) v.set(x + c, f + h, z - 1, "waxed_oxidized_cut_copper_slab[type=top]");
            if (h == 42 && a == 1) v.set(x + c, f + h, z - 1, "waxed_oxidized_cut_copper_slab");
        }
    }

    /** Diadema con ventanas al frente y siete rayos. */
    private static void crown(Vox v, int f, int c, long s, Rand r) {
        for (int h = 49; h <= 52; h++) for (int x = -9; x <= 9; x++) for (int z = -9; z <= 3; z++) {
            double q = Math.hypot(x / 1., (z + .3) / 1.05), k = 7.4 - Math.max(0, z) * .15;
            if (q > k || figure(x, h, z)) continue;
            v.set(x + c, f + h, z + c, h == 49 || h == 52 ? "waxed_oxidized_cut_copper" : "waxed_oxidized_copper");
        }
        // ventanas: de dentro afuera en abanico, a la altura de los ojos
        for (int k = -4; k <= 4; k++) {
            double a = k * .3;
            for (double d = 4; d < 9; d += .25) {
                int x = c + (int) Math.round(Math.sin(a) * d), z = c - (int) Math.round(Math.cos(a) * d);
                for (int h = 50; h <= 51; h++) if (!v.empty(x, f + h, z)) v.set(x, f + h, z, d > 6.6 && Rand.at(s, k, h) < .5 ? B.s("glass_pane") : B.AIR);
            }
        }
        for (int k = 0; k < 7; k++) {
            double a = Math.toRadians(12 + 26 * k), x = Math.cos(a), y = Math.sin(a);
            boolean broken = k == 1 || k == 5 && r.chance(.5);
            for (double d = 6; d < (broken ? 10 : 15.5); d += .4) for (int t = 0; t <= (d < 10 ? 1 : 0); t++) {
                int px = c + (int) Math.round(x * d), py = f + 52 + (int) Math.round(y * d) + (Math.abs(x) > .6 ? t : 0), pz = c - 1 + (Math.abs(x) > .6 ? 0 : t);
                if (v.empty(px, py, pz) && !figure(px - c, py - f, pz - c)) v.set(px, py, pz, "waxed_oxidized_cut_copper");
            }
        }
    }

    private static void torch(Vox v, int f, int c, long s) {
        int x0 = c + 14, z0 = c - 2;
        for (int h = 57; h < 74; h++) for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
            double d = Math.hypot(x, z), k = h < 62 ? 1.1 + (h - 57) * .22 : h == 62 ? 4.2 : h < 65 ? 1.9 : 2.7 - Math.abs(h - 67) * (h > 67 ? .42 : .3) + (Noise.n3(s, x * .5 + 9, h * .4, z * .5) - .5) * 1.2;
            if (d > Math.max(.5, k)) { if (h == 63 && d <= 4.2) v.set(x0 + x, f + h, z0 + z, B.AIR); continue; }
            v.set(x0 + x, f + h, z0 + z, h < 62 ? B.s("waxed_weathered_cut_copper") : h == 62 ? B.s("waxed_oxidized_cut_copper") : h < 65 ? B.s("waxed_weathered_copper") : B.mix("honeycomb_block*4,yellow_terracotta*2,yellow_concrete,orange_terracotta").at(s, x, h, z));
        }
        Works.rails(v, x0 - 5, z0 - 5, x0 + 5, z0 + 5, f + 63, "iron_bars");
    }

    private static void tablet(Vox v, int f, int c, long s, B.Mix skin, B.Mix dark) {
        for (int h = 25; h <= 38; h++) for (int x = -15; x <= -7; x++) for (int t = 0; t < 2; t++) {
            int z = -11 + (int) Math.round((h - 25) * .22) + t + (int) Math.round((x + 11) * -.18);
            boolean text = t == 0 && x > -14 && x < -8 && (h == 34 || h == 31) && Rand.at(s, x, h) < .8;
            v.set(x + c, f + h, z + c, (text ? dark : skin).at(s, x, h, z));
        }
        // dedos que la sujetan
        for (int k = 0; k < 4; k++) v.set(c - 12 + k, f + 25, c - 12, "waxed_weathered_copper");
    }

    /** Armazón, plataformas y la escalera, de la terraza al mirador. */
    private static void inside(Vox v, Rand r, int f, int c) {
        int x0 = c - 4, z0 = c - 2, levels = (CROWN - TERRACE) / 4;
        Rooms m = new Rooms(v, r);
        // plataformas anchas cada tres plantas
        for (int h = 12; h <= 36; h += 12) {
            for (int x = -10; x <= 10; x++) for (int z = -9; z <= 9; z++) if (figure(x, h, z) && v.empty(x + c, f + h, z + c)) v.set(x + c, f + h, z + c, TRUSS);
            m.loot(c - 5, f + h + 1, c + 3, r.pick("lookout", "survivor", "camp"));
            v.set(c - 5, f + h + 1, c - 4, "lantern");
            if (h < 36) m.spawner(c + 5, f + h + 1, c + 4, Mobs.Kind.WALKERS); else m.loot(c + 5, f + h + 1, c + 3, "guns");
        }
        // mirador
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) if (figure(x, 48, z) && v.empty(x + c, f + 48, z + c)) v.set(x + c, f + 48, z + c, TRUSS);
        // el hueco de la escalera, forrado donde el cuello es más estrecho
        for (int h = 1; h < 48; h++) for (int x = x0 - 1; x <= x0 + 8; x++) for (int z = z0 - 1; z <= z0 + 4; z++) {
            boolean rim = x == x0 - 1 || x == x0 + 8 || z == z0 - 1 || z == z0 + 4;
            boolean out = false;
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) out |= !figure(x + a - c, h, z + b - c);
            if (rim && out && v.get(x, f + h, z) == null) v.set(x, f + h, z, "waxed_oxidized_copper");
            else if (rim && v.empty(x, f + h, z)) {
                boolean post = (x == x0 - 1 || x == x0 + 8) && (z == z0 - 1 || z == z0 + 4);
                if (post) v.set(x, f + h, z, "create:metal_girder[axis=y,x=false,z=false]|iron_block");
                else if (h % 12 > 4 || h % 12 == 0 || h > 40) v.set(x, f + h, z, Works.BAR);
            }
        }
        Works.flights(v, x0, z0, 0, levels, 4, true, STEP, "polished_deepslate");
        v.fill(x0 + 2, f + 48, z0, x0 + 5, f + 48, z0 + 1, TRUSS);
        // barandilla del hueco en el mirador
        for (int x = x0 + 2; x <= x0 + 5; x++) v.set(x, f + 49, z0 + 1, Works.RAIL.replace("|", "[south=true]|"));
        // salidas de las escaleras en las plantas del pedestal
        m.loot(c - 1, f + 49, c + 4, "lookout", Direction.UP); m.loot(c + 1, f + 49, c + 4, "survivor", Direction.UP); m.loot(c + 2, f + 49, c + 4, "bunker_armory", Direction.UP);
        v.set(c - 3, f + 49, c + 3, "white_candle[candles=2]");
    }
}
