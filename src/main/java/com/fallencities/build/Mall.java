package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.plan.Big;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * Centro comercial de 88 x 104 con el frente al norte: tres plantas (0, 6 y 12) alrededor de un patio con claraboya, aparcamiento
 * debajo y muelle de carga detrás. Es simétrico: lo del ala este está en 87 - x.
 */
public final class Mall {
    private static final int W = 88, D = 104, G = 7, H = 35, BACK = 93;
    /** Patio abierto a las tres plantas. */
    private static final int X0 = 36, X1 = 51, Z0 = 16, Z1 = 74;
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, WE = Direction.WEST;
    private static final B.Mix WALL = B.mix("white_concrete*9,light_gray_concrete*5,smooth_stone*2,diorite"), FLOOR = B.mix("polished_diorite*9,smooth_stone*6,polished_andesite*2,cracked_stone_bricks"), BASE = B.mix("gray_concrete*9,gray_concrete_powder*3,stone,tuff"), IN = B.mix("light_gray_concrete*6,white_concrete*4,smooth_stone");
    private static final String STEEL = "gray_concrete";

    public static List<Big.Piece> pieces() { return List.of(new Big.Piece(0, 0, W, D, 0, (r, decay, t) -> new Mall(r).make(decay, t))); }

    private final Vox v = new Vox(W, H, D, G);
    private final Rand r;
    private final Arch a;
    private final long seed;
    private final String tone;

    private Mall(Rand r) { this.r = r; a = new Arch(v, r); seed = r.next(); tone = r.pick("red", "blue", "orange", "cyan", "lime") + "_concrete"; }

    private void box(int x0, int y0, int z0, int x1, int y1, int z1, String b) { v.fill(x0, G + y0, z0, x1, G + y1, z1, b); }

    private void box(int x0, int y0, int z0, int x1, int y1, int z1, B.Mix b) { v.fill(x0, G + y0, z0, x1, G + y1, z1, b, seed); }

    /** Lo mismo en las dos alas. */
    private void both(int x0, int y0, int z0, int x1, int y1, int z1, String b) { box(x0, y0, z0, x1, y1, z1, b); box(W - 1 - x1, y0, z0, W - 1 - x0, y1, z1, b); }

    private void both(int x0, int y0, int z0, int x1, int y1, int z1, B.Mix b) { box(x0, y0, z0, x1, y1, z1, b); box(W - 1 - x1, y0, z0, W - 1 - x0, y1, z1, b); }

    private Vox make(double decay, Theme th) {
        shell();
        wings();
        back();
        court();
        cinema();
        climbs();
        atrium();
        garage();
        dock();
        front();
        Finish.pillars(v, r);
        mobs();
        // un trozo de cubierta cayó sobre la zona de comidas y atravesó el suelo
        Finish.blast(v, r, 20, G + 14, 33, 5 + 2 * decay);
        Finish.blast(v, r, 20, G + 18, 33, 6);
        for (int k = 0; k < 60; k++) { int x = 20 + r.i(-6, 6), z = 33 + r.i(-6, 6), y = G + 11; while (y > G + 1 && v.empty(x, y - 1, z)) y--; if (v.empty(x, y, z)) v.set(x, y, z, r.pick("cobblestone", "light_gray_concrete", "andesite", "gravel", "cobblestone_slab")); }
        Finish.last(v, r, decay, th, true, .4 + decay * .5, (.35 + decay * .55) * FCConfig.GREEN.get());
        // el deterioro no deja cascotes en las escaleras mecánicas ni cristales sueltos en vez de barandillas
        escalators(); rails(); Finish.connect(v);
        return v;
    }

    private void shell() {
        box(0, -7, 3, W - 1, -7, BACK, "stone");
        box(0, -6, 3, W - 1, 18, BACK, "air");
        v.walls(0, G - 6, 3, W - 1, G, BACK, B.mix("stone_bricks*6,light_gray_concrete*3,cracked_stone_bricks"), seed);
        v.walls(0, G + 1, 3, W - 1, G + 18, BACK, WALL, seed);
        box(1, -6, 4, W - 2, -6, BACK - 1, BASE);
        for (int f = 0; f < 3; f++) box(1, f * 6, 4, W - 2, f * 6, BACK - 1, FLOOR);
        box(1, 18, 4, W - 2, 18, BACK - 1, B.mix("smooth_stone*6,light_gray_concrete*3,gravel,stone"));
        for (int f = 1; f < 4; f++) box(X0, f * 6, Z0, X1, f * 6, Z1, "air");
        v.walls(0, G + 19, 3, W - 1, G + 19, BACK, B.mix(tone), seed);
        // fachadas laterales: pilastras, banda de color y ventanas altas en los pasillos de servicio
        for (int z = 6; z < BACK; z++) for (int x : new int[]{0, W - 1}) for (int f = 0; f < 3; f++) {
            if (z % 8 == 6) v.set(x, G + f * 6 + 3, z, "polished_andesite");
            else if (z % 8 > 1 && z % 8 < 5 && z < 80) { v.set(x, G + f * 6 + 3, z, "light_gray_stained_glass"); v.set(x, G + f * 6 + 4, z, "light_gray_stained_glass"); }
            v.set(x, G + f * 6 + 6, z, tone);
        }
        for (int k = 0; k < 9; k++) { // máquinas de la azotea
            int x = k % 2 == 0 ? r.i(4, 26) : r.i(58, 80), z = r.i(8, 48);
            box(x, 19, z, x + 3, 20, z + 2, "createdeco:industrial_iron_sheet_metal|smooth_stone"); box(x + 1, 21, z + 1, x + 2, 21, z + 1, "iron_bars");
        }
    }

    /** Tiendas de las alas: el escaparate da al patio y la trastienda al pasillo de servicio. */
    private void wings() {
        both(6, 1, 15, 6, 11, 78, IN); both(6, 13, 15, 6, 17, 53, "air");
        java.util.List<String[]> l = new java.util.ArrayList<>(List.of(Urban.SHOPS));
        for (int i = l.size() - 1; i > 0; i--) java.util.Collections.swap(l, i, r.i(i + 1));
        int k = 0;
        for (int f = 0; f < 3; f++) for (int q = 0; q < (f == 2 ? 3 : 5); q++) for (int s = f == 2 ? 1 : 0; s < 2; s++) {
            String[] o = l.get(k++ % l.size());
            Vox t = shop(o[0], o[1], o[2]);
            v.paste(t.facing(s == 0 ? E : WE), s == 0 ? 6 : 57, G + f * 6 + 1, 14 + q * 13);
        }
        both(1, 1, 79, 30, 11, 79, IN);
        // pasillos de servicio, hasta las esquinas de delante y los almacenes de detrás
        for (int f = 0; f < 2; f++) { both(1, f * 6 + 1, 14, 5, f * 6 + 5, 14, IN); both(4, f * 6 + 1, 14, 5, f * 6 + 3, 14, "air"); both(4, f * 6 + 1, 79, 5, f * 6 + 3, 79, "air"); }
        // esquinas de delante
        String[][] use = {{"bank", "diner"}, {"armory", "bookshop"}, {"office", "ward"}};
        for (int f = 0; f < 3; f++) for (int s = 0; s < 2; s++) {
            int y = f * 6, x0 = s == 0 ? 1 : 58, wall = s == 0 ? 30 : 57;
            box(wall, y + 1, 4, wall, y + 5, 14, IN); box(wall, y + 1, 8, wall, y + 3, 9, "air");
            if (f == 2) { box(x0, y + 1, 14, x0 + 28, y + 5, 14, IN); if (s == 0) box(4, y + 1, 14, 5, y + 3, 14, "air"); else box(82, y + 1, 14, 83, y + 3, 14, "air"); }
            for (int z = 8; z < 10; z++) a.rooms.keepOpen(wall, z);
            for (int x : s == 0 ? new int[]{4, 5} : new int[]{82, 83}) a.rooms.keepOpen(x, 14);
            a.rooms.furnish(use[f][s], x0, 4, x0 + 28, 13, G + y + 1, 5);
        }
    }

    /** Tienda suelta con el escaparate al norte: 14 de ancho con sus dos paredes, 17 de sala y 6 de trastienda. */
    private Vox shop(String type, String name, String color) {
        Vox t = new Vox(14, 5, 25, 0);
        Arch b = new Arch(t, r);
        b.rooms.mess = .6;
        t.fill(0, 0, 0, 13, 4, 24, B.AIR);
        t.walls(0, 0, 0, 13, 4, 24, IN, seed); t.fill(1, 0, 17, 12, 4, 17, IN, seed);
        // las medidas de furnish cuentan con suelo debajo: se monta sobre una capa que luego no se copia
        Vox u = new Vox(14, 6, 25, 0);
        Rooms m = new Rooms(u, r);
        m.mess = .6;
        u.fill(0, 0, 0, 13, 0, 24, "stone"); u.paste(t, 0, 1, 0);
        boolean shut = r.chance(.18);
        u.fill(1, 1, 0, 12, 3, 0, shut ? "iron_bars" : "glass"); u.fill(1, 4, 0, 12, 5, 0, color.contains(":") || B.exists("minecraft:" + color) ? color : color + "_concrete");
        u.fill(6, 1, 0, 7, 3, 0, B.AIR); u.fill(8, 1, 17, 9, 3, 17, B.AIR); u.fill(6, 1, 24, 7, 3, 24, B.AIR);
        for (int q = 0; q < 2; q++) { m.keepOpen(6 + q, 0); m.keepOpen(8 + q, 17); m.keepOpen(6 + q, 24); }
        m.furnish(type, 1, 1, 12, 16, 1, 5);
        m.furnish("storage", 1, 18, 12, 23, 1, 5);
        if (r.chance(.3)) m.spawner(r.i(2, 4), 1, 20, Mobs.Kind.WALKERS);
        Vox o = new Vox(14, 5, 25, 0);
        for (int y = 0; y < 5; y++) for (int z = 0; z < 25; z++) for (int x = 0; x < 14; x++) { o.set(x, y, z, u.get(x, y + 1, z)); var g = u.tagAt(x, y + 1, z); if (g != null) o.tag(x, y, z, g); }
        for (Vox.Ent e : u.ents) o.ents.add(new Vox.Ent(e.x(), e.y() - 1, e.z(), e.tag()));
        return o;
    }

    /** Fondo: supermercado abajo, grandes almacenes encima, y sus almacenes a los lados. */
    private void back() {
        for (int f = 0; f < 2; f++) {
            int y = f * 6;
            box(31, y + 1, 79, 56, y + 5, 79, "light_gray_stained_glass"); box(31, y + 5, 79, 56, y + 5, 79, f == 0 ? "lime_concrete" : "blue_concrete");
            for (int x = 34; x < 55; x += 8) { box(x, y + 1, 79, x + 3, y + 3, 79, "air"); for (int q = 0; q < 4; q++) a.rooms.keepOpen(x + q, 79); }
            both(13, y + 1, 80, 13, y + 5, 92, IN); both(13, y + 1, 86, 13, y + 3, 87, "air");
            for (int z = 86; z < 88; z++) { a.rooms.keepOpen(13, z); a.rooms.keepOpen(74, z); }
            a.rooms.furnish(f == 0 ? "shop_food" : "shop_clothes", 14, 80, 73, 92, G + y + 1, 5);
            for (int s = 0; s < 2; s++) { int x0 = s == 0 ? 1 : 75; for (int x = x0; x < x0 + 12; x++) if (x == 4 || x == 5 || x == 82 || x == 83) a.rooms.keepOpen(x, 79); a.rooms.furnish("storage", x0, 80, x0 + 11, 92, G + y + 1, 5); }
        }
        for (int x = 32; x < 56; x += 5) if (v.empty(x, G + 1, 82)) { box(x, 1, 81, x, 1, 83, "smooth_quartz"); v.set(x, G + 2, 82, "black_stained_glass_pane"); }
    }

    /** Zona de comidas: ala oeste de la última planta. */
    private void court() {
        box(1, 13, 54, 30, 17, 54, IN);
        box(6, 13, 15, 30, 17, 53, "air");
        for (int z = 15; z < 53; z += 10) { // cocinas contra la fachada
            if (z == 15) continue; // ahí desembarca la escalera de servicio
            box(1, 13, z, 5, 17, z, IN); box(5, 13, z + 1, 5, 13, z + 8, "smooth_quartz"); box(5, 17, z + 1, 5, 17, z + 9, r.pick("red_concrete", "yellow_concrete", "green_concrete", "orange_concrete")); box(5, 13, z + 9, 5, 15, z + 9, "air");
            for (int q = 1; q < 8; q += 2) v.set(1, G + 13, z + q, r.pick("smoker[facing=east]", "furnace[facing=east]", "smooth_quartz", "water_cauldron[level=1]"));
            a.rooms.loot(1, G + 13, z + 2, "kitchen", E); a.rooms.loot(2, G + 13, z + 8, "food");
        }
        for (int z = 17; z < 52; z += 4) for (int x = 9; x < 29; x += 4) {
            if (r.chance(.15)) continue;
            a.rooms.table(x, G + 13, z); a.rooms.onTable(x, G + 14, z);
            if (r.chance(.8)) a.rooms.chair(x - 1, G + 13, z, E);
            if (r.chance(.8)) a.rooms.chair(x + 1, G + 13, z, WE);
        }
        for (int z = 20; z < 52; z += 9) for (int x : new int[]{11, 23}) v.set(x, G + 17, z, "createdeco:yellow_iron_lamp[facing=down,lit=" + r.chance(.1) + "]|lantern[hanging=true]");
        a.rooms.loot(28, G + 13, 20, "trash"); a.rooms.loot(28, G + 13, 44, "trash");
    }

    /** Dos salas de cine detrás, con el techo más alto, y su vestíbulo. */
    private void cinema() {
        for (int s = 0; s < 2; s++) {
            int x0 = s == 0 ? 1 : 58, x1 = x0 + 28, side = s == 0 ? 30 : 57;
            box(x0 - 1, 13, 54, x1 + 1, 25, BACK, "gray_concrete"); box(x0, 13, 55, x1, 24, BACK - 1, "air"); box(x0, 25, 55, x1, 25, BACK - 1, "smooth_stone");
            for (int x : new int[]{x0, x1}) for (int z = 55; z < BACK; z++) if (z % 4 != 0) box(x, 14, z, x, 22, z, z % 8 < 4 ? "red_wool" : "black_wool");
            box(x0 + 3, 15, 55, x1 - 3, 22, 55, "white_concrete"); for (int k = 0; k < 14; k++) v.set(r.i(x0 + 3, x1 - 3), G + r.i(15, 22), 55, r.pick("light_gray_concrete", "black_concrete", "air")); // pantalla rajada
            for (int z = 62; z < BACK; z++) { int l = (z - 62) / 4 + 1; box(x0, 12, z, x1, 12 + l, z, "gray_wool"); if ((z - 62) % 4 == 0) box(x0 + 13, 12 + l, z, x0 + 15, 12 + l, z, "polished_blackstone_stairs[facing=south]"); }
            for (int z = 64; z < BACK - 1; z += 2) { int l = (z - 62) / 4 + 1; if ((z - 62) % 4 == 0) continue; for (int x = x0 + 2; x <= x1 - 2; x++) if (Math.abs(x - x0 - 14) > 1 && r.chance(.9)) v.set(x, G + 13 + l, z, B.f("another_furniture:red_sofa[type=middle]|red_nether_brick_stairs", N)); }
            box(s == 0 ? side - 1 : side, 13, 57, s == 0 ? side : side + 1, 15, 59, "air"); // también el panel de lana de dentro
            box(side, 16, 56, side, 17, 60, s == 0 ? "red_concrete" : "blue_concrete");
            a.rooms.loot(x0 + 1, G + 13, 56, "trash"); a.rooms.loot(x1 - 2, G + 13, 60, "food"); a.rooms.loot(x0 + 4, G + 13 + 8, BACK - 1, "survivor");
            a.rooms.spawner(x0 + 14, G + 13, 60, Mobs.Kind.WALKERS); a.rooms.spawner(x0 + 5, G + 13 + 4, 74, Mobs.Kind.WALKERS); a.rooms.spawner(x0 + 22, G + 13 + 6, 82, Mobs.Kind.SPECIAL);
        }
        box(31, 13, 79, 56, 17, 79, "air"); box(31, 17, 79, 56, 17, 79, "red_concrete");
        box(31, 12, 80, 56, 12, 92, "red_wool");
        box(38, 13, 88, 49, 13, 88, "smooth_quartz"); box(38, 13, 91, 49, 14, 91, "smooth_quartz");
        for (int x = 39; x < 49; x += 3) a.rooms.loot(x, G + 13, 90, "food");
        a.rooms.furnish("lobby", 32, 80, 55, 87, G + 13, 5);
    }

    /** Escalera recta de tres de ancho que sube seis hacia dz, con su hueco. */
    private void flight(int x, int y, int z, int dz) {
        for (int k = 0; k < 6; k++) for (int q = 0; q < 3; q++) {
            v.fill(x + q, G + y + k + 2, z + dz * k, x + q, G + y + Math.max(6, k + 4), z + dz * k, B.AIR);
            v.set(x + q, G + y + k + 1, z + dz * k, B.f("polished_andesite_stairs", dz > 0 ? S : N));
            if (k > 0) v.set(x + q, G + y + k, z + dz * k, "polished_andesite");
        }
    }

    private void climbs() {
        // de servicio, en los dos pasillos: del aparcamiento a la última planta
        for (int x : new int[]{1, 84}) {
            flight(x, -6, 40, 1); flight(x, 0, 28, 1); flight(x, 6, 17, 1);
            int rail = x == 1 ? 4 : 83;
            for (int k = 0; k < 6; k++) { v.set(rail, G + 1, 40 + k, "iron_bars"); v.set(rail, G + 7, 28 + k, "iron_bars"); v.set(rail, G + 13, 17 + k, "iron_bars"); }
            for (int q = 0; q < 3; q++) { v.set(x + q, G + 1, 39, "iron_bars"); v.set(x + q, G + 7, 27, "iron_bars"); v.set(x + q, G + 13, 16, "iron_bars"); }
        }
        // puentes y escaleras mecánicas del patio
        box(X0, 6, 37, X1, 6, 41, FLOOR); box(X0, 12, 48, X1, 12, 52, FLOOR); box(X0, 6, 56, X1, 6, 60, FLOOR);
        escalators();
    }

    private void escalators() {
        for (int x : new int[]{39, 46}) { escalator(x, 0, 31, 1); escalator(x, 6, 42, 1); escalator(x, 0, 66, -1); }
    }

    /**
     * Escalera mecánica de tres de ancho: peldaños oscuros, zócalo liso a los lados y antepecho de cristal de dos de alto con pasamanos negro.
     * Los cristales de columnas vecinas comparten una altura, así que se unen en diagonal, y siguen un bloque más allá de cada extremo.
     * Se embarca y se desembarca a ras de suelo, sobre una placa metálica.
     */
    private void escalator(int x, int y, int z, int dz) {
        for (int k = -2; k < 8; k++) { // paso libre, también delante y detrás
            int f = Math.max(0, Math.min(k + 1, 6)), c = z + dz * k;
            v.fill(x, G + y + f + 1, c, x + 2, G + y + f + 3, c, B.AIR);
            if (k == -1 || k == 6) v.fill(x, G + y + f, c, x + 2, G + y + f, c, "createdeco:industrial_iron_sheet_metal|smooth_stone");
            else if (k >= 0 && k < 6) for (int q = 0; q < 3; q++) {
                v.set(x + q, G + y + k + 1, c, B.f("polished_deepslate_stairs", dz > 0 ? S : N));
                if (k > 0) v.set(x + q, G + y + k, c, "polished_deepslate");
            }
            if (k < -1 || k > 6) continue;
            for (int e = -1; e <= 3; e += 4) {
                int b = k < 0 ? 1 : k == 6 ? 7 : k + 2;
                if (k >= 0 && k < 6) v.fill(x + e, G + y + Math.max(1, k), c, x + e, G + y + k + 1, c, "smooth_quartz");
                v.set(x + e, G + y + b, c, "glass_pane"); v.set(x + e, G + y + b + 1, c, "black_stained_glass_pane");
            }
        }
    }

    /** Cristal en una celda del borde, si hay suelo debajo y no la ocupa otra cosa. */
    private void pane(int x, int y, int z) { if (v.solid(x, G + y - 1, z) && !v.solid(x, G + y, z) && v.tagAt(x, G + y, z) == null) v.set(x, G + y, z, "glass_pane"); }

    private boolean step(int x, int y, int z) { var q = v.get(x, y, z); return q != null && q.getBlock() instanceof net.minecraft.world.level.block.StairBlock; }

    /** Antepecho de cristal seguido en las dos galerías y en los puentes, abierto solo donde se pasa. */
    private void rails() {
        for (int y = 7; y <= 13; y += 6) {
            for (int z = Z0; z <= Z1; z++) for (int s = 0; s < 2; s++) if (!v.solid(s == 0 ? X0 : X1, G + y - 1, z)) pane(s == 0 ? X0 - 1 : X1 + 1, y, z);
            for (int x = X0 - 1; x <= X1 + 1; x++) for (int z : new int[]{Z0 - 1, Z1 + 1}) pane(x, y, z);
        }
        int[][] at = {{37, 41, 7}, {48, 52, 13}, {56, 60, 7}};
        for (int[] b : at) for (int x = X0; x <= X1; x++) for (int k = 0; k < 2; k++) {
            int z = b[k], o = z + (k == 0 ? -1 : 1);
            if (!step(x, G + b[2], o) && !step(x, G + b[2] - 1, o)) pane(x, b[2], z);
        }
    }

    /** Barandillas, claraboya y lo que hay abajo. */
    private void atrium() {
        rails();
        for (int z = Z0 - 1; z <= Z1 + 1; z++) for (int x = X0 - 1; x <= X1 + 1; x++) { // claraboya
            int y = 21 - (int) (Math.abs(x - 43.5) / 3.2);
            boolean rib = (z - Z0) % 6 == 0, end = z == Z0 - 1 || z == Z1 + 1;
            if (x == X0 - 1 || x == X1 + 1) { box(x, 18, z, x, 19, z, STEEL); continue; }
            if (end) { box(x, 18, z, x, y, z, "smooth_stone"); continue; }
            int l = 21 - (int) (Math.abs(x + (x < 43.5 ? -1 : 1) - 43.5) / 3.2);
            if (rib || x == 43 || x == 44) { v.set(x, G + y, z, STEEL); if (l < y) v.set(x, G + l, z, STEEL); }
            else if (Noise.fbm(seed ^ 8, x * .13, z * .13) < .5 && r.chance(.85)) v.set(x, G + y, z, "white_stained_glass");
        }
        // fuente con un árbol que ha crecido hacia la luz, jardinera desbordada y quioscos; la fuente deja cuatro bloques libres hasta las escaleras
        for (int x = 38; x <= 49; x++) for (int z = 16; z <= 27; z++) { double d = Math.hypot(x - 43.5, z - 21.5); if (d < 5.2) v.set(x, G + 1, z, d > 4.2 ? "smooth_quartz" : d < 1.9 ? "grass_block" : "water"); }
        for (int x = 38; x <= 49; x++) for (int z = 44; z <= 53; z++) {
            boolean rim = x == 38 || x == 49 || z == 44 || z == 53;
            v.set(x, G + 1, z, rim ? "polished_andesite" : "grass_block");
            if (!rim && r.chance(.7)) v.set(x, G + 2, z, r.pick("short_grass", "fern", "azalea", "flowering_azalea", "oak_leaves[persistent=true]"));
        }
        for (int[] q : new int[][]{{43, 21, 11}, {44, 51, 5}}) {
            box(q[0], 2, q[1], q[0], q[2], q[1], "oak_log");
            for (int x = -3; x <= 3; x++) for (int y = -3; y <= 2; y++) for (int z = -3; z <= 3; z++) if (x * x + y * y * 1.6 + z * z < 9.5 + r.i(4) && v.empty(q[0] + x, G + q[2] + y, q[1] + z) && r.chance(.9)) v.set(q[0] + x, G + q[2] + y, q[1] + z, "oak_leaves[persistent=true]");
        }
        for (int z = 20; z < 74; z += 18) for (int x : new int[]{32, 55}) { v.set(x, G + 1, z, "another_furniture:oak_bench|oak_stairs"); v.set(x, G + 1, z + 1, "composter"); if (r.chance(.6)) a.rooms.loot(x, G + 1, z + 2, "trash"); }
        for (int x : new int[]{38, 47}) { box(x, 1, 72, x + 2, 1, 72, "smooth_quartz"); box(x, 1, 74, x + 2, 1, 74, "smooth_quartz"); box(x, 4, 72, x + 2, 4, 74, "yellow_wool"); box(x, 2, 72, x, 3, 72, "oak_fence"); box(x + 2, 2, 74, x + 2, 3, 74, "oak_fence"); box(x + 2, 2, 72, x + 2, 3, 72, "oak_fence"); box(x, 2, 74, x, 3, 74, "oak_fence"); a.rooms.loot(x + 1, G + 1, 74, "shop_mix"); }
    }

    /** Aparcamiento subterráneo: plazas a los dos lados de tres calles. */
    private void garage() {
        for (int z = 8; z < 90; z++) for (int x = 8; x < 80; x++) if (x % 4 == 0 && (z - 8) % 20 < 13 && (z - 8) % 20 != 6 && r.chance(.8)) v.set(x, G - 6, z, "white_concrete");
        for (int z = 14; z < 90; z += 20) for (int x = 12; x < 80; x += 12) box(x, -5, z, x, -1, z, "light_gray_concrete");
        for (int z = 8; z < 86; z += 20) for (int k = 0; k < 2; k++) for (int x = 9; x < 77; x += 4) if (r.chance(.3) && x % 12 != 0) Wrecks.parkAt(v, r, r.chance(.05) ? Wrecks.car(r, 4) : Wrecks.anyCar(r), x, G - 6, z + k * 7 + (k == 0 ? 0 : 1), r.pick(N, S));
        for (int z = 21; z < 90; z += 20) for (int x = 14; x < 80; x += 14) v.set(x, G - 1, z, "createdeco:yellow_iron_lamp[facing=down,lit=" + r.chance(.15) + "]|lantern[hanging=true]");
        for (int k = 0; k < 6; k++) { int x = 4 + 80 * (k % 2) + (k % 2 == 0 ? 2 : -2), z = 12 + 13 * k; if (v.empty(x, G - 5, z)) a.rooms.loot(x, G - 5, z, k % 3 == 0 ? "tools" : k % 3 == 1 ? "garage" : "vehicle"); }
    }

    /** Muelle de carga y rampa del aparcamiento, detrás. */
    private void dock() {
        box(0, 0, BACK + 1, W - 1, 0, D - 1, BASE);
        box(0, 1, BACK + 1, W - 1, 14, D - 1, "air");
        for (int x : new int[]{4, 19, 30, 41}) { box(x, 1, BACK, x + 4, 4, BACK, r.chance(.5) ? "air" : "createdeco:industrial_iron_sheet_metal|smooth_stone"); box(x + 1, 1, BACK, x + 2, 3, BACK, "air"); box(x - 1, 5, BACK, x + 5, 5, BACK, "yellow_concrete"); }
        box(2, 6, BACK + 1, 48, 6, BACK + 3, "createdeco:industrial_iron_sheet_metal|smooth_stone_slab");
        Wrecks.parkAt(v, r, Wrecks.truck(r, r.i(3)), 18, G, BACK + 2, N); Wrecks.parkAt(v, r, Wrecks.truck(r, r.i(3)), 41, G, BACK + 2, N);
        for (int k = 0; k < 9; k++) { int x = r.i(8, 54), z = r.i(BACK + 3, D - 2); if (v.empty(x, G + 1, z)) { if (k < 3) a.rooms.loot(x, G + 1, z, "storage"); else v.set(x, G + 1, z, r.pick("create:cardboard_block|composter", "spruce_planks", "hay_block")); } }
        // rampa: baja medio bloque por paso hacia el oeste y entra al aparcamiento
        box(59, -7, BACK + 1, 87, -7, D - 1, "stone"); box(59, -6, BACK + 1, 87, -1, D - 1, "stone_bricks");
        for (int x = 60; x <= 86; x++) {
            int h2 = Math.max(-12, Math.min(0, -(87 - x))), y = Math.floorDiv(h2 + 1, 2); // medios bloques
            box(x, y + 1, 97, x, x < 74 ? -1 : 0, 101, "air"); box(x, y, 97, x, y, 101, "gray_concrete");
            if ((h2 & 1) != 0) box(x, y, 97, x, y, 101, "smooth_stone_slab");
        }
        box(60, -5, BACK, 73, -1, 101, "air"); box(60, -6, BACK, 73, -6, 101, "gray_concrete");
        box(59, 0, BACK + 1, 73, 0, D - 1, BASE);
        for (int x = 74; x <= 85; x++) { v.set(x, G + 1, 96, "iron_bars"); v.set(x, G + 1, 102, "iron_bars"); } box(73, 1, 97, 73, 1, 101, "iron_bars");
    }

    private void front() {
        box(1, 1, 3, 30, 5, 3, "light_gray_stained_glass"); box(57, 1, 3, 86, 5, 3, "light_gray_stained_glass"); box(31, 1, 3, 56, 11, 3, "light_blue_stained_glass");
        for (int x = 0; x < W; x += x == 30 ? 1 : x == 31 ? 5 : 6) if (x < 34 || x > 53) box(x, 1, 3, x, 17, 3, "polished_andesite");
        box(1, 6, 3, 30, 6, 3, tone); box(57, 6, 3, 86, 6, 3, tone); box(31, 12, 3, 56, 12, 3, tone); box(1, 7, 3, 30, 11, 3, WALL); box(57, 7, 3, 86, 11, 3, WALL);
        for (int x = 4; x < 28; x += 6) { both(x, 8, 3, x + 2, 9, 3, "light_gray_stained_glass"); }
        for (int x : new int[]{34, 41, 48}) { box(x, 1, 3, x + 4, 4, 3, "air"); box(x - 1, 1, 3, x - 1, 5, 3, STEEL); box(x + 5, 1, 3, x + 5, 5, 3, STEEL); }
        box(29, 6, 0, 58, 6, 2, "createdeco:industrial_iron_sheet_metal|smooth_stone_slab"); for (int x : new int[]{29, 39, 48, 58}) box(x, 1, 0, x, 5, 0, "polished_andesite");
        String t = "CENTRO COMERCIAL";
        box(10, 13, 3, 77, 19, 3, "gray_concrete");
        Glyphs.put(v, r, 43 + Glyphs.width(t) / 2, G + 14, 2, N, t, tone, .1);
        // vestíbulo
        a.rooms.hall(32, 4, 55, 13, G + 1, 5); a.rooms.hall(32, 4, 55, 13, G + 7, 5); a.rooms.hall(32, 4, 55, 13, G + 13, 5);
        box(41, 1, 4, 45, 3, 14, "air");
    }

    private void mobs() {
        int[][] at = {{33, 1, 30}, {54, 1, 58}, {33, 7, 66}, {54, 7, 34}, {33, 13, 40}, {54, 13, 70}, {26, 1, 88}, {60, 1, 84}, {26, 7, 84}, {60, 7, 88}, {15, 13, 48}, {30, -5, 40}, {58, -5, 40}, {30, -5, 80}, {58, -5, 20}};
        for (int k = 0; k < at.length; k++) for (int t = 0; t < 6; t++) { int x = at[k][0] + (t == 0 ? 0 : r.i(-2, 2)), y = G + at[k][1], z = at[k][2] + (t == 0 ? 0 : r.i(-2, 2)); if (v.empty(x, y, z) && v.solid(x, y - 1, z)) { a.rooms.spawner(x, y, z, k % 5 == 4 ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS); break; } }
    }
}
