package com.fallencities.mixin.tacz;

import com.fallencities.compat.TaczNpcs;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Los NPC que sustituyen a mobs de estructuras aparecen desde el hilo del servidor. */
@Pseudo
@Mixin(targets = "mod.cdv.tnpc.TNPC$StructureSpawnHandler", remap = false)
public abstract class StructureSpawnMixin {
    @Inject(method = "onFinalizeSpawn", at = @At("HEAD"), cancellable = true)
    private static void fallencities$thread(FinalizeSpawnEvent e, CallbackInfo ci) { if (TaczNpcs.delay(e)) ci.cancel(); }
}
