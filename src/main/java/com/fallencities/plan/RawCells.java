package com.fallencities.plan;

import com.fallencities.FallenCities;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.function.Supplier;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * ReTerraForged responde cada altura simulando la erosión de una losa entera de terreno. Para planear hacen falta miles de
 * puntos dispersos, así que aquí se le pide la altura antes de erosionar: casi la misma, siempre igual y sin cargar losas.
 */
final class RawCells {
    private static final String P = "raccoonman.reterraforged.world.worldgen.", SAMPLER = P + "densityfunction.CellSampler";
    private static volatile Api api;
    private static volatile boolean broken;

    private record Api(MethodHandle lookup, MethodHandle field, MethodHandle cell, MethodHandle reset, MethodHandle apply, MethodHandle map, MethodHandle read) {}

    private Object cell, from;
    private int x = Integer.MIN_VALUE, z;

    private static Api api(ClassLoader cl) throws ReflectiveOperationException {
        if (api != null) return api;
        Class<?> s = Class.forName(SAMPLER, true, cl), f = Class.forName(SAMPLER + "$Field", true, cl), c = Class.forName(P + "cell.Cell", true, cl),
                w = Class.forName(P + "cell.heightmap.WorldLookup", true, cl), h = Class.forName(P + "cell.heightmap.Heightmap", true, cl);
        MethodHandles.Lookup l = MethodHandles.publicLookup();
        return api = new Api(
                l.unreflect(s.getMethod("deferredLookup")).asType(MethodType.methodType(Supplier.class, Object.class)),
                l.unreflect(s.getMethod("field")).asType(MethodType.methodType(Object.class, Object.class)),
                l.unreflectConstructor(c.getConstructor()).asType(MethodType.methodType(Object.class)),
                l.unreflect(c.getMethod("reset")).asType(MethodType.methodType(Object.class, Object.class)),
                l.unreflect(w.getMethod("applyCell", c, int.class, int.class, boolean.class, boolean.class)).asType(MethodType.methodType(boolean.class, Object.class, Object.class, int.class, int.class, boolean.class, boolean.class)),
                l.unreflect(w.getMethod("getHeightmap")).asType(MethodType.methodType(Object.class, Object.class)),
                l.unreflect(f.getMethod("read", c, h)).asType(MethodType.methodType(float.class, Object.class, Object.class, Object.class)));
    }

    /** Devuelve la versión barata si f lee celdas de ReTerraForged; si no, f. Un RawCells por hilo. */
    DensityFunction wrap(DensityFunction f) {
        if (broken || !f.getClass().getName().equals(SAMPLER)) return f;
        try {
            Api a = api(f.getClass().getClassLoader());
            return new Raw(f, a, (Supplier<?>) a.lookup.invokeExact((Object) f), (Object) a.field.invokeExact((Object) f));
        } catch (Throwable e) {
            broken = true;
            FallenCities.LOG.warn("[FallenCities] Esta versión de ReTerraForged no ofrece la altura rápida; planear ciudades tardará más", e);
            return f;
        }
    }

    private final class Raw implements DensityFunction.SimpleFunction {
        private final DensityFunction f;
        private final Api a;
        private final Supplier<?> lookup;
        private final Object field;

        Raw(DensityFunction f, Api a, Supplier<?> lookup, Object field) { this.f = f; this.a = a; this.lookup = lookup; this.field = field; }

        @Override public double compute(FunctionContext c) {
            try {
                Object w = lookup.get();
                if (w == null) return 0;
                if (w != from || c.blockX() != x || c.blockZ() != z) {
                    if (cell == null) cell = (Object) a.cell.invokeExact();
                    else { Object o = (Object) a.reset.invokeExact(cell); }
                    from = null;
                    boolean b = (boolean) a.apply.invokeExact(w, cell, c.blockX(), c.blockZ(), false, true);
                    from = w; x = c.blockX(); z = c.blockZ();
                }
                return (float) a.read.invokeExact(field, cell, (Object) a.map.invokeExact(w));
            } catch (RuntimeException | Error e) { throw e; } catch (Throwable e) { throw new IllegalStateException(e); }
        }

        @Override public double minValue() { return f.minValue(); }

        @Override public double maxValue() { return f.maxValue(); }

        @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { throw new UnsupportedOperationException(); }
    }
}
