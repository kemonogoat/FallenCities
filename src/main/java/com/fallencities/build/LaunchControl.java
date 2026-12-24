package com.fallencities.build;

import com.fallencities.util.Rand;

/** Centro de control y edificios de servicio. La capa G es el suelo del recinto. */
public final class LaunchControl {
    public static final int W = 84, D = 74, G = 12, H = 50;
    /** Piezas sueltas del recinto que dibuja LaunchGen: puerta, patio de contenedores y tuberías sobre caballetes, con su u en el plano. */
    public static final int GATE_U = 92, GATE_W = 56, GATE_D = 15, YARD_W = 13, YARD_D = 26, PIPE_U = 76, PIPE_W = 72, PIPE_D = 4;
    public static final String FENCE = Works.MESH;
    private final Vox v;
    private final Rand r;
    private final long s;
    private final Rooms m;

    public static Vox make(long seed, Theme th) { return new LaunchControl(seed, W, H, D, G).build(); }

    private LaunchControl(long seed, int w, int h, int d, int g) { v = new Vox(w, g + h, d, g); r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); }

    public static Vox gate(long seed) { return new LaunchControl(seed, GATE_W, 18, GATE_D, 0).v; }

    public static Vox yard(long seed) { return new LaunchControl(seed, YARD_W, 14, YARD_D, 0).v; }

    public static Vox pipes(long seed) { return new LaunchControl(seed, PIPE_W, 12, PIPE_D, 0).v; }

    private Vox build() {
        v.fill(0, G, 0, W - 1, G, D - 1, "smooth_stone");
        return v;
    }
}
