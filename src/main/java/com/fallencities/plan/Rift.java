package com.fallencities.plan;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Grieta que parte una metrópolis casi entera: una línea quebrada que pasa cerca del centro, con ramas más cortas. Todo son fórmulas sobre la semilla, el suelo
 * y las calles de la ciudad; cada chunk corta lo suyo en gen/RiftGen. Las distancias al borde van en bloques: negativas dentro, positivas fuera.
 */
public final class Rift {
    /** Hasta dónde se hunde o se agrieta la calle desde el borde, y hasta dónde llega algún daño. */
    public static final double RIM = 13, FAR = 24;
    public final City city;
    public final long seed;
    /** Con río de lava, o abierta hasta el vacío. */
    public final boolean lava;
    /** g = altura de la calle en el centro; level = capa de arriba de la lava. */
    public final int g, level;
    /** Pasos para cruzar a pie y edificios vencidos hacia el hueco. */
    public final List<Pass> passes = new ArrayList<>();
    public final List<Lean> leans = new ArrayList<>();
    /** Trozos de cada edificio cortado que se quedarían en el aire; los calcula y los usa gen/RiftGen. */
    public final Map<Lot, java.util.BitSet> scraps = new ConcurrentHashMap<>();
    private final List<Seg> segs = new ArrayList<>();
    private double[] mx, mz, ms;

    /** Tramo del eje de a a b, con su medio ancho en cada punta; s = distancia recorrida hasta a, distinta en cada rama. */
    public record Seg(double ax, double az, double bx, double bz, double ha, double hb, double s, boolean main) {}

    public enum Way { STREET, TOWER, PLANKS, CRANE }

    /** Paso a lo largo de una calle: (x,z) = punto del eje; va de u = -a a u = b hacia out; ya, yb = suelo de cada orilla. */
    public record Pass(Way way, int x, int z, Direction out, int a, int b, int ya, int yb, long seed) {
        public int u(int px, int pz) { return (px - x) * out.getStepX() + (pz - z) * out.getStepZ(); }
        public int v(int px, int pz) { return (px - x) * -out.getStepZ() + (pz - z) * out.getStepX(); }
        /** Suelo que se pisa en u. */
        public int y(int u) { return (int) Math.round(ya + (yb - ya) * Math.max(0, Math.min(1, (u + a) / (double) (a + b)))); }
    }

    /** Edificio entero vencido: (dx,dz) = bloques que se va por cada uno de alto. */
    public record Lean(Lot lot, double dx, double dz) {}

    /** Una columna: e = distancia al borde, half = medio ancho de la grieta ahí, s = posición a lo largo, side = orilla, main = no es una rama. */
    public static final class Col { public double e = 999, half, s; public int side; public boolean main; }

    private static final Map<City, Rift> ALL = new ConcurrentHashMap<>();

    static void clear() { ALL.clear(); }

    /** La de esa ciudad, o null. Se calcula una vez, en un par de milisegundos: se puede preguntar en cada chunk. */
    public static Rift of(WorldPlan w, City c) {
        Fate f = w == null ? Fate.NONE : Fate.of(w, c);
        return f.rift() ? ALL.computeIfAbsent(c, k -> new Rift(k, Fate.seed(w, k), f == Fate.RIFT_LAVA)) : null;
    }

    private Rift(City c, long seed, boolean lava) {
        city = c; this.seed = seed; this.lava = lava;
        Rand r = new Rand(seed ^ 0x21F7);
        g = (int) Math.round(c.surf(c.cx, c.cz)); level = Math.max(-50, g - r.i(50, 62));
        // en diagonal: así corta manzanas y no se queda en una avenida
        double a = Math.toRadians(r.i(0, 3) * 90 + r.d(20, 70)), ux = Math.cos(a), uz = Math.sin(a), off = c.R * r.d(-.05, .05), wide = r.d(36, 58) / 2;
        double ox = c.cx - uz * off, oz = c.cz + ux * off, lo = -reach(ox, oz, -ux, -uz, r.d(.82, .92)), hi = reach(ox, oz, ux, uz, r.d(.82, .92));
        List<double[]> l = new ArrayList<>();
        int turn = r.pick(-1, 1);
        for (double t = lo; ; ) {
            double end = Math.min(1, Math.min(t - lo, hi - t) / 90), slow = (Noise.n2(seed ^ 1, t / 260, .5) - .5) * c.R * .28;
            l.add(new double[]{t, (slow + turn * r.d(4, 21)) * end});
            if (t >= hi) break;
            turn = -turn;
            t += r.d(30, 62);
            if (hi - t < 25) t = hi;
        }
        // nudos cada pocos bloques, para que el ancho cambie sin saltos
        List<double[]> p = new ArrayList<>();
        double s = 0;
        for (int i = 0; i + 1 < l.size(); i++) {
            double[] q0 = l.get(i), q1 = l.get(i + 1);
            int n = (int) Math.ceil(Math.hypot(q1[0] - q0[0], q1[1] - q0[1]) / 11);
            for (int k = i == 0 ? 0 : 1; k <= n; k++) { double t = q0[0] + (q1[0] - q0[0]) * k / n, o = q0[1] + (q1[1] - q0[1]) * k / n; p.add(new double[]{ox + ux * t - uz * o, oz + uz * t + ux * o}); }
        }
        int n = p.size();
        mx = new double[n]; mz = new double[n]; ms = new double[n];
        for (int i = 0; i < n; i++) { mx[i] = p.get(i)[0]; mz[i] = p.get(i)[1]; if (i > 0) s += Math.hypot(mx[i] - mx[i - 1], mz[i] - mz[i - 1]); ms[i] = s; }
        double[] h = new double[n];
        for (int i = 0; i < n; i++) { double t = Math.abs(ms[i] / s * 2 - 1); h[i] = wide * Math.pow(Math.max(0, 1 - Math.pow(t, 2.4)), .75) * (.72 + .56 * Noise.n2(seed ^ 2, ms[i] / 38, 3.5)); }
        List<double[]> spots = spots(r.fork(1), h);
        for (double[] q : spots) for (int i = 0; i < n; i++) { double d = (ms[i] - q[4]) / 20; h[i] *= 1 - .32 * Math.exp(-d * d); } // más estrecha donde se cruza
        for (int i = 0; i + 1 < n; i++) segs.add(new Seg(mx[i], mz[i], mx[i + 1], mz[i + 1], h[i], h[i + 1], ms[i], true));
        branches(r.fork(2), h, s);
        passes(r.fork(3), spots);
        leans(r.fork(4));
    }

    /** Hasta dónde se llega desde (x,z) sin pasar de esa parte del radio de la ciudad. */
    private double reach(double x, double z, double ux, double uz, double part) { double t = city.R * .3; while (t < city.R * 1.2 && city.dist(x + ux * t, z + uz * t) < part) t += 6; return t; }

    private void branches(Rand r, double[] h, double all) {
        int n = r.i(7, 11), turn = r.pick(-1, 1);
        for (int k = 0; k < n; k++, turn = -turn) {
            int i = (int) ((.1 + .8 * (k + r.d(.15, .85)) / n) * (mx.length - 2)), away = i < mx.length / 2 ? -1 : 1; // se abren hacia las puntas
            double a = Math.atan2((mz[i + 1] - mz[i]) * away, (mx[i + 1] - mx[i]) * away) + turn * Math.toRadians(r.d(28, 68));
            double x = mx[i], z = mz[i], half = Math.min(h[i] * .5, r.d(3, 8.5)), len = h[i] + half * r.d(11, 21), s = 10000 * (k + 1), w = half;
            for (double d = 0; d < len; ) {
                double step = r.d(9, 21), b = a + Math.toRadians(r.d(-34, 34)), nx = x + Math.cos(b) * step, nz = z + Math.sin(b) * step;
                d += step;
                double t = Math.max(0, Math.min(1, (d - h[i]) / (len - h[i]))), e = half * Math.pow(1 - t, .8);
                if (city.dist(nx, nz) > .93) e = 0;
                segs.add(new Seg(x, z, nx, nz, w, e, s + d, false));
                x = nx; z = nz; w = e;
                if (e == 0) break;
            }
        }
    }

    /* ---------- pasos ---------- */

    private boolean built(int x, int z) { for (Lot l : city.lots) if (l.has(x, z)) return l.big != null || !l.type.equals("green"); return false; }

    /** Sitios donde el eje cruza una calle por el medio, repartidos a lo largo: {x, z, dx, dz, s}. */
    private List<double[]> spots(Rand r, double[] h) {
        List<double[]> all = new ArrayList<>(), l = new ArrayList<>();
        double end = ms[ms.length - 1];
        for (int i = 0; i + 1 < mx.length; i++) for (int k = 0; k < 6; k++) {
            double t = k / 6., s = ms[i] + (ms[i + 1] - ms[i]) * t, dx = mx[i + 1] - mx[i], dz = mz[i + 1] - mz[i], d = Math.hypot(dx, dz);
            int x = (int) Math.floor(mx[i] + dx * t), z = (int) Math.floor(mz[i] + dz * t);
            short a = city.ix(x), b = city.iz(z);
            if (s < end * .1 || s > end * .9 || h[i] < 5) continue;
            if (a >= 0 && b < 0 && Math.abs(x - city.centerX(a)) <= 1 && h[i] * d / Math.abs(dx) < 46 && free(city.centerX(a), z, 0, 1, h[i] * d / Math.abs(dx))) all.add(new double[]{city.centerX(a), z, 0, 1, s});
            else if (b >= 0 && a < 0 && Math.abs(z - city.centerZ(b)) <= 1 && h[i] * d / Math.abs(dz) < 46 && free(x, city.centerZ(b), 1, 0, h[i] * d / Math.abs(dz))) all.add(new double[]{x, city.centerZ(b), 1, 0, s});
            else if (k % 2 == 0) { // o entre dos solares sin edificar: vale, pero cuenta como más lejos
                boolean ew = Math.abs(dz) > Math.abs(dx);
                double q = h[i] * d / Math.max(Math.abs(dx), Math.abs(dz));
                if (q < 46 && free(x, z, ew ? 1 : 0, ew ? 0 : 1, q)) all.add(new double[]{x, z, ew ? 1 : 0, ew ? 0 : 1, s, 70});
            }
        }
        for (double part : new double[]{.5, .3, .72, .18, .85, .4, .62}) { // de sobra: alguno puede no llegar a tierra firme
            if (l.size() == 6) break;
            double want = end * (part + r.d(-.04, .04)), far = 1e9;
            double[] best = null;
            for (double[] q : all) { double d = Math.abs(q[4] - want) + (q.length > 5 ? q[5] : 0); boolean ok = d < far; for (double[] o : l) ok &= Math.abs(o[4] - q[4]) > 80; if (ok) { far = d; best = q; } }
            if (best != null) l.add(best);
        }
        return l;
    }

    /** ¿Hay calle, y no un recinto, en las dos orillas? */
    private boolean free(int x, int z, int dx, int dz, double half) { for (int k = -1; k <= 1; k += 2) for (int d = 0; d < 12; d += 6) { int u = (int) (half + d) * k; if (built(x + dx * u, z + dz * u) || Math.abs(city.surf(x + dx * u, z + dz * u) - city.surf(x, z)) > 6) return false; } return true; }

    private void passes(Rand r, List<double[]> spots) {
        List<Way> ways = new ArrayList<>(List.of(Way.values()));
        for (double[] q : spots) {
            int x = (int) q[0], z = (int) q[1], dx = (int) q[2], dz = (int) q[3], a = shore(x, z, -dx, -dz), b = shore(x, z, dx, dz);
            if (a < 0 || b < 0 || a + b > 74 || passes.size() == 4) continue;
            Way w = ways.remove(r.i(ways.size()));
            passes.add(new Pass(w, x, z, dx > 0 ? Direction.EAST : Direction.SOUTH, a, b, ground(x - dx * a, z - dz * a), ground(x + dx * b, z + dz * b), r.next()));
        }
    }

    /** Cota de la calzada que cruza por ahí. */
    private int ground(int x, int z) { return (int) Math.round(city.surf(x, z)); }

    /** Bloques desde el eje hasta tierra firme, o -1. */
    private int shore(int x, int z, int dx, int dz) { for (int u = 2, run = 0; u < 60; u++) { run = at(x + dx * u, z + dz * u) > 1.5 && at(x + dx * u - dz * 3, z + dz * u + dx * 3) > 1 && at(x + dx * u + dz * 3, z + dz * u - dx * 3) > 1 ? run + 1 : 0; if (run == 8) return u - 6; } return -1; }

    /** Los que están pegados al borde sin que la grieta les corte la base. */
    private void leans(Rand r) {
        List<Lot> l = new ArrayList<>();
        for (Lot o : city.lots) {
            int w = o.x1 - o.x0 + 1, d = o.z1 - o.z0 + 1;
            if (o.empty() || o.big != null || o.type.equals("rail") || o.type.startsWith("pri_") || Math.max(w, d) > 44 || Math.min(w, d) < 9 || o.height < 3) continue;
            double e = at((o.x0 + o.x1) / 2., (o.z0 + o.z1) / 2.), near = Math.min(Math.min(at(o.x0, o.z0), at(o.x1, o.z0)), Math.min(at(o.x0, o.z1), at(o.x1, o.z1)));
            if (near > -3 && near < 18 && e > 5 && e < 40) l.add(o);
        }
        while (!l.isEmpty() && leans.size() < 16) {
            Lot o = l.remove(r.i(l.size()));
            double x = (o.x0 + o.x1) / 2., z = (o.z0 + o.z1) / 2., dx = at(x - 6, z) - at(x + 6, z), dz = at(x, z - 6) - at(x, z + 6), d = Math.hypot(dx, dz), k = r.d(.16, .4);
            if (d < 2 || passes.stream().anyMatch(p -> Math.abs(p.v((int) x, (int) z)) < 28 && Math.abs(p.u((int) x, (int) z)) < 70)) continue; // que no caiga sobre un paso
            k = Math.min(k, 24. / (o.height * 4 + 8)); // las torres altas se irían demasiado lejos
            leans.add(new Lean(o, dx / d * k, dz / d * k));
        }
    }

    /* ---------- forma ---------- */

    /** Tramos a menos de m bloques de un punto, contando su ancho. */
    public List<Seg> near(double x, double z, double m) { List<Seg> l = new ArrayList<>(); for (Seg s : segs) if (raw(s, x, z) < m) l.add(s); return l; }

    private static double along(Seg s, double x, double z) { double dx = s.bx - s.ax, dz = s.bz - s.az; return Math.max(0, Math.min(1, ((x - s.ax) * dx + (z - s.az) * dz) / (dx * dx + dz * dz))); }

    private static double raw(Seg s, double x, double z) { double t = along(s, x, z); return Math.hypot(x - s.ax - (s.bx - s.ax) * t, z - s.az - (s.bz - s.az) * t) - s.ha - (s.hb - s.ha) * t; }

    /** Rellena la columna mirando solo esos tramos. */
    public void col(List<Seg> l, double x, double z, Col c) {
        c.e = 999;
        Seg b = null;
        for (Seg s : l) { double d = raw(s, x, z); if (d < c.e) { c.e = d; b = s; } }
        if (b == null) return;
        double t = along(b, x, z);
        c.half = b.ha + (b.hb - b.ha) * t; c.s = b.s + t * Math.hypot(b.bx - b.ax, b.bz - b.az); c.main = b.main;
        c.side = (x - b.ax) * (b.bz - b.az) - (z - b.az) * (b.bx - b.ax) > 0 ? 1 : -1;
        if (c.e > FAR + 9) return;
        // borde mellado: entrantes grandes, mordiscos y esquinas de losa
        double k = Math.min(1, c.half / 9);
        c.e += k * ((Noise.fbm(seed ^ 3, x / 15, z / 15) - .5) * 10 + (Noise.n2(seed ^ 4, x / 4.2, z / 4.2) - .5) * 2.6 + (Rand.at(seed ^ 5, (int) Math.floor((x + z * .3) / 5), (int) Math.floor((z - x * .3) / 6)) - .5) * 3);
    }

    /** Distancia al borde de la grieta en la superficie. */
    public double at(double x, double z) { Col c = new Col(); col(segs, x, z, c); return c.e; }

    /** Lo que baja el suelo de la grieta en esa columna; infinito donde llega al vacío. */
    public double depth(Col c) {
        double d = 5 + c.half * c.half * .95;
        return lava ? Math.min(g - level + 4, d) : d > 105 ? 1e6 : d;
    }

    /** Lo que se cierra la pared a h bloques bajo la calle, sin contar cornisas. */
    public double narrow(Col c, double depth, double h) {
        if (h <= 0) return 0;
        if (depth > 1e5) return c.half * .34 * Math.min(1, h / 130);
        double t = Math.min(1, h / depth);
        return c.half * (lava && c.half > 7.6 ? .14 * t : .8 * Math.pow(t, 1.8));
    }

    /** Lo que sobresale (o se mete, si es negativo) el estrato número band de la pared. */
    public double shelf(Col c, int band, double x, double z) {
        double k = Math.min(1, c.half / 10), hard = Rand.at(seed ^ 6, band, 0);
        return k * ((Noise.n2(seed ^ 7 + band * 31L, x / 8, z / 8) - .5) * 5 + (hard > .78 ? 2.6 : hard < .3 ? -1.4 : 0));
    }

    /** Estrato al que pertenece esa altura: van inclinados y ondulados. */
    public double strata(double x, double z) { return x * .09 - z * .06 + Noise.n2(seed ^ 8, x / 21, z / 21) * 6; }

    /** Bloques que se ha hundido la calle en esa columna: escalones enteros, losas inclinadas hacia el hueco, o nada. */
    public int drop(Col c, int x, int z) {
        if (c.e > RIM || c.half < 3.5) return 0;
        for (Pass p : passes) { int v = Math.abs(p.v(x, z)), u = p.u(x, z); if (v < 9 && u > -p.a - 16 && u < p.b + 16) return 0; }
        int q = (int) Math.floor(c.s / 23 + Noise.n2(seed ^ 9, x / 17., z / 17.) * .8), o = c.side * 7;
        double kind = Rand.at(seed ^ 10, q, o), size = Rand.at(seed ^ 11, q, o), e = Math.max(-5, c.e), k = Math.min(1, c.half / 8);
        if (kind < .27) return 0;
        if (kind < .58) { double w = 4 + size * 7; return e < w ? (int) Math.round((2 + size * 5) * k) : 0; } // escalón
        if (kind < .86) { double w = 7 + size * 6; return e < w ? (int) Math.min(9, Math.max(0, (w - e) * (.4 + size * .4) * k)) : 0; } // losa inclinada
        double w = 5 + size * 4; // dos escalones hondos
        return e < w * .55 ? (int) (11 * k) : e < w ? (int) (4 * k) : 0;
    }

    /* ---------- preguntas de los demás ---------- */

    /** ¿Toca la grieta, o lo que se hunde a su lado, ese rectángulo ampliado en m bloques? */
    public boolean hits(double x0, double z0, double x1, double z1, double m) {
        double x = (x0 + x1) / 2, z = (z0 + z1) / 2;
        if (at(x, z) > Math.hypot(x1 - x0, z1 - z0) / 2 + m + 8) return false;
        for (double a = x0; ; a = Math.min(x1, a + 6)) { for (double b = z0; ; b = Math.min(z1, b + 6)) { if (at(a, b) < m) return true; if (b >= z1) break; } if (a >= x1) return false; }
    }

    /** ¿Quedaría colgando de la grieta una estructura subterránea que empiece ahí? Puede planear la ciudad: fuera del hilo del servidor. */
    public static boolean keepsOut(WorldPlan w, int x, int z) { Rift r = of(w, w.cityNear(x, z, 0)); return r != null && r.at(x, z) < 80; }

    /** ¿Corta la vía por la que circularía el tren de ese tramo? */
    public boolean cuts(Metro m) {
        for (long[] c : m.rails) if (at(c[0] * 16 + 8, c[1] * 16 + 8) < 13) return true;
        for (Metro.Station s : m.stations) if (m.alongX ? hits(s.u() - Metro.HALF, m.line - 8, s.u() + Metro.HALF, m.line + 8, 4) : hits(m.line - 8, s.u() - Metro.HALF, m.line + 8, s.u() + Metro.HALF, 4)) return true;
        return false;
    }

    /** El paso más cercano al centro; ni dentro del edificio caído ni en la calle que aguanta se ve bien la grieta. */
    private Pass main() { Pass b = null; double far = 1e9; for (Pass p : passes) { double d = Math.hypot(p.x - city.cx, p.z - city.cz) + (p.way == Way.TOWER ? 1e4 : p.way == Way.STREET ? 5e3 : 0); if (d < far) { far = d; b = p; } } return b; }

    /** En la calle que se corta, a unos pasos del borde. */
    public BlockPos arrival() {
        Pass p = main();
        if (p == null) { // sin calles que la crucen: el primer punto firme junto al eje
            int i = mx.length / 2, x = (int) mx[i], z = (int) mz[i];
            while (at(x, z) < 5) x++;
            return new BlockPos(x, ground(x, z) + 2, z);
        }
        int u = -p.a - 3, x = p.x + p.out.getStepX() * u, z = p.z + p.out.getStepZ() * u; // en el eje del paso, que queda siempre despejado
        return new BlockPos(x, p.y(u) + 1, z);
    }

    /** Mirando al hueco. */
    public int yaw() { Pass p = main(); return p == null ? 90 : (int) p.out.toYRot(); }

    /** Eje de la grieta principal cada pocos bloques, para las pruebas: {x, z}. */
    public List<double[]> axis() { List<double[]> l = new ArrayList<>(); for (int i = 0; i < mx.length; i++) l.add(new double[]{mx[i], mz[i], ms[i]}); return l; }
}
