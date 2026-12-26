package com.fallencities.dev;

import com.fallencities.Struct;
import com.fallencities.gen.SpotProbe;
import com.fallencities.plan.*;
import java.io.File;
import java.util.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Una estructura de Landmarks generada entera sin servidor, sobre el terreno de vanilla imitado y sin vegetación:
 * «obra ir TIPO mundo x z», «obra gen [margen]», «obra ver salida u alto v u alto v [fov]» (como hito ver), «obra pie u alto v» (qué se alcanza andando desde ahí) y «obra vuelo [n]» (trozos en el aire).
 */
final class Obra {
    private static WorldPlan w;
    private static Landmarks.Spot s;
    private static SpotProbe g;

    static void run(String[] a) throws Exception {
        switch (a[1]) {
            case "ir" -> {
                w = Offline.plan(20261222L + Integer.parseInt(a[3]) * 7919L);
                s = w.landmarks.nearest(Struct.valueOf(a[2]), Integer.parseInt(a[4]), Integer.parseInt(a[5]), 4);
                System.out.println("DEV obra " + (s == null ? "ninguna" : s.x + " " + s.g + " " + s.z + " frente " + s.front));
            }
            case "gen" -> {
                g = new SpotProbe(s, w, Offline.last, a.length > 2 ? Integer.parseInt(a[2]) : 40);
                System.out.printf(Locale.ROOT, "DEV obra: %d chunks, %.2f ms cada uno sin el peor, que tarda %.0f%n", g.chunks, (g.ms - g.worst) / (g.chunks - 1), g.worst);
            }
            case "ver" -> {
                double[] c = at(a, 3), d = at(a, 6); double x = d[0] - c[0], y = c[1] - d[1], z = d[2] - c[2];
                Shot.render(g::get, new int[]{g.x0, g.lo, g.z0}, new int[]{g.x0 + g.sx, g.lo + g.sy, g.z0 + g.sz}, c, Math.toDegrees(Math.atan2(-x, z)), Math.toDegrees(Math.atan2(y, Math.hypot(x, z))), a.length > 9 ? Double.parseDouble(a[9]) : 75, 1280, 800, new File(a[2]));
            }
            case "pie" -> pie(Integer.parseInt(a[2]), Double.parseDouble(a[3]), Integer.parseInt(a[4]));
            case "capa" -> { // obra capa u0 v0 u1 v1 y... : # macizo, . aire, * alcanzado, / peldaño, D puerta, H escala, ~ agua, o lo demás
                for (int k = 6; k < a.length; k++) { int y = s.g + Integer.parseInt(a[k]); System.out.println("DEV capa y" + a[k]);
                    for (int v = Integer.parseInt(a[3]); v <= Integer.parseInt(a[5]); v++) { var b = new StringBuilder("DEV " + v + " "); for (int u = Integer.parseInt(a[2]); u <= Integer.parseInt(a[4]); u++) { int[] m = s.world(u, v); BlockState q = g.get(m[0], y, m[1]); b.append(q == null ? '?' : q.getBlock() instanceof StairBlock ? '/' : q.getBlock() instanceof DoorBlock ? 'D' : q.getBlock() instanceof LadderBlock ? 'H' : ok != null && ok[g.i(m[0], y, m[1])] ? '*' : q.isAir() ? '.' : !q.getFluidState().isEmpty() ? '~' : pass(q) ? ',' : q.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO) ? '#' : 'o'); } System.out.println(b); } }
            }
            case "que" -> { for (int u = Integer.parseInt(a[2]); u <= Integer.parseInt(a[5]); u++) { int[] m = s.world(u, Integer.parseInt(a[4])); System.out.println("DEV que " + u + ": " + g.get(m[0], s.g + Integer.parseInt(a[3]), m[1])); } } // obra que u0 alto v u1: bloques de una fila
            case "vuelo" -> vuelo(a.length > 2 ? Integer.parseInt(a[2]) : 20);
            default -> System.out.println("DEV obra: ir, gen, ver");
        }
    }

    private static boolean[] ok;

    private static boolean solid(int x, int y, int z) { BlockState b = g.get(x, y, z); return b != null && !b.isAir() && !pass(b) && b.getFluidState().isEmpty(); }

    /** Cuerpo sin estorbos: aire, plantas, puertas y trampillas abiertas. */
    private static boolean pass(BlockState b) { return b == null || b.isAir() || b.getBlock() instanceof DoorBlock || b.getBlock() instanceof FenceGateBlock || b.getBlock() instanceof LadderBlock || b.getFluidState().isEmpty() && b.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO).isEmpty(); }

    private static boolean low(int x, int y, int z) { BlockState b = g.get(x, y, z); if (b == null || pass(b)) return true; return b.getFluidState().isEmpty() && b.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO).max(net.minecraft.core.Direction.Axis.Y) <= .5; }

    private static boolean climb(int x, int y, int z) { BlockState b = g.get(x, y, z); return b != null && (b.getBlock() instanceof LadderBlock || b.getBlock() instanceof VineBlock); }

    /** De pie en (x,y,z): el cuerpo cabe y hay algo debajo; un peldaño o una losa cuentan como suelo de su propia celda. */
    private static boolean stand(int x, int y, int z) {
        BlockState b = g.get(x, y, z), d = g.get(x, y - 1, z);
        if (b == null || d == null || !pass(g.get(x, y + 1, z))) return false;
        if (b.getBlock() instanceof StairBlock || low(x, y, z) && !pass(b)) return pass(g.get(x, y + 2, z)) && !(b.getBlock() instanceof StairBlock && b.getValue(StairBlock.HALF) == net.minecraft.world.level.block.state.properties.Half.TOP);
        return pass(b) && b.getFluidState().isEmpty() && (solid(x, y - 1, z) && !(d.getBlock() instanceof FenceBlock || d.getBlock() instanceof WallBlock) || climb(x, y, z));
    }

    /** Todo lo que se alcanza andando desde un punto, y las casas de una ciudad costera en las que se entra, por plantas. */
    private static void pie(int u, double h, int v) {
        double[] o = at(new String[]{"" + u, "" + h, "" + v}, 0); int x = (int) Math.floor(o[0]), y = (int) o[1], z = (int) Math.floor(o[2]);
        ok = new boolean[g.at.length]; var q = new ArrayDeque<int[]>();
        for (int k = 6; k > -30; k--) if (stand(x, y + k, z)) { q.add(new int[]{x, y + k, z}); ok[g.i(x, y + k, z)] = true; break; }
        int n = 0;
        while (!q.isEmpty()) {
            int[] c = q.poll(); n++;
            for (int d = 0; d < 5; d++) for (int e = -3; e <= 1; e++) {
                int a = c[0] + (d == 0 ? 1 : d == 1 ? -1 : 0), b = c[2] + (d == 2 ? 1 : d == 3 ? -1 : 0), t = c[1] + e, i = g.i(a, t, b);
                if (i < 0 || ok[i] || !stand(a, t, b)) continue;
                if (d == 4 && !(climb(a, Math.min(t, c[1]), b) && Math.abs(e) == 1)) continue;
                if (e > 0 && !pass(g.get(c[0], c[1] + 2, c[2]))) continue;
                boolean free = true; for (int k = t + 1; k <= c[1] + 1; k++) free &= pass(g.get(a, k, b));
                if (d < 4 && !free) continue;
                ok[i] = true; q.add(new int[]{a, t, b});
            }
        }
        System.out.println("DEV pie: " + n + " puestos desde " + u + "," + v);
        if (s.type != Struct.HARBOR) return;
        var p = new com.fallencities.gen.CoastPlan(s, w.t);
        for (int[] c : new int[][]{{60, 1, 95}, {113, 1, 160}, {230, 1, 112}, {215, 0, 72}, {237, 0, 232}, {300, 0, 33}, {165, 1, 100}, {131, 1, 40}}) System.out.println("DEV pie " + c[0] + "," + c[2] + ": " + (near(c[0], c[2], 2, -3, 60) ? "sí" : "NO"));
        int in = 0, all = 0, got = 0; var bad = new StringBuilder(); var part = new StringBuilder(); int bads = 0, parts = 0;
        for (var l : p.lots) {
            int f = l.plan().down() + l.plan().up(), r = 0; all += f;
            for (int k = 0; k < f; k++) { boolean hit = false; for (int a = 2; a < l.w() - 2 && !hit; a++) for (int b = 2; b < l.d() - 2 && !hit; b++) { int[] m = s.world(l.u() + a, l.v() + b); for (int t = 0; t < 3; t++) { int i = g.i(m[0], l.y() + 4 * k + 1 + t, m[1]); hit |= ok[i]; } } if (hit) r++; }
            got += r;
            if (r > 0) in++; else if (bads++ < 14) bad.append(" ").append(l.u()).append(',').append(l.v()).append(" y").append(l.y() - s.g).append(" ").append(l.turn()).append(" ").append(l.plan());
            if (r > 0 && r < f && parts++ < 14) part.append(" ").append(l.u()).append(',').append(l.v()).append(" y").append(l.y() - s.g).append(" ").append(l.plan()).append(' ').append(r).append('/').append(f);
        }
        System.out.println("DEV pie casas: se entra en " + in + " de " + p.lots.size() + ", plantas " + got + " de " + all + "; cerradas" + bad + "; a medias " + parts + part);
        int bar = 0, open = 0; for (int i = 0; i < g.at.length; i++) if (g.at[i] != null && g.at[i].is(Blocks.BARREL)) { bar++; int a = i % g.sx, b = i / g.sx % g.sz, c = i / g.sx / g.sz; boolean hit = false; for (int e = -2; e <= 2 && !hit; e++) for (int d = -2; d <= 2 && !hit; d++) for (int t = -2; t <= 1; t++) { int j = g.i(g.x0 + a + e, g.lo + c + t, g.z0 + b + d); hit |= j >= 0 && ok[j]; } if (hit) open++; }
        System.out.println("DEV pie barriles al alcance " + open + " de " + bar);
    }

    private static boolean near(int u, int v, int r, int lo, int hi) { for (int a = -r; a <= r; a++) for (int b = -r; b <= r; b++) { int[] m = s.world(u + a, v + b); for (int y = lo; y < hi; y++) { int i = g.i(m[0], s.g + y, m[1]); if (i >= 0 && ok[i]) return true; } } return false; }

    /** Trozos que no tocan el suelo ni en diagonal. */
    private static void vuelo(int max) {
        boolean[] t = new boolean[g.at.length]; var q = new ArrayDeque<Integer>(); int L = g.sx * g.sz, n = 0;
        for (int i = 0; i < L; i++) { t[i] = true; q.add(i); }
        flood(t, q, null);
        var l = new ArrayList<String>();
        for (int i = 0; i < g.at.length; i++) if (!t[i] && full(i)) { t[i] = true; q.add(i); int[] c = {0}; flood(t, q, c); n++; int[] m = s.local(g.x0 + i % g.sx, g.z0 + i / g.sx % g.sz); l.add(m[0] + "," + (g.lo + i / L - s.g) + "," + m[1] + " x" + c[0] + " " + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(g.at[i].getBlock()).getPath()); }
        System.out.println("DEV vuelo: " + n + " trozos en el aire " + l.subList(0, Math.min(max, l.size())));
    }

    private static boolean full(int i) { BlockState b = g.at[i]; return b != null && !b.isAir() && !(b.getBlock() instanceof LiquidBlock); }

    private static void flood(boolean[] t, ArrayDeque<Integer> q, int[] c) {
        int L = g.sx * g.sz;
        while (!q.isEmpty()) {
            int i = q.poll(), x = i % g.sx, z = i / g.sx % g.sz, y = i / L; if (c != null) c[0]++;
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int e = -1; e <= 1; e++) { if (x + a < 0 || x + a >= g.sx || z + b < 0 || z + b >= g.sz || y + e < 0 || y + e >= g.sy) continue; int j = (y + e) * L + (z + b) * g.sx + x + a; if (!t[j] && full(j)) { t[j] = true; q.add(j); } }
        }
    }

    private static double[] at(String[] a, int k) { int[] q = s.world(Integer.parseInt(a[k]), Integer.parseInt(a[k + 2])); return new double[]{q[0] + .5, s.g + Double.parseDouble(a[k + 1]), q[1] + .5}; }
}
