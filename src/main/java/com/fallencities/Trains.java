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
     * chunks = los de toda la vía unida; tracks = un bloque de cada vía que hay que apuntar en la red.
     */
    record Stop(BlockPos at, Direction dir, int len, String name, List<ChunkPos> chunks, List<BlockPos> tracks) {}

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
        if (!FCConfig.TRAINS.get()) return;
        Map<BlockPos, Runnable> near = new java.util.LinkedHashMap<>(); // un intento por tren y pasada, haya los jugadores que haya
        for (ServerPlayer p : l.players()) {
            BlockPos at = p.blockPosition();
            City c = plan.cityReady(at.getX(), at.getZ(), 0);
            if (c != null) for (Metro m : c.metro) if (pos(m).distManhattan(at) <= 112) near.putIfAbsent(pos(m), () -> wake(l, stop(m)));
            Rail r = plan.railReady(at.getX(), at.getZ(), 64);
            if (r != null && r.stop().distManhattan(at) <= 160) near.putIfAbsent(r.stop(), () -> wake(l, stop(r)));
        }
        near.values().forEach(Runnable::run);
    }

    static void clear() { TRIES.clear(); }

    private static BlockPos pos(Metro m) {
        int u = m.stations.get(0).u() + MetroGen.STOP;
        return m.alongX ? new BlockPos(u, m.y + 3, m.line + 7) : new BlockPos(m.line + 7, m.y + 3, u);
    }

    static Stop stop(Metro m) {
        List<ChunkPos> l = new ArrayList<>();
        for (int c = m.first() - 3 >> 4; c <= m.last() + 3 >> 4; c++) for (int o = -4; o <= 4; o += 8) {
            ChunkPos p = m.alongX ? new ChunkPos(c, m.line + o >> 4) : new ChunkPos(m.line + o >> 4, c);
            if (!l.contains(p)) l.add(p);
        }
        int u = m.stations.get(0).u();
        List<BlockPos> t = new ArrayList<>();
        for (int o = -3; o <= 3; o += 6) t.add(m.alongX ? new BlockPos(u, m.y, m.line + o) : new BlockPos(m.line + o, m.y, u));
        return new Stop(pos(m), m.alongX ? Direction.EAST : Direction.SOUTH, MetroGen.ROOM, m.stations.get(0).name(), l, t);
    }

    static Stop stop(Rail r) { return new Stop(r.stop(), r.out(), 78, r.city.name, r.chunks(), List.of(r.first())); }

    /**
     * Apunta las vías en la red de Create, que las recorre enteras: si faltara algún chunk lo generaría en el acto y
     * pararía el servidor. Por eso se piden antes en segundo plano y se espera a tenerlos todos.
     */
    static boolean rails(ServerLevel l, List<ChunkPos> chunks, List<BlockPos> tracks) {
        boolean all = true;
        for (ChunkPos p : chunks) {
            l.getChunkSource().addRegionTicket(RAILS, p, 0, p);
            all &= l.getChunkSource().getChunkNow(p.x, p.z) != null;
        }
        if (!all) return false;
        for (BlockPos p : tracks) if (l.getBlockState(p).getBlock() instanceof ITrackBlock) TrackPropagator.onRailAdded(l, p, l.getBlockState(p));
        return true;
    }

    /** Devuelve true si el tren quedó montado (ahora o antes). */
    static boolean wake(ServerLevel l, Stop k) {
        BlockPos at = k.at;
        String key = at.getX() + "," + at.getZ();
        Trains data = get(l);
        if (data.done.contains(key)) return data.done.getBoolean(key);
        for (int i = 0; i <= k.len + 15; i += 16) if (!l.isPositionEntityTicking(at.relative(k.dir, Math.min(i, k.len)))) return false;
        if (!(l.getBlockEntity(at) instanceof StationBlockEntity s)) return false;
        if (!TRIES.containsKey(at) && !rails(l, k.chunks, k.tracks)) return false;
        int n = TRIES.merge(at, 1, Integer::sum);
        if (n < 3) return false; // deja que la estación encuentre su vía
        boolean ok = false;
        try {
            if (s.edgePoint.hasValidTrack() && s.getStation() != null) {
                s.getStation().name = k.name;
                s.enterAssemblyMode(null);
                s.assemble(new java.util.UUID(0, 0));
                s.exitAssemblyMode();
                ok = s.getStation().getPresentTrain() != null;
            }
        } catch (Throwable e) { FallenCities.LOG.warn("[FallenCities] no se pudo montar el tren en {}", at, e); n = 99; }
        if (!ok && n < 12) return false;
        data.done.putBoolean(key, ok);
        data.setDirty();
        TRIES.remove(at);
        FallenCities.LOG.info("[FallenCities] tren de {} en {}: {}", k.name, at.toShortString(), ok ? "en servicio" : "averiado");
        return ok;
    }
}
