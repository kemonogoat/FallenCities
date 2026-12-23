package com.fallencities.gen;

/** Tiempos de PlantGen para las pruebas. */
public class PlantGenProbe {
    public static String report() { long n = Math.max(1, PlantGen.CHUNKS.sumThenReset()); return n + " chunks, " + PlantGen.NANOS.sumThenReset() / 1e6 / n + " ms cada uno, peor " + PlantGen.WORST.getThenReset() / 1000000 + " ms"; }
}
