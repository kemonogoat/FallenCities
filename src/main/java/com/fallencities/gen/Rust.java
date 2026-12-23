package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.state.BlockState;

/** Óxido por manchas: cambia la chapa entera y también el material que imitan los copycats. */
final class Rust {
    private static final String[] TONE = {"create:weathered_iron_block", "minecraft:brown_terracotta", "minecraft:waxed_exposed_copper", "minecraft:granite", "minecraft:brown_terracotta", "minecraft:packed_mud"};

    static void put(W w, int x, int y, int z, BlockState s, CompoundTag t, long seed) {
        double n = Noise.n3(seed ^ 0x2B, x * .27, y * .35, z * .27);
        if (n + Rand.at(seed ^ 0x2C, x, y, z) * .3 > .62) {
            String c = TONE[(int) (Noise.n3(seed ^ 0x2D, x * .2, y * .3, z * .2) * .999 * TONE.length)];
            if (t != null) t = paint(t.copy(), c);
            else if (plate(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString()) && s.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO)) s = B.s(c + "|minecraft:brown_terracotta");
        }
        w.set(x, y, z, s, t);
    }

    private static boolean plate(String id) { return id.contains("iron") || id.contains("concrete") || id.contains("copper") || id.contains("locometal") || id.contains("casing") || id.contains("metal"); }

    /** Cambia los materiales macizos; los cristales, los huecos y las trampillas se quedan. */
    private static CompoundTag paint(CompoundTag t, String c) {
        for (String k : java.util.List.copyOf(t.getAllKeys())) {
            Tag v = t.get(k);
            if (v instanceof CompoundTag m) {
                if (!m.contains("Name", Tag.TAG_STRING)) { paint(m, c); continue; }
                String id = m.getString("Name");
                if (id.contains("glass") || id.contains("window") || id.contains("copycat") || id.contains("door") || id.contains("vent") || id.contains("air")) continue;
                m.putString("Name", c);
                m.remove("Properties");
            } else if (v instanceof ListTag l) for (Tag q : l) if (q instanceof CompoundTag m) paint(m, c);
        }
        return t;
    }

    private Rust() {}
}
