package com.fallencities.dev;

import com.fallencities.build.*;
import com.fallencities.plan.Isles;
import com.fallencities.plan.WorldPlan;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** El archipiélago griego entero en un volumen, sin generar mundo. Con tools/suelto.sh. Medidas del plano; alto, respecto a la cota del sitio. */
final class Egeo {
    /** Capa de la cota y fondo del mar de mentira. */
    private static final int Y = 34, H = 150;
    private static Vox v;
    private static Isles p;

    static void run(String[] a) throws Exception {
        switch (a[1]) {
            case "haz" -> { // egeo haz semilla [suelo]: lo construye entero, o solo el suelo
                long t = System.nanoTime(); p = Isles.of(Long.parseLong(a[2])); long plan = (System.nanoTime() - t) / 1000000; t = System.nanoTime();
                v = new Vox(Isles.N, H, Isles.N, Y);
                for (int z = 0; z < Isles.N; z++) for (int x = 0; x < Isles.N; x++) { v.set(x, 0, z, "gravel"); GreekGround.column(p, x, z, -Y, (u, y, w, s) -> v.set(u, y + Y, w, s)); }
                long ground = (System.nanoTime() - t) / 1000000; t = System.nanoTime();
                if (a.length < 4) for (GreekTown.Part o : GreekTown.parts(p)) { Vox q = o.make().get().facing(o.turn()); v.paste(q, o.u(), o.y() + Y - q.g, o.v()); }
                var by = new TreeMap<String, Integer>(); for (var o : p.plots) by.merge(o.lot().name(), 1, Integer::sum);
                System.out.println("DEV egeo " + a[2] + ": plano " + plan + " ms, suelo " + ground + " ms, piezas " + (System.nanoTime() - t) / 1000000 + " ms; " + p.isles.size() + " islas (" + p.isles.stream().filter(o -> !o.joined).count() + " sueltas), " + p.bridges.size() + " puentes, " + p.plots.size() + " solares " + by + ", peñón " + p.ky + ", rotores " + v.tags.values().stream().filter(o -> o.contains("NeoForgeData")).count() + ", muelle " + p.dockU + " " + p.dockV);
            }
            case "cuenta" -> { // egeo cuenta n: qué sale en n semillas
                for (int k = 0; k < Integer.parseInt(a[2]); k++) { long t = System.nanoTime(); Isles q = Isles.of(k * 7919L + 5); System.out.println("DEV egeo " + (k * 7919L + 5) + ": " + q.isles.size() + " islas, sueltas " + q.isles.stream().filter(o -> !o.joined).count() + " de " + q.isles.stream().map(o -> o.shape + "<" + o.side() + (o.joined ? "" : "!")).toList() + ", solares " + q.plots.size() + ", peñón " + q.ky + ", " + (System.nanoTime() - t) / 1000000 + " ms"); }
            }
            case "foto" -> { // egeo foto salida u alto v  u alto v [fov]
                double[] c = new double[6]; for (int k = 0; k < 6; k++) c[k] = Double.parseDouble(a[3 + k]) + (k % 3 == 1 ? Y : .5);
                double dx = c[3] - c[0], dy = c[1] - c[4], dz = c[5] - c[2]; BlockState w = Blocks.WATER.defaultBlockState(); Vox q = v;
                Shot.render((x, y, z) -> { BlockState b = q.get(x, y, z); return b == null ? y < Y ? w : null : b.isAir() ? null : b; }, new int[]{-150, 0, -150}, new int[]{Isles.N + 150, H, Isles.N + 150}, new double[]{c[0], c[1], c[2]},
                        Math.toDegrees(Math.atan2(-dx, dz)), Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))), a.length > 9 ? Double.parseDouble(a[9]) : 70, 1200, 760, new File(a[2]));
            }
            case "plano" -> { // egeo plano salida: tipos de columna y alturas
                int k = 3; int[] col = {0x7a8a6a, 0xd0c080, 0x808080, 0xff8800, 0xffffff, 0xe0a0ff, 0xb0b0c0, 0xe8e0d0, 0x50b040, 0xf0f060, 0xff4400, 0x9090a0};
                var im = new BufferedImage(Isles.N * k, Isles.N * k, BufferedImage.TYPE_INT_RGB);
                for (int z = 0; z < Isles.N * k; z++) for (int x = 0; x < Isles.N * k; x++) {
                    int u = x / k, w = z / k, y = p.y(u, w), c = y < 0 ? 0x2050a0 : col[p.kind(u, w)]; double f = y < 0 ? Math.max(.3, 1 + y / 40.) : .55 + Math.min(.45, y / 90.);
                    if (y >= 0 && p.y(u + 1, w) != y) f *= .75; for (var b : p.bridges) { int[] q = b.at(u, w); if (q != null && y < b.deck(q[0]) - 1) { c = 0xff80c0; f = 1; } }
                    im.setRGB(x, z, (int) ((c >> 16 & 255) * f) << 16 | (int) ((c >> 8 & 255) * f) << 8 | (int) ((c & 255) * f));
                }
                var g = im.createGraphics(); g.setColor(java.awt.Color.BLACK); for (var o : p.plots) g.drawString(o.lot().name().substring(0, 2), o.u() * k + 2, o.v() * k + 14);
                javax.imageio.ImageIO.write(im, "png", new File(a[2]));
            }
            case "corte" -> { // egeo corte u v u v y y: bloques columna a columna
                for (int z = Integer.parseInt(a[3]); z <= Integer.parseInt(a[5]); z++) for (int x = Integer.parseInt(a[2]); x <= Integer.parseInt(a[4]); x++) {
                    var l = new StringBuilder("DEV corte " + x + " " + z + " tipo " + p.kind(x, z) + " cota " + p.y(x, z));
                    for (int y = Integer.parseInt(a[6]); y <= Integer.parseInt(a[7]); y++) { BlockState t = v.get(x, Y + y, z); l.append(' ').append(y).append(':').append(t == null || t.isAir() ? "" : t.getBlock().getDescriptionId().replaceAll(".*\\.", "")); }
                    System.out.println(l);
                }
            }
            case "pie" -> { // egeo pie: desde la punta del muelle, a qué islas, puertas y lugares se llega andando
                boolean[] ok = new boolean[(v.sx + 2) * (v.sz + 2) * (v.sy + 2)]; var q = new ArrayDeque<int[]>(); int[] c = {p.dockU, Y + 2, p.dockV};
                q.add(c); ok[Access.at(v, c[0], c[1], c[2])] = true; var seen = new ArrayList<int[]>(); Access.spread(v, q, ok, seen);
                int[] n = new int[p.isles.size()];
                for (int[] s : seen) if (s[1] > Y + 3) for (int k = 0; k < n.length; k++) { var o = p.isles.get(k); if (Math.hypot(s[0] - o.cx, s[2] - o.cz) < o.r * .8) n[k]++; }
                System.out.println("DEV egeo pie: " + seen.size() + " sitios; por isla " + Arrays.toString(n));
                if (a.length > 4) for (int z = Integer.parseInt(a[3]); z <= Integer.parseInt(a[5]); z++) { // egeo pie u v u v: mapa de lo alcanzado, con la altura y el bloque a los pies donde no
                    var l = new StringBuilder("DEV " + z + " ");
                    for (int x = Integer.parseInt(a[2]); x <= Integer.parseInt(a[4]); x++) { int h = -1; for (int y = 1; y < v.sy; y++) if (ok[Access.at(v, x, y, z)]) h = y - Y; BlockState t = v.get(x, Y + p.y(x, z) + 1, z);
                        l.append(h >= 0 ? String.format("%4d", h) : " " + (t == null || t.isAir() ? "..." : t.getBlock().getDescriptionId().replaceAll(".*\\.", "").substring(0, 3))); }
                    System.out.println(l);
                }
                int doors = 0; var bad = new ArrayList<String>(); int barrels = 0; var far = new ArrayList<String>(); int spawners = 0;
                for (var o : p.plots) {
                    int d = o.dir(), w = (d & 1) == 0 ? o.d() : o.w(), e = (d & 1) == 0 ? o.w() : o.d(); boolean in = false;
                    for (int x = o.u(); x < o.u() + w; x++) for (int z = o.v(); z < o.v() + e; z++) for (int y = 1; y < 3; y++) in |= ok[Access.at(v, x, Y + o.y() + y, z)];
                    if (in) doors++; else {
                        var l = new StringBuilder(); // delante y detrás de la puerta: sitio alcanzado y bloque a los pies y a la cabeza
                        for (int z = -3; z < 3; z++) { int[] f = GreekTown.at(o, o.door(), z); l.append(' ').append(ok[Access.at(v, f[0], Y + o.y() + 1, f[1])] ? "SI" : "no"); for (int y = 1; y < 3; y++) { BlockState t = v.get(f[0], Y + o.y() + y, f[1]); l.append(':').append(t == null || t.isAir() ? "" : t.getBlock().getDescriptionId().replaceAll(".*\\.", "")); } }
                        bad.add("\n   " + o.lot() + "@" + o.u() + "," + o.y() + "," + o.v() + l);
                    }
                }
                for (int y = 1; y < v.sy - 2; y++) for (int z = 1; z < v.sz - 1; z++) for (int x = 1; x < v.sx - 1; x++) {
                    BlockState b = v.get(x, y, z); if (b == null) continue;
                    if (b.is(Blocks.SPAWNER)) spawners++;
                    if (b.is(Blocks.BARREL)) { barrels++; boolean near = false; for (int e = -2; e <= 2; e++) for (int f = -2; f <= 2; f++) for (int g = -2; g <= 1; g++) near |= v.in(x + e, y + g, z + f) && ok[Access.at(v, x + e, y + g, z + f)]; if (!near) far.add(x + "," + (y - Y) + "," + z); }
                }
                System.out.println("DEV egeo pie: solares con entrada " + doors + " de " + p.plots.size() + " " + bad + "; barriles " + barrels + ", sin llegar " + far.size() + " " + far.subList(0, Math.min(12, far.size())) + "; generadores " + spawners);
            }
        }
    }

    /** Sobre el mundo generado, después de hito ir y hito gen. */
    static void run(MinecraftServer m, ServerLevel l, WorldPlan w, String[] a) throws Exception {
        p = Isles.of(Hito.s.seed); var main = p.isles.get(0);
        switch (a[1]) {
            case "anda" -> { // egeo anda: del muelle a la puerta de la iglesia y a un solar de cada isla
                var q = new StringBuilder("costa anda " + p.dockU + " 1 " + p.dockV); var what = new ArrayList<String>();
                for (var o : p.plots) if (o.lot() == Isles.Lot.CHURCH) { int[] c = GreekTown.at(o, o.door(), -1); q.append(" " + c[0] + " " + o.y() + " " + c[1]); what.add("iglesia"); }
                for (var i : p.isles) { Isles.Plot n = null; double d = 1e9; for (var o : p.plots) { double e = Math.hypot(o.u() + 4 - i.cx, o.v() + 4 - i.cz); if (e < d && o.y() < p.ky) { d = e; n = o; } } int[] c = GreekTown.at(n, n.door(), -1); q.append(" " + c[0] + " " + n.y() + " " + c[1]); what.add("" + i.shape); }
                System.out.println("DEV egeo mundo, semilla " + Hito.s.seed + ": destinos " + what); Costa.run(l, w, q.toString().split(" "));
            }
            case "vistas" -> { // egeo vistas prefijo: desde el aire, desde el agua, la iglesia, un puente y un par de calles
                String s = a[2]; double u = p.dockU, v = p.dockV;
                see(m, l, w, s + "_aire1", u - 150, 110, v - 90, 200, 5, 190, 80); see(m, l, w, s + "_aire2", 390, 90, 330, 190, 10, 190, 80);
                see(m, l, w, s + "_agua", u + 25, 6, v - 35, main.cx, 28, main.cz, 80); see(m, l, w, s + "_puerto", u, 4, v + 2, main.cx, 22, main.cz, 85);
                for (var o : p.plots) if (o.lot() == Isles.Lot.CHURCH) { int[] c = GreekTown.at(o, 6, -30), d = GreekTown.at(o, 6, 5); see(m, l, w, s + "_iglesia", c[0], o.y() + 8, c[1], d[0], o.y() + 8, d[1], 80); }
                var b = p.bridges.get(0); int n = b.n() / 2; see(m, l, w, s + "_puente", b.u() + Isles.DX[b.dir()] * n + 38 * Isles.DZ[b.dir()], 7, b.v() + Isles.DZ[b.dir()] * n - 38 * Math.abs(Isles.DX[b.dir()]), b.u() + Isles.DX[b.dir()] * n, 6, b.v() + Isles.DZ[b.dir()] * n, 85);
            }
            case "calles" -> { // egeo calles prefijo n: los n tramos de calle con más vista recta, separados
                var made = new ArrayList<int[]>();
                for (int k = 0; k < Integer.parseInt(a[3]); k++) {
                    int[] best = null;
                    for (int z = 5; z < Isles.N - 5; z++) for (int x = 5; x < Isles.N - 5; x++) for (int d = 0; d < 4; d++) {
                        int n = 0; while (n < 40 && way(p.kind(x + Isles.DX[d] * n, z + Isles.DZ[d] * n)) && Math.abs(p.y(x + Isles.DX[d] * n, z + Isles.DZ[d] * n) - p.y(x, z)) <= n) n++;
                        boolean far = n > 3; for (int[] o : made) far &= Math.hypot(o[0] - x, o[1] - z) > 40;
                        if (far && (best == null || n > best[3])) best = new int[]{x, z, d, n};
                    }
                    if (best == null) return; made.add(best); int y = p.y(best[0], best[1]);
                    see(m, l, w, a[2] + (k + 1), best[0], y + 2.6, best[1], best[0] + Isles.DX[best[2]] * 12, y + 3, best[1] + Isles.DZ[best[2]] * 12, 90);
                }
            }
            case "molino" -> { // egeo molino salida: la persona de prueba y la cámara, delante del primero que gira
                for (var o : p.plots) if (o.lot() == Isles.Lot.MILL && GreekTown.spins(p, o)) {
                    int[] h = GreekTown.hub(o), c = GreekTown.at(o, 9, -20); Molino.run(l, new String[]{"molino", "cerca", "" + c[0], "" + (o.y() + 3), "" + c[1]});
                    see(m, l, w, a[2], c[0], o.y() + 20, c[1], h[0], h[1], h[2], 75); return;
                }
            }
        }
    }

    private static boolean way(int k) { return k == Isles.STREET || k == Isles.PLAZA || k == Isles.STAIR; }

    private static void see(MinecraftServer m, ServerLevel l, WorldPlan w, String out, double... c) throws Exception {
        var o = new ArrayList<String>(List.of("hito", "ver", out + ".png")); for (int k = 0; k < c.length; k++) o.add(k == 1 || k == 4 ? "" + c[k] : "" + (int) Math.round(c[k])); Hito.run(m, l, w, o.toArray(new String[0]));
    }

    private Egeo() {}
}
