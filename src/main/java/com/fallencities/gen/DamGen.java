package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.Dam;
import com.fallencities.build.Vox;
import com.fallencities.plan.Dams;
import com.fallencities.plan.Grid;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.world.level.block.state.BlockState;

/** Represas y red eléctrica: excava y seca el foso, lo cierra al río, asienta el muro en el terreno y dibuja las líneas. */
public final class DamGen {
    /** Tiempo por chunk; lo leen las pruebas. */
    public static final java.util.concurrent.atomic.LongAdder NANOS = new java.util.concurrent.atomic.LongAdder(), CHUNKS = new java.util.concurrent.atomic.LongAdder();
    private static final B.Mix WALL = B.mix("light_gray_concrete*5,smooth_stone*3,andesite*2,mossy_cobblestone*2"), BED = B.mix("gravel*6,coarse_dirt*3,mud*2,clay,stone*2,packed_mud*2"), ROCK = B.mix("stone*6,andesite*2,cobblestone,gravel");

    static void run(W w, WorldPlan p) {
        int x = w.x0 + 8, z = w.z0 + 8;
        long t = System.nanoTime();
        Dams.Site d = p.dams.here(x, z);
        if (d != null) { dam(w, d); NANOS.add(System.nanoTime() - t); CHUNKS.increment(); }
        for (Grid.Line l : p.grid.near(x, z)) {
            Grid.Built b = l.built();
            Grid.Station s = b.station();
            if (s != null && s.x0 - 12 <= w.x0 + 15 && s.x1 + 12 >= w.x0 && s.z0 - 12 <= w.z0 + 15 && s.z1 + 12 >= w.z0) MastGen.yard(w, s.vox(), s.x0, s.z0, s.x1, s.z1, s.g, p.t.sea, l.out.seed());
            if (b.power() != null) PowerGen.run(w, b.power());
        }
    }

    private static void dam(W w, Dams.Site d) {
        Dam.Shape s = d.s;
        Outskirts.Land p = new Outskirts.Land(w);
        int A = s.apron(), pit = s.pit(), weir = s.weir(), F = s.floor(), sea = s.sea(), own = 0;
        boolean dry = s.kind() != Dams.Kind.BROKEN;
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int u = d.u(x, z), v = d.v(x, z), top = p.top(x, z), side = Math.max(0, Math.abs(u) - A);
            if (u < -s.left() - 4 || u > s.right() + 4 || v < -Dam.ZC || v > weir + 14) continue;
            int c = s.curve(u);
            if (Math.abs(v - c) <= 3 && u >= -s.la() && u <= s.ra()) { p.clear(x, z, s.crown() + 1); own++; continue; }
            if (v <= c) continue;
            double slope = F + side * 1.05 + (side > 2 ? Noise.n2(d.seed, x * .15, z * .15) * 2 : 0);
            if (!dry) { // solo se rebaja la orilla para que la central no quede enterrada
                int g = (int) Math.max(s.power(), s.power() + (side - 2) * 1.05 + Math.max(0, v - weir + 2) * 1.4);
                if (v <= weir + 10 && top > g) { cut(w, p, x, z, g, sea, d.seed); own++; }
                continue;
            }
            if (v < weir && Math.abs(u) <= pit) {
                int g = (int) slope;
                own++;
                if (side == 0) { // el firme lo pone el volumen
                    p.clear(x, z, F + 1);
                    for (int y = top + 1; y < F; y++) w.set(x, y, z, "stone");
                } else if (top > g) cut(w, p, x, z, g, sea, d.seed);
                else if (top < sea) { p.clear(x, z, top + 1); w.set(x, top, z, BED.at(d.seed, x, top, z)); }
            } else if (v < weir + 4 && Math.abs(u) <= pit + 2) {
                // dique de pie y cierres laterales: macizos por debajo del nivel del río, estén como estén las orillas
                own++;
                boolean w0 = v >= weir;
                if (top > sea + 1 && slope > sea + 1) { if (top > slope) cut(w, p, x, z, (int) slope, sea, d.seed); continue; }
                if (top > sea + 1) p.clear(x, z, sea + 2);
                for (int y = sea + 1; y > Math.min(top, w0 ? F - 2 : top); y--) w.set(x, y, z, WALL.at(d.seed, x, y, z));
                if (w0 && (v == weir || v == weir + 3) && Rand.at(d.seed ^ 5, u >> 1, v) < .75) w.set(x, sea + 2, z, "stone_brick_wall");
            } else {
                double g = Math.max(sea + 3, slope + Math.max(0, v - weir - 3) * 1.4);
                if (slope + Math.max(0, v - weir - 3) * 1.4 >= sea + 3 && top > g) { cut(w, p, x, z, (int) g, sea, d.seed); own++; }
            }
        }
        // cimientos: ninguna columna de la obra queda colgada sobre un hueco del fondo
        Vox vox = d.vox();
        for (int z = Math.max(w.z0, d.z0); z <= Math.min(w.z0 + 15, d.z1); z++) for (int x = Math.max(w.x0, d.x0); x <= Math.min(w.x0 + 15, d.x1); x++) {
            if (!vox.solid(x - d.x0, 0, z - d.z0)) continue;
            own++;
            for (int y = s.base() - 1, k = 0; k < 28 && !W.ground(w.get(x, y, z)); y--, k++) w.set(x, y, z, "stone");
        }
        w.blit(vox, d.x0, s.base(), d.z0, false);
        if (own > 0) CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER | (own > 90 ? CityGen.NATURE : 0));
    }

    /** Deja la columna en y: tierra y hierba por encima del agua, fondo de río por debajo. */
    private static void cut(W w, Outskirts.Land p, int x, int z, int y, int sea, long seed) {
        BlockState skin = w.get(x, p.top(x, z), z);
        p.clear(x, z, y + 1);
        double n = Noise.fbm(seed ^ 8, x * .13, z * .13);
        w.set(x, y, z, y < sea ? n > .6 ? ROCK.at(seed, x, y, z) : BED.at(seed, x, y, z) : n > .62 || skin.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD) ? ROCK.at(seed, x, y, z) : skin);
        BlockState b = w.get(x, y - 1, z);
        if (!W.ground(b)) w.set(x, y - 1, z, "stone");
        p.top[(z & 15) << 4 | x & 15] = y;
    }
}
