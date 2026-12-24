package com.fallencities.dev;

import com.fallencities.Struct;
import com.fallencities.plan.*;

/** «sitios TIPO mundo celdas»: en cuántas celdas cabe una estructura (las de mar y costa, con su sorteo), en un mundo de vanilla imitado, y lo que cuesta buscarla. */
final class Sitios {
    static void run(String[] a) throws Exception {
        Struct k = Struct.valueOf(a[1]);
        int n = Integer.parseInt(a[3]), g = k.gap();
        var f = Landmarks.class.getDeclaredMethod(k.place == Struct.Place.LAND ? "field" : "spot", Struct.class, int.class, int.class); f.setAccessible(true);
        for (int m = Integer.parseInt(a[2]), e = m; m <= e; m++) {
            WorldPlan w = Offline.plan(20261222L + m * 7919L);
            for (int x = -n * g; x < n * g; x += 500) for (int z = -n * g; z < n * g; z += 500) w.inCity(x, z, 0); // lo que cuesta situar las ciudades va aparte
            int c = 0, home = 0; long all = 0, worst = 0; var s = new StringBuilder();
            for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) {
                long t = System.nanoTime();
                var o = (Landmarks.Spot) f.invoke(w.landmarks, k, i, j);
                t = System.nanoTime() - t; all += t; worst = Math.max(worst, t);
                if (o == null) continue;
                c++; if (i >= -1 && i < 1 && j >= -1 && j < 1) home++;
                int lo = 999, hi = -999; double dev = 0; int q = 0;
                for (int u = 0; u < o.W; u += 10) for (int v = 0; v < o.D; v += 10) { int[] p = o.world(u, v); int y = w.t.near(p[0], p[1]); lo = Math.min(lo, y); hi = Math.max(hi, y); dev += Math.abs(y - o.g); q++; }
                s.append(String.format(java.util.Locale.ROOT, " [%d..%d ~%.0f]", lo - o.g, hi - o.g, dev / q));
            }
            System.out.println("DEV sitios " + k + " mundo " + m + ": " + c + " de " + 4 * n * n + " (junto al origen " + home + "), media " + all / 1000000 / (4 * n * n) + " ms, peor " + worst / 1000000 + ";" + s);
        }
    }

    private Sitios() {}
}
