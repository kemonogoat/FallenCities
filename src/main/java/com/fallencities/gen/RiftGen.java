package com.fallencities.gen;

import com.fallencities.plan.City;
import com.fallencities.plan.Fate;
import com.fallencities.plan.WorldPlan;

/** Grietas gigantes de {@link com.fallencities.plan.Fate#RIFT}. */
final class RiftGen {
    /** city puede ser null. */
    static void run(W w, WorldPlan p, City city) {
        if (!Fate.of(p, city).rift()) return;
    }

    private RiftGen() {}
}
