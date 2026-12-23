package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.Homestead;
import com.fallencities.plan.Farms;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;

/** Casa de campo aislada: cada pieza a su altura, unidas por taludes suaves, con cerca y camino siguiendo el terreno. */
final class FarmGen {
    private static final int APRON = 6;

    static void run(W w, Farms.Farm f, int sea) {
        Homestead.Kind k = f.kind;
        boolean swap = f.front.getAxis() == Direction.Axis.X;
        int rx = (swap ? k.d : k.w) / 2 + 34, rz = (swap ? k.w : k.d) / 2 + 34;
        if (w.x0 > f.x + rx || w.x0 + 15 < f.x - rx || w.z0 > f.z + rz || w.z0 + 15 < f.z - rz) return;
        Outskirts.Land p = new Outskirts.Land(w);
        int in = 0;
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int[] q = f.in(x, z);
            int u = q[0], v = q[1];
            boolean yard = u >= k.fu0 && u <= k.fu1 && v >= k.fv0 && v <= k.fv1;
            Farms.Part at = null;
            int top = p.top(x, z), lo = -999, hi = 999;
            double near = 99;
            for (Farms.Part a : f.parts) {
                double d = Math.hypot(Math.max(0, Math.max(a.x0 - x, x - a.x1)), Math.max(0, Math.max(a.z0 - z, z - a.z1)));
                if (d == 0) { at = a; break; }
                if (d > APRON || d >= near) continue;
                near = d;
                int s = (int) (d * .7 + Rand.at(f.seed, x, z) * .7);
                lo = a.y - s; hi = a.y + s;
            }
            if (yard || at != null) in++;
            if (at != null) { MastGen.level(w, p, x, z, at.y, true, sea); continue; }
            if (near < 99) MastGen.level(w, p, x, z, Math.max(lo, Math.min(hi, top)), near < 2, sea);
            int y = p.top(x, z);
            if (y < sea - 1) continue;
            double path = k.path(u + (Noise.n2(f.seed, x * .13, z * .13) - .5) * 3, v), fine = Rand.at(f.seed ^ 5, x, z);
            BlockState skin = w.get(x, y, z);
            boolean soft = skin.is(BlockTags.DIRT) || skin.is(BlockTags.SAND) || skin.is(BlockTags.TERRACOTTA) || skin.is(BlockTags.BASE_STONE_OVERWORLD);
            // el camino se va perdiendo hacia fuera
            if (soft && path < 1.9 + fine * .7 && (v > -6 || fine < 1 + (v + 6) / 26.0)) { p.clear(x, z, y + 1); w.set(x, y, z, fine < .72 ? "dirt_path" : fine < .9 ? "coarse_dirt" : "gravel"); continue; }
            boolean line = yard && (u == k.fu0 || u == k.fu1 || v == k.fv0 || v == k.fv1);
            if (line && !(v == k.fv0 && Math.abs(u - k.gate) <= 1)) fence(w, f, x, y, z, u, v, fine);
            else if (yard && skin.is(BlockTags.DIRT) && w.get(x, y + 1, z).isAir()) {
                double n = Noise.fbm(f.seed ^ 9, x * .12, z * .12) * f.theme.green;
                if (fine < n * .55) w.set(x, y + 1, z, fine < n * .4 ? "short_grass" : fine < n * .46 ? "fern" : new String[]{"poppy", "cornflower", "oxeye_daisy", "dandelion"}[(int) (n * 60) & 3]);
            }
        }
        if (in > 0) CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER | (in > 90 ? CityGen.NATURE : 0));
        for (Farms.Part a : f.parts) if (a.x0 <= w.x0 + 15 && a.x1 >= w.x0 && a.z0 <= w.z0 + 15 && a.z1 >= w.z0) { var v = a.vox(); w.blit(v, a.x0, a.y - v.g, a.z0, false); }
    }

    private static void fence(W w, Farms.Farm f, int x, int y, int z, int u, int v, double fine) {
        String wood = Homestead.wood(f.theme);
        if (f.kind == Homestead.Kind.FORT) { // empalizada
            if (fine < .04) return;
            int h = 3 + (u + v & 1);
            for (int k = 1; k <= h; k++) w.set(x, y + k, z, fine < .1 && k > 1 ? B.AIR : B.s(k == h && (u + v & 1) == 1 ? wood + "_fence" : wood + "_log"));
            return;
        }
        if (fine < (f.kind == Homestead.Kind.BURNT ? .35 : .07)) return;
        w.set(x, y + 1, z, (u + v) % 7 == 0 ? wood + "_log" : wood + "_fence");
    }
}
