package com.fallencities.compat;

import com.fallencities.FallenCities;
import com.fallencities.plan.WorldPlan;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Estructuras vacías que solo marcan un sitio. No ponen ni quitan bloques. */
public final class RailStructures {
    private static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, FallenCities.ID);
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, FallenCities.ID);
    private static final DeferredRegister<StructurePlacementType<?>> PLACEMENTS = DeferredRegister.create(Registries.STRUCTURE_PLACEMENT, FallenCities.ID);

    static final DeferredHolder<StructureType<?>, StructureType<Marker>> TYPE = TYPES.register("marker", () -> () -> Marker.CODEC);
    static final DeferredHolder<StructurePieceType, StructurePieceType> PIECE = PIECES.register("marker", () -> Box::new);
    static final DeferredHolder<StructurePlacementType<?>, StructurePlacementType<RailPlacement>> PLACEMENT = PLACEMENTS.register("plan", () -> () -> RailPlacement.CODEC);

    public static void register(IEventBus bus) { TYPES.register(bus); PIECES.register(bus); PLACEMENTS.register(bus); }

    static final class Marker extends Structure {
        static final MapCodec<Marker> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(settingsCodec(i), Codec.INT.fieldOf("width").forGetter(m -> m.width), Codec.INT.fieldOf("height").forGetter(m -> m.height)).apply(i, Marker::new));
        private final int width, height;

        Marker(StructureSettings s, int width, int height) { super(s); this.width = width; this.height = height; }

        @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
            WorldPlan p = WorldPlan.current();
            if (p == null) return Optional.empty();
            ChunkPos k = c.chunkPos();
            int x = k.getMinBlockX() + 8, z = k.getMinBlockZ() + 8, y = Math.max(p.t.near(x, z), p.t.sea) + 1, h = width / 2;
            return Optional.of(new GenerationStub(new BlockPos(x, y, z), b -> b.addPiece(new Box(new BoundingBox(x - h, y - 1, z - h, x - h + width - 1, y + height, z - h + width - 1)))));
        }

        @Override public StructureType<?> type() { return TYPE.get(); }
    }

    static final class Box extends StructurePiece {
        Box(BoundingBox b) { super(PIECE.get(), 0, b); }

        Box(StructurePieceSerializationContext c, CompoundTag t) { super(PIECE.get(), t); }

        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext c, CompoundTag t) {}

        @Override public void postProcess(WorldGenLevel l, StructureManager m, ChunkGenerator g, RandomSource r, BoundingBox b, ChunkPos c, BlockPos p) {}
    }

    private RailStructures() {}
}
