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
                } else if (a[2].equals("RAICES")) c = Overgrowth.nearest(p, x, z, 16);
                else c = Fate.nearest(p, k -> k.name().equals(a[2]), x, z, 16);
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
            case "raices" -> { com.fallencities.gen.OvergrowthGen.on = a[2].equals("si"); System.out.println("DEV raíces " + a[2]); } // destino raices si|no
            case "arbol", "raiz" -> { // destino arbol|raiz k prefijo: el árbol gigante (o el edificio con raíces) n.º k de una ciudad invadida, generado, visto desde arriba, desde fuera y desde su calle
                Overgrowth o = c == null ? null : Overgrowth.of(p, c);
                if (o == null) { System.out.println("DEV arbol: la ciudad no está invadida"); return; }
                boolean tree = a[1].equals("arbol");
                var t = o.sites.stream().filter(q -> q.tree == tree).toList();
                System.out.println("DEV arbol: " + t.size() + (tree ? " árboles y " : " edificios con raíces y ") + (o.sites.size() - t.size()) + " de lo otro, de " + c.lots.size() + " parcelas");
                if (tree) for (var q : t) System.out.println("DEV   árbol en " + ((q.lot.x0 + q.lot.x1) / 2 - c.cx) + " " + ((q.lot.z0 + q.lot.z1) / 2 - c.cz) + " " + q.lot.type + " de " + q.lot.height + " plantas, " + (q.lot.x1 - q.lot.x0 + 1) + "x" + (q.lot.z1 - q.lot.z0 + 1));
                Lot b = t.get(Math.min(Integer.parseInt(a[2]), t.size() - 1)).lot;
                int x = (b.x0 + b.x1) / 2, z = (b.z0 + b.z1) / 2, fx = b.front.getStepX(), fz = b.front.getStepZ(), half = Math.max(b.x1 - b.x0, b.z1 - b.z0) / 2, high = tree ? Math.max(30, b.height * 4 + 12) : b.height * 4 + 4;
                System.out.println("DEV   elegido " + b.type + " de " + b.height + " plantas en " + (x - c.cx) + " " + (z - c.cz) + ", frente " + b.front);
                com.fallencities.gen.OvergrowthGen.NANOS.reset(); com.fallencities.gen.OvergrowthGen.CHUNKS.reset();
                World.run(m, new String[]{"gen", "" + x, "" + z, "6"});
                System.out.printf(Locale.ROOT, "DEV arbol: %d chunks con raíces, %.2f ms cada uno%n", com.fallencities.gen.OvergrowthGen.CHUNKS.sum(), com.fallencities.gen.OvergrowthGen.NANOS.sum() / 1e6 / Math.max(1, com.fallencities.gen.OvergrowthGen.CHUNKS.sum()));
                shoot(l, p, a[3] + "_arriba.png", x - 25, b.level + high + 90, z + 55, x, b.level + 8, z, 75);
                shoot(l, p, a[3] + "_lado.png", x + fx * (half + 42) - fz * 30, b.level + high * .65, z + fz * (half + 42) + fx * 30, x, b.level + high * .55, z, 80);
                shoot(l, p, a[3] + "_calle.png", x + fx * (half + 7) - fz * 16, b.level + 3, z + fz * (half + 7) + fx * 16, x - fx * 2, b.level + 10, z - fz * 2, 90);
                shoot(l, p, a[3] + "_dentro.png", b.x0 + 2.5, b.level + 6, b.z0 + 2.5, x, b.level + 7, z, 90);
            }
            case "flota" -> { // destino flota: lista lo que flota; destino flota tipo salida: el primero de ese tipo (o postura), generado y visto desde la calle, de lado y desde su propio suelo
                Floating f = c == null ? null : Floating.of(p, c);
                if (f == null) return;
                if (a.length < 4) { for (Floating.Isle i : f.isles) System.out.println("DEV flota " + i.type + " " + i.pose + " en " + (i.x0 + i.x1 - 2 * c.cx) / 2 + " " + (i.z0 + i.z1 - 2 * c.cz) / 2 + ", " + (i.y - i.street) + " sobre la calle; de " + i.y0 + " a " + i.y1 + "; " + (i.x1 - i.x0 + 1) + "x" + (i.z1 - i.z0 + 1)); for (Floating.Climb k : f.climbs) System.out.println("DEV subida " + k + " a " + (k.x() - c.cx) + " " + (k.z() - c.cz)); for (Floating.Walk k : f.walks) System.out.println("DEV pasarela " + k); return; }
                if (a[2].equals("sube")) { // una subida de cada clase, vista desde la calle, y la primera pasarela
                    var seen = new java.util.HashSet<Object>();
                    for (Floating.Climb k : f.climbs) if (seen.add(k.kind())) {
                        World.run(m, new String[]{"gen", "" + k.x(), "" + k.z(), "3"});
                        int ox = -k.in().getStepX(), oz = -k.in().getStepZ();
                        shoot(l, p, a[3] + "_" + k.kind() + ".png", k.x() + ox * 9 + oz * 7 + .5, k.y0() + 4, k.z() + oz * 9 + ox * 7 + .5, k.x(), k.y0() + 9, k.z(), 95);
                        shoot(l, p, a[3] + "_" + k.kind() + "_arriba.png", k.x() + ox * 9 + oz * 7 + .5, k.y1() + 8, k.z() + oz * 9 + ox * 7 + .5, k.x() - ox * 4, k.y1(), k.z() - oz * 4, 80);
                    }
                    for (Floating.Walk k : f.walks) { World.run(m, new String[]{"gen", "" + (k.x0() + k.x1()) / 2, "" + (k.z0() + k.z1()) / 2, "4"}); shoot(l, p, a[3] + "_pasarela.png", (k.x0() + k.x1()) / 2. + (k.z1() - k.z0()) * .7, Math.max(k.y0(), k.y1()) + 14, (k.z0() + k.z1()) / 2. - (k.x1() - k.x0()) * .7, (k.x0() + k.x1()) / 2., (k.y0() + k.y1()) / 2., (k.z0() + k.z1()) / 2., 90); break; }
                    return;
                }
                for (Floating.Isle i : f.isles) if (i.type.contains(a[2]) || i.pose.name().equals(a[2])) {
                    int x = (i.x0 + i.x1) / 2, z = (i.z0 + i.z1) / 2; double d = Math.max(i.x1 - i.x0, i.z1 - i.z0) / 2. + 12, h = (i.y0 + i.y1) / 2.;
                    World.run(m, new String[]{"gen", "" + x, "" + z, "5"});
                    shoot(l, p, a[3] + "_lado.png", x - d - 35, h + 8, z - d - 25, x, h - 10, z, 80);
                    shoot(l, p, a[3] + "_calle.png", x + d, i.street + 4, z + d * .6, x, i.y0 + 6, z, 95);
                    shoot(l, p, a[3] + "_encima.png", x - d, i.y1 + 14, z + d, x + 20, i.y - 12, z - 20, 90);
                    return;
                }
                System.out.println("DEV flota: ninguno es " + a[2]);
            }
            default -> System.out.println("DEV destino: ir, gen, ver, cuenta, arbol, flota");
        }
    }

    private static void shoot(ServerLevel l, WorldPlan p, String out, double x, double y, double z, double tx, double ty, double tz, double fov) throws Exception {
        World.shotAt(l, out, x, y, z, Math.toDegrees(Math.atan2(x - tx, tz - z)), Math.toDegrees(Math.atan2(y - ty, Math.hypot(tx - x, tz - z))), fov, p);
    }

    private static double[] at(String[] a, int k) { int x = c.cx + Integer.parseInt(a[k]), z = c.cz + Integer.parseInt(a[k + 2]); return new double[]{x + .5, c.surf(x, z) + Double.parseDouble(a[k + 1]), z + .5}; }
}
