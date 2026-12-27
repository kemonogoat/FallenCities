package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.Dam;
import com.fallencities.build.Vox;
import com.fallencities.plan.Dams;
import com.fallencities.plan.Grid;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import net.minecraft.world.level.block.state.BlockState;

/** Represas y red eléctrica: allana la explanada de la central, asienta el muro en el terreno y dibuja las líneas. */
public final class DamGen {
    /** Tiempo por chunk; lo leen las pruebas. */
    public static final java.util.concurrent.atomic.LongAdder NANOS = new java.util.concurrent.atomic.LongAdder(), CHUNKS = new java.util.concurrent.atomic.LongAdder();
    private static final B.Mix BED = B.mix("gravel*6,coarse_dirt*3,mud*2,clay,stone*2,packed_mud*2"), ROCK = B.mix("stone*6,andesite*2,cobblestone,gravel");

    static void run(W w, WorldPlan p) {
        int x = w.x0 + 8, z = w.z0 + 8;
        long t = System.nanoTime();
        Dams.Site d = p.dams.here(x, z);
        if (d != null) { dam(w, d, p.access.roads(d)); NANOS.add(System.nanoTime() - t); CHUNKS.increment(); }
        java.util.List<com.fallencities.plan.PowerLine> power = new java.util.ArrayList<>(2);
        for (Grid.Line l : p.grid.near(x, z)) {
            Grid.Built b = l.built();
            yard(w, p, b.station(), l.out.seed());
            yard(w, p, b.start(), l.out.seed() ^ 1);
            if (b.power() != null) power.add(b.power());
        }
        if (!power.isEmpty()) PowerGen.run(w, power);
    }

    private static void yard(W w, WorldPlan p, Grid.Station s, long seed) {
        if (s != null && s.x0 - 12 <= w.x0 + 15 && s.x1 + 12 >= w.x0 && s.z0 - 12 <= w.z0 + 15 && s.z1 + 12 >= w.z0) MastGen.yard(w, s.vox(), s.x0, s.z0, s.x1, s.z1, s.g, p.t.sea, seed);
    }

    /** Pórticos de las estructuras con línea propia. */
    static void portals(W w, WorldPlan p) {
        for (Grid.Line l : p.grid.near(w.x0 + 8, w.z0 + 8)) if (l.out.spot() != null && l.built().power() != null) PowerGen.portal(w, l.built().power(), l.out);
    }

    private static void dam(W w, Dams.Site d, java.util.List<com.fallencities.plan.Road> ways) {
        Dam.Shape s = d.s;
        Outskirts.Land p = new Outskirts.Land(w);
        int P = s.power(), L = s.outer(), E = s.edge(), end = s.end(), sea = s.sea(), own = 0;
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int u = d.u(x, z), v = d.v(x, z), top = p.top(x, z);
            if (u < -s.left() - 12 || u > s.right() + 4 || v < -Dam.ZC || v > end + 20) continue;
            int c = s.curve(u);
            if (Math.abs(v - c) <= 3 && u >= -s.la() && u <= s.ra()) { p.clear(x, z, s.crown() + 1); own++; continue; }
            int px = x, pz = z;
            if (v <= c || ways.stream().anyMatch(o -> o.covers(px, pz))) continue; // sus caminos ya tienen la cota buena
            int du = Math.max(0, Math.max(L - u, u - E)), dv = Math.max(0, v - end);
            if (du == 0 && dv == 0 && v > s.face(u, P)) { p.clear(x, z, P + 1); own++; continue; } // el firme lo pone el volumen
            // taludes: tendidos junto a la explanada y cada vez más empinados, para acabar pronto en el monte
            double e = Math.hypot(du, dv), g = P + Math.max(0, du - 2) * 1.05 + Math.max(0, dv - 2) * .7 + e * e * .03 + (e > 3 ? Noise.n2(d.seed, x * .15, z * .15) * 2 : 0);
            int st = s.step(u);
            if (st != 999) g = Math.min(g, Math.max(P, st) + Math.max(0, v - s.face(u, st) - 6) * 1.2);
            if (top > (int) g) { cut(w, p, x, z, (int) g, sea, d.seed); own++; }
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
