package com.fallencities.plan;

import static com.fallencities.plan.City.AVE;
import static com.fallencities.plan.City.ST;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * Plano de Prípiat: manzanas grandes con bloques de paneles en los bordes y patios arbolados dentro, guarderías y escuelas en los
 * patios, y junto al cruce central la plaza y, detrás, el parque de atracciones. Usa las calles, el relieve y el metro de {@link City}.
 */
final class Microrayon {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    /** Manzanas junto al centro, iguales en toda Prípiat: las dos primeras forman la plaza y la tercera, el parque. */
    private static final int[] FIRST = {64, 64, 80}, FIRST_W = {ST, ST, AVE};

    /** Edificios que salen una sola vez: {tipo, frente, fondo, plantas, distancia mínima y máxima al centro}. */
    private static final Object[][] ONCE = {
            {"pri_hospital", 64, 28, 6, .25, .8}, {"pri_pool", 48, 36, 1, .1, .5}, {"pri_school", 64, 36, 3, .1, .5},
            {"pri_cinema", 40, 36, 1, .1, .45}, {"pri_police", 32, 24, 3, .15, .6},
    };

    private final City c;
    private final Rand r;
    private final int ci, cj;

    Microrayon(City c, Rand r) { this.c = c; this.r = r; ci = City.nearest(c.xs, c.xw, c.cx); cj = City.nearest(c.zs, c.zw, c.cz); }

    /** ¿Es un edificio único, que el metro no puede quitar para abrir una boca? */
    static boolean unique(String type) { return type.startsWith("pri_") && !type.equals("pri_5") && !type.equals("pri_9"); }

    /* ---------- calles y relieve ---------- */

    static int[][] lines(Rand r, int from, int size, int c) {
        List<Integer> p = new ArrayList<>(), w = new ArrayList<>();
        p.add(c - AVE / 2); w.add(AVE);
        for (int side = 0; side < 2; side++) {
            int x = side == 0 ? c + AVE / 2 + 1 : c - AVE / 2;
            for (int k = 0, ave = r.i(1, 2); ; k++) {
                int gap = k < 3 ? FIRST[k] : r.pick(64, 80, 80, 96), q = k < 3 ? FIRST_W[k] : --ave == 0 ? AVE : ST;
                if (ave == 0) ave = 2;
                if (side == 0) { x += gap; if (x + q > from + size) break; p.add(x); w.add(q); x += q; }
                else { x -= gap + q; if (x < from) break; p.add(0, x); w.add(0, q); }
            }
        }
        return new int[][]{p.stream().mapToInt(i -> i).toArray(), w.stream().mapToInt(i -> i).toArray()};
    }

    /** Deja llano el sitio de la plaza y del parque; el relieve de alrededor se acerca poco a poco a esa altura. */
    static void level(City c) {
        double x0 = c.cx - 64, x1 = c.cx + 208, z0 = c.cz - 288, z1 = c.cz + 64, y = 0;
        int n = 0;
        for (double z = z0; z <= z1; z += 16) for (double x = x0; x <= x1; x += 16) { y += c.surf(x, z); n++; }
        y = Math.round(y / n / 3) * 3;
        for (int j = 0; j < c.gn; j++) for (int i = 0; i < c.gn; i++) {
            double x = (c.gx0 + i) * 16, z = (c.gz0 + j) * 16, d = Math.hypot(Math.max(0, Math.max(x0 - x, x - x1)), Math.max(0, Math.max(z0 - z, z - z1))) / 190;
            if (d < 1) { double f = d * d * (3 - 2 * d); c.surf[j * c.gn + i] = y * (1 - f) + c.surf[j * c.gn + i] * f; }
        }
    }

    /** Manzanas que se construyen siempre, sea como sea el terreno: la plaza, el parque y las que los rodean. */
    static List<int[]> core(int ci, int cj) {
        List<int[]> l = new ArrayList<>();
        for (int a = -1; a <= 2; a++) for (int b = -4; b <= 1; b++) l.add(new int[]{ci + a, cj + b});
        return l;
    }

    /** Contorno compacto: rellena los huecos entre barrios y quita las manzanas que cuelgan de una sola calle. */
    static void trim(City c, boolean[][] ok, double[][] avg, int ci, int cj) {
        int nx = ok.length, nz = ok[0].length;
        for (int pass = 0; pass < 6; pass++) {
            boolean fill = pass < 3;
            boolean[][] was = new boolean[nx][];
            for (int i = 0; i < nx; i++) was[i] = ok[i].clone();
            for (int i = 0; i < nx; i++) for (int j = 0; j < nz; j++) {
                int n = (i > 0 && was[i - 1][j] ? 1 : 0) + (i + 1 < nx && was[i + 1][j] ? 1 : 0) + (j > 0 && was[i][j - 1] ? 1 : 0) + (j + 1 < nz && was[i][j + 1] ? 1 : 0);
                if (fill && n >= 3 && avg[i][j] != 0 && Math.abs(avg[i][j]) < 24) ok[i][j] = true;
                if (!fill && n < 2 && (i < ci - 1 || i > ci + 2 || j < cj - 4 || j > cj + 1)) ok[i][j] = false;
            }
        }
    }

    /* ---------- plaza y parque ---------- */

    /** Une las manzanas de los dos recintos. La plaza mira al sur, a la avenida principal. */
    void squares() {
        square(cj - 2, cj - 1, Big.PLAZA, 60);
        square(cj - 3, cj - 3, Big.PARK, 61);
    }

    private void square(int j0, int j1, Big.Kind k, long salt) {
        City.Region g = new City.Region();
        g.i0 = ci; g.i1 = ci + 1; g.j0 = j0; g.j1 = j1;
        if (j0 < 0 || ci + 1 >= c.blk.length) return;
        for (int i = g.i0; i <= g.i1; i++) for (int j = j0; j <= j1; j++) if (c.blk[i][j] == null) return;
        c.shape(g);
        c.enclose(g, k, S, r.fork(salt));
    }

    /* ---------- barrios ---------- */

    void build() {
        List<City.Region> l = new ArrayList<>(c.regions());
        l.removeIf(g -> g.closed);
        for (int q = l.size() - 1; q > 0; q--) java.util.Collections.swap(l, q, r.i(q + 1));
        entrance(l);
        java.util.Set<City.Region> used = new java.util.HashSet<>();
        for (Object[] o : ONCE) once(o, l, used);
        l.sort(java.util.Comparator.comparingInt((City.Region g) -> g.i0).thenComparingInt(g -> g.j0));
        for (City.Region g : l) fill(g, r.fork(0x3000 + g.i0 * 64L + g.j0));
        for (City.Region g : l) c.lots.addAll(g.lots);
    }

    /** El cartel de la ciudad, junto a la avenida en la primera entrada donde quepa. */
    private void entrance(List<City.Region> l) {
        for (int[] e : c.gates()) {
            boolean x = e[3] != 0;
            Direction f = e[3] < 0 ? W : e[3] > 0 ? E : e[4] < 0 ? N : S;
            for (City.Region g : l) {
                boolean edge = x ? (e[3] < 0 ? g.i0 == e[5] : g.i1 == e[5] - 1) : e[4] < 0 ? g.j0 == e[6] : g.j1 == e[6] - 1;
                int n = x ? g.j0 == e[6] ? 1 : g.j1 == e[6] - 1 ? -1 : 0 : g.i0 == e[5] ? 1 : g.i1 == e[5] - 1 ? -1 : 0;
                if (edge && n != 0 && len(g, f) >= 36 && c.put(g, f, n > 0 ? 0 : len(g, f) - 36, choice("pri_sign", 36, 8, 1), r) != null) return;
            }
        }
    }

    /** Primero donde toca y, si no cabe, en cualquier manzana: ninguno puede faltar. */
    private void once(Object[] o, List<City.Region> l, java.util.Set<City.Region> used) {
        Pool.Choice k = choice((String) o[0], (int) o[1], (int) o[2], (int) o[3]);
        for (int pass = 0; pass < 3; pass++) for (City.Region g : l) {
            if (used.contains(g) || !g.lots.isEmpty() && pass < 2 || pass == 0 && (g.d < (double) o[4] || g.d > (double) o[5])) continue;
            for (Direction f : r.chance(.5) ? new Direction[]{S, E, W, N} : new Direction[]{W, N, S, E}) if (even(g, f, 0, k.w()) && c.put(g, f, 0, k, r) != null) { used.add(g); return; }
        }
    }

    private static Pool.Choice choice(String type, int w, int d, int floors) { return new Pool.Choice(type, w, d, 1, floors, floors, 0, floors * 4 + 12); }

    private static int len(City.Region g, Direction f) { return f.getAxis() == Direction.Axis.Z ? g.x1 - g.x0 + 1 : g.z1 - g.z0 + 1; }

    private static final int DEEP = 20;

    private void fill(City.Region g, Rand r) {
        int w = g.x1 - g.x0 + 1, d = g.z1 - g.z0 + 1, plan = r.i(10);
        boolean wide = w >= d;
        Direction a = wide ? N : W, b = a.getOpposite(), side = wide ? r.pick(W, E) : r.pick(N, S);
        // cerca del centro mandan los de nueve plantas; hacia fuera, los de cinco
        double tall = .85 - g.d * .75 + (Noise.n2(c.seed ^ 0x9E, g.x0 / 160., g.z0 / 160.) - .5) * .5;
        if (plan < 3 && g.lots.isEmpty()) { // torres de dieciséis con el escudo, y un bloque largo detrás
            for (int k = 0, n = Math.max(w, d) >= 80 && r.chance(.6) ? 2 : 1; k < n; k++) tower(g, k == 0 ? a : b, k == 0 ? 0 : len(g, b) - 32, r);
        }
        // guardería de barrio en una esquina, con su patio
        if (plan > 3 && r.chance(.45)) { Direction f = r.pick(a, b); int u = r.chance(.5) ? 0 : len(g, f) - 40; if (u >= 0 && even(g, f, u, 40)) c.put(g, f, u, choice("pri_garden", 40, 36, 2), r); }
        row(g, a, tall, r);
        if (plan % 3 != 1) row(g, b, tall, r);
        if (plan % 2 == 0 || plan == 7) row(g, side, tall, r);
        if (plan == 9) row(g, side.getOpposite(), tall, r);
    }

    private void tower(City.Region g, Direction f, int u, Rand r) { if (even(g, f, u, 32)) c.put(g, f, u, choice("pri_16", 32, 32, 16), r); }

    /** Un frente de bloques largos, separados entre sí por un paso al patio. */
    private void row(City.Region g, Direction f, double tall, Rand r) {
        int len = len(g, f);
        for (int u = 0; u + 32 <= len; ) {
            int w = 0;
            for (int q : r.chance(.6) ? new int[]{64, 48, 32} : new int[]{48, 64, 32}) if (c.free(g, f, u, Math.min(len - u, q + 4), DEEP + 4) && u + q <= len && even(g, f, u, q)) { w = q; break; }
            if (w == 0) { u += 4; continue; }
            boolean nine = r.chance(tall);
            c.put(g, f, u, choice(nine ? "pri_9" : "pri_5", w, DEEP, nine ? 9 : 5), r);
            u += w + r.pick(8, 12, 16);
        }
    }

    /** ¿Está la calle a la misma altura a todo lo largo de ese frente? Un bloque largo sobre una cuesta quedaría clavado o en el aire. */
    private boolean even(City.Region g, Direction f, int u, int w) {
        boolean ns = f.getAxis() == Direction.Axis.Z;
        int at = (ns ? g.x0 : g.z0) + u, y = front(g, f, at);
        for (int k = 4; k < w + 4; k += 4) if (front(g, f, at + Math.min(k, w - 1)) != y) return false;
        return true;
    }

    /** Altura de la calle de delante, en medios bloques. */
    private int front(City.Region g, Direction f, int at) {
        boolean ns = f.getAxis() == Direction.Axis.Z;
        int[] s = ns ? c.xs : c.zs, w = ns ? c.xw : c.zw;
        int k = ns ? g.i0 : g.j0;
        while (k < (ns ? g.i1 : g.j1) && at >= s[k + 1]) k++;
        return ns ? c.streetH2(false, k, f == N ? g.j0 : g.j1 + 1, Math.max(at, s[k] + w[k])) : c.streetH2(true, f == W ? g.i0 : g.i1 + 1, k, Math.max(at, s[k] + w[k]));
    }

    /* ---------- calle ---------- */

    /** Mobiliario de un tramo: farolas, muchos árboles y muy pocos coches. */
    static void street(City c, Rand r, boolean vert, int i, int j, int a, int b, int mid, boolean ave) {
        int lanes = ave ? 7 : 5;
        for (int u = a + 3, k = 0; u < b - 2; u += 6, k++) for (int s = -1; s <= 1; s += 2) {
            boolean lamp = k % 3 == (s > 0 ? 0 : 1);
            if (r.chance(lamp ? .8 : .72)) c.prop(r, lamp ? "lamp" : "pri_tree", vert, mid + s * (lanes + 1), u, 1, 1, !lamp ? N : vert ? s > 0 ? W : E : s > 0 ? N : S);
        }
        if (r.chance(.45)) c.prop(r, r.pick("bench", "trash", "bench"), vert, mid + r.pick(-1, 1) * (lanes + 2), r.i(a + 4, Math.max(a + 4, b - 4)), 1, 1, N);
        // se marcharon en autobuses: quedan pocos coches, y todos junto al bordillo
        for (int k = r.chance(.3) ? r.i(1, 2) : 0; k > 0; k--) {
            double q = r.d();
            String t = q < .8 ? "pri_car" : q < .92 ? "pri_truck" : "pri_bus";
            int l = t.equals("pri_bus") ? 11 : t.equals("pri_truck") ? 8 : 6, side = r.pick(-1, 1), across = side > 0 ? mid + lanes - 2 : mid - lanes;
            c.prop(r, t, vert, across, r.i(a + 3, Math.max(a + 3, b - l - 3)), vert ? 3 : l, vert ? l : 3, vert ? side > 0 ? N : S : side > 0 ? E : W);
        }
    }

    /** Señales de radiación en los accesos. */
    static void signs(City c, Rand r) {
        for (int[] g : c.gates()) for (int s = -1; s <= 1; s += 2) {
            int in = 6, x = g[0] - g[3] * in, z = g[1] - g[4] * in, o = s * (AVE / 2 + 1 - 2);
            c.place(r, "pri_radiation", g[3] != 0 ? x : x + o, g[3] != 0 ? z + o : z, 1, 1, g[3] > 0 ? E : g[3] < 0 ? W : g[4] > 0 ? S : N);
        }
    }
}
