package com.fallencities.plan;

import com.fallencities.util.Memo;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Traza las líneas de metro de una ciudad: van bajo las avenidas, giran con curvas de verdad y se cruzan a distinta altura.
 * Las dos primeras pasan por el centro y comparten estación. Se calcula una vez, con los edificios ya colocados.
 */
final class MetroPlan {
    /** Del suelo de la calle al del vestíbulo (cabe bajo la alcantarilla), del vestíbulo a la vía y entre líneas que se cruzan. */
    static final int HALL = 19, BOX = 15, LAYER = 11;
    /** Desnivel máximo entre vestíbulo y andén: lo que cabe en una escalera a lo largo del andén. */
    private static final int DROP = 42;

    final List<Metro> legs = new ArrayList<>();
    final List<Bend> bends = new ArrayList<>();
    private final Map<Long, List<Object>> at = new HashMap<>();
    private final Set<Long> near = new HashSet<>();
    private final List<int[]> fronts = new ArrayList<>();

    private final City c;
    private final Set<String> names = new HashSet<>();
    /** Parcelas ya elegidas para una boca. */
    private final Set<Lot> taken = new HashSet<>();
    /** Cruces ocupados: 1 = pasa en x, 2 = pasa en z, 4 = gira o acaba. */
    private final Map<Long, Integer> used = new HashMap<>();
    private final List<Route> routes = new ArrayList<>();
    private final int ci, cj;

    /** Una estación aún sin construir. */
    private static final class Stop { Leg leg; int u, hall, cross; double score; boolean hub; String name; final List<Halt.Mouth> mouths = new ArrayList<>(); final List<Lot> lots = new ArrayList<>(); }

    /** Tramo recto entre dos puntos del recorrido. a < b en el eje; d = sentido en que lo recorre la línea. */
    private static final class Leg {
        boolean x, open0, open1;
        int k, line, a, b, d;
        final List<Stop> stops = new ArrayList<>();
        final List<int[]> cross = new ArrayList<>();
        /** Altura de la avenida y hasta dónde sigue llana desde cada punto. */
        private int[] h, end;

        private void fill(City c) {
            int n = b - a + 260;
            h = new int[n]; end = new int[n];
            for (int i = n - 1; i >= 0; i--) { h[i] = c.axis2(x, line, a - 130 + i); end[i] = i + 1 < n && h[i + 1] == h[i] ? end[i + 1] : a - 130 + i; }
        }

        int h2(City c, int u) { if (h == null) fill(c); return h[Math.max(0, Math.min(h.length - 1, u - a + 130))]; }

        int flat(City c, int u) { if (h == null) fill(c); return end[Math.max(0, Math.min(h.length - 1, u - a + 130))]; }
    }

    private static final class Route { final List<int[]> pts = new ArrayList<>(); final List<Leg> legs = new ArrayList<>(); final List<int[]> bends = new ArrayList<>(); int y; double score; }

    MetroPlan(City c, Rand r, int ci, int cj) {
        this.c = c; this.ci = ci; this.cj = cj;
        for (int n = 0; n < 3; n++) line(r.fork(n + 1), n);
        for (int n = 0; n < routes.size(); n++) build(r.fork(n + 20), routes.get(n), n);
        for (Metro m : legs) for (Metro o : legs) if (m.alongX != o.alongX && m.number != o.number && m.line > o.u0 && m.line < o.u1 && o.line > m.u0 && o.line < m.u1) m.over.add(o.line);
        index();
    }

    /* ---------- consultas ---------- */

    /** Tramos, estaciones y curvas que tocan un chunk. */
    List<Object> in(int chunkX, int chunkZ) { return at.getOrDefault(Memo.key(chunkX, chunkZ), List.of()); }

    /** ¿Hay metro bajo este chunk o el de al lado? */
    boolean near(int chunkX, int chunkZ) { return near.contains(Memo.key(chunkX, chunkZ)); }

    /** ¿Estorba en la entrada de una boca? Lo que tiene copa o brazos necesita más sitio. */
    boolean mouth(int x, int z, int w, int d) {
        int m = w * d == 1 ? 5 : 1;
        for (int[] f : fronts) if (x <= f[2] + m && x + w - 1 >= f[0] - m && z <= f[3] + m && z + d - 1 >= f[1] - m) return true;
        return false;
    }

    /* ---------- recorrido ---------- */

    private boolean ave(int i, int j) { return c.xw[i] == City.AVE && c.zw[j] == City.AVE; }

    private boolean road(int i, int j, int p, int q) {
        if (p < 0 || q < 0 || p >= c.xs.length || q >= c.zs.length) return false;
        return i != p ? c.h[Math.min(i, p)][j] == City.ROAD : c.v[i][Math.min(j, q)] == City.ROAD;
    }

    private int use(int i, int j) { return used.getOrDefault(Memo.key(i, j), 0); }

    private int gap(int i, int j, int p, int q) { return Math.abs(c.mx(i) - c.mx(p)) + Math.abs(c.mz(j) - c.mz(q)); }

    /** Bloques seguidos de avenida libre desde un cruce. */
    private int reach(int i, int j, int di, int dj) {
        int n = 0, bit = di != 0 ? 1 : 2;
        while (road(i, j, i + di, j + dj) && (use(i + di, j + dj) & (4 | bit)) == 0 && n < 400) { n += gap(i, j, i + di, j + dj); i += di; j += dj; }
        return n;
    }

    private void line(Rand r, int n) {
        Route best = null;
        for (int t = 0; t < 40; t++) {
            boolean x = n == 0 || n == 2 && r.chance(.5);
            int i = ci, j = cj;
            if (n == 2) { // la tercera cruza lejos del centro
                i = r.i(c.xs.length); j = r.i(c.zs.length);
                if (!ave(i, j) || use(i, j) != 0 || Math.hypot(c.mx(i) - c.cx, c.mz(j) - c.cz) > c.R * .8) continue;
            }
            if ((use(i, j) & (4 | (x ? 1 : 2))) != 0) return;
            Set<Long> mine = new HashSet<>();
            mine.add(Memo.key(i, j));
            Route q = new Route();
            List<int[]> back = arm(r, i, j, x ? -1 : 0, x ? 0 : -1, r.i(0, 2), mine), front = arm(r, i, j, x ? 1 : 0, x ? 0 : 1, r.i(0, 2), mine);
            for (int k = back.size() - 1; k >= 0; k--) q.pts.add(back.get(k));
            q.pts.addAll(front);
            int len = 0;
            for (int k = 1; k < q.pts.size(); k++) len += gap(q.pts.get(k - 1)[0], q.pts.get(k - 1)[1], q.pts.get(k)[0], q.pts.get(k)[1]);
            int[] a = q.pts.get(0), b = q.pts.get(q.pts.size() - 1);
            int turns = q.pts.size() - 2;
            if (len < (n == 2 ? 450 : 220) || n == 2 && (crossings(mine) == 0 || turns == 0)) continue;
            q.score = Math.min(len, 1500) + 160 * Math.min(turns, 4) + .4 * Math.hypot(c.mx(a[0]) - c.mx(b[0]), c.mz(a[1]) - c.mz(b[1])) + r.d() * 120;
            if ((best == null || q.score > best.score) && legs(q, r)) best = q;
        }
        if (best == null) return;
        cross(best);
        if (!stops(r.fork(9), best, n)) return;
        best.y = 999;
        for (Leg g : best.legs) {
            for (Stop s : g.stops) best.y = Math.min(best.y, s.hall - BOX);
            for (int u = g.a; u <= g.b; u += 8) best.y = Math.min(best.y, street(g, u) - 24);
            for (int[] o : g.cross) best.y = Math.min(best.y, o[1] - LAYER);
        }
        final int y = best.y;
        int left = 0;
        for (Leg g : best.legs) { g.stops.removeIf(s -> s.hall - y - 2 > DROP); left += g.stops.size(); }
        if (left < 2 || y < -50) return; // una estación sola no lleva a ninguna parte
        for (Leg g : best.legs) for (Stop s : g.stops) for (int k = 0; k < s.lots.size(); k++) claim(s, k, r);
        for (int k = 0; k < best.pts.size(); k++) {
            int[] p = best.pts.get(k);
            used.merge(Memo.key(p[0], p[1]), 4, (a, b) -> a | b);
            if (k > 0) { int[] o = best.pts.get(k - 1); boolean x = o[1] == p[1]; for (int i = o[0], j = o[1]; i != p[0] || j != p[1]; i += Integer.signum(p[0] - o[0]), j += Integer.signum(p[1] - o[1])) used.merge(Memo.key(i, j), x ? 1 : 2, (a, b) -> a | b); }
        }
        routes.add(best);
    }

    private int crossings(Set<Long> mine) { int n = 0; for (long k : mine) if (used.getOrDefault(k, 0) != 0) n++; return n; }

    /** Avanza desde un cruce y a veces gira en otra avenida. Devuelve los giros y el final. */
    private List<int[]> arm(Rand r, int i, int j, int di, int dj, int turns, Set<Long> mine) {
        List<int[]> l = new ArrayList<>();
        int since = 0;
        while (true) {
            int p = i + di, q = j + dj;
            boolean on = road(i, j, p, q) && (use(p, q) & (4 | (di != 0 ? 1 : 2))) == 0 && !mine.contains(Memo.key(p, q));
            if (turns > 0 && since >= 125 && ave(i, j) && use(i, j) == 0) {
                int s = r.pick(-1, 1);
                for (int k = 0; k < 2; k++, s = -s) {
                    int a = dj != 0 ? s : 0, b = di != 0 ? s : 0;
                    if (reach(i, j, a, b) < 130 || mine.contains(Memo.key(i + a, j + b)) || on && !r.chance(.5)) continue;
                    l.add(new int[]{i, j});
                    di = a; dj = b; since = 0; turns--;
                    p = i + di; q = j + dj; on = true;
                    break;
                }
            }
            if (!on) break;
            since += gap(i, j, p, q);
            i = p; j = q;
            mine.add(Memo.key(i, j));
        }
        l.add(new int[]{i, j});
        return l;
    }

    /** Parte el recorrido en rectas y curvas. false si alguna curva no cabe bajo los edificios de su esquina. */
    private boolean legs(Route q, Rand r) {
        int n = q.pts.size();
        int[] room = new int[n];
        for (int k = 1; k < n - 1; k++) {
            int[] a = q.pts.get(k - 1), p = q.pts.get(k), b = q.pts.get(k + 1);
            boolean x = a[1] == p[1];
            int sx = Integer.signum(x ? a[0] - p[0] : b[0] - p[0]), sz = Integer.signum(x ? b[1] - p[1] : a[1] - p[1]), d = r.i(6, 12), e = Bend.end(d), nx = c.mx(p[0]), nz = c.mz(p[1]), y = c.node[p[0]][p[1]];
            for (Lot o : c.cellars) if (o.x1 >= Math.min(nx, nx + sx * e) - 9 && o.x0 <= Math.max(nx, nx + sx * e) + 9 && o.z1 >= Math.min(nz, nz + sz * e) - 9 && o.z0 <= Math.max(nz, nz + sz * e) + 9) return false;
            for (int t = 0; t <= 4; t++) if (c.ground(nx + sx * (4 + t * 7), nz + sz * (32 - t * 7)) < y - 12) return false;
            q.bends.add(new int[]{nx, nz, sx, sz, d});
            room[k] = e + 1;
        }
        for (int k = 1; k < n; k++) {
            int[] a = q.pts.get(k - 1), b = q.pts.get(k);
            Leg g = new Leg();
            g.x = a[1] == b[1]; g.k = g.x ? a[1] : a[0]; g.line = g.x ? c.mz(g.k) : c.mx(g.k);
            int from = g.x ? c.mx(a[0]) : c.mz(a[1]), to = g.x ? c.mx(b[0]) : c.mz(b[1]);
            g.d = Integer.signum(to - from);
            from += g.d * room[k - 1]; to -= g.d * room[k];
            if ((to - from) * g.d < 6) return false;
            g.a = Math.min(from, to); g.b = Math.max(from, to);
            g.open0 = room[g.d > 0 ? k - 1 : k] > 0; g.open1 = room[g.d > 0 ? k : k - 1] > 0;
            q.legs.add(g);
        }
        return true;
    }

    /** Dónde pasa por debajo de las líneas anteriores: {u, altura de la otra}. */
    private void cross(Route q) {
        for (Route o : routes) for (Leg a : q.legs) for (Leg b : o.legs) if (a.x != b.x && b.line >= a.a - 8 && b.line <= a.b + 8 && a.line >= b.a - 8 && a.line <= b.b + 8) a.cross.add(new int[]{b.line, o.y});
    }

    private int street(Leg g, int u) { return g.h2(c, u) >> 1; }

    /* ---------- estaciones ---------- */

    /** Altura de los vestíbulos del transbordo: la misma en las dos líneas, para ir de una a otra sin escalones. */
    private int deep() {
        int m = 999;
        for (int d = -124; d <= 124; d += 4) m = Math.min(m, Math.min(c.axis2(true, c.mz(cj), c.mx(ci) + d), c.axis2(false, c.mx(ci), c.mz(cj) + d)) >> 1);
        return m - HALL;
    }

    private boolean stops(Rand r, Route q, int n) {
        int total = 0;
        for (Leg g : q.legs) {
            List<int[]> f = fronts(g);
            // transbordo: las dos primeras líneas paran junto al cruce del centro
            int mid = g.x ? c.mx(ci) : c.mz(cj);
            if (n < 2 && routes.size() == n && g.line == (g.x ? c.mz(cj) : c.mx(ci)) && g.a < mid && g.b > mid) {
                Stop b = null;
                for (int s = -1; s <= 1; s += 2) for (int d = Metro.HALF + 12; d <= 72; d += 2) { Stop o = stop(r, g, mid + s * d, f, deep(), mid); if (o != null && (b == null || o.score > b.score)) b = o; }
                if (b != null) { b.cross = mid - b.u; b.hub = n == 0; add(g, b); }
            }
            int lo = g.a + Metro.HALF + 9, hi = g.b - Metro.HALF - 9;
            if (hi < lo) { total += g.stops.size(); continue; }
            // hacia los dos lados desde la que ya haya, o desde el principio del tramo
            if (g.stops.isEmpty()) pick(r, g, f, lo, Math.min(hi, lo + 90), n);
            if (!g.stops.isEmpty()) for (int s = -1; s <= 1; s += 2) for (int u = g.stops.get(0).u; ; ) {
                Stop o = s < 0 ? pick(r, g, f, Math.max(lo, u - 290), u - 170, n) : pick(r, g, f, u + 170, Math.min(hi, u + 290), n);
                if (o == null) { u += s * 120; if (u < lo || u > hi) break; continue; }
                u = o.u;
            }
            g.stops.sort(java.util.Comparator.comparingInt(s -> s.u * g.d));
            total += g.stops.size();
        }
        return total > 0;
    }

    private Stop pick(Rand r, Leg g, List<int[]> f, int lo, int hi, int n) {
        Stop b = null;
        for (int u = lo; u <= hi; u += 3) {
            boolean ok = true;
            for (Stop s : g.stops) ok &= Math.abs(s.u - u) >= 165;
            Stop o = ok ? stop(r, g, u, f, 999, 1 << 30) : null;
            if (o != null && (b == null || o.score > b.score)) b = o;
        }
        if (b != null) add(g, b);
        return b;
    }

    private void add(Leg g, Stop s) { g.stops.add(s); taken.addAll(s.lots); }

    /** Estación en u con las mejores bocas que quepan, hasta una por acera y sentido. null si no hay ninguna o estorba un sótano. */
    private Stop stop(Rand r, Leg g, int u, List<int[]> front, int hall, int mid) {
        for (int[] o : g.cross) if (Math.abs(o[0] - u) < Metro.HALF + 11) return null;
        int min = 999;
        for (int d = -46; d <= 46; d += 4) min = Math.min(min, street(g, u + d));
        for (Lot q : c.cellars) { int a0 = g.x ? q.x0 : q.z0, a1 = g.x ? q.x1 : q.z1, b0 = (g.x ? q.z0 : q.x0) - g.line, b1 = (g.x ? q.z1 : q.x1) - g.line; if (a1 >= u - 48 && a0 <= u + 48 && b1 >= -17 && b0 <= 17) return null; }
        Stop s = new Stop();
        s.leg = g; s.u = u; s.hall = Math.min(hall, min - HALL);
        for (int[] o : g.cross) if (Math.abs(o[0] - u) < 60 && s.hall < o[1] + 10) return null; // el vestíbulo pasa por encima de la otra línea
        for (int side = -1; side <= 1; side += 2) for (int dir = -1; dir <= 1; dir += 2) {
            Halt.Mouth best = null;
            Lot lot = null;
            double top = -99;
            for (int[] f : front) {
                if (f[0] != side || Math.abs((f[1] + f[2]) / 2 - u) > 64) continue;
                Lot q = c.lots.get(f[3]);
                if (taken.contains(q) || s.lots.contains(q)) continue;
                int len = f[2] - f[1] + 1;
                // cuanto más ancha la escalera, mejor. El tramo de abajo puede ser un bloque más estrecho para que quepa en la parcela
                for (int fw = 9; fw >= 7; fw -= 2) for (int t = 0; t < 2; t++) {
                    int need = 2 * fw + 2, w = t == 0 ? Math.min(len, 32) : need, fw2 = Math.min(fw, w - fw - 3), rest = w - fw - fw2 - 3;
                    if (len < need || t == 1 && len == need) continue;
                    double val = 12 - (q.x1 - q.x0 + 1) * (q.z1 - q.z0 + 1) / 420.0 + (q.empty() ? 4 : 0) + (w - 16) / 10.0 + (fw == 9 ? 3 : 0);
                    if (val <= top) continue;
                    for (int a = f[1]; a <= f[2] - w + 1; a = a == f[2] - w + 1 ? 999999999 : Math.min(a + 4, f[2] - w + 1)) {
                        int h2 = g.h2(c, a - 1);
                        if (g.flat(c, a - 1) < a + w) continue;
                        int y = Math.floorDiv(h2 + 3, 2) - 1, N = y - s.hall;
                        if (N < 18 || N > 24) continue;
                        for (int v = 0; v < 4; v++) {
                            boolean flip = (v & 2) != 0;
                            int k = a + ((v & 1) == 0 ? Math.min(1, rest) : Math.max(0, rest - 1)), f1 = flip ? k + 2 + fw2 : k + 1, f2 = flip ? k + 1 : k + 2 + fw, e0 = f2 - 1 - u, e1 = f2 + fw2 - u;
                            if (dir * e0 < 14 || dir * e1 < 14 || Math.max(Math.abs(e0), Math.abs(e1)) > 46) continue;
                            if (Math.min(Math.abs(u + e0 - mid), Math.abs(u + e1 - mid)) < 18) continue; // deja sitio al vestíbulo de la otra línea
                            double o = val - Math.abs(e0 + e1) / 24.0;
                            if (o <= top) continue;
                            top = o; lot = q;
                            best = new Halt.Mouth(side, a, w, fw, fw2, f1, f2, y, ((h2 + 3) & 1) != 0, Math.min(10, N / 2), N - Math.min(10, N / 2), 0, Rand.hash(c.seed, a, g.line * 2L + side));
                        }
                    }
                }
            }
            if (best == null) continue;
            s.mouths.add(best); s.lots.add(lot); s.score += top;
        }
        if (s.mouths.isEmpty()) return null;
        s.score += r.d() * 3;
        return s;
    }

    /** Parcelas con fachada a la avenida: {lado, desde, hasta, índice}. */
    private List<int[]> fronts(Leg g) {
        List<int[]> l = new ArrayList<>();
        for (int k = 0; k < c.lots.size(); k++) {
            Lot q = c.lots.get(k);
            int a0 = g.x ? q.x0 : q.z0, a1 = g.x ? q.x1 : q.z1, b0 = (g.x ? q.z0 : q.x0) - g.line, b1 = (g.x ? q.z1 : q.x1) - g.line;
            int side = b0 == City.AVE / 2 + 1 ? 1 : b1 == -City.AVE / 2 - 1 ? -1 : 0;
            if (side == 0 || a1 < g.a - 40 || a0 > g.b + 40 || a1 - a0 < 15 || b1 - b0 < 15 || Math.max(a1 - a0, b1 - b0) > 48 || keep(q.type)) continue;
            l.add(new int[]{side, a0, a1, k});
        }
        return l;
    }

    /** Edificios únicos de la ciudad, que no se quitan para abrir una boca. */
    private static boolean keep(String t) {
        if (t.equals("metro") || City.OWN.contains(t) || Microrayon.unique(t)) return true;
        if (t.equals("crater") || t.equals("camp")) return false;
        for (Pool.Special s : Pool.get().civic) if (s.c().type().equals(t)) return true;
        return false;
    }

    /** La parcela pasa a ser la plazoleta de la boca; lo que sobra queda como patio. */
    private void claim(Stop s, int k, Rand r) {
        Halt.Mouth m = s.mouths.get(k);
        Leg g = s.leg;
        int b0 = m.side() > 0 ? g.line + City.AVE / 2 + 1 : g.line - City.AVE / 2 - 16, b1 = b0 + 15, a1 = m.u0() + m.w() - 1;
        c.replace(s.lots.get(k), g.x ? new Lot(m.u0(), b0, a1, b1, net.minecraft.core.Direction.NORTH, "metro", 1, r.next(), .3, c.theme, m.n()) : new Lot(b0, m.u0(), b1, a1, net.minecraft.core.Direction.NORTH, "metro", 1, r.next(), .3, c.theme, m.n()));
        // hueco libre delante, en la acera
        int o0 = m.side() > 0 ? g.line + City.AVE / 2 - 2 : g.line - City.AVE / 2 - 1, u0 = Math.min(m.f1(), m.f2()) - 2, u1 = Math.max(m.f1(), m.f2()) + m.fw() + 1;
        fronts.add(g.x ? new int[]{u0, o0, u1, o0 + 3} : new int[]{o0, u0, o0 + 3, u1});
    }

    /* ---------- resultado ---------- */

    private String name(Rand r) {
        String s = Names.station(r);
        for (int k = 0; k < 40 && !names.add(s); k++) s = Names.station(r);
        return s;
    }

    private void build(Rand r, Route q, int n) {
        List<Stop> all = new ArrayList<>();
        for (Leg g : q.legs) all.addAll(g.stops);
        int hubs = 0; // el transbordo necesita a las dos
        for (Route o : routes) for (Leg g : o.legs) for (Stop s : g.stops) if (s.cross != 0) hubs++;
        if (hubs < 2) for (Stop s : all) s.cross = 0;
        // tramo que funciona: dos estaciones seguidas, mejor con una curva en medio que deje al tren en la misma vía
        int at = -1, turn = -1;
        double top = -1;
        for (int k = 0; k + 1 < all.size(); k++) {
            int a = q.legs.indexOf(all.get(k).leg), b = q.legs.indexOf(all.get(k + 1).leg);
            if (b - a > 1) continue;
            int[] w = b > a ? q.bends.get(a) : null;
            if (w != null && w[2] != w[3]) continue;
            double v = (w == null ? 2 : w[2] < 0 ? 10 : -4) + all.get(k).mouths.size() + all.get(k + 1).mouths.size() + r.d();
            if (v > top) { top = v; at = k; turn = w == null ? -1 : a; }
        }
        Stop from = all.get(Math.max(0, at)), to = at < 0 ? from : all.get(at + 1);
        // a una estación de Create solo se llega en un sentido: el tren vuelve a la suya si la otra queda hacia u creciente
        if (at >= 0 && (from.leg == to.leg ? from.u > to.u : to.mouths.size() > from.mouths.size())) { Stop t = from; from = to; to = t; }
        int style = r.i(4);
        // de la primera a la última estación la vía es una sola: tramos, curvas y el lado que queda libre en cada tramo
        int n0 = q.legs.indexOf(all.get(0).leg), n1 = q.legs.indexOf(all.get(all.size() - 1).leg), home = q.legs.indexOf(from.leg);
        int[] clear = new int[q.legs.size()];
        clear[home] = 1;
        for (int k = home + 1; k < clear.length; k++) clear[k] = clear[k - 1] * q.bends.get(k - 1)[2] * q.bends.get(k - 1)[3];
        for (int k = home - 1; k >= 0; k--) clear[k] = clear[k + 1] * q.bends.get(k)[2] * q.bends.get(k)[3];
        List<long[]> rails = new ArrayList<>();
        List<Metro> mine = new ArrayList<>();
        for (Leg g : q.legs) {
            Metro m = new Metro(c, g.x, g.line, g.a, g.b, q.y, r.next(), n, g.open0, g.open1);
            List<Stop> l = new ArrayList<>(g.stops);
            if (l.remove(from)) l.add(0, from);
            for (Stop s : l) {
                List<Halt.Mouth> o = new ArrayList<>();
                int look = r.i(4);
                for (Halt.Mouth k : s.mouths) o.add(new Halt.Mouth(k.side(), k.u0(), k.w(), k.fw(), k.fw2(), k.f1(), k.f2(), k.n(), k.half(), k.n1(), k.n2(), look, k.seed()));
                m.stations.add(new Metro.Station(s.u, s.cross != 0 ? center(r) : name(r), s == from, new Halt(s.hall, Math.floorMod(style + g.stops.indexOf(s) + q.legs.indexOf(g), 4), o, s.cross, s.hub)));
            }
            int H = Metro.HALF + 6;
            boolean f = g == from.leg, t = g == to.leg;
            // el tren para con la cabeza al principio del andén y lo que no cabe asoma por el túnel, hacia u creciente
            if (f && t) m.keep(from.u - H, from == to ? tail(g, from.u) : to.u + H);
            else if (f || t) { int u = (f ? from : to).u; boolean up = (q.legs.indexOf(f ? to.leg : from.leg) > q.legs.indexOf(g)) == g.d > 0; if (up) m.keep(u - H, g.b); else m.keep(g.a, tail(g, u)); } // sigue por la curva
            int k0 = q.legs.indexOf(g);
            if (k0 >= n0 && k0 <= n1) {
                int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
                for (Stop s : g.stops) { lo = Math.min(lo, s.u); hi = Math.max(hi, s.u); }
                boolean before = k0 > n0, after = k0 < n1; // ¿sigue la vía unida hacia el tramo anterior o el siguiente?
                boolean low = g.d > 0 ? before : after, high = g.d > 0 ? after : before;
                int c0 = low ? g.a : lo - H, c1 = high ? g.b : tail(g, hi);
                m.join(c0, c1);
                m.clear = clear[k0];
                for (int u = c0 - 3 >> 4; u <= c1 + 3 >> 4; u++) for (int o = -4; o <= 4; o += 8) rails.add(g.x ? new long[]{u, g.line + o >> 4} : new long[]{g.line + o >> 4, u});
            }
            m.rails = rails;
            if (f && to != from) { int e = to.u + (t ? Metro.HALF - 8 : 8 - Metro.HALF), o = to.leg.line + 7; m.end = to.leg.x ? new int[]{e, o} : new int[]{o, e}; }
            mine.add(m);
        }
        legs.addAll(mine);
        for (int k = 0; k < q.bends.size(); k++) {
            int[] b = q.bends.get(k);
            Bend o = new Bend(b[0], b[1], b[2], b[3], b[4], q.y, r.next(), n, k == turn);
            o.joined = k >= n0 && k < n1;
            o.ended = k == n0 - 1 || k == n1;
            bends.add(o);
            if (!o.joined) continue;
            Set<Long> s = new HashSet<>();
            for (int[] p : o.rails) if (s.add(Memo.key(p[0] >> 4, p[1] >> 4))) rails.add(new long[]{p[0] >> 4, p[1] >> 4});
            for (Bend.Arc p : o.arcs) for (int x = Math.min(p.x1(), p.x2()) >> 4; x <= Math.max(p.x1(), p.x2()) >> 4; x++) for (int z = Math.min(p.z1(), p.z2()) >> 4; z <= Math.max(p.z1(), p.z2()) >> 4; z++) if (s.add(Memo.key(x, z))) rails.add(new long[]{x, z});
        }
    }

    /** Hasta dónde sigue intacta la vía pasada la última estación en servicio: lo que ocupa el tren más largo, sin llegar a la siguiente. */
    private static int tail(Leg g, int u) {
        int e = Math.min(u + 100, g.b - 3);
        for (Stop s : g.stops) if (s.u > u) e = Math.min(e, s.u - Metro.HALF - 6);
        return Math.max(u + Metro.HALF + 6, e);
    }

    private String center;

    /** Las dos estaciones del transbordo se llaman igual. */
    private String center(Rand r) { return center == null ? center = name(r) : center; }

    private void index() {
        for (Metro m : legs) put(m, m, m.u0 - 1, m.u1 + 1, -8, 8);
        for (Bend b : bends) box(b, b.x0, b.z0, b.x0 + b.size - 1, b.z0 + b.size - 1);
        for (Metro m : legs) for (Metro.Station s : m.stations) {
            int lo = -Metro.HALF - 2, hi = Metro.HALF + 2, w = 16;
            for (Halt.Mouth o : s.at().mouths) { lo = Math.min(lo, o.u0() - s.u() - 1); hi = Math.max(hi, o.u0() + o.w() - s.u()); w = City.AVE / 2 + 17; }
            if (s.at().cross != 0) { int e = s.at().cross; lo = Math.min(lo, e - (s.at().hub ? 12 : 0)); hi = Math.max(hi, e + (s.at().hub ? 12 : 0)); }
            put(new Stand(m, s, lo, hi), m, s.u() + lo, s.u() + hi, -w, w);
        }
    }

    private void put(Object o, Metro m, int a, int b, int p, int q) { if (m.alongX) box(o, a, m.line + p, b, m.line + q); else box(o, m.line + p, a, m.line + q, b); }

    private void box(Object o, int x0, int z0, int x1, int z1) {
        for (int x = x0 >> 4; x <= x1 >> 4; x++) for (int z = z0 >> 4; z <= z1 >> 4; z++) at.computeIfAbsent(Memo.key(x, z), k -> new ArrayList<>(3)).add(o);
        for (int x = x0 - 8 >> 4; x <= x1 + 8 >> 4; x++) for (int z = z0 - 8 >> 4; z <= z1 + 8 >> 4; z++) near.add(Memo.key(x, z));
    }
}
