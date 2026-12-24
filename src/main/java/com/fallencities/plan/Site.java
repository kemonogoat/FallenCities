package com.fallencities.plan;

/** Lugar elegido para una ciudad (aún sin plano). pripyat = es la ciudad de Chernóbil ({@link Pripyat}); siempre es también metrópolis. */
public record Site(int gx, int gz, int cx, int cz, int R, boolean mega, long seed, boolean pripyat) {}
