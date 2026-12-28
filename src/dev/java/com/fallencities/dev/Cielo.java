package com.fallencities.dev;

import com.fallencities.plan.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Pruebas de la ciudad de cabeza y del tubo de cristal.
 * cielo tubo [n]: genera el n-ésimo tubo cercano; cielo foto salida a du dy dl b du dy dl [fov] (puntos sobre el recorrido: avance desde el centro del tubo, alto sobre el suelo y lado);
 * cielo pie: lo recorre andando; cielo sube: tras "hito ir INVERTED_CITY" y "hito gen", hasta dónde se llega andando desde la entrada.
 */
final class Cielo {
    static Road road;
    static int from, to;

    static void run(MinecraftServer m, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        switch (a[1]) {
            case "tubo" -> {
                int n = a.length > 2 ? Integer.parseInt(a[2]) : 0, count = 0;
                Set<Road> seen = new HashSet<>();
                road = null;
                for (int ring = 0; ring <= 6 && road == null; ring++) for (int gx = -ring; gx <= ring && road == null; gx++) for (int gz = -ring; gz <= ring && road == null; gz++) {
                    if (Math.max(Math.abs(gx), Math.abs(gz)) != ring) continue;
                    for (Road r : p.roadsNear((int) (gx * p.spacing + p.spacing / 2), (int) (gz * p.spacing + p.spacing / 2), 200)) {
                        if (r.tube == null || !seen.add(r) || road != null) continue;
                        for (int i = 0; i < r.n && road == null; i++) if (r.tube[i]) { int j = i; while (j < r.n && r.tube[j]) j++; if (count++ == n) { road = r; from = i; to = j - 1; } i = j; }
                    }
                }
                if (road == null) { System.out.println("DEV tubo: ninguno (" + count + " vistos)"); return; }
                int mid = (from + to) / 2;
                System.out.println("DEV tubo: " + (to - from + 1) + " bloques, de " + (int) road.x[from] + " " + (int) road.z[from] + " a " + (int) road.x[to] + " " + (int) road.z[to] + ", suelo en " + road.h2[mid] / 2 + ", mar " + p.t.sea + ", fondo " + (int) p.t.at(road.x[mid], road.z[mid]) + ", grietas " + road.leaks);
                long t = System.nanoTime(); Set<Long> done = new HashSet<>(); World.C.clear();
                for (int i = Math.max(0, from - 24); i <= Math.min(road.n - 1, to + 24); i += 8) {
                    int cx = (int) road.x[i] >> 4, cz = (int) road.z[i] >> 4;
                    for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) if (done.add(net.minecraft.world.level.ChunkPos.asLong(cx + dx, cz + dz))) World.C.put(com.fallencities.util.Memo.key(cx + dx, cz + dz), l.getChunk(cx + dx, cz + dz));
                }
                long q = Math.max(1, com.fallencities.gen.CityGen.CHUNKS.sumThenReset());
                System.out.println("DEV tubo: " + done.size() + " chunks en " + (System.nanoTime() - t) / 1000000 + " ms; lo del mod, " + com.fallencities.gen.CityGen.NANOS.sumThenReset() / 1000000.0 / q + " ms en cada uno de " + q);
            }
            case "foto" -> { // cielo foto salida  du dy dl  du dy dl  [fov]
                if (road == null) return;
                double[] c = at(a, 3), d = at(a, 6);
                double x = d[0] - c[0], y = c[1] - d[1], z = d[2] - c[2];
                World.shotAt(l, a[2], c[0], c[1], c[2], Math.toDegrees(Math.atan2(-x, z)), Math.toDegrees(Math.atan2(y, Math.hypot(x, z))), a.length > 9 ? Double.parseDouble(a[9]) : 80, p);
            }
            case "pie" -> { // sin saltar, de un extremo al otro
                if (road == null) return;
                int i0 = Math.max(0, from - 6), i1 = Math.min(road.n - 1, to + 6);
                BlockPos start = null;
                for (int y = road.h2[i0] / 2 + 3; y > road.h2[i0] / 2 - 3 && start == null; y--) { BlockPos q = new BlockPos(Math.round(road.x[i0]), y, Math.round(road.z[i0])); if (stand(l, q) >= 0) start = q; }
                if (start == null) { System.out.println("DEV tubo a pie: no hay dónde empezar"); return; }
                int[] far = {i0}; int leak = 0;
                Set<BlockPos> got = walk(l, start, false, q -> {
                    int best = -1; double d = 81;
                    for (int i = i0; i <= i1; i++) { double e = (q.getX() - road.x[i]) * (q.getX() - road.x[i]) + (q.getZ() - road.z[i]) * (q.getZ() - road.z[i]); if (e < d) { d = e; best = i; } }
                    if (best < 0 || Math.abs(q.getY() - road.h2[best] / 2) > 3) return false;
                    far[0] = Math.max(far[0], best); return true;
                });
                for (BlockPos q : got) if (!l.getFluidState(q).isEmpty()) leak++;
                System.out.println("DEV tubo a pie: desde " + i0 + " se llega a " + far[0] + " de " + i1 + (far[0] >= i1 - 2 ? "" : " (cortado)") + ", " + got.size() + " casillas, " + leak + " con agua");
            }
            case "agua" -> { // tras esperar: cuánta agua hay dentro del tubo
                if (road == null) return;
                Set<BlockPos> wet = new HashSet<>(); int dry = 0;
                for (int i = from; i <= to; i++) {
                    int y = road.h2[i] / 2;
                    if (y > p.t.sea - 7) continue;
                    for (int lat = -5; lat <= 5; lat++) for (int h = 1; h <= 3; h++) {
                        double tx = road.x[Math.min(road.n - 1, i + 2)] - road.x[Math.max(0, i - 2)], tz = road.z[Math.min(road.n - 1, i + 2)] - road.z[Math.max(0, i - 2)], len = Math.hypot(tx, tz);
                        BlockPos q = new BlockPos((int) Math.round(road.x[i] - tz / len * lat), y + h, (int) Math.round(road.z[i] + tx / len * lat));
                        if (!l.getFluidState(q).isEmpty()) wet.add(q); else if (l.getBlockState(q).isAir()) dry++;
                    }
                }
                System.out.println("DEV tubo: dentro, " + wet.size() + " celdas con agua y " + dry + " de aire");
            }
            case "sube" -> {
                var s = Hito.s;
                if (s == null) return;
                BlockPos at = s.arrival();
                BlockPos start = null;
                for (int y = at.getY() + 4; y > at.getY() - 6 && start == null; y--) { BlockPos q = new BlockPos(at.getX(), y, at.getZ()); if (stand(l, q) >= 0) start = q; }
                if (start == null) { System.out.println("DEV sube: no hay dónde empezar"); return; }
                int[] y = {9999, -9999};
                Set<BlockPos> got = walk(l, start, true, q -> s.dist(q.getX(), q.getZ()) < 24);
                int high = 0; BlockPos top = start;
                int island = com.fallencities.build.Inverted.ceiling(l.getMaxBuildHeight(), s.g);
                for (BlockPos q : got) { y[0] = Math.min(y[0], q.getY()); if (q.getY() > y[1]) { y[1] = q.getY(); top = q; } if (q.getY() > island + 3 && s.dist(q.getX(), q.getZ()) < 1) high++; }
                int low = island; // lo que más cuelga del rascacielos, y lo más alto de la losa
                for (int dx = -16; dx <= 15; dx++) for (int dz = -16; dz <= 15; dz++) if (dx * dx + dz * dz > 49) for (int q = s.g + 40; q < low; q++) if (!l.getBlockState(new BlockPos(s.x + dx, q, s.z + dz)).isAir()) { low = q; break; }
                int crown = island;
                for (int dx = -72; dx <= 72; dx += 3) for (int dz = -72; dz <= 72; dz += 3) for (int q = l.getMaxBuildHeight() - 1; q > crown; q--) if (!l.getBlockState(new BlockPos(s.x + dx, q, s.z + dz)).isAir()) { crown = q; break; }
                int pit = s.g; while (pit > l.getMinBuildHeight() && (l.getBlockState(new BlockPos(s.x + 12, pit, s.z + 12)).isAir() || !l.getFluidState(new BlockPos(s.x + 12, pit, s.z + 12)).isEmpty())) pit--;
                System.out.println("DEV medidas: suelo " + s.g + ", fondo del hoyo " + pit + " (hondo " + (s.g - pit) + "), rascacielos cuelga hasta y=" + low + " (" + (island - low) + " bloques), losa hasta y=" + crown + ", libre bajo lo más bajo " + (low - pit));
                System.out.println("DEV sube: desde " + start.toShortString() + ", " + got.size() + " casillas, de y=" + y[0] + " a y=" + y[1] + " (en " + top.toShortString() + "); calle colgada en " + island + "; casillas encima de la losa " + high + "; suelo " + s.g);
            }
            case "estanco" -> { // hueco del tubo o de la zanja, bajo el mar, con agua pegada; y qué rompe la envoltura
                if (road == null) return;
                int bad = 0, air = 0, odd = 0; var b = new StringBuilder(); Set<Long> done = new HashSet<>();
                for (int i = from; i <= to; i += 4) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                    int cx = ((int) road.x[i] >> 4) + dx, cz = ((int) road.z[i] >> 4) + dz;
                    if (!done.add(net.minecraft.world.level.ChunkPos.asLong(cx, cz))) continue;
                    Cols c = p.cols(cx, cz);
                    for (int x = cx * 16; x < cx * 16 + 16; x++) for (int z = cz * 16; z < cz * 16 + 16; z++) {
                        int k = c.i(x, z);
                        if (c.kind[k] != Cols.TUBE || c.ref[k] != road || Math.abs((c.aux[k] & 255) - 64) >= road.hw) continue;
                        int y = c.h2[k] >> 1;
                        if (l.getBlockState(new BlockPos(x, y, z)).getCollisionShape(l, new BlockPos(x, y, z)).isEmpty()) { odd++; if (odd < 6) b.append(" sin suelo ").append(x).append(',').append(y).append(',').append(z); }
                        for (int q = y + 1; q < p.t.sea; q++) {
                            BlockPos o = new BlockPos(x, q, z);
                            if (q > y + 5 && y <= p.t.sea - 7) break;
                            if (!l.getBlockState(o).getFluidState().isEmpty() || !l.getBlockState(o).isAir()) continue;
                            air++;
                            for (var d : net.minecraft.core.Direction.values()) { var n = l.getBlockState(o.relative(d)); if (n.getFluidState().isSource() && n.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) { bad++; if (bad < 9) b.append(" agua ").append(x).append(',').append(q).append(',').append(z); break; } }
                        }
                    }
                }
                System.out.println("DEV tubo estanco: " + air + " celdas de aire, " + bad + " con agua viva al lado, " + odd + " sin suelo;" + b);
            }
            case "cuantos" -> { // cielo cuantos anillos: carreteras de alrededor, travesías hondas y las que van en tubo
                int n = Integer.parseInt(a[2]), roads = 0, runs = 0, sunk = 0; Set<Road> seen = new HashSet<>(); long t = System.nanoTime();
                for (int gx = -n; gx <= n; gx++) for (int gz = -n; gz <= n; gz++) for (Road r : p.roadsNear((int) (gx * p.spacing + p.spacing / 2), (int) (gz * p.spacing + p.spacing / 2), 200)) if (seen.add(r)) {
                    roads++;
                    for (int i = 0; i < r.n; i++) if (r.tube != null && r.tube[i]) { int j = i; while (j < r.n && r.tube[j]) j++; sunk++; runs++; System.out.println("DEV   tubo de " + (j - i) + " en " + (int) r.x[i] + " " + (int) r.z[i]); i = j; }
                        else if (p.t.at(r.x[i], r.z[i]) <= p.t.sea - 7) { int j = i; while (j < r.n && (r.tube == null || !r.tube[j]) && p.t.at(r.x[j], r.z[j]) <= p.t.sea - 5) j++; if (j - i >= 48) runs++; i = Math.max(i, j - 1); }
                }
                System.out.println("DEV tubos: " + roads + " carreteras, " + runs + " travesías hondas, " + sunk + " en tubo, " + (System.nanoTime() - t) / 1000000 + " ms");
            }
            case "ajeno" -> { // tras "hito gen": qué ajeno pisa el recinto de la ciudad de cabeza o cruza el vacío de en medio
                var s = Hito.s;
                if (s == null) return;
                var b = new StringBuilder(); int R = com.fallencities.build.Inverted.R;
                java.util.function.BiPredicate<Double, Double> in = (x, z) -> Math.hypot(x - s.x, z - s.z) < R + 9;
                for (Road r : p.roadsNear(s.x, s.z, 260)) { int n = 0; double near = 999; for (int i = 0; i < r.n; i++) { if (in.test((double) r.x[i], (double) r.z[i])) n++; near = Math.min(near, s.dist(r.x[i], r.z[i])); } b.append(" carretera(").append((int) near).append(')').append(n > 0 ? "=" + n : ""); }
                for (var r : p.railsNear(s.x, s.z, 200)) b.append(" vía");
                for (var o : p.pipes.near(s.x, s.z)) { int n = 0; for (int i = 0; i < o.n; i++) if (in.test((double) o.x[i], (double) o.z[i])) n++; if (n > 0) b.append(" tubería=").append(n); }
                var wires = new HashSet<Grid.Line>(); for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) wires.addAll(p.grid.near(s.x + i * 60, s.z + j * 60));
                for (var o : wires) { int n = 0; float[] xs = o.xs(), zs = o.zs(); double near = 999; for (int i = 0; i < xs.length; i++) { if (in.test((double) xs[i], (double) zs[i])) n++; near = Math.min(near, s.dist(xs[i], zs[i])); } b.append(" tendido(").append((int) near).append(')').append(n > 0 ? "=" + n : ""); }
                for (var o : p.mineshafts.near(s.x, s.z, 100)) b.append(" mina");
                if (p.farms.near(s.x, s.z, 100) != null) b.append(" granja");
                if (p.bunkers.near(s.x, s.z) != null) b.append(" refugio");
                if (!p.quarries.near(s.x, s.z, 90).isEmpty()) b.append(" cantera");
                int starts = 0, stuff = 0;
                for (int cx = s.x - R >> 4; cx <= s.x + R >> 4; cx++) for (int cz = s.z - R >> 4; cz <= s.z + R >> 4; cz++) for (var e : l.getChunk(cx, cz).getAllReferences().entrySet()) if (!e.getValue().isEmpty()) { starts++; b.append(" [").append(l.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getKey(e.getKey())).append(']'); }
                var up = Hito.s; Map<String, Integer> what = new TreeMap<>();
                for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
                    if (com.fallencities.build.Inverted.reach(s.seed, dx, dz) > R - 2 || Math.hypot(dx - 5, dz) < 7) continue;
                    for (int y = s.g + 2; y < s.g + 80; y++) { var q = l.getBlockState(new BlockPos(s.x + dx, y, s.z + dz)); if (!q.isAir()) { stuff++; what.merge(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(q.getBlock()).toString(), 1, Integer::sum); } }
                }
                System.out.println("DEV ajeno:" + b + "; estructuras ajenas en sus chunks " + starts + "; bloques en el vacío entre el suelo y +80: " + stuff + " " + what);
            }
            case "vida" -> { // botín, spawners y suelo de la ciudad colgada
                var s = Hito.s;
                if (s == null) return;
                int barrels = 0, chests = 0, spawners = 0, floating = 0, R = com.fallencities.build.Inverted.M; Map<String, Integer> loot = new TreeMap<>();
                for (int cx = s.x - R >> 4; cx <= s.x + R >> 4; cx++) for (int cz = s.z - R >> 4; cz <= s.z + R >> 4; cz++) for (var e : l.getChunk(cx, cz).getBlockEntities().values()) {
                    if (e.getBlockPos().getY() < s.g + 60) continue;
                    var q = e.getBlockState();
                    if (q.is(net.minecraft.world.level.block.Blocks.CHEST)) chests++;
                    if (q.is(net.minecraft.world.level.block.Blocks.SPAWNER)) spawners++;
                    if (!q.is(net.minecraft.world.level.block.Blocks.BARREL)) continue;
                    barrels++;
                    if (l.getBlockState(e.getBlockPos().below()).isAir()) { floating++; if (floating < 7) System.out.println("DEV   barril en el aire " + e.getBlockPos().toShortString() + " " + q + (e.saveWithoutMetadata(l.registryAccess()).contains("LootTable") ? " con botín" : " vacío")); }
                    loot.merge(e.saveWithoutMetadata(l.registryAccess()).getString("LootTable").replace("fallencities:chests/", ""), 1, Integer::sum);
                }
                System.out.println("DEV vida: " + barrels + " barriles (" + floating + " sin nada debajo), " + chests + " cofres, " + spawners + " spawners " + loot);
            }
            default -> System.out.println("DEV cielo: tubo, foto, pie, agua, estanco, cuantos, sube, ajeno, vida");
        }
    }

    private static double[] at(String[] a, int k) {
        int i = Math.max(2, Math.min(road.n - 3, (from + to) / 2 + Integer.parseInt(a[k])));
        double tx = road.x[i + 2] - road.x[i - 2], tz = road.z[i + 2] - road.z[i - 2], len = Math.hypot(tx, tz), lat = Double.parseDouble(a[k + 2]);
        return new double[]{road.x[i] - tz / len * lat + .5, road.h2[i] / 2 + 1 + Double.parseDouble(a[k + 1]), road.z[i] + tx / len * lat + .5};
    }

    /** Altura de los pies si se puede estar en esa celda (0 a 1 sobre su base), o -1. */
    private static double stand(ServerLevel l, BlockPos q) {
        var here = l.getBlockState(q);
        double feet;
        var shape = here.getCollisionShape(l, q, CollisionContext.empty());
        if (here.is(BlockTags.CLIMBABLE)) feet = 0;
        else if (!shape.isEmpty()) { feet = shape.max(net.minecraft.core.Direction.Axis.Y); if (feet >= .9) return -1; }
        else {
            var under = l.getBlockState(q.below()).getCollisionShape(l, q.below(), CollisionContext.empty());
            if (under.isEmpty() || under.max(net.minecraft.core.Direction.Axis.Y) < .9 || under.max(net.minecraft.core.Direction.Axis.Y) > 1.01) return -1;
            feet = 0;
        }
        for (int k = 1; k <= 2; k++) {
            if (k == 2 && feet <= .2) break;
            var up = l.getBlockState(q.above(k));
            if (!up.is(BlockTags.CLIMBABLE) && !up.getCollisionShape(l, q.above(k), CollisionContext.empty()).isEmpty()) return -1;
        }
        return feet;
    }

    private static boolean free(ServerLevel l, BlockPos q) { var s = l.getBlockState(q); return s.is(BlockTags.CLIMBABLE) || s.getCollisionShape(l, q, CollisionContext.empty()).isEmpty(); }

    /** Celdas a las que se llega andando desde start; jumps = con saltos de hasta un bloque de alto y dos de hueco, y cayendo hasta tres. */
    private static Set<BlockPos> walk(ServerLevel l, BlockPos start, boolean jumps, java.util.function.Predicate<BlockPos> in) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        seen.add(start); todo.add(start);
        int reach = jumps ? 3 : 1;
        while (!todo.isEmpty() && seen.size() < 2000000) {
            BlockPos c = todo.poll();
            double h = c.getY() + Math.max(0, stand(l, c));
            boolean ladder = l.getBlockState(c).is(BlockTags.CLIMBABLE);
            if (ladder) for (BlockPos q : new BlockPos[]{c.above(), c.below()}) if (stand(l, q) >= 0 && seen.add(q)) todo.add(q);
            if (jumps && ladder && free(l, c.above()) && free(l, c.above(2)) && seen.add(c.above())) todo.add(c.above());
            for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
                if (dx == 0 && dz == 0 || !jumps && dx != 0 && dz != 0 || dx * dx + dz * dz > 9) continue;
                boolean leap = Math.abs(dx) > 1 || Math.abs(dz) > 1 || dx != 0 && dz != 0;
                for (int y = c.getY() + 1; y >= c.getY() - (jumps ? 3 : 1); y--) {
                    BlockPos q = new BlockPos(c.getX() + dx, y, c.getZ() + dz);
                    if (seen.contains(q) || !in.test(q)) continue;
                    double f = stand(l, q);
                    if (f < 0) continue;
                    double up = q.getY() + f - h;
                    if (up > (jumps ? 1.1 : .6) || up < (jumps ? -3 : -.6)) continue;
                    if (leap || up > .6) { // el arco del salto: cabeza libre sobre la salida y por el camino
                        boolean ok = up <= .6 || free(l, c.above(2));
                        int top = (int) Math.ceil(Math.max(h, q.getY() + f));
                        for (int i = 1, steps = Math.max(Math.abs(dx), Math.abs(dz)) * 2; i < steps && ok; i++) {
                            BlockPos v = new BlockPos((int) Math.floor(c.getX() + .5 + dx * (double) i / steps), top, (int) Math.floor(c.getZ() + .5 + dz * (double) i / steps));
                            ok = free(l, v) && free(l, v.above());
                        }
                        if (!ok) continue;
                    }
                    seen.add(q); todo.add(q);
                }
            }
        }
        return seen;
    }
}
