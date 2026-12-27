package com.fallencities.dev;

import com.fallencities.Struct;
import com.fallencities.plan.*;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** Pruebas de las carreteras y líneas eléctricas que llegan a las estructuras de plan/Landmarks. */
final class Conexion {
    static void run(MinecraftServer m, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        switch (a[1]) {
            case "lista" -> { // conexion lista radio : estructuras confirmadas cerca del origen
                int R = Integer.parseInt(a[2]); long t = System.nanoTime(); Map<String, Integer> n = new TreeMap<>();
                for (Struct s : Struct.values()) if (s.place != null && s.odds() > 0) for (int i = -R / s.gap() - 1; i <= R / s.gap(); i++) for (int j = -R / s.gap() - 1; j <= R / s.gap(); j++) { var o = p.landmarks.at(s, i, j); if (o != null && Math.max(Math.abs(o.x), Math.abs(o.z)) <= R) { n.merge(s.name(), 1, Integer::sum); System.out.println("DEV   " + s + " " + o.x + " " + o.g + " " + o.z + " " + o.front); } }
                System.out.println("DEV lista " + n + " en " + (System.nanoTime() - t) / 1000000 + " ms");
            }
            case "plan" -> { // conexion plan x z lado : lo que cuesta planear una zona, chunk a chunk, y después volver a consultarla
                int x = Integer.parseInt(a[2]), z = Integer.parseInt(a[3]), n = Integer.parseInt(a[4]) / 16, cx = (x >> 4) - n / 2, cz = (z >> 4) - n / 2;
                var cpu = java.lang.management.ManagementFactory.getThreadMXBean();
                for (int k = 0; k < 3; k++) {
                    long t = System.nanoTime(), c = cpu.getCurrentThreadCpuTime(), worst = 0;
                    for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) { long u = System.nanoTime(); ask(p, cx + i, cz + j); worst = Math.max(worst, System.nanoTime() - u); }
                    System.out.printf(Locale.ROOT, "DEV plan vuelta %d: %d chunks, %.0f ms (%.0f de procesador en este hilo), %.3f ms por chunk, peor %.0f ms%n", k, n * n, (System.nanoTime() - t) / 1e6, (cpu.getCurrentThreadCpuTime() - c) / 1e6, (System.nanoTime() - t) / 1e6 / (n * n), worst / 1e6);
                }
            }
            case "todas" -> { // conexion todas radio [mapa.png] : cómo acaba el acceso de cada entrada a menos de radio del origen, y un mapa de la comarca
                int R = Integer.parseInt(a[2]); long t = System.nanoTime(); Map<String, Integer> n = new TreeMap<>(); List<com.fallencities.plan.Access.Way> l0 = new ArrayList<>(); double len = 0; int ok = 0;
                l0.addAll(ways(p, R));
                for (var q : l0) {
                    long u = System.nanoTime(); Road r = q.road(); u = (System.nanoTime() - u) / 1000000;
                    int b = 0, tun = 0, sl = 0, cut = 0; if (r != null) { len += r.n; for (int k = 0; k < r.n; k++) { if (r.mode[k] == City.BRIDGE) b++; if (r.mode[k] == City.TUNNEL) tun++; if ((r.h2[k] & 1) != 0) sl++; if (r.quality[k] == 5 || k > 0 && Math.abs(r.h2[k] - r.h2[k - 1]) > 1) cut++; } }
                    boolean done = r != null && (q.end.startsWith("hasta") || q.end.startsWith("enlaza")) && cut == 0;
                    if (done) ok++;
                    n.merge(r == null ? "sin salida" : q.end.startsWith("se") ? "se pierde" : q.end.contains("cruza") ? "se cruza" : q.end.startsWith("hasta") ? "hasta" : "enlaza", 1, Integer::sum);
                    int[] g = q.entry();
                    System.out.println("DEV   " + q.name + " " + g[0] + " " + g[1] + ": " + (done ? "LLEGA, " : "NO, ") + q.end + ", " + (r == null ? 0 : r.n) + " bloques, puente " + b + ", tunel " + tun + ", escalones " + sl + ", cortes " + cut + ", " + u + " ms, espera " + q.wait + ", trazo " + q.work + (done ? "" : ";" + q.why));
                }
                System.out.println("DEV todas: llegan " + ok + " de " + l0.size() + " " + n + ", trazo medio " + l0.stream().mapToLong(q -> q.work).average().orElse(0) + " ms, " + (int) len + " bloques en " + (System.nanoTime() - t) / 1000000 + " ms");
                if (a.length > 3) map(p, a[3], 0, 0, 2 * R, 16);
            }
            case "lineas" -> { // conexion lineas radio : cómo acaba la línea eléctrica de cada estructura
                int R = Integer.parseInt(a[2]); long t = System.nanoTime(); int n = 0, ok = 0;
                for (Grid.Line o : p.grid.around(0, 0, R)) {
                    if (o.out.spot() == null || Math.max(Math.abs(o.out.x()), Math.abs(o.out.z())) > R || p.landmarks.at(o.out.spot().type, o.out.spot().gx, o.out.spot().gz) != o.out.spot()) continue;
                    long u = System.nanoTime(); var b = o.built(); u = (System.nanoTime() - u) / 1000000; n++;
                    int[] q = new int[4]; double x = o.out.x(), z = o.out.z(), first = 0, gap = 0; if (b.power() != null) for (var s : b.power().supports) { q[s.state().ordinal()]++; double d = Math.hypot(s.x() - x, s.z() - z); if (first == 0) first = d; gap = Math.max(gap, d); x = s.x(); z = s.z(); }
                    if (b.fed()) ok++;
                    // tramos entre torres en pie seguidas, y torres en pie junto a una caída
                    int whole = 0, cut = 0, none = 0, hang = 0, bare = 0; var sp = b.power().supports;
                    for (int k = 1; k < sp.size(); k++) { var c = sp.get(k - 1); var d = sp.get(k); boolean w = false, h = false;
                        for (var e : b.power().wires) { boolean i0 = at(c, e.x0(), e.z0()), i1 = at(d, e.x0(), e.z0()); if (i0 && at(d, e.x1(), e.z1())) w = true; else if ((i0 || i1) && !at(c, e.x1(), e.z1()) | e.x0() == e.x1()) h = true; }
                        if (c.stands() && d.stands()) { if (w) whole++; else if (h) cut++; else none++; } else if (c.stands() || d.stands()) { if (h) hang++; else bare++; } }
                    SPANS[0] += whole; SPANS[1] += cut; SPANS[2] += none; SPANS[3] += hang; SPANS[4] += bare;
                    StringBuilder ch = new StringBuilder(); Grid.Line at = o; Set<Grid.Line> seen = new HashSet<>();
                    while (at != null) { if (!seen.add(at)) { ch.append(" BUCLE"); break; } var bb = at.built(); ch.append(" > ").append(bb.into() != null ? "línea de " + (bb.into().out.spot() == null ? "central" : bb.into().out.spot().type) : bb.station() != null ? "subestación" : bb.end().startsWith("uni") ? "tendido de carretera entre ciudades" : bb.fed() ? "borde de ciudad" : "NADA"); at = bb.into(); }
                    System.out.println("DEV   cadena" + ch + "; tramos en pie con cable " + whole + ", solo cortados " + cut + ", sin nada " + none + "; junto a caída con cables colgando " + hang + ", sin nada " + bare + "; pórtico " + b.power().wires.stream().filter(e -> Math.abs(e.x0() - o.out.x()) < 9 && Math.abs(e.z0() - o.out.z()) < 9).count() + " cables");
                    System.out.println("DEV   linea " + o.out.spot().type + " " + o.out.x() + " " + o.out.z() + ": " + o.xs().length + " bloques, torres (bien, torcidas, rotas, caidas) " + Arrays.toString(q) + ", cables " + (b.power() == null ? 0 : b.power().wires.size()) + ", primera a " + (int) first + ", hueco mayor " + (int) gap + ", " + b.end() + ", " + u + " ms");
                }
                System.out.println("DEV tramos en pie con cable, solo cortados, sin nada; junto a caída colgando, sin nada: " + Arrays.toString(SPANS)); System.out.println("DEV lineas " + ok + " de " + n + " llegan, " + (System.nanoTime() - t) / 1000000 + " ms");
            }
            case "mapa" -> { var s = Hito.s; map(p, a[2], s.x, s.z, Integer.parseInt(a[3]), Integer.parseInt(a[4])); } // conexion mapa salida lado paso
            case "gen" -> { // conexion gen [extremo] : los chunks de alrededor del acceso de la estructura de «hito ir»; con extremo, solo los de la entrada, el enlace y el medio
                Road r = p.access.of(Hito.s).road(); Set<Long> c = new LinkedHashSet<>(); long t = System.nanoTime();
                int E = a.length > 2 ? Integer.parseInt(a[2]) : 9999;
                for (int i = 0; i < r.n; i += 12) if (i < E || i > r.n - E || Math.abs(i - r.n / 2) < 50) for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) c.add(com.fallencities.util.Memo.key(((int) r.x[i] >> 4) + x, ((int) r.z[i] >> 4) + z));
                for (long k : c) { int x = com.fallencities.util.Memo.a(k), z = com.fallencities.util.Memo.b(k); World.C.put(k, l.getChunk(x, z)); }
                System.out.println("DEV acceso " + p.access.of(Hito.s).end + ": " + c.size() + " chunks en " + (System.nanoTime() - t) / 1000000 + " ms");
            }
            case "via" -> { // conexion via x z prefijo : genera la entrada, el medio y el enlace del camino que sale más cerca de (x,z), y los mira
                int X = Integer.parseInt(a[2]), Z = Integer.parseInt(a[3]);
                var w = ways(p, Math.max(Math.abs(X), Math.abs(Z)) + 800).stream().min(Comparator.comparingDouble(q -> Math.hypot(q.entry()[0] - X, q.entry()[1] - Z))).get(); Road r = w.road();
                if (r == null) { System.out.println("DEV via " + w.name + " sin camino"); return; }
                Set<Long> c = new LinkedHashSet<>(); long t = System.nanoTime(); int n = r.n - 1;
                for (int i = 0; i < r.n; i += 12) if (i < 90 || i > r.n - 90 || Math.abs(i - r.n / 2) < 50) for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) c.add(com.fallencities.util.Memo.key(((int) r.x[i] >> 4) + x, ((int) r.z[i] >> 4) + z));
                for (long k : c) { int x = com.fallencities.util.Memo.a(k), z = com.fallencities.util.Memo.b(k); World.C.put(k, l.getChunk(x, z)); }
                int[] g = w.entry(); System.out.println("DEV via " + w.name + " " + g[0] + " " + g[1] + " cota " + (r.h2[0] / 2) + ".." + (r.h2[n] / 2) + " " + w.end + ": " + c.size() + " chunks en " + (System.nanoTime() - t) / 1000000 + " ms");
                views(l, p, r, g, a[4]);
            }
            case "vistas" -> { // conexion vistas prefijo : la entrada, el camino y el enlace
                views(l, p, p.access.of(Hito.s).road(), Hito.s.gate(), a[2]);
            }
            case "linea" -> { // conexion linea prefijo largo : genera el principio de la línea de la estructura de «hito ir», con el pórtico y las torres, y la mira
                int[] g = Hito.s.tap(); Grid.Line o = p.grid.around(g[0], g[1], 3000).stream().filter(q -> q.out.spot() == Hito.s).findFirst().orElse(null);
                if (o == null) { System.out.println("DEV linea ninguna"); return; }
                var b = o.built(); var u = b.power().supports; int L = Integer.parseInt(a[3]); Set<Long> c = new LinkedHashSet<>();
                List<double[]> pt = new ArrayList<>(); pt.add(new double[]{g[0], g[1]});
                for (var q : u) if (Math.hypot(q.x() - g[0], q.z() - g[1]) < L) pt.add(new double[]{q.x(), q.z()});
                for (double[] q : pt) for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) c.add(com.fallencities.util.Memo.key(((int) q[0] >> 4) + x, ((int) q[1] >> 4) + z));
                for (long k : c) { int x = com.fallencities.util.Memo.a(k), z = com.fallencities.util.Memo.b(k); World.C.put(k, l.getChunk(x, z)); }
                // cada gancho de la línea en lo generado: su conector en el mundo, su cable guardado y, si es entero, el cable de vuelta en el otro extremo
                int hooks = 0, lost = 0, whole = 0, odd = 0, loose = 0, plumb = 0;
                for (long k : c) for (PowerLine.Hook h : b.power().hooksAt(com.fallencities.util.Memo.a(k), com.fallencities.util.Memo.b(k))) {
                    hooks++; var at = new net.minecraft.core.BlockPos(h.x(), h.y(), h.z());
                    if (!(l.getBlockEntity(at) instanceof com.fallencities.cable.ConnectorEntity e)) { lost++; continue; }
                    for (var q : h.links()) { if (e.find(q) == null) { lost++; continue; }
                        if (q.kind() == 1) loose++; else if (q.kind() == 2) plumb++; else { whole++; var z = q.end(at); if (c.contains(com.fallencities.util.Memo.key(z.getX() >> 4, z.getZ() >> 4)) && !(l.getBlockEntity(z) instanceof com.fallencities.cable.ConnectorEntity o2 && o2.find(q.back()) != null)) odd++; } }
                }
                System.out.println("DEV ganchos " + Hito.s.type + ": " + hooks + ", sin conector o sin su cable " + lost + ", extremos de cable entero " + whole + " (sin pareja " + odd + "), caidos al suelo " + loose + ", cortados a plomo " + plumb);
                net.minecraft.core.BlockPos g0 = net.minecraft.core.BlockPos.containing(o.out.stages()[0][1][0], o.out.stages()[0][1][1], o.out.stages()[0][1][2]);
                System.out.println("DEV linea: conector del pórtico " + l.getBlockState(g0).getBlock());
                int full = 0, cut = 0;
                for (double[] q : o.out.stages()[o.out.stages().length - 1]) for (var h : b.power().hooksAt((int) Math.round(q[0]) >> 4, (int) Math.round(q[2]) >> 4)) if (h.x() == Math.round(q[0]) && h.y() == Math.round(q[1]) && h.z() == Math.round(q[2])) for (var k : h.links()) if (k.kind() == 0) full++; else cut++;
                System.out.println("DEV linea: del pórtico salen " + full + " cables enteros y " + cut + " cortados");
                LINE = b.power();
                System.out.println("DEV linea: " + u.size() + " torres, " + b.end() + ", " + c.size() + " chunks");
                var d = Hito.s.away(); int gy = Hito.s.g; double sx = d.getClockWise().getStepX(), sz = d.getClockWise().getStepZ();
                aim(l, p, a[2] + "_portico.png", g[0] + d.getStepX() * 22 + sx * 14, Math.max(gy + 9, p.t.at(g[0] + d.getStepX() * 22 + sx * 14, g[1] + d.getStepZ() * 22 + sz * 14) + 7), g[1] + d.getStepZ() * 22 + sz * 14, g[0], gy + 6, g[1]);
                double[] f = pt.size() > 1 ? pt.get(1) : pt.get(0), e = pt.get(pt.size() - 1), m0 = pt.get(pt.size() / 2);
                aim(l, p, a[2] + "_salida.png", g[0] + sx * 34 - d.getStepX() * 26, gy + 16, g[1] + sz * 34 - d.getStepZ() * 26, (g[0] + f[0]) / 2, gy + 18, (g[1] + f[1]) / 2);
                double ex = e[0] - g[0], ez = e[1] - g[1], n = Math.max(1, Math.hypot(ex, ez)); ex /= n; ez /= n;
                aim(l, p, a[2] + "_linea.png", m0[0] - ez * 70 - ex * 60, p.t.at(m0[0], m0[1]) + 60, m0[1] + ex * 70 - ez * 60, m0[0], p.t.at(m0[0], m0[1]) + 12, m0[1]);
                for (var q : u) if (!q.stands() && Math.hypot(q.x() - g[0], q.z() - g[1]) < L) { aim(l, p, a[2] + "_caida.png", q.x() + q.fx() * 14 - q.fz() * 24, q.g() + 52, q.z() + q.fz() * 14 + q.fx() * 24, q.x() + q.fx() * 14, q.g() + 2, q.z() + q.fz() * 14); break; }
            }
            case "calzada" -> { // conexion calzada : ¿hay algún escalón de más de medio bloque entre columnas vecinas de la calzada ya generada, o algo encima?
                Road r = p.access.of(Hito.s).road(); int bad = 0, on = 0, n = 0, green = 0, worn = 0; var b = new StringBuilder();
                for (int i = 0; i < r.n; i++) {
                    if (r.mode[i] != City.ROAD || !World.C.containsKey(com.fallencities.util.Memo.key((int) Math.round(r.x[i]) >> 4, (int) Math.round(r.z[i]) >> 4))) continue;
                    int x = Math.round(r.x[i]), z = Math.round(r.z[i]), y = r.h2[i] >> 1; n++;
                    boolean solid = l.getBlockState(new net.minecraft.core.BlockPos(x, y, z)).blocksMotion(), half = !l.getBlockState(new net.minecraft.core.BlockPos(x, y + 1, z)).isAir() && l.getBlockState(new net.minecraft.core.BlockPos(x, y + 1, z)).blocksMotion(), top = l.getBlockState(new net.minecraft.core.BlockPos(x, y + 2, z)).blocksMotion();
                    String c = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(l.getBlockState(new net.minecraft.core.BlockPos(x, y, z)).getBlock()).getPath();
                    if (c.equals("grass_block") || c.equals("dirt") || c.equals("sand")) {
                        // los rotos del firme gastado son a propósito: grava y tierra según el tipo de firme, y manchas con esta misma cuenta de CityGen
                        if (r.quality[i] >= 2 || r.quality[i] == 1 && com.fallencities.util.Noise.fbm(p.seed ^ 0xA5, x * .06, z * .06) > .56 && com.fallencities.util.Rand.at(p.seed ^ 0xB6, x, z) < .5) worn++;
                        else { green++; if (green < 6) b.append(" sin asfalto ").append(i).append('/').append(x).append(',').append(y).append(',').append(z); }
                    }
                    if (!solid || top) { bad++; if (bad < 8) b.append(' ').append(i).append('/').append(x).append(',').append(y).append(',').append(z).append(solid ? " tapada " + l.getBlockState(new net.minecraft.core.BlockPos(x, y + 2, z)).getBlock() : " hueca"); }
                    if (half != ((r.h2[i] & 1) != 0)) on++;
                }
                System.out.println("DEV calzada: " + n + " puntos, " + bad + " mal, " + on + " con algo encima o sin losa, " + worn + " rotos a proposito, " + green + " cubiertos de tierra" + b);
            }
            default -> System.out.println("DEV conexion: lista, plan, todas, mapa, gen, vistas, calzada");
        }
    }

    /** Desde el punto i, up bloques sobre la calzada, mirando a more por encima del punto j. */
    private static void eye(ServerLevel l, WorldPlan p, Road r, int i, int j, String out, double up, double more) throws Exception {
        double x = r.x[i] + .5, y = r.h2[i] / 2. + 1 + up, z = r.z[i] + .5, dx = r.x[j] + .5 - x, dy = r.h2[j] / 2. + 1 + more - y, dz = r.z[j] + .5 - z;
        World.shotAt(l, out, x, y, z, Math.toDegrees(Math.atan2(-dx, dz)), -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))), 80, p);
    }

    /** Todas las entradas de las estructuras a menos de R del origen. */
    private static List<com.fallencities.plan.Access.Way> ways(WorldPlan p, int R) {
        List<com.fallencities.plan.Access.Way> l0 = new ArrayList<>();
        for (Struct s : Struct.values()) if (s.place != null && s.odds() > 0) for (int i = -R / s.gap() - 1; i <= R / s.gap(); i++) for (int j = -R / s.gap() - 1; j <= R / s.gap(); j++) {
            var o = p.landmarks.at(s, i, j);
            if (o != null && Math.max(Math.abs(o.x), Math.abs(o.z)) <= R) l0.addAll(p.access.all(o));
        }
        for (int i = -R / p.dams.cell - 1; i <= R / p.dams.cell; i++) for (int j = -R / p.dams.cell - 1; j <= R / p.dams.cell; j++) { var d = p.dams.at(i, j); if (d != null && Math.max(Math.abs(d.x), Math.abs(d.z)) <= R) l0.addAll(p.access.all(d)); }
        for (int i = -R / p.spacing - 1; i <= R / p.spacing; i++) for (int j = -R / p.spacing - 1; j <= R / p.spacing; j++) { var c = p.plants.at(i, j); if (c != null && !c.giant && Math.max(Math.abs(c.x()), Math.abs(c.z())) <= R) l0.add(p.access.of(c)); }
        if (p.access.ofTokyo() != null) l0.add(p.access.ofTokyo());
        return l0;
    }

    /** La entrada, el camino y el enlace; g = la puerta. */
    private static void views(ServerLevel l, WorldPlan p, Road r, int[] g, String out) throws Exception {
        boolean back = Math.hypot(r.x[0] - g[0], r.z[0] - g[1]) > 3; int n = r.n - 1;
        eye(l, p, r, back ? Math.max(0, n - 34) : Math.min(n, 34), back ? n : 0, out + "_puerta.png", 3, 8);
        eye(l, p, r, n / 2, back ? n / 2 + Math.min(20, n / 2) : n / 2 - Math.min(20, n / 2), out + "_medio.png", 3, 2);
        int e = back ? 0 : n, q = back ? Math.min(n, 30) : Math.max(0, n - 30);
        eye(l, p, r, q, e, out + "_enlace.png", 3, 1); eye(l, p, r, q, e, out + "_enlace_alto.png", 24, 0);
        eye(l, p, r, back ? Math.max(0, n - 60) : Math.min(n, 60), back ? n : 0, out + "_puerta_alto.png", 34, 0);
    }

    private static final int[] SPANS = new int[5];

    /** ¿Cuelga de esa torre? */
    private static boolean at(PowerLine.Support s, double x, double z) { return Math.abs(s.x() - x) < 16 && Math.abs(s.z() - z) < 16; }

    private static PowerLine LINE;

    /** ¿Está generado el conector del que cuelga? */
    private static boolean hung(ServerLevel l, PowerLine.Wire q) {
        int x = (int) Math.round(q.x0()), y = (int) Math.round(q.y0()), z = (int) Math.round(q.z0());
        return World.C.containsKey(com.fallencities.util.Memo.key(x >> 4, z >> 4)) && l.getBlockState(new net.minecraft.core.BlockPos(x, y, z)).getBlock() instanceof com.fallencities.cable.ConnectorBlock;
    }

    private static void aim(ServerLevel l, WorldPlan p, String out, double x, double y, double z, double tx, double ty, double tz) throws Exception {
        double yaw = Math.atan2(x - tx, tz - z), pitch = Math.atan2(y - ty, Math.hypot(tx - x, tz - z));
        World.shotAt(l, out, x, y, z, Math.toDegrees(yaw), Math.toDegrees(pitch), 80, p);
        // el visor no dibuja cables: se añaden encima, sin tener en cuenta lo que los tape
        java.io.File f = new java.io.File(out); var im = javax.imageio.ImageIO.read(f); var g = im.createGraphics(); g.setColor(java.awt.Color.RED);
        double cy = Math.cos(yaw), sy = Math.sin(yaw), cp = Math.cos(pitch), sp = Math.sin(pitch), t = Math.tan(Math.toRadians(40)); int W = im.getWidth(), H = im.getHeight();
        for (PowerLine.Wire q : LINE.wires) if (hung(l, q)) { int[] old = null; for (int k = 0; k <= 16; k++) {
            double e = k / 16., a = q.x0() + (q.x1() - q.x0()) * e + .5 - x, b = q.y(e) + .5 - y, c = q.z0() + (q.z1() - q.z0()) * e + .5 - z;
            double d = -sy * cp * a - sp * b + cy * cp * c, h = -cy * a - sy * c, v = -sy * sp * a + cp * b + cy * sp * c;
            int[] n = d < 1 || d > 420 ? null : new int[]{(int) ((h / d / t * H / W + 1) * W / 2), (int) ((1 - v / d / t) * H / 2)};
            if (n != null && old != null) g.drawLine(old[0], old[1], n[0], n[1]);
            old = n;
        } }
        javax.imageio.ImageIO.write(im, "png", f);
    }

    /** Relieve, calzadas, recintos, torres y cables, vistos desde arriba. */
    static void map(WorldPlan p, String out, int cx, int cz, int S, int st) throws Exception {
        int N = S / st; var im = new java.awt.image.BufferedImage(N, N, 1); int x0 = cx - S / 2, z0 = cz - S / 2;
        for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) {
            int x = x0 + i * st, z = z0 + j * st; double h = p.t.at(x, z), sh = Math.max(.4, Math.min(1.25, .85 + (h - p.t.at(x + 12, z + 12)) * .05));
            int c = h < p.t.sea - 1 ? 0x3355aa : h > 130 ? 0xb0b0b0 : 0x6a9a50;
            im.setRGB(i, j, (int) Math.min(255, (c >> 16) * sh) << 16 | (int) Math.min(255, (c >> 8 & 255) * sh) << 8 | (int) Math.min(255, (c & 255) * sh));
        }
        var g = im.createGraphics(); double f = 1. / st; int step = 200;
        Set<Road> rs = new LinkedHashSet<>(); Set<Landmarks.Spot> sp = new LinkedHashSet<>(); Set<Grid.Line> ln = new LinkedHashSet<>(); Set<Quarry> qs = new LinkedHashSet<>();
        for (int x = x0; x <= x0 + S; x += step) for (int z = z0; z <= z0 + S; z += step) {
            rs.addAll(p.roadsNear(x, z, 120)); sp.addAll(p.landmarks.touching(x, z, 160)); ln.addAll(p.grid.near(x, z)); qs.addAll(p.quarries.near(x, z, 0));
            if (p.inCity(x, z, 0)) { g.setColor(new java.awt.Color(200, 60, 60, 120)); g.fillRect((int) ((x - x0 - step / 2) * f), (int) ((z - z0 - step / 2) * f), (int) (step * f), (int) (step * f)); }
        }
        for (Landmarks.Spot s : sp) { g.setColor(s.type.road() ? java.awt.Color.YELLOW : java.awt.Color.CYAN); g.drawRect((int) ((s.x0 - x0) * f), (int) ((s.z0 - z0) * f), (int) (s.sizeX() * f), (int) (s.sizeZ() * f)); g.drawString(s.type.key, (int) ((s.x0 - x0) * f), (int) ((s.z0 - z0) * f) - 2); if (s.type.road()) { int[] a = s.gate(); g.fillRect((int) ((a[0] - x0) * f) - 2, (int) ((a[1] - z0) * f) - 2, 5, 5); } }
        for (int i = Math.floorDiv(x0, p.dams.cell) - 1; i <= (x0 + S) / p.dams.cell + 1; i++) for (int j = Math.floorDiv(z0, p.dams.cell) - 1; j <= (z0 + S) / p.dams.cell + 1; j++) { var d = p.dams.built(i, j); if (d == null) continue; g.setColor(java.awt.Color.ORANGE); g.drawRect((int) ((d.x0 - x0) * f), (int) ((d.z0 - z0) * f), (int) ((d.x1 - d.x0) * f), (int) ((d.z1 - d.z0) * f)); g.drawString("represa", (int) ((d.x0 - x0) * f), (int) ((d.z0 - z0) * f) - 2); }
        for (int i = Math.floorDiv(x0, p.spacing) - 1; i <= (x0 + S) / p.spacing + 1; i++) for (int j = Math.floorDiv(z0, p.spacing) - 1; j <= (z0 + S) / p.spacing + 1; j++) { var c = p.plants.at(i, j); if (c == null) continue; g.setColor(java.awt.Color.ORANGE); g.drawRect((int) ((c.x0 - x0) * f), (int) ((c.z0 - z0) * f), (int) (c.size * f), (int) (c.size * f)); g.drawString("central", (int) ((c.x0 - x0) * f), (int) ((c.z0 - z0) * f) - 2); }
        var tk = p.tokyo(); if (tk != null) { g.setColor(java.awt.Color.WHITE); g.drawOval((int) ((tk.x - 350 - x0) * f), (int) ((tk.z - 350 - z0) * f), (int) (700 * f), (int) (700 * f)); g.drawString("tokio", (int) ((tk.x - x0) * f) - 10, (int) ((tk.z - z0) * f)); }
        for (Road r : rs) for (int i = 0; i < r.n; i += Math.max(1, st / 2)) { int w = Math.max(r.hw == Road.HW ? 3 : 2, (int) ((2 * r.hw + 1) * f)); g.setColor(r.mode[i] == City.BRIDGE ? java.awt.Color.MAGENTA : r.mode[i] == City.TUNNEL ? java.awt.Color.CYAN : r.hw == Road.HW ? java.awt.Color.BLACK : r.quality[i] < 2 ? new java.awt.Color(120, 20, 160) : new java.awt.Color(220, 120, 20)); g.fillRect((int) ((r.x[i] - x0) * f) - w / 2, (int) ((r.z[i] - z0) * f) - w / 2, w, w); }
        List<PowerLine> pl = new ArrayList<>(); for (Road r : rs) if (r.power != null) pl.add(r.power);
        for (Grid.Line o : ln) { var b = o.built(); if (b.power() != null) pl.add(b.power()); if (b.station() != null) { g.setColor(java.awt.Color.WHITE); g.fillRect((int) ((b.station().x0 - x0) * f), (int) ((b.station().z0 - z0) * f), Math.max(4, (int) (30 * f)), Math.max(4, (int) (30 * f))); } }
        for (PowerLine o : pl) { g.setColor(java.awt.Color.WHITE); for (PowerLine.Wire q : o.wires) g.drawLine((int) ((q.x0() - x0) * f), (int) ((q.z0() - z0) * f), (int) ((q.x1() - x0) * f), (int) ((q.z1() - z0) * f)); for (PowerLine.Support q : o.supports) { g.setColor(q.stands() ? java.awt.Color.WHITE : java.awt.Color.RED); g.fillRect((int) ((q.x() - x0) * f) - 1, (int) ((q.z() - z0) * f) - 1, 3, 3); if (q.state() == PowerLine.State.FALLEN) g.drawLine((int) ((q.x() - x0) * f), (int) ((q.z() - z0) * f), (int) ((q.x() + q.fx() * q.h() - x0) * f), (int) ((q.z() + q.fz() * q.h() - z0) * f)); } }
        javax.imageio.ImageIO.write(im, "png", new java.io.File(out));
    }

    /** Lo que se consulta al generar un chunk, sin dibujarlo. */
    private static void ask(WorldPlan p, int cx, int cz) {
        int x = cx * 16 + 8, z = cz * 16 + 8;
        p.cols(cx, cz); p.reserved(cx, cz);
        p.plants.touching(cx, cz); p.mastNear(x, z); p.convoyNear(x, z); p.quarries.near(x, z, 0); p.bunkers.near(x, z); p.dams.here(x, z);
        for (Grid.Line o : p.grid.near(x, z)) o.built();
        p.landmarks.touching(x, z, Landmarks.APRON + 12); p.farms.near(x, z, Farms.REACH);
    }
}
