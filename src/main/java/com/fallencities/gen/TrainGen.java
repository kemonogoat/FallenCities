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
     * ruin = 0 entero y listo para montar; 1 = restos. Con la lista vacía no pone nada.
     */
    static void train(W w, List<Models.Part> parts, boolean alongX, int x, int y, int z, int dir, long seed, double ruin, String loot) { train(w, parts, alongX, x, y, z, dir, seed, ruin, loot, false, 0); }

    /**
     * under = respeta lo que ya haya: los escombros que cayeron encima lo atraviesan. off = bloques, con signo, que se salen de la vía
     * los últimos vagones; 0 = ninguno.
     */
    static void train(W w, List<Models.Part> parts, boolean alongX, int x, int y, int z, int dir, long seed, double ruin, String loot, boolean under, int off) {
        int n = 0;
        for (Models.Part p : parts) {
            Models.Car c = dir > 0 ? p.car() : p.car().flip();
            int u = dir > 0 ? p.at() : -p.at() - c.len() + 1, half = c.wide() / 2, x0 = x + (alongX ? u : -half), z0 = z + (alongX ? -half : u), y0 = y + 1 - c.low();
            boolean out = off != 0 && n >= parts.size() / 2;
            int side = out ? off : 0;
            long own = Rand.hash(seed, n++, 5);
            int lx = x0 + (alongX ? 0 : Math.min(0, side)), hx = x0 + (alongX ? c.len() : c.wide() + Math.max(0, side)), lz = z0 + (alongX ? Math.min(0, side) : 0), hz = z0 + (alongX ? c.wide() + Math.max(0, side) : c.len());
            if (lx > w.x0 + 15 || lz > w.z0 + 15 || hx <= w.x0 || hz <= w.z0) continue;
            Vox v = c.vox(alongX);
            if (out) { tilt(w, v, alongX, x0, y0, z0, c.low(), side, dir > 0, own, ruin, under); continue; }
            car(w, v, c.low(), x0, y0, z0, own, ruin, under);
            if (ruin == 0) for (double[] g : Models.glue(c)) {
                double sx = alongX ? g[3] : g[5], sz = alongX ? g[5] : g[3];
                w.entity(x0 + (alongX ? g[0] : g[2]), y0 + g[1], z0 + (alongX ? g[2] : g[0]), Models.glue(sx, g[4], sz));
            } else inside(w, v, x0, y0 + c.low(), z0, own, loot);
        }
    }

    private static void car(W w, Vox v, int low, int x0, int y0, int z0, long seed, double ruin, boolean under) {
        for (int x = Math.max(w.x0, x0); x < Math.min(w.x0 + 16, x0 + v.sx); x++) for (int z = Math.max(w.z0, z0); z < Math.min(w.z0 + 16, z0 + v.sz); z++) for (int y = 0; y < v.sy; y++) {
            BlockState s = v.get(x - x0, y, z - z0);
            if (y >= low && soft(w.get(x, y0 + y, z))) w.set(x, y0 + y, z, B.AIR);
            if (s == null || ruin > 0 && lost(s, seed, x, y, z, ruin) || under && !free(w.get(x, y0 + y, z))) continue;
            w.set(x, y0 + y, z, s, v.tagAt(x - x0, y, z - z0));
        }
    }

    /** Vagón cruzado: cada sección se aparta un poco más de la vía, que sigue entera debajo, y se apoya en cascotes. */
    private static void tilt(W w, Vox v, boolean alongX, int x0, int y0, int z0, int low, int side, boolean grow, long seed, double ruin, boolean under) {
        int len = alongX ? v.sx : v.sz, wide = alongX ? v.sz : v.sx;
        for (int k = 0; k < len; k++) {
            int d = (int) Math.round(side * (grow ? k + 1.0 : len - k) / len);
            for (int q = 0; q < wide; q++) {
                int x = x0 + (alongX ? k : q + d), z = z0 + (alongX ? q + d : k);
                if (!w.in(x, z)) continue;
                boolean any = false;
                for (int y = low; y < v.sy; y++) {
                    BlockState s = alongX ? v.get(k, y, q) : v.get(q, y, k);
                    if (soft(w.get(x, y0 + y, z))) w.set(x, y0 + y, z, B.AIR);
                    if (s == null || lost(s, seed, x, y, z, ruin) || under && !free(w.get(x, y0 + y, z))) continue;
                    w.set(x, y0 + y, z, s, alongX ? v.tagAt(k, y, q) : v.tagAt(q, y, k));
                    any |= y <= low + 1 && !s.isAir();
                }
                if (any && w.get(x, y0 + low - 1, z).isAir() && Rand.at(seed ^ 9, x, z) < .7) w.set(x, y0 + low - 1, z, B.mix(MetroTunnel.RUBBLE).at(seed, x, 0, z));
            }
        }
    }

    private static boolean free(BlockState s) { return s.isAir() || s.is(net.minecraft.world.level.block.Blocks.COBWEB) || s.canBeReplaced() && s.getFluidState().isEmpty(); }

    /** Lo que cría un túnel y no puede atravesar un tren ni colarse entre dos vagones: plantas, telarañas y luces. Los escombros sí. */
    private static boolean soft(BlockState s) {
        if (s.isAir() || !s.getFluidState().isEmpty() || RailCross.rail(s)) return false;
        return s.is(net.minecraft.world.level.block.Blocks.COBWEB) || s.canBeReplaced() || s.getBlock() instanceof net.minecraft.world.level.block.LanternBlock || s.is(net.minecraft.tags.BlockTags.LEAVES)
                || net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().matches(".*(vines?(_plant)?|roots|_lamp|moss_carpet|fern|mushroom)");
    }

    /** Lo que ya no está: cristales y puertas antes que la chapa. Los bogies y los mandos aguantan. */
    static boolean lost(BlockState s, long seed, int x, int y, int z, double ruin) {
        if (Models.bogey(s) || s.is(com.simibubi.create.AllBlocks.TRAIN_CONTROLS.get())) return false;
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        boolean door = s.getBlock() instanceof DoorBlock || id.contains("door"), soft = door || id.contains("glass") || id.contains("window");
        return Rand.at(seed, x, door ? 0 : y, z) < (soft ? .3 : .07) * ruin;
    }

    /** Algún barril, telarañas y, a veces, un spawner, sobre el suelo del vagón. */
    static void inside(W w, Vox v, int x0, int y0, int z0, long seed, String loot) {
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
