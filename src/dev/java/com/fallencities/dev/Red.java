package com.fallencities.dev;

import com.fallencities.plan.*;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** Pruebas de la red eléctrica: red troncal x z lado [prefijo] | red nuclear [prefijo] [x z]. */
final class Red {
    static void run(MinecraftServer s, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        switch (a[1]) {
            case "troncal" -> troncal(s, l, p, a); // líneas de la zona, su continuidad, mapa y vistas
            case "nuclear" -> { // red nuclear [prefijo] [x z]: líneas de la primera central nuclear, o de la gigante más cercana a x z
                if (a.length > 4) { var c = p.plants.nearest(true, Integer.parseInt(a[3]), Integer.parseInt(a[4]), 5); System.out.println("DEV gigante en " + c.x() + " " + c.z() + ", salida " + c.outlet); lines(s, l, p, a, c.outlet.pos().getX(), c.outlet.pos().getZ()); return; }
                for (int q = 0; q < 6; q++) for (int i = -q; i <= q; i++) for (int j = -q; j <= q; j++) { if (Math.max(Math.abs(i), Math.abs(j)) != q) continue; var c = p.plants.at(i, j); if (c == null) continue; System.out.println("DEV central en " + c.x() + " " + c.z() + ", salida " + c.outlet); lines(s, l, p, a, c.x(), c.z()); return; }
            }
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
                int nth = 0;
                com.fallencities.gen.GridGen.NANOS.reset(); com.fallencities.gen.GridGen.CHUNKS.reset();
                for (Grid.Line o : p.grid.around(cx, cz, 200)) {
                    long t = System.nanoTime(), t0 = Grid.PLAN.sum(); float[] x = o.xs(), z = o.zs(); long q = System.nanoTime(); var b = o.built(); Map<String, Integer> k = new TreeMap<>();
                    if (b.power() != null) for (var u : b.power().supports) k.merge(u.state().name(), 1, Integer::sum);
                    System.out.printf(Locale.ROOT, "DEV linea %d bloques, recorrido %.0f ms, torres %.0f ms, %s, cables %d, %s; hacia %s%n", x.length, (q - t) / 1e6, (System.nanoTime() - q) / 1e6, k, b.power() == null ? 0 : b.power().wires.size(), b.end(), o.to == null ? "-" : p.cityAt(o.to).name + " " + o.to.cx() + " " + o.to.cz());
                    if (a.length < 3 || b.power() == null || b.power().supports.isEmpty()) continue;
                    String name = a[2] + (nth++ == 0 ? "" : nth);
                    var ss = b.power().supports; int[] at = {0, ss.size() / 2, ss.size() - 1};
                    for (int i = 0; i < 3; i++) {
                        var f = ss.get(at[i]); World.C.clear(); World.run(s, new String[]{"gen", "" + (i == 2 && b.station() != null ? (b.station().x0 + f.x()) / 2 : f.x()), "" + (i == 2 && b.station() != null ? (b.station().z0 + f.z()) / 2 : f.z()), "8"});
                        int e = b.station() == null ? f.x() : (b.station().x0 + b.station().x1) / 2, g = b.station() == null ? f.z() : (b.station().z0 + b.station().z1) / 2;
                        double yw = i == 0 ? Math.toDegrees(Math.atan2(-(cx - f.x()), cz - f.z())) : i == 2 && b.station() != null ? Math.toDegrees(Math.atan2(-(e - f.x()), g - f.z())) : 40, r = Math.toRadians(yw + 25);
                        if (i == 2 && b.station() != null) { double q1 = Math.toRadians(yw + 60); World.shotAt(l, name + "_subestacion.png", e + Math.sin(q1) * 34, b.station().g + 24, g - Math.cos(q1) * 34, yw + 60, 30, 80, p); World.shotAt(l, name + "_llegada.png", e + Math.sin(r + 2.6) * 70, b.station().g + 45, g - Math.cos(r + 2.6) * 70, yw + 25 + 149, 25, 80, p); }
                        World.shotAt(l, name + "_linea" + i + ".png", f.x() + Math.sin(r) * 62, f.g() + 40, f.z() - Math.cos(r) * 62, yw + 25 - 25, 16, 80, p);
                    }
                }
                System.out.printf(Locale.ROOT, "DEV red propia: %d chunks, %.2f ms cada uno%n", com.fallencities.gen.GridGen.CHUNKS.sum(), com.fallencities.gen.GridGen.NANOS.sum() / 1e6 / Math.max(1, com.fallencities.gen.GridGen.CHUNKS.sum()));
    }

    private static int n(String s) { return Integer.parseInt(s); }
}
