package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.FallenCities;
import com.fallencities.build.Dam;
import com.fallencities.build.Theme;
import com.fallencities.build.Vox;
import com.fallencities.util.Memo;
import com.fallencities.util.Rand;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Red eléctrica: líneas de alta tensión desde cada central hasta la ciudad más cercana. Si por el camino hay una carretera con
 * tendido, la línea se une a él y acaba ahí. El recorrido solo mira el terreno; las carreteras se consultan al llegar a sus chunks.
 */
public final class Grid {
    /** Longitud máxima de una línea; más allá queda cortada en mitad del campo. */
    public static final int LIMIT = 3400;
    private static final int G = 48;

    /**
     * De dónde sale una línea. dir = hacia dónde conviene empezar; stages = enganches {x,y,z} de los tres cables, por tramos, hasta el
     * último, del que parte el tendido; real = si la central llega a existir (puede planear carreteras).
     */
    public record Out(int x, int z, Direction dir, long seed, double[][][] stages, BooleanSupplier real) {
        /** Salida sencilla: tres cables en un pórtico de ancho width centrado en pos y atravesado a dir. */
        public static Out of(BlockPos pos, Direction dir, int width, long seed, BooleanSupplier real) {
            Direction side = dir.getClockWise();
            double[][] p = new double[3][];
            for (int k = 0; k < 3; k++) { int o = (k - 1) * (width / 2); p[k] = new double[]{pos.getX() + side.getStepX() * o, pos.getY(), pos.getZ() + side.getStepZ() * o}; }
            return new Out(pos.getX(), pos.getZ(), dir, seed, new double[][][]{p}, real);
        }
    }

    /** Quien tiene centrales: las que haya a menos de m del punto, sin planear ciudades ni carreteras. */
    public interface Source { List<Out> near(int x, int z, int m); }

    private final WorldPlan w;
    private final List<Source> sources = new ArrayList<>();
    private final ConcurrentHashMap<Long, Line> lines = new ConcurrentHashMap<>();

    Grid(WorldPlan w) { this.w = w; sources.add(w.dams::outs); sources.add(this::nuclear); }

    private final ConcurrentHashMap<Long, Out> atoms = new ConcurrentHashMap<>();

    /** Centrales nucleares: los cables salen de los aisladores del pórtico, tres bloques por debajo de su viga. */
    private List<Out> nuclear(int x, int z, int m) {
        List<Out> l = new ArrayList<>(2);
        int s = w.spacing, q = m + s; // una central puede salirse de la celda de su ciudad
        for (int j = Math.floorDiv(z - q, s); j <= Math.floorDiv(z + q, s); j++) for (int i = Math.floorDiv(x - q, s); i <= Math.floorDiv(x + q, s); i++) {
            Plants.Plant p = w.plants.spotAt(i, j);
            if (p == null || Math.abs(p.x() - x) > m || Math.abs(p.z() - z) > m) continue;
            int a = i, b = j;
            l.add(atoms.computeIfAbsent(Memo.key(i, j), k -> Out.of(p.outlet.pos().below(3), p.outlet.dir(), 12, Rand.hash(p.seed, 0x6D, 2), () -> w.plants.at(a, b) != null)));
        }
        return l;
    }

    /** Subestación al final de la línea, junto a la ciudad. */
    public final class Station {
        public final int x0, z0, x1, z1, g;
        private final Direction front;
        private final long seed;
        private final Theme theme;
        private SoftReference<Vox> vox;

        private Station(int x, int z, int g, Direction front, long seed, Theme theme) {
            boolean swap = front.getAxis() == Direction.Axis.X;
            int a = swap ? Dam.SD : Dam.SW, b = swap ? Dam.SW : Dam.SD;
            x0 = x - a / 2; z0 = z - b / 2; x1 = x0 + a - 1; z1 = z0 + b - 1;
            this.g = g; this.front = front; this.seed = seed; this.theme = theme;
        }

        public synchronized Vox vox() {
            Vox v = vox == null ? null : vox.get();
            if (v == null) vox = new SoftReference<>(v = Dam.substation(new Rand(seed), theme).facing(front));
            return v;
        }

        private double[][] ends() {
            double[][] p = new double[3][];
            for (int k = 0; k < 3; k++) {
                int[] q = Dam.port(k);
                int[] c = switch (front) { case EAST -> new int[]{Dam.SD - 1 - q[2], q[0]}; case SOUTH -> new int[]{Dam.SW - 1 - q[0], Dam.SD - 1 - q[2]}; case WEST -> new int[]{q[2], Dam.SW - 1 - q[0]}; default -> new int[]{q[0], q[2]}; };
                p[k] = new double[]{x0 + c[0], g + q[1], z0 + c[1]};
            }
            return p;
        }
    }

    public final class Line {
        public final Out out;
        /** Ciudad a la que va, o null si no hay ninguna a mano. */
        public final Site to;
        private final int x0, z0, x1, z1;
        private volatile Route route;
        private volatile Built built;

        private Line(Out o) {
            out = o;
            Site b = null;
            double best = LIMIT * .85;
            int gx = Math.floorDiv(o.x, w.spacing), gz = Math.floorDiv(o.z, w.spacing);
            for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
                Site s = w.siteAt(gx + i, gz + j);
                double d = s == null ? 1e9 : Math.hypot(s.cx() - o.x, s.cz() - o.z) - s.R() * 1.1;
                if (d < best) { best = d; b = s; }
            }
            to = b;
            int tx = b == null ? o.x + o.dir.getStepX() * 900 : b.cx(), tz = b == null ? o.z + o.dir.getStepZ() * 900 : b.cz();
            x0 = Math.min(o.x, tx) - 400; x1 = Math.max(o.x, tx) + 400; z0 = Math.min(o.z, tz) - 400; z1 = Math.max(o.z, tz) + 400;
        }

        /** Recorrido con un punto por bloque, y los cuadros de 64 por los que pasa. */
        private Route route() {
            Route r = route;
            if (r == null) synchronized (this) { r = route; if (r == null) { long t = System.nanoTime(); route = r = search(this); PLAN.add(System.nanoTime() - t); } }
            return r;
        }

        /** Torres, cables y subestación. La primera vez planea las carreteras cercanas. */
        public Built built() {
            Built b = built;
            if (b == null) {
                Route r = route();
                synchronized (this) {
                    b = built;
                    if (b == null) {
                        long t = System.nanoTime();
                        built = b = build(this, r);
                        FallenCities.LOG.info("[FallenCities] línea eléctrica desde {} {}: {} torres, {} en {} ms", out.x, out.z, b.power == null ? 0 : b.power.supports.size(), b.end, (System.nanoTime() - t) / 1_000_000);
                    }
                }
            }
            return b;
        }

        public float[] xs() { return route().x; }

        public float[] zs() { return route().z; }
    }

    /** end = cómo acaba, para las pruebas. */
    public record Built(PowerLine power, Station station, String end) {}

    private record Route(float[] x, float[] z, Set<Long> cells) {}

    /** Nanosegundos gastados en buscar recorridos; lo leen las pruebas. */
    public static final java.util.concurrent.atomic.LongAdder PLAN = new java.util.concurrent.atomic.LongAdder();

    /** Líneas que pasan a menos de unos 64 bloques del punto. */
    public List<Line> near(int x, int z) {
        if (!FCConfig.POWER.get()) return List.of();
        List<Line> l = null;
        for (Line o : around(x, z, LIMIT + 400)) {
            if (x < o.x0 || x > o.x1 || z < o.z0 || z > o.z1 || !o.route().cells.contains(Memo.key(x >> 6, z >> 6))) continue;
            if (l == null) l = new ArrayList<>(2);
            l.add(o);
        }
        return l == null ? List.of() : l;
    }

    /** Líneas que salen de a menos de m del punto. */
    public List<Line> around(int x, int z, int m) {
        List<Line> l = new ArrayList<>();
        for (Source s : sources) for (Out o : s.near(x, z, m)) l.add(lines.computeIfAbsent(Memo.key(o.x, o.z), k -> new Line(o)));
        return l;
    }

    /* ---------- recorrido ---------- */

    /** A* sobre una rejilla ancha: rectas largas por donde el relieve acompañe, sin meterse en ciudades, estaciones ni en el agua más de lo justo. */
    private Route search(Line l) {
        Terrain t = w.t;
        Out o = l.out;
        int ox = l.x0, oz = l.z0, n = (l.x1 - ox) / G + 1, m = (l.z1 - oz) / G + 1;
        int si = Math.max(0, Math.min(n - 1, Math.round((o.x + o.dir.getStepX() * 40 - ox) / (float) G))), sj = Math.max(0, Math.min(m - 1, Math.round((o.z + o.dir.getStepZ() * 40 - oz) / (float) G)));
        int tx = l.to == null ? o.x + o.dir.getStepX() * 900 : l.to.cx(), tz = l.to == null ? o.z + o.dir.getStepZ() * 900 : l.to.cz();
        double[] cost = new double[n * m];
        int[] from = new int[n * m];
        byte[] bad = new byte[n * m];
        Arrays.fill(cost, 1e18);
        PriorityQueue<double[]> q = new PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
        int start = sj * n + si, end = -1;
        cost[start] = 0; from[start] = -1;
        q.add(new double[]{0, start, 0});
        double stop = l.to == null ? 60 : l.to.R() * 1.3;
        while (!q.isEmpty()) {
            double[] c = q.poll();
            int i = (int) c[1];
            if (c[2] > cost[i]) continue;
            int ci = i % n, cj = i / n, x = ox + ci * G, z = oz + cj * G;
            if (l.to == null ? Math.hypot(x - tx, z - tz) < G : City.dist(l.to.seed(), l.to.R(), x - l.to.cx(), z - l.to.cz()) < 1.24) { end = i; break; }
            int h = Math.max(t.near(x, z), t.sea);
            for (int k = 0; k < 16; k++) {
                int a = STEPS[k][0], b = STEPS[k][1], ni = ci + a, nj = cj + b;
                if (ni < 0 || nj < 0 || ni >= n || nj >= m) continue;
                int j = nj * n + ni, px = ox + ni * G, pz = oz + nj * G, y = t.near(px, pz);
                double d = Math.hypot(a, b), sl = Math.abs(Math.max(y, t.sea) - h) / d, v = d * (1 + sl * .02 + sl * sl * .003);
                if (y < t.sea - 1) v += d * 1.6;
                if (bad[j] == 0) bad[j] = (byte) (blocked(l, px, pz) ? 2 : 1);
                if (bad[j] == 2) v += 14;
                if (cost[i] + v < cost[j]) { cost[j] = cost[i] + v; from[j] = i; q.add(new double[]{cost[j] + Math.max(0, Math.hypot(px - tx, pz - tz) - stop) / G, j, cost[j]}); }
            }
        }
        List<double[]> p = new ArrayList<>();
        for (int i = end; i >= 0; i = from[i]) p.add(new double[]{ox + i % n * G, oz + i / n * G});
        java.util.Collections.reverse(p);
        if (p.size() < 2) p = List.of(new double[]{o.x, o.z}, new double[]{o.x + o.dir.getStepX() * 200, o.z + o.dir.getStepZ() * 200});
        p = thin(p, 0, p.size() - 1);
        // un punto por bloque
        double len = 0;
        for (int i = 1; i < p.size(); i++) len += Math.hypot(p.get(i)[0] - p.get(i - 1)[0], p.get(i)[1] - p.get(i - 1)[1]);
        int c = (int) Math.min(len, LIMIT) + 1;
        float[] x = new float[c], z = new float[c];
        Set<Long> cells = new HashSet<>();
        double at = 0;
        for (int i = 1, k = 0; i < p.size(); i++) {
            double[] a = p.get(i - 1), b = p.get(i);
            double s = Math.hypot(b[0] - a[0], b[1] - a[1]);
            for (; k < c && k <= at + s; k++) { double f = (k - at) / s; x[k] = (float) (a[0] + (b[0] - a[0]) * f); z[k] = (float) (a[1] + (b[1] - a[1]) * f); }
            at += s;
        }
        for (int k = 0; k < c; k += 16) for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) cells.add(Memo.key((int) x[k] + 64 * i >> 6, (int) z[k] + 64 * j >> 6));
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) cells.add(Memo.key(o.x + 64 * i >> 6, o.z + 64 * j >> 6));
        return new Route(x, z, cells);
    }

    /** Ocho vecinos y ocho saltos de caballo: así las rectas no se limitan a los 45 grados. */
    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}, {2, 1}, {2, -1}, {-2, 1}, {-2, -1}, {1, 2}, {1, -2}, {-1, 2}, {-1, -2}};

    private boolean blocked(Line l, int x, int z) {
        if (w.railBlocks(x, z, 40) || w.plants.near(x, z, 20)) return true;
        if (Math.hypot(x - l.out.x, z - l.out.z) > 130 && w.dams.near(x, z, 30) != null) return true;
        return w.inCity(x, z, 40) && (l.to == null || Math.hypot(x - l.to.cx(), z - l.to.cz()) > l.to.R() * 1.12 + 40);
    }

    /** Quita los puntos que apenas se apartan de la recta: quedan pocos ángulos, como en una línea de verdad. */
    private static List<double[]> thin(List<double[]> p, int a, int b) {
        double[] s = p.get(a), e = p.get(b);
        double far = 0, len = Math.hypot(e[0] - s[0], e[1] - s[1]);
        int at = -1;
        for (int i = a + 1; i < b; i++) { double d = Math.abs((p.get(i)[0] - s[0]) * (e[1] - s[1]) - (p.get(i)[1] - s[1]) * (e[0] - s[0])) / len; if (d > far) { far = d; at = i; } }
        if (far < 40) return List.of(s, e);
        List<double[]> l = new ArrayList<>(thin(p, a, at));
        l.addAll(thin(p, at, b).subList(1, thin(p, at, b).size()));
        return l;
    }

    /* ---------- torres ---------- */

    private Built build(Line l, Route r) {
        if (!l.out.real.getAsBoolean()) return new Built(null, null, "la central no existe");
        Terrain t = w.t;
        City city = l.to == null ? null : w.cityAt(l.to);
        Set<Road> roads = new LinkedHashSet<>();
        int n = r.x.length;
        for (int i = 0; i < n; i += 64) roads.addAll(w.highways((int) r.x[i], (int) r.z[i], 120));
        PowerLine.Place place = new PowerLine.Place() {
            @Override public double ground(double x, double z, int i) { return t.at(x, z) + (city == null ? 0 : city.shift((int) x, (int) z)); }

            @Override public boolean free(int x, int z, int m, int i) {
                if (city != null && city.dist(x, z) < 1.14 || t.near(x, z) < t.sea - 1) return false;
                if (l.to != null && Math.hypot(x - l.to.cx(), z - l.to.cz()) < l.to.R() * 1.2 + 60 ? false : w.inCity(x, z, 16)) return false;
                if (w.dams.near(x, z, m + 2) != null || w.railBlocks(x, z, m)) return false;
                if (w.plants.near(x, z, m + 2) || w.secret(x, z, m + 8) || w.farms.near(x, z, 56 + m) != null) return false;
                Plants.Plant a = w.plants.touching(x >> 4, z >> 4);
                if (a != null && a.lane(x, z) < m + 6) return false;
                Mast k0 = w.mastNear(x, z);
                if (k0 != null && Math.hypot(x - k0.x(), z - k0.z()) < 44 + m) return false;
                Convoy c = w.convoyNear(x, z);
                if (c != null && Math.abs(c.v(x, z)) < 14 + m && c.u(x, z) > c.from - 8 - m && c.u(x, z) < c.to + 8 + m) return false;
                for (Road q : roads) {
                    for (int k = 0; k < q.n; k += 3) if (Math.abs(q.x[k] - x) < m + 11 && Math.abs(q.z[k] - z) < m + 11) return false;
                    for (Lot o : q.lots) if (x + m + 1 >= o.x0 && x - m - 1 <= o.x1 && z + m + 1 >= o.z0 && z - m - 1 <= o.z1) return false;
                }
                return true;
            }
        };
        // ¿pasa cerca del tendido de una carretera? Entonces acaba en su primer apoyo en pie
        PowerLine.Support join = null;
        int cut = n;
        for (Road q : roads) if (q.power != null) for (PowerLine.Support s : q.power.supports) {
            if (!s.stands()) continue;
            for (int i = 60; i < cut; i += 8) if (Math.hypot(r.x[i] - s.x(), r.z[i] - s.z()) < 80) { cut = i; join = s; break; }
        }
        Station st = null;
        double[][] to = null;
        String end = l.to == null ? "sin ciudad" : "sin sitio para la subestación";
        if (join != null) {
            int[][] q = PowerLine.taps(join.model(), join.h());
            to = new double[q.length][];
            for (int k = 0; k < to.length; k++) to[k] = join.at(q[k]);
            cut = Math.max(24, cut - 20);
            end = "unida a una carretera en " + join.x() + " " + join.z();
        } else if (city != null) for (int i = n - 1; i > Math.max(60, n - 400) && st == null; i -= 6) for (int side = -1; side <= 1 && st == null; side++) {
            int x = (int) r.x[i] + side * 24, z = (int) r.z[i] + side * 24;
            if (!place.free(x, z, 15, i)) continue;
            double lo = 1e9, hi = -1e9, sum = 0;
            for (int k = 0; k < 9; k++) { double g = place.ground(x + (k % 3 - 1) * 11, z + (k / 3 - 1) * 11, i); lo = Math.min(lo, g); hi = Math.max(hi, g); sum += g; }
            if (hi - lo > 6 || lo < t.sea) continue;
            double dx = r.x[i] - r.x[i - 12], dz = r.z[i] - r.z[i - 12];
            Direction f = Math.abs(dx) > Math.abs(dz) ? dx > 0 ? Direction.EAST : Direction.WEST : dz > 0 ? Direction.SOUTH : Direction.NORTH;
            int g = (int) Math.round(sum / 9);
            st = new Station(x, z, g, f, Rand.hash(l.out.seed, 5, 5), Terrain.theme(t.biome(x, g, z)));
            to = st.ends(); cut = i - 24; end = "subestación en " + x + " " + z;
        }
        Station s = st;
        PowerLine.Place p = s == null ? place : new PowerLine.Place() {
            @Override public double ground(double x, double z, int i) { return place.ground(x, z, i); }
            @Override public boolean free(int x, int z, int m, int i) { return (x < s.x0 - m - 4 || x > s.x1 + m + 4 || z < s.z0 - m - 4 || z > s.z1 + m + 4) && place.free(x, z, m, i); }
        };
        return new Built(PowerLine.solo(t, Arrays.copyOf(r.x, cut), Arrays.copyOf(r.z, cut), p, l.out.seed, l.out.stages, to), st, end);
    }
}
