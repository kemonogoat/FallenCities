package com.fallencities.dev;

import com.fallencities.build.*;
import com.fallencities.plan.*;
import java.io.File;
import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Pruebas de las centrales nucleares. */
class Nuke {
    static Plants.Plant q;

    static void run(net.minecraft.server.MinecraftServer s, String[] a) throws Exception {
        ServerLevel l = s.overworld();
        WorldPlan p = WorldPlan.of(l);
        switch (a[0]) {
            // pieza salida TIPO estado semilla yaw pitch [corteY] [corteZ] : un edificio suelto, cortado por arriba o por delante
            case "pieza" -> {
                Nuclear.Part o = null; int st = Integer.parseInt(a[3]);
                for (int k = 0; k < 60 && o == null; k++) for (Nuclear.Part x : Nuclear.parts(new com.fallencities.util.Rand(k))) if (x.kind().name().equals(a[2]) && (x.state() == st || st < 0)) o = x;
                long t = System.nanoTime();
                Vox v = Nuclear.make(o, Long.parseLong(a[4]), Theme.TEMPERATE);
                System.out.println("DEV pieza " + o + " en " + (System.nanoTime() - t) / 1000000 + " ms, barriles y spawners " + v.tags.size());
                int cy = a.length > 7 ? v.g + Integer.parseInt(a[7]) : 9999, cz = a.length > 8 ? Integer.parseInt(a[8]) : -1, top = Math.min(cy, v.sy);
                BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
                Shot.Grid g = (x, y, z) -> { if (y >= cy || z < cz) return null; BlockState b = v.get(x, y, z); return b != null ? b : y == v.g ? grass : null; };
                double yaw = Double.parseDouble(a[5]), pitch = Double.parseDouble(a[6]), R = Math.max(Math.hypot(v.sx, v.sz) * .8, (top - v.g) * .95) * 1.5 + 4;
                double c = Math.cos(Math.toRadians(yaw)), n = Math.sin(Math.toRadians(yaw)), cp = Math.cos(Math.toRadians(pitch)), sp = Math.sin(Math.toRadians(pitch));
                Shot.render(g, new int[]{-4, 0, -4}, new int[]{v.sx + 4, v.sy, v.sz + 4}, new double[]{v.sx / 2. + n * cp * R, v.g + (top - v.g) * .45 + sp * R, v.sz / 2. - c * cp * R}, yaw, pitch, 50, 760, 640, new File(a[1]));
            }
            // centrales [n] : reparto y tiempos en n celdas a la redonda
            case "centrales" -> {
                int n = Integer.parseInt(a[1]), mega = 0, spot = 0, ok = 0; long t = System.nanoTime(), worst = 0; StringBuilder b = new StringBuilder();
                for (int i = -n; i <= n; i++) for (int j = -n; j <= n; j++) { Site o = p.siteAt(i, j); if (o != null && o.mega()) mega++; }
                long t1 = System.nanoTime();
                for (int i = -n; i <= n; i++) for (int j = -n; j <= n; j++) {
                    long u = System.nanoTime(); Plants.Plant o = p.plants.spotAt(i, j); worst = Math.max(worst, System.nanoTime() - u);
                    if (o == null) continue;
                    spot++; b.append(" [").append(o.x()).append(' ').append(o.g).append(' ').append(o.z()).append(' ').append(o.theme).append(" a ").append((int) (Math.hypot(o.x() - o.site.cx(), o.z() - o.site.cz()) - o.site.R())).append(" del borde");
                    if (a.length > 2) { boolean c = p.plants.at(i, j) != null; if (c) ok++; b.append(c ? "" : " DESCARTADA"); }
                    b.append(']');
                }
                System.out.println("DEV centrales: " + mega + " metropolis, " + spot + " sitios, " + ok + " sin carretera encima; ciudades " + (t1 - t) / 1000000 + " ms, sitios " + (System.nanoTime() - t1) / 1000000 + " ms, peor " + worst / 1000000 + " ms" + b);
            }
            // central [x z] [radio] : elige la más cercana y la genera entera
            case "central" -> {
                q = p.plants.nearest(a.length > 1 ? Integer.parseInt(a[1]) : 0, a.length > 2 ? Integer.parseInt(a[2]) : 0, 5);
                if (q == null) { System.out.println("DEV sin central"); return; }
                System.out.println("DEV central " + q.x() + " " + q.g + " " + q.z() + " frente " + q.front + " " + q.theme + " salida " + q.outlet + " llegada " + q.arrival());
                World.C.clear();
                World.run(s, new String[]{"gen", "" + q.x(), "" + q.z(), a.length > 3 ? a[3] : "8"});
                System.out.println("DEV central propio: " + com.fallencities.gen.PlantGenProbe.report());
            }
            // cjugador x alto z : jugador de mentira en ese punto; cefectos : qué le pasa y cuántos monstruos tiene cerca
            case "cjugador" -> { int[] o = q.world(Integer.parseInt(a[1]), Integer.parseInt(a[3])); com.fallencities.DevHook.player(l, o[0] + .5, q.g + Integer.parseInt(a[2]), o[1] + .5); }
            case "cefectos" -> { for (var e : l.players()) System.out.println("DEV efectos " + e.blockPosition() + " vida " + e.getHealth() + " " + e.gameMode.getGameModeForPlayer() + " casco " + e.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD) + " " + e.getActiveEffects() + " monstruos " + l.getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, e.getBoundingBox().inflate(48)).size()); }
            // cshot salida x alto z giro cabeceo [fov] : en el plano de la central, con el frente al norte
            case "cshot" -> {
                int[] o = q.world(Integer.parseInt(a[2]), Integer.parseInt(a[4]));
                double turn = switch (q.front) { case EAST -> 90; case SOUTH -> 180; case WEST -> -90; default -> 0; };
                World.shotAt(l, a[1], o[0] + .5, q.g + Double.parseDouble(a[3]), o[1] + .5, Double.parseDouble(a[5]) + turn, Double.parseDouble(a[6]), a.length > 7 ? Double.parseDouble(a[7]) : 70, p);
            }
        }
    }
}
