package com.fallencities.plan;

import com.fallencities.build.Buildings;
import com.fallencities.build.Theme;
import com.fallencities.build.Vox;
import java.lang.ref.SoftReference;
import net.minecraft.core.Direction;

/** Parcela en coordenadas del mundo. level = bloque de suelo de la planta baja. */
public final class Lot {
    public final int x0, z0, x1, z1;
    public final Direction front;
    public final String type;
    public final int height;
    public final long seed;
    public final double decay;
    public final Theme theme;
    public int level;
    private volatile SoftReference<Vox> vox;

    public Lot(int x0, int z0, int x1, int z1, Direction front, String type, int height, long seed, double decay, Theme theme, int level) {
        this.x0 = x0; this.z0 = z0; this.x1 = x1; this.z1 = z1; this.front = front; this.type = type; this.height = height;
        this.seed = seed; this.decay = decay; this.theme = theme; this.level = level;
    }

    public boolean has(int x, int z) { return x >= x0 && x <= x1 && z >= z0 && z <= z1; }

    /** Solar sin edificio: se deja el terreno llano y verde. */
    public boolean empty() { return type.equals("green"); }

    /** Edificio ya girado. Se guarda mientras haya memoria, porque lo piden varios chunks seguidos. */
    public Vox vox() {
        SoftReference<Vox> r = vox;
        Vox v = r == null ? null : r.get();
        if (v != null) return v;
        synchronized (this) {
            r = vox;
            v = r == null ? null : r.get();
            if (v == null) {
                int w = x1 - x0 + 1, d = z1 - z0 + 1;
                boolean side = front.getAxis() == Direction.Axis.X;
                v = Buildings.make(type, side ? d : w, side ? w : d, height, seed, decay, theme).facing(front);
                vox = new SoftReference<>(v);
            }
            return v;
        }
    }

    public void forget() { vox = null; }
}
