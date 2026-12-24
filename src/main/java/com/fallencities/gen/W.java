package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.Vox;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;

/** Escribe solo dentro de su chunk: así ningún chunk depende del orden en que se generan los demás. */
final class W {
    final WorldGenLevel level;
    final ChunkAccess chunk;
    final int x0, z0, min, max;
    /** Estructura que se está dibujando: si tiene mobs propios en la configuración, son los que salen de sus spawners. */
    com.fallencities.Struct struct;
    private final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();

    W(WorldGenLevel l, ChunkAccess c) { level = l; chunk = c; x0 = c.getPos().getMinBlockX(); z0 = c.getPos().getMinBlockZ(); min = c.getMinBuildHeight(); max = c.getMaxBuildHeight(); }

    boolean in(int x, int z) { return x >= x0 && x < x0 + 16 && z >= z0 && z < z0 + 16; }

    BlockState get(int x, int y, int z) { return y < min || y >= max || !in(x, z) ? B.AIR : chunk.getBlockState(p.set(x, y, z)); }

    void set(int x, int y, int z, BlockState s) {
        set(x, y, z, s, null);
        if (joins(s) && y > min && y < max && in(x, z) && !(chunk instanceof net.minecraft.world.level.chunk.LevelChunk)) chunk.markPosForPostprocessing(new BlockPos(x, y, z)); // se une a sus vecinos al activarse el chunk
    }

    /** Quita el lecho del mundo en esa columna, que {@link #set} nunca toca. */
    void pierce(int x, int z) {
        if (!in(x, z)) return;
        p.set(x, min, z);
        if (chunk instanceof net.minecraft.world.level.chunk.LevelChunk) live(p, B.AIR, null); else chunk.setBlockState(p, B.AIR, false);
    }

    void set(int x, int y, int z, String s) { set(x, y, z, B.s(s)); }

    private static boolean joins(BlockState s) { var b = s.getBlock(); return b instanceof net.minecraft.world.level.block.WallBlock || b instanceof net.minecraft.world.level.block.CrossCollisionBlock; }

    void set(int x, int y, int z, BlockState s, CompoundTag t) {
        if (y <= min || y >= max || !in(x, z)) return;
        if (struct != null && s.is(net.minecraft.world.level.block.Blocks.SPAWNER) && com.fallencities.build.Mobs.custom(struct))
            t = com.fallencities.build.Mobs.spawner(struct, com.fallencities.build.Mobs.Kind.WALKERS, new com.fallencities.util.Rand(com.fallencities.util.Rand.hash(0x5BA3, x, z, y)));
        p.set(x, y, z);
        if (chunk instanceof net.minecraft.world.level.chunk.LevelChunk) { live(p, s, t); return; }
        BlockState old = chunk.setBlockState(p, s, false);
        if (old != null && old.hasBlockEntity()) chunk.removeBlockEntity(p);
        if (!s.hasBlockEntity() || t == null && !needs(s, p)) return;
        CompoundTag n = t == null ? new CompoundTag() : t.copy();
        if (t == null || !n.contains("id")) n.putString("id", "DUMMY");
        n.putInt("x", x); n.putInt("y", y); n.putInt("z", z);
        chunk.setBlockEntityNbt(n);
    }

    /** En un chunk ya activo hay que avisar a la luz y a los jugadores, sin mover a los vecinos. */
    private void live(BlockPos p, BlockState s, CompoundTag t) {
        if (joins(s)) { level.setBlock(p, net.minecraft.world.level.block.Block.updateFromNeighbourShapes(s, level, p), net.minecraft.world.level.block.Block.UPDATE_CLIENTS); return; }
        level.setBlock(p, s, net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
        var be = t == null ? null : level.getBlockEntity(p);
        if (be != null) be.loadWithComponents(t, level.registryAccess());
    }

    /** Algunos bloques (vías rectas) solo llevan datos en ciertos estados. */
    private static final java.util.concurrent.ConcurrentHashMap<BlockState, Boolean> NEEDS = new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean needs(BlockState s, BlockPos p) {
        return NEEDS.computeIfAbsent(s, k -> k.getBlock() instanceof net.minecraft.world.level.block.EntityBlock e && e.newBlockEntity(p.immutable(), k) != null);
    }

    void fill(int x, int y0, int y1, int z, BlockState s) { for (int y = y0; y <= y1; y++) set(x, y, z, s); }

    void entity(double x, double y, double z, CompoundTag t) {
        if (!in((int) Math.floor(x), (int) Math.floor(z)) || !(chunk instanceof ProtoChunk pc)) return;
        CompoundTag n = t.copy();
        ListTag l = new ListTag();
        l.add(DoubleTag.valueOf(x)); l.add(DoubleTag.valueOf(y)); l.add(DoubleTag.valueOf(z));
        n.put("Pos", l);
        pc.addEntity(n);
    }

    /** Copia la parte del volumen que cae en este chunk. (ox,oz) = esquina; oy = altura de su capa 0. */
    void blit(Vox v, int ox, int oy, int oz, boolean flow) {
        for (int x = Math.max(x0, ox); x < Math.min(x0 + 16, ox + v.sx); x++) for (int z = Math.max(z0, oz); z < Math.min(z0 + 16, oz + v.sz); z++) for (int y = 0; y < v.sy; y++) {
            BlockState s = v.get(x - ox, y, z - oz);
            if (s == null) continue;
            set(x, oy + y, z, s, v.tagAt(x - ox, y, z - oz));
            if (flow && s.getBlock() instanceof LiquidBlock) level.scheduleTick(new BlockPos(x, oy + y, z), s.getFluidState().getType(), 5);
        }
        for (Vox.Ent e : v.ents) entity(ox + e.x(), oy + e.y(), oz + e.z(), e.tag());
    }

    /** Terreno de verdad (ni árboles, ni plantas, ni agua). */
    static boolean ground(BlockState s) {
        return !s.isAir() && s.getFluidState().isEmpty() && s.blocksMotion() && !s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES) && !s.is(BlockTags.SNOW) || s.is(net.minecraft.world.level.block.Blocks.SNOW_BLOCK);
    }
}
