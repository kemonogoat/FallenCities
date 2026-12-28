package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.FallenCities;
import com.fallencities.util.Memo;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Todo lo planeado en el mundo. Se calcula bajo demanda y es función pura de la semilla y el terreno. */
public final class WorldPlan {
    private static volatile WorldPlan cur;
    private static volatile ChunkGenerator other;

    public final ChunkGenerator gen;
    public final Terrain t;
    public final long seed;
    public final int spacing;
    private final Memo<Site> sites = new Memo<>(this::site);
    private final Memo<City> cities = new Memo<>(this::city);
    private final Memo<Road> roads = new Memo<>(this::road);
    /** Puentes gigantes, con la misma clave que las carreteras a las que sustituyen. */
    final Memo<Strait.Link> bridges = new Memo<>(k -> Strait.link(this, k));
    private final Memo<Terminal[]> lines = new Memo<>(this::lines);
    private final Memo<Terminal> terminals = new Memo<>(k -> this.lines.get(Memo.key(Memo.a(k) >> 1, Memo.b(k) >> 1))[(Memo.a(k) & 1) + 2 * (Memo.b(k) & 1)]);
    private final Memo<Rail> rails = new Memo<>(k -> { Terminal h = this.terminals.get(k); return h == null ? null : new Rail(this, h, this.cities.get(k)); });
    private final Memo<Cable> cables = new Memo<>(this::cable);
    private final Memo<Mast> spots = new Memo<>(k -> Mast.spot(this, Memo.a(k), Memo.b(k))), masts = new Memo<>(k -> { Mast m = spots.get(k); return m != null && !this.plants.near(m.x(), m.z(), Mast.REACH) && !this.secret(m.x(), m.z(), Mast.REACH) && m.clear(this) ? m : null; });
    /** Centrales nucleares. */
    public final Plants plants = new Plants(this);
    private final Memo<Convoy> lost = new Memo<>(k -> Convoy.spot(this, Memo.a(k), Memo.b(k))), convoys = new Memo<>(k -> { Convoy c = lost.get(k); return c != null && !this.plants.near(c.x, c.z, Convoy.REACH) && !this.secret(c.x, c.z, Convoy.REACH) && c.clear(this) ? c : null; });
    public final Bunkers bunkers = new Bunkers(this);
    public final Mineshafts mineshafts = new Mineshafts(this);
    public final Quarry.Map quarries = new Quarry.Map(this);
    /** Represas, y líneas de alta tensión desde las centrales hasta las ciudades. */
    /** Aeropuertos, puertos, bases militares, plataformas, campamentos… */
    public final Landmarks landmarks = new Landmarks(this);
    /** Carreteras que llegan hasta ellas. */
    public final Access access = new Access(this);
    public final Grid grid = new Grid(this);
    /** Tuberías entre plantas industriales: las últimas, solo consultan a lo demás. */
    public final Pipeline pipes = new Pipeline(this);
    /** Casas de campo aisladas. */
    public final Farms farms = new Farms(this);
    private volatile Tokyo tokyo;
    private volatile boolean tokyoDone;

    /** La única Tokio-3 del mundo, o null si está apagada. Solo mira el terreno. */
    public Tokyo tokyo() {
        if (!tokyoDone) synchronized (terminals) { if (!tokyoDone) { tokyo = Tokyo.find(this); tokyoDone = true; } }
        return tokyo;
    }

    /** Tokio-3 solo si ya se ha calculado: para el hilo del servidor. */
    public Tokyo tokyoKnown() { return tokyoDone ? tokyo : null; }

    /** ¿Algo de radio m en (x,z) pisaría Tokio-3? */
    boolean tokyoNear(int x, int z, int m) { Tokyo k = tokyo(); return k != null && k.near(x, z, m); }

    /** Primera altura en la que ya no se puede construir. */
    public final int roof;

    private WorldPlan(ServerLevel l) {
        gen = l.getChunkSource().getGenerator();
        seed = l.getSeed() ^ 0xFA11E4C171E5L;
        t = new Terrain(gen, l.getChunkSource().randomState(), l);
        spacing = FCConfig.SPACING.get();
        roof = l.getMaxBuildHeight();
    }

    /** Plan del mundo superior si este generador es el suyo; null en otras dimensiones. */
    public static WorldPlan of(ChunkGenerator g) {
        WorldPlan p = cur;
        if (p != null && p.gen == g) return p;
        if (g == other) return null;
        MinecraftServer s = ServerLifecycleHooks.getCurrentServer();
        ServerLevel l = s == null ? null : s.overworld();
        if (l == null) return null;
        if (l.getChunkSource().getGenerator() != g) { other = g; return null; }
        synchronized (WorldPlan.class) {
            if (cur == null || cur.gen != g) cur = new WorldPlan(l);
            return cur;
        }
    }

    public static WorldPlan of(ServerLevel l) { return of(l.getChunkSource().getGenerator()); }

    /** El del mundo superior en marcha, o null si aún no lo hay. */
    public static WorldPlan current() {
        WorldPlan p = cur;
        if (p != null) return p;
        MinecraftServer s = ServerLifecycleHooks.getCurrentServer();
        ServerLevel l = s == null ? null : s.overworld();
        return l == null ? null : of(l);
    }

    /** Plan al que pertenece ese reparto de estructuras; null si es de otra dimensión. */
    public static WorldPlan of(net.minecraft.world.level.chunk.ChunkGeneratorStructureState st) {
        MinecraftServer s = ServerLifecycleHooks.getCurrentServer();
        ServerLevel l = s == null ? null : s.overworld();
        return l == null || l.getChunkSource().getGeneratorState() != st ? null : of(l);
    }

    private static boolean serverThread() { MinecraftServer s = ServerLifecycleHooks.getCurrentServer(); return s != null && s.isSameThread(); }

    public static void clear() { cur = null; other = null; Pool.clear(); Lot.clear(); Rift.clear(); Overgrowth.clear(); com.fallencities.build.Mobs.clear(); }

    /* ---------- ciudades ---------- */

    /** Busca en la celda el sitio más llano y seco; si todo es montaña o mar, no hay ciudad. */
    private Site site(long k) {
        int gx = Memo.a(k), gz = Memo.b(k);
        Rand r = new Rand(Rand.hash(seed, gx, gz));
        if (!r.chance(FCConfig.CHANCE.get())) return null;
        boolean mega = r.chance(FCConfig.MEGA.get()), town = com.fallencities.Struct.TOWN.on();
        if (mega ? !com.fallencities.Struct.METROPOLIS.on() : !town) return null;
        // en terreno difícil se va probando con ciudades más pequeñas, hasta quedarse en pueblo
        for (int q = 0; q < 5; q++) {
            boolean big = mega && q < 3;
            if (!big && !town) return null;
            int lo = big ? FCConfig.MIN_RADIUS.get() : FCConfig.TOWN_MIN.get(), hi = Math.max(lo, big ? FCConfig.MAX_RADIUS.get() : FCConfig.TOWN_MAX.get());
            int want = big ? (int) (r.i(lo, hi) * (1 - q * .12)) : r.i(lo, hi), bx = 0, bz = 0;
            // las ciudades de celdas vecinas nunca se tocan, y entre sus bordes queda campo: al menos un quinto de la separación
            double top = big ? 17 + q * 3 : 12, edge = Math.min(.48, (City.half(want) + City.BLEND + 24.0) / spacing + .1), best = 1e9;
            for (int c = 0; c < 28; c++) {
                int x = (int) ((gx + r.d(edge, 1 - edge)) * spacing), z = (int) ((gz + r.d(edge, 1 - edge)) * spacing);
                if (tokyoNear(x, z, City.half(want) + City.BLEND)) continue;
                double s = score(x, z, want, Math.min(best, top));
                if (s < best) { best = s; bx = x; bz = z; }
            }
            if (best < top) return new Site(gx, gz, bx, bz, want, big, r.next(), big && Pripyat.lucky(seed, gx, gz));
            if (!mega && q > 0) break;
        }
        return null;
    }

    /** Los 61 puntos de la malla en que se mira el terreno de una ciudad, salteados para que un mal sitio se descubra pronto. */
    private static final int[][] GRID = java.util.stream.IntStream.range(0, 81).map(k -> k * 31 % 81).mapToObj(k -> new int[]{k % 9 - 4, k / 9 - 4}).filter(p -> p[0] * p[0] + p[1] * p[1] <= 18).toArray(int[][]::new);

    /** Rugosidad media en bloques más castigo por agua. Si va a pasar de top da un número cualquiera desde ahí, sin mirarlo entero. */
    private double score(int x, int z, int R, double top) {
        double[] h = new double[GRID.length];
        int n = 0, wet = 0;
        for (int[] p : GRID) {
            int y = t.near(x + p[0] * R / 4, z + p[1] * R / 4);
            if (y < t.sea - 1) wet++;
            h[n++] = Math.max(y, t.sea);
            if (n % 8 == 0 && least(h, n, wet) > top + 1e-6) return 1e9;
        }
        Arrays.sort(h, 0, n);
        double m = h[n / 2], s = 0;
        for (int i = 0; i < n; i++) s += Math.min(40, Math.abs(h[i] - m));
        // el centro manda: si está en agua honda o en un cerro, la ciudad no puede crecer desde él
        s += rough(x, z, R, m) * n;
        return s / n + (wet > n * .36 ? 100 : wet * 45.0 / n);
    }

    /** Lo menos que puede acabar dando score con lo ya mirado: entre dos alturas, su diferencia hay que pagarla esté donde esté la mediana. */
    private static double least(double[] h, int n, int wet) {
        double[] a = Arrays.copyOf(h, n);
        Arrays.sort(a);
        double s = 0;
        for (int i = 0; i < n / 2; i++) s += Math.min(40, a[n - 1 - i] - a[i]);
        return s / GRID.length + (wet > GRID.length * .36 ? 100 : wet * 45.0 / GRID.length);
    }

    private double rough(int x, int z, int R, double m) {
        int bad = 0, q = Math.min(R / 4, 110);
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) { int y = t.near(x + i * q, z + j * q); if (y < t.sea - 7 || y > m + 13) bad++; }
        return bad * 2.2;
    }

    private City city(long k) {
        Site s = sites.get(k);
        if (s == null) return null;
        long a = System.nanoTime();
        City c = new City(s.pripyat() ? Pripyat.NAME : Names.city(seed, s.gx(), s.gz()), s.seed(), s.cx(), s.cz(), s.R(), s.mega(), s.pripyat(), t);
        FallenCities.LOG.info("[FallenCities] {} planeada en {} {} (radio {}, {} parcelas) en {} ms", c.name, c.cx, c.cz, c.R, c.lots.size(), (System.nanoTime() - a) / 1_000_000);
        return c;
    }

    public Site siteAt(int gx, int gz) { return sites.get(Memo.key(gx, gz)); }

    public City cityAt(Site s) { return s == null ? null : cities.get(Memo.key(s.gx(), s.gz())); }

    /** Ciudad cuyo recinto toca el punto con margen m. */
    public City cityNear(int x, int z, int m) {
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing);
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
            Site s = siteAt(gx + i, gz + j);
            if (s != null && Math.abs(x - s.cx()) <= City.half(s.R()) + m && Math.abs(z - s.cz()) <= City.half(s.R()) + m) return cityAt(s);
        }
        return null;
    }

    private final java.util.Set<Long> asked = java.util.concurrent.ConcurrentHashMap.newKeySet(), askedSites = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Para el hilo del servidor: si la ciudad aún no está planeada (p. ej. tras reiniciar) la encarga en segundo plano y devuelve null. */
    public City cityReady(int x, int z, int m) {
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing);
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
            long k = Memo.key(gx + i, gz + j);
            if (!sites.ready(k)) { later(Memo.key(gx, gz), false); return null; }
            Site s = sites.peek(k);
            if (s == null || Math.abs(x - s.cx()) > City.half(s.R()) + m || Math.abs(z - s.cz()) > City.half(s.R()) + m) continue;
            if (!cities.ready(k)) { later(k, true); return null; }
            return cities.peek(k);
        }
        return null;
    }

    /** ¿Se sabe ya si aquí hay ciudad? Distingue "no hay" de "aún no está planeada". */
    public boolean known(int x, int z, int m) {
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing);
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
            long k = Memo.key(gx + i, gz + j);
            if (!sites.ready(k)) return false;
            Site s = sites.peek(k);
            if (s != null && Math.abs(x - s.cx()) <= City.half(s.R()) + m && Math.abs(z - s.cz()) <= City.half(s.R()) + m) return cities.ready(k);
        }
        return true;
    }

    /** Encarga una sola vez los sitios de alrededor de la celda o la ciudad entera; lo que falla no se vuelve a pedir. */
    private void later(long k, boolean whole) {
        java.util.Set<Long> set = whole ? asked : askedSites;
        if (!set.add(k)) return;
        net.minecraft.Util.backgroundExecutor().execute(() -> {
            try {
                int gx = Memo.a(k), gz = Memo.b(k);
                if (whole) cities.get(k);
                else for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) siteAt(gx + i, gz + j);
                set.remove(k);
            } catch (Throwable e) { FallenCities.LOG.warn("[FallenCities] no se pudo planear una ciudad", e); }
        });
    }

    /** Desde el hilo del servidor: ¿se sabe ya si esa celda tiene ciudad? Si no, lo encarga. */
    boolean sited(int gx, int gz) {
        if (sites.ready(Memo.key(gx, gz))) return true;
        later(Memo.key(gx, gz), false);
        return false;
    }

    /** ¿Toca una mina el cuadrado de medio lado half centrado ahí? En el hilo del servidor contesta con lo ya planeado y encarga lo demás. */
    public boolean pitKnown(int x, int z, int half) {
        List<Quarry> l = far(x, z, 4000) ? quarries.placed(x, z, half) : serverThread() ? quarries.known(x, z, half) : quarries.near(x, z, half);
        if (l != null) for (Quarry q : l) if (Math.hypot(Math.max(0, Math.abs(x - q.x) - half), Math.max(0, Math.abs(z - q.z) - half)) <= q.reach() + 16) return true;
        return false;
    }

    /** ¿Hay una estructura grande con recinto (aeropuerto, base, central...) a menos de m? En el hilo del servidor contesta con lo ya situado y encarga lo demás. */
    public boolean bigKnown(int x, int z, int m) {
        if (tokyoNear(x, z, m)) return true;
        if (serverThread() || far(x, z, 4000)) return landmarks.known(x, z, m) | plants.known(x, z, m);
        return landmarks.near(x, z, m) || plants.near(x, z, m);
    }

    /** Hasta dónde se le sitúan las estaciones: son los destinos de sus líneas. */
    private static final int STATIONS = 8000;
    /** Dónde está cada jugador (x, z), para los hilos de otros mods. */
    public static volatile int[] players = {};

    /**
     * ¿Es el trazado de otro mod preguntando por un sitio a más de m de todos los jugadores? Mira a decenas de miles de bloques, y situar allí minas, carreteras
     * y recintos lo tenía minutos sin poner una vía. Lejos se le contesta solo con lo ya situado. La generación del mundo va por otros hilos y no cambia.
     */
    private static boolean far(int x, int z, int m) {
        if (!Thread.currentThread().getName().startsWith("railway")) return false;
        int[] p = players;
        if (p.length == 0) return Math.max(Math.abs(x), Math.abs(z)) > m;
        for (int i = 0; i < p.length; i += 2) if (Math.max(Math.abs(x - p[i]), Math.abs(z - p[i + 1])) <= m) return false;
        return true;
    }

    /** ¿Está el punto dentro de una ciudad, una mina u otra estructura grande, lejos de nuestras propias vías de salida? Para un chunk recién generado: ya se sabe todo. */
    public boolean enclosed(int x, int z) {
        if (!inCityKnown(x, z, -12) && !bigKnown(x, z, 14) && quarries.placed(x, z, 8).isEmpty() && farms.near(x, z, 40) == null) return false;
        return railsNear(x, z, 26).isEmpty();
    }

    private final java.util.Set<Object> asking = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Encarga un sitio en segundo plano, con la cola corta: los hilos también hacen falta para generar el mundo. */
    void ask(Memo<?> m, long k) {
        if (!serverThread()) return;
        Object o = java.util.List.of(System.identityHashCode(m), k);
        if (asking.size() >= 24 || !asking.add(o)) return;
        net.minecraft.Util.backgroundExecutor().execute(() -> {
            try { m.get(k); } catch (Throwable e) { com.fallencities.FallenCities.LOG.warn("[FallenCities] no se pudo situar una estructura", e); } finally { asking.remove(o); }
        });
    }

    /** ¿Está el punto dentro del contorno? Barato: no planea la ciudad. */
    public boolean inCity(int x, int z, int m) {
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing);
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
            Site s = siteAt(gx + i, gz + j);
            if (s != null && Math.hypot(x - s.cx(), z - s.cz()) <= s.R() * 1.12 + m) return true;
        }
        return false;
    }

    /** ¿Reserva ese punto una mina? En el hilo del servidor, solo con las que ya estén situadas. */
    public boolean mineKnown(int x, int z) { return serverThread() || far(x, z, 4000) ? !quarries.placed(x, z, 162).isEmpty() : quarries.keepsOut(x, z); }

    /** Como inCity, pero en el hilo del servidor no calcula nada: contesta con lo que ya se sepa y encarga lo demás. */
    public boolean inCityKnown(int x, int z, int m) {
        boolean away = far(x, z, STATIONS);
        if (!away && !serverThread()) return inCity(x, z, m);
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing);
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) if (!sites.ready(Memo.key(gx + i, gz + j))) { if (!away) later(Memo.key(gx, gz), false); return false; }
        return inCity(x, z, m);
    }

    public enum Kind { ANY, TOWN, METROPOLIS }

    public Site nearest(int x, int z, int rings) { return nearest(x, z, rings, Kind.ANY); }

    /** La más cercana, por anillos de celdas. Puntúa el terreno de cada celda nueva y puede tardar segundos: fuera del hilo del servidor. */
    public Site nearest(int x, int z, int rings, Kind kind) {
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing), ox = x - gx * spacing, oz = z - gz * spacing;
        int edge = Math.min(Math.min(ox, spacing - ox), Math.min(oz, spacing - oz));
        java.util.Comparator<Site> near = java.util.Comparator.comparingDouble(s -> Math.hypot(x - s.cx(), z - s.cz()));
        Site best = null;
        for (int q = 0; q <= rings; q++) {
            List<Long> ring = new ArrayList<>();
            for (int j = -q; j <= q; j++) for (int i = -q; i <= q; i++) if (Math.max(Math.abs(i), Math.abs(j)) == q && (kind != Kind.METROPOLIS || mayBeMega(gx + i, gz + j))) ring.add(Memo.key(gx + i, gz + j));
            Site s = ring.parallelStream().map(sites::get).filter(o -> o != null && (kind == Kind.ANY || o.mega() == (kind == Kind.METROPOLIS))).min(near).orElse(null);
            if (s != null && (best == null || near.compare(s, best) < 0)) best = s;
            // lo que quede en el anillo siguiente está al menos a esta distancia
            if (best != null && Math.hypot(x - best.cx(), z - best.cz()) <= (double) q * spacing + edge) break;
        }
        return best;
    }

    /** Los dos primeros sorteos de site(): descarta celdas sin mirar el terreno. */
    boolean mayBeMega(int gx, int gz) {
        Rand r = new Rand(Rand.hash(seed, gx, gz));
        return com.fallencities.Struct.METROPOLIS.on() && r.chance(FCConfig.CHANCE.get()) && r.chance(FCConfig.MEGA.get());
    }

    /* ---------- carreteras ---------- */

    /** Clave: celda y dirección (0 este, 1 sur). */
    private Road road(long k) {
        int gz = Memo.b(k), a = Memo.a(k), dir = Math.floorMod(a, 3), gx = Math.floorDiv(a, 3);
        Site s = siteAt(gx, gz), o = target(gx, gz, dir);
        if (s == null || o == null) return null;
        Strait.Link gate = bridges.get(k);
        if (gate != null) return gate.front(); // en vez de la carretera directa: una de cada ciudad a su punta del puente
        long t0 = System.nanoTime();
        Road r = Road.build(this, cityAt(s), cityAt(o), Rand.hash(seed ^ 0x0AD, a, gz), dir);
        FallenCities.LOG.info("[FallenCities] carretera {} - {}: {} en {} ms", cityAt(s).name, cityAt(o).name, r == null ? "sin paso" : r.n + " bloques", (System.nanoTime() - t0) / 1_000_000);
        return r;
    }

    /** Ciudades cuyo contorno puede quedar a menos de m. Sin planearlas. */
    List<Site> sitesNear(int x, int z, int m) {
        List<Site> l = new ArrayList<>();
        int q = m + FCConfig.MAX_RADIUS.get() * 12 / 10;
        for (int j = Math.floorDiv(z - q, spacing); j <= Math.floorDiv(z + q, spacing); j++) for (int i = Math.floorDiv(x - q, spacing); i <= Math.floorDiv(x + q, spacing); i++) {
            Site s = siteAt(i, j);
            if (s != null && Math.hypot(x - s.cx(), z - s.cz()) <= s.R() * 1.12 + m) l.add(s);
        }
        return l;
    }

    /** Parejas de ciudades unidas por carretera en las celdas de alrededor: {x, z, x, z}. Sin planear nada. */
    List<int[]> legs(int x, int z) {
        List<int[]> l = new ArrayList<>();
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing);
        for (int j = -2; j <= 1; j++) for (int i = -2; i <= 1; i++) for (int d = 0; d < 2; d++) {
            Site s = siteAt(gx + i, gz + j), o = s == null ? null : target(gx + i, gz + j, d);
            if (o != null) l.add(new int[]{s.cx(), s.cz(), o.cx(), o.cz()});
        }
        return l;
    }

    /** Las dos carreteras de un puente gigante. */
    public Strait.Link bridge(Landmarks.Spot s) { return bridges.get(Memo.key(s.gx, s.gz)); }

    Site target(int gx, int gz, int dir) {
        for (int q = 1; q <= 2; q++) { Site o = siteAt(gx + (dir == 0 ? q : 0), gz + (dir == 1 ? q : 0)); if (o != null) return o; }
        return null;
    }

    /** Carreteras entre ciudades y calles que llevan a las estaciones de tren. */
    public List<Road> roadsNear(int x, int z, int m) {
        List<Road> l = wayRoads(x, z, m);
        for (Quarry q : quarries.tracks(x, z, m)) { if (l.isEmpty()) l = new ArrayList<>(3); l.add(q.track); }
        return l;
    }

    /** Lo mismo sin los caminos de las minas. Es lo que deben mirar las minas y los refugios. */
    List<Road> wayRoads(int x, int z, int m) {
        List<Road> l = mainRoads(x, z, m), a = access.near(x, z, m);
        if (a.isEmpty()) return l;
        if (l.isEmpty()) return new ArrayList<>(a);
        l.addAll(a);
        return l;
    }

    /** Lo mismo sin los accesos a las estructuras grandes. Es lo que deben mirar las centrales y las propias estructuras: los accesos y las minas se colocan después que ellas y preguntarles aquí las haría esperarse entre sí. */
    List<Road> mainRoads(int x, int z, int m) {
        List<Road> l = highways(x, z, m);
        for (Rail r : railsNear(x, z, m)) if (r.street != null) { if (l.isEmpty()) l = new ArrayList<>(3); l.add(r.street); }
        return l;
    }

    List<Road> highways(int x, int z, int m) {
        if (!FCConfig.ROADS.get()) return List.of();
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing);
        List<Road> l = null;
        for (int j = -2; j <= 1; j++) for (int i = -2; i <= 1; i++) for (int d = 0; d < 2; d++) {
            Site s = siteAt(gx + i, gz + j);
            if (s == null) continue;
            Site o = target(gx + i, gz + j, d);
            if (o == null) continue;
            int q = Road.MARGIN + m;
            int past = Math.max(Math.max(Math.min(s.cx(), o.cx()) - x, x - Math.max(s.cx(), o.cx())), Math.max(Math.min(s.cz(), o.cz()) - z, z - Math.max(s.cz(), o.cz()))) - q;
            long k = Memo.key((gx + i) * 3 + d, gz + j);
            if (past > Strait.OFF || past > 0 && bridges.get(k) == null) continue; // las que van a un puente pueden apartarse más
            for (Road r = roads.get(k); r != null; r = r.twin) { if (l == null) l = new ArrayList<>(3); l.add(r); }
        }
        return l == null ? List.of() : l;
    }

    /* ---------- estaciones de tren ---------- */

    /** Parejas de una manzana de 2 x 2 celdas: en horizontal y en vertical; juntas, las dos de un sentido ocupan las cuatro. */
    private static final int[][][] PAIRS = {{{0, 1}, {2, 3}}, {{0, 2}, {1, 3}}};

    /** Las estaciones de una manzana de 2 x 2 celdas: solo la tienen las metrópolis que se pueden unir por vía a otra. */
    private Terminal[] lines(long k) {
        int gx = Memo.a(k) * 2, gz = Memo.b(k) * 2, first = new Rand(Rand.hash(seed ^ 0x2A11, gx, gz)).i(0, 1), top = 0;
        Site[] s = new Site[4];
        for (int i = 0; i < 4; i++) { Site o = siteAt(gx + (i & 1), gz + (i >> 1)); if (o != null && o.mega()) s[i] = o; }
        Terminal[] best = new Terminal[4];
        for (int t = 0; t < 2 && top < 2; t++) {
            Terminal[] out = new Terminal[4];
            int n = 0;
            for (int[] p : PAIRS[(first + t) & 1]) {
                Terminal[] l = s[p[0]] == null || s[p[1]] == null ? null : Terminal.link(this, s[p[0]], s[p[1]]);
                if (l != null) { out[p[0]] = l[0]; out[p[1]] = l[1]; n++; }
            }
            if (n > top) { top = n; best = out; }
        }
        return best;
    }

    /** Dónde va la estación de la celda, si la hay. No planea la ciudad. */
    public Terminal terminalAt(int gx, int gz) { return terminals.get(Memo.key(gx, gz)); }

    /** Lo mismo desde el hilo del servidor: false si aún no se sabe, y entonces lo encarga. */
    public boolean terminalKnown(int gx, int gz) {
        long k = Memo.key(gx, gz);
        if (terminals.ready(k)) return true;
        if (askedTerminals.add(k)) net.minecraft.Util.backgroundExecutor().execute(() -> { try { terminals.get(k); } catch (Throwable e) { FallenCities.LOG.warn("[FallenCities] no se pudo situar una estación", e); } });
        return false;
    }

    /** Sitúa en segundo plano las ciudades y estaciones a r celdas del punto, y las minas más cercanas, para poder contestar luego sin esperar. */
    public void warm(int x, int z, int r) {
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing);
        // una sola tarea: si no, ocuparía todos los hilos que generan el mundo
        net.minecraft.Util.backgroundExecutor().execute(() -> {
            for (int q = 0; q <= r; q++) for (int j = -q; j <= q; j++) for (int i = -q; i <= q; i++) if (Math.max(Math.abs(i), Math.abs(j)) == q) terminalAt(gx + i, gz + j);
            for (int q = 0; q <= Math.min(r, 2); q++) for (int j = -q; j <= q; j++) for (int i = -q; i <= q; i++) if (Math.max(Math.abs(i), Math.abs(j)) == q) quarries.at(gx + i, gz + j);
            // las tuberías de la zona tardan varios segundos la primera vez: que no las espere el primer chunk
            pipes.near(x, z);
        });
    }

    private final java.util.Set<Long> askedTerminals = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public List<Rail> railsNear(int x, int z, int m) {
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing);
        List<Rail> l = null;
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
            Site s = siteAt(gx + i, gz + j);
            if (s == null || !s.mega() || Math.max(Math.abs(x - s.cx()), Math.abs(z - s.cz())) > spacing + m) continue; // la media línea no llega más lejos
            Terminal h = terminalAt(gx + i, gz + j);
            if (h == null || !h.near(x, z, m)) continue;
            Rail r = rails.get(Memo.key(gx + i, gz + j));
            if (r != null) { if (l == null) l = new ArrayList<>(2); l.add(r); }
        }
        return l == null ? List.of() : l;
    }

    /** ¿Algo de radio m en (x,z) pisaría una estación de tren o su vía, o Tokio-3? Solo mira dónde están, sin planear ciudades ni carreteras. */
    boolean railBlocks(int x, int z, int m) {
        return tokyoNear(x, z, m + 40) || stationBlocks(x, z, m); // lo preguntan casi todas las estructuras del campo
    }

    /** Como railBlocks, sin contar Tokio-3: para los caminos, que la miran aparte porque uno llega hasta ella. */
    boolean stationBlocks(int x, int z, int m) {
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing);
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
            Site s = siteAt(gx + i, gz + j);
            if (s == null || !s.mega() || Math.max(Math.abs(x - s.cx()), Math.abs(z - s.cz())) > spacing + m) continue; // la media línea no llega más lejos
            Terminal h = terminalAt(gx + i, gz + j);
            if (h != null && h.blocks(x, z, m)) return true;
        }
        return false;
    }

    /** Lo que stationBlocks impide a una tubería: 0 nada, 1 todo, 2 solo cruzar la vía en Z (va a lo largo de X) y 3 solo cruzarla en X. */
    int trackSide(int x, int z, int m) {
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing), side = 0;
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
            Site s = siteAt(gx + i, gz + j);
            if (s == null || !s.mega() || Math.max(Math.abs(x - s.cx()), Math.abs(z - s.cz())) > spacing + m) continue;
            Terminal h = terminalAt(gx + i, gz + j);
            if (h == null || !h.blocks(x, z, m)) continue;
            int v = h.f(x, z) - m < Terminal.START ? 1 : h.dx() != 0 ? 2 : 3;
            if (v == 1 || side != 0 && side != v) return 1;
            side = v;
        }
        return side;
    }

    /** Para el hilo del servidor: solo estaciones ya calculadas. */
    public Rail railReady(int x, int z, int m) {
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing);
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
            long k = Memo.key(gx + i, gz + j);
            Site s = sites.peek(k);
            if (s == null || !s.mega() || !terminalKnown(gx + i, gz + j)) continue;
            Terminal h = terminals.peek(k);
            if (h == null || !h.near(x, z, m)) continue;
            if (rails.ready(k)) return rails.peek(k);
            if (askedRails.add(k)) net.minecraft.Util.backgroundExecutor().execute(() -> { try { rails.get(k); } catch (Throwable e) { FallenCities.LOG.warn("[FallenCities] no se pudo planear una estación", e); } });
        }
        return null;
    }

    private final java.util.Set<Long> askedRails = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /* ---------- teleféricos ---------- */

    private Cable cable(long k) { return Cable.build(this, cities.get(k)); }

    public Cable cableNear(int x, int z) {
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing);
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
            Site s = siteAt(gx + i, gz + j);
            if (s != null && Math.hypot(x - s.cx(), z - s.cz()) <= s.R() + Cable.REACH + 60) return cables.get(Memo.key(s.gx(), s.gz()));
        }
        return null;
    }

    /* ---------- torres de comunicación ---------- */

    /** Sitio elegido en la celda, sin saber aún si le pasa una carretera por encima. */
    public Mast spotAt(int i, int j) { return spots.get(Memo.key(i, j)); }

    public Mast mastAt(int i, int j) { return masts.get(Memo.key(i, j)); }

    /** Torre cuyo dibujo puede llegar a este punto. Casi siempre se resuelve comparando distancias, sin planear nada. */
    public Mast mastNear(int x, int z) {
        int s = FCConfig.MAST_SPACING.get(), q = Mast.REACH;
        for (int j = Math.floorDiv(z - q, s); j <= Math.floorDiv(z + q, s); j++) for (int i = Math.floorDiv(x - q, s); i <= Math.floorDiv(x + q, s); i++) {
            Mast m = spots.get(Memo.key(i, j));
            if (m != null && Math.abs(x - m.x()) <= q && Math.abs(z - m.z()) <= q) { m = masts.get(Memo.key(i, j)); if (m != null) return m; }
        }
        return null;
    }

    /** ¿Hay a menos de d un sitio elegido para una torre, aunque al final no se construya? No planea nada. */
    boolean mastSpot(int x, int z, int d) {
        int s = FCConfig.MAST_SPACING.get();
        for (int j = Math.floorDiv(z - d, s); j <= Math.floorDiv(z + d, s); j++) for (int i = Math.floorDiv(x - d, s); i <= Math.floorDiv(x + d, s); i++) {
            Mast m = spots.get(Memo.key(i, j));
            if (m != null && Math.hypot(x - m.x(), z - m.z()) < d) return true;
        }
        return false;
    }

    /** La torre más cercana. Puede planear carreteras para saber si alguna le pasa por encima: fuera del hilo del servidor. */
    public Mast nearestMast(int x, int z, int rings) {
        int s = FCConfig.MAST_SPACING.get(), gx = Math.floorDiv(x, s), gz = Math.floorDiv(z, s), edge = Math.min(Math.min(x - gx * s, s - x + gx * s), Math.min(z - gz * s, s - z + gz * s));
        Mast best = null;
        for (int q = 0; q <= rings; q++) {
            List<Mast> ring = new ArrayList<>();
            for (int j = -q; j <= q; j++) for (int i = -q; i <= q; i++) if (Math.max(Math.abs(i), Math.abs(j)) == q) { Mast m = spots.get(Memo.key(gx + i, gz + j)); if (m != null) ring.add(m); }
            ring.sort(java.util.Comparator.comparingDouble(m -> Math.hypot(x - m.x(), z - m.z())));
            for (Mast m : ring) {
                if (best != null && Math.hypot(x - best.x(), z - best.z()) <= Math.hypot(x - m.x(), z - m.z())) break;
                m = masts.get(Memo.key(m.gx(), m.gz()));
                if (m != null) { best = m; break; }
            }
            if (best != null && Math.hypot(x - best.x(), z - best.z()) <= (double) q * s + edge) break;
        }
        return best;
    }

    /* ---------- trenes perdidos en el campo ---------- */

    /** Tren abandonado cuyo dibujo puede llegar a este punto. */
    public Convoy convoyNear(int x, int z) {
        int s = FCConfig.CONVOY_SPACING.get(), q = Convoy.REACH;
        for (int j = Math.floorDiv(z - q, s); j <= Math.floorDiv(z + q, s); j++) for (int i = Math.floorDiv(x - q, s); i <= Math.floorDiv(x + q, s); i++) {
            Convoy c = lost.get(Memo.key(i, j));
            if (c != null && Math.abs(x - c.x) <= q && Math.abs(z - c.z) <= q) { c = convoys.get(Memo.key(i, j)); if (c != null) return c; }
        }
        return null;
    }

    public Convoy convoyAt(int i, int j) { return convoys.get(Memo.key(i, j)); }

    /* ---------- consulta ---------- */

    public Cols cols(int chunkX, int chunkZ) {
        Cols c = new Cols(chunkX, chunkZ);
        int x = chunkX * 16 + 8, z = chunkZ * 16 + 8;
        City city = cityNear(x, z, Cols.N);
        if (city != null) city.sample(c);
        for (Road r : roadsNear(x, z, 32)) r.sample(c);
        for (Rail r : railsNear(x, z, 32)) r.sample(c);
        return c;
    }

    /** ¿Hay una mina o un refugio secreto a menos de m? Torres y trenes perdidos se apartan. Puede planear pueblos. */
    boolean secret(int x, int z, int m) { return landmarks.near(x, z, m) || bunkers.spotNear(x, z, m) || !quarries.near(x, z, m).isEmpty(); }

    /** ¿Debe quedar libre de estructuras ajenas? */
    public boolean reserved(int chunkX, int chunkZ) {
        int x = chunkX * 16 + 8, z = chunkZ * 16 + 8;
        if (inCity(x, z, 96) || tokyoNear(x, z, 48)) return true;
        for (Road r : roadsNear(x, z, 48)) if (r.near(chunkX, chunkZ, 3)) return true;
        if (!railsNear(x, z, 40).isEmpty()) return true;
        if (plants.near(x, z, 60)) return true;
        if (landmarks.near(x, z, 40) || landmarks.pit(x, z)) return true;
        Convoy c = convoyNear(x, z);
        if (c != null && Math.abs(c.v(x, z)) < 40 && c.u(x, z) > c.from - 24 && c.u(x, z) < c.to + 24) return true;
        if (bunkers.keepsOut(x, z) || quarries.keepsOut(x, z) || mineshafts.mouth(x, z)) return true;
        if (farms.near(x, z, 56) != null) return true;
        if (pipes.close(x, z, 16)) return true;
        Mast m = mastNear(x, z);
        return m != null && Math.max(Math.abs(x - m.x()), Math.abs(z - m.z())) < 48;
    }
}
