package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/**
 * Catacumbas de 80 x 80 bajo la torre. Dos bajadas rectas llevan a un laberinto de osarios con una capilla en medio (suelo a -14), y otras
 * dos, desde sus extremos, a las criptas y a la sala final (suelo a -24). Todo va dentro de un bloque macizo, así que no se abre a cuevas
 * ni a agua. El metro rodea el recinto y las alcantarillas van por las calles: no se cruzan.
 */
public final class Catacombs {
    static final int SIZE = 80;
    /** Capas del volumen por debajo y por encima de la calle, y suelos de los dos niveles. */
    private static final int G = 28, A = -14, Z = -24, C = 40;
    private static final B.Mix ROCK = B.mix("stone_bricks*6,cracked_stone_bricks*3,mossy_stone_bricks*2,tuff_bricks*2,cobblestone*2"), FLOOR = B.mix("stone_bricks*3,cobblestone*4,mossy_cobblestone*2,gravel,tuff*2,packed_mud");
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH;

    private final Vox v = new Vox(SIZE, G + 7, SIZE, G);
    private final Rand r;
    private final Rooms rooms;

    private Catacombs(Rand r) { this.r = r; rooms = new Rooms(v, r); }

    static Vox make(Rand r, double decay, Theme t) {
        Catacombs c = new Catacombs(r);
        c.fill(-40, -26, -40, 39, -7, 39, ROCK);
        c.maze(); c.low(); c.bones(); c.ways(); c.mouths();
        Finish.last(c.v, r, decay, t, false, .3, .06);
        return c.v;
    }

    /* Coordenadas centradas en la torre y alturas respecto a la calle. */
    private void set(int x, int y, int z, String s) { v.set(x + C, y + G, z + C, s); }

    private void turn(int x, int y, int z, String s, Direction f) { v.set(x + C, y + G, z + C, B.f(s, f)); }

    private void fill(int x0, int y0, int z0, int x1, int y1, int z1, B.Mix m) { v.fill(x0 + C, y0 + G, z0 + C, x1 + C, y1 + G, z1 + C, m, 5); }

    private void fill(int x0, int y0, int z0, int x1, int y1, int z1, String s) { v.fill(x0 + C, y0 + G, z0 + C, x1 + C, y1 + G, z1 + C, s); }

    private boolean empty(int x, int y, int z) { return v.empty(x + C, y + G, z + C); }

    private boolean solid(int x, int y, int z) { return v.solid(x + C, y + G, z + C); }

    /** Hueco con suelo propio: f = capa del suelo, h = alto libre. */
    private void hall(int x0, int z0, int x1, int z1, int f, int h) { fill(x0, f, z0, x1, f, z1, FLOOR); fill(x0, f + 1, z0, x1, f + h, z1, "air"); }

    private void loot(int x, int y, int z, String t) { if (empty(x, y, z)) rooms.loot(x + C, y + G, z + C, t); }

    private void mob(int x, int y, int z, Mobs.Kind k) { if (empty(x, y, z)) rooms.spawner(x + C, y + G, z + C, k); }

    /* ---------- nivel alto: laberinto de casillas de ocho ---------- */

    /** Las casillas que ocupan las bajadas desde la calle. */
    private static boolean shut(int i, int j) { return i == 0 && Math.abs(j) > 2; }

    /** Paso que ocupa el hueco de una bajada al nivel de las criptas. */
    private static boolean cut(int i, int j, int m, int n) { return i == 4 && m == 4 && Math.min(j, n) == 0 && j != n || i == -4 && m == -4 && Math.max(j, n) == 0 && j != n; }

    private void maze() {
        boolean[][] seen = new boolean[9][9];
        int[][] ways = new int[9][9];
        var stack = new java.util.ArrayDeque<int[]>();
        stack.push(new int[]{0, 0}); seen[4][4] = true;
        int[][] d = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        while (!stack.isEmpty()) {
            int[] c = stack.peek();
            int k0 = r.i(4), k = 0;
            for (; k < 4; k++) { int[] q = d[(k0 + k) % 4]; int i = c[0] + q[0], j = c[1] + q[1]; if (open(c[0], c[1], i, j) && !seen[i + 4][j + 4]) { seen[i + 4][j + 4] = true; join(c[0], c[1], i, j, ways); stack.push(new int[]{i, j}); break; } }
            if (k == 4) stack.pop();
        }
        for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) for (int k = 0; k < 2; k++) if (open(i, j, i + d[k][0], j + d[k][1]) && r.chance(.28)) join(i, j, i + d[k][0], j + d[k][1], ways);
        // capilla en el centro, con el techo más alto, y cuatro osarios redondos en las esquinas
        fill(-11, -8, -11, 11, -5, 11, ROCK);
        hall(-9, -9, 9, 9, A, 7);
        for (int x = -6; x <= 6; x += 12) for (int z = -6; z <= 6; z += 6) { fill(x, A + 1, z, x, A + 7, z, B.mix("polished_andesite*3,stone_bricks,bone_block")); }
        fill(-2, A + 1, -8, 2, A + 1, -7, "polished_blackstone_bricks"); set(0, A + 2, -8, "skeleton_skull"); set(-2, A + 2, -8, "candle[candles=3]"); set(2, A + 2, -8, "candle[candles=2]"); set(0, A + 2, -7, "candle[candles=1]");
        for (int z = -3; z <= 6; z += 3) for (int x = -4; x <= 4; x++) if (Math.abs(x) > 1 && r.chance(.8)) turn(x, A + 1, z, "dark_oak_stairs", S);
        for (int s = -1; s <= 1; s += 2) { set(4 * s, A + 7, 0, "chain"); set(4 * s, A + 6, 0, "soul_lantern[hanging=true]"); }
        loot(-4, A + 1, -8, "church"); loot(4, A + 1, -8, "church"); mob(5, A + 1, -5, Mobs.Kind.SPECIAL); mob(-5, A + 1, 5, Mobs.Kind.WALKERS);
        for (int i = -4; i <= 4; i += 8) for (int j = -4; j <= 4; j += 8) {
            int x = i * 8, z = j * 8;
            for (int p = -4; p <= 4; p++) for (int q = -4; q <= 4; q++) if (p * p + q * q < 21) { hall(x + p, z + q, x + p, z + q, A, 5); if (p * p + q * q < 2) fill(x + p, A + 1, z + q, x + p, A + 1 + r.i(2), z + q, "bone_block"); }
            loot(x + 3, A + 1, z + 2, r.pick("church", "survivor", "guns")); loot(x - 2, A + 1, z - 3, r.pick("medicine", "tools", "church")); mob(x - 3, A + 1, z + 2, Mobs.Kind.WALKERS);
        }
        for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) {
            if (shut(i, j) || Math.abs(i) < 2 && Math.abs(j) < 2 || Math.abs(i) == 4 && Math.abs(j) == 4) continue;
            int x = i * 8, z = j * 8;
            if (Math.abs(i) == 4 && j == 0) continue;
            if (ways[i + 4][j + 4] == 1) { loot(x + 1, A + 1, z + 1, r.pick("church", "survivor", "guns", "bunker", "food")); mob(x - 1, A + 1, z - 1, r.pick(Mobs.Kind.WALKERS, Mobs.Kind.SEWER)); }
            else if (r.chance(.22)) mob(x + 1, A + 1, z - 1, Mobs.Kind.WALKERS);
            else if (r.chance(.25)) loot(x - 1, A + 1, z + 1, r.pick("trash", "church", "survivor"));
            else if (r.chance(.5)) set(x + 1, A + 1, z + 1, r.pick("candle[candles=2]", "bone_block", "skeleton_skull", "decorated_pot", "cobweb"));
        }
    }

    private static boolean open(int i, int j, int m, int n) { return Math.abs(m) < 5 && Math.abs(n) < 5 && !shut(i, j) && !shut(m, n) && !cut(i, j, m, n); }

    private void join(int i, int j, int m, int n, int[][] ways) {
        ways[i + 4][j + 4]++; ways[m + 4][n + 4]++;
        hall(Math.min(i, m) * 8 - 1, Math.min(j, n) * 8 - 1, Math.max(i, m) * 8 + 1, Math.max(j, n) * 8 + 1, A, 4);
    }

    /* ---------- nivel bajo: criptas y sala final ---------- */

    private void low() {
        for (int s = 0; s < 2; s++) { int a = s == 0 ? 15 : -17; hall(-17, a, 17, a + 2, Z, 4); hall(a, -17, a + 2, 17, Z, 4); }
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) { // criptas de las esquinas
            box(sx, sz, 15, 15, 24, 17, 4); box(sx, sz, 22, 15, 24, 21, 4); box(sx, sz, 20, 21, 34, 34, 5);
            for (int k = 0; k < 3; k++) for (int q = 0; q < 2; q++) tomb(sx * (23 + k * 4), sz * (q == 0 ? 25 : 31));
            loot(sx * 34, Z + 1, sz * 34, "church"); mob(sx * 28, Z + 1, sz * 28, Mobs.Kind.WALKERS); mob(sx * 33, Z + 1, sz * 22, r.pick(Mobs.Kind.SPECIAL, Mobs.Kind.SEWER));
        }
        for (int s = -1; s <= 1; s += 2) { // galerías de huesos al norte y al sur
            box(1, s, -1, 17, 1, 22, 4); box(1, s, -10, 21, 10, 31, 5);
            for (int x = -8; x <= 8; x += 4) if (x != 0) fill(x, Z + 1, Math.min(s * 24, s * 28), x, Z + 3, Math.max(s * 24, s * 28), "bone_block");
            loot(9, Z + 1, s * 30, "bunker"); loot(-9, Z + 1, s * 30, "survivor"); mob(-6, Z + 1, s * 26, Mobs.Kind.WALKERS); mob(6, Z + 1, s * 23, Mobs.Kind.SPECIAL);
        }
        // sala final: dos puertas, columnas de hueso y un estrado con lo mejor
        hall(-12, -12, 12, 12, Z, 7);
        for (int s = -1; s <= 1; s += 2) { box(1, s, -1, 12, 1, 15, 4); for (int x = -7; x <= 7; x += 14) for (int z = 3; z <= 9; z += 6) { fill(x, Z + 1, s * z, x, Z + 7, s * z, "bone_block"); set(x, Z + 4, s * z, "chiseled_polished_blackstone"); } }
        fill(-4, Z + 1, -3, 4, Z + 1, 3, "polished_blackstone_bricks");
        for (int x = -4; x <= 4; x++) { turn(x, Z + 1, 4, "polished_blackstone_brick_stairs", N); turn(x, Z + 1, -4, "polished_blackstone_brick_stairs", S); }
        fill(-1, Z + 2, 0, 1, Z + 2, 0, "crying_obsidian"); set(0, Z + 3, 0, "wither_skeleton_skull"); set(-1, Z + 3, 0, "candle[candles=4]"); set(1, Z + 3, 0, "candle[candles=4]");
        String[] best = {"bunker_vault", "bunker_armory", "military", "bunker_vault"};
        for (int k = 0; k < 4; k++) loot(k % 2 == 0 ? -4 : 4, Z + 2, k < 2 ? -3 : 3, best[k]);
        loot(-11, Z + 1, 0, "guns"); loot(11, Z + 1, 0, "medicine");
        for (int k = 0; k < 4; k++) { int x = k % 2 == 0 ? -10 : 10, z = k < 2 ? -10 : 10; mob(x, Z + 1, z, k == 0 || k == 3 ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS); set(x / 2, Z + 7, z / 2, "chain"); set(x / 2, Z + 6, z / 2, "soul_lantern[hanging=true]"); }
    }

    /** Hueco del nivel bajo dado en un cuadrante y reflejado. */
    private void box(int sx, int sz, int x0, int z0, int x1, int z1, int h) { hall(Math.min(sx * x0, sx * x1), Math.min(sz * z0, sz * z1), Math.max(sx * x0, sx * x1), Math.max(sz * z0, sz * z1), Z, h); }

    /** Sepulcro de tres de largo; algunos están abiertos y otros guardan algo. */
    private void tomb(int x, int z) {
        boolean open = r.chance(.45);
        for (int k = -1; k <= 1; k++) { set(x, Z + 1, z + k, open && k == 0 ? "air" : "polished_andesite"); if (!open || k == 1) set(x, Z + 2, z + k, "polished_andesite_slab[type=bottom]"); }
        if (open) loot(x, Z + 1, z, r.pick("church", "guns", "survivor", "bunker"));
        else if (r.chance(.4)) set(x, Z + 2, z - 1, "skeleton_skull");
    }

    /* ---------- paredes de huesos ---------- */

    private void bones() {
        long s = r.fork(3).next();
        for (int f : new int[]{A, Z}) for (int x = -38; x < 38; x++) for (int z = -38; z < 38; z++) for (int y = f + 1; y <= f + 4; y++) {
            if (!solid(x, y, z) || y > f + 3 && !empty(x, y - 1, z)) continue;
            boolean ns = empty(x, y, z + 1) || empty(x, y, z - 1), ew = empty(x + 1, y, z) || empty(x - 1, y, z);
            if (!ns && !ew || Noise.fbm(s + f, x * .09, z * .09) < .47) continue;
            if (!v.get(x + C, y + G, z + C).getBlock().getDescriptionId().contains("brick") && !v.get(x + C, y + G, z + C).getBlock().getDescriptionId().contains("cobble")) continue;
            Direction o = empty(x, y, z + 1) ? S : empty(x, y, z - 1) ? N : empty(x + 1, y, z) ? Direction.EAST : Direction.WEST;
            boolean back = solid(x - o.getStepX(), y, z - o.getStepZ()), sides = solid(x + o.getStepZ(), y, z + o.getStepX()) && solid(x - o.getStepZ(), y, z - o.getStepX());
            if (y == f + 2 && back && sides && (x + z & 1) == 0 && r.chance(.75)) set(x, y, z, "skeleton_skull[rotation=" + (o == S ? 0 : o == Direction.WEST ? 4 : o == N ? 8 : 12) + "]");
            else set(x, y, z, ns ? "bone_block[axis=z]" : "bone_block[axis=x]");
        }
        for (int k = 0; k < 260; k++) { int x = r.i(-36, 36), z = r.i(-36, 36), y = r.chance(.5) ? A + 4 : Z + 4; if (empty(x, y, z) && solid(x, y + 1, z)) set(x, y, z, r.chance(.8) ? "cobweb" : "soul_lantern[hanging=true]"); }
    }

    /* ---------- bajadas ---------- */

    private void ways() {
        for (int s = -1; s <= 1; s += 2) {
            Direction up = s > 0 ? S : N, down = up.getOpposite();
            // de la calle al laberinto: catorce peldaños hacia el centro
            for (int k = 0; k < 14; k++) { int z = s * (34 - k); fill(-3, -k - 2, z, 3, Math.min(-1, -k + 5), z, ROCK); }
            fill(-3, -6, s * 35, 3, -1, s * 35, ROCK);
            for (int k = 0; k < 14; k++) for (int x = -1; x <= 1; x++) { int z = s * (34 - k); fill(x, -k + 1, z, x, k < 5 ? 1 : -k + 4, z, "air"); turn(x, -k, z, "stone_brick_stairs", up); }
            hall(-1, Math.min(s * 15, s * 20), 1, Math.max(s * 15, s * 20), A, 4);
            // y del laberinto a las criptas, en los dos extremos
            int x0 = 32 * s;
            hall(x0 - 1, -1, x0 + 1, 1, A, 4);
            for (int k = 0; k < 10; k++) for (int x = x0 - 1; x <= x0 + 1; x++) { int z = s * (2 + k), y = A - k; fill(x, y + 1, z, x, k < 4 ? A + 4 : y + 4, z, "air"); turn(x, y, z, "stone_brick_stairs", down); fill(x, y - 1, z, x, y - 1, z, ROCK); }
            hall(x0 - 1, Math.min(s * 12, s * 14), x0 + 1, Math.max(s * 12, s * 14), Z, 4);
            hall(Math.min(s * 17, x0 + s), Math.min(s * 12, s * 14), Math.max(s * 17, x0 + s), Math.max(s * 12, s * 14), Z, 4);
        }
    }

    /** Casetas de piedra sobre las dos entradas. */
    private void mouths() {
        for (int s = -1; s <= 1; s += 2) {
            for (int z = 28; z <= 35; z++) for (int x = -2; x <= 2; x++) {
                boolean side = Math.abs(x) == 2, end = z == 28;
                if (side || end) { fill(x, 0, s * z, x, 0, s * z, "stone_bricks"); fill(x, 1, s * z, x, z % 3 == 1 || end ? 4 : 1, s * z, B.mix("stone_bricks*4,mossy_stone_bricks*2,cracked_stone_bricks")); if (!end && z % 3 != 1) set(x, 2, s * z, "iron_bars"); }
                set(x, 5, s * z, "polished_andesite");
            }
            for (int x = -2; x <= 2; x++) { set(x, 5, s * 35, "chiseled_stone_bricks"); set(x, 6, s * 35, x == 0 ? "skeleton_skull" : "stone_brick_slab[type=bottom]"); }
            set(-1, 0, s * 35, "cobblestone"); set(0, 0, s * 35, "cobblestone"); set(1, 0, s * 35, "cobblestone");
        }
    }
}
