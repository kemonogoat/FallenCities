package com.fallencities.plan;

import com.fallencities.FallenCities;
import com.fallencities.build.Theme;
import com.fallencities.util.Memo;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.neoforged.fml.ModList;

/**
 * Altura natural del terreno preguntada al propio generador del mundo, así funciona igual con vanilla, Terralith,
 * Tectonic, Epic Terrain o ReTerraForged. Se muestrea en una rejilla de 16 y se guarda.
 */
public final class Terrain {
    public static final int STEP = 16;
    private final ChunkGenerator gen;
    private final RandomState rs;
    private final LevelHeightAccessor lh;
    /** Alturas por losas de 16x16 nodos; NONE, sin preguntar todavía. Si dos hilos preguntan a la vez, los dos apuntan lo mismo. */
    private final ConcurrentHashMap<Long, short[]> cache = new ConcurrentHashMap<>();
    private static final short NONE = Short.MIN_VALUE;
    public final int sea;
    /** Primera altura en la que ya no se puede construir. */
    final int roof;
    private volatile Shape shape;
    private volatile Climates climates;
    /** Para preguntar por miles de sitios: también con ReTerraForged, que calcula una losa entera de terreno por consulta. */
    private volatile Climates many;

    public Terrain(ChunkGenerator gen, RandomState rs, LevelHeightAccessor lh) {
        this.gen = gen; this.rs = rs; this.lh = lh;
        sea = gen.getSeaLevel();
        roof = lh.getMaxBuildHeight();
        shape = gen instanceof NoiseBasedChunkGenerator n ? choose(n.generatorSettings().value(), rs) : null;
        climates = shape == null || !ModList.get().isLoaded("dynamicwaters") ? null : Climates.of(gen, rs);
        many = climates != null || shape == null || !ModList.get().isLoaded("reterraforged") ? climates : Climates.of(gen, rs);
    }

    /** Se decide una sola vez, antes de planear nada: mezclar vías daría ciudades distintas al reiniciar. */
    private static Shape choose(NoiseGeneratorSettings s, RandomState rs) {
        Throwable why = null;
        for (boolean direct : new boolean[]{false, true}) try {
            Shape q = new Shape(s, rs, direct);
            for (int k = -2; k <= 2; k++) { q.height(k * 4096, k * 1024); q.check(k * 4096, k * 1024); }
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
        private final ThreadLocal<Density> fn;
        private final int min, max, cell;

        Shape(NoiseGeneratorSettings s, RandomState rs, boolean direct) {
            NoiseSettings n = s.noiseSettings();
            min = n.minY(); max = n.minY() + n.height(); cell = n.getCellHeight();
            NoiseRouter router = direct ? rs.router() : plain(rs.router());
            fn = ThreadLocal.withInitial(() -> new Density(router.finalDensity(), direct));
        }

        /** Falla si otro mod ha cambiado los ruidos y las cotas ya no valen. */
        void check(int x, int z) {
            Density f = fn.get();
            for (int y = min; y < max; y += cell) if (f.sign(x, y, z) > 0 != f.at(x, y, z) > 0) throw new IllegalStateException("cotas del terreno en " + x + " " + y + " " + z);
        }

        /** C2ME compila las fórmulas del terreno y ya no dejan cambiar sus cachés por otras; guarda aparte las originales. */
        private static NoiseRouter plain(NoiseRouter r) {
            try {
                return r.getClass().getMethod("c2me$getOriginalNoiseRouter").invoke(r) instanceof NoiseRouter o ? o : r;
            } catch (ReflectiveOperationException e) {
                return r;
            }
        }

        private static final int[] ABOVE = {2, 3, 5, 7, 10, 14};

        /** Empieza siempre a la misma altura: el resultado no puede depender de qué chunk se generó antes. */
        int height(int x, int z) {
            Density f = fn.get();
            // y, macizo; air, la celda vacía de encima; d y up, su densidad o al menos su signo
            int y = Math.floorDiv(80, cell) * cell + cell, air = y;
            double d = f.sign(x, y, z), up = d;
            // baja hasta encontrar suelo si se empezó en el aire
            if (d <= 0) while (d <= 0 && y > min + cell) { up = d; air = y; y -= cell; d = f.sign(x, y, z); }
            else { do { air += cell; up = d; d = f.sign(x, air, z); } while (d > 0 && air < max - cell); double t = d; d = up; up = t; y = air - cell; }
            // si por encima vuelve a haber roca, lo encontrado era una cueva: se sigue subiendo
            for (int k = 0; k < ABOVE.length; k++) {
                int q = y + ABOVE[k] * cell;
                if (q >= max - cell) break;
                double e = f.sign(x, q, z);
                if (e <= 0) continue;
                do { d = e; q += cell; e = f.sign(x, q, z); } while (e > 0 && q < max - cell);
                y = q - cell; air = q; up = e; k = -1;
            }
            if (d <= 0) return y;
            // el cruce por cero es la superficie, y ahí sí hace falta el valor exacto
            if (d == Density.SURE) d = f.at(x, y, z);
            if (Math.abs(up) == Density.SURE) up = f.at(x, air, z);
            return y + (int) Math.floor(cell * d / (d - up));
        }
    }

    /** Primer bloque sólido (sin contar agua) en el nodo de rejilla. */
    public int node(int gx, int gz) {
        long k = Memo.mix(Memo.key(gx >> 4, gz >> 4));
        short[] t = cache.get(k);
        if (t == null) {
            if (cache.size() > 30_000) cache.clear();
            short[] n = new short[256];
            java.util.Arrays.fill(n, NONE);
            t = cache.putIfAbsent(k, n);
            if (t == null) t = n;
        }
        int i = gx & 15 | (gz & 15) << 4, v = t[i];
        if (v == NONE) t[i] = (short) (v = height(gx * STEP, gz * STEP));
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

    /** La altura en ese bloque justo, sin rejilla ni memoria: para seguir ríos más estrechos que un paso de 16. */
    public int exact(int x, int z) { return height(x, z); }

    /**
     * ¿Cae una base de radio r centrada en (x,z) en el agua? Mira nueve alturas de verdad: un río estrecho no sale en la rejilla de 16.
     * Solo depende del terreno.
     */
    boolean wetBase(int x, int z, int r) {
        for (int k = 0; k < 9; k++) if (exact(x + (k % 3 - 1) * r, z + (k / 3 - 1) * r) < sea - 1) return true;
        return false;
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

    /** Como biome, para buscar entre muchos sitios. Con ReTerraForged puede diferir un poco en los bordes. */
    public Holder<Biome> scan(int x, int y, int z) {
        Climates c = many;
        if (c != null) try {
            return c.at(x, y, z);
        } catch (RuntimeException | LinkageError e) {
            many = null;
        }
        return biome(x, y, z);
    }

    /** Bioma del plano, para elegir el estilo de lo que se construye. */
    public Holder<Biome> biome(int x, int y, int z) {
        Climates c = climates;
        if (c != null) try {
            return c.at(x, y, z);
        } catch (RuntimeException | LinkageError e) {
            climates = null;
            FallenCities.LOG.warn("[FallenCities] No se pudo leer el clima sin los ríos de Dynamic Waters; planear ciudades tardará mucho más", e);
        }
        return gen.getBiomeSource().getNoiseBiome(x >> 2, y >> 2, z >> 2, rs.sampler());
    }

    /**
     * Bioma según el clima, sin pasar por getNoiseBiome(x, y, z). Dynamic Waters calcula ahí los ríos de toda la comarca, y
     * preguntar por ciudades a varios kilómetros detenía la creación del mundo durante minutos.
     */
    private static final class Climates {
        private final MultiNoiseBiomeSource source;
        private final ThreadLocal<DensityFunction[]> fn;

        private Climates(MultiNoiseBiomeSource s, RandomState rs) {
            source = s;
            NoiseRouter r = Shape.plain(rs.router());
            fn = ThreadLocal.withInitial(() -> {
                Density.Bare b = new Density.Bare();
                DensityFunction[] f = {r.temperature(), r.vegetation(), r.continents(), r.erosion(), r.depth(), r.ridges()};
                for (int i = 0; i < f.length; i++) f[i] = f[i].mapAll(b);
                return f;
            });
        }

        /** Null si el mundo no reparte los biomas por clima. */
        static Climates of(ChunkGenerator gen, RandomState rs) {
            BiomeSource s = gen.getBiomeSource();
            if (!(s instanceof MultiNoiseBiomeSource)) try { // Lithostitched envuelve la fuente de biomas
                s = (BiomeSource) s.getClass().getMethod("rootDelegate").invoke(s);
            } catch (ReflectiveOperationException e) { return null; }
            return s instanceof MultiNoiseBiomeSource m ? new Climates(m, rs) : null;
        }

        Holder<Biome> at(int x, int y, int z) {
            DensityFunction[] f = fn.get();
            float[] v = new float[f.length];
            DensityFunction.FunctionContext p = new DensityFunction.SinglePointContext(x & ~3, y & ~3, z & ~3);
            for (int i = 0; i < v.length; i++) v[i] = (float) f[i].compute(p);
            return source.getNoiseBiome(Climate.target(v[0], v[1], v[2], v[3], v[4], v[5]));
        }
    }

    public static Theme theme(Holder<Biome> b) {
        float t = b.value().getBaseTemperature();
        if (t < .2f || b.is(BiomeTags.IS_TAIGA) && t < .3f) return Theme.COLD;
        if (b.is(BiomeTags.IS_JUNGLE) || t > .85f && t < 1.1f && b.value().getModifiedClimateSettings().downfall() > .7f) return Theme.LUSH;
        if (!b.value().hasPrecipitation() || b.is(BiomeTags.IS_BADLANDS)) return Theme.DRY;
        return Theme.TEMPERATE;
    }
}
