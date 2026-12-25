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
            case "todas" -> { // conexion todas radio [mapa.png] : cómo acaba el acceso de cada estructura, y un mapa de la comarca
                int R = Integer.parseInt(a[2]); long t = System.nanoTime(); Map<String, Integer> n = new TreeMap<>(); List<com.fallencities.plan.Access.Way> l0 = new ArrayList<>(); double len = 0;
                for (Struct s : Struct.values()) if (s.place != null && s.odds() > 0) for (int i = -R / s.gap() - 1; i <= R / s.gap(); i++) for (int j = -R / s.gap() - 1; j <= R / s.gap(); j++) {
                    var o = p.landmarks.at(s, i, j); var q = o == null || Math.max(Math.abs(o.x), Math.abs(o.z)) > R ? null : p.access.of(o);
                    if (q == null) continue;
                    long u = System.nanoTime(); Road r = q.road(); u = (System.nanoTime() - u) / 1000000; l0.add(q);
                    int b = 0, tun = 0, sl = 0; if (r != null) { len += r.n; for (int k = 0; k < r.n; k++) { if (r.mode[k] == City.BRIDGE) b++; if (r.mode[k] == City.TUNNEL) tun++; if ((r.h2[k] & 1) != 0) sl++; } }
                    n.merge(r == null ? "sin" : q.end.startsWith("se") ? "se pierde" : q.end.contains("cruza") ? "se cruza" : q.end.substring(0, 5), 1, Integer::sum);
                    System.out.println("DEV   " + s + " " + o.x + " " + o.g + " " + o.z + ": " + q.end + ", " + (r == null ? 0 : r.n) + " bloques, puente " + b + ", tunel " + tun + ", escalones " + sl + ", " + u + " ms, espera " + q.wait + ", trazo " + q.work + ";" + q.why);
                }
                System.out.println("DEV todas " + n + ", trazo medio " + l0.stream().mapToLong(q -> q.work).average().orElse(0) + " ms, " + (int) len + " bloques en " + (System.nanoTime() - t) / 1000000 + " ms");
                if (a.length > 3) map(p, a[3], 0, 0, 2 * R, 16);
            }
            case "lineas" -> { // conexion lineas radio : cómo acaba la línea eléctrica de cada estructura
                int R = Integer.parseInt(a[2]); long t = System.nanoTime(); int n = 0, ok = 0;
                for (Grid.Line o : p.grid.around(0, 0, R)) {
                    if (o.out.spot() == null || Math.max(Math.abs(o.out.x()), Math.abs(o.out.z())) > R || p.landmarks.at(o.out.spot().type, o.out.spot().gx, o.out.spot().gz) != o.out.spot()) continue;
                    long u = System.nanoTime(); var b = o.built(); u = (System.nanoTime() - u) / 1000000; n++;
                    int[] q = new int[4]; double x = o.out.x(), z = o.out.z(), first = 0, gap = 0; if (b.power() != null) for (var s : b.power().supports) { q[s.state().ordinal()]++; double d = Math.hypot(s.x() - x, s.z() - z); if (first == 0) first = d; gap = Math.max(gap, d); x = s.x(); z = s.z(); }
                    if (b.end().startsWith("uni") || b.end().startsWith("sub")) ok++;
                    System.out.println("DEV   linea " + o.out.spot().type + " " + o.out.x() + " " + o.out.z() + ": " + o.xs().length + " bloques, torres (bien, torcidas, rotas, caidas) " + Arrays.toString(q) + ", cables " + (b.power() == null ? 0 : b.power().wires.size()) + ", primera a " + (int) first + ", hueco mayor " + (int) gap + ", " + b.end() + ", " + u + " ms");
                }
                System.out.println("DEV lineas " + ok + " de " + n + " llegan, " + (System.nanoTime() - t) / 1000000 + " ms");
            }
            case "mapa" -> { var s = Hito.s; map(p, a[2], s.x, s.z, Integer.parseInt(a[3]), Integer.parseInt(a[4])); } // conexion mapa salida lado paso
            case "gen" -> { // conexion gen : los chunks de alrededor del acceso de la estructura de «hito ir»
                Road r = p.access.of(Hito.s).road(); Set<Long> c = new LinkedHashSet<>(); long t = System.nanoTime();
                for (int i = 0; i < r.n; i += 12) for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) c.add(com.fallencities.util.Memo.key(((int) r.x[i] >> 4) + x, ((int) r.z[i] >> 4) + z));
                for (long k : c) { int x = com.fallencities.util.Memo.a(k), z = com.fallencities.util.Memo.b(k); World.C.put(k, l.getChunk(x, z)); }
                System.out.println("DEV acceso " + p.access.of(Hito.s).end + ": " + c.size() + " chunks en " + (System.nanoTime() - t) / 1000000 + " ms");
            }
            case "vistas" -> { // conexion vistas prefijo : la entrada, el camino y el enlace
                var w = p.access.of(Hito.s); Road r = w.road(); int[] g = Hito.s.gate(); boolean back = Math.hypot(r.x[0] - g[0], r.z[0] - g[1]) > 3; int n = r.n - 1;
                eye(l, p, r, back ? Math.max(0, n - 34) : Math.min(n, 34), back ? n : 0, a[2] + "_puerta.png", 3, 8);
                eye(l, p, r, n / 2, back ? n / 2 + Math.min(20, n / 2) : n / 2 - Math.min(20, n / 2), a[2] + "_medio.png", 3, 2);
                int e = back ? 0 : n, q = back ? Math.min(n, 30) : Math.max(0, n - 30);
                eye(l, p, r, q, e, a[2] + "_enlace.png", 3, 1); eye(l, p, r, q, e, a[2] + "_enlace_alto.png", 24, 0);
                eye(l, p, r, back ? Math.max(0, n - 60) : Math.min(n, 60), back ? n : 0, a[2] + "_puerta_alto.png", 34, 0);
            }
            case "calzada" -> { // conexion calzada : ¿hay algún escalón de más de medio bloque entre columnas vecinas de la calzada ya generada, o algo encima?
                Road r = p.access.of(Hito.s).road(); int bad = 0, on = 0, n = 0; var b = new StringBuilder();
                for (int i = 0; i < r.n; i++) {
                    if (r.mode[i] != City.ROAD) continue;
                    int x = Math.round(r.x[i]), z = Math.round(r.z[i]), y = r.h2[i] >> 1; n++;
                    boolean solid = l.getBlockState(new net.minecraft.core.BlockPos(x, y, z)).blocksMotion(), half = !l.getBlockState(new net.minecraft.core.BlockPos(x, y + 1, z)).isAir() && l.getBlockState(new net.minecraft.core.BlockPos(x, y + 1, z)).blocksMotion(), top = l.getBlockState(new net.minecraft.core.BlockPos(x, y + 2, z)).blocksMotion();
                    if (!solid || top) { bad++; if (bad < 8) b.append(' ').append(i).append('/').append(x).append(',').append(y).append(',').append(z).append(solid ? " tapada " + l.getBlockState(new net.minecraft.core.BlockPos(x, y + 2, z)).getBlock() : " hueca"); }
                    if (half != ((r.h2[i] & 1) != 0)) on++;
                }
                System.out.println("DEV calzada: " + n + " puntos, " + bad + " mal, " + on + " con algo encima o sin losa" + b);
            }
            default -> System.out.println("DEV conexion: lista, plan, todas, mapa, gen, vistas, calzada");
        }
    }

    /** Desde el punto i, up bloques sobre la calzada, mirando a more por encima del punto j. */
    private static void eye(ServerLevel l, WorldPlan p, Road r, int i, int j, String out, double up, double more) throws Exception {
        double x = r.x[i] + .5, y = r.h2[i] / 2. + 1 + up, z = r.z[i] + .5, dx = r.x[j] + .5 - x, dy = r.h2[j] / 2. + 1 + more - y, dz = r.z[j] + .5 - z;
        World.shotAt(l, out, x, y, z, Math.toDegrees(Math.atan2(-dx, dz)), -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))), 80, p);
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
