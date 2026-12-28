package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.Struct;
import com.fallencities.util.Memo;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.BlockPos;

/**
 * Cavernas de cristal gigantes (opción {@code cuevas.cavernas_de_cristal}): como mucho una por celda, sin salirse de ella, muy abajo.
 * La forma es función pura de la semilla y del terreno: no consulta ninguna estructura, así que cualquiera puede preguntar por ella con
 * {@link #contains} o {@link #column}. Al generar, {@code gen/DeepGen} deja además roca alrededor de lo que ya haya enterrado.
 */
public final class Cavern {
    /** Lado de la celda, lo más que se aleja una caverna de su centro y la cota de sus lagos de lava. */
    public static final int CELL = 3584, REACH = 960, LAVA = -52;
    /** El techo nunca pasa de aquí ni se acerca a menos de {@link #COVER} bloques de la superficie. */
    public static final int TOP = 14;
    private static final int COVER = 34, MID = -34;
    private static final long SALT = 0xC4E57AL;
    /** Valor de {@link #span} donde no hay caverna. */
    public static final long NONE = Long.MIN_VALUE;

    /** Caseta y escalera de bajada: centro, suelo de la caseta y hondura hasta el suelo de la caverna. */
    public record Mouth(int x, int z, int g, int h, long seed) {
        /** Puerta de abajo de la escalera (ver build/Descent). */
        public int exitX() { return x - 8 + (h % 16 == 8 ? 10 : 4); }
        public int exitZ() { return z - 9 + (h % 16 == 8 ? 13 : 4); }
        public BlockPos arrival() { return new BlockPos(x, g + 1, z - 13); }
    }

    private final WorldPlan w;
    public final int x, z;
    public final long seed;
    /** Lo que llega desde el centro. */
    public final int r;
    /** Óvalos que se funden: {x, z, radio a, radio b, coseno, seno}. */
    private final double[][] blobs;
    private boolean mouthDone;
    private Mouth mouth;

    private Cavern(WorldPlan w, int gx, int gz) {
        this.w = w;
        Rand r = new Rand(Rand.hash(w.seed ^ SALT, gx, gz));
        seed = r.next();
        int px = 0, pz = 0, land = -1;
        for (int k = 0; k < 8 && land < 4; k++) { // mejor bajo tierra firme: bajo el mar no cabe la escalera
            int a = gx * CELL + r.i(REACH, CELL - REACH), b = gz * CELL + r.i(REACH, CELL - REACH), n = 0;
            for (int i = 0; i < 5; i++) if (w.t.near(a + (i == 1 ? 180 : i == 2 ? -180 : 0), b + (i == 3 ? 180 : i == 4 ? -180 : 0)) > w.t.sea + 2) n++;
            if (n > land) { land = n; px = a; pz = b; }
        }
        x = px;
        z = pz;
        int n = r.i(8, 13);
        blobs = new double[n + 1][];
        double main = r.d(330, 470), turn = r.d(0, Math.PI);
        blobs[0] = new double[]{x, z, main, main * r.d(.6, .95), Math.cos(turn), Math.sin(turn)};
        double far = main;
        for (int k = 1; k <= n; k++) {
            double a = (k + r.d(-.4, .4)) * Math.PI * 2 / n, d = main * r.d(.75, 1.15), s = r.d(110, 250), t = r.d(0, Math.PI);
            d = Math.min(d, REACH - 80 - s);
            blobs[k] = new double[]{x + Math.cos(a) * d, z + Math.sin(a) * d, s, s * r.d(.45, .9), Math.cos(t), Math.sin(t)};
            far = Math.max(far, d + s);
        }
        this.r = (int) Math.min(REACH - 1, far + 70);
    }

    /* ---------- cuáles hay ---------- */

    private record Cache(WorldPlan w, Memo<Cavern> cells) {}

    private static volatile Cache cache;

    private static Memo<Cavern> cells(WorldPlan w) {
        Cache c = cache;
        if (c == null || c.w != w) synchronized (Cavern.class) {
            c = cache;
            if (c == null || c.w != w) cache = c = new Cache(w, new Memo<>(k -> new Rand(Rand.hash(w.seed ^ SALT ^ 9, Memo.a(k), Memo.b(k))).chance(.85) ? new Cavern(w, Memo.a(k), Memo.b(k)) : null));
        }
        return c.cells;
    }

    /** La caverna cuyo recuadro toca (x, z) con margen m, o null. Null siempre con la opción apagada. */
    public static Cavern at(WorldPlan w, int x, int z, int m) {
        if (!FCConfig.caverns()) return null;
        Memo<Cavern> cells = cells(w);
        for (int j = Math.floorDiv(z - m, CELL); j <= Math.floorDiv(z + m, CELL); j++) for (int i = Math.floorDiv(x - m, CELL); i <= Math.floorDiv(x + m, CELL); i++) {
            Cavern c = cells.get(Memo.key(i, j));
            if (c != null && Math.abs(x - c.x) <= c.r + m && Math.abs(z - c.z) <= c.r + m) return c;
        }
        return null;
    }

    /** Las que tienen el centro en ese cuadrado. */
    public static java.util.List<Cavern> in(WorldPlan w, int x0, int z0, int size) {
        java.util.List<Cavern> l = new java.util.ArrayList<>();
        if (!FCConfig.caverns()) return l;
        Memo<Cavern> cells = cells(w);
        for (int j = Math.floorDiv(z0, CELL); j <= Math.floorDiv(z0 + size, CELL); j++) for (int i = Math.floorDiv(x0, CELL); i <= Math.floorDiv(x0 + size, CELL); i++) {
            Cavern c = cells.get(Memo.key(i, j));
            if (c != null && c.x >= x0 && c.x < x0 + size && c.z >= z0 && c.z < z0 + size) l.add(c);
        }
        return l;
    }

    /** La del centro más cercano, mirando hasta esos anillos de celdas. */
    public static Cavern nearest(WorldPlan w, int x, int z, int rings) {
        if (!FCConfig.caverns()) return null;
        Memo<Cavern> cells = cells(w);
        int gx = Math.floorDiv(x, CELL), gz = Math.floorDiv(z, CELL);
        Cavern best = null;
        double d = 1e18;
        for (int j = gz - rings; j <= gz + rings; j++) for (int i = gx - rings; i <= gx + rings; i++) {
            Cavern c = cells.get(Memo.key(i, j));
            if (c != null && Math.hypot(x - c.x, z - c.z) < d) { d = Math.hypot(x - c.x, z - c.z); best = c; }
        }
        return best;
    }

    /** La bajada de la caverna más cercana que tenga una, mirando hasta esos anillos de celdas; null si no hay. */
    public static Mouth nearestMouth(WorldPlan w, int x, int z, int rings) {
        int gx = Math.floorDiv(x, CELL), gz = Math.floorDiv(z, CELL);
        java.util.List<Cavern> l = in(w, (gx - rings) * CELL, (gz - rings) * CELL, (2 * rings + 1) * CELL);
        l.sort(java.util.Comparator.comparingDouble(c -> Math.hypot(x - c.x, z - c.z)));
        for (Cavern c : l) if (c.mouth() != null) return c.mouth();
        return null;
    }

    /* ---------- la forma ---------- */

    /** ¿Es (x, y, z) hueco de una caverna? Función pura; falso con la opción apagada. */
    public static boolean contains(WorldPlan w, int x, int y, int z) {
        if (y >= TOP || y < -60) return false;
        Cavern c = at(w, x, z, 0);
        if (c == null) return false;
        long s = c.natural(x, z);
        return s != NONE && y > floor(s) && y < ceil(s);
    }

    /** {suelo, techo} de la columna: hueco entre los dos, sin incluirlos. Null si no hay caverna. Función pura. */
    public static int[] column(WorldPlan w, int x, int z) {
        Cavern c = at(w, x, z, 0);
        if (c == null) return null;
        long s = c.natural(x, z);
        return s == NONE ? null : new int[]{floor(s), ceil(s)};
    }

    public static int floor(long s) { return (int) (s >> 32); }

    public static int ceil(long s) { return (int) s; }

    public static long pack(int floor, int ceil) { return (long) floor << 32 | ceil & 0xffffffffL; }

    /** Bloques que se está por dentro del borde; 0 o menos fuera. */
    private double inside(int px, int pz) {
        double wx = px + (Noise.fbm(seed ^ 1, px / 130., pz / 130.) - .5) * 110, wz = pz + (Noise.fbm(seed ^ 2, px / 130., pz / 130.) - .5) * 110;
        double best = -100; // lejos de todo, roca: el ruido del borde no debe abrir huecos sueltos
        for (double[] b : blobs) {
            double dx = wx - b[0], dz = wz - b[1];
            if (Math.abs(dx) > b[2] + 24 || Math.abs(dz) > b[2] + 24) continue;
            double u = dx * b[4] + dz * b[5], v = dz * b[4] - dx * b[5];
            best = Math.max(best, (1 - Math.sqrt(u * u / (b[2] * b[2]) + v * v / (b[3] * b[3]))) * b[3]);
        }
        return best + (Noise.fbm(seed ^ 3, px / 24., pz / 24.) - .5) * 14;
    }

    /** La columna sin contar la escalera de bajada. */
    public long natural(int px, int pz) {
        double in = inside(px, pz);
        if (in <= 0) return NONE;
        double k = Math.sqrt(Math.min(1, in / 60));
        double floor = Math.max(-59, Math.min(-40, -49.5 + (Noise.fbm(seed ^ 4, px / 75., pz / 75.) - .5) * 30));
        floor += Math.max(0, Noise.fbm(seed ^ 5, px / 36., pz / 36.) - .63) * 48 + (Noise.n2(seed ^ 6, px / 7., pz / 7.) - .5) * 3; // montículos y roca suelta
        double ceil = -9 + (Noise.fbm(seed ^ 7, px / 110., pz / 110.) - .5) * 44 + (Noise.n2(seed ^ 8, px / 11., pz / 11.) - .5) * 9;
        ceil = Math.min(Math.min(TOP, ceil), w.t.at(px, pz) - COVER);
        floor = MID + (floor - MID) * k;
        ceil = MID + (ceil - MID) * k;
        // columnas naturales: estrechas en medio y abiertas contra el suelo y el techo
        double mid = (floor + ceil) / 2, half = (ceil - floor) / 2;
        for (int j = Math.floorDiv(pz, 72) - 1; j <= Math.floorDiv(pz, 72) + 1; j++) for (int i = Math.floorDiv(px, 72) - 1; i <= Math.floorDiv(px, 72) + 1; i++) {
            long h = Rand.hash(seed ^ 10, i, j);
            if ((h & 15) > 6) continue;
            double cx = i * 72 + 12 + (h >>> 8 & 47), cz = j * 72 + 12 + (h >>> 16 & 47), rad = 4 + (h >>> 24 & 7);
            if (Math.abs(px - cx) > rad * 2.4 || Math.abs(pz - cz) > rad * 2.4) continue;
            double q = (Math.hypot(px - cx, pz - cz) * (.8 + Noise.n2(seed ^ 11, px / 4., pz / 4.) * .4) / rad - .7) / 1.6;
            if (q >= 1) continue;
            if (q <= 0) return NONE;
            double open = half * Math.sqrt(Math.sqrt(q));
            floor = Math.max(floor, mid - open);
            ceil = Math.min(ceil, mid + open);
        }
        int f = (int) Math.floor(floor), c = (int) Math.ceil(ceil);
        return c - f < 4 ? NONE : pack(f, c);
    }

    /** La columna que se excava: la natural, con un rellano seco al pie de la escalera. */
    public long span(int px, int pz) {
        long s = natural(px, pz);
        Mouth m = mouth();
        if (m == null || Math.abs(px - m.exitX()) > 30 || Math.abs(pz - m.exitZ()) > 30) return s;
        double d = Math.hypot(px - m.exitX(), pz - m.exitZ()), k = Math.max(0, Math.min(1, (d - 10) / 18));
        if (k >= 1) return s;
        int base = m.g - m.h, roof = base + 14;
        int f = s == NONE ? base : (int) Math.round(base + (floor(s) - base) * k), c = s == NONE ? (int) Math.round(roof - (roof - base) * k) : Math.max(ceil(s), (int) Math.round(roof + (ceil(s) - roof) * k));
        return c - f < 2 ? s : pack(f, c);
    }

    /* ---------- la entrada ---------- */

    /** Dónde se baja: se elige la primera vez, lejos de todo lo demás. Null si no hay sitio. */
    public synchronized Mouth mouth() {
        if (mouthDone) return mouth;
        Rand r = new Rand(seed ^ 0xB0CA);
        for (int k = 0; k < 300 && mouth == null; k++) {
            double[] b = blobs[k < 40 ? 0 : r.i(blobs.length)];
            int px = (int) (b[0] + r.d(-.6, .6) * b[3]), pz = (int) (b[1] + r.d(-.6, .6) * b[3]);
            long s = natural(px, pz);
            if (s == NONE || ceil(s) - floor(s) < 14) continue;
            int lo = 999, hi = -999, sum = 0;
            for (int i = 0; i < 9; i++) { int y = w.t.near(px + (i % 3 - 1) * 10, pz + (i / 3 - 1) * 12); lo = Math.min(lo, y); hi = Math.max(hi, y); sum += y; }
            if (lo < w.t.sea + 2 || hi - lo > (k < 200 ? 6 : 12)) continue;
            if (w.inCity(px, pz, 80) || w.tokyoNear(px, pz, 80) || w.railBlocks(px, pz, 40) || w.plants.near(px, pz, 80)) continue;
            boolean busy = false;
            for (Landmarks.Spot o : w.landmarks.sites(px, pz, 64)) if (o.type != Struct.CRYSTAL_CAVE && o.dist(px, pz) < 48) busy = true;
            if (busy || w.bunkers.near(px, pz) != null || !w.quarries.near(px, pz, 40).isEmpty() || !w.mineshafts.near(px, pz, -40).isEmpty() || w.mineshafts.mouth(px, pz)) continue;
            int g = Math.round(sum / 9f), h = Math.floorDiv(g + 50, 8) * 8; // el pie de la escalera queda entre -50 y -43, por encima de la lava
            mouth = new Mouth(px, pz, g, h, r.next());
        }
        mouthDone = true;
        return mouth;
    }
}
