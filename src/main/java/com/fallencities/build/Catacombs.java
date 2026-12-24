package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/**
 * Catacumbas de 80 x 80 bajo la torre, en seis niveles. Dos bajadas rectas llevan a un laberinto de osarios con una capilla en medio (-14) y otras dos,
 * desde sus extremos, a las criptas (-24). De ahí para abajo, un pozo con escalera de caracol une las galerías inundadas (-38), la necrópolis (-59),
 * la cantera vieja (-73) y el santuario (-94), donde está lo mejor; entre esos niveles hay además escaleras rectas en los bordes, así que siempre hay otra vuelta.
 * Cada hueco lleva su cáscara de piedra, para que no se abra a cuevas, agua ni lava; lo demás es el terreno. El metro rodea el recinto y las alcantarillas
 * van por las calles: no se cruzan. Con la ciudad a la altura del mar, lo más hondo queda a unos 30 del fondo del mundo.
 */
public final class Catacombs {
    static final int SIZE = 80;
    /** Capas del volumen por debajo y por encima de la calle, y suelos de los seis niveles. */
    private static final int G = 98, A = -14, Z = -24, C = 40, WET = -38, NEC = -59, OLD = -73, END = -94;
    /** Lo que baja cada lado del pozo. */
    private static final int SIDE = 7;
    private static final B.Mix ROCK = B.mix("stone_bricks*6,cracked_stone_bricks*3,mossy_stone_bricks*2,tuff_bricks*2,cobblestone*2"), FLOOR = B.mix("stone_bricks*3,cobblestone*4,mossy_cobblestone*2,gravel,tuff*2,packed_mud"),
            ROCK2 = B.mix("deepslate_bricks*5,cracked_deepslate_bricks*2,stone_bricks*3,cracked_stone_bricks,tuff_bricks*3"), FLOOR2 = B.mix("deepslate_bricks*3,cobbled_deepslate*4,tuff*2,gravel,cracked_deepslate_bricks"),
            LIME = B.mix("tuff*4,calcite*2,andesite*3,stone*3,cobblestone"), DIRT = B.mix("gravel*3,tuff*3,coarse_dirt*2,cobblestone*2,andesite"),
            ROCK3 = B.mix("polished_blackstone_bricks*5,cracked_polished_blackstone_bricks*2,deepslate_tiles*4,cracked_deepslate_tiles,blackstone"), FLOOR3 = B.mix("deepslate_tiles*5,polished_blackstone_bricks*3,cracked_deepslate_tiles*2,polished_deepslate");
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH;

    private final Vox v = new Vox(SIZE, G + 7, SIZE, G);
    private final Rand r;
    private final Rooms rooms;

    private Catacombs(Rand r) { this.r = r; rooms = new Rooms(v, r); }

    static Vox make(Rand r, double decay, Theme t) {
        Catacombs c = new Catacombs(r);
        c.maze(); c.low(); c.flooded(); c.necropolis(); c.quarry(); c.shrine(); c.well(); c.links(); c.ways();
        c.shell(); c.bones(); c.mouths();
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

    /** ¿Hueco abierto por nosotros? Lo que no se ha tocado también cuenta como vacío para {@link #empty}. */
    private boolean dug(int x, int y, int z) { return v.get(x + C, y + G, z + C) != null && empty(x, y, z); }

    /** Hueco con suelo propio: f = capa del suelo, h = alto libre. */
    private void hall(int x0, int z0, int x1, int z1, int f, int h) { hall(x0, z0, x1, z1, f, h, f > WET ? FLOOR : f > OLD ? FLOOR2 : f > END ? DIRT : FLOOR3); }

    private void hall(int x0, int z0, int x1, int z1, int f, int h, B.Mix floor) {
        int a = Math.min(x0, x1), b = Math.max(x0, x1), c = Math.min(z0, z1), d = Math.max(z0, z1);
        fill(a, f, c, b, f, d, floor); fill(a, f + 1, c, b, f + h, d, "air");
    }

    /** Piedra de las paredes a esa altura. */
    private static B.Mix rock(int y) { return y > -30 ? ROCK : y > -62 ? ROCK2 : y > -77 ? LIME : ROCK3; }

    /** Dos bloques de piedra alrededor de todo lo abierto. */
    private void shell() {
        int n = SIZE, top = G - 4;
        boolean[] a = new boolean[n * n * (top + 1)];
        for (int y = 0; y <= top; y++) for (int z = 0; z < n; z++) for (int x = 0; x < n; x++) { var q = v.get(x, y, z); a[(y * n + z) * n + x] = q != null && !v.solid(x, y, z); }
        for (int step : new int[]{1, n, n * n}) { // se ensancha dos en cada eje
            boolean[] b = a.clone();
            int size = step == n * n ? top + 1 : n;
            for (int i = 0; i < a.length; i++) if (a[i]) { int k = i / step % size; for (int o = -2; o <= 2; o++) if (o != 0 && k + o >= 0 && k + o < size) b[i + o * step] = true; }
            a = b;
        }
        for (int y = 0; y <= top; y++) for (int z = 0; z < n; z++) for (int x = 0; x < n; x++) if (a[(y * n + z) * n + x] && v.get(x, y, z) == null) v.set(x, y, z, rock(y - G).at(5, x, y, z));
    }

    private void loot(int x, int y, int z, String t) { if (dug(x, y, z)) rooms.loot(x + C, y + G, z + C, t); }

    private void mob(int x, int y, int z, Mobs.Kind k) { if (dug(x, y, z)) rooms.spawner(x + C, y + G, z + C, k); }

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
            for (int k = 0; k < 3; k++) for (int q = 0; q < 2; q++) tomb(sx * (23 + k * 4), sz * (q == 0 ? 25 : 31), Z);
            loot(sx * 34, Z + 1, sz * 34, "church"); mob(sx * 28, Z + 1, sz * 28, Mobs.Kind.WALKERS); mob(sx * 33, Z + 1, sz * 22, r.pick(Mobs.Kind.SPECIAL, Mobs.Kind.SEWER));
        }
        for (int s = -1; s <= 1; s += 2) { // galerías de huesos al norte y al sur
            box(1, s, -1, 17, 1, 22, 4); box(1, s, -10, 21, 10, 31, 5);
            for (int x = -8; x <= 8; x += 4) if (x != 0) fill(x, Z + 1, Math.min(s * 24, s * 28), x, Z + 3, Math.max(s * 24, s * 28), "bone_block");
            loot(9, Z + 1, s * 30, "bunker"); loot(-9, Z + 1, s * 30, "survivor"); mob(-6, Z + 1, s * 26, Mobs.Kind.WALKERS); mob(6, Z + 1, s * 23, Mobs.Kind.SPECIAL);
        }
        // sala del pozo: dos puertas y columnas de hueso; el pozo lo abre well
        hall(-12, -12, 12, 12, Z, 7);
        for (int s = -1; s <= 1; s += 2) { box(1, s, -1, 12, 1, 15, 4); for (int x = -10; x <= 10; x += 20) for (int z = 4; z <= 10; z += 6) { fill(x, Z + 1, s * z, x, Z + 7, s * z, "bone_block"); set(x, Z + 4, s * z, "chiseled_polished_blackstone"); } }
        loot(-11, Z + 1, 0, "guns"); loot(11, Z + 1, 0, "medicine"); loot(12, Z + 1, 12, "bunker"); loot(-12, Z + 1, -12, "survivor");
        for (int k = 0; k < 4; k++) { int x = k % 2 == 0 ? -9 : 9, z = k < 2 ? -11 : 11; mob(x, Z + 1, z, k == 0 || k == 3 ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS); set(k % 2 == 0 ? -9 : 9, Z + 7, k < 2 ? -9 : 9, "chain"); set(k % 2 == 0 ? -9 : 9, Z + 6, k < 2 ? -9 : 9, "soul_lantern[hanging=true]"); }
    }

    /* ---------- el pozo ---------- */

    /** Esquina k-ésima de la escalera del pozo, bajando: signo en x y en z. */
    private static int[] corner(int k) { return new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}[k & 3]; }

    /** Pozo de 13 x 13 con una escalera de tres de ancho pegada a las paredes y antepecho hacia el hueco de en medio, que acaba en agua. */
    private void well() {
        fill(-6, END + 1, -6, 6, Z, 6, "air");
        fill(-6, END, -6, 6, END, 6, FLOOR3);
        for (int k = 0, top = Z; ; k++, top -= SIDE) {
            int[] c = corner(k), e = corner(k + 1);
            B.Mix m = rock(top - 3);
            hall(c[0] * 4, c[1] * 4, c[0] * 6, c[1] * 6, top, 4); fill(Math.min(c[0] * 4, c[0] * 6), top - 1, Math.min(c[1] * 4, c[1] * 6), Math.max(c[0] * 4, c[0] * 6), top - 1, Math.max(c[1] * 4, c[1] * 6), m);
            if (top == END) break;
            fill(c[0] * 3, top - 1, c[1] * 3, c[0] * 3, top + 1, c[1] * 3, m); set(c[0] * 3, top + 2, c[1] * 3, k % 2 == 0 ? "soul_lantern" : "candle[candles=3]");
            int dx = Integer.signum(e[0] - c[0]), dz = Integer.signum(e[1] - c[1]);
            Direction up = Direction.getNearest(-dx, 0, -dz);
            for (int i = 0; i < SIDE; i++) for (int q = 3; q <= 6; q++) {
                int x = dx != 0 ? dx * (i - 3) : c[0] * q, z = dz != 0 ? dz * (i - 3) : c[1] * q, y = top - i;
                if (q == 3) { if (Math.abs(i - 3) < 3) fill(x, y - 2, z, x, y + 1, z, m); continue; }
                turn(x, y, z, y > -45 ? "stone_brick_stairs" : y > -80 ? "deepslate_brick_stairs" : "polished_blackstone_brick_stairs", up);
                fill(x, top - SIDE == END ? END + 1 : y - 1, z, x, y - 1, z, m);
            }
        }
        for (int y = END - 1; y <= END; y++) fill(-2, y, -2, 2, y, 2, "water"); // caer es feo, pero no mata
        // brocal en la sala de las criptas, abierto donde arranca la escalera
        for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) if (Math.max(Math.abs(x), Math.abs(z)) == 7 && !(x < -3 && z < -3)) { set(x, Z + 1, z, "stone_brick_wall"); if (Math.abs(x) == 7 && Math.abs(z) == 7) { fill(x, Z + 1, z, x, Z + 3, z, ROCK); set(x, Z + 4, z, "soul_lantern"); } }
        fill(-6, Z, -3, -4, Z, -3, ROCK); fill(-6, Z + 1, -3, -4, Z + 1, -3, "stone_brick_wall");
        // salida a cada nivel, tan ancha como el descansillo
        for (int f : new int[]{WET, NEC, OLD, END}) { int[] c = corner((Z - f) / SIDE); hall(c[0] * 7, c[1] * 4, c[0] * (f == WET ? 14 : f == OLD ? 12 : 9), c[1] * 6, f, 4); }
        // reja a la necrópolis y al santuario
        for (int f : new int[]{NEC, END}) for (int s = -1; s <= 1; s += 2) { fill(-1, f + 5, 7 * s, 1, f + 8, 7 * s, "air"); fill(-1, f + 5, 8 * s, 1, f + 8, 8 * s, "iron_bars"); fill(7 * s, f + 5, -1, 7 * s, f + 8, 1, "air"); fill(8 * s, f + 5, -1, 8 * s, f + 8, 1, "iron_bars"); }
    }

    /** Escalera recta de tres de ancho por fuera de los niveles: (x,z) = eje del rellano de arriba, d = hacia dónde baja. */
    private void run(int x, int z, int f, int drop, Direction d, String step) {
        int a = d.getStepX(), c = d.getStepZ();
        hall(x - 1, z - 1, x + 1, z + 1, f, 4);
        for (int k = 0; k < drop; k++) for (int i = -1; i <= 1; i++) {
            int px = x + a * (k + 2) + c * i, pz = z + c * (k + 2) + a * i, y = f - k;
            fill(px, y + 1, pz, px, Math.min(f + 4, y + 5), pz, "air"); turn(px, y, pz, step, d.getOpposite()); fill(px, y - 1, pz, px, y - 1, pz, rock(y));
        }
        hall(x + a * (drop + 3) - 1, z + c * (drop + 3) - 1, x + a * (drop + 3) + 1, z + c * (drop + 3) + 1, f - drop, 4);
    }

    /** La otra vuelta: una escalera por borde entre cada dos niveles hondos. */
    private void links() {
        run(36, -15, WET, WET - NEC, S, "deepslate_brick_stairs"); hall(34, -16, 34, -14, WET, 4); hall(31, 8, 34, 10, NEC, 4);
        run(-36, 15, NEC, NEC - OLD, N, "deepslate_brick_stairs"); hall(-34, 14, -31, 16, NEC, 4); hall(-34, -3, -28, -1, OLD, 4);
        run(-13, -36, OLD, OLD - END, Direction.EAST, "polished_blackstone_brick_stairs"); hall(-14, -34, -12, -28, OLD, 4); hall(10, -34, 12, -26, END, 4);
    }

    /* ---------- galerías inundadas ---------- */

    /** Dos anillos de galería unidos por cuatro ramales, con un canal en medio, y ocho cámaras con el agua por la rodilla. */
    private void flooded() {
        int f = WET;
        for (int pass = 0; pass < 2; pass++) for (int s = -1; s <= 1; s += 2) for (int q = 17; q <= 31; q += 14) {
            int w = pass == 0 ? 3 : 1, e = q + w;
            for (int t = 0; t < 2; t++) {
                int x0 = t == 0 ? -e : s * q - w, x1 = t == 0 ? e : s * q + w, z0 = t == 0 ? s * q - w : -e, z1 = t == 0 ? s * q + w : e;
                if (pass == 0) hall(x0, z0, x1, z1, f, 5); else canal(x0, z0, x1, z1);
                if (q == 17) { int a = 17 * s, b = 31 * s; if (t == 0) { if (pass == 0) hall(-w, a, w, b, f, 5); else canal(-w, Math.min(a, b), w, Math.max(a, b)); } else if (pass == 0) hall(a, -w, b, w, f, 5); else canal(Math.min(a, b), -w, Math.max(a, b), w); }
            }
        }
        for (int s = -1; s <= 1; s += 2) for (int o = -1; o <= 1; o += 2) for (int t = 0; t < 2; t++) {
            int a = t == 0 ? 24 * s : 12 * o, b = t == 0 ? 12 * o : 24 * s; // cámara de 5 x 9 entre los dos anillos
            int hx = t == 0 ? 2 : 4, hz = t == 0 ? 4 : 2;
            hall(a - hx, b - hz, a + hx, b + hz, f - 1, 6); fill(a - hx, f, b - hz, a + hx, f, b + hz, "water");
            for (int k : new int[]{21, 27}) if (k == 21 || (s == o) == (t == 0)) { if (t == 0) hall(k * s, b - 1, k * s, b + 1, f, 3); else hall(a - 1, k * s, a + 1, k * s, f, 3); }
            for (int i = -1; i <= 1; i += 2) { int x = a + i * (hx - 1), z = b + i * (hz - 1); fill(x, f, z, x, f, z, "polished_andesite"); if (i > 0) loot(x, f + 1, z, r.pick("bunker", "guns", "survivor", "medicine", "tools")); else mob(x, f + 1, z, r.pick(Mobs.Kind.SEWER, Mobs.Kind.WALKERS, Mobs.Kind.SPECIAL)); }
            fill(a, f, b, a, f + 4, b, "bone_block");
        }
        for (int s = -1; s <= 1; s += 2) { // pasos de madera sobre el canal, botín y vigilancia
            for (int q = 17; q <= 31; q += 14) for (int o : new int[]{-9, 9}) { fill(o - 1, f, s * q - 1, o + 1, f, s * q + 1, "spruce_planks"); fill(s * q - 1, f, o - 1, s * q + 1, f, o + 1, "spruce_planks"); }
            loot(33 * s, f + 1, 33 * s, "bunker"); loot(33 * s, f + 1, -33 * s, "hold"); mob(33 * s, f + 1, 24 * s, Mobs.Kind.SEWER); mob(-24 * s, f + 1, 33 * s, Mobs.Kind.SPECIAL); mob(15 * s, f + 1, -12 * s, Mobs.Kind.SEWER); mob(3 * s, f + 1, 24 * s, Mobs.Kind.WALKERS);
        }
        for (int k = 0; k < 26; k++) { int x = r.i(-34, 34), z = r.i(-34, 34); if (dug(x, f + 1, z) && solid(x, f, z)) set(x, f + 1, z, r.pick("skeleton_skull", "decorated_pot", "candle[candles=2]", "bone_block", "barrel")); }
    }

    private void canal(int x0, int z0, int x1, int z1) { fill(x0, WET - 1, z0, x1, WET - 1, z1, "mossy_cobblestone"); fill(x0, WET, z0, x1, WET, z1, "water"); }

    /* ---------- necrópolis ---------- */

    /** Una sola sala de 61 x 61 y doce de alto: columnas de huesos, filas de sepulcros y una galería alta alrededor. */
    private void necropolis() {
        int f = NEC, b = f + 6;
        for (int x = -30; x <= 30; x++) for (int z = -30; z <= 30; z++) if (Math.max(Math.abs(x), Math.abs(z)) > 8) hall(x, z, x, z, f, 12);
        for (int x : new int[]{-21, -12, 12, 21}) for (int z : new int[]{-21, -12, 0, 12, 21}) column(x, z, f);
        for (int z : new int[]{-21, -12, 12, 21}) column(0, z, f);
        // galería a media altura, sobre arcos
        for (int x = -30; x <= 30; x++) for (int z = -30; z <= 30; z++) {
            int e = Math.max(Math.abs(x), Math.abs(z)), o = Math.min(Math.abs(x), Math.abs(z));
            if (e < 27) continue;
            set(x, b, z, "polished_deepslate");
            if (e == 27 && !(z > 0 == x > 0 && Math.abs(z) == 27 && Math.abs(x) >= 9 && Math.abs(x) <= 11)) set(x, b + 1, z, "deepslate_brick_wall");
            if (e == 27 && o % 9 == 0) { fill(x, f + 1, z, x, b - 1, z, ROCK2); }
            else if (e == 27 && (o % 9 == 1 || o % 9 == 8)) turn(x, b - 1, z, "deepslate_brick_stairs[half=top]", Math.abs(z) == 27 && Math.abs(x) < 27 ? (Math.floorMod(x, 9) == 1 ? Direction.WEST : Direction.EAST) : Math.floorMod(z, 9) == 1 ? N : S);
        }
        for (int s = -1; s <= 1; s += 2) { // y dos escaleras para subir a ella
            for (int k = 0; k < 6; k++) for (int z = 24; z <= 26; z++) { int x = s * (3 + k); if (k > 0) fill(x, f + 1, s * z, x, f + k, s * z, ROCK2); turn(x, f + 1 + k, s * z, "deepslate_brick_stairs", s > 0 ? Direction.EAST : Direction.WEST); }
            fill(Math.min(9 * s, 11 * s), f + 1, Math.min(24 * s, 26 * s), Math.max(9 * s, 11 * s), b, Math.max(24 * s, 26 * s), ROCK2);
            fill(12 * s, b + 1, Math.min(24 * s, 26 * s), 12 * s, b + 1, Math.max(24 * s, 26 * s), "air");
            for (int z = 24; z <= 26; z++) set(11 * s, b + 1, s * z, "deepslate_brick_wall"); for (int x = 9; x <= 11; x++) set(x * s, b + 1, 24 * s, "deepslate_brick_wall");
            loot(29 * s, b + 1, 29 * s, "military"); loot(29 * s, b + 1, -29 * s, "bunker_armory"); mob(29 * s, b + 1, 4, Mobs.Kind.SPECIAL); mob(-6, b + 1, 29 * s, Mobs.Kind.WALKERS); loot(29 * s, b + 1, -12, "guns"); loot(14, b + 1, 29 * s, "church");
            for (int x : new int[]{16, 17, 25}) for (int z = -17; z <= 17; z += x == 25 ? 9 : 6) if (x != 17 && !(x == 25 && Math.abs(z) > 17)) tomb(s * x, z, f);
            for (int x = -6; x <= 6; x += 4) tomb(x, s * 16, f);
            for (int k = 0; k < 3; k++) { mob(s * 14, f + 1, -15 + k * 15, k == 1 ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS); mob(s * 24, f + 1, -9 + k * 13, k == 1 ? Mobs.Kind.INFECTED_LAB : Mobs.Kind.WALKERS); }
            mob(3, f + 1, s * 19, Mobs.Kind.SPECIAL); loot(s * 26, f + 1, 22, "bunker"); loot(s * 26, f + 1, -22, "guns");
        }
    }

    /** Columna de 3 x 3 de ladrillo y huesos, con calaveras a la altura de los ojos. */
    private void column(int x, int z, int f) {
        fill(x - 1, f + 1, z - 1, x + 1, f + 12, z + 1, ROCK2); fill(x - 1, f + 3, z - 1, x + 1, f + 8, z + 1, "bone_block"); fill(x - 1, f + 1, z - 1, x + 1, f + 1, z + 1, "chiseled_deepslate");
        for (Direction d : Direction.Plane.HORIZONTAL) { int a = x + d.getStepX() * 2, c = z + d.getStepZ() * 2; turn(a, f + 4, c, "skeleton_wall_skull", d); if (r.chance(.4)) turn(a, f + 7, c, "skeleton_wall_skull", d); if (r.chance(.35)) set(a, f + 1, c, "candle[candles=" + r.i(1, 4) + ",lit=" + r.chance(.5) + "]"); }
    }

    /* ---------- cantera vieja ---------- */

    /** De aquí salió la piedra de la ciudad: una sala baja sostenida por machones irregulares, con puntales, vagonetas y herramientas. */
    private void quarry() {
        int f = OLD; long s = r.fork(4).next();
        for (int x = -29; x <= 29; x++) for (int z = -29; z <= 29; z++) {
            if (Math.max(Math.abs(x), Math.abs(z)) < 10) continue;
            int px = Math.round(x / 9f) * 9, pz = Math.round(z / 9f) * 9;
            double wob = Noise.n2(s, x * .35, z * .35) * 2.2, edge = Math.max(Math.abs(x), Math.abs(z)) + wob;
            boolean lane = Math.abs(x + 11) <= 2 || Math.abs(z + 2) <= 1 && x < -9; // salidas del pozo y de las escaleras, siempre libres
            if (!lane && (Math.hypot(x - px, z - pz) < 1.4 + wob && (px != 0 || pz != 0) || edge > 29.5)) continue;
            hall(x, z, x, z, f, 4 + (int) (Noise.n2(s ^ 7, x * .12, z * .12) * 2.6));
        }
        for (int k = 0; k < 2; k++) for (int q = -27; q <= 27; q++) { int x = k == 0 ? q : 14, z = k == 0 ? 14 : q; if (dug(x, f + 1, z) && r.chance(.85)) set(x, f + 1, z, k == 0 ? "rail[shape=east_west]" : "rail[shape=north_south]"); }
        for (int k = 0; k < 16; k++) { // puntales: dos postes y un travesaño
            int x = r.i(-26, 24), z = r.i(-27, 27); boolean ok = true;
            for (int q = 0; q <= 3; q++) for (int h = 1; h <= 4; h++) ok &= dug(x + q, f + h, z);
            if (!ok || Math.abs(x + 11) < 6 || Math.abs(z + 2) < 3) continue;
            for (int q : new int[]{0, 3}) fill(x + q, f + 1, z, x + q, f + 3, z, "spruce_fence"); fill(x, f + 4, z, x + 3, f + 4, z, "stripped_spruce_log[axis=x]"); if (r.chance(.6)) set(x + 1, f + 3, z, "lantern[hanging=true]");
        }
        String[] t = {"tools", "industrial", "guns", "hold_armory", "tools", "bunker", "electronics", "military"};
        for (int k = 0, n = 0; k < 400 && n < 18; k++) { int x = r.i(-28, 28), z = r.i(-28, 28); if (!dug(x, f + 1, z) || Math.abs(x + 11) < 3) continue; if (n < t.length) loot(x, f + 1, z, t[n]); else mob(x, f + 1, z, n % 3 == 0 ? Mobs.Kind.SPECIAL : n % 3 == 1 ? Mobs.Kind.WALKERS : Mobs.Kind.SEWER); n++; }
        for (int k = 0; k < 120; k++) { int x = r.i(-28, 28), z = r.i(-28, 28); if (dug(x, f + 1, z) && Math.abs(x + 11) > 2) set(x, f + 1, z, r.pick("cobblestone_slab[type=bottom]", "andesite_slab[type=bottom]", "tuff", "cobblestone", "skeleton_skull", "spruce_slab[type=bottom]", "calcite")); }
    }

    /* ---------- santuario ---------- */

    private static final String[] SKULL = {".XXXXXXX.", "XXXXXXXXX", "XXXXXXXXX", "X...X...X", "X...X...X", "XXXX.XXXX", ".XXXXXXX.", ".X.X.X.X."};

    /** Bóveda redonda de piedra negra alrededor de la base del pozo: foso de agua, ocho monolitos con fuego de almas y una calavera gigante que guarda lo mejor. */
    private void shrine() {
        int f = END; long s = r.fork(5).next();
        for (int x = -30; x <= 30; x++) for (int z = -30; z <= 30; z++) {
            double d = Math.hypot(x, z);
            if (d > 30.4 || Math.max(Math.abs(x), Math.abs(z)) <= 8) continue;
            hall(x, z, x, z, f, (int) Math.round(15 * Math.sqrt(1 - d * d / 1100)));
            if (d >= 16 && d < 20 && Math.abs(x) > 1 && Math.abs(z) > 1) { set(x, f - 1, z, "blackstone"); set(x, f, z, "water"); }
            else if (d >= 15 && d < 21) set(x, f, z, "polished_blackstone");
            else if (Noise.fbm(s, x * .11, z * .11) > .58) set(x, f, z, "sculk");
        }
        for (int k = 0; k < 8; k++) { // monolitos
            double a = (k + .5) * Math.PI / 4; int x = (int) Math.round(25 * Math.cos(a)), z = (int) Math.round(25 * Math.sin(a));
            fill(x - 1, f + 1, z - 1, x + 1, f + 6, z + 1, B.mix("polished_basalt*3,blackstone,polished_blackstone_bricks*2")); fill(x - 1, f + 4, z - 1, x + 1, f + 4, z + 1, "crying_obsidian"); set(x, f + 7, z, "soul_campfire");
            int bx = (int) Math.round(22.4 * Math.cos(a)), bz = (int) Math.round(22.4 * Math.sin(a));
            loot(bx, f + 1, bz, new String[]{"bunker_vault", "bunker_armory", "military", "hold_armory"}[k % 4]);
            mob((int) Math.round(27 * Math.cos(a + .35)), f + 1, (int) Math.round(27 * Math.sin(a + .35)), k % 2 == 0 ? Mobs.Kind.SPECIAL : Mobs.Kind.INFECTED_LAB);
        }
        // la calavera, al norte, de cara al foso
        for (int i = 0; i < SKULL.length; i++) for (int k = 0; k < 9; k++) { boolean on = SKULL[i].charAt(k) == 'X'; int y = f + 8 - i; set(k - 4, y, -27, on ? "bone_block" : "air"); set(k - 4, y, -28, on ? "bone_block" : "black_concrete"); }
        for (int x : new int[]{-2, 2}) set(x, f + 4, -27, "soul_lantern");
        fill(-3, f + 1, -26, 3, f + 1, -25, "polished_blackstone_bricks"); for (int x = -3; x <= 3; x++) turn(x, f + 1, -24, "polished_blackstone_brick_stairs", N);
        set(0, f + 2, -26, "wither_skeleton_skull"); for (int x : new int[]{-1, 1}) set(x, f + 2, -26, "candle[candles=4,lit=true]");
        loot(-3, f + 2, -26, "bunker_vault"); loot(3, f + 2, -26, "bunker_vault"); loot(-3, f + 2, -25, "bunker_armory"); loot(3, f + 2, -25, "military"); mob(-6, f + 1, -23, Mobs.Kind.SPECIAL); mob(6, f + 1, -23, Mobs.Kind.SPECIAL);
        for (int z = -14; z <= 14; z += 28) mob(3, f + 1, z, Mobs.Kind.SPECIAL);
    }

    /** Hueco de las criptas dado en un cuadrante y reflejado. */
    private void box(int sx, int sz, int x0, int z0, int x1, int z1, int h) { hall(Math.min(sx * x0, sx * x1), Math.min(sz * z0, sz * z1), Math.max(sx * x0, sx * x1), Math.max(sz * z0, sz * z1), Z, h); }

    /** Sepulcro de tres de largo; algunos están abiertos y otros guardan algo. */
    private void tomb(int x, int z, int f) {
        boolean open = r.chance(.45);
        for (int k = -1; k <= 1; k++) { set(x, f + 1, z + k, open && k == 0 ? "air" : "polished_andesite"); if (!open || k == 1) set(x, f + 2, z + k, "polished_andesite_slab[type=bottom]"); }
        if (open) loot(x, f + 1, z, r.pick("church", "guns", "survivor", "bunker"));
        else if (r.chance(.4)) set(x, f + 2, z - 1, "skeleton_skull");
    }

    /* ---------- paredes de huesos ---------- */

    private void bones() {
        long s = r.fork(3).next();
        for (int f : new int[]{A, Z, WET, NEC}) for (int x = -38; x < 38; x++) for (int z = -38; z < 38; z++) for (int y = f + 1, top = f == NEC ? 11 : f == WET ? 5 : 4; y <= f + top; y++) {
            if (Math.max(Math.abs(x), Math.abs(z)) < 8 && f < Z || !solid(x, y, z) || y > f + top - 1 && !empty(x, y - 1, z)) continue;
            boolean ns = empty(x, y, z + 1) || empty(x, y, z - 1), ew = empty(x + 1, y, z) || empty(x - 1, y, z);
            if (!ns && !ew || Noise.fbm(s + f, x * .09, z * .09) < .47) continue;
            if (!v.get(x + C, y + G, z + C).getBlock().getDescriptionId().contains("brick") && !v.get(x + C, y + G, z + C).getBlock().getDescriptionId().contains("cobble")) continue;
            Direction o = empty(x, y, z + 1) ? S : empty(x, y, z - 1) ? N : empty(x + 1, y, z) ? Direction.EAST : Direction.WEST;
            boolean back = solid(x - o.getStepX(), y, z - o.getStepZ()), sides = solid(x + o.getStepZ(), y, z + o.getStepX()) && solid(x - o.getStepZ(), y, z - o.getStepX());
            if ((y - f) % 4 == 2 && back && sides && (x + z & 1) == 0 && r.chance(.75)) set(x, y, z, "skeleton_skull[rotation=" + (o == S ? 0 : o == Direction.WEST ? 4 : o == N ? 8 : 12) + "]");
            else set(x, y, z, ns ? "bone_block[axis=z]" : "bone_block[axis=x]");
        }
        for (int k = 0; k < 520; k++) { int x = r.i(-36, 36), z = r.i(-36, 36), y = r.pick(A + 4, Z + 4, WET + 5, OLD + 4); if (empty(x, y, z) && solid(x, y + 1, z)) set(x, y, z, r.chance(.8) ? "cobweb" : "soul_lantern[hanging=true]"); }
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
