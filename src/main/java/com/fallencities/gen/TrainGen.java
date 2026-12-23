package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.Models;
import com.fallencities.build.B;
import com.fallencities.build.Mobs;
import com.fallencities.build.Vox;
import com.fallencities.util.Rand;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Pone trenes sobre una vía recta: enteros y con pegamento para que Create los monte, o abandonados. */
final class TrainGen {
    /**
     * (x, y, z) = bloque de vía bajo el primer bogie; el tren se extiende hacia dir (+1 o -1) en X o en Z.
     * ruin = 0 entero y listo para montar; 1 = restos.
     */
    static void train(W w, List<Models.Part> parts, boolean alongX, int x, int y, int z, int dir, long seed, double ruin, String loot) {
        int n = 0;
        for (Models.Part p : parts) {
            Models.Car c = dir > 0 ? p.car() : p.car().flip();
            int u = dir > 0 ? p.at() : -p.at() - c.len() + 1, half = c.wide() / 2, x0 = x + (alongX ? u : -half), z0 = z + (alongX ? -half : u), y0 = y + 1 - c.low();
            long own = Rand.hash(seed, n++, 5);
            if (x0 > w.x0 + 15 || z0 > w.z0 + 15 || x0 + (alongX ? c.len() : c.wide()) <= w.x0 || z0 + (alongX ? c.wide() : c.len()) <= w.z0) continue;
            Vox v = c.vox(alongX);
            car(w, v, x0, y0, z0, own, ruin);
            if (ruin == 0) for (double[] g : Models.glue(c)) {
                double sx = alongX ? g[3] : g[5], sz = alongX ? g[5] : g[3];
                w.entity(x0 + (alongX ? g[0] : g[2]), y0 + g[1], z0 + (alongX ? g[2] : g[0]), Models.glue(sx, g[4], sz));
            } else inside(w, v, x0, y0 + c.low(), z0, own, loot);
        }
    }

    private static void car(W w, Vox v, int x0, int y0, int z0, long seed, double ruin) {
        for (int x = Math.max(w.x0, x0); x < Math.min(w.x0 + 16, x0 + v.sx); x++) for (int z = Math.max(w.z0, z0); z < Math.min(w.z0 + 16, z0 + v.sz); z++) for (int y = 0; y < v.sy; y++) {
            BlockState s = v.get(x - x0, y, z - z0);
            if (s == null || ruin > 0 && lost(s, seed, x, y, z, ruin)) continue;
            w.set(x, y0 + y, z, s, v.tagAt(x - x0, y, z - z0));
        }
    }

    /** Lo que ya no está: cristales y puertas antes que la chapa. Los bogies aguantan. */
    static boolean lost(BlockState s, long seed, int x, int y, int z, double ruin) {
        if (Models.bogey(s)) return false;
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        boolean door = s.getBlock() instanceof DoorBlock || id.contains("door"), soft = door || id.contains("glass") || id.contains("window") || id.contains("controls");
        return Rand.at(seed, x, door ? 0 : y, z) < (soft ? .3 : .07) * ruin;
    }

    /** Algún barril, telarañas y, a veces, un spawner, sobre el suelo del vagón. */
    private static void inside(W w, Vox v, int x0, int y0, int z0, long seed, String loot) {
        boolean ax = v.sx > v.sz;
        int len = Math.max(v.sx, v.sz), mid = Math.min(v.sx, v.sz) / 2, y = y0 + 2;
        Rand r = new Rand(seed);
        boolean nest = r.chance(.5 * FCConfig.SPAWNERS.get());
        int at = r.i(3, len - 4);
        for (int k = 2; k < len - 2; k++) {
            double q = r.d();
            int x = x0 + (ax ? k : mid), z = z0 + (ax ? mid : k);
            if (!w.in(x, z) || !w.get(x, y, z).isAir()) continue;
            if (k == at && nest) w.set(x, y, z, B.s("spawner"), Mobs.spawner(Mobs.Kind.WALKERS, new Rand(Rand.hash(seed, x, z))));
            else if (q < .09) SewerGen.barrel(w, x, y, z, loot, seed);
            else if (q < .22 && w.get(x, y + 1, z).isAir()) w.set(x, y + 1, z, "cobweb");
        }
    }

    private TrainGen() {}
}
