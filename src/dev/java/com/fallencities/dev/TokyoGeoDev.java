package com.fallencities.dev;

import com.fallencities.plan.*;
import com.fallencities.util.Memo;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Pruebas del terreno y del geofrente de Tokio-3. Las x y z son relativas a su centro; las alturas, absolutas,
 * o relativas a la meseta si empiezan por t (t+10).
 */
final class TokyoGeoDev {
    static void run(MinecraftServer s, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        Tokyo t = p.tokyo();
        if (t == null) { System.out.println("DEV geo: este mundo no tiene Tokio-3"); return; }
        switch (a[1]) {
            case "info" -> {
                System.out.println("DEV geo en " + t.x + " " + t.z + ", terreno " + t.ground + ", meseta " + t.top + ", colgantes " + t.hanging().size());
                var way = p.access.ofTokyo();
                Road r = way == null ? null : way.road();
                if (r == null) System.out.println("DEV geo autopista: ninguna");
                else for (int i : new int[]{0, r.n - 1}) System.out.printf(Locale.ROOT, "DEV geo autopista: punta en x%+.0f z%+.0f cota %d%n", r.x[i] - t.x, r.z[i] - t.z, r.h2[i] / 2);
            }
            case "gen" -> { // geo gen x0 z0 x1 z1 : los chunks de ese rectángulo
                int x0 = t.x + n(a[2]) >> 4, z0 = t.z + n(a[3]) >> 4, x1 = t.x + n(a[4]) >> 4, z1 = t.z + n(a[5]) >> 4, k = 0;
                com.fallencities.gen.TokyoGround.NANOS.reset(); com.fallencities.gen.TokyoGround.CHUNKS.reset();
                long from = System.nanoTime();
                for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
                    if (World.C.containsKey(Memo.key(x, z))) continue;
                    World.C.put(Memo.key(x, z), l.getChunk(x, z)); k++;
                }
                long q = Math.max(1, com.fallencities.gen.TokyoGround.CHUNKS.sum());
                System.out.printf(Locale.ROOT, "DEV geo: %d chunks en %d ms; el terreno y lo de abajo %.2f ms por chunk (%d)%n", k, (System.nanoTime() - from) / 1000000, com.fallencities.gen.TokyoGround.NANOS.sum() / 1e6 / q, q);
            }
            case "ver" -> { // geo ver salida x y z  x y z [fov]: desde el primer punto hacia el segundo
                double cx = t.x + n(a[3]), cy = y(t, a[4]), cz = t.z + n(a[5]), dx = t.x + n(a[6]) - cx, dy = cy - y(t, a[7]), dz = t.z + n(a[8]) - cz;
                World.shotAt(l, a[2], cx + .5, cy + .5, cz + .5, Math.toDegrees(Math.atan2(-dx, dz)), Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))), a.length > 9 ? Double.parseDouble(a[9]) : 75, p);
            }
            case "pie" -> walk(l, t); // geo pie : lo recorre andando desde el pie de la rampa sur (hace falta haber generado todo)
            case "asc" -> asc(l, t); // geo asc : carga el pozo, avisa a sus bloques y suelta un objeto abajo; luego «wait» y «geo asc2»
            case "asc2" -> asc2(l, t);
            default -> { }
        }
    }

    private static int n(String s) { return Integer.parseInt(s); }

    private static int y(Tokyo t, String s) { return s.startsWith("t") ? t.top + Integer.parseInt(s.substring(1).replace("+", "")) : Integer.parseInt(s); }

    /* ---------- ascensor ---------- */

    private static net.minecraft.world.entity.item.ItemEntity probe;

    private static void asc(ServerLevel l, Tokyo t) {
        for (int x = t.x - 16 >> 4; x <= t.x + 16 >> 4; x++) for (int z = t.z - 16 >> 4; z <= t.z + 16 >> 4; z++) l.setChunkForced(x, z, true);
        for (int x = t.x - 10; x <= t.x + 10; x++) for (int z = t.z - 10; z <= t.z + 10; z++) for (int y = Tokyo.FLOOR - 5; y <= t.top + 6; y++) {
            BlockPos o = new BlockPos(x, y, z);
            l.blockUpdated(o, l.getBlockState(o).getBlock());
            var f = l.getFluidState(o);
            if (!f.isEmpty()) l.scheduleTick(o, f.getType(), 5);
        }
        probe = new net.minecraft.world.entity.item.ItemEntity(l, t.x + .5, Tokyo.FLOOR + .3, t.z - 1.5, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE));
        probe.setDeltaMovement(0, 0, 0);
        l.addFreshEntity(probe);
    }

    private static void asc2(ServerLevel l, Tokyo t) {
        int leak = 0, water = 0;
        String where = "";
        for (int x = t.x - 14; x <= t.x + 14; x++) for (int z = t.z - 14; z <= t.z + 14; z++) for (int y = Tokyo.FLOOR; y <= t.top + 6; y++) {
            if (l.getFluidState(new BlockPos(x, y, z)).isEmpty()) continue;
            if (x == t.x && Math.abs(z - t.z) == 2) { water++; continue; }
            if (leak++ < 6) where += " " + (x - t.x) + "," + y + "," + (z - t.z);
        }
        System.out.println("DEV geo asc: agua en los tubos " + water + ", fuera " + leak + where + "; el objeto está en y=" + (probe == null ? "?" : String.format(Locale.ROOT, "%.1f (suelo %d, plaza %d)%s", probe.getY(), Tokyo.FLOOR, t.top + 1, probe.isRemoved() ? " retirado" : "")));
    }

    /* ---------- recorrido a pie ---------- */

    private static BlockState at(int x, int y, int z) {
        var c = World.C.get(Memo.key(x >> 4, z >> 4));
        return c == null ? null : c.getBlockState(new BlockPos(x, y, z));
    }

    /** Alto de lo que estorba en la celda: 0 si se pasa, hasta 1.5 en muros y vallas. */
    private static double fill(BlockState b) {
        if (b == null) return 9;
        if (b.isAir() || b.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || b.getBlock() instanceof net.minecraft.world.level.block.FenceGateBlock) return 0;
        var s = b.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        return s.isEmpty() ? 0 : s.max(Direction.Axis.Y);
    }

    /** Altura de los pies si se puede estar en la celda (x,y,z), o NaN. */
    private static double feet(int x, int y, int z) {
        double f = fill(at(x, y, z)), at;
        if (f > 0 && f < .9) at = y + f;
        else if (f == 0 && fill(at(x, y - 1, z)) >= .9 && fill(at(x, y - 1, z)) <= 1) at = y;
        else return Double.NaN;
        for (int k = y + 1; k < at + 1.8; k++) {
            BlockState b = at(x, k, z);
            if (fill(b) > 0 && !(b.getBlock() instanceof net.minecraft.world.level.block.SlabBlock && b.getValue(net.minecraft.world.level.block.SlabBlock.TYPE) == net.minecraft.world.level.block.state.properties.SlabType.TOP && k >= at + 1.29)) return Double.NaN;
        }
        return at;
    }

    private static void walk(ServerLevel l, Tokyo t) {
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        int gz = t.z + Tokyo.R + Tokyo.SKIRT;
        for (int y = t.ground + 8; y > t.ground - 8; y--) {
            BlockPos o = new BlockPos(t.x + 1, y, gz);
            if (!Double.isNaN(feet(o.getX(), y, o.getZ()))) { q.add(o); seen.add(o); break; }
        }
        while (!q.isEmpty() && seen.size() < 4_000_000) {
            BlockPos o = q.poll();
            double h = feet(o.getX(), o.getY(), o.getZ());
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int x = o.getX() + d.getStepX(), z = o.getZ() + d.getStepZ();
                if (Math.abs(x - t.x) > 360 || Math.abs(z - t.z) > 360) continue;
                for (int y = o.getY() + 1; y >= o.getY() - 3; y--) {
                    double f = feet(x, y, z);
                    if (Double.isNaN(f) || f - h > 1.05) continue;
                    BlockPos m = new BlockPos(x, y, z);
                    if (seen.add(m)) q.add(m);
                    break;
                }
            }
        }
        int f = Tokyo.FLOOR, hz = t.z + Tokyo.HQZ, r = Tokyo.R + Tokyo.SKIRT;
        String[] names = {"pie norte", "pie este", "pie oeste", "plaza", "suelo del geofrente", "cuartel: vestíbulo", "cuartel: laboratorios", "cuartel: mando", "cuartel: cámara", "muelle"};
        int[][] goals = {{t.x, t.ground + 1, t.z - r, 8}, {t.x + r, t.ground + 1, t.z, 8}, {t.x - r, t.ground + 1, t.z, 8}, {t.x + 16, t.top + 1, t.z, 8}, {t.x + 14, f, t.z, 8},
                {t.x, f, hz - 25, 6}, {t.x, f + 9, hz - 20, 4}, {t.x, f + 18, hz - 12, 4}, {t.x, f - 8, hz - 15, 3}, {t.x + 18, f, t.z - 108, 6}};
        StringBuilder out = new StringBuilder("DEV geo pie: " + seen.size() + " sitios;");
        for (int i = 0; i < names.length; i++) {
            int[] g = goals[i];
            boolean ok = false;
            for (BlockPos o : seen) if (Math.abs(o.getX() - g[0]) <= g[3] && Math.abs(o.getZ() - g[2]) <= g[3] && Math.abs(o.getY() - g[1]) <= 1) { ok = true; break; }
            out.append(' ').append(names[i]).append(ok ? " SÍ" : " NO").append(',');
        }
        System.out.println(out);
        int dark = 0, inside = 0; String where = "";
        for (BlockPos o : seen) {
            if (!t.inside(o.getX(), o.getY(), o.getZ())) continue;
            inside++;
            if (l.getBrightness(LightLayer.BLOCK, o) == 0) { if (dark++ < 6) where += " " + (o.getX() - t.x) + "," + o.getY() + "," + (o.getZ() - t.z); }
        }
        System.out.println("DEV geo luz: " + inside + " sitios pisables dentro, a oscuras " + dark + where);
        Map<String, Integer> loot = new TreeMap<>(), foreign = new TreeMap<>();
        for (var c : World.C.values()) {
            if (!(c instanceof net.minecraft.world.level.chunk.LevelChunk k)) continue;
            // los que vienen de la generación aún están sin montar: hay que pedirlos uno a uno
            for (BlockPos o : List.copyOf(k.getBlockEntitiesPos())) if (t.inside(o.getX(), o.getY(), o.getZ()) && k.getBlockEntity(o) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity b && b.getLootTable() != null)
                loot.merge(b.getLootTable().location().getPath(), 1, Integer::sum);
            for (var e : k.getAllStarts().entrySet()) if (e.getValue().isValid() && t.near(k.getPos().x * 16 + 8, k.getPos().z * 16 + 8, 0))
                foreign.merge(l.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getKey(e.getKey()).toString(), 1, Integer::sum);
        }
        System.out.println("DEV geo barriles dentro: " + loot + "; estructuras ajenas en la zona: " + foreign);
    }
}
