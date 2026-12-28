package com.fallencities.build;

import static com.fallencities.build.Nuclear.*;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Los cuatro bloques de {@link Chernobyl}: edificios de reactor, ventilación con la chimenea, galería de servicios y sala de turbinas.
 * Las plantas casan entre edificios: suelo a 0, 9 y 18 sobre el terreno.
 */
final class ChernobylUnits {
    private ChernobylUnits() {}

    /** Altura entre plantas. */
    static final int F = 9;
    static final String WHITE = "white_concrete*14,calcite*4,light_gray_concrete", GREY = "light_gray_concrete*5,smooth_stone*3,andesite", DARK = "gray_concrete*4,polished_deepslate*2,cyan_terracotta",
            SOOT = "gray_concrete*3,cobbled_deepslate*2,tuff*2,polished_basalt,blackstone", TOMB = "light_gray_concrete*9,andesite*7,tuff*2,light_gray_terracotta",
            PLATE = "createdeco:brass_sheet_metal|yellow_terracotta", LADDER = "create:andesite_ladder[facing=north]|ladder[facing=north]", BARS = "createdeco:industrial_iron_bars|iron_bars";

    static BlockState lamp(Rand r, double lit) { return B.s("createdeco:yellow_industrial_iron_lamp[facing=down,lit=" + r.chance(lit) + "]|lantern[hanging=true]"); }

    static void air(Vox v, int x0, int y0, int z0, int x1, int y1, int z1) { v.fill(x0, y0, z0, x1, y1, z1, B.AIR); }

    /** Hueco de paso de h de alto sobre el suelo y. */
    static void gap(Vox v, int x0, int z0, int x1, int z1, int y, int h) { air(v, x0, y + 1, z0, x1, y + h, z1); }

    /* ---------- edificio de reactor ---------- */

    /** 54 x 54, frente al norte y salida al sur hacia la galería. four = el que reventó: sin sala, con foso, sarcófago y sótano. */
    static Vox unit(Rand r, boolean four) {
        int g = four ? 12 : 3, w = 54, top = g + 2 * F, hall = top + 22;
        Vox v = new Vox(w, g + 45, w, g);
        if (!four) air(v, 0, g + 1, 0, w - 1, v.sy - 1, w - 1);
        long s = r.next();
        Arch a = new Arch(v, r);
        a.style(Arch.CONCRETE[0], Arch.F_CONCRETE[0]);
        Rooms m = a.rooms;
        B.Mix skin = B.mix(four ? TOMB : WHITE), inner = B.mix(four ? SOOT : "light_gray_concrete*4,white_concrete*3"), deck = B.mix(four ? "gray_concrete*2,cobbled_deepslate,polished_andesite*2" : "polished_andesite*4,smooth_stone*2,light_gray_concrete");
        v.fill(0, g - 1, 0, w - 1, g - 1, w - 1, "stone");
        v.fill(0, g, 0, w - 1, g, w - 1, deck, s);
        air(v, 1, g + 1, 1, 52, top, 53);
        v.fill(2, g + F, 2, 51, g + F, 52, deck, s);
        v.fill(1, top, 1, 52, top, 53, deck, s);
        // fachada: pilastras cada seis y cintas de ventanas
        for (int side = 0; side < 4; side++) for (int k = 1; k <= (side < 2 ? 52 : 53); k++) {
            int x = side < 2 ? k : side == 2 ? 1 : 52, z = side == 0 ? 1 : side == 1 ? 53 : k;
            boolean post = k % 6 == 1 || k == 52;
            for (int y = 1; y < 2 * F; y++) {
                boolean win = !post && side != 1 && !four && y % F >= 4 && y % F <= 6;
                v.set(x, g + y, z, win ? Rand.at(s ^ side, k / 6, y / F) < .3 || r.chance(.25) ? B.AIR : B.s("light_blue_stained_glass_pane") : post ? B.s("light_gray_concrete") : skin.at(s, x, y, z));
            }
            if (post && side != 1) { int px = side == 2 ? 0 : side == 3 ? 53 : x, pz = side == 0 ? 0 : z; v.fill(px, g + 1, pz, px, top, pz, B.mix(GREY), s); }
        }
        // tabiques: dos plantas iguales alrededor del foso
        for (int f = 0; f < 2; f++) {
            int y = g + f * F, e = y + F - 1;
            for (int z : new int[]{12, 41}) v.fill(2, y + 1, z, 51, e, z, inner, s);
            for (int x : new int[]{12, 41}) v.fill(x, y + 1, 13, x, e, 40, inner, s);
            for (int x : new int[]{24, 29}) { v.fill(x, y + 1, 2, x, e, 11, inner, s); v.fill(x, y + 1, 42, x, e, 52, inner, s); }
            for (int x : new int[]{13, 40}) v.fill(x, y + 1, 2, x, e, 11, inner, s);
            for (int z : new int[]{12, 41}) gap(v, 25, z, 28, z, y, 4);
            // hueco de escalera y paso por detrás a la sala del suroeste; en el 4, otro igual al sureste para bajar al sótano
            v.fill(21, y + 1, 42, 21, e, 52, inner, s); v.fill(22, y + 1, 49, 23, e, 49, inner, s);
            if (four) { v.fill(32, y + 1, 42, 32, e, 52, inner, s); v.fill(30, y + 1, 49, 31, e, 49, inner, s); }
        }
        a.stairs(22, 42, g, F); a.stairs(22, 42, g + F, F);
        int se = four ? 32 : 29;
        for (int f = 0; f < 2; f++) {
            int y = g + f * F;
            gap(v, 24, 42, 24, 42, y, 2); m.keepOpen(24, 42);
            for (int[] q : new int[][]{{24, 51}, {21, 51}, {29, 51}, {se, 51}, {24, 6}, {29, 6}, {13, 8}, {40, 8}}) { gap(v, q[0], q[1], q[0], q[1], y, 2); m.keepOpen(q[0], q[1]); }
            String[] t = f == 0 ? new String[]{"storage", "locker", "workshop", "office", "storage", "workshop"} : new String[]{"server", "lab", "office", "server", "lab", "office"};
            room(m, r, t[0], 2, 2, 12, 11, y + 1); room(m, r, t[1], 14, 2, 23, 11, y + 1); room(m, r, t[2], 30, 2, 39, 11, y + 1); room(m, r, t[3], 41, 2, 51, 11, y + 1);
            room(m, r, t[4], 2, 42, 20, 52, y + 1); room(m, r, t[5], se + 1, 42, 51, 52, y + 1);
            gap(v, 25, 53, 28, 53, y, 4);
        }
        // puerta norte
        v.fill(23, g + 1, 0, 30, g + 6, 1, B.mix(GREY), s); gap(v, 25, 0, 28, 1, g, 4);
        for (int x = 23; x < 31; x++) v.set(x, g + 6, 0, (x & 1) == 0 ? "black_concrete" : "yellow_concrete");
        // salas de bombas: dos alturas a cada lado, con ventana desde el corredor de arriba
        for (int side = 0; side < 2; side++) {
            int x0 = side == 0 ? 2 : 42, wall = side == 0 ? 12 : 41, c = x0 + (side == 0 ? 3 : 6), out = side == 0 ? x0 + 8 : x0 + 1;
            air(v, x0, g + 1, 13, x0 + 9, top - 1, 40);
            for (int z = 16; z <= 37; z += 7) {
                ring(v, c, z, 0, 2.4, g + 1, g + 3, mix("green_terracotta*3,polished_deepslate", s));
                ring(v, c, z, 0, 1.5, g + 4, g + 9, mix("light_blue_terracotta*3,light_gray_concrete", s));
                ring(v, c, z, 0, 2.2, g + 10, g + 10, mix("polished_deepslate", s));
                pipe(v, c, g + 11, z, c, top - 1, z, s);
                pipe(v, Math.min(c, wall), g + 6, z, Math.max(c, wall), g + 6, z, s);
                v.set(side == 0 ? c + 3 : c - 3, g + 7, z, B.f("create:fluid_valve|lever[face=floor]", Direction.UP));
            }
            gap(v, wall, 26, wall, 28, g, 3);
            for (int z = 15; z <= 38; z += 4) v.fill(wall, g + F + 2, z, wall, g + F + 4, z + 1, r.chance(.4) ? "air" : "glass_pane");
            m.loot(out, g + 1, 14, "industrial"); m.loot(out, g + 1, 39, "nuclear"); m.spawner(out, g + 1, 34, side == 0 ? Mobs.Kind.WALKERS : Mobs.Kind.INFECTED_LAB);
            for (int z : new int[]{19, 33}) v.set(out, top - 1, z, lamp(r, .3));
        }
        // muros del foso, corredor que lo rodea y sala bajo el reactor
        for (int f = 0; f < 2; f++) v.walls(16, g + 1 + f * F, 16, 37, g + F - 1 + f * F, 37, B.mix(four ? SOOT : GREY), s);
        gap(v, 26, 37, 27, 37, g, 3); gap(v, 26, 16, 27, 16, g, 3);
        for (int f = 0; f < 2; f++) for (int[] q : new int[][]{{14, 14}, {39, 14}, {14, 39}, {39, 39}, {14, 26}, {39, 26}}) v.set(q[0], g + F - 1 + f * F, q[1], lamp(r, .35));
        for (int x : new int[]{20, 33}) { decal(v, x, g + 2, 38, "radioactive", S_); decal(v, x, g + 2, 15, "radioactive", N); decal(v, x, g + F + 2, 38, "skull", S_); decal(v, x, g + F + 2, 15, "no_entry", N); }
        pipe(v, 13, g + 7, 14, 13, g + 7, 39, s); pipe(v, 40, g + F + 7, 14, 40, g + F + 7, 39, s);
        m.loot(13, g + 1, 13, "nuclear"); m.loot(40, g + 1, 40, "industrial"); m.loot(40, g + F + 1, 13, "medicine"); m.loot(13, g + F + 1, 40, "nuclear");
        m.spawner(40, g + 1, 13, Mobs.Kind.WALKERS); m.spawner(13, g + F + 1, 13, Mobs.Kind.INFECTED_LAB);
        if (four) { ruin(v, r, a, g, top, s); return v; }
        for (int x = 18; x <= 35; x += 3) for (int z = 18; z <= 35; z += 3) if (x < 24 || x > 29) v.fill(x, g + 1, z, x, g + F - 1, z, B.mix(PIPE), s); // canales de agua
        m.loot(17, g + 1, 26, "nuclear_core"); m.spawner(36, g + 1, 27, Mobs.Kind.SPECIAL);
        v.set(26, g + F - 1, 26, lamp(r, .6));
        v.fill(17, g + F, 17, 36, top, 36, B.mix("smooth_stone*3,polished_deepslate"), s); // el núcleo, macizo bajo la losa
        a.parapet(1, 1, 52, 53, top + 1);
        reactorHall(v, r, a, top, hall, s);
        return v;
    }

    private static void room(Rooms m, Rand r, String type, int x0, int z0, int x1, int z1, int y) {
        m.furnish(type, x0, z0, x1, z1, y, F - 1);
        int x = (x0 + x1) / 2, z = (z0 + z1) / 2;
        if (r.chance(.3) && m.v.empty(x, y, z)) m.spawner(x, y, z, r.chance(.3) ? Mobs.Kind.INFECTED_LAB : Mobs.Kind.WALKERS);
    }

    /** Sala central de un bloque entero: tapa de canales de colores, máquina de recarga y piscina, y el anexo por el que se sube. */
    private static void reactorHall(Vox v, Rand r, Arch a, int top, int hall, long s) {
        Rooms m = a.rooms;
        air(v, 9, top + 1, 4, 44, hall - 1, 39);
        for (int x = 8; x <= 45; x++) for (int z = 3; z <= 40; z++) {
            boolean ex = x == 8 || x == 45, ez = z == 3 || z == 40;
            if (!ex && !ez) continue;
            int u = ez ? x : z;
            boolean post = u % 6 == 3 || ex && ez;
            for (int y = top + 1; y < hall; y++) {
                int k = y - top;
                v.set(x, y, z, post ? B.s("light_gray_concrete") : k >= 13 && k <= 18 ? B.s(k == 13 || k == 18 ? "gray_concrete" : r.chance(.3) ? "air" : "light_blue_stained_glass_pane") : B.mix(WHITE).at(s, x, y, z));
            }
        }
        for (int x = 7; x <= 46; x++) for (int z = 2; z <= 41; z++) { v.set(x, hall, z, B.mix(DARK).at(s, x, 0, z)); if (x == 7 || x == 46 || z == 2 || z == 41) v.set(x, hall + 1, z, "light_gray_concrete"); }
        for (int x = 12; x <= 42; x += 6) v.fill(x, hall - 1, 4, x, hall - 1, 39, girder(false));
        for (int x : new int[]{16, 32}) for (int z : new int[]{10, 30}) { v.fill(x, hall + 1, z, x + 3, hall + 2, z + 3, STEEL); v.set(x + 1, hall + 3, z + 1, B.f("create:encased_fan|iron_trapdoor", Direction.UP)); }
        // losa y tapa, con un cuadro por canal
        v.fill(9, top, 4, 44, top, 39, B.mix("smooth_stone*3,polished_andesite*2,light_gray_concrete"), s);
        ring(v, 26.5, 20.5, 0, 10.4, top, top, mix("polished_deepslate", s));
        ring(v, 26.5, 20.5, 0, 9.4, top, top, (x, y, z) -> { double k = Rand.at(s ^ 21, x, z); return B.s(k < .5 ? "light_gray_concrete" : k < .66 ? "gray_concrete" : k < .76 ? "red_concrete" : k < .85 ? "yellow_concrete" : k < .93 ? "green_concrete" : "blue_concrete"); });
        for (int x = 14; x <= 39; x++) for (int z = 8; z <= 33; z++) { double q = Math.hypot(x - 26.5, z - 20.5); if (q > 10.9 && q < 11.9 && Math.abs(x - 26.5) > 2 && Math.abs(z - 20.5) > 2) v.set(x, top + 1, z, BARS); }
        // piscina de combustible, colgada sobre el corredor de abajo
        v.fill(33, top - 4, 32, 43, top, 38, B.mix("polished_deepslate*3,light_gray_concrete"), s); v.fill(34, top - 3, 33, 42, top, 37, "water");
        for (int x = 34; x <= 42; x += 2) for (int z : new int[]{34, 36}) v.set(x, top - 3, z, (x & 2) == 0 ? "sea_lantern" : HULL);
        for (int x = 33; x <= 43; x++) { v.set(x, top + 1, 32, BARS); v.set(x, top + 1, 38, BARS); } for (int z = 33; z < 38; z++) { v.set(43, top + 1, z, BARS); v.set(33, top + 1, z, BARS); }
        // máquina de recarga en su puente, parada a un lado de la tapa
        int bz = r.pick(11, 26);
        for (int x : new int[]{9, 44}) v.fill(x, top + 12, 4, x, top + 12, 39, girder(false));
        v.fill(9, top + 13, bz, 44, top + 13, bz + 1, "yellow_concrete"); v.fill(9, top + 14, bz, 44, top + 14, bz, BARS);
        v.fill(18, top + 4, bz, 20, top + 15, bz + 2, B.mix("light_blue_terracotta*3,light_gray_concrete"), s); v.fill(19, top + 2, bz + 1, 19, top + 3, bz + 1, "polished_deepslate_wall"); v.fill(17, top + 8, bz, 17, top + 10, bz + 2, STEEL);
        for (int[] q : new int[][]{{11, 6}, {42, 6}, {11, 37}}) { v.fill(q[0], top + 1, q[1], q[0], top + 5, q[1], "polished_deepslate_wall"); v.set(q[0], top + 6, q[1], "verdant_froglight"); }
        m.loot(9, top + 1, 5, "nuclear_core"); m.loot(44, top + 1, 5, "nuclear"); m.loot(9, top + 1, 38, "nuclear"); m.loot(44, top + 1, 29, "lab");
        m.spawner(12, top + 1, 33, Mobs.Kind.SPECIAL); m.spawner(41, top + 1, 10, Mobs.Kind.INFECTED_LAB); m.spawner(20, top + 1, 6, Mobs.Kind.WALKERS);
        // anexo del sur: a él llegan la escalera, la sala y la galería
        air(v, 2, top + 1, 41, 51, top + 7, 52);
        for (int x = 1; x <= 52; x++) for (int y = top + 1; y <= top + 7; y++) { v.set(x, y, 53, B.mix(WHITE).at(s, x, y, 53)); if (x < 8 || x > 45) v.set(x, y, 41, B.mix(WHITE).at(s, x, y, 41)); }
        for (int z = 41; z <= 53; z++) for (int x : new int[]{1, 52}) for (int y = 1; y <= 7; y++) v.set(x, top + y, z, y > 2 && y < 6 && z % 6 > 1 ? r.chance(.4) ? B.AIR : B.s("light_blue_stained_glass_pane") : B.mix(WHITE).at(s, x, y, z));
        v.fill(1, top + 8, 41, 52, top + 8, 53, B.mix(DARK), s);
        for (int x : new int[]{18, 35}) { v.fill(x, top + 1, 41, x, top + 7, 52, "white_concrete"); for (int z : new int[]{46, 47}) { gap(v, x, z, x, z, top, 3); m.keepOpen(x, z); } }
        m.furnish("locker", 2, 42, 17, 52, top + 1, 7); m.furnish("lab", 36, 42, 51, 52, top + 1, 7);
        for (int x : new int[]{6, 26, 45}) v.set(x, top + 7, 47, lamp(r, .3));
        gap(v, 25, 40, 28, 40, top, 4); gap(v, 25, 53, 28, 53, top, 4);
        well(v, top);
        decal(v, 24, top + 2, 41, "radioactive", S_); decal(v, 29, top + 2, 41, "no_entry", S_);
        if (FCConfig.RUIN.get() > 0) { Finish.blast(v, r, r.pick(9, 44), hall, r.i(8, 34), r.d(4, 6.5)); Finish.settle(v, r, .4); }
    }

    /** Barandilla del hueco de la escalera en la última planta; se sale por el norte. */
    private static void well(Vox v, int top) {
        for (int z = 43; z <= 49; z++) { v.set(24, top + 1, z, BARS); v.set(21, top + 1, z, BARS); }
        v.set(22, top + 1, 49, BARS); v.set(23, top + 1, 49, BARS);
    }

    /* ---------- bloque 4 ---------- */

    /** Altura del sarcófago sobre la cubierta baja: cuatro escalones al norte y un tejado que cae al sur. */
    static int tomb(int z) { return z < 4 ? 1 : z < 8 ? 6 : z < 12 ? 11 : z < 15 ? 16 : z < 35 ? 20 - (z - 15) / 8 : Math.max(8, 17 - (z - 35) / 2); }

    private static void ruin(Vox v, Rand r, Arch a, int g, int top, long s) {
        Rooms m = a.rooms;
        B.Mix soot = B.mix(SOOT), slag = B.mix(GRAPHITE + "," + Energy.URANITE + "," + Energy.LEAD), junk = B.mix(RUBBLE), tomb = B.mix(TOMB), roof = B.mix("gray_concrete*8,cyan_terracotta*3,polished_deepslate");
        for (int x = 1; x <= 52; x++) for (int z = 1; z <= 53; z++) for (int y = top + 1; y < top + tomb(z); y++) v.set(x, y, z, B.AIR);
        // foso abierto hasta el suelo y mordiscos de la explosión
        air(v, 17, g + 1, 17, 36, top, 36);
        for (int[] q : new int[][]{{27, top + 1, 27, 13}, {21, top, 17, 7}, {35, top - 1, 33, 6}, {38, top + 1, 20, 6}, {17, top - 6, 30, 5}, {30, g + 11, 16, 4}}) bite(v, q[0], q[1], q[2], q[3], s, g + F, top);
        // lo que queda de los muros de la sala
        for (int x = 8; x <= 45; x++) for (int z = 5; z <= 40; z++) if (x == 8 || x == 45 || z == 40) {
            int h = Math.min(top + tomb(z) - 1, top + 2 + (int) (Noise.fbm(s, x * .19, z * .19) * 20));
            for (int y = top + 1; y <= h; y++) v.set(x, y, z, (x + z) % 6 == 1 ? B.s("polished_deepslate") : soot.at(s, x, y, z));
        }
        // cáscara del sarcófago
        for (int x = 1; x <= 52; x++) for (int z = 1; z <= 53; z++) {
            int h = top + tomb(z), low = Math.min(z > 1 ? top + tomb(z - 1) : top, z < 53 ? top + tomb(z + 1) : top);
            boolean rib = x % 6 == 1 || x == 52;
            for (int y = Math.min(h, low + 1); y <= h; y++) v.set(x, y, z, y == h && z >= 15 ? rib ? B.s("light_gray_concrete") : roof.at(s, x, 0, z) : tomb.at(s, x, y, z));
            if (x == 1 || x == 52 || z == 53) for (int y = top + 1; y < h; y++) v.set(x, y, z, z % 6 == 1 ? B.s("smooth_stone") : tomb.at(s, x, y, z));
        }
        // contrafuertes en el muro oeste y al pie de cada escalón
        for (int z = 3; z < 53; z += 5) v.fill(0, g + 1, z, 0, top + tomb(z) - 1, z, B.mix(GREY), s);
        for (int x = 4; x < 52; x += 8) for (int z = 4; z < 13; z += 4) { int h = top + tomb(z - 1); v.fill(x, h + 1, z - 1, x + 1, h + 3, z - 1, B.mix(GREY), s); v.fill(x, h + 1, z - 2, x + 1, h + 1, z - 2, B.mix(GREY), s); }
        for (int x = 5; x < 50; x += 7) v.fill(x, top + 21, 16, x, top + 21, 22, "polished_deepslate_slab");
        gap(v, 25, 40, 28, 40, top, 4);
        // fondo del foso: grafito, corio y barras retorcidas; los pasos de la planta baja quedan libres
        for (int x = 17; x <= 36; x++) for (int z = 17; z <= 36; z++) {
            double d = Math.hypot(x - 26.5, z - 26.5), n = Noise.n2(s ^ 5, x * .3, z * .3), h = 1 + n * 4 + Math.max(0, d - 6) * .35;
            if (Math.abs(x - 26.5) < 1.6 && (z > 32 || z < 21)) h = 0;
            for (int y = 1; y <= h; y++) v.set(x, g + y, z, y + 1 > h && n > .6 ? B.s(Rand.at(s, x, z) < .3 ? "verdant_froglight" : "magma_block") : slag.at(s, x, y, z));
            if (h > 1 && Rand.at(s ^ 6, x, z) < .07) for (int y = (int) h + 1; y < h + 2 + 5 * Rand.at(s ^ 7, x, z); y++) v.set(x, g + y, z, "lightning_rod");
        }
        elena(v, r, g + F + 1, s);
        // cornisa alrededor del foso, con escombros y dos pasos laterales libres
        for (int x = 9; x <= 44; x++) for (int z = 5; z <= 39; z++) if (v.solid(x, top, z) && v.empty(x, top + 1, z)) {
            double k = Rand.at(s ^ 11, x, z), n = Noise.n2(s ^ 12, x * .25, z * .25);
            if (z > 36 || x < 13 || x > 40) continue;
            if (n > .62) { v.set(x, top + 1, z, (k < .4 ? slag : junk).at(s, x, 1, z)); if (n > .75 && v.solid(x, top + 1, z)) v.set(x, top + 2, z, junk.at(s, x, 2, z)); } else if (k < .06) v.set(x, top + 1, z, slag.at(s, x, 3, z));
        }
        well(v, top);
        for (int x : new int[]{5, 14, 33, 42}) v.fill(x, top + 1, 44, x, top + tomb(44) - 1, 44, POLE);
        gap(v, 25, 53, 28, 53, top, 4);
        for (int[] q : new int[][]{{10, 9}, {43, 9}, {10, 36}, {43, 36}, {27, 45}, {8, 48}, {46, 48}}) { int h = top + tomb(q[1]) - 1; v.fill(q[0], h - 1, q[1], q[0], h, q[1], "chain"); v.set(q[0], h - 2, q[1], lamp(r, .55)); }
        m.loot(11, top + 1, 15, "nuclear_core"); m.loot(42, top + 1, 31, "nuclear_core"); m.loot(10, top + 1, 38, "nuclear"); m.loot(5, top + 1, 50, "medicine"); m.loot(48, top + 1, 50, "nuclear");
        m.spawner(12, top + 1, 25, Mobs.Kind.SPECIAL); m.spawner(41, top + 1, 13, Mobs.Kind.INFECTED_LAB); m.spawner(38, top + 1, 47, Mobs.Kind.WALKERS); m.spawner(20, g + 1, 39, Mobs.Kind.INFECTED_LAB);
        a.sign(29, top + 2, 52, N, "red", false, "BLOQUE 4", "SALA CENTRAL", "NO PASAR");
        cellar(v, r, a, g, s);
    }

    /** Mordisco redondo entre dos alturas, solo dentro de la sala. */
    private static void bite(Vox v, int cx, int cy, int cz, double q, long s, int lo, int hi) {
        for (int y = lo; y <= hi; y++) for (int x = 13; x <= 40; x++) for (int z = 13; z <= 36; z++)
            if (Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy) + (z - cz) * (z - cz)) < q * (.8 + .4 * Noise.n3(s, x * .3, y * .3, z * .3))) v.set(x, y, z, B.AIR);
    }

    /** La tapa superior del reactor, que voló y volvió a caer de canto en su propio foso, con los canales colgando. */
    private static void elena(Vox v, Rand r, int cy, long s) {
        double cx = 27, cz = 26.5, tilt = Math.toRadians(74), c = Math.cos(tilt), n = Math.sin(tilt);
        for (int x = 14; x <= 40; x++) for (int y = cy - 11; y <= cy + 11; y++) for (int z = 17; z <= 36; z++) {
            double dx = x - cx, dy = y - cy, t = dx * c + dy * n, d = -dx * n + dy * c, q = Math.hypot(t, z - cz);
            if (q > 9.4 || Math.abs(d) > 1.05 || y < v.g + 1) continue;
            v.set(x, y, z, q > 8.4 ? B.s("polished_deepslate") : Math.floorMod((int) Math.round(t), 3) == 0 && z % 3 == 0 ? B.s("waxed_weathered_copper") : B.mix("light_gray_concrete*3,polished_andesite*2,smooth_stone").at(s, x, y, z));
        }
        for (double t = -7; t <= 7; t += 2) for (int z = 20; z <= 33; z += 3) { // canales: salen de las dos caras
            if (Math.hypot(t, z - cz) > 8) continue;
            for (int side = -1; side <= 1; side += 2) {
                int y = (int) Math.round(cy + t * n), x = (int) Math.round(cx + t * c + side), len = 1 + r.i(5);
                while (!v.empty(x, y, z) && Math.abs(x - cx) < 9) x += side;
                if (y < v.g + 2) continue;
                for (int k = 0; k < len && x + side * k > 17 && x + side * k < 36 && v.empty(x + side * k, y, z); k++) v.set(x + side * k, y, z, k < 2 ? "waxed_weathered_cut_copper" : "lightning_rod[facing=" + (side < 0 ? "west" : "east") + "]");
            }
        }
    }

    /** Sótano: una escalera, un pasillo de tubos y la «pata de elefante» bajo el foso, el sitio más caliente y con el mejor botín. */
    private static void cellar(Vox v, Rand r, Arch a, int g, long s) {
        Rooms m = a.rooms;
        int b = g - 10;
        v.fill(10, 0, 14, 44, g - 1, 51, B.mix("polished_deepslate*4,deepslate_tiles*2,cobbled_deepslate"), s);
        v.fill(11, b, 15, 43, b, 50, B.mix("polished_andesite*2,gray_concrete*3,tuff"), s);
        air(v, 12, b + 1, 38, 41, b + 5, 41); // pasillo
        air(v, 17, b + 1, 17, 36, b + 8, 36); // cámara
        gap(v, 25, 37, 28, 37, b, 4);
        a.stairs(30, 42, b, 10);
        gap(v, 29, 42, 29, 42, g, 2);
        for (int x : new int[]{14, 22, 34, 40}) v.set(x, b + 5, 39, lamp(r, .6));
        pipe(v, 12, b + 5, 40, 41, b + 5, 40, s);
        for (int x : new int[]{19, 34}) for (int z : new int[]{19, 34}) v.fill(x, b + 1, z, x, b + 8, z, B.mix(SOOT), s);
        // el corio: baja por el techo, se amontona y se extiende
        for (int x = 18; x <= 35; x++) for (int z = 18; z <= 35; z++) {
            double d = Math.hypot(x - 26, (z - 24) * 1.15), n = Noise.n2(s ^ 31, x * .45, z * .45), h = 5.6 * Math.exp(-d * d / 9) + (d < 7 ? n * 1.6 : 0);
            for (int y = 1; y <= Math.round(h); y++) { double k = Noise.n3(s ^ 32, x * .5, y * .7, z * .5); v.set(x, b + y, z, k > .7 && d < 5 ? "magma_block" : k > .5 ? "polished_basalt" : k > .35 ? "smooth_basalt" : "blackstone"); }
            if (h < 1 && d < 9 && n > .62) v.set(x, b, z, "verdant_froglight");
        }
        for (int y = b + 5; y <= b + 9; y++) for (int x = 25; x <= 27; x++) for (int z = 23; z <= 25; z++) if (y > b + 7 || x == 26 || z == 24) v.set(x, y, z, y == b + 7 && x == 26 ? "magma_block" : "smooth_basalt");
        for (int[] q : new int[][]{{19, 27}, {34, 27}, {26, 18}}) { v.fill(q[0], b + 7, q[1], q[0], b + 8, q[1], "chain"); v.set(q[0], b + 6, q[1], "createdeco:green_industrial_iron_lamp[facing=down,lit=true]|verdant_froglight"); }
        for (int[] q : new int[][]{{17, 17}, {36, 17}, {22, 17}, {31, 17}}) m.loot(q[0], b + 1, q[1], "nuclear_core", Direction.UP);
        m.loot(12, b + 1, 38, "nuclear"); m.loot(41, b + 1, 38, "nuclear"); m.loot(12, b + 1, 41, "medicine");
        m.spawner(17, b + 1, 30, Mobs.Kind.SPECIAL); m.spawner(36, b + 1, 30, Mobs.Kind.INFECTED_LAB); m.spawner(38, b + 1, 38, Mobs.Kind.SEWER);
        decal(v, 24, b + 3, 38, "skull", S_); decal(v, 29, b + 3, 38, "radioactive", S_);
        a.sign(23, b + 2, 38, S_, "red", true, "10.000 R/h", "300 SEGUNDOS", "Y SE ACABO");
    }

    /* ---------- bloque de ventilación ---------- */

    /** Entre dos reactores: dos plantas de ventiladores y filtros. big = lleva encima la chimenea rayada con su celosía. */
    static Vox vent(Rand r, int w, int d, boolean big) {
        int g = 3, h = 23, H = 94, c = w / 2;
        Vox v = new Vox(w, g + (big ? H + 6 : h + 8), d, g);
        long s = r.next();
        Arch a = new Arch(v, r);
        a.style(Arch.CONCRETE[0], Arch.F_CONCRETE[0]);
        Rooms m = a.rooms;
        v.fill(0, g - 1, 0, w - 1, g - 1, d - 1, "stone"); v.fill(0, g, 0, w - 1, g, d - 1, B.mix("polished_andesite*4,smooth_stone*2"), s);
        air(v, 1, g + 1, 1, w - 2, g + h - 1, d - 2);
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) if (x == 0 || z == 0 || x == w - 1 || z == d - 1) for (int y = 1; y < h; y++)
            v.set(x, g + y, z, (x == 0 || x == w - 1 ? z : x) % 6 == 0 ? B.s("light_gray_concrete") : z == 0 && y % F > 3 && y % F < 7 ? r.chance(.35) ? B.AIR : B.s("light_blue_stained_glass_pane") : B.mix(WHITE).at(s, x, y, z));
        v.fill(1, g + F, 1, w - 2, g + F, d - 2, B.mix("polished_andesite*4,smooth_stone*2"), s);
        v.fill(0, g + h, 0, w - 1, g + h, d - 1, B.mix(DARK), s);
        a.stairs(w - 3, 2, g, F);
        v.fill(w - 4, g + 1, 3, w - 4, g + F - 1, 9, "white_concrete"); v.fill(w - 4, g + F + 1, 3, w - 4, g + F + 1, 9, BARS); v.fill(w - 3, g + F + 1, 9, w - 2, g + F + 1, 9, BARS);
        for (int f = 0; f < 2; f++) gap(v, c - 1, d - 1, c, d - 1, g + f * F, 3);
        gap(v, c - 1, 0, c, 0, g, 3);
        for (int f = 0; f < 2; f++) for (int x = 3; x < w - 8; x += 7) { // ventiladores y conductos
            int y = g + f * F, z = 11;
            if (x + 3 >= c - 2 && x <= c + 1) continue;
            v.fill(x, y + 1, z, x + 3, y + 4, z + 4, f == 0 ? HULL : STEEL);
            for (int q = x + 1; q <= x + 2; q++) for (int k = 2; k <= 3; k++) v.set(q, y + k, z - 1, B.f("create:encased_fan|iron_trapdoor[open=true]", N));
            v.fill(x + 1, y + 5, z + 1, x + 2, g + (f == 0 ? F : h) - 1, z + 2, B.mix("light_gray_concrete*2,smooth_stone"), s);
        }
        m.loot(1, g + 1, d - 3, "industrial"); m.loot(w - 2, g + 1, d - 3, "nuclear"); m.loot(1, g + F + 1, 2, "lab"); m.loot(1, g + F + 1, d - 3, "nuclear");
        m.spawner(3, g + 1, 3, Mobs.Kind.WALKERS); m.spawner(w - 3, g + F + 1, d - 4, Mobs.Kind.INFECTED_LAB);
        for (int f = 0; f < 2; f++) v.set(c, g + (f == 0 ? F : h) - 1, 6, lamp(r, .4));
        a.parapet(0, 0, w - 1, d - 1, g + h + 1);
        v.fill(6, g + F + 1, d - 2, 6, g + h, d - 2, LADDER);
        if (!big) { a.roof(1, 1, w - 2, d - 5, g + h + 1); return v; }
        stripes(v, r, 24, 13, g + h, H - h, s);
        // conductos de la cubierta a la chimenea
        pipe(v, 3, g + h + 2, 13, 19, g + h + 3, 14, s); for (int x = 4; x < 19; x += 5) v.fill(x, g + h + 1, 13, x, g + h + 1, 14, "polished_andesite");
        return v;
    }

    /** Chimenea de ventilación: tubo rojo y blanco dentro de una torre de celosía, con plataformas y escala por el norte. */
    private static void stripes(Vox v, Rand r, int cx, int cz, int y0, int H, long s) {
        Rooms m = new Rooms(v, r);
        ring(v, cx, cz, 0, 4.4, y0 + 1, y0 + 2, mix(CONC, s));
        for (int y = 3; y <= H; y++) { int k = y; ring(v, cx, cz, 2.3, 3.6, y0 + y, y0 + y, (x, b, z) -> B.mix(k < 9 ? CONC : red(k) ? "red_concrete*5,red_terracotta" : "white_concrete*6,light_gray_concrete,calcite").at(s, x, k, z)); }
        // cuatro patas que se cierran hacia arriba, aros y diagonales del color de su franja
        for (int y = 1; y <= H - 4; y++) {
            int q = q(y, H), p = q(y - 1, H), t = y % 9;
            BlockState c = B.s(red(y) ? "red_concrete" : "white_concrete");
            for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) { v.set(cx + sx * q, y0 + y, cz + sz * q, c); v.set(cx + sx * p, y0 + y, cz + sz * p, c); }
            for (int side = 0; side < 4; side++) for (int u = -q + 1; u < q; u++) {
                long d0 = Math.round(t / 9. * 2 * q) - q, d1 = Math.round((t + 1) / 9. * 2 * q) - q; // tramos que se solapan: ningún bloque queda en el aire
                if (t != 0 && (u < d0 || u > d1) && (-u < d0 || -u > d1)) continue;
                int x = side < 2 ? u : side == 2 ? -q : q, z = side == 0 ? -q : side == 1 ? q : u;
                if (v.empty(cx + x, y0 + y, cz + z)) v.set(cx + x, y0 + y, cz + z, c);
            }
        }
        for (int y = 1; y <= H; y++) v.set(cx, y0 + y, cz - 4, y < 3 ? B.s(CONC.substring(0, CONC.indexOf('*'))) : B.s(LADDER));
        for (int y = 1; y < 3; y++) v.set(cx, y0 + y, cz - 5, LADDER);
        for (int y : new int[]{27, 45, H - 4}) {
            int q = q(y, H);
            for (int x = -q; x <= q; x++) for (int z = -q; z <= q; z++) {
                if (Math.hypot(x, z) <= 3.7 || x == 0 && z == -4) continue;
                if (v.empty(cx + x, y0 + y, cz + z)) v.set(cx + x, y0 + y, cz + z, CATWALK);
                if (Math.max(Math.abs(x), Math.abs(z)) == q) rail(v, cx + x, y0 + y + 1, cz + z, Math.abs(x) == q ? x < 0 ? W : E : z < 0 ? N : S_);
            }
            m.loot(cx + 4, y0 + y + 1, cz + 1, y == 27 ? "industrial" : "nuclear");
        }
        v.set(cx + 3, y0 + H + 1, cz, "redstone_torch"); v.set(cx - 3, y0 + H + 1, cz, "redstone_torch");
    }

    private static boolean red(int y) { return (y / 9 & 1) == 1; }

    /** Medio lado de la celosía a esa altura. */
    private static int q(int y, int H) { return (int) Math.round(7.6 - 2.6 * Math.min(1, y / (H * .8))); }

    /* ---------- galería de servicios ---------- */

    /** Dónde empieza cada bloque dentro de la galería y de la sala de turbinas, que nacen en el mismo x. El primero es el 4. */
    static final int[] AT = {10, 100, 174, 246};
    static final int LONG = 306, DEEP = 22;
    /** Pasillo que cruza de los reactores a las turbinas, respecto a AT. */
    static final int CROSS = 44;

    /** Lo que une los cuatro bloques: tuberías abajo, el pasillo dorado con las salas de control en medio y los desaireadores arriba. */
    static Vox spine(Rand r) {
        int g = 3, w = LONG, d = DEEP, H = 26, top = g + 2 * F;
        Vox v = new Vox(w, g + H + 5, d, g);
        long s = r.next();
        Arch a = new Arch(v, r);
        a.style(Arch.CONCRETE[0], Arch.F_CONCRETE[0]);
        Rooms m = a.rooms;
        B.Mix deck = B.mix("polished_andesite*4,smooth_stone*2,light_gray_concrete"), inner = B.mix("white_concrete*4,light_gray_concrete*3");
        v.fill(0, g - 1, 0, w - 1, g - 1, d - 1, "stone"); v.fill(0, g, 0, w - 1, g, d - 1, deck, s);
        air(v, 1, g + 1, 1, w - 2, g + H - 1, d - 2);
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) if (x == 0 || z == 0 || x == w - 1 || z == d - 1) for (int y = 1; y < H; y++) {
            int u = x == 0 || x == w - 1 ? z : x;
            boolean ends = x == 0 || x == w - 1, win = u % 6 > 1 && (z == 0 || z == d - 1 && y > 22 || ends && z > 1 && z < d - 2) && y % F > 3 && y % F < 7;
            v.set(x, g + y, z, u % 6 == 0 ? B.s("light_gray_concrete") : win ? r.chance(.35) ? B.AIR : B.s("light_blue_stained_glass_pane") : B.mix(x < 66 ? GREY : WHITE).at(s, x, y, z));
        }
        for (int f = 1; f < 3; f++) v.fill(1, g + f * F, 1, w - 2, g + f * F, d - 2, deck, s);
        v.fill(0, g + H, 0, w - 1, g + H, d - 1, B.mix(DARK), s);
        a.parapet(0, 0, w - 1, d - 1, g + H + 1);
        // pasillos al norte: tubos en la planta baja y chapa dorada en la de las salas de control
        v.fill(1, g + 1, 5, w - 2, g + F - 1, 5, inner, s);
        v.fill(1, g + F + 1, 4, w - 2, g + 2 * F - 1, 4, inner, s);
        for (int x = 1; x < w - 1; x++) for (int y = 1; y <= 5; y++) {
            boolean black = x < 60 && Noise.n2(s ^ 3, x * .15, y * .3) > .45;
            String p = black ? "gray_concrete" : x % 4 == 0 ? "createdeco:brass_sheet_metal|waxed_cut_copper" : PLATE;
            v.set(x, g + F + y, 4, p); if (v.solid(x, g + F + y, 0) || y > 3) v.set(x, g + F + y, 0, p);
            if (y == 1) { for (int z = 1; z < 4; z++) { v.set(x, g + F + 6, z, x % 5 == 2 && z == 2 ? "smooth_stone" : black ? "gray_concrete" : PLATE); v.set(x, g + F, z, z == 2 ? "light_gray_terracotta" : "polished_andesite"); } if (x % 10 == 2) v.set(x, g + F + 5, 2, lamp(r, .4)); }
        }
        pipe(v, 1, g + 6, 1, w - 2, g + 7, 1, s); pipe(v, 1, g + 6, 3, w - 2, g + 6, 3, s); for (int x = 6; x < w - 2; x += 8) v.fill(x, g + 5, 1, x, g + 5, 3, girder(false));
        for (int x = 4; x < w - 2; x += 14) v.set(x, g + 5, 2, lamp(r, .3));
        gap(v, 0, 2, 0, 3, g, 3); gap(v, w - 1, 2, w - 1, 3, g, 3); // salidas de los extremos
        int from = 1;
        for (int k = 0; k <= 4; k++) {
            int U = k < 4 ? AT[k] : 0, C = U + CROSS, end = k < 4 ? U + 10 : w - 2;
            // salas a los lados de cada bloque
            for (int f = 0; f < 2; f++) rooms(v, a, r, from, end, f == 0 ? 6 : 5, d - 2, f == 0 ? 5 : 4, g + f * F, inner, s, f == 0 ? new String[]{"storage", "workshop", "locker", "storage", "kitchen"} : new String[]{"office", "server", "lab", "meeting", "locker", "office"});
            if (k == 4) break;
            for (int f = 0; f < 3; f++) gap(v, U + 15, 0, U + 18, 0, g + f * F, 4); // del reactor
            for (int f = 0; f < 2; f++) { // cruce hacia las turbinas y su escalera
                int y = g + f * F;
                for (int x : new int[]{C - 1, C + 4}) v.fill(x, y + 1, 5, x, y + F - 1, d - 2, inner, s);
                for (int z = 4; z < 6; z++) gap(v, C, z, C + 3, z, y, 4);
                gap(v, C, d - 1, C + 3, d - 1, y, 4);
                v.fill(C + 7, y + 1, 5, C + 7, y + F - 1, 14, inner, s); v.fill(C + 5, y + 1, 14, C + 6, y + F - 1, 14, inner, s);
                v.set(C + 1, y + F - 1, 12, lamp(r, .4));
            }
            // planta baja, entre la puerta del bloque y el cruce
            rooms(v, a, r, U + 11, C - 2, 6, d - 2, 5, g, inner, s, new String[]{"workshop", "storage", "locker", "workshop"});
            v.fill(U + 11, g + F + 1, 5, U + 11, top - 1, d - 2, inner, s);
            control(v, r, m, U + 12, 5, g + F, s ^ k, k == 0);
            for (int f = 0; f < 2; f++) a.stairs(C + 5, 6, g + f * F, F);
            for (int f = 0; f < 2; f++) gap(v, C + 4, 6, C + 4, 6, g + f * F, 2);
            for (int z = 7; z <= 13; z++) { v.set(C + 4, top + 1, z, BARS); v.set(C + 7, top + 1, z, BARS); } v.fill(C + 5, top + 1, 13, C + 6, top + 1, 13, BARS);
            decal(v, C, g + 3, d - 2, "electrical", N); decal(v, U + 14, g + F + 3, 1, "radioactive", S_);
            from = C + 8;
        }
        // desaireadores: depósitos tumbados sobre silletas
        for (int x0 = 6; x0 < w - 34; x0 += 38) {
            for (int x = x0; x < x0 + 24; x++) for (int y = 0; y <= 4; y++) for (int z = 0; z <= 4; z++) if (Math.hypot(y - 2, z - 2) < 2.5) v.set(x, top + 2 + y, 15 + z, B.mix(x == x0 || x == x0 + 23 ? "polished_deepslate" : "light_gray_concrete*4,smooth_stone*2,waxed_exposed_copper").at(s, x, y, z));
            for (int x = x0 + 3; x < x0 + 24; x += 8) v.fill(x, top + 1, 16, x + 1, top + 2, 18, B.mix(CONC), s);
            m.loot(x0 + 26, top + 1, 17, r.pick("nuclear", "industrial", "workshop"));
        }
        for (int x = 20; x < w; x += 62) m.spawner(x, top + 1, 8, r.pick(Mobs.Kind.WALKERS, Mobs.Kind.SPECIAL, Mobs.Kind.INFECTED_LAB));
        for (int x = 12; x < w; x += 24) v.set(x, g + H - 1, 8, lamp(r, .25));
        for (int x = 30; x < w; x += 55) { m.loot(x, g + 1, 1, "industrial"); m.spawner(x + 9, g + F + 1, 2, x < 90 ? Mobs.Kind.INFECTED_LAB : Mobs.Kind.WALKERS); }
        if (FCConfig.RUIN.get() > 0) { for (int k = 0; k < 4; k++) Finish.blast(v, r, r.i(8 + k * 74, 70 + k * 74), g + H + 1, r.i(3, 18), r.d(3.5, 5)); Finish.settle(v, r, .3); }
        return v;
    }

    /** Salas en fila de unos diez de ancho entre x0 y x1; la pared del pasillo es wz. */
    private static void rooms(Vox v, Arch a, Rand r, int x0, int x1, int z0, int z1, int wz, int y, B.Mix inner, long s, String[] types) {
        int len = x1 - x0 + 1;
        if (len < 5) return;
        int n = Math.max(1, Math.round(len / 11f));
        for (int k = 0; k < n; k++) {
            int p = x0 + len * k / n, q = x0 + len * (k + 1) / n - 1;
            if (k < n - 1) { v.fill(q, y + 1, z0, q, y + F - 1, z1, inner, s); q--; }
            int dx = r.i(p, q);
            a.innerDoor(dx, y + 1, wz, N);
            room(a.rooms, r, r.pick(types), p, z0, q, z1, y + 1);
        }
    }

    /* ---------- sala de control ---------- */

    private static final String PANEL = "light_blue_terracotta*7,light_gray_concrete*5,redstone_lamp*2,lime_concrete,red_concrete,yellow_concrete,black_concrete*2,observer[facing=north]," + Energy.CASING + "," + Energy.SHIELD;

    /**
     * Sala de control de un bloque, 31 x 15 desde (x0,z0): cuadro mural en arco, pupitres que lo siguen y cristalera al pasillo.
     * burnt = la del 4, desvalijada y a oscuras.
     */
    private static void control(Vox v, Rand r, Rooms m, int x0, int z0, int f, long s, boolean burnt) {
        int c = x0 + 15, x1 = x0 + 30, z1 = z0 + 15, y = f + 1;
        air(v, x0, y, z0, x1, f + F - 1, z1);
        v.fill(x0, f, z0, x1, f, z1, B.mix(burnt ? "light_gray_concrete*3,gray_concrete*2,white_terracotta*2" : "white_concrete*4,light_gray_concrete*3"), s);
        v.fill(x0, f + 7, z0, x1, f + 7, z1, burnt ? B.mix("light_gray_concrete*3,gray_concrete*2") : B.mix("white_concrete"), s);
        // cristalera y puerta al pasillo dorado
        for (int x = x0 + 3; x <= x1 - 3; x++) if (Math.abs(x - c) > 3) v.fill(x, y + 1, z0 - 1, x, y + 2, z0 - 1, r.chance(burnt ? .7 : .3) ? "air" : "glass_pane");
        gap(v, c - 1, z0 - 1, c + 1, z0 - 1, f, 3);
        for (int x = x0; x <= x1; x++) {
            int u = Math.abs(x - c), pz = z1 - (int) Math.round(u * u / 34.); // el cuadro se cierra hacia quien lo mira
            for (int z = pz; z <= z1; z++) for (int k = 0; k < 6; k++) {
                double t = Math.min(Math.hypot(x - c + 6, k - 2.6), Math.hypot(x - c - 6, k - 2.6));
                v.set(x, y + k, z, z > pz ? B.s("light_gray_concrete") : k == 0 || k == 5 ? B.s("light_gray_concrete") : t < 2.5 ? B.s(t > 1.9 ? "gray_concrete" : burnt && r.chance(.6) ? "black_concrete" : r.pick("lime_concrete", "yellow_concrete", "red_concrete", "orange_concrete", "white_concrete")) : burnt && r.chance(.45) ? B.s(r.pick("gray_concrete", "black_concrete", "polished_deepslate")) : B.mix(PANEL).get(r));
            }
            if (!burnt || r.chance(.3)) for (int k = 1; k < 4; k++) if (u < 13 && v.empty(x, y + k, pz - 1) && r.chance(.3)) v.set(x, y + k, pz - 1, r.pick("lever[face=wall,facing=north]", "stone_button[face=wall,facing=north]", "polished_blackstone_button[face=wall,facing=north]"));
            // pupitre: paralelo al cuadro, partido en tres mesas
            int dz = pz - 6;
            if (u > 11 || u == 4) continue;
            v.set(x, y, dz, B.mix(burnt ? "light_gray_concrete*2,gray_concrete,polished_andesite" : "smooth_quartz*3,light_gray_concrete").get(r));
            if (r.chance(burnt ? .35 : .85)) v.set(x, y + 1, dz, r.pick("lever[face=floor,facing=north]", "stone_button[face=floor,facing=north]", "polished_blackstone_button[face=floor]", "light_weighted_pressure_plate", "black_stained_glass_pane"));
            if (u % 3 == 1 && r.chance(burnt ? .4 : .9)) m.chair(x, y, dz - 1, burnt ? r.pick(E, W, S_) : S_);
        }
        for (int x = x0 + 5; x < x1; x += 5) v.set(x, f + 6, z0 + 6, burnt ? lamp(r, .2) : lamp(r, .5));
        v.fill(x0, y, z0, x0, y + 1, z0 + 2, HULL);
        // mando del reactor, apagado, delante del cuadro
        v.set(c, y, z1 - 1, "createnuclear:reactor_controller[facing=north,active=false,assembled=false]|observer[facing=north]");
        for (int x : new int[]{c - 8, c - 4, c + 4, c + 8}) { int u = Math.abs(x - c), pz = z1 - (int) Math.round(u * u / 34.); Energy.device(v, x, y + 2, pz - 1, x < c ? "powergrid:voltage_gauge" : "powergrid:current_gauge", Direction.NORTH, "observer"); }
        m.loot(x1, y, z0, "nuclear"); m.loot(x1, y, z0 + 2, "electronics"); m.loot(x0, y, z0 + 4, burnt ? "nuclear_core" : "nuclear");
        m.spawner(x1 - 2, y, z0 + 1, burnt ? Mobs.Kind.SPECIAL : Mobs.Kind.INFECTED_LAB);
        for (int k = 0; k < (burnt ? 22 : 10); k++) { int x = r.i(x0 + 2, x1 - 2), z = r.i(z0 + 1, z0 + 8); if (v.empty(x, y, z)) v.set(x, y, z, burnt ? r.pick("gravel", "light_gray_carpet", "cobblestone_slab", "cobweb") : r.pick("white_carpet", "light_gray_carpet", "cobweb")); }
        if (burnt) for (int k = 0; k < 3; k++) { int x = r.i(x0 + 3, x1 - 3); air(v, x, f + 7, z0 + 2 + k * 2, x + 2, f + 7, z0 + 3 + k * 2); }
        gap(v, c - 1, z0, c + 1, z0 + 1, f, 3);
    }

    /* ---------- sala de turbinas ---------- */

    /** Ocho grupos en fila bajo una sola cubierta de 306 de largo. El extremo oeste, junto al bloque 4, ardió. */
    static Vox hall(Rand r, int d) {
        int w = LONG, g = 2, h = 21, x1 = w - 1, z1 = d - 1, my = g + F;
        Vox v = new Vox(w, g + h + 8, d, g);
        long s = r.next();
        Rooms m = new Rooms(v, r);
        v.fill(0, g - 1, 0, x1, g - 1, z1, "stone"); v.fill(0, g, 0, x1, g, z1, B.mix("polished_andesite*5,smooth_stone*2"), s);
        air(v, 1, g + 1, 1, x1 - 1, g + h, z1 - 1);
        for (int x = 0; x <= x1; x++) for (int z = 0; z <= z1; z++) {
            boolean ex = x == 0 || x == x1, ez = z == 0 || z == z1, burnt = x < 62;
            int y0 = g + h + 1 + Math.min(z, z1 - z) / 5;
            v.set(x, y0, z, x % 12 > 7 && z > 5 && z < z1 - 5 ? B.s(burnt ? "gray_stained_glass" : "light_gray_stained_glass") : B.mix(burnt ? SOOT : STEEL + "*4,gray_concrete*2").at(s, x, y0, z));
            if (!ex && !ez) { if (x % 12 == 6) { v.set(x, y0 - 1, z, girder(false)); if (y0 > g + h + 1) v.set(x, g + h, z, girder(false)); if (z % 5 == 0) for (int y = g + h + 1; y < y0 - 1; y++) v.set(x, y, z, "chain"); } continue; }
            int u = ez ? x : z;
            boolean post = u % 6 == 0 || ex && ez;
            for (int y = 1; y < y0 - g; y++) {
                boolean win = !post && z != 0 && (y >= 5 && y <= 8 || y >= 12 && y <= 17);
                v.set(x, g + y, z, post ? B.mix(CONC).at(s, x, y, z) : win ? r.chance(burnt ? .75 : .4) ? B.AIR : B.s(y == 8 || y == 17 ? "create:industrial_iron_window|gray_stained_glass" : "light_blue_stained_glass_pane") : B.mix(burnt ? SOOT : WHITE).at(s, x, y, z));
            }
        }
        // portones: extremos y uno por cada dos grupos al sur
        for (int x : new int[]{0, x1}) air(v, x, g + 1, 22, x, g + 6, 27);
        for (int x = 32; x < w; x += 75) air(v, x + 1, g + 1, z1, x + 5, g + 6, z1);
        for (int n = 0; n < 8; n++) turbo(v, m, 5 + n * 37 + n / 2 * 2, 15, g, r.chance(.4), s ^ n);
        // altillo del norte: sigue el pasillo de las salas de control y baja a la nave entre grupo y grupo
        for (int x = 1; x < x1; x++) for (int z = 1; z <= 5; z++) { v.set(x, my, z, z < 3 ? B.mix("polished_andesite*3,smooth_stone").at(s, x, 0, z) : B.s(CATWALK)); if (z == 5) rail(v, x, my + 1, z, S_); }
        for (int x = 6; x < x1; x += 6) post(v, x, g + 1, 5, my - 1);
        for (int U : AT) {
            int C = U + CROSS;
            for (int f = 0; f < 2; f++) gap(v, C, 0, C + 3, 0, g + f * F, 4);
            for (int k = 0; k < F; k++) for (int z = 6; z <= 7; z++) { // sube hacia el oeste hasta el altillo
                int x = C + 2 + k, y = my - k;
                v.set(x, y, z, B.f("polished_andesite_stairs", W)); if (y > g + 1) v.set(x, y - 1, z, "polished_andesite"); air(v, x, y + 1, z, x, y + 4, z);
            }
            v.fill(C, my, 6, C + 1, my, 7, CATWALK); air(v, C, my + 1, 5, C + 1, my + 1, 7);
            for (int z = 6; z <= 7; z++) rail(v, C, my + 1, z, W); for (int x = C; x <= C + 1; x++) if (v.empty(x, my + 1, 8)) rail(v, x, my + 1, 7, S_);
            post(v, C, g + 1, 7, my - 1);
        }
        for (int x = 12; x < x1; x += 24) { if (v.empty(x, my + 1, 1)) m.loot(x, my + 1, 1, r.pick("electronics", "workshop", "nuclear")); v.fill(x + 2, my + 1, 1, x + 4, my + 2, 1, r.pick(HULL, "create:railway_casing|iron_block")); decal(v, x + 3, my + 1, 2, "electrical", S_); }
        for (int x = 26; x < x1; x += 74) m.spawner(x, my + 1, 3, Mobs.Kind.SPECIAL);
        // condensadores y bancos junto al muro sur
        for (int x = 12; x < x1 - 14; x += 37) { for (int k = 0; k < 9; k++) for (int y = 0; y < 4; y++) for (int z = 0; z < 4; z++) if (Math.hypot(y - 1.5, z - 1.5) < 2.1 && v.empty(x + k, g + 2 + y, 24 + z)) v.set(x + k, g + 2 + y, 24 + z, B.mix(k == 0 || k == 8 ? "polished_deepslate" : "waxed_weathered_cut_copper*3,light_blue_terracotta").at(s, x + k, y, z)); v.fill(x + 1, g + 1, 25, x + 7, g + 1, 26, B.mix(CONC), s); }
        for (int x = 24; x < x1; x += 74) m.workshop(x, z1 - 3, x + 7, z1 - 1, g + 1);
        // puentes grúa sobre dos carriles
        for (int z : new int[]{8, z1 - 1}) v.fill(1, g + 17, z, x1 - 1, g + 17, z, girder(true));
        for (int bx : new int[]{r.i(40, 90), r.i(150, 260)}) { v.fill(bx, g + 18, 8, bx + 1, g + 18, z1 - 1, "yellow_concrete"); v.fill(bx, g + 19, 17, bx + 1, g + 19, 19, HULL); v.fill(bx, g + 14, 18, bx, g + 17, 18, "chain"); v.set(bx, g + 13, 18, "iron_block"); }
        for (int x = 18; x < x1; x += 24) v.set(x, g + h - 1, 22, lamp(r, .2));
        if (FCConfig.RUIN.get() > 0) { // el incendio se llevó la cubierta del oeste
            for (int[] q : new int[][]{{18, 14, 9}, {38, 20, 11}, {55, 10, 7}}) Finish.blast(v, r, q[0], g + h + 4, q[1], q[2]);
            for (int x = 100; x < w - 10; x += 58) Finish.blast(v, r, x + r.i(30), g + h + 4, r.i(10, 26), r.d(4.5, 7));
            Finish.settle(v, r, .45);
            for (int x : new int[]{20, 40, 56}) Finish.rubble(v, r, x, 22, 4, 3, B.mix(RUBBLE));
        }
        return v;
    }
}
