package com.fallencities.dev;

import com.fallencities.build.*;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** Pruebas de la central de Prípiat. */
final class Cherno {
    private static final int M = 6;

    static void run(MinecraftServer m, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        switch (a[1]) {
            // cherno pieza TIPO [estado] [semilla] [clima] ; cherno todo [x0 z0 x1 z1] [semilla] : prepara el volumen para «mar pie», «mar foto» y «mar capa»
            case "pieza" -> {
                int st = a.length > 3 ? Integer.parseInt(a[3]) : 0; long seed = a.length > 4 ? Long.parseLong(a[4]) : 1;
                for (Nuclear.Part q : Chernobyl.parts()) if (q.kind().name().equals(a[2]) && q.state() == st) { join(q.x(), q.z(), q.x() + q.w() - 1, q.z() + q.d() - 1, seed, a.length > 5 ? Theme.valueOf(a[5]) : Theme.TEMPERATE, q); return; }
                System.out.println("DEV cherno: no hay " + a[2]);
            }
            case "todo" -> { boolean cut = a.length > 5; join(cut ? i(a[2]) : 0, cut ? i(a[3]) : 0, cut ? i(a[4]) : Chernobyl.S - 1, cut ? i(a[5]) : Chernobyl.S - 1, a.length > 6 ? i(a[6]) : 1, Theme.TEMPERATE, null); }
            default -> System.out.println("DEV cherno: pieza, todo");
        }
    }

    private static int i(String s) { return Integer.parseInt(s); }

    /** Monta un trozo del plano con sus piezas en orden; las coordenadas de Mar quedan contadas desde su esquina. */
    private static void join(int x0, int z0, int x1, int z1, long seed, Theme th, Nuclear.Part only) {
        int g = 13; long t = System.nanoTime(), worst = 0; int n = 0; String slow = "";
        Vox v = new Vox(x1 - x0 + 1 + 2 * M, g + 104, z1 - z0 + 1 + 2 * M, g);
        for (int y = 0; y <= g; y++) v.fill(0, y, 0, v.sx - 1, y, v.sz - 1, y == g ? "grass_block" : "stone");
        for (Nuclear.Part q : Chernobyl.parts()) {
            if (only != null ? !q.equals(only) : q.x() > x1 || q.z() > z1 || q.x() + q.w() <= x0 || q.z() + q.d() <= z0) continue;
            long u = System.nanoTime(); Vox o = Chernobyl.make(q, Rand.hash(seed, q.x(), q.z()), seed, th); u = System.nanoTime() - u; n++;
            if (u > worst) { worst = u; slow = q.kind() + " " + (long) o.sx * o.sy * o.sz * 2 / 1048576 + " MB"; }
            v.paste(o, q.x() - x0 + M, g - o.g, q.z() - z0 + M);
        }
        Mar.set(v);
        System.out.println("DEV cherno " + n + " piezas en " + (System.nanoTime() - t) / 1000000 + " ms, la peor " + slow + " " + worst / 1000000 + " ms, barriles y generadores " + v.tags.size());
    }

    private Cherno() {}
}
