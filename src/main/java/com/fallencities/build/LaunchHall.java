package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Edificio de ensamblaje, con la puerta alta al sur, hacia la plataforma. La capa G es el suelo del recinto. Alturas sobre G:
 * nave central de 28 de ancho con el cohete a medio montar, puente grúa a +62 y cubierta a +68; al oeste, ocho pisos de talleres abiertos a la nave (cada 8);
 * al este, la sala limpia del satélite, el almacén, una etapa de pie y galerías. Delante (norte), el anexo de dos plantas con la entrada desde la calle.
 */
public final class LaunchHall {
    public static final int W = 76, D = 74, G = 6, H = 84;
    /** Paredes del cuerpo alto, bordes de la nave, eje del cohete (entre CX y CX+1, CZ y CZ+1), cubierta y puente grúa. */
    private static final int X0 = 8, X1 = 67, Z0 = 14, Z1 = 65, A = 23, B2 = 52, CX = 37, CZ = 31, ROOF = 68, CRANE = 62;
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, O = Direction.WEST;
    private static final String IRON = "create:industrial_iron_block|iron_block", WHITE = "white_concrete*14,smooth_quartz*3,light_gray_concrete", LIGHT = "light_gray_concrete*5,polished_andesite", DARK = "gray_concrete*5,polished_deepslate",
            FLOOR = "smooth_stone*16,polished_andesite,stone", FOAM = "orange_concrete*2,orange_terracotta*4,acacia_planks", SHELL = "white_concrete*6,smooth_quartz*2,light_gray_concrete", RUST = "exposed_cut_copper,brown_terracotta*2,orange_terracotta*2",
            YELLOW = "yellow_concrete*4,yellow_terracotta", GLASS = "light_gray_stained_glass_pane",
            PANEL = "white_concrete*60,smooth_quartz", STRIPE = "gray_concrete", JOINT = "light_gray_concrete";
    private final Vox v = new Vox(W, G + H, D, G);
    private final Rand r;
    private final long s;
    private final Rooms m;

    public static Vox make(long seed, Theme th) { return new LaunchHall(seed).build(); }

    private LaunchHall(long seed) { r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); m.mess = .7; }

    private Vox build() {
        ground();
        shell();
        annex();
        plant();
        floors();
        rocket();
        crane();
        decks();
        crawler();
        roof();
        facade();
        west();
        east();
        nave();
        ruin();
        Finish.settle(v, r, 0);
        rails();
        weather();
        climb();
        Finish.connect(v);
        return v;
    }

    /* ---------- piezas; las alturas (y) se dan sobre G ---------- */

    private void box(int x0, int y0, int z0, int x1, int y1, int z1, String mix) { v.fill(x0, G + y0, z0, x1, G + y1, z1, B.mix(mix), s); }

    private void air(int x0, int y0, int z0, int x1, int y1, int z1) { v.fill(x0, G + y0, z0, x1, G + y1, z1, B.AIR); }

    private void set(int x, int y, int z, String b) { v.set(x, G + y, z, b); }

    private boolean free(int x, int y, int z) { return v.empty(x, G + y, z); }

    /** Cilindro de pie de diámetro par, con el eje entre x y x+1. hollow = solo la piel. */
    private void drum(int x, int z, double q, int y0, int y1, String mix, boolean hollow) {
        B.Mix t = B.mix(mix); int n = (int) Math.ceil(q);
        for (int a = -n; a <= n; a++) for (int b = -n; b <= n; b++) {
            double d = (a - .5) * (a - .5) + (b - .5) * (b - .5);
            if (d > q * q || hollow && d < (q - 1.1) * (q - 1.1)) continue;
            for (int y = y0; y <= y1; y++) v.set(x + a, G + y, z + b, t.at(s, x + a, y, z + b));
        }
    }

    /** Motor de pie: campana, garganta y cabeza. */
    private void engine(int x, int y, int z) {
        drum(x, z, 1.6, y, y + 1, "gray_concrete*2,polished_deepslate", false); drum(x, z, 1, y + 2, y + 2, "polished_deepslate", false); drum(x, z, 1.6, y + 3, y + 3, IRON + "*2,waxed_exposed_cut_copper", false);
    }

    /** Segmento de acelerador, de 4 de diámetro, con su junta arriba. */
    private void segment(int x, int z, int y, int h) { drum(x, z, 2.2, y, y + h - 2, SHELL, false); drum(x, z, 2.2, y + h - 1, y + h - 1, DARK, false); }

    private void gate(int x, int y, int z, Direction f) { v.door(x, G + y + 1, z, "createdeco:industrial_iron_door|spruce_door", f, r.chance(.6), false); m.keepOpen(x, z); }

    private void lamp(int x, int y, int z, double lit) { if (free(x, y, z) && !free(x, y + 1, z)) set(x, y, z, "createdeco:yellow_industrial_iron_lamp[facing=down,lit=" + r.chance(lit) + "]|lantern[hanging=true]"); }

    private boolean room(int x, int y, int z) { return free(x, y, z) && free(x, y + 1, z) && v.solid(x, G + y - 1, z); }

    /** Barril en el primer hueco cerca del punto. y = suelo. */
    private void loot(int x, int y, int z, String t) { for (int k = 0; k < 30; k++) { int a = x + (k == 0 ? 0 : r.i(-2, 2)), c = z + (k == 0 ? 0 : r.i(-2, 2)); if (room(a, y + 1, c)) { m.loot(a, G + y + 1, c, t); return; } } }

    private void mob(int x, int y, int z, Mobs.Kind q) { for (int k = 0; k < 30; k++) { int a = x + (k == 0 ? 0 : r.i(-3, 3)), c = z + (k == 0 ? 0 : r.i(-3, 3)); if (room(a, y + 1, c)) { m.spawner(a, G + y + 1, c, q); return; } } }

    private void furnish(String t, int x0, int z0, int x1, int z1, int y, int h) { m.furnish(t, x0, z0, x1, z1, G + y + 1, h); }

    private void clutter(int x0, int z0, int x1, int z1, int y, int n) {
        for (int k = 0; k < n; k++) { int x = r.i(x0, x1), z = r.i(z0, z1); if (room(x, y + 1, z)) set(x, y + 1, z, r.pick("barrel", "create:fluid_tank|cauldron", "create:cardboard_block|composter", "scaffolding", "cobweb", "smooth_stone_slab", "create:andesite_casing|iron_block", "gravel")); }
    }

    /** Estantería de piezas de 2 de fondo y tres baldas, a lo largo de z. */
    private void rack(int x, int z0, int z1, int y, String table) {
        for (int z = z0; z <= z1; z++) for (int h = 1; h <= 5; h++) for (int a = 0; a < 2; a++) {
            if ((z - z0) % 5 == 0 || z == z1) set(x + a, y + h, z, "createdeco:industrial_iron_bars|iron_bars");
            else if (h % 2 == 0) set(x + a, y + h, z, "smooth_stone_slab[type=top]");
            else if (r.chance(.55)) { if (h == 1 && r.chance(.16)) m.loot(x + a, G + y + h, z, table); else set(x + a, y + h, z, r.pick("create:cardboard_block|composter", h > 1 ? "stripped_spruce_log" : "barrel", "create:andesite_casing|iron_block", "light_gray_concrete", "waxed_cut_copper", "create:railway_casing|iron_block")); }
        }
    }

    /* ---------- fuera ---------- */

    private void ground() {
        B.Mix grass = B.mix("grass_block*9,coarse_dirt,moss_block"), pad = B.mix("smooth_stone*4,light_gray_concrete*3,andesite,stone"), rut = B.mix("gravel*5,andesite*2,light_gray_concrete_powder*2,diorite"), mid = B.mix("coarse_dirt*2,gravel*2,grass_block*2,andesite");
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            boolean way = z >= 60 && x >= 26 && x <= 49, slab = x > 2 && x < W - 1 && z > 0 && z < 70 || x >= 30 && x <= 45 && z == 0;
            v.set(x, G, z, way ? (x == 26 || x == 49 ? B.s("smooth_stone") : x < 35 || x > 40 ? rut.at(s, x, 0, z) : mid.at(s, x, 0, z)) : slab && Noise.n2(s, x * .2, z * .2) < .82 ? pad.at(s, x, 0, z) : grass.at(s, x, 0, z));
        }
        box(X0, 0, Z0, X1, 0, Z1 - 6, FLOOR); box(X0, 0, Z1 - 5, 25, 0, Z1, FLOOR); box(50, 0, Z1 - 5, X1, 0, Z1, FLOOR);
        // las dos roderas siguen, pintadas de amarillo, por dentro de la nave
        for (int x : new int[]{27, 34, 41, 48}) for (int z = 40; z < 60; z++) if (r.chance(.8)) set(x, 0, z, "yellow_concrete");
    }

    private void shell() {
        for (int y = 1; y <= ROOF + 2; y++) for (int k = 0; k < 60; k++) {
            skin(X0 + k, y, Z0, k, 60); skin(X0 + k, y, Z1, k, 60);
            if (k < 52) { skin(X0, y, Z0 + k, k, 52); skin(X1, y, Z0 + k, k, 52); }
        }
        air(X0 + 1, 1, Z0 + 1, X1 - 1, ROOF - 1, Z1 - 1);
        box(X0 + 1, ROOF, Z0 + 1, X1 - 1, ROOF, Z1 - 1, "light_gray_concrete*14,andesite,stone");
        // columnas y vigas a los dos lados de la nave
        for (int z : new int[]{15, 25, 35, 45, 55, 64}) for (int x : new int[]{A, B2}) box(x, 1, z, x, ROOF - 1, z, IRON);
        for (int x : new int[]{A, B2}) for (int y = 7; y < ROOF; y += 8) box(x, y, 15, x, y, 64, "polished_deepslate*3," + IRON);
        for (int z = 19; z < Z1; z += 7) for (int x = A + 1; x < B2; x++) { set(x, 67, z, IRON); set(x, 65, z, IRON); if (x % 4 < 2 == (x / 4 % 2 == 0)) set(x, 66, z, "createdeco:industrial_iron_bars|iron_bars"); if (x % 9 == 1) set(x, 66, z, IRON); }
        // puerta en T invertida: abajo, todo el ancho; arriba, el hueco estrecho con las hojas que quedaron a medio subir
        air(26, 1, Z1, 49, 20, Z1); air(30, 21, Z1, 45, 57, Z1);
        for (int y = 1; y <= 21; y++) for (int x : new int[]{24, 25, 50, 51}) box(x, y, Z1, x, y, Z1, DARK);
        box(24, 21, Z1, 29, 22, Z1, DARK); box(46, 21, Z1, 51, 22, Z1, DARK); box(28, 23, Z1, 29, 60, Z1, DARK); box(46, 23, Z1, 47, 60, Z1, DARK); box(28, 58, Z1, 47, 60, Z1, DARK);
        box(29, 23, Z1 + 1, 29, 58, Z1 + 1, IRON); box(46, 23, Z1 + 1, 46, 58, Z1 + 1, IRON);
        int low = r.i(2, 3);
        for (int k = 0; k <= low; k++) { int y = 53 - 5 * k; box(30, y, Z1, 45, y + 4, Z1, k % 2 == 0 ? LIGHT : "light_gray_concrete*3,white_concrete*2"); box(30, y, Z1 + 1, 45, y, Z1 + 1, DARK); for (int x = 33; x < 45; x += 4) box(x, y + 1, Z1, x, y + 4, Z1, DARK); }
        // hojas de abajo, corridas a los lados sobre su carril
        box(14, 1, Z1 + 1, 25, 20, Z1 + 1, LIGHT); box(50, 1, Z1 + 1, 61, 20, Z1 + 1, LIGHT);
        for (int x : new int[]{14, 18, 22, 25, 50, 53, 57, 61}) box(x, 1, Z1 + 1, x, 20, Z1 + 1, DARK);
        for (int y : new int[]{1, 10, 20}) { box(14, y, Z1 + 1, 25, y, Z1 + 1, DARK); box(50, y, Z1 + 1, 61, y, Z1 + 1, DARK); }
        box(12, 21, Z1 + 1, 63, 21, Z1 + 1, IRON);
    }

    /** Paño exterior: blanco, con franjas verticales oscuras y juntas claras; ventanas altas en las franjas claras. */
    private void skin(int x, int y, int z, int k, int len) {
        int e = Math.min(k, len - 1 - k); boolean band = e < 2 || e >= 9 && e <= 13, soft = e >= 19 && e <= 21;
        if (y > ROOF) { v.set(x, G + y, z, B.s(STRIPE)); return; }
        if (soft && y > 14 && y < 64 && y % 8 >= 3 && y % 8 <= 5 && e == 20) { set(x, y, z, GLASS); return; }
        v.set(x, G + y, z, B.mix(band ? STRIPE : soft || y % 16 == 0 ? JOINT : PANEL).at(s, x, y, z));
    }

    /** Anexo norte: dos plantas con pasillo pegado a la nave, vestíbulo con escalera hasta su cubierta. */
    private void annex() {
        int x0 = 4, x1 = 71, z0 = 2;
        v.walls(x0, G + 1, z0, x1, G + 13, Z0, B.mix(PANEL), s);
        for (int k = 0; k < 60; k++) for (int y = 1; y < 14; y++) skin(X0 + k, y, Z0, k, 60);
        air(x0 + 1, 1, z0 + 1, x1 - 1, 11, Z0 - 1);
        for (int y : new int[]{0, 6, 12}) box(x0 + 1, y, z0 + 1, x1 - 1, y, Z0 - 1, y == 12 ? "light_gray_concrete*9,stone" : FLOOR);
        for (int y : new int[]{6, 12, 13}) for (int x = x0; x <= x1; x++) set(x, y, z0, y == 6 ? "gray_concrete" : "polished_deepslate");
        int[][] rooms = {{5, 15}, {17, 30}, {45, 56}, {58, 70}};
        String[][] use = {{"workshop", "storage", "", "office"}, {"office", "meeting", "server", "lab"}};
        for (int f = 0; f < 2; f++) {
            int y = f * 6;
            box(5, y + 1, 10, 30, y + 5, 10, "light_gray_concrete*4,white_concrete"); box(45, y + 1, 10, 70, y + 5, 10, "light_gray_concrete*4,white_concrete");
            for (int x : new int[]{16, 31, 44, 57}) box(x, y + 1, 3, x, y + 5, x == 31 || x == 44 ? 10 : 9, "light_gray_concrete*4,white_concrete");
            for (int x = x0 + 2; x < x1 - 1; x++) if (x % 5 > 1 && x != 16 && x != 31 && x != 44 && x != 57) box(x, y + 2, z0, x, y + 3, z0, r.chance(.25) ? "air" : GLASS);
        }
        Works.tower(v, 36, 5, G, 6, 2, E, "smooth_stone", null);
        for (int f = 0; f < 2; f++) for (int k = 0; k < 4; k++) {
            int y = f * 6, a = rooms[k][0], b = rooms[k][1], d = (a + b) / 2;
            gate(d, y, 10, N);
            if (use[f][k].isEmpty()) lockers(a, 3, b, 9, y); else furnish(use[f][k], a, 3, b, 9, y, 5);
            if (r.chance(.7)) loot(d, y, 6, r.pick("office", "tools", "launch"));
            for (int x = a; x <= b; x += 6) lamp(x, y + 5, 12, .3);
        }
        // caseta de la escalera, en la cubierta del anexo
        box(34, 13, 4, 43, 16, 10, LIGHT); air(35, 13, 5, 42, 15, 9); box(34, 16, 4, 43, 16, 10, DARK); gate(34, 12, 7, O);
        for (int x : new int[]{12, 24, 50, 62}) { box(x, 13, 6, x + 3, 14, 8, LIGHT); set(x + 1, 15, 7, "iron_trapdoor"); }
        // entrada desde la calle, con marquesina, y paso a la nave
        air(32, 1, z0, 35, 3, z0); v.door(33, G + 1, z0, "createdeco:industrial_iron_door|spruce_door", N, true, true); v.door(34, G + 1, z0, "createdeco:industrial_iron_door|spruce_door", N, r.chance(.5), false);
        box(32, 1, z0, 32, 3, z0, GLASS); box(35, 1, z0, 35, 3, z0, GLASS); box(33, 3, z0, 34, 3, z0, GLASS);
        box(30, 5, 0, 37, 5, 1, DARK); box(30, 1, 0, 30, 4, 0, IRON); box(37, 1, 0, 37, 4, 0, IRON);
        air(33, 1, Z0, 36, 4, Z0); for (int x = 33; x < 37; x++) m.keepOpen(x, Z0);
        loot(41, 0, 3, "office"); mob(41, 0, 12, Mobs.Kind.WALKERS); mob(52, 6, 12, Mobs.Kind.WALKERS); mob(22, 0, 12, Mobs.Kind.WALKERS);
    }

    /** Vestuario: taquillas con trajes, bancos y el casco de alguno. */
    private void lockers(int x0, int z0, int x1, int z1, int y) {
        for (int x = x0 + 1; x < x1; x++) if (x % 4 != 0) for (int z : new int[]{z0, z0 + 4}) {
            if (r.chance(.2)) m.loot(x, G + y + 1, z, r.pick("launch", "clothes"), S); else set(x, y + 1, z, r.pick("white_wool", "orange_wool", "barrel[facing=south]", "white_wool"));
            set(x, y + 2, z, r.chance(.3) ? "white_stained_glass" : r.pick("barrel[facing=south]", "smooth_quartz", "orange_wool")); set(x, y + 3, z, "smooth_stone_slab");
        }
    }

    /** Anexo este, de una planta: máquinas y botellas de gas. Se entra por el pasillo del anexo norte, por la nave y desde fuera. */
    private void plant() {
        box(X1 + 1, 1, Z0, 74, 9, 51, WHITE); box(X1 + 1, 9, Z0, 74, 9, 51, DARK); air(X1 + 1, 1, Z0 + 1, 73, 7, 50); air(X1 + 1, 9, Z0 + 1, 73, 9, 50); box(X1 + 1, 8, Z0 + 1, 73, 8, 50, LIGHT); box(X1 + 1, 0, Z0, 74, 0, 51, FLOOR);
        box(X1 + 1, 10, Z0, 71, 13, Z0, WHITE);
        for (int z = 18; z < 50; z++) if (z % 6 > 2) box(74, 4, z, 74, 5, z, r.chance(.3) ? "air" : GLASS);
        gate(69, 0, Z0, N); gate(70, 0, 51, S); air(X1, 1, 48, X1, 3, 49); m.keepOpen(X1, 48); m.keepOpen(X1, 49);
        for (int z = 18; z < 44; z += 9) {
            box(71, 1, z, 73, 1, z + 5, "gray_concrete"); box(71, 2, z, 73, 3, z + 4, z % 2 == 0 ? "cyan_terracotta*3,cyan_concrete" : YELLOW); set(72, 4, z + 2, "create:flywheel[axis=y]|iron_bars"); box(73, 4, z + 1, 73, 7, z + 1, "polished_basalt");
            for (int k = 0; k < 3; k++) box(68, 1, z + 5 + k, 68, 2 + k % 2, z + 5 + k, "red_concrete*2,red_terracotta");
            lamp(70, 7, z + 2, .4);
        }
        loot(70, 0, 25, "industrial"); loot(70, 0, 36, "tools"); loot(72, 0, 46, "industrial"); mob(70, 0, 40, Mobs.Kind.WALKERS);
        // escala desde la cubierta del anexo norte
        for (int y = 9; y <= 13; y++) set(70, y, Z0 + 1, "create:andesite_ladder[facing=south]|ladder[facing=south]");
        air(70, 13, Z0, 70, 13, Z0);
        // al oeste, dos depósitos de pie con su tubería
        for (int z : new int[]{34, 44}) {
            box(2, 1, z - 2, 7, 1, z + 3, "gray_concrete"); drum(4, z, 2.8, 2, 13, "white_concrete*4,light_gray_concrete*2", false); drum(4, z, 2.8, 9, 9, RUST, false); drum(4, z, 1.8, 14, 14, LIGHT, false);
            box(7, 4, z, 7, 4, z, "waxed_exposed_cut_copper"); box(7, 5, z + 1, 7, 40 + z % 7, z + 1, "waxed_weathered_cut_copper*3,waxed_exposed_cut_copper");
        }
    }

    /* ---------- dentro ---------- */

    private void floors() {
        for (int y = 8; y <= 56; y += 8) box(X0 + 1, y, 15, A, y, 64, FLOOR);
        box(X0 + 1, CRANE, 54, A, CRANE, 58, FLOOR); box(20, CRANE, 15, A, CRANE, 64, FLOOR); box(B2, CRANE, 15, 55, CRANE, 64, FLOOR);
        box(B2, 8, 44, X1 - 1, 8, 64, FLOOR); box(B2, 16, 15, X1 - 1, 16, 64, FLOOR); box(B2, 24, 15, X1 - 1, 24, 64, FLOOR);
        for (int y = 32; y <= 56; y += 8) { box(B2, y, 15, 55, y, 64, FLOOR); box(56, y, 43, X1 - 1, y, 47, FLOOR); }
        for (int y : new int[]{16, 32, 48}) Works.walkway(v, A + 1, 15, B2 - 1, 18, G + y, IRON);
        // canto amarillo hacia la nave
        for (int y = 8; y <= 56; y += 8) for (int z = 15; z < 65; z++) for (int x : new int[]{A, B2}) if (v.solid(x, G + y, z) && (x == A || y > 8 || z > 43)) set(x, y, z, z % 4 < 2 ? "yellow_concrete" : "black_concrete");
        Works.tower(v, 14, 46, G, 8, 7, S, Works.GRATE, IRON);
        Works.tower(v, 65, 46, G, 8, 7, S, Works.GRATE, IRON);
        Works.tower(v, 14, 56, G + 56, 6, 2, S, Works.GRATE, null);
        for (int x : new int[]{12, 19, 56, 63}) for (int z = 20; z < 64; z += 9) for (int y = 7; y < 64; y += 8) lamp(x, y, z, .35);
    }

    /** Cohete en su mesa: el tanque naranja sin rematar, un acelerador entero, el otro a medias y la etapa de arriba colgada de la grúa. */
    private void rocket() {
        box(27, 8, 23, 48, 8, 40, FLOOR); box(27, 7, 23, 48, 7, 40, DARK); box(28, 6, 24, 47, 6, 39, IRON); air(29, 6, 25, 46, 6, 38);
        for (int x : new int[]{27, 47}) for (int z : new int[]{23, 31, 39}) box(x, 1, z, x + 1, 6, z + 1, YELLOW);
        for (int x : new int[]{CX - 3, CX + 3}) for (int z : new int[]{CZ - 3, CZ + 3}) engine(x, 3, z);
        for (int x : new int[]{29 + 1, 44}) { drum(x, CZ, 1.6, 5, 6, DARK, false); drum(x, CZ, 2.2, 9, 9, DARK, false); }
        drum(CX, CZ, 5, 9, 41, FOAM, true); drum(CX, CZ, 5, 9, 10, LIGHT, true); drum(CX, CZ, 5, 27, 28, "light_gray_concrete*3," + IRON, true); drum(CX, CZ, 4.2, 38, 38, LIGHT, false);
        // arriba falta la espuma: costillas y chapa a la vista; y un paño sin acabar a media altura
        for (int x = CX - 5; x <= CX + 6; x++) for (int z = CZ - 5; z <= CZ + 6; z++) for (int y = 36; y <= 41; y++) if (!free(x, y, z) && y != 38) { if (y == 41 || y == 36) set(x, y, z, IRON); else if ((x + z & 1) == 0) set(x, y, z, "light_gray_concrete"); else if (y > 38) set(x, y, z, "createdeco:industrial_iron_bars|iron_bars"); }
        for (int x = CX - 2; x <= CX + 6; x++) for (int z = CZ + 2; z <= CZ + 6; z++) for (int y = 17; y <= 23; y++) if (v.solid(x, G + y, z) && Noise.n3(s, x * .3, y * .3, z * .3) > .42) set(x, y, z, r.chance(.7) ? "light_gray_concrete" : "waxed_exposed_cut_copper");
        for (int k = 0; k < 4; k++) segment(30, CZ, 10 + k * 7, 7);
        drum(30, CZ, 1.6, 38, 39, SHELL, false); drum(30, CZ, 1, 40, 41, SHELL, false);
        int have = r.i(1, 2); for (int k = 0; k < have; k++) segment(44 + 1, CZ, 10 + k * 7, 7);
        // uniones de los aceleradores con el tanque
        for (int y : new int[]{12, 33}) { box(32, y, CZ, 33, y, CZ + 1, IRON); if (y < 20) box(42, y, CZ, 44, y, CZ + 1, IRON); }
        // etapa colgada, con su motor debajo
        drum(CX, CZ, 4, 49, 57, SHELL, true); drum(CX, CZ, 4, 49, 49, DARK, false); drum(CX, CZ, 4, 53, 53, DARK, true); drum(CX, CZ, 4, 57, 57, LIGHT, false); drum(CX, CZ, 1, 48, 48, IRON, false); drum(CX, CZ, 1.6, 46, 47, "gray_concrete*2,polished_deepslate", false);
        drum(CX, CZ, 2.2, 58, 58, YELLOW, false);
    }

    private void crane() {
        for (int z : new int[]{28, 34}) box(A + 1, 60, z, B2 - 1, 61, z + 1, YELLOW);
        for (int x = A + 1; x < B2; x += 6) box(x, 61, 28, x, 61, 35, IRON);
        box(A + 1, CRANE, 28, B2 - 1, CRANE, 35, Works.GRATE);
        box(35, 63, 30, 40, 64, 33, YELLOW); box(36, 65, 31, 39, 65, 32, DARK); box(CX, 59, CZ, CX + 1, 61, CZ + 1, "polished_deepslate");
        box(25, 57, 33, 28, 59, 36, YELLOW); air(26, 58, 34, 27, 59, 35); box(26, 58, 36, 27, 59, 36, "light_gray_stained_glass");
        box(A, 61, 15, A, 61, 64, IRON); box(B2, 61, 15, B2, 61, 64, IRON);
    }

    /** Plataformas de trabajo alrededor del cohete, a los lados y por detrás: desde la puerta se ve entero. */
    private void decks() {
        for (int y = 8; y <= 40; y += 8) {
            if (y == 8) { deck(A + 1, 27, 26, 36, y); continue; }
            deck(A + 1, 24, 28, 39, y);
            deck(28, 21, 47, 26, y);
            deck(47, 24, B2 - 1, 39, y);
        }
    }

    private void deck(int x0, int z0, int x1, int z1, int y) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            boolean rim = x == x0 || x == x1 || z == z0 || z == z1;
            if (free(x, y, z)) set(x, y, z, rim ? "yellow_concrete" : Works.GRATE);
            if ((rim || (x - x0) % 5 == 2) && free(x, y - 1, z)) set(x, y - 1, z, IRON);
        }
        for (int k = 0; k < 3; k++) { int x = r.i(x0 + 1, x1 - 1), z = r.i(z0 + 1, z1 - 1); lamp(x, y - 1, z, .6); }
    }

    /** Vehículo oruga, asomado a la puerta: cuatro pares de orugas, bastidor y plataforma, con escalera por el lado este. */
    private void crawler() {
        for (int x : new int[]{28, 42}) for (int z : new int[]{45, 60}) {
            for (int t : new int[]{0, 4}) for (int k = 0; k < 9; k++) for (int h = 1; h <= 3; h++) {
                if ((k == 0 || k == 8) && h != 2) continue;
                boolean belt = h != 2 || k == 0 || k == 8;
                for (int a = 0; a < 2; a++) set(x + t + a, h, z + k, belt ? k % 2 == 0 ? "polished_deepslate" : "gray_concrete" : k % 2 == 0 ? IRON : "black_concrete");
            }
            box(x + 2, 2, z + 2, x + 3, 4, z + 6, DARK); box(x, 4, z + 2, x + 5, 4, z + 6, "light_gray_concrete*3," + IRON);
        }
        box(28, 5, 45, 47, 6, 68, "light_gray_concrete*5,light_gray_terracotta*2,polished_andesite"); box(28, 7, 45, 47, 7, 68, DARK); box(29, 7, 46, 46, 7, 67, FLOOR);
        for (int z = 47; z < 68; z += 3) for (int x : new int[]{28, 47}) { set(x, 5, z, IRON); set(x, 6, z, "black_concrete"); }
        for (int x = 30; x < 47; x += 3) for (int z : new int[]{45, 68}) set(x, 6, z, "yellow_concrete");
        // apoyos de la plataforma de lanzamiento, cabinas en dos esquinas y cuarto de motores
        for (int x : new int[]{31, 43}) for (int z : new int[]{49, 63}) { box(x, 8, z, x + 1, 9, z + 1, YELLOW); }
        for (int[] q : new int[][]{{29, 65}, {44, 46}}) { box(q[0], 8, q[1], q[0] + 2, 10, q[1] + 2, YELLOW); air(q[0] + 1, 8, q[1] + 1, q[0] + 1, 9, q[1] + 1); int o = q[0] == 29 ? q[1] + 2 : q[1]; box(q[0], 9, o, q[0] + 2, 9, o, "light_gray_stained_glass"); int i = q[0] == 29 ? q[1] : q[1] + 2; air(q[0] + 1, 8, i, q[0] + 1, 9, i); }
        box(35, 8, 54, 40, 10, 59, LIGHT); air(36, 8, 55, 39, 9, 58); air(37, 8, 59, 38, 9, 59); for (int z = 55; z < 59; z++) set(35, 9, z, "createdeco:industrial_iron_bars|iron_bars"); box(36, 8, 55, 36, 9, 57, IRON); loot(39, 7, 55, "launch"); box(37, 11, 56, 37, 13, 56, "polished_basalt");
        box(48, 7, 57, 49, 7, 59, Works.GRATE); box(48, 6, 57, 48, 6, 59, IRON);
        Works.flight(v, 49, 50, G, 7, 2, S);
    }

    private void west() {
        // planta baja: taller, almacén de piezas y garaje
        for (int z : new int[]{29, 44, 55}) box(9, 1, z, A, 7, z, "light_gray_concrete*4,white_concrete");
        for (int[] q : new int[][]{{15, 28}, {30, 43}, {56, 64}}) for (int z = q[0]; z <= q[1]; z++) box(A, 1, z, A, 7, z, z == q[0] || z == q[1] ? DARK : z % 4 == 0 ? LIGHT : WHITE);
        for (int z : new int[]{21, 36, 59}) { air(A, 1, z, A, 4, z + 2); box(A, 5, z - 1, A, 5, z + 3, YELLOW); for (int k = 0; k < 3; k++) m.keepOpen(A, z + k); }
        furnish("workshop", 9, 15, 22, 28, 0, 7); engine(14, 1, 21); engine(18, 1, 25); loot(20, 0, 17, "tools");
        for (int x : new int[]{11, 15, 19}) rack(x, 32, 41, 0, x == 15 ? "launch" : "industrial");
        furnish("garage", 9, 56, 22, 64, 0, 7); box(13, 1, 59, 17, 2, 61, YELLOW); set(14, 3, 60, IRON); loot(20, 0, 63, "tools");
        // +8: oficinas con ventanas a la nave
        for (int z : new int[]{27, 42, 56}) box(9, 9, z, 19, 15, z, "light_gray_concrete*4,white_concrete");
        for (int[] q : new int[][]{{15, 26}, {28, 41}, {57, 64}}) { for (int z = q[0]; z <= q[1]; z++) { box(19, 9, z, 19, 15, z, LIGHT); if (z % 4 != 0) box(19, 10, z, 19, 11, z, r.chance(.2) ? "air" : GLASS); } }
        gate(19, 8, 20, E); gate(19, 8, 35, E); gate(19, 8, 60, E);
        furnish("office", 9, 15, 18, 26, 8, 7); furnish("meeting", 9, 28, 18, 41, 8, 7); furnish("server", 9, 57, 18, 64, 8, 7); loot(16, 8, 40, "office"); loot(10, 8, 30, "launch");
        // +16: taller de motores
        furnish("workshop", 9, 15, 21, 43, 16, 7); for (int z = 19; z < 42; z += 6) if (r.chance(.8)) { box(14, 17, z - 2, 17, 17, z + 3, YELLOW); engine(15, 18, z); } loot(20, 16, 41, "launch"); clutter(9, 55, 21, 64, 16, 14);
        // +24: almacén
        for (int x : new int[]{10, 14, 18}) { rack(x, 17, 28, 24, "industrial"); rack(x, 31, 42, 24, x == 14 ? "launch" : "storage"); } furnish("storage", 9, 56, 22, 64, 24, 7);
        // +32: cuadros eléctricos y prueba de sistemas
        for (int x : new int[]{11, 14}) for (int z = 17; z < 42; z++) if (z % 9 != 7) { set(x, 33, z, r.pick("create:andesite_casing|iron_block", "createdeco:industrial_iron_hull|iron_block", "observer[facing=east]")); set(x, 34, z, r.pick("redstone_lamp", "create:railway_casing|iron_block", "createdeco:industrial_iron_hull|iron_block")); }
        furnish("office", 17, 18, 22, 42, 32, 7); loot(9, 32, 20, "electronics"); loot(20, 32, 60, "launch"); clutter(9, 56, 21, 64, 32, 10);
        // +40: aislamiento: bidones y paños de espuma
        furnish("workshop", 9, 15, 21, 43, 40, 7); for (int k = 0; k < 7; k++) { int x = r.i(12, 18), z = r.i(18, 40); if (room(x, 41, z) && room(x + 1, 41, z + 1)) box(x, 41, z, x + 1, 41 + r.i(0, 1), z + 1, FOAM); } loot(20, 40, 58, "industrial"); clutter(9, 55, 21, 64, 40, 12);
        // +48: campamento de quien se quedó
        for (int k = 0; k < 3; k++) { m.bed(11, G + 49, 20 + k * 4, O); } set(15, 49, 24, "campfire[lit=false]"); for (int z : new int[]{22, 26}) set(15, 49, z, "stripped_spruce_log[axis=x]"); loot(10, 48, 30, "camp"); loot(17, 48, 30, "launch"); clutter(9, 32, 21, 43, 48, 12); box(9, 49, 33, 21, 50, 33, "spruce_planks*3,create:cardboard_block|composter"); air(16, 49, 33, 18, 50, 33);
        // +56: cabrestantes de la grúa
        for (int z : new int[]{20, 32}) { box(13, 57, z, 18, 57, z + 5, "gray_concrete"); box(14, 58, z + 1, 17, 60, z + 4, YELLOW); box(18, 58, z + 2, 18, 59, z + 3, IRON); } loot(11, 56, 40, "tools"); loot(20, 56, 28, "industrial"); clutter(9, 15, 21, 44, 56, 8);
        for (int y : new int[]{0, 16, 32, 48}) mob(18, y, y == 0 ? 25 : 38, Mobs.Kind.WALKERS); mob(16, 24, 44, Mobs.Kind.SPECIAL);
    }

    private void east() {
        // sala limpia de doble altura con el satélite
        box(B2, 1, 15, B2, 15, 43, SHELL); box(B2, 1, 43, X1 - 1, 15, 43, SHELL); box(53, 0, 15, X1 - 1, 0, 42, "smooth_quartz*4,white_concrete");
        for (int z = 17; z < 42; z++) if (z % 6 > 0 && z != 25 && z != 35) box(B2, 3, z, B2, 11, z, r.chance(.08) ? "air" : z % 6 == 1 ? "white_concrete" : "light_gray_stained_glass");
        for (int x = 55; x < 66; x++) if (x < 60) box(x, 10, 43, x, 12, 43, "light_gray_stained_glass");
        box(53, 1, 37, 57, 4, 37, SHELL); box(57, 1, 38, 57, 4, 42, SHELL); box(53, 4, 37, 57, 4, 42, SHELL); gate(B2, 0, 40, O); gate(55, 0, 37, S); lamp(55, 3, 40, .8);
        box(58, 1, 26, 61, 2, 29, YELLOW); box(58, 3, 26, 61, 9, 29, "waxed_cut_copper*4,raw_gold_block|waxed_copper_block,yellow_terracotta*3"); box(58, 6, 26, 61, 6, 29, DARK);
        for (int z = 16; z < 40; z++) { if (z > 23 && z < 32) { if (z < 26 || z > 29) box(60, 7, z, 60, 7, z, IRON); } else if (z < 24 && z > 15 || z > 31 && z < 37) for (int y = 5; y < 10; y++) set(60, y, z, y == 7 || z % 4 == 0 ? "light_blue_concrete" : "blue_concrete"); }
        drum(59, 27, 1, 10, 10, IRON, false); drum(59, 27, 3, 11, 11, SHELL, false); drum(59, 27, 3.6, 12, 12, SHELL, true); box(59, 12, 27, 59, 13, 27, IRON);
        for (int x : new int[]{56, 63}) for (int z = 18; z < 36; z += 8) set(x, 15, z, "sea_lantern");
        for (int z = 17; z < 36; z += 5) if (r.chance(.8)) { box(65, 1, z, 65, 1, z + 2, "smooth_quartz"); set(65, 2, z + 1, r.pick("brewing_stand", "black_stained_glass_pane", "flower_pot")); }
        loot(64, 0, 40, "launch"); loot(54, 0, 17, "lab"); loot(65, 0, 21, "launch"); mob(63, 0, 33, Mobs.Kind.SPECIAL);
        // vestuario de vuelo y, encima, el control de la sala
        box(B2, 1, 55, X1 - 1, 15, 55, LIGHT); box(B2, 1, 56, B2, 15, 64, LIGHT); box(B2 + 1, 8, 56, X1 - 1, 8, 64, FLOOR); gate(B2, 0, 58, O); gate(57, 8, 55, N); lockers(54, 57, 65, 63, 0); loot(64, 0, 62, "launch");
        for (int z = 58; z < 64; z++) if (z != 61) box(B2, 10, z, B2, 12, z, GLASS); furnish("office", 53, 56, 66, 64, 8, 7); loot(54, 8, 63, "launch");
        // +16: piezas grandes
        for (int x : new int[]{56, 61}) rack(x, 18, 40, 16, x == 56 ? "launch" : "industrial"); furnish("storage", 53, 56, 66, 64, 16, 7);
        // +24: la otra etapa, de pie, en el hueco que llega hasta la cubierta
        box(57, 25, 25, 64, 25, 32, YELLOW); engine(60, 26, 28); box(57, 26, 25, 57, 29, 25, IRON); box(64, 26, 25, 64, 29, 25, IRON); box(57, 26, 32, 57, 29, 32, IRON); box(64, 26, 32, 64, 29, 32, IRON);
        drum(60, 28, 4.3, 30, 51, SHELL, true); for (int y : new int[]{30, 37, 44, 51}) drum(60, 28, 4.3, y, y, DARK, y == 30 || y == 51 ? false : true); drum(60, 28, 3.2, 52, 53, SHELL, false); drum(60, 28, 2.2, 54, 54, SHELL, false);
        furnish("workshop", 56, 55, 66, 64, 24, 7); clutter(56, 34, 66, 42, 24, 12); loot(58, 24, 20, "industrial"); loot(54, 40, 60, "launch"); loot(54, 56, 20, "tools");
        mob(60, 16, 44, Mobs.Kind.WALKERS); mob(60, 24, 38, Mobs.Kind.WALKERS); mob(54, 48, 58, Mobs.Kind.WALKERS);
    }

    /** Suelo de la nave: segmentos sobre carretones, media cofia, cajas y un campo de escombros. */
    private void nave() {
        for (int x : new int[]{42, 47}) { box(x - 1, 1, 18, x + 2, 1, 21, YELLOW); segment(x, 19, 2, 7); }
        for (int z = 47; z < 63; z += 6) if (r.chance(.6)) loot(25, 0, z, "industrial");
        for (int y = 1; y <= 5; y++) for (int x = 25; x <= 31; x++) if (x == 25 || x == 31 || y == 5) set(x, y, 20, y == 5 ? "yellow_concrete" : IRON); // caballete
        box(27, 1, 19, 29, 2, 21, "waxed_cut_copper*2,light_gray_concrete");
        clutter(24, 41, 27, 62, 0, 10); clutter(24, 16, 51, 22, 0, 12); clutter(28, 24, 47, 39, 8, 6);
        loot(35, 0, 22, "launch"); loot(46, 8, 38, "tools"); loot(30, 40, 24, "launch"); loot(49, 32, 37, "tools"); mob(35, 0, 42, Mobs.Kind.WALKERS); mob(38, 24, 23, Mobs.Kind.WALKERS); mob(38, 8, 25, Mobs.Kind.WALKERS);
    }

    /* ---------- cubierta y fachadas ---------- */

    private void roof() {
        box(9, 69, 54, 17, 73, 64, LIGHT); air(10, 69, 55, 16, 72, 63); box(9, 73, 54, 17, 73, 64, DARK); gate(17, 68, 59, E);
        box(50, 69, 20, 63, 75, 33, LIGHT); box(50, 75, 20, 63, 75, 33, DARK); for (int z = 22; z < 32; z += 2) box(50, 70, z, 50, 73, z, DARK);
        box(24, 69, 22, 31, 72, 27, WHITE); box(24, 72, 22, 31, 72, 27, DARK);
        for (int[] q : new int[][]{{36, 44}, {46, 44}, {56, 46}, {14, 24}, {14, 36}, {56, 57}, {34, 57}}) if (r.chance(.85)) { box(q[0], 69, q[1], q[0] + 3, 70, q[1] + 3, LIGHT); box(q[0] + 1, 71, q[1] + 1, q[0] + 2, 71, q[1] + 2, DARK); }
        box(56, 76, 26, 56, 80, 26, "polished_deepslate"); box(56, 81, 26, 56, 82, 26, "polished_deepslate_wall"); set(56, 83, 26, "redstone_lamp[lit=true]"); for (int x = 54; x < 59; x++) if (x != 56) set(x, 79, 26, "iron_bars");
        loot(20, 68, 40, "industrial"); mob(40, 68, 50, Mobs.Kind.WALKERS);
    }

    /** Rótulo pintado al doble de tamaño sobre un paño liso. (x,z) = esquina de abajo a la izquierda según lo lee quien mira la cara f. */
    private void paint(String t, int x, int y, int z, Direction f, boolean back) {
        int n = Glyphs.width(t); Vox q = new Vox(n, 5, 1, 0); Glyphs.put(q, r, 0, 0, 0, S, t, STRIPE, 0);
        int dx = f == N ? -1 : f == S ? 1 : 0, dz = f == O ? 1 : f == E ? -1 : 0;
        for (int u = back ? -2 : 0; u < 2 * n + (back ? 2 : 0); u++) for (int w = back ? -2 : 0; w < (back ? 12 : 10); w++) {
            boolean ink = u >= 0 && w >= 0 && w < 10 && u < 2 * n && !q.empty(u / 2, w / 2, 0);
            if (ink || back) set(x + dx * u, y + w, z + dz * u, ink ? STRIPE : "white_concrete");
        }
    }

    private void facade() {
        String n = r.pick("1", "2", "3", "4");
        paint(n, 11, 50, Z1, S, false); paint("ZONA " + n, 61, 18, Z0, N, true); paint("ZONA " + n, X0, 49, 16, O, true);
        emblem(38, 47, Z0, O); emblem(X1, 46, 40, N);
    }

    /** Insignia propia: hexágono verde azulado con una estela que sube hasta una estrella de cuatro puntas. */
    private void emblem(int x, int y, int z, Direction d) {
        int lu = r.pick(-1, 1) * r.i(8, 10), lw = -r.i(4, 7); // el trozo perdido
        for (int u = -14; u <= 14; u++) for (int w = -15; w <= 15; w++) {
            double e = Math.max(Math.abs(u), Math.abs(u) * .5 + Math.abs(w)), a = u - 5, b = w - 5, c = -8 + (u + 10) * (u + 10) * .055;
            if (e > 14 || Math.hypot(u - lu, w - lw) < 2 + 2 * Noise.n2(s + x, u * .6, w * .6)) continue;
            String q = e > 12.6 ? STRIPE : Math.sqrt(Math.abs(a)) + Math.sqrt(Math.abs(b)) < 2.3 ? "white_concrete" : u > -11 && u < 5 && Math.abs(w - c) < 2.4 - (u + 10) * .1 ? "orange_concrete" : u == -4 && w == 7 || u == 8 && w == -5 || u == -8 && w == 2 ? "white_concrete" : "cyan_concrete";
            set(x + d.getStepX() * u, y + w, z + d.getStepZ() * u, q);
        }
    }

    /* ---------- desgaste ---------- */

    private void ruin() {
        Rand q = r.fork(11);
        // chapas caídas entre piso y piso, con jirones de óxido debajo y la chapa al pie
        int zones = q.i(5, 6), zs = 0, zu = 0, zy = 0;
        for (int k = 0; k < zones * 6; k++) {
            if (k % 6 == 0) { // en zonas: una por fachada y las demás, donde toque
                zs = k / 6 < 4 ? k / 6 : q.i(1, 3); zy = zs == 0 ? q.i(3, 6) : zs == 1 ? q.i(2, 7) : q.i(1, 4);
                zu = zs == 0 ? q.pick(2, 49) : zs == 1 ? q.pick(4, 47) : q.i(6, 38); if (zs == 1 && zu == 4) zy = Math.min(zy, 4); // el número está encima
            }
            int side = zs, wide = q.i(3, 7), len = side < 2 ? 60 : 52, y = 8 * Math.max(side == 0 ? 2 : 1, Math.min(7, zy + q.i(-1, 1))) + 3, u = Math.max(2, Math.min(len - 3 - wide, zu + q.i(-5, 5))), tall = q.i(3, 4);
            for (int a = 0; a < wide; a++) {
                int x = side < 2 ? X0 + u + a : side == 2 ? X0 : X1, z = side == 0 ? Z0 : side == 1 ? Z1 : Z0 + u + a;
                if (side == 1 && x > 23 && x < 52 || side == 0 && x > 11 && x < 64 && (y < 32 || x > 22 && x < 54) || side == 2 && y > 42 || side == 3 && y > 26 && y < 62 && z > 25 && z < 55) continue; // puerta, rótulos e insignias
                for (int h = 0; h < tall; h++) if (v.solid(x, G + y + h, z) && !(q.chance(.3) && (a == 0 || a == wide - 1))) { if (a % 4 == 3) set(x, y + h, z, "createdeco:industrial_iron_bars|iron_bars"); else air(x, y + h, z, x, y + h, z); }
                int drip = q.chance(.5) ? q.i(1, 9) : q.i(0, 2); for (int h = 1; h <= drip; h++) if (v.solid(x, G + y - h, z) && q.chance(1 - h * .06)) v.set(x, G + y - h, z, B.mix(RUST).at(s, x, y - h, z));
            }
            int ox = side == 2 ? -q.i(1, 4) : side == 3 ? q.i(1, 5) : 0, oz = side == 1 ? q.i(1, 6) : 0;
            if (side > 0) for (int a = 0; a < wide; a++) for (int b = 0; b < 2; b++) if (q.chance(.75)) { int x = side == 1 ? X0 + u + a : (side == 2 ? X0 : X1) + ox + b, z = side == 1 ? Z1 + oz + b : Z0 + u + a; if (v.in(x, G + 1, z) && free(x, 1, z) && free(x, 2, z) && (x < 26 || x > 49)) set(x, 1, z, q.pick("smooth_quartz_slab", "smooth_stone_slab", "white_carpet")); }
        }
        // agujero en la cubierta sobre la nave
        int hx = q.i(28, 42), hz = q.i(44, 54);
        for (int x = hx - 5; x <= hx + 5; x++) for (int z = hz - 5; z <= hz + 5; z++) if (Math.hypot(x - hx, z - hz) < 2.6 + 3 * Noise.n2(s, x * .4, z * .4)) air(x, 68, z, x, 72, z);
        // una plataforma hundida: media cubierta de trabajo caída sobre la de abajo
        int y = q.pick(24, 32, 40) + 0, side = q.i(0, 1), x0 = side == 0 ? 25 : 47, z0 = 33;
        for (int x = x0; x < x0 + 4; x++) for (int z = z0; z < 40; z++) {
            air(x, y - 1, z, x, y, z);
            if (q.chance(.8)) Finish.drop(v, x, G + y - 2, z, B.s(q.pick("smooth_stone_slab", IRON, "yellow_concrete", "polished_andesite")));
        }
        // forro por dentro de las insignias: la pintura no se ve desde la nave
        for (int y1 = 28; y1 < 64; y1++) for (int k = 20; k < 60; k++) { line(k, y1, Z0, k, Z0 + 1); line(X1, y1, k, X1 - 1, k); }
        for (int k = 0; k < 4; k++) Finish.rubble(v, q, q.i(26, 49), q.i(17, 44), q.i(2, 3), 2, B.mix("andesite,gravel,light_gray_concrete,cobblestone"));
    }

    /** Desgaste por dentro y en los suelos; las fachadas se quedan lisas, que lo suyo son las zonas de {@link #ruin}. */
    private void weather() {
        java.util.List<BlockState> keep = new java.util.ArrayList<>();
        for (int k = 0; k < 2; k++) {
            int n = 0;
            for (int y = 1; y <= ROOF + 2; y++) for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1 + 1; z++) {
                if (x > X0 && x < X1 && z > Z0 && z < Z1) { z = Z1 - 1; continue; }
                if (k == 0) keep.add(v.get(x, G + y, z)); else { BlockState q = keep.get(n++); if (q != null && v.solid(x, G + y, z)) v.set(x, G + y, z, q); }
            }
            if (k == 0) Finish.weather(v, r, .27);
        }
    }

    private void line(int x, int y, int z, int a, int c) { if (v.solid(x, G + y, z) && free(a, y, c) && B.key(v.get(x, G + y, z)).matches("cyan_.*|orange_.*")) v.set(a, G + y, c, B.mix(LIGHT).at(s, a, y, c)); }

    private void rails() {
        for (int y = 8; y <= 56; y += 8) Works.edge(v, 9, 15, X1 - 1, 64, G + y + 1);
        for (int y = 4; y < 56; y += 8) for (int x : new int[]{10, 61}) Works.edge(v, x, 46, x + 4, 53, G + y + 1); // descansillos
        Works.edge(v, 43, 28, 47, 35, G + 24);
        for (int y : new int[]{59, CRANE, 65}) Works.edge(v, 9, 15, y == CRANE ? X1 - 1 : 15, 64, G + y + 1);
        Works.edge(v, 28, 45, 49, 68, G + 8); Works.edge(v, 24, 21, 51, 40, G + 9);
        Works.edge(v, 9, 54, 17, 64, G + ROOF + 1);
        for (int y : new int[]{3, 6, 9, 12}) Works.edge(v, 32, 3, 43, 9, G + y + 1);
    }

    /** Plantas que trepan por la parte baja de las fachadas y maleza al pie. */
    private void climb() {
        for (int x = 1; x < W - 1; x++) for (int z = 1; z < D - 1; z++) {
            if (x > X0 && x < X1 && z > Z0 && z < Z1 || z > 2 && z < Z0 && x > 4 && x < 71 || x > X1 && x < 74 && z >= Z0 && z < 51 || z > 60 && x > 25 && x < 50) continue;
            if (free(x, 1, z) && B.key(v.get(x, G, z)).matches("grass_block|moss_block|coarse_dirt") && r.chance(.3)) set(x, 1, z, r.pick("short_grass", "short_grass", "fern", "dead_bush"));
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int a = x + d.getStepX(), c = z + d.getStepZ(), top = (int) (30 * (Noise.n2(s + d.ordinal(), (x + z) * .13, 3) - .48) + 7 * Rand.at(s, x, 0, z));
                BlockState vine = B.s("vine[" + d.getName() + "=true]");
                for (int y = 1; y <= top; y++) if (free(x, y, z) && v.solid(a, G + y, c) && Rand.at(s, x, y, z) < .9) { v.set(x, G + y, z, vine); if (y < 5 && r.chance(.1)) set(x, y, z, "oak_leaves[persistent=true]"); }
            }
        }
    }
}
