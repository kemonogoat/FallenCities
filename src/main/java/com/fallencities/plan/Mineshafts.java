package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.Struct;
import com.fallencities.build.MineTown;
import com.fallencities.build.Theme;
import com.fallencities.build.Vox;
import com.fallencities.util.Memo;
import com.fallencities.util.Rand;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.common.Tags;

/**
 * Minas gigantes, en lugar de las de Minecraft: una por celda como mucho, con la red metida bajo tierra en tres o cuatro
 * niveles y un pueblo minero abandonado en la entrada. Se entra por un pórtico dinamitado en una ladera, por una trinchera
 * con castillete en terreno llano o, si la celda tiene una mina a cielo abierto ({@link Quarry}), por una de sus paredes.
 * Van las últimas: solo preguntan por lo que tiene preferencia y nadie pregunta por ellas, salvo para no plantar
 * estructuras ajenas en la boca y en el pueblo.
 *
 * El plano usa (u, v): v entra en la mina desde la boca y u va de lado. El pueblo tiene su propio marco, igual pero con el
 * origen donde empieza su calle, que corre hacia las v negativas.
 */
public final class Mineshafts {
    /** Distancia de la boca al centro de la red. */
    private static final int MID = 100;
    /** Hasta dónde llega lo dibujado desde ese centro. */
    public static final int REACH = 210;
    /** Lo que ese centro puede salirse de su celda: en una mina a cielo abierto, el radio del cráter y MID. */
    private static final int OUT = 420;
    private static final int GRID = 32;
    /** Largo de la calle del pueblo. */
    public static final int STREET = 84;

    public enum Zone { PIT_HEAD, JUNCTION, EXTRACT, STORE, CANTEEN, BARRACKS, MACHINES, COLLAPSE, FLOODED, SHAFT }

    /** Por dónde se entra: ladera de monte, trinchera en llano o pared de una mina a cielo abierto. */
    public enum Entry { LADERA, LLANO, CANTERA }

    /** Hueco: x0..x1, y0..y1, z0..z1, todos incluidos. */
    public record Box(int x0, int y0, int z0, int x1, int y1, int z1) {
        public boolean touches(int ax, int az, int bx, int bz) { return x1 >= ax && x0 <= bx && z1 >= az && z0 <= bz; }
    }

    /** Sala centrada en (x, z) con el suelo en y; open: hacia qué lados salen galerías (bit 0 norte, 1 este, 2 sur, 3 oeste). */
    public record Room(Zone zone, int level, int x, int y, int z, int half, int height, int open, long seed) {
        public Box box() { return new Box(x - half, y + (zone == Zone.FLOODED ? -1 : 1), z - half, x + half, y + height, z + half); }
    }

    /** Galería recta entre dos centros; stub: ramal ciego con la veta al fondo. */
    public record Gallery(int x0, int z0, int x1, int z1, int y, int half, int height, boolean stub, long seed) {
        public boolean alongX() { return z0 == z1; }
        public Box box() {
            return alongX() ? new Box(Math.min(x0, x1), y + 1, z0 - half, Math.max(x0, x1), y + height, z0 + half)
                    : new Box(x0 - half, y + 1, Math.min(z0, z1), x0 + half, y + height, Math.max(z0, z1));
        }
    }

    /** Pozo cuadrado con escalera de caracol del nivel bottom al top (suelos). */
    public record Shaft(int x, int z, int bottom, int top) {
        public static final int HALF = 6;
        public Box box() { return new Box(x - HALF, bottom + 1, z - HALF, x + HALF, top + 8, z + HALF); }
    }

    /** Un punto de la gruta que sale a la ladera por otro lado: y = suelo por el que se camina. */
    public record Step(int x, int y, int z) {}

    public record Cart(int x, int y, int z, String load) {}

    /** Edificio del pueblo ya en su sitio: esquina (x0, z0), suelo en y, medidas en el mundo y hacia dónde mira. */
    public static final class House {
        public final String type;
        public final int x0, z0, y, w, d;
        public final Direction front;
        private final int bw, bd;
        private final Theme theme;
        private final boolean gold, red;
        public final long seed;
        private SoftReference<Vox> vox = new SoftReference<>(null);

        House(String type, int x0, int z0, int y, int w, int d, int bw, int bd, Direction front, Theme theme, boolean gold, boolean red, long seed) {
            this.type = type; this.x0 = x0; this.z0 = z0; this.y = y; this.w = w; this.d = d; this.bw = bw; this.bd = bd; this.front = front; this.theme = theme; this.gold = gold; this.red = red; this.seed = seed;
        }

        /** El edificio dibujado y girado; su capa g va a la altura y. */
        public synchronized Vox vox() {
            Vox v = vox.get();
            if (v == null) vox = new SoftReference<>(v = MineTown.make(type, bw, bd, theme, gold, red, seed).facing(front));
            return v;
        }
    }

    private final WorldPlan w;
    private final Memo<Mine> spots = new Memo<>(k -> spot(Memo.a(k), Memo.b(k))), all = new Memo<>(k -> { Mine m = this.spots.get(k); return m != null && clear(m) ? m : null; });

    Mineshafts(WorldPlan w) { this.w = w; }

    /**
     * Por qué se quedan celdas sin mina, para las órdenes de prueba. Por el tajo: 0 sin mina a cielo abierto en la celda,
     * 1 sin tramo de rampa apto, 2 casetas delante, 3 demasiado hondo, 4 sin sitio para el pueblo, 5 pisaría otra cosa.
     * Por el monte: 6 sin terreno, 7 pisaría otra cosa. Al final: 8 otra mina a cielo abierto, 9 vías, 10 carreteras, 11 lo demás.
     */
    public static final java.util.concurrent.atomic.AtomicIntegerArray WHY = new java.util.concurrent.atomic.AtomicIntegerArray(12);

    private static boolean why(int k) { WHY.incrementAndGet(k); return false; }

    public final class Mine {
        /** Centro de la boca, g = su suelo, f = hacia dentro, deep = suelo del primer nivel. */
        public final int x, z, g, deep;
        public final Direction f;
        public final long seed;
        public final Theme theme;
        public final Entry entry;
        /** Desierto o badlands: el oro abunda. Badlands, además, arenisca roja. */
        public final boolean gold, red;
        /** La mina a cielo abierto por la que se entra, o null. */
        public final Quarry pit;
        /** Origen del pueblo y hacia dónde "entra" su marco: la calle corre en sentido contrario. */
        public final int tx, tz;
        public final Direction tf;
        public final List<House> town;
        /** Altura de la calle a k bloques de su origen, de 0 a STREET. */
        public final int[] road;
        /** Segunda salida, por una gruta. */
        private final int[] exit;
        private Layout layout;

        Mine(int x, int z, int g, int deep, Direction f, int[] exit, long seed, Holder<Biome> b, Entry entry, Quarry pit, Town t) {
            this.x = x; this.z = z; this.g = g; this.deep = deep; this.f = f; this.exit = exit; this.seed = seed;
            theme = Terrain.theme(b); red = badlands(b); gold = arid(b);
            this.entry = entry; this.pit = pit; tx = t.x; tz = t.z; tf = t.f; road = t.road;
            town = t.build(theme, gold, red, seed);
        }

        public int wx(int u, int v) { return x + f.getClockWise().getStepX() * u + f.getStepX() * v; }

        public int wz(int u, int v) { return z + f.getClockWise().getStepZ() * u + f.getStepZ() * v; }

        /** Lo mismo en el marco del pueblo. */
        public int sx(int u, int v) { return tx + tf.getClockWise().getStepX() * u + tf.getStepX() * v; }

        public int sz(int u, int v) { return tz + tf.getClockWise().getStepZ() * u + tf.getStepZ() * v; }

        public int cx() { return wx(0, MID); }

        public int cz() { return wz(0, MID); }

        /** Lo que baja la rampa. */
        public int drop() { return g - deep; }

        /** Suelo de la entrada a v bloques de la boca. */
        public int floor(int v) { return g - Math.max(0, Math.min(drop(), v - 6)); }

        /** Donde empieza la cuadrícula de galerías. */
        public int start() { return drop() + 18; }

        public synchronized Layout layout() {
            if (layout == null) layout = new Layout(this);
            return layout;
        }

        /** Lo que ocupan en la superficie el pueblo, su calle y la boca: {x0, z0, x1, z1}. */
        public int[] box() {
            int[] b = {x - 8, z - 8, x + 8, z + 8};
            for (int[] q : new int[][]{{sx(-4, 0), sz(-4, 0)}, {sx(4, -STREET), sz(4, -STREET)}}) { b[0] = Math.min(b[0], q[0]); b[1] = Math.min(b[1], q[1]); b[2] = Math.max(b[2], q[0]); b[3] = Math.max(b[3], q[1]); }
            for (House h : town) { b[0] = Math.min(b[0], h.x0); b[1] = Math.min(b[1], h.z0); b[2] = Math.max(b[2], h.x0 + h.w - 1); b[3] = Math.max(b[3], h.z0 + h.d - 1); }
            return b;
        }

        /** Dónde aparece quien viaja hasta aquí: al principio de la calle del pueblo. */
        public BlockPos arrival() {
            int x = sx(0, -STREET + 6), z = sz(0, -STREET + 6);
            return new BlockPos(x, road[STREET - 6] + 1, z);
        }
    }

    /** Todo lo que hay bajo tierra, ya en coordenadas del mundo. */
    public static final class Layout {
        public final List<Room> rooms = new ArrayList<>();
        public final List<Gallery> galleries = new ArrayList<>();
        public final List<Shaft> shafts = new ArrayList<>();
        public final List<Step> cave = new ArrayList<>();
        /** Raíles por BlockPos.asLong y su forma. */
        public final Map<Long, String> rails = new LinkedHashMap<>();
        public final List<Cart> carts = new ArrayList<>();
        public int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;

        private static final int COLS = 7, ROWS = 5;
        /** Cruces de cada nivel: columnas de..a y filas de..a. */
        private static final int[][] SPAN = {{0, 6, 0, 4}, {1, 5, 0, 4}, {1, 5, 1, 4}, {2, 4, 1, 3}};

        Layout(Mine m) {
            Rand r = new Rand(Rand.hash(m.seed, 7, 1));
            // el cuarto nivel solo cabe si por debajo queda roca hasta el fondo del mundo
            int levels = m.deep - 48 >= -54 ? 4 : 3;
            // de cada nivel, qué cruces existen y cómo se unen
            int[][] links = new int[levels][COLS * ROWS]; // bit 0: hacia u+1; bit 1: hacia v+1
            for (int k = 0; k < levels; k++) tree(links[k], SPAN[k], k == 0 ? idx(3, 0) : idx(SPAN[k][0] + r.i(SPAN[k][1] - SPAN[k][0] + 1), SPAN[k][2] + r.i(SPAN[k][3] - SPAN[k][2] + 1)), r.fork(k), k == 0 ? .3 : .25);
            // pozos: cada nivel con el siguiente, en los cruces que comparten todos
            List<Integer> common = new ArrayList<>();
            for (int i = 2; i <= 4; i++) for (int j = 1; j <= 3; j++) common.add(idx(i, j));
            int[][] wells = levels == 4 ? new int[][]{{0, 1}, {1, 2}, {0, 1}, {2, 3}} : new int[][]{{0, 1}, {1, 2}, {0, 1}};
            int[] at = new int[wells.length];
            for (int k = 0; k < wells.length; k++) at[k] = common.remove(r.i(common.size()));
            int[] deck = new int[levels];
            for (int k = 0; k < levels; k++) deck[k] = m.deep - 16 * k;
            Zone[][] zones = new Zone[levels][COLS * ROWS];
            zones[0][idx(3, 0)] = Zone.PIT_HEAD;
            for (int k = 0; k < wells.length; k++) zones[wells[k][0]][at[k]] = zones[wells[k][1]][at[k]] = Zone.SHAFT;
            deal(zones[0], SPAN[0], r, Zone.EXTRACT, Zone.EXTRACT, Zone.EXTRACT, Zone.EXTRACT, Zone.STORE, Zone.CANTEEN, Zone.BARRACKS, Zone.BARRACKS, Zone.MACHINES, Zone.COLLAPSE, Zone.COLLAPSE, Zone.STORE);
            deal(zones[1], SPAN[1], r, Zone.EXTRACT, Zone.EXTRACT, Zone.EXTRACT, Zone.EXTRACT, Zone.MACHINES, Zone.COLLAPSE, Zone.STORE, Zone.CANTEEN);
            deal(zones[2], SPAN[2], r, Zone.FLOODED, Zone.EXTRACT, Zone.EXTRACT, Zone.EXTRACT, Zone.EXTRACT, Zone.COLLAPSE, Zone.STORE);
            if (levels == 4) deal(zones[3], SPAN[3], r, Zone.EXTRACT, Zone.EXTRACT, Zone.EXTRACT, Zone.COLLAPSE);
            for (int k = 0; k < levels; k++) for (int i = SPAN[k][0]; i <= SPAN[k][1]; i++) for (int j = SPAN[k][2]; j <= SPAN[k][3]; j++) {
                int n = idx(i, j), open = 0;
                if (zones[k][n] == null) zones[k][n] = Zone.JUNCTION;
                int x = m.wx((i - 3) * GRID, m.start() + j * GRID), z = m.wz((i - 3) * GRID, m.start() + j * GRID), y = deck[k];
                for (int[] d : new int[][]{{1, 0, 1, n}, {-1, 0, 1, i > 0 ? n - 1 : -1}, {0, 1, 2, n}, {0, -1, 2, j > 0 ? n - COLS : -1}}) {
                    if (d[3] < 0 || (links[k][d[3]] & d[2]) == 0) continue;
                    open |= bit(m.f.getClockWise().getStepX() * d[0] + m.f.getStepX() * d[1], m.f.getClockWise().getStepZ() * d[0] + m.f.getStepZ() * d[1]);
                }
                if (k == 0 && zones[k][n] == Zone.PIT_HEAD) open |= bit(-m.f.getStepX(), -m.f.getStepZ());
                Zone q = zones[k][n];
                if (q != Zone.SHAFT) {
                    int half = switch (q) { case JUNCTION -> 4; case PIT_HEAD -> 9; case COLLAPSE -> 9; case CANTEEN, BARRACKS -> 10; default -> r.i(11, 12); };
                    int h = switch (q) { case JUNCTION -> 7; case EXTRACT, FLOODED, MACHINES -> 10; default -> 8; };
                    rooms.add(new Room(q, k, x, y, z, half, h, open, r.next()));
                }
                // galerías hacia delante y hacia un lado
                if ((links[k][n] & 1) != 0) galleries.add(new Gallery(x, z, m.wx((i - 2) * GRID, m.start() + j * GRID), m.wz((i - 2) * GRID, m.start() + j * GRID), y, 3, 6, false, r.next()));
                if ((links[k][n] & 2) != 0) galleries.add(new Gallery(x, z, m.wx((i - 3) * GRID, m.start() + (j + 1) * GRID), m.wz((i - 3) * GRID, m.start() + (j + 1) * GRID), y, 3, 6, false, r.next()));
                // ramales ciegos hacia fuera de la cuadrícula, donde se sigue picando; los de abajo llegan más lejos y a veces
                // acaban en una cueva de verdad
                for (int[] d : new int[][]{{-1, 0, i == SPAN[k][0] ? 1 : 0}, {1, 0, i == SPAN[k][1] ? 1 : 0}, {0, 1, j == SPAN[k][3] ? 1 : 0}}) {
                    if (d[2] == 0 || q == Zone.SHAFT || !r.chance(.55)) continue;
                    int len = k >= 2 ? r.i(18, 40) : r.i(14, 24), sx = m.f.getClockWise().getStepX() * d[0] + m.f.getStepX() * d[1], sz = m.f.getClockWise().getStepZ() * d[0] + m.f.getStepZ() * d[1];
                    galleries.add(new Gallery(x, z, x + sx * len, z + sz * len, y, 2, 4, true, r.next()));
                }
            }
            for (int k = 0; k < wells.length; k++) {
                int i = at[k] % COLS, j = at[k] / COLS;
                shafts.add(new Shaft(m.wx((i - 3) * GRID, m.start() + j * GRID), m.wz((i - 3) * GRID, m.start() + j * GRID), deck[wells[k][1]], deck[wells[k][0]]));
            }
            if (m.exit != null) cave(m);
            rails(m, r.fork(31));
            for (Room o : rooms) grow(o.box(), 4);
            for (Gallery o : galleries) grow(o.box(), 2);
            for (Shaft o : shafts) grow(o.box(), 2);
            for (Step o : cave) grow(new Box(o.x, o.y, o.z, o.x, o.y, o.z), 8);
            if (!cave.isEmpty()) { Step o = cave.get(cave.size() - 1); grow(new Box(o.x, o.y, o.z, o.x, o.y, o.z), 40); }
            grow(new Box(m.wx(-12, -30), 0, m.wz(-12, -30), m.wx(-12, -30), 0, m.wz(-12, -30)), 2);
            grow(new Box(m.wx(12, m.start()), 0, m.wz(12, m.start()), m.wx(12, m.start()), 0, m.wz(12, m.start())), 2);
            for (House o : m.town) grow(new Box(o.x0, 0, o.z0, o.x0 + o.w - 1, 0, o.z0 + o.d - 1), 4);
            for (int v : new int[]{0, -STREET - 26}) grow(new Box(m.sx(0, v), 0, m.sz(0, v), m.sx(0, v), 0, m.sz(0, v)), 6);
        }

        private void grow(Box b, int m) { x0 = Math.min(x0, b.x0 - m); z0 = Math.min(z0, b.z0 - m); x1 = Math.max(x1, b.x1 + m); z1 = Math.max(z1, b.z1 + m); }

        private static int idx(int i, int j) { return j * COLS + i; }

        /** 0 norte, 1 este, 2 sur, 3 oeste. */
        private static int bit(int dx, int dz) { return 1 << (dz < 0 ? 0 : dx > 0 ? 1 : dz > 0 ? 2 : 3); }

        /** Árbol que llega a todos los cruces, más algunos enlaces de sobra para poder dar la vuelta. */
        private static void tree(int[] links, int[] span, int from, Rand r, double extra) {
            boolean[] in = new boolean[COLS * ROWS];
            List<Integer> path = new ArrayList<>(List.of(from));
            in[from] = true;
            while (!path.isEmpty()) {
                int n = path.get(path.size() - 1), i = n % COLS, j = n / COLS;
                List<Integer> next = new ArrayList<>();
                if (i > span[0] && !in[n - 1]) next.add(n - 1);
                if (i < span[1] && !in[n + 1]) next.add(n + 1);
                if (j > span[2] && !in[n - COLS]) next.add(n - COLS);
                if (j < span[3] && !in[n + COLS]) next.add(n + COLS);
                if (next.isEmpty()) { path.remove(path.size() - 1); continue; }
                int o = r.pick(next);
                links[Math.min(n, o)] |= Math.abs(n - o) == 1 ? 1 : 2;
                in[o] = true;
                path.add(o);
            }
            for (int i = span[0]; i <= span[1]; i++) for (int j = span[2]; j <= span[3]; j++) {
                if (i < span[1] && r.chance(extra)) links[idx(i, j)] |= 1;
                if (j < span[3] && r.chance(extra)) links[idx(i, j)] |= 2;
            }
        }

        private static void deal(Zone[] z, int[] span, Rand r, Zone... want) {
            List<Integer> free = new ArrayList<>();
            for (int i = span[0]; i <= span[1]; i++) for (int j = span[2]; j <= span[3]; j++) if (z[idx(i, j)] == null) free.add(idx(i, j));
            for (Zone q : want) if (!free.isEmpty()) z[free.remove(r.i(free.size()))] = q;
        }

        /** La gruta: del extremo de la primera fila hasta la segunda salida, subiendo poco a poco y culebreando. */
        private void cave(Mine m) {
            int ax = m.wx(m.exit[0] < 0 ? -3 * GRID : 3 * GRID, m.start()), az = m.wz(m.exit[0] < 0 ? -3 * GRID : 3 * GRID, m.start());
            // tres bloques hundida, para que la boca se abra en la ladera
            int bx = m.wx(m.exit[0], m.exit[1]), bz = m.wz(m.exit[0], m.exit[1]), top = m.exit[2] - 3;
            double len = Math.hypot(bx - ax, bz - az), px = -(bz - az) / len, pz = (bx - ax) / len;
            int n = (int) len + 6;
            for (int k = 0; k <= n; k++) {
                double t = k / len, bend = Math.sin(Math.min(1, t) * Math.PI) * Math.sin(t * 7 + (m.seed & 7)) * 5;
                int x = (int) Math.round(ax + (bx - ax) * t + px * bend), y = (int) Math.round(m.deep + (top - m.deep) * Math.min(1, Math.max(0, (t - .08) / .9))), z = (int) Math.round(az + (bz - az) * t + pz * bend);
                // nunca dos pasos en la misma columna ni más de un bloque de subida entre uno y otro
                Step o = cave.isEmpty() ? null : cave.get(cave.size() - 1);
                if (o != null && o.x == x && o.z == z) continue;
                cave.add(new Step(x, o == null ? y : Math.min(y, o.y + 1), z));
            }
        }

        /** Vías por el centro de las galerías y las salas, unidas en los cruces, y las vagonetas encima. */
        private void rails(Mine m, Rand r) {
            Map<Long, Integer> sides = new LinkedHashMap<>();
            for (Gallery g : galleries) {
                int sx = Integer.signum(g.x1 - g.x0), sz = Integer.signum(g.z1 - g.z0), len = Math.abs(g.x1 - g.x0) + Math.abs(g.z1 - g.z0);
                if (g.stub) len -= 2;
                for (int k = 0; k <= len; k++) {
                    long p = BlockPos.asLong(g.x0 + sx * k, g.y + 1, g.z0 + sz * k);
                    int b = (k > 0 ? bit(-sx, -sz) : 0) | (k < len ? bit(sx, sz) : 0);
                    sides.merge(p, b, (a, c) -> a | c);
                }
            }
            for (Shaft s : shafts) for (int x = -Shaft.HALF + 1; x < Shaft.HALF; x++) for (int z = -Shaft.HALF + 1; z < Shaft.HALF; z++) for (int y = s.bottom; y <= s.top; y += 16) sides.remove(BlockPos.asLong(s.x + x, y + 1, s.z + z));
            // los tramos rectos de los que salen las vagonetas
            List<long[]> straight = new ArrayList<>();
            for (var e : sides.entrySet()) {
                int b = e.getValue();
                // con tres o cuatro lados manda la recta que pasa de largo
                String shape = (b & 5) == 5 ? "north_south" : (b & 10) == 10 ? "east_west"
                        : b == 3 ? "north_east" : b == 9 ? "north_west" : b == 6 ? "south_east" : b == 12 ? "south_west"
                        : (b & 5) != 0 ? "north_south" : "east_west";
                boolean plain = b == 5 || b == 10;
                if (plain && r.chance(.035)) continue; // le falta un trozo
                rails.put(e.getKey(), shape);
                if (plain) straight.add(new long[]{e.getKey(), shape.equals("east_west") ? 1 : 0});
            }
            int max = FCConfig.GALLERY_CARTS.get();
            var used = new java.util.HashSet<Long>();
            for (int tries = 0; carts.size() < max && tries < max * 6 && !straight.isEmpty(); tries++) {
                long[] q = straight.get(r.i(straight.size()));
                int n = r.chance(.35) ? r.i(2, 4) : 1; // sueltas o en pequeños convoyes
                String load = r.pick("minecraft:coal_block", "minecraft:raw_iron_block", "minecraft:raw_copper_block", "minecraft:gravel", "minecraft:cobblestone", "minecraft:coarse_dirt", "", "");
                if (m.gold && r.chance(.12)) load = "minecraft:gold_ore";
                for (int k = 0; k < n && carts.size() < max; k++) {
                    int x = BlockPos.getX(q[0]) + (q[1] == 1 ? k * 2 : 0), y = BlockPos.getY(q[0]), z = BlockPos.getZ(q[0]) + (q[1] == 1 ? 0 : k * 2);
                    if (!rails.containsKey(BlockPos.asLong(x, y, z)) || !used.add(BlockPos.asLong(x, y, z))) break;
                    carts.add(new Cart(x, y, z, load));
                }
            }
        }
    }

    /* ---------- dónde ---------- */

    private static boolean badlands(Holder<Biome> b) { return b.is(BiomeTags.IS_BADLANDS) || b.is(Tags.Biomes.IS_BADLANDS); }

    private static boolean desert(Holder<Biome> b) { return b.is(Tags.Biomes.IS_DESERT); }

    private static boolean arid(Holder<Biome> b) { return desert(b) || badlands(b); }

    private Mine spot(int gx, int gz) {
        Rand r = new Rand(Rand.hash(w.seed ^ 0x6A11, gx, gz));
        double chance = FCConfig.GALLERY_CHANCE.get();
        if (!Struct.MINESHAFT.on() || chance <= 0) return null;
        // las minas a cielo abierto son pocas y los desiertos también: las suyas no se sortean
        boolean luck = r.chance(chance);
        Mine m = quarry(gx, gz, r.fork(5));
        if (m == null) m = gold(gx, gz, r.fork(6));
        return m != null || !luck ? m : hill(gx, gz, r, null, 260, 10, 8);
    }

    /** La mina de oro de la celda, si pisa desierto o badlands: se busca solo ahí y con más empeño. */
    private Mine gold(int gx, int gz, Rand r) {
        int s = FCConfig.GALLERY_SPACING.get(), edge = Math.min(s / 3, REACH + 10), step = 48;
        List<int[]> dry = new ArrayList<>();
        for (int i = edge; i <= s - edge; i += step) for (int j = edge; j <= s - edge; j += step) {
            int x = gx * s + i, z = gz * s + j, h = w.t.near(x, z);
            if (h >= w.t.sea + 4 && arid(w.t.biome(x, h, z))) dry.add(new int[]{x, z});
        }
        return dry.isEmpty() ? null : hill(gx, gz, r, dry, 400, 16, 16);
    }

    private record Try(int x, int z, int g, int deep, Direction f, double v, Entry entry, Town town) {}

    /** Entrada en una ladera o, donde no hay monte, en trinchera sobre terreno llano. dry = puntos de los que no alejarse, o null. */
    private Mine hill(int gx, int gz, Rand r, List<int[]> dry, int tries, int hills, int flats) {
        int s = FCConfig.GALLERY_SPACING.get(), edge = Math.min(s / 3, REACH + 10);
        Terrain t = w.t;
        List<Try> good = new ArrayList<>(), flat = new ArrayList<>();
        for (int c = 0; c < tries && good.size() < hills; c++) {
            int x = gx * s + r.i(edge, s - edge), z = gz * s + r.i(edge, s - edge);
            if (dry != null) { int[] q = r.pick(dry); x = q[0] + r.i(-24, 24); z = q[1] + r.i(-24, 24); }
            int h = t.near(x, z);
            if (h < t.sea + 4 || h > 220 || dry != null && !arid(t.biome(x, h, z))) continue;
            Direction f = null;
            double rise = 11;
            for (Direction d : Direction.Plane.HORIZONTAL) { double q = t.at(x + d.getStepX() * 40, z + d.getStepZ() * 40) - h; if (q > rise) { rise = q; f = d; } }
            if (f == null) {
                // llano: la boca a ras de suelo y la rampa en trinchera
                if (flat.size() >= flats) continue;
                f = Direction.from2DDataValue(c & 3);
                int top = (int) Math.round(t.at(x, z));
                if (top < t.sea + 6 || Math.abs(t.at(x + f.getStepX() * 14, z + f.getStepZ() * 14) - top) > 3 || Math.abs(t.at(x - f.getStepX() * 12, z - f.getStepZ() * 12) - top) > 4) continue;
                int low = low(x, z, f, top - 34);
                int deep = Math.min(top - 18, low - 18);
                if (top - deep > 46 || deep < -18) continue;
                Town town = new Town(x, z, f, top, null, Entry.LLANO);
                if (town.plan()) flat.add(new Try(x, z, top, deep, f, town.score() - (top - deep) * .4, Entry.LLANO, town));
                continue;
            }
            // el suelo de la boca queda hundido en la ladera: así el pórtico asoma de un corte en la roca y no suelto
            int top = (int) Math.round(t.at(x, z)), g = top - 6;
            int fx = f.getStepX(), fz = f.getStepZ();
            // detrás sigue subiendo y delante baja hasta más o menos la altura del suelo de la boca
            double front = t.at(x - fx * 20, z - fz * 20) - top;
            if (t.at(x + fx * 14, z + fz * 14) - top < 4 || front < -14 || front > -2 || t.at(x - fx * 8, z - fz * 8) - top > 0) continue;
            int low = low(x, z, f, g - 34);
            // 18 bloques: las salas más altas llegan a 14 y encima tiene que quedar roca
            int deep = Math.min(g - 10, low - 18);
            if (g - deep > 46 || deep < -18) continue;
            Town town = new Town(x, z, f, g, null, Entry.LADERA);
            if (town.plan()) good.add(new Try(x, z, g, deep, f, Math.min(rise, 50) + Math.min(50, g - t.sea) * .4 - (g - deep) * .4 + town.score(), Entry.LADERA, town));
        }
        // el monte, primero; el llano, cuando no hay ladera que valga.
        for (Try q : flat) good.add(new Try(q.x, q.z, q.g, q.deep, q.f, q.v - 200, q.entry, q.town));
        good.sort((a, b) -> Double.compare(b.v, a.v));
        for (Try q : good) {
            int cx = q.x + q.f.getStepX() * MID, cz = q.z + q.f.getStepZ() * MID;
            if (taken(cx, cz, q.town, 200)) continue;
            Holder<Biome> b = t.biome(q.x, q.g, q.z);
            return new Mine(q.x, q.z, q.g, q.deep, q.f, exit(q.x, q.z, q.g, q.deep, q.f, r), r.next(), b, q.entry, null, q.town);
        }
        if (dry == null) why(good.isEmpty() ? 6 : 7);
        return null;
    }

    /** La red queda bajo lo más hondo que tenga encima. */
    private int low(int x, int z, Direction f, int stop) {
        int fx = f.getStepX(), fz = f.getStepZ(), sx = f.getClockWise().getStepX(), sz = f.getClockWise().getStepZ(), low = Integer.MAX_VALUE;
        for (int v = 16; v <= 208 && low > stop; v += 16) for (int u = -128; u <= 128; u += 16) low = Math.min(low, w.t.near(x + sx * u + fx * v, z + sz * u + fz * v));
        return low;
    }

    /** ¿Hay ya algo de más preferencia donde irían la red o el pueblo? city = lo que se separa la red de las ciudades. */
    private boolean taken(int cx, int cz, Town town, int city) {
        if (w.tokyoNear(cx, cz, 190) || w.inCity(cx, cz, city) || w.railBlocks(cx, cz, 180) || w.plants.near(cx, cz, 240)
                || w.landmarks.near(cx, cz, 170) || w.bunkers.spotNear(cx, cz, 150)) return true;
        int x = town.cx(), z = town.cz();
        return w.inCity(x, z, 110) || w.railBlocks(x, z, 70) || w.plants.near(x, z, 90) || w.landmarks.near(x, z, 60) || w.bunkers.spotNear(x, z, 60);
    }

    /**
     * Entrada por la pared de una mina a cielo abierto cuyo centro cae en la celda: la boca a unos 20 bloques bajo el
     * borde, al final de un tramo de la rampa en espiral, y el pueblo arriba, por ese lado del cráter.
     */
    private Mine quarry(int gx, int gz, Rand r) {
        if (!Struct.MINE.on()) return null;
        int s = FCConfig.GALLERY_SPACING.get();
        boolean any = false;
        for (Quarry q : w.quarries.near(gx * s + s / 2, gz * s + s / 2, s / 2)) {
            if (Math.floorDiv(q.x, s) != gx || Math.floorDiv(q.z, s) != gz) continue;
            any = true;
            // primero el lado contrario a las casetas y la entrada del pueblo; si hay algo en la rampa, un poco más allá o una vuelta más abajo
            for (Direction d : new Direction[]{q.gate.getOpposite(), q.gate.getClockWise(), q.gate.getCounterClockWise()})
                for (int down : new int[]{18, 28}) for (int o : new int[]{0, 14, -14, 28, -28, 42, -42}) {
                    Mine m = Math.abs(o) > q.R * .4 ? null : pitMouth(q, d, o, down, r);
                    if (m != null) return m;
                }
        }
        if (!any) why(0);
        return null;
    }

    /** La boca en la pared del lado d del cráter, desviada side bloques del eje y a down o más por debajo del borde; null si ahí no puede ser. */
    private Mine pitMouth(Quarry q, Direction d, int side, int down, Rand r) {
        int dx = d.getStepX(), dz = d.getStepZ(), sx = d.getClockWise().getStepX(), sz = d.getClockWise().getStepZ(), cx = q.x + sx * side, cz = q.z + sz * side, at = -1, g = 0;
        for (int k = q.R - 1; k > 30 && at < 0; k--) {
            int px = cx + dx * k, pz = cz + dz * k;
            double n = q.down(q.rim(px, pz), q.turn(px, pz));
            if (n >= 0 && q.floor2(n) / 2 <= q.g - down) { at = k; g = q.floor2(n) / 2; }
        }
        if (at < 0) { why(1); return null; }
        int x = cx + dx * at, z = cz + dz * at;
        // delante de la boca, rampa llana
        for (int k = 3; k <= 8; k += 5) { int px = x - dx * k, pz = z - dz * k; if (Math.abs(q.floor2(q.down(q.rim(px, pz), q.turn(px, pz))) / 2 - g) > 1) { why(1); return null; } }
        for (var o : q.items()) if (o.x0() < x + 8 && o.x0() + o.v().sx > x - 8 && o.z0() < z + 8 && o.z0() + o.v().sz > z - 8 && o.y0() < g + 12 && o.y0() + o.v().sy > g - 4) { why(2); return null; }
        // la red queda bajo el monte de fuera del cráter
        int low = g + 9;
        for (int v = 16; v <= 208; v += 16) for (int u = -128; u <= 128; u += 16) { int px = x + sx * u + dx * v, pz = z + sz * u + dz * v; if (q.rim(px, pz) >= q.R) low = Math.min(low, w.t.near(px, pz)); }
        int deep = Math.min(g - 16, low - 18);
        if (g - deep > 46 || deep < -18) { why(3); return null; }
        // el pueblo empieza en el borde y su calle se aleja del cráter
        int rim = at;
        while (rim < q.R + 30 && q.rim(cx + dx * rim, cz + dz * rim) < q.R + 4) rim++;
        Town town = new Town(cx + dx * rim, cz + dz * rim, d.getOpposite(), q.g, q, Entry.CANTERA);
        if (!town.plan()) { why(4); return null; }
        if (taken(x + dx * MID, z + dz * MID, town, 90)) { why(5); return null; }
        return new Mine(x, z, g, deep, d, exit(x, z, g, deep, d, r), r.next(), w.t.biome(x, q.g, z), Entry.CANTERA, q, town);
    }

    /** Segunda salida {u, v, y}: un punto de la ladera al que la gruta llega andando sin asomar antes de tiempo. */
    private int[] exit(int x, int z, int g, int deep, Direction f, Rand r) {
        Terrain t = w.t;
        int fx = f.getStepX(), fz = f.getStepZ(), sx = f.getClockWise().getStepX(), sz = f.getClockWise().getStepZ(), start = g - deep + 18;
        next:
        for (int c = 0; c < 60; c++) {
            int side = r.chance(.5) ? -1 : 1, u = side * r.i(110, 180), v = r.i(-20, start + 60);
            int h = (int) Math.round(t.at(x + sx * u + fx * v, z + sz * u + fz * v));
            double len = Math.hypot(u - side * 3 * GRID, v - start);
            if (h < t.sea + 4 || h - deep < 6 || (h - deep) * 1.9 > len) continue;
            // más allá el monte no puede subir: la gruta saldría enterrada
            double du = (u - side * 3 * GRID) / len, dv = (v - start) / len;
            for (int k = 8; k <= 24; k += 8) if (t.at(x + sx * (u + du * k) + fx * (v + dv * k), z + sz * (u + du * k) + fz * (v + dv * k)) > h + 2) continue next;
            for (double k = .2; k < .75; k += .18) {
                int mu = (int) (side * 3 * GRID + (u - side * 3 * GRID) * k), mv = (int) (start + (v - start) * k);
                if (t.near(x + sx * mu + fx * mv, z + sz * mu + fz * mv) < deep + (h - deep) * k + 9) continue next;
            }
            return new int[]{u, v, h};
        }
        return null;
    }

    /** Lo que se sitúa después de planear pueblos y carreteras. */
    private boolean clear(Mine m) {
        int x = m.cx(), z = m.cz();
        for (Quarry q : w.quarries.near(x, z, 170)) if (q != m.pit) return why(8);
        if (!w.railsNear(x, z, 170).isEmpty()) return why(9);
        // un túnel de carretera cruzaría las galerías de arriba
        for (Road o : w.wayRoads(x, z, 250)) for (int i = 0; i < o.n; i += 6) if (Math.abs(o.x[i] - x) < 160 && Math.abs(o.z[i] - z) < 160) return why(10);
        // y el pueblo, sin casas de campo, torres, trenes perdidos, tendidos ni carreteras por medio
        int tx = m.sx(0, -STREET / 2), tz = m.sz(0, -STREET / 2);
        if (w.farms.near(tx, tz, 90) != null || !w.grid.near(tx, tz).isEmpty()) return why(11);
        Mast o = w.mastNear(tx, tz);
        if (o != null && Math.hypot(o.x() - tx, o.z() - tz) < 70) return why(11);
        if (w.convoyNear(tx, tz) != null) return why(11);
        for (Road q : w.roadsNear(tx, tz, 60)) for (int i = 0; i < q.n; i += 6) if (Math.hypot(q.x[i] - tx, q.z[i] - tz) < 48) return why(10);
        return true;
    }

    /* ---------- el pueblo ---------- */

    /** Altura del suelo junto a una mina a cielo abierto, como lo deja QuarryGen.edge. */
    private int apron(Quarry q, int x, int z) {
        int t = (int) Math.round(w.t.at(x, z));
        double d = Math.max(0, q.rim(x, z) - q.yard(x, z));
        if (q.rim(x, z) > q.R + Quarry.APRON - 6) return t;
        int up = (int) Math.round(d * .42 + d * d * .012);
        return d <= 0 ? q.g : Math.max(q.g - up, Math.min(q.g + up, t));
    }

    /** Lo que se piensa poner: tipo, lado de la calle, v del centro, ancho (a lo largo de la calle) y fondo. */
    private record Want(String type, int side, int v, int w, int d) {}

    private static final Want[] WANTS = {
            new Want("saloon", -1, -22, 15, 13), new Want("store", 1, -21, 13, 12), new Want("bank", 1, -35, 11, 11), new Want("office", -1, -36, 9, 11), new Want("sheriff", 1, -47, 9, 11),
            new Want("tower", -1, -47, 7, 7), new Want("house", 1, -58, 9, 10), new Want("house", -1, -57, 9, 10), new Want("stable", -1, -69, 11, 9), new Want("house", 1, -69, 9, 10),
            new Want("church", 1, -82, 9, 14), new Want("graves", -1, -83, 9, 7)};

    /** El pueblo mientras se busca sitio: qué edificios caben, cada uno a la altura de su trozo de terreno. */
    private final class Town {
        final int x, z, base;
        final Direction f;
        private final Quarry pit;
        private final Entry entry;
        private int[] road;
        private final List<int[]> at = new ArrayList<>(); // {índice del deseo o -1 para el castillete, x0, z0, ancho, fondo, altura, desnivel}
        private final List<String> types = new ArrayList<>();
        private final List<Direction> fronts = new ArrayList<>();
        private final List<int[]> size = new ArrayList<>();

        Town(int x, int z, Direction f, int base, Quarry pit, Entry entry) { this.x = x; this.z = z; this.f = f; this.base = base; this.pit = pit; this.entry = entry; }

        int cx() { return x - f.getStepX() * STREET / 2; }

        int cz() { return z - f.getStepZ() * STREET / 2; }

        private int ground(int px, int pz) { return pit == null ? (int) Math.round(w.t.at(px, pz)) : apron(pit, px, pz); }

        /** Cuanto más llana la calle y más casas caben, mejor. */
        double score() {
            double rough = 0;
            for (int[] a : at) rough += a[6] + Math.abs(a[5] - base) * .5;
            return at.size() * 4 - rough / Math.max(1, at.size());
        }

        /** Perfil de la calle: a ras de la boca al llegar a ella y, más allá, siguiendo el terreno sin saltos de más de un bloque. */
        private void road() {
            int[] y = new int[STREET + 1], raw = new int[STREET + 7];
            for (int k = 0; k < raw.length; k++) raw[k] = ground(x - f.getStepX() * (k - 3), z - f.getStepZ() * (k - 3));
            y[0] = base;
            for (int k = 1, flat = entry == Entry.CANTERA ? 2 : 12; k <= STREET; k++) {
                int sum = 0;
                for (int q = 0; q < 7; q++) sum += raw[k + q];
                y[k] = k <= flat ? base : Math.max(y[k - 1] - 1, Math.min(y[k - 1] + 1, Math.max(w.t.sea, Math.round(sum / 7f))));
            }
            road = y;
        }

        /** Coloca los edificios; false si no caben los suficientes para llamarlo pueblo. */
        boolean plan() {
            road();
            // el castillete: sobre la trinchera en llano, a un lado de la boca en la ladera y en el borde del cráter
            if (entry == Entry.LLANO) place("portal", -5, 6, 11, 8, f.getOpposite(), base);
            else if (entry == Entry.LADERA) { if (!fit("headframe", 8, -10, 9, 9, f.getCounterClockWise()) && !fit("headframe", -16, -10, 9, 9, f.getClockWise())) return false; }
            else if (!fit("headframe", 7, -12, 9, 9, f.getCounterClockWise()) && !fit("headframe", -15, -12, 9, 9, f.getClockWise())) return false;
            int houses = 0;
            for (Want q : WANTS) {
                Direction front = q.side > 0 ? f.getCounterClockWise() : f.getClockWise();
                boolean got = false;
                for (int[] o : new int[][]{{0, 0}, {0, -3}, {0, 3}, {3, 0}, {3, -4}, {3, 4}, {7, 0}}) {
                    int u = q.side > 0 ? 5 + o[0] : -5 - o[0] - q.d + 1;
                    if (fit(q.type, u, q.v + o[1] - q.w / 2, q.d, q.w, front)) { got = true; break; }
                }
                if (got) houses++;
            }
            return houses >= 7;
        }

        /** Rectángulo u0..u0+du-1, v0..v0+dv-1 del marco del pueblo: entra si el terreno es bastante llano y no pisa a otro. */
        private boolean fit(String type, int u0, int v0, int du, int dv, Direction front) {
            int[] b = box(u0, v0, du, dv);
            for (int[] a : at) if (b[0] < a[1] + a[3] + 1 && b[0] + b[2] + 1 > a[1] && b[1] < a[2] + a[4] + 1 && b[1] + b[3] + 1 > a[2]) return false;
            if (pit != null) {
                // ni asomado al cráter ni encima de las casetas de la mina a cielo abierto
                for (int k = 0; k < 4; k++) if (pit.rim(b[0] + (k & 1) * (b[2] - 1), b[1] + (k >> 1) * (b[3] - 1)) < pit.R + 3) return false;
                for (var o : pit.items()) if (o.x0() < b[0] + b[2] + 2 && o.x0() + o.v().sx > b[0] - 2 && o.z0() < b[1] + b[3] + 2 && o.z0() + o.v().sz > b[1] - 2) return false;
            }
            int[] h = new int[25];
            for (int k = 0; k < 25; k++) h[k] = ground(b[0] + (b[2] - 1) * (k % 5) / 4, b[1] + (b[3] - 1) * (k / 5) / 4);
            Arrays.sort(h);
            // la puerta queda a la altura de la calle, un escalón arriba o abajo como mucho; lo que sobra se corta del monte
            int s = road[Math.max(0, Math.min(STREET, -(v0 + dv / 2)))], y = Math.max(s - 1, Math.min(s + 1, h[12])), range = h[23] - h[1];
            if (range > 7 || Math.abs(y - h[12]) > 3 || y < w.t.sea || h[0] < w.t.sea - 1) return false;
            add(type, b, du, dv, front, y, range);
            return true;
        }

        private void place(String type, int u0, int v0, int du, int dv, Direction front, int y) { add(type, box(u0, v0, du, dv), du, dv, front, y, 0); }

        /** {x0, z0, ancho en X, fondo en Z}. */
        private int[] box(int u0, int v0, int du, int dv) {
            Direction side = f.getClockWise();
            int ax = x + side.getStepX() * u0 + f.getStepX() * v0, az = z + side.getStepZ() * u0 + f.getStepZ() * v0;
            int bx = x + side.getStepX() * (u0 + du - 1) + f.getStepX() * (v0 + dv - 1), bz = z + side.getStepZ() * (u0 + du - 1) + f.getStepZ() * (v0 + dv - 1);
            return new int[]{Math.min(ax, bx), Math.min(az, bz), Math.abs(bx - ax) + 1, Math.abs(bz - az) + 1};
        }

        private void add(String type, int[] b, int du, int dv, Direction front, int y, int range) {
            at.add(new int[]{types.size(), b[0], b[1], b[2], b[3], y, range});
            types.add(type); fronts.add(front);
            // medidas del edificio sin girar: ancho de fachada y fondo
            boolean alongZ = front.getAxis() == Direction.Axis.X;
            size.add(new int[]{alongZ ? b[3] : b[2], alongZ ? b[2] : b[3]});
        }

        List<House> build(Theme theme, boolean gold, boolean red, long seed) {
            List<House> l = new ArrayList<>();
            for (int i = 0; i < at.size(); i++) {
                int[] a = at.get(i);
                l.add(new House(types.get(i), a[1], a[2], a[5], a[3], a[4], size.get(i)[0], size.get(i)[1], fronts.get(i), theme, gold, red, Rand.hash(seed, a[1], a[2])));
            }
            return List.copyOf(l);
        }
    }

    /** Las que dibujan algo a menos de m de (x, z). */
    public List<Mine> near(int x, int z, int m) {
        int s = FCConfig.GALLERY_SPACING.get(), q = REACH + m;
        List<Mine> l = null;
        for (int j = Math.floorDiv(z - q - OUT, s); j <= Math.floorDiv(z + q + OUT, s); j++) for (int i = Math.floorDiv(x - q - OUT, s); i <= Math.floorDiv(x + q + OUT, s); i++) {
            Mine o = spots.get(Memo.key(i, j));
            if (o == null || Math.abs(x - o.cx()) > q || Math.abs(z - o.cz()) > q || (o = all.get(Memo.key(i, j))) == null) continue;
            if (l == null) l = new ArrayList<>(1);
            l.add(o);
        }
        return l == null ? List.of() : l;
    }

    /** ¿Está (x, z) en una boca o en su pueblo? Ahí no se plantan aldeas ni torres ajenas. */
    boolean mouth(int x, int z) {
        int s = FCConfig.GALLERY_SPACING.get(), q = 440;
        for (int j = Math.floorDiv(z - q, s); j <= Math.floorDiv(z + q, s); j++) for (int i = Math.floorDiv(x - q, s); i <= Math.floorDiv(x + q, s); i++) {
            Mine o = spots.get(Memo.key(i, j));
            if (o == null) continue;
            boolean near = Math.abs(x - o.x) <= 40 && Math.abs(z - o.z) <= 40 || Math.abs(x - o.sx(0, -STREET / 2)) <= 60 && Math.abs(z - o.sz(0, -STREET / 2)) <= 60;
            if (near && all.get(Memo.key(i, j)) != null) return true;
        }
        return false;
    }

    /** La más cercana. Planea pueblos y carreteras: fuera del hilo del servidor. */
    public Mine nearest(int x, int z, int rings) { return Bunkers.nearest(x, z, rings, FCConfig.GALLERY_SPACING.get(), k -> { Mine o = spots.get(k); return o == null ? Double.NaN : Math.hypot(x - o.x, z - o.z); }, all::get, o -> Math.hypot(x - o.x, z - o.z)); }
}
