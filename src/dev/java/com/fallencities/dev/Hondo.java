package com.fallencities.dev;

import com.fallencities.FCConfig;
import com.fallencities.gen.DeepGen;
import com.fallencities.plan.Cavern;
import com.fallencities.plan.Caves;
import com.fallencities.plan.WorldPlan;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Map;
import java.util.TreeMap;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

/**
 * Pruebas del subsuelo. Con -Dfc.cuevas=pocas,cavernas (o «no») se encienden las opciones de [cuevas] antes de crear el mundo.
 * Órdenes: hondo en x z | cueva [n] | caverna | bajada | gen radio | corte salida largo [sur] [desfase] | planta salida lado y | forma salida lado y
 * | anda (a pie desde la boca o la bajada elegida) | mojado radio | enlace | sobre ciudad/mina/bunker | galeria salida tanto | escala salida | enterrado radio | mapa salida lado | menas radio | huella radio | tiempo | foto salida dx y dz yaw pitch [fov]
 */
@EventBusSubscriber(modid = "fallencities")
final class Hondo {
    private static int x, y, z;
    private static Caves.Net link;

    @SubscribeEvent
    static void options(ServerAboutToStartEvent e) throws Exception {
        String q = System.getProperty("fc.cuevas");
        if (q == null) return;
        for (String[] o : new String[][]{{"FEW_CAVES", "pocas"}, {"CRYSTAL_CAVERNS", "cavernas"}}) {
            var f = FCConfig.class.getDeclaredField(o[0]);
            f.setAccessible(true);
            ((net.neoforged.neoforge.common.ModConfigSpec.BooleanValue) f.get(null)).set(q.contains(o[1]));
        }
        System.out.println("DEV cuevas: pocas_cuevas=" + FCConfig.fewCaves() + " cavernas_de_cristal=" + FCConfig.caverns());
    }

    static void run(MinecraftServer s, String[] a) throws Exception {
        ServerLevel l = s.overworld();
        WorldPlan p = WorldPlan.of(l);
        switch (a[1]) {
            case "en" -> { x = n(a[2]); z = n(a[3]); y = 0; }
            case "cueva" -> {
                long t = System.nanoTime();
                Caves.Net c = Caves.nearest(p, x, z, 4);
                if (c == null) { System.out.println("DEV no hay cueva (¿opción apagada?)"); return; }
                x = c.x; y = c.y; z = c.z;
                System.out.println("DEV cueva: boca " + x + " " + y + " " + z + ", " + c.size + " puntos; plan " + (System.nanoTime() - t) / 1000000 + " ms");
            }
            case "caverna", "bajada" -> {
                long t = System.nanoTime();
                Cavern c = Cavern.nearest(p, x, z, 2);
                if (a[1].equals("bajada")) { // la más cercana que se puede bajar por su escalera
                    double best = 1e18;
                    int cx = x, cz = z, none = 0, all = 0;
                    for (Cavern o : Cavern.in(p, x - 12000, z - 12000, 24000)) {
                        all++;
                        if (o.mouth() == null) { none++; continue; }
                        if (Math.hypot(o.x - cx, o.z - cz) < best) { best = Math.hypot(o.x - cx, o.z - cz); c = o; }
                    }
                    System.out.println("DEV cavernas a 12000 bloques: " + all + ", sin escalera " + none);
                }
                if (c == null) { System.out.println("DEV no hay caverna (¿opción apagada?)"); return; }
                Cavern.Mouth m = c.mouth();
                System.out.println("DEV caverna: centro " + c.x + " " + c.z + " alcance " + c.r + ", bajada " + m + "; plan " + (System.nanoTime() - t) / 1000000 + " ms");
                if (a[1].equals("caverna")) { x = c.x; z = c.z; y = -30; } else if (m != null) { x = m.x(); z = m.z(); y = m.g(); }
                // extensión: columnas huecas cada 8 bloques
                int open = 0, wet = 0, x0 = 1 << 30, x1 = -(1 << 30), z0 = 1 << 30, z1 = -(1 << 30);
                long vol = 0;
                for (int i = c.x - c.r; i <= c.x + c.r; i += 8) for (int j = c.z - c.r; j <= c.z + c.r; j += 8) {
                    int[] q = Cavern.column(p, i, j);
                    if (q == null) continue;
                    open++; vol += q[1] - q[0] - 1;
                    if (q[0] < Cavern.LAVA) wet++;
                    x0 = Math.min(x0, i); x1 = Math.max(x1, i); z0 = Math.min(z0, j); z1 = Math.max(z1, j);
                }
                System.out.println("DEV caverna: " + (x1 - x0) + " x " + (z1 - z0) + " bloques, " + open * 64 + " columnas, lava " + wet * 100 / Math.max(1, open) + " %, altura media " + vol / Math.max(1, open));
            }
            case "gen" -> World.run(s, new String[]{"gen", "" + x, "" + z, a[2]});
            case "corte" -> {
                int len = n(a[3]), shift = a.length > 5 ? n(a[5]) : 0, top = 150;
                boolean south = a.length > 4 && a[4].equals("sur");
                BufferedImage im = new BufferedImage(len * 2, (top + 64) * 2, BufferedImage.TYPE_INT_RGB);
                BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
                for (int i = 0; i < len; i++) {
                    int bx = south ? x + shift : x - len / 2 + i, bz = south ? z - len / 2 + i : z + shift;
                    LevelChunk c = l.getChunk(bx >> 4, bz >> 4);
                    int h = c.getHeight(Heightmap.Types.OCEAN_FLOOR, bx, bz);
                    for (int by = -64; by < top; by++) paint(im, i * 2, (top - 1 - by) * 2, color(c.getBlockState(at.set(bx, by, bz)), l, at, by > h));
                }
                ImageIO.write(im, "png", new File(a[2]));
            }
            case "planta" -> {
                int side = n(a[3]), by = n(a[4]);
                BufferedImage im = new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB);
                BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
                for (int i = 0; i < side; i++) for (int j = 0; j < side; j++) {
                    int bx = x - side / 2 + i, bz = z - side / 2 + j;
                    LevelChunk c = l.getChunk(bx >> 4, bz >> 4);
                    im.setRGB(i, j, color(c.getBlockState(at.set(bx, by, bz)), l, at, false));
                }
                ImageIO.write(im, "png", new File(a[2]));
            }
            case "forma" -> { // el hueco planeado a esa cota, sin recortes por lo enterrado
                int side = n(a[3]), by = n(a[4]);
                BufferedImage im = new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB);
                for (int i = 0; i < side; i++) for (int j = 0; j < side; j++) im.setRGB(i, j, Cavern.contains(p, x - side / 2 + i, by, z - side / 2 + j) ? 0x101010 : 0x808080);
                ImageIO.write(im, "png", new File(a[2]));
            }
            case "mapa" -> { // cuánto hueco hay bajo cada columna; en rojo, donde se abre a la superficie
                int side = n(a[3]);
                BufferedImage im = new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB);
                BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
                long holes = 0, air = 0;
                for (int cx = (x - side / 2) >> 4; cx <= (x + side / 2) >> 4; cx++) for (int cz = (z - side / 2) >> 4; cz <= (z + side / 2) >> 4; cz++) {
                    LevelChunk c = l.getChunk(cx, cz);
                    for (int k = 0; k < 256; k++) {
                        int bx = cx * 16 + (k & 15), bz = cz * 16 + (k >> 4), i = bx - x + side / 2, j = bz - z + side / 2;
                        if (i < 0 || j < 0 || i >= side || j >= side) continue;
                        int h = c.getHeight(Heightmap.Types.OCEAN_FLOOR, bx, bz), n = 0, low = 999;
                        for (int by = -59; by < Math.min(h, p.t.at(bx, bz)) - 6; by++) if (c.getBlockState(at.set(bx, by, bz)).isAir()) { n++; low = Math.min(low, by); }
                        air += n;
                        boolean hole = h < p.t.at(bx, bz) - 8;
                        if (hole) holes++;
                        int g = 70 + Math.max(0, Math.min(90, h - 50));
                        int rgb = hole ? 0xff2020 : n == 0 ? g / 2 << 16 | g << 8 | g / 2 : low < -20 ? rgb(255, 255 - Math.min(255, n * 6), 0) : rgb(Math.max(0, 200 - n * 8), 200, 255);
                        if (h < p.t.sea - 1 && n == 0) rgb = 0x3355aa;
                        im.setRGB(i, j, rgb);
                    }
                }
                System.out.println("DEV mapa: " + side + "x" + side + ", " + air + " bloques de aire bajo tierra (" + String.format("%.1f", air * 256.0 / side / side) + " por chunk), " + holes + " columnas abiertas a la superficie");
                ImageIO.write(im, "png", new File(a[2]));
            }
            case "menas", "huella" -> {
                int r = n(a[2]), chunks = 0;
                Map<String, Long> count = new TreeMap<>();
                long hash = 1;
                BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
                for (int cx = (x >> 4) - r; cx <= (x >> 4) + r; cx++) for (int cz = (z >> 4) - r; cz <= (z >> 4) + r; cz++) {
                    LevelChunk c = l.getChunk(cx, cz);
                    chunks++;
                    for (int by = -64; by < 200; by++) for (int k = 0; k < 256; k++) {
                        BlockState b = c.getBlockState(at.set(cx * 16 + (k & 15), by, cz * 16 + (k >> 4)));
                        String id = BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
                        if (a[1].equals("huella")) { hash = hash * 31 + id.hashCode(); continue; }
                        if (id.endsWith("_ore")) id = id.replace("deepslate_", "");
                        else if (by > 50 || !(b.isAir() || id.equals("lava") || id.equals("water") || id.startsWith("amethyst") || id.contains("quartz") || id.equals("budding_amethyst") || id.equals("barrel") || id.equals("spawner"))) continue;
                        count.merge(id.equals("cave_air") ? "air" : id, 1L, Long::sum);
                    }
                }
                if (a[1].equals("huella")) System.out.println("DEV huella de " + chunks + " chunks: " + Long.toHexString(hash));
                else {
                    int n = chunks;
                    System.out.println("DEV menas y huecos por chunk (" + n + " chunks, aire y líquidos solo bajo y=50): " + count.entrySet().stream().map(e -> e.getKey() + " " + String.format("%.1f", e.getValue() / (double) n)).collect(java.util.stream.Collectors.joining(", ")));
                }
            }
            case "tiempo" -> {
                long c = DeepGen.CHUNKS.sumThenReset(), t = DeepGen.NANOS.sumThenReset();
                System.out.println("DEV excavar: " + c + " chunks, " + String.format("%.2f", t / 1e6 / Math.max(1, c)) + " ms cada uno (con esperas entre hilos)");
            }
            case "enlace" -> { // la primera mina que baja a una caverna; deja el centro en su sala más honda
                int mines = 0, over = 0;
                Caves.Net first = null;
                com.fallencities.plan.Mineshafts.Mine from = null;
                for (Cavern c : Cavern.in(p, x - 12000, z - 12000, 24000)) for (var m : p.mineshafts.near(c.x, c.z, c.r)) {
                    mines++;
                    if (Cavern.contains(p, m.cx(), -40, m.cz())) over++;
                    Caves.Net k = Caves.link(p, m);
                    if (k != null && first == null) { first = k; from = m; }
                }
                System.out.println("DEV enlace: " + mines + " minas junto a cavernas, " + over + " encima; " + (first == null ? "ninguna baja" : "baja la de " + from.x + " " + from.g + " " + from.z + " desde " + first.y + ", " + first.size + " puntos"));
                if (first != null) { link = first; float[] q = java.util.Collections.max(first.points(), java.util.Comparator.comparingDouble(o -> o[1])); x = (int) q[0]; y = (int) q[1]; z = (int) q[2]; }
            }
            case "sobre" -> { // una ciudad, una mina o un búnker encima de una caverna: deja el centro ahí
                Cavern c = null;
                int bx = 0, bz = 0;
                double best = 1e18;
                String what = "";
                for (Cavern o : Cavern.in(p, x - 16000, z - 16000, 32000)) for (int i = -o.r; i <= o.r; i += 160) for (int j = -o.r; j <= o.r; j += 160) {
                    int qx = 0, qz = 0;
                    if (a[2].equals("ciudad")) { var q = p.nearest(o.x + i, o.z + j, 1); if (q == null) continue; qx = q.cx(); qz = q.cz(); }
                    else if (a[2].equals("bunker")) { var q = p.bunkers.near(o.x + i, o.z + j, 100); if (q == null) continue; qx = q.x; qz = q.z; }
                    else { var q = p.mineshafts.near(o.x + i, o.z + j, 0); if (q.isEmpty()) continue; qx = q.get(0).cx(); qz = q.get(0).cz(); }
                    double d = Math.hypot(o.x - qx, o.z - qz);
                    if (Cavern.contains(p, qx, -30, qz) && d < best) { best = d; c = o; bx = qx; bz = qz; }
                }
                if (c == null) { System.out.println("DEV sobre: ninguna " + a[2] + " encima de una caverna"); return; }
                x = bx; z = bz; y = -30;
                System.out.println("DEV sobre: " + a[2] + " en " + x + " " + z + ", caverna " + c.x + " " + c.z);
            }
            case "enterrado" -> { // lo que publica Buried.in alrededor
                int r = n(a[2]);
                long t = System.nanoTime();
                var q = com.fallencities.plan.Buried.in(p, x - r, z - r, r * 2);
                System.out.println("DEV enterrado: " + q.size() + " en " + r * 2 + " bloques, " + (System.nanoTime() - t) / 1000000 + " ms");
                for (var o : q) System.out.println("DEV   " + o);
            }
            case "bloques" -> { // qué hay en una caja: cuenta por tipo, y las piezas de estructuras que la tocan
                java.util.TreeMap<String, Integer> m = new java.util.TreeMap<>();
                for (BlockPos b : BlockPos.betweenClosed(n(a[2]), n(a[3]), n(a[4]), n(a[5]), n(a[6]), n(a[7]))) m.merge(l.getBlockState(b).getBlockHolder().getRegisteredName(), 1, Integer::sum);
                System.out.println("DEV bloques: " + m);
                for (int i = -8; i <= 8; i++) for (int j = -8; j <= 8; j++) for (var e : l.getChunk((n(a[2]) >> 4) + i, (n(a[4]) >> 4) + j).getAllStarts().entrySet()) for (var o : e.getValue().getPieces())
                    if (o.getBoundingBox().inflatedBy(4).intersects(new net.minecraft.world.level.levelgen.structure.BoundingBox(n(a[2]), n(a[3]), n(a[4]), n(a[5]), n(a[6]), n(a[7])))) System.out.println("DEV   " + e.getValue().getStructure().getClass().getSimpleName() + " " + o.getBoundingBox());
            }
            case "zonas" -> { // lo de aquí que rodean las vías de otros mods
                int r = n(a[2]);
                long t = System.nanoTime();
                var q = com.fallencities.plan.Zones.in(p, x - r, z - r, r * 2);
                System.out.println("DEV zonas: " + q.size() + " en " + r * 2 + " bloques, " + (System.nanoTime() - t) / 1000000 + " ms");
                for (var o : q) if (o.what().startsWith("C")) System.out.println("DEV   " + o);
            }
            case "anda" -> walk(l, p);
            case "mojado" -> { // líquidos que caen o que tienen aire al lado, y grava o arena en el aire
                int r = n(a[2]);
                long side = 0, fall = 0, loose = 0;
                String ex = "";
                BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
                for (int bx = x - r; bx <= x + r; bx++) for (int bz = z - r; bz <= z + r; bz++) {
                    LevelChunk c = l.getChunk(bx >> 4, bz >> 4);
                    int h = c.getHeight(Heightmap.Types.OCEAN_FLOOR, bx, bz);
                    for (int by = -62; by < h - 4; by++) {
                        BlockState b = c.getBlockState(at.set(bx, by, bz));
                        if (b.isAir()) continue;
                        boolean under = c.getBlockState(at.set(bx, by - 1, bz)).isAir();
                        if (!b.getFluidState().isEmpty()) {
                            boolean beside = false;
                            for (Direction d : Direction.Plane.HORIZONTAL) beside |= l.getBlockState(at.set(bx + d.getStepX(), by, bz + d.getStepZ())).isAir();
                            if (under) fall++; else if (beside) side++;
                            if ((under || beside) && ex.length() < 160) ex += " " + BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath() + "@" + bx + "," + by + "," + bz;
                        } else if (under && b.getBlock() instanceof net.minecraft.world.level.block.FallingBlock) loose++;
                    }
                }
                System.out.println("DEV mojado: " + fall + " líquidos sobre aire, " + side + " con aire al lado, " + loose + " de grava o arena sin apoyo;" + ex);
            }
            case "escala" -> { // la escala del paso elegido, vista desde la caverna
                int[] q = link == null ? null : link.drop;
                System.out.println("DEV escala: " + (q == null ? "no hay" : q[0] + " " + q[1] + " " + q[2]));
                if (q != null) World.shotAt(l, a[2], q[0] + .5, q[1] - 14, q[2] + 20.5, 180, 0, 90, p);
            }
            case "galeria" -> { // desde dentro de las galerías: archivo y hondura en tanto por ciento
                Caves.Net net = link != null ? link : Caves.nearest(p, x, z, 1);
                java.util.List<float[]> all = new java.util.ArrayList<>(net.points());
                all.removeIf(q -> !l.hasChunk((int) Math.floor(q[0]) >> 4, (int) Math.floor(q[2]) >> 4));
                all.sort((o, q) -> Float.compare(q[1], o[1]));
                float[] from = all.get(Math.min(all.size() - 1, all.size() * n(a[3]) / 100)), to = null;
                double best = 1e9;
                for (float[] q : all) { double d = Math.abs(Math.sqrt((q[0] - from[0]) * (q[0] - from[0]) + (q[1] - from[1]) * (q[1] - from[1]) + (q[2] - from[2]) * (q[2] - from[2])) - 9); if (d < best) { best = d; to = q; } }
                double yaw = Math.toDegrees(Math.atan2(-(to[0] - from[0]), to[2] - from[2])), pitch = Math.toDegrees(-Math.atan2(to[1] - from[1], Math.hypot(to[0] - from[0], to[2] - from[2])));
                System.out.println("DEV galeria: desde " + from[0] + " " + from[1] + " " + from[2]);
                World.shotAt(l, a[2], from[0], from[1] + .4, from[2], yaw, pitch, 80, p);
            }
            case "foto" -> World.shotAt(l, a[2], x + n(a[3]) + .5, a[4].startsWith("~") ? p.t.at(x + n(a[3]), z + n(a[5])) + Double.parseDouble(a[4].substring(1)) : Double.parseDouble(a[4]), z + n(a[5]) + .5, Double.parseDouble(a[6]), Double.parseDouble(a[7]), a.length > 8 ? Double.parseDouble(a[8]) : 70, p);
            default -> System.out.println("DEV hondo: orden desconocida " + a[1]);
        }
    }

    /** ¿Se puede estar de pie con los pies en (x, y, z)? */
    private static boolean stand(ServerLevel l, int x, int y, int z) {
        BlockPos p = new BlockPos(x, y, z);
        if (rung(l, p)) return room(l, p.above()) || rung(l, p.above());
        return room(l, p) && room(l, p.above()) && (!room(l, p.below()) || l.getBlockState(p).getBlock() instanceof net.minecraft.world.level.block.LadderBlock) && l.getFluidState(p).isEmpty();
    }

    private static boolean rung(ServerLevel l, BlockPos p) { return l.getBlockState(p).getBlock() instanceof net.minecraft.world.level.block.LadderBlock; }

    private static boolean room(ServerLevel l, BlockPos p) { var s = l.getBlockState(p).getCollisionShape(l, p); return s.isEmpty() || s.max(Direction.Axis.Y) <= .2; }

    /** Recorre a pie lo generado: sube un bloque y baja tres como mucho. */
    private static void walk(ServerLevel l, WorldPlan p) {
        int sy = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        Caves.Net net = link != null ? link : Caves.nearest(p, x, z, 1);
        if (link == null && net != null && (net.x != x || net.z != z)) net = null;
        Cavern cav = net != null ? null : Cavern.nearest(p, x, z, 1);
        java.util.ArrayDeque<BlockPos> q = new java.util.ArrayDeque<>();
        java.util.HashSet<BlockPos> seen = new java.util.HashSet<>();
        if (cav != null && cav.mouth() != null) { BlockPos at = cav.mouth().arrival(); for (int d = 0; d <= 12; d++) { int e = (d + 1) / 2 * (d % 2 == 0 ? 1 : -1); if (stand(l, at.getX(), at.getY() + e, at.getZ())) { q.add(at.above(e)); break; } } }
        else for (int r = 0; r < 14 && q.isEmpty(); r++) for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) for (int d = 8; d >= -8; d--) if (q.isEmpty() && stand(l, x + i, y + d, z + j)) q.add(new BlockPos(x + i, y + d, z + j));
        if (q.isEmpty()) { System.out.println("DEV anda: no hay dónde empezar"); return; }
        BlockPos from = q.peek();
        seen.add(from);
        int low = 999, inside = 0, far = 0;
        BlockPos deepest = from;
        while (!q.isEmpty() && seen.size() < 1500000) {
            BlockPos b = q.poll();
            if (b.getY() < low) { low = b.getY(); deepest = b; }
            if (Cavern.contains(p, b.getX(), b.getY(), b.getZ())) inside++;
            boolean under = b.getY() < l.getHeight(Heightmap.Types.OCEAN_FLOOR, b.getX(), b.getZ()) - 3;
            if (under) far = Math.max(far, (int) Math.hypot(b.getX() - from.getX(), b.getZ() - from.getZ()));
            for (BlockPos c : new BlockPos[]{b.above(), b.below()}) if (rung(l, c) && !seen.contains(c) && stand(l, c.getX(), c.getY(), c.getZ())) { seen.add(c); q.add(c); }
            for (Direction d : Direction.Plane.HORIZONTAL) for (int up = 1; up >= -3; up--) {
                BlockPos c = b.relative(d).above(up);
                if (seen.contains(c) || !l.hasChunk(c.getX() >> 4, c.getZ() >> 4) || !stand(l, c.getX(), c.getY(), c.getZ())) continue;
                if (up == 1 && !room(l, b.above(2))) continue;
                if (up < 0) { boolean ok = true; for (int k = 0; k > up; k--) ok &= room(l, b.relative(d).above(k + 1)) && room(l, b.relative(d).above(k)); if (!ok) continue; }
                // por fuera no se aleja: solo interesa lo de abajo
                if (c.getY() > l.getHeight(Heightmap.Types.OCEAN_FLOOR, c.getX(), c.getZ()) - 3 && Math.hypot(c.getX() - from.getX(), c.getZ() - from.getZ()) > 40) continue;
                seen.add(c); q.add(c);
            }
        }
        System.out.println("DEV anda: desde " + from.toShortString() + ", " + seen.size() + " sitios, el más hondo " + deepest.toShortString() + ", bajo tierra hasta " + far + " bloques, " + inside + " dentro de la caverna");
        if (net == null) return;
        int ok = 0, all = 0, gone = 0;
        String ex = "";
        for (float[] c : net.points()) {
            if (!l.hasChunk((int) Math.floor(c[0]) >> 4, (int) Math.floor(c[2]) >> 4)) { gone++; continue; }
            all++;
            boolean hit = false;
            for (int i = -2; i <= 2 && !hit; i++) for (int j = -2; j <= 2 && !hit; j++) for (int k = -3; k <= 2 && !hit; k++) hit = seen.contains(new BlockPos((int) Math.floor(c[0]) + i, (int) Math.floor(c[1]) + k, (int) Math.floor(c[2]) + j));
            if (hit) ok++; else if (ex.length() < 120) ex += String.format(" %.0f,%.0f,%.0f", c[0], c[1], c[2]);
        }
        System.out.println("DEV anda: se llega a " + ok + " de " + all + " puntos de las galerías (" + gone + " sin generar); fallan" + ex);
    }

    private static int n(String s) { return Integer.parseInt(s); }

    private static int rgb(int r, int g, int b) { return r << 16 | g << 8 | b; }

    private static void paint(BufferedImage im, int x, int y, int c) { for (int k = 0; k < 4; k++) im.setRGB(x + (k & 1), y + (k >> 1), c); }

    private static int color(BlockState b, ServerLevel l, BlockPos at, boolean sky) {
        if (b.isAir()) return sky ? 0x9ec8ff : 0x0a0a0a;
        String id = BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
        if (id.endsWith("_ore")) return id.contains("coal") ? 0x262626 : id.contains("iron") ? 0xe8b090 : id.contains("copper") ? 0xd86830 : id.contains("gold") ? 0xffd820 : id.contains("redstone") ? 0xff1010 : id.contains("lapis") ? 0x1030ff : id.contains("diamond") ? 0x20f8f8 : id.contains("emerald") ? 0x10e050 : 0xff00ff;
        return switch (id) {
            case "stone" -> 0x8a8a8a;
            case "deepslate" -> 0x4c4c54;
            case "tuff" -> 0x666a60;
            case "smooth_basalt" -> 0x38383e;
            case "calcite" -> 0xd8d4c8;
            case "water" -> 0x2858d8;
            case "lava" -> 0xff6a00;
            case "bedrock" -> 0x202020;
            case "amethyst_block", "budding_amethyst", "amethyst_cluster" -> 0xa45ce6;
            case "quartz_block", "smooth_quartz" -> 0xf6f2ec;
            case "pearlescent_froglight" -> 0xffc8ff;
            case "sea_lantern" -> 0xb8f4ff;
            default -> b.getMapColor(l, at).col;
        };
    }
}
