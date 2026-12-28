package com.fallencities.dev;

import com.fallencities.Struct;
import com.fallencities.build.B;
import com.fallencities.build.Theme;
import com.fallencities.build.Vox;
import com.fallencities.gen.BigGen;
import com.fallencities.plan.*;
import java.io.File;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Pruebas de los recintos de plan/Big. Medidas en el plano del edificio, con el frente al norte; alto, respecto a su suelo. */
final class Grande {
    private static final int M = 6;
    private static Big s;
    private static Vox v;
    private static boolean[] ok;

    static void run(MinecraftServer m, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        switch (a[1]) {
            case "cuenta" -> { // grande cuenta n: metrópolis en n celdas a la redonda, qué cabe en cada una y cuánto tarda su plano
                int n = i(a[2]), c = 0; long ms = 0, most = 0; Map<Struct, Integer> got = new EnumMap<>(Struct.class);
                for (int x = -n; x <= n; x++) for (int z = -n; z <= n; z++) {
                    Site q = p.siteAt(x, z);
                    if (q == null || !q.mega()) continue;
                    long t = System.nanoTime(); City y = p.cityAt(q); t = (System.nanoTime() - t) / 1000000; ms += t; most = Math.max(most, t); c++;
                    var b = new StringBuilder("DEV   " + y.name + " R" + y.R + " " + y.lots.size() + " parcelas " + t + " ms:");
                    for (Big o : y.bigs) { got.merge(o.type, 1, Integer::sum); b.append(' ').append(o.type).append(String.format(Locale.ROOT, " %d,%d,%d %dx%d d%.2f %s;", o.bx0, o.level, o.bz0, o.x1 - o.x0 + 1, o.z1 - o.z0 + 1, y.dist((o.x0 + o.x1) / 2., (o.z0 + o.z1) / 2.), o.front)); }
                    System.out.println(b);
                }
                System.out.println("DEV grande: " + c + " metropolis, " + got + ", plano " + ms / Math.max(1, c) + " ms de media y " + most + " el peor");
            }
            case "ir" -> { // grande ir TIPO [x z]: elige el más cercano
                long t = System.nanoTime();
                s = Big.nearest(p, Struct.valueOf(a[2]), a.length > 4 ? i(a[3]) : 0, a.length > 4 ? i(a[4]) : 0, 6);
                System.out.println("DEV grande " + a[2] + (s == null ? " ninguno" : " en " + s.bx0 + " " + s.level + " " + s.bz0 + " frente " + s.front + " llegada " + s.arrival().toShortString() + " recinto " + (s.x1 - s.x0 + 1) + "x" + (s.z1 - s.z0 + 1)) + " en " + (System.nanoTime() - t) / 1000000 + " ms");
                if (s != null) World.city = p.cityNear(s.x0, s.z0, 0);
            }
            case "gen" -> { // grande gen [margen]
                if (s == null) return;
                BigGen.NANOS.set(0); BigGen.CHUNKS.set(0); long mem = used();
                World.run(m, new String[]{"gen", "" + (s.x0 + s.x1) / 2, "" + (s.z0 + s.z1) / 2, "" + ((Math.max(s.x1 - s.x0, s.z1 - s.z0) / 2 + (a.length > 2 ? i(a[2]) : 16)) / 16 + 1)});
                System.out.printf(Locale.ROOT, "DEV grande %s: %d chunks, %.2f ms cada uno; memoria %d -> %d MB%n", s.type, BigGen.CHUNKS.get(), BigGen.NANOS.get() / 1e6 / Math.max(1, BigGen.CHUNKS.get()), mem, used());
            }
            case "ver" -> { // grande ver salida u alto v  u alto v [fov]: desde el primer punto hacia el segundo
                if (s == null) return;
                int[] c = s.world(i(a[3]), i(a[5])), d = s.world(i(a[6]), i(a[8]));
                double x = d[0] - c[0], y = n(a[4]) - n(a[7]), z = d[1] - c[1];
                World.shotAt(l, a[2], c[0] + .5, s.level + n(a[4]), c[1] + .5, Math.toDegrees(Math.atan2(-x, z)), Math.toDegrees(Math.atan2(y, Math.hypot(x, z))), a.length > 9 ? n(a[9]) : 75, p);
            }
            case "suelto" -> loose(Struct.valueOf(a[2]), a.length > 3 ? Long.parseLong(a[3]) : 1, a.length > 4 ? n(a[4]) : .4, a.length > 5 ? Theme.valueOf(a[5]) : Theme.TEMPERATE, a.length > 6 ? i(a[6]) : 0);
            case "foto" -> { // grande foto salida u alto v  u alto v [fov] [corte]: del suelto
                double x = n(a[6]) - n(a[3]), y = n(a[4]) - n(a[7]), z = n(a[8]) - n(a[5]);
                int cut = a.length > 10 ? i(a[10]) + v.g : 9999;
                Shot.render((q, h, o) -> h >= cut ? null : v.get(q, h, o), new int[]{0, 0, 0}, new int[]{v.sx, v.sy, v.sz}, new double[]{n(a[3]) + M + .5, n(a[4]) + v.g, n(a[5]) + M + .5}, Math.toDegrees(Math.atan2(-x, z)), Math.toDegrees(Math.atan2(y, Math.hypot(x, z))), a.length > 9 ? n(a[9]) : 75, 900, 620, new File(a[2]));
            }
            case "anda" -> walk(a.length > 2);
            case "capa" -> { // grande capa y... (. se llega, o de pie sin llegar, espacio aire, # macizo, B barril, S generador)
                for (int k = 2; k < a.length; k++) { int y = i(a[k]) + v.g; System.out.println("CAPA y" + a[k]);
                    for (int z = 0; z < v.sz; z++) { var b = new StringBuilder("CAPA "); for (int x = 0; x < v.sx; x++) { BlockState q = v.get(x, y, z); b.append(q != null && q.is(Blocks.SPAWNER) ? 'S' : q != null && q.is(Blocks.BARREL) ? 'B' : ok != null && ok[Access.at(v, x, y, z)] ? '.' : Access.stand(v, x, y, z) ? 'o' : Access.pass(v, x, y, z) ? ' ' : '#'); } System.out.println(b); } }
            }
            default -> System.out.println("DEV grande: cuenta, ir, gen, ver, suelto, foto, anda, capa");
        }
    }

    private static void loose(Struct t, long seed, double decay, Theme th, int size) {
        Big b = Big.loose(t, size, seed, decay, th);
        int lo = 0, hi = 4, w = b.x1 - b.x0 + 1, d = b.z1 - b.z0 + 1;
        long t0 = System.nanoTime(), cells = 0;
        for (Big.Part p : b.parts) { Vox q = p.vox(); cells += (long) q.sx * q.sy * q.sz; lo = Math.min(lo, p.y - b.level - q.g); hi = Math.max(hi, p.y - b.level - q.g + q.sy); }
        long ms = (System.nanoTime() - t0) / 1000000;
        v = new Vox(w, hi - lo + 4, d, 2 - lo);
        for (int y = 0; y <= v.g; y++) v.fill(0, y, 0, w - 1, y, d - 1, y == v.g ? "grass_block" : "stone");
        for (Big.Part p : b.parts) v.paste(p.vox(), p.x0 - b.x0, p.y - b.level + v.g - p.vox().g, p.z0 - b.z0);
        System.out.println("DEV suelto " + t + " semilla " + seed + ": " + b.parts.size() + " piezas, " + cells * 2 / 1024 + " KB, " + ms + " ms, alto " + (hi - 1) + ", hondo " + lo);
        ok = null;
    }

    /** ¿Se llega a todo desde la calle? Por alturas: puestos de pie bajo techo o al aire, a cuántos se llega, y barriles sin nadie que pueda abrirlos. */
    private static void walk(boolean list) {
        ok = Access.reach(v);
        int top = 0, lost = 0, all = 0, sp = 0; var by = new TreeMap<Integer, int[]>(); var far = new ArrayList<String>();
        for (int y = 1; y < v.sy - 1; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
            BlockState q = v.get(x, y, z);
            if (q != null && q.is(Blocks.SPAWNER)) sp++;
            if (q != null && q.is(Blocks.BARREL)) {
                all++; boolean near = false;
                for (int dy = -2; dy <= 1; dy++) for (int e = -2; e <= 2; e++) for (int f = -2; f <= 2; f++) near |= v.in(x + e, y + dy, z + f) && ok[Access.at(v, x + e, y + dy, z + f)];
                if (!near) { lost++; far.add((x - M) + "," + (y - v.g) + "," + (z - M)); }
            }
            boolean on = ok[Access.at(v, x, y, z)], st = v.solid(x, y - 1, z) && Access.pass(v, x, y, z) && Access.pass(v, x, y + 1, z);
            if (on && !v.empty(x, y - 1, z)) top = Math.max(top, y - v.g);
            if (st) { int[] n = by.computeIfAbsent(y - v.g, k -> new int[2]); n[0]++; if (on) n[1]++; }
        }
        System.out.println("DEV anda: mas alto pisado " + top + ", barriles " + all + " (" + lost + " inalcanzables" + (lost > 0 ? " " + far.subList(0, Math.min(12, far.size())) : "") + "), generadores " + sp);
        var b = new StringBuilder("DEV anda por alturas (se llega/hay):");
        for (var e : by.entrySet()) if (e.getValue()[0] >= 12) b.append(' ').append(e.getKey()).append(':').append(e.getValue()[1]).append('/').append(e.getValue()[0]);
        System.out.println(b);
        if (!list) return;
        // zonas aisladas de más de 12 puestos
        boolean[] seen = ok.clone(); int shown = 0;
        for (int y = 1; y < v.sy - 2; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
            if (seen[Access.at(v, x, y, z)] || !Access.stand(v, x, y, z)) continue;
            var q = new ArrayDeque<int[]>(); var g = new ArrayList<int[]>(); seen[Access.at(v, x, y, z)] = true; q.add(new int[]{x, y, z}); Access.spread(v, q, seen, g);
            if (g.size() > 12 && shown++ < 30) System.out.println("DEV   aislada: " + g.size() + " desde " + (x - M) + "," + (y - v.g) + "," + (z - M));
        }
    }

    private static long used() { System.gc(); return (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1048576; }

    private static int i(String s) { return Integer.parseInt(s); }

    private static double n(String s) { return Double.parseDouble(s); }
}
