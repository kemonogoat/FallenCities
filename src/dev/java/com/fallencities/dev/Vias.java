package com.fallencities.dev;

import com.simibubi.create.Create;
import com.simibubi.create.content.trains.graph.EdgePointType;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlock;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** Órdenes sobre la vía que ponen otros mods. */
final class Vias {
    private static final Map<Long, int[]> SEEN = new LinkedHashMap<>();
    private static boolean on;

    static int tracks(ChunkAccess c, Map<BlockPos, BlockState> out) {
        int n = 0;
        var ss = c.getSections();
        for (int i = 0; i < ss.length; i++) {
            if (ss[i].hasOnlyAir() || !ss[i].maybeHas(s -> s.getBlock() instanceof ITrackBlock)) continue;
            int y0 = c.getSectionYFromSectionIndex(i) << 4;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                BlockState s = ss[i].getBlockState(x, y, z);
                if (!(s.getBlock() instanceof ITrackBlock)) continue;
                n++;
                if (out != null) out.put(new BlockPos(c.getPos().getMinBlockX() + x, y0 + y, c.getPos().getMinBlockZ() + z), s);
            }
        }
        return n;
    }

    static void run(ServerLevel l, String[] a) {
        switch (a[1]) {
            // red orden : apunta si las vías ya están al cargarse por primera vez el chunk
            case "orden" -> {
                if (on) return;
                on = true;
                NeoForge.EVENT_BUS.addListener((ChunkEvent.Load e) -> { if (e.isNewChunk() && e.getLevel() == l && e.getChunk() instanceof LevelChunk c) SEEN.put(c.getPos().toLong(), new int[]{tracks(c, null), l.getServer().getTickCount()}); });
            }
            // red hecho : cruces, apartaderos y trenes puestos en la vía ajena, con los peores tiempos
            case "hecho" -> { com.fallencities.DevHook.lines(l); com.fallencities.DevHook.state(); }
            // red mira : grafos de Create y vías en los chunks cargados
            case "mira" -> {
                for (var g : Create.RAILWAYS.trackNetworks.values()) {
                    double x0 = 1e9, z0 = 1e9, x1 = -1e9, z1 = -1e9;
                    for (var n : g.getNodes()) { var v = n.getLocation(); x0 = Math.min(x0, v.x); x1 = Math.max(x1, v.x); z0 = Math.min(z0, v.z); z1 = Math.max(z1, v.z); }
                    System.out.printf(Locale.ROOT, "DEV red %s nodos %d señales %d estaciones %d de %.0f %.0f a %.0f %.0f%n", g.id.toString().substring(0, 4), g.getNodes().size(), g.getPoints(EdgePointType.SIGNAL).size(), g.getPoints(EdgePointType.STATION).size(), x0, z0, x1, z1);
                }
                int before = 0, after = 0, none = 0;
                Map<String, Integer> kinds = new TreeMap<>();
                List<String> at = new ArrayList<>();
                for (var e : SEEN.entrySet()) {
                    ChunkPos p = new ChunkPos(e.getKey());
                    LevelChunk c = l.getChunkSource().getChunkNow(p.x, p.z);
                    if (c == null) continue;
                    Map<BlockPos, BlockState> m = new LinkedHashMap<>();
                    int n = tracks(c, m);
                    if (e.getValue()[0] > 0) before++; else if (n > 0) after++; else none++;
                    m.forEach((q, s) -> kinds.merge(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()) + (s.hasProperty(TrackBlock.SHAPE) ? " " + s.getValue(TrackBlock.SHAPE) : ""), 1, Integer::sum));
                    if (n > 0 && at.size() < 60) { BlockPos q = m.keySet().iterator().next(); at.add(q.getX() + "," + q.getY() + "," + q.getZ() + "(" + e.getValue()[0] + ">" + n + ")"); }
                }
                System.out.println("DEV chunks nuevos: con vía ya al cargar " + before + ", puesta después " + after + ", sin vía " + none + " " + kinds);
                System.out.println("DEV   " + String.join(" ", at));
            }
        }
    }
}
