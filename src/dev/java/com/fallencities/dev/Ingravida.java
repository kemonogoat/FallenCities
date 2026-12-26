package com.fallencities.dev;

import com.fallencities.build.B;
import com.fallencities.gen.FloatProbe;
import com.fallencities.plan.*;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;

/**
 * La ciudad desconocida sin servidor, con el terreno de vanilla: «clase com.fallencities.dev.Ingravida» en un guion suelto. Lee las órdenes del archivo
 * de -Dfc.orden: semilla n | lista | mide radio | ver salida dx alto dz dx alto dz [fov] | tipo (tipo o postura) salida | sube salida | sale salida.
 */
public final class Ingravida {
    private static WorldPlan p;
    private static City c;
    private static Floating f;
    private static ChunkGenerator g;
    private static final Map<Long, ChunkAccess> C = new HashMap<>();

    public static void go() throws Exception {
        for (String s : Files.readAllLines(Path.of(System.getProperty("fc.orden")))) if (!s.isBlank() && !s.startsWith("#")) run(s.trim().split("\\s+"));
        System.out.printf(Locale.ROOT, "DEV ingravida: %d chunks, CityGen %.1f ms cada uno; de ellos, lo que flota %.1f%n", FloatProbe.n, FloatProbe.all / 1e6 / Math.max(1, FloatProbe.n - 40), FloatProbe.own / 1e6 / Math.max(1, FloatProbe.n - 40));
    }

    private static void run(String[] a) throws Exception {
        switch (a[0]) {
            case "semilla" -> {
                C.clear();
                p = Offline.plan(Long.parseLong(a[1]));
                var o = WorldPlan.class.getDeclaredField("cur"); o.setAccessible(true); o.set(null, p);
                var q = WorldPlan.class.getDeclaredField("gen"); q.setAccessible(true); g = (ChunkGenerator) q.get(p);
                c = Fate.nearest(p, k -> k == Fate.UNKNOWN, 0, 0, 16);
                long t = System.nanoTime();
                f = Floating.of(p, c);
                System.out.println("DEV ingravida " + c.name + " " + c.cx + " " + (int) c.surf(c.cx, c.cz) + " " + c.cz + " R" + c.R + " " + c.theme + ": " + f.isles.size() + " flotan, " + f.chains.size() + " cadenas, " + f.anchors.size() + " anclajes, " + f.climbs.size() + " subidas, " + f.walks.size() + " pasarelas, " + f.bits.size() + " cascotes, anillo " + f.ring + " en " + (System.nanoTime() - t) / 1000000 + " ms");
            }
            case "lista" -> {
                for (var i : f.isles) System.out.println("DEV flota " + i.type + " " + i.pose + " en " + (i.x0 + i.x1 - 2 * c.cx) / 2 + " " + (i.z0 + i.z1 - 2 * c.cz) / 2 + ", " + (i.y - i.street) + " sobre la calle; y " + i.y0 + " a " + i.y1 + ", " + (i.x1 - i.x0 + 1) + "x" + (i.z1 - i.z0 + 1));
                for (var k : f.climbs) System.out.println("DEV subida " + k.kind() + " " + (k.x() - c.cx) + " " + (k.z() - c.cz) + " de " + k.y0() + " a " + k.y1());
                for (var k : f.walks) System.out.println("DEV pasarela " + k);
                var n = new TreeMap<String, Integer>(); for (var k : f.anchors) n.merge(k.kind().name(), 1, Integer::sum); System.out.println("DEV anclajes " + n);
            }
            case "mide" -> { int r = Integer.parseInt(a[1]); for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) at((c.cx >> 4) + x, (c.cz >> 4) + z); }
            case "ver" -> { double[] u = to(a, 2), v = to(a, 5); shoot(a[1], u, v, a.length > 8 ? Double.parseDouble(a[8]) : 75); }
            case "tipo" -> {
                for (var i : f.isles) if (i.type.equals(a[1]) || i.pose.name().equals(a[1])) {
                    double x = (i.x0 + i.x1) / 2., z = (i.z0 + i.z1) / 2., m = Math.max(i.x1 - i.x0, i.z1 - i.z0);
                    shoot(a[2] + "_lado.png", new double[]{x + m * .9 + 14, i.y + 14, z + m * .8 + 14}, new double[]{x, i.y, z}, 85);
                    shoot(a[2] + "_calle.png", new double[]{x + m * .5 + 24, i.street + 3, z + m * .5 + 24}, new double[]{x, i.y - 6, z}, 95);
                    return;
                }
                System.out.println("DEV ingravida: ninguno " + a[1]);
            }
            case "sube" -> {
                var seen = new HashSet<Object>();
                for (var k : f.climbs) if (seen.add(k.kind())) {
                    int ox = -k.in().getStepX(), oz = -k.in().getStepZ();
                    shoot(a[1] + "_" + k.kind() + ".png", new double[]{k.x() + ox * 9 + oz * 7 + .5, k.y0() + 4, k.z() + oz * 9 + ox * 7 + .5}, new double[]{k.x(), k.y0() + 8, k.z()}, 95);
                    shoot(a[1] + "_" + k.kind() + "_arriba.png", new double[]{k.x() + ox * 9 + oz * 7 + .5, k.y1() + 7, k.z() + oz * 9 + ox * 7 + .5}, new double[]{k.x() - ox * 4, k.y1(), k.z() - oz * 4}, 80);
                }
            }
            case "ancla" -> { int n = 0; for (var k : f.anchors) if (k.kind().name().equals(a[1]) && n++ < Integer.parseInt(a[3])) { // ancla clase salida n: el n-ésimo anclaje de esa clase, con su cadena
                if (n < Integer.parseInt(a[3])) continue;
                shoot(a[2] + ".png", new double[]{k.x() + 21, k.y() + 13, k.z() + 17}, new double[]{k.x(), k.y() + 5, k.z()}, 85); } }
            case "limpio" -> { // cadenas que cruzan algo macizo de la ciudad: se mira la columna de alturas de los edificios que siguen en pie
                int bad = 0; for (var k : f.chains) { double[][] q = k.path(); boolean in = false;
                    for (int i = 8; i < q.length - 8; i++) { int x = (int) Math.floor(q[i][0]), y = (int) Math.floor(q[i][1]), z = (int) Math.floor(q[i][2]); for (Lot l : c.lots) if (l.has(x, z) && !l.empty() && !Floating.torn(p, c, l) && l.vox().solid(x - l.x0, y - l.level + l.vox().g, z - l.z0)) in = true; }
                    if (in) bad++; }
                System.out.println("DEV cadenas que atraviesan edificios: " + bad + " de " + f.chains.size()); }
            case "repasa" -> { // nada se superpone ni se sale del mundo; por cada subida se llega arriba y cada pasarela se cruza a pie
                int over = 0, hit = 0, out = 0; var bad = new StringBuilder();
                for (var i : f.isles) {
                    if (i.y1 >= 318) out++;
                    for (var o : f.isles) if (o != i && i.x0 <= o.x1 && i.x1 >= o.x0 && i.y0 <= o.y1 && i.y1 >= o.y0 && i.z0 <= o.z1 && i.z1 >= o.z0) over++;
                    var a0 = i.art(); boolean in = false;
                    for (Lot l : c.lots) if (!l.empty() && !Floating.torn(p, c, l) && l.x0 <= i.x1 && l.x1 >= i.x0 && l.z0 <= i.z1 && l.z1 >= i.z0) { var v = l.vox();
                        for (int x = Math.max(l.x0, i.x0); x <= Math.min(l.x1, i.x1); x++) for (int z = Math.max(l.z0, i.z0); z <= Math.min(l.z1, i.z1); z++) if (l.has(x, z)) for (int y = i.y0; y <= i.y1; y++) if (v.solid(x - l.x0, y - l.level + v.g, z - l.z0) && a0.v.solid(x - i.x - a0.ox, y - i.y - a0.oy, z - i.z - a0.oz)) in = true; }
                    if (in) hit++;
                }
                for (var k : f.climbs) {
                    int up = 0; for (int y = k.y0(); y <= k.y1(); y++) { BlockState b = block(k.x(), y, k.z()); if (b.is(net.minecraft.tags.BlockTags.CLIMBABLE) || b.is(net.minecraft.world.level.block.Blocks.BUBBLE_COLUMN)) up++; else if (up < 9999) { bad.append(" ").append(k.kind()).append(k.x() - c.cx).append(",").append(k.z() - c.cz).append(" cortada en ").append(y - k.y0()).append(" por ").append(B.key(b)); up = 9999; } }
                    int far = 0; for (int d = 1; d < 5; d++) if (free(k.x() + k.in().getStepX() * d, k.y1() + 1, k.z() + k.in().getStepZ() * d)) far++;
                    if (far < 2) bad.append(" ").append(k.kind()).append(k.x() - c.cx).append(",").append(k.z() - c.cz).append(" sin paso arriba");
                }
                for (var k : f.walks) {
                    double l = Math.hypot(k.x1() - k.x0(), k.z1() - k.z0()); int y = k.y0() + 1, stop = -1;
                    for (int d = 0; d <= l && stop < 0; d++) { int x = (int) Math.round(k.x0() + (k.x1() - k.x0()) * d / l), z = (int) Math.round(k.z0() + (k.z1() - k.z0()) * d / l); boolean ok = false; for (int e = 1; e >= -1 && !ok; e--) if (block(x, y + e, z).getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO).isEmpty() && !block(x, y + e - 1, z).getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO).isEmpty()) { ok = true; y += e; } if (!ok) stop = d; }
                    if (stop >= 0) bad.append(" pasarela ").append(k.x0() - c.cx).append(",").append(k.z0() - c.cz).append(" parada en ").append(stop).append(" de ").append((int) l);
                }
                System.out.println("DEV repaso: " + over / 2 + " cajas superpuestas, " + hit + " tocan un edificio, " + out + " se salen por arriba;" + bad);
            }
            case "desde" -> { // desde salida n : a la altura de los ojos, en el borde del n-ésimo flotante derecho, hacia el centro
                int n = Integer.parseInt(a[2]);
                for (var i : f.isles) if (i.pose.name().equals("STRAIGHT") && i.lot != null && n-- == 0) {
                    int[] b = null; double least = 1e9; for (int[] q : i.rim) { double d = Math.hypot(q[0] - c.cx, q[2] - c.cz); if (d < least && free(q[0], i.y + 1, q[2])) { least = d; b = q; } }
                    if (b != null) shoot(a[1], new double[]{b[0] + .5, i.y + 2.6, b[2] + .5}, new double[]{c.cx, i.y - 25, c.cz}, 85);
                }
            }
            case "sale" -> { for (var k : f.walks) {
                double x = (k.x0() + k.x1()) / 2., y = (k.y0() + k.y1()) / 2., z = (k.z0() + k.z1()) / 2.;
                shoot(a[1] + ".png", new double[]{x + (k.z1() - k.z0()) * .8, y + 16, z - (k.x1() - k.x0()) * .8}, new double[]{x, y, z}, 90); return; } }
            default -> throw new IllegalArgumentException(a[0]);
        }
    }

    private static double[] to(String[] a, int k) { int x = c.cx + Integer.parseInt(a[k]), z = c.cz + Integer.parseInt(a[k + 2]); return new double[]{x + .5, c.surf(x, z) + Double.parseDouble(a[k + 1]), z + .5}; }

    private static BlockState block(int x, int y, int z) throws Exception { return at(x >> 4, z >> 4).getBlockState(new net.minecraft.core.BlockPos(x, y, z)); }

    private static boolean free(int x, int y, int z) throws Exception { return !block(x, y - 1, z).isAir() && !block(x, y, z).blocksMotion() && !block(x, y + 1, z).blocksMotion(); }

    private static ChunkAccess at(int cx, int cz) throws Exception {
        long k = (long) cx << 32 ^ cz & 0xffffffffL;
        ChunkAccess q = C.get(k);
        if (q == null) C.put(k, q = FloatProbe.chunk(p, g, cx, cz));
        return q;
    }

    private static void shoot(String out, double[] a, double[] b, double fov) throws Exception {
        int far = Integer.getInteger("fc.lejos", 9), x0 = ((int) Math.floor((a[0] + b[0]) / 2) >> 4) - far, z0 = ((int) Math.floor((a[2] + b[2]) / 2) >> 4) - far, n = 2 * far + 1;
        var q = new ChunkAccess[n * n];
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) q[j * n + i] = at(x0 + i, z0 + j);
        double x = b[0] - a[0], y = a[1] - b[1], z = b[2] - a[2];
        Shot.render((bx, by, bz) -> {
            int i = (bx >> 4) - x0, j = (bz >> 4) - z0;
            if (i < 0 || j < 0 || i >= n || j >= n || by < -64 || by >= 320) return null;
            var s = q[j * n + i].getSection(by + 64 >> 4);
            BlockState e = s.hasOnlyAir() ? B.AIR : s.getBlockState(bx & 15, by & 15, bz & 15);
            return e.isAir() ? null : e;
        }, new int[]{x0 << 4, -64, z0 << 4}, new int[]{x0 + n << 4, 320, z0 + n << 4}, a, Math.toDegrees(Math.atan2(-x, z)), Math.toDegrees(Math.atan2(y, Math.hypot(x, z))), fov, 960, 600, new File(out));
    }

    private Ingravida() {}
}
