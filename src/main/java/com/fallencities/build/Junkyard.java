package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/**
 * Desguace: calles entre pilas de coches aplastados, prensa con su cinta, grúa de cadenas con imán, caseta con báscula, nave de piezas,
 * montones de chatarra y neumáticos, y valla de chapa. Ocupa todo su recinto; la capa G es el suelo y se entra por el centro del norte.
 */
public final class Junkyard {
    public static final int W = 84, D = 68, G = 1, H = 28;
    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, WE = Direction.WEST;
    private static final String[] PAINT = {"red_concrete", "white_concrete", "light_gray_concrete", "gray_concrete", "cyan_terracotta", "yellow_concrete", "blue_concrete", "green_concrete", "waxed_exposed_copper", "orange_terracotta", "waxed_weathered_copper", "brown_terracotta"};
    private static final String SCRAP = "waxed_exposed_copper*3,waxed_weathered_copper*2,brown_terracotta*3,gray_concrete*2,createdeco:industrial_iron_sheet_metal|light_gray_concrete*3,iron_block,polished_deepslate,coal_block,cyan_terracotta", TYRE = "black_wool*4,black_concrete*3,coal_block";

    private final Vox v;
    private final Rand r;
    private final long s;
    private final Arch a;
    private final Rooms m;

    private Junkyard(long seed) {
        v = new Vox(W, G + H, D, G); r = new Rand(seed); s = r.next(); a = new Arch(v, r.fork(1)); m = a.rooms;
        a.style(new Arch.Pal("light_gray_concrete*4,white_terracotta*2,andesite", "brown_terracotta", "glass_pane", "smooth_stone*3,stone", "white_terracotta", "smooth_stone_slab"), Arch.F_CONCRETE[0]);
    }

    public static Vox make(long seed, Theme th) { return new Junkyard(seed).build(th); }

    private Vox build(Theme th) {
        ground();
        office();
        shed();
        press();
        rows();
        crane();
        heaps();
        double ruin = FCConfig.RUIN.get();
        if (r.chance(.5 * ruin)) Finish.blast(v, r, 77, G + 6, 60, r.d(3, 4));
        Finish.settle(v, r, .5);
        Finish.last(v, r, .15 * ruin, th, false, .3, .22 * FCConfig.GREEN.get());
        fence();
        return v;
    }

    private void ground() {
        B.Mix dirt = B.mix("coarse_dirt*5,gravel*3,rooted_dirt*2,packed_mud"), way = B.mix("gravel*4,coarse_dirt,cobbled_deepslate,gray_concrete_powder*2"), slab = B.mix("smooth_stone*4,stone*2,gray_concrete"), oil = B.mix("black_concrete_powder*2,gray_concrete_powder*2,coarse_dirt");
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            double n = Noise.fbm(s, x * .09, z * .09), o = Noise.n2(s ^ 7, x * .16, z * .16);
            boolean gate = x >= 36 && x <= 48 && z < 26, rim = x < 1 || x > W - 2 || z < 1 && !gate || z > D - 2;
            if (rim) continue;
            boolean alley = x < 35 && (z >= 11 && z <= 14 || z >= 23 && z <= 26 || z >= 35 && z <= 39) || x >= 33 && x <= 50 && z > 25 && z < 62;
            v.set(x, G, z, (o > .8 ? oil : gate && n < .6 && z < 19 ? slab : gate || alley ? way : dirt).at(s, x, 0, z));
        }
    }

    /** Chapas de distinto color y alto sobre postes; las que faltan dejan pasar. */
    private void fence() {
        String[] tin = {"createdeco:industrial_iron_sheet_metal|light_gray_concrete", "waxed_exposed_copper", "waxed_weathered_copper", "cyan_terracotta", "light_blue_terracotta", "brown_terracotta"};
        for (int side = 0; side < 4; side++) {
            int n = side < 2 ? W - 2 : D - 2, h = 3; String t = tin[0];
            for (int k = 1; k <= n; k++) {
                int x = side < 2 ? k : side == 2 ? 1 : W - 2, z = side == 0 ? 1 : side == 1 ? D - 2 : k;
                if (side == 0 && x >= 36 && x <= 48) continue;
                if (k % 3 == 1) { t = r.pick(tin); h = r.chance(.07) ? 0 : r.i(3, 4); }
                boolean post = k % 6 == 1 || side == 0 && (x == 35 || x == 49);
                for (int y = 1; y <= (post ? 4 : h); y++) v.set(x, G + y, z, post ? "stripped_spruce_log" : t);
                if (!post && h > 0 && r.chance(.35) && v.empty(x, G + h + 1, z)) v.set(x, G + h + 1, z, "iron_bars");
            }
        }
        // arco de entrada, con el nombre en letras de chapa
        for (int x : new int[]{34, 50}) v.fill(x, G + 1, 1, x, G + 8, 1, Works.HULL);
        v.fill(34, G + 9, 1, 50, G + 9, 1, Works.HULL);
        Glyphs.put(v, r, 49, G + 10, 1, N, "AUTO", "waxed_exposed_copper", .04);
        Finish.connect(v);
    }

    /** Caseta con mostrador, oficina y aseo, y báscula para camiones en la entrada. */
    private void office() {
        int x0 = 52, x1 = 64, z0 = 5, z1 = 13, y = G + 1;
        a.slab(x0, z0, x1, z1, G); a.air(x0 + 1, y, z0 + 1, x1 - 1, G + 4, z1 - 1);
        v.walls(x0, y, z0, x1, G + 5, z1, a.wall, s);
        v.fill(x0 - 1, G + 5, z0 - 1, x1 + 1, G + 5, z1 + 1, "waxed_exposed_cut_copper_slab"); v.fill(x0 + 1, G + 5, z0 + 1, x1 - 1, G + 5, z1 - 1, "spruce_planks");
        v.fill(59, y, z0 + 1, 59, G + 4, z1 - 1, a.inner, s); a.innerDoor(59, y, 9, WE);
        for (int z = z0 + 2; z < z1 - 1; z++) if (z != 9 && z != 10) v.fill(x0, y + 1, z, x0, y + 2, z, r.chance(.5) ? "air" : "glass_pane");
        for (int x = 54; x < 58; x++) v.fill(x, y + 1, z0, x, y + 2, z0, r.chance(.5) ? "iron_bars" : "glass_pane");
        v.door(x0, y, 9, m.wood + "_door", WE, true, false); m.keepOpen(x0, 9);
        m.furnish("office", x0 + 1, z0 + 1, 58, z1 - 1, y, 4); m.furnish("living", 60, z0 + 1, x1 - 1, z1 - 1, y, 4);
        v.fill(x0 + 1, y, 9, x0 + 2, y + 1, 9, B.AIR);
        free("junkyard", 57, y, 12); free("junkyard", 62, y, 7);
        a.sign(x0 - 1, y + 2, 8, WE, "red", true, "DESGUACE", "COMPRA", "VENTA");
        m.spawner(56, y, 7, Mobs.Kind.WALKERS);
        v.fill(39, G, 6, 45, G, 17, Works.STEEL); for (int z : new int[]{6, 17}) v.fill(39, G, z, 45, G, z, "yellow_concrete");
        Works.lamp(v, 50, y, 15, 5, r.chance(.4));
        if (r.chance(.7)) Wrecks.park(v, r, Wrecks.scrapTruck(r, 0), 41, 6, r.pick(N, SO));
    }

    /** Coche aplastado a un bloque de alto, con la chapa mordida. */
    private void flat(int x, int y, int z, boolean along) {
        String p = r.pick(PAINT);
        for (int i = 0; i < 3; i++) for (int j = 0; j < 6; j++) {
            boolean end = j == 0 || j == 5, wheel = i != 1 && (j == 1 || j == 4);
            String b = wheel ? "black_wool" : end && r.chance(.3) ? "air" : end && r.chance(.3) ? "iron_bars" : i != 1 && r.chance(.2) ? "gray_stained_glass" : i == 1 && r.chance(.15) ? "polished_blackstone" : p;
            if (!b.equals("air")) v.set(along ? x + j : x + i, y, along ? z + i : z + j, b);
        }
    }

    /** Pila: aplastados y, a veces, un coche entero encima. */
    private void pile(int x, int z, int n, boolean along) {
        for (int k = 0; k < n; k++) flat(x, G + 1 + k, z, along);
        if (n > 0 && r.chance(.4)) Wrecks.parkAt(v, r, Wrecks.scrap(r), x, G + n, z, along ? r.pick(E, WE) : r.pick(N, SO));
    }

    /** Tres calles de pilas a la izquierda y otra de coches enteros a la derecha. */
    private void rows() {
        for (int row = 0; row < 3; row++) {
            int z = new int[]{4, 16, 28}[row];
            for (int x = 3; x < 32; x += 4) {
                if (r.chance(.1)) { m.loot(x + 1, G + 1, z + r.i(1, 4), "junkyard"); tyres(x, z + r.i(0, 5), r.i(1, 3)); continue; }
                pile(x, z, r.i(2, 7), false);
            }
        }
        for (int k = 0; k < 4; k++) m.loot(r.i(4, 32), G + 1, new int[]{12, 24, 36, 13}[k], r.pick("vehicle", "junkyard"));
        m.spawner(8, G + 1, 13, Mobs.Kind.WALKERS); m.spawner(24, G + 1, 25, Mobs.Kind.WALKERS);
        for (int x = 67; x < 80; x += 4) for (int z : new int[]{4, 12, 20}) if (r.chance(.8)) Wrecks.park(v, r, Wrecks.scrap(r), x, z, r.pick(N, SO));
        if (r.chance(.8)) Wrecks.park(v, r, Wrecks.scrapBus(r), 54, 17, E);
        if (r.chance(.7)) pile(53, 22, 3, true);
        m.loot(61, G + 1, 24, "junkyard");
    }

    /** Prensa hidráulica: marco, cabezal a media altura, tolva y cinta con los cubos que salían. */
    private void press() {
        int x0 = 6, x1 = 16, z0 = 45, z1 = 53, y = G + 1;
        v.fill(x0 - 1, G, z0 - 1, 33, G, z1 + 1, B.mix("smooth_stone*3,stone,polished_andesite"), s);
        for (int x : new int[]{x0, x1 - 1}) for (int z : new int[]{z0, z1 - 1}) v.fill(x, y, z, x + 1, y + 11, z + 1, "yellow_terracotta");
        v.fill(x0, y + 10, z0, x1, y + 12, z1, B.mix("yellow_terracotta*6,orange_terracotta"), s);
        v.fill(x0 + 2, y + 13, z0 + 2, x1 - 2, y + 13, z1 - 2, Works.STEEL);
        for (int x : new int[]{x0 + 4, x1 - 4}) for (int z : new int[]{z0 + 3, z1 - 3}) v.fill(x, y + 6, z, x, y + 9, z, "create:shaft[axis=y]|iron_bars");
        v.fill(x0 + 2, y + 5, z0 + 1, x1 - 2, y + 5, z1 - 1, "polished_deepslate"); v.fill(x0 + 2, y + 6, z0 + 2, x1 - 2, y + 6, z1 - 2, Works.HULL);
        v.fill(x0 + 2, y, z0, x1 - 2, y, z1, "polished_deepslate"); // yunque y lo que quedó dentro
        v.fill(x0 + 2, y + 1, z0, x1 - 2, y + 2, z0, Works.STEEL); v.fill(x0 + 2, y + 1, z1, x1 - 2, y + 2, z1, Works.STEEL);
        for (int k = 0; k < 2; k++) flat(x0 + 2, y + 1 + k, z0 + 3, true);
        // cinta de salida
        int cz = z0 + 3;
        for (int x = x1 + 1; x < 31; x++) { for (int z = cz; z <= cz + 2; z++) v.set(x, y, z, z == cz + 1 ? "polished_blackstone" : x % 4 == 0 ? "yellow_concrete" : "polished_deepslate"); }
        for (int k = 0; k < 6; k++) { int x = r.i(x1 + 2, 28); cube(x, y + 1, cz + 1); }
        for (int k = 0; k < 9; k++) cube(r.i(20, 32), y, r.pick(54, 56, 58, 60, 42));
        // cabina de mando en alto, con escalera
        int bx = 18, bz = 41;
        v.fill(bx, y, bz, bx + 4, y + 2, bz + 2, Works.HULL); v.fill(bx, y + 3, bz, bx + 4, y + 7, bz + 2, "yellow_terracotta");
        v.fill(bx + 1, y + 3, bz + 1, bx + 3, y + 6, bz + 1, B.AIR); v.fill(bx + 1, y + 4, bz + 2, bx + 3, y + 5, bz + 2, "glass_pane");
        v.set(bx + 1, y + 3, bz + 1, B.f("observer", N)); m.loot(bx + 2, y + 3, bz + 1, "junkyard", Direction.UP);
        Works.flight(v, bx + 8, bz + 1, G, 3, 1, WE); v.set(bx + 5, y + 2, bz + 1, Works.STEEL); v.fill(bx + 4, y + 3, bz + 1, bx + 5, y + 4, bz + 1, B.AIR);
        m.loot(10, y, 56, "industrial"); m.spawner(14, y, 57, Mobs.Kind.SPECIAL);
        v.fill(3, y, 46, 4, y + 3, 51, B.mix("orange_terracotta*3,brown_terracotta"), s); // central hidráulica
        v.set(5, y + 1, 48, "create:fluid_pipe[east=true,west=true]|iron_bars"); v.set(5, y + 2, 49, "create:fluid_pipe[east=true,west=true]|iron_bars");
    }

    private void cube(int x, int y, int z) {
        String p = r.pick(PAINT), q = r.pick(PAINT);
        for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) for (int k = 0; k < 2; k++) if (v.empty(x + i, y + k, z + j) && !v.empty(x + i, y + k - 1, z + j)) v.set(x + i, y + k, z + j, r.chance(.2) ? "polished_deepslate" : r.chance(.5) ? p : q);
    }

    /** Grúa de cadenas: el imán cuelga sobre la chatarra con un coche pegado. */
    private void crane() {
        int cx = 58, cz = 38, y = G + 1, tx = 42, tz = 33, ty = G + 22;
        for (int o : new int[]{-3, 2}) { v.fill(cx - 4, y, cz + o, cx + 4, y + 1, cz + o + 1, "polished_blackstone_bricks"); v.fill(cx - 3, y + 1, cz + o, cx + 3, y + 1, cz + o, "polished_deepslate"); }
        v.fill(cx - 2, y + 1, cz - 1, cx + 2, y + 1, cz + 1, Works.HULL);
        v.fill(cx - 3, y + 2, cz - 3, cx + 5, y + 2, cz + 3, "polished_deepslate");
        B.Mix body = B.mix("yellow_concrete*4,yellow_terracotta*2,orange_terracotta");
        v.fill(cx, y + 3, cz - 2, cx + 5, y + 5, cz + 2, body, s); v.fill(cx + 4, y + 3, cz - 3, cx + 5, y + 5, cz + 3, "gray_concrete"); // motor y contrapeso
        v.fill(cx - 3, y + 3, cz + 1, cx - 1, y + 6, cz + 3, body, s); v.set(cx - 2, y + 3, cz + 2, "create:black_seat|spruce_slab"); v.fill(cx - 2, y + 4, cz + 2, cx - 2, y + 5, cz + 2, B.AIR); // cabina
        v.fill(cx - 3, y + 4, cz + 1, cx - 3, y + 5, cz + 3, "glass_pane"); v.fill(cx - 2, y + 4, cz + 3, cx - 2, y + 5, cz + 3, "glass_pane");
        B.Mix beam = B.mix(Works.HULL); double x0 = cx - 2, y0 = y + 3, z0 = cz - 1;
        int n = 26;
        for (int k = 0; k <= n; k++) { // pluma de celosía
            double t = (double) k / n; int x = (int) Math.round(x0 + (tx - x0) * t), q = (int) Math.round(y0 + (ty - y0) * t), z = (int) Math.round(z0 + (tz - z0) * t);
for (int w = 0; w < 2; w++) for (int h = 0; h < 5; h++) if (h % 4 == 0 || k % 6 == 0) v.set(x, q + h, z + w, "yellow_terracotta"); else if (v.empty(x, q + h, z + w)) v.set(x, q + h, z + w, "iron_bars");
        }
        Works.line(v, cx + 3, y + 6, cz, cx + 3, y + 11, cz, beam, s);
        int hang = G + r.i(9, 12);
        v.fill(tx, hang, tz, tx, ty, tz, "chain[axis=y]"); v.set(tx, ty, tz, "yellow_terracotta");
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) if (i * i + j * j < 7) { v.set(tx + i, hang, tz + j, i * i + j * j < 3 ? "iron_block" : "polished_deepslate"); }
        v.set(tx, hang + 1, tz, "polished_deepslate");
        flat(tx - 1, hang - 1, tz - 3, false);
        if (r.chance(.6)) for (int k = 0; k < 4; k++) v.set(tx - 1 + r.i(3), hang - 2, tz - 2 + r.i(4), r.pick("iron_bars", "chain", "waxed_exposed_copper"));
        for (int k = 0; k < 3; k++) v.set(cx - 2, y + k, cz + 4, "ladder[facing=south]"); v.set(cx - 2, y + 2, cz + 3, "polished_deepslate");
        m.loot(cx, y + 6, cz + 1, "industrial"); m.loot(cx + 7, y, cz + 2, "junkyard");
    }

    private void heap(int cx, int cz, double rad, double h, String mix, long salt) {
        B.Mix k = B.mix(mix);
        for (int x = (int) (cx - rad); x <= cx + rad; x++) for (int z = (int) (cz - rad); z <= cz + rad; z++) {
            double l = Math.hypot(x - cx, z - cz) / rad, t = (1 - l) * h * (.7 + Noise.n2(s ^ salt, x * .35, z * .35) * .6);
            if (x < 2 || z < 2 || x > W - 3 || z > D - 3) continue;
            for (int y = 1; y <= t + .4; y++) if (v.empty(x, G + y, z)) v.set(x, G + y, z, k.at(s ^ salt, x, y, z)); else break;
        }
    }

    private void tyres(int x, int z, int n) { for (int k = 1; k <= n; k++) if (v.empty(x, G + k, z)) v.set(x, G + k, z, k % 2 == 0 ? "black_wool" : "black_concrete"); }

    private void heaps() {
        heap(42, 34, 6, 4.5, SCRAP, 1);
        heap(74, 38, 7.5, 7, SCRAP, 2);
        heap(67, 44, 4, 3, SCRAP, 3);
        heap(38, 60, 6, 5, TYRE, 4);
        heap(46, 63, 3.5, 3, TYRE, 5);
        for (int k = 0; k < 9; k++) tyres(r.i(34, 52), r.i(55, 65), r.i(1, 4));
        for (int k = 0; k < 40; k++) { int x = r.i(3, W - 4), z = r.i(27, D - 4); if (v.empty(x, G + 1, z) && v.solid(x, G, z) && !(x > 47 && x < 54)) v.set(x, G + 1, z, r.pick("iron_bars", "polished_blackstone_slab", "waxed_weathered_cut_copper_slab", "black_wool", "cauldron", "chain[axis=x]", "gray_carpet", "polished_deepslate_slab")); }
        for (int k = 0; k < 3; k++) if (r.chance(.7)) pile(new int[]{70, 76, 72}[k], new int[]{28, 27, 46}[k] - (k == 2 ? 0 : 1), r.i(1, 4), false);
        free("junkyard", 80, G + 1, 34); free("junkyard", 36, G + 1, 41); free("junkyard", 52, G + 1, 62);
        m.spawner(66, G + 1, 33, Mobs.Kind.WALKERS); m.spawner(48, G + 1, 57, Mobs.Kind.WALKERS);
    }

    private void free(String table, int x, int y, int z) {
        for (int k = 0; k < 4; k++) for (int dx = -k; dx <= k; dx++) for (int dz = -k; dz <= k; dz++) if (v.empty(x + dx, y, z + dz) && v.solid(x + dx, y - 1, z + dz)) { m.loot(x + dx, y, z + dz, table); return; }
    }

    /** Nave de piezas: abierta por delante, con estanterías de puertas, motores y ruedas. */
    private void shed() {
        int x0 = 56, x1 = 80, z0 = 51, z1 = 64, y = G + 1, h = 6;
        v.fill(x0, G, z0, x1, G, z1, B.mix("smooth_stone*4,stone,cobblestone"), s);
        B.Mix tin = B.mix("createdeco:industrial_iron_sheet_metal|light_gray_concrete*5,waxed_exposed_copper*2,waxed_weathered_copper");
        v.walls(x0, y, z0, x1, y + h, z1, tin, s); v.fill(x0 + 1, y, z0 + 1, x1 - 1, y + h, z1 - 1, B.AIR);
        for (int z = z0 - 1; z <= z1; z++) for (int x = x0; x <= x1; x++) v.set(x, y + h + 1 + (z - z0 + 1) / 7, z, x % 7 == 3 && r.chance(.6) ? "glass" : tin.at(s, x, 99, z).is(B.s("waxed_exposed_copper").getBlock()) ? "waxed_exposed_copper" : "gray_concrete");
        for (int x = x0; x <= x1; x++) for (int q = y + h; q < y + h + 3; q++) if (v.empty(x, q, z1)) v.set(x, q, z1, "gray_concrete");
        for (int q = y + h + 1; q < y + h + 3; q++) for (int z = z0; z <= z1; z++) for (int x : new int[]{x0, x1}) if (v.empty(x, q, z) && (z - z0 + 1) / 7 > q - y - h - 1) v.set(x, q, z, "gray_concrete");
        for (int x = x0 + 1; x < x1; x++) if ((x - x0) % 8 != 0) v.fill(x, y, z0, x, y + h - 2, z0, B.AIR);
        for (int x = x0 + 3; x < x1 - 2; x += 5) for (int z = z0 + 4; z < z1 - 1; z++) { // estanterías
            if (z == z0 + 8) continue;
            for (int k = 0; k < 2; k++) {
                int q = y + k * 2;
                if (k > 0) v.set(x, q - 1, z, "spruce_slab[type=top]");
                double t = r.d();
                if (t < .13) m.loot(x, q, z, r.pick("junkyard", "junkyard", "garage", "workshop")); else if (t < .75) v.set(x, q, z, r.pick("black_wool", "iron_trapdoor", "create:andesite_casing|iron_block", "create:fluid_tank|cauldron", "piston[facing=up]", "polished_blackstone_slab", "create:cogwheel[axis=y]|iron_bars", "chain[axis=x]"));
            }
        }
        m.workshop(x0 + 1, z1 - 1, x1 - 1, z1 - 1, y);
        m.spawner(x0 + 11, y, z0 + 2, Mobs.Kind.SPECIAL);
        Works.lamp(v, x1 - 1, y, z0 + 2, 0, r.chance(.5));
        if (r.chance(.8)) Wrecks.park(v, r, Wrecks.scrap(r), x0 + 5, z0 - 7, r.pick(N, SO));
        a.sign(x0 + 8, y + 3, z0 - 1, N, "white", false, "PIEZAS", "Y MOTORES");
    }
}
