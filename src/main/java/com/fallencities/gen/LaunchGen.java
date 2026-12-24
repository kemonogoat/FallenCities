package com.fallencities.gen;

import com.fallencities.build.*;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import net.minecraft.core.Direction;

/** Estación de lanzamiento: el suelo del recinto, columna a columna, y sus cuatro piezas. */
final class LaunchGen {
    /** Esquinas de las piezas en el plano de 240x240. El centro de HEAVY y el de HALL caen en u = 60: por ahí va el camino de la oruga. */
    static final int[] HALL = {22, 16}, CONTROL = {138, 16}, HEAVY = {6, 124}, TOWER = {130, 124};

    private static void plan(Pieces q, Landmarks.Spot s) {
        q.add(HALL[0], HALL[1], LaunchHall.W, LaunchHall.D, 0, Direction.NORTH, () -> LaunchHall.make(s.seed ^ 1, s.theme));
        q.add(CONTROL[0], CONTROL[1], LaunchControl.W, LaunchControl.D, 0, Direction.NORTH, () -> LaunchControl.make(s.seed ^ 2, s.theme));
        q.add(HEAVY[0], HEAVY[1], LaunchHeavy.W, LaunchHeavy.D, 0, Direction.NORTH, () -> LaunchHeavy.make(s.seed ^ 3, s.theme));
        q.add(TOWER[0], TOWER[1], LaunchTower.W, LaunchTower.D, 0, Direction.NORTH, () -> LaunchTower.make(s.seed ^ 4, s.theme));
    }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        Pieces.of(s, q -> plan(q, s)).draw(w);
    }

    private LaunchGen() {}
}
