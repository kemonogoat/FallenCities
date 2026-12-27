package com.fallencities.dev;

import com.fallencities.plan.*;
import java.util.ArrayDeque;
import java.util.Locale;
import net.minecraft.tags.BiomeTags;

/** Comprobación aparte de lo que hace el plano: sigue el agua de una represa de 4 en 4 bloques, preguntando cada altura exacta. */
final class River {
    static final int GOAL = 500, R = 704, S = 4;

    /** {alcance aguas arriba, aguas abajo, parte de agua a 128-384 bloques, parte del agua alcanzada que es bioma de río}. */
    static double[] look(WorldPlan p, Dams.Site d, String png) throws Exception {
        Terrain t = p.t;
        int n = 2 * R / S + 1, x0 = d.x - R, z0 = d.z - R;
        boolean[] wet = new boolean[n * n];
        java.util.stream.IntStream.range(0, n * n).parallel().forEach(k -> wet[k] = t.exact(x0 + k % n * S, z0 + k / n * S) < t.sea - 1);
        double[] out = new double[4];
        int[] seen = new int[n * n];
        int river = 0, all = 0;
        for (int side = 1; side <= 2; side++) {
            int f = side == 1 ? -1 : 1; // aguas arriba es v < 0
            var q = new ArrayDeque<Integer>();
            for (int k = 0; k < n * n; k++) {
                int x = x0 + k % n * S, z = z0 + k / n * S, u = d.u(x, z), v = d.v(x, z) - d.s.curve(u);
                if (wet[k] && v * f > 4 && v * f <= 12 && u >= -d.s.la() && u <= d.s.ra() && Math.abs(u) <= d.s.bank() + 12) { seen[k] = side; q.add(k); }
            }
            while (!q.isEmpty()) {
                int k = q.poll(), i = k % n, j = k / n, x = x0 + i * S, z = z0 + j * S;
                out[side - 1] = Math.max(out[side - 1], Math.hypot(x - d.x, z - d.z));
                if (Math.floorMod(i, 8) == 0 && Math.floorMod(j, 8) == 0) { all++; if (t.scan(x, t.sea, z).is(BiomeTags.IS_RIVER)) river++; }
                for (int o = 0; o < 9; o++) {
                    int a = i + o % 3 - 1, b = j + o / 3 - 1, m = b * n + a;
                    if (a < 0 || b < 0 || a >= n || b >= n || !wet[m] || seen[m] != 0) continue;
                    int x1 = x0 + a * S, z1 = z0 + b * S, u = d.u(x1, z1), v = d.v(x1, z1) - d.s.curve(u);
                    if (Math.abs(v) <= 4 && u >= -d.s.left() && u <= d.s.right()) continue; // el muro corta
                    seen[m] = side; q.add(m);
                }
            }
        }
        int near = 0, w = 0;
        for (int k = 0; k < n * n; k += 3) { double h = Math.hypot(k % n * S - R, k / n * S - R); if (h >= 128 && h <= 384) { near++; if (wet[k]) w++; } }
        out[2] = w / (double) near;
        out[3] = river / (double) Math.max(1, all);
        if (png != null) {
            var im = new java.awt.image.BufferedImage(n, n, 1);
            for (int k = 0; k < n * n; k++) {
                double h = t.at(x0 + k % n * S, z0 + k / n * S);
                int c = (int) Math.max(40, Math.min(230, 90 + (h - t.sea) * 3));
                im.setRGB(k % n, k / n, seen[k] == 1 ? 0x22ddee : seen[k] == 2 ? 0x2266ff : wet[k] ? 0x223366 : c / 2 << 16 | c << 8 | c / 2);
            }
            var g = im.createGraphics(); g.setColor(java.awt.Color.RED); g.fillRect((d.x0 - x0) / S, (d.z0 - z0) / S, Math.max(3, (d.x1 - d.x0) / S), Math.max(3, (d.z1 - d.z0) / S));
            for (var one : p.access.roads(d)) { g.setColor(java.awt.Color.YELLOW); for (int i = 0; i < one.n; i += 2) g.fillRect((int) (one.x[i] - x0) / S - 1, (int) (one.z[i] - z0) / S - 1, 3, 3); }
            g.setColor(java.awt.Color.BLACK);
            for (Road road : p.roadsNear(d.x, d.z, R)) if (!p.access.roads(d).contains(road)) for (int i = 0; i < road.n; i += 2) g.fillRect((int) (road.x[i] - x0) / S - 1, (int) (road.z[i] - z0) / S - 1, 3, 3);
            javax.imageio.ImageIO.write(im, "png", new java.io.File(png));
        }
        return out;
    }

    /** Agua según el plano (azul), bioma de río (rojo, o magenta si además hay agua). Con real, los bloques de verdad hasta el paso de cuevas. */
    static void map(WorldPlan p, net.minecraft.server.level.ServerLevel level, int cx, int cz, int rad, String png, boolean real) throws Exception {
        Terrain t = p.t;
        int s = real ? 2 : 8, n = 2 * rad / s;
        long t0 = System.nanoTime();
        int[] h = new int[n * n];
        boolean[] wet = new boolean[n * n], river = new boolean[n * n];
        int[] high = {0};
        if (real) for (int k = 0; k < n * n; k++) {
            int x = cx - rad + k % n * s, z = cz - rad + k / n * s;
            var c = level.getChunk(x >> 4, z >> 4); // completo: ríos, decoración y todo
            var q = new net.minecraft.core.BlockPos.MutableBlockPos(x, c.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x & 15, z & 15), z);
            while (q.getY() > t.sea - 20 && (c.getBlockState(q).isAir() || !c.getBlockState(q).blocksMotion() && c.getFluidState(q).isEmpty() || c.getBlockState(q).is(net.minecraft.tags.BlockTags.LEAVES) || c.getBlockState(q).is(net.minecraft.tags.BlockTags.LOGS))) q.move(0, -1, 0);
            wet[k] = !c.getFluidState(q).isEmpty() || c.getBlockState(q).is(net.minecraft.tags.BlockTags.ICE);
            if (wet[k] && q.getY() >= t.sea) high[0]++;
            h[k] = c.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15) - 1;
        } else java.util.stream.IntStream.range(0, n * n).parallel().forEach(k -> {
            h[k] = t.exact(cx - rad + k % n * s, cz - rad + k / n * s);
            wet[k] = h[k] < t.sea - 1;
        });
        long t1 = System.nanoTime();
        java.util.stream.IntStream.range(0, n * n).parallel().forEach(k -> {
            if (k % n % 2 == 0 && k / n % 2 == 0) river[k] = t.scan(cx - rad + k % n * s, t.sea, cz - rad + k / n * s).is(BiomeTags.IS_RIVER);
        });
        long t2 = System.nanoTime();
        var im = new java.awt.image.BufferedImage(n, n, 1);
        int dry = 0, wr = 0, nw = 0;
        for (int k = 0; k < n * n; k++) {
            int i = k % n & ~1, j = k / n & ~1;
            boolean r = river[j * n + i];
            int c = Math.max(40, Math.min(230, 90 + (h[k] - t.sea) * 3));
            im.setRGB(k % n, k / n, wet[k] ? (r ? 0xcc22cc : 0x2255dd) : r ? 0xbb3322 : c / 2 << 16 | c << 8 | c / 2);
            if (wet[k]) { nw++; if (r) wr++; } else if (r) dry++;
        }
        javax.imageio.ImageIO.write(im, "png", new java.io.File(png));
        System.out.printf(Locale.ROOT, "DEV mapa %d %d radio %d paso %d: agua %.1f%%, de ella bioma de río %.0f%%, río sin agua %d puntos; alturas %d ms (%.0f us/consulta), biomas %d ms, agua por encima del mar %d%n", cx, cz, rad, s,
            100.0 * nw / (n * n), 100.0 * wr / Math.max(1, nw), dry, (t1 - t0) / 1000000, (t1 - t0) / 1000.0 / (n * n), (t2 - t1) / 1000000, high[0]);
    }
}
