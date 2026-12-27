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
 * Red eléctrica. Líneas troncales de alta tensión unen cada ciudad con la siguiente hacia el este y hacia el sur, con una subestación en cada
 * punta. De cada central y cada estructura con corriente sale una línea hasta la ciudad más cercana o, si queda lejos, hasta una troncal; si por el
 * camino hay un tendido que llega a una ciudad, se une a él y acaba ahí. El recorrido solo mira el terreno; las carreteras se consultan al
 * llegar a sus chunks, y las troncales van por trozos para no planear de golpe miles de bloques.
 */
public final class Grid {
    /** Longitud máxima de una línea; más allá queda cortada en mitad del campo. */
    public static final int LIMIT = 3400;
    private static final int G = 48;
    /** Fondo que aún admite una torre de las líneas de las estructuras. */
    private static final int WADE = 20;
    /** Largo de cada trozo de una troncal, lo más que mide una entera y separación de sus torres. */
    private static final int PIECE = 768, TRUNK = 12000, SPAN = 64;
    /** Hasta dónde se busca una troncal a la que enganchar. */
    private static final int TAP = 2600;

    /**
     * De dónde sale una línea. dir = hacia dónde conviene empezar; stages = enganches {x,y,z} de los tres cables, por tramos, hasta el
     * último, del que parte el tendido; real = si la central llega a existir (puede planear carreteras); spot = la estructura a la que da corriente, o null.
     */
    public record Out(int x, int z, Direction dir, long seed, double[][][] stages, BooleanSupplier real, Landmarks.Spot spot) {
        public Out(int x, int z, Direction dir, long seed, double[][][] stages, BooleanSupplier real) { this(x, z, dir, seed, stages, real, null); }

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

    Grid(WorldPlan w) { this.w = w; sources.add(w.dams::outs); sources.add(this::nuclear); sources.add(this::landmarks); }

    private final ConcurrentHashMap<Landmarks.Spot, Out> taps = new ConcurrentHashMap<>();

    /** Estructuras con línea propia: sale de un pórtico junto a una esquina de atrás. */
    private List<Out> landmarks(int x, int z, int m) {
        List<Out> l = new ArrayList<>();
        for (Landmarks.Spot s : w.landmarks.sites(x, z, Math.min(m, Access.REACH + 400))) {
            if (!s.type.wired()) continue;
            l.add(taps.computeIfAbsent(s, k -> {
                int[] a = s.tap();
                boolean wild = s.type == com.fallencities.Struct.MOUNTAIN_MILL || s.type == com.fallencities.Struct.WINDFARM || s.type == com.fallencities.Struct.HARBOR; // su terreno no se allana
                Out o = Out.of(new BlockPos(a[0], (wild ? (int) Math.max(w.t.sea, w.t.at(a[0], a[1])) : s.g) + 8, a[1]), s.away(), 12, Rand.hash(s.seed, 0x6D, 3), () -> w.landmarks.at(s.type, s.gx, s.gz) == s);
                return new Out(o.x, o.z, o.dir, o.seed, o.stages, o.real, s);
            }));
        }
        return l;
    }

    /** Lado de las zonas en que se reparten las líneas para encontrarlas deprisa. */
    private static final int ZONE = 512;
    private final Memo<List<Line>> zones = new Memo<>(k -> {
        int x = Memo.a(k) * ZONE + ZONE / 2, z = Memo.b(k) * ZONE + ZONE / 2;
        List<Line> l = new ArrayList<>();
        for (Line o : sourced(x, z, LIMIT + 400 + ZONE / 2)) if (o.x0 <= x + ZONE / 2 && o.x1 >= x - ZONE / 2 && o.z0 <= z + ZONE / 2 && o.z1 >= z - ZONE / 2) l.add(o);
        for (Trunk t : trunks(x, z, ZONE / 2)) for (Line o : t.pieces) if (o.x0 <= x + ZONE / 2 && o.x1 >= x - ZONE / 2 && o.z0 <= z + ZONE / 2 && o.z1 >= z - ZONE / 2) l.add(o);
        return List.copyOf(l);
    });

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

        private boolean out(int x, int z, int m) { return x < x0 - m || x > x1 + m || z < z0 - m || z > z1 + m; }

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

    /* ---------- troncales ---------- */

    /** Línea principal entre dos ciudades vecinas. Sus trozos comparten los apoyos de las juntas. */
    private final class Trunk {
        final Site a, b;
        final long seed;
        final Route route;
        final List<Line> pieces = new ArrayList<>();
        private final ConcurrentHashMap<Integer, java.util.Optional<PowerLine.Support>> joints = new ConcurrentHashMap<>();

        Trunk(Site a, Site b, int dir) {
            this.a = a; this.b = b;
            seed = Rand.hash(w.seed ^ 0x7A0C0L + dir, a.gx(), a.gz());
            double dx = b.cx() - a.cx(), dz = b.cz() - a.cz(), d = Math.hypot(dx, dz), ux = dx / d, uz = dz / d;
            // sale por el lado de la ciudad que mira a la otra, apartada del eje por donde va la carretera
            int x = (int) (a.cx() + ux * a.R() * 1.35 - uz * 110), z = (int) (a.cz() + uz * a.R() * 1.35 + ux * 110);
            Direction f = Math.abs(ux) > Math.abs(uz) ? ux > 0 ? Direction.EAST : Direction.WEST : uz > 0 ? Direction.SOUTH : Direction.NORTH;
            Line whole = new Line(new Out(x, z, f, seed, null, () -> true), b, null);
            route = search(whole, TRUNK);
            int n = route.x.length, c = Math.max(1, (n + PIECE / 2) / PIECE);
            for (int k = 0; k < c; k++) {
                int i0 = k * PIECE, i1 = k == c - 1 ? n - 1 : (k + 1) * PIECE;
                pieces.add(new Line(this, k, i0, i1, f));
            }
        }

        /** Apoyo en la junta del punto i del recorrido. */
        PowerLine.Support joint(int i) {
            java.util.Optional<PowerLine.Support> o = joints.get(i);
            if (o == null) {
                o = java.util.Optional.ofNullable(PowerLine.joint(w.t, route.x, route.z, i, place(this, roadsAlong(route, i - 96, i + 96)), Rand.hash(seed, i, 0x10)));
                joints.putIfAbsent(i, o);
            }
            return o.orElse(null);
        }
    }

    private final Memo<Trunk> trunks = new Memo<>(this::trunk);

    private Trunk trunk(long k) {
        int dir = Math.floorMod(Memo.a(k), 2), gx = Math.floorDiv(Memo.a(k), 2), gz = Memo.b(k);
        Site a = w.siteAt(gx, gz), b = a == null ? null : next(gx, gz, dir);
        return b == null ? null : new Trunk(a, b, dir);
    }

    /** La ciudad siguiente hacia el este (0) o el sur (1), saltando como mucho una celda vacía: las mismas parejas que las carreteras. */
    private Site next(int gx, int gz, int dir) {
        for (int q = 1; q <= 2; q++) { Site o = w.siteAt(gx + (dir == 0 ? q : 0), gz + (dir == 1 ? q : 0)); if (o != null) return o; }
        return null;
    }

    /** Lo más que se aparta el recorrido de una troncal de la recta entre sus ciudades, contado por lo alto. */
    private static final int STRAY = 700;

    /** Una troncal sin trazar todavía y lo que dista del punto la recta entre sus ciudades. */
    private record Near(long key, double d) {}

    /** Las troncales que pueden pasar a menos de m del punto, sin trazar ninguna. */
    private List<Near> candidates(int x, int z, int m) {
        List<Near> l = new ArrayList<>();
        int s = w.spacing, q = m + STRAY;
        for (int j = Math.floorDiv(z - q, s) - 2; j <= Math.floorDiv(z + q, s) + 1; j++) for (int i = Math.floorDiv(x - q, s) - 2; i <= Math.floorDiv(x + q, s) + 1; i++) for (int dir = 0; dir < 2; dir++) {
            if (x + q < i * s || z + q < j * s || x - q > (i + (dir == 0 ? 3 : 1)) * s || z - q > (j + (dir == 1 ? 3 : 1)) * s) continue;
            Site a = w.siteAt(i, j), b = a == null ? null : next(i, j, dir);
            if (b == null || x + q < Math.min(a.cx(), b.cx()) || x - q > Math.max(a.cx(), b.cx()) || z + q < Math.min(a.cz(), b.cz()) || z - q > Math.max(a.cz(), b.cz())) continue;
            double dx = b.cx() - a.cx(), dz = b.cz() - a.cz(), f = Math.max(0, Math.min(1, ((x - a.cx()) * dx + (z - a.cz()) * dz) / (dx * dx + dz * dz)));
            l.add(new Near(Memo.key(i * 2 + dir, j), Math.hypot(a.cx() + dx * f - x, a.cz() + dz * f - z)));
        }
        return l;
    }

    /** Troncales cuyo recorrido puede quedar a menos de m del punto. */
    private List<Trunk> trunks(int x, int z, int m) {
        List<Trunk> l = new ArrayList<>();
        for (Near n : candidates(x, z, m)) { Trunk t = trunks.get(n.key); if (t != null) l.add(t); }
        return l;
    }

    private Set<Road> roadsAlong(Route r, int i0, int i1) {
        Set<Road> roads = new LinkedHashSet<>();
        for (int i = Math.max(0, i0); i < Math.min(r.x.length, i1 + 64); i += 64) roads.addAll(w.wayRoads((int) r.x[Math.min(i, r.x.length - 1)], (int) r.z[Math.min(i, r.x.length - 1)], 120));
        return roads;
    }

    /** ¿Está libre de todo lo que tiene más prioridad? */
    private boolean open(Set<Road> roads, int x, int z, int m) {
        Tokyo k = w.tokyo();
        if (k != null && k.near(x, z, m + 40)) return false;
        if (w.dams.near(x, z, m + 2) != null || w.dams.inRiver(x, z, m) || w.railBlocks(x, z, m)) return false;
        if (w.pipes.close(x, z, m + 4)) return false; // ni encima de una tubería
        if (w.plants.near(x, z, m + 2) || w.secret(x, z, m + 8) || w.farms.near(x, z, 56 + m) != null) return false;
        Plants.Plant a = w.plants.touching(x >> 4, z >> 4);
        if (a != null && a.lane(x, z) < m + 6) return false;
        Mast k0 = w.mastNear(x, z);
        if (k0 != null && Math.hypot(x - k0.x(), z - k0.z()) < 44 + m) return false;
        Convoy c = w.convoyNear(x, z);
        if (c != null && Math.abs(c.v(x, z)) < 14 + m && c.u(x, z) > c.from - 8 - m && c.u(x, z) < c.to + 8 + m) return false;
        for (Road q : roads) {
            for (int i = 0; i < q.n; i += 3) if (Math.abs(q.x[i] - x) < m + 11 && Math.abs(q.z[i] - z) < m + 11) return false;
            for (Lot o : q.lots) if (x + m + 1 >= o.x0 && x - m - 1 <= o.x1 && z + m + 1 >= o.z0 && z - m - 1 <= o.z1) return false;
        }
        return true;
    }

    /** ¿Cruza el cable esas carreteras con altura de sobra? */
    private static boolean over(PowerLine.Wire c, Set<Road> roads) {
        double dx = c.x1() - c.x0(), dz = c.z1() - c.z0(), q = dx * dx + dz * dz, mx = c.x0() + dx / 2, mz = c.z0() + dz / 2, r = Math.sqrt(q) / 2 + 14;
        if (q < 1) return true;
        for (Road o : roads) for (int i = 0; i < o.n; i += 3) {
            if (Math.abs(o.x[i] - mx) > r || Math.abs(o.z[i] - mz) > r) continue;
            double f = ((o.x[i] - c.x0()) * dx + (o.z[i] - c.z0()) * dz) / q;
            if (f < 0 || f > 1 || Math.hypot(c.x0() + dx * f - o.x[i], c.z0() + dz * f - o.z[i]) > 13) continue;
            double h = c.y(f) - o.h2[i] / 2.0;
            if (h < 8 && h > -5) return false;
        }
        return true;
    }

    /** Suelo y obstáculos de una troncal: casi entera, con pocas torres caídas, y sobre pilotes donde cubre poco. */
    private PowerLine.Place place(Trunk k, Set<Road> roads) {
        Terrain t = w.t;
        return new PowerLine.Place() {
            @Override public double ground(double x, double z, int i) {
                double g = t.at(x, z);
                return g < t.sea - WADE ? g : Math.max(t.sea, g);
            }

            @Override public boolean free(int x, int z, int m, int i) {
                if (City.dist(k.a.seed(), k.a.R(), x - k.a.cx(), z - k.a.cz()) < 1.18 || City.dist(k.b.seed(), k.b.R(), x - k.b.cx(), z - k.b.cz()) < 1.18) return false;
                if (t.near(x, z) < t.sea - WADE) return false;
                boolean own = Math.hypot(x - k.a.cx(), z - k.a.cz()) < k.a.R() * 1.2 + 60 || Math.hypot(x - k.b.cx(), z - k.b.cz()) < k.b.R() * 1.2 + 60;
                return (own || !w.inCity(x, z, 16)) && open(roads, x, z, m);
            }

            @Override public int step(PowerLine.Model m) { return SPAN; }
            @Override public double ruin(double down) { return Math.min(.07, down * .3); }
            @Override public double rust() { return .55; }
            @Override public double reach() { return 180; }
            @Override public boolean clears(PowerLine.Wire c) { return over(c, roads); }
        };
    }

    private Built piece(Line l) {
        Trunk k = l.trunk;
        Route r = k.route;
        boolean head = l.k == 0, tail = l.k == k.pieces.size() - 1;
        Set<Road> roads = roadsAlong(r, l.i0 - 64, l.i1 + 64);
        PowerLine.Place place = place(k, roads);
        Station from = null, to = null;
        int i0 = l.i0, i1 = l.i1;
        for (int i = 16; head && from == null && i < Math.min(i1 - 80, 480); i += 6) { from = station(place, r, i, Rand.hash(k.seed, 1, 5)); if (from != null) i0 = i + 24; }
        for (int i = r.x.length - 1; tail && to == null && i > Math.max(i0 + 80, r.x.length - 480); i -= 6) { to = station(place, r, i, Rand.hash(k.seed, 2, 5)); if (to != null) i1 = i - 24; }
        Station a = from, b = to;
        PowerLine.Place p = a == null && b == null ? place : around(place, a, b);
        PowerLine power = PowerLine.piece(w.t, r.x, r.z, i0, i1, head ? null : k.joint(l.i0), tail ? null : k.joint(l.i1), p, Rand.hash(k.seed, l.k, 0x11),
                a == null ? null : a.ends(), b == null ? null : b.ends());
        return new Built(power, b, a, "troncal " + (l.k + 1) + "/" + k.pieces.size(), true, null);
    }

    /** Subestación a un lado del punto i del recorrido, o null si allí no cabe. */
    private Station station(PowerLine.Place place, Route r, int i, long seed) {
        Terrain t = w.t;
        for (int side : new int[]{-24, 24, -48, 48}) {
            int x = (int) r.x[i] + side, z = (int) r.z[i] + side;
            if (!place.free(x, z, 15, i)) continue;
            double lo = 1e9, hi = -1e9, sum = 0;
            for (int k = 0; k < 9; k++) { double g = place.ground(x + (k % 3 - 1) * 11, z + (k / 3 - 1) * 11, i); lo = Math.min(lo, g); hi = Math.max(hi, g); sum += g; }
            if (hi - lo > 7 || lo < t.sea) continue;
            int a = Math.max(0, i - 8), b = Math.min(r.x.length - 1, i + 8);
            double dx = r.x[b] - r.x[a], dz = r.z[b] - r.z[a];
            Direction f = Math.abs(dx) > Math.abs(dz) ? dx > 0 ? Direction.EAST : Direction.WEST : dz > 0 ? Direction.SOUTH : Direction.NORTH;
            int g = (int) Math.round(sum / 9);
            return new Station(x, z, g, f, seed, Terrain.theme(t.biome(x, g, z)));
        }
        return null;
    }

    /** El mismo sitio, sin apoyos encima de las subestaciones. */
    private static PowerLine.Place around(PowerLine.Place place, Station a, Station b) {
        return new PowerLine.Place() {
            @Override public double ground(double x, double z, int i) { return place.ground(x, z, i); }
            @Override public boolean free(int x, int z, int m, int i) { return (a == null || a.out(x, z, m + 4)) && (b == null || b.out(x, z, m + 4)) && place.free(x, z, m, i); }
            @Override public boolean wreck() { return place.wreck(); }
            @Override public int step(PowerLine.Model o) { return place.step(o); }
            @Override public double ruin(double down) { return place.ruin(down); }
            @Override public double rust() { return place.rust(); }
            @Override public double reach() { return place.reach(); }
            @Override public boolean clears(PowerLine.Wire c) { return place.clears(c); }
        };
    }

    private static double edge(Site s, Out o) { return Math.hypot(s.cx() - o.x, s.cz() - o.z) - s.R() * 1.1; }

    /** La ciudad más cercana a la que puede ir una línea, o null. */
    private Site city(Out o) {
        Site b = city(o, o.spot == null ? LIMIT * .85 : Access.REACH, 1);
        return o.spot != null && b != null && edge(b, o) > w.access.of(o.spot).far + 700 ? null : b;
    }

    private Site city(Out o, double best, int rings) {
        Site b = null;
        int gx = Math.floorDiv(o.x, w.spacing), gz = Math.floorDiv(o.z, w.spacing);
        for (int j = -rings; j <= rings; j++) for (int i = -rings; i <= rings; i++) {
            Site s = w.siteAt(gx + i, gz + j);
            double d = s == null ? 1e9 : edge(s, o);
            if (d < best) { best = d; b = s; }
        }
        return b;
    }

    /** El punto de troncal más cercano, a menos de m, o null. No sirven las puntas, que son de la subestación. */
    private int[] trunkPoint(int x, int z, int m) {
        int[] best = null;
        double d = m;
        // de cerca a lejos: trazar una troncal cuesta, y las que ya no pueden ganar no se trazan
        List<Near> near = candidates(x, z, m);
        near.sort(java.util.Comparator.comparingDouble(Near::d));
        for (Near c : near) {
            if (c.d - STRAY >= d) break;
            Trunk t = trunks.get(c.key);
            if (t == null) continue;
            for (int i = 160; i < t.route.x.length - 160; i += 32) {
                double q = Math.hypot(t.route.x[i] - x, t.route.z[i] - z);
                if (q < d) { d = q; best = new int[]{(int) t.route.x[i], (int) t.route.z[i]}; }
            }
        }
        return best;
    }

    public final class Line {
        public final Out out;
        /** Ciudad a la que va, o null si no hay ninguna a mano. */
        public final Site to;
        private final int x0, z0, x1, z1;
        private volatile Route route;
        private volatile Built built;

        /** Si es un trozo de troncal: cuál, y del punto i0 al i1 de su recorrido. */
        private final Trunk trunk;
        private final int k, i0, i1;
        /** Punto de una troncal al que va cuando no hay ciudad cerca, o null. */
        private final int[] aim;

        private Line(Trunk t, int k, int i0, int i1, Direction dir) {
            trunk = t; this.k = k; this.i0 = i0; this.i1 = i1; aim = null; to = t.b;
            int n = i1 - i0 + 1;
            float[] x = Arrays.copyOfRange(t.route.x, i0, i1 + 1), z = Arrays.copyOfRange(t.route.z, i0, i1 + 1);
            float ax = x[0], az = z[0], bx = x[0], bz = z[0];
            Set<Long> cells = new HashSet<>();
            for (int q = 0; q < n; q++) { ax = Math.min(ax, x[q]); bx = Math.max(bx, x[q]); az = Math.min(az, z[q]); bz = Math.max(bz, z[q]); }
            for (int q = 0; q < n + 15; q += 16) for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) cells.add(Memo.key((int) x[Math.min(q, n - 1)] + 64 * i >> 6, (int) z[Math.min(q, n - 1)] + 64 * j >> 6));
            x0 = (int) ax - 200; x1 = (int) bx + 200; z0 = (int) az - 200; z1 = (int) bz + 200;
            route = new Route(x, z, cells);
            out = new Out((int) x[0], (int) z[0], dir, Rand.hash(t.seed, k, 0x12), null, () -> true);
        }

        private Line(Out o) { this(o, city(o), null); }

        private Line(Out o, Site b, int[] tap) {
            out = o; trunk = null; k = i0 = i1 = 0;
            // la ciudad queda lejos: mejor engancharse a una troncal; si tampoco, a la ciudad más lejana
            if (b == null && o.stages != null || b != null && o.stages != null && edge(b, o) > 1200) {
                int[] q = trunkPoint(o.x, o.z, b == null ? TAP : (int) Math.min(TAP, edge(b, o) - 600));
                if (q != null) { b = null; tap = q; }
            }
            if (b == null && tap == null && o.stages != null) b = city(o, LIMIT * .85, 1); // sin troncal a mano, la ciudad aunque quede lejos de su acceso
            to = b; aim = tap;
            int tx = tap != null ? tap[0] : b == null ? o.x + o.dir.getStepX() * 900 : b.cx(), tz = tap != null ? tap[1] : b == null ? o.z + o.dir.getStepZ() * 900 : b.cz();
            if (o.spot != null) {
                int[] q = w.access.box(o.spot);
                x0 = Math.min(q[0], Math.min(o.x, tx) - 200); z0 = Math.min(q[1], Math.min(o.z, tz) - 200); x1 = Math.max(q[2], Math.max(o.x, tx) + 200); z1 = Math.max(q[3], Math.max(o.z, tz) + 200);
                return;
            }
            x0 = Math.min(o.x, tx) - 400; x1 = Math.max(o.x, tx) + 400; z0 = Math.min(o.z, tz) - 400; z1 = Math.max(o.z, tz) + 400;
        }

        /** Sitios de estructuras de alrededor; solo los mira la línea de una estructura. */
        private List<Landmarks.Spot> spots() {
            if (spots == null) spots = out.spot == null ? List.of() : w.landmarks.sites((x0 + x1) / 2, (z0 + z1) / 2, Math.max(x1 - x0, z1 - z0) / 2);
            return spots;
        }

        private List<Landmarks.Spot> spots;

        /** Orden entre líneas: la segunda se une a la primera si se encuentran. */
        private boolean before(Line o) {
            int a = trunk != null ? -2 : out.spot == null ? -1 : out.spot.type.ordinal(), b = o.trunk != null ? -2 : o.out.spot == null ? -1 : o.out.spot.type.ordinal();
            return a != b ? a < b : out.x != o.out.x ? out.x < o.out.x : out.z < o.out.z;
        }

        /** Recorrido con un punto por bloque, y los cuadros de 64 por los que pasa. */
        private Route route() {
            Route r = route;
            if (r == null) synchronized (this) { r = route; if (r == null) { long t = System.nanoTime(); route = r = search(this, LIMIT); PLAN.add(System.nanoTime() - t); } }
            return r;
        }

        /** Torres, cables y subestación. La primera vez planea las carreteras cercanas. */
        public Built built() {
            Built b = built;
            if (b == null) {
                Route r = trunk == null ? route() : null;
                synchronized (this) {
                    b = built;
                    if (b == null) {
                        long t = System.nanoTime();
                        built = b = trunk == null ? build(this, r) : piece(this);
                        FallenCities.LOG.info("[FallenCities] línea eléctrica desde {} {}: {} torres, {} en {} ms", out.x, out.z, b.power == null ? 0 : b.power.supports.size(), b.end, (System.nanoTime() - t) / 1_000_000);
                    }
                }
            }
            return b;
        }

        public float[] xs() { return route().x; }

        public float[] zs() { return route().z; }
    }

    /** end = cómo acaba, para las pruebas. fed = llega a una ciudad, por sí misma o por el tendido al que se une; into = la línea a la que se une, si no es el tendido de una carretera. */
    public record Built(PowerLine power, Station station, Station start, String end, boolean fed, Line into) {}

    /** Torres propias que debe tener como mínimo la línea de una estructura. Si un tendido vecino pasa demasiado cerca, sigue hasta un apoyo más lejano. */
    static int least(Landmarks.Spot s) { return s.type == com.fallencities.Struct.LAUNCH ? 4 : 2; }

    private record Route(float[] x, float[] z, Set<Long> cells) {}

    /** Nanosegundos gastados en buscar recorridos; lo leen las pruebas. */
    public static final java.util.concurrent.atomic.LongAdder PLAN = new java.util.concurrent.atomic.LongAdder();

    /** Líneas que pasan a menos de unos 64 bloques del punto. */
    public List<Line> near(int x, int z) {
        if (!FCConfig.POWER.get()) return List.of();
        List<Line> l = null;
        for (Line o : zones.get(Memo.key(Math.floorDiv(x, ZONE), Math.floorDiv(z, ZONE)))) {
            if (x < o.x0 || x > o.x1 || z < o.z0 || z > o.z1 || !o.route().cells.contains(Memo.key(x >> 6, z >> 6))) continue;
            if (l == null) l = new ArrayList<>(2);
            l.add(o);
        }
        return l == null ? List.of() : l;
    }

    /** Líneas que salen de a menos de m del punto. */
    public List<Line> around(int x, int z, int m) {
        List<Line> l = new ArrayList<>();
        l.addAll(sourced(x, z, m));
        for (Trunk t : trunks(x, z, m)) l.addAll(t.pieces);
        return l;
    }

    private List<Line> sourced(int x, int z, int m) {
        List<Line> l = new ArrayList<>();
        for (Source s : sources) for (Out o : s.near(x, z, m)) {
            long k = Memo.key(o.x, o.z);
            Line q = lines.get(k);
            if (q == null) { Line n = new Line(o); q = lines.putIfAbsent(k, n); if (q == null) q = n; } // fuera del mapa: mirar las troncales tarda
            l.add(q);
        }
        return l;
    }

    /* ---------- recorrido ---------- */

    /** A* sobre una rejilla ancha: rectas largas por donde el relieve acompañe, sin meterse en ciudades, estaciones ni en el agua más de lo justo. */
    private Route search(Line l, int max) {
        Terrain t = w.t;
        Out o = l.out;
        int ox = l.x0, oz = l.z0, n = (l.x1 - ox) / G + 1, m = (l.z1 - oz) / G + 1;
        int si = Math.max(0, Math.min(n - 1, Math.round((o.x + o.dir.getStepX() * 40 - ox) / (float) G))), sj = Math.max(0, Math.min(m - 1, Math.round((o.z + o.dir.getStepZ() * 40 - oz) / (float) G)));
        int tx = l.aim != null ? l.aim[0] : l.to == null ? o.x + o.dir.getStepX() * 900 : l.to.cx(), tz = l.aim != null ? l.aim[1] : l.to == null ? o.z + o.dir.getStepZ() * 900 : l.to.cz();
        Tokyo tokyo = w.tokyo();
        double[] cost = new double[n * m];
        int[] from = new int[n * m];
        byte[] bad = new byte[n * m];
        Arrays.fill(cost, 1e18);
        PriorityQueue<double[]> q = new PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
        int start = sj * n + si, end = -1;
        cost[start] = 0; from[start] = -1;
        q.add(new double[]{0, start, 0});
        // la de una estructura puede acabar en el tendido de cualquier carretera de las que mira su acceso
        java.util.BitSet ends = null;
        if (o.spot != null) {
            Set<Road> roads = roads(l);
            for (int far = 130 + 50 * least(o.spot); ends == null && far >= 0; far = far > 0 ? 0 : -1) { // los de al lado, solo si no hay otra cosa
                if (far == 0 && l.to != null) break;
                ends = new java.util.BitSet();
                for (Road r : roads) for (PowerLine.Support s : r.power.supports) if (s.stands() && Math.hypot(s.x() - o.x, s.z() - o.z) >= far && w.access.around(o.spot, s.x(), s.z())) {
                    int i = Math.round((s.x() - ox) / (float) G), j = Math.round((s.z() - oz) / (float) G);
                    if (i >= 0 && j >= 0 && i < n && j < m) ends.set(j * n + i);
                }
                if (ends.isEmpty()) ends = null;
            }
        }
        boolean guide = o.spot == null; // sin saber cuál de los finales será, no se puede apuntar a ninguno
        double stop = l.to == null ? 60 : l.to.R() * 1.3;
        while (!q.isEmpty() && (guide || l.to != null || l.aim != null || ends != null)) {
            double[] c = q.poll();
            int i = (int) c[1];
            if (c[2] > cost[i]) continue;
            int ci = i % n, cj = i / n, x = ox + ci * G, z = oz + cj * G;
            if (ends != null && ends.get(i)) { end = i; break; }
            if (l.to == null ? (l.out.spot == null || l.aim != null) && Math.hypot(x - tx, z - tz) < G : City.dist(l.to.seed(), l.to.R(), x - l.to.cx(), z - l.to.cz()) < 1.24) { end = i; break; }
            int h = Math.max(t.near(x, z), t.sea);
            for (int k = 0; k < 16; k++) {
                int a = STEPS[k][0], b = STEPS[k][1], ni = ci + a, nj = cj + b;
                if (ni < 0 || nj < 0 || ni >= n || nj >= m) continue;
                int j = nj * n + ni, px = ox + ni * G, pz = oz + nj * G, y = t.near(px, pz);
                double d = Math.hypot(a, b), sl = Math.abs(Math.max(y, t.sea) - h) / d, v = d * (1 + sl * .02 + sl * sl * .003);
                if (y < t.sea - 1) v += d * (o.stages == null ? 5 : 1.6); // las troncales rodean las bahías
                if (tokyo != null && tokyo.near(px, pz, 60)) continue;
                if (bad[j] == 0) bad[j] = (byte) (blocked(l, px, pz) ? 2 : 1);
                if (bad[j] == 2) v += 14;
                if (cost[i] + v < cost[j]) { cost[j] = cost[i] + v; from[j] = i; q.add(new double[]{cost[j] + (guide ? Math.max(0, Math.hypot(px - tx, pz - tz) - stop) / G : 0), j, cost[j]}); }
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
        int c = (int) Math.min(len, max) + 1;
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

    /** Carreteras con tendido a las que puede unirse la línea de una estructura. */
    private Set<Road> roads(Line l) {
        Set<Road> r = new LinkedHashSet<>();
        for (int x = l.x0; x <= l.x1 + 200; x += 200) for (int z = l.z0; z <= l.z1 + 200; z += 200) if (w.access.around(l.out.spot, x, z)) r.addAll(w.highways(x, z, 100));
        r.removeIf(q -> q.power == null);
        return r;
    }

    private boolean blocked(Line l, int x, int z) {
        for (Landmarks.Spot s : l.spots()) if (s.dist(x, z) < (s == l.out.spot ? s.apron() + 26 : 40) && w.landmarks.at(s.type, s.gx, s.gz) == s) return true;
        if (l.out.spot == null && w.landmarks.near(x, z, 40)) return true;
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
        if (!l.out.real.getAsBoolean()) return new Built(null, null, null, "la central no existe", false, null);
        Terrain t = w.t;
        City city = l.to == null ? null : w.cityAt(l.to);
        Set<Road> roads = new LinkedHashSet<>();
        int n = r.x.length;
        for (int i = 0; i < n; i += 64) roads.addAll(w.wayRoads((int) r.x[i], (int) r.z[i], 120));
        // las líneas que van antes: si la encuentra, acaba en ella
        Set<Line> others = new LinkedHashSet<>();
        // las centrales solo miran las troncales: entre ellas no se unen
        for (int i = 60; i < n; i += 48) for (Line q : near((int) r.x[i], (int) r.z[i])) if (q != l && (l.out.spot != null ? q.before(l) : q.trunk != null)) others.add(q);
        List<PowerLine> lines = new ArrayList<>();
        for (Line q : others) if (q.built().power != null) lines.add(q.built().power); // también las que no llegan, para no pisarlas
        PowerLine.Place place = new PowerLine.Place() {
            @Override public boolean wreck() { return l.out.spot != null; }
            @Override public boolean clears(PowerLine.Wire c) { return over(c, roads); }

            @Override public double ground(double x, double z, int i) {
                double g = t.at(x, z) + (city == null ? 0 : city.shift((int) x, (int) z));
                return l.out.spot == null || g < t.sea - WADE ? g : Math.max(t.sea, g); // sobre pilotes si cubre poco
            }

            @Override public boolean free(int x, int z, int m, int i) {
                if (city != null && city.dist(x, z) < 1.14 || t.near(x, z) < t.sea - (l.out.spot == null ? 1 : WADE)) return false;
                if (l.out.spot != null && l.out.spot.dist(x, z) < l.out.spot.apron() + m + 2) return false; // sus taludes se hacen después
                for (PowerLine q : lines) for (PowerLine.Support s : q.supports) if (Math.abs(s.x() - x) < m + 16 && Math.abs(s.z() - z) < m + 16) return false;
                if (l.to != null && Math.hypot(x - l.to.cx(), z - l.to.cz()) < l.to.R() * 1.2 + 60 ? false : w.inCity(x, z, 16)) return false;
                return open(roads, x, z, m);
            }
        };
        // ¿pasa cerca de un tendido que llega a una ciudad? Entonces acaba en su primer apoyo en pie que deje sitio a las torres que le tocan
        List<PowerLine> goals = new ArrayList<>();
        for (Line q : others) if (q.built().fed) goals.add(q.built().power);
        for (Road q : roads) if (q.power != null) { lines.add(q.power); goals.add(q.power); }
        Built best = null;
        int score = -1;
        for (int from = l.out.spot == null ? 60 : 0, k = 0; k < 9; k++) {
            PowerLine.Support join = null;
            PowerLine into = null;
            int cut = n;
            for (PowerLine q : goals) for (PowerLine.Support s : q.supports) {
                if (!s.stands()) continue;
                for (int i = from; i < cut; i += 8) if (Math.hypot(r.x[i] - s.x(), r.z[i] - s.z()) < 80) { cut = i; join = s; into = q; break; }
            }
            Built b = finish(l, r, place, city, join, cut);
            if (join != null) for (Line q : others) if (q.built().power == into) b = new Built(b.power, b.station, null, b.end, true, q);
            if (l.out.spot == null) return b;
            // manda llegar; luego, las torres que tocan y alguna en el suelo
            int need = least(l.out.spot), have = b.power.supports.size();
            boolean down = false;
            for (PowerLine.Support s : b.power.supports) down |= !s.stands();
            int v = (b.fed ? 100 : 0) + 2 * Math.min(have, need) + (down ? 1 : 0);
            if (v > score) { score = v; best = b; }
            if (join == null || have >= need && (down || need < 4)) break;
            from = cut + 32;
        }
        return best;
    }

    /** La línea ya decidida: hasta el apoyo join, por el punto cut del recorrido, o hasta su subestación si es null. */
    private Built finish(Line l, Route r, PowerLine.Place place, City city, PowerLine.Support join, int cut) {
        Terrain t = w.t;
        int n = r.x.length;
        Station st = null;
        double[][] to = null;
        String end = l.to == null ? "sin ciudad" : "sin sitio para la subestación";
        if (join != null) {
            int[][] q = PowerLine.taps(join.model(), join.h());
            to = new double[q.length][];
            for (int k = 0; k < to.length; k++) to[k] = join.at(q[k]);
            cut = Math.max(24, cut - 20);
            end = "unida a otro tendido en " + join.x() + " " + join.z();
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
        boolean fed = join != null || st != null || city != null && city.dist((int) r.x[n - 1], (int) r.z[n - 1]) < 1.4;
        Station s = st;
        PowerLine.Place p = s == null ? place : around(place, s, null);
        return new Built(PowerLine.solo(t, Arrays.copyOf(r.x, cut), Arrays.copyOf(r.z, cut), p, l.out.seed, l.out.stages, to), st, null, end, fed, null);
    }
}
