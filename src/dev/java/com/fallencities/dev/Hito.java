package com.fallencities.dev;

import com.fallencities.Struct;
import com.fallencities.gen.LandmarkGen;
import com.fallencities.plan.*;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** Pruebas de las estructuras de plan/Landmarks. Las alturas son relativas a su cota g; u y v, las de su plano (frente al norte, v = 0). */
final class Hito {
    static Landmarks.Spot s;

    static void run(MinecraftServer m, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        switch (a[1]) {
            case "ir" -> { // hito ir TIPO [x z]: elige la más cercana
                long t = System.nanoTime();
                s = p.landmarks.nearest(Struct.valueOf(a[2]), a.length > 4 ? Integer.parseInt(a[3]) : 0, a.length > 4 ? Integer.parseInt(a[4]) : 0, 6);
                System.out.println("DEV hito " + a[2] + (s == null ? " ninguno" : " en " + s.x + " " + s.g + " " + s.z + " frente " + s.front + " llegada " + s.arrival().toShortString()) + " en " + (System.nanoTime() - t) / 1000000 + " ms");
            }
            case "tentaculos" -> { // hito tentaculos k: el k-ésimo pozo con tentáculos que se encuentra
                Set<Long> seen = new HashSet<>();
                int k = Integer.parseInt(a[2]), with = 0;
                Landmarks.Spot q = null;
                for (int d = 0; d < 60 && q == null; d++) {
                    var o = p.landmarks.nearest(Struct.ABYSS, (d % 8 - 4) * 5000, (d / 8 - 4) * 5000, 6);
                    if (o != null && seen.add(o.seed) && com.fallencities.gen.AbyssTentacles.grows(o.seed) && with++ == k) q = o;
                }
                s = q;
                System.out.println("DEV tentáculos: " + with + " de " + seen.size() + " pozos mirados" + (q == null ? "" : "; elegido en " + q.x + " " + q.g + " " + q.z + " frente " + q.front));
            }
            case "gen" -> { // hito gen [margen en bloques]
                if (s == null) return;
                int e = a.length > 2 ? Integer.parseInt(a[2]) : 24, k = s.type.ordinal();
                LandmarkGen.NANOS.set(k, 0); LandmarkGen.CHUNKS.set(k, 0);
                World.run(m, new String[]{"gen", "" + s.x, "" + s.z, "" + ((Math.max(s.type.hw, s.type.hd) + e) / 16 + 1)});
                System.out.printf(Locale.ROOT, "DEV hito %s: %d chunks, %.2f ms cada uno%n", s.type, LandmarkGen.CHUNKS.get(k), LandmarkGen.NANOS.get(k) / 1e6 / Math.max(1, LandmarkGen.CHUNKS.get(k)));
            }
            case "puente" -> { // hito puente WHOLE|BROKEN|DRY [n] [ladera] elige el más cercano de ese estado y genera su franja; hito puente pie lo cruza andando
                if (a[2].equals("vistas")) { if (s != null) Puente.views(l, p, s); }
                else if (!a[2].equals("pie")) { Hito.s = Puente.find(p, com.fallencities.plan.Strait.State.valueOf(a[2]), a.length > 3 ? Integer.parseInt(a[3]) : 2, a.length > 4 && a[4].equals("ladera")); if (Hito.s != null) Puente.gen(l, Hito.s); }
                else if (s != null) Puente.walk(l, p, s);
            }
            case "ver" -> { // hito ver salida u alto v  u alto v [fov]: desde el primer punto hacia el segundo
                if (s == null) return;
                double[] c = at(a, 3), d = at(a, 6);
                double x = d[0] - c[0], y = c[1] - d[1], z = d[2] - c[2];
                World.shotAt(l, a[2], c[0], c[1], c[2], Math.toDegrees(Math.atan2(-x, z)), Math.toDegrees(Math.atan2(y, Math.hypot(x, z))), a.length > 9 ? Double.parseDouble(a[9]) : 75, p);
            }
            case "seco" -> World.clear = a.length < 3 || !a[2].equals("0"); // hito seco [0]: vistas sin agua
            case "estanco" -> { // hito estanco: en lo generado, agua al lado o encima de una celda de aire, por debajo del mar
                if (s == null) return;
                int w = s.sizeX(), d = s.sizeZ(), lo = s.g - 14, h = s.sea - lo, n = 0, dry = 0; byte[] k = new byte[w * d * h]; var b = new StringBuilder();
                for (int cx = s.x0 >> 4; cx <= s.x0 + w - 1 >> 4; cx++) for (int cz = s.z0 >> 4; cz <= s.z0 + d - 1 >> 4; cz++) {
                    var c = l.getChunk(cx, cz);
                    for (int x = Math.max(s.x0, cx << 4); x < Math.min(s.x0 + w, (cx << 4) + 16); x++) for (int z = Math.max(s.z0, cz << 4); z < Math.min(s.z0 + d, (cz << 4) + 16); z++) for (int y = 0; y < h; y++) {
                        var q = c.getBlockState(new net.minecraft.core.BlockPos(x, lo + y, z)); k[(y * d + z - s.z0) * w + x - s.x0] = (byte) (q.isAir() ? 1 : !q.getFluidState().isEmpty() ? 2 : 0);
                    }
                }
                for (int y = 0; y < h; y++) for (int z = 1; z < d - 1; z++) for (int x = 1; x < w - 1; x++) {
                    int i = (y * d + z) * w + x;
                    if (k[i] != 1) continue;
                    dry++;
                    if (k[i - 1] == 2 || k[i + 1] == 2 || k[i - w] == 2 || k[i + w] == 2 || y < h - 1 && k[i + w * d] == 2) { if (n++ < 12) { int[] o = s.local(s.x0 + x, s.z0 + z); b.append(' ').append(o[0]).append(',').append(lo + y - s.g).append(',').append(o[1]); } }
                }
                System.out.println("DEV estanco: aire " + dry + ", con agua al lado o encima " + n + b);
            }
            case "aire" -> { // hito aire [margen]: en lo generado, celdas de aire bajo el nivel del mar con agua al lado, encima o debajo
                if (s == null) return;
                int m2 = a.length > 2 ? Integer.parseInt(a[2]) : 0, x0 = s.x0 - m2, z0 = s.z0 - m2, w = s.sizeX() + 2 * m2, d = s.sizeZ() + 2 * m2, lo = s.sea - 18, h = s.sea - lo + 1, n = 0; // la última capa solo sirve de vecina
                byte[] k = new byte[w * d * h]; var b = new StringBuilder(); int[] per = new int[h];
                for (int cx = x0 >> 4; cx <= x0 + w - 1 >> 4; cx++) for (int cz = z0 >> 4; cz <= z0 + d - 1 >> 4; cz++) {
                    var c = l.getChunk(cx, cz);
                    for (int x = Math.max(x0, cx << 4); x < Math.min(x0 + w, (cx << 4) + 16); x++) for (int z = Math.max(z0, cz << 4); z < Math.min(z0 + d, (cz << 4) + 16); z++) for (int y = 0; y < h; y++) {
                        var q = c.getBlockState(new net.minecraft.core.BlockPos(x, lo + y, z)); k[(y * d + z - z0) * w + x - x0] = (byte) (q.isAir() ? 1 : q.getBlock() == net.minecraft.world.level.block.Blocks.WATER ? 2 : 0);
                    }
                }
                // celdas de aire que tocan agua, agrupadas en manchas: las grandes primero
                boolean[] wetAir = new boolean[k.length];
                for (int y = 0; y < h - 1; y++) for (int z = 1; z < d - 1; z++) for (int x = 1; x < w - 1; x++) {
                    int i = (y * d + z) * w + x;
                    if (k[i] != 1 || !(k[i - 1] == 2 || k[i + 1] == 2 || k[i - w] == 2 || k[i + w] == 2 || k[i + w * d] == 2 && lo + y + 1 < s.sea || y > 0 && k[i - w * d] == 2)) continue;
                    wetAir[i] = true; per[y]++; n++;
                }
                java.util.List<int[]> spots = new java.util.ArrayList<>(); // {celdas, x0, y0, z0, x1, y1, z1}
                for (int i = 0; i < k.length; i++) {
                    if (!wetAir[i]) continue;
                    int[] q = {0, w, h, d, 0, 0, 0}; java.util.ArrayDeque<Integer> go = new java.util.ArrayDeque<>(); go.add(i); wetAir[i] = false;
                    while (!go.isEmpty()) {
                        int c2 = go.poll(), x = c2 % w, z = c2 / w % d, y = c2 / w / d;
                        q[0]++; q[1] = Math.min(q[1], x); q[2] = Math.min(q[2], y); q[3] = Math.min(q[3], z); q[4] = Math.max(q[4], x); q[5] = Math.max(q[5], y); q[6] = Math.max(q[6], z);
                        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) { int o = c2 + dx + dz * w + dy * w * d; if (o >= 0 && o < k.length && wetAir[o]) { wetAir[o] = false; go.add(o); } }
                    }
                    spots.add(q);
                }
                spots.sort((p1, p2) -> p2[0] - p1[0]);
                for (int[] q : spots.subList(0, Math.min(14, spots.size()))) {
                    int[] m0 = s.local(x0 + q[1], z0 + q[3]), m1 = s.local(x0 + q[4], z0 + q[6]);
                    b.append(" [").append(q[0]).append(": u").append(Math.min(m0[0], m1[0])).append("..").append(Math.max(m0[0], m1[0])).append(" v").append(Math.min(m0[1], m1[1])).append("..").append(Math.max(m0[1], m1[1])).append(" y").append(lo + q[2] - s.sea).append("..").append(lo + q[5] - s.sea).append(']');
                }
                var t2 = new StringBuilder();
                for (int y = 0; y < h - 1; y++) if (per[y] > 0) t2.append(' ').append(lo + y - s.sea).append(':').append(per[y]);
                System.out.println("DEV aire bajo el mar junto a agua: " + n + " en " + spots.size() + " manchas (por altura" + t2 + ")" + b);
            }
            case "tubo" -> { // hito tubo u alto v: recorre las uniones de tuberías de Create desde esa celda y dice hasta dónde llega y dónde se corta
                if (s == null) return;
                int[] c = s.world(Integer.parseInt(a[2]), Integer.parseInt(a[4]));
                var start = new net.minecraft.core.BlockPos(c[0], s.g + Integer.parseInt(a[3]), c[1]);
                java.util.Set<net.minecraft.core.BlockPos> seen = new java.util.HashSet<>(); java.util.ArrayDeque<net.minecraft.core.BlockPos> go = new java.util.ArrayDeque<>(); var b = new StringBuilder();
                if (pipe(l.getBlockState(start)) != null) { go.add(start); seen.add(start); }
                else System.out.println("DEV tubo: en la salida hay " + l.getBlockState(start));
                int[] lo = {9999, 9999}, hi = {-9999, -9999}; int cut = 0;
                while (!go.isEmpty()) {
                    var o = go.poll(); int[] q = s.local(o.getX(), o.getZ());
                    for (int k = 0; k < 2; k++) { lo[k] = Math.min(lo[k], q[k]); hi[k] = Math.max(hi[k], q[k]); }
                    var st = l.getBlockState(o);
                    for (var d : net.minecraft.core.Direction.values()) {
                        if (!pipe(st).contains(d)) continue;
                        var n = o.relative(d); var on = pipe(l.getBlockState(n));
                        if (on != null && on.contains(d.getOpposite())) { if (seen.add(n)) go.add(n); }
                        else if (on != null || l.getBlockState(n).isAir()) { cut++; int[] u = s.local(n.getX(), n.getZ()); if (cut <= 16) b.append(' ').append(u[0]).append(',').append(n.getY() - s.g).append(',').append(u[1]); }
                    }
                }
                System.out.println("DEV tubo: " + seen.size() + " tramos unidos, u " + lo[0] + ".." + hi[0] + " v " + lo[1] + ".." + hi[1] + "; extremos sueltos " + cut + b);
            }
            case "macizo" -> { // hito macizo: compara lo generado con las piezas del sitio y busca huecos sin pared definida
                if (s == null || !(s.cache instanceof com.fallencities.gen.Pieces q)) return;
                java.util.Map<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState> plan = new java.util.HashMap<>();
                for (var c : q.all) { var v = c.vox(); for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) { var b = v.get(x, y, z); if (b != null) plan.put(new net.minecraft.core.BlockPos(c.x0 + x, c.y - v.g + y, c.z0 + z), b); } }
                int hole = 0, wet = 0, full = 0, open = 0; var b = new StringBuilder();
                for (var e : plan.entrySet()) {
                    var o = e.getKey(); var want = e.getValue(); var is = l.getBlockState(o); String bad = null;
                    if (want.isAir()) { if (!is.getFluidState().isEmpty()) { wet++; bad = "agua"; } else if (is.isSolidRender(l, o)) { full++; bad = "lleno"; } }
                    else if (want.getFluidState().isEmpty() && (is.isAir() || !is.getFluidState().isEmpty() && is.liquid())) { hole++; bad = "falta"; }
                    if (bad == null && !want.isSolid() && o.getY() < s.g - 2) for (var d : net.minecraft.core.Direction.values()) if (!plan.containsKey(o.relative(d)) && !l.getBlockState(o.relative(d)).isSolidRender(l, o.relative(d))) { open++; bad = "abierto"; break; }
                    if (bad != null && b.length() < 900) { int[] u = s.local(o.getX(), o.getZ()); b.append(' ').append(bad).append(' ').append(u[0]).append(',').append(o.getY() - s.g).append(',').append(u[1]).append(want.isAir() ? "" : ":" + com.fallencities.build.B.key(want)); }
                }
                System.out.println("DEV macizo: " + plan.size() + " celdas; faltan " + hole + ", agua " + wet + ", llenas " + full + ", abiertas " + open + b);
                for (var c : q.all) System.out.println("DEV pieza a " + (c.y - s.g) + " de " + (c.x1 - c.x0 + 1) + "x" + (c.z1 - c.z0 + 1));
            }
            case "derinkuyu" -> Antiguas.world(l, s, p, a.length > 2); // hito derinkuyu [fotos]: lo generado frente a su plano, y recorrido a pie
            case "cuenta" -> { // hito cuenta TIPO n: cuántas hay en n celdas a la redonda
                Struct k = Struct.valueOf(a[2]); int n = Integer.parseInt(a[3]), c = 0; long t = System.nanoTime(); java.util.Set<Landmarks.Spot> q = new java.util.HashSet<>();
                for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) { var o = p.landmarks.at(k, i, j); if (o != null) { c++; System.out.println("DEV   " + o.x + " " + o.g + " " + o.z); } }
                System.out.println("DEV hito " + k + ": " + c + " en " + 4 * n * n + " celdas, " + (System.nanoTime() - t) / 1000000 + " ms");
            }
            case "sitio" -> { // hito sitio TIPO n: tiempo de buscar sitio en cada celda, sin sorteo ni carreteras, y cuántas tienen
                Struct k = Struct.valueOf(a[2]); int n = Integer.parseInt(a[3]), c = 0, g = k.gap(); long all = 0, worst = 0, city = System.nanoTime();
                for (int x = -n * g; x < n * g; x += 500) for (int z = -n * g; z < n * g; z += 500) p.inCity(x, z, 0); // lo que cuesta situar las ciudades no es suyo
                city = System.nanoTime() - city;
                var f = Landmarks.class.getDeclaredMethod("field", Struct.class, int.class, int.class); f.setAccessible(true);
                for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) { long t = System.nanoTime(); if (f.invoke(p.landmarks, k, i, j) != null) c++; t = System.nanoTime() - t; all += t; worst = Math.max(worst, t); }
                System.out.println("DEV sitio " + k + ": caben en " + c + " de " + 4 * n * n + " celdas; media " + all / 1000000 / (4 * n * n) + " ms, peor " + worst / 1000000 + " ms (ciudades aparte, " + city / 1000000 + ")");
            }
            default -> System.out.println("DEV hito: ir, gen, ver, cuenta");
        }
    }

    /** Hacia dónde está unida una tubería de Create, o null si no es una. */
    private static java.util.Set<net.minecraft.core.Direction> pipe(net.minecraft.world.level.block.state.BlockState st) {
        if (!net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock()).toString().equals("create:fluid_pipe")) return null;
        var o = java.util.EnumSet.noneOf(net.minecraft.core.Direction.class);
        for (var p : st.getProperties()) for (var d : net.minecraft.core.Direction.values()) if (p.getName().equals(d.getName()) && st.getValue(p).toString().equals("true")) o.add(d);
        return o;
    }

    private static double[] at(String[] a, int k) { int[] q = s.world(Integer.parseInt(a[k]), Integer.parseInt(a[k + 2])); return new double[]{q[0] + .5, s.g + Double.parseDouble(a[k + 1]), q[1] + .5}; }
}
