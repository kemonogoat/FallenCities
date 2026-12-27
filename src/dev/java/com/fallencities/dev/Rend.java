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
    private static final List<Long> ALL = new ArrayList<>();
    private static boolean on;
    private static long start;
    private static double[] fly;
    private static int flown, ticks, height;
    private static Recording rec;

    @SubscribeEvent
    static void pre(ServerTickEvent.Pre e) {
        start = System.nanoTime();
        if (fly == null) return;
        double k = Math.min(1, ++flown / (double) ticks);
        com.fallencities.DevHook.player(e.getServer().overworld(), fly[0] + (fly[2] - fly[0]) * k, height, fly[1] + (fly[3] - fly[1]) * k);
        if (flown >= ticks) fly = null;
    }

    @SubscribeEvent
    static void post(ServerTickEvent.Post e) { if (on && start != 0) ALL.add(System.nanoTime() - start); }

    static void run(MinecraftServer s, ServerLevel l, String[] a) throws Exception {
        switch (a[1]) {
            case "empieza" -> { ALL.clear(); on = true; start = 0; }
            case "vuela" -> {
                int cx = World.city == null ? 0 : World.city.cx, cz = World.city == null ? 0 : World.city.cz;
                fly = new double[]{World.co(a[2], cx), World.co(a[3], cz), World.co(a[4], cx), World.co(a[5], cz)};
                ticks = Integer.parseInt(a[6]); height = Integer.parseInt(a[7]); flown = 0;
            }
            case "informe" -> report(l, a[2]);
            case "jfr" -> {
                if (a[2].equals("empieza")) {
                    rec = new Recording();
                    rec.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(5));
                    rec.start();
                } else {
                    Path f = Path.of(a[3]);
                    rec.stop(); rec.dump(f); rec.close(); rec = null;
                    samples(f, a.length > 4 ? a[4] : null);
                }
            }
            default -> System.out.println("DEV rend: empieza, informe, vuela, jfr");
        }
    }

    private static void report(ServerLevel l, String name) {
        on = false;
        long[] t = ALL.stream().mapToLong(x -> x).sorted().toArray();
        if (t.length == 0) return;
        System.out.printf(Locale.ROOT, "DEV rend %s: %d ticks, media %.2f ms, p50 %.2f, p95 %.2f, p99 %.2f, peor %.1f; lentos (>50 ms) %d, suma de lo que pasa de 50 ms %.0f ms%n",
                name, t.length, Arrays.stream(t).average().orElse(0) / 1e6, t[t.length / 2] / 1e6, t[t.length * 95 / 100] / 1e6, t[t.length * 99 / 100] / 1e6, t[t.length - 1] / 1e6,
                Arrays.stream(t).filter(x -> x > 50_000_000L).count(), Arrays.stream(t).filter(x -> x > 50_000_000L).mapToDouble(x -> (x - 5e7) / 1e6).sum());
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
        for (var e : l.getAllEntities()) ents.merge(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString(), 1, Integer::sum);
        System.out.println("DEV rend " + name + ": chunks " + chunks + ", entidades de bloque " + bes + ", ticks programados de bloque " + l.getBlockTicks().count() + " y de fluido " + l.getFluidTicks().count()
                + "; con tick aleatorio " + random.values().stream().mapToInt(x -> x).sum() + " " + top(random, 8) + "; entidades " + ents.values().stream().mapToInt(x -> x).sum() + " " + top(ents, 8));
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
