package com.fallencities.mixin.tacz;

import com.fallencities.compat.TaczNpcs;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El NPC armado de TaCZ NPCs con el TaCZ oficial: ver {@link TaczNpcs}. */
@Pseudo
@Mixin(targets = "mod.cdv.tnpc.entity.AutoGunOperator", remap = false)
public abstract class AutoGunOperatorMixin {
    @Shadow private boolean drawn;
    @Unique private String fallencities$gun = "";

    @ModifyExpressionValue(method = "shoot(Ljava/util/function/Supplier;Ljava/util/function/Supplier;)Lcom/tacz/guns/api/entity/ShootResult;", at = @At(value = "INVOKE", target = "Ljava/lang/System;currentTimeMillis()J"))
    private long fallencities$clock(long pc) { return TaczNpcs.now(); }

    @ModifyExpressionValue(method = "heldGunType()Lcom/tacz/guns/api/item/GunTabType;", at = @At(value = "INVOKE", target = "Lcom/tacz/guns/resource/index/CommonGunIndex;getType()Ljava/lang/String;"))
    private String fallencities$type(String type) { return TaczNpcs.gunType(type); }

    /** Solo empuñaba la primera arma: con otra recogida del suelo no salían balas. */
    @Inject(method = "onTickServerSide", at = @At("HEAD"))
    private void fallencities$draw(CallbackInfo ci) {
        var me = (LivingEntity) (Object) this;
        if (me.level().isClientSide()) return;
        String g = TaczNpcs.gun(me.getMainHandItem());
        if (g.isEmpty()) return;
        if (!g.equals(fallencities$gun)) { fallencities$gun = g; drawn = false; }
        else if (drawn) TaczNpcs.cool(me);
    }
}
