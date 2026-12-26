package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.plan.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;

/** Genera los chunks de una estructura de Landmarks sobre un terreno liso imitado (piedra, hierba y agua), sin servidor. */
public final class SpotProbe {
    public final int x0, z0, sx, sz, lo, sy;
    public final BlockState[] at;
    private final int[] land;
    public double ms, worst;
    public int chunks;

    /** Chunk que escribe en la rejilla común. */
    private static final class Fake extends ProtoChunk {
        SpotProbe g; ChunkPos c;
        private Fake() { super(null, UpgradeData.EMPTY, null, null, null); }
        @Override public ChunkPos getPos() { return c; }
        @Override public int getMinBuildHeight() { return -64; }
        @Override public int getMaxBuildHeight() { return 320; }
        @Override public int getHeight() { return 384; }
        @Override public BlockState getBlockState(BlockPos p) { BlockState s = g.get(p.getX(), p.getY(), p.getZ()); return s == null ? p.getY() < g.lo ? B.s("stone") : B.AIR : s; }
        @Override public BlockState setBlockState(BlockPos p, BlockState s, boolean m) { BlockState o = getBlockState(p); int i = g.i(p.getX(), p.getY(), p.getZ()); if (i >= 0) g.at[i] = s; return o; }
        @Override public int getHeight(Heightmap.Types t, int x, int z) { int h = g.lo + g.sy - 1; while (h > g.lo && getBlockState(new BlockPos(x, h, z)).isAir()) h--; return h; }
        @Override public void removeBlockEntity(BlockPos p) {}
        @Override public void setBlockEntityNbt(CompoundTag t) {}
        @Override public void addEntity(CompoundTag t) {}
        @Override public void markPosForPostprocessing(BlockPos p) {}
    }

    public int i(int x, int y, int z) { return x < x0 || z < z0 || y < lo || x >= x0 + sx || z >= z0 + sz || y >= lo + sy ? -1 : ((y - lo) * sz + z - z0) * sx + x - x0; }

    public BlockState get(int x, int y, int z) { int i = i(x, y, z); return i < 0 ? null : at[i]; }

    public int land(int x, int z) { return land[(z - z0) * sx + x - x0]; }

    public SpotProbe(Landmarks.Spot s, WorldPlan p, WorldGenLevel l, int margin) throws Exception {
        x0 = s.x0 - margin >> 4 << 4; z0 = s.z0 - margin >> 4 << 4;
        sx = (s.x0 + s.sizeX() + margin >> 4) + 1 - (x0 >> 4) << 4; sz = (s.z0 + s.sizeZ() + margin >> 4) + 1 - (z0 >> 4) << 4;
        lo = p.t.sea - 24; sy = 120;
        at = new BlockState[sx * sz * sy]; land = new int[sx * sz];
        BlockState stone = B.s("stone"), dirt = B.s("dirt"), grass = B.s("grass_block"), sand = B.s("sand"), water = B.s("water");
        for (int x = x0; x < x0 + sx; x++) for (int z = z0; z < z0 + sz; z++) {
            int h = (int) Math.round(p.t.at(x, z)); land[(z - z0) * sx + x - x0] = h;
            for (int y = lo; y < lo + sy; y++) at[i(x, y, z)] = y < h - 3 ? stone : y < h ? h <= p.t.sea ? sand : dirt : y == h ? h <= p.t.sea ? sand : grass : y < p.t.sea ? water : B.AIR;
        }
        var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); f.setAccessible(true);
        var un = (sun.misc.Unsafe) f.get(null);
        for (int cx = x0 >> 4; cx < x0 + sx >> 4; cx++) for (int cz = z0 >> 4; cz < z0 + sz >> 4; cz++) {
            Fake c = (Fake) un.allocateInstance(Fake.class); c.g = this; c.c = new ChunkPos(cx, cz);
            long t = System.nanoTime();
            LandmarkGen.run(new W(l, c), p);
            double q = (System.nanoTime() - t) / 1e6; ms += q; worst = Math.max(worst, q); chunks++;
        }
    }
}
