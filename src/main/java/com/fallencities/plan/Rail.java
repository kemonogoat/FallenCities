package com.fallencities.plan;

import com.fallencities.util.Memo;
import com.fallencities.util.Rand;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackMaterial;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Estación de superficie de una metrópolis: solar, playa de vías, calle de acceso y vía hacia fuera. */
public final class Rail {
    /** Medio ancho de la plataforma. */
    public static final double HW = 3.4;
    /** ¿Hay un mod que traiga trenes de fuera? Entonces la vía llega entera hasta el final. */
    public static final boolean LIVE = net.neoforged.fml.ModList.get().isLoaded("railwaysuntold");
    /** Sin él, hasta qué tramo está bien; el resto se va perdiendo. */
    private static final int GOOD = 6;

    public final Terminal h;
    public final City city;
    public final long seed;
    /** Bloque de suelo de la estación; las vías van encima. */
    public final int level;
    public final Lot lot;
    /** Calle desde la ciudad, o null si no hay por dónde. */
    public final Road street;
    /** Tramos con vía (CELLS si no la corta nada) y tramos enteros. */
    public final int cells, whole;
    /** Altura del bloque de vía en cada nudo. */
    public final int[] y = new int[Terminal.CELLS + 1];
    /** Tramos rectos: {f0, f1, q, y}. */
    public final List<int[]> straight = new ArrayList<>();
    public final List<BezierConnection> curves = new ArrayList<>();
    /** Vías muertas junto a la línea, donde se quedan los trenes abandonados: {f0, f1, q, y}. No se unen a ella. */
    public final List<int[]> stubs = new ArrayList<>();
    /** Pasos a nivel. */
    public final List<Crossing> cross = new ArrayList<>();
    private final Map<Long, Road> crossed = new HashMap<>();
    /** Puntos de los ejes de todas las vías, a medio bloque. */
    private float[] px = new float[512], pz = new float[512], py = new float[512];
    private int n, main;
    private final Terrain terrain;
    /** Tendido eléctrico a un lado de la vía; null si está desactivado o la vía es muy corta. */
    public final PowerLine power;
    private final Map<Long, int[]> bucket = new HashMap<>();

    Rail(WorldPlan w, Terminal h, City c) {
        this.h = h; city = c; seed = Rand.hash(h.site().seed(), 0x7A11, 3);
        Terrain t = terrain = w.t;
        double sum = 0;
        int k = 0;
        for (int f = 0; f <= Terminal.DEPTH; f += 9) for (int q = Terminal.LEFT; q <= Terminal.RIGHT; q += 11, k++) sum += ground(t, f, q);
        level = Math.max(t.sea + 2, (int) Math.round(sum / k));
        int a = h.x(0, Terminal.LEFT), b = h.z(0, Terminal.LEFT), d = h.x(Terminal.DEPTH - 1, Terminal.RIGHT), e = h.z(Terminal.DEPTH - 1, Terminal.RIGHT);
        lot = new Lot(Math.min(a, d), Math.min(b, e), Math.max(a, d), Math.max(b, e), Direction.fromDelta(-h.dx(), 0, -h.dz()), "rail", 1, seed, .5, c.theme, level);
        int[] from = c.exit(h.dx(), h.dz(), h.x(-Terminal.FORE, 0), h.z(-Terminal.FORE, 0));
        street = from == null ? null : Road.spur(t, c, from, new int[]{h.x(-Terminal.FORE, 0), h.z(-Terminal.FORE, 0), level, -h.dx(), -h.dz()}, seed);

        int[] pin = new int[Terminal.CELLS + 1];
        int stop = crossings(w, t, pin);
        stop = Math.min(stop, heights(t, pin, stop));
        cells = stop;
        whole = LIVE ? cells : Math.min(cells, GOOD);
        yard();
        for (int i = 0; i < cells; i++) {
            int f = Terminal.START + i * Terminal.CELL, q0 = h.path()[i], q1 = h.path()[i + 1];
            if (q0 == q1 && y[i] == y[i + 1]) straight.add(new int[]{f, f + Terminal.CELL, q0, y[i]});
            else curve(f, q0, y[i], f + Terminal.CELL, q1, y[i + 1]);
        }
        stubs(w, t);
        index();
        cross(w);
        power = com.fallencities.FCConfig.POWER.get() && cells > 2 ? PowerLine.of(this, w) : null;
    }

    /** Altura del suelo natural, ya desplazado por la ciudad. */
    private double ground(Terrain t, int f, int q) { int x = h.x(f, q), z = h.z(f, q); return Math.max(t.at(x, z) + city.shift(x, z), t.sea); }

    /** Cruces con carreteras: a nivel si la calzada va por el suelo. Devuelve el primer tramo donde no se puede pasar. */
    private int crossings(WorldPlan w, Terrain t, int[] pin) {
        java.util.Set<Road> seen = new java.util.HashSet<>();
        int stop = Terminal.CELLS;
        for (int f = 0; f <= Terminal.END; f += 64) for (Road r : w.highways(h.x(f, 0), h.z(f, 0), 80)) if (seen.add(r)) for (int i = 0; i < r.n; i++) {
            int x = Math.round(r.x[i]), z = Math.round(r.z[i]), g = h.f(x, z), q = h.q(x, z);
            if (g < -12 || g > Terminal.END + 6) continue;
            if (g < Terminal.START) { if (q > Terminal.LEFT - 8 && q < Terminal.RIGHT + 8) stop = 0; continue; } // no debería: la estación evita las avenidas
            int c = Math.min(Terminal.CELLS - 1, (g - Terminal.START) / Terminal.CELL);
            double u = (g - Terminal.START - c * Terminal.CELL) / (double) Terminal.CELL, eje = h.path()[c] + (h.path()[c + 1] - h.path()[c]) * u;
            if (Math.abs(q - eje) > 5) continue;
            int at = Math.floorDiv(r.h2[i], 2) + 1;
            if (r.mode[i] != City.ROAD || pin[c] != 0 && Math.abs(pin[c] - at) > 1) stop = Math.min(stop, c);
            else { pin[c] = at; pin[c + 1] = at; over.set(g); }
        }
        return stop;
    }

    /** Altura de cada nudo: sigue el terreno con pocas cuestas y suaves. Devuelve hasta qué tramo se llega. */
    private int heights(Terrain t, int[] pin, int stop) {
        int lo = level + 1 - 4 * Terminal.CELLS, H = 8 * Terminal.CELLS + 1;
        double[][] c = new double[Terminal.CELLS + 1][H];
        int[][] from = new int[Terminal.CELLS + 1][H];
        for (double[] a : c) java.util.Arrays.fill(a, 1e9);
        c[0][level + 1 - lo] = 0;
        int end = 0;
        for (int i = 0; i < stop; i++) {
            int q0 = h.path()[i], q1 = h.path()[i + 1];
            double[] g = new double[5];
            for (int k = 0; k < 5; k++) g[k] = Math.max(t.sea + 1, ground(t, Terminal.START + i * Terminal.CELL + k * 8, q0 + (q1 - q0) * k / 4)) + 1;
            boolean any = false;
            for (int j = 0; j < H; j++) if (c[i][j] < 1e8) for (int d = q0 == q1 ? -4 : 0; d <= (q0 == q1 ? 4 : 0); d++) {
                int k = j + d;
                if (k < 0 || k >= H || k + lo <= t.sea + 1 || pin[i + 1] != 0 && pin[i + 1] != k + lo || pin[i] != 0 && pin[i + 1] == pin[i] && d != 0) continue;
                double v = d == 0 ? 0 : 3 + Math.abs(d);
                for (int m = 0; m < 5; m++) { double o = j + lo + d * m / 4.0 - g[m]; v += Math.abs(o) * .5 + (o < -9 ? 40 : 0) + (o > 9 ? 3 : 0); }
                any = true;
                if (c[i][j] + v < c[i + 1][k]) { c[i + 1][k] = c[i][j] + v; from[i + 1][k] = j; }
            }
            if (!any) break;
            end = i + 1;
        }
        int k = level + 1 - lo;
        if (end > 0) { k = 0; for (int j = 0; j < H; j++) if (c[end][j] < c[end][k]) k = j; }
        for (int i = end; i >= 0; i--) { y[i] = k + lo; k = from[i][k]; }
        return end;
    }

    /** Las cuatro vías de la estación se juntan en una. */
    private void yard() {
        int g = level + 1, D = Terminal.DEPTH, a = D + 4, b = a + 18;
        for (int q : Terminal.BAYS) straight.add(new int[]{0, a, q, g});
        curve(a, -12, g, b, -4, g);
        curve(a, 12, g, b, 4, g);
        straight.add(new int[]{a, b + 2, -4, g});
        curve(b + 2, -4, g, b + 20, 4, g);
        straight.add(new int[]{a, Terminal.START, Terminal.MAIN, g});
    }

    private void curve(int f0, int q0, int y0, int f1, int q1, int y1) {
        curves.add(bend(new BlockPos(h.x(f0, q0), y0, h.z(f0, q0)), new BlockPos(h.x(f1, q1), y1, h.z(f1, q1)), new Vec3(h.dx(), 0, h.dz()), new Vec3(-h.dx(), 0, -h.dz())));
    }

    /** Curva de Create entre dos bloques de vía. da y db apuntan desde cada bloque hacia la curva. */
    public static BezierConnection bend(BlockPos a, BlockPos b, Vec3 da, Vec3 db) {
        Vec3 up = new Vec3(0, 1, 0);
        return new BezierConnection(Couple.create(a, b), Couple.create(Vec3.atBottomCenterOf(a).add(da.scale(.5)), Vec3.atBottomCenterOf(b).add(db.scale(.5))),
                Couple.create(da, db), Couple.create(up, up), true, false, TrackMaterial.ANDESITE);
    }

    /* ---------- consulta ---------- */

    private void point(double x, double y, double z) {
        if (n == px.length) { px = java.util.Arrays.copyOf(px, n * 2); pz = java.util.Arrays.copyOf(pz, n * 2); py = java.util.Arrays.copyOf(py, n * 2); }
        px[n] = (float) x; py[n] = (float) y; pz[n++] = (float) z;
    }

    /** Lado de la línea por el que va el tendido, visto en q. */
    private int wires() { return Rand.at(seed, 3, 7) < .5 ? 1 : -1; }

    /** Dónde caben vías muertas: junto a tramos rectos y llanos, sobre terreno casi llano, lejos de cruces y de la playa de vías. */
    private void stubs(WorldPlan w, Terrain t) {
        int[] path = h.path();
        List<Road> roads = new ArrayList<>();
        java.util.Set<Road> seen = new java.util.HashSet<>();
        for (int f = 0; f <= Terminal.END; f += 64) for (Road r : w.highways(h.x(f, 0), h.z(f, 0), 80)) if (seen.add(r)) roads.add(r);
        for (int i = 1; i < whole - 1; i++) {
            int n = i;
            while (n < whole - 1 && n - i < 4 && path[n] == path[n + 1] && y[n] == y[n + 1]) n++;
            if (n == i) continue;
            int q = path[i] - 8 * wires(), lo = Terminal.START + i * Terminal.CELL + 4, hi = Terminal.START + n * Terminal.CELL - 4, best = 0, at = 0;
            for (int f = lo, run = 0; f <= hi; f++) {
                boolean ok = true;
                for (int k = -4; k <= 4 && ok; k += 4) { double g = ground(t, f, q + k) + 1; ok = Math.abs(g - y[i]) <= 4 && t.at(h.x(f, q + k), h.z(f, q + k)) + city.shift(h.x(f, q + k), h.z(f, q + k)) >= t.sea; }
                int x = h.x(f, q), z = h.z(f, q);
                if (ok) for (Road r : roads) for (int k = 0; k < r.n && ok; k += 6) ok = Math.abs(r.x[k] - x) > 20 || Math.abs(r.z[k] - z) > 20;
                run = ok ? run + 1 : 0;
                if (run > best) { best = run; at = f - run + 1; }
            }
            Rand r = new Rand(Rand.hash(seed ^ 0x7E4, i, 1));
            if (best < 30 || !r.chance(.75) && !stubs.isEmpty()) { i = n - 1; continue; }
            int len = Math.min(best - 1, r.i(40, 100)), f0 = at + r.i(0, best - 1 - len);
            stubs.add(new int[]{f0, f0 + len, q, y[i]});
            i = n - 1; // el siguiente empieza donde acaba este
        }
    }

    /** Los pasos a nivel, medidos sobre la vía ya trazada. */
    private void cross(WorldPlan w) {
        java.util.Set<Road> seen = new java.util.HashSet<>();
        for (int f = Terminal.START; f <= Terminal.END; f += 64) for (Road r : w.highways(h.x(f, 0), h.z(f, 0), 80)) if (seen.add(r)) for (int i = 0; i < r.n; i += 4) {
            List<int[]> near = new ArrayList<>();
            int a = i;
            for (int k = 0; k < main; k++) if (Math.abs(px[k] - r.x[i]) < 32 && Math.abs(pz[k] - r.z[i]) < 32) near.add(new int[]{Math.round(px[k]), (int) Math.floor(py[k] + .05), Math.round(pz[k])});
            if (near.isEmpty()) continue;
            while (i < r.n && i - a < 200) { i += 8; if (i < r.n) { float x = r.x[i], z = r.z[i]; if (near.stream().noneMatch(p -> Math.abs(p[0] - x) < 48 && Math.abs(p[2] - z) < 48)) break; } }
            near.clear();
            for (int k = 0; k < main; k++) for (int j = a; j < Math.min(r.n, i); j += 16) if (Math.abs(px[k] - r.x[j]) < 48 && Math.abs(pz[k] - r.z[j]) < 48) { near.add(new int[]{Math.round(px[k]), (int) Math.floor(py[k] + .05), Math.round(pz[k])}); break; }
            for (Crossing c : Crossing.find(r, a, Math.min(r.n - 1, i), near, p -> false)) if (c.mode() == Crossing.Mode.LEVEL) { cross.add(c); crossed.put(c.road(), r); }
        }
    }

    public Road road(Crossing c) { return crossed.get(c.road()); }

    /** Pasos a nivel sobre esa carretera. */
    public List<Crossing> cross(Road r) {
        if (cross.isEmpty()) return cross;
        long k = Crossing.key(r);
        return crossed.containsKey(k) ? cross.stream().filter(c -> c.road() == k).toList() : List.of();
    }

    /** Un punto del eje de la línea y hacia dónde va. */
    public interface Point { void at(double x, double y, double z, double dx, double dz); }

    /** Puntos de la línea que pueden tocar ese chunk, por donde circulan trenes: ni la playa de vías, ni los apartaderos, ni lo que se perdió. */
    public void line(int cx, int cz, Point o) {
        int[] b = bucket.get(Memo.key(cx, cz));
        if (b != null) for (int i : b) {
            int f = h.f(Math.round(px[i]), Math.round(pz[i])), k = i + 1 < main && Math.hypot(px[i + 1] - px[i], pz[i + 1] - pz[i]) < 2 ? i + 1 : i - 1;
            if (i >= main || k < 0 || f < Terminal.DEPTH + 4 || f > good()) continue;
            double dx = px[k] - px[i], dz = pz[k] - pz[i], d = Math.hypot(dx, dz);
            if (d > .01 && d < 2) o.at(px[i], py[i], pz[i], dx / d, dz / d);
        }
    }

    private int parked;

    /** ¿Cae donde espera el tren de la vía principal? Asoma de la estación, y hasta que alguien se acerca son bloques: no hay que despejarlos. */
    public boolean parked(double x, double z) {
        if (parked == 0) parked = com.fallencities.build.Depot.STOP + 3 + com.fallencities.Models.length(train());
        int a = (int) Math.round(x), b = (int) Math.round(z);
        return h.f(a, b) < parked && Math.abs(h.q(a, b) - Terminal.MAIN) < 4;
    }

    /** ¿Pisa alguna vía, con el hueco del tren, lo que ocupa ese rectángulo? */
    public boolean on(int x, int z, int w, int d) {
        int[] b = bucket.get(Memo.key(x + w / 2 >> 4, z + d / 2 >> 4));
        if (b != null) for (int i : b) if (px[i] > x - 3.5 && px[i] < x + w + 2.5 && pz[i] > z - 3.5 && pz[i] < z + d + 2.5) return true;
        return false;
    }

    private void index() {
        for (int[] s : straight) for (int f = Math.max(s[0], Terminal.DEPTH); f <= s[1]; f++) point(h.x(f, s[2]), s[3], h.z(f, s[2]));
        for (BezierConnection b : curves) { int m = (int) (b.getLength() * 1.5); for (int i = 0; i <= m; i++) { Vec3 v = b.getPosition(i / (double) m); point(v.x - .5, v.y, v.z - .5); } }
        main = n;
        for (int[] s : stubs) for (int f = s[0]; f <= s[1]; f++) point(h.x(f, s[2]), s[3], h.z(f, s[2]));
        Map<Long, List<Integer>> l = new HashMap<>();
        for (int i = 0; i < n; i++) {
            int cx = Math.round(px[i]) >> 4, cz = Math.round(pz[i]) >> 4;
            for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) l.computeIfAbsent(Memo.key(cx + a, cz + b), k -> new ArrayList<>()).add(i);
        }
        l.forEach((k, v) -> bucket.put(k, v.stream().mapToInt(i -> i).toArray()));
    }

    public void sample(Cols c) {
        int m = Math.floorDiv(c.x0 + Cols.M, 16), o = Math.floorDiv(c.z0 + Cols.M, 16);
        for (int z = c.z0; z < c.z0 + Cols.N; z++) for (int x = c.x0; x < c.x0 + Cols.N; x++) {
            int k = c.i(x, z), f = h.f(x, z), q = h.q(x, z);
            if (lot.has(x, z)) c.set(x, z, Cols.LOT, level * 2, 0, 0, lot);
            else if (c.kind[k] == Cols.NONE && f < 0 && f >= -Terminal.FORE && q >= Terminal.LEFT + 2 && q <= Terminal.RIGHT - 2) c.set(x, z, Cols.PLAZA, level * 2, 0, 0, this);
        }
        int[] b = bucket.get(Memo.key(m, o));
        if (b == null) return;
        double[] best = new double[Cols.N * Cols.N];
        java.util.Arrays.fill(best, HW * HW);
        for (int i : b) {
            int rx = Math.round(px[i]), rz = Math.round(pz[i]);
            for (int z = Math.max(c.z0, rz - 4); z <= Math.min(c.z0 + Cols.N - 1, rz + 4); z++) for (int x = Math.max(c.x0, rx - 4); x <= Math.min(c.x0 + Cols.N - 1, rx + 4); x++) {
                double ex = x - px[i], ez = z - pz[i], d = ex * ex + ez * ez;
                int k = c.i(x, z);
                if (d >= best[k] || c.kind[k] != Cols.NONE && c.ref[k] != this && !(c.kind[k] == Cols.ROAD && c.ref[k] instanceof Road)) continue;
                best[k] = d;
                int h2 = (int) Math.floor(2 * (py[i] - 1) + .01), g = (int) Math.round(city.shift(x, z));
                boolean over = c.kind[k] == Cols.ROAD || (c.aux[k] & 256) != 0 && c.ref[k] == this;
                boolean high = !over && h2 / 2 - terrain.near(x, z) - g > 7;
                c.set(x, z, high ? Cols.TRESTLE : Cols.RAIL, h2, (int) Math.round(Math.sqrt(d) * 10) | (over ? 256 : 0), h.f(x, z), this);
            }
        }
        if (cross.isEmpty()) return;
        Road last = null;
        List<Crossing> l = List.of();
        for (int k = 0; k < c.kind.length; k++) if (c.kind[k] == Cols.ROAD && c.ref[k] instanceof Road r) {
            if (r != last) { last = r; l = cross(r); }
            for (Crossing q : l) c.h2[k] = q.height(c.along[k], c.h2[k]); // la calzada llega a ras
        }
    }

    /** Puntos del eje, uno por bloque; y = altura del balasto. Con la forma que pide PowerLine.along(). */
    public record Route(float[] x, float[] z, double[] y) {}

    /** Recorrido de la vía principal desde la playa hasta donde acaba, para dibujar el tendido a su lado. */
    public Route route() {
        int f0 = Terminal.DEPTH + 8, n = Terminal.START + cells * Terminal.CELL - f0 + 1;
        Route r = new Route(new float[n], new float[n], new double[n]);
        for (int i = 0; i < n; i++) { double[] p = at(f0 + i); r.x[i] = (float) p[0]; r.y[i] = p[1] - 1; r.z[i] = (float) p[2]; }
        return r;
    }

    /** {x, y de la vía, z} de la vía principal en f. */
    public double[] at(int f) {
        int i = (f - Terminal.START) / Terminal.CELL;
        if (f < Terminal.START || cells == 0) return new double[]{h.x(f, Terminal.MAIN), level + 1, h.z(f, Terminal.MAIN)};
        i = Math.min(i, cells - 1);
        double u = (f - Terminal.START - i * Terminal.CELL) / (double) Terminal.CELL, s = u * u * (3 - 2 * u), q = h.path()[i] + (h.path()[i + 1] - h.path()[i]) * s;
        return new double[]{h.ox() + f * h.dx() - q * h.dz(), y[i] + (y[i + 1] - y[i]) * s, h.oz() + f * h.dz() + q * h.dx()};
    }

    private final java.util.BitSet over = new java.util.BitSet();

    /** ¿Cruza una carretera en f? */
    public boolean crossed(int f) { return f >= 0 && over.get(f); }

    /** Hasta qué f hay vía continua desde la estación. */
    public int good() { return Terminal.START + whole * Terminal.CELL; }

    /** Último bloque de vía entero de la línea y hacia dónde sigue: ahí se engancha la red de otro mod. */
    public BlockPos stub() { return new BlockPos(h.x(good(), h.path()[whole]), y[whole], h.z(good(), h.path()[whole])); }

    /** Bloque de estación y primer bloque de la vía donde espera el tren que funciona. */
    public BlockPos stop() { return com.fallencities.build.Depot.station(com.fallencities.build.Depot.MAIN, out(), h.x(0, Terminal.LEFT), level, h.z(0, Terminal.LEFT)); }

    public BlockPos first() { return new BlockPos(h.x(com.fallencities.build.Depot.STOP, Terminal.MAIN), level + 1, h.z(com.fallencities.build.Depot.STOP, Terminal.MAIN)); }

    /** Chunks de toda la vía unida, con lo que hay junto a sus extremos. */
    public List<net.minecraft.world.level.ChunkPos> chunks() {
        java.util.Set<net.minecraft.world.level.ChunkPos> l = new java.util.LinkedHashSet<>();
        for (int f = 0; f <= Terminal.DEPTH; f += 6) for (int q : Terminal.BAYS) l.add(new net.minecraft.world.level.ChunkPos(h.x(f, q) >> 4, h.z(f, q) >> 4));
        for (int i = 0; i < main; i++) {
            int x = Math.round(px[i]), z = Math.round(pz[i]);
            if (h.f(x, z) > good() + 3) continue;
            for (int a = -2; a <= 2; a += 4) for (int b = -2; b <= 2; b += 4) l.add(new net.minecraft.world.level.ChunkPos(x + a >> 4, z + b >> 4));
        }
        return List.copyOf(l);
    }

    /** El tren que funciona, en la vía principal. */
    public List<com.fallencities.Models.Part> train() {
        int k = 0;
        while (Terminal.BAYS[k] != Terminal.MAIN) k++;
        Rand r = new Rand(seed ^ 0x7E1);
        r.i(3); // lo mismo que RailGen.trains, para que dé el mismo tren
        return com.fallencities.Models.train(r.fork(k + 1), 62, true, 2, com.fallencities.Models.MOST);
    }

    public Direction out() { return Direction.fromDelta(h.dx(), 0, h.dz()); }

    /** ¿Pertenece este bloque de vía a la estación, a su línea o a una de sus vías muertas? */
    public boolean owns(BlockPos p) {
        int f = h.f(p.getX(), p.getZ()), q = h.q(p.getX(), p.getZ());
        for (int[] s : stubs) if (f >= s[0] && f <= s[1] && Math.abs(q - s[2]) < 2) return true;
        return line(f, q);
    }

    /** ¿Es de la línea por donde circulan trenes? */
    public boolean live(BlockPos p) { int f = h.f(p.getX(), p.getZ()), q = h.q(p.getX(), p.getZ()); return f > Terminal.DEPTH + 3 && f <= good() && (f <= Terminal.START ? q == Terminal.MAIN : line(f, q)); }

    private boolean line(int f, int q) {
        if (f < 0 || f > Terminal.START + cells * Terminal.CELL + 1) return false;
        return f <= Terminal.START ? q >= Terminal.LEFT && q <= Terminal.RIGHT : Math.abs(q - (h.dx() != 0 ? (at(f)[2] - h.oz()) * h.dx() : -(at(f)[0] - h.ox()) * h.dz())) < 3;
    }
}
