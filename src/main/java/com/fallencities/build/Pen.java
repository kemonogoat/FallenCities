package com.fallencities.build;

import net.minecraft.world.level.block.state.BlockState;

/** Dónde se dibuja una estructura que puede ir en un edificio (Vox) o directamente sobre el terreno, chunk a chunk. */
public interface Pen {
    void set(int x, int y, int z, BlockState s);

    /** Solo donde hay aire, plantas u hojas: nunca pisa nada construido. */
    void soft(int x, int y, int z, BlockState s);

    /** Bloque con datos. No se giran con el volumen. */
    void set(int x, int y, int z, BlockState s, net.minecraft.nbt.CompoundTag t);

    /** ¿Es de este lienzo la columna? Fuera de él no se escribe ni se conoce el suelo. */
    boolean in(int x, int z);

    /** Último bloque de suelo de la columna, sin contar lo que se va dibujando. */
    int top(int x, int z);

    /** Lienzo sobre un volumen: el suelo es su capa g. */
    static Pen of(Vox v) {
        return new Pen() {
            @Override public void set(int x, int y, int z, BlockState s) { v.set(x, y, z, s); }
            @Override public void set(int x, int y, int z, BlockState s, net.minecraft.nbt.CompoundTag t) { v.set(x, y, z, s); v.tag(x, y, z, t); }
            @Override public void soft(int x, int y, int z, BlockState s) { if (v.empty(x, y, z)) v.set(x, y, z, s); }
            @Override public boolean in(int x, int z) { return x >= 0 && z >= 0 && x < v.sx && z < v.sz; }
            @Override public int top(int x, int z) { return v.g; }
        };
    }
}
