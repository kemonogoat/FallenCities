package com.fallencities.dev;

import com.fallencities.build.*;
import com.fallencities.plan.*;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** pripiat ... : la ciudad de Prípiat. «suelto» funciona sin servidor y deja el volumen listo para «mar foto» y «mar pie». */
final class Pripiat {
    static void run(MinecraftServer m, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        switch (a[1]) {
            case "suelto" -> loose(a);
            default -> System.out.println("DEV pripiat: suelto");
        }
    }

    /** pripiat suelto plaza|parque [semilla]  ·  pripiat suelto TIPO ancho fondo plantas [semilla] */
    private static void loose(String[] a) {
        long t0 = System.nanoTime();
        boolean big = a[2].equals("plaza") || a[2].equals("parque");
        int M = Mar.M, n = big ? 3 : 6;
        long seed = a.length > n ? Long.parseLong(a[n]) : 1;
        Vox v;
        if (big) {
            Big b = Big.pripyat(a[2].equals("parque"), seed, .4, Theme.TEMPERATE);
            v = ground(b.x1 - b.x0 + 1 - 2 * M, 60, b.z1 - b.z0 + 1 - 2 * M, 12);
            for (Big.Part o : b.parts) { Vox q = o.vox(); v.paste(q, o.x0 - b.x0, o.y - b.level + v.g - q.g, o.z0 - b.z0); }
        } else {
            Vox q = Buildings.make(a[2], Integer.parseInt(a[3]), Integer.parseInt(a[4]), Integer.parseInt(a[5]), seed, .4, Theme.TEMPERATE);
            v = ground(q.sx, q.sy - q.g + 2, q.sz, Math.max(4, q.g + 1));
            v.paste(q, M, v.g - q.g, M);
        }
        Mar.v = v; Mar.ok = null;
        System.out.println("DEV pripiat " + a[2] + ": " + v.sx + "x" + v.sy + "x" + v.sz + ", " + (System.nanoTime() - t0) / 1000000 + " ms");
    }

    private static Vox ground(int w, int h, int d, int g) {
        Vox v = new Vox(w + 2 * Mar.M, g + h, d + 2 * Mar.M, g);
        for (int y = 0; y <= g; y++) v.fill(0, y, 0, v.sx - 1, y, v.sz - 1, y == g ? "grass_block" : "stone");
        return v;
    }

    private Pripiat() {}
}
