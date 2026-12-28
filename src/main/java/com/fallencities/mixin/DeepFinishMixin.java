package com.fallencities.mixin;

import com.fallencities.FallenCities;
import com.fallencities.gen.DeepGen;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La bajada a las cavernas y los pasos desde las minas van encima de todo lo demás. */
@Mixin(ChunkGenerator.class)
abstract class DeepFinishMixin {
    @Inject(method = "applyBiomeDecoration", at = @At("RETURN"))
    private void fallencities$deep(WorldGenLevel level, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        try {
            DeepGen.finish(level, chunk, (ChunkGenerator) (Object) this);
        } catch (Throwable t) {
            FallenCities.LOG.error("[FallenCities] fallo al construir lo hondo del chunk {}", chunk.getPos(), t);
        }
    }
}
