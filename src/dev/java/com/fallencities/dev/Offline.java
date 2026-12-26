package com.fallencities.dev;

import com.fallencities.plan.WorldPlan;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Un plan del mundo con el terreno de vanilla, sin servidor ni chunks: para contar cosas en muchas semillas. */
final class Offline {
    private static HolderLookup.Provider all;

    private static final class Level extends ServerLevel {
        long seed; ServerChunkCache src;
        private Level() { super(null, null, null, null, null, null, null, false, 0, null, false, null); }
        @Override public long getSeed() { return seed; }
        @Override public ServerChunkCache getChunkSource() { return src; }
        @Override public int getMaxBuildHeight() { return 320; }
        @Override public int getMinBuildHeight() { return -64; }
        @Override public int getHeight() { return 384; }
        @Override public void scheduleTick(net.minecraft.core.BlockPos p, net.minecraft.world.level.material.Fluid f, int n) {}
        @Override public void scheduleTick(net.minecraft.core.BlockPos p, net.minecraft.world.level.block.Block f, int n) {}
    }

    private static final class Source extends ServerChunkCache {
        ChunkGenerator gen; RandomState rs;
        private Source() { super(null, null, null, null, null, null, 0, 0, false, null, null, null); }
        @Override public ChunkGenerator getGenerator() { return gen; }
        @Override public RandomState randomState() { return rs; }
    }

    /** Mundo imitado del último plan. */
    static ServerLevel last;

    static WorldPlan plan(long seed) throws Exception {
        if (all == null) {
            all = VanillaRegistries.createLookup();
            if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(java.nio.file.Files.createTempDirectory("fc-suelto"));
            if (net.neoforged.fml.ModList.get() == null) {
                var m = net.neoforged.fml.ModList.of(java.util.List.of(), java.util.List.of());
                for (var f : m.getClass().getDeclaredMethods()) if (f.getName().equals("setLoadedMods")) { f.setAccessible(true); f.invoke(m, java.util.List.of()); }
            }
        }
        var u = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); u.setAccessible(true);
        var un = (sun.misc.Unsafe) u.get(null);
        Level l = (Level) un.allocateInstance(Level.class); Source c = (Source) un.allocateInstance(Source.class);
        c.gen = all.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.NORMAL).value().overworld().orElseThrow().generator();
        c.rs = RandomState.create(((NoiseBasedChunkGenerator) c.gen).generatorSettings().value(), all.lookupOrThrow(Registries.NOISE), seed);
        l.seed = seed; l.src = c; last = l;
        var k = WorldPlan.class.getDeclaredConstructor(ServerLevel.class); k.setAccessible(true);
        return k.newInstance(l);
    }

    private Offline() {}
}
