package com.fallencities.plan;

import com.fallencities.FallenCities;
import com.fallencities.build.Theme;
import com.fallencities.util.Memo;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * Altura natural del terreno preguntada al propio generador del mundo, así funciona igual con vanilla, Terralith,
 * Tectonic, Epic Terrain o ReTerraForged. Se muestrea en una rejilla de 16 y se guarda.
 */
public final class Terrain {
    public static final int STEP = 16;
    private final ChunkGenerator gen;
    private final RandomState rs;
    private final LevelHeightAccessor lh;
    private final ConcurrentHashMap<Long, Integer> cache = new ConcurrentHashMap<>();
    public final int sea;
    private volatile Shape shape;

    public Terrain(ChunkGenerator gen, RandomState rs, LevelHeightAccessor lh) {
        this.gen = gen; this.rs = rs; this.lh = lh;
        sea = gen.getSeaLevel();
        shape = gen instanceof NoiseBasedChunkGenerator n ? choose(n.generatorSettings().value(), rs) : null;
    }

    /** Se decide una sola vez, antes de planear nada: mezclar vías daría ciudades distintas al reiniciar. */
    private static Shape choose(NoiseGeneratorSettings s, RandomState rs) {
        Throwable why = null;
        for (boolean direct : new boolean[]{false, true}) try {
            Shape q = new Shape(s, rs, direct);
            for (int k = -2; k <= 2; k++) q.height(k * 4096, k * 1024);
            if (direct) FallenCities.LOG.warn("[FallenCities] Otro mod cambia el cálculo del terreno; se usa la vía directa, algo más lenta", why);
            return q;
        } catch (RuntimeException | LinkageError e) { why = e; }
        FallenCities.LOG.warn("[FallenCities] Otro mod cambia el cálculo del terreno; se usará la altura lenta y planear ciudades tardará mucho más", why);
        return null;
    }

    /**
     * Altura por densidad pura. getBaseHeight monta un NoiseChunk entero por consulta (varios ms); aquí se evalúa solo la
     * columna, guardando lo que no depende de y.
     */
    private static final class Shape {
        private final ThreadLocal<DensityFunction> fn;
        private final int min, max, cell;

        Shape(NoiseGeneratorSettings s, RandomState rs, boolean direct) {
            NoiseSettings n = s.noiseSettings();
            min = n.minY(); max = n.minY() + n.height(); cell = n.getCellHeight();
            NoiseRouter router = plain(rs.router());
            if (direct) { DensityFunction f = rs.router().finalDensity(); fn = ThreadLocal.withInitial(() -> f); return; }
            fn = ThreadLocal.withInitial(() -> router.finalDensity().mapAll(new DensityFunction.Visitor() {
                private final Map<DensityFunction, DensityFunction> seen = new HashMap<>();
                private final RawCells cells = new RawCells();
                @Override public DensityFunction apply(DensityFunction f) {
                    if (!(f instanceof DensityFunctions.MarkerOrMarked m)) return cells.wrap(f);
                    return switch (m.type()) {
                        case FlatCache, Cache2D -> seen.computeIfAbsent(f, k -> new Column(m.wrapped()));
                        default -> m.wrapped();
                    };
                }
            }));
        }

        /** C2ME compila las fórmulas del terreno y ya no dejan cambiar sus cachés por otras; guarda aparte las originales. */
        private static NoiseRouter plain(NoiseRouter r) {
            try {
                return r.getClass().getMethod("c2me$getOriginalNoiseRouter").invoke(r) instanceof NoiseRouter o ? o : r;
            } catch (ReflectiveOperationException e) {
                return r;
            }
        }

        private static double at(DensityFunction f, int x, int y, int z) { return f.compute(new DensityFunction.SinglePointContext(x, y, z)); }

        private static final int[] ABOVE = {2, 3, 5, 7, 10, 14};

        /** Empieza siempre a la misma altura: el resultado no puede depender de qué chunk se generó antes. */
        int height(int x, int z) {
            DensityFunction f = fn.get();
            int y = Math.floorDiv(80, cell) * cell + cell;
            double d = at(f, x, y, z), up = d;
            // baja hasta encontrar suelo si se empezó en el aire
            if (d <= 0) while (d <= 0 && y > min + cell) { up = d; y -= cell; d = at(f, x, y, z); }
            else { do { y += cell; up = d; d = at(f, x, y, z); } while (d > 0 && y < max - cell); double t = d; d = up; up = t; y -= cell; }
            // si por encima vuelve a haber roca, lo encontrado era una cueva: se sigue subiendo
            for (int k = 0; k < ABOVE.length; k++) {
                int q = y + ABOVE[k] * cell;
                if (q >= max - cell) break;
                double e = at(f, x, q, z);
                if (e <= 0) continue;
                do { d = e; q += cell; e = at(f, x, q, z); } while (e > 0 && q < max - cell);
                y = q - cell; up = e; k = -1;
            }
            if (d <= 0) return y;
            // y macizo, y + celda vacío: el cruce por cero es la superficie
            return y + (int) Math.floor(cell * d / (d - up));
        }
    }

    /** Recuerda el último valor de la columna (x,z). Un ejemplar por hilo. */
    private static final class Column implements DensityFunction.SimpleFunction {
        private final DensityFunction f;
        private int x = Integer.MIN_VALUE, z;
        private double v;

        Column(DensityFunction f) { this.f = f; }

        @Override public double compute(FunctionContext c) {
            if (c.blockX() != x || c.blockZ() != z) { v = f.compute(new SinglePointContext(c.blockX(), 0, c.blockZ())); x = c.blockX(); z = c.blockZ(); }
            return v;
        }

        @Override public double minValue() { return f.minValue(); }

        @Override public double maxValue() { return f.maxValue(); }

        @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { throw new UnsupportedOperationException(); }
    }

    /** Primer bloque sólido (sin contar agua) en el nodo de rejilla. */
    public int node(int gx, int gz) {
        long k = Memo.key(gx, gz);
        Integer v = cache.get(k);
        if (v == null) {
            v = height(gx * STEP, gz * STEP);
            if (cache.size() > 400_000) cache.clear();
            cache.put(k, v);
        }
        return v;
    }

    private int height(int x, int z) {
        Shape s = shape;
        if (s != null) try {
            return s.height(x, z);
        } catch (RuntimeException | LinkageError e) {
            shape = null;
            FallenCities.LOG.warn("[FallenCities] Otro mod cambia el cálculo del terreno; se usará la altura lenta y planear ciudades tardará más", e);
        }
        return gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, lh, rs) - 1;
    }

    /** Nodo más cercano; barato y repetible. */
    public int near(int x, int z) { return node(Math.floorDiv(x + STEP / 2, STEP), Math.floorDiv(z + STEP / 2, STEP)); }

    public double at(double x, double z) {
        double fx = x / STEP, fz = z / STEP;
        int gx = (int) Math.floor(fx), gz = (int) Math.floor(fz);
        fx -= gx; fz -= gz;
        double a = node(gx, gz) * (1 - fx) + node(gx + 1, gz) * fx, b = node(gx, gz + 1) * (1 - fx) + node(gx + 1, gz + 1) * fx;
        return a * (1 - fz) + b * fz;
    }

    public Holder<Biome> biome(int x, int y, int z) { return gen.getBiomeSource().getNoiseBiome(x >> 2, y >> 2, z >> 2, rs.sampler()); }

    public static Theme theme(Holder<Biome> b) {
        float t = b.value().getBaseTemperature();
        if (t < .2f || b.is(BiomeTags.IS_TAIGA) && t < .3f) return Theme.COLD;
        if (b.is(BiomeTags.IS_JUNGLE) || t > .85f && t < 1.1f && b.value().getModifiedClimateSettings().downfall() > .7f) return Theme.LUSH;
        if (!b.value().hasPrecipitation() || b.is(BiomeTags.IS_BADLANDS)) return Theme.DRY;
        return Theme.TEMPERATE;
    }
}
