package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Desguace: calles entre montañas de chatarra y pilas de coches, dos grúas con electroimán, prensa con su cinta, zona de desarme, depósito de
 * piezas de Create, nave, caseta con báscula y valla de chapa. Ocupa todo su recinto; la capa G es el suelo y se entra por el centro del norte.
 * Los claros de {@link #clearings} quedan llanos y vacíos para los vehículos que se pueden usar.
 */
public final class Junkyard {
    public static final int W = 176, D = 144, G = 1, H = 32;
    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, WE = Direction.WEST;
    private static final String[] PAINT = {"red_concrete", "white_concrete", "light_gray_concrete", "gray_concrete", "cyan_terracotta", "yellow_concrete", "blue_concrete", "green_concrete", "waxed_exposed_copper", "orange_terracotta", "waxed_weathered_copper", "brown_terracotta"};
    private static final String SCRAP = "waxed_exposed_copper*3,waxed_weathered_copper*2,brown_terracotta*3,gray_concrete*2,createdeco:industrial_iron_sheet_metal|light_gray_concrete*3,iron_block,polished_deepslate,coal_block,cyan_terracotta", TYRE = "black_wool*4,black_concrete*3,coal_block";
    private static final int[][] CLEAR = {{146, 43, 169, 65}, {6, 80, 29, 102}, {50, 115, 79, 138}, {142, 115, 169, 138}};

    /**
     * Claros llanos, sin nada encima (7 bloques de aire): {u0, v0, u1, v1} en coordenadas del plano, ambos inclusive. En el mundo,
     * {@code spot.world(u, v)} da cada esquina; el suelo es {@code spot.g} y lo que se aparque va en {@code spot.g + 1}.
     */
    public static int[][] clearings() { return java.util.Arrays.stream(CLEAR).map(int[]::clone).toArray(int[][]::new); }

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
        lot();
        stacks();
        mountains();
        press(100, 49);
        bales();
        teardown();
        depot();
        gantry(96, 123, 91);
        shed(98, 120);
        crane(72, 55, 44, 53, G + 25);
        tyreYard();
        litter();
        double ruin = FCConfig.RUIN.get();
        if (r.chance(.5 * ruin)) Finish.blast(v, r, 160, G + 5, 90, r.d(3, 4));
        Finish.settle(v, r, .5);
        Finish.last(v, r, .12 * ruin, th, false, .3, .2 * FCConfig.GREEN.get());
        fence();
        clear();
        return v;
    }

    /** La avenida de entrada y las tres calles que la cruzan: las montañas no las invaden. */
    private static boolean street(int x, int z) { return x >= 83 && x <= 93 || z >= 35 && z <= 39 || z >= 71 && z <= 76 || z >= 108 && z <= 112; }

    private void ground() {
        B.Mix dirt = B.mix("coarse_dirt*4,gravel*4,tuff,cobblestone,packed_mud"), way = B.mix("gravel*4,coarse_dirt,cobbled_deepslate,gray_concrete_powder*2"), slab = B.mix("smooth_stone*4,stone*2,gray_concrete"), oil = B.mix("black_concrete_powder*2,gray_concrete_powder*2,coarse_dirt");
        for (int x = 1; x < W - 1; x++) for (int z = 0; z < D - 1; z++) {
            boolean gate = x >= 82 && x <= 94;
            if (z < 1 && !gate) continue;
            double n = Noise.fbm(s, x * .09, z * .09), o = Noise.n2(s ^ 7, x * .16, z * .16);
            v.set(x, G, z, (o > .8 ? oil : gate && z < 22 && n < .6 ? slab : street(x, z) ? way : dirt).at(s, x, 0, z));
        }
    }

    /** Chapas de distinto color y alto sobre postes; las que faltan dejan pasar. */
    private void fence() {
        String[] tin = {"createdeco:industrial_iron_sheet_metal|light_gray_concrete", "waxed_exposed_copper", "waxed_weathered_copper", "cyan_terracotta", "light_blue_terracotta", "brown_terracotta"};
        for (int side = 0; side < 4; side++) {
            int n = side < 2 ? W - 2 : D - 2, h = 3; String t = tin[0];
            for (int k = 1; k <= n; k++) {
                int x = side < 2 ? k : side == 2 ? 1 : W - 2, z = side == 0 ? 1 : side == 1 ? D - 2 : k;
                if (side == 0 && x >= 82 && x <= 94) continue;
                if (k % 3 == 1) { t = r.pick(tin); h = r.chance(.07) ? 0 : r.i(3, 4); }
                boolean post = k % 6 == 1 || side == 0 && (x == 81 || x == 95);
                for (int y = 1; y <= (post ? 4 : h); y++) v.set(x, G + y, z, post ? "stripped_spruce_log" : t);
                if (!post && h > 0 && r.chance(.35) && v.empty(x, G + h + 1, z)) v.set(x, G + h + 1, z, "iron_bars");
            }
        }
        // arco de entrada, con el nombre en letras de chapa
        for (int x : new int[]{80, 96}) v.fill(x, G + 1, 1, x, G + 8, 1, Works.HULL);
        v.fill(80, G + 9, 1, 96, G + 9, 1, Works.HULL);
        Glyphs.put(v, r, 95, G + 10, 1, N, "AUTO", "waxed_exposed_copper", .04);
        Finish.connect(v);
    }

    /** Caseta con mostrador, oficina y aseo, y báscula para camiones en la entrada. */
    private void office() {
        int x0 = 98, x1 = 110, z0 = 5, z1 = 13, y = G + 1;
        a.slab(x0, z0, x1, z1, G); a.air(x0 + 1, y, z0 + 1, x1 - 1, G + 4, z1 - 1);
        v.walls(x0, y, z0, x1, G + 5, z1, a.wall, s);
        v.fill(x0 - 1, G + 5, z0 - 1, x1 + 1, G + 5, z1 + 1, "waxed_exposed_cut_copper_slab"); v.fill(x0 + 1, G + 5, z0 + 1, x1 - 1, G + 5, z1 - 1, "spruce_planks");
        v.fill(105, y, z0 + 1, 105, G + 4, z1 - 1, a.inner, s); a.innerDoor(105, y, 9, WE);
        for (int z = z0 + 2; z < z1 - 1; z++) if (z != 9 && z != 10) v.fill(x0, y + 1, z, x0, y + 2, z, r.chance(.5) ? "air" : "glass_pane");
        for (int x = 100; x < 104; x++) v.fill(x, y + 1, z0, x, y + 2, z0, r.chance(.5) ? "iron_bars" : "glass_pane");
        v.door(x0, y, 9, m.wood + "_door", WE, true, false); m.keepOpen(x0, 9);
        m.furnish("office", x0 + 1, z0 + 1, 104, z1 - 1, y, 4); m.furnish("living", 106, z0 + 1, x1 - 1, z1 - 1, y, 4);
        v.fill(x0 + 1, y, 9, x0 + 2, y + 1, 9, B.AIR);
        free("junkyard", 103, y, 12); free("junkyard", 108, y, 7);
        a.sign(x0 - 1, y + 2, 8, WE, "red", true, "DESGUACE", "COMPRA", "VENTA");
        m.spawner(102, y, 7, Mobs.Kind.WALKERS);
        v.fill(85, G, 8, 91, G, 19, Works.STEEL); for (int z : new int[]{8, 19}) v.fill(85, G, z, 91, G, z, "yellow_concrete");
        Works.lamp(v, 96, y, 17, 5, r.chance(.4)); Works.lamp(v, 80, y, 17, 5, r.chance(.4));
        for (int z = 52; z < D - 10; z += 36) Works.lamp(v, 81, y, z, 5, r.chance(.3));
        if (r.chance(.7)) Wrecks.park(v, r, Wrecks.scrapTruck(r, 0), 87, 8, r.pick(N, SO));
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
        if (n > 0 && r.chance(.45)) put(variant(r.pick(0, 0, 2)), x, G + n, z, along ? r.pick(E, WE) : r.pick(N, SO));
    }

    /** Coche dañado de 3x6 mirando al norte: 0 como queda, 1 volcado, 2 quemado, 3 de costado, 4 sobre borriquetas, sin ruedas ni morro. */
    private Vox variant(int kind) {
        Vox c = kind == 2 ? Wrecks.car(r, 4) : Wrecks.scrap(r);
        if (kind == 0 || kind == 2) return c;
        Vox o = new Vox(3, 5, 6, 0);
        for (int x = 0; x < 3; x++) for (int y = 1; y <= 3; y++) for (int z = 0; z < 6; z++) {
            BlockState b = c.get(x, y, z);
            if (b == null || b.isAir()) continue;
            String k = B.key(b);
            int a = x, q = y;
            if (kind == 1) { q = 4 - y; if (k.endsWith("_stairs")) b = B.set(b, "half", "top"); else if (k.endsWith("_slab")) b = B.set(b, "type", "top"); }
            else if (kind == 3) {
                a = y - 1; q = x + 1;
                if (k.endsWith("_carpet") || k.endsWith("_seat") || k.equals("barrel")) continue;
                if (k.endsWith("_stairs") || k.endsWith("_slab")) b = B.s("polished_blackstone");
            } else {
                if (k.equals("black_wool")) b = B.s("andesite_wall");
                else if (z == 0) continue;
                if (z == 1 && x == 1 && y == 1) b = B.s("create:andesite_casing|iron_block");
            }
            o.set(a, q, z, b);
            if (c.tagAt(x, y, z) != null) o.tag(a, q, z, c.tagAt(x, y, z));
        }
        return o;
    }

    /** Deja el coche con su capa 0 en la cota y, si el hueco está libre; no es utilizable ni se repara. */
    private boolean put(Vox car, int x, int y, int z, Direction f) {
        Vox c = car.facing(f);
        for (int i = 0; i < c.sx; i++) for (int j = 0; j < c.sz; j++) for (int k = 1; k < 4; k++) if (!v.in(x + i, y + k, z + j) || !v.empty(x + i, y + k, z + j)) return false;
        v.paste(c, x, y, z);
        return true;
    }

    /** Explanada de la entrada: coches en fila de todas las maneras, con algún autobús y camión. */
    private void lot() {
        for (int x = 115; x < 170; x += 5) for (int z : new int[]{4, 13}) {
            if (r.chance(.12)) { if (r.chance(.5)) tyres(x + 1, z + 2, r.i(1, 3)); else engine(x, z + 2); continue; }
            int k = r.pick(0, 0, 1, 2, 3, 4);
            if (k == 0 && r.chance(.5)) Wrecks.park(v, r, Wrecks.scrap(r), x, z, r.pick(N, SO));
            else put(variant(k), x, G, z, r.pick(N, SO));
        }
        for (int x = 116; x < 168; x += 13) {
            if (r.chance(.35)) Wrecks.park(v, r, r.chance(.5) ? Wrecks.scrapBus(r) : Wrecks.scrapTruck(r, r.i(0, 2)), x, 24, E);
            else for (int z : new int[]{23, 28}) if (put(variant(r.pick(0, 2, 4)), x, G, z, E) && r.chance(.6)) put(variant(r.pick(0, 1, 2)), x, G + 3, z, E);
        }
        m.loot(113, G + 1, 24, "junkyard"); m.loot(112, G + 1, 10, "vehicle");
        m.spawner(140, G + 1, 21, Mobs.Kind.WALKERS);
    }

    /** Calles de pilas junto a la entrada. */
    private void stacks() {
        for (int z : new int[]{4, 13, 27}) for (int x = 4; x < 78; x += 4) {
            if (r.chance(.08)) { m.loot(x + 1, G + 1, z + r.i(1, 4), "junkyard"); tyres(x, z + r.i(0, 5), r.i(1, 3)); continue; }
            pile(x, z, r.i(2, z == 13 ? 8 : 5), false);
        }
        for (int x = 6; x < 74; x += 9) if (put(variant(r.pick(0, 1, 2)), x, G, 20, E) && r.chance(.6)) put(variant(r.pick(0, 2)), x, G + 3, 20, E);
        for (int k = 0; k < 4; k++) m.loot(8 + k * 20 + r.i(6), G + 1, 11, r.pick("vehicle", "junkyard"));
        m.spawner(20, G + 1, 11, Mobs.Kind.WALKERS); m.spawner(60, G + 1, 25, Mobs.Kind.WALKERS);
    }

    /** Montaña de chatarra: el montón, coches aplastados hundidos en él y hierros que asoman. */
    private void mountain(int cx, int cz, double rad, double h, int cars, long salt) {
        heap(cx, cz, rad, h, SCRAP, salt);
        for (int k = 0; k < cars; k++) {
            int x = cx + r.i((int) (-rad * .7), (int) (rad * .7)) - 1, z = cz + r.i((int) (-rad * .7), (int) (rad * .7)) - 2, y = top(x + 1, z + 2);
            boolean along = r.chance(.5);
            if (y > G + 1) flat(x, y - (r.chance(.5) ? 1 : 0), z, along);
        }
        for (int k = 0; k < rad * 3; k++) {
            int x = cx + r.i((int) -rad, (int) rad), z = cz + r.i((int) -rad, (int) rad), y = top(x, z);
            if (y <= G + 1) continue;
            String b = r.pick("iron_bars", "create:metal_girder|iron_block", "create:piston_extension_pole[facing=up]|iron_bars", "createdeco:industrial_iron_support|iron_bars", "black_wool", "create:shaft[axis=x]|iron_bars", "create:andesite_casing|iron_block", "polished_blackstone_slab", "waxed_weathered_cut_copper_slab");
            v.set(x, y, z, b);
            if (b.contains("girder") || b.contains("extension")) v.set(x, y + 1, z, b);
        }
    }

    /** Primera celda libre sobre la columna. */
    private int top(int x, int z) {
        int y = v.sy - 1;
        while (y > G && v.empty(x, y, z)) y--;
        return y + 1;
    }

    private void mountains() {
        // {x, z, radio, alto, coches}
        int[][] big = {{19, 54, 17, 14, 30}, {39, 63, 11, 10, 12}, {35, 45, 9, 8, 8}, {63, 65, 10, 9, 10}, {60, 43, 7, 6, 5}, {78, 66, 6, 8, 4}, {76, 44, 4, 4, 2},
                {99, 68, 6, 6, 4}, {140, 68, 8, 8, 7}, {170, 56, 6, 9, 4}, {164, 92, 11, 11, 12}, {20, 107, 7, 6, 5}, {33, 80, 5, 6, 3}, {100, 104, 5, 5, 3},
                {10, 125, 11, 11, 12}, {78, 112, 5, 6, 3}, {99, 115, 3, 5, 1}, {143, 103, 8, 7, 6}, {137, 119, 7, 8, 6}};
        for (int k = 0; k < big.length; k++) mountain(big[k][0], big[k][1], big[k][2], big[k][3], big[k][4], 11 + k);
        // lomas de chatarra contra la valla, a los lados y al fondo
        for (int z = 43; z < D - 4; z += 9) for (int x : new int[]{4, W - 5}) mountain(x + r.i(-1, 1), z + r.i(-2, 2), r.d(6, 8), r.d(5, 9), 3, z * 7 + x);
        for (int x = 12; x < W - 8; x += 9) if (x < 80 || x > 96) mountain(x, D - 4, r.d(6, 8), r.d(4, 8), 2, x * 13);
        for (int z = 79; z < 100; z += 7) pile(33 + r.i(2), z, r.i(2, 5), false);
        m.loot(38, G + 1, 50, "junkyard"); m.loot(30, G + 1, 68, "industrial"); free("junkyard", 4, G + 1, 68); free("junkyard", 52, G + 1, 66);
        m.spawner(50, G + 1, 45, Mobs.Kind.WALKERS); m.spawner(10, G + 1, 69, Mobs.Kind.WALKERS);
    }

    /** Fardos de coches ya prensados, apilados en bloques. */
    private void bales() {
        for (int x = 130; x < 143; x += 3) for (int z = 44; z < 63; z += 3) {
            int n = r.i(0, 3);
            for (int k = 0; k < n; k++) cube(x, G + 1 + k * 2, z);
        }
    }

    /* ---------- piezas sueltas de Create ---------- */

    private void lay(int x, int y, int z, String b) { if (v.in(x, y, z) && v.empty(x, y, z)) v.set(x, y, z, b); }

    private void engine(int x, int z) {
        int y = G + 1;
        lay(x, y, z, "create:andesite_casing|iron_block"); lay(x + 1, y, z, r.pick("create:copper_casing|copper_block", "create:andesite_casing|iron_block"));
        lay(x, y + 1, z, "create:cogwheel[axis=y]|iron_trapdoor"); lay(x + 2, y, z, "create:shaft[axis=x]|iron_bars");
        if (r.chance(.5)) lay(x + 1, y + 1, z, "create:piston_extension_pole[facing=east]|iron_bars");
    }

    private void gears(int x, int z) {
        int y = G + 1;
        lay(x + 1, y, z + 1, "create:large_cogwheel[axis=y]|iron_trapdoor"); lay(x + 3, y, z + 2, "create:cogwheel[axis=y]|iron_trapdoor"); lay(x + 3, y, z, "create:cogwheel[axis=z]|iron_bars");
        lay(x, y, z + 3, "create:cogwheel[axis=x]|iron_bars"); lay(x + 2, y, z + 3, "create:shaft[axis=x]|iron_bars"); lay(x + 3, y, z + 3, "create:shaft[axis=x]|iron_bars");
    }

    private void axles(int x, int z) {
        for (int k = 0; k < 4; k += 2) for (int i = 0; i < 5; i++) {
            lay(x + i, G + 1, z + k, i == 0 || i == 4 ? "andesite_wall" : "create:shaft[axis=x]|iron_bars");
            if (i > 0 && i < 4 && k == 0) lay(x + i, G + 2, z + k, "create:shaft[axis=x]|iron_bars");
        }
    }

    private void tanks(int x, int z) {
        int y = G + 1;
        for (int k = 0; k < 3; k++) lay(x, y + k, z, "create:fluid_tank|cauldron");
        lay(x + 2, y, z, "create:fluid_tank|cauldron"); lay(x + 2, y, z + 1, "create:fluid_tank|cauldron");
        for (int i = 0; i < 4; i++) lay(x + i, y, z + 3, "create:fluid_pipe[east=true,west=true]|iron_bars");
        lay(x + 3, y, z + 1, "create:copper_casing|copper_block");
    }

    private void wheels(int x, int z) {
        int y = G + 1;
        lay(x, y, z, "create:flywheel[axis=z]|polished_blackstone"); lay(x + 3, y, z, r.pick("create:water_wheel[facing=up]|spruce_trapdoor", "create:flywheel[axis=y]|polished_blackstone_slab"));
        lay(x + 1, y, z + 3, "create:crushing_wheel[axis=z]|polished_deepslate"); lay(x + 4, y, z + 3, "create:turntable|polished_blackstone_slab");
        tyres(x + 4, z + 1, r.i(1, 3)); tyres(x, z + 3, r.i(1, 3));
    }

    private void casings(int x, int z) {
        String[] c = {"create:andesite_casing|iron_block", "create:copper_casing|copper_block", "create:brass_casing|cut_copper", "create:railway_casing|polished_deepslate"};
        for (int i = 0; i < 5; i += 2) for (int j = 0; j < 4; j += 2) {
            String b = r.pick(c);
            for (int k = 0; k < r.i(1, 3); k++) lay(x + i, G + 1 + k, z + j, b);
        }
    }

    /** Máquina a medio montar: bastidor de vigas, prensa sin base, depósito y caja de engranajes. */
    private void machine(int x, int z) {
        int y = G + 1;
        for (int i = 0; i < 5; i++) lay(x + i, y, z, i == 2 ? "create:gearbox[axis=y]|iron_block" : "create:andesite_casing|iron_block");
        for (int k = 1; k < 4; k++) { lay(x, y + k, z, "create:metal_girder|iron_bars"); if (k < 3) lay(x + 4, y + k, z, "create:metal_girder|iron_bars"); }
        for (int i = 1; i < 4; i++) lay(x + i, y + 3, z, "create:shaft[axis=x]|iron_bars");
        lay(x + 2, y + 2, z, "create:mechanical_press[facing=north]|piston[facing=down]");
        lay(x + 1, y, z + 2, "create:depot|smooth_stone_slab"); lay(x + 3, y, z + 2, r.pick("create:millstone|grindstone", "create:basin|cauldron", "create:mechanical_bearing[facing=up]|iron_block"));
        lay(x + 4, y, z + 2, "create:andesite_casing|iron_block"); lay(x + 4, y + 1, z + 2, "create:cogwheel[axis=y]|iron_trapdoor");
    }

    /** Cinta transportadora parada, hacia el este: n de largo entre sus dos tambores. */
    private void belt(int x, int y, int z, int n) {
        if (!B.exists("create:belt")) { v.fill(x, y, z, x + n - 1, y, z, "polished_blackstone_slab"); return; }
        for (int i = 0; i < n; i++) v.set(x + i, y, z, "create:belt[facing=east,slope=horizontal,part=" + (i == 0 ? "start" : i == n - 1 ? "end" : "middle") + "]");
    }

    private void vignette(int kind, int x, int z) {
        switch (kind) {
            case 0 -> { engine(x, z); engine(x + 1, z + 3); }
            case 1 -> gears(x, z);
            case 2 -> axles(x, z);
            case 3 -> tanks(x, z);
            case 4 -> wheels(x, z);
            default -> casings(x, z);
        }
    }

    /** Depósito de piezas: cada casilla guarda una clase, separadas por barandillas a medio caer. */
    private void depot() {
        v.fill(132, G, 78, 154, G, 105, B.mix("polished_andesite,cobblestone*2,andesite*2,gravel"), s);
        int k = 0;
        for (int z = 79; z < 100; z += 9) for (int x = 133; x < 150; x += 8, k++) {
            vignette(k % 6, x, z + 1);
            for (int i = 0; i < 6; i++) lay(x + i, G + 1, z + 6, r.chance(.85) ? "iron_bars" : "air");
            if (r.chance(.6)) free("workshop", x + 6, G + 1, z + 4);
        }
        a.sign(133, G + 1, 105, N, "white", false, "PIEZAS", "SURTIDAS");
        m.spawner(148, G + 1, 101, Mobs.Kind.SPECIAL);
    }

    /** Zona de desarme: coches sin ruedas, sus piezas al lado y máquinas a medias. */
    private void teardown() {
        for (int x = 40; x < 76; x += 11) {
            put(variant(4), x, G, 79, r.pick(N, SO));
            tyres(x + 4, 80, r.i(1, 3)); tyres(x - 1, 83, r.i(1, 2));
            engine(x, 87);
        }
        machine(41, 93); machine(64, 93); gears(53, 93); casings(73, 93); axles(41, 100); tanks(55, 100); wheels(68, 100);
        belt(49, G + 1, 104, 14);
        for (int k = 0; k < 5; k++) free(k % 2 == 0 ? "workshop" : "garage", 39 + k * 9, G + 1, 90);
        m.workshop(40, 106, 47, 106, G + 1);
        Works.lamp(v, 38, G + 1, 92, 5, r.chance(.4));
        m.spawner(60, G + 1, 89, Mobs.Kind.WALKERS); m.spawner(36, G + 1, 104, Mobs.Kind.SPECIAL);
    }

    /** Montañas de neumáticos, ejes de tren y piezas revueltas al fondo. */
    private void tyreYard() {
        heap(30, 124, 9, 7, TYRE, 4); heap(42, 134, 5, 4, TYRE, 5); heap(22, 136, 4, 3, TYRE, 6); heap(138, 131, 3, 3, TYRE, 7);
        for (int k = 0; k < 18; k++) tyres(r.i(18, 47), r.i(115, 139), r.i(1, 4));
        for (int x = 4; x < 16; x += 6) pile(x, 114, r.i(1, 4), false);
        free("junkyard", 40, G + 1, 118); free("junkyard", 15, G + 1, 136); free("vehicle", 46, G + 1, 126);
        m.spawner(38, G + 1, 116, Mobs.Kind.WALKERS); m.spawner(140, G + 1, 120, Mobs.Kind.WALKERS);
    }

    /** Lo tirado junto a las calles, siempre en grupo y pegado a la orilla. */
    private void litter() {
        for (int x = 6; x < W - 12; x += 13) for (int z : new int[]{40, 77}) {
            if (x > 74 && x < 96 || !r.chance(.55)) continue;
            vignette(r.i(6), x, z);
        }
        for (int z = 44; z < D - 8; z += 11) if (r.chance(.7)) vignette(r.i(6), r.chance(.5) ? 76 : 96, z);
        for (int k = 0; k < 160; k++) { int x = r.i(3, W - 4), z = r.i(40, D - 4); if (v.empty(x, G + 1, z) && v.solid(x, G, z) && !(x >= 82 && x <= 94)) v.set(x, G + 1, z, r.pick("iron_bars", "polished_blackstone_slab", "waxed_weathered_cut_copper_slab", "black_wool", "cauldron", "chain[axis=x]", "gray_carpet", "polished_deepslate_slab")); }
    }

    /** Los claros: suelo llano, sin nada encima y con las esquinas marcadas. */
    private void clear() {
        B.Mix floor = B.mix("gravel*3,coarse_dirt*3,packed_mud");
        for (int[] c : CLEAR) {
            v.fill(c[0], G, c[1], c[2], G, c[3], floor, s);
            v.fill(c[0], G + 1, c[1], c[2], G + 7, c[3], B.AIR);
            for (int x : new int[]{c[0], c[2]}) for (int z : new int[]{c[1], c[3]}) v.fill(x, G, z, x, G, z, "yellow_concrete");
        }
    }

    /** Prensa hidráulica: marco, cabezal a media altura, tolva y cinta con los cubos que salían. */
    private void press(int x0, int z0) {
        int x1 = x0 + 10, z1 = z0 + 8, y = G + 1;
        v.fill(x0 - 1, G, z0 - 1, x0 + 27, G, z1 + 1, B.mix("smooth_stone*3,stone,polished_andesite"), s);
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
        belt(x1 + 1, y, cz + 1, 14);
        for (int x = x1 + 1; x < x1 + 15; x += 4) for (int z : new int[]{cz, cz + 2}) v.set(x, y, z, "yellow_concrete");
        for (int k = 0; k < 6; k++) cube(x1 + r.i(16, 18), y, cz + r.i(-2, 3));
        for (int k = 0; k < 9; k++) cube(x0 + r.i(14, 26), y, z0 + r.pick(9, 11, 13, 15));
        // cabina de mando en alto, con escalera
        int bx = x0 + 12, bz = z0 - 4;
        v.fill(bx, y, bz, bx + 4, y + 2, bz + 2, Works.HULL); v.fill(bx, y + 3, bz, bx + 4, y + 7, bz + 2, "yellow_terracotta");
        v.fill(bx + 1, y + 3, bz + 1, bx + 3, y + 6, bz + 1, B.AIR); v.fill(bx + 1, y + 4, bz + 2, bx + 3, y + 5, bz + 2, "glass_pane");
        v.set(bx + 1, y + 3, bz + 1, B.f("observer", N)); m.loot(bx + 2, y + 3, bz + 1, "junkyard", Direction.UP);
        Works.flight(v, bx + 8, bz + 1, G, 3, 1, WE); v.set(bx + 5, y + 2, bz + 1, Works.STEEL); v.fill(bx + 4, y + 3, bz + 1, bx + 5, y + 4, bz + 1, B.AIR);
        m.loot(x0 + 4, y, z1 + 3, "industrial"); m.spawner(x0 + 8, y, z1 + 4, Mobs.Kind.SPECIAL);
        v.fill(x0 - 3, y, z0 + 1, x0 - 2, y + 3, z0 + 6, B.mix("orange_terracotta*3,brown_terracotta"), s); // central hidráulica
        v.set(x0 - 1, y + 1, z0 + 3, "create:fluid_pipe[east=true,west=true]|iron_bars"); v.set(x0 - 1, y + 2, z0 + 4, "create:fluid_pipe[east=true,west=true]|iron_bars");
    }

    private void cube(int x, int y, int z) {
        String p = r.pick(PAINT), q = r.pick(PAINT);
        for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) for (int k = 0; k < 2; k++) if (v.empty(x + i, y + k, z + j) && !v.empty(x + i, y + k - 1, z + j)) v.set(x + i, y + k, z + j, r.chance(.2) ? "polished_deepslate" : r.chance(.5) ? p : q);
    }

    /** Grúa de cadenas: el imán cuelga sobre la chatarra con un coche pegado. */
    private void crane(int cx, int cz, int tx, int tz, int ty) {
        int y = G + 1;
        for (int o : new int[]{-3, 2}) { v.fill(cx - 4, y, cz + o, cx + 4, y + 1, cz + o + 1, "polished_blackstone_bricks"); v.fill(cx - 3, y + 1, cz + o, cx + 3, y + 1, cz + o, "polished_deepslate"); }
        v.fill(cx - 2, y + 1, cz - 1, cx + 2, y + 1, cz + 1, Works.HULL);
        v.fill(cx - 3, y + 2, cz - 3, cx + 5, y + 2, cz + 3, "polished_deepslate");
        B.Mix body = B.mix("yellow_concrete*4,yellow_terracotta*2,orange_terracotta");
        v.fill(cx, y + 3, cz - 2, cx + 5, y + 5, cz + 2, body, s); v.fill(cx + 4, y + 3, cz - 3, cx + 5, y + 5, cz + 3, "gray_concrete"); // motor y contrapeso
        v.fill(cx - 3, y + 3, cz + 1, cx - 1, y + 6, cz + 3, body, s); v.set(cx - 2, y + 3, cz + 2, "create:black_seat|spruce_slab"); v.fill(cx - 2, y + 4, cz + 2, cx - 2, y + 5, cz + 2, B.AIR); // cabina
        v.fill(cx - 3, y + 4, cz + 1, cx - 3, y + 5, cz + 3, "glass_pane"); v.fill(cx - 2, y + 4, cz + 3, cx - 2, y + 5, cz + 3, "glass_pane");
        B.Mix beam = B.mix(Works.HULL); double x0 = cx - 2, y0 = y + 3, z0 = cz - 1;
        int n = (int) Math.ceil(Math.hypot(tx - x0, tz - z0)) + 6;
        for (int k = 0; k <= n; k++) { // pluma de celosía
            double t = (double) k / n; int x = (int) Math.round(x0 + (tx - x0) * t), q = (int) Math.round(y0 + (ty - y0) * t), z = (int) Math.round(z0 + (tz - z0) * t);
for (int w = 0; w < 2; w++) for (int h = 0; h < 5; h++) if (h % 4 == 0 || k % 6 == 0) v.set(x, q + h, z + w, "yellow_terracotta"); else if (v.empty(x, q + h, z + w)) v.set(x, q + h, z + w, "iron_bars");
        }
        Works.line(v, cx + 3, y + 6, cz, cx + 3, y + 11, cz, beam, s);
        magnet(tx, G + 16, tz, ty);
        for (int k = 0; k < 3; k++) v.set(cx - 2, y + k, cz + 4, "ladder[facing=south]"); v.set(cx - 2, y + 2, cz + 3, "polished_deepslate");
        m.loot(cx, y + 6, cz + 1, "industrial"); free("junkyard", cx + 7, y, cz + 2);
    }

    /** Electroimán colgado desde ty: bobina de cobre, plato de hierro a la altura hang y un coche entero pegado debajo. */
    private void magnet(int x, int hang, int z, int ty) {
        v.fill(x, hang + 3, z, x, ty, z, "chain[axis=y]"); v.set(x, ty, z, "yellow_terracotta");
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) {
            int q = i * i + j * j;
            if (q < 7) v.set(x + i, hang, z + j, q < 3 ? "iron_block" : "polished_deepslate");
            if (q < 3) v.set(x + i, hang + 1, z + j, q == 0 ? "iron_block" : "waxed_copper_block");
        }
        v.set(x, hang + 2, z, "create:andesite_casing|iron_block");
        put(Wrecks.car(r, 0), x - 1, hang - 4, z - 3, r.pick(N, SO));
    }

    /** Puente grúa sobre la calle de trabajo: dos castilletes, la viga, el carro y su electroimán. */
    private void gantry(int x0, int x1, int z) {
        for (int x : new int[]{x0, x1}) for (int y = 1; y <= 16; y++) for (int i = 0; i < 3; i++) for (int j = -2; j <= 2; j++) {
            boolean post = (i == 0 || i == 2) && (j == -2 || j == 2);
            if (post) v.set(x + i, G + y, z + j, "yellow_terracotta");
            else if (y % 5 == 0 && (i != 1 || j != 0)) v.set(x + i, G + y, z + j, "iron_bars");
        }
        v.fill(x0, G + 17, z - 2, x1 + 2, G + 18, z - 2, "yellow_terracotta"); v.fill(x0, G + 17, z + 2, x1 + 2, G + 18, z + 2, "yellow_terracotta");
        for (int x = x0; x <= x1 + 2; x += 4) v.fill(x, G + 18, z - 1, x, G + 18, z + 1, "iron_bars");
        int cx = (x0 + x1) / 2 + r.i(-6, 6);
        v.fill(cx - 2, G + 18, z - 2, cx + 2, G + 19, z + 2, Works.HULL);
        magnet(cx, G + 11, z, G + 17);
        for (int x = x0 + 6; x < x1 - 4; x += 7) pile(x, z - 9, r.i(1, 4), false);
        for (int x = x0 + 6; x < x1 - 4; x += 8) put(variant(r.pick(0, 1, 3)), x, G, z + 6, r.pick(N, SO));
        free("vehicle", x0 + 4, G + 1, z); free("industrial", x1 - 2, G + 1, z + 4);
        m.spawner(x0 + 16, G + 1, z + 13, Mobs.Kind.WALKERS);
    }

    private void heap(int cx, int cz, double rad, double h, String mix, long salt) {
        B.Mix k = B.mix(mix);
        for (int x = (int) (cx - rad); x <= cx + rad; x++) for (int z = (int) (cz - rad); z <= cz + rad; z++) {
            double l = Math.hypot(x - cx, z - cz) / rad, t = (1 - l) * h * (.7 + Noise.n2(s ^ salt, x * .35, z * .35) * .6);
            if (x < 2 || z < 2 || x > W - 3 || z > D - 3 || street(x, z)) continue;
            for (int y = 1; y <= t + .4; y++) if (v.empty(x, G + y, z)) v.set(x, G + y, z, k.at(s ^ salt, x, y, z)); else break;
        }
    }

    private void tyres(int x, int z, int n) { for (int k = 1; k <= n; k++) if (v.empty(x, G + k, z)) v.set(x, G + k, z, k % 2 == 0 ? "black_wool" : "black_concrete"); }

    private void free(String table, int x, int y, int z) {
        for (int k = 0; k < 4; k++) for (int dx = -k; dx <= k; dx++) for (int dz = -k; dz <= k; dz++) if (v.empty(x + dx, y, z + dz) && v.solid(x + dx, y - 1, z + dz)) { m.loot(x + dx, y, z + dz, table); return; }
    }

    /** Nave de piezas: abierta por delante, con estanterías de puertas, motores y ruedas. */
    private void shed(int x0, int z0) {
        int x1 = x0 + 32, z1 = z0 + 17, y = G + 1, h = 6;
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
        put(variant(4), x0 + 5, G, z0 - 7, r.pick(N, SO)); machine(x0 + 18, z0 - 6); free("junkyard", x1 + 3, y, z0 + 8);
        a.sign(x0 + 8, y + 3, z0 - 1, N, "white", false, "PIEZAS", "Y MOTORES");
    }
}
