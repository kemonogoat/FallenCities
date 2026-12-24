package com.fallencities.dev;

import com.fallencities.build.B;
import com.fallencities.plan.Quarry;
import com.fallencities.plan.WorldPlan;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

/** Vía de otro mod a través de una mina: red mina pon x z, red mina ver salida, red mina cerca salida. */
final class ViaMina {
    private static Quarry q;
    private static int z, y;

    static void run(ServerLevel l, String[] a) {
        WorldPlan p = WorldPlan.of(l);
        switch (a[2]) {
            // a falta de que otro mod la trace por ahí, una vía recta sobre un muro macizo hasta el suelo, recién generados sus chunks
            case "pon" -> {
                q = p.quarries.nearest(Integer.parseInt(a[3]), Integer.parseInt(a[4]), 5);
                if (q == null) { System.out.println("DEV sin mina"); return; }
                z = q.z + q.R / 3; y = q.g + 3;
                int x0 = q.x - q.reach() - 16, x1 = q.x + q.reach() + 16, n = 0;
                for (int cx = (x0 >> 4) - 2; cx <= (x1 >> 4) + 2; cx++) for (int j = -3; j <= 3; j++) { l.setChunkForced(cx, (z >> 4) + j, true); l.getChunk(cx, (z >> 4) + j); }
                for (int x = x0; x <= x1; x++) for (int v = -5; v <= 5; v++) {
                    int f = l.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z + v);
                    for (int h = f; h < y; h++, n++) l.setBlock(new BlockPos(x, h, z + v), B.s((x + h) % 5 == 0 ? "cobblestone" : "stone_bricks"), 2);
                    if (Math.abs(v) == 5) l.setBlock(new BlockPos(x, y, z + v), B.s("stone_brick_wall"), 3);
                    if (v == 0) l.setBlock(new BlockPos(x, y, z), B.s("create:track[shape=xo]"), 3);
                }
                System.out.println("DEV mina " + q.x + " " + q.g + " " + q.z + " R" + q.R + " hondo " + q.depth() + "; vía en z " + z + " y " + y + ", relleno " + n);
            }
            // la mina entera con la vía, y luego de lado desde dentro del cráter; dice cuánto muro queda
            case "ver" -> {
                if (q == null) { System.out.println("DEV sin mina"); return; }
                int wall = 0, track = 0, bent = 0;
                for (int x = q.x - q.R + 6; x <= q.x + q.R - 6; x++) for (int v = -16; v <= 16; v++) {
                    if (q.rim(x, z + v) >= q.R - 2) continue;
                    for (int h = q.g - q.depth() - 2; h <= y; h++) {
                        var s = l.getBlockState(new BlockPos(x, h, z + v));
                        if (h < y - 2 && (s.is(net.minecraft.world.level.block.Blocks.STONE_BRICKS) || s.is(net.minecraft.world.level.block.Blocks.COBBLESTONE))) wall++;
                        if (com.fallencities.gen.RailCross.rail(s)) track++;
                        if (s.is(B.s("create:industrial_iron_block").getBlock())) bent++;
                    }
                }
                System.out.println("DEV en el cráter: muro " + wall + ", vía " + track + ", hierro de caballetes " + bent);
                try {
                    World.run(l.getServer(), new String[]{"gen", "" + q.x, "" + q.z, "" + (q.reach() + 40) / 16});
                    double r = q.R * .75;
                    World.shotAt(l, a[3].replace(".png", "_0.png"), q.x + r, q.g + 45, z - q.R * 1.2, Math.toDegrees(Math.atan2(r, q.R * 1.2)), 30, 78, p);
                    World.shotAt(l, a[3].replace(".png", "_1.png"), q.x, q.g - q.depth() / 2. + 4, z - 38, 0, 0, 90, p);
                    World.shotAt(l, a[3].replace(".png", "_2.png"), q.x + .5 - q.R * .6, y + 6, z + 14.5, -115, 28, 85, p);
                } catch (Exception e) { System.out.println("DEV ver: " + e); }
            }
        }
    }
}
