package com.fallencities.compat;

import com.fallencities.FallenCities;
import java.util.Map;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** TaCZ NPCs solo mueve las piernas y olvida a los NPC que ya no están si hay Player Animator. Sin él lo hace esto. */
@EventBusSubscriber(modid = FallenCities.ID, value = Dist.CLIENT)
final class TaczNpcsClient {
    private static Map<Entity, AbstractClientPlayer> shown;
    private static boolean looked;

    private TaczNpcsClient() {}

    @SuppressWarnings("unchecked")
    private static void look() {
        looked = true;
        if (!ModList.get().isLoaded("tacznpcs") || ModList.get().isLoaded("playeranimator")) return;
        try { shown = (Map<Entity, AbstractClientPlayer>) Class.forName("mod.cdv.tnpc.client.render.AutoGunOperatorRenderer").getField("fakePlayerCache").get(null); }
        catch (ReflectiveOperationException | LinkageError e) { /* otra versión: se queda como estaba */ }
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Pre e) {
        if (!looked) look();
        if (shown == null || shown.isEmpty()) return;
        shown.keySet().removeIf(Entity::isRemoved);
        shown.forEach((npc, body) -> body.walkAnimation.update(Math.min((float) Math.hypot(npc.getX() - npc.xo, npc.getZ() - npc.zo) * 4, 1), .2F));
    }
}
