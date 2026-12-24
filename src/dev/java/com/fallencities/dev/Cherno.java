package com.fallencities.dev;

import com.fallencities.build.*;
import com.fallencities.plan.*;
import com.fallencities.util.Rand;
import java.util.*;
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
            // cherno mundos n [radio] : en n semillas, ¿tiene cada Prípiat su central? Sin servidor
            case "mundos" -> {
                int n = i(a[2]), q = a.length > 3 ? i(a[3]) : 8, cities = 0, none = 0; long worst = 0, sum = 0; var far = new StringBuilder();
                for (int k = 1; k <= n; k++) {
                    WorldPlan w = Offline.plan(k * 7919L + 20261222L);
                    for (int x = -q; x <= q; x++) for (int z = -q; z <= q; z++) {
                        if (!Pripyat.lucky(w.seed, x, z)) continue;
                        Site o = w.siteAt(x, z);
                        if (o == null || !o.pripyat()) continue;
                        w.cityAt(o); try { w.roadsNear(o.cx(), o.cz(), 1400); } catch (LinkageError e) {} // sin servidor falta Create para las estaciones; lo que ya cuesta la ciudad se cuenta aparte
                        long t = System.nanoTime(); Plants.Plant c = w.plants.at(x, z); t = System.nanoTime() - t; cities++; sum += t; worst = Math.max(worst, t);
                        if (c == null) { none++; far.append(" FALTA en semilla ").append(k).append(" ciudad ").append(o.cx()).append(' ').append(o.cz()).append(';'); continue; }
                        int lo = 999, hi = -999; for (int e = 0; e <= 352; e += 32) for (int f = 0; f <= 352; f += 32) { int h = w.t.near(c.x0 + e, c.z0 + f); lo = Math.min(lo, h); hi = Math.max(hi, h); }
                        far.append(" [").append((int) (Math.hypot(c.x() - o.cx(), c.z() - o.cz()) - o.R())).append(" del borde, relieve ").append(hi - lo).append(", cota ").append(c.g - w.t.sea).append(c.giant ? "]" : " NORMAL]");
                    }
                }
                System.out.println("DEV cherno mundos: " + cities + " Prípiat, " + none + " sin central; " + sum / 1000000 / Math.max(1, cities) + " ms de media, " + worst / 1000000 + " la peor" + far);
            }
            // cherno busca [x z] : elige la Prípiat más cercana y su central; sin mundo, en uno imitado con la semilla de las pruebas
            case "busca" -> {
                w = p != null ? p : Offline.plan(20261222L);
                city = Pripyat.nearest(w, a.length > 3 ? i(a[2]) : 0, a.length > 3 ? i(a[3]) : 0, 30);
                if (city == null) { System.out.println("DEV cherno: sin Prípiat cerca"); return; }
                int gx = Math.floorDiv(city.cx, w.spacing), gz = Math.floorDiv(city.cz, w.spacing);
                for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) w.siteAt(gx + x, gz + z);
                plant = w.plants.at(gx, gz); Nuke.q = plant;
                System.out.println("DEV cherno Prípiat " + city.cx + " " + city.cz + " radio " + city.R + "; central " + (plant == null ? "NO HAY" : plant.x() + " " + plant.g + " " + plant.z() + " frente " + plant.front + " llegada " + plant.arrival()) + "; puntos calientes " + com.fallencities.Fallout.spots(city));
            }
            // cherno dosis : lo que se recibe en la calle, los puntos calientes, el camino, la central y fuera de todo
            case "dosis" -> {
                for (var e : places().entrySet()) { double[] o = e.getValue(); var d = com.fallencities.Fallout.measure(w, o[0], o[1], o[2]); System.out.println("DEV dosis " + e.getKey() + " (" + (int) o[0] + " " + (int) o[1] + " " + (int) o[2] + "): " + (d == null ? "nada" : say(d))); }
                long t = System.nanoTime(); int n = 0; for (int k = 0; k < 20000; k++) if (com.fallencities.Fallout.measure(w, city.cx + k % 700 - 350, 70, city.cz + k / 60) != null) n++;
                System.out.println("DEV dosis: " + (System.nanoTime() - t) / 20000 + " ns por consulta (" + n + ")");
            }
            // cherno genera [radio] : la central entera, en chunks alrededor de su centro (13 la cubre)
            case "genera" -> World.run(m, new String[]{"gen", "" + plant.x(), "" + plant.z(), a.length > 2 ? a[2] : "13"});
            // cherno foto salida x alto z hacia_x hacia_alto hacia_z [fov] : en el plano de la central, como «mar foto»
            case "foto" -> {
                int[] c = plant.world(i(a[3]), i(a[5])), o = plant.world(i(a[6]), i(a[8]));
                double dx = o[0] - c[0], dy = Double.parseDouble(a[7]) - Double.parseDouble(a[4]), dz = o[1] - c[1];
                World.shotAt(l, a[2], c[0] + .5, plant.g + Double.parseDouble(a[4]), c[1] + .5, Math.toDegrees(Math.atan2(-dx, dz)), Math.toDegrees(Math.atan2(-dy, Math.hypot(dx, dz))), a.length > 9 ? Double.parseDouble(a[9]) : 70, p);
            }
            // cherno ve sitio : lleva al jugador de mentira a uno de los sitios de «cherno dosis»; después, cefectos
            case "ve" -> { double[] o = places().get(a[2]); com.fallencities.DevHook.player(l, o[0], o[1], o[2]); System.out.println("DEV cherno jugador en " + a[2]); }
            default -> System.out.println("DEV cherno: pieza, todo, mundos, busca, dosis, genera, foto, ve");
        }
    }

    private static WorldPlan w;
    private static City city;
    private static Plants.Plant plant;

    private static String say(com.fallencities.Fallout.Dose d) {
        return (d.core() > 0 ? "MORTAL" : d.hot() > 0 ? "veneno" : d.in() > 0 ? d.soft() ? "floja (fondo)" : "debilita" : "aviso") + String.format(Locale.ROOT, " dentro %.0f, caliente %.0f, núcleo %.0f", d.in(), Math.max(-999, d.hot()), Math.max(-999, d.core()));
    }

    private static Map<String, double[]> places() {
        var m = new LinkedHashMap<String, double[]>();
        double y = city.surf(city.cx, city.cz) + 1.6;
        m.put("plaza", new double[]{city.cx, y, city.cz});
        double e = 0; while (city.dist(city.cx + e, city.cz) < 1) e++;
        for (int k : new int[]{-150, -20, 30, 59, 62, 300}) m.put(k < 0 ? "calle_a_" + -k + "_del_borde" : "fuera_a_" + k, new double[]{city.cx + e + k, city.surf(city.cx + e + k, city.cz) + 1.6, city.cz});
        m.put("azotea_50", new double[]{city.cx, y + 50, city.cz}); m.put("volando_90", new double[]{city.cx, y + 90, city.cz});
        m.put("metro_30", new double[]{city.cx, y - 30, city.cz}); m.put("hondo_45", new double[]{city.cx, y - 45, city.cz});
        for (var s : com.fallencities.Fallout.spots(city)) { m.putIfAbsent(s.what(), new double[]{s.x(), s.y() + 1, s.z()}); m.putIfAbsent(s.what() + "_a_20", new double[]{s.x() + 20, city.surf(s.x() + 20, s.z()) + 1.6, s.z()}); }
        if (plant == null) return m;
        var o = plant.arrival(); m.put("puerta_central", new double[]{o.getX(), o.getY() + .6, o.getZ()});
        var z = plant.zones.get(plant.zones.size() - 1); m.put("bosque_rojo", new double[]{z.x(), z.y() + .6, z.z()});
        Object[][] in = {{"aparcamiento", 60, 1, 30}, {"arco", 14, 1, 113}, {"sala_control_4", 63, 10, 120}, {"sala_control_3", 153, 10, 120}, {"turbinas_este", 300, 1, 160}, {"reactor_4", 45, 19, 80}, {"pata_elefante", 62, -9, 90}, {"obras_5_6", 280, 1, 330}, {"cementerio", 59, 1, 304}};
        for (Object[] q : in) { int[] c = plant.world((int) q[1], (int) q[3]); m.put((String) q[0], new double[]{c[0] + .5, plant.g + (int) q[2] + .6, c[1] + .5}); }
        int[] c = plant.world(176, 351 + 100); m.put("detras_a_100", new double[]{c[0], plant.g + 1.6, c[1]}); c = plant.world(176, 351 + 130); m.put("detras_a_130", new double[]{c[0], plant.g + 1.6, c[1]});
        return m;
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
