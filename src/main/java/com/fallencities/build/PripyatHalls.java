package com.fallencities.build;

import com.fallencities.util.Rand;
import java.util.List;
import java.util.TreeSet;
import net.minecraft.core.Direction;

/** Edificios de pasillo de Prípiat: hotel, escuela, hospital, guardería y comisaría. Mismo esqueleto y distintas salas. */
final class PripyatHalls {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    private static final int H = PripyatHomes.H;

    private PripyatHalls() {}

    /** Amuebla una sala: planta, lado de la calle o de atrás, y su hueco. */
    interface Fit { void room(int f, boolean street, int x0, int z0, int x1, int z1, int y); }

    /**
     * Pasillo de tres (zc..zc+2) de punta a punta, salas a los dos lados y escaleras en el lado de atrás. st = primera columna de cada
     * escalera; la primera sube a la azotea. door = primera columna del portal, que da a un vestíbulo abierto al pasillo.
     */
    static void build(Arch a, PripyatHomes.Look k, int x0, int z0, int x1, int z1, int zc, int g, int floors, int[] st, int door, int mod, Fit fit) {
        Vox v = a.v;
        int top = g + floors * H;
        PripyatHomes.shell(a, k, x0, z0, x1, z1, g, floors, H, true);
        for (int f = 0; f < floors; f++) {
            int y = g + f * H;
            v.fill(x0 + 1, y + 1, zc - 1, x1 - 1, y + H - 1, zc - 1, a.inner, a.seed);
            v.fill(x0 + 1, y + 1, zc + 3, x1 - 1, y + H - 1, zc + 3, a.inner, a.seed);
            v.fill(x0 + 1, y, zc, x1 - 1, y, zc + 2, B.mix("polished_andesite*4,andesite,smooth_stone"), a.seed);
            for (int s : st) {
                v.fill(s - 1, y + 1, zc + 3, s - 1, y + H - 1, z1 - 1, a.inner, a.seed);
                v.fill(s + 2, y + 1, zc + 3, s + 2, y + H - 1, z1 - 1, a.inner, a.seed);
                v.fill(s, y + 1, zc + 7, s + 1, y + H - 1, z1 - 1, a.inner, a.seed);
                a.air(s, y + 1, zc + 3, s + 1, y + H - 1, zc + 3);
                if (f > 0) { a.stairs(s, zc + 3, y - H, H); v.fill(s, y, zc + 3, s + 1, y, zc + 3, "polished_andesite"); }
            }
        }
        a.stairs(st[0], zc + 3, top - H, H);
        v.fill(st[0], top, zc + 3, st[0] + 1, top, zc + 3, "smooth_stone");
        PripyatHomes.hut(a, k, st[0], zc + 3, top);
        a.parapet(x0, z0, x1, z1, top + 1);
        for (int f = 0; f < floors; f++) {
            int y = g + f * H;
            for (int z = zc; z <= zc + 2; z++) for (int h = 2; h <= 3; h++) { PripyatHomes.glass(a, x0, y + h, z); PripyatHomes.glass(a, x1, y + h, z); }
            for (int x = x0 + 4; x < x1; x += 9) a.rooms.lampCeil(x, y + 1, zc + 1, H - 1);
            for (int side = 0; side < 2; side++) {
                boolean street = side == 0;
                TreeSet<Integer> cut = new TreeSet<>(List.of(x0, x1));
                boolean hall = street && f == 0;
                if (hall) { cut.add(Math.max(x0, door - 4)); cut.add(Math.min(x1, door + 5)); }
                if (!street) for (int s : st) { cut.add(s - 1); cut.add(s + 2); }
                Integer p = null;
                for (int q : List.copyOf(cut)) { // tabiques a distancia parecida entre los obligados
                    if (p != null) { int len = q - p, n = Math.max(1, Math.round(len / (float) mod)); if (len > 3 && !(hall && p == door - 4)) for (int i = 1; i < n; i++) cut.add(p + len * i / n); }
                    p = q;
                }
                int za = street ? z0 + 1 : zc + 4, zb = street ? zc - 2 : z1 - 1, wall = street ? zc - 1 : zc + 3, out = street ? z0 : z1;
                p = null;
                for (int q : cut) {
                    if (p != null && q - p > 3) {
                        int xa = p + 1, xb = q - 1;
                        boolean lobby = hall && door > p && door < q;
                        for (int x = xa + 1; x < xb; x++) if ((x - x0) % 4 != 0 && !(lobby && x >= door - 1 && x <= door + 2)) for (int h = 2; h <= 3; h++) PripyatHomes.glass(a, x, y + h, out);
                        if (q < x1) v.fill(q, y + 1, za, q, y + H - 1, zb, a.inner, a.seed);
                        if (lobby) {
                            a.air(xa + 1, y + 1, wall, xb - 1, y + H - 1, wall);
                            for (int x = door; x <= door + 1; x++) for (int z = za; z <= wall; z++) a.rooms.keepOpen(x, z);
                            v.fill(door, y, za, door + 1, y, wall, "polished_andesite");
                            a.rooms.furnish("lobby", xa, za, xb, zb, y + 1, H - 1);
                        } else {
                            a.innerDoor((xa + xb) / 2, y + 1, wall, street ? N : S);
                            fit.room(f, street, xa, za, xb, zb, y + 1);
                        }
                    }
                    p = q;
                }
            }
        }
        PripyatHomes.porch(a, k, door, z0, g, Math.min(3, z0));
    }

    /** Hojas de cuaderno y máscaras de gas por el suelo. */
    static void papers(Arch a, int x0, int z0, int x1, int z1, int y, double p, double masks) {
        for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) if (a.v.empty(x, y, z) && a.v.solid(x, y - 1, z)) {
            boolean way = Math.abs(x - (x0 + x1) / 2) < 2 && (z == z0 || z == z1); // delante de la puerta no se pone nada que estorbe
            if (!way && a.r.chance(masks)) a.v.set(x, y, z, "wither_skeleton_skull[rotation=" + a.r.i(16) + "]");
            else if (a.r.chance(p)) a.v.set(x, y, z, a.r.pick("white_carpet", "light_gray_carpet", "white_carpet", "birch_pressure_plate"));
        }
    }

    /** Mosaico de colores en una pared ciega, con el sol y el átomo. fixed = la coordenada de la pared. */
    static void mosaic(Vox v, int u0, int y0, int fixed, int w, int h, boolean alongX) {
        double c = (w - 1) / 2., m = h * .55;
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) {
            double dx = i - c, dy = j - m, d = Math.hypot(dx, dy), t = Math.atan2(dy, dx);
            double e = Math.abs(Math.hypot((dx * .8 + dy * .6) / (h * .55), (dy * .8 - dx * .6) / (h * .2)) - 1), f = Math.abs(Math.hypot((dx * .8 - dy * .6) / (h * .55), (dy * .8 + dx * .6) / (h * .2)) - 1);
            String b = d < 1.3 ? "red_concrete" : e < .3 || f < .3 ? "white_concrete" : j < 2 ? "cyan_terracotta" : Math.floorMod((int) Math.floor(t / Math.PI * 9), 2) == 0 ? "orange_terracotta" : d < h * .5 ? "yellow_concrete" : "light_blue_terracotta";
            v.set(alongX ? u0 + i : fixed, y0 + j, alongX ? fixed : u0 + i, b);
        }
    }

    /* ---------- edificios ---------- */

    /** Hotel Polissya: ocho plantas blancas con costillas verticales y el nombre en la azotea. Se hace con el frente al norte. */
    static Vox hotel(Rand r, int w, int d) {
        int g = 1, floors = 8, x0 = 2, x1 = w - 3, z0 = 4, z1 = d - 3, zc = z0 + 6, top = g + floors * H, door = x0 + 25;
        var k = new PripyatHomes.Look("white_concrete*5,calcite", "light_gray_concrete", null, "iron_trapdoor", "smooth_quartz");
        Vox v = new Vox(w, top + 10, d, g);
        Arch a = PripyatHomes.arch(v, r, k);
        build(a, k, x0, z0, x1, z1, zc, g, floors, new int[]{x0 + 12, x1 - 13}, door, 6, (f, street, xa, za, xb, zb, y) ->
                a.rooms.furnish(f > 0 ? "bedroom" : street ? r.pick("meeting", "office", "living") : r.pick("storage", "diner", "office", "bath"), xa, za, xb, zb, y, H - 1));
        for (int x = x0; x <= x1; x += 4) for (int z : new int[]{z0 - 1, z1 + 1}) v.fill(x, z == z0 - 1 && x > door - 4 && x < door + 5 ? g + 5 : g + 1, z, x, top + 1, z, "smooth_quartz");
        return v;
    }

    /** Rótulo del hotel, después del desgaste. */
    static Vox hotelSign(Vox v, Rand r) { return letters(v, r, v.sx / 2, v.sy - 10, 5, "ПОЛІССЯ", "light_blue_concrete"); }

    /** Letras en la azotea sobre un armazón de barras; miran al norte. top = capa de la cubierta. */
    static Vox letters(Vox v, Rand r, int cx, int top, int z, String t, String block) {
        int w = Glyphs.width(t), x0 = cx - w / 2, x1 = x0 + w - 1;
        for (int x = x0 - 1; x <= x1 + 1; x++) for (int y = top + 1; y <= top + 9; y++) for (int q = z - 1; q <= z + 1; q++) v.set(x, y, q, B.AIR);
        for (int x = x0; x <= x1; x += 4) v.fill(x, top + 1, z + 1, x, top + 7, z + 1, "iron_bars");
        for (int x = x0; x <= x1; x++) v.set(x, top + 2, z, x % 4 == 0 ? "smooth_stone" : "light_gray_concrete");
        v.fill(x0, top + 2, z + 1, x1, top + 2, z + 1, "iron_bars");
        Glyphs.put(v, r, x1, top + 3, z, N, t, block, 0);
        Finish.connect(v);
        return v;
    }

    /** Escuela: tres plantas de aulas con pupitres, cuadernos y máscaras de gas, y patio detrás. */
    static Vox school(Rand r, int w, int d) {
        int g = 1, floors = 3, x0 = 2, x1 = w - 3, z0 = 4, z1 = z0 + 17, zc = z0 + 8;
        var k = PripyatHomes.LOOKS[r.pick(1, 0, 3)];
        Vox v = new Vox(w, g + floors * H + 9, d, g);
        Arch a = PripyatHomes.arch(v, r, k);
        int gas = r.i(3, 6);
        int[] n = {0};
        build(a, k, x0, z0, x1, z1, zc, g, floors, new int[]{x0 + 13, x1 - 14}, w / 2 - 1, 10, (f, street, xa, za, xb, zb, y) -> {
            String t = street ? "class" : r.pick("class", "office", "library", "lab", "workshop");
            if (f == 0 && !street && xa > w / 2 - 8 && xa < w / 2 + 6) t = "meeting";
            a.rooms.furnish(t, xa, za, xb, zb, y, H - 1);
            papers(a, xa, za, xb, zb, y, .22, n[0]++ % gas == 0 ? .3 : .01); // en algunas salas, un montón de máscaras
        });
        for (int f = 0; f < floors; f++) papers(a, x0 + 1, zc, x1 - 1, zc + 2, g + f * H + 1, .1, 0);
        mosaic(v, z0 + 1, g + 2, x0, zc - z0 - 2, 9, false);
        yard(a, 2, z1 + 2, w - 3, d - 2, g);
        return v;
    }

    /** Patio de juegos: arenero, tobogán, columpios y un cohete de barras. */
    static void yard(Arch a, int x0, int z0, int x1, int z1, int g) {
        Vox v = a.v;
        Rand r = a.r;
        if (z1 - z0 < 5 || x1 - x0 < 24) return;
        int x = x0 + r.i(1, 3), z = z0 + 1;
        v.fill(x, g, z, x + 5, g, z + 3, "sand"); // arenero
        for (int q = -1; q <= 6; q++) v.set(x + q, g + 1, z - 1, q % 2 == 0 ? "red_concrete" : "yellow_concrete");
        x += 9; // tobogán
        v.fill(x, g + 1, z + 1, x, g + 3, z + 1, "light_blue_terracotta");
        v.fill(x - 1, g + 1, z + 1, x - 1, g + 3, z + 1, B.f("ladder", W));
        for (int q = 0; q < 3; q++) { v.set(x + 1 + q, g + 3 - q, z + 1, B.f("quartz_stairs", W)); if (q < 2) v.fill(x + 1 + q, g + 1, z + 1, x + 1 + q, g + 2 - q, z + 1, "light_blue_terracotta"); }
        x += 7; // columpios
        for (int q = 0; q <= 6; q += 3) v.fill(x + q, g + 1, z + 2, x + q, g + 4, z + 2, "mangrove_fence");
        v.fill(x, g + 5, z + 2, x + 6, g + 5, z + 2, "mangrove_planks");
        for (int q : new int[]{1, 2, 4, 5}) if (r.chance(.8)) { v.fill(x + q, g + 3, z + 2, x + q, g + 4, z + 2, "chain"); v.set(x + q, g + 2, z + 2, "birch_slab[type=top]"); }
        if (x1 - x < 14) return;
        x += 10; // cohete de barras
        for (int y = 1; y <= 6; y++) for (int q = 0; q < 9; q++) if (q != 4 && (q % 2 == 0 || y % 3 == 0)) v.set(x + q % 3, g + y, z + 1 + q / 3, y % 3 == 0 ? "red_terracotta" : "iron_bars");
        v.fill(x, g + 6, z + 1, x + 2, g + 6, z + 3, "red_terracotta"); v.set(x + 1, g + 7, z + 2, "red_concrete"); v.set(x + 1, g + 8, z + 2, "lightning_rod");
    }

    /** Hospital 126: el número en rojo y el sótano con la ropa de los bomberos. */
    static Vox hospital(Rand r, int w, int d, int floors) {
        int g = 6, x0 = 2, x1 = w - 3, z0 = 5, z1 = z0 + 17, zc = z0 + 8, top = g + floors * H;
        var k = PripyatHomes.LOOKS[3];
        Vox v = new Vox(w, top + 10, d, g);
        Arch a = PripyatHomes.arch(v, r, k);
        int[] st = {x0 + 13, x1 - 14};
        build(a, k, x0, z0, x1, z1, zc, g, floors, st, w / 2 - 1, 8, (f, street, xa, za, xb, zb, y) -> {
            a.rooms.furnish(f == 0 ? r.pick("pharmacy", "office", "office", "storage") : street ? "ward" : r.pick("ward", "surgery", "office", "bath", "lab"), xa, za, xb, zb, y, H - 1);
            papers(a, xa, za, xb, zb, y, .05, 0);
        });
        // sótano, por la primera escalera
        int s = st[0], b = g - H, xa = s - 9, xb = s + 16;
        a.air(xa + 1, b + 1, zc, xb - 1, g - 1, zc + 6);
        v.fill(xa + 1, b, zc, xb - 1, b, zc + 6, B.mix("light_gray_terracotta*3,smooth_stone,polished_andesite"), a.seed);
        v.fill(s - 1, b + 1, zc + 3, s - 1, g - 1, zc + 6, a.inner, a.seed);
        v.fill(s + 2, b + 1, zc + 3, s + 2, g - 1, zc + 6, a.inner, a.seed);
        a.stairs(s, zc + 3, b, H);
        v.fill(s, g, zc + 3, s + 1, g, zc + 3, "polished_andesite");
        for (int q = 0; q < 26; q++) { int x = s + 4 + r.i(11), z = zc + 1 + r.i(5); if (v.empty(x, b + 1, z)) v.set(x, b + 1, z, r.pick("brown_carpet", "gray_carpet", "brown_wool", "black_carpet", "green_carpet", "brown_carpet")); }
        a.rooms.loot(xb - 1, b + 1, zc, "medicine", W); a.rooms.loot(xb - 1, b + 1, zc + 5, "hospital", W); a.rooms.loot(xa + 1, b + 1, zc + 1, "storage", E);
        a.rooms.spawner(s + 10, b + 1, zc + 3, Mobs.Kind.WALKERS);
        for (int q = -1; q <= 1; q++) { v.set(w / 2 + 14 + q, top - 3, z0, "red_concrete"); v.set(w / 2 + 14, top - 3 + q, z0, "red_concrete"); }
        return v;
    }

    /** Guardería: dos plantas blancas y bajas con franja de color, camitas y juguetes, y patio de juegos. */
    static Vox nursery(Rand r, int w, int d) {
        int g = 1, x0 = 2, x1 = w - 3, z0 = 4, z1 = z0 + 15, zc = z0 + 6;
        String band = r.pick("light_blue_terracotta", "yellow_terracotta", "orange_terracotta");
        var k = new PripyatHomes.Look("white_concrete*5,calcite", "light_gray_concrete", band, "birch_trapdoor", "smooth_quartz");
        Vox v = new Vox(w, g + 2 * H + 9, d, g);
        Arch a = PripyatHomes.arch(v, r, k);
        build(a, k, x0, z0, x1, z1, zc, g, 2, new int[]{x0 + 8}, w / 2 - 1, 8, (f, street, xa, za, xb, zb, y) -> {
            if (f == 1 && street) { // dormitorio: filas de camitas
                for (int x = xa + 1; x < xb; x += 2) if (r.chance(.85)) { String c = r.pick("light_blue", "white", "yellow", "lime", "white"); v.set(x, y, za, c + "_bed[facing=north,part=head]"); v.set(x, y, za + 1, c + "_bed[facing=north,part=foot]"); }
                a.rooms.loot(xb, y, za + 1, "home", W);
            } else a.rooms.furnish(street ? r.pick("class", "living") : r.pick("class", "kitchen", "living"), xa, za, xb, zb, y, H - 1);
            for (int q = 0; q < 4; q++) { int x = r.i(xa, xb), z = r.i(za + 1, zb - 1); if (v.empty(x, y, z)) v.set(x, y, z, r.pick("yellow_carpet", "red_carpet", "light_blue_candle", "player_head[rotation=" + r.i(16) + "]", "red_candle", "oak_pressure_plate")); }
        });
        yard(a, 1, z1 + 2, w - 2, d - 2, g);
        return v;
    }

    /** Comisaría: despachos, armería y calabozos. */
    static Vox police(Rand r, int w, int d) {
        int g = 1, x0 = 1, x1 = w - 2, z0 = 4, z1 = z0 + 16, zc = z0 + 7;
        var k = new PripyatHomes.Look("smooth_sandstone*4,yellow_terracotta", "light_gray_concrete", null, "iron_trapdoor", "smooth_quartz");
        Vox v = new Vox(w, g + 3 * H + 9, d, g);
        Arch a = PripyatHomes.arch(v, r, k);
        build(a, k, x0, z0, x1, z1, zc, g, 3, new int[]{x0 + 7}, w / 2, 7, (f, street, xa, za, xb, zb, y) -> {
            a.rooms.furnish(f == 0 && !street ? "cell" : f == 1 && !street ? "armory" : r.pick("office", "office", "meeting"), xa, za, xb, zb, y, H - 1);
            papers(a, xa, za, xb, zb, y, .08, 0);
        });
        return v;
    }
}
