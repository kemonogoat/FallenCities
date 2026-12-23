package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.Models;
import com.fallencities.build.B;
import com.fallencities.build.Vox;
import com.fallencities.plan.Convoy;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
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
        int i = 0;
        for (Convoy.Piece q : c.cars) piece(w, c, q, i++ == c.cars.size() / 2);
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
        Models.Car car = q.car();
        Vox v = car.vox(c.alongX);
        int low = car.low();
        if (q.pose() == Convoy.Pose.TIPPED) { v = Models.tip(car, c.alongX, q.side() > 0); low = 0; }
        int wide = c.alongX ? v.sz : v.sx, x0 = c.alongX ? c.x + q.u() : c.x + q.side() - wide / 2, z0 = c.alongX ? c.z + q.side() - wide / 2 : c.z + q.u();
        // sobre la vía, encima del bloque de vía; fuera de ella, hundido en el balasto
        int y0 = c.g + (q.pose() == Convoy.Pose.RAIL ? 2 - low : q.pose() == Convoy.Pose.OFF ? 1 - low : 1);
        if (x0 > w.x0 + 15 || z0 > w.z0 + 15 || x0 + v.sx <= w.x0 || z0 + v.sz <= w.z0) return;
        double ruin = q.pose() == Convoy.Pose.TIPPED ? 1.9 : 1.2;
        int ax = Math.max(w.x0, x0), bx = Math.min(w.x0 + 16, x0 + v.sx), az = Math.max(w.z0, z0), bz = Math.min(w.z0 + 16, z0 + v.sz);
        for (int x = ax; x < bx; x++) for (int z = az; z < bz; z++) for (int y = 0; y < v.sy; y++) {
            BlockState s = v.get(x - x0, y, z - z0);
            if (s == null || s.isAir() || TrainGen.lost(s, q.seed(), x, y, z, ruin)) continue;
            Rust.put(w, x, y0 + y, z, s, v.tagAt(x - x0, y, z - z0), q.seed());
        }
        if (q.pose() != Convoy.Pose.TIPPED) TrainGen.inside(w, v, x0, y0 + low, z0, q.seed(), "metro");
        if (loot) barrel(w, v, x0, y0, z0, q.seed());
        // el follaje de cada vagón mira solo lo suyo, para no depender de los chunks vecinos
        for (int x = ax; x < bx; x++) for (int z = az; z < bz; z++) roof(w, v, x0, y0, z0, x, z, q.seed());
        for (int x = Math.max(w.x0, x0 - 1); x < Math.min(w.x0 + 16, x0 + v.sx + 1); x++) for (int z = Math.max(w.z0, z0 - 1); z < Math.min(w.z0 + 16, z0 + v.sz + 1); z++) vines(w, v, x0, y0, z0, x, z, q.seed());
    }

    /** Un barril seguro por tren, en el suelo del vagón del medio. */
    private static void barrel(W w, Vox v, int x0, int y0, int z0, long seed) {
        Rand r = new Rand(seed ^ 77);
        for (int k = 0; k < 40; k++) {
            int x = r.i(1, v.sx - 2), z = r.i(1, v.sz - 2);
            for (int y = 1; y < v.sy - 1; y++) if (v.empty(x, y, z) && !v.empty(x, y - 1, z)) { if (w.in(x0 + x, z0 + z)) SewerGen.barrel(w, x0 + x, y0 + y, z0 + z, "metro", seed); return; }
        }
    }

    private static void roof(W w, Vox v, int x0, int y0, int z0, int x, int z, long seed) {
        int y = v.sy - 1;
        while (y > 0 && v.empty(x - x0, y, z - z0)) y--;
        if (y < 2 || !w.get(x, y0 + y + 1, z).isAir() || w.get(x, y0 + y, z).isAir()) return;
        double n = Noise.fbm(seed ^ 5, x * .23, z * .23), k = Rand.at(seed ^ 6, x, z), green = FCConfig.GREEN.get();
        if (n > .66 / Math.max(.2, green) && k < .8) w.set(x, y0 + y + 1, z, k < .3 ? "azalea_leaves[persistent=true]" : k < .4 ? "flowering_azalea_leaves[persistent=true]" : "moss_block");
        else if (n * green > .42 && k < .6) w.set(x, y0 + y + 1, z, "moss_carpet");
    }

    /** Lianas que cuelgan del borde del techo por fuera, más o menos largas por zonas. */
    private static void vines(W w, Vox v, int x0, int y0, int z0, int x, int z, long seed) {
        int a = x - x0, b = z - z0;
        if (v.in(a, 0, b)) return;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int i = a + d.getStepX(), j = b + d.getStepZ();
            if (!v.in(i, 0, j)) continue;
            double n = Noise.n2(seed ^ 8, x * .31, z * .31) * FCConfig.GREEN.get();
            if (n < .42 || Rand.at(seed ^ 9, x, z) < .2) return;
            int top = v.sy - 1;
            while (top > 1 && v.empty(i, top, j)) top--;
            int len = 1 + (int) (n * 5 * Rand.at(seed ^ 10, x, z) + n * 1.5);
            for (int y = top; y > top - len && y >= 0; y--) if (w.get(x, y0 + y, z).isAir()) w.set(x, y0 + y, z, "vine[" + d.getName() + "=true]"); else return;
            return;
        }
    }

    private ConvoyGen() {}
}
