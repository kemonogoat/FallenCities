package com.fallencities.plan;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

/**
 * Sitio donde una carretera cruza una vía. La norma es el paso a nivel: la calzada sube o baja en rampa tendida hasta quedar a ras
 * del carril. Todo se mide a lo largo de la carretera, así que sirve igual con la vía recta, en diagonal o en curva.
 *
 * i0..i1 = puntos de la carretera entre los que está la vía; t0 y t1 = altura del bloque de vía en ellos; ramp = bloques que se
 * avanza por cada medio bloque de cuesta; off = a cuánto de la obra van las señales; mast = señales para los trenes {x,y,z,hacia}.
 */
public record Crossing(long road, int i0, int i1, int t0, int t1, Mode mode, int ramp, int off, boolean beams, int[] mast) {
    /** A nivel; la carretera por debajo; la carretera por encima. */
    public enum Mode { LEVEL, UNDER, OVER }

    /** Llano a cada lado de la vía. */
    public static final int FLAT = 3;
    /** De la calzada al bloque de vía en un paso inferior, y al revés en uno superior. */
    public static final int UNDER = 7, OVER = 8;
    /** Desnivel que salvan las rampas de un paso a nivel. */
    public static final int LEVEL = 10;
    /** Hasta dónde se busca que la rampa se junte con la carretera. */
    public static final int REACH = 90;

    /** Bloques de calzada desde el llano de la vía; 0 dentro. */
    public int far(int i) { return Math.max(0, Math.max(i0 - FLAT - i, i - i1 - FLAT)); }

    /** Altura del bloque de vía a la altura del punto i. */
    public int rail(int i) { return i <= i0 ? t0 : i >= i1 ? t1 : (int) Math.round(t0 + (t1 - t0) * (i - i0) / (double) (i1 - i0)); }

    /** Altura de la calzada en el punto i, en medios bloques. h2 = la que tenía. */
    public int height(int i, int h2) { return height(i, h2, rail(i), mode, ramp); }

    private int height(int i, int h2, int t, Mode m, int ramp) {
        int d = far(i), up = d / ramp + (d > 60 ? (d - 60) * (d - 60) / 30 : 0); // a lo lejos no manda
        return switch (m) {
            case LEVEL -> Math.max(2 * (t - 1) - up, Math.min(2 * (t - 1) + up, h2));
            case UNDER -> Math.min(h2, 2 * (t - UNDER) + up);
            case OVER -> Math.max(h2, 2 * (t + OVER) - up);
        };
    }

    /** Altura de la calzada en el punto i con todas las obras que le tocan; manda la más cercana. */
    public static int height(List<Crossing> l, int i, int h2) {
        int h = h2;
        for (int k = l.size() - 1; k >= 0; k--) h = l.get(k).height(i, h); // cerca de varias, cada una recorta lo que dejó la anterior
        return h;
    }

    /** Lo que baja o sube la boca de un acceso cuando la carretera en la que desemboca se mueve por un cruce cercano; null si no se mueve. No lleva señales. */
    public static Crossing mouth(Road way, List<Crossing> main) {
        int at = -1;
        double best = 900;
        for (int i = 0; i < way.into.n; i++) { double d = Math.pow(way.into.x[i] - way.x[way.n - 1], 2) + Math.pow(way.into.z[i] - way.z[way.n - 1], 2); if (d < best) { best = d; at = i; } }
        if (at < 0) return null;
        int j = at, was = way.into.h2[j], h = height(main.stream().filter(q -> q.far(j) <= REACH).sorted(Comparator.comparingInt(q -> q.far(j))).toList(), j, was);
        return h == was ? null : new Crossing(key(way), way.n - 4, way.n - 1, Math.floorDiv(h, 2) + 1, Math.floorDiv(h, 2) + 1, Mode.LEVEL, 3, MOUTH, false, new int[0]);
    }

    private static final int MOUTH = 999;

    /** ¿Hay vía de verdad, o es solo la boca de un acceso? */
    public boolean real() { return off != MOUTH; }

    /** Hasta dónde llega la rampa por cada lado, o null si se topa antes con un túnel o con la ciudad. */
    private int[] span(Road r) {
        int[] o = new int[2];
        for (int s = 0; s < 2; s++) {
            int i = s == 0 ? i0 - FLAT : i1 + FLAT, d = s == 0 ? -1 : 1;
            o[s] = i;
            boolean cut = true;
            for (int n = 0; n <= REACH; n++, i += d) {
                if (i < 6 || i > r.n - 7 || r.mode[i] == City.TUNNEL) { if (cut) return null; break; }
                cut = height(i, r.h2[i]) != r.h2[i];
                if (cut) o[s] = i;
            }
        }
        return o;
    }

    /** Puntos de la carretera que cambian: {primero, último}. */
    public int[] reach(Road r) {
        int[] s = span(r);
        return s != null ? s : new int[]{Math.max(0, i0 - FLAT - REACH), Math.min(r.n - 1, i1 + FLAT + REACH)};
    }

    /** ¿Alguna casa del borde quedaría enterrada o colgando? */
    private boolean houses(Road r) {
        for (Lot o : r.lots) {
            double x = (o.x0 + o.x1) / 2.0, z = (o.z0 + o.z1) / 2.0, best = 1e9;
            int at = -1;
            for (int i = Math.max(0, i0 - REACH); i <= Math.min(r.n - 1, i1 + REACH); i += 2) { double d = Math.hypot(r.x[i] - x, r.z[i] - z); if (d < best) { best = d; at = i; } }
            if (at >= 0 && best < 40) for (int i = Math.max(0, at - (o.x1 - o.x0) / 2); i <= Math.min(r.n - 1, at + (o.x1 - o.x0) / 2); i += 4) if (Math.abs(height(i, r.h2[i]) - r.h2[i]) >= 6) return true;
        }
        return false;
    }

    /**
     * Decide cómo se cruzan. skew = cuánto se tuerce la vía respecto de la perpendicular (0 = recta). Null si no hace falta obra:
     * la vía pasa por un viaducto muy alto, o muy por debajo.
     */
    public static Crossing of(Road r, long key, int i0, int i1, int t0, int t1, double skew, boolean buried, int[] mast) {
        int mid = (i0 + i1) / 2, was = Math.floorDiv(r.h2[mid], 2), t = Math.round((t0 + t1) / 2f), diff = t - 1 - was;
        int off = 4 + (int) Math.ceil(Math.min(6, 3 * Math.abs(skew)));
        boolean beams = Math.abs(skew) > .45;
        if (diff > 40 || diff < -14 || r.mode[mid] == City.TUNNEL) return null;
        if (r.mode[mid] == City.BRIDGE && (diff >= UNDER - 1 || diff <= -OVER)) return null; // ya pasa por debajo o por encima
        if (buried && diff <= -6) return null; // la vía va en túnel y la carretera por el monte
        if (Math.abs(diff) <= LEVEL) for (int k : Math.abs(diff) <= 5 ? new int[]{4, 3, 2} : new int[]{3, 2}) {
            Crossing c = new Crossing(key, i0, i1, t0, t1, Mode.LEVEL, k, off, beams, mast);
            if (c.span(r) != null && (Math.abs(diff) < 4 || !c.houses(r))) return c;
        }
        Mode m = diff > 0 ? Mode.UNDER : Mode.OVER;
        int need = Math.abs(diff > 0 ? Math.min(0, t - UNDER - was) : Math.max(0, t + OVER - was));
        for (int k = 3; k > 0; k--) {
            Crossing c = new Crossing(key, i0, i1, t0, t1, m, k, off, beams, mast);
            if (need < Math.abs(diff) && (need == 0 || c.span(r) != null)) return c;
        }
        return new Crossing(key, i0, i1, t0, t1, Math.abs(diff) <= LEVEL ? Mode.LEVEL : m, Math.abs(diff) <= 4 ? 2 : 1, off, beams, mast); // sin sitio: rampa corta
    }

    /* ---------- dónde se cruzan ---------- */

    /**
     * Cruces de una vía (rails = {x, y, z}) con la carretera r entre sus puntos a y b, solo donde la atraviesa de lado a lado.
     * covered = si ese punto de la vía tiene terreno encima.
     */
    public static List<Crossing> find(Road r, int a, int b, List<int[]> rails, Predicate<int[]> covered) {
        List<Crossing> o = new ArrayList<>();
        List<int[]> hit = new ArrayList<>(); // {punto de la carretera, distancia al eje con signo, altura, cuál}
        for (int k = 0; k < rails.size(); k++) {
            int[] t = rails.get(k);
            int at = -1;
            double best = 40 * 40;
            for (int i = Math.max(0, a - 4); i <= Math.min(r.n - 1, b + 4); i++) { double d = (r.x[i] - t[0]) * (r.x[i] - t[0]) + (r.z[i] - t[2]) * (r.z[i] - t[2]); if (d < best) { best = d; at = i; } }
            if (at < 0) continue;
            double[] n = normal(r, at);
            hit.add(new int[]{at, (int) Math.round((t[0] - r.x[at]) * n[0] + (t[2] - r.z[at]) * n[1]), t[1], k});
        }
        List<int[]> on = new ArrayList<>(hit.stream().filter(h -> Math.abs(h[1]) <= r.hw).toList());
        on.sort(Comparator.comparingInt((int[] h) -> h[0]).thenComparingInt(h -> h[1]).thenComparingInt(h -> h[2]));
        for (int i = 0, j; i < on.size(); i = j) {
            j = i + 1;
            while (j < on.size() && on.get(j)[0] - on.get(j - 1)[0] <= 16) j++;
            List<int[]> q = on.subList(i, j);
            int i0 = q.get(0)[0], i1 = q.get(q.size() - 1)[0], lo = 99, hi = -99;
            for (int[] h : q) { lo = Math.min(lo, h[1]); hi = Math.max(hi, h[1]); }
            if (lo > 2 - r.hw || hi < r.hw - 2 || i1 - i0 > 60) continue; // no llega a cruzarla, o va a lo largo
            Crossing c = cross(r, i0, i1, q, hit, rails, covered);
            if (c != null) o.add(c);
        }
        return o;
    }

    private static Crossing cross(Road r, int i0, int i1, List<int[]> on, List<int[]> hit, List<int[]> rails, Predicate<int[]> covered) {
        // inclinación: cuánto avanza por la carretera al atravesarla
        double si = 0, sv = 0, sii = 0, siv = 0;
        for (int[] h : on) { si += h[0]; sv += h[1]; }
        si /= on.size(); sv /= on.size();
        for (int[] h : on) { sii += (h[1] - sv) * (h[1] - sv); siv += (h[1] - sv) * (h[0] - si); }
        double skew = sii < 1 ? 0 : siv / sii;
        int deep = 0, far = 0, mid = (i0 + i1) / 2;
        int[] mast = new int[0];
        for (int[] h : hit) if (Math.abs(h[1]) >= 10 && Math.abs(h[1]) <= 26 && Math.abs(h[0] - mid) < 45) { far++; if (covered.test(rails.get(h[3]))) deep++; }
        boolean buried = far > 6 && deep > far * .7;
        for (int s = -1; s <= 1 && !buried; s += 2) { // señal para el tren, a su derecha y antes de la carretera
            int[] a = null, b = null;
            for (int[] h : hit) if (Math.abs(h[0] - mid) < 45) { if (h[1] == 15 * s && (a == null || h[3] < a[3])) a = h; if (h[1] == 11 * s && (b == null || h[3] < b[3])) b = h; }
            if (a == null || b == null || a[2] != b[2]) continue;
            int[] p = rails.get(a[3]), q = rails.get(b[3]);
            double dx = q[0] - p[0], dz = q[2] - p[2], d = Math.hypot(dx, dz);
            if (d < 1 || d > 12) continue;
            int x = (int) Math.round(p[0] - dz / d * 4.4), z = (int) Math.round(p[2] + dx / d * 4.4);
            boolean ok = true;
            for (int[] t : rails) if (Math.abs(t[1] - p[1]) < 8 && Math.hypot(t[0] - x, t[2] - z) < 3.4) { ok = false; break; }
            if (ok) { mast = Arrays.copyOf(mast, mast.length + 4); int k = mast.length - 4; mast[k] = x; mast[k + 1] = p[1]; mast[k + 2] = z; mast[k + 3] = face(-dx, -dz).get3DDataValue(); }
        }
        return of(r, key(r), i0, i1, on.get(0)[2], on.get(on.size() - 1)[2], skew, buried, mast);
    }

    /** Hacia un lado de la carretera en ese punto. */
    public static double[] normal(Road r, int i) {
        int a = Math.max(0, i - 3), b = Math.min(r.n - 1, i + 3);
        double x = r.x[b] - r.x[a], z = r.z[b] - r.z[a], h = Math.max(.01, Math.hypot(x, z));
        return new double[]{-z / h, x / h};
    }

    public static Direction face(double dx, double dz) { return Math.abs(dx) > Math.abs(dz) ? dx > 0 ? Direction.EAST : Direction.WEST : dz > 0 ? Direction.SOUTH : Direction.NORTH; }

    /** Identidad de una carretera: dos pueden compartir semilla, pero no semilla y punto de salida. */
    public static long key(Road r) { return com.fallencities.util.Rand.hash(r.seed, Math.round(r.x[0]), Math.round(r.z[0])); }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putLong("road", road);
        t.putIntArray("v", new int[]{i0, i1, t0, t1, mode.ordinal(), ramp, off, beams ? 1 : 0});
        t.putIntArray("mast", mast);
        return t;
    }

    public static Crossing load(CompoundTag t) {
        int[] v = t.getIntArray("v");
        return new Crossing(t.getLong("road"), v[0], v[1], v[2], v[3], Mode.values()[v[4]], v[5], v[6], v[7] > 0, t.getIntArray("mast"));
    }
}
