package com.fallencities.dev;

import com.fallencities.gen.RiftGen;
import com.fallencities.plan.*;
import com.fallencities.util.Memo;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/** Pruebas de plan/Rift, en la ciudad elegida con «destino ir». Las posiciones van a lo largo del eje, de 0 a 1000, y en bloques hacia un lado. «grieta brazo 1» pasa a la otra grieta de la X. */
final class Grieta {
    private static int arm;

    static void run(MinecraftServer m, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        long t0 = System.nanoTime();
        if (a[1].equals("cuartos")) { // grieta cuartos n: en las ciudades con lava a n celdas, cuántos pasos hay en cada mitad de cada brazo
            int n = Integer.parseInt(a[2]);
            for (int i = -n; i <= n; i++) for (int j = -n; j <= n; j++) {
                Site q = p.siteAt(i, j);
                if (q == null || !q.mega() || Fate.at(p, i, j) != Fate.RIFT_LAVA) continue;
                Rift o = Rift.of(p, p.cityAt(q));
                if (o == null) continue;
                int[] half = new int[4];
                double[] mid = new double[2];
                for (int k = 0; k < 2; k++) { // el cruce: el punto del eje más cercano al otro
                    double best = 1e9;
                    for (double[] u : o.axis(k)) for (double[] v : o.axis(1 - k)) { double d = Math.hypot(u[0] - v[0], u[1] - v[1]); if (d < best) { best = d; mid[k] = u[2]; } }
                }
                for (Rift.Pass t : o.passes) {
                    double best = 1e9; int h = 0;
                    for (int k = 0; k < 2; k++) for (double[] u : o.axis(k)) { double d = Math.hypot(u[0] - t.x(), u[1] - t.z()); if (d < best) { best = d; h = k * 2 + (u[2] > mid[k] ? 1 : 0); } }
                    half[h]++;
                }
                System.out.println("DEV cuartos: " + o.city.name + " R" + o.city.R + " en " + o.city.cx + " " + o.city.cz + ", pasos por media grieta " + Arrays.toString(half));
            }
            return;
        }
        Rift r = Rift.of(p, Destino.c);
        if (r == null) { System.out.println("DEV grieta: la ciudad no tiene"); return; }
        t0 = (System.nanoTime() - t0) / 1000;
        if (a[1].equals("brazo")) { arm = Integer.parseInt(a[2]); return; }
        List<double[]> ax = r.axis(arm < r.arms() ? arm : 0);
        double all = ax.get(ax.size() - 1)[2];
        switch (a[1]) {
            case "plan" -> { // grieta plan: medidas, pasos y edificios vencidos
                City c = r.city;
                double[] f = ax.get(0), e = ax.get(ax.size() - 1);
                System.out.printf(Locale.ROOT, "DEV grieta %s: calle %d, nivel %d, %.0f bloques de largo (%.0f en recto, R %d), puntas en dist %.2f y %.2f; calculada en %d us; llegada %s mirando a %d%n", r.lava ? "lava" : "vacío", r.g, r.level, all, Math.hypot(e[0] - f[0], e[1] - f[1]), c.R, c.dist(f[0], f[1]), c.dist(e[0], e[1]), t0, r.arrival().toShortString(), r.yaw());
                for (Rift.Pass q : r.passes) System.out.println("DEV   paso " + q + " en " + where(ax, all, q.x(), q.z()));
                for (Rift.Lean q : r.leans) System.out.printf(Locale.ROOT, "DEV   vencido %s alto %d en %d %d, %.2f %.2f, en %d%n", q.lot().type, q.lot().height, q.lot().x0, q.lot().z0, q.dx(), q.dz(), where(ax, all, q.lot().x0, q.lot().z0));
                var s = new StringBuilder("DEV   ancho cada 50:");
                Rift.Col k = new Rift.Col();
                for (int i = 0; i <= 1000; i += 50) { double[] q = at(ax, all, i); r.col(r.near(q[0], q[1], 40), q[0], q[1], k); s.append(' ').append((int) (k.half * 2)); }
                System.out.println(s);
                for (Metro q : c.metro) System.out.println("DEV   metro cortado: " + r.cuts(q));
                Cable w = p.cableNear(c.cx, c.cz);
                if (w != null) { double n = 1e9; for (int[] o : w.p) n = Math.min(n, r.at(o[0], o[2 - 1])); System.out.printf(Locale.ROOT, "DEV   teleférico: pilar más cercano a %.0f bloques%n", n); }
            }
            case "gen" -> { // grieta gen desde hasta ancho: los chunks a menos de «ancho» bloques del eje en ese tramo
                Set<Long> q = new LinkedHashSet<>();
                int w = Integer.parseInt(a[4]);
                for (int k = 0; k < r.arms(); k++) { // las dos, si son dos
                    List<double[]> e = r.axis(k);
                    for (double i = Double.parseDouble(a[2]); i <= Double.parseDouble(a[3]); i += 5) { double[] o = at(e, e.get(e.size() - 1)[2], i); for (int x = (int) (o[0] - w) >> 4; x <= (int) (o[0] + w) >> 4; x++) for (int z = (int) (o[1] - w) >> 4; z <= (int) (o[1] + w) >> 4; z++) q.add(Memo.key(x, z)); }
                }
                gen(l, q);
            }
            case "ver" -> { // grieta ver salida  t lado alto  t lado alto [fov]: desde un punto hacia otro; el alto, sobre la calle
                double[] f = pos(r, ax, all, a, 3), d = pos(r, ax, all, a, 6);
                look(l, p, a[2], f, d, a.length > 9 ? Double.parseDouble(a[9]) : 80);
            }
            case "paso" -> { // grieta paso k salida u v alto  u v alto [fov]: respecto a ese paso; con solo k, si se cruza a pie
                Rift.Pass q = r.passes.get(Integer.parseInt(a[2]));
                if (a.length < 5) { walk(l, q); return; }
                double[][] v = new double[2][];
                for (int i = 0; i < 2; i++) { double u = Double.parseDouble(a[4 + i * 3]), s = Double.parseDouble(a[5 + i * 3]); v[i] = new double[]{q.x() + .5 + q.out().getStepX() * u - q.out().getStepZ() * s, q.ya() + Double.parseDouble(a[6 + i * 3]), q.z() + .5 + q.out().getStepZ() * u + q.out().getStepX() * s}; }
                look(l, p, a[3], v[0], v[1], a.length > 10 ? Double.parseDouble(a[10]) : 80);
            }
            case "llegada" -> { BlockPos q = r.arrival(); World.shotAt(l, a[2], q.getX() + .5, q.getY() + 1.6, q.getZ() + .5, r.yaw(), 12, 80, p); }
            case "revisa" -> check(l, r);
            default -> System.out.println("DEV grieta: brazo, plan, gen, ver, paso, llegada, revisa");
        }
    }

    private static void look(ServerLevel l, WorldPlan p, String out, double[] f, double[] d, double fov) throws Exception {
        double x = d[0] - f[0], y = f[1] - d[1], z = d[2] - f[2];
        World.shotAt(l, out, f[0], f[1], f[2], Math.toDegrees(Math.atan2(-x, z)), Math.toDegrees(Math.atan2(y, Math.hypot(x, z))), fov, p);
    }

    private static double[] pos(Rift r, List<double[]> ax, double all, String[] a, int k) {
        double t = Double.parseDouble(a[k]), s = Double.parseDouble(a[k + 1]);
        double[] o = at(ax, all, t), b = at(ax, all, Math.max(0, t - 40)), e = at(ax, all, Math.min(1000, t + 40));
        double dx = e[0] - b[0], dz = e[1] - b[1], d = Math.hypot(dx, dz), x = o[0] - dz / d * s, z = o[1] + dx / d * s;
        return new double[]{x, r.city.surf(x, z) + Double.parseDouble(a[k + 2]), z};
    }

    private static double[] at(List<double[]> ax, double all, double t) {
        double s = t / 1000 * all;
        for (int i = 1; i < ax.size(); i++) { double[] a = ax.get(i - 1), b = ax.get(i); if (b[2] >= s || i == ax.size() - 1) { double q = (s - a[2]) / (b[2] - a[2]); return new double[]{a[0] + (b[0] - a[0]) * q, a[1] + (b[1] - a[1]) * q}; } }
        return ax.get(0);
    }

    private static int where(List<double[]> ax, double all, double x, double z) { double[] b = ax.get(0); for (double[] q : ax) if (Math.hypot(q[0] - x, q[1] - z) < Math.hypot(b[0] - x, b[1] - z)) b = q; return (int) (b[2] / all * 1000); }

    private static void gen(ServerLevel l, Set<Long> q) {
        RiftGen.NANOS.reset(); RiftGen.CHUNKS.reset(); com.fallencities.gen.CityGen.NANOS.reset(); com.fallencities.gen.CityGen.CHUNKS.reset();
        long t = System.nanoTime();
        for (long k : q) World.C.put(k, l.getChunk(Memo.a(k), Memo.b(k)));
        long n = Math.max(1, RiftGen.CHUNKS.sum()), c = Math.max(1, com.fallencities.gen.CityGen.CHUNKS.sum());
        System.out.printf(Locale.ROOT, "DEV grieta: %d chunks pedidos en %d ms; ciudad %d chunks a %.2f ms; de eso, la grieta %d chunks a %.2f ms%n", q.size(), (System.nanoTime() - t) / 1000000, c, com.fallencities.gen.CityGen.NANOS.sum() / 1e6 / c, n, RiftGen.NANOS.sum() / 1e6 / n);
    }

    /** Se anda por el centro del paso, subiendo y bajando como mucho un bloque. */
    private static void walk(ServerLevel l, Rift.Pass q) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        StringBuilder bad = new StringBuilder();
        int y = 0, n = 0;
        for (int u = -q.a() - 5; u <= q.b() + 5; u++) {
            int best = -999;
            for (int v = -1; v <= 1; v++) { int x = q.x() + q.out().getStepX() * u - q.out().getStepZ() * v, z = q.z() + q.out().getStepZ() * u + q.out().getStepX() * v; for (int h = 4; h >= -4; h--) { int g = q.y(u) + h; if (l.getBlockState(m.set(x, g, z)).blocksMotion() && !l.getBlockState(m.set(x, g + 1, z)).blocksMotion() && !l.getBlockState(m.set(x, g + 2, z)).blocksMotion()) { if (best == -999 || Math.abs(g - y) < Math.abs(best - y)) best = g; } } }
            if (best == -999 || n > 0 && Math.abs(best - y) > 1) bad.append(' ').append(u).append(best == -999 ? ":nada" : ":" + (best - y));
            if (best != -999) { y = best; n++; }
        }
        System.out.println("DEV grieta: paso " + q.way() + " de " + (q.a() + q.b()) + " bloques: " + (bad.isEmpty() ? "se cruza a pie" : "NO se cruza en" + bad));
    }

    /** En lo generado: bloques en el aire a cualquier altura, fluidos que correrían al actualizarse y cosas que se caerían. */
    private static void check(ServerLevel l, Rift r) {
        Map<Long, LevelChunk> C = World.C;
        int min = l.getMinBuildHeight(), H = 330 - min;
        Map<Long, BitSet> solid = new HashMap<>(), ok = new HashMap<>();
        ArrayDeque<long[]> q = new ArrayDeque<>();
        Map<String, Integer> wet = new TreeMap<>(), loose = new TreeMap<>(), drop = new TreeMap<>();
        List<String> at = new ArrayList<>();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (var e : C.entrySet()) {
            BitSet b = new BitSet(); LevelChunk c = e.getValue(); int cx = c.getPos().x, cz = c.getPos().z;
            boolean rim = !C.containsKey(Memo.key(cx + 1, cz)) || !C.containsKey(Memo.key(cx - 1, cz)) || !C.containsKey(Memo.key(cx, cz + 1)) || !C.containsKey(Memo.key(cx, cz - 1));
            BitSet o = new BitSet();
            for (int k = 0; k < 256; k++) {
                int x = cx * 16 + (k & 15), z = cz * 16 + (k >> 4);
                double d = r.at(x, z);
                for (int y = 0; y < H; y++) {
                    BlockState s = c.getBlockState(m.set(x, y + min, z));
                    if (s.isAir()) continue;
                    var f = s.getFluidState();
                    if (!f.isEmpty() && d < 14 && !rim) {
                        for (var n : net.minecraft.core.Direction.values()) {
                            if (n == net.minecraft.core.Direction.UP) continue;
                            BlockPos w = new BlockPos(x, y + min, z).relative(n);
                            BlockState t = w.getY() < min ? s : l.getBlockState(w);
                            boolean falls = f.is(net.minecraft.tags.FluidTags.LAVA) && !f.isSource();
                            if (t.isAir() && !(falls && n != net.minecraft.core.Direction.DOWN) && !(falls && d < 0)) { wet.merge(BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath() + (f.isSource() ? " quieta" : " cayendo") + " hacia " + (n == net.minecraft.core.Direction.DOWN ? "abajo" : "un lado"), 1, Integer::sum); if (at.size() < 12) at.add("fluido " + w.toShortString()); break; }
                        }
                    }
                    if (s.getBlock() instanceof LiquidBlock) continue;
                    if (d < 14 && !rim && s.getBlock() instanceof FallingBlock && y > 0 && c.getBlockState(m.set(x, y + min - 1, z)).isAir()) drop.merge(BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath(), 1, Integer::sum);
                    if (d < 14 && !rim && !s.canSurvive(l, new BlockPos(x, y + min, z))) { drop.merge(BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath() + " sin sujeción", 1, Integer::sum); }
                    int v = y << 8 | k; b.set(v);
                    if (y == 0 || rim) { o.set(v); q.add(new long[]{cx, cz, v}); }
                }
            }
            solid.put(e.getKey(), b); ok.put(e.getKey(), o);
        }
        while (!q.isEmpty()) {
            long[] a = q.poll();
            int x = (int) (a[2] & 15), z = (int) (a[2] >> 4 & 15), y = (int) (a[2] >> 8);
            for (int d = 0; d < 6; d++) {
                int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0), nz = z + (d == 2 ? 1 : d == 3 ? -1 : 0), ny = y + (d == 4 ? 1 : d == 5 ? -1 : 0);
                if (ny < 0) continue;
                long cx = a[0] + (nx >> 4), cz = a[1] + (nz >> 4), key = Memo.key((int) cx, (int) cz);
                BitSet b = solid.get(key);
                int v = ny << 8 | (nz & 15) << 4 | nx & 15;
                if (b == null || !b.get(v) || ok.get(key).get(v)) continue;
                ok.get(key).set(v); q.add(new long[]{cx, cz, v});
            }
        }
        int far = 0, near = 0;
        for (var e : solid.entrySet()) { BitSet b = e.getValue(); b.andNot(ok.get(e.getKey())); LevelChunk c = C.get(e.getKey()); for (int v = b.nextSetBit(0); v >= 0; v = b.nextSetBit(v + 1)) { BlockPos w = new BlockPos(c.getPos().getMinBlockX() + (v & 15), (v >> 8) + min, c.getPos().getMinBlockZ() + (v >> 4 & 15)); if (r.at(w.getX(), w.getZ()) > 16) { far++; continue; } near++; loose.merge(BuiltInRegistries.BLOCK.getKey(c.getBlockState(w).getBlock()).getPath(), 1, Integer::sum); if (at.size() < 30 && near % 7 == 1) at.add("aire " + w.toShortString()); } }
        System.out.println("DEV grieta revisa: en el aire junto a la grieta " + near + " " + loose + ", lejos " + far);
        System.out.println("DEV grieta revisa: fluidos que se moverían " + wet);
        System.out.println("DEV grieta revisa: se caería " + drop);
        System.out.println("DEV grieta revisa: " + at);
    }
}
