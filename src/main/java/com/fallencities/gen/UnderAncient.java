package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.plan.Undercity;
import com.fallencities.util.Rand;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SculkShriekerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pools.DimensionPadding;
import net.minecraft.world.level.levelgen.structure.pools.FeaturePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;

/** La ancient city del juego en el centro de una {@link Undercity}, montada con sus propias plantillas y recortada a cada chunk. */
final class UnderAncient {
    private UnderAncient() {}

    /** Medio lado de la zona, alrededor del portal, donde los chilladores aún llaman al Warden. */
    private static final int HEART = 30;

    /** Falso si no hay servidor o las plantillas no están: entonces se dibuja la nuestra. */
    static boolean draw(W w, Undercity u) {
        if (w.level == null) return false;
        ServerLevel l = w.level.getLevel();
        List<?> all;
        synchronized (u) {
            if (u.ancientPieces == null) {
                try { u.ancientPieces = plan(l, u); }
                catch (RuntimeException e) { com.mojang.logging.LogUtils.getLogger().warn("Fallen Cities: sin plantillas de ancient city, se usa la propia", e); u.ancientPieces = List.of(); }
            }
            all = u.ancientPieces;
        }
        if (all.isEmpty()) return false;
        int r = u.core;
        BoundingBox box = new BoundingBox(Math.max(w.x0, u.cx - r), w.min + 1, Math.max(w.z0, u.cz - r), Math.min(w.x0 + 15, u.cx + r), w.max - 1, Math.min(w.z0 + 15, u.cz + r));
        if (box.minX() > box.maxX() || box.minZ() > box.maxZ()) return true;
        int lo = 9999, hi = -9999;
        for (Object o : all) {
            PoolElementStructurePiece p = (PoolElementStructurePiece) o;
            if (!p.getBoundingBox().intersects(box)) continue;
            lo = Math.min(lo, p.getBoundingBox().minY()); hi = Math.max(hi, p.getBoundingBox().maxY());
            BlockPos at = p.getPosition();
            p.place(w.level, l.structureManager(), l.getChunkSource().getGenerator(), RandomSource.create(Rand.hash(u.seed, at.getX(), at.getZ(), at.getY())), box, new BlockPos(u.cx, u.plaza, u.cz), false);
        }
        // sus cofres, en barriles; y solo los chilladores del corazón llaman al Warden
        for (int y = Math.max(w.min + 1, lo); y <= hi; y++) for (int z = box.minZ(); z <= box.maxZ(); z++) for (int x = box.minX(); x <= box.maxX(); x++) {
            BlockState b = w.get(x, y, z);
            if (b.is(Blocks.SCULK_SHRIEKER) && b.getValue(SculkShriekerBlock.CAN_SUMMON) && Math.max(Math.abs(x - u.cx), Math.abs(z - u.cz)) > HEART) w.set(x, y, z, b.setValue(SculkShriekerBlock.CAN_SUMMON, false));
            if (!b.is(Blocks.CHEST) && !b.is(Blocks.TRAPPED_CHEST)) continue;
            CompoundTag t = new CompoundTag();
            t.putString("id", "minecraft:barrel"); t.putString("LootTable", "minecraft:chests/ancient_city"); t.putLong("LootTableSeed", Rand.hash(u.seed, x, z, y));
            w.set(x, y, z, B.s("barrel[facing=up]"), t);
        }
        return true;
    }

    private static List<PoolElementStructurePiece> plan(ServerLevel l, Undercity u) {
        var ra = l.registryAccess();
        var pool = ra.registryOrThrow(Registries.TEMPLATE_POOL).getHolderOrThrow(ResourceKey.create(Registries.TEMPLATE_POOL, ResourceLocation.withDefaultNamespace("ancient_city/city_center")));
        var src = l.getChunkSource();
        var gen = src.getGenerator();
        var c = new Structure.GenerationContext(ra, gen, gen.getBiomeSource(), src.randomState(), l.getServer().getStructureManager(), u.seed, new ChunkPos(new BlockPos(u.cx, 0, u.cz)), l, b -> true);
        // se monta a media altura para que sus cuentas no choquen con el fondo del mundo, y luego se baja
        var stub = JigsawPlacement.addPieces(c, pool, Optional.of(ResourceLocation.withDefaultNamespace("city_anchor")), 7, new BlockPos(u.cx, 60, u.cz), false, Optional.empty(), u.core - 1, PoolAliasLookup.EMPTY, DimensionPadding.ZERO, LiquidSettings.IGNORE_WATERLOGGING);
        if (stub.isEmpty()) return List.of();
        List<PoolElementStructurePiece> out = new java.util.ArrayList<>();
        for (var p : stub.get().getPiecesBuilder().build().pieces()) if (p instanceof PoolElementStructurePiece q && !(q.getElement() instanceof FeaturePoolElement)) out.add(q);
        if (out.isEmpty()) return out;
        int floor = out.get(0).getBoundingBox().minY(); // la primera es el centro; su base queda a ras de la plaza
        StringBuilder s = new StringBuilder();
        for (var p : out) p.move(0, u.plaza - floor, 0);
        if (Boolean.getBoolean("fc.dev")) for (var p : out) s.append("\n  ").append(p.getElement()).append(' ').append(p.getBoundingBox());
        com.mojang.logging.LogUtils.getLogger().debug("Fallen Cities: ancient city de {} piezas en {} {} {}{}", out.size(), u.cx, u.plaza, u.cz, s);
        return out;
    }
}
