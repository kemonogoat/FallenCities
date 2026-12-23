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
    /** Recinto de varias manzanas: lo dibuja gen/BigGen por piezas. null en los edificios corrientes. */
    public Big big;
    /** Tiempo de construir edificios y cuántos; lo leen las pruebas de src/dev. */
    public static final java.util.concurrent.atomic.LongAdder NANOS = new java.util.concurrent.atomic.LongAdder(), BUILT = new java.util.concurrent.atomic.LongAdder();
    private volatile SoftReference<Vox> vox;

    public Lot(int x0, int z0, int x1, int z1, Direction front, String type, int height, long seed, double decay, Theme theme, int level) {
        this.x0 = x0; this.z0 = z0; this.x1 = x1; this.z1 = z1; this.front = front; this.type = type; this.height = height;
        this.seed = seed; this.decay = decay; this.theme = theme; this.level = level;
    }

    public boolean has(int x, int z) { return x >= x0 && x <= x1 && z >= z0 && z <= z1; }

    /** Solar sin edificio propio: se deja el terreno llano y verde. La plazoleta de una boca de metro la dibuja MetroStation, y los recintos grandes, BigGen. */
    public boolean empty() { return big != null || type.equals("green") || type.equals("metro"); }

    private static final Vox NOTHING = new Vox(1, 1, 1, 0);

    /** Edificio ya girado. Se guarda mientras haya memoria, porque lo piden varios chunks seguidos. */
    public Vox vox() {
        if (big != null) return NOTHING;
        SoftReference<Vox> r = vox;
        Vox v = r == null ? null : r.get();
        if (v != null) { keep(this); return v; }
        synchronized (this) {
            r = vox;
            v = r == null ? null : r.get();
            if (v == null) {
                int w = x1 - x0 + 1, d = z1 - z0 + 1;
                long t0 = System.nanoTime();
                boolean side = front.getAxis() == Direction.Axis.X;
                try {
                    v = type.equals("rail") ? com.fallencities.build.Depot.make(front.getOpposite(), seed, decay, theme) : Buildings.make(type, side ? d : w, side ? w : d, height, seed, decay, theme).facing(front);
                } catch (RuntimeException | LinkageError | StackOverflowError e) { // un edificio que falla deja un solar, no un chunk a medias
                    com.fallencities.FallenCities.LOG.error("[FallenCities] no se pudo construir {} en {} {}", type, x0, z0, e);
                    v = new Vox(w, 1, d, 0);
                }
                vox = new SoftReference<>(v);
                NANOS.add(System.nanoTime() - t0); BUILT.increment();
            }
        }
        keep(this);
        return v;
    }

    private static final int MAX = 160;
    private static final java.util.LinkedHashSet<Lot> RECENT = new java.util.LinkedHashSet<>();

    /** Solo se guardan los últimos edificios construidos, para no llenar la memoria al explorar. */
    private static void keep(Lot l) {
        Lot old = null;
        synchronized (RECENT) {
            RECENT.remove(l); RECENT.add(l);
            if (RECENT.size() > MAX) { var it = RECENT.iterator(); old = it.next(); it.remove(); }
        }
        if (old != null) old.forget();
    }

    public static void clear() { synchronized (RECENT) { RECENT.clear(); } }

    public void forget() { vox = null; }
}
