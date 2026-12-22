package com.fallencities.plan;

import com.fallencities.build.Buildings;
import com.fallencities.build.Theme;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.Direction;

/** Plano completo de una ciudad: superficie, calles, manzanas, parcelas y metro. Función pura de la semilla y del terreno. */
public final class City {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    public static final byte NONE = 0, ROAD = 1, BRIDGE = 2, TUNNEL = 3;
    /** Ancho total (con aceras) de avenida y calle. */
    public static final int AVE = 17, ST = 11;

    public final long seed;
    public final int cx, cz, R;
    public final String name;
    public final int population;
    public final Theme theme;
    private final Terrain t;
    private final int half, bx, bz, size;
    // superficie suavizada, rejilla de 16
    private final int gn, gx0, gz0;
    private final double[] surf;
    // calles: posición inicial, ancho
    final int[] xs, zs, xw, zw;
    private final short[] colX, colZ;
    final int[][] node;
    final byte[][] v, h;
    final double indAngle;
    public final List<Lot> lots = new ArrayList<>();
    private final Lot[][][] byBlock;
    public final List<Prop> props = new ArrayList<>();
    public final List<Metro> metro = new ArrayList<>();
    public Viaduct viaduct;

    public City(String name, long seed, int cx, int cz, int R, Terrain t) {
        this.seed = seed; this.cx = cx; this.cz = cz; this.R = R; this.t = t;
        Rand r = new Rand(seed);
        this.name = name;
        population = (int) (R * R * (.35 + r.d() * .4));
        half = R + 48; bx = cx - half; bz = cz - half; size = 2 * half + 1;
        theme = Terrain.theme(t.biome(cx, t.near(cx, cz), cz));
        indAngle = r.d(0, Math.PI * 2);
        gx0 = Math.floorDiv(bx, 16) - 1; gz0 = Math.floorDiv(bz, 16) - 1; gn = size / 16 + 4;
        surf = surface();
        int[][] a = lines(r.fork(2), bx, size, cx), b = lines(r.fork(3), bz, size, cz);
        xs = a[0]; xw = a[1]; zs = b[0]; zw = b[1];
        colX = index(xs, xw, bx, size); colZ = index(zs, zw, bz, size);
        node = new int[xs.length][zs.length];
        for (int i = 0; i < xs.length; i++) for (int j = 0; j < zs.length; j++) node[i][j] = (int) Math.round(surf(xs[i] + xw[i] / 2, zs[j] + zw[j] / 2));
        v = new byte[xs.length][zs.length - 1];
        h = new byte[xs.length - 1][zs.length];
        streets(r.fork(4));
        byBlock = new Lot[xs.length - 1][zs.length - 1][];
        blocks(r.fork(5));
        prune();
        transit(r.fork(6));
        furnish(r.fork(7));
    }

    /* ---------- superficie ---------- */

    private double[] surface() {
        double[] raw = new double[gn * gn];
        for (int j = 0; j < gn; j++) for (int i = 0; i < gn; i++) raw[j * gn + i] = Math.max(t.node(gx0 + i, gz0 + j), t.sea + 1);
        double[] s = new double[raw.length], w = new double[25];
        // mediana 5x5: ignora picos y barrancos sueltos
        for (int j = 0; j < gn; j++) for (int i = 0; i < gn; i++) {
            int n = 0;
            for (int q = -2; q <= 2; q++) for (int p = -2; p <= 2; p++) if (i + p >= 0 && i + p < gn && j + q >= 0 && j + q < gn) w[n++] = raw[(j + q) * gn + i + p];
            Arrays.sort(w, 0, n);
            s[j * gn + i] = w[n / 2];
        }
        for (int k = 0; k < 3; k++) {
            double[] o = s.clone();
            for (int j = 0; j < gn; j++) for (int i = 0; i < gn; i++) {
                double sum = 0; int n = 0;
                for (int q = -1; q <= 1; q++) for (int p = -1; p <= 1; p++) if (i + p >= 0 && i + p < gn && j + q >= 0 && j + q < gn) { sum += o[(j + q) * gn + i + p]; n++; }
                s[j * gn + i] = sum / n;
            }
        }
        // pendiente máxima
        double max = 3.2;
        for (int k = 0; k < 50; k++) {
            boolean ch = false;
            for (int j = 0; j < gn; j++) for (int i = 0; i < gn; i++) {
                int c = j * gn + i;
                for (int q = 0; q < 2; q++) {
                    if (q == 0 && i + 1 >= gn || q == 1 && j + 1 >= gn) continue;
                    int o = q == 0 ? c + 1 : c + gn;
                    double d = s[c] - s[o];
                    if (Math.abs(d) > max) { double f = (Math.abs(d) - max) / 2 * Math.signum(d); s[c] -= f; s[o] += f; ch = true; }
                }
            }
            if (!ch) break;
        }
        return s;
    }

    public double surf(double x, double z) {
        double fx = x / 16 - gx0, fz = z / 16 - gz0;
        int i = Math.max(0, Math.min(gn - 2, (int) fx)), j = Math.max(0, Math.min(gn - 2, (int) fz));
        fx = Math.max(0, Math.min(1, fx - i)); fz = Math.max(0, Math.min(1, fz - j));
        double a = surf[j * gn + i] * (1 - fx) + surf[j * gn + i + 1] * fx, b = surf[(j + 1) * gn + i] * (1 - fx) + surf[(j + 1) * gn + i + 1] * fx;
        return a * (1 - fz) + b * fz;
    }

    /** 0 en el centro, 1 en el borde; el contorno es irregular. */
    public double dist(double x, double z) {
        double dx = x - cx, dz = z - cz, a = Math.atan2(dz, dx);
        double k = .82 + .3 * Noise.n2(seed ^ 0x77, Math.cos(a) * 1.7 + 9, Math.sin(a) * 1.7 + 9);
        return Math.hypot(dx, dz) / (R * k);
    }

    public boolean near(int x, int z, int m) { return Math.abs(x - cx) <= half + m && Math.abs(z - cz) <= half + m; }

    /* ---------- calles ---------- */

    private static int[][] lines(Rand r, int from, int size, int c) {
        List<Integer> p = new ArrayList<>(), w = new ArrayList<>();
        p.add(c - AVE / 2); w.add(AVE);
        int k = 1;
        for (int x = c + AVE / 2 + 1; ; k++) { x += r.i(38, 58); int q = k % 3 == 0 ? AVE : ST; if (x + q > from + size) break; p.add(x); w.add(q); x += q; }
        k = 1;
        for (int x = c - AVE / 2; ; k++) { int q = k % 3 == 0 ? AVE : ST; x -= r.i(38, 58) + q; if (x < from) break; p.add(0, x); w.add(0, q); }
        return new int[][]{p.stream().mapToInt(i -> i).toArray(), w.stream().mapToInt(i -> i).toArray()};
    }

    /** Por cada desplazamiento: i >= 0 calle i; negativo ~i manzana i (entre calle i e i+1); MIN fuera. */
    private static short[] index(int[] s, int[] w, int from, int size) {
        short[] c = new short[size];
        Arrays.fill(c, Short.MIN_VALUE);
        for (int i = 0; i < s.length; i++) {
            for (int k = 0; k < w[i]; k++) c[s[i] - from + k] = (short) i;
            if (i + 1 < s.length) for (int x = s[i] + w[i]; x < s[i + 1]; x++) c[x - from] = (short) ~i;
        }
        return c;
    }

    int mx(int i) { return xs[i] + xw[i] / 2; }

    int mz(int j) { return zs[j] + zw[j] / 2; }

    private byte mode(int x0, int z0, int h0, int x1, int z1, int h1, boolean ave) {
        int n = Math.max(2, (Math.abs(x1 - x0) + Math.abs(z1 - z0)) / 12), hill = 0, low = 0;
        for (int k = 0; k <= n; k++) {
            double f = k / (double) n, g = t.at(x0 + (x1 - x0) * f, z0 + (z1 - z0) * f), y = h0 + (h1 - h0) * f;
            if (g - y > 9) hill++;
            if (y - g > 7) low++;
        }
        if (hill > n * .3) return ave ? TUNNEL : NONE;
        if (low > n * .3) return ave ? BRIDGE : NONE;
        return ROAD;
    }

    private void streets(Rand r) {
        for (int i = 0; i < xs.length; i++) for (int j = 0; j < zs.length; j++) {
            boolean ax = xw[i] == AVE, az = zw[j] == AVE;
            if (j + 1 < zs.length) {
                double d = Math.max(dist(mx(i), mz(j)), dist(mx(i), mz(j + 1)));
                if (d < (ax ? 1.06 : 1) && !(d > .6 && !ax && r.chance((d - .5) * .45))) v[i][j] = mode(mx(i), mz(j), node[i][j], mx(i), mz(j + 1), node[i][j + 1], ax);
            }
            if (i + 1 < xs.length) {
                double d = Math.max(dist(mx(i), mz(j)), dist(mx(i + 1), mz(j)));
                if (d < (az ? 1.06 : 1) && !(d > .6 && !az && r.chance((d - .5) * .45))) h[i][j] = mode(mx(i), mz(j), node[i][j], mx(i + 1), mz(j), node[i + 1][j], az);
            }
        }
        // las calles sueltas sin conexión con el centro se eliminan
        boolean[][] ok = new boolean[xs.length][zs.length];
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        int ci = 0, cj = 0;
        for (int i = 0; i < xs.length; i++) if (Math.abs(mx(i) - cx) < Math.abs(mx(ci) - cx)) ci = i;
        for (int j = 0; j < zs.length; j++) if (Math.abs(mz(j) - cz) < Math.abs(mz(cj) - cz)) cj = j;
        q.add(new int[]{ci, cj}); ok[ci][cj] = true;
        while (!q.isEmpty()) {
            int[] c = q.poll();
            int i = c[0], j = c[1];
            if (j + 1 < zs.length && v[i][j] != 0 && !ok[i][j + 1]) { ok[i][j + 1] = true; q.add(new int[]{i, j + 1}); }
            if (j > 0 && v[i][j - 1] != 0 && !ok[i][j - 1]) { ok[i][j - 1] = true; q.add(new int[]{i, j - 1}); }
            if (i + 1 < xs.length && h[i][j] != 0 && !ok[i + 1][j]) { ok[i + 1][j] = true; q.add(new int[]{i + 1, j}); }
            if (i > 0 && h[i - 1][j] != 0 && !ok[i - 1][j]) { ok[i - 1][j] = true; q.add(new int[]{i - 1, j}); }
        }
        for (int i = 0; i < xs.length; i++) for (int j = 0; j < zs.length; j++) if (!ok[i][j]) { if (j < v[i].length) v[i][j] = 0; if (i < h.length) h[i][j] = 0; }
    }

    /** Quita puentes y calles que no llevan a ninguna parcela. Las dos avenidas centrales se quedan: ahí enganchan las carreteras. */
    private void prune() {
        int ci = nearest(xs, xw, cx), cj = nearest(zs, zw, cz);
        for (boolean again = true, first = true; again; first = false) {
            again = false;
            for (int i = 0; i < xs.length; i++) for (int j = 0; j < zs.length; j++) {
                if (j < v[i].length && v[i][j] != 0 && i != ci && !built(i - 1, j) && !built(i, j) && (first && v[i][j] != ROAD || degree(i, j) < 2 || degree(i, j + 1) < 2)) { v[i][j] = 0; again = true; }
                if (i < h.length && h[i][j] != 0 && j != cj && !built(i, j - 1) && !built(i, j) && (first && h[i][j] != ROAD || degree(i, j) < 2 || degree(i + 1, j) < 2)) { h[i][j] = 0; again = true; }
            }
        }
    }

    private boolean built(int i, int j) { return i >= 0 && j >= 0 && i < byBlock.length && j < byBlock[0].length && byBlock[i][j].length > 0; }

    private int degree(int i, int j) {
        return (j < v[i].length && v[i][j] != 0 ? 1 : 0) + (j > 0 && v[i][j - 1] != 0 ? 1 : 0) + (i < h.length && h[i][j] != 0 ? 1 : 0) + (i > 0 && h[i - 1][j] != 0 ? 1 : 0);
    }

    private boolean live(int i, int j) {
        return j < v[i].length && v[i][j] != 0 || j > 0 && v[i][j - 1] != 0 || i < h.length && h[i][j] != 0 || i > 0 && h[i - 1][j] != 0;
    }

    /** Altura (en medios bloques) del eje de una calle. */
    private int streetH2(boolean vert, int i, int j, int at) {
        int a = vert ? zs[j] + zw[j] : xs[i] + xw[i], b = vert ? zs[j + 1] - 1 : xs[i + 1] - 1;
        double f = b <= a ? 0 : Math.max(0, Math.min(1, (at - a + .5) / (b - a + 1.0)));
        int p = node[i][j], q = vert ? node[i][j + 1] : node[i + 1][j];
        return (int) Math.round((p + (q - p) * f) * 2);
    }

    /* ---------- parcelas ---------- */

    private record Want(String type, double d0, double d1, boolean ind, int n) {}

    private void blocks(Rand r) {
        double k = Math.max(.5, R / 360.0);
        List<Want> want = new ArrayList<>(List.of(
                new Want("hospital", .2, .6, false, 1), new Want("police", .15, .6, false, R > 340 ? 2 : 1), new Want("fire", .3, .7, false, 1), new Want("mall", .25, .65, false, 1),
                new Want("school", .3, .85, false, (int) Math.round(1.6 * k)), new Want("church", .2, .8, false, (int) Math.round(1.7 * k)), new Want("library", .08, .45, false, 1), new Want("cinema", .08, .5, false, 1),
                new Want("fallen", .06, .4, false, (int) Math.round(2 * k)), new Want("park", .1, .8, false, (int) Math.round(3 * k)), new Want("parking", .15, .6, false, (int) Math.round(2 * k)), new Want("gas", .3, .95, false, (int) Math.round(2.4 * k)),
                new Want("power", .55, .95, true, 1), new Want("factory", .5, .92, true, (int) Math.round(1.6 * k)), new Want("warehouse", .45, .95, true, (int) Math.round(1.6 * k)), new Want("containers", .5, .95, true, (int) Math.round(1.6 * k)),
                new Want("mill", .4, .95, false, 1), new Want("camp", .35, .9, false, (int) Math.round(1.5 * k)), new Want("checkpoint", .3, 1, false, (int) Math.round(1.8 * k)), new Want("plane", .3, 1, false, 1),
                new Want("heli", .15, .9, false, (int) Math.round(1.2 * k)), new Want("crater", .1, .8, false, (int) Math.round(2.5 * k)), new Want("cemetery", .5, .95, false, 1), new Want("motel", .6, 1, false, 1),
                new Want("trailers", .65, 1, false, (int) Math.round(1.5 * k)), new Want("water_tower", .5, .95, false, (int) Math.round(1.3 * k)), new Want("radio", .55, 1, false, 1), new Want("farm", .85, 1.1, false, (int) Math.round(3 * k))));
        int nx = xs.length - 1, nz = zs.length - 1;
        List<int[]> free = new ArrayList<>();
        for (int i = 0; i < nx; i++) for (int j = 0; j < nz; j++) if (active(i, j) != 0) free.add(new int[]{i, j});
        for (int q = free.size() - 1; q > 0; q--) java.util.Collections.swap(free, q, r.i(q + 1));
        String[][] pick = new String[nx][nz];
        // lo imprescindible va primero; el resto se sortea y nunca ocupa más de un tercio de las manzanas
        int must = 14, room = free.size() * 36 / 100;
        List<Want> tail = new ArrayList<>(want.subList(must, want.size()));
        for (int q = tail.size() - 1; q > 0; q--) java.util.Collections.swap(tail, q, r.i(q + 1));
        want = new ArrayList<>(want.subList(0, must));
        want.addAll(tail);
        int start = free.size();
        for (Want w : want) {
            if (start - free.size() >= room) break;
            int[] min = Buildings.min(w.type);
            for (int c = 0; c < w.n && start - free.size() < room; c++) for (int f = 0; f < free.size(); f++) {
                int i = free.get(f)[0], j = free.get(f)[1], x0 = xs[i] + xw[i], z0 = zs[j] + zw[j], bw = xs[i + 1] - x0, bd = zs[j + 1] - z0;
                double x = x0 + bw / 2.0, z = z0 + bd / 2.0, d = dist(x, z);
                if (d < w.d0 || d > w.d1) continue;
                if (w.ind && Math.cos(Math.atan2(z - cz, x - cx) - indAngle) < .35) continue;
                boolean ns = (active(i, j) & 3) != 0;
                if ((ns ? bw : bd) < min[0] || (ns ? bd : bw) < min[1]) continue;
                pick[i][j] = w.type;
                free.remove(f);
                break;
            }
        }
        for (int i = 0; i < nx; i++) for (int j = 0; j < nz; j++) {
            int act = active(i, j);
            byBlock[i][j] = new Lot[0];
            if (act == 0) continue;
            List<Lot> l = new ArrayList<>();
            split(r, l, i, j, act, pick[i][j]);
            byBlock[i][j] = l.toArray(new Lot[0]);
            lots.addAll(l);
        }
    }

    /** Lados con calle: 1 norte, 2 sur, 4 oeste, 8 este. */
    private int active(int i, int j) {
        return (h[i][j] == ROAD ? 1 : 0) | (h[i][j + 1] == ROAD ? 2 : 0) | (v[i][j] == ROAD ? 4 : 0) | (v[i + 1][j] == ROAD ? 8 : 0);
    }

    private void split(Rand r, List<Lot> out, int i, int j, int act, String special) {
        int x0 = xs[i] + xw[i], z0 = zs[j] + zw[j], x1 = xs[i + 1] - 1, z1 = zs[j + 1] - 1;
        double d = dist((x0 + x1) / 2.0, (z0 + z1) / 2.0);
        boolean ns = (act & 3) != 0 && ((act & 12) == 0 || r.chance(.5) || special != null);
        Direction a = ns ? (act & 1) != 0 ? N : S : (act & 4) != 0 ? W : E;
        if (ns && (act & 3) == 3 && r.chance(.5)) a = S;
        if (!ns && (act & 12) == 12 && r.chance(.5)) a = E;
        boolean both = ns ? (act & 3) == 3 : (act & 12) == 12;
        int len = ns ? x1 - x0 + 1 : z1 - z0 + 1, dep = ns ? z1 - z0 + 1 : x1 - x0 + 1;
        if (special != null) {
            int[] min = Buildings.min(special);
            int w = Math.min(len, min[0] + 14), q = Math.min(dep, min[1] + 14);
            if (len - w < 11) w = len;
            if (dep - q < 15) q = dep;
            if (w > 52) w = 52;
            if (q > 52) q = 52;
            boolean left = r.chance(.5);
            int u0 = left ? 0 : len - w;
            put(out, i, j, ns, a, x0, z0, x1, z1, u0, w, q, special, 3, d, r);
            if (len - w >= 11) row(out, i, j, ns, a, x0, z0, x1, z1, left ? w : 0, len - w, q, d, r);
            if (dep - q >= 14) {
                Direction b = a.getOpposite();
                if (both) row(out, i, j, ns, b, x0, z0, x1, z1, 0, len, dep - q, d, r);
            }
            return;
        }
        int need = d < .25 ? 21 : d < .55 ? 15 : 21;
        if (both && dep >= need * 2) {
            int q = dep / 2;
            row(out, i, j, ns, a, x0, z0, x1, z1, 0, len, q, d, r);
            row(out, i, j, ns, a.getOpposite(), x0, z0, x1, z1, 0, len, dep - q, d, r);
        } else {
            int q = Math.min(dep, d < .25 ? 34 : d < .55 ? 24 : 32);
            if (dep - q < 9) q = dep;
            row(out, i, j, ns, a, x0, z0, x1, z1, 0, len, q, d, r);
        }
    }

    /** Fila de parcelas a lo largo de un lado. u = desplazamiento por el frente. */
    private void row(List<Lot> out, int i, int j, boolean ns, Direction f, int x0, int z0, int x1, int z1, int u0, int len, int dep, double d, Rand r) {
        int u = u0, end = u0 + len;
        double ind = Math.cos(Math.atan2((z0 + z1) / 2.0 - cz, (x0 + x1) / 2.0 - cx) - indAngle);
        while (end - u >= 9) {
            int lo = d < .25 ? 20 : d < .55 ? 10 : 17, hi = d < .25 ? 30 : d < .55 ? 18 : 24;
            int w = Math.min(end - u, r.i(lo, hi));
            if (end - u - w < lo) w = end - u;
            if (w > hi + 12) w = (end - u) / 2;
            String ty;
            int fl;
            if (d < .25) {
                double q = r.d();
                fl = 6 + (int) Math.round((1 - d / .25) * (R > 260 ? 13 : 7)) + r.i(-2, 4);
                ty = q < .3 ? "office" : q < .46 ? "flats" : q < .54 ? "hotel" : q < .72 ? "office_hurt" : q < .84 ? "office_cut" : q < .89 ? "skeleton" : q < .94 ? "leaning" : "ruin";
                if (w < 19 || dep < 21) { ty = "shop"; fl = r.i(3, 5); }
                if (ty.equals("leaning")) fl = Math.min(fl, 12);
            } else if (d < .55) {
                fl = Math.max(1, (int) Math.round(4.6 - d * 5 + r.i(-1, 1)));
                ty = r.chance(.1) ? "ruin" : "shop";
                if (w >= 19 && dep >= 21 && r.chance(.45)) { ty = r.pick("flats", "flats", "office", "hotel", "office_hurt"); fl = r.i(4, 7); }
            } else {
                fl = 2;
                double q = r.d();
                ty = q < (d - .55) * .5 ? "green" : q < .9 ? "house" : "ruin";
                if (d > .85 && r.chance(.4)) ty = "cabin";
                if (w < 15 || dep < 21) ty = r.chance(.5) ? "shop" : "green";
                if (ty.equals("shop")) fl = r.i(0, 1);
                if (ind > .55 && r.chance(.35) && w >= 22 && dep >= 24) ty = r.pick("warehouse", "containers");
            }
            put(out, i, j, ns, f, x0, z0, x1, z1, u, w, dep, ty, fl, d, r);
            u += w;
        }
    }

    private void put(List<Lot> out, int i, int j, boolean ns, Direction f, int x0, int z0, int x1, int z1, int u, int w, int dep, String type, int floors, double d, Rand r) {
        int a0, b0, a1, b1;
        if (ns) { a0 = x0 + u; a1 = a0 + w - 1; if (f == N) { b0 = z0; b1 = z0 + dep - 1; } else { b1 = z1; b0 = z1 - dep + 1; } }
        else { b0 = z0 + u; b1 = b0 + w - 1; if (f == W) { a0 = x0; a1 = x0 + dep - 1; } else { a1 = x1; a0 = x1 - dep + 1; } }
        int mid = ns ? (a0 + a1) / 2 : (b0 + b1) / 2;
        int h2 = ns ? streetH2(false, i, f == N ? j : j + 1, mid) : streetH2(true, f == W ? i : i + 1, j, mid);
        int level = (h2 + 1) / 2 + (d < .55 ? 1 : 0);
        // si el terreno no acompaña se deja natural en vez de excavar
        int bad = 0, n = 0;
        double worst = 0;
        for (int p = 0; p <= 3; p++) for (int q = 0; q <= 3; q++) {
            double g = t.at(a0 + (a1 - a0) * p / 3.0, b0 + (b1 - b0) * q / 3.0), e = g - level;
            n++;
            if (e > 8 || e < -9) bad++;
            worst = Math.max(worst, e);
        }
        if (bad > 3 || worst > 13) return;
        double decay = Math.max(.12, Math.min(.95, .3 + .55 * Noise.fbm(seed ^ 0x33, a0 / 90.0, b0 / 90.0) + (d < .25 ? .1 : 0) - (d > .7 ? .08 : 0) + r.d(-.12, .12)));
        out.add(new Lot(a0, b0, a1, b1, f, type, floors, r.next(), decay, theme, level));
    }

    /* ---------- metro y viaducto ---------- */

    private void transit(Rand r) {
        if (R >= 210) {
            int cj = nearest(zs, zw, cz), ci = nearest(xs, xw, cx);
            Metro a = line(r, true, cj, 0);
            if (a != null) metro.add(a);
            if (R >= 300) { Metro b = line(r, false, ci, a == null ? 0 : a.y - 10); if (b != null) metro.add(b); }
        }
        if (R >= 260) {
            List<int[]> c = new ArrayList<>();
            for (int i = 0; i < xs.length; i++) if (xw[i] == AVE && Math.abs(mx(i) - cx) > 30 && Math.abs(mx(i) - cx) < R * .6) c.add(new int[]{0, i});
            for (int j = 0; j < zs.length; j++) if (zw[j] == AVE && Math.abs(mz(j) - cz) > 30 && Math.abs(mz(j) - cz) < R * .6) c.add(new int[]{1, j});
            if (!c.isEmpty()) viaduct = viaduct(r.pick(c), r);
        }
    }

    private static int nearest(int[] s, int[] w, int c) {
        int b = -1;
        for (int i = 0; i < s.length; i++) if (w[i] == AVE && (b < 0 || Math.abs(s[i] + w[i] / 2 - c) < Math.abs(s[b] + w[b] / 2 - c))) b = i;
        return b;
    }

    /** Tramo continuo de avenida desde el centro. Devuelve {desde, hasta} en índices de cruce. */
    private int[] span(boolean alongX, int k) {
        int n = alongX ? xs.length : zs.length, c = 0;
        for (int i = 0; i < n; i++) if (Math.abs(alongX ? mx(i) - cx : mz(i) - cz) < Math.abs(alongX ? mx(c) - cx : mz(c) - cz)) c = i;
        int a = c, b = c;
        while (a > 0 && (alongX ? h[a - 1][k] : v[k][a - 1]) == ROAD) a--;
        while (b < n - 1 && (alongX ? h[b][k] : v[k][b]) == ROAD) b++;
        return new int[]{a, b};
    }

    private Metro line(Rand r, boolean alongX, int k, int maxY) {
        int[] s = span(alongX, k);
        if (s[1] - s[0] < 3) return null;
        int u0 = alongX ? mx(s[0]) : mz(s[0]), u1 = alongX ? mx(s[1]) : mz(s[1]), min = 999;
        for (int i = s[0]; i <= s[1]; i++) min = Math.min(min, alongX ? node[i][k] : node[k][i]);
        int y = min - 22;
        if (maxY != 0) y = Math.min(y, maxY);
        if (y < -40) return null;
        Metro m = new Metro(this, alongX, alongX ? mz(k) : mx(k), u0, u1, y, r.next());
        // estaciones centradas en manzanas, separadas al menos 120
        int last = -999;
        for (int i = s[0]; i < s[1]; i++) {
            int a = alongX ? xs[i] + xw[i] : zs[i] + zw[i], b = alongX ? xs[i + 1] : zs[i + 1], mid = (a + b) / 2;
            if (mid - last < 120 || mid - u0 < 24 || u1 - mid < 24) continue;
            m.add(mid, Names.station(r));
            last = mid;
        }
        return m.stations.isEmpty() ? null : m;
    }

    private Viaduct viaduct(int[] c, Rand r) {
        boolean alongX = c[0] == 1;
        int k = c[1];
        int[] s = span(alongX, k);
        if (s[1] - s[0] < 3) return null;
        int u0 = (alongX ? mx(s[0]) : mz(s[0])) + 6, u1 = (alongX ? mx(s[1]) : mz(s[1])) - 6;
        return new Viaduct(this, alongX, alongX ? mz(k) : mx(k), u0, u1, r.next());
    }

    /** Altura del suelo de la avenida en un punto de su eje. */
    public int axisY(boolean alongX, int line, int u) {
        int o = u - (alongX ? bx : bz);
        short c = o < 0 || o >= size ? Short.MIN_VALUE : (alongX ? colX : colZ)[o];
        int q = (alongX ? colZ : colX)[line - (alongX ? bz : bx)];
        if (c == Short.MIN_VALUE || q < 0) return (int) surf(alongX ? u : line, alongX ? line : u);
        if (c >= 0) return alongX ? node[c][q] : node[q][c];
        return (alongX ? streetH2(false, ~c, q, u) : streetH2(true, q, ~c, u)) / 2;
    }

    /* ---------- mobiliario ---------- */

    private void furnish(Rand r) {
        for (int i = 0; i < xs.length; i++) for (int j = 0; j < zs.length; j++) {
            if (j < v[i].length && v[i][j] == ROAD) segment(r, true, i, j);
            if (i < h.length && h[i][j] == ROAD) segment(r, false, i, j);
        }
    }

    private void segment(Rand r, boolean vert, int i, int j) {
        int a = vert ? zs[j] + zw[j] : xs[i] + xw[i], b = vert ? zs[j + 1] - 1 : xs[i + 1] - 1, w = vert ? xw[i] : zw[j], c = vert ? mx(i) : mz(j);
        double d = dist(vert ? c : (a + b) / 2.0, vert ? (a + b) / 2.0 : c);
        int hw = w / 2, walk = w == AVE ? 3 : 2;
        // farolas alternas
        for (int u = a + 4, k = 0; u < b - 2; u += 13, k++) {
            int o = (k & 1) == 0 ? hw - walk + 1 : -(hw - walk + 1);
            if (r.chance(d < .55 ? .85 : .5)) prop(r, "lamp", vert, c + o, u, 1, 1, vert ? o > 0 ? W : E : o > 0 ? N : S);
        }
        // vehículos
        int cars = (int) Math.round((b - a) / 16.0 * (d < .3 ? 1.5 : d < .55 ? 1.1 : .45) * r.d(.4, 1.5));
        boolean via = false;
        for (int k = 0; k < cars; k++) {
            double q = r.d();
            String ty = q < .72 ? "car" : q < .8 ? "burnt" : q < .85 ? "police" : q < .89 ? "ambulance" : q < .95 ? "bus" : "truck";
            boolean cross = r.chance(.16) && !ty.equals("bus") && !ty.equals("truck");
            int cl = ty.equals("bus") ? 11 : ty.equals("truck") ? 12 : 6, lanes = hw - walk;
            int o = w == AVE ? r.pick(-1, 1) * r.pick(2, lanes - 1) : r.i(-(lanes - 1), lanes - 1);
            if (cross) o = 0;
            int u = r.i(a + 1, Math.max(a + 1, b - cl - 1));
            Direction dir = vert ^ cross ? r.pick(N, S) : r.pick(E, W);
            int cw = vert ^ cross ? 3 : cl, cd = vert ^ cross ? cl : 3;
            prop(r, ty, vert, (vert ? c + o - cw / 2 : c + o - cd / 2), u, cw, cd, dir);
        }
        // detalles de acera y barricadas
        int bits = (int) ((b - a) / 9.0 * r.d(.5, 1.6));
        for (int k = 0; k < bits; k++) {
            int side = r.pick(-1, 1), o = side * (hw - (r.chance(.6) ? 0 : 1));
            Direction in = vert ? side > 0 ? W : E : side > 0 ? N : S;
            prop(r, r.pick("bench", "trash", "hydrant", "tree", "tree", "post", "debris", "debris", "trash", d < .55 ? "kiosk" : "tree"), vert, c + o, r.i(a + 1, b - 2), 1, 1, in);
        }
        if (r.chance(.1)) prop(r, "barricade", vert, c - (hw - walk), r.i(a + 6, Math.max(a + 6, b - 8)), vert ? 2 * (hw - walk) + 1 : 2, vert ? 2 : 2 * (hw - walk) + 1, vert ? N : E);
        if (r.chance(d < .3 ? .2 : .06)) prop(r, "collapse", vert, c - 4, r.i(a + 6, Math.max(a + 6, b - 16)), 9, 9, N);
        if (d < .7 && r.chance(.35)) prop(r, "busstop", vert, c + hw * r.pick(-1, 1), r.i(a + 5, Math.max(a + 5, b - 9)), vert ? 1 : 4, vert ? 4 : 1, vert ? N : E);
    }

    private void prop(Rand r, String type, boolean vert, int across, int along, int w, int d, Direction dir) {
        int x = vert ? across : along, z = vert ? along : across;
        for (int k = props.size() - 1, n = 0; k >= 0 && n < 40; k--, n++) { Prop p = props.get(k); if (p.w() * p.d() > 1 && w * d > 1 && x < p.x() + p.w() + 1 && x + w + 1 > p.x() && z < p.z() + p.d() + 1 && z + d + 1 > p.z()) return; }
        // apoyo: la altura más alta bajo el objeto
        int y = -999;
        for (int a = 0; a <= 1; a++) for (int b = 0; b <= 1; b++) { int q = at(x + a * (w - 1), z + b * (d - 1)); if (q != Integer.MIN_VALUE) y = Math.max(y, (q + 1) / 2); }
        if (y > -900) props.add(new Prop(type, x, z, w, d, dir, y, r.next()));
    }

    /** Altura planeada en medios bloques o MIN si no hay calle. */
    private int at(int x, int z) {
        int ox = x - bx, oz = z - bz;
        if (ox < 0 || oz < 0 || ox >= size || oz >= size) return Integer.MIN_VALUE;
        short a = colX[ox], b = colZ[oz];
        if (a == Short.MIN_VALUE || b == Short.MIN_VALUE) return Integer.MIN_VALUE;
        if (a >= 0 && b >= 0) return live(a, b) ? node[a][b] * 2 : Integer.MIN_VALUE;
        if (a >= 0) { int j = ~b, o = Math.abs(x - mx(a)), hw = xw[a] / 2; return v[a][j] == 0 ? Integer.MIN_VALUE : streetH2(true, a, j, z) + (o > hw - (xw[a] == AVE ? 3 : 2) ? 1 : 0); }
        if (b >= 0) { int i = ~a, o = Math.abs(z - mz(b)), hw = zw[b] / 2; return h[i][b] == 0 ? Integer.MIN_VALUE : streetH2(false, i, b, x) + (o > hw - (zw[b] == AVE ? 3 : 2) ? 1 : 0); }
        return Integer.MIN_VALUE;
    }

    /* ---------- consulta por columnas ---------- */

    public void sample(Cols c) {
        if (!near(c.x0 + Cols.N / 2, c.z0 + Cols.N / 2, Cols.N)) return;
        for (int z = c.z0; z < c.z0 + Cols.N; z++) for (int x = c.x0; x < c.x0 + Cols.N; x++) {
            int ox = x - bx, oz = z - bz;
            if (ox < 0 || oz < 0 || ox >= size || oz >= size) continue;
            short a = colX[ox], b = colZ[oz];
            if (a == Short.MIN_VALUE || b == Short.MIN_VALUE) continue;
            if (a >= 0 && b >= 0) cross(c, x, z, a, b);
            else if (a >= 0) street(c, x, z, true, a, ~b);
            else if (b >= 0) street(c, x, z, false, ~a, b);
            else {
                Lot[] l = byBlock[~a][~b];
                boolean hit = false;
                for (Lot q : l) if (q.has(x, z)) { c.set(x, z, Cols.LOT, q.level * 2, 0, 0, q); hit = true; break; }
                // patio interior de la manzana
                if (!hit && l.length > 0) {
                    int g = (int) Math.round(surf(x, z));
                    if (Math.abs(t.at(x, z) - g) < 7) c.set(x, z, Cols.GREEN, g * 2, 0, 0, this);
                }
            }
        }
    }

    private void cross(Cols c, int x, int z, int i, int j) {
        if (!live(i, j)) return;
        int dx = Math.abs(x - mx(i)), dz = Math.abs(z - mz(j)), lx = xw[i] / 2 - (xw[i] == AVE ? 3 : 2), lz = zw[j] / 2 - (zw[j] == AVE ? 3 : 2);
        double d = dist(x, z);
        boolean walk = dx > lx && dz > lz;
        // si falta un brazo, la acera cierra el lado
        if (!walk && dx > lx) walk = x > mx(i) ? i >= h.length || h[i][j] == 0 : i == 0 || h[i - 1][j] == 0;
        if (!walk && dz > lz) walk = z > mz(j) ? j >= v[i].length || v[i][j] == 0 : j == 0 || v[i][j - 1] == 0;
        c.set(x, z, walk ? Cols.WALK : Cols.LANE, node[i][j] * 2, -1, d < .55 ? 0 : 1, this);
    }

    private void street(Cols c, int x, int z, boolean vert, int i, int j) {
        byte m = vert ? v[i][j] : h[i][j];
        int off = vert ? x - mx(i) : z - mz(j), w = vert ? xw[i] : zw[j], hw = w / 2, o = Math.abs(off);
        if (m == 0) {
            // calle borrada entre dos manzanas vivas: pasillo verde
            int i2 = vert ? i - 1 : i, j2 = vert ? j : j - 1;
            boolean p = i2 >= 0 && j2 >= 0 && i2 < byBlock.length && j2 < byBlock[0].length && byBlock[i2][j2].length > 0, q = i < byBlock.length && j < byBlock[0].length && byBlock[i][j].length > 0;
            if (p && q) { int g = (int) Math.round(surf(x, z)); if (Math.abs(t.at(x, z) - g) < 7) c.set(x, z, Cols.GREEN, g * 2, 0, 0, this); }
            return;
        }
        int u = vert ? z : x, h2 = streetH2(vert, i, j, u), from = vert ? zs[j] + zw[j] : xs[i] + xw[i], to = vert ? zs[j + 1] - 1 : xs[i + 1] - 1;
        int walk = w == AVE ? 3 : 2, edge = Math.min(u - from, to - u);
        double d = dist(x, z);
        byte k = m == BRIDGE ? Cols.BRIDGE : m == TUNNEL ? Cols.TUNNEL : o > hw - walk ? Cols.WALK : w == AVE && o == 0 && edge > 2 ? Cols.MEDIAN : Cols.LANE;
        // aux: desplazamiento con signo + 64, y ancho; along: distancia al cruce y zona
        c.set(x, z, k, h2, (off + 64) | (hw << 8) | (vert ? 1 << 16 : 0), edge << 1 | (d < .55 ? 0 : 1), this);
    }

    /** Extremos de avenida que llegan al borde, para enganchar carreteras: {x, z, y, dirX, dirZ}. */
    public List<int[]> gates() {
        List<int[]> g = new ArrayList<>();
        int ci = nearest(xs, xw, cx), cj = nearest(zs, zw, cz);
        int[] a = span(true, cj), b = span(false, ci);
        g.add(new int[]{xs[a[0]] - 1, mz(cj), node[a[0]][cj], -1, 0});
        g.add(new int[]{xs[a[1]] + xw[a[1]], mz(cj), node[a[1]][cj], 1, 0});
        g.add(new int[]{mx(ci), zs[b[0]] - 1, node[ci][b[0]], 0, -1});
        g.add(new int[]{mx(ci), zs[b[1]] + zw[b[1]], node[ci][b[1]], 0, 1});
        return g;
    }

    /** Cruces con alcantarilla debajo. */
    public boolean sewer(boolean vert, int i, int j) {
        return (vert ? v[i][j] : h[i][j]) == ROAD && dist(vert ? mx(i) : (mx(i) + mx(i + 1)) / 2.0, vert ? (mz(j) + mz(j + 1)) / 2.0 : mz(j)) < .72;
    }

    public short ix(int x) { int o = x - bx; return o < 0 || o >= size ? Short.MIN_VALUE : colX[o]; }

    public short iz(int z) { int o = z - bz; return o < 0 || o >= size ? Short.MIN_VALUE : colZ[o]; }

    public int centerX(int i) { return mx(i); }

    public int centerZ(int j) { return mz(j); }

    public int streetsX() { return xs.length; }

    public int streetsZ() { return zs.length; }

    public int streetFromX(int i) { return xs[i] + xw[i]; }

    public int streetFromZ(int j) { return zs[j] + zw[j]; }

    public int nodeY(int i, int j) { return node[i][j]; }

    public int streetY(boolean vert, int i, int j, int at) { return Math.floorDiv(streetH2(vert, i, j, at), 2); }

    public boolean sewerNode(int i, int j) {
        return j < v[i].length && sewer(true, i, j) || j > 0 && sewer(true, i, j - 1) || i < h.length && sewer(false, i, j) || i > 0 && sewer(false, i - 1, j);
    }
}
