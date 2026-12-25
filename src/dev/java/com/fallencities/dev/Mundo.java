package com.fallencities.dev;

import com.fallencities.gen.CityGen;
import com.fallencities.plan.*;
import com.fallencities.util.Memo;
import java.io.File;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

/** Lo que el mod comparte con el resto del mundo: estructuras ajenas, ríos y rendimiento de la generación. */
final class Mundo {
    private record Found(String id, StructureStart s, boolean before, boolean after, double gap) {}

    private static final List<Found> ALL = new ArrayList<>();

    static void run(MinecraftServer s, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        switch (a[0]) {
            case "aldeas" -> villages(s, l, p, Integer.parseInt(a[1]), a.length > 2);
            case "aldea" -> village(s, l, p, a);
            case "huella" -> print(l, p, a);
            case "huellas" -> prints(l, p, a);
            case "aguas" -> water(l, p);
            case "rios" -> rivers(l, p, a);
            case "corte" -> cut(p, Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
            default -> { }
        }
    }

    /** aldeas lado [real] : aldeas, puestos y cabañas en un cuadrado centrado en el origen: cuántas saldrían antes, cuántas ahora y cuántas pisaban algo nuestro. Con real, comprueba que el juego genera justo esas. */
    private static void villages(MinecraftServer s, ServerLevel l, WorldPlan p, int side, boolean real) {
        ALL.clear();
        var reg = l.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var src = l.getChunkSource(); var st = src.getGeneratorState(); var g = src.getGenerator(); long seed = st.getLevelSeed(); int r = side / 32;
        CompletableFuture.runAsync(() -> {
            for (var set : st.possibleStructureSets()) {
                boolean mine = false;
                for (var e : set.value().structures()) { String id = e.structure().unwrapKey().get().location().toString(); mine |= e.structure().is(StructureTags.VILLAGE) || id.equals("minecraft:pillager_outpost") || id.equals("minecraft:swamp_hut"); }
                if (!mine || !(set.value().placement() instanceof RandomSpreadStructurePlacement q)) continue;
                int k = q.spacing(), cand = 0, bio = 0, was = 0, now = 0, hit = 0, rail = 0; long gen = 0, look = 0;
                for (int i = Math.floorDiv(-r, k); i <= r / k; i++) for (int j = Math.floorDiv(-r, k); j <= r / k; j++) {
                    ChunkPos c = q.getPotentialStructureChunk(seed, i * k, j * k);
                    if (Math.abs(c.x) > r || Math.abs(c.z) > r || !q.applyAdditionalChunkRestrictions(c.x, c.z, seed)) continue;
                    boolean told = q.isStructureChunk(st, c.x, c.z); // lo que el juego llega a probar
                    cand++;
                    for (var e : set.value().structures()) {
                        var t = e.structure().value(); long t0 = System.nanoTime();
                        StructureStart x = t.generate(l.registryAccess(), g, g.getBiomeSource(), st.randomState(), s.getStructureManager(), seed, c, 0, l, t.biomes()::contains);
                        long t1 = System.nanoTime(); gen += t1 - t0;
                        if (!x.isValid()) continue;
                        bio++;
                        if (!told && !p.reserved(c.x, c.z)) { rail++; break; }
                        boolean before = told && !p.reserved(c.x, c.z); long t2 = System.nanoTime();
                        boolean after = before && !Outsiders.hits(p, x); look += System.nanoTime() - t2;
                        double gap = 999; for (long o : Outsiders.chunks(x, 0)) gap = Math.min(gap, gap(p, Memo.a(o), Memo.b(o)));
                        if (before) was++; if (after) now++; if (before && gap < 8) hit++;
                        ALL.add(new Found(reg.getKey(t).toString(), x, before, after, gap));
                        break;
                    }
                }
                System.out.printf("DEV aldeas %s: %d sitios, %d con bioma (%d no se prueban por estar cerca de una estación con trenes de fuera), antes %d (%d pisaban algo), ahora %d; montarlas %d ms, mirar si caben %d ms%n", set.unwrapKey().get().location(), cand, bio, rail, was, hit, now, gen / 1000000, look / 1000000);
            }
        }, net.minecraft.Util.backgroundExecutor()).join();
        ALL.sort(Comparator.comparingDouble(f -> f.after ? f.gap : 1000 + f.gap));
        for (Found f : ALL) { var b = f.s.getBoundingBox(); System.out.printf("DEV   %s en %d %d, caja %dx%d, a %.0f de lo nuestro%s%n", f.id, b.getCenter().getX(), b.getCenter().getZ(), b.getXSpan(), b.getZSpan(), f.gap, f.after ? "" : f.before ? " QUITADA AHORA" : " quitada antes"); }
        if (!real) return;
        int same = 0, bad = 0;
        for (Found f : ALL) {
            ChunkPos c = f.s.getChunkPos(); var x = l.getChunk(c.x, c.z, ChunkStatus.STRUCTURE_STARTS).getStartForStructure(f.s.getStructure());
            if (x != null && x.isValid() == f.after || x == null && !f.after) same++; else { bad++; System.out.println("DEV   DISTINTO " + f.id + " en " + c + ", se esperaba " + f.after + "; en el mundo " + l.getChunk(c.x, c.z, ChunkStatus.STRUCTURE_STARTS).getAllStarts().entrySet().stream().filter(o -> o.getValue().isValid()).map(o -> reg.getKey(o.getKey()) + (Outsiders.hits(p, o.getValue()) ? " PISA" : " bien")).toList()); }
        }
        System.out.println("DEV aldeas en el mundo: " + same + " como se esperaba, " + bad + " distintas");
    }

    /** Bloques hasta lo nuestro más cercano, sin las casas de campo ni las torres; 999 si no hay nada a menos de 200. */
    private static double gap(WorldPlan p, int cx, int cz) {
        int x = cx * 16 + 8, z = cz * 16 + 8; double d = 999;
        for (int m = 0; m <= 200; m += 8) if (p.inCity(x, z, m) || p.landmarks.near(x, z, m) || p.plants.near(x, z, m) || p.dams.near(x, z, m) != null || !p.quarries.near(x, z, m).isEmpty()) { d = m; break; }
        for (Road r : p.roadsNear(x, z, 200)) for (int i = 0; i < r.n; i += 4) d = Math.min(d, Math.max(0, Math.hypot(Math.max(0, Math.abs(r.x[i] - x) - 8), Math.max(0, Math.abs(r.z[i] - z) - 8)) - 7));
        return d;
    }

    /** aldea salida k [quitada] : genera la k-ésima aldea más cercana a algo nuestro (tras aldeas) y la dibuja desde arriba. */
    private static void village(MinecraftServer s, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        List<Found> v = ALL.stream().filter(f -> f.id.contains("village") && (a.length > 3 ? f.before && !f.after : f.after)).toList();
        Found f = v.get(Math.min(v.size() - 1, Integer.parseInt(a[2]))); var b = f.s.getBoundingBox(); int x = b.getCenter().getX(), z = b.getCenter().getZ();
        System.out.println("DEV aldea " + f.id + " en " + x + " " + z + ", a " + f.gap + " de lo nuestro");
        World.C.clear();
        World.run(s, new String[]{"gen", "" + x, "" + z, "12"});
        World.shotAt(l, a[1], x + .5, p.t.near(x, z) + 210, z - 150, 0, 58, 75, p);
    }

    /**
     * huella archivo x z radio : construye con el mod esos chunks, en un solo hilo y sin la decoración natural, y resume sus bloques. Dos versiones que construyen lo mismo dan
     * la misma huella. Da también el tiempo de procesador por chunk, con el plano ya hecho. El archivo guarda la de cada chunk; "-" para no guardarla.
     */
    private static void print(ServerLevel l, WorldPlan p, String[] a) throws Exception {
        int cx = World.co(a[2], World.city == null ? 0 : World.city.cx) >> 4, cz = World.co(a[3], World.city == null ? 0 : World.city.cz) >> 4, r = Integer.parseInt(a[4]);
        Map<Long, ChunkAccess> all = new HashMap<>();
        for (int x = -r - 1; x <= r + 1; x++) for (int z = -r - 1; z <= r + 1; z++) all.put(Memo.key(cx + x, cz + z), l.getChunk(cx + x, cz + z, ChunkStatus.CARVERS));
        long[] tick = {0};
        InvocationHandler h = (self, m, v) -> {
            if (m.getName().equals("getChunk") && v.length >= 2) return all.get(Memo.key((int) v[0], (int) v[1]));
            if (m.getName().equals("scheduleTick")) { tick[0] += v[0].hashCode(); return null; }
            if (m.isDefault()) return InvocationHandler.invokeDefault(self, m, v);
            try { return m.invoke(l, v); } catch (InvocationTargetException e) { throw e.getCause(); }
        };
        WorldGenLevel w = (WorldGenLevel) Proxy.newProxyInstance(Mundo.class.getClassLoader(), new Class<?>[]{WorldGenLevel.class}, h);
        var out = new StringBuilder();
        long[] sum = {0}, ns = new long[4];
        Thread t = new Thread(() -> {
            var cpu = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean(); long id = Thread.currentThread().threadId();
            long t0 = System.nanoTime();
            for (int z = -r; z <= r; z++) for (int x = -r; x <= r; x++) p.cols(cx + x, cz + z);
            ns[0] = System.nanoTime() - t0;
            for (int k = 0; k < 6; k++) CityGen.STEP.set(k, 0);
            for (int z = -r; z <= r; z++) for (int x = -r; x <= r; x++) {
                ChunkAccess c = all.get(Memo.key(cx + x, cz + z)); long b0 = cpu.getThreadAllocatedBytes(id), c0 = cpu.getCurrentThreadCpuTime();
                CityGen.run(w, c, l.getChunkSource().getGenerator());
                long d = cpu.getCurrentThreadCpuTime() - c0; ns[1] += d; ns[2] = Math.max(ns[2], d); ns[3] += cpu.getThreadAllocatedBytes(id) - b0;
                long q = hash(c) * 31 + CityGen.SKIP.get(); sum[0] = sum[0] * 1000003 + q; out.append(c.getPos().x).append(' ').append(c.getPos().z).append(' ').append(Long.toHexString(q)).append('\n');
            }
        }, "huella");
        t.start();
        while (t.isAlive()) if (!l.getChunkSource().pollTask()) t.join(1); // si pide un trozo de fuera, lo carga este hilo
        int n = (2 * r + 1) * (2 * r + 1);
        if (!a[1].equals("-")) Files.writeString(new File(a[1]).toPath(), out);
        System.out.printf("DEV huella %016x de %d chunks en %d %d; plano %d ms; %.2f ms de procesador por chunk, peor %.0f; %.2f MB por chunk; pasos %s%n", sum[0] * 31 + tick[0], n, cx * 16, cz * 16, ns[0] / 1000000, ns[1] / 1e6 / n, ns[2] / 1e6, ns[3] / 1048576. / n,
                java.util.stream.IntStream.range(0, 6).mapToObj(o -> CityGen.STEP.getAndSet(o, 0) / 1000000 + "").toList());
    }

    private static final Map<BlockState, Integer> NAMES = new IdentityHashMap<>();

    private static long hash(ChunkAccess c) {
        long h = 17;
        for (var q : c.getSections()) {
            if (q.hasOnlyAir()) { h = h * 31 + 1; continue; }
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) h = h * 1000003 + NAMES.computeIfAbsent(q.getBlockState(x, y, z), b -> b.toString().hashCode());
        }
        if (c instanceof ProtoChunk k) {
            long t = 0; for (var e : k.getBlockEntityNbts().entrySet()) t += e.getKey().hashCode() * 31L ^ e.getValue().toString().hashCode();
            for (var e : k.getEntities()) t += e.toString().hashCode() * 7919L;
            for (var e : k.getPostProcessing()) if (e != null) for (short v : e) t += v;
            h = h * 1000003 + t;
        }
        return h;
    }

    private static boolean wet(BlockState b) { return b.getFluidState().is(net.minecraft.tags.FluidTags.WATER); }

    /** aguas : en lo ya generado, calzadas y parcelas con agua encima, agua que da al aire (cerca de lo nuestro y lejos) y ríos por encima del mar. */
    private static void water(ServerLevel l, WorldPlan p) {
        int flood = 0, hangNear = 0, hangFar = 0, high = 0, cols = 0; List<String> f = new ArrayList<>(), h = new ArrayList<>(); Map<String, Integer> kinds = new TreeMap<>(), blocks = new TreeMap<>();
        for (var e : World.C.entrySet()) {
            var c = e.getValue(); int cx = c.getPos().x, cz = c.getPos().z; Cols q = p.cols(cx, cz);
            for (int z = cz * 16; z < cz * 16 + 16; z++) for (int x = cx * 16; x < cx * 16 + 16; x++) {
                int k = q.i(x, z), kind = q.kind[k], y = Math.floorDiv(q.h2[k], 2); if (kind != Cols.NONE) cols++;
                if (kind != Cols.NONE && kind != Cols.TUNNEL && (wet(c.getBlockState(new net.minecraft.core.BlockPos(x, y + 1, z))) || wet(c.getBlockState(new net.minecraft.core.BlockPos(x, y + 2, z))))) { flood++; kinds.merge("" + kind, 1, Integer::sum); if (f.size() < 8 && flood % 20 == 1) f.add(x + " " + (y + 1) + " " + z); }
                boolean near = false; for (int i = -16; i <= 16 && !near; i += 4) for (int j = -16; j <= 16; j += 4) if (q.kind[q.i(x + i, z + j)] != Cols.NONE) { near = true; break; }
                int top = c.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z); boolean first = true;
                for (int n = top; n > p.t.sea - 6 && n > top - 40; n--) {
                    BlockState b = c.getBlockState(new net.minecraft.core.BlockPos(x, n, z)); if (!wet(b)) continue;
                    if (first) { first = false; if (n >= p.t.sea) { high++; blocks.merge(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).toString(), 1, Integer::sum); } }
                    if (!b.getFluidState().isSource()) continue;
                    boolean open = false;
                    for (var d : net.minecraft.core.Direction.values()) { if (d == net.minecraft.core.Direction.UP) continue; var o = new net.minecraft.core.BlockPos(x, n, z).relative(d); var w = World.C.get(Memo.key(o.getX() >> 4, o.getZ() >> 4)); if (w != null && w.getBlockState(o).isAir()) open = true; }
                    if (open) { if (near) { hangNear++; if (h.size() < 12 && hangNear % 15 == 1) h.add(x + " " + n + " " + z); } else hangFar++; }
                }
            }
        }
        System.out.println("DEV aguas en " + World.C.size() + " chunks, " + cols + " columnas nuestras: inundadas " + flood + " " + kinds + " " + f + "; agua al aire cerca de lo nuestro " + hangNear + " " + h + ", lejos " + hangFar + "; columnas de agua sobre el nivel del mar " + high + " " + blocks);
    }

    /** corte x y z : los bloques de 9 columnas de oeste a este y de norte a sur que pasan por ahí. */
    private static void cut(WorldPlan p, int x, int y, int z) {
        for (int d = 0; d < 2; d++) for (int n = y + 12; n >= y - 6; n--) {
            StringBuilder b = new StringBuilder("DEV corte " + (d == 0 ? "x " : "z ") + n + ":");
            for (int i = -4; i <= 4; i++) {
                int X = d == 0 ? x + i : x, Z = d == 0 ? z : z + i; var c = World.C.get(Memo.key(X >> 4, Z >> 4)); if (c == null) { b.append(" ?"); continue; }
                if (n == y + 12) { Cols q = p.cols(X >> 4, Z >> 4); int k = q.i(X, Z); b.append(" [" + q.kind[k] + " " + q.h2[k] / 2 + "]"); }
                else b.append(" " + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(c.getBlockState(new net.minecraft.core.BlockPos(X, n, Z)).getBlock()).getPath());
            }
            System.out.println(b);
        }
    }

    /** huellas archivo|- radio : la huella de la construcción más cercana de cada tipo. */
    private static void prints(ServerLevel l, WorldPlan p, String[] a) throws Exception {
        Map<String, int[]> at = new LinkedHashMap<>();
        CompletableFuture.runAsync(() -> {
            for (var s : com.fallencities.Struct.values()) if (s.place != null) try { var q = p.landmarks.nearest(s, 0, 0, 5); if (q != null) at.put(s.name(), new int[]{q.x, q.z}); } catch (RuntimeException e) { }
            var d = p.dams.nearest(0, 0, 5); if (d != null) at.put("represa", new int[]{d.x, d.z});
            for (boolean g : new boolean[]{false, true}) { var n = p.plants.nearest(g, 0, 0, 4); if (n != null) at.put("central " + g, new int[]{n.arrival().getX(), n.arrival().getZ()}); }
            for (var k : com.fallencities.build.Homestead.Kind.values()) { var f = p.farms.nearest(0, 0, 4, k); if (f != null) at.put("granja " + k, new int[]{f.x, f.z}); }
            var m = p.nearestMast(0, 0, 6); if (m != null) at.put("torre", new int[]{m.x(), m.z()});
            var b = p.bunkers.nearest(0, 0, 6); if (b != null) at.put("refugio", new int[]{b.x, b.z});
            var q = p.quarries.nearest(0, 0, 6); if (q != null) at.put("mina", new int[]{q.x, q.z});
            for (Site s : new Site[]{p.nearest(0, 0, 4)}) if (s != null) at.put("ciudad", new int[]{s.cx(), s.cz()});
            Road r = p.roadsNear(at.get("ciudad")[0], at.get("ciudad")[1], 400).stream().findFirst().orElse(null); if (r != null) at.put("carretera", new int[]{(int) r.x[r.n / 2], (int) r.z[r.n / 2]});
        }, net.minecraft.Util.backgroundExecutor()).join();
        for (var e : at.entrySet()) { System.out.print("DEV " + e.getKey() + ": "); print(l, p, new String[]{"", a[1].equals("-") ? "-" : a[1] + "_" + e.getKey().replace(' ', '_'), "" + e.getValue()[0], "" + e.getValue()[1], a[2]}); }
    }

    /** rios radio [k] : ríos según el mundo (no según nuestro plano) en ciudades y carreteras a esa distancia del origen. Guarda los sitios en AT para "rio". */
    private static final List<int[]> AT = new ArrayList<>();
    private static void rivers(ServerLevel l, WorldPlan p, String[] a) throws Exception {
        if (a.length > 2) { // rios salida k : genera el k-ésimo cruce y lo dibuja
            int[] o = AT.get(Math.min(AT.size() - 1, Integer.parseInt(a[2]))); System.out.println("DEV rio en " + o[0] + " " + o[2] + ", carretera a " + o[1] + ", " + (o[3] == 3 ? "recinto" : o[3] == 2 ? "ciudad" : o[3] == 1 ? "puente" : "suelo"));
            World.C.clear(); World.run(l.getServer(), new String[]{"gen", "" + o[0], "" + o[2], "4"}); water(l, p);
            World.shotAt(l, a[1], o[0] - 38, o[1] + 45, o[2] - 38, -45, 42, 75, p);
            for (int n = 12; n < 30; n++) for (int g = 0; g < 360; g += 10) { // a ras de agua, mirando al puente
                int x = o[0] + (int) (Math.cos(Math.toRadians(g)) * n), z = o[2] + (int) (Math.sin(Math.toRadians(g)) * n); var c = World.C.get(Memo.key(x >> 4, z >> 4)); if (c == null) continue;
                int y = c.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z); if (!wet(c.getBlockState(new net.minecraft.core.BlockPos(x, y, z))) || y > o[1] - 1) continue;
                World.shotAt(l, a[1].replace(".png", "_ojo.png"), x + .5, y + 2.2, z + .5, Math.toDegrees(Math.atan2(-(o[0] - x), o[2] - z)), -2, 90, p); return;
            }
            return;
        }
        AT.clear(); int R = Integer.parseInt(a[1]); var g = l.getChunkSource().getGenerator(); var sm = l.getChunkSource().getGeneratorState().randomState().sampler();
        long[] ns = {0, 0}; int[] n = {0, 0, 0, 0, 0};
        CompletableFuture.runAsync(() -> {
            Set<Road> roads = new LinkedHashSet<>(); Set<City> cities = new LinkedHashSet<>();
            for (int x = -R; x <= R; x += 400) for (int z = -R; z <= R; z += 400) { roads.addAll(p.roadsNear(x, z, 200)); City c = p.cityNear(x, z, 200); if (c != null) cities.add(c); }
            for (Road r : roads) for (int i = 8; i < r.n - 8; i += 8) {
                int x = (int) r.x[i], z = (int) r.z[i]; if (Math.abs(x) > R || Math.abs(z) > R) continue;
                long t = System.nanoTime(); var b = g.getBiomeSource().getNoiseBiome(x >> 2, r.h2[i] >> 3, z >> 2, sm); ns[0] += System.nanoTime() - t; ns[1]++; n[0]++;
                if (!b.is(net.minecraft.tags.BiomeTags.IS_RIVER)) continue;
                n[1]++; boolean br = r.mode[i] == City.BRIDGE; if (!br) n[2]++;
                boolean far = true; for (int[] o : AT) far &= Math.hypot(o[0] - x, o[2] - z) > 100; if (far) AT.add(new int[]{x, r.h2[i] / 2, z, br ? 1 : 0});
            }
            for (City c : cities) { int k = 0, w = 0; for (int x = -c.R; x <= c.R; x += 16) for (int z = -c.R; z <= c.R; z += 16) if (c.dist(c.cx + x, c.cz + z) < 1) { k++; if (g.getBiomeSource().getNoiseBiome(c.cx + x >> 2, p.t.near(c.cx + x, c.cz + z) >> 2, c.cz + z >> 2, sm).is(net.minecraft.tags.BiomeTags.IS_RIVER)) { w++; if (w % 12 == 1) AT.add(new int[]{c.cx + x, p.t.near(c.cx + x, c.cz + z), c.cz + z, 2}); } } n[3] += k; n[4] += w; if (w > 0) { System.out.println("DEV   ciudad " + c.cx + " " + c.cz + ": " + w + " de " + k + " celdas en bioma de río"); } }
            for (var y : com.fallencities.Struct.values()) if (y.place == com.fallencities.Struct.Place.LAND) for (int i = -R / y.gap() - 1; i <= R / y.gap(); i++) for (int j = -R / y.gap() - 1; j <= R / y.gap(); j++) {
                var o = p.landmarks.at(y, i, j); if (o == null || Math.abs(o.x) > R || Math.abs(o.z) > R) continue; int k = 0, bx = 0, bz = 0, m = 12;
                for (int x = o.x0 - m; x < o.x0 + o.sizeX() + m; x += 12) for (int z = o.z0 - m; z < o.z0 + o.sizeZ() + m; z += 12) if (g.getBiomeSource().getNoiseBiome(x >> 2, o.g >> 2, z >> 2, sm).is(net.minecraft.tags.BiomeTags.IS_RIVER)) { k++; bx = x; bz = z; }
                if (k > 0) { AT.add(new int[]{bx, o.g, bz, 3}); System.out.println("DEV   recinto " + y + " en " + o.x + " " + o.z + " cota " + o.g + ": " + k + " puntos en río"); }
            }
            System.out.printf("DEV rios: %d carreteras, %d puntos, %d en bioma de río y %d de ellos sin puente; %d ciudades, %d de %d celdas en río; %.2f ms por consulta de bioma%n", roads.size(), n[0], n[1], n[2], cities.size(), n[4], n[3], ns[0] / 1e6 / Math.max(1, ns[1]));
        }, net.minecraft.Util.backgroundExecutor()).join();
        AT.sort(Comparator.comparingInt(o -> o[3] == 1 ? 9 : o[3] == 3 ? -1 : o[3]));
        for (int i = 0; i < Math.min(20, AT.size()); i++) System.out.println("DEV   " + i + " " + Arrays.toString(AT.get(i)));
    }
}
