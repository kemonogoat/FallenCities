package com.fallencities.mixin.load;

import com.fallencities.LoadOrder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.simibubi.create.Create", remap = false)
public abstract class CreateMixin {
    @Inject(method = "onCtor", at = @At("HEAD"))
    private static void fallencities$starts(CallbackInfo ci) { LoadOrder.createStarts(); }

    @Inject(method = "onCtor", at = @At("RETURN"))
    private static void fallencities$ready(CallbackInfo ci) { LoadOrder.createReady(); }
}
