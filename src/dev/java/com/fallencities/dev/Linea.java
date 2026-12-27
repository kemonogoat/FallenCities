package com.fallencities.dev;

import com.fallencities.plan.Rail;
import com.fallencities.plan.Terminal;
import com.fallencities.plan.WorldPlan;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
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
        for (ChunkPos c : chunks) l.getChunk(c.x, c.z);
        double ms = (System.nanoTime() - t) / 1e6;
        System.out.printf(java.util.Locale.ROOT, "DEV linea %s - %s: %d + %d tramos, %d chunks, %.0f ms (%.1f por chunk, con lo de alrededor)%n",
                a.city.name, b.city.name, a.cells, b.cells, chunks.size(), ms, ms / chunks.size());
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        q.add(a.first());
        seen.add(a.first());
        int far = 0, extra = 0;
        BlockPos last = a.first();
        Set<ChunkPos> planned = new HashSet<>(chunks);
        while (!q.isEmpty()) {
            BlockPos at = q.poll();
            if (!(l.getBlockState(at).getBlock() instanceof ITrackBlock)) continue;
            if (!planned.contains(new ChunkPos(at))) extra++;
            int d = h.f(at.getX(), at.getZ());
            if (d > far) { far = d; last = at; }
            if (l.getBlockEntity(at) instanceof TrackBlockEntity e) for (BlockPos o : e.getConnections().keySet()) if (seen.add(o.immutable())) q.add(o.immutable());
            for (BlockPos o : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) if (!seen.contains(o) && l.getBlockState(o).getBlock() instanceof ITrackBlock) { BlockPos n = o.immutable(); seen.add(n); q.add(n); }
        }
        boolean there = seen.contains(b.first()) && l.getBlockState(b.first()).getBlock() instanceof ITrackBlock;
        System.out.println("DEV linea " + (there ? "CONTINUA" : "CORTADA") + ": " + seen.size() + " vías seguidas, parada de enfrente " + b.first().toShortString()
                + ", lo más lejos " + last.toShortString() + " (f " + far + " de " + h.end() + " + " + m.end() + "), fuera de lo previsto " + extra);
    }

    private Linea() {}
}
