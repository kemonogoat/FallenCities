package com.fallencities.plan;

import com.fallencities.build.Buildings;
import com.fallencities.build.Theme;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * Plano de una ciudad subterránea: la caverna como dos mapas de alturas (suelo y techo), la retícula de calles, sus parcelas y lo que se vino abajo.
 * Va en los ejes del mundo; solo la bajada sigue el frente del sitio. Se calcula una vez y se guarda en {@link Landmarks.Spot#cache}.
 */
public final class Undercity {
    public enum Kind { NORMAL, SCULK, LAVA }

    /** Medio lado del plano, ancho de las calles y medio lado del interior de la escalera. */
    public static final int HALF = 240, STREET = 9, STAIR = 4;
    private static final int S = HALF * 2;
    /** Cada cuánto se mira el terreno de encima, y cuántas muestras salen por lado. */
    private static final int STEP = 20, N = S / STEP + 1;
    /** Medio lado del centro: la plaza, o la ciudad ancestral con su anillo de sculk. */
    private static final int PLAZA = 22, ANCIENT = 80;
    /** Manzanas de cada eje, medidas desde el centro; las que caen dentro del centro no se construyen. */
    private static final int[][] BLOCKS = {{-234, -191}, {-181, -138}, {-128, -85}, {-75, -32}, {-22, 22}, {32, 75}, {85, 128}, {138, 181}, {191, 234}};

    public final int cx, cz, base, high, core;
    /** Cotas: de la plaza, de la galería que lleva a la columna de la escalera, y del suelo al pie de la escalera. */
    public final int plaza, gallery, foot;
    /** Nivel del agua o de la lava; muy por debajo del mundo si no hay. */
    public final int fluid;
    /** Eje de la escalera que baja por dentro de una columna de roca, relativo al centro. */
    public final int sx, sz;
    public final Kind kind;
    public final boolean ancient;
    public final Direction front;
    public final long seed;
    public final List<Lot> lots = new ArrayList<>();
    public final List<Work> works = new ArrayList<>();
    public final List<Prop> props = new ArrayList<>();
    /** Cascadas de lava: x, z, radio y altura a la que nacen. */
    public final List<int[]> pours = new ArrayList<>();
    /** Camino de la escalera a la plaza: ni lava, ni derrumbes, ni edificios caídos. */
    private final int[][] route;
    /** Derrumbes de roca: x, z, radio, altura. */
    public final List<int[]> falls = new ArrayList<>();
    /** Columnas naturales: x, z, radio. */
    private final List<int[]> pillars = new ArrayList<>();
    private final short[] ground = new short[S * S], ceil = new short[S * S];
    private final boolean[] slab = new boolean[S * S], street = new boolean[S * S];
    /** Piezas de la ancient city del juego, ya colocadas; null si aún no se han calculado y vacía si no se puede. */
    public List<net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece> ancientPieces;
    /** La boca de la superficie, ya construida. */
    public com.fallencities.build.Vox mouth, shrine;

    /** Obra propia: edificios volcados, puentes, tramos de viaducto. (x0,z0) = esquina en el mundo, ya girada. */
    public static final class Work {
        public final String kind;
        public final int x0, z0, w, d, level, size;
        public final Direction front;
        public final long seed;
        /** Los dos edificios que une un puente. */
        Lot a, b;
        private volatile java.lang.ref.SoftReference<com.fallencities.build.Vox> vox;

        /** w y d, en el mundo. */
        Work(String kind, int x0, int z0, int w, int d, int level, int size, Direction front, long seed) { this.kind = kind; this.x0 = x0; this.z0 = z0; this.w = w; this.d = d; this.level = level; this.size = size; this.front = front; this.seed = seed; }

        private boolean hits(int ax, int az, int bx, int bz) { return x0 <= bx && x0 + w > ax && z0 <= bz && z0 + d > az; }

        /** Desde el borde hacia dentro, cuánto hay hasta la fachada a esa altura; -1 si ahí ya no queda edificio. */
        private static int wall(Lot l, boolean along, int from, int step, int mid, int y) {
            com.fallencities.build.Vox v = l.vox();
            for (int k = 0; k < 9; k++) {
                int n = 0;
                for (int q = -2; q <= 2; q++) { int x = (along ? from + k * step : mid + q) - l.x0, z = (along ? mid + q : from + k * step) - l.z0; if (!v.empty(x, y - l.level + v.g, z)) n++; }
                if (n > 2) return k;
            }
            return -1;
        }

        private com.fallencities.build.Vox bridge() {
            boolean along = w > d;
            int from = along ? x0 : z0, to = from + (along ? w : d) - 1, mid = along ? z0 + 2 : x0 + 2, p = wall(a, along, from + 8, -1, mid, level), q = wall(b, along, to - 8, 1, mid, level);
            com.fallencities.build.Vox v = new com.fallencities.build.Vox(w, 7, d, 1);
            if (p < 0 || q < 0) return v;
            int i = 9 - p, len = to - from + 1 - i - (9 - q);
            com.fallencities.build.Vox o = com.fallencities.build.UnderWorks.bridge(len, seed);
            v.paste(along ? o : o.facing(Direction.EAST), along ? i : 0, 0, along ? 0 : i);
            return v;
        }

        public com.fallencities.build.Vox vox() {
            var r = vox;
            var v = r == null ? null : r.get();
            if (v != null) return v;
            synchronized (this) {
                r = vox; v = r == null ? null : r.get();
                if (v != null) return v;
                boolean side = front.getAxis() == Direction.Axis.X;
                try { v = a != null ? bridge() : com.fallencities.build.UnderWorks.make(kind, side ? d : w, side ? w : d, size, seed).facing(front); }
                catch (RuntimeException e) { com.fallencities.FallenCities.LOG.error("[FallenCities] no se pudo construir {} en {} {}", kind, x0, z0, e); v = new com.fallencities.build.Vox(1, 1, 1, 0); }
                vox = new java.lang.ref.SoftReference<>(v);
                return v;
            }
        }
    }

    public static Undercity of(Landmarks.Spot s, java.util.function.IntBinaryOperator top, int min) {
        synchronized (s) {
            if (!(s.cache instanceof Undercity)) s.cache = new Undercity(s, top, min);
            return (Undercity) s.cache;
        }
    }

    private Undercity(Landmarks.Spot s, java.util.function.IntBinaryOperator top, int min) {
        cx = s.x; cz = s.z; seed = s.seed; front = s.front;
        Rand r = new Rand(seed ^ 0xDEE9C17L);
        kind = Kind.values()[r.i(3)];
        ancient = r.chance(kind == Kind.SCULK ? .92 : .3);
        core = ancient ? ANCIENT : PLAZA;
        base = min + 9;
        for (int i = 0; i < N; i++) for (int j = 0; j < N; j++) land[j * N + i] = top.applyAsInt(cx - HALF + i * STEP, cz - HALF + j * STEP);
        fluid = kind == Kind.LAVA ? base + 8 : kind == Kind.NORMAL ? base + 7 : min - 99;
        plaza = kind == Kind.LAVA ? base + 11 : kind == Kind.NORMAL ? base + 9 : base + 3;
        int lat = ancient ? 53 : 0, far = ancient ? 106 : 54; // en medio de una manzana
        Direction side = front.getClockWise();
        int fx = front.getStepX(), fz = front.getStepZ(), lx = side.getStepX(), lz = side.getStepZ();
        sx = fx * far + lx * lat; sz = fz * far + lz * lat;
        route = new int[][]{{sx, sz}, {sx - fx * 27, sz - fz * 27}, {fx * (far - 27), fz * (far - 27)}, {0, 0}};
        foot = (int) Math.floor(level(route[1][0], route[1][1]));
        // la galería y sus escaleras van por debajo de lo más bajo que tengan encima; el resto de la bóveda baja solo donde baja el terreno
        int lo = s.g;
        for (int i = 0; i < N; i++) for (int j = 0; j < N; j++) if (way(i * STEP - HALF, j * STEP - HALF) < 30) lo = Math.min(lo, land[j * N + i]);
        int y = Math.min(base + r.i(88, 94), lo - 14);
        while (Math.floorMod(y - foot, 20) < 11 || Math.floorMod(y - foot, 20) > 16) y--; // así el hueco de la escalera no cae delante de la galería
        gallery = y; high = y - 6 - base;
        layout(r);
        maps(r);
        after(r);
    }

    /** Terreno de encima, cada {@link #STEP} bloques. */
    private final int[] land = new int[N * N];

    /** El punto más bajo del terreno alrededor de esa columna, suavizado. */
    private double lid(double dx, double dz) {
        double x = Math.max(0, Math.min(N - 1.001, (dx + HALF) / STEP)), z = Math.max(0, Math.min(N - 1.001, (dz + HALF) / STEP));
        int i = (int) x, j = (int) z; x -= i; z -= j;
        return (low(i, j) * (1 - x) + low(i + 1, j) * x) * (1 - z) + (low(i, j + 1) * (1 - x) + low(i + 1, j + 1) * x) * z;
    }

    private int low(int i, int j) {
        int m = 999;
        for (int b = Math.max(0, j - 1); b <= Math.min(N - 1, j + 1); b++) for (int a = Math.max(0, i - 1); a <= Math.min(N - 1, i + 1); a++) m = Math.min(m, land[b * N + a]);
        return m;
    }

    /** Distancia al camino de la escalera a la plaza. */
    private double way(double x, double z) {
        double m = 999;
        for (int k = 0; k < 3; k++) m = Math.min(m, leg(k, x, z));
        return m;
    }

    private double leg(int k, double x, double z) {
        double ax = route[k][0], az = route[k][1], bx = route[k + 1][0] - ax, bz = route[k + 1][1] - az, q = bx * bx + bz * bz, t = q == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * bx + (z - az) * bz) / q));
        return Math.hypot(x - ax - bx * t, z - az - bz * t);
    }

    /* ---------- caverna ---------- */

    /** Radio de la caverna en esa dirección. */
    private double radius(double dx, double dz) {
        double d = Math.max(1, Math.hypot(dx, dz)), c = dx / d, s = dz / d;
        return 186 + 36 * Noise.n2(seed + 1, c * 2.2 + 9, s * 2.2 + 9) + 15 * Noise.n2(seed + 2, c * 8 + 40, s * 8 + 40);
    }

    /** 0 en el centro, 1 en la pared. */
    public double out(double dx, double dz) { return Math.hypot(dx, dz) / radius(dx, dz); }

    private static double smooth(double a, double b, double v) { v = Math.max(0, Math.min(1, (v - a) / (b - a))); return v * v * (3 - 2 * v); }

    /** Cota de las calles: ondas suaves, cuenco hacia la pared y llano en el centro. */
    private double level(double dx, double dz) {
        double t = out(dx, dz), y = base + 1.5 + 15 * Noise.n2(seed + 3, dx / 105 + 50, dz / 105 + 50) + 11 * smooth(.5, 1, t);
        double m = Math.max(Math.abs(dx), Math.abs(dz));
        y = plaza + (y - plaza) * smooth(core + 2, core + 62, m);
        if (kind == Kind.SCULK) return y;
        if (m > core + 8) { // ríos: siguen una curva del ruido
            double n = Math.abs(Noise.n2(seed + 8, dx / 80 + 70, dz / 80 + 70) - .5);
            y += (Math.min(y, fluid - 2.5) - y) * (1 - smooth(kind == Kind.LAVA ? .075 : .03, kind == Kind.LAVA ? .12 : .07, n));
        }
        return Math.max(y, fluid + 2 - Math.max(0, way(dx, dz) - 10) * .3);
    }

    private double vault(int dx, int dz) {
        double t = out(dx, dz);
        if (t >= 1) return -999;
        return Math.min(lid(dx, dz) - 18, base + high * Math.sqrt(1 - Math.pow(t, 2.7))) - 9 * Noise.fbm(seed + 4, dx * .035, dz * .035) - 4 * Noise.n2(seed + 5, dx * .13, dz * .13);
    }

    private void maps(Rand r) {
        long s6 = seed + 6;
        Lot[] own = new Lot[S * S];
        for (Lot l : lots) for (int z = l.z0; z <= l.z1; z++) for (int x = l.x0; x <= l.x1; x++) if (in(x, z)) own[i(x, z)] = l;
        for (int dz = -HALF; dz < HALF; dz++) for (int dx = -HALF; dx < HALF; dx++) {
            int i = (dz + HALF) * S + dx + HALF;
            double y = level(dx, dz), c = vault(dx, dz);
            int g = (int) Math.floor(y);
            street[i] = Math.max(Math.abs(dx), Math.abs(dz)) > core && (!inBlock(dx) || !inBlock(dz));
            slab[i] = y - g >= .5;
            if (Math.max(Math.abs(dx - sx), Math.abs(dz - sz)) <= 14 || leg(0, dx, dz) < 6) { g = foot; slab[i] = false; }
            else if (own[i] != null) { g = own[i].level; slab[i] = false; }
            // columnas: ensanchan arriba y abajo
            for (int[] p : pillars) {
                double q = Math.hypot(dx - p[0], dz - p[1]);
                if (q > p[2] + 16) continue;
                q -= p[2] + 2.4 * (Noise.n2(seed + 7, dx * .16, dz * .16) - .5);
                if (q <= 0) { c = -999; break; }
                c -= 15 * Math.exp(-q / 3.2);
                if (!street[i] && own[i] == null && q > .5 && p[2] < 10) g += (int) (6 * Math.exp(-q / 2.));
            }
            if (c > g + 12) {
                int gx = Math.floorDiv(dx, 14), gz = Math.floorDiv(dz, 14);
                double h = 0;
                for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
                    int u = gx + a, v = gz + b;
                    if (Rand.at(s6, u, v) > .42) continue;
                    double px = (u + .2 + .6 * Rand.at(s6 + 1, u, v)) * 14, pz = (v + .2 + .6 * Rand.at(s6 + 2, u, v)) * 14, k = Rand.at(s6 + 3, u, v), rad = 2 + 4.5 * k, q = Math.hypot(dx - px, dz - pz) / rad;
                    if (q < 1) h = Math.max(h, (7 + 20 * k) * Math.pow(1 - q, 1.4));
                }
                c -= Math.min(h, (c - g) * .42);
            }
            ground[i] = (short) g;
            ceil[i] = (short) (c - g < 4 ? g : Math.round(c));
        }
    }

    private boolean in(int x, int z) { return x >= cx - HALF && x < cx + HALF && z >= cz - HALF && z < cz + HALF; }

    private int i(int x, int z) { return (z - cz + HALF) * S + x - cx + HALF; }

    private boolean inBlock(int a) { for (int[] b : BLOCKS) if (a >= b[0] && a <= b[1]) return true; return false; }

    /** Último bloque de suelo de esa columna. */
    public int ground(int x, int z) { return in(x, z) ? ground[i(x, z)] : 0; }

    /** Primer bloque de techo; igual al suelo donde es roca maciza. */
    public int ceil(int x, int z) { return in(x, z) ? ceil[i(x, z)] : 0; }

    public boolean open(int x, int z) { return in(x, z) && ceil[i(x, z)] > ground[i(x, z)]; }

    public boolean slab(int x, int z) { return in(x, z) && slab[i(x, z)]; }

    public boolean street(int x, int z) { return in(x, z) && street[i(x, z)]; }

    /** Distancia al eje de la calle más cercana en cada sentido, para pintar aceras y rayas: {de las que van de norte a sur, de las otras}; 99 si no está en una. */
    public int across(int d) { for (int k = 1; k < BLOCKS.length; k++) if (d > BLOCKS[k - 1][1] && d < BLOCKS[k][0]) return d - (BLOCKS[k - 1][1] + BLOCKS[k][0]) / 2; return 99; }

    /* ---------- ciudad ---------- */

    private void layout(Rand r) {
        pillars.add(new int[]{sx, sz, 11});
        for (int[] bz : BLOCKS) for (int[] bx : BLOCKS) {
            Rand q = new Rand(Rand.hash(seed + 11, bx[0], bz[0]));
            int mx = (bx[0] + bx[1]) / 2, mz = (bz[0] + bz[1]) / 2;
            if (Math.max(Math.abs(mx), Math.abs(mz)) < core) continue; // plaza
            if (sx >= bx[0] - 2 && sx <= bx[1] + 2 && sz >= bz[0] - 2 && sz <= bz[1] + 2) continue;
            block(q, bx[0], bz[0], bx[1], bz[1]);
        }
        fallen(r);
        for (int k = 0; k < 18; k++) {
            double a = r.d(0, Math.PI * 2), d = r.d(.45, .97);
            int x = (int) (Math.cos(a) * d * radius(Math.cos(a), Math.sin(a))), z = (int) (Math.sin(a) * d * radius(Math.cos(a), Math.sin(a)));
            if (Math.max(Math.abs(x), Math.abs(z)) < core + 26 || way(x, z) < 34) continue;
            falls.add(new int[]{x, z, r.i(11, 20), r.i(8, 17)});
        }
    }

    private static final String[] TOWERS = {"office", "flats", "hotel", "office_hurt", "office_cut", "office_cut", "office_hurt", "skeleton", "leaning", "leaning"},
        LARGE = {"hospital", "school", "mall", "parking", "church", "library", "cinema", "factory", "police", "skyscraper", "skyscraper"};

    private void block(Rand r, int x0, int z0, int x1, int z1) {
        int w = x1 - x0 + 1, d = z1 - z0 + 1, mx = x0 + w / 2, mz = z0 + d / 2;
        boolean flip = r.chance(.5);
        double k = r.d();
        if (w < 40 || d < 40) { lot(r, r.pick("ruin", "parking", "office_cut", "flats", "house"), x0, z0, x1, z1, out(x0, mz) < out(x1, mz) ? Direction.WEST : Direction.EAST); return; }
        if (k < .13) { lot(r, r.pick(LARGE), x0, z0, x1, z1, Direction.from2DDataValue(r.i(4))); return; }
        if (k < .52) { // uno volcado de lado a lado y dos torres al lado
            int c = r.chance(.5) ? 25 : 0;
            String t = r.pick("lie", "lie", "toppled", "snapped");
            if (flip) {
                lot(r, t, c == 0 ? x0 : x0, c == 0 ? z0 : z1 - 24, x1, c == 0 ? z0 + 24 : z1, r.pick(Direction.WEST, Direction.EAST));
                int a = c == 0 ? z0 + 25 : z0, b = c == 0 ? z1 : z1 - 25;
                lot(r, r.pick(TOWERS), x0, a, mx - 1, b, Direction.WEST); lot(r, r.pick(TOWERS), mx, a, x1, b, Direction.EAST);
            } else {
                lot(r, t, c == 0 ? x0 : x1 - 24, z0, c == 0 ? x0 + 24 : x1, z1, r.pick(Direction.NORTH, Direction.SOUTH));
                int a = c == 0 ? x0 + 25 : x0, b = c == 0 ? x1 : x1 - 25;
                lot(r, r.pick(TOWERS), a, z0, b, mz - 1, Direction.NORTH); lot(r, r.pick(TOWERS), a, mz, b, z1, Direction.SOUTH);
            }
            return;
        }
        int rock = r.chance(.3) ? r.i(4) : -1;
        for (int q = 0; q < 4; q++) {
            boolean e = (q & 1) != 0, s = (q & 2) != 0;
            int ax = e ? mx : x0, bx = e ? x1 : mx - 1, az = s ? mz : z0, bz = s ? z1 : mz - 1;
            if (q == rock) { pillars.add(new int[]{(ax + bx) / 2, (az + bz) / 2, r.i(5, 8)}); continue; }
            lot(r, r.pick(TOWERS), ax, az, bx, bz, flip ? e ? Direction.EAST : Direction.WEST : s ? Direction.SOUTH : Direction.NORTH);
        }
    }

    /** Coordenadas relativas al centro. No la pone si no cabe el edificio o si casi toda cae en la roca. */
    private void lot(Rand r, String type, int x0, int z0, int x1, int z1, Direction f) {
        long s = r.next();
        if (type.equals("lie") && !strip(r, x0, z0, x1, z1, f)) type = "toppled";
        int mx = (x0 + x1) / 2, mz = (z0 + z1) / 2, w = x1 - x0 + 1, d = z1 - z0 + 1;
        boolean side = f.getAxis() == Direction.Axis.X;
        int[] m = type.equals("lie") ? new int[]{25, 44} : Buildings.min(type);
        if ((side ? d : w) < m[0] || (side ? w : d) < m[1]) { type = "ruin"; }
        double t = out(mx, mz);
        if (t > .95) return;
        int px = side ? f == Direction.WEST ? x0 - 3 : x1 + 3 : mx, pz = side ? mz : f == Direction.NORTH ? z0 - 3 : z1 + 3, g = (int) Math.floor(level(px, pz));
        double room = vault(mx, mz) - g;
        if (room < 16) return;
        if (fluid > base) g = Math.max(g, fluid - 4);
        if (type.equals("skyscraper") && room < 60) type = "office_hurt";
        int n = Math.max(3, Math.min(r.i(4, 7) + (t < .75 ? r.i(0, 5) : 0), (int) (room - 9) / 5));
        if (type.equals("lie")) {
            int o = 23, ax = x0 - (f == Direction.WEST ? o : 0), bx = x1 + (f == Direction.EAST ? o : 0), az = z0 - (f == Direction.NORTH ? o : 0), bz = z1 + (f == Direction.SOUTH ? o : 0);
            works.add(new Work("lie", cx + ax, cz + az, bx - ax + 1, bz - az + 1, g, 0, f, s));
            type = PAD;
        } else if (w * d < 700 && t < .85 && r.chance(.24)) {
            works.add(new Work("pancake", cx + x0, cz + z0, w, d, g, r.i(6, 11), f, s));
            type = PAD;
        }
        lots.add(new Lot(cx + x0, cz + z0, cx + x1, cz + z1, f, type, type.equals("skyscraper") ? 18 : n, s, r.d(.45, .95), Theme.DRY, g));
    }

    /** Parcela que solo guarda el sitio llano: la dibuja una obra. */
    public static final String PAD = "pad";

    /** ¿Puede caer hacia ahí una torre de lado a lado de su manzana, sin tapar el camino, la escalera ni la plaza? */
    private boolean strip(Rand r, int x0, int z0, int x1, int z1, Direction f) {
        int o = 23, ax = x0 - (f == Direction.WEST ? o : 0), bx = x1 + (f == Direction.EAST ? o : 0), az = z0 - (f == Direction.NORTH ? o : 0), bz = z1 + (f == Direction.SOUTH ? o : 0);
        return clear(ax, az, bx, bz) && out(f.getAxis() == Direction.Axis.X ? f == Direction.WEST ? ax : bx : (ax + bx) / 2., f.getAxis() == Direction.Axis.Z ? f == Direction.NORTH ? az : bz : (az + bz) / 2.) < .95;
    }

    private boolean clear(int ax, int az, int bx, int bz) {
        if (ax <= core + 2 && bx >= -core - 2 && az <= core + 2 && bz >= -core - 2) return false;
        for (int x = ax; x <= bx; x += 3) for (int z = az; z <= bz; z += 3) if (way(x, z) < (leg(0, x, z) < 40 ? 16 : 6)) return false;
        for (Work k : works) if (k.hits(cx + ax, cz + az, cx + bx, cz + bz)) return false;
        return true;
    }

    private static final java.util.Set<String> STAND = java.util.Set.of("office", "flats", "hotel", "office_hurt", "skeleton", "office_cut", "leaning");

    /** Torres apoyadas en la de enfrente, viaducto y puentes. */
    private void fallen(Rand r) {
        java.util.Set<Lot> used = new java.util.HashSet<>();
        int leans = 0;
        for (int i = 0; i < lots.size() && leans < 14; i++) for (int j = 0; j < lots.size(); j++) {
            Lot a = lots.get(i), b = lots.get(j);
            if (a == b || !STAND.contains(a.type) || !STAND.contains(b.type) || used.contains(a) || used.contains(b)) continue;
            Direction f = b.x0 - a.x1 == 10 ? Direction.EAST : a.x0 - b.x1 == 10 ? Direction.WEST : b.z0 - a.z1 == 10 ? Direction.SOUTH : a.z0 - b.z1 == 10 ? Direction.NORTH : null;
            if (f == null || !r.chance(.6)) continue;
            boolean along = f.getAxis() == Direction.Axis.X;
            if (along ? a.z0 < b.z0 - 2 || a.z1 > b.z1 + 2 || a.z1 - a.z0 < 19 || a.x1 - a.x0 < 20 : a.x0 < b.x0 - 2 || a.x1 > b.x1 + 2 || a.x1 - a.x0 < 19 || a.z1 - a.z0 < 20) continue;
            int far = Math.min(30, along ? b.x1 - b.x0 + 1 : b.z1 - b.z0 + 1), n = r.i(5, 6), x0 = a.x0, z0 = a.z0, x1 = a.x1, z1 = a.z1;
            switch (f) { case EAST -> { x0 = a.x1 - 21; x1 = b.x0 + far - 1; } case WEST -> { x1 = a.x0 + 21; x0 = b.x1 - far + 1; } case SOUTH -> { z0 = a.z1 - 21; z1 = b.z0 + far - 1; } default -> { z1 = a.z0 + 21; z0 = b.z1 - far + 1; } }
            if (Math.abs(a.level - b.level) > 6 || !clear(x0 - cx, z0 - cz, x1 - cx, z1 - cz) || vault((x0 + x1) / 2 - cx, (z0 + z1) / 2 - cz) - a.level < 56) continue;
            Lot p = new Lot(a.x0, a.z0, a.x1, a.z1, a.front, PAD, 1, a.seed, 1, Theme.DRY, a.level), q = new Lot(b.x0, b.z0, b.x1, b.z1, b.front, "flats", n, b.seed, b.decay, Theme.DRY, b.level);
            lots.set(i, p); lots.set(j, q); used.add(p); used.add(q); leans++;
            works.add(new Work("lean", x0, z0, x1 - x0 + 1, z1 - z0 + 1, a.level, b.level + 4 * n - a.level, f, r.next()));
            break;
        }
        viaduct(r);
        int n = 0;
        for (Lot a : lots) for (Lot b : lots) {
            if (n >= 18 || !STAND.contains(a.type) || !STAND.contains(b.type) || used.contains(a) || used.contains(b)) continue;
            boolean along = b.x0 - a.x1 == 10, over = b.z0 - a.z1 == 10;
            if (!along && !over || !r.chance(.6)) continue;
            int lo = along ? Math.max(a.z0, b.z0) : Math.max(a.x0, b.x0), hi = along ? Math.min(a.z1, b.z1) : Math.min(a.x1, b.x1);
            if (hi - lo < 16) continue;
            int mid = (lo + hi) / 2 + r.i(-3, 3), y = Math.max(a.level, b.level) + r.i(2, Math.max(2, Math.min(4, Math.min(a.height, b.height) - 2))) * 4, x0 = along ? a.x1 - 8 : mid - 2, z0 = along ? mid - 2 : a.z1 - 8, x1 = along ? b.x0 + 8 : mid + 2, z1 = along ? mid + 2 : b.z0 + 8;
            boolean free = true;
            for (Work k : works) free &= !k.hits(x0, z0, x1, z1);
            if (!free) continue;
            Work k = new Work("bridge", x0, z0, x1 - x0 + 1, z1 - z0 + 1, y, 0, Direction.NORTH, r.next());
            k.a = a; k.b = b; works.add(k); used.add(a); used.add(b); n++;
        }
        if (!ancient) works.add(0, new Work("plaza", cx - core, cz - core, core * 2 + 1, core * 2 + 1, plaza, 0, front, r.next()));
    }

    /** Metro elevado por la calle del lado contrario a la escalera, a tramos de 12: unos en pie, otros caídos y dos o tres con vagones. */
    private void viaduct(Rand r) {
        int line = -133; // la calle que rodea el centro por fuera
        boolean along = front.getAxis() == Direction.Axis.Z; // la vía cruza el eje de la entrada
        if ((along ? front.getStepZ() : front.getStepX()) < 0) line = -line;
        int y = -999;
        for (int a = -180; a <= 180; a += 6) if (out(along ? a : line, along ? line : a) < .86) y = Math.max(y, (int) level(along ? a : line, along ? line : a) + 8);
        int cars = r.i(-7, 5);
        for (int k = -19; k < 19; k++) {
            int a = k * 12, x0 = cx + (along ? a : line - 3), z0 = cz + (along ? line - 3 : a), w = along ? 12 : 7, d = along ? 7 : 12;
            int mx = along ? a + 6 : line, mz = along ? line : a + 6;
            if (out(mx, mz) > 1.03) continue;
            boolean free = true;
            for (Work q : works) free &= !q.hits(x0, z0, x0 + w - 1, z0 + d - 1);
            boolean car = k >= cars && k < cars + 3;
            if (!free || !car && r.chance(.12)) continue;
            int high = Math.max(4, Math.min(40, y - (int) level(mx, mz)));
            works.add(new Work(car ? "train" : r.chance(.24) ? "drop" : "span", x0, z0, w, d, y, high, along ? r.chance(.5) ? Direction.EAST : Direction.WEST : r.chance(.5) ? Direction.NORTH : Direction.SOUTH, r.next()));
        }
    }

    /* ---------- con los mapas hechos ---------- */

    private boolean busy(int x, int z, int m) { for (Work k : works) if (!k.kind.equals("bridge") && k.hits(x - m, z - m, x + m, z + m)) return true; return false; }

    private void after(Rand r) {
        for (int k = 1; k < BLOCKS.length; k++) for (int q = 0; q < 2; q++) {
            int line = (BLOCKS[k - 1][1] + BLOCKS[k][0]) / 2;
            boolean ns = q == 0;
            for (int a = -231; a < 231; a += 7) {
                int c = Math.floorDiv(a, 7), e = (c & 1) == 0 ? 3 : -3, x = ns ? line : a, z = ns ? a : line;
                if (Math.floorMod(c, 2) == 0) prop(r, "lamp", x + (ns ? e : 0), z + (ns ? 0 : e), 1, 1, ns ? e > 0 ? Direction.WEST : Direction.EAST : e > 0 ? Direction.NORTH : Direction.SOUTH);
                if (!r.chance(.5)) continue;
                String t = r.pick("car", "car", "burnt", "burnt", "bus", "truck", "barricade", "collapse", "bench", "trash", "kiosk");
                int big = switch (t) { case "bus" -> 11; case "truck" -> 12; case "car", "burnt" -> 6; case "barricade" -> 2; case "collapse", "kiosk" -> 3; default -> 1; }, wide = switch (t) { case "bench", "trash" -> 1; case "barricade" -> 5; default -> 3; }, o = big == 1 ? 3 * (r.chance(.5) ? 1 : -1) : wide == 5 ? -2 : r.i(-2, 0);
                Direction d = ns ? r.pick(Direction.NORTH, Direction.SOUTH) : r.pick(Direction.EAST, Direction.WEST);
                prop(r, t, x + (ns ? o : 2), z + (ns ? 2 : o), ns ? wide : big, ns ? big : wide, d);
            }
        }
        if (kind == Kind.LAVA) for (int k = 0; k < 8000 && pours.size() < 18; k++) {
            int x = r.i(-190, 190), z = r.i(-190, 190), rad = r.i(1, 3);
            boolean ok = way(x, z) > 20 && !busy(cx + x, cz + z, 3);
            for (int a = -4; a <= 4 && ok; a++) for (int b = -4; b <= 4 && ok; b++) { int i = (z + b + HALF) * S + x + a + HALF; ok = ceil[i] > ground[i] + 12 && (Math.hypot(a, b) > rad + 1.5 || ground[i] < fluid - 1); }
            for (Lot l : lots) ok &= l.x0 > cx + x + 3 || l.x1 < cx + x - 3 || l.z0 > cz + z + 3 || l.z1 < cz + z - 3;
            for (int[] o : pours) ok &= Math.hypot(o[0] - x, o[1] - z) > 30;
            if (!ok) continue;
            int y = 999;
            for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) y = Math.min(y, ceil[(z + b + HALF) * S + x + a + HALF]);
            pours.add(new int[]{x, z, rad, y});
        }
    }

    /** Relativo al centro. Solo en calle llana, seca y despejada. */
    private void prop(Rand r, String type, int x, int z, int w, int d, Direction f) {
        long s = r.next();
        int y = 0;
        for (int b = 0; b < d; b++) for (int a = 0; a < w; a++) {
            int i = (z + b + HALF) * S + x + a + HALF;
            if (x + a < -HALF || x + a >= HALF || z + b < -HALF || z + b >= HALF || !street[i] || slab[i] || ceil[i] < ground[i] + 10 || ground[i] < fluid || a + b > 0 && ground[i] != y || w * d > 1 && way(x + a, z + b) < 2) return;
            y = ground[i];
        }
        if (busy(cx + x, cz + z, 1) || busy(cx + x + w - 1, cz + z + d - 1, 1)) return;
        for (int k = props.size() - 1; k >= 0; k--) { Prop p = props.get(k); if (p.x() <= cx + x + w && p.x() + p.w() >= cx + x && p.z() <= cz + z + d && p.z() + p.d() >= cz + z) return; }
        props.add(new Prop(type, cx + x, cz + z, w, d, f, y, s));
    }
}
