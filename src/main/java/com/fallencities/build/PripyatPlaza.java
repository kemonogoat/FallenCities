package com.fallencities.build;

import com.fallencities.plan.Big;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * Plaza central de Prípiat, 139 x 139 con el frente al norte. Al fondo el palacio de cultura, a un lado el hotel, al otro el
 * supermercado con el restaurante encima, y la pérgola curva que va de este al palacio.
 */
public final class PripyatPlaza {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    private static final String CONCRETE = "white_concrete*5,calcite,light_gray_concrete";

    private PripyatPlaza() {}

    public static List<Big.Piece> pieces() {
        List<Big.Piece> l = new ArrayList<>();
        l.add(new Big.Piece(30, 96, PW, PD, 0, (r, k, t) -> PripyatHalls.letters(done(palace(r), r, k, t, true), r, PW / 2, TOP, 4, "ЭНЕРГЕТИК", "red_terracotta")));
        l.add(new Big.Piece(1, 48, 24, 60, 0, (r, k, t) -> PripyatHalls.hotelSign(done(PripyatHalls.hotel(r, 60, 24), r, k, t, true), r).facing(E)));
        l.add(new Big.Piece(110, 8, 28, 62, 0, (r, k, t) -> PripyatHalls.letters(done(store(r), r, k, t, true), r, 31, 13, 3, "РЕСТОРАН", "red_terracotta").facing(W)));
        l.add(new Big.Piece(PX, PZ, 46, 40, 0, (r, k, t) -> done(pergola(r), r, k, t, false)));
        l.add(new Big.Piece(61, 38, 17, 17, 0, (r, k, t) -> done(fire(), r, k, t, false)));
        for (int[] q : new int[][]{{30, 10}, {30, 26}, {30, 58}, {30, 74}, {90, 10}, {90, 26}, {90, 58}, {50, 10}, {72, 10}}) l.add(new Big.Piece(q[0], q[1], 17, 7, 0, (r, k, t) -> planter(r)));
        for (int z = 22; z < 96; z += 16) for (int x : new int[]{50, 86}) l.add(new Big.Piece(x, z, 3, 1, 0, (r, k, t) -> lamp(r)));
        l.add(new Big.Piece(0, 0, 27, 46, 0, (r, k, t) -> PripyatPark.grove(r, 27, 46, .55)));
        l.add(new Big.Piece(0, 110, 28, 29, 0, (r, k, t) -> PripyatPark.grove(r, 28, 29, .7)));
        l.add(new Big.Piece(92, 119, 47, 20, 0, (r, k, t) -> PripyatPark.grove(r, 47, 20, .7)));
        return List.copyOf(l);
    }

    private static Vox done(Vox v, Rand r, double decay, Theme th, boolean mobs) {
        if (mobs) Mobs.fill(v, r, Mobs.Kind.WALKERS);
        PripyatBuild.finish(v, r, decay, th);
        return v;
    }

    /* ---------- palacio de cultura ---------- */

    private static final int PW = 60, PD = 42, G = 1, F = G + 2, TOP = F + 12;

    /** Palacio de cultura Energetik: columnata, vestíbulo con mural, teatro con torre de escena, gimnasio y biblioteca. */
    static Vox palace(Rand r) {
        Vox v = new Vox(PW, TOP + 16, PD, G);
        var k = new PripyatHomes.Look(CONCRETE, "light_gray_concrete", null, "iron_trapdoor", "smooth_quartz");
        Arch a = PripyatHomes.arch(v, r, k);
        int x1 = PW - 1, z1 = PD - 1;
        B.Mix wall = B.mix(CONCRETE), marble = B.mix("polished_diorite*5,polished_andesite*2,smooth_stone");
        // basamento con escalinata
        v.fill(0, 0, 2, x1, F, z1, "smooth_stone");
        v.fill(0, F, 2, x1, F, 7, B.mix("polished_andesite*4,andesite,smooth_stone,cracked_stone_bricks"), a.seed);
        for (int x = 8; x <= 51; x++) { v.set(x, F, 1, "stone_brick_stairs[facing=south]"); v.set(x, G + 1, 1, "stone_bricks"); v.set(x, G + 1, 0, "stone_brick_stairs[facing=south]"); }
        // cuerpo
        v.walls(0, F + 1, 7, x1, TOP, z1, wall, a.seed);
        v.fill(1, F, 8, x1 - 1, F, z1 - 1, marble, a.seed);
        a.air(1, F + 1, 8, x1 - 1, TOP - 1, z1 - 1);
        v.fill(0, TOP, 2, x1, TOP, z1, "smooth_stone");
        v.fill(0, TOP - 1, 2, x1, TOP + 1, 2, wall, a.seed);
        for (int x : new int[]{0, x1}) { v.fill(x, TOP - 1, 3, x, TOP - 1, 6, wall, a.seed); v.fill(x, TOP + 1, 3, x, TOP + 1, z1, wall, a.seed); }
        v.fill(0, TOP + 1, z1, x1, TOP + 1, z1, wall, a.seed);
        for (int x = 2; x < PW; x += 5) v.fill(x, F + 1, 3, x, TOP - 1, 3, "quartz_pillar");
        // fachada acristalada en dos alturas
        for (int x = 1; x < x1; x++) for (int y = F + 1; y < TOP - 1; y++)
            v.set(x, y, 7, x % 5 == 2 || y == F + 6 ? "light_gray_concrete" : y == F + 1 ? "white_concrete" : r.chance(.3) ? "air" : "light_gray_stained_glass_pane");
        for (int x : new int[]{24, 29, 34}) { v.fill(x - 1, F + 1, 7, x + 2, F + 3, 7, "light_gray_concrete"); v.door(x, F + 1, 7, "birch_door", N, r.chance(.6), false); v.door(x + 1, F + 1, 7, "birch_door", N, true, true); }
        // vestíbulo: doble altura en el centro y galerías a los lados
        v.fill(1, F + 1, 18, x1 - 1, TOP - 1, 18, a.inner, a.seed);
        for (int s = 0; s < 2; s++) {
            int xa = s == 0 ? 1 : 42, xb = s == 0 ? 17 : x1 - 1, st = s == 0 ? 3 : 55, edge = s == 0 ? 17 : 42;
            v.fill(xa, F + 6, 8, xb, F + 6, 17, marble, a.seed);
            a.stairs(st, 10, F, 6);
            for (int z = 8; z <= 17; z++) v.set(edge, F + 7, z, "iron_bars");
            for (int q : new int[]{st - 1, st + 2}) for (int z = 11; z <= 15; z++) v.set(q, F + 7, z, "iron_bars"); // barandilla del hueco
            for (int q = st - 1; q <= st + 2; q++) v.set(q, F + 7, 15, "iron_bars");
            for (int x : s == 0 ? new int[]{8, 14} : new int[]{45, 51}) v.fill(x, F + 1, 12, x, F + 5, 12, "smooth_quartz");
            for (int x = s == 0 ? 9 : 44; x < (s == 0 ? 15 : 50); x += 4) { a.rooms.sofa(x, F + 1, 16, N); v.set(x, F + 7, 16, r.pick("potted_dead_bush", "composter", "birch_stairs[facing=south]")); }
        }
        PripyatHalls.mosaic(v, 20, F + 4, 17, 20, 7, true);
        for (int x = 26; x <= 33; x++) { v.set(x, F + 1, 14, "polished_diorite"); if (x % 3 == 0) v.set(x, F + 2, 14, r.pick("flower_pot", "candle", "black_stained_glass_pane")); } // guardarropa
        a.rooms.loot(27, F + 1, 15, "office", S); a.rooms.loot(32, F + 1, 15, "trash", S);
        theatre(a);
        gym(a);
        // ala derecha: abajo ensayos y camerinos, arriba biblioteca
        v.fill(46, F + 1, 19, 46, TOP - 1, z1 - 1, a.inner, a.seed);
        v.fill(47, F + 6, 19, x1 - 1, F + 6, z1 - 1, a.floor, a.seed);
        v.fill(47, F + 1, 29, x1 - 1, F + 5, 29, a.inner, a.seed); v.fill(47, F + 7, 29, x1 - 1, TOP - 1, 29, a.inner, a.seed);
        for (int f = 0; f < 2; f++) {
            int y = F + 1 + f * 6;
            a.innerDoor(52, y, 18, S); a.innerDoor(50, y, 29, S);
            if (f == 0) a.innerDoor(46, y, 36, W); // de camerinos a escena, dos escalones más arriba
            a.rooms.furnish(f == 0 ? "meeting" : "library", 47, 19, x1 - 1, 28, y, 5);
            a.rooms.furnish(f == 0 ? "shop_clothes" : "office", 47, 30, x1 - 1, z1 - 1, y, 5);
            for (int z = 21; z < z1 - 1; z++) if (z % 5 > 1 && z != 29) for (int h = 1; h <= 3; h++) PripyatHomes.glass(a, x1, y + h, z);
        }
        // la torre de escena asoma por la cubierta como un cajón ciego
        v.walls(13, TOP + 1, 30, 46, TOP + 9, z1, wall, a.seed);
        v.fill(13, TOP + 10, 30, 46, TOP + 10, z1, "smooth_stone");
        a.air(15, TOP, 32, 45, TOP + 9, z1 - 1);
        for (int q = 0; q < 9; q++) PripyatHomes.sapling(v, r, r.i(3, PW - 4), TOP + 1, r.i(10, 26));
        return v;
    }

    /** Teatro: butacas hacia el sur, escenario con telón rojo y los paneles que quedaron guardados detrás. */
    private static void theatre(Arch a) {
        Vox v = a.v;
        Rand r = a.r;
        int x0 = 15, x1 = 45, z0 = 19, z1 = PD - 2, st = 31;
        v.fill(14, F + 1, 19, 14, TOP - 1, z1, a.inner, a.seed);
        v.fill(46, F + 1, 19, 46, TOP - 1, z1, a.inner, a.seed);
        for (int x : new int[]{16, 43}) { a.innerDoor(x, F + 1, 18, S); a.innerDoor(x + 1, F + 1, 18, S); }
        v.fill(x0, F, z0, x1, F, st - 1, "spruce_planks");
        for (int z = z0 + 2; z <= st - 3; z += 2) for (int x = x0 + 3; x <= x1 - 3; x++) if (x < 29 || x > 31) if (r.chance(.86)) v.set(x, F + 1, z, B.f(r.chance(.92) ? "mangrove_stairs" : "crimson_stairs", N));
        v.fill(x0, F + 1, st, x1, F + 1, z1, "dark_oak_planks");
        v.fill(x1 - 1, F + 1, z1 - 5, x1, F + 1, z1 - 3, B.AIR); // hueco junto a la puerta de camerinos
        v.set(x1 - 1, F + 1, z1 - 4, "dark_oak_stairs[facing=west]");
        for (int x : new int[]{x0, x0 + 1, x1 - 1, x1}) v.set(x, F + 1, st - 1, "dark_oak_stairs[facing=south]");
        // embocadura y telón a medio correr
        v.fill(x0, F + 9, st, x1, TOP - 1, st, "red_concrete");
        v.fill(x0 + 2, F + 2, st + 1, x0 + 6, F + 8, st + 1, "red_wool");
        v.fill(x1 - 5, F + 2, st + 1, x1 - 2, F + 8, st + 1, "red_wool");
        for (int x = x0 + 7; x <= x0 + 10; x++) v.fill(x, F + 2 + r.i(2, 5), st + 1, x, F + 8, st + 1, "red_wool");
        v.fill(x0, F + 9, st + 1, x1, F + 9, st + 1, "spruce_planks");
        // retratos y pancartas apoyados al fondo
        for (int k = 0; k < 4; k++) {
            int x = x0 + 1 + k * 7;
            v.fill(x, F + 2, z1, x + 4, F + 7, z1, "red_terracotta");
            v.fill(x + 1, F + 3, z1, x + 3, F + 6, z1, r.pick("white_terracotta", "yellow_terracotta"));
            v.set(x + 2, F + 5, z1, "black_terracotta"); v.fill(x + 1, F + 3, z1, x + 3, F + 3, z1, "gray_terracotta");
        }
        v.set(x1 - 8, F + 2, st + 4, "note_block"); v.fill(x1 - 11, F + 2, st + 4, x1 - 9, F + 2, st + 4, "polished_blackstone_slab[type=top]"); // piano
        a.rooms.loot(x0 + 1, F + 2, z1 - 2, "storage", N); a.rooms.loot(x1 - 8, F + 2, z1 - 1, "office", N); a.rooms.loot(x0 + 7, F + 2, st + 3, "armory", Direction.UP);
        a.rooms.spawner(30, F + 2, st + 5, Mobs.Kind.WALKERS);
        for (int x = x0 + 5; x < x1; x += 7) a.rooms.lampCeil(x, F + 1, 25, 11);
    }

    /** Gimnasio de doble altura con parqué, canastas y espalderas. */
    private static void gym(Arch a) {
        Vox v = a.v;
        Rand r = a.r;
        int x0 = 1, x1 = 13, z0 = 19, z1 = PD - 2, y = F + 1;
        v.fill(x0, F, z0, x1, F, z1, B.mix("birch_planks*6,oak_planks,spruce_planks"), a.seed);
        for (int x = x0; x <= x1; x++) v.set(x, F, (z0 + z1) / 2, "red_terracotta");
        a.innerDoor(6, y, 18, S); a.innerDoor(7, y, 18, S);
        for (int s = 0; s < 2; s++) {
            int z = s == 0 ? z0 : z1;
            v.fill(6, y + 3, z, 8, y + 4, z, "white_concrete");
            v.set(7, y + 3, s == 0 ? z + 1 : z - 1, "hopper[enabled=false]");
        }
        for (int z = z0 + 2; z <= z1 - 2; z++) if (z % 5 != 0) { v.fill(x1, y, z, x1, y + 3, z, B.f("ladder", W)); for (int h = 5; h <= 8; h++) PripyatHomes.glass(a, 0, y + h, z); }
        v.set(3, y, z1 - 3, "white_wool"); v.set(4, y, z1 - 3, "white_wool"); v.set(3, y, z1 - 4, "blue_wool");
        a.rooms.loot(x0, y, z1 - 1, "school", E); a.rooms.loot(x0, y, z0 + 1, "storage", E);
        a.rooms.spawner(7, y, 27, Mobs.Kind.WALKERS);
        PripyatHalls.papers(a, x0, z0, x1, z1, y, .03, 0);
    }

    /* ---------- supermercado y restaurante ---------- */

    /** Dos plantas largas y bajas con ventanas corridas: abajo el supermercado, arriba el restaurante con terraza. */
    static Vox store(Rand r) {
        int w = 62, d = 28, g = 1, h = 6, x0 = 1, x1 = 60, z0 = 4, z1 = 26, top = g + 2 * h, m = 41;
        var k = new PripyatHomes.Look(CONCRETE, "light_gray_concrete", null, "iron_trapdoor", "smooth_quartz");
        Vox v = new Vox(w, top + 10, d, g);
        Arch a = PripyatHomes.arch(v, r, k);
        PripyatHomes.shell(a, k, x0, z0, x1, z1, g, 2, h, false);
        for (int f = 0; f < 2; f++) for (int x = x0 + 1; x < x1; x++) if ((x - x0) % 4 != 0) for (int q = f == 0 ? 1 : 2; q <= 4; q++) {
            PripyatHomes.glass(a, x, g + f * h + q, z0);
            if (q > 2) PripyatHomes.glass(a, x, g + f * h + q, z1);
        }
        // vuelo de la planta alta sobre pilares
        v.fill(x0, g + h, 1, x1, g + h, z0 - 1, "smooth_stone");
        v.fill(x0, top, 1, x1, top, z0 - 1, "smooth_stone");
        v.fill(x0, g + h + 1, 1, x1, g + h + 1, 1, "iron_bars");
        for (int z = 2; z < z0; z++) { v.set(x0, g + h + 1, z, "iron_bars"); v.set(x1, g + h + 1, z, "iron_bars"); }
        for (int x = x0 + 1; x <= x1; x += 6) v.fill(x, g + 1, 1, x, top - 1, 1, "smooth_quartz");
        for (int f = 0; f < 2; f++) {
            v.fill(m, g + f * h + 1, z0 + 1, m, g + f * h + h - 1, z1 - 1, a.inner, a.seed);
            v.fill(m + 1, g + f * h + 1, 16, x1 - 1, g + f * h + h - 1, 16, a.inner, a.seed);
        }
        a.stairs(m + 3, 7, g, h);
        for (int z = 8; z <= 13; z++) for (int x : new int[]{m + 2, m + 5}) v.set(x, g + h + 1, z, "iron_bars");
        for (int x = m + 2; x <= m + 5; x++) v.set(x, g + h + 1, 13, "iron_bars");
        for (int x : new int[]{18, 23, 50}) {
            v.fill(x - 1, g + 1, z0, x + 2, g + 4, z0, "light_gray_concrete");
            v.door(x, g + 1, z0, "birch_door", N, true, false); v.door(x + 1, g + 1, z0, "birch_door", N, r.chance(.6), true);
            a.rooms.keepOpen(x, z0); a.rooms.keepOpen(x + 1, z0);
        }
        a.innerDoor(m, g + 1, 14, W);
        a.innerDoor(m, g + h + 1, 6, W); a.innerDoor(m, g + h + 1, 20, W);
        a.innerDoor(54, g + 1, 16, S); a.innerDoor(54, g + h + 1, 16, S);
        v.door(27, g + h + 1, z0, "birch_door", S, true, false); a.rooms.keepOpen(27, z0);
        a.rooms.furnish("shop_food", x0 + 1, z0 + 1, m - 1, z1 - 1, g + 1, h - 1);
        a.rooms.furnish("storage", m + 1, 17, x1 - 1, z1 - 1, g + 1, h - 1);
        a.rooms.furnish("lobby", m + 7, z0 + 1, x1 - 1, 15, g + 1, h - 1);
        a.rooms.furnish("restaurant", x0 + 1, z0 + 1, m - 1, z1 - 1, g + h + 1, h - 1);
        a.rooms.furnish("kitchen", m + 1, 17, x1 - 1, z1 - 1, g + h + 1, h - 1);
        v.walls(x0, top + 1, 1, x1, top + 1, z1, B.mix(CONCRETE), a.seed);
        for (int q = 0; q < 6; q++) { int x = 6 + q * 9; v.fill(x, top + 1, 15, x + 1, top + 1, 16, "light_gray_concrete"); v.fill(x, top + 2, 15, x + 1, top + 2, 16, "light_gray_stained_glass"); PripyatHomes.sapling(v, r, x + 4, top + 1, 9); }
        return v;
    }

    /* ---------- pérgola, monumento y mobiliario ---------- */

    private static final int PX = 70, PZ = 72, IN = 37, OUT = 42;

    /** Un trozo de corona: dos vigas curvas sobre pilares, unidas por costillas. Va del supermercado al palacio. */
    static Vox pergola(Rand r) {
        int g = 1, y = g + 6;
        Vox v = new Vox(46, y + 2, 40, g);
        for (int z = 0; z < v.sz; z++) for (int x = 21; x < v.sx; x++) {
            double d = Math.hypot(x, z), a = Math.toDegrees(Math.atan2(z, x));
            if (a > 57 || d < IN - .7 || d > OUT + .7) continue;
            v.set(x, g, z, (x + z) % 3 == 0 ? "andesite" : "smooth_stone");
            if (Math.abs(d - IN) < .75 || Math.abs(d - OUT) < .75) { v.set(x, y, z, "light_gray_concrete"); v.set(x, y + 1, z, "smooth_quartz_slab"); }
            else if (Math.abs(a / 5 - Math.round(a / 5)) * 5 < .75) v.set(x, y, z, "white_concrete");
        }
        for (int k = 0; k <= 5; k++) for (int d : new int[]{IN, OUT}) {
            double a = Math.toRadians(1 + k * 10.8);
            int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d);
            v.fill(x, g + 1, z, x, y, z, "light_gray_concrete");
        }
        return v;
    }

    /** Monumento del fuego: una figura de bronce que alza una llama, sobre un estanque seco de bordes bajos. */
    static Vox fire() {
        int g = 1, c = 8, y = g + 5;
        Vox v = new Vox(17, 24, 17, g);
        v.fill(0, g, 0, 16, g, 16, "smooth_stone");
        v.walls(0, g + 1, 0, 16, g + 1, 16, B.mix("stone_bricks*3,mossy_stone_bricks,light_gray_concrete"), 3);
        v.fill(1, g, 1, 15, g, 15, B.mix("light_blue_terracotta*3,moss_block,cyan_terracotta,rooted_dirt"), 3);
        for (int x = c - 1; x <= c + 1; x++) { v.set(x, g + 1, 0, B.AIR); v.set(x, g + 1, 16, B.AIR); }
        v.fill(c - 3, g + 1, c - 3, c + 3, g + 1, c + 3, "polished_granite");
        v.fill(c - 2, g + 2, c - 2, c + 2, g + 4, c + 2, "polished_granite");
        v.set(c, g + 3, c - 2, "red_concrete");
        String b = "waxed_exposed_copper", o = "waxed_exposed_cut_copper";
        v.fill(c - 1, y, c, c - 1, y + 3, c, b); v.fill(c + 1, y, c - 1, c + 1, y + 1, c - 1, b); v.fill(c + 1, y + 1, c, c + 1, y + 3, c, b); // piernas, una adelantada
        v.fill(c - 1, y + 4, c, c + 1, y + 7, c, o);
        v.fill(c - 1, y + 6, c - 1, c + 1, y + 7, c - 1, b);
        v.fill(c, y + 8, c, c, y + 9, c, b); v.set(c, y + 9, c - 1, b); // cabeza mirando a la avenida
        v.fill(c - 2, y + 7, c, c - 2, y + 10, c, b); v.fill(c + 2, y + 7, c, c + 2, y + 10, c, b); // brazos en alto
        v.fill(c - 2, y + 11, c - 1, c + 2, y + 11, c, b);
        v.fill(c - 1, y + 12, c - 1, c + 1, y + 13, c, "orange_terracotta");
        v.fill(c, y + 14, c - 1, c, y + 15, c, "yellow_terracotta"); v.set(c - 1, y + 14, c, "red_terracotta"); v.set(c, y + 16, c, "orange_terracotta");
        return v;
    }

    /** Jardinera de tres chopos. */
    private static Vox planter(Rand r) {
        Vox v = new Vox(17, 18, 7, 1);
        v.fill(1, 1, 1, 15, 1, 5, B.mix("rooted_dirt*2,grass_block*4,moss_block"), 5);
        v.walls(0, 1, 0, 16, 2, 6, B.mix("light_gray_concrete*4,stone_bricks,mossy_stone_bricks"), 9);
        for (int k = 0; k < 3; k++) if (r.chance(.9)) v.paste(PripyatProps.tree(r), 1 + k * 5, 1, 1);
        for (int x = 1; x < 16; x++) for (int z = 1; z < 6; z++) if (v.empty(x, 2, z) && r.chance(.5)) v.set(x, 2, z, r.pick("short_grass", "fern", "short_grass", "azalea"));
        return v;
    }

    /** Farola doble de la plaza. */
    private static Vox lamp(Rand r) {
        Vox v = new Vox(3, 9, 1, 1);
        v.fill(1, 1, 0, 1, 2, 0, "smooth_stone");
        v.fill(1, 3, 0, 1, 7, 0, "polished_deepslate_wall");
        for (int x : new int[]{0, 2}) { v.set(x, 7, 0, "andesite_wall"); v.set(x, 6, 0, r.chance(.6) ? "redstone_lamp" : "air"); }
        Finish.connect(v);
        return v;
    }
}
