package com.fallencities.build;

/** Obras de las ciudades subterráneas (plan/Undercity): lo que se cayó, lo que cuelga y la bajada. El frente mira al norte. */
public final class UnderWorks {
    private UnderWorks() {}

    public static Vox make(String kind, int w, int d, int size, long seed) {
        return new Vox(w, 1, d, 0);
    }
}
