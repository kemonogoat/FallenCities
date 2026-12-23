package com.fallencities.cable;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.ItemAbilities;

/** Aislador al que se enganchan los cables. FACING = hacia dónde sobresale; el cable sale del centro del bloque. */
public class ConnectorBlock extends DirectionalBlock implements EntityBlock {
    private static final MapCodec<ConnectorBlock> CODEC = simpleCodec(ConnectorBlock::new);
    private static final VoxelShape[] SHAPE = {box(5, 7, 5, 11, 16, 11), box(5, 0, 5, 11, 9, 11), box(5, 5, 7, 11, 11, 16), box(5, 5, 0, 11, 11, 9), box(7, 5, 5, 16, 11, 11), box(0, 5, 5, 9, 11, 11)};

    public ConnectorBlock(Properties p) { super(p); registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP)); }

    @Override protected MapCodec<? extends DirectionalBlock> codec() { return CODEC; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }

    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getClickedFace()); }

    @Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }

    @Override protected BlockState mirror(BlockState s, Mirror m) { return s.setValue(FACING, m.mirror(s.getValue(FACING))); }

    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE[s.getValue(FACING).get3DDataValue()]; }

    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new ConnectorEntity(p, s); }

    /** Sin nada detrás se suelta. */
    @Override protected BlockState updateShape(BlockState s, Direction d, BlockState o, LevelAccessor l, BlockPos p, BlockPos q) {
        return d == s.getValue(FACING).getOpposite() && o.isAir() ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : s;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack i, BlockState s, Level l, BlockPos p, Player who, InteractionHand h, BlockHitResult r) {
        if (!i.canPerformAction(ItemAbilities.SHEARS_CARVE) || !(l.getBlockEntity(p) instanceof ConnectorEntity c) || c.links.isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (l instanceof ServerLevel sl) {
            for (Link k : java.util.List.copyOf(c.links)) Cables.cut(sl, c, k, 0, true);
            i.hurtAndBreak(1, who, LivingEntity.getSlotForHand(h));
        }
        return ItemInteractionResult.sidedSuccess(l.isClientSide);
    }

    @Override protected void onRemove(BlockState s, Level l, BlockPos p, BlockState n, boolean moved) {
        if (!s.is(n.getBlock()) && l instanceof ServerLevel sl && l.getBlockEntity(p) instanceof ConnectorEntity c) for (Link k : java.util.List.copyOf(c.links)) Cables.cut(sl, c, k, 0, true);
        super.onRemove(s, l, p, n, moved);
    }
}
