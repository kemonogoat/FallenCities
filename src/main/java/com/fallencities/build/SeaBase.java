package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Base submarina principal, de 80x64. La capa G es el suelo de la planta de los túneles; lo de fuera queda sin definir, que es agua.
 * Primero se calcula lo macizo ({@link #mass}) y después se vacía por dentro dejando siempre pared entera, así que no puede entrar el mar.
 * Alturas: módulo colgado (G-6), planta de túneles (G), planta de los ventanales (G+6) y torretas (G+12). El frente es el norte; la esquina de la imagen, la noreste.
 */
public final class SeaBase {
    public static final int W = 80, D = 64, G = 12, H = 21;
    /** Zapatas de los pilares: x, z, lado. Llegan a la capa 0; de ahí al fondo las continúa SeaBaseGen con {@link #LEG_MIX}. */
    public static final int[][] LEGS = {{68, 2, 9}, {51, 2, 9}, {68, 19, 9}, {68, 38, 9}, {68, 52, 9}, {51, 52, 9}, {51, 34, 9}, {3, 38, 9}, {3, 52, 9}, {24, 52, 9}, {20, 34, 9}, {9, 20, 9}, {4, 2, 7}, {20, 2, 7}};
    public static final String LEG_MIX = "light_gray_concrete*4,polished_andesite*3,andesite*2,tuff*2,stone,mossy_cobblestone,moss_block";
    /** Pozo de acceso: esquina, lado y capa del techo que hay que abrir. Por debajo, aire hasta el suelo G. */
    public static final int SHAFT_X = 37, SHAFT_Z = 29, SHAFT = 7, SHAFT_TOP = G + 12;

    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, WE = Direction.WEST;
    private static final String ROOF = "smooth_stone*14,polished_diorite*2,light_gray_concrete", GREEN = "mossy_cobblestone*2,moss_block*2,mossy_stone_bricks,tuff", FRAME = "polished_deepslate";
    private static final String[] TONE = {"light_gray_concrete*24,andesite", "light_gray_concrete*18,tuff*2", "light_gray_concrete*9,polished_andesite*6,andesite", "polished_andesite*16,light_gray_concrete*2,andesite", "light_gray_concrete*20,polished_andesite*2"};
    /** Cuerpos de arriba: x0, z0, x1, z1, chaflán. Frente, trasero, oeste, dos del centro y el del invernadero. */
    private static final int[][] UP = {{49, 1, 78, 28, 6}, {50, 36, 78, 62, 6}, {10, 12, 34, 30, 5}, {14, 10, 64, 36, 2}, {30, 28, 64, 52, 2}, {2, 36, 34, 62, 6}};
    /** Entrante de cada cuerpo desde G+2; 99 = ya no hay. */
    private static final int[][] INS = {{2, 1, 0, 0, 0, 0, 0, 0, 0, 0, 1, 4}, {2, 1, 0, 0, 0, 0, 0, 0, 0, 0, 1, 3}, {2, 1, 0, 0, 0, 0, 0, 0, 0, 1, 2, 99}, {99, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 99}, {99, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 99}, {2, 1, 0, 0, 0, 0, 0, 0, 1, 2, 4, 99}};
    /** Planta de los túneles, metida hacia dentro. */
    private static final int[][] LOW = {{18, 14, 60, 48, 3}, {54, 6, 73, 23, 4}, {55, 41, 73, 57, 4}, {7, 42, 28, 57, 4}, {14, 16, 30, 26, 3}};
    private static final int[][] NECK = {{37, 0, 43, 16}, {37, 46, 43, 63}, {0, 29, 20, 35}, {58, 29, 79, 35}}, COLLAR = {{36, 0, 44, 1}, {36, 62, 44, 63}, {0, 28, 1, 36}, {78, 28, 79, 36}};
    private static final int[] POD = {26, 12, 48, 30, 3}, TERRACE = {3, 1, 28, 15, 3}, LINK = {14, 11, 20, 17};
    /** Torretas: x0, z0, x1, z1, última capa sobre G. */
    private static final int[][] TOP = {{54, 5, 74, 23, 19}, {57, 42, 73, 56, 18}, {15, 15, 29, 27, 17}};
    private static final int PX = 15, PZ = 8;

    private final Vox v = new Vox(W, G + H, D, G);
    private final boolean[][][] mass = new boolean[G + H + 1][W][D];
    private final Rand r;
    private final long s;
    private final Rooms m;

    public static Vox make(long seed, Theme th) { return new SeaBase(seed).build(); }

    private SeaBase(long seed) { r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); m.mess = .7; }

    private Vox build() {
        shell();
        slopes();
        legs();
        hollow();
        windows();
        pavilion();
        mouths();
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

    private static int turret(int[] t, int h, int x, int z) { return in(new int[]{t[0], t[1], t[2], t[3], 1}, x, z) - (h - 13) / 2; }

    private static boolean mass(int x, int h, int z) {
        if (h >= 2 && h <= 13) for (int k = 0; k < UP.length; k++) if (in(UP[k], x, z) >= INS[k][h - 2]) return true;
        if (h == 13) { // pretil del cuerpo central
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
        if (h >= 13) for (int[] t : TOP) if (h <= t[4] && turret(t, h, x, z) >= 0) return true;
        return h == 12 && box(TOP[2], x, z);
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
        if (roof && (y < G + 13 || top(x, y, z))) return B.mix(ROOF).at(s, x, y, z);
        int h = y - G + 40, p = h / 4, q = x / 6 + z / 6 * 37;
        double wet = Noise.n3(s ^ 11, x * .16, y * .22, z * .16) - .03 * (y - G);
        if (wet > .82 && Rand.at(s ^ 12, x, y, z) < .55) return B.mix(GREEN).at(s, x, y, z);
        if (h % 4 == 0 && Rand.at(s ^ 13, x, y, z) < .8) return B.s("polished_andesite");
        return B.mix(TONE[(int) (Rand.at(s ^ 14, p, q, 0) * TONE.length)]).at(s, x, y, z);
    }

    /** ¿Es lo alto de una torreta o de un tejado, y no un escalón de sus lados? */
    private static boolean top(int x, int y, int z) { for (int[] t : TOP) if (turret(t, 13, x, z) >= 0) return y == G + t[4]; return true; }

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

    /** Zapata, fuste y capitel que se abre hasta topar con la base. */
    private void legs() {
        B.Mix q = B.mix(LEG_MIX);
        for (int[] l : LEGS) for (int h = -G; h <= 3; h++) {
            int o = h <= -8 ? 0 : h == -7 ? 1 : h < -2 ? 2 : -h - 1; // <0 = más ancho que la zapata
            for (int x = l[0] + o; x < l[0] + l[2] - o; x++) for (int z = l[1] + o; z < l[1] + l[2] - o; z++) {
                if (!v.in(x, G + h, z) || v.get(x, G + h, z) != null) continue;
                if (o < 1) { boolean up = false; for (int y = h + 1; y <= 4 && !up; y++) up = is(x, G + y, z); if (!up && h > -3) continue; }
                v.set(x, G + h, z, h == -7 || h == -3 ? B.s("polished_andesite") : Rand.at(s ^ 15, x, h, z) < .5 ? skin(x, G + h, z, false) : q.at(s, x, h, z));
            }
        }
    }

    /* ---------- vacío interior ---------- */

    private void hollow() {
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            if (in(POD, x, z) >= 2) v.fill(x, G - 5, z, x, G - 1, z, B.AIR);
            if (thick(x, G + 1, z, 2)) { boolean low = pav(x, z) < 6 || box(LINK, x, z); for (int[] b : LOW) low |= in(b, x, z) >= 2; v.fill(x, G + 1, z, x, G + (low ? 5 : 3), z, B.AIR); }
            for (int h = 7; h <= 11; h++) if (thick(x, G + h, z, 2) && thick(x, G + h + 1, z, 1)) v.set(x, G + h, z, B.AIR);
            for (int[] t : TOP) for (int h = 13; h < t[4]; h++) if (turret(t, h, x, z) >= 1 && turret(t, h + 1, x, z) >= 1) v.set(x, G + h, z, B.AIR);
        }
    }

    /** Ventanal retranqueado: una capa de hueco, los cristales detrás y sus montantes. f = hacia fuera; at = línea de la fachada. */
    private void window(int from, int to, int at, Direction f, int lo, int hi) {
        boolean along = f.getAxis() == Direction.Axis.Z;
        for (int c = from, bay = 0; c <= to; c++) {
            boolean post = (c - from) % 4 == 3 && c < to;
            if (post) bay++;
            boolean lit = Rand.at(s ^ 21, at * 100 + bay, from, lo) < .78;
            int x = along ? c : at, z = along ? at : c, bx = f.getStepX(), bz = f.getStepZ();
            for (int h = lo; h <= hi; h++) {
                v.set(x, G + h, z, (BlockState) null);
                v.set(x - bx, G + h, z - bz, post ? FRAME : lit ? Rand.at(s ^ 22, x, h, z) < .2 ? "cyan_stained_glass" : "light_blue_stained_glass" : "gray_stained_glass");
            }
            if (post || !lit) continue;
            for (int k = 2; k < 5; k += 2) for (int h = hi; h < hi + 4; h++) if (v.empty(x - bx * k, G + h, z - bz * k) && v.solid(x - bx * k, G + h + 1, z - bz * k)) { v.set(x - bx * k, G + h + (is(x - bx * k, G + h + 2, z - bz * k) ? 1 : 0), z - bz * k, "sea_lantern"); break; }
        }
    }

    private void windows() {
        window(57, 71, 1, N, 8, 10); window(9, 19, 78, E, 8, 10); window(7, 9, 49, WE, 8, 10);
        window(36, 46, 10, N, 8, 10); window(35, 48, 52, SO, 8, 10); window(29, 35, 64, E, 8, 10); window(31, 34, 14, WE, 8, 10);
        window(44, 54, 78, E, 8, 10); window(58, 71, 62, SO, 8, 10);
        window(18, 24, 10, WE, 8, 9); window(23, 33, 10, N, 8, 10);
        window(43, 55, 2, WE, 7, 9); window(10, 26, 62, SO, 7, 9);
        window(31, 44, 12, N, -4, -2); window(17, 25, 48, E, -4, -2);
    }

    private void pavilion() {
        for (int x = PX - 7; x <= PX + 7; x++) for (int z = PZ - 7; z <= PZ + 7; z++) {
            double d = pav(x, z);
            if (d < 5.4) { v.fill(x, G + 1, z, x, G + 5, z, B.AIR); if (d < 4.4) v.set(x, G + 6, z, B.AIR); }
            else if (d < 6.5 && z < 12) {
                double a = Math.toDegrees(Math.atan2(z - PZ, x - PX)) + 360;
                if (a % 45 > 8 && a % 45 < 37) v.fill(x, G + 2, z, x, G + 4, z, "light_blue_stained_glass"); else v.fill(x, G + 1, z, x, G + 5, z, "light_gray_concrete");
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
    }
}
