package com.fallencities.plan;

import com.fallencities.Blueprints;
import com.fallencities.FallenCities;
import com.fallencities.Struct;
import com.fallencities.build.Theme;
import com.fallencities.util.Memo;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

/**
 * Estructuras grandes de fuera de las ciudades: aeropuertos, bases militares, puertos, plataformas, campamentos… Una por celda como mucho y por tipo.
 * Cada tipo se declara en {@link Struct} y se dibuja en gen/LandmarkGen. Función pura de la semilla y el terreno.
 */
public final class Landmarks {
    /** Terreno que se suaviza alrededor de las de tierra: lo más que llega (cada una, {@link Spot#apron}). */
    public static final int APRON = 72;
    static final List<Struct> TYPES = java.util.Arrays.stream(Struct.values()).filter(s -> s.place != null).toList();
    /**
     * El puerto tiene a poniente la terminal de petróleo y su refinería: esas columnas son las u negativas de su plano, que empieza en -OIL.
     * Su entrada sigue en la u {@link #HARBOR_GATE}, a la que llega la calle de atrás de la ciudad.
     */
    public static final int OIL = 176, HARBOR_GATE = 160;
    /** Fila del plano del puerto por la que sale de su refinería la tubería larga, hacia fuera: el centro del tanque de poniente en que entra. */
    public static final int PLANT_V = 186;
    /** Dónde sale a flote el acceso de la base submarina, en su plano. */
    public static final int[] BUOY = {80, 80};
    private final WorldPlan w;
    private final EnumMap<Struct, Memo<Spot>> spots = new EnumMap<>(Struct.class), all = new EnumMap<>(Struct.class);
    /** Las de tierra, con el sitio que tendría cada celda aunque no le toque. */
    private final EnumMap<Struct, Memo<Spot>> land = new EnumMap<>(Struct.class);
    private final java.util.Set<Spot> asked = java.util.concurrent.ConcurrentHashMap.newKeySet();

    Landmarks(WorldPlan w) {
        this.w = w;
        for (Struct s : TYPES) {
            Memo<Spot> m = new Memo<>(k -> spot(s, Memo.a(k), Memo.b(k)));
            spots.put(s, m);
            land.put(s, new Memo<>(k -> field(s, Memo.a(k), Memo.b(k))));
            all.put(s, new Memo<>(k -> { Spot p = m.get(k); while (p != null && !clear(p)) p = p.alt; return p; }));
        }
    }

    /** Sitio de una estructura. Su plano mide W de ancho (u) y D de fondo (v), con el frente (v = 0) hacia front. */
    public static final class Spot {
        public final Struct type;
        /** Celda, centro, esquina noroeste y cota del suelo (en el mar, la del agua). */
        public final int gx, gz, x, z, x0, z0, g, W, D;
        /** Columnas del plano que quedan a la izquierda de u = 0. */
        private final int off;
        public final Direction front;
        public final long seed;
        public final Theme theme;
        /** Para lo que cada dibujo quiera guardar entre chunks (volúmenes ya construidos). Usar synchronized (spot). */
        public Object cache;
        /** Nivel del mar: en las bases submarinas la cota g es la del suelo de la base, muy por debajo. */
        public int sea;
        /** Cota de la entrada: la del suelo, salvo en la ciudad costera, que sube tierra adentro. */
        public int door;
        /** Otro sitio de la misma celda, por si este no queda libre de carreteras. Las estructuras inferiores se apartan de todos. */
        Spot alt;

        Spot(Struct type, int gx, int gz, int x, int z, int g, Direction front, long seed, Theme theme) {
            this.type = type; this.gx = gx; this.gz = gz; this.x = x; this.z = z; this.g = g; this.front = front; this.seed = seed; this.theme = theme; door = g;
            off = type == Struct.HARBOR ? OIL : 0;
            W = type.hw * 2; D = type.hd * 2;
            boolean swap = front.getAxis() == Direction.Axis.X;
            x0 = x - (swap ? type.hd : type.hw); z0 = z - (swap ? type.hw : type.hd);
        }

        /** La toma de la refinería del puerto h, para quien la busque (las tuberías): un recinto de una celda. Por él no se dibuja ni se aplana nada. */
        private Spot(Spot h, int[] c) {
            type = Struct.REFINERY; gx = h.gx; gz = h.gz; g = door = h.g; front = h.front; seed = h.seed; theme = h.theme; sea = h.sea; off = 0;
            x = x0 = c[0]; z = z0 = c[1]; W = D = 1;
        }

        public int sizeX() { return front.getAxis() == Direction.Axis.X ? D : W; }
        public int sizeZ() { return front.getAxis() == Direction.Axis.X ? W : D; }

        /** Del plano al mundo. */
        public int[] world(int u, int v) {
            u += off;
            return switch (front) { case EAST -> new int[]{x0 + D - 1 - v, z0 + u}; case SOUTH -> new int[]{x0 + W - 1 - u, z0 + D - 1 - v}; case WEST -> new int[]{x0 + v, z0 + W - 1 - u}; default -> new int[]{x0 + u, z0 + v}; };
        }

        /** Del mundo al plano. */
        public int[] local(int x, int z) {
            int a = x - x0, b = z - z0;
            int[] q = switch (front) { case EAST -> new int[]{b, D - 1 - a}; case SOUTH -> new int[]{W - 1 - a, D - 1 - b}; case WEST -> new int[]{W - 1 - b, a}; default -> new int[]{a, b}; };
            q[0] -= off;
            return q;
        }

        /** Ancho de los taludes: cuanto mayor es el recinto, más lejos llegan. */
        public int apron() { return apronOf(type); }

        /** Lo más que puede separarse el terreno de la cota g a esa distancia del recinto. */
        public double fall(double e) { return fallOf(type, e); }

        private Spot reach(double px, double pz, int m) { for (Spot p = this; p != null; p = p.alt) if (p.dist(px, pz) <= m) return p; return null; }

        /** Distancia al recinto; 0 dentro. */
        public double dist(double px, double pz) { return Math.hypot(Math.max(0, Math.max(x0 - px, px - x0 - sizeX() + 1)), Math.max(0, Math.max(z0 - pz, pz - z0 - sizeZ() + 1))); }

        /**
         * Lo que ocupa, con los dos extremos dentro: {x0, y0, z0, x1, y1, z1}; min es el fondo del mundo. Para que lo rodeen otras estructuras, cuevas y vías.
         * De las de bajo tierra es solo lo enterrado: la entrada sube hasta la superficie a menos de {@link Under#MOUTH} + 4 del centro (las backrooms no tienen).
         */
        public int[] box(int min) {
            int lo = min, hi = type.place == Struct.Place.UNDER ? type == Struct.UNDERCITY ? min + 104 : g - 8 : 2031;
            if (type == Struct.BACKROOMS) { Backrooms b = Backrooms.of(this); lo = b.y - Backrooms.SHELL; hi = b.y + Backrooms.HEIGHT + 1 + Backrooms.SHELL; }
            return new int[]{x0, lo, z0, x0 + sizeX() - 1, hi, z0 + sizeZ() - 1};
        }

        /** Dónde aparece quien viaja: delante de la entrada, o encima del agua en las de mar; en la petrolífera, junto a las escalas del embarcadero. */
        public BlockPos arrival() { if (type == Struct.BACKROOMS) return Backrooms.of(this).arrival(); // dentro: no tienen entrada
            int[] a = type == Struct.OIL_RIG ? world(4, 87) : type == Struct.GREEK_ISLES ? world(Isles.of(seed).dockU, Isles.of(seed).dockV) : type == Struct.SEABASE ? world(BUOY[0], BUOY[1]) : type.place == Struct.Place.UNDER ? world(W / 2, D / 2 - Under.MOUTH - 3) : world(mid(), type.place == Struct.Place.COAST ? D - 3 : type.place == Struct.Place.STRAIT ? 4 : -5); return new BlockPos(a[0], (type == Struct.SEABASE ? sea : door) + (type.place == Struct.Place.SEA ? 2 : 1), a[1]); }

        /** Por dónde entra su carretera, en el mundo: el centro del frente, un bloque fuera del recinto. En los puertos, por detrás, que delante está el agua. */
        public int[] gate() { return world(mid(), type.place == Struct.Place.COAST ? D : -1); }

        private int mid() { return type == Struct.HARBOR ? HARBOR_GATE : W / 2; }

        /** Hacia dónde se sale por {@link #gate}. */
        public Direction out() { return type.place == Struct.Place.COAST ? front.getOpposite() : front; }

        /** De dónde sale su línea eléctrica, en el mundo: una esquina de atrás, fuera del recinto. Se aleja hacia el lado contrario a la entrada. En el molino, una de delante, que detrás está la montaña. */
        public int[] tap() { return type == Struct.MOUNTAIN_MILL ? world(14, -6) : world(W - off - 12, D + 5); }

        /** Hacia dónde se aleja la línea: en los puertos, tierra adentro. */
        public Direction away() { return type == Struct.MOUNTAIN_MILL ? front : front.getOpposite(); }

        public int yaw() { return (int) (type.place == Struct.Place.COAST ? front : front.getOpposite()).toYRot(); }
    }

    /* ---------- elección del sitio ---------- */

    private boolean dice(Struct s, int gx, int gz) { return s != Struct.REFINERY && drawable(s) && (new Rand(Rand.hash(w.seed ^ 0x1A2D00L + s.ordinal() * 7919L, gx, gz)).chance(s.odds()) || s == Struct.AIRPORT && home(gx, gz)); }

    /** Las que son un modelo de otro autor solo salen si está su archivo. */
    private static boolean drawable(Struct s) { return s != Struct.MOUNTAIN_MILL || Blueprints.has("mountain_windmill"); }

    /** En todo mundo hay un aeropuerto cerca del origen: lo tienen siempre las cuatro celdas que lo tocan y, si en ninguna cabe, las del anillo siguiente. */
    private boolean home(int gx, int gz) {
        int q = Math.max(gx < 0 ? -gx - 1 : gx, gz < 0 ? -gz - 1 : gz);
        if (q > 4) return false;
        for (int j = -q; j < q; j++) for (int i = -q; i < q; i++) if (land.get(Struct.AIRPORT).get(Memo.key(i, j)) != null) return false;
        return true;
    }

    private static int apronOf(Struct s) { return s.hw > 100 ? 72 : s.hw > 60 ? 60 : 32; }

    private static double fallOf(Struct s, double e) { double f = Math.max(0, e - 4); return s.hw > 60 ? f * .25 + f * f * .0065 : f * .3 + f * f * .017; }

    /** El mejor sitio de la celda. Solo mira el terreno, dónde hay ciudades y estaciones, y los sitios de las estructuras superiores. */
    private Spot spot(Struct s, int gx, int gz) {
        if (!dice(s, gx, gz)) return null;
        if (s.place == Struct.Place.LAND) return land.get(s).get(Memo.key(gx, gz));
        if (s.place == Struct.Place.STRAIT) { Strait.Link l = w.bridges.get(Memo.key(gx, gz)); return l == null ? null : l.spot(); } // su celda es la pareja de ciudades que une
        if (s.place == Struct.Place.COAST) return shore(s, gx, gz);
        Rand r = new Rand(Rand.hash(w.seed ^ 0x1A2D01L + s.ordinal() * 7919L, gx, gz));
        Terrain t = w.t;
        int gap = s.gap(), m = Math.max(s.hw, s.hd), edge = Math.min(gap / 2 - 1, m), bx = 0, bz = 0, bg = 0;
        Direction bf = null;
        double best = 1e9;
        for (int c = 0; c < (s == Struct.SEABASE ? 300 : 60); c++) {
            int x = gx * gap + r.i(edge, gap - edge), z = gz * gap + r.i(edge, gap - edge);
            Direction f = Direction.from2DDataValue(r.i(4));
            boolean wet = t.near(x, z) < t.sea - 1;
            if (s.place == Struct.Place.SEA && !wet) continue;
            double[] v = switch (s.place) {
                case SEA -> s == Struct.SEABASE ? deep(s, x, z) : sea(s, x, z);
                default -> Under.score(w.t, s, x, z);
            };
            if (v == null || v[0] >= best || w.inCity(x, z, m + s.away()) || w.railBlocks(x, z, m + 50)) continue;
            best = v[0]; bx = x; bz = z; bg = (int) v[1]; bf = f;
            if (best <= enough(s)) break; // mirar más candidatos obligaría a situar todas las ciudades de la celda
        }
        if (bf == null) return null;
        Spot p = new Spot(s, gx, gz, bx, bz, bg, bf, r.next(), Terrain.theme(t.biome(bx, bg, bz)));
        p.sea = t.sea;
        if (s == Struct.DERINKUYU) { int[] a = p.world(p.W / 2, p.D / 2 - Under.MOUTH - 3); p.door = (int) Math.round(t.at(a[0], a[1])); } // se llega a ras del suelo de ese punto
        return p;
    }

    /**
     * La ciudad costera. Su frente es tan largo que casi ningún punto al azar cae bien: los mejores se van corriendo a pasos cada vez más cortos hasta
     * encajar con la orilla. Devuelve el mejor con suplentes ({@link Spot#alt}), porque el recinto tropieza a menudo con algo de más prioridad.
     */
    private Spot shore(Struct s, int gx, int gz) {
        Rand r = new Rand(Rand.hash(w.seed ^ 0x1A2D01L + s.ordinal() * 7919L, gx, gz));
        int gap = s.gap(), edge = Math.min(gap / 2 - 1, Math.max(s.hw, s.hd));
        List<double[]> seeds = new ArrayList<>(); // {nota, x, z, cota, frente}
        for (int c = 0; c < 240; c++) {
            int x = gx * gap + r.i(edge, gap - edge), z = gz * gap + r.i(edge, gap - edge);
            Direction f = Direction.from2DDataValue(r.i(4));
            double[] v = coast(s, x, z, f, ROUGH);
            if (v != null) seeds.add(new double[]{v[0], x, z, v[1], f.get2DDataValue()});
        }
        seeds.sort(java.util.Comparator.comparingDouble(o -> o[0]));
        List<double[]> found = new ArrayList<>();
        int tried = 0;
        next: for (double[] o : seeds) {
            if (tried == 10 || found.size() == 6) break;
            for (double[] k : found) if (Math.hypot(k[1] - o[1], k[2] - o[2]) < s.hw) continue next;
            tried++;
            Direction f = Direction.from2DDataValue((int) o[4]);
            for (int step = 64; step >= 8 && o[0] > 1; ) {
                double[] best = o;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    int x = Mth.clamp((int) o[1] + d.getStepX() * step, gx * gap + edge, gx * gap + gap - edge), z = Mth.clamp((int) o[2] + d.getStepZ() * step, gz * gap + edge, gz * gap + gap - edge);
                    double[] v = coast(s, x, z, f, best[0]);
                    if (v != null && v[0] < best[0]) best = new double[]{v[0], x, z, v[1], o[4]};
                }
                if (best == o) step /= 2; else o = best;
            }
            if (o[0] <= FAIR && !crowded(s, (int) o[1], (int) o[2], f)) found.add(o);
        }
        found.sort(java.util.Comparator.comparingDouble(o -> o[0]));
        Spot first = null, last = null;
        for (double[] o : found) {
            int x = (int) o[1], z = (int) o[2], g = (int) o[3];
            Spot p = new Spot(s, gx, gz, x, z, g, Direction.from2DDataValue((int) o[4]), r.next(), Terrain.theme(w.t.biome(x, g, z)));
            p.sea = w.t.sea;
            p.door = door(p);
            if (first == null) first = p; else last.alt = p;
            last = p;
        }
        return first;
    }

    /** Ciudades o vías encima del puerto: se mira con círculos a lo largo de su frente, que es mucho más largo que su fondo. */
    private boolean crowded(Struct s, int x, int z, Direction f) {
        Direction q = f.getClockWise();
        for (int k = -2; k <= 2; k++) {
            int a = x + q.getStepX() * k * (s.hw - s.hd) / 2, b = z + q.getStepZ() * k * (s.hw - s.hd) / 2;
            if (w.inCity(a, b, s.hd + 20 + s.away()) || w.railBlocks(a, b, s.hd + 70)) return true;
        }
        return false;
    }

    /** Nota con la que un sitio de mar o costa ya es bueno y no se busca más. */
    private static double enough(Struct s) { return s == Struct.SEABASE ? 12 : s == Struct.LIBERTY ? 80 : s.place == Struct.Place.SEA ? 88 : 1; }

    /**
     * Las de tierra: una malla con puntos sorteados cubre toda la celda. Una mirada de nueve alturas ordena los candidatos y los mejores se miden a fondo
     * en los dos ejes. Devuelve el mejor con hasta tres suplentes ({@link Spot#alt}); null si no hay ninguno.
     */
    private Spot field(Struct s, int gx, int gz) {
        Rand r = new Rand(Rand.hash(w.seed ^ 0x1A2D01L + s.ordinal() * 7919L, gx, gz));
        Terrain t = w.t;
        int gap = s.gap(), m = Math.max(s.hw, s.hd), edge = Math.min(gap / 2 - 1, m), n = s == Struct.COLISEUM ? 40 : s.hw > 2 * s.hd ? 26 : s.hw > 60 ? 14 : 8, most = drop(s);
        double cell = (gap - 2. * edge) / n;
        List<int[]> dunes = new ArrayList<>();
        java.util.PriorityQueue<Look> quick = new java.util.PriorityQueue<>();
        for (int k = 0; k < n * n; k++) {
            int x = gx * gap + edge + (int) ((k % n + r.d()) * cell), z = gz * gap + edge + (int) ((k / n + r.d()) * cell), f = r.i(4);
            if (s == Struct.COLISEUM) { if (!desert(x, z)) continue; dunes.add(new int[]{x, z}); }
            if (s == Struct.MOUNTAIN_MILL) peak(x, z, f, quick); else quick.add(new Look(s, x, z, f, quick.size()));
        }
        // con poco desierto en la celda, el único llano cabe entre dos puntos de la malla: se mira también alrededor de cada uno
        if (dunes.size() <= 200) for (int[] q : dunes) for (int k = 0; k < 25; k++) {
            int x = q[0] + (int) ((k % 5 - 2) * cell / 5), z = q[1] + (int) ((k / 5 - 2) * cell / 5);
            if (k != 12 && Math.floorDiv(x - edge, gap) == gx && Math.floorDiv(x + edge, gap) == gx && Math.floorDiv(z - edge, gap) == gz && Math.floorDiv(z + edge, gap) == gz && desert(x, z)) quick.add(new Look(s, x, z, k & 3, quick.size()));
        }
        List<double[]> good = new ArrayList<>();
        next:
        for (Look p; (p = quick.poll()) != null; ) {
            if (p.seen < 9) { if (p.more(most)) quick.add(p); continue; }
            int[] q = {p.note, p.x, p.z, p.f};
            // el repaso fino da muchos puntos del mismo llano: uno de cada, para que queden suplentes en otros
            if (s == Struct.COLISEUM) for (double[] o : good) if (Math.hypot(o[2] - q[1], o[3] - q[2]) < m * 2) continue next;
            double[] best = null;
            for (int k = 0; k < (s == Struct.MOUNTAIN_MILL ? 4 : s.hw > 2 * s.hd ? 1 : 2); k++) {
                Direction f = Direction.from2DDataValue(q[3] + k & 3);
                double[] v = s == Struct.MOUNTAIN_MILL ? mill(q[1], q[2], f) : land(s, q[1], q[2], f);
                if (v != null && (best == null || v[0] < best[0])) best = new double[]{v[0] - lift(s, (int) v[1]), v[1], q[1], q[2], f.get2DDataValue()};
            }
            if (best == null || w.inCity(q[1], q[2], m + s.away()) || w.railBlocks(q[1], q[2], m + 50)) continue;
            good.add(best);
            if (good.size() == 12) break;
        }
        good.sort(java.util.Comparator.comparingDouble(q -> q[0]));
        Spot first = null, last = null;
        int c = 0;
        other:
        for (double[] q : good) {
            int x = (int) q[2], z = (int) q[3], g = (int) q[1];
            for (Spot o = first; o != null; o = o.alt) if (Math.hypot(o.x - x, o.z - z) < m * 2) continue other;
            Spot p = new Spot(s, gx, gz, x, z, g, Direction.from2DDataValue((int) q[4]), r.next(), Terrain.theme(t.biome(x, g, z)));
            if (first == null) first = p; else last.alt = p;
            last = p;
            if (++c == 4) break;
        }
        return first;
    }

    /**
     * Mirada rápida: nueve alturas. Se van pidiendo de una en una, siempre al candidato que de momento va mejor: la nota solo puede empeorar, así que salen
     * en el mismo orden que si se mirasen todos enteros, y la mayoría se queda a medias.
     */
    private final class Look implements Comparable<Look> {
        final Struct s;
        final int x, z, f, order;
        int note, seen, lo = 999, hi = -999, wet, sum;

        Look(Struct s, int x, int z, int f, int order) {
            this.s = s; this.x = x; this.z = z; this.f = f; this.order = order;
            if (s == Struct.OBSERVATORY) note = Integer.MIN_VALUE; // su nota puede mejorar con la altura: esos se miran enteros antes de elegir
        }

        /** Falso si el sitio ya no vale. */
        boolean more(int most) {
            Terrain t = w.t;
            boolean slim = s.hw > 2 * s.hd, turned = slim && (f & 1) != 0; // las muy alargadas se miran en su orientación, no en un cuadrado
            int m = Math.max(s.hw, s.hd);
            do {
                int q = seen++, a = q * 4 % 9 % 3 - 1, b = q * 4 % 9 / 3 - 1, i = slim ? s.hw * 17 / 20 * a : m * 3 / 5 * a, j = slim ? s.hd * 3 / 5 * b : m * 3 / 5 * b;
                int y = t.near(x + (turned ? j : i), z + (turned ? i : j));
                lo = Math.min(lo, y); hi = Math.max(hi, y); sum += y;
                if (y < t.sea) wet++;
                if (hi - lo > most || wet >= 4) return false;
            } while (seen < 9 && s == Struct.OBSERVATORY);
            note = hi - lo + wet * 2 - (seen < 9 ? 0 : (int) lift(s, sum / 9));
            return true;
        }

        @Override public int compareTo(Look o) { return note != o.note ? Integer.compare(note, o.note) : Integer.compare(order, o.order); }
    }

    /** Mirada rápida del molino, al revés que las demás: cuanto más se levante el monte sobre algo de su alrededor, mejor. */
    private void peak(int x, int z, int f, java.util.Collection<Look> quick) {
        int y = w.t.near(x, z), lo = 999, wet = 0;
        for (int k = 0; k < 8; k++) { int h = w.t.near(x + (int) (Math.cos(k * Math.PI / 4) * 76), z + (int) (Math.sin(k * Math.PI / 4) * 76)); lo = Math.min(lo, h); if (h < w.t.sea) wet++; }
        if (y - lo >= 22 && wet < 4) { Look p = new Look(Struct.MOUNTAIN_MILL, x, z, f, quick.size()); p.note = lo - y + wet * 4; p.seen = 9; quick.add(p); }
    }

    /** Montaña que necesita encima el túnel del molino, sobre su entrada: filas de delante atrás cada 21 bloques y columnas cada 20. */
    private static final int[][] HILL = {{30, 45, 45, 40, 0, 0}, {45, 53, 53, 53, 40, 0}, {45, 53, 53, 53, 35, 0}, {28, 50, 53, 53, 30, 0}, {15, 25, 38, 15, 0, 0}};

    /** {nota, cota}: que la entrada caiga al pie de una ladera y que el monte cubra el túnel lo más posible; lo que falte lo pone el modelo. */
    private double[] mill(int x, int z, Direction f) {
        Spot p = new Spot(Struct.MOUNTAIN_MILL, 0, 0, x, z, 0, f, 0, null);
        int[] in = {front(p, 62, -6), front(p, 62, 14), front(p, 42, 6), front(p, 82, 6)};
        int g = (in[0] + in[1]) / 2, lo = 999, hi = -999;
        for (int y : in) { lo = Math.min(lo, y); hi = Math.max(hi, y); }
        if (g <= w.t.sea || lo < w.t.sea || hi - lo > 26 || g + 75 > w.t.roof || Math.abs(front(p, 62, -34) - g) > 24) return null;
        double lack = 0, high = 0;
        for (int j = 0; j < HILL.length; j++) for (int i = 0; i < 6; i++) {
            int y = front(p, 22 + i * 20, 44 + j * 21) - g;
            if (y < -26) return null;
            lack += Math.max(0, HILL[j][i] - y) + Math.max(0, -y) * 1.5;
            high += y;
        }
        lack /= 30; high /= 30;
        if (lack > 19 || high < 12) return null;
        return new double[]{lack * 1.5 + (hi - lo) * .5 + Math.max(0, front(p, 62, 34) - g - 14) * .6, g};
    }

    private int front(Spot p, int u, int v) { int[] a = p.world(u, v); return w.t.near(a[0], a[1]); }

    /** Desnivel que se admite dentro del recinto. */
    private static int drop(Struct s) { return s.hw > 100 ? 46 : s.hw > 60 ? 38 : 12 + Math.max(s.hw, s.hd) / 8; }

    /** Los observatorios prefieren lo alto: cada bloque sobre el mar compensa parte del desnivel. */
    private double lift(Struct s, int y) { return s == Struct.OBSERVATORY ? Math.max(0, y - w.t.sea) * .6 : 0; }

    /** ¿Desierto en el centro y, al menos, en tres de los cuatro lados? Hay tan poco que pedirlo entero lo dejaba casi sin sitios. */
    private boolean desert(int x, int z) {
        if (!sand(x, z)) return false;
        int n = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) if (sand(x + d.getStepX() * 80, z + d.getStepZ() * 80)) n++;
        return n >= 3;
    }

    private boolean sand(int x, int z) { return w.t.scan(x, w.t.sea + 8, z).is(net.neoforged.neoforge.common.Tags.Biomes.IS_DESERT); }

    /** {nota, cota}: desnivel y rugosidad en una malla de 7x7 sobre el recinto, y que los taludes de alrededor lleguen al terreno sin cortarse. */
    private double[] land(Struct s, int x, int z, Direction f) {
        boolean swap = f.getAxis() == Direction.Axis.X, big = s.hw > 100;
        int a = swap ? s.hd : s.hw, b = swap ? s.hw : s.hd, lo = 999, hi = -999, wet = 0, sea = w.t.sea, most = drop(s);
        double sum = 0, dev = 0;
        int ni = a > 2 * b ? 15 : 7, nj = b > 2 * a ? 15 : 7, n = ni * nj; // el doble de puntos a lo largo en las muy alargadas
        int[] h = new int[n];
        for (int k = 0; k < n; k++) {
            int y = h[k] = w.t.near(x + (k % ni - ni / 2) * a / (ni / 2), z + (k / ni - nj / 2) * b / (nj / 2));
            lo = Math.min(lo, y); hi = Math.max(hi, y); sum += y;
            if (y < sea && ++wet > (n > 49 ? 20 : big ? 11 : 5) || hi - lo > most || lo < sea - (big ? 14 : 7)) return null;
        }
        int g = (int) Math.max(sea + 1, Math.round(sum / n)), over = 0;
        if (hi - g > most * .6) return null; // nada de vaciar montes
        if (s == Struct.INVERTED_CITY && g > w.t.roof - 200) return null; // sobre un monte no cabría colgada
        for (int y : h) dev += Math.abs(y - sum / n) / n;
        for (int q = 1; q <= 2; q++) {
            int e = apronOf(s) * q / 2 - 2;
            for (int k = 0; k < 24; k++) {
                int i = k % 6, side = k / 6, u = (i - 3) * (a + e) / 3, v = (i - 3) * (b + e) / 3;
                int y = side == 0 ? w.t.near(x + u, z - b - e) : side == 1 ? w.t.near(x + a + e, z + v) : side == 2 ? w.t.near(x - u, z + b + e) : w.t.near(x - a - e, z - v);
                double gone = Math.abs(Math.max(y, sea - 3) - g) - fallOf(s, e);
                if (gone > 5 && ++over > 1 || gone > 12) return null;
            }
        }
        return new double[]{(hi - lo) * .5 + dev * 3 + wet + over * 4, g};
    }

    /** Todo agua, honda pero sin pasarse. La estatua, además, mejor con tierra a la vista. */
    private double[] sea(Struct s, int x, int z) {
        double sum = 0;
        for (int i = 0; i < 25; i++) { int k = i * 6 % 25, y = w.t.near(x + (k % 5 - 2) * (s.hw + 12) / 2, z + (k / 5 - 2) * (s.hd + 12) / 2); if (y > w.t.sea - 7) return null; sum += w.t.sea - y; } // salteadas: así la orilla se descubre antes
        if (s.hw > 60) for (int i = 0; i < 81; i++) { int k = i * 20 % 81; if (w.t.near(x + (k % 9 - 4) * (s.hw + 12) / 4, z + (k / 9 - 4) * (s.hd + 12) / 4) > w.t.sea - 7) return null; } // en las grandes cabe un islote entre dos puntos
        double n = 100 - Math.min(s == Struct.LIBERTY ? 14 : 30, sum / 25);
        if (s == Struct.LIBERTY) {
            int land = 9;
            for (int k = 0; k < 16; k++) { double a = k * Math.PI / 4, r = k < 8 ? 190 : 330; if (w.t.near((int) (x + Math.cos(a) * r), (int) (z + Math.sin(a) * r)) >= w.t.sea) { land = k / 8; break; } }
            n -= land == 9 ? 0 : 20 - land * 6;
        }
        return new double[]{n, w.t.sea};
    }

    /** Fondo hondo y bastante llano. La cota es la del suelo de la base: unos 9 sobre el fondo y con 26 de agua encima, para que las torretas no asomen. */
    private double[] deep(Struct s, int x, int z) {
        int hi = -999, sea = w.t.sea;
        double sum = 0;
        for (int i = 0; i < 49; i++) {
            int k = i * 18 % 49, y = w.t.near(x + (k % 7 - 3) * (s.hw + 6) / 3, z + (k / 7 - 3) * (s.hd + 6) / 3);
            if (y > sea - 21) return null;
            hi = Math.max(hi, y); sum += y;
        }
        double mean = sum / 49;
        int g = Math.min(sea - 26, (int) Math.round(mean) + 9);
        if (hi > g + 5) return null; // SeaBaseGen draga lo que estorbe
        return new double[]{hi - mean + Math.max(0, 9 - (g - mean)) * 2, g};
    }

    /** Lo peor que puede encajar una ciudad costera en su orilla; con ROUGH aún merece la pena correrla. */
    private static final double FAIR = 24, ROUGH = 70;

    /** Ciudad costera: agua navegable delante, la orilla hacia el centro y tierra detrás, que puede subir poco. {nota, cota}; null si pasa del tope. */
    private double[] coast(Struct s, int x, int z, Direction f, double limit) {
        Direction q = f.getClockWise();
        int sea = w.t.sea;
        double bad = 0;
        for (int j = 3; j >= -3; j--) for (int i = -2; i <= 2; i++) { // j > 0, hacia el mar
            int a = i * s.hw / 2, b = j * s.hd / 3, y = w.t.near(x + q.getStepX() * a + f.getStepX() * b, z + q.getStepZ() * a + f.getStepZ() * b);
            if (j > 0) { if (y > sea - 3) bad += (j == 1 ? 1 : 3) + Math.max(0, y - sea - 10) * .1; }
            else if (y < sea) bad += j == 0 ? .5 : 3;
            else bad += Math.max(0, y - sea - 10 + j * 5) * .2;
            if (bad > limit) return null;
        }
        return new double[]{bad, sea + 1};
    }

    /** Cota de la entrada de la ciudad costera, por detrás: la del terreno, sin pasarse de lo que sus calles pueden subir. */
    private int door(Spot p) {
        double y = 0;
        for (int k = 0; k < 9; k++) { int[] a = p.world(HARBOR_GATE + (k % 3 - 1) * 14, p.D + (k / 3 - 1) * 14); y += w.t.at(a[0], a[1]) / 9; }
        return Math.max(p.g + 2, Math.min(p.g + 10, (int) Math.round(y)));
    }

    /** ¿Lejos de carreteras, centrales y estructuras superiores? Puede planear carreteras. */
    private boolean clear(Spot p) {
        if (p.type.place == Struct.Place.STRAIT) return true; // se decide con las carreteras: todo lo demás se aparta de él
        if (p.type.place == Struct.Place.UNDER) return below(p);
        int m = Math.max(p.type.hw, p.type.hd), more = p.apron() - 32;
        boolean harbor = p.type == Struct.HARBOR;
        int n = harbor ? 2 : 0, r = harbor ? p.type.hd + 20 : m; // el puerto es tan alargado que se mira por tramos, no con un círculo de su largo
        for (int k = -n; k <= n; k++) {
            int[] c = n == 0 ? new int[]{p.x, p.z} : harbor ? p.world(p.W / 2 - p.off + k * (p.type.hw - p.type.hd) / n, p.D / 2) : p.world(p.W / 2, p.D / 2 + k * p.type.hd / n);
            if (w.plants.near(c[0], c[1], r + 70 + more)) return false;
            // lo que va al mar deja libre el fondeadero de los puertos, y el puerto se aparta de los puentes
            int fleet = p.type.place == Struct.Place.SEA ? 220 : 0;
            for (Struct o : TYPES) if ((o.ordinal() < p.type.ordinal() || o == Struct.GOLDEN_GATE) && nearSpot(o, c[0], c[1], r + 60 + (o == Struct.HARBOR ? fleet : harbor && o == Struct.GOLDEN_GATE ? 220 : 0)) != null) return false;
        }
        for (Road o : w.mainRoads(p.x, p.z, m + 40 + more)) {
            for (int i = 0; i < o.n; i += 4) if (p.dist(o.x[i], o.z[i]) < 26 + more) return false;
            for (Lot l : o.lots) if (p.dist((l.x0 + l.x1) / 2., (l.z0 + l.z1) / 2.) < 40 + more) return false;
        }
        Cable c = w.cableNear(p.x, p.z);
        if (c != null) for (int[] q : c.p) if (p.dist(q[0], q[1]) < 30) return false;
        return true;
    }

    /** Las de bajo tierra: solo estorba lo que pise su entrada, que está en el centro, y lo que también baje. */
    private boolean below(Spot p) {
        int m = Math.max(p.type.hw, p.type.hd);
        if (w.plants.near(p.x, p.z, m + 40)) return false;
        for (Struct o : TYPES) if ((o.ordinal() < p.type.ordinal() || o == Struct.GOLDEN_GATE) && nearSpot(o, p.x, p.z, m + 30) != null) return false;
        for (Road o : w.mainRoads(p.x, p.z, 60)) {
            for (int i = 0; i < o.n; i += 4) if (Math.hypot(p.x - o.x[i], p.z - o.z[i]) < Under.MOUTH + 14) return false;
            for (Lot l : o.lots) if (Math.hypot(p.x - (l.x0 + l.x1) / 2., p.z - (l.z0 + l.z1) / 2.) < Under.MOUTH + 26) return false;
        }
        Cable c = w.cableNear(p.x, p.z);
        if (c != null) for (int[] q : c.p) if (Math.hypot(p.x - q[0], p.z - q[1]) < Under.MOUTH + 14) return false;
        return true;
    }

    /* ---------- consulta ---------- */

    private interface Take { boolean take(Memo<Spot> spots, Memo<Spot> all, long key); }

    private void cells(Struct s, int x, int z, int m, Take f) {
        if (s.odds() == 0) return;
        int g = s.gap(), q = Math.max(s.hw, s.hd) + m;
        if (s.place == Struct.Place.STRAIT) { Strait.pairs(w.spacing, x, z, q, k -> f.take(spots.get(s), all.get(s), k)); return; }
        for (int j = Math.floorDiv(z - q, g); j <= Math.floorDiv(z + q, g); j++) for (int i = Math.floorDiv(x - q, g); i <= Math.floorDiv(x + q, g); i++) if (f.take(spots.get(s), all.get(s), Memo.key(i, j))) return;
    }

    private Spot nearSpot(Struct s, int x, int z, int m) {
        Spot[] r = {null};
        cells(s, x, z, m, (a, b, k) -> { Spot p = a.get(k); return p != null && (r[0] = p.reach(x, z, m)) != null; });
        return r[0];
    }

    /** El sitio elegido en esa celda, con sus suplentes; null si no hay. No planea nada. */
    Spot first(Struct s, int gx, int gz) { return s.odds() == 0 ? null : s == Struct.REFINERY ? plant(first(Struct.HARBOR, gx, gz)) : spots.get(s).get(Memo.key(gx, gz)); }

    /** El sitio elegido y todos sus suplentes: dónde puede acabar la estructura de esa celda. No planea nada. */
    List<Spot> options(Struct s, int gx, int gz) {
        List<Spot> l = new ArrayList<>();
        for (Spot p = s.odds() == 0 ? null : first(s == Struct.REFINERY ? Struct.HARBOR : s, gx, gz); p != null; p = p.alt) { Spot o = s == Struct.REFINERY ? plant(p) : p; if (o != null) l.add(o); }
        return l;
    }

    /** La refinería no tiene sitio propio: va en el recinto del puerto de su celda. Null sin el modelo. */
    private static Spot plant(Spot h) { return h == null || !Blueprints.has("refinery_v3") ? null : new Spot(h, h.world(1 - OIL, PLANT_V)); }

    /** Todos los sitios elegidos a menos de m, con sus suplentes. No planea nada. */
    List<Spot> sites(int x, int z, int m) {
        List<Spot> l = new ArrayList<>();
        for (Struct s : TYPES) cells(s, x, z, m, (a, b, k) -> { for (Spot p = a.get(k); p != null; p = p.alt) if (p.dist(x, z) <= m * 1.5) l.add(p); return false; });
        return l;
    }

    /** ¿Hay un puente gigante a menos de m? Para que lo eviten las centrales, que van por delante de las demás estructuras. */
    boolean gateNear(int x, int z, int m) { return nearSpot(Struct.GOLDEN_GATE, x, z, m) != null; }

    /** ¿Hay alguna a menos de m? Barato: solo mira los sitios elegidos. Para que la eviten las estructuras inferiores. */
    public boolean near(int x, int z, int m) { for (Struct s : TYPES) if (nearSpot(s, x, z, m) != null) return true; return false; }

    /** Como near, para el hilo del servidor y solo con las que están en tierra: contesta con lo ya situado y encarga lo demás. */
    boolean known(int x, int z, int m) {
        boolean[] r = {false};
        for (Struct s : TYPES) if (!r[0] && s.place != Struct.Place.SEA) cells(s, x, z, m, (a, b, k) -> {
            if (!a.ready(k)) { w.ask(a, k); return false; }
            Spot p = b.ready(k) ? b.peek(k) : a.peek(k);
            return r[0] |= p != null && p.dist(x, z) <= m;
        });
        return r[0];
    }

    /** ¿Hay cerca un pozo sin fondo o algo excavado? Lo que se generase bajo tierra a su alrededor quedaría colgando dentro. */
    public boolean pit(int x, int z) {
        if (nearSpot(Struct.ABYSS, x, z, 90) != null || nearSpot(Struct.INVERTED_CITY, x, z, 40) != null) return true;
        for (Struct s : TYPES) if (s.place == Struct.Place.UNDER && nearSpot(s, x, z, 60) != null) return true;
        return false;
    }

    /** La confirmada de ese tipo a menos de m, o null. Puede planear carreteras: fuera del hilo del servidor. */
    public Spot touching(Struct s, int x, int z, int m) {
        Spot[] r = {null};
        cells(s, x, z, m, (a, b, k) -> { Spot p = a.get(k); if (p == null || p.reach(x, z, m) == null || (p = b.get(k)) == null || p.dist(x, z) > m) return false; r[0] = p; return true; });
        return r[0];
    }

    /** Las confirmadas a menos de m. Puede planear carreteras: fuera del hilo del servidor. */
    public List<Spot> touching(int x, int z, int m) {
        List<Spot> l = null;
        for (Struct s : TYPES) {
            Spot r = touching(s, x, z, m);
            if (r != null) { if (l == null) l = new ArrayList<>(1); l.add(r); }
        }
        return l == null ? List.of() : l;
    }

    /** Para el hilo del servidor: la de ese tipo a menos de m, solo si ya está calculada; si no, la encarga. */
    public Spot ready(Struct s, int x, int z, int m) {
        Spot[] r = {null};
        cells(s, x, z, m, (a, b, k) -> {
            if (!a.ready(k)) return false; // si hay jugador, el chunk ya se generó y el sitio se sabe; tras reiniciar lo encarga warm
            Spot p = a.peek(k);
            if (p == null || p.reach(x, z, m) == null) return false;
            if (b.ready(k)) { p = b.peek(k); if (p == null || p.dist(x, z) > m) return false; r[0] = p; return true; }
            if (asked.add(p)) net.minecraft.Util.backgroundExecutor().execute(() -> { try { b.get(k); } catch (Throwable e) { FallenCities.LOG.warn("[FallenCities] no se pudo situar {}", s.key, e); } });
            return false;
        });
        return r[0];
    }

    private final java.util.Set<Long> warmed = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Tras reiniciar el servidor nada está calculado: lo encarga una vez por zona de 512 bloques. Se puede llamar desde el hilo del servidor. */
    public void warm(int x, int z) {
        if (!warmed.add(Memo.key(x >> 9, z >> 9))) return;
        net.minecraft.Util.backgroundExecutor().execute(() -> { try { touching(x, z, 700); } catch (Throwable e) { FallenCities.LOG.warn("[FallenCities] no se pudieron situar las estructuras", e); } });
    }

    /** La de esa celda, o null. Fuera del hilo del servidor. */
    public Spot at(Struct s, int gx, int gz) { return s.odds() == 0 ? null : s == Struct.REFINERY ? plant(at(Struct.HARBOR, gx, gz)) : all.get(s).get(Memo.key(gx, gz)); }

    /** La más cercana de ese tipo. Tarda: fuera del hilo del servidor. */
    public Spot nearest(Struct s, int x, int z, int rings) {
        if (s == Struct.REFINERY) return s.on() ? nearest(Struct.HARBOR, x, z, rings) : null; // cada puerto tiene la suya
        if (s.odds() == 0) return null;
        Memo<Spot> a = spots.get(s), b = all.get(s);
        if (s.place == Struct.Place.STRAIT) return Strait.nearest(w.spacing, x, z, rings, b::get);
        return Bunkers.nearest(x, z, rings, s.gap(), k -> { Spot p = a.get(k); return p == null ? Double.NaN : Math.hypot(x - p.x, z - p.z); }, b::get, p -> Math.hypot(x - p.x, z - p.z));
    }
}
