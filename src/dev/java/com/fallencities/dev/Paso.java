package com.fallencities.dev;

import com.fallencities.plan.*;
import java.util.*;

/** Si un coche de tres bloques puede recorrer toda la ciudad entre los objetos de la calle. */
final class Paso {
    // paso [salida.png] : calles que se recorren con y sin objetos, y cuántos hay de cada tipo
    static void run(WorldPlan p, City c, String[] a) throws Exception {
        int r = City.half(c.R) >> 4, n = (2 * r + 1) * 16, bx = (c.cx >> 4) - r << 4, bz = (c.cz >> 4) - r << 4;
        boolean[] lane = new boolean[n * n], busy = new boolean[n * n];
        for (int i = 0; i <= 2 * r; i++) for (int j = 0; j <= 2 * r; j++) {
            Cols q = new Cols((bx >> 4) + i, (bz >> 4) + j);
            c.sample(q);
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) { byte k = q.kind[(z + Cols.M) * Cols.N + x + Cols.M]; lane[(j * 16 + z) * n + i * 16 + x] = k == Cols.LANE || k == Cols.BRIDGE || k == Cols.TUNNEL; }
        }
        Map<String, Integer> kinds = new TreeMap<>();
        Set<Prop> seen = new HashSet<>();
        for (int i = 0; i <= 2 * r; i++) for (int j = 0; j <= 2 * r; j++) for (Prop o : c.propsAt((bx >> 4) + i, (bz >> 4) + j)) if (seen.add(o)) {
            kinds.merge(o.type().startsWith("aero:") ? "utilizable" : o.type(), 1, Integer::sum);
            for (int x = o.x(); x < o.x() + o.w(); x++) for (int z = o.z(); z < o.z() + o.d(); z++) if (x >= bx && z >= bz && x < bx + n && z < bz + n) busy[(z - bz) * n + x - bx] = true;
        }
        // alrededor de cada objeto: ¿sigue unido lo que antes estaba unido?
        int cut = 0, all = 0;
        List<int[]> bad = new ArrayList<>();
        for (Prop o : seen) {
            if (o.w() * o.d() < 4 || o.type().equals("statue")) continue;
            int x0 = Math.max(1, o.x() - 12 - bx), z0 = Math.max(1, o.z() - 12 - bz), x1 = Math.min(n - 2, o.x() + o.w() + 12 - bx), z1 = Math.min(n - 2, o.z() + o.d() + 12 - bz);
            if (x1 <= x0 || z1 <= z0) continue;
            int w = x1 - x0 + 1, d = z1 - z0 + 1;
            int[] f = parts(lane, null, n, x0, z0, w, d), g = parts(lane, busy, n, x0, z0, w, d);
            Map<Integer, Set<Integer>> to = new HashMap<>();
            for (int k = 0; k < w * d; k++) { int x = k % w, z = k / w; if ((x == 0 || z == 0 || x == w - 1 || z == d - 1) && f[k] > 0 && g[k] > 0) to.computeIfAbsent(f[k], q -> new HashSet<>()).add(g[k]); }
            all++;
            if (to.values().stream().anyMatch(q -> q.size() > 1)) { cut++; bad.add(new int[]{o.x(), o.z()}); }
        }
        System.out.printf(Locale.ROOT, "DEV paso %s: %d objetos grandes, %d junto a un corte de la calle (%.1f %%); %s%n", c.name, all, cut, 100.0 * cut / Math.max(1, all), kinds);
        System.out.println("DEV   cortes en " + bad.stream().limit(12).map(Arrays::toString).toList());
        if (a.length < 2) return;
        var im = new java.awt.image.BufferedImage(n, n, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int k = 0; k < n * n; k++) im.setRGB(k % n, k / n, busy[k] && lane[k] ? 0xff4040 : lane[k] ? 0x909090 : 0x202020);
        javax.imageio.ImageIO.write(im, "png", new java.io.File(a[1]));
    }

    /** Trozos unidos de una ventana del plano, por donde cabe un coche de 3x3. */
    private static int[] parts(boolean[] lane, boolean[] busy, int n, int x0, int z0, int w, int d) {
        int[] p = new int[w * d], q = new int[w * d];
        for (int k = 0; k < w * d; k++) {
            boolean v = true;
            for (int e = 0; e < 9 && v; e++) { int i = (z0 + k / w + e / 3 - 1) * n + x0 + k % w + e % 3 - 1; v = lane[i] && (busy == null || !busy[i]); }
            p[k] = v ? -1 : 0;
        }
        int id = 0;
        for (int s = 0; s < w * d; s++) if (p[s] < 0) {
            int h = 0, t = 0;
            q[t++] = s; p[s] = ++id;
            while (h < t) { int k = q[h++], x = k % w, z = k / w; for (int e = 0; e < 4; e++) { int i = x + (e == 0 ? 1 : e == 1 ? -1 : 0), j = z + (e == 2 ? 1 : e == 3 ? -1 : 0); if (i >= 0 && j >= 0 && i < w && j < d && p[j * w + i] < 0) { p[j * w + i] = id; q[t++] = j * w + i; } } }
        }
        return p;
    }

    private Paso() {}
}
