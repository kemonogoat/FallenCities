package com.fallencities.dev;

import com.fallencities.Struct;
import com.fallencities.build.Gate;
import com.fallencities.gen.LandmarkGen;
import com.fallencities.plan.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.shapes.CollisionContext;

/** «hito puente …», para los puentes gigantes: los elige por su estado, genera solo su franja y los cruza a pie. */
final class Puente {
    static Landmarks.Spot find(WorldPlan p, Strait.State want, int n, boolean slope) {
        Landmarks.Spot best = null;
        for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) for (int d = 0; d < 2; d++) { // cada puente es de una pareja de ciudades
            long t = System.nanoTime();
            var o = p.landmarks.at(Struct.GOLDEN_GATE, i * 3 + d, j);
            if (o == null) continue;
            var q = Strait.shape(p.t, o);
            var k = p.bridge(o);
            System.out.println("DEV puente " + q.state() + " en " + o.x + " " + o.z + " frente " + o.front + ", extremos " + q.e0() + " y " + q.e1() + ", tablero " + q.deck() + ", fondo " + q.bed() + ", fuerte " + (q.fort() == Strait.NO_FORT ? "no (ladera)" : q.fort())
                + ", une " + city(p, k.front()) + " (" + k.front().n + " bloques) con " + city(p, k.back()) + " (" + k.back().n + " bloques), " + (System.nanoTime() - t) / 1000000 + " ms");
            if ((slope ? q.fort() == Strait.NO_FORT : q.state() == want) && (best == null || Math.hypot(o.x, o.z) < Math.hypot(best.x, best.z))) best = o;
        }
        return best;
    }

    /** La ciudad de la que sale esa carretera. */
    private static String city(WorldPlan p, Road r) {
        City c = p.cityNear((int) r.x[0], (int) r.z[0], 80);
        return c == null ? "NINGUNA CIUDAD" : c.name + " " + c.cx + " " + c.cz;
    }

    static void gen(ServerLevel l, Landmarks.Spot s) {
        World.C.clear(); long t = System.nanoTime(); int n = 0, k = s.type.ordinal();
        LandmarkGen.NANOS.set(k, 0); LandmarkGen.CHUNKS.set(k, 0);
        for (int x = s.x0 - 20 >> 4; x <= s.x0 + s.sizeX() + 20 >> 4; x++) for (int z = s.z0 - 20 >> 4; z <= s.z0 + s.sizeZ() + 20 >> 4; z++) { World.C.put(com.fallencities.util.Memo.key(x, z), l.getChunk(x, z)); n++; }
        System.out.printf(Locale.ROOT, "DEV puente: %d chunks en %d ms; lo suyo, %.2f ms por chunk%n", n, (System.nanoTime() - t) / 1000000, LandmarkGen.NANOS.get(k) / 1e6 / Math.max(1, LandmarkGen.CHUNKS.get(k)));
    }

    /** ¿Se cruza andando, sin saltar, de una punta a otra? */
    static void walk(ServerLevel l, WorldPlan p, Landmarks.Spot s) {
        Gate g = new Gate(Strait.shape(p.t, s), (u, v) -> { int[] a = s.world(u, v); return (int) Math.round(p.t.at(a[0], a[1])); });
        int lo = -5, hi = Strait.END + 4, w = 27; double[][] h = new double[hi - lo + 1][w];
        for (int i = lo; i <= hi; i++) for (int a = 0; a < w; a++) {
            double[] q = Gate.plan(i, a - 13); int[] b = s.world((int) Math.round(q[0]), (int) Math.round(q[1])); double r = g.road(i); h[i - lo][a] = Double.NaN;
            if (Double.isNaN(r)) continue;
            for (int y = (int) r + 2; y > r - 4; y--) {
                var at = new BlockPos(b[0], y, b[1]); var c = l.getBlockState(at).getCollisionShape(l, at, CollisionContext.empty());
                if (c.isEmpty()) continue;
                double top = y + c.max(net.minecraft.core.Direction.Axis.Y); boolean free = true;
                for (int k = 1; k <= 2; k++) free &= l.getBlockState(at.above(k)).getCollisionShape(l, at.above(k), CollisionContext.empty()).isEmpty();
                if (free) h[i - lo][a] = top;
                break;
            }
        }
        boolean[][] in = new boolean[h.length][w]; var todo = new ArrayDeque<int[]>(); int far = lo;
        for (int a = 0; a < w; a++) if (!Double.isNaN(h[0][a])) { in[0][a] = true; todo.add(new int[]{0, a}); }
        while (!todo.isEmpty()) {
            int[] c = todo.poll(); far = Math.max(far, c[0] + lo);
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int i = c[0] + d[0], a = c[1] + d[1];
                if (i < 0 || a < 0 || i >= h.length || a >= w || in[i][a] || Double.isNaN(h[i][a]) || h[i][a] - h[c[0]][c[1]] > .6) continue;
                in[i][a] = true; todo.add(new int[]{i, a});
            }
        }
        System.out.println("DEV puente a pie: se llega de " + lo + " a " + far + " de " + hi + (far == hi ? "" : " (cortado)"));
    }

    /** Mira desde un punto hacia otro. */
    private static void shot(ServerLevel l, WorldPlan p, String name, double[] from, double[] to) throws Exception {
        double x = to[0] - from[0], y = from[1] - to[1], z = to[2] - from[2];
        World.shotAt(l, name, from[0], from[1], from[2], Math.toDegrees(Math.atan2(-x, z)), Math.toDegrees(Math.atan2(y, Math.max(.01, Math.hypot(x, z)))), 75, p);
    }

    private static void load(ServerLevel l, int x, int z, int r) {
        for (int i = (x >> 4) - r; i <= (x >> 4) + r; i++) for (int j = (z >> 4) - r; j <= (z >> 4) + r; j++) World.C.put(com.fallencities.util.Memo.key(i, j), l.getChunk(i, j));
    }

    /** «hito puente vistas»: las dos cabezas, desde arriba y a ras de calzada, y las dos ciudades que une con su mapa. */
    static void views(ServerLevel l, WorldPlan p, Landmarks.Spot s) throws Exception {
        Gate g = new Gate(Strait.shape(p.t, s), (u, v) -> { int[] a = s.world(u, v); return (int) Math.round(p.t.at(a[0], a[1])); });
        var k = p.bridge(s);
        for (int e = 0; e < 2; e++) {
            int end = e == 0 ? 0 : Strait.END, in = e == 0 ? 1 : -1;
            java.util.function.BiFunction<Integer, Integer, double[]> at = (d, a) -> { // d bloques hacia dentro desde la punta, a de lado
                double[] q = Gate.plan(end + in * d, a); int[] w = s.world((int) Math.round(q[0]), (int) Math.round(q[1]));
                return new double[]{w[0] + .5, g.road(end + in * Math.max(0, d)), w[1] + .5};
            };
            double[] head = at.apply(0, 0);
            World.C.clear(); load(l, (int) head[0], (int) head[2], 8);
            String n = "cabeza" + (e + 1);
            double[] m = at.apply(38, 0), ahead = at.apply(39, 0);
            shot(l, p, n + "_arriba.png", new double[]{m[0], m[1] + 62, m[2]}, new double[]{ahead[0], m[1], ahead[2]});
            double[] o = at.apply(-16, -2), t = at.apply(36, 0);
            shot(l, p, n + "_calle.png", new double[]{o[0], head[1] + 4.6, o[2]}, new double[]{t[0], t[1] + 1, t[2]});
            double[] i = at.apply(44, 2), x = at.apply(-30, 0);
            shot(l, p, n + "_salida.png", new double[]{i[0], i[1] + 5, i[2]}, new double[]{x[0], head[1], x[2]});
            double[] side = at.apply(-28, e == 0 ? -40 : 40), mid = at.apply(32, 0);
            shot(l, p, n + "_lado.png", new double[]{side[0], head[1] + 24, side[2]}, new double[]{mid[0], head[1] - 3, mid[2]});
        }
        double[] cx = new double[2], cz = new double[2];
        for (int e = 0; e < 2; e++) {
            Road r = e == 0 ? k.front() : k.back(); int x = (int) r.x[0], z = (int) r.z[0];
            City c = p.cityNear(x, z, 80); cx[e] = c.cx; cz[e] = c.cz;
            World.C.clear(); load(l, x, z, 8);
            int y = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z);
            double d = Math.max(1, Math.hypot(x - c.cx, z - c.cz)), ux = (x - c.cx) / d, uz = (z - c.cz) / d; // desde fuera, mirando a la ciudad
            shot(l, p, "ciudad" + (e + 1) + ".png", new double[]{x + ux * 90, y + 85, z + uz * 90}, new double[]{x - ux * 30, y, z - uz * 30});
        }
        World.C.clear();
        int side = (int) Math.max(Math.abs(cx[0] - cx[1]), Math.abs(cz[0] - cz[1])) + 2400;
        World.run(l.getServer(), new String[]{"wmap", "union.png", "" + side, "" + (int) (cx[0] + cx[1]) / 2, "" + (int) (cz[0] + cz[1]) / 2});
    }

    private Puente() {}
}
