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

    /**
     * A pie, sobre los bloques generados: de la coronación a cada uno de sus dos caminos (los primeros len bloques) y la llegada de cada camino a su enlace.
     * Sube escalones de medio bloque y baja de uno como mucho: sin saltar.
     */
    static void walk(net.minecraft.server.level.ServerLevel l, WorldPlan p, Dams.Site d, int len, String png) throws Exception {
        com.fallencities.gen.DamGen.NANOS.reset(); com.fallencities.gen.DamGen.CHUNKS.reset();
        var roads = p.access.roads(d);
        var all = p.access.all(d);
        System.out.println("DEV camino represa " + d.gx + "," + d.gz + " en " + d.x + " " + d.z + " " + d.s.kind() + ": " + roads.size() + " caminos");
        for (int k = 0; k < roads.size(); k++) {
            Road r = roads.get(k);
            int far = Math.min(len, r.n - 1), bridge = 0, tunnel = 0;
            for (int i = 0; i < r.n; i++) { if (r.mode[i] == City.BRIDGE) bridge++; if (r.mode[i] == City.TUNNEL) tunnel++; }
            // del centro de la coronación hacia fuera, pasando por la puerta
            int u = (k == 0 ? -d.s.la() : d.s.ra()) + (k == 0 ? 6 : -6);
            int[] s = d.world(u, d.s.curve(u));
            String out = trip(l, d, r, s[0], s[1], d.s.crown() + 1, 0, far);
            int from = Math.max(far, r.n - 1 - len);
            String in = trip(l, null, r, (int) r.x[from], (int) r.z[from], r.h2[from] / 2.0 + 1, from, r.n - 1);
            System.out.println("DEV camino " + k + " (" + all.get(k).end + "): " + r.n + " bloques, puente " + bridge + ", túnel " + tunnel + "; coronación->" + far + " " + out + "; " + from + "->enlace " + in);
            if (png == null) continue;
            load(l, d.x, d.z, 12);
            double tx = r.x[Math.min(r.n - 1, 30)] - r.x[0], tz = r.z[Math.min(r.n - 1, 30)] - r.z[0], q = Math.hypot(tx, tz);
            tx /= q; tz /= q;
            int[] end = d.world(k == 0 ? -d.s.la() : d.s.ra(), 0);
            double cx = end[0] - tx * 26 - tz * 10, cz = end[1] - tz * 26 + tx * 10;
            World.shotAt(l, png + "_" + k + "a.png", cx, d.s.crown() + 14, cz, Math.toDegrees(Math.atan2(-(end[0] + tx * 14 - cx), end[1] + tz * 14 - cz)), 20, 85, p);
            cx = end[0] + tx * 45 - tz * 40; cz = end[1] + tz * 45 + tx * 40;
            World.shotAt(l, png + "_" + k + "b.png", cx, d.s.crown() + 38, cz, Math.toDegrees(Math.atan2(-(end[0] + tx * 20 - cx), end[1] + tz * 20 - cz)), 34, 85, p);
            int e = r.n - 1, m = Math.max(0, e - 45);
            load(l, (int) r.x[e], (int) r.z[e], 8);
            double ex = r.x[e] - r.x[m], ez = r.z[e] - r.z[m], w = Math.hypot(ex, ez);
            ex /= w; ez /= w;
            cx = r.x[e] - ex * 40 - ez * 22; cz = r.z[e] - ez * 40 + ex * 22;
            World.shotAt(l, png + "_" + k + "c.png", cx, r.h2[e] / 2.0 + 28, cz, Math.toDegrees(Math.atan2(-(r.x[e] - cx), r.z[e] - cz)), 30, 85, p);
        }
        System.out.printf(Locale.ROOT, "DEV camino: represa %d chunks, %.2f ms cada uno%n", com.fallencities.gen.DamGen.CHUNKS.sum(), com.fallencities.gen.DamGen.NANOS.sum() / 1e6 / Math.max(1, com.fallencities.gen.DamGen.CHUNKS.sum()));
    }

    /** Carga lo que va a salir en la foto: el visor solo dibuja lo apuntado en World.C. */
    private static void load(net.minecraft.server.level.ServerLevel l, int x, int z, int r) {
        World.C.clear();
        for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) World.C.put(com.fallencities.util.Memo.key((x >> 4) + i, (z >> 4) + j), l.getChunk((x >> 4) + i, (z >> 4) + j));
    }

    /** ¿Se llega andando desde (sx,sz) hasta el punto to del camino sin salir de él (ni de la coronación)? */
    private static String trip(net.minecraft.server.level.ServerLevel l, Dams.Site d, Road r, int sx, int sz, double sy, int from, int to) {
        var q = new ArrayDeque<double[]>();
        var seen = new java.util.HashMap<Long, Double>();
        double y0 = floor(l, sx, sz, sy + 2.5, 5);
        if (Double.isNaN(y0)) return "sin suelo al empezar en " + sx + " " + sz;
        q.add(new double[]{sx, sz, y0, from});
        seen.put(com.fallencities.util.Memo.key(sx, sz), y0);
        int best = from;
        double[] at = q.peek();
        while (!q.isEmpty()) {
            double[] c = q.poll();
            for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = (int) c[0] + o[0], z = (int) c[1] + o[1], i = -1;
                double near = r.hw + 1.5;
                for (int k = Math.max(0, (int) c[3] - 6); k <= Math.min(r.n - 1, (int) c[3] + 8); k++) { double h = Math.hypot(x - r.x[k], z - r.z[k]); if (h < near) { near = h; i = k; } }
                if (i < 0 && d != null && Math.abs(d.v(x, z) - d.s.curve(d.u(x, z))) <= 3 && d.u(x, z) >= -d.s.la() && d.u(x, z) <= d.s.ra()) i = 0;
                if (i < 0) continue;
                double y = floor(l, x, z, c[2] + .6, 1.85);
                long key = com.fallencities.util.Memo.key(x, z);
                if (Double.isNaN(y) || seen.containsKey(key) && Math.abs(seen.get(key) - y) < .1) continue;
                seen.put(key, y);
                if (i > best) { best = i; at = new double[]{x, z, y}; }
                if (i >= to - 1) return "si";
                q.add(new double[]{x, z, y, i});
            }
        }
        return "NO, se queda en " + best + " (" + (int) at[0] + " " + at[2] + " " + (int) at[1] + ")";
    }

    /** El suelo pisable más alto que no pase de top y quede como mucho deep por debajo, con hueco para una persona; NaN si no hay. */
    private static double floor(net.minecraft.server.level.ServerLevel l, int x, int z, double top, double deep) {
        var p = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int y = (int) Math.floor(top); y >= Math.floor(top - deep) - 1; y--) {
            var sh = l.getBlockState(p.set(x, y, z)).getCollisionShape(l, p);
            if (sh.isEmpty()) continue;
            double f = y + sh.max(net.minecraft.core.Direction.Axis.Y);
            if (f > top + .01 || f < top - deep) continue;
            boolean clear = true;
            for (int k = y + 1; k < f + 1.8 && clear; k++) {
                var up = l.getBlockState(p.set(x, k, z));
                var s2 = up.getCollisionShape(l, p);
                clear = s2.isEmpty() || k + s2.min(net.minecraft.core.Direction.Axis.Y) >= f + 1.8 || up.getBlock() instanceof net.minecraft.world.level.block.DoorBlock;
            }
            if (clear) return f;
        }
        return Double.NaN;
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
