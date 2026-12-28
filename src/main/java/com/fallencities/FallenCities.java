package com.fallencities;

import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

@Mod(FallenCities.ID)
public class FallenCities {
    public static final String ID = "fallencities";
    public static final Logger LOG = LogUtils.getLogger();
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    private static final DeferredRegister<BlockEntityType<?>> BES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);

    public static final DeferredBlock<OldMotor> MOTOR = BLOCKS.register("old_motor", () -> new OldMotor(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).strength(4, 12).sound(SoundType.NETHERITE_BLOCK).noOcclusion()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<OldMotor.Entity>> MOTOR_BE = BES.register("old_motor", () -> BlockEntityType.Builder.of(OldMotor.Entity::new, MOTOR.get()).build(null));

    public FallenCities(IEventBus bus, ModContainer mod) {
        BLOCKS.register(bus);
        BES.register(bus);
        com.fallencities.compat.RailStructures.register(bus);
        com.fallencities.cable.Cables.register(bus);
        BackroomsBlocks.register(bus);
        bus.addListener(FCConfig::loaded);
        com.fallencities.compat.Untold.register();
        mod.registerConfig(ModConfig.Type.COMMON, FCConfig.SPEC);
    }
}
