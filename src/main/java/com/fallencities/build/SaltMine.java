package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Mina de sal como la de Wieliczka. Plano de 120x120 con el frente al norte; alturas sobre el suelo de la capilla.
 * El pozo está en el centro: baja a la galería alta (+14), que sale al balcón de la capilla, y sigue hasta la baja (0), con el lago, las estatuas y dos cámaras en labor.
 */
public final class SaltMine {
    public static final int SIDE = 120, G = 12, SY = 47, UP = 14, SHAFT = 13, HEAD = 25;
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    /** Capilla: u, v y pared. */
    private static final int U0 = 82, U1 = 106, V0 = 30, V1 = 89, TOP = 26;

    private final Vox v = new Vox(SIDE, SY, SIDE, G);
    private final Rand r;
    private final long s;
    private final Rooms m;

    private SaltMine(long seed) { s = seed; r = new Rand(seed ^ 0x5A17); m = new Rooms(v, r); m.wood = "spruce"; m.color = "brown"; }

    /** Todo lo de abajo. rise = del suelo de la capilla a la superficie. */
    public static Vox below(long seed, int rise) { return new SaltMine(seed).build(rise); }

    private BlockState salt(int x, int y, int z) { return SaltKit.salt(s, x, y, z, x < 71 && z > 73 ? .42 : x > 78 && y < 14 ? .1 : 0); }

    private void set(int x, int y, int z, String b) { v.set(x, y + G, z, b); }
    private void set(int x, int y, int z, BlockState b) { v.set(x, y + G, z, b); }
    private void fill(int x0, int y0, int z0, int x1, int y1, int z1, String b) { v.fill(x0, y0 + G, z0, x1, y1 + G, z1, b); }
    private void air(int x0, int y0, int z0, int x1, int y1, int z1) { v.fill(x0, y0 + G, z0, x1, y1 + G, z1, B.AIR); }
    private boolean free(int x, int y, int z) { return v.empty(x, y + G, z); }

    private Vox build(int rise) {
        SaltKit.Rock floor = (x, y, z) -> B.mix("andesite*4,polished_andesite*2,diorite*2,tuff").at(s, x, y, z);
        lake();
        room(35, 75, 69, 98, 10); // sala de las estatuas
        dig(24, 20, 12, 11, 9, 1); dig(57, 21, 12, 10, 9, 2);
        carve();
        // galería baja
        way(floor, 56, 60, 43, 60, 0, true); way(floor, 50, 60, 50, 77, 0, false); way(floor, 60, 56, 60, 28, 0, true); way(floor, 48, 20, 34, 20, 0, true); way(floor, 24, 28, 24, 46, 0, false);
        way(floor, 65, 60, 81, 60, 0, true); way(floor, 66, 80, 81, 80, 0, false);
        // galería alta
        way(floor, 65, 62, 70, 62, UP, false); way(floor, 70, 64, 70, 20, UP, true); way(floor, 68, 22, 96, 22, UP, true); way(floor, 94, 20, 94, 29, UP, false);
        cabin();
        v.fill(54, 0, 54, 66, SY - 1, 66, (BlockState) null);
        SaltKit.shell(v, 3, (x, y, z) -> salt(x, y - G, z), (x, y, z) -> x > 53 && x < 67 && z > 53 && z < 67);
        shaft(v, 54, 54, G, rise, s);
        chapel(); statues(); bridge(); works();
        Finish.connect(v);
        return v;
    }

    private void way(SaltKit.Rock f, int x0, int z0, int x1, int z1, int y, boolean rails) { SaltKit.gallery(v, r, s, x0, z0, x1, z1, y + G, rails, f); }

    /* ---------- pozo ---------- */

    /** Suelo de cada esquina de la escalera: 3 por lado, y lo justo para cuadrar con la galería alta y con la superficie. */
    private static int[] corners(int rise) {
        int a = (UP + 2) / 3, b = (rise - UP + 2) / 3; int[] h = new int[a + b + 1];
        for (int k = 1; k < h.length; k++) h[k] = k <= a ? Math.min(UP, k * 3) : Math.min(rise, UP + (k - a) * 3);
        return h;
    }

    /** Esquina en la que acaba arriba: 0 suroeste, 1 sureste, 2 noreste, 3 noroeste. */
    static int last(int rise) { return corners(rise).length - 1 & 3; }

    /** Pozo de 7x7 con escalera de madera pegada a las paredes. (x0,z0) = esquina del forro de roca; o = capa del suelo de la capilla en ese volumen. */
    static void shaft(Vox v, int x0, int z0, int o, int rise, long s) {
        for (int y = Math.max(0, o - 4); y < v.sy && y - o <= rise; y++) for (int i = 0; i < SHAFT; i++) for (int j = 0; j < SHAFT; j++) {
            int e = Math.min(Math.min(i, SHAFT - 1 - i), Math.min(j, SHAFT - 1 - j)), h = y - o; BlockState b;
            if (e < 2 || h < -1) b = SaltKit.salt(s, i, h, j);
            else if (e == 2) { boolean corner = (i == 2 || i == 10) && (j == 2 || j == 10); b = corner ? B.s(SaltKit.POST) : h % 6 == 5 ? B.s(SaltKit.POST + "[axis=" + (i == 2 || i == 10 ? "z" : "x") + "]") : (i + j) % 4 == 2 ? B.s(SaltKit.POST) : B.mix("spruce_planks*6,stripped_oak_wood").at(s, i, h, j); }
            else b = h <= 0 ? B.mix("spruce_planks*4,andesite").at(s, i, h, j) : B.AIR;
            if (e < 2 && v.get(x0 + i, y, z0 + j) != null) continue; // ya hay roca o una galería
            v.set(x0 + i, y, z0 + j, b);
        }
        // salidas: tres abajo y una arriba
        for (int h = 1; h <= 4; h++) for (int q = 0; q < 3; q++) {
            for (int t = 5; t <= 7; t++) { v.set(x0 + q, o + h, z0 + t, B.AIR); v.set(x0 + 12 - q, o + h, z0 + t, B.AIR); v.set(x0 + t, o + h, z0 + q, B.AIR); }
            if (UP + h + o < v.sy) for (int t = 7; t <= 9; t++) v.set(x0 + 12 - q, o + UP + h, z0 + t, B.AIR);
        }
        for (int q = 0; q < 3; q++) for (int t = 5; t <= 9; t++) {
            if (t < 8) { v.set(x0 + q, o, z0 + t, "polished_andesite"); v.set(x0 + 12 - q, o, z0 + t, "polished_andesite"); v.set(x0 + t, o, z0 + q, "polished_andesite"); }
            if (t > 6) v.set(x0 + 12 - q, o + UP, z0 + t, "polished_andesite");
        }
        int[] c = corners(rise);
        int[][] at = {{3, 8}, {8, 8}, {8, 3}, {3, 3}}; Direction[] go = {E, N, W, S};
        for (int k = 0; k < c.length; k++) {
            int[] a = at[k & 3];
            if (k > 0) for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) v.set(x0 + a[0] + i, o + c[k], z0 + a[1] + j, "spruce_planks");
            if (k % 2 == 0 && c[k] + 4 < rise) v.set(x0 + (a[0] == 3 ? 3 : 9), o + c[k] + 3, z0 + (a[1] == 3 ? 3 : 9), k % 4 == 0 ? "lantern" : "cobweb");
            if (k % 4 == 0 && c[k] + 4 < rise) v.set(x0 + (a[0] == 3 ? 3 : 9), o + c[k] + 2, z0 + (a[1] == 3 ? 3 : 9), "spruce_fence");
            if (k == c.length - 1) break;
            Direction d = go[k & 3]; int up = c[k + 1] - c[k];
            for (int q = 0; q < 3; q++) for (int i = 0; i < 2; i++) {
                int x = d == E ? 5 + q : d == W ? 7 - q : (k & 3) == 1 ? 8 + i : 3 + i, z = d == N ? 7 - q : d == S ? 5 + q : (k & 3) == 0 ? 8 + i : 3 + i, y = o + c[k] + Math.min(q + 1, up);
                v.set(x0 + x, y, z0 + z, q < up ? B.f("spruce_stairs", d) : B.s("spruce_planks"));
                if (q < up && v.empty(x0 + x, y - 1, z0 + z)) v.set(x0 + x, y - 1, z0 + z, B.set(B.f("spruce_stairs", d.getOpposite()), "half", "top"));
                boolean in = d == E ? z == 8 : d == N ? x == 8 : d == W ? z == 4 : x == 4;
                if (in) { int fx = x + (d == N ? -1 : d == S ? 1 : 0), fz = z + (d == E ? -1 : d == W ? 1 : 0); v.set(x0 + fx, y, z0 + fz, SaltKit.POST); v.set(x0 + fx, y + 1, z0 + fz, "spruce_fence"); }
            }
        }
        // cable y jaula del montacargas, parada abajo
        for (int h = 6; h <= rise + 3; h++) if (o + h < v.sy && o + h >= 0) v.set(x0 + 6, o + h, z0 + 6, "chain[axis=y]");
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            v.set(x0 + 6 + i, o + 1, z0 + 6 + j, "spruce_slab"); v.set(x0 + 6 + i, o + 5, z0 + 6 + j, "createdeco:industrial_iron_sheet_metal|iron_block");
            if (i != 0 && j != 0) v.fill(x0 + 6 + i, o + 2, z0 + 6 + j, x0 + 6 + i, o + 4, z0 + 6 + j, "createdeco:industrial_iron_bars|iron_bars");
        }
    }

    /** El tramo del pozo por encima de {@link #below}. */
    public static Vox shaft(long seed, int rise) {
        int from = SY - G; Vox v = new Vox(SHAFT, Math.max(1, rise - from + 1), SHAFT, 0);
        shaft(v, 0, 0, -from, rise, seed);
        Finish.connect(v);
        return v;
    }

    /** Castillete, casa del torno y un montón de sal. Capa g = suelo. */
    public static Vox head(long seed, int rise) {
        Rand r = new Rand(seed ^ 0x4EAD); Vox v = new Vox(HEAD, 24, HEAD, 1); int c = 12, g = 1;
        for (int x = 0; x < HEAD; x++) for (int z = 0; z < HEAD; z++) {
            int e = Math.max(Math.abs(x - c), Math.abs(z - c));
            if (e == 4 || e == 5) v.set(x, g, z, "polished_andesite");
            else if (e > 5 && e < 10 && Noise.n2(seed, x / 3., z / 3.) < .62) v.set(x, g, z, B.mix("coarse_dirt*4,andesite*2,diorite,cobblestone*2").at(seed, x, 0, z));
        }
        // barandilla del brocal, abierta en la esquina por la que se sale
        int q = last(rise);
        for (int x = c - 4; x <= c + 4; x++) for (int z = c - 4; z <= c + 4; z++) {
            if (Math.max(Math.abs(x - c), Math.abs(z - c)) != 4) continue;
            boolean open = (q == 0 || q == 3 ? x <= c - 2 : x >= c + 2) && (q < 2 ? z >= c + 2 : z <= c - 2);
            if (!open) v.set(x, g + 1, z, "spruce_fence");
        }
        // cuatro patas inclinadas, cruces y plataforma de las poleas
        String log = SaltKit.POST;
        for (int h = 1; h <= 15; h++) { int o = 5 - h / 5; for (int a = -1; a <= 1; a += 2) for (int b = -1; b <= 1; b += 2) { v.set(c + a * o, g + h, c + b * o, log); if (h % 5 == 0) v.set(c + a * (o + 1), g + h, c + b * (o + 1), log); } }
        for (int h : new int[]{5, 10, 15}) { int o = 5 - h / 5; for (int i = -o; i <= o; i++) for (int a = -1; a <= 1; a += 2) { v.set(c + i, g + h, c + a * o, log + "[axis=x]"); v.set(c + a * o, g + h, c + i, log + "[axis=z]"); } }
        for (int h = 6; h < 15; h++) { int o = 5 - h / 5, w = 2 * o - 1, t = (h - 6) % 5, i = -o + 1 + t * w / 5; for (int a = -1; a <= 1; a += 2) { for (int u = i; u <= Math.min(o - 1, i + (w + 4) / 5); u++) for (int f = -1; f <= 1; f += 2) { v.set(c + a * o, g + h, c + f * u, "spruce_fence"); v.set(c + f * u, g + h, c + a * o, "spruce_fence"); } } }
        v.fill(c - 3, g + 16, c - 3, c + 3, g + 16, c + 3, "spruce_planks"); v.fill(c - 1, g + 16, c - 1, c + 1, g + 16, c + 1, B.AIR);
        for (int i = -1; i <= 1; i += 2) { // dos poleas de radios
            for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) { double d = Math.hypot(a, b); if (d > 1.6 && d < 2.6) v.set(c + i, g + 19 + b, c + a, "createdeco:industrial_iron_hull|polished_deepslate"); else if (a == 0 || b == 0) v.set(c + i, g + 19 + b, c + a, a == 0 && b == 0 ? "iron_block" : "createdeco:industrial_iron_bars|iron_bars"); }
            v.fill(c + 2 * i, g + 17, c, c + 2 * i, g + 19, c, log); v.fill(c + 3 * i, g + 17, c - 3, c + 3 * i, g + 17, c + 3, "spruce_fence");
        }
        for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) { int h = g + 23 - Math.abs(i) / 2; if (h < 24) v.set(c + i, h, c + j, "spruce_slab[type=" + (i % 2 == 0 ? "bottom" : "top") + "]"); }
        for (int a = -1; a <= 1; a += 2) for (int b = -1; b <= 1; b += 2) v.fill(c + a * 3, g + 17, c + b * 3, c + a * 3, g + 21, c + b * 3, log);
        v.fill(c, g + 5, c, c, g + 21, c, "chain[axis=y]"); v.fill(c - 1, g + 22, c, c + 1, g + 22, c, log + "[axis=x]");
        // casa del torno, detrás, con el tirante del castillete y el cable que entra por el tejado
        B.Mix wall = B.mix("spruce_planks*5,stripped_oak_wood*2,dark_oak_planks");
        int z0 = 18, z1 = 24, x0 = 7, x1 = 17;
        v.fill(x0, g, z0, x1, g, z1, "polished_andesite"); v.walls(x0, g + 1, z0, x1, g + 4, z1, wall, seed);
        for (int x : new int[]{x0, x1}) for (int z : new int[]{z0, z1}) v.fill(x, g + 1, z, x, g + 4, z, log);
        for (int k = 0; k <= 3; k++) for (int x = x0; x <= x1; x++) { v.set(x, g + 5 + k, z0 + k, "dark_oak_stairs[facing=south]"); v.set(x, g + 5 + k, z1 - k, "dark_oak_stairs[facing=north]"); if (x == x0 || x == x1) v.fill(x, g + 5, z0 + k + 1, x, g + 4 + Math.min(k + 1, 3), z1 - k - 1, wall, seed); }
        v.fill(x0, g + 8, 21, x1, g + 8, 21, "dark_oak_slab");
        v.fill(x0 + 1, g + 5, z0 + 1, x1 - 1, g + 5, z1 - 1, B.AIR);
        v.door(9, g + 1, z0, "spruce_door", N, true, false);
        for (int x : new int[]{12, 13, 15}) v.set(x, g + 2, z0, "glass_pane"); v.fill(x0, g + 2, 20, x0, g + 2, 22, "glass_pane"); v.set(x1, g + 2, 21, "glass_pane");
        for (int x = 11; x <= 13; x++) for (int h = 1; h <= 3; h++) v.set(x, g + h, 22, h == 2 && x == 12 ? "stripped_oak_log[axis=x]" : x == 12 ? "stripped_oak_log[axis=x]" : "create:andesite_casing|iron_block"); // tambor
        v.set(10, g + 2, 22, "create:hand_crank[facing=west]|lever[face=wall,facing=west]");
        Rooms m = new Rooms(v, r); m.wood = "spruce"; m.loot(16, g + 1, 19, "salt_mine", W); m.loot(16, g + 1, 23, "workshop", N); m.table(8, g + 1, 23); v.set(8, g + 2, 23, "lantern");
        // sal amontonada, vía y vagoneta
        SaltKit.heap(v, seed, 20, g + 1, 5, 3, B.mix("calcite*3,diorite*2,white_concrete")); SaltKit.heap(v, seed ^ 1, 4, g + 1, 19, 2, B.mix("calcite*2,diorite*3"));
        for (int z = 1; z <= 7; z++) v.set(12, g + 1, z, z == 4 ? "air" : "rail[shape=north_south]"); SaltKit.cart(v, 12, g + 1, 2);
        v.set(3, g + 1, 4, "spruce_fence"); v.set(3, g + 2, 4, "spruce_fence"); v.set(3, g + 3, 4, "lantern"); v.set(5, g + 1, 8, "create:cardboard_block|composter"); m.loot(5, g + 1, 9, "salt_mine");
        Finish.connect(v);
        return v;
    }

    /* ---------- huecos ---------- */

    /** Sala de paredes irregulares. */
    private void room(int x0, int z0, int x1, int z1, int top) {
        double cx = (x0 + x1) / 2., cz = (z0 + z1) / 2., a = (x1 - x0) / 2., b = (z1 - z0) / 2.;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            double d = Math.pow(Math.abs(x - cx) / a, 2.6) + Math.pow(Math.abs(z - cz) / b, 2.6) + (Noise.fbm(s ^ 21, x / 5., z / 5.) - .5) * .5;
            if (d > .92) continue;
            int h = (int) Math.round(Math.min(top, 4 + (.92 - d) * 14) + (Noise.n2(s ^ 22, x / 4., z / 4.) - .5) * 2);
            set(x, 0, z, B.mix("polished_andesite*5,andesite*2,polished_diorite").at(s, x, 0, z));
            air(x, 1, z, x, Math.max(3, h), z);
        }
    }

    /** Cámara en excavación: paredes a escalones, como quedan al sacar bloques. */
    private void dig(int cx, int cz, int a, int b, int top, int k) {
        for (int x = cx - a; x <= cx + a; x++) for (int z = cz - b; z <= cz + b; z++) {
            int bx = Math.floorDiv(x, 3), bz = Math.floorDiv(z, 3);
            double d = Math.max(Math.abs(bx * 3 + 1 - cx) / (double) a, Math.abs(bz * 3 + 1 - cz) / (double) b), q = Rand.at(s ^ k, bx, bz);
            if (d > .98 || d > .7 && q < .3) continue;
            int lo = d > .55 && q > .82 ? 2 : d > .55 && q > .68 ? 1 : 0, h = d > .7 ? 4 + (int) (q * 4) : top - (q < .3 ? 1 : 0);
            for (int y = -1; y <= lo; y++) set(x, y, z, salt(x, y, z));
            air(x, lo + 1, z, x, h, z);
        }
    }

    private boolean water(int x, int z) { double d = Math.pow((x - 27) / 17.5, 2) + Math.pow((z - 60) / 16.5, 2) + (Noise.fbm(s ^ 31, x / 6., z / 6.) - .5) * .5; return d < .72; }

    private void lake() {
        for (int x = 8; x <= 46; x++) for (int z = 42; z <= 78; z++) {
            double n = (Noise.fbm(s ^ 31, x / 6., z / 6.) - .5) * .5, d = Math.pow((x - 27) / 17.5, 2) + Math.pow((z - 60) / 16.5, 2) + n;
            if (d > 1) continue;
            int top = (int) Math.round(4 + Math.sqrt(1 - Math.max(0, d)) * 11 + (Noise.n2(s ^ 32, x / 3.5, z / 3.5) - .5) * 3);
            if (d < .72) {
                int bed = -2 - (int) Math.round((.72 - Math.max(0, d)) * 7);
                for (int y = bed - 2; y <= bed; y++) set(x, y, z, y == bed && Rand.at(s ^ 33, x, z) < .07 ? B.s("sea_lantern") : B.mix("calcite*3,diorite*2,prismarine").at(s, x, y, z));
                fill(x, bed + 1, z, x, -1, z, "water"); air(x, 0, z, x, top, z);
            } else {
                for (int y = -3; y <= 0; y++) set(x, y, z, salt(x, y, z));
                air(x, 1, z, x, top, z);
            }
        }
    }

    /** Hueco de la capilla: techo casi plano y paredes con entrantes. */
    private void carve() {
        for (int x = U0 - 2; x <= U1 + 3; x++) for (int z = V0; z <= V1; z++) {
            int top = (int) Math.round(TOP + (Noise.fbm(s ^ 41, x / 9., z / 9.) - .5) * 4 - Math.max(0, 3 - Math.min(x - U0, U1 - x)) * .7);
            int e = x < U0 ? U0 - x : x > U1 ? x - U1 : 0;
            if (e == 0) { set(x, 0, z, floor(x, z)); air(x, 1, z, x, top, z); continue; }
            if (x > U1 && e < 3 && z > 53 && z < 87 && (z - 54) % 6 < 4) { air(x, 16, z, x, 24, z); continue; } // nichos altos con luz azul
            if (e == 1) for (int y = 2; y < 14; y++) if (Noise.n3(s ^ 42, x < U0 ? 0 : 9, y / 3., z / 5.) > .66) set(x, y, z, B.AIR);
        }
    }

    private BlockState floor(int x, int z) {
        int a = x - U0, b = z - V0, e = Math.min(a, U1 - x);
        if (e == 4 || e == 5) return B.s(e == 4 ? "polished_diorite" : "polished_deepslate");
        int p = Math.floorMod(a + b, 8), q = Math.floorMod(a - b, 8);
        return B.s(p == 0 && q == 0 ? "smooth_quartz" : p == 0 || q == 0 ? "polished_diorite" : "polished_andesite");
    }

    /* ---------- capilla ---------- */

    private void chapel() {
        int cx = (U0 + U1) / 2;
        // balcón de entrada y escalinata doble, una a cada lado
        for (int x = U0; x <= U1; x++) for (int z = V0; z <= V0 + 5; z++) for (int y = 0; y <= UP; y++) set(x, y, z, y == UP ? B.s((x + z & 1) == 0 ? "polished_andesite" : "polished_diorite") : salt(x, y, z));
        for (int side = 0; side < 2; side++) for (int k = 0; k < 17; k++) {
            int z = V0 + 6 + k, y = k < 7 ? UP - k : k < 10 ? UP - 7 : UP - 7 - (k - 10);
            boolean flat = k >= 7 && k < 10;
            for (int i = 0; i < 5; i++) {
                int x = side == 0 ? U0 + i : U1 - i;
                for (int h = 0; h < y; h++) set(x, h, z, i == 4 ? h == 0 || h == y - 1 ? B.s("polished_andesite") : B.mix("polished_diorite*3,diorite*2,calcite").at(s, x, h, z) : salt(x, h, z));
                if (i == 4) { set(x, y, z, "polished_andesite"); set(x, y + 1, z, k == 0 || k == 8 || k == 16 ? "polished_diorite" : "diorite_wall"); if (k == 8 || k == 16) set(x, y + 2, z, "lantern"); }
                else set(x, y, z, flat ? B.s("polished_diorite") : B.f("polished_andesite_stairs", N));
            }
        }
        for (int x = U0 + 4; x <= U1 - 4; x++) { set(x, UP + 1, V0 + 5, (x - U0) % 4 == 0 ? "polished_diorite" : "diorite_wall"); if ((x - U0) % 8 == 0) set(x, UP + 2, V0 + 5, "lantern"); }
        // gruta bajo el balcón: arco con un minero
        for (int x = cx - 3; x <= cx + 3; x++) for (int z = V0 + 2; z <= V0 + 5; z++) { int h = 9 - (Math.abs(x - cx) == 3 ? 2 : Math.abs(x - cx) == 2 ? 1 : 0); air(x, 1, z, x, h, z); }
        for (int x : new int[]{cx - 4, cx + 4}) { fill(x, 1, V0 + 6, x, 8, V0 + 6, "quartz_pillar"); set(x, 9, V0 + 6, "chiseled_quartz_block"); set(x, 1, V0 + 7, "white_candle[candles=3,lit=true]"); }
        for (int x = cx - 5; x <= cx + 5; x++) set(x, 10, V0 + 6, x == cx ? "chiseled_quartz_block" : "smooth_quartz");
        fill(cx - 2, 1, V0 + 2, cx + 2, 1, V0 + 4, "polished_andesite"); SaltStatues.put(v, 1, cx, 2 + G, V0 + 3, S); set(cx - 3, 1, V0 + 3, "ochre_froglight"); set(cx + 3, 1, V0 + 3, "ochre_froglight");
        // forro de madera inclinado en lo alto de la pared oeste
        for (int z = 38; z <= 84; z++) {
            boolean rib = z % 4 == 2;
            for (int y = 15; y <= TOP + 3; y++) {
                int o = (y - 15) / 3;
                if (free(U0 + o, y, z) || !free(U0 + o, y - 1, z)) for (int i = -2; i <= o + (rib ? 1 : 0); i++) { if (y > 22 && v.solid(U0 + i, y + G, z) || !v.empty(U0 + i, y + G, z)) continue; set(U0 + i, y, z, i == o + 1 ? "stripped_oak_log" : i < o ? "spruce_planks" : "spruce_planks"); }
            }
            for (int i = 0; i <= 1; i++) if (z > 53) set(U0 + i, i == 0 ? 13 : 14, z, salt(U0 + i, 13, z));
            if (z > 53) { set(U0, 14, z, salt(U0, 14, z)); if (rib) set(U0 + 1, 13, z, POST); }
        }
        // pilares de la pared este con luz azul detrás
        for (int z = 54; z < 87; z++) {
            int k = (z - 54) % 6;
            if (k < 4) { for (int x = U1 + 1; x <= U1 + 2; x++) set(x, 15, z, "polished_andesite"); if (k == 0 || k == 3) for (int y = 16; y <= 23; y++) set(U1 + 2, y, z, y % 3 == 1 ? "sea_lantern" : "light_blue_stained_glass"); else set(U1 + 1, 16, z, "soul_lantern"); }
            else for (int y = 1; y <= 25; y++) if (y > 14 && free(U1, y, z)) set(U1, y, z, salt(U1, y, z));
            set(U1, 14, z, "polished_andesite"); set(U1, 13, z, "andesite_stairs[facing=east,half=top]");
        }
        // relieves y hornacinas
        SaltStatues.relief(v, s, SaltStatues.SUPPER, U0 - 1, 3 + G, 78, E);
        SaltStatues.relief(v, s, SaltStatues.MINERS, U1 + 1, 3 + G, 55, W);
        SaltStatues.relief(v, s, SaltStatues.NATIVITY, U1 + 1, 3 + G, 73, W);
        niche(U1, 88 - 17, 1, W); niche(U0, 57, 4, E);
        for (int z = 58; z <= 62; z++) for (int y = 1; y <= 6; y++) if (z == 58 || z == 62 || y == 6 || y == 5 && (z == 59 || z == 61)) { set(U0 - 1, y, z, "polished_andesite"); air(U0, y, z, U0, y, z); } else air(U0 - 1, y, z, U0, y, z);
        for (int z = 78; z <= 82; z++) for (int y = 1; y <= 6; y++) if (z == 78 || z == 82 || y == 6) { set(U0 - 1, y, z, "polished_andesite"); air(U0, y, z, U0, y, z); } else air(U0 - 1, y, z, U0, y, z);
        altar(cx);
        for (int[] q : new int[][]{{cx, 50, 9, 4}, {cx, 68, 9, 4}, {cx - 7, 59, 13, 2}, {cx + 7, 59, 13, 2}, {cx - 6, 77, 13, 2}, {cx + 6, 77, 13, 2}}) {
            int top = TOP + 4; while (!free(q[0], top, q[1])) top--;
            SaltStatues.chandelier(v, q[0], top + G, q[2] + G, q[1], q[3]);
        }
        for (int z = 56; z <= 76; z += 5) for (int i = -1; i <= 1; i += 2) { set(cx + i * 6, 1, z, "polished_diorite_slab"); set(cx + i * 6, 1, z, "diorite_wall"); set(cx + i * 6, 2, z, "white_candle[candles=" + (1 + r.i(4)) + ",lit=" + r.chance(.7) + "]"); }
        m.loot(U0 + 6, 1 + G, 37, "salt_mine", S); m.loot(U1 - 6, 1 + G, 37, "church", S);
    }

    private static final String POST = SaltKit.POST;

    /** Hornacina con arco, luz y estatua. (x,z) = celda de la capilla pegada a la pared. */
    private void niche(int x, int z, int pose, Direction f) {
        int o = -f.getStepX();
        for (int i = -2; i <= 2; i++) for (int k = 0; k <= 5; k++) for (int y = 1; y <= 10; y++) {
            boolean in = Math.abs(i) < 2 && k < 5 && y < 10 - (Math.abs(i) == 1 ? 1 : 0) || k == 0;
            if (k == 5 || !in) { if (k == 1 || v.empty(x + o * k, y + G, z + i) || v.get(x + o * k, y + G, z + i) == null) set(x + o * k, y, z + i, k == 1 ? "polished_andesite" : "andesite"); }
            else set(x + o * k, y, z + i, B.AIR);
        }
        for (int k = 1; k < 5; k++) for (int i = -1; i <= 1; i++) set(x + o * k, 1, z + i, k == 4 && i == 0 ? "ochre_froglight" : "polished_diorite");
        SaltStatues.put(v, pose, x + o * 2, 2 + G, z, f);
        set(x, 1, z, "white_candle[candles=4,lit=true]");
    }

    private void altar(int cx) {
        for (int x = U0 + 3; x <= U1 - 3; x++) for (int z = V1 - 6; z <= V1; z++) { int e = z - V1 + 6; set(x, 1, z, e == 0 ? B.f("smooth_quartz_stairs", S) : B.s("smooth_quartz")); if (e > 1 && Math.abs(x - cx) < 7) set(x, 2, z, e == 2 ? B.f("smooth_quartz_stairs", S) : B.s("polished_diorite")); }
        // retablo de dos cuerpos
        for (int x = cx - 7; x <= cx + 7; x++) for (int y = 3; y <= 17; y++) {
            int d = Math.abs(x - cx);
            boolean col = d == 7 || d == 4;
            if (y > 13 && d > 10 - (y - 13) * 2) continue;
            set(x, y, V1, y == 8 || y == 13 ? "smooth_quartz" : col ? "quartz_pillar" : "andesite");
            if (y == 8 || y == 13) set(x, y, V1 - 1, "quartz_stairs[half=top,facing=south]");
            else if (col && y < 13) set(x, y, V1 - 1, y == 3 || y == 9 ? "chiseled_quartz_block" : y == 7 || y == 12 ? "quartz_stairs[half=top,facing=south]" : "quartz_pillar");
            if (y > 13 && d == 10 - (y - 13) * 2 || y == 17 && d < 2) set(x, y, V1 - 1, "smooth_quartz");
        }
        for (int d = -1; d <= 1; d += 2) { // santos laterales y luces
            for (int y = 9; y <= 12; y++) set(cx + d * 5, y, V1, y == 12 ? "ochre_froglight" : "tuff");
            for (int y = 3; y <= 7; y++) for (int i = 5; i <= 6; i++) set(cx + d * i, y, V1, y == 7 ? "polished_andesite" : "tuff");
            set(cx + d * 5, 3, V1 - 1, "polished_diorite"); set(cx + d * 5, 4, V1 - 1, "diorite_wall"); set(cx + d * 5, 5, V1 - 1, "polished_diorite"); set(cx + d * 5, 6, V1 - 1, "smooth_quartz_slab"); set(cx + d * 6, 3, V1 - 1, "white_candle[candles=3,lit=true]");
        }
        fill(cx - 2, 9, V1, cx + 2, 12, V1, "white_stained_glass"); fill(cx - 2, 9, V1 + 1, cx + 2, 12, V1 + 1, "ochre_froglight"); fill(cx - 3, 8, V1 + 2, cx + 3, 13, V1 + 2, "andesite");
        fill(cx, 9, V1 - 1, cx, 12, V1 - 1, "polished_deepslate_wall"); set(cx - 1, 11, V1 - 1, "polished_deepslate_wall"); set(cx + 1, 11, V1 - 1, "polished_deepslate_wall"); // cruz
        fill(cx - 2, 3, V1, cx + 2, 7, V1, "tuff"); SaltStatues.put(v, 4, cx, 3 + G, V1 - 1, N);
        // mesa y candelabros
        fill(cx - 2, 3, V1 - 4, cx + 2, 3, V1 - 4, "chiseled_quartz_block"); for (int i = -3; i <= 3; i++) set(cx + i, 4, V1 - 4, Math.abs(i) == 3 ? "air" : "smooth_quartz_slab");
        for (int i = -6; i <= 6; i += 12) { fill(cx + i, 3, V1 - 3, cx + i, 5, V1 - 3, "diorite_wall"); set(cx + i, 6, V1 - 3, "white_candle[candles=4,lit=true]"); }
        for (int d = -1; d <= 1; d += 2) for (int z = V1 - 5; z <= V1 - 1; z++) set(cx + d * 8, 2, z, z == V1 - 5 ? "polished_diorite" : "diorite_wall");
    }

    /* ---------- estatuas ---------- */

    /** Sala con un banco curvo iluminado; detrás, sobre escombro, los mineros. */
    private void statues() {
        boolean[][] p = new boolean[SIDE][SIDE];
        for (int x = 34; x < 70; x++) for (int z = 74; z < 99; z++) {
            boolean in = Math.hypot(x - 50, z - 76) < 3 || seg(x, z, 50, 74, 51, 86) < 4.4 || Math.hypot(x - 53, z - 87) < 6.2 || seg(x, z, 54, 86, 68, 80) < 3.4;
            p[x][z] = in && Math.hypot(x - 45.5, z - 84) > 3.6;
        }
        for (int x = 35; x < 69; x++) for (int z = 75; z < 98; z++) {
            if (!v.empty(x, G + 1, z) || v.get(x, G + 1, z) == null) continue;
            if (p[x][z]) { set(x, 0, z, B.mix("polished_deepslate*2,deepslate_tiles*3,polished_andesite*2,deepslate_bricks").at(s, x, 0, z)); continue; }
            boolean edge = false;
            for (Direction d : Direction.Plane.HORIZONTAL) edge |= p[x + d.getStepX()][z + d.getStepZ()];
            if (edge) { set(x, 1, z, Math.floorMod(x + z, 2) == 0 ? "pearlescent_froglight" : "polished_blackstone"); set(x, 2, z, "dark_oak_slab"); continue; }
            set(x, 1, z, B.mix("andesite*3,tuff*2,diorite*2,cobblestone").at(s, x, 1, z));
            if (Rand.at(s ^ 51, x, z) < .3) set(x, 2, z, r.pick("andesite_slab", "diorite_slab", "cobblestone_slab", "tuff_slab"));
        }
        stand(3, 45, 84, E); stand(0, 48, 94, N); stand(2, 63, 88, W);
        int z = 97; while (z > 90 && !(free(56, 3, z) && v.get(56, G + 3, z) != null)) z--;
        SaltStatues.bust(v, 56, 2 + G, z, N);
        for (int[] q : new int[][]{{43, 87}, {61, 91}, {51, 95}, {60, 93}}) if (free(q[0], 2, q[1])) { set(q[0], 1, q[1], "shroomlight"); air(q[0], 2, q[1], q[0], 2, q[1]); }
        // puntales inclinados y una escalera de mano apoyada, como en la sala de verdad
        for (int k = 0; k < 7; k++) { if (free(62 + k / 3, 2 + k, 93 - k / 4)) set(62 + k / 3, 2 + k, 93 - k / 4, POST); if (free(40, 2 + k, 80)) set(40, 2 + k, 80, POST); }
        m.loot(47, 2 + G, 90, "salt_mine", N);
        int top = 11; while (top > 5 && !free(53, top, 86)) top--; set(53, top, 86, "lantern[hanging=true]");
    }

    private void stand(int pose, int x, int z, Direction f) {
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) if (free(x + i, 2, z + j) || Math.abs(i) + Math.abs(j) < 3 && v.get(x + i, 2 + G, z + j) != null && !B.key(v.get(x + i, 2 + G, z + j)).equals("dark_oak_slab")) air(x + i, 2, z + j, x + i, 8, z + j);
        SaltStatues.put(v, pose, x, 2 + G, z, f);
    }

    private static double seg(double x, double z, double ax, double az, double bx, double bz) { double dx = bx - ax, dz = bz - az, t = Math.max(0, Math.min(1, ((x - ax) * dx + (z - az) * dz) / (dx * dx + dz * dz))); return Math.hypot(x - ax - dx * t, z - az - dz * t); }

    /* ---------- lago ---------- */

    private void bridge() {
        for (int x = 11; x <= 45; x++) for (int i = -1; i <= 1; i++) plank(x, 60 + i, i != 0, x % 5 == 0);
        for (int z = 44; z <= 58; z++) for (int i = -1; i <= 1; i++) plank(24 + i, z, i != 0, z % 5 == 0);
        // templete en el cruce
        for (int x = 20; x <= 28; x++) for (int z = 56; z <= 64; z++) { set(x, 0, z, "spruce_planks"); boolean e = x == 20 || x == 28 || z == 56 || z == 64, way = Math.abs(z - 60) < 2 || Math.abs(x - 24) < 2 && z == 56; if (e && !way) set(x, 1, z, "spruce_fence"); else air(x, 1, z, x, 2, z); }
        for (int x = 20; x <= 28; x += 8) for (int z = 56; z <= 64; z += 8) { fill(x, 1, z, x, 4, z, POST); fill(x, -5, z, x, -1, z, POST); }
        for (int k = 0; k < 5; k++) for (int x = 19 + k; x <= 29 - k; x++) for (int z = 55 + k; z <= 65 - k; z++) if (Math.max(Math.abs(x - 24), Math.abs(z - 60)) == 5 - k && free(x, 5 + k, z)) set(x, 5 + k, z, k == 4 ? "spruce_planks" : "spruce_slab[type=" + (k % 2 == 0 ? "bottom" : "top") + "]");
        set(24, 8, 60, "spruce_planks"); set(24, 7, 60, "lantern[hanging=true]");
        // barca y cristales de sal en la orilla
        for (int k = 0; k < 60; k++) { int x = r.i(9, 45), z = r.i(43, 77); if (water(x, z) || !free(x, 1, z) || v.get(x, 1 + G, z) == null || Math.abs(z - 60) < 3 || Math.abs(x - 24) < 3) continue; set(x, 1, z, r.pick("calcite", "quartz_block", "diorite")); if (r.chance(.4)) set(x, 2, z, r.pick("diorite_wall", "calcite", "end_rod[facing=up]")); }
        var b = new net.minecraft.nbt.CompoundTag(); b.putString("id", "minecraft:boat"); b.putString("Type", "spruce"); v.ents.add(new Vox.Ent(32.5, G + .1, 64.5, b));
        m.loot(27, 1 + G, 63, "salt_mine", N);
    }

    private void plank(int x, int z, boolean side, boolean post) {
        if (v.get(x, 1 + G, z) == null || !free(x, 1, z)) return;
        boolean w = water(x, z); set(x, 0, z, w ? "spruce_planks" : "polished_andesite");
        if (!w) return;
        if (side) { set(x, 1, z, "spruce_fence"); if (post) { fill(x, -6, z, x, -1, z, POST); if ((x + z) % 2 == 0) set(x, 2, z, "lantern"); } }
    }

    /* ---------- cámaras en labor, cuarto de los mineros y mobs ---------- */

    private void works() {
        SaltKit.crib(v, 17, 1 + G, 14, 9 + G); SaltKit.crib(v, 28, 1 + G, 24, 9 + G); SaltKit.crib(v, 50, 1 + G, 25, 9 + G); SaltKit.crib(v, 63, 1 + G, 13, 9 + G);
        for (int[] c : new int[][]{{24, 20}, {57, 21}}) {
            B.Mix q = B.mix("calcite*3,diorite*3,andesite");
            SaltKit.heap(v, s ^ c[0], c[0] + 5, 1 + G, c[1] - 6, 3, q); SaltKit.heap(v, s ^ c[0] + 1, c[0] - 7, 1 + G, c[1] + 4, 2.4, q);
            for (int k = 0; k < 9; k++) { int x = c[0] + r.i(-9, 9), z = c[1] + r.i(-8, 8); if (Math.abs(z - 20) < 2 || Math.abs(x - 60) < 2 || Math.abs(x - 24) < 2 || !free(x, 1, z) || free(x, 0, z)) continue; if (k < 4) { set(x, 1, z, "polished_diorite"); if (r.chance(.4)) set(x, 2, z, "polished_diorite"); } else if (k < 7) m.loot(x, 1 + G, z, k == 6 ? "mine_deep" : "salt_mine"); else set(x, 1, z, r.pick("grindstone[face=floor]", "tnt", "stonecutter")); }
            // andamio contra el frente
            for (int i = 0; i < 4; i++) for (int h = 1; h <= 4; h++) if (free(c[0] + 1 + i, h, c[1] - 7)) set(c[0] + 1 + i, h, c[1] - 7, "scaffolding[distance=0,bottom=false]");
            m.spawner(c[0] + 4, 1 + G, c[1] + 4, Mobs.Kind.SEWER);
            for (int x : new int[]{c[0] - 4, c[0] + 5}) { int h = 10; while (h > 3 && !free(x, h, c[1])) h--; set(x, h, c[1], "chain[axis=y]"); set(x, h - 1, c[1], "lantern[hanging=true]"); }
        }
        // torno de caballos: eje y brazos de madera
        fill(57, 1, 17, 57, 8, 17, "stripped_oak_log"); for (int i = -3; i <= 3; i++) if (i != 0) { if (free(57 + i, 3, 17)) set(57 + i, 3, 17, "stripped_oak_log[axis=x]"); if (free(57, 3, 17 + i)) set(57, 3, 17 + i, "stripped_oak_log[axis=z]"); }
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) if (Math.hypot(i, j) > 1.6 && Math.hypot(i, j) < 2.6 && free(57 + i, 7, 17 + j)) set(57 + i, 7, 17 + j, "spruce_planks"); else if ((i == 0 || j == 0) && free(57 + i, 7, 17 + j)) set(57 + i, 7, 17 + j, "stripped_oak_log[axis=" + (i == 0 ? "z" : "x") + "]");
        for (int[] c : new int[][]{{60, 1, 40}, {74, 1, 60}, {40, 1, 20}, {70, UP + 1, 33}, {82, UP + 1, 22}}) { set(c[0], c[1], c[2], "rail[shape=" + (c[0] == 60 || c[0] == 70 ? "north_south" : "east_west") + "]"); SaltKit.cart(v, c[0], c[1] + G, c[2]); }
        SaltKit.tub(v, 58, 1 + G, 34, false, "diorite"); SaltKit.tub(v, 72, UP + 1 + G, 52, false, "calcite");
        m.spawner(62, 1 + G, 46, Mobs.Kind.WALKERS); m.spawner(52, 1 + G, 68, Mobs.Kind.SEWER); m.spawner(86, UP + 1 + G, 24, Mobs.Kind.WALKERS);
        m.loot(62, 1 + G, 34, "salt_mine"); m.loot(44, 1 + G, 22, "mine"); m.loot(72, UP + 1 + G, 28, "salt_mine"); m.loot(76, 1 + G, 78, "salt_mine");
    }

    /** Dormitorio y comedor junto a la galería alta. */
    private void cabin() {
        int x0 = 55, x1 = 66, z0 = 36, z1 = 46, y = UP;
        for (int x = x0 - 1; x <= x1 + 1; x++) for (int z = z0 - 1; z <= z1 + 1; z++) for (int h = 0; h <= 6; h++) {
            boolean in = x >= x0 && x <= x1 && z >= z0 && z <= z1 && h > 0 && h < 6;
            if (x > x1 && in) continue;
            set(x, y + h, z, in ? B.AIR : h == 0 || h == 6 ? B.s("spruce_planks") : B.s((x + z) % 4 == 0 ? POST : "spruce_planks"));
        }
        fill(67, y + 1, z0, 67, y + 5, z1, "spruce_planks"); air(67, y + 1, 41, 67, y + 3, 42); set(67, y, 41, "spruce_planks"); set(67, y, 42, "spruce_planks");
        for (int z = z0; z <= z0 + 6; z += 3) { m.bed(x0, y + 1 + G, z, W); set(x0, y + 1, z + 1, "spruce_slab"); }
        for (int x = 59; x <= 63; x++) { m.table(x, y + 1 + G, 41); if (x % 2 == 1) { m.chair(x, y + 1 + G, 40, S); m.chair(x, y + 1 + G, 42, N); } }
        set(60, y + 2, 41, "candle[candles=2,lit=true]"); set(63, y + 2, 41, "flower_pot");
        for (int x = 58; x <= 64; x += 2) { set(x, y + 1, z0, "spruce_trapdoor[facing=south,open=true]"); set(x, y + 2, z0, "tripwire_hook[facing=south]"); }
        m.loot(x0, y + 1 + G, z1, "salt_mine", N); m.loot(65, y + 1 + G, z0, "kitchen", S); m.loot(60, y + 1 + G, z1, "salt_mine", N); set(62, y + 1, z1, "furnace[facing=north]"); set(63, y + 1, z1, "crafting_table"); set(61, y + 5, 41, "lantern[hanging=true]"); set(57, y + 5, 45, "cobweb");
    }

    /** Todo junto, para verlo suelto: g = suelo de la capilla. */
    public static Vox make(long seed, Theme t) {
        int rise = 40 + (int) (Math.abs(seed) % 9); Vox a = below(seed, rise), v = new Vox(SIDE, G + rise + 24, SIDE, G);
        v.paste(a, 0, 0, 0); v.paste(shaft(seed, rise), 54, SY, 54); v.paste(head(seed, rise), 48, G + rise - 1, 48);
        for (int x = 0; x < SIDE; x++) for (int z = 0; z < SIDE; z++) for (int y = SY; y <= G + rise; y++) if (v.get(x, y, z) == null) v.set(x, y, z, y == G + rise ? "grass_block" : "stone");
        return v;
    }
}
