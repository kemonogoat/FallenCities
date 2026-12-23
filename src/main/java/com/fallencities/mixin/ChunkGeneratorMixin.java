package com.fallencities.mixin;

import com.fallencities.FCConfig;
import com.fallencities.FallenCities;
import com.fallencities.gen.CityGen;
import com.fallencities.plan.WorldPlan;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkGenerator.class)
abstract class ChunkGeneratorMixin {
    /** Antes que la naturaleza: así los árboles del bosque respetan el asfalto y la nieve cubre los tejados. */
    @Inject(method = "applyBiomeDecoration", at = @At("HEAD"))
    private void fallencities$build(WorldGenLevel level, ChunkAccess chunk, StructureManager sm, CallbackInfo ci) {
        try {
            CityGen.run(level, chunk, (ChunkGenerator) (Object) this);
        } catch (Throwable t) {
            FallenCities.LOG.error("[FallenCities] fallo al construir el chunk {}", chunk.getPos(), t);
        }
    }

    @WrapOperation(method = "applyBiomeDecoration", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/placement/PlacedFeature;placeWithBiomeCheck(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean fallencities$nature(PlacedFeature f, WorldGenLevel l, ChunkGenerator g, RandomSource r, BlockPos p, Operation<Boolean> op, @Local(ordinal = 2) int step) {
        int skip = CityGen.SKIP.get();
        if (skip != 0) {
            GenerationStep.Decoration[] d = GenerationStep.Decoration.values();
            GenerationStep.Decoration s = step < d.length ? d[step] : null;
            if (s == GenerationStep.Decoration.LAKES || s == GenerationStep.Decoration.FLUID_SPRINGS) return false;
            if ((skip & com.fallencities.gen.BunkerGen.DEEP) != 0 && (s == GenerationStep.Decoration.UNDERGROUND_STRUCTURES || s == GenerationStep.Decoration.LOCAL_MODIFICATIONS)) return false; // ni mazmorras ni geodas en un refugio
            if ((skip & CityGen.UNDER) != 0 && (s == GenerationStep.Decoration.UNDERGROUND_ORES || s == GenerationStep.Decoration.UNDERGROUND_DECORATION)) return false; // ni menas ni estalactitas en el metro
            if ((skip & CityGen.NATURE) != 0 && (s == GenerationStep.Decoration.VEGETAL_DECORATION || s == GenerationStep.Decoration.SURFACE_STRUCTURES || s == GenerationStep.Decoration.LOCAL_MODIFICATIONS)) return false;
        }
        return op.call(f, l, g, r, p);
    }

    /** La ciudad es solo ciudad: sin aldeas ni otras estructuras dentro ni pegadas. */
    @Inject(method = "tryGenerateStructure", at = @At("HEAD"), cancellable = true)
    private void fallencities$reserve(StructureSet.StructureSelectionEntry e, StructureManager sm, RegistryAccess ra, RandomState rs, StructureTemplateManager tm, long seed, ChunkAccess chunk, ChunkPos pos, SectionPos sp, CallbackInfoReturnable<Boolean> cir) {
        WorldPlan p = WorldPlan.of((ChunkGenerator) (Object) this);
        if (p == null || !p.reserved(pos.x, pos.z)) return;
        String id = e.structure().unwrapKey().map(k -> k.location().toString()).orElse("");
        if (!FCConfig.STRUCTURES.get().contains(id) && !id.equals("fallencities:train_station")) cir.setReturnValue(false);
    }
}
