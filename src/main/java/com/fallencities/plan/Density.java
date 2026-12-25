package com.fallencities.plan;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;

/**
 * La densidad del terreno preguntada punto a punto. Da exactamente lo mismo que la fórmula original, más deprisa: no repite lo que la fórmula usa varias veces
 * en un punto, guarda lo que no cambia con la altura y, cuando solo importa si hay roca o aire, acota el valor y no lo calcula entero salvo que quede en duda.
 * Un ejemplar por hilo.
 */
final class Density {
    private final DensityFunction exact;
    private final Node quick;
    /** Cuánto se afina el ruido de base al acotar: 1, sus octavas mayores; 2, entero. */
    private int level;

    /** direct: tal como viene, cuando otro mod no deja cambiarla. */
    Density(DensityFunction f, boolean direct) {
        exact = direct ? f : Bare.slim(f.mapAll(new Bare()));
        quick = node(exact);
        seen.clear();
    }

    double at(int x, int y, int z) { return exact.compute(new DensityFunction.SinglePointContext(x, y, z)); }

    /** El valor exacto o, si se sabe el signo sin llegar a calcularlo, SURE o -SURE. */
    double sign(int x, int y, int z) {
        for (level = 1; level <= 2; level++) {
            quick.at(new DensityFunction.SinglePointContext(x, y, z));
            if (quick.hi <= 0) return -SURE;
            if (quick.lo > 0) return SURE;
        }
        return at(x, y, z);
    }

    static final double SURE = 1e9;

    /** Quita las cachés por chunk, que aquí no sirven, y la erosión de ReTerraForged, y pone otras de un solo punto o columna. */
    static final class Bare implements DensityFunction.Visitor {
        private final Map<DensityFunction, DensityFunction> columns = new HashMap<>(), points = new HashMap<>();
        private final Map<DensityFunction, Boolean> flat = new IdentityHashMap<>();
        private final RawCells cells = new RawCells();

        @Override public DensityFunction apply(DensityFunction f) {
            if (f instanceof DensityFunctions.MarkerOrMarked m) return switch (m.type()) {
                case FlatCache, Cache2D -> column(m.wrapped());
                case CacheOnce -> point(m.wrapped());
                default -> m.wrapped();
            };
            if (f instanceof DensityFunctions.HolderHolder h) return point(h.function().value());
            return (f instanceof DensityFunctions.Noise || f instanceof DensityFunctions.Spline) && flat(f) ? column(f) : cells.wrap(f);
        }

        private DensityFunction column(DensityFunction f) { return f instanceof Column || f instanceof DensityFunctions.Constant ? f : columns.computeIfAbsent(f, Column::new); }

        private DensityFunction point(DensityFunction f) {
            if (f instanceof Point || f instanceof DensityFunctions.YClampedGradient) return f;
            return flat(f) ? column(f) : points.computeIfAbsent(f, Point::new);
        }

        /** ¿Se sabe que no depende de y? */
        private boolean flat(DensityFunction f) {
            Boolean b = flat.get(f);
            if (b == null) flat.put(f, b = look(f));
            return b;
        }

        private boolean look(DensityFunction f) {
            if (f instanceof Column || f instanceof DensityFunctions.Constant) return true;
            if (f instanceof Point p) return flat(p.f);
            if (f instanceof DensityFunctions.Noise n) return n.yScale() == 0;
            if (f instanceof DensityFunctions.MulOrAdd q) return flat(q.input());
            if (f instanceof DensityFunctions.Mapped q) return flat(q.input());
            if (f instanceof DensityFunctions.Clamp q) return flat(q.input());
            if (f instanceof DensityFunctions.Ap2 q) return flat(q.argument1()) && flat(q.argument2());
            if (f instanceof DensityFunctions.RangeChoice q) return flat(q.input()) && flat(q.whenInRange()) && flat(q.whenOutOfRange());
            if (!(f instanceof DensityFunctions.Spline s)) return false;
            boolean[] r = {true};
            s.spline().mapAll(c -> { r[0] &= flat(c.function().value()); return c; });
            return r[0];
        }

        /** Quita los recuerdos de lo que solo se usa una vez. */
        static DensityFunction slim(DensityFunction f) { f.mapAll(COUNT); return f.mapAll(PRUNE); }
    }

    private static final DensityFunction.Visitor COUNT = f -> f, PRUNE = f -> f;

    /** Recuerda el último valor. */
    private abstract static class Kept implements DensityFunction.SimpleFunction {
        DensityFunction f;
        private final double min, max;
        private int uses;
        private boolean pruned;
        int x = Integer.MIN_VALUE, z;
        double v;

        Kept(DensityFunction f) { this.f = f; min = f.minValue(); max = f.maxValue(); }

        @Override public DensityFunction mapAll(Visitor v) {
            if (v == COUNT) { if (uses++ == 0) f.mapAll(v); return this; }
            if (v != PRUNE) return v.apply(this);
            if (!pruned) { pruned = true; f = f.mapAll(v); }
            return uses == 1 && this instanceof Point ? f : this;
        }

        @Override public double minValue() { return min; }

        @Override public double maxValue() { return max; }

        @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { throw new UnsupportedOperationException(); }
    }

    /** El de la columna (x,z): para lo que no depende de y. */
    private static final class Column extends Kept {
        Column(DensityFunction f) { super(f); }

        @Override public double compute(FunctionContext c) {
            if (c.blockX() != x || c.blockZ() != z) { v = f.compute(new SinglePointContext(c.blockX(), 0, c.blockZ())); x = c.blockX(); z = c.blockZ(); }
            return v;
        }
    }

    private static final class Point extends Kept {
        private int y;

        Point(DensityFunction f) { super(f); }

        @Override public double compute(FunctionContext c) {
            if (c.blockX() != x || c.blockZ() != z || c.blockY() != y) { v = f.compute(c); x = c.blockX(); y = c.blockY(); z = c.blockZ(); }
            return v;
        }
    }

    /* ---------- cotas ---------- */

    /** Entre qué dos valores está seguro una función en un punto. */
    private abstract static class Node {
        double lo, hi;
        private DensityFunction.FunctionContext last;

        final void at(DensityFunction.FunctionContext c) { if (c != last) { find(c); last = c; } }

        abstract void find(DensityFunction.FunctionContext c);

        final void set(double a, double b) { if (a <= b) { lo = a; hi = b; } else { lo = b; hi = a; } }
    }

    /** Cota de lo que no hace falta mirar. Sin infinitos, que por cero no dan un número. */
    private static final double FAR = 1e30;
    /** Lo que puede desviarse el redondeo de una curva que siempre crece. */
    private static final double EPS = 1e-12;

    private interface Range { void find(Node n, DensityFunction.FunctionContext c); }

    private static Node of(Range r) { return new Node() { @Override void find(DensityFunction.FunctionContext c) { r.find(this, c); } }; }

    private final Map<DensityFunction, Node> seen = new IdentityHashMap<>();

    private Node node(DensityFunction f) {
        Node n = seen.get(f);
        if (n == null) seen.put(f, n = make(f));
        return n;
    }

    private Node make(DensityFunction f) {
        if (f instanceof Point p) {
            Node a = node(p.f);
            return a instanceof Blend b ? new Blend(b, p) : a;
        }
        if (f instanceof BlendedNoise b && b.getClass() == BlendedNoise.class) return new Blend(b);
        if (f instanceof DensityFunctions.BlendDensity b) return node(b.input()); // fuera de un chunk no hay nada con lo que mezclar
        if (f instanceof DensityFunctions.Noise n && steady(n.noise()) || f instanceof DensityFunctions.WeirdScaledSampler s && steady(s.noise())) {
            double a = f.minValue(), b = f.maxValue();
            return of((n, c) -> n.set(a, b));
        }
        if (f instanceof DensityFunctions.MulOrAdd q) {
            Node a = node(q.input()); double k = q.argument();
            if (q.specificType() == DensityFunctions.MulOrAdd.Type.ADD) return of((n, c) -> { a.at(c); n.set(a.lo + k, a.hi + k); });
            return of((n, c) -> { a.at(c); n.set(a.lo * k, a.hi * k); });
        }
        if (f instanceof DensityFunctions.Ap2 q) {
            Node a = node(q.argument1()), b = node(q.argument2());
            return switch (q.type()) {
                case ADD -> of((n, c) -> { a.at(c); b.at(c); n.set(a.lo + b.lo, a.hi + b.hi); });
                case MUL -> of((n, c) -> {
                    a.at(c); b.at(c);
                    double p = a.lo * b.lo, r = a.lo * b.hi, s = a.hi * b.lo, t = a.hi * b.hi;
                    n.set(Math.min(Math.min(p, r), Math.min(s, t)), Math.max(Math.max(p, r), Math.max(s, t)));
                });
                // el segundo solo puede bajar el resultado: si con el primero ya es aire, no hace falta
                case MIN -> of((n, c) -> { a.at(c); if (a.hi <= 0) n.set(-FAR, a.hi); else { b.at(c); n.set(Math.min(a.lo, b.lo), a.hi); } });
                case MAX -> of((n, c) -> { a.at(c); if (a.lo > 0) n.set(a.lo, FAR); else { b.at(c); n.set(a.lo, Math.max(a.hi, b.hi)); } });
            };
        }
        if (f instanceof DensityFunctions.RangeChoice q) {
            Node i = node(q.input()), a = node(q.whenInRange()), b = node(q.whenOutOfRange()); double lo = q.minInclusive(), hi = q.maxExclusive();
            return of((n, c) -> {
                i.at(c);
                if (i.lo >= lo && i.hi < hi) { a.at(c); n.set(a.lo, a.hi); }
                else if (i.hi < lo || i.lo >= hi) { b.at(c); n.set(b.lo, b.hi); }
                else { a.at(c); b.at(c); n.set(Math.min(a.lo, b.lo), Math.max(a.hi, b.hi)); }
            });
        }
        if (f instanceof DensityFunctions.Clamp q) {
            Node a = node(q.input());
            return of((n, c) -> { a.at(c); n.set(q.transform(a.lo), q.transform(a.hi)); });
        }
        if (f instanceof DensityFunctions.Mapped q) {
            Node a = node(q.input());
            if (q.type() == DensityFunctions.Mapped.Type.ABS || q.type() == DensityFunctions.Mapped.Type.SQUARE)
                return of((n, c) -> { a.at(c); double u = q.transform(a.lo), v = q.transform(a.hi); n.set(a.lo > 0 || a.hi < 0 ? Math.min(u, v) : 0, Math.max(u, v)); });
            return of((n, c) -> { a.at(c); n.set(q.transform(a.lo) - EPS, q.transform(a.hi) + EPS); });
        }
        return of((n, c) -> n.lo = n.hi = f.compute(c));
    }

    /** El máximo que declara un ruido solo es de fiar si ninguna octava resta. */
    private static boolean steady(DensityFunction.NoiseHolder h) { return h.noise() != null && h.noiseData().value().amplitudes().doubleStream().allMatch(a -> a >= 0); }

    /** El ruido de base son 40 octavas; las primeras de los dos extremos entre los que elige ya dicen casi todo. */
    private final class Blend extends Node {
        private static final int MOST = 15, LEAST = 12;
        /** Lo más que pueden sumar las que no se miran: cada una llega a 2 por su peso. */
        private static final double REST = 2.001 * (1 << LEAST) / 65536 + 1e-9;
        private final DensityFunction whole;
        private final PerlinNoise min, max;
        private final double sxz, sy, smear;

        Blend(BlendedNoise b) { whole = b; min = b.minLimitNoise; max = b.maxLimitNoise; sxz = b.xzMultiplier; sy = b.yMultiplier; smear = sy * b.smearScaleMultiplier; }

        Blend(Blend b, Point p) { whole = p; min = b.min; max = b.max; sxz = b.sxz; sy = b.sy; smear = b.smear; }

        @Override void find(DensityFunction.FunctionContext c) {
            if (level == 2) { lo = hi = whole.compute(c); return; }
            double x = c.blockX() * sxz, y = c.blockY() * sy, z = c.blockZ() * sxz, a = 0, b = 0;
            for (int j = MOST; j >= LEAST; j--) {
                double k = 1.0 / (1 << j), px = PerlinNoise.wrap(x * k), py = PerlinNoise.wrap(y * k), pz = PerlinNoise.wrap(z * k);
                ImprovedNoise n = min.getOctaveNoise(j), m = max.getOctaveNoise(j);
                if (n != null) a += n.noise(px, py, pz, smear * k, y * k) / k;
                if (m != null) b += m.noise(px, py, pz, smear * k, y * k) / k;
            }
            a /= 65536; b /= 65536;
            set(Math.min(a, b) - REST, Math.max(a, b) + REST);
        }
    }
}
