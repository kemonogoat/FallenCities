package com.fallencities.plan;

import com.fallencities.build.Buildings;
import com.fallencities.util.Memo;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import net.minecraft.core.Direction;

/** Carretera entre dos ciudades: busca el paso más suave, con puentes y túneles solo donde hacen falta. */
public final class Road {
    public static final int MARGIN = 420;
    /** Del eje al arcén, que mide un bloque: la calzada tiene 13. */
    public static final int HW = 7;
    private static final int G = 32;
    public final long seed;
    public int n;
    public float[] x, z;
    /** Altura en medios bloques. */
    public int[] h2;
    public byte[] mode, quality;
    /** Puntos que van en zanja y tubo de cristal por debajo del agua (para lo demás son TUNNEL); null si no hay. */
    public boolean[] tube;
    /** Puntos, en lo hondo de cada tubo, donde un panel roto deja entrar agua. */
    public final List<Integer> leaks = new ArrayList<>();
    /** Solo las carreteras entre ciudades se sumergen. */
    private boolean deep;
    public final List<Lot> lots = new ArrayList<>();
    public final List<Prop> props = new ArrayList<>();
    /** Curvatura (1/radio) con signo en cada punto. */
    private float[] turn;
    /** Tendido eléctrico a un lado; null si está desactivado. */
    public PowerLine power;
    private final Map<Long, int[]> bucket = new HashMap<>();

    /** Tramo de salida: recto, y con el ancho de la avenida estrechándose hasta el de la carretera. */
    private static final int LEAD = 28, TAPER = 18;
    /** Ciudad y cruce de cada extremo. cb es null si la calle acaba en un sitio suelto. */
    private final City ca, cb;
    private final int[] ga, gb;
    /** Medio ancho con el arcén: HW, salvo en los accesos de {@link Access}, que son más estrechos. */
    public final int hw;
    /** ¿Es un acceso? Sus extremos sin ciudad no llevan aceras ni se ensanchan. */
    private final boolean way;
    /** Carretera en la que desemboca el acceso por su último punto; null si no es un enlace. */
    public final Road into;
    /** El otro extremo es la punta de un puente gigante: ahí no se ensancha. */
    private boolean bridged;
    /** La carretera de la otra punta de su puente gigante; se busca y se dibuja con ella. */
    Road twin;

    private Road(long s, City a, City b, int[] ga, int[] gb) { this(s, a, b, ga, gb, HW, false, null); }

    private Road(long s, City a, City b, int[] ga, int[] gb, int hw, boolean way, Road into) { seed = s; ca = a; cb = b; this.ga = ga; this.gb = gb; this.hw = hw; this.way = way; this.into = into; }

    /** Carretera de la ciudad a a la punta door ({x, z, cota, sentido hacia fuera}) del puente gigante gate. Se puede recorrer entera: no tiene tramos caídos. */
    static Road link(WorldPlan w, City a, int[] ga, int[] door, Landmarks.Spot gate, long seed) {
        List<double[]> p = route(w, a, null, ga, door, gate);
        if (p == null) return null;
        Road r = new Road(seed, a, null, ga, door);
        r.bridged = true;
        r.spline(p);
        r.profile(w.t, (px, pz) -> w.t.at(px, pz) + a.shift((int) px, (int) pz), null, ga[2], door[2], .15, 4, 11);
        for (int i = 0; i < r.n; i++) r.quality[i] = (byte) Math.min(r.n - i < 60 ? 1 : 3, r.quality[i]);
        r.dress(w, a, null);
        r.index();
        return r;
    }

    static Road build(WorldPlan w, City a, City b, long seed, int dir) {
        // cada dirección tiene su puerta: dos carreteras nunca salen por la misma avenida
        int[] ga = a.gates().get(dir == 0 ? 1 : 3), gb = b.gates().get(dir == 0 ? 0 : 2);
        List<double[]> p = route(w, a, b, ga, gb, null);
        if (p == null) return null;
        Road r = new Road(seed, a, b, ga, gb);
        r.spline(p);
        r.deep = true;
        r.profile(w.t, a, b, ga[2], gb[2]);
        r.dress(w, a, b);
        r.index();
        if (com.fallencities.FCConfig.POWER.get()) r.power = PowerLine.of(r, w, a, b);
        return r;
    }

    /** Calle corta de la ciudad a un sitio pegado a ella. from y to como en City.gates(): el sentido apunta hacia el otro extremo. */
    static Road spur(Terrain t, City a, int[] from, int[] to, long seed) {
        Road r = new Road(seed, a, null, from, to);
        double k = Math.min(20, Math.hypot(from[0] - to[0], from[1] - to[1]) / 3);
        r.spline(List.of(new double[]{from[0], from[1]}, new double[]{from[0] + from[3] * k, from[1] + from[4] * k}, new double[]{to[0] + to[3] * k, to[1] + to[4] * k}, new double[]{to[0], to[1]}));
        r.profile(t, a, null, from[2], to[2]);
        r.index();
        return r;
    }

    /** Terreno por el que pasa un acceso: su altura, y hasta dónde puede separarse de ella la calzada junto al recinto al que sirve. */
    interface Ground { double at(double x, double z); double keep(double v, double x, double z); }

    /**
     * Acceso a una estructura por los puntos p. Empieza en la ciudad a (cruce ga) o suelto, y acaba suelto o en la carretera into. ya, yb = cotas de los extremos.
     * lost = el camino se pierde en el campo al final.
     */
    static Road way(Terrain t, City a, int[] ga, Road into, List<double[]> p, int ya, int yb, int hw, long seed, Ground g, boolean lost) {
        Road r = new Road(seed, a, null, ga, null, hw, true, into);
        r.spline(p);
        r.profile(t, g::at, g::keep, ya, yb, .2, a == null ? 12 : 4, 14);
        // un camino de acceso no se corta: sus puentes largos no se rompen
        for (int i = 0; i < r.n; i++) {
            if (lost) r.quality[i] = (byte) (r.mode[i] != City.ROAD ? 1 : Math.max(i < r.n / 4 ? 1 : i < r.n / 2 ? 2 : i < r.n * 3 / 4 ? 3 : 4, r.quality[i]));
            else r.quality[i] = (byte) Math.min(into != null && r.n - i < 16 ? 1 : 3, r.quality[i]);
        }
        r.index();
        return r;
    }

    /** Lo que suele costar avanzar una casilla en terreno corriente: con esto la búsqueda va derecha y no explora media comarca. */
    private static final double AHEAD = 1.5;

    private static List<double[]> route(WorldPlan plan, City a, City b, int[] ga, int[] gb, Landmarks.Spot avoid) {
        Terrain t = plan.t;
        int sx = Math.round((ga[0] + ga[3] * 72) / (float) G), sz = Math.round((ga[1] + ga[4] * 72) / (float) G), ex = Math.round((gb[0] + gb[3] * 72) / (float) G), ez = Math.round((gb[1] + gb[4] * 72) / (float) G);
        int m = MARGIN / G - 1, x0 = Math.min(sx, ex) - m, z0 = Math.min(sz, ez) - m, w = Math.max(sx, ex) + m - x0 + 1, h = Math.max(sz, ez) + m - z0 + 1;
        int s = (sz - z0) * w + sx - x0, e = (ez - z0) * w + ex - x0;
        List<Integer> l = seek(t, 2, x0, z0, w, h, s, new int[]{e}, (px, pz) -> plan.tokyoNear((int) px, (int) pz, 24) || avoid != null && avoid.dist(px, pz) < 40 ? 400 : a.dist(px, pz) < 1.1 || b != null && b.dist(px, pz) < 1.1 ? 12 : 0); // rodea Tokio-3 y su puente
        if (l == null) return null;
        List<double[]> p = new ArrayList<>();
        p.add(new double[]{gb[0], gb[1]});
        for (int k = 1; k <= 2; k++) p.add(new double[]{gb[0] + gb[3] * LEAD * k, gb[1] + gb[4] * LEAD * k});
        int c = 0;
        for (int i : l) if (c++ % 2 == 0 && i != s && i != e) p.add(new double[]{(i % w + x0) * G + jit(i, 1), (i / w + z0) * G + jit(i, 2)});
        for (int k = 2; k >= 1; k--) p.add(new double[]{ga[0] + ga[3] * LEAD * k, ga[1] + ga[4] * LEAD * k});
        p.add(new double[]{ga[0], ga[1]});
        java.util.Collections.reverse(p);
        return p;
    }

    /**
     * El camino más suave de la casilla s a la meta que salga más barata, en una rejilla de w x h casillas de u x 16 bloques cuya esquina es (x0, z0).
     * more = coste añadido por pisar un punto. Devuelve las casillas de la meta al principio, o null si no se llega.
     */
    static List<Integer> seek(Terrain t, int u, int x0, int z0, int w, int h, int s, int[] goals, java.util.function.DoubleBinaryOperator more) {
        final int G = 16 * u;
        double[] cost = new double[w * h];
        int[] from = new int[w * h];
        Arrays.fill(cost, 1e18);
        PriorityQueue<double[]> q = new PriorityQueue<>((p, o) -> Double.compare(p[0], o[0]));
        java.util.BitSet end = new java.util.BitSet();
        for (int e : goals) end.set(e);
        int e = -1;
        // el terreno se pregunta por cuadros de 4 x 4 y entre varios hilos, solo donde llega la búsqueda
        int cols = (w + 3) / 4;
        boolean[] seen = new boolean[cols * ((h + 3) / 4)];
        cost[s] = 0; from[s] = -1;
        q.add(new double[]{0, s, 0});
        while (!q.isEmpty()) {
            double[] c = q.poll();
            int i = (int) c[1];
            if (c[2] > cost[i]) continue;
            if (end.get(i)) { e = i; break; }
            int cx = i % w, cz = i / w;
            for (int oz = -1; oz <= 1; oz++) for (int ox = -1; ox <= 1; ox++) {
                int nx = cx + ox, nz = cz + oz, k = nz / 4 * cols + nx / 4;
                if (nx < 0 || nz < 0 || nx >= w || nz >= h || seen[k]) continue;
                seen[k] = true;
                int tx = nx / 4 * 4 + x0, tz = nz / 4 * 4 + z0;
                java.util.stream.IntStream.range(0, 16).parallel().forEach(o -> t.node((tx + o % 4) * u, (tz + o / 4) * u));
            }
            int hy = Math.max(t.node((cx + x0) * u, (cz + z0) * u), t.sea);
            for (int k = 0; k < 9; k++) {
                int ox = k % 3 - 1, oz = k / 3 - 1, nx = cx + ox, nz = cz + oz;
                if (k == 4 || nx < 0 || nz < 0 || nx >= w || nz >= h) continue;
                int j = nz * w + nx, raw = t.node((nx + x0) * u, (nz + z0) * u);
                double d = Math.hypot(ox, oz), sl = Math.abs(Math.max(raw, t.sea) - hy) / d * 2 / u, v = d * (1 + sl * sl * .06 + sl * .1);
                if (raw < t.sea - 1) v += d * (2.6 + Math.min(4, (t.sea - raw) * .06));
                v += more.applyAsDouble((nx + x0) * G, (nz + z0) * G);
                if (cost[i] + v < cost[j]) {
                    double left = 1e9;
                    for (int o : goals) left = Math.min(left, Math.hypot(nx - o % w, nz - o / w));
                    cost[j] = cost[i] + v; from[j] = i; q.add(new double[]{cost[j] + AHEAD * left, j, cost[j]});
                }
            }
        }
        if (e < 0) return null;
        List<Integer> l = new ArrayList<>();
        for (int i = e; i >= 0; i = from[i]) l.add(i);
        return l;
    }

    private static double jit(int i, int k) { return Rand.at(k * 77L, i, k) * 14 - 7; }

    /** Curva que pasa cerca de los puntos: Catmull-Rom, alisada para que los giros sean largos, con un punto exacto por bloque. */
    private void spline(List<double[]> p) {
        List<double[]> out = new ArrayList<>();
        double lx = p.get(0)[0], lz = p.get(0)[1];
        out.add(new double[]{lx, lz});
        for (int i = 0; i + 1 < p.size(); i++) {
            double[] a = p.get(Math.max(0, i - 1)), b = p.get(i), c = p.get(i + 1), d = p.get(Math.min(p.size() - 1, i + 2));
            for (int k = 1; k <= 200; k++) {
                double t = k / 200.0, t2 = t * t, t3 = t2 * t;
                double qx = .5 * (2 * b[0] + (c[0] - a[0]) * t + (2 * a[0] - 5 * b[0] + 4 * c[0] - d[0]) * t2 + (3 * b[0] - a[0] - 3 * c[0] + d[0]) * t3);
                double qz = .5 * (2 * b[1] + (c[1] - a[1]) * t + (2 * a[1] - 5 * b[1] + 4 * c[1] - d[1]) * t2 + (3 * b[1] - a[1] - 3 * c[1] + d[1]) * t3);
                if (Math.hypot(qx - lx, qz - lz) >= 1) { out.add(new double[]{qx, qz}); lx = qx; lz = qz; }
            }
        }
        out.add(p.get(p.size() - 1));
        double[][] q = out.toArray(new double[0][]);
        // los primeros bloques de cada extremo no se tocan: la carretera sale recta y centrada con la avenida
        int from = 0, to = q.length - 1;
        while (from < to && Math.hypot(q[from][0] - q[0][0], q[from][1] - q[0][1]) < LEAD) from++;
        while (to > from && Math.hypot(q[to][0] - q[q.length - 1][0], q[to][1] - q[q.length - 1][1]) < LEAD) to--;
        double[][] mid = Arrays.copyOfRange(q, from, to + 1);
        for (int k = 0; k < 12 && (k < 3 || tight(mid)); k++) mid = ease(mid, 30);
        System.arraycopy(mid, 0, q, from, mid.length);
        // remuestreo por longitud: pasos de un bloque justo, para que el ancho y las cuestas no varíen
        double[] len = new double[q.length];
        for (int i = 1; i < q.length; i++) len[i] = len[i - 1] + Math.hypot(q[i][0] - q[i - 1][0], q[i][1] - q[i - 1][1]);
        n = (int) Math.round(len[q.length - 1]) + 1;
        x = new float[n]; z = new float[n]; turn = new float[n];
        for (int i = 0, k = 1; i < n; i++) {
            double at = len[q.length - 1] * i / (n - 1);
            while (k < q.length - 1 && len[k] < at) k++;
            double f = Math.max(0, Math.min(1, (at - len[k - 1]) / Math.max(1e-6, len[k] - len[k - 1])));
            x[i] = (float) (q[k - 1][0] + (q[k][0] - q[k - 1][0]) * f); z[i] = (float) (q[k - 1][1] + (q[k][1] - q[k - 1][1]) * f);
        }
        for (int i = 5; i < n - 5; i++) {
            double a = x[i] - x[i - 5], b = z[i] - z[i - 5], c = x[i + 5] - x[i], d = z[i + 5] - z[i];
            turn[i] = (float) (Math.atan2(a * d - b * c, a * c + b * d) / 5);
        }
    }

    /** ¿Hay una curva tan cerrada que el borde de dentro se amontona? */
    private static boolean tight(double[][] p) {
        for (int i = 8; i < p.length - 8; i += 4) {
            double a = p[i][0] - p[i - 8][0], b = p[i][1] - p[i - 8][1], c = p[i + 8][0] - p[i][0], d = p[i + 8][1] - p[i][1];
            if (Math.abs(Math.atan2(a * d - b * c, a * c + b * d)) > 8.0 / 20) return true;
        }
        return false;
    }

    /** Media móvil; la ventana mengua hacia los extremos para salir recta de cada ciudad. */
    private static double[][] ease(double[][] p, int rad) {
        int n = p.length;
        double[] sx = new double[n + 1], sz = new double[n + 1];
        for (int i = 0; i < n; i++) { sx[i + 1] = sx[i] + p[i][0]; sz[i + 1] = sz[i] + p[i][1]; }
        double[][] o = new double[n][];
        for (int i = 0; i < n; i++) { int r = Math.min(rad, Math.min(i, n - 1 - i)), m = 2 * r + 1; o[i] = new double[]{(sx[i + r + 1] - sx[i - r]) / m, (sz[i + r + 1] - sz[i - r]) / m}; }
        return o;
    }

    private void profile(Terrain t, City a, City b, int ya, int yb) {
        profile(t, (px, pz) -> t.at(px, pz) + a.shift((int) px, (int) pz) + (b == null ? 0 : b.shift((int) px, (int) pz)), null, ya, yb, b == null ? .3 : .15, 4, 11);
    }

    private interface Keep { double keep(double v, double x, double z); }

    /** g = cuesta mayor; fa, fb = bloques llanos en cada extremo. */
    private void profile(Terrain t, java.util.function.DoubleBinaryOperator ground, Keep keep, int ya, int yb, double g, int fa, int fb) {
        double[] raw = new double[n], y = new double[n];
        for (int i = 0; i < n; i++) { raw[i] = ground.applyAsDouble(x[i], z[i]); y[i] = Math.max(raw[i], t.sea + 3); }
        for (int k = 0; k < 2; k++) {
            double[] s = new double[n + 1];
            for (int i = 0; i < n; i++) s[i + 1] = s[i] + y[i];
            for (int i = 0; i < n; i++) { int p = Math.max(0, i - 22), q = Math.min(n - 1, i + 22); y[i] = (s[q + 1] - s[p]) / (q - p + 1); }
        }
        double da = ya - y[0], db = yb - y[n - 1];
        for (int i = 0; i < n; i++) y[i] += da * Math.max(0, 1 - i / 90.0) + db * Math.max(0, 1 - (n - 1 - i) / 90.0);
        double[] up = y.clone(), dn = y.clone();
        for (int i = 1; i < n; i++) { up[i] = Math.max(up[i], up[i - 1] - g); dn[i] = Math.min(dn[i], dn[i - 1] + g); }
        for (int i = n - 2; i >= 0; i--) { up[i] = Math.max(up[i], up[i + 1] - g); dn[i] = Math.min(dn[i], dn[i + 1] + g); }
        // la salida de la ciudad también sube poco a poco: si hay un monte delante, se corta o se perfora
        double e = Math.max(.2, Math.abs(ya - yb) / (double) Math.max(1, n - 1) + .02);
        mode = new byte[n]; quality = new byte[n];
        for (int i = 0; i < n; i++) {
            double v = (up[i] + dn[i]) / 2;
            double ea = Math.max(0, i - fa) * e, eb = Math.max(0, n - 1 - fb - i) * e; // llano en cada extremo
            v = Math.max(Math.max(ya - ea, yb - eb), Math.min(Math.min(ya + ea, yb + eb), v));
            if (keep != null) v = keep.keep(v, x[i], z[i]);
            y[i] = v;
            mode[i] = v - raw[i] > 5 || raw[i] < t.sea - 1 ? City.BRIDGE : raw[i] - v > 9 ? City.TUNNEL : City.ROAD;
            if (Math.min(i, n - 1 - i) < TAPER) mode[i] = City.ROAD;
            // cuanto más lejos de las ciudades, peor
            double far = Math.min(1, Math.min(i, n - 1 - i) / 260.0), q = Noise.fbm(seed, i / 95.0, 3.5) + far * .22 - .1 - .3 * Math.max(0, 1 - Math.min(i, n - 1 - i) / 110.0);
            quality[i] = (byte) (q < .42 ? 0 : q < .58 ? 1 : q < .66 ? 2 : q < .82 ? 3 : 4);
            if ((mode[i] != City.ROAD || Math.min(i, n - 1 - i) < TAPER) && quality[i] > 1) quality[i] = 1;
        }
        if (deep) sink(raw, y, t.sea);
        h2 = Levels.follow(y);
        breakBridges();
        // un claro corto entre dos túneles sigue cubierto; un túnel corto se abre en trinchera o, si el monte es alto, se alarga
        runs((i, j) -> { if (mode[i] == City.ROAD && j - i < 14 && i > 0 && j < n && mode[i - 1] == City.TUNNEL && mode[j] == City.TUNNEL) Arrays.fill(mode, i, j, City.TUNNEL); });
        runs((i, j) -> {
            if (mode[i] != City.TUNNEL || j - i >= SHORT) return;
            double top = 0;
            for (int k = i; k < j; k++) top = Math.max(top, raw[k] - y[k]);
            if (top <= 15) { Arrays.fill(mode, i, j, City.ROAD); return; }
            int a0 = Math.max(TAPER, (i + j - SHORT) / 2), a1 = Math.min(n - TAPER, a0 + SHORT);
            for (int k = a0; k < a1; k++) if (mode[k] == City.ROAD) mode[k] = City.TUNNEL;
        });
        // tramos muy cortos de puente se funden con el vecino
        runs((i, j) -> { if (j - i < 9 && i > 0 && mode[i] != City.ROAD && (tube == null || !tube[i - 1])) Arrays.fill(mode, i, j, mode[i - 1]); });
        for (int i = 0; i < n; i++) if (mode[i] == City.TUNNEL && (quality[i] > 1 || tube != null && tube[i])) quality[i] = (byte) Math.min(1, quality[i]);
    }

    /** Hondura del suelo del tubo bajo el nivel del mar, cuesta de sus rampas (Levels no baja más de un bloque cada cuatro) y largo mínimo del tramo hondo. */
    public static final int SUNK = 10;
    private static final double SLOPE = .235;
    private static final int DEEP_RUN = 48;

    /** La mitad de las travesías largas de agua honda no va en puente: baja en rampa y cruza por dentro de un tubo. */
    private void sink(double[] raw, double[] y, int sea) {
        int floor = sea - SUNK;
        for (int i = TAPER; i < n - TAPER; ) {
            if (raw[i] > sea - 7) { i++; continue; }
            int p = i, q = i; // [p, q] hondo, con bajíos cortos en medio
            for (; i < n - TAPER; i++) { if (raw[i] <= sea - 7) q = i; else if (raw[i] > sea - 2 || i - q > 12) break; }
            if (q - p < DEEP_RUN || Rand.at(seed ^ 0x7B, p / 64, 0) > .5) continue;
            int a = p - 1, b = q + 1;
            while (a >= 0 && floor + (p - a) * SLOPE < y[a]) a--;
            while (b < n && floor + (b - q) * SLOPE < y[b]) b++;
            if (a < TAPER + 16 || b > n - 17 - TAPER) continue; // no cabe la rampa antes de la ciudad
            boolean hill = false;
            for (int k = a; k <= b; k++) hill |= raw[k] - y[k] > 9;
            if (hill) continue;
            if (tube == null) tube = new boolean[n];
            for (int k = a + 1; k < b; k++) { y[k] = k < p ? floor + (p - k) * SLOPE : k > q ? floor + (k - q) * SLOPE : floor; tube[k] = true; mode[k] = City.TUNNEL; }
            leaks.add(p + 8 + (int) (Rand.at(seed ^ 0x7C, p / 64, 1) * (q - p - 16)));
            i = Math.max(i, b);
        }
    }

    /** Largo mínimo de un túnel. */
    private static final int SHORT = 26;

    /** Recorre los tramos seguidos del mismo tipo: [i, j). */
    private void runs(java.util.function.BiConsumer<Integer, Integer> f) {
        for (int i = 0; i < n; ) { int j = i; while (j < n && mode[j] == mode[i]) j++; f.accept(i, j); i = j; }
    }

    /** Bloques desde el punto i hasta la boca de túnel más cercana, 0 en la propia boca; m si está a m o más. */
    public int mouth(int i, int m) {
        for (int k = 0; k < m; k++) if (i - k - 1 < 0 || i + k + 1 >= n || mode[i - k - 1] != City.TUNNEL || mode[i + k + 1] != City.TUNNEL) return k;
        return m;
    }

    /** Los puentes larguísimos sobre el mar están rotos en el centro: solo quedan pilares. */
    private void breakBridges() {
        for (int i = 0; i < n; ) {
            int j = i;
            while (j < n && mode[j] == City.BRIDGE) j++;
            if (j - i > 170) for (int k = i + 60; k < j - 60; k++) quality[k] = 5;
            i = Math.max(j, i + 1);
        }
    }

    /** Lugares y restos al borde del camino. */
    private void dress(WorldPlan w, City a, City b) {
        Rand r = new Rand(seed);
        for (int i = 60; i < n - (bridged ? 100 : 60); i += r.i(70, 190)) {
            if (mode[i] != City.ROAD || a.dist(x[i], z[i]) < 1.25 || b != null && b.dist(x[i], z[i]) < 1.25) continue;
            double q = r.d();
            String ty = q < .15 ? "gas" : q < .25 ? "motel" : q < .38 ? "checkpoint" : q < .5 ? "camp" : q < .58 ? "plane" : q < .64 ? "heli" : q < .74 ? "cabin" : q < .8 ? "farm" : q < .86 ? "radio" : q < .91 ? "crater" : q < .96 ? "trailers" : "cemetery";
            List<Pool.Choice> wild = Pool.get().wild;
            if (!wild.isEmpty() && r.chance(.4)) { Pool.Choice c = r.pick(wild); site(w.t, r, i, c.type(), c.w(), c.d()); }
            else {
                if (com.fallencities.util.Rand.at(seed, i, 0x5B) < .08) ty = "substation"; // por hash aparte: el resto del reparto no cambia
                int[] m = Buildings.min(ty); site(w.t, r, i, ty, m[0] + r.i(0, 6), m[1] + r.i(0, 6));
            }
        }
        for (int i = 14; i < n - 14; i += r.i(28, 100)) { // separados: nunca coinciden dos a la misma altura
            if (quality[i] == 5) continue;
            double q = r.d();
            float tx = x[i + 2] - x[i - 2], tz = z[i + 2] - z[i - 2];
            boolean ns = Math.abs(tz) > Math.abs(tx);
            Direction d = ns ? r.pick(Direction.NORTH, Direction.SOUTH) : r.pick(Direction.EAST, Direction.WEST);
            String ty = q < .45 ? "car" : q < .55 ? "burnt" : q < .63 ? "truck" : q < .7 ? "bus" : q < .76 ? "police" : q < .8 ? "tank" : q < .86 ? "barricade" : q < .93 ? "debris" : "roadsign";
            int len = switch (ty) { case "truck" -> 12; case "bus" -> 11; case "tank" -> 9; case "car", "burnt", "police" -> 6; case "barricade" -> 2; default -> 1; }, wd = switch (ty) { case "tank" -> 5; case "barricade" -> 7; case "debris", "roadsign" -> 1; default -> 3; };
            Rand qr = r.fork(i); // azar aparte: cambiar los vehículos instalados no mueve nada más
            long own = r.next();
            int wide = len == 6 ? 7 : 10;
            com.fallencities.Vehicles.Spec sp = mode[i] == City.ROAD && (len == 6 || ty.equals("tank")) && qr.chance(com.fallencities.FCConfig.VEHICLE_RATE.get()) ? com.fallencities.Vehicles.pick(qr, len == 6 ? com.fallencities.Vehicles.STREET : com.fallencities.Vehicles.ARMY, ns, ns ? wide : 20, ns ? 20 : wide) : null;
            double at = r.d(), nx = -tz / Math.hypot(tx, tz), nz = tx / Math.hypot(tx, tz);
            if (sp != null && put(sp.type(), i, nx, nz, qr.d(-4.5, 4.5), ns ? sp.w() : sp.d(), ns ? sp.d() : sp.w(), ns, d, own)) continue; // si no cabe, queda el de adorno
            if (ty.equals("barricade")) d = ns ? Direction.NORTH : Direction.EAST;
            put(ty, i, nx, nz, ty.equals("roadsign") ? at < .5 ? -HW : HW : ty.equals("barricade") ? 0 : at * 9 - 4.5, wd, len, ns, d, own);
        }
        com.fallencities.Vehicles.reserve(props);
    }

    /** Restos en un acceso: menos que en una carretera, y siempre dejan paso por un lado. */
    void litter(int from, int to) {
        Rand r = new Rand(seed ^ 0x3C);
        for (int i = from; i < to; i += r.i(60, 190)) {
            if (quality[i] >= 4) continue;
            float tx = x[i + 2] - x[i - 2], tz = z[i + 2] - z[i - 2];
            boolean ns = Math.abs(tz) > Math.abs(tx);
            double q = r.d(), l = Math.hypot(tx, tz), side = r.pick(-1, 1);
            String ty = q < .4 ? "car" : q < .6 ? "burnt" : q < .72 ? "truck" : q < .86 ? "debris" : "roadsign";
            put(ty, i, -tz / l, tx / l, ty.equals("roadsign") ? hw * side : (hw - 2.4) * side, ty.length() > 5 ? 1 : 3, ty.equals("truck") ? 12 : ty.length() > 5 ? 1 : 6, ns, ns ? r.pick(Direction.NORTH, Direction.SOUTH) : r.pick(Direction.EAST, Direction.WEST), r.next());
        }
    }

    /** Deja un objeto en la calzada, a off bloques del eje; si se sale, se arrima al centro. Todo el apoyo debe ser firme llano: nada flota. */
    private boolean put(String ty, int i, double nx, double nz, double off, int wd, int len, boolean ns, Direction d, long own) {
        int pw = ns ? wd : len, pd = ns ? len : wd;
        for (int k = 0; k < 3; k++, off = k == 1 ? off / 2 : 0) {
            int px = (int) Math.round(x[i] + nx * off - (pw - 1) / 2.0), pz = (int) Math.round(z[i] + nz * off - (pd - 1) / 2.0);
            boolean ok = (h2[i] & 1) == 0;
            for (int a = 0; a < pw && ok; a++) for (int b = 0; b < pd && ok; b++) {
                if (a > 0 && a < pw - 1 && b > 0 && b < pd - 1) continue;
                int q = over(px + a, pz + b, i, len > 9 ? 3.6 : 1.1);
                ok = q >= 0 && h2[q] == h2[i] && mode[q] == mode[i] && quality[q] != 5;
            }
            if (!ok) { if (pw * pd == 1) return false; continue; }
            props.add(new Prop(ty, px, pz, pw, pd, d, h2[i] >> 1, own));
            return true;
        }
        return false;
    }

    /** Punto del recorrido, cerca de i, sobre el que cae la columna; -1 si queda fuera de la carretera. air: lo que se aparta del cristal en un tubo. */
    private int over(int px, int pz, int i, double air) {
        int b = -1;
        double best = tube != null && tube[i] ? (hw - air) * (hw - air) : (hw + .4) * (hw + .4);
        for (int k = Math.max(0, i - 24); k <= Math.min(n - 1, i + 24); k++) { double q = (px - x[k]) * (px - x[k]) + (pz - z[k]) * (pz - z[k]); if (q < best) { best = q; b = k; } }
        return b;
    }

    private void site(Terrain t, Rand r, int i, String ty, int w, int d) {
        float tx = x[i + 3] - x[i - 3], tz = z[i + 3] - z[i - 3];
        boolean ns = Math.abs(tz) > Math.abs(tx);
        int side = r.pick(-1, 1);
        for (int k = 0; k < 2; k++, side = -side) {
            int lx = ns ? d : w, lz = ns ? w : d;
            for (int gap = 8; gap <= 18; gap += 5) {
                int x0 = ns ? (int) (side > 0 ? x[i] + gap : x[i] - gap - lx) : (int) x[i] - lx / 2, z0 = ns ? (int) z[i] - lz / 2 : (int) (side > 0 ? z[i] + gap : z[i] - gap - lz);
                int x1 = x0 + lx - 1, z1 = z0 + lz - 1;
                boolean hit = false;
                for (int q = Math.max(0, i - 90); q < Math.min(n, i + 90) && !hit; q++) hit = x[q] > x0 - 8 && x[q] < x1 + 8 && z[q] > z0 - 8 && z[q] < z1 + 8;
                if (hit) continue;
                double lo = 999, hi = -999, sum = 0;
                for (int p = 0; p <= 2; p++) for (int q = 0; q <= 2; q++) { double g = t.at(x0 + lx * p / 2.0, z0 + lz * q / 2.0); lo = Math.min(lo, g); hi = Math.max(hi, g); sum += g; }
                int lv = (int) Math.round(sum / 9), way = h2[i] >> 1;
                if (hi - lo > 8 || lo < t.sea - 1 || Math.abs(lv - way) > 6) break;
                lv = Math.max(way - gap / 6, Math.min(way + gap / 6, lv)); // casi al nivel de la carretera
                Direction f = ns ? side > 0 ? Direction.WEST : Direction.EAST : side > 0 ? Direction.NORTH : Direction.SOUTH;
                lots.add(new Lot(x0, z0, x1, z1, f, ty, 1, r.next(), r.d(.3, .8), Terrain.theme(t.biome(x0, lv, z0)), Math.max(lv, t.sea + 1)));
                return;
            }
        }
    }

    private void index() {
        Map<Long, List<Integer>> m = new HashMap<>();
        for (int i = 0; i < n; i++) { bx0 = Math.min(bx0, (int) x[i]); bz0 = Math.min(bz0, (int) z[i]); bx1 = Math.max(bx1, (int) x[i]); bz1 = Math.max(bz1, (int) z[i]); }
        for (int i = 0; i < n; i += 4) {
            int cx = Math.floorDiv((int) x[i], 16), cz = Math.floorDiv((int) z[i], 16);
            for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) m.computeIfAbsent(Memo.key(cx + a, cz + b), k -> new ArrayList<>()).add(i);
        }
        m.forEach((k, v) -> bucket.put(k, v.stream().mapToInt(i -> i).toArray()));
    }

    /** Ciudades en las que empieza y acaba. */
    List<City> ends() { return ca == null ? List.of() : cb == null ? List.of(ca) : List.of(ca, cb); }

    private int bx0 = 1 << 30, bz0 = 1 << 30, bx1 = -1 << 30, bz1 = -1 << 30;

    /** ¿Toca su recuadro el cuadrado de medio lado m centrado ahí? */
    boolean reaches(int px, int pz, int m) { m += hw + 8; return px >= bx0 - m && px <= bx1 + m && pz >= bz0 - m && pz <= bz1 + m; }

    /** Distancia del punto al eje; 99 si pasa de unos 60 bloques. */
    double closest(double px, double pz) {
        int[] b = bucket.get(Memo.key(Math.floorDiv((int) px, 16), Math.floorDiv((int) pz, 16)));
        double d = 99;
        if (b != null) for (int i : b) d = Math.min(d, Math.hypot(px - x[i], pz - z[i]));
        return d;
    }

    /** ¿Cae la columna en la calzada o el arcén? */
    public boolean covers(int px, int pz) { return closest(px, pz) <= hw + 1.5; }

    public boolean near(int cx, int cz, int m) {
        for (int a = -m; a <= m; a += 2) for (int b = -m; b <= m; b += 2) if (bucket.containsKey(Memo.key(cx + a, cz + b))) return true;
        return false;
    }

    public void sample(Cols c) {
        int cx = Math.floorDiv(c.x0 + Cols.M, 16), cz = Math.floorDiv(c.z0 + Cols.M, 16);
        for (Lot l : lots) {
            if (l.x1 < c.x0 || l.z1 < c.z0 || l.x0 >= c.x0 + Cols.N || l.z0 >= c.z0 + Cols.N) continue;
            for (int q = Math.max(l.z0, c.z0); q <= Math.min(l.z1, c.z0 + Cols.N - 1); q++) for (int p = Math.max(l.x0, c.x0); p <= Math.min(l.x1, c.x0 + Cols.N - 1); p++) if (c.kind[c.i(p, q)] == Cols.NONE) c.set(p, q, Cols.LOT, l.level * 2, 0, 0, l);
        }
        int[] b = bucket.get(Memo.key(cx, cz));
        if (b == null) return;
        double[] best = new double[Cols.N * Cols.N];
        Arrays.fill(best, 1e9);
        for (int s : b) for (int i = s; i < Math.min(n, s + 4); i++) {
            int px = Math.round(x[i]), pz = Math.round(z[i]);
            int end = way ? ca != null ? i : 999 : bridged ? i : Math.min(i, n - 1 - i), rad = end < TAPER || into != null && n - i < 14 ? 13 : 9;
            if (px < c.x0 - rad || pz < c.z0 - rad || px >= c.x0 + Cols.N + rad || pz >= c.z0 + Cols.N + rad) continue;
            // calzada de 13 y arcén de 1 a cada lado; al salir de la ciudad, la calzada y las aceras de la avenida menguan poco a poco
            double wide = end < 5 ? 10.49 : end < 10 ? 9.49 : end < 14 ? 8.49 : HALF, lane = end < 8 ? 7.5 : 6.5, turn = 0;
            if (hw < HW) { // el acceso sale con el ancho de la avenida y mengua hasta el suyo
                lane = end < 8 ? 7.5 : Math.max(hw - .5, 6.5 - (end - 8) * .3);
                wide = Math.max(hw + .49, end < 5 ? 10.49 : end < 10 ? 9.49 : end < TAPER ? lane + 1.99 : 0);
            }
            if (into != null) { // bocacalle: las esquinas se redondean hasta el borde de la otra calzada
                double d = n - 1 - i - 2.5;
                if (d < CORNER) { d = CORNER - Math.max(0, d); turn = CORNER - Math.sqrt(CORNER * CORNER - d * d); wide += turn; }
            }
            if (tube != null && tube[i]) wide = hw + 1.5; // una columna más: TubeGen pone cristal en toda la que toque el hueco, y así no falta ninguna
            int i0 = Math.max(0, i - 2), i1 = Math.min(n - 1, i + 2);
            double tx = x[i1] - x[i0], tz = z[i1] - z[i0], l = Math.hypot(tx, tz);
            tx /= l; tz /= l;
            for (int q = Math.max(c.z0, pz - rad); q <= Math.min(c.z0 + Cols.N - 1, pz + rad); q++) for (int p = Math.max(c.x0, px - rad); p <= Math.min(c.x0 + Cols.N - 1, px + rad); p++) {
                double ex = p - x[i], ez = q - z[i], d = ex * ex + ez * ez;
                int k = c.i(p, q);
                double lat = ex * -tz + ez * tx, fwd = ex * tx + ez * tz;
                // la carretera entra en el último cruce: ahí la acera no cierra el paso
                boolean open = end < TAPER && c.kind[k] != Cols.LANE && Math.abs(fwd) < 6 && (i < TAPER ? ca.opens(ga, p, q) : cb != null && cb.opens(gb, p, q));
                if (end == 0 && open && c.kind[k] == Cols.WALK && c.ref[k] instanceof City) { c.set(p, q, Cols.LANE, c.h2[k], -1, c.along[k], c.ref[k]); continue; }
                if (into != null && n - i < 6 && c.kind[k] == Cols.ROAD && c.ref[k] == into && Math.abs(fwd) <= 1.2 && Math.abs(lat) < hw - .5 + turn) { // el arcén y la línea del borde se abren
                    int off = (c.aux[k] & 255) - 64;
                    if (Math.abs(off) >= into.hw - 1) c.aux[k] = c.aux[k] & ~(255 | EDGE) | Integer.signum(off) * (into.hw - 1) + 64;
                    continue;
                }
                // medido de través: el ancho no cambia en las curvas
                if (Math.abs(lat) > wide && !open || d >= best[k] || Math.abs(fwd) > 1.2 || c.kind[k] != Cols.NONE && c.ref[k] != this) continue;
                best[k] = d;
                if (turn > 0) lat = Math.signum(lat) * (Math.abs(lat) < 2 ? Math.abs(lat) : Math.max(2, Math.abs(lat) - turn));
                int o = (int) Math.round(lat), aux = hw << 8 | quality[i] << 20, edge = end < 8 ? 7 : hw - 1;
                double main = Math.max(Math.abs(tx), Math.abs(tz));
                o = City.trace(lat, o, 0, main);
                if (o == 0) aux |= CENTER;
                if (Math.abs(Math.abs(lat) - edge) < .5 * main) aux |= EDGE;
                boolean walk = end < TAPER && Math.abs(lat) > lane && !open;
                o = Math.max(-hw, Math.min(hw, o));
                if (end < TAPER && !walk) o = Math.max(1 - hw, Math.min(hw - 1, o));
                c.set(p, q, walk ? Cols.WALK : mode[i] == City.BRIDGE ? Cols.BRIDGE : mode[i] == City.TUNNEL ? tube != null && tube[i] ? Cols.TUBE : Cols.TUNNEL : Cols.ROAD, height(i, fwd, 1 - lat * this.turn[i]), (o + 64) | aux, i, this);
            }
        }
    }

    private static final double HALF = HW + .49;
    /** Radio de las esquinas de una bocacalle. */
    private static final double CORNER = 6;
    /** Marcas de aux: por aquí pasan la línea central y la del borde. */
    public static final int CENTER = 1 << 17, EDGE = 1 << 18;

    /** Altura a fwd bloques del punto i. La franja de losa mide un bloque en todo el ancho, también en curva (scale = largo real de un paso ahí). */
    private int height(int i, double fwd, double scale) {
        int o = fwd > 0 ? 1 : -1, k = i + o;
        if (k < 0 || k >= n) return h2[i];
        if ((h2[i] & 1) != 0) return Math.abs(fwd) > .5 ? h2[k] : h2[i];
        return (h2[k] & 1) != 0 && scale - Math.abs(fwd) <= .5 ? h2[k] : h2[i];
    }
}
