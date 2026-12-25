package com.fallencities.mixin;

import com.fallencities.FCConfig;
import com.fallencities.compat.RailPlacement;
import com.fallencities.plan.Rail;
import com.fallencities.plan.WorldPlan;
import java.util.List;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Quien pregunte dónde hay aldeas u otras estructuras no debe contar las que caerían en una ciudad o en una mina: allí nunca se generan. */
@Mixin(StructurePlacement.class)
abstract class StructurePlacementMixin {
    @Inject(method = "isStructureChunk", at = @At("RETURN"), cancellable = true)
    private void fallencities$city(ChunkGeneratorStructureState s, int x, int z, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() || (Object) this instanceof RailPlacement) return;
        WorldPlan p = WorldPlan.of(s);
        if (p == null) return;
        // con trenes de fuera, la parada de la zona es la de la ciudad: una aldea cercana se la quitaría
        if (Rail.LIVE && fallencities$village(s) && !p.terminalsNear((x << 4) + 8, (z << 4) + 8, 1500).isEmpty()) { cir.setReturnValue(false); return; }
        if (p.mineKnown((x << 4) + 8, (z << 4) + 8)) { cir.setReturnValue(false); return; }
        if (!p.inCityKnown((x << 4) + 8, (z << 4) + 8, 96)) return; // el mismo margen que WorldPlan.reserved
        List<? extends String> ok = FCConfig.STRUCTURES.get();
        if (!ok.isEmpty()) for (var set : s.possibleStructureSets()) if (set.value().placement() == (Object) this)
            for (var e : set.value().structures()) if (ok.contains(e.structure().unwrapKey().map(k -> k.location().toString()).orElse(""))) return;
        cir.setReturnValue(false);
    }

    @Unique
    private boolean fallencities$village(ChunkGeneratorStructureState s) {
        for (var set : s.possibleStructureSets()) if (set.value().placement() == (Object) this) for (var e : set.value().structures()) if (e.structure().is(StructureTags.VILLAGE)) return true;
        return false;
    }
}
