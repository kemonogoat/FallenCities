package com.fallencities;

import com.fallencities.gen.MetroGen;
import com.fallencities.plan.City;
import com.fallencities.plan.Metro;
import com.fallencities.plan.WorldPlan;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;

/** Pone en marcha, una sola vez, el tren de la primera estación de cada línea cuando se acerca alguien. */
final class Trains extends SavedData {
    private final CompoundTag done;
    private static final Map<BlockPos, Integer> TRIES = new HashMap<>();

    private Trains(CompoundTag t) { done = t; }

    private static Trains get(ServerLevel l) {
        return l.getDataStorage().computeIfAbsent(new Factory<>(() -> new Trains(new CompoundTag()), (t, p) -> new Trains(t.getCompound("done")), DataFixTypes.LEVEL), "fallencities_trains");
    }

    @Override public CompoundTag save(CompoundTag t, HolderLookup.Provider p) { t.put("done", done); return t; }

    static void tick(ServerLevel l, WorldPlan plan) {
        if (!FCConfig.TRAINS.get()) return;
        Map<Metro, BlockPos> near = new java.util.LinkedHashMap<>(); // un intento por línea y pasada, haya los jugadores que haya
        for (ServerPlayer p : l.players()) {
            City c = plan.cityReady(p.getBlockX(), p.getBlockZ(), 0);
            if (c != null) for (Metro m : c.metro) if (stop(m).distManhattan(p.blockPosition()) <= 112) near.putIfAbsent(m, p.blockPosition());
        }
        near.forEach((m, at) -> wake(l, m, at, 56));
    }

    static void clear() { TRIES.clear(); }

    private static BlockPos stop(Metro m) {
        int u = m.stations.get(0).u() + MetroGen.STOP;
        return m.alongX ? new BlockPos(u, m.y + 3, m.line + 7) : new BlockPos(m.line + 7, m.y + 3, u);
    }

    /** Devuelve true si el tren quedó montado (ahora o antes). */
    static boolean wake(ServerLevel l, Metro m, BlockPos near, int dist) {
        BlockPos at = stop(m);
        if (at.distManhattan(near) > dist * 2) return false;
        String key = at.getX() + "," + at.getZ();
        Trains data = get(l);
        if (data.done.contains(key)) return data.done.getBoolean(key);
        BlockPos end = at.relative(m.alongX ? net.minecraft.core.Direction.EAST : net.minecraft.core.Direction.SOUTH, 24);
        if (!l.isPositionEntityTicking(at) || !l.isPositionEntityTicking(end) || !(l.getBlockEntity(at) instanceof StationBlockEntity s)) return false;
        int n = TRIES.merge(at, 1, Integer::sum);
        if (n < 3) return false; // deja que Create monte antes el grafo de vías
        boolean ok = false;
        try {
            if (s.edgePoint.hasValidTrack() && s.getStation() != null) {
                s.getStation().name = m.stations.get(0).name();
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
        FallenCities.LOG.info("[FallenCities] tren de {} en {}: {}", m.stations.get(0).name(), at.toShortString(), ok ? "en servicio" : "averiado");
        return ok;
    }
}
