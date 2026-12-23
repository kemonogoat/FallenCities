package com.fallencities.dev;

import com.fallencities.plan.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Pone una vía ajena encima de una torre nuestra y mira si se retira entera. */
final class Pisa {
    // pisa salida apoyo MODELO ESTADO k | torre MODELO | pilar i
    static void run(ServerLevel l, WorldPlan p, City city, String[] a) throws Exception {
        int[] at = null; int h = 20, side = 0; boolean ax = true;
        switch (a[2]) {
            case "apoyo" -> {
                int k = a.length > 5 ? Integer.parseInt(a[5]) : 0;
                Set<Road> rs = new LinkedHashSet<>();
                for (int gx = -1; gx <= 0; gx++) for (int gz = -1; gz <= 0; gz++) { Site o = p.siteAt(gx, gz); if (o != null) rs.addAll(p.roadsNear(o.cx() + o.R() + 200, o.cz(), 0)); }
                for (Road r : rs) if (r.power != null) for (var o : r.power.supports) if (at == null && o.model().name().equals(a[3]) && o.state().name().equals(a[4]) && k-- == 0) { at = new int[]{o.x() + o.fx() * (o.stands() ? 0 : 14), o.g(), o.z() + o.fz() * (o.stands() ? 0 : 14)}; h = o.h(); ax = !o.alongX(); }
            }
            case "torre" -> { for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) { if (at != null) continue; Mast m = p.mastAt(i, j); if (m != null && m.kind.name().equals(a[3])) { at = new int[]{m.x(), m.g(), m.z()}; h = m.h(); side = 4; } } }
            case "pilar" -> { Cable c = p.cableNear(city.cx, city.cz); if (c != null) { int[] o = c.p[Integer.parseInt(a[3])]; at = new int[]{o[0], o[2], o[1]}; h = 14; } }
        }
        if (at == null) { System.out.println("DEV pisa: no hay"); return; }
        int bx = at[0], g = at[1], bz = at[2], R = Math.max(40, a[2].equals("apoyo") ? 56 : a[2].equals("torre") ? 100 : 40);
        World.C.clear();
        World.run(l.getServer(), new String[]{"gen", "" + bx, "" + bz, "" + (R / 16 + 1)});
        Map<String, Integer> was = count(l, bx, g, bz, h);
        double ex = bx + 34, ez = bz + 34, yaw = Math.toDegrees(Math.atan2(34, -34));
        World.shotAt(l, a[1] + "_0.png", ex, g + 24, ez, yaw, 12, 80, p);
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        int t = g + 1;
        for (int u = -44; u <= 44; u++) for (int v = -2; v <= 2; v++) {
            int x = bx + (ax ? u : v + side), z = bz + (ax ? v + side : u);
            l.setBlock(q.set(x, t - 1, z), Blocks.GRAVEL.defaultBlockState(), 18);
            for (int y = t; y <= t + 5; y++) l.setBlock(q.set(x, y, z), Blocks.AIR.defaultBlockState(), 18);
            if (v == 0) l.setBlock(q.set(x, t, z), com.simibubi.create.AllBlocks.TRACK.getDefaultState().setValue(com.simibubi.create.content.trains.track.TrackBlock.SHAPE, ax ? com.simibubi.create.content.trains.track.TrackShape.XO : com.simibubi.create.content.trains.track.TrackShape.ZO), 18);
        }
        List<ChunkPos> cs = new ArrayList<>();
        for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) cs.add(new ChunkPos((bx >> 4) + i, (bz >> 4) + j));
        long t0 = System.nanoTime();
        com.fallencities.DevHook.sweep(l, cs);
        long ms = (System.nanoTime() - t0) / 1000000;
        int n = l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at[0] - 40, g - 20, at[2] - 40, at[0] + 40, g + 100, at[2] + 40)).size();
        System.out.println("DEV pisa " + String.join(" ", a) + " en " + bx + " " + g + " " + bz + ": antes " + was + ", después " + count(l, bx, g, bz, h) + "; " + ms + " ms, objetos sueltos " + n + "; " + com.fallencities.DevHook.done());
        World.shotAt(l, a[1] + "_1.png", ex, g + 24, ez, yaw, 12, 80, p);
    }

    /** Piezas de torre cerca: vigas, conectores, chapas, barrotes, muros y cadenas. */
    private static Map<String, Integer> count(ServerLevel l, int x, int g, int z, int h) {
        Map<String, Integer> m = new TreeMap<>();
        int R = Math.min(90, h + 16);
        for (BlockPos p : BlockPos.betweenClosed(x - R, g - 14, z - R, x + R, g + h + 6, z + R)) {
            BlockState s = l.getBlockState(p);
            String k = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
            if (k.matches(".*(girder|connector|sheet_metal|bars|conveyor|_wall|chain|motor|glass_pane|cut_copper_slab|lightning_rod|shaft|fence|chest|barrel).*")) m.merge(k, 1, Integer::sum);
        }
        return m;
    }

    private Pisa() {}
}
