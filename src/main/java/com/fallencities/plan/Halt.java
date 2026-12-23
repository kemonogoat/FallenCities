package com.fallencities.plan;

import com.fallencities.build.Vox;
import java.lang.ref.SoftReference;
import java.util.List;

/** Lo que rodea a los andenes de una estación: vestíbulo, bocas a la calle y pasillo de transbordo. */
public final class Halt {
    /** Bloque de suelo del vestíbulo. */
    public final int hall;
    public final int style;
    public final List<Mouth> mouths;
    /** Centro del cruce con la otra línea, relativo a la estación. 0 = sin transbordo. */
    public final int cross;
    /** Dibuja la rotonda del transbordo; la otra estación solo llega hasta ella. */
    public final boolean hub;
    public volatile SoftReference<Vox> vox;

    Halt(int hall, int style, List<Mouth> mouths, int cross, boolean hub) { this.hall = hall; this.style = style; this.mouths = mouths; this.cross = cross; this.hub = hub; }

    /**
     * Boca en su plazoleta, junto a la acera. side = lado de la avenida; u0 y w = plazoleta; fw y fw2 = ancho útil de cada tramo;
     * f1 y f2 = comienzo del tramo que baja desde la calle y del que llega al vestíbulo; n = bloque de suelo de la plazoleta;
     * half = lleva losa encima, como la acera; n1 y n2 = peldaños de cada tramo.
     */
    public record Mouth(int side, int u0, int w, int fw, int fw2, int f1, int f2, int n, boolean half, int n1, int n2, int style, long seed) {}
}
