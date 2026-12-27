package com.fallencities.dev;

import com.fallencities.build.Bunker;
import com.fallencities.build.Vox;
import com.fallencities.gen.QuarryGen;
import com.fallencities.plan.*;
import com.fallencities.util.Memo;
import java.io.File;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/** Órdenes para refugios y minas. */
final class Secret {
    private static Bunkers.Bunker b;
    static Quarry q;

    static void run(MinecraftServer s, String[] a) throws Exception {
        ServerLevel l = s.overworld();
        WorldPlan p = WorldPlan.of(l);
        switch (a[0]) {
            case "secretos" -> { // secretos [n] : cuántas minas y refugios hay en n celdas a la redonda
                int n = a.length > 1 ? Integer.parseInt(a[1]) : 3; mines(p, n); long t;
                t = System.nanoTime(); Set<Bunkers.Bunker> bs = new LinkedHashSet<>(); int sp = com.fallencities.FCConfig.BUNKER_SPACING.get();
                for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) { var o = p.bunkers.nearest(i * sp + sp / 2, j * sp + sp / 2, 0); if (o != null) bs.add(o); }
                System.out.println("DEV refugios " + bs.size() + " de " + 4 * n * n + " celdas en " + (System.nanoTime() - t) / 1000000 + " ms");
                for (var o : bs) System.out.println("DEV   " + o.x + " " + o.g + " " + o.z + " mira " + o.front);
            }
            case "minas" -> mines(p, Integer.parseInt(a[1])); // minas n : solo las minas
            case "mina" -> mine(s, l, p, a);
            case "refugio" -> bunker(s, l, p, a);
            case "crater" -> crater(s, l, p, a);
        }
    }

    private static void gen(MinecraftServer s, int x, int z, int r) throws Exception { World.C.clear(); World.run(s, new String[]{"gen", "" + x, "" + z, "" + r}); }

    /** Cuántas minas hay de cada tamaño en n celdas a la redonda, y lo que se tarda en buscarlas sin contar pueblos ni carreteras. */
    private static void mines(WorldPlan p, int n) {
        int towns = 0; int[] by = new int[3]; long all = 0, worst = 0; StringBuilder sb = new StringBuilder();
        for (int i = -n; i <= n; i++) for (int j = -n; j <= n; j++) {
            Site o = p.siteAt(i, j); if (o == null || o.mega()) continue;
            towns++; p.cityAt(o);
            long t = System.nanoTime(); Quarry k = p.quarries.at(i, j); t = System.nanoTime() - t; all += t; worst = Math.max(worst, t);
            if (k == null) continue;
            by[k.size]++; sb.append("\nDEV   mina ").append(k.x).append(' ').append(k.g).append(' ').append(k.z).append(" R").append(k.R).append(" hondo ").append(k.depth()).append(" fondo y=").append(k.g - k.depth()).append(" camino ").append(k.track.n);
        }
        System.out.println("DEV minas: " + towns + " pueblos; pequeñas " + by[0] + ", medianas " + by[1] + ", gigantes " + by[2] + "; puntuar terreno " + Quarry.NANOS.sumThenReset() / 1000000 / Math.max(1, towns) + " ms por pueblo, elegir (con el pueblo) " + all / 1000000 / Math.max(1, towns) + ", la peor " + worst / 1000000 + "; descartes " + Quarry.WHY + " (terreno, altura, vía u otra, carretera, sin salida, camino)" + sb);
    }

    /** mina salida x z [tamaño 0-2] [cuarto] : la más cercana, entera o solo el cuarto de la entrada; tiempos, vetas, spawners, agua que entra y seis vistas */
    private static void mine(MinecraftServer s, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        int X = Integer.parseInt(a[2]), Z = Integer.parseInt(a[3]), size = a.length > 4 ? Integer.parseInt(a[4]) : -1; boolean part = a.length > 5;
        if (size < 0) q = p.quarries.nearest(X, Z, 5);
        else { q = null; for (int g = 0; g < 7 && q == null; g++) for (int i = -g; i <= g && q == null; i++) for (int j = -g; j <= g && q == null; j++) if (Math.max(Math.abs(i), Math.abs(j)) == g) { Quarry k = p.quarries.at(Math.floorDiv(X, p.spacing) + i, Math.floorDiv(Z, p.spacing) + j); if (k != null && k.size == size) q = k; } }
        if (q == null) { System.out.println("DEV sin mina"); return; }
        int low = q.g - q.depth(), sp = 0; for (var o : q.items()) for (var t : o.v().tags.values()) if (t.getString("id").equals("minecraft:mob_spawner")) sp++;
        System.out.println("DEV mina " + q.x + " " + q.g + " " + q.z + " R" + q.R + " hondo " + q.depth() + " vueltas " + q.turns + " ancho " + q.lane + " entrada " + q.gate + " camino " + q.track.n + " llegada " + q.arrival() + " piezas " + q.items().size() + " spawners " + sp);
        double gx = q.gate.getStepX(), gz = q.gate.getStepZ(), sx = -gz, sz = gx;
        QuarryGen.NANOS.reset(); QuarryGen.CHUNKS.reset();
        int half = (q.reach() + 20) / 2;
        if (part) gen(s, (int) (q.x + (gx + sx) * half), (int) (q.z + (gz + sz) * half), half / 16 + 3); else gen(s, q.x, q.z, (q.reach() + 40) / 16 + 1);
        System.out.printf("DEV mina: %d chunks, %.2f ms cada uno%n", QuarryGen.CHUNKS.sum(), QuarryGen.NANOS.sum() / 1e6 / Math.max(1, QuarryGen.CHUNKS.sum()));
        // lo que toca el aire del cráter, sin contar las galerías
        Map<String, Integer> ore = new TreeMap<>(); int rock = 0, ores = 0, pool = 0, leak = 0, spawn = 0; int[] deepOres = new int[4], deepRock = new int[4]; String where = "";
        for (LevelChunk c : World.C.values()) for (int x = c.getPos().getMinBlockX(); x <= c.getPos().getMaxBlockX(); x++) for (int z = c.getPos().getMinBlockZ(); z <= c.getPos().getMaxBlockZ(); z++) {
            if (Math.hypot(x - q.x, z - q.z) > q.reach() + 30) continue;
            boolean in = q.rim(x, z) < q.R + 1;
            for (int y = low - 6; y <= q.g; y++) {
                BlockState b = c.getBlockState(new BlockPos(x, y, z));
                if (b.isAir()) continue;
                if (b.is(net.minecraft.world.level.block.Blocks.SPAWNER)) spawn++;
                if (!in) continue;
                boolean open = false;
                for (var d : net.minecraft.core.Direction.values()) { BlockPos n = new BlockPos(x, y, z).relative(d); LevelChunk k = World.C.get(Memo.key(n.getX() >> 4, n.getZ() >> 4)); open |= k != null && q.rim(n.getX(), n.getZ()) < q.R + 1 && n.getY() * 2 > q.floor2(q.down(q.rim(n.getX(), n.getZ()), q.turn(n.getX(), n.getZ()))) && k.getBlockState(n).isAir(); }
                if (!open) continue;
                if (!b.getFluidState().isEmpty()) { if (y == low && b.getFluidState().isSource() && b.is(net.minecraft.world.level.block.Blocks.WATER)) pool++; else if (leak++ < 4) where += " " + x + "," + y + "," + z; continue; }
                String id = BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
                int part4 = Math.max(0, Math.min(3, (q.g - y) * 4 / q.depth())); rock++; deepRock[part4]++;
                if (id.contains("_ore") || id.startsWith("raw_")) { ores++; deepOres[part4]++; ore.merge(id.replace("deepslate_", ""), 1, Integer::sum); }
            }
        }
        System.out.printf("DEV vetas a la vista %d de %d bloques (%.1f %%; por cuartos de hondura %.0f %.0f %.0f %.0f) %s; charcos %d, agua o lava que entra %d%s; spawners en lo generado %d%n", ores, rock, 100. * ores / Math.max(1, rock), 100. * deepOres[0] / Math.max(1, deepRock[0]), 100. * deepOres[1] / Math.max(1, deepRock[1]), 100. * deepOres[2] / Math.max(1, deepRock[2]), 100. * deepOres[3] / Math.max(1, deepRock[3]), ore, pool, leak, where, spawn);
        double k = q.R / 54.; if (part) k *= .8;
        double ex = q.x + gx * 95 * k + sx * 50 * k, ez = q.z + gz * 95 * k + sz * 50 * k;
        World.shotAt(l, a[1] + "_a.png", ex, q.g + 62 * k, ez, yaw(ex, ez, q.x, q.z), 36, 75, p);
        World.shotAt(l, a[1] + "_b.png", part ? q.x + (gx + sx) * half : q.x + .5, Math.min(q.g + 125 * k, 640), part ? q.z + (gz + sz) * half : q.z + .5, 0, 89.9, 62, p);
        ex = q.x + gx * (q.R + 28); ez = q.z + gz * (q.R + 28);
        World.shotAt(l, a[1] + "_c.png", ex, q.g + 9 + 6 * k, ez, yaw(ex, ez, q.x, q.z), 12, 85, p);
        World.shotAt(l, a[1] + "_d.png", q.x + .5, low + 5.6, q.z + .5, yaw(0, 0, gx + sx * .8, gz + sz * .8), -14, 95, p);
        World.shotAt(l, a[1] + "_e.png", q.x + .5, low + 9, q.z + .5, part ? yaw(0, 0, sx + gx * .2, sz + gz * .2) : yaw(0, 0, -gx - sx, -gz - sz), 4, 95, p);
        // a pie en una rampa a media bajada, mirando a lo largo
        for (int d = q.R; d > 4; d--) { int x = (int) (q.x + (gx + sx) * .707 * d), z = (int) (q.z + (gz + sz) * .707 * d); double r = q.rim(x, z), n = q.down(r, q.turn(x, z)); if (n < q.turns * .55 || q.R - r - n * q.lane < q.lane * .6) continue;
            World.shotAt(l, a[1] + "_f.png", x + .5, q.floor2(n) / 2. + 3, z + .5, yaw(0, 0, sx - gx, sz - gz) + 8, 6, 90, p); break; }
    }

    /** crater salida x z [radios] : el más cercano; cuántos hay cerca, tiempos, bloques sueltos en el aire, agua que cae y seis vistas. Con un quinto dato, pone al jugador de mentira en el fondo */
    private static void crater(MinecraftServer s, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        long t = System.nanoTime();
        Crater c = Crater.nearest(p, Integer.parseInt(a[2]), Integer.parseInt(a[3]), 14);
        if (c == null) { System.out.println("DEV sin cráter"); return; }
        double far = a.length > 4 ? Double.parseDouble(a[4]) : 2.2;
        City city = p.cityNear(c.x, c.z, 0);
        System.out.println("DEV cráter " + c.x + " " + c.g + " " + c.z + " R" + c.R + " hondo " + c.depth + " borde +" + c.lip + " en " + city.name + " R" + city.R + ", buscado en " + (System.nanoTime() - t) / 1000000 + " ms, llegada " + c.arrival() + "; radiación arriba " + (int) c.inside(c.x + c.R * 1.5, c.g, c.z) + " dentro " + (int) c.inside(c.x, c.g - c.depth + 4, c.z) + " / " + (int) c.hot(c.x, c.g - c.depth + 4, c.z));
        int mega = 0, hit = 0, gx = Math.floorDiv(c.x, p.spacing), gz = Math.floorDiv(c.z, p.spacing);
        for (int i = -10; i <= 10; i++) for (int j = -10; j <= 10; j++) { Site o = p.siteAt(gx + i, gz + j); if (o != null && o.mega()) { mega++; if (Crater.lucky(p, gx + i, gz + j)) hit++; } }
        System.out.println("DEV cráter: " + hit + " de " + mega + " metrópolis cercanas");
        for (Big o : city.bigs) System.out.printf("DEV   recinto %s a %.1f radios%n", o.type.key, c.at((o.x0 + o.x1) / 2., (o.z0 + o.z1) / 2.));
        for (Metro m : city.metro) if (!m.stations.isEmpty() && m.stations.get(0).works()) { System.out.println("DEV   tren en servicio en " + m.stations.get(0).name() + (c.cuts(m) ? ": cortado, no se monta" : ": intacto")); }
        com.fallencities.gen.CraterGen.NANOS.reset(); com.fallencities.gen.CraterGen.CHUNKS.reset();
        gen(s, c.x, c.z, (int) (c.R * far) / 16 + 1);
        System.out.printf("DEV cráter: %d chunks, %.2f ms cada uno%n", com.fallencities.gen.CraterGen.CHUNKS.sum(), com.fallencities.gen.CraterGen.NANOS.sum() / 1e6 / Math.max(1, com.fallencities.gen.CraterGen.CHUNKS.sum()));
        // trozos sin sujeción: componentes que no llegan al suelo, y block entities sin su bloque
        int spawn = 0, wet = 0, orphan = 0, half = (int) (c.R * 1.9), lo = c.g - 20, hi = Math.min(p.roof - 1, c.g + 150), n = half * 2 + 1, H = hi - lo + 1; String where = "";
        BitSet solid = new BitSet(n * n * H), held = new BitSet(n * n * H);
        for (LevelChunk k : World.C.values()) {
            for (var e : k.getBlockEntities().entrySet()) if (!k.getBlockState(e.getKey()).hasBlockEntity()) orphan++;
            for (int x = k.getPos().getMinBlockX(); x <= k.getPos().getMaxBlockX(); x++) for (int z = k.getPos().getMinBlockZ(); z <= k.getPos().getMaxBlockZ(); z++) {
                if (Math.abs(x - c.x) > half || Math.abs(z - c.z) > half) continue;
                double at = c.at(x, z);
                for (int y = c.g - c.depth - 4; y <= hi; y++) {
                    BlockState b = k.getBlockState(new BlockPos(x, y, z));
                    if (b.isAir()) continue;
                    if (at < Crater.CUT && b.is(net.minecraft.world.level.block.Blocks.SPAWNER) && y > c.floor(x, z, at) - 2) spawn++;
                    if (at < 1 && !b.getFluidState().isEmpty() && y > c.pool() && y > c.floor(x, z, at)) wet++;
                    if (y >= lo) solid.set(((y - lo) * n + z - c.z + half) * n + x - c.x + half);
                }
            }
        }
        int[] q = new int[solid.cardinality() + 1]; int h = 0, e = 0, loose = 0;
        for (int v = solid.nextSetBit(0); v >= 0 && v < n * n; v = solid.nextSetBit(v + 1)) { held.set(v); q[e++] = v; }
        for (int v = solid.nextSetBit(0); v >= 0; v = solid.nextSetBit(v + 1)) { int x = v % n, z = v / n % n; if ((x == 0 || z == 0 || x == n - 1 || z == n - 1) && !held.get(v)) { held.set(v); q[e++] = v; } }
        while (h < e) { int v = q[h++], x = v % n, z = v / n % n, y = v / n / n; for (int d = 0; d < 6; d++) { int m = switch (d) { case 0 -> x > 0 ? v - 1 : -1; case 1 -> x < n - 1 ? v + 1 : -1; case 2 -> z > 0 ? v - n : -1; case 3 -> z < n - 1 ? v + n : -1; case 4 -> y > 0 ? v - n * n : -1; default -> y < H - 1 ? v + n * n : -1; }; if (m >= 0 && solid.get(m) && !held.get(m)) { held.set(m); q[e++] = m; } } }
        for (int v = solid.nextSetBit(0); v >= 0; v = solid.nextSetBit(v + 1)) if (!held.get(v)) { int x = v % n - half + c.x, z = v / n % n - half + c.z; if (c.at(x, z) < 1.9 && loose++ % 400 == 0 && where.length() < 200) where += " " + x + "," + (v / n / n + lo) + "," + z; }
        System.out.println("DEV cráter: spawners " + spawn + ", agua fuera de la charca " + wet + ", bloques en el aire " + loose + where + ", block entities huérfanas " + orphan);
        double k = c.R, ex = c.x + k * 2, ez = c.z + k * 1.5;
        World.shotAt(l, a[1] + "_a.png", ex, c.g + k * 1.35, ez, yaw(ex, ez, c.x, c.z), 32, 75, p);
        World.shotAt(l, a[1] + "_b.png", c.x + .5, Math.min(640, c.g + k * 3.4), c.z + .5, 0, 89.9, 65, p);
        World.shotAt(l, a[1] + "_c.png", c.x + k * 1.2, c.floor(c.x + k * 1.2, c.z, c.at(c.x + k * 1.2, c.z)) + 17, c.z, 90, 24, 90, p);
        World.shotAt(l, a[1] + "_d.png", c.x + .5, c.pool() + 6, c.z + .5, 215, -12, 95, p);
        ex = c.x - k * 1.75; ez = c.z - k * .25; World.shotAt(l, a[1] + "_e.png", ex, c.floor(ex, ez, 1.75) + 12, ez, yaw(ex, ez, c.x, c.z), 6, 90, p);
        // boca del metro cortado, vista desde dentro del cráter
        for (Metro m : city.metro) { double off = Math.abs(m.line - (m.alongX ? c.z : c.x)); if (off > k * .75) continue; int u = m.alongX ? c.x : c.z, dir = m.u1 > u + k ? 1 : -1; if (m.u0 > u - k && m.u1 < u + k) continue;
            for (int d = 0; d < k; d++) { int x = m.alongX ? u + dir * d : m.line, z = m.alongX ? m.line : u + dir * d; if (c.floor(x, z, c.at(x, z)) < m.y + 4) continue; int bx = m.alongX ? x - dir * 24 : x + 5, bz = m.alongX ? z + 5 : z - dir * 24; World.shotAt(l, a[1] + "_f.png", bx, m.y + 8, bz, yaw(bx, bz, x, z), 8, 75, p); break; }
            break; }
        // un esqueleto, de lado a la onda
        Crater.Frame f = c.frames().stream().max(Comparator.comparingInt(Crater.Frame::floors)).get(); double fd = Math.hypot(f.x() - c.x, f.z() - c.z);
        ex = f.x() - (f.z() - c.z) / fd * 34; ez = f.z() + (f.x() - c.x) / fd * 34; World.shotAt(l, a[1] + "_g.png", ex, c.floor(ex, ez, c.at(ex, ez)) + 22, ez, yaw(ex, ez, f.x(), f.z()), 12, 80, p);
        for (Big o : city.bigs) { double mx = (o.x0 + o.x1) / 2., mz = (o.z0 + o.z1) / 2., m = c.at(mx, mz); if (m > far) continue; ex = mx + (c.x - mx) * .75; ez = mz + (c.z - mz) * .75 + 30; World.shotAt(l, a[1] + "_" + o.type.key + ".png", ex, c.g + 45, ez, yaw(ex, ez, mx, mz), 25, 80, p); }
        if (a.length > 5) com.fallencities.DevHook.player(l, c.x + .5, c.pool() + 2, c.z + .5);
    }

    static double yaw(double x, double z, double tx, double tz) { return Math.toDegrees(Math.atan2(-(tx - x), tz - z)); }

    private static void bunker(MinecraftServer s, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        if (b != null) switch (a[1]) {
            case "gira" -> { // refugio gira [dentro] [atrás] : un toque de manivela
                BlockPos at = at(Bunker.CX + 11, Bunker.G + 2, a[2].equals("1") ? Bunker.DOOR + 2 : Bunker.DOOR - 2);
                if (l.getBlockEntity(at) instanceof com.simibubi.create.content.kinetics.crank.HandCrankBlockEntity h) h.turn(a[3].equals("1")); else System.out.println("DEV sin manivela: " + l.getBlockState(at));
                return;
            }
            case "estado" -> { state(l); return; }
            case "anda" -> { // refugio anda : lo generado, recorrido a pie desde el vestíbulo
                Vox m = b.vox(), v = new Vox(m.sx, m.sy, m.sz, m.g);
                for (int x = 0; x < v.sx; x++) for (int z = 0; z < v.sz; z++) for (int y = 0; y < v.sy; y++) { BlockPos at = new BlockPos(b.x0 + x, b.g - Bunker.G + y, b.z0 + z); v.set(x, y, z, l.getBlockState(at)); }
                BlockPos from = at(Bunker.CX, Bunker.G + 1, 12);
                walkBunker(v, new int[]{from.getX() - b.x0, Bunker.G + 1, from.getZ() - b.z0}, "mundo");
                return;
            }
            case "palanca" -> {
                BlockPos at = at(Bunker.CX - 7, Bunker.G + 2, 17); BlockState o = l.getBlockState(at);
                if (o.getBlock() instanceof net.minecraft.world.level.block.LeverBlock v) v.pull(o, l, at, null); else System.out.println("DEV sin palanca: " + o);
                return;
            }
            case "jugador" -> { // refugio jugador lz [alto] : pone al jugador de mentira en la explanada, en supervivencia
                BlockPos at = at(Bunker.CX, Bunker.G + 1, Integer.parseInt(a[2]));
                com.fallencities.DevHook.player(l, at.getX() + .5, at.getY() + (a.length > 3 ? Integer.parseInt(a[3]) : 0), at.getZ() + .5);
                return;
            }
        }
        if (a[1].equals("suelto")) { loose(s, l, net.minecraft.core.Direction.byName(a[2]), Integer.parseInt(a[3])); return; }
        b = p.bunkers.nearest(Integer.parseInt(a[2]), Integer.parseInt(a[3]), 5);
        if (b == null) { System.out.println("DEV sin refugio"); return; }
        System.out.println("DEV refugio " + b.x + " " + b.g + " " + b.z + " mira " + b.front + " llegada " + b.arrival() + " respiradero " + Arrays.toString(b.vent()));
        long t = System.nanoTime(); b.vox(); System.out.println("DEV interior en " + (System.nanoTime() - t) / 1000000 + " ms");
        gen(s, b.wx(Bunker.CX, 24), b.wz(Bunker.CX, 24), 6);
        double fx = b.front.getStepX(), fz = b.front.getStepZ(), sx = b.front.getClockWise().getStepX(), sz = b.front.getClockWise().getStepZ();
        double ex = b.x + fx * 48 + sx * 26, ez = b.z + fz * 48 + sz * 26;
        World.shotAt(l, a[1] + "_a.png", ex, b.g + 26, ez, yaw(ex, ez, b.x, b.z), 18, 75, p);
        ex = b.x + .5 + fx * 15 - sx * 3; ez = b.z + .5 + fz * 15 - sz * 3;
        World.shotAt(l, a[1] + "_b.png", ex, b.g + 5, ez, yaw(ex, ez, b.x + .5, b.z + .5), 0, 80, p);
        int[] f = {Bunker.G, Bunker.A, Bunker.T, Bunker.DEEP[0], Bunker.DEEP[1], Bunker.DEEP[2], Bunker.DEEP[3]}; String[] n = {"_e.png", "_v.png", "_t.png", "_n3.png", "_n4.png", "_n5.png", "_n6.png"};
        double cx = b.wx(Bunker.CX, 36) + .5, cz = b.wz(Bunker.CX, 36) + .5, yw = b.front.getOpposite().toYRot();
        for (int k = 0; k < f.length; k++) { int y = b.g - Bunker.G + f[k]; double qx = b.wx(Bunker.CX, k == 0 ? 10 : 36) + .5, qz = b.wz(Bunker.CX, k == 0 ? 10 : 36) + .5; cut(l, a[1] + n[k], qx + fx * 14, y + (k == 0 ? 30 : 44), qz + fz * 14, yw, 72, 60, y + 4, null); }
        // corte a lo largo por el pasillo
        ex = cx + sx * 46 + fx * 8; ez = cz + sz * 46 + fz * 8;
        cut(l, a[1] + "_c.png", ex, b.g + 2, ez, yaw(ex, ez, cx + fx * 8, cz + fz * 8), 6, 70, 999, new double[]{sx, sz, b.x * sx + b.z * sz});
        for (int[] o : new int[][]{{Bunker.CX, 28, Bunker.A, 0}, {12, 34, Bunker.A, 0}, {8, 47, Bunker.T, 1}, {36, 33, Bunker.T, 1}, {36, 14, Bunker.T, 0}, {12, 43, Bunker.T, 1}, {CXH, 17, Bunker.G, 1}, {CXH, 14, Bunker.DEEP[0], 0}, {10, 20, Bunker.DEEP[0], 0}, {6, 30, Bunker.DEEP[1], 0}, {30, 40, Bunker.DEEP[2], 1}, {CXH, 40, Bunker.DEEP[3], 0}, {12, 27, Bunker.DEEP[3], 0}})
            World.shotAt(l, a[1] + "_i" + o[0] + "_" + o[1] + ".png", b.wx(o[0], o[1]) + .5, b.g - Bunker.G + o[2] + 3.4, b.wz(o[0], o[1]) + .5, yw + (o[3] == 1 ? 180 : 0), 8, 95, p);
        state(l);
    }

    private static final int CXH = Bunker.CX;

    /** Celdas de pie y barriles a los que se llega andando desde from. */
    private static void walkBunker(Vox v, int[] from, String what) {
        boolean[] ok = new boolean[(v.sx + 2) * (v.sz + 2) * (v.sy + 2)];
        var q = new ArrayDeque<int[]>(); q.add(from); ok[Access.at(v, from[0], from[1], from[2])] = true;
        Access.spread(v, q, ok, null);
        int all = 0, got = 0, box = 0, no = 0, wet = 0; var lost = new ArrayList<String>(); var floor = new ArrayList<String>(); int off = 0;
        for (int y = 1; y < v.sy - 2; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
            var o = v.get(x, y, z);
            if (o != null && o.is(net.minecraft.world.level.block.Blocks.BARREL)) { box++; boolean near = false; for (int k = 0; k < 100 && !near; k++) { int a = x + k % 5 - 2, c = y + k / 25 - 2, d = z + k / 5 % 5 - 2; near = c >= 0 && v.in(a, c, d) && ok[Access.at(v, a, c, d)]; } if (!near) { no++; lost.add(x + "," + y + "," + z); } }
            if (o != null && !o.getFluidState().isEmpty() && o.getFluidState().is(net.minecraft.tags.FluidTags.LAVA)) wet++;
            if (y > Bunker.G + 6 || o == null || !o.isAir() || !v.solid(x, y - 1, z) || !Access.pass(v, x, y + 1, z) || z < 9) continue;
            all++; if (ok[Access.at(v, x, y, z)]) got++; else { int f = y - 1; if (f == Bunker.G || f == Bunker.A || f == Bunker.T || f == Bunker.DEEP[0] || f == Bunker.DEEP[1] || f == Bunker.DEEP[2] || f == Bunker.DEEP[3]) { off++; if (floor.size() < 24) floor.add(x + "," + f + "," + z); } }
        }
        System.out.println("DEV anda " + what + ": celdas " + got + " de " + all + ", barriles " + box + " (sin llegar " + no + " " + lost + "), lava " + wet + ", suelo sin llegar " + off + " " + floor);
    }

    /** Con tools/suelto.sh, «clase com.fallencities.dev.Secret$Anda»: recorre a pie varios refugios sin servidor. */
    public static final class Anda {
        public static void go() {
            for (long s = 1; s <= 8; s++) {
                long t = System.nanoTime(); Vox v = Bunker.make(new com.fallencities.util.Rand(s), new int[]{6, 26});
                System.out.println("DEV refugio " + s + " en " + (System.nanoTime() - t) / 1000000 + " ms");
                walkBunker(v, new int[]{Bunker.CX, Bunker.G + 1, 12}, "" + s);
            }
        }
    }

    private static BlockPos at(int lx, int ly, int lz) { return new BlockPos(b.wx(lx, lz), b.g - Bunker.G + ly, b.wz(lx, lz)); }

    /** refugio suelto norte|... x : solo la puerta, en el aire de un mundo plano, para probar el mecanismo con ligero.sh */
    private static void loose(MinecraftServer s, ServerLevel l, net.minecraft.core.Direction f, int x) throws Exception {
        gen(s, x, 0, 3);
        b = new Bunkers.Bunker(x, 0, 60, f, 7, com.fallencities.build.Theme.TEMPERATE);
        var v = b.vox();
        for (int i = 0; i < v.sx; i++) for (int k = 0; k < v.sz; k++) for (int j = Bunker.G; j < v.sy; j++) {
            int z = b.lz(b.x0 + i, b.z0 + k); BlockState o = v.get(i, j, k);
            if (o == null || z < 4 || z > 12) continue;
            BlockPos at = new BlockPos(b.x0 + i, b.g - Bunker.G + j, b.z0 + k);
            l.setBlock(at, o, 2 | 16);
            var t = v.tagAt(i, j, k); var e = l.getBlockEntity(at);
            if (t != null && e != null) e.loadWithComponents(t, l.registryAccess());
        }
        for (int[] g : com.fallencities.gen.BunkerGen.glued(b)) {
            var t = com.fallencities.Models.glue(g[3], g[4], g[5]).copy(); var n = new net.minecraft.nbt.ListTag();
            for (int k = 0; k < 3; k++) n.add(net.minecraft.nbt.DoubleTag.valueOf(g[k]));
            t.put("Pos", n);
            net.minecraft.world.entity.EntityType.create(t, l).ifPresent(l::addFreshEntity);
        }
    }

    private static void state(ServerLevel l) {
        StringBuilder sb = new StringBuilder();
        for (int y = 9; y >= 0; y--) { sb.append("\nDEV   "); for (int x = -5; x <= 13; x++) { BlockState o = l.getBlockState(at(Bunker.CX + x, Bunker.G + y, Bunker.DOOR)); String i = BuiltInRegistries.BLOCK.getKey(o.getBlock()).getPath(); sb.append(o.isAir() ? '.' : i.contains("piston_head") ? 'h' : i.contains("pole") ? '-' : i.contains("piston") ? 'P' : i.contains("casing") || i.contains("sheet") || i.contains("hull") || i.contains("iron_block") ? 'O' : '#'); } }
        System.out.println("DEV puerta" + sb);
        if (l.getBlockEntity(at(Bunker.CX + 11, Bunker.G + 2, Bunker.DOOR)) instanceof com.simibubi.create.content.contraptions.piston.LinearActuatorBlockEntity m) System.out.println("DEV pistón corre " + m.running + " posición " + m.offset + " velocidad " + m.getSpeed() + " en marcha " + m.movedContraption + " fallo " + (m.getLastAssemblyException() == null ? null : m.getLastAssemblyException().component.getString()) + " " + m.getBlockState());
        BlockPos base = at(Bunker.CX + 11, Bunker.G + 2, Bunker.DOOR); // qué pieza no deja mover la puerta hacia cada lado
        if (l.getBlockState(base).hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING)) for (boolean back : new boolean[]{true, false}) try {
            var f = l.getBlockState(base).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING);
            var c = new com.simibubi.create.content.contraptions.piston.PistonContraption(f, back); var way = back ? f.getOpposite() : f; StringBuilder hit = new StringBuilder();
            boolean ok = c.assemble(l, base); int ahead = 0; while (com.simibubi.create.content.contraptions.piston.MechanicalPistonBlock.isExtensionPole(l.getBlockState(base.relative(f, ahead + 1)))) ahead++;
            if (com.simibubi.create.content.contraptions.piston.MechanicalPistonBlock.isPistonHead(l.getBlockState(base.relative(f, ahead + 1)))) ahead++;
            for (BlockPos o : c.getOrCreateColliders(l, way)) { BlockPos n = o.offset(c.anchor.relative(f, ahead)).relative(way); BlockState t = l.getBlockState(n); if (!t.canBeReplaced() && !t.getCollisionShape(l, n).isEmpty()) hit.append(' ').append(b.lx(n.getX(), n.getZ()) - Bunker.CX).append(',').append(n.getY() - b.g).append(',').append(b.lz(n.getX(), n.getZ())).append('=').append(BuiltInRegistries.BLOCK.getKey(t.getBlock()).getPath()); }
            System.out.println("DEV " + (back ? "abrir" : "cerrar") + " monta " + ok + ", bloques " + c.getBlocks().size() + ", choca con" + hit);
        } catch (Exception e) { System.out.println("DEV no monta: " + e); }
        System.out.println("DEV pegamento " + l.getEntitiesOfClass(com.simibubi.create.content.contraptions.glue.SuperGlueEntity.class, new net.minecraft.world.phys.AABB(at(Bunker.CX, Bunker.G + 4, 8)).inflate(12)).size() + " zombies " + l.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class, new net.minecraft.world.phys.AABB(b.x, b.g, b.z, b.x, b.g, b.z).inflate(80)).size());
        for (int x = 0; x < Bunker.SX; x++) for (int y = Bunker.G; y < Bunker.SY; y++) for (int z = 0; z < 19; z++) {
            BlockPos k = at(x, y, z); BlockState o = l.getBlockState(k); String i = BuiltInRegistries.BLOCK.getKey(o.getBlock()).toString();
            if (!i.contains("turret") && !i.contains("redstone_link") && !i.contains("lever")) continue;
            var e = l.getBlockEntity(k); System.out.println("DEV " + o + " " + (e == null ? "" : e.saveWithoutMetadata(l.registryAccess())));
        }
    }

    /** Vista con lo de encima de top quitado, o sin lo que queda a un lado del plano side (nx, nz, d). */
    private static void cut(ServerLevel l, String out, double x, double y, double z, double yaw, double pitch, double fov, int top, double[] side) throws Exception {
        int cx = b.wx(Bunker.CX, 30), cz = b.wz(Bunker.CX, 30), R = 44;
        Map<Long, LevelChunk> c = World.C;
        Shot.Grid g = (px, py, pz) -> {
            if (py > top || side != null && px * side[0] + pz * side[1] > side[2]) return null;
            LevelChunk k = c.get(Memo.key(px >> 4, pz >> 4));
            if (k == null) return null;
            BlockState o = k.getSection(k.getSectionIndex(py)).getBlockState(px & 15, py & 15, pz & 15);
            return o.isAir() ? null : o;
        };
        Shot.render(g, new int[]{cx - R, b.g - 52, cz - R}, new int[]{cx + R, b.g + 40, cz + R}, new double[]{x, y, z}, yaw, pitch, fov, 1100, 800, new File(out));
    }
}
