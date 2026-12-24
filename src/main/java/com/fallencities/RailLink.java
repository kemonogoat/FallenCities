package com.fallencities;

import com.fallencities.build.B;
import com.fallencities.plan.Terminal;
import com.fallencities.plan.Rail;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackShape;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

/**
 * Une la vía que sale de una estación con la que otro mod haya puesto cerca de su final. Solo mira bloques de vía: no usa
 * clases de esos mods, así que da igual cuál sea o que cambie de versión. Se intenta con los chunks ya cargados.
 *
 * En el hilo del servidor cada paso es pequeño: se miran unos chunks por tick, las rutas se calculan en segundo plano sobre una
 * copia de las vías halladas y se comprueba una por tick. Nunca pasa por encima de bloques con datos ni de construcciones.
 */
final class RailLink extends SavedData {
    /** Hasta dónde se busca vía ajena, contado desde el final de la nuestra, y a los lados. */
    private static final int REACH = 260, SIDE = 190;
    /** Radio de las curvas de 90 grados. */
    private static final int BEND = 11;

    /** Bloques ajenos al terreno que se pueden quitar en toda la obra: una antorcha o una valla sueltas, no una casa. */
    private static final int LOOSE = 6;
    /** Vía mínima para darla por una línea y no por un apartadero de alguien. */
    private static final int LINE = 64;
    /** Segundos de espera tras cada intento fallido. */
    private static final int[] REST = {5, 30, 120, 600};

    private final CompoundTag done;
    private static final Map<BlockPos, Hunt> HUNTS = new HashMap<>();
    private static final Map<BlockPos, Job> JOBS = new HashMap<>();
    /** Lo que más ha tardado un tick de búsqueda y uno de obra, en nanosegundos. */
    static long worstHunt, worstJob;

    private RailLink(CompoundTag t) { done = t; }

    private static RailLink get(ServerLevel l) {
        return l.getDataStorage().computeIfAbsent(new Factory<>(() -> new RailLink(new CompoundTag()), (t, p) -> new RailLink(t.getCompound("done")), DataFixTypes.LEVEL), "fallencities_links");
    }

    @Override public CompoundTag save(CompoundTag t, HolderLookup.Provider p) { t.put("done", done); return t; }

    static void clear() { HUNTS.clear(); JOBS.clear(); }

    /** Cada 20 ticks: qué estaciones tienen a alguien cerca del final de su vía. */
    static void tick(ServerLevel l, WorldPlan plan) {
        Set<Rail> near = new HashSet<>();
        for (ServerPlayer p : l.players()) {
            Rail r = plan.railReady(p.getBlockX(), p.getBlockZ(), REACH);
            if (r != null && r.cells == Terminal.CELLS && Math.hypot(r.stub().getX() - p.getX(), r.stub().getZ() - p.getZ()) < REACH) near.add(r);
        }
        HUNTS.values().forEach(h -> h.near = false);
        for (Rail r : near) if (!JOBS.containsKey(r.stub()) && !get(l).done.contains(key(r.stub()))) HUNTS.computeIfAbsent(r.stub(), k -> new Hunt(plan, r)).near = true;
    }

    /** Cada tick: búsquedas y obras en marcha, a trozos. */
    static void work(ServerLevel l) {
        long t = System.nanoTime();
        for (var e : List.copyOf(HUNTS.entrySet())) {
            Hunt h = e.getValue();
            if (!h.near) continue;
            try { h.step(l); } catch (Throwable x) { FallenCities.LOG.warn("[FallenCities] no se pudo buscar vía para {}", h.r.city.name, x); h.rest(); }
            if (h.ready != null) { HUNTS.remove(e.getKey()); JOBS.put(e.getKey(), new Job(h.r, h.ready, h.tries)); }
        }
        long m = System.nanoTime();
        worstHunt = Math.max(worstHunt, m - t);
        if (JOBS.isEmpty()) return;
        for (var e : List.copyOf(JOBS.entrySet())) {
            Job j = e.getValue();
            int end = -1;
            try { end = j.step(l); } catch (Throwable x) { FallenCities.LOG.warn("[FallenCities] no se pudo unir la vía de {}", j.r.city.name, x); }
            if (end == 0) continue;
            JOBS.remove(e.getKey());
            if (end < 0) { Hunt h = new Hunt(WorldPlan.of(l), j.r); h.tries = j.tries; h.rest(); HUNTS.put(e.getKey(), h); continue; }
            RailLink d = get(l);
            d.done.putString(key(e.getKey()), j.plan.to.toShortString());
            d.setDirty();
            Lines.allow(l, j.chunks);
            Lines.allow(l, j.r.chunks());
        }
        worstJob = Math.max(worstJob, System.nanoTime() - m);
    }

    /** Cómo va el enlace de una estación, para las pruebas. */
    static String state(ServerLevel l, Rail r) {
        String d = get(l).done.getString(key(r.stub()));
        Hunt h = HUNTS.get(r.stub());
        return !d.isEmpty() ? "unida en " + d : JOBS.containsKey(r.stub()) ? "en obras" : h == null ? "nadie cerca" : "buscando, " + h.tries + " fallos, " + h.seen + " vías, espera " + h.wait;
    }

    /** Mitad del enlace elegido y aún sin empezar, para las pruebas; null si no lo hay. */
    static BlockPos halfway(Rail r) {
        Hunt h = HUNTS.get(r.stub());
        if (h == null || h.last == null) return null;
        List<double[]> a = h.last.axis();
        double[] m = a.get(a.size() / 2);
        return BlockPos.containing(m[0] + .5, m[1] + .5, m[2] + .5);
    }

    /** Búsqueda de una estación: mira chunks, calcula rutas fuera del hilo y las comprueba sobre el terreno. */
    private static final class Hunt {
        final WorldPlan world;
        final Rail r;
        boolean near = true;
        int tries, wait, at, seen;
        List<ChunkPos> area;
        Map<BlockPos, Boolean> found = new HashMap<>();
        java.util.concurrent.CompletableFuture<List<Plan>> routes;
        List<Plan> list;
        Plan best, last, ready;
        double top;

        Hunt(WorldPlan w, Rail r) { world = w; this.r = r; }

        /** Vuelta a empezar, cada vez más tarde. */
        void rest() { again(REST[Math.min(tries++, REST.length - 1)]); }

        private void again(int s) { wait = s * 20; area = null; routes = null; list = null; best = null; at = 0; found = new HashMap<>(); }

        void step(ServerLevel l) {
            if (wait > 0) { wait--; return; }
            if (area == null) { area = area(r); return; }
            if (routes == null) {
                for (int n = 0; n < 12 && at < area.size(); n++) scan(l, r, area.get(at++), found);
                if (at < area.size()) return;
                seen = found.size();
                if (found.size() < LINE) { again(30); return; } // aún no hay nada que unir: mirar es barato
                Map<BlockPos, Boolean> copy = Map.copyOf(found);
                routes = java.util.concurrent.CompletableFuture.supplyAsync(() -> search(world, r, copy), net.minecraft.Util.backgroundExecutor());
                return;
            }
            if (!routes.isDone()) return;
            if (list == null) { list = routes.join(); at = 0; top = 1e9; return; }
            if (at < list.size() && list.get(at).len < top) {
                Plan p = list.get(at++);
                double v = p.len + cost(l, r, p);
                if (v < top) { top = v; best = p; }
                return;
            }
            Plan now = best, old = last;
            last = now;
            if (now == null) rest();
            else if (old != null && now.to.equals(old.to)) ready = now; // dos veces lo mismo: la vía ajena ya no está a medio poner
            else again(5);
        }
    }

    private static String key(BlockPos p) { return p.getX() + "," + p.getZ(); }

    /* ---------- trazado ---------- */

    /** Enlace pensado: tramos rectos {f0, q0, f1, q1, y}, curvas y puntos del eje {x, y, z}. */
    private static final class Plan {
        final Terminal h;
        final List<int[]> straight = new ArrayList<>();
        final List<BezierConnection> curves = new ArrayList<>();
        BlockPos to;
        /** Posición y sentido actuales mientras se traza: df, dq en {-1, 0, 1}. */
        int f, q, y, df = 1, dq, len;

        Plan(Terminal h, int f, int q, int y) { this.h = h; this.f = f; this.q = q; this.y = y; }

        BlockPos pos(int f, int q, int y) { return new BlockPos(h.x(f, q), y, h.z(f, q)); }

        Vec3 way(int f, int q, int s) { return new Vec3(s * (f * h.dx() - q * h.dz()), 0, s * (f * h.dz() + q * h.dx())); }

        /** Avanza n bloques en recto subiendo dy, con cuestas de 1:7 o más suaves. False si no cabe. */
        boolean ahead(int n, int dy) {
            if (n < 0) return false;
            int k = (Math.abs(dy) + 3) / 4, need = 0;
            int[] d = new int[k];
            for (int i = 0, left = dy; i < k; i++) { d[i] = Math.max(-4, Math.min(4, left)); left -= d[i]; need += ramp(d[i]) + 2; }
            if (need > n) return false;
            for (int e : d) { turn(ramp(e), 0, e, df, dq); go(2); }
            go(n - need);
            return true;
        }

        private static int ramp(int d) { return Math.max(12, Math.abs(d) * 7); }

        private void go(int n) { straight.add(new int[]{f, q, f + df * n, q + dq * n, y}); f += df * n; q += dq * n; len += n; }

        /** Curva: a hacia delante y b hacia la derecha, saliendo en el sentido (ef, eq). */
        void turn(int a, int b, int dy, int ef, int eq) {
            int nf = f + df * a - dq * b, nq = q + dq * a + df * b;
            BezierConnection c = Rail.bend(pos(f, q, y), pos(nf, nq, y + dy), way(df, dq, 1), way(ef, eq, -1));
            curves.add(c);
            f = nf; q = nq; y += dy; df = ef; dq = eq; len += (int) c.getLength();
        }

        void quarter(int side) { turn(BEND, BEND * side, 0, -dq * side, df * side); }

        /** Cambio de vía de u bloques hacia side. */
        void shift(int u, int side) { turn(Math.max(10, (int) Math.ceil(u * 2.3)), u * side, 0, df, dq); }

        /** Columnas de la obra: x, z, altura de la vía, distancia al eje y si es de una carretera nuestra. */
        final List<double[]> cols = new ArrayList<>();
        final Set<ChunkPos> chunks = new LinkedHashSet<>();

        /** Junto a la vía ajena no se toca nada suyo. */
        boolean theirs(int x, int z) { return Math.max(Math.abs(x - to.getX()), Math.abs(z - to.getZ())) < 16; }

        /** Reparte la obra en columnas. False si pasaría por una ciudad o por la propia estación. */
        boolean prepare(WorldPlan w, Rail r) {
            Map<Long, double[]> m = new java.util.LinkedHashMap<>();
            for (double[] a : axis()) {
                int x = (int) Math.round(a[0]), z = (int) Math.round(a[2]);
                if (h.f(x, z) < Terminal.END - 40 || w.inCity(x, z, 20)) return false;
                for (int i = -8; i <= 8; i += 8) for (int j = -8; j <= 8; j += 8) chunks.add(new ChunkPos(x + i >> 4, z + j >> 4));
                for (int i = -7; i <= 7; i++) for (int j = -7; j <= 7; j++) {
                    double d = Math.hypot(x + i - a[0], z + j - a[2]);
                    double[] o = m.get(com.fallencities.util.Memo.key(x + i, z + j));
                    if (d <= 7 && (o == null || d < o[3])) m.put(com.fallencities.util.Memo.key(x + i, z + j), new double[]{x + i, z + j, a[1], d, 0});
                }
            }
            for (double[] o : m.values()) {
                if (o[3] <= Rail.HW) { var c = w.cols((int) o[0] >> 4, (int) o[1] >> 4); int k = c.i((int) o[0], (int) o[1]); if (c.kind[k] == com.fallencities.plan.Cols.ROAD && Math.abs(c.h2[k] / 2.0 - (o[2] - 1)) <= 1) o[4] = 1; }
                cols.add(o);
            }
            return true;
        }

        List<double[]> axis() {
            List<double[]> l = new ArrayList<>();
            for (int[] s : straight) { int n = Math.max(Math.abs(s[2] - s[0]), Math.abs(s[3] - s[1])); for (int i = 0; i <= n; i++) { int a = s[0] + Integer.signum(s[2] - s[0]) * i, b = s[1] + Integer.signum(s[3] - s[1]) * i; l.add(new double[]{h.x(a, b), s[4], h.z(a, b)}); } }
            for (BezierConnection c : curves) { int m = (int) (c.getLength() * 1.4) + 1; for (int i = 0; i <= m; i++) { Vec3 v = c.getPosition(i / (double) m); l.add(new double[]{v.x - .5, v.y, v.z - .5}); } }
            return l;
        }
    }

    /** Chunks donde se busca vía ajena, de cerca a lejos. */
    private static List<ChunkPos> area(Rail r) {
        Terminal h = r.h;
        BlockPos stub = r.stub();
        int f0 = h.f(stub.getX(), stub.getZ()), q0 = h.q(stub.getX(), stub.getZ());
        int ax = h.x(f0 - 30, q0 - SIDE), az = h.z(f0 - 30, q0 - SIDE), bx = h.x(f0 + REACH, q0 + SIDE), bz = h.z(f0 + REACH, q0 + SIDE);
        List<ChunkPos> l = new ArrayList<>();
        for (int cx = Math.min(ax, bx) >> 4; cx <= Math.max(ax, bx) >> 4; cx++) for (int cz = Math.min(az, bz) >> 4; cz <= Math.max(az, bz) >> 4; cz++) l.add(new ChunkPos(cx, cz));
        return l;
    }

    /** Apunta las vías rectas ajenas de un chunk ya cargado: posición -> si va en nuestro sentido. */
    private static void scan(ServerLevel l, Rail r, ChunkPos k, Map<BlockPos, Boolean> found) {
        LevelChunk c = l.getChunkSource().getChunkNow(k.x, k.z);
        if (c == null) return;
        LevelChunkSection[] ss = c.getSections();
        for (int i = 0; i < ss.length; i++) {
            if (ss[i].hasOnlyAir() || !ss[i].maybeHas(s -> s.getBlock() instanceof ITrackBlock)) continue;
            int y0 = c.getSectionYFromSectionIndex(i) << 4;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                BlockState s = ss[i].getBlockState(x, y, z);
                if (!(s.getBlock() instanceof ITrackBlock) || !s.hasProperty(TrackBlock.SHAPE) || !s.hasProperty(TrackBlock.HAS_BE)) continue;
                TrackShape t = s.getValue(TrackBlock.SHAPE);
                BlockPos p = new BlockPos((k.x << 4) + x, y0 + y, (k.z << 4) + z);
                if ((t == TrackShape.XO || t == TrackShape.ZO) && !r.owns(p)) found.put(p, t == TrackShape.XO == (r.h.dx() != 0));
            }
        }
    }

    /** Rutas posibles, de la más corta a la más larga. No mira el mundo: solo las vías halladas y el plano. */
    private static List<Plan> search(WorldPlan w, Rail r, Map<BlockPos, Boolean> found) {
        Terminal h = r.h;
        BlockPos stub = r.stub();
        int f0 = h.f(stub.getX(), stub.getZ()), q0 = h.q(stub.getX(), stub.getZ());
        Set<Integer> heights = new HashSet<>();
        found.keySet().forEach(p -> heights.add(p.getY()));
        List<Plan> all = new ArrayList<>();
        for (int y : heights) for (int d = 0; d <= REACH - 30; d += 2) for (int kind = 0; kind < 3; kind++) for (int s = -1; s <= 1; s += 2) all.addAll(routes(h, f0, q0, stub.getY(), y, d, kind, s, found));
        all.sort(java.util.Comparator.comparingInt(p -> p.len + p.curves.size() * 6));
        List<Plan> l = new ArrayList<>(all.subList(0, Math.min(120, all.size())));
        l.removeIf(p -> !p.prepare(w, r));
        return l;
    }

    /**
     * Enlaces que empiezan con d bloques rectos. kind 0 = media vuelta de 90 grados a una vía que cruza; 1 = cambio de vía a una
     * paralela cercana; 2 = dos curvas de 90 hasta una paralela lejana.
     */
    private static List<Plan> routes(Terminal h, int f, int q, int y0, int y, int d, int kind, int s, Map<BlockPos, Boolean> found) {
        List<Plan> out = new ArrayList<>();
        if (kind == 0) {
            Plan p = new Plan(h, f, q, y0);
            if (!p.ahead(d, y - y0)) return out;
            p.quarter(s);
            for (int i = 0; i <= 60; i++) if (Boolean.FALSE.equals(found.get(p.pos(p.f, p.q + s * i, y)))) { if (i > 0) p.go(i - 1); return end(out, p, p.pos(p.f, i > 0 ? p.q + s : p.q, y)); }
        } else if (kind == 1) for (int u = 0; u <= 12; u++) {
            if (u == 1 || u == 0 && s > 0) continue;
            Plan p = new Plan(h, f, q, y0);
            if (!p.ahead(d, y - y0)) return out;
            if (u > 0) p.shift(u, s);
            BlockPos k = p.pos(u > 0 ? p.f : p.f + 1, p.q, y);
            if (Boolean.TRUE.equals(found.get(k))) end(out, p, k);
        } else for (int far = 2 * BEND; far <= SIDE; far++) {
            int e = f + d + 2 * BEND; // donde se posa la segunda curva
            if (!Boolean.TRUE.equals(found.get(new BlockPos(h.x(e, q + s * far), y, h.z(e, q + s * far))))) continue;
            Plan p = new Plan(h, f, q, y0);
            if (p.ahead(d, y - y0)) p.quarter(s);
            else { // la cuesta, en el tramo de lado
                p = new Plan(h, f, q, y0);
                p.ahead(d, 0);
                p.quarter(s);
                if (!p.ahead(far - 2 * BEND, y - y0)) continue;
            }
            int left = far - Math.abs(p.q - q) - BEND;
            if (left > 0) p.go(left);
            p.quarter(-s);
            end(out, p, p.pos(p.f, p.q, y));
        }
        return out;
    }

    private static List<Plan> end(List<Plan> l, Plan p, BlockPos to) { p.to = to; l.add(p); return l; }

    /**
     * Cuánto estorba lo que hay en todo el ancho de la obra. Infinito si pisa un bloque con datos (cofres, máquinas, camas), más de
     * unos pocos bloques puestos a mano, otras vías o chunks sin cargar.
     */
    private static double cost(ServerLevel l, Rail r, Plan p) {
        double v = p.curves.size() * 6;
        int loose = 0;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        LevelChunk c = null;
        for (double[] o : p.cols) {
            int x = (int) o[0], z = (int) o[1], y = floor(o[2]);
            if (c == null || c.getPos().x != x >> 4 || c.getPos().z != z >> 4) c = l.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (c == null) return 1e9;
            boolean core = o[3] <= Rail.HW, theirs = p.theirs(x, z), road = o[4] > 0;
            for (int i = core ? -1 : 0; i <= 5; i++) {
                BlockState s = c.getBlockState(m.set(x, y + i, z));
                if (s.isAir()) continue;
                if (s.getBlock() instanceof ITrackBlock) { if (!theirs && !r.owns(m)) return 1e9; continue; }
                if (s.hasBlockEntity()) { if (!theirs) return 1e9; v += 30; continue; }
                if (!core) continue;
                if (theirs) { if (i > 0 && !free(s) && !natural(s)) v += 4; continue; }
                if (natural(s) || free(s) && !(s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES)) || wild(c, m, s)) { if (i > 0 && natural(s)) v += .03; continue; }
                if (road && i <= 1) continue;
                if (++loose > LOOSE) return 1e9;
                v += 4;
            }
            if (o[3] < .8 && free(c.getBlockState(m.set(x, y - 5, z)))) v += .5;
        }
        return v;
    }

    /** ¿Tronco u hojas de un árbol de verdad, y no de una cabaña? */
    private static boolean wild(LevelChunk c, BlockPos p, BlockState s) {
        if (s.is(BlockTags.LEAVES)) return !s.hasProperty(net.minecraft.world.level.block.LeavesBlock.PERSISTENT) || !s.getValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT);
        if (!s.is(BlockTags.LOGS)) return false;
        for (int i = 1; i < 24; i++) { BlockState o = c.getBlockState(p.above(i)); if (o.is(BlockTags.LEAVES)) return wild(c, p, o); if (!o.is(BlockTags.LOGS)) return false; }
        return false;
    }

    private static int floor(double y) { return Math.floorDiv((int) Math.floor(2 * (y - 1) + .01), 2); }

    private static boolean free(BlockState s) { return s.isAir() || s.canBeReplaced() || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS); }

    private static boolean natural(BlockState s) { return s.is(BlockTags.DIRT) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.SAND) || s.is(BlockTags.TERRACOTTA) || s.is(BlockTags.SNOW) || s.is(net.minecraft.world.level.block.Blocks.GRAVEL) || s.is(net.minecraft.world.level.block.Blocks.SANDSTONE); }

    /* ---------- obra ---------- */

    private static final class Job {
        final Rail r;
        final Plan plan;
        final List<double[]> cols;
        final Set<ChunkPos> chunks;
        final int tries;
        int at, wait;

        Job(Rail r, Plan p, int tries) { this.r = r; plan = p; cols = p.cols; chunks = p.chunks; this.tries = tries; }

        /** 1 = acabado, 0 = sigue, -1 = no se puede. */
        int step(ServerLevel l) {
            if (at == 0 || at >= cols.size()) {
                // primero, nuestra línea apuntada en la red: así Create no la recorre al unirla
                if (wait++ % 20 != 0) return wait > 1200 ? -1 : 0;
                chunks.forEach(p -> l.getChunkSource().addRegionTicket(Trains.RAILS, p, 0, p));
                for (ChunkPos p : chunks) if (l.getChunkSource().getChunkNow(p.x, p.z) == null) return 0;
                if (!Trains.rails(l, r.chunks(), at == 0 ? List.of(r.first()) : List.of())) return 0;
                wait = 0;
                if (at == 0 && cost(l, r, plan) > 1e8) return -1; // alguien ha construido ahí entretanto
            }
            for (int n = 0; n < 40 && at < cols.size(); n++, at++) column(l, cols.get(at));
            if (at < cols.size()) return 0;
            tracks(l);
            FallenCities.LOG.info("[FallenCities] la vía de {} queda unida a la red en {} ({} bloques)", r.city.name, plan.to.toShortString(), plan.len);
            return 1;
        }

        private void column(ServerLevel l, double[] c) {
            int x = (int) c[0], z = (int) c[1], h2 = (int) Math.floor(2 * (c[2] - 1) + .01), y = Math.floorDiv(h2, 2);
            double d = c[3];
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            if (l.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) return;
            boolean core = d <= Rail.HW;
            // junto a la vía ajena no se toca nada suyo
            boolean theirs = plan.theirs(x, z);
            int up = core ? 5 : (int) (d - Rail.HW) + 1;
            for (int i = core ? 1 : up; i <= (core ? 5 : up + 5); i++) {
                BlockState s = l.getBlockState(p.set(x, y + i, z));
                if (s.isAir() || s.hasBlockEntity() || s.getBlock() instanceof ITrackBlock || theirs && !free(s) && !natural(s) || !core && !natural(s) && !free(s)) continue;
                if (!core && i > up + 3 && natural(s)) break;
                l.setBlock(p, B.AIR, Block.UPDATE_CLIENTS);
            }
            int top = core ? y : y - (int) Math.ceil(d - Rail.HW);
            BlockState own = l.getBlockState(p.set(x, top, z));
            if (core) {
                if (own.hasBlockEntity() || own.getBlock() instanceof ITrackBlock || theirs && !free(own) && !natural(own)) return;
                l.setBlock(p, c[4] > 0 ? B.s("gray_concrete") : d < 2.4 ? B.mix("andesite*4,cobblestone*2,tuff*2,stone").at(r.seed, x, y, z) : B.s("coarse_dirt"), Block.UPDATE_CLIENTS);
                if ((h2 & 1) != 0 && l.getBlockState(p.set(x, y + 1, z)).isAir()) l.setBlock(p, B.s("andesite_slab"), Block.UPDATE_CLIENTS);
            } else if (free(own)) l.setBlock(p, B.s("grass_block"), Block.UPDATE_CLIENTS);
            else return;
            // terraplén hasta el suelo, o pilas si queda muy alto
            int deep = 0;
            while (deep < 40 && free(l.getBlockState(p.set(x, top - 1 - deep, z)))) deep++;
            boolean pier = d < 1.5 && Math.floorMod(x + z, 9) < 2;
            for (int i = 1; i <= deep; i++) if (deep <= 9 || i == 1 && core || pier) l.setBlock(p.set(x, top - i, z), deep > 9 ? B.s(Rand.at(r.seed, x, top - i, z) < .7 ? "bricks" : "stone_bricks") : B.s("dirt"), Block.UPDATE_CLIENTS);
            else if (!core) { l.setBlock(p.set(x, top, z), B.AIR, Block.UPDATE_CLIENTS); break; }
        }

        private void tracks(ServerLevel l) {
            for (int[] s : plan.straight) {
                int n = Math.max(Math.abs(s[2] - s[0]), Math.abs(s[3] - s[1])), a = Integer.signum(s[2] - s[0]), b = Integer.signum(s[3] - s[1]);
                for (int i = 0; n > 0 && i <= n; i++) put(l, plan.pos(s[0] + a * i, s[1] + b * i, s[4]), (a != 0) == (plan.h.dx() != 0));
            }
            for (BezierConnection c : plan.curves) {
                BlockPos p = c.bePositions.getFirst(), q = c.bePositions.getSecond();
                TrackBlockEntity a = end(l, p, c.axes.getFirst()), b = end(l, q, c.axes.getSecond());
                if (a == null || b == null) continue;
                a.addConnection(c);
                b.addConnection(c.secondary());
            }
        }

        private static void put(ServerLevel l, BlockPos p, boolean x) {
            if (l.getBlockState(p).getBlock() instanceof ITrackBlock) return;
            Keep.forget(p, 0);
            l.setBlock(p, B.s("create:track[shape=" + (x ? "xo" : "zo") + "]"), Block.UPDATE_ALL);
        }

        private static TrackBlockEntity end(ServerLevel l, BlockPos p, Vec3 axis) {
            put(l, p, Math.abs(axis.x) > .5);
            BlockState s = l.getBlockState(p);
            if (!s.getValue(TrackBlock.HAS_BE)) l.setBlock(p, s.setValue(TrackBlock.HAS_BE, true), Block.UPDATE_ALL);
            return l.getBlockEntity(p) instanceof TrackBlockEntity t ? t : null;
        }
    }
}
