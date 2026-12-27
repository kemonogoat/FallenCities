package com.fallencities.build;

import com.fallencities.FallenCities;
import com.fallencities.plan.Tokyo;
import com.fallencities.plan.WorldPlan;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;

/** En el geofrente no nace nada solo: la luz basta contra casi todo, pero no contra slimes ni peces. */
@EventBusSubscriber(modid = FallenCities.ID)
public final class TokyoGeoGuard {
    @SubscribeEvent
    public static void check(MobSpawnEvent.PositionCheck e) {
        MobSpawnType how = e.getSpawnType();
        if (how != MobSpawnType.NATURAL && how != MobSpawnType.CHUNK_GENERATION && how != MobSpawnType.PATROL) return;
        if (!(e.getLevel().getLevel() instanceof net.minecraft.server.level.ServerLevel l) || l.dimension() != Level.OVERWORLD) return;
        WorldPlan p = WorldPlan.current();
        Tokyo t = p == null ? null : p.tokyoKnown();
        if (t != null && t.inside((int) Math.floor(e.getX()), (int) Math.floor(e.getY()), (int) Math.floor(e.getZ()))) e.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
    }

    private TokyoGeoGuard() {}
}
