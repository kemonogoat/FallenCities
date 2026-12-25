package com.fallencities.build;

import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Montañas rusas del parque de diversiones. La vía es una curva en el espacio, cerrada y muestreada cada {@link #STEP} bloques: cada muestra lleva posición, avance y
 * «arriba» del vagón, así que rectas, peraltes, looping y tirabuzón se dibujan igual. De ella salen carriles, traviesas, larguero, soportes, trenes y tramos caídos.
 * Las medidas son del volumen; la capa {@link #G} es el suelo.
 */
public final class ParkCoaster {
    /** Medidas de la grande y de la pequeña. La estación queda en el frente de la grande y en el fondo de la pequeña. */
    public static final int BIG_W = 200, BIG_D = 54, SMALL_W = 72, SMALL_D = 44;
    static final int G = 1;
    private static final double STEP = .2;
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;

    /** Muestra de la vía: posición, avance, arriba y lado. */
    private record P(double[] p, double[] t, double[] u, double[] l) {}

    private final Vox v;
    private final Rand r;
    private final long s;
    private final Theme th;
    private final Rooms m;
    private final List<double[]> raw = new ArrayList<>();
    private final List<P> way = new ArrayList<>();
    /** Por donde pasa el tren, y otros sitios que un soporte no puede pisar. */
    private boolean[] busy;
    private double[] at, dir, up = {0, 1, 0};
    private final B.Mix rail, spine, tie, post;

    private ParkCoaster(long seed, Theme th, int w, int h, int d, String color, String second) {
        v = new Vox(w, G + h, d, G); r = new Rand(seed); s = r.next(); this.th = th; m = new Rooms(v, r.fork(3));
        rail = B.mix(color + "_concrete*14," + color + "_terracotta"); spine = B.mix(second + "_concrete*9," + second + "_terracotta*2"); tie = B.mix(second + "_terracotta*3," + second + "_concrete*3,brown_terracotta");
        post = B.mix("white_concrete*30,light_gray_concrete*2,white_terracotta");
    }

    /** Para mirarlas sueltas: semilla par, la grande; impar, la pequeña. */
    public static Vox make(long seed, Theme th) { return seed % 2 == 0 ? big(seed, th) : small(seed, th); }

    /* ---------- trazado ---------- */

    private static double[] unit(double x, double y, double z) { double q = Math.max(1e-9, Math.sqrt(x * x + y * y + z * z)); return new double[]{x / q, y / q, z / q}; }

    private static double[] cross(double[] a, double[] b) { return unit(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]); }

    private void from(double x, double y, double z, double dx) { at = new double[]{x, y, z}; dir = new double[]{dx, 0, 0}; }

    private void put(double x, double y, double z, double ux, double uy, double uz) { raw.add(new double[]{x, y, z, ux, uy, uz}); }

    /** Curva hasta ese punto, al que llega con la dirección dada. bank = cuánto se tumba hacia dentro a mitad de camino. */
    private void to(double x, double y, double z, double dx, double dy, double dz, double bank) {
        double[] d = unit(dx, dy, dz), a = at, b = {x, y, z};
        double len = Math.sqrt(Math.pow(x - a[0], 2) + Math.pow(y - a[1], 2) + Math.pow(z - a[2], 2));
        double turn = Math.acos(Math.max(-1, Math.min(1, dir[0] * d[0] + dir[1] * d[1] + dir[2] * d[2]))), k = len / Math.pow(Math.cos(turn / 4), 2); // con esto, media vuelta sale redonda
        double side = Math.signum(dir[0] * d[2] - dir[2] * d[0]);
        if (side == 0 && turn > 3) side = Math.signum((z - a[2]) * dir[0]);
        int n = (int) Math.ceil(k * 1.3 / STEP);
        for (int i = 0; i < n; i++) {
            double t = (double) i / n, t2 = t * t, t3 = t2 * t, h0 = 2 * t3 - 3 * t2 + 1, h1 = t3 - 2 * t2 + t, h2 = 3 * t2 - 2 * t3, h3 = t3 - t2;
            double[] q = new double[3], g = new double[3];
            for (int c = 0; c < 3; c++) { q[c] = h0 * a[c] + h1 * k * dir[c] + h2 * b[c] + h3 * k * d[c]; g[c] = (6 * t2 - 6 * t) * a[c] + (3 * t2 - 4 * t + 1) * k * dir[c] + (6 * t - 6 * t2) * b[c] + (3 * t2 - 2 * t) * k * d[c]; }
            double[] in = unit(-g[2] * side, 0, g[0] * side);
            double w = bank * Math.sin(Math.PI * t);
            put(q[0], q[1], q[2], in[0] * w, 1, in[2] * w);
        }
        at = b; dir = d;
    }

    /** Vuelta completa en vertical, de radio rad; sale shift bloques más allá en z. */
    private void loop(double rad, double shift) {
        int n = (int) (2 * Math.PI * rad / STEP);
        for (int i = 0; i < n; i++) {
            double t = (double) i / n, a = t * 2 * Math.PI, e = t * t * (3 - 2 * t);
            put(at[0] + dir[0] * rad * Math.sin(a), at[1] + rad * (1 - Math.cos(a)), at[2] + shift * e, -dir[0] * Math.sin(a), Math.cos(a), 0);
        }
        at = new double[]{at[0], at[1], at[2] + shift};
    }

    /** Tirabuzón a lo largo de x: la vía da vueltas alrededor de un eje a rad por encima. */
    private void corkscrew(double rad, double len, int turns) {
        int n = (int) (Math.hypot(len, 2 * Math.PI * rad * turns) * 1.2 / STEP); double e = .15;
        for (int i = 0; i < n; i++) {
            double t = (double) i / n, q = t < e ? t * t / (2 * e) : t > 1 - e ? 1 - e - (1 - t) * (1 - t) / (2 * e) : t - e / 2, a = q / (1 - e) * 2 * Math.PI * turns; // entra y sale de frente
            put(at[0] + dir[0] * len * t, at[1] + rad * (1 - Math.cos(a)), at[2] + rad * Math.sin(a), 0, Math.cos(a), -Math.sin(a));
        }
        at = new double[]{at[0] + dir[0] * len, at[1], at[2]};
    }

    /** Cierra la curva y calcula en cada muestra el avance, el lado y el arriba perpendicular. */
    private void close() {
        int n = raw.size();
        for (int i = 0; i < n; i++) {
            double[] a = raw.get((i + n - 2) % n), b = raw.get((i + 2) % n), c = raw.get(i), t = unit(b[0] - a[0], b[1] - a[1], b[2] - a[2]), l = cross(t, new double[]{c[3], c[4], c[5]}), u = cross(l, t);
            way.add(new P(new double[]{c[0], c[1], c[2]}, t, u, l));
        }
        busy = new boolean[v.sx * v.sy * v.sz];
        for (int i = 0; i < n; i += 2) for (double a = -2; a <= 2; a += .5) for (double h = 0; h <= 3; h += .5) mark(way.get(i), a, h);
    }

    private static int[] cell(P q, double side, double high) { return new int[]{(int) Math.round(q.p[0] + q.l[0] * side + q.u[0] * high), G + (int) Math.round(q.p[1] + q.l[1] * side + q.u[1] * high), (int) Math.round(q.p[2] + q.l[2] * side + q.u[2] * high)}; }

    private void mark(P q, double side, double high) { int[] c = cell(q, side, high); if (v.in(c[0], c[1], c[2])) busy[v.i(c[0], c[1], c[2])] = true; }

    private void keep(int x0, int y0, int z0, int x1, int y1, int z1) { for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) if (v.in(x, y, z)) busy[v.i(x, y, z)] = true; }

    /** Primera muestra cuya x pasa por ahí, buscando desde el índice dado. */
    private int find(int i, double x) { for (int k = i; k < i + way.size() - 1; k++) { double a = way.get(k % way.size()).p[0] - x, b = way.get((k + 1) % way.size()).p[0] - x; if (a * b <= 0) return k % way.size(); } return i; }

    /* ---------- dibujo ---------- */

    /** gaps = tramos caídos, como parejas de primera y última muestra; chain = tramo de subida, con cadena en el centro. */
    private void track(int[][] gaps, int c0, int c1) {
        double run = 0;
        for (int i = 0; i < way.size(); i++) {
            P q = way.get(i);
            double[] o = way.get((i + 1) % way.size()).p;
            double was = run; run += Math.sqrt(Math.pow(o[0] - q.p[0], 2) + Math.pow(o[1] - q.p[1], 2) + Math.pow(o[2] - q.p[2], 2));
            int off = 0; // en la punta rota falta antes un carril que el otro
            for (int[] g : gaps) { if (i >= g[0] && i <= g[1]) off = 3; else if (i > g[0] - 9 && i < g[0]) off = 1; else if (i > g[1] && i < g[1] + 13) off = 2; }
            if (off == 3) continue;
            if (off != 1) one(cell(q, 1.2, 0), rail);
            if (off != 2) one(cell(q, -1.2, 0), rail);
            boolean chain = i >= c0 && i < c1;
            if (q.p[1] > 2.2 || q.u[1] < .8) one(cell(q, 0, -1), spine);
            if ((int) (was / 2) != (int) (run / 2)) for (double a = -.8; a <= .8; a += .4) one(cell(q, a, 0), tie);
            else if (chain) one(cell(q, 0, 0), B.mix("polished_blackstone"));
        }
    }

    private void one(int[] c, B.Mix b) { if (v.empty(c[0], c[1], c[2])) v.set(c[0], c[1], c[2], b.at(s, c[0], c[1], c[2])); }

    /** Soportes: dos patas abiertas bajo la vía; donde va boca abajo, un puente por encima con las patas a los lados. */
    private void supports(int[][] gaps, double every) {
        double run = every * .7;
        for (int i = 0; i < way.size(); i++) {
            P q = way.get(i); double[] o = way.get((i + 1) % way.size()).p;
            run += Math.sqrt(Math.pow(o[0] - q.p[0], 2) + Math.pow(o[1] - q.p[1], 2) + Math.pow(o[2] - q.p[2], 2));
            if (run < every || q.p[1] < 4) continue;
            boolean in = false; for (int[] g : gaps) in |= i > g[0] - 6 && i < g[1] + 6;
            if (in) continue;
            double[] l = unit(-q.t[2], 0, q.t[0]); // de lado y horizontal
            if (Math.hypot(q.t[0], q.t[2]) < .25) l = unit(q.l[0], 0, q.l[2]);
            double y = q.p[1]; int[] a = cell(q, 0, -2); int legs = 0;
            boolean over = q.u[1] < -.2;
            for (int k = -1; k <= 1; k += 2) {
                double x0 = a[0] + (over ? l[0] * 4 * k : 0), z0 = a[2] + (over ? l[2] * 4 * k : 0);
                for (double f : new double[]{.2, .3, .1, .42, .02}) {
                    double w = (a[1] - G) * f + (over ? 0 : .6);
                    if (!leg(x0, a[1], z0, x0 + l[0] * w * k, z0 + l[2] * w * k)) continue;
                    if (over) line(a[0], a[1], a[2], x0, a[1], z0, false);
                    legs++; break;
                }
                if (y < 8 && legs == 1) break; // en lo bajo basta una
            }
            if (legs > 0) { run = 0; if (!over) one(a, post); }
        }
    }

    /** Pata del punto alto al suelo, si no estorba. */
    private boolean leg(double x0, double y0, double z0, double x1, double z1) {
        if (x1 < 1 || z1 < 1 || x1 > v.sx - 2 || z1 > v.sz - 2 || !line(x0, y0, z0, x1, G, z1, true)) return false;
        line(x0, y0, z0, x1, G, z1, false);
        int x = (int) Math.round(x1), z = (int) Math.round(z1);
        for (int a = -1; a <= 1; a++) for (int c = -1; c <= 1; c++) { v.set(x + a, G, z + c, "smooth_stone"); if (v.empty(x + a, G + 1, z + c) && y0 > 18 && Math.abs(a) + Math.abs(c) < 2) v.set(x + a, G + 1, z + c, "light_gray_concrete"); }
        return true;
    }

    /** Barra recta. test = solo mira si pasa sin tocar el hueco del tren. */
    private boolean line(double x0, double y0, double z0, double x1, double y1, double z1, boolean test) {
        int n = (int) Math.ceil(Math.max(Math.abs(y1 - y0), Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0)))) * 2;
        for (int k = 0; k <= n; k++) {
            int x = (int) Math.round(x0 + (x1 - x0) * k / n), y = (int) Math.round(y0 + (y1 - y0) * k / n), z = (int) Math.round(z0 + (z1 - z0) * k / n);
            if (test) { if (!v.in(x, y, z) || busy[v.i(x, y, z)]) return false; }
            else if (v.empty(x, y, z)) v.set(x, y, z, post.at(s, x, y, z));
        }
        return true;
    }

    /** Tren sobre la vía: n vagones hacia atrás desde esa muestra. */
    private void train(int i, int cars, String color) {
        B.Mix body = B.mix(color + "_concrete*5," + color + "_terracotta");
        for (int c = 0; c < cars; c++) for (int k = 0; k < 15; k++) {
            P q = way.get(Math.floorMod(i - c * 20 - k, way.size()));
            for (double a = -1; a <= 1; a += .5) {
                put(cell(q, a, 1), body.at(s, c, k, 0));
                boolean nose = c == 0 && k < 5, back = k > 11;
                if (nose && Math.abs(a) < .8) put(cell(q, a, 2), B.s(color + "_concrete"));
                else if (!nose && Math.abs(a) > .8) put(cell(q, a, 2), B.s("gray_concrete"));
                else if (back) { put(cell(q, a, 2), B.s("black_concrete")); put(cell(q, a, 3), B.s("black_concrete")); }
            }
        }
    }

    private void put(int[] c, BlockState b) { v.set(c[0], c[1], c[2], b); }

    /** Lo que cayó de un tramo roto: trozos de carril torcidos y un vagón de lado. */
    private void debris(int[] g, boolean car, String color) {
        P a = way.get(g[0]), b = way.get(g[1]);
        double x = (a.p[0] + b.p[0]) / 2, z = (a.p[2] + b.p[2]) / 2;
        for (int k = 0; k < 7; k++) {
            double q = r.d(0, Math.PI * 2), px = x + r.d(-6, 6), pz = z + r.d(-4, 4); int n = r.i(3, 7);
            for (int j = 0; j < n; j++) { int cx = (int) Math.round(px + Math.cos(q) * j), cz = (int) Math.round(pz + Math.sin(q) * j), y = G + 1 + (k % 3 == 0 ? j / 2 : 0); if (v.in(cx, y, cz) && !busy[v.i(cx, y, cz)]) { if (y > G + 1 && v.empty(cx, y - 1, cz)) v.set(cx, y - 1, cz, tie.at(s, cx, y - 1, cz)); v.set(cx, y, cz, (k % 2 == 0 ? rail : spine).at(s, cx, y, cz)); } }
        }
        if (!car) return;
        int cx = (int) x + 3, cz = (int) z - 2;
        v.fill(cx, G + 1, cz, cx + 3, G + 1, cz + 2, color + "_concrete"); v.fill(cx, G + 2, cz + 2, cx + 3, G + 3, cz + 2, B.mix(color + "_concrete*4," + color + "_terracotta"), s);
        v.set(cx, G + 2, cz + 1, "black_concrete"); v.set(cx + 3, G + 2, cz + 1, "black_concrete"); m.loot(cx + 1, G + 2, cz + 1, "theme_park", N);
    }

    /** Estación: andenes a los dos lados de la vía, techo sobre postes, cuadro de mandos y la escalera por el lado open. */
    private void station(int x0, int x1, int z, int y, Direction open, String color) {
        int o = open.getStepZ(), f = G + y; B.Mix roof = B.mix(color + "_concrete*8," + color + "_terracotta*2");
        for (int k = -1; k <= 1; k += 2) {
            int za = Math.min(z + 2 * k, z + 4 * k), zb = Math.max(z + 2 * k, z + 4 * k);
            v.fill(x0, G, za, x1, f - 1, zb, "light_gray_concrete"); v.fill(x0, f, za, x1, f, zb, B.mix("spruce_planks*6,stripped_spruce_log[axis=x],dark_oak_planks"), s ^ 3);
            for (int x = x0; x <= x1; x += 8) v.fill(x, f + 1, z + 4 * k, x, f + 5, z + 4 * k, "white_concrete");
            for (int x = x0 + 1; x < x1; x++) if ((x - x0) % 8 != 0) {
                boolean door = k == o && x > (x0 + x1) / 2 - 3 && x < (x0 + x1) / 2 + 3;
                if (!door) v.set(x, f + 1, z + 4 * k, "spruce_fence");
                if ((x - x0) % 4 != 1) v.set(x, f + 1, z + 2 * k, "iron_bars");
            }
        }
        for (int x = x0 - 1; x <= x1 + 1; x++) for (int c = -5; c <= 5; c++) {
            int h = f + 6 + (5 - Math.abs(c)) / 2;
            if (r.chance(.05) || x > x1 - 7 && x < x1 - 2 && c > -2) continue; // el techo se hundió en una punta
            v.set(x, h, z + c, (x - x0 + 1) / 3 % 2 == 0 ? roof.at(s, x, h, c) : B.mix("white_concrete*6,white_terracotta").at(s, x, h, c));
        }
        int mid = (x0 + x1) / 2;
        for (int k = 0; k < y; k++) for (int x = mid - 2; x <= mid + 2; x++) { v.fill(x, G + 1, z + o * (5 + k), x, f - k - 1, z + o * (5 + k), "light_gray_concrete"); v.set(x, f - k, z + o * (5 + k), B.f("spruce_stairs", open.getOpposite())); }
        // caseta del operador, al otro lado
        int c = z - o * 3;
        v.set(mid + 3, f + 1, c, "iron_block"); v.set(mid + 3, f + 2, c, "lever[face=floor,facing=north]"); v.set(mid + 4, f + 1, c, "iron_block"); v.set(mid + 4, f + 2, c, "stone_button[face=floor]"); m.chair(mid + 3, f + 1, c - o, o > 0 ? S : N);
        m.loot(x0 + 1, f + 1, c, "theme_park"); m.loot(x1 - 1, f + 1, z + o * 3, "theme_park"); m.spawner(x0 + 4, f + 1, z + o * 3, Mobs.Kind.WALKERS);
        for (int x = x0 + 4; x < x1; x += 8) v.set(x, f + 5 + 2, z, "createdeco:yellow_iron_lamp[facing=down,lit=" + r.chance(.15) + "]|lantern[hanging=true]");
    }

    /** Escalera de servicio junto a la subida, a 45 grados, y su plataforma arriba. x = primer peldaño; d = hacia dónde sube. */
    private void service(int x, int z, int rise, Direction d) {
        Works.flight(v, x, d == E ? z : z + 1, G, rise, 2, d);
        int e = d.getStepX(), a = x + e * rise, y = G + rise;
        for (int k = 0; k < 6; k++) for (int c = 0; c < 2; c++) v.set(a + e * k, y, z + c, Works.GRATE);
        Works.edge(v, Math.min(a, a + 5 * e), z, Math.max(a, a + 5 * e), z + 1, y + 1);
        for (int k = 8; k < rise; k += 8) v.fill(x + e * k, G, z + 1, x + e * k, G + k - 1, z + 1, "white_concrete");
        for (int c = 0; c < 2; c++) v.fill(a + e * 4, G, z + c, a + e * 4, y - 1, z + c, "white_concrete");
        m.loot(a + 5 * e, y + 1, z, "theme_park", Direction.UP);
    }

    /** Hiedra que trepa por las patas y matas al pie: en lo seco, nada. */
    private void green() {
        if (th == Theme.DRY) return;
        double q = com.fallencities.FCConfig.GREEN.get();
        for (int z = 1; z < v.sz - 1; z++) for (int x = 1; x < v.sx - 1; x++) {
            if (v.empty(x, G + 2, z) || !v.empty(x, G + 1, z) && Rand.at(s ^ 9, x / 5, z / 5) > .45 * q) continue;
            for (int y = G + 1; y < G + 4 + 9 * Rand.at(s ^ 8, x, z) && y < v.sy; y++) for (Direction d : Direction.Plane.HORIZONTAL) {
                int a = x + d.getStepX(), c = z + d.getStepZ();
                if (!v.empty(x, y, z) && v.empty(a, y, c) && !busy[v.i(a, y, c)] && Rand.at(s, a, y, c) < .3 * q) v.set(a, y, c, "oak_leaves[persistent=true]");
            }
        }
    }

    private Vox done() { Finish.connect(v); return v; }

    /* ---------- las dos ---------- */

    /** Roja y naranja: subida con torre, gran caída, looping, colina, curva peraltada y tirabuzón doble. */
    public static Vox big(long seed, Theme th) { return new ParkCoaster(seed, th, BIG_W, 66, BIG_D, "red", "orange").big(); }

    private Vox big() {
        from(26, 3, 6, 1);
        to(72, 3, 6, 1, 0, 0, 0);
        to(72, 4, 19, -1, 0, 0, .5);
        to(66, 7, 19, -1, 1, 0, 0); int c0 = raw.size();
        to(23, 50, 19, -1, 1, 0, 0); int c1 = raw.size();
        to(17, 53, 19, -1, 0, 0, 0);
        to(17, 53, 44, 1, 0, 0, .45); int fall = raw.size();
        to(25, 45, 44, .45, -.9, 0, 0);
        to(38, 19, 44, .45, -.9, 0, 0);
        to(54, 4, 44, 1, 0, 0, 0);
        to(64, 4, 44, 1, 0, 0, 0);
        loop(14, -6);
        to(72, 4, 38, 1, 0, 0, 0); int hill = raw.size();
        to(100, 30, 40, 1, 0, 0, 0);
        to(128, 8, 44, 1, 0, 0, 0);
        to(156, 25, 44, 1, 0, 0, 0);
        to(178, 30, 44, 1, 0, 0, 0);
        to(178, 27, 14, -1, 0, 0, 1);
        to(158, 6, 14, -1, 0, 0, 0);
        corkscrew(7, 52, 2);
        to(80, 6, 31, -1, 0, 0, .4);
        to(58, 13, 31, -1, 0, 0, 0);
        to(34, 6, 31, -1, 0, 0, 0);
        to(17, 6, 31, -1, 0, 0, 0);
        to(17, 3, 6, 1, 0, 0, .8);
        to(26, 3, 6, 1, 0, 0, 0);
        close();
        keep(26, G, 1, 66, G + 12, 10); keep(16, G, 21, 74, G + 58, 23);
        int gap = find(hill, 112); int[][] gaps = {{gap, gap + 55}};
        track(gaps, c0, c1);
        lattice();
        supports(gaps, 9);
        station(30, 62, 6, 3, N, "red");
        service(72, 21, 52, W);
        train(find(0, 58), 5, "blue");
        train(find(fall, 23), 1, "blue"); // uno se quedó al borde de la caída
        debris(gaps[0], true, "blue");
        green();
        return done();
    }

    /** Torre de celosía de la subida, con la caja de cuadros amarillos y azules arriba. La vía de vuelta pasa por dentro. */
    private void lattice() {
        int x0 = 12, x1 = 22, z0 = 26, z1 = 36, top = G + 57; B.Mix steel = B.mix("blue_concrete*5,blue_terracotta,gray_concrete");
        for (int y = G; y <= top; y++) {
            int f = Math.floorMod(y - G, 10);
            for (int k = 0; k <= 10; k++) {
                boolean on = k == 0 || k == 10 || y > G + 13 && (f == 0 || k == f || k == 10 - f);
                if (!on) continue;
                for (int[] c : new int[][]{{x0 + k, z0}, {x0 + k, z1}, {x0, z0 + k}, {x1, z0 + k}}) if (v.empty(c[0], y, c[1]) && !busy[v.i(c[0], y, c[1])]) v.set(c[0], y, c[1], steel.at(s, c[0], y, c[1]));
            }
        }
        for (int y = top + 1; y <= top + 6; y++) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (x == x0 || x == x1 || z == z0 || z == z1 || y == top + 1) v.set(x, y, z, ((x + z) / 2 + y / 2) % 2 == 0 ? "yellow_concrete" : "blue_concrete");
        v.fill(17, top + 2, 31, 17, top + 8, 31, "lightning_rod");
        for (int k = 0; k < 11; k++) for (int x : new int[]{14, 20}) { one(new int[]{x, top - 6, 19 + k - 4 < 21 ? 21 : 19 + k - 4}, steel); one(new int[]{x, top - 6, 41 - k / 2}, steel); } // brazos hasta la vía
    }

    /** Verde, más baja, a la orilla del lago. */
    public static Vox small(long seed, Theme th) { return new ParkCoaster(seed, th, SMALL_W, 42, SMALL_D, "lime", "green").small(); }

    private Vox small() {
        from(50, 3, 36, -1);
        to(22, 3, 36, -1, 0, 0, 0);
        to(22, 4, 25, 1, 0, 0, .5);
        to(28, 7, 25, 1, 1, 0, 0); int c0 = raw.size();
        to(50, 29, 25, 1, 1, 0, 0); int c1 = raw.size();
        to(55, 31, 25, 1, 0, 0, 0);
        to(55, 30, 6, -1, 0, 0, .6);
        to(49, 24, 6, -.5, -.87, 0, 0);
        to(43, 13, 6, -.5, -.87, 0, 0);
        to(33, 4, 6, -1, 0, 0, 0);
        to(28, 4, 6, -1, 0, 0, 0);
        loop(10, 4);
        to(22, 4, 10, -1, 0, 0, 0); int far = raw.size();
        to(12, 10, 9, -1, 0, 0, 0);
        to(12, 10, 19, 1, 0, 0, 1);
        to(34, 17, 18, 1, 0, 0, 0);
        to(56, 5, 18, 1, 0, 0, 0);
        to(58, 5, 18, 1, 0, 0, 0);
        to(58, 3, 36, -1, 0, 0, .8);
        to(50, 3, 36, -1, 0, 0, 0);
        close();
        keep(24, G, 31, 50, G + 12, 41); keep(20, G, 27, 62, G + 36, 28);
        int gap = find(far + 260, 44); int[][] gaps = {{gap, gap + 34}};
        track(gaps, c0, c1);
        supports(gaps, 7);
        station(26, 48, 36, 3, S, "lime");
        service(22, 27, 30, E);
        train(find(0, 32), 3, "purple");
        train(find(c0, 44), 3, "purple"); // parado en plena subida
        debris(gaps[0], false, "purple");
        green();
        return done();
    }
}
