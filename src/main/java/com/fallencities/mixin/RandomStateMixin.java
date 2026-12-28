package com.fallencities.mixin;

import com.fallencities.gen.Solid;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Con {@code cuevas.pocas_cuevas}, el terreno se calcula macizo. */
@Mixin(RandomState.class)
abstract class RandomStateMixin {
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;noiseRouter()Lnet/minecraft/world/level/levelgen/NoiseRouter;"))
    private NoiseRouter fallencities$solid(NoiseGeneratorSettings settings, Operation<NoiseRouter> op) {
        return Solid.router(settings, op.call(settings));
    }
}
