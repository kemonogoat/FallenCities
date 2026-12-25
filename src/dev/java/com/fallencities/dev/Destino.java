package com.fallencities.dev;

import com.fallencities.plan.*;
import java.util.Locale;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** Pruebas de lo que le pasó a cada ciudad (plan/Fate) y del clima. Las posiciones son bloques desde su centro (este, sur) y las alturas, sobre la calle de allí. */
final class Destino {
    static City c;

    static void run(MinecraftServer m, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        switch (a[1]) {
            case "ir" -> { // destino ir RIFT_VOID|RIFT_LAVA|UNKNOWN|…|DRY|COLD [x z]: la metrópolis más cercana a la que le tocó, o la ciudad más cercana de ese clima
                long t = System.nanoTime();
                int x = a.length > 4 ? Integer.parseInt(a[3]) : 0, z = a.length > 4 ? Integer.parseInt(a[4]) : 0;
                c = null;
                if (java.util.Arrays.stream(com.fallencities.build.Theme.values()).anyMatch(k -> k.name().equals(a[2]))) {
                    int gx = Math.floorDiv(x, p.spacing), gz = Math.floorDiv(z, p.spacing);
                    for (int q = 0; q < 16 && c == null; q++) for (int j = -q; j <= q && c == null; j++) for (int i = -q; i <= q && c == null; i++) {
                        Site s = Math.max(Math.abs(i), Math.abs(j)) == q ? p.siteAt(gx + i, gz + j) : null;
                        if (s != null && Terrain.theme(p.t.biome(s.cx(), p.t.near(s.cx(), s.cz()), s.cz())).name().equals(a[2])) c = p.cityAt(s);
                    }
                } else c = Fate.nearest(p, k -> k.name().equals(a[2]), x, z, 16);
                World.city = c;
                System.out.println("DEV destino " + a[2] + (c == null ? " ninguna" : " " + c.name + " en " + c.cx + " " + (int) c.surf(c.cx, c.cz) + " " + c.cz + " R" + c.R + " " + c.theme + " " + Fate.of(p, c)) + " en " + (System.nanoTime() - t) / 1000000 + " ms");
            }
            case "gen" -> { if (c != null) World.run(m, new String[]{"gen", "" + (c.cx + Integer.parseInt(a[2])), "" + (c.cz + Integer.parseInt(a[3])), a[4]}); } // destino gen dx dz radio en chunks
            case "ver" -> { // destino ver salida dx alto dz  dx alto dz [fov]: desde el primer punto hacia el segundo
                if (c == null) return;
                double[] f = at(a, 3), d = at(a, 6);
                double x = d[0] - f[0], y = f[1] - d[1], z = d[2] - f[2];
                World.shotAt(l, a[2], f[0], f[1], f[2], Math.toDegrees(Math.atan2(-x, z)), Math.toDegrees(Math.atan2(y, Math.hypot(x, z))), a.length > 9 ? Double.parseDouble(a[9]) : 75, p);
            }
            case "cuenta" -> { // destino cuenta n: qué les tocó a las metrópolis de n celdas a la redonda
                int n = Integer.parseInt(a[2]); var k = new java.util.EnumMap<Fate, Integer>(Fate.class); var s = new StringBuilder();
                for (int i = -n; i <= n; i++) for (int j = -n; j <= n; j++) { Site q = p.siteAt(i, j); if (q == null || !q.mega()) continue; Fate f = Fate.at(p, i, j); k.merge(f, 1, Integer::sum); if (f != Fate.NONE) s.append(String.format(Locale.ROOT, "%nDEV   %s %d %d R%d", f, q.cx(), q.cz(), q.R())); }
                System.out.println("DEV destino " + k + s);
            }
            default -> System.out.println("DEV destino: ir, gen, ver, cuenta");
        }
    }

    private static double[] at(String[] a, int k) { int x = c.cx + Integer.parseInt(a[k]), z = c.cz + Integer.parseInt(a[k + 2]); return new double[]{x + .5, c.surf(x, z) + Double.parseDouble(a[k + 1]), z + .5}; }
}
