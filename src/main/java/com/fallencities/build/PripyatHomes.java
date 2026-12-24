package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Bloques de viviendas de Prípiat: paneles prefabricados con juntas a la vista, portales cada 16 bloques y balcones en columna. */
final class PripyatHomes {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    /** Altura de una planta, con su forjado. */
    static final int H = 4;

    private PripyatHomes() {}

    /** Panel, junta, franja de la última planta (null = sin ella), peto de los balcones y columnas que los flanquean. */
    record Look(String panel, String joint, String band, String rail, String post) {}

    static final Look[] LOOKS = {
            new Look("white_concrete*5,calcite", "light_gray_concrete", "red_terracotta", "mangrove_trapdoor", "smooth_quartz"),
            new Look("white_concrete*5,calcite", "light_gray_concrete", "green_terracotta", "warped_trapdoor", "smooth_quartz"),
            new Look("light_gray_concrete*4,andesite", "stone", "red_terracotta", "mangrove_trapdoor", "white_concrete"),
            new Look("light_gray_concrete*4,andesite", "stone", null, "iron_trapdoor", "quartz_pillar"),
            new Look("smooth_sandstone*4,sandstone", "light_gray_concrete", "green_terracotta", "birch_trapdoor", "white_concrete"),
            new Look("smooth_sandstone*4,sandstone", "stone", null, "crimson_trapdoor", "smooth_sandstone"),
            new Look("polished_diorite*3,diorite", "light_gray_concrete", null, "birch_trapdoor", "smooth_quartz")};

    /** Senda de losas viejas. */
    static final B.Mix PATH = B.mix("smooth_stone*4,andesite,cracked_stone_bricks,mossy_cobblestone");

    static Arch arch(Vox v, Rand r, Look k) {
        Arch a = new Arch(v, r);
        a.style(new Arch.Pal(k.panel, k.joint, "glass_pane", "birch_planks*5,spruce_planks", r.pick("white_terracotta", "light_gray_terracotta", "yellow_terracotta"), "smooth_stone_slab"), new Arch.Facade(0, "W"));
        a.rooms.wood = r.pick("birch", "oak", "spruce", "birch");
        a.rooms.mess = .75; // saqueado
        a.broken = .3;
        return a;
    }

    /** Vidrio de una ventana; algunos faltan. */
    static void glass(Arch a, int x, int y, int z) { a.v.set(x, y, z, Rand.at(a.seed + 9, x * 31 + z, y) < a.broken ? B.AIR : B.s(a.p.glass())); }

    /** Pared exterior de paneles: juntas horizontales en cada forjado y verticales cada cuatro bloques. */
    static void panels(Arch a, Look k, int x0, int z0, int x1, int z1, int y, int h, boolean band) {
        B.Mix wall = B.mix(band ? k.band : k.panel), joint = B.mix(k.joint);
        for (int q = y; q < y + h; q++) for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) {
            boolean ex = x == x0 || x == x1, ez = z == z0 || z == z1;
            if (!ex && !ez) continue;
            boolean seam = q == y || ex && ez || (ez ? (x - x0) % 4 == 0 : (z - z0) % 4 == 0);
            a.v.set(x, q, z, (seam ? joint : wall).at(a.seed, x, q, z));
        }
    }

    /** Plantas vacías de una caja: paredes de paneles, suelos y cubierta. */
    static void shell(Arch a, Look k, int x0, int z0, int x1, int z1, int g, int floors, int h, boolean band) {
        a.v.fill(x0, 0, z0, x1, g - 1, z1, "stone_bricks");
        for (int f = 0; f < floors; f++) {
            int y = g + f * h;
            panels(a, k, x0, z0, x1, z1, y, h, band && k.band != null && f == floors - 1);
            a.slab(x0 + 1, z0 + 1, x1 - 1, z1 - 1, y);
            a.air(x0 + 1, y + 1, z0 + 1, x1 - 1, y + h - 1, z1 - 1);
        }
        a.v.fill(x0, g + floors * h, z0, x1, g + floors * h, z1, "smooth_stone");
    }

    /** Portal de dos hojas con su marquesina y la senda hasta el borde de la parcela. */
    static void porch(Arch a, Look k, int s, int z0, int g, int deep) {
        Vox v = a.v;
        v.fill(s - 1, g + 1, z0, s + 2, g + 3, z0, k.joint);
        v.fill(s, g, z0, s + 1, g, z0, "polished_andesite");
        v.door(s, g + 1, z0, "spruce_door", N, true, false);
        v.door(s + 1, g + 1, z0, "spruce_door", N, a.r.chance(.6), true);
        glass(a, s, g + 3, z0); glass(a, s + 1, g + 3, z0);
        v.fill(s - 2, g + 4, z0 - deep, s + 3, g + 4, z0 - 1, "smooth_stone_slab");
        v.fill(s - 2, g + 1, z0 - deep, s - 2, g + 3, z0 - deep, "stone_brick_wall");
        v.fill(s + 3, g + 1, z0 - deep, s + 3, g + 3, z0 - deep, "stone_brick_wall");
        v.fill(s, g, 0, s + 1, g, z0 - 1, PATH, a.seed);
    }

    /**
     * Bloque largo de cinco o nueve plantas. Cada 16 bloques, un portal con su escalera y dos pisos por planta.
     * Fondo de 20: jardín delantero, balcones, edificio de 14 y balcones de atrás.
     */
    static Vox slab(Rand r, int w, int d, int floors) {
        int g = 1, z0 = 5, z1 = 18, n = w / 16, x0 = (w - n * 16) / 2, x1 = x0 + n * 16 - 1, top = g + floors * H;
        Look k = r.pick(LOOKS);
        Vox v = new Vox(w, top + 9, d, g);
        Arch a = arch(v, r, k);
        shell(a, k, x0, z0, x1, z1, g, floors, H, true);
        for (int m = 0; m < n; m++) stairwell(a, k, x0 + m * 16, z0, z1, g, floors);
        for (int f = 0; f < floors; f++) for (int m = 0; m < n; m++) flats(a, k, x0 + m * 16, z0, z1, g + f * H, f, m == n - 1);
        roof(a, k, x0, z0, x1, z1, top, n);
        garden(a, x0, z0, n, g);
        return v;
    }

    /** Caja de escalera del módulo que empieza en m: portal al norte, rellano de cuatro filas y subida hacia el sur, hasta la azotea. */
    private static void stairwell(Arch a, Look k, int m, int z0, int z1, int g, int floors) {
        Vox v = a.v;
        int s = m + 7, top = g + floors * H;
        for (int f = 0; f < floors; f++) {
            int y = g + f * H;
            v.fill(m + 6, y + 1, z0 + 1, m + 6, y + H - 1, z1 - 1, a.inner, a.seed);
            v.fill(m + 9, y + 1, z0 + 1, m + 9, y + H - 1, z1 - 1, a.inner, a.seed);
            v.fill(s, y + 1, z0 + 8, s + 1, y + H - 1, z0 + 8, a.inner, a.seed);
            if (f > 0) {
                a.stairs(s, z0 + 4, y - H, H);
                glass(a, s, y + 2, z0); glass(a, s + 1, y + 2, z0);
            }
            v.fill(s, y, z0 + 1, s + 1, y, z0 + 4, "polished_andesite");
            if (f % 3 == 1) a.rooms.lampCeil(s, y + 1, z0 + 2, H - 1);
        }
        a.stairs(s, z0 + 4, top - H, H);
        v.fill(s, top, z0 + 4, s + 1, top, z0 + 4, "smooth_stone");
        hut(a, k, s, z0 + 4, top);
        porch(a, k, s, z0, g, 2);
    }

    /** Caseta de la azotea sobre una escalera que empieza en z. */
    static void hut(Arch a, Look k, int s, int z, int top) {
        Vox v = a.v;
        v.walls(s - 1, top + 1, z - 1, s + 2, top + 3, z + 4, B.mix(k.joint), a.seed);
        a.air(s, top + 1, z, s + 1, top + 3, z + 3);
        v.fill(s - 1, top + 4, z - 1, s + 2, top + 4, z + 4, "smooth_stone_slab");
        v.door(s, top + 1, z - 1, "iron_door", N, true, false);
    }

    static final String[] ROOM = {"living", "bedroom", "living", "bedroom", "bedroom"};

    /** Los dos pisos de un módulo en una planta: cocina o salón delante, dormitorio o salón detrás. */
    private static void flats(Arch a, Look k, int m, int z0, int z1, int y, int f, boolean last) {
        Vox v = a.v;
        Rand r = a.r;
        int e = m + 14, wall = z0 + 6;
        if (!last) v.fill(m + 15, y + 1, z0 + 1, m + 15, y + H - 1, z1 - 1, a.inner, a.seed); // medianera
        v.fill(m + 1, y + 1, wall, m + 5, y + H - 1, wall, a.inner, a.seed);
        v.fill(m + 10, y + 1, wall, e, y + H - 1, wall, a.inner, a.seed);
        // delante, ventana en la cocina y balcón en el salón; detrás, al revés
        for (int side = 0; side < 2; side++) {
            int z = side == 0 ? z0 : z1, out = side == 0 ? -1 : 1, bal = side == 0 ? m + 11 : m + 2, win = side == 0 ? m + 2 : m + 11;
            for (int q = 0; q < 3; q++) for (int h = 2; h <= 3; h++) { glass(a, win + q, y + h, z); glass(a, bal + q, y + h, z); }
            if (f == 0) continue;
            v.door(bal, y + 1, z, r.pick("birch_door", "spruce_door", "birch_door"), side == 0 ? S : N, r.chance(.5), r.chance(.5));
            a.rooms.keepOpen(bal, z);
            balcony(a, k, bal - 1, bal + 3, z + out, y, side == 0);
        }
        entry(a, m + 6, y + 1, z0 + 2, E);
        entry(a, m + 9, y + 1, z0 + 2, W);
        a.innerDoor(m + 4, y + 1, wall, S);
        a.innerDoor(m + 11, y + 1, wall, S);
        a.innerDoor(m + 9, y + 1, z0 + 10, W); // aseo, tras la escalera
        v.set(m + 7, y + 2, z1, "glass_pane");
        a.rooms.furnish("bath", m + 7, z0 + 9, m + 8, z1 - 1, y + 1, H - 1);
        a.rooms.furnish("kitchen", m + 1, z0 + 1, m + 5, wall - 1, y + 1, H - 1);
        a.rooms.furnish(r.pick(ROOM), m + 1, wall + 1, m + 5, z1 - 1, y + 1, H - 1);
        a.rooms.furnish("living", m + 10, z0 + 1, e, wall - 1, y + 1, H - 1);
        a.rooms.furnish("bedroom", m + 10, wall + 1, e, z1 - 1, y + 1, H - 1);
        clear(a, m + 6, y + 1, z0 + 2, true); clear(a, m + 9, y + 1, z0 + 2, true); clear(a, m + 9, y + 1, z0 + 10, true);
        clear(a, m + 4, y + 1, wall, false); clear(a, m + 11, y + 1, wall, false);
        if (f > 0) { side(a, m + 11, y + 1, z0 + 1); side(a, m + 2, y + 1, z1 - 1); }
    }

    /** Despeja los dos lados de una puerta: camas y sofás ocupan dos bloques y a veces el segundo la tapa. */
    private static void clear(Arch a, int x, int y, int z, boolean alongX) {
        for (int k = -1; k <= 1; k += 2) side(a, alongX ? x + k : x, y, alongX ? z : z + k);
    }

    private static void side(Arch a, int cx, int y, int cz) {
        for (int h = 0; h < 2; h++) {
            var b = a.v.get(cx, y + h, cz);
            if (b == null || a.v.empty(cx, y + h, cz)) continue;
            if (b.getBlock() instanceof net.minecraft.world.level.block.BedBlock) {
                Direction o = net.minecraft.world.level.block.BedBlock.getConnectedDirection(b);
                a.v.set(cx + o.getStepX(), y + h, cz + o.getStepZ(), B.AIR);
            }
            a.v.set(cx, y + h, cz, B.AIR);
        }
    }

    /** Puerta de un piso: muchas quedaron abiertas y alguna falta. */
    static void entry(Arch a, int x, int y, int z, Direction f) {
        a.rooms.keepOpen(x, z);
        a.v.set(x, y, z, B.AIR); a.v.set(x, y + 1, z, B.AIR);
        if (a.r.chance(.85)) a.v.door(x, y, z, "spruce_door", f, a.r.chance(.55), a.r.chance(.5));
    }

    /** Balcón de un bloque entre dos columnas que suben por toda la fachada. */
    static void balcony(Arch a, Look k, int x0, int x1, int z, int y, boolean front) {
        Vox v = a.v;
        v.fill(x0, y, z, x0, y + H - 1, z, k.post);
        v.fill(x1, y, z, x1, y + H - 1, z, k.post);
        for (int x = x0 + 1; x < x1; x++) {
            v.set(x, y, z, "smooth_stone_slab[type=top]");
            v.set(x, y + 1, z, B.f(k.rail + "[open=true,half=bottom]", front ? S : N)); // abierta, la hoja queda en el borde de fuera
        }
    }

    private static void roof(Arch a, Look k, int x0, int z0, int x1, int z1, int top, int n) {
        Vox v = a.v;
        Rand r = a.r;
        a.parapet(x0, z0, x1, z1, top + 1);
        for (int m = 0; m < n; m++) { // respiraderos y antenas de televisión
            int x = x0 + m * 16;
            for (int q : new int[]{3, 12}) { v.fill(x + q, top + 1, z0 + 9, x + q + 1, top + 2, z0 + 9, k.joint); v.fill(x + q, top + 3, z0 + 9, x + q + 1, top + 3, z0 + 9, "smooth_stone_slab"); }
            if (r.chance(.6)) { int q = x + r.pick(4, 11), z = z0 + r.pick(4, 11); v.fill(q, top + 1, z, q, top + 4, z, "iron_bars"); v.set(q, top + 5, z, "lightning_rod"); }
            sapling(v, r, x + r.pick(2, 13), top + 1, z0 + r.pick(3, 11));
        }
    }

    /** Arbolillo que ha arraigado en una azotea. */
    static void sapling(Vox v, Rand r, int x, int y, int z) {
        if (r.chance(.35) || !v.empty(x, y, z) || !v.solid(x, y - 1, z)) return;
        v.set(x, y - 1, z, "rooted_dirt");
        if (r.chance(.4)) { v.set(x, y, z, "birch_sapling"); return; }
        int h = r.i(2, 4);
        v.fill(x, y, z, x, y + h - 1, z, "birch_log");
        for (int k = 0; k < 2; k++) for (int b = -1; b <= 1; b++) for (int q = -1; q <= 1; q++)
            if ((b * q == 0 || r.chance(.3)) && v.empty(x + b, y + h - 1 + k, z + q)) v.set(x + b, y + h - 1 + k, z + q, "birch_leaves[persistent=true]");
    }

    /** Jardín delantero: bancos junto a cada portal y arbustos sin podar. */
    private static void garden(Arch a, int x0, int z0, int n, int g) {
        Vox v = a.v;
        Rand r = a.r;
        for (int m = 0; m < n; m++) {
            int s = x0 + m * 16 + 7;
            for (int x : new int[]{s - 4, s - 3}) { v.set(x, g, 1, "smooth_stone"); v.set(x, g + 1, 1, "spruce_stairs[facing=south]"); }
            for (int x : new int[]{s - 6, s + 5, s + 7}) if (r.chance(.7)) {
                v.set(x, g, 2, "rooted_dirt");
                v.set(x, g + 1, 2, r.pick("oak_leaves[persistent=true]", "azalea", "birch_leaves[persistent=true]"));
            }
        }
    }

    /** Torre de dieciséis plantas con el escudo en la azotea. Dos pisos grandes por planta, a los lados de la escalera y el ascensor. */
    static Vox tower(Rand r, int w, int d, int floors) {
        int g = 1, x0 = w / 2 - 11, z0 = d / 2 - 11, x1 = x0 + 21, z1 = z0 + 21, top = g + floors * H, cx = x0 + 8, cz = z0 + 7;
        Look k = LOOKS[r.pick(0, 2, 3, 5, 6)];
        Vox v = new Vox(w, top + 19, d, g);
        Arch a = arch(v, r, k);
        shell(a, k, x0, z0, x1, z1, g, floors, H, false);
        for (int f = 0; f < floors; f++) {
            int y = g + f * H;
            v.walls(cx - 1, y + 1, cz, cx + 5, y + H - 1, cz + 6, a.inner, a.seed);
            v.fill(cx + 2, y + 1, cz + 1, cx + 2, y + H - 1, cz + 5, a.inner, a.seed);
            if (f > 0) a.stairs(cx, cz + 1, y - H, H);
            v.fill(cx, y, cz, cx + 1, y, cz + 1, "polished_andesite");
            a.air(cx, y + 1, cz, cx + 1, y + 2, cz);
            // hueco del ascensor, con la reja echada
            v.fill(cx + 3, y + 1, cz + 3, cx + 4, y + H - 1, cz + 3, a.inner, a.seed);
            if (f > 0) a.air(cx + 3, y, cz + 1, cx + 4, y, cz + 2);
            v.fill(cx + 3, y + 1, cz, cx + 4, y + 2, cz, "iron_bars");
            storey(a, k, x0, z0, x1, z1, cx, cz, y, f);
        }
        a.stairs(cx, cz + 1, top - H, H);
        v.fill(cx, top, cz, cx + 1, top, cz + 1, "smooth_stone");
        v.walls(cx - 1, top + 1, cz, cx + 5, top + 4, cz + 6, B.mix(k.panel), a.seed);
        a.air(cx, top + 1, cz + 1, cx + 4, top + 4, cz + 5);
        v.fill(cx - 1, top + 5, cz, cx + 5, top + 5, cz + 6, "smooth_stone");
        v.door(cx, top + 1, cz, "iron_door", N, true, false);
        a.parapet(x0, z0, x1, z1, top + 1);
        for (int q = 0; q < 6; q++) sapling(v, r, r.i(x0 + 2, x1 - 2), top + 1, r.pick(z0 + 3, z1 - 3));
        porch(a, k, cx, z0, g, 3);
        return v;
    }

    /** Escudo de la azotea; se pone tras el desgaste. */
    static void crest(Vox v, int w, int d, int top) {
        int cx = w / 2 - 1, z = d / 2 - 1;
        v.fill(cx - 6, top + 6, z - 1, cx + 6, v.sy - 1, z + 1, B.AIR);
        emblem(v, cx, top + 6, z);
        Finish.connect(v);
    }

    /** Una planta de la torre: rellano al norte del núcleo y un piso de cuatro salas a cada lado, más una detrás. */
    private static void storey(Arch a, Look k, int x0, int z0, int x1, int z1, int cx, int cz, int y, int f) {
        Vox v = a.v;
        Rand r = a.r;
        int l = cx - 2, q = cx + 6, m = z0 + 11;
        v.fill(l, y + 1, z0 + 1, l, y + H - 1, z1 - 1, a.inner, a.seed);
        v.fill(q, y + 1, z0 + 1, q, y + H - 1, z1 - 1, a.inner, a.seed);
        v.fill(l + 1, y, z0 + 1, q - 1, y, cz - 1, "polished_andesite");
        v.fill(cx + 2, y + 1, cz + 7, cx + 2, y + H - 1, z1 - 1, a.inner, a.seed);
        for (int x = x0 + 2; x < x1 - 1; x++) if ((x - x0) % 4 != 0 && x != l && x != q) for (int h = 2; h <= 3; h++) { if (f > 0 || x < cx - 1 || x > cx + 2) glass(a, x, y + h, z0); if (x != cx + 2) glass(a, x, y + h, z1); }
        for (int z = z0 + 2; z < z1 - 1; z++) if ((z - z0) % 4 != 0 && z != z0 + 6 && z != m && z != m + 5) for (int h = 2; h <= 3; h++) { glass(a, x0, y + h, z); glass(a, x1, y + h, z); }
        if (f > 0) for (int x : new int[]{x0 + 1, x1 - 5}) for (int s = 0; s < 2; s++) {
            int z = s == 0 ? z0 : z1;
            v.door(x + 2, y + 1, z, "birch_door", s == 0 ? S : N, r.chance(.5), false);
            a.rooms.keepOpen(x + 2, z);
            balcony(a, k, x, x + 4, s == 0 ? z - 1 : z + 1, y, s == 0);
        }
        for (int side = 0; side < 2; side++) {
            boolean west = side == 0;
            int a0 = west ? x0 + 1 : q + 1, a1 = west ? l - 1 : x1 - 1, wx = west ? l : q;
            for (int z : new int[]{z0 + 6, m, m + 5}) v.fill(a0, y + 1, z, a1, y + H - 1, z, a.inner, a.seed);
            entry(a, wx, y + 1, z0 + 3, west ? E : W);
            a.innerDoor(west ? a1 - 1 : a0 + 1, y + 1, z0 + 6, S);
            a.innerDoor(west ? a0 + 1 : a1 - 1, y + 1, m, S);
            a.innerDoor(west ? a1 - 1 : a0 + 1, y + 1, m + 5, S);
            a.innerDoor(wx, y + 1, z1 - 2, west ? W : E);
            a.rooms.furnish("living", a0, z0 + 1, a1, z0 + 5, y + 1, H - 1);
            a.rooms.furnish("bedroom", a0, z0 + 7, a1, m - 1, y + 1, H - 1);
            a.rooms.furnish("kitchen", a0, m + 1, a1, m + 4, y + 1, H - 1);
            a.rooms.furnish(r.pick(ROOM), a0, m + 6, a1, z1 - 1, y + 1, H - 1);
            a.rooms.furnish("bedroom", west ? l + 1 : cx + 3, cz + 7, west ? cx + 1 : q - 1, z1 - 1, y + 1, H - 1);
            clear(a, wx, y + 1, z0 + 3, true); clear(a, wx, y + 1, z1 - 2, true);
            clear(a, west ? a1 - 1 : a0 + 1, y + 1, z0 + 6, false);
            clear(a, west ? a0 + 1 : a1 - 1, y + 1, m, false);
            clear(a, west ? a1 - 1 : a0 + 1, y + 1, m + 5, false);
        }
        if (f > 0) for (int x : new int[]{x0 + 3, x1 - 3}) { side(a, x, y + 1, z0 + 1); side(a, x, y + 1, z1 - 1); }
    }

    private static final String[] EMBLEM = {
            "....RRR....",
            "...RRRRR...",
            ".Y..RRR..Y.",
            "YY.R...R.YY",
            "YY.......YY",
            "YY..BBB..YY",
            "YY.BBYBB.YY",
            "YY.BYYBB.YY",
            ".YY.BBB.YY.",
            ".YYYRRRYYY.",
            "..YYYRYYY.."};

    /** Escudo de la república: corona de espigas, globo y estrella, plano y mirando al norte y al sur. */
    static void emblem(Vox v, int cx, int y, int z) {
        v.fill(cx - 3, y, z, cx + 3, y, z, "iron_bars");
        for (int j = 0; j < EMBLEM.length; j++) for (int i = 0; i < 11; i++) {
            char c = EMBLEM[j].charAt(i);
            if (c != '.') v.set(cx - 5 + i, y + EMBLEM.length - j, z, c == 'R' ? "red_concrete" : c == 'Y' ? "yellow_terracotta" : "light_blue_terracotta");
            else if (i == 5) v.set(cx, y + EMBLEM.length - j, z, "iron_bars");
        }
    }
}
