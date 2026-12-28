package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.build.Pit;
import com.fallencities.build.Theme;
import com.fallencities.build.Traps;
import com.fallencities.util.Memo;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Mina a cielo abierto de un pueblo: un cráter cuyo suelo baja en espiral, a la vez terraza y rampa. */
public final class Quarry {
    /** Lo que se allana y se funde con el monte alrededor del borde. */
    public static final int APRON = 60;
    /** Lo irregular que es el contorno: el borde llega como mucho a R * WIDE. */
    private static final double WIDE = 1.112;
    /** Hasta dónde se excava como mucho. */
    private static final int DEEPEST = -48;
    /** (x,z) = centro, g = altura del borde, R = radio del borde, turns = vueltas, bench = bloques que baja cada una. */
    public final int x, z, g, R, turns, bench;
    /** 0 = pequeña, 1 = mediana, 2 = gigante. */
    public final int size;
    /** Ancho de cada vuelta. */
    public final double lane;
    /** Lado por el que llega el camino del pueblo; la rampa empieza ahí. */
    public final Direction gate;
    /** Sentido de la espiral. */
    public final int spin;
    public final long seed;
    public final Theme theme;
    public final Road track;
    private volatile List<Pit.Item> items;
    private volatile List<Traps.Trap> traps;

    private Quarry(Try o, int g, int turns, Direction gate, Theme theme, Road track) {
        x = o.x; z = o.z; this.g = g; size = o.size; R = o.R; this.turns = turns; bench = BENCH[size]; lane = (R - FLOOR[size]) / (double) turns(size, 999);
        this.gate = gate; seed = o.seed; spin = (seed & 1) == 0 ? 1 : -1; this.theme = theme; this.track = track;
    }

    /** Por tamaño: radio mínimo y máximo, desnivel por vuelta, vueltas como mucho y radio del fondo si se dan todas; AWAY es lo que se separa del borde del pueblo. */
    private static final int[][] RADIUS = {{80, 110}, {150, 200}, {258, 298}};
    private static final int[] BENCH = {9, 9, 10}, AWAY = {225, 260, 380}, TURNS = {6, 9, 13}, FLOOR = {32, 56, 88};

    /** Vueltas que caben por encima del fondo permitido. */
    private static int turns(int size, int room) { return Math.min(TURNS[size], room / BENCH[size]); }

    /** ¿La ocupa un grupo hostil? Si no, hay infectados. */
    public boolean bandits() { return new Rand(seed ^ 0xBA4D).chance(FCConfig.MINE_BANDITS.get()); }

    public int depth() { return turns * bench; }

    /** Lo más lejos del centro que puede llegar el borde. */
    public int reach() { return (int) Math.ceil(R * WIDE) + 2; }

    /** Distancia al centro con el contorno ya irregular. */
    public double rim(int px, int pz) {
        double dx = px - x, dz = pz - z, d = Math.hypot(dx, dz);
        if (d < 1) return d;
        // redondo hacia la entrada, para que camino y casetas siempre queden fuera
        double wide = 1 + (Noise.n2(seed ^ 0x11, dx / d * 1.6 + 7, dz / d * 1.6 + 7) - .5) * .2 * (1 - Math.max(0, (dx * gate.getStepX() + dz * gate.getStepZ()) / d));
        return d * wide + (Noise.fbm(seed ^ 0x12, px / 9.0, pz / 9.0) - .5) * Math.min(2.4, d / 8);
    }

    /** Ruido del fondo: charcos donde es alto y montones de estéril donde es bajo. */
    public double bed(int px, int pz) { double k = size == 0 ? 7 : size == 1 ? 11 : 15; return Noise.fbm(seed ^ 13, px / k, pz / k); }

    /** Parte de vuelta recorrida desde la entrada, en [0,1). */
    public double turn(int px, int pz) {
        double a = Math.atan2(pz - z, px - x) - Math.atan2(gate.getStepZ(), gate.getStepX());
        a = a * spin / (2 * Math.PI);
        return a - Math.floor(a);
    }

    /** Vueltas bajadas en esa columna: menos de 0 en el borde, turns en el fondo. */
    public double down(double rim, double turn) { return Math.min(turns, Math.floor((R - rim) / lane - turn) + turn); }

    /** Lo mismo como altura en medios bloques (2*y = cara de bloque entero). El medio escalón ocupa pocos bloques, aunque la vuelta sea larga. */
    public int floor2(double down) {
        if (down < 0) return 2 * g;
        double v = 2 * (g - bench * down), odd = 2 * Math.floor(v / 2) + 1, wide = Math.min(.5, 3.5 * bench / (Math.PI * (R - down * lane)));
        return Math.abs(v - odd) <= wide ? (int) odd : 2 * (int) Math.round(v / 2);
    }

    /** Ancho del derrubio al pie de cada pared; en las rampas estrechas, el mínimo. */
    public double talus(int px, int pz) { return lane < 11 ? 1 : 1 + 2.4 * Math.max(0, Noise.n2(seed ^ 14, px / 8.0, pz / 8.0) * 1.6 - .6); }

    /** Suelo de verdad en medios bloques, con el derrubio de las paredes y los montones de estéril; r y n son los de rim y down (n < 0 = borde). */
    public int ground2(int px, int pz, double r, double n) {
        if (n < 0) return 2 * g;
        int f = floor2(n);
        if (n < turns) { // pie de talud: la pared no cae a plomo hasta la rampa
            double u = R - r - n * lane, wide = talus(px, pz);
            if (u < 1) f += bench + (int) (Rand.at(seed ^ 1, px, pz) * 3); else if (u < wide) f += Math.max(2, (int) (bench * .9 * (wide - u) / wide) + (int) (Rand.at(seed ^ 1, px, pz) * 2)); else if (u < wide + .8 && Rand.at(seed ^ 1, px, pz) < .4) f += 2;
            return Math.min(f, 2 * g);
        }
        if (size > 0 && r < R - turns * lane - 4) { // montones de estéril en el fondo
            double v = bed(px, pz);
            if (v < .33) f += (int) ((.33 - v) * 44 * Math.min(1, (R - turns * lane - 4 - r) / 6));
        }
        return f;
    }

    /** Hasta qué radio es llano el borde: más ancho junto a la entrada, donde están las casetas. */
    public double yard(int px, int pz) { double d = Math.max(1, Math.hypot(px - x, pz - z)); return R + 6 + 13 * Math.max(0, Math.min(1, ((px - x) * gate.getStepX() + (pz - z) * gate.getStepZ()) / d * 1.6 - .1)); }

    /** Casetas, máquinas y galería, ya giradas y en su sitio. */
    public List<Pit.Item> items() {
        List<Pit.Item> l = items;
        if (l == null) items = l = Pit.items(this);
        return l;
    }

    /** Trampas de TNT escondidas. */
    public List<Traps.Trap> traps() {
        List<Traps.Trap> l = traps;
        if (l == null) traps = l = Traps.of(this);
        return l;
    }

    /** Las trampas si ya están pensadas; vacía si no. Para el hilo del servidor. */
    public List<Traps.Trap> trapsKnown() { List<Traps.Trap> l = traps; return l == null ? List.of() : l; }

    /** En el borde, junto al camino, mirando al cráter. */
    public BlockPos arrival() { return new BlockPos(x + gate.getStepX() * (R + 9), g + 1, z + gate.getStepZ() * (R + 9)); }

    public int yaw() { return (int) gate.getOpposite().toYRot(); }

    /* ---------- dónde ---------- */

    private record Try(int x, int z, int size, int R, long seed, double v) {}

    private static boolean lucky(Site s) { return com.fallencities.Struct.MINE.on() && new Rand(s.seed() ^ 0x417D).chance(FCConfig.MINE_CHANCE.get()); }

    /** El mayor tamaño que se intenta. Los más grandes caben en menos sitios, así que se piden más de los que salen. */
    private static int wanted(Site s) { double d = new Rand(s.seed() ^ 0x417F).d(); return d < .8 ? 2 : d < .95 ? 1 : 0; }

    /** Por qué se han descartado sitios: terreno, altura, vía u otra estructura, carretera, sin salida del pueblo, camino con puente o cruzado; seis cuentas por tamaño. Para las órdenes de prueba. */
    public static final java.util.concurrent.atomic.AtomicIntegerArray WHY = new java.util.concurrent.atomic.AtomicIntegerArray(18);

    /** Tiempo de puntuar el terreno; lo leen las pruebas de src/dev. */
    public static final java.util.concurrent.atomic.LongAdder NANOS = new java.util.concurrent.atomic.LongAdder();

    /** Una mina como mucho por pueblo, donde quepa; si no cabe del tamaño pedido, se prueba más pequeña. Solo mira el terreno hasta tener candidatos; después, el pueblo y sus carreteras. */
    private static Quarry find(WorldPlan w, Site s) {
        if (!lucky(s)) return null;
        Rand all = new Rand(s.seed() ^ 0x417E);
        for (int size = wanted(s); size >= 0; size--) {
            Rand r = all.fork(size);
            long t0 = System.nanoTime();
            List<Try> l = new ArrayList<>();
            for (int c = 0; c < new int[]{200, 260, 600}[size]; c++) {
                int R = r.i(RADIUS[size][0], RADIUS[size][1]), ring = (int) Math.ceil(R * WIDE);
                // en el hueco entre dos avenidas, que es por donde salen las carreteras largas: a, hacia donde sale el camino; b, a un lado
                int near = R + 44 + R / 24, a = r.i(near, s.R() + AWAY[size]), b = r.i(near, near + s.R()), q = r.i(8);
                if ((q & 1) != 0) a = -a;
                if ((q & 2) != 0) b = -b;
                int x = s.cx() + ((q & 4) != 0 ? b : a), z = s.cz() + ((q & 4) != 0 ? a : b);
                long seed = r.next();
                if (Math.hypot(a, b) < ring + s.R() * 1.12 + 30 || !inside(w, s, x, z, ring + APRON)) continue;
                double v = rough(w.t, x, z, R);
                if (v < 17) l.add(new Try(x, z, size, R, seed, v));
            }
            l.sort(Comparator.comparingDouble(Try::v));
            NANOS.add(System.nanoTime() - t0);
            if (l.isEmpty()) { WHY.incrementAndGet(size * 6); continue; }
            City city = w.cityAt(s);
            for (Try o : l.subList(0, Math.min(size == 2 ? 600 : 40, l.size()))) { Quarry k = fit(w, city, o); if (k != null) return k; }
        }
        return null;
    }

    /** Dentro de su celda: así nunca toca otra ciudad ni la mina de otro pueblo. */
    private static boolean inside(WorldPlan w, Site s, int x, int z, int m) {
        int a = s.gx() * w.spacing, b = s.gz() * w.spacing;
        return x - m >= a && z - m >= b && x + m < a + w.spacing && z + m < b + w.spacing;
    }

    /** La mina en ese sitio, con su camino; null si pisaría algo o no se llega. */
    private static Quarry fit(WorldPlan w, City city, Try o) {
        int mid = level(w.t, city, o.x, o.z, o.R), g = Math.max(mid, w.t.sea + 3), low = Math.max(DEEPEST, w.gen.getMinY() + 16), turns = turns(o.size, g - low), out = (int) Math.ceil(o.R * WIDE);
        if (mid < w.t.sea || turns < TURNS[o.size] * 2 / 3) { WHY.incrementAndGet(o.size * 6 + 1); return null; }
        if (w.railBlocks(o.x, o.z, out + 40) || w.plants.near(o.x, o.z, out + APRON + 40) || w.landmarks.near(o.x, o.z, out + APRON + 10)) { WHY.incrementAndGet(o.size * 6 + 2); return null; }
        Theme theme = Terrain.theme(w.t.biome(o.x, g, o.z));
        List<Road> roads = w.wayRoads(o.x, o.z, out + APRON);
        int why = 3;
        for (int k = 0; k < 2; k++) {
            boolean ax = (k == 0) == (Math.abs(o.x - city.cx) < Math.abs(o.z - city.cz)); // primero, la entrada por el lado menos alejado: el camino llega de costado
            Direction in = ax ? Direction.fromAxisAndDirection(Direction.Axis.X, o.x < city.cx ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE)
                    : Direction.fromAxisAndDirection(Direction.Axis.Z, o.z < city.cz ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
            Quarry q = new Quarry(o, g, turns, in, theme, null);
            if (!q.free(w, roads)) continue;
            int tx = o.x + in.getStepX() * (o.R + 7), tz = o.z + in.getStepZ() * (o.R + 7);
            for (Direction e : new Direction[]{ax ? o.z > city.cz ? Direction.SOUTH : Direction.NORTH : o.x > city.cx ? Direction.EAST : Direction.WEST, in.getOpposite()}) {
                int[] from = exit(city, e, tx, tz);
                if (from == null) { why = Math.max(why, 4); continue; }
                Road t = Road.spur(w.t, city, from, new int[]{tx, tz, g, in.getStepX(), in.getStepZ()}, Rand.mix(o.seed));
                if (!q.open(t, roads)) { why = 5; continue; }
                for (int i = 24; i < t.n; i++) t.quality[i] = (byte) (i < 40 ? 2 : 3);
                return new Quarry(o, g, turns, in, theme, t);
            }
        }
        WHY.incrementAndGet(o.size * 6 + why);
        return null;
    }

    /** Cruce de borde del que sale el camino. City.exit solo mira de cerca, así que para minas apartadas se le pregunta por un punto intermedio. */
    static int[] exit(City c, Direction e, int tx, int tz) {
        int far = (tx - c.cx) * e.getStepX() + (tz - c.cz) * e.getStepZ();
        int[] r = null;
        for (int q = 40; q <= 220 && r == null; q += 60) {
            int back = Math.max(0, far - c.R - q);
            r = c.exit(e.getStepX(), e.getStepZ(), tx - e.getStepX() * back, tz - e.getStepZ() * back);
        }
        return r;
    }

    /** ¿Se puede ir por ese camino? Sin puentes ni túneles, sin rozar el cráter y sin cruzarse con las carreteras. */
    private boolean open(Road t, List<Road> roads) {
        for (int i = 0; i < t.n; i++) if (t.mode[i] != City.ROAD || i < t.n - 9 && rim((int) t.x[i], (int) t.z[i]) < R + 9) return false;
        for (Road o : roads) for (int i = 0; i < o.n; i += 6) for (int k = 8; k < t.n; k += 6) if (Math.hypot(o.x[i] - t.x[k], o.z[i] - t.z[k]) < 20) return false;
        return true;
    }

    /** Lo que habrá que rebajar o rellenar junto al borde, en bloques de media; 99 si no vale. Un río que lo cruce se rellena: las paredes quedan macizas. */
    private static double rough(Terrain t, int x, int z, int R) {
        int wet = 0, n = R < 130 ? 16 : 28, sea = t.sea, max = (int) (n * 3 * (R < 130 ? .1 : .2));
        int[] h = new int[n * 2];
        for (int k = 0; k < n * 3; k++) {
            double a = (k % n + k / n * .33) * 2 * Math.PI / n, q = k < n ? R * 1.03 : k < 2 * n ? R + 38 : R * .6;
            int y = t.near(x + (int) (Math.cos(a) * q), z + (int) (Math.sin(a) * q));
            if (y < sea - 1 && ++wet > max) return 98;
            if (k < 2 * n) h[k] = Math.max(y, sea - 1);
        }
        Arrays.sort(h);
        int mid = h[n], far = 0;
        double sum = 0;
        for (int y : h) { int d = Math.abs(y - mid); sum += d; if (d > (y > mid ? 38 : 26)) far++; }
        return far > n / 5 ? 99 : sum / (2 * n) + wet * 6. / n;
    }

    /** Altura mediana del borde, con lo que el pueblo haya movido el terreno. */
    private static int level(Terrain t, City c, int x, int z, int R) {
        double[] h = new double[24];
        for (int k = 0; k < 24; k++) { double a = k * Math.PI / 12; int px = x + (int) (Math.cos(a) * (R + 4)), pz = z + (int) (Math.sin(a) * (R + 4)); h[k] = t.at(px, pz) + c.shift(px, pz); }
        Arrays.sort(h);
        return (int) Math.round(h[11]);
    }

    /** ¿Lejos de carreteras, de sus parcelas y de los pilares del teleférico? Mide desde el contorno de verdad. */
    private boolean free(WorldPlan w, List<Road> roads) {
        for (Road q : roads) {
            for (int i = 0; i < q.n; i += 4) if (rim((int) q.x[i], (int) q.z[i]) < R + 42) return false;
            for (Lot l : q.lots) if (rim((l.x0 + l.x1) / 2, (l.z0 + l.z1) / 2) < R + 58) return false;
        }
        Cable c = w.cableNear(x, z);
        if (c != null) for (int[] p : c.p) if (rim(p[0], p[1]) < R + 36) return false;
        return true;
    }

    /** Todas las minas del mundo, una por celda de ciudad. */
    public static final class Map {
        private final WorldPlan w;
        private final Memo<Quarry> all;

        Map(WorldPlan w) { this.w = w; all = new Memo<>(k -> { Site s = w.siteAt(Memo.a(k), Memo.b(k)); return s == null || s.mega() ? null : find(w, s); }); }

        /** Lo más lejos del centro de un pueblo de radio town, en X o en Z, que puede llegar una mina de hasta ese tamaño. */
        private static int far(int town, int size) { int R = RADIUS[size][1]; return Math.max(town + AWAY[size], R + 44 + R / 24 + town) + (int) (R * WIDE) + 3 + APRON + 12; }

        /** Minas cuyo borde está a m bloques o menos. Casi siempre se resuelve comparando distancias. */
        public List<Quarry> near(int x, int z, int m) { return near(x, z, m, 0, true); }

        /** ¿Puede haber una a menos de m? Sin situarla: basta con que su pueblo la tenga cerca. */
        boolean spotNear(int x, int z, int m) {
            int a = w.spacing, q = far(FCConfig.TOWN_MAX.get(), 2) + m;
            for (int j = Math.floorDiv(z - q, a); j <= Math.floorDiv(z + q, a); j++) for (int i = Math.floorDiv(x - q, a); i <= Math.floorDiv(x + q, a); i++) {
                Site s = w.siteAt(i, j);
                if (s != null && !s.mega() && lucky(s) && Math.hypot(x - s.cx(), z - s.cz()) <= far(s.R(), wanted(s)) + m) return true;
            }
            return false;
        }

        /** Lo mismo desde el hilo del servidor: no planea nada. Si falta algo por saber, lo encarga y devuelve null. */
        public List<Quarry> known(int x, int z, int m) { return near(x, z, m, 0, false); }

        /** Minas cuyo camino puede pasar a menos de m: el camino queda siempre entre la mina y su pueblo. */
        List<Quarry> tracks(int x, int z, int m) { return near(x, z, m, 260, true); }

        private List<Quarry> near(int x, int z, int m, int way, boolean wait) {
            List<Quarry> l = null;
            boolean miss = false;
            int a = w.spacing, q = far(FCConfig.TOWN_MAX.get(), 2) + m;
            for (int j = Math.floorDiv(z - q, a); j <= Math.floorDiv(z + q, a); j++) for (int i = Math.floorDiv(x - q, a); i <= Math.floorDiv(x + q, a); i++) {
                if (!wait && !w.sited(i, j)) { miss = true; continue; }
                Site s = w.siteAt(i, j);
                if (s == null || s.mega() || Math.max(Math.abs(x - s.cx()), Math.abs(z - s.cz())) > far(s.R(), 2) + m || !lucky(s) || Math.max(Math.abs(x - s.cx()), Math.abs(z - s.cz())) > far(s.R(), wanted(s)) + m) continue;
                if (!wait && !all.ready(Memo.key(i, j))) { ask(Memo.key(i, j)); miss = true; continue; }
                Quarry k = all.get(Memo.key(i, j));
                if (k != null && Math.max(Math.abs(x - k.x), Math.abs(z - k.z)) <= k.reach() + APRON + 12 + m + way) { if (l == null) l = new ArrayList<>(1); l.add(k); }
            }
            return miss ? null : l == null ? List.of() : l;
        }

        private final java.util.Set<Long> asked = java.util.concurrent.ConcurrentHashMap.newKeySet();
        private java.util.concurrent.CompletableFuture<Void> line = java.util.concurrent.CompletableFuture.completedFuture(null);

        /** Encarga una mina en segundo plano. De una en una y con la cola corta: cada una puede planear un pueblo, y los hilos también hacen falta para generar el mundo. */
        private synchronized void ask(long k) {
            if (asked.size() >= 16 || !asked.add(k)) return;
            line = line.thenRunAsync(() -> {
                try { all.get(k); } catch (Throwable e) { com.fallencities.FallenCities.LOG.warn("[FallenCities] no se pudo planear una mina", e); } finally { asked.remove(k); }
            }, net.minecraft.Util.backgroundExecutor());
        }

        /** La mina de esa celda, o null. Puede planear el pueblo y sus carreteras. */
        public Quarry at(int gx, int gz) { return all.get(Memo.key(gx, gz)); }

        /** Minas a m bloques o menos entre las ya situadas, sin calcular ni encargar nada. */
        public List<Quarry> placed(int x, int z, int m) {
            List<Quarry> l = null;
            int a = w.spacing, q = far(FCConfig.TOWN_MAX.get(), 2) + m;
            for (int j = Math.floorDiv(z - q, a); j <= Math.floorDiv(z + q, a); j++) for (int i = Math.floorDiv(x - q, a); i <= Math.floorDiv(x + q, a); i++) {
                Quarry k = all.peek(Memo.key(i, j));
                if (k != null && Math.max(Math.abs(x - k.x), Math.abs(z - k.z)) <= k.reach() + m) { if (l == null) l = new ArrayList<>(1); l.add(k); }
            }
            return l == null ? List.of() : l;
        }

        /** Ni aldeas encima ni galerías de otras estructuras asomando por las paredes: las más anchas se alejan unos 130 bloques de donde empiezan. */
        public boolean keepsOut(int x, int z) { return !near(x, z, 90).isEmpty(); }

        public Quarry nearest(int x, int z, int rings) {
            return Bunkers.nearest(x, z, rings, w.spacing, k -> { Site s = w.siteAt(Memo.a(k), Memo.b(k)); return s == null || s.mega() || !lucky(s) ? Double.NaN : Math.max(0, Math.hypot(x - s.cx(), z - s.cz()) - far(s.R(), wanted(s))); }, all::get, q -> Math.hypot(x - q.x, z - q.z));
        }
    }
}
