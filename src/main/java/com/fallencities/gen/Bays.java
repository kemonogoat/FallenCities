package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.Vehicles;
import com.fallencities.build.B;
import com.fallencities.build.Vox;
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

    /** Añade la plaza del rectángulo [u0, u1] x [v0, v1] del plano, con h bloques libres de alto. Su azar es propio: no mueve nada más del recinto. El vehículo queda a lo largo. */
    static void add(List<Bay> l, Landmarks.Spot s, String kind, int u0, int v0, int u1, int v1, int h) { add(l, s, kind, u0, v0, u1, v1, h, u1 - u0 > v1 - v0 ? Direction.EAST : Direction.NORTH, 1); }

    /** out = hacia dónde mira el morro en el plano; often = cuántas veces más probable que una plaza corriente. */
    static void add(List<Bay> l, Landmarks.Spot s, String kind, int u0, int v0, int u1, int v1, int h, Direction out, double often) { add(l, s, kind, u0, v0, u1, v1, h, out, often, false, s.g + 1); }

    /** fixed = los de decorado, que se dibujan con el terreno; y = primera capa libre, que en el agua es la de arriba del mar. Devuelve si ha tocado alguno. */
    static boolean add(List<Bay> l, Landmarks.Spot s, String kind, int u0, int v0, int u1, int v1, int h, Direction out, double often, boolean fixed, int y) {
        int[] a = s.world(u0, v0), b = s.world(u1, v1);
        int x = Math.min(a[0], b[0]), z = Math.min(a[1], b[1]), w = Math.abs(a[0] - b[0]) + 1, d = Math.abs(a[1] - b[1]) + 1;
        Rand r = new Rand(Rand.hash(s.seed ^ 0xBA1L, u0, v0));
        Vehicles.Spec c = r.chance(Math.min(1, FCConfig.VEHICLE_RATE.get() * often)) ? Vehicles.fit(r, kind, w, d, h, toward(s, out), fixed) : null;
        l.add(new Bay(x, z, w, d, h, kind, c == null ? null : new Prop(c.type(), x + (w - c.w()) / 2, z + (d - c.d()) / 2, c.w(), c.d(), Direction.NORTH, y - 1, r.next())));
        return c != null;
    }

    /** Una dirección del plano, en el mundo. */
    static Direction toward(Landmarks.Spot s, Direction d) { return switch (d) { case EAST -> s.front.getClockWise(); case SOUTH -> s.front.getOpposite(); case WEST -> s.front.getCounterClockWise(); default -> s.front; }; }

    private static final java.util.Map<String, java.lang.ref.SoftReference<Vox>> FIXED = new java.util.concurrent.ConcurrentHashMap<>();

    private static Vox vox(Vehicles.Spec c, long seed) {
        String k = c.name() + seed;
        var o = FIXED.get(k);
        Vox v = o == null ? null : o.get();
        if (v == null) { FIXED.values().removeIf(q -> q.get() == null); FIXED.put(k, new java.lang.ref.SoftReference<>(v = Berth.model(c, seed, "airport", "industrial", "storage"))); }
        return v;
    }

    /** Las plazas de una estructura, para dibujarlas y para las pruebas. */
    public static List<Bay> of(Landmarks.Spot s) {
        return switch (s.type) { case MILITARY -> MilitaryGen.bays(s); case AIRPORT -> AirportGen.bays(s); case HARBOR -> HarborGen.bays(s); case LAUNCH -> LaunchGen.bays(s); case OIL_RIG -> OilRigGen.bays(s); case THEME_PARK -> ThemeParkGen.bays(s);
            case SEABASE -> { Prop c = SeaBaseGen.car(s, SeaBaseGen.plan(s)); yield c == null ? List.of() : List.of(new Bay(c.x(), c.z(), c.w(), c.d(), com.fallencities.build.SeaPodsBerth.TALL, Vehicles.SEA, c)); }
            default -> List.of(); };
    }

    /** Dónde está el barco de un puerto, para las pruebas: "muelle", "fondeado" o null. */
    public static String berth(Landmarks.Spot s) { Berth b = s.type == com.fallencities.Struct.HARBOR ? Berth.of(s) : null; return b == null ? null : b.quay() ? "muelle" : "fondeado"; }

    /** En las ocupadas retira lo que hubiera, iguala el suelo y deja el marcador. */
    static void draw(W w, Landmarks.Spot s, List<Bay> l) {
        for (Bay b : l) {
            if (b.car == null || b.x > w.x0 + 15 || b.x + b.w <= w.x0 || b.z > w.z0 + 15 || b.z + b.d <= w.z0) continue;
            Vehicles.Spec c = Vehicles.get(b.car.type().substring(Vehicles.PREFIX.length()));
            if (c != null && c.fixed()) { // solo se rellena el suelo que pisa: lo demás del recinto sigue ahí
                Vox v = vox(c, b.car.seed());
                for (int x = Math.max(b.car.x(), w.x0); x < Math.min(b.car.x() + c.w(), w.x0 + 16); x++) for (int z = Math.max(b.car.z(), w.z0); z < Math.min(b.car.z() + c.d(), w.z0 + 16); z++)
                    if (!v.empty(x - b.car.x(), 0, z - b.car.z())) for (int y = b.car.y(); y > b.car.y() - 4 && !W.ground(w.get(x, y, z)); y--) w.set(x, y, z, "andesite");
                LandmarkGen.blit(w, v, b.car.x(), b.car.y() + c.lift() + v.g, b.car.z());
                continue;
            }
            if (b.car.y() != s.g) { w.entity(b.car.x() + .5, b.car.y() + 1, b.car.z() + .5, Vehicles.marker(b.car)); continue; } // a flote: el agua se aparta al colocarlo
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
            Vehicles.Spec s = Vehicles.get(p.type().substring(Vehicles.PREFIX.length()));
            if (s != null) empty(w, p.x(), p.y() + 1, p.z(), s.w(), s.h() + s.lift() - 1, s.d());
        }
    }

    private static void empty(W w, int x, int y, int z, int sx, int sy, int sz) {
        for (int a = Math.max(x, w.x0); a < Math.min(x + sx, w.x0 + 16); a++) for (int c = Math.max(z, w.z0); c < Math.min(z + sz, w.z0 + 16); c++)
            for (int b = y; b < y + sy; b++) if (!w.get(a, b, c).isAir()) w.set(a, b, c, B.AIR);
    }

    private Bays() {}
}
