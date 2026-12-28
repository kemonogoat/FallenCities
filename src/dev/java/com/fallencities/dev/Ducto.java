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

/**
 * ducto prefijo [x z] [vistas]: la tubería más cercana, su plano desde arriba, sus puntos de interés, vistas de cada uno y huecos en lo generado.
 * ducto prefijo x z red [zonas]: todas las tuberías de alrededor, sus medidas y un plano de cada una. ducto prefijo x z est [zonas]: vistas de estaciones
 * en llano, ladera y orilla, y cuánto terreno queda por encima de su solera.
 * ducto prefijo x z fin [zonas]: la entrada en una planta de cada clase, el cruce de agua más largo y una línea de lejos.
 * Sin servidor, con el terreno de vanilla (tools/suelto.sh): ductos semilla prefijo x z zonas, igual que «red».
 */
final class Ducto {
    static void run(MinecraftServer s, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        int x = a.length > 3 ? Integer.parseInt(a[2]) : 0, z = a.length > 3 ? Integer.parseInt(a[3]) : 0;
        if (a.length > 4 && (a[4].equals("red") || a[4].equals("est") || a[4].equals("fin"))) { net(s, l, p, a[1], x, z, a.length > 5 ? Integer.parseInt(a[5]) : 3, a[4]); return; }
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
            if (line.road(i) && cross < 0) cross = i;
            if (g > line.y(i) + 2) { buried++; if (g - line.y(i) > deep) { deep = g - line.y(i); } if (tunnel < 0 && g > line.y(i) + 8) tunnel = i; }
            if (line.y(i) - g > high) { high = line.y(i) - g; maxUp = i; }
            if (p.inCity(line.x[i], line.z[i], 0)) inCity++;
        }
        System.out.println("DEV ducto elegido: " + n + " bloques de " + line.x[0] + "," + line.y(0) + "," + line.z[0] + " a " + line.x[n - 1] + "," + line.y(n - 1) + "," + line.z[n - 1] + "; estaciones " + line.stations.size() + "; enterrados " + buried + " (hasta " + deep + "); más alto " + high + "; en ciudad " + inCity);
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
            int i = e.getValue(), px = line.x[i], py = line.y(i), pz = line.z[i];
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

    static void net(MinecraftServer s, ServerLevel l, WorldPlan p, String out, int x, int z, int q, String mode) throws Exception {
        List<Pipeline.Line> found = new ArrayList<>();
        long t = System.nanoTime();
        for (int i = -q; i <= q; i++) for (int j = -q; j <= q; j++) for (Pipeline.Line o : p.pipes.near(x + i * 1024, z + j * 1024)) if (!found.contains(o)) found.add(o);
        System.out.println("DEV red: " + found.size() + " líneas en " + (System.nanoTime() - t) / 1000000 + " ms");
        found.sort(Comparator.comparingInt((Pipeline.Line o) -> o.x[0]).thenComparingInt(o -> o.z[0]));
        int total = 0, wet = 0, worst = 0, k = 0;
        for (Pipeline.Line o : found) {
            int w = 0, run = 0, best = 0, turns = 0, wetTurns = 0, buried = 0, deep = 0, high = 0;
            for (int i = 0; i < o.n; i++) {
                int g = (int) Math.round(p.t.at(o.x[i], o.z[i]));
                boolean sea = g < p.t.sea - 1;
                if (sea) { w++; best = Math.max(best, ++run); } else run = 0;
                if (i > 0 && i < o.n - 1 && o.alongX(i) != o.alongX(i - 1)) { turns++; if (sea) wetTurns++; }
                if (g > o.y(i) + 2) { buried++; deep = Math.max(deep, g - o.y(i)); }
                if (!sea) high = Math.max(high, o.y(i) - g);
            }
            total += o.n; wet += w; worst = Math.max(worst, best);
            System.out.println("DEV red " + k + ": " + o.x[0] + "," + o.z[0] + " a " + o.x[o.n - 1] + "," + o.z[o.n - 1] + " largo " + o.n + ", agua " + w + " (seguidos " + best + "), codos " + turns + " (en agua " + wetTurns + "), enterrados " + buried + " (hasta " + deep + "), alto " + high + ", estaciones " + o.stations.size());
            if (mode.equals("red")) map(p, o, new File(out + "_plano" + k + ".png"));
            k++;
        }
        System.out.println("DEV red total: " + total + " bloques, " + wet + " sobre agua, peor tramo " + worst);
        if (mode.equals("fin")) ends(s, l, p, out, found);
        if (!mode.equals("est")) return;
        // estaciones: según el desnivel del suelo previsto bajo su recinto y si toca el agua
        String[] kind = {"llano", "ladera", "orilla"};
        Map<String, int[]> pick = new LinkedHashMap<>();
        Map<String, Pipeline.Line> of = new HashMap<>();
        int[] count = new int[3];
        for (Pipeline.Line o : found) for (Pipeline.Station st : o.stations) if (o.stands(st)) {
            int i = st.i(), lo = 999, hi = -999;
            boolean ax = o.alongX(i);
            for (int u = -10; u <= 10; u += 2) for (int lat = -8; lat <= 8; lat += 2) {
                int g = (int) Math.round(p.t.at(o.x[i] + (ax ? u : lat), o.z[i] + (ax ? lat : u)));
                lo = Math.min(lo, g); hi = Math.max(hi, g);
            }
            int c = lo < p.t.sea - 1 ? 2 : hi - lo >= 4 ? 1 : hi - lo <= 1 ? 0 : -1;
            if (c < 0) continue;
            count[c]++;
            int score = c == 1 ? hi - lo : c == 2 ? p.t.sea - lo : lo - hi;
            int[] old = pick.get(kind[c]);
            if (old == null || score > old[1]) { pick.put(kind[c], new int[]{i, score, st.g(), lo, hi}); of.put(kind[c], o); }
        }
        System.out.println("DEV red estaciones por tipo: llano " + count[0] + ", ladera " + count[1] + ", orilla " + count[2]);
        for (var e : pick.entrySet()) {
            Pipeline.Line o = of.get(e.getKey());
            int i = e.getValue()[0], g = e.getValue()[2], px = o.x[i], py = o.y(i), pz = o.z[i];
            World.C.clear();
            World.run(s, new String[]{"gen", "" + px, "" + pz, "4"});
            boolean ax = o.alongX(i);
            // terreno que asoma por encima de la solera justo alrededor del recinto, y esquinas sin nada debajo
            int above = 0, most = 0, cells = 0;
            for (int u = -9; u <= 9; u++) for (int lat = -7; lat <= 7; lat++) {
                if (Math.abs(u) != 9 && Math.abs(lat) != 7 || !ax && false) continue;
                if (Math.abs(lat) <= 4 && Math.abs(u) == 9) continue; // por ahí entra y sale la tubería
                int bx = px + (ax ? u : lat), bz = pz + (ax ? lat : u), h = 0;
                for (int y = g + 1; y <= g + 12; y++) if (com.fallencities.gen.PipeGen.soil(l.getBlockState(new BlockPos(bx, y, bz)))) h = y - g;
                cells++;
                if (h > 1) { above++; most = Math.max(most, h); }
            }
            System.out.println("DEV estación " + e.getKey() + " en " + px + " " + g + " " + pz + " (tubo " + py + ", suelo previsto " + e.getValue()[3] + ".." + e.getValue()[4] + "): borde con terreno más de 1 por encima " + above + "/" + cells + " (hasta " + most + ")");
            // sin arbolado alrededor, que si no tapa la vista (solo en el mundo de prueba)
            for (int u = -34; u <= 34; u++) for (int v = -34; v <= 34; v++) for (int y = g - 6; y <= g + 32; y++) {
                BlockPos at = new BlockPos(px + u, y, pz + v);
                var b = l.getBlockState(at);
                if (b.is(net.minecraft.tags.BlockTags.LOGS) || b.is(net.minecraft.tags.BlockTags.LEAVES)) l.setBlock(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2 | 16);
            }
            view(l, p, out + "_" + e.getKey() + ".png", px + (ax ? -18 : 20), g + 18, pz + (ax ? 20 : -18), px, g + 1, pz);
            view(l, p, out + "_" + e.getKey() + "_otro.png", px + (ax ? 18 : -20), g + 10, pz + (ax ? -20 : 18), px, g, pz);
            view(l, p, out + "_" + e.getKey() + "_lado.png", px + (ax ? 3 : 24), g + 5, pz + (ax ? 24 : 3), px, g + 1, pz);
        }
        World.C.clear();
    }

    private static void ends(MinecraftServer s, ServerLevel l, WorldPlan p, String out, List<Pipeline.Line> found) throws Exception {
        Set<String> seen = new HashSet<>();
        for (Pipeline.Line o : found) for (int e = 0; e < 2; e++) {
            int in = e == 0 ? o.in0 : o.in1, i = e == 0 ? 0 : o.n - 1, k = e == 0 ? 6 : o.n - 7;
            String kind = in == 0 ? "refineria" : in == 11 ? "depuradora" : in == 13 ? "gigante" : "central";
            if (!seen.add(kind)) continue;
            World.C.clear();
            World.run(s, new String[]{"gen", "" + o.x[i], "" + o.z[i], "5"});
            int dx = Integer.signum(o.x[k] - o.x[i]), dz = Integer.signum(o.z[k] - o.z[i]), px = o.x[i], pz = o.z[i], y = o.y(i);
            System.out.println("DEV fin " + kind + " en " + px + " " + y + " " + pz + " hacia " + dx + "," + dz + ", " + in + " dentro");
            // planta de los bloques a la altura del eje: a los lados del tubo (de -9 a 9), del tanque (izquierda) hacia fuera
            for (int lat = -9; lat <= 9; lat++) {
                StringBuilder b = new StringBuilder();
                for (int u = in == 0 ? -34 : -6; u <= 8; u++) { var t = l.getBlockState(new BlockPos(px + dx * u - dz * lat, y, pz + dz * u + dx * lat)); String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(t.getBlock()).getPath(); b.append(t.isAir() ? "." : n.contains("copper") ? "c" : n.contains("iron") ? "i" : n.substring(0, 1).toUpperCase(Locale.ROOT)); }
                System.out.println("DEV corte " + b);
            }
            for (int side = -1; side <= 1; side += 2) view(l, p, out + "_" + kind + (side < 0 ? "" : "_otro") + ".png", px + dx * 13 - dz * 13 * side, y + 7, pz + dz * 13 + dx * 13 * side, px - dx * 2, y, pz - dz * 2);
            view(l, p, out + "_" + kind + "_lejos.png", px + dx * 34 - dz * 26, y + 24, pz + dz * 34 + dx * 26, px, y, pz);
        }
        Pipeline.Line wet = null, dry = null;
        int at = 0, best = 0, mid = 0, far = 0;
        for (Pipeline.Line o : found) for (int i = 0, run = 0, land = 0; i < o.n; i++) {
            boolean sea = p.t.at(o.x[i], o.z[i]) < p.t.sea - 1, turn = i > 0 && i < o.n - 1 && o.alongX(i) != o.alongX(i - 1);
            run = sea ? run + 1 : 0; land = sea || turn ? 0 : land + 1;
            if (run > best) { best = run; at = i - run / 2; wet = o; }
            if (land > far) { far = land; mid = i - land / 2; dry = o; }
        }
        for (int k = 0; k < 2; k++) {
            Pipeline.Line o = k == 0 ? wet : dry;
            if (o == null) continue;
            int i = k == 0 ? at : mid, px = o.x[i], pz = o.z[i], y = o.y(i);
            boolean ax = o.alongX(i);
            World.C.clear();
            World.run(s, new String[]{"gen", "" + px, "" + pz, "9"});
            System.out.println("DEV " + (k == 0 ? "cruce de " + best : "recta de " + far) + " en " + px + " " + y + " " + pz);
            view(l, p, out + (k == 0 ? "_agua.png" : "_lejos.png"), px + (ax ? -70 : 80), y + 45, pz + (ax ? 80 : -70), px, y, pz);
            view(l, p, out + (k == 0 ? "_agua_bajo.png" : "_lejos_bajo.png"), px + (ax ? -40 : 22), y + 8, pz + (ax ? 22 : -40), px + (ax ? 20 : 0), y, pz + (ax ? 0 : 20));
        }
        int crossed = 0;
        for (Pipeline.Line o : found) for (int i = 8; i < o.n - 8 && crossed < 2; i++) {
            if (!o.road(i) || o.road(i - 1)) continue;
            int px = o.x[i + 7], pz = o.z[i + 7], y = o.y(i + 7);
            if (p.railsNear(px, pz, 8).isEmpty()) continue;
            boolean ax = o.alongX(i);
            World.C.clear();
            World.run(s, new String[]{"gen", "" + px, "" + pz, "6"});
            BlockPos track = null;
            for (int u = -8; u <= 8 && track == null; u++) for (int h = -40; h <= 40 && track == null; h++) {
                BlockPos q = new BlockPos(px + (ax ? u : 0), y + h, pz + (ax ? 0 : u));
                if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(l.getBlockState(q).getBlock()).getPath().contains("track")) track = q;
            }
            System.out.println("DEV cruce de vía en " + px + " " + y + " " + pz + ", vía en " + track);
            view(l, p, out + "_via" + crossed + ".png", px + (ax ? -24 : 26), y + 12, pz + (ax ? 26 : -24), px, y - 3, pz);
            view(l, p, out + "_via" + crossed++ + "_bajo.png", px + (ax ? 6 : 34), y - 2, pz + (ax ? 34 : 6), px, y - 2, pz);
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
                var b = l.getBlockState(new BlockPos(line.x[i] + (ax ? 0 : lat), line.y(i) + h, line.z[i] + (ax ? lat : 0)));
                if (b.is(net.minecraft.tags.BlockTags.LOGS) || b.is(net.minecraft.tags.BlockTags.LEAVES)) trees++;
            }
            if (l.getBlockState(new BlockPos(line.x[i], line.y(i) + 1, line.z[i])).isAir()) { bad++; where = line.x[i] + " " + line.y(i) + " " + line.z[i]; }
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
            g.setColor(l.broken[i] ? java.awt.Color.RED : p.t.at(l.x[i], l.z[i]) > l.y(i) + 2 ? java.awt.Color.WHITE : java.awt.Color.ORANGE);
            g.fillRect((l.x[i] - x0) / S - 1, (l.z[i] - z0) / S - 1, 3, 3);
        }
        g.setColor(java.awt.Color.YELLOW);
        for (Pipeline.Station s : l.stations) g.fillRect((l.x[s.i()] - x0) / S - 4, (l.z[s.i()] - z0) / S - 4, 9, 9);
        g.dispose();
        ImageIO.write(m, "png", f);
    }
}
