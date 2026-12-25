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

    /** Bloques dentro del gálibo, por tipo, de la vía ajena y de la propia; si hay salida, dibuja los dos peores sitios. */
    static void gauge(ServerLevel l, String png) {
        var w = com.fallencities.plan.WorldPlan.of(l);
        Map<Long, LevelChunk> all = new LinkedHashMap<>();
        Set<Long> todo = new HashSet<>(com.fallencities.DevHook.railed(l));
        for (var e : SEEN.keySet()) todo.add(e);
        for (long k : l.getForcedChunks()) { l.getChunk(ChunkPos.getX(k), ChunkPos.getZ(k)); todo.add(k); }
        for (var t : l.players()) for (int i = -12; i <= 12; i++) for (int j = -12; j <= 12; j++) todo.add(ChunkPos.asLong(t.chunkPosition().x + i, t.chunkPosition().z + j));
        for (long k : todo) { var c = l.getChunkSource().getChunkNow(ChunkPos.getX(k), ChunkPos.getZ(k)); if (c != null) all.put(k, c); }
        for (int own = 0; own < 2; own++) {
            boolean mine = own == 1;
            List<com.fallencities.gen.Gauge.Point> pts = new ArrayList<>(); List<BlockPos> stops = new ArrayList<>();
            for (var c : all.values()) {
                var f = com.fallencities.DevHook.foreign(w, c);
                var rs = w.railsNear(c.getPos().getMiddleBlockX(), c.getPos().getMiddleBlockZ(), 16);
                stops.addAll(com.fallencities.gen.Gauge.stops(c));
                pts.addAll(com.fallencities.gen.Gauge.axis(l, c, q -> mine ? rs.stream().anyMatch(r -> r.live(q)) : f.test(q)));
            }
            Map<Long, List<com.fallencities.gen.Gauge.Point>> by = new HashMap<>();
            for (var p : pts) for (int i = -4; i <= 4; i += 8) for (int j = -4; j <= 4; j += 8) by.computeIfAbsent(ChunkPos.asLong((int) (p.x() + i) >> 4, (int) (p.z() + j) >> 4), k -> new ArrayList<>()).add(p);
            Map<String, Integer> kinds = new TreeMap<>(); List<int[]> at = new ArrayList<>(); int[] n = new int[4];
            by.forEach((k, v) -> {
                var c = all.get(k);
                if (c == null) return;
                n[2]++;
                com.fallencities.gen.Gauge.each(c, v, (x, y, z, low) -> {
                    n[0]++;
                    BlockState s = c.getBlockState(new BlockPos(x, y, z));
                    if (!com.fallencities.gen.Gauge.blocks(s, low)) return;
                    if (com.fallencities.gen.Gauge.clean(s, low, stops, x, z)) { n[3]++; return; }
                    n[1]++; at.add(new int[]{x, y, z});
                    kinds.merge(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString().replace("minecraft:", ""), 1, Integer::sum);
                });
            });
            System.out.println("DEV galibo " + (mine ? "propia" : "ajena") + ": " + pts.size() + " puntos de vía en " + n[2] + " chunks, " + n[0] + " huecos, estorban " + n[1] + " (junto a estaciones " + n[3] + ") " + kinds.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(24).toList());
            List<int[]> far = new ArrayList<>();
            for (int[] q : at) if (far.stream().allMatch(o -> Math.hypot(o[0] - q[0], o[2] - q[2]) > 40)) far.add(q);
            System.out.println("DEV   en " + far.stream().limit(12).map(Arrays::toString).toList());
            for (int k = 0; k < Math.min(3, far.size()) && png != null; k++) try {
                int[] q = far.get(k);
                var o = pts.stream().filter(p -> Math.hypot(p.x() - q[0], p.z() - q[2]) > 13 && Math.hypot(p.x() - q[0], p.z() - q[2]) < 17).findFirst().orElse(null);
                if (o == null) continue;
                System.out.println("DEV   vista: gen " + q[0] + " " + q[2] + " 4; shot X " + (int) Math.floor(o.x()) + " " + (o.y() + 4) + " " + (int) Math.floor(o.z()) + " " + (int) Math.toDegrees(Math.atan2(-(q[0] - o.x()), q[2] - o.z())) + " 6 80");
                World.C.clear();
                World.run(l.getServer(), new String[]{"gen", "" + q[0], "" + q[2], "4"});
                World.shotAt(l, png.replace(".png", (mine ? "_p" : "_a") + k + ".png"), o.x() + .5, o.y() + 4, o.z() + .5, Math.toDegrees(Math.atan2(-(q[0] - o.x()), q[2] - o.z())), 6, 80, w);
                World.shotAt(l, png.replace(".png", (mine ? "_p" : "_a") + k + "b.png"), q[0] + 20, q[1] + 16, q[2] + 17, Math.toDegrees(Math.atan2(20, -17)), 28, 78, w);
            } catch (Exception e) { System.out.println("DEV vista: " + e); }
        }
    }

    /**
     * cruce salida k alto [terraplen|puente] [0|45|curva] [acceso|bocas] : pone una vía ajena atravesada sobre la k-ésima carretera, a tantos bloques, en
     * recto, en diagonal o en curva, deja que se arregle y la mira de lejos, de lado, desde la calle y desde la vía. acceso = sobre un acceso a una
     * estructura; bocas = con dos portadas de túnel atravesadas, como las deja otro mod en una diagonal, vistas antes y después.
     */
    static void cross(ServerLevel l, com.fallencities.plan.WorldPlan p, String[] a) throws Exception {
        int k = Integer.parseInt(a[2]), dy = Integer.parseInt(a[3]);
        boolean bank = a.length < 5 || a[4].equals("terraplen");
        String how = a.length < 6 ? "0" : a[5];
        boolean way = a.length > 6 && a[6].equals("acceso"), gates = a.length > 6 && a[6].equals("bocas");
        com.fallencities.plan.Road r = null; int at = 0;
        List<com.fallencities.plan.Road> ways = new ArrayList<>();
        int G = way ? 8 : 2, step = way ? 400 : p.spacing, m = way ? 48 : 130, e0 = way ? 40 : 100;
        for (int gx = -G; gx <= G && r == null; gx++) for (int gz = -G; gz <= G && r == null; gz++) for (var o : p.roadsNear(gx * step + step / 2, gz * step + step / 2, 300)) {
            if (way && (o.hw == com.fallencities.plan.Road.HW || ways.contains(o))) continue;
            ways.add(o);
            for (int i = m; i < o.n - m && r == null; i += 60) {
                boolean flat = true;
                for (int j = i - e0; j <= i + e0; j++) flat &= (Math.abs(j - i) > 40 || o.mode[j] != com.fallencities.plan.City.BRIDGE) && o.mode[j] != com.fallencities.plan.City.TUNNEL && (Math.abs(j - i) > 40 || Math.abs(o.h2[j] - o.h2[i]) < 12);
                double w = Math.min(Math.abs(o.x[i + 20] - o.x[i - 20]), Math.abs(o.z[i + 20] - o.z[i - 20]));
                if (flat && w < 12 && k-- == 0) { r = o; at = i; }
            }
            if (r != null) break;
        }
        if (r == null) { System.out.println("DEV sin carretera" + (way ? "; accesos vistos " + ways.size() : "")); return; }
        if (way) System.out.println("DEV acceso de " + r.n + " bloques, medio ancho " + r.hw + ", desemboca en otra " + (r.into != null) + ", firme " + r.quality[at]);
        int bx = Math.round(r.x[at]), bz = Math.round(r.z[at]), g = Math.floorDiv(r.h2[at], 2), t = g + 1 + dy;
        boolean ax = Math.abs(r.z[at + 20] - r.z[at - 20]) > Math.abs(r.x[at + 20] - r.x[at - 20]);
        World.run(l.getServer(), new String[]{"gen", "" + bx, "" + bz, "8"});
        // eje de la vía: {u, v}, u a través de la carretera
        List<int[]> line = new ArrayList<>();
        int S = 6;
        for (int u = -56; u <= 56; u++) line.add(new int[]{u, how.equals("45") ? u : how.equals("curva") ? u <= -16 ? -S : u >= 16 ? S : 9999 : 0});
        var bend = how.equals("curva") ? com.fallencities.plan.Rail.bend(new BlockPos(bx + (ax ? -16 : -S), t, bz + (ax ? -S : -16)), new BlockPos(bx + (ax ? 16 : S), t, bz + (ax ? S : 16)), new net.minecraft.world.phys.Vec3(ax ? 1 : 0, 0, ax ? 0 : 1), new net.minecraft.world.phys.Vec3(ax ? -1 : 0, 0, ax ? 0 : -1)) : null;
        List<double[]> axis = new ArrayList<>();
        for (int[] q : line) if (q[1] < 999) axis.add(new double[]{bx + (ax ? q[0] : q[1]), bz + (ax ? q[1] : q[0])});
        if (bend != null) for (int i = 0; i <= 80; i++) { var v = bend.getPosition(i / 80.0); axis.add(new double[]{v.x - .5, v.z - .5}); }
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        // plataforma como la que dejan esos mods, con las dos paredes de una boca de túnel atravesadas en la curva o la diagonal
        for (int x = bx - 80; x <= bx + 80; x++) for (int z = bz - 80; z <= bz + 80; z++) {
            double best = 99;
            for (double[] o : axis) best = Math.min(best, Math.hypot(o[0] - x, o[1] - z));
            if (best > 16) continue;
            int top = bank ? t - 1 - (int) Math.max(0, best - 2) : best <= 2.5 ? t - 1 : -99;
            for (int y = bank ? Math.min(t - 1, g - 12) : t - 2; y <= top; y++) if (!l.getBlockState(q.set(x, y, z)).isSolid()) l.setBlock(q, (y == t - 1 && best <= 2.5 ? net.minecraft.world.level.block.Blocks.GRAVEL : bank ? net.minecraft.world.level.block.Blocks.DIRT : net.minecraft.world.level.block.Blocks.STONE_BRICKS).defaultBlockState(), 18);
            if (best <= 2) for (int y = t; y <= t + 3; y++) l.setBlock(q.set(x, y, z), air, 18);
        }
        var shape = ax ? com.simibubi.create.content.trains.track.TrackShape.XO : com.simibubi.create.content.trains.track.TrackShape.ZO;
        List<BlockPos> rails = new ArrayList<>();
        for (int[] o : line) if (o[1] < 999) {
            BlockPos b = new BlockPos(bx + (ax ? o[0] : o[1]), t, bz + (ax ? o[1] : o[0]));
            l.setBlock(b, com.simibubi.create.AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, how.equals("45") ? com.simibubi.create.content.trains.track.TrackShape.PD : shape), 18);
            rails.add(b);
        }
        if (bend != null) for (BlockPos b : List.of(bend.bePositions.getFirst(), bend.bePositions.getSecond())) {
            l.setBlock(b, l.getBlockState(b).setValue(TrackBlock.HAS_BE, true), 18);
            if (l.getBlockEntity(b) instanceof com.simibubi.create.content.trains.track.TrackBlockEntity e) e.addConnection(b.equals(bend.bePositions.getFirst()) ? bend : bend.secondary());
        }
        String png = a[1].replace(".png", "_");
        double[] eye = axis.stream().filter(o -> Math.abs(Math.hypot(o[0] - bx, o[1] - bz) - 24) < 1.5).findFirst().orElse(axis.get(0));
        double[] gate = null;
        if (gates) {
            for (double[] o : axis) { double u = ax ? o[0] - bx : o[1] - bz; if (gate == null || Math.abs(u - 30) < Math.abs((ax ? gate[0] - bx : gate[1] - bz) - 30)) gate = o; }
            for (double[] c : List.of(gate, new double[]{2 * bx - gate[0], 2 * bz - gate[1]})) for (int u = -2; u <= 2; u++) for (int v = -7; v <= 7; v++) for (int y = -3; y <= 9; y++) {
                if (Math.abs(v) <= 2 && y >= 0 && y <= 5 - Math.abs(v) / 2) continue;
                q.set((int) c[0] + (ax ? u : v), t + y, (int) c[1] + (ax ? v : u));
                if (!com.fallencities.gen.RailCross.rail(l.getBlockState(q))) l.setBlock(q, com.fallencities.build.B.s(y == 9 || Math.abs(v) == 7 ? "polished_andesite" : "stone_bricks"), 18);
            }
            World.C.clear();
            World.run(l.getServer(), new String[]{"gen", "" + bx, "" + bz, "6"});
            gates(l, png + "antes", gate, bx, t, bz, p);
        }
        long t0 = System.nanoTime(); int old = com.fallencities.DevHook.done().size();
        List<ChunkPos> cs = new ArrayList<>();
        for (int i = -7; i <= 7; i++) for (int j = -7; j <= 7; j++) cs.add(new ChunkPos((bx >> 4) + i, (bz >> 4) + j));
        com.fallencities.DevHook.cross(l, cs);
        var log = com.fallencities.DevHook.done();
        System.out.println("DEV cruce " + bx + " " + t + " " + bz + " calzada " + g + " vía " + how + " por x=" + ax + ", " + (System.nanoTime() - t0) / 1000000 + " ms en " + cs.size() + " chunks; vía entera " + rails.stream().allMatch(o -> l.getBlockState(o).getBlock() instanceof ITrackBlock) + " " + log.subList(old, log.size()).stream().filter(s -> !s.startsWith("columnas")).toList());
        // en el carril: de dónde a dónde se pasa a pie sin saltar más de un bloque
        StringBuilder h = new StringBuilder();
        int jump = 0; double last = Math.floorDiv(r.h2[Math.max(0, at - 90)], 2) + 1;
        for (int i = at - 90; i <= at + 90; i++) {
            if (i < 0 || i >= r.n) continue;
            int x = Math.round(r.x[i]), z = Math.round(r.z[i]); double y = -99; // la superficie más próxima a la del punto anterior, sin contar árboles
            for (int e = (int) last + 3; e > last - 5; e--) { var s = l.getBlockState(q.set(x, e, z)); var c = s.getCollisionShape(l, q); if (!c.isEmpty() && !com.fallencities.gen.RailCross.rail(s) && !s.is(net.minecraft.tags.BlockTags.LOGS) && !s.is(net.minecraft.tags.BlockTags.LEAVES) && (l.getBlockState(q.set(x, e + 1, z)).getCollisionShape(l, q).isEmpty() || l.getBlockState(q).is(net.minecraft.tags.BlockTags.LOGS) || l.getBlockState(q).is(net.minecraft.tags.BlockTags.LEAVES))) { double o = e + c.max(net.minecraft.core.Direction.Axis.Y); if (Math.abs(o - last) < Math.abs(y - last)) y = o; } }
            if (y < -50) { h.append(" hueco"); continue; }
            if (Math.abs(y - last) > .51) { jump++; h.append(" [").append(last).append('>').append(y).append(" en ").append(x).append(' ').append(z).append(' ').append(l.getBlockState(q.set(x, (int) Math.ceil(y) - 1, z)).getBlock()).append(']'); }
            if (i % 10 == 0) h.append(' ').append(y);
            last = y;
        }
        System.out.println("DEV   calzada cada 10 bloques:" + h + "; escalones de más de medio bloque: " + jump);
        World.C.clear();
        World.run(l.getServer(), new String[]{"gen", "" + bx, "" + bz, "6"});
        if (gates) { gates(l, png + "despues", gate, bx, t, bz, p); return; }
        String out = png;
        int up = Math.min(r.n - 1, at + 34);
        double rx = r.x[up], rz = r.z[up];
        World.shotAt(l, out + "calle.png", rx + .5, Math.floorDiv(r.h2[up], 2) + (dy > 0 ? dy * .5 : 0) + 4, rz + .5, Math.toDegrees(Math.atan2(-(bx + .5 - rx), bz + .5 - rz)), 4, 75, p);
        double ex = bx + (ax ? 40 : 30) + .5, ez = bz + (ax ? 30 : 40) + .5;
        World.shotAt(l, out + "alto.png", ex, Math.max(g, t) + 30, ez, Math.toDegrees(Math.atan2(-(bx + .5 - ex), bz + .5 - ez)), 33, 75, p);
        World.shotAt(l, out + "via.png", eye[0] + .5, t + 3, eye[1] + .5, Math.toDegrees(Math.atan2(-(bx - eye[0]), bz - eye[1])), 6, 80, p);
    }

    /** Una portada, de lado y desde la vía. */
    private static void gates(ServerLevel l, String png, double[] g, int bx, int t, int bz, com.fallencities.plan.WorldPlan p) throws Exception {
        double d = Math.hypot(g[0] - bx, g[1] - bz), ux = (g[0] - bx) / d, uz = (g[1] - bz) / d;
        for (int k = 0; k < 2; k++) {
            double x = g[0] - ux * 15 - (k == 0 ? uz * 13 : 0) + .5, z = g[1] - uz * 15 + (k == 0 ? ux * 13 : 0) + .5;
            World.shotAt(l, png + (k == 0 ? "_lado.png" : "_via.png"), x, t + (k == 0 ? 11 : 3), z, Math.toDegrees(Math.atan2(-(g[0] + .5 - x), g[1] + .5 - z)), k == 0 ? 22 : 2, 75, p);
        }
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
            // red galibo : recorre la vía propia y ajena de los chunks cargados y cuenta lo que hay dentro del hueco del tren
            case "galibo" -> gauge(l, a.length > 2 ? a[2] : null);
            // red rincones : dónde caben los barriles de cada modelo de vagón
            case "rincones" -> com.fallencities.gen.RailProbe.nooks();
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
            // red vista salida cruce|apartadero|tren k : mira el k-ésimo de los hechos, separados 60 bloques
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
