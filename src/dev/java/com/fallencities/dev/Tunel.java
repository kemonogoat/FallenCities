package com.fallencities.dev;

import com.fallencities.plan.City;
import com.fallencities.plan.Cols;
import com.fallencities.plan.Road;
import com.fallencities.plan.WorldPlan;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Comprueba en el mundo ya generado que cada túnel de carretera sigue su camino: hueco libre, techo y paredes. */
final class Tunel {
    record Run(Road r, int a, int b, double bend, int climb) {}

    /** Tramos de túnel de las carreteras que rodean un sitio, siempre en el mismo orden. */
    static List<Run> all(WorldPlan p, int x, int z, int m) {
        List<Run> o = new ArrayList<>(); Set<Road> seen = new LinkedHashSet<>();
        for (int i = -m; i <= m; i++) for (int j = -m; j <= m; j++) seen.addAll(p.roadsNear(x + (int) (i * p.spacing), z + (int) (j * p.spacing), 200));
        for (Road r : seen) for (int i = 0; i < r.n; ) {
            int j = i; while (j < r.n && r.mode[j] == r.mode[i]) j++;
            if (r.mode[i] == City.TUNNEL) {
                double bend = 0; int lo = 9999, hi = -9999;
                for (int k = i + 8; k < j - 8; k += 4) bend = Math.max(bend, Math.abs(Math.IEEEremainder(Math.atan2(r.z[k + 8] - r.z[k], r.x[k + 8] - r.x[k]) - Math.atan2(r.z[k] - r.z[k - 8], r.x[k] - r.x[k - 8]), 2 * Math.PI)) / 8);
                for (int k = i; k < j; k++) { lo = Math.min(lo, r.h2[k]); hi = Math.max(hi, r.h2[k]); }
                o.add(new Run(r, i, j - 1, bend, hi - lo));
            }
            i = j;
        }
        return o;
    }

    private static boolean soft(ServerLevel l, int x, int y, int z) {
        BlockState s = l.getBlockState(new BlockPos(x, y, z));
        return s.getCollisionShape(l, new BlockPos(x, y, z)).isEmpty() && s.getFluidState().isEmpty();
    }

    /** Devuelve {bloques, sin carril libre, techo a medias, sin techo, paredes abiertas, huecos al monte, saltos de más de un bloque en la caja}. */
    static int[] check(ServerLevel l, WorldPlan p, Run t, boolean say) {
        int n = t.b - t.a + 1, W = 24; Road r = t.r;
        int[][] st = new int[n][W * 2 + 1]; // 0 nada, 1 libre, 2 tapado; +4 sin techo
        int wall = 0, leak = 0, jump = 0;
        Set<Long> ch = new LinkedHashSet<>();
        for (int i = t.a; i <= t.b; i++) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) ch.add(com.fallencities.util.Memo.key(Math.floorDiv((int) r.x[i], 16) + a, Math.floorDiv((int) r.z[i], 16) + b));
        for (long k : ch) l.getChunk(com.fallencities.util.Memo.a(k), com.fallencities.util.Memo.b(k));
        for (long k : ch) {
            int cx = com.fallencities.util.Memo.a(k), cz = com.fallencities.util.Memo.b(k);
            Cols c = p.cols(cx, cz);
            for (int z = cz * 16; z < cz * 16 + 16; z++) for (int x = cx * 16; x < cx * 16 + 16; x++) {
                int q = c.i(x, z);
                if (c.kind[q] != Cols.TUNNEL || c.ref[q] != r || c.along[q] < t.a || c.along[q] > t.b) continue;
                int off = (c.aux[q] & 255) - 64, hw = c.aux[q] >> 8 & 255, y = c.h2[q] >> 1, f = y + 1 + (c.h2[q] & 1), i = c.along[q] - t.a;
                boolean roof = false;
                for (int h = y + 6; h <= y + 10; h++) roof |= !soft(l, x, h, z);
                if (Math.abs(off) >= hw) {
                    boolean inside = false;
                    for (int d = 0; d < 4; d++) { int o = c.i(x + (d == 0 ? 1 : d == 1 ? -1 : 0), z + (d == 2 ? 1 : d == 3 ? -1 : 0)); inside |= c.kind[o] == Cols.TUNNEL && Math.abs((c.aux[o] & 255) - 64) < hw; }
                    if (inside && roof) for (int h = y + 1; h <= y + 6; h++) if (soft(l, x, h, z)) { wall++; break; }
                    continue;
                }
                boolean free = true;
                for (int h = f; h <= y + 4; h++) free &= soft(l, x, h, z);
                if (Math.abs(off) <= W) st[i][off + W] = (free ? 1 : 2) + (roof ? 0 : 4);
                for (int d = 0; d < 4; d++) {
                    int u = x + (d == 0 ? 1 : d == 1 ? -1 : 0), v = z + (d == 2 ? 1 : d == 3 ? -1 : 0), o = c.i(u, v);
                    if (c.kind[o] == Cols.NONE && roof) { boolean open = false; for (int h = y + 1; h <= y + 5; h++) open |= soft(l, u, h, v); if (open) leak++; }
                    if (c.kind[o] == Cols.TUNNEL && Math.abs(c.h2[o] - c.h2[q]) > 2) jump++;
                }
            }
        }
        int cut = 0, half = 0, none = 0;
        for (int i = 0; i < n; i++) {
            int best = 0, run = 0, open = 0, all = 0;
            for (int o = 0; o <= W * 2; o++) { int s = st[i][o]; if (s == 0) continue; all++; if (s > 3) open++; run = (s & 3) == 1 ? run + 1 : 0; best = Math.max(best, run); }
            if (all > 0 && best < 4) cut++;
            if (open > 0 && open < all) half++; else if (open > 0) none++;
        }
        int[] o = {n, cut, half, none, wall, leak, jump};
        if (say) System.out.printf("DEV   tunel %d,%d a %d,%d: largo %d, radio %.0f, desnivel %.1f | sin carril %d, techo a medias %d, sin techo %d, pared abierta %d, huecos %d, saltos %d%n", (int) r.x[t.a], (int) r.z[t.a], (int) r.x[t.b], (int) r.z[t.b], n, 1 / Math.max(1e-4, t.bend), t.climb / 2.0, cut, half, none, wall, leak, jump);
        return o;
    }

    /** tuneles ciudad salida : una avenida que atraviese un monte dentro de una ciudad, vista desde cada boca. */
    private static void street(ServerLevel l, WorldPlan p, City c, String out) throws Exception {
        java.lang.reflect.Field fv = City.class.getDeclaredField("v"), fh = City.class.getDeclaredField("h"); fv.setAccessible(true); fh.setAccessible(true);
        for (int gx = -4; gx <= 4; gx++) for (int gz = -4; gz <= 4; gz++) {
            var s = p.siteAt(gx, gz); if (s == null) continue;
            City o = p.cityNear(s.cx(), s.cz(), 0); if (o == null) continue;
            for (int d = 0; d < 2; d++) { byte[][] m = (byte[][]) (d == 0 ? fv : fh).get(o); for (int i = 0; i < m.length; i++) for (int j = 0; j < m[i].length; j++) {
                if (m[i][j] != City.TUNNEL) continue;
                int x0 = o.centerX(i), z0 = o.centerZ(j), x1 = o.centerX(d == 0 ? i : i + 1), z1 = o.centerZ(d == 0 ? j + 1 : j), n = 0, len = Math.abs(x1 - x0) + Math.abs(z1 - z0), a = -1, b = -1;
                for (int k = 0; k <= len; k++) { int x = x0 + (d == 0 ? 0 : k), z = z0 + (d == 0 ? k : 0); Cols q = p.cols(x >> 4, z >> 4); if (q.kind[q.i(x, z)] == Cols.TUNNEL) { if (a < 0) a = k; b = k; n++; } }
                if (n < 10) continue;
                System.out.println("DEV tunel de calle en " + o.name + " " + x0 + "," + z0 + " a " + x1 + "," + z1 + ": " + n + " bloques cubiertos, de " + a + " a " + b);
                World.C.clear();
                int mx = (x0 + x1) / 2 >> 4, mz = (z0 + z1) / 2 >> 4;
                for (int u = -5; u <= 5; u++) for (int v = -5; v <= 5; v++) World.C.put(com.fallencities.util.Memo.key(mx + u, mz + v), l.getChunk(mx + u, mz + v));
                for (int e = 0; e < 2; e++) { int k = e == 0 ? a - 18 : b + 18, x = x0 + (d == 0 ? 4 : k), z = z0 + (d == 0 ? k : 4); Cols q = p.cols(x >> 4, z >> 4); World.shotAt(l, out.replace(".png", e + ".png"), x + .5, q.h2[q.i(x, z)] / 2.0 + 4, z + .5, d == 0 ? e * 180 : e == 0 ? -90 : 90, 4, 80, p); }
                return;
            } }
        }
        System.out.println("DEV sin túneles de calle");
    }

    /** tuneles [n] [salida k] : revisa los n primeros túneles; con salida, tres vistas del que más gira (k 0), el que más sube (1) o el más largo (2): fuera, boca y dentro. */
    static void run(ServerLevel l, WorldPlan p, City c, String[] a) throws Exception {
        if (a.length > 1 && a[1].equals("ciudad")) { street(l, p, c, a[2]); return; }
        List<Run> t = all(p, c.cx, c.cz, 2);
        if (a.length > 3) {
            int k = Integer.parseInt(a[3]);
            t.removeIf(o -> o.b - o.a < 40);
            t.sort(Comparator.comparingDouble(o -> k == 0 ? -o.bend : k == 1 ? -o.climb / (double) (o.b - o.a) : -(double) (o.b - o.a)));
            Run o = t.get(0); Road r = o.r;
            check(l, p, o, true);
            for (int e = 0; e < 2; e++) {
                int at = e == 0 ? o.a : o.b, s = e == 0 ? -1 : 1;
                eye(l, p, a[2].replace(".png", "_boca" + e + ".png"), r, at + s * 22, -s * 16, 3, 2, 80);
                eye(l, p, a[2].replace(".png", "_lejos" + e + ".png"), r, at + s * 34, -s * 34, 24, 28, 75);
            }
            eye(l, p, a[2].replace(".png", "_in.png"), r, (o.a + o.b) / 2, 16, 2.7, 2, 85);
            return;
        }
        int n = a.length > 1 ? Integer.parseInt(a[1]) : 12; int[] sum = new int[7]; int bad = 0;
        // repartidos por toda la lista, no solo los de la primera carretera
        for (int k = 0, step = Math.max(1, t.size() / n); k < t.size() && k / step < n; k += step) {
            int[] o = check(l, p, t.get(k), true); for (int i = 0; i < 7; i++) sum[i] += o[i];
            if (o[1] + o[2] + o[4] + o[5] + o[6] > 0) bad++;
        }
        System.out.println("DEV tuneles: " + t.size() + " en la zona, revisados " + Math.min(n, t.size()) + ", CON FALLOS " + bad + "; bloques " + sum[0] + ", sin carril " + sum[1] + ", techo a medias " + sum[2] + ", sin techo " + sum[3] + ", pared abierta " + sum[4] + ", huecos " + sum[5] + ", saltos " + sum[6]);
    }

    private static void eye(ServerLevel l, WorldPlan p, String out, Road r, int i, int ahead, double up, double pitch, double fov) throws Exception {
        i = Math.max(1, Math.min(r.n - 2, i)); int j = Math.max(0, Math.min(r.n - 1, i + ahead));
        World.C.clear();
        for (int u = -4; u <= 4; u++) for (int v = -4; v <= 4; v++) { int cx = Math.floorDiv((int) r.x[j], 16) + u, cz = Math.floorDiv((int) r.z[j], 16) + v; World.C.put(com.fallencities.util.Memo.key(cx, cz), l.getChunk(cx, cz)); }
        World.shotAt(l, out, r.x[i] + .5, r.h2[i] / 2.0 + up, r.z[i] + .5, Math.toDegrees(Math.atan2(-(r.x[j] - r.x[i]), r.z[j] - r.z[i])), pitch, fov, p);
    }
}
