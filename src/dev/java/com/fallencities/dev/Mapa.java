package com.fallencities.dev;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.util.datafix.*;
import net.minecraft.world.level.block.state.BlockState;

/** Lee mapas del jugador (cualquier versión) sin abrirlos: convierte sus chunks en memoria, dibuja planos y recorta edificios. */
final class Mapa {
    record Sec(BlockState[] pal, byte[] small, short[] big) { BlockState at(int i) { return pal[small != null ? small[i] & 255 : big[i]]; } }
    static final class Ch { final Map<Integer, Sec> s = new HashMap<>(); final Map<Long, CompoundTag> be = new HashMap<>(); }
    static Path dir;
    static final Map<Long, Optional<Ch>> C = new ConcurrentHashMap<>();
    static final Map<String, byte[]> R = new ConcurrentHashMap<>();
    static final Map<BlockState, Integer> COL = new ConcurrentHashMap<>();

    static long key(int x, int z) { return (long) x << 32 | z & 0xffffffffL; }

    static CompoundTag raw(int cx, int cz) throws IOException {
        byte[] f = R.computeIfAbsent("r." + (cx >> 5) + "." + (cz >> 5) + ".mca", n -> { try { Path p = dir.resolve(n); return Files.exists(p) ? Files.readAllBytes(p) : new byte[0]; } catch (IOException e) { return new byte[0]; } });
        int o = ((cx & 31) + (cz & 31) * 32) * 4;
        if (f.length < 8192) return null;
        int sec = (f[o] & 255) << 16 | (f[o + 1] & 255) << 8 | f[o + 2] & 255;
        if (sec == 0) return null;
        int p = sec * 4096, n = (f[p] & 255) << 24 | (f[p + 1] & 255) << 16 | (f[p + 2] & 255) << 8 | f[p + 3] & 255;
        InputStream in = new ByteArrayInputStream(f, p + 5, n - 1);
        return NbtIo.read(new DataInputStream(new BufferedInputStream(f[p + 4] == 1 ? new java.util.zip.GZIPInputStream(in) : new java.util.zip.InflaterInputStream(in))), NbtAccounter.unlimitedHeap());
    }

    static Optional<Ch> chunk(int cx, int cz) { return C.computeIfAbsent(key(cx, cz), k -> { for (int i = 0; ; i++) try { return Optional.ofNullable(read(cx, cz)); } catch (Exception e) { if (i < 3) continue; System.out.println("MAPA chunk " + cx + " " + cz + " " + e); return Optional.empty(); } }); }

    static Ch read(int cx, int cz) throws Exception {
        CompoundTag t = raw(cx, cz);
        if (t == null) return null;
        int v = NbtUtils.getDataVersion(t, 99);
        try { t = DataFixTypes.CHUNK.updateToCurrentVersion(DataFixers.getDataFixer(), t.copy(), v); }
        catch (RuntimeException e) { // alguna entidad rota impide convertirlo: se prueba sin ellas
            for (CompoundTag q : new CompoundTag[]{t, t.getCompound("Level")}) for (String k : new String[]{"Entities", "TileEntities", "TileTicks", "Biomes"}) q.remove(k);
            t = DataFixTypes.CHUNK.updateToCurrentVersion(DataFixers.getDataFixer(), t, v);
        }
        Ch c = new Ch();
        for (Tag q : t.getList("sections", 10)) {
            CompoundTag s = (CompoundTag) q, b = s.getCompound("block_states");
            ListTag pl = b.getList("palette", 10);
            if (pl.isEmpty()) continue;
            BlockState[] pal = new BlockState[pl.size()];
            for (int i = 0; i < pal.length; i++) pal[i] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), pl.getCompound(i));
            if (pal.length == 1 && pal[0].isAir()) continue;
            byte[] sm = pal.length <= 256 ? new byte[4096] : null; short[] bg = sm == null ? new short[4096] : null;
            long[] d = b.getLongArray("data");
            if (d.length > 0) {
                int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(pal.length - 1)), per = 64 / bits; long mask = (1L << bits) - 1;
                for (int i = 0; i < 4096; i++) { int x = (int) (d[i / per] >>> i % per * bits & mask); if (sm != null) sm[i] = (byte) x; else bg[i] = (short) x; }
            }
            c.s.put((int) s.getByte("Y"), new Sec(pal, sm, bg));
        }
        for (Tag q : t.getList("block_entities", 10)) { CompoundTag b = (CompoundTag) q; c.be.put(BlockPos.asLong(b.getInt("x"), b.getInt("y"), b.getInt("z")), b); }
        return c;
    }

    static BlockState at(Ch c, int x, int y, int z) { Sec s = c.s.get(y >> 4); return s == null ? null : s.at((y & 15) << 8 | (z & 15) << 4 | x & 15); }
    static BlockState at(int x, int y, int z) { Ch c = chunk(x >> 4, z >> 4).orElse(null); return c == null ? null : at(c, x, y, z); }

    static void load(int x0, int z0, int x1, int z1) {
        int w = (x1 >> 4) - (x0 >> 4) + 1, d = (z1 >> 4) - (z0 >> 4) + 1;
        IntStream.range(0, w * d).parallel().forEach(i -> chunk((x0 >> 4) + i % w, (z0 >> 4) + i / w));
    }

    static int color(BlockState s) {
        return COL.computeIfAbsent(s, q -> {
            String n = BuiltInRegistries.BLOCK.getKey(q.getBlock()).getPath();
            if (n.contains("water") || n.contains("kelp") || n.contains("seagrass")) return 0x3060b0; if (n.contains("lava")) return 0xe06010;
            if (n.contains("grass") || n.contains("leaves") || n.contains("fern") || n.contains("vine")) return n.contains("leaves") ? 0x305a20 : 0x6a9a48;
            Tex.Box[] b = Tex.boxes(q); long r = 0, g = 0, e = 0, k = 0;
            for (Tex.Box x : b) for (Tex.Img t : x.t) if (t != null) { for (int p : t.p) if (p >>> 24 > 60) { r += p >> 16 & 255; g += p >> 8 & 255; e += p & 255; k++; } break; }
            return k == 0 ? 0x808080 : (int) (r / k) << 16 | (int) (g / k) << 8 | (int) (e / k);
        });
    }

    static void plano(String out, int x0, int z0, int x1, int z1, int st, int px, int yMax) throws Exception {
        int W = (x1 - x0) / st, D = (z1 - z0) / st;
        int[] h = new int[W * D], c = new int[W * D];
        int cw = (x1 - 1 >> 4) - (x0 >> 4) + 1, cd = (z1 - 1 >> 4) - (z0 >> 4) + 1; boolean keep = cw * cd < 700;
        IntStream.range(0, cw * cd).parallel().forEach(i -> {
            int cx = (x0 >> 4) + i % cw, cz = (z0 >> 4) + i / cw; Ch k = null;
            for (int t = 0; t < 4; t++) try { k = keep ? chunk(cx, cz).orElse(null) : read(cx, cz); break; } catch (Exception e) { }
            if (k == null) return;
            for (int z = cz * 16; z < cz * 16 + 16; z++) for (int x = cx * 16; x < cx * 16 + 16; x++) {
                if (x < x0 || z < z0 || x >= x1 || z >= z1 || (x - x0) % st != 0 || (z - z0) % st != 0) continue;
                int j = (z - z0) / st * W + (x - x0) / st; if (j >= h.length || (x - x0) / st >= W) continue;
                for (int y = yMax; y > -64; y--) { BlockState s = at(k, x, y, z); if (s == null) { if (k.s.get(y >> 4) == null) y = y >> 4 << 4; continue; } if (s.isAir() || s.is(net.minecraft.world.level.block.Blocks.BARRIER)) continue; h[j] = y; c[j] = color(s); break; }
            }
        });
        BufferedImage im = new BufferedImage(W * px, D * px, BufferedImage.TYPE_INT_RGB);
        for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
            int j = z * W + x, a = x > 0 && z > 0 ? h[j] - h[j - W - 1] : 0; double f = Math.max(.45, Math.min(1.35, 1 + a * .06)); int q = c[j];
            int rgb = Math.min(255, (int) ((q >> 16) * f)) << 16 | Math.min(255, (int) ((q >> 8 & 255) * f)) << 8 | Math.min(255, (int) ((q & 255) * f));
            for (int u = 0; u < px; u++) for (int v = 0; v < px; v++) im.setRGB(x * px + u, z * px + v, rgb);
        }
        Graphics2D g = im.createGraphics(); int grid = Math.max(16, (x1 - x0) / 10 / 16 * 16); g.setFont(new Font("SansSerif", Font.BOLD, 11));
        for (int x = Math.ceilDiv(x0, grid) * grid; x < x1; x += grid) { int u = (x - x0) / st * px; g.setColor(new Color(255, 0, 0, 90)); g.drawLine(u, 0, u, D * px); g.setColor(Color.RED); g.drawString("" + x, u + 2, 11); }
        for (int z = Math.ceilDiv(z0, grid) * grid; z < z1; z += grid) { int v = (z - z0) / st * px; g.setColor(new Color(255, 0, 0, 90)); g.drawLine(0, v, W * px, v); g.setColor(Color.RED); g.drawString("" + z, 2, v + 11); }
        javax.imageio.ImageIO.write(im, "png", new File(out));
    }

    static final Set<String> STREET = Set.of("stone", "andesite", "polished_andesite", "gravel", "grass_block", "dirt", "coarse_dirt", "cobblestone", "smooth_stone", "stone_bricks", "gray_concrete", "light_gray_concrete", "white_concrete", "diorite", "stone_slab", "smooth_stone_slab", "podzol", "cyan_terracotta", "gray_terracotta", "black_concrete", "gray_wool", "light_gray_wool", "polished_diorite", "gray_concrete_powder", "light_gray_concrete_powder", "tuff", "deepslate", "sand");
    static String id(BlockState s) { return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath(); }

    /** Cota de la calle: moda de la altura del suelo en el anillo que rodea el recorte. */
    static int ground(int x0, int z0, int x1, int z1) {
        Map<Integer, Integer> n = new HashMap<>();
        for (int x = x0 - 3; x <= x1 + 3; x++) for (int z = z0 - 3; z <= z1 + 3; z++) {
            if (x >= x0 && x <= x1 && z >= z0 && z <= z1) continue;
            for (int y = 200; y > -40; y--) { BlockState s = at(x, y, z); if (s == null || s.isAir() || s.canBeReplaced() || s.is(net.minecraft.tags.BlockTags.LEAVES) || s.is(net.minecraft.tags.BlockTags.LOGS)) continue; if (STREET.contains(id(s)) && !id(s).endsWith("slab")) n.merge(y, 1, Integer::sum); break; }
        }
        return n.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(64);
    }
    static int top(int x0, int z0, int x1, int z1) { for (int y = 318; y > -60; y--) { int n = 0; for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) { BlockState s = at(x, y, z); if (s != null && !s.isAir() && !id(s).contains("barrier")) n++; } if (n > 2) return y; } return 64; }

    /** Láminas con todos los recortes de una lista. */
    static void laminas(String out, String list, int cols, int per) throws Exception {
        List<String[]> l = new ArrayList<>(); for (String q : Files.readAllLines(Path.of(list))) if (!q.isBlank() && !q.startsWith("#")) l.add(q.trim().split(" +"));
        for (int pg = 0; pg * per < l.size(); pg++) {
            List<String[]> sub = l.subList(pg * per, Math.min(l.size(), (pg + 1) * per)); int W = 330, H = 300;
            BufferedImage im = new BufferedImage(W * cols, H * ((sub.size() + cols - 1) / cols), BufferedImage.TYPE_INT_RGB); Graphics2D g = im.createGraphics(); g.setFont(new Font("SansSerif", Font.BOLD, 13));
            for (int i = 0; i < sub.size(); i++) {
                String[] a = sub.get(i); int x0 = Integer.parseInt(a[1]), z0 = Integer.parseInt(a[2]), x1 = Integer.parseInt(a[3]), z1 = Integer.parseInt(a[4]);
                load(x0 - 4, z0 - 4, x1 + 4, z1 + 4); int gr = ground(x0, z0, x1, z1), tp = top(x0, z0, x1, z1);
                double yaw = switch (a[5]) { case "N" -> -30; case "S" -> 150; case "E" -> 60; default -> -120; }, pi = 28, y = Math.toRadians(yaw), p = Math.toRadians(pi), R0 = Math.max(Math.hypot(x1 - x0, z1 - z0) * .8, (tp - gr) * .95) * 1.2 + 4;
                double[] eye = {(x0 + x1) / 2.0 + Math.sin(y) * Math.cos(p) * R0, gr + (tp - gr) * .45 + Math.sin(p) * R0, (z0 + z1) / 2.0 - Math.cos(y) * Math.cos(p) * R0};
                File f = new File(out + "_tmp.png"); Shot.render(Mapa::at, new int[]{x0, gr - 1, z0}, new int[]{x1, tp + 1, z1}, eye, yaw, pi, 60, W, H, f);
                g.drawImage(javax.imageio.ImageIO.read(f), i % cols * W, i / cols * H, null); g.setColor(Color.RED); g.drawString(a[0] + " " + (x1 - x0 + 1) + "x" + (z1 - z0 + 1) + " h" + (tp - gr) + " g" + gr, i % cols * W + 4, i / cols * H + 14); f.delete();
            }
            javax.imageio.ImageIO.write(im, "png", new File(out + pg + ".png"));
        }
    }

    /* ---------- exportación al formato de paquete ---------- */

    static final Set<String> SOIL = Set.of("grass_block", "dirt", "coarse_dirt", "podzol", "sand", "rooted_dirt", "clay", "stone", "granite", "diorite", "andesite", "gravel", "deepslate", "tuff", "bedrock", "water", "lava", "coal_ore", "iron_ore", "copper_ore", "gold_ore", "redstone_ore", "lapis_ore", "diamond_ore", "sandstone", "calcite", "smooth_basalt", "dripstone_block", "pointed_dripstone", "cobblestone", "obsidian", "red_sand", "mycelium", "snow_block");
    static final Set<String> TURF = Set.of("grass_block", "dirt", "coarse_dirt", "podzol", "rooted_dirt", "mycelium");

    /** Texto del bloque, null = no tocar, "" = aire. */
    static String cell(BlockState s) {
        if (s == null || s.isAir()) return "";
        String n = id(s);
        if (n.contains("command_block") || n.contains("barrier") || n.equals("light") || n.contains("structure_") || n.contains("jigsaw") || n.contains("portal") || n.contains("tripwire") || n.equals("fire") || n.equals("tnt") || n.contains("piston") || n.equals("snow") || n.contains("ender_chest") || n.contains("shulker_box") || n.contains("player_head") || n.contains("player_wall_head")) return "";
        if (n.equals("lava") || n.equals("lava_cauldron")) return "minecraft:magma_block";
        if (n.equals("bedrock")) return "minecraft:deepslate";
        if (n.contains("chest")) return "minecraft:barrel[facing=up]";
        String t = net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(s);
        return s.is(net.minecraft.tags.BlockTags.LEAVES) ? t.replace("persistent=false", "persistent=true") : t;
    }

    static void saca(String out, String source, String list) throws Exception {
        com.google.gson.JsonArray items = new com.google.gson.JsonArray();
        try (var zip = new java.util.zip.ZipOutputStream(new FileOutputStream(out))) {
            for (String ln : Files.readAllLines(Path.of(list))) {
                if (ln.isBlank() || ln.startsWith("#")) continue;
                String[] a = ln.trim().split(" +"); int x0 = Integer.parseInt(a[1]), z0 = Integer.parseInt(a[2]), x1 = Integer.parseInt(a[3]), z1 = Integer.parseInt(a[4]);
                load(x0 - 4, z0 - 4, x1 + 4, z1 + 4);
                int w0 = x1 - x0 + 1, d0 = z1 - z0 + 1, gr = ground(x0, z0, x1, z1), tp = top(x0, z0, x1, z1), sx = Math.ceilDiv(w0, 16) * 16, sz = Math.ceilDiv(d0, 16) * 16;
                // sótano: mientras haya suficientes bloques que no sean del terreno
                int y0 = gr;
                while (y0 > gr - 14 && y0 > -60) { int n = 0; for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) { BlockState s = at(x, y0 - 1, z); if (s != null && !SOIL.contains(id(s))) n++; } if (n < w0 * d0 * .12) break; y0--; }
                // centrado, con la fachada en el borde que da a la calle
                char f = a[5].charAt(0); int px = f == 'W' ? 0 : f == 'E' ? sx - w0 : (sx - w0) / 2, pz = f == 'N' ? 0 : f == 'S' ? sz - d0 : (sz - d0) / 2, sy = tp - y0 + 2, g = gr - y0, lay = sx * sz;
                String[] c = new String[lay * sy];
                int[] cut = a.length > 8 ? Arrays.stream(a[8].split(",")).mapToInt(Integer::parseInt).toArray() : null; // trozo de vecino que se borra
                Map<Integer, String> tags = new TreeMap<>(), loot = new TreeMap<>();
                for (int y = y0; y < y0 + sy; y++) for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) {
                    BlockState s = at(x, y, z); int i = ((y - y0) * sz + z - z0 + pz) * sx + x - x0 + px;
                    if (y <= gr && s != null && (y == gr ? TURF : SOIL).contains(id(s))) continue;
                    if (y == gr && s != null && s.isAir() && y0 == gr) continue; // el agua a ras de suelo es una piscina: se queda
                    c[i] = cut != null && x >= cut[0] && z >= cut[1] && x <= cut[2] && z <= cut[3] && y >= cut[4] ? "" : cell(s);
                    long q = BlockPos.asLong(x, y, z); CompoundTag b = chunk(x >> 4, z >> 4).map(k -> k.be.get(q)).orElse(null);
                    if (c[i].startsWith("minecraft:barrel") || c[i].startsWith("minecraft:dispenser") || c[i].startsWith("minecraft:dropper")) loot.put(i, a[7]);
                    else if (b != null && (id(s).contains("banner") || id(s).contains("_head") || id(s).contains("skull"))) { b = b.copy(); for (String u : new String[]{"x", "y", "z", "keepPacked"}) b.remove(u); tags.put(i, b.toString()); }
                }
                // si trae pocos contenedores se añaden barriles junto a las paredes de dentro
                Random r = new Random(a[0].hashCode()); int want = Math.max(3, w0 * d0 * (tp - gr) / 5 / 170);
                for (int k = 0; k < 9000 && loot.size() < want; k++) {
                    int x = 2 + r.nextInt(sx - 4), z = 2 + r.nextInt(sz - 4), y = g + 1 + r.nextInt(Math.max(1, sy - g - 4)), i = (y * sz + z) * sx + x;
                    if (!"".equals(c[i]) || !"".equals(c[i + lay]) || !full(c[i - lay]) || c[i - lay] != null && c[i - lay].contains("leaves")) continue;
                    boolean roof = false; for (int u = 2; u < 7 && y + u < sy; u++) roof |= full(c[i + u * lay]);
                    int wall = 0, free = 0, door = 0; for (int q : new int[]{1, -1, sx, -sx}) { if (full(c[i + q])) wall++; if ("".equals(c[i + q])) free++; if (c[i + q] != null && c[i + q].contains("door")) door++; }
                    if (roof && wall == 1 && free >= 2 && door == 0) { c[i] = "minecraft:barrel[facing=up]"; loot.put(i, a[7]); }
                }
                String name = source.toLowerCase(Locale.ROOT) + "_" + a[0];
                zip.putNextEntry(new java.util.zip.ZipEntry("b/" + name + ".bin")); zip.write(bin(c, sx, sy, sz, g, tags, loot)); zip.closeEntry();
                var o = new com.google.gson.JsonObject(); o.addProperty("name", name); o.addProperty("w", sx); o.addProperty("d", sz); o.addProperty("h", sy); o.addProperty("g", g); o.addProperty("front", a[5]);
                var u = new com.google.gson.JsonObject(); for (String q : a[6].split(",")) u.addProperty(q.split(":")[0], Integer.parseInt(q.split(":")[1])); o.add("use", u); items.add(o);
                System.out.println("MAPA saca " + name + " " + sx + "x" + sz + " h" + sy + " g" + g + " calle " + gr + " botin " + loot.size() + " datos " + tags.size());
                if (C.size() > 900) C.clear();
            }
            var j = new com.google.gson.JsonObject(); j.addProperty("format", 1); j.addProperty("source", source + " (uso local, no redistribuir)"); j.add("items", items);
            zip.putNextEntry(new java.util.zip.ZipEntry("index.json")); zip.write(j.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)); zip.closeEntry();
        }
    }

    static final Map<String, Boolean> FULL = new ConcurrentHashMap<>();
    static boolean full(String s) {
        if (s == null || s.isEmpty()) return s == null;
        return FULL.computeIfAbsent(s, q -> { try { return net.minecraft.commands.arguments.blocks.BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), q, false).blockState().isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO); } catch (Exception e) { return false; } });
    }

    static void var(ByteArrayOutputStream o, int n) { while (n > 127) { o.write(n & 127 | 128); n >>= 7; } o.write(n); }

    static byte[] bin(String[] c, int sx, int sy, int sz, int g, Map<Integer, String> tags, Map<Integer, String> loot) throws IOException {
        Map<String, Integer> pal = new LinkedHashMap<>(); ByteArrayOutputStream runs = new ByteArrayOutputStream(); int last = -1, n = 0;
        for (String s : c) { int k = s == null ? 0 : s.isEmpty() ? 1 : pal.computeIfAbsent(s, q -> pal.size() + 2); if (k == last) { n++; continue; } if (n > 0) { var(runs, last); var(runs, n); } last = k; n = 1; }
        var(runs, last); var(runs, n);
        ByteArrayOutputStream b = new ByteArrayOutputStream(); DataOutputStream o = new DataOutputStream(b);
        for (int k : new int[]{sx, sy, sz, g, pal.size()}) o.writeShort(k);
        for (String s : pal.keySet()) o.writeUTF(s);
        o.writeInt(runs.size()); runs.writeTo(o);
        for (var m : List.of(tags, loot)) { o.writeInt(m.size()); for (var e : m.entrySet()) { o.writeInt(e.getKey()); o.writeUTF(e.getValue()); } }
        return b.toByteArray();
    }

    static void run(String[] a) throws Exception {
        int[] n = new int[a.length]; for (int i = 2; i < a.length; i++) try { n[i] = Integer.parseInt(a[i]); } catch (Exception e) { }
        switch (a[1]) {
            case "abre" -> { dir = Path.of(String.join(" ", Arrays.copyOfRange(a, 2, a.length))); C.clear(); R.clear(); }
            case "plano" -> { plano(a[2], n[3], n[4], n[5], n[6], n[7], a.length > 8 ? n[8] : 1, a.length > 9 ? n[9] : 319); R.clear(); }
            case "vista" -> { // salida x0 y0 z0 x1 y1 z1 yaw pitch
                load(n[3], n[5], n[6], n[8]); int cx = (n[3] + n[6]) / 2, cz = (n[5] + n[8]) / 2, cy = (n[4] + n[7]) / 2;
                double yaw = n[9], pi = n[10], R0 = Math.max(Math.hypot(n[6] - n[3], n[8] - n[5]) * .8, (n[7] - n[4]) * .95) * 1.2 + 4;
                double y = Math.toRadians(yaw), p = Math.toRadians(pi);
                double[] eye = {cx + Math.sin(y) * Math.cos(p) * R0, cy + Math.sin(p) * R0, cz - Math.cos(y) * Math.cos(p) * R0};
                Shot.render(Mapa::at, new int[]{n[3], n[4], n[5]}, new int[]{n[6], n[7], n[8]}, eye, yaw, pi, 60, 760, 640, new File(a[2]));
            }
            case "saca" -> saca(a[2], a[3], String.join(" ", Arrays.copyOfRange(a, 4, a.length)));
            case "laminas" -> laminas(a[2], String.join(" ", Arrays.copyOfRange(a, 3, a.length)), 5, 25);
            default -> throw new IllegalArgumentException(a[1]);
        }
    }
}
