package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.plan.Big;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * Estadio de 104 x 138 con el frente al norte. Todo se mide con e, la distancia hacia dentro desde el contorno (un rectángulo de esquinas
 * redondas): galería de calle e 1..7, locales e 9..16, grada baja e 15..24, galería alta y grada alta encima, y césped desde e 25.
 */
public final class Stadium {
    private static final int W = 104, D = 138, R = 34, G = 1, H = 44;
    /** Lados: norte, este, sur y oeste. */
    private static final Direction[] OUT = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final B.Mix GREY = B.mix("light_gray_concrete*12,smooth_stone*5,stone*2,andesite"), FLOOR = B.mix("smooth_stone*10,polished_andesite*4,stone*2,cracked_stone_bricks"), TIER = B.mix("smooth_stone*8,light_gray_concrete*8,stone*3,andesite*2");

    public static List<Big.Piece> pieces() { return List.of(new Big.Piece(0, 0, W, D, 0, (r, decay, t) -> new Stadium(r).make(decay, t))); }

    private final Vox v = new Vox(W, H, D, G);
    private final Rand r;
    private final Arch a;
    private final long seed;
    private final String club, seat, seat2;

    private Stadium(Rand r) {
        this.r = r; a = new Arch(v, r); seed = r.next();
        int k = r.i(4);
        club = new String[]{"red_concrete", "blue_concrete", "green_concrete", "orange_concrete"}[k];
        seat = new String[]{"red_nether_brick_stairs", "dark_prismarine_stairs", "waxed_weathered_cut_copper_stairs", "waxed_cut_copper_stairs"}[k];
        seat2 = "smooth_quartz_stairs";
    }

    /** Distancia hacia dentro desde el contorno; negativa fuera. */
    private static double in(int x, int z) {
        double px = Math.abs(x - (W - 1) / 2.) - (W / 2. - R), pz = Math.abs(z - (D - 1) / 2.) - (D / 2. - R);
        return R - Math.hypot(Math.max(px, 0), Math.max(pz, 0)) - Math.min(0, Math.max(px, pz));
    }

    /** Longitud del contorno hasta la altura de este punto, para repartir pilares también en las esquinas. */
    private static double along(int x, int z) {
        double cx = x - (W - 1) / 2., cz = z - (D - 1) / 2., px = Math.abs(cx) - (W / 2. - R), pz = Math.abs(cz) - (D / 2. - R);
        return px > 0 && pz > 0 ? 1000 + Math.atan2(pz, px) * R : px > pz ? Math.abs(cz) : 500 + Math.abs(cx);
    }

    private static int side(int x, int z) {
        double cx = x - (W - 1) / 2., cz = z - (D - 1) / 2., px = Math.abs(cx) - (W / 2. - R), pz = Math.abs(cz) - (D / 2. - R);
        return px > pz ? cx > 0 ? 1 : 3 : cz > 0 ? 2 : 0;
    }

    private static int x(int s, int u, int e) { return s == 1 ? W - 1 - e : s == 3 ? e : u; }

    private static int z(int s, int u, int e) { return s == 0 ? e : s == 2 ? D - 1 - e : u; }

    /** Llena en el plano de un lado: u a lo largo de la fachada, e hacia dentro. */
    private void box(int s, int u0, int y0, int e0, int u1, int y1, int e1, String b) {
        v.fill(Math.min(x(s, u0, e0), x(s, u1, e1)), G + y0, Math.min(z(s, u0, e0), z(s, u1, e1)), Math.max(x(s, u0, e0), x(s, u1, e1)), G + y1, Math.max(z(s, u0, e0), z(s, u1, e1)), b);
    }

    private void set(int s, int u, int y, int e, String b) { v.set(x(s, u, e), G + y, z(s, u, e), b); }

    /** Sentido en el que crece u en cada lado. */
    private static Direction right(int s) { return s == 0 || s == 2 ? Direction.EAST : Direction.SOUTH; }

    private Vox make(double decay, Theme th) {
        shell();
        for (int s = 0; s < 4; s++) { gate(s); inside(s); stairs(s); }
        box();
        pitch(th);
        board();
        lights();
        ruin(decay);
        Finish.last(v, r, decay, th, true, .4 + decay * .5, (.25 + decay * .5) * FCConfig.GREEN.get());
        return v;
    }

    /** Todo lo que da la vuelta entera: fachada, galerías, gradas y cubierta. */
    private void shell() {
        for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
            double q = in(x, z);
            if (q < 0) continue;
            int e = (int) q, s = side(x, z);
            double t = along(x, z);
            boolean corner = t >= 1000, pier = t % 6 < 1.25;
            Direction out = OUT[s];
            v.fill(x, 0, z, x, 0, z, "stone");
            v.set(x, G, z, e < 25 ? FLOOR.at(seed, x, 0, z) : B.s("grass_block"));
            if (e > 24) continue;
            if (e == 0) { // fachada
                for (int y = 1; y <= 19; y++) v.set(x, G + y, z, pier ? B.s("polished_andesite") : y == 7 || y == 13 ? B.s(club) : y > 2 && y < 6 ? B.s("iron_bars") : y < 7 ? GREY.at(seed, x, y, z) : y == 8 ? GREY.at(seed, x, y, z) : y < 12 ? B.AIR : GREY.at(seed, x, y, z));
            } else if (e == 8) v.fill(x, G + 1, z, x, G + 6, z, GREY, seed);
            else if (e == 17 || e > 17 || corner && e > 8) v.fill(x, G + 1, z, x, G + under(e) - 1, z, "stone");
            if (e > 0 && e < 15) v.set(x, G + 7, z, FLOOR.at(seed, x, 7, z));
            // grada baja
            if (e > 14) {
                int l = under(e);
                v.set(x, G + l, z, TIER.at(seed, x, l, z));
                if ((e & 1) == 1 && e < 24 && r.chance(.93)) v.set(x, G + l + 1, z, B.f(Noise.n2(seed, x * .09, z * .09) > .5 ? seat : seat2, out)); // respaldo hacia fuera
                if (e == 24) v.set(x, G + 3, z, "iron_bars");
            }
            if (e == 14) { v.set(x, G + 8, z, "andesite_wall"); if (pier) v.fill(x, G + 8, z, x, G + 11, z, "polished_andesite"); v.fill(x, G + 12, z, x, G + 13, z, club); v.set(x, G + 14, z, "iron_bars"); }
            // grada alta
            if (e > 0 && e < 14) {
                int l = over(e);
                v.set(x, G + l, z, TIER.at(seed, x, l, z)); v.set(x, G + l - 1, z, GREY.at(seed, x, l - 1, z));
                if ((e & 1) == 0 && e > 3 && r.chance(.93)) v.set(x, G + l + 1, z, B.f(Noise.n2(seed + 1, x * .09, z * .09) > .5 ? seat : seat2, out));
            }
            // cubierta: chapa sobre cerchas, con agujeros
            boolean rib = t % 12 < 1.3;
            if (e == 1 && rib) v.fill(x, G + 19, z, x, G + 27, z, "polished_andesite");
            if (e < 16 && rib) v.set(x, G + 27, z, "createdeco:industrial_iron_hull|iron_block");
            if (e < 17 && (rib || e == 16 || Noise.fbm(seed ^ 9, x * .11, z * .11) < .6)) v.set(x, G + 28, z, e == 16 ? B.s(club) : B.mix("createdeco:industrial_iron_sheet_metal|light_gray_concrete*4,light_gray_concrete*2,createdeco:iron_sheet_metal|smooth_stone").at(seed, x, 28, z));
        }
        // luces de galería, casi todas fundidas
        for (int z = 1; z < D - 1; z++) for (int x = 1; x < W - 1; x++) { int e = (int) Math.floor(in(x, z)); if (e == 4 && along(x, z) % 9 < 1.2) v.set(x, G + 6, z, "createdeco:yellow_iron_lamp[facing=down,lit=" + r.chance(.08) + "]|lantern[hanging=true]"); }
    }

    /** Capa de la grada baja a esa distancia. */
    private static int under(int e) { return e < 15 ? 7 : 6 - (e - 15) / 2; }

    /** Y de la alta: arriba queda un paseo de tres. */
    private static int over(int e) { return e < 4 ? 18 : 17 - (e - 4) / 2; }

    /** Entrada: de la calle al césped, con tornos y taquillas. */
    private void gate(int s) {
        int m = s % 2 == 0 ? W / 2 : D / 2, u0 = m - 4, u1 = m + 3;
        box(s, u0, 1, 0, u1, 5, 18, "air");
        box(s, u0, 1, 19, u1, 7, 24, "air");
        for (int k = -1; k <= 8; k += 9) for (int e = 9; e < 25; e++) { box(s, u0 + k, 1, e, u0 + k, under(e), e, "light_gray_concrete"); if (e > 17) set(s, u0 + k, under(e) + 1, e, "iron_bars"); }
        for (int u = u0; u <= u1; u++) { set(s, u, 6, 17, "iron_bars"); set(s, u, 6, 18, "air"); set(s, u, 0, 0, "polished_andesite"); if ((u - u0) % 3 == 2) { set(s, u, 1, 3, "polished_andesite"); set(s, u, 2, 3, "iron_bars"); } }
        box(s, u0 - 1, 1, 0, u0 - 1, 6, 0, "polished_andesite"); box(s, u1 + 1, 1, 0, u1 + 1, 6, 0, "polished_andesite"); box(s, u0, 6, 0, u1, 6, 0, club);
        String name = "ESTADIO";
        box(s, m - 15, 14, 0, m + 14, 18, 0, "gray_concrete");
        int w = Glyphs.width(name), x = x(s, m, 0), z = z(s, m, 0);
        Direction f = OUT[s];
        int dx = f == Direction.NORTH ? 1 : f == Direction.SOUTH ? -1 : 0, dz = f == Direction.EAST ? 1 : f == Direction.WEST ? -1 : 0;
        Glyphs.put(v, r, x + dx * (w / 2), G + 14, z + dz * (w / 2), f, name, "quartz_block", .06);
    }

    /** Locales bajo la grada, con puerta a la galería. */
    private void inside(int s) {
        boolean lon = s % 2 == 1;
        int[][] at = lon ? new int[][]{{37, 49}, {51, 63}, {75, 87}, {89, 101}} : new int[][]{{35, 46}, {57, 68}};
        String[] use = s == 3 ? new String[]{"vestuario", "arbitros", "vestuario", "gimnasio"} : s == 1 ? new String[]{"bar", "aseos", "tienda", "almacen"} : new String[]{"taquillas", "seguridad"};
        for (int k = 0; k < at.length; k++) {
            int u0 = at[k][0], u1 = at[k][1], door = lon ? (u0 + u1) / 2 : u1 - 3;
            for (int q : new int[]{u0 - 1, u1 + 1}) box(s, q, 1, 9, q, 6, 17, "light_gray_concrete");
            box(s, u0, 1, 9, u1, 5, 14, "air"); box(s, u0, 6, 9, u1, 6, 14, "smooth_stone"); box(s, u0, 1, 15, u1, 4, 16, "air"); box(s, u0, 5, 15, u1, 5, 16, "smooth_stone");
            box(s, door, 1, 8, door + 1, 3, 8, "air"); box(s, door - 1, 1, 8, door - 1, 4, 8, "polished_andesite"); box(s, door + 2, 1, 8, door + 2, 4, 8, "polished_andesite"); box(s, door, 4, 8, door + 1, 4, 8, club);
            for (int q = 0; q < 2; q++) a.rooms.keepOpen(x(s, door + q, 8), z(s, door + q, 8));
            // lo que queda entre dos locales y junto a las esquinas, macizo
            if (lon && k == 0) box(s, 34, 1, 9, u0 - 2, 5, 16, "stone");
            if (lon && k == 3) box(s, u1 + 2, 1, 9, 103, 5, 16, "stone");
            if (k + 1 < at.length && at[k + 1][0] - u1 > 4) { box(s, u1 + 2, 1, 9, lon ? D / 2 - 6 : W / 2 - 6, 5, 14, "stone"); box(s, lon ? D / 2 + 5 : W / 2 + 5, 1, 9, at[k + 1][0] - 2, 5, 14, "stone"); }
            int x0 = Math.min(x(s, u0, 9), x(s, u1, 16)), x1 = Math.max(x(s, u0, 9), x(s, u1, 16)), z0 = Math.min(z(s, u0, 9), z(s, u1, 16)), z1 = Math.max(z(s, u0, 9), z(s, u1, 16)), y = G + 1;
            switch (use[k]) {
                case "vestuario" -> { // taquillas alrededor, bancos en medio y duchas al fondo
                    for (int u = u0; u <= u1; u += 2) { set(s, u, 1, 16, "createdeco:industrial_iron_hull|iron_block"); set(s, u, 2, 16, "createdeco:industrial_iron_hull|iron_block"); if (r.chance(.3)) a.rooms.loot(x(s, u, 16), y, z(s, u, 16), "clothes", OUT[s]); }
                    for (int u = u0 + 2; u <= u1 - 2; u++) if (u != door && u != door + 1) for (int e = 11; e <= 14; e += 3) set(s, u, 1, e, "another_furniture:oak_bench" + (lon ? "[facing=east]" : "") + "|oak_slab");
                    a.rooms.loot(x(s, u0, 10), y, z(s, u0, 10), "medicine"); a.rooms.loot(x(s, u1, 10), y, z(s, u1, 10), "clothes");
                    a.rooms.spawner(x(s, door, 13), y, z(s, door, 13), Mobs.Kind.WALKERS);
                }
                case "aseos" -> { for (int u = u0; u <= u1; u += 3) { box(s, u, 1, 14, u, 2, 16, "white_concrete"); if (u < u1) set(s, u + 1, 1, 16, "water_cauldron[level=1]"); } for (int u = u0; u < u1; u += 2) if (Math.abs(u - door) > 2) set(s, u, 1, 9, "cauldron"); a.rooms.loot(x(s, u1, 11), y, z(s, u1, 11), "trash"); }
                case "gimnasio" -> { a.rooms.furnish("storage", x0, z0, x1, z1, y, 4); for (int u = u0 + 2; u < u1; u += 4) { set(s, u, 1, 12, "iron_block"); set(s, u, 1, 13, "polished_andesite_slab"); } a.rooms.spawner(x(s, door + 3, 11), y, z(s, door + 3, 11), Mobs.Kind.SPECIAL); }
                default -> a.rooms.furnish(switch (use[k]) { case "bar" -> "diner"; case "tienda" -> "shop_clothes"; case "almacen" -> "storage"; case "seguridad" -> "armory"; case "arbitros" -> "ward"; default -> "office"; }, x0, z0, x1, z1, y, 4);
            }
        }
    }

    /** Subidas: de la galería de calle a la alta, y de ahí a la grada alta por una brecha. Además, los pasillos de las gradas. */
    private void stairs(int s) {
        boolean lon = s % 2 == 1;
        Direction up = right(s), out = OUT[s];
        for (int[] q : lon ? new int[][]{{47, 1}, {91, -1}} : new int[][]{{34, 1}}) {
            for (int e = 4; e <= 8; e++) for (int k = -1; k <= 7; k++) if ((e == 4 || k == -1) && k < 7) set(s, q[0] + q[1] * k, 8, e, "iron_bars");
            for (int k = 0; k < 7; k++) for (int e = 5; e <= 7; e++) {
                int u = q[0] + q[1] * k;
                set(s, u, 7, e, "air");
                for (int y = 1; y < k + 1; y++) set(s, u, y, e, "smooth_stone");
                v.set(x(s, u, e), G + k + 1, z(s, u, e), B.f("stone_brick_stairs", q[1] > 0 ? up : up.getOpposite()));
            }
            for (int k = 0; k < 7; k++) set(s, q[0] + q[1] * k, 8, 8, "iron_bars");
        }
        for (int c : lon ? new int[]{42, 95} : new int[]{62}) { // brecha
            for (int e = 1; e <= 12; e++) for (int k = -2; k <= 2; k++) {
                int u = c + k, l = 20 - e;
                if (e < 3) { box(s, u, 18, e, u, 18, e, "smooth_stone"); box(s, u, 19, e, u, 21, e, "air"); continue; }
                if (Math.abs(k) == 2) { box(s, u, Math.max(8, l - 1), e, u, over(e), e, "light_gray_concrete"); set(s, u, over(e) + 1, e, "iron_bars"); if (e > 3) box(s, u, over(e) + 2, e, u, over(e) + 2, e, "air"); continue; }
                box(s, u, Math.max(8, l), e, u, 22, e, "air");
                if (l > 8) set(s, u, l - 1, e, "smooth_stone");
                v.set(x(s, u, e), G + l, z(s, u, e), B.f("stone_brick_stairs", out));
            }
            for (int k = -1; k <= 1; k++) for (int e = 13; e <= 13; e++) box(s, c + k, 13, e, c + k, 13, e, "smooth_stone");
        }
        for (int c : lon ? new int[]{38, 53, 84, 99} : new int[]{44, 58}) for (int u = c; u < c + 2; u++) { // pasillos de la baja
            set(s, u, 8, 14, "air");
            for (int e = 15; e < 24; e += 2) v.set(x(s, u, e), G + under(e) + 1, z(s, u, e), B.f("stone_brick_stairs", out));
            set(s, u, 3, 24, "air"); set(s, u, 2, 24, "smooth_stone");
            set(s, u, 1, 26, "air"); v.set(x(s, u, 25), G + 1, z(s, u, 25), B.f("stone_brick_stairs", out)); v.set(x(s, u, 24), G + 2, z(s, u, 24), B.f("stone_brick_stairs", out));
        }
        for (int c : lon ? new int[]{49, 57, 79, 87} : new int[]{42, 52}) for (int u = c; u < c + 2; u++) for (int e = 4; e < 13; e += 2) v.set(x(s, u, e), G + over(e) + 1, z(s, u, e), B.f("stone_brick_stairs", out)); // y de la alta
        // puestos de comida y trastos en la galería alta
        for (int u = lon ? 60 : 47; u < (lon ? 78 : 56); u += 9) if (s != 3) {
            box(s, u, 8, 1, u + 6, 8, 1, "smooth_quartz"); box(s, u, 8, 4, u + 6, 8, 4, "smooth_quartz"); box(s, u + 6, 8, 2, u + 6, 8, 3, "smooth_quartz"); box(s, u, 11, 1, u + 6, 11, 4, "red_wool"); for (int k = 0; k <= 6; k += 2) set(s, u + k, 11, 4, "white_wool");
            for (int k = 0; k <= 6; k += 6) for (int e = 1; e <= 4; e += 3) box(s, u + k, 8, e, u + k, 10, e, "polished_andesite");
            a.rooms.loot(x(s, u + 2, 1), G + 8, z(s, u + 2, 1), "food"); a.rooms.loot(x(s, u + 4, 1), G + 8, z(s, u + 4, 1), "kitchen"); set(s, u + 3, 8, 1, "smoker");
        }
        for (int k = 0; k < 5; k++) { int u = lon ? r.i(34, 103) : r.i(34, 69), e = r.i(9, 12), x = x(s, u, e), z = z(s, u, e); if (v.empty(x, G + 8, z) && v.empty(x, G + 9, z) && v.solid(x, G + 7, z)) { if (k < 2) a.rooms.spawner(x, G + 8, z, Mobs.Kind.WALKERS); else a.rooms.loot(x, G + 8, z, k == 2 ? "trash" : "food"); } }
        a.rooms.spawner(x(s, lon ? 58 : 45, 3), G + 1, z(s, lon ? 58 : 45, 3), Mobs.Kind.WALKERS);
        if (lon) a.rooms.spawner(x(s, 82, 3), G + 1, z(s, 82, 3), Mobs.Kind.WALKERS);
    }

    /** Palco: sala acristalada sobre la entrada oeste. */
    private void box() {
        int x0 = 4, x1 = 13, z0 = 59, z1 = 77;
        v.walls(x0, G + 8, z0, x1, G + 12, z1, B.mix("dark_oak_planks"), seed);
        v.fill(x0 + 1, G + 7, z0 + 1, x1, G + 7, z1 - 1, "red_wool");
        v.fill(x1, G + 8, z0 + 1, x1, G + 8, z1 - 1, "dark_oak_planks"); v.fill(x1, G + 9, z0 + 1, x1, G + 11, z1 - 1, "gray_stained_glass");
        v.fill(14, G + 8, z0, 14, G + 11, z1, B.AIR); v.fill(14, G + 8, z0, 14, G + 8, z1, "andesite_wall");
        for (int z : new int[]{z0, z1}) { v.fill(8, G + 8, z, 9, G + 10, z, B.AIR); a.rooms.keepOpen(8, z); a.rooms.keepOpen(9, z); }
        for (int z = z0 + 2; z < z1 - 1; z += 2) { a.rooms.chair(x1 - 1, G + 8, z, Direction.EAST); if (z % 4 == 1) a.rooms.chair(x1 - 3, G + 8, z, Direction.EAST); }
        for (int z = z0 + 5; z < z1 - 4; z++) v.set(x0 + 2, G + 8, z, "polished_blackstone");
        a.rooms.loot(x0 + 1, G + 8, z0 + 7, "bank"); a.rooms.loot(x0 + 1, G + 8, z0 + 9, "kitchen"); a.rooms.loot(x0 + 1, G + 8, z1 - 7, "bank"); a.rooms.loot(x1 - 1, G + 8, z0 + 1, "police");
        a.rooms.sofa(x0 + 1, G + 8, z1 - 2, Direction.EAST);
        for (int z = z0 + 4; z < z1; z += 6) v.set(8, G + 12, z, "createdeco:yellow_brass_lamp[facing=down,lit=false]|lantern[hanging=true]");
    }

    private void pitch(Theme th) {
        int x0 = 28, x1 = 75, z0 = 29, z1 = 108, mx = (x0 + x1) / 2, mz = (z0 + z1) / 2;
        for (int z = 25; z < D - 25; z++) for (int x = 25; x < W - 25; x++) {
            if (in(x, z) < 26) continue;
            boolean line = (x == x0 || x == x1) && z >= z0 && z <= z1 || (z == z0 || z == z1 || z == mz) && x >= x0 && x <= x1 || Math.abs(Math.hypot(x - mx - .5, z - mz) - 9) < .5
                    || Math.abs(x - mx - .5) == 14.5 && (z > z0 && z < z0 + 12 || z < z1 && z > z1 - 12) || Math.abs(x - mx - .5) < 15 && (z == z0 + 12 || z == z1 - 12);
            double n = Noise.fbm(seed ^ 5, x * .07, z * .07), k = r.d();
            if (line && k < .72) { v.set(x, G, z, "white_concrete_powder"); continue; }
            if (n > .64 && k < .6) v.set(x, G, z, k < .3 ? "coarse_dirt" : "rooted_dirt");
            k = r.d() / (th == Theme.DRY ? .3 : 1);
            if (k < .5) v.set(x, G + 1, z, "short_grass");
            else if (k < .72) { v.set(x, G + 1, z, "tall_grass[half=lower]"); v.set(x, G + 2, z, "tall_grass[half=upper]"); }
            else if (k < .78) v.set(x, G + 1, z, "fern");
            else if (k < .8) v.set(x, G + 1, z, r.pick("oak_leaves[persistent=true]", "azalea", "poppy", "dandelion"));
        }
        for (int z : new int[]{z0, z1}) { // porterías; una, torcida
            int b = z == z0 ? -1 : 1;
            for (int x = mx - 4; x <= mx + 5; x++) { boolean post = x == mx - 4 || x == mx + 5; v.set(x, G + 4, z, "smooth_quartz"); for (int y = 1; y < 4; y++) { v.set(x, G + y, z, post ? "smooth_quartz" : "air"); if (z == z0 || r.chance(.5)) v.set(x, G + y, z + 2 * b, "white_stained_glass_pane"); } }
        }
        for (int q = -1; q <= 1; q += 2) { // banquillos
            int c = D / 2 + q * 12;
            v.fill(26, G + 1, c - 4, 26, G + 3, c + 4, "light_blue_stained_glass"); v.fill(26, G + 3, c - 4, 28, G + 3, c + 4, "light_blue_stained_glass"); v.fill(27, G + 1, c - 4, 28, G + 2, c + 4, B.AIR);
            for (int z = c - 3; z <= c + 3; z++) if (r.chance(.85)) v.set(27, G + 1, z, "oak_stairs[facing=west]");
            a.rooms.loot(27, G + 1, c + 4, "medicine");
        }
        // campo de evacuación sobre el césped, con tiendas de hospital y un helicóptero que no llegó a salir
        Vox camp = Civic.camp(r.fork(3), 34, 32, th);
        v.fill(35, G + 1, 50, 68, G + 13, 81, B.AIR);
        v.paste(camp, 35, 0, 50);
        for (int k = 0; k < 3; k++) {
            int x = 31 + k * 15, z = 35;
            v.fill(x, G + 1, z, x + 9, G + 4, z + 9, B.AIR); v.fill(x, G, z, x + 9, G, z + 9, "white_concrete_powder");
            for (int q = 0; q < 10; q++) for (int y = 1; y <= 4; y++) for (int o = 0; o < 10; o++) { boolean skin = y == 4 && o > 0 && o < 9 || y < 4 && (o == 0 || o == 9); if (skin && r.chance(.94)) v.set(x + o, G + y, z + q, y == 4 && Math.abs(o - 4.5) < 1 && q > 2 && q < 7 || y == 4 && q > 3 && q < 6 && o > 2 && o < 7 ? "red_wool" : "white_wool"); }
            String c = a.rooms.color; a.rooms.color = "white";
            for (int q = 1; q < 9; q += 3) { a.rooms.bed(x + 1, G + 1, z + q, Direction.WEST); a.rooms.bed(x + 8, G + 1, z + q, Direction.EAST); }
            a.rooms.color = c;
            a.rooms.loot(x + 4, G + 1, z + 8, k == 1 ? "hospital" : "medicine"); if (k == 1) a.rooms.spawner(x + 5, G + 1, z + 4, Mobs.Kind.WALKERS);
        }
        Vox h = Wrecks.heli(r.fork(4), 24, 20);
        v.paste(h, 40, G - h.g, 86);
        for (int k = 0; k < 9; k++) { int x = r.i(30, 72), z = r.i(84, 104); if (v.empty(x, G + 1, z)) { v.set(x, G + 1, z, k < 5 ? "createdeco:green_shipping_container|smooth_stone" : "create:cardboard_block|composter"); if (k == 0) a.rooms.loot(x, G + 1, z, "military"); } }
    }

    /** Marcador, colgado del borde norte de la cubierta. */
    private void board() {
        int x0 = 38, x1 = 65;
        v.fill(x0 - 1, G + 27, 14, x1 + 1, G + 28, 17, "createdeco:industrial_iron_hull|iron_block");
        v.fill(x0, G + 19, 16, x1, G + 27, 16, "black_concrete");
        for (int x : new int[]{x0 - 1, x1 + 1}) v.fill(x, G + 19, 16, x, G + 27, 16, "createdeco:industrial_iron_hull|iron_block");
        String n = r.i(5) + "-" + r.i(5);
        Glyphs.put(v, r, (x0 + x1) / 2 - 5, G + 20, 17, Direction.SOUTH, n, "yellow_concrete", .08);
    }

    /** Torres de luz en las cuatro esquinas: una cayó sobre la grada noreste y otra está partida. */
    private void lights() {
        for (int k = 0; k < 4; k++) {
            boolean e = k == 1 || k == 2, s = k > 1;
            int x = e ? W - 8 : 5, z = s ? D - 8 : 5, top = k == 1 ? 6 : k == 3 ? 24 : 40;
            for (int y = 1; y <= top; y++) for (int p = 0; p < 3; p++) for (int q = 0; q < 3; q++) if (p != 1 && q != 1) v.set(x + p, G + y, z + q, "polished_andesite"); else if (y % 5 == 0 && (p != 1 || q != 1)) v.set(x + p, G + y, z + q, "iron_bars"); else if (p != 1 || q != 1) { if ((y + p + q) % 5 == 2) v.set(x + p, G + y, z + q, "iron_bars"); }
            v.fill(x - 1, G, z - 1, x + 3, G + 1, z + 3, "smooth_stone");
            if (top > 30) for (int p = -3; p <= 5; p++) for (int y = 36; y <= 41; y++) v.set(x + p, G + y, z + (s ? -1 : 3), (p + y) % 2 == 0 ? "white_stained_glass" : "createdeco:industrial_iron_hull|iron_block");
        }
    }

    private void ruin(double decay) {
        // la esquina noreste se vino abajo, con la torre de luz encima
        double cx = 88, cz = 15;
        for (int z = 0; z < 52; z++) for (int x = W - 52; x < W; x++) {
            double d = Math.hypot(x - cx, z - cz) / 24, lim = d * d * 30 + Noise.n2(seed ^ 3, x * .3, z * .3) * 7 - 1;
            if (d > 1.1 || x > 94 && z < 9) continue;
            for (int y = Math.max(1, (int) lim); y < H - G; y++) if (!v.empty(x, G + y, z)) v.set(x, G + y, z, B.AIR);
        }
        Finish.rubble(v, r, 86, 18, 15, 7, B.mix("light_gray_concrete*4,cobblestone*4,andesite*2,smooth_stone*2,gravel,iron_bars"));
        for (int k = 0; k < 34; k++) { // la torre caída, tumbada hacia el césped
            int x = 95 - k * 7 / 10, z = 8 + k * 7 / 10, y = 0;
            for (int q = H - 3; q > 0 && y == 0; q--) if (v.solid(x, q, z)) y = q + 1;
            y = Math.max(y, G + Math.max(1, 9 - k / 4));
            for (int p = 0; p < 2; p++) for (int q = 0; q < 2; q++) if ((k + p + q) % 5 != 0) v.set(x + p, y + q, z, q == 0 ? "polished_andesite" : "iron_bars");
        }
    }
}
