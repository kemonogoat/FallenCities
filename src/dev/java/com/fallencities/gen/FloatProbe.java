package com.fallencities.gen;

import com.fallencities.plan.WorldPlan;
import java.lang.reflect.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

/** Chunks de una ciudad sin servidor: terreno liso con la altura del plan y CityGen de verdad encima. */
public final class FloatProbe {
    private static MappedRegistry<Biome> biomes;
    /** Lo que han tardado CityGen y, aparte, FloatGen, en ns. */
    public static long all, own; public static int n;

    public static ChunkAccess chunk(WorldPlan p, ChunkGenerator g, int cx, int cz) throws Exception {
        if (biomes == null) {
            biomes = new MappedRegistry<>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
            Registry.register(biomes, Biomes.PLAINS, new Biome.BiomeBuilder().hasPrecipitation(false).temperature(.8f).downfall(.4f).specialEffects(new BiomeSpecialEffects.Builder().waterColor(1).waterFogColor(1).fogColor(1).skyColor(1).build())
                .mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build());
        }
        var c = new ProtoChunk(new ChunkPos(cx, cz), UpgradeData.EMPTY, LevelHeightAccessor.create(-64, 384), biomes, null);
        var q = new BlockPos.MutableBlockPos();
        for (int x = cx << 4; x < (cx << 4) + 16; x++) for (int z = cz << 4; z < (cz << 4) + 16; z++) {
            int t = (int) Math.round(p.t.at(x, z));
            for (int y = Math.min(t, 40) - 40; y <= Math.max(t, 62); y++) c.setBlockState(q.set(x, y, z), (y > t ? Blocks.WATER : y == t ? Blocks.GRASS_BLOCK : y > t - 4 ? Blocks.DIRT : Blocks.STONE).defaultBlockState(), false);
        }
        Heightmap.primeHeightmaps(c, EnumSet.allOf(Heightmap.Types.class));
        c.setPersistedStatus(ChunkStatus.CARVERS);
        var l = (WorldGenLevel) Proxy.newProxyInstance(FloatProbe.class.getClassLoader(), new Class<?>[]{WorldGenLevel.class}, (o, m, a) -> {
            if (m.getName().equals("getBiome")) { var b = (BlockPos) a[0]; return p.t.biome(b.getX(), b.getY(), b.getZ()); }
            Class<?> r = m.getReturnType();
            return r == boolean.class ? (Object) false : r == int.class ? (Object) 0 : r == long.class ? (Object) 0L : r == float.class ? (Object) 0f : r == double.class ? (Object) 0d : null;
        });
        var city = p.cityNear((cx << 4) + 8, (cz << 4) + 8, 200);
        long t0 = System.nanoTime();
        try { CityGen.run(l, c, g); } catch (NoClassDefFoundError e) { FloatGen.run(new W(l, c), p, city); } // el metro pide clases de Create que aquí no están: ese chunk se queda sin metro ni afueras
        long t1 = System.nanoTime();
        var d = new ProtoChunk(new ChunkPos(cx, cz), UpgradeData.EMPTY, LevelHeightAccessor.create(-64, 384), biomes, null); // solo lo mío, en vacío, para medirlo
        d.setPersistedStatus(ChunkStatus.CARVERS);
        long t2 = System.nanoTime();
        FloatGen.run(new W(l, d), p, city);
        if (++n > 40) { all += t1 - t0; own += System.nanoTime() - t2; } // los primeros, con la máquina virtual fría, no cuentan
        return c;
    }

    private FloatProbe() {}
}
