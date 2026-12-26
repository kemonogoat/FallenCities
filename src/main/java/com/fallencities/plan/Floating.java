package com.fallencities.plan;

import com.fallencities.FallenCities;
import com.fallencities.build.Adrift;
import com.fallencities.build.Buildings;
import com.fallencities.build.Theme;
import com.fallencities.build.Vox;
import com.fallencities.util.Memo;
import com.fallencities.util.Rand;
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
        List<int[]> rim;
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
            return type.equals("bridge") ? r.chance(.5) ? Adrift.bridge(r, 38) : Adrift.bridge(r, 38).facing(net.minecraft.core.Direction.EAST) : com.fallencities.gen.FloatGen.street(r, theme);
        }

        boolean hits(int a0, int b0, int c0, int a1, int b1, int c1) { return a0 <= x1 && a1 >= x0 && b0 <= y1 && b1 >= y0 && c0 <= z1 && c1 >= z0; }

        public boolean near(int a0, int c0, int a1, int c1) { return a0 <= x1 && a1 >= x0 && c0 <= z1 && c1 >= z0; }
    }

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
    private final Set<Lot> torn = new HashSet<>();
    public final long seed;

    /** Lo de esa ciudad, o null si no es la desconocida. La primera vez construye edificios: fuera del hilo del servidor. */
    public static Floating of(WorldPlan w, City c) {
        if (!Fate.of(w, c).unknown()) return null;
        synchronized (ALL) { Floating f = ALL.get(c); if (f != null) return f; }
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
        FallenCities.LOG.info("[FallenCities] {}: {} edificios flotando en {} ms", c.name, isles.size(), (System.nanoTime() - t) / 1_000_000);
    }

    /** Hasta dónde se cava en el hoyo de esa parcela: poco si pasa el metro por debajo. */
    public static int dig(City c, Lot l) {
        for (int x = l.x0 >> 4; x <= l.x1 >> 4; x++) for (int z = l.z0 >> 4; z <= l.z1 >> 4; z++) if (c.metroNear(x, z)) return 5;
        return 12;
    }

    /** Lo que solo hace falta mientras se planea. */
    private final class Maker {
        final WorldPlan w;
        final City c;
        final Rand r;
        final Map<Long, List<Lot>> at = new HashMap<>();
        final Map<Lot, short[]> tops = new IdentityHashMap<>();
        final Set<Lot> kept = new HashSet<>();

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
            for (Lot o : l) {
                if (towers + church + small + mid == 0) break;
                boolean ch = o.type.contains("church") || o.type.contains("iglesia") || o.type.contains("catedral");
                int area = (o.x1 - o.x0 + 1) * (o.z1 - o.z0 + 1);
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
                boolean b = bridges > 0;
                double a = q.d(0, Math.PI * 2), d = c.R * Math.sqrt(q.d()) * .7;
                if (loose(b ? "bridge" : "street", c.cx + (int) (Math.cos(a) * d), c.cz + (int) (Math.sin(a) * d), new Rand(q.next()))) { if (b) bridges--; else streets--; }
            }
        }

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
            if (i.near(c.cx - 40, c.cz - 14, c.cx + 40, c.cz + 14)) return false;
            i.rim = new ArrayList<>();
            for (int[] p : a.rim) i.rim.add(new int[]{i.x + p[0], i.y + p[1], i.z + p[2]});
            isles.add(i);
            if (i.lot != null) torn.add(i.lot);
            return true;
        }
    }
}
