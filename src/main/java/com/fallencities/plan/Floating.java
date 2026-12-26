package com.fallencities.plan;

import com.fallencities.FallenCities;
import com.fallencities.build.Adrift;
import com.fallencities.build.Chains;
import com.fallencities.build.Theme;
import com.fallencities.build.Vox;
import com.fallencities.util.Memo;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.regex.Pattern;

/**
 * Lo que flota en la ciudad desconocida: qué edificios se arrancaron de su parcela, a qué altura están y con qué cadenas siguen sujetos. Función pura de la ciudad; lo dibuja gen/FloatGen.
 * Las bases de supervivientes, las azoteas con campamento y los recintos de plan/Big no se tocan nunca: aquí se les pregunta a ellos y no al revés.
 */
public final class Floating {
    /** Cuántos flotan, y entre qué alturas sobre la calle queda su suelo. */
    private static final int FEW = 25, MANY = 45, LOW = 15, HIGH = 110;
    /** Ya estaban en el suelo, o no se sostendrían enteros. */
    private static final Pattern BAD = Pattern.compile("ruin|derrumbe|caido|inclinad|volcad|roto|partid|hueca|muralla|crater|fallen|toppled|slumped|snapped|leaning|cemetery|containers|camp|checkpoint|plane|heli|garden|plaza|park|statue|mill|rail|green|metro|radio|telecom");

    /** Un trozo de ciudad en el aire. (x, z) = esquina del edificio, y = su suelo. */
    public static final class Isle {
        /** De dónde se arrancó; null en los trozos de calle y de puente, que nadie sabe de dónde salieron. */
        public final Lot lot;
        public final String type;
        public final int x, y, z, street;
        public final long seed;
        public final Adrift.Pose pose;
        final int[] room;
        final double tilt;
        final boolean alongX;
        final Theme theme;
        /** Lo que ocupa. */
        public int x0, y0, z0, x1, y1, z1;
        /** Contorno del que tiran las cadenas, en el mundo. */
        public List<int[]> rim;
        private volatile SoftReference<Adrift> art;

        Isle(Lot lot, String type, int x, int y, int z, int street, long seed, Adrift.Pose pose, int[] room, double tilt, boolean alongX, Theme theme) {
            this.lot = lot; this.type = type; this.x = x; this.y = y; this.z = z; this.street = street; this.seed = seed; this.pose = pose; this.room = room; this.tilt = tilt; this.alongX = alongX; this.theme = theme;
        }

        /** Se guarda mientras haya memoria, porque lo piden varios chunks seguidos. */
        public Adrift art() {
            SoftReference<Adrift> r = art;
            Adrift a = r == null ? null : r.get();
            if (a == null) synchronized (this) {
                r = art; a = r == null ? null : r.get();
                if (a == null) { a = Adrift.make(source(), room, seed, theme, lot != null ? Adrift.Ground.YARD : type.equals("bridge") ? Adrift.Ground.NONE : Adrift.Ground.ALL, pose, tilt, alongX); art = new SoftReference<>(a); }
            }
            keep(this);
            return a;
        }

        private Vox source() {
            if (lot != null) return lot.vox();
            Rand r = new Rand(seed);
            return type.equals("bridge") ? r.chance(.5) ? Adrift.bridge(r, 38) : Adrift.bridge(r, 38).facing(Direction.EAST) : com.fallencities.gen.FloatGen.street(r, theme);
        }

        boolean hits(int a0, int b0, int c0, int a1, int b1, int c1) { return a0 <= x1 && a1 >= x0 && b0 <= y1 && b1 >= y0 && c0 <= z1 && c1 >= z0; }

        public boolean near(int a0, int c0, int a1, int c1) { return a0 <= x1 && a1 >= x0 && c0 <= z1 && c1 >= z0; }
    }

    /** Una cadena por su recorrido (en build/Chains), con la caja que ocupa. */
    public record Chain(double[][] path, Chains.Size size, double rust, long seed, int x0, int z0, int x1, int z1) {
        static Chain of(double[][] p, Chains.Size s, double rust, long seed) {
            double[] a = p[0], b = p[p.length - 1];
            int m = (int) Math.ceil(s.wide() + s.len / 2) + 1;
            return new Chain(p, s, rust, seed, (int) Math.min(a[0], b[0]) - m, (int) Math.min(a[2], b[2]) - m, (int) Math.max(a[0], b[0]) + m, (int) Math.max(a[2], b[2]) + m);
        }
        public boolean near(int a0, int c0, int a1, int c1) { return a0 <= x1 && a1 >= x0 && c0 <= z1 && c1 >= z0; }
    }

    /** A qué se sujeta una cadena: bloque de hormigón en el suelo, contrapeso en una azotea, garra clavada en el terrón o abrazadera en la esquina de un edificio. y = lo que pisa, o su centro en los dos últimos. */
    public enum Grip { GROUND, ROOF, CLAW, CLAMP }

    public record Anchor(Grip kind, int x, int y, int z, long seed) {}

    /** Por dónde se sube a uno desde la calle. */
    public enum Way { SCAFFOLD, CHAIN, VINES, BUBBLES }

    /** (x, z) = columna por la que se trepa, de y0 a y1 (la altura del suelo de arriba); in = hacia el flotante. */
    public record Climb(Way kind, int x, int z, int y0, int y1, Direction in, long seed) {}

    /** Pasarela entre dos flotantes, de borde a borde. Las alturas son las de su suelo. */
    public record Walk(int x0, int y0, int z0, int x1, int y1, int z1, long seed) {}

    /** Cascote suspendido en el aire. */
    public record Bit(int x, int y, int z, double r, int kind, long seed) {}

    /** Anillo roto de pie sobre el cruce central, con un monolito dentro. (x, y, z) = centro; alongX = va a lo largo de la avenida este-oeste. */
    public record Ring(int x, int y, int z, boolean alongX, long seed) { public static final int R = 30; }

    /** Los últimos dibujados: uno grande pesa un par de megas. */
    private static final int MAX = 40;
    private static final LinkedHashSet<Isle> RECENT = new LinkedHashSet<>();

    private static void keep(Isle l) {
        Isle old = null;
        synchronized (RECENT) {
            RECENT.remove(l); RECENT.add(l);
            if (RECENT.size() > MAX) { var it = RECENT.iterator(); old = it.next(); it.remove(); }
        }
        if (old != null) old.art = null;
    }

    private static final Map<City, Floating> ALL = new WeakHashMap<>();

    public final List<Isle> isles = new ArrayList<>();
    public final List<Chain> chains = new ArrayList<>();
    public final List<Anchor> anchors = new ArrayList<>();
    public final List<Climb> climbs = new ArrayList<>();
    public final List<Walk> walks = new ArrayList<>();
    public final List<Bit> bits = new ArrayList<>();
    public Ring ring;
    private final Set<Lot> torn = new HashSet<>();
    public final long seed;

    /** Lo de esa ciudad, o null si no es la desconocida. La primera vez construye edificios: fuera del hilo del servidor. */
    public static Floating of(WorldPlan w, City c) {
        if (!Fate.of(w, c).unknown()) return null;
        synchronized (ALL) { Floating f = ALL.get(c); if (f != null) return f; }
        Hold.of(c); Hold.roofs(c); // antes del cerrojo: quien solo pregunta por las bases no espera a todo lo demás
        synchronized (c.lots) { // el mismo cerrojo que plan/Hold, a quien se pregunta aquí
            synchronized (ALL) { Floating f = ALL.get(c); if (f != null) return f; }
            Floating f = new Floating(w, c);
            synchronized (ALL) { ALL.put(c, f); }
            return f;
        }
    }

    /** ¿Se arrancó ese edificio? Su parcela es ahora un hoyo. */
    public static boolean torn(WorldPlan w, City c, Lot l) { Floating f = of(w, c); return f != null && f.torn.contains(l); }

    public boolean torn(Lot l) { return torn.contains(l); }

    private Floating(WorldPlan w, City c) {
        long t = System.nanoTime();
        seed = Fate.seed(w, c);
        new Maker(w, c, new Rand(seed)).run();
        FallenCities.LOG.info("[FallenCities] {}: {} edificios flotando con {} cadenas, {} subidas y {} pasarelas en {} ms", c.name, isles.size(), chains.size(), climbs.size(), walks.size(), (System.nanoTime() - t) / 1_000_000);
    }

    /** Hasta dónde se cava en el hoyo de esa parcela: poco si pasa el metro por debajo. */
    public static int dig(City c, Lot l) {
        for (int x = l.x0 >> 4; x <= l.x1 >> 4; x++) for (int z = l.z0 >> 4; z <= l.z1 >> 4; z++) if (c.metroNear(x, z)) return 5;
        return 12;
    }

    /** Cuánto baja el hoyo que dejó ese edificio en esa columna. most = lo que da {@link #dig}. */
    public static int hole(Isle i, int most, int x, int z) {
        Lot l = i.lot;
        double d = Math.min(Math.min(x - l.x0, l.x1 - x), Math.min(z - l.z0, l.z1 - z)), n = Noise.fbm(i.seed ^ 0x31, x / 7., z / 7.);
        return (int) Math.round(Math.max(0, Math.min(most - (1 - n) * 3, (d - 1.5) * .85 + (n - .5) * 5 * Math.min(1, d / 5))));
    }

    /** Lo que solo hace falta mientras se planea. */
    private final class Maker {
        final WorldPlan w;
        final City c;
        final Rand r;
        final Map<Long, List<Lot>> at = new HashMap<>();
        final Map<Lot, short[]> tops = new IdentityHashMap<>();
        final Set<Lot> kept = new HashSet<>();
        /** El anillo del centro va a lo largo de la avenida este-oeste. */
        final boolean hoopX = (seed & 1) == 0;

        Maker(WorldPlan w, City c, Rand r) {
            this.w = w; this.c = c; this.r = r;
            for (Lot l : c.lots) for (int x = l.x0 >> 4; x <= l.x1 >> 4; x++) for (int z = l.z0 >> 4; z <= l.z1 >> 4; z++) at.computeIfAbsent(Memo.key(x, z), k -> new ArrayList<>(2)).add(l);
            Hold h = Hold.of(c);
            if (h != null) kept.add(h.lot);
            for (Hold o : Hold.roofs(c)) kept.add(o.lot);
        }

        Lot lot(int x, int z) { for (Lot l : at.getOrDefault(Memo.key(x >> 4, z >> 4), List.of())) if (l.has(x, z)) return l; return null; }

        /** Lo más alto que hay en esa columna, sin contar lo que flota. 9999 = no pasar por encima. */
        int top(int x, int z) {
            Lot l = lot(x, z);
            if (l == null) {
                Viaduct v = c.viaduct;
                if (v != null && Math.abs((v.alongX ? z : x) - v.line) <= Viaduct.W + 1 && (v.alongX ? x : z) >= v.u0 && (v.alongX ? x : z) <= v.u1) return (v.deck2(v.alongX ? x : z) >> 1) + 3;
                return (int) Math.round(c.surf(x, z)) + 1;
            }
            if (l.big != null) return l.big.body(x, z) ? 9999 : l.level + 12;
            if (l.empty() || torn.contains(l)) return l.level + 1;
            short[] t = tops.computeIfAbsent(l, this::roofs);
            return l.level + t[(z - l.z0) * (l.x1 - l.x0 + 1) + x - l.x0];
        }

        private short[] roofs(Lot l) {
            Vox v = l.vox();
            int W = l.x1 - l.x0 + 1, D = l.z1 - l.z0 + 1;
            short[] t = new short[W * D];
            for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) { int y = v.sy - 1; while (y > v.g && v.empty(x, y, z)) y--; t[z * W + x] = (short) (y - v.g); }
            return t;
        }

        int max(int x0, int z0, int x1, int z1, int step) {
            int m = -999;
            for (int x = x0; x <= x1; x += step) for (int z = z0; z <= z1; z += step) m = Math.max(m, top(x, z));
            return m;
        }

        void run() {
            int want = Math.max(FEW, Math.min(MANY, FEW + (c.R - 300) / 20));
            // por suertes, con más papeletas cuanto más cerca del centro
            Rand q = r.fork(1);
            List<Lot> l = new ArrayList<>();
            Map<Lot, Double> luck = new IdentityHashMap<>();
            for (Lot o : c.lots) {
                double d = c.dist((o.x0 + o.x1) / 2., (o.z0 + o.z1) / 2.), k = Math.pow(new Rand(Rand.hash(seed, o.x0, o.z0)).d(), Math.exp(2.1 * d));
                if (o.empty() || kept.contains(o) || BAD.matcher(o.type).find()) continue;
                l.add(o); luck.put(o, k);
            }
            l.sort(Comparator.comparingDouble((Lot o) -> -luck.get(o)).thenComparingInt(o -> o.x0).thenComparingInt(o -> o.z0));
            int towers = Math.max(3, want / 11), church = 1, small = want * 3 / 10, streets = Math.max(3, want / 9), bridges = 2, mid = want - towers - church - small - streets - bridges;
            int flips = 4, tilts = 6;
            int ahead = 0, at = -1;
            for (Lot o : l) {
                if (towers + church + small + mid == 0) break;
                if (++at == ahead) { // construirlos es casi todo el tiempo: los siguientes, entre varios hilos
                    boolean wee = small > 0, big = towers + mid > 0;
                    l.subList(at, ahead = Math.min(l.size(), at + 32)).parallelStream().filter(o2 -> church(o2) || (area(o2) <= 512 ? wee : big)).forEach(Lot::vox);
                }
                boolean ch = church(o);
                int area = area(o);
                if (ch ? church == 0 : area <= 512 ? small == 0 : towers + mid == 0) continue;
                Vox v = o.vox();
                int tall = tall(v);
                if (tall < 5) continue;
                int kind = ch ? 0 : tall >= 58 ? 1 : tall <= 22 && area <= 1024 ? 2 : 3;
                if (kind == 1 && towers == 0 || kind == 2 && small == 0 || kind == 3 && mid == 0) continue;
                Rand s = new Rand(Rand.hash(seed, o.x0, o.z0) ^ 0x51);
                Adrift.Pose pose = kind == 1 || ch || tall > 44 ? Adrift.Pose.STRAIGHT : flips > 0 && s.chance(.16) ? Adrift.Pose.FLIPPED : tilts > 0 && s.chance(.26) ? Adrift.Pose.TILTED : Adrift.Pose.STRAIGHT;
                if (!raise(o, tall, pose, s)) continue;
                if (pose == Adrift.Pose.FLIPPED) flips--; else if (pose == Adrift.Pose.TILTED) tilts--;
                switch (kind) { case 0 -> church--; case 1 -> towers--; case 2 -> small--; default -> mid--; }
            }
            for (int k = 0; k < 400 && streets + bridges > 0; k++) {
                boolean b = bridges > 0 && k % 2 == 0;
                double a = q.d(0, Math.PI * 2), d = c.R * Math.sqrt(q.d()) * .7;
                if (loose(b ? "bridge" : "street", c.cx + (int) (Math.cos(a) * d), c.cz + (int) (Math.sin(a) * d), new Rand(q.next()))) { if (b) bridges--; else streets--; }
            }
            link();
            for (Isle i : isles) climb(i, new Rand(i.seed ^ 0xC11B));
            hoop(r.fork(3));
            for (Isle i : isles) tie(i, new Rand(i.seed ^ 0xC4A1));
            bits(r.fork(4));
        }

        private static boolean church(Lot o) { return o.type.contains("church") || o.type.contains("iglesia") || o.type.contains("catedral"); }

        private static int area(Lot o) { return (o.x1 - o.x0 + 1) * (o.z1 - o.z0 + 1); }

        private int tall(Vox v) {
            for (int y = v.sy - 1; y > v.g; y--) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) if (!v.empty(x, y, z)) return y - v.g;
            return 0;
        }

        /** Altura al azar: más a menudo baja que alta, y lo muy alto, abajo. */
        private int lift(Rand s, int least, int tall, int street) {
            int most = Math.min(tall > 90 ? 45 : tall > 44 ? 70 : HIGH, w.roof - 6 - tall - street);
            return most < least ? -1 : least + (int) ((most - least) * Math.pow(s.d(), 1.35));
        }

        private boolean raise(Lot o, int tall, Adrift.Pose pose, Rand s) {
            int W = o.x1 - o.x0 + 1, D = o.z1 - o.z0 + 1, deep = Math.min(36, (int) (Math.min(W, D) * .62) + 12);
            for (int n = 0; n < 5; n++) {
                int up = lift(s, Math.max(LOW, (pose == Adrift.Pose.FLIPPED ? tall : deep) + 7), tall, o.level);
                if (up < 0) return false;
                int y = o.level + up;
                // el terrón asoma por donde el vecino queda por debajo
                int[] room = new int[4];
                for (int k = 0; k < 4; k++) {
                    int m = o.front.get2DDataValue() == (k == 0 ? 2 : k == 1 ? 3 : k == 2 ? 0 : 1) ? 5 : 4;
                    boolean ok = pose != Adrift.Pose.FLIPPED && switch (k) {
                        case 0 -> max(o.x0, o.z0 - m, o.x1, o.z0 - 1, 3); case 1 -> max(o.x1 + 1, o.z0, o.x1 + m, o.z1, 3);
                        case 2 -> max(o.x0, o.z1 + 1, o.x1, o.z1 + m, 3); default -> max(o.x0 - m, o.z0, o.x0 - 1, o.z1, 3); } < y - 12;
                    room[k] = ok ? m : 0;
                }
                double tilt = pose == Adrift.Pose.TILTED ? s.d(.13, .32) * (s.chance(.5) ? 1 : -1) : 0;
                if (add(new Isle(o, o.type, o.x0, y, o.z0, o.level, s.next(), pose, room, tilt, s.chance(.5), o.theme))) return true;
            }
            return false;
        }

        private boolean loose(String type, int x, int z, Rand s) {
            int g = (int) Math.round(c.surf(x, z)), up = lift(s, 34, 14, g);
            if (up < 0) return false;
            double tilt = s.chance(.45) ? s.d(.1, .3) * (s.chance(.5) ? 1 : -1) : 0;
            return add(new Isle(null, type, x, g + up, z, g, s.next(), tilt == 0 ? Adrift.Pose.STRAIGHT : Adrift.Pose.TILTED, new int[]{2, 2, 2, 2}, tilt, s.chance(.5), c.theme));
        }

        /* ---------- cadenas ---------- */

        /** Puntos por los que ya pasa algo, por cubos de 8: {x, y, z, grueso}. */
        final Map<Long, List<double[]>> used = new HashMap<>();
        int hugs = 9;

        private long cube(int x, int y, int z) { return ((long) (x >> 3) & 0x1fffff) << 42 | ((long) (y >> 3) & 0x1fffff) << 21 | (long) (z >> 3) & 0x1fffff; }

        void take(double x, double y, double z, double r) { used.computeIfAbsent(cube((int) x, (int) y, (int) z), k -> new ArrayList<>()).add(new double[]{x, y, z, r}); }

        /** ¿Está libre de lo ya puesto? */
        boolean open(double x, double y, double z, double r) {
            for (int a = -8; a <= 8; a += 8) for (int b = -8; b <= 8; b += 8) for (int d = -8; d <= 8; d += 8)
                for (double[] p : used.getOrDefault(cube((int) x + a, (int) y + b, (int) z + d), List.of())) if (Math.hypot(Math.hypot(p[0] - x, p[1] - y), p[2] - z) < p[3] + r) return false;
            return true;
        }

        /** Alrededor del cruce central, el sitio del anillo. */
        boolean ring(double x, double z, double m) { return Math.abs(x - c.cx) < (hoopX ? 40 : 9) + m && Math.abs(z - c.cz) < (hoopX ? 9 : 40) + m; }

        /** Nada parado ahí, ni boca de metro, ni base de supervivientes a tiro. m = medio ancho. */
        boolean bare(int x, int z, int m) {
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
                for (Prop p : c.propsAt((x >> 4) + a, (z >> 4) + b)) if (p.x() <= x + m && p.x() + p.w() > x - m && p.z() <= z + m && p.z() + p.d() > z - m) return false;
                Lot l = lot(x + a * 9, z + b * 9);
                if (l != null && l.type.equals("metro")) return false;
                l = lot(x + a * 14, z + b * 14);
                if (l != null && kept.contains(l)) return false;
            }
            Viaduct v = c.viaduct;
            return v == null || Math.abs((v.alongX ? z : x) - v.line) > Viaduct.W + m + 1 || (v.alongX ? x : z) < v.u0 || (v.alongX ? x : z) > v.u1;
        }

        /** Suelo de la calle, un patio o un hoyo donde quepa algo de medio ancho m, o -999. */
        int street(int x, int z, int m) {
            int g = -999;
            for (int a = -m; a <= m; a += m) for (int b = -m; b <= m; b += m) {
                Lot l = lot(x + a, z + b);
                int h;
                if (l != null) {
                    Isle i = null;
                    for (Isle o : isles) if (o.lot == l) i = o;
                    if (i == null && !l.type.equals("green")) return -999;
                    h = i == null ? l.level : l.level - hole(i, dig(c, l), x + a, z + b);
                } else {
                    int[] q = c.look(x + a, z + b);
                    if (q[0] != Cols.LANE && q[0] != Cols.WALK && q[0] != Cols.PLAZA && q[0] != Cols.GREEN && q[0] != Cols.LAWN) return -999;
                    h = q[1] >> 1;
                }
                if (g != -999 && Math.abs(h - g) > 3) return -999;
                g = Math.max(g, h);
            }
            return bare(x, z, m + 1) ? g : -999;
        }

        /** Azotea llana de 5x5 en un edificio que sigue en su sitio, o -999. */
        int roof(int x, int z) {
            Lot l = lot(x, z);
            if (l == null || l.empty() || kept.contains(l) || torn.contains(l) || BAD.matcher(l.type).find()) return -999;
            int g = top(x, z);
            if (g - l.level < 7) return -999;
            for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) if (!l.has(x + a, z + b) || top(x + a, z + b) != g) return -999;
            Vox v = l.vox();
            return v.solid(x - l.x0, g - l.level + v.g, z - l.z0) ? g : -999;
        }

        /** ¿Pasa la cadena sin tocar edificios, otras cadenas ni a nadie más que flote? Junto a su final, por donde se apoya, no se mira el suelo. */
        private boolean clear(double[][] p, double r, Isle own) {
            double[] e = p[p.length - 1];
            for (int k = 0; k < p.length; k += 2) {
                double x = p[k][0], y = p[k][1], z = p[k][2], left = Math.max(Math.hypot(e[0] - x, e[2] - z), Math.abs(e[1] - y));
                if (ring(x, z, r)) return false;
                if (left > 5) for (int q = 0; q < 5; q++) if (top((int) Math.round(x + (q == 1 ? r : q == 2 ? -r : 0)), (int) Math.round(z + (q == 3 ? r : q == 4 ? -r : 0))) > y - r - 1) return false;
                for (Isle o : isles) if (o != own && o.hits((int) (x - r - 1), (int) (y - r - 1), (int) (z - r - 1), (int) (x + r + 2), (int) (y + r + 2), (int) (z + r + 2))) return false;
                if (!open(x, y, z, r + 1)) return false;
            }
            return true;
        }

        private void chain(double[][] p, Chains.Size s, double rust, long seed) {
            for (int k = 0; k < p.length; k += 2) take(p[k][0], p[k][1], p[k][2], s.wide());
            chains.add(Chain.of(p, s, rust, seed));
        }

        private void tie(Isle i, Rand s) {
            int area = (i.x1 - i.x0) * (i.z1 - i.z0), want = Math.max(2, Math.min(6, 2 + area / 520 + s.i(2)));
            Chains.Size z = area < 420 ? Chains.Size.SMALL : area < 1250 ? Chains.Size.MEDIUM : Chains.Size.LARGE;
            double a0 = s.d(0, Math.PI * 2), rust = s.chance(.3) ? s.d(.6, .85) : s.d(.15, .5);
            int done = 0;
            for (int k = 0; k < want; k++) {
                double a = a0 + Math.PI * 2 * k / want;
                if (k % 5 < 3 && pull(i, z, a, rust, s, 30, .15, 1.3, true) || pull(i, z, a, rust, s, 30, .2, 1, false)) done++; // primero, a otro edificio
            }
            for (int k = 0; k < 24 && done < 2; k++) if (pull(i, z, a0 + k, rust, s, 6, 0, .4, false) || drop(i, z, rust, s)) done++;
            if (s.chance(.3) || done == 0) broken(i, z, a0 + Math.PI / want, rust, s);
        }

        private int[] hook(Isle i, double a) {
            int[] b = null;
            double most = -1e9;
            for (int[] q : i.rim) { double d = (q[0] - (i.x0 + i.x1) / 2.) * Math.cos(a) + (q[2] - (i.z0 + i.z1) / 2.) * Math.sin(a); if (d > most) { most = d; b = q; } }
            return b;
        }

        /** Una cadena desde el borde hacia fuera: a la calle, a un patio o a la azotea de otro edificio. near y far = cuánto se aparta, en partes de lo que baja. */
        private boolean pull(Isle i, Chains.Size z, double a, double rust, Rand s, int tries, double near, double far, boolean roofs) {
            int[] h = hook(i, a);
            for (int k = 0; k < tries; k++) {
                double b = a + s.d(-.7, .7), out = Math.min(80, (h[1] - i.street) * s.d(near, far) + (near == 0 ? 2 : 6));
                int x = h[0] + (int) Math.round(Math.cos(b) * out), y = h[2] + (int) Math.round(Math.sin(b) * out);
                Lot l = lot(x, y);
                boolean stands = l != null && !l.empty() && !torn.contains(l);
                if (roofs && !stands) continue;
                if (stands && hugs > 0 && hug(i, z, h, l, rust, s)) { hugs--; return true; }
                int g = stands ? roof(x, y) : street(x, y, 3);
                for (int q = 0; q < 14 && stands && g == -999; q++) { x = s.i(l.x0 + 2, l.x1 - 1); y = s.i(l.z0 + 2, l.z1 - 1); g = roof(x, y); }
                out = Math.hypot(x - h[0], y - h[2]);
                if (g == -999 || out > 85 || Math.cos(a) * (x - h[0]) + Math.sin(a) * (y - h[2]) < 0 || h[1] - g < 12) continue;
                double[][] p = Chains.hang(h[0], h[1], h[2], x, g + 3, y, s.chance(.5) ? s.d(0, 1) : Math.min((h[1] - g) / 6., out * s.d(.05, .22)));
                if (!clear(p, z.wide(), i)) continue;
                chain(p, z, rust, s.next());
                anchors.add(new Anchor(stands ? Grip.ROOF : Grip.GROUND, x, g, y, s.next()));
                anchors.add(new Anchor(Grip.CLAW, h[0], h[1], h[2], s.next()));
                return true;
            }
            return false;
        }

        /** Una cadena a plomo desde la panza del terrón hasta su propio hoyo. */
        private boolean drop(Isle i, Chains.Size z, double rust, Rand s) {
            if (i.lot == null || i.pose == Adrift.Pose.FLIPPED) return false;
            int x = s.i(i.lot.x0 + 5, i.lot.x1 - 5), y = s.i(i.lot.z0 + 5, i.lot.z1 - 5), g = street(x, y, 3);
            if (g == -999) return false;
            Adrift a = i.art();
            int vx = x - i.x - a.ox, vz = y - i.z - a.oz, t = 0;
            while (t < a.v.sy && !a.v.solid(vx, t, vz)) t++;
            int top = i.y + a.oy + t + 2;
            if (t == a.v.sy || top - g < 12) return false;
            double[][] p = Chains.hang(x, top, y, x, g + 3, y, 0);
            for (double[] q : p) if (!open(q[0], q[1], q[2], z.wide() + 1)) return false;
            chain(p, z, rust, s.next());
            anchors.add(new Anchor(Grip.GROUND, x, g, y, s.next()));
            return true;
        }

        /** Una cadena partida que cuelga, con el bloque al que iba en la calle si cabe. */
        private void broken(Isle i, Chains.Size z, double a, double rust, Rand s) {
            for (int k = 0; k < 8; k++) {
                int[] h = hook(i, a + k * .8);
                double len = Math.min(h[1] - i.street - 9, s.d(14, 46));
                if (len < 10) return;
                double[][] p = Chains.hang(h[0], h[1], h[2], h[0] + s.d(-2, 2), h[1] - len, h[2] + s.d(-2, 2), 0);
                if (!clear(p, z.wide(), i) || top(h[0], h[2]) > h[1] - len - 6) continue;
                chain(p, z, Math.min(1, rust + .3), s.next());
                anchors.add(new Anchor(Grip.CLAW, h[0], h[1], h[2], s.next()));
                return;
            }
        }

        /** Abraza un edificio que sobresale de sus vecinos: una vuelta de cadena bajo la azotea, con abrazaderas en las esquinas. */
        private boolean hug(Isle i, Chains.Size z, int[] h, Lot l, double rust, Rand s) {
            if (kept.contains(l) || BAD.matcher(l.type).find() || l.big != null) return false;
            top(l.x0, l.z0);
            short[] t = tops.get(l);
            int W = l.x1 - l.x0 + 1, m = 0, most = 0;
            int[] n = new int[400];
            for (short q : t) if (q > 13 && q < 400 && ++n[q] > most) { most = n[q]; m = q; }
            if (most < t.length / 4) return false;
            int y = l.level + m - 6, x0 = 999, x1 = -1, z0 = 999, z1 = -1, r = (int) Math.ceil(z.wide()) + 1;
            for (int k = 0; k < t.length; k++) if (t[k] >= m - 1) { x0 = Math.min(x0, k % W); x1 = Math.max(x1, k % W); z0 = Math.min(z0, k / W); z1 = Math.max(z1, k / W); }
            x0 += l.x0 - r; x1 += l.x0 + r; z0 += l.z0 - r; z1 += l.z0 + r;
            if (h[1] - y < 10) return false;
            for (int q = 0; q < 4; q++) { // la vuelta entera, libre
                int ax = q == 1 ? x1 : x0, az = q == 2 ? z1 : z0, bx = q == 3 ? x0 : x1, bz = q == 0 ? z0 : z1;
                for (int u = 0, len = Math.max(bx - ax, bz - az); u <= len; u += 2) for (int d = -r + 1; d < r; d += r - 1) {
                    int X = bx > ax ? ax + u : ax + d, Z = bx > ax ? az + d : az + u;
                    if (top(X, Z) > y - r - 2 || ring(X, Z, 3) || !open(X, y, Z, z.wide() + 1)) return false;
                    for (Isle o : isles) if (o.hits(X - 3, y - 4, Z - 3, X + 3, y + 4, Z + 3)) return false;
                }
            }
            int ex = Math.abs(h[0] - x0) < Math.abs(h[0] - x1) ? x0 : x1, ez = Math.abs(h[2] - z0) < Math.abs(h[2] - z1) ? z0 : z1;
            if (Math.hypot(ex - h[0], ez - h[2]) > 90) return false;
            double[][] p = Chains.hang(h[0], h[1], h[2], ex, y + 1, ez, s.d(0, 3));
            if (!clear(p, z.wide(), i)) return false;
            chain(p, z, rust, s.next());
            chain(Chains.hang(x0, y, z0, x1, y, z0, 0), z, rust, s.next()); chain(Chains.hang(x1, y, z0, x1, y, z1, 0), z, rust, s.next());
            chain(Chains.hang(x1, y, z1, x0, y, z1, 0), z, rust, s.next()); chain(Chains.hang(x0, y, z1, x0, y, z0, 0), z, rust, s.next());
            for (int k = 0; k < 4; k++) anchors.add(new Anchor(Grip.CLAMP, k % 2 == 0 ? x0 : x1, y, k < 2 ? z0 : z1, s.next()));
            anchors.add(new Anchor(Grip.CLAW, h[0], h[1], h[2], s.next()));
            return true;
        }

        /* ---------- subidas y pasarelas ---------- */

        private BlockState cell(Isle i, int x, int y, int z) { Adrift a = i.art(); return a.v.get(x - i.x - a.ox, y - i.y - a.oy, z - i.z - a.oz); }

        private boolean air(Isle i, int x, int y, int z) { BlockState s = cell(i, x, y, z); return s == null || s.isAir() || s.canBeReplaced(); }

        /** ¿Se puede estar de pie en ese borde? */
        private boolean stand(Isle i, int x, int z) { return !air(i, x, i.y, z) && cell(i, x, i.y, z).blocksMotion() && air(i, x, i.y + 1, z) && air(i, x, i.y + 2, z); }

        private void climb(Isle i, Rand s) {
            int up = i.y - i.street;
            if (i.pose != Adrift.Pose.STRAIGHT || up > 78 || !s.chance(.75)) return;
            Direction d = i.lot != null ? i.lot.front : Direction.from2DDataValue(s.i(4));
            Way k = up <= 52 && s.chance(.5) ? Way.SCAFFOLD : s.chance(.42) ? Way.CHAIN : s.chance(.5) && theme() ? Way.VINES : Way.BUBBLES;
            int out = k == Way.CHAIN || k == Way.BUBBLES ? 2 : 1;
            for (int n = 0; n < 4; n++, d = d.getClockWise()) for (int t = 0; t < 40; t++) {
                int[] q = i.rim.get(s.i(i.rim.size()));
                int dx = d.getStepX(), dz = d.getStepZ();
                if (!stand(i, q[0], q[2]) || !stand(i, q[0] - dx, q[2] - dz) || !air(i, q[0], i.y + 3, q[2]) || !air(i, q[0] - dx, i.y + 3, q[2] - dz)) continue;
                boolean ok = true;
                for (int a = 1; a <= out + 1 && ok; a++) for (int b = -1; b <= 1 && ok; b++) for (int y = i.y0; y < i.y + 4 && ok; y++) ok = air(i, q[0] + dx * a + dz * b, y, q[2] + dz * a + dx * b);
                int x = q[0] + dx * out, z = q[2] + dz * out;
                if (!ok || lot(x, z) != null || lot(x + dx * 2, z + dz * 2) != null) continue;
                int g = street(x, z, 1);
                if (g == -999 || i.y - g < 8) continue;
                for (int y = g + 1; y < i.y + 3 && ok; y += 3) { ok = open(x, y, z, 2.5); for (Isle o : isles) ok &= o == i || !o.hits(x - 2, y - 2, z - 2, x + 2, y + 2, z + 2); }
                if (!ok) continue;
                for (int y = g + 1; y < i.y + 4; y += 3) take(x, y, z, 2.5);
                climbs.add(new Climb(k, x, z, g + 1, i.y, d.getOpposite(), s.next()));
                return;
            }
        }

        private boolean theme() { return c.theme != Theme.DRY; }

        /** Pasarelas entre los que quedan cerca y a una altura parecida, para ir de uno a otro sin bajar. */
        private void link() {
            Map<Isle, Integer> has = new IdentityHashMap<>();
            for (int a = 0; a < isles.size() && walks.size() < 12; a++) for (int b = a + 1; b < isles.size(); b++) {
                Isle i = isles.get(a), o = isles.get(b);
                if (i.pose != Adrift.Pose.STRAIGHT || o.pose != Adrift.Pose.STRAIGHT || has.getOrDefault(i, 0) > 1 || has.getOrDefault(o, 0) > 1 || !i.near(o.x0 - 64, o.z0 - 64, o.x1 + 64, o.z1 + 64)) continue;
                int[] p = null, q = null;
                double least = 66;
                for (int[] u : i.rim) if (stand(i, u[0], u[2])) for (int[] v : o.rim) { double h = Math.hypot(u[0] - v[0], u[2] - v[2]); if (h < least && stand(o, v[0], v[2])) { least = h; p = u; q = v; } }
                if (p == null || least < 7 || Math.abs(i.y - o.y) > least * .46) continue;
                boolean ok = true;
                for (int k = 0, n = (int) least; k <= n && ok; k++) {
                    double f = k / (double) n, x = p[0] + (q[0] - p[0]) * f, y = i.y + (o.y - i.y) * f, z = p[2] + (q[2] - p[2]) * f;
                    ok = open(x, y, z, 3) && !ring(x, z, 3) && Math.max(Math.max(top((int) x + 2, (int) z), top((int) x - 2, (int) z)), Math.max(top((int) x, (int) z + 2), top((int) x, (int) z - 2))) < y - 5;
                    for (Isle e : isles) ok &= e == i || e == o || !e.hits((int) x - 3, (int) y - 5, (int) z - 3, (int) x + 3, (int) y + 4, (int) z + 3);
                }
                if (!ok) continue;
                for (int k = 0, n = (int) least; k <= n; k++) { double f = k / (double) n; take(p[0] + (q[0] - p[0]) * f, i.y + (o.y - i.y) * f - 1, p[2] + (q[2] - p[2]) * f, 4); }
                walks.add(new Walk(p[0], i.y, p[2], q[0], o.y, q[2], Rand.hash(seed, a, b)));
                chains.add(Chain.of(Chains.hang(p[0], i.y - 3, p[2], q[0], o.y - 3, q[2], 0), Chains.Size.SMALL, .4, Rand.hash(seed, b, a)));
                has.merge(i, 1, Integer::sum); has.merge(o, 1, Integer::sum);
            }
        }

        /* ---------- lo que nadie explica ---------- */

        /** El anillo, sujeto a la avenida con cuatro cadenas tensas. */
        private void hoop(Rand s) {
            boolean x = hoopX;
            int g = (int) Math.round(c.surf(c.cx, c.cz)), y = g + Ring.R + 34;
            if (y + Ring.R + 6 > w.roof) return;
            if (max(c.cx - (x ? Ring.R + 4 : 4), c.cz - (x ? 4 : Ring.R + 4), c.cx + (x ? Ring.R + 4 : 4), c.cz + (x ? 4 : Ring.R + 4), 2) > y - Ring.R - 5) return;
            ring = new Ring(c.cx, y, c.cz, x, s.next());
            for (int k = 0; k < 4; k++) {
                int a = k % 2 == 0 ? 1 : -1;
                double t = k < 2 ? .15 : .95, hx = Math.cos(t) * Ring.R * a, hy = -Math.sin(t) * Ring.R; // dos de los costados y dos de abajo
                for (int n = 0; n < 40; n++) {
                    int out = a * (k < 2 ? s.i(42, 74) : s.i(14, 34)), off = s.i(-6, 6), X = c.cx + (x ? out : off), Z = c.cz + (x ? off : out), e = street(X, Z, 3);
                    if (e == -999) continue;
                    double[][] p = Chains.hang(c.cx + (x ? hx : 0), y + hy, c.cz + (x ? 0 : hx), X, e + 3, Z, .5);
                    boolean ok = true;
                    for (int q = 0; q < p.length - 6 && ok; q += 2) ok = open(p[q][0], p[q][1], p[q][2], 5) && top((int) p[q][0], (int) p[q][2]) < p[q][1] - 4;
                    if (!ok) continue;
                    chain(p, Chains.Size.LARGE, .1, s.next());
                    anchors.add(new Anchor(Grip.GROUND, X, e, Z, s.next()));
                    break;
                }
            }
            chains.add(Chain.of(Chains.hang(c.cx, y + Ring.R - 2, c.cz, c.cx, y + 20, c.cz, 0), Chains.Size.MEDIUM, .1, s.next()));
            chains.add(Chain.of(Chains.hang(c.cx, y - 20, c.cz, c.cx, y - Ring.R + 2, c.cz, 0), Chains.Size.MEDIUM, .1, s.next()));
        }

        /** Cascotes parados en el aire, sobre calles, patios y hoyos; más cuanto más cerca del centro. */
        private void bits(Rand s) {
            for (int x = c.cx - c.R; x < c.cx + c.R; x += 28) for (int z = c.cz - c.R; z < c.cz + c.R; z += 28) {
                int X = x + s.i(28), Z = z + s.i(28), y = s.i(7, 70), kind = s.i(5);
                double d = c.dist(X, Z), rad = s.d(.8, 3.2), luck = s.d();
                long k = s.next();
                Lot l = lot(X, Z);
                if (d > 1 || luck > .55 * (1 - d) + .06 || ring(X, Z, 2) || l != null && !torn.contains(l)) continue;
                y += (int) Math.round(c.surf(X, Z));
                boolean ok = open(X, y, Z, rad + 1) && top(X, Z) < y - rad - 2 && bare(X, Z, 3);
                for (Isle o : isles) ok &= !o.hits(X - 4, y - 4, Z - 4, X + 4, y + 4, Z + 4);
                if (ok) bits.add(new Bit(X, y, Z, rad, kind, k));
            }
        }

        /* ---------- dónde ---------- */

        /** Solo si cabe: sin tocar nada de abajo ni a otro que flote. */
        private boolean add(Isle i) {
            Adrift a = i.art();
            Vox v = a.v;
            i.x0 = i.x + a.ox; i.y0 = i.y + a.oy; i.z0 = i.z + a.oz;
            int lo = v.sy, hi = 0;
            for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
                int y = 0;
                while (y < v.sy && v.empty(x, y, z)) y++;
                if (y == v.sy) continue;
                lo = Math.min(lo, y);
                int X = i.x0 + x, Z = i.z0 + z;
                if ((i.lot == null || !i.lot.has(X, Z)) && top(X, Z) > i.y0 + y - 4) return false;
                int t = v.sy - 1;
                while (v.empty(x, t, z)) t--;
                hi = Math.max(hi, t);
            }
            i.x1 = i.x0 + v.sx - 1; i.z1 = i.z0 + v.sz - 1; i.y1 = i.y0 + hi; i.y0 += lo;
            if (i.y1 > w.roof - 4 || i.y0 < i.street + 6 || c.dist((i.x0 + i.x1) / 2., (i.z0 + i.z1) / 2.) > .97) return false;
            int m = i.lot == null ? 14 : 7;
            for (Isle o : isles) if (o.hits(i.x0 - m, i.y0 - 6, i.z0 - m, i.x1 + m, i.y1 + 6, i.z1 + m) || i.lot != null && o.lot != null && Math.hypot(o.x0 + o.x1 - i.x0 - i.x1, o.z0 + o.z1 - i.z0 - i.z1) < 100) return false;
            // sobre el cruce central va el anillo
            if (i.near(c.cx - (hoopX ? 40 : 14), c.cz - (hoopX ? 14 : 40), c.cx + (hoopX ? 40 : 14), c.cz + (hoopX ? 14 : 40))) return false;
            i.rim = new ArrayList<>();
            for (int[] p : a.rim) i.rim.add(new int[]{i.x + p[0], i.y + p[1], i.z + p[2]});
            isles.add(i);
            if (i.lot != null) torn.add(i.lot);
            return true;
        }
    }
}
