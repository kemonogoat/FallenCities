package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.build.Vox;
import com.fallencities.util.Memo;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;

/**
 * Ciudades que se ha comido el bosque: raíces enormes que trepan por las fachadas y se arquean sobre las calles, y árboles gigantes que revientan algunos
 * edificios. Aquí se decide qué parcelas reciben cada cosa; la forma de cada una se calcula la primera vez que un chunk la pide (mirando su edificio, para que las
 * raíces abracen las paredes) y la dibuja gen/OvergrowthGen.
 */
public final class Overgrowth {
    /** Hasta dónde se aleja de su parcela lo que sale de ella. */
    private static final int REACH = 56;

    /** Tramo de madera de a a b, con un radio en cada punta. */
    public record Cap(double ax, double ay, double az, double bx, double by, double bz, double ra, double rb) {
        public double x0() { return Math.min(ax - ra, bx - rb); }
        public double x1() { return Math.max(ax + ra, bx + rb); }
        public double z0() { return Math.min(az - ra, bz - rb); }
        public double z1() { return Math.max(az + ra, bz + rb); }
    }

    /** Mata de hojas: un elipsoide tumbado. */
    public record Leaf(double x, double y, double z, double rx, double ry) {}

    /** Lo de una parcela. trunk se abre paso por dentro del edificio; wood solo ocupa huecos. */
    public record Growth(List<Cap> trunk, List<Cap> wood, List<Leaf> leaves) {}

    public final class Plot {
        public final Lot lot;
        /** Con árbol gigante dentro; si no, solo raíces. */
        public final boolean tree;
        private final long seed;
        private volatile Growth growth;

        private Plot(Lot lot, boolean tree, long seed) { this.lot = lot; this.tree = tree; this.seed = seed; }

        public Growth growth() {
            Growth g = growth;
            if (g == null) synchronized (this) {
                g = growth;
                if (g == null) growth = g = grow(this);
            }
            return g;
        }
    }

    public final City city;
    public final List<Plot> sites = new ArrayList<>();

    private static final Map<City, Overgrowth> ALL = new ConcurrentHashMap<>();

    static void clear() { ALL.clear(); }

    /** ¿Le toca a la ciudad de esa celda? Sin planearla. */
    private static boolean rolls(WorldPlan w, int gx, int gz) { return Rand.at(w.seed ^ 0x40075L, gx, gz) < FCConfig.ROOTS.get(); }

    /** La de esa ciudad, o null. Puede construir edificios: fuera del hilo del servidor. */
    public static Overgrowth of(WorldPlan w, City c) {
        if (c == null || c.pripyat || !rolls(w, Math.floorDiv(c.cx, w.spacing), Math.floorDiv(c.cz, w.spacing)) || Fate.of(w, c) != Fate.NONE) return null;
        return ALL.computeIfAbsent(c, Overgrowth::new);
    }

    /** La ciudad invadida más cercana. Puede planearla: fuera del hilo del servidor. */
    public static City nearest(WorldPlan w, int x, int z, int rings) {
        return Bunkers.nearest(x, z, rings, w.spacing, k -> {
            int gx = Memo.a(k), gz = Memo.b(k);
            if (!rolls(w, gx, gz)) return Double.NaN;
            Site at = w.siteAt(gx, gz);
            return at == null ? Double.NaN : Math.hypot(x - at.cx(), z - at.cz());
        }, k -> { City c = w.cityAt(w.siteAt(Memo.a(k), Memo.b(k))); return of(w, c) == null ? null : c; }, c -> Math.hypot(x - c.cx, z - c.cz));
    }

    /** En una calle, junto al primer árbol gigante. */
    public BlockPos arrival() {
        for (Plot s : sites) if (s.tree) {
            Lot l = s.lot;
            int x = (l.x0 + l.x1) / 2 + l.front.getStepX() * ((l.x1 - l.x0) / 2 + 9), z = (l.z0 + l.z1) / 2 + l.front.getStepZ() * ((l.z1 - l.z0) / 2 + 9);
            return new BlockPos(x, (int) Math.round(city.surf(x, z)) + 2, z);
        }
        return city.arrival();
    }

    private Overgrowth(City c) {
        city = c;
        Set<Lot> taken = ConcurrentHashMap.newKeySet();
        Hold h = Hold.of(c);
        if (h != null) taken.add(h.lot);
        for (Hold q : Hold.roofs(c)) taken.add(q.lot); // quien vive en una azotea no la quiere llena de ramas
        List<Lot> l = new ArrayList<>();
        for (Lot o : c.lots) if (!o.empty() && !o.type.equals("rail") && !o.type.startsWith("pri_") && !taken.contains(o)) l.add(o);
        l.sort(Comparator.comparingLong(o -> Rand.hash(c.seed ^ 0x6A17, o.x0, o.z0)));
        int max = Math.max(2, Math.min(c.mega ? 16 : 6, l.size() / 14));
        List<Lot> trees = new ArrayList<>();
        for (Lot o : l) {
            if (trees.size() == max) break;
            if (Math.min(o.x1 - o.x0, o.z1 - o.z0) < 11 || o.height > 9 || trees.stream().anyMatch(q -> Math.hypot(q.x0 + q.x1 - o.x0 - o.x1, q.z0 + q.z1 - o.z0 - o.z1) < 96)) continue;
            trees.add(o);
        }
        for (Lot o : l) {
            boolean tree = trees.contains(o);
            if (tree || Rand.at(c.seed ^ 0x6A18, o.x0, o.z0) < .34) sites.add(new Plot(o, tree, Rand.hash(c.seed ^ 0x6A19, o.x0, o.z0)));
        }
    }

    /** Las parcelas cuyas raíces o ramas pueden llegar al chunk que empieza en (x0,z0). */
    public List<Plot> near(int x0, int z0) {
        List<Plot> l = new ArrayList<>();
        for (Plot s : sites) if (s.lot.x0 - REACH <= x0 + 15 && s.lot.x1 + REACH >= x0 && s.lot.z0 - REACH <= z0 + 15 && s.lot.z1 + REACH >= z0) l.add(s);
        return l;
    }

    /* ---------- formas ---------- */

    /** Edificio visto desde fuera: coordenadas del mundo. */
    private record Shell(Lot lot, Vox v) {
        boolean solid(int x, int y, int z) { return v.in(x - lot.x0, y - lot.level + v.g, z - lot.z0) && !v.empty(x - lot.x0, y - lot.level + v.g, z - lot.z0) && v.get(x - lot.x0, y - lot.level + v.g, z - lot.z0) != null; }
        /** Altura de lo más alto del edificio. */
        int top() {
            for (int y = v.sy - 1; y > v.g; y--) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) if (v.get(x, y, z) != null && !v.empty(x, y, z)) return lot.level + y - v.g;
            return lot.level + 1;
        }
    }

    private Growth grow(Plot s) {
        Growth g = new Growth(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        Shell b = new Shell(s.lot, s.lot.vox());
        Rand r = new Rand(s.seed);
        int top = b.top();
        if (s.tree) tree(g, b, top, r.fork(1));
        climbers(g, b, top, r.fork(2), s.tree ? 2 : r.i(3, 6));
        return g;
    }

    private void tree(Growth g, Shell b, int top, Rand r) {
        Lot o = b.lot;
        int w = o.x1 - o.x0 + 1, d = o.z1 - o.z0 + 1;
        double x = (o.x0 + o.x1 + 1) / 2. + r.d(-w / 7., w / 7.), z = (o.z0 + o.z1 + 1) / 2. + r.d(-d / 7., d / 7.), y0 = o.level;
        double thick = Math.max(2.1, Math.min(3.8, Math.min(w, d) / 6.)) * r.d(.9, 1.15);
        double high = Math.max(top - o.level + r.i(9, 16), 30), crown = r.d(11, 16);
        // tronco que se retuerce un poco, más grueso abajo
        double px = x, py = y0 - 3, pz = z, pr = thick * 1.45;
        List<double[]> nodes = new ArrayList<>();
        for (double h = 0; h < high; ) {
            h = Math.min(high, h + 6);
            double k = h / high, nx = x + r.d(-1.8, 1.8) * Math.min(1, h / 12), nz = z + r.d(-1.8, 1.8) * Math.min(1, h / 12), ny = y0 + h, nr = thick * (h < 8 ? 1.15 : 1 - .42 * k);
            g.trunk().add(new Cap(px, py, pz, nx, ny, nz, pr, nr));
            px = nx; py = ny; pz = nz; pr = nr;
            nodes.add(new double[]{nx, ny, nz, nr});
        }
        g.leaves().add(new Leaf(px, py + 2, pz, crown * .75, crown * .45));
        // ramas maestras, cada una con su mata
        int n = r.i(5, 7);
        double a = r.d(0, Math.PI * 2);
        for (int k = 0; k < n; k++) {
            a += Math.PI * 2 / n + r.d(-.3, .3);
            double[] from = nodes.get(at(nodes, Math.max(top + 2, y0 + high * r.d(.6, .92))));
            double len = crown * r.d(.65, 1.05), ex = from[0] + Math.cos(a) * len, ez = from[2] + Math.sin(a) * len, ey = from[1] + r.d(3, 9);
            double mx = (from[0] + ex) / 2 + r.d(-2, 2), mz = (from[2] + ez) / 2 + r.d(-2, 2), my = (from[1] + ey) / 2 + r.d(0, 3), t = Math.max(1.1, from[3] * .6);
            g.wood().add(new Cap(from[0], from[1], from[2], mx, my, mz, t, t * .75));
            g.wood().add(new Cap(mx, my, mz, ex, ey, ez, t * .75, .7));
            double leaf = r.d(5.5, 8.5);
            g.leaves().add(new Leaf(ex, ey + 1, ez, leaf, leaf * r.d(.5, .68)));
        }
        // alguna rama baja sale por las ventanas
        for (int k = r.i(1, 3); k > 0 && top - o.level > 9; k--) {
            double[] from = nodes.get(at(nodes, y0 + r.d(7, Math.max(8, top - o.level - 3))));
            double b2 = r.d(0, Math.PI * 2), len = Math.max(w, d) / 2. + r.d(2, 6), ex = from[0] + Math.cos(b2) * len, ez = from[2] + Math.sin(b2) * len, ey = from[1] + r.d(1, 5);
            g.trunk().add(new Cap(from[0], from[1], from[2], ex, ey, ez, 1.25, .7));
            g.leaves().add(new Leaf(ex, ey + 1, ez, r.d(3, 4.5), r.d(2, 3)));
        }
        // raíces del pie: salen a la calle
        n = r.i(6, 8);
        a = r.d(0, Math.PI * 2);
        for (int k = 0; k < n; k++) {
            a += Math.PI * 2 / n + r.d(-.25, .25);
            double out = Math.min(edge(o, x, z, Math.cos(a), Math.sin(a)) + r.d(6, 24), 40);
            double sx = x + Math.cos(a) * thick * .6, sz = z + Math.sin(a) * thick * .6;
            g.trunk().add(new Cap(sx, y0 + r.d(2.5, 5), sz, x + Math.cos(a) * (thick + 2), y0 + .8, z + Math.sin(a) * (thick + 2), thick * .7, thick * .55));
            creep(g, r, x + Math.cos(a) * (thick + 2), z + Math.sin(a) * (thick + 2), a, out, thick * r.d(.5, .62));
        }
    }

    private static int at(List<double[]> nodes, double y) {
        int i = 0;
        while (i + 1 < nodes.size() && nodes.get(i)[1] < y) i++;
        return i;
    }

    /** Lo que hay desde (x,z) hasta el borde de la parcela en esa dirección. */
    private static double edge(Lot o, double x, double z, double dx, double dz) {
        double t = 0;
        while (t < 60 && o.has((int) Math.floor(x + dx * t), (int) Math.floor(z + dz * t))) t++;
        return t;
    }

    private boolean built(int x, int z) { for (Lot l : city.lots) if (l.has(x, z)) return !l.empty(); return false; }

    /** Raíz que repta desde (x,z) y va adelgazando. Las gordas cruzan la calle en arco, para que se pase por debajo; las finas se saltan. */
    private void creep(Growth g, Rand r, double x, double z, double a, double len, double thick) {
        List<double[]> p = new ArrayList<>();
        double wild = r.d(0, 1000);
        for (double d = 0; d < len; d += 2.5) {
            p.add(new double[]{x, z, built((int) Math.floor(x), (int) Math.floor(z)) ? 0 : 1});
            double b = a + (Noise.n2(0x6A1AL, d / 9, wild) - .5) * 2.4;
            x += Math.cos(b) * 2.5; z += Math.sin(b) * 2.5;
        }
        double[] y = new double[p.size()];
        for (int i = 0; i < p.size(); i++) y[i] = city.surf(p.get(i)[0], p.get(i)[1]) + .7;
        // tramos al aire libre: un arco cada veintitantos bloques
        for (int i = 3; i < p.size(); ) {
            if (p.get(i)[2] == 0 || thick < 1.05) { i++; continue; }
            int j = i;
            while (j + 1 < p.size() && p.get(j + 1)[2] == 1 && j - i < 8) j++;
            int n = j - i + 1;
            if (n >= 4 && r.chance(.75)) {
                double rise = Math.min(8, 4.2 + thick * 1.4);
                for (int k = 0; k < n; k++) y[i + k] += rise * Math.pow(Math.sin(Math.PI * (k + .5) / n), .6);
            }
            i = j + 1;
        }
        for (int i = 0; i + 1 < p.size(); i++) {
            double t0 = thick * (1 - .7 * i / p.size()), t1 = thick * (1 - .7 * (i + 1.) / p.size());
            g.wood().add(new Cap(p.get(i)[0], y[i], p.get(i)[1], p.get(i + 1)[0], y[i + 1], p.get(i + 1)[1], t0, t1));
            if (i > 3 && thick > 1.3 && r.chance(.07)) creep(g, r, p.get(i)[0], p.get(i)[1], a + r.pick(-1, 1) * r.d(.8, 1.5), r.d(6, 14), t0 * .5);
        }
    }

    /** Raíces que llegan desde la calle y trepan pegadas a las fachadas. */
    private void climbers(Growth g, Shell b, int top, Rand r, int n) {
        Lot o = b.lot;
        for (int k = 0; k < n; k++) {
            // fachada: 0 norte, 1 sur, 2 oeste, 3 este
            int side = k == 0 ? o.front.get2DDataValue() == 2 ? 0 : o.front.get2DDataValue() == 0 ? 1 : o.front.get2DDataValue() == 1 ? 2 : 3 : r.i(4);
            boolean ns = side < 2;
            int len = ns ? o.x1 - o.x0 + 1 : o.z1 - o.z0 + 1, sign = side % 2 == 0 ? 1 : -1;
            if (len < 6) continue;
            double p = r.d(2, len - 2), thick = r.d(1.3, 2.3), h = o.level + .5;
            int high = (int) Math.min(top - o.level + 2, Math.max(8, (top - o.level) * r.d(.55, 1.25)));
            high = Math.min(high, 56);
            // desde la calle hasta el pie de la pared
            int face = side == 0 ? o.z0 : side == 1 ? o.z1 : side == 2 ? o.x0 : o.x1;
            double depth = depth(b, side, (int) p, o.level + 2, 1);
            double[] foot = point(o, side, p, depth);
            double out = r.d(7, 18), q = p + r.d(-8, 8);
            double[] from = point(o, side, q, -out), mid = point(o, side, (p + q) / 2 + r.d(-3, 3), -out * .45);
            double fy = city.surf(from[0], from[1]) + .3, my = city.surf(mid[0], mid[1]) + .9;
            g.wood().add(new Cap(from[0], fy, from[1], mid[0], my, mid[1], thick * .45, thick * .9));
            g.wood().add(new Cap(mid[0], my, mid[1], foot[0], h + 1, foot[1], thick * .9, thick));
            if (r.chance(.6)) creep(g, r, from[0], from[1], Math.atan2(from[1] - foot[1], from[0] - foot[0]) + r.d(-.8, .8), r.d(8, 20), thick * .6);
            double[] last = {foot[0], h + 1, foot[1], thick};
            double drift = r.d(-.8, .8);
            for (double up = 2.5; up <= high; up += 2.5) {
                drift = Math.max(-1.7, Math.min(1.7, drift + r.d(-1, 1)));
                p += drift;
                if (p < 1 || p > len - 1) { drift = -drift; p = Math.max(1, Math.min(len - 1, p)); }
                depth = depth(b, side, (int) p, o.level + (int) up, depth);
                double[] c = point(o, side, p, depth);
                double t = Math.max(.6, thick * (1 - .6 * up / high));
                g.wood().add(new Cap(last[0], last[1], last[2], c[0], o.level + up, c[1], last[3], t));
                last = new double[]{c[0], o.level + up, c[1], t};
                if (r.chance(.22)) tendril(g, b, r, side, p, o.level + up, depth, len);
                if (r.chance(.07)) g.leaves().add(new Leaf(c[0], o.level + up + 1, c[1], r.d(1.8, 3), r.d(1.4, 2.2)));
            }
            if (high >= top - o.level - 1) { // corona la azotea y cae hacia dentro
                double[] c = point(o, side, p + r.d(-3, 3), depth + r.d(3, 7));
                g.wood().add(new Cap(last[0], last[1], last[2], c[0], top + 1, c[1], last[3], .6));
                g.leaves().add(new Leaf(c[0], top + 2, c[1], r.d(2, 3.5), r.d(1.5, 2.2)));
            }
        }
    }

    /** Ramal que se abre hacia un lado por la fachada. */
    private void tendril(Growth g, Shell b, Rand r, int side, double p, double y, double depth, int len) {
        int dir = r.pick(-1, 1);
        double[] last = point(b.lot, side, p, depth);
        double ly = y, t = r.d(.75, 1.1);
        for (int k = r.i(2, 4); k > 0; k--) {
            p += dir * r.d(2, 3.5);
            if (p < .5 || p > len - .5) return;
            double ny = ly + r.d(-.8, 2.2);
            depth = depth(b, side, (int) p, (int) Math.floor(ny), depth);
            double[] c = point(b.lot, side, p, depth);
            g.wood().add(new Cap(last[0], ly, last[1], c[0], ny, c[1], t, t * .8));
            last = c; ly = ny; t *= .8;
        }
    }

    /** Bloques desde el borde de la parcela hasta la pared, justo por fuera de ella; si ahí no hay, se queda como iba. */
    private double depth(Shell b, int side, int p, int y, double old) {
        Lot o = b.lot;
        for (int k = 0; k < 8; k++) {
            int x = side < 2 ? o.x0 + p : side == 2 ? o.x0 + k : o.x1 - k, z = side >= 2 ? o.z0 + p : side == 0 ? o.z0 + k : o.z1 - k;
            if (b.solid(x, y, z)) return k;
        }
        return old;
    }

    /** Punto del mundo a lo largo de una fachada: p desde su esquina, depth hacia dentro desde el borde; un poco separado de la pared. */
    private static double[] point(Lot o, int side, double p, double depth) {
        double in = depth - .45;
        return switch (side) {
            case 0 -> new double[]{o.x0 + p, o.z0 + in};
            case 1 -> new double[]{o.x0 + p, o.z1 + 1 - in};
            case 2 -> new double[]{o.x0 + in, o.z0 + p};
            default -> new double[]{o.x1 + 1 - in, o.z0 + p};
        };
    }
}
