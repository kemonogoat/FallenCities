package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/**
 * Las piezas de una depuradora, cada una en su volumen: decantadores con puente giratorio, balsas de aireación, desarenador, rejas, filtros, digestores, bombas, soplantes, laboratorio,
 * depósito elevado y lo de abajo: bocas de escalera y cámaras de las galerías. La capa g es el suelo del recinto. El plano que las reparte está en WaterPlant.
 */
public final class Waterworks {
    /** Medidas en planta. */
    static final int RAD = 13, CLAR = 2 * RAD + 3, BAS_W = 41, BAS_D = 22, GRIT_W = 46, GRIT_D = 18, SCR_W = 28, SCR_D = 16, FIL_W = 40, FIL_D = 24, DIG_W = 81, DIG_D = 28, PUMP_W = 36, PUMP_D = 16, BLOW_W = 28, BLOW_D = 16,
        LAB_W = 42, LAB_D = 18, TOW = 23, GAS = 13, SILO_W = 14, SILO_D = 24, BED_W = 14, BED_D = 12, ACC_W = 5, ACC_D = 13, VAULT = 13;
    /** Suelo en las balsas y en las piezas de galería. */
    private static final int G = 6, DEEP = 9;
    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, WE = Direction.WEST;
    static final String WALL = "light_gray_concrete*6,smooth_stone*2,andesite", BED = "green_terracotta*4,moss_block*3,green_concrete*2,lime_terracotta", SLUDGE = "mud*4,packed_mud*3,brown_terracotta*2,coarse_dirt*2", PIPE = "waxed_weathered_copper*4,waxed_exposed_copper*2,waxed_oxidized_copper",
        FLOOR = "polished_andesite*3,smooth_stone*3,stone";

    private final Vox v;
    private final Rand r;
    private final long s;
    private final Arch a;
    private final Rooms m;
    private final Theme th;

    private Waterworks(long seed, Theme th, int w, int h, int d, int g) {
        v = new Vox(w, g + h, d, g); r = new Rand(seed); s = r.next(); a = new Arch(v, r.fork(1)); m = a.rooms; this.th = th;
        a.style(Arch.CONCRETE[1], Arch.F_CONCRETE[0]);
    }

    private Vox done(double decay) {
        Finish.settle(v, r, .3);
        Finish.last(v, r, decay * FCConfig.RUIN.get(), th, true, .3, .3 * FCConfig.GREEN.get());
        return v;
    }

    /* ---------- balsas ---------- */

    static Vox clarifier(long seed, Theme th, boolean wet) { Waterworks w = new Waterworks(seed, th, CLAR, 7, CLAR, G); w.clarifier(RAD + 1, RAD + 1, wet, w.r.pick(N, E, SO, WE)); return w.done(.08); }

    /** Fondo de una columna con agua: en las manchas de lodo y algas sube hasta casi la superficie, que es lo que la tiñe de verde, o asoma. */
    private int scum(int x, int z, int bed) { double n = Noise.fbm(s ^ 12, x * .13, z * .13) + Rand.at(s ^ 13, x, z) * .08; return n > .64 ? G - 1 : n > .4 ? Math.max(bed, G - 2) : bed; }

    /** Agua con algas: el fondo verde y poca profundidad le dan el color. */
    private void pool(int x, int z, int bed) {
        bed = scum(x, z, bed);
        v.set(x, bed, z, B.mix(BED).at(s, x, bed, z));
        for (int y = bed + 1; y < G; y++) v.set(x, y, z, "water");
        v.set(x, G, z, B.AIR);
        double k = Rand.at(s ^ 5, x, z), n = Noise.n2(s ^ 9, x * .2, z * .2);
        if (bed == G - 1) return;
        if (n > .62 && k < .55) { if (k < .4) v.set(x, G, z, "lily_pad"); } else if (k < .1 && bed < G - 2) v.set(x, bed + 1, z, "seagrass");
    }

    private void dry(int x, int z, int bed) {
        double k = Rand.at(s ^ 6, x, z);
        v.set(x, bed, z, B.mix(SLUDGE).at(s, x, bed, z));
        for (int y = bed + 1; y <= G + 1; y++) v.set(x, y, z, B.AIR);
        if (k < .05) v.set(x, bed + 1, z, k < .02 ? "dead_bush" : "brown_carpet");
    }

    /** Decantador: canal perimetral con su vertedero, columna central y puente que llega del centro al borde hacia d. */
    private void clarifier(int cx, int cz, boolean wet, Direction d) {
        B.Mix wall = B.mix(WALL);
        for (int i = -RAD - 1; i <= RAD + 1; i++) for (int j = -RAD - 1; j <= RAD + 1; j++) {
            double l = Math.hypot(i, j); int x = cx + i, z = cz + j;
            if (l > RAD + .5) continue;
            v.set(x, G + 1, z, B.AIR);
            for (int y = 1; y <= G; y++) v.set(x, y, z, "stone");
            if (l > RAD - .5) { for (int y = G - 3; y <= G + 1; y++) v.set(x, y, z, wall.at(s, x, y, z)); continue; }
            if (l > RAD - 1.6) { if (wet) pool(x, z, G - 2); else dry(x, z, G - 2); continue; }
            if (l > RAD - 2.6) { for (int y = 1; y < G; y++) v.set(x, y, z, wall.at(s, x, y, z)); v.set(x, G, z, "smooth_stone"); continue; }
            int bed = l < 4 ? 1 : 2;
            if (wet) pool(x, z, bed); else dry(x, z, bed);
        }
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) if (i == 0 || j == 0) v.fill(cx + i, 1, cz + j, cx + i, G, cz + j, wall, s);
        Direction o = d.getClockWise();
        // rasquetas: cuelgan del puente hasta el fondo
        for (int k = 2; k <= RAD - 3; k++) { int x = cx + d.getStepX() * k, z = cz + d.getStepZ() * k; v.set(x, G, z, Works.HULL); if (k % 3 == 0) v.fill(x, k < 4 ? 2 : 3, z, x, G - 1, z, "polished_deepslate_wall"); if (!wet) v.set(x, k < 4 ? 2 : 3, z, "iron_bars"); }
        for (int k = -1; k <= RAD; k++) for (int q = -1; q <= 1; q++) v.set(cx + d.getStepX() * k + o.getStepX() * q, G + 1, cz + d.getStepZ() * k + o.getStepZ() * q, k < 2 ? Works.STEEL : Works.GRATE);
        for (int k = 0; k <= RAD - 1; k++) for (int q : new int[]{-1, 1}) v.set(cx + d.getStepX() * k + o.getStepX() * q, G + 2, cz + d.getStepZ() * k + o.getStepZ() * q, B.set(B.s(Works.RAIL), (q < 0 ? o.getOpposite() : o).getName(), "true"));
        v.set(cx, G + 2, cz, "create:andesite_casing|iron_block"); v.set(cx, G + 3, cz, B.s("create:cogwheel[axis=y]|smooth_stone_slab"));
        v.set(cx - d.getStepX(), G + 2, cz - d.getStepZ(), B.set(B.s(Works.RAIL), d.getOpposite().getName(), "true"));
        // subida desde fuera, a cada lado del puente y por el lado contrario
        for (int k : new int[]{1, -1}) for (int q = -1; q <= 1; q++) v.set(cx + d.getStepX() * (RAD + 1) * k + o.getStepX() * q, G + 1, cz + d.getStepZ() * (RAD + 1) * k + o.getStepZ() * q, B.f("polished_andesite_stairs", k > 0 ? d.getOpposite() : d));
        for (int k = 1; k < 3; k++) v.set(cx + o.getStepX() * (RAD - k), G, cz + o.getStepZ() * (RAD - k), "smooth_stone"); // plancha del borde al vertedero: también es la salida para quien caiga al agua
        if (!wet) { // bajada al fondo
            int e = RAD - 3; // primera celda por dentro del vertedero
            for (int y = 3; y <= G; y++) v.set(cx + o.getStepX() * e, y, cz + o.getStepZ() * e, B.f("ladder", o.getOpposite()));
            m.loot(cx - o.getStepX() * 5, 3, cz - o.getStepZ() * 5, "waterworks"); m.spawner(cx - d.getStepX() * 5, 3, cz - d.getStepZ() * 5, Mobs.Kind.SEWER);
        }
        if (r.chance(.8)) m.loot(cx + o.getStepX(), G + 2, cz + o.getStepZ(), "waterworks");
    }

    /** Tres canales de aireación con muros por los que se anda, puentes con su turbina y difusores en el fondo de los secos. dry = canal vacío; 3, todos; 4, ninguno. */
    static Vox basin(long seed, Theme th, int dry) { Waterworks w = new Waterworks(seed, th, BAS_W, 8, BAS_D, G); w.basin(dry); return w.done(.06); }

    private void basin(int dry) {
        int x1 = BAS_W - 1, z1 = BAS_D - 1;
        v.fill(1, 1, 0, x1, G + 1, z1, B.mix(WALL), s);
        for (int k = 0; k < 3; k++) v.fill(2, 3, 1 + k * 7, x1 - 1, G + 1, 6 + k * 7, B.AIR);
        for (int k = 0; k < 3; k++) for (int x = 7; x < x1 - 2; x += 9) {
            int z = 1 + k * 7;
            v.fill(x - 1, G + 1, z, x + 1, G + 1, z + 5, Works.GRATE);
            v.set(x, G + 1, z + 2, "create:andesite_casing|iron_block"); v.set(x, G + 2, z + 2, B.f("create:encased_fan|iron_block", Direction.UP));
            for (int y = 4; y <= G; y++) v.set(x, y, z + 2, "create:shaft[axis=y]|iron_bars");
            for (int q = -1; q <= 1; q++) { v.set(x + q, 4, z + 2, "iron_bars"); v.set(x, 4, z + 2 + q, "iron_bars"); }
        }
        Works.edge(v, 1, 0, x1, z1, G + 2);
        for (int k = 0; k < 3; k++) {
            boolean empty = k == dry || dry == 3; int z0 = 1 + k * 7;
            for (int x = 2; x < x1; x++) for (int z = z0; z < z0 + 6; z++) {
                v.set(x, 2, z, B.mix(empty ? SLUDGE : BED).at(s, x, 2, z));
                if (empty) { if (z % 2 == 0 && x % 9 != 0 && v.empty(x, 3, z)) v.set(x, 3, z, "create:fluid_pipe[east=true,west=true]|iron_bars"); continue; }
                for (int y = 3, bed = scum(x, z, 2); y < G; y++) if (v.empty(x, y, z)) v.set(x, y, z, y <= bed ? B.mix(BED).at(s, x, y, z) : B.s("water"));
                if (Rand.at(s ^ 5, x, z) < .12 && scum(x, z, 2) < G - 1 && v.empty(x, G, z)) v.set(x, G, z, "lily_pad");
            }
            if (empty) {
                for (int y = 3; y <= G + 1; y++) v.set(2, y, z0 + 2, B.f("ladder", E));
                v.fill(2, G + 2, z0 + 2, 2, G + 3, z0 + 2, B.AIR); v.set(1, G + 2, z0 + 2, B.AIR);
                m.loot(x1 - 2, 3, z0 + 1, "waterworks"); if (r.chance(.5)) m.loot(13, 3, z0 + 3, "sewer"); if (k % 2 == 0) m.spawner(x1 - 6, 3, z0 + 3, Mobs.Kind.SEWER);
            }
        }
        for (int z : new int[]{0, 7, 14, 21}) { v.set(0, G + 1, z, B.f("polished_andesite_stairs", E)); v.set(1, G + 2, z, B.AIR); }
        if (r.chance(.6)) m.loot(x1 - 1, G + 2, 7, "waterworks");
    }

    /** Desarenador: tres canales largos con fondo de arena, un puente rascador que los cruza y el tornillo que saca la arena a sus contenedores. */
    static Vox grit(long seed, Theme th) { Waterworks w = new Waterworks(seed, th, GRIT_W, 9, GRIT_D, G); w.grit(); return w.done(.08); }

    private void grit() {
        int x1 = 37, z1 = GRIT_D - 1, dry = r.i(3);
        v.fill(1, 1, 0, x1, G + 1, z1, B.mix(WALL), s);
        for (int k = 0; k < 3; k++) {
            int z0 = 1 + k * 6; if (k == 2) z0 = 12;
            for (int x = 2; x < x1; x++) for (int z = z0; z < z0 + 4; z++) {
                v.fill(x, 3, z, x, G + 1, z, B.AIR);
                v.set(x, 2, z, B.mix(k == dry ? "sand*4,gravel*3,mud*2" : "sand*3,green_terracotta*2,gravel,moss_block").at(s, x, 2, z));
                if (k != dry) { for (int y = 3, bed = scum(x, z, 2); y < G; y++) v.set(x, y, z, y <= bed ? B.mix(BED).at(s, x, y, z) : B.s("water")); if (Rand.at(s ^ 5, x, z) < .07 && scum(x, z, 2) < G - 1) v.set(x, G, z, "lily_pad"); }
                else if (Noise.n2(s, x * .3, z * .5) > .6) v.set(x, 3, z, "sand");
            }
        }
        int b = r.i(10, 28), zd = dry == 2 ? 12 : 1 + dry * 6; // puente rascador
        v.fill(b, G + 2, 0, b + 2, G + 2, z1, Works.GRATE); for (int z : new int[]{0, z1}) v.fill(b, G + 2, z, b + 2, G + 2, z, Works.HULL);
        for (int k = 0; k < 3; k++) { int z = (k == 2 ? 12 : 1 + k * 6) + 1; v.fill(b + 1, 4, z, b + 1, G + 1, z, "polished_deepslate_wall"); }
        v.fill(b + 1, G + 3, 8, b + 1, G + 3, 9, "create:andesite_casing|iron_block"); v.set(b - 1, G + 2, 5, B.f("polished_andesite_stairs", E)); v.set(b - 1, G + 2, 11, B.f("polished_andesite_stairs", E));
        Works.edge(v, 1, 0, x1, z1, G + 2); Works.edge(v, b, 0, b + 2, z1, G + 3);
        for (int z : new int[]{0, 5, 11, 17}) { v.set(0, G + 1, z, B.f("polished_andesite_stairs", E)); v.set(1, G + 2, z, B.AIR); }
        for (int y = 3; y <= G + 1; y++) v.set(2, y, zd + 1, B.f("ladder", E));
        v.set(1, G + 2, zd + 1, B.AIR); m.loot(x1 - 2, 3, zd + 2, "waterworks"); m.spawner(x1 - 8, 3, zd + 1, Mobs.Kind.SEWER);
        // clasificador de arena
        v.fill(38, G, 2, GRIT_W - 1, G, 15, "smooth_stone");
        Works.line(v, 37, G + 2, 5, 43, G + 6, 5, B.mix("polished_deepslate"), s); Works.line(v, 37, G + 2, 6, 43, G + 6, 6, B.mix("create:metal_girder|iron_bars"), s);
        v.fill(41, G + 1, 5, 41, G + 3, 6, Works.HULL);
        v.walls(42, G + 1, 3, 44, G + 2, 8, B.mix("yellow_concrete*3,yellow_terracotta"), s); v.fill(43, G + 1, 4, 43, G + 1, 7, "sand");
        v.walls(42, G + 1, 10, 44, G + 2, 14, B.mix("yellow_concrete*3,yellow_terracotta"), s); v.fill(43, G + 1, 11, 43, G + 1, 13, "gravel"); m.loot(40, G + 1, 12, "industrial");
    }

    /* ---------- naves ---------- */

    /** Nave de una planta con su suelo, su cubierta y un portón en el lado oeste; interior vacío. */
    private void hall(int w, int d, int h, int gate) {
        v.fill(0, G, 0, w - 1, G, d - 1, "smooth_stone");
        a.facade(1, 1, w - 2, d - 2, G, h);
        v.fill(1, G, 1, w - 2, G, d - 2, B.mix(FLOOR), s); a.air(2, G + 1, 2, w - 3, G + h - 1, d - 3);
        a.slab(1, 1, w - 2, d - 2, G + h); a.parapet(1, 1, w - 2, d - 2, G + h + 1); a.roof(2, 2, w - 3, d - 3, G + h + 1);
        v.fill(1, G + 1, gate - 2, 1, G + 4, gate + 1, B.AIR); if (r.chance(.5)) v.fill(1, G + 4, gate - 2, 1, G + 4, gate + 1, Works.STEEL);
        ladder(0, d - 4, G + h);
        for (int x = 6; x < w - 4; x += 7) for (int z = 5; z < d - 3; z += 6) v.set(x, G + h - 1, z, "redstone_lamp");
    }

    /** Escala exterior hasta la azotea, sobre el muro que queda al este o, en x > 0, al oeste. */
    private void ladder(int x, int z, int roof) {
        int in = x == 0 ? 1 : x - 1;
        for (int y = G + 1; y <= roof + 1; y++) { if (y <= roof) v.set(in, y, z, "smooth_stone"); else v.fill(in, y, z, in, y + 1, z, B.AIR); v.set(x, y, z, B.f("ladder", x == 0 ? WE : E)); }
    }

    /** Sala de bombas: grupos en fila, tuberías bajo el techo y cuarto de mando. La boca de la galería va en el lado oeste, junto al portón. */
    static Vox pumps(long seed, Theme th) { Waterworks w = new Waterworks(seed, th, PUMP_W, 15, PUMP_D, G); w.pumps(); return w.done(.1); }

    private void pumps() {
        int h = 7, y = G + 1; hall(PUMP_W, PUMP_D, h, 11);
        v.fill(27, y, 2, 27, G + h - 1, 13, a.inner, s); a.innerDoor(27, y, 10, WE); m.furnish("server", 28, 2, 33, 13, y, h - 1);
        for (int k = 0; k < 6; k++) {
            int x = 4 + k * 4; boolean gone = r.chance(.2);
            v.fill(x, y, 3, x + 1, y, 6, "smooth_stone");
            if (!gone) { v.fill(x, y + 1, 3, x + 1, y + 2, 4, k % 2 == 0 ? "blue_concrete" : "cyan_terracotta"); v.set(x, y + 1, 5, "create:shaft[axis=z]|iron_bars"); v.set(x + 1, y + 1, 5, B.s("create:cogwheel[axis=z]|iron_bars")); v.fill(x, y + 1, 6, x + 1, y + 1, 6, "green_concrete"); }
            v.fill(x, y + (gone ? 1 : 3), 3, x, G + h - 1, 3, "create:fluid_pipe[up=true,down=true]|waxed_copper_block");
        }
        v.fill(3, G + h - 1, 3, 26, G + h - 1, 3, B.mix(PIPE), s);
        m.loot(2, y, 7, "waterworks"); m.loot(26, y, 13, "waterworks"); m.loot(20, y, 13, "workshop"); m.loot(33, y, 12, "waterworks");
        for (int x = 21; x < 25; x++) if (v.empty(x, y, 13)) v.set(x, y, 13, r.pick("spruce_slab[type=top]", "create:andesite_casing|iron_block", "smithing_table"));
        m.spawner(18, y, 9, Mobs.Kind.WALKERS); a.sign(0, y + 2, 14, WE, "white", true, "SALA DE", "BOMBAS");
    }

    /** Soplantes: cuatro turbinas de aire con su filtro y el colector que sale por el norte hacia las balsas. */
    static Vox blowers(long seed, Theme th) { Waterworks w = new Waterworks(seed, th, BLOW_W, 16, BLOW_D, G); w.blowers(); return w.done(.1); }

    private void blowers() {
        int h = 8, y = G + 1; hall(BLOW_W, BLOW_D, h, 12);
        for (int k = 0; k < 4; k++) {
            int x = 6 + k * 5; boolean open = r.chance(.3);
            v.fill(x, y, 5, x + 2, y, 9, "smooth_stone"); v.fill(x, y + 1, 5, x + 2, y + 2, 6, open ? "create:andesite_casing|iron_block" : "green_concrete");
            v.fill(x, y + 1, 8, x + 2, y + 3, 9, "light_blue_terracotta"); v.set(x + 1, y + 2, 10, B.f("create:encased_fan|iron_block", SO)); v.set(x + 1, y + 1, 7, "create:shaft[axis=z]|iron_bars");
            v.fill(x + 1, y + 3, 5, x + 1, G + h - 3, 5, B.mix(PIPE), s); v.fill(x + 1, G + h - 2, 3, x + 1, G + h - 2, 5, B.mix(PIPE), s);
        }
        v.fill(2, G + 6, 2, 23, G + 7, 3, B.mix(PIPE), s); v.fill(1, G + 6, 0, 2, G + 7, 2, B.mix(PIPE), s);
        m.loot(25, y, 3, "waterworks"); m.loot(25, y, 13, "industrial"); m.loot(14, y, 13, "workshop"); m.spawner(20, y, 12, Mobs.Kind.WALKERS); a.sign(0, y + 2, 9, WE, "white", true, "SOPLANTES");
    }

    /** Rejas de la entrada: el canal que llega bajo la nave, tres rejas inclinadas con su peine y la cinta que saca los residuos. */
    static Vox screens(long seed, Theme th) { Waterworks w = new Waterworks(seed, th, SCR_W, 16, SCR_D, G); w.screens(); return w.done(.12); }

    private void screens() {
        int h = 8, y = G + 1; hall(SCR_W, SCR_D, h, 12);
        for (int k = 0; k < 3; k++) { // canales de norte a sur
            int x0 = 7 + k * 6; boolean wet = k != 1;
            v.fill(x0 - 1, 1, 2, x0 + 3, G, 13, B.mix(WALL), s);
            for (int x = x0; x < x0 + 3; x++) for (int z = 2; z < 9; z++) {
                v.fill(x, 3, z, x, G, z, B.AIR); v.set(x, 2, z, B.mix(wet ? BED : SLUDGE).at(s, x, 2, z)); if (wet) for (int q = 3; q < G; q++) v.set(x, q, z, "water");
                if (z == 6) for (int q = 3; q < G + 3; q++) v.set(x, q, z, "iron_bars");
            }
            v.fill(x0, G + 3, 6, x0 + 2, G + 3, 6, "yellow_concrete"); v.set(x0 + 1, G + 4, 6, "create:andesite_casing|iron_block"); v.fill(x0, G, 7, x0 + 2, G, 8, Works.GRATE);
            if (!wet) { for (int q = 3; q <= G; q++) v.set(x0, q, 5, B.f("ladder", E)); m.loot(x0 + 2, 3, 3, "sewer"); }
        }
        for (int x = 5; x < 24; x++) v.set(x, y, 10, x == 5 || x == 23 ? "create:andesite_casing|iron_block" : "black_concrete"); // cinta
        v.walls(24, y, 9, 26, y + 1, 12, B.mix("green_concrete*3,green_terracotta"), s); m.loot(25, y, 10, "trash");
        Works.edge(v, 6, 2, 23, 8, G + 1);
        m.loot(3, y, 3, "waterworks"); m.spawner(4, y, 6, Mobs.Kind.SEWER); a.sign(0, y + 2, 14, WE, "white", true, "REJAS", "ENTRADA");
    }

    /** Filtros de arena: dos filas de celdas hundidas a los lados de un pasillo con sus pupitres, bajo una nave de lucernarios. La boca de la galería va al fondo del pasillo. */
    static Vox filters(long seed, Theme th) { Waterworks w = new Waterworks(seed, th, FIL_W, 17, FIL_D, G); w.filters(); return w.done(.12); }

    private void filters() {
        int h = 9, y = G + 1; hall(FIL_W, FIL_D, h, 12);
        for (int k = 0; k < 8; k++) {
            int x0 = 9 + k % 4 * 7, z0 = k < 4 ? 3 : 15; boolean wet = r.chance(.55);
            v.fill(x0 - 1, 2, z0 - 1, x0 + 6, G + 1, z0 + 6, B.mix(WALL), s);
            for (int x = x0; x < x0 + 6; x++) for (int z = z0; z < z0 + 6; z++) {
                v.fill(x, 3, z, x, G + 1, z, B.AIR); boolean gutter = (x - x0) == 2 || (x - x0) == 3;
                v.set(x, 3, z, gutter ? B.s("smooth_stone") : B.mix("sand*6,gravel,mud").at(s, x, 3, z)); if (gutter) v.set(x, 4, z, "smooth_stone_slab");
                if (wet) for (int q = 4; q < G + 1; q++) v.set(x, q, z, gutter && q == 4 ? "smooth_stone_slab[waterlogged=true]" : "water");
                else if (Rand.at(s, x, z) < .06) v.set(x, 4, z, "dead_bush");
            }
            int zc = k < 4 ? 10 : 13; // pupitre y válvulas
            v.set(x0 + 2, y, zc, "create:andesite_casing|iron_block"); v.set(x0 + 2, y + 1, zc, B.f("lever[face=floor]", k < 4 ? SO : N)); v.set(x0 + 4, y, zc, "create:fluid_pipe[up=true,down=true]|waxed_copper_block"); v.set(x0 + 4, y + 1, zc, "create:fluid_tank|waxed_copper_block");
            if (!wet) { for (int q = 4; q <= G + 1; q++) v.set(x0, q, z0 + (k < 4 ? 5 : 0), B.f("ladder", k < 4 ? N : SO)); if (r.chance(.6)) m.loot(x0 + 5, 4, z0 + 3, "waterworks"); }
        }
        for (int x = 10; x < FIL_W - 4; x += 6) v.fill(x, G + h, 4, x + 2, G + h, FIL_D - 5, "light_blue_stained_glass");
        m.loot(36, y, 12, "waterworks"); m.loot(37, y, 3, "waterworks"); m.spawner(24, y, 12, Mobs.Kind.SEWER); a.sign(0, y + 2, 8, WE, "white", true, "FILTROS", "DE ARENA");
    }

    /** Laboratorio, oficinas y sala de control: cuatro plantas con la escalera en medio. */
    static Vox lab(long seed, Theme th) { Waterworks w = new Waterworks(seed, th, LAB_W, 30, LAB_D, G); w.lab(); return w.done(.12); }

    private void lab() {
        int x0 = 1, x1 = LAB_W - 2, z0 = 1, z1 = LAB_D - 3, h = 5, n = 4, st = 20;
        a.style(Arch.CONCRETE[1], Arch.F_CONCRETE[1]); m.color = "white";
        v.fill(0, G, 0, LAB_W - 1, G, LAB_D - 1, "smooth_stone");
        String[][] kind = {{"lobby", "lab", "storage", "lab"}, {"lab", "lab", "surgery", "lab"}, {"office", "meeting", "office", "kitchen"}, {"server", "office", "server", "meeting"}};
        for (int f = 0; f < n; f++) { int q = G + f * h; a.slab(x0, z0, x1, z1, q); a.air(x0 + 1, q + 1, z0 + 1, x1 - 1, q + h - 1, z1 - 1); a.facade(x0, z0, x1, z1, q, h); }
        a.slab(x0, z0, x1, z1, G + n * h);
        for (int f = 0; f < n; f++) { // salas al norte, pasillo al sur, escalera en el centro
            int q = G + f * h; v.fill(x0 + 1, q + 1, 11, x1 - 1, q + h - 1, 11, a.inner, s);
            for (int w : new int[]{10, st - 1, st + 2, 31}) v.fill(w, q + 1, z0 + 1, w, q + h - 1, 10, a.inner, s);
        }
        for (int f = n - 2; f >= 0; f--) stairs(a, st, 11, G + f * h, h);
        for (int f = 0; f < n; f++) {
            int q = G + f * h; a.air(st, q + 1, 11, st + 1, q + 3, 11);
            int[][] at = {{2, 9}, {11, 18}, {23, 30}, {32, 39}};
            for (int k = 0; k < 4; k++) { a.innerDoor((at[k][0] + at[k][1]) / 2, q + 1, 11, SO); m.furnish(kind[f][k], at[k][0], z0 + 1, at[k][1], 10, q + 1, h - 1); }
            m.loot(r.chance(.5) ? 38 : 3, q + 1, 13, f == 3 ? "office" : "waterworks"); if (f != 2) m.spawner(f % 2 == 0 ? 34 : 7, q + 1, 12, f == 1 ? Mobs.Kind.INFECTED_LAB : Mobs.Kind.WALKERS);
        }
        m.loot(26, G + 1, 4, "lab"); m.loot(13, G + h + 1, 4, "lab");
        for (int[] d : new int[][]{{14, z1, 1}, {5, z0, 0}}) { Direction o = d[2] == 1 ? SO : N; v.door(d[0], G + 1, d[1], "create:framed_glass_door|spruce_door", o, true, false); v.fill(d[0], G + 1, d[1] - o.getStepZ(), d[0], G + 2, d[1] - o.getStepZ(), B.AIR); }
        v.fill(11, G + 4, z1 + 1, 17, G + 4, z1 + 2, "smooth_quartz_slab");
        a.parapet(x0, z0, x1, z1, G + n * h + 1); a.roof(x0 + 1, z0 + 1, x1 - 1, z1 - 1, G + n * h + 1);
        ladder(LAB_W - 1, 13, G + n * h);
        a.sign(17, G + 3, z1 + 1, SO, "blue", true, "", "CONTROL Y", "LABORATORIO");
        if (r.chance(.5 * FCConfig.RUIN.get())) Finish.blast(v, r, r.chance(.5) ? 3 : 38, G + 14, 5, r.d(3, 4.5));
    }

    /** Escalera de un tramo hacia el norte, de dos de ancho, entre el pasillo de abajo y el de arriba: sube y vuelve por un descansillo. */
    private void stairs(Arch b, int x, int z, int y, int h) {
        v.fill(x, y + 1, z - 5, x + 1, y + h, z, B.AIR);
        v.fill(x, y + h, z, x + 1, y + h, z, b.floor, s);
        String st = "polished_andesite_stairs";
        for (int k = 0; k < 3; k++) { v.set(x, y + 1 + k, z - 1 - k, B.f(st, N)); if (k > 0) v.set(x, y + k, z - 1 - k, "smooth_stone"); }
        v.fill(x, y + 3, z - 4, x + 1, y + 3, z - 4, "smooth_stone");
        for (int k = 0; k < 2; k++) { v.set(x + 1, y + 4 + k, z - 3 + k, B.f(st, SO)); v.set(x + 1, y + 3 + k, z - 3 + k, "smooth_stone"); }
        v.set(x + 1, y + h, z - 1, b.floor.first());
    }

    /* ---------- digestores y depósitos ---------- */

    /** Tres digestores cilíndricos con cúpula, la pasarela que une sus cabezas y su torre de escaleras. Uno está roto y se entra en él. */
    static Vox digesters(long seed, Theme th) { Waterworks w = new Waterworks(seed, th, DIG_W, 26, DIG_D, G); w.digesters(); return w.done(.08); }

    private static double dome(int h) { return h <= 12 ? 11.3 : 11.3 * Math.sqrt(Math.max(0, 1 - Math.pow((h - 12) / 7., 2))); }

    private void digesters() {
        int[] at = {12, 40, 68}; int cz = 12, top = 18, broken = r.i(3); B.Mix skin = B.mix("light_gray_concrete*6,white_concrete*2,andesite"), roof = B.mix("green_concrete*4,green_terracotta*2,waxed_oxidized_copper");
        for (int k = 0; k < 3; k++) {
            int cx = at[k];
            for (int i = -12; i <= 12; i++) for (int j = -12; j <= 12; j++) for (int h = 0; h <= top; h++) {
                double l = Math.hypot(i, j), q = dome(h), up = h == top ? 0 : dome(h + 1); if (l > q) continue;
                boolean shell = l > q - 1.1 || l > up || h == 0;
                double an = (Math.toDegrees(Math.atan2(j, i)) + 360) % 30; boolean rib = Math.min(an, 30 - an) * Math.PI / 180 * l < .55;
                v.set(cx + i, G + h, cz + j, h == 0 ? B.s("smooth_stone") : !shell ? h < 4 && k != broken ? B.s("packed_mud") : B.AIR : h > 12 ? rib ? B.s("smooth_stone") : roof.at(s, cx + i, h, j) : h % 6 == 0 ? B.s("smooth_stone") : rib ? B.s("andesite") : skin.at(s, cx + i, h, j));
            }
            v.fill(cx - 3, G + top, cz - 3, cx + 3, G + top, cz + 3, Works.GRATE);
            v.fill(cx, G + top + 1, cz - 2, cx, G + top + 2, cz - 2, "create:fluid_tank|iron_block"); v.set(cx, G + top + 3, cz - 2, "lightning_rod"); v.set(cx + 2, G + top + 1, cz - 2, "create:andesite_casing|iron_block");
            v.fill(cx + (k == 1 ? 6 : -6), G + 1, cz + 11, cx + (k == 1 ? 6 : -6), G + 5, cz + 11, B.mix(PIPE), s);
        }
        for (int k = 0; k < 2; k++) Works.walkway(v, at[k] + 4, cz - 1, at[k + 1] - 4, cz + 1, G + top, Works.HULL);
        v.fill(49, G + top, cz + 2, 51, G + top, 26, Works.GRATE); v.fill(49, G + 1, 26, 49, G + top - 1, 26, Works.HULL);
        Works.tower(v, 52, 26, G, 6, 3, N, Works.GRATE, Works.HULL);
        for (int x : new int[]{26, 54}) for (int z : new int[]{cz - 1, cz + 1}) v.fill(x, G + 1, z, x, G + top - 1, z, Works.HULL);
        Works.edge(v, at[0] - 3, cz - 3, at[2] + 3, 27, G + top + 1);
        for (int k = 0; k < 3; k++) for (int h : new int[]{1, 4}) if (k > 0 || h > 1) Works.edge(v, 51, 18, 57, 27, G + 6 * k + h);
        int cx = at[broken]; // boquete del roto
        for (int i = 8; i < 13; i++) for (int h = 1; h < 8; h++) for (int j = -4; j <= 4; j++) if (Math.hypot(j, h - 2) < 3.4 + Rand.at(s, j, h) * .9) v.set(cx + j, G + h, cz - i, B.AIR);
        for (int i = -8; i <= 8; i++) for (int j = -8; j <= 8; j++) if (Math.hypot(i, j) < 8.4 && Rand.at(s, i, j) < .4) v.set(cx + i, G + 1, cz + j, Rand.at(s, j, i) < .7 ? "brown_carpet" : "mud");
        for (int h = 3; h < 13; h += 3) v.set(cx, G + h, cz, "create:shaft[axis=y]|iron_bars"); v.fill(cx, G + 1, cz, cx, G + top - 1, cz, "polished_deepslate_wall"); // eje del agitador
        v.fill(cx - 3, G + 3, cz, cx + 3, G + 3, cz, "iron_bars");
        m.loot(cx - 5, G + 1, cz + 4, "waterworks"); m.loot(cx + 5, G + 1, cz + 4, "sewer"); m.spawner(cx, G + 1, cz + 5, Mobs.Kind.SEWER);
        for (int k = 0; k < 3; k++) m.loot(at[k] - 2, G + top + 1, cz + 2, "waterworks");
    }

    static Vox gasholder(long seed, Theme th) { Waterworks w = new Waterworks(seed, th, GAS, 15, GAS, G); w.gasholder(6, 6); return w.done(.05); }

    /** Gasómetro esférico sobre patas. */
    private void gasholder(int cx, int cz) {
        int cy = G + 8, q = 5; B.Mix skin = B.mix("white_concrete*5,light_gray_concrete*2,waxed_exposed_copper");
        v.fill(cx - 5, G, cz - 5, cx + 5, G, cz + 5, "smooth_stone");
        for (int i = -q; i <= q; i++) for (int j = -q; j <= q; j++) for (int h = -q; h <= q; h++) { double l = Math.sqrt(i * i + j * j + h * h); if (l < q + .4) v.set(cx + i, cy + h, cz + j, l < q - .7 ? B.AIR : h == 0 ? B.s("yellow_concrete") : skin.at(s, i, h, j)); }
        for (int i : new int[]{-3, 3}) for (int j : new int[]{-3, 3}) v.fill(cx + i, G + 1, cz + j, cx + i, cy - 2, cz + j, Works.HULL);
        v.fill(cx, G + 1, cz, cx, cy - q - 1, cz, "create:fluid_pipe[up=true,down=true]|iron_bars");
        for (int y = G + 1; y <= cy; y++) v.set(cx + q + 1, y, cz, B.f("ladder", E)); v.fill(cx + q, G + 1, cz, cx + q, cy, cz, Works.HULL);
        m.loot(cx - 1, G + 1, cz + 3, "industrial");
    }

    /** Depósito elevado: un fuste con escalera de caracol y arriba la cuba, medio vacía, con su balcón. */
    static Vox tower(long seed, Theme th) { Waterworks w = new Waterworks(seed, th, TOW, 45, TOW, G); w.tower(); return w.done(.05); }

    private void tower() {
        int c = TOW / 2, sides = 12, top = G + sides * 3, tank = G + 24; B.Mix skin = B.mix("white_concrete*9,light_gray_concrete*2,smooth_quartz");
        for (int i = -11; i <= 11; i++) for (int j = -11; j <= 11; j++) {
            double l = Math.hypot(i, j); boolean in = Math.max(Math.abs(i), Math.abs(j)) <= 3; int x = c + i, z = c + j;
            if (l < 7.4) v.set(x, G, z, "smooth_stone");
            for (int y = G; y <= top; y++) {
                double q = y < tank - 5 ? 5.7 : y < tank ? 5.7 + (y - tank + 6) * .9 : 10.6; if (l > q) continue;
                if (in) { v.set(x, y, z, y == G || y == top ? B.s("smooth_stone") : B.AIR); continue; }
                boolean shell = y <= tank || y == top || l > 9.5 || l <= 5.3;
                v.set(x, y, z, !shell ? B.AIR : y >= tank + 4 && y < tank + 7 && l > 9.5 ? B.s("blue_concrete") : skin.at(s, x, y, z));
                if (!shell && y == tank + 1 && l > 7) v.set(x, y, z, "water");
                if (!shell && y == tank + 1 && l <= 7) v.set(x, y, z, "smooth_stone");
            }
        }
        v.fill(c - 3, top, c - 1, c - 2, top, c + 3, B.AIR);
        Yard.spiral(v, c - 3, G, c - 3, sides, "polished_andesite_stairs", "light_gray_concrete");
        v.fill(c - 7, G + 1, c - 3, c - 4, G + 3, c - 2, B.AIR); // entrada
        for (int x = 4; x < 7; x++) { v.fill(c - x, tank + 1, c - 3, c - x, tank + 4, c - 2, B.AIR); v.set(c - x, tank, c - 3, "smooth_stone"); v.set(c - x, tank, c - 2, "smooth_stone"); } // a la cuba, en el rellano 8
        for (int z = -3; z < -1; z++) { v.set(c - 5, tank + 1, c + z, B.f("polished_andesite_stairs", WE)); v.set(c - 6, tank + 1, c + z, "smooth_stone"); }
        for (int k = 1; k < sides; k++) { Direction d = new Direction[]{N, E, SO, WE}[k % 4]; if (k * 3 + 3 < 22) for (int q = 4; q < 7; q++) if (!v.empty(c + d.getStepX() * q, G + k * 3 + 3, c + d.getStepZ() * q)) v.set(c + d.getStepX() * q, G + k * 3 + 3, c + d.getStepZ() * q, q == 5 ? "light_gray_stained_glass" : "air"); }
        for (int z = 0; z <= 3; z++) v.set(c - 1, top + 1, c + z, B.set(B.s(Works.RAIL), "west", "true"));
        Works.edge(v, 0, 0, TOW - 1, TOW - 1, top + 1);
        v.fill(c, top + 1, c, c, top + 4, c, Works.HULL); v.set(c, top + 5, c, "lightning_rod"); v.set(c + 1, top + 1, c, "create:andesite_casing|iron_block");
        m.loot(c + 5, top + 1, c + 4, "waterworks"); m.loot(c - 4, top + 1, c - 6, "survivor"); m.loot(c + 6, tank + 2, c + 2, "waterworks"); m.spawner(c, tank + 2, c + 6, Mobs.Kind.SEWER);
    }

    /** Reactivos: tres silos sobre patas y la caseta de dosificación. */
    static Vox silos(long seed, Theme th) { Waterworks w = new Waterworks(seed, th, SILO_W, 16, SILO_D, G); w.silos(); return w.done(.08); }

    private void silos() {
        v.fill(0, G, 0, SILO_W - 1, G, SILO_D - 1, B.mix(FLOOR), s); int y = G + 1; String[] band = {"yellow_concrete", "orange_concrete", "light_blue_concrete"};
        for (int k = 0; k < 3; k++) {
            int cx = 5, cz = 3 + k * 8;
            for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) for (int h = 2; h < 12; h++) { double l = Math.hypot(i, j), q = h < 4 ? h - .6 : h == 11 ? 2.3 : 3.3; if (l <= q) v.set(cx + i, y + h, cz + j, h > 3 && h < 11 && l < 2.3 ? B.AIR : h == 8 ? B.s(band[k]) : B.mix("white_concrete*6,light_gray_concrete").at(s, i, h, cz + j)); }
            for (int i : new int[]{-2, 2}) for (int j : new int[]{-2, 2}) v.fill(cx + i, y, cz + j, cx + i, y + 3, cz + j, Works.HULL);
            v.set(cx, y + 1, cz, "create:fluid_pipe[up=true,down=true]|iron_bars"); v.set(cx, y, cz, "hopper[enabled=false]"); v.fill(cx + 1, y, cz, 11, y, cz, "create:fluid_pipe[east=true,west=true]|waxed_copper_block");
        }
        v.fill(12, y, 2, 12, y, 21, B.mix(PIPE), s); m.loot(9, y, 8, "industrial"); m.loot(9, y, 15, "waterworks");
    }

    /** Era de secado de fangos. */
    static Vox bed(long seed, Theme th) {
        Waterworks w = new Waterworks(seed, th, BED_W, 4, BED_D, G); Vox v = w.v; long s = w.s;
        v.walls(0, G, 0, BED_W - 1, G + 1, BED_D - 1, B.mix("smooth_stone*4,andesite"), s); B.Mix f = B.mix(w.r.chance(.5) ? SLUDGE : "packed_mud*3,soul_soil*2,coarse_dirt,podzol");
        for (int x = 1; x < BED_W - 1; x++) for (int z = 1; z < BED_D - 1; z++) { v.set(x, G, z, f.at(s, x, 0, z)); if (Noise.n2(s, x * .4, z * .4) > .68) v.set(x, G + 1, z, "packed_mud"); else if (Rand.at(s ^ 3, x, z) < .07) v.set(x, G + 1, z, "dead_bush"); }
        v.fill(5, G + 1, 0, 8, G + 1, 0, B.AIR); v.fill(5, G, 0, 8, G, 0, "smooth_stone");
        return v;
    }

    static Vox tree(long seed, Theme th) { Vox v = new Vox(11, 20, 11, 1); Homes.tree(v, new Rand(seed), 5, 2, 5, th); Finish.connect(v); return v; }

    /** Garita de la entrada, con su barrera hacia el oeste. */
    static Vox gate(long seed, Theme th) {
        Waterworks w = new Waterworks(seed, th, 12, 6, 7, 1); Vox v = w.v; int x = 7, y = 2;
        v.fill(x, 1, 1, x + 4, 1, 5, "smooth_stone"); v.walls(x, y, 1, x + 4, y + 3, 5, B.mix("white_concrete*4,light_gray_concrete"), w.s); v.fill(x + 1, y, 2, x + 3, y + 2, 4, B.AIR); v.fill(x, y + 3, 1, x + 4, y + 3, 5, "blue_concrete");
        v.fill(x, y + 1, 2, x, y + 2, 4, "glass_pane"); v.door(x + 2, y, 5, "spruce_door", SO, true, false); w.m.loot(x + 3, y, 2, "waterworks");
        v.set(x - 1, y, 1, "yellow_concrete"); for (int q = 0; q < x - 1; q++) v.set(q, y + 1, 1, q % 2 == 0 ? "red_concrete" : "white_concrete");
        w.a.sign(x + 2, y + 2, 0, N, "blue", true, "ESTACION", "DEPURADORA"); Finish.connect(v);
        return v;
    }

    /* ---------- galerías ---------- */

    /** Boca de galería: baja ocho bloques desde el sur (z = 12) hasta el norte (z = 0). hut = con su caseta; si no, un hueco con barandilla en el suelo de una nave. */
    static Vox access(long seed, Theme th, boolean hut) {
        Waterworks w = new Waterworks(seed, th, ACC_W, 7, ACC_D, DEEP); Vox v = w.v; B.Mix wall = B.mix(WALL);
        for (int z = 0; z < ACC_D; z++) for (int x = 0; x < ACC_W; x++) {
            int step = z < 3 ? -8 : Math.min(0, z - 10); boolean side = x == 0 || x == 4; // altura que se pisa
            for (int h = -9; h <= 0; h++) {
                if (h == 0 && z < 5 && !hut) continue;
                v.set(x, DEEP + h, z, side || h < step || h > step + 4 ? wall.at(w.s, x, h, z) : h > step ? B.AIR : z >= 3 && z < 11 ? B.f("polished_andesite_stairs", SO) : B.s("smooth_stone"));
            }
            if (hut && z > 4) for (int h = 1; h < 5; h++) v.set(x, DEEP + h, z, h == 4 ? B.s("smooth_stone") : side || z == 5 ? wall.at(w.s, x, h, z) : z == 12 && (x != 2 || h > 2) ? wall.at(w.s, x, h, z) : B.AIR);
        }
        if (hut) { v.door(2, DEEP + 1, 12, "iron_door|spruce_door", SO, true, false); v.set(2, DEEP + 3, 8, B.AIR); w.a.sign(3, DEEP + 3, 13 - 1, SO, "yellow", true, "GALERIA"); }
        else for (int z = 5; z < 10; z++) { if (z > 5) { v.set(0, DEEP + 1, z, B.set(B.s(Works.RAIL), "east", "true")); v.set(4, DEEP + 1, z, B.set(B.s(Works.RAIL), "west", "true")); } if (z == 5) for (int x = 1; x < 4; x++) v.set(x, DEEP + 1, z, B.set(B.s(Works.RAIL), "south", "true")); }
        v.set(1, DEEP - 4, 1, "redstone_lamp"); Finish.connect(v);
        return v;
    }

    /** Cámara de válvulas en un cruce o en un extremo de las galerías. ways = lados abiertos, de "NESW". */
    static Vox vault(long seed, Theme th, String ways) {
        Waterworks w = new Waterworks(seed, th, VAULT, 1, VAULT, DEEP); Vox v = w.v; Rand r = w.r; int y = 2, e = VAULT - 1;
        v.fill(0, 0, 0, e, DEEP - 2, e, B.mix(WALL), w.s); v.fill(1, 1, 1, e - 1, 1, e - 1, B.mix(FLOOR), w.s); v.fill(1, y, 1, e - 1, y + 4, e - 1, B.AIR);
        for (char c : ways.toCharArray()) { int x0 = c == 'W' ? 0 : c == 'E' ? e : 4, x1 = c == 'W' ? 0 : c == 'E' ? e : 8, z0 = c == 'N' ? 0 : c == 'S' ? e : 4, z1 = c == 'N' ? 0 : c == 'S' ? e : 8; v.fill(x0, y, z0, x1, y + 3, z1, B.AIR); }
        for (int x : new int[]{2, 10}) for (int z : new int[]{2, 10}) { v.fill(x, y, z, x, y + 4, z, B.mix(PIPE), w.s); v.set(x, y + 1, z, "polished_deepslate"); }
        for (int x : new int[]{2, 10}) { v.fill(x, y + 4, 3, x, y + 4, 9, B.mix(PIPE), w.s); v.fill(3, y + 4, x, 9, y + 4, x, B.mix(PIPE), w.s); }
        if (r.chance(.7)) { v.fill(3, y, 1, 3, y + 1, 2, "create:andesite_casing|iron_block"); v.set(3, y + 2, 1, B.f("lever[face=floor]", SO)); }
        v.set(6, y + 4, 6, "redstone_lamp"); w.m.loot(1, y, 9, "waterworks"); w.m.loot(11, y, 3, "sewer"); w.m.spawner(9, y, 9, Mobs.Kind.SEWER);
        for (int k = 0; k < 10; k++) { int x = r.i(1, e - 1), z = r.i(1, e - 1); if (v.empty(x, y, z) && v.solid(x, y - 1, z)) v.set(x, y, z, r.pick("moss_carpet", "brown_carpet", "moss_carpet")); }
        Finish.connect(v);
        return v;
    }
}
