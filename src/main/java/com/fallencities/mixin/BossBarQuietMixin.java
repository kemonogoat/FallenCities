package com.fallencities.mixin;

import com.fallencities.Quiet;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerBossEvent.class)
abstract class BossBarQuietMixin {
    @Inject(method = "addPlayer", at = @At("HEAD"), cancellable = true)
    private void fallencities$quiet(ServerPlayer player, CallbackInfo ci) { if (Quiet.hides(((BossEvent) (Object) this).getName())) ci.cancel(); }
}
