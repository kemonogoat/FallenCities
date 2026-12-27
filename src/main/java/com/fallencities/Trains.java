package com.fallencities;

import com.fallencities.gen.MetroGen;
import com.fallencities.plan.City;
import com.fallencities.plan.Metro;
import com.fallencities.plan.Rail;
import com.fallencities.plan.WorldPlan;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackPropagator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

/** Pone en marcha, una sola vez, el tren de la primera estación de cada línea de metro y el de cada estación de superficie, cuando se acerca alguien. */
final class Trains extends SavedData {
    /**
     * Un tren por montar. at = bloque de estación; el tren sale de él hacia dir y ocupa len bloques; name = nombre de la parada.
     * cars = vagones que tiene que llevar; chunks = los de toda la vía unida; tracks = un bloque de cada vía que hay que apuntar en la red; end = estación de destino, o null.
     * line = nombre de la línea que comparten dos estaciones de superficie, o null: unida una vez, la otra estación ya no la pide entera.
     */
    record Stop(BlockPos at, Direction dir, int len, int cars, String name, List<ChunkPos> chunks, List<BlockPos> tracks, BlockPos end, String line) {}

    private final CompoundTag done;
    private static final Map<BlockPos, Integer> TRIES = new HashMap<>();
    /** Caduca solo si se deja de pedir. */
    static final TicketType<ChunkPos> RAILS = TicketType.create("fallencities_rails", java.util.Comparator.comparingLong(ChunkPos::toLong), 100);

    private Trains(CompoundTag t) { done = t; }

    private static Trains get(ServerLevel l) {
        return l.getDataStorage().computeIfAbsent(new Factory<>(() -> new Trains(new CompoundTag()), (t, p) -> new Trains(t.getCompound("done")), DataFixTypes.LEVEL), "fallencities_trains");
    }

    @Override public CompoundTag save(CompoundTag t, HolderLookup.Provider p) { t.put("done", done); return t; }

    static void tick(ServerLevel l, WorldPlan plan) {
        if (!FCConfig.TRAINS.get() || l.players().isEmpty() || Models.cars().isEmpty()) return;
        CompoundTag done = get(l).done;
        Map<BlockPos, java.util.function.BooleanSupplier> near = new java.util.LinkedHashMap<>(); // un intento por tren y pasada, haya los jugadores que haya
        for (ServerPlayer p : l.players()) {
            BlockPos at = p.blockPosition();
            City c = plan.cityReady(at.getX(), at.getZ(), 0);
            com.fallencities.plan.Crater k = com.fallencities.plan.Crater.of(plan, c); // un cráter o una grieta pueden haberse llevado la vía
            com.fallencities.plan.Rift g = com.fallencities.plan.Rift.of(plan, c);
            if (c != null) for (Metro m : c.metro) if (!m.stations.isEmpty() && m.stations.get(0).works() && (k == null || !k.cuts(m)) && (g == null || !g.cuts(m)) && pos(m).distManhattan(at) <= 112 && !done.contains(key(pos(m)))) near.putIfAbsent(pos(m), () -> attempt(l, stop(m)));
            Rail r = plan.railReady(at.getX(), at.getZ(), 64);
            if (r != null && r.stop().distManhattan(at) <= 160 && !done.contains(key(r.stop()))) near.putIfAbsent(r.stop(), () -> attempt(l, stop(r)));
        }
        for (var t : near.values()) if (t.getAsBoolean()) return; // de uno en uno: montar uno largo cuesta un tick entero
    }

    /** Devuelve si ha llegado a montar algo en esta pasada. */
    private static boolean attempt(ServerLevel l, Stop k) { wake(l, k); return get(l).done.contains(key(k.at)); }

    private static String key(BlockPos p) { return p.getX() + "," + p.getZ(); }

    static void clear() { TRIES.clear(); FAR.clear(); SEEDS.clear(); }

    private static BlockPos pos(Metro m) {
        int u = m.stations.get(0).u() + MetroGen.STOP;
        return m.alongX ? new BlockPos(u, m.y + 3, m.line + 7) : new BlockPos(m.line + 7, m.y + 3, u);
    }

    static Stop stop(Metro m) {
        List<ChunkPos> l = new ArrayList<>();
        for (long[] c : m.rails) l.add(new ChunkPos((int) c[0], (int) c[1])); // también los de la curva, si la vía gira
        int u = m.stations.get(0).u();
        List<Models.Part> p = MetroGen.parts(m, m.stations.get(0));
        List<BlockPos> t = new ArrayList<>();
        for (int o = -3; o <= 3; o += 6) t.add(m.alongX ? new BlockPos(u, m.y, m.line + o) : new BlockPos(m.line + o, m.y, u));
        return new Stop(pos(m), m.alongX ? Direction.EAST : Direction.SOUTH, Models.length(p), p.size(), m.stations.get(0).name(), l, t, m.end == null ? null : new BlockPos(m.end[0], m.y + 3, m.end[1]), null);
    }

    static Stop stop(Rail r) {
        var a = r.h.site();
        var b = r.h.mate();
        boolean first = r.head();
        String line = "linea " + (first ? a.gx() + " " + a.gz() + " " + b.gx() + " " + b.gz() : b.gx() + " " + b.gz() + " " + a.gx() + " " + a.gz());
        return new Stop(r.stop(), r.out(), 78, first ? r.train().size() : 0, r.city.name, r.chunks(), List.of(r.first()), null, line);
    }

    /**
     * Apunta las vías en la red de Create, que las recorre enteras: si faltara algún chunk lo generaría en el acto y
     * pararía el servidor. Por eso se piden antes en segundo plano y se espera a tenerlos todos.
     */
    static boolean rails(ServerLevel l, List<ChunkPos> chunks, List<BlockPos> tracks) {
        int missing = 0;
        for (ChunkPos p : chunks) {
            // por tandas: una línea entre ciudades son cientos de chunks y pedirlos de golpe frenaría a los jugadores
            boolean here = l.getChunkSource().getChunkNow(p.x, p.z) != null;
            if (!here) missing++;
            if (here || missing <= BATCH) l.getChunkSource().addRegionTicket(RAILS, p, 0, p);
        }
        if (missing > 0) return false;
        List<BlockPos> way = reach(l, tracks);
        if (way == null) return false;
        // Create deja de seguir la vía a las mil piezas: se le apunta por trozos a lo largo, uno por llamada para no notarse
        int i = SEEDS.getOrDefault(tracks.get(0), 0);
        for (BlockPos p : i == 0 ? tracks : List.of(way.get(Math.min(i * STEP, way.size() - 1)))) if (l.getBlockState(p).getBlock() instanceof ITrackBlock) TrackPropagator.onRailAdded(l, p, l.getBlockState(p));
        if (i * STEP < way.size() - 1) { SEEDS.put(tracks.get(0), i + 1); return false; }
        SEEDS.remove(tracks.get(0));
        return true;
    }

    /** Chunks sin cargar que se piden a la vez, y los que puede llegar a pedir una sola vía: más allá no se une. */
    private static final int BATCH = 32, REACH = 6000, STEP = 300;
    private static final Map<BlockPos, Integer> SEEDS = new HashMap<>();
    private static final java.util.Set<BlockPos> FAR = new java.util.HashSet<>();

    /**
     * La vía que Create va a recorrer, de cerca a lejos, o null si aún no está toda cargada. Sigue la vía de verdad, que puede ir más lejos de lo planeado (mundos
     * empezados con otra versión, vías de jugadores), sin leer nunca un chunk que falte: lo pide en segundo plano.
     */
    private static List<BlockPos> reach(ServerLevel l, List<BlockPos> tracks) {
        if (FAR.containsAll(tracks) && !tracks.isEmpty()) return null;
        Map<Long, net.minecraft.world.level.chunk.LevelChunk> got = new HashMap<>();
        java.util.ArrayDeque<BlockPos> q = new java.util.ArrayDeque<>(tracks);
        java.util.Set<BlockPos> seen = new java.util.LinkedHashSet<>(tracks);
        List<ChunkPos> miss = new ArrayList<>();
        while (!q.isEmpty()) {
            BlockPos p = q.poll();
            for (int x = p.getX() - 1 >> 4; x <= p.getX() + 1 >> 4; x++) for (int z = p.getZ() - 1 >> 4; z <= p.getZ() + 1 >> 4; z++) {
                long k = ChunkPos.asLong(x, z);
                if (!got.containsKey(k)) { var c = l.getChunkSource().getChunkNow(x, z); got.put(k, c); if (c == null) miss.add(new ChunkPos(x, z)); }
            }
            var own = got.get(ChunkPos.asLong(p));
            if (own == null || !(own.getBlockState(p).getBlock() instanceof ITrackBlock)) continue;
            if (own.getBlockEntity(p) instanceof com.simibubi.create.content.trains.track.TrackBlockEntity b) for (BlockPos o : b.getConnections().keySet()) if (seen.add(o.immutable())) q.add(o.immutable());
            for (BlockPos o : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) {
                var c = got.get(ChunkPos.asLong(o));
                if (c != null && !seen.contains(o) && c.getBlockState(o).getBlock() instanceof ITrackBlock) { BlockPos n = o.immutable(); seen.add(n); q.add(n); }
            }
        }
        if (miss.isEmpty()) return new ArrayList<>(seen);
        if (got.size() > REACH) {
            FAR.addAll(tracks);
            FallenCities.LOG.warn("[FallenCities] la vía de {} sigue más de {} chunks: no se une y ese tren no sale", tracks.get(0).toShortString(), REACH);
            return null;
        }
        for (ChunkPos p : got.keySet().stream().map(ChunkPos::new).toList()) l.getChunkSource().addRegionTicket(RAILS, p, 0, p); // también los que ya están, que no se vayan
        FallenCities.LOG.debug("[FallenCities] la vía sigue {} chunks más allá, hacia {}: se esperan antes de unirla", miss.size(), miss.get(0));
        return null;
    }

    /** Devuelve true si el tren quedó montado (ahora o antes). */
    static boolean wake(ServerLevel l, Stop k) {
        BlockPos at = k.at;
        String key = key(at);
        Trains data = get(l);
        if (data.done.contains(key)) return data.done.getBoolean(key);
        // el tren puede llegar más allá de lo que ve el jugador: se piden solo los chunks que pisa, y caducan al acabar
        boolean here = true;
        for (int i = 0; i <= k.len + 15; i += 16) {
            BlockPos p = at.relative(k.dir, Math.min(i, k.len));
            if (l.isPositionEntityTicking(p)) continue;
            here = false;
            if (i > 0) l.getChunkSource().addRegionTicket(RAILS, new ChunkPos(p), 2, new ChunkPos(p));
        }
        // una estación solo se apunta en la red con su chunk activo: sin esto el tren no tendría adónde ir hasta que alguien pasara por allí
        if (k.end != null && !l.isPositionEntityTicking(k.end)) { here = false; l.getChunkSource().addRegionTicket(RAILS, new ChunkPos(k.end), 2, new ChunkPos(k.end)); }
        if (!here) return false;
        if (!(l.getBlockEntity(at) instanceof StationBlockEntity s)) return false;
        if (!TRIES.containsKey(at) && (k.line == null || !data.done.contains(k.line))) {
            long t0 = System.nanoTime();
            if (!rails(l, k.chunks, k.tracks)) return false;
            if (k.line != null) { data.done.putBoolean(k.line, true); data.setDirty(); FallenCities.LOG.info("[FallenCities] {} unida por vía con la estación de enfrente ({} chunks, {} ms)", k.name, k.chunks.size(), (System.nanoTime() - t0) / 1000000); }
        }
        int n = TRIES.merge(at, 1, Integer::sum);
        if (n < 3) return false; // deja que la estación encuentre su vía
        if (k.cars == 0) { // la otra punta: solo se une y se le pone nombre, el tren vendrá
            if (s.getStation() == null && n < 12) return false;
            if (s.getStation() != null) s.getStation().name = k.name;
            data.done.putBoolean(key, true);
            data.setDirty();
            TRIES.remove(at);
            return true;
        }
        boolean ok = false;
        int cars = 0;
        long t = System.nanoTime();
        try {
            if (s.edgePoint.hasValidTrack() && s.getStation() != null) {
                s.getStation().name = k.name;
                for (int i = 0; i <= k.len + 15; i += 16) Keep.forget(at.relative(k.dir, Math.min(i, k.len)), 1); // sus bloques dejan de estar: que no los devuelva
                s.enterAssemblyMode(null);
                s.assemble(new java.util.UUID(0, 0));
                s.exitAssemblyMode();
                var got = s.getStation().getPresentTrain();
                ok = got != null;
                if (ok) cars = got.carriages.size();
            }
        } catch (Throwable e) { FallenCities.LOG.warn("[FallenCities] no se pudo montar el tren en {}", at, e); n = 99; }
        if (!ok && n < 12) return false;
        if (!ok) FallenCities.LOG.warn("[FallenCities] tren de {}: vía {}, estación {}, {}", k.name, s.edgePoint.hasValidTrack(), s.getStation() != null, s.saveWithoutMetadata(l.registryAccess()).get("LastException"));
        if (ok && cars != k.cars) FallenCities.LOG.warn("[FallenCities] tren de {}: se ha montado con {} vagones de {}", k.name, cars, k.cars);
        data.done.putBoolean(key, ok);
        data.setDirty();
        TRIES.remove(at);
        FallenCities.LOG.info("[FallenCities] tren de {} en {}: {} ({} vagones, {} bloques, {} ms)", k.name, at.toShortString(), ok ? "en servicio" : "averiado", k.cars, k.len, (System.nanoTime() - t) / 1000000);
        return ok;
    }
}
