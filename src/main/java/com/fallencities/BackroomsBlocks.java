package com.fallencities;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Los bloques de las backrooms ({@link Struct#BACKROOMS}). Son propios para que el cliente sepa que está dentro y calle
 * todo (BackroomsSilence) y para que no aparezca nada encima. No tienen objeto ni sueltan nada.
 */
public final class BackroomsBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(FallenCities.ID);

    public static final DeferredBlock<Block> WALL = block("backrooms_wall", MapColor.SAND, SoundType.WOOD, 1.5f, 0),
            WALL_BASE = block("backrooms_wall_base", MapColor.SAND, SoundType.WOOD, 1.5f, 0),
            CARPET = block("backrooms_carpet", MapColor.DIRT, SoundType.WOOL, .8f, 0),
            CARPET_WET = block("backrooms_carpet_wet", MapColor.DIRT, SoundType.WOOL, .8f, 0),
            CEILING = block("backrooms_ceiling", MapColor.SAND, SoundType.STONE, .8f, 0),
            LIGHT = block("backrooms_light", MapColor.SNOW, SoundType.GLASS, .3f, 15),
            LIGHT_OFF = block("backrooms_light_off", MapColor.STONE, SoundType.GLASS, .3f, 0);

    private static DeferredBlock<Block> block(String name, MapColor color, SoundType sound, float strength, int light) {
        return BLOCKS.register(name, () -> new Block(BlockBehaviour.Properties.of().mapColor(color).sound(sound).strength(strength)
                .lightLevel(s -> light).isValidSpawn((s, l, p, t) -> false).noLootTable()));
    }

    /** ¿Es el suelo o el techo de unas backrooms? Basta para saber que se está dentro. */
    public static boolean marks(BlockState s) {
        return s.is(CARPET.get()) || s.is(CARPET_WET.get()) || s.is(CEILING.get()) || s.is(LIGHT.get()) || s.is(LIGHT_OFF.get());
    }

    static void register(IEventBus bus) { BLOCKS.register(bus); }

    private BackroomsBlocks() {}
}
