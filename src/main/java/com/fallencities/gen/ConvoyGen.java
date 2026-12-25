package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.Models;
import com.fallencities.build.B;
import com.fallencities.build.Vox;
import com.fallencities.plan.Convoy;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** Tren abandonado en el campo: plataforma con taludes, vía medio perdida, vagones oxidados y la maleza que se los come. */
final class ConvoyGen {
    /** Lo que ocupa el talud a cada lado de la plataforma. */
    private static final int SLOPE = 7;

    static void run(W w, Convoy c, int sea) {
        int u0 = c.u(w.x0, w.z0), v0 = c.v(w.x0, w.z0);
        if (u0 > c.to + SLOPE || u0 + 15 < c.from - SLOPE || v0 > 13 + SLOPE || v0 + 15 < -13 - SLOPE) return;
        Outskirts.Land p = new Outskirts.Land(w);
        CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER);
        int g = c.g;
        String track = "create:track[shape=" + (c.alongX ? "xo" : "zo") + "]";
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int u = c.u(x, z), v = c.v(x, z), t = p.top(x, z);
            int end = Math.max(0, Math.max(first(c) - 4 - u, u - last(c) - 4)); // en las puntas la obra se pierde poco a poco
            int d = Math.max(Math.max(0, Math.abs(v) - c.half(u, v < 0 ? -1 : 1)), Math.max(0, Math.max(c.from - u, u - c.to)));
            if (d > SLOPE || end > 0 && Math.abs(t - g) > 5) continue;
            int room = (int) (d * .8 + Rand.at(c.seed, x, z) * .8), y = Math.max(g - room, Math.min(g + room, t));
            MastGen.level(w, p, x, z, y, d == 0, sea);
            if (d > 0) { weeds(w, c, x, y, z, .25); continue; }
            double k = Rand.at(c.seed ^ 1, x, z), n = Noise.fbm(c.seed ^ 2, x * .1, z * .1), wild = n + Math.min(.45, end * .014);
            int a = Math.abs(v);
            if (a <= 2 && k > wild - .25) w.set(x, y, z, B.mix("gravel*3,andesite*2,cobblestone,tuff,coarse_dirt*2").at(c.seed, x, y, z));
            else if (a <= 3 && k < .35) w.set(x, y, z, "coarse_dirt");
            boolean rail = v == 0 && !(c.torn(u) && k < .55) && (end == 0 ? k < .97 : Noise.n2(c.seed ^ 3, u / 5.0, 1) > .15 + end * .016);
            if (rail) w.set(x, y + 1, z, track); else weeds(w, c, x, y, z, a <= 2 ? .25 + wild * .3 : .5);
        }
        Convoy.Piece safe = safe(c);
        for (Convoy.Piece q : c.cars) piece(w, c, q, q == safe);
    }

    /** El vagón del barril seguro: el del medio, o el más cercano a él con un rincón donde quepa. */
    private static Convoy.Piece safe(Convoy c) {
        int n = c.cars.size(), m = n / 2;
        for (int d = 0; d <= n; d++) for (int s = -1; s <= 1; s += 2) {
            if (m + s * d < 0 || m + s * d >= n) continue;
            Convoy.Piece q = c.cars.get(m + s * d);
            boolean tip = q.pose() == Convoy.Pose.TIPPED;
            Vox v = view(c, q);
            if (!TrainGen.nooks(v, !tip, new Rand(1), hole(c, q, v)).isEmpty()) return q;
        }
        return null;
    }

    private static Vox view(Convoy c, Convoy.Piece q) { return q.pose() == Convoy.Pose.TIPPED ? Models.tip(q.car(), c.alongX, q.side() > 0) : q.car().vox(c.alongX); }

    private static double ruin(Convoy.Piece q) { return q.pose() == Convoy.Pose.TIPPED ? 1.9 : 1.2; }

    private static int[] corner(Convoy c, Convoy.Piece q, Vox v) {
        int wide = c.alongX ? v.sz : v.sx;
        return new int[]{c.alongX ? c.x + q.u() : c.x + q.side() - wide / 2, c.alongX ? c.z + q.side() - wide / 2 : c.z + q.u()};
    }

    /** Lo que el óxido se ha llevado de ese vagón. */
    private static TrainGen.Hole hole(Convoy c, Convoy.Piece q, Vox v) {
        int[] o = corner(c, q, v);
        return (x, y, z) -> v.empty(x, y, z) || TrainGen.lost(v.get(x, y, z), q.seed(), o[0] + x, y, o[1] + z, ruin(q));
    }

    private static int first(Convoy c) { return c.cars.get(0).u(); }

    private static int last(Convoy c) { Convoy.Piece q = c.cars.get(c.cars.size() - 1); return q.u() + q.car().len(); }

    private static void weeds(W w, Convoy c, int x, int y, int z, double p) {
        double k = Rand.at(c.seed ^ 4, x, z) / Math.max(.05, p * FCConfig.GREEN.get());
        if (k > 1 || !w.get(x, y + 1, z).isAir()) return;
        BlockState s = w.get(x, y, z);
        if (!s.is(net.minecraft.tags.BlockTags.DIRT)) { if (k > .5) return; w.set(x, y, z, "coarse_dirt"); }
        if (k < .16) { w.set(x, y + 1, z, "tall_grass[half=lower]"); w.set(x, y + 2, z, "tall_grass[half=upper]"); }
        else w.set(x, y + 1, z, k < .22 ? "azalea" : k < .4 ? "fern" : k < .46 ? "dead_bush" : k < .5 ? "sweet_berry_bush[age=1]" : "short_grass");
    }

    /** Un vagón con su postura. Los volcados se apoyan en el suelo sobre un costado, sin bogies. */
    private static void piece(W w, Convoy c, Convoy.Piece q, boolean loot) {
        boolean tip = q.pose() == Convoy.Pose.TIPPED;
        Vox v = view(c, q);
        int low = tip ? 0 : q.car().low(), x0 = corner(c, q, v)[0], z0 = corner(c, q, v)[1];
        // sobre la vía, encima del bloque de vía; fuera de ella, hundido en el balasto
        int y0 = c.g + (q.pose() == Convoy.Pose.RAIL ? 2 - low : q.pose() == Convoy.Pose.OFF ? 1 - low : 1);
        if (x0 > w.x0 + 15 || z0 > w.z0 + 15 || x0 + v.sx <= w.x0 || z0 + v.sz <= w.z0) return;
        double ruin = ruin(q);
        int ax = Math.max(w.x0, x0), bx = Math.min(w.x0 + 16, x0 + v.sx), az = Math.max(w.z0, z0), bz = Math.min(w.z0 + 16, z0 + v.sz);
        for (int x = ax; x < bx; x++) for (int z = az; z < bz; z++) for (int y = 0; y < v.sy; y++) {
            BlockState s = v.get(x - x0, y, z - z0);
            if (s == null || s.isAir() || TrainGen.lost(s, q.seed(), x, y, z, ruin)) continue;
            Rust.put(w, x, y0 + y, z, s, v.tagAt(x - x0, y, z - z0), q.seed());
        }
        if (!tip) TrainGen.inside(w, v, x0, y0, z0, low, q.seed(), ruin, "metro", loot);
        else if (loot) for (int[] k : TrainGen.nooks(v, false, new Rand(q.seed() ^ 77), hole(c, q, v))) { if (w.in(x0 + k[0], z0 + k[2])) SewerGen.barrel(w, x0 + k[0], y0 + k[1], z0 + k[2], "metro", q.seed()); break; }
        // el musgo de cada vagón mira solo lo suyo, para no depender de los chunks vecinos
        for (int x = ax; x < bx; x++) for (int z = az; z < bz; z++) roof(w, v, x0, y0, z0, x, z, q.seed());
    }

    /** Musgo sobre el techo. Nada que cuelgue: las lianas quedaban en el aire junto a las paredes que faltan. */
    private static void roof(W w, Vox v, int x0, int y0, int z0, int x, int z, long seed) {
        int y = v.sy - 1;
        while (y > 0 && v.empty(x - x0, y, z - z0)) y--;
        if (y < 2 || !w.get(x, y0 + y + 1, z).isAir() || !w.get(x, y0 + y, z).isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP)) return; // sobre paneles finos flotaría
        double n = Noise.fbm(seed ^ 5, x * .23, z * .23), k = Rand.at(seed ^ 6, x, z), green = FCConfig.GREEN.get();
        if (n > .66 / Math.max(.2, green) && k < .8) w.set(x, y0 + y + 1, z, "moss_block");
        else if (n * green > .42 && k < .6) w.set(x, y0 + y + 1, z, "moss_carpet");
    }

    private ConvoyGen() {}
}
