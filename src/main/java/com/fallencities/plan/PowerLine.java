package com.fallencities.plan;

import com.fallencities.build.Theme;
import com.fallencities.cable.Link;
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

        /** Punto del mundo de un enganche de {@link #slots}. */
        double[] at(int[] s) { int e = lean(s[2]); return new double[]{x + (alongX ? 0 : s[0] * sign) + fx * e, g + s[1], z + (alongX ? s[0] * sign : 0) + fz * e}; }
    }

    /**
     * Cable enganchado en (x0,y0,z0). Con drop = 0 cuelga hasta (x1,y1,z1) con una flecha de sag bloques. Con drop = 1 está suelto por el
     * otro extremo y baja en curva hasta el suelo. Si x y z no cambian, cuelga a plomo.
     */
    public record Wire(double x0, double y0, double z0, double x1, double y1, double z1, double sag, int drop) {
        public double y(double t) { return drop > 0 ? y1 + (y0 - y1) * (1 - t) * (1 - t) : y0 + (y1 - y0) * t - 4 * sag * t * (1 - t); }
    }

    /** Conector generado, con los cables que salen de él. Se deduce de {@link #wires}: quien crea la línea no tiene que ponerlos. */
    public record Hook(int x, int y, int z, List<Link> links) {}

    /** Lo que quien pide la línea sabe del entorno. i = punto del recorrido más cercano. */
    public interface Place {
        /** Suelo ya terminado en (x,z), con los taludes del recorrido. */
        double ground(double x, double z, int i);

        /** ¿Cabe un apoyo de radio r en (x,z)? Debe negarse en ciudades, edificios y agua; del propio recorrido ya se ocupa la línea. */
        boolean free(int x, int z, int r, int i);

        /** ¿Está más castigada de lo normal? Entonces hay más torres torcidas y caídas, y siempre alguna en el suelo cerca del principio. */
        default boolean wreck() { return false; }

        /* Lo que sigue solo cambia en las líneas sin calzada. */
        /** Distancia entre apoyos. */
        default int step(Model m) { return m.step; }
        /** Parte de apoyos que se quieren en el suelo, partiendo de la normal. */
        default double ruin(double down) { return down; }
        /** Óxido más alto que se admite. */
        default double rust() { return .92; }
        /** Vano más largo que aún se cablea. */
        default double reach() { return 124; }
        /** ¿Pasa el cable sin atravesar nada (carreteras, puentes)? */
        default boolean clears(Wire w) { return true; }
    }

    public final List<Support> supports = new ArrayList<>();
    public final List<Wire> wires = new ArrayList<>();
    private final Map<Long, List<Support>> sup = new HashMap<>();
    private final Map<Long, List<Hook>> hoo = new HashMap<>();

    private PowerLine() {}

    public List<Support> supportsAt(int cx, int cz) { return sup.getOrDefault(Memo.key(cx, cz), List.of()); }

    public List<Hook> hooksAt(int cx, int cz) { return hoo.getOrDefault(Memo.key(cx, cz), List.of()); }

    /** Puntos {lateral, altura, altura de la pieza que los sujeta} de los que cuelga cada cable: siempre pegados a un aislador o al cuerno. */
    public static int[][] slots(Model m, int h) {
        return switch (m) {
            case LATTICE -> new int[][]{{-7, h - 18, h - 15}, {7, h - 18, h - 15}, {-6, h - 13, h - 10}, {6, h - 13, h - 10}, {-5, h - 8, h - 5}, {5, h - 8, h - 5}, {0, h + 2, h + 1}};
            case H -> new int[][]{{-4, h - 4, h - 1}, {0, h - 4, h - 1}, {4, h - 4, h - 1}};
            case POLE -> new int[][]{{-2, h + 1, h - 1}, {0, h + 2, h}, {2, h + 1, h - 1}};
        };
    }

    /** Sitios libres encima de la cruceta, para otra línea que acaba en este apoyo sin tocar sus aisladores. */
    static int[][] taps(Model m, int h) {
        return switch (m) {
            case LATTICE -> new int[][]{{-7, h - 14, h - 15}, {7, h - 14, h - 15}, {-6, h - 9, h - 10}};
            case H -> new int[][]{{-5, h, h - 1}, {1, h, h - 1}, {5, h, h - 1}};
            case POLE -> new int[][]{{-1, h, h - 1}, {1, h, h - 1}};
        };
    }

    /**
     * Reparte el tendido junto a un recorrido.
     *
     * @param x,z   puntos del recorrido, a un bloque más o menos uno de otro
     * @param y     altura de la calzada o de la vía en cada punto, en bloques
     * @param side  1 o -1: a qué lado va (izquierda o derecha según se avanza)
     * @param extra bloques de más entre el recorrido y los apoyos (0 basta para una vía de medio ancho 5; una carretera pide 2)
     * @param place suelo y obstáculos
     * @param seed  semilla propia de la línea
     */
    public static PowerLine along(Terrain t, float[] x, float[] z, double[] y, int side, int extra, Place place, long seed) {
        return new PowerLine().fill(t, x, z, y, side, extra, place, seed);
    }

    /**
     * Línea de alta tensión campo a través, sin calzada al lado: las torres van sobre el propio recorrido.
     *
     * @param from tramos de tres cables antes de la primera torre ({x,y,z} de cada enganche), del último de los cuales sale el tendido
     * @param to   enganches en los que acaba, o null si se pierde en el campo
     */
    public static PowerLine solo(Terrain t, float[] x, float[] z, Place place, long seed, double[][][] from, double[][] to) {
        PowerLine l = new PowerLine();
        for (int k = 0; k + 1 < from.length; k++) for (int c = 0; c < from[k].length; c++) { double[] a = from[k][c], b = from[k + 1][c]; l.wires.add(new Wire(a[0], a[1], a[2], b[0], b[1], b[2], 1, 0)); }
        l.fill(t, x, z, null, 1, -Model.LATTICE.off, place, seed);
        if (l.supports.isEmpty()) { // tan cerca que no hacen falta torres
            double[][] a = from[from.length - 1];
            if (to != null) for (int k = 0; k < Math.min(a.length, to.length); k++) { double d = Math.hypot(a[k][0] - to[k][0], a[k][2] - to[k][2]); if (d < 150) l.wires.add(new Wire(a[k][0], a[k][1], a[k][2], to[k][0], to[k][1], to[k][2], d * .05, 0)); }
            l.index();
            return l;
        }
        l.link(t, from[from.length - 1], l.supports.get(0));
        if (to != null) l.link(t, to, l.supports.get(l.supports.size() - 1));
        l.index();
        return l;
    }

    /**
     * Un trozo de una línea muy larga, del punto i0 al i1 del recorrido. first y last son los apoyos de las juntas, que ven igual los dos
     * trozos que las comparten: first es de este trozo y last, del siguiente. from y to, enganches donde empieza o acaba, o null.
     */
    static PowerLine piece(Terrain t, float[] x, float[] z, int i0, int i1, Support first, Support last, Place place, long seed, double[][] from, double[][] to) {
        PowerLine l = new PowerLine();
        Rand r = new Rand(seed);
        Support prev = first;
        int pi = i0, step = place.step(Model.LATTICE);
        if (first != null) l.supports.add(first);
        for (int i = first == null ? i0 + 12 : i0 + step; i < i1 - (last == null ? 8 : step / 2); ) {
            Support s = l.pylon(t, x, z, i, place, seed, r);
            int at = s == null ? i : l.pylonAt;
            if (s != null) {
                l.supports.add(s);
                if (prev != null && Math.hypot(s.x - prev.x, s.z - prev.z) < place.reach()) l.span(t, x, z, null, prev, s, pi, at, 0, place, r.fork(at * 31L + 7));
                prev = s; pi = at;
            }
            i = s == null ? i + 14 : Math.max(at, i) + step + r.i(-2, 3);
        }
        if (last != null && prev != null && Math.hypot(last.x - prev.x, last.z - prev.z) < place.reach() * 1.3) l.span(t, x, z, null, prev, last, pi, i1, 0, place, r.fork(i1 * 31L + 7));
        if (!l.supports.isEmpty()) {
            if (from != null) l.link(t, from, l.supports.get(0));
            if (to != null) l.link(t, to, last != null ? last : l.supports.get(l.supports.size() - 1));
        }
        l.index();
        return l;
    }

    /** Punto del recorrido en que ha quedado el último apoyo de {@link #pylon}. Solo se usa dentro del hilo que construye este trozo. */
    private int pylonAt;

    /** El apoyo más cercano al punto i que quepa: primero a lo largo, luego apartándose del eje. */
    private Support pylon(Terrain t, float[] x, float[] z, int i, Place place, long seed, Rand r) {
        for (int k = 0; k < 21; k++) {
            int at = i + (k % 7 + 1) / 2 * (k % 2 == 0 ? 4 : -4);
            if (at <= 8 || at >= x.length - 8) continue;
            Support s = support(t, true, false, x, z, 1, -Model.LATTICE.off + (k / 7 + 1) / 2 * (k / 7 % 2 == 0 ? 18 : -18), place, seed, r.fork(at), at, Model.LATTICE, false);
            if (s != null) { pylonAt = at; return s; }
        }
        return null;
    }

    /** El apoyo en pie de una junta entre dos trozos, o null si no cabe ninguno. */
    static Support joint(Terrain t, float[] x, float[] z, int i, Place place, long seed) {
        Rand r = new Rand(seed);
        for (int k = 0; k < 63; k++) {
            int at = i + (k % 9 + 1) / 2 * (k % 2 == 0 ? 6 : -6);
            if (at <= 8 || at >= x.length - 8) continue;
            Support s = support(t, true, true, x, z, 1, -Model.LATTICE.off + (k / 9 + 1) / 2 * (k / 9 % 2 == 0 ? 18 : -18), place, seed, r.fork(at), at, Model.LATTICE, false);
            if (s != null && s.stands()) return s;
        }
        return null;
    }

    /** Une cada enganche suelto con el aislador más cercano de su altura, si no hay demasiada distancia ni un monte en medio. */
    private void link(Terrain t, double[][] p, Support s) {
        if (!s.stands()) return;
        int[][] q = slots(s.model, s.h);
        for (int k = 0; k < Math.min(p.length, q.length / 2); k++) {
            double[] a = p[k], b = null;
            boolean ok = false;
            // cuesta arriba, el cable va más tenso o a un brazo más alto, para no rozar la ladera
            for (int j = k; j < q.length / 2 && !ok; j++) {
                double[] c = s.at(q[2 * j]), d = s.at(q[2 * j + 1]);
                if (Math.hypot(a[0] - d[0], a[2] - d[2]) < Math.hypot(a[0] - c[0], a[2] - c[2])) c = d;
                if (b == null) b = c;
                double len = Math.hypot(a[0] - c[0], a[2] - c[2]);
                for (double sag = .05; len <= 150 && sag > .005 && !ok; sag /= 2.2) {
                    Wire w = new Wire(a[0], a[1], a[2], c[0], c[1], c[2], len * sag, 0);
                    ok = true;
                    for (int i = 2; i < 10 && ok; i++) { double f = i / 10.0; ok = t.at(a[0] + (c[0] - a[0]) * f, a[2] + (c[2] - a[2]) * f) + 1 < w.y(f); }
                    if (ok) wires.add(w);
                }
            }
            if (ok) continue;
            // con el monte en medio, cortado: de cada extremo cuelga su trozo
            wires.add(new Wire(a[0], a[1], a[2], a[0], a[1] - 3 - k * 2, a[2], 0, 0));
            wires.add(new Wire(b[0], b[1], b[2], b[0], b[1] - 5 - k * 3, b[2], 0, 0));
        }
    }

    /** y = null: sin calzada. */
    private PowerLine fill(Terrain t, float[] x, float[] z, double[] y, int side, int extra, Place place, long seed) {
        PowerLine l = this;
        Rand r = new Rand(seed);
        int n = x.length;
        Support prev = null;
        int pi = 0;
        boolean solo = y == null, down = false;
        for (int i = solo ? 12 : 24; i < n - (solo ? 8 : 24); ) {
            // el tipo de línea se mantiene durante un buen trecho
            double kind = Noise.n2(seed ^ 0x11, i / 620.0, .5);
            Model m = solo || kind < .54 ? Model.LATTICE : kind < .72 ? Model.H : Model.POLE;
            Support s = null;
            int at = i;
            for (int k = 0; k < (place.wreck() ? 35 : 7) && s == null; k++) { at = i + (k % 7 + 1) / 2 * (k % 2 == 0 ? 4 : -4); if (at > 8 && at < n - 8) s = support(t, solo, prev == null, x, z, side, extra + (k / 7 + 1) / 2 * (k / 7 % 2 == 0 ? 14 : -14), place, seed, r.fork(at), at, m, place.wreck() && !down && l.supports.size() >= 1 + (int) (seed & 1)); }
            if (s != null) {
                l.supports.add(s);
                down |= !s.stands();
                if (prev != null && prev.model == s.model && at > pi && Math.hypot(s.x - prev.x, s.z - prev.z) < (solo ? 124 : m.step * 1.75)) l.span(t, x, z, y, prev, s, pi, at, extra, place, r.fork(at * 31L + 7));
                prev = s; pi = at;
            }
            i = solo && s == null ? i + 14 : Math.max(at, i) + m.step + r.i(-2, 3);
        }
        if (!solo) l.index();
        return l;
    }

    private static Support support(Terrain t, boolean solo, boolean first, float[] x, float[] z, int side, int extra, Place place, long seed, Rand r, int i, Model m, boolean fell) {
        double tx = x[i + 5] - x[i - 5], tz = z[i + 5] - z[i - 5], q = Math.hypot(tx, tz), off = m.off + extra + r.d(0, 1.5);
        int px = (int) Math.round(x[i] - tz / q * off * side), pz = (int) Math.round(z[i] + tx / q * off * side);
        // en la parte de dentro de una curva el recorrido puede volver a acercarse
        for (int k = Math.max(0, i - 140); k < Math.min(x.length, i + 140); k += 2) if (Math.hypot(x[k] - px, z[k] - pz) < m.off + extra - 1.5 && !place.wreck()) return null;
        if (!place.free(px, pz, m.pad, i)) return null;
        double g = place.ground(px, pz, i), lo = g, hi = g;
        for (int k = 0; k < 4; k++) { double v = place.ground(px + (k - 1) % 2 * m.pad, pz + (k - 2) % 2 * m.pad, i); lo = Math.min(lo, v); hi = Math.max(hi, v); }
        if (hi - lo > (solo ? 11 : 7) || lo < t.sea - 1) return null;
        boolean alongX = Math.abs(tx) > Math.abs(tz);
        int sign = alongX ? tx > 0 ? 1 : -1 : tz > 0 ? -1 : 1;
        // hay tramos enteros derribados y otros casi intactos
        double bad = Noise.fbm(seed ^ 0x22, i / 210.0, 2.5), down = solo ? Math.max(.05, Math.min(.5, (bad - .48) * 2)) : Math.max(.07, Math.min(.8, (bad - .4) * 2.4)), u = first && solo ? 1 : r.d();
        if (place.wreck()) down = Math.max(.07, Math.min(.22, down)); // abandonada, pero la mayoría sigue en pie
        if (solo) down = place.ruin(down);
        if (fell) u = 0;
        State st = u < down ? r.chance(.62) ? State.FALLEN : State.SNAPPED : u < down + (place.wreck() ? .2 : .16) ? State.LEAN : State.UP;
        int fx = 0, fz = 0, h = switch (m) { case LATTICE -> r.i(33, 38); case H -> r.i(14, 16); case POLE -> r.i(10, 12); };
        if (st == State.LEAN) { // siempre hacia fuera del recorrido
            if (alongX) fz = pz > z[i] ? 1 : -1; else fx = px > x[i] ? 1 : -1;
        } else if (st != State.UP) { // cae siguiendo la línea, hacia donde el suelo sea más llano
            int d = 0; double best = 1e9;
            for (int k = -1; k <= 1; k += 2) {
                double w = Math.abs(place.ground(px + (alongX ? k * h : 0), pz + (alongX ? 0 : k * h), i) - g) + r.d(0, 3);
                boolean ok = true;
                for (int c = 8; c <= h + 7 && ok; c += 8) ok = place.free(px + (alongX ? k * c : 0), pz + (alongX ? 0 : k * c), m.pad, i);
                for (int c = 4; c <= h && ok && !solo; c += 4) for (int j = Math.max(0, i - 60); j < Math.min(x.length, i + 60) && ok; j += 2) ok = Math.hypot(x[j] - px - (alongX ? k * c : 0), z[j] - pz - (alongX ? 0 : k * c)) > (m == Model.LATTICE ? 13 : m.off - 1) + extra;
                if (ok && w < best) { best = w; d = k; }
            }
            if (d == 0 || best > h * .7) st = State.UP; else if (alongX) fx = d; else fz = d;
        }
        Theme th = Terrain.theme(t.biome(px, (int) g, pz));
        double rust = Math.max(.08, Math.min(solo ? place.rust() : .92, bad * .9 + r.d(-.25, .25)));
        return new Support(px, pz, (int) Math.round(g), h, m, st, alongX, sign, fx, fz, (int) (h * r.d(.3, .5)), rust, r.chance(Math.min(.6, .3 * th.green)), r.next());
    }

    /** Cables entre dos apoyos seguidos: enteros, colgando de un extremo o caídos. */
    private void span(Terrain t, float[] x, float[] z, double[] y, Support a, Support b, int ia, int ib, int extra, Place place, Rand r) {
        int[][] sa = slots(a.model, a.h), sb = slots(b.model, b.h);
        double len = Math.hypot(a.x - b.x, a.z - b.z), sag = len * r.d(.07, .1), rot = Math.max(a.rust, b.rust);
        boolean up = a.stands(), on = b.stands();
        for (int k = 0; k < sa.length; k++) {
            double[] p = a.at(sa[k]), q = b.at(sb[k]);
            double u = r.d();
            Rand o = r.fork(k);
            if (up && on && u < 1.12 - rot * .75) {
                // campo a través se tensa más si hace falta para salvar una loma o una carretera
                for (double f = 1; f > .1; f = y == null ? f * .4 : 0) {
                    Wire w = new Wire(p[0], p[1], p[2], q[0], q[1], q[2], sag * f * (1 + (k & 1) * .12), 0);
                    if (clear(w, t, x, z, y, ia, ib, 6.5 + extra) && (y != null || place.clears(w))) { wires.add(w); break; }
                }
                continue;
            }
            for (int e = 0; e < 2; e++) {
                double[] c = e == 0 ? p : q, d = e == 0 ? q : p;
                if (!(e == 0 ? up : on) || o.chance(.2)) continue;
                double f = o.d(.3, .62), x1 = c[0] + (d[0] - c[0]) * f, z1 = c[2] + (d[2] - c[2]) * f;
                if (o.chance(.3) && place.free((int) x1, (int) z1, 3, e == 0 ? ia : ib) && place.free((int) (c[0] + x1) / 2, (int) (c[2] + z1) / 2, 2, e == 0 ? ia : ib)) { // cae en curva y acaba tendido por el suelo
                    wires.add(new Wire(c[0], c[1], c[2], x1, t.at(x1, z1) - 3, z1, 0, 1));
                } else wires.add(new Wire(c[0], c[1], c[2], c[0], c[1] - (o.chance(.3) ? 60 : o.i(3, 11)), c[2], 0, 0)); // a plomo
            }
        }
    }

    /** Ni roza el terreno ni cruza la calzada o un puente a poca altura. */
    private static boolean clear(Wire w, Terrain t, float[] x, float[] z, double[] y, int ia, int ib, double wide) {
        for (int k = 1; k < 10; k++) { double f = k / 10.0; if (t.at(w.x0 + (w.x1 - w.x0) * f, w.z0 + (w.z1 - w.z0) * f) + 3 > w.y(f)) return false; }
        if (y == null) return true;
        double dx = w.x1 - w.x0, dz = w.z1 - w.z0, q = dx * dx + dz * dz;
        for (int i = ia; i <= ib; i += 2) {
            double f = ((x[i] - w.x0) * dx + (z[i] - w.z0) * dz) / q;
            if (f < 0 || f > 1 || Math.hypot(w.x0 + dx * f - x[i], w.z0 + dz * f - z[i]) > wide) continue;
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
        Map<Long, Hook> at = new HashMap<>();
        for (Wire w : wires) {
            int x = (int) Math.round(w.x0), y = (int) Math.round(w.y0), z = (int) Math.round(w.z0), dx = (int) Math.round(w.x1) - x, dy = (int) Math.round(w.y1) - y, dz = (int) Math.round(w.z1) - z;
            if (dx == 0 && dy == 0 && dz == 0) continue;
            Link k = new Link(dx, dy, dz, (int) (w.sag * 100), w.drop == 0 && dx == 0 && dz == 0 ? Link.PLUMB : w.drop > 0 ? Link.LOOSE : Link.WHOLE);
            hook(at, x, y, z, k);
            if (k.kind() == Link.WHOLE) hook(at, x + dx, y + dy, z + dz, k.back());
        }
    }

    private void hook(Map<Long, Hook> at, int x, int y, int z, Link k) {
        at.computeIfAbsent(net.minecraft.core.BlockPos.asLong(x, y, z), q -> { Hook h = new Hook(x, y, z, new ArrayList<>(2)); hoo.computeIfAbsent(Memo.key(x >> 4, z >> 4), c -> new ArrayList<>(4)).add(h); return h; }).links.add(k);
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
                if (w.tokyo() != null && w.tokyo().near(x, z, 40)) return false;
                if (r.city.dist(x, z) < 1.04 || t.near(x, z) < t.sea - 1) return false;
                if (r.h.f(x, z) - m < Terminal.DEPTH + 44) return false;
                if (t.at(x, z) + r.city.shift(x, z) > o.y()[i] + 9) return false; // la vía va por un túnel
                for (Road q : roads) for (int k = 0; k < q.n; k += 3) if (Math.abs(q.x[k] - x) < m + 11 && Math.abs(q.z[k] - z) < m + 11) return false;
                return true;
            }
        }, Rand.hash(r.seed, 0x7E1D, 1));
    }

    /** Tendido de una carretera entre ciudades; b es null en la que acaba en un puente gigante. */
    static PowerLine of(Road r, WorldPlan w, City a, City b) {
        Terrain t = w.t;
        double[] y = new double[r.n];
        for (int i = 0; i < r.n; i++) y[i] = r.h2[i] / 2.0;
        return along(t, r.x, r.z, y, Rand.at(r.seed, 3, 7) < .5 ? 1 : -1, 2, new Place() {
            @Override public double ground(double x, double z, int i) {
                double g = t.at(x, z) + a.shift((int) x, (int) z) + (b == null ? 0 : b.shift((int) x, (int) z));
                if (r.mode[i] != City.ROAD) return g;
                double s = Math.max(0, Math.hypot(x - r.x[i], z - r.z[i]) - Road.HW) * .8;
                return Math.max(y[i] - s, Math.min(y[i] + s, g)); // talud de la calzada
            }

            @Override public boolean free(int x, int z, int m, int i) {
                if (w.tokyo() != null && w.tokyo().near(x, z, 40)) return false;
                if (a.dist(x, z) < 1.14 || b != null && b.dist(x, z) < 1.14 || t.near(x, z) < t.sea - 1) return false;
                for (Lot o : r.lots) if (x + m + 1 >= o.x0 && x - m - 1 <= o.x1 && z + m + 1 >= o.z0 && z - m - 1 <= o.z1) return false;
                return !w.railBlocks(x, z, m) && !t.wetBase(x, z, m); // ni en un río
            }
        }, Rand.hash(r.seed, 0x7E1D, 0));
    }
}
