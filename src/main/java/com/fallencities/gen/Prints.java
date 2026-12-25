package com.fallencities.gen;

import com.fallencities.Blueprints;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/** Dibuja en un chunk su parte de un modelo de {@link Blueprints}, sin montarlo entero. */
final class Prints {
    /** Recibe cada bloque del modelo, en coordenadas del mundo. */
    interface Cell { void put(int x, int y, int z, BlockState s, CompoundTag t); }

    /** (ox, oz) = esquina noroeste en el mundo; oy = altura de la capa 0. */
    static void each(W w, Blueprints.View v, int ox, int oy, int oz, Cell f) {
        short[] c = new short[v.sy];
        for (int x = Math.max(w.x0, ox); x < Math.min(w.x0 + 16, ox + v.sx); x++) for (int z = Math.max(w.z0, oz); z < Math.min(w.z0 + 16, oz + v.sz); z++) {
            if (!v.column(x - ox, z - oz, c)) continue;
            for (int y = 0; y < v.sy; y++) if (c[y] != 0) f.put(x, oy + y, z, v.state(c[y]), v.tag(c[y]));
        }
    }

    private Prints() {}
}
