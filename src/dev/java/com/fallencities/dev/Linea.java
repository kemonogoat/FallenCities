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
import net.minecraft.world.phys.Vec3;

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
            if (!planned.contains(new ChunkPos(at)) && extra++ % 3 == 0) System.out.println("DEV   fuera " + at.toShortString() + " f " + h.f(at.getX(), at.getZ()) + " q " + h.q(at.getX(), at.getZ()));
            int d = h.f(at.getX(), at.getZ());
            if (d > far) { far = d; last = at; }
        }
        boolean there = seen.contains(b.first()) && l.getBlockState(b.first()).getBlock() instanceof ITrackBlock;
        // las que el mod no reconocería como suyas: Lines las tomaría por vía de otro mod
        var others = seen.stream().filter(o -> l.getBlockState(o).getBlock() instanceof ITrackBlock && !a.owns(o) && !b.owns(o)).toList();
        System.out.println("DEV linea sin dueño " + others.size() + (others.isEmpty() ? "" : ": " + others.stream().limit(8).map(o -> o.toShortString() + " (f " + h.f(o.getX(), o.getZ()) + " q " + h.q(o.getX(), o.getZ()) + " | " + m.f(o.getX(), o.getZ()) + " " + m.q(o.getX(), o.getZ()) + ")").toList()));
        System.out.println("DEV linea " + (there ? "CONTINUA" : "CORTADA") + ": " + seen.size() + " vías seguidas, parada de enfrente " + b.first().toShortString()
                + ", lo más lejos " + last.toShortString() + " (f " + far + " de " + h.end() + " + " + m.end() + "), fuera de lo previsto " + extra);
        com.fallencities.DevHook.join(l, chunks, List.of(a.first()), List.of(a.first(), b.first()));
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
            if (there < stops.size()) {
                for (Metro m : e.getValue()) {
                    StringBuilder b = new StringBuilder();
                    int from = -1, n = 0;
                    for (int u = m.u0; u <= m.u1 + 1; u++) {
                        BlockPos at = m.alongX ? new BlockPos(u, m.y, m.line + 3 * m.clear) : new BlockPos(m.line + 3 * m.clear, m.y, u);
                        boolean miss = u <= m.u1 && m.joined(u) && !(l.getBlockState(at).getBlock() instanceof ITrackBlock);
                        if (miss && from < 0) from = u;
                        if (!miss && from >= 0) { if (n++ < 6) b.append(' ').append(from).append("..").append(u - 1).append('=').append(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(l.getBlockState(m.alongX ? new BlockPos(from, m.y, m.line + 3 * m.clear) : new BlockPos(m.line + 3 * m.clear, m.y, from)).getBlock()).getPath()); from = -1; }
                    }
                    int lo = m.u1, hi = m.u0;
                    for (int u = m.u0; u <= m.u1; u++) if (m.joined(u)) { lo = Math.min(lo, u); hi = Math.max(hi, u); }
                    System.out.println("DEV   tramo " + (m.alongX ? "x" : "z") + " linea " + m.line + " u " + m.u0 + ".." + m.u1 + " unido " + lo + ".." + hi + " libre " + m.clear + " estaciones " + m.stations.stream().map(q -> q.u()).toList() + " faltan" + b);
                }
                int[] box = {1 << 30, 1 << 30, -(1 << 30), -(1 << 30)};
                for (BlockPos o : seen) { box[0] = Math.min(box[0], o.getX()); box[1] = Math.min(box[1], o.getZ()); box[2] = Math.max(box[2], o.getX()); box[3] = Math.max(box[3], o.getZ()); }
                System.out.println("DEV   seguido desde " + stops.get(0).toShortString() + " caja " + java.util.Arrays.toString(box));
            }
            System.out.printf(java.util.Locale.ROOT, "DEV metro %s linea %d: %d de %d estaciones unidas %s, %d vías, %d chunks en %.0f ms;%s%n", c.name, e.getKey() + 1, there, stops.size(),
                    there == stops.size() && stops.size() > 1 ? "CONTINUA" : "CORTADA", seen.size(), rails.size(), ms, text);
            com.fallencities.DevHook.join(l, e.getValue().get(0), stops);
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
            // como Create: de un bloque solo se pasa al que sigue su eje; las curvas van en los datos
            for (Vec3 v : axes(l, at)) for (int s = -1; s <= 1; s += 2) {
                BlockPos o = at.offset(s * step(v.x), s * step(v.y), s * step(v.z));
                if (!seen.contains(o) && l.getBlockState(o).getBlock() instanceof ITrackBlock && axes(l, o).stream().anyMatch(a -> Math.abs(a.normalize().dot(v.normalize())) > .99)) { seen.add(o); q.add(o); }
            }
        }
        return seen;
    }

    private static List<Vec3> axes(ServerLevel l, BlockPos at) { var s = l.getBlockState(at); return ((ITrackBlock) s.getBlock()).getTrackAxes(l, at, s); }

    private static int step(double v) { return v > .1 ? 1 : v < -.1 ? -1 : 0; }

    private Linea() {}
}
