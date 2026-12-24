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
            case "ir" -> { // pripiat ir [x z]: planea la más cercana y dice dónde está cada cosa
                long t = System.nanoTime();
                City c = Pripyat.nearest(p, a.length > 3 ? Integer.parseInt(a[2]) : 0, a.length > 3 ? Integer.parseInt(a[3]) : 0, 14);
                World.city = c; done.clear();
                if (c == null) { System.out.println("DEV pripiat: ninguna"); return; }
                System.out.println("DEV pripiat en " + c.cx + " " + c.cz + ", llegada " + c.arrival().toShortString() + ", " + c.lots.size() + " parcelas y " + c.props.size() + " objetos en " + (System.nanoTime() - t) / 1000000 + " ms");
                for (Big b : c.bigs) System.out.println("DEV   " + (b.park ? "parque" : "plaza") + " " + b.bx0 + " " + b.level + " " + b.bz0 + " frente " + b.front);
                for (Lot q : c.lots) if (once(q.type)) System.out.println("DEV   " + q.type + " " + q.x0 + " " + q.level + " " + q.z0 + " frente " + q.front);
            }
            case "gen" -> { for (int k = 2; k < a.length; k++) gen(m, at(a[k])); } // pripiat gen QUÉ...: plaza, parque o un tipo de edificio
            case "ver" -> { // pripiat ver QUÉ salida u alto v  u alto v [fov]: medidas con el frente al norte y desde la esquina de la pieza
                At o = at(a[2]);
                if (o == null) return;
                gen(m, o);
                double[] c = o.world(d(a[4]), d(a[6])), e = o.world(d(a[7]), d(a[9]));
                double x = e[0] - c[0], y = d(a[5]) - d(a[8]), z = e[1] - c[1];
                World.shotAt(l, a[3], c[0], o.y + d(a[5]), c[1], Math.toDegrees(Math.atan2(-x, z)), Math.toDegrees(Math.atan2(y, Math.hypot(x, z))), a.length > 10 ? d(a[10]) : 75, p);
            }
            default -> System.out.println("DEV pripiat: ir, gen, ver, suelto");
        }
    }

    /** Un recinto o una parcela de la ciudad, con su cota de suelo. */
    private record At(String what, int x0, int z0, int x1, int z1, int y, Direction front) {
        double[] world(double u, double v) {
            return switch (front) { case EAST -> new double[]{x1 - v + .5, z0 + u + .5}; case SOUTH -> new double[]{x1 - u + .5, z1 - v + .5}; case WEST -> new double[]{x0 + v + .5, z1 - u + .5}; default -> new double[]{x0 + u + .5, z0 + v + .5}; };
        }
    }

    private static final java.util.Set<String> done = new java.util.HashSet<>();

    private static double d(String s) { return Double.parseDouble(s); }

    private static boolean once(String t) { return t.startsWith("pri_") && !t.matches("pri_(5|9|16|garden)"); }

    /** De los edificios que se repiten, el más cercano al centro. */
    private static At at(String what) {
        City c = World.city;
        if (c == null) return null;
        for (Big b : c.bigs) if (what.equals(b.park ? "parque" : "plaza")) return new At(what, b.bx0, b.bz0, b.bx1, b.bz1, b.level, b.front);
        Lot q = c.lots.stream().filter(o -> o.type.equals(what)).min(java.util.Comparator.comparingDouble(o -> Math.hypot(o.x0 - c.cx, o.z0 - c.cz))).orElse(null);
        if (q == null) { System.out.println("DEV pripiat: no hay " + what); return null; }
        return new At(what, q.x0, q.z0, q.x1, q.z1, q.level, q.front);
    }

    private static void gen(MinecraftServer m, At o) throws Exception {
        if (o == null || !done.add(o.what)) return;
        World.run(m, new String[]{"gen", "" + (o.x0 + o.x1) / 2, "" + (o.z0 + o.z1) / 2, "" + (Math.max(o.x1 - o.x0, o.z1 - o.z0) / 32 + 3)});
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
