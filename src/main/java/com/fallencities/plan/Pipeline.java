package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.FallenCities;
import com.fallencities.Struct;
import com.fallencities.util.Memo;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.core.Direction;

/**
 * Tuberías larguísimas entre plantas industriales (refinerías, depuradoras y centrales nucleares). Van las últimas: solo consultan a lo demás.
 * Cada planta saca como mucho una, hacia la planta más cercana. Trazado en tramos rectos en X o en Z, sobre una malla de {@link #G} bloques;
 * la altura sigue al terreno con pendiente limitada, subiendo antes de cada cuesta en vez de enterrarse; solo los montes muy altos se cruzan en túnel.
 * Sobre el agua solo hace cruces rectos y cortos: si no los hay, rodea por tierra o no se construye.
 */
public final class Pipeline {
    /** Separación de la malla del trazado y lo más que se aparta este del rectángulo que forman los dos extremos. */
    private static final int G = 48, MARGIN = 384;
    /** Largo mínimo en línea recta, tramo recto de salida de cada planta y holgura del eje sobre el suelo. */
    private static final int MIN = 500, LEAD = 56, UP = 4;
    /** Lo que sube o baja como mucho por bloque. */
    private static final double SLOPE = .6;
    /** Lo más seguido y lo más en total que va sobre el agua, lo que cuesta un codo y cada cuántos bloques se mira el suelo al trazar. */
    private static final int WET = 128, WET_ALL = 288, TURN = 8, LOOK = 16;
    /** Cuesta arriba: cuánto puede ir el eje por debajo del suelo que se avecina y cuánto como mucho sobre el que tiene debajo antes de hacer túnel. */
    private static final int SINK = 3, STILT = 16;
    /** Tramo llano junto a cada planta. */
    private static final int FLAT = 8;
    private static final int ZONE = 1024;
    /** Longitud de los trozos en que se reparte una línea entre los chunks. */
    public static final int SEG = 8;
    public static final LongAdder NANOS = new LongAdder();

    private final WorldPlan w;

    Pipeline(WorldPlan w) { this.w = w; }

    /** Planta de un extremo: su clase (null = central nuclear), celda, rectángulo del recinto, cota y el lado por el que no se conecta. */
    private record Node(Struct type, int gx, int gz, int x0, int z0, int sx, int sz, int g, Direction front) {
        int x() { return x0 + sx / 2; }
        int z() { return z0 + sz / 2; }
        long key() { return Rand.hash(type == null ? 1 : 2 + type.ordinal(), gx, gz); }
    }

    /** Estación de bombeo: punto de la línea, cota de su suelo y dirección de la tubería allí. */
    public record Station(int i, int g) {}

    public static final class Line {
        public final long seed;
        /** Un punto por bloque: el eje de la tubería. */
        public final int n;
        public final int[] x, y, z;
        /** Cruza una carretera o una vía (sin apoyos) y tramo reventado (sin tubo). */
        public final boolean[] road, broken;
        /** El extremo entra en un tanque: el tubo sigue dentro de la planta, sin bajada ni llave. */
        public boolean flush0, flush1;
        public final List<Station> stations = new ArrayList<>();
        final int x0, z0, x1, z1;
        /** Trozos de {@link #SEG} puntos que pueden tocar cada chunk. */
        private final Map<Long, int[]> chunks = new HashMap<>();

        private Line(long seed, int[] x, int[] y, int[] z, boolean[] road) {
            this.seed = seed; this.x = x; this.y = y; this.z = z; this.road = road; n = x.length; broken = new boolean[n];
            int a = x[0], b = z[0], c = a, d = b;
            for (int i = 0; i < n; i++) { a = Math.min(a, x[i]); b = Math.min(b, z[i]); c = Math.max(c, x[i]); d = Math.max(d, z[i]); }
            x0 = a; z0 = b; x1 = c; z1 = d;
        }

        private void index() {
            Map<Long, List<Integer>> m = new HashMap<>();
            for (int s = 0; s * SEG < n; s++) {
                int a = x[s * SEG], b = z[s * SEG], c = a, d = b;
                for (int i = s * SEG; i < Math.min(n, (s + 1) * SEG); i++) { a = Math.min(a, x[i]); b = Math.min(b, z[i]); c = Math.max(c, x[i]); d = Math.max(d, z[i]); }
                for (int i = (a - 5) >> 4; i <= (c + 5) >> 4; i++) for (int j = (b - 5) >> 4; j <= (d + 5) >> 4; j++) m.computeIfAbsent(Memo.key(i, j), k -> new ArrayList<>()).add(s);
            }
            m.forEach((k, v) -> chunks.put(k, v.stream().mapToInt(i -> i).toArray()));
            // las estaciones y sus escaleras salen más que la franja del tubo
            for (Station s : stations) for (int i = (x[s.i()] - 24) >> 4; i <= (x[s.i()] + 24) >> 4; i++) for (int j = (z[s.i()] - 24) >> 4; j <= (z[s.i()] + 24) >> 4; j++) chunks.putIfAbsent(Memo.key(i, j), new int[0]);
        }

        /** Trozos que tocan el chunk, o null. */
        public int[] segments(int cx, int cz) { return chunks.get(Memo.key(cx, cz)); }

        /** Eje de la tubería en el punto i: verdadero si va de este a oeste. */
        public boolean alongX(int i) { return i + 1 < n ? x[i + 1] != x[i] : x[i] != x[i - 1]; }
    }

    /* ---------- consulta ---------- */

    private final Memo<List<Line>> zones = new Memo<>(k -> zone(Memo.a(k), Memo.b(k)));

    /** Líneas que pasan por la zona del chunk. Puede planear: fuera del hilo del servidor. */
    public List<Line> near(int x, int z) { return Struct.PIPELINE.on() ? zones.get(Memo.key(Math.floorDiv(x, ZONE), Math.floorDiv(z, ZONE))) : List.of(); }

    /** ¿Pasa una tubería a menos de m? */
    public boolean close(int x, int z, int m) {
        for (Line l : near(x, z)) {
            if (x < l.x0 - m || x > l.x1 + m || z < l.z0 - m || z > l.z1 + m) continue;
            for (int i = 0; i < l.n; i += 4) if (Math.abs(l.x[i] - x) <= m && Math.abs(l.z[i] - z) <= m) return true;
        }
        return false;
    }

    private List<Line> zone(int i, int j) {
        long t = System.nanoTime();
        int zx0 = i * ZONE, zz0 = j * ZONE, zx1 = zx0 + ZONE, zz1 = zz0 + ZONE, max = FCConfig.PIPE_LENGTH.get();
        List<Line> out = new ArrayList<>();
        List<Node> all = nodes(zx0 + ZONE / 2, zz0 + ZONE / 2, ZONE / 2 + max + MARGIN);
        long spots = System.nanoTime() - t;
        for (Node a : all) {
            // confirmar plantas planea carreteras: solo las que, con alguna candidata, podrían pasar por la zona
            if (!between(a, a, zx0, zz0, zx1, zz1) && nodes(a.x(), a.z(), max).stream().noneMatch(b -> Math.hypot(b.x() - a.x(), b.z() - a.z()) <= max && between(a, b, zx0, zz0, zx1, zz1))) continue;
            Node b = partner(a);
            if (b == null || !between(a, b, zx0, zz0, zx1, zz1)) continue;
            Line l = lines.get(a.key()).of(a, b);
            if (l != null && l.x0 - 8 < zx1 && l.x1 + 8 >= zx0 && l.z0 - 8 < zz1 && l.z1 + 8 >= zz0) out.add(l);
        }
        t = System.nanoTime() - t;
        NANOS.add(t);
        if (t > 50_000_000) FallenCities.LOG.info("[FallenCities] tuberías de la zona {},{}: {} en {} ms ({} en buscar plantas)", i, j, out.size(), t / 1_000_000, spots / 1_000_000);
        return List.copyOf(out);
    }

    /** Para las pruebas: las plantas a menos de r, con quién se emparejan y qué pasa al trazar. */
    public List<String> report(int x, int z, int r) {
        List<String> l = new ArrayList<>();
        for (Node a : nodes(x, z, r)) {
            Node p = confirm(a), b = partner(a);
            l.add((a.type == null ? "nuclear" : a.type.key) + " " + a.x() + "," + a.z() + (p == null ? " no se construye" : b == null ? " no saca tubería" : " -> " + b.x() + "," + b.z() + (route(port(p, b), port(b, p)) == null ? " (sin camino)" : " (vale)")));
        }
        return l;
    }

    /* ---------- parejas ---------- */

    private static boolean between(Node a, Node b, int x0, int z0, int x1, int z1) {
        return Math.min(a.x(), b.x()) - MARGIN <= x1 && Math.max(a.x(), b.x()) + MARGIN >= x0 && Math.min(a.z(), b.z()) - MARGIN <= z1 && Math.max(a.z(), b.z()) + MARGIN >= z0;
    }

    private static final Struct[] PLANTS = {Struct.REFINERY, Struct.WATERWORKS};

    /** Plantas elegidas a menos de r en cada eje. No planea carreteras. */
    private List<Node> nodes(int x, int z, int r) {
        List<Node> l = new ArrayList<>();
        for (Struct s : PLANTS) {
            int g = s.gap();
            if (s.odds() == 0) continue;
            for (int j = Math.floorDiv(z - r, g); j <= Math.floorDiv(z + r, g); j++) for (int i = Math.floorDiv(x - r, g); i <= Math.floorDiv(x + r, g); i++) {
                Landmarks.Spot p = w.landmarks.first(s, i, j);
                if (p != null && Math.abs(p.x - x) <= r && Math.abs(p.z - z) <= r) l.add(node(p));
            }
        }
        int g = w.spacing;
        for (int j = Math.floorDiv(z - r, g) - 1; j <= Math.floorDiv(z + r, g) + 1; j++) for (int i = Math.floorDiv(x - r, g) - 1; i <= Math.floorDiv(x + r, g) + 1; i++) {
            Plants.Plant p = w.plants.spotAt(i, j);
            if (p != null && Math.abs(p.x() - x) <= r && Math.abs(p.z() - z) <= r) l.add(new Node(null, i, j, p.x0, p.z0, p.size, p.size, p.g, p.front));
        }
        return l;
    }

    private static Node node(Landmarks.Spot p) { return new Node(p.type, p.gx, p.gz, p.x0, p.z0, p.sizeX(), p.sizeZ(), p.g, p.front); }

    /** La planta ya confirmada, o null si al final no se construye. */
    private Node sure(Node n) {
        if (n.type == null) {
            Plants.Plant p = w.plants.at(n.gx, n.gz);
            return p == null ? null : n;
        }
        Landmarks.Spot p = w.landmarks.at(n.type, n.gx, n.gz);
        return p == null ? null : node(p);
    }

    private final ConcurrentHashMap<Long, Optional<Node>> sured = new ConcurrentHashMap<>(), partners = new ConcurrentHashMap<>();

    /** La planta ya confirmada, o null si al final no se construye. Puede planear carreteras. */
    private Node confirm(Node n) {
        Optional<Node> o = sured.get(n.key());
        if (o == null) sured.put(n.key(), o = Optional.ofNullable(sure(n)));
        return o.orElse(null);
    }

    /** La planta construida más cercana a la que puede salir una tubería desde a, o null si no le toca o no hay. */
    private Node choose(Node a) {
        Optional<Node> o = partners.get(a.key());
        if (o != null) return o.orElse(null);
        Node best = null, from = new Rand(Rand.hash(w.seed ^ 0x9199L, a.gx, a.gz, (int) a.key())).chance(FCConfig.PIPE_CHANCE.get()) ? confirm(a) : null;
        if (from != null) {
            int max = FCConfig.PIPE_LENGTH.get();
            List<Node> l = nodes(from.x(), from.z(), max);
            l.removeIf(b -> { double q = Math.hypot(b.x() - from.x(), b.z() - from.z()); return b.key() == a.key() || q < MIN || q > max; });
            l.sort(Comparator.comparingDouble(b -> Math.hypot(b.x() - from.x(), b.z() - from.z())));
            for (int i = 0; i < l.size() && best == null; i++) best = confirm(l.get(i));
        }
        partners.put(a.key(), Optional.ofNullable(best));
        return best;
    }

    /** Planta a la que sale la tubería de a; si las dos se eligen entre sí, solo la saca una. */
    private Node partner(Node a) {
        Node b = choose(a);
        if (b == null) return null;
        Node back = choose(b);
        return back != null && back.key() == a.key() && b.key() < a.key() ? null : b;
    }

    private final class Once {
        private Line line;
        private boolean done;

        synchronized Line of(Node a, Node b) {
            if (!done) {
                long t = System.nanoTime();
                Node p = confirm(a);
                line = p == null ? null : build(p, b);
                done = true;
                if (line != null) FallenCities.LOG.info("[FallenCities] tubería de {},{} a {},{}: {} bloques, {} estaciones, en {} ms", p.x(), p.z(), b.x(), b.z(), line.n, line.stations.size(), (System.nanoTime() - t) / 1_000_000);
            }
            return line;
        }
    }

    private final Memo<Once> lines = new Memo<>(k -> new Once());

    /* ---------- trazado ---------- */

    /** Punto de conexión en el lado del recinto que mira hacia la otra planta (nunca el de la entrada): {x, z, dx, dz}. */
    private static int[] port(Node a, Node b) {
        Direction best = null;
        double v = -1e9;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (d == a.front || a.type == Struct.REFINERY && d != a.front.getCounterClockWise()) continue; // la del puerto solo tiene libre el lado de fuera
            double s = d.getStepX() * (b.x() - a.x()) + d.getStepZ() * (b.z() - a.z());
            if (s > v) { v = s; best = d; }
        }
        // a un cuarto del lado: las esquinas y el centro son de la luz y de los caminos
        int off = (best.getAxis() == Direction.Axis.X ? a.sz : a.sx) / 4;
        // en la refinería la toma ya está en el borde del recinto: el tubo sigue sin hueco
        int out = a.type == Struct.REFINERY ? 2 : 3;
        int x = best == Direction.WEST ? a.x0 - out : best == Direction.EAST ? a.x0 + a.sx - 1 + out : a.x() - off;
        int z = best == Direction.NORTH ? a.z0 - out : best == Direction.SOUTH ? a.z0 + a.sz - 1 + out : a.z() - off;
        return new int[]{x, z, best.getStepX(), best.getStepZ()};
    }

    private static int[] axis(int lo, int hi, int a, int b) {
        TreeSet<Integer> s = new TreeSet<>();
        for (int v = lo; v <= hi; v += G) if (Math.abs(v - a) >= G / 2 && Math.abs(v - b) >= G / 2) s.add(v);
        s.add(a); s.add(b);
        return s.stream().mapToInt(i -> i).toArray();
    }

    /** ¿Hay algo que rodear? Devuelve qué, o null. Solo cuentan las estructuras que se construyen de verdad. */
    private String taken(int x, int z) {
        if (w.tokyoNear(x, z, 60) || w.inCity(x, z, 48)) return "ciudad";
        if (w.stationBlocks(x, z, 32)) return "estación";
        if (w.plants.near(x, z, 34)) return "central";
        if (!w.landmarks.touching(x, z, 34).isEmpty()) return "estructura";
        if (w.bunkers.spotNear(x, z, 34) || !w.quarries.near(x, z, 34).isEmpty()) return "refugio o mina";
        if (w.farms.near(x, z, 56) != null) return "granja";
        // las casas de las carreteras y de los accesos: la calzada se cruza por encima, las parcelas se rodean
        for (Road o : w.wayRoads(x, z, 120)) for (Lot q : o.lots) if (x >= q.x0 - 28 && x <= q.x1 + 28 && z >= q.z0 - 28 && z <= q.z1 + 28) return "parcela";
        Mast m = w.mastNear(x, z);
        return m != null && Math.hypot(x - m.x(), z - m.z()) < 70 ? "torre" : null;
    }

    /** ¿Hay agua sobre el suelo en esa columna? */
    private boolean wet(int x, int z) { return w.t.near(x, z) < w.t.sea - 1; }

    /**
     * Lo que se encuentra un tramo recto, mirando el suelo cada {@link #LOOK} bloques: {agua seguida al llegar, agua en total, desnivel, coste del agua},
     * sumado a lo que ya se traía. Null si pasa de lo que se admite sobre el agua.
     */
    private double[] walk(int x0, int z0, int x1, int z1, double run, double all) {
        Terrain t = w.t;
        int len = Math.abs(x1 - x0) + Math.abs(z1 - z0), dx = Integer.signum(x1 - x0), dz = Integer.signum(z1 - z0);
        double up = 0, cost = 0, h = Math.max(t.near(x0, z0), t.sea);
        for (int q = 0; q < len; ) {
            int step = Math.min(LOOK, len - q);
            q += step;
            int y = t.near(x0 + dx * q, z0 + dz * q);
            up += Math.abs(Math.max(y, t.sea) - h);
            h = Math.max(y, t.sea);
            if (y < t.sea - 1) {
                run += step; all += step; cost += step / (y < t.sea - 14 ? 4. : 8.);
                if (run > WET || all > WET_ALL) return null;
            } else run = 0;
        }
        return new double[]{run, all, up, cost};
    }

    /** El camino menos malo de un puerto al otro, en tramos rectos, con pocos codos, ninguno sobre el agua, y cruces de agua cortos. Null si no lo hay. */
    private List<int[]> route(int[] p, int[] q) {
        int sx = p[0] + p[2] * LEAD, sz = p[1] + p[3] * LEAD, ex = q[0] + q[2] * LEAD, ez = q[1] + q[3] * LEAD;
        double[] lead = walk(p[0], p[1], sx, sz, 0, 0), tail = walk(q[0], q[1], ex, ez, 0, 0);
        if (lead == null || tail == null) return null;
        int[] xs = axis(Math.min(sx, ex) - MARGIN, Math.max(sx, ex) + MARGIN, sx, ex), zs = axis(Math.min(sz, ez) - MARGIN, Math.max(sz, ez) + MARGIN, sz, ez);
        int n = xs.length, m = zs.length;
        int[][] step = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        double[] cost = new double[n * m * 4], run = new double[n * m * 4], all = new double[n * m * 4];
        int[] from = new int[n * m * 4];
        byte[] bad = new byte[n * m];
        Arrays.fill(cost, 1e18);
        Arrays.fill(from, -1);
        int start = (Arrays.binarySearch(zs, sz) * n + Arrays.binarySearch(xs, sx)) * 4 + dir(p[2], p[3]), goal = Arrays.binarySearch(zs, ez) * n + Arrays.binarySearch(xs, ex), last = dir(-q[2], -q[3]), end = -1;
        PriorityQueue<double[]> open = new PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
        cost[start] = 0;
        run[start] = lead[0]; all[start] = lead[1];
        open.add(new double[]{0, start, 0});
        while (!open.isEmpty()) {
            double[] c = open.poll();
            int s = (int) c[1];
            if (c[2] > cost[s]) continue;
            int cell = s / 4, d = s % 4, i = cell % n, j = cell / n;
            if (cell == goal && d != (last + 2) % 4) { end = s; break; }
            boolean afloat = wet(xs[i], zs[j]);
            for (int k = 0; k < 4; k++) {
                if (k == (d + 2) % 4 || afloat && k != d) continue;
                int a = i + step[k][0], b = j + step[k][1];
                if (a < 0 || b < 0 || a >= n || b >= m) continue;
                int o = b * n + a, x = xs[a], z = zs[b];
                if (o != goal) {
                    if (bad[o] == 0) bad[o] = (byte) (taken(x, z) != null ? 2 : 1);
                    if (bad[o] == 2) continue;
                }
                double[] h = walk(xs[i], zs[j], x, z, run[s], all[s]);
                if (h == null) continue;
                if (o == goal) { // con el tramo de entrada: sin codo sobre el agua y sin pasarse
                    if (k != last && wet(x, z) || h[0] + tail[1] > WET || h[1] + tail[1] > WET_ALL) continue;
                }
                double len = Math.abs(x - xs[i]) + Math.abs(z - zs[j]), up = h[2] / Math.max(1, len);
                double v = len / G * (1 + up * 3 + up * up * 6) + h[3] + (k == d ? 0 : TURN);
                if (o == goal && k != last) v += TURN;
                int u = o * 4 + k;
                if (cost[s] + v < cost[u]) {
                    cost[u] = cost[s] + v; from[u] = s; run[u] = h[0]; all[u] = h[1];
                    open.add(new double[]{cost[u] + (double) (Math.abs(x - ex) + Math.abs(z - ez)) / G, u, cost[u]});
                }
            }
        }
        if (end < 0) {
            Map<String, Integer> why = new HashMap<>();
            for (int o = 0; o < n * m; o++) if (bad[o] == 2) why.merge(String.valueOf(taken(xs[o % n], zs[o / n])), 1, Integer::sum);
            FallenCities.LOG.info("[FallenCities] tubería sin camino de {},{} a {},{}: cerradas {} de {} casillas, sin cruce de agua corto o sin paso", p[0], p[1], q[0], q[1], why, n * m);
            return null;
        }
        List<int[]> l = new ArrayList<>();
        for (int s = end; s >= 0; s = from[s]) l.add(new int[]{xs[s / 4 % n], zs[s / 4 / n]});
        l.add(new int[]{p[0], p[1]});
        java.util.Collections.reverse(l);
        l.add(new int[]{q[0], q[1]});
        return l;
    }

    private static int dir(int dx, int dz) { return dx > 0 ? 0 : dz > 0 ? 1 : dx < 0 ? 2 : 3; }

    private Line build(Node a, Node b) {
        List<int[]> r = route(port(a, b), port(b, a));
        if (r == null) return null;
        // un punto por bloque, siempre en pasos rectos
        List<int[]> l = new ArrayList<>();
        int x = r.get(0)[0], z = r.get(0)[1];
        l.add(new int[]{x, z});
        for (int[] q : r) {
            while (x != q[0]) l.add(new int[]{x += Integer.signum(q[0] - x), z});
            while (z != q[1]) l.add(new int[]{x, z += Integer.signum(q[1] - z)});
        }
        int n = l.size();
        if (n < MIN) return null;
        int[] xs = new int[n], zs = new int[n];
        for (int i = 0; i < n; i++) { xs[i] = l.get(i)[0]; zs[i] = l.get(i)[1]; }
        Terrain t = w.t;
        // la rejilla del trazado no ve lo estrecho: se comprueba el agua del recorrido entero
        for (int i = 0, run = 0, all = 0; i < n; i += 4) {
            if (t.at(xs[i], zs[i]) < t.sea - 1) { run += 4; all += 4; } else run = 0;
            if (run > WET + 48 || all > WET_ALL + 96) {
                FallenCities.LOG.info("[FallenCities] tubería descartada de {},{} a {},{}: demasiado tramo sobre el agua", xs[0], zs[0], xs[n - 1], zs[n - 1]);
                return null;
            }
        }
        double[] y = new double[n], raw = new double[n];
        for (int i = 0; i < n; i++) raw[i] = Math.max(t.at(xs[i], zs[i]), t.sea) + UP;
        double sum = 0;
        int count = 0;
        for (int i = 0; i < 8 && i < n; i++) { sum += raw[i]; count++; }
        for (int i = 0; i < n; i++) {
            if (i + 8 < n) { sum += raw[i + 8]; count++; }
            if (i - 9 >= 0) { sum -= raw[i - 9]; count--; }
            y[i] = sum / count;
        }
        profile(y, a.g + UP - 1, b.g + UP - 1);
        boolean[] road = new boolean[n];
        cross(xs, zs, y, road);
        int[] h = new int[n];
        for (int i = 0; i < n; i++) h[i] = (int) Math.round(Math.min(t.roof - 8, y[i]));
        Line line = new Line(Rand.hash(w.seed ^ 0x919AL, a.x0, a.z0, b.x0 ^ b.z0), xs, h, zs, road);
        line.flush0 = a.type == Struct.REFINERY;
        line.flush1 = b.type == Struct.REFINERY;
        damage(line);
        stations(line);
        line.index();
        return line;
    }

    /**
     * De la altura deseada (el suelo suavizado más la holgura) a la de la tubería, con la pendiente limitada. En las cuestas empieza a subir antes, sobre
     * pilotes, para no meterse en el terreno; si el monte pide pilotes de más de {@link #STILT}, lo cruza en túnel. En los extremos, a la cota de la planta.
     */
    private static void profile(double[] y, double a, double b) {
        int n = y.length;
        double[] low = y.clone(), high = y.clone();
        low[0] = a; low[n - 1] = b;
        lower(low);
        for (int i = 1; i < n; i++) high[i] = Math.max(high[i], high[i - 1] - SLOPE);
        for (int i = n - 2; i >= 0; i--) high[i] = Math.max(high[i], high[i + 1] - SLOPE);
        for (int i = 0; i < n; i++) high[i] = Math.min(high[i] - SINK, y[i] + STILT);
        lower(high);
        for (int i = 0; i < n; i++) {
            double v = Math.max(low[i], high[i]), da = SLOPE * Math.max(0, i - FLAT), db = SLOPE * Math.max(0, n - 1 - FLAT - i);
            v = Math.max(a - da, Math.min(a + da, v));
            y[i] = Math.max(b - db, Math.min(b + db, v));
        }
    }

    private static void lower(double[] y) {
        for (int i = 1; i < y.length; i++) y[i] = Math.min(y[i], y[i - 1] + SLOPE);
        for (int i = y.length - 2; i >= 0; i--) y[i] = Math.min(y[i], y[i + 1] + SLOPE);
    }

    /** Pasa por encima de carreteras y vías, con rampas a cada lado. */
    private void cross(int[] x, int[] z, double[] y, boolean[] road) {
        int n = x.length;
        double[] need = new double[n];
        Set<Road> roads = new LinkedHashSet<>();
        Set<Rail> rails = new LinkedHashSet<>();
        for (int i = 0; i < n; i += 64) { roads.addAll(w.wayRoads(x[i], z[i], 120)); rails.addAll(w.railsNear(x[i], z[i], 120)); }
        Map<Long, List<double[]>> cells = new HashMap<>(); // puntos de calzadas y vías: {x, z, cota, medio ancho}
        for (Road o : roads) for (int k = 0; k < o.n; k += 2) put(cells, o.x[k], o.z[k], o.h2[k] / 2.0, o.hw + 3);
        for (Rail o : rails) { Rail.Route q = o.route(); for (int k = 0; k < q.x().length; k += 2) put(cells, q.x()[k], q.z()[k], q.y()[k] + 3, 7); }
        for (int i = 0; i < n; i++) {
            List<double[]> c = cells.get(Memo.key(x[i] >> 4, z[i] >> 4));
            if (c == null) continue;
            for (double[] q : c) if (Math.abs(q[0] - x[i]) <= q[3] && Math.abs(q[1] - z[i]) <= q[3]) {
                road[i] = true;
                if (y[i] - q[2] > -7) need[i] = Math.max(need[i], q[2] + 9); // muy por debajo, pasa en túnel
            }
        }
        for (int i = 1; i < n; i++) need[i] = Math.max(need[i], need[i - 1] - SLOPE);
        for (int i = n - 2; i >= 0; i--) need[i] = Math.max(need[i], need[i + 1] - SLOPE);
        for (int i = 0; i < n; i++) y[i] = Math.max(y[i], need[i]);
    }

    private static void put(Map<Long, List<double[]>> m, double x, double z, double y, int hw) {
        int cx = (int) Math.floor(x) >> 4, cz = (int) Math.floor(z) >> 4;
        double[] q = {x, z, y, hw};
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) m.computeIfAbsent(Memo.key(cx + i, cz + j), k -> new ArrayList<>(2)).add(q);
    }

    /** ¿Recto y a la misma mano entre i-m e i+m? */
    private static boolean straight(Line l, int i, int m) {
        return i - m >= 0 && i + m < l.n && Math.abs(l.x[i + m] - l.x[i - m]) + Math.abs(l.z[i + m] - l.z[i - m]) == 2 * m && (l.x[i + m] == l.x[i - m] || l.z[i + m] == l.z[i - m]);
    }

    /** Algún tramo reventado de vez en cuando. */
    private void damage(Line l) {
        Rand r = new Rand(l.seed ^ 0xB0CL);
        for (int i = 120; i < l.n - 120; i += r.i(180, 420)) {
            if (!r.chance(.6)) continue;
            int len = r.i(5, 13);
            for (int k = i; k < i + len; k++) if (!l.road[k]) l.broken[k] = true;
        }
    }

    /** Estaciones de bombeo cada pocos cientos de bloques, en llano, ladera u orilla. */
    private void stations(Line l) {
        Rand r = new Rand(l.seed ^ 0x57AL);
        for (int at = r.i(150, 350); at < l.n - 150; ) {
            boolean done = false;
            for (int k = 0; k < 240 && !done && at + k < l.n - 100; k += 6) {
                int i = at + k;
                if (!station(l, i)) continue;
                at = i + r.i(300, 600);
                done = true;
            }
            if (!done) at += 240;
        }
    }

    /**
     * Pone una estación en el punto i si cabe: su solera va a la cota del terreno más alto del recinto (nunca queda metida en él) y lo que
     * sobresale por abajo se apoya en cimientos o pilotes. Si el tubo pasa muy bajo, sube con rampas hasta salvarla.
     */
    private boolean station(Line l, int i) {
        if (!straight(l, i, 10)) return false;
        for (int q = i - 9; q <= i + 9; q++) if (l.road[q] || l.broken[q]) return false;
        boolean ax = l.alongX(i);
        // primero con la rejilla, barato; luego la cota buena con las alturas exactas
        int[] low = ground(l, i, ax, false);
        if (low == null || taken(l.x[i], l.z[i]) != null) return false;
        low = ground(l, i, ax, true);
        if (low == null) return false;
        int g = Math.max(low[1], w.t.sea), axis = Math.max(l.y[i], g + 3);
        if (axis - l.y[i] > 5 || axis - g > 10) return false;
        for (int q = i - 9; q <= i + 9; q++) if (l.y[q] > axis) return false;
        // ni encima de una calzada o una vía que pasen al lado
        for (Road o : w.wayRoads(l.x[i], l.z[i], 48)) for (int q = 0; q < o.n; q += 2) if (Math.abs(o.x[q] - l.x[i]) < o.hw + 11 && Math.abs(o.z[q] - l.z[i]) < o.hw + 11) return false;
        for (Rail o : w.railsNear(l.x[i], l.z[i], 48)) {
            Rail.Route t = o.route();
            for (int q = 0; q < t.x().length; q += 2) if (Math.abs(t.x()[q] - l.x[i]) < 14 && Math.abs(t.z()[q] - l.z[i]) < 14) return false;
        }
        for (int q = 0; q < l.n; q++) {
            int v = (int) Math.round(axis - SLOPE * Math.max(0, Math.abs(q - i) - 9));
            if (v > l.y[q]) l.y[q] = v;
        }
        l.stations.add(new Station(i, g));
        return true;
    }

    /** {lo más bajo, lo más alto} del suelo del recinto y un margen; null si el desnivel o el agua son demasiado para una estación. */
    private int[] ground(Line l, int i, boolean ax, boolean exact) {
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE, water = 0, all = 0;
        for (int u = -10; u <= 10; u += 4) for (int lat = -8; lat <= 8; lat += 4) {
            int x = l.x[i] + (ax ? u : lat), z = l.z[i] + (ax ? lat : u), g = exact ? w.t.exact(x, z) : (int) Math.round(w.t.at(x, z));
            lo = Math.min(lo, g); hi = Math.max(hi, g);
            if (g < w.t.sea - 1) water++;
            all++;
        }
        return hi - lo > 9 || lo < w.t.sea - 7 || water * 2 > all ? null : new int[]{lo, hi};
    }
}
