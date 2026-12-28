package com.fallencities.plan;

/** Ventana de columnas alrededor de un chunk: qué hay planeado en cada (x,z). */
public final class Cols {
    public static final int M = 18, N = 16 + 2 * M;
    public static final byte NONE = 0, LANE = 1, WALK = 2, LOT = 3, GREEN = 4, BRIDGE = 5, TUNNEL = 6, ROAD = 7, MEDIAN = 8, PLAZA = 9, RAIL = 10, TRESTLE = 11, LAWN = 12, TUBE = 13;
    public final int x0, z0;
    public final byte[] kind = new byte[N * N];
    /** Altura objetivo en medios bloques (2*y = cara de bloque entero). */
    public final int[] h2 = new int[N * N];
    /** Detalle: distancia al eje de la calle o calidad de la carretera. */
    public final int[] aux = new int[N * N];
    /** Avance a lo largo de la calle o carretera. */
    public final int[] along = new int[N * N];
    public final Object[] ref = new Object[N * N];
    public boolean any;

    public Cols(int chunkX, int chunkZ) { x0 = chunkX * 16 - M; z0 = chunkZ * 16 - M; }

    public int i(int x, int z) { return (z - z0) * N + x - x0; }

    public void set(int x, int z, byte k, int h2, int aux, int along, Object ref) {
        int i = i(x, z);
        kind[i] = k; this.h2[i] = h2; this.aux[i] = aux; this.along[i] = along; this.ref[i] = ref;
        any = true;
    }
}
