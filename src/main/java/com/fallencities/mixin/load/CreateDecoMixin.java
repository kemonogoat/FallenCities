package com.fallencities.mixin.load;

import com.fallencities.LoadOrder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lo primero que llama el constructor de Create Deco. */
@Pseudo
@Mixin(targets = "com.github.talrey.createdeco.CreativeTabs", remap = false)
public abstract class CreateDecoMixin {
    @Inject(method = "register", at = @At("HEAD"))
    private static void fallencities$wait(CallbackInfo ci) { LoadOrder.awaitCreate(); }
}
