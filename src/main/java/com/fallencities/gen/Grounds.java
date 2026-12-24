package com.fallencities.gen;

import com.fallencities.build.*;
import com.fallencities.plan.Landmarks;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Suelo de un recinto en el campo, columna a columna: valla, calzadas, caminos y maleza. La h es sobre la cota del sitio. */
final class Grounds {
    final W w;
    final Landmarks.Spot s;
    /** Vano de la puerta, en u, sobre el lado del frente. */
    private final int g0, g1;
    int u, v, x, z;
    /** Ruido ancho, ruido fino y azar de la columna. */
    double n, c, k;
    final boolean dry;

    Grounds(W w, Landmarks.Spot s, int g0, int g1) { this.w = w; this.s = s; this.g0 = g0; this.g1 = g1; dry = s.theme == Theme.DRY; }

    /** Recorre las columnas del chunk que caen dentro del recinto. */
    void each(Runnable f) {
        for (z = w.z0; z < w.z0 + 16; z++) for (x = w.x0; x < w.x0 + 16; x++) {
            int[] a = s.local(x, z);
            u = a[0]; v = a[1];
            if (u < 0 || v < 0 || u >= s.W || v >= s.D) continue;
            n = Noise.fbm(s.seed, x * .07, z * .07); c = Noise.fbm(s.seed ^ 5, x * .23, z * .23); k = Rand.at(s.seed, x, z);
            f.run();
        }
    }

    void set(int h, BlockState b) { w.set(x, s.g + h, z, b); }

    void set(int h, String b) { set(h, B.s(b)); }

    void mix(int h, String m) { set(h, B.mix(m).at(s.seed, x, h, z)); }

    private boolean line(int u, int v) { return Math.min(Math.min(u, v), Math.min(s.W - 1 - u, s.D - 1 - v)) == 3 && !(v == 3 && u >= g0 && u <= g1); }

    private int tall(int u, int v) { double n = Noise.n2(s.seed ^ 91, (u + v) / 7., (u - v) / 7.); return n > .87 ? 0 : n > .8 ? 1 : 3; }

    /** Valla a tres del borde, caída a trechos. true = la columna ya está dibujada. */
    boolean fence() {
        if (!line(u, v)) return false;
        int h = tall(u, v);
        boolean post = (u + v) % 6 == 0;
        mix(0, "light_gray_concrete*3,smooth_stone*2,andesite");
        for (int y = 1; y <= h; y++) {
            BlockState b = B.s(post ? "polished_deepslate_wall" : LaunchControl.FENCE);
            for (Direction d : Direction.Plane.HORIZONTAL) { int[] o = s.local(x + d.getStepX(), z + d.getStepZ()); if (line(o[0], o[1]) && tall(o[0], o[1]) >= y) b = B.set(b, d.getName(), post ? "low" : "true"); }
            set(y, b);
        }
        return true;
    }

    /** Calzada: a = de lado a lado, len = a lo largo, wide = ancho. */
    void road(int a, int len, int wide) {
        boolean torn = c > .72, mark = a == wide / 2 && len % 8 < 4;
        if (mark && !torn && k < .88) set(0, "yellow_concrete"); else mix(0, torn ? "gravel*3,coarse_dirt*2,cobbled_deepslate,gray_concrete_powder" : LaunchControl.ASPHALT);
        if (!dry && torn && k < .25) set(1, "moss_carpet");
    }

    void path() { mix(0, c > .75 ? "coarse_dirt*2,gravel*2,cobblestone" : "smooth_stone*8,polished_andesite*2,andesite,stone"); if (!dry && c > .7 && k < .25) set(1, "moss_carpet"); }

    /** Maleza. thick = 0 a 1. */
    void wild(double thick) {
        if (n > .69) { mix(0, "coarse_dirt*3,rooted_dirt,gravel"); return; }
        if (dry) { if (k < .02) { set(0, "coarse_dirt"); set(1, "dead_bush"); } return; }
        set(0, "grass_block");
        if (c > .8 && k > .5) { set(1, k > .8 ? "azalea_leaves[persistent=true]" : "oak_leaves[persistent=true]"); return; }
        if (k < thick * .5 + (c - .5) * .5) set(1, k < .015 ? "dandelion" : k < .05 ? "fern" : k < .06 ? "oxeye_daisy" : "short_grass");
    }
}
