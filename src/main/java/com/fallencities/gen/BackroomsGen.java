package com.fallencities.gen;

import com.fallencities.BackroomsBlocks;
import com.fallencities.FallenCities;
import com.fallencities.Struct;
import com.fallencities.plan.Backrooms;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;

/**
 * {@link Struct#BACKROOMS}: una caja cerrada en la roca. Se dibuja cuando la naturaleza ya ha terminado: así ni vetas,
 * geodas, lagos ni mazmorras se quedan dentro, y la superficie queda igual que sin ella.
 */
public final class BackroomsGen {
    /** Roca maciza que la envuelve, para que ninguna cueva ni bolsa de agua la abra. */
    private static final int SHELL = 2;

    public static void after(WorldGenLevel level, ChunkAccess chunk, ChunkGenerator g) {
        try {
            WorldPlan p = WorldPlan.of(g);
            if (p == null) return;
            Landmarks.Spot s = p.landmarks.touching(Struct.BACKROOMS, chunk.getPos().getMiddleBlockX(), chunk.getPos().getMiddleBlockZ(), 12);
            if (s == null) return;
            long t = System.nanoTime();
            draw(new W(level, chunk), Backrooms.of(s));
            LandmarkGen.NANOS.addAndGet(Struct.BACKROOMS.ordinal(), System.nanoTime() - t);
            LandmarkGen.CHUNKS.incrementAndGet(Struct.BACKROOMS.ordinal());
        } catch (Throwable t) {
            FallenCities.LOG.error("[FallenCities] fallo al construir las backrooms del chunk {}", chunk.getPos(), t);
        }
    }

    private static void draw(W w, Backrooms b) {
        int top = b.y + Backrooms.HEIGHT + 1;
        BlockState rock = Blocks.DEEPSLATE.defaultBlockState(), high = Blocks.STONE.defaultBlockState();
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int u = x - b.x0, v = z - b.z0;
            if (u < -SHELL || v < -SHELL || u >= Backrooms.SIZE + SHELL || v >= Backrooms.SIZE + SHELL) continue;
            boolean in = u >= 0 && v >= 0 && u < Backrooms.SIZE && v < Backrooms.SIZE;
            for (int y = b.y - SHELL; y <= top + SHELL; y++) {
                if (in && y >= b.y && y <= top) continue;
                BlockState q = w.get(x, y, z);
                if (q.isAir() || !q.getFluidState().isEmpty() || !q.blocksMotion() || q.getBlock() instanceof FallingBlock || q.is(Blocks.SPAWNER) || q.is(Blocks.TRIAL_SPAWNER))
                    w.set(x, y, z, y < 0 ? rock : high);
            }
            if (!in) continue;
            byte k = b.at(u, v);
            boolean wet = Noise.fbm(b.seed + 2, x * .09, z * .09) > .66;
            w.set(x, b.y, z, (wet ? BackroomsBlocks.CARPET_WET : BackroomsBlocks.CARPET).get().defaultBlockState());
            for (int y = b.y + 1; y < top; y++) {
                if (k == Backrooms.WALL) w.set(x, y, z, (y == b.y + 1 ? BackroomsBlocks.WALL_BASE : BackroomsBlocks.WALL).get().defaultBlockState());
                else w.set(x, y, z, k == Backrooms.LINTEL && y == top - 1 ? BackroomsBlocks.WALL.get().defaultBlockState() : Blocks.AIR.defaultBlockState());
            }
            w.set(x, top, z, ceiling(b, u, v, k));
        }
    }

    /** Placas, y cada pocos pasos un fluorescente de dos; algunos fundidos, y rincones donde casi todos lo están. */
    private static BlockState ceiling(Backrooms b, int u, int v, byte k) {
        int i = Math.floorMod(u - 2, 5), j = Math.floorMod(v - 2, 4);
        if (i > 1 || j != 0 || k == Backrooms.WALL) return BackroomsBlocks.CEILING.get().defaultBlockState();
        int pu = u - i;
        boolean dark = Noise.n2(b.seed + 3, pu * .045, v * .045) > .72;
        return (Rand.at(b.seed + 4, pu, v) < (dark ? .8 : .07) ? BackroomsBlocks.LIGHT_OFF : BackroomsBlocks.LIGHT).get().defaultBlockState();
    }

    private BackroomsGen() {}
}
