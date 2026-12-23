package com.fallencities.dev;

import com.fallencities.plan.*;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** Órdenes del metro: plano de líneas y vistas de estaciones, bocas, túneles y curvas. */
final class Tube {
    static List<Metro> legs() { return World.city.metro; }

    static List<Object[]> all() { List<Object[]> l = new ArrayList<>(); for (Metro m : legs()) for (Metro.Station s : m.stations) l.add(new Object[]{m, s}); return l; }

    private static double[] at(Metro m, double u, double o) { return m.alongX ? new double[]{u + .5, m.line + o + .5} : new double[]{m.line + o + .5, u + .5}; }

    /** Vista desde (u, o, y) hacia (u2, o2, y2) en las coordenadas del tramo. */
    static void see(ServerLevel l, WorldPlan p, String out, Metro m, double u, double o, double y, double u2, double o2, double y2, double fov) throws Exception {
        double[] a = at(m, u, o), b = at(m, u2, o2);
        double dx = b[0] - a[0], dz = b[1] - a[1], h = Math.hypot(dx, dz);
        World.shotAt(l, out, a[0], y, a[1], Math.toDegrees(Math.atan2(-dx, dz)), -Math.toDegrees(Math.atan2(y2 - y, h)), fov, p);
    }

    static void gen(MinecraftServer s, Metro m, int u, int r) throws Exception { World.C.clear(); World.run(s, new String[]{"gen", "" + (m.alongX ? u : m.line), "" + (m.alongX ? m.line : u), "" + r}); }

    /** Tramo k de los que tienen tren. */
    private static Metro live(String[] a) { int k = Integer.parseInt(a[2]); for (Metro m : legs()) if (m.stations.get(0).works() && k-- == 0) return m; throw new IllegalArgumentException("sin tren " + a[2]); }

    private static BlockPos stop(Metro m, Metro.Station t) { int u = t.u() + com.fallencities.gen.MetroGen.STOP; return m.alongX ? new BlockPos(u, m.y + 3, m.line + 7) : new BlockPos(m.line + 7, m.y + 3, u); }

    static void run(MinecraftServer s, String[] a) throws Exception {
        ServerLevel l = s.overworld();
        WorldPlan p = WorldPlan.of(l);
        City c = World.city;
        switch (a[1]) {
            case "lista" -> { // metro lista : líneas, estaciones, bocas y curvas de la ciudad elegida
                for (Metro m : legs()) {
                    System.out.println("DEV linea " + m.number + " x=" + m.alongX + " eje=" + m.line + " u " + m.u0 + ".." + m.u1 + " y=" + m.y + " intacto " + m.first() + ".." + m.last() + " vias " + m.rails.size());
                    for (Metro.Station t : m.stations) System.out.println("DEV    " + t.name() + " u=" + t.u() + " func=" + t.works() + " vest=" + t.at().hall + " (baja " + (t.at().hall - m.y - 2) + ") estilo " + t.at().style + " bocas " + t.at().mouths.size() + " transbordo " + t.at().cross);
                }
                for (Bend b : c.curves()) System.out.println("DEV curva linea " + b.number + " en " + b.nx + "," + b.nz + " lados " + b.sx + "," + b.sz + " fin " + b.end + " intacta " + b.intact);
            }
            case "plano" -> { // metro plano salida lado paso : líneas sobre el plano de calles
                World.run(s, new String[]{"map", a[2], "c", "c", a[3], a[4]});
                int S = Integer.parseInt(a[3]), st = Integer.parseInt(a[4]);
                BufferedImage im = ImageIO.read(new File(a[2]));
                var g = im.createGraphics();
                Color[] q = {Color.RED, new Color(0, 90, 255), Color.MAGENTA};
                int ox = c.cx - S / 2, oz = c.cz - S / 2;
                for (Metro m : legs()) { g.setColor(q[m.number]); for (int u = m.u0; u <= m.u1; u += st) { int[] w = m.alongX ? new int[]{u, m.line} : new int[]{m.line, u}; int k = m.intact(u) ? 5 : 3; g.fillRect((w[0] - ox) / st - k / 2, (w[1] - oz) / st - k / 2, k, k); } }
                for (Bend b : c.curves()) { g.setColor(q[b.number]); for (int[] w : b.rails) g.fillRect((w[0] - ox) / st - 1, (w[1] - oz) / st - 1, 3, 3); for (int i = 0; i < b.size; i++) for (int j = 0; j < b.size; j++) if (b.kind(b.x0 + i, b.z0 + j) == 1 && Math.abs(b.off(b.x0 + i, b.z0 + j)) < 2) g.fillRect((b.x0 + i - ox) / st, (b.z0 + j - oz) / st, 1, 1); }
                for (Object[] o : all()) { Metro m = (Metro) o[0]; Metro.Station t = (Metro.Station) o[1]; double[] w = at(m, t.u(), 0); g.setColor(t.works() ? Color.GREEN : Color.WHITE); g.fillOval((int) (w[0] - ox) / st - 6, (int) (w[1] - oz) / st - 6, 12, 12); g.setColor(Color.BLACK); g.drawString(t.name(), (int) (w[0] - ox) / st + 8, (int) (w[1] - oz) / st);
                    g.setColor(Color.YELLOW); for (Halt.Mouth b : t.at().mouths) { double[] e = at(m, b.u0() + b.w() / 2, b.side() * 16); g.fillRect((int) (e[0] - ox) / st - 2, (int) (e[1] - oz) / st - 2, 5, 5); } }
                ImageIO.write(im, "png", new File(a[2]));
            }
            case "est" -> { // metro est salida k [vistas] : andenes, escalera y vestíbulo
                Object[] o = all().get(Integer.parseInt(a[3]) % all().size());
                Metro m = (Metro) o[0]; Metro.Station t = (Metro.Station) o[1];
                System.out.println("DEV estacion " + t + " y=" + m.y);
                gen(s, m, t.u(), 4);
                int u = t.u(), y = m.y, F = t.at().hall;
                String v = a.length > 4 ? a[4] : "abcd";
                if (v.contains("a")) see(l, p, a[2] + "_a.png", m, u + 36, 7.5, y + 4.7, u - 10, 4, y + 5, 85);
                if (v.contains("b")) see(l, p, a[2] + "_b.png", m, u - 34, -8, y + 4.7, u + 10, 6, y + 4.6, 85);
                if (v.contains("c")) see(l, p, a[2] + "_c.png", m, u + 10, 0, F + 2.7, u - 14, 3, F + 2.2, 90);
                if (v.contains("d")) see(l, p, a[2] + "_d.png", m, u - 9, -8, F + 2.7, u + 22, 2, F + 2.2, 90);
                if (v.contains("e")) see(l, p, a[2] + "_e.png", m, u, 0, y + 6, u + 12, 12, y + 7, 95);
            }
            case "boca" -> { // metro boca salida k [j] : boca j de la estación k, desde la acera, desde arriba, desde dentro y desde el vestíbulo
                Object[] o = all().get(Integer.parseInt(a[3]) % all().size());
                Metro m = (Metro) o[0]; Metro.Station t = (Metro.Station) o[1];
                Halt.Mouth b = t.at().mouths.get((a.length > 4 ? Integer.parseInt(a[4]) : 0) % t.at().mouths.size());
                System.out.println("DEV boca " + b + " de " + t.name());
                gen(s, m, b.u0() + b.w() / 2, 4);
                int sd = b.side(); double f = b.f1() + b.fw() / 2.0 - .5, n = b.n() + 1.5;
                see(l, p, a[2] + "_a.png", m, f - 5, sd * 1, n + 1.7, f + 1, sd * 14, n + .8, 80);
                see(l, p, a[2] + "_b.png", m, f + 13, sd * -3, n + 13, f, sd * 15, n, 75);
                see(l, p, a[2] + "_c.png", m, f, sd * 7.5, n + 1.7, f, sd * 17, n - 5, 80);
                see(l, p, a[2] + "_d.png", m, b.f2() + b.fw() / 2, sd * 1, t.at().hall + 2.7, b.f2() + b.fw() / 2, sd * 16, t.at().hall + 5, 85);
                see(l, p, a[2] + "_e.png", m, f, sd * 22.5, b.n() - b.n1() + 2.7, f, sd * 10, n, 85);
            }
            case "bocas" -> { // metro bocas salida [estilos] : una boca de cada estilo, desde la acera de enfrente y desde la propia
                for (int st = 0; st < 4; st++) for (int k = 0; k < all().size(); k++) {
                    Metro m = (Metro) all().get(k)[0]; Metro.Station t = (Metro.Station) all().get(k)[1]; Halt.Mouth b = t.at().mouths.get(0);
                    if (b.style() != st || a.length > 3 && !a[3].contains("" + st)) continue;
                    int sd = b.side(); double f = b.f1() + b.fw() / 2.0 - .5, n = b.n() + 1.5;
                    gen(s, m, b.u0() + b.w() / 2, 3);
                    see(l, p, a[2] + st + "_a.png", m, f + 4, sd * -4.5, n + 1.7, f + 1, sd * 14, n + 1.6, 75);
                    see(l, p, a[2] + st + "_b.png", m, f - 7, sd * 7.5, n + 1.7, f + 3, sd * 15, n + 1, 85);
                    break;
                }
            }
            case "roto" -> { // metro roto salida : derrumbe a la salida de una estación, desde el andén y de cerca
                int no = a.length > 3 ? Integer.parseInt(a[3]) : 0;
                for (Object[] q : all()) for (int e = -1; e <= 1; e += 2) {
                    Metro m = (Metro) q[0]; Metro.Station t = (Metro.Station) q[1]; int u = t.u() + e * (Metro.HALF + 13);
                    if (m.intact(u) || u - 16 < m.u0 || u + 16 > m.u1 || !com.fallencities.gen.MetroProbe.cave(m, u) || no-- > 0) continue;
                    gen(s, m, u, 4);
                    see(l, p, a[2] + "_a.png", m, t.u() + e * 12, 8, m.y + 4.7, u, -1, m.y + 2.5, 70);
                    see(l, p, a[2] + "_b.png", m, t.u() + e * 34, 1, m.y + 3, u + e * 4, -1, m.y + 3, 85);
                    see(l, p, a[2] + "_c.png", m, u + e * 13, 2, m.y + 2.7, u - e * 6, -1, m.y + 4, 90);
                    return;
                }
            }
            case "tunel" -> { // metro tunel salida tramo u [fov]
                Metro m = legs().get(Integer.parseInt(a[3])); int u = Integer.parseInt(a[4]);
                gen(s, m, u, 3);
                see(l, p, a[2], m, u - 12, 1, m.y + 3.2, u + 10, -1, m.y + 2.2, 85);
            }
            case "curva" -> { // metro curva salida k : desde los dos tramos y en planta
                Bend b = c.curves().get(Integer.parseInt(a[3]));
                World.C.clear(); World.run(s, new String[]{"gen", "" + (b.nx + b.sx * 14), "" + (b.nz + b.sz * 14), "4"});
                double yw = Math.toDegrees(Math.atan2(b.sx, 0)) , x = b.nx + b.sx * (b.end + 4) + .5, z = b.nz + .5;
                World.shotAt(l, a[2] + "_a.png", x, b.y + 3.4, z, Math.toDegrees(Math.atan2(b.sx, b.sz * .25)), 8, 85, p);
                World.shotAt(l, a[2] + "_b.png", b.nx + b.sx * 13 + .5, b.y + 5.5, b.nz + b.sz * 13 + .5, Math.toDegrees(Math.atan2(-b.sx, -b.sz)) + 90, 25, 95, p);
            }
            case "anchos" -> { // metro anchos : bocas por ancho de escalera en las metrópolis cercanas
                for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) { Site q = p.siteAt(i, j); if (q == null || !q.mega() || Math.abs(i) + Math.abs(j) > 5) continue; long t0 = System.nanoTime(); City k = p.cityAt(q); System.out.println("DEV " + k.name + " " + com.fallencities.gen.MetroProbe.widths(k.metro) + " en " + (System.nanoTime() - t0) / 1000000 + " ms"); }
            }
            case "baja" -> { // metro baja desde hasta : baja por todas las bocas de esas estaciones en el mundo generado
                int from = Integer.parseInt(a[2]), to = Math.min(all().size(), Integer.parseInt(a[3])), n = 0, bad = 0;
                for (int k = from; k < to; k++) {
                    Metro m = (Metro) all().get(k)[0]; Metro.Station t = (Metro.Station) all().get(k)[1];
                    int lo = t.u() - Metro.HALF - 2, hi = t.u() + Metro.HALF + 2;
                    for (Halt.Mouth b : t.at().mouths) { lo = Math.min(lo, b.u0()); hi = Math.max(hi, b.u0() + b.w()); }
                    for (int u = lo - 2 >> 4; u <= hi + 2 >> 4; u++) for (int o = m.line - 25 >> 4; o <= m.line + 25 >> 4; o++) l.getChunk(m.alongX ? u : o, m.alongX ? o : u);
                    String r = com.fallencities.gen.MetroProbe.walk(l, m, t);
                    n += t.at().mouths.size();
                    if (r != null) { bad++; System.out.println("DEV MAL " + k + " " + t.name() + " u=" + t.u() + " estilo " + t.at().style + " vest " + t.at().hall + ":" + r); }
                }
                System.out.println("DEV baja " + c.name + ": estaciones " + from + ".." + (to - 1) + " de " + all().size() + ", " + n + " bocas, estaciones mal " + bad);
            }
            case "perdidos" -> { // metro perdidos salida [cuántos] : trenes abandonados en los túneles, uno con derrumbe y otro descarrilado primero
                List<Object[]> t = new ArrayList<>();
                for (Metro m : legs()) for (int[] q : com.fallencities.gen.MetroProbe.lost(m)) t.add(new Object[]{m, q});
                t.sort(Comparator.comparingInt(q -> ((int[]) q[1])[3] != 0 ? 0 : 1));
                System.out.println("DEV perdidos " + t.size() + ": " + t.stream().map(q -> Arrays.toString((int[]) q[1])).toList());
                for (int k = 0, n = a.length > 3 ? Integer.parseInt(a[3]) : 2; k < n && k < t.size(); k++) {
                    Object[] o = t.get(k % 2 == 0 ? k / 2 : t.size() - 1 - k / 2); Metro m = (Metro) o[0]; int[] q = (int[]) o[1];
                    gen(s, m, (q[0] + q[1]) / 2, 5);
                    see(l, p, a[2] + k + "_a.png", m, q[0] - 6, -q[2] * 2, m.y + 4, q[0] + 20, q[2] * 2, m.y + 2.5, 85);
                    see(l, p, a[2] + k + "_b.png", m, q[1] + 6, -q[2] * 2, m.y + 4, q[1] - 20, q[2] * 2, m.y + 2.5, 85);
                }
            }
            case "libre" -> { // metro libre [n] : genera 240 bloques de n tramos y cuenta lo que estorba en el hueco de los trenes
                int n = a.length > 2 ? Integer.parseInt(a[2]) : 2;
                for (Metro m : legs()) {
                    if (n == 0) break;
                    int from = -1;
                    for (Metro.Station t : m.stations) if (!t.works() && !m.intact(t.u())) { from = t.u() - 120; break; }
                    if (from < 0 && m.stations.stream().noneMatch(t -> !t.works())) continue;
                    if (from < 0) from = m.u0;
                    n--;
                    for (int u = Math.max(m.u0, from) >> 4; u <= Math.min(m.u1, from + 240) >> 4; u++) for (int o = m.line - 6 >> 4; o <= m.line + 6 >> 4; o++) l.getChunk(m.alongX ? u : o, m.alongX ? o : u);
                    System.out.println("DEV libre tramo " + legs().indexOf(m) + " " + from + ": " + com.fallencities.gen.MetroProbe.gap(l, m, from, from + 240));
                }
            }
            case "resumen" -> { // metro resumen : vagones del tren de cada estación y largo de los tramos de vía unida
                for (Metro m : legs()) for (Metro.Station t : m.stations) { var q = com.fallencities.gen.MetroGen.parts(m, t); System.out.println("DEV tren " + t.name() + (t.works() ? " EN SERVICIO " : " ") + q.size() + " vagones " + com.fallencities.Models.length(q) + " bloques " + q.stream().map(k -> k.car().name().replaceAll("_.*", "")).toList()); }
                List<Integer> r = new ArrayList<>(); for (Metro m : legs()) r.addAll(com.fallencities.gen.MetroProbe.runs(m)); Collections.sort(r); System.out.println("DEV tramos de via unida " + r);
                Map<Integer, Integer> n = new TreeMap<>(), w = new TreeMap<>();
                for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) { Site q = p.siteAt(i, j); if (q == null || !q.mega() || Math.abs(i) + Math.abs(j) > 3) continue; for (Metro m : p.cityAt(q).metro) for (Metro.Station t : m.stations) (t.works() ? w : n).merge(com.fallencities.gen.MetroGen.parts(m, t).size(), 1, Integer::sum); }
                System.out.println("DEV vagones en servicio " + w + ", abandonados " + n);
            }
            case "tren" -> { // metro tren n : va a la estación cuyo tren en servicio tiene n vagones (o el que más se acerque) y deja allí un jugador de mentira
                int want = Integer.parseInt(a[2]), best = 99; Metro b = null;
                for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) { Site q = p.siteAt(i, j); if (q == null || !q.mega() || Math.abs(i) + Math.abs(j) > 3) continue; for (Metro m : p.cityAt(q).metro) for (Metro.Station t : m.stations) if (t.works()) { int d = Math.abs(com.fallencities.gen.MetroGen.parts(m, t).size() - want); if (d < best) { best = d; b = m; } } }
                if (b == null) { System.out.println("DEV sin trenes"); return; }
                World.city = b.city; BlockPos at = stop(b, b.stations.get(0)); var q = com.fallencities.gen.MetroGen.parts(b, b.stations.get(0));
                System.out.println("DEV tren de " + q.size() + " vagones, " + com.fallencities.Models.length(q) + " bloques, en " + b.city.name + " " + at.toShortString() + " intacto " + b.first() + ".." + b.last() + " x=" + b.alongX + " " + q.stream().map(k -> k.car().name().replaceAll("_.*", "") + (k.car().flipped() ? "<" : ">")).toList());
                com.fallencities.DevHook.player(l, at.getX() + .5, at.getY() + 1, at.getZ() + .5);
            }
            case "foto" -> { // metro foto salida : el tren en servicio más cercano al jugador, desde el andén y desde el túnel
                Metro m = null; for (Metro o : legs()) if (o.stations.size() > 0 && o.stations.get(0).works() && l.players().get(0).blockPosition().distManhattan(stop(o, o.stations.get(0))) < 200) m = o;
                int u = m.stations.get(0).u(); gen(s, m, u, 5);
                see(l, p, a[2] + "_a.png", m, u - 20, -7, m.y + 4.7, u + 6, 3, m.y + 3, 95);
                see(l, p, a[2] + "_b.png", m, u + 44, -1, m.y + 3, u + 20, 4, m.y + 3, 95);
            }
            case "ms" -> { long[] t = s.getTickTimesNanos().clone(); Arrays.sort(t); System.out.printf(Locale.ROOT, "DEV ms por tick: media %.1f, mediana %.1f, p95 %.1f, peor %.1f; chunks cargados %d, trenes %d%n", Arrays.stream(t).average().orElse(0) / 1e6, t[t.length / 2] / 1e6, t[t.length * 95 / 100] / 1e6, t[t.length - 1] / 1e6, l.getChunkSource().getLoadedChunksCount(), com.simibubi.create.Create.RAILWAYS.trains.size()); }
            case "todas" -> { // metro todas [segundos] : monta todas las estaciones de las metrópolis cercanas y comprueba que se llega andando de la calle al andén
                long fin = System.currentTimeMillis() + 1000L * (a.length > 2 ? Integer.parseInt(a[2]) : 40); int n = 0, bad = 0, lines = 0, curves = 0, cities = 0, works = 0, bent = 0; long ns = 0; double len = 0;
                for (int i = -5; i <= 5; i++) for (int j = -5; j <= 5; j++) {
                    Site q = p.siteAt(i, j);
                    if (q == null || !q.mega() || System.currentTimeMillis() > fin) continue;
                    City k = p.cityAt(q); cities++;
                    Set<Integer> no = new HashSet<>();
                    for (Metro m : k.metro) { no.add(m.number); len += m.u1 - m.u0; for (Metro.Station t : m.stations) { n++; if (t.works()) works++; long t0 = System.nanoTime(); String r = com.fallencities.gen.MetroProbe.walk(null, m, t); ns += System.nanoTime() - t0; if (r != null) { bad++; System.out.println("DEV MAL " + k.name + " " + t.name() + " u=" + t.u() + " estilo " + t.at().style + ": " + r); } } }
                    System.out.println("DEV " + k.name + " " + com.fallencities.gen.MetroProbe.widths(k.metro));
                    lines += no.size(); curves += k.curves().size(); for (Bend b : k.curves()) if (b.intact) bent++;
                }
                System.out.println("DEV metro: " + cities + " metropolis, " + lines + " lineas, " + (int) len + " bloques, " + curves + " curvas (" + bent + " con tren), " + n + " estaciones (" + works + " en servicio), mal " + bad + ", " + ns / 1000000 / Math.max(1, n) + " ms por estacion");
            }
            // prueba de circulación: metro fuerza k, wait 60, metro monta k, wait 60, metro viaja k, wait 200, metro donde
            case "fuerza" -> { Metro m = live(a); Set<Long> done = new HashSet<>(); for (long[] q : m.rails) for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) if (done.add(com.fallencities.util.Memo.key((int) q[0] + i, (int) q[1] + j))) l.setChunkForced((int) q[0] + i, (int) q[1] + j, true); System.out.println("DEV chunks forzados " + done.size()); }
            case "monta" -> {
                Metro m = live(a); BlockPos at = stop(m, m.stations.get(0));
                System.out.println("DEV montado " + com.fallencities.DevHook.train(l, m) + " trenes " + com.simibubi.create.Create.RAILWAYS.trains.size());
                for (var g : com.simibubi.create.Create.RAILWAYS.trackNetworks.values()) { int e = 0, t = 0; double len = 0; for (var n : g.getNodes()) for (var c0 : g.getConnectionsFrom(g.locateNode(n)).values()) { e++; if (c0.isTurn()) t++; len += c0.getLength(); } System.out.println("DEV red: nodos " + g.getNodes().size() + " aristas " + e / 2 + " curvas " + t / 2 + " largo " + (int) (len / 2) + " estaciones " + g.getPoints(com.simibubi.create.content.trains.graph.EdgePointType.STATION).size()); }
            }
            case "viaja" -> {
                for (var t : com.simibubi.create.Create.RAILWAYS.trains.values()) if (!t.navigation.isActive()) for (var e : t.graph.getPoints(com.simibubi.create.content.trains.graph.EdgePointType.STATION)) if (e != t.getCurrentStation()) {
                    var d = t.navigation.findPathTo(e, 1e6);
                    System.out.println("DEV ruta a " + e.name + ": " + (d == null ? "NO HAY" : d.distance + " bloques")); if (d != null) { t.navigation.startNavigation(d); break; }
                }
            }
            case "donde" -> { for (var t : com.simibubi.create.Create.RAILWAYS.trains.values()) System.out.println("DEV tren en " + t.carriages.get(0).getLeadingPoint().getPosition(t.graph) + " velocidad " + t.speed + " falta " + (int) t.navigation.distanceToDestination + " descarrilado " + t.derailed + " estacion " + (t.getCurrentStation() == null ? "-" : t.getCurrentStation().name)); }
            case "falsas" -> { int n = 0; for (long[] q : live(a).rails) { var ch = l.getChunk((int) q[0], (int) q[1]); for (var e : ch.getBlockEntities().values()) if (e.getClass().getSimpleName().equals("FakeTrackBlockEntity")) n++; } System.out.println("DEV bloques de curva de Create: " + n); }
            default -> System.out.println("DEV metro ?");
        }
    }
}
