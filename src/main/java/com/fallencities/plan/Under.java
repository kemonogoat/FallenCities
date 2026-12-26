package com.fallencities.plan;

import com.fallencities.Struct;

/** Busca sitio a lo que va bajo tierra: monte seco encima y un pequeño llano en el centro para la entrada. */
public final class Under {
    /** Medio lado de lo que ocupa la entrada en la superficie. */
    public static final int MOUTH = 12;

    /** {nota, cota de la entrada}, o null si no vale. */
    static double[] score(Terrain t, Struct s, int x, int z) {
        int lo = 999, hi = -999, sum = 0;
        for (int k = 0; k < 9; k++) { int y = t.near(x + (k % 3 - 1) * MOUTH, z + (k / 3 - 1) * MOUTH); if (y < t.sea + 2) return null; lo = Math.min(lo, y); hi = Math.max(hi, y); sum += y; }
        if (hi - lo > 7) return null;
        int wet = 0;
        for (int k = 0; k < 25; k++) { int y = t.near(x + (k % 5 - 2) * s.hw / 2, z + (k / 5 - 2) * s.hd / 2); if (y < t.sea - 24) return null; if (y < t.sea) wet++; }
        return wet > 6 ? null : new double[]{Math.max(0, hi - lo - 2) + wet * .5, Math.round(sum / 9f)};
    }

    /** Lo más bajo que llega el terreno sobre el plano: el techo debe quedar por debajo. */
    public static int lowest(Terrain t, Landmarks.Spot s) {
        int lo = s.g;
        for (int x = s.x0; x <= s.x0 + s.sizeX(); x += 8) for (int z = s.z0; z <= s.z0 + s.sizeZ(); z += 8) lo = Math.min(lo, t.near(x, z));
        return lo;
    }

    private Under() {}
}
