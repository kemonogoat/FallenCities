package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Piezas comunes de lo que hay en el mar y la costa: escaleras de varios tramos, barandillas, contenedores y quemaduras. */
final class Works {
    static final String STEEL = "createdeco:industrial_iron_sheet_metal|light_gray_concrete", HULL = "createdeco:industrial_iron_hull|iron_block", RAIL = "createdeco:industrial_iron_catwalk_railing|iron_bars",
            BAR = "createdeco:industrial_iron_bars|iron_bars", MESH = "createdeco:industrial_iron_mesh_fence|iron_bars", GRATE = "createdeco:industrial_iron_catwalk[bottom=true]|smooth_stone_slab[type=top]", VAULT = "create:item_vault[axis=%s]|barrel";
    static final String[] PAINT = {"red", "blue", "orange", "green", "cyan", "yellow", "brown", "light_gray", "white"};

    private Works() {}

    /** Largo de una escalera de tramos con esa altura por planta. Siempre mide 4 de ancho. */
    static int run(int rise) { return rise + 4; }

    /**
     * Escalera de ida y vuelta, de 2 de ancho por tramo. (x,z) = esquina; y = suelo de abajo; along = sube a lo largo de x.
     * Vacía su hueco y deja descansillos en los dos extremos de cada planta. Con un número par de plantas acaba en el extremo en el que empieza.
     */
    static void flights(Vox v, int x, int z, int y, int levels, int rise, boolean along, String stair, String floor) {
        int len = run(rise);
        BlockState up = B.f(stair, along ? Direction.EAST : Direction.SOUTH), down = B.f(stair, along ? Direction.WEST : Direction.NORTH), f = B.s(floor);
        for (int k = 0; k < levels; k++) {
            int b = y + k * rise;
            for (int i = 0; i < 4; i++) for (int j = 0; j < len; j++) {
                for (int h = 1; h <= rise; h++) if (k > 0 || h > 0) put(v, x, z, i, j, b + h, along, B.AIR);
                if (k == 0 || j < 2 || j >= len - 2) put(v, x, z, i, j, b, along, f);
                if (j < 2 || j >= len - 2) put(v, x, z, i, j, b + rise, along, f);
            }
        }
        for (int k = 0; k < levels; k++) for (int q = 0; q < rise; q++) for (int i = 0; i < 2; i++) {
            boolean go = k % 2 == 0;
            put(v, x, z, go ? i : i + 2, go ? 2 + q : rise + 1 - q, y + k * rise + 1 + q, along, go ? up : down);
        }
    }

    private static void put(Vox v, int x, int z, int i, int j, int y, boolean along, BlockState s) { v.set(along ? x + j : x + i, y, along ? z + i : z + j, s); }

    /** Barandilla en el borde de una losa: donde al lado no hay suelo. */
    static void rails(Vox v, int x0, int z0, int x1, int z1, int y, String rail) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            if (v.empty(x, y - 1, z) || !v.empty(x, y, z) || v.get(x, y - 1, z).getBlock() instanceof net.minecraft.world.level.block.StairBlock) continue; // sobre un peldaño taparía la escalera
            BlockState s = B.s(rail);
            boolean edge = false;
            for (Direction d : Direction.Plane.HORIZONTAL) if (v.empty(x + d.getStepX(), y - 1, z + d.getStepZ()) && v.empty(x + d.getStepX(), y, z + d.getStepZ())) { edge = true; s = B.set(s, d.getName(), "true"); }
            if (edge) v.set(x, y, z, s);
        }
    }

    /* ---------- escaleras y pasarelas metálicas ---------- */

    /** Peldaño con pasamanos inclinado. Mira hacia abajo, al revés que las escaleras de Minecraft. */
    static final String TREAD = "createdeco:industrial_iron_catwalk_stairs|polished_andesite_stairs";

    private static boolean step(BlockState s) { return s != null && (s.getBlock() instanceof net.minecraft.world.level.block.StairBlock || B.key(s).endsWith("catwalk_stairs")); }

    /**
     * Un tramo recto que sube rise bloques hacia d, con zancas por debajo y pasamanos a los dos lados. y = suelo del que sale; (x,z) = primer peldaño del lado izquierdo
     * según se sube; de ahí se ensancha hacia la derecha. El último peldaño queda a ras del suelo de arriba.
     */
    static void flight(Vox v, int x, int z, int y, int rise, int wide, Direction d) {
        Direction l = d.getClockWise();
        BlockState s = B.s(TREAD), under = B.set(B.f("polished_deepslate_stairs", d.getOpposite()), "half", "top");
        s = B.set(s, "facing", (s.getBlock() instanceof net.minecraft.world.level.block.StairBlock ? d : d.getOpposite()).getName());
        for (int k = 0; k < rise; k++) for (int i = 0; i < wide; i++) {
            int a = x + d.getStepX() * k + l.getStepX() * i, c = z + d.getStepZ() * k + l.getStepZ() * i;
            for (int h = 1; h < 3; h++) v.set(a, y + 1 + k + h, c, B.AIR);
            if (k > 0 || v.empty(a, y, c)) v.set(a, y + k, c, under); // zanca: también une cada peldaño con el anterior y el primero con su suelo
            v.set(a, y + 1 + k, c, B.set(B.set(s, "railing_left", String.valueOf(i == 0)), "railing_right", String.valueOf(i == wide - 1)));
        }
    }

    /** Largo de la planta de {@link #tower}. */
    static int depth(int rise) { return rise / 2 + 4; }

    /**
     * Torre de escaleras de ida y vuelta: 5 de ancho y {@link #depth} de largo, con descansillo a media altura y otro en cada planta, siempre en el extremo por el que se entra.
     * (x,z) = esquina de la entrada, a la izquierda según se sube; y = suelo de abajo; rise = altura por planta, par. Abre su hueco en los suelos que cruza.
     * post = pilares de las esquinas del fondo, o null. Las barandillas de los descansillos las pone después {@link #edge}.
     */
    static void tower(Vox v, int x, int z, int y, int rise, int levels, Direction d, String floor, String post) {
        Direction l = d.getClockWise();
        int half = rise / 2, len = depth(rise);
        for (int k = 0; k < levels; k++) {
            int b = y + k * rise;
            for (int i = 0; i < 5; i++) for (int j = 0; j < len; j++) {
                int a = x + l.getStepX() * i + d.getStepX() * j, c = z + l.getStepZ() * i + d.getStepZ() * j;
                for (int h = 1; h < rise; h++) v.set(a, b + h, c, B.AIR);
                if (j < 2) v.set(a, b + rise, c, floor); else if (i > 1 && j < 2 + half + (rise < 8 ? 1 : 0)) /* con techo bajo, la cabeza da en el borde al salir del descansillo */ for (int h = 0; h < 3; h++) v.set(a, b + rise + h, c, B.AIR);
                if (j >= 2 + half) v.set(a, b + half, c, floor);
                if (post != null && j == len - 1 && i % 4 == 0) v.fill(a, b + (k == 0 ? 1 : 0), c, a, b + (k == levels - 1 ? half + 1 : rise), c, post);
            }
            flight(v, x + d.getStepX() * 2, z + d.getStepZ() * 2, b, half, 2, d);
            flight(v, x + l.getStepX() * 4 + d.getStepX() * (1 + half), z + l.getStepZ() * 4 + d.getStepZ() * (1 + half), b + half, half, 2, d.getOpposite());
        }
    }

    /** Pasarela de rejilla con dos largueros por debajo. Las barandillas las pone {@link #edge}. */
    static void walkway(Vox v, int x0, int z0, int x1, int z1, int y, String beam) {
        v.fill(x0, y, z0, x1, y, z1, GRATE);
        boolean along = x1 - x0 > z1 - z0;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if ((along ? z == z0 || z == z1 : x == x0 || x == x1) && v.empty(x, y - 1, z)) v.set(x, y - 1, z, beam);
    }

    /**
     * Barandilla continua en el borde de un suelo, con sus esquinas: un panel por cada lado que da a una caída de dos bloques o más.
     * No se pone sobre un peldaño ni donde llega una escalera. y = primera capa de aire.
     */
    static void edge(Vox v, int x0, int z0, int x1, int z1, int y) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            if (v.empty(x, y - 1, z) || !v.empty(x, y, z) || step(v.get(x, y - 1, z))) continue;
            BlockState s = B.s(RAIL);
            boolean any = false;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int a = x + d.getStepX(), c = z + d.getStepZ();
                if (v.empty(a, y - 1, c) && v.empty(a, y, c) && !step(v.get(a, y - 2, c)) && v.empty(a, y - 2, c)) { any = true; s = B.set(s, d.getName(), "true"); }
            }
            if (any) v.set(x, y, z, s);
        }
    }

    /** Contenedor de 4x4 y largo len. open = con una puerta abierta; dentro caben dos de ancho. */
    static void container(Vox v, Rooms m, int x, int y, int z, int len, boolean along, String color, boolean open, String table) {
        Rand r = m.r;
        long s = r.next();
        B.Mix skin = B.mix(color + "_concrete*5," + color + "_terracotta*2"), rib = B.mix(color + "_terracotta*3," + color + "_concrete");
        for (int i = 0; i < 4; i++) for (int j = 0; j < len; j++) for (int h = 0; h < 4; h++) {
            int a = along ? x + j : x + i, c = along ? z + i : z + j;
            boolean in = i > 0 && i < 3 && j > 0 && j < len - 1 && h > 0 && h < 3;
            v.set(a, y + h, c, in ? B.AIR : h == 0 ? B.s("spruce_planks") : (j % 2 == 0 ? rib : skin).at(s, a, h, c));
        }
        Direction out = along ? Direction.WEST : Direction.NORTH;
        for (int i = 1; i < 3; i++) for (int h = 1; h < 3; h++) {
            int a = along ? x : x + i, c = along ? z + i : z;
            if (open) v.set(a, y + h, c, B.AIR);
            else v.set(a, y + h, c, STEEL);
            if (open && r.chance(.7)) v.set(a + out.getStepX(), y + h, c + out.getStepZ(), "iron_trapdoor[open=true,facing=" + (along ? i == 1 ? "north" : "south" : i == 1 ? "west" : "east").replace("north", "south").replace("west", "east") + "]");
        }
        if (!open) return;
        int n = r.i(1, 3);
        for (int k = 0; k < 5; k++) {
            int i = r.i(1, 2), j = r.i(3, len - 2), a = along ? x + j : x + i, c = along ? z + i : z + j;
            if (!v.empty(a, y + 1, c)) continue;
            if (k < n) m.loot(a, y + 1, c, table); else v.set(a, y + 1, c, r.pick("create:cardboard_block|composter", "hay_block", "barrel", "cobweb"));
        }
    }

    /** Pila de contenedores con sitio para nx * nz; cada uno apila hasta top. */
    static void stack(Vox v, Rooms m, int x, int y, int z, int nx, int nz, int len, boolean along, int top, double fill, String... tables) {
        Rand r = m.r;
        for (int a = 0; a < nx; a++) for (int b = 0; b < nz; b++) {
            int n = 0;
            while (n < top && r.chance(n == 0 ? fill : fill * .8)) n++;
            for (int k = 0; k < n; k++) container(v, m, x + a * (along ? len + 1 : 4), y + k * 4, z + b * (along ? 4 : len + 1), len, along, r.pick(PAINT), k == 0 ? r.chance(.55) : r.chance(.15), r.pick(tables));
        }
    }

    /** Quemado: ennegrece lo macizo alrededor de un punto. */
    static void scorch(Vox v, long seed, double cx, double cy, double cz, double rad) {
        B.Mix m = B.mix("black_concrete*3,polished_basalt*2,blackstone*3,coal_block,gray_concrete_powder*2,cobbled_deepslate*2");
        int R = (int) rad + 1;
        for (int y = (int) cy - R; y <= cy + R; y++) for (int z = (int) cz - R; z <= cz + R; z++) for (int x = (int) cx - R; x <= cx + R; x++) {
            if (!v.solid(x, y, z) || (v.trait(x, y, z) & Vox.KEEP) != 0) continue;
            double d = Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy) + (z - cz) * (z - cz)) / rad;
            if (d < .55 + .6 * Noise.n3(seed, x * .2, y * .2, z * .2)) v.set(x, y, z, m.at(seed, x, y, z));
        }
    }

    static void line(Vox v, double x0, double y0, double z0, double x1, double y1, double z1, B.Mix m, long seed) {
        int n = (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.max(Math.abs(y1 - y0), Math.abs(z1 - z0))));
        for (int k = 0; k <= n; k++) {
            double t = n == 0 ? 0 : (double) k / n;
            int x = (int) Math.round(x0 + (x1 - x0) * t), y = (int) Math.round(y0 + (y1 - y0) * t), z = (int) Math.round(z0 + (z1 - z0) * t);
            v.set(x, y, z, m.at(seed, x, y, z));
        }
    }

    /** Lámpara de pie. */
    static void lamp(Vox v, int x, int y, int z, int h, boolean lit) {
        for (int k = 0; k < h; k++) v.set(x, y + k, z, "polished_deepslate_wall");
        v.set(x, y + h, z, "createdeco:yellow_iron_lamp[facing=up,lit=" + lit + "]|lantern");
    }

    static boolean room(Vox v, int x, int y, int z) { return v.empty(x, y, z) && v.empty(x, y + 1, z) && v.solid(x, y - 1, z); }
}
