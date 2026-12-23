package com.fallencities.dev;

import com.fallencities.build.Bunker;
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
    private static Quarry q;

    static void run(MinecraftServer s, String[] a) throws Exception {
        ServerLevel l = s.overworld();
        WorldPlan p = WorldPlan.of(l);
        switch (a[0]) {
            case "secretos" -> { // secretos [n] : cuántas minas y refugios hay en n celdas a la redonda
                int n = a.length > 1 ? Integer.parseInt(a[1]) : 3, towns = 0, mines = 0; StringBuilder sb = new StringBuilder(); long t = System.nanoTime();
                for (int i = -n; i <= n; i++) for (int j = -n; j <= n; j++) { Site o = p.siteAt(i, j); if (o == null || o.mega()) continue; towns++; List<Quarry> m = p.quarries.near(o.cx() + 1, o.cz(), 400); for (Quarry k : m) if (Math.hypot(k.x - o.cx(), k.z - o.cz()) < 700) { mines++; sb.append(" mina ").append(k.x).append(',').append(k.g).append(',').append(k.z).append(" R").append(k.R).append(" hondo ").append(k.depth()).append(" camino ").append(k.track.n).append(';'); break; } }
                System.out.println("DEV minas: descartes " + Quarry.WHY + " (sin terreno, altura, vía o central, carretera, sin salida, puente)");
                System.out.println("DEV pueblos " + towns + " con mina " + mines + " en " + (System.nanoTime() - t) / 1000000 + " ms:" + sb);
                t = System.nanoTime(); Set<Bunkers.Bunker> bs = new LinkedHashSet<>(); int sp = com.fallencities.FCConfig.BUNKER_SPACING.get();
                for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) { var o = p.bunkers.nearest(i * sp + sp / 2, j * sp + sp / 2, 0); if (o != null) bs.add(o); }
                System.out.println("DEV refugios " + bs.size() + " de " + 4 * n * n + " celdas en " + (System.nanoTime() - t) / 1000000 + " ms");
                for (var o : bs) System.out.println("DEV   " + o.x + " " + o.g + " " + o.z + " mira " + o.front);
            }
            case "mina" -> mine(s, l, p, a);
            case "refugio" -> bunker(s, l, p, a);
        }
    }

    private static void gen(MinecraftServer s, int x, int z, int r) throws Exception { World.C.clear(); World.run(s, new String[]{"gen", "" + x, "" + z, "" + r}); }

    /** mina salida x z : la más cercana, de lejos, en planta, desde el borde y desde el fondo; tiempos y vetas a la vista */
    private static void mine(MinecraftServer s, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        q = p.quarries.nearest(Integer.parseInt(a[2]), Integer.parseInt(a[3]), 5);
        if (q == null) { System.out.println("DEV sin mina"); return; }
        System.out.println("DEV mina " + q.x + " " + q.g + " " + q.z + " R" + q.R + " hondo " + q.depth() + " entrada " + q.gate + " camino " + q.track.n + " llegada " + q.arrival());
        QuarryGen.NANOS.reset(); QuarryGen.CHUNKS.reset();
        gen(s, q.x, q.z, 8);
        System.out.printf("DEV mina: %d chunks, %.2f ms cada uno%n", QuarryGen.CHUNKS.sum(), QuarryGen.NANOS.sum() / 1e6 / Math.max(1, QuarryGen.CHUNKS.sum()));
        Map<String, Integer> ore = new TreeMap<>(); int pool = 0, leak = 0;
        // agua o lava que toca el aire del cráter; las cuevas selladas tras la pared no cuentan
        Set<BlockPos> air = new HashSet<>(); Deque<BlockPos> todo = new ArrayDeque<>(); Set<BlockPos> seen = new HashSet<>();
        for (int y = q.g - q.depth() + 1; y <= q.g; y++) { BlockPos o = new BlockPos(q.x, y, q.z); if (l.getBlockState(o).isAir() && air.add(o)) todo.add(o); }
        while (!todo.isEmpty()) { BlockPos o = todo.poll(); for (var d : net.minecraft.core.Direction.values()) {
            BlockPos n = o.relative(d); if (n.getY() > q.g || q.rim(n.getX(), n.getZ()) > q.R + 4) continue;
            BlockState m = l.getBlockState(n);
            if (m.isAir()) { if (air.add(n)) todo.add(n); }
            else if (!m.getFluidState().isEmpty() && seen.add(n)) { if (m.getFluidState().isSource() && n.getY() == q.g - q.depth() && !m.is(net.minecraft.world.level.block.Blocks.LAVA)) pool++; else leak++; }
        } }
        for (int x = q.x - 66; x <= q.x + 66; x++) for (int z = q.z - 66; z <= q.z + 66; z++) for (int y = q.g - q.depth() - 1; y <= q.g; y++) {
            BlockState b = l.getBlockState(new BlockPos(x, y, z));
            if (b.isAir()) continue;
            boolean open = false;
            for (var d : net.minecraft.core.Direction.values()) open |= q.rim(x + d.getStepX(), z + d.getStepZ()) < q.R + 1 && l.getBlockState(new BlockPos(x, y, z).relative(d)).isAir();
            if (!open) continue;
            String id = BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
            if (id.contains("_ore") || id.startsWith("raw_")) ore.merge(id.replace("deepslate_", ""), 1, Integer::sum);
        }
        System.out.println("DEV vetas a la vista " + ore + "; charcos " + pool + ", agua o lava que entra " + leak);
        double gx = q.gate.getStepX(), gz = q.gate.getStepZ(), sx = -gz, sz = gx;
        double ex = q.x + gx * 95 + sx * 50, ez = q.z + gz * 95 + sz * 50;
        World.shotAt(l, a[1] + "_a.png", ex, q.g + 62, ez, yaw(ex, ez, q.x, q.z), 36, 75, p);
        World.shotAt(l, a[1] + "_b.png", q.x + .5, q.g + 125, q.z + .5, 0, 89.9, 62, p);
        ex = q.x + gx * (q.R + 28); ez = q.z + gz * (q.R + 28);
        World.shotAt(l, a[1] + "_c.png", ex, q.g + 9, ez, yaw(ex, ez, q.x, q.z), 12, 85, p);
        World.shotAt(l, a[1] + "_d.png", q.x + .5, q.g - q.depth() + 3.6, q.z + .5, yaw(0, 0, gx + sx * .8, gz + sz * .8), -22, 95, p);
        World.shotAt(l, a[1] + "_e.png", q.x + .5, q.g - q.depth() + 9, q.z + .5, yaw(0, 0, -gx - sx, -gz - sz), 4, 95, p);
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
        int[] f = {Bunker.G, Bunker.A, Bunker.T}; String[] n = {"_e.png", "_v.png", "_t.png"};
        double cx = b.wx(Bunker.CX, 36) + .5, cz = b.wz(Bunker.CX, 36) + .5, yw = b.front.getOpposite().toYRot();
        for (int k = 0; k < 3; k++) { int y = b.g - Bunker.G + f[k]; double qx = b.wx(Bunker.CX, k == 0 ? 10 : 36) + .5, qz = b.wz(Bunker.CX, k == 0 ? 10 : 36) + .5; cut(l, a[1] + n[k], qx + fx * 14, y + (k == 0 ? 30 : 44), qz + fz * 14, yw, 72, 60, y + 4, null); }
        // corte a lo largo por el pasillo
        ex = cx + sx * 46 + fx * 8; ez = cz + sz * 46 + fz * 8;
        cut(l, a[1] + "_c.png", ex, b.g + 2, ez, yaw(ex, ez, cx + fx * 8, cz + fz * 8), 6, 70, 999, new double[]{sx, sz, b.x * sx + b.z * sz});
        for (int[] o : new int[][]{{Bunker.CX, 28, Bunker.A, 0}, {12, 34, Bunker.A, 0}, {8, 47, Bunker.T, 1}, {36, 33, Bunker.T, 1}, {36, 14, Bunker.T, 0}, {12, 43, Bunker.T, 1}, {CXH, 17, Bunker.G, 1}})
            World.shotAt(l, a[1] + "_i" + o[0] + "_" + o[1] + ".png", b.wx(o[0], o[1]) + .5, b.g - Bunker.G + o[2] + 3.4, b.wz(o[0], o[1]) + .5, yw + (o[3] == 1 ? 180 : 0), 8, 95, p);
        state(l);
    }

    private static final int CXH = Bunker.CX;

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
        Shot.render(g, new int[]{cx - R, b.g - 20, cz - R}, new int[]{cx + R, b.g + 40, cz + R}, new double[]{x, y, z}, yaw, pitch, fov, 1100, 800, new File(out));
    }
}
