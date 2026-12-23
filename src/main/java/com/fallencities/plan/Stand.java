package com.fallencities.plan;

/** Estación con su tramo y hasta dónde llega lo suyo, medido desde su centro. */
public record Stand(Metro m, Metro.Station s, int lo, int hi) {}
