package com.fallencities.dev;

import com.fallencities.FCConfig;
import com.fallencities.gen.DeepGen;
import com.fallencities.plan.Cavern;
import com.fallencities.plan.Caves;
import com.fallencities.plan.WorldPlan;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Map;
import java.util.TreeMap;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

/**
 * Pruebas del subsuelo. Con -Dfc.cuevas=pocas,cavernas (o «no») se encienden las opciones de [cuevas] antes de crear el mundo.
 * Órdenes: hondo en x z | cueva [n] | caverna | bajada | gen radio | corte salida largo [sur] [desfase] | planta salida lado y
 * | mapa salida lado | menas radio | huella radio | tiempo | foto salida dx y dz yaw pitch [fov]
 */
@EventBusSubscriber(modid = "fallencities")
final class Hondo {
    private static int x, y, z;

    @SubscribeEvent
    static void options(ServerAboutToStartEvent e) throws Exception {
        String q = System.getProperty("fc.cuevas");
        if (q == null) return;
        for (String[] o : new String[][]{{"FEW_CAVES", "pocas"}, {"CRYSTAL_CAVERNS", "cavernas"}}) {
            var f = FCConfig.class.getDeclaredField(o[0]);
            f.setAccessible(true);
            ((net.neoforged.neoforge.common.ModConfigSpec.BooleanValue) f.get(null)).set(q.contains(o[1]));
        }
        System.out.println("DEV cuevas: pocas_cuevas=" + FCConfig.fewCaves() + " cavernas_de_cristal=" + FCConfig.caverns());
    }

    static void run(MinecraftServer s, String[] a) throws Exception {
        ServerLevel l = s.overworld();
        WorldPlan p = WorldPlan.of(l);
        switch (a[1]) {
            case "en" -> { x = n(a[2]); z = n(a[3]); y = 0; }
            case "cueva" -> {
                long t = System.nanoTime();
                Caves.Net c = Caves.nearest(p, x, z, 4);
                if (c == null) { System.out.println("DEV no hay cueva (¿opción apagada?)"); return; }
                x = c.x; y = c.y; z = c.z;
                System.out.println("DEV cueva: boca " + x + " " + y + " " + z + ", " + c.size + " puntos; plan " + (System.nanoTime() - t) / 1000000 + " ms");
            }
            case "caverna", "bajada" -> {
                long t = System.nanoTime();
                Cavern c = Cavern.nearest(p, x, z, 2);
                if (c == null) { System.out.println("DEV no hay caverna (¿opción apagada?)"); return; }
                Cavern.Mouth m = c.mouth();
                System.out.println("DEV caverna: centro " + c.x + " " + c.z + " alcance " + c.r + ", bajada " + m + "; plan " + (System.nanoTime() - t) / 1000000 + " ms");
                if (a[1].equals("caverna")) { x = c.x; z = c.z; y = -30; } else if (m != null) { x = m.x(); z = m.z(); y = m.g(); }
                // extensión: columnas huecas cada 8 bloques
                int open = 0, wet = 0, x0 = 1 << 30, x1 = -(1 << 30), z0 = 1 << 30, z1 = -(1 << 30);
                long vol = 0;
                for (int i = c.x - c.r; i <= c.x + c.r; i += 8) for (int j = c.z - c.r; j <= c.z + c.r; j += 8) {
                    int[] q = Cavern.column(p, i, j);
                    if (q == null) continue;
                    open++; vol += q[1] - q[0] - 1;
                    if (q[0] < Cavern.LAVA) wet++;
                    x0 = Math.min(x0, i); x1 = Math.max(x1, i); z0 = Math.min(z0, j); z1 = Math.max(z1, j);
                }
                System.out.println("DEV caverna: " + (x1 - x0) + " x " + (z1 - z0) + " bloques, " + open * 64 + " columnas, lava " + wet * 100 / Math.max(1, open) + " %, altura media " + vol / Math.max(1, open));
            }
            case "gen" -> World.run(s, new String[]{"gen", "" + x, "" + z, a[2]});
            case "corte" -> {
                int len = n(a[3]), shift = a.length > 5 ? n(a[5]) : 0, top = 150;
                boolean south = a.length > 4 && a[4].equals("sur");
                BufferedImage im = new BufferedImage(len * 2, (top + 64) * 2, BufferedImage.TYPE_INT_RGB);
                BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
                for (int i = 0; i < len; i++) {
                    int bx = south ? x + shift : x - len / 2 + i, bz = south ? z - len / 2 + i : z + shift;
                    LevelChunk c = l.getChunk(bx >> 4, bz >> 4);
                    int h = c.getHeight(Heightmap.Types.OCEAN_FLOOR, bx, bz);
                    for (int by = -64; by < top; by++) paint(im, i * 2, (top - 1 - by) * 2, color(c.getBlockState(at.set(bx, by, bz)), l, at, by > h));
                }
                ImageIO.write(im, "png", new File(a[2]));
            }
            case "planta" -> {
                int side = n(a[3]), by = n(a[4]);
                BufferedImage im = new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB);
                BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
                for (int i = 0; i < side; i++) for (int j = 0; j < side; j++) {
                    int bx = x - side / 2 + i, bz = z - side / 2 + j;
                    LevelChunk c = l.getChunk(bx >> 4, bz >> 4);
                    im.setRGB(i, j, color(c.getBlockState(at.set(bx, by, bz)), l, at, false));
                }
                ImageIO.write(im, "png", new File(a[2]));
            }
            case "mapa" -> { // cuánto hueco hay bajo cada columna; en rojo, donde se abre a la superficie
                int side = n(a[3]);
                BufferedImage im = new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB);
                BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
                long holes = 0, air = 0;
                for (int cx = (x - side / 2) >> 4; cx <= (x + side / 2) >> 4; cx++) for (int cz = (z - side / 2) >> 4; cz <= (z + side / 2) >> 4; cz++) {
                    LevelChunk c = l.getChunk(cx, cz);
                    for (int k = 0; k < 256; k++) {
                        int bx = cx * 16 + (k & 15), bz = cz * 16 + (k >> 4), i = bx - x + side / 2, j = bz - z + side / 2;
                        if (i < 0 || j < 0 || i >= side || j >= side) continue;
                        int h = c.getHeight(Heightmap.Types.OCEAN_FLOOR, bx, bz), n = 0, low = 999;
                        for (int by = -59; by < h - 6; by++) if (c.getBlockState(at.set(bx, by, bz)).isAir()) { n++; low = Math.min(low, by); }
                        air += n;
                        boolean hole = h < p.t.at(bx, bz) - 8;
                        if (hole) holes++;
                        int g = 70 + Math.max(0, Math.min(90, h - 50));
                        int rgb = hole ? 0xff2020 : n == 0 ? g / 2 << 16 | g << 8 | g / 2 : low < -20 ? rgb(255, 255 - Math.min(255, n * 6), 0) : rgb(Math.max(0, 200 - n * 8), 200, 255);
                        if (h < p.t.sea - 1 && n == 0) rgb = 0x3355aa;
                        im.setRGB(i, j, rgb);
                    }
                }
                System.out.println("DEV mapa: " + side + "x" + side + ", " + air + " bloques de aire bajo tierra (" + String.format("%.1f", air * 256.0 / side / side) + " por chunk), " + holes + " columnas abiertas a la superficie");
                ImageIO.write(im, "png", new File(a[2]));
            }
            case "menas", "huella" -> {
                int r = n(a[2]), chunks = 0;
                Map<String, Long> count = new TreeMap<>();
                long hash = 1;
                BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
                for (int cx = (x >> 4) - r; cx <= (x >> 4) + r; cx++) for (int cz = (z >> 4) - r; cz <= (z >> 4) + r; cz++) {
                    LevelChunk c = l.getChunk(cx, cz);
                    chunks++;
                    for (int by = -64; by < 200; by++) for (int k = 0; k < 256; k++) {
                        BlockState b = c.getBlockState(at.set(cx * 16 + (k & 15), by, cz * 16 + (k >> 4)));
                        String id = BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
                        if (a[1].equals("huella")) { hash = hash * 31 + id.hashCode(); continue; }
                        if (id.endsWith("_ore")) id = id.replace("deepslate_", "");
                        else if (by > 50 || !(b.isAir() || id.equals("lava") || id.equals("water") || id.startsWith("amethyst") || id.contains("quartz") || id.equals("budding_amethyst") || id.equals("barrel") || id.equals("spawner"))) continue;
                        count.merge(id.equals("cave_air") ? "air" : id, 1L, Long::sum);
                    }
                }
                if (a[1].equals("huella")) System.out.println("DEV huella de " + chunks + " chunks: " + Long.toHexString(hash));
                else {
                    int n = chunks;
                    System.out.println("DEV menas y huecos por chunk (" + n + " chunks, aire y líquidos solo bajo y=50): " + count.entrySet().stream().map(e -> e.getKey() + " " + String.format("%.1f", e.getValue() / (double) n)).collect(java.util.stream.Collectors.joining(", ")));
                }
            }
            case "tiempo" -> {
                long c = DeepGen.CHUNKS.sumThenReset(), t = DeepGen.NANOS.sumThenReset();
                System.out.println("DEV excavar: " + c + " chunks, " + String.format("%.2f", t / 1e6 / Math.max(1, c)) + " ms cada uno (con esperas entre hilos)");
            }
            case "foto" -> World.shotAt(l, a[2], x + n(a[3]) + .5, a[4].startsWith("~") ? p.t.at(x + n(a[3]), z + n(a[5])) + Double.parseDouble(a[4].substring(1)) : Double.parseDouble(a[4]), z + n(a[5]) + .5, Double.parseDouble(a[6]), Double.parseDouble(a[7]), a.length > 8 ? Double.parseDouble(a[8]) : 70, p);
            default -> System.out.println("DEV hondo: orden desconocida " + a[1]);
        }
    }

    private static int n(String s) { return Integer.parseInt(s); }

    private static int rgb(int r, int g, int b) { return r << 16 | g << 8 | b; }

    private static void paint(BufferedImage im, int x, int y, int c) { for (int k = 0; k < 4; k++) im.setRGB(x + (k & 1), y + (k >> 1), c); }

    private static int color(BlockState b, ServerLevel l, BlockPos at, boolean sky) {
        if (b.isAir()) return sky ? 0x9ec8ff : 0x0a0a0a;
        String id = BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
        if (id.endsWith("_ore")) return id.contains("coal") ? 0x262626 : id.contains("iron") ? 0xe8b090 : id.contains("copper") ? 0xd86830 : id.contains("gold") ? 0xffd820 : id.contains("redstone") ? 0xff1010 : id.contains("lapis") ? 0x1030ff : id.contains("diamond") ? 0x20f8f8 : id.contains("emerald") ? 0x10e050 : 0xff00ff;
        return switch (id) {
            case "stone" -> 0x8a8a8a;
            case "deepslate" -> 0x4c4c54;
            case "tuff" -> 0x666a60;
            case "smooth_basalt" -> 0x38383e;
            case "calcite" -> 0xd8d4c8;
            case "water" -> 0x2858d8;
            case "lava" -> 0xff6a00;
            case "bedrock" -> 0x202020;
            case "amethyst_block", "budding_amethyst", "amethyst_cluster" -> 0xa45ce6;
            case "quartz_block", "smooth_quartz" -> 0xf6f2ec;
            case "pearlescent_froglight" -> 0xffc8ff;
            case "sea_lantern" -> 0xb8f4ff;
            default -> b.getMapColor(l, at).col;
        };
    }
}
