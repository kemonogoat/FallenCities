package com.fallencities.dev;

import com.fallencities.build.Pack;
import com.fallencities.build.Vox;
import com.google.gson.JsonParser;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** Repaso de un paquete ya horneado: quita lo que flota y comunica las plantas a las que no se puede llegar. */
final class Access {
    static boolean pass(Vox v, int x, int y, int z) { return Dev.pass(v, x, y, z); }

    static boolean ladder(Vox v, int x, int y, int z) { return Dev.ladder(v, x, y, z); }

    static boolean rail(BlockState b) { return b != null && net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath().endsWith("catwalk_railing"); }

    /** ¿Hay un panel de barandilla en ese lado de la celda? */
    static boolean panel(Vox v, int x, int y, int z, int dx, int dz) {
        BlockState b = v.get(x, y, z);
        return rail(b) && com.fallencities.build.B.set(b, dx > 0 ? "east" : dx < 0 ? "west" : dz > 0 ? "south" : "north", "true") == b;
    }

    static int at(Vox v, int x, int y, int z) { return (y * (v.sz + 2) + z + 1) * (v.sx + 2) + x + 1; }

    static boolean[] reach(Vox v) {
        var q = new ArrayDeque<int[]>();
        boolean[] ok = new boolean[(v.sx + 2) * (v.sz + 2) * (v.sy + 2)];
        for (int x = -1; x <= v.sx; x++) for (int z = -1; z <= v.sz; z++) if (x < 0 || z < 0 || x == v.sx || z == v.sz) { q.add(new int[]{x, v.g + 1, z}); ok[at(v, x, v.g + 1, z)] = true; }
        spread(v, q, ok, null);
        return ok;
    }

    /** Camina, salta un bloque, cae hasta tres y trepa. */
    static void spread(Vox v, ArrayDeque<int[]> q, boolean[] ok, List<int[]> seen) {
        while (!q.isEmpty()) {
            int[] c = q.poll();
            if (seen != null) seen.add(c);
            int x = c[0], y = c[1], z = c[2];
            for (int k = 0; k < 6; k++) {
                int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), nz = z + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (nx < -1 || nz < -1 || nx > v.sx || nz > v.sz) continue;
                for (int dy = k > 3 ? (k == 4 ? 1 : -1) : -3; dy <= (k > 3 ? (k == 4 ? 1 : -1) : 1); dy++) {
                    int ny = y + dy;
                    if (ny < 1 || ny >= v.sy - 1 || !pass(v, nx, ny, nz) || !pass(v, nx, ny + 1, nz)) continue;
                    if (k > 3 && !ladder(v, x, y, z) && !ladder(v, x, ny, z)) continue;
                    if (dy > 0 && !pass(v, x, y + 2, z)) continue;
                    if (k < 4 && (panel(v, x, y, z, nx - x, nz - z) || panel(v, x, y + 1, z, nx - x, nz - z) || panel(v, nx, ny, nz, x - nx, z - nz) || panel(v, nx, ny + 1, nz, x - nx, z - nz))) continue;
                    boolean clear = true;
                    for (int t = dy; t < 0 && k < 4; t++) clear &= pass(v, nx, ny - t + 1, nz);
                    if (!clear) continue;
                    if (ladder(v, nx, ny, nz) || k < 4 && !pass(v, nx, ny - 1, nz) || nx < 0 || nz < 0 || nx == v.sx || nz == v.sz || ny == v.g + 1) {
                        int i = at(v, nx, ny, nz);
                        if (!ok[i]) { ok[i] = true; q.add(new int[]{nx, ny, nz}); }
                    }
                }
            }
        }
    }

    /** Sitio donde se está de pie bajo techo. */
    static boolean stand(Vox v, int x, int y, int z) {
        if (x < 0 || z < 0 || x >= v.sx || z >= v.sz || y < 1 || y >= v.sy - 2 || !v.solid(x, y - 1, z) || !pass(v, x, y, z) || !pass(v, x, y + 1, z)) return false;
        for (int k = 2; k < 26; k++) if (v.solid(x, y + k, z)) return true;
        return false;
    }

    static boolean full(Vox v, int x, int y, int z) {
        BlockState b = v.get(x, y, z);
        return b != null && !b.isAir() && !b.is(BlockTags.LEAVES) && b.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    static final int[][] DIR = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
    static final String[] LADDER = {"south", "north", "east", "west"};

    static final List<Integer> touched = new ArrayList<>();

    record Fix(double cost, int[] a, int len, int dir, boolean up) {}

    /** Repara v y anota cada cambio en c (texto por celda). Devuelve cuántos pasos abrió. */
    static int repair(Vox v, String[] c, Set<Integer> keep) {
        int lay = v.sx * v.sz, made = 0;
        Set<Integer> given = new HashSet<>();
        for (int turn = 0; turn < 400; turn++) {
            boolean[] ok = reach(v), seen = ok.clone();
            List<int[]> best = null; int size = 0;
            for (int y = 1; y < v.sy - 2; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
                int i = at(v, x, y, z);
                if (seen[i] || !stand(v, x, y, z)) continue;
                var q = new ArrayDeque<int[]>(); var l = new ArrayList<int[]>(); seen[i] = true; q.add(new int[]{x, y, z});
                spread(v, q, seen, l);
                int n = 0; for (int[] p : l) if (stand(v, p[0], p[1], p[2])) n++;
                if (n > size && !given.contains(key(v, l))) { size = n; best = l; }
            }
            if (best == null || size < 10) break;
            // del más barato al más caro, hasta dar con uno que de verdad lleve a la zona aislada
            List<Fix> all = new ArrayList<>();
            for (int[] p : best) if (stand(v, p[0], p[1], p[2])) { Fix g = cheapest(v, c, ok, p, keep, lay); if (g != null) all.add(g); }
            all.sort(Comparator.comparingDouble(Fix::cost));
            boolean good = false; int most = 0, tries = 0, step = Math.max(1, all.size() / 60);
            for (int k = 0; k < all.size() && !good && tries < 70; k += k < 12 ? 1 : step, tries++) {
                String[] old = c.clone(); touched.clear();
                apply(v, c, all.get(k), lay);
                boolean[] now = reach(v); int got = 0;
                for (int[] p : best) if (stand(v, p[0], p[1], p[2]) && now[at(v, p[0], p[1], p[2])]) got++;
                good = got * 2 >= size; most = Math.max(most, got);
                if (!good) for (int i : touched) { c[i] = old[i]; v.set(i % v.sx, i / lay, i % lay / v.sx, old[i] == null ? null : old[i].isEmpty() ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : Pack.state(old[i])); }
            }
            if (good) { made++; given.clear(); } else { given.add(key(v, best)); if (only != null && size > 60) { int a = 999, b = 0; for (int[] p : best) { a = Math.min(a, p[1]); b = Math.max(b, p[1]); } int[] p = best.get(0); System.out.println("AISLADA " + size + " celdas y" + (a - v.g) + ".." + (b - v.g) + " desde " + Arrays.toString(p) + " techo " + near(v, c, ok, best) + " opciones " + all.size() + " mejor " + most); } }
        }
        return made;
    }

    /** Qué hay bajo el suelo de la zona aislada, para saber por qué no se puede abrir. */
    static String near(Vox v, String[] c, boolean[] ok, List<int[]> l) {
        Map<String, Integer> m = new HashMap<>();
        for (int[] p : l) if (stand(v, p[0], p[1], p[2])) { var b = new StringBuilder(); for (int h = 1; h < 9 && p[1] - h > 0; h++) { String s = c[((p[1] - h) * v.sz + p[2]) * v.sx + p[0]]; b.append(ok[at(v, p[0], p[1] - h, p[2])] ? "*" : "").append(s == null ? "?" : s.isEmpty() ? "-" : s.split("[\\[|]")[0].replaceAll(".*:", "")).append(' '); } m.merge(b.toString(), 1, Integer::sum); }
        return m.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(2).toList().toString();
    }

    static int key(Vox v, List<int[]> l) { int m = Integer.MAX_VALUE; for (int[] p : l) m = Math.min(m, at(v, p[0], p[1], p[2])); return m; }

    /** Partes de una subida que ya existe: no se tocan. */
    static boolean climb(String[] c, int i) { return i < c.length && c[i] != null && (c[i].contains("ladder") || c[i].contains("stairs") && !c[i].contains("half=top") || c[i].contains("_door")); }

    static Fix cheapest(Vox v, String[] c, boolean[] ok, int[] p, Set<Integer> keep, int lay) {
        Fix b = null;
        // pared por medio: abrir un hueco de una puerta
        for (int d = 0; d < 4; d++) for (int len = 1; len <= 5; len++) {
            int x = p[0] + DIR[d][0] * (len + 1), z = p[2] + DIR[d][1] * (len + 1);
            if (x < -1 || z < -1 || x > v.sx || z > v.sz) continue;
            boolean hall = ok[at(v, x, p[1], z)]; // también vale salir de lado: rellanos de ascensor en esquina
            for (int e = 0; e < 4 && !hall; e++) if (e / 2 != d / 2) {
                int ex = x - DIR[d][0] + DIR[e][0], ez = z - DIR[d][1] + DIR[e][1];
                hall = ex >= 0 && ez >= 0 && ex < v.sx && ez < v.sz && ok[at(v, ex, p[1], ez)] && v.solid(ex, p[1] - 1, ez);
            }
            if (!hall) continue;
            boolean can = true; int hit = 0;
            for (int k = 1; k <= len; k++) for (int u = 0; u < 2; u++) { int i = ((p[1] + u) * v.sz + p[2] + DIR[d][1] * k) * v.sx + p[0] + DIR[d][0] * k; can &= !keep.contains(i); if (!pass(v, p[0] + DIR[d][0] * k, p[1] + u, p[2] + DIR[d][1] * k)) hit++; }
            double cost = 4 + hit * 1.5 + len;
            if (can && (b == null || cost < b.cost)) b = new Fix(cost, p, len, d, false);
        }
        // suelo por medio: escalera de mano contra una pared, desde la planta de abajo o la de arriba
        for (int s = -1; s <= 1; s += 2) for (int h = 2; h <= 14; h++) {
            int y = p[1] + s * h;
            if (y < 1 || y >= v.sy - 2) break;
            if (!ok[at(v, p[0], y, p[2])] || !v.solid(p[0], y - 1, p[2])) continue;
            int lo = Math.min(y, p[1]), hi = Math.max(y, p[1]);
            for (int d = 0; d < 4; d++) {
                int wx = p[0] + DIR[d][0], wz = p[2] + DIR[d][1], miss = 0, hit = 0; boolean can = wx >= 0 && wz >= 0 && wx < v.sx && wz < v.sz;
                for (int q = lo; q < hi && can; q++) {
                    int i = (q * v.sz + p[2]) * v.sx + p[0], w = (q * v.sz + wz) * v.sx + wx;
                    can = !keep.contains(i) && !climb(c, i);
                    if (!pass(v, p[0], q, p[2])) hit++;
                    if (!full(v, wx, q, wz)) { miss++; can &= !keep.contains(w) && !climb(c, w); if (!v.empty(wx, q, wz)) hit++; }
                }
                double cost = 8 + h * .5 + hit * 2 + miss * 2.5;
                if (can && (b == null || cost < b.cost)) b = new Fix(cost, new int[]{p[0], lo, p[2]}, hi - lo, d, true);
            }
            break;
        }
        return b;
    }

    static void put(Vox v, String[] c, int x, int y, int z, String s) { if (x < 0 || z < 0 || x >= v.sx || z >= v.sz || (y + 1) * v.sx * v.sz > c.length) return; touched.add((y * v.sz + z) * v.sx + x); c[(y * v.sz + z) * v.sx + x] = s; v.set(x, y, z, s.isEmpty() ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : Pack.state(s)); }

    static void apply(Vox v, String[] c, Fix f, int lay) {
        int[] p = f.a;
        if (!f.up) {
            for (int k = 1; k <= f.len; k++) {
                int x = p[0] + DIR[f.dir][0] * k, z = p[2] + DIR[f.dir][1] * k;
                for (int u = 0; u < 2; u++) if (!pass(v, x, p[1] + u, z)) put(v, c, x, p[1] + u, z, "");
                if (x >= 0 && z >= 0 && x < v.sx && z < v.sz && pass(v, x, p[1] - 1, z)) put(v, c, x, p[1] - 1, z, floor(c, v, p));
            }
            return;
        }
        int wx = p[0] + DIR[f.dir][0], wz = p[2] + DIR[f.dir][1];
        String base = floor(c, v, new int[]{p[0], p[1] + f.len, p[2]});
        for (int y = p[1]; y < p[1] + f.len; y++) {
            if (!full(v, wx, y, wz)) put(v, c, wx, y, wz, base);
            put(v, c, p[0], y, p[2], "minecraft:ladder[facing=" + LADDER[f.dir] + "]");
        }
    }

    static String floor(String[] c, Vox v, int[] p) {
        String s = full(v, p[0], p[1] - 1, p[2]) ? c[((p[1] - 1) * v.sz + p[2]) * v.sx + p[0]] : null;
        return s == null || s.isEmpty() || s.contains("barrel") ? "minecraft:stone_bricks" : s;
    }

    /** Lianas sin nada a lo que agarrarse y trozos sueltos en el aire. */
    static int floating(Vox v, String[] c, Map<Integer, String> tags, Map<Integer, String> loot) {
        int lay = v.sx * v.sz, n = 0;
        for (int y = c.length / lay - 2; y > 0; y--) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
            int i = (y * v.sz + z) * v.sx + x;
            if (c[i] == null || !c[i].startsWith("minecraft:vine")) continue;
            boolean on = c[i + lay] != null && c[i + lay].startsWith("minecraft:vine");
            for (int[] d : DIR) on |= v.solid(x + d[0], y, z + d[1]);
            if (!on && !v.solid(x, y + 1, z)) { put(v, c, x, y, z, ""); n++; }
        }
        boolean[] ok = new boolean[c.length]; var q = new ArrayDeque<Integer>();
        for (int i = 0; i < c.length; i++) if (i < lay * (v.g + 2) && (c[i] == null || !c[i].isEmpty())) { ok[i] = true; q.add(i); }
        while (!q.isEmpty()) {
            int i = q.poll(), x = i % v.sx, y = i / lay, z = i % lay / v.sx;
            for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                int nx = x + dx, ny = y + dy, nz = z + dz;
                if (nx < 0 || ny < 0 || nz < 0 || nx >= v.sx || ny >= c.length / lay || nz >= v.sz) continue;
                int k = (ny * v.sz + nz) * v.sx + nx;
                if (ok[k] || c[k] == null || c[k].isEmpty()) continue;
                ok[k] = true; q.add(k);
            }
        }
        for (int i = 0; i < c.length; i++) if (!ok[i] && c[i] != null && !c[i].isEmpty()) { put(v, c, i % v.sx, i / lay, i % lay / v.sx, ""); tags.remove(i); loot.remove(i); n++; }
        return n;
    }

    static int var(DataInputStream in) throws IOException { int n = 0, s = 0, b; do { b = in.readUnsignedByte(); n |= (b & 127) << s; s += 7; } while (b > 127); return n; }

    static Set<String> only;

    static void zip(String from, String to) throws Exception {
        try (ZipFile z = new ZipFile(from); var out = new ZipOutputStream(new FileOutputStream(to))) {
            byte[] index = z.getInputStream(z.getEntry("index.json")).readAllBytes();
            var root = JsonParser.parseString(new String(index, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var e : root.getAsJsonArray("items")) {
                var o = e.getAsJsonObject(); String name = o.get("name").getAsString();
                if (only != null && !only.contains(name)) continue;
                boolean open = o.getAsJsonObject("use").has("park");
                byte[] raw = z.getInputStream(z.getEntry("b/" + name + ".bin")).readAllBytes();
                var in = new DataInputStream(new ByteArrayInputStream(raw));
                int sx = in.readUnsignedShort(), sy = in.readUnsignedShort(), sz = in.readUnsignedShort(), g = in.readUnsignedShort(), n = in.readUnsignedShort();
                String[] pal = new String[n + 2], c = new String[sx * sy * sz]; pal[1] = "";
                for (int k = 2; k < pal.length; k++) pal[k] = in.readUTF();
                in.readInt();
                for (int i = 0; i < c.length; ) { int k = var(in), m = var(in); Arrays.fill(c, i, i + m, pal[k]); i += m; }
                Map<Integer, String> tags = new TreeMap<>(), loot = new TreeMap<>();
                for (var m : List.of(tags, loot)) for (int k = in.readInt(); k > 0; k--) { int i = in.readInt(); m.put(i, in.readUTF()); }
                Vox v = new Vox(sx, sy + 6, sz, g);
                for (int i = 0; i < c.length; i++) if (c[i] != null) {
                    if (c[i].contains("minecraft:iron_door")) c[i] = c[i].replace("minecraft:iron_door", "minecraft:spruce_door");
                    v.set(i % sx, i / (sx * sz), i % (sx * sz) / sx, c[i].isEmpty() ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : Pack.state(c[i]));
                }
                int air = open ? 0 : floating(v, c, tags, loot);
                com.fallencities.build.Finish.connect(v); // barandillas y vallas cierran el paso cuando se unen
                Set<Integer> keep = new HashSet<>(tags.keySet()); keep.addAll(loot.keySet());
                int ways = open ? 0 : repair(v, c, keep);
                if (only != null) { boolean[] ok = reach(v); for (int y : new int[]{-5, -4, -3, -2, -1, 0, 1, 2, 3}) for (int zz = 0; zz < sz; zz++) { var b = new StringBuilder("REP y" + y + " "); for (int xx = 0; xx < sx; xx++) b.append(ladder(v, xx, y + g, zz) ? 'H' : ok[at(v, xx, y + g, zz)] ? '.' : pass(v, xx, y + g, zz) ? stand(v, xx, y + g, zz) ? 'o' : ' ' : '#'); System.out.println(b); } }
                if (only != null || air + ways > 0) System.out.println("ARREGLO " + name + " pasos " + ways + " flotantes " + air);
                // altura real: lo borrado por arriba no debe contar para zombies ni botín
                int last = c.length - 1, lay = sx * sz; while (last > lay * (g + 4) && (c[last] == null || c[last].isEmpty())) last--;
                int h = Math.min(sy, last / lay + 2); o.addProperty("h", h); if (h < sy) { System.out.println("RECORTE " + name + " " + sy + " a " + h); c = Arrays.copyOf(c, h * lay); }
                out.putNextEntry(new ZipEntry("b/" + name + ".bin")); out.write(Mapa.bin(c, sx, h, sz, g, tags, loot)); out.closeEntry();
            }
            out.putNextEntry(new ZipEntry("index.json")); out.write(root.toString().getBytes(StandardCharsets.UTF_8)); out.closeEntry();
        }
    }
}
