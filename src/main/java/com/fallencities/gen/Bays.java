package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.Vehicles;
import com.fallencities.build.B;
import com.fallencities.plan.City;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.Prop;
import com.fallencities.plan.Road;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * Hueco libre para los vehículos utilizables. El de las calles se vacía al final; la base militar, el aeropuerto y el puerto tienen
 * además plazas marcadas, cada una con la proporción de la configuración. En una plaza sin vehículo queda lo que ya había.
 */
public final class Bays {
    /** Plaza en el mundo, y el vehículo que le ha tocado o null. */
    public record Bay(int x, int z, int w, int d, int h, String kind, Prop car) {}

    /** Añade la plaza del rectángulo [u0, u1] x [v0, v1] del plano, con h bloques libres de alto. Su azar es propio: no mueve nada más del recinto. */
    static void add(List<Bay> l, Landmarks.Spot s, String kind, int u0, int v0, int u1, int v1, int h) {
        int[] a = s.world(u0, v0), b = s.world(u1, v1);
        int x = Math.min(a[0], b[0]), z = Math.min(a[1], b[1]), w = Math.abs(a[0] - b[0]) + 1, d = Math.abs(a[1] - b[1]) + 1;
        Rand r = new Rand(Rand.hash(s.seed ^ 0xBA1L, u0, v0));
        Vehicles.Spec c = r.chance(FCConfig.VEHICLE_RATE.get()) ? Vehicles.fit(r, kind, w, d, h) : null;
        l.add(new Bay(x, z, w, d, h, kind, c == null ? null : new Prop(c.type(), x + (w - c.w()) / 2, z + (d - c.d()) / 2, c.w(), c.d(), Direction.NORTH, s.g, r.next())));
    }

    /** Las plazas de una estructura, para dibujarlas y para las pruebas. */
    public static List<Bay> of(Landmarks.Spot s) {
        return switch (s.type) { case MILITARY -> MilitaryGen.bays(s); case AIRPORT -> AirportGen.bays(s); case HARBOR -> HarborGen.bays(s); case LAUNCH -> LaunchGen.bays(s); default -> List.of(); };
    }

    /** Dónde está el barco de un puerto, para las pruebas: "muelle", "fondeado" o null. */
    public static String berth(Landmarks.Spot s) { Berth b = s.type == com.fallencities.Struct.HARBOR ? Berth.of(s) : null; return b == null ? null : b.quay() ? "muelle" : "fondeado"; }

    /** En las ocupadas retira lo que hubiera, iguala el suelo y deja el marcador. */
    static void draw(W w, Landmarks.Spot s, List<Bay> l) {
        for (Bay b : l) {
            if (b.car == null || b.x > w.x0 + 15 || b.x + b.w <= w.x0 || b.z > w.z0 + 15 || b.z + b.d <= w.z0) continue;
            empty(w, b.x, s.g + 1, b.z, b.w, b.h, b.d);
            for (int x = Math.max(b.x, w.x0); x < Math.min(b.x + b.w, w.x0 + 16); x++) for (int z = Math.max(b.z, w.z0); z < Math.min(b.z + b.d, w.z0 + 16); z++)
                for (int y = s.g - 3; y <= s.g; y++) if (!W.ground(w.get(x, y, z))) w.set(x, y, z, y == s.g ? "andesite" : "stone"); // socavones
            w.entity(b.car.x() + .5, s.g + 1, b.car.z() + .5, Vehicles.marker(b.car));
        }
    }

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

    private Bays() {}
}
