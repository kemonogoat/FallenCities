package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.Struct;
import com.fallencities.build.Theme;
import com.fallencities.util.Memo;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Minas gigantes, en lugar de las de Minecraft: una por celda como mucho, con la boca dinamitada en una ladera y la red
 * metida bajo el monte en tres niveles. Van las últimas: solo preguntan por lo que tiene preferencia y nadie pregunta
 * por ellas, salvo para no plantar estructuras ajenas en la boca.
 *
 * El plano usa (u, v): v entra en el monte desde la boca y u va de lado.
 */
public final class Mineshafts {
    /** Distancia de la boca al centro de la red. */
    private static final int MID = 100;
    /** Hasta dónde llega lo dibujado desde ese centro. */
    public static final int REACH = 190;
    private static final int GRID = 32;

    public enum Zone { PIT_HEAD, JUNCTION, EXTRACT, STORE, CANTEEN, BARRACKS, MACHINES, COLLAPSE, FLOODED, SHAFT }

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

    private final WorldPlan w;
    private final Memo<Mine> spots = new Memo<>(k -> spot(Memo.a(k), Memo.b(k))), all = new Memo<>(k -> { Mine m = this.spots.get(k); return m != null && clear(m) ? m : null; });

    Mineshafts(WorldPlan w) { this.w = w; }

    public final class Mine {
        /** Centro de la boca, g = su suelo, f = hacia dentro del monte, deep = suelo del primer nivel. */
        public final int x, z, g, deep;
        public final Direction f;
        public final long seed;
        public final Theme theme;
        /** Segunda salida, por una gruta. */
        private final int[] exit;
        private Layout layout;

        Mine(int x, int z, int g, int deep, Direction f, int[] exit, long seed, Theme theme) {
            this.x = x; this.z = z; this.g = g; this.deep = deep; this.f = f; this.exit = exit; this.seed = seed; this.theme = theme;
        }

        public int wx(int u, int v) { return x + f.getClockWise().getStepX() * u + f.getStepX() * v; }

        public int wz(int u, int v) { return z + f.getClockWise().getStepZ() * u + f.getStepZ() * v; }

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

        /** Dónde aparece quien viaja hasta aquí. */
        public BlockPos arrival() { return new BlockPos(wx(0, -10), Math.max(w.t.near(wx(0, -10), wz(0, -10)), g) + 2, wz(0, -10)); }
    }

    /** Todo lo que hay bajo tierra, ya en coordenadas del mundo. Sale solo de la semilla: no mira el terreno. */
    public static final class Layout {
        public final List<Room> rooms = new ArrayList<>();
        public final List<Gallery> galleries = new ArrayList<>();
        public final List<Shaft> shafts = new ArrayList<>();
        public final List<Step> cave = new ArrayList<>();
        /** Raíles por BlockPos.asLong y su forma. */
        public final Map<Long, String> rails = new LinkedHashMap<>();
        public final List<Cart> carts = new ArrayList<>();
        public int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;

        private static final int COLS = 5, ROWS = 4;

        Layout(Mine m) {
            Rand r = new Rand(Rand.hash(m.seed, 7, 1));
            // de cada nivel, qué cruces existen y cómo se unen
            int[][] span = {{0, 4, 0, 3}, {1, 3, 0, 3}, {1, 3, 1, 3}};
            int[][] links = new int[3][COLS * ROWS]; // bit 0: hacia u+1; bit 1: hacia v+1
            for (int k = 0; k < 3; k++) tree(links[k], span[k], k == 0 ? idx(2, 0) : idx(span[k][0] + r.i(3), span[k][2] + r.i(span[k][3] - span[k][2] + 1)), r.fork(k), k == 0 ? .35 : .25);
            // pozos: cada nivel con el siguiente
            int s1 = idx(1 + r.i(3), 1 + r.i(3)), s2 = idx(1 + r.i(3), 1 + r.i(3)), s3 = idx(1 + r.i(3), 1 + r.i(3));
            while (s2 == s1) s2 = idx(1 + r.i(3), 1 + r.i(3));
            while (s3 == s1 || s3 == s2) s3 = idx(1 + r.i(3), 1 + r.i(3));
            int[] deck = {m.deep, m.deep - 16, m.deep - 32};
            Zone[][] zones = new Zone[3][COLS * ROWS];
            zones[0][idx(2, 0)] = Zone.PIT_HEAD;
            zones[0][s1] = zones[1][s1] = Zone.SHAFT;
            zones[1][s2] = zones[2][s2] = Zone.SHAFT;
            zones[0][s3] = zones[1][s3] = Zone.SHAFT;
            deal(zones[0], span[0], r, Zone.EXTRACT, Zone.EXTRACT, Zone.EXTRACT, Zone.STORE, Zone.CANTEEN, Zone.BARRACKS, Zone.MACHINES, Zone.COLLAPSE, Zone.COLLAPSE, Zone.STORE);
            deal(zones[1], span[1], r, Zone.EXTRACT, Zone.EXTRACT, Zone.MACHINES, Zone.COLLAPSE, Zone.STORE);
            deal(zones[2], span[2], r, Zone.FLOODED, Zone.FLOODED, Zone.EXTRACT, Zone.EXTRACT, Zone.COLLAPSE);
            for (int k = 0; k < 3; k++) for (int i = span[k][0]; i <= span[k][1]; i++) for (int j = span[k][2]; j <= span[k][3]; j++) {
                int n = idx(i, j), open = 0;
                if (zones[k][n] == null) zones[k][n] = Zone.JUNCTION;
                int x = m.wx((i - 2) * GRID, m.start() + j * GRID), z = m.wz((i - 2) * GRID, m.start() + j * GRID), y = deck[k];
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
                if ((links[k][n] & 1) != 0) galleries.add(new Gallery(x, z, m.wx((i - 1) * GRID, m.start() + j * GRID), m.wz((i - 1) * GRID, m.start() + j * GRID), y, 3, 6, false, r.next()));
                if ((links[k][n] & 2) != 0) galleries.add(new Gallery(x, z, m.wx((i - 2) * GRID, m.start() + (j + 1) * GRID), m.wz((i - 2) * GRID, m.start() + (j + 1) * GRID), y, 3, 6, false, r.next()));
                // ramales ciegos hacia fuera de la cuadrícula, donde se sigue picando
                for (int[] d : new int[][]{{-1, 0, i == span[k][0] ? 1 : 0}, {1, 0, i == span[k][1] ? 1 : 0}, {0, 1, j == span[k][3] ? 1 : 0}}) {
                    if (d[2] == 0 || q == Zone.SHAFT || !r.chance(.55)) continue;
                    int len = r.i(14, 24), sx = m.f.getClockWise().getStepX() * d[0] + m.f.getStepX() * d[1], sz = m.f.getClockWise().getStepZ() * d[0] + m.f.getStepZ() * d[1];
                    galleries.add(new Gallery(x, z, x + sx * len, z + sz * len, y, 2, 4, true, r.next()));
                }
            }
            for (int[] q : new int[][]{{s1, 0, 1}, {s2, 1, 2}, {s3, 0, 1}}) shafts.add(new Shaft(m.wx((q[0] % COLS - 2) * GRID, m.start() + q[0] / COLS * GRID), m.wz((q[0] % COLS - 2) * GRID, m.start() + q[0] / COLS * GRID), deck[q[2]], deck[q[1]]));
            if (m.exit != null) cave(m);
            rails(m, r.fork(31));
            for (Room o : rooms) grow(o.box(), 4);
            for (Gallery o : galleries) grow(o.box(), 2);
            for (Shaft o : shafts) grow(o.box(), 2);
            for (Step o : cave) grow(new Box(o.x, o.y, o.z, o.x, o.y, o.z), 8);
            if (!cave.isEmpty()) { Step o = cave.get(cave.size() - 1); grow(new Box(o.x, o.y, o.z, o.x, o.y, o.z), 40); }
            grow(new Box(m.wx(-12, -30), 0, m.wz(-12, -30), m.wx(-12, -30), 0, m.wz(-12, -30)), 2);
            grow(new Box(m.wx(12, m.start()), 0, m.wz(12, m.start()), m.wx(12, m.start()), 0, m.wz(12, m.start())), 2);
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
            int ax = m.wx(m.exit[0] < 0 ? -2 * GRID : 2 * GRID, m.start()), az = m.wz(m.exit[0] < 0 ? -2 * GRID : 2 * GRID, m.start());
            // tres bloques hundida, para que la boca se abra en la ladera
            int bx = m.wx(m.exit[0], m.exit[1]), bz = m.wz(m.exit[0], m.exit[1]), top = m.exit[2] - 3;
            double len = Math.hypot(bx - ax, bz - az), px = -(bz - az) / len, pz = (bx - ax) / len;
            int n = (int) len + 6;
            for (int k = 0; k <= n; k++) {
                double t = k / len, bend = Math.sin(Math.min(1, t) * Math.PI) * Math.sin(t * 7 + (m.seed & 7)) * 5;
                cave.add(new Step((int) Math.round(ax + (bx - ax) * t + px * bend), (int) Math.round(m.deep + (top - m.deep) * Math.min(1, Math.max(0, (t - .08) / .9))), (int) Math.round(az + (bz - az) * t + pz * bend)));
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
            for (Shaft s : shafts) for (int x = -Shaft.HALF + 1; x < Shaft.HALF; x++) for (int z = -Shaft.HALF + 1; z < Shaft.HALF; z++) for (int y : new int[]{s.bottom, s.bottom + 16, s.top}) sides.remove(BlockPos.asLong(s.x + x, y + 1, s.z + z));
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
                for (int k = 0; k < n && carts.size() < max; k++) {
                    int x = BlockPos.getX(q[0]) + (q[1] == 1 ? k * 2 : 0), y = BlockPos.getY(q[0]), z = BlockPos.getZ(q[0]) + (q[1] == 1 ? 0 : k * 2);
                    if (!rails.containsKey(BlockPos.asLong(x, y, z)) || !used.add(BlockPos.asLong(x, y, z))) break;
                    carts.add(new Cart(x, y, z, load));
                }
            }
        }
    }

    private Mine spot(int gx, int gz) {
        Rand r = new Rand(Rand.hash(w.seed ^ 0x6A11, gx, gz));
        if (!Struct.MINESHAFT.on() || !r.chance(FCConfig.GALLERY_CHANCE.get())) return null;
        int s = FCConfig.GALLERY_SPACING.get(), edge = Math.min(s / 3, REACH + 10);
        Terrain t = w.t;
        record Try(int x, int z, int g, int deep, Direction f, double v) {}
        List<Try> good = new ArrayList<>();
        for (int c = 0; c < 220 && good.size() < 8; c++) {
            int x = gx * s + r.i(edge, s - edge), z = gz * s + r.i(edge, s - edge), h = t.near(x, z);
            if (h < t.sea + 6 || h > 220) continue;
            Direction f = null;
            double rise = 11;
            for (Direction d : Direction.Plane.HORIZONTAL) { double q = t.at(x + d.getStepX() * 40, z + d.getStepZ() * 40) - h; if (q > rise) { rise = q; f = d; } }
            if (f == null) continue;
            // el suelo de la boca queda hundido en la ladera: así el pórtico asoma de un corte en la roca y no suelto
            int top = (int) Math.round(t.at(x, z)), g = top - 6;
            int fx = f.getStepX(), fz = f.getStepZ(), sx = f.getClockWise().getStepX(), sz = f.getClockWise().getStepZ();
            // detrás sigue subiendo y delante baja hasta más o menos la altura del suelo de la boca
            double front = t.at(x - fx * 20, z - fz * 20) - top;
            if (t.at(x + fx * 14, z + fz * 14) - top < 4 || front < -14 || front > -2 || t.at(x - fx * 8, z - fz * 8) - top > 0) continue;
            // la red queda bajo lo más hondo que tenga encima
            int low = Integer.MAX_VALUE;
            for (int v = 16; v <= 192 && low > g - 34; v += 16) for (int u = -96; u <= 96; u += 16) low = Math.min(low, t.near(x + sx * u + fx * v, z + sz * u + fz * v));
            // 18 bloques: las salas más altas llegan a 14 y encima tiene que quedar roca
            int deep = Math.min(g - 10, low - 18);
            if (g - deep > 46 || deep < -18) continue;
            good.add(new Try(x, z, g, deep, f, Math.min(rise, 50) + Math.min(50, g - t.sea) * .4 - (g - deep) * .4));
        }
        good.sort((a, b) -> Double.compare(b.v, a.v));
        for (Try q : good) {
            int cx = q.x + q.f.getStepX() * MID, cz = q.z + q.f.getStepZ() * MID;
            if (w.tokyoNear(cx, cz, 170) || w.inCity(cx, cz, 200) || w.railBlocks(cx, cz, 160) || w.plants.near(cx, cz, 220) || w.dams.near(cx, cz, 150) != null
                    || w.landmarks.near(cx, cz, 150) || w.bunkers.spotNear(cx, cz, 130)) continue;
            return new Mine(q.x, q.z, q.g, q.deep, q.f, exit(q.x, q.z, q.g, q.deep, q.f, r), r.next(), Terrain.theme(t.biome(q.x, q.g, q.z)));
        }
        return null;
    }

    /** Segunda salida {u, v, y}: un punto de la ladera al que la gruta llega andando sin asomar antes de tiempo. */
    private int[] exit(int x, int z, int g, int deep, Direction f, Rand r) {
        Terrain t = w.t;
        int fx = f.getStepX(), fz = f.getStepZ(), sx = f.getClockWise().getStepX(), sz = f.getClockWise().getStepZ(), start = g - deep + 18;
        next:
        for (int c = 0; c < 60; c++) {
            int side = r.chance(.5) ? -1 : 1, u = side * r.i(78, 150), v = r.i(-20, start + 40);
            int h = (int) Math.round(t.at(x + sx * u + fx * v, z + sz * u + fz * v));
            double len = Math.hypot(u - side * 2 * GRID, v - start);
            if (h < t.sea + 4 || h - deep < 6 || (h - deep) * 1.9 > len) continue;
            // más allá el monte no puede subir: la gruta saldría enterrada
            double du = (u - side * 2 * GRID) / len, dv = (v - start) / len;
            for (int k = 8; k <= 24; k += 8) if (t.at(x + sx * (u + du * k) + fx * (v + dv * k), z + sz * (u + du * k) + fz * (v + dv * k)) > h + 2) continue next;
            for (double k = .2; k < .75; k += .18) {
                int mu = (int) (side * 2 * GRID + (u - side * 2 * GRID) * k), mv = (int) (start + (v - start) * k);
                if (t.near(x + sx * mu + fx * mv, z + sz * mu + fz * mv) < deep + (h - deep) * k + 9) continue next;
            }
            return new int[]{u, v, h};
        }
        return null;
    }

    /** Lo que se sitúa después de planear pueblos y carreteras. */
    private boolean clear(Mine m) {
        int x = m.cx(), z = m.cz();
        if (!w.quarries.near(x, z, 150).isEmpty() || !w.railsNear(x, z, 150).isEmpty()) return false;
        // un túnel de carretera cruzaría las galerías de arriba
        for (Road o : w.wayRoads(x, z, 220)) for (int i = 0; i < o.n; i += 6) if (Math.abs(o.x[i] - x) < 135 && Math.abs(o.z[i] - z) < 135) return false;
        return true;
    }

    /** Las que dibujan algo a menos de m de (x, z). */
    public List<Mine> near(int x, int z, int m) {
        int s = FCConfig.GALLERY_SPACING.get(), q = REACH + m;
        List<Mine> l = null;
        for (int j = Math.floorDiv(z - q - MID, s); j <= Math.floorDiv(z + q + MID, s); j++) for (int i = Math.floorDiv(x - q - MID, s); i <= Math.floorDiv(x + q + MID, s); i++) {
            Mine o = spots.get(Memo.key(i, j));
            if (o == null || Math.abs(x - o.cx()) > q || Math.abs(z - o.cz()) > q || (o = all.get(Memo.key(i, j))) == null) continue;
            if (l == null) l = new ArrayList<>(1);
            l.add(o);
        }
        return l == null ? List.of() : l;
    }

    /** ¿Está (x, z) en una boca? Ahí no se plantan aldeas ni torres ajenas. */
    boolean mouth(int x, int z) {
        int s = FCConfig.GALLERY_SPACING.get(), q = 40;
        for (int j = Math.floorDiv(z - q, s); j <= Math.floorDiv(z + q, s); j++) for (int i = Math.floorDiv(x - q, s); i <= Math.floorDiv(x + q, s); i++) {
            Mine o = spots.get(Memo.key(i, j));
            if (o != null && Math.abs(x - o.x) <= q && Math.abs(z - o.z) <= q && all.get(Memo.key(i, j)) != null) return true;
        }
        return false;
    }

    /** La más cercana. Planea pueblos y carreteras: fuera del hilo del servidor. */
    public Mine nearest(int x, int z, int rings) { return Bunkers.nearest(x, z, rings, FCConfig.GALLERY_SPACING.get(), k -> { Mine o = spots.get(k); return o == null ? Double.NaN : Math.hypot(x - o.x, z - o.z); }, all::get, o -> Math.hypot(x - o.x, z - o.z)); }
}
