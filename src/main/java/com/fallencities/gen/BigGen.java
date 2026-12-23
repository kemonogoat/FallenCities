package com.fallencities.gen;

import com.fallencities.plan.Big;

/** Dibuja los recintos grandes de las metrópolis (plan/Big). El solar llega ya llano y despejado a la cota de cada columna. */
final class BigGen {
    static void run(W w, Big b) {
        var old = w.struct;
        w.struct = b.type;
        for (Big.Part p : b.parts) if (p.x0 < w.x0 + 16 && p.x1 >= w.x0 && p.z0 < w.z0 + 16 && p.z1 >= w.z0) LandmarkGen.blit(w, p.vox(), p.x0, p.y, p.z0);
        w.struct = old;
    }

    private BigGen() {}
}
