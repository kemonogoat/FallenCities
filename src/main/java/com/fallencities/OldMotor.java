package com.fallencities;

import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Motor viejo que aún gira: mueve el teleférico y algún taller. Al romperlo solo deja chatarra. */
public class OldMotor extends RotatedPillarKineticBlock implements IBE<OldMotor.Entity> {
    public OldMotor(Properties p) { super(p); }

    @Override public Direction.Axis getRotationAxis(BlockState s) { return s.getValue(AXIS); }

    @Override public boolean hasShaftTowards(LevelReader w, BlockPos p, BlockState s, Direction f) { return f.getAxis() == s.getValue(AXIS); }

    @Override public Class<Entity> getBlockEntityClass() { return Entity.class; }

    @Override public BlockEntityType<? extends Entity> getBlockEntityType() { return FallenCities.MOTOR_BE.get(); }

    public static class Entity extends GeneratingKineticBlockEntity {
        public Entity(BlockPos p, BlockState s) { super(FallenCities.MOTOR_BE.get(), p, s); }

        @Override public void initialize() {
            super.initialize();
            if (!hasSource() || getGeneratedSpeed() > getTheoreticalSpeed()) updateGeneratedRotation();
        }

        @Override public float getGeneratedSpeed() { return 96; }

        @Override public float calculateAddedStressCapacity() { return lastCapacityProvided = 64; }
    }
}
