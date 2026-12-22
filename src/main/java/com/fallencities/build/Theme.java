package com.fallencities.build;

/** Clima de la zona: decide qué naturaleza se come la ciudad. */
public enum Theme {
    TEMPERATE(1.0), LUSH(1.7), DRY(0.15), COLD(0.45);

    /** Cantidad de vegetación. */
    public final double green;

    Theme(double g) { green = g; }
}
