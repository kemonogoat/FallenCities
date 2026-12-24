package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.plan.Big;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;

/** Parque de atracciones de Prípiat, 139 x 76 con el frente al norte: la noria amarilla, los autos de choque, las barcas y las sillas voladoras. */
public final class PripyatPark {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    /** Hierro oxidado, fino y grueso. */
    private static final String ROD = "mangrove_fence", BEAM = "mangrove_planks", YELLOW = "yellow_terracotta";

    private PripyatPark() {}

    public static List<Big.Piece> pieces() {
        List<Big.Piece> l = new ArrayList<>();
        l.add(new Big.Piece(46, 28, WW, WD, 0, (r, k, t) -> { Map<Integer, Integer> m = new HashMap<>(); return tidy(finish(wheel(r, m), r, k, t, .2), m); }));
        l.add(new Big.Piece(8, 12, 26, 18, 0, (r, k, t) -> rim(finish(cars(r), r, k, t, .7), r)));
        l.add(new Big.Piece(12, 46, 22, 11, 0, (r, k, t) -> finish(boats(r), r, k, t, .5)));
        l.add(new Big.Piece(106, 14, 17, 17, 0, (r, k, t) -> finish(chairs(r), r, k, t, .4)));
        l.add(new Big.Piece(62, 6, 7, 6, 0, (r, k, t) -> finish(booth(r, "trash"), r, k, t, 1)));
        l.add(new Big.Piece(104, 48, 17, 7, 0, (r, k, t) -> finish(gallery(r), r, k, t, 1)));
        int[][] g = {{0, 0, 40, 9}, {82, 0, 52, 11}, {0, 60, 60, 16}, {92, 58, 46, 18}, {96, 33, 40, 12}, {0, 32, 40, 11}, {0, 11, 7, 48}, {126, 11, 13, 46}};
        for (int[] q : g) l.add(new Big.Piece(q[0], q[1], q[2], q[3], 0, (r, k, t) -> grove(r, q[2], q[3], .8)));
        return List.copyOf(l);
    }

    private static Vox finish(Vox v, Rand r, double decay, Theme th, double green) {
        Finish.last(v, r, decay, th, false, .5 + decay * .4, green * (.4 + decay * .5) * FCConfig.GREEN.get());
        return v;
    }

    /** Arboleda: árboles sueltos en una rejilla irregular, sin tocar el suelo entre ellos. */
    static Vox grove(Rand r, int w, int d, double p) {
        Vox v = new Vox(w, 18, d, 0);
        for (int z = 0; z + 5 <= d; z += 5) for (int x = 0; x + 5 <= w; x += 5) if (r.chance(p * Math.min(1.2, FCConfig.GREEN.get())))
            v.paste(PripyatProps.tree(r), Math.min(w - 5, x + r.i(0, 1)), 0, Math.min(d - 5, z + r.i(0, 1)));
        return v;
    }

    /* ---------- noria ---------- */

    private static final int WW = 47, WD = 21, R = 17, HUB = 24, CABINS = 14;

    /** Noria de catorce cabinas: dos aros finos y oxidados con sus radios, y entre ellos las cabinas redondas con toldo amarillo. */
    static Vox wheel(Rand r, Map<Integer, Integer> links) {
        int g = 1, cx = WW / 2, cz = WD / 2, hy = g + HUB;
        Vox v = new Vox(WW, hy + R + 4, WD, g);
        // solera y andén, con escalones a los dos lados
        v.fill(cx - 13, g, cz - 8, cx + 13, g, cz + 8, B.mix("smooth_stone*5,andesite*2,stone,cracked_stone_bricks"), 7);
        v.fill(cx - 6, g + 1, cz - 5, cx + 6, g + 1, cz + 5, B.mix("light_gray_concrete*4,smooth_stone"), 7);
        for (int x = cx - 2; x <= cx + 2; x++) { v.set(x, g + 1, cz - 6, "stone_brick_stairs[facing=south]"); v.set(x, g + 1, cz + 6, "stone_brick_stairs[facing=north]"); }
        for (int s = -1; s <= 1; s += 2) {
            int z = cz + 3 * s;
            // aro doble y radios
            ring(v, links, cx, hy, z, R);
            ring(v, links, cx, hy, z, R - 6);
            for (int k = 0; k < 8; k++) { // ocho radios: rectos o en diagonal exacta, sin quiebros
                double a = Math.toRadians(k * 45);
                rod(v, links, cx + Math.cos(a) * 2, hy + Math.sin(a) * 2, cx + Math.cos(a) * R, hy + Math.sin(a) * R, z);
            }
            for (int x = -2; x <= 2; x++) for (int y = -2; y <= 2; y++) if (Math.abs(x) + Math.abs(y) < 4) v.set(cx + x, hy + y, z, Math.abs(x) + Math.abs(y) < 2 ? "polished_blackstone" : BEAM);
            // patas en A, por fuera de los aros
            for (int side = -1; side <= 1; side += 2) {
                leg(v, cx, hy, cx + 11 * side, g + 1, cz + 6 * s);
                v.fill(cx + 11 * side - 1, g, cz + 6 * s - 1, cx + 11 * side + 1, g + 1, cz + 6 * s + 1, "light_gray_concrete");
            }
            for (int x = cx - 5; x <= cx + 5; x++) if (v.empty(x, g + 13, cz + 6 * s)) v.set(x, g + 13, cz + 6 * s, BEAM); // travesaño
        }
        v.fill(cx, hy, cz - 7, cx, hy, cz + 7, "polished_blackstone"); // eje
        v.fill(cx - 1, hy - 1, cz - 7, cx + 1, hy + 1, cz - 7, BEAM);
        v.fill(cx - 1, hy - 1, cz + 7, cx + 1, hy + 1, cz + 7, BEAM);
        for (int k = 0; k < CABINS; k++) {
            double a = Math.toRadians(-90 + k * 360. / CABINS);
            cabin(v, r, (int) Math.round(cx + Math.cos(a) * R), (int) Math.round(hy + Math.sin(a) * R), cz, k == 0);
        }
        // cuadro de mandos
        v.set(cx + 5, g + 2, cz - 4, "iron_block"); v.set(cx + 5, g + 3, cz - 4, "lever[face=floor,facing=north]");
        new Rooms(v, r).loot(cx + 6, g + 2, cz - 4, "trash", Direction.UP);
        return v;
    }

    /** Pone la valla y anota de qué lado se une a la anterior: así cada barra solo se une consigo misma. */
    private static int[] bar(Vox v, Map<Integer, Integer> links, int[] from, int x, int y, int z) {
        if (v.empty(x, y, z)) v.set(x, y, z, ROD);
        if (from != null && from[1] == y && from[0] != x) {
            links.merge(v.i(from[0], y, z), x > from[0] ? 1 : 2, (a, b) -> a | b);
            links.merge(v.i(x, y, z), x > from[0] ? 2 : 1, (a, b) -> a | b);
        } else links.merge(v.i(x, y, z), 0, (a, b) -> a | b);
        return new int[]{x, y};
    }

    private static int[] step(Vox v, Map<Integer, Integer> links, int[] p, int x, int y, int z) {
        if (p != null && p[0] == x && p[1] == y) return p;
        if (p != null && p[0] != x && p[1] != y) p = bar(v, links, p, x, p[1], z); // sin saltos en diagonal
        return bar(v, links, p, x, y, z);
    }

    private static void ring(Vox v, Map<Integer, Integer> links, int cx, int cy, int z, int rad) {
        int[] p = null;
        for (int k = 0; k <= rad * 10; k++) { double a = Math.PI * 2 * k / (rad * 10); p = step(v, links, p, (int) Math.round(cx + Math.cos(a) * rad), (int) Math.round(cy + Math.sin(a) * rad), z); }
    }

    private static void rod(Vox v, Map<Integer, Integer> links, double x0, double y0, double x1, double y1, int z) {
        int n = (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        int[] p = null;
        for (int k = 0; k <= n; k++) p = step(v, links, p, (int) Math.round(x0 + (x1 - x0) * k / n), (int) Math.round(y0 + (y1 - y0) * k / n), z);
    }

    /** Suelta las vallas de aros y radios que solo son vecinas. */
    private static Vox tidy(Vox v, Map<Integer, Integer> links) {
        links.forEach((i, m) -> {
            int x = i % v.sx, z = i / v.sx % v.sz, y = i / v.sx / v.sz;
            var s = v.get(x, y, z);
            if (s != null && s.is(net.minecraft.world.level.block.Blocks.MANGROVE_FENCE)) v.set(x, y, z, ROD + "[east=" + ((m & 1) != 0) + ",west=" + ((m & 2) != 0) + "]");
        });
        return v;
    }

    private static void leg(Vox v, int x0, int y0, int x1, int y1, int z) {
        int n = y0 - y1;
        for (int k = 0; k <= n; k++) {
            int x = Math.round(x0 + (x1 - x0) * (float) k / n);
            v.set(x, y0 - k, z, BEAM);
            v.set(x + (x1 > x0 ? 1 : -1), y0 - k, z, BEAM);
        }
    }

    /** Cabina de cinco de ancho colgada del punto (x, y): toldo festoneado, hueco con asientos y cuenco amarillo. */
    private static void cabin(Vox v, Rand r, int x, int y, int z, boolean low) {
        v.fill(x, y, z - 3, x, y, z + 3, BEAM); // barra de la que cuelga, de aro a aro
        for (int a = -2; a <= 2; a++) for (int c = -2; c <= 2; c++) {
            boolean corner = Math.abs(a) == 2 && Math.abs(c) == 2, edge = Math.max(Math.abs(a), Math.abs(c)) == 2;
            if (corner) continue;
            v.set(x + a, y - 1, z + c, edge ? (a + c & 1) == 0 ? "yellow_concrete" : YELLOW : "smooth_sandstone");
            if (edge && (Math.abs(a) == 1 || Math.abs(c) == 1)) { v.set(x + a, y - 2, z + c, a == 0 || c == 0 ? null : ROD); v.set(x + a, y - 3, z + c, ROD); if (Math.abs(a) == 1 && Math.abs(c) == 2) { v.set(x + a, y - 2, z + c, ROD); } }
            v.set(x + a, y - 4, z + c, edge ? "yellow_concrete" : YELLOW);
            if (!edge) v.set(x + a, y - 5, z + c, YELLOW);
        }
        // asientos a los lados y paso libre por delante y por detrás
        v.set(x - 1, y - 3, z, B.f("birch_stairs", W)); v.set(x + 1, y - 3, z, B.f("birch_stairs", E));
        for (int c = -2; c <= 2; c++) { v.set(x, y - 2, z + c, B.AIR); v.set(x, y - 3, z + c, B.AIR); }
        if (!low && r.chance(.3)) v.set(x, y - 3, z, "moss_carpet");
    }

    /* ---------- lo demás ---------- */

    /** Autos de choque: pista de chapa bajo un armazón sin techo, y los coches parados donde los dejaron. */
    static Vox cars(Rand r) {
        int g = 1, w = 26, d = 18;
        Vox v = new Vox(w, 13, d, g);
        v.fill(1, g, 1, w - 2, g + 1, d - 2, "smooth_stone");
        v.fill(3, g + 1, 3, w - 4, g + 1, d - 4, B.mix("polished_andesite*6,gray_concrete*2,light_gray_concrete,iron_block"), r.i(999));
        for (int x = 2; x <= w - 3; x++) for (int z : new int[]{2, d - 3}) if (x < w / 2 - 2 || x > w / 2 + 1) v.set(x, g + 2, z, "polished_andesite_slab");
        for (int z = 3; z <= d - 4; z++) for (int x : new int[]{2, w - 3}) v.set(x, g + 2, z, "polished_andesite_slab");
        for (int x = w / 2 - 2; x <= w / 2 + 1; x++) { v.set(x, g + 1, 0, "stone_brick_stairs[facing=south]"); v.set(x, g + 1, d - 1, "stone_brick_stairs[facing=north]"); }
        // postes y vigas; de la cubierta queda la mitad
        for (int x : new int[]{1, 9, 16, w - 2}) for (int z : new int[]{1, d - 2}) v.fill(x, g + 2, z, x, g + 7, z, x == 1 || x == 16 ? "white_concrete" : "light_gray_concrete");
        for (int z = 1; z <= d - 2; z++) for (int x = 1; x <= w - 2; x++) {
            boolean rim = z == 1 || z == d - 2 || x == 1 || x == w - 2;
            if (rim) { v.set(x, g + 8, z, "light_gray_concrete"); continue; }
            if (x == 9 || x == 16 || z % 5 == 1) v.set(x, g + 8, z, BEAM);
            else if (r.chance(.12)) v.set(x, g + 8, z, "iron_bars");
        }
        String[] c = {"red_concrete", "yellow_concrete", "blue_concrete", "orange_concrete", "white_concrete", "red_concrete", "blue_concrete"};
        int[][] at = {{4, 4}, {8, 9}, {14, 4}, {19, 5}, {5, 11}, {13, 11}, {20, 11}};
        for (int k = 0; k < c.length; k++) car(v, r, at[k][0] + r.i(0, 1), g + 2, at[k][1] + r.i(0, 1), c[k], g + 8);
        return v;
    }

    /** Cenefa roja y blanca del techo, después del desgaste: le faltan trozos y ha perdido color, pero no cría hierba. */
    private static Vox rim(Vox v, Rand r) {
        for (int z = 1; z <= v.sz - 2; z++) for (int x = 1; x <= v.sx - 2; x++) {
            if (z != 1 && z != v.sz - 2 && x != 1 && x != v.sx - 2) continue;
            boolean red = (z == 1 || z == v.sz - 2 ? x : z) / 3 % 2 == 0;
            v.set(x, v.g + 8, z, r.chance(.07) ? "iron_bars" : red ? r.pick("red_concrete", "red_concrete", "red_terracotta") : r.pick("white_concrete", "white_concrete", "white_terracotta"));
            for (int y = v.g + 9; y < v.sy; y++) v.set(x, y, z, B.AIR);
        }
        return v;
    }

    /** Auto de choque de 2 x 3 con parachoques negro y su barra hasta la rejilla del techo. */
    private static void car(Vox v, Rand r, int x, int y, int z, String c, int roof) {
        Vox q = new Vox(2, 5, 3, 0);
        q.fill(0, 0, 0, 1, 0, 2, c);
        q.set(0, 0, 0, "polished_blackstone_stairs[facing=south]"); q.set(1, 0, 0, "polished_blackstone_stairs[facing=south]");
        q.set(0, 0, 1, "spruce_stairs[facing=south]"); q.set(1, 0, 1, "spruce_stairs[facing=south]");
        q.set(r.i(2), 1, 2, "lightning_rod");
        v.paste(q.facing(r.pick(N, S, N)), x, y, z);
    }

    /** Barcas columpio: cuatro en fila colgadas de un armazón en A. */
    static Vox boats(Rand r) {
        int g = 1, w = 22, d = 11, top = g + 8;
        Vox v = new Vox(w, 12, d, g);
        v.fill(1, g, 1, w - 2, g, d - 2, B.mix("smooth_stone*4,andesite,gravel"), 3);
        for (int x = 1; x <= w - 2; x += 5) for (int s = -1; s <= 1; s += 2) for (int k = 0; k <= 7; k++) { v.set(x, top - k, 5 + s * (k + 1) / 2, k < 7 ? BEAM : "light_gray_concrete"); v.set(x, top - k, 5 + s * (k / 2), BEAM); }
        v.fill(1, top + 1, 5, w - 2, top + 1, 5, BEAM);
        String[] c = {"red", "yellow", "light_blue", "green"};
        for (int k = 0; k < 4; k++) {
            int x = 3 + k * 5, y = r.chance(.25) ? g + 1 : g + 2;
            for (int z = 3; z <= 7; z++) for (int q = 0; q < 2; q++) v.set(x + q, y, z, z == 3 || z == 7 ? B.f("birch_stairs[half=top]", z == 3 ? S : N) : B.s(c[k] + "_terracotta"));
            for (int q = 0; q < 2; q++) { v.set(x + q, y + 1, 3, "birch_slab"); v.set(x + q, y + 1, 7, "birch_slab"); }
            for (int z = 4; z <= 6; z += 2) if (y == g + 2) { v.fill(x, y + 1, z, x, top, z, "chain"); }
            v.set(x, top + 1, 4, BEAM); v.set(x, top + 1, 6, BEAM);
        }
        return v;
    }

    /** Sillas voladoras: poste, sombrilla de colores y asientos colgando de cadenas. */
    static Vox chairs(Rand r) {
        int g = 1, c = 8;
        Vox v = new Vox(17, 15, 17, g);
        for (int z = 0; z < 17; z++) for (int x = 0; x < 17; x++) {
            double d = Math.hypot(x - c, z - c);
            if (d < 8.2) v.set(x, g, z, d > 7 ? "stone_bricks" : (x * 7 + z * 3) % 5 == 0 ? "andesite" : "smooth_stone");
            if (d < 2.3) v.set(x, g + 1, z, "light_gray_concrete");
            if (d < 6.4) { double a = Math.atan2(z - c, x - c); v.set(x, g + 10, z, Math.floorMod((int) Math.floor(a / Math.PI * 6), 2) == 0 ? "red_terracotta" : "yellow_terracotta"); }
            if (d < 3) v.set(x, g + 11, z, "yellow_terracotta");
            if (d > 5.6 && d < 6.6) v.set(x, g + 9, z, "white_terracotta");
        }
        v.fill(c - 1, g + 2, c - 1, c + 1, g + 3, c + 1, "red_terracotta");
        v.fill(c, g + 2, c, c, g + 12, c, "white_concrete");
        v.set(c, g + 13, c, "lightning_rod");
        for (int k = 0; k < 12; k++) {
            double a = Math.PI * 2 * k / 12;
            int x = (int) Math.round(c + Math.cos(a) * 5), z = (int) Math.round(c + Math.sin(a) * 5);
            if (r.chance(.2)) { v.set(x, g + 9, z, "chain"); continue; } // la silla se soltó
            v.fill(x, g + 3, z, x, g + 9, z, "chain");
            v.set(x, g + 2, z, B.f(r.pick("birch_stairs", "mangrove_stairs"), Math.abs(x - c) > Math.abs(z - c) ? x > c ? E : W : z > c ? S : N));
        }
        return v;
    }

    /** Taquilla. */
    static Vox booth(Rand r, String loot) {
        int g = 1;
        Vox v = new Vox(7, 7, 6, g);
        v.fill(1, g, 1, 5, g, 4, "smooth_stone");
        v.walls(1, g + 1, 1, 5, g + 3, 4, B.mix("white_terracotta*3,light_blue_terracotta"), 5);
        v.fill(2, g + 1, 2, 4, g + 3, 3, B.AIR);
        v.fill(2, g + 2, 1, 4, g + 2, 1, B.AIR);
        v.fill(0, g + 4, 0, 6, g + 4, 5, "smooth_stone_slab");
        v.fill(1, g + 4, 1, 5, g + 4, 4, "light_gray_concrete");
        v.door(5, g + 1, 2, "spruce_door", E, true, false);
        Rooms q = new Rooms(v, r);
        q.loot(2, g + 1, 2, loot, S); q.loot(3, g + 1, 2, "office", Direction.UP);
        return v;
    }

    /** Barraca de tiro al blanco. */
    static Vox gallery(Rand r) {
        int g = 1;
        Vox v = new Vox(17, 8, 7, g);
        v.fill(1, g, 1, 15, g, 5, "spruce_planks");
        v.walls(1, g + 1, 1, 15, g + 4, 5, B.mix("light_blue_terracotta*4,white_terracotta"), 5);
        v.fill(2, g + 1, 2, 14, g + 4, 4, B.AIR);
        v.fill(3, g + 2, 1, 13, g + 3, 1, B.AIR);
        v.fill(3, g + 1, 1, 13, g + 1, 1, "spruce_planks");
        v.fill(0, g + 5, 0, 16, g + 5, 6, B.mix("spruce_planks*3,mangrove_planks"), 5);
        for (int x = 3; x <= 13; x += 2) if (r.chance(.75)) v.set(x, g + 2, 4, "target");
        v.fill(3, g + 1, 4, 13, g + 1, 4, "spruce_planks");
        v.door(15, g + 1, 3, "spruce_door", E, true, false);
        Rooms q = new Rooms(v, r);
        q.loot(2, g + 1, 2, "trash", Direction.UP); q.loot(2, g + 1, 4, "storage", Direction.UP);
        return v;
    }
}
