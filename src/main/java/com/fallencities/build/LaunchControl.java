package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Centro de control de la estación de lanzamiento. Edificio de tres plantas con la gran sala de control al sur, a doble altura y con un ventanal inclinado hacia las
 * plataformas; búnker en el sótano; dos parabólicas, una caída; aparcamiento, jardín con un cohete de exposición y reloj de cuenta atrás. La capa G es el suelo
 * del recinto. También dibuja las piezas sueltas del recinto: puerta, contenedores y tuberías.
 */
public final class LaunchControl {
    public static final int W = 84, D = 74, G = 12, H = 50;
    /** Piezas sueltas del recinto que coloca LaunchGen: puerta, patio de contenedores y tuberías sobre caballetes, con su u en el plano. */
    public static final int GATE_U = 92, GATE_W = 56, GATE_D = 15, YARD_W = 13, YARD_D = 26, PIPE_U = 76, PIPE_W = 72, PIPE_D = 4;
    public static final String FENCE = Works.BAR, POST = "nether_brick_fence", ASPHALT = "gray_concrete*18,gray_concrete_powder*2,cyan_terracotta";

    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, WE = Direction.WEST;
    /** Edificio: fachadas, alto de planta, escalera, sala de control (paredes laterales, pared norte y techo) y suelo del sótano. */
    private static final int X0 = 24, X1 = 75, Z0 = 27, Z1 = 57, R = 6, ST = 50, RX0 = 29, RX1 = 70, RZ = 38, TOP = G + 3 * R, HIGH = G + 23, CELLAR = G - R;
    private static final String SKIN = "white_concrete", RIB = "light_gray_concrete", DARK = "gray_concrete", ROOF = "gray_concrete", IN = "white_concrete",
            PAVE = "smooth_stone*10,polished_andesite*2,andesite", BUNK = "light_gray_concrete", GLASS = "gray_stained_glass", VIEW = "light_blue_stained_glass", STEEL = "create:industrial_iron_block|iron_block", LAMP = "createdeco:yellow_iron_lamp[facing=%s,lit=%s]|lantern";
    /** Mapa de la pantalla mural, de norte a sur y de oeste a este. */
    private static final String[] WORLD = {
            ".....####..###..........#####...",
            ".##########.#..#################",
            ".....#####.....#############....",
            ".....####......######.######.#..",
            ".......##.....#######.##.##.....",
            ".........###...#####.....####...",
            ".........####....###.......##...",
            "..........###....##.#.....####..",
            "..........##.....#.........##...",
            "..........#....................."};

    private final Vox v;
    private final Rand r;
    private final long s;
    private final Rooms m;
    /** Puertas puestas: x, y, z y si se cruzan de norte a sur. */
    private final java.util.List<int[]> doors = new java.util.ArrayList<>();

    private LaunchControl(long seed, int w, int h, int d, int g) { v = new Vox(w, g + h, d, g); r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); m.mess = .5; }

    public static Vox make(long seed, Theme th) { return new LaunchControl(seed, W, H, D, G).build(th); }

    private Vox build(Theme th) {
        ground(th);
        shell();
        cellar();
        stairs();
        lower();
        upper();
        control();
        roof();
        grounds(th);
        double ruin = FCConfig.RUIN.get();
        java.util.List<int[]> free = new java.util.ArrayList<>();
        for (int[] d : doors) for (int k = -2; k <= 2; k++) for (int y = d[1]; y < d[1] + 2; y++) { int x = d[0] + (d[3] == 0 ? k : 0), z = d[2] + (d[3] == 1 ? k : 0); if (k != 0 && v.empty(x, y, z)) free.add(new int[]{x, y, z}); }
        if (r.chance(.75 * ruin)) Finish.blast(v, r, X1 - 2, TOP - 2, Z0 + 1, r.d(3, 4.5)); // la esquina noreste, lejos de la escalera y de la sala
        Finish.settle(v, r, .4);
        stains();
        Finish.last(v, r, .28 * ruin, th, true, .2, .2 * FCConfig.GREEN.get());
        for (int[] c : free) v.set(c[0], c[1], c[2], B.AIR); // los escombros no cierran puertas
        for (int f = 1; f < 3; f++) for (int x : new int[]{X0 + 2, RX1 + 2}) for (int z = RZ; z < Z1; z++) if (v.empty(x, G + f * R, z)) v.set(x, G + f * R, z, "spruce_planks"); // tablones: un boquete no parte los palcos
        loose();
        sign(); // el desgaste no se lleva letras
        // sin hiedra delante del rótulo ni de la pantalla
        air(X0 - 1, G + 8, Z0, X0 - 1, TOP + 1, Z1);
        air(RX0 + 4, G + R + 1, RZ + 2, RX1 - 4, HIGH - 1, RZ + 2); air(RX0 + 1, G + R + 7, RZ + 2, RX1 - 1, HIGH - 2, 49);
        return v;
    }

    private void sign() {
        v.fill(X0, G + 2 * R + 1, Z0 + 1, X0, TOP - 1, Z1 - 1, "white_concrete");
        Glyphs.put(v, r, X0, G + 13, Z0 + 1 + (Z1 - Z0 - 1 - Glyphs.width("CONTROL")) / 2, WE, "CONTROL", "blue_concrete", 0);
    }

    /** Quita los cristales del ventanal que se quedaron sin nada que los sujete. */
    private void loose() {
        java.util.Set<Long> seen = new java.util.HashSet<>();
        var pane = B.s(VIEW).getBlock();
        for (int y = G + R + 5; y < HIGH; y++) for (int z = Z1; z <= Z1 + 4; z++) for (int x = RX0; x <= RX1; x++) {
            if (v.get(x, y, z) == null || v.get(x, y, z).getBlock() != pane || !seen.add(key(x, y, z))) continue;
            java.util.List<int[]> l = new java.util.ArrayList<>(java.util.List.of(new int[]{x, y, z}));
            boolean held = false;
            for (int k = 0; k < l.size(); k++) for (Direction d : Direction.values()) {
                int[] p = l.get(k);
                int a = p[0] + d.getStepX(), b = p[1] + d.getStepY(), c = p[2] + d.getStepZ();
                BlockState q = v.in(a, b, c) ? v.get(a, b, c) : null;
                if (q == null) continue;
                if (q.getBlock() != pane) held |= v.solid(a, b, c) && !(q.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock);
                else if (seen.add(key(a, b, c))) l.add(new int[]{a, b, c});
            }
            if (!held) for (int[] p : l) v.set(p[0], p[1], p[2], B.AIR);
        }
    }

    private static long key(int x, int y, int z) { return (long) y << 32 | z << 16 | x; }

    /** Manchas de humedad en el hormigón: por zonas y alargadas hacia abajo. */
    private void stains() {
        for (int y = CELLAR; y <= HIGH + 1; y++) for (int z = Z0 - 1; z <= Z1 + 4; z++) for (int x = X0 - 1; x <= X1 + 1; x++) {
            if (x == X0 && y > G + 2 * R && y < TOP) continue; // el paño del rótulo
            BlockState q = v.get(x, y, z);
            if (q == null || q.isAir() || Noise.n3(s ^ 41, x * .16, y * .05, z * .16) < .72) continue;
            String b = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(q.getBlock()).getPath();
            if (b.equals("white_concrete")) v.set(x, y, z, "calcite"); else if (b.equals("light_gray_concrete")) v.set(x, y, z, "andesite"); else if (b.equals("gray_concrete")) v.set(x, y, z, "cyan_terracotta");
        }
    }

    /* ---------- piezas ---------- */

    private void air(int x0, int y0, int z0, int x1, int y1, int z1) { v.fill(x0, y0, z0, x1, y1, z1, B.AIR); }

    /** Vano sin puerta. */
    private void open(int x0, int z0, int x1, int z1, int y, int h) { air(x0, y, z0, x1, y + h - 1, z1); for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) m.keepOpen(x, z); }

    private void door(int x, int z, int y, Direction f) { v.door(x, y, z, r.chance(.5) ? "createdeco:industrial_iron_door|spruce_door" : "spruce_door", f, r.chance(.7), false); m.keepOpen(x, z); doors.add(new int[]{x, y, z, f.getAxis() == Direction.Axis.Z ? 1 : 0}); }

    /** Despeja el paso; de una cama se lleva las dos mitades. */
    private void clear(int x, int y, int z) {
        BlockState q = v.get(x, y, z);
        if (q != null && q.getBlock() instanceof net.minecraft.world.level.block.BedBlock) for (Direction d : Direction.Plane.HORIZONTAL) { BlockState o = v.get(x + d.getStepX(), y, z + d.getStepZ()); if (o != null && o.getBlock() == q.getBlock()) v.set(x + d.getStepX(), y, z + d.getStepZ(), B.AIR); }
        air(x, y, z, x, y + 1, z);
    }

    /** Despeja dos casillas delante de una puerta. */
    private void lane(int x, int z, int y, Direction d) { for (int k = 0; k < 2; k++) clear(x + d.getStepX() * k, y, z + d.getStepZ() * k); }

    private void lamp(int x, int y, int z, double lit) { v.set(x, y, z, String.format(LAMP, "down", r.chance(lit))); }

    private void paint(int x0, int z0, int x1, int z1, int y, String mix) { v.fill(x0, y, z0, x1, y, z1, B.mix(mix), s); }

    /* ---------- suelo de la parcela ---------- */

    private void ground(Theme th) {
        B.Mix pave = B.mix(PAVE), asphalt = B.mix(ASPHALT), bare = B.mix("coarse_dirt*3,gravel");
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            double n = Noise.fbm(s, x * .11, z * .11), k = Rand.at(s, x, z), rk = Math.hypot(x - 11, z - 58);
            boolean park = x >= 1 && x <= 22 && z >= 1 && z <= 26, drive = x >= 8 && x <= 14 && z > 26 && z < 34;
            boolean walk = z >= 33 && z <= 39 && x < X0 || x >= 20 && x < X0 && z > 26 || z >= Z1 && z <= Z1 + 3 && x >= 20 && x <= 82 || x > X1 && x <= X1 + 3 && z >= Z0 - 3 || z >= Z0 - 3 && z < Z0 && x >= 20 && x <= X1 + 3
                    || rk > 5 && rk < 8 || z >= 66 && z <= 69 && x <= 22 || x >= 10 && x <= 12 && z >= 39 && z < 53 || x >= 65 && x <= 67 && z > 14 && z < Z0 || z >= Z1 && x >= 45 && x <= 47;
            if (park || drive) {
                boolean line = park && (z >= 2 && z <= 7 || z >= 18 && z <= 23) && (x - 2) % 4 == 0;
                v.set(x, G, z, line && k < .85 ? B.s("white_concrete") : (n > .72 ? bare : asphalt).at(s, x, 0, z));
            } else if (walk) v.set(x, G, z, (n > .74 ? bare : pave).at(s, x, 0, z));
            else if (th == Theme.DRY) v.set(x, G, z, n > .5 ? "coarse_dirt" : "grass_block");
            else {
                v.set(x, G, z, n > .7 ? "coarse_dirt" : "grass_block");
                if (k < .24) v.set(x, G + 1, z, k < .02 ? "dandelion" : k < .05 ? "fern" : k < .06 ? "poppy" : "short_grass");
            }
        }
    }

    /* ---------- edificio ---------- */

    private void shell() {
        B.Mix skin = B.mix(SKIN), rib = B.mix(RIB), dark = B.mix(DARK), in = B.mix(IN);
        air(X0 - 1, G + 1, Z0 - 1, X1 + 1, HIGH + 2, Z1 + 4);
        for (int f = 0; f <= 3; f++) paint(X0, Z0, X1, Z1, G + f * R, f == 0 ? "polished_andesite" : f == 3 ? ROOF : "smooth_stone");
        for (int f = 0; f < 3; f++) { int y = G + f * R; v.walls(X0, y, Z0, X1, y, Z1, dark, s); v.walls(X0, y + 1, Z0, X1, y + R - 1, Z1, skin, s); }
        v.walls(X0, TOP, Z0, X1, TOP + 1, Z1, rib, s);
        // bandas de ventanas y costillas de hormigón en las fachadas
        for (int f = 0; f < 3; f++) {
            int y = G + f * R;
            for (int x = X0 + 1; x < X1; x++) if ((x - X0) % 4 != 0) for (int z : new int[]{Z0, Z1}) if (z == Z0 || f == 0 || x < RX0 || x > RX1) v.fill(x, y + (z == Z1 && f == 0 ? 1 : 2), z, x, y + 4, z, GLASS);
            for (int z = Z0 + 1; z < Z1; z++) if ((z - Z0) % 5 != 0) for (int x : new int[]{X0, X1}) if (x == X1 || f < 2) v.fill(x, y + 2, z, x, y + 4, z, GLASS);
        }
        for (int x = X0; x <= X1; x += 4) v.fill(x, G + 1, Z0 - 1, x, TOP + 1, Z0 - 1, rib, s);
        for (int z = Z0 + 5; z < Z1; z += 5) v.fill(X1 + 1, G + 1, z, X1 + 1, TOP + 1, z, rib, s);
        // tabiques: pasillo a lo largo en z = 35 a 37, con salas al norte y al sur
        for (int f = 0; f < 3; f++) {
            int y = G + f * R + 1, t = y + R - 2, w0 = f == 0 ? 36 : X0 + 1;
            v.fill(w0, y, 34, X1 - 1, t, 34, in, s); v.fill(w0, y, RZ, X1 - 1, t, RZ, in, s);
            for (int x : new int[]{36, ST - 1, ST + 10, 68}) v.fill(x, y, Z0 + 1, x, t, 34, in, s);
            open(ST + 4, 34, ST + 5, 34, y, 3);
            if (f > 0) for (int x : new int[]{RX0, RX1}) v.fill(x, y, RZ, x, t, Z1 - 1, in, s);
        }
        v.fill(36, G + 1, Z0 + 1, 36, G + R - 1, Z1 - 1, in, s); v.fill(X0 + 1, G + 1, 45, 36, G + R - 1, 45, in, s); v.fill(55, G + 1, RZ, 55, G + R - 1, Z1 - 1, in, s);
        // entrada al oeste, con marquesina, y rótulo encima
        open(X0, 34, X0, 38, G + 1, 4);
        for (int z : new int[]{34, 38}) v.fill(X0, G + 1, z, X0, G + 4, z, "light_gray_concrete");
        v.fill(X0 - 6, G + 6, 32, X0 - 1, G + 6, 40, dark, s); v.fill(X0 - 6, G + 7, 32, X0 - 6, G + 7, 40, rib, s);
        for (int z : new int[]{32, 40}) v.fill(X0 - 6, G + 1, z, X0 - 6, G + 5, z, rib, s);
        lamp(X0 - 3, G + 5, 36, .6);
        sign();
        // salidas: al este y a la terraza del sur
        door(X1, 36, G + 1, E); door(46, Z1, G + 1, SO); v.set(X1, G + 3, 36, "light_gray_concrete");
    }

    private void stairs() {
        Works.flights(v, ST, Z0 + 1, CELLAR, 4, R, true, "polished_andesite_stairs", "polished_andesite");
        for (int k = 0; k < 4; k++) for (int q = 1; q < R; q++) for (int i = 0; i < 2; i++) v.set(ST + (k % 2 == 0 ? 2 + q : R + 1 - q), CELLAR + k * R + q, Z0 + 1 + (k % 2 == 0 ? i : i + 2), "polished_andesite");
        // caseta en la azotea
        v.walls(ST - 1, TOP + 1, Z0, ST + 10, TOP + 4, 34, B.mix(RIB), s); paint(ST - 1, Z0, ST + 10, 34, TOP + 5, ROOF);
        air(ST, TOP + 1, Z0 + 1, ST + 9, TOP + 4, 33);
        paint(ST + 2, Z0 + 1, ST + 9, Z0 + 2, TOP, ROOF); // sobre el tramo que no sigue
        door(ST - 1, 33, TOP + 1, WE);
        for (int f = 0; f <= 3; f++) Works.rails(v, ST, Z0 + 1, ST + 9, 33, G + f * R + 1, Works.RAIL);
    }

    private void lower() {
        int y = G + 1, h = R - 1;
        // vestíbulo, con el mostrador y la maqueta de un cohete
        for (int x = X0 + 1; x < 36; x++) for (int z = Z0 + 1; z < 45; z++) v.set(x, G, z, (x / 2 + z / 2) % 2 == 0 ? "polished_diorite" : "polished_andesite");
        open(36, 35, 36, 37, y, 4);
        v.fill(33, y, 30, 33, y, 32, "smooth_quartz"); m.loot(34, y, 32, "office"); v.set(33, y + 1, 31, "another_furniture:service_bell|bell"); m.chair(34, y, 31, WE);
        v.fill(29, y, 40, 31, y, 42, "polished_blackstone"); model(30, y + 1, 41);
        for (int z : new int[]{29, 31}) m.sofa(X0 + 1, y, z, E);
        v.fill(X0 + 1, y, 43, X0 + 3, y, 43, "composter"); v.fill(X0 + 1, y + 1, 43, X0 + 3, y + 1, 43, "azalea_leaves[persistent=true]");
        lamp(29, G + 5, 36, .3); lamp(33, G + 5, 36, .3); lamp(30, G + 5, 31, .2);
        if (r.chance(.8)) m.spawner(33, y, 42, Mobs.Kind.WALKERS);
        // enfermería
        paint(X0 + 1, 46, 35, Z1 - 1, G, "white_concrete"); door(30, 45, y, N);
        m.furnish("ward", X0 + 1, 46, 35, Z1 - 1, y, h); m.loot(35, y, 56, "medicine"); lane(30, 46, y, SO);
        // cafetería, con las cocinas al fondo y un paso por el centro hasta la terraza
        paint(37, 39, 54, Z1 - 1, G, "polished_andesite"); door(46, RZ, y, N);
        m.wood = "birch"; m.furnish("diner", 37, 39, 44, Z1 - 1, y, h); m.furnish("restaurant", 48, 39, 54, Z1 - 1, y, h);
        for (int z = 39; z < Z1; z++) for (int x = 45; x <= 47; x++) clear(x, y, z);
        press(y);
        // norte: almacén, oficina y aseos
        rooms(y, 1, "storage", "office", "bath");
        for (int x = 40; x < X1; x += 9) lamp(x, G + 5, 36, .15);
        if (r.chance(.8)) m.spawner(70, y, 36, Mobs.Kind.WALKERS);
    }

    /** Salas del norte de una planta, desde la que hace el número from. */
    private void rooms(int y, int from, String... type) {
        int[][] q = {{X0 + 1, 35}, {37, 48}, {61, 67}, {69, 74}};
        for (int k = 0; k < type.length; k++) { int a = q[k + from][0], b = q[k + from][1], c = (a + b) / 2; door(c, 34, y, SO); m.furnish(type[k], a, Z0 + 1, b, 33, y, R - 1); lane(c, 33, y, N); }
    }

    private void model(int x, int y, int z) {
        v.fill(x, y, z, x, y + 1, z, "white_concrete"); v.set(x, y + 2, z, "orange_concrete"); v.set(x, y + 3, z, "end_rod[facing=up]");
        for (Direction d : Direction.Plane.HORIZONTAL) v.set(x + d.getStepX(), y, z + d.getStepZ(), B.f("smooth_quartz_stairs", d.getOpposite()));
    }

    /** Sala de prensa: tarima al este con telón y mesa, sillas y cámaras. */
    private void press(int y) {
        paint(56, 39, X1 - 1, Z1 - 1, G, "blue_terracotta"); door(57, RZ, y, N);
        v.fill(X1 - 4, y, 40, X1 - 1, y, 55, "stripped_dark_oak_wood");
        for (int z = 41; z <= 54; z++) for (int k = 1; k < 5; k++) v.set(X1 - 1, y + k, z, k == 4 || (z + k) % 5 == 0 ? "white_concrete" : "blue_concrete");
        v.fill(X1 - 3, y + 1, 45, X1 - 3, y + 1, 50, "dark_oak_planks"); v.set(X1 - 3, y + 2, 46, "lever[face=floor,facing=west]"); v.set(X1 - 3, y + 2, 49, "lever[face=floor,facing=west]");
        for (int z = 45; z <= 50; z += 2) m.chair(X1 - 2, y + 1, z, WE);
        v.set(X1 - 4, y + 1, 42, B.f("lectern", WE));
        for (int z : new int[]{47, 48}) v.set(X1 - 5, y, z, B.f("dark_oak_stairs", E));
        for (int x = 60; x < X1 - 6; x += 2) for (int z = 41; z <= 54; z++) if (z != 47 && z != 48 && r.chance(.72)) m.chair(x, y, z, E);
        for (int z : new int[]{42, 46, 51}) { v.set(57, y, z, "polished_deepslate_wall"); v.set(57, y + 1, z, B.f("observer", E)); }
        m.loot(57, y, 55, "electronics"); m.loot(X1 - 1, y + 1, 55, "office");
        for (int x : new int[]{60, 66}) for (int z : new int[]{43, 52}) lamp(x, G + 5, z, .2);
        if (r.chance(.8)) m.spawner(63, y, 48, Mobs.Kind.WALKERS);
    }

    private void upper() {
        for (int f = 1; f < 3; f++) {
            int y = G + f * R + 1;
            paint(X0 + 1, 35, X1 - 1, 37, y - 1, "light_gray_terracotta");
            m.wood = f == 1 ? "spruce" : "dark_oak";
            if (f == 1) rooms(y, 0, "office", "server", "office", "bath"); else rooms(y, 0, "meeting", "office", "server", "kitchen");
            // a los lados de la sala: comunicaciones abajo y palcos con cristal arriba
            for (int side = 0; side < 2; side++) {
                int x0 = side == 0 ? X0 + 1 : RX1 + 1, x1 = side == 0 ? RX0 - 1 : X1 - 1, c = x0 + 1;
                door(c, RZ, y, N);
                if (f == 1) m.furnish(side == 0 ? "server" : "office", x0, 39, x1, Z1 - 1, y, R - 1);
                else { for (int z = 42; z < 55; z += 2) m.chair(side == 0 ? x1 : x0, y, z, side == 0 ? E : WE); m.loot(side == 0 ? x0 : x1, y, 55, "office"); lamp(c, y + 4, 47, .2); }
                lane(c, 39, y, SO);
            }
            for (int x = 30; x < X1; x += 10) lamp(x, y + 4, 36, .15);
            if (r.chance(.8)) m.spawner(f == 1 ? 44 : 64, y, 36, f == 1 ? Mobs.Kind.WALKERS : Mobs.Kind.SPECIAL);
        }
        m.loot(X0 + 1, G + 2 * R + 1, 35, "launch");
    }

    /* ---------- sala de control ---------- */

    /** Filas escalonadas de consolas que miran al norte, a la pantalla mural; detrás, la galería y el ventanal inclinado hacia las plataformas. */
    private void control() {
        int b = G + R, x0 = RX0 + 1, x1 = RX1 - 1, mid = (x0 + x1) / 2;
        B.Mix rib = B.mix(RIB), dark = B.mix(DARK), skin = B.mix(SKIN), carpet = B.mix("cyan_terracotta");
        air(x0, b + 1, RZ + 1, x1, HIGH - 1, Z1 - 1); air(x0, b + 5, Z1, x1, HIGH - 1, Z1);
        // el cuerpo de la sala sobresale de la azotea
        for (int x : new int[]{RX0, RX1}) { v.fill(x, b + 1, RZ, x, HIGH, Z1, skin, s); v.fill(x, G + 2 * R + 2, 41, x, G + 2 * R + 4, 54, "light_gray_stained_glass"); }
        v.fill(RX0, TOP + 1, RZ, RX1, HIGH, RZ, skin, s);
        v.fill(x0, b, RZ + 1, x1, b, Z1 - 1, carpet, s);
        for (int k = 0; k < 4; k++) v.fill(x0, b + 1 + k, 44 + 3 * k, x1, b + 1 + k, Z1, carpet, s);
        paint(RX0, RZ, RX1, Z1 + 4, HIGH, ROOF); v.walls(RX0 - 1, HIGH, RZ - 1, RX1 + 1, HIGH + 1, Z1 + 4, rib, s);
        // ventanal: sube hacia fuera, entre lamas de hormigón
        v.fill(RX0, b, Z1, RX1, b + 4, Z1, dark, s);
        for (int y = b + 5, p = Z1; y < HIGH; y++) { int z = slant(y); v.fill(x0, y, p, x1, y, z, VIEW); p = z; }
        for (int x = RX0; x <= RX1; x++) if ((x - RX0) % 5 == 0 && x < RX1 - 1 || x == RX1) for (int y = b - 1; y < HIGH; y++) {
            boolean end = x == RX0 || x == RX1;
            v.fill(x, y, end ? Z1 : slant(y), x, y, end ? y < b + 5 ? Z1 + 1 : Z1 + 4 : y < b + 5 ? Z1 + 1 : slant(y), rib, s);
        }
        screen(b, x0 + 4);
        // consolas
        for (int k = 0; k < 4; k++) {
            int y = b + 2 + k, z = 44 + 3 * k;
            for (int x = x0 + 3; x <= x1 - 3; x++) {
                if (x == mid || x == mid + 1) continue;
                if (k == 3 && (x < mid - 9 || x > mid + 10)) { v.set(x, y, z, B.set(B.s(Works.RAIL), "north", "true")); continue; }
                v.set(x, y, z, x % 6 == 0 ? "smooth_quartz" : r.pick("light_gray_concrete", "light_gray_concrete", "create:andesite_casing|smooth_stone"));
                double q = r.d();
                if (q < .62) v.set(x, y + 1, z, "black_stained_glass_pane"); else if (q < .87) v.set(x, y + 1, z, q < .72 ? "lever[face=floor,facing=north]" : q < .8 ? "stone_button[face=floor]" : q < .84 ? "redstone_torch" : "flower_pot");
                if (x % 2 == 0 && r.chance(.8)) m.chair(x, y, z + 1, r.chance(.85) ? N : r.pick(E, WE)); else if (r.chance(.05)) m.loot(x, y, z + 1, r.pick("electronics", "launch", "office"));
            }
            for (int[] a : new int[][]{{x0, x0 + 2}, {mid, mid + 1}, {x1 - 2, x1}}) v.fill(a[0], y - 1, z, a[1], y - 1, z, B.f("polished_andesite_stairs", SO)); // peldaños en los tres pasillos
        }
        m.loot(mid - 6, b + 5, Z1 - 1, "launch"); m.loot(mid + 7, b + 5, Z1 - 1, "electronics");
        for (int x = x0 + 5; x < x1 - 4; x += 6) for (int z : new int[]{42, 51}) if (r.chance(.8)) v.fill(x, HIGH - 1, z, x + 1, HIGH - 1, z, r.chance(.12) ? "sea_lantern" : "redstone_lamp");
        door(x0 + 1, RZ, b + 1, N); door(x1 - 1, RZ, b + 1, N);
        if (r.chance(.9)) m.spawner(mid, b + 1, 42, Mobs.Kind.SPECIAL);
        if (r.chance(.8)) m.spawner(x0 + 6, b + 5, 55, Mobs.Kind.WALKERS);
    }

    /** Dónde está el cristal del ventanal a esa altura. */
    private static int slant(int y) { int b = G + R + 5; return y < b ? Z1 : Z1 + (y - b) * 4 / (HIGH - b); }

    /** Pantalla mural con el mapa del mundo, dos trayectorias y la cuenta atrás parada. */
    private void screen(int b, int x0) {
        int w = WORLD[0].length(), n = WORLD.length, z = RZ + 1;
        v.fill(x0 - 1, b + 1, z, x0 + w, HIGH - 1, z, "black_concrete");
        double a = r.d(0, 6.28), c = r.d(1.6, 2.2);
        for (int i = 0; i < w; i++) for (int j = 0; j < n; j++) if (Noise.n2(s ^ 9, i * .3, j * .3) < .9) v.set(x0 + i, b + n - j, z, WORLD[j].charAt(i) == '#' ? "lime_terracotta" : "blue_concrete"); // el resto, paneles apagados
        for (int t = 0; t < 2; t++) for (int i = 0; i < w; i++) v.set(x0 + i, b + 1 + (int) Math.round(4.5 + 3 * Math.sin(a + t * 1.6 + i * Math.PI * c / w)), z, t == 0 ? "yellow_concrete" : "red_concrete");
        v.set(x0 + r.i(8, w - 9), b + 2 + r.i(3, 5), z, "sea_lantern");
        String clock = "T-00-" + r.pick("17", "09", "31", "46");
        Glyphs.put(v, r, x0 + (w - Glyphs.width(clock)) / 2, b + 12, z, SO, clock, "orange_concrete", 0);
    }

    /* ---------- sótano ---------- */

    /** Búnker de emergencia, con su compuerta al pie de la escalera. */
    private void cellar() {
        int x0 = 30, x1 = 74, z0 = Z0 + 1, z1 = 50, y = CELLAR + 1, h = R - 1;
        B.Mix wall = B.mix(BUNK);
        v.fill(x0 - 2, CELLAR - 2, z0 - 2, x1 + 2, G - 1, z1 + 2, wall, s);
        air(x0, y, z0, x1, G - 1, z1);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) v.set(x, CELLAR, z, z == 36 && x % 4 < 2 ? "yellow_concrete" : "polished_andesite");
        for (int z : new int[]{34, 38}) v.fill(x0, y, z, x1, G - 1, z, wall, s);
        for (int x : new int[]{39, ST - 1, ST + 10}) v.fill(x, y, z0, x, G - 1, 34, wall, s);
        for (int x : new int[]{42, 56, 66}) v.fill(x, y, 38, x, G - 1, z1, wall, s);
        v.fill(ST + 3, y, 34, ST + 6, y + 3, 34, STEEL); open(ST + 4, 34, ST + 5, 34, y, 3); v.fill(ST + 3, y, 35, ST + 3, y + 2, 35, STEEL); // hoja abierta
        Object[][] q = {{"bedroom", x0, z0, 38, 33, 34}, {"armory", 40, z0, ST - 2, 33, 44}, {"server", ST + 11, z0, x1, 33, 67}, {"storage", x0, 39, 41, z1, 35}, {"office", 43, 39, 55, z1, 49}, {"bedroom", 57, 39, 65, z1, 61}, {"workshop", 67, 39, x1, z1, 70}};
        String c = m.color; m.color = "gray"; m.wood = "spruce";
        // mapa del puesto de emergencia, en su pared del fondo
        for (int x = 44; x <= 54; x++) for (int k = 1; k < 4; k++) v.set(x, y + k, z1 + 1, WORLD[5 - k].charAt(x - 30) == '#' ? "green_terracotta" : "black_concrete");
        for (Object[] o : q) {
            int za = (int) o[2], zb = (int) o[4], dx = (int) o[5]; boolean north = za == z0;
            v.door(dx, y, north ? 34 : 38, "createdeco:industrial_iron_door|spruce_door", north ? SO : N, r.chance(.8), false); m.keepOpen(dx, north ? 34 : 38);
            m.furnish((String) o[0], (int) o[1], za, (int) o[3], zb, y, h);
            lane(dx, north ? zb : za, y, north ? N : SO);
        }
        m.color = c;
        for (int[] k : new int[][]{{x0, 33}, {41, 39}, {43, z1}, {55, z1}, {57, 39}, {x1, 39}, {ST - 2, z0}, {x1, 33}}) m.loot(k[0], y, k[1], r.chance(.6) ? "bunker" : "launch");
        for (int x = x0 + 4; x < x1; x += 10) lamp(x, G - 1, 36, .35);
        if (r.chance(.9)) m.spawner(x0 + 2, y, 36, Mobs.Kind.SPECIAL);
        if (r.chance(.8)) m.spawner(x1 - 2, y, 36, Mobs.Kind.WALKERS);
    }

    /* ---------- azotea ---------- */

    private void roof() {
        int y = TOP + 1, t = HIGH + 1;
        // radomo
        for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) for (int k = 0; k <= 8; k++) { double d = Math.sqrt(a * a + b * b + (k - 3.5) * (k - 3.5)); if (d < 4.6 && d > 3.6) v.set(66 + a, y + k, 32 + b, B.mix("white_concrete").at(s, a, k, b)); }
        air(66, y, 34, 66, y + 1, 36); v.set(66, y, 31, "observer"); m.loot(65, y, 32, "electronics"); // entrada al radomo
        // máquinas de aire
        for (int x : new int[]{27, 33, 39}) { v.fill(x, y, 30, x + 3, y + 1, 32, Works.STEEL); v.set(x + 1, y + 2, 31, B.f("create:encased_fan|iron_trapdoor", Direction.UP)); v.set(x + 2, y + 2, 31, "smooth_stone_slab"); }
        // mástiles de comunicaciones sobre la sala; alguno, partido
        for (int[] c : new int[][]{{34, 43, 14}, {64, 46, 19}}) {
            int top = r.chance(.3) ? c[2] / 2 : c[2];
            v.fill(c[0] - 1, t, c[1] - 1, c[0] + 1, t, c[1] + 1, B.mix(RIB), s);
            for (int k = 1; k <= top; k++) v.set(c[0], t + k, c[1], k % 6 < 3 ? "red_concrete" : "white_concrete");
            for (int k = 1; k <= top / 2; k++) for (Direction d : Direction.Plane.HORIZONTAL) v.set(c[0] + d.getStepX(), t + k, c[1] + d.getStepZ(), "iron_bars");
            if (top == c[2]) v.set(c[0], t + top + 1, c[1], "redstone_torch");
            for (int q : new int[]{-1, 1}) { v.set(c[0] + q, t + top * 2 / 3, c[1], "white_concrete"); v.set(c[0] + 2 * q, t + top * 2 / 3, c[1], "smooth_quartz_slab"); }
        }
        for (int k = y; k <= t; k++) v.set(48, k, RZ - 1, B.f("create:andesite_ladder|ladder", N)); // a lo alto de la sala
        m.loot(45, y, 36, "electronics");
        if (r.chance(.5)) { v.set(40, y, 35, "campfire[lit=false]"); m.loot(42, y, 34, "camp"); m.bed(38, y, 35, WE); }
    }

    /* ---------- exteriores ---------- */

    private void grounds(Theme th) {
        for (int x = 3; x <= 19; x += 4) for (int z : new int[]{2, 18}) if (r.chance(.62)) Wrecks.park(v, r, Wrecks.anyCar(r), x, z, r.pick(N, SO));
        if (r.chance(.6)) Wrecks.park(v, r, Wrecks.anyCar(r), 9, 28, SO);
        // caseta de visitas y banderas lisas
        air(2, G + 1, 42, 8, G + 5, 47); v.fill(2, G, 42, 8, G, 47, "smooth_stone"); v.walls(2, G + 1, 42, 8, G + 3, 47, B.mix(SKIN), s); paint(1, 41, 9, 48, G + 4, DARK);
        v.fill(4, G + 2, 42, 6, G + 2, 42, GLASS); open(8, 44, 8, 45, G + 1, 2); m.furnish("office", 3, 43, 7, 46, G + 1, 3); clear(7, G + 1, 44); clear(7, G + 1, 45); m.loot(3, G + 1, 46, "trash");
        for (int x = 14; x <= 22; x += 4) {
            int top = r.chance(.2) ? 5 : 11;
            String c = r.pick("red", "white", "blue", "yellow", "green", "orange") + "_wool";
            v.set(x, G + 1, 42, "polished_andesite"); for (int y = 2; y <= top; y++) v.set(x, G + y, 42, "diorite_wall");
            if (top == 11) for (int a = 1; a <= 3; a++) for (int y = 9; y <= 11; y++) if (a == 1 || r.chance(.75)) v.set(x, G + y, 42 + a, c);
        }
        rocket();
        // en el jardín, una cápsula y una tobera
        for (int k = 0; k < 4; k++) for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
            double d = Math.hypot(a, b), q = 2.6 - k * .55;
            if (d <= 2.5 - k * .6) v.set(4 + a, G + 1 + k, 70 + b, k == 0 ? "brown_terracotta" : k == 3 ? "gray_concrete" : "light_gray_concrete");
            if (d <= q && d > q - 1.1) v.set(20 + a, G + 1 + k, 63 + b, k == 0 ? "waxed_exposed_cut_copper" : "waxed_weathered_cut_copper");
        }
        v.fill(19, G + 5, 62, 21, G + 5, 64, STEEL);
        for (int[] c : new int[][]{{4, 55}, {4, 60}, {18, 55}, {18, 60}}) { v.set(c[0], G, c[1], "smooth_stone"); v.set(c[0], G + 1, c[1], B.f("another_furniture:oak_bench|oak_stairs", c[0] < 11 ? E : WE)); }
        clock();
        dish(66, G + 14, 12, .35, .8, .5, 10, false); pedestal(66, 12, 10, false);
        dish(43, G + 5, 11, .72, .55, -.3, 8, true); pedestal(32, 12, r.i(4, 6), true);
        plant();
        for (int[] c : new int[][]{{1, 13}, {22, 13}, {78, 61}, {78, 25}, {30, 62}, {60, 62}, {15, 49}}) { air(c[0], G + 1, c[1], c[0], G + 2, c[1]); v.fill(c[0], G + 1, c[1], c[0], G + 5, c[1], POST); v.set(c[0], G + 6, c[1], "createdeco:yellow_iron_lamp[facing=up,lit=" + r.chance(.4) + "]|lantern"); }
        for (int[] t : new int[][]{{27, 67}, {38, 66}, {72, 67}, {2, 51}, {80, 6}, {53, 4}}) if (r.chance(.7)) { v.set(t[0], G + 1, t[1], B.AIR); Homes.tree(v, r, t[0], G + 1, t[1], th); }
    }

    /** Cohete pequeño de exposición sobre una peana redonda. */
    private void rocket() {
        int cx = 11, cz = 58, h = r.i(15, 18);
        String band = r.pick("red_concrete", "orange_concrete", "blue_concrete");
        for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) { double d = Math.hypot(a, b); if (d < 4.4) { v.set(cx + a, G + 1, cz + b, d > 3.3 ? "smooth_stone_slab" : "smooth_stone"); if (d < 2.3) v.set(cx + a, G + 2, cz + b, "polished_andesite"); } }
        v.set(cx, G + 3, cz, "waxed_weathered_cut_copper");
        for (int k = 0; k < h; k++) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) v.set(cx + a, G + 4 + k, cz + b, k == 0 ? "gray_concrete" : k == h - 1 || k == h / 2 ? band : a == 0 || b == 0 || k % 5 != 0 ? "white_concrete" : "black_concrete");
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int a = d.getStepX(), b = d.getStepZ();
            v.fill(cx + 2 * a, G + 3, cz + 2 * b, cx + 2 * a, G + 7, cz + 2 * b, band); v.fill(cx + 3 * a, G + 2, cz + 3 * b, cx + 3 * a, G + 5, cz + 3 * b, band);
            v.set(cx + a, G + 4 + h, cz + b, B.f("smooth_quartz_stairs", d.getOpposite()));
        }
        v.fill(cx, G + 4 + h, cz, cx, G + 6 + h, cz, "white_concrete"); v.set(cx, G + 7 + h, cz, "lightning_rod");
    }

    /** Reloj de cuenta atrás al aire libre, parado. */
    private void clock() {
        String t = r.pick("00-17", "00-09", "00-31");
        int w = Glyphs.width(t), x = 50 - w / 2;
        for (int a : new int[]{x, x + w - 1}) v.fill(a, G + 1, 71, a, G + 2, 71, STEEL);
        v.fill(x - 2, G + 3, 71, x + w + 1, G + 9, 71, "gray_concrete"); v.fill(x - 1, G + 4, 71, x + w, G + 8, 71, "black_concrete");
        Glyphs.put(v, r, x, G + 4, 71, SO, t, "yellow_concrete", 0);
    }

    /** Plato de una parabólica: centro, dirección a la que apunta y radio. broken = reventado. */
    private void dish(int cx, int cy, int cz, double nx, double ny, double nz, int rad, boolean broken) {
        double l = Math.sqrt(nx * nx + ny * ny + nz * nz), f = rad * .62; nx /= l; ny /= l; nz /= l;
        B.Mix face = B.mix("white_concrete"), back = B.mix(RIB);
        int q = rad + 3;
        for (int a = -q; a <= q; a++) for (int c = -q; c <= q; c++) for (int b = -q; b <= q; b++) {
            double t = a * nx + b * ny + c * nz, p = Math.sqrt(Math.max(0, a * a + b * b + c * c - t * t)), o = t - p * p / (4 * f);
            if (p > rad + .3 || o < -1.7 || o > .75 || cy + b <= G || broken && Noise.n3(s ^ 21, a * .28, b * .28, c * .28) > .72) continue;
            if (o >= -.75) v.set(cx + a, cy + b, cz + c, face.at(s, a, b, c));
            else if (p < rad * .45 || Math.abs(p - rad * .75) < .6) v.set(cx + a, cy + b, cz + c, back.at(s, a, b, c));
        }
        // foco sobre tres brazos
        double ul = Math.hypot(nx, ny), ux = ny / ul, uy = -nx / ul, wx = -nz * uy, wy = nz * ux, wz = nx * uy - ny * ux, up = rad * rad * .64 / (4 * f), fx = cx + nx * f, fy = cy + ny * f, fz = cz + nz * f;
        for (int k = 0; k < (broken ? 1 : 3); k++) {
            double g = k * 2.094 + .5, ca = Math.cos(g) * rad * .8, sa = Math.sin(g) * rad * .8;
            Works.line(v, cx + nx * up + ux * ca + wx * sa, cy + ny * up + uy * ca + wy * sa, cz + nz * up + wz * sa, fx, fy, fz, B.mix("light_gray_concrete"), s);
        }
        int ix = (int) Math.round(fx), iy = (int) Math.round(fy), iz = (int) Math.round(fz);
        if (!broken) v.fill(ix - 1, iy, iz - 1, ix + 1, iy + 1, iz + 1, "gray_concrete");
    }

    /** Torre de una parabólica, con su cuarto de equipos. */
    private void pedestal(int cx, int cz, int h, boolean broken) {
        B.Mix c = B.mix(RIB);
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) {
            double d = Math.hypot(a, b);
            if (d > 3.6) continue;
            v.set(cx + a, G, cz + b, "smooth_stone");
            int top = broken ? h - (int) (3 * Rand.at(s, cx + a, cz + b)) : h;
            for (int y = 1; y <= Math.max(top, 4); y++) v.set(cx + a, G + y, cz + b, y < 5 && d < 2.5 ? B.AIR : c.at(s, a, y, b));
        }
        open(cx, cz + 3, cx, cz + 3, G + 1, 2);
        m.loot(cx - 1, G + 1, cz - 1, "electronics"); m.loot(cx + 2, G + 1, cz, broken ? "electronics" : "launch");
        v.fill(cx + 1, G + 1, cz - 2, cx + 1, G + 2, cz - 2, "create:andesite_casing|iron_block"); v.set(cx - 2, G + 1, cz, "observer");
        if (!broken) v.fill(cx - 1, G + h, cz - 1, cx + 1, G + 13, cz + 1, STEEL);
    }

    /** Grupos electrógenos y depósito, al este. */
    private void plant() {
        paint(79, 32, 83, 56, G, PAVE); air(79, G + 1, 32, 83, G + 1, 56);
        for (int z : new int[]{33, 39}) {
            v.fill(80, G + 1, z, 82, G + 2, z + 4, "yellow_terracotta"); v.fill(80, G + 3, z, 82, G + 3, z + 4, "gray_concrete"); v.set(81, G + 2, z, B.f("create:encased_fan|iron_trapdoor", N));
            v.fill(81, G + 4, z + 3, 81, G + 5, z + 3, "polished_deepslate_wall"); v.set(80, G + 2, z + 2, B.f("observer", WE));
        }
        for (int z = 46; z <= 53; z++) for (int a = 0; a < 3; a++) for (int y = 0; y < 3; y++) if (a == 1 || y == 1) v.set(80 + a, G + 2 + y, z, z == 46 || z == 53 ? "light_gray_concrete" : "white_concrete");
        for (int z : new int[]{47, 52}) v.fill(80, G + 1, z, 82, G + 1, z, "smooth_stone");
        m.loot(83, G + 1, 45, "industrial"); m.loot(79, G + 1, 55, "tools");
    }

    /* ---------- piezas del recinto ---------- */

    private Vox close() { Finish.weather(v, r, .4); Finish.connect(v); return v; }

    /** Puerta: rótulo sobre cuatro pilares, garita entre los dos sentidos y barreras. Calzada en x = 22 a 33; la valla va en z = 3. */
    public static Vox gate(long seed) { return new LaunchControl(seed, GATE_W, 18, GATE_D, 0).gate(); }

    private Vox gate() {
        B.Mix rib = B.mix(RIB);
        for (int x : new int[]{3, 18, 35, 50}) v.fill(x, 0, 3, x + 2, 7, 4, rib, s);
        for (int x : new int[]{21, 34}) { v.fill(x, 0, 3, x, 1, 3, "light_gray_concrete"); v.fill(x, 2, 3, x, 4, 3, FENCE); } // de los pilares a la calzada
        v.fill(2, 8, 3, 53, 14, 3, B.mix("blue_concrete"), s); v.fill(2, 8, 4, 53, 8, 4, STEEL); v.fill(2, 14, 4, 53, 14, 4, STEEL); v.fill(2, 15, 3, 53, 15, 4, rib, s);
        for (int x = 2; x <= 53; x += 4) v.fill(x, 9, 4, x, 13, 4, "iron_bars");
        Glyphs.put(v, r, 27 + Glyphs.width("LANZAMIENTO") / 2, 9, 3, N, "LANZAMIENTO", "white_concrete", 0);
        // garita
        v.fill(26, 0, 5, 29, 0, 11, "smooth_stone"); v.walls(26, 1, 5, 29, 1, 11, rib, s); v.walls(26, 2, 5, 29, 3, 11, B.mix(GLASS), s);
        for (int x : new int[]{26, 29}) for (int z : new int[]{5, 11}) v.fill(x, 1, z, x, 3, z, rib, s);
        v.fill(25, 4, 4, 30, 4, 12, "smooth_stone_slab"); paint(26, 5, 29, 11, 4, DARK);
        v.door(27, 1, 11, "createdeco:industrial_iron_door|spruce_door", SO, true, false);
        m.loot(28, 1, 9, "launch"); m.loot(28, 1, 6, "police"); m.chair(27, 1, 7, N); v.set(27, 1, 6, "smooth_quartz_slab[type=top]");
        v.set(27, 5, 8, "createdeco:yellow_iron_lamp[facing=up,lit=true]|lantern");
        // barreras: una bajada y otra partida
        boolean left = r.chance(.5);
        for (int side = 0; side < 2; side++) {
            int a = side == 0 ? 25 : 30, d = side == 0 ? -1 : 1, n = (side == 0) == left ? 4 : 2;
            v.fill(a, 1, 6, a, 2, 6, "yellow_concrete");
            for (int k = 1; k < n; k++) v.set(a + d * k, 2, 6, k % 2 == 0 ? "red_stained_glass_pane" : "white_stained_glass_pane");
        }
        for (int[] c : new int[][]{{19, 8}, {20, 11}, {36, 13}}) if (r.chance(.7)) v.fill(c[0], 1, c[1], c[0] + 1, 1, c[1], r.pick("red_concrete", "white_concrete", "smooth_stone"));
        return close();
    }

    public static Vox yard(long seed) {
        LaunchControl a = new LaunchControl(seed, YARD_W, 14, YARD_D, 0);
        Works.stack(a.v, a.m, 0, 1, 1, 3, 2, 12, false, 3, .8, "launch", "industrial", "storage", "tools");
        return a.close();
    }

    /** Dos tuberías sobre caballetes entre las plataformas. Salvan la calle principal (x = 38 a 49) y en los extremos bajan a su caja de válvulas. */
    public static Vox pipes(long seed) { return new LaunchControl(seed, PIPE_W, 12, PIPE_D, 0).pipes(); }

    private Vox pipes() {
        B.Mix copper = B.mix("waxed_weathered_cut_copper*4,waxed_exposed_cut_copper*2"), white = B.mix("white_concrete*5,white_terracotta");
        for (int x : new int[]{4, 12, 20, 28, 36, 51, 59, 67}) {
            for (int z : new int[]{0, 3}) { v.set(x, 0, z, "smooth_stone"); v.fill(x, 1, z, x, 6, z, Works.HULL); }
            v.fill(x, 7, 0, x, 7, 3, STEEL);
        }
        for (int z : new int[]{0, 3}) v.fill(36, 7, z, 51, 7, z, STEEL);
        v.fill(1, 8, 1, 70, 8, 1, white, s); v.fill(1, 8, 2, 70, 8, 2, copper, s);
        for (int x : new int[]{1, 70}) {
            v.fill(Math.min(x, x == 1 ? 0 : 71), 0, 0, Math.max(x, x == 1 ? 0 : 71), 1, 3, "smooth_stone");
            v.fill(x, 2, 1, x, 8, 1, white, s); v.fill(x, 2, 2, x, 8, 2, copper, s);
            v.set(x == 1 ? 0 : 71, 2, 1, "create:fluid_tank|iron_block"); v.set(x == 1 ? 0 : 71, 2, 2, "red_concrete");
        }
        // un tramo caído
        int c = r.chance(.5) ? r.i(14, 16) : 61;
        for (int x = c; x < c + 3; x++) { v.set(x, 8, 2, B.AIR); v.set(x, 1, 2, copper.at(s, x, 1, 2)); }
        return close();
    }
}
