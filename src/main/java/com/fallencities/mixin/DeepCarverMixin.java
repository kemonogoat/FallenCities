package com.fallencities.mixin;

import com.fallencities.FCConfig;
import com.fallencities.gen.DeepGen;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Las galerías y cavernas de {@code [cuevas]} se excavan donde Minecraft excava las suyas: en su lugar con pocas_cuevas y, si no, después, para poder cerrar lo que corten. */
@Mixin(NoiseBasedChunkGenerator.class)
abstract class DeepCarverMixin {
    @Inject(method = "applyCarvers", at = @At("HEAD"), cancellable = true)
    private void fallencities$instead(WorldGenRegion region, long seed, RandomState random, BiomeManager biomes, StructureManager structures, ChunkAccess chunk, GenerationStep.Carving step, CallbackInfo ci) {
        if (!FCConfig.fewCaves()) return;
        // DeepGen solo responde por el generador del mundo superior
        if (step == GenerationStep.Carving.AIR ? DeepGen.carve(region, chunk, (ChunkGenerator) (Object) this) : region.getLevel().dimension() == Level.OVERWORLD) ci.cancel();
    }

    @Inject(method = "applyCarvers", at = @At("RETURN"))
    private void fallencities$after(WorldGenRegion region, long seed, RandomState random, BiomeManager biomes, StructureManager structures, ChunkAccess chunk, GenerationStep.Carving step, CallbackInfo ci) {
        if (!FCConfig.fewCaves() && FCConfig.caverns() && step == GenerationStep.Carving.AIR) DeepGen.carve(region, chunk, (ChunkGenerator) (Object) this);
    }
}
