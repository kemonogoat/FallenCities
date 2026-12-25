package com.fallencities.plan;

import com.fallencities.Struct;
import com.fallencities.util.Memo;
import com.fallencities.util.Rand;

/** Lo que le pasó a cada metrópolis. Le toca una sola cosa, y depende solo de la semilla: así nada se pisa y se puede preguntar en cada chunk. */
public enum Fate {
    NONE, PRIPYAT, CRATER, RIFT_VOID, RIFT_LAVA, UNKNOWN;

    /** De las metrópolis que no son Prípiat ni tienen cráter, cuántas están partidas y cuántas son la desconocida. */
    private static final double RIFTS = .2, STRANGE = .1;

    public boolean rift() { return this == RIFT_VOID || this == RIFT_LAVA; }

    public boolean unknown() { return this == UNKNOWN; }

    private static long roll(long world, int gx, int gz) { return Rand.hash(world ^ 0xFA7EL, gx, gz); }

    /** Lo de esa celda. No mira ni si hay ciudad ni si es una metrópolis. */
    public static Fate at(WorldPlan w, int gx, int gz) {
        if (Pripyat.lucky(w.seed, gx, gz)) return PRIPYAT;
        if (Crater.lucky(w, gx, gz)) return CRATER;
        double d = new Rand(roll(w.seed, gx, gz)).d();
        if (d < RIFTS) return !Struct.RIFT.on() ? NONE : d < RIFTS / 2 ? RIFT_VOID : RIFT_LAVA;
        return d < RIFTS + STRANGE && Struct.UNKNOWN_CITY.on() ? UNKNOWN : NONE;
    }

    /** Lo de esa ciudad; NONE si es null o un pueblo. */
    public static Fate of(WorldPlan w, City c) { return c == null || !c.mega ? NONE : at(w, Math.floorDiv(c.cx, w.spacing), Math.floorDiv(c.cz, w.spacing)); }

    /** Semilla propia de lo que le pasó a esa ciudad. */
    public static long seed(WorldPlan w, City c) { return Rand.mix(roll(w.seed, Math.floorDiv(c.cx, w.spacing), Math.floorDiv(c.cz, w.spacing))); }

    /** La metrópolis más cercana a la que le pasó algo así. Puede planearla: fuera del hilo del servidor. */
    public static City nearest(WorldPlan w, java.util.function.Predicate<Fate> want, int x, int z, int rings) {
        return Bunkers.nearest(x, z, rings, w.spacing, k -> {
            int gx = Memo.a(k), gz = Memo.b(k);
            if (!w.mayBeMega(gx, gz) || !want.test(at(w, gx, gz))) return Double.NaN;
            Site s = w.siteAt(gx, gz);
            return s == null || !s.mega() ? Double.NaN : Math.hypot(x - s.cx(), z - s.cz());
        }, k -> w.cityAt(w.siteAt(Memo.a(k), Memo.b(k))), c -> Math.hypot(x - c.cx, z - c.cz));
    }
}
