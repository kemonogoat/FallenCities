package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * Aeropuerto de 840 x 250 con la entrada al norte: la terminal en el centro, el despliegue militar al oeste y la carga al este, a lo largo de una pista
 * de 828 x 61. Los edificios son piezas sueltas; el suelo (gen/AirportGen) sale de una fórmula.
 */
public final class Airport {
    public static final int W = 840, D = 250;
    /** Donde empieza la parte central, y la pista: extremos, bordes y eje. */
    public static final int MID = 210, RUN0 = 6, RUN1 = 833, SIDE0 = 175, SIDE1 = 235, AXIS = 205;
    /** Explanada de los blindados: plazas de ancho x fondo en filas; esquina de la primera y distancia entre ellas. */
    public static final int BAY_W = 24, BAY_D = 28, BAY_U = 22, BAY_V = 70, BAY_DU = 29, BAY_DV = 38, BAY_N = 12;
    /** Plataforma del avión grande: eje y borde norte. Y centros de los dos helipuertos. */
    public static final int STAND = 811, STAND_V = 79;
    public static final int[][] PADS = {{654, 54}, {688, 54}};
    static final Direction NO = Direction.NORTH, SO = Direction.SOUTH, EA = Direction.EAST, WE = Direction.WEST;

    /** Qué hay en el suelo en cada punto del plano. */
    public enum Floor { GRASS, ROAD, ROAD_LINE, APRON, APRON_LINE, RUNWAY, RUNWAY_LINE, WALK }

    private Airport() {}

    /** Esquina (u, v) de la plaza k de los blindados. */
    public static int[] bay(int k) { return new int[]{BAY_U + k % 6 * BAY_DU, BAY_V + k / 6 * BAY_DV}; }

    /** Cuál de los tres puestos de embarque está vacío: el primer sorteo de pieces. */
    public static int vacant(long seed) { return new Rand(seed).i(3); }

    static List<Yard.Piece> pieces(Rand r) {
        List<Yard.Piece> l = new ArrayList<>();
        for (Yard.Piece p : middle(r)) l.add(new Yard.Piece(p.name(), p.u() + MID, p.v(), p.w(), p.d(), p.turn(), p.make()));
        // oeste: el ejército
        l.add(new Yard.Piece("cuartel", 14, 3, 184, 32, SO, Airport::barracks));
        for (int k = 0; k < BAY_N; k++) if (r.chance(.4)) { int[] b = bay(k); l.add(new Yard.Piece("blindado", b[0] + 2, b[1] + 2, 20, 24, r.pick(NO, SO), Airport::wreck)); }
        for (int k = 0; k < 7; k++) l.add(new Yard.Piece("focos", BAY_U - 4 + k * BAY_DU, BAY_V + BAY_D + 3, 3, 3, NO, Airport::lamp));
        // este: carga y desguace
        l.add(new Yard.Piece("hangar", 638, 66, 66, 70, NO, Airport::hangar));
        l.add(new Yard.Piece("avionetas", 716, 90, 36, 46, NO, Airport::small));
        l.add(new Yard.Piece("coches", 640, 5, 78, 29, NO, Airport::lot));
        city(l, "warehouse", 728, 6, 30, 28, 1, SO); city(l, "warehouse", 766, 6, 30, 28, 1, SO);
        city(l, "containers", 716, 50, 26, 26, 1, NO); city(l, "containers", 748, 50, 26, 26, 1, NO); city(l, "warehouse", 780, 48, 30, 30, 1, NO);
        return l;
    }

    /** La terminal y lo que la rodea, en coordenadas de la parte central. */
    private static List<Yard.Piece> middle(Rand r) {
        List<Yard.Piece> l = new ArrayList<>();
        int empty = r.i(3);
        l.add(new Yard.Piece("terminal", 125, 44, 170, 44, NO, Airport::terminal));
        for (int k = 0; k < 3; k++) { boolean here = k != empty; l.add(new Yard.Piece(here ? "avion" : "puesto", 130 + 56 * k, 88, Plane.SX, Plane.SZ, NO, (q, t) -> Plane.gate(q, t, here))); }
        l.add(new Yard.Piece("roto", r.i(314, 336), 144, 56, 74, NO, Plane::broken));
        l.add(new Yard.Piece("torre", 304, 46, 21, 21, NO, Airport::tower));
        l.add(new Yard.Piece("hangar", 6, 66, 66, 70, NO, Airport::hangar));
        l.add(new Yard.Piece("avionetas", 80, 96, 36, 46, NO, Airport::small));
        l.add(new Yard.Piece("combustible", 342, 92, 62, 38, NO, Airport::fuel));
        l.add(new Yard.Piece("radar", 306, 84, 20, 20, NO, Airport::radar));
        l.add(new Yard.Piece("cuarentena", 304, 4, 96, 31, NO, Airport::quarantine));
        l.add(new Yard.Piece("coches", 120, 5, 78, 29, NO, Airport::lot));
        l.add(new Yard.Piece("coches", 222, 5, 78, 29, NO, Airport::lot));
        city(l, "gas", 8, 10, 24, 24, 1, SO); city(l, "parking", 42, 8, 34, 26, 4, SO); city(l, "hotel", 84, 8, 28, 26, 6, SO);
        city(l, "fire", 84, 60, 24, 24, 1, SO); city(l, "warehouse", 334, 50, 30, 30, 1, NO); city(l, "containers", 372, 50, 26, 26, 1, NO);
        return l;
    }

    private static void city(List<Yard.Piece> l, String type, int u, int v, int w, int d, int h, Direction f) {
        l.add(new Yard.Piece(type, u, v, w, d, f, (r, t) -> Buildings.make(type, w, d, h, r.next(), .5, t)));
    }

    /* ---------- suelo ---------- */

    private static boolean box(int u, int v, int a, int b, int c, int d) { return u >= a && u <= c && v >= b && v <= d; }

    /** Enlaces entre la calle de rodaje y la pista. */
    private static final int[] LINKS = {20, 124, MID + 20, MID + 130, MID + 262, MID + 400, 716, 820};

    public static Floor floor(int u, int v) {
        if (box(u, v, RUN0, SIDE0, RUN1, SIDE1)) return runway(u, v) ? Floor.RUNWAY_LINE : Floor.RUNWAY;
        if (v > 162 && v < SIDE0) {
            int c = 99;
            for (int q : LINKS) c = Math.min(c, Math.abs(u - q));
            return c > 7 ? Floor.GRASS : c == 0 || c == 7 ? Floor.APRON_LINE : Floor.APRON;
        }
        if (u == STAND && v >= STAND_V + 2 && v < 155) return Floor.APRON_LINE; // guía hasta la calle de rodaje
        if (box(u, v, 8, 148, W - 8, 162)) return v == 155 || v == 148 || v == 162 ? Floor.APRON_LINE : Floor.APRON;
        if (box(u, v, 6, 36, W - 8, 43)) return v == 39 && u % 8 < 4 ? Floor.ROAD_LINE : v == 36 || v == 43 ? Floor.WALK : Floor.ROAD;
        if (u < MID) return west(u, v);
        return u < MID + 420 ? middle(u - MID, v) : east(u, v);
    }

    private static Floor west(int u, int v) {
        if (box(u, v, 100, 44, 107, 63)) return Floor.ROAD;
        if (!box(u, v, 14, 64, 202, 147)) return Floor.GRASS;
        int a = Math.floorMod(u - BAY_U, BAY_DU), b = v - BAY_V, row = b >= BAY_DV ? b - BAY_DV : b;
        if (u < BAY_U || u >= BAY_U + 6 * BAY_DU || b < 0 || row >= BAY_D || a >= BAY_W) return Floor.APRON;
        return a == 0 || a == BAY_W - 1 || row == BAY_D - 1 ? Floor.APRON_LINE : Floor.APRON; // plaza abierta por el norte
    }

    private static Floor middle(int u, int v) {
        if (box(u, v, 118, 88, 302, 147)) { // plataforma, con la guía de cada avión
            int k = u < 183 ? 154 : u < 239 ? 210 : 266;
            return u == k || Math.abs(u - k) == 27 && v < 142 ? Floor.APRON_LINE : Floor.APRON;
        }
        if (box(u, v, 6, 137, 116, 147) || box(u, v, 73, 62, 124, 147) || box(u, v, 303, 105, 341, 147)) return Floor.APRON;
        if (box(u, v, 201, 0, 218, 35)) return u == 201 || u == 218 ? Floor.WALK : u >= 209 && u <= 210 ? Floor.ROAD_LINE : Floor.ROAD;
        if (box(u, v, 296, 44, 303, 104) || box(u, v, 326, 44, 333, 104)) return Floor.ROAD;
        if (box(u, v, 304, 67, 333, 83) || box(u, v, 334, 80, 404, 91) || box(u, v, 326, 105, 341, 111)) return Floor.ROAD;
        return Floor.GRASS;
    }

    private static Floor east(int u, int v) {
        for (int[] c : PADS) if (Math.abs(u - c[0]) <= 13 && Math.abs(v - c[1]) <= 10) {
            int a = Math.abs(u - c[0]), b = Math.abs(v - c[1]);
            double d = Math.hypot(a, b);
            return d > 8.3 && d < 9.6 || a == 3 && b <= 4 || b == 0 && a < 3 ? Floor.APRON_LINE : Floor.APRON;
        }
        if (Math.abs(u - STAND) == 18 && v >= STAND_V + 2 && v <= 147 || v == STAND_V + 2 && Math.abs(u - STAND) < 18) return Floor.APRON_LINE;
        if (box(u, v, 636, 137, 832, 147) || box(u, v, 706, 80, 832, 147)) return u == 754 && v > 84 ? Floor.APRON_LINE : Floor.APRON;
        return box(u, v, 706, 44, 713, 79) || box(u, v, 814, 44, 821, 79) ? Floor.ROAD : Floor.GRASS;
    }

    private static boolean runway(int u, int v) {
        int c = Math.abs(v - AXIS), e = Math.min(u - RUN0, RUN1 - u);
        if (c >= 27 && c <= 28) return true;
        if (e >= 4 && e <= 26) return c >= 3 && c <= 25 && (c - 3) % 5 < 3; // umbral
        if (e >= 32 && e <= 51) return digits(u < W / 2 ? "09" : "27", e - 32, u < W / 2 ? v - AXIS : AXIS - v);
        if (e >= 100 && e <= 126 || e >= 160 && e <= 174 || e >= 200 && e <= 214) return c >= 9 && c <= 13;
        return e > 58 && c <= 1 && u % 36 < 21;
    }

    /** Dos cifras gigantes, para leerlas al aterrizar: along crece hacia el centro de la pista y across hacia la derecha. */
    private static boolean digits(String t, int along, int across) {
        int row = 4 - along / 4, col = Math.floorDiv(across + 14, 4);
        if (row < 0 || row > 4 || col < 0 || col > 6 || col == 3) return false;
        return Yard.glyph(t.charAt(col / 4))[row].charAt(col % 4) == '#';
    }

    /* ---------- despliegue militar ---------- */

    /** Tanque o camión destrozado en su plaza. */
    static Vox wreck(Rand r, Theme t) {
        Vox v = new Vox(20, 12, 24, 1);
        Vox c = r.chance(.7) ? Wrecks.tank(r) : Wrecks.truck(r, 2);
        Wrecks.park(v, r, c, 10 - c.sx / 2, 12 - c.sz / 2, NO);
        return Yard.done(v, r, t, false, .35);
    }

    static Vox lamp(Rand r, Theme t) { Vox v = new Vox(3, 11, 3, 1); Yard.flood(v, r, 1, 1, 8); return v; }

    /** Campamento del ejército: seis tiendas, parapetos y material. */
    static Vox barracks(Rand r, Theme t) {
        int w = 184, d = 32;
        Vox v = new Vox(w, 14, d, 2);
        int g = v.g;
        long s = r.next();
        Rooms m = new Rooms(v, r);
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) if (Noise.fbm(s, x * .09, z * .09) > .5) v.set(x, g, z, B.mix("coarse_dirt*3,gravel*2,dirt_path").at(s, x, 0, z));
        for (int k = 0; k < 7; k++) {
            int x = 6 + k * 25;
            Yard.tent(v, x, 5, 11, 15, k % 3 == 1 ? "gray_wool*4,light_gray_wool" : "green_wool*3,green_terracotta*2", s + k);
            for (int z = 7; z < 18; z += 3) for (int q : new int[]{1, 8}) if (r.chance(.7)) m.bed(x + q + (q == 1 ? 0 : 1), g + 1, z, q == 1 ? WE : EA);
            m.loot(x + 2, g + 1, 6, k % 3 == 0 ? "guns" : k % 3 == 1 ? "military" : "survivor"); if (k % 2 == 0) m.loot(x + 8, g + 1, 18, "medicine");
            if (k % 2 == 1) m.spawner(x + 5, g + 1, 11, Mobs.Kind.WALKERS);
            if (k < 6) for (int q = 0; q < 6; q++) { int a = x + 14 + r.i(8), b = r.i(4, 18); if (v.empty(a, g + 1, b)) { v.set(a, g + 1, b, r.pick("create:andesite_casing|smooth_stone", "create:cardboard_block|composter", "spruce_planks", "green_concrete")); if (r.chance(.35)) v.set(a, g + 2, b, "spruce_planks"); } }
        }
        for (int x : new int[]{16, 60, 118, 162}) Yard.sandbags(v, m, x, 26, "military");
        for (int[] q : new int[][]{{3, 3}, {45, 24}, {97, 24}, {140, 24}, {180, 3}}) Yard.flood(v, r, q[0], q[1], 7);
        Wrecks.park(v, r, Wrecks.truck(r, 2), 76, 23, EA); Wrecks.park(v, r, Wrecks.truck(r, 0), 144, 23, EA);
        m.spawner(100, g + 1, 27, Mobs.Kind.SPECIAL);
        return Yard.done(v, r, t, false, .25);
    }

    /* ---------- terminal ---------- */

    static Vox terminal(Rand r, Theme t) {
        int w = 170, d = 44, x1 = w - 1, z0 = 4, z1 = d - 1;
        Vox v = new Vox(w, 32, d, 2);
        int g = v.g, a = g + 6, b = g + 12, top = g + 18;
        long s = r.next();
        Rooms m = new Rooms(v, r);
        B.Mix wall = B.mix("white_concrete*7,light_gray_concrete*2,smooth_quartz"), tile = B.mix("polished_diorite*6,smooth_quartz*2,light_gray_concrete"), up = B.mix("light_gray_concrete*4,polished_andesite*2,smooth_stone");
        String part = "light_gray_concrete", accent = r.pick("cyan_concrete", "orange_concrete", "blue_concrete", "yellow_concrete");
        v.fill(0, g - 1, 0, x1, g - 1, z1, "stone"); v.fill(0, g, 0, x1, g, z0 - 1, B.mix("smooth_stone*4,light_gray_concrete,andesite"), s); v.fill(0, g, z0, x1, g, z1, tile, s);
        v.fill(0, g + 1, 0, x1, v.sy - 1, z1, B.AIR);
        // tres plantas en el centro y dos en las alas
        v.fill(1, a, z0 + 1, x1 - 1, a, z1 - 1, up, s); v.fill(30, b, z0 + 1, 139, b, z1 - 1, up, s);
        for (int[] q : new int[][]{{0, b}, {140, b}}) { int xa = q[0], xb = xa == 0 ? 29 : x1; v.fill(xa, b, z0, xb, b, z1, "smooth_stone"); v.walls(xa, b + 1, z0, xb, b + 1, z1, wall, s); }
        v.fill(57, a, 5, 112, a, 17, B.AIR); v.fill(57, b, 5, 112, b, 17, B.AIR);
        // fachadas: montantes, cristal y cantos de forjado
        for (int y = g + 1; y <= top; y++) for (int x = 0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            boolean ns = z == z0 || z == z1, ew = x == 0 || x == x1, core = x >= 30 && x <= 139;
            if (y > b && !core || y > b && core && !(ns || x == 30 || x == 139) || y <= b && !ns && !ew) continue;
            int u = ns ? x : z, f = (y - g) % 6;
            boolean glass = u % 6 != 0 && f != 0 && !(y > b && !ns) && !(z == z1 && y < a) && f != (z == z1 ? 1 : 9);
            v.set(x, y, z, glass ? Rand.at(s, x / 3, y / 3, z) < .13 * FCConfig.RUIN.get() ? B.AIR : B.s(ns && z == z0 ? "light_blue_stained_glass" : "gray_stained_glass") : f == 0 && ns ? B.s(accent) : wall.at(s, x, y, z));
        }
        // cubierta abovedada con lucernario y cerchas
        for (int x = 30; x <= 139; x++) for (int z = z0; z <= z1; z++) {
            int h = top + 1 + (int) Math.round(6 * Math.sin(Math.PI * (z - z0) / (z1 - z0)));
            boolean sky = z > 19 && z < 28;
            v.set(x, h, z, sky ? r.chance(.12) ? B.AIR : B.s("light_gray_stained_glass") : B.mix(Yard.STEEL + "*6,light_gray_concrete").at(s, x, h, z));
            if (x == 30 || x == 139) for (int k = top + 1; k < h; k++) v.set(x, k, z, wall.at(s, x, k, z));
            else if (x % 12 == 6) v.set(x, h - 1, z, Yard.girder(false));
        }
        for (int x = 6; x < w - 4; x += 12) for (int z : new int[]{18, 30}) for (int y = g + 1; y < (x < 30 || x > 139 ? b : top + 5); y++) if (v.empty(x, y, z)) v.set(x, y, z, "polished_andesite");
        // marquesina y nombre
        for (int x = 24; x <= 145; x++) for (int z = 0; z < z0; z++) v.set(x, g + 5, z, z == 0 ? accent : "smooth_stone");
        for (int x = 24; x <= 145; x += 11) v.fill(x, g + 1, 1, x, g + 4, 1, "andesite_wall");
        int end = 84 + 22;
        Yard.text(v, end, g + 13, z0 - 1, "AEROPUERTO", "black_concrete");
        for (int x : new int[]{26, 50, 70, 84, 98, 118, 142}) { v.fill(x, g + 1, z0, x + 2, g + 3, z0, B.AIR); m.keepOpen(x, z0); m.keepOpen(x + 1, z0); m.keepOpen(x + 2, z0); v.fill(x - 1, g + 4, z0, x + 3, g + 4, z0, accent); }

        /* planta baja: vestíbulo y facturación */
        for (int k = 0; k < 4; k++) {
            int x = 64 + k * 11;
            v.fill(x, g + 1, 25, x + 7, g + 1, 25, "smooth_quartz_slab[type=top]"); v.set(x + 3, g + 1, 25, B.AIR); v.set(x + 7, g + 1, 25, B.AIR);
            for (int q : new int[]{1, 5}) v.set(x + q, g + 2, 25, B.f("observer", NO));
            Yard.belt(v, x, g + 1, 27, EA, 8);
            for (int q = 0; q < 8; q += 2) if (r.chance(.4)) Yard.bag(v, m, r, x + q, g + 2, 27, "airport");
            Yard.sign(v, x + 4, g + 4, 28, NO, "black", "FACTURACION", "" + (k * 4 + 1) + " - " + (k * 4 + 4), "VUELO", "CANCELADO");
        }
        v.fill(57, g + 1, 29, 112, a - 1, 29, part); v.fill(57, g + 5, 29, 112, g + 5, 29, accent);
        for (int x : new int[]{62, 84, 107}) v.fill(x, g + 1, 29, x + 1, g + 3, 29, B.AIR);
        for (int x : new int[]{56, 113}) { v.fill(x, g + 1, 5, x, a - 1, z1 - 1, part); for (int z : new int[]{10, 24}) v.fill(x, g + 1, z, x, g + 4, z + 2, B.AIR); }
        for (int x = 72; x < 100; x += 6) for (int z = 9; z < 17; z += 4) if (r.chance(.8)) { v.fill(x, g + 1, z, x + 3, g + 1, z, "create:gray_seat|gray_carpet"); if (r.chance(.4)) Yard.bag(v, m, r, x + r.i(4), g + 1, z + 1, "airport"); }
        board(v, 74, g + 9, 18, 22); // panel de salidas en el canto del balcón
        // salida de equipajes detrás de facturación
        for (int z : new int[]{32, 36, 40}) for (int x : new int[]{66, 90}) { Yard.belt(v, x, g + 1, z, z == 36 ? WE : EA, 16); if (z == 36) { v.fill(x, g + 1, z, x + 15, g + 1, z, B.AIR); Yard.belt(v, x + 15, g + 1, z, WE, 16); } for (int q = 0; q < 16; q++) if (r.chance(.35)) Yard.bag(v, m, r, x + q, g + 2, z, "airport"); }
        for (int k = 0; k < 14; k++) Yard.bag(v, m, r, r.i(58, 111), g + 1, r.pick(31, 34, 38), "airport");
        for (int x : new int[]{60, 110}) v.fill(x - 1, g + 1, z1, x + 1, g + 4, z1, B.AIR);
        // ala oeste: llegadas y recogida de maletas; aduana y objetos perdidos
        for (int z : new int[]{12, 24, 36}) for (int half = 0; half < 2; half++) {
            int x = half == 0 ? 8 : 32;
            Yard.belt(v, x, g + 1, z, EA, 16); Yard.belt(v, x + 15, g + 1, z + 2, WE, 16);
            for (int q = 0; q < 16; q++) { if (q > 0 && q < 15) v.set(x + q, g + 1, z + 1, Yard.HULL); if (r.chance(.4)) Yard.bag(v, m, r, x + q, g + 2, z + 2 * r.i(2), "airport"); }
            Yard.put(v, x + 8, g + 2, z + 1, Yard.HULL); Yard.sign(v, x + 8, g + 2, z, NO, "yellow", "", "EQUIPAJES", "" + (z / 12 + half * 3));
        }
        // ala este: tiendas y restaurante, con una galería entre medias
        String[] shops = {"restaurant", "shop_clothes", "pharmacy", "bookshop", "diner", "shop_electronics", "shop_food", "bank"};
        for (int k = 0; k < 4; k++) { int x = 114 + k * 14; Yard.room(v, m, shops[k], k == 0 ? 113 : x - 1, 5, x + 13 - (k == 3 ? 1 : 0), 18, g, 5, SO, part); Yard.room(v, m, shops[k + 4], k == 0 ? 113 : x - 1, 27, x + 13 - (k == 3 ? 1 : 0), 42, g, 5, NO, part); }
        v.fill(113, g + 1, 20, 113, g + 4, 25, B.AIR); // la galería sigue abierta hacia el vestíbulo

        /* segunda planta: control y embarque */
        for (int x = 57; x <= 112; x++) v.set(x, a + 1, 18, x % 7 == 0 ? "polished_andesite" : "light_gray_stained_glass");
        for (int x : new int[]{56, 113}) v.fill(x, a + 1, 5, x, b - 1, 24, part);
        v.fill(57, a + 1, 25, 112, b - 1, 25, part);
        for (int k = 0; k < 5; k++) { // arcos y rayos X
            int x = 72 + k * 6;
            v.fill(x, a + 1, 25, x + 4, a + 4, 25, B.AIR);
            v.fill(x, a + 1, 25, x, a + 3, 25, Yard.HULL); v.fill(x + 2, a + 1, 25, x + 2, a + 3, 25, Yard.HULL); v.set(x + 1, a + 3, 25, k % 2 == 0 ? "redstone_lamp" : Yard.HULL);
            for (int z = 23; z <= 27; z++) v.set(x + 3, a + 1, z, "smooth_stone_slab[type=top]");
            v.fill(x + 3, a + 2, 25, x + 3, a + 3, 25, "black_concrete"); Yard.bag(v, m, r, x + 3, a + 2, 24, "airport"); Yard.bag(v, m, r, x + 3, a + 2, 26, "airport");
        }
        Yard.sign(v, 71, a + 3, 24, NO, "red", "CONTROL DE", "SEGURIDAD", "NADIE PASA", "SIN CUARENTENA");
        for (int half = 0; half < 2; half++) for (int k = 0; k < 3; k++) {
            int xa = half == 0 ? k * 18 : 114 + k * 18, xb = Math.min(half == 0 ? 56 : x1, xa + 18);
            Yard.room(v, m, new String[]{"shop_clothes", "diner", "security", "bookshop", "shop_electronics", "lobby"}[k + half * 3].replace("security", "storage"), half == 0 ? xa : xa - 1, 5, xb, 17, a, 5, SO, part);
        }
        for (int x = 6; x < 164; x += 8) for (int z : new int[]{29, 33, 37}) { // bancos de las puertas
            if (x > 55 && x < 72 || !v.empty(x, a + 1, z) || r.chance(.15)) continue;
            for (int q = 0; q < 5; q++) if (v.empty(x + q, a + 1, z) && r.chance(.9)) v.set(x + q, a + 1, z, B.f("create:" + (half(x) ? "blue" : "gray") + "_seat|polished_andesite_slab", NO));
            for (int q = 0; q < 2; q++) Yard.bag(v, m, r, x + r.i(6), a + 1, z + 1, "airport");
        }
        for (int k = 0; k < 3; k++) { // puertas, en línea con las pasarelas
            int x = 17 + 56 * k;
            v.fill(x, a + 1, z1, x + 2, a + 3, z1, B.AIR); v.fill(x - 1, a + 4, z1, x + 3, a + 4, z1, accent);
            v.fill(x + 5, a + 1, 40, x + 8, a + 1, 40, "smooth_quartz_slab[type=top]"); v.set(x + 6, a + 2, 40, B.f("observer", SO));
            Yard.sign(v, x + 4, a + 3, z1 - 1, NO, "black", "PUERTA", "A" + (k + 1), k == 1 ? "EVACUACION" : "CERRADA");
        }
        /* tercera: oficinas, sala de crisis y comedor con vistas al vestíbulo */
        for (int x = 57; x <= 112; x++) v.set(x, b + 1, 18, x % 7 == 0 ? "polished_andesite" : "light_gray_stained_glass");
        for (int x : new int[]{56, 113}) { v.fill(x, b + 1, 5, x, top, 17, part); }
        Yard.room(v, m, "server", 30, 5, 43, 17, b, 6, SO, part); Yard.room(v, m, "meeting", 43, 5, 56, 17, b, 6, SO, part);
        Yard.room(v, m, "office", 113, 5, 126, 17, b, 6, SO, part); Yard.room(v, m, "living", 126, 5, 139, 17, b, 6, SO, part);
        Yard.room(v, m, "office", 30, 27, 46, 43, b, 6, NO, part); Yard.room(v, m, "office", 122, 27, 139, 43, b, 6, NO, part);
        m.furnish("diner", 74, 27, 108, 41, b + 1, 5);
        // escaleras: dos al control y una más arriba, ya pasado el control
        for (int f = 0; f < 2; f++) { Yard.stairs(v, f == 0 ? 62 : 107, g, 19, f == 0 ? EA : WE, 6, 4, "polished_diorite_stairs", "smooth_quartz"); Yard.rails(v, f == 0 ? 62 : 107, a + 1, 19, f == 0 ? EA : WE, 6, 4); }
        Yard.stairs(v, 58, a, 32, EA, 6, 4, "polished_diorite_stairs", "smooth_quartz"); Yard.rails(v, 58, b + 1, 32, EA, 6, 4);
        // generadores: por toda la terminal
        for (int[] q : new int[][]{{68, 7, 0}, {100, 7, 0}, {83, 14, 0}, {64, 34, 0}, {103, 38, 0}, {28, 20, 0}, {5, 32, 0}, {50, 32, 0}, {140, 22, 0}, {160, 24, 0}, {12, 26, 6}, {44, 35, 6}, {90, 31, 6}, {130, 31, 6}, {160, 27, 6}, {92, 21, 6}, {50, 22, 12}, {90, 22, 12}, {120, 22, 12}})
            if (v.empty(q[0], g + q[2] + 1, q[1])) m.spawner(q[0], g + q[2] + 1, q[1], r.chance(.25) ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS);
        for (int[] q : new int[][]{{3, 6, 0}, {54, 41, 0}, {58, 41, 0}, {111, 41, 0}, {70, 23, 0}, {71, 24, 6}, {103, 24, 6}, {2, 41, 6}, {167, 41, 6}, {110, 41, 6}, {71, 40, 12}, {118, 19, 12}, {33, 20, 12}})
            if (v.empty(q[0], g + q[2] + 1, q[1])) m.loot(q[0], g + q[2] + 1, q[1], r.pick("airport", "airport", "medicine", "food"));
        // un ala reventada, con sus escombros
        double ruin = FCConfig.RUIN.get();
        if (ruin > 0) {
            Finish.blast(v, r, 152, b + 1, 8, 7 * Math.min(1.3, ruin)); Finish.blast(v, r, r.i(40, 50), top + 2, 34, 5 * Math.min(1.3, ruin));
            Finish.rubble(v, r, 152, 9, 7, 3, B.mix(Yard.RUBBLE));
        }
        return Yard.done(v, r, t, true, .35);
    }

    private static boolean half(int x) { return x / 8 % 2 == 0; }

    /** Panel de salidas: letras apagadas en filas de colores. */
    private static void board(Vox v, int x, int y, int z, int w) {
        for (int a = 0; a < w; a++) for (int k = 0; k < 5; k++) v.set(x + a, y + k, z, k == 0 || k == 4 || a == 0 || a == w - 1 || k == 2 ? "black_concrete" : Rand.at(77, a, k, w) < .55 ? "yellow_terracotta" : "gray_concrete");
        for (int a = 2; a < w - 3; a += 6) { Yard.sign(v, x + a, y + 3, z - 1, NO, "yellow", "SALIDAS", "CANCELADO"); Yard.sign(v, x + a, y + 1, z - 1, NO, "red", "EVACUACION", "PUERTA A2"); }
    }

    /* ---------- torre de control ---------- */

    static Vox tower(Rand r, Theme t) {
        Vox v = new Vox(21, 72, 21, 2);
        int g = v.g, top = g + 48, c = 10;
        long s = r.next();
        Rooms m = new Rooms(v, r);
        B.Mix wall = B.mix("white_concrete*8,light_gray_concrete*2,calcite"), low = B.mix("light_gray_concrete*5,stone_bricks,andesite");
        v.fill(0, g, 0, 20, g, 20, "polished_andesite"); v.fill(1, g + 1, 1, 19, g + 5, 19, B.AIR);
        v.walls(0, g + 1, 0, 20, g + 5, 20, low, s); v.fill(0, g + 6, 0, 20, g + 6, 20, "smooth_stone"); v.walls(0, g + 7, 0, 20, g + 7, 20, low, s);
        for (int k = 3; k < 18; k += 4) for (int q = 0; q < 2; q++) { v.set(k + q, g + 3, 20, "gray_stained_glass"); v.set(0, g + 3, k + q, "gray_stained_glass"); v.set(20, g + 3, k + q, "gray_stained_glass"); }
        // fuste de 9x9 con la escalera dentro
        v.walls(6, g + 1, 6, 14, top, 14, wall, s);
        for (int y = g + 9; y < top - 3; y++) if ((y - g) % 6 < 3) { v.set(c, y, 6, "gray_stained_glass"); v.set(c, y, 14, "gray_stained_glass"); }
        for (int y : new int[]{g + 20, g + 21, g + 34, g + 35}) for (int x = 6; x <= 14; x++) for (int z = 6; z <= 14; z++) if (x == 6 || x == 14 || z == 6 || z == 14) v.set(x, y, z, "orange_concrete");
        // cabina ochavada, más ancha que el fuste
        for (int y = top - 4; y <= top + 6; y++) for (int x = 0; x < 21; x++) for (int z = 0; z < 21; z++) {
            int ax = Math.abs(x - c), az = Math.abs(z - c);
            double q = Math.max(Math.max(ax, az), (ax + az) / 1.42);
            double R = y < top ? 5.5 + (y - top + 4) * 1.1 : y == top + 6 ? 9.6 : 9.5;
            boolean shaft = ax < 4 && az < 4;
            if (q > R) continue;
            if (y < top) { if (!shaft && (ax > 4 || az > 4)) v.set(x, y, z, wall.at(s, x, y, z)); }
            else if (y == top) v.set(x, y, z, "gray_concrete");
            else if (y == top + 6) v.set(x, y, z, q > R - 1 ? "orange_concrete" : "smooth_stone");
            else if (q > R - 1) v.set(x, y, z, y == top + 1 ? B.s("white_concrete") : y == top + 5 ? B.s("light_gray_concrete") : (ax == 9 || az == 9) && Math.min(ax, az) % 4 == 3 ? B.s("iron_block") : Rand.at(s, x, y, z) < .18 * FCConfig.RUIN.get() ? B.AIR : B.s("light_blue_stained_glass"));
            else v.set(x, y, z, B.AIR);
        }
        v.fill(9, top, 12, 11, top, 13, "gray_concrete");
        v.fill(7, g + 6, 7, 13, g + 6, 13, B.AIR);
        Yard.spiral(v, 7, g, 7, 16, "polished_andesite_stairs", "polished_andesite");
        v.fill(9, top, 12, 11, top, 13, "gray_concrete");
        v.fill(7, top, 12, 8, top, 13, B.AIR); // sitio para la cabeza en el último rellano
        for (int z = 9; z <= 13; z++) v.set(9, top + 1, z, Yard.BARS); // baranda del hueco
        for (int x = 7; x <= 9; x++) v.set(x, top + 1, 14, Yard.BARS);
        v.fill(6, g + 1, 7, 6, g + 3, 8, B.AIR); m.keepOpen(6, 7); m.keepOpen(6, 8);
        v.fill(9, g + 1, 0, 11, g + 3, 0, B.AIR); m.keepOpen(9, 0); m.keepOpen(10, 0); m.keepOpen(11, 0);
        Yard.sign(v, 12, g + 3, 5, NO, "black", "TORRE", "DE CONTROL"); Yard.sign(v, 5, g + 3, 9, WE, "black", "CABINA", "48 m");
        m.furnish("server", 15, 6, 19, 19, g + 1, 5); m.furnish("office", 1, 15, 14, 19, g + 1, 5);
        m.spawner(4, g + 1, 12, Mobs.Kind.WALKERS); m.spawner(16, g + 1, 3, Mobs.Kind.WALKERS); m.loot(1, g + 1, 1, "electronics"); m.loot(19, g + 1, 1, "tools");
        // consolas alrededor, mirando a la pista
        for (int k = 5; k <= 15; k++) { console(v, r, k, top + 1, 17, SO); if (k != 10) console(v, r, k, top + 1, 3, NO); console(v, r, 17, top + 1, k, EA); }
        for (int k = 6; k <= 14; k += 4) { v.set(k, top + 1, 15, B.f("create:black_seat|dark_oak_stairs", NO)); if (k != 10) v.set(15, top + 1, k, "create:black_seat|air"); }
        m.loot(4, top + 1, 14, "electronics", EA); m.loot(4, top + 1, 6, "airport", EA); m.loot(4, top + 1, 5, "military", EA); m.spawner(13, top + 1, 13, Mobs.Kind.SPECIAL);
        v.set(8, top + 1, 15, "red_bed[part=foot,facing=west]|red_carpet"); v.set(7, top + 1, 15, "red_bed[part=head,facing=west]|red_carpet"); v.set(12, top + 1, 5, "campfire[lit=false]");
        // cubierta: antenas y baliza
        for (int k = 1; k <= 9; k++) v.set(c, top + 6 + k, c, k < 9 ? "andesite_wall" : "redstone_lamp");
        for (int[] q : new int[][]{{5, 8, 4}, {14, 6, 3}, {13, 14, 5}}) for (int k = 1; k <= q[2]; k++) v.set(q[0], top + 6 + k, q[1], "lightning_rod");
        v.fill(5, top + 7, 12, 7, top + 8, 14, Yard.STEEL);
        for (int k = 2; k < 19; k += 5) v.set(k, g + 7, 3, "create:encased_fan[facing=up]|dispenser[facing=up]");
        return Yard.done(v, r, t, false, .3);
    }

    private static void console(Vox v, Rand r, int x, int y, int z, Direction f) {
        if (!v.empty(x, y, z)) return;
        v.set(x, y, z, r.chance(.6) ? "polished_blackstone" : "gray_concrete");
        v.set(x, y + 1, z, B.f(r.pick("lectern", "observer", "heavy_weighted_pressure_plate", "daylight_detector", "lever[face=floor]", "repeater", "comparator"), f.getOpposite()));
    }

    /* ---------- hangares ---------- */

    /** Nave de cubierta curva abierta al sur, con las puertas correderas a medio cerrar. */
    private static Vox shed(Rand r, int w, int d, int eave, int rise, int sy) {
        Vox v = new Vox(w, sy, d, 2);
        int g = v.g;
        long s = r.next();
        B.Mix skin = B.mix(Yard.STEEL + "*7,light_gray_concrete*2,createdeco:industrial_iron_hull|gray_concrete");
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix("smooth_stone*8,light_gray_concrete,stone"), s);
        for (int x = 0; x < w; x++) {
            int h = g + eave + (int) Math.round(rise * Math.sin(Math.PI * x / (w - 1)));
            int next = g + eave + (int) Math.round(rise * Math.sin(Math.PI * (x < w / 2 ? x + 1 : x - 1) / (w - 1)));
            for (int z = 0; z < d; z++) {
                boolean rib = z % 10 == 4, hole = Noise.fbm(s ^ 5, x * .12, z * .12) > .72;
                for (int y = g + 1; y < h; y++) v.set(x, y, z, z == 0 || x == 0 || x == w - 1 ? (y - g) == eave - 3 && (x + z) % 4 > 1 ? B.s("light_gray_stained_glass") : skin.at(s, x, y, z) : B.AIR);
                for (int y = h; y < Math.max(h + 1, next); y++) if (!hole || rib) v.set(x, y, z, x % 11 == 5 && !rib ? B.s("light_gray_stained_glass") : skin.at(s, x, y, z));
                if (rib && x > 0 && x < w - 1) v.set(x, h - 1, z, Yard.girder(true));
                if (rib && (x == 1 || x == w - 2)) for (int y = g + 1; y < h - 1; y++) v.set(x, y, z, Yard.girderUp());
            }
            // dintel y hojas de la puerta
            boolean leaf = x < w / 9 || x >= w - w / 9 || x > w * 7 / 10;
            for (int y = g + 1; y < h; y++) if (y >= g + eave + rise * .75 || leaf && x != w - 4 || x == 0 || x == w - 1) v.set(x, y, d - 1, x % 6 == 0 ? B.s("gray_concrete") : skin.at(s ^ 9, x, y, 1));
        }
        return v;
    }

    static Vox hangar(Rand r, Theme t) {
        int w = 66, d = 70;
        Vox v = shed(r, w, d, 12, 15, 34);
        int g = v.g;
        v.paste(Plane.airliner(r, true, r.d(.12, .3)), 8, 0, 6);
        Rooms m = new Rooms(v, r);
        // andamio junto a la cola, taller y oficina
        for (int y = g + 4; y <= g + 12; y += 4) for (int x = 40; x <= 46; x++) for (int z = 50; z <= 53; z++) Yard.put(v, x, y, z, Yard.CATWALK);
        for (int x : new int[]{40, 46}) for (int z : new int[]{50, 53}) for (int y = g + 1; y <= g + 12; y++) Yard.put(v, x, y, z, Yard.girderUp());
        for (int y = g + 1; y <= g + 12; y++) v.set(43, y, 53, "ladder[facing=south]");
        for (int y = g + 1; y <= g + 12; y++) v.set(43, y, 52, Yard.HULL);
        m.workshop(2, 2, 12, 12, g + 1);
        Yard.room(v, m, "office", 52, 1, 64, 11, g, 4, SO, "light_gray_concrete"); v.fill(52, g + 5, 1, 64, g + 5, 11, "smooth_stone");
        for (int k = 0; k < 8; k++) { int z = 20 + k * 5; if (v.empty(63, g + 1, z)) { v.set(63, g + 1, z, "create:andesite_casing"); if (r.chance(.5)) m.loot(63, g + 2, z, r.pick("tools", "industrial", "garage")); else v.set(63, g + 2, z, "create:fluid_tank|cauldron"); } }
        Wrecks.park(v, r, Wrecks.truck(r, 0), 3, 40, NO); Wrecks.park(v, r, Wrecks.car(r, 1), 55, 58, NO);
        for (int[] q : new int[][]{{5, 18}, {58, 34}, {20, 64}, {48, 62}}) if (v.empty(q[0], g + 1, q[1])) m.spawner(q[0], g + 1, q[1], Mobs.Kind.WALKERS);
        return Yard.done(v, r, t, false, .4);
    }

    static Vox small(Rand r, Theme t) {
        int w = 36, d = 46;
        Vox v = shed(r, w, d, 7, 6, 20);
        int g = v.g;
        v.paste(Plane.light(r), 4, g, 8); v.paste(Plane.light(r), 20, g, 14); v.paste(Plane.light(r).facing(r.pick(EA, WE)), 6, g, 28);
        Rooms m = new Rooms(v, r);
        m.workshop(24, 1, 34, 8, g + 1);
        m.loot(1, g + 1, 1, "tools"); m.loot(2, g + 1, 1, "airport"); m.loot(34, g + 1, 30, "garage"); m.loot(34, g + 1, 31, "vehicle");
        m.spawner(18, g + 1, 26, Mobs.Kind.WALKERS); m.spawner(28, g + 1, 36, Mobs.Kind.WALKERS);
        for (int k = 0; k < 5; k++) Yard.put(v, 1, g + 1, 12 + k * 6, r.pick("create:fluid_tank|cauldron", "create:andesite_casing", "anvil"));
        return Yard.done(v, r, t, false, .4);
    }

    /* ---------- depósito, radar, aparcamiento y cuarentena ---------- */

    static Vox fuel(Rand r, Theme t) {
        int w = 62, d = 38, burnt = r.i(3);
        Vox v = new Vox(w, 18, d, 2);
        int g = v.g;
        long s = r.next();
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix("gravel*3,andesite,light_gray_concrete*2,stone"), s);
        v.walls(0, g + 1, 0, w - 1, g + 1, d - 1, B.mix("light_gray_concrete*4,stone_bricks"), s);
        for (int x : new int[]{8, 30, 52}) { v.fill(x, g + 1, 0, x + 3, g + 1, 0, B.AIR); v.fill(x, g + 1, d - 1, x + 3, g + 1, d - 1, B.AIR); }
        Rooms m = new Rooms(v, r);
        for (int k = 0; k < 3; k++) {
            int cx = 10 + k * 20, cz = 13, R = 8, h = 10;
            for (int y = g + 1; y <= g + h; y++) for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
                double q = Math.hypot(x, z);
                if (q > R + .4) continue;
                boolean ring = q > R - .6;
                if (k == burnt && ring && y > g + 3 + Noise.n2(s, x * .3, z * .3) * 9) continue;
                if (k == burnt && y == g + h) continue;
                v.set(cx + x, y, cz + z, ring || y == g + h ? B.s(k == burnt ? Rand.at(s, x, y, z) < .5 ? "polished_blackstone" : "gray_concrete" : y == g + 6 ? "red_concrete" : Rand.at(s, x, y, z) < .8 ? "white_concrete" : "light_gray_concrete") : B.AIR);
            }
            if (k == burnt) { for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) if (Math.hypot(x, z) < 7) v.set(cx + x, g, cz + z, B.mix("coal_block,blackstone*3,magma_block,cobbled_deepslate").at(s, x, 0, z)); v.fill(cx - 1, g + 1, cz + R - 1, cx + 1, g + 3, cz + R + 1, B.AIR); m.loot(cx + 3, g + 1, cz, "industrial"); m.spawner(cx - 2, g + 1, cz - 2, Mobs.Kind.SPECIAL); }
            else { for (int y = g + 1; y <= g + h; y++) v.set(cx, y, cz + R + 1, "ladder[facing=south]"); for (int q = -7; q <= 7; q++) { Yard.put(v, cx + q, g + h + 1, cz + R - Math.abs(q) * 2 / 3, Yard.BARS); } v.set(cx, g + h + 1, cz + R, B.AIR); m.loot(cx - 2, g + h + 1, cz, "industrial"); }
            for (int z = cz + R + 1; z < 27; z++) Yard.put(v, cx + 3, g + 1, z, "create:fluid_pipe[north=true,south=true,east=false,west=false,up=false,down=false]|andesite_wall");
        }
        v.fill(8, g + 1, 27, 54, g + 1, 27, "create:fluid_pipe[north=false,south=false,east=true,west=true,up=false,down=false]|andesite_wall");
        for (int x : new int[]{20, 40}) v.set(x, g + 1, 27, B.AIR);
        Wrecks.park(v, r, Wrecks.truck(r, 1), 14, 29, EA); Wrecks.park(v, r, Wrecks.truck(r, 1), 38, 30, WE);
        m.spawner(28, g + 1, 33, Mobs.Kind.WALKERS); m.loot(58, g + 1, 34, "tools"); m.loot(3, g + 1, 34, "garage"); Yard.flood(v, r, 2, 2, 8); Yard.flood(v, r, 59, 35, 8);
        return Yard.done(v, r, t, false, .4);
    }

    static Vox radar(Rand r, Theme t) {
        Vox v = new Vox(20, 32, 20, 2);
        int g = v.g, h = g + 16;
        v.fill(3, g, 3, 16, g, 16, "smooth_stone");
        for (int y = g + 1; y < h; y++) for (int x : new int[]{5, 14}) for (int z : new int[]{5, 14}) v.set(x, y, z, Yard.girderUp());
        for (int y = g + 5; y <= h; y += 5) for (int k = 6; k < 14; k++) for (int q : new int[]{5, 14}) { v.set(k, y, q, Yard.girder(true)); v.set(q, y, k, Yard.girder(false)); }
        v.fill(4, h, 4, 15, h, 15, Yard.STEEL);
        for (int k = 4; k < 16; k++) for (int q : new int[]{4, 15}) { v.set(k, h + 1, q, Yard.BARS); v.set(q, h + 1, k, Yard.BARS); }
        v.fill(9, g + 1, 8, 9, h, 8, Yard.HULL); for (int y = g + 1; y <= h; y++) v.set(9, y, 9, "ladder[facing=south]");
        // plato inclinado hacia el norte
        v.fill(9, h + 1, 11, 10, h + 5, 12, "light_gray_concrete");
        for (int x = -8; x <= 8; x++) for (int q = -5; q <= 5; q++) { double k = x * x / 64. + q * q / 25.; if (k <= 1.02) { int z = 10 - (int) Math.round(k * 4); Yard.put(v, 10 + x, h + 8 + q, z, k > .8 ? "orange_concrete" : (x + q) % 4 == 0 ? "light_gray_concrete" : "white_concrete"); if (k > .3) Yard.put(v, 10 + x, h + 8 + q, z + 1, "light_gray_concrete"); } }
        for (int z = 4; z < 10; z++) Yard.put(v, 10, h + 8, z, "end_rod[facing=north]");
        v.fill(10, h + 6, 11, 10, h + 8, 11, "light_gray_concrete");
        Rooms m = new Rooms(v, r);
        m.loot(14, h + 1, 14, "electronics"); m.loot(5, h + 1, 14, "airport"); m.spawner(12, g + 1, 12, Mobs.Kind.WALKERS); v.set(12, g + 1, 7, "create:andesite_casing"); m.loot(13, g + 1, 7, "electronics");
        return Yard.done(v, r, t, false, .3);
    }

    static Vox lot(Rand r, Theme t) {
        int w = 78, d = 29;
        Vox v = new Vox(w, 8, d, 1);
        int g = v.g;
        long s = r.next();
        B.Mix tar = B.mix("gray_concrete*8,gray_concrete_powder,cyan_terracotta,gravel"), crack = B.mix("grass_block*3,coarse_dirt,gravel");
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            boolean row = z < 7 || z > 10 && z < 18 || z > 21;
            v.set(x, g, z, Math.abs(Noise.n2(s, x * .09, z * .09) - .5) < .022 ? crack.at(s, x, 0, z) : row && x % 5 == 0 ? B.s("white_concrete") : tar.at(s, x, 0, z));
        }
        for (int x = 1; x < w - 5; x += 5) for (int z : new int[]{0, 11, 22}) if (r.chance(.55)) Wrecks.park(v, r, Wrecks.anyCar(r), x, z, r.pick(NO, SO));
        Rooms m = new Rooms(v, r);
        for (int x = 15; x < w; x += 24) for (int z : new int[]{9, 19}) if (v.empty(x, g + 1, z)) { for (int k = 1; k < 6; k++) v.set(x, g + k, z, "andesite_wall"); v.set(x, g + 6, z, "redstone_lamp"); }
        m.spawner(20 + r.i(30), g + 1, 8, Mobs.Kind.WALKERS); m.spawner(20 + r.i(30), g + 1, 20, Mobs.Kind.WALKERS);
        return Yard.done(v, r, t, false, .3);
    }

    /** Campamento de evacuación: triaje, tiendas, duchas de descontaminación y fosa. */
    static Vox quarantine(Rand r, Theme t) {
        int w = 96, d = 31;
        Vox v = new Vox(w, 14, d, 2);
        int g = v.g;
        long s = r.next();
        Rooms m = new Rooms(v, r);
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) if (Noise.fbm(s, x * .1, z * .1) > .47) v.set(x, g, z, B.mix("coarse_dirt*3,gravel*2,dirt_path").at(s, x, 0, z));
        // cerca interior con alambre
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) if ((x == 0 || z == 0 || x == w - 1 || z == d - 1) && !(z == d - 1 && Math.abs(x - 47) < 4) && Noise.n2(s ^ 7, x * .15, z * .15) < .72) { v.fill(x, g + 1, z, x, g + 2, z, Yard.BARS); if (r.chance(.35)) v.set(x, g + 3, z, "cobweb"); }
        String[] cloth = {"white_wool*6,light_gray_wool", "green_wool*3,green_terracotta*2", "white_wool*6,light_gray_wool", "gray_wool*4,light_gray_wool", "green_wool*3,green_terracotta*2", "white_wool*5,light_gray_wool"};
        for (int k = 0; k < 6; k++) {
            int x = 4 + k * 15 + (k > 2 ? 4 : 0);
            Yard.tent(v, x, 3, 9, 13, cloth[k], s + k);
            for (int z = 5; z < 14; z += 3) for (int q : new int[]{1, 6}) { if (r.chance(.75)) { m.bed(x + q + (q == 1 ? 0 : 1), g + 1, z, q == 1 ? WE : EA); } }
            m.loot(x + (k % 2 == 0 ? 2 : 6), g + 1, 4, k % 3 == 0 ? "medicine" : k % 3 == 1 ? "survivor" : "camp"); if (k % 2 == 1) m.loot(x + 1, g + 1, 13, "medicine");
            m.spawner(x + 4, g + 1, 9, Mobs.Kind.WALKERS);
        }
        // paso de control y duchas
        for (int k = 0; k < 3; k++) { int x = 38 + k * 6; v.fill(x, g + 1, 23, x, g + 4, 23, "yellow_concrete"); v.fill(x + 4, g + 1, 23, x + 4, g + 4, 23, "yellow_concrete"); v.fill(x, g + 4, 23, x + 4, g + 4, 23, k == 1 ? "black_concrete" : "yellow_concrete"); }
        Yard.sign(v, 46, g + 4, 24, SO, "white", "CUARENTENA", "TRIAJE", "FORMEN FILA");
        Yard.sandbags(v, m, 34, 26, "military"); Yard.sandbags(v, m, 56, 26, "military"); Yard.sandbags(v, m, 90, 20, "military");
        for (int[] q : new int[][]{{2, 28}, {30, 20}, {66, 20}, {93, 2}}) Yard.flood(v, r, q[0], q[1], 7);
        Wrecks.park(v, r, Wrecks.truck(r, 2), 8, 19, EA); Wrecks.park(v, r, Wrecks.bus(r), 68, 24, EA); Wrecks.park(v, r, Wrecks.tank(r), 22, 23, SO);
        for (int k = 0; k < 26; k++) { int x = r.i(68, 90), z = r.i(17, 22); if (v.empty(x, g + 1, z)) v.set(x, g + 1, z, r.pick("white_wool", "white_carpet", "bone_block", "skeleton_skull", "white_carpet")); }
        m.loot(47, g + 1, 19, "food"); m.loot(48, g + 1, 19, "hold"); m.loot(49, g + 1, 19, "medicine"); m.spawner(78, g + 1, 16, Mobs.Kind.SPECIAL);
        return Yard.done(v, r, t, false, .25);
    }
}
