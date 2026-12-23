package com.fallencities.plan;

import com.fallencities.build.Buildings;
import com.fallencities.util.Memo;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import net.minecraft.core.Direction;

/** Carretera entre dos ciudades: busca el paso más suave, con puentes y túneles solo donde hacen falta. */
public final class Road {
    public static final int MARGIN = 420, HW = 4;
    private static final int G = 32;
    public final long seed;
    public int n;
    public float[] x, z;
    /** Altura en medios bloques. */
    public int[] h2;
    public byte[] mode, quality;
    public final List<Lot> lots = new ArrayList<>();
    public final List<Prop> props = new ArrayList<>();
    private final Map<Long, int[]> bucket = new HashMap<>();

    private Road(long s) { seed = s; }

    static Road build(WorldPlan w, City a, City b, long seed, int dir) {
        // cada dirección tiene su puerta: dos carreteras nunca salen por la misma avenida
        int[] ga = a.gates().get(dir == 0 ? 1 : 3), gb = b.gates().get(dir == 0 ? 0 : 2);
        List<double[]> p = route(w.t, a, b, ga, gb);
        if (p == null) return null;
        Road r = new Road(seed);
        r.spline(p);
        r.profile(w.t, a, b, ga[2], gb[2]);
        r.dress(w, a, b);
        r.index();
        return r;
    }

    /** Calle corta de la ciudad a un sitio pegado a ella. from y to como en City.gates(): el sentido apunta hacia el otro extremo. */
    static Road spur(Terrain t, City a, int[] from, int[] to, long seed) {
        Road r = new Road(seed);
        double k = Math.min(20, Math.hypot(from[0] - to[0], from[1] - to[1]) / 3);
        r.spline(List.of(new double[]{from[0], from[1]}, new double[]{from[0] + from[3] * k, from[1] + from[4] * k}, new double[]{to[0] + to[3] * k, to[1] + to[4] * k}, new double[]{to[0], to[1]}));
        r.profile(t, a, null, from[2], to[2]);
        r.index();
        return r;
    }

    private static List<double[]> route(Terrain t, City a, City b, int[] ga, int[] gb) {
        int sx = Math.round((ga[0] + ga[3] * 40) / (float) G), sz = Math.round((ga[1] + ga[4] * 40) / (float) G), ex = Math.round((gb[0] + gb[3] * 40) / (float) G), ez = Math.round((gb[1] + gb[4] * 40) / (float) G);
        int m = MARGIN / G - 1, x0 = Math.min(sx, ex) - m, z0 = Math.min(sz, ez) - m, w = Math.max(sx, ex) + m - x0 + 1, h = Math.max(sz, ez) + m - z0 + 1;
        double[] cost = new double[w * h];
        int[] from = new int[w * h];
        Arrays.fill(cost, 1e18);
        PriorityQueue<double[]> q = new PriorityQueue<>((p, o) -> Double.compare(p[0], o[0]));
        int s = (sz - z0) * w + sx - x0, e = (ez - z0) * w + ex - x0;
        cost[s] = 0; from[s] = -1;
        q.add(new double[]{0, s, 0});
        while (!q.isEmpty()) {
            double[] c = q.poll();
            int i = (int) c[1];
            if (c[2] > cost[i]) continue;
            if (i == e) break;
            int cx = i % w, cz = i / w;
            int hy = Math.max(t.node((cx + x0) * 2, (cz + z0) * 2), t.sea);
            for (int k = 0; k < 9; k++) {
                int ox = k % 3 - 1, oz = k / 3 - 1, nx = cx + ox, nz = cz + oz;
                if (k == 4 || nx < 0 || nz < 0 || nx >= w || nz >= h) continue;
                int j = nz * w + nx, raw = t.node((nx + x0) * 2, (nz + z0) * 2);
                double d = Math.hypot(ox, oz), sl = Math.abs(Math.max(raw, t.sea) - hy) / d, v = d * (1 + sl * sl * .06 + sl * .1);
                if (raw < t.sea - 1) v += d * (2.6 + Math.min(4, (t.sea - raw) * .06));
                double px = (nx + x0) * G, pz = (nz + z0) * G;
                if (a.dist(px, pz) < 1.1 || b.dist(px, pz) < 1.1) v += 12;
                if (cost[i] + v < cost[j]) { cost[j] = cost[i] + v; from[j] = i; q.add(new double[]{cost[j] + Math.hypot(nx - ex + x0, nz - ez + z0), j, cost[j]}); }
            }
        }
        if (cost[e] > 1e17) return null;
        List<double[]> p = new ArrayList<>();
        p.add(new double[]{gb[0], gb[1]});
        p.add(new double[]{gb[0] + gb[3] * 18, gb[1] + gb[4] * 18});
        int c = 0;
        for (int i = e; i >= 0; i = from[i], c++) if (c % 2 == 0 && i != s && i != e) p.add(new double[]{(i % w + x0) * G + jit(i, 1), (i / w + z0) * G + jit(i, 2)});
        p.add(new double[]{ga[0] + ga[3] * 18, ga[1] + ga[4] * 18});
        p.add(new double[]{ga[0], ga[1]});
        java.util.Collections.reverse(p);
        return p;
    }

    private static double jit(int i, int k) { return Rand.at(k * 77L, i, k) * 14 - 7; }

    /** Catmull-Rom remuestreada a un bloque. */
    private void spline(List<double[]> p) {
        List<float[]> out = new ArrayList<>();
        double lx = p.get(0)[0], lz = p.get(0)[1];
        out.add(new float[]{(float) lx, (float) lz});
        for (int i = 0; i + 1 < p.size(); i++) {
            double[] a = p.get(Math.max(0, i - 1)), b = p.get(i), c = p.get(i + 1), d = p.get(Math.min(p.size() - 1, i + 2));
            for (int k = 1; k <= 200; k++) {
                double t = k / 200.0, t2 = t * t, t3 = t2 * t;
                double qx = .5 * (2 * b[0] + (c[0] - a[0]) * t + (2 * a[0] - 5 * b[0] + 4 * c[0] - d[0]) * t2 + (3 * b[0] - a[0] - 3 * c[0] + d[0]) * t3);
                double qz = .5 * (2 * b[1] + (c[1] - a[1]) * t + (2 * a[1] - 5 * b[1] + 4 * c[1] - d[1]) * t2 + (3 * b[1] - a[1] - 3 * c[1] + d[1]) * t3);
                if (Math.hypot(qx - lx, qz - lz) >= 1) { out.add(new float[]{(float) qx, (float) qz}); lx = qx; lz = qz; }
            }
        }
        n = out.size();
        x = new float[n]; z = new float[n];
        for (int i = 0; i < n; i++) { x[i] = out.get(i)[0]; z[i] = out.get(i)[1]; }
    }

    private void profile(Terrain t, City a, City b, int ya, int yb) {
        double[] raw = new double[n], y = new double[n];
        for (int i = 0; i < n; i++) { raw[i] = t.at(x[i], z[i]) + a.shift((int) x[i], (int) z[i]) + (b == null ? 0 : b.shift((int) x[i], (int) z[i])); y[i] = Math.max(raw[i], t.sea + 3); }
        for (int k = 0; k < 2; k++) {
            double[] s = new double[n + 1];
            for (int i = 0; i < n; i++) s[i + 1] = s[i] + y[i];
            for (int i = 0; i < n; i++) { int p = Math.max(0, i - 22), q = Math.min(n - 1, i + 22); y[i] = (s[q + 1] - s[p]) / (q - p + 1); }
        }
        double g = .15, da = ya - y[0], db = yb - y[n - 1];
        for (int i = 0; i < n; i++) y[i] += da * Math.max(0, 1 - i / 90.0) + db * Math.max(0, 1 - (n - 1 - i) / 90.0);
        double[] up = y.clone(), dn = y.clone();
        for (int i = 1; i < n; i++) { up[i] = Math.max(up[i], up[i - 1] - g); dn[i] = Math.min(dn[i], dn[i - 1] + g); }
        for (int i = n - 2; i >= 0; i--) { up[i] = Math.max(up[i], up[i + 1] - g); dn[i] = Math.min(dn[i], dn[i + 1] + g); }
        // la salida de la ciudad también sube poco a poco: si hay un monte delante, se corta o se perfora
        double e = Math.max(.2, Math.abs(ya - yb) / (double) Math.max(1, n - 1) + .02);
        h2 = new int[n]; mode = new byte[n]; quality = new byte[n];
        for (int i = 0; i < n; i++) {
            double v = (up[i] + dn[i]) / 2;
            double lo = Math.max(ya - i * e, yb - (n - 1 - i) * e), hi = Math.min(ya + i * e, yb + (n - 1 - i) * e);
            v = Math.max(lo, Math.min(hi, v));
            h2[i] = (int) Math.round(v * 2);
            mode[i] = v - raw[i] > 5 || raw[i] < t.sea - 1 ? City.BRIDGE : raw[i] - v > 9 ? City.TUNNEL : City.ROAD;
            // cuanto más lejos de las ciudades, peor
            double far = Math.min(1, Math.min(i, n - 1 - i) / 260.0), q = Noise.fbm(seed, i / 95.0, 3.5) + far * .22 - .1;
            quality[i] = (byte) (q < .42 ? 0 : q < .58 ? 1 : q < .66 ? 2 : q < .82 ? 3 : 4);
            if (mode[i] != City.ROAD && quality[i] > 1) quality[i] = 1;
        }
        breakBridges();
        // tramos muy cortos de puente o túnel se funden con el vecino
        for (int i = 0; i < n; ) { int j = i; while (j < n && mode[j] == mode[i]) j++; if (j - i < 9 && i > 0 && mode[i] != City.ROAD) for (int k = i; k < j; k++) mode[k] = mode[i - 1]; i = j; }
    }

    /** Los puentes larguísimos sobre el mar están rotos en el centro: solo quedan pilares. */
    private void breakBridges() {
        for (int i = 0; i < n; ) {
            int j = i;
            while (j < n && mode[j] == City.BRIDGE) j++;
            if (j - i > 170) for (int k = i + 60; k < j - 60; k++) quality[k] = 5;
            i = Math.max(j, i + 1);
        }
    }

    /** Lugares y restos al borde del camino. */
    private void dress(WorldPlan w, City a, City b) {
        Rand r = new Rand(seed);
        for (int i = 60; i < n - 60; i += r.i(70, 190)) {
            if (mode[i] != City.ROAD || a.dist(x[i], z[i]) < 1.25 || b.dist(x[i], z[i]) < 1.25) continue;
            double q = r.d();
            String ty = q < .15 ? "gas" : q < .25 ? "motel" : q < .38 ? "checkpoint" : q < .5 ? "camp" : q < .58 ? "plane" : q < .64 ? "heli" : q < .74 ? "cabin" : q < .8 ? "farm" : q < .86 ? "radio" : q < .91 ? "crater" : q < .96 ? "trailers" : "cemetery";
            List<Pool.Choice> wild = Pool.get().wild;
            if (!wild.isEmpty() && r.chance(.4)) { Pool.Choice c = r.pick(wild); site(w.t, r, i, c.type(), c.w(), c.d()); }
            else { int[] m = Buildings.min(ty); site(w.t, r, i, ty, m[0] + r.i(0, 6), m[1] + r.i(0, 6)); }
        }
        for (int i = 14; i < n - 14; i += r.i(16, 70)) {
            if (quality[i] == 5) continue;
            double q = r.d();
            float tx = x[i + 2] - x[i - 2], tz = z[i + 2] - z[i - 2];
            boolean ns = Math.abs(tz) > Math.abs(tx);
            Direction d = ns ? r.pick(Direction.NORTH, Direction.SOUTH) : r.pick(Direction.EAST, Direction.WEST);
            String ty = q < .45 ? "car" : q < .55 ? "burnt" : q < .63 ? "truck" : q < .7 ? "bus" : q < .76 ? "police" : q < .8 ? "tank" : q < .86 ? "barricade" : q < .93 ? "debris" : "roadsign";
            int len = switch (ty) { case "truck" -> 12; case "bus" -> 11; case "tank" -> 9; case "car", "burnt", "police" -> 6; case "barricade" -> 2; default -> 1; }, wd = switch (ty) { case "tank" -> 5; case "barricade" -> 7; case "debris", "roadsign" -> 1; default -> 3; };
            Rand qr = r.fork(i); // azar aparte: cambiar los vehículos instalados no mueve nada más
            long own = r.next();
            com.fallencities.Vehicles.Spec sp = len == 6 && qr.chance(com.fallencities.FCConfig.VEHICLE_RATE.get()) ? com.fallencities.Vehicles.pick(qr, ns, ns ? 7 : 20, ns ? 20 : 7) : null;
            if (sp != null) { ty = sp.type(); len = ns ? sp.d() : sp.w(); wd = ns ? sp.w() : sp.d(); }
            if (ty.equals("barricade")) d = ns ? Direction.NORTH : Direction.EAST;
            double nx = -tz / Math.hypot(tx, tz), nz = tx / Math.hypot(tx, tz), off = ty.equals("roadsign") ? 5.5 * r.pick(-1, 1) : ty.equals("barricade") ? 0 : r.d(-2.5, 2.5);
            if (sp != null) { double m = Math.max(0, (11 - wd) / 2.0 - .5); off = Math.max(-m, Math.min(m, off)); } // los anchos, centrados
            int pw = ns ? wd : len, pd = ns ? len : wd, px = (int) Math.round(x[i] + nx * off - pw / 2.0), pz = (int) Math.round(z[i] + nz * off - pd / 2.0);
            // solo donde la calzada es llana en todo el largo: nada flota
            boolean flat = (h2[i] & 1) == 0 || len == 1;
            for (int k = Math.max(0, i - len / 2 - 3); k <= Math.min(n - 1, i + len / 2 + 3) && flat && len > 1; k++) flat = h2[k] == h2[i] && mode[k] == mode[i];
            if (flat) props.add(new Prop(ty, px, pz, pw, pd, d, (h2[i] + 1) / 2, own));
        }
    }

    private void site(Terrain t, Rand r, int i, String ty, int w, int d) {
        float tx = x[i + 3] - x[i - 3], tz = z[i + 3] - z[i - 3];
        boolean ns = Math.abs(tz) > Math.abs(tx);
        int side = r.pick(-1, 1);
        for (int k = 0; k < 2; k++, side = -side) {
            int lx = ns ? d : w, lz = ns ? w : d;
            for (int gap = 6; gap <= 16; gap += 5) {
                int x0 = ns ? (int) (side > 0 ? x[i] + gap : x[i] - gap - lx) : (int) x[i] - lx / 2, z0 = ns ? (int) z[i] - lz / 2 : (int) (side > 0 ? z[i] + gap : z[i] - gap - lz);
                int x1 = x0 + lx - 1, z1 = z0 + lz - 1;
                boolean hit = false;
                for (int q = Math.max(0, i - 90); q < Math.min(n, i + 90) && !hit; q++) hit = x[q] > x0 - 6 && x[q] < x1 + 6 && z[q] > z0 - 6 && z[q] < z1 + 6;
                if (hit) continue;
                double lo = 999, hi = -999, sum = 0;
                for (int p = 0; p <= 2; p++) for (int q = 0; q <= 2; q++) { double g = t.at(x0 + lx * p / 2.0, z0 + lz * q / 2.0); lo = Math.min(lo, g); hi = Math.max(hi, g); sum += g; }
                int lv = (int) Math.round(sum / 9);
                if (hi - lo > 8 || lo < t.sea - 1 || Math.abs(lv - h2[i] / 2) > 6) break;
                Direction f = ns ? side > 0 ? Direction.WEST : Direction.EAST : side > 0 ? Direction.NORTH : Direction.SOUTH;
                lots.add(new Lot(x0, z0, x1, z1, f, ty, 1, r.next(), r.d(.3, .8), Terrain.theme(t.biome(x0, lv, z0)), Math.max(lv, t.sea + 1)));
                return;
            }
        }
    }

    private void index() {
        Map<Long, List<Integer>> m = new HashMap<>();
        for (int i = 0; i < n; i += 4) {
            int cx = Math.floorDiv((int) x[i], 16), cz = Math.floorDiv((int) z[i], 16);
            for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) m.computeIfAbsent(Memo.key(cx + a, cz + b), k -> new ArrayList<>()).add(i);
        }
        m.forEach((k, v) -> bucket.put(k, v.stream().mapToInt(i -> i).toArray()));
    }

    public boolean near(int cx, int cz, int m) {
        for (int a = -m; a <= m; a += 2) for (int b = -m; b <= m; b += 2) if (bucket.containsKey(Memo.key(cx + a, cz + b))) return true;
        return false;
    }

    public void sample(Cols c) {
        int cx = Math.floorDiv(c.x0 + Cols.M, 16), cz = Math.floorDiv(c.z0 + Cols.M, 16);
        for (Lot l : lots) {
            if (l.x1 < c.x0 || l.z1 < c.z0 || l.x0 >= c.x0 + Cols.N || l.z0 >= c.z0 + Cols.N) continue;
            for (int q = Math.max(l.z0, c.z0); q <= Math.min(l.z1, c.z0 + Cols.N - 1); q++) for (int p = Math.max(l.x0, c.x0); p <= Math.min(l.x1, c.x0 + Cols.N - 1); p++) if (c.kind[c.i(p, q)] == Cols.NONE) c.set(p, q, Cols.LOT, l.level * 2, 0, 0, l);
        }
        int[] b = bucket.get(Memo.key(cx, cz));
        if (b == null) return;
        double[] best = new double[Cols.N * Cols.N];
        Arrays.fill(best, 1e9);
        for (int s : b) for (int i = s; i < Math.min(n, s + 4); i++) {
            int px = Math.round(x[i]), pz = Math.round(z[i]);
            int i0 = Math.max(0, i - 2), i1 = Math.min(n - 1, i + 2);
            double tx = x[i1] - x[i0], tz = z[i1] - z[i0], l = Math.hypot(tx, tz);
            tx /= l; tz /= l;
            for (int q = Math.max(c.z0, pz - 6); q <= Math.min(c.z0 + Cols.N - 1, pz + 6); q++) for (int p = Math.max(c.x0, px - 6); p <= Math.min(c.x0 + Cols.N - 1, px + 6); p++) {
                double ex = p - x[i], ez = q - z[i], d = ex * ex + ez * ez;
                int k = c.i(p, q);
                // la carretera entra en el último cruce: ahí la acera no cierra el paso
                if ((i == 0 || i == n - 1) && c.kind[k] == Cols.WALK && c.ref[k] instanceof City && Math.abs(ex * -tz + ez * tx) < 4.5 && Math.abs(ex * tx + ez * tz) < 4.5) { c.set(p, q, Cols.LANE, c.h2[k], -1, c.along[k], c.ref[k]); continue; }
                if (d > 5.4 * 5.4) continue;
                if (d >= best[k] || c.kind[k] != Cols.NONE && c.ref[k] != this) continue;
                double lat = ex * -tz + ez * tx;
                int la = (int) Math.round(lat);
                best[k] = d;
                c.set(p, q, mode[i] == City.BRIDGE ? Cols.BRIDGE : mode[i] == City.TUNNEL ? Cols.TUNNEL : Cols.ROAD, h2[i], (Math.max(-5, Math.min(5, la)) + 64) | 5 << 8 | quality[i] << 20, i, this);
            }
        }
    }
}
