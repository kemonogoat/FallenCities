package com.fallencities.mixin;

import com.fallencities.FCConfig;
import com.fallencities.FallenCities;
import com.fallencities.gen.CityGen;
import com.fallencities.plan.Outsiders;
import com.fallencities.plan.WorldPlan;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkGenerator.class)
abstract class ChunkGeneratorMixin {
    /** Antes que la naturaleza: así los árboles del bosque respetan el asfalto y la nieve cubre los tejados. */
    @Inject(method = "applyBiomeDecoration", at = @At("HEAD"))
    private void fallencities$build(WorldGenLevel level, ChunkAccess chunk, StructureManager sm, CallbackInfo ci) {
        try {
            CityGen.run(level, chunk, (ChunkGenerator) (Object) this);
        } catch (Throwable t) {
            FallenCities.LOG.error("[FallenCities] fallo al construir el chunk {}", chunk.getPos(), t);
        }
    }

    /** La última pasada natural deja toda la nieve en una capa: aquí vuelven los montículos de las ciudades frías. */
    @Inject(method = "applyBiomeDecoration", at = @At("RETURN"))
    private void fallencities$snow(WorldGenLevel level, ChunkAccess chunk, StructureManager sm, CallbackInfo ci) {
        com.fallencities.gen.ClimateGen.after(chunk);
        com.fallencities.gen.PipeGen.after(level, chunk, (ChunkGenerator) (Object) this); // la franja sin árboles
        com.fallencities.gen.BackroomsGen.after(level, chunk, (ChunkGenerator) (Object) this); // al final: nada natural se mete dentro
    }

    @WrapOperation(method = "applyBiomeDecoration", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/placement/PlacedFeature;placeWithBiomeCheck(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean fallencities$nature(PlacedFeature f, WorldGenLevel l, ChunkGenerator g, RandomSource r, BlockPos p, Operation<Boolean> op, @Local(ordinal = 2) int step) {
        int skip = CityGen.SKIP.get();
        // Terralith y ReTerraForged pelan la roca donde ven un acantilado: junto a un chunk aún sin retocar verían uno falso
        // y dejarían una raya de piedra en cada borde de chunk
        if ((skip & CityGen.MOVED) != 0 && step == GenerationStep.Decoration.RAW_GENERATION.ordinal() && fallencities$peels(f)) return false;
        if ((skip & ~CityGen.MOVED) != 0) {
            GenerationStep.Decoration[] d = GenerationStep.Decoration.values();
            GenerationStep.Decoration s = step < d.length ? d[step] : null;
            if (s == GenerationStep.Decoration.LAKES || s == GenerationStep.Decoration.FLUID_SPRINGS) return false;
            if (s == GenerationStep.Decoration.UNDERGROUND_STRUCTURES && (skip & (com.fallencities.gen.BunkerGen.DEEP | CityGen.UNDER | CityGen.NATURE)) != 0) return false; // ni fósiles ni mazmorras donde se ha excavado o construido
            if ((skip & com.fallencities.gen.BunkerGen.DEEP) != 0 && (s == GenerationStep.Decoration.LOCAL_MODIFICATIONS || s == GenerationStep.Decoration.SURFACE_STRUCTURES)) return false; // ni geodas ni pozos en un refugio o una mina
            if ((skip & CityGen.UNDER) != 0 && s == GenerationStep.Decoration.LOCAL_MODIFICATIONS) return false; // las geodas cortarían el metro
            if ((skip & CityGen.UNDER) != 0 && (s == GenerationStep.Decoration.UNDERGROUND_ORES || s == GenerationStep.Decoration.UNDERGROUND_DECORATION)) return false; // ni menas ni estalactitas en el metro
            if ((skip & CityGen.NATURE) != 0 && (s == GenerationStep.Decoration.VEGETAL_DECORATION || s == GenerationStep.Decoration.SURFACE_STRUCTURES || s == GenerationStep.Decoration.LOCAL_MODIFICATIONS)) return false;
        }
        return op.call(f, l, g, r, p);
    }

    @org.spongepowered.asm.mixin.Unique
    private static boolean fallencities$peels(PlacedFeature f) {
        var t = f.feature().value().feature();
        if (t == net.minecraft.world.level.levelgen.feature.Feature.VEGETATION_PATCH || t == net.minecraft.world.level.levelgen.feature.Feature.SIMPLE_BLOCK) return true;
        var id = net.minecraft.core.registries.BuiltInRegistries.FEATURE.getKey(t);
        return id != null && id.getNamespace().equals("reterraforged") && id.getPath().equals("erode");
    }

    /** La ciudad es solo ciudad: sin aldeas ni otras estructuras dentro ni pegadas. */
    @Inject(method = "tryGenerateStructure", at = @At("HEAD"), cancellable = true)
    private void fallencities$reserve(StructureSet.StructureSelectionEntry e, StructureManager sm, RegistryAccess ra, RandomState rs, StructureTemplateManager tm, long seed, ChunkAccess chunk, ChunkPos pos, SectionPos sp, CallbackInfoReturnable<Boolean> cir) {
        WorldPlan p = WorldPlan.of((ChunkGenerator) (Object) this);
        if (p == null) return;
        String id = e.structure().unwrapKey().map(k -> k.location().toString()).orElse("");
        // las minas de Minecraft las sustituyen las gigantes del mod (plan/Mineshafts); apagadas estas, vuelven
        if (com.fallencities.Struct.MINESHAFT.on() && (id.equals("minecraft:mineshaft") || id.equals("minecraft:mineshaft_mesa"))) { cir.setReturnValue(false); return; }
        if (!p.reserved(pos.x, pos.z)) return;
        // en una mina, en un pozo sin fondo o en una grieta, ni siquiera las permitidas: el hueco llega casi al fondo del mundo y las dejaría colgando
        if ((!FCConfig.STRUCTURES.get().contains(id) || p.quarries.keepsOut((pos.x << 4) + 8, (pos.z << 4) + 8) || p.landmarks.pit((pos.x << 4) + 8, (pos.z << 4) + 8) || com.fallencities.plan.Rift.keepsOut(p, (pos.x << 4) + 8, (pos.z << 4) + 8))) cir.setReturnValue(false);
    }

    /** Y las que empiezan fuera pero no caben: se mira la caja de cada pieza, no solo el centro. */
    @WrapOperation(method = "tryGenerateStructure", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/structure/Structure;generate(Lnet/minecraft/core/RegistryAccess;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/world/level/biome/BiomeSource;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplateManager;JLnet/minecraft/world/level/ChunkPos;ILnet/minecraft/world/level/LevelHeightAccessor;Ljava/util/function/Predicate;)Lnet/minecraft/world/level/levelgen/structure/StructureStart;"))
    private StructureStart fallencities$fits(Structure t, RegistryAccess ra, ChunkGenerator g, BiomeSource bs, RandomState rs, StructureTemplateManager tm, long seed, ChunkPos pos, int refs, LevelHeightAccessor h, Predicate<Holder<Biome>> ok, Operation<StructureStart> op, @Local(argsOnly = true) StructureSet.StructureSelectionEntry e) {
        StructureStart s = op.call(t, ra, g, bs, rs, tm, seed, pos, refs, h, ok);
        if (!s.isValid()) return s;
        WorldPlan p = WorldPlan.of(g);
        String id = p == null ? "" : e.structure().unwrapKey().map(k -> k.location().toString()).orElse("");
        return p == null || id.startsWith("fallencities:") || FCConfig.STRUCTURES.get().contains(id) || !Outsiders.hits(p, s) ? s : StructureStart.INVALID_START;
    }
}
