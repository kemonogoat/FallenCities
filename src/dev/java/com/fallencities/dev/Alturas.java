package com.fallencities.dev;

import com.fallencities.plan.Terrain;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.*;

/** Compara la altura del terreno del plano con la misma cuenta hecha sin atajos: todas las densidades enteras. */
final class Alturas {
    /** alturas n radio : n puntos al azar a menos de radio del origen. */
    static void run(ServerLevel l, String[] a) throws Exception {
        int n = Integer.parseInt(a[1]), R = Integer.parseInt(a[2]);
        int[] x = new int[n], z = new int[n], u = new int[n], v = new int[n];
        SplittableRandom r = new SplittableRandom(7);
        for (int i = 0; i < n; i++) { x[i] = r.nextInt(-R, R); z[i] = r.nextInt(-R, R); }
        Method height = Terrain.class.getDeclaredMethod("height", int.class, int.class); height.setAccessible(true);
        CompletableFuture.runAsync(() -> { try {
            Terrain t = new Terrain(l.getChunkSource().getGenerator(), l.getChunkSource().randomState(), l);
            Slow s = new Slow(l);
            double[] ms = new double[2];
            for (int k = 0; k < 4; k++) { // por tandas alternas; la primera calienta y no cuenta
                int from = k == 0 ? 0 : n * (k + 1) / 5, to = k == 0 ? n * 2 / 5 : n * (k + 2) / 5;
                long c0 = cpu(); for (int i = from; i < to; i++) u[i] = (int) height.invoke(t, x[i], z[i]);
                long c1 = cpu(); for (int i = from; i < to; i++) v[i] = s.height(x[i], z[i]);
                long c2 = cpu(); if (k > 0) { ms[0] += c1 - c0; ms[1] += c2 - c1; }
            }
            int bad = 0; for (int i = 0; i < n; i++) if (u[i] != v[i] && bad++ < 5) System.out.printf("DEV alturas: en %d %d da %d y no %d%n", x[i], z[i], u[i], v[i]);
            System.out.printf("DEV alturas: %d puntos, %d distintos; %.1f us por altura, sin atajos %.1f; se parecen a %d%n", n, bad, ms[0] / 1e3 / (n * 3 / 5), ms[1] / 1e3 / (n * 3 / 5), Arrays.hashCode(v));
        } catch (Exception e) { throw new RuntimeException(e); } }, net.minecraft.Util.backgroundExecutor()).join();
    }

    private static long cpu() { return ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime(); }

    private static final class Slow {
        final DensityFunction f; final int min, max, cell;

        Slow(ServerLevel l) throws ReflectiveOperationException {
            NoiseSettings n = ((NoiseBasedChunkGenerator) l.getChunkSource().getGenerator()).generatorSettings().value().noiseSettings();
            min = n.minY(); max = n.minY() + n.height(); cell = n.getCellHeight();
            NoiseRouter q = l.getChunkSource().randomState().router();
            try { q = (NoiseRouter) q.getClass().getMethod("c2me$getOriginalNoiseRouter").invoke(q); } catch (NoSuchMethodException e) { /* sin C2ME */ }
            Class<?> raw = Class.forName("com.fallencities.plan.RawCells"); Constructor<?> c = raw.getDeclaredConstructor(); c.setAccessible(true); Object cells = c.newInstance();
            Method wrap = raw.getDeclaredMethod("wrap", DensityFunction.class); wrap.setAccessible(true);
            Map<DensityFunction, DensityFunction> seen = new HashMap<>();
            f = q.finalDensity().mapAll(g -> {
                if (!(g instanceof DensityFunctions.MarkerOrMarked m)) try { return (DensityFunction) wrap.invoke(cells, g); } catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
                return switch (m.type()) { case FlatCache, Cache2D -> seen.computeIfAbsent(g, k -> new Column(m.wrapped())); default -> m.wrapped(); };
            });
        }

        double at(int x, int y, int z) { return f.compute(new DensityFunction.SinglePointContext(x, y, z)); }

        int height(int x, int z) {
            int y = Math.floorDiv(80, cell) * cell + cell; double d = at(x, y, z), up = d;
            if (d <= 0) while (d <= 0 && y > min + cell) { up = d; y -= cell; d = at(x, y, z); }
            else { do { y += cell; up = d; d = at(x, y, z); } while (d > 0 && y < max - cell); double t = d; d = up; up = t; y -= cell; }
            int[] above = {2, 3, 5, 7, 10, 14};
            for (int k = 0; k < above.length; k++) {
                int q = y + above[k] * cell; if (q >= max - cell) break;
                double e = at(x, q, z); if (e <= 0) continue;
                do { d = e; q += cell; e = at(x, q, z); } while (e > 0 && q < max - cell);
                y = q - cell; up = e; k = -1;
            }
            return d <= 0 ? y : y + (int) Math.floor(cell * d / (d - up));
        }
    }

    private static final class Column implements DensityFunction.SimpleFunction {
        final DensityFunction f; int x = Integer.MIN_VALUE, z; double v;
        Column(DensityFunction f) { this.f = f; }
        @Override public double compute(FunctionContext c) { if (c.blockX() != x || c.blockZ() != z) { v = f.compute(new SinglePointContext(c.blockX(), 0, c.blockZ())); x = c.blockX(); z = c.blockZ(); } return v; }
        @Override public double minValue() { return f.minValue(); }
        @Override public double maxValue() { return f.maxValue(); }
        @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { throw new UnsupportedOperationException(); }
    }
}
