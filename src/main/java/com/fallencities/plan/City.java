package com.fallencities.plan;

import com.fallencities.build.Theme;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Plano completo de una ciudad: superficie, calles, manzanas, parcelas y metro. Función pura de la semilla y del terreno. */
public final class City {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    public static final byte NONE = 0, ROAD = 1, BRIDGE = 2, TUNNEL = 3;
    /** Ancho total (con aceras) de avenida y calle. */
    public static final int AVE = 17, ST = 11;

    public final long seed;
    public final int cx, cz, R;
    /** Metrópolis (rascacielos, metro, distritos) o pueblo. */
    public final boolean mega;
    public final String name;
    public final int population;
    public final Theme theme;
    private final Terrain t;
    private final int half, bx, bz, size;
    // superficie suavizada, rejilla de 16
    private final int gn, gx0, gz0;
    private final double[] surf;
    /** Cuánto se mueve el terreno natural de alrededor para que la ciudad encaje sin cortes. */
    private final float[] blend;
    // calles: posición inicial, ancho
    final int[] xs, zs, xw, zw;
    private final short[] colX, colZ;
    final int[][] node;
    final byte[][] v, h;
    /** Cruces con solo dos brazos en ángulo: ahí la calle gira en curva. 0 = no; si no, 4 + (1 brazo hacia +x) + (2 brazo hacia +z). */
    private final byte[][] bend;
    private final List<int[]> gates = new ArrayList<>();
    final double indAngle;
    public final List<Lot> lots = new ArrayList<>();
    private final Region[][] blk;
    public final List<Prop> props = new ArrayList<>();
    private final Map<Long, List<Prop>> propAt = new HashMap<>();
    public final List<Metro> metro = new ArrayList<>();
    public Viaduct viaduct;
    /** Trazado del metro; null en los pueblos. */
    private MetroPlan tube;
    /** Parcelas con sótano profundo: el metro las rodea. */
    final List<Lot> cellars = new ArrayList<>();

    /** Manzana, o varias unidas para un edificio grande. i1 y j1 inclusive. */
    private static final class Region {
        int i0, j0, i1, j1, x0, z0, x1, z1;
        double d;
        Pool.Zone zone;
        final List<Lot> lots = new ArrayList<>();
        boolean closed;
    }

    /** Medio lado del recinto. */
    public static int half(int R) { return (int) (R * 1.12) + 24; }

    /** Hasta dónde se retoca el terreno fuera del recinto. */
    public static final int BLEND = 112;

    public City(String name, long seed, int cx, int cz, int R, boolean mega, Terrain t) {
        this.seed = seed; this.cx = cx; this.cz = cz; this.R = R; this.t = t; this.mega = mega;
        Rand r = new Rand(seed);
        this.name = name;
        population = (int) (R * R * (.35 + r.d() * .4));
        half = half(R); bx = cx - half; bz = cz - half; size = 2 * half + 1;
        theme = Terrain.theme(t.biome(cx, t.near(cx, cz), cz));
        indAngle = r.d(0, Math.PI * 2);
        int m = BLEND / 16 + 1;
        gx0 = Math.floorDiv(bx, 16) - m; gz0 = Math.floorDiv(bz, 16) - m; gn = size / 16 + 2 * m + 2;
        surf = surface();
        int[][] a = lines(r.fork(2), bx, size, cx), b = lines(r.fork(3), bz, size, cz);
        xs = a[0]; xw = a[1]; zs = b[0]; zw = b[1];
        colX = index(xs, xw, bx, size); colZ = index(zs, zw, bz, size);
        node = new int[xs.length][zs.length];
        // escalones de pocas calles en rampa: casi todas quedan totalmente llanas
        int step = mega ? 3 : 2;
        for (int i = 0; i < xs.length; i++) for (int j = 0; j < zs.length; j++) node[i][j] = Math.max(t.sea + 1, (int) Math.round(surf(mx(i), mz(j)) / step) * step);
        v = new byte[xs.length][zs.length - 1];
        h = new byte[xs.length - 1][zs.length];
        blk = new Region[xs.length - 1][zs.length - 1];
        blocks(r.fork(4));
        blend = blending();
        big(r.fork(8));
        streets();
        doors();
        bend = bends();
        build(r.fork(5));
        transit(r.fork(6));
        furnish(r.fork(7));
        for (Prop p : props) { int pad = 6; for (int x = p.x() - pad >> 4; x <= p.x() + p.w() + pad >> 4; x++) for (int z = p.z() - pad >> 4; z <= p.z() + p.d() + pad >> 4; z++) propAt.computeIfAbsent(com.fallencities.util.Memo.key(x, z), k -> new ArrayList<>(4)).add(p); }
    }

    public List<Prop> propsAt(int chunkX, int chunkZ) { return propAt.getOrDefault(com.fallencities.util.Memo.key(chunkX, chunkZ), List.of()); }

    /* ---------- superficie ---------- */

    private double[] surface() {
        double[] raw = new double[gn * gn];
        for (int j = 0; j < gn; j++) for (int i = 0; i < gn; i++) raw[j * gn + i] = Math.max(t.node(gx0 + i, gz0 + j), t.sea + 2);
        // las montañas y barrancos del entorno no arrastran la altura de la ciudad: se recortan a su nivel dominante
        double base = level(raw), far = mega ? 16 : 12;
        for (int k = 0; k < raw.length; k++) raw[k] = Math.max(base - far, Math.min(base + far, raw[k]));
        double[] s = new double[raw.length], w = new double[25];
        // mediana 5x5: ignora picos y barrancos sueltos
        for (int j = 0; j < gn; j++) for (int i = 0; i < gn; i++) {
            int n = 0;
            for (int q = -2; q <= 2; q++) for (int p = -2; p <= 2; p++) if (i + p >= 0 && i + p < gn && j + q >= 0 && j + q < gn) w[n++] = raw[(j + q) * gn + i + p];
            Arrays.sort(w, 0, n);
            s[j * gn + i] = w[n / 2];
        }
        // medias móviles amplias: la ciudad sigue el relieve general, no cada loma
        int rad = mega ? 4 : 2;
        for (int k = 0; k < 3; k++) { s = blur(s, rad, true); s = blur(s, rad, false); }
        // pendiente máxima: media de las dos envolventes, que la cumplen siempre
        double max = mega ? .8 : 1.1, dia = max * 1.414;
        double[] up = s.clone(), lo = s.clone();
        for (int pass = 0; pass < 2; pass++) for (int c = 0; c < s.length; c++) {
            int k = pass == 0 ? c : s.length - 1 - c, sg = pass == 0 ? -1 : 1, i = k % gn, j = k / gn;
            for (int q = 0; q < 4; q++) {
                int p = i + (q == 0 ? sg : q == 1 ? 0 : q == 2 ? sg : -sg), o = j + (q == 0 ? 0 : sg);
                if (p < 0 || o < 0 || p >= gn || o >= gn) continue;
                double l = q < 2 ? max : dia;
                up[k] = Math.max(up[k], up[o * gn + p] - l); lo[k] = Math.min(lo[k], lo[o * gn + p] + l);
            }
        }
        for (int k = 0; k < s.length; k++) s[k] = (up[k] + lo[k]) / 2;
        return s;
    }

    /** Altura que comparte más terreno dentro del contorno; cuenta más lo cercano al centro. */
    private double level(double[] raw) {
        double[] n = new double[512];
        for (int j = 0; j < gn; j++) for (int i = 0; i < gn; i++) {
            double d = Math.hypot((gx0 + i) * 16 - cx, (gz0 + j) * 16 - cz) / R;
            if (d < 1) n[Math.max(0, Math.min(511, (int) raw[j * gn + i] + 64))] += 1.6 - d;
        }
        int best = 0;
        double top = -1;
        for (int y = 0; y < 512; y++) {
            double c = 0;
            for (int q = -10; q <= 10; q++) if (y + q >= 0 && y + q < 512) c += n[y + q] * (11 - Math.abs(q));
            if (c > top) { top = c; best = y; }
        }
        return best - 64;
    }

    private double[] blur(double[] s, int rad, boolean x) {
        double[] o = new double[s.length];
        for (int a = 0; a < gn; a++) {
            double sum = 0;
            int n = 0;
            for (int b = 0; b < rad; b++) { sum += s[x ? a * gn + b : b * gn + a]; n++; }
            for (int b = 0; b < gn; b++) {
                if (b + rad < gn) { sum += s[x ? a * gn + b + rad : (b + rad) * gn + a]; n++; }
                if (b - rad - 1 >= 0) { sum -= s[x ? a * gn + b - rad - 1 : (b - rad - 1) * gn + a]; n--; }
                o[x ? a * gn + b : b * gn + a] = sum / n;
            }
        }
        return o;
    }

    /** Desplazamiento del terreno: total junto a lo construido y nulo a BLEND bloques. */
    private float[] blending() {
        float[] w = new float[gn * gn];
        Arrays.fill(w, 99);
        for (int j = 0; j < gn; j++) for (int i = 0; i < gn; i++) if (regionNear((gx0 + i) * 16, (gz0 + j) * 16)) w[j * gn + i] = 0;
        for (int pass = 0; pass < 2; pass++) for (int c = 0; c < w.length; c++) {
            int k = pass == 0 ? c : w.length - 1 - c, sg = pass == 0 ? -1 : 1, i = k % gn, j = k / gn;
            for (int q = 0; q < 4; q++) {
                int p = i + (q == 0 ? sg : q == 1 ? 0 : q == 2 ? sg : -sg), o = j + (q == 0 ? 0 : sg);
                if (p >= 0 && o >= 0 && p < gn && o < gn) w[k] = Math.min(w[k], w[o * gn + p] + (q < 2 ? 1 : 1.414f));
            }
        }
        for (int k = 0; k < w.length; k++) {
            float f = Math.max(0, 1 - w[k] * 16 / BLEND);
            f = f * f * (3 - 2 * f);
            w[k] = f == 0 ? 0 : f * (float) (surf[k] - t.node(gx0 + k % gn, gz0 + k / gn));
        }
        return w;
    }

    private boolean regionNear(int x, int z) {
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
            short i = ix(x + a * 12), j = iz(z + b * 12);
            if (i == Short.MIN_VALUE || j == Short.MIN_VALUE || i >= 0 || j >= 0) continue;
            if (blk[~i][~j] != null) return true;
        }
        return false;
    }

    /** Bloques que sube (o baja) el terreno natural en un punto de los alrededores. */
    public double shift(int x, int z) { return grid(blend, x, z); }

    private double grid(float[] s, double x, double z) {
        double fx = x / 16 - gx0, fz = z / 16 - gz0;
        if (fx < 0 || fz < 0 || fx > gn - 1 || fz > gn - 1) return 0;
        int i = Math.min(gn - 2, (int) fx), j = Math.min(gn - 2, (int) fz);
        fx -= i; fz -= j;
        return (s[j * gn + i] * (1 - fx) + s[j * gn + i + 1] * fx) * (1 - fz) + (s[(j + 1) * gn + i] * (1 - fx) + s[(j + 1) * gn + i + 1] * fx) * fz;
    }

    public double surf(double x, double z) {
        double fx = x / 16 - gx0, fz = z / 16 - gz0;
        int i = Math.max(0, Math.min(gn - 2, (int) fx)), j = Math.max(0, Math.min(gn - 2, (int) fz));
        fx = Math.max(0, Math.min(1, fx - i)); fz = Math.max(0, Math.min(1, fz - j));
        double a = surf[j * gn + i] * (1 - fx) + surf[j * gn + i + 1] * fx, b = surf[(j + 1) * gn + i] * (1 - fx) + surf[(j + 1) * gn + i + 1] * fx;
        return a * (1 - fz) + b * fz;
    }

    /** 0 en el centro, 1 en el borde; el contorno es irregular. */
    public double dist(double x, double z) { return dist(seed, R, x - cx, z - cz); }

    /** Lo mismo sin tener la ciudad planeada: (dx, dz) desde su centro. */
    static double dist(long seed, int R, double dx, double dz) {
        double a = Math.atan2(dz, dx), k = .82 + .3 * Noise.n2(seed ^ 0x77, Math.cos(a) * 1.7 + 9, Math.sin(a) * 1.7 + 9);
        return Math.hypot(dx, dz) / (R * k);
    }

    public boolean near(int x, int z, int m) { return Math.abs(x - cx) <= half + m && Math.abs(z - cz) <= half + m; }

    /* ---------- calles ---------- */

    /** Las manzanas miden múltiplos de 16 para que los edificios encajen sin huecos. */
    private int gap(Rand r) { return mega ? r.pick(32, 48, 48, 48, 64) : r.pick(32, 32, 48); }

    private int[][] lines(Rand r, int from, int size, int c) {
        List<Integer> p = new ArrayList<>(), w = new ArrayList<>();
        p.add(c - AVE / 2); w.add(AVE);
        int each = mega ? 3 : 4, k = 1;
        for (int x = c + AVE / 2 + 1; ; k++) { x += gap(r); int q = k % each == 0 ? AVE : ST; if (x + q > from + size) break; p.add(x); w.add(q); x += q; }
        k = 1;
        for (int x = c - AVE / 2; ; k++) { int q = k % each == 0 ? AVE : ST; x -= gap(r) + q; if (x < from) break; p.add(0, x); w.add(0, q); }
        return new int[][]{p.stream().mapToInt(i -> i).toArray(), w.stream().mapToInt(i -> i).toArray()};
    }

    /** Por cada desplazamiento: i >= 0 calle i; negativo ~i manzana i (entre calle i e i+1); MIN fuera. */
    private static short[] index(int[] s, int[] w, int from, int size) {
        short[] c = new short[size];
        Arrays.fill(c, Short.MIN_VALUE);
        for (int i = 0; i < s.length; i++) {
            for (int k = 0; k < w[i]; k++) c[s[i] - from + k] = (short) i;
            if (i + 1 < s.length) for (int x = s[i] + w[i]; x < s[i + 1]; x++) c[x - from] = (short) ~i;
        }
        return c;
    }

    int mx(int i) { return xs[i] + xw[i] / 2; }

    int mz(int j) { return zs[j] + zw[j] / 2; }

    private byte mode(int x0, int z0, int h0, int x1, int z1, int h1, boolean ave) {
        int n = Math.max(2, (Math.abs(x1 - x0) + Math.abs(z1 - z0)) / 12), hill = 0, low = 0;
        for (int k = 0; k <= n; k++) {
            double f = k / (double) n, px = x0 + (x1 - x0) * f, pz = z0 + (z1 - z0) * f, g = t.at(px, pz) + shift((int) px, (int) pz), y = h0 + (h1 - h0) * f;
            if (g - y > 9) hill++;
            if (y - g > 7) low++;
        }
        if (hill > n * .3) return ave ? TUNNEL : NONE;
        if (low > n * .3) return ave ? BRIDGE : NONE;
        return ROAD;
    }

    /** Hay calle solo donde bordea una manzana viva: así ninguna acaba en la nada. */
    private void streets() {
        for (int i = 0; i < xs.length; i++) for (int j = 0; j < zs.length; j++) {
            if (j < v[i].length) { Region a = at2(i - 1, j), b = at2(i, j); if ((a != null || b != null) && (a != b)) v[i][j] = ROAD; }
            if (i < h.length) { Region a = at2(i, j - 1), b = at2(i, j); if ((a != null || b != null) && (a != b)) h[i][j] = ROAD; }
        }
        // las dos avenidas centrales cruzan también los huecos (colinas, lagos): por ellas entran las carreteras
        int ci = nearest(xs, xw, cx), cj = nearest(zs, zw, cz), a = 99999, b = -1;
        for (int j = 0; j < v[ci].length; j++) if (v[ci][j] != 0) { a = Math.min(a, j); b = Math.max(b, j); }
        for (int j = a; j <= b; j++) if (v[ci][j] == 0) v[ci][j] = mode(mx(ci), mz(j), node[ci][j], mx(ci), mz(j + 1), node[ci][j + 1], true);
        a = 99999; b = -1;
        for (int i = 0; i < h.length; i++) if (h[i][cj] != 0) { a = Math.min(a, i); b = Math.max(b, i); }
        for (int i = a; i <= b; i++) if (h[i][cj] == 0) h[i][cj] = mode(mx(i), mz(cj), node[i][cj], mx(i + 1), mz(cj), node[i + 1][cj], true);
    }

    private Region at2(int i, int j) { return i >= 0 && j >= 0 && i < blk.length && j < blk[0].length ? blk[i][j] : null; }

    private boolean live(int i, int j) {
        return j < v[i].length && v[i][j] != 0 || j > 0 && v[i][j - 1] != 0 || i < h.length && h[i][j] != 0 || i > 0 && h[i - 1][j] != 0;
    }

    /** Altura (en medios bloques) del eje de una calle. */
    private int streetH2(boolean vert, int i, int j, int at) {
        int a = vert ? zs[j] + zw[j] : xs[i] + xw[i], b = vert ? zs[j + 1] - 1 : xs[i + 1] - 1;
        return Levels.ramp(node[i][j], vert ? node[i][j + 1] : node[i + 1][j], at - a, b - a + 1);
    }

    /* ---------- parcelas ---------- */

    /** Decide qué manzanas se construyen: contorno irregular, sin comerse colinas ni meterse en el mar, y todas conectadas. */
    private void blocks(Rand r) {
        int nx = xs.length - 1, nz = zs.length - 1, ci = nearest(xs, xw, cx), cj = nearest(zs, zw, cz);
        boolean[][] ok = new boolean[nx][nz];
        for (int i = 0; i < nx; i++) for (int j = 0; j < nz; j++) {
            int x0 = xs[i] + xw[i], z0 = zs[j] + zw[j], x1 = xs[i + 1] - 1, z1 = zs[j + 1] - 1;
            double d = dist((x0 + x1) / 2.0, (z0 + z1) / 2.0);
            if (d > 1 || d > .8 && r.chance((d - .8) * 1.6)) continue;
            double lim = d < .45 ? 15 : 11, sum = 0;
            int bad = 0, sea = 0;
            for (int p = 0; p <= 3; p++) for (int q = 0; q <= 3; q++) {
                double g = t.at(x0 + (x1 - x0) * p / 3.0, z0 + (z1 - z0) * q / 3.0), e = g - flat(i, j, i, j, x0 + (x1 - x0) * p / 3.0, z0 + (z1 - z0) * q / 3.0);
                if (g < t.sea - 9) sea++;
                if (e > lim || e < -lim - 8) bad++;
                sum += e;
            }
            ok[i][j] = bad <= 3 && sea <= 8 && Math.abs(sum / 16) < lim;
        }
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        for (int a = -1; a <= 0; a++) for (int b = -1; b <= 0; b++) if (ci + a >= 0 && cj + b >= 0 && ci + a < nx && cj + b < nz) { ok[ci + a][cj + b] = true; q.add(new int[]{ci + a, cj + b}); }
        while (!q.isEmpty()) {
            int[] c = q.poll();
            int i = c[0], j = c[1];
            if (i < 0 || j < 0 || i >= nx || j >= nz || !ok[i][j] || blk[i][j] != null) continue;
            Region g = new Region();
            g.i0 = g.i1 = i; g.j0 = g.j1 = j;
            blk[i][j] = g;
            shape(g);
            for (int k = 0; k < 4; k++) q.add(new int[]{i + (k == 0 ? 1 : k == 1 ? -1 : 0), j + (k == 2 ? 1 : k == 3 ? -1 : 0)});
        }
    }

    private void shape(Region g) {
        g.x0 = xs[g.i0] + xw[g.i0]; g.z0 = zs[g.j0] + zw[g.j0]; g.x1 = xs[g.i1 + 1] - 1; g.z1 = zs[g.j1 + 1] - 1;
        double x = (g.x0 + g.x1) / 2.0, z = (g.z0 + g.z1) / 2.0;
        g.d = dist(x, z);
        g.zone = zone(g.d, x, z);
    }

    private boolean industrial(double x, double z) { return Math.cos(Math.atan2(z - cz, x - cx) - indAngle) > .62; }

    private Pool.Zone zone(double d, double x, double z) {
        double q = d + (Noise.fbm(seed ^ 0x20E, x / 170, z / 170) - .5) * .22;
        if (mega) {
            if (d > .42 && d < .93 && industrial(x, z)) return Pool.Zone.IND;
            return q < .24 ? Pool.Zone.CORE : q < .46 ? Pool.Zone.CITY : q < .62 ? Pool.Zone.SHOP : Pool.Zone.HOME;
        }
        return q < .16 && R > 190 ? Pool.Zone.CITY : q < .42 ? Pool.Zone.SHOP : Pool.Zone.HOME;
    }

    /** Suelo de una manzana: plano que une sus cuatro cruces. */
    private double flat(int i0, int j0, int i1, int j1, double x, double z) {
        double fx = Math.max(0, Math.min(1, (x - mx(i0)) / (mx(i1 + 1) - mx(i0)))), fz = Math.max(0, Math.min(1, (z - mz(j0)) / (mz(j1 + 1) - mz(j0))));
        return (node[i0][j0] * (1 - fx) + node[i1 + 1][j0] * fx) * (1 - fz) + (node[i0][j1 + 1] * (1 - fx) + node[i1 + 1][j1 + 1] * fx) * fz;
    }

    /** Suelo de un patio: llano junto a cada calle, con el desnivel reunido en el centro como en las cuestas. */
    private int yard(Region g, double x, double z) {
        double fx = Math.max(0, Math.min(1, (x - (g.x0 + g.x1) / 2.0) / 16 + .5)), fz = Math.max(0, Math.min(1, (z - (g.z0 + g.z1) / 2.0) / 16 + .5));
        return (int) Math.round((node[g.i0][g.j0] * (1 - fx) + node[g.i1 + 1][g.j0] * fx) * (1 - fz) + (node[g.i0][g.j1 + 1] * (1 - fx) + node[g.i1 + 1][g.j1 + 1] * fx) * fz);
    }

    private static int turns(int w, int d, Direction f) { return f.getAxis() == Direction.Axis.Z ? w : d; }

    /** Edificios enormes que se intentan en una metrópolis de radio 700. */
    private static final int BIG = 56;

    /** Une manzanas para los edificios enormes. */
    private void big(Rand r) {
        if (!mega) return;
        List<Pool.Special> l = new ArrayList<>(Pool.get().big);
        for (int q = l.size() - 1; q > 0; q--) java.util.Collections.swap(l, q, r.i(q + 1));
        // cada uno sale una vez como mucho; los rascacielos no faltan nunca y el resto se reparte el cupo
        l.sort(java.util.Comparator.comparingInt(s -> s.c().h() >= 120 ? 0 : 1));
        l = new ArrayList<>(l.subList(0, Math.min(l.size(), (int) Math.round(BIG * R / 700.0))));
        l.sort(java.util.Comparator.comparingInt(s -> -s.c().w() * s.c().d()));
        for (Pool.Special s : l) one(r, s);
    }

    private void one(Rand r, Pool.Special s) {
        Region best = null;
        Direction face = N;
        double score = 1e9;
        for (int i = 0; i < blk.length; i++) for (int j = 0; j < blk[0].length; j++) {
            Region a = blk[i][j];
            if (a == null || a.closed || a.d < s.d0() - .1 || a.d > s.d1() + .1 || s.ind() != (a.zone == Pool.Zone.IND)) continue;
            for (int turn = 0; turn < 2; turn++) {
                int w = turn == 0 ? s.c().w() : s.c().d(), d = turn == 0 ? s.c().d() : s.c().w(), i1 = i, j1 = j;
                while (i1 < blk.length && xs[i1 + 1] - xs[i] - xw[i] < w && xw[i1 + 1] != AVE) i1++;
                while (j1 < blk[0].length && zs[j1 + 1] - zs[j] - zw[j] < d && zw[j1 + 1] != AVE) j1++;
                if (i1 >= blk.length || j1 >= blk[0].length || xs[i1 + 1] - xs[i] - xw[i] < w || zs[j1 + 1] - zs[j] - zw[j] < d) continue;
                boolean ok = true;
                for (int p = i; p <= i1 && ok; p++) for (int q = j; q <= j1 && ok; q++) ok = blk[p][q] != null && !blk[p][q].closed;
                if (!ok) continue;
                int W = xs[i1 + 1] - xs[i] - xw[i], D = zs[j1 + 1] - zs[j] - zw[j], lo = 999, hi = -999;
                for (int p = i; p <= i1 + 1; p++) for (int q = j; q <= j1 + 1; q++) { lo = Math.min(lo, node[p][q]); hi = Math.max(hi, node[p][q]); }
                Region g = new Region();
                g.i0 = i; g.i1 = i1; g.j0 = j; g.j1 = j1;
                shape(g);
                if (g.d < s.d0() || g.d > s.d1()) continue;
                double q = (W * D - w * d) / 1500.0 + (hi - lo) * 1.5 + r.d() * 6;
                if (q < score) { score = q; best = g; face = turn == 0 ? r.pick(N, S) : r.pick(E, City.W); }
            }
        }
        if (best == null) return;
        if (put(best, face, -1, s.c(), r) == null) return; // no cabe en altura: las manzanas quedan como estaban
        best.closed = true;
        for (int p = best.i0; p <= best.i1; p++) for (int q = best.j0; q <= best.j1; q++) blk[p][q] = best;
    }

    private void build(Rand r) {
        java.util.Set<Region> all = new java.util.LinkedHashSet<>();
        for (Region[] a : blk) for (Region g : a) if (g != null) all.add(g);
        List<Region> l = new ArrayList<>(all);
        for (int q = l.size() - 1; q > 0; q--) java.util.Collections.swap(l, q, r.i(q + 1));
        // edificios singulares, uno o pocos por ciudad
        java.util.Set<Region> used = new java.util.HashSet<>();
        double k = mega ? R / 700.0 : R / 420.0;
        for (Pool.Special s : Pool.get().civic) {
            double want = s.n() * k;
            int n = (int) want + (r.chance(want - (int) want) ? 1 : 0);
            for (Region g : l) {
                if (n <= 0) break;
                if (used.contains(g) || g.closed || g.d < s.d0() || g.d > s.d1() || s.ind() && mega && g.zone != Pool.Zone.IND) continue;
                for (Direction f : sides(r)) if (put(g, f, 0, s.c(), r) != null) { n--; used.add(g); break; }
            }
        }
        Pool.Used seen = new Pool.Used();
        for (Region g : all) for (Lot q : g.lots) seen.add(q.type, q.x0, q.z0);
        l.sort(java.util.Comparator.comparingInt((Region g) -> g.i0).thenComparingInt(g -> g.j0));
        for (Region g : l) fill(g, r, seen);
        for (Region g : l) lots.addAll(g.lots);
    }

    private static Direction[] sides(Rand r) {
        Direction[] d = {N, E, S, W};
        for (int q = 3; q > 0; q--) { int k = r.i(q + 1); Direction x = d[q]; d[q] = d[k]; d[k] = x; }
        return d;
    }

    /** Coloca un edificio pegado al lado f de la manzana, a u bloques de su esquina (-1 = centrado). null si no cabe. */
    private Lot put(Region g, Direction f, int u, Pool.Choice c, Rand r) {
        boolean ns = f.getAxis() == Direction.Axis.Z;
        int len = ns ? g.x1 - g.x0 + 1 : g.z1 - g.z0 + 1, dep = ns ? g.z1 - g.z0 + 1 : g.x1 - g.x0 + 1;
        if (c.w() > len || c.d() > dep) return null;
        if (u < 0) u = (len - c.w()) / 2;
        if (u + c.w() > len) return null;
        int a0, b0, a1, b1;
        if (ns) { a0 = g.x0 + u; a1 = a0 + c.w() - 1; if (f == N) { b0 = g.z0; b1 = b0 + c.d() - 1; } else { b1 = g.z1; b0 = b1 - c.d() + 1; } }
        else { b0 = g.z0 + u; b1 = b0 + c.w() - 1; if (f == W) { a0 = g.x0; a1 = a0 + c.d() - 1; } else { a1 = g.x1; a0 = a1 - c.d() + 1; } }
        for (Lot q : g.lots) if (a0 <= q.x1 && a1 >= q.x0 && b0 <= q.z1 && b1 >= q.z0) return null;
        int mid = ns ? (a0 + a1) / 2 : (b0 + b1) / 2;
        int y = (int) Math.round(ns ? flat(g.i0, g.j0, g.i1, g.j1, mid, f == N ? mz(g.j0) : mz(g.j1 + 1)) : flat(g.i0, g.j0, g.i1, g.j1, f == W ? mx(g.i0) : mx(g.i1 + 1), mid));
        // la altura buena es la de la calle de delante en ese punto
        int c0 = ns ? g.i0 : g.j0, c1 = ns ? g.i1 : g.j1;
        for (int k = c0; k <= c1; k++) { int p = ns ? xs[k] : zs[k], q = ns ? xs[k + 1] + xw[k + 1] : zs[k + 1] + zw[k + 1]; if (mid >= p && mid < q) { y = (ns ? streetH2(false, k, f == N ? g.j0 : g.j1 + 1, mid) : streetH2(true, f == W ? g.i0 : g.i1 + 1, k, mid)) + 1 >> 1; break; } }
        boolean flat = true; // en una rampa, un escalón más haría un muro junto a la acera
        for (int k = c0; k <= c1; k++) { int p = ns ? xs[k] : zs[k], q = ns ? xs[k + 1] + xw[k + 1] : zs[k + 1] + zw[k + 1], m0 = ns ? a0 : b0, m1 = ns ? a1 : b1; if (mid >= p && mid < q) { boolean v0 = !ns; int k0 = ns ? k : f == W ? g.i0 : g.i1 + 1, k1 = ns ? f == N ? g.j0 : g.j1 + 1 : k; flat = streetH2(v0, k0, k1, m0) == streetH2(v0, k0, k1, m1); break; } }
        boolean raised = flat && g.zone != Pool.Zone.HOME && !c.type().equals("green") && !c.type().startsWith("pack:");
        int level = y + (raised ? 1 : 0);
        if (level - c.g() < -58 || level - c.g() + c.h() > 316) return null;
        // los sótanos profundos no se cruzan con las líneas de metro
        if (c.g() > 12 && (Math.abs(a0 - cx) < 16 || Math.abs(a1 - cx) < 16 || Math.abs(b0 - cz) < 16 || Math.abs(b1 - cz) < 16)) return null;
        double decay = Math.max(.1, Math.min(.9, .22 + .6 * Noise.fbm(seed ^ 0x33, a0 / 90.0, b0 / 90.0) + r.d(-.12, .12)));
        Lot q = new Lot(a0, b0, a1, b1, f, c.type(), r.i(c.f0(), c.f1()), r.next(), decay, theme, level);
        g.lots.add(q);
        if (c.g() > 12) cellars.add(q);
        return q;
    }

    /** Rellena los cuatro frentes de la manzana y deja patios, plazas o parques donde no llega la calle. */
    private void fill(Region g, Rand r, Pool.Used seen) {
        Pool pool = Pool.get();
        double open = switch (g.zone) { case CORE -> .05; case CITY -> .07; case SHOP -> .1; case HOME -> .14; default -> .1; };
        for (Direction f : sides(r)) {
            boolean ns = f.getAxis() == Direction.Axis.Z;
            int len = ns ? g.x1 - g.x0 + 1 : g.z1 - g.z0 + 1;
            for (int u = 0; u + 16 <= len; ) {
                int at = u;
                if (!free(g, f, u, 16, 16)) { u++; continue; }
                Lot q = null;
                if (r.chance(open)) q = put(g, f, u, park(r, g.zone), r);
                if (q == null) {
                    // cerca del centro los edificios altos; hacia fuera, más bajos
                    int room = 16;
                    while (room < 49 && free(g, f, u, room + 1, 16)) room++;
                    Pool.Choice c = pool.pick(g.zone, r, k -> free(g, f, at, k.w(), k.d()) && (mega || k.h() <= 24 && k.f0() <= 3 && !k.type().equals("parking") && !k.type().equals("flats")), seen, f == E ? g.x1 : g.x0 + (ns ? u : 0), f == S ? g.z1 : g.z0 + (ns ? 0 : u), room);
                    if (c == null) { u++; continue; }
                    q = put(g, f, u, c, r);
                    if (q == null) { u += 16; continue; }
                    seen.add(q.type, q.x0, q.z0);
                }
                u += turns(q.x1 - q.x0 + 1, q.z1 - q.z0 + 1, f);
            }
        }
        // interior sin calle
        for (int x = g.x0; x + 15 <= g.x1; x++) for (int z = g.z0; z + 15 <= g.z1; z++) {
            boolean ok = true;
            for (Lot q : g.lots) if (x <= q.x1 && x + 15 >= q.x0 && z <= q.z1 && z + 15 >= q.z0) { ok = false; z = Math.max(z, q.z1); break; }
            if (!ok || r.chance(.35)) continue;
            Pool.Choice c = park(r, g.zone);
            g.lots.add(new Lot(x, z, x + 15, z + 15, N, c.type(), 1, r.next(), .3, theme, yard(g, x + 8, z + 8)));
            z += 15;
        }
    }

    private static final Pool.Choice GREEN = new Pool.Choice("green", 16, 16, 1, 1, 1, 0, 0);

    private static Pool.Choice park(Rand r, Pool.Zone z) { List<Pool.Choice> l = Pool.get().parks(z); return l.isEmpty() || r.chance(.25) ? GREEN : r.pick(l); }

    private boolean free(Region g, Direction f, int u, int w, int d) {
        boolean ns = f.getAxis() == Direction.Axis.Z;
        int len = ns ? g.x1 - g.x0 + 1 : g.z1 - g.z0 + 1, dep = ns ? g.z1 - g.z0 + 1 : g.x1 - g.x0 + 1;
        if (u + w > len || d > dep) return false;
        int a0 = ns ? g.x0 + u : f == W ? g.x0 : g.x1 - d + 1, b0 = ns ? f == N ? g.z0 : g.z1 - d + 1 : g.z0 + u, a1 = a0 + (ns ? w : d) - 1, b1 = b0 + (ns ? d : w) - 1;
        for (Lot q : g.lots) if (a0 <= q.x1 && a1 >= q.x0 && b0 <= q.z1 && b1 >= q.z0) return false;
        return true;
    }

    /* ---------- metro y viaducto ---------- */

    private void transit(Rand r) {
        if (mega) {
            tube = new MetroPlan(this, r.fork(31), nearest(xs, xw, cx), nearest(zs, zw, cz));
            for (Metro m : tube.legs) if (!m.stations.isEmpty()) metro.add(m);
        }
        if (mega) {
            List<int[]> c = new ArrayList<>();
            for (int i = 0; i < xs.length; i++) if (xw[i] == AVE && Math.abs(mx(i) - cx) > 30 && Math.abs(mx(i) - cx) < R * .6) c.add(new int[]{0, i});
            for (int j = 0; j < zs.length; j++) if (zw[j] == AVE && Math.abs(mz(j) - cz) > 30 && Math.abs(mz(j) - cz) < R * .6) c.add(new int[]{1, j});
            if (!c.isEmpty()) viaduct = viaduct(r.pick(c), r);
        }
    }

    private static int nearest(int[] s, int[] w, int c) {
        int b = -1;
        for (int i = 0; i < s.length; i++) if (w[i] == AVE && (b < 0 || Math.abs(s[i] + w[i] / 2 - c) < Math.abs(s[b] + w[b] / 2 - c))) b = i;
        return b;
    }

    /** Tramo continuo de avenida desde el centro. Devuelve {desde, hasta} en índices de cruce. */
    private int[] span(boolean alongX, int k) {
        int n = alongX ? xs.length : zs.length, c = 0;
        for (int i = 0; i < n; i++) if (Math.abs(alongX ? mx(i) - cx : mz(i) - cz) < Math.abs(alongX ? mx(c) - cx : mz(c) - cz)) c = i;
        int a = c, b = c;
        while (a > 0 && (alongX ? h[a - 1][k] : v[k][a - 1]) == ROAD) a--;
        while (b < n - 1 && (alongX ? h[b][k] : v[k][b]) == ROAD) b++;
        return new int[]{a, b};
    }

    private Viaduct viaduct(int[] c, Rand r) {
        boolean alongX = c[0] == 1;
        int k = c[1];
        int[] s = span(alongX, k);
        if (s[1] - s[0] < 3) return null;
        int u0 = (alongX ? mx(s[0]) : mz(s[0])) + (bend(alongX, s[0], k) ? 14 : 6), u1 = (alongX ? mx(s[1]) : mz(s[1])) - (bend(alongX, s[1], k) ? 14 : 6);
        return new Viaduct(this, alongX, alongX ? mz(k) : mx(k), u0, u1, r.next());
    }

    private boolean bend(boolean alongX, int c, int k) { return (alongX ? bend[c][k] : bend[k][c]) != 0; }

    /** Altura del suelo de la avenida en un punto de su eje. */
    public int axisY(boolean alongX, int line, int u) {
        int o = u - (alongX ? bx : bz);
        short c = o < 0 || o >= size ? Short.MIN_VALUE : (alongX ? colX : colZ)[o];
        int q = (alongX ? colZ : colX)[line - (alongX ? bz : bx)];
        if (c == Short.MIN_VALUE || q < 0) return (int) surf(alongX ? u : line, alongX ? line : u);
        if (c >= 0) return alongX ? node[c][q] : node[q][c];
        return (alongX ? streetH2(false, ~c, q, u) : streetH2(true, q, ~c, u)) >> 1;
    }

    /* ---------- mobiliario ---------- */

    private void furnish(Rand r) {
        for (int i = 0; i < xs.length; i++) for (int j = 0; j < zs.length; j++) {
            if (j < v[i].length && v[i][j] == ROAD) segment(r.fork(i * 4096L + j * 2L), true, i, j);
            if (i < h.length && h[i][j] == ROAD) segment(r.fork(i * 4096L + j * 2L + 1), false, i, j);
        }
    }

    private void segment(Rand r, boolean vert, int i, int j) {
        int a = vert ? zs[j] + zw[j] : xs[i] + xw[i], b = vert ? zs[j + 1] - 1 : xs[i + 1] - 1, w = vert ? xw[i] : zw[j], c = vert ? mx(i) : mz(j);
        double d = dist(vert ? c : (a + b) / 2.0, vert ? (a + b) / 2.0 : c);
        boolean ave = w == AVE, town = d < .6;
        int hw = w / 2, walk = ave ? 3 : 2, lanes = hw - walk;
        // farolas alternas en el bordillo; en las avenidas, árboles entre ellas
        for (int u = a + 5, k = 0; u < b - 3; u += 14, k++) {
            int o = (k & 1) == 0 ? lanes + 1 : -lanes - 1;
            if (r.chance(town ? .85 : .5)) prop(r, "lamp", vert, c + o, u, 1, 1, vert ? o > 0 ? W : E : o > 0 ? N : S);
            if (ave && u + 7 < b - 3 && r.chance(.6)) prop(r, "tree", vert, c + (k % 2 == 0 ? 1 : -1) * (lanes + 1), u + 7, 1, 1, N);
        }
        // vehículos aparcados junto al bordillo o abandonados en su carril; solo en tramos llanos
        int cars = (int) Math.round((b - a) / 16.0 * (d < .3 ? 1.3 : town ? 1 : .5) * r.d(.4, 1.5));
        for (int k = 0; k < cars; k++) {
            double q = r.d();
            String ty = q < .74 ? "car" : q < .82 ? "burnt" : q < .87 ? "police" : q < .91 ? "ambulance" : q < .96 ? "bus" : "truck";
            boolean cross = r.chance(.1) && !ave && !ty.equals("bus") && !ty.equals("truck");
            int cl = ty.equals("bus") ? 11 : ty.equals("truck") ? 12 : 6, side = r.pick(-1, 1);
            int o = cross ? 0 : side * (r.chance(.6) ? lanes - 1 : ave ? 2 : 1);
            int u = r.i(a + 2, Math.max(a + 2, b - cl - 2));
            Direction dir = cross ? vert ? r.pick(E, W) : r.pick(N, S) : vert ? side > 0 ? N : S : side > 0 ? E : W;
            boolean alongZ = vert ^ cross;
            int cw = alongZ ? 3 : cl, cd = alongZ ? cl : 3;
            Rand qr = r.fork(k + 77); // azar aparte: cambiar los vehículos instalados no mueve nada más
            // utilizable: se monta al acercarse un jugador. Se prueban varios modelos y huecos; si ninguno cabe, queda el de adorno
            boolean live = false;
            if (qr.chance(com.fallencities.FCConfig.VEHICLE_RATE.get())) for (int g = 0; g < 8 && !live; g++) {
                int room = b - a - 7;
                com.fallencities.Vehicles.Spec sp = com.fallencities.Vehicles.pick(qr, vert, vert ? 2 * lanes + 1 : room, vert ? room : 2 * lanes + 1);
                if (sp == null) break;
                int len = vert ? sp.d() : sp.w(), wid = vert ? sp.w() : sp.d(), way = g % 2 == 0 ? side : -side;
                live = prop(qr, sp.type(), vert, c + (wid > lanes ? -wid / 2 : way > 0 ? 1 : -wid), qr.i(a + 3, b - len - 3), sp.w(), sp.d(), N);
            }
            if (live) { r.next(); continue; }
            prop(r, ty, vert, vert ? c + o - cw / 2 : c + o - cd / 2, u, cw, cd, dir);
        }
        // paradas con su banco y su papelera, bocas de incendio y algo de escombro junto a los edificios
        if (ave && town && r.chance(.45)) {
            int side = r.pick(-1, 1), o = c + side * hw, u = r.i(a + 6, Math.max(a + 6, b - 12));
            if (prop(r, "busstop", vert, o, u, vert ? 1 : 4, vert ? 4 : 1, vert ? side > 0 ? W : E : side > 0 ? N : S)) prop(r, "trash", vert, o, u + 5, 1, 1, N);
        }
        if (r.chance(.35)) prop(r, "hydrant", vert, c + r.pick(-1, 1) * (lanes + 1), r.i(a + 2, b - 2), 1, 1, N);
        for (int k = r.i(0, town ? 3 : 1); k > 0; k--) prop(r, "debris", vert, c + r.pick(-1, 1) * hw, r.i(a + 1, b - 2), 1, 1, N);
        if (r.chance(town ? .08 : .04)) { int bw = ave ? lanes : 2 * lanes + 1; prop(r, "barricade", vert, ave && r.chance(.5) ? c + 1 : c - lanes, r.i(a + 6, Math.max(a + 6, b - 8)), vert ? bw : 2, vert ? 2 : bw, vert ? N : E); } // en las avenidas, solo un sentido
        if (r.chance(d < .3 ? .12 : .04)) prop(r, "collapse", vert, c - 4, r.i(a + 6, Math.max(a + 6, b - 16)), 9, 9, N);
    }

    private boolean prop(Rand r, String type, boolean vert, int across, int along, int w, int d, Direction dir) {
        int x = vert ? across : along, z = vert ? along : across;
        for (int k = props.size() - 1, n = 0; k >= 0 && n < 40; k--, n++) { Prop p = props.get(k); if (p.w() * p.d() > 1 && w * d > 1 && x < p.x() + p.w() + 1 && x + w + 1 > p.x() && z < p.z() + p.d() + 1 && z + d + 1 > p.z()) return false; }
        if (mouth(x, z, w, d)) return false;
        // todo el apoyo debe estar a la misma altura: nada flota ni se clava en una cuesta
        int y = Integer.MIN_VALUE;
        Cell c = new Cell();
        for (int a = 0; a < w; a++) for (int b = 0; b < d; b++) {
            int q = at(c, x + a, z + b);
            if (q == Integer.MIN_VALUE || c.k == Cols.MEDIAN && !type.equals("collapse")) return false;
            if (y == Integer.MIN_VALUE) y = q; else if (y != q) return false;
        }
        // en la acera la losa se quita debajo (o es bloque entero, ver PropArt): el objeto llega al suelo macizo
        boolean walk = c.k == Cols.WALK;
        if ((y & 1) != 0 && !walk) return false;
        props.add(new Prop(type, x, z, w, d, dir, y >> 1, r.next()));
        return true;
    }

    /** ¿Estorba en la entrada de una boca de metro? */
    private boolean mouth(int x, int z, int w, int d) { return tube != null && tube.mouth(x, z, w, d); }

    /** Una columna del plano. */
    private static final class Cell {
        byte k;
        int h2, aux, along;
        Object ref;

        void set(byte k, int h2, int aux, int along, Object ref) { this.k = k; this.h2 = h2; this.aux = aux; this.along = along; this.ref = ref; }
    }

    /** Altura de lo que se pisa en la calle, en medios bloques, o MIN si no hay calle. */
    private int at(Cell c, int x, int z) {
        cell(c, x, z);
        return c.k == Cols.NONE || c.k == Cols.LOT || c.k == Cols.GREEN || c.k == Cols.PLAZA || c.k == Cols.TUNNEL || c.k == Cols.BRIDGE ? Integer.MIN_VALUE : c.h2 + (c.k == Cols.WALK ? 1 : 0);
    }

    /* ---------- consulta por columnas ---------- */

    public void sample(Cols c) {
        if (!near(c.x0 + Cols.N / 2, c.z0 + Cols.N / 2, Cols.N)) return;
        Cell o = new Cell();
        for (int z = c.z0; z < c.z0 + Cols.N; z++) for (int x = c.x0; x < c.x0 + Cols.N; x++) {
            cell(o, x, z);
            if (o.k != Cols.NONE) c.set(x, z, o.k, o.h2, o.aux, o.along, o.ref);
        }
    }

    private void cell(Cell c, int x, int z) {
        c.k = Cols.NONE;
        int ox = x - bx, oz = z - bz;
        if (ox < 0 || oz < 0 || ox >= size || oz >= size) return;
        short a = colX[ox], b = colZ[oz];
        if (a == Short.MIN_VALUE || b == Short.MIN_VALUE) return;
        if (a >= 0 && b >= 0) cross(c, x, z, a, b);
        else if (a >= 0) street(c, x, z, true, a, ~b);
        else if (b >= 0) street(c, x, z, false, ~a, b);
        else {
            Region g = blk[~a][~b];
            if (g != null) inside(c, g, x, z);
        }
    }

    /** Columna dentro de una manzana: edificio, o patio entre edificios. */
    private void inside(Cell c, Region g, int x, int z) {
        for (Lot q : g.lots) if (q.has(x, z)) { c.set(Cols.LOT, q.level * 2, 0, 0, q); return; }
        c.set(g.zone == Pool.Zone.HOME || !mega ? Cols.GREEN : Cols.PLAZA, yard(g, x, z) * 2, 0, 0, this);
    }

    private static int walk(int w) { return w == AVE ? 3 : 2; }

    private boolean armX(int i, int j, boolean plus) { return plus ? i < h.length && h[i][j] != 0 : i > 0 && h[i - 1][j] != 0; }

    private boolean armZ(int i, int j, boolean plus) { return plus ? j < v[i].length && v[i][j] != 0 : j > 0 && v[i][j - 1] != 0; }

    private byte[][] bends() {
        byte[][] b = new byte[xs.length][zs.length];
        for (int i = 0; i < xs.length; i++) for (int j = 0; j < zs.length; j++) {
            boolean e = armX(i, j, true), s = armZ(i, j, true);
            if (e != armX(i, j, false) && s != armZ(i, j, false)) b[i][j] = (byte) (4 + (e ? 1 : 0) + (s ? 2 : 0));
        }
        // por las puertas entra una carretera de frente: ahí no se gira
        for (int[] g : gates) b[g[5]][g[6]] = 0;
        return b;
    }

    /** Hasta dónde llega la curva de una esquina, contado desde el bordillo. */
    private int radius(int i, int j) { return xw[i] == AVE && zw[j] == AVE ? 7 : xw[i] == AVE || zw[j] == AVE ? 5 : 4; }

    /**
     * Esquina redondeada de un cruce. En los codos la calle entera gira con el mismo ancho (calzada, bordillo y acera son arcos
     * con el mismo centro); en los demás cruces solo se redondea el bordillo. Devuelve false si la columna no es de la esquina.
     */
    private boolean corner(Cell c, int x, int z, int i, int j) {
        int dx = x - mx(i), dz = z - mz(j), lx = xw[i] / 2 - walk(xw[i]), lz = zw[j] / 2 - walk(zw[j]), R = radius(i, j), b = bend[i][j];
        if (b == 0) {
            int px = Math.abs(dx) - lx, pz = Math.abs(dz) - lz;
            if (px <= 0 || pz <= 0 || px > R || pz > R || !armX(i, j, dx > 0) || !armZ(i, j, dz > 0)) return false;
            if (Math.hypot(R - px + .5, R - pz + .5) <= R) return false;
            c.set(Cols.LANE, node[i][j] * 2, -1, dist(x, z) < .55 ? 0 : 1, this);
            return true;
        }
        double u = lx + .5 + R - dx * ((b & 1) != 0 ? 1 : -1), t = lz + .5 + R - dz * ((b & 2) != 0 ? 1 : -1);
        if (u <= 0 || t <= 0) return false;
        double f = Math.atan2(t, u) / (Math.PI / 2), s = f * f * (3 - 2 * f), half = lx + (lz - lx) * s, wide = walk(xw[i]) + (walk(zw[j]) - walk(xw[i])) * s, mid = R + .5 + half, off = Math.hypot(u, t) - mid;
        if (off > half + .5 + wide) return true; // fuera de la curva: campo
        boolean lane = Math.abs(off) <= half + .5;
        int hw = half < 4 ? 5 : 8, o = (int) Math.round(off);
        for (int line = -3; line <= 3; line += 3) if (line == 0 || hw == 8) o = trace(off, o, line, Math.max(u, t) / Math.hypot(u, t));
        c.set(lane ? Cols.LANE : Cols.WALK, node[i][j] * 2, (o + 64) | hw << 8, 100 + (int) (f * Math.PI / 2 * mid) << 1 | (dist(x, z) < .55 ? 0 : 1), this);
        return true;
    }

    /**
     * Línea pintada de un bloque a la distancia line del eje: en cada paso del eje principal hay una sola columna, sin huecos ni dientes
     * en las diagonales. o = desplazamiento redondeado; main = parte de la dirección que va por el eje principal.
     */
    static int trace(double off, int o, int line, double main) {
        if (Math.abs(off - line) < .5 * main) return line;
        return o == line ? off < line ? line - 1 : line + 1 : o;
    }

    private void cross(Cell c, int x, int z, int i, int j) {
        Region in = at2(i, j);
        if (in != null && in == at2(i - 1, j) && in == at2(i, j - 1) && in == at2(i - 1, j - 1)) { inside(c, in, x, z); return; }
        if (!live(i, j) || corner(c, x, z, i, j)) return;
        int dx = Math.abs(x - mx(i)), dz = Math.abs(z - mz(j)), lx = xw[i] / 2 - walk(xw[i]), lz = zw[j] / 2 - walk(zw[j]);
        boolean walk = dx > lx && dz > lz;
        // si falta un brazo, la acera cierra el lado
        if (!walk && dx > lx) walk = !armX(i, j, x > mx(i));
        if (!walk && dz > lz) walk = !armZ(i, j, z > mz(j));
        c.set(walk ? Cols.WALK : Cols.LANE, node[i][j] * 2, -1, dist(x, z) < .55 ? 0 : 1, this);
    }

    private void street(Cell c, int x, int z, boolean vert, int i, int j) {
        byte m = vert ? v[i][j] : h[i][j];
        int off = vert ? x - mx(i) : z - mz(j), w = vert ? xw[i] : zw[j], hw = w / 2, o = Math.abs(off);
        if (m == 0) {
            Region p = vert ? at2(i - 1, j) : at2(i, j - 1);
            if (p != null && p == at2(i, j)) inside(c, p, x, z);
            return;
        }
        int u = vert ? z : x, h2 = streetH2(vert, i, j, u), from = vert ? zs[j] + zw[j] : xs[i] + xw[i], to = vert ? zs[j + 1] - 1 : xs[i + 1] - 1;
        int edge = Math.min(u - from, to - u);
        if (edge < 6 && corner(c, x, z, vert || edge == u - from ? i : i + 1, !vert || edge == u - from ? j : j + 1)) return;
        if (m == TUNNEL && !deep(vert, i, j, u, edge, h2)) m = ROAD;
        double d = dist(x, z);
        byte k = m == BRIDGE ? Cols.BRIDGE : m == TUNNEL ? Cols.TUNNEL : o > hw - walk(w) ? Cols.WALK : w == AVE && o == 0 && edge > 4 ? Cols.MEDIAN : Cols.LANE;
        // aux: desplazamiento con signo + 64, y ancho; along: distancia al cruce y zona
        c.set(k, h2, (off + 64) | (hw << 8) | (vert ? 1 << 16 : 0), edge << 1 | (d < .55 ? 0 : 1), this);
    }

    /** Una avenida solo va en túnel donde de verdad tiene un monte encima; el resto es calle normal con taludes. */
    private boolean deep(boolean vert, int i, int j, int u, int edge, int h2) {
        if (edge < 13) return false;
        for (int q = -12; q <= 12; q += 12) { int x = vert ? mx(i) + q : u, z = vert ? u : mz(j) + q; if (t.at(x, z) + shift(x, z) < h2 / 2.0 + 11) return false; }
        return true;
    }

    private int[] ends(boolean alongX, int k) {
        int n = alongX ? h.length : v[k].length, a = n, b = 0;
        for (int i = 0; i < n; i++) if ((alongX ? h[i][k] : v[k][i]) != 0) { a = Math.min(a, i); b = Math.max(b, i + 1); }
        return new int[]{Math.min(a, b), b};
    }

    /** Extremos de avenida que llegan al borde, para enganchar carreteras: {x, z, y, dirX, dirZ, cruce i, cruce j}. Orden: oeste, este, norte, sur. */
    public List<int[]> gates() { return gates; }

    private void doors() {
        int ci = nearest(xs, xw, cx), cj = nearest(zs, zw, cz);
        int[] a = ends(true, cj), b = ends(false, ci);
        gates.add(new int[]{xs[a[0]] - 1, mz(cj), node[a[0]][cj], -1, 0, a[0], cj});
        gates.add(new int[]{xs[a[1]] + xw[a[1]], mz(cj), node[a[1]][cj], 1, 0, a[1], cj});
        gates.add(new int[]{mx(ci), zs[b[0]] - 1, node[ci][b[0]], 0, -1, ci, b[0]});
        gates.add(new int[]{mx(ci), zs[b[1]] + zw[b[1]], node[ci][b[1]], 0, 1, ci, b[1]});
    }

    /** ¿Es calzada esta columna de la salida g (de gates() o exit()) cuando hay carretera? Sigue el ancho de la avenida y redondea el bordillo como en cualquier otra esquina. */
    boolean opens(int[] g, int x, int z) {
        int i = g[5], j = g[6], dx = x - mx(i), dz = z - mz(j);
        boolean ax = g[3] != 0;
        int lx = xw[i] / 2 - walk(xw[i]), lz = zw[j] / 2 - walk(zw[j]);
        int out = dx * g[3] + dz * g[4] - (ax ? lx : lz), side = Math.abs(ax ? dz : dx) - (ax ? lz : lx), R = radius(i, j);
        if (out <= 0 || out > R) return false;
        if (side <= 0) return true;
        return side <= R && (ax ? armZ(i, j, dz > 0) : armX(i, j, dx > 0)) && Math.hypot(R - side + .5, R - out + .5) > R;
    }

    /** Lo más larga que puede ser la calle de una estación: si el borde queda más lejos, cruzaría montes y barrancos. */
    private static final int REACH = 240;

    /** Cruce de borde desde el que llegar a (tx,tz), que queda fuera de la ciudad hacia (dx,dz): el más cercano, a REACH bloques como mucho. Como los de gates(). Null si no hay. */
    int[] exit(int dx, int dz, int tx, int tz) {
        boolean ax = dx != 0;
        int[] c = ax ? zs : xs, w = ax ? zw : xw, r = null;
        int at = ax ? tz : tx, goal = ax ? tx : tz, best = REACH;
        for (int j = 0; j < c.length; j++) {
            int off = Math.abs(c[j] + w[j] / 2 - at), n = (ax ? xs : zs).length;
            if (off >= 60) continue;
            for (int k = 0; k < n; k++) {
                int i = (dx + dz > 0) ? n - 1 - k : k, s = (dx + dz > 0) ? i - 1 : i;
                if (s < 0 || s >= n - 1 || (ax ? h[s][j] : v[j][s]) != ROAD) continue;
                int out = (ax ? xs : zs)[i] + (dx + dz > 0 ? (ax ? xw : zw)[i] : -1);
                int far = (goal - out) * (dx + dz);
                if (far > 0 && far + off < best) {
                    r = ax ? new int[]{out, mz(j), node[i][j], dx, 0, i, j} : new int[]{mx(j), out, node[j][i], 0, dz, j, i};
                    best = far + off;
                }
                break;
            }
        }
        return r;
    }

    /** Donde se llega al viajar: el primer cruce de la avenida principal. Ahí siempre hay calzada y nunca coches. */
    public BlockPos arrival() { int[] g = gates().get(0); return new BlockPos(g[0] + 4, g[2] + 1, g[1]); }

    /** Para pruebas: {x0, z0, x1, z1, y} de la manzana k del distrito, de dentro hacia fuera ("EDGE" = las más alejadas). */
    public int[] spot(String zone, int k) {
        List<Region> l = new ArrayList<>();
        for (Region[] a : blk) for (Region g : a) if (g != null && !l.contains(g) && (zone.equals("EDGE") || g.zone.name().equals(zone))) l.add(g);
        l.sort(java.util.Comparator.comparingDouble((Region g) -> zone.equals("EDGE") ? -g.d : g.d));
        Region g = l.get(Math.min(k, l.size() - 1));
        return new int[]{g.x0, g.z0, g.x1, g.z1, node[g.i0][g.j0]};
    }

    /** Cruces con alcantarilla debajo. */
    public boolean sewer(boolean vert, int i, int j) {
        return (vert ? v[i][j] : h[i][j]) == ROAD && dist(vert ? mx(i) : (mx(i) + mx(i + 1)) / 2.0, vert ? (mz(j) + mz(j + 1)) / 2.0 : mz(j)) < .72;
    }

    /** Lo que hay de metro en un chunk: {@link Metro}, {@link Bend} y {@link Stand}. */
    public List<Object> metroIn(int chunkX, int chunkZ) { return tube == null ? List.of() : tube.in(chunkX, chunkZ); }

    /** ¿Pasa el metro por debajo o justo al lado? */
    public boolean metroNear(int chunkX, int chunkZ) { return tube != null && tube.near(chunkX, chunkZ); }

    /** Curvas del metro. */
    public List<Bend> curves() { return tube == null ? List.of() : tube.bends; }

    /** Altura de la calzada de una avenida en medios bloques; la acera queda un medio bloque más arriba. */
    int axis2(boolean alongX, int line, int u) {
        int q = alongX ? iz(line) : ix(line), c = alongX ? ix(u) : iz(u);
        if (q < 0 || c == Short.MIN_VALUE) return 2 * (int) surf(alongX ? u : line, alongX ? line : u);
        if (c >= 0) return 2 * (alongX ? node[c][q] : node[q][c]);
        return alongX ? streetH2(false, ~c, q, u) : streetH2(true, q, ~c, u);
    }

    /** Suelo natural ya acercado a la altura de la ciudad. */
    double ground(int x, int z) { return t.at(x, z) + shift(x, z); }

    /** Cambia una parcela por otra más pequeña dentro de ella; el resto queda como patio. */
    void replace(Lot old, Lot now) {
        lots.set(lots.indexOf(old), now);
        for (Region[] a : blk) for (Region g : a) if (g != null) { int k = g.lots.indexOf(old); if (k >= 0) { g.lots.set(k, now); return; } }
    }

    public short ix(int x) { int o = x - bx; return o < 0 || o >= size ? Short.MIN_VALUE : colX[o]; }

    public short iz(int z) { int o = z - bz; return o < 0 || o >= size ? Short.MIN_VALUE : colZ[o]; }

    public int centerX(int i) { return mx(i); }

    public int centerZ(int j) { return mz(j); }

    public int streetsX() { return xs.length; }

    public int streetsZ() { return zs.length; }

    public int streetFromX(int i) { return xs[i] + xw[i]; }

    public int streetFromZ(int j) { return zs[j] + zw[j]; }

    public int nodeY(int i, int j) { return node[i][j]; }

    public int streetY(boolean vert, int i, int j, int at) { return streetH2(vert, i, j, at) >> 1; }

    public boolean sewerNode(int i, int j) {
        return j < v[i].length && sewer(true, i, j) || j > 0 && sewer(true, i, j - 1) || i < h.length && sewer(false, i, j) || i > 0 && sewer(false, i - 1, j);
    }
}
