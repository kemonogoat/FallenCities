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
            // red falsa n : a falta de otro mod que la trace, un viaducto recto de n bloques lejos de todo, con el chunk recién generado como si lo hubiera puesto él
            case "falsa" -> {
                int n = Integer.parseInt(a[2]), y = 120, x0 = 0, z = 0;
                var p = com.fallencities.plan.WorldPlan.of(l);
                all: for (int k = 0; k < 4000; k++) {
                    x0 = -6000 + k % 25 * 480; z = -6000 + k / 25 * 300 + 8;
                    for (int x = x0; x <= x0 + n; x += 100) if (!com.fallencities.plan.Convoy.apart(p, x, z)) continue all;
                    break;
                }
                long t0 = System.nanoTime();
                for (int cx = (x0 >> 4) - 2; cx <= (x0 + n >> 4) + 2; cx++) for (int j = -2; j <= 2; j++) { l.setChunkForced(cx, (z >> 4) + j, true); l.getChunk(cx, (z >> 4) + j); }
                var top = com.fallencities.build.B.s("create:track[shape=xo]");
                for (int x = x0; x <= x0 + n; x++) {
                    for (int q = -2; q <= 2; q++) l.setBlock(new BlockPos(x, y - 1, z + q), com.fallencities.build.B.s(q == 2 || q == -2 ? "polished_andesite" : "gravel"), 2);
                    if (x % 24 == 0) for (int h = y - 2; h > l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, x, z + 1) - 1 || h > y - 4; h--) l.setBlock(new BlockPos(x, h, z), com.fallencities.build.B.s("stone_bricks"), 2);
                    l.setBlock(new BlockPos(x, y, z), top, 3);
                }
                com.fallencities.DevHook.player(l, x0 + n / 2, y + 2, z + 40);
                System.out.println("DEV via falsa de " + x0 + " a " + (x0 + n) + " en z " + z + " " + (System.nanoTime() - t0) / 1000000 + " ms");
            }
            // red mina … : vía ajena con su muro macizo a través de una mina
            case "mina" -> ViaMina.run(l, a);
            // red varados p : probabilidad por chunk de que haya un tren abandonado sobre la vía ajena que se genere desde ahora
            case "varados" -> com.fallencities.DevHook.stray(Double.parseDouble(a[2]));
            // red hecho : cruces, apartaderos y trenes puestos en la vía ajena, con los peores tiempos
            case "hecho" -> { com.fallencities.DevHook.lines(l); com.fallencities.DevHook.state(); }
            // red sigue f : exporta el plano de Infinite Railways hecho antes con «cmd railway export» y lleva al jugador al punto f (0 a 1) de la primera ruta trazada; sin rutas, a un extremo del primer tramo planeado
            case "sigue" -> {
                try (var r = java.nio.file.Files.newBufferedReader(java.nio.file.Path.of("railway_export.json"))) {
                    var o = com.google.gson.JsonParser.parseReader(r).getAsJsonObject();
                    double f = Double.parseDouble(a[2]);
                    var hops = o.getAsJsonObject("ledger").getAsJsonArray("hops");
                    for (var h : hops) System.out.println("DEV tramo " + h);
                    int x, z;
                    com.google.gson.JsonArray path = null;
                    for (var q : o.getAsJsonArray("routes")) if (path == null && q.getAsJsonObject().get("path").getAsJsonArray().size() > 3) path = q.getAsJsonObject().getAsJsonArray("path");
                    if (path != null) {
                        double u = f * (path.size() - 1.001);
                        var p = path.get((int) u).getAsJsonObject(); var q = path.get((int) u + 1).getAsJsonObject(); u -= (int) u;
                        x = (int) (p.get("x").getAsInt() * (1 - u) + q.get("x").getAsInt() * u); z = (int) (p.get("z").getAsInt() * (1 - u) + q.get("z").getAsInt() * u);
                    } else {
                        if (hops.isEmpty()) { System.out.println("DEV sin tramos"); return; }
                        var e = hops.get(0).getAsJsonObject().getAsJsonArray("ends"); int i = f < .5 ? 0 : 2;
                        x = e.get(i).getAsInt(); z = e.get(i + 1).getAsInt();
                    }
                    System.out.println("DEV jugador en " + x + " " + z + " rutas " + o.getAsJsonArray("routes").size());
                    com.fallencities.DevHook.player(l, x, 110, z);
                } catch (java.io.IOException e) { System.out.println("DEV sin plano: " + e); }
            }
            // red resto salida x z : qué ha cambiado en los recintos vigilados, y vista desde arriba de ese punto
            case "resto" -> {
                System.out.println("DEV resto: " + com.fallencities.DevHook.changed(l) + "; " + com.fallencities.DevHook.kept());
                int x = Integer.parseInt(a[3]), z = Integer.parseInt(a[4]); var w = com.fallencities.plan.WorldPlan.of(l); int g = w.t.near(x, z);
                try { World.C.clear(); World.run(l.getServer(), new String[]{"gen", "" + x, "" + z, "8"}); World.shotAt(l, a[2] + "_0.png", x + 70, g + 70, z + 70, 135, 38, 80, w); World.shotAt(l, a[2] + "_1.png", x - 70, g + 70, z - 70, -45, 38, 80, w); } catch (Exception e) { throw new RuntimeException(e); }
            }
            // red recintos k : rutas exportadas que pasan por dentro de una estructura nuestra, y lleva al jugador al k-ésimo cruce más cercano al origen
            case "recintos" -> {
                var w = com.fallencities.plan.WorldPlan.of(l);
                try (var r = java.nio.file.Files.newBufferedReader(java.nio.file.Path.of("railway_export.json"))) {
                    var o = com.google.gson.JsonParser.parseReader(r).getAsJsonObject();
                    List<int[]> hit = new ArrayList<>(); int[] all = {0};
                    java.util.concurrent.CompletableFuture.runAsync(() -> {
                        for (var q : o.getAsJsonArray("routes")) {
                            var path = q.getAsJsonObject().getAsJsonArray("path"); int last = -9;
                            for (int i = 1, step = 0; i < path.size(); i++) {
                                var u = path.get(i - 1).getAsJsonObject(); var v = path.get(i).getAsJsonObject();
                                int x0 = u.get("x").getAsInt(), z0 = u.get("z").getAsInt(), x1 = v.get("x").getAsInt(), z1 = v.get("z").getAsInt(), n = Math.max(1, (int) Math.hypot(x1 - x0, z1 - z0) / 24);
                                for (int k = 0; k < n; k++, step++) {
                                    int x = x0 + (x1 - x0) * k / n, z = z0 + (z1 - z0) * k / n; all[0]++;
                                    if (Math.max(Math.abs(x), Math.abs(z)) > 9000) continue;
                                    int kind = w.inCity(x, z, -12) ? 1 : w.bigKnown(x, z, 0) ? 2 : w.pitKnown(x, z, 0) ? 3 : 0;
                                    if (kind > 0) { if (step - last > 8) hit.add(new int[]{x, z, kind}); last = step; }
                                }
                            }
                        }
                    }, net.minecraft.Util.backgroundExecutor()).join();
                    hit.sort(java.util.Comparator.comparingInt(q -> Math.max(Math.abs(q[0]), Math.abs(q[1]))));
                    System.out.println("DEV recintos: " + o.getAsJsonArray("routes").size() + " rutas, " + all[0] + " puntos; entran en una estructura " + hit.size() + " (1 ciudad, 2 grande, 3 mina) " + hit.stream().limit(20).map(java.util.Arrays::toString).toList());
                    int k = Integer.parseInt(a[2]);
                    if (k < hit.size()) com.fallencities.DevHook.player(l, hit.get(k)[0], 120, hit.get(k)[1]);
                } catch (java.io.IOException e) { System.out.println("DEV sin plano: " + e); }
            }
            // red vista salida cruce|apartadero|varado|tren k : mira el k-ésimo de los hechos, separados 60 bloques
            case "vista" -> {
                List<double[]> q = new ArrayList<>();
                if (a[3].equals("tren")) for (var t : Create.RAILWAYS.trains.values()) { var c = t.carriages.get(t.carriages.size() / 2).getLeadingPoint(); if (c.edge != null && t.graph != null && t.name.getString().startsWith("Línea")) { var v = c.getPosition(t.graph); q.add(new double[]{v.x, v.y, v.z}); System.out.println("DEV " + t.name.getString() + " vagones " + t.carriages.size() + " en " + v + " velocidad " + t.speed + " descarrilado " + t.derailed); } }
                for (String s : com.fallencities.DevHook.done()) if (s.startsWith(a[3])) {
                    String[] w = s.split(" "); double[] v = {Double.parseDouble(w[1]), Double.parseDouble(w[2]), Double.parseDouble(w[3])};
                    if (q.stream().allMatch(o -> Math.hypot(o[0] - v[0], o[2] - v[2]) > 60)) q.add(v);
                }
                int k = Integer.parseInt(a[4]);
                System.out.println("DEV " + a[3] + ": " + q.size());
                if (k >= q.size()) return;
                double[] v = q.get(k);
                try {
                    World.run(l.getServer(), new String[]{"gen", "" + (int) v[0], "" + (int) v[2], "4"});
                    var p = com.fallencities.plan.WorldPlan.of(l);
                    World.shotAt(l, a[2].replace(".png", "_0.png"), v[0] + 30, v[1] + 18, v[2] + 26, Math.toDegrees(Math.atan2(30, -26)), 25, 78, p);
                    World.shotAt(l, a[2].replace(".png", "_1.png"), v[0] - 22, v[1] + 8, v[2] - 24, Math.toDegrees(Math.atan2(-22, 24)), 12, 78, p);
                } catch (Exception e) { System.out.println("DEV vista: " + e); }
            }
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
