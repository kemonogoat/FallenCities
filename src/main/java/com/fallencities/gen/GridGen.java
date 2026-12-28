package com.fallencities.gen;

import com.fallencities.plan.Grid;
import com.fallencities.plan.PowerLine;
import com.fallencities.plan.WorldPlan;
import java.util.ArrayList;
import java.util.List;

/** Red de alta tensión: las líneas entre ciudades y las de las centrales, con las subestaciones de sus puntas. */
public final class GridGen {
    /** Tiempo por chunk; lo leen las pruebas. */
    public static final java.util.concurrent.atomic.LongAdder NANOS = new java.util.concurrent.atomic.LongAdder(), CHUNKS = new java.util.concurrent.atomic.LongAdder();

    static void run(W w, WorldPlan p) {
        List<Grid.Line> near = p.grid.near(w.x0 + 8, w.z0 + 8);
        if (near.isEmpty()) return;
        List<PowerLine> power = new ArrayList<>(2);
        long t = System.nanoTime();
        for (Grid.Line l : near) {
            Grid.Built b = l.built();
            yard(w, p, b.station(), l.out.seed());
            yard(w, p, b.start(), l.out.seed() ^ 1);
            if (b.power() != null) power.add(b.power());
        }
        if (!power.isEmpty()) PowerGen.run(w, power);
        NANOS.add(System.nanoTime() - t); CHUNKS.increment();
    }

    private static void yard(W w, WorldPlan p, Grid.Station s, long seed) {
        if (s != null && s.x0 - 12 <= w.x0 + 15 && s.x1 + 12 >= w.x0 && s.z0 - 12 <= w.z0 + 15 && s.z1 + 12 >= w.z0) MastGen.yard(w, s.vox(), s.x0, s.z0, s.x1, s.z1, s.g, p.t.sea, seed);
    }

    /** Pórticos de las estructuras con línea propia; después de allanar su recinto. */
    static void portals(W w, WorldPlan p) {
        for (Grid.Line l : p.grid.near(w.x0 + 8, w.z0 + 8)) if (l.out.spot() != null && l.built().power() != null) PowerGen.portal(w, l.built().power(), l.out);
    }
}
