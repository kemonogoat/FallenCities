package com.fallencities.dev;

import com.fallencities.plan.City;
import com.fallencities.plan.Metro;
import com.fallencities.plan.Rail;
import com.fallencities.plan.Terminal;
import com.fallencities.plan.WorldPlan;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/** «linea»: genera toda la vía entre la estación elegida y la de enfrente, y comprueba siguiendo los bloques que llega de una a otra. */
final class Linea {
    static void run(ServerLevel l, WorldPlan p, Rail a, String[] args) {
        Terminal h = a.h, m = p.terminalAt(h.mate().gx(), h.mate().gz());
        Rail b = p.railsNear(m.x(20, 0), m.z(20, 0), 0).get(0);
        long t = System.nanoTime();
        var chunks = a.chunks();
        com.fallencities.gen.CityGen.CHUNKS.reset(); com.fallencities.gen.CityGen.NANOS.reset(); com.fallencities.gen.CityGen.STEP.set(5, 0);
        for (ChunkPos c : chunks) l.getChunk(c.x, c.z);
        double ms = (System.nanoTime() - t) / 1e6;
        System.out.printf(java.util.Locale.ROOT, "DEV linea %s - %s: %d + %d tramos, %d chunks, %.0f ms (%.1f por chunk, con lo de alrededor)%n",
                a.city.name, b.city.name, a.cells, b.cells, chunks.size(), ms, ms / chunks.size());
        long own = com.fallencities.gen.CityGen.CHUNKS.sum();
        System.out.printf(java.util.Locale.ROOT, "DEV linea propio: %d chunks, %.2f ms cada uno (con esperas entre hilos); vias %.0f ms en total%n", own, com.fallencities.gen.CityGen.NANOS.sum() / 1e6 / Math.max(1, own), com.fallencities.gen.CityGen.STEP.get(5) / 1e6);
        Set<BlockPos> seen = follow(l, a.first());
        Set<ChunkPos> planned = new HashSet<>(chunks);
        int far = 0, extra = 0;
        BlockPos last = a.first();
        for (BlockPos at : seen) {
            if (!(l.getBlockState(at).getBlock() instanceof ITrackBlock)) continue;
            if (!planned.contains(new ChunkPos(at))) extra++;
            int d = h.f(at.getX(), at.getZ());
            if (d > far) { far = d; last = at; }
        }
        boolean there = seen.contains(b.first()) && l.getBlockState(b.first()).getBlock() instanceof ITrackBlock;
        System.out.println("DEV linea " + (there ? "CONTINUA" : "CORTADA") + ": " + seen.size() + " vías seguidas, parada de enfrente " + b.first().toShortString()
                + ", lo más lejos " + last.toShortString() + " (f " + far + " de " + h.end() + " + " + m.end() + "), fuera de lo previsto " + extra);
    }

    /** Cada línea de metro de la ciudad: genera su vía y sigue desde la primera estación por la vía que debe quedar libre. */
    static void metro(ServerLevel l, City c) {
        Map<Integer, List<Metro>> lines = new TreeMap<>();
        for (Metro m : c.metro) lines.computeIfAbsent(m.number, k -> new ArrayList<>()).add(m);
        for (var e : lines.entrySet()) {
            List<long[]> rails = e.getValue().get(0).rails;
            long t = System.nanoTime();
            for (long[] o : rails) l.getChunk((int) o[0], (int) o[1]);
            double ms = (System.nanoTime() - t) / 1e6;
            List<BlockPos> stops = new ArrayList<>();
            StringBuilder text = new StringBuilder();
            for (Metro m : e.getValue()) for (Metro.Station s : m.stations) {
                BlockPos at = m.alongX ? new BlockPos(s.u(), m.y, m.line + 3 * m.clear) : new BlockPos(m.line + 3 * m.clear, m.y, s.u());
                stops.add(at);
                text.append(' ').append(s.works() ? "*" : "").append(at.getX()).append(',').append(at.getY()).append(',').append(at.getZ());
            }
            Set<BlockPos> seen = follow(l, stops.get(0));
            long there = stops.stream().filter(o -> seen.contains(o) && l.getBlockState(o).getBlock() instanceof ITrackBlock).count();
            System.out.printf(java.util.Locale.ROOT, "DEV metro %s linea %d: %d de %d estaciones unidas %s, %d vías, %d chunks en %.0f ms;%s%n", c.name, e.getKey() + 1, there, stops.size(),
                    there == stops.size() && stops.size() > 1 ? "CONTINUA" : "CORTADA", seen.size(), rails.size(), ms, text);
        }
        System.out.println("DEV metro " + c.name + ": " + lines.size() + " lineas");
    }

    private static Set<BlockPos> follow(ServerLevel l, BlockPos from) {
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        q.add(from);
        seen.add(from);
        while (!q.isEmpty()) {
            BlockPos at = q.poll();
            if (!(l.getBlockState(at).getBlock() instanceof ITrackBlock)) continue;
            if (l.getBlockEntity(at) instanceof TrackBlockEntity e) for (BlockPos o : e.getConnections().keySet()) if (seen.add(o.immutable())) q.add(o.immutable());
            for (BlockPos o : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) if (!seen.contains(o) && l.getBlockState(o).getBlock() instanceof ITrackBlock) { BlockPos n = o.immutable(); seen.add(n); q.add(n); }
        }
        return seen;
    }

    private Linea() {}
}
