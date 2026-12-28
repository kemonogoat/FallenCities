package com.fallencities.dev;

import com.fallencities.plan.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Órdenes sobre el mundo real: plano, generación con tiempos y vistas. */
final class World {
    static final Map<Long, LevelChunk> C = new HashMap<>();
    /** Lo que `gen` pidió al servidor que guardara: { chunk x, chunk z, radio }. */
    private static final List<int[]> HELD = new ArrayList<>();
    static City city;
    static Rail rail;

    /** Coordenada absoluta, o relativa al centro de la ciudad con c+N / c-N. */
    static int co(String s, int c) { return s.startsWith("c") ? c + (s.length() > 1 ? Integer.parseInt(s.substring(1).replace("+", "")) : 0) : Integer.parseInt(s); }

    static void run(MinecraftServer s, String[] a) throws Exception {
        ServerLevel l = s.overworld();
        WorldPlan p = WorldPlan.of(l);
        switch (a[0]) {
            case "hondo" -> Hondo.run(s, a); // pruebas del subsuelo, ver Hondo
            case "ducto" -> Ducto.run(s, l, p, a); // ducto prefijo [x z] [vistas] : la tubería más cercana
            case "conexion" -> Conexion.run(s, l, p, a);
            case "alba" -> Alba.run(s, l, p, a);
            case "town" -> { Site b = null; int k = Integer.parseInt(a[1]); for (int i = -3; i <= 3 && k >= 0; i++) for (int j = -3; j <= 3 && k >= 0; j++) { Site q = p.siteAt(i, j); if (q != null && !q.mega() && k-- == 0) b = q; } run(s, new String[]{"city", "" + b.cx(), "" + b.cz()}); }
            case "big" -> { // la mayor ciudad de las celdas cercanas (opcional: clima)
                Site b = null;
                for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) { Site q = p.siteAt(i, j); if (q != null && (b == null || q.R() > b.R()) && (a.length < 2 || p.cityAt(q).theme.name().equals(a[1]))) b = q; }
                run(s, new String[]{"city", "" + b.cx(), "" + b.cz()});
            }
            case "todo" -> { // todo [segundos] [propios]: construye todos los edificios de las ciudades cercanas y de sus carreteras
                long fin = System.currentTimeMillis() + 1000L * (a.length > 1 ? Integer.parseInt(a[1]) : 60);
                boolean own = a.length > 2;
                var bad = new java.util.concurrent.ConcurrentHashMap<String, Integer>(); var done = new java.util.concurrent.ConcurrentHashMap<String, Integer>();
                int cities = 0;
                for (int i = -6; i <= 6; i++) for (int j = -6; j <= 6; j++) {
                    Site q = p.siteAt(i, j);
                    if (q == null || System.currentTimeMillis() > fin) continue;
                    cities++;
                    City c = p.cityAt(q);
                    List<Lot> all = new java.util.ArrayList<>(c.lots);
                    for (var r : p.roadsNear(q.cx(), q.cz(), 64)) all.addAll(r.lots);
                    all.parallelStream().filter(o -> !o.empty() && (!own || !o.type.startsWith("pack:"))).forEach(o -> {
                        if (System.currentTimeMillis() > fin) return;
                        var v = o.vox(); done.merge(o.type, 1, Integer::sum);
                        if (v.sy <= 1) bad.merge(o.type, 1, Integer::sum);
                    });
                }
                System.out.println("DEV todo: " + cities + " ciudades, " + done.values().stream().mapToInt(x -> x).sum() + " edificios de " + done.size() + " tipos; fallos " + bad + "; propios " + new TreeMap<>(done).headMap("pack:") );
            }
            case "variedad" -> { // variedad [n]: en las n primeras metrópolis, edificios distintos, copias y distancia entre ellas
                int max = a.length > 1 ? Integer.parseInt(a[1]) : 4;
                for (int i = -6; i <= 6; i++) for (int j = -6; j <= 6; j++) {
                    Site q = p.siteAt(i, j);
                    if (q == null || !q.mega() || max <= 0) continue;
                    max--;
                    long t = System.nanoTime();
                    City c = p.cityAt(q);
                    t = System.nanoTime() - t;
                    Map<String, List<Lot>> by = new TreeMap<>(); Map<String, Integer> own = new TreeMap<>();
                    int parks = 0, all = 0, tall = 0;
                    for (Lot o : c.lots) {
                        if (o.empty()) continue;
                        var it = o.type.startsWith("pack:") ? com.fallencities.build.Pack.items().get(o.type.substring(5)) : null;
                        if (it != null && it.use("park") > 0) { parks++; continue; }
                        all++;
                        if (it == null) own.merge(o.type, 1, Integer::sum); else { by.computeIfAbsent(o.type, k -> new java.util.ArrayList<>()).add(o); if (it.h() - it.g() > 75) tall++; }
                    }
                    double min = 1e9, sum = 0; int copies = 0, near = 0, pairs = 0; String who = "";
                    for (var e : by.values()) { copies += e.size() - 1; for (int u = 0; u < e.size(); u++) for (int v = 0; v < u; v++) { double d = Math.hypot(e.get(u).x0 - e.get(v).x0, e.get(u).z0 - e.get(v).z0); pairs++; sum += d; if (d < 150) near++; if (d < min) { min = d; who = e.get(u).type; } } }
                    System.out.printf("DEV variedad %s R%d: %d edificios + %d parques; importados %d de %d modelos (%d copias, la mas cercana a %.0f %s, media %.0f, %d pares a menos de 150; el que mas sale, %d veces); torres %d; propios %d %s; plan %d ms%n", c.name, q.R(), all, parks, copies + by.size(), by.size(), copies, pairs == 0 ? 0 : min, who, pairs == 0 ? 0 : sum / pairs, near, by.values().stream().mapToInt(List::size).max().orElse(0), tall, own.values().stream().mapToInt(x -> x).sum(), own, t / 1000000);
                }
                System.gc();
                System.out.println("DEV memoria usada " + (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory() >> 20) + " MB");
            }
            case "sitios" -> { // sitios [n] [max]: reparto de metrópolis y pueblos, y cuánto se llena cada metrópolis según lo rugoso del sitio
                int n = a.length > 1 ? Integer.parseInt(a[1]) : 6, max = a.length > 2 ? Integer.parseInt(a[2]) : 20, mega = 0, town = 0, none = 0;
                var sc = com.fallencities.plan.WorldPlan.class.getDeclaredMethod("score", int.class, int.class, int.class); sc.setAccessible(true);
                List<String> out = new java.util.ArrayList<>();
                for (int i = -n; i <= n; i++) for (int j = -n; j <= n; j++) {
                    Site q = p.siteAt(i, j);
                    if (q == null) { none++; continue; }
                    if (!q.mega()) { town++; continue; }
                    mega++;
                    if (max-- <= 0) continue;
                    City c = p.cityAt(q); long area = 0; double in = 0;
                    for (Lot o : c.lots) area += (o.x1 - o.x0 + 1L) * (o.z1 - o.z0 + 1L);
                    out.add(String.format("%.1f:%d%%(R%d,%d)", (double) sc.invoke(p, q.cx(), q.cz(), q.R()), Math.round(area * 100 / (Math.PI * q.R() * q.R())), q.R(), c.lots.size()));
                }
                java.util.Collections.sort(out, java.util.Comparator.comparingDouble(o -> Double.parseDouble(o.substring(0, o.indexOf(':')).replace(',', '.'))));
                System.out.println("DEV sitios: metropolis " + mega + " pueblos " + town + " vacias " + none + " | " + String.join(" ", out));
            }
            case "city" -> { // city x z : elige la más cercana
                long t = System.nanoTime();
                Site q = p.nearest(Integer.parseInt(a[1]), Integer.parseInt(a[2]), 5);
                System.out.println("DEV sitio " + q + " en " + (System.nanoTime() - t) / 1000000 + " ms");
                if (q == null) return;
                city = p.cityAt(q);
                Map<String, Integer> n = new TreeMap<>();
                for (Lot o : city.lots) n.merge(o.type, 1, Integer::sum);
                System.out.println("DEV " + city.name + " " + city.theme + " y=" + city.surf(city.cx, city.cz) + " " + n);
                System.out.println("DEV metro " + city.metro.size() + " viaducto " + (city.viaduct != null) + " objetos " + city.props.size());
                for (Metro m : city.metro) System.out.println("DEV linea x=" + m.alongX + " eje=" + m.line + " y=" + m.y + " " + m.stations);
                Cable c = p.cableNear(city.cx, city.cz);
                if (c != null) System.out.println("DEV cable " + Arrays.toString(c.p[0]) + " -> " + Arrays.toString(c.p[c.p.length - 1]));
            }
            case "map" -> { // map salida x z lado paso
                int cx = co(a[2], city == null ? 0 : city.cx), cz = co(a[3], city == null ? 0 : city.cz), S = Integer.parseInt(a[4]), st = Integer.parseInt(a[5]), N = S / st;
                BufferedImage im = new BufferedImage(N, N, BufferedImage.TYPE_INT_RGB);
                Map<Long, Cols> cc = new HashMap<>();
                for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) {
                    int x = cx - S / 2 + i * st, z = cz - S / 2 + j * st;
                    Cols q = cc.computeIfAbsent(com.fallencities.util.Memo.key(x >> 4, z >> 4), k -> p.cols(x >> 4, z >> 4));
                    int k = q.i(x, z), kd = q.kind[k];
                    double h = p.t.at(x, z), sh = Math.max(.35, Math.min(1.25, .75 + (h - p.t.at(x + 8, z + 8)) * .05));
                    int col = h < p.t.sea - 1 ? 0x3355aa : h > 130 ? 0xb0b0b0 : 0x6a9a50;
                    if (kd == Cols.LOT) { String ty = ((Lot) q.ref[k]).type; col = ty.equals("house") || ty.equals("cabin") ? 0xd9a066 : ty.equals("shop") ? 0xcc6655 : ty.equals("green") ? 0x88cc66 : List.of("office", "flats", "hotel", "office_hurt", "office_cut", "skeleton", "leaning").contains(ty) ? 0x7777dd : 0xeedd44; if (x == ((Lot) q.ref[k]).x0 || z == ((Lot) q.ref[k]).z0) col = 0x222222; }
                    else if (kd != 0) col = switch (kd) { case Cols.GREEN -> 0x44aa44; case Cols.LAWN -> 0x22ee44; case Cols.WALK -> 0xbbbbbb; case Cols.BRIDGE -> 0xff44ff; case Cols.TUNNEL -> 0x00ffff; case Cols.RAIL -> 0xff3020; case Cols.TRESTLE -> 0xffaa00; case Cols.ROAD -> new int[]{0x202020, 0x404040, 0x8a7a60, 0xa07040, 0xc09060}[q.aux[k] >> 20]; default -> 0x333333; };
                    int r = (int) Math.min(255, (col >> 16 & 255) * sh), g = (int) Math.min(255, (col >> 8 & 255) * sh), b = (int) Math.min(255, (col & 255) * sh);
                    im.setRGB(i, j, r << 16 | g << 8 | b);
                }
                ImageIO.write(im, "png", new File(a[1]));
            }
            case "wmap" -> { // wmap salida lado [x z] : relieve, ciudades, carreteras y puentes gigantes
                int S = Integer.parseInt(a[2]), st = 32, N = S / st, q = 3, ox = a.length > 4 ? Integer.parseInt(a[3]) : 0, oz = a.length > 4 ? Integer.parseInt(a[4]) : 0;
                BufferedImage im = new BufferedImage(N * q, N * q, BufferedImage.TYPE_INT_RGB);
                for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) {
                    int h = p.t.near(ox - S / 2 + i * st, oz - S / 2 + j * st), v = Math.max(0, Math.min(255, 60 + (h - 60) * 2));
                    int c = h < p.t.sea - 1 ? 0x3355aa : (v / 2 << 16) + (Math.min(255, 90 + v / 2) << 8) + v / 2;
                    for (int k = 0; k < q * q; k++) im.setRGB(i * q + k % q, j * q + k / q, c);
                }
                var gr = im.createGraphics(); double f = q / (double) st;
                Set<Road> rs = new HashSet<>();
                double mx = S / 2 - ox, mz = S / 2 - oz;
                for (int gx = Math.floorDiv(ox - S / 2, p.spacing); gx <= Math.floorDiv(ox + S / 2, p.spacing); gx++) for (int gz = Math.floorDiv(oz - S / 2, p.spacing); gz <= Math.floorDiv(oz + S / 2, p.spacing); gz++) {
                    Site o = p.siteAt(gx, gz); if (o == null) continue;
                    gr.setColor(java.awt.Color.RED); int r = (int) (o.R() * f);
                    gr.drawOval((int) ((o.cx() + mx) * f) - r, (int) ((o.cz() + mz) * f) - r, 2 * r, 2 * r);
                    rs.addAll(p.roadsNear(o.cx(), o.cz(), 0));
                }
                for (Road r : rs) for (int i = 0; i < r.n; i += 4) { gr.setColor(r.mode[i] == City.BRIDGE ? java.awt.Color.MAGENTA : r.mode[i] == City.TUNNEL ? java.awt.Color.CYAN : r.quality[i] < 2 ? java.awt.Color.BLACK : java.awt.Color.ORANGE); gr.fillRect((int) ((r.x[i] + mx) * f) - 1, (int) ((r.z[i] + mz) * f) - 1, 3, 3); }
                for (int gx = Math.floorDiv(ox - S / 2, p.spacing); gx <= Math.floorDiv(ox + S / 2, p.spacing); gx++) for (int gz = Math.floorDiv(oz - S / 2, p.spacing); gz <= Math.floorDiv(oz + S / 2, p.spacing); gz++) for (int d = 0; d < 2; d++) {
                    var g = p.landmarks.at(com.fallencities.Struct.GOLDEN_GATE, gx * 3 + d, gz); if (g == null) continue;
                    gr.setColor(java.awt.Color.YELLOW); gr.fillRect((int) ((g.x0 + mx) * f) - 2, (int) ((g.z0 + mz) * f) - 2, (int) (g.sizeX() * f) + 4, (int) (g.sizeZ() * f) + 4);
                }
                ImageIO.write(im, "png", new File(a[1]));
            }
            case "gen" -> { // gen x z radio(chunks)
                int cx = co(a[1], city == null ? 0 : city.cx) >> 4, cz = co(a[2], city == null ? 0 : city.cz) >> 4, r = Integer.parseInt(a[3]), n = 0;
                long t = System.nanoTime();
                l.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.START, new net.minecraft.world.level.ChunkPos(cx, cz), r + 1, net.minecraft.util.Unit.INSTANCE);
                HELD.add(new int[]{cx, cz, r + 1});
                for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) { C.put(com.fallencities.util.Memo.key(cx + x, cz + z), l.getChunk(cx + x, cz + z)); n++; }
                long d = (System.nanoTime() - t) / 1000000;
                long q = Math.max(1, com.fallencities.gen.CityGen.CHUNKS.sumThenReset());
                System.out.println("DEV propio: " + q + " chunks, " + com.fallencities.gen.CityGen.NANOS.sumThenReset() / 1000000.0 / q + " ms cada uno (con esperas entre hilos); edificios construidos " + Lot.BUILT.sumThenReset() + " en " + Lot.NANOS.sumThenReset() / 1000000 + " ms; por pasos (plan, calles, metro, afueras, teleferico, vias) " + java.util.stream.IntStream.range(0, 6).mapToObj(o -> com.fallencities.gen.CityGen.STEP.getAndSet(o, 0) / 1000000 + "").toList() + " ms");
                Map<String, Integer> st = new TreeMap<>();
                for (LevelChunk c : C.values()) for (var e : c.getAllStarts().entrySet()) if (e.getValue().isValid()) st.merge(l.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getKey(e.getKey()) + (p.reserved(c.getPos().x, c.getPos().z) ? " EN CIUDAD" : ""), 1, Integer::sum);
                System.out.println("DEV estructuras " + st);
                System.out.println("DEV " + n + " chunks en " + d + " ms = " + d / n + " ms/chunk; memoria " + (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1048576 + " MB");
            }
            case "apoyo" -> Apoyo.run(l, p, C.values(), a.length > 1); // apoyo [detalle] : cuenta en lo generado bloques sin apoyo, sobre losas, mal unidos y escalones
            case "olvida" -> {
                C.clear();
                for (int[] h : HELD) l.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.START, new net.minecraft.world.level.ChunkPos(h[0], h[1]), h[2], net.minecraft.util.Unit.INSTANCE);
                HELD.clear();
            }
            case "rend" -> Rend.run(s, l, a); // rend ... : ticks, vuelo y muestreo, ver Rend
            case "clima" -> Clima.run(l, p, city, C.values(), a); // clima [no|si] : apaga o enciende la arena y la nieve; sin nada, bloques sin apoyo, calles y puertas a las que se llega, y tiempo
            case "pisa" -> Pisa.run(l, p, city, a); // pisa salida apoyo MODELO ESTADO [k] | torre MODELO | pilar i : pone una vía ajena sobre una torre nuestra y mira si se retira entera
            case "paso" -> Paso.run(p, city, a); // paso [salida.png] : calles por las que puede pasar un coche entre los objetos
            case "tuneles" -> Tunel.run(l, p, city, a); // tuneles [n] [salida k] : túneles de carretera que no siguen bien su camino, y vistas de uno
            case "columnas" -> { // columnas [n] : tiempo de procesador de consultar el plano de n x n chunks del centro, ya planeado todo
                int n = a.length > 1 ? Integer.parseInt(a[1]) : 24, cx = city.cx >> 4, cz = city.cz >> 4;
                var cpu = java.lang.management.ManagementFactory.getThreadMXBean();
                long best = Long.MAX_VALUE;
                for (int k = 0; k < 4; k++) { long t = cpu.getCurrentThreadCpuTime(); for (int i = 0; i < n * n; i++) p.cols(cx - n / 2 + i % n, cz - n / 2 + i / n); best = Math.min(best, cpu.getCurrentThreadCpuTime() - t); }
                System.out.printf("DEV columnas: %.3f ms por chunk%n", best / 1e6 / (n * n));
            }
            case "codo", "cuesta" -> { // codo|cuesta salida k : k-ésimo codo en curva de la ciudad, o k-ésima calle con más desnivel
                java.util.function.Function<String, byte[][]> f = o -> { try { var q = City.class.getDeclaredField(o); q.setAccessible(true); return (byte[][]) q.get(city); } catch (Exception e) { throw new RuntimeException(e); } };
                byte[][] b = f.apply("bend"), v = f.apply("v"), h = f.apply("h");
                List<int[]> at = new ArrayList<>(); int turns = 0;
                for (int i = 0; i < b.length; i++) for (int j = 0; j < b[0].length; j++) {
                    int x = city.centerX(i), z = city.centerZ(j), y = city.nodeY(i, j);
                    if (b[i][j] != 0) { turns++; if (a[0].equals("codo")) at.add(new int[]{0, x, z, y, 0}); }
                    if (a[0].equals("codo")) continue;
                    if (j < v[i].length && v[i][j] == City.ROAD) at.add(new int[]{Math.abs(city.nodeY(i, j + 1) - y), x, (z + city.centerZ(j + 1)) / 2, (y + city.nodeY(i, j + 1)) / 2, 0});
                    if (i < h.length && h[i][j] == City.ROAD) at.add(new int[]{Math.abs(city.nodeY(i + 1, j) - y), (x + city.centerX(i + 1)) / 2, z, (y + city.nodeY(i + 1, j)) / 2, 1});
                }
                at.sort(Comparator.comparingInt(o -> -o[0]));
                int[] o = at.get(Integer.parseInt(a[2]) % at.size());
                System.out.println("DEV " + a[0] + " " + Arrays.toString(o) + " codos " + turns);
                run(s, new String[]{"gen", "" + o[1], "" + o[2], "3"});
                if (a[0].equals("codo")) shotAt(l, a[1], o[1] - 15.5, o[3] + 26, o[2] - 15.5, -45, 48, 70, p);
                else if (o[4] == 0) shotAt(l, a[1], o[1] - 2.5, o[3] + 7, o[2] - 26, 0, 14, 75, p); else shotAt(l, a[1], o[1] - 26, o[3] + 7, o[2] + 2.5, -90, 14, 75, p);
                String eye = a[1].replace(".png", "_ojo.png"); // lo mismo a la altura de los ojos, desde la acera
                java.util.function.BiFunction<Integer, Integer, Integer> top = (x, z) -> { int y = o[3] + 6; while (y > o[3] - 8 && l.getBlockState(new BlockPos(x, y, z)).isAir()) y--; return y; };
                if (a[0].equals("codo")) shotAt(l, eye, o[1] - 13, o[3] + 2.8, o[2] - 13, -45, 6, 85, p);
                else if (o[4] == 0) shotAt(l, eye, o[1] + .5, top.apply(o[1], o[2] - 16) + 2.7, o[2] - 16, 0, 4, 80, p); else shotAt(l, eye, o[1] - 16, top.apply(o[1] - 16, o[2]) + 2.7, o[2] + .5, -90, 4, 80, p);
            }
            case "objeto" -> { // objeto salida tipo k : el k-ésimo objeto de ese tipo desde el centro, a la altura de los ojos
                List<Prop> q = city.props.stream().filter(o -> o.type().equals(a[2])).sorted(Comparator.comparingDouble(o -> Math.hypot(o.x() - city.cx, o.z() - city.cz))).toList();
                Prop o = q.get(Integer.parseInt(a[3]) % q.size());
                System.out.println("DEV objeto " + o + " de " + q.size());
                run(s, new String[]{"gen", "" + o.x(), "" + o.z(), "2"});
                double sx = o.dir().getStepX(), sz = o.dir().getStepZ(); // desde la calzada, en diagonal
                double ex = o.x() + .5 + sx * 5 + sz * 5, ez = o.z() + .5 + sz * 5 + sx * 5;
                shotAt(l, a[1], ex, o.y() + 2.7, ez, Math.toDegrees(Math.atan2(-(o.x() + .5 - ex), o.z() + .5 - ez)), -6, 80, p);
            }
            case "curva" -> { // curva salida k : k-ésima curva más cerrada de las carreteras de la ciudad, y radio mínimo de todas
                List<double[]> at = new ArrayList<>();
                for (Road r : p.roadsNear(city.cx, city.cz, 64)) for (int i = 24; i < r.n - 24; i += 12) {
                    double q = Math.atan2(r.z[i] - r.z[i - 6], r.x[i] - r.x[i - 6]), e = Math.atan2(r.z[i + 6] - r.z[i], r.x[i + 6] - r.x[i]), g = Math.abs(Math.IEEEremainder(e - q, 2 * Math.PI));
                    at.add(new double[]{g < 1e-4 ? 9999 : 6 / g, r.x[i], r.z[i], r.h2[i] / 2.0, r.quality[i]});
                }
                at.sort(Comparator.comparingDouble(o -> o[0]));
                double[] o = at.get(Integer.parseInt(a[2]));
                System.out.println("DEV curva radio " + at.get(0)[0] + " esta " + Arrays.toString(o));
                run(s, new String[]{"gen", "" + (int) o[1], "" + (int) o[2], "4"});
                shotAt(l, a[1], o[1] - 22, o[3] + 34, o[2] - 22, -45, 48, 75, p);
            }
            case "shot" -> { // shot salida x y z yaw pitch fov  (y con ~ = sobre el suelo)
                int x = co(a[2], city == null ? 0 : city.cx), z = co(a[4], city == null ? 0 : city.cz);
                double y = a[3].startsWith("~") ? Double.parseDouble(a[3].substring(1)) + (city != null && city.near(x, z, 0) ? city.surf(x, z) : p.t.at(x, z)) : Double.parseDouble(a[3]);
                shotAt(l, a[1], x + .5, y, z + .5, Double.parseDouble(a[5]), Double.parseDouble(a[6]), a.length > 7 ? Double.parseDouble(a[7]) : 70, p);
            }
            case "zone" -> { // zone salida distrito k : manzana en picado y calle a la altura de los ojos
                int[] g = city.spot(a[2], Integer.parseInt(a[3]));
                run(s, new String[]{"gen", "" + (g[0] + g[2]) / 2, "" + (g[1] + g[3]) / 2, "5"});
                shotAt(l, a[1] + "_a.png", g[0] - 34, g[4] + (a.length > 4 ? Integer.parseInt(a[4]) : 44), g[1] - 34, -45, a.length > 4 ? 48 : 34, 75, p);
                shotAt(l, a[1] + "_b.png", g[0] - 5, g[4] + 3.2, g[1] - 5, -20, 2, 85, p);
                C.clear();
            }
            case "traza" -> { // traza salida 0|1|2 k : rotonda, diagonal o calle cortada número k, en picado y a la altura de los ojos
                List<int[]> l0 = city.odd(Integer.parseInt(a[2]));
                System.out.println("DEV traza rotondas " + city.odd(0).size() + " diagonales " + city.odd(1).size() + " cortadas " + city.odd(2).size() + " rascacielos " + city.lots.stream().filter(o -> o.type.equals("skyscraper")).map(o -> (int) Math.hypot((o.x0 + o.x1) / 2.0 - city.cx, (o.z0 + o.z1) / 2.0 - city.cz) + "m/" + o.height + "p").toList());
                if (l0.isEmpty()) return;
                int[] o = l0.get(Integer.parseInt(a[3]) % l0.size());
                run(s, new String[]{"gen", "" + o[0], "" + o[1], "5"});
                shotAt(l, a[1] + "_a.png", o[0] - 38, o[2] + 62, o[1] - 38, -45, 48, 75, p);
                shotAt(l, a[1] + "_b.png", o[0] - 12, o[2] + 5, o[1] - 14, -42, 8, 85, p);
            }
            case "granja" -> { // granja salida FARM|CABIN|BURNT|FORT [k] : dos vistas de la casa de campo más cercana de ese tipo
                long t = System.nanoTime();
                var f = p.farms.nearest(a.length > 3 ? 4000 * Integer.parseInt(a[3]) : 0, 0, 8, com.fallencities.build.Homestead.Kind.valueOf(a[2]));
                if (f == null) { System.out.println("DEV granja: no hay"); return; }
                System.out.println("DEV granja " + f.kind + " en " + f.x + " " + f.z + " frente " + f.front + " clima " + f.theme + " piezas " + f.parts.size() + " alturas " + f.parts.stream().map(o -> o.y + "").toList() + " llegada " + f.arrival().toShortString() + " en " + (System.nanoTime() - t) / 1000000 + " ms");
                run(s, new String[]{"gen", "" + f.x, "" + f.z, "5"});
                double yw = f.front.getOpposite().toYRot(), y = f.parts.get(0).y, r = Math.toRadians(yw + 32), q = Math.toRadians(yw);
                shotAt(l, a[1] + "_a.png", f.x + Math.sin(r) * 62, y + 48, f.z - Math.cos(r) * 62, yw + 32, 38, 62, p);
                int[] g = f.at(f.kind.gate, -8);
                shotAt(l, a[1] + "_b.png", g[0] + .5, p.t.at(g[0], g[1]) + 4.5, g[1] + .5, yw, 3, 80, p);
                C.clear();
            }
            case "granjas" -> { // granjas [n] : cuántas hay en n celdas a la redonda y lo cerca que quedan de ciudades y carreteras
                int n = a.length > 1 ? Integer.parseInt(a[1]) : 6, all = 0; Map<String, Integer> kinds = new TreeMap<>(); double road = 1e9; long t = System.nanoTime();
                int sp = com.fallencities.FCConfig.FARM_SPACING.get(); Set<Object> seen = new HashSet<>();
                for (int i = -n; i <= n; i++) for (int j = -n; j <= n; j++) for (int k = 0; k < 9; k++) {
                    var f = p.farms.near(i * sp + k % 3 * 300 + 150, j * sp + k / 3 * 300 + 150, 151);
                    if (f == null || !seen.add(f)) continue;
                    all++; kinds.merge(f.kind.name(), 1, Integer::sum);
                    if (p.inCity(f.x, f.z, 300)) System.out.println("DEV granja MAL: junto a una ciudad " + f.x + " " + f.z);
                    for (Road o : p.roadsNear(f.x, f.z, 200)) for (int q = 0; q < o.n; q++) road = Math.min(road, Math.hypot(o.x[q] - f.x, o.z[q] - f.z));
                }
                System.out.println("DEV granjas " + all + " en " + (2 * n + 1) * (2 * n + 1) + " celdas " + kinds + ", carretera más cercana a " + (int) road + ", " + (System.nanoTime() - t) / 1000000 + " ms");
            }
            case "zombis" -> { // zombis : mobs hostiles cerca del jugador de prueba y duración media del tick
                var pl = l.players().get(0); var m = l.getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, pl.getBoundingBox().inflate(56, 40, 56)); int all = 0; for (var e : l.getAllEntities()) if (e instanceof net.minecraft.world.entity.monster.Monster) all++;
                System.out.printf("DEV zombis cerca %d, en el mundo %d, tick medio %.2f ms%n", m.size(), all, s.getAverageTickTimeNanos() / 1e6);
            }
            case "metro" -> Tube.run(s, a);
            case "red" -> Red.run(s, l, p, a);
            case "bandos" -> Bando.run(l, p, a);
            case "hito" -> Hito.run(s, l, p, a);
            case "cielo" -> Cielo.run(s, l, p, a);
            case "galerias" -> Galerias.run(s, l, p, a);
            case "geo" -> TokyoGeoDev.run(s, l, p, a);
            case "bajo" -> Bajo.run(l, p, a);
            case "br" -> Br.run(s, l, p, a);
            case "destino" -> Destino.run(s, l, p, a);
            case "grieta" -> Grieta.run(s, l, p, a);
            case "campamentos", "azotea", "gente", "ocupadas", "fondo", "giros", "rampa", "cruza" -> Alto.run(s, l, p, a);
            case "egeo" -> Egeo.run(s, l, p, a);
            case "costa" -> Costa.run(l, p, a);
            case "grande" -> Grande.run(s, l, p, a);
            case "cherno" -> Cherno.run(s, l, p, a);
            case "mar" -> Mar.run(s, l, p, a);
            case "aldeas", "aldea", "huella", "huellas", "aguas", "corte", "rios" -> Mundo.run(s, l, p, a);
            case "planos" -> Coste.run(l, a);
            case "alturas" -> Alturas.run(l, a);
            case "pripiat" -> Pripiat.run(s, l, p, a);
            case "pieza", "solar", "energia", "centrales", "central", "cshot", "cjugador", "cefectos" -> Nuke.run(s, a);
            case "lot" -> { // lot salida tipo [k] [lejos] : edificio ya colocado, el k-ésimo de ese tipo y desde más o menos lejos
                int skip = a.length > 3 ? Integer.parseInt(a[3]) : 0, far = a.length > 4 ? Integer.parseInt(a[4]) : 28;
                for (Lot o : city.lots) if (o.type.equals(a[2]) && skip-- == 0) { int x = (o.x0 + o.x1) / 2, z = (o.z0 + o.z1) / 2; run(s, new String[]{"gen", "" + x, "" + z, "3"}); shotAt(l, a[1], x - far, o.level + far * 6 / 7, z - far, -45, 30, 70, p); return; }
            }
            case "sewer" -> { int x = city.centerX(city.ix(city.cx)), z = city.centerZ(city.iz(city.cz)); run(s, new String[]{"gen", "" + x, "" + z, "2"}); shotAt(l, a[1], x + 2, city.nodeY(city.ix(x), city.iz(z)) - 10 + 2.7, z - 24, 5, 5, 85, p); }
            case "force" -> { int x = co(a[1], city.cx) >> 4, z = co(a[2], city.cz) >> 4, r = Integer.parseInt(a[3]); for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) l.setChunkForced(x + i, z + j, true); }
            case "fmetro" -> { Metro m = city.metro.get(Integer.parseInt(a[1])); int u = m.stations.get(0).u(); run(s, new String[]{"force", "" + (m.alongX ? u : m.line), "" + (m.alongX ? m.line : u), "3"}); }
            case "train" -> {
                Metro m = city.metro.get(Integer.parseInt(a[1])); int u = m.stations.get(0).u() + com.fallencities.gen.MetroGen.STOP;
                BlockPos at = m.alongX ? new BlockPos(u, m.y + 3, m.line + 7) : new BlockPos(m.line + 7, m.y + 3, u);
                System.out.println("DEV tren: " + com.fallencities.DevHook.train(l, m) + " be=" + l.getBlockEntity(at) + " trenes=" + com.simibubi.create.Create.RAILWAYS.trains.size());
                for (var t : com.simibubi.create.Create.RAILWAYS.trains.values()) System.out.println("DEV   vagones " + t.carriages.size() + " adelante/atras " + t.doubleEnded + " estacion " + (t.getCurrentStation() == null ? "-" : t.getCurrentStation().name) + " descarrilado " + t.derailed);
                if (l.getBlockEntity(at) instanceof com.simibubi.create.content.trains.station.StationBlockEntity b) { var f = com.simibubi.create.content.trains.station.StationBlockEntity.class.getDeclaredField("lastException"); f.setAccessible(true); var x = (com.simibubi.create.content.contraptions.AssemblyException) f.get(b); System.out.println("DEV   via " + b.edgePoint.hasValidTrack() + " estacion " + b.getStation() + " error " + (x == null ? null : x.component.getString())); }
                if (com.simibubi.create.Create.RAILWAYS.trains.isEmpty()) com.fallencities.DevHook.why(l, at);
                System.out.println("DEV   pegamento " + l.getEntitiesOfClass(com.simibubi.create.content.contraptions.glue.SuperGlueEntity.class, new net.minecraft.world.phys.AABB(at).inflate(40)).size());
            }
            case "terminal" -> { // terminal [k] : va a la estación de superficie k-ésima; después c+N se cuenta desde ella
                int k = a.length > 1 ? Integer.parseInt(a[1]) : 0;
                List<int[]> cells = new ArrayList<>(); // de cerca a lejos del origen
                for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) cells.add(new int[]{i, j});
                cells.sort(Comparator.comparingDouble(o -> Math.hypot(o[0] + .5, o[1] + .5)));
                for (int[] o : cells) {
                    if (k < 0) break;
                    int i = o[0], j = o[1];
                    long t0 = System.nanoTime(); Terminal h = p.terminalAt(i, j);
                    Site q = p.siteAt(i, j);
                    if (q != null && q.mega()) System.out.println("DEV metropolis R" + q.R() + " en " + q.cx() + " " + q.cz() + " -> " + (h == null ? "SIN estacion" : "estacion " + h.ox() + " " + h.oz() + " hacia " + h.dx() + "," + h.dz()) + " " + (System.nanoTime() - t0) / 1000000 + " ms");
                    if (h == null || k-- > 0) continue;
                    city = p.cityAt(q); t0 = System.nanoTime();
                    rail = p.railsNear(h.x(20, 0), h.z(20, 0), 0).get(0);
                    System.out.println("DEV estacion de " + city.name + " nivel " + rail.level + " tramos " + rail.cells + " alturas " + Arrays.toString(rail.y) + " ejes " + Arrays.toString(h.path()) + " calle " + (rail.street == null ? "NO" : "" + rail.street.n) + " parada " + rail.stop() + " encuentro " + h.x(h.end(), h.path()[h.cells()]) + " " + h.z(h.end(), h.path()[h.cells()]) + " pareja " + h.mate().cx() + " " + h.mate().cz() + " " + (System.nanoTime() - t0) / 1000000 + " ms");
                }
            }
            case "accesos" -> { // accesos [n] : calle de cada estación en n celdas a la redonda, cuánto va en puente o túnel y lo que más se separa del suelo
                int m = a.length > 1 ? Integer.parseInt(a[1]) : 3, bad = 0, all = 0, none = 0;
                for (int i = -m; i <= m; i++) for (int j = -m; j <= m; j++) {
                    Terminal h = p.terminalAt(i, j);
                    if (h == null) continue;
                    all++;
                    var st = p.railsNear(h.x(20, 0), h.z(20, 0), 0).get(0);
                    if (st.street == null) { none++; continue; }
                    int off = 0; double top = 0;
                    for (int k = 0; k < st.street.n; k++) {
                        if (st.street.mode[k] != com.fallencities.plan.City.ROAD) off++;
                        int gx = (int) st.street.x[k], gz = (int) st.street.z[k];
                        double g = p.t.at(gx, gz) + st.city.shift(gx, gz), q = st.street.h2[k] / 2.0 - g;
                        if (Math.abs(q) > Math.abs(top)) top = q;
                    }
                    if (off > 0 || st.street.n > 260) bad++;
                    System.out.println("DEV acceso " + st.city.name + " " + h.ox() + " " + h.oz() + " largo " + st.street.n + " puente o tunel " + off + " separacion maxima " + Math.round(top));
                }
                System.out.println("DEV accesos: " + all + " estaciones, sin calle " + none + ", MAL " + bad);
            }
            case "linea" -> { if (a.length > 1 && a[1].equals("metro")) Linea.metro(l, city); else Linea.run(l, p, rail, a); }
            case "otra" -> { // otra [cabeza] : pasa a la estación de enfrente; con cabeza, solo si la elegida no es la que tiene el tren
                if (a.length < 2 || !rail.head()) { Terminal m = p.terminalAt(rail.h.mate().gx(), rail.h.mate().gz()); rail = p.railsNear(m.x(20, 0), m.z(20, 0), 0).get(0); city = rail.city; }
                System.out.println("DEV otra: " + city.name + ", parada " + rail.stop().toShortString() + (rail.head() ? ", tiene el tren" : ", sin tren propio"));
            }
            case "lcuenta" -> { // lcuenta [n] : cuántas metrópolis hay a n celdas, cuántas tienen vecina y cuántas estación
                int m = Integer.parseInt(a[1]), cells = 0, mega = 0, near = 0, st = 0;
                for (int i = -m; i < m; i++) for (int j = -m; j < m; j++) {
                    Site q = p.siteAt(i, j); cells++;
                    if (q == null || !q.mega()) continue;
                    mega++;
                    boolean n = false;
                    for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) { Site o = p.siteAt(i + d[0], j + d[1]); n |= o != null && o.mega(); }
                    if (n) near++;
                    if (p.terminalAt(i, j) != null) st++;
                }
                System.out.println("DEV lcuenta: " + cells + " celdas, metropolis " + mega + ", con otra al lado " + near + ", con estacion " + st);
            }
            case "grafo" -> com.fallencities.DevHook.graph(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]), Integer.parseInt(a[4]));
            case "radd" -> com.fallencities.DevHook.add(l, a.length > 3 ? new BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3])) : rail.first());
            case "lvista" -> { // lvista salida f [alto atras lado] : la vía de superficie vista desde detrás del punto f
                double[] c = rail.at(Integer.parseInt(a[2])), d = rail.at(Integer.parseInt(a[2]) + 8);
                double n = Math.max(1e-6, Math.hypot(d[0] - c[0], d[2] - c[2])), ux = (d[0] - c[0]) / n, uz = (d[2] - c[2]) / n;
                double up = a.length > 3 ? Integer.parseInt(a[3]) : 18, back = a.length > 4 ? Integer.parseInt(a[4]) : 30, side = a.length > 5 ? Integer.parseInt(a[5]) : 10;
                C.clear(); run(s, new String[]{"gen", "" + (int) c[0], "" + (int) c[2], "6"});
                double x = c[0] - ux * back - uz * side, z = c[2] - uz * back + ux * side, tx = c[0] + ux * 12, tz = c[2] + uz * 12;
                System.out.println("DEV vista " + a[1] + " via en " + (int) c[0] + " " + (int) c[1] + " " + (int) c[2] + " suelo " + p.t.at((int) c[0], (int) c[2]));
                shotAt(l, a[1], x, c[1] + up, z, Math.toDegrees(Math.atan2(-(tx - x), tz - z)), Math.toDegrees(Math.atan2(up - 1, Math.hypot(tx - x, tz - z))), 75, p);
            } // la vía hasta la estación de enfrente; ver Linea
            case "rmap" -> { Terminal h = rail.h; int f = Integer.parseInt(a[2]); run(s, new String[]{"map", a[1], "" + h.x(f, 0), "" + h.z(f, 0), a[3], a[4]}); }
            case "rgen" -> { Terminal h = rail.h; int f = Integer.parseInt(a[1]); run(s, new String[]{"gen", "" + h.x(f, 0), "" + h.z(f, 0), a[2]}); }
            case "rforce" -> { Terminal h = rail.h; for (int f = Integer.parseInt(a[1]); f <= Integer.parseInt(a[2]); f += 16) run(s, new String[]{"force", "" + h.x(f, 0), "" + h.z(f, 0), a[3]}); }
            case "rshot" -> { // rshot salida f alto q haciaF giro cabeceo : giro 0 = hacia fuera; alto sobre el suelo de la estación
                Terminal h = rail.h; int f = Integer.parseInt(a[2]), q = Integer.parseInt(a[4]);
                double yaw = Math.toDegrees(Math.atan2(-h.dx(), h.dz())) + Double.parseDouble(a[5]);
                shotAt(l, a[1], h.x(f, q) + .5, rail.level + Double.parseDouble(a[3]), h.z(f, q) + .5, yaw, Double.parseDouble(a[6]), 75, p);
            }
            // rmuertos [n] [salida] : trenes abandonados en las vías de las estaciones, en n celdas a la redonda, y si alguno pisa un paso a nivel, la parada o un tramo sin vía
            case "rmuertos" -> {
                int m = a.length > 1 ? Integer.parseInt(a[1]) : 3, st = 0, all = 0, bad = 0, air = 0, none = 0;
                for (int i = -m; i <= m; i++) for (int j = -m; j <= m; j++) {
                    Terminal h = p.terminalAt(i, j);
                    if (h == null) continue;
                    st++;
                    Rail k = p.railsNear(h.x(20, 0), h.z(20, 0), 0).get(0);
                    var l1 = com.fallencities.gen.RailProbe.dead(k);
                    if (l1.isEmpty()) { none++; System.out.println("DEV sin muertos: tramos " + k.cells + " " + Arrays.toString(k.y) + " " + Arrays.toString(h.path()) + " pasos " + java.util.stream.IntStream.range(Terminal.START, h.end()).filter(k::crossed).boxed().toList()); }
                    for (int[] d : l1) {
                        all++;
                        boolean no = d[0] < Terminal.START + 24 || d[0] + d[1] > h.end();
                        
                        int hang = 0;
                        for (int f = d[0] - 4; f <= d[0] + d[1] + 4; f++) { no |= k.crossed(f); double g = p.t.at(h.x(f, d[2]), h.z(f, d[2])) + k.city.shift(h.x(f, d[2]), h.z(f, d[2])); if (d[3] - g > 5) hang++; }
                        if (hang > d[1] / 2) air++;
                        if (a.length > 2 && hang > d[1] / 2 == a[2].contains("viaducto")) { // rmuertos n salida : dos vistas del primero; en viaducto si la salida lleva ese nombre
                            int f = d[0] + d[1] / 2; double yaw = Math.toDegrees(Math.atan2(-h.dx(), h.dz()));
                            run(s, new String[]{"gen", "" + h.x(f, d[2]), "" + h.z(f, d[2]), "5"});
                            shotAt(l, a[2] + "_0.png", h.x(f - 34, d[2] + 24) + .5, d[3] + 26, h.z(f - 34, d[2] + 24) + .5, yaw + side(h, f - 34, d[2] + 24, f, d[2]), 30, 75, p);
                            shotAt(l, a[2] + "_1.png", h.x(f + 8, d[2] - 11) + .5, d[3] + 20, h.z(f + 8, d[2] - 11) + .5, yaw + side(h, f + 8, d[2] - 11, f, d[2]), 55, 75, p);
                            return;
                        }
                        if (no) bad++;
                        if (k == rail || no) System.out.println("DEV muerto en f " + d[0] + " q " + d[2] + " alto " + (d[3] - k.level) + " largo " + d[1] + " vagones " + d[4] + " corrido " + d[5] + (hang > d[1] / 2 ? " en viaducto" : "") + (no ? " MAL" : "") + " @" + h.x(d[0], d[2]) + " " + d[3] + " " + h.z(d[0], d[2]));
                    }
                }
                System.out.println("DEV muertos: " + all + " en " + st + " estaciones, sin ninguno " + none + ", en viaducto " + air + ", MAL " + bad);
            }
            // rpaso salida [k] : el k-ésimo paso a nivel de las estaciones cercanas
            case "rpaso" -> {
                int k = a.length > 2 ? Integer.parseInt(a[2]) : 0;
                for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) {
                    Terminal h = p.terminalAt(i, j);
                    if (h == null) continue;
                    Rail o = p.railsNear(h.x(20, 0), h.z(20, 0), 0).get(0);
                    for (int f = Terminal.START; f < h.end(); f++) if (o.crossed(f) && !o.crossed(f - 1) && k-- == 0) {
                        double[] c = o.at(f); int q = (int) Math.round(h.q((int) c[0], (int) c[2]));
                        System.out.println("DEV paso a nivel en f " + f + " " + (int) c[0] + " " + (int) c[1] + " " + (int) c[2]);
                        run(s, new String[]{"gen", "" + (int) c[0], "" + (int) c[2], "4"});
                        shotAt(l, a[1], h.x(f - 20, q + 9) + .5, c[1] + 9, h.z(f - 20, q + 9) + .5, Math.toDegrees(Math.atan2(-h.dx(), h.dz())) + side(h, f - 20, q + 9, f, q), 25, 75, p);
                        return;
                    }
                }
                System.out.println("DEV no hay tantos pasos a nivel");
            }
            case "rtrain" -> { System.out.println("DEV tren: " + com.fallencities.DevHook.train(l, rail) + " be=" + l.getBlockEntity(rail.stop())); com.fallencities.DevHook.state(); if (com.simibubi.create.Create.RAILWAYS.trains.isEmpty()) com.fallencities.DevHook.why(l, rail.stop()); }
            case "player" -> { int x = co(a[1], city.cx), z = co(a[2], city.cz); com.fallencities.DevHook.player(l, x + .5, a.length > 3 ? Integer.parseInt(a[3]) : p.t.near(x, z) + 30, z + .5); }
            case "rplayer" -> { Terminal h = rail.h; int f = Integer.parseInt(a[1]); com.fallencities.DevHook.player(l, h.x(f, 0) + .5, rail.level + Integer.parseInt(a[2]), h.z(f, 0) + .5); }
            case "iv" -> Iv.run(l, p, a);
            case "cmd" -> com.fallencities.DevHook.order(s, String.join(" ", Arrays.copyOfRange(a, 1, a.length)));
            case "drive" -> { com.fallencities.DevHook.left = Integer.parseInt(a[1]); com.fallencities.DevHook.dir = Integer.parseInt(a[2]); }
            case "vias" -> { // vias : prueba todos los modelos en la primera línea de metro con tren
                Metro m = city.metro.stream().filter(o -> !o.stations.isEmpty() && o.stations.get(0).works()).findFirst().orElseThrow();
                for (long[] c : m.rails) for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) l.setChunkForced((int) c[0] + i, (int) c[1] + j, true);
                com.fallencities.DevHook.trial(l, m);
            }
            case "perdido" -> { // perdido salida k [vagones] : tres vistas del tren abandonado k-ésimo (con al menos tantos vagones), de cerca a lejos
                List<Convoy> q = new ArrayList<>(); int none = 0; long t0 = System.nanoTime();
                for (int i = -5; i <= 5; i++) for (int j = -5; j <= 5; j++) { Convoy c = p.convoyAt(i, j); if (c == null) none++; else q.add(c); }
                q.sort(Comparator.comparingDouble(c -> Math.hypot(c.x, c.z)));
                int[] n = new int[7]; for (Convoy c : q) n[c.cars.size()]++;
                System.out.println("DEV perdidos " + q.size() + " sin sitio " + none + " por vagones " + Arrays.toString(n) + " en " + (System.nanoTime() - t0) / 1000000 + " ms");
                int least = a.length > 3 ? Integer.parseInt(a[3]) : 1;
                q.removeIf(c -> c.cars.size() < least || a.length > 4 && !c.cars.get(0).car().name().startsWith(a[4])); // y del modelo pedido
                Convoy c = q.get(Integer.parseInt(a[2]) % q.size());
                System.out.println("DEV perdido " + c.x + " " + c.g + " " + c.z + " x=" + c.alongX + " " + c.from + ".." + c.to + " " + c.cars.stream().map(o -> o.car().name() + ":" + o.pose() + o.side()).toList());
                for (int u = c.from; u <= c.to; u += 48) run(s, new String[]{"gen", "" + c.bx(u, 0), "" + c.bz(u, 0), "3"});
                int len = c.cars.get(c.cars.size() - 1).u() + 20;
                for (int k = 0; k < 3; k++) {
                    double u = k == 0 ? -len - 14 : k == 1 ? 6 : len + 6, v = k == 0 ? -22 : k == 1 ? -15 : 13, y = k == 0 ? 22 : k == 1 ? 5 : 4;
                    double ex = c.bx((int) u, (int) v) + .5, ez = c.bz((int) u, (int) v) + .5, tu = k == 0 ? -4 : k == 1 ? -2 : len - 20, tx = c.bx((int) tu, 0), tz = c.bz((int) tu, 0);
                    shotAt(l, a[1].replace(".png", "_" + k + ".png"), ex, c.g + y, ez, Math.toDegrees(Math.atan2(-(tx - ex), tz - ez)), k == 0 ? 24 : 8, 78, p);
                }
            }
            case "cruce" -> Vias.cross(l, p, a);
            case "rotulo" -> { for (var e : l.getEntitiesOfClass(net.minecraft.world.entity.Display.TextDisplay.class, new net.minecraft.world.phys.AABB(rail.stop()).inflate(60))) { var t = e.saveWithoutId(new net.minecraft.nbt.CompoundTag()); System.out.println("DEV rótulo " + t.getString("text") + " en " + e.position() + " giro " + e.getYRot() + " " + t.getCompound("transformation").get("scale")); } }
            case "trains" -> com.fallencities.DevHook.state();
            case "loot" -> { // loot [corto]: tira cada tabla 200 veces. Por barril: montones y balas o flechas, armas y comida
                var keys = l.getServer().reloadableRegistries().getKeys(net.minecraft.core.registries.Registries.LOOT_TABLE).stream().filter(k -> k.getNamespace().equals("fallencities")).sorted().toList();
                double[] all = new double[6]; int tables = 0;
                for (var k : keys) {
                    var t = l.getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, k));
                    Map<String, Integer> n = new TreeMap<>(); int tot = 0, none = 0; double[] c = new double[5]; // montones de munición, unidades, armas de fuego, otras armas, comida
                    if (k.getPath().startsWith("blocks")) continue;
                    for (int i = 0; i < 200; i++) {
                        var got = t.getRandomItems(new net.minecraft.world.level.storage.loot.LootParams.Builder(l).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, net.minecraft.world.phys.Vec3.ZERO).create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST), i);
                        if (got.isEmpty()) none++;
                        for (var st : got) {
                            tot++; String o = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
                            if (!o.startsWith("minecraft")) n.merge(o, 1, Integer::sum);
                            if (o.equals("tacz:ammo") || o.endsWith("arrow")) { c[0]++; c[1] += st.getCount(); }
                            else if (o.equals("tacz:modern_kinetic_gun")) c[2]++;
                            else if (st.getItem() instanceof net.minecraft.world.item.SwordItem || st.getItem() instanceof net.minecraft.world.item.ProjectileWeaponItem) c[3]++;
                            else if (st.has(net.minecraft.core.component.DataComponents.FOOD) && !o.equals("minecraft:rotten_flesh") && !o.equals("minecraft:poisonous_potato")) c[4]++;
                        }
                    }
                    System.out.printf(Locale.ROOT, "DEV %s media %.2f vacios %d | municion %.2f (%.1f) fuego %.2f armas %.2f comida %.2f%s%n", k.getPath(), tot / 200., none, c[0] / 200, c[1] / 200, c[2] / 200, c[3] / 200, c[4] / 200, a.length > 1 ? "" : " " + n);
                    if (k.getPath().startsWith("chests/")) { tables++; for (int i = 0; i < 5; i++) all[i] += c[i] / 200; all[5] += tot / 200.; }
                }
                System.out.printf(Locale.ROOT, "DEV loot de %d tablas, por barril: %.2f objetos; municion %.2f montones (%.1f unidades), armas de fuego %.3f, otras armas %.3f, comida %.2f%n", tables, all[5] / tables, all[0] / tables, all[1] / tables, all[2] / tables, all[3] / tables, all[4] / tables);
            }
            case "busca" -> { // busca x z TOWN|METROPOLIS : tiempo de la búsqueda, si la llegada es suelo libre y cuántos vehículos hay
                long t = System.nanoTime(); int x = Integer.parseInt(a[1]), z = Integer.parseInt(a[2]);
                Site q = java.util.concurrent.CompletableFuture.supplyAsync(() -> p.nearest(x, z, 7, WorldPlan.Kind.valueOf(a[3])), net.minecraft.Util.backgroundExecutor()).get();
                long ms = (System.nanoTime() - t) / 1_000_000;
                if (q == null) { System.out.println("DEV busca nada en " + ms + " ms"); return; }
                City c = p.cityAt(q); var to = c.arrival(); l.getChunk(to);
                List<Prop> cars = c.props.stream().filter(o -> o.type().startsWith(com.fallencities.Vehicles.PREFIX)).toList();
                long most = cars.stream().mapToLong(o -> cars.stream().filter(k -> Math.abs(k.x() - o.x()) <= 80 && Math.abs(k.z() - o.z()) <= 80).count()).max().orElse(0), wreck = c.props.stream().filter(o -> o.type().matches("car|burnt|police|ambulance|bus|truck")).count();
                System.out.println("DEV busca " + a[3] + " " + c.name + " mega " + q.mega() + " a " + (int) Math.hypot(x - q.cx(), z - q.cz()) + " en " + ms + " ms; llegada " + to.toShortString() + " suelo " + l.getBlockState(to.below()) + " pies " + l.getBlockState(to) + " cabeza " + l.getBlockState(to.above()) + "; utilizables " + cars.size() + " (max juntos " + most + "), de adorno " + wreck);
            }
            case "puerta" -> { // puerta salida k : salida k de la ciudad vista desde dentro, y la cuesta más fuerte de sus carreteras
                int[] g = city.gates().get(Integer.parseInt(a[2]));
                for (Road r : p.roadsNear(city.cx, city.cz, 64)) { int m = 0, tot = 0; for (int i = 10; i < r.n; i++) { int q = Math.abs(r.h2[i] - r.h2[i - 10]); m = Math.max(m, q); tot += q; } System.out.println("DEV carretera " + r.n + " bloques, cuesta max en 10: " + m / 2.0 + " media " + tot / 2.0 / r.n); }
                run(s, new String[]{"gen", "" + (g[0] + g[3] * 30), "" + (g[1] + g[4] * 30), "5"});
                double yw = Math.toDegrees(Math.atan2(-g[3], g[4]));
                shotAt(l, a[1], g[0] - g[3] * 25 + .5, g[2] + 14, g[1] - g[4] * 25 + .5, yw, 14, 80, p);
            }
            case "road" -> { // road salida que(bridge|tunnel|dirt|asphalt|lost|<tipo de parcela>) : primer tramo así cerca de la ciudad
                for (int gx = -2; gx <= 2; gx++) for (int gz = -2; gz <= 2; gz++) for (Road r : p.roadsNear((int) (gx * p.spacing + p.spacing / 2), (int) (gz * p.spacing + p.spacing / 2), 200)) {
                    int at = -1; float ox = 0, oz = 0;
                    for (Lot o : r.lots) if (o.type.equals(a[2])) { at = 0; ox = (o.x0 + o.x1) / 2f; oz = (o.z0 + o.z1) / 2f; }
                    for (int i = 40, run = 0; i < r.n - 40 && at < 0; i++) {
                        boolean ok = switch (a[2]) { case "bridge" -> r.mode[i] == City.BRIDGE && r.quality[i] < 5; case "tunnel" -> r.mode[i] == City.TUNNEL; case "dirt" -> r.mode[i] == City.ROAD && r.quality[i] == 3; case "asphalt" -> r.mode[i] == City.ROAD && r.quality[i] < 2; case "lost" -> r.quality[i] == 5; default -> false; };
                        run = ok ? run + 1 : 0;
                        if (run == 26) { at = i - 13; ox = r.x[at]; oz = r.z[at]; }
                    }
                    if (at < 0) continue;
                    int y = (int) p.t.at(ox, oz); if (at > 0) y = r.h2[at] / 2;
                    run(s, new String[]{"gen", "" + (int) ox, "" + (int) oz, "4"});
                    double yw = at > 0 ? Math.toDegrees(Math.atan2(-(r.x[at + 8] - r.x[at - 8]), r.z[at + 8] - r.z[at - 8])) + 35 : 45;
                    double q = Math.toRadians(yw);
                    shotAt(l, a[1], ox + Math.sin(q) * 38, y + 22, oz - Math.cos(q) * 38, yw, 28, 70, p);
                    if (a[2].equals("tunnel")) shotAt(l, a[1].replace(".png", "_in.png"), ox, y + 2.7, oz, yw - 35, 0, 80, p);
                    return;
                }
                System.out.println("DEV sin tramo " + a[2]);
            }
            case "cable" -> { Cable c = p.cableNear(city.cx, city.cz); if (c == null) return; int k = a.length > 2 ? Integer.parseInt(a[2]) : 0; int[] o = c.p[k < 0 ? c.p.length - 1 : k]; run(s, new String[]{"gen", "" + o[0], "" + o[1], "4"}); shotAt(l, a[1], o[0] - 18, o[2] + 14, o[1] - 18, -45, 22, 70, p); }
            case "cmp" -> { // error de la altura rápida frente a la del generador
                var gen = l.getChunkSource().getGenerator(); var rs = l.getChunkSource().randomState();
                double e = 0; int mxe = 0; long tf = 0, tv = 0; StringBuilder sb = new StringBuilder();
                for (int i = 0; i < 40; i++) {
                    int gx = (i * 37) % 400 - 200, gz = (i * 61) % 400 - 200;
                    long t0 = System.nanoTime(); int h = p.t.node(gx, gz); long t1 = System.nanoTime();
                    int v = gen.getBaseHeight(gx * 16, gz * 16, net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, l, rs) - 1; long t2 = System.nanoTime();
                    tf += t1 - t0; tv += t2 - t1; e += Math.abs(h - v); mxe = Math.max(mxe, Math.abs(h - v)); if (Math.abs(h - v) > 4) sb.append(h).append('/').append(v).append(' ');
                }
                System.out.println("DEV altura: error medio " + e / 40.0 + " max " + mxe + "; rapida " + tf / 40000 + " us, vanilla " + tv / 40000 + " us; " + sb);
            }
            case "rtfpack" -> { // rtfpack salida.zip [makeDefault]: exporta un preset de ReTerraForged como datapack
                String q = "raccoonman.reterraforged.data.worldgen.";
                Class<?> pr = Class.forName(q + "preset.settings.Preset");
                Object o = Class.forName(q + "preset.settings.Presets").getMethod(a.length > 2 ? a[2] : "makeDefault").invoke(null);
                Class.forName(q + "PresetExport").getMethod("toZip", pr, String.class, net.minecraft.core.RegistryAccess.class, java.nio.file.Path.class).invoke(null, o, "rtf", l.registryAccess(), java.nio.file.Path.of(a[1]));
            }
            case "mobs" -> { // crea uno de cada mob configurado y dice cuáles faltan
                for (var list : List.of(com.fallencities.FCConfig.WALKERS, com.fallencities.FCConfig.SPECIALS, com.fallencities.FCConfig.SEWER, com.fallencities.FCConfig.LAB)) {
                    StringBuilder sb = new StringBuilder();
                    for (String m : list.get()) {
                        var id = net.minecraft.resources.ResourceLocation.parse(m.split("\\*")[0]);
                        var ty = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;
                        if (!ty.containsKey(id)) { sb.append(" FALTA:").append(id); continue; }
                        var e = ty.get(id).create(l);
                        sb.append(' ').append(id.getPath()).append(e instanceof net.minecraft.world.entity.Mob ? "" : "(NO ES MOB)");
                    }
                    System.out.println("DEV mobs" + sb);
                }
            }
            case "torre" -> { // torre salida MODELO|x,z : torre remota (la primera de ese modelo), de lejos, de cerca, desde arriba, y si la escalera llega
                Mast m = null; Map<String, Integer> n = new TreeMap<>();
                int R = a.length > 3 ? Integer.parseInt(a[3]) : 3; for (int i = -R; i <= R; i++) for (int j = -R; j <= R; j++) { if (m != null && a.length < 4) break; Mast o = p.spotAt(i, j); if (o == null) { n.merge("vacias", 1, Integer::sum); continue; } n.merge(o.kind.name(), 1, Integer::sum); if (m == null && o.kind.name().equals(a[2]) && p.mastAt(i, j) != null) m = o; }
                System.out.println("DEV torres " + n);
                if (m == null) return;
                System.out.println("DEV torre " + m.kind + " en " + m.x() + " " + m.g() + " " + m.z() + " alto " + m.h() + " cae " + m.fx + "," + m.fz + " llegada " + m.arrival());
                C.clear(); boolean down = m.kind.name().matches("FALLEN|SNAPPED"); int cx = m.x() + (down ? m.fx * 32 : 0), cz = m.z() + (down ? m.fz * 32 : 0);
                run(s, new String[]{"gen", "" + cx, "" + cz, down ? "5" : "4"});
                shotAt(l, a[1] + "_a.png", cx - 52, m.g() + 34, cz - 60, -40, 8, 75, p);
                shotAt(l, a[1] + "_b.png", m.arrival().getX() + .5, m.g() + 2.7, m.arrival().getZ() + .5, m.front.getOpposite().toYRot() + 8, -22, 95, p);
                shotAt(l, a[1] + "_c.png", cx + .5, m.g() + (down ? 85 : 110), cz + .5, 0, 89.9, down ? 75 : 45, p);
                System.out.println("DEV " + Loose.climb(l, m.arrival(), m.x(), m.g(), m.z(), m.h()));
                System.out.println("DEV " + Loose.chains(l, C.values(), m.g() - 12));
            }
            case "conectores" -> { // conectores : los de los chunks de "gen", si cada cable esta en sus dos extremos y si alguno flota
                int n = 0, whole = 0, loose = 0, plumb = 0, bad = 0, out = 0, air = 0; double max = 0; StringBuilder sb = new StringBuilder();
                for (LevelChunk c : C.values()) for (var be : c.getBlockEntities().values()) if (be instanceof com.fallencities.cable.ConnectorEntity o) {
                    n++; var d = o.getBlockState().getValue(net.minecraft.world.level.block.DirectionalBlock.FACING);
                    if (l.getBlockState(o.getBlockPos().relative(d.getOpposite())).isAir()) { air++; if (sb.length() < 300) sb.append(" flota ").append(o.getBlockPos().toShortString()); }
                    for (var k : o.links) { max = Math.max(max, k.length()); if (k.kind() == 1) loose++; else if (k.kind() == 2) plumb++; else { whole++; BlockPos q = k.end(o.getBlockPos()); if (!C.containsKey(com.fallencities.util.Memo.key(q.getX() >> 4, q.getZ() >> 4))) out++; else if (!(l.getBlockEntity(q) instanceof com.fallencities.cable.ConnectorEntity e && e.find(k.back()) != null)) { bad++; if (sb.length() < 300) sb.append(" sin par ").append(o.getBlockPos().toShortString()).append(' ').append(k); } } }
                }
                System.out.println("DEV conectores " + n + ", extremos de cable " + whole + " (fuera de lo generado " + out + ", sin pareja " + bad + "), sueltos " + loose + ", a plomo " + plumb + ", flotan " + air + ", el mas largo " + (int) max + sb);
            }
            case "tendido" -> { // tendido salida MODELO ESTADO [k] [via] : apoyo k de ese modelo y estado junto a una carretera cercana o a la vía de la última estación
                int k = a.length > 4 ? Integer.parseInt(a[4]) : 0; Map<String, Integer> n = new TreeMap<>(); PowerLine.Support f = null; PowerLine line = null;
                Set<Road> rs = new LinkedHashSet<>();
                for (int gx = -1; gx <= 0; gx++) for (int gz = -1; gz <= 0; gz++) { Site o = p.siteAt(gx, gz); if (o != null) rs.addAll(p.roadsNear(o.cx() + o.R() + 200, o.cz(), 0)); }
                List<PowerLine> ls = new ArrayList<>();
                if (a.length > 5) ls.add(rail.power); else for (Road r : rs) ls.add(r.power);
                for (PowerLine r : ls) if (r != null) for (PowerLine.Support o : r.supports) { n.merge(o.model() + " " + o.state(), 1, Integer::sum); if (o.model().name().equals(a[2]) && o.state().name().equals(a[3]) && k-- == 0) { f = o; line = r; } }
                System.out.println("DEV tendido " + ls.size() + " lineas " + n);
                if (f == null) return;
                System.out.println("DEV apoyo " + f + "; cables de la linea " + line.wires.size());
                C.clear(); run(s, new String[]{"gen", "" + f.x(), "" + f.z(), "4"});
                System.out.println("DEV " + Loose.chains(l, C.values(), f.g() - 12));
                double yw = f.alongX() ? 65 : 155, w = Math.toRadians(yw);
                shotAt(l, a[1] + "_a.png", f.x() + Math.sin(w) * 46, f.g() + 24, f.z() - Math.cos(w) * 46, yw, 8, 75, p);
                double bx = f.x() + Math.sin(w + .5) * 24, bz = f.z() - Math.cos(w + .5) * 24; shotAt(l, a[1] + "_b.png", bx, l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) bx, (int) bz) + 2, bz, yw + 29, -12, 90, p);
                shotAt(l, a[1] + "_c.png", f.x() + .5, f.g() + 80, f.z() + .5, 0, 89.9, 60, p);
            }
            case "libres" -> { // libres [n] : apoyos de carretera y torres que pisan una estación de tren o su vía real, en n celdas a la redonda
                int n = a.length > 1 ? Integer.parseInt(a[1]) : 2, st = 0, sup = 0, mst = 0, bad = 0, badM = 0; Set<Road> seen = new HashSet<>(); StringBuilder sb = new StringBuilder(); Set<Mast> ms = new HashSet<>();
                for (int i = -n; i <= n; i++) for (int j = -n; j <= n; j++) {
                    Terminal h = p.terminalAt(i, j); if (h == null) continue; st++;
                    var rl = p.railsNear(h.x(20, 0), h.z(20, 0), 0); float[] rx = rl.isEmpty() ? new float[0] : rl.get(0).route().x(), rz = rl.isEmpty() ? new float[0] : rl.get(0).route().z();
                    for (int f = 0; f <= h.end(); f += 64) for (Road r : p.roadsNear(h.x(f, 0), h.z(f, 0), 120)) if (seen.add(r) && r.power != null) for (PowerLine.Support o : r.power.supports) {
                        sup++; int len = o.stands() ? 0 : o.h() + 4; boolean no = false;
                        for (int c = 0; c <= len; c += 4) { int x = o.x() + o.fx() * c, z = o.z() + o.fz() * c, u = h.f(x, z), q = h.q(x, z); no |= u > -Terminal.FORE && u < Terminal.DEPTH + 44 && q > Terminal.LEFT - o.model().pad && q < Terminal.RIGHT + o.model().pad; for (int k = 0; k < rx.length && !no; k++) no = Math.hypot(rx[k] - x, rz[k] - z) < o.model().pad + 5; if (o.stands()) break; }
                        if (no) { bad++; sb.append(' ').append(o.x()).append(',').append(o.z()); }
                    }
                    for (int f = 0; f <= h.end(); f += 32) { Mast m = p.mastNear(h.x(f, 0), h.z(f, 0)); if (m == null || !ms.add(m)) continue; mst++; boolean down = m.kind.name().matches("FALLEN|SNAPPED"), no = false; for (int c = 0; c <= (down ? m.h() + 10 : 0); c += 4) for (int k = 0; k < rx.length && !no; k++) no = Math.hypot(rx[k] - m.x() - m.fx * c, rz[k] - m.z() - m.fz * c) < (c == 0 ? 24 : 12); if (no) badM++; }
                }
                System.out.println("DEV vias: " + st + " estaciones, " + sup + " apoyos de carreteras cercanas, SOBRE LA VIA " + bad + "; torres cercanas " + mst + ", MAL " + badM + sb);
            }
            case "limpia" -> { // limpia [n] : genera la vía de las n primeras estaciones y dice qué bloques quedan a menos de 5 por encima de ella
                int n = a.length > 1 ? Integer.parseInt(a[1]) : 2;
                for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) {
                    Terminal h = p.terminalAt(i, j); if (h == null || n <= 0) continue; n--;
                    Rail r = p.railsNear(h.x(20, 0), h.z(20, 0), 0).get(0); int cells = 0; Map<String, Integer> bad = new TreeMap<>();
                    Set<Long> cs = new LinkedHashSet<>(); float[] x = r.route().x(), z = r.route().z();
                    for (int k = 0; k < x.length; k += 4) for (int d = 0; d < 9; d++) cs.add(net.minecraft.world.level.ChunkPos.asLong(((int) x[k] >> 4) + d % 3 - 1, ((int) z[k] >> 4) + d / 3 - 1));
                    for (int f = -30; f < 100; f += 8) for (int q = Terminal.LEFT; q <= Terminal.RIGHT; q += 8) cs.add(net.minecraft.world.level.ChunkPos.asLong(h.x(f, q) >> 4, h.z(f, q) >> 4));
                    for (long k : cs) {
                        var c = l.getChunk(net.minecraft.world.level.ChunkPos.getX(k), net.minecraft.world.level.ChunkPos.getZ(k));
                        for (BlockPos o : BlockPos.betweenClosed(c.getPos().getMinBlockX(), r.level - 60, c.getPos().getMinBlockZ(), c.getPos().getMaxBlockX(), r.level + 70, c.getPos().getMaxBlockZ())) {
                            if (!(c.getBlockState(o).getBlock() instanceof com.simibubi.create.content.trains.track.ITrackBlock) || !r.owns(o)) continue;
                            cells++;
                            for (int y = 1; y <= 5; y++) { var b = c.getBlockState(o.above(y)); if (!b.isAir()) bad.merge(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath() + (h.f(o.getX(), o.getZ()) < Terminal.DEPTH ? "(nave)" : "") + " a " + y, 1, Integer::sum); }
                        }
                    }
                    System.out.println("DEV limpia " + r.city.name + ": " + cells + " bloques de vía, encima " + bad);
                }
            }
            case "azoteas" -> { // azoteas salida [n] : n edificios altos de tipos distintos con antenas, ya colocados, y si todas las antenas se apoyan
                int n = a.length > 2 ? Integer.parseInt(a[2]) : 3, tot = 0, with = 0; Map<String, Integer> bad = new TreeMap<>(); Set<String> seen = new HashSet<>(); List<Lot> pick = new ArrayList<>();
                List<Lot> all = new ArrayList<>(city.lots); Collections.shuffle(all, new Random(5));
                for (Lot o : all) {
                    if (o.empty() || tot >= 90) continue;
                    var v = o.vox(); if (v.sy < 24 || o.type.matches("telecom|radio")) continue;
                    int[] r = Loose.roof(v); tot++;
                    if (r[1] > 0) bad.merge(o.type, r[1], Integer::sum);
                    if (r[0] > 0) { with++; if (r[0] > 3 && pick.size() < n && seen.add(o.type.startsWith("pack:") ? "pack" + seen.size() % 2 : o.type)) pick.add(o); }
                }
                System.out.println("DEV azoteas: " + tot + " edificios altos, con antenas " + with + ", piezas SIN APOYO " + bad);
                int i = 0;
                for (Lot o : pick) {
                    int x = (o.x0 + o.x1) / 2, z = (o.z0 + o.z1) / 2, t = o.level + o.vox().sy; C.clear(); run(s, new String[]{"gen", "" + x, "" + z, "2"});
                    System.out.println("DEV azotea " + i + " " + o.type + " en " + x + " " + z + " alto " + o.vox().sy);
                    shotAt(l, a[1] + "_" + i++ + ".png", x - 26, t + 4, z - 30, -41, 24, 75, p);
                }
            }
            case "at" -> System.out.println("DEV bloque " + l.getBlockState(new BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]))));
            default -> System.out.println("DEV orden desconocida " + a[0]);
        }
    }

    private static Set<Long> bent;

    /** Las curvas de Create no son bloques: se marcan con raíles para verlas. */
    private static synchronized boolean curve(int x, int y, int z) {
        if (bent == null) { bent = new HashSet<>(); for (var b : rail.curves) for (int i = 0; i <= 90; i++) { var v = b.getPosition(i / 90.0); bent.add(BlockPos.asLong((int) Math.floor(v.x), (int) Math.floor(v.y + .01), (int) Math.floor(v.z))); } }
        return bent.contains(BlockPos.asLong(x, y, z));
    }

    private static final Map<Long, BlockState> CAMO = new java.util.concurrent.ConcurrentHashMap<>();

    /** Lo que imita un copycat de cubo entero o casi: el visor no dibuja sus modelos. */
    static BlockState camo(net.minecraft.nbt.CompoundTag t, BlockState b) {
        var m = t.getCompound("Material");
        var parts = t.getCompound("material_data");
        for (String q : parts.getAllKeys()) { var o = parts.getCompound(q).getCompound("material"); if (!m.contains("Name") || m.getString("Name").equals("create:copycat_base")) m = o; }
        BlockState s = net.minecraft.nbt.NbtUtils.readBlockState(net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup(), m);
        return s.isAir() || s.is(com.simibubi.create.AllBlocks.COPYCAT_BASE.get()) ? b : s;
    }

    private static BlockState camo(LevelChunk c, BlockState b, int x, int y, int z) {
        String ns = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getNamespace();
        if (!ns.equals("copycats") && !(b.getBlock() instanceof com.simibubi.create.content.decoration.copycat.CopycatBlock)) return b;
        return CAMO.computeIfAbsent(BlockPos.asLong(x, y, z), k -> {
            var e = c.getBlockEntity(new BlockPos(x, y, z));
            if (e == null) return b;
            var t = e.saveWithId(c.getLevel().registryAccess());
            return camo(t, b);
        });
    }

    /** Giro, respecto a mirar hacia fuera de la estación, para ver el punto (f2, q2) desde (f1, q1). */
    private static double side(Terminal h, int f1, int q1, int f2, int q2) {
        double x = h.x(f2, q2) - h.x(f1, q1), z = h.z(f2, q2) - h.z(f1, q1);
        return Math.toDegrees(Math.atan2(-x, z)) - Math.toDegrees(Math.atan2(-h.dx(), h.dz()));
    }

    /** Vistas sin agua, para mirar lo que está en el fondo del mar. */
    static boolean clear;

    static void shotAt(ServerLevel l, String out, double x, double y, double z, double yaw, double pitch, double fov, WorldPlan p) throws Exception {
                int[] mn = {1 << 30, -64, 1 << 30}, mx = {-1 << 30, 320, -1 << 30};
                for (LevelChunk c : C.values()) { mn[0] = Math.min(mn[0], c.getPos().getMinBlockX()); mn[2] = Math.min(mn[2], c.getPos().getMinBlockZ()); mx[0] = Math.max(mx[0], c.getPos().getMaxBlockX() + 1); mx[2] = Math.max(mx[2], c.getPos().getMaxBlockZ() + 1); }
                int wx = (mx[0] - mn[0]) >> 4, wz = (mx[2] - mn[2]) >> 4;
                LevelChunk[] arr = new LevelChunk[wx * wz];
                for (LevelChunk c : C.values()) arr[((c.getPos().getMinBlockZ() - mn[2]) >> 4) * wx + ((c.getPos().getMinBlockX() - mn[0]) >> 4)] = c;
                int hiY = 0; for (LevelChunk c : C.values()) hiY = Math.max(hiY, c.getHighestSectionPosition() + 16);
                mx[1] = Math.min(320, hiY);
                Shot.Grid g = new Shot.Grid() { public BlockState at(int bx, int by, int bz) {
                    if (bx < mn[0] || bz < mn[2] || bx >= mx[0] || bz >= mx[2] || by < -64 || by >= mx[1]) return null;
                    LevelChunk c = arr[((bz - mn[2]) >> 4) * wx + ((bx - mn[0]) >> 4)];
                    if (c == null) return null;
                    BlockState b = c.getSection(c.getSectionIndex(by)).getBlockState(bx & 15, by & 15, bz & 15);
                    if (b.isAir() && rail != null && curve(bx, by, bz)) return com.fallencities.build.B.s("rail");
                    return b.isAir() || clear && b.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock ? null : b;
                    }
                    public Tex.Box[] boxes(BlockState b, int bx, int by, int bz) {
                        LevelChunk c = arr[((bz - mn[2]) >> 4) * wx + ((bx - mn[0]) >> 4)];
                        BlockState k = c == null ? b : camo(c, b, bx, by, bz);
                        return k == b ? Tex.boxes(b) : Tex.boxes(b, k);
                    }
                };
                Shot.render(g, mn, mx, new double[]{x, y, z}, yaw, pitch, fov, Integer.getInteger("fc.w", 900), Integer.getInteger("fc.h", 560), new File(out));
    }
}
