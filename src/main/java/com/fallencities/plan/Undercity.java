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
    public static final int HALF = 170, STREET = 9, STAIR = 4;
    private static final int S = HALF * 2;
    /** Manzanas de cada eje, medidas desde el centro: con plaza o con una ciudad ancestral en medio. */
    private static final int[][] SMALL = {{-168, -138}, {-128, -85}, {-75, -32}, {-22, 22}, {32, 75}, {85, 128}, {138, 168}},
        WIDE = {{-160, -117}, {-107, -64}, {-54, -5}, {5, 54}, {64, 107}, {117, 160}};

    public final int cx, cz, base, high, core;
    /** Cotas: de la plaza, de la galería que lleva a la columna de la escalera, y del suelo al pie de la escalera. */
    public final int plaza, gallery, foot;
    /** Eje de la escalera que baja por dentro de una columna de roca, relativo al centro. */
    public final int sx, sz;
    public final Kind kind;
    public final boolean ancient;
    public final Direction front;
    public final long seed;
    public final List<Lot> lots = new ArrayList<>();
    public final List<Work> works = new ArrayList<>();
    /** Derrumbes de roca: x, z, radio, altura. */
    public final List<int[]> falls = new ArrayList<>();
    /** Columnas naturales: x, z, radio. */
    private final List<int[]> pillars = new ArrayList<>();
    private final short[] ground = new short[S * S], ceil = new short[S * S];
    private final boolean[] slab = new boolean[S * S], street = new boolean[S * S];
    private final int[][] blocks;

    /** Obra propia: edificios volcados, puentes, tramos de viaducto. (x0,z0) = esquina en el mundo, ya girada. */
    public static final class Work {
        public final String kind;
        public final int x0, z0, w, d, level, size;
        public final Direction front;
        public final long seed;
        private volatile java.lang.ref.SoftReference<com.fallencities.build.Vox> vox;

        /** w y d, en el mundo. */
        Work(String kind, int x0, int z0, int w, int d, int level, int size, Direction front, long seed) { this.kind = kind; this.x0 = x0; this.z0 = z0; this.w = w; this.d = d; this.level = level; this.size = size; this.front = front; this.seed = seed; }

        public com.fallencities.build.Vox vox() {
            var r = vox;
            var v = r == null ? null : r.get();
            if (v != null) return v;
            synchronized (this) {
                r = vox; v = r == null ? null : r.get();
                if (v != null) return v;
                boolean side = front.getAxis() == Direction.Axis.X;
                try { v = com.fallencities.build.UnderWorks.make(kind, side ? d : w, side ? w : d, size, seed).facing(front); }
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
        core = ancient ? 54 : 22;
        blocks = ancient ? WIDE : SMALL;
        base = min + 9;
        int lo = s.g;
        for (int i = -HALF; i <= HALF; i += 17) for (int j = -HALF; j <= HALF; j += 17) lo = Math.min(lo, top.applyAsInt(cx + i, cz + j));
        high = Math.min(r.i(80, 87), Math.min(lo, s.g) - 24 - base);
        plaza = base + 2;
        int lat = ancient ? 30 : 0, far = ancient ? 86 : 54;
        Direction side = front.getClockWise();
        sx = front.getStepX() * far + side.getStepX() * lat; sz = front.getStepZ() * far + side.getStepZ() * lat;
        foot = (int) Math.floor(level(sx - front.getStepX() * 27, sz - front.getStepZ() * 27));
        gallery = base + high + 6;
        layout(r);
        maps(r);
    }

    /* ---------- caverna ---------- */

    /** Radio de la caverna en esa dirección. */
    private double radius(double dx, double dz) {
        double d = Math.max(1, Math.hypot(dx, dz)), c = dx / d, s = dz / d;
        return 126 + 26 * Noise.n2(seed + 1, c * 1.7 + 9, s * 1.7 + 9) + 11 * Noise.n2(seed + 2, c * 6 + 40, s * 6 + 40);
    }

    /** 0 en el centro, 1 en la pared. */
    public double out(double dx, double dz) { return Math.hypot(dx, dz) / radius(dx, dz); }

    private static double smooth(double a, double b, double v) { v = Math.max(0, Math.min(1, (v - a) / (b - a))); return v * v * (3 - 2 * v); }

    /** Cota de las calles: ondas suaves, cuenco hacia la pared y llano en el centro. */
    private double level(double dx, double dz) {
        double t = out(dx, dz), y = base + 1.5 + 15 * Noise.n2(seed + 3, dx / 105 + 50, dz / 105 + 50) + 11 * smooth(.5, 1, t);
        return plaza + (y - plaza) * smooth(core + 2, core + 62, Math.max(Math.abs(dx), Math.abs(dz)));
    }

    private double vault(int dx, int dz) {
        double t = out(dx, dz);
        if (t >= 1) return -999;
        return base + high * Math.sqrt(1 - Math.pow(t, 2.7)) - 9 * Noise.fbm(seed + 4, dx * .035, dz * .035) - 4 * Noise.n2(seed + 5, dx * .13, dz * .13);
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
            if (Math.max(Math.abs(dx - sx), Math.abs(dz - sz)) <= 14) { g = foot; slab[i] = false; }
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

    private boolean inBlock(int a) { for (int[] b : blocks) if (a >= b[0] && a <= b[1]) return true; return false; }

    /** Último bloque de suelo de esa columna. */
    public int ground(int x, int z) { return in(x, z) ? ground[i(x, z)] : 0; }

    /** Primer bloque de techo; igual al suelo donde es roca maciza. */
    public int ceil(int x, int z) { return in(x, z) ? ceil[i(x, z)] : 0; }

    public boolean open(int x, int z) { return in(x, z) && ceil[i(x, z)] > ground[i(x, z)]; }

    public boolean slab(int x, int z) { return in(x, z) && slab[i(x, z)]; }

    public boolean street(int x, int z) { return in(x, z) && street[i(x, z)]; }

    /** Distancia al eje de la calle más cercana en cada sentido, para pintar aceras y rayas: {de las que van de norte a sur, de las otras}; 99 si no está en una. */
    public int across(int d) { for (int k = 1; k < blocks.length; k++) if (d > blocks[k - 1][1] && d < blocks[k][0]) return d - (blocks[k - 1][1] + blocks[k][0]) / 2; return 99; }

    /* ---------- ciudad ---------- */

    private void layout(Rand r) {
        pillars.add(new int[]{sx, sz, 11});
        for (int[] bz : blocks) for (int[] bx : blocks) {
            Rand q = new Rand(Rand.hash(seed + 11, bx[0], bz[0]));
            int mx = (bx[0] + bx[1]) / 2, mz = (bz[0] + bz[1]) / 2;
            if (Math.max(Math.abs(mx), Math.abs(mz)) < core) continue; // plaza
            if (sx >= bx[0] - 2 && sx <= bx[1] + 2 && sz >= bz[0] - 2 && sz <= bz[1] + 2) continue;
            block(q, bx[0], bz[0], bx[1], bz[1]);
        }
        for (int k = 0; k < 9; k++) {
            double a = r.d(0, Math.PI * 2), d = r.d(.55, .97);
            int x = (int) (Math.cos(a) * d * radius(Math.cos(a), Math.sin(a))), z = (int) (Math.sin(a) * d * radius(Math.cos(a), Math.sin(a)));
            if (Math.max(Math.abs(x), Math.abs(z)) < core + 26 || Math.hypot(x - sx, z - sz) < 48) continue;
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
            String t = r.pick("toppled", "toppled", "snapped");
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
        int mx = (x0 + x1) / 2, mz = (z0 + z1) / 2, w = x1 - x0 + 1, d = z1 - z0 + 1;
        boolean side = f.getAxis() == Direction.Axis.X;
        int[] m = Buildings.min(type);
        if ((side ? d : w) < m[0] || (side ? w : d) < m[1]) { type = "ruin"; }
        double t = out(mx, mz);
        if (t > .95) return;
        int px = side ? f == Direction.WEST ? x0 - 3 : x1 + 3 : mx, pz = side ? mz : f == Direction.NORTH ? z0 - 3 : z1 + 3, g = (int) Math.floor(level(px, pz));
        double room = vault(mx, mz) - g;
        if (room < 16) return;
        if (type.equals("skyscraper") && room < 60) type = "office_hurt";
        int n = Math.max(3, Math.min(r.i(4, 7) + (t < .75 ? r.i(0, 5) : 0), (int) (room - 9) / 5));
        lots.add(new Lot(cx + x0, cz + z0, cx + x1, cz + z1, f, type, type.equals("skyscraper") ? 18 : n, s, r.d(.45, .95), Theme.DRY, g));
    }
}
