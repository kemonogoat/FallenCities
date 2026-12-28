package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.FallenCities;
import com.fallencities.Struct;
import com.fallencities.build.Chernobyl;
import com.fallencities.build.Nuclear;
import com.fallencities.build.Theme;
import com.fallencities.build.Vox;
import com.fallencities.util.Memo;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Centrales nucleares abandonadas: alguna metrópolis tiene la suya, a unos cientos de bloques de sus afueras. */
public final class Plants {
    /** Lo que se suaviza alrededor del recinto, como mucho. */
    public static final int APRON = 48;
    /** Desde cuántos bloques del recinto se nota la radiación de una gigante. */
    public static final int REACH = 120;
    private static final int HALF = Chernobyl.S / 2, OUT = 190, FAR = 820, NODE = 10;
    private final WorldPlan w;
    private final Memo<Plant> spots = new Memo<>(k -> spot(Memo.a(k), Memo.b(k))), plants = new Memo<>(k -> { Plant p = this.spots.get(k); return p != null && (p.giant || clear(p)) ? p : null; });
    private final java.util.Set<Long> asked = java.util.concurrent.ConcurrentHashMap.newKeySet();

    Plants(WorldPlan w) { this.w = w; }

    /** Punto del que sale el tendido: lo alto del pórtico de la subestación. dir = hacia la ciudad; delante hay 16 bloques libres dentro del llano. */
    public record Outlet(BlockPos pos, int ground, Direction dir, int width) {}

    /** Bola contaminada. hot = radio en el que además envenena; core = radio en el que mata, solo en las gigantes. */
    public record Zone(double x, double y, double z, double r, double hot, double core) {}

    /** Edificio de la central, ya girado y en su sitio. Se construye la primera vez que un chunk lo toca. */
    public final class Part {
        public final Nuclear.Part p;
        public final int x0, z0, x1, z1;
        private final Plant o;
        private SoftReference<Vox> vox;

        private Part(Plant o, Nuclear.Part p) {
            this.o = o; this.p = p;
            int[] a = o.world(p.x(), p.z()), b = o.world(p.x() + p.w() - 1, p.z() + p.d() - 1);
            x0 = Math.min(a[0], b[0]); z0 = Math.min(a[1], b[1]); x1 = Math.max(a[0], b[0]); z1 = Math.max(a[1], b[1]);
        }

        public synchronized Vox vox() {
            Vox v = vox == null ? null : vox.get();
            if (v == null) vox = new SoftReference<>(v = (o.giant ? Chernobyl.make(p, Rand.hash(o.seed, p.x(), p.z()), o.seed, o.theme) : Nuclear.make(p, Rand.hash(o.seed, p.x(), p.z()), o.theme)).facing(o.front));
            return v;
        }
    }

    public final class Plant {
        public final boolean giant;
        /** Lado del recinto, su esquina noroeste, cota del suelo y lado que mira a la ciudad. */
        public final int size, x0, z0, g;
        public final Site site;
        public final Direction front;
        public final long seed;
        public final Theme theme;
        public final List<Part> parts = new ArrayList<>();
        public final List<Zone> zones = new ArrayList<>();
        public final Outlet outlet;
        /** Camino de acceso: de la puerta (ax,az) al borde de la ciudad (bx,bz). */
        private final double ax, az, ux, uz, len;
        /** Rasante de la carretera de Chernóbil cada {@link #NODE} bloques; NaN donde la cruza otra carretera y no se toca el terreno. */
        private volatile double[] grade;

        private Plant(boolean giant, Site s, int x, int z, int g, Direction front, long seed, Theme theme) {
            this.giant = giant; size = giant ? Chernobyl.S : Nuclear.S;
            site = s; x0 = x - size / 2; z0 = z - size / 2; this.g = g; this.front = front; this.seed = seed; this.theme = theme;
            for (Nuclear.Part p : giant ? Chernobyl.parts() : Nuclear.parts(new Rand(seed))) {
                parts.add(new Part(this, p));
                if (!giant) zone(Nuclear.zone(p));
            }
            int[] o = world(giant ? Chernobyl.OUT_X : Nuclear.OUT_X, Nuclear.OUT_Z), a = world(gate(), -20);
            outlet = new Outlet(new BlockPos(o[0], g + Nuclear.OUT_Y, o[1]), g, front, Nuclear.OUT_W);
            ax = a[0]; az = a[1];
            double dx = s.cx() - ax, dz = s.cz() - az, l = Math.hypot(dx, dz);
            ux = dx / l; uz = dz / l; len = l - s.R() * 1.03;
            if (!giant) return;
            for (double[] q : Chernobyl.zones()) zone(q);
            for (int k = 0; k < 2; k++) { // el bosque rojo: dos rodales calientes junto a la carretera, uno a cada lado
                double u = len * (k == 0 ? .3 : .62), v = (k == (seed & 1) ? 1 : -1) * 30 + bend(u), x1 = ax + ux * u - uz * v, z1 = az + uz * u + ux * v;
                zones.add(new Zone(x1, w.t.near((int) x1, (int) z1) + 1, z1, 42, 17, 0));
            }
        }

        private double bend(double u) { return (Noise.n2(seed ^ 9, u / 70, 0) - .5) * 44 * Math.min(1, Math.min(u, len - u) / 90); }

        /** Altura de la carretera en el eje más cercano al punto; NaN si ahí no se allana. Puede planear la ciudad y sus carreteras. */
        public double road(double x, double z) {
            double u = (x - ax) * ux + (z - az) * uz;
            if (u <= 0) return g;
            double[] q = grade;
            if (q == null) grade = q = survey();
            int k = Math.min(q.length - 2, (int) (u / NODE));
            double f = Math.min(1, u / NODE - k);
            return q[k] * (1 - f) + q[k + 1] * f;
        }

        private double[] survey() {
            int n = Math.max(2, (int) Math.ceil(len / NODE) + 1);
            double[] h = new double[n], y = new double[n];
            boolean[] cut = new boolean[n];
            City c = w.cityAt(site);
            List<Road> roads = w.mainRoads((int) (ax + ux * len / 2), (int) (az + uz * len / 2), (int) (len / 2) + 60);
            for (int i = 0; i < n; i++) {
                double u = Math.min(len, i * NODE), b = bend(u), x = ax + ux * u - uz * b, z = az + uz * u + ux * b;
                h[i] = Math.max(w.t.sea + 1, c == null ? w.t.near((int) x, (int) z) : c.ground((int) x, (int) z));
                for (Road o : roads) for (int k = 0; k < o.n && !cut[i]; k += 4) cut[i] = Math.hypot(o.x[k] - x, o.z[k] - z) < 26;
            }
            for (int i = 0; i < n; i++) { double s = 0; int m = 0; for (int k = Math.max(0, i - 3); k <= Math.min(n - 1, i + 3); k++) { s += h[k]; m++; } y[i] = s / m; }
            y[0] = g; y[n - 1] = h[n - 1];
            for (int i = 1; i < n; i++) y[i] = Math.max(y[i - 1] - 4, Math.min(y[i - 1] + 4, y[i])); // cuatro de cada diez como mucho
            for (int i = n - 2; i > 0; i--) y[i] = Math.max(y[i + 1] - 4, Math.min(y[i + 1] + 4, y[i]));
            for (int i = 0; i < n; i++) if (cut[i]) y[i] = Double.NaN;
            return y;
        }

        private void zone(double[] q) { if (q != null) { int[] c = world((int) q[0], (int) q[2]); zones.add(new Zone(c[0] + .5, g + q[1], c[1] + .5, q[3], q[4], q.length > 5 ? q[5] : 0)); } }

        public int x() { return x0 + size / 2; }
        public int z() { return z0 + size / 2; }

        /** Por dónde entra su carretera: delante de la puerta, un bloque fuera del recinto. */
        public int[] entry() { return world(gate(), -1); }

        /** Eje de la puerta en el plano. */
        private int gate() { return giant ? Chernobyl.GATE : Nuclear.GATE; }

        /** Lo que se suaviza alrededor del recinto. */
        public int apron() { return giant ? APRON : 34; }

        /** Del plano (frente al norte) al mundo. */
        public int[] world(int x, int z) {
            int m = size - 1;
            return switch (front) { case EAST -> new int[]{x0 + m - z, z0 + x}; case SOUTH -> new int[]{x0 + m - x, z0 + m - z}; case WEST -> new int[]{x0 + z, z0 + m - x}; default -> new int[]{x0 + x, z0 + z}; };
        }

        /** Distancia al recinto; 0 dentro. */
        public double dist(double x, double z) { return Math.hypot(Math.max(0, Math.max(x0 - x, x - x0 - size + 1)), Math.max(0, Math.max(z0 - z, z - z0 - size + 1))); }

        /** Distancia a lo que se deja llano: el recinto y, delante, el pasillo de la línea y la llegada. */
        public double flat(double x, double z) {
            int e = 14;
            double a = x0 - (front == Direction.WEST ? e : 0), b = z0 - (front == Direction.NORTH ? e : 0), c = x0 + size - 1 + (front == Direction.EAST ? e : 0), d = z0 + size - 1 + (front == Direction.SOUTH ? e : 0);
            return Math.hypot(Math.max(0, Math.max(a - x, x - c)), Math.max(0, Math.max(b - z, z - d)));
        }

        /** Distancia al eje del camino de acceso, que serpentea un poco. */
        public double lane(double x, double z) {
            double u = (x - ax) * ux + (z - az) * uz;
            if (u < 0) { // de la puerta al primer punto, recto
                int[] q = world(gate(), -2);
                boolean ns = front.getAxis() == Direction.Axis.Z;
                double a = ns ? z : x, lo = Math.min(ns ? q[1] : q[0], ns ? az : ax), hi = Math.max(ns ? q[1] : q[0], ns ? az : ax);
                return Math.hypot(ns ? x - ax : z - az, Math.max(0, Math.max(lo - a, a - hi)));
            }
            if (u > len) return 1e9;
            return Math.abs(-(x - ax) * uz + (z - az) * ux - bend(u)) * .94;
        }

        /** ¿Escribe algo en ese chunk? */
        boolean touches(int cx, int cz) { return dist(cx * 16 + 8, cz * 16 + 8) <= apron() + 26 || lane(cx * 16 + 8, cz * 16 + 8) < (giant ? 28 : 16); }

        /** Dónde aparece quien viaja hasta aquí: en el camino, delante de la puerta. */
        public BlockPos arrival() { int[] a = world(gate(), -6); return new BlockPos(a[0], g + 1, a[1]); }
    }

    /* ---------- elección del sitio ---------- */

    /** Sorteo de la celda, sin mirar el terreno: 0 nada, 1 normal, 2 la de Chernóbil, que acompaña siempre a Prípiat. */
    private int kind(int gx, int gz) {
        if (Pripyat.lucky(w.seed, gx, gz)) return w.mayBeMega(gx, gz) ? 2 : 0;
        return Struct.NUCLEAR.on() && new Rand(Rand.hash(w.seed ^ 0x4E55C, gx, gz)).chance(FCConfig.NUCLEAR.get()) ? 1 : 0;
    }

    private boolean dice(int gx, int gz) { return kind(gx, gz) > 0; }

    private Plant spot(int gx, int gz) {
        int k = kind(gx, gz);
        if (k == 0) return null;
        Site s = w.siteAt(gx, gz);
        if (s == null || !s.mega()) return null;
        return k == 2 ? chernobyl(gx, gz, s) : normal(gx, gz, s);
    }

    /** Relieve, puntos en el agua (de 49) y profundidad que se admiten para la de Chernóbil, de lo mejor a lo que sea. */
    private static final int[][] TIERS = {{40, 7, 9}, {68, 14, 14}, {100, 24, 26}, {150, 34, 40}};

    /**
     * La de Prípiat no puede faltar: puntúa cientos de sitios alrededor de la ciudad y los prueba del mejor al peor hasta dar con uno que no
     * pise carreteras, vías ni teleférico; si ninguno vale, admite más relieve y más agua. Mira carreteras, que van antes que las centrales.
     */
    private Plant chernobyl(int gx, int gz, Site s) {
        int half = HALF, step = 58;
        Rand r = new Rand(Rand.hash(w.seed ^ 0x4E55D, gx, gz));
        long seed = r.next();
        Terrain t = w.t;
        Site[] near = {w.siteAt(gx + 1, gz), w.siteAt(gx - 1, gz), w.siteAt(gx, gz + 1), w.siteAt(gx, gz - 1)};
        record Spot(int x, int z, int g, double v) {}
        List<List<Spot>> by = new ArrayList<>();
        for (int k = 0; k < TIERS.length; k++) by.add(new ArrayList<>());
        for (int c = 0; c < 420; c++) {
            double a = r.d(0, Math.PI * 2), q = s.R() * 1.12 + half * 1.2 + r.d(120, FAR - half * 1.2);
            int x = s.cx() + (int) (Math.cos(a) * q), z = s.cz() + (int) (Math.sin(a) * q), wet = 0;
            double sum = 0, lo = 1e9, hi = -1e9, rough = 0;
            int[] v7 = new int[49];
            for (int k = 0; k < 49 && hi - lo <= 150; k++) { int o = k * 24 % 49, v = t.near(x + (o % 7 - 3) * step, z + (o / 7 - 3) * step); sum += v7[k] = v; lo = Math.min(lo, v); hi = Math.max(hi, v); if (v < t.sea - 1) wet++; }
            int tier = 0;
            while (tier < TIERS.length && (hi - lo > TIERS[tier][0] || wet >= TIERS[tier][1] || lo < t.sea - TIERS[tier][2])) tier++;
            if (tier == TIERS.length) continue;
            for (int v : v7) rough += Math.abs(v - sum / 49) / 49;
            double v = (hi - lo) * .5 + rough * 3 + wet + q * .012;
            for (Site o : near) if (o != null && along(x, z, s, o) < half + 40) v += 12; // por ahí irá la carretera
            by.get(tier).add(new Spot(x, z, Math.max(t.sea + 1, (int) Math.round(sum / 49)), v));
        }
        for (List<Spot> l : by) {
            l.sort(java.util.Comparator.comparingDouble(Spot::v));
            for (Spot o : l) {
                if (w.inCity(o.x, o.z, half + 70) || w.railBlocks(o.x, o.z, half + 40)) continue;
                Plant p = new Plant(true, s, o.x, o.z, o.g, face(s, o.x, o.z), seed, Terrain.theme(t.biome(o.x, o.g, o.z)));
                if (clear(p)) return p;
            }
        }
        FallenCities.LOG.info("[FallenCities] Prípiat ({} {}) se queda sin central: no hay sitio", s.cx(), s.cz());
        return null;
    }

    private static Direction face(Site s, int x, int z) {
        int dx = s.cx() - x, dz = s.cz() - z;
        return Math.abs(dx) > Math.abs(dz) ? dx > 0 ? Direction.EAST : Direction.WEST : dz > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    /** El llano más tranquilo alrededor de la metrópolis de la celda, mejor si hay agua cerca. Solo mira el terreno. */
    private Plant normal(int gx, int gz, Site s) {
        int half = Nuclear.S / 2, step = 30, tall = 34, far = 570;
        Rand r = new Rand(Rand.hash(w.seed ^ 0x4E55D, gx, gz));
        Terrain t = w.t;
        Site[] near = {w.siteAt(gx + 1, gz), w.siteAt(gx - 1, gz), w.siteAt(gx, gz + 1), w.siteAt(gx, gz - 1)};
        double best = 1e9;
        int bx = 0, bz = 0, bg = 0;
        for (int c = 0; c < 170; c++) {
            double a = r.d(0, Math.PI * 2), q = s.R() * 1.12 + half * 1.2 + r.d(OUT, far - half * 1.2);
            int x = s.cx() + (int) (Math.cos(a) * q), z = s.cz() + (int) (Math.sin(a) * q), h = t.near(x, z);
            if (h < t.sea + 1) continue;
            double sum = 0, lo = h, hi = h, rough = 0;
            int n = 0, wet = 0;
            int[] v7 = new int[49];
            // una orilla o una charca se rellenan; un lago o una ladera no valen
            for (int k = 0; k < 49 && hi - lo <= tall && wet < 7 && lo > t.sea - 9; k++) { int o = k * 24 % 49, v = t.near(x + (o % 7 - 3) * step, z + (o / 7 - 3) * step); sum += v7[k] = v; n++; lo = Math.min(lo, v); hi = Math.max(hi, v); if (v < t.sea - 1) wet++; }
            if (n < 49 || hi - lo > tall || wet > 6 || lo < t.sea - 8) continue;
            for (int v : v7) rough += Math.abs(v - sum / 49) / 49;
            boolean water = false;
            for (int k = 0; k < 12 && !water; k++) water = t.near(x + (int) (Math.cos(k * Math.PI / 6) * (half + 82)), z + (int) (Math.sin(k * Math.PI / 6) * (half + 82))) < t.sea - 1;
            double v = (hi - lo) * .5 + rough * 3 + wet + (water ? 0 : 5) + q * .002;
            for (Site o : near) if (o != null && along(x, z, s, o) < half + 40) v += 12; // por ahí irá la carretera
            if (v < best && !w.inCity(x, z, half + 70) && !w.railBlocks(x, z, half + 40)) { best = v; bx = x; bz = z; bg = Math.max(t.sea + 1, (int) Math.round(sum / n)); }
        }
        if (best > 1e8) return null;
        return new Plant(false, s, bx, bz, bg, face(s, bx, bz), r.next(), Terrain.theme(t.biome(bx, bg, bz)));
    }

    private static double along(int x, int z, Site a, Site b) {
        double dx = b.cx() - a.cx(), dz = b.cz() - a.cz(), u = Math.max(0, Math.min(1, ((x - a.cx()) * dx + (z - a.cz()) * dz) / (dx * dx + dz * dz)));
        return Math.hypot(x - a.cx() - dx * u, z - a.cz() - dz * u);
    }

    /** ¿Ninguna carretera ni teleférico pasa por el recinto? Puede planear carreteras. */
    private boolean clear(Plant p) {
        if (w.landmarks.gateNear(p.x(), p.z(), p.size / 2 + 40)) return false; // su calzada no cuenta como carretera aquí abajo
        for (Road o : w.mainRoads(p.x(), p.z(), p.size / 2 + 40)) {
            for (int i = 0; i < o.n; i += 4) if (p.dist(o.x[i], o.z[i]) < 26) return false;
            for (Lot l : o.lots) if (p.dist((l.x0 + l.x1) / 2., (l.z0 + l.z1) / 2.) < 44) return false;
        }
        Cable c = w.cableNear(p.x(), p.z());
        if (c != null) for (int[] q : c.p) if (p.dist(q[0], q[1]) < 30) return false;
        return true;
    }

    /* ---------- consulta ---------- */

    /** La de la metrópolis de esa celda, o null. Puede planear carreteras: fuera del hilo del servidor. */
    public Plant at(int gx, int gz) { return dice(gx, gz) ? plants.get(Memo.key(gx, gz)) : null; }

    /** Como spotAt, pero solo las normales: ni mira dónde cae la de Chernóbil. */
    Plant normalAt(int gx, int gz) { return kind(gx, gz) == 1 ? spots.get(Memo.key(gx, gz)) : null; }

    /** Sitio elegido, sin saber aún si lo pisa una carretera; el de Chernóbil ya es el bueno. */
    public Plant spotAt(int gx, int gz) { return dice(gx, gz) ? spots.get(Memo.key(gx, gz)) : null; }

    private interface Take { boolean take(int i, int j); }

    /** Recorre las celdas cuya central podría llegar a menos de m del punto; se para si take contesta true. */
    private boolean cells(int x, int z, int m, Take f) {
        int s = w.spacing, q = (int) (FCConfig.MAX_RADIUS.get() * 1.12) + FAR + HALF * 2 + m;
        for (int j = Math.floorDiv(z - q, s); j <= Math.floorDiv(z + q, s); j++) for (int i = Math.floorDiv(x - q, s); i <= Math.floorDiv(x + q, s); i++) if (dice(i, j) && f.take(i, j)) return true;
        return false;
    }

    /** ¿Hay una central a menos de m bloques? Barato, para que otras construcciones la eviten: no planea ciudades, y carreteras solo junto a Prípiat. */
    public boolean near(int x, int z, int m) { return cells(x, z, m, (i, j) -> { Plant p = spots.get(Memo.key(i, j)); return p != null && p.dist(x, z) <= m; }); }

    /** Como near, para el hilo del servidor: contesta con lo ya situado y encarga lo demás. */
    boolean known(int x, int z, int m) {
        return cells(x, z, m, (i, j) -> {
            long k = Memo.key(i, j);
            if (!spots.ready(k)) { w.ask(spots, k); return false; }
            Plant p = spots.peek(k);
            return p != null && p.dist(x, z) <= m;
        });
    }

    /** La que escribe en ese chunk, con su camino. */
    public Plant touching(int cx, int cz) {
        Plant[] r = {null};
        cells(cx * 16 + 8, cz * 16 + 8, 16, (i, j) -> { Plant p = spots.get(Memo.key(i, j)); return p != null && p.touches(cx, cz) && (r[0] = plants.get(Memo.key(i, j))) != null; });
        return r[0];
    }

    /** Para el hilo del servidor: la que está a menos de m, solo si ya está calculada; si no, la encarga. */
    public Plant ready(int x, int z, int m) {
        Plant[] r = {null};
        cells(x, z, m, (i, j) -> {
            long k = Memo.key(i, j);
            if (plants.ready(k)) { Plant p = plants.peek(k); if (p == null || p.dist(x, z) > m) return false; r[0] = p; return true; }
            if (spots.ready(k)) { Plant p = spots.peek(k); if (p == null || p.dist(x, z) > m) return false; }
            if (asked.add(k)) net.minecraft.Util.backgroundExecutor().execute(() -> { try { Plant p = spots.get(k); if (p != null && p.dist(x, z) <= 600) plants.get(k); asked.remove(k); } catch (Throwable e) { FallenCities.LOG.warn("[FallenCities] no se pudo situar una central", e); } });
            return false;
        });
        return r[0];
    }

    /** Para el hilo del servidor: la de Chernóbil si el punto está a menos de {@link #REACH} de ella o cerca de su carretera, solo si ya está calculada; {@link #ready} la encarga. */
    public Plant way(int x, int z) {
        Plant[] r = {null};
        cells(x, z, REACH, (i, j) -> { Plant p = kind(i, j) == 2 ? plants.peek(Memo.key(i, j)) : null; return p != null && (p.dist(x, z) <= REACH || p.lane(x, z) < 90) && (r[0] = p) != null; });
        return r[0];
    }

    /** La normal o la gigante más cercana, por anillos de celdas. Tarda: fuera del hilo del servidor. */
    public Plant nearest(boolean giant, int x, int z, int rings) {
        int gx = Math.floorDiv(x, w.spacing), gz = Math.floorDiv(z, w.spacing);
        Plant best = null;
        for (int q = 0; q <= rings; q++) {
            // una central puede salirse casi una celda de la de su ciudad
            if (best != null && best.dist(x, z) <= (q - 2.) * w.spacing) break;
            List<Plant> ring = new ArrayList<>();
            for (int j = -q; j <= q; j++) for (int i = -q; i <= q; i++) if (Math.max(Math.abs(i), Math.abs(j)) == q) { Plant p = giant && kind(gx + i, gz + j) != 2 ? null : spotAt(gx + i, gz + j); if (p != null && p.giant == giant) ring.add(p); }
            for (Plant p : ring) if (best == null || p.dist(x, z) < best.dist(x, z)) { p = at(p.site.gx(), p.site.gz()); if (p != null) best = p; }
        }
        return best;
    }
}
