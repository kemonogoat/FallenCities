package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Lo que hay en el puerto además de los barcos y las naves: grúas, contenedores, faro, torre de control, depósitos y pasarelas. */
public final class Port {
    /** Grúa: ancho, alto y fondo. El brazo sale hacia el norte (z = 0); las patas están en z 30 y 44. */
    public static final int CW = 15, CH = 58, CD = 47;
    /** Patio de contenedores. */
    public static final int YW = 97, YD = 36;
    public static final int LIGHT = 15, TOWER = 15, TANK = 19;
    /** Tanque de petróleo de la terminal y brazo de descarga (la pluma sale hacia el norte, sobre el barco). */
    public static final int OT = 27, AW = 3, AD = 12;
    /** Grúa de pantalán: la pluma sale hacia el norte. */
    public static final int JW = 5, JD = 14;
    private static final String LADDER = "createdeco:industrial_iron_ladder|ladder", GLASS = "light_blue_stained_glass_pane", FLOOR = "createdeco:industrial_iron_sheet_metal|smooth_stone";

    private Port() {}

    private static Vox done(Vox v, Rand r, double decay, double green, Theme th) {
        Finish.weather(v, r, decay);
        Finish.overgrow(v, r, green * FCConfig.GREEN.get(), th);
        Finish.connect(v);
        return v;
    }

    private static Vox gantry(Rand r, boolean load) {
        Vox v = new Vox(CW, CH, CD, 0);
        Rooms m = new Rooms(v, r);
        long s = r.next();
        String c = r.pick("blue", "red", "orange");
        B.Mix p = B.mix(c + "_concrete*7," + c + "_terracotta*2,brown_terracotta,waxed_exposed_cut_copper");
        for (int x : new int[]{1, 12}) {
            for (int z : new int[]{30, 44}) { v.fill(x, 1, z, x + 1, 36, z + 1, p, s); v.fill(x, 1, z - 1, x + 1, 1, z + 2, "polished_blackstone"); }
            v.fill(x, 12, 32, x + 1, 13, 43, p, s);
            Works.line(v, x, 14, 32, x, 35, 43, p, s);
            v.fill(x, 38, 44, x, 52, 44, p, s); Works.line(v, x, 37, 30, x, 52, 42, p, s); // caballete
        }
        for (int z : new int[]{30, 44}) v.fill(3, 12, z, 11, 13, z, p, s);
        v.fill(1, 52, 42, 13, 53, 44, p, s);
        // plataforma y brazo con pasarela
        v.fill(1, 37, 29, 13, 37, 46, Works.STEEL);
        for (int z = 0; z < 47; z++) { v.set(4, 36, z, p.at(s, 4, 36, z)); v.set(10, 36, z, p.at(s, 10, 36, z)); if (z < 29) { v.set(4, 37, z, p.at(s, 4, 37, z)); v.set(10, 37, z, p.at(s, 10, 37, z)); v.fill(6, 36, z, 8, 36, z, Works.GRATE); if (z % 4 == 0) v.fill(5, 36, z, 9, 36, z, p, s); } }
        for (int z = 0; z < 29; z++) { v.set(5, 37, z, Works.RAIL.replace("|", "[west=true]|")); v.set(9, 37, z, Works.RAIL.replace("|", "[east=true]|")); }
        v.fill(6, 37, 28, 8, 37, 28, "polished_deepslate_stairs[facing=south]");
        for (int x : new int[]{4, 10}) { Works.line(v, x, 52, 42, x, 38, 4, B.mix("polished_deepslate_wall,chain"), s); Works.line(v, x, 52, 42, x, 38, 18, B.mix("polished_deepslate_wall,chain"), s); }
        // sala de máquinas
        v.walls(3, 38, 36, 11, 41, 45, B.mix("light_gray_concrete*4,white_terracotta"), s); v.fill(3, 42, 36, 11, 42, 45, "gray_concrete");
        v.fill(7, 38, 36, 8, 39, 36, B.AIR);
        v.fill(5, 38, 41, 5, 40, 43, "create:industrial_iron_block|iron_block"); v.set(6, 39, 42, "create:flywheel[axis=x]|iron_bars");
        m.loot(10, 38, 44, "industrial"); m.loot(10, 38, 43, "harbor"); m.loot(4, 38, 37, "tools");
        for (int z = 38; z < 44; z += 3) { v.set(3, 40, z, GLASS); v.set(11, 40, z, GLASS); }
        // escala por dentro de la pata y cabina bajo el brazo
        for (int y = 1; y <= 37; y++) v.set(3, y, 31, B.f(LADDER, Direction.EAST));
        v.fill(3, 12, 30, 3, 13, 30, p, s);
        for (int x = 5; x <= 9; x++) for (int z = 20; z <= 25; z++) for (int y = 32; y <= 35; y++) { boolean e = x == 5 || x == 9 || z == 20 || z == 25; v.set(x, y, z, y == 32 ? B.s(z < 23 && !e ? "light_blue_stained_glass" : Works.STEEL) : e ? B.s(z < 24 ? GLASS : "white_concrete") : B.AIR); }
        for (int y = 33; y <= 36; y++) v.set(7, y, 24, B.f(LADDER, Direction.NORTH));
        v.fill(7, 33, 25, 7, 36, 25, "white_concrete");
        v.set(7, 33, 21, "create:controls[facing=north]|lectern"); m.loot(6, 33, 24, "lookout");
        if (load) { for (int x : new int[]{5, 9}) for (int z : new int[]{8, 11}) v.fill(x, 29, z, x, 35, z, "chain"); v.fill(4, 28, 7, 10, 28, 12, "yellow_concrete"); Works.container(v, m, 1, 24, 8, 12, true, r.pick(Works.PAINT), false, "harbor"); }
        Works.rails(v, 1, 29, 13, 46, 38, Works.RAIL);
        v.fill(6, 38, 29, 8, 38, 29, B.AIR);
        return v;
    }

    public static Vox crane(long seed, Theme th, boolean load) { Rand r = new Rand(seed); return done(gantry(r, load), r, .7, .15, th); }

    /** Grúa volcada de lado: lo que era alto queda a lo largo de x. */
    public static Vox fallen(long seed, Theme th) {
        Rand r = new Rand(seed);
        Vox a = gantry(r, false), v = new Vox(CH, CW + 2, CD, 1);
        long s = r.next();
        for (int x = 0; x < CW; x++) for (int y = 1; y < CH; y++) for (int z = 0; z < CD; z++) {
            if (a.empty(x, y, z) || a.tagAt(x, y, z) != null || !a.solid(x, y, z)) continue;
            double tear = Noise.n3(s, y * .16, x * .16, z * .16);
            if (tear > .72 || x > 9 && tear > .55) continue;
            int sag = z < 14 ? (14 - z) / 5 : 0; // la punta del brazo se dobla hacia abajo
            if (x + 1 - sag >= 0) v.set(y, x + 1 - sag, z, a.get(x, y, z));
        }
        return done(v, r, 1, .5, th);
    }

    /** Pila de contenedores de un pantalán: 4 de ancho y 12 de largo (z). */
    public static Vox boxes(long seed, Theme th) {
        Rand r = new Rand(seed);
        Vox v = new Vox(4, 9, 12, 0);
        Rooms m = new Rooms(v, r);
        Works.container(v, m, 0, 1, 0, 12, false, r.pick(Works.PAINT), r.chance(.4), "harbor");
        if (r.chance(.6)) Works.container(v, m, 0, 5, 0, 12, false, r.pick(Works.PAINT), false, "storage");
        return done(v, r, .7, .25, th);
    }

    /** Grúa pequeña de Create: mástil de vigas, pluma, polea con su gancho y la rueda que la mueve. */
    public static Vox jib(long seed, Theme th) {
        Rand r = new Rand(seed);
        Vox v = new Vox(JW, 16, JD, 0);
        v.fill(1, 1, 10, 3, 1, 12, "create:andesite_casing|polished_andesite");
        v.fill(2, 2, 11, 2, 11, 11, "create:metal_girder|iron_bars");
        v.set(2, 12, 11, "create:gearbox[axis=x]|create:andesite_casing|polished_andesite");
        v.fill(2, 12, 2, 2, 12, 10, "create:metal_girder|iron_bars"); v.fill(2, 12, 12, 2, 12, 13, "create:industrial_iron_block|iron_block");
        v.set(1, 12, 11, "create:large_cogwheel[axis=x]|iron_bars"); v.set(3, 12, 11, "create:cogwheel[axis=x]|iron_bars");
        Works.line(v, 2, 15, 11, 2, 13, 3, B.mix("chain"), 0); v.fill(2, 13, 11, 2, 15, 11, "create:metal_girder|iron_bars");
        v.set(2, 11, 2, "create:rope_pulley[axis=x]|composter");
        v.fill(2, 6, 2, 2, 10, 2, "chain"); v.set(2, 5, 2, "create:cardboard_block|composter");
        v.set(1, 2, 11, "create:hand_crank[facing=west]|lever[face=wall,facing=west]");
        new Rooms(v, r).loot(2, 2, 10, "harbor");
        return done(v, r, .5, .1, th);
    }

    public static Vox yard(long seed, Theme th) {
        Rand r = new Rand(seed);
        Vox v = new Vox(YW, 20, YD, 0);
        Rooms m = new Rooms(v, r);
        String[] t = {"harbor", "harbor", "harbor", "industrial", "storage", "food", "tools"};
        for (int z = 0; z < 3; z++) { Works.stack(v, m, 2, 1, z * 14, 4, 2, 12, true, 4, .85, t); Works.stack(v, m, 58, 1, z * 14, 3, 2, 12, true, 4, .8, t); }
        for (int k = 0; k < 3; k++) m.spawner(54 + k, 1, 3 + k * 14, Mobs.Kind.WALKERS);
        Finish.blast(v, r, 72, 4, 17, 6);
        for (int k = 0; k < 24; k++) { int x = r.i(YW), z = r.i(YD); if (v.empty(x, 1, z) && v.empty(x, 2, z)) v.set(x, 1, z, r.pick("create:cardboard_block|composter", "spruce_slab", "cobblestone_slab", "spruce_planks")); }
        return done(v, r, .7, .35, th);
    }

    /** Torre con escalera ancha por dentro. Redonda y a rayas: faro; cuadrada: control del puerto. */
    private static Vox tower(long seed, Theme th, boolean light, int levels) {
        Rand r = new Rand(seed);
        int c = 7, top = levels * 4;
        Vox v = new Vox(15, top + 14, 15, 0);
        Rooms m = new Rooms(v, r);
        long s = r.next();
        B.Mix white = B.mix("white_concrete*6,calcite,light_gray_concrete"), red = B.mix("red_concrete*5,red_terracotta*2"), gray = B.mix("light_gray_concrete*6,light_gray_concrete_powder,andesite"), band = B.mix("cyan_terracotta*5,gray_concrete");
        for (int y = 0; y <= top; y++) for (int x = 1; x < 14; x++) for (int z = 1; z < 14; z++) {
            double d = light ? Math.hypot(x - c, z - c) : Math.max(Math.abs(x - c), Math.abs(z - c));
            if (d > (light ? 6.3 : 6)) continue;
            boolean wall = d > (light ? 5.2 : 5);
            v.set(x, y, z, wall ? (light && y / 6 % 2 == 1 ? red : light ? white : y % 4 == 0 ? band : gray).at(s, x, y, z) : y % 4 == 0 && (y < 1 || !light || y == top) ? B.s("smooth_stone") : B.AIR);
        }
        // la torre de control tiene cuartos a los lados de la escalera; el faro es hueco
        Works.flights(v, c - 2, c - 4, 0, levels, 4, false, "polished_andesite_stairs", FLOOR);
        for (int k = 0; k < levels; k++) {
            int y = k * 4;
            for (int q = -3; q <= 3; q += light ? 3 : 1) for (int h = 2; h <= 3; h++) { if (light ? k % 2 == 0 : Math.abs(q) != 2) { pane(v, r, c + 6, y + h, c + q); pane(v, r, c - 6, y + h, c + q); } }
            if (!light) { m.loot(2, y + 1, 2 + r.i(3), k == levels - 1 ? "guns" : r.pick("office", "harbor", "electronics")); v.set(2, y + 1, 11, r.pick("bookshelf", "composter", "cobweb")); v.set(12, y + 1, 3 + r.i(8), r.pick("bookshelf", "polished_deepslate_stairs[facing=west]", "cobweb")); if (k > 0 && k % 2 == 0) m.spawner(12, y + 1, 12, Mobs.Kind.WALKERS); }
        }
        v.fill(c - 1, 1, 1, c, 2, 1, B.AIR); // puerta
        // arriba: galería y cuarto acristalado
        for (int x = 0; x < 15; x++) for (int z = 0; z < 15; z++) {
            double d = light ? Math.hypot(x - c, z - c) : Math.max(Math.abs(x - c), Math.abs(z - c));
            if (d <= 7.3 && d > (light ? 5.2 : 5)) v.set(x, top, z, "smooth_stone");
            if (d > (light ? 5.4 : 6)) continue;
            boolean wall = d > (light ? 4.4 : 5);
            for (int h = 1; h <= 4; h++) v.set(x, top + h, z, !wall ? B.AIR : h == 1 && !light ? gray.at(s, x, h, z) : h == 4 ? B.s("gray_concrete") : r.chance(.25) ? B.AIR : B.s(GLASS));
            v.set(x, top + 5, z, light ? "red_concrete" : "gray_concrete");
            if (light && d < 3.4) v.set(x, top + 6, z, "red_concrete");
            if (light && d < 1.5) v.set(x, top + 7, z, "red_concrete");
        }
        v.fill(c, top + 1, light ? 2 : 1, c, top + 2, light ? 3 : 1, B.AIR);
        // hueco de la escalera a la vista
        int end = levels % 2 == 0 ? 0 : 1;
        for (int x = c - 2; x <= c + 1; x++) for (int z = c - 2; z <= c + 1; z++) if (v.empty(x, top + 1, z) && v.empty(x, top, z) && (x == c - 2 && end == 0)) v.set(x, top + 1, z, Works.RAIL.replace("|", "[west=true]|"));
        if (light) { v.fill(c + 3, top + 1, c, c + 3, top + 1, c, "polished_blackstone"); v.set(c + 3, top + 2, c, "redstone_lamp"); v.set(c + 3, top + 3, c, "tinted_glass"); m.loot(c - 3, top + 1, c + 2, "lookout"); m.loot(c + 2, top + 1, c + 3, "harbor"); v.set(c, top + 8, c, "lightning_rod"); }
        else {
            for (int x = 3; x <= 11; x += 2) v.set(x, top + 1, 12, x % 4 == 3 ? "lectern[facing=north]" : "polished_deepslate_stairs[facing=south]");
            m.loot(2, top + 1, 12, "lookout"); m.loot(12, top + 1, 12, "electronics"); m.loot(12, top + 1, 2, "guns");
            v.fill(c, top + 6, c, c, top + 12, c, Works.HULL); v.fill(c - 2, top + 10, c, c + 2, top + 10, c, "polished_deepslate_wall"); v.set(c, top + 13, c, "lightning_rod");
        }
        for (int x = 0; x < 15; x++) for (int z = 0; z < 15; z++) if (!v.empty(x, top, z) && v.get(x, top + 1, z) == null) v.set(x, top + 1, z, B.AIR);
        Works.rails(v, 0, 0, 14, 14, top + 1, Works.RAIL);
        return done(v, r, .6, .35, th);
    }

    private static void pane(Vox v, Rand r, int x, int y, int z) { if (!v.empty(x, y, z)) v.set(x, y, z, r.chance(.35) ? B.AIR : B.s(GLASS)); }

    public static Vox lighthouse(long seed, Theme th) { return tower(seed, th, true, 6); }
    public static Vox control(long seed, Theme th) { return tower(seed, th, false, 6); }

    /** Depósito de combustible con escala y barandilla. */
    public static Vox tank(long seed, Theme th, boolean burst) {
        Rand r = new Rand(seed);
        Vox v = new Vox(TANK, 14, TANK, 0);
        long s = r.next();
        B.Mix k = B.mix("white_concrete*5,light_gray_concrete*2,white_terracotta,waxed_exposed_copper");
        for (int x = 0; x < TANK; x++) for (int z = 0; z < TANK; z++) {
            double d = Math.hypot(x - 9, z - 9);
            if (d > 8.4) continue;
            for (int y = 0; y <= 10; y++) v.set(x, y, z, y == 0 || y == 10 || d > 7.4 ? k.at(s, x, y, z) : B.AIR);
        }
        Works.rails(v, 0, 0, TANK - 1, TANK - 1, 11, Works.RAIL);
        for (int y = 1; y <= 10; y++) v.set(9, y, 0, B.f(LADDER, Direction.NORTH));
        v.set(9, 11, 1, B.AIR);
        if (burst) { Finish.blast(v, r, 15, 6, 9, 6); Works.scorch(v, s, 14, 5, 9, 9); }
        return done(v, r, .7, .3, th);
    }

    /**
     * Tanque de petróleo, con la toma al norte (z = 0, altura 7), donde llega la tubería. Dentro queda un fondo de crudo; uno reventado enseña el
     * costado.
     */
    public static Vox oiltank(long seed, Theme th, boolean burst) {
        Rand r = new Rand(seed);
        Vox v = new Vox(OT, 20, OT, 0);
        long s = r.next();
        B.Mix k = B.mix("white_concrete*5,light_gray_concrete*2,white_terracotta,waxed_exposed_copper"), band = B.mix(r.pick("red", "blue", "orange", "black") + "_concrete*4,brown_terracotta");
        int c = OT / 2;
        for (int x = 0; x < OT; x++) for (int z = 0; z < OT; z++) {
            double d = Math.hypot(x - c, z - c);
            if (d > 12.4) continue;
            for (int y = 0; y <= 15; y++) v.set(x, y, z, y == 0 || y == 15 || d > 11.4 ? (y == 12 || y == 13 ? band : k).at(s, x, y, z) : y <= 3 ? B.s("black_concrete") : B.AIR);
        }
        Works.rails(v, 0, 0, OT - 1, OT - 1, 16, Works.RAIL);
        for (int y = 1; y <= 15; y++) v.set(0, y, c, B.f(LADDER, Direction.WEST));
        v.set(1, 16, c, B.AIR);
        v.fill(c - 1, 16, c - 1, c + 1, 16, c + 1, "waxed_weathered_cut_copper_slab");
        if (burst) { Finish.blast(v, r, 22, 9, 19, 7); Works.scorch(v, s, 21, 8, 18, 10); }
        done(v, r, .6, .25, th);
        v.set(c, 7, 0, "create:fluid_pipe[north=true,south=true,east=false,west=false,up=false,down=false]|waxed_copper_block");
        v.set(c, 7, 1, "create:copper_casing|cut_copper");
        return v;
    }

    /** Brazo de descarga del muelle: poste, pluma y la manguera colgando sobre la cubierta del barco. */
    public static Vox arm(long seed, Theme th) {
        Rand r = new Rand(seed);
        Vox v = new Vox(AW, 20, AD, 0);
        String paint = r.pick("orange", "red", "yellow") + "_concrete";
        v.fill(0, 1, AD - 3, AW - 1, 1, AD - 1, "polished_blackstone");
        v.fill(1, 2, AD - 2, 1, 15, AD - 2, paint);
        v.fill(1, 16, 1, 1, 16, AD - 1, "create:metal_girder|iron_bars");
        v.fill(1, 15, AD - 1, 1, 15, AD - 1, "create:industrial_iron_block|iron_block");
        v.set(1, 17, AD - 2, "create:large_cogwheel[axis=x]|polished_deepslate");
        v.fill(1, 9, 1, 1, 15, 1, "chain");
        v.set(1, 8, 1, "create:fluid_valve[facing=up]|iron_trapdoor");
        return done(v, r, .5, .1, th);
    }

    /** Pasarela del carguero: sube 5 a lo largo del muelle y cruza al norte. 9 x 5; z = 0 es la borda del barco. */
    public static Vox gangway() {
        Vox v = new Vox(9, 9, 5, 0);
        BlockState st = B.f("polished_deepslate_stairs", Direction.EAST);
        for (int z = 3; z <= 4; z++) for (int x = 0; x < 5; x++) { v.set(x, x + 1, z, st); for (int y = 1; y <= x; y++) v.set(x, y, z, Works.STEEL); for (int y = x + 2; y < x + 4; y++) v.set(x, y, z, B.AIR); }
        v.fill(5, 5, 1, 7, 5, 4, Works.STEEL);
        for (int z = 3; z <= 4; z++) for (int y = 1; y < 5; y++) v.set(7, y, z, Works.HULL);
        for (int z = 0; z <= 4; z++) for (int x = 5; x <= 7; x++) for (int y = 6; y <= 7; y++) v.set(x, y, z, B.AIR);
        for (int z = 1; z <= 4; z++) v.set(8, 6, z, Works.RAIL.replace("|", "[west=true]|"));
        Finish.connect(v);
        return v;
    }

    /** Paso a los barcos pequeños: dos bloques más altos que el muelle. x = 0 borde del muelle, x = 2 borda. */
    public static Vox plank() {
        Vox v = new Vox(3, 6, 2, 0);
        for (int z = 0; z < 2; z++) { v.set(0, 1, z, "spruce_stairs[facing=east]"); v.set(1, 2, z, "spruce_planks"); for (int x = 0; x < 3; x++) for (int y = x == 0 ? 2 : 3; y < 5; y++) v.set(x, y, z, B.AIR); }
        return v;
    }
}
