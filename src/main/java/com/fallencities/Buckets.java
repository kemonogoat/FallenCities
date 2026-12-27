package com.fallencities;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.fluids.FluidUtil;

/** Cubetas en los bloques de Create Diesel Generators: un clic llena o vacía su depósito, como en un tanque de Create. */
@EventBusSubscriber(modid = FallenCities.ID)
final class Buckets {
    private Buckets() {}

    @SubscribeEvent
    static void click(PlayerInteractEvent.RightClickBlock e) {
        var p = e.getEntity();
        if (p.isSecondaryUseActive() || FluidUtil.getFluidHandler(e.getItemStack()).isEmpty()) return;
        if (!BuiltInRegistries.BLOCK.getKey(e.getLevel().getBlockState(e.getPos()).getBlock()).getNamespace().equals("createdieselgenerators")) return;
        if (!FluidUtil.interactWithFluidHandler(p, e.getHand(), e.getLevel(), e.getPos(), e.getFace())) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
    }
}
