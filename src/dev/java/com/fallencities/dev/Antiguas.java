package com.fallencities.dev;

import com.fallencities.build.*;
import java.io.File;
import java.util.*;
import net.minecraft.world.level.block.Blocks;

/** Derinkuyu sin servidor: «clase com.fallencities.dev.Antiguas$Anda» repasa semillas a pie; «$Corte» dibuja cortes verticales en CARPETA. */
public final class Antiguas {
    public static final class Anda {
        public static void go() {
            for (long s = 1; s <= Integer.parseInt(System.getenv().getOrDefault("CUANTAS", "10")); s++) {
                long t = System.nanoTime(); Vox v = Derinkuyu.make(s, Theme.TEMPERATE); t = (System.nanoTime() - t) / 1000000;
                boolean[] ok = Access.reach(v);
                int all = 0, got = 0, box = 0, no = 0, sp = 0; var bad = new TreeMap<Integer, Integer>(); var where = new ArrayList<String>();
                for (int y = 1; y < v.g; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
                    var b = v.get(x, y, z);
                    if (b != null && b.is(Blocks.SPAWNER)) sp++;
                    if (b != null && b.is(Blocks.BARREL)) { box++; boolean near = false; for (int q = 0; q < 75 && !near; q++) { int a = x + q % 5 - 2, c = y + q / 25 - 1, d = z + q / 5 % 5 - 2; near = v.in(a, c, d) && ok[Access.at(v, a, c, d)]; } if (!near) no++; }
                    if (b == null || !b.isAir() || !v.solid(x, y - 1, z) || !Access.pass(v, x, y + 1, z)) continue;
                    all++; if (ok[Access.at(v, x, y, z)]) got++; else { bad.merge(y, 1, Integer::sum); if (where.size() < 4) where.add(x + "," + y + "," + z); }
                }
                System.out.println("DEV anda " + s + ": " + v.sx + "x" + v.sy + "x" + v.sz + " calle " + v.g + ", " + t + " ms, se llega a " + got + " de " + all + ", barriles " + box + " (sin llegar " + no + "), generadores " + sp + ", túneles perdidos " + Derinkuyu.LOST.getAndSet(0) + (bad.isEmpty() ? "" : " MAL " + bad + " " + where));
            }
        }
    }

    public static final class Corte {
        public static void go() throws Exception {
            long s = Long.parseLong(System.getenv().getOrDefault("SEMILLA", "1")); Vox v = Derinkuyu.make(s, Theme.TEMPERATE); String dir = System.getenv("CARPETA");
            for (int cut : new int[]{30, 60, 85}) Shot.render((x, y, z) -> z < cut ? null : v.get(x, y, z), new int[]{0, 0, 0}, new int[]{v.sx, v.sy, v.sz}, new double[]{v.sx / 2., v.sy * .52, cut - 125}, 0, 0, 42, 1500, 1000, new File(dir, "corte_" + s + "_" + cut + ".png"));
        }
    }

    /** Una vista de cada tipo de sala (SALA=TIPO,nº para otra), desde el rincón libre más lejano. */
    public static final class Dentro {
        public static void go() throws Exception {
            long s = Long.parseLong(System.getenv().getOrDefault("SEMILLA", "1")); Vox v = Derinkuyu.make(s, Theme.TEMPERATE); String dir = System.getenv("CARPETA");
            rooms(v, Derinkuyu.places(s, 12, 200), dir, Integer.parseInt(System.getenv().getOrDefault("CADA", "1")));
        }
    }

    private static void rooms(Vox v, List<Map.Entry<String, int[]>> places, String dir, int most) throws Exception {
            var seen = new HashMap<String, Integer>();
            for (var o : places) {
                String kind = o.getKey().split("_")[0]; int n = seen.merge(kind, 1, Integer::sum); if (n > most) continue;
                int[] c = o.getValue(); int y = c[2] + v.g, bx = c[1], bz = c[3]; double best = -1;
                for (int x = c[1] - 12; x <= c[1] + 12; x++) for (int z = c[3] - 12; z <= c[3] + 12; z++) { // se ve el centro en línea recta
                    double d = Math.hypot(x - c[1], z - c[3]); if (d <= best || d > 6.5 || !v.in(x, y, z)) continue;
                    boolean ok = true; for (int t = 0; t <= 24 && ok; t++) { int a = (int) Math.floor(x + .5 + (c[1] - x) * t / 24.), b = (int) Math.floor(z + .5 + (c[3] - z) * t / 24.); ok = Access.pass(v, a, y + 1, b) && v.get(a, y + 1, b) != null; }
                    if (ok) { best = d; bx = x; bz = z; }
                }
                Shot.render(v::get, new int[]{0, 0, 0}, new int[]{v.sx, v.sy, v.sz}, new double[]{bx + .5, y + 1.7, bz + .5}, Math.toDegrees(Math.atan2(-(c[1] - bx + .01), c[3] - bz)), 6, 85, 900, 600, new File(dir, "sala_" + kind + "_" + n + ".png"));
            }
    }

    /** En el mundo ya generado: agua o bloques ajenos dentro, piedra que falta y si se llega a pie desde la plaza. */
    static void world(net.minecraft.server.level.ServerLevel l, com.fallencities.plan.Landmarks.Spot s, com.fallencities.plan.WorldPlan p, boolean shots) throws Exception {
        if (s == null || !(s.cache instanceof Vox m)) { System.out.println("DEV derinkuyu: sin generar"); return; }
        int g = com.fallencities.plan.Under.entry(p.t, s);
        Vox v = new Vox(m.sx, m.sy, m.sz, m.g); var c = new net.minecraft.core.BlockPos.MutableBlockPos();
        int wet = 0, odd = 0, gone = 0, air = 0; var what = new TreeMap<String, Integer>(); int top = 0, high = 0;
        for (int x = 0; x < m.sx; x++) for (int z = 0; z < m.sz; z++) { for (int y = 0; y < m.sy; y++) {
            var q = l.getBlockState(c.set(s.x0 + x, g - m.g + y, s.z0 + z)); var o = m.get(x, y, z); v.set(x, y, z, q.is(net.minecraft.world.level.block.Blocks.SNOW) ? B.AIR : q); // la nieve en capas se pisa
            if (o == null || y > m.g) continue;
            if (o.isAir()) { air++; if (!q.getFluidState().isEmpty()) wet++; else if (!q.isAir()) { odd++; what.merge("+" + B.key(q), 1, Integer::sum); } }
            else if (!q.is(o.getBlock())) { gone++; what.merge(B.key(o) + ">" + B.key(q), 1, Integer::sum); }
        } }
        var ok = new boolean[(v.sx + 2) * (v.sz + 2) * (v.sy + 2)]; var q = new ArrayDeque<int[]>();
        int[] in = s.world(54, 54); // el rellano de la entrada, en el suelo
        q.add(new int[]{in[0] - s.x0, v.g + 1, in[1] - s.z0});
        { int[] o = q.peek(); ok[Access.at(v, o[0], o[1], o[2])] = true; Access.spread(v, q, ok, null); }
        int all = 0, got = 0; for (int y = 1; y < v.g; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) if (m.get(x, y, z) == B.AIR && m.solid(x, y - 1, z) && Access.pass(m, x, y + 1, z)) { all++; if (ok[Access.at(v, x, y, z)]) got++; }
        boolean out = false; // ¿se sale andando desde el rellano hasta 16 bloques de él?
        for (int y = v.g - 7; y < v.sy - 2; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) out |= ok[Access.at(v, x, y, z)] && y >= v.g - 2 && Math.max(Math.abs(x + s.x0 - in[0]), Math.abs(z + s.z0 - in[1])) >= 16 && Access.pass(v, x, y, z);
        System.out.println("DEV derinkuyu: se sale andando " + out);
        System.out.println("DEV derinkuyu: boca " + g + " (sitio " + s.g + "), fondo " + (g - m.g) + ", aire " + air + ", con agua " + wet + ", con otra cosa " + odd + ", cambiado " + gone + " " + what + "; a pie se llega a " + got + " de " + all);
        if (!shots) return;
        int[] d = com.fallencities.gen.DerinkuyuGen.room(s, p.t, l.getMinBuildHeight()); var at = new ArrayList<Map.Entry<String, int[]>>();
        for (var o : Derinkuyu.places(s.seed, d[0], d[1])) { int[] a = o.getValue().clone(), w = s.world(a[1], a[3]); a[1] = w[0] - s.x0; a[3] = w[1] - s.z0; at.add(Map.entry(o.getKey(), a)); }
        rooms(v, at, ".", 2);
        for (int cut : new int[]{40, 62}) Shot.render((x, y, z) -> z < cut ? null : v.get(x, y, z), new int[]{0, 0, 0}, new int[]{v.sx, v.sy, v.sz}, new double[]{v.sx / 2., v.sy * .5, cut - 150}, 0, 0, 42, 1500, 1100, new File("corte_" + cut + ".png"));
    }

    /** La plaza, la bajada, una puerta redonda, una escalera y un pozo de ventilación. */
    public static final class Pasos {
        public static void go() throws Exception {
            long s = Long.parseLong(System.getenv().getOrDefault("SEMILLA", "1")); Vox v = Derinkuyu.make(s, Theme.TEMPERATE); String dir = System.getenv("CARPETA");
            see(v, dir, "bajada", 55, v.g + 2.2, 55, 64, v.g - 7, 55);
            for (var o : Derinkuyu.places(s, 12, 200)) if (o.getKey().startsWith("WAY") && o.getValue()[0] == 3) {
                int[] c = o.getValue(); var d = net.minecraft.core.Direction.byName(o.getKey().substring(4)); var e = d.getClockWise(); double y = c[2] + v.g + 1.7, x = c[1] + .5, z = c[3] + .5;
                see(v, dir, "puerta", x + d.getStepX() * -.3, y, z + d.getStepZ() * -.3, x + d.getStepX() * 2 + e.getStepX() * 3.5, y, z + d.getStepZ() * 2 + e.getStepZ() * 3.5);
                see(v, dir, "escalera", x + d.getStepX() * 2 + e.getStepX() * .5, y, z + d.getStepZ() * 2 + e.getStepZ() * .5, x + d.getStepX() * 12, y - 8, z + d.getStepZ() * 12);
                see(v, dir, "arriba", x + d.getStepX() * 14 + e.getStepX() * .5, y - 8, z + d.getStepZ() * 14 + e.getStepZ() * .5, x + d.getStepX() * 4, y, z + d.getStepZ() * 4); break;
            }
            for (var o : Derinkuyu.places(s, 12, 200)) if (o.getKey().equals("VENT") && o.getValue()[0] == 2) { int[] c = o.getValue(); see(v, dir, "pozo", c[1] + .5, c[2] + v.g + 1.7, c[3] + .5, c[1] + (Math.abs(c[1] - 60) == 8 ? 60 - c[1] : 0) + .5, c[2] + v.g + 1, c[3] + (Math.abs(c[3] - 60) == 8 ? 60 - c[3] : 0) + .6); break; }
        }
    }

    private static void see(Vox v, String dir, String name, double x, double y, double z, double a, double b, double c) throws Exception {
        double p = Math.toDegrees(Math.atan2(y - b, Math.hypot(a - x, c - z)));
        Shot.render(v::get, new int[]{0, 0, 0}, new int[]{v.sx, v.sy, v.sz}, new double[]{x, y, z}, Math.toDegrees(Math.atan2(-(a - x), c - z)), p, 85, 900, 600, new File(dir, "sala_z" + name + ".png"));
    }

    private Antiguas() {}
}
