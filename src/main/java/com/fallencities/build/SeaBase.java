package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Base submarina principal, de 80x64. La capa G es el suelo de la planta de los túneles; lo de fuera queda sin definir, que es agua.
 * Primero se calcula lo macizo ({@link #mass}) y después se vacía por dentro dejando siempre pared entera, así que no puede entrar el mar.
 * Alturas: módulo colgado (G-6), planta de túneles (G), planta de los ventanales (G+6) y torretas (G+12). El frente es el norte; la esquina de la imagen, la noreste.
 */
public final class SeaBase {
    public static final int W = 80, D = 64, G = 12, H = 21;
    /** Zapatas de los pilares: x, z, lado. El fuste, dos más estrecho por cada lado, llega a la capa 0; de ahí al fondo del foso, con su zapata, lo continúa SeaBaseGen con {@link #LEG_MIX}. */
    public static final int[][] LEGS = {{68, 2, 9}, {51, 2, 9}, {68, 19, 9}, {68, 38, 9}, {68, 52, 9}, {51, 52, 9}, {51, 34, 9}, {3, 38, 9}, {3, 52, 9}, {24, 52, 9}, {20, 34, 9}, {9, 20, 9}, {4, 2, 7}, {20, 2, 7}};
    public static final String LEG_MIX = "stone*18,andesite*3,mossy_cobblestone";
    /** Pozo de acceso: esquina, lado y capa del techo que hay que abrir. Por debajo, aire hasta el suelo G. */
    public static final int SHAFT_X = 37, SHAFT_Z = 29, SHAFT = 7, SHAFT_TOP = G + 11;

    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, WE = Direction.WEST;
    private static final String ROOF = "smooth_stone*14,polished_diorite*2", GREEN = "mossy_cobblestone*2,moss_block*2,mossy_stone_bricks,tuff", FRAME = "polished_deepslate", JOINT = "polished_andesite", STEEL = SeaPods.METAL;
    /** Cuerpos de arriba: x0, z0, x1, z1, chaflán. Frente, trasero, oeste, dos del centro y el del invernadero. */
    private static final int[][] UP = {{49, 1, 78, 28, 4}, {50, 36, 78, 62, 4}, {10, 12, 34, 30, 4}, {14, 10, 64, 36, 2}, {30, 28, 64, 52, 2}, {2, 36, 34, 62, 4}};
    /** Entrante de cada cuerpo desde G+2; 99 = ya no hay. */
    private static final int[][] INS = {{2, 1, 0, 0, 0, 0, 0, 0, 0, 1, 3, 99}, {2, 1, 0, 0, 0, 0, 0, 0, 0, 1, 3, 99}, {2, 1, 0, 0, 0, 0, 0, 0, 1, 3, 99, 99}, {99, 1, 0, 0, 0, 0, 0, 0, 0, 0, 99, 99}, {99, 1, 0, 0, 0, 0, 0, 0, 0, 0, 99, 99}, {2, 1, 0, 0, 0, 0, 0, 0, 1, 3, 99, 99}};
    /** Planta de los túneles, metida hacia dentro. */
    private static final int[][] LOW = {{18, 14, 60, 48, 3}, {54, 6, 73, 23, 4}, {55, 41, 73, 57, 4}, {7, 42, 28, 57, 4}, {14, 16, 30, 26, 3}};
    private static final int[][] NECK = {{37, 0, 43, 16}, {37, 46, 43, 63}, {0, 29, 20, 35}, {58, 29, 79, 35}}, COLLAR = {{36, 0, 44, 1}, {36, 62, 44, 63}, {0, 28, 1, 36}, {78, 28, 79, 36}};
    private static final int[] POD = {26, 12, 48, 30, 3}, TERRACE = {3, 1, 28, 15, 3}, LINK = {14, 11, 20, 17};
    /** Torretas: x0, z0, x1, z1, última capa sobre G. */
    private static final int[][] TOP = {{54, 5, 71, 22, 20}, {57, 42, 72, 57, 19}, {14, 14, 29, 27, 18}};
    private static final int PX = 15, PZ = 8;

    private final Vox v = new Vox(W, G + H, D, G);
    private final boolean[][][] mass = new boolean[G + H + 1][W][D];
    private final Rand r;
    private final long s;
    private final Rooms m;

    public static Vox make(long seed, Theme th) { return new SeaBase(seed).build(); }

    /** Estado, y ala inundada de la dañada. */
    private final int state, wing;

    private SeaBase(long seed) { state = state(seed); wing = new Rand(seed).fork(24).i(3); r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); m.mess = .7; }

    /** Estado de la base según su semilla: 0 = entera (45 %), 1 = dañada (35 %), 2 = en ruinas (20 %). */
    public static int state(long seed) { double d = new Rand(seed).fork(23).d(); return d < .45 ? 0 : d < .8 ? 1 : 2; }

    private Vox build() {
        shell();
        slopes();
        legs();
        hollow();
        windows();
        pavilion();
        mouths();
        inside();
        decay();
        rails();
        outside();
        if (state > 0) { drown(); breaches(); SeaPods.loose(v, 72, 6, this::dry); }
        SeaPods.flat(v);
        Finish.connect(v);
        return v;
    }

    /* ---------- volumen ---------- */

    /** Distancia hacia dentro desde el borde de un rectángulo con las esquinas en bisel; negativa = fuera. */
    private static int in(int[] b, int x, int z) {
        int a = Math.min(x - b[0], b[2] - x), c = Math.min(z - b[1], b[3] - z);
        return Math.min(Math.min(a, c), Math.floorDiv((a + c - b[4]) * 5, 7));
    }

    private static boolean box(int[] b, int x, int z) { return x >= b[0] && z >= b[1] && x <= b[2] && z <= b[3]; }

    private static double pav(int x, int z) { return Math.hypot(x - PX, z - PZ); }

    private static int turret(int[] t, int h, int x, int z) { return in(new int[]{t[0], t[1], t[2], t[3], 1}, x, z) - (h - 12) / 2; }

    private static boolean mass(int x, int h, int z) {
        if (h >= 2 && h <= 13) for (int k = 0; k < UP.length; k++) if (in(UP[k], x, z) >= INS[k][h - 2]) return true;
        if (h == 12) { // pretil del cuerpo central
            int a = Math.max(in(UP[3], x, z), in(UP[4], x, z));
            if (a == 0 && in(UP[0], x, z) < 0 && in(UP[1], x, z) < 0 && in(UP[2], x, z) < 0) return true;
        }
        if (h >= -2 && h <= 5) for (int[] b : LOW) if (in(b, x, z) >= (h == -2 ? 1 : 0)) return true;
        if (h >= -1 && h <= 5) for (int[] b : NECK) if (box(b, x, z)) return true;
        if (h >= -2 && h <= 6) for (int[] b : COLLAR) if (box(b, x, z)) return true;
        if (h >= -7 && h <= -1 && in(POD, x, z) >= (h == -7 ? 1 : 0)) return true;
        if (h >= -2 && h <= 0 && in(TERRACE, x, z) >= (h == -2 ? 1 : 0)) return true;
        if (h >= 0 && h <= 5 && box(LINK, x, z)) return true;
        if (h >= 1 && h <= 9 && pav(x, z) < (h < 7 ? 6.5 : h == 7 ? 5.6 : h == 8 ? 4.5 : 2.7)) return true;
        if (h >= 12) for (int[] t : TOP) if (h <= t[4] && turret(t, h, x, z) >= 0) return true;
        return false;
    }

    private boolean is(int x, int y, int z) { return x >= 0 && z >= 0 && y >= 0 && x < W && z < D && y < G + H && mass[y][x][z]; }

    /** ¿Es macizo todo el cuadrado de radio q alrededor, en esa capa? */
    private boolean thick(int x, int y, int z, int q) { for (int a = -q; a <= q; a++) for (int b = -q; b <= q; b++) if (!is(x + a, y, z + b)) return false; return true; }

    private void shell() {
        for (int y = 0; y < G + H; y++) for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) mass[y][x][z] = mass(x, y - G, z);
        for (int y = 0; y < G + H; y++) for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) if (is(x, y, z)) v.set(x, y, z, skin(x, y, z, !is(x, y + 1, z) && y > G + 5));
    }

    /** Hormigón por paños de encofrado, con la junta marcada, tejados claros y verdín hacia abajo. */
    private BlockState skin(int x, int y, int z, boolean roof) {
        if (roof && (y < G + 12 || top(x, y, z))) return B.mix(ROOF).at(s, x, y, z);
        if (y < G - 2 && Noise.n3(s ^ 11, x * .2, y * .3, z * .2) > .76 && Rand.at(s ^ 12, x, y, z) < .6) return B.mix(GREEN).at(s, x, y, z);
        if (Math.floorMod(y - G, 4) == 0) return B.s(JOINT);
        double n = Noise.n3(s ^ 14, x * .09, y * .13, z * .09) + .12 * Rand.at(s ^ 13, x, y, z);
        return B.s(n > .76 ? "andesite" : "stone");
    }

    /** ¿Es lo alto de una torreta o de un tejado, y no un escalón de sus lados? */
    private static boolean top(int x, int y, int z) { for (int[] t : TOP) if (turret(t, 12, x, z) >= 0) return y == G + t[4]; return true; }

    /** Suaviza los faldones con losas inundadas por encima del tejado entero. */
    private void slopes() {
        BlockState slab = B.s("smooth_stone_slab[type=bottom,waterlogged=true]");
        for (int k : new int[]{0, 1, 2, 5}) for (int h = 9; h <= 13; h++) {
            int a = INS[k][h - 3], b = INS[k][h - 2];
            if (b <= a) continue;
            for (int x = UP[k][0]; x <= UP[k][2]; x++) for (int z = UP[k][1]; z <= UP[k][3]; z++) {
                int d = in(UP[k], x, z);
                if (d >= a && d >= b - 2 && d < b && v.get(x, G + h, z) == null && is(x, G + h - 1, z)) v.set(x, G + h, z, slab);
            }
        }
    }

    /** Fuste y capitel que se abre hasta topar con la base. */
    private void legs() {
        for (int[] l : LEGS) for (int h = -G; h <= 3; h++) {
            int o = h < -2 ? 2 : -h - 1; // <0 = más ancho que la zapata
            for (int x = l[0] + o; x < l[0] + l[2] - o; x++) for (int z = l[1] + o; z < l[1] + l[2] - o; z++) {
                if (!v.in(x, G + h, z) || v.get(x, G + h, z) != null) continue;
                if (o < 1) { boolean up = false; for (int y = h + 1; y <= 4 && !up; y++) up = is(x, G + y, z); if (!up && h > -3) continue; }
                v.set(x, G + h, z, h == -3 ? B.s("polished_andesite") : skin(x, G + h, z, false));
            }
        }
    }

    /* ---------- vacío interior ---------- */

    private void hollow() {
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            if (in(POD, x, z) >= 2) v.fill(x, G - 5, z, x, G - 1, z, B.AIR);
            if (thick(x, G + 1, z, 2)) { boolean low = pav(x, z) < 6 || box(LINK, x, z); for (int[] b : LOW) low |= in(b, x, z) >= 2; v.fill(x, G + 1, z, x, G + (low ? 5 : 3), z, B.AIR); }
            for (int h = 7; h <= 11; h++) if ((z > 13 || pav(x, z) > 7) && thick(x, G + h, z, 2) && thick(x, G + h + 1, z, 1)) v.set(x, G + h, z, B.AIR);
            for (int[] t : TOP) for (int h = 13; h < t[4]; h++) if (turret(t, h, x, z) >= 1 && turret(t, h + 1, x, z) >= 1) v.set(x, G + h, z, B.AIR);
        }
    }

    /** Ventanal retranqueado: una capa de hueco, los cristales detrás y sus montantes. f = hacia fuera; at = línea de la fachada. */
    private void window(int from, int to, int at, Direction f, int lo, int hi) {
        boolean along = f.getAxis() == Direction.Axis.Z;
        for (int c = from, bay = 0; c <= to; c++) {
            boolean post = (c - from) % 4 == 3 && c < to;
            if (post) bay++;
            double on = Rand.at(s ^ 21, at * 100 + bay, from, lo);
            int x = along ? c : at, z = along ? at : c, bx = f.getStepX(), bz = f.getStepZ();
            for (int h = lo; h <= hi; h++) {
                v.set(x, G + h, z, (BlockState) null);
                v.set(x - bx, G + h, z - bz, post ? FRAME : on > .93 ? "gray_stained_glass" : "light_blue_stained_glass");
            }
            // línea de luz pegada por dentro a lo alto del cristal
            if (!post && on < .68 && v.empty(x - 2 * bx, G + hi, z - 2 * bz)) v.set(x - 2 * bx, G + hi, z - 2 * bz, "sea_lantern");
        }
    }

    private void windows() {
        window(54, 72, 1, N, 8, 10); window(6, 24, 78, E, 8, 10); window(6, 8, 49, WE, 8, 10);
        window(35, 47, 10, N, 8, 10); window(20, 33, 10, N, 8, 10); window(35, 48, 52, SO, 8, 10); window(29, 35, 64, E, 8, 10); window(31, 34, 14, WE, 8, 10);
        window(41, 57, 78, E, 8, 10); window(55, 73, 62, SO, 8, 10);
        window(17, 25, 10, WE, 7, 8); window(41, 57, 2, WE, 7, 9); window(7, 29, 62, SO, 7, 9);
        window(31, 44, 12, N, -4, -2); window(17, 25, 48, E, -4, -2);
    }

    private void pavilion() {
        for (int x = PX - 7; x <= PX + 7; x++) for (int z = PZ - 7; z <= PZ + 7; z++) {
            double d = pav(x, z);
            if (d < 5.4) { v.fill(x, G + 1, z, x, G + 5, z, B.AIR); if (d < 4.4) v.set(x, G + 6, z, B.AIR); }
            else if (d < 6.5 && z < 12) {
                double a = Math.toDegrees(Math.atan2(z - PZ, x - PX)) + 360;
                if (a % 45 > 8 && a % 45 < 37) v.fill(x, G + 2, z, x, G + 4, z, "light_blue_stained_glass"); else v.fill(x, G + 1, z, x, G + 5, z, "smooth_stone");
            }
        }
        for (int[] q : new int[][]{{PX - 2, PZ}, {PX + 2, PZ}, {PX, PZ - 2}}) v.set(q[0], G + 7, q[1], "sea_lantern");
        Rand q = r.fork(5);
        for (int x = TERRACE[0]; x <= TERRACE[2]; x++) for (int z = TERRACE[1]; z <= TERRACE[3]; z++) {
            if (in(TERRACE, x, z) < 0 || v.get(x, G + 1, z) != null) continue;
            BlockState b = B.set(B.s(Works.RAIL), "waterlogged", "true"); boolean any = false;
            for (Direction d : Direction.Plane.HORIZONTAL) if (in(TERRACE, x + d.getStepX(), z + d.getStepZ()) < 0 && !is(x + d.getStepX(), G + 1, z + d.getStepZ()) && !is(x + d.getStepX(), G, z + d.getStepZ())) { any = true; b = B.set(b, d.getName(), "true"); }
            if (any && !q.chance(.08)) v.set(x, G + 1, z, b);
        }
    }

    /** Bocas de los túneles: hueco de 3x3 hasta el borde de la caja. */
    private void mouths() {
        v.fill(39, G + 1, 0, 41, G + 3, 16, B.AIR); v.fill(39, G + 1, 46, 41, G + 3, 63, B.AIR);
        v.fill(0, G + 1, 31, 20, G + 3, 33, B.AIR); v.fill(58, G + 1, 31, 79, G + 3, 33, B.AIR);
        // marco de la boca y, algo más adentro, la compuerta corrida dentro del muro
        for (int k = -2; k <= 2; k++) for (int h = 0; h <= 4; h++) {
            if (Math.abs(k) < 2 && h > 0 && h < 4) continue;
            for (int e : new int[]{0, 5}) {
                BlockState b = B.s(e == 0 ? FRAME : (k + h & 1) == 0 ? "yellow_concrete" : "black_concrete");
                v.set(40 + k, G + h, e, b); v.set(40 + k, G + h, D - 1 - e, b); v.set(e, G + h, 32 + k, b); v.set(W - 1 - e, G + h, 32 + k, b);
            }
        }
        for (int e = 6; e < 9; e++) for (int h = 1; h < 4; h++) { v.set(38, G + h, e, STEEL); v.set(42, G + h, D - 1 - e, STEEL); v.set(e, G + h, 34, STEEL); v.set(W - 1 - e, G + h, 30, STEEL); }
    }

    /* ---------- interior ---------- */

    private static BlockState lining(long s, int x, int y, int z) {
        int h = Math.floorMod(y - G, 6);
        return B.mix(h == 1 ? "gray_concrete*8,polished_deepslate" : h == 2 ? "cyan_terracotta" : "white_concrete*14,smooth_quartz*2,calcite").at(s, x, y, z);
    }

    private boolean air(int x, int y, int z) { BlockState b = v.get(x, y, z); return b != null && b.isAir(); }

    private boolean wat(int x, int y, int z) { BlockState b = v.get(x, y, z); return b != null && B.key(b).equals("water"); }

    /** ¿Da al mar por algún lado? */
    private boolean wet(int x, int y, int z) { for (Direction d : Direction.values()) if (v.get(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ()) == null) return true; return false; }

    /** Tabique entre dos puntos, solo donde hay hueco. h = suelo respecto a G. */
    private void wall(int x0, int z0, int x1, int z1, int h) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = G + h + 1; y <= G + h + 5; y++) if (air(x, y, z)) v.set(x, y, z, lining(s, x, y, z));
    }

    /** Paso abierto de n de ancho y 3 de alto, con marco de acero. f = eje que cruza. */
    private void gap(int x, int z, int h, Direction f, int n) {
        boolean along = f.getAxis() == Direction.Axis.Z;
        for (int k = -1; k <= n; k++) for (int y = 1; y <= 4; y++) {
            int a = along ? x + k : x, c = along ? z : z + k;
            boolean in = k >= 0 && k < n;
            if (in && y < 4) { v.set(a, G + h + y, c, B.AIR); m.keepOpen(a, c); } else if (v.solid(a, G + h + y, c)) v.set(a, G + h + y, c, in ? "yellow_concrete" : STEEL);
        }
    }

    private void door(int x, int z, int h, Direction f) {
        boolean along = f.getAxis() == Direction.Axis.Z;
        for (int k = -1; k <= 1; k += 2) v.fill(along ? x + k : x, G + h + 1, along ? z : z + k, along ? x + k : x, G + h + 2, along ? z : z + k, STEEL);
        v.set(x, G + h + 3, z, r.chance(.5) ? "sea_lantern" : "redstone_lamp");
        v.door(x, G + h + 1, z, "createdeco:industrial_iron_door|spruce_door", f, r.chance(.7), false);
        m.keepOpen(x, z);
    }

    private void floor(int x0, int z0, int x1, int z1, int h, String mix) {
        B.Mix q = B.mix(mix);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (v.solid(x, G + h, z) && air(x, G + h + 1, z)) v.set(x, G + h, z, q.at(s, x, h, z));
    }

    /** Escalera de ida y vuelta, con la entrada despejada en todas sus plantas. */
    private void stairs(int x, int z, int h, int n, Direction d) {
        Works.tower(v, x, z, G + h, 6, n, d, "polished_andesite", null);
        Direction l = d.getClockWise();
        for (int i = 0; i < 5; i++) for (int j = -2; j < 7; j++) m.keepOpen(x + l.getStepX() * i + d.getStepX() * j, z + l.getStepZ() * i + d.getStepZ() * j);
    }

    private boolean free(int x, int y, int z) { return air(x, y, z) && air(x, y + 1, z) && v.solid(x, y - 1, z); }

    private void loot(int x, int z, int h, String t) { for (int k = 0; k < 60; k++) { int a = x + (k == 0 ? 0 : r.i(-2, 2)), c = z + (k == 0 ? 0 : r.i(-2, 2)); if (free(a, G + h + 1, c)) { m.loot(a, G + h + 1, c, t); return; } } }

    private void mob(int x, int z, int h, Mobs.Kind q) { for (int k = 0; k < 60; k++) { int a = x + (k == 0 ? 0 : r.i(-2, 2)), c = z + (k == 0 ? 0 : r.i(-2, 2)); if (free(a, G + h + 1, c)) { m.spawner(a, G + h + 1, c, q); return; } } }

    /** Pone algo si el sitio está libre. */
    private void put(int x, int y, int z, String b) { if (air(x, y, z)) v.set(x, y, z, b); }

    private void inside() {
        for (int y = G - 5; y < G + H - 1; y++) for (int x = 1; x < W - 1; x++) for (int z = 1; z < D - 1; z++) {
            if (!v.solid(x, y, z) || wet(x, y, z)) continue;
            String k = B.key(v.get(x, y, z));
            if (k.equals("sea_lantern") || k.equals("polished_deepslate") || k.contains("concrete")) continue;
            boolean side = false;
            for (Direction d : Direction.Plane.HORIZONTAL) side |= air(x + d.getStepX(), y, z + d.getStepZ());
            if (side) v.set(x, y, z, lining(s, x, y, z));
        }
        // planta de los túneles
        for (int x : new int[]{38, 42}) wall(x, 16, x, 47, 0);
        for (int z : new int[]{30, 34}) wall(18, z, 59, z, 0);
        wall(29, 16, 29, 29, 0); wall(55, 16, 55, 29, 0); wall(48, 35, 48, 46, 0); wall(59, 43, 59, 55, 0); wall(20, 44, 20, 46, 0); wall(21, 46, 28, 46, 0);
        // planta de los ventanales
        wall(32, 12, 32, 30, 6); wall(12, 30, 32, 30, 6); wall(16, 34, 33, 34, 6); wall(33, 35, 33, 50, 6); wall(50, 12, 50, 29, 6); wall(51, 29, 62, 29, 6);
        wall(52, 35, 62, 35, 6); wall(52, 35, 52, 60, 6); wall(62, 36, 62, 43, 6); wall(53, 44, 76, 44, 6); wall(60, 51, 60, 60, 6); wall(53, 51, 60, 51, 6);
        wall(34, 40, 42, 40, 6); wall(42, 40, 42, 50, 6); wall(38, 41, 38, 50, 6);
        floors();
        shaft();
        stairs(33, 22, -6, 2, N); stairs(47, 40, 0, 1, SO); stairs(63, 19, 6, 1, N); stairs(66, 52, 6, 1, N); stairs(22, 24, 6, 1, N);
        gap(38, 25, 0, E, 2); gap(29, 25, 0, E, 2); door(24, 30, 0, N); gap(42, 23, 0, E, 2); gap(55, 18, 0, E, 2); door(57, 30, 0, N);
        gap(38, 38, 0, E, 2); door(26, 34, 0, N); gap(42, 37, 0, E, 2); door(48, 37, 0, E); door(54, 34, 0, N); door(59, 45, 0, E);
        gap(32, 25, 6, E, 2); door(20, 30, 6, N); gap(23, 34, 6, N, 2); door(33, 37, 6, E); gap(50, 21, 6, E, 2);
        door(52, 39, 6, E); gap(52, 46, 6, E, 2); door(68, 44, 6, N); door(56, 51, 6, N); door(36, 40, 6, N); door(40, 40, 6, N);
        lamps();
        pool(); lobby(); clinic(); armory(); engines(); canteen(); labs(); command(); library(); garden(); homes(); turrets(); corridors();
        flooded();
        // la sala redonda se queda vacía: por ella baja el tubo de la superficie
        for (int x = 34; x <= 46; x++) for (int z = 26; z <= 38; z++) if (Math.hypot(x - 40, z - 32) < 5.7) v.fill(x, G + 1, z, x, G + 10, z, B.AIR);
    }

    /** Sala redonda de doble altura bajo el pozo de acceso, con galería acristalada alrededor en la planta de arriba. El centro queda libre para el tubo. */
    private void shaft() {
        for (int x = 33; x <= 47; x++) for (int z = 25; z <= 39; z++) {
            double d = Math.hypot(x - 40, z - 32);
            if (d >= 6.7) continue;
            boolean way = Math.abs(x - 40) < 2 || Math.abs(z - 32) < 2;
            for (int h = 1; h <= 10; h++) {
                if (d < 5.7 || way && h < 4) v.set(x, G + h, z, B.AIR);
                else if (h == 4 && way) v.set(x, G + h, z, "yellow_concrete");
                else v.set(x, G + h, z, h > 7 && h < 10 && (x + z) % 5 != 0 ? B.s("light_blue_stained_glass") : h == 6 ? B.s(STEEL) : lining(s, x, G + h, z));
            }
            if (d < 5.7) v.set(x, G, z, d > 4.4 ? "gray_concrete" : d > 3.4 ? "yellow_concrete" : (x + z) % 2 == 0 ? "smooth_stone" : "polished_andesite");
        }
        for (int[] q : new int[][]{{36, 27}, {44, 27}, {36, 37}, {44, 37}}) for (int h : new int[]{4, 10}) if (v.solid(q[0], G + h, q[1])) v.set(q[0], G + h, q[1], r.chance(.65) ? "sea_lantern" : "redstone_lamp");
    }

    private void floors() {
        floor(0, 0, W - 1, D - 1, 0, "smooth_stone*6,polished_andesite*2");
        for (int x = 0; x < W; x++) if (x < 34 || x > 46) for (int z : new int[]{31, 33}) if (v.solid(x, G, z)) v.set(x, G, z, "gray_concrete");
        for (int z = 0; z < D; z++) if (z < 26 || z > 38) for (int x : new int[]{39, 41}) if (v.solid(x, G, z)) v.set(x, G, z, "gray_concrete");
        floor(16, 16, 28, 29, 0, "white_concrete*4,smooth_quartz*2"); floor(56, 8, 71, 29, 0, "gray_concrete*5,polished_deepslate"); floor(20, 35, 37, 45, 0, "cyan_terracotta*3,light_gray_terracotta"); floor(49, 35, 71, 55, 0, "white_concrete*5,smooth_quartz");
        floor(8, 2, 22, 14, 0, "birch_planks"); floor(28, 14, 46, 28, -6, "polished_andesite*4,smooth_stone*2");
        floor(0, 0, W - 1, D - 1, 6, "smooth_stone*6,polished_andesite*2"); floor(51, 3, 76, 28, 6, "gray_concrete*6,cyan_terracotta"); floor(12, 12, 31, 29, 6, "dark_oak_planks"); floor(4, 35, 32, 60, 6, "moss_block*7,rooted_dirt*3,smooth_stone");
        floor(53, 36, 76, 60, 6, "birch_planks*6,stripped_birch_wood"); floor(34, 41, 37, 50, 6, "white_concrete,cyan_concrete"); floor(33, 24, 48, 39, 6, "gray_wool*6,cyan_wool");
        floor(0, 0, W - 1, D - 1, 12, "polished_andesite*4,smooth_stone");
    }

    /** Luces de techo en cuadrícula; más de la mitad, apagadas. Donde el tejado es de una capa cuelgan, para no asomar por fuera. */
    private void lamps() {
        for (int f : new int[]{-6, 0, 6, 12}) for (int x = 4; x < W - 2; x++) for (int z = 3; z < D - 2; z++) {
            boolean lane = f == 0 && (x == 40 && z % 6 == 3 || z == 32 && x % 6 == 3);
            if (!lane && (x % 5 != 2 || z % 5 != 2) || !air(x, G + f + 1, z) || Math.hypot(x - 40, z - 32) < 6) continue;
            int h = f + 1; while (h < f + 7 && air(x, G + h, z)) h++;
            if (!v.solid(x, G + h, z) || h < f + 4) continue;
            boolean lit = r.chance(.42);
            if (is(x, G + h + 1, z)) v.set(x, G + h, z, lit ? "sea_lantern" : "redstone_lamp"); else if (h > f + 4) v.set(x, G + h - 1, z, "createdeco:yellow_industrial_iron_lamp[facing=down,lit=" + lit + "]|lantern[hanging=true]");
        }
    }

    /** Piscina de inmersión: se sale nadando por debajo del módulo. Encima cuelga un batiscafo. */
    private void pool() {
        int y = G - 6;
        for (int x = 38; x <= 45; x++) for (int z = 16; z <= 26; z++) {
            if (x == 38 || x == 45 || z == 16 || z == 26) { v.set(x, y, z, (x + z) % 2 == 0 ? "yellow_concrete" : "black_concrete"); continue; }
            v.set(x, y, z, "water"); v.set(x, y - 1, z, "water");
        }
        for (int z : new int[]{18, 24}) for (int x : new int[]{39, 44}) v.set(x, y - 1, z, "sea_lantern");
        v.fill(41, G - 1, 14, 41, G - 1, 28, "polished_deepslate"); v.set(41, G - 2, 21, "chain");
        for (int x = 40; x <= 42; x++) for (int z = 19; z <= 23; z++) if (x == 41 || z > 19 && z < 23) v.set(x, G - 3, z, x == 41 && z == 19 ? "light_blue_stained_glass" : (x + z) % 3 == 0 ? "orange_concrete" : "yellow_concrete");
        v.fill(41, G - 4, 20, 41, G - 4, 21, "yellow_concrete");
        for (int z = 15; z < 24; z += 2) { put(28, y + 1, z, STEEL); if (r.chance(.6)) put(28, y + 2, z, STEEL); }
        m.furnish("workshop", 28, 24, 36, 28, y + 1, 5);
        loot(30, 26, -6, "seabase"); loot(46, 15, -6, "bunker"); loot(46, 27, -6, "seabase"); mob(35, 26, -6, Mobs.Kind.SEWER);
    }

    private void lobby() { // vestuario de buceo
        for (int z = 17; z < 24; z += 2) { v.fill(30, G + 1, z, 30, G + 2, z, STEEL); if (r.chance(.5)) put(30, G + 1, z + 1, "barrel"); }
        for (int x = 31; x <= 34; x++) if (r.chance(.8)) put(x, G + 1, 29, "another_furniture:" + m.wood + "_bench[facing=north]|" + m.wood + "_stairs[facing=south]");
        loot(31, 27, 0, "survivor");
    }

    private void clinic() {
        m.furnish("ward", 20, 18, 28, 29, G + 1, 5); m.furnish("ward", 16, 18, 19, 24, G + 1, 5);
        v.fill(22, G + 1, 21, 22, G + 2, 22, "white_stained_glass");
        loot(26, 20, 0, "medicine"); loot(18, 22, 0, "medicine"); loot(22, 27, 0, "seabase"); mob(24, 24, 0, Mobs.Kind.WALKERS);
        // pabellón: mirador con butacas de cara a una mesa
        for (Direction d : new Direction[]{N, WE, E}) for (int k = -1; k <= 1; k += 2) { int x = PX + d.getStepX() * 3 + d.getStepZ() * k, z = PZ + d.getStepZ() * 3 + d.getStepX() * k; if (free(x, G + 1, z)) m.sofa(x, G + 1, z, d.getOpposite()); }
        m.table(PX, G + 1, PZ); m.onTable(PX, G + 2, PZ); loot(PX + 3, PZ + 3, 0, "office");
        for (int k = 0; k < 14; k++) { int x = PX + r.i(-5, 5), z = PZ + r.i(-5, 3); if (free(x, G + 1, z)) v.set(x, G + 1, z, r.pick("moss_carpet", "light_gray_carpet", "white_carpet")); }
    }

    private void armory() {
        m.furnish("storage", 43, 16, 54, 24, G + 1, 5); m.furnish("armory", 45, 25, 54, 29, G + 1, 5);
        loot(52, 27, 0, "bunker"); loot(46, 18, 0, "seabase"); mob(49, 23, 0, Mobs.Kind.WALKERS);
    }

    /** Sala de máquinas de Create: tres grupos, dos depósitos y tuberías. */
    private void engines() {
        for (int x = 60; x <= 68; x += 4) {
            v.fill(x, G + 1, 9, x + 2, G + 1, 13, "gray_concrete"); v.fill(x, G + 2, 10, x + 2, G + 3, 13, B.mix("cyan_terracotta*3,cyan_concrete"), s);
            v.set(x + 1, G + 2, 14, "create:flywheel[axis=z]|iron_block"); v.set(x + 1, G + 2, 15, "create:shaft[axis=z]|iron_bars"); v.set(x + 1, G + 2, 16, "create:mechanical_pump[facing=south]|iron_block"); v.set(x + 1, G + 1, 16, "create:andesite_casing|iron_block");
            v.fill(x + 1, G + 4, 11, x + 1, G + 5, 11, "polished_basalt");
        }
        B.Mix tank = B.mix("waxed_exposed_cut_copper*3,waxed_weathered_cut_copper*2,waxed_cut_copper");
        for (int x : new int[]{63, 69}) for (int a = -1; a <= 2; a++) for (int b = -1; b <= 2; b++) if (!((a == -1 || a == 2) && (b == -1 || b == 2))) for (int h = 1; h <= 4; h++) if (air(x + a, G + h, 19 + b)) v.set(x + a, G + h, 19 + b, h == 1 ? B.s("gray_concrete") : tank.at(s, x + a, h, b));
        for (int x = 57; x <= 71; x++) if (air(x, G + 5, 17)) v.set(x, G + 5, 17, tank.at(s, x, 5, 17));
        for (int z = 22; z < 28; z += 2) for (int h = 1; h < 4; h++) put(58, G + h, z, z % 4 == 0 ? "create:railway_casing|iron_block" : "observer");
        loot(57, 10, 0, "industrial"); loot(70, 16, 0, "seabase"); loot(57, 27, 0, "tools"); mob(58, 13, 0, Mobs.Kind.SPECIAL);
    }

    private void canteen() {
        m.furnish("restaurant", 20, 35, 37, 45, G + 1, 5);
        loot(34, 36, 0, "food"); loot(22, 42, 0, "seabase"); mob(30, 40, 0, Mobs.Kind.WALKERS);
    }

    private void labs() {
        m.furnish("lab", 49, 35, 58, 46, G + 1, 5); m.furnish("lab", 60, 43, 71, 55, G + 1, 5);
        int bad = r.i(4); // tanques de muestras; uno, reventado
        for (int k = 0; k < 4; k++) {
            int x = 62 + k * 3, z = 50;
            v.set(x, G + 1, z, STEEL); if (k != bad) v.set(x, G + 5, z, STEEL);
            String c = r.pick("lime_stained_glass", "cyan_stained_glass");
            for (int h = 2; h < 5; h++) v.set(x, G + h, z, k != bad ? c : h == 2 ? "white_stained_glass" : "air");
            if (k == bad) put(x, G + 1, z + 1, "moss_carpet");
        }
        loot(52, 42, 0, "lab"); loot(64, 46, 0, "lab"); loot(69, 53, 0, "seabase"); mob(65, 53, 0, Mobs.Kind.INFECTED_LAB); mob(54, 40, 0, Mobs.Kind.WALKERS);
    }

    /** Pupitre con su pantalla y su silla. f = hacia dónde mira quien se sienta. */
    private void desk(int x, int z, int h, Direction f, boolean chair) {
        int y = G + h + 1;
        if (!free(x, y, z)) return;
        v.set(x, y, z, r.pick("gray_concrete", "polished_deepslate", STEEL));
        double k = r.d();
        v.set(x, y + 1, z, k < .4 ? "black_stained_glass_pane" : k < .6 ? "lever[face=floor,facing=north]" : k < .75 ? "stone_button[face=floor]" : k < .85 ? "redstone_torch[lit=false]" : "white_carpet");
        int a = x - f.getStepX(), c = z - f.getStepZ();
        if (chair && r.chance(.75) && free(a, y, c)) m.chair(a, y, c, r.chance(.8) ? f : f.getClockWise());
    }

    /** Sala de mando: pupitres ante los dos ventanales de la esquina, mesa de cartas iluminada y panel mural. */
    private void command() {
        for (int x = 55; x <= 72; x++) if (x % 5 != 4) desk(x, 5, 6, N, x % 2 == 0);
        for (int z = 8; z <= 22; z++) if (z % 5 != 3) desk(74, z, 6, E, z % 2 == 0);
        for (int x = 54; x <= 62; x++) if (x != 58) desk(x, 11, 6, N, x % 2 == 0);
        for (int x = 55; x <= 60; x++) for (int z = 15; z <= 17; z++) v.set(x, G + 7, z, x == 55 || x == 60 || z != 16 ? "polished_deepslate" : "light_blue_stained_glass");
        v.fill(56, G + 6, 16, 59, G + 6, 16, "sea_lantern");
        for (int x = 53; x <= 61; x++) for (int h = 8; h <= 10; h++) if (v.solid(x, G + h, 29)) v.set(x, G + h, 29, h == 9 && x % 4 == 1 ? "sea_lantern" : (x + h) % 4 == 0 ? "cyan_concrete" : "black_concrete");
        m.loot(55, G + 7, 28, "seabase"); m.loot(59, G + 7, 28, "bunker"); loot(65, 24, 6, "seabase"); loot(73, 24, 6, "office"); mob(60, 22, 6, Mobs.Kind.SPECIAL);
    }

    private void library() {
        m.furnish(r.chance(.5) ? "library" : "meeting", 13, 14, 20, 28, G + 7, 4); m.furnish("office", 27, 14, 31, 23, G + 7, 4);
        loot(30, 28, 6, "office"); loot(14, 21, 6, "library"); mob(17, 27, 6, Mobs.Kind.WALKERS);
        m.furnish("living", 38, 12, 49, 22, G + 7, 4);
    }

    /** Invernadero: bancales comidos por el musgo, árboles y lucernario. */
    private void garden() {
        for (int z = 38; z <= 57; z += 4) for (int x = 6; x <= 30; x++) {
            if (x % 9 == 4 || x % 9 == 5 || z < 45 && x < 14) continue;
            boolean rim = x % 9 == 6 || x % 9 == 3;
            for (int b = 0; b < 2; b++) {
                if (!free(x, G + 7, z + b)) continue;
                v.set(x, G + 7, z + b, rim ? "polished_andesite" : r.chance(.7) ? "moss_block" : "rooted_dirt");
                if (rim) { if (r.chance(.3)) v.set(x, G + 8, z + b, "moss_carpet"); continue; }
                double k = r.d();
                if (k < .8) v.set(x, G + 8, z + b, k < .2 ? "azalea" : k < .3 ? "flowering_azalea" : k < .5 ? "fern" : k < .68 ? "short_grass" : k < .75 ? "dead_bush" : "flowering_azalea_leaves[persistent=true]");
            }
        }
        for (int[] q : new int[][]{{17, 47}, {25, 56}, {20, 37}}) {
            int x = q[0] + r.i(-1, 1), z = q[1];
            v.set(x, G + 6, z, "rooted_dirt"); v.fill(x, G + 7, z, x, G + 9, z, "oak_log");
            for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) for (int h = 9; h <= 10; h++) if (Math.abs(a) + Math.abs(b) < 13 - h && r.chance(.8)) put(x + a, G + h, z + b, r.chance(.7) ? "azalea_leaves[persistent=true]" : "flowering_azalea_leaves[persistent=true]");
        }
        for (int x = 9; x <= 27; x++) for (int z = 44; z <= 54; z++) if (in(UP[5], x, z) >= 5 && is(x, G + 11, z) && !is(x, G + 12, z) && x % 6 != 2 && z % 6 != 1) v.set(x, G + 11, z, r.chance(.8) ? "light_blue_stained_glass" : "cyan_stained_glass");
        loot(24, 42, 6, "farm"); loot(8, 50, 6, "seabase"); loot(28, 58, 6, "food"); mob(15, 52, 6, Mobs.Kind.WALKERS);
    }

    private void homes() {
        m.furnish("bedroom", 53, 36, 61, 43, G + 7, 4); m.furnish("bedroom", 63, 38, 76, 43, G + 7, 4); m.furnish("bedroom", 53, 52, 59, 60, G + 7, 4);
        m.furnish("living", 61, 53, 76, 60, G + 7, 4); m.furnish(r.chance(.5) ? "meeting" : "class", 53, 45, 64, 50, G + 7, 4);
        m.furnish("bath", 34, 41, 37, 50, G + 7, 4); m.furnish("bedroom", 39, 41, 41, 50, G + 7, 4);
        loot(74, 41, 6, "home"); loot(55, 42, 6, "clothes"); loot(73, 58, 6, "seabase"); mob(63, 57, 6, Mobs.Kind.WALKERS); mob(70, 40, 6, Mobs.Kind.WALKERS);
    }

    private void turrets() {
        int y = G + 13;
        m.furnish("server", 56, 7, 61, 19, y, 5); loot(59, 20, 12, "seabase"); loot(68, 9, 12, "electronics"); mob(67, 9, 12, Mobs.Kind.SPECIAL); // la grande: sonar
        for (int z = 46; z <= 53; z += 4) { v.fill(60, y, z, 62, y + 2, z + 1, "create:industrial_iron_block|iron_block"); v.set(61, y + 1, z - 1, "create:encased_fan[facing=north]|iron_trapdoor[open=true]"); } // la trasera: ventilación
        loot(59, 54, 12, "industrial"); loot(64, 44, 12, "tools"); mob(64, 55, 12, Mobs.Kind.WALKERS);
        v.fill(17, y, 18, 19, y + 1, 21, "waxed_weathered_cut_copper"); // la del oeste: cisterna y radio
        loot(18, 24, 12, "seabase"); desk(27, 25, 12, SO, false); desk(28, 25, 12, SO, true);
    }

    private void corridors() {
        for (int[] q : new int[][]{{40, 20}, {40, 44}, {24, 32}, {54, 32}}) for (int k = 0; k < 5; k++) { int x = q[0] + r.i(-4, 4), z = q[1] + r.i(-4, 4); if (free(x, G + 1, z)) v.set(x, G + 1, z, r.pick("light_gray_carpet", "white_carpet", "gravel", "stone_button[face=floor]", "moss_carpet")); }
        mob(20, 32, 6, Mobs.Kind.WALKERS);
    }

    /** Sala inundada bajo el invernadero: compuerta cerrada por dentro y una grieta al mar en el muro oeste. */
    private void flooded() {
        for (int x = 9; x <= 28; x++) for (int z = 43; z <= 56; z++) if (x < 20 || z > 46) for (int h = 1; h <= 5; h++) if (air(x, G + h, z)) {
            for (Direction d : Direction.Plane.HORIZONTAL) { int a = x + d.getStepX(), c = z + d.getStepZ(); if (air(a, G + h, c) && !(a <= 28 && c >= 43 && (a < 20 || c > 46))) v.set(a, G + h, c, lining(s, a, G + h, c)); }
            v.set(x, G + h, z, "water");
        }
        for (int[] q : new int[][]{{13, 46}, {16, 53}, {23, 49}, {24, 53}}) for (int k = 0; k < 5; k++) { int x = q[0] + r.i(-1, 1), z = q[1] + r.i(-1, 1); if (wat(x, G + 1, z)) v.set(x, G + 1, z, r.pick("create:andesite_casing|smooth_stone", "barrel", "spruce_planks", "mossy_cobblestone", STEEL)); }
        if (wat(12, G + 1, 49)) m.spawner(12, G + 1, 49, Mobs.Kind.SEWER);
        int n = 0;
        for (int k = 0; k < 200 && n < 4; k++) { int x = r.i(13, 25), z = r.i(47, 54); if (wat(x, G + 1, z)) m.loot(x, G + 1, z, new String[]{"seabase", "seabase", "bunker", "lab"}[n++]); }
        for (int k = 0; k < 40; k++) {
            int x = r.i(10, 26), z = r.i(44, 55);
            if (!wat(x, G + 1, z) || !v.solid(x, G, z)) continue;
            v.set(x, G, z, "moss_block");
            if (r.chance(.5)) v.set(x, G + 1, z, "seagrass"); else if (r.chance(.4)) { v.fill(x, G + 1, z, x, G + 2, z, "kelp_plant"); v.set(x, G + 3, z, "kelp"); } else v.set(x, G + 1, z, "sea_pickle[pickles=" + r.i(1, 3) + ",waterlogged=true]");
        }
        for (int x = 23; x <= 25; x++) for (int h = 1; h <= 3; h++) v.set(x, G + h, 46, x == 24 && h < 3 ? STEEL : (x + h) % 2 == 0 ? "yellow_concrete" : "black_concrete");
        v.set(24, G + 2, 45, "iron_trapdoor[facing=north,open=true,half=bottom]"); // volante de la compuerta
        // la grieta baja en diagonal hasta salir por debajo del voladizo
        for (int z = 48; z <= 50; z++) for (int x = 6; x <= 9; x++) for (int h = -2; h <= 1; h++) if (is(x, G + h, z) && !(z == 48 && h == 1)) v.set(x, G + h, z, "water");
    }

    /** Óxido, goteras, musgo y algas por dentro. Nada de esto abre huecos: solo cambia lo que no da al mar. */
    private void decay() {
        long q = s ^ 31;
        for (int y = G - 6; y < G + H - 1; y++) for (int x = 1; x < W - 1; x++) for (int z = 1; z < D - 1; z++) {
            if (!v.solid(x, y, z) || (v.trait(x, y, z) & Vox.KEEP) != 0 || wet(x, y, z) || y >= G && Math.abs(x - 40) < 5 && Math.abs(z - 32) < 5) continue;
            String k = B.key(v.get(x, y, z));
            if (k.contains("glass") || k.contains("lamp") || k.contains("lantern") || k.contains("spawner")) continue;
            double n = Noise.n3(q, x * .13, y * .2, z * .13), c = Rand.at(q, x, y, z);
            boolean side = false;
            for (Direction d : Direction.Plane.HORIZONTAL) side |= air(x + d.getStepX(), y, z + d.getStepZ());
            if (side && n > .7 && c < .5) v.set(x, y, z, r.pick("brown_terracotta", "waxed_exposed_cut_copper", "orange_terracotta", "mossy_cobblestone", "moss_block", "light_gray_terracotta"));
            else if (air(x, y + 1, z) && n > .72 && c < .5) { v.set(x, y, z, c < .3 ? "moss_block" : "mossy_cobblestone"); if (c > .12) v.set(x, y + 1, z, c < .4 ? "moss_carpet" : "dead_tube_coral_fan[waterlogged=false]"); }
            else if (air(x, y - 1, z) && air(x, y - 2, z) && air(x, y - 3, z) && n > .66 && c < .1) v.set(x, y - 1, z, c < .05 ? "pointed_dripstone[vertical_direction=down]" : "hanging_roots");
        }
    }

    /** Lo que sigue seco. En ruinas: los pasillos de las cuatro bocas, la sala del tubo, el vestuario y el módulo de la piscina, de modo que siempre se entra y se sale. */
    private boolean dry(int x, int y, int z) {
        int h = y - G;
        if (state == 2) return h < 0 && in(POD, x, z) >= 0 || h <= 5 && (x >= 38 && x <= 42 || z >= 30 && z <= 34 || x >= 30 && x <= 42 && z >= 15 && z <= 30) || Math.hypot(x - 40, z - 32) < 6.7;
        return switch (wing) {
            case 0 -> !(z <= 29 && (h >= 6 ? x >= 50 : h >= 0 && x >= 55)); // máquinas y sala de mando
            case 1 -> !(z >= 35 && (h >= 6 ? x >= 52 : h >= 0 && x >= 48)); // laboratorios y camarotes
            default -> !(z <= 30 && (h >= 6 ? x <= 32 && z < 30 : h >= 0 && x <= 29 && z < 30)); // enfermería, mirador y biblioteca
        };
    }

    private static boolean full(BlockState b) { return SeaPods.full(b); }

    /** Inunda lo que no está seco y cierra con mamparos los pasos entre las dos partes. */
    private void drown() {
        java.util.List<int[]> shut = new java.util.ArrayList<>();
        for (int y = 0; y < G + H; y++) for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
            BlockState b = v.get(x, y, z);
            if (b == null || full(b) || dry(x, y, z)) continue;
            for (Direction d : Direction.values()) {
                int a = x + d.getStepX(), c = y + d.getStepY(), e = z + d.getStepZ(); BlockState o = v.get(a, c, e);
                if (o != null && !full(o) && dry(a, c, e)) { shut.add(new int[]{x, y, z}); break; }
            }
        }
        for (int[] q : shut) v.set(q[0], q[1], q[2], q[1] == G + 2 || q[1] == G + 8 ? "yellow_concrete" : (q[0] + q[2]) % 4 == 0 ? "iron_block" : STEEL);
        BlockState water = B.s("water");
        for (int y = 0; y < G + H; y++) for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
            BlockState b = v.get(x, y, z);
            if (b == null || dry(x, y, z)) continue;
            double c = Rand.at(s ^ 51, x, y, z);
            if (B.key(b).equals("sea_lantern")) { if (c < .85) v.set(x, y, z, "dark_prismarine"); }
            else if (b.hasProperty(BlockStateProperties.WATERLOGGED)) v.set(x, y, z, b.setValue(BlockStateProperties.WATERLOGGED, true));
            else if (!full(b)) { if (b.getFluidState().isEmpty() && !B.key(b).contains("spawner")) v.set(x, y, z, water); }
            else if (y > G && B.key(b).endsWith("glass") && Noise.n3(s ^ 52, x * .3, y * .3, z * .3) > .5 && far(x, y, z)) v.set(x, y, z, water);
        }
    }

    /** ¿No toca nada seco? Solo ahí se puede abrir el casco. */
    private boolean far(int x, int y, int z) { for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int c = -1; c <= 1; c++) if (v.in(x + a, y + b, z + c) && dry(x + a, y + b, z + c) && v.get(x + a, y + b, z + c) != null) return false; return true; }

    /** Boquetes en el casco de la parte inundada, con el borde agrietado: dos en la dañada; en ruinas, uno grande en cada cuerpo y las torretas truncadas. */
    private void breaches() {
        int[][] at = state == 2 ? new int[][]{{66, 11, 3, 9}, {77, 9, 20, 7}, {64, 12, 58, 9}, {77, 6, 46, 7}, {20, 12, 14, 8}, {4, 9, 50, 8}, {18, 11, 60, 7}, {15, 4, 3, 5}, {62, 19, 12, 8}, {64, 18, 50, 7}, {21, 17, 20, 7}, {56, 12, 32, 5}}
            : wing == 0 ? new int[][]{{74, 9, 4, 8}, {60, 19, 7, 6}, {77, 4, 22, 5}} : wing == 1 ? new int[][]{{74, 9, 59, 8}, {64, 18, 55, 6}, {77, 5, 42, 5}} : new int[][]{{14, 9, 14, 7}, {13, 4, 4, 5}, {20, 17, 15, 6}};
        BlockState water = B.s("water"); B.Mix rim = B.mix("cobblestone*2,cracked_stone_bricks,mossy_cobblestone,iron_block");
        for (int y = G - 1; y < G + H; y++) for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
            BlockState b = v.get(x, y, z);
            if (b == null || b.is(net.minecraft.world.level.block.Blocks.WATER) || B.key(b).equals("barrel") || B.key(b).contains("spawner")) continue;
            double near = 9;
            for (int[] q : at) near = Math.min(near, Math.sqrt((x - q[0]) * (x - q[0]) + (y - G - q[1]) * (y - G - q[1]) * 1.3 + (z - q[2]) * (z - q[2])) - q[3]);
            near += Noise.n3(s ^ 53, x * .35, y * .35, z * .35) * 4 - 1.4 + Rand.at(s ^ 54, x, y, z) * .6;
            if (near > 1.3 || !far(x, y, z)) continue;
            if (near < 0) v.set(x, y, z, water); else if (full(b)) v.set(x, y, z, rim.at(s, x, y, z));
        }
    }

    /** Coral muerto y pepinos de mar sobre el hormigón, y las máquinas de la azotea. Todo inundado; no se acerca al pozo de acceso. */
    private void outside() {
        Rand q = r.fork(9);
        for (int[] b : new int[][]{{50, 31, 54, 34}, {37, 43, 41, 46}, {32, 14, 35, 19}}) { v.fill(b[0], G + 12, b[1], b[2], G + 13, b[3], "stone"); v.fill(b[0] + 1, G + 13, b[1] + 1, b[2] - 1, G + 13, b[3] - 1, "gray_concrete"); }
        B.Mix pipe = B.mix("waxed_weathered_cut_copper*3,waxed_oxidized_cut_copper*2");
        v.fill(46, G + 12, 40, 46, G + 12, 49, pipe, s); v.fill(42, G + 12, 44, 45, G + 12, 44, pipe, s); v.fill(47, G + 12, 40, 56, G + 12, 40, pipe, s);
        v.fill(48, G + 12, 46, 49, G + 12, 47, "polished_andesite"); v.fill(48, G + 13, 46, 48, G + 18, 46, "iron_bars[waterlogged=true]");
        String[] kind = {"tube", "brain", "bubble", "fire", "horn"};
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) for (int y = 1; y < G + 19; y++) {
            if (v.get(x, y, z) != null || !v.solid(x, y - 1, z) || Math.abs(x - 40) < 6 && Math.abs(z - 32) < 6 || Noise.n2(s ^ 41, x * .14 + y, z * .14) < .62 || !q.chance(.14)) continue;
            String c = q.pick(kind);
            if (q.chance(.2)) v.set(x, y, z, "dead_" + c + "_coral_block");
            else v.set(x, y, z, q.chance(.12) ? "sea_pickle[pickles=2,waterlogged=true]" : "dead_" + c + "_coral" + (q.chance(.5) ? "_fan" : "") + "[waterlogged=true]");
        }
    }

    private void rails() {
        for (int h : new int[]{1, 7}) Works.edge(v, 32, 15, 38, 24, G + h);
        Works.edge(v, 42, 38, 48, 48, G + 7);
        Works.edge(v, 62, 12, 68, 21, G + 13); Works.edge(v, 65, 45, 71, 54, G + 13); Works.edge(v, 21, 17, 27, 26, G + 13);
        // descansillos de media altura
        for (int h : new int[]{-2, 4}) Works.edge(v, 33, 16, 37, 17, G + h);
        Works.edge(v, 43, 45, 47, 46, G + 4); Works.edge(v, 63, 13, 67, 14, G + 10); Works.edge(v, 66, 46, 70, 47, G + 10); Works.edge(v, 22, 18, 26, 19, G + 10);
        // lámparas colgadas de un techo más alto que el de su sala
        for (int x = 1; x < W; x++) for (int z = 1; z < D; z++) for (int y = G - 5; y < G + 19; y++) {
            BlockState b = v.get(x, y, z);
            if (b == null || !B.key(b).endsWith("_lamp") && !B.key(b).equals("lantern") || B.key(b).equals("redstone_lamp") || !air(x, y + 1, z)) continue;
            int h = y + 1; while (air(x, h + 1, z)) h++;
            if (v.solid(x, h + 1, z) && !v.solid(x, y - 1, z)) { v.set(x, y, z, B.AIR); v.set(x, h, z, b); }
        }
    }
}
