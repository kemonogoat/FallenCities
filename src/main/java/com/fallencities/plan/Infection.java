package com.fallencities.plan;

import com.fallencities.util.Memo;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;

/** Parte de las ciudades desconocidas está tomada por el sculk, que crece desde unos focos. Lo dibuja gen/SculkGen. */
public final class Infection {
    /** Cuántas de las desconocidas están infectadas. */
    private static final double SHARE = .45;

    /** Tiempo y chunks de gen/SculkGen; los leen las pruebas de src/dev. */
    public static final java.util.concurrent.atomic.LongAdder NANOS = new java.util.concurrent.atomic.LongAdder(), CHUNKS = new java.util.concurrent.atomic.LongAdder();

    private static boolean lucky(WorldPlan w, int gx, int gz) {
        return Fate.at(w, gx, gz) == Fate.UNKNOWN && new Rand(Rand.hash(w.seed ^ 0x5C01CL, gx, gz)).d() < SHARE;
    }

    public static boolean of(WorldPlan w, City c) { return c != null && c.mega && lucky(w, Math.floorDiv(c.cx, w.spacing), Math.floorDiv(c.cz, w.spacing)); }

    /** Focos de esa ciudad: {x, z, radio}. El primero es el del centro. */
    public static List<int[]> foci(WorldPlan w, City c) {
        Rand r = new Rand(Fate.seed(w, c) ^ 0x5C01FL);
        List<int[]> l = new ArrayList<>();
        l.add(new int[]{c.cx, c.cz, r.i(55, 80)});
        for (int k = 0, n = Math.max(8, c.R * c.R / 9000); k < n; k++) {
            double a = r.d(0, Math.PI * 2), d = Math.sqrt(r.d()) * c.R * .9;
            l.add(new int[]{c.cx + (int) (Math.cos(a) * d), c.cz + (int) (Math.sin(a) * d), r.i(24, 60)});
        }
        return l;
    }

    /** La infectada más cercana. Puede planearla: fuera del hilo del servidor. */
    public static City nearest(WorldPlan w, int x, int z, int rings) {
        return Bunkers.nearest(x, z, rings, w.spacing, k -> {
            int gx = Memo.a(k), gz = Memo.b(k);
            if (!w.mayBeMega(gx, gz) || !lucky(w, gx, gz)) return Double.NaN;
            Site s = w.siteAt(gx, gz);
            return s == null || !s.mega() ? Double.NaN : Math.hypot(x - s.cx(), z - s.cz());
        }, k -> w.cityAt(w.siteAt(Memo.a(k), Memo.b(k))), c -> Math.hypot(x - c.cx, z - c.cz));
    }

    private Infection() {}
}
