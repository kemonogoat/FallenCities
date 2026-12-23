package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.build.Pit;
import com.fallencities.build.Theme;
import com.fallencities.util.Memo;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Mina a cielo abierto de un pueblo: un cráter cuyo suelo baja en espiral, a la vez terraza y rampa. */
public final class Quarry {
    /** Lo que se allana y se funde con el monte alrededor del borde. */
    public static final int APRON = 60;
    /** Lo que puede alejarse del pueblo, además de su propio tamaño. */
    private static final int WAY = 140;
    /** (x,z) = centro, g = altura del borde, R = radio del borde, turns = vueltas, bench = bloques que baja cada una. */
    public final int x, z, g, R, turns, bench;
    /** Ancho de cada vuelta. */
    public final double lane;
    /** Lado por el que llega el camino del pueblo; la rampa empieza ahí. */
    public final Direction gate;
    /** Sentido de la espiral. */
    public final int spin;
    public final long seed;
    public final Theme theme;
    public final Road track;
    private volatile List<Pit.Item> items;

    private Quarry(int x, int z, int g, int[] size, Direction gate, int spin, long seed, Theme theme, Road track) {
        this.x = x; this.z = z; this.g = g; R = size[0]; turns = size[1]; bench = size[2]; lane = size[3] / 2.0;
        this.gate = gate; this.spin = spin; this.seed = seed; this.theme = theme; this.track = track;
    }

    /** Radio, vueltas, desnivel por vuelta y ancho de la vuelta en medios bloques. */
    private static final int[][] SIZES = {{54, 6, 8, 14}, {48, 5, 9, 14}, {42, 5, 8, 13}, {35, 4, 8, 13}, {31, 4, 8, 12}};

    public int depth() { return turns * bench; }

    /** Distancia al centro con el contorno ya irregular. */
    public double rim(int px, int pz) {
        double dx = px - x, dz = pz - z, d = Math.hypot(dx, dz);
        if (d < 1) return d;
        // redondo hacia la entrada, para que camino y casetas siempre queden fuera
        double wide = 1 + (Noise.n2(seed ^ 0x11, dx / d * 1.6 + 7, dz / d * 1.6 + 7) - .5) * .2 * (1 - Math.max(0, (dx * gate.getStepX() + dz * gate.getStepZ()) / d));
        return d * wide + (Noise.fbm(seed ^ 0x12, px / 9.0, pz / 9.0) - .5) * Math.min(2.4, d / 8);
    }

    /** Parte de vuelta recorrida desde la entrada, en [0,1). */
    public double turn(int px, int pz) {
        double a = Math.atan2(pz - z, px - x) - Math.atan2(gate.getStepZ(), gate.getStepX());
        a = a * spin / (2 * Math.PI);
        return a - Math.floor(a);
    }

    /** Vueltas bajadas en esa columna: menos de 0 en el borde, turns en el fondo. */
    public double down(double rim, double turn) { return Math.min(turns, Math.floor((R - rim) / lane - turn) + turn); }

    /** Lo mismo como altura en medios bloques (2*y = cara de bloque entero). */
    public int floor2(double down) { return down < 0 ? 2 * g : (int) Math.round(2 * (g - bench * down)); }

    /** Hasta qué radio es llano el borde: más ancho junto a la entrada, donde están las casetas. */
    public double yard(int px, int pz) { double d = Math.max(1, Math.hypot(px - x, pz - z)); return R + 6 + 13 * Math.max(0, Math.min(1, ((px - x) * gate.getStepX() + (pz - z) * gate.getStepZ()) / d * 1.6 - .1)); }

    /** Casetas, máquinas y galería, ya giradas y en su sitio. */
    public List<Pit.Item> items() {
        List<Pit.Item> l = items;
        if (l == null) items = l = Pit.items(this);
        return l;
    }

    /** En el borde, junto al camino, mirando al cráter. */
    public BlockPos arrival() { return new BlockPos(x + gate.getStepX() * (R + 9), g + 1, z + gate.getStepZ() * (R + 9)); }

    public int yaw() { return (int) gate.getOpposite().toYRot(); }

    /* ---------- dónde ---------- */

    private record Try(int x, int z, int[] size, Direction gate, double v) {}

    /** Una mina como mucho por pueblo, donde quepa. Solo mira el terreno hasta tener candidatos; después, el pueblo y sus carreteras. */
    private static boolean lucky(Site s) { return com.fallencities.Struct.MINE.on() && new Rand(s.seed() ^ 0x417D).chance(FCConfig.MINE_CHANCE.get()); }

    /** Por qué se han descartado sitios: terreno, altura, vía, carretera, sin salida del pueblo, camino con puente. Para las órdenes de prueba. */
    public static final java.util.concurrent.atomic.AtomicIntegerArray WHY = new java.util.concurrent.atomic.AtomicIntegerArray(6);

    private static Quarry find(WorldPlan w, Site s) {
        if (!lucky(s)) return null;
        Rand r = new Rand(s.seed() ^ 0x417E);
        List<Try> l = new ArrayList<>();
        for (int c = 0; c < 160; c++) {
            int[] z = SIZES[Math.min(SIZES.length - 1, c / 32)];
            Direction d = Direction.from2DDataValue(r.i(4)), side = r.pick(d.getClockWise(), d.getCounterClockWise());
            // a un lado de la avenida central, que es por donde salen las carreteras largas
            int off = r.i(z[0] + 44, Math.max(z[0] + 60, s.R())), out = (int) (s.R() * 1.05) + 40 + z[0] + r.i(0, WAY);
            int x = s.cx() + d.getStepX() * out + side.getStepX() * off, y = s.cz() + d.getStepZ() * out + side.getStepZ() * off;
            double v = rough(w.t, x, y, z[0]);
            if (v < 21) l.add(new Try(x, y, z, d.getOpposite(), v + c / 32 * 2.5));
        }
        l.sort(Comparator.comparingDouble(Try::v));
        if (l.isEmpty()) { WHY.incrementAndGet(0); return null; }
        City city = w.cityAt(s);
        for (Try o : l.subList(0, Math.min(40, l.size()))) {
            int R = o.size[0], g = level(w.t, city, o.x, o.z, R);
            int no = g < w.t.sea + 4 || g - o.size[1] * o.size[2] < -48 ? 1 : w.railBlocks(o.x, o.z, R + 40) || w.plants.near(o.x, o.z, R + APRON + 60) || w.dams.near(o.x, o.z, R + APRON + 40) != null || w.landmarks.near(o.x, o.z, R + APRON + 40) ? 2 : free(w, o) ? 0 : 3;
            if (no > 0) { WHY.incrementAndGet(no); continue; }
            Direction in = o.gate; // del cráter hacia el pueblo
            int tx = o.x + in.getStepX() * (R + 7), tz = o.z + in.getStepZ() * (R + 7);
            int[] from = city.exit(-in.getStepX(), -in.getStepZ(), tx, tz);
            if (from == null) { WHY.incrementAndGet(4); continue; }
            Road t = Road.spur(w.t, city, from, new int[]{tx, tz, g, in.getStepX(), in.getStepZ()}, r.next());
            boolean ok = true;
            for (int i = 0; i < t.n && ok; i++) ok = t.mode[i] == City.ROAD;
            if (!ok) { WHY.incrementAndGet(5); continue; }
            for (int i = 24; i < t.n; i++) t.quality[i] = (byte) (i < 40 ? 2 : 3);
            return new Quarry(o.x, o.z, g, o.size, in, r.pick(-1, 1), r.next(), Terrain.theme(w.t.biome(o.x, g, o.z)), t);
        }
        return null;
    }

    /** Desnivel del sitio; muy alto si hay agua. */
    private static double rough(Terrain t, int x, int z, int R) {
        int lo = t.near(x, z), hi = lo;
        if (lo < t.sea + 2) return 99;
        for (int k = 0; k < 40; k++) {
            double a = k * Math.PI / 8 + k / 16 * .2, q = R * (k < 16 ? 1.05 : k < 32 ? 1.5 : .55);
            int y = t.near(x + (int) (Math.cos(a) * q), z + (int) (Math.sin(a) * q));
            if (y < t.sea + 1) return 99;
            lo = Math.min(lo, y); hi = Math.max(hi, y);
        }
        return hi - lo;
    }

    /** Altura mediana del borde, con lo que el pueblo haya movido el terreno. */
    private static int level(Terrain t, City c, int x, int z, int R) {
        double[] h = new double[24];
        for (int k = 0; k < 24; k++) { double a = k * Math.PI / 12; int px = x + (int) (Math.cos(a) * (R + 4)), pz = z + (int) (Math.sin(a) * (R + 4)); h[k] = t.at(px, pz) + c.shift(px, pz); }
        Arrays.sort(h);
        return (int) Math.round(h[11]);
    }

    private static boolean free(WorldPlan w, Try o) {
        int R = o.size[0];
        for (Road q : w.mainRoads(o.x, o.z, R + APRON)) {
            for (int i = 0; i < q.n; i += 4) if (Math.hypot(q.x[i] - o.x, q.z[i] - o.z) < R + 42) return false;
            for (Lot l : q.lots) if (Math.abs((l.x0 + l.x1) / 2 - o.x) < R + 50 && Math.abs((l.z0 + l.z1) / 2 - o.z) < R + 50) return false;
        }
        return true;
    }

    /** Todas las minas del mundo, una por celda de ciudad. */
    public static final class Map {
        private final WorldPlan w;
        private final Memo<Quarry> all;

        Map(WorldPlan w) { this.w = w; all = new Memo<>(k -> { Site s = w.siteAt(Memo.a(k), Memo.b(k)); return s == null || s.mega() ? null : find(w, s); }); }

        /** Lo más lejos del centro de su pueblo que puede llegar una mina. */
        private static int far(Site s) { return (int) (s.R() * 1.05) + 40 + 54 * 2 + WAY + APRON; }

        /** Minas cuyo borde está a m bloques o menos. Casi siempre se resuelve comparando distancias. */
        public List<Quarry> near(int x, int z, int m) { return near(x, z, m, 0); }

        /** Minas cuyo camino puede pasar a menos de m: el camino queda siempre entre la mina y su pueblo. */
        List<Quarry> tracks(int x, int z, int m) { return near(x, z, m, 260); }

        private List<Quarry> near(int x, int z, int m, int way) {
            List<Quarry> l = null;
            int a = w.spacing, gx = Math.floorDiv(x, a), gz = Math.floorDiv(z, a);
            for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
                Site s = w.siteAt(gx + i, gz + j);
                if (s == null || s.mega() || Math.max(Math.abs(x - s.cx()), Math.abs(z - s.cz())) > far(s) + m) continue;
                Quarry q = all.get(Memo.key(gx + i, gz + j));
                if (q != null && Math.max(Math.abs(x - q.x), Math.abs(z - q.z)) <= q.R + APRON + 12 + m + way) { if (l == null) l = new ArrayList<>(1); l.add(q); }
            }
            return l == null ? List.of() : l;
        }

        /** Ni aldeas encima ni galerías de otras estructuras asomando por las paredes. */
        boolean keepsOut(int x, int z) { return !near(x, z, 60).isEmpty(); }

        public Quarry nearest(int x, int z, int rings) {
            return Bunkers.nearest(x, z, rings, w.spacing, k -> { Site s = w.siteAt(Memo.a(k), Memo.b(k)); return s == null || s.mega() || !lucky(s) ? Double.NaN : Math.hypot(x - s.cx(), z - s.cz()); }, all::get, q -> Math.hypot(x - q.x, z - q.z));
        }
    }
}
