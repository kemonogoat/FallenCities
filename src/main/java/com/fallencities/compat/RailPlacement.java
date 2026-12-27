package com.fallencities.compat;

import com.fallencities.plan.WorldPlan;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import java.util.Optional;

/**
 * Dice dónde están las ciudades, las minas y las demás estructuras grandes a los mods que preguntan por estructuras. No sortea nada: contesta
 * con el plano. Deriva de RandomSpreadStructurePlacement porque es la única clase que esos mods miran.
 */
public final class RailPlacement extends RandomSpreadStructurePlacement {
    /** Chunks entre candidatos: una caja de 128 bloques por casilla de ciudad, de mina o de otro recinto. */
    private static final int CITY = 8;

    /** «salt» se escribe siempre y no se lee: hay programas que lo buscan en toda colocación de este tipo, como la vista previa de mc-server-tool. */
    public static final MapCodec<RailPlacement> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(Codec.BOOL.fieldOf("city").forGetter(p -> p.city), Codec.BOOL.optionalFieldOf("pit", false).forGetter(p -> p.pit),
            Codec.INT.optionalFieldOf("salt").forGetter(p -> Optional.of(p.salt()))).apply(i, (city, pit, salt) -> new RailPlacement(city, pit)));

    /** Qué anuncia: ciudades o, con pit, minas y otros recintos. */
    private final boolean city, pit;

    private RailPlacement(boolean city, boolean pit) { super(CITY, 0, RandomSpreadType.LINEAR, city ? 7101 : 7103); this.city = city; this.pit = pit; }

    @Override public ChunkPos getPotentialStructureChunk(long seed, int x, int z) {
        int n = spacing(), i = Math.floorDiv(x, n), j = Math.floorDiv(z, n);
        return new ChunkPos(i * n + n / 2, j * n + n / 2);
    }

    @Override protected boolean isPlacementChunk(ChunkGeneratorStructureState s, int x, int z) {
        int n = spacing(), i = Math.floorDiv(x, n), j = Math.floorDiv(z, n);
        if (x != i * n + n / 2 || z != j * n + n / 2) return false;
        WorldPlan p = WorldPlan.of(s);
        if (p == null) return false;
        if (city) return p.inCityKnown((x << 4) + 8, (z << 4) + 8, 40);
        return pit && (p.pitKnown((x << 4) + 8, (z << 4) + 8, CITY * 8) || p.bigKnown((x << 4) + 8, (z << 4) + 8, CITY * 8));
    }

    @Override public StructurePlacementType<?> type() { return RailStructures.PLACEMENT.get(); }
}
