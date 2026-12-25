package com.fallencities.gen;

import com.fallencities.Vehicles;
import com.fallencities.build.Park;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import java.util.List;

/** {@link com.fallencities.Struct#THEME_PARK}: lleva al mundo el plano de {@link Park}. */
final class ThemeParkGen {
    private static Pieces pieces(Landmarks.Spot s) {
        return Pieces.of(s, q -> {
            for (Park.Item i : Park.plan(s.seed, s.theme)) q.add(i.u(), i.v(), i.w(), i.d(), i.y(), i.turn(), i.make());
            for (int[] b : Park.BAYS) Bays.add(q.bays, s, Vehicles.STREET, b[0], b[1], b[2], b[3], 10);
        });
    }

    static List<Bays.Bay> bays(Landmarks.Spot s) { return pieces(s).bays; }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int[] a = s.local(x, z); if (a[0] < 0 || a[1] < 0 || a[0] >= s.W || a[1] >= s.D) continue;
            int fx = x, fz = z;
            Park.column((h, b) -> w.set(fx, s.g + h, fz, b), s.seed, s.theme, a[0], a[1], x, z, d -> s.local(fx + d.getStepX(), fz + d.getStepZ()));
        }
        pieces(s).draw(w);
    }

    private ThemeParkGen() {}
}
