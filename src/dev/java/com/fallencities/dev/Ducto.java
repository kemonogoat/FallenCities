package com.fallencities.dev;

import com.fallencities.gen.PipeGen;
import com.fallencities.plan.Pipeline;
import com.fallencities.plan.WorldPlan;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** ducto prefijo [x z] [vistas]: la tubería más cercana, su plano desde arriba, sus puntos de interés, vistas de cada uno y huecos en lo generado. */
final class Ducto {
    static void run(MinecraftServer s, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        int x = a.length > 3 ? Integer.parseInt(a[2]) : 0, z = a.length > 3 ? Integer.parseInt(a[3]) : 0;
        boolean views = a[a.length - 1].equals("vistas");
        if (a[a.length - 1].equals("plantas")) { for (String o : p.pipes.report(x, z, 8000)) System.out.println("DEV planta " + o); return; }
        List<Pipeline.Line> found = new ArrayList<>();
        long t = System.nanoTime();
        List<Pipeline.Line> first = p.pipes.near(x, z);
        System.out.println("DEV ducto: primera zona (" + first.size() + " líneas) en " + (System.nanoTime() - t) / 1000000 + " ms");
        for (int q = 0; q <= 6 && found.isEmpty(); q++) for (int i = -q; i <= q; i++) for (int j = -q; j <= q; j++) if (Math.max(Math.abs(i), Math.abs(j)) == q) for (Pipeline.Line o : p.pipes.near(x + i * 1024, z + j * 1024)) if (!found.contains(o)) found.add(o);
        System.out.println("DEV ducto: " + found.size() + " líneas, red planeada en " + (System.nanoTime() - t) / 1000000 + " ms");
        if (found.isEmpty()) return;
        t = System.nanoTime();
        for (int i = 1; i <= 8; i++) p.pipes.near(x + i * 1024, z + 6 * 1024);
        System.out.println("DEV ducto: 8 zonas vecinas más en " + (System.nanoTime() - t) / 1000000 + " ms");
        Pipeline.Line line = found.get(0);
        for (Pipeline.Line o : found) if (o.stations.size() > line.stations.size()) line = o;
        int n = line.n, broken = -1, tunnel = -1, cross = -1, deep = 0, high = 0, inCity = 0, buried = 0, maxUp = 0;
        for (int i = 20; i < n - 20; i++) {
            int g = (int) Math.round(p.t.at(line.x[i], line.z[i]));
            if (line.broken[i] && broken < 0) broken = i + 4;
            if (line.road[i] && cross < 0) cross = i;
            if (g > line.y[i] + 2) { buried++; if (g - line.y[i] > deep) { deep = g - line.y[i]; } if (tunnel < 0 && g > line.y[i] + 8) tunnel = i; }
            if (line.y[i] - g > high) { high = line.y[i] - g; maxUp = i; }
            if (p.inCity(line.x[i], line.z[i], 0)) inCity++;
        }
        System.out.println("DEV ducto elegido: " + n + " bloques de " + line.x[0] + "," + line.y[0] + "," + line.z[0] + " a " + line.x[n - 1] + "," + line.y[n - 1] + "," + line.z[n - 1] + "; estaciones " + line.stations.size() + "; enterrados " + buried + " (hasta " + deep + "); más alto " + high + "; en ciudad " + inCity);
        map(p, line, new File(a[1] + "_plano.png"));
        if (!views) return;
        Map<String, Integer> spots = new LinkedHashMap<>();
        if (!line.stations.isEmpty()) spots.put("estacion", line.stations.get(0).i());
        if (broken >= 0) spots.put("rota", broken);
        if (tunnel >= 0) spots.put("tunel", tunnel);
        if (cross >= 0) spots.put("cruce", cross);
        spots.put("alto", maxUp);
        spots.put("extremo", 6);
        for (var e : spots.entrySet()) {
            int i = e.getValue(), px = line.x[i], py = line.y[i], pz = line.z[i];
            World.C.clear();
            PipeGen.NANOS.reset(); PipeGen.CHUNKS.reset();
            World.run(s, new String[]{"gen", "" + px, "" + pz, "5"});
            System.out.printf(Locale.ROOT, "DEV ducto %s en %d %d %d: %d chunks con tubería, %.2f ms cada uno%n", e.getKey(), px, py, pz, PipeGen.CHUNKS.sum(), PipeGen.NANOS.sum() / 1e6 / Math.max(1, PipeGen.CHUNKS.sum()));
            holes(l, line, px, pz);
            boolean ax = line.alongX(i);
            view(l, p, a[1] + "_" + e.getKey() + ".png", px + (ax ? -20 : 22), py + 14, pz + (ax ? 22 : -20), px, py, pz);
            if (e.getKey().equals("tunel")) { // desde dentro, por el lado ancho de la galería
                int ex = px + (ax ? 0 : 3), ez = pz + (ax ? 3 : 0);
                view(l, p, a[1] + "_dentro.png", ex, py + .6, ez, ax ? px + 12 : ex, py, ax ? ez : pz + 12);
            } else view(l, p, a[1] + "_" + e.getKey() + "_ojo.png", px + (ax ? -9 : 10), p.t.at(px, pz) + 3, pz + (ax ? 10 : -9), px, py, pz);
        }
        World.C.clear();
    }

    private static void view(ServerLevel l, WorldPlan p, String f, double x, double y, double z, double tx, double ty, double tz) throws Exception {
        double dx = tx - x, dz = tz - z;
        World.shotAt(l, f, x + .5, y, z + .5, Math.toDegrees(Math.atan2(-dx, dz)), Math.toDegrees(Math.atan2(y - ty, Math.hypot(dx, dz))), 75, p);
    }

    /** Puntos del eje, en lo generado, donde no hay tubo ni está reventado. */
    private static void holes(ServerLevel l, Pipeline.Line line, int px, int pz) {
        int bad = 0, all = 0, trees = 0;
        String where = "";
        for (int i = 0; i < line.n; i++) {
            if (Math.abs(line.x[i] - px) > 70 || Math.abs(line.z[i] - pz) > 70 || line.broken[i] || line.broken[Math.max(0, i - 1)] || line.broken[Math.min(line.n - 1, i + 1)]) continue;
            all++;
            boolean ax = line.alongX(i);
            for (int lat = -4; lat <= 4; lat++) for (int h = -1; h <= 4; h++) {
                var b = l.getBlockState(new BlockPos(line.x[i] + (ax ? 0 : lat), line.y[i] + h, line.z[i] + (ax ? lat : 0)));
                if (b.is(net.minecraft.tags.BlockTags.LOGS) || b.is(net.minecraft.tags.BlockTags.LEAVES)) trees++;
            }
            if (l.getBlockState(new BlockPos(line.x[i], line.y[i] + 1, line.z[i])).isAir()) { bad++; where = line.x[i] + " " + line.y[i] + " " + line.z[i]; }
        }
        System.out.println("DEV ducto huecos " + bad + " de " + all + " " + where + "; bloques de árbol junto a la tubería " + trees);
    }

    /** Plano: relieve y agua, ciudades en gris, la tubería en naranja, estaciones en amarillo, roturas en rojo y galerías en blanco. */
    private static void map(WorldPlan p, Pipeline.Line l, File f) throws Exception {
        int x0 = Integer.MAX_VALUE, z0 = x0, x1 = -x0, z1 = -x0, S = 8;
        for (int i = 0; i < l.n; i++) { x0 = Math.min(x0, l.x[i]); z0 = Math.min(z0, l.z[i]); x1 = Math.max(x1, l.x[i]); z1 = Math.max(z1, l.z[i]); }
        x0 -= 320; z0 -= 320; x1 += 320; z1 += 320;
        BufferedImage m = new BufferedImage((x1 - x0) / S, (z1 - z0) / S, BufferedImage.TYPE_INT_RGB);
        for (int j = 0; j < m.getHeight(); j++) for (int i = 0; i < m.getWidth(); i++) {
            int x = x0 + i * S, z = z0 + j * S, h = p.t.near(x, z), v = Math.max(0, Math.min(255, 70 + (h - p.t.sea) * 2));
            int c = h < p.t.sea - 1 ? 0x2a4a8a : v / 2 << 16 | v << 8 | v / 3;
            if (p.inCity(x, z, 0)) c = 0x909090;
            if (p.landmarks.near(x, z, 0)) c = 0x804080;
            m.setRGB(i, j, c);
        }
        var g = m.createGraphics();
        for (int i = 0; i < l.n; i++) {
            g.setColor(l.broken[i] ? java.awt.Color.RED : p.t.at(l.x[i], l.z[i]) > l.y[i] + 2 ? java.awt.Color.WHITE : java.awt.Color.ORANGE);
            g.fillRect((l.x[i] - x0) / S - 1, (l.z[i] - z0) / S - 1, 3, 3);
        }
        g.setColor(java.awt.Color.YELLOW);
        for (Pipeline.Station s : l.stations) g.fillRect((l.x[s.i()] - x0) / S - 4, (l.z[s.i()] - z0) / S - 4, 9, 9);
        g.dispose();
        ImageIO.write(m, "png", f);
    }
}
