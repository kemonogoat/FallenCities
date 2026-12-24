package com.fallencities.plan;

import com.fallencities.Struct;
import com.fallencities.util.Memo;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;

/** Cráter de una bomba nuclear cerca del centro de alguna metrópolis. Todo son fórmulas sobre la semilla y el suelo de la ciudad: cada chunk se destruye por su cuenta. */
public final class Crater {
    /** Una de cada tantas metrópolis. */
    private static final int ODDS = 12;
    /** Hasta dónde llega cada anillo, en radios: arrasado, cortado y con daños sueltos. */
    public static final double RAZED = 1.5, CUT = 2.9, FAR = 3.7;
    /** (x,z) = centro, g = altura de la calle allí, R = radio hasta el borde, depth = lo que baja, lip = lo que se levanta el borde. */
    public final int x, z, g, R, depth, lip;
    public final long seed;
    private final City city;

    /** Esqueleto de edificio vencido por la onda: (x,z) = base, w = lado, floors = pisos, lean = lo que se tuerce por bloque de altura. */
    public record Frame(int x, int z, int w, int floors, double lean, long seed) {}

    private Crater(City c, long seed) {
        Rand r = new Rand(seed);
        city = c; this.seed = seed;
        R = Math.min(r.i(90, 140), (int) (c.R / FAR));
        double a = r.d(0, Math.PI * 2), d = c.R * r.d(0, .1);
        x = c.cx + (int) (Math.cos(a) * d); z = c.cz + (int) (Math.sin(a) * d);
        g = (int) Math.round(c.surf(x, z)); depth = 35 + Math.max(0, R - 90) * 11 / 50 + r.i(0, 4); lip = r.i(5, 8);
    }

    private static long roll(long world, int gx, int gz) { return Rand.hash(world ^ 0xB0BA, gx, gz); }

    /** ¿Le tocó a esa celda? Solo la semilla: no mira ni si la ciudad existe. */
    public static boolean lucky(WorldPlan w, int gx, int gz) { return Struct.CRATER.on() && !Pripyat.lucky(w.seed, gx, gz) && new Rand(roll(w.seed, gx, gz)).chance(1. / ODDS); }

    /** El de esa ciudad, o null. Barato: se puede preguntar en cada chunk. */
    public static Crater of(WorldPlan w, City c) {
        if (c == null || !c.mega) return null;
        int gx = Math.floorDiv(c.cx, w.spacing), gz = Math.floorDiv(c.cz, w.spacing);
        return lucky(w, gx, gz) ? new Crater(c, Rand.mix(roll(w.seed, gx, gz))) : null;
    }

    /** Para el hilo del servidor: el cráter en cuya zona de daños está el punto, si la ciudad ya está planeada; no calcula nada. */
    public static Crater ready(WorldPlan w, int x, int z) {
        Crater c = of(w, w.cityReady(x, z, 0));
        return c != null && Math.hypot(x - c.x, z - c.z) < c.R * FAR ? c : null;
    }

    /** El más cercano. Puede planear la ciudad elegida: fuera del hilo del servidor. */
    public static Crater nearest(WorldPlan w, int x, int z, int rings) {
        return Bunkers.nearest(x, z, rings, w.spacing, k -> {
            int gx = Memo.a(k), gz = Memo.b(k);
            if (!lucky(w, gx, gz) || !w.mayBeMega(gx, gz)) return Double.NaN;
            Site s = w.siteAt(gx, gz);
            return s == null || !s.mega() ? Double.NaN : Math.max(0, Math.hypot(x - s.cx(), z - s.cz()) - s.R() * .1);
        }, k -> of(w, w.cityAt(w.siteAt(Memo.a(k), Memo.b(k)))), c -> Math.hypot(x - c.x, z - c.z));
    }

    /** Distancia al centro en radios, con el contorno irregular: 1 es el borde. */
    public double at(double px, double pz) {
        double dx = px - x, dz = pz - z, d = Math.hypot(dx, dz);
        if (d < 1) return d / R;
        double wide = 1 + (Noise.n2(seed ^ 0x21, dx / d * 1.9 + 9, dz / d * 1.9 + 9) - .5) * .2;
        return (d * wide + (Noise.fbm(seed ^ 0x22, px / 11, pz / 11) - .5) * Math.min(6, d / 8)) / R;
    }

    /** Suelo tras la explosión en ese punto, a t radios del centro. Lejos es el de la ciudad. */
    public double floor(double px, double pz, double t) {
        double s = city.surf(px, pz);
        if (t >= 1) { double up = lip * Math.exp(-(t - 1) / .17) * (.75 + Noise.n2(seed ^ 0x23, px / 9, pz / 9) * .5); return s + (up < .5 ? 0 : up); }
        double q = Math.pow(t, 2.3), top = g + (s - g) * Math.min(1, t * t) + lip * (.75 + Noise.n2(seed ^ 0x23, px / 9, pz / 9) * .5);
        return g - depth + (top - g + depth) * q + (Noise.fbm(seed ^ 0x24, px / 7, pz / 7) - .5) * 5 * (1 - q);
    }

    /** Nivel del agua sucia del fondo. */
    public int pool() { return g - depth + 3; }

    /** Cuántos bloques de edificio quedan en pie sobre la calle: nada junto al cráter y cada vez más al alejarse, con el corte mellado. */
    public double left(double px, double pz, double t) {
        double ragged = Noise.n2(seed ^ 0x25, px / 6.5, pz / 6.5) - .5, jag = Rand.at(seed ^ 0x26, (int) Math.floor(px), (int) Math.floor(pz)) * 2.4;
        if (t < RAZED) return Math.max(1, Math.max(0, ragged - .18) * 26 * (t - .9)) + (ragged > .2 ? jag : 0);
        return 4.5 * Math.exp((t - RAZED) * 2.75) * (1 + ragged * 1.1) + jag;
    }

    /** ¿Rompe la explosión la vía por la que circularía el tren de ese tramo? */
    public boolean cuts(Metro m) {
        double far = R * 1.2 + 14;
        for (long[] c : m.rails) if (Math.hypot(c[0] * 16 + 8 - x, c[1] * 16 + 8 - z) < far) return true;
        for (Metro.Station s : m.stations) if (Math.hypot((m.alongX ? s.u() : m.line) - x, (m.alongX ? m.line : s.u()) - z) < far + Metro.HALF) return true;
        return false;
    }

    /** Esqueletos vencidos hacia fuera, repartidos por el anillo arrasado. */
    public List<Frame> frames() {
        List<Frame> l = new ArrayList<>();
        Rand r = new Rand(seed ^ 0x5CE1);
        int n = r.i(12, 17);
        double a0 = r.d(0, 6);
        for (int k = 0; k < n; k++) {
            double a = a0 + (k + r.d(-.3, .3)) * 2 * Math.PI / n, d = R * r.d(1.26, 1.72);
            l.add(new Frame(x + (int) (Math.cos(a) * d), z + (int) (Math.sin(a) * d), r.i(2, 3) * 4 + 1, r.i(2, 6), r.d(.22, .6), r.next()));
        }
        return l;
    }

    /** En el borde, mirando al fondo. */
    public BlockPos arrival() { int px = x + (int) (R * 1.12), pz = z; return new BlockPos(px, (int) Math.round(floor(px, pz, at(px, pz))) + 2, pz); }

    public int yaw() { return 90; }

    /** Bloques que se ha metido el jugador en la zona contaminada; negativo, los que faltan. Bajo tierra o por el aire llega menos. */
    public double inside(double px, double py, double pz) { return R * 1.12 - Math.hypot(px - x, pz - z) - far(px, py, pz); }

    /** Lo mismo para el fondo, que es lo peligroso. */
    public double hot(double px, double py, double pz) { return R * .55 - Math.hypot(px - x, pz - z) - far(px, py, pz); }

    private double far(double px, double py, double pz) { double y = floor(px, pz, at(px, pz)); return Math.max(0, Math.max(y - 5 - py, py - y - 25)); }
}
