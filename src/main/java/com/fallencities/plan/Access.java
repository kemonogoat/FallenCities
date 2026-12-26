package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.FallenCities;
import com.fallencities.Struct;
import com.fallencities.util.Memo;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * Carreteras de acceso: unen la entrada de cada estructura de {@link Landmarks} con la carretera o la ciudad más cercana. Van después de ellas en el orden de
 * prioridad y antes que las minas, así que aquí no se puede preguntar por minas, refugios, torres, granjas ni líneas eléctricas.
 * Se trazan en dos vueltas. En la primera cada uno solo mira ciudades y carreteras. En la segunda, el que tropieza con otro anterior (por tipo y, dentro del
 * tipo, por celda) o no ha llegado a ninguna parte busca camino otra vez y puede desembocar en él. Así nadie depende de más de dos saltos ni se esperan entre sí.
 */
public final class Access {
    /** Lo más lejos en línea recta que se busca destino, y lo que mide como mucho el camino. */
    static final int REACH = 2600, LONG = 4000;
    /** Lo que el camino puede apartarse de la recta entre la entrada y el destino, largo del que no llega a ninguna parte y del puente más largo. */
    private static final int PAD = 340, LOST = 260, WET = 700;
    private static final List<Struct> TYPES = java.util.Arrays.stream(Struct.values()).filter(s -> s.place != null && s.road()).toList();
    /** Lado de las zonas en que se reparten los accesos para encontrarlos deprisa. */
    private static final int ZONE = 256;

    private final WorldPlan w;
    private final java.util.EnumMap<Struct, Memo<List<Way>>> ways = new java.util.EnumMap<>(Struct.class);
    private final Memo<List<Way>> zones = new Memo<>(k -> zone(Memo.a(k), Memo.b(k)));

    Access(WorldPlan w) {
        this.w = w;
        for (Struct s : TYPES) ways.put(s, new Memo<>(k -> {
            List<Way> l = new ArrayList<>(1);
            for (Landmarks.Spot p = w.landmarks.first(s, Memo.a(k), Memo.b(k)); p != null; p = p.alt) l.add(new Way(p));
            return List.copyOf(l);
        }));
    }

    /** El acceso de un sitio. Cada celda tiene uno por candidato, y solo sale el del que se confirma. */
    public final class Way {
        public final Landmarks.Spot spot;
        /** Entrada, y hacia dónde se sale de ella. */
        final int gx, gz, dx, dz, hw;
        /** Distancia en línea recta a la ciudad o carretera más próxima, a ojo; más de REACH si no hay. */
        final double far;
        /** El camino queda a menos de PAD de alguna de las rectas de la entrada a estos puntos, y dentro del recuadro. */
        private final List<double[]> aims;
        private final int x0, z0, x1, z1;
        private Road raw, road;
        private volatile boolean tried, done;
        private volatile Boolean clear;
        /** Cómo acaba y qué trazados se descartaron, para las pruebas. */
        public String end = "sin planear", why = "";
        /** Milisegundos planeando las ciudades y carreteras de alrededor, y trazando. */
        public long wait, work;

        private Way(Landmarks.Spot s) {
            spot = s;
            int[] g = s.gate();
            Direction d = s.out();
            gx = g[0]; gz = g[1]; dx = d.getStepX(); dz = d.getStepZ(); hw = s.type.hw > 60 ? 5 : 4;
            aims = aims(gx, gz);
            far = aims.isEmpty() ? 1e9 : aims.get(0)[2];
            int[] b = {Math.min(gx - LOST, s.x0) - 60, Math.min(gz - LOST, s.z0) - 60, Math.max(gx + LOST, s.x0 + s.sizeX()) + 60, Math.max(gz + LOST, s.z0 + s.sizeZ()) + 60};
            for (double[] a : aims) { b[0] = Math.min(b[0], (int) a[0] - PAD); b[1] = Math.min(b[1], (int) a[1] - PAD); b[2] = Math.max(b[2], (int) a[0] + PAD); b[3] = Math.max(b[3], (int) a[1] + PAD); }
            x0 = b[0]; z0 = b[1]; x1 = b[2]; z1 = b[3];
        }

        private boolean in(double x, double z, int m) {
            if (x < x0 - m || x > x1 + m || z < z0 - m || z > z1 + m) return false;
            if (Math.hypot(x - gx, z - gz) < LOST + 60 + m) return true;
            for (double[] a : aims) {
                double ux = a[0] - gx, uz = a[1] - gz, q = ux * ux + uz * uz, f = q == 0 ? 0 : Math.max(0, Math.min(1, ((x - gx) * ux + (z - gz) * uz) / q));
                if (Math.hypot(x - gx - ux * f, z - gz - uz * f) < PAD + m) return true;
            }
            return false;
        }

        private boolean before(Way o) {
            int c = Integer.compare(spot.type.ordinal(), o.spot.type.ordinal());
            if (c == 0) c = Integer.compare(spot.gx, o.spot.gx);
            if (c == 0) c = Integer.compare(spot.gz, o.spot.gz);
            return c < 0;
        }

        /** Primera vuelta: solo con ciudades y carreteras. */
        private Road raw() {
            if (!tried) synchronized (aims) {
                if (!tried) { if (w.landmarks.at(spot.type, spot.gx, spot.gz) == spot) raw = new Plan(this, List.of()).make(); else end = "sitio descartado"; tried = true; }
            }
            return raw;
        }

        private boolean arrives(Road r) { return r != null && (r.into != null || !r.ends().isEmpty()); }

        /** Los anteriores a este que pueden pasar a menos de m de la carretera r, o de cualquiera de sus rectas si es null. */
        private List<Way> rivals(Road r, int m) {
            List<Way> l = new ArrayList<>();
            java.util.function.BiConsumer<Double, Double> at = (x, z) -> { for (Way q : maybe((int) (double) x, (int) (double) z, m)) if (q.before(this) && !l.contains(q)) l.add(q); };
            if (r != null) for (int i = 0; i < r.n; i += 40) at.accept((double) r.x[i], (double) r.z[i]);
            else { at.accept((double) gx, (double) gz); for (double[] a : aims) for (double f = 0; f <= 1; f += 100 / Math.max(100, a[2])) at.accept(gx + (a[0] - gx) * f, gz + (a[1] - gz) * f); }
            l.sort((a, b) -> a == b ? 0 : a.before(b) ? -1 : 1);
            return l;
        }

        /** ¿Vale el primer trazado tal cual, sin tropezar con los anteriores? */
        private boolean clear() {
            Boolean c = clear;
            if (c == null) { // calcularlo dos veces da lo mismo
                Road r = raw();
                c = arrives(r);
                if (c) for (Way q : rivals(r, 30)) { Road o = q.raw(); if (o != null && hit(r, o)) { c = false; break; } }
                clear = c;
            }
            return c;
        }

        /** La carretera, o null si el sitio no se confirma o no hay por dónde. La primera vez planea las ciudades y carreteras de alrededor. */
        public Road road() {
            if (!done) synchronized (this) {
                if (!done) {
                    Road r = raw();
                    if (!clear() && !end.equals("sitio descartado")) {
                        String e = end;
                        Road b = new Plan(this, rivals(null, 0)).make();
                        if (arrives(b) || !arrives(r)) r = b; else end = e + ", se cruza con otro";
                    }
                    road = r;
                    PLAN.add(work * 1_000_000);
                    if (r != null) FallenCities.LOG.debug("[FallenCities] acceso a {} en {} {}: {}, {} bloques en {} ms", spot.type.key, gx, gz, end, r.n, work);
                    done = true;
                }
            }
            return road;
        }
    }

    private static boolean hit(Road a, Road b) {
        for (int i = 0; i < a.n; i += 4) if (b.closest(a.x[i], a.z[i]) < a.hw + b.hw + 2) return true;
        return false;
    }

    /** Nanosegundos gastados en trazar; lo leen las pruebas. */
    public static final java.util.concurrent.atomic.LongAdder PLAN = new java.util.concurrent.atomic.LongAdder();

    /** {x, z, distancia} de los dos puntos más cercanos de la red, sin planear nada: el borde de una ciudad o la recta entre dos unidas. */
    private List<double[]> aims(int x, int z) {
        List<double[]> l = new ArrayList<>();
        for (Site s : w.sitesNear(x, z, REACH)) {
            double L = Math.max(1, Math.hypot(x - s.cx(), z - s.cz()));
            l.add(new double[]{s.cx() + (x - s.cx()) * s.R() / L, s.cz() + (z - s.cz()) * s.R() / L, L - s.R()});
        }
        for (int[] q : w.legs(x, z)) {
            double ux = q[2] - q[0], uz = q[3] - q[1], f = Math.max(0, Math.min(1, ((x - q[0]) * ux + (z - q[1]) * uz) / (ux * ux + uz * uz))), px = q[0] + ux * f, pz = q[1] + uz * f, d = Math.hypot(x - px, z - pz);
            if (d <= REACH) l.add(new double[]{px, pz, d});
        }
        l.sort(Comparator.comparingDouble(a -> a[2]));
        List<double[]> r = new ArrayList<>();
        for (double[] a : l) if (r.isEmpty() || r.size() < 2 && a[2] < r.get(0)[2] * 1.4 + 300 && Math.hypot(a[0] - r.get(0)[0], a[1] - r.get(0)[1]) > PAD) r.add(a);
        return r;
    }

    private List<Way> zone(int zx, int zz) {
        List<Way> l = new ArrayList<>();
        int x = zx * ZONE + ZONE / 2, z = zz * ZONE + ZONE / 2, m = ZONE / 2;
        for (Struct s : TYPES) {
            if (s.odds() == 0) continue;
            int g = s.gap(), q = REACH + PAD + m + Math.max(s.hw, s.hd);
            for (int j = Math.floorDiv(z - q, g); j <= Math.floorDiv(z + q, g); j++) for (int i = Math.floorDiv(x - q, g); i <= Math.floorDiv(x + q, g); i++) for (Way o : ways.get(s).get(Memo.key(i, j))) if (o.in(x, z, m * 3 / 2)) l.add(o);
        }
        l.sort((a, b) -> a == b ? 0 : a.before(b) ? -1 : 1);
        return l.isEmpty() ? List.of() : l;
    }

    /** Accesos que pueden pasar a menos de m, sin planearlos. */
    private List<Way> maybe(int x, int z, int m) {
        List<Way> l = null;
        for (int j = Math.floorDiv(z - m, ZONE); j <= Math.floorDiv(z + m, ZONE); j++) for (int i = Math.floorDiv(x - m, ZONE); i <= Math.floorDiv(x + m, ZONE); i++) for (Way o : zones.get(Memo.key(i, j))) {
            if (!o.in(x, z, m)) continue;
            if (l == null) l = new ArrayList<>(3);
            if (!l.contains(o)) l.add(o);
        }
        if (l == null) return List.of();
        l.sort((a, b) -> a == b ? 0 : a.before(b) ? -1 : 1);
        return l;
    }

    /** Accesos que pasan a menos de m del punto, en su orden. Puede planear ciudades y carreteras: fuera del hilo del servidor. */
    List<Road> near(int x, int z, int m) {
        if (!FCConfig.ROADS.get()) return List.of();
        List<Road> l = null;
        for (Way o : maybe(x, z, m)) {
            Road r = o.road();
            if (r == null || !r.reaches(x, z, m)) continue;
            if (l == null) l = new ArrayList<>(2);
            l.add(r);
        }
        return l == null ? List.of() : l;
    }

    /** Carreteras y ciudades a las que puede ir la línea eléctrica de un sitio: las mismas que mira su acceso. */
    boolean around(Landmarks.Spot s, double x, double z) { Way o = of(s); return o != null && o.in(x, z, 0); }

    /** Extremos del recuadro en que se mueve el acceso de un sitio: x0, z0, x1, z1. */
    int[] box(Landmarks.Spot s) { Way o = of(s); return new int[]{o.x0, o.z0, o.x1, o.z1}; }

    /** El acceso a esa estructura confirmada, para las pruebas. */
    public Way of(Landmarks.Spot s) {
        if (!ways.containsKey(s.type)) return null;
        for (Way o : ways.get(s.type).get(Memo.key(s.gx, s.gz))) if (o.spot == s) return o;
        return null;
    }

    /** La carretera de esa estructura, o null si no lleva o no hay por dónde. */
    public Road road(Landmarks.Spot s) { Way o = of(s); return o == null ? null : o.road(); }

    /* ---------- trazado ---------- */

    /** Dónde puede acabar: en el punto i de una carretera, llegando por el lado (nx, nz), o en el cruce de borde exit de una ciudad. */
    private record Goal(double x, double z, double nx, double nz, int y, Road road, City city, int[] exit, double d) {}

    /** Lo que se junta para trazar un acceso; se tira al acabar. */
    private final class Plan {
        /** Tramo recto en cada extremo. */
        int lead = 20;
        /** Donde ya se tropezó: la siguiente búsqueda lo rodea. */
        final List<double[]> sore = new ArrayList<>();
        final Way o;
        final Landmarks.Spot s;
        final Terrain t = w.t;
        final List<Site> sites;
        /** Carreteras del recuadro: las grandes y los accesos anteriores. */
        final java.util.Set<Road> roads = new java.util.LinkedHashSet<>();
        final List<Landmarks.Spot> spots;
        final List<City> cities = new ArrayList<>();
        final List<int[]> posts = new ArrayList<>(); // x0, z0, x1, z1, radio: apoyos de tendidos y pilares

        /** Accesos anteriores en los que no se puede desembocar: puede que acaben yendo por otro lado. */
        final java.util.Set<Road> unsure = new java.util.HashSet<>();

        Plan(Way o, List<Way> others) {
            long t0 = System.nanoTime();
            this.o = o; s = o.spot;
            int cx = (o.x0 + o.x1) / 2, cz = (o.z0 + o.z1) / 2, m = Math.max(o.x1 - o.x0, o.z1 - o.z0) / 2;
            sites = w.sitesNear(cx, cz, m + 200);
            for (int x = o.x0 + 100; x < o.x1 + 100; x += 200) for (int z = o.z0 + 100; z < o.z1 + 100; z += 200) if (o.in(x, z, 60)) roads.addAll(w.mainRoads(x, z, 100));
            for (Way q : others) { Road r = q.raw(); if (r != null && roads.add(r) && !q.clear()) unsure.add(r); }
            roads.removeIf(r -> !r.reaches(cx, cz, m));
            spots = w.landmarks.sites(cx, cz, m);
            for (Road r : roads) {
                for (City c : r.ends()) if (!cities.contains(c)) cities.add(c);
                if (r.power != null) for (PowerLine.Support p : r.power.supports) if (o.in(p.x(), p.z(), 0)) posts.add(new int[]{p.x(), p.z(), p.x() + (p.state() == PowerLine.State.FALLEN ? p.fx() * p.h() : 0), p.z() + (p.state() == PowerLine.State.FALLEN ? p.fz() * p.h() : 0), p.model().pad + 2});
            }
            for (City c : cities) { Cable k = w.cableNear(c.cx, c.cz); if (k != null) for (int[] p : k.p) posts.add(new int[]{p[0], p[1], p[0], p[1], 6}); }
            o.wait += (System.nanoTime() - t0) / 1_000_000;
        }

        double ground(double x, double z) { double v = t.at(x, z); for (City c : cities) v += c.shift((int) x, (int) z); return v; }

        /** Terreno ya con los taludes del recinto, y calzada que nunca se sale de ellos: LandmarkGen los hace después de dibujar las calles. */
        final Road.Ground land = new Road.Ground() {
            @Override public double at(double x, double z) {
                double v = ground(x, z), e = s.dist(x, z);
                return e > s.apron() ? v : Math.max(s.door - s.fall(e), Math.min(s.door + s.fall(e), v));
            }

            @Override public double keep(double v, double x, double z) {
                double e = s.dist(x, z), f = Math.max(0, s.fall(e) - 2.2);
                return e > s.apron() ? v : Math.max(s.door - f, Math.min(s.door + f, v));
            }
        };

        Road make() {
            long t0 = System.nanoTime();
            List<Goal> l = o.aims.isEmpty() ? new ArrayList<>() : goals();
            long t1 = System.nanoTime();
            Road r = find(l);
            if (r == null) r = lost();
            o.wait += (t1 - t0) / 1_000_000; o.work += (System.nanoTime() - t1) / 1_000_000;
            return r;
        }

        private Road find(List<Goal> all) {
            if (all.isEmpty()) { o.why += " sin destinos"; return null; }
            double near = all.get(0).d;
            o.why += " destinos " + all.size() + " a " + (int) near + ":";
            for (int k = 0; k < Math.min(4, all.size()); k++) { // casi delante de la puerta: una curva basta
                Goal g = all.get(k);
                if (g.d > 170) break;
                double b = g.d / 3;
                Road r = road(g, List.of(new double[]{o.gx, o.gz}, new double[]{o.gx + o.dx * b, o.gz + o.dz * b}, new double[]{g.x + g.nx * b, g.z + g.nz * b}, new double[]{g.x, g.z}));
                if (r != null) return r;
            }
            sore.clear();
            List<Goal> l = new ArrayList<>(all.subList(0, Math.min(12, all.size())));
            java.util.Map<Goal, Integer> fails = new java.util.HashMap<>();
            for (int k = 0; k < 9; k++) {
                if (l.isEmpty()) { if (all.size() <= 12) break; l.addAll(all.subList(12, all.size())); all = List.of(); }
                lead = k % 3 == 2 ? 11 : 20;
                List<double[]> p = route(l, near > 500 && k % 3 != 2 ? 2 : 1);
                if (p == null) { o.why += " sin camino"; break; }
                double[] e = p.get(p.size() - 1);
                Goal g = l.stream().filter(q -> q.x == e[0] && q.z == e[1]).findFirst().orElseThrow();
                Road r = road(g, p);
                if (r != null) return r;
                double[] b = sore.isEmpty() ? null : sore.get(sore.size() - 1);
                if (fails.merge(g, 1, Integer::sum) > 2 || b == null || Math.hypot(b[0] - g.x, b[1] - g.z) < 80) l.remove(g);
            }
            return null;
        }

        /** Destinos posibles, del más cercano al más lejano en línea recta. */
        private List<Goal> goals() {
            List<Goal> l = new ArrayList<>();
            for (Road r : roads) {
                if (unsure.contains(r)) continue;
                List<Goal> own = new ArrayList<>();
                for (int ask = 0; ask < 3 && own.size() < 12; ask++) for (int i = 40; i < r.n - 40; i += 5) {
                    double d = Math.hypot(r.x[i] - o.gx, r.z[i] - o.gz);
                    if (!o.in(r.x[i], r.z[i], -40)) continue;
                    Goal g = junction(r, i, d + ask * 100, ask);
                    if (g != null) own.add(g);
                }
                spread(own, l, 8, 70);
            }
            for (Site a : sites) {
                double L = Math.hypot(o.gx - a.cx(), o.gz - a.cz());
                if (L - a.R() * 1.1 > Math.min(REACH, o.far + 500) || !o.in(a.cx() + (o.gx - a.cx()) * a.R() / L, a.cz() + (o.gz - a.cz()) * a.R() / L, 200)) continue;
                City c = w.cityAt(a);
                if (!cities.contains(c)) cities.add(c);
                List<Goal> own = new ArrayList<>();
                for (Direction e : Direction.Plane.HORIZONTAL) {
                    int f = (o.gx - c.cx) * e.getStepX() + (o.gz - c.cz) * e.getStepZ(), v = (int) (a.R() * .8);
                    if (f < a.R()) continue;
                    boolean ax = e.getStepX() != 0;
                    int side = ax ? o.gz - c.cz : o.gx - c.cx;
                    side = Math.max(-v, Math.min(v, side));
                    int[] g = Quarry.exit(c, e, ax ? o.gx : c.cx + side, ax ? c.cz + side : o.gz);
                    if (g == null) continue;
                    double px = g[0], pz = g[1];
                    if (!o.in(px, pz, -40) || roads.stream().anyMatch(r -> r.closest(px + g[3] * 14, pz + g[4] * 14) < 26)) continue;
                    own.add(new Goal(px, pz, g[3], g[4], g[2], null, c, g, Math.hypot(px - o.gx, pz - o.gz)));
                }
                spread(own, l, 2, 40);
            }
            l.sort(Comparator.comparingDouble(Goal::d));
            return l.size() > 30 ? new ArrayList<>(l.subList(0, 30)) : l;
        }

        /** Los más cercanos, separados entre sí. */
        private static void spread(List<Goal> own, List<Goal> to, int max, int gap) {
            own.sort(Comparator.comparingDouble(Goal::d));
            List<Goal> l = new ArrayList<>();
            for (Goal g : own) { if (l.size() == max) break; if (l.stream().allMatch(q -> Math.hypot(q.x - g.x, q.z - g.z) >= gap)) l.add(g); }
            to.addAll(l);
        }

        /**
         * Enlace en T con el punto i de esa carretera, por el lado de la entrada: tramo llano, a ras de suelo y sin parcelas ni torres en la boca.
         * ask = 1 admite cualquier ladera y peor calzada; 2, también sobre un puente.
         */
        private Goal junction(Road r, int i, double d, int ask) {
            int flat = ask == 0 ? 8 : 5;
            for (int k = -12; k <= 12; k++) if (r.mode[i + k] != City.ROAD && (ask < 2 || r.mode[i + k] != City.BRIDGE) || r.quality[i + k] > (ask == 0 ? 3 : 4) || Math.abs(k) <= flat && r.h2[i + k] != r.h2[i]) return null;
            if ((r.h2[i] & 1) != 0) return null;
            double tx = r.x[i + 5] - r.x[i - 5], tz = r.z[i + 5] - r.z[i - 5], q = Math.hypot(tx, tz), nx = -tz / q, nz = tx / q;
            if ((o.gx - r.x[i]) * nx + (o.gz - r.z[i]) * nz < 0) { nx = -nx; nz = -nz; }
            int y = r.h2[i] >> 1;
            for (int k = 14; k <= 54; k += 8) {
                double x = r.x[i] + nx * k, z = r.z[i] + nz * k;
                int e = t.near((int) x, (int) z) - y;
                if (ask == 0 && (e > 7 + k * .35 || k < 20 && e < -9) || ask > 0 && e > 16 + k * .5 || s.dist(x, z) < 6 || r.closest(x, z) < k - 4 || blocked(x, z, 6)) return null;
            }
            return new Goal(r.x[i] + nx * (r.hw - 2), r.z[i] + nz * (r.hw - 2), nx, nz, y, r, null, null, d);
        }

        /** ¿Hay aquí algo que una calzada no puede pisar, sin contar otras calzadas? m = margen además de su medio ancho. */
        private String blocker;

        private boolean blocked(double x, double z, int m) {
            int e = o.hw + m;
            blocker = "poste";
            for (int[] p : posts) { double ux = p[2] - p[0], uz = p[3] - p[1], q = ux * ux + uz * uz, f = q == 0 ? 0 : Math.max(0, Math.min(1, ((x - p[0]) * ux + (z - p[1]) * uz) / q)); if (Math.hypot(x - p[0] - ux * f, z - p[1] - uz * f) < e + p[4] - 2) return true; }
            blocker = "parcela";
            for (Road r : roads) for (Lot l : r.lots) if (x + e >= l.x0 && x - e <= l.x1 && z + e >= l.z0 && z - e <= l.z1) return true;
            blocker = "estructura";
            for (Landmarks.Spot q : spots) if (q != s && q.dist(x, z) < e + 8 && w.landmarks.at(q.type, q.gx, q.gz) == q) return true;
            int a = (int) x, b = (int) z;
            blocker = w.railBlocks(a, b, e) ? "vía" : "central";
            return w.railBlocks(a, b, e) || w.plants.near(a, b, e + 20) || w.dams.near(a, b, e + 6) != null;
        }

        private double town(double x, double z) { double v = 9; for (Site a : sites) v = Math.min(v, City.dist(a.seed(), a.R(), x - a.cx(), z - a.cz())); return v; }

        /** Recorrido desde la entrada al destino que salga más corto y llano. */
        private List<double[]> route(List<Goal> l, int u) {
            int G = 16 * u, gx0 = Math.floorDiv(o.x0, G), gz0 = Math.floorDiv(o.z0, G), n = Math.floorDiv(o.x1, G) - gx0 + 1, m = Math.floorDiv(o.z1, G) - gz0 + 1, out = lead * 2 + G / 2;
            java.util.BitSet busy = new java.util.BitSet();
            for (Road r : roads) for (int i = 0; i < r.n; i += 8) if (o.in(r.x[i], r.z[i], 30)) for (int j = -2; j <= 2; j++) for (int k = -2; k <= 2; k++) {
                int a = Math.round(r.x[i] / G) + j - gx0, b = Math.round(r.z[i] / G) + k - gz0;
                if (a >= 0 && b >= 0 && a < n && b < m && Math.hypot((a + gx0) * G - r.x[i], (b + gz0) * G - r.z[i]) < r.hw + o.hw + 14) busy.set(b * n + a);
            }
            int st = cell(o.gx + o.dx * out, o.gz + o.dz * out, G, gx0, gz0, n, m);
            int[] ends = new int[l.size()];
            for (int k = 0; k < ends.length; k++) { Goal g = l.get(k); ends[k] = cell(g.x + g.nx * out, g.z + g.nz * out, G, gx0, gz0, n, m); }
            List<Integer> p = Road.seek(t, u, gx0, gz0, n, m, st, ends, (x, z) -> {
                if (!o.in(x, z, 0)) return 200;
                double v = 0;
                for (double[] a : sore) if (Math.hypot(a[0] - x, a[1] - z) < 44) v += 30;
                if (busy.get(((int) (z / G) - gz0) * n + (int) (x / G) - gx0)) v += 25;
                if (town(x, z) < 1.12 || s.dist(x, z) < o.hw + 18 || blocked(x, z, 8)) v += 40;
                return v;
            });
            if (p == null) return null;
            Goal g = null;
            for (int k = 0; k < ends.length && g == null; k++) if (ends[k] == p.get(0)) g = l.get(k);
            List<double[]> q = new ArrayList<>();
            q.add(new double[]{g.x, g.z}); q.add(new double[]{g.x + g.nx * lead, g.z + g.nz * lead}); q.add(new double[]{g.x + g.nx * lead * 2, g.z + g.nz * lead * 2});
            for (int k = 1, c = 1; k < p.size() - 1; k++, c++) if (c % (u == 2 ? 2 : 3) == 0 || u == 2 && (k < 5 || k > p.size() - 6)) q.add(new double[]{(p.get(k) % n + gx0) * G, (p.get(k) / n + gz0) * G});
            for (int k = 2; k >= 0; k--) q.add(new double[]{o.gx + o.dx * lead * k, o.gz + o.dz * lead * k});
            java.util.Collections.reverse(q);
            return q;
        }

        private static int cell(double x, double z, int G, int gx0, int gz0, int n, int m) { return Math.max(0, Math.min(m - 1, (int) Math.round(z / G) - gz0)) * n + Math.max(0, Math.min(n - 1, (int) Math.round(x / G) - gx0)); }

        /** La carretera por esos puntos, de la entrada al destino; null si pisa algo o no da la cuesta. */
        private Road road(Goal g, List<double[]> p) {
            long seed = Rand.hash(s.seed, 0xACCE, 1);
            Road r;
            if (g.city != null) { // se traza desde la ciudad, que es la que ensancha la salida
                List<double[]> q = new ArrayList<>(p);
                java.util.Collections.reverse(q);
                r = Road.way(t, g.city, g.exit, null, q, g.y, s.door, o.hw, seed, land, false);
            } else r = Road.way(t, null, null, g.road, p, s.door, g.y, o.hw, seed, land, false);
            if (!fits(r, g)) return null;
            r.litter(g.city != null ? 40 : 24, r.n - 30);
            o.end = g.city != null ? "hasta " + g.city.name : "enlaza en " + (int) g.x + " " + (int) g.z;
            return r;
        }

        private boolean fits(Road r, Goal g) {
            now = r; at = -1;
            int n = r.n, wet = 0;
            if (n > LONG || r.h2[0] != 2 * (g.city != null ? g.y : s.door) || r.h2[n - 1] != 2 * (g.city != null ? s.door : g.y)) return no(n > LONG ? "largo" : "cota", n);
            for (int i = 0; i < n; i += 3) {
                int gate = g.city != null ? n - 1 - i : i, end = n - 1 - gate;
                double x = r.x[i], z = r.z[i];
                at = i;
                if (gate > 12 && s.dist(x, z) < o.hw + 3) return no("recinto", gate);
                if (end > 14 && gate > 6 && blocked(x, z, 1)) return no(blocker, gate);
                if (town(x, z) < 1.02 && (g.city == null || end > 60)) return no("ciudad", gate);
                if (g.road != null) for (int k = i + 60; k < n; k += 6) if (Math.hypot(x - r.x[k], z - r.z[k]) < 26) return no("cola", gate);
                wet = r.mode[i] == City.BRIDGE ? wet + 3 : 0;
                if (wet > (g.road == null && g.city == null ? 12 : WET)) return no("agua", gate);
                for (Road q : roads) if ((q != g.road || end > 34) && gate > 0 && q.closest(x, z) < q.hw + o.hw + 3) return no("otra calzada", gate);
            }
            return true;
        }

        /** Apunta por qué no vale un trazado, para las pruebas. */
        private boolean no(String s, int gate) { o.why += " " + s + "@" + gate; if (at >= 0) sore.add(new double[]{now.x[at], now.z[at]}); return false; }

        private Road now;
        private int at;

        /** Sin destino: sale de la entrada y se va borrando. */
        private Road lost() {
            Rand r = new Rand(Rand.hash(s.seed, 0xACCE, 2));
            for (int k = 0; k < 24; k++) {
                double a = Math.atan2(o.dz, o.dx) + r.d(-.3, .3) * (1 + k / 6), b = a + r.d(-.5, .5);
                int len = LOST - k * 7;
                double mx = o.gx + o.dx * 40 + Math.cos(a) * (len - 40) / 2, mz = o.gz + o.dz * 40 + Math.sin(a) * (len - 40) / 2, ex = mx + Math.cos(b) * (len - 40) / 2, ez = mz + Math.sin(b) * (len - 40) / 2;
                List<double[]> p = List.of(new double[]{o.gx, o.gz}, new double[]{o.gx + o.dx * 20, o.gz + o.dz * 20}, new double[]{o.gx + o.dx * 40, o.gz + o.dz * 40}, new double[]{mx, mz}, new double[]{ex, ez});
                int y = Math.max(t.sea + 1, (int) Math.round(land.at(ex, ez)));
                Road q = Road.way(t, null, null, null, p, s.door, y, o.hw, Rand.hash(s.seed, 0xACCE, 1), land, true);
                if (fits(q, new Goal(ex, ez, 0, 0, q.h2[q.n - 1] >> 1, null, null, null, 0))) { o.end = "se pierde"; return q; }
            }
            o.end = "sin salida";
            return null;
        }
    }
}
