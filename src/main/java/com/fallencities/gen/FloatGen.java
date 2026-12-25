package com.fallencities.gen;

import com.fallencities.plan.City;
import com.fallencities.plan.Fate;
import com.fallencities.plan.WorldPlan;

/** Edificios flotantes de {@link com.fallencities.plan.Fate#UNKNOWN}. */
final class FloatGen {
    /** city puede ser null. */
    static void run(W w, WorldPlan p, City city) {
        if (!Fate.of(p, city).unknown()) return;
    }

    private FloatGen() {}
}
