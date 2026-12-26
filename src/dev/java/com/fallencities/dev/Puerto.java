package com.fallencities.dev;

import com.fallencities.Struct;
import com.fallencities.gen.CoastPlan;
import com.fallencities.plan.*;
import java.awt.image.BufferedImage;

/** «puerto mundo celdas»: plano de las ciudades costeras de un mundo de vanilla imitado, y si desde la entrada se llega a pie a todas partes. El mapa sale en costa_N.png. */
final class Puerto {
    private static final int[] COLOR = {0x3a78c8, 0xe8d8a0, 0xb0b0b8, 0x808088, 0xd0c8b8, 0xf0c060, 0xf0f0e0, 0x70b050, 0x907860, 0xc05038, 0xffe8c0};

    static void run(String[] a) throws Exception {
        int n = Integer.parseInt(a[2]), c = 0;
        WorldPlan w = Offline.plan(20261222L + Integer.parseInt(a[1]) * 7919L);
        var f = Landmarks.class.getDeclaredMethod("spot", Struct.class, int.class, int.class); f.setAccessible(true);
        for (int gx = -n; gx < n; gx++) for (int gz = -n; gz < n; gz++) {
            var s = (Landmarks.Spot) f.invoke(w.landmarks, Struct.HARBOR, gx, gz);
            if (s == null) continue;
            long t = System.nanoTime();
            CoastPlan p = new CoastPlan(s, w.t);
            t = (System.nanoTime() - t) / 1000000;
            int W = s.W, D = s.D, lo = 999, hi = 0;
            boolean[] ok = new boolean[W * D];
            var q = new java.util.ArrayDeque<Integer>();
            q.add((D - 1) * W + W / 2); ok[(D - 1) * W + W / 2] = true;
            while (!q.isEmpty()) {
                int i = q.poll(), u = i % W, v = i / W;
                for (int d = 0; d < 4; d++) {
                    int x = u + (d == 0 ? 1 : d == 1 ? -1 : 0), y = v + (d == 2 ? 1 : d == 3 ? -1 : 0), j = y * W + x;
                    if (x < 0 || y < 0 || x >= W || y >= D || ok[j] || p.k[j] == 9 || top(p, j) < s.g - 1 || Math.abs(top(p, i) - top(p, j)) > 1) continue;
                    ok[j] = true; q.add(j);
                }
            }
            int cut = 0, paved = 0, shut = 0;
            var img = new BufferedImage(W * 3, D * 3, BufferedImage.TYPE_INT_RGB);
            for (int i = 0; i < W * D; i++) {
                int k = p.k[i], g = top(p, i);
                if (k == 4 || k == 5 || k == 6 || k == 10) { paved++; if (!ok[i]) cut++; lo = Math.min(lo, g); hi = Math.max(hi, g); }
                int b = COLOR[p.deck[i] > 0 ? 4 : k]; double l = Math.max(.45, Math.min(1.15, .65 + (g - s.g) * .014));
                if (!ok[i] && (k == 4 || k == 5 || k == 6 || k == 10)) b = 0xff00ff;
                int rgb = (int) Math.min(255, (b >> 16) * l) << 16 | (int) Math.min(255, (b >> 8 & 255) * l) << 8 | (int) Math.min(255, (b & 255) * l);
                for (int e = 0; e < 9; e++) img.setRGB(i % W * 3 + e % 3, i / W * 3 + e / 3, rgb);
            }
            var worst = new StringBuilder();
            for (var o : p.lots) { // la celda de delante de la puerta
                int m = 2, x = o.plan().door(), u = 0, v = 0, y = o.y() + o.plan().down() * 4;
                switch (o.turn()) { case NORTH -> { u = o.u() + x; v = o.v() + m - 1; } case SOUTH -> { u = o.u() + o.w() - 1 - x; v = o.v() + o.d() - m; } case EAST -> { u = o.u() + o.w() - m; v = o.v() + x; } default -> { u = o.u() + m - 1; v = o.v() + o.d() - 1 - x; } }
                int i = v * W + u;
                if (!ok[i] || Math.abs(top(p, i) - y) > 1) { if (shut++ < 5) worst.append(" ").append(u).append(',').append(v).append(" (").append(top(p, i) - y).append(ok[i] ? "" : " cortada").append(")"); for (int e = 0; e < 49; e++) img.setRGB(Math.min(W * 3 - 1, u * 3 + e % 7), Math.min(D * 3 - 1, v * 3 + e / 7), 0xff0000); }
            }
            System.out.println("DEV costa " + c + " en " + s.x + " " + s.z + " " + s.front + ": " + p.lots.size() + " casas, calles de " + (lo - s.g) + " a " + (hi - s.g) + ", entrada a " + (s.door - s.g) + ", muelle " + (ok[75 * W + 60] ? "sí" : p.k[75 * W + 60] == 0 ? "por explanada " + (ok[110 * W + 60] ? "sí" : "NO") : "NO") + ", faro " + (ok[33 * W + 300] ? "sí" : "NO") + ", playa " + (ok[112 * W + 230] ? "sí" : "NO") + ", calle cortada " + cut + " de " + paved + ", puertas malas " + shut + worst + ", " + t + " ms");
            javax.imageio.ImageIO.write(img, "png", new java.io.File("costa_" + c++ + ".png"));
        }
    }

    private static int top(CoastPlan p, int i) { return p.deck[i] > 0 ? p.deck[i] : p.g[i]; }

    private Puerto() {}
}
