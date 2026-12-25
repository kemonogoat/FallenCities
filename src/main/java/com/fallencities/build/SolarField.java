package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Edificios de un campo de paneles solares: centro de control, subestación, casetas de inversores y baterías. La capa G es el suelo del recinto. */
public final class SolarField {
    public static final int CTRL_W = 26, CTRL_D = 16, SUB_W = 34, SUB_D = 24, INV_W = 9, INV_D = 5, YARD = 14, TRACK_W = 11, TRACK_D = 11;
    private static final int G = 1;
    private static final String WALL = "white_concrete*5,calcite,light_gray_concrete", FLOOR = "smooth_stone*4,polished_andesite";
    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST;

    private final Vox v;
    private final Rand r;
    private final long s;
    private final Rooms m;

    private SolarField(long seed, int w, int h, int d) { v = new Vox(w, G + h, d, G); r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); m.mess = .5; }

    /** Losa que hace de panel: "top" o "bottom". */
    public static String panel(String type) { return "createdeco:tiled_blue_brick_slab[type=" + type + "]|deepslate_tile_slab[type=" + type + "]"; }

    /** Pieza suelta, para mirarla sin mundo: la subestación, la salida de línea y los seguidores, según la semilla. */
    public static Vox make(long seed, Theme th) {
        int k = (int) Math.floorMod(seed, 10L);
        return k == 2 ? control(seed, th) : k == 3 ? yard(seed, th) : k > 3 ? tracker(seed, (k - 4) / 2 + (k > 5 ? 1 : 0), 1 + k % 2) : substation(seed, th);
    }

    private Vox finish(Theme th, double decay) {
        Finish.settle(v, r, .3);
        Finish.last(v, r, decay * FCConfig.RUIN.get(), th, true, .2, .2 * FCConfig.GREEN.get());
        return v;
    }

    /** Centro de control: vestíbulo, sala de pantallas, taller, almacén y comedor; el tejado, inclinado y con sus propios paneles. */
    public static Vox control(long seed, Theme th) { return new SolarField(seed, CTRL_W, 14, CTRL_D).control(th); }

    private Vox control(Theme th) {
        int x0 = 1, x1 = CTRL_W - 2, z0 = 2, z1 = CTRL_D - 2, y = G + 1;
        B.Mix wall = B.mix(WALL);
        v.fill(0, G, 0, CTRL_W - 1, G, CTRL_D - 1, B.mix(FLOOR), s);
        for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) {
            int up = G + 5 + (z - z0) / 3; boolean edge = x == x0 || x == x1 || z == z0 || z == z1;
            for (int q = y; q < up; q++) v.set(x, q, z, edge ? wall.at(s, x, q, z) : B.AIR);
            v.set(x, up, z, "gray_concrete");
            if (x > x0 + 1 && x < x1 - 1 && (x - x0) % 6 != 0 && z > z0 && z < z1) v.set(x, up + 1, z, panel("bottom"));
        }
        v.fill(x0 + 1, y, 7, x1 - 1, G + 5, 7, "white_concrete"); v.fill(x0 + 1, y, 10, x1 - 1, G + 6, 10, "white_concrete");
        for (int x : new int[]{9, 17}) { v.fill(x, y, z0 + 1, x, G + 5, 6, "white_concrete"); v.fill(x, y, 11, x, G + 7, z1 - 1, "white_concrete"); }
        String[] kind = {"office", "lobby", "server", "storage", "workshop", "kitchen"};
        for (int k = 0; k < 6; k++) {
            int i = k % 3, a = i == 0 ? x0 + 1 : i == 1 ? 10 : 18, b = i == 0 ? 8 : i == 1 ? 16 : x1 - 1, x = (a + b) / 2, z = k > 2 ? 10 : 7; boolean back = k > 2;
            for (int q = a + 1; q < b; q++) v.fill(q, y + 1, back ? z1 : z0, q, y + 2, back ? z1 : z0, "light_blue_stained_glass");
            v.door(x, y, z, "spruce_door", back ? N : SO, r.chance(.7), false); m.keepOpen(x, z);
            if (k == 1) { v.fill(12, y, z0, 14, y + 2, z0, B.AIR); for (int q = 12; q < 15; q++) m.keepOpen(q, z0); }
            m.furnish(kind[k], a, back ? 11 : z0 + 1, b, back ? z1 - 1 : 6, y, 4);
            for (int q = 1; q < 3; q++) v.fill(x, y, z + (back ? q : -q), x, y + 1, z + (back ? q : -q), B.AIR);
        }
        v.fill(13, y, z0 + 1, 13, y + 1, 6, B.AIR); v.fill(x0, y, 8, x0, y + 2, 9, B.AIR);
        m.loot(x1 - 1, y, 8, "solar"); m.loot(x0 + 2, y, z1 - 1, "solar"); m.spawner(x1 - 3, y, 9, Mobs.Kind.WALKERS);
        return finish(th, .15);
    }

    /** Subestación: dos transformadores con sus aisladores, pórticos de salida e interruptores, sobre grava. */
    public static Vox substation(long seed, Theme th) { return new SolarField(seed, SUB_W, 18, SUB_D).substation(th); }

    private Vox substation(Theme th) {
        v.fill(0, G, 0, SUB_W - 1, G, SUB_D - 1, B.mix("gravel*5,andesite,light_gray_concrete_powder"), s);
        for (int x = 0; x < SUB_W; x++) for (int z = 0; z < SUB_D; z++) if ((x == 0 || z == 0 || x == SUB_W - 1 || z == SUB_D - 1) && !(z == 0 && x > 14 && x < 19) && r.chance(.93)) v.fill(x, G + 1, z, x, G + 3, z, LaunchControl.FENCE);
        for (int k = 0; k < 2; k++) { // transformadores
            int x = 5 + k * 15; boolean burnt = r.chance(.4);
            v.fill(x - 1, G, 5, x + 8, G, 12, "smooth_stone");
            v.fill(x + 1, G + 1, 7, x + 6, G + 5, 10, B.mix(burnt ? "cobbled_deepslate*2,black_concrete*2,gray_concrete" : "light_gray_concrete*4,andesite"), s);
            for (int a = 1; a <= 6; a++) if (a % 2 == 1) for (int z : new int[]{6, 11}) v.fill(x + a, G + 2, z, x + a, G + 5, z, burnt ? "polished_blackstone" : "gray_concrete");
            v.fill(x + 1, G + 6, 8, x + 3, G + 6, 9, Works.STEEL); // depósito de aceite
            for (int a = 4; a <= 6; a++) for (int z : new int[]{7, 10}) if (!burnt || r.chance(.4)) { v.set(x + a, G + 6, z, "brown_terracotta"); v.set(x + a, G + 7, z, "terracotta"); v.set(x + a, G + 8, z, "lightning_rod"); a++; }
            if (burnt) Works.scorch(v, s ^ k, x + 3, G + 1, 8, 5);
            v.fill(x + 7, G + 1, 8, x + 7, G + 2, 9, "create:andesite_casing|iron_block");
        }
        for (int x : new int[]{4, 16, 28}) { v.fill(x, G + 1, 18, x, G + 12, 18, Works.STEEL); v.set(x, G, 18, "smooth_stone"); } // pórtico
        v.fill(3, G + 12, 18, 29, G + 12, 18, Works.STEEL); v.fill(3, G + 10, 18, 29, G + 10, 18, "iron_bars");
        for (int x = 7; x <= 26; x += 3) if (x != 16) { v.set(x, G + 9, 18, "chain"); v.set(x, G + 8, 18, "terracotta"); }
        for (int x = 7; x <= 25; x += 6) { v.fill(x, G, 15, x, G + 1, 15, "smooth_stone"); v.fill(x, G + 2, 15, x, G + 3, 15, "brown_terracotta"); v.set(x, G + 4, 15, "lightning_rod"); }
        m.loot(14, G + 1, 13, "solar"); m.loot(31, G + 1, 3, "industrial"); m.spawner(17, G + 1, 14, Mobs.Kind.WALKERS);
        return finish(th, .08);
    }

    /** Caseta de un inversor o, con battery, contenedor de baterías. */
    public static Vox cabin(long seed, boolean battery) { return new SolarField(seed, INV_W, 6, INV_D).cabin(battery); }

    private Vox cabin(boolean battery) {
        v.fill(0, G, 0, INV_W - 1, G, INV_D - 1, "smooth_stone");
        v.fill(0, G + 1, 0, INV_W - 1, G + 3, INV_D - 1, B.mix(battery ? "white_concrete*5,light_gray_concrete" : "light_gray_concrete*5,andesite"), s);
        v.fill(1, G + 1, 1, INV_W - 2, G + 3, INV_D - 2, B.AIR);
        v.fill(0, G + 4, 0, INV_W - 1, G + 4, INV_D - 1, battery ? "light_gray_concrete" : "smooth_stone_slab");
        for (int x = 1; x < INV_W - 1; x++) {
            if (x != 4) v.set(x, G + 1, 3, battery ? "create:brass_casing|iron_block" : "create:andesite_casing|iron_block");
            if (x % 2 == 0 && x != 4) v.set(x, G + 2, 3, battery ? "redstone_block" : "observer");
            if (x % 3 == 0) v.set(x, G + 2, INV_D - 1, B.f("create:encased_fan|iron_block", SO));
        }
        v.fill(4, G + 1, 0, 4, G + 2, 0, B.AIR); v.door(4, G + 1, 0, "createdeco:industrial_iron_door|spruce_door", N, r.chance(.6), false);
        v.set(1, G + 3, 0, "yellow_concrete"); v.set(2, G + 3, 0, "yellow_concrete");
        if (r.chance(.75)) m.loot(1, G + 1, 1, "solar");
        if (r.chance(.25)) m.spawner(7, G + 1, 1, Mobs.Kind.WALKERS);
        Finish.weather(v, r, .3); Finish.connect(v);
        return v;
    }

    /** Salida de la línea: un transformador bajo su pórtico, dentro de una valla baja con paso por delante. */
    public static Vox yard(long seed, Theme th) { return new SolarField(seed, YARD, 14, YARD).yard(th); }

    private Vox yard(Theme th) {
        int e = YARD - 1;
        v.fill(0, G, 0, e, G, e, B.mix("gravel*5,andesite,light_gray_concrete_powder"), s);
        for (int x = 0; x <= e; x++) for (int z = 0; z <= e; z++) if ((x == 0 || z == 0 || x == e || z == e) && !(z == 0 && x > 4 && x < 9) && r.chance(.92)) v.fill(x, G + 1, z, x, G + 2, z, LaunchControl.FENCE);
        v.fill(3, G, 3, 10, G, 8, "smooth_stone"); v.fill(4, G + 1, 4, 9, G + 4, 7, B.mix("light_gray_concrete*5,andesite"), s);
        for (int x = 4; x < 10; x += 2) for (int z : new int[]{3, 8}) v.fill(x, G + 2, z, x, G + 4, z, "gray_concrete");
        for (int x = 4; x < 10; x += 2) { v.set(x, G + 5, 6, "brown_terracotta"); v.set(x, G + 6, 6, "terracotta"); v.set(x, G + 7, 6, "lightning_rod"); }
        for (int x : new int[]{2, 11}) v.fill(x, G, 11, x, G + 11, 11, Works.STEEL);
        v.fill(1, G + 11, 11, 12, G + 11, 11, Works.STEEL); v.fill(3, G + 9, 11, 10, G + 9, 11, "iron_bars");
        for (int x = 4; x < 11; x += 2) { v.set(x, G + 8, 11, "chain"); v.set(x, G + 7, 11, "terracotta"); }
        m.loot(11, G + 1, 2, "solar");
        return finish(th, .03);
    }

    private static final String CELL = "createdeco:tiled_blue_brick_stairs|deepslate_tile_stairs";

    /**
     * Seguidor de dos ejes: un panel grande sobre un pilar, con su motor y su viga. state: 0 en marcha, 1 atascado (otra posición), 2 con placas rotas, 3 vencido en el suelo.
     * tilt = 1, a media altura; 2, a 45 grados.
     */
    public static Vox tracker(long seed, int state, int tilt) { return new SolarField(seed, TRACK_W, 13, TRACK_D).tracker(state, tilt); }

    private Vox tracker(int state, int tilt) {
        int c = TRACK_W / 2, hub = state == 3 ? 2 : 5;
        v.fill(c - 1, G, c - 1, c + 1, G, c + 1, "smooth_stone");
        for (int y = 1; y < hub; y++) v.set(c, G + y, c, "light_gray_concrete");
        v.set(c, G + hub, c, "create:andesite_casing|iron_block");
        if (state != 3) v.fill(1, G + hub, c + 1, TRACK_W - 2, G + hub, c + 1, "polished_deepslate"); // viga
        for (int k = -4; k <= 4; k++) for (int x = 0; x < TRACK_W; x++) {
            double bad = Rand.at(s, x / 3, (k + 4) / 2);
            if (x == c && k != 0 || bad < (state == 2 ? .4 : state == 3 ? .3 : .04)) continue; // ranura central del brazo
            int z = c + k, up;
            if (state == 3) up = Math.max(1, 1 + (k + 4) / 3);
            else if (tilt == 2) up = hub + 1 + k; else up = hub + 1 + Math.floorDiv(k, 2);
            if (up < 1 || !v.empty(x, G + up, z)) continue;
            v.set(x, G + up, z, state != 3 && tilt == 2 ? B.f(CELL, SO) : B.s(panel(state == 3 || Math.floorMod(k, 2) == 0 ? "bottom" : "top")));
            if (state != 3 && (x == 2 || x == TRACK_W - 3) && v.empty(x, G + up - 1, z) && Math.abs(k) < 4) v.set(x, G + up - 1, z, "polished_deepslate_slab[type=top]"); // costillas
        }
        for (int k = 0; k < (state > 1 ? 9 : 2); k++) Finish.drop(v, r.i(TRACK_W), G + 2, r.i(TRACK_D), B.s(r.chance(.6) ? panel("bottom") : "light_gray_carpet"));
        Finish.settle(v, r, 0); Finish.connect(v);
        return v;
    }
}
