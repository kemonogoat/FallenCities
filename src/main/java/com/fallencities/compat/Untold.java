package com.fallencities.compat;

import com.fallencities.FallenCities;
import com.fallencities.plan.WorldPlan;
import com.fallencities.plan.Zones;
import com.fallencities.util.Memo;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.PriorityBlockingQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Le dice a Railways Untold por dónde no puede llevar sus vías, con su API pública (TrackAvoidanceApi) y por reflexión: si el mod no está o la API
 * cambia, no pasa nada más que un aviso. Pregunta siempre desde el hilo del servidor, al planear cada ruta y al poner cada tramo, y no dice por
 * dónde va: se le contesta con las estructuras de alrededor de los jugadores y del punto de aparición. Se calculan antes, por casillas y en un hilo
 * propio, así que el servidor nunca espera; si aún falta una casilla, Railways Untold vuelve a preguntar en el tramo siguiente y replanea.
 */
public final class Untold {
    /** Lado de las casillas y hasta dónde se avisa: sus rutas buscan destino a unos 1000 bloques y luego rodean lo que encuentran. */
    private static final int CELL = 1024, REACH = 2560;
    /** Holgura alrededor de cada recinto: el terraplén y lo que se abre una curva. Él deja otros 16. */
    private static final int PAD = 8;
    private static final int SPAWN = 48;
    /** Medio lado mínimo: al poner la vía solo mira dónde acaba cada tramo, y uno largo pasaba por encima de lo estrecho. */
    private static final int LEAST = 40;
    /**
     * Medio lado de la zona, siempre cuadrada: al planear él ya convierte cualquier rectángulo en un cuadrado, y así al poner la vía comprueba lo mismo.
     * Si aun así planea por dentro (con la línea ya pegada al recinto elige el lado más llano, aunque sea el otro), se detiene fuera y acaba dándola
     * por terminada.
     */
    private static int half(Zones.Box b) { return Math.max(LEAST, (Math.max(b.x1() - b.x0(), b.z1() - b.z0()) + 1) / 2 + PAD); }

    private record Job(WorldPlan w, long cell, double far) {}

    private static final Map<Long, List<Zones.Box>> CELLS = new ConcurrentHashMap<>();
    private static final Set<Long> ASKED = ConcurrentHashMap.newKeySet();
    private static final PriorityBlockingQueue<Job> JOBS = new PriorityBlockingQueue<>(64, Comparator.comparingDouble(Job::far));
    private static volatile WorldPlan plan;
    private static Thread worker;
    private static Constructor<?> zone;
    /** Lo último contestado, y para qué casillas y cuántas calculadas. */
    private static List<Object> last = List.of();
    private static Set<Long> at = Set.of();
    private static int done = -1;
    private static boolean begun, failed;
    /** Para las pruebas: apagarlo, veces que ha preguntado, tiempo contestando y peor caso, y tiempo de cálculo en segundo plano. */
    public static volatile boolean off;
    public static long asks, nanos, worst;
    public static volatile long work;

    public static void register() {
        if (!ModList.get().isLoaded("railwaysuntold")) return;
        try {
            Class<?> api = Class.forName("com.vodmordia.railwaysuntold.worldgen.api.TrackAvoidanceApi"), from = Class.forName("com.vodmordia.railwaysuntold.worldgen.api.AvoidanceZoneProvider");
            zone = Class.forName("com.vodmordia.railwaysuntold.worldgen.api.AvoidanceZone").getConstructor(BlockPos.class, BlockPos.class);
            InvocationHandler h = (o, m, a) -> switch (m.getName()) {
                case "getZones" -> a != null && a.length > 0 && a[0] instanceof ServerLevel l ? safe(l) : List.of();
                case "hashCode" -> System.identityHashCode(o);
                case "equals" -> o == a[0];
                case "toString" -> "Fallen Cities";
                default -> m.isDefault() ? InvocationHandler.invokeDefault(o, m, a) : null;
            };
            api.getMethod("registerProvider", from).invoke(null, Proxy.newProxyInstance(from.getClassLoader(), new Class<?>[]{from}, h));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            FallenCities.LOG.warn("[FallenCities] esta versión de Railways Untold no deja decirle qué estructuras rodear; se quitarán las vías que entren en ellas", e);
            return;
        }
        NeoForge.EVENT_BUS.addListener(Untold::loaded);
        NeoForge.EVENT_BUS.addListener(Untold::tick);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> clear());
    }

    /** El primer chunk que se carga es el de aparición: se empieza ya, antes de que entre nadie. */
    private static void loaded(ChunkEvent.Load e) {
        if (begun || !(e.getLevel() instanceof ServerLevel l) || l.dimension() != ServerLevel.OVERWORLD) return;
        begun = true;
        ChunkPos p = e.getChunk().getPos();
        want(l, p.getMiddleBlockX(), p.getMiddleBlockZ());
    }

    private static void tick(ServerTickEvent.Post e) {
        if (e.getServer().getTickCount() % 40 != 7) return;
        ServerLevel l = e.getServer().overworld();
        for (ServerPlayer p : l.players()) want(l, p.getBlockX(), p.getBlockZ());
    }

    /** Encarga las casillas que falten alrededor de ese punto, las más cercanas primero. */
    private static void want(ServerLevel l, int x, int z) {
        WorldPlan w = WorldPlan.of(l);
        if (w == null || off) return;
        if (w != plan) { forget(); plan = w; }
        for (long k : around(x, z)) if (ASKED.add(k)) JOBS.add(new Job(w, k, Math.hypot(Memo.a(k) * CELL + CELL / 2. - x, Memo.b(k) * CELL + CELL / 2. - z)));
        if (worker == null || !worker.isAlive()) {
            worker = new Thread(Untold::work, "FallenCities-zonas");
            worker.setDaemon(true); worker.setPriority(Thread.MIN_PRIORITY + 1);
            worker.start();
        }
    }

    private static List<Long> around(int x, int z) {
        List<Long> o = new ArrayList<>();
        for (int j = Math.floorDiv(z - REACH, CELL); j <= Math.floorDiv(z + REACH, CELL); j++) for (int i = Math.floorDiv(x - REACH, CELL); i <= Math.floorDiv(x + REACH, CELL); i++) o.add(Memo.key(i, j));
        return o;
    }

    private static void work() {
        while (true) {
            Job j;
            try { j = JOBS.take(); } catch (InterruptedException e) { return; }
            if (j.w != plan) continue;
            long t = System.nanoTime();
            List<Zones.Box> o = List.of();
            try { o = List.copyOf(Zones.in(j.w, Memo.a(j.cell) * CELL, Memo.b(j.cell) * CELL, CELL)); }
            catch (Throwable e) { FallenCities.LOG.warn("[FallenCities] no se pudo saber qué estructuras debe rodear la vía", e); }
            work += System.nanoTime() - t;
            if (j.w == plan) CELLS.put(j.cell, o);
        }
    }

    /** Un fallo nuestro no puede parar su trazado. */
    private static List<Object> safe(ServerLevel l) {
        try { return zones(l); } catch (RuntimeException e) {
            if (!failed) FallenCities.LOG.warn("[FallenCities] no se pudo decir a Railways Untold qué estructuras rodear", e);
            failed = true;
            return List.of();
        }
    }

    /** Lo que se le contesta. En el hilo del servidor: solo junta lo ya calculado. */
    private static List<Object> zones(ServerLevel l) {
        if (off || l.dimension() != ServerLevel.OVERWORLD || !l.getServer().isSameThread()) return List.of();
        long t = System.nanoTime();
        BlockPos s = l.getSharedSpawnPos();
        Set<Long> k = new HashSet<>(around(s.getX(), s.getZ()));
        for (ServerPlayer p : l.players()) k.addAll(around(p.getBlockX(), p.getBlockZ()));
        int n = CELLS.size();
        if (n != done || !k.equals(at)) {
            List<Object> o = new ArrayList<>();
            for (long c : k) for (Zones.Box b : CELLS.getOrDefault(c, List.of())) if (matters(b, l.getSeaLevel(), s)) o.add(zone(b));
            last = List.copyOf(o); at = k; done = n;
        }
        t = System.nanoTime() - t;
        asks++; nanos += t; worst = Math.max(worst, t);
        return last;
    }

    /**
     * Al planear no mira alturas: lo enterrado por debajo del mar, adonde no baja ninguna vía, solo le haría dar rodeos. Y la línea nace junto al punto
     * de aparición: si cae dentro de una ciudad y se la prohibimos, no sale de ahí y el mundo se queda sin vías. De esa se encarga Keep.
     */
    private static boolean matters(Zones.Box b, int sea, BlockPos s) {
        return b.y1() >= sea && Math.max(Math.abs(s.getX() - b.x()), Math.abs(s.getZ() - b.z())) > half(b) + SPAWN;
    }

    private static Object zone(Zones.Box b) {
        int h = half(b);
        try { return zone.newInstance(new BlockPos(b.x() - h, b.y0(), b.z() - h), new BlockPos(b.x() + h, b.y1() + PAD, b.z() + h)); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private static void forget() { plan = null; JOBS.clear(); ASKED.clear(); CELLS.clear(); last = List.of(); at = Set.of(); done = -1; }

    private static void clear() { forget(); begun = false; if (worker != null) worker.interrupt(); worker = null; }

    /** Casillas calculadas y pedidas, para las pruebas. */
    public static String state() {
        return "casillas " + CELLS.size() + " de " + ASKED.size() + " en " + work / 1_000_000 + " ms de segundo plano; zonas " + last.size() + "; preguntas " + asks + ", media " + (asks == 0 ? 0 : nanos / asks / 1000) + " µs, peor " + worst / 1000 + " µs";
    }

    private Untold() {}
}
