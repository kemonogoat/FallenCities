package com.fallencities.dev;

import com.fallencities.gen.ClimateGen;
import com.fallencities.plan.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/** clima busca arena|roja|nieve|mezcla : la metrópolis más cercana toda de eso, o la ciudad con borde de clima; luego valen «destino gen» y «destino ver». clima [no|si] : apaga o enciende lo del clima; sin nada, cuenta en lo generado arena sin base, nieve sin apoyo, hielo suelto, puertas a las que se llega y calles cortadas. */
final class Clima {
    static void run(ServerLevel l, WorldPlan p, City city, Collection<LevelChunk> all, String[] a) {
        if (a.length > 2 && a[1].equals("busca")) { find(p, a[2]); return; }
        if (a.length > 1 && !a[1].equals("detalle")) { ClimateGen.on = a[1].equals("si"); System.out.println("DEV clima " + (ClimateGen.on ? "encendido" : "apagado")); return; }
        long built, n = Math.max(1, ClimateGen.CHUNKS.sumThenReset());
        System.out.printf(Locale.ROOT, "DEV clima: %d chunks, %.2f ms cada uno, y aparte %.2f de construir edificios%n", n, (ClimateGen.NANOS.sumThenReset() - (built = ClimateGen.building())) / 1e6 / n, built / 1e6 / n);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        Map<String, Integer> bad = new TreeMap<>(), what = new TreeMap<>();
        List<String> where = new ArrayList<>();
        Set<Long> in = new HashSet<>();
        for (LevelChunk c : all) in.add(com.fallencities.util.Memo.key(c.getPos().x, c.getPos().z));
        Map<Long, int[]> floor = new HashMap<>();
        for (LevelChunk c : all) {
            Cols q = p.cols(c.getPos().x, c.getPos().z);
            for (int z = c.getPos().getMinBlockZ(); z <= c.getPos().getMaxBlockZ(); z++) for (int x = c.getPos().getMinBlockX(); x <= c.getPos().getMaxBlockX(); x++) {
                int k = q.i(x, z);
                if (q.kind[k] == 0) continue;
                int y0 = Math.floorDiv(q.h2[k], 2);
                for (int y = y0 - 2; y < y0 + 90; y++) {
                    BlockState b = c.getBlockState(m.set(x, y, z));
                    if (b.isAir()) continue;
                    BlockState u = c.getBlockState(m.set(x, y - 1, z));
                    String s = null;
                    if (b.getBlock() instanceof FallingBlock && FallingBlock.isFree(u)) s = "cae " + b.getBlock().getDescriptionId();
                    if (b.is(Blocks.SNOW) && !b.canSurvive(l, m.set(x, y, z))) s = "nieve sin apoyo";
                    if (s != null) { bad.merge(s, 1, Integer::sum); if (where.size() < 12) where.add(s + "@" + x + "," + y + "," + z + " sobre " + u.getBlock()); }
                    if (b.is(BlockTags.SAND) || b.is(BlockTags.SNOW) || b.is(BlockTags.ICE)) what.merge(b.getBlock().getDescriptionId(), 1, Integer::sum);
                }
            }
        }
        System.out.println("DEV clima bloques " + what + " | mal " + bad + " " + where);
        if (a.length > 1) for (Lot q : city.lots) if (in.contains(com.fallencities.util.Memo.key(q.x0 >> 4, q.z0 >> 4))) System.out.println("DEV   parcela " + q.type + " " + (q.x0 - city.cx) + " " + (q.z0 - city.cz) + " a " + (q.x1 - city.cx) + " " + (q.z1 - city.cz) + " nivel " + (q.level - (int) city.surf(q.x0, q.z0)) + (q.big == null ? "" : " singular"));
        // andando desde la calzada: se sube uno, se baja tres
        ArrayDeque<long[]> f = new ArrayDeque<>();
        Set<Long> seen = new HashSet<>();
        int lanes = 0, got = 0;
        List<int[]> way = new ArrayList<>();
        for (LevelChunk c : all) {
            Cols q = p.cols(c.getPos().x, c.getPos().z);
            for (int z = c.getPos().getMinBlockZ(); z <= c.getPos().getMaxBlockZ(); z++) for (int x = c.getPos().getMinBlockX(); x <= c.getPos().getMaxBlockX(); x++) if (q.kind[q.i(x, z)] == Cols.LANE) way.add(new int[]{x, z, Math.floorDiv(q.h2[q.i(x, z)], 2)});
        }
        if (way.isEmpty()) return;
        way.sort(Comparator.comparingDouble(o -> Math.hypot(o[0] - city.cx, o[1] - city.cz)));
        for (int[] o : way) { int y = stand(l, m, o[0], o[2] + 1, o[1], 6); if (y != MIN) { f.add(new long[]{o[0], y, o[1]}); seen.add(BlockPos.asLong(o[0], y, o[1])); break; } }
        while (!f.isEmpty()) {
            long[] o = f.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int x = (int) o[0] + d.getStepX(), z = (int) o[2] + d.getStepZ();
                if (!in.contains(com.fallencities.util.Memo.key(x >> 4, z >> 4))) continue;
                for (int dy = 1; dy >= -3; dy--) {
                    int y = (int) o[1] + dy;
                    if (!open(l, m, x, y, z) || !open(l, m, x, y + 1, z) || open(l, m, x, y - 1, z)) continue;
                    if (dy > 0 && !open(l, m, (int) o[0], (int) o[1] + 2, (int) o[2])) continue;
                    if (seen.add(BlockPos.asLong(x, y, z))) f.add(new long[]{x, y, z});
                    break;
                }
            }
        }
        for (int[] o : way) { lanes++; for (int y = o[2] - 1; y < o[2] + 9; y++) if (seen.contains(BlockPos.asLong(o[0], y, o[1]))) { got++; break; } }
        int doors = 0, ok = 0, deep = 0;
        StringBuilder no = new StringBuilder();
        for (Lot q : city.lots) {
            if (q.empty()) continue;
            int[] d = ClimateGen.door(q);
            if (!in.contains(com.fallencities.util.Memo.key(d[0] >> 4, d[2] >> 4)) || !in.contains(com.fallencities.util.Memo.key(d[0] + 8 * q.front.getStepX() >> 4, d[2] + 8 * q.front.getStepZ() >> 4))) continue;
            if (ClimateGen.buried(p, city, q)) { deep++; continue; }
            doors++;
            boolean r = false;
            for (int x = -1; x <= 1 && !r; x++) for (int z = -1; z <= 1 && !r; z++) for (int y = -1; y <= 3 && !r; y++) r = seen.contains(BlockPos.asLong(d[0] + x, d[1] + y, d[2] + z));
            if (r) ok++; else no.append(" ").append(q.type).append("@").append(d[0]).append(",").append(d[1]).append(",").append(d[2]);
        }
        System.out.println("DEV clima calzada pisable " + got + " de " + lanes + " | puertas " + ok + " de " + doors + ", enterrados aparte " + deep + " | sin llegar" + no);
    }

    private static final int MIN = Integer.MIN_VALUE;

    private static boolean open(ServerLevel l, BlockPos.MutableBlockPos m, int x, int y, int z) {
        BlockState b = l.getBlockState(m.set(x, y, z));
        if (b.isAir() || b.getBlock() instanceof DoorBlock || b.getBlock() instanceof FenceGateBlock) return true;
        var s = b.getCollisionShape(l, m);
        return s.isEmpty() || s.max(Direction.Axis.Y) <= .55;
    }

    private static int stand(ServerLevel l, BlockPos.MutableBlockPos m, int x, int y, int z, int up) {
        for (int k = 0; k <= up; k++) if (open(l, m, x, y + k, z) && open(l, m, x, y + k + 1, z) && !open(l, m, x, y + k - 1, z)) return y + k;
        return MIN;
    }

    private static void find(WorldPlan p, String k) {
        boolean mix = k.equals("mezcla");
        for (int q = 0; q < 14; q++) for (int j = -q; j <= q; j++) for (int i = -q; i <= q; i++) {
            Site s = Math.max(Math.abs(i), Math.abs(j)) == q ? p.siteAt(i, j) : null;
            if (s == null || !mix && !s.mega()) continue;
            int hit = 0;
            for (int n = 0; n < 9; n++) {
                int x = s.cx() + (n == 0 ? 0 : (int) (Math.cos(n * Math.PI / 4) * s.R() * .6)), z = s.cz() + (n == 0 ? 0 : (int) (Math.sin(n * Math.PI / 4) * s.R() * .6)), y = (int) p.t.near(x, z);
                int g = ClimateGen.climate(p.t.biome(x, y, z), new BlockPos(x, y + 1, z));
                if (mix ? g >= 0 : g == (k.equals("arena") ? 0 : k.equals("roja") ? 1 : 2)) hit++;
            }
            if (mix ? hit < 3 || hit > 6 : hit < 8) continue;
            City c = p.cityAt(s);
            Destino.c = World.city = c;
            System.out.println("DEV clima " + k + " " + c.name + " en " + c.cx + " " + (int) c.surf(c.cx, c.cz) + " " + c.cz + " R" + c.R + " " + hit + "/9 " + Fate.of(p, c));
            return;
        }
        System.out.println("DEV clima " + k + " ninguna");
    }
}
