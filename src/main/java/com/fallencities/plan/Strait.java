package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.FallenCities;
import com.fallencities.Struct;
import com.fallencities.build.Gate;
import com.fallencities.util.Memo;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.LongPredicate;
import net.minecraft.core.Direction;

/**
 * El puente gigante: solo existe si cruza el agua entre dos ciudades vecinas, y sustituye a la carretera que las uniría. Busca dónde tenderlo, traza la
 * carretera de cada ciudad hasta su punta y decide sus cotas y su estado. El eje va de frente (v = 0) a fondo; pasado el arco, el acceso de atrás se curva
 * hacia las u altas.
 * <p>
 * Tiene la prioridad de las carreteras: aquí solo se miran ciudades, terreno y estaciones. Cada puente es de una pareja de ciudades y se guarda con su
 * clave, la de {@link WorldPlan} para carreteras (celda y dirección).
 */
public final class Strait {
    /** Medidas del plano: ancho, largo y u del eje. Sobre el eje: anclaje del frente, las dos torres, los dos pilones del arco, radio de la curva y final de la calzada. */
    public static final int W = 92, D = 580, C = W / 2, A1 = 88, T1 = 160, T2 = 386, A2 = 458, P2 = 508, R = 100, END = 586;
    /** Alto de las torres sobre el tablero; sus plantas miden 8 desde ahí hacia abajo. */
    public static final int TALL = 64;
    /** Valor de {@link Shape#fort} cuando el fuerte no cabe sin excavar. */
    public static final int NO_FORT = Integer.MIN_VALUE;
    /** Paso de la malla con que se busca. */
    private static final int STEP = 64;
    /** Lo que se puede apartar el puente de lado del recuadro que forman sus dos ciudades. */
    static final int OFF = 600;
    /** Lo que queda como poco entre el centro del puente y el borde de cada ciudad, para que las dos carreteras tengan sitio. */
    private static final int ROOM = 450;
    /** Intentos de trazar las carreteras antes de dejar la pareja sin puente. */
    private static final int TRIES = 3;

    /** Un puente y las dos carreteras que acaban en él: front, desde la ciudad de delante; back, desde la de detrás. */
    public record Link(Landmarks.Spot spot, Road front, Road back) {}

    /** Estado del puente. DRY es el derrumbado sin agua debajo, con el barco varado; ya no sale solo, porque el puente cruza siempre agua. */
    public enum State { WHOLE, BROKEN, DRY }

    /**
     * Cotas y estado de un puente. Las alturas son de superficie: el primer bloque libre. e0 y e1, los extremos; deck, el tablero en las torres; base, lo alto de
     * los pilares de cada torre; fort, la explanada del fuerte o {@link #NO_FORT}; bed, el fondo bajo el vano. bad es la torre inclinada, 0 o 1.
     */
    public record Shape(long seed, int sea, int e0, int e1, int deck, int[] base, int fort, int bed, State state, int bad) {}

    /** Las cotas de un sitio ya elegido. */
    public static Shape shape(Terrain t, Landmarks.Spot s) {
        Shape q = shape(t, s, s.seed);
        if (q != null) return q;
        throw new IllegalStateException("puente sin sitio en " + s.x + " " + s.z); // no puede ser: el sitio salió de aquí
    }

    private static int ground(Terrain t, Landmarks.Spot s, int u, int v) { int[] a = s.world(u, v); return t.near(a[0], a[1]); }

    /** Null si no cabe. Mira primero lo que más descarta. */
    private static Shape shape(Terrain t, Landmarks.Spot s, long seed) {
        int sea = t.sea, mid = (T1 + T2) / 2, m = ground(t, s, C, mid), e0 = ground(t, s, C, 0) + 1, e1 = ground(t, s, C + 29, D - 4) + 1;
        if (e0 <= sea + 1 || e1 <= sea + 1 || m > Math.min(e0, e1) + 1) return null;
        int deck = Math.min(Math.max(sea + 31, Math.max(e0, e1) + 4), Math.min(e0 + 28, e1 + 30)), bed = m, wet = 0;
        if (deck < Math.max(e0, e1) - 8 || deck + TALL + 12 > t.roof) return null;
        for (int k = 0; k < 7; k++) { // de torre a torre
            int y = ground(t, s, C, T1 + 16 + (T2 - T1 - 32) * k / 6);
            if (y > deck - 14) return null;
            bed = Math.min(bed, y);
            if (y < sea - 3) wet++;
        }
        if (wet < 4) return null; // sin agua debajo no es un puente sobre el agua
        int[] base = new int[2];
        for (int k = 0; k < 2; k++) {
            int top = sea + 2;
            for (int o = -1; o <= 1; o++) { int y = ground(t, s, C + o * 14, k == 0 ? T1 : T2); if (y < sea - 34) return null; top = Math.max(top, y + 1); }
            if (top > deck - 14) return null;
            base[k] = deck - (deck - top) / 8 * 8;
        }
        int low = 0;
        for (int k = 0; k < 4; k++) { // la orilla llega a los anclajes y la calzada no se entierra
            int a = ground(t, s, C, A1 * k / 4), b = k == 3 ? ground(t, s, C, A2) : ground(t, s, k == 0 ? C + 22 : k == 1 ? C + 9 : C, D - 20 - k * 28);
            if (a > e0 + (deck - 6 - e0) * k / 4. + 9 || b > deck + 6) return null;
            if (a < sea - 10 || b < sea - 10) return null;
            if (a < sea) low++;
            if (b < sea) low++;
        }
        if (low > 4) return null;
        int f = ground(t, s, C - 14, (A2 + P2) / 2), fort = Math.max(sea + 2, Math.min(deck - 27, f + 1));
        dig: for (int u = C - 44; u <= C + 16; u += 15) for (int v = A2 + 5; v <= A2 + 45; v += 20) if (ground(t, s, u, v) > fort + 4) { fort = NO_FORT; break dig; } // en ladera habría que hacerle un foso
        Rand r = new Rand(seed ^ 0x6A7EL);
        boolean hurt = r.chance(.45);
        return new Shape(seed, sea, e0, e1, deck, base, fort, bed, hurt ? State.BROKEN : State.WHOLE, r.i(2));
    }

    /* ---------- entre qué ciudades ---------- */

    /** El puente de esa pareja de ciudades, o null si no lo tiene. Puede planear las dos ciudades y sus carreteras: fuera del hilo del servidor. */
    static Link link(WorldPlan w, long k) {
        int a = Memo.a(k), gz = Memo.b(k), dir = Math.floorMod(a, 3), gx = Math.floorDiv(a, 3);
        Struct type = Struct.GOLDEN_GATE;
        if (dir > 1 || !FCConfig.ROADS.get() || type.odds() == 0) return null;
        Site p = w.siteAt(gx, gz), q = p == null ? null : w.target(gx, gz, dir);
        if (q == null || Math.hypot(q.cx() - p.cx(), q.cz() - p.cz()) > type.gap()) return null; // separacion: lo más lejos que pueden estar las dos
        Rand r = new Rand(Rand.hash(w.seed ^ 0x1A2D01L, a, gz));
        if (!r.chance(type.odds())) return null;
        long t0 = System.nanoTime();
        boolean ew = Math.abs(q.cx() - p.cx()) >= Math.abs(q.cz() - p.cz());
        // el frente mira a la primera ciudad
        Direction front = ew ? q.cx() > p.cx() ? Direction.WEST : Direction.EAST : q.cz() > p.cz() ? Direction.NORTH : Direction.SOUTH;
        List<int[]> tried = new ArrayList<>();
        Terrain t = w.t;
        for (double[] o : places(w, k, p, q, ew, r.next())) {
            int x = (int) o[1], z = (int) o[2];
            if (tried.stream().anyMatch(c -> Math.hypot(c[0] - x, c[1] - z) < 200)) continue;
            Shape sh = shape(t, new Landmarks.Spot(type, a, gz, x, z, 0, front, 0, null), 0);
            if (sh == null || crowded(w, type, x, z, ew)) continue;
            tried.add(new int[]{x, z});
            Landmarks.Spot s = new Landmarks.Spot(type, a, gz, x, z, sh.e0 - 1, front, r.next(), Terrain.theme(t.biome(x, sh.e0 - 1, z)));
            s.sea = t.sea;
            s.door = s.g;
            sh = shape(t, s);
            City ca = w.cityAt(p), cb = w.cityAt(q);
            Road near = Road.link(w, ca, ca.gates().get(dir == 0 ? 1 : 3), door(s, false, sh), s, Rand.hash(w.seed ^ 0x0AD, a, gz));
            if (near == null || !sound(w, near, s, p, q)) { if (tried.size() == TRIES) break; continue; }
            Road far = Road.link(w, cb, cb.gates().get(dir == 0 ? 0 : 2), door(s, true, sh), s, Rand.hash(w.seed ^ 0x0AE, a, gz));
            if (far == null || !sound(w, far, s, p, q)) { if (tried.size() == TRIES) break; continue; }
            near.twin = far;
            if (FCConfig.POWER.get()) { near.power = PowerLine.of(near, w, ca, null); far.power = PowerLine.of(far, w, cb, null); }
            FallenCities.LOG.info("[FallenCities] puente gigante entre {} y {} en {} {}: carreteras de {} y {} bloques, en {} ms", ca.name, cb.name, x, z, near.n, far.n, (System.nanoTime() - t0) / 1_000_000);
            return new Link(s, near, far);
        }
        return null;
    }

    /**
     * Puntos con agua entre las dos ciudades y tierra a los lados, del mejor al peor: {nota, x, z}. Cada punto es solo de la pareja cuya línea le queda más
     * cerca, así dos parejas vecinas no eligen el mismo estrecho ni sus carreteras cruzan el puente de la otra.
     */
    private static List<double[]> places(WorldPlan w, long k, Site p, Site q, boolean ew, long seed) {
        Terrain t = w.t;
        int a = Memo.a(k), gz = Memo.b(k), gx = Math.floorDiv(a, 3), sea = t.sea;
        int pa = ew ? p.cx() : p.cz(), qa = ew ? q.cx() : q.cz(), pc = ew ? p.cz() : p.cx(), qc = ew ? q.cz() : q.cx();
        Site low = pa < qa ? p : q, high = low == p ? q : p;
        int lo = Math.min(pa, qa) + (int) (low.R() * 1.12) + ROOM, hi = Math.max(pa, qa) - (int) (high.R() * 1.12) - ROOM;
        List<double[]> other = new ArrayList<>(), found = new ArrayList<>();
        for (int j = -2; j <= 2; j++) for (int i = -2; i <= 2; i++) for (int d = 0; d < 2; d++) {
            if (i == 0 && j == 0 && d == a - gx * 3) continue;
            Site m = w.siteAt(gx + i, gz + j), o = m == null ? null : w.target(gx + i, gz + j, d);
            if (o != null) other.add(new double[]{m.cx(), m.cz(), o.cx(), o.cz()});
        }
        for (int v = Math.min(pc, qc) - OFF; v <= Math.max(pc, qc) + OFF; v += STEP) for (int u = lo; u <= hi; u += STEP) {
            int x = ew ? u : v, z = ew ? v : u, dx = ew ? 1 : 0, dz = 1 - dx;
            if (t.near(x, z) >= sea - 3) continue; // agua en medio, lo que casi todo descarta
            if (t.near(x - dx * 64, z - dz * 64) >= sea - 1 || t.near(x + dx * 64, z + dz * 64) >= sea - 1) continue;
            int e0 = t.near(x - dx * D / 2, z - dz * D / 2), e1 = t.near(x + dx * D / 2, z + dz * D / 2);
            if (e0 <= sea || e1 <= sea || Math.abs(e0 - e1) > 26) continue;
            boolean left = t.near(x - dz * 128, z - dx * 128) < sea - 1, right = t.near(x + dz * 128, z + dx * 128) < sea - 1;
            // una charca se rodea; una ría o una bahía, que se abre por un lado, se cruza si no hay un estrecho
            if (!left && !right || left != right && t.near(x + (right ? dz : -dz) * 224, z + (right ? dx : -dx) * 224) >= sea - 1) continue;
            double own = far(x, z, p.cx(), p.cz(), q.cx(), q.cz());
            boolean theirs = false;
            for (double[] o : other) if (far(x, z, o[0], o[1], o[2], o[3]) < own + 400) { theirs = true; break; }
            if (theirs) continue;
            found.add(new double[]{(left && right ? 0 : 40) + Math.abs(e0 - e1) * .3 + own * .01 + Rand.at(seed, x, z) * 6, x, z});
        }
        found.sort(Comparator.comparingDouble(o -> o[0]));
        return found;
    }

    /** Distancia de (x, z) al segmento que une dos ciudades. */
    private static double far(double x, double z, double ax, double az, double bx, double bz) {
        double dx = bx - ax, dz = bz - az, u = Math.max(0, Math.min(1, ((x - ax) * dx + (z - az) * dz) / (dx * dx + dz * dz)));
        return Math.hypot(x - ax - dx * u, z - az - dz * u);
    }

    /** ¿Alguna ciudad, estación o Tokio-3 encima? Se mira por tramos, que el puente es muy alargado. */
    private static boolean crowded(WorldPlan w, Struct type, int x, int z, boolean ew) {
        for (int k = -3; k <= 3; k++) {
            int a = ew ? k * type.hd / 3 : 0, b = ew ? 0 : k * type.hd / 3;
            if (w.inCity(x + a, z + b, 2 * type.hw + 60) || w.railBlocks(x + a, z + b, 2 * type.hw + 40)) return true;
        }
        return false;
    }

    /** Dónde acaba la carretera en cada punta, como los cruces de {@link City#gates()}: {x, z, cota, sentido hacia fuera del puente, 0, 0}. */
    private static int[] door(Landmarks.Spot s, boolean back, Shape sh) {
        if (!back) { int[] g = s.gate(); Direction d = s.out(); return new int[]{g[0], g[1], s.g, d.getStepX(), d.getStepZ(), 0, 0}; }
        // detrás acaba el tablero siguiendo su curva
        double[] a = Gate.plan(END, 0);
        double turn = (END - P2) / (double) R, du = Math.sin(turn), dv = Math.cos(turn);
        int[] o = s.world(0, 0), u = s.world(100, 0), v = s.world(0, 100), g = s.world((int) Math.round(a[0]), (int) Math.round(a[1]));
        int dx = (int) Math.round((du * (u[0] - o[0]) + dv * (v[0] - o[0])) / 100), dz = (int) Math.round((du * (u[1] - o[1]) + dv * (v[1] - o[1])) / 100);
        return new int[]{g[0], g[1], sh.e1 - 1, dx, dz, 0, 0};
    }

    /** ¿Vale la carretera? No cruza otra agua ancha, ni pasa por debajo de su puente, ni se sale de donde {@link WorldPlan} la buscará. */
    private static boolean sound(WorldPlan w, Road r, Landmarks.Spot s, Site p, Site q) {
        int run = 0, m = Road.MARGIN + OFF;
        for (int i = 0; i < r.n; i++) {
            run = r.mode[i] == City.BRIDGE && w.t.near((int) r.x[i], (int) r.z[i]) < w.t.sea - 1 ? run + 1 : 0;
            if (run > 220) return false;
            if (i < r.n - 8 && s.dist(r.x[i], r.z[i]) < 4) return false;
            if (r.x[i] < Math.min(p.cx(), q.cx()) - m || r.x[i] > Math.max(p.cx(), q.cx()) + m || r.z[i] < Math.min(p.cz(), q.cz()) - m || r.z[i] > Math.max(p.cz(), q.cz()) + m) return false;
        }
        return true;
    }

    /* ---------- consulta ---------- */

    /**
     * Claves de las parejas cuyo puente podría quedar a menos de q del punto. Solo cuentas: no mira ciudades ni terreno. Se para si take contesta true.
     */
    static void pairs(int spacing, int x, int z, int q, LongPredicate take) {
        for (int d = 0; d < 2; d++) {
            // una pareja va de su celda a una o dos más al este (0) o al sur (1), y su puente puede salirse OFF de lado
            int ex = d == 0 ? 0 : OFF, ez = d == 0 ? OFF : 0;
            int i0 = Math.floorDiv(x - q - ex, spacing) - (d == 0 ? 2 : 0), i1 = Math.floorDiv(x + q + ex, spacing);
            int j0 = Math.floorDiv(z - q - ez, spacing) - (d == 1 ? 2 : 0), j1 = Math.floorDiv(z + q + ez, spacing);
            for (int j = j0; j <= j1; j++) for (int i = i0; i <= i1; i++) if (take.test(Memo.key(i * 3 + d, j))) return;
        }
    }

    /** El puente más cercano de las parejas de hasta rings celdas alrededor. Tarda: fuera del hilo del servidor. */
    static Landmarks.Spot nearest(int spacing, int x, int z, int rings, java.util.function.LongFunction<Landmarks.Spot> sure) {
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing);
        Landmarks.Spot best = null;
        double near = 1e18;
        for (int k = 0; k <= rings; k++) {
            for (int j = -k; j <= k; j++) for (int i = -k; i <= k; i++) for (int d = 0; d < 2; d++) {
                // el puente de una pareja cae en el recuadro de sus celdas: si ni eso queda más cerca que lo hallado, no se calcula
                double ex = Math.max(0, Math.max((gx + i) * (double) spacing - OFF - x, x - (gx + i + (d == 0 ? 3 : 1)) * (double) spacing - OFF)), ez = Math.max(0, Math.max((gz + j) * (double) spacing - OFF - z, z - (gz + j + (d == 1 ? 3 : 1)) * (double) spacing - OFF));
                if (Math.max(Math.abs(i), Math.abs(j)) != k || Math.hypot(ex, ez) >= near) continue;
                Landmarks.Spot o = sure.apply(Memo.key((gx + i) * 3 + d, gz + j));
                if (o != null && Math.hypot(x - o.x, z - o.z) < near) { best = o; near = Math.hypot(x - o.x, z - o.z); }
            }
            if (best != null && near <= (double) (k - 2) * spacing) break;
        }
        return best;
    }

    private Strait() {}
}
