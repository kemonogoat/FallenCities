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
        for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) {
            var o = p.landmarks.at(Struct.GOLDEN_GATE, i, j);
            if (o == null) continue;
            var q = Strait.shape(p.t, o);
            Road r = p.access.road(o);
            System.out.println("DEV puente " + q.state() + " en " + o.x + " " + o.z + " frente " + o.front + ", extremos " + q.e0() + " y " + q.e1() + ", tablero " + q.deck() + ", fondo " + q.bed() + ", fuerte " + (q.fort() == Strait.NO_FORT ? "no (ladera)" : q.fort()) + ", carretera " + (r == null ? "ninguna" : r.n + " puntos"));
            if ((slope ? q.fort() == Strait.NO_FORT : q.state() == want) && (best == null || Math.hypot(o.x, o.z) < Math.hypot(best.x, best.z))) best = o;
        }
        return best;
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

    private Puente() {}
}
