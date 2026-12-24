package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Rand;

/** Los edificios de parcela de Prípiat ({@code pri_*}). Nadie los bombardeó: se dejan enteros, desconchados y comidos por la maleza. */
final class PripyatBuild {
    private PripyatBuild() {}

    static Vox make(String type, int w, int d, int height, long seed, double decay, Theme th) {
        Rand r = new Rand(seed);
        Vox v = switch (type) {
            case "pri_16" -> PripyatHomes.tower(r, w, d, Math.max(3, height));
            default -> PripyatHomes.slab(r, w, d, Math.max(2, height));
        };
        Mobs.fill(v, r, Mobs.Kind.WALKERS);
        finish(v, r, decay, th);
        return v;
    }

    /** Sin derrumbes ni impactos: pintura desconchada, musgo y hiedra. */
    static void finish(Vox v, Rand r, double decay, Theme th) {
        Finish.last(v, r, decay, th, false, .55 + decay * .5, (.55 + decay * .5) * FCConfig.GREEN.get());
    }
}
