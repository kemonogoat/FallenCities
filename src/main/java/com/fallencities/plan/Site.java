package com.fallencities.plan;

/** Lugar elegido para una ciudad (aún sin plano). */
public record Site(int gx, int gz, int cx, int cz, int R, boolean mega, long seed) {}
