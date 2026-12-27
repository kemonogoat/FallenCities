package com.fallencities.dev;

import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordingFile;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Rendimiento. rend empieza : mide cada tick desde ahora. rend informe NOMBRE : media, p95 y peor, y lo que hay cargado. rend vuela x1 z1 x2 z2 ticks y : el
 * jugador de prueba cruza en línea recta (relativo a la ciudad con c+N). rend jfr empieza | para archivo.jfr [clase] : muestrea el hilo del servidor, o lo que
 * pase por esa clase en cualquier hilo.
 */
@EventBusSubscriber(modid = "fallencities")
final class Rend {
    private static final List<Long> ALL = new ArrayList<>(), CPU = new ArrayList<>();
    private static final java.lang.management.ThreadMXBean BEAN = java.lang.management.ManagementFactory.getThreadMXBean();
    private static long used;
    private static boolean on;
    private static long start;
    private static double[] fly;
    private static int flown, ticks, height;
    private static Recording rec;

    @SubscribeEvent
    static void pre(ServerTickEvent.Pre e) {
        start = System.nanoTime();
        used = BEAN.getCurrentThreadCpuTime();
        if (fly == null) return;
        double k = Math.min(1, ++flown / (double) ticks);
        com.fallencities.DevHook.player(e.getServer().overworld(), fly[0] + (fly[2] - fly[0]) * k, height, fly[1] + (fly[3] - fly[1]) * k);
        if (flown >= ticks) fly = null;
    }

    @SubscribeEvent
    static void post(ServerTickEvent.Post e) { if (on && start != 0) { ALL.add(System.nanoTime() - start); CPU.add(BEAN.getCurrentThreadCpuTime() - used); } }

    static void run(MinecraftServer s, ServerLevel l, String[] a) throws Exception {
        switch (a[1]) {
            case "empieza" -> { ALL.clear(); CPU.clear(); on = true; start = 0; }
            case "vuela" -> {
                int cx = World.city == null ? 0 : World.city.cx, cz = World.city == null ? 0 : World.city.cz;
                fly = new double[]{World.co(a[2], cx), World.co(a[3], cz), World.co(a[4], cx), World.co(a[5], cz)};
                ticks = Integer.parseInt(a[6]); height = Integer.parseInt(a[7]); flown = 0;
            }
            case "informe" -> report(l, a[2]);
            case "clima" -> climate(l, Integer.parseInt(a[2]), Path.of(a[3]));
            case "jfr" -> {
                if (a[2].equals("empieza")) {
                    rec = new Recording();
                    rec.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(5));
                    rec.enable("jdk.JavaMonitorEnter").withThreshold(Duration.ofMillis(20)).withStackTrace();
                    rec.start();
                } else {
                    Path f = Path.of(a[3]);
                    rec.stop(); rec.dump(f); rec.close(); rec = null;
                    samples(f, a.length > 4 ? a[4] : null);
                }
            }
            default -> System.out.println("DEV rend: empieza, informe, vuela, jfr, clima");
        }
    }

    private static void report(ServerLevel l, String name) {
        on = false;
        long[] t = ALL.stream().mapToLong(x -> x).sorted().toArray();
        if (t.length == 0) return;
        System.out.printf(Locale.ROOT, "DEV rend %s: %d ticks, media %.2f ms, p50 %.2f, p95 %.2f, p99 %.2f, peor %.1f; lentos (>50 ms) %d, suma de lo que pasa de 50 ms %.0f ms%n",
                name, t.length, Arrays.stream(t).average().orElse(0) / 1e6, t[t.length / 2] / 1e6, t[t.length * 95 / 100] / 1e6, t[t.length * 99 / 100] / 1e6, t[t.length - 1] / 1e6,
                Arrays.stream(t).filter(x -> x > 50_000_000L).count(), Arrays.stream(t).filter(x -> x > 50_000_000L).mapToDouble(x -> (x - 5e7) / 1e6).sum());
        long[] u = CPU.stream().mapToLong(x -> x).sorted().toArray();
        System.out.printf(Locale.ROOT, "DEV rend %s: procesador del hilo del servidor, media %.2f ms por tick, p50 %.2f, p95 %.2f%n", name, Arrays.stream(u).average().orElse(0) / 1e6, u[u.length / 2] / 1e6, u[u.length * 95 / 100] / 1e6);
        Map<String, Integer> random = new HashMap<>(), ents = new HashMap<>();
        int chunks = 0, bes = 0;
        for (var pl : l.players()) {
            int px = pl.chunkPosition().x, pz = pl.chunkPosition().z;
            for (int i = -8; i <= 8; i++) for (int j = -8; j <= 8; j++) {
                LevelChunk c = l.getChunkSource().getChunkNow(px + i, pz + j);
                if (c == null) continue;
                chunks++; bes += c.getBlockEntities().size();
                for (var sec : c.getSections()) {
                    if (sec.hasOnlyAir() || !sec.isRandomlyTicking()) continue;
                    for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
                        BlockState b = sec.getBlockState(x, y, z);
                        if (b.isRandomlyTicking() || b.getFluidState().isRandomlyTicking()) random.merge(b.getBlock().getDescriptionId().replace("block.", ""), 1, Integer::sum);
                    }
                }
            }
            break;
        }
        // los programados de todos los chunks cargados, estén donde estén
        Map<String, Integer> due = new HashMap<>(), idle = new HashMap<>();
        try {
            var field = net.minecraft.world.ticks.LevelTicks.class.getDeclaredField("allContainers");
            field.setAccessible(true);
            var all = (it.unimi.dsi.fastutil.longs.Long2ObjectMap<net.minecraft.world.ticks.LevelChunkTicks<net.minecraft.world.level.block.Block>>) field.get(l.getBlockTicks());
            var pl = l.players().isEmpty() ? null : l.players().get(0).chunkPosition();
            for (var q : all.long2ObjectEntrySet()) {
                var at = new net.minecraft.world.level.ChunkPos(q.getLongKey());
                int far = pl == null ? 0 : Math.max(Math.abs(at.x - pl.x), Math.abs(at.z - pl.z));
                var into = l.shouldTickBlocksAt(q.getLongKey()) ? due : idle;
                q.getValue().getAll().forEach(t2 -> into.merge(((net.minecraft.world.level.block.Block) t2.type()).getDescriptionId().replace("block.", "") + (far > 8 ? " lejos" : ""), 1, Integer::sum));
            }
        } catch (ReflectiveOperationException x) { System.out.println("DEV rend: " + x); }
        System.out.println("DEV rend " + name + ": programados donde se ejecutan " + top(due, 6) + "; fuera " + top(idle, 6));
        // entidades de bloque por tipo, y las que trabajan cada tick
        Map<String, Integer> kinds = new HashMap<>(), ticking = new HashMap<>();
        for (var pl : l.players()) {
            int px = pl.chunkPosition().x, pz = pl.chunkPosition().z;
            for (int i = -8; i <= 8; i++) for (int j = -8; j <= 8; j++) {
                LevelChunk c = l.getChunkSource().getChunkNow(px + i, pz + j);
                if (c != null) c.getBlockEntities().values().forEach(q -> kinds.merge(net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(q.getType()).toString(), 1, Integer::sum));
            }
            break;
        }
        try {
            var field = net.minecraft.world.level.Level.class.getDeclaredField("blockEntityTickers");
            field.setAccessible(true);
            for (Object q : (List<?>) field.get(l)) ticking.merge(((net.minecraft.world.level.block.entity.TickingBlockEntity) q).getType(), 1, Integer::sum);
        } catch (ReflectiveOperationException x) { System.out.println("DEV rend: " + x); }
        System.out.println("DEV rend " + name + ": entidades de bloque " + top(kinds, 12) + "; con tick " + ticking.values().stream().mapToInt(x -> x).sum() + " " + top(ticking, 12));
        for (var e : l.getAllEntities()) ents.merge(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString(), 1, Integer::sum);
        System.out.println("DEV rend " + name + ": chunks " + chunks + ", entidades de bloque " + bes + ", ticks programados de bloque " + l.getBlockTicks().count() + " y de fluido " + l.getFluidTicks().count()
                + "; con tick aleatorio " + random.values().stream().mapToInt(x -> x).sum() + " " + top(random, 8) + "; entidades " + ents.values().stream().mapToInt(x -> x).sum() + " " + top(ents, 8));
    }

    /** Solo el grosor de la nieve de los chunks a r del centro: procesador por chunk, y cuántas columnas cambian respecto a lo guardado en ese archivo. */
    private static void climate(ServerLevel l, int r, Path f) throws Exception {
        var plan = com.fallencities.plan.WorldPlan.of(l);
        var city = World.city;
        Class<?> field = Class.forName("com.fallencities.gen.ClimateField"), map = Class.forName("com.fallencities.gen.ClimateMap");
        var make = field.getDeclaredConstructor(com.fallencities.plan.Cols.class, com.fallencities.plan.City.class, map, boolean.class);
        make.setAccessible(true);
        var of = map.getDeclaredMethod("of", com.fallencities.plan.WorldPlan.class, com.fallencities.plan.City.class);
        of.setAccessible(true);
        var t = field.getDeclaredField("t");
        t.setAccessible(true);
        Object m = of.invoke(null, plan, city);
        List<com.fallencities.plan.Cols> cols = new ArrayList<>();
        for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) cols.add(plan.cols((city.cx >> 4) + i, (city.cz >> 4) + j));
        byte[] now = new byte[cols.size() * 256];
        double best = 1e18;
        for (int pass = 0; pass < 8; pass++) {
            long t0 = BEAN.getCurrentThreadCpuTime();
            int o = 0;
            for (var c : cols) {
                float[] d = (float[]) t.get(make.newInstance(c, city, m, true));
                for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) now[o++] = (byte) Math.round(d[c.i(c.x0 + com.fallencities.plan.Cols.M + x, c.z0 + com.fallencities.plan.Cols.M + z)] * 8);
            }
            if (pass > 1) best = Math.min(best, (BEAN.getCurrentThreadCpuTime() - t0) / 1e6 / cols.size());
        }
        int diff = -1, some = 0;
        for (byte b : now) if (b != 0) some++;
        if (java.nio.file.Files.exists(f)) {
            byte[] old = java.nio.file.Files.readAllBytes(f);
            diff = 0;
            for (int i = 0; i < now.length; i++) if (old[i] != now[i]) diff++;
        } else java.nio.file.Files.write(f, now);
        System.out.printf(Locale.ROOT, "DEV rend clima: %d chunks, grosor %.3f ms de procesador por chunk; columnas con nieve %d, distintas de lo guardado %d%n", cols.size(), best, some, diff);
    }

    private static String top(Map<String, Integer> m, int n) { return m.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(n).map(e -> e.getKey() + "=" + e.getValue()).toList().toString(); }

    /** Del hilo del servidor: en qué está (lo de arriba de la pila) y dentro de qué (cada método una vez por muestra). */
    private static void samples(Path f, String only) throws Exception {
        Map<String, Integer> self = new HashMap<>(), in = new HashMap<>(), ours = new HashMap<>();
        int n = 0;
        try (var r = new RecordingFile(f)) {
            while (r.hasMoreEvents()) {
                var e = r.readEvent();
                if (!e.getEventType().getName().equals("jdk.ExecutionSample") || e.getThread("sampledThread") == null || e.getStackTrace() == null) continue;
                var st = e.getStackTrace().getFrames();
                if (st.isEmpty()) continue;
                // sin filtro, el hilo del servidor; con él, cualquier hilo que esté dentro de una clase que lo lleve en el nombre
                if (only == null ? !"Server thread".equals(e.getThread("sampledThread").getJavaName()) : st.stream().noneMatch(q -> q.getMethod().getType().getName().contains(only))) continue;
                n++;
                Set<String> seen = new HashSet<>();
                String first = null;
                for (int i = 0; i < st.size(); i++) {
                    var m = st.get(i).getMethod();
                    String cls = m.getType().getName(), k = cls.substring(cls.lastIndexOf('.') + 1) + "." + m.getName();
                    if (i == 0) self.merge(k, 1, Integer::sum);
                    if (seen.add(k)) in.merge(k, 1, Integer::sum);
                    if (first == null && cls.startsWith("com.fallencities") && !cls.startsWith("com.fallencities.dev")) first = k;
                }
                if (first != null) ours.merge(first, 1, Integer::sum);
            }
        }
        System.out.println("DEV jfr: " + n + " muestras del servidor (5 ms cada una)");
        System.out.println("DEV jfr interes " + Arrays.stream(("ServerLevel.tickChunk ServerLevel.tickPrecipitation ServerChunkCache.tickChunks LevelTicks.tick ServerLevel.tickBlock ServerLevel.tickFluid ServerLevel.runBlockEvents "
                + "Level.tickBlockEntities EntityTickList.forEach Mob.serverAiStep Entity.move NaturalSpawner.spawnForChunk ChunkMap.saveChunkIfNeeded ChunkMap.tick ServerChunkCache.runDistanceManagerUpdates LevelChunk.postProcessGeneration "
                + "PlayerChunkSender.sendNextChunks Events.tick Fallout.tick Rotors.tick Survivors.tick Vehicles.tick Trains.tick Lines.tick RailLink.tick LineTrains.tick Keep.tick RailCross.tick").split(" ")).map(k -> k + "=" + in.getOrDefault(k, 0)).toList());
        System.out.println("DEV jfr arriba " + top(self, 25));
        System.out.println("DEV jfr dentro " + top(in, 70));
        System.out.println("DEV jfr nuestro " + top(ours, 20) + " total " + ours.values().stream().mapToInt(x -> x).sum());
    }
}
