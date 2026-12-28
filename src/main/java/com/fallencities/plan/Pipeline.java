package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.FallenCities;
import com.fallencities.Struct;
import com.fallencities.build.Nuclear;
import com.fallencities.util.Memo;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Predicate;
import net.minecraft.core.Direction;

/**
 * Tuberías larguísimas entre plantas industriales (refinerías, depuradoras y centrales nucleares). Van las últimas: solo consultan a lo demás.
 * Cada planta saca como mucho una, hacia la más cercana a la que se llegue por un buen camino. Trazado en tramos rectos en X o en Z, sobre una malla de {@link #G} bloques;
 * la altura sigue al terreno con pendiente limitada, subiendo antes de cada cuesta en vez de enterrarse; solo los montes muy altos se cruzan en túnel.
 * Sobre el agua solo hace cruces rectos y cortos: si no los hay, rodea por tierra, prueba con otra planta o no se construye.
 */
public final class Pipeline {
    /** Separación de la malla del trazado y lo más que se aparta este del rectángulo que forman los dos extremos. */
    private static final int G = 48, MARGIN = 576;
    /** Largo mínimo en línea recta, tramo recto de salida de cada planta y holgura del eje sobre el suelo. */
    private static final int MIN = 500, LEAD = 36, UP = 4;
    /** Lo que sube o baja como mucho por bloque. */
    private static final double SLOPE = .6;
    /** Lo más seguido que va sobre el agua, lo que cuesta un codo (en casillas) y cada cuántos bloques se mira el suelo al trazar. */
    private static final int WET = 256, TURN = 8, LOOK = 16;
    /** Lo que cuesta un codo sobre el agua: solo compensa para seguir la costa al salir de una planta que da al mar. */
    private static final int SEATURN = 32;
    /** Recargo, en casillas, por pasar por donde puede haber una mina: situarla es lento, así que solo se hace si no hay rodeo. */
    private static final int MINE = 4;
    /** Con cuántas plantas prueba cada una, de más cerca a más lejos, y entre cuántos sitios elegidos las busca. */
    private static final int TRIES = 4, SITES = 12;
    /** Casillas que puede apartarse la línea definitiva de su boceto. */
    private static final int WIDE = 14;
    /** Cuesta arriba: cuánto puede ir el eje por debajo del suelo que se avecina y cuánto como mucho sobre el que tiene debajo antes de hacer túnel. */
    private static final int SINK = 3, STILT = 16;
    /** Tramo llano junto a cada planta. */
    private static final int FLAT = 8;
    private static final int ZONE = 1024;
    /** Longitud de los trozos en que se reparte una línea entre los chunks. */
    public static final int SEG = 8;
    /** Longitud de los trozos en que se miran los accesos que cruza una línea, lo que ocupa como mucho cada rampa y valor sin acceso. */
    private static final int LIFT = 64, RAMP = 48, NONE = -4096;
    public static final LongAdder NANOS = new LongAdder();

    private final WorldPlan w;

    Pipeline(WorldPlan w) { this.w = w; }

    /**
     * Planta de un extremo: su clase (null = central nuclear), celda, rectángulo del recinto, cota y el lado por el que no se conecta. area = recuadro de su
     * centro y el de todos sus suplentes: hasta confirmarla no se sabe en cuál acaba.
     */
    private record Node(Struct type, int gx, int gz, int x0, int z0, int sx, int sz, int g, Direction front, int[] area) {
        int x() { return x0 + sx / 2; }
        int z() { return z0 + sz / 2; }

        /** Del plano (frente al norte) al mundo, como en {@link Landmarks.Spot} y {@link Plants.Plant}. */
        int[] world(int u, int v) {
            return switch (front) { case EAST -> new int[]{x0 + sx - 1 - v, z0 + u}; case SOUTH -> new int[]{x0 + sx - 1 - u, z0 + sz - 1 - v}; case WEST -> new int[]{x0 + v, z0 + sz - 1 - u}; default -> new int[]{x0 + u, z0 + v}; };
        }

        /**
         * Punto de conexión: {x, z, dx, dz, tramo recto de salida, cuánto de él va dentro del recinto}. Siempre de frente al centro de la pared de un depósito que
         * tiene paso libre hasta la valla: el primer digestor de la depuradora, el segundo tanque de la central y la balsa cubierta de la gigante. El de la
         * refinería está en el borde del recinto, y de ahí al tanque sigue {@code gen.Terminal}.
         */
        int[] port() {
            if (type == Struct.REFINERY) {
                Direction d = front.getCounterClockWise();
                int x = d == Direction.WEST ? x0 - 2 : d == Direction.EAST ? x0 + sx + 1 : x(), z = d == Direction.NORTH ? z0 - 2 : d == Direction.SOUTH ? z0 + sz + 1 : z();
                return new int[]{x, z, d.getStepX(), d.getStepZ(), LEAD, 0};
            }
            boolean left = type != null || sx > Nuclear.S;
            int[] p = type != null ? world(10, 131) : left ? world(12, 249) : world(168, 109);
            int in = type != null ? 11 : left ? 13 : Nuclear.S - 168;
            Direction d = left ? front.getCounterClockWise() : front.getClockWise();
            return new int[]{p[0], p[1], d.getStepX(), d.getStepZ(), LEAD + in, in};
        }

        long key() { return Rand.hash(type == null ? 1 : 2 + type.ordinal(), gx, gz); }
    }

    /** Estación de bombeo: punto de la línea, cota de su suelo y dirección de la tubería allí. */
    public record Station(int i, int g) {}

    public static final class Line {
        public final long seed;
        /** Un punto por bloque: el eje de la tubería. La altura definitiva la da {@link #y(int)}. */
        public final int n;
        public final int[] x, z;
        private final int[] y;
        /** Cruza una carretera o una vía (sin apoyos). */
        private final boolean[] road;
        /** Tramo reventado (sin tubo). */
        public final boolean[] broken;
        /** Puntos de cada extremo que van dentro del recinto de su planta, hasta la pared del depósito en que entra. */
        public int in0, in1;
        public final List<Station> stations = new ArrayList<>();
        final int x0, z0, x1, z1;
        private final Access access;
        /**
         * Lo que suben los accesos a cada trozo de {@link #LIFT} puntos: cota mínima del eje, o {@link #NONE}, y si lo cruza ahí un acceso. Se mira al construir
         * cada chunk y no al planear la línea: habría que planear los accesos de todo su recorrido, y de los de alrededor hay que dibujar la calzada igualmente.
         */
        private final java.util.concurrent.atomic.AtomicReferenceArray<int[]> lifts;
        /** Trozos de {@link #SEG} puntos que pueden tocar cada chunk. */
        private final Map<Long, int[]> chunks = new HashMap<>();

        private Line(Access access, long seed, int[] x, int[] y, int[] z, boolean[] road) {
            this.access = access; this.seed = seed; this.x = x; this.y = y; this.z = z; this.road = road; n = x.length; broken = new boolean[n];
            int a = x[0], b = z[0], c = a, d = b;
            for (int i = 0; i < n; i++) { a = Math.min(a, x[i]); b = Math.min(b, z[i]); c = Math.max(c, x[i]); d = Math.max(d, z[i]); }
            x0 = a; z0 = b; x1 = c; z1 = d;
            lifts = new java.util.concurrent.atomic.AtomicReferenceArray<>((n + LIFT - 1) / LIFT);
        }

        /** Altura del eje en el punto i, ya por encima de los accesos que cruza. Puede planear accesos: fuera del hilo del servidor. */
        public int y(int i) { return Math.max(y[i], lift(i) >> 1); }

        /** ¿Pasa una calzada o una vía por debajo del punto i? */
        public boolean road(int i) { return road[i] || (lift(i) & 1) == 1; }

        /** ¿Se construye esa estación? No, si le pasa un acceso por encima. */
        public boolean stands(Station s) {
            for (int i = s.i - 14; i <= s.i + 14; i++) if ((lift(i) & 1) == 1 || lift(i) >> 1 > y[i]) return false;
            for (Road o : access.near(x[s.i], z[s.i], 24)) for (int q = 0; q < o.n; q += 2) if (Math.abs(o.x[q] - x[s.i]) < o.hw + 11 && Math.abs(o.z[q] - z[s.i]) < o.hw + 11) return false;
            return true;
        }

        private int lift(int i) {
            int k = i / LIFT;
            int[] v = lifts.get(k);
            if (v == null) lifts.set(k, v = raise(k * LIFT, Math.min(n, (k + 1) * LIFT))); // calcularlo dos veces da lo mismo
            return v[i % LIFT];
        }

        private int[] raise(int from, int to) {
            int[] v = new int[LIFT];
            Arrays.fill(v, NONE);
            int a = Math.max(0, from - RAMP), b = Math.min(n, to + RAMP), mid = (a + b) / 2;
            double[] need = new double[b - a];
            boolean[] over = new boolean[b - a];
            boolean any = false;
            for (Road o : access.near(x[mid], z[mid], (b - a) / 2 + 8)) for (int k = 0; k < o.n; k += 2) {
                if (Math.abs(o.x[k] - x[mid]) > b - a || Math.abs(o.z[k] - z[mid]) > b - a) continue;
                double top = o.h2[k] / 2.0;
                for (int i = a; i < b; i++) if (Math.abs(o.x[k] - x[i]) <= o.hw + 3 && Math.abs(o.z[k] - z[i]) <= o.hw + 3) {
                    any = over[i - a] = true;
                    // muy por debajo, pasa en túnel; y nunca más de lo que da la rampa desde el trozo de al lado
                    if (y[i] - top > -7) need[i - a] = Math.max(need[i - a], Math.min(top + 9, y[i] + SLOPE * (RAMP - 2)));
                }
            }
            if (!any) return v;
            for (int i = a; i < b; i++) if (need[i - a] > 0) for (int q = Math.max(from, i - RAMP); q < Math.min(to, i + RAMP); q++) {
                // junto a las plantas no sube: el tubo tiene que entrar por su sitio
                double end = Math.min(y[0] + SLOPE * Math.max(0, q - in0 - FLAT), y[n - 1] + SLOPE * Math.max(0, n - 1 - q - in1 - FLAT)), h = Math.min(need[i - a] - SLOPE * Math.abs(q - i), Math.max(end, y[q]));
                v[q - from] = Math.max(v[q - from], (int) Math.round(h) * 2);
            }
            for (int q = from; q < to; q++) if (over[q - a]) v[q - from] |= 1;
            return v;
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
        Set<Long> seen = new HashSet<>();
        for (Node a : all) {
            Once o = from(a, b -> between(a, b, zx0, zz0, zx1, zz1));
            if (o == null || !o.passes(zx0, zz0, zx1, zz1) || !seen.add(Rand.hash(0, o.a.key(), o.b.key()))) continue;
            Line l = o.line();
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
            Once e = from(a, b -> true);
            Line o = e == null ? null : e.line();
            l.add((a.type == null ? "nuclear" : a.type.key) + " " + a.x() + "," + a.z() + (!lucky(a) ? " no le toca" : confirm(a) == null ? " no se construye" : o == null ? " no saca tubería" : " -> de " + o.x[0] + "," + o.z[0] + " a " + o.x[o.n - 1] + "," + o.z[o.n - 1]));
        }
        return l;
    }

    /* ---------- parejas ---------- */

    /** ¿Puede tocar el recuadro una línea entre esas dos? */
    private static boolean between(Node a, Node b, int x0, int z0, int x1, int z1) {
        int[] p = a.area, q = b.area;
        return Math.min(p[0], q[0]) - MARGIN <= x1 && Math.max(p[2], q[2]) + MARGIN >= x0 && Math.min(p[1], q[1]) - MARGIN <= z1 && Math.max(p[3], q[3]) + MARGIN >= z0;
    }

    private static final Struct[] PLANTS = {Struct.REFINERY, Struct.WATERWORKS};

    /** Plantas elegidas a menos de r en cada eje. No planea carreteras. */
    private List<Node> nodes(int x, int z, int r) {
        List<Node> l = new ArrayList<>();
        for (Struct s : PLANTS) {
            int g = s.gap();
            if (s.odds() == 0) continue;
            for (int j = Math.floorDiv(z - r, g); j <= Math.floorDiv(z + r, g); j++) for (int i = Math.floorDiv(x - r, g); i <= Math.floorDiv(x + r, g); i++) {
                List<Landmarks.Spot> o = w.landmarks.options(s, i, j);
                if (o.isEmpty()) continue;
                Landmarks.Spot p = o.get(0);
                int[] c = {p.x, p.z, p.x, p.z};
                for (Landmarks.Spot q : o) { c[0] = Math.min(c[0], q.x); c[1] = Math.min(c[1], q.z); c[2] = Math.max(c[2], q.x); c[3] = Math.max(c[3], q.z); }
                if (c[0] <= x + r && c[2] >= x - r && c[1] <= z + r && c[3] >= z - r) l.add(node(p, c));
            }
        }
        int g = w.spacing;
        for (int j = Math.floorDiv(z - r, g) - 1; j <= Math.floorDiv(z + r, g) + 1; j++) for (int i = Math.floorDiv(x - r, g) - 1; i <= Math.floorDiv(x + r, g) + 1; i++) {
            Plants.Plant p = w.plants.spotAt(i, j);
            if (p != null && Math.abs(p.x() - x) <= r && Math.abs(p.z() - z) <= r) l.add(new Node(null, i, j, p.x0, p.z0, p.size, p.size, p.g, p.front, new int[]{p.x(), p.z(), p.x(), p.z()}));
        }
        return l;
    }

    private static Node node(Landmarks.Spot p, int[] area) { return new Node(p.type, p.gx, p.gz, p.x0, p.z0, p.sizeX(), p.sizeZ(), p.g, p.front, area); }

    /** La planta ya confirmada, o null si al final no se construye. */
    private Node sure(Node n) {
        if (n.type == null) {
            Plants.Plant p = w.plants.at(n.gx, n.gz);
            return p == null ? null : n;
        }
        Landmarks.Spot p = w.landmarks.at(n.type, n.gx, n.gz);
        return p == null ? null : node(p, new int[]{p.x, p.z, p.x, p.z});
    }

    private final ConcurrentHashMap<Long, Optional<Node>> sured = new ConcurrentHashMap<>();

    /** La planta ya confirmada, o null si al final no se construye. Puede planear carreteras. */
    private Node confirm(Node n) {
        Optional<Node> o = sured.get(n.key());
        if (o == null) sured.put(n.key(), o = Optional.ofNullable(sure(n)));
        return o.orElse(null);
    }

    /** ¿Le toca sacar una tubería? */
    private boolean lucky(Node a) { return new Rand(Rand.hash(w.seed ^ 0x9199L, a.gx, a.gz, (int) a.key())).chance(FCConfig.PIPE_CHANCE.get()); }

    /**
     * La tubería que sale de a: hacia la más cercana de las {@link #TRIES} primeras plantas construidas con la que haya un buen camino por el terreno. Null si no
     * le toca, si no la hay o si ya se sabe que no puede pasar por donde interesa.
     */
    private Once from(Node a, Predicate<Node> useful) {
        if (!lucky(a)) return null;
        int max = FCConfig.PIPE_LENGTH.get(), tries = 0;
        List<Node> l = nodes(a.x(), a.z(), max);
        l.removeIf(b -> { double q = far(a, b); return b.key() == a.key() || q < MIN || q > max; });
        l.sort(Comparator.comparingDouble((Node b) -> far(a, b)).thenComparingLong(Node::key));
        if (l.size() > SITES) l = l.subList(0, SITES);
        for (int i = 0; i < l.size() && tries < TRIES; i++) {
            if (l.subList(i, l.size()).stream().noneMatch(useful) || confirm(a) == null) return null;
            Node b = l.get(i);
            // ya confirmadas pueden haber acabado en otro sitio de su celda
            if (confirm(b) == null || far(confirm(a), confirm(b)) < MIN || far(confirm(a), confirm(b)) > max) continue;
            tries++;
            // la misma tubería se mire desde la planta que se mire
            boolean swap = b.key() < a.key();
            Once o = lines.get(Rand.hash(0x919CL, swap ? b.key() : a.key(), swap ? a.key() : b.key()));
            if (o.sketch(confirm(swap ? b : a), confirm(swap ? a : b))) return o;
        }
        return null;
    }

    private static double far(Node a, Node b) { return Math.hypot(b.x() - a.x(), b.z() - a.z()); }

    /**
     * Una pareja de plantas. Primero el boceto, barato: el camino mirando solo el terreno, las ciudades, las centrales y las torres. Con él se elige pareja y se sabe por qué zonas puede pasar.
     * La línea de verdad, que rodea lo construido sin apartarse mucho del boceto, solo se traza para esas zonas.
     */
    private final class Once {
        private Node a, b;
        private List<int[]> sketch;
        private double wetness;
        private Line line;
        private boolean tried, done;

        /** ¿Hay un buen camino entre las dos? */
        synchronized boolean sketch(Node from, Node to) {
            if (tried) return sketch != null;
            a = from; b = to;
            // si pasa demasiado sobre el agua, otra vez huyendo más de ella
            for (wetness = 1; wetness <= 4 && sketch == null; wetness *= 4) {
                List<int[]> r = route(a.port(), b.port(), wetness, null);
                if (r == null) break;
                if (points(r, 6) != null) { sketch = r; break; }
            }
            tried = true;
            return sketch != null;
        }

        /** ¿Puede tocar ese recuadro? */
        boolean passes(int x0, int z0, int x1, int z1) {
            int m = (WIDE + 1) * G + 24;
            for (int[] q : sketch) if (q[0] >= x0 - m && q[0] <= x1 + m && q[1] >= z0 - m && q[1] <= z1 + m) return true;
            return false;
        }

        synchronized Line line() {
            if (done) return line;
            long t = System.nanoTime();
            List<int[]> r = route(a.port(), b.port(), wetness, sketch);
            int[][] at = r == null ? null : points(r, 4); // los rodeos pueden costar algo más de agua
            if (at != null) line = lay(a, b, at[0], at[1]);
            done = true;
            FallenCities.LOG.info("[FallenCities] tubería de {},{} a {},{}: {}, en {} ms", a.x(), a.z(), b.x(), b.z(), line == null ? "sin buen camino" : line.n + " bloques, " + line.stations.size() + " estaciones", (System.nanoTime() - t) / 1_000_000);
            return line;
        }
    }

    private final Memo<Once> lines = new Memo<>(k -> new Once());

    /* ---------- trazado ---------- */

    /** Las líneas de la malla en un eje, que pasan por los puntos dados. */
    private static int[] axis(int... must) {
        TreeSet<Integer> s = new TreeSet<>(), own = new TreeSet<>();
        for (int v : must) own.add(v);
        for (int v = own.first() - MARGIN; v <= own.last() + MARGIN; v += G) {
            Integer a = own.floor(v), b = own.ceiling(v);
            if ((a == null || v - a >= G / 2) && (b == null || b - v >= G / 2)) s.add(v);
        }
        s.addAll(own);
        return s.stream().mapToInt(i -> i).toArray();
    }

    private boolean town(int x, int z) { return w.tokyoNear(x, z, 60) || w.inCity(x, z, 48); }

    /** ¿Hay algo que rodear? */
    private boolean taken(int x, int z) {
        return w.stationBlocks(x, z, 32) || occupied(x, z);
    }

    /** Lo mismo sin las vías del tren, que la tubería puede cruzar de frente. */
    private boolean occupied(int x, int z) {
        return town(x, z) || w.plants.near(x, z, 34) || !w.landmarks.touching(x, z, 34).isEmpty()
            || w.bunkers.spotNear(x, z, 34) || w.farms.near(x, z, 56) != null || w.mastSpot(x, z, 70);
    }

    /** ¿Hay parcelas de una carretera? La calzada se cruza por encima; las parcelas se rodean. Planea las carreteras de alrededor. Los accesos no tienen parcelas. */
    private boolean built(int x, int z) {
        for (Road o : w.mainRoads(x, z, 120)) for (Lot q : o.lots) if (x >= q.x0 - 28 && x <= q.x1 + 28 && z >= q.z0 - 28 && z <= q.z1 + 28) return true;
        return false;
    }

    /** Alturas del suelo cada {@link #LOOK} bloques en un tramo recto, con sus dos puntas. */
    private int[] look(int x0, int z0, int x1, int z1) {
        int len = Math.abs(x1 - x0) + Math.abs(z1 - z0), k = Math.max(1, (len + LOOK / 2) / LOOK);
        int[] h = new int[k + 1];
        for (int i = 0; i <= k; i++) h[i] = w.t.near(x0 + (x1 - x0) * i / k, z0 + (z1 - z0) * i / k);
        return h;
    }

    /**
     * Recorre un tramo de len bloques con las alturas dadas (del revés, si back) trayendo run bloques seguidos de agua: {agua seguida al salir, coste en casillas}.
     * El agua cuesta más cuanto más seguida. Null si pasa de lo que se admite.
     */
    private double[] walk(int[] h, boolean back, double len, double run, double wetness) {
        int k = h.length - 1, sea = w.t.sea;
        double each = len / k, up = 0, cost = 0;
        for (int i = 0; i < k; i++) {
            int a = h[back ? k - i : i], b = h[back ? k - i - 1 : i + 1];
            up += Math.abs(Math.max(a, sea) - Math.max(b, sea));
            double wet = ((a < sea - 1 ? .5 : 0) + (b < sea - 1 ? .5 : 0)) * each;
            if (wet == 0) { run = 0; continue; }
            cost += wet * wetness * (1.5 + (run + wet / 2) / 32);
            run += wet;
            if (run > WET) return null;
            if (b >= sea - 1) run = 0;
        }
        up /= Math.max(1, len);
        return new double[]{run, (len * (1 + up * 3 + up * up * 6) + cost) / G};
    }

    /**
     * El camino menos malo de una planta a otra, en tramos rectos, con pocos codos, casi ninguno sobre el agua, y cruces de agua cortos. Null si no lo hay.
     * Mirar el terreno y lo que hay construido es lo caro: se busca suponiendo libre lo que no se ha mirado, se mira solo lo que pisa el camino encontrado y
     * se repite hasta que uno está visto entero. Las parcelas, solo en ese. Sin boceto solo se rodea lo que se sabe sin planear nada; con él, todo, sin apartarse mucho de él.
     */
    private List<int[]> route(int[] p, int[] q, double wetness, List<int[]> sketch) {
        int sx = p[0] + p[2] * p[4], sz = p[1] + p[3] * p[4], ex = q[0] + q[2] * q[4], ez = q[1] + q[3] * q[4];
        int[] xs = axis(sx, ex), zs = axis(sz, ez), lead = look(p[0], p[1], sx, sz), tail = look(ex, ez, q[0], q[1]);
        int n = xs.length, m = zs.length;
        int start = (Arrays.binarySearch(zs, sz) * n + Arrays.binarySearch(xs, sx)) * 4 + dir(p[2], p[3]), goal = Arrays.binarySearch(zs, ez) * n + Arrays.binarySearch(xs, ex), last = dir(-q[2], -q[3]);
        double[] first = walk(lead, false, p[4], 0, wetness);
        if (first == null) return null;
        int[] node = new int[n * m];
        Arrays.fill(node, Integer.MIN_VALUE);
        int[][] edge = new int[n * m * 2][]; // hacia +x y hacia +z desde cada casilla
        byte[] bad = new byte[n * m]; // 0 sin mirar, 1 libre salvo parcelas, 2 ocupada, 3 libre, 4 libre salvo parcelas y puede haber una mina
        byte[] rail = new byte[n * m]; // por dónde se puede cruzar la vía que hay ahí: WorldPlan.trackSide
        if (sketch != null) {
            Arrays.fill(bad, (byte) 2);
            for (int[] c : sketch) {
                int i = Arrays.binarySearch(xs, c[0]), j = Arrays.binarySearch(zs, c[1]);
                if (i >= 0 && j >= 0) for (int v = Math.max(0, j - WIDE); v <= Math.min(m - 1, j + WIDE); v++) Arrays.fill(bad, v * n + Math.max(0, i - WIDE), v * n + Math.min(n - 1, i + WIDE) + 1, (byte) 0);
            }
        }
        bad[start / 4] = bad[goal] = 3; // no hay otra salida, aunque tengan algo cerca
        double[] cost = new double[n * m * 4], run = new double[n * m * 4];
        int[] prev = new int[n * m * 4];
        for (int round = 0; round < ROUNDS; round++) {
            Arrays.fill(cost, 1e18);
            Arrays.fill(prev, -1);
            PriorityQueue<double[]> open = new PriorityQueue<>((a, b) -> a[0] != b[0] ? Double.compare(a[0], b[0]) : Double.compare(a[1], b[1]));
            cost[start] = 0; run[start] = first[0];
            open.add(new double[]{0, start, 0});
            double best = 1e18;
            int end = -1;
            while (!open.isEmpty()) {
                double[] c = open.poll();
                if (c[0] >= best) break;
                int s = (int) c[1];
                if (c[2] > cost[s]) continue;
                int o = s / 4, d = s % 4, i = o % n, j = o / n;
                if (node[o] == Integer.MIN_VALUE) node[o] = w.t.near(xs[i], zs[j]);
                boolean afloat = node[o] < w.t.sea - 1;
                int turn = afloat ? SEATURN : TURN;
                if (o == goal && last != (d + 2) % 4) {
                    double[] h = walk(tail, false, q[4], run[s], wetness);
                    if (h != null && c[2] + h[1] + (last == d ? 0 : turn) < best) { best = c[2] + h[1] + (last == d ? 0 : turn); end = s; }
                }
                for (int k = 0; k < 4; k++) {
                    if (k == (d + 2) % 4) continue;
                    int a = i + STEP[k][0], b = j + STEP[k][1];
                    if (a < 0 || b < 0 || a >= n || b >= m) continue;
                    int t = b * n + a;
                    if (bad[t] == 2 || rail[o] == 2 + k % 2 || rail[t] == 2 + k % 2) continue;
                    if (node[t] == Integer.MIN_VALUE) node[t] = w.t.near(xs[a], zs[b]);
                    int[] e = edge[(k < 2 ? o : t) * 2 + k % 2];
                    double[] h = e == null ? walk(new int[]{node[o], node[t]}, false, Math.abs(xs[a] - xs[i]) + Math.abs(zs[b] - zs[j]), run[s], wetness)
                        : walk(e, k > 1, Math.abs(xs[a] - xs[i]) + Math.abs(zs[b] - zs[j]), run[s], wetness);
                    if (h == null) continue;
                    int u = t * 4 + k;
                    double v = c[2] + h[1] + (k == d ? 0 : turn) + (bad[t] == 4 ? MINE : 0);
                    if (v >= cost[u]) continue;
                    cost[u] = v; prev[u] = s; run[u] = h[0];
                    open.add(new double[]{v + (double) (Math.abs(xs[a] - ex) + Math.abs(zs[b] - ez)) / G, u, v});
                }
            }
            if (end < 0) return null;
            boolean sure = true;
            List<int[]> l = new ArrayList<>();
            l.add(new int[]{q[0], q[1]});
            for (int s = end; ; s = prev[s]) {
                int o = s / 4, i = o % n, j = o / n;
                l.add(new int[]{xs[i], zs[j]});
                if (bad[o] == 0) { bad[o] = (byte) ((sketch == null ? town(xs[i], zs[j]) || w.plants.near(xs[i], zs[j], 34) || w.mastSpot(xs[i], zs[j], 70) : occupied(xs[i], zs[j]) || (rail[o] = (byte) w.trackSide(xs[i], zs[j], 32)) == 1) ? 2 : sketch != null && w.quarries.spotNear(xs[i], zs[j], 34) ? 4 : 1); sure = false; }
                if (prev[s] < 0) break;
                int f = Math.min(o, prev[s] / 4), t = Math.max(o, prev[s] / 4), e = f * 2 + s % 2;
                if (edge[e] == null) { edge[e] = look(xs[f % n], zs[f / n], xs[t % n], zs[t / n]); sure = false; }
            }
            // las parcelas, al final y solo en un camino que ya vale: para saberlas hay que planear carreteras
            if (sure && sketch != null) for (int s = end; s >= 0; s = prev[s]) if (bad[s / 4] == 1 || bad[s / 4] == 4) { bad[s / 4] = (byte) (built(xs[s / 4 % n], zs[s / 4 / n]) || bad[s / 4] == 4 && !w.quarries.near(xs[s / 4 % n], zs[s / 4 / n], 34).isEmpty() ? 2 : 3); if (bad[s / 4] == 2) sure = false; }
            if (sure) { l.add(new int[]{p[0], p[1]}); java.util.Collections.reverse(l); return l; }
        }
        return null;
    }

    /** Sentidos de la malla (este, sur, oeste, norte) y cuántas veces se corrige un camino antes de darlo por imposible. */
    private static final int[][] STEP = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
    private static final int ROUNDS = 400;

    private static int dir(int dx, int dz) { return dx > 0 ? 0 : dz > 0 ? 1 : dx < 0 ? 2 : 3; }

    /** Un punto por bloque de ese camino, siempre en pasos rectos: {xs, zs}. Null si es demasiado corto o pasa sobre el agua más de 160 bloques y una de cada part partes. */
    private int[][] points(List<int[]> r, int part) {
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
        for (int i = 0, run = 0, all = 0; i < n; i += 4) {
            if (w.t.at(xs[i], zs[i]) < w.t.sea - 1) { run += 4; all += 4; } else run = 0;
            if (run > WET + 48 || all > 160 + n / part) return null;
        }
        return new int[][]{xs, zs};
    }

    /** La línea por esos puntos. */
    private Line lay(Node a, Node b, int[] xs, int[] zs) {
        Terrain t = w.t;
        int n = xs.length;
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
        profile(y, a.g + UP - 1, b.g + UP - 1, FLAT + a.port()[5], FLAT + b.port()[5]);
        boolean[] road = new boolean[n];
        cross(xs, zs, y, road);
        int[] h = new int[n];
        for (int i = 0; i < n; i++) h[i] = (int) Math.round(Math.min(t.roof - 8, y[i]));
        Line line = new Line(w.access, Rand.hash(w.seed ^ 0x919AL, a.x0, a.z0, b.x0 ^ b.z0), xs, h, zs, road);
        line.in0 = a.port()[5];
        line.in1 = b.port()[5];
        damage(line);
        stations(line);
        line.index();
        return line;
    }

    /**
     * De la altura deseada (el suelo suavizado más la holgura) a la de la tubería, con la pendiente limitada. En las cuestas empieza a subir antes, sobre
     * pilotes, para no meterse en el terreno; si el monte pide pilotes de más de {@link #STILT}, lo cruza en túnel. En los extremos, a la cota de la planta.
     */
    private static void profile(double[] y, double a, double b, int fa, int fb) {
        int n = y.length;
        double[] low = y.clone(), high = y.clone();
        low[0] = a; low[n - 1] = b;
        lower(low);
        for (int i = 1; i < n; i++) high[i] = Math.max(high[i], high[i - 1] - SLOPE);
        for (int i = n - 2; i >= 0; i--) high[i] = Math.max(high[i], high[i + 1] - SLOPE);
        for (int i = 0; i < n; i++) high[i] = Math.min(high[i] - SINK, y[i] + STILT);
        lower(high);
        for (int i = 0; i < n; i++) {
            double v = Math.max(low[i], high[i]), da = SLOPE * Math.max(0, i - fa), db = SLOPE * Math.max(0, n - 1 - fb - i);
            v = Math.max(a - da, Math.min(a + da, v));
            y[i] = Math.max(b - db, Math.min(b + db, v));
        }
    }

    private static void lower(double[] y) {
        for (int i = 1; i < y.length; i++) y[i] = Math.min(y[i], y[i - 1] + SLOPE);
        for (int i = y.length - 2; i >= 0; i--) y[i] = Math.min(y[i], y[i + 1] + SLOPE);
    }

    /** Pasa por encima de carreteras y vías, con rampas a cada lado. De los accesos se encarga {@link Line#y(int)}. */
    private void cross(int[] x, int[] z, double[] y, boolean[] road) {
        int n = x.length;
        double[] need = new double[n];
        Set<Road> roads = new LinkedHashSet<>();
        Set<Rail> rails = new LinkedHashSet<>();
        for (int i = 0; i < n; i += 64) { roads.addAll(w.mainRoads(x[i], z[i], 120)); rails.addAll(w.railsNear(x[i], z[i], 120)); }
        Map<Long, List<double[]>> cells = new HashMap<>(); // puntos de calzadas y vías: {x, z, cota, medio ancho}
        for (Road o : roads) for (int k = 0; k < o.n; k += 2) put(cells, o.x[k], o.z[k], o.h2[k] / 2.0, o.hw + 3);
        for (Rail o : rails) { Rail.Route q = o.route(Integer.MAX_VALUE); for (int k = 0; k < q.x().length; k += 2) put(cells, q.x()[k], q.z()[k], q.y()[k] + 3, 7); }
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
        for (int at = r.i(150, 350); at < l.n - 150; ) { // si luego le pasa un acceso por encima, no se construye: Line.stands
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
        if (low == null || taken(l.x[i], l.z[i])) return false;
        low = ground(l, i, ax, true);
        if (low == null) return false;
        int g = Math.max(low[1], w.t.sea), axis = Math.max(l.y[i], g + 3);
        if (axis - l.y[i] > 5 || axis - g > 10) return false;
        for (int q = i - 9; q <= i + 9; q++) if (l.y[q] > axis) return false;
        // ni encima de una casa, una calzada o una vía que pasen al lado
        if (built(l.x[i], l.z[i])) return false;
        for (Road o : w.mainRoads(l.x[i], l.z[i], 48)) for (int q = 0; q < o.n; q += 2) if (Math.abs(o.x[q] - l.x[i]) < o.hw + 11 && Math.abs(o.z[q] - l.z[i]) < o.hw + 11) return false;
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
