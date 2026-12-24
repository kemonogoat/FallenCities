package com.fallencities.dev;

import com.fallencities.Struct;
import com.fallencities.build.*;
import com.fallencities.plan.*;
import java.io.File;
import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** Comprueba que un volumen se recorre a pie y no tiene nada en el aire. Medidas del plano; alto, respecto a su suelo (en la petrolera, la superficie del mar). */
final class Mar {
    private static final int M = 6;
    private static Vox v;
    private static boolean[] ok;

    /** Volumen de otra prueba, para mirarlo con las mismas órdenes. */
    static void set(Vox q) { v = q; ok = null; }

    static void run(MinecraftServer m, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        switch (a[1]) {
            case "suelto" -> { // mar suelto TIPO [semilla] [clima]
                Struct t = Struct.valueOf(a[2]); long seed = a.length > 3 ? Long.parseLong(a[3]) : 1; Theme th = a.length > 4 ? Theme.valueOf(a[4]) : Theme.TEMPERATE;
                long t0 = System.nanoTime(); int n = 1; long cells = 0;
                if (t == Struct.OIL_RIG) {
                    Vox q = OilRig.make(seed, th); cells = (long) q.sx * q.sy * q.sz;
                    v = new Vox(q.sx + 2 * M, q.sy + 4, q.sz + 2 * M, q.g); v.paste(q, M, 0, M);
                } else {
                    Big b = Big.loose(t, seed, .3, th); n = b.parts.size(); int lo = 0, hi = 4;
                    for (Big.Part o : b.parts) { Vox q = o.vox(); cells += (long) q.sx * q.sy * q.sz; lo = Math.min(lo, o.y - b.level - q.g); hi = Math.max(hi, o.y - b.level - q.g + q.sy); }
                    v = new Vox(b.x1 - b.x0 + 1, hi - lo + 4, b.z1 - b.z0 + 1, 2 - lo);
                    for (int y = 0; y <= v.g; y++) v.fill(0, y, 0, v.sx - 1, y, v.sz - 1, y == v.g ? "grass_block" : "stone");
                    for (Big.Part o : b.parts) v.paste(o.vox(), o.x0 - b.x0, o.y - b.level + v.g - o.vox().g, o.z0 - b.z0);
                }
                ok = null;
                System.out.println("DEV mar " + t + " semilla " + seed + ": " + n + " piezas, " + v.sx + "x" + v.sy + "x" + v.sz + ", " + cells * 2 / 1048576 + " MB, " + (System.nanoTime() - t0) / 1000000 + " ms");
            }
            case "foto" -> { // mar foto salida u alto v  u alto v [fov] [corte]
                double x = n(a[6]) - n(a[3]), y = n(a[4]) - n(a[7]), z = n(a[8]) - n(a[5]);
                int cut = a.length > 10 ? i(a[10]) + v.g : 9999;
                Shot.render((q, h, o) -> h >= cut ? null : v.get(q, h, o), new int[]{0, 0, 0}, new int[]{v.sx, v.sy, v.sz}, new double[]{n(a[3]) + M + .5, n(a[4]) + v.g, n(a[5]) + M + .5}, Math.toDegrees(Math.atan2(-x, z)), Math.toDegrees(Math.atan2(y, Math.hypot(x, z))), a.length > 9 ? n(a[9]) : 75, 1100, 760, new File(a[2]));
            }
            case "pie" -> walk(a.length > 2 ? i(a[2]) : 12);
            case "capa" -> { // mar capa y...
                for (int k = 2; k < a.length; k++) { int y = i(a[k]) + v.g; System.out.println("CAPA y" + a[k]);
                    for (int z = 0; z < v.sz; z++) { var b = new StringBuilder("CAPA "); for (int x = 0; x < v.sx; x++) { BlockState q = v.get(x, y, z); b.append(q != null && q.is(Blocks.SPAWNER) ? 'S' : q != null && q.is(Blocks.BARREL) ? 'B' : rail(q) ? '=' : q != null && q.getBlock() instanceof StairBlock ? '/' : ok != null && ok[Access.at(v, x, y, z)] ? '.' : Access.pass(v, x, y, z) ? v.solid(x, y - 1, z) ? 'o' : ' ' : '#'); } System.out.println(b); } }
            }
            default -> System.out.println("DEV mar: suelto, foto, pie, capa");
        }
    }

    private static boolean rail(BlockState s) { return s != null && BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().endsWith("catwalk_railing"); }

    private static boolean step(BlockState s) { return s != null && s.getBlock() instanceof StairBlock && s.getValue(StairBlock.HALF) == net.minecraft.world.level.block.state.properties.Half.BOTTOM; }

    private static String at(int x, int y, int z) { return (x - M) + "," + (y - v.g) + "," + (z - M); }

    private static void say(String what, List<String> l, int max) { System.out.println("DEV pie: " + what + " " + l.size() + (l.isEmpty() ? "" : " " + l.subList(0, Math.min(max, l.size())))); }

    /**
     * ¿Se llega a todo desde el agua o la calle? Puestos de pie por alturas, barriles y zonas a las que no se llega, trozos que no tocan nada,
     * peldaños que no llevan a ningún sitio, barandillas atravesadas y bordes con caída sin barandilla.
     */
    private static void walk(int max) {
        ok = Access.reach(v);
        var by = new TreeMap<Integer, int[]>(); var far = new ArrayList<String>(); var dead = new ArrayList<String>(); var cross = new ArrayList<String>(); var open = new ArrayList<String>();
        int sp = 0, all = 0;
        for (int y = 1; y < v.sy - 2; y++) for (int z = 1; z < v.sz - 1; z++) for (int x = 1; x < v.sx - 1; x++) {
            BlockState q = v.get(x, y, z);
            if (q != null && q.is(Blocks.SPAWNER)) sp++;
            if (q != null && q.is(Blocks.BARREL)) {
                all++; boolean near = false;
                for (int dy = -2; dy <= 1; dy++) for (int e = -2; e <= 2; e++) for (int f = -2; f <= 2; f++) near |= v.in(x + e, y + dy, z + f) && ok[Access.at(v, x + e, y + dy, z + f)];
                if (!near) far.add(at(x, y, z));
            }
            boolean air = Access.pass(v, x, y + 1, z) && Access.pass(v, x, y + 2, z);
            if (step(q) && air && ok[Access.at(v, x, y + 1, z)]) { // un peldaño pisable sube a otro o a un suelo, y viene de otro o de un suelo
                Direction d = q.getValue(StairBlock.FACING); int a = d.getStepX(), c = d.getStepZ();
                boolean up = !Access.pass(v, x + a, y, z + c) || step(v.get(x + a, y + 1, z + c)), low = !Access.pass(v, x - a, y - 1, z - c);
                if (!up || !low) dead.add(at(x, y, z));
            }
            if (rail(q)) for (Direction d : Direction.Plane.HORIZONTAL) if (B.set(q, d.getName(), "true") == q && Access.pass(v, x + d.getStepX(), y, z + d.getStepZ()) && v.solid(x + d.getStepX(), y - 1, z + d.getStepZ())) { cross.add(at(x, y, z)); break; }
            boolean st = v.solid(x, y - 1, z) && Access.pass(v, x, y, z) && Access.pass(v, x, y + 1, z);
            if (!st) continue;
            boolean on = ok[Access.at(v, x, y, z)];
            int[] n = by.computeIfAbsent(y - v.g, k -> new int[2]); n[0]++; if (on) n[1]++;
            if (on) for (Direction d : Direction.Plane.HORIZONTAL) { int h = 0; while (h < 9 && y - h > 0 && Access.pass(v, x + d.getStepX(), y - h, z + d.getStepZ())) h++; if (h > 6 && Access.pass(v, x + d.getStepX(), y + 1, z + d.getStepZ())) { open.add(at(x, y, z)); break; } }
        }
        var b = new StringBuilder("DEV pie por alturas (se llega/hay):");
        for (var e : by.entrySet()) if (e.getValue()[0] >= 12) b.append(' ').append(e.getKey()).append(':').append(e.getValue()[1]).append('/').append(e.getValue()[0]);
        System.out.println(b);
        System.out.println("DEV pie: barriles " + all + ", generadores " + sp);
        say("barriles sin llegar", far, max); say("peldanos sin salida", dead, max); say("barandillas atravesadas", cross, max); say("bordes con caida sin barandilla", open, max);
        // zonas aisladas
        boolean[] seen = ok.clone(); var lost = new ArrayList<String>();
        for (int y = 1; y < v.sy - 2; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
            if (seen[Access.at(v, x, y, z)] || !v.solid(x, y - 1, z) || !Access.pass(v, x, y, z) || !Access.pass(v, x, y + 1, z)) continue;
            var q = new ArrayDeque<int[]>(); var g = new ArrayList<int[]>(); seen[Access.at(v, x, y, z)] = true; q.add(new int[]{x, y, z}); Access.spread(v, q, seen, g);
            if (g.size() > 12) lost.add(g.size() + " en " + at(x, y, z));
        }
        say("zonas aisladas", lost, max);
        // trozos sueltos: lo que no toca por una cara nada que llegue abajo
        boolean[] on = new boolean[v.sx * v.sy * v.sz]; var q = new ArrayDeque<int[]>(); var loose = new ArrayList<String>();
        for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) if (solid(x, 0, z)) { on[z * v.sx + x] = true; q.add(new int[]{x, 0, z}); }
        flood(q, on);
        for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) if (solid(x, y, z) && !on[(y * v.sz + z) * v.sx + x]) { on[(y * v.sz + z) * v.sx + x] = true; q.add(new int[]{x, y, z}); loose.add(flood(q, on) + " " + BuiltInRegistries.BLOCK.getKey(v.get(x, y, z).getBlock()).getPath() + " en " + at(x, y, z)); }
        say("trozos sueltos", loose, max);
    }

    private static boolean solid(int x, int y, int z) { BlockState s = v.get(x, y, z); return s != null && !s.isAir() && !(s.getBlock() instanceof LiquidBlock); }

    private static int flood(ArrayDeque<int[]> q, boolean[] on) {
        int n = 0;
        while (!q.isEmpty()) { int[] c = q.poll(); n++; for (Direction d : Direction.values()) { int x = c[0] + d.getStepX(), y = c[1] + d.getStepY(), z = c[2] + d.getStepZ(); if (!v.in(x, y, z) || on[(y * v.sz + z) * v.sx + x] || !solid(x, y, z)) continue; on[(y * v.sz + z) * v.sx + x] = true; q.add(new int[]{x, y, z}); } }
        return n;
    }

    private static int i(String s) { return Integer.parseInt(s); }

    private static double n(String s) { return Double.parseDouble(s); }

    private Mar() {}
}
