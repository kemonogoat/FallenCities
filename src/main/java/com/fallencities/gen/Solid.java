package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.FallenCities;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;

/**
 * El mundo macizo de {@code cuevas.pocas_cuevas}: se reescribe la densidad final antes de que el juego la use, así que vale para el generador de
 * Minecraft, para los que parten de él (Terralith, ReTerraForged) y para lo que la compile aparte (C2ME).
 */
public final class Solid {
    /** Lo que vale la roca honda de Minecraft. Con más, una ciudad antigua o una cámara no conseguirían abrir su hueco. */
    private static final double ROCK = .3;

    /** Los ajustes de ruido con acuíferos son los del mundo superior (los del Nether y el End no los tienen). */
    public static NoiseRouter router(NoiseGeneratorSettings settings, NoiseRouter r) {
        if (!FCConfig.fewCaves() || !settings.isAquifersEnabled()) return r;
        boolean[] found = {false};
        // Minecraft separa el terreno de las cuevas con un "range_choice" en 1.5625: nos quedamos con el terreno
        DensityFunction f = r.finalDensity().mapAll(d -> {
            if (d instanceof DensityFunctions.RangeChoice c && Math.abs(c.maxExclusive() - 1.5625) < 1e-6 && c.minInclusive() <= -1000) {
                found[0] = true;
                return c.input();
            }
            return d;
        });
        // y las galerías finas («noodle») se suman con un mínimo por fuera de todo
        if (f instanceof DensityFunctions.Ap2 a && a.type() == DensityFunctions.TwoArgumentSimpleFunction.Type.MIN) {
            if (squeezed(a.argument1())) f = a.argument1();
            else if (squeezed(a.argument2())) f = a.argument2();
        }
        // red de seguridad: bien por debajo de la superficie prevista, roca, venga de donde venga el hueco
        DensityFunction deep = DensityFunctions.rangeChoice(DensityFunctions.interpolated(r.initialDensityWithoutJaggedness()), -1e6, found[0] ? .86 : .39,
                DensityFunctions.constant(-1e6), DensityFunctions.constant(ROCK));
        f = DensityFunctions.max(f, deep);
        FallenCities.LOG.info("[FallenCities] mundo sin cuevas{}", found[0] ? "" : ": el generador no sigue la forma de Minecraft, solo se rellena bajo la superficie");
        return new NoiseRouter(r.barrierNoise(), r.fluidLevelFloodednessNoise(), r.fluidLevelSpreadNoise(), r.lavaNoise(), r.temperature(), r.vegetation(),
                r.continents(), r.erosion(), r.depth(), r.ridges(), r.initialDensityWithoutJaggedness(), f, r.veinToggle(), r.veinRidged(), r.veinGap());
    }

    private static boolean squeezed(DensityFunction f) { return f instanceof DensityFunctions.Mapped m && m.type() == DensityFunctions.Mapped.Type.SQUEEZE; }

    private Solid() {}
}
