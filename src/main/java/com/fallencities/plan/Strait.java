package com.fallencities.plan;

import com.fallencities.Struct;
import net.minecraft.core.Direction;

/** Busca dónde tender un puente gigante: tierra en los dos extremos y agua o un valle en medio. */
final class Strait {
    /** {nota, cota del tablero} con el largo en la dirección de f, o null si no vale. Cuanto menor, mejor; 1 o menos ya es bueno. */
    static double[] score(Terrain t, Struct s, int x, int z, Direction f) { return null; }

    private Strait() {}
}
