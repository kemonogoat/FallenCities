package com.fallencities.dev;

import com.fallencities.build.Dam;
import com.fallencities.gen.DamGen;
import com.fallencities.plan.*;
import com.fallencities.util.Memo;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** Pruebas de represas y red eléctrica. */
final class Presa {
    private static Dams.Site d;
    private static Map<Long, String> water;

    static void run(MinecraftServer s, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        switch (a[1]) {
            case "lista" -> { // presa lista n: represas en n celdas a la redonda, y tiempo de buscarlas
                int n = Integer.parseInt(a[2]), c = 0, mega = 0; long t = System.nanoTime(), worst = 0; Map<String, Integer> k = new TreeMap<>();
                for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) {
                    long q = System.nanoTime(); Dams.Site o = p.dams.spotAt(i, j); worst = Math.max(worst, System.nanoTime() - q);
                    if (o == null) continue;
                    c++; k.merge(o.s.kind() + (o.s.arch() ? " boveda" : " gravedad"), 1, Integer::sum);
                    System.out.println("DEV presa " + i + "," + j + " en " + o.x + " " + o.z + " alto " + (o.s.crown() - o.s.sea()) + " largo " + (o.s.la() + o.s.ra()) + " explanada " + o.s.apron() + " borde " + o.s.edge() + " orilla " + o.s.bank() + (o.s.stair() == -999 ? " sin escalera" : "") + " fondo " + (o.s.sea() - o.s.floor()) + " " + o.s.kind() + (o.s.arch() ? " boveda" : " gravedad") + " " + o.up );
                }
                System.out.printf(Locale.ROOT, "DEV presas %d en %d celdas %s, %.0f ms de buscar, peor celda %.0f ms%n", c, 4 * n * n, k, (System.nanoTime() - t) / 1e6, worst / 1e6);
                int ok = 0; long t2 = System.nanoTime(), worst2 = 0;
                for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) {
                    Dams.Site o = p.dams.spotAt(i, j);
                    if (o == null) continue;
                    long q = System.nanoTime(); boolean built = p.dams.built(i, j) != null; worst2 = Math.max(worst2, System.nanoTime() - q);
                    if (built) ok++;
                    StringBuilder ends = new StringBuilder();
                    for (var one : p.access.all(o)) { one.road(); ends.append(" [").append(one.end).append(built ? "" : " |" + one.why).append(']'); }
                    System.out.println("DEV presa " + i + "," + j + (p.dams.at(i, j) == null ? " TAPADA por una carretera" : built ? " SE HACE" : " sin enlace") + ends);
                }
                System.out.printf(Locale.ROOT, "DEV presas que se hacen: %d de %d, %.0f ms de enlazar, peor %.0f ms%n", ok, c, (System.nanoTime() - t2) / 1e6, worst2 / 1e6);
                int m = n * p.dams.cell / p.spacing;
                for (int i = -m; i < m; i++) for (int j = -m; j < m; j++) { Site o = p.siteAt(i, j); if (o != null && o.mega()) mega++; }
                System.out.println("DEV metropolis en la misma zona: " + mega);
            }
            case "ir" -> { // presa ir i j | presa ir KIND: elige represa
                d = null;
                if (a.length > 3) d = p.dams.built(Integer.parseInt(a[2]), Integer.parseInt(a[3]));
                else for (int q = 0; q < 6 && d == null; q++) for (int i = -q; i <= q && d == null; i++) for (int j = -q; j <= q && d == null; j++) { Dams.Site o = p.dams.built(i, j); if (o != null && o.s.kind().name().equals(a[2])) d = o; }
                System.out.println("DEV presa elegida " + (d == null ? "ninguna" : d.gx + "," + d.gz + " en " + d.x + " " + d.z + " " + d.s + " " + d.up));
            }
            case "rios" -> { // presa rios n [prefijo]: de cada represa en n celdas, hasta dónde sigue el agua a cada lado, bloque a bloque de 4 en 4, y un mapa
                int n = Integer.parseInt(a[2]), found = 0, ok = 0, real = 0;
                for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) {
                    Dams.Site o = p.dams.spotAt(i, j);
                    if (o == null) continue;
                    Dams.Site at = p.dams.built(i, j);
                    double[] r = River.look(p, o, a.length > 3 ? a[3] + "_" + i + "_" + j + ".png" : null);
                    found++;
                    if (at != null) { ok++; if (r[0] >= River.GOAL && r[1] >= River.GOAL) real++; }
                    System.out.printf(Locale.ROOT, "DEV rio %d,%d en %d %d %s: arriba %.0f abajo %.0f, agua alrededor %.0f%%, bioma de río %.0f%%%n", i, j, o.x, o.z, at == null ? "DESCARTADA" : "vale", r[0], r[1], r[2] * 100, r[3] * 100);
                }
                System.out.println("DEV rios: " + found + " sitios en " + 4 * n * n + " celdas, " + ok + " represas, " + real + " con agua seguida a los dos lados");
            }
            case "mapa" -> River.map(p, l, Integer.parseInt(a[2]), Integer.parseInt(a[3]), Integer.parseInt(a[4]), a[5], a.length > 6); // presa mapa x z R nombre [real]
            case "camino" -> River.walk(l, p, d, Integer.parseInt(a[2]), a.length > 3 ? a[3] : null); // presa camino bloques [prefijo]: a pie desde la coronación por sus dos caminos
            case "gen" -> {
                long t = System.nanoTime(); var v = Dam.make(d.s, d.seed, d.theme);
                System.out.println("DEV volumen " + v.sx + "x" + v.sy + "x" + v.sz + " en " + (System.nanoTime() - t) / 1000000 + " ms");
                DamGen.NANOS.reset(); DamGen.CHUNKS.reset();
                World.run(s, new String[]{"gen", "" + d.x, "" + d.z, a.length > 2 ? a[2] : "8"});
                System.out.printf(Locale.ROOT, "DEV represa: %d chunks, %.2f ms cada uno%n", DamGen.CHUNKS.sum(), DamGen.NANOS.sum() / 1e6 / Math.max(1, DamGen.CHUNKS.sum()));
            }
            case "suelta" -> { // presa suelta prefijo KIND boveda? explanada alto semilla: vistas del volumen, sin mundo, y recorrido a pie
                int H = n(a[6]), ap = n(a[5]), sea = 63, crown = sea + H, floor = crown - (H + 10 + 3) / 4 * 4, la = ap + 18;
                Dam.Shape q = new Dam.Shape(la + 8, la + 8, la, la, crown, sea, floor, ap, -2, 20, a[4].equals("si"), Dams.Kind.valueOf(a[3]));
                long t = System.nanoTime(); var v = Dam.make(q, Long.parseLong(a[7]), com.fallencities.build.Theme.TEMPERATE); System.out.println("DEV volumen " + v.sx + "x" + v.sy + "x" + v.sz + " en " + (System.nanoTime() - t) / 1000000 + " ms " + q);
                walk(v, q);
                boolean broken = q.kind() == Dams.Kind.BROKEN; var wat = net.minecraft.world.level.block.Blocks.WATER.defaultBlockState();
                Shot.Grid g = (x, y, z) -> { var b = v.get(x, y, z); return b != null ? b : y == 0 ? net.minecraft.world.level.block.Blocks.STONE.defaultBlockState() : y < sea - q.base() && (broken || z < Dam.ZC || v.empty(x, y, z)) ? wat : null; };
                int P = q.power(), h = q.hall(), O = q.off(), L = q.outer(), E = q.edge(), T = q.tower();
                double[][] cam = {{34, crown + 16, q.end() + 30, O - 8, P + 6, 8, 70}, {-30, crown + 20, -66, 4, crown - 8, 0, 72}, {E + 20, P + 9, q.end() + 6, O - 8, P + 6, h, 80}, {O + 3, P + 7, h + 12, L + 9, P + 2, h + 4, 90}, {L + 9, P + 8, h + 2, L + 3, P + 6, h + 11, 95}, {L - 5, floor + 2.6, q.curve(L - 5) + 1, 6, floor + 2, q.curve(6) + 1, 85}, {-20, crown + 6, q.curve(-20) + 1, 10, crown + 1, q.curve(10), 80}, {L + 2, P + 5, h - 4, E, P + 4, h - 3, 95}};
                String[] no = {"abajo", "arriba", "central", "sala", "control", "galeria", "calzada", "paso"};
                for (int k = 0; k < cam.length; k++) { double[] c = cam[k]; double dx = c[3] - c[0], dz = c[5] - c[2]; Shot.render(g, new int[]{-20, 0, -60}, new int[]{v.sx + 20, v.sy, v.sz + 60}, new double[]{c[0] + q.left() + .5, c[1] - q.base(), c[2] + Dam.ZC + .5}, Math.toDegrees(Math.atan2(-dx, dz)), Math.toDegrees(Math.atan2(c[1] - c[4], Math.hypot(dx, dz))), c[6], 900, 560, new java.io.File(a[2] + "_" + no[k] + ".png")); }
            }
            case "vistas" -> { // presa vistas prefijo
                Dam.Shape q = d.s; int C = q.crown(), P = q.power(), O = q.off();
                look(l, p, a[2] + "_abajo.png", 30, C + 22, q.end() + 40, O - 6, P + 4, 6, 72);
                look(l, p, a[2] + "_arriba.png", 0, C + 40, -84, 0, C - 12, 0, 72);
                look(l, p, a[2] + "_alto.png", 0, C + 84, 24, 0, P, 22, 80);
                look(l, p, a[2] + "_central.png", q.edge() + 22, P + 12, q.end() + 4, O - 8, P + 5, q.hall(), 80);
                look(l, p, a[2] + "_explanada.png", O + 2, P + 9, q.end() + 14, O - 12, P + 6, q.hall(), 80);
            }
            case "ver" -> look(l, p, a[2], n(a[3]), d(a[4]), n(a[5]), n(a[6]), d(a[7]), n(a[8]), a.length > 9 ? n(a[9]) : 80); // presa ver salida u y v  u y v (alturas: c+N, p+N o absoluta)
            case "sala" -> { Dam.Shape q = d.s; int P = q.power(), h = q.hall(); look(l, p, a[2] + "_sala.png", q.off() + 3, P + 7, h + 12, q.outer() + 9, P + 2, h + 4, 90); look(l, p, a[2] + "_control.png", q.outer() + 9, P + 8, h + 2, q.outer() + 3, P + 6, h + 11, 95); look(l, p, a[2] + "_galeria.png", q.outer() - 5, q.floor() + 2.6, q.curve(q.outer() - 5) + 1, 6, q.floor() + 2, q.curve(6) + 1, 85); }
            case "anda" -> walk(Dam.make(d.s, d.seed, d.theme), d.s);
            case "agua" -> { // presa agua: la primera vez apunta el agua cargada; la segunda dice qué ha cambiado
                Map<Long, String> now = new HashMap<>(); int src = 0, flow = 0, dry = 0;
                for (int x = d.x0 - 24; x <= d.x1 + 24; x++) for (int z = d.z0 - 24; z <= d.z1 + 24; z++) for (int y = d.s.floor() - 6; y <= d.s.crown() + 4; y++) {
                    var f = l.getFluidState(new BlockPos(x, y, z)); if (f.isEmpty()) continue;
                    now.put(new BlockPos(x, y, z).asLong(), f.toString()); if (f.isSource()) src++; else flow++;
                    int u = d.u(x, z), v = d.v(x, z); if (u >= d.s.outer() && u <= d.s.edge() && v > d.s.curve(u) - 3 && v <= d.s.end() && y >= d.s.floor() && !(u > d.s.edge() - 3 && v > d.s.end() - 3)) dry++;
                }
                System.out.println("DEV agua: " + src + " fuentes, " + flow + " corrientes, " + dry + " dentro del muro o de la explanada");
                if (water == null) { water = now; return; }
                int n = 0; StringBuilder b = new StringBuilder();
                Set<Long> all = new HashSet<>(now.keySet()); all.addAll(water.keySet());
                for (long k : all) if (!Objects.equals(now.get(k), water.get(k)) && n++ < 8) { BlockPos q = BlockPos.of(k); b.append(" [u").append(d.u(q.getX(), q.getZ())).append(" y").append(q.getY()).append(" v").append(d.v(q.getX(), q.getZ())).append(' ').append(water.get(k)).append("->").append(now.get(k)).append(']'); }
                System.out.println("DEV agua cambiada: " + n + b); water = now;
            }
            case "nueva" -> water = null;
            case "apoyos" -> { // presa apoyos n: apoyos eléctricos a menos de 300 de cada represa en n celdas, y cuáles tienen la base en el agua
                int n = Integer.parseInt(a[2]), dams = 0, total = 0, wetAll = 0;
                for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) {
                    Dams.Site o = p.dams.built(i, j);
                    if (o == null) continue;
                    dams++;
                    Map<Long, String> all = new LinkedHashMap<>(), bad = new LinkedHashMap<>();
                    Set<PowerLine> lines = new LinkedHashSet<>();
                    for (Grid.Line q : p.grid.around(o.x, o.z, 300)) if (q.built().power() != null) lines.add(q.built().power());
                    for (int x = o.x - 256; x <= o.x + 256; x += 256) for (int z = o.z - 256; z <= o.z + 256; z += 256) {
                        for (Grid.Line q : p.grid.near(x, z)) if (q.built().power() != null) lines.add(q.built().power());
                        for (Road q : p.roadsNear(x, z, 64)) if (q.power != null) lines.add(q.power);
                    }
                    for (PowerLine q : lines) for (var u : q.supports) {
                        if (Math.hypot(u.x() - o.x, u.z() - o.z) > 300) continue;
                        long key = Memo.key(u.x(), u.z()); String t = " " + u.x() + " " + u.z() + " " + u.model() + " " + u.state();
                        all.put(key, t);
                        for (int k = 0; k < 9; k++) if (p.t.exact(u.x() + (k % 3 - 1) * u.model().pad, u.z() + (k / 3 - 1) * u.model().pad) < p.t.sea - 1) { bad.put(key, t); break; }
                    }
                    total += all.size(); wetAll += bad.size();
                    System.out.println("DEV apoyos presa " + i + "," + j + " en " + o.x + " " + o.z + ": " + all.size() + ", en el agua " + bad.size() + bad.values());
                }
                System.out.println("DEV apoyos: " + dams + " represas, " + total + " apoyos, " + wetAll + " en el agua");
            }
            case "troncal" -> troncal(s, l, p, a); // presa troncal x z lado [prefijo]: líneas de la zona, su continuidad, mapa y vistas
            case "fuerza" -> { for (int x = d.x0 - 24 >> 4; x <= d.x1 + 24 >> 4; x++) for (int z = d.z0 - 24 >> 4; z <= d.z1 + 24 >> 4; z++) l.setChunkForced(x, z, true); }
            case "nuclear" -> { // presa nuclear [prefijo] [x z]: líneas de la primera central nuclear, o de la gigante más cercana a x z
                if (a.length > 4) { var c = p.plants.nearest(true, Integer.parseInt(a[3]), Integer.parseInt(a[4]), 5); System.out.println("DEV gigante en " + c.x() + " " + c.z() + ", salida " + c.outlet); lines(s, l, p, a, c.outlet.pos().getX(), c.outlet.pos().getZ()); return; }
                for (int q = 0; q < 6; q++) for (int i = -q; i <= q; i++) for (int j = -q; j <= q; j++) { if (Math.max(Math.abs(i), Math.abs(j)) != q) continue; var c = p.plants.at(i, j); if (c == null) continue; System.out.println("DEV central en " + c.x() + " " + c.z() + ", salida " + c.outlet); lines(s, l, p, a, c.x(), c.z()); return; }
            }
            case "linea" -> lines(s, l, p, a, d.x, d.z); // presa linea [prefijo]: datos de su línea; con prefijo, vistas de la salida, la mitad y el final
        }
    }

    private static void troncal(MinecraftServer s, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        int cx = n(a[2]), cz = n(a[3]), S = n(a[4]);
        long T = System.nanoTime();
        List<Grid.Line> all = p.grid.around(cx, cz, S / 2);
        System.out.printf(Locale.ROOT, "DEV red: %d lineas o trozos, recorridos en %.0f ms%n", all.size(), (System.nanoTime() - T) / 1e6);
        Tokyo k = p.tokyo();
        PowerLine.Support view = null;
        Grid.Built yard = null;
        double near = 1e9;
        for (Grid.Line o : all) {
            float[] x = o.xs(), z = o.zs();
            double d = 1e9;
            for (int i = 0; i < x.length; i += 16) d = Math.min(d, Math.hypot(x[i] - cx, z[i] - cz));
            if (d > S / 2) continue;
            long t = System.nanoTime();
            var b = o.built();
            long ms = (System.nanoTime() - t) / 1_000_000;
            var pw = b.power();
            int up = 0, pairs = 0, joined = 0, tok = 0;
            if (pw != null) {
                var u = pw.supports;
                for (var q : u) { if (q.stands()) up++; if (k != null && k.near(q.x(), q.z(), 0)) tok++; }
                for (int i = 0; i + 1 < u.size(); i++) {
                    pairs++;
                    var i0 = u.get(i); var i1 = u.get(i + 1);
                    for (var w : pw.wires) if (w.drop() == 0 && Math.hypot(w.x0() - i0.x(), w.z0() - i0.z()) < 12 && Math.hypot(w.x1() - i1.x(), w.z1() - i1.z()) < 12) { joined++; break; }
                }
                for (var q : u) if (q.stands() && b.end().startsWith("troncal") && Math.hypot(q.x() - cx, q.z() - cz) < near) { near = Math.hypot(q.x() - cx, q.z() - cz); view = q; }
                if (b.station() != null || b.start() != null) yard = b;
            }
            System.out.printf(Locale.ROOT, "DEV %s desde %d %d, %d bloques, torres %d (en pie %d, en Tokio %d), vanos %d/%d, subestaciones %d, alimentada %b, %d ms%n", b.end(), o.out.x(), o.out.z(), x.length,
                    pw == null ? 0 : pw.supports.size(), up, tok, joined, pairs, (b.station() == null ? 0 : 1) + (b.start() == null ? 0 : 1), b.fed(), ms);
        }
        Conexion.map(p, "red_mapa.png", cx, cz, S, Math.max(4, S / 1000));
        if (a.length < 6) return;
        if (view != null) {
            World.C.clear(); World.run(s, new String[]{"gen", "" + view.x(), "" + view.z(), "9"});
            World.shotAt(l, a[5] + "_torres.png", view.x() + 55, view.g() + 55, view.z() + 70, 142, 20, 85, p);
            World.shotAt(l, a[5] + "_cables.png", view.x() + 22, view.g() + 22, view.z() + 22, 135, -5, 80, p);
        }
        if (yard != null) {
            var st = yard.station() != null ? yard.station() : yard.start();
            int x = (st.x0 + st.x1) / 2, z = (st.z0 + st.z1) / 2;
            World.C.clear(); World.run(s, new String[]{"gen", "" + x, "" + z, "8"});
            World.shotAt(l, a[5] + "_subestacion.png", x + 45, st.g + 38, z + 55, 141, 28, 85, p);
        }
    }

    private static void lines(MinecraftServer s, ServerLevel l, WorldPlan p, String[] a, int cx, int cz) throws Exception {
                long T = System.nanoTime(), T0 = Grid.PLAN.sum(); p.grid.around(cx, cz, 64); System.out.printf(Locale.ROOT, "DEV recorridos de la red hasta ahora %.0f ms, ahora %.0f ms%n", T0 / 1e6, (System.nanoTime() - T) / 1e6);
                for (Grid.Line o : p.grid.around(cx, cz, 200)) {
                    long t = System.nanoTime(), t0 = Grid.PLAN.sum(); float[] x = o.xs(), z = o.zs(); long q = System.nanoTime(); var b = o.built(); Map<String, Integer> k = new TreeMap<>();
                    if (b.power() != null) for (var u : b.power().supports) k.merge(u.state().name(), 1, Integer::sum);
                    System.out.printf(Locale.ROOT, "DEV linea %d bloques, recorrido %.0f ms, torres %.0f ms, %s, cables %d, %s; hacia %s%n", x.length, (q - t) / 1e6, (System.nanoTime() - q) / 1e6, k, b.power() == null ? 0 : b.power().wires.size(), b.end(), o.to == null ? "-" : p.cityAt(o.to).name + " " + o.to.cx() + " " + o.to.cz());
                    if (a.length < 3 || b.power() == null || b.power().supports.isEmpty()) continue;
                    var ss = b.power().supports; int[] at = {0, ss.size() / 2, ss.size() - 1};
                    for (int i = 0; i < 3; i++) {
                        var f = ss.get(at[i]); World.C.clear(); World.run(s, new String[]{"gen", "" + (i == 2 && b.station() != null ? (b.station().x0 + f.x()) / 2 : f.x()), "" + (i == 2 && b.station() != null ? (b.station().z0 + f.z()) / 2 : f.z()), "8"});
                        int e = b.station() == null ? f.x() : (b.station().x0 + b.station().x1) / 2, g = b.station() == null ? f.z() : (b.station().z0 + b.station().z1) / 2;
                        double yw = i == 0 ? Math.toDegrees(Math.atan2(-(cx - f.x()), cz - f.z())) : i == 2 && b.station() != null ? Math.toDegrees(Math.atan2(-(e - f.x()), g - f.z())) : 40, r = Math.toRadians(yw + 25);
                        if (i == 2 && b.station() != null) { double q1 = Math.toRadians(yw + 60); World.shotAt(l, a[2] + "_subestacion.png", e + Math.sin(q1) * 34, b.station().g + 24, g - Math.cos(q1) * 34, yw + 60, 30, 80, p); World.shotAt(l, a[2] + "_llegada.png", e + Math.sin(r + 2.6) * 70, b.station().g + 45, g - Math.cos(r + 2.6) * 70, yw + 25 + 149, 25, 80, p); }
                        World.shotAt(l, a[2] + "_linea" + i + ".png", f.x() + Math.sin(r) * 62, f.g() + 40, f.z() - Math.cos(r) * 62, yw + 25 - 25, 16, 80, p);
                    }
                }
    }

    /** Recorrido a pie: de la calzada a la central y a las galerías. */
    private static void walk(com.fallencities.build.Vox v, Dam.Shape q) {
        var st = new ArrayDeque<int[]>(); boolean[] ok = new boolean[(v.sx + 2) * (v.sz + 2) * (v.sy + 2)]; int[] c0 = {q.left() - 8, q.crown() + 1 - q.base(), q.curve(-8) + Dam.ZC}; st.add(c0); ok[Access.at(v, c0[0], c0[1], c0[2])] = true; Access.spread(v, st, ok, null); 
                int P = q.power() + 1, h = q.hall(), O = q.off(), L = q.outer(), T = q.tower(), c = Dam.ZC;
                int[][] pts = {{0, q.crown() + 1, q.curve(0)}, {T, q.floor() + 1, q.curve(T) + 1}, {T, q.crown() - 11, q.curve(T) + 1}, {T + 3, P, Math.max(q.face(T + 3, P) + 4, q.curve(T) + 13)}, {O + 3, P, h + 5}, {L + 4, P + 5, h + 3}, {L + 4, P, h + 7}, {L + 16, P, h + 19}, {L + 8, P, h - 3}, {q.edge() - 1, P - 2, q.end()}};
                String[] names = {"calzada", "galeria baja", "galeria alta", "salida", "nave", "control", "taller", "patio", "paso", "embarcadero"};
                StringBuilder b = new StringBuilder("DEV a pie:");
                for (int k = 0; k < pts.length; k++) { if (k == 2 && q.upper() == null) continue; boolean any = false; for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) { int x = pts[k][0] + i + q.left(), y = pts[k][1] - q.base(), z = pts[k][2] + j + Dam.ZC; if (v.in(x, y, z)) any |= ok[Access.at(v, x, y, z)]; } b.append(' ').append(names[k]).append(any ? " si" : " NO"); }
                int s0 = q.stair(), n = 0; if (s0 != -999) for (int u = s0 + 1; u < s0 + q.crown() - q.power(); u++) { int y = q.crown() - (u - s0) + 1; boolean any = false; for (int w = 1; w <= 3; w++) for (int k = 0; k <= 1; k++) any |= ok[Access.at(v, u + q.left(), y + k - q.base(), q.face(u, y) + w + c)]; if (!any) n++; }
                b.append(s0 == -999 ? "; sin escalera exterior" : "; escalera exterior " + (n == 0 ? "si" : "NO en " + n));
                System.out.println(b);
        if (b.indexOf("NO") > 0) for (int y : new int[]{q.floor() + 1, q.crown() - 11, q.crown() + 1}) for (int w = -2; w <= 10; w++) { var o = new StringBuilder("CAPA y" + y + " "); for (int u = 0; u <= 14; u++) { int x = u + q.left(), Y = y - q.base(), z = w + q.curve(7) + Dam.ZC; o.append(ok[Access.at(v, x, Y, z)] ? '.' : v.empty(x, Y, z) ? 'o' : '#'); } System.out.println(o); }
            
    }

    private static int n(String s) { return Integer.parseInt(s); }

    private static double d(String s) { return s.startsWith("c") ? d.s.crown() + Double.parseDouble(s.substring(1)) : s.startsWith("p") ? d.s.power() + Double.parseDouble(s.substring(1)) : Double.parseDouble(s); }

    private static void look(ServerLevel l, WorldPlan p, String out, int u, double y, int v, int tu, double ty, int tv, int fov) throws Exception {
        int[] a = d.world(u, v), b = d.world(tu, tv);
        double dx = b[0] - a[0], dz = b[1] - a[1];
        World.shotAt(l, out, a[0] + .5, y, a[1] + .5, Math.toDegrees(Math.atan2(-dx, dz)), Math.toDegrees(Math.atan2(y - ty, Math.hypot(dx, dz))), fov, p);
    }
}
