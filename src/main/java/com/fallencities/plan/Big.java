package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.FallenCities;
import com.fallencities.Struct;
import com.fallencities.build.Theme;
import com.fallencities.build.Vox;
import com.fallencities.util.Rand;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Recinto que ocupa varias manzanas unidas de una metrópolis: estadio, centro comercial o torre. City le busca sitio y quita las
 * calles de dentro; aquí están sus medidas, su explanada y las piezas de que consta el edificio. Lo dibuja gen/BigGen.
 */
public final class Big {
    /** Construye una pieza con el frente al norte. */
    public interface Maker { Vox make(Rand r, double decay, Theme t); }

    /** Trozo del edificio: esquina y medidas en su plano (frente al norte), y capa del suelo del volumen respecto a la cota del recinto. */
    public record Piece(int x, int z, int w, int d, int dy, Maker make) {}

    /** Qué se busca: medidas del edificio, a qué distancia del centro (0..1) y en cuántas metrópolis. deep = medio lado de lo que baja más que los sótanos; el metro lo rodea. */
    record Kind(Struct type, int w, int d, double d0, double d1, double odds, int deep) {
        /** Se sabe con la semilla de la ciudad, sin planearla. */
        boolean wanted(long city) { return type.on() && new Rand(Rand.hash(city, 0xB16, type.ordinal())).chance(odds); }
    }

    /** De más difícil a más fácil de colocar. */
    static final List<Kind> KINDS = List.of(new Kind(Struct.MALL, 172, 156, .05, .95, .8, 0), new Kind(Struct.EIFFEL, 100, 100, .1, .7, .23, 41), new Kind(Struct.STADIUM, 104, 138, .2, .95, 1, 0),
            // las otras medidas del centro comercial, solo donde no cupo la grande
            new Kind(Struct.MALL, 156, 108, .05, .95, .8, 0), new Kind(Struct.MALL, 124, 108, .05, .95, .8, 0));

    /** Los dos de Prípiat, que coloca {@link Microrayon} y no se sortean. */
    static final Kind PLAZA = new Kind(Struct.PRIPYAT, 139, 139, 0, 1, 1, 0), PARK = new Kind(Struct.PRIPYAT, 139, 76, 0, 1, 1, 0);

    static Kind kind(Struct s) { for (Kind k : KINDS) if (k.type == s) return k; return null; }

    public final Struct type;
    /** El parque de atracciones de Prípiat; su plaza lleva el mismo tipo. */
    public final boolean park;
    /** Todo el recinto, de acera a acera. */
    public final int x0, z0, x1, z1;
    /** Edificio, centrado en el recinto. */
    public final int bx0, bz0, bx1, bz1;
    public final Direction front;
    /** Cota del suelo del edificio. */
    public final int level;
    public final long seed;
    public final double decay;
    public final Theme theme;
    public final List<Part> parts = new ArrayList<>();
    /** Altura de la calle en cada punto del borde (norte, sur, oeste, este); null = todo a la misma cota. */
    private final int[][] edge;

    Big(Kind k, int x0, int z0, int x1, int z1, Direction front, int level, int[][] edge, long seed, double decay, Theme theme, int roof) {
        type = k.type; park = k == PARK; this.x0 = x0; this.z0 = z0; this.x1 = x1; this.z1 = z1; this.front = front; this.level = level; this.seed = seed; this.decay = decay; this.theme = theme;
        boolean turn = front.getAxis() == Direction.Axis.X;
        int w = turn ? k.d : k.w, d = turn ? k.w : k.d;
        int step = 0, mx = x1 - x0 + 1 - w, mz = z1 - z0 + 1 - d, ax = mx / 2, az = mz / 2;
        for (int[] a : edge) for (int y : a) step = Math.max(step, Math.abs(y - level));
        this.edge = step == 0 ? null : edge;
        // el centro comercial se arrima al fondo: delante queda el aparcamiento
        if (k.type == Struct.MALL) {
            if (turn) { int q = Math.min(ax, step + 3); ax = front == Direction.WEST ? mx - q : q; } else { int q = Math.min(az, step + 3); az = front == Direction.NORTH ? mz - q : q; }
        }
        bx0 = x0 + ax; bz0 = z0 + az; bx1 = bx0 + w - 1; bz1 = bz0 + d - 1;
        List<Piece> l = switch (k.type) {
            case STADIUM -> com.fallencities.build.Stadium.pieces();
            case MALL -> com.fallencities.build.Mall.pieces(k.w, k.d);
            case EIFFEL -> com.fallencities.build.Eiffel.pieces(roof - 4 - level);
            case PRIPYAT -> park ? com.fallencities.build.PripyatPark.pieces() : com.fallencities.build.PripyatPlaza.pieces();
            default -> List.of();
        };
        for (Piece p : l) parts.add(new Part(p));
    }

    /** Uno suelto, en llano y con el frente al norte, para verlo sin generar mundo. */
    public static Big loose(Struct type, long seed, double decay, Theme theme) { return loose(kind(type), seed, decay, theme); }

    /** Lo mismo con la medida n de las que tiene ese tipo. */
    public static Big loose(Struct type, int n, long seed, double decay, Theme theme) { return loose(KINDS.stream().filter(k -> k.type == type).skip(n).findFirst().orElseThrow(), seed, decay, theme); }

    /** Lo mismo con la plaza o el parque de Prípiat. */
    public static Big pripyat(boolean park, long seed, double decay, Theme theme) { return loose(park ? PARK : PLAZA, seed, decay, theme); }

    private static Big loose(Kind k, long seed, double decay, Theme theme) {
        int m = 6, w = k.w + 2 * m, d = k.d + 2 * m;
        return new Big(k, -m, -m, w - m - 1, d - m - 1, Direction.NORTH, 80, new int[][]{fill(w), fill(w), fill(d), fill(d)}, seed, decay, theme, 320);
    }

    private static int[] fill(int n) { int[] a = new int[n]; java.util.Arrays.fill(a, 80); return a; }

    /** Pieza ya girada y en su sitio. Se construye la primera vez que un chunk la toca y se olvida si falta memoria. */
    public final class Part {
        public final int x0, z0, x1, z1, y;
        private final Piece p;
        private SoftReference<Vox> vox;

        private Part(Piece p) {
            this.p = p; y = level + p.dy;
            int[] a = world(p.x, p.z), b = world(p.x + p.w - 1, p.z + p.d - 1);
            x0 = Math.min(a[0], b[0]); z0 = Math.min(a[1], b[1]); x1 = Math.max(a[0], b[0]); z1 = Math.max(a[1], b[1]);
        }

        public synchronized Vox vox() {
            Vox v = vox == null ? null : vox.get();
            if (v != null) return v;
            long t0 = System.nanoTime();
            try {
                v = p.make.make(new Rand(Rand.hash(seed, p.x * 512L + p.z, p.dy)), decay * FCConfig.RUIN.get(), theme).facing(front);
            } catch (RuntimeException | LinkageError | StackOverflowError e) { // una pieza que falla deja un hueco, no un chunk a medias
                FallenCities.LOG.error("[FallenCities] no se pudo construir una pieza de {} en {} {}", type.key, x0, z0, e);
                v = new Vox(x1 - x0 + 1, 1, z1 - z0 + 1, 0);
            }
            vox = new SoftReference<>(v);
            Lot.NANOS.add(System.nanoTime() - t0); Lot.BUILT.increment();
            return v;
        }
    }

    /** Del plano del edificio (frente al norte) al mundo. */
    public int[] world(int x, int z) {
        return switch (front) { case EAST -> new int[]{bx1 - z, bz0 + x}; case SOUTH -> new int[]{bx1 - x, bz1 - z}; case WEST -> new int[]{bx0 + z, bz1 - x}; default -> new int[]{bx0 + x, bz0 + z}; };
    }

    /** ¿Cae en el edificio y no en la explanada? */
    public boolean body(int x, int z) { return near(x, z, 0); }

    boolean near(int x, int z, int m) { return x >= bx0 - m && x <= bx1 + m && z >= bz0 - m && z <= bz1 + m; }

    /** Bloques hasta la calle de delante. */
    public int out(int x, int z) { return switch (front) { case EAST -> x1 - x; case SOUTH -> z1 - z; case WEST -> x - x0; default -> z - z0; }; }

    /** Cota del suelo del recinto: la del edificio, y hacia cada calle la suya, a escalón por bloque. */
    public int y(int x, int z) {
        if (edge == null || body(x, z)) return level;
        int lo = level, hi = level;
        int[][] s = {{edge[0][x - x0], z - z0}, {edge[1][x - x0], z1 - z}, {edge[2][z - z0], x - x0}, {edge[3][z - z0], x1 - x}};
        for (int[] q : s) { lo = Math.max(lo, q[0] - q[1]); hi = Math.min(hi, q[0] + q[1]); }
        return hi < level ? hi : lo;
    }

    /** Delante de la entrada, en la acera. */
    public BlockPos arrival() {
        int x = front == Direction.WEST ? x0 : front == Direction.EAST ? x1 : (x0 + x1) / 2, z = front == Direction.NORTH ? z0 : front == Direction.SOUTH ? z1 : (z0 + z1) / 2;
        return new BlockPos(x, y(x, z) + 1, z);
    }

    /** Hacia dónde mira quien llega: al edificio. */
    public int yaw() { return (int) front.getOpposite().toYRot(); }

    /** El más cercano de ese tipo. Planea ciudades: fuera del hilo del servidor. */
    public static Big nearest(WorldPlan w, Struct type, int x, int z, int rings) {
        Kind k = kind(type);
        int gx = Math.floorDiv(x, w.spacing), gz = Math.floorDiv(z, w.spacing);
        Big best = null;
        double far = 1e18;
        for (int q = 0; q <= rings; q++) {
            if (best != null && far <= (q - 1.) * w.spacing) break;
            for (int j = -q; j <= q; j++) for (int i = -q; i <= q; i++) {
                if (Math.max(Math.abs(i), Math.abs(j)) != q) continue;
                Site s = w.siteAt(gx + i, gz + j);
                if (s == null || !s.mega() || !k.wanted(s.seed()) || Math.hypot(s.cx() - x, s.cz() - z) - s.R() > far) continue;
                Crater c = Crater.of(w, w.cityAt(s));
                Rift g = Rift.of(w, w.cityAt(s));
                for (Big b : w.cityAt(s).bigs) { double d = Math.hypot((b.x0 + b.x1) / 2. - x, (b.z0 + b.z1) / 2. - z); if (b.type == type && d < far && (c == null || c.at((b.x0 + b.x1) / 2., (b.z0 + b.z1) / 2.) > Crater.CUT) && (g == null || !g.hits(b.x0, b.z0, b.x1, b.z1, 0))) { far = d; best = b; } }
            }
        }
        return best;
    }
}
