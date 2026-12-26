package com.fallencities.dev;

import com.fallencities.Struct;
import com.fallencities.build.Theme;
import com.fallencities.plan.*;
import com.fallencities.util.Noise;
import java.nio.file.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Una ciudad subterránea entera sin servidor, en un terreno inventado con cuevas, agua y lava. Con tools/suelto.sh y «clase com.fallencities.dev.Cueva».
 * Lee de -Dfc.bajo=<archivo> una orden por línea: «semilla n» (la dibuja; con un nombre de variante, la primera desde n que lo sea) y las de {@link Bajo}. */
public final class Cueva {
    private static Registry<Biome> biomes;

    public static void go() throws Exception {
        var plains = net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS).value();
        var reg = new MappedRegistry<Biome>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        Registry.register(reg, Biomes.PLAINS, plains); reg.freeze(); biomes = reg;
        Bajo b = null;
        for (String s : Files.readAllLines(Path.of(System.getProperty("fc.bajo")))) {
            String[] q = s.replaceAll("#.*", "").trim().split("\\s+");
            if (q[0].isEmpty()) continue;
            if (q[0].equals("semilla")) b = make(Long.parseLong(q[1]), q.length > 2 ? q[2] : null, q.length > 3); else b.cmd(q);
        }
    }

    private static int top(int x, int z) { return 66 + (int) (22 * Noise.n2(77, x / 160., z / 160.)); }

    private static Bajo make(long seed, String kind, boolean ancient) throws Exception {
        var k = Landmarks.Spot.class.getDeclaredConstructors()[0]; k.setAccessible(true);
        Landmarks.Spot s; Undercity u;
        long t0;
        for (;; seed++) {
            s = (Landmarks.Spot) k.newInstance(Struct.UNDERCITY, 0, 0, 8, 8, top(8, 8), Direction.from2DDataValue((int) (seed & 3)), seed * 7919 + 13, Theme.TEMPERATE);
            t0 = System.nanoTime();
            u = Undercity.of(s, Cueva::top, -64);
            if (kind == null || u.kind.name().equals(kind) && u.ancient == ancient) break;
        }
        System.out.println("DEV semilla " + seed + " plano en " + (System.nanoTime() - t0) / 1000000 + " ms");
        LevelHeightAccessor h = LevelHeightAccessor.create(-64, 384);
        final Undercity fu = u; final int fg = s.g;
        var W = Class.forName("com.fallencities.gen.W"); var mk = W.getDeclaredConstructor(WorldGenLevel.class, ChunkAccess.class); mk.setAccessible(true);
        var L = Class.forName("com.fallencities.gen.Outskirts$Land"); var ml = L.getDeclaredConstructor(W); ml.setAccessible(true);
        var draw = Class.forName("com.fallencities.gen.UndercityGen").getDeclaredMethod("draw", W, L, Undercity.class, int.class); draw.setAccessible(true);
        long[] cost = {0, 0, 0};
        Bajo b = new Bajo(u, s, -64, 320, (cx, cz) -> { ProtoChunk c = new ProtoChunk(new ChunkPos(cx, cz), UpgradeData.EMPTY, h, biomes, null); rock(c); return c; });
        for (ChunkAccess c : b.c) {
            try {
                Object w = mk.newInstance(null, c), l = ml.newInstance(w);
                long t = System.nanoTime(); draw.invoke(null, w, l, fu, fg); t = System.nanoTime() - t;
                cost[0] += t; cost[1] = Math.max(cost[1], t); cost[2]++;
            } catch (java.lang.reflect.InvocationTargetException e) { throw new RuntimeException(e.getCause()); }
        }
        System.out.printf("DEV %d chunks, %.1f ms cada uno, peor %.0f; edificios %d en %d ms%n", cost[2], cost[0] / 1e6 / cost[2], cost[1] / 1e6, Lot.BUILT.sum(), Lot.NANOS.sum() / 1000000);
        return b;
    }

    /** Roca con cuevas llenas de aire, agua o lava, para poner a prueba las paredes. */
    private static void rock(ProtoChunk c) {
        int x0 = c.getPos().getMinBlockX(), z0 = c.getPos().getMinBlockZ();
        BlockState stone = Blocks.STONE.defaultBlockState(), deep = Blocks.DEEPSLATE.defaultBlockState(), grass = Blocks.GRASS_BLOCK.defaultBlockState(), air = Blocks.AIR.defaultBlockState(), lava = Blocks.LAVA.defaultBlockState(), water = Blocks.WATER.defaultBlockState(), bed = Blocks.BEDROCK.defaultBlockState();
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int t = top(x0 + x, z0 + z);
            for (int y = -64; y <= t; y++) {
                BlockState b = y == -64 ? bed : y < 0 ? deep : stone;
                if (y > -60 && y < t - 8 && Noise.n3(5, (x0 + x) / 18., y / 11., (z0 + z) / 18.) > .68) b = y < -54 ? lava : Noise.n2(9, (x0 + x) / 60., (z0 + z) / 60.) > .5 ? water : air;
                if (y == t) b = grass;
                if (!b.isAir()) c.getSection(c.getSectionIndex(y)).setBlockState(x, y & 15, z, b, false);
            }
        }
        Heightmap.primeHeightmaps(c, java.util.EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES));
    }

    private Cueva() {}
}
