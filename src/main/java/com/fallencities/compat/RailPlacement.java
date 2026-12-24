package com.fallencities.compat;

import com.fallencities.plan.Terminal;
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
 * Dice dónde están las estaciones de tren, las ciudades, las minas y las demás estructuras grandes a los mods que preguntan por estructuras. No sortea nada: contesta
 * con el plano. Deriva de RandomSpreadStructurePlacement porque es la única clase que esos mods miran.
 */
public final class RailPlacement extends RandomSpreadStructurePlacement {
    /** Chunks entre candidatos: una parada por casilla grande; una caja de 128 bloques por casilla de ciudad, de mina o de otro recinto. */
    private static final int STATION = 40, CITY = 8;

    /** «salt» se escribe siempre y no se lee: hay programas que lo buscan en toda colocación de este tipo, como la vista previa de mc-server-tool. */
    public static final MapCodec<RailPlacement> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(Codec.BOOL.fieldOf("city").forGetter(p -> p.city), Codec.BOOL.optionalFieldOf("pit", false).forGetter(p -> p.pit),
            Codec.INT.optionalFieldOf("salt").forGetter(p -> Optional.of(p.salt()))).apply(i, (city, pit, salt) -> new RailPlacement(city, pit)));

    /** Qué anuncia: ciudades, minas y otros recintos o, si ninguna, estaciones. */
    private final boolean city, pit;

    private RailPlacement(boolean city, boolean pit) { super(city || pit ? CITY : STATION, 0, RandomSpreadType.LINEAR, city ? 7101 : pit ? 7103 : 7102); this.city = city; this.pit = pit; }

    @Override public ChunkPos getPotentialStructureChunk(long seed, int x, int z) {
        int n = spacing(), i = Math.floorDiv(x, n), j = Math.floorDiv(z, n);
        ChunkPos mid = new ChunkPos(i * n + n / 2, j * n + n / 2);
        if (city || pit) return mid;
        WorldPlan p = WorldPlan.current();
        ChunkPos m = p == null ? null : mark(p, i, j);
        return m == null ? mid : m;
    }

    @Override protected boolean isPlacementChunk(ChunkGeneratorStructureState s, int x, int z) {
        int n = spacing(), i = Math.floorDiv(x, n), j = Math.floorDiv(z, n);
        if ((city || pit) && (x != i * n + n / 2 || z != j * n + n / 2)) return false;
        WorldPlan p = WorldPlan.of(s);
        if (p == null) return false;
        if (city) return p.inCityKnown((x << 4) + 8, (z << 4) + 8, 40);
        if (pit) return p.pitKnown((x << 4) + 8, (z << 4) + 8, CITY * 8) || p.bigKnown((x << 4) + 8, (z << 4) + 8, CITY * 8);
        ChunkPos m = mark(p, i, j);
        return m != null && m.x == x && m.z == z;
    }

    /** Chunk donde se anuncia la parada que cae en la casilla (i, j), si hay alguna. */
    private static ChunkPos mark(WorldPlan p, int i, int j) {
        int x = (i * STATION + STATION / 2) << 4, z = (j * STATION + STATION / 2) << 4;
        for (Terminal h : p.terminalsNear(x, z, STATION * 8)) {
            int a = h.markX() >> 4, b = h.markZ() >> 4;
            if (Math.floorDiv(a, STATION) == i && Math.floorDiv(b, STATION) == j) return new ChunkPos(a, b);
        }
        return null;
    }

    @Override public StructurePlacementType<?> type() { return RailStructures.PLACEMENT.get(); }
}
