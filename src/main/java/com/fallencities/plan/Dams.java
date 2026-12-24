package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.build.Dam;
import com.fallencities.build.Theme;
import com.fallencities.build.Vox;
import com.fallencities.util.Memo;
import com.fallencities.util.Rand;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Represas en los ríos: un muro de ladera a ladera y la central en la orilla, al pie. El agua está a la misma cota a los dos lados,
 * porque un embalse más alto inundaría río arriba sin fin.
 * Coordenadas propias: u = a lo largo de la coronación, v = aguas abajo; (0,0) = centro del cauce.
 */
public final class Dams {
    /** Lo más lejos del centro que llega algo de la represa. */
    public static final int REACH = 118;
    private static final int STEP = 64, LONG = 74;
    private final WorldPlan w;
    /** Bloques entre celdas; una represa como mucho en cada una. */
    public final int cell;
    private final Memo<Site> found = new Memo<>(k -> find(Memo.a(k), Memo.b(k)));
    private final Memo<Site> spots = new Memo<>(k -> spot(Memo.a(k), Memo.b(k))), dams = new Memo<>(k -> { Site d = this.spots.get(k); return d != null && clear(d) ? d : null; });

    Dams(WorldPlan w) { this.w = w; cell = FCConfig.SPACING.get() * 5 / 4; }

    public enum Kind { WHOLE, CRACKED, BROKEN }

    /** up = hacia dónde queda el embalse. left y right = hasta dónde llega la coronación por cada lado. */
    public final class Site {
        public final int gx, gz, x, z, sea;
        public final Direction up;
        public final Dam.Shape s;
        public final long seed;
        public final Theme theme;
        /** Rectángulo en el mundo del volumen ya girado. */
        public final int x0, z0, x1, z1;
        private SoftReference<Vox> vox;
        private volatile Grid.Out out;

        private Site(int gx, int gz, int x, int z, Direction up, Dam.Shape s, long seed, Theme theme) {
            this.gx = gx; this.gz = gz; this.x = x; this.z = z; this.up = up; this.s = s; this.seed = seed; this.theme = theme; sea = w.t.sea;
            int[] a = world(-s.left(), -Dam.ZC), b = world(s.right(), s.depth() - 1 - Dam.ZC);
            x0 = Math.min(a[0], b[0]); z0 = Math.min(a[1], b[1]); x1 = Math.max(a[0], b[0]); z1 = Math.max(a[1], b[1]);
        }

        public int[] world(int u, int v) {
            return switch (up) { case EAST -> new int[]{x - v, z + u}; case SOUTH -> new int[]{x - u, z - v}; case WEST -> new int[]{x + v, z - u}; default -> new int[]{x + u, z + v}; };
        }

        public int u(int wx, int wz) { return switch (up) { case EAST -> wz - z; case SOUTH -> x - wx; case WEST -> z - wz; default -> wx - x; }; }

        public int v(int wx, int wz) { return switch (up) { case EAST -> x - wx; case SOUTH -> z - wz; case WEST -> wx - x; default -> wz - z; }; }

        /** Volumen ya girado. Lo piden varios chunks seguidos. */
        public synchronized Vox vox() {
            Vox v = vox == null ? null : vox.get();
            if (v == null) vox = new SoftReference<>(v = Dam.make(s, seed, theme).facing(up));
            return v;
        }

        /** ¿Queda (wx,wz) a menos de m de la obra o de su explanada? */
        public boolean near(int wx, int wz, int m) { return wx >= x0 - m && wx <= x1 + m && wz >= z0 - m && wz <= z1 + m; }

        /** En un extremo de la coronación, mirando hacia ella. */
        public BlockPos arrival() { int[] p = world(-s.la() + 3, s.curve(-s.la() + 3)); return new BlockPos(p[0], s.crown() + 1, p[1]); }

        public float yaw() { return up.getClockWise().toYRot(); }

        /** Salida del tendido: del pórtico de la subestación a lo alto de la torre de escaleras. */
        Grid.Out out() {
            Grid.Out o = out;
            if (o != null) return o;
            double[][][] st = new double[2][3][];
            for (int k = 0; k < 3; k++) {
                int[] g = Dam.gantry(s, k), t = Dam.mast(s, k);
                int[] a = world(g[0], g[2]), b = world(t[0], t[2]);
                st[0][k] = new double[]{a[0], g[1], a[1]}; st[1][k] = new double[]{b[0], t[1], b[1]};
            }
            return out = new Grid.Out((int) st[1][1][0], (int) st[1][1][2], up.getOpposite(), Rand.hash(seed, 0x6D, 1), st, () -> at(gx, gz) != null);
        }
    }

    /* ---------- búsqueda ---------- */

    /**
     * De cada cuatro celdas vecinas, solo la primera en la que quepa una represa, en un orden al azar. Así salen más o menos
     * las mismas con muchos ríos que con pocos, y casi nunca hay que buscar en las cuatro.
     */
    private Site spot(int gx, int gz) {
        int a = gx >> 1, b = gz >> 1, me = (gx & 1) + 2 * (gz & 1);
        Rand r = new Rand(Rand.hash(w.seed ^ 0xDA4, a, b));
        if (!com.fallencities.Struct.DAM.on() || !r.chance(FCConfig.DAM_CHANCE.get())) return null;
        int at = r.i(4), hop = r.chance(.5) ? 1 : 3;
        for (int k = 0; k < 4; k++, at = at + hop & 3) {
            Site d = found.get(Memo.key(2 * a + (at & 1), 2 * b + (at >> 1)));
            if (at == me) return d;
            if (d != null) return null;
        }
        return null;
    }

    /** El mejor estrechamiento de río de la celda; null si no hay. Solo mira el terreno y dónde están las ciudades, sin planearlas. */
    private Site find(int gx, int gz) {
        Rand r = new Rand(Rand.hash(w.seed ^ 0xDA3, gx, gz));
        Terrain t = w.t;
        int tall = r.i(13, 27), seen = 0; // tope de altura sobre el agua, para que no salgan todas iguales
        int sea = t.sea, e = REACH + 24, n = (cell - 2 * e) / STEP;
        double[] best = null;
        int tried = 0;
        // recorre la celda en un orden fijo pero salteado y se queda con lo mejor de los primeros ríos que encuentre
        int a = n * n, at = r.i(a), hop = 1;
        for (int p : new int[]{617, 401, 211, 97}) if (a % p != 0 && p < a) { hop = p; break; }
        for (int k = 0; k < a && tried < 4 && seen < 60; k++, at = (at + hop) % a) {
            int x = gx * cell + e + at % n * STEP, z = gz * cell + e + at / n * STEP;
            if (t.near(x, z) >= sea - 2 || !river(x, z)) continue;
            seen++;
            double[] b = null;
            for (int axis = 0; axis < 2; axis++) for (int v = -64; v <= 64; v += 16) {
                double[] q = section(axis == 0 ? x : x + v, axis == 0 ? z + v : z, axis == 0, tall);
                if (q != null && (b == null || q[0] > b[0])) b = q;
            }
            if (b == null) continue;
            if (w.inCity((int) b[1], (int) b[2], 200) || w.railBlocks((int) b[1], (int) b[2], 90) || w.plants.near((int) b[1], (int) b[2], REACH + Plants.APRON)) continue;
            tried++;
            if (best == null || b[0] > best[0]) best = b;
        }
        if (best == null) return null;
        int x = (int) best[1], z = (int) best[2], crown = (int) best[4], wide = (int) best[5], l = (int) best[6], rt = (int) best[7];
        Direction up = Direction.from2DDataValue((int) best[3]);
        long seed = r.next();
        int bed = (int) Math.min(t.at(x, z), Math.min(t.at(x + up.getStepX() * 16, z + up.getStepZ() * 16), t.at(x - up.getStepX() * 24, z - up.getStepZ() * 24)));
        // la escalera baja cuatro bloques por vuelta y tiene que acabar en el fondo
        int floor = Math.max(sea - 13, Math.min(sea - 9, bed)), bank = wide / 2;
        // la central ocupa la orilla y algo del cauce, y deja libre al menos la mitad; crece si la ladera da para ello
        int edge = Math.min((int) Math.round(-bank * .1), bank - 12), apron = Math.max(22, Math.min(36, l - 16 + edge));
        floor = crown - (crown - floor + 3) / 4 * 4;
        double u = r.d();
        Kind kind = u < .42 ? Kind.WHOLE : u < .7 || crown < sea + 12 || rt < edge + 24 ? Kind.CRACKED : Kind.BROKEN;
        // en gargantas estrechas y altas, bóveda; en cauces anchos o bajos, de gravedad
        boolean arch = l + rt < 104 && crown - sea >= 13 || r.chance(.12);
        return new Site(gx, gz, x, z, up, new Dam.Shape(Math.max(l, 11 - edge + apron) + 8, Math.max(rt, edge + 30), l, rt, crown, sea, floor, apron, edge, bank, arch, kind), seed, Terrain.theme(t.biome(x, sea, z)));
    }

    /** Ni mar ni lago: alrededor manda la tierra, y el agua sigue por dos lados opuestos. */
    private boolean river(int x, int z) {
        Terrain t = w.t;
        int wet = 0;
        // el cuadro de alrededor cae en la misma rejilla de búsqueda: casi siempre está ya medido
        for (int i = -2; i <= 2 && wet <= 6; i++) for (int j = -2; j <= 2; j++) if (Math.max(Math.abs(i), Math.abs(j)) == 2 && t.near(x + i * STEP, z + j * STEP) < t.sea - 1) wet++;
        return wet >= 1 && wet <= 6;
    }

    /** {nota, x, z, embalse, coronación, ancho del agua, izquierda, derecha} del corte por el eje dado, o null si ahí no cabe. */
    private double[] section(int x, int z, boolean alongX, int tall) {
        Terrain t = w.t;
        int ax = alongX ? 1 : 0, az = 1 - ax, sea = t.sea;
        if (t.at(x, z) >= sea - 1) return null;
        int a = 0, b = 0;
        while (a < 44 && t.at(x - ax * a, z - az * a) < sea) a += 4;
        while (b < 44 && t.at(x + ax * b, z + az * b) < sea) b += 4;
        if (a >= 44 || b >= 44 || a + b < 12 || a + b > 62) return null;
        int c = (b - a) / 2, half = (a + b) / 2;
        x += ax * c; z += az * c;
        // lo más alto a lo que llega cada orilla sin pasarse de largo
        double[] top = new double[2];
        for (int s = 0; s < 2; s++) for (int d = half; d <= LONG; d += 6) top[s] = Math.max(top[s], t.at(x + (2 * s - 1) * ax * d, z + (2 * s - 1) * az * d));
        int crown = (int) Math.min(sea + tall, Math.min(top[0], top[1]) - 1);
        if (crown < sea + 10) return null;
        int[] len = new int[2];
        for (int s = 0; s < 2; s++) { int d = half; while (d < LONG && t.at(x + (2 * s - 1) * ax * d, z + (2 * s - 1) * az * d) < crown + 1) d += 2; len[s] = d + 6; }
        // el río sigue por delante y por detrás
        for (int f = -1; f <= 1; f += 2) {
            int wet = 0;
            for (int v = 32; v <= 112; v += 16) {
                boolean any = false;
                for (int u = -64; u <= 64 && !any; u += 16) any = t.at(x + ax * u + az * v * f, z + az * u + ax * v * f) < sea - 1;
                if (any) wet++;
            }
            if (wet < 4) return null;
        }
        // la central va siempre en la orilla izquierda: aguas abajo queda hacia donde haya que excavar menos para ponerla
        double[] dig = new double[2];
        for (int s = 0; s < 2; s++) {
            int f = 2 * s - 1, side = alongX == (s == 1) ? -1 : 1, n = 0;
            for (int d = half / 10; d <= half / 10 + 32; d += 8) for (int v = 10; v <= 58; v += 12, n++) {
                double h = t.at(x + ax * d * side + az * v * f, z + az * d * side + ax * v * f);
                dig[s] += h > sea ? h - sea : Math.min(4, sea - h) * .3;
            }
            dig[s] /= n;
        }
        // f = 1 es hacia +z (o +x)
        boolean plus = dig[1] <= dig[0];
        double worst = Math.min(dig[0], dig[1]);
        if (worst > 15) return null; // quedaría metida en un hoyo
        Direction up = alongX ? plus ? Direction.NORTH : Direction.SOUTH : plus ? Direction.WEST : Direction.EAST;
        // left es el lado de u negativo
        boolean flip = up == Direction.SOUTH || up == Direction.WEST;
        double score = (crown - sea) * 2.4 - (len[0] + len[1]) * .16 - worst * 1.6 + Math.min(half, 18) * .5;
        return new double[]{score, x, z, up.get2DDataValue(), crown, a + b, flip ? len[1] : len[0], flip ? len[0] : len[1]};
    }

    /** ¿Ninguna carretera le pasa por encima? Puede planear las cercanas. */
    private boolean clear(Site d) {
        for (Road o : w.mainRoads(d.x, d.z, REACH)) {
            for (int i = 0; i < o.n; i += 4) if (d.near((int) o.x[i], (int) o.z[i], 10)) return false;
            for (Lot l : o.lots) if (d.near((l.x0 + l.x1) / 2, (l.z0 + l.z1) / 2, 34)) return false;
        }
        return true;
    }

    /* ---------- consulta ---------- */

    /** Represa de la celda, o null. Puede planear carreteras. */
    public Site at(int gx, int gz) { return dams.get(Memo.key(gx, gz)); }

    /** Sitio elegido en la celda, sin saber aún si le pasa una carretera por encima. */
    public Site spotAt(int gx, int gz) { return spots.get(Memo.key(gx, gz)); }

    /** Sitio cuya obra queda a menos de m del punto. Barato: no planea nada más. Para que otras construcciones lo eviten. */
    public Site near(int x, int z, int m) {
        int q = REACH + m;
        for (int j = Math.floorDiv(z - q, cell); j <= Math.floorDiv(z + q, cell); j++) for (int i = Math.floorDiv(x - q, cell); i <= Math.floorDiv(x + q, cell); i++) {
            Site d = spots.get(Memo.key(i, j));
            if (d != null && d.near(x, z, m)) return d;
        }
        return null;
    }

    /** Como near, para el hilo del servidor: contesta con lo ya situado y encarga lo demás. */
    boolean known(int x, int z, int m) {
        int q = REACH + m;
        for (int j = Math.floorDiv(z - q, cell); j <= Math.floorDiv(z + q, cell); j++) for (int i = Math.floorDiv(x - q, cell); i <= Math.floorDiv(x + q, cell); i++) {
            long k = Memo.key(i, j);
            if (!spots.ready(k)) { w.ask(spots, k); continue; }
            Site d = spots.peek(k);
            if (d != null && d.near(x, z, m)) return true;
        }
        return false;
    }

    /** La que hay que dibujar en el chunk de centro (x,z). */
    public Site here(int x, int z) { Site d = near(x, z, 24); return d == null ? null : at(d.gx, d.gz); }

    List<Grid.Out> outs(int x, int z, int m) {
        List<Grid.Out> l = new ArrayList<>();
        for (int j = Math.floorDiv(z - m, cell); j <= Math.floorDiv(z + m, cell); j++) for (int i = Math.floorDiv(x - m, cell); i <= Math.floorDiv(x + m, cell); i++) {
            Site d = spots.get(Memo.key(i, j));
            if (d != null && Math.abs(d.x - x) <= m && Math.abs(d.z - z) <= m) l.add(d.out());
        }
        return l;
    }

    /** La más cercana, por anillos. Puede tardar segundos: fuera del hilo del servidor. */
    public Site nearest(int x, int z, int rings) {
        int gx = Math.floorDiv(x, cell), gz = Math.floorDiv(z, cell), edge = Math.min(Math.min(x - gx * cell, cell - x + gx * cell), Math.min(z - gz * cell, cell - z + gz * cell));
        Site best = null;
        for (int q = 0; q <= rings; q++) {
            List<Long> ring = new ArrayList<>();
            for (int j = -q; j <= q; j++) for (int i = -q; i <= q; i++) if (Math.max(Math.abs(i), Math.abs(j)) == q) ring.add(Memo.key(gx + i, gz + j));
            for (Site d : ring.parallelStream().map(spots::get).filter(o -> o != null).sorted(java.util.Comparator.comparingDouble(o -> Math.hypot(x - o.x, z - o.z))).toList()) {
                if (best != null && Math.hypot(x - best.x, z - best.z) <= Math.hypot(x - d.x, z - d.z)) break;
                d = at(d.gx, d.gz);
                if (d != null) { best = d; break; }
            }
            if (best != null && Math.hypot(x - best.x, z - best.z) <= (double) q * cell + edge) break;
        }
        return best;
    }
}
