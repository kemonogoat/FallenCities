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

/**
 * Estación de superficie de una metrópolis: solar, playa de vías, calle de acceso y su media vía hasta el punto en que se
 * encuentra con la de la estación de la metrópolis vecina ({@link Terminal#mate}). La vía es continua de una a otra.
 */
public final class Rail {
    /** Medio ancho de la plataforma, y el de la caja de un túnel. */
    public static final double HW = 3.4, BORE = 5.2;
    /** ¿Hay un mod que traiga trenes de fuera? */
    public static final boolean LIVE = net.neoforged.fml.ModList.get().isLoaded("railwaysuntold");
    /** El suelo por encima de la vía a partir del cual es un túnel, y por debajo, un viaducto. */
    private static final int DEEP = 9, HIGH = 7;

    public final Terminal h;
    public final City city;
    public final long seed;
    /** Bloque de suelo de la estación; las vías van encima. */
    public final int level;
    public final Lot lot;
    /** Calle desde la ciudad, o null si no hay por dónde. */
    public final Road street;
    /** Tramos de la media línea. */
    public final int cells;
    /** Altura del bloque de vía en cada nudo. */
    public final int[] y;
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
    /** Carreteras cercanas a la media línea, y la estación del otro extremo. */
    private final java.util.Set<Road> roads = new java.util.LinkedHashSet<>();
    private final Terminal twin;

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

        cells = h.cells();
        y = new int[cells + 1];
        twin = w.terminalAt(h.mate().gx(), h.mate().gz());
        for (int f = 0; f <= h.end(); f += 64) roads.addAll(w.highways(h.x(f, q(f)), h.z(f, q(f)), 80));
        heights(t, roadCells());
        yard();
        for (int i = 0; i < cells; i++) {
            int f = Terminal.START + i * Terminal.CELL, q0 = h.path()[i], q1 = h.path()[i + 1];
            if (q0 == q1 && y[i] == y[i + 1]) straight.add(new int[]{f, f + Terminal.CELL, q0, y[i]});
            else curve(f, q0, y[i], f + Terminal.CELL, q1, y[i + 1]);
        }
        stubs(t);
        index();
        cross();
        power = com.fallencities.FCConfig.POWER.get() ? PowerLine.of(this, w) : null;
    }

    /** q de la vía principal en f, sin redondear las curvas. */
    private int q(int f) {
        if (f <= Terminal.START) return Terminal.MAIN;
        int i = Math.min(cells - 1, (f - Terminal.START) / Terminal.CELL);
        return (int) Math.round(h.path()[i] + (h.path()[i + 1] - h.path()[i]) * Math.min(1, (f - Terminal.START - i * Terminal.CELL) / (double) Terminal.CELL));
    }

    /** Altura del suelo natural, ya desplazado por la ciudad. */
    private double ground(Terrain t, int f, int q) { int x = h.x(f, q), z = h.z(f, q); return Math.max(t.at(x, z) + city.shift(x, z), t.sea); }

    /** Por tramo, las carreteras que lo cruzan: {altura de vía a nivel más baja, más alta, puntos, ¿puente o túnel?}. */
    private int[][] roadCells() {
        int[][] o = new int[cells][];
        for (Road r : roads) for (int i = 0; i < r.n; i++) {
            int x = Math.round(r.x[i]), z = Math.round(r.z[i]), f = h.f(x, z);
            if (f < Terminal.START || f >= h.end() || Math.abs(h.q(x, z) - q(f)) > 10) continue;
            int c = (f - Terminal.START) / Terminal.CELL, at = Math.floorDiv(r.h2[i], 2) + 1;
            if (o[c] == null) o[c] = new int[]{at, at, 0, 0};
            o[c][0] = Math.min(o[c][0], at);
            o[c][1] = Math.max(o[c][1], at);
            o[c][2]++;
            if (r.mode[i] != City.ROAD) o[c][3] = 1;
        }
        return o;
    }

    /** Lo que estorba una carretera a un tramo que va de la altura a a la b: a nivel, por encima, por debajo o mal. */
    private static double crossing(int[] r, int a, int b) {
        int lo = Math.min(a, b), hi = Math.max(a, b);
        if (r[3] == 0 && r[1] - r[0] <= 1 && lo >= r[0] - 1 && hi <= r[1] + 1) return r[2] > 24 ? 80 : 4; // a lo largo, mejor no
        return lo >= r[1] + 8 ? 12 : hi <= r[0] - 9 ? 16 : 600;
    }

    /**
     * Altura de cada nudo: sigue el terreno con pocas cuestas y suaves, y termina en la altura que calcula igual la otra
     * mitad. Lo que no se puede salvar con la pendiente va en viaducto o en túnel.
     */
    private void heights(Terrain t, int[][] road) {
        int start = level + 1, mx = h.x(h.end(), h.path()[cells]), mz = h.z(h.end(), h.path()[cells]);
        int meet = Math.max(t.sea + 1, (int) Math.round(t.at(mx, mz))) + 1;
        double[][] g = new double[cells][5];
        int lo = Math.min(start, meet), hi = Math.max(start, meet);
        for (int i = 0; i < cells; i++) for (int k = 0; k < 5; k++) {
            int q0 = h.path()[i], q1 = h.path()[i + 1];
            g[i][k] = Math.max(t.sea + 1, ground(t, Terminal.START + i * Terminal.CELL + k * 8, q0 + (q1 - q0) * k / 4)) + 1;
            lo = Math.min(lo, (int) g[i][k]);
            hi = Math.max(hi, (int) g[i][k]);
        }
        lo = Math.max(t.sea + 2, lo - 24);
        int H = hi + 24 - lo;
        double[][] c = new double[cells + 1][H];
        int[][] from = new int[cells + 1][H];
        for (double[] a : c) java.util.Arrays.fill(a, 1e9);
        c[0][Math.max(0, Math.min(H - 1, start - lo))] = 0;
        for (int i = 0; i < cells; i++) {
            boolean last = i == cells - 1; // recto y llano: ahí se juntan las dos mitades
            for (int j = 0; j < H; j++) if (c[i][j] < 1e8) for (int d = last ? 0 : -8; d <= (last ? 0 : 8); d++) {
                int k = j + d;
                if (k < 0 || k >= H || i == cells - 2 && k + lo != meet) continue;
                double v = d == 0 ? 0 : 3 + Math.abs(d) + (Math.abs(d) > 4 ? 60 : 0);
                for (int m = 0; m < 5; m++) { double o = j + lo + d * m / 4.0 - g[i][m]; v += Math.abs(o) * .5 + (o < -DEEP ? 4 : 0) + (o > DEEP ? 3 : 0); }
                if (road[i] != null) v += crossing(road[i], j + lo, k + lo);
                if (c[i][j] + v < c[i + 1][k]) { c[i + 1][k] = c[i][j] + v; from[i + 1][k] = j; }
            }
        }
        int k = meet - lo;
        if (k >= 0 && k < H && c[cells][k] < 1e8) for (int i = cells; i >= 0; i--) { y[i] = k + lo; k = from[i][k]; }
        else for (int i = 0; i <= cells; i++) y[i] = start + (meet - start) * i / cells; // no debería: la media línea es larga de sobra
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
    private void stubs(Terrain t) {
        int[] path = h.path();
        int last = Math.min(cells - 1, 14); // cerca de la estación
        for (int i = 1; i < last && stubs.size() < 2; i++) {
            int n = i;
            while (n < last && n - i < 4 && path[n] == path[n + 1] && y[n] == y[n + 1]) n++;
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

    /** Puntos de la vía principal cerca de (x,z) y a ras de una calzada a la altura h2. */
    private List<int[]> level(float x, float z, int h2, int reach) {
        List<int[]> l = new ArrayList<>();
        int[] b = bucket.get(Memo.key(Math.round(x) >> 4, Math.round(z) >> 4));
        if (b != null) for (int k : b) if (k < main && Math.abs(px[k] - x) < reach && Math.abs(pz[k] - z) < reach && Math.abs(py[k] - Math.floorDiv(h2, 2) - 1) <= 1.5) l.add(new int[]{Math.round(px[k]), (int) Math.floor(py[k] + .05), Math.round(pz[k])});
        return l;
    }

    /** Los pasos a nivel, medidos sobre la vía ya trazada. */
    private void cross() {
        for (Road r : roads) for (int i = 0; i < r.n; i += 4) {
            if (level(r.x[i], r.z[i], r.h2[i], 32).isEmpty()) continue;
            int a = i;
            while (i < r.n && i - a < 200) { i += 8; if (i >= r.n || level(r.x[i], r.z[i], r.h2[i], 48).isEmpty()) break; }
            List<int[]> near = new ArrayList<>();
            for (int j = a; j < Math.min(r.n, i + 1); j += 8) near.addAll(level(r.x[j], r.z[j], r.h2[j], 48));
            if (near.isEmpty()) continue;
            for (Crossing c : Crossing.find(r, a, Math.min(r.n - 1, i), near, p -> false)) if (c.mode() == Crossing.Mode.LEVEL) {
                cross.add(c);
                crossed.put(c.road(), r);
                for (int[] p : near) over.set(Math.max(0, h.f(p[0], p[2])));
            }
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

    /** Puntos de la línea que pueden tocar ese chunk, por donde circulan trenes: ni la playa de vías ni los apartaderos. */
    public void line(int cx, int cz, Point o) {
        int[] b = bucket.get(Memo.key(cx, cz));
        if (b != null) for (int i : b) {
            int f = h.f(Math.round(px[i]), Math.round(pz[i])), k = i + 1 < main && Math.hypot(px[i + 1] - px[i], pz[i + 1] - pz[i]) < 2 ? i + 1 : i - 1;
            if (i >= main || k < 0 || f < Terminal.DEPTH + 4) continue;
            double dx = px[k] - px[i], dz = pz[k] - pz[i], d = Math.hypot(dx, dz);
            if (d > .01 && d < 2) o.at(px[i], py[i], pz[i], dx / d, dz / d);
        }
    }

    /** {distancia al eje en décimas, altura del bloque de vía} de la vía principal más cercana a la columna, o null si no llega a BORE. */
    public int[] nearest(int x, int z) {
        int[] b = bucket.get(Memo.key(x >> 4, z >> 4));
        if (b == null) return null;
        double best = BORE * BORE;
        int at = -1;
        for (int i : b) {
            if (i >= main) continue;
            double ex = x - px[i], ez = z - pz[i], d = ex * ex + ez * ez;
            if (d < best) { best = d; at = i; }
        }
        return at < 0 ? null : new int[]{(int) Math.round(Math.sqrt(best) * 10), (int) Math.floor(py[at] + .05)};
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
        java.util.Arrays.fill(best, BORE * BORE);
        for (int i : b) {
            int rx = Math.round(px[i]), rz = Math.round(pz[i]);
            if (rx < c.x0 - 6 || rx > c.x0 + Cols.N + 5 || rz < c.z0 - 6 || rz > c.z0 + Cols.N + 5) continue;
            double up = py[i] - 1 - terrain.near(rx, rz) - city.shift(rx, rz);
            boolean bore = i < main && up < -DEEP && h.f(rx, rz) > Terminal.START;
            double half = bore ? BORE : HW;
            for (int z = Math.max(c.z0, rz - 6); z <= Math.min(c.z0 + Cols.N - 1, rz + 6); z++) for (int x = Math.max(c.x0, rx - 6); x <= Math.min(c.x0 + Cols.N - 1, rx + 6); x++) {
                double ex = x - px[i], ez = z - pz[i], d = ex * ex + ez * ez;
                int k = c.i(x, z);
                if (d >= best[k] || d >= half * half || c.kind[k] != Cols.NONE && c.ref[k] != this && !(c.kind[k] == Cols.ROAD && c.ref[k] instanceof Road)) continue;
                int h2 = (int) Math.floor(2 * (py[i] - 1) + .01);
                if (c.kind[k] == Cols.ROAD && Math.abs(h2 - c.h2[k]) > 8) continue; // paso elevado o inferior: lo pinta RailGen y la calzada se queda
                best[k] = d;
                boolean over = c.kind[k] == Cols.ROAD || (c.aux[k] & 256) != 0 && c.ref[k] == this;
                byte kind = over ? Cols.RAIL : bore ? Cols.TUNNEL : up > HIGH ? Cols.TRESTLE : Cols.RAIL;
                c.set(x, z, kind, h2, (int) Math.round(Math.sqrt(d) * 10) | (over ? 256 : 0), h.f(x, z), this);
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
    public Route route() { return route(40); } // el tendido no sigue toda la vía

    /** Lo mismo con tantos tramos como mucho. */
    Route route(int most) {
        int f0 = Terminal.DEPTH + 8, n = Terminal.START + Math.min(cells, most) * Terminal.CELL - f0 + 1;
        Route r = new Route(new float[n], new float[n], new double[n]);
        for (int i = 0; i < n; i++) { double[] p = at(f0 + i); r.x[i] = (float) p[0]; r.y[i] = p[1] - 1; r.z[i] = (float) p[2]; }
        return r;
    }

    /** {x, y de la vía, z} de la vía principal en f. */
    public double[] at(int f) {
        int i = (f - Terminal.START) / Terminal.CELL;
        if (f < Terminal.START) return new double[]{h.x(f, Terminal.MAIN), level + 1, h.z(f, Terminal.MAIN)};
        i = Math.min(i, cells - 1);
        double u = (f - Terminal.START - i * Terminal.CELL) / (double) Terminal.CELL, s = u * u * (3 - 2 * u), q = h.path()[i] + (h.path()[i + 1] - h.path()[i]) * s;
        return new double[]{h.ox() + f * h.dx() - q * h.dz(), y[i] + (y[i + 1] - y[i]) * s, h.oz() + f * h.dz() + q * h.dx()};
    }

    private final java.util.BitSet over = new java.util.BitSet();

    /** ¿Cruza una carretera en f? */
    public boolean crossed(int f) { return f >= 0 && over.get(f); }

    /** Bloque de estación y primer bloque de la vía donde espera el tren que funciona. */
    public BlockPos stop() { return com.fallencities.build.Depot.station(com.fallencities.build.Depot.MAIN, out(), h.x(0, Terminal.LEFT), level, h.z(0, Terminal.LEFT)); }

    public BlockPos first() { return new BlockPos(h.x(com.fallencities.build.Depot.STOP, Terminal.MAIN), level + 1, h.z(com.fallencities.build.Depot.STOP, Terminal.MAIN)); }

    private List<net.minecraft.world.level.ChunkPos> chunks;

    /** Chunks de toda la vía unida, con lo que hay junto a sus extremos: esta mitad y la de la estación de enfrente. */
    public synchronized List<net.minecraft.world.level.ChunkPos> chunks() {
        if (chunks != null) return chunks;
        java.util.Set<net.minecraft.world.level.ChunkPos> l = new java.util.LinkedHashSet<>(near());
        if (twin != null) {
            for (int f = twin.end(); f >= Terminal.DEPTH; f -= 4) {
                int i = Math.max(0, Math.min(twin.cells() - 1, Math.floorDiv(f - Terminal.START, Terminal.CELL)));
                double u = Math.max(0, Math.min(1, (f - Terminal.START - i * Terminal.CELL) / (double) Terminal.CELL));
                int q = f <= Terminal.START ? Terminal.MAIN : (int) Math.round(twin.path()[i] + (twin.path()[i + 1] - twin.path()[i]) * u);
                for (int a = -6; a <= 6; a += 12) l.add(new net.minecraft.world.level.ChunkPos(twin.x(f, q + a) >> 4, twin.z(f, q + a) >> 4));
            }
            yard(l, twin);
        }
        return chunks = List.copyOf(l);
    }

    /** Chunks de la estación y de su media vía. */
    public List<net.minecraft.world.level.ChunkPos> near() {
        java.util.Set<net.minecraft.world.level.ChunkPos> l = new java.util.LinkedHashSet<>();
        yard(l, h);
        for (int i = 0; i < main; i++) {
            int x = Math.round(px[i]), z = Math.round(pz[i]);
            for (int a = -2; a <= 2; a += 4) for (int b = -2; b <= 2; b += 4) l.add(new net.minecraft.world.level.ChunkPos(x + a >> 4, z + b >> 4));
        }
        return List.copyOf(l);
    }

    /** Chunks bajo la nave y sus apartaderos, que salen un poco más allá. */
    private static void yard(java.util.Set<net.minecraft.world.level.ChunkPos> l, Terminal t) {
        for (int f = 0; f <= Terminal.START; f += 4) for (int q = Terminal.LEFT; q <= Terminal.RIGHT + 8; q += 4) l.add(new net.minecraft.world.level.ChunkPos(t.x(f, q) >> 4, t.z(f, q) >> 4));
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

    /** ¿Es esta la punta de la línea que tiene el tren? Solo una: dos en la misma vía chocarían al llegar el primero a la otra. */
    public boolean head() { return h.site().gx() + h.site().gz() < h.mate().gx() + h.mate().gz(); }

    /** ¿Pertenece este bloque de vía a la estación, a su línea o a una de sus vías muertas? */
    public boolean owns(BlockPos p) {
        int f = h.f(p.getX(), p.getZ()), q = h.q(p.getX(), p.getZ());
        for (int[] s : stubs) if (f >= s[0] && f <= s[1] && Math.abs(q - s[2]) < 2) return true;
        return line(f, q);
    }

    /** ¿Es de la línea por donde circulan trenes? */
    public boolean live(BlockPos p) { int f = h.f(p.getX(), p.getZ()), q = h.q(p.getX(), p.getZ()); return f > Terminal.DEPTH + 3 && f <= h.end() && (f <= Terminal.START ? q == Terminal.MAIN : line(f, q)); }

    private boolean line(int f, int q) {
        if (f < 0 || f > h.end() + 1) return false;
        return f <= Terminal.START ? q >= Terminal.LEFT && q <= Terminal.RIGHT : Math.abs(q - (h.dx() != 0 ? (at(f)[2] - h.oz()) * h.dx() : -(at(f)[0] - h.ox()) * h.dz())) < 3;
    }
}
