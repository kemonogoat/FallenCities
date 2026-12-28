package com.fallencities.dev;

import com.fallencities.gen.MineshaftGen;
import com.fallencities.plan.Mineshafts;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Memo;
import java.io.File;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

/** Órdenes para las minas gigantes (plan/Mineshafts). */
final class Galerias {
    private static Mineshafts.Mine m;
    /** Desde dónde cuentan «cuenta» y «busca», en celdas. */
    private static int ox, oz;

    static void run(MinecraftServer s, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        if (m == null && !a[1].equals("ir") && !a[1].equals("cuenta") && !a[1].equals("busca") && !a[1].equals("centro") && !a[1].startsWith("bioma")) { System.out.println("DEV galerias: antes hay que usar galerias ir"); return; }
        switch (a[1]) {
            case "centro" -> { int sp = com.fallencities.FCConfig.GALLERY_SPACING.get(); ox = Math.floorDiv(Integer.parseInt(a[2]), sp); oz = Math.floorDiv(Integer.parseInt(a[3]), sp); }
            case "biomas" -> { // galerias biomas n : reparto de biomas secos por celda, según el plano, y qué mina sale
                int n = Integer.parseInt(a[2]), sp = com.fallencities.FCConfig.GALLERY_SPACING.get(), dry = 0;
                for (int i = -n; i <= n; i++) for (int j = -n; j <= n; j++) {
                    int des = 0, bad = 0;
                    for (int u = 0; u < 12; u++) for (int v = 0; v < 12; v++) {
                        int x = (ox + i) * sp + sp * u / 12, z = (oz + j) * sp + sp * v / 12; var b = p.t.biome(x, p.t.near(x, z), z);
                        if (b.is(net.neoforged.neoforge.common.Tags.Biomes.IS_DESERT)) des++;
                        if (b.is(net.minecraft.tags.BiomeTags.IS_BADLANDS)) bad++;
                    }
                    if (des + bad == 0) continue;
                    dry++;
                    var o = p.mineshafts.nearest((ox + i) * sp + sp / 2, (oz + j) * sp + sp / 2, 0);
                    System.out.println("DEV celda " + (ox + i) + "," + (oz + j) + " desierto " + des * 100 / 144 + "% badlands " + bad * 100 / 144 + "%: " + (o == null ? "sin mina" : kind(o) + " en " + o.x + " " + o.z) + " " + Mineshafts.WHY);
                }
                System.out.println("DEV galerias: " + dry + " celdas con desierto o badlands de " + (2 * n + 1) * (2 * n + 1));
            }
            case "bioma" -> { // galerias bioma id... : pone el centro en el más cercano de esos biomas
                int sp = com.fallencities.FCConfig.GALLERY_SPACING.get(); var ids = Arrays.asList(a).subList(2, a.length);
                var q = l.findClosestBiome3d(b -> b.unwrapKey().map(k -> ids.contains(k.location().getPath())).orElse(false), new BlockPos(0, 80, 0), 20000, 64, 64);
                if (q == null) { System.out.println("DEV galerias: no hay " + ids); return; }
                ox = Math.floorDiv(q.getFirst().getX(), sp); oz = Math.floorDiv(q.getFirst().getZ(), sp);
                System.out.println("DEV galerias: " + ids + " en " + q.getFirst().toShortString());
            }
            case "cuenta" -> { // galerias cuenta n : minas en n celdas a la redonda y lo que se tarda en situarlas
                int n = Integer.parseInt(a[2]), sp = com.fallencities.FCConfig.GALLERY_SPACING.get(); long t = System.nanoTime(), cpu = java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
                Set<Mineshafts.Mine> q = new LinkedHashSet<>();
                for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) { var o = p.mineshafts.nearest((ox + i) * sp + sp / 2, (oz + j) * sp + sp / 2, 0); if (o != null) q.add(o); }
                System.out.println("DEV galerias: " + q.size() + " minas en " + 4 * n * n + " celdas de " + sp + ", " + (System.nanoTime() - t) / 1000000 + " ms (" + (java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime() - cpu) / 1000000 + " de procesador), descartes " + Mineshafts.WHY);
                Map<String, Integer> kinds = new TreeMap<>(); for (var o : q) kinds.merge(kind(o), 1, Integer::sum);
                System.out.println("DEV galerias tipos " + kinds);
                for (var o : q) System.out.println("DEV   " + o.x + " " + o.g + " " + o.z + " hacia " + o.f + " baja " + o.drop() + " " + kind(o) + ", casas " + o.town.size() + (o.layout().cave.isEmpty() ? " sin gruta" : ""));
            }
            case "busca" -> { // galerias busca n clave... : la primera mina de n celdas a la redonda cuyo tipo tenga todas las claves
                int n = Integer.parseInt(a[2]), sp = com.fallencities.FCConfig.GALLERY_SPACING.get();
                m = null;
                for (int ring = 0; ring <= n && m == null; ring++) for (int i = -ring; i <= ring && m == null; i++) for (int j = -ring; j <= ring && m == null; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != ring) continue;
                    var o = p.mineshafts.nearest((ox + i) * sp + sp / 2, (oz + j) * sp + sp / 2, 0);
                    if (o != null && Arrays.stream(a, 3, a.length).allMatch(k -> Arrays.asList(kind(o).split(" ")).contains(k))) m = o;
                }
                if (m == null) { System.out.println("DEV galerias: ninguna " + String.join(" ", a)); return; }
                describe();
            }
            case "pgen" -> { // genera solo la boca y el pueblo
                int cx = m.sx(0, -Mineshafts.STREET / 2), cz = m.sz(0, -Mineshafts.STREET / 2);
                World.C.clear(); MineshaftGen.NANOS.reset(); MineshaftGen.CHUNKS.reset();
                World.run(s, new String[]{"gen", "" + cx, "" + cz, a.length > 2 ? a[2] : "6"});
                System.out.printf(Locale.ROOT, "DEV galerias: %d chunks con mina, %.2f ms cada uno%n", MineshaftGen.CHUNKS.sum(), MineshaftGen.NANOS.sum() / 1e6 / Math.max(1, MineshaftGen.CHUNKS.sum()));
            }
            case "pueblo" -> { // galerias pueblo salida u v alto  u v alto [fov] : en el marco del pueblo (v negativa = calle), alto sobre la calle a esa v
                double[] c = town(a, 3), d = town(a, 6);
                shot(l, p, a[2], c[0], c[1], c[2], d[0], d[1], d[2], a.length > 9 ? Double.parseDouble(a[9]) : 70);
            }
            case "casa" -> { // galerias casa salida tipo : el interior de esa casa, desde el rincón junto a la puerta
                for (var h : m.town) if (h.type.equals(a[3])) {
                    int f = h.front.getStepX(), g = h.front.getStepZ(); double cx = h.x0 + h.w / 2., cz = h.z0 + h.d / 2., deep = (f != 0 ? h.w : h.d) / 2., side = (f != 0 ? h.d : h.w) / 2.;
                    double in = deep - 4.4, out = deep - 3, u = side - 2.4;
                    shot(l, p, a[2], cx + f * in - g * u, h.y + 3.2, cz + g * in + f * u, cx - f * out + g * u, h.y + 1.2, cz - g * out - f * u, 95);
                    break;
                }
            }
            case "ir" -> { // galerias ir [x z]
                long t = System.nanoTime();
                m = p.mineshafts.nearest(a.length > 3 ? Integer.parseInt(a[2]) : 0, a.length > 3 ? Integer.parseInt(a[3]) : 0, 6);
                if (m == null) { System.out.println("DEV galerias: ninguna"); return; }
                describe();
                var y = m.layout();
                Map<Mineshafts.Zone, Integer> z = new TreeMap<>(); for (var o : y.rooms) z.merge(o.zone(), 1, Integer::sum);
                System.out.println("DEV galerias boca " + m.x + " " + m.g + " " + m.z + " hacia " + m.f + ", nivel " + m.deep + ", llegada " + m.arrival().toShortString() + ", situada en " + (System.nanoTime() - t) / 1000000 + " ms");
                System.out.println("DEV galerias salas " + z + ", galerias " + y.galleries.size() + ", pozos " + y.shafts.size() + ", gruta " + y.cave.size() + (y.cave.isEmpty() ? "" : " hasta " + y.cave.get(y.cave.size() - 1)) + ", vias " + y.rails.size() + ", vagonetas " + y.carts.size() + ", recinto " + (y.x1 - y.x0) + "x" + (y.z1 - y.z0));
            }
            case "gen" -> { // genera los chunks de toda la mina
                var y = m.layout(); MineshaftGen.NANOS.reset(); MineshaftGen.CHUNKS.reset(); World.C.clear();
                int r = Math.max(y.x1 - y.x0, y.z1 - y.z0) / 32 + 2;
                World.run(s, new String[]{"gen", "" + (y.x0 + y.x1) / 2, "" + (y.z0 + y.z1) / 2, "" + r});
                System.out.printf(Locale.ROOT, "DEV galerias: %d chunks con mina, %.2f ms cada uno%n", MineshaftGen.CHUNKS.sum(), MineshaftGen.NANOS.sum() / 1e6 / Math.max(1, MineshaftGen.CHUNKS.sum()));
            }
            case "menas" -> { // menas a la vista, barriles, spawners, vías y líquidos sueltos
                var y = m.layout(); Map<String, Integer> ore = new TreeMap<>(); int all = 0, open = 0, barrels = 0, spawn = 0, rails = 0, chests = 0; Map<String, Integer> full = new TreeMap<>();
                var d = new BlockPos.MutableBlockPos();
                for (int x = y.x0; x <= y.x1; x++) for (int z = y.z0; z <= y.z1; z++) for (int h = m.deep - 36; h <= m.g + 40; h++) {
                    BlockState b = get(x, h, z); if (b == null || b.isAir()) continue;
                    if (b.is(Blocks.SPAWNER)) spawn++; else if (b.is(Blocks.RAIL)) rails++;
                    else if (b.is(Blocks.CHEST)) { chests++; System.out.println("DEV   cofre " + x + " " + h + " " + z + " sobre " + get(x, h - 1, z)); }
                    else if (b.is(Blocks.BARREL)) { barrels++; if (World.C.get(Memo.key(x >> 4, z >> 4)).getBlockEntity(new BlockPos(x, h, z)) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity c && c.getLootTable() != null) full.merge(c.getLootTable().location().getPath(), 1, Integer::sum); }
                    String id = BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
                    if (!id.endsWith("_ore")) continue;
                    all++;
                    for (var q : net.minecraft.core.Direction.values()) { d.set(x, h, z).move(q); BlockState o = get(d.getX(), d.getY(), d.getZ()); if (o != null && o.isAir()) { open++; ore.merge(id.replace("deepslate_", ""), 1, Integer::sum); break; } }
                }
                System.out.println("DEV galerias menas: " + all + " en la caja, " + open + " a la vista " + ore + "; barriles " + barrels + " (con loot " + full + "), cofres " + chests + ", spawners " + spawn + ", vias " + rails);
            }
            case "vagonetas" -> { // entidades de verdad en el mundo
                var y = m.layout();
                var q = l.getEntitiesOfClass(AbstractMinecart.class, new AABB(y.x0, m.deep - 40, y.z0, y.x1, m.g + 20, y.z1));
                int off = 0; for (var e : q) if (!l.getBlockState(e.blockPosition()).is(Blocks.RAIL)) { off++; var o = e.blockPosition(); System.out.println("DEV   suelta " + o.toShortString() + " sobre " + l.getBlockState(o) + " / " + l.getBlockState(o.below()) + " via planeada " + y.rails.get(o.asLong()) + " vagoneta planeada " + y.carts.stream().anyMatch(c -> c.x() == o.getX() && c.y() == o.getY() && c.z() == o.getZ())); }
                System.out.println("DEV galerias vagonetas: " + q.size() + " (planeadas " + y.carts.size() + " + 3 de la boca), fuera de la vía " + off);
            }
            case "anda" -> walk(a.length > 2);
            case "sala" -> { // galerias sala ZONA k salida [alto]
                var q = m.layout().rooms.stream().filter(o -> o.zone().name().equals(a[2])).toList();
                int k = Integer.parseInt(a[3]); if (k >= q.size()) { System.out.println("DEV galerias: solo hay " + q.size() + " " + a[2]); return; }
                var o = q.get(k);
                // desde un extremo del paso central, mirando en diagonal
                double ex = o.x() - o.half() + 1.5, ez = o.z() - 1.5, ey = o.y() + (a.length > 5 ? Double.parseDouble(a[5]) : 4.6);
                shot(l, p, a[4], ex, ey, ez, o.x() + o.half() * .5, o.y() + 2, o.z() + o.half() * .45, 100);
            }
            case "galeria" -> { // galerias galeria k salida : a la altura de los ojos, a lo largo de la galería k-ésima no ciega
                var q = m.layout().galleries.stream().filter(o -> !o.stub()).toList(); var o = q.get(Integer.parseInt(a[2]) % q.size());
                int sx = Integer.signum(o.x1() - o.x0()), sz = Integer.signum(o.z1() - o.z0());
                shot(l, p, a[3], o.x0() + sx * 9 + .5 + sz * 1.5, o.y() + 2.8, o.z0() + sz * 9 + .5 + sx * 1.5, o.x0() + sx * 26 + .5, o.y() + 2, o.z0() + sz * 26 + .5, 90);
            }
            case "pozo" -> { // galerias pozo k salida
                var o = m.layout().shafts.get(Integer.parseInt(a[2]));
                shot(l, p, a[3], o.x() - 4.5, o.top() + 5, o.z() - 4.5, o.x() + 2, o.top() - 9, o.z() + 2, 100);
            }
            case "ver" -> { // galerias ver salida u v alto  u v alto [fov] : alto sobre el suelo de la boca; u de lado, v hacia dentro
                double[] c = at(a, 3), d = at(a, 6);
                shot(l, p, a[2], c[0], c[1], c[2], d[0], d[1], d[2], a.length > 9 ? Double.parseDouble(a[9]) : 70);
            }
            case "perfil" -> { // galerias perfil : delante de la boca y fuera de la gruta, lo de más arriba de cada columna (altura sobre el suelo previsto) y lo que calcula el plano
                for (int v = -36; v <= 8; v += 4) {
                    StringBuilder b = new StringBuilder("DEV perfil boca v " + v + ":");
                    for (int u : new int[]{-12, -8, -3, 0, 3, 8, 12}) { int x = m.wx(u, v), z = m.wz(u, v); b.append("  u").append(u).append(' ').append(column(x, z, m.g)).append(" plano ").append((int) Math.round(p.t.at(x, z)) - m.g); }
                    System.out.println(b);
                }
                var y = m.layout(); if (y.cave.size() < 16) return;
                var e = y.cave.get(y.cave.size() - 1); var q = y.cave.get(y.cave.size() - 15);
                boolean ax = Math.abs(e.x() - q.x()) > Math.abs(e.z() - q.z()); int ux = ax ? Integer.signum(e.x() - q.x()) : 0, uz = ax ? 0 : Integer.signum(e.z() - q.z());
                for (int k = -16; k <= 28; k += 4) {
                    StringBuilder b = new StringBuilder("DEV perfil gruta k " + k + ":");
                    for (int c : new int[]{-8, -3, 0, 3, 8}) { int x = e.x() + ux * k + uz * c, z = e.z() + uz * k + ux * c; b.append("  c").append(c).append(' ').append(column(x, z, e.y())).append(" plano ").append((int) Math.round(p.t.at(x, z)) - e.y()); }
                    System.out.println(b);
                }
            }
            case "gruta" -> { // la segunda salida, desde fuera
                var y = m.layout(); if (y.cave.size() < 16) { System.out.println("DEV galerias: sin gruta"); return; }
                var e = y.cave.get(y.cave.size() - 1); var b = y.cave.get(y.cave.size() - 15);
                double dx = e.x() - b.x(), dz = e.z() - b.z(), n = Math.hypot(dx, dz);
                boolean ax = Math.abs(dx) > Math.abs(dz); int ux = ax ? (int) Math.signum(dx) : 0, uz = ax ? 0 : (int) Math.signum(dz);
                StringBuilder sb = new StringBuilder("DEV galerias salida: suelo " + e.y() + ", columna de techo a suelo cada 2 bloques hacia fuera:");
                for (int k = 0; k <= 24; k += 2) {
                    int x = e.x() + ux * k, z = e.z() + uz * k;
                    for (int h = e.y() + 40; h > e.y() - 20; h--) { BlockState q = get(x, h, z); if (q != null && q.blocksMotion()) { sb.append(' ').append(h - e.y()).append(':').append(BuiltInRegistries.BLOCK.getKey(q.getBlock()).getPath()); break; } }
                    sb.append('/'); for (int h = 1; h <= 3; h++) { BlockState q = get(x, e.y() + h, z); sb.append(q == null ? "?" : q.isAir() ? "." : BuiltInRegistries.BLOCK.getKey(q.getBlock()).getPath()).append(','); }
                }
                System.out.println(sb);
                double cx = e.x() + dx / n * 16, cz = e.z() + dz / n * 16; int cy = e.y() + 9;
                for (int h = e.y() + 60; h > cy - 3; h--) { BlockState q = get((int) Math.floor(cx), h, (int) Math.floor(cz)); if (q != null && q.blocksMotion()) { cy = h + 4; break; } }
                shot(l, p, a[2], cx, cy, cz, e.x(), e.y() + 2, e.z(), 70);
            }
            case "planta" -> { // galerias planta salida nivel : la mina cortada a media altura de ese nivel, desde arriba
                var y = m.layout(); int cut = m.deep - 16 * Integer.parseInt(a[3]) + 4;
                int[] mn = {y.x0, cut - 8, y.z0}, mx = {y.x1 + 1, cut, y.z1 + 1};
                Shot.Grid g = (x, h, z) -> { if (h >= cut || h < cut - 8) return null; BlockState b = get(x, h, z); return b == null || b.isAir() ? null : b; };
                double side = Math.max(y.x1 - y.x0, y.z1 - y.z0);
                Shot.render(g, mn, mx, new double[]{(y.x0 + y.x1) / 2.0, cut + side * 1.2, (y.z0 + y.z1) / 2.0 - .5}, 0, 89.9, 46, 1000, 1000, new File(a[2]));
            }
            default -> System.out.println("DEV galerias: cuenta, ir, busca, gen, pgen, menas, vagonetas, anda, sala, galeria, pozo, ver, pueblo, gruta, perfil, planta");
        }
    }

    private static String kind(Mineshafts.Mine o) { return o.entry + " " + o.theme + (o.red ? " BADLANDS ORO" : o.gold ? " DESIERTO ORO" : ""); }

    private static void describe() {
        StringBuilder b = new StringBuilder();
        for (var h : m.town) b.append(' ').append(h.type).append('@').append(h.x0).append(',').append(h.y).append(',').append(h.z0);
        System.out.println("DEV galerias " + kind(m) + " boca " + m.x + " " + m.g + " " + m.z + " hacia " + m.f + ", pueblo en " + m.tx + " " + m.tz + " hacia " + m.tf + ", ocupa " + Arrays.toString(m.box()) + ":" + b);
    }

    private static double[] town(String[] a, int k) {
        int u = Integer.parseInt(a[k]), v = Integer.parseInt(a[k + 1]), x = m.sx(u, v), z = m.sz(u, v);
        int base = m.road[Math.max(0, Math.min(Mineshafts.STREET, -v))];
        return new double[]{x + .5, base + Double.parseDouble(a[k + 2]), z + .5};
    }

    private static double[] at(String[] a, int k) {
        int u = Integer.parseInt(a[k]), v = Integer.parseInt(a[k + 1]);
        return new double[]{m.wx(u, v) + .5, m.g + Double.parseDouble(a[k + 2]), m.wz(u, v) + .5};
    }

    private static void shot(ServerLevel l, WorldPlan p, String out, double x, double y, double z, double tx, double ty, double tz, double fov) throws Exception {
        double dx = tx - x, dy = y - ty, dz = tz - z;
        World.shotAt(l, out, x, y, z, Math.toDegrees(Math.atan2(-dx, dz)), Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))), fov, p);
    }

    private static String column(int x, int z, int from) {
        for (int h = from + 60; h > from - 40; h--) { BlockState q = get(x, h, z); if (q != null && !q.isAir()) { int w = h; while (w > from - 40 && get(x, w, z) != null && !get(x, w, z).isAir()) w--; return (h - from) + ":" + BuiltInRegistries.BLOCK.getKey(q.getBlock()).getPath() + (h - w < 30 ? "(hueco " + (w - from) + ")" : ""); } }
        return "-";
    }

    private static BlockState get(int x, int y, int z) {
        LevelChunk c = World.C.get(Memo.key(x >> 4, z >> 4));
        return c == null ? null : c.getBlockState(new BlockPos(x, y, z));
    }

    private static boolean floor(int x, int y, int z) { BlockState b = get(x, y, z); return b != null && (b.blocksMotion() || b.getBlock() instanceof StairBlock || b.getBlock() instanceof SlabBlock); }

    private static boolean free(int x, int y, int z) { BlockState b = get(x, y, z); return b != null && (!b.blocksMotion() && b.getFluidState().isEmpty() || b.is(Blocks.COBWEB)); }

    /** Celdas a las que se llega andando desde start: se sube de uno en uno y se baja hasta tres. */
    private static Set<Long> flood(BlockPos start, int limit, boolean covered) {
        return flood(start, limit, covered ? o -> roof(o.getX(), o.getY(), o.getZ()) : o -> true);
    }

    private static Set<Long> flood(BlockPos start, int limit, java.util.function.Predicate<BlockPos> ok) {
        var y = m.layout();
        var seen = new HashSet<Long>(); var q = new ArrayDeque<BlockPos>();
        q.add(start); seen.add(start.asLong());
        while (!q.isEmpty()) {
            var o = q.poll();
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = o.getX() + d[0], z = o.getZ() + d[1];
                if (x < y.x0 || x > y.x1 || z < y.z0 || z > y.z1 || Math.abs(x - start.getX()) > limit || Math.abs(z - start.getZ()) > limit) continue;
                for (int h = o.getY() + 1; h >= o.getY() - 3; h--) {
                    if (!floor(x, h - 1, z) || !free(x, h, z) || !free(x, h + 1, z) || h > o.getY() && !free(o.getX(), o.getY() + 2, o.getZ())) continue;
                    var n = new BlockPos(x, h, z);
                    if (!ok.test(n)) continue;
                    if (seen.add(n.asLong())) q.add(n);
                    break;
                }
            }
        }
        return seen;
    }

    private static boolean roof(int x, int y, int z) {
        for (int h = y + 2; h < y + 60; h++) { BlockState b = get(x, h, z); if (b != null && b.blocksMotion()) return true; }
        return false;
    }

    private static boolean around(Set<Long> seen, int x, int y, int z, int r, int up) {
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) for (int h = 0; h <= up; h++) if (seen.contains(BlockPos.asLong(x + dx, y + h, z + dz))) return true;
        return false;
    }

    private static void trace(String what, Set<Long> seen, int ax, int az, int bx, int bz, int floor) {
        int n = Math.max(Math.abs(bx - ax), Math.abs(bz - az)), sx = Integer.signum(bx - ax), sz = Integer.signum(bz - az), last = -1;
        for (int k = 0; k <= n; k++) if (around(seen, ax + sx * k, floor, az + sz * k, 2, 2)) last = k;
        StringBuilder b = new StringBuilder("DEV   " + what + ": galería de " + ax + "," + az + " a " + bx + "," + bz + ", se anda hasta " + last + " de " + n);
        for (int k = Math.max(0, last + 1); k <= Math.min(n, last + 3); k++) { b.append(" | ").append(k).append(':'); for (int h = 0; h <= 3; h++) b.append(' ').append(BuiltInRegistries.BLOCK.getKey(get(ax + sx * k, floor + h, az + sz * k).getBlock()).getPath()); }
        System.out.println(b);
    }

    /** El pasillo de la rampa principal, que arriba puede quedar a cielo abierto. */
    private static boolean ramp(BlockPos o) {
        for (int v = -2; v <= m.start(); v++) if (Math.abs(o.getX() - m.wx(0, v)) <= 3 && Math.abs(o.getZ() - m.wz(0, v)) <= 3) return true;
        return false;
    }

    /** Desde qué celdas se llega andando hasta start: el recorrido al revés (se sube de uno en uno y se baja hasta tres). */
    private static Set<Long> into(BlockPos start, int limit) {
        var seen = new HashSet<Long>(); var q = new ArrayDeque<BlockPos>();
        q.add(start); seen.add(start.asLong());
        while (!q.isEmpty()) {
            var o = q.poll();
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = o.getX() + d[0], z = o.getZ() + d[1];
                if (Math.abs(x - start.getX()) > limit || Math.abs(z - start.getZ()) > limit) continue;
                for (int h = o.getY() - 1; h <= o.getY() + 3; h++) {
                    if (!floor(x, h - 1, z) || !free(x, h, z) || !free(x, h + 1, z) || o.getY() > h && !free(x, h + 2, z)) continue;
                    boolean fall = true; for (int k = o.getY() + 2; k <= h + 1; k++) fall &= free(o.getX(), k, o.getZ());
                    if (!fall) continue;
                    var n = new BlockPos(x, h, z);
                    if (seen.add(n.asLong())) q.add(n);
                }
            }
        }
        return seen;
    }

    /** A pie: entrar desde el monte de delante hasta el pozo principal, recorrer las salas bajo techo y salir por la gruta. */
    private static void walk(boolean where) {
        var y = m.layout();
        // una celda pisable junto a la vía, ya dentro de la boca
        int sx = m.wx(1, 3), sz = m.wz(1, 3), sy = m.floor(3) + 1;
        while (sy < m.floor(3) + 4 && !(floor(sx, sy - 1, sz) && free(sx, sy, sz) && free(sx, sy + 1, sz))) sy++;
        var door = new BlockPos(sx, sy, sz);
        // de fuera adentro: vale cualquier celda a cielo abierto a 40 bloques de la boca desde la que se llegue
        int far = 0; long wild = 0;
        for (long q : into(door, 56)) {
            var o = BlockPos.of(q); int d = Math.max(Math.abs(o.getX() - m.x), Math.abs(o.getZ() - m.z));
            if (d > far && !roof(o.getX(), o.getY(), o.getZ())) { far = d; wild = q; }
        }
        var pit = y.rooms.stream().filter(o -> o.zone() == Mineshafts.Zone.PIT_HEAD).findFirst().orElseThrow();
        String mouth = far >= 40 && around(flood(door, 4096, o -> ramp(o) || roof(o.getX(), o.getY(), o.getZ())), pit.x(), pit.y() + 1, pit.z(), 3, 2) ? "se entra por la boca" : "NO se entra por la boca";
        mouth += " (desde fuera, a " + far + " bloques" + (wild == 0 ? "" : ", " + BlockPos.of(wild).toShortString()) + ")";
        int by = pit.y() + 1;
        while (by < pit.y() + 4 && !(floor(pit.x() + 2, by - 1, pit.z() + 2) && free(pit.x() + 2, by, pit.z() + 2))) by++;
        var seen = flood(new BlockPos(pit.x() + 2, by, pit.z() + 2), 4096, true);
        int rooms = 0, decks = 0, total = 0; StringBuilder miss = new StringBuilder();
        for (var o : y.rooms) if (around(seen, o.x(), o.y() + 1, o.z(), 3, 2)) rooms++; else miss.append(' ').append(o.zone()).append('@').append(o.x()).append(',').append(o.y()).append(',').append(o.z());
        for (var o : y.shafts) for (int h = o.bottom(); h <= o.top(); h += 16) {
            total++;
            boolean got = false;
            for (int d = -6; d <= 6 && !got; d++) for (int e : new int[]{-6, -5, 5, 6}) got |= seen.contains(BlockPos.asLong(o.x() + d, h + 1, o.z() + e)) || seen.contains(BlockPos.asLong(o.x() + e, h + 1, o.z() + d));
            if (got) decks++; else miss.append(" pozo@").append(o.x()).append(',').append(h).append(',').append(o.z());
        }
        String cave = "sin gruta"; Set<Long> path = null;
        if (!y.cave.isEmpty()) {
            var e = y.cave.get(y.cave.size() - 1); var b = y.cave.get(y.cave.size() - 9);
            // como la rampa, el final de la gruta puede ir a cielo abierto: se sigue por donde hay techo o por sus pasos
            int last = -1;
            for (int i = 0; i < y.cave.size(); i++) if (around(seen, y.cave.get(i).x(), y.cave.get(i).y(), y.cave.get(i).z(), 2, 3)) last = i;
            path = flood(new BlockPos(pit.x() + 2, by, pit.z() + 2), 4096, o -> y.cave.stream().anyMatch(c -> Math.abs(o.getX() - c.x()) <= 3 && Math.abs(o.getZ() - c.z()) <= 3 && Math.abs(o.getY() - c.y()) <= 4) || roof(o.getX(), o.getY(), o.getZ()));
            cave = (around(path, b.x(), b.y(), b.z(), 2, 3) ? "por dentro se llega a la gruta" : "por dentro NO se llega a la gruta") + " (techado hasta el paso " + last + " de " + y.cave.size() + ")";
            int ey = e.y() + 1;
            while (ey < e.y() + 4 && !(floor(e.x(), ey - 1, e.z()) && free(e.x(), ey, e.z()))) ey++;
            boolean out = false;
            for (long q : flood(new BlockPos(e.x(), ey, e.z()), 24, false)) { var o = BlockPos.of(q); out |= Math.hypot(o.getX() - e.x(), o.getZ() - e.z()) > 16 && !roof(o.getX(), o.getY(), o.getZ()); }
            cave += out ? " y se sale al monte" : " pero NO se sale al monte";
        }
        if (where) { // dónde se corta lo que no se alcanza
            for (var o : y.rooms) if (!around(seen, o.x(), o.y() + 1, o.z(), 3, 2)) for (var g : y.galleries) {
                boolean a0 = Math.abs(g.x0() - o.x()) <= o.half() + 2 && Math.abs(g.z0() - o.z()) <= o.half() + 2, a1 = Math.abs(g.x1() - o.x()) <= o.half() + 2 && Math.abs(g.z1() - o.z()) <= o.half() + 2;
                if (a0 == a1) continue;
                trace("sala " + o.zone() + " " + o.x() + "," + o.y() + "," + o.z(), seen, a0 ? g.x1() : g.x0(), a0 ? g.z1() : g.z0(), a0 ? g.x0() : g.x1(), a0 ? g.z0() : g.z1(), g.y());
            }
            if (path != null) for (int i = 0; i < y.cave.size(); i++) { var c = y.cave.get(i); if (around(path, c.x(), c.y(), c.z(), 2, 3)) continue;
                System.out.println("DEV   gruta cortada en el paso " + i + " " + c.x() + "," + c.y() + "," + c.z() + " (" + i + " de " + y.cave.size() + ")");
                for (int k = Math.max(0, i - 3); k < Math.min(y.cave.size(), i + 4); k++) { var d = y.cave.get(k); StringBuilder b = new StringBuilder("DEV     paso " + k + " " + d.x() + "," + d.y() + "," + d.z() + ":"); for (int h = -1; h <= 4; h++) b.append(' ').append(BuiltInRegistries.BLOCK.getKey(get(d.x(), d.y() + h, d.z()).getBlock()).getPath()); System.out.println(b); }
                break; }
        }
        System.out.println("DEV galerias anda: " + mouth + "; bajo techo " + seen.size() + " celdas, salas " + rooms + "/" + y.rooms.size() + ", rellanos " + decks + "/" + total + ", " + cave + (miss.length() == 0 ? "" : "; faltan" + miss));
        if (where) {
            // la rampa, desde la boca hacia abajo: a qué altura se llega y qué hay en la celda
            var down = flood(door, 4096, o -> ramp(o) || roof(o.getX(), o.getY(), o.getZ()));
            System.out.println("DEV   puerta " + door.toShortString() + " " + get(door.getX(), door.getY(), door.getZ()) + " sobre " + get(door.getX(), door.getY() - 1, door.getZ()) + ", suelo de la mina " + m.g + ", celdas " + down.size());
            for (int v = -2; v <= m.start() + 2; v += 2) {
                StringBuilder b = new StringBuilder("DEV   rampa v " + v + " suelo " + (m.floor(v) - m.g) + ":");
                for (int u = -3; u <= 3; u++) { int got = -999; for (int h = m.floor(v) + 5; h >= m.floor(v) - 2; h--) if (down.contains(BlockPos.asLong(m.wx(u, v), h, m.wz(u, v)))) { got = h; break; } b.append(' ').append(got == -999 ? "-" : "" + (got - m.floor(v))); }
                for (int h = 0; h <= 4; h++) b.append(" | ").append(BuiltInRegistries.BLOCK.getKey(get(m.wx(1, v), m.floor(v) + h, m.wz(1, v)).getBlock()).getPath());
                System.out.println(b);
            }
        }
    }
}
