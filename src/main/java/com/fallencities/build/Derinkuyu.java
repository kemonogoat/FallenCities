package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;
import net.minecraft.core.Direction;

/**
 * Ciudad excavada en toba, de 120 x 120 y de ocho a diez niveles. Primero se planea cada nivel (salas, pasos y escaleras a los vecinos) y luego se talla.
 * Las salas de un nivel se unen con un árbol de túneles más algunos lazos; entre dos niveles hay hasta tres escaleras, cada una con su puerta de piedra redonda.
 * Los pozos de ventilación bajan hasta el agua del fondo; el del centro sale a la plaza y a su alrededor baja la escalera de entrada.
 * Todo el bloque es macizo, así que no le entran cuevas ni agua. Función pura de la semilla y de lo que haya hasta la superficie.
 */
public final class Derinkuyu {
    public static final int S = 120;
    /** Alto de un nivel; el último es algo más alto por la iglesia. */
    private static final int STEP = 8, LAST = 10, C = S / 2, RING = 9;
    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, O = Direction.WEST;
    private static final B.Mix SKIN = B.mix("smooth_sandstone*5,sandstone*4"), DARK = B.mix("create:ochrum|sandstone*7,packed_mud*2,sandstone"), FLOOR = B.mix("smooth_sandstone*6,sandstone"), DIRT = B.mix("create:ochrum|sandstone*5,packed_mud"),
            SOOT = B.mix("black_terracotta*3,coal_block,blackstone*2,brown_terracotta*2"), WALL = B.mix("smooth_sandstone*4,cut_sandstone*3,sandstone*3,calcite*2");

    enum Kind { HOME, KITCHEN, STABLE, CELLAR, STORE, HALL, TOMB, VENT, ENTRY, SCHOOL, CHAPEL }

    /** Sala: centro, radios, alto libre y lo que sube su suelo sobre el del nivel. */
    private record Room(int id, int k, int x, int z, double rx, double rz, int h, int up, Kind kind, boolean turn, long seed) {
        /** Aire que hay sobre el suelo en esa columna; 0 fuera. */
        int top(int px, int pz) {
            int dx = px - x, dz = pz - z;
            if (kind == Kind.SCHOOL || kind == Kind.CHAPEL) {
                int a = turn ? dz : dx, b = turn ? dx : dz; // b, a lo largo
                if (kind == Kind.SCHOOL) return Math.abs(b) > 10 || Math.abs(a) > 4 ? 0 : h - (Math.abs(a) == 4 ? 3 : Math.abs(a) == 3 ? 1 : 0);
                int nave = Math.abs(b) <= 9 && Math.abs(a) <= 3 ? Math.abs(a) : 9, arm = Math.abs(a) <= 10 && Math.abs(b + 3) <= 3 ? Math.abs(b + 3) : 9, apse = b < -9 && Math.hypot(b + 9, a) < 3.7 ? (int) Math.ceil(Math.hypot(b + 9, a) - .4) : 9, q = Math.min(nave, Math.min(arm, apse));
                return q > 3 ? 0 : h - (q == 3 ? 2 : q == 2 ? 1 : 0);
            }
            double t = Math.atan2(dz, dx), n = .86 + .3 * Noise.n2(seed, Math.cos(t) * 1.7 + 9, Math.sin(t) * 1.7 + 9), q = Math.hypot(dx / rx, dz / rz) / n;
            if (q >= 1) return 0;
            return Math.max(3, (int) Math.round(h + .4 - 2.4 * q * q * q + (Noise.n2(seed ^ 3, px / 3., pz / 3.) - .5) * 1.3));
        }

        int reach() { return kind == Kind.SCHOOL ? 11 : kind == Kind.CHAPEL ? 14 : (int) Math.ceil(Math.max(rx, rz) * 1.17); }
    }

    /** Escalera del nivel k al siguiente: primera celda del zaguán y hacia dónde baja. */
    private record Way(int k, int x, int z, Direction d) {
        int x(int t, int o) { return x + d.getStepX() * t + d.getClockWise().getStepX() * o; }
        int z(int t, int o) { return z + d.getStepZ() * t + d.getClockWise().getStepZ() * o; }
    }

    private final Rand r;
    private final long seed;
    /** Número de niveles, suelo de cada uno y suelo de la calle. */
    private final int n, g;
    private final int[] f;
    private final List<Room> rooms = new ArrayList<>();
    private final List<Way> ways = new ArrayList<>();
    private final List<int[]> shafts = new ArrayList<>();
    /** Por nivel y columna: sala que la ocupa, sitio que no pueden pisar otras salas, por donde no pasa un túnel y por donde se camina. */
    private final short[][] at;
    private final boolean[][] taken, block, lane;
    private final boolean[] air;
    private final Vox v;
    private final Rooms put;
    /** Túneles que no encontraron paso; lo leen las pruebas. */
    public static final java.util.concurrent.atomic.AtomicInteger LOST = new java.util.concurrent.atomic.AtomicInteger();

    /** Lo que baja la entrada desde la calle hasta el suelo del primer nivel: tramos de nueve peldaños. cover = tierra que hay que dejar encima de su techo. */
    static int drop(int cover) { return (cover + 6 + 8) / 9 * 9; }

    private Derinkuyu(long seed, int cover, int depth) {
        this.seed = seed; r = new Rand(seed);
        int d = drop(cover), want = 8 + r.i(3), fit = (depth - d - LAST - 4) / STEP + 2;
        n = Math.max(4, Math.min(want, fit));
        f = new int[n]; f[n - 1] = 4;
        for (int k = n - 2; k >= 0; k--) f[k] = f[k + 1] + (k == n - 2 ? LAST : STEP);
        g = f[0] + d;
        at = new short[n][S * S]; taken = new boolean[n][S * S]; block = new boolean[n][S * S]; lane = new boolean[n][S * S];
        air = new boolean[S * S * (g + 1)];
        v = new Vox(S, g + 14, S, g); put = new Rooms(v, r.fork(71));
    }

    public static Vox make(long seed, Theme t) { return make(seed, t, 12, 200); }

    /** depth = bloques que hay bajo la calle hasta el fondo del mundo. */
    public static Vox make(long seed, Theme t, int cover, int depth) {
        Derinkuyu q = new Derinkuyu(seed, cover, depth);
        q.plan(); q.carve(); q.stone(); q.stairs(); q.furnish(); q.town();
        Finish.connect(q.v);
        return q.v;
    }

    /** Salas de esa ciudad, para las pruebas: tipo y {nivel, x, alto sobre la calle, z}. */
    public static List<java.util.Map.Entry<String, int[]>> places(long seed, int cover, int depth) {
        Derinkuyu q = new Derinkuyu(seed, cover, depth); q.plan();
        List<java.util.Map.Entry<String, int[]>> l = new ArrayList<>();
        for (Room o : q.rooms) l.add(java.util.Map.entry(o.kind.name(), new int[]{o.k, o.x, q.f[o.k] + o.up + 1 - q.g, o.z}));
        for (Way w : q.ways) l.add(java.util.Map.entry("WAY_" + w.d, new int[]{w.k, w.x, q.f[w.k] + 1 - q.g, w.z}));
        return l;
    }

    /* ---------- plano ---------- */

    private static int i(int x, int z) { return z * S + x; }

    private static boolean in(int x, int z) { return x >= 0 && z >= 0 && x < S && z < S; }

    private void mark(boolean[] m, int x, int z, int e) { for (int a = x - e; a <= x + e; a++) for (int b = z - e; b <= z + e; b++) if (in(a, b)) m[i(a, b)] = true; }

    private void plan() {
        // el pozo del centro y otros tres, uno por cuadrante
        shafts.add(new int[]{C, C});
        int skip = r.i(4);
        for (int q = 0; q < 4; q++) if (q != skip) shafts.add(new int[]{C + (q % 2 == 0 ? -1 : 1) * r.i(24, 38), C + (q / 2 == 0 ? -1 : 1) * r.i(24, 38)});
        for (int k = 0; k < n; k++) for (int[] s : shafts) { mark(block[k], s[0], s[1], 4); mark(taken[k], s[0], s[1], 3); }
        mark(block[0], C, C, RING + 2); mark(taken[0], C, C, RING);
        // la bajada acaba en una esquina, y de ella sale la primera sala
        int side = (g - f[0]) / 9 % 4, cx = side == 0 || side == 3 ? -1 : 1, cz = side < 2 ? -1 : 1;
        add(0, C + cx * 6, C + cz * 17, 7, 6, 5, 0, Kind.ENTRY, false);
        boolean turn = r.chance(.5);
        spot(n - 1, Kind.CHAPEL, 7, turn); spot(1, Kind.SCHOOL, 6, !turn); spot(n - 1, Kind.TOMB, 5, false); spot(n - 2, Kind.TOMB, 5, false);
        for (int k = 0; k + 1 < n; k++) for (int c = 0, m = 0; c < 900 && m < 3; c++) if (way(k, c)) m++;
        for (int k = 0; k < n; k++) for (int[] s : shafts) if (k > 0 || s[0] != C) vent(k, s);
        for (int k = 0; k < n; k++) for (int c = 0, m = 0; c < 1100 && m < 34; c++) {
            boolean big = c < 60;
            double rx = big ? r.d(6, 9) : r.d(3.6, 6), rz = big ? r.d(5, 8) : r.d(3.6, 6);
            int e = (int) Math.ceil(Math.max(rx, rz) * 1.17) + 4;
            if (add(k, r.i(e, S - 1 - e), r.i(e, S - 1 - e), rx, rz, r.i(4, 5), r.chance(.3) ? 1 : 0, kind(k, big), false) != null) m++;
        }
    }

    /** Lo de arriba, para los animales y el vino; abajo, viviendas, almacenes y muertos. */
    private Kind kind(int k, boolean big) {
        double q = r.d();
        if (k == 0) return q < .34 ? Kind.STABLE : q < .55 ? Kind.CELLAR : q < .75 ? Kind.KITCHEN : Kind.STORE;
        if (k >= n - 2 && q < .16) return Kind.TOMB;
        if (big && q > .72) return Kind.HALL;
        return q < .42 ? Kind.HOME : q < .6 ? Kind.KITCHEN : q < .76 ? Kind.STORE : q < .9 ? Kind.CELLAR : k < 3 ? Kind.STABLE : Kind.HOME;
    }

    /** La sala, si cabe. */
    private Room add(int k, int x, int z, double rx, double rz, int h, int up, Kind kind, boolean turn) {
        Room o = new Room(rooms.size() + 1, k, x, z, rx, rz, h, up, kind, turn, r.next());
        int e = o.reach();
        if (x - e < 5 || z - e < 5 || x + e > S - 6 || z + e > S - 6) return null;
        for (int a = x - e; a <= x + e; a++) for (int b = z - e; b <= z + e; b++) if (o.top(a, b) > 0 && taken[k][i(a, b)]) return null;
        for (int a = x - e; a <= x + e; a++) for (int b = z - e; b <= z + e; b++) if (o.top(a, b) > 0) { at[k][i(a, b)] = (short) o.id; mark(taken[k], a, b, 2); }
        rooms.add(o);
        return o;
    }

    private void spot(int k, Kind q, int h, boolean turn) {
        for (int c = 0; c < 300; c++) if (add(k, r.i(18, S - 19), r.i(18, S - 19), q == Kind.TOMB ? 9 : 8, q == Kind.TOMB ? 7 : 8, h, 0, q, turn) != null) return;
    }

    private static final int DOOR = 2, FLAT = 4;

    /** Una escalera entre el nivel k y el siguiente con una sala en cada punta, si caben las tres cosas. */
    private boolean way(int k, int turn) {
        Way w = new Way(k, r.i(12, S - 13), r.i(12, S - 13), Direction.from2DDataValue(r.i(4)));
        int down = f[k] - f[k + 1], end = FLAT + down + 1;
        double a = r.d(4.6, 7), b = r.d(4.6, 7);
        for (Way o : ways) if ((o.k == k || o.k == k - 1) && Math.hypot(o.x - w.x, o.z - w.z) < (turn < 500 ? 34 : 20)) return false;
        for (int t = -1; t <= end; t++) for (int o = -2; o <= (t <= DOOR ? 8 : 3); o++) {
            int x = w.x(t, o), z = w.z(t, o);
            if (x < 5 || z < 5 || x > S - 6 || z > S - 6) return false;
            if (taken[k][i(x, z)] && t < end - 1 || t > DOOR && taken[k + 1][i(x, z)]) return false;
        }
        int ax = w.x(-(int) a, 1), az = w.z(-(int) a, 1), bx = w.x(end + (int) b, 0), bz = w.z(end + (int) b, 0), size = rooms.size();
        Room top = add(k, ax, az, a, a, 5, 0, kind(k, false), false);
        if (top == null) return false;
        if (add(k + 1, bx, bz, b, b, 5, 0, kind(k + 1, false), false) == null) { // se deshace la primera
            rooms.remove(size);
            Arrays.fill(taken[k], false); for (int c = 0; c < S * S; c++) if (at[k][c] == size + 1) at[k][c] = 0;
            again(k);
            return false;
        }
        ways.add(w); hold(w);
        return true;
    }

    private void hold(Way w) {
        int end = FLAT + f[w.k] - f[w.k + 1] + 1;
        for (int t = 0; t <= end; t++) for (int o = 0; o <= (t <= DOOR ? 6 : 1); o++) {
            int x = w.x(t, o), z = w.z(t, o);
            mark(taken[w.k], x, z, 2); if (t > 0) mark(block[w.k], x, z, 3);
            if (t > DOOR) { mark(taken[w.k + 1], x, z, 2); if (t < end) mark(block[w.k + 1], x, z, 3); }
        }
    }

    /** Rehace lo ocupado de un nivel con lo que queda en él. */
    private void again(int k) {
        for (int[] s : shafts) mark(taken[k], s[0], s[1], 3);
        if (k == 0) mark(taken[0], C, C, RING);
        for (int c = 0; c < S * S; c++) if (at[k][c] != 0) mark(taken[k], c % S, c / S, 2);
        for (Way o : ways) if (o.k == k || o.k == k - 1) hold(o);
    }

    /** Mirador a un pozo de ventilación. */
    private void vent(int k, int[] s) {
        int first = r.i(4);
        for (int q = 0; q < 4; q++) {
            Direction d = Direction.from2DDataValue(first + q & 3);
            if (add(k, s[0] + d.getStepX() * 8, s[1] + d.getStepZ() * 8, 3.8, 3.8, 4, 0, Kind.VENT, false) != null) return;
        }
    }

    /* ---------- talla ---------- */

    private void open(int x, int y, int z) { if (in(x, z) && y > 0 && y <= g) air[(y * S + z) * S + x] = true; }

    private boolean air(int x, int y, int z) { return in(x, z) && y > 0 && y <= g && air[(y * S + z) * S + x]; }

    private void open(int x, int z, int y, int h) { for (int q = 1; q <= h; q++) open(x, y + q, z); }

    /** Celda de paso a la altura del nivel; dentro de una sala manda el suelo de la sala. */
    private void step(int k, int x, int z, int h) {
        if (!in(x, z)) return;
        lane[k][i(x, z)] = true;
        if (at[k][i(x, z)] == 0) open(x, z, f[k], h);
    }

    private void carve() {
        for (Room o : rooms) {
            int e = o.reach(), y = f[o.k] + o.up;
            for (int x = o.x - e; x <= o.x + e; x++) for (int z = o.z - e; z <= o.z + e; z++) open(x, z, y, o.top(x, z));
        }
        for (Way w : ways) {
            int y = f[w.k], down = y - f[w.k + 1], end = FLAT + down + 1;
            for (int t = -5; t < FLAT; t++) for (int o = 0; o <= 1; o++) step(w.k, w.x(t, o), w.z(t, o), 3);
            for (int t = 0; t <= 1; t++) for (int o = 0; o <= 6; o++) step(w.k, w.x(t, o), w.z(t, o), o > 1 ? 5 : 4);
            for (int t = 0; t < down; t++) for (int o = 0; o <= 1; o++) open(w.x(FLAT + t, o), w.z(FLAT + t, o), y - t - 1, 5);
            for (int t = end - 1; t <= end + 5; t++) for (int o = 0; o <= 1; o++) step(w.k + 1, w.x(t, o), w.z(t, o), 3);
        }
        for (int k = 0; k < n; k++) join(k);
        for (int[] s : shafts) {
            boolean mid = s[0] == C;
            for (int y = 2; y <= (mid ? g : f[0] + 5); y++) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) open(s[0] + a, y, s[1] + b);
        }
        for (Room o : rooms) if (o.kind == Kind.VENT) for (int[] s : shafts) if (Math.abs(o.x - s[0]) + Math.abs(o.z - s[1]) == 8) {
            int a = Integer.signum(o.x - s[0]), b = Integer.signum(o.z - s[1]);
            for (int t = 2; t < 8; t++) for (int q = -1; q <= 1; q++) for (int y = 2; y <= (q == 0 ? 4 : 3); y++) if (at[o.k][i(s[0] + a * t + b * q, s[1] + b * t + a * q)] == 0) open(s[0] + a * t + b * q, f[o.k] + y, s[1] + b * t + a * q);
        }
        down();
    }

    /** La bajada: cuatro lados de nueve peldaños alrededor del pozo, con un rellano en cada esquina. */
    private void down() {
        int y = g;
        for (int side = 0; y >= f[0]; side++) {
            for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) { int[] p = ring(side, -6 + a, b); open(p[0], p[1], y, y == g ? 0 : 4); }
            if (y == f[0]) break;
            for (int t = 0; t < 9; t++) for (int b = 0; b < 2; b++) { int[] p = ring(side, t - 4, b); open(p[0], p[1], y - t - 1, 5); }
            if (side > 0) for (int o = 2; o <= 4; o++) for (int q = 1; q <= 2; q++) { int[] p = ring(side, 0, 6 - o); open(p[0], y - 4 + q, p[1]); } // ventana al pozo
            y -= 9;
        }
        Room e = rooms.get(0); // de la última esquina a la primera sala
        int s = Integer.signum(e.z - C), x = e.x > C ? C + 5 : C - 6;
        for (int o = 5; o <= 13; o++) for (int a = 0; a < 2; a++) step(0, x + a, C + s * o, 4);
    }

    /** Punto de la bajada: a, a lo largo de ese lado; b, hacia dentro desde el borde. */
    private static int[] ring(int side, int a, int b) {
        int o = 6 - b;
        return switch (side & 3) { case 0 -> new int[]{C + a, C - o}; case 1 -> new int[]{C + o, C + a}; case 2 -> new int[]{C - a, C + o}; default -> new int[]{C - o, C - a}; };
    }

    /** Une las salas del nivel: árbol de recorrido mínimo y algún lazo entre las que quedan cerca. */
    private void join(int k) {
        List<Room> l = new ArrayList<>(); for (Room o : rooms) if (o.k == k) l.add(o);
        int m = l.size();
        boolean[] on = new boolean[m]; double[] d = new double[m]; int[] by = new int[m];
        Arrays.fill(d, 1e9); d[0] = 0;
        for (int c = 0; c < m; c++) {
            int b = -1; for (int q = 0; q < m; q++) if (!on[q] && (b < 0 || d[q] < d[b])) b = q;
            on[b] = true;
            if (c > 0) dig(k, l.get(b), l.get(by[b]));
            for (int q = 0; q < m; q++) if (!on[q]) { double e = gap(l.get(q), l.get(b)); if (e < d[q]) { d[q] = e; by[q] = b; } }
        }
        for (int a = 0; a < m; a++) for (int b = 0; b < a; b++) { double e = gap(l.get(a), l.get(b)); if (by[a] != b && by[b] != a && r.chance(e < 6 ? .5 : e < 14 ? .12 : 0)) dig(k, l.get(a), l.get(b)); }
    }

    private static double gap(Room a, Room b) { return Math.hypot(a.x - b.x, a.z - b.z) - (a.rx + a.rz + b.rx + b.rz) / 2; }

    private static final int H = S / 2;

    /** Túnel entre dos salas por la rejilla de dos en dos, dando los rodeos que pida el ruido y sin tocar pozos ni escaleras. */
    private void dig(int k, Room a, Room b) {
        double[] cost = new double[H * H]; int[] from = new int[H * H];
        Arrays.fill(cost, 1e9);
        int s = a.z / 2 * H + a.x / 2, e = b.z / 2 * H + b.x / 2;
        PriorityQueue<double[]> q = new PriorityQueue<>((x, y) -> Double.compare(x[0], y[0]));
        cost[s] = 0; from[s] = -1; q.add(new double[]{0, s});
        while (!q.isEmpty()) {
            double[] c = q.poll(); int o = (int) c[1];
            if (o == e) break;
            int ox = o % H, oz = o / H;
            if (c[0] > cost[o] + Math.hypot(ox - e % H, oz - e / H) * .6 + 1e-6) continue;
            for (int m = 0; m < 9; m++) {
                int dx = m % 3 - 1, dz = m / 3 - 1, x = ox + dx, z = oz + dz;
                if (m == 4 || x < 3 || z < 3 || x >= H - 3 || z >= H - 3 || block[k][i(x * 2, z * 2)] && at[k][i(x * 2, z * 2)] == 0) continue;
                double t = cost[o] + Math.hypot(dx, dz) * (at[k][i(x * 2, z * 2)] != 0 ? .7 : .8 + 1.6 * Noise.n2(seed + k, x / 3., z / 3.));
                int p = z * H + x;
                if (t < cost[p] - 1e-9) { cost[p] = t; from[p] = o; q.add(new double[]{t + Math.hypot(x - e % H, z - e / H) * .6, p}); }
            }
        }
        if (cost[e] > 1e8) { LOST.incrementAndGet(); return; }
        for (int o = e; from[o] >= 0; o = from[o]) {
            int x0 = o % H * 2, z0 = o / H * 2, x1 = from[o] % H * 2, z1 = from[o] / H * 2;
            for (int t = 0; t < 2; t++) {
                double x = x0 + (x1 - x0) * t / 2., z = z0 + (z1 - z0) * t / 2., w = 1.25 + Noise.n2(seed ^ 0x55, x / 5., z / 5.) * .7;
                for (int u = -2; u <= 2; u++) for (int j = -2; j <= 2; j++) { double h = Math.hypot(u, j); if (h <= w && !(block[k][i((int) x + u, (int) z + j)] && h > 1)) step(k, (int) x + u, (int) z + j, h < 1 ? 4 : 3); }
            }
        }
    }

    /* ---------- piedra ---------- */

    private void stone() {
        int roof = f[0] + 9;
        var plain = B.s("smooth_sandstone");
        for (int y = 0; y <= g; y++) for (int z = 0; z < S; z++) for (int x = 0; x < S; x++) {
            if (air(x, y, z)) { v.set(x, y, z, B.AIR); continue; }
            if (y > roof && (Math.abs(x - C) > RING + 1 || Math.abs(z - C) > RING + 1) || y == g && Math.max(Math.abs(x - C), Math.abs(z - C)) > 8) continue;
            int e = Math.min(Math.min(x, S - 1 - x), Math.min(z, S - 1 - z));
            if (e < 4 && y <= roof && e < 4.5 * Noise.n2(seed ^ 0x77, (x + z) / 6., y / 5.)) continue; // borde irregular: desde una cueva no se ve un muro liso
            boolean floor = air(x, y + 1, z);
            if (!floor && !air(x, y - 1, z) && !air(x - 1, y, z) && !air(x + 1, y, z) && !air(x, y, z - 1) && !air(x, y, z + 1)) { v.set(x, y, z, plain); continue; }
            double q = y * .21 + Noise.fbm(seed ^ 0x99, x * .03, z * .03) * 3, band = q - Math.floor(q);
            v.set(x, y, z, (floor ? Noise.n2(seed ^ 0x9b, x / 5., z / 5.) > .52 ? DIRT : FLOOR : band < .42 ? DARK : SKIN).at(seed, x, y, z));
        }
    }

    private void stairs() {
        for (Way w : ways) {
            int y = f[w.k], down = y - f[w.k + 1];
            for (int t = 0; t < down; t++) for (int o = 0; o <= 1; o++) v.set(w.x(FLAT + t, o), y - t, w.z(FLAT + t, o), B.f("sandstone_stairs", w.d.getOpposite()));
            // la rueda, apoyada en su ranura y ya apartada del paso
            for (int o = 2; o <= 6; o++) for (int h = 1; h <= 5; h++) {
                boolean disc = Math.abs(o - 4) + Math.abs(h - 3) < 4;
                v.set(w.x(DOOR, o), y + h, w.z(DOOR, o), !disc ? B.s("sandstone") : o == 4 && h == 3 ? B.s("chiseled_stone_bricks") : B.mix("andesite*3,polished_andesite*2,stone").at(seed, o, h, w.x));
            }
            for (int h = 1; h <= 3; h++) v.set(w.x(DOOR, -1), y + h, w.z(DOOR, -1), "cut_sandstone");
            for (int o = -1; o <= 1; o++) v.set(w.x(DOOR, o), y + 4, w.z(DOOR, o), "chiseled_sandstone");
            candle(w.x(1, 6), y + 1, w.z(1, 6), 3);
        }
        int y = g;
        for (int side = 0; y > f[0]; side++, y -= 9) for (int t = 0; t < 9; t++) for (int b = 0; b < 2; b++) {
            int[] p = ring(side, t - 4, b);
            v.set(p[0], y - t, p[1], B.f("sandstone_stairs", switch (side & 3) { case 0 -> O; case 1 -> N; case 2 -> E; default -> SO; }));
        }
        for (int[] s : shafts) { // agua en el fondo
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int q = 2; q <= 3; q++) v.set(s[0] + a, q, s[1] + b, "water");
            if (s[0] != C) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (r.chance(.8)) v.set(s[0] + a, f[0] + 5, s[1] + b, B.mix("cobblestone,sandstone*2").get(r)); // cegado antes de llegar a la calle
        }
    }

    /* ---------- lo que hay dentro ---------- */

    private void candle(int x, int y, int z, int n) { if (v.empty(x, y, z) && v.solid(x, y - 1, z)) v.set(x, y, z, "candle[candles=" + n + ",lit=true]"); }

    private boolean free(int x, int y, int z) { return in(x, z) && v.get(x, y, z) == B.AIR && v.solid(x, y - 1, z); }

    private boolean rock(int x, int y, int z) { return v.solid(x, y, z); }

    /** Sala con sus celdas junto a la pared, barajadas y fuera de los pasos, y las del centro. */
    private final class Inside {
        final Room o;
        final int y;
        final ArrayDeque<int[]> wall = new ArrayDeque<>();
        final List<int[]> mid = new ArrayList<>();

        Inside(Room o) {
            this.o = o; y = f[o.k] + o.up + 1;
            List<int[]> l = new ArrayList<>();
            int e = o.reach();
            for (int x = o.x - e; x <= o.x + e; x++) for (int z = o.z - e; z <= o.z + e; z++) {
                if (at[o.k][i(x, z)] != o.id || !free(x, y, z)) continue;
                Direction d = side(x, z);
                if (d != null) { if (!lane[o.k][i(x, z)]) l.add(new int[]{x, z, d.get2DDataValue()}); } else mid.add(new int[]{x, z});
            }
            while (!l.isEmpty()) wall.add(l.remove(r.i(l.size())));
        }

        /** Hacia la pared que toca, o null. */
        Direction side(int x, int z) { for (Direction d : Direction.Plane.HORIZONTAL) if (rock(x + d.getStepX(), y, z + d.getStepZ()) && rock(x + d.getStepX(), y + 1, z + d.getStepZ())) return d; return null; }

        /** Una celda libre junto a la pared: {x, z, hacia la pared}. */
        int[] next() { while (!wall.isEmpty()) { int[] c = wall.poll(); if (free(c[0], y, c[1])) return c; } return null; }

        void each(int n, String s) { for (int k = 0; k < n; k++) { int[] c = next(); if (c == null) return; v.set(c[0], y, c[1], B.f(s, Direction.from2DDataValue(c[2]).getOpposite())); } }

        void loot(String t) { int[] c = next(); if (c != null) put.loot(c[0], y, c[1], t); }

        void mob() { int[] c = next(); if (c != null) put.spawner(c[0], y, c[1], r.chance(.2) ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS); }

        /** Hornacina en la pared: vacía o con velas. */
        void niche(int n, String... what) {
            for (int[] c : wall) {
                if (n <= 0) return;
                Direction d = Direction.from2DDataValue(c[2]);
                int x = c[0] + d.getStepX(), z = c[1] + d.getStepZ(), a = d.getStepZ(), b = d.getStepX();
                if (!in(x + d.getStepX(), z + d.getStepZ()) || !rock(x, y, z) || !rock(x, y + 1, z) || !rock(x + d.getStepX(), y + 1, z + d.getStepZ()) || !rock(x + a, y + 1, z + b) || !rock(x - a, y + 1, z - b)) continue;
                v.set(x, y + 1, z, r.pick(what)); n--;
            }
        }
    }

    private void furnish() {
        for (Room o : rooms) {
            Inside q = new Inside(o);
            if (o.rx >= 6 && o.kind != Kind.SCHOOL && o.kind != Kind.CHAPEL) pillars(o, q);
            q.niche(2 + r.i(3), "candle[candles=3,lit=true]", "candle[candles=4,lit=true]", "candle[candles=2,lit=true]", "air");
            int[] c;
            switch (o.kind) {
                case HOME -> { home(q); q.each(1 + r.i(2), "decorated_pot"); if (r.chance(.15)) q.loot("derinkuyu"); }
                case KITCHEN -> { soot(o, q); q.each(1, "cauldron"); q.each(1 + r.i(2), "decorated_pot"); q.each(1, r.pick("furnace", "smoker")); if (r.chance(.2)) q.loot(r.pick("derinkuyu", "kitchen")); }
                case STABLE -> { mangers(q); for (int[] m : q.mid) if (r.chance(.16) && free(m[0], q.y, m[1])) v.set(m[0], q.y - 1, m[1], "hay_block"); if (r.chance(.1)) q.loot("derinkuyu"); }
                case CELLAR -> { press(o, q); q.each(4 + r.i(4), "decorated_pot"); if (r.chance(.2)) q.loot("derinkuyu"); }
                case STORE -> { q.each(2 + r.i(3), "decorated_pot"); q.each(1 + r.i(3), "hay_block"); q.each(1, r.pick("pumpkin", "composter")); if (r.chance(.5)) q.loot("derinkuyu"); }
                case HALL -> table(o, q);
                case TOMB -> tomb(o, q);
                case VENT -> { if (r.chance(.4)) q.each(1, "decorated_pot"); }
                case ENTRY -> { q.each(2, "decorated_pot"); q.loot("derinkuyu"); }
                case SCHOOL -> school(o, q);
                case CHAPEL -> chapel(o, q);
            }
            if (o.kind != Kind.ENTRY && o.kind != Kind.VENT && r.chance(o.kind == Kind.TOMB ? .5 : .09)) q.mob();
            if (r.chance(.6) && (c = q.next()) != null) v.set(c[0], q.y, c[1], "candle[candles=" + r.i(2, 4) + ",lit=true]");
            if (r.chance(.25) && (c = q.next()) != null) v.set(c[0], q.y + 1, c[1], "cobweb");
        }
        // velas también en los pasos, en una hornacina
        for (int k = 0; k < n; k++) for (int x = 4; x < S - 4; x++) for (int z = 4; z < S - 4; z++) {
            if (!lane[k][i(x, z)] || at[k][i(x, z)] != 0 || Rand.at(seed ^ 0x21, x, k, z) > .07) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int a = x + d.getStepX(), b = z + d.getStepZ(), y = f[k] + 2;
                if (v.get(x, y, z) == B.AIR && rock(a, y, b) && rock(a, y - 1, b) && rock(a, y + 1, b) && rock(a + d.getStepX(), y, b + d.getStepZ()) && rock(a + d.getStepZ(), y, b + d.getStepX()) && rock(a - d.getStepZ(), y, b - d.getStepX())) { v.set(a, y, b, "candle[candles=" + (2 + (x + z & 1)) + ",lit=true]"); break; }
            }
        }
    }

    /** Pilares dejados sin tallar, más anchos arriba: entre ellos quedan los arcos. */
    private void pillars(Room o, Inside q) {
        int m = o.rx > 7.5 ? 3 : 2; double t0 = r.d(0, 6.3);
        for (int c = 0; c < m; c++) {
            double t = t0 + c * 6.283 / m; int x = o.x + (int) Math.round(Math.cos(t) * o.rx * .48), z = o.z + (int) Math.round(Math.sin(t) * o.rz * .48);
            boolean bad = false; for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) bad |= lane[o.k][i(x + a, z + b)] || !free(x + a, q.y, z + b);
            if (bad) continue;
            int h = 0; while (h < 8 && v.get(x, q.y + h, z) == B.AIR) h++;
            for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) for (int y = 0; y < h; y++) {
                double e = Math.hypot(a, b), w = 1.05 + (y >= h - 2 ? (y - h + 3) * .55 : 0);
                if (e <= w && v.get(x + a, q.y + y, z + b) == B.AIR && !lane[o.k][i(x + a, z + b)]) v.set(x + a, q.y + y, z + b, (y == 0 || y >= h - 2 ? DARK : SKIN).at(seed, x + a, y, z + b));
            }
            candle(x + (x < o.x ? 1 : -1), q.y, z + (z < o.z ? 1 : -1), 4); // luz al pie
        }
    }

    /** Alcoba con el lecho tallado y su manta. */
    private void home(Inside q) {
        String color = r.pick("red", "brown", "orange", "white", "yellow", "green");
        for (int k = 0, m = 1 + r.i(2); k < m; k++) {
            int[] c = q.next(); if (c == null) return;
            Direction d = Direction.from2DDataValue(c[2]).getClockWise();
            for (int t = 0; t < 2; t++) { int x = c[0] + d.getStepX() * t, z = c[1] + d.getStepZ() * t; if (free(x, q.y, z) && !lane[q.o.k][i(x, z)]) { v.set(x, q.y, z, t == 0 ? "cut_sandstone" : "smooth_sandstone"); v.set(x, q.y + 1, z, color + "_carpet"); } }
        }
        int x = q.o.x, z = q.o.z;
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (free(x + a, q.y, z + b) && r.chance(.8)) v.set(x + a, q.y, z + b, color + "_carpet");
    }

    /** Techo negro de hollín y hogar en el suelo. */
    private void soot(Room o, Inside q) {
        int e = o.reach();
        for (int x = o.x - e; x <= o.x + e; x++) for (int z = o.z - e; z <= o.z + e; z++) {
            double d = Math.hypot(x - o.x, z - o.z);
            if (at[o.k][i(x, z)] != o.id || d > 5 * (.6 + .6 * Noise.n2(o.seed, x / 2., z / 2.))) continue;
            int y = q.y; while (y < q.y + 9 && !rock(x, y, z)) y++;
            if (rock(x, y, z)) v.set(x, y, z, SOOT.at(seed, x, y, z));
        }
        int[] c = lane[o.k][i(o.x, o.z)] ? q.next() : new int[]{o.x, o.z};
        if (c == null || !free(c[0], q.y, c[1])) return;
        v.set(c[0], q.y, c[1], "campfire[lit=" + r.chance(.3) + "]");
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (rock(c[0] + a, q.y - 1, c[1] + b)) v.set(c[0] + a, q.y - 1, c[1] + b, SOOT.at(seed, a, b, c[0]));
    }

    /** Pesebres tallados en la pared, a la altura del morro. */
    private void mangers(Inside q) {
        int n = 6;
        for (int[] c : q.wall) {
            Direction d = Direction.from2DDataValue(c[2]); int x = c[0] + d.getStepX(), z = c[1] + d.getStepZ();
            if (!rock(x, q.y, z) || !rock(x, q.y + 1, z) || !rock(x + d.getStepX(), q.y + 1, z + d.getStepZ()) || n-- <= 0) continue;
            v.set(x, q.y + 1, z, B.AIR); v.set(x, q.y, z, r.chance(.6) ? "hay_block" : "composter[level=" + r.i(0, 5) + "]");
        }
        q.each(1, "cauldron"); q.each(1 + r.i(2), "hay_block");
    }

    /** Lagar: una pila alta donde se pisa la uva y otra baja que recoge el mosto. */
    private void press(Room o, Inside q) {
        for (int c = 0; c < 30; c++) {
            int[] m = q.next(); if (m == null) return;
            Direction d = Direction.from2DDataValue(m[2]).getOpposite(), e = d.getClockWise(); boolean ok = true;
            for (int a = 0; a < 2; a++) for (int b = 0; b < 4; b++) { int x = m[0] + d.getStepX() * a + e.getStepX() * b, z = m[1] + d.getStepZ() * a + e.getStepZ() * b; ok &= free(x, q.y, z) && !lane[o.k][i(x, z)]; }
            if (!ok) continue;
            for (int a = 0; a < 2; a++) for (int b = 0; b < 4; b++) {
                int x = m[0] + d.getStepX() * a + e.getStepX() * b, z = m[1] + d.getStepZ() * a + e.getStepZ() * b;
                if (b < 3) { v.set(x, q.y, z, b == 1 && a == 0 ? "red_terracotta" : "cut_sandstone"); if (b != 1) v.set(x, q.y + 1, z, "sandstone_slab"); } else if (a == 0) v.set(x, q.y, z, "water_cauldron[level=" + r.i(1, 3) + "]");
            }
            return;
        }
    }

    /** Refectorio: mesa y bancos de una pieza con el suelo. */
    private void table(Room o, Inside q) {
        boolean ax = o.rx > o.rz;
        for (int t = -4; t <= 4; t++) for (int s = -2; s <= 2; s += 2) {
            int x = o.x + (ax ? t : s), z = o.z + (ax ? s : t);
            if (!free(x, q.y, z) || lane[o.k][i(x, z)]) continue;
            v.set(x, q.y, z, s == 0 ? "cut_sandstone" : "smooth_sandstone_slab");
            if (s == 0 && r.chance(.3)) v.set(x, q.y + 1, z, r.pick("candle[candles=3,lit=true]", "flower_pot", "candle[candles=1]"));
        }
        q.each(3, "decorated_pot"); if (r.chance(.6)) q.loot(r.pick("derinkuyu", "derinkuyu", "food"));
    }

    /** Cementerio: losas en el suelo y nichos con huesos en las paredes. */
    private void tomb(Room o, Inside q) {
        for (int x = o.x - 7; x <= o.x + 7; x += 3) for (int z = o.z - 6; z <= o.z + 6; z += 4) {
            boolean ok = true; for (int t = 0; t < 3; t++) ok &= in(x, z + t) && at[o.k][i(x, z + t)] == o.id && free(x, q.y, z + t) && !lane[o.k][i(x, z + t)];
            if (!ok) continue;
            boolean bare = r.chance(.3); // removida
            for (int t = 0; t < 3; t++) if (bare) v.set(x, q.y - 1, z + t, t == 1 ? "bone_block[axis=z]" : "coarse_dirt"); else v.set(x, q.y, z + t, "smooth_sandstone_slab");
            if (!bare) v.set(x, q.y, z, "chiseled_sandstone");
        }
        for (int[] c : q.wall) {
            Direction d = Direction.from2DDataValue(c[2]); int x = c[0] + d.getStepX(), z = c[1] + d.getStepZ();
            for (int h = 0; h < 2; h++) if (r.chance(.4) && rock(x, q.y + h, z) && rock(x + d.getStepX(), q.y + h, z + d.getStepZ()) && rock(x, q.y + h - 1, z)) v.set(x, q.y + h, z, r.pick("skeleton_skull[rotation=" + (d == N ? 8 : d == E ? 12 : d == O ? 4 : 0) + "]", "bone_block", "candle[candles=2,lit=true]"));
        }
        if (r.chance(.6)) q.loot("derinkuyu");
    }

    /** Escuela: bancos largos a los lados, la mesa del maestro al fondo y arcos que ciñen la bóveda. */
    private void school(Room o, Inside q) {
        for (int b = -10; b <= 10; b += 5) for (int a = -4; a <= 4; a++) {
            int x = o.x + (o.turn ? b : a), z = o.z + (o.turn ? a : b), y = q.y; while (y < q.y + 9 && !rock(x, y, z)) y++;
            v.set(x, y, z, "cut_sandstone"); if (Math.abs(a) == 4) for (int h = q.y; h < y; h++) if (!lane[o.k][i(x, z)] && Math.abs(b) == 5) v.set(x, h, z, "cut_sandstone");
        }
        for (int b = -6; b <= 8; b++) for (int a = -2; a <= 2; a += 2) {
            int x = o.x + (o.turn ? b : a), z = o.z + (o.turn ? a : b);
            if (!free(x, q.y, z) || lane[o.k][i(x, z)] || b == 1) continue;
            v.set(x, q.y, z, a == 0 ? "cut_sandstone" : "sandstone_slab"); if (a == 0 && r.chance(.25)) v.set(x, q.y + 1, z, r.pick("candle[candles=3,lit=true]", "flower_pot"));
        }
        int x = o.x + (o.turn ? -8 : 0), z = o.z + (o.turn ? 0 : -8);
        if (free(x, q.y, z)) v.set(x, q.y, z, B.f("lectern", o.turn ? E : SO));
        q.each(4, "chiseled_bookshelf[slot_0_occupied=true,slot_2_occupied=true,slot_4_occupied=true]"); q.loot("library"); q.loot("derinkuyu"); q.mob();
    }

    private static int[] turn(Room o, int a, int b) { return new int[]{o.x + (o.turn ? b : a), o.z + (o.turn ? a : b)}; }

    /** Iglesia en cruz: altar en el ábside, cruz en la pared, bancos de piedra y velas. */
    private void chapel(Room o, Inside q) {
        for (int a = -1; a <= 1; a++) { int[] m = turn(o, a, -10); v.set(m[0], q.y, m[1], "chiseled_sandstone"); v.set(m[0], q.y + 1, m[1], a == 0 ? "candle[candles=3,lit=true]" : "candle[candles=4,lit=true]"); }
        int back = -11; while (back > -16 && !rock(turn(o, 0, back)[0], q.y + 2, turn(o, 0, back)[1])) back--;
        for (int h = 1; h <= 5; h++) { int[] m = turn(o, 0, back); v.set(m[0], q.y + h, m[1], "dark_oak_planks"); }
        for (int a = -1; a <= 1; a++) { int[] m = turn(o, a, back); v.set(m[0], q.y + 4, m[1], "dark_oak_planks"); }
        for (int b = 2; b <= 8; b += 2) for (int a = -2; a <= 2; a++) { int[] m = turn(o, a, b); if (a != 0 && free(m[0], q.y, m[1])) v.set(m[0], q.y, m[1], B.f("sandstone_stairs", o.turn ? E : SO)); }
        for (int a = -3; a <= 3; a += 6) for (int b : new int[]{1, -7}) { int[] m = turn(o, a, b); for (int h = 0; h < 6; h++) if (!rock(m[0], q.y + h, m[1])) v.set(m[0], q.y + h, m[1], h == 0 || h == 4 ? "chiseled_sandstone" : "cut_sandstone"); }
        q.each(3, "candle[candles=4,lit=true]"); q.loot("church"); q.loot("derinkuyu"); q.loot("derinkuyu"); q.mob();
    }

    /* ---------- en la calle ---------- */

    /** Plaza con el brocal del pozo, la casa de la bajada y otras dos. */
    private void town() {
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) {
            var s = v.get(C + x, g, C + z);
            if (s != B.AIR && (s == null || !(s.getBlock() instanceof net.minecraft.world.level.block.StairBlock))) v.set(C + x, g, C + z, (Noise.n2(seed ^ 0x9d, x / 4., z / 4.) > .5 ? B.mix("coarse_dirt*4,packed_mud") : B.mix("sandstone*3,smooth_sandstone*2")).at(seed, x, 0, z));
        }
        // brocal, con reja: por ahí se cae hasta el agua del fondo
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
            boolean rim = Math.max(Math.abs(a), Math.abs(b)) == 2;
            if (rim) { v.set(C + a, g + 1, C + b, WALL.at(seed, a, 1, b)); if (Math.abs(a) == 2 && b == 0) for (int h = 2; h <= 4; h++) v.set(C + a, g + h, C + b, "oak_fence"); }
            else v.set(C + a, g + 1, C + b, a == 0 && b == 0 ? "chain" : "iron_bars");
            if (b == 0) v.set(C + a, g + 5, C, "stripped_oak_log[axis=x]");
        }
        for (int h = -1; h <= 4; h++) v.set(C, g + h, C, h < 0 ? "cauldron" : "chain");
        house(-9, -9, 0, -3, 4, SO, -4, true); // cubre el arranque de la bajada
        house(3, -10, 9, -5, 3, SO, 6, false);
        house(-10, 4, -5, 10, 3, E, 7, false);
        for (int[] m : new int[][]{{4, 8}, {8, 5}, {7, -2}, {-3, 4}, {1, 8}}) if (r.chance(.7) && v.empty(C + m[0], g + 1, C + m[1])) v.set(C + m[0], g + 1, C + m[1], r.pick("decorated_pot", "decorated_pot", "hay_block", "composter"));
        put.loot(C + 8, g + 1, C - 7, "derinkuyu"); put.loot(C - 9, g + 1, C + 9, "derinkuyu");
    }

    /** Casa de piedra de una planta, encalada; at = dónde cae la puerta en su lado. */
    private void house(int x0, int z0, int x1, int z1, int h, Direction door, int at, boolean tiles) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            boolean w = x == x0 || x == x1 || z == z0 || z == z1, corner = (x == x0 || x == x1) && (z == z0 || z == z1);
            int X = C + x, Z = C + z;
            for (int y = w ? -2 : 1; y <= h; y++) if (y > 0 || !air(X, g + y, Z)) v.set(X, g + y, Z, !w ? B.AIR : corner ? B.s("cut_sandstone") : WALL.at(seed, x, y, z));
            if (tiles) { // a dos aguas, a lo largo de x
                int t = g + h + 1 + Math.min(z - z0, z1 - z); boolean mid = z - z0 == z1 - z;
                if (x == x0 || x == x1) for (int y = g + h + 1; y < t; y++) v.set(X, y, Z, WALL.at(seed, x, y, z));
                v.set(X, t, Z, mid ? B.s("brick_slab") : B.f("brick_stairs", z - z0 < z1 - z ? SO : N));
            } else { v.set(X, g + h + 1, Z, w ? B.s("cut_sandstone") : WALL.at(seed, x, 9, z)); if (w && (corner || (x + z & 1) == 0)) v.set(X, g + h + 2, Z, "sandstone_slab"); }
        }
        int dx = door.getAxis() == Direction.Axis.X ? door == E ? x1 : x0 : at, dz = door.getAxis() == Direction.Axis.Z ? door == SO ? z1 : z0 : at;
        v.set(C + dx, g, C + dz, "cut_sandstone"); v.set(C + dx, g + 1, C + dz, B.AIR); v.set(C + dx, g + 2, C + dz, B.AIR); v.set(C + dx, g + 3, C + dz, "chiseled_sandstone");
        int wx = (x0 + x1) / 2, wz = (z0 + z1) / 2;
        for (int[] q : new int[][]{{wx, z0}, {wx + 1, z1}, {x0, wz}, {x1, wz}}) if (v.solid(C + q[0], g + 2, C + q[1]) && (q[0] != dx || q[1] != dz)) v.set(C + q[0], g + 2, C + q[1], "iron_bars");
        candle(C + x1 - 1, g + 1, C + z1 - 1, 3);
    }
}
