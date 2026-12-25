package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.Models;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;

/**
 * Tren abandonado en mitad del campo, sobre un resto de vía propia. El eje pasa por (x,z) a lo largo de X o de Z y u cuenta
 * desde ahí. g = suelo de la plataforma; la vía va encima. No depende de ningún mod de vías.
 */
public final class Convoy {
    /** Hasta dónde puede llegar lo que se dibuja, contado desde el centro. */
    public static final int REACH = 150;
    /** Cómo quedó un vagón: sobre la vía, fuera de ella o de costado. */
    public enum Pose { RAIL, OFF, TIPPED }

    /** Vagón que ocupa desde u, desplazado side bloques a la derecha del eje. */
    public record Piece(Models.Car car, Pose pose, int u, int side, long seed) {}

    public final int x, z, g, from, to;
    public final boolean alongX;
    public final long seed;
    public final List<Piece> cars;

    private Convoy(int x, int z, int g, boolean alongX, int from, int to, long seed, List<Piece> cars) { this.x = x; this.z = z; this.g = g; this.alongX = alongX; this.from = from; this.to = to; this.seed = seed; this.cars = cars; }

    public int u(int bx, int bz) { return alongX ? bx - x : bz - z; }
    public int v(int bx, int bz) { return alongX ? bz - z : bx - x; }
    public int bx(int u, int v) { return alongX ? x + u : x + v; }
    public int bz(int u, int v) { return alongX ? z + v : z + u; }

    /** Medio ancho llano a un lado (s = 1 derecha, -1 izquierda) en u: más donde hay un vagón fuera de la vía. */
    public int half(int u, int s) {
        int h = 3;
        for (Piece p : cars) if (p.pose != Pose.RAIL && u >= p.u - 3 && u <= p.u + p.car.len() + 2 && p.side * s > 0) h = Math.max(h, Math.abs(p.side) + (p.pose == Pose.TIPPED ? 6 : 4));
        return h;
    }

    /** ¿Se llevó por delante la vía el accidente? */
    public boolean torn(int u) { for (Piece p : cars) if (p.pose != Pose.RAIL && u >= p.u - 1 && u <= p.u + p.car.len()) return true; return false; }

    /** El tramo más llano de la celda, lejos de toda ciudad; null si no hay. Solo mira el terreno: no planea nada. */
    static Convoy spot(WorldPlan w, int gx, int gz) {
        long seed = Rand.hash(w.seed ^ 0x7C09, gx, gz);
        Rand r = new Rand(seed);
        if (!com.fallencities.Struct.LOST_TRAIN.on() || !FCConfig.TRAINS.get() || !r.chance(FCConfig.CONVOY_CHANCE.get())) return null;
        List<Models.Car> k = cars(r);
        if (k.isEmpty()) return null;
        int len = k.size() - 1;
        for (Models.Car c : k) len += c.len();
        int a = -len / 2, from = a - r.i(14, 44), to = a + len + r.i(14, 44), s = FCConfig.CONVOY_SPACING.get(), bx = 0, bz = 0;
        boolean ax = false;
        double best = 1e9;
        Terrain t = w.t;
        int edge = Math.min(s / 3, REACH + 10);
        for (int c = 0; c < 28; c++) {
            int x = gx * s + r.i(edge, s - edge), z = gz * s + r.i(edge, s - edge);
            boolean e = r.chance(.5);
            int lo = 999, hi = -999;
            double v = 0;
            for (int u = a - 8; u <= a + len + 8; u += 16) for (int q = -12; q <= 12; q += 12) {
                int h = t.near(e ? x + u : x + q, e ? z + q : z + u);
                lo = Math.min(lo, h); hi = Math.max(hi, h);
            }
            v = hi - lo;
            if (v >= best || v > 9 || lo < t.sea + 1 || w.inCity(x, z, 380)) continue;
            boolean busy = false;
            for (int u = from; u <= to && !busy; u += 24) busy = w.railBlocks(e ? x + u : x, e ? z : z + u, 40);
            for (int i = -1; i <= 1 && !busy; i++) for (int j = -1; j <= 1 && !busy; j++) { Mast m = w.spotAt(Math.floorDiv(x, FCConfig.MAST_SPACING.get()) + i, Math.floorDiv(z, FCConfig.MAST_SPACING.get()) + j); busy = m != null && Math.hypot(m.x() - x, m.z() - z) < REACH + 60; }
            if (busy) continue;
            best = v; bx = x; bz = z; ax = e;
        }
        if (best > 1e8) return null;
        double sum = 0;
        int n = 0;
        for (int u = a; u <= a + len; u += 8, n++) sum += t.at(ax ? bx + u : bx, ax ? bz : bz + u);
        return new Convoy(bx, bz, (int) Math.round(sum / n), ax, from, to, seed, pose(r, k, a, r.chance(.5) ? 1 : -1));
    }

    /** Tren muerto en un apartadero junto a una vía ajena que pasa a la altura de g. side = hacia dónde se cae; half = lo que puede ocupar a cada lado. */
    public static Convoy beside(WorldPlan w, int x, int z, int g, boolean alongX, int side, int half, long seed) {
        Rand r = new Rand(seed ^ 0x77);
        if (w.inCity(x, z, 60)) return null;
        List<Models.Car> k = cars(r);
        if (k.isEmpty()) return null;
        int len = k.size() - 1;
        for (Models.Car c : k) len += c.len();
        while (len > 2 * half - 8 && k.size() > 1) len -= k.remove(k.size() - 1).len() + 1;
        if (len > 2 * half - 8) return null;
        int a = -len / 2;
        return new Convoy(x, z, g, alongX, Math.max(-half, a - r.i(4, 14)), Math.min(half, a + len + r.i(4, 14)), seed, pose(r, k, a, side));
    }

    /** ¿Lejos de toda ciudad, estación nuestra y su vía? Para dejar un tren muerto en plena vía ajena sin tapar el enlace con la red. */
    public static boolean apart(WorldPlan w, int x, int z) { return com.fallencities.Struct.LOST_TRAIN.on() && !w.inCity(x, z, 200) && !w.railBlocks(x, z, 300); }

    /** De 1 a 6 vagones, casi siempre del mismo modelo. Los que tienen cabina, en las puntas y mirando hacia fuera. */
    private static List<Models.Car> cars(Rand r) {
        List<Models.Car> all = new ArrayList<>(Models.cars().values());
        List<List<Models.Car>> old = Models.relics();
        Rand q = r.fork(0x57EA);
        if (!old.isEmpty() && (all.isEmpty() || q.chance(.25))) return new ArrayList<>(q.pick(old)); // los que no circulan van enteros, con la locomotora delante
        if (all.isEmpty()) return new ArrayList<>();
        Models.Car head = r.pick(all), other = r.pick(all);
        int n = r.i(1, 6);
        List<Models.Car> k = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Models.Car c = i > 0 && i < n - 1 && r.chance(.25) ? other : head;
            boolean turn = i == 0 ? !c.front() && c.back() : i == n - 1 ? !c.back() && c.front() : r.chance(.5);
            k.add(turn ? c.flip() : c);
        }
        return k;
    }

    /** Unos se quedaron parados sin más; en otros, a partir de un vagón, el resto se salió o volcó. */
    private static List<Piece> pose(Rand r, List<Models.Car> k, int a, int s) {
        List<Piece> o = new ArrayList<>();
        double fate = r.d();
        int n = k.size(), first = fate < .4 ? n : r.i(0, n - 1), last = Math.min(n - 1, first + r.i(0, 2)), u = a;
        boolean roll = fate > .68;
        Pose[] how = new Pose[n];
        int[] off = new int[n];
        long[] own = new long[n];
        for (int i = 0; i < n; i++) {
            boolean out = i >= first && i <= last, tip = out && roll && (i == first || r.chance(.5));
            // el volcado queda junto a la vía; el que solo se salió, atravesado a medias
            how[i] = tip ? Pose.TIPPED : out ? Pose.OFF : Pose.RAIL;
            off[i] = tip ? s * r.i(4, 6) : out ? s * r.i(1, 3) : 0;
            own[i] = r.next();
        }
        // los que siguen en la vía van enganchados; las puntas del tren y las que se soltaron llevan mandos
        for (int i = 0; i < n; i++) {
            Models.Car c = k.get(i);
            boolean on = how[i] == Pose.RAIL;
            o.add(new Piece(Models.link(c, on && i > 0 && how[i - 1] == Pose.RAIL, on && i < n - 1 && how[i + 1] == Pose.RAIL), how[i], u, off[i], own[i]));
            u += c.len() + 1;
        }
        return o;
    }

    /** ¿Ninguna carretera lo atraviesa ni pasa pegada? */
    boolean clear(WorldPlan w) {
        for (Road o : w.roadsNear(x, z, REACH)) for (int i = 0; i < o.n; i += 4) {
            int bx = (int) o.x[i], bz = (int) o.z[i], u = u(bx, bz);
            if (u > from - 14 && u < to + 14 && Math.abs(v(bx, bz)) < 28) return false;
        }
        return true;
    }
}
