package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.Pen;
import com.fallencities.plan.Convoy;
import com.fallencities.plan.Mast;
import com.fallencities.plan.Rail;
import com.fallencities.plan.Road;
import com.fallencities.plan.WorldPlan;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Lo que hay fuera de las ciudades: tendidos eléctricos, torres de comunicación, casas de campo y trenes perdidos. */
final class Outskirts {
    static void run(W w, WorldPlan p) {
        int x = w.x0 + 8, z = w.z0 + 8;
        w.struct = com.fallencities.Struct.PIPELINE;
        PipeGen.run(w, p); // la primera: lo que tiene más prioridad la tapa
        w.struct = null;
        for (Road r : p.roadsNear(x, z, 48)) if (r.power != null) PowerGen.run(w, r.power);
        for (Rail r : p.railsNear(x, z, 48)) if (r.power != null) PowerGen.run(w, r.power);
        com.fallencities.plan.Plants.Plant n = p.plants.touching(w.x0 >> 4, w.z0 >> 4);
        w.struct = n != null && n.giant ? com.fallencities.Struct.PRIPYAT : com.fallencities.Struct.NUCLEAR;
        if (n != null) PlantGen.run(w, n, p.access.road(n), p.t.sea);
        Mast m = p.mastNear(x, z);
        w.struct = com.fallencities.Struct.TOWER;
        if (m != null) MastGen.run(w, m, p.t);
        Convoy c = p.convoyNear(x, z);
        w.struct = com.fallencities.Struct.LOST_TRAIN;
        if (c != null) ConvoyGen.run(w, c, p.t.sea);
        w.struct = com.fallencities.Struct.MINE;
        for (com.fallencities.plan.Quarry q : p.quarries.near(x, z, 0)) QuarryGen.run(w, q, p.t.sea);
        com.fallencities.plan.Bunkers.Bunker b = p.bunkers.near(x, z);
        w.struct = com.fallencities.Struct.BUNKER;
        if (b != null) BunkerGen.run(w, b);
        w.struct = null;
        GridGen.run(w, p);
        LandmarkGen.run(w, p);
        w.struct = null;
        GridGen.portals(w, p);
        w.struct = com.fallencities.Struct.PIPELINE;
        PipeGen.again(w, p); // los taludes de las estructuras no cortan la tubería
        w.struct = com.fallencities.Struct.MINESHAFT;
        MineshaftGen.run(w, p);
        var f = p.farms.near(x, z, com.fallencities.plan.Farms.REACH);
        w.struct = com.fallencities.Struct.FARM;
        if (f != null) FarmGen.run(w, f, p.t.sea);
        w.struct = null;
    }

    /** Lienzo sobre el terreno de este chunk. Mide el suelo al crearse: hay que hacerlo antes de dibujar nada encima. */
    static class Land implements Pen {
        final W w;
        final int[] top = new int[256];

        Land(W w) {
            this.w = w;
            for (int k = 0; k < 256; k++) {
                int x = w.x0 + (k & 15), z = w.z0 + (k >> 4), y = Math.min(w.max - 1, w.chunk.getHeight(w.chunk instanceof net.minecraft.world.level.chunk.LevelChunk ? Heightmap.Types.OCEAN_FLOOR : Heightmap.Types.OCEAN_FLOOR_WG, x, z));
                while (y > w.min + 1 && !W.ground(w.get(x, y, z))) y--;
                top[k] = y;
            }
        }

        @Override public void set(int x, int y, int z, BlockState s) { w.set(x, y, z, s); }

        @Override public void set(int x, int y, int z, BlockState s, net.minecraft.nbt.CompoundTag t) { w.set(x, y, z, s, t); }

        @Override public void soft(int x, int y, int z, BlockState s) {
            if (!w.in(x, z)) return;
            BlockState b = w.get(x, y, z);
            if (b.isAir() || b.is(BlockTags.LEAVES) || b.canBeReplaced() && b.getFluidState().isEmpty()) w.set(x, y, z, s);
        }

        @Override public boolean in(int x, int z) { return w.in(x, z); }

        @Override public int top(int x, int z) { return w.in(x, z) ? top[(z & 15) << 4 | x & 15] : w.min; }

        /** Quita terreno, árboles y plantas desde a hacia arriba. */
        void clear(int x, int z, int a) {
            int t = Math.max(top(x, z), w.chunk.getHeight(w.chunk instanceof net.minecraft.world.level.chunk.LevelChunk ? Heightmap.Types.WORLD_SURFACE : Heightmap.Types.WORLD_SURFACE_WG, x, z)) + 24;
            for (int y = a; y <= t && y < w.max; y++) if (!w.get(x, y, z).isAir()) w.set(x, y, z, B.AIR);
        }
    }
}
