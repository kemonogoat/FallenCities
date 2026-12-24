package com.fallencities.gen;

import com.fallencities.Vehicles;
import com.fallencities.build.B;
import com.fallencities.plan.City;
import com.fallencities.plan.Prop;
import com.fallencities.plan.Road;
import com.fallencities.plan.WorldPlan;
import java.util.List;

/** Hueco libre para los vehículos utilizables: el de las calles se vacía al final. */
final class Bays {
    /** Vacía el hueco de los de calles y carreteras, cuando ya está dibujado todo lo demás. */
    static void clear(W w, City city, WorldPlan plan) {
        if (city != null) clear(w, city.propsAt(w.x0 >> 4, w.z0 >> 4));
        for (Road r : plan.roadsNear(w.x0 + 8, w.z0 + 8, 32)) if (r.near(w.x0 >> 4, w.z0 >> 4, 0)) clear(w, r.props);
    }

    private static void clear(W w, List<Prop> l) {
        for (Prop p : l) if (p.type().startsWith(Vehicles.PREFIX) && p.touches(w.x0, w.z0)) {
            Vehicles.Spec s = Vehicles.all().get(p.type().substring(Vehicles.PREFIX.length()));
            if (s != null) empty(w, p.x(), p.y() + 1, p.z(), s.w(), s.h() + s.lift() - 1, s.d());
        }
    }

    private static void empty(W w, int x, int y, int z, int sx, int sy, int sz) {
        for (int a = Math.max(x, w.x0); a < Math.min(x + sx, w.x0 + 16); a++) for (int c = Math.max(z, w.z0); c < Math.min(z + sz, w.z0 + 16); c++)
            for (int b = y; b < y + sy; b++) if (!w.get(a, b, c).isAir()) w.set(a, b, c, B.AIR);
    }
}
