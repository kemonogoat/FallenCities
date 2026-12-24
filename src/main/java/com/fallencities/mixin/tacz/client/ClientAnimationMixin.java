package com.fallencities.mixin.tacz.client;

import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sin Player Animator, recargar o golpear daba un error por cada NPC a la vista. */
@Pseudo
@Mixin(targets = "mod.cdv.tnpc.client.ClientAnimationManager", remap = false)
public abstract class ClientAnimationMixin {
    @Inject(method = {"reload", "melee"}, at = @At("HEAD"), cancellable = true)
    private static void fallencities$optional(int id, CallbackInfo ci) { if (!ModList.get().isLoaded("playeranimator")) ci.cancel(); }
}
