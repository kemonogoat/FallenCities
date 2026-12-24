package com.fallencities.plan;

import com.fallencities.Struct;
import com.fallencities.util.Memo;
import com.fallencities.util.Rand;

/** Prípiat, la ciudad de la central de Chernóbil: una metrópolis muy rara con edificios propios. La central la pone {@link Plants} y la radiación, Fallout. */
public final class Pripyat {
    /** Una de cada tantas metrópolis. */
    private static final int ODDS = 8;
    public static final String NAME = "Prípiat";

    private Pripyat() {}

    /** ¿Le tocó a esa celda? Solo la semilla: no mira si la ciudad existe ni si es metrópolis. */
    public static boolean lucky(long world, int gx, int gz) { return Struct.PRIPYAT.on() && new Rand(Rand.hash(world ^ 0x19860426L, gx, gz)).chance(1. / ODDS); }

    /** La más cercana. Planea la ciudad elegida: fuera del hilo del servidor. */
    public static City nearest(WorldPlan w, int x, int z, int rings) {
        return Bunkers.nearest(x, z, rings, w.spacing, k -> {
            int gx = Memo.a(k), gz = Memo.b(k);
            if (!lucky(w.seed, gx, gz) || !w.mayBeMega(gx, gz)) return Double.NaN;
            Site s = w.siteAt(gx, gz);
            return s == null || !s.pripyat() ? Double.NaN : Math.hypot(x - s.cx(), z - s.cz());
        }, k -> w.cityAt(w.siteAt(Memo.a(k), Memo.b(k))), c -> Math.hypot(x - c.cx, z - c.cz));
    }
}
