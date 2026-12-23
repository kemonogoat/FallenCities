package com.fallencities.plan;

import com.fallencities.build.Theme;
import com.fallencities.util.Memo;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tendido eléctrico abandonado a un lado de cualquier recorrido: qué postes hay, cómo están y qué cables quedan.
 * Es función pura de lo que recibe. Se crea una vez con {@link #along} y cada chunk dibuja su parte con {@code PowerGen.run(w, línea)}.
 */
public final class PowerLine {
    /** Torre de celosía de alta tensión, poste en H y poste simple. */
    public enum Model {
        LATTICE(44, 15, 6), H(29, 11, 3), POLE(22, 9, 2);

        /** Distancia normal entre apoyos, separación mínima al eje del recorrido y radio que necesita libre. */
        public final int step, off, pad;

        Model(int s, int o, int p) { step = s; off = o; pad = p; }
    }

    public enum State { UP, LEAN, SNAPPED, FALLEN }

    /**
     * Apoyo. g = suelo estimado, h = alto, alongX = la línea va de este a oeste, sign = lado izquierdo de la marcha en el eje de las crucetas,
     * (fx,fz) = hacia dónde se inclina o cae, cut = altura por la que se partió.
     */
    public record Support(int x, int z, int g, int h, Model model, State state, boolean alongX, int sign, int fx, int fz, int cut, double rust, boolean ivy, long seed) {
        /** Desplazamiento de un poste inclinado a la altura k. */
        public int lean(int k) { return state == State.LEAN ? (int) Math.round(k * (.13 + (seed >>> 8 & 7) * .015)) : 0; }

        public boolean stands() { return state == State.UP || state == State.LEAN; }

        /** Punto del mundo de la cruceta: a = distancia lateral, k = altura. */
        double[] at(int a, int k) { return new double[]{x + (alongX ? 0 : a * sign) + fx * lean(k), g + k, z + (alongX ? a * sign : 0) + fz * lean(k)}; }
    }

    /**
     * Cable de (x0,y0,z0) a (x1,y1,z1). Con drag = 0 cuelga entre los dos con una flecha de sag bloques; si no, baja desde el primero,
     * toca el suelo en esa fracción del recorrido y sigue arrastrando. Al dibujarlo nunca baja del terreno: una altura muy baja lo deja tendido encima.
     */
    public record Wire(double x0, double y0, double z0, double x1, double y1, double z1, double sag, double drag, long seed) {
        public double y(double t) {
            if (drag > 0) { double q = Math.max(0, 1 - t / drag); return y1 + (y0 - y1) * q * q; }
            return y0 + (y1 - y0) * t - 4 * sag * t * (1 - t);
        }
    }

    /** Lo que quien pide la línea sabe del entorno. i = punto del recorrido más cercano. */
    public interface Place {
        /** Suelo ya terminado en (x,z), con los taludes del recorrido. */
        double ground(double x, double z, int i);

        /** ¿Cabe un apoyo de radio r en (x,z)? Debe negarse en ciudades, edificios y agua; del propio recorrido ya se ocupa la línea. */
        boolean free(int x, int z, int r, int i);
    }

    public final List<Support> supports = new ArrayList<>();
    public final List<Wire> wires = new ArrayList<>();
    private final Map<Long, List<Support>> sup = new HashMap<>();
    private final Map<Long, List<Wire>> wir = new HashMap<>();

    private PowerLine() {}

    public List<Support> supportsAt(int cx, int cz) { return sup.getOrDefault(Memo.key(cx, cz), List.of()); }

    public List<Wire> wiresAt(int cx, int cz) { return wir.getOrDefault(Memo.key(cx, cz), List.of()); }

    /** Puntos {lateral, altura} de los que cuelga cada cable. */
    public static int[][] slots(Model m, int h) {
        return switch (m) {
            case LATTICE -> new int[][]{{-7, h - 18}, {7, h - 18}, {-6, h - 13}, {6, h - 13}, {-5, h - 8}, {5, h - 8}, {0, h + 2}};
            case H -> new int[][]{{-4, h - 4}, {0, h - 4}, {4, h - 4}};
            case POLE -> new int[][]{{-2, h + 1}, {0, h + 2}, {2, h + 1}};
        };
    }

    /**
     * Reparte el tendido junto a un recorrido.
     *
     * @param x,z   puntos del recorrido, a un bloque más o menos uno de otro
     * @param y     altura de la calzada o de la vía en cada punto, en bloques
     * @param side  1 o -1: a qué lado va (izquierda o derecha según se avanza)
     * @param extra bloques de más entre el recorrido y los apoyos (0 basta para una calzada de medio ancho 5)
     * @param place suelo y obstáculos
     * @param seed  semilla propia de la línea
     */
    public static PowerLine along(Terrain t, float[] x, float[] z, double[] y, int side, int extra, Place place, long seed) {
        PowerLine l = new PowerLine();
        Rand r = new Rand(seed);
        int n = x.length;
        Support prev = null;
        int pi = 0;
        for (int i = 24; i < n - 24; ) {
            // el tipo de línea se mantiene durante un buen trecho
            double kind = Noise.n2(seed ^ 0x11, i / 620.0, .5);
            Model m = kind < .54 ? Model.LATTICE : kind < .72 ? Model.H : Model.POLE;
            Support s = null;
            int at = i;
            for (int k = 0; k < 7 && s == null; k++) { at = i + (k + 1) / 2 * (k % 2 == 0 ? 4 : -4); if (at > 8 && at < n - 8) s = support(t, l, x, z, side, extra, place, seed, r.fork(at), at, m); }
            if (s != null) {
                l.supports.add(s);
                if (prev != null && prev.model == s.model && at > pi && Math.hypot(s.x - prev.x, s.z - prev.z) < m.step * 1.75) l.span(t, x, z, y, prev, s, pi, at, r.fork(at * 31L + 7));
                prev = s; pi = at;
            }
            i = Math.max(at, i) + m.step + r.i(-2, 3);
        }
        l.index();
        return l;
    }

    private static Support support(Terrain t, PowerLine l, float[] x, float[] z, int side, int extra, Place place, long seed, Rand r, int i, Model m) {
        double tx = x[i + 5] - x[i - 5], tz = z[i + 5] - z[i - 5], q = Math.hypot(tx, tz), off = m.off + extra + r.d(0, 1.5);
        int px = (int) Math.round(x[i] - tz / q * off * side), pz = (int) Math.round(z[i] + tx / q * off * side);
        // en la parte de dentro de una curva el recorrido puede volver a acercarse
        for (int k = Math.max(0, i - 140); k < Math.min(x.length, i + 140); k += 2) if (Math.hypot(x[k] - px, z[k] - pz) < m.off + extra - 1.5) return null;
        if (!place.free(px, pz, m.pad, i)) return null;
        double g = place.ground(px, pz, i), lo = g, hi = g;
        for (int k = 0; k < 4; k++) { double v = place.ground(px + (k - 1) % 2 * m.pad, pz + (k - 2) % 2 * m.pad, i); lo = Math.min(lo, v); hi = Math.max(hi, v); }
        if (hi - lo > 7 || lo < t.sea - 1) return null;
        boolean alongX = Math.abs(tx) > Math.abs(tz);
        int sign = alongX ? tx > 0 ? 1 : -1 : tz > 0 ? -1 : 1;
        // hay tramos enteros derribados y otros casi intactos
        double bad = Noise.fbm(seed ^ 0x22, i / 210.0, 2.5), down = Math.max(.07, Math.min(.8, (bad - .4) * 2.4)), u = r.d();
        State st = u < down ? r.chance(.62) ? State.FALLEN : State.SNAPPED : u < down + .16 ? State.LEAN : State.UP;
        int fx = 0, fz = 0, h = switch (m) { case LATTICE -> r.i(33, 38); case H -> r.i(14, 16); case POLE -> r.i(10, 12); };
        if (st == State.LEAN) { // siempre hacia fuera del recorrido
            if (alongX) fz = pz > z[i] ? 1 : -1; else fx = px > x[i] ? 1 : -1;
        } else if (st != State.UP) { // cae siguiendo la línea, hacia donde el suelo sea más llano
            int d = 0; double best = 1e9;
            for (int k = -1; k <= 1; k += 2) {
                double w = Math.abs(place.ground(px + (alongX ? k * h : 0), pz + (alongX ? 0 : k * h), i) - g) + r.d(0, 3);
                boolean ok = place.free(px + (alongX ? k * h / 2 : 0), pz + (alongX ? 0 : k * h / 2), m.pad, i) && place.free(px + (alongX ? k * h : 0), pz + (alongX ? 0 : k * h), m.pad, i);
                for (int c = 4; c <= h && ok; c += 4) for (int j = Math.max(0, i - 60); j < Math.min(x.length, i + 60) && ok; j += 2) ok = Math.hypot(x[j] - px - (alongX ? k * c : 0), z[j] - pz - (alongX ? 0 : k * c)) > (m == Model.LATTICE ? 13 : m.off - 1);
                if (ok && w < best) { best = w; d = k; }
            }
            if (d == 0 || best > h * .7) st = State.UP; else if (alongX) fx = d; else fz = d;
        }
        Theme th = Terrain.theme(t.biome(px, (int) g, pz));
        double rust = Math.max(.08, Math.min(.92, bad * .9 + r.d(-.25, .25)));
        return new Support(px, pz, (int) Math.round(g), h, m, st, alongX, sign, fx, fz, (int) (h * r.d(.3, .5)), rust, r.chance(Math.min(.6, .3 * th.green)), r.next());
    }

    /** Cables entre dos apoyos seguidos: enteros, sueltos o por el suelo. */
    private void span(Terrain t, float[] x, float[] z, double[] y, Support a, Support b, int ia, int ib, Rand r) {
        int[][] sa = slots(a.model, a.h), sb = slots(b.model, b.h);
        double len = Math.hypot(a.x - b.x, a.z - b.z), sag = len * r.d(.07, .1);
        for (int k = 0; k < sa.length; k++) {
            double[] p = a.at(sa[k][0], sa[k][1]), q = b.at(sb[k][0], sb[k][1]);
            double u = r.d(), f = r.d(.35, .75);
            long s = r.next();
            boolean up = a.stands(), on = b.stands();
            if (up && on) {
                double rot = Math.max(a.rust, b.rust);
                if (u < 1.12 - rot * .75) {
                    Wire w = new Wire(p[0], p[1], p[2], q[0], q[1], q[2], sag * (1 + (k & 1) * .12), 0, s);
                    if (clear(w, t, x, z, y, ia, ib)) wires.add(w);
                } else if (u < 1.32 - rot * .75) drag(t, p, q, f, s);
                else { hang(p, r.i(3, 9), s); hang(q, r.i(2, 7), s + 1); }
            } else if (up) { if (u < .7) drag(t, p, q, f, s); else hang(p, r.i(3, 9), s); }
            else if (on) { if (u < .7) drag(t, q, p, f, s); else hang(q, r.i(3, 9), s); }
            else if (u < .4) wires.add(new Wire(p[0], -500, p[2], q[0], -500, q[2], 0, 0, s)); // por el suelo de punta a punta
        }
    }

    private void hang(double[] p, int n, long s) { wires.add(new Wire(p[0], p[1], p[2], p[0], p[1] - n, p[2], 0, 0, s)); }

    /** Suelto por un extremo: baja hasta el suelo y se queda ahí, casi siempre antes de llegar al otro apoyo. */
    private void drag(Terrain t, double[] p, double[] q, double f, long s) {
        double e = .55 + f * .5, x1 = p[0] + (q[0] - p[0]) * e, z1 = p[2] + (q[2] - p[2]) * e;
        wires.add(new Wire(p[0], p[1], p[2], x1, t.at(x1, z1) - 3, z1, 0, f, s));
    }

    /** Ni roza el terreno ni cruza la calzada o un puente a poca altura. */
    private static boolean clear(Wire w, Terrain t, float[] x, float[] z, double[] y, int ia, int ib) {
        for (int k = 1; k < 10; k++) { double f = k / 10.0; if (t.at(w.x0 + (w.x1 - w.x0) * f, w.z0 + (w.z1 - w.z0) * f) + 3 > w.y(f)) return false; }
        double dx = w.x1 - w.x0, dz = w.z1 - w.z0, q = dx * dx + dz * dz;
        for (int i = ia; i <= ib; i += 2) {
            double f = ((x[i] - w.x0) * dx + (z[i] - w.z0) * dz) / q;
            if (f < 0 || f > 1 || Math.hypot(w.x0 + dx * f - x[i], w.z0 + dz * f - z[i]) > 6.5) continue;
            double h = w.y(f) - y[i];
            if (h < 7 && h > -4) return false;
        }
        return true;
    }

    private void index() {
        for (Support s : supports) {
            int m = s.model == Model.LATTICE ? 13 : 7, e = s.stands() ? m : m + s.h;
            for (int cx = s.x - e >> 4; cx <= s.x + e >> 4; cx++) for (int cz = s.z - e >> 4; cz <= s.z + e >> 4; cz++) sup.computeIfAbsent(Memo.key(cx, cz), k -> new ArrayList<>(2)).add(s);
        }
        for (Wire w : wires) for (int cx = (int) Math.floor(Math.min(w.x0, w.x1) - 1) >> 4; cx <= (int) Math.floor(Math.max(w.x0, w.x1) + 1) >> 4; cx++)
            for (int cz = (int) Math.floor(Math.min(w.z0, w.z1) - 1) >> 4; cz <= (int) Math.floor(Math.max(w.z0, w.z1) + 1) >> 4; cz++) wir.computeIfAbsent(Memo.key(cx, cz), k -> new ArrayList<>(4)).add(w);
    }

    /** Tendido de la vía que sale de una estación. Empieza pasados los desvíos y se aparta de las carreteras. */
    static PowerLine of(Rail r, WorldPlan w) {
        Terrain t = w.t;
        Rail.Route o = r.route();
        java.util.Set<Road> roads = new java.util.LinkedHashSet<>();
        for (int i = 0; i < o.x().length; i += 64) roads.addAll(w.highways((int) o.x()[i], (int) o.z()[i], 80));
        return along(t, o.x(), o.z(), o.y(), Rand.at(r.seed, 3, 7) < .5 ? 1 : -1, 0, new Place() {
            @Override public double ground(double x, double z, int i) {
                double g = t.at(x, z) + r.city.shift((int) x, (int) z), y = o.y()[i];
                if (g < y - 7) return g; // la vía va sobre un viaducto
                double s = Math.max(0, Math.hypot(x - o.x()[i], z - o.z()[i]) - Rail.HW - 1) * .8;
                return Math.max(y - s, Math.min(y + s, g));
            }

            @Override public boolean free(int x, int z, int m, int i) {
                if (r.city.dist(x, z) < 1.04 || t.near(x, z) < t.sea - 1) return false;
                if (r.h.f(x, z) - m < Terminal.DEPTH + 44) return false;
                for (Road q : roads) for (int k = 0; k < q.n; k += 3) if (Math.abs(q.x[k] - x) < m + 9 && Math.abs(q.z[k] - z) < m + 9) return false;
                return true;
            }
        }, Rand.hash(r.seed, 0x7E1D, 1));
    }

    /** Tendido de una carretera entre ciudades. */
    static PowerLine of(Road r, Terrain t, City a, City b) {
        double[] y = new double[r.n];
        for (int i = 0; i < r.n; i++) y[i] = r.h2[i] / 2.0;
        return along(t, r.x, r.z, y, Rand.at(r.seed, 3, 7) < .5 ? 1 : -1, 0, new Place() {
            @Override public double ground(double x, double z, int i) {
                double g = t.at(x, z) + a.shift((int) x, (int) z) + b.shift((int) x, (int) z);
                if (r.mode[i] != City.ROAD) return g;
                double s = Math.max(0, Math.hypot(x - r.x[i], z - r.z[i]) - 5) * .8;
                return Math.max(y[i] - s, Math.min(y[i] + s, g)); // talud de la calzada
            }

            @Override public boolean free(int x, int z, int m, int i) {
                if (a.dist(x, z) < 1.14 || b.dist(x, z) < 1.14 || t.near(x, z) < t.sea - 1) return false;
                for (Lot o : r.lots) if (x + m + 1 >= o.x0 && x - m - 1 <= o.x1 && z + m + 1 >= o.z0 && z - m - 1 <= o.z1) return false;
                return true;
            }
        }, Rand.hash(r.seed, 0x7E1D, 0));
    }
}
