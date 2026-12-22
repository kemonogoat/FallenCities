package com.fallencities.util;

/** Azar determinista y barato (splitmix64). No es seguro entre hilos: cada uso crea el suyo. */
public final class Rand {
    private long s;

    public Rand(long seed) { s = seed; }

    public static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    public static long hash(long seed, long a, long b) {
        return mix(mix(mix(seed + 0x9e3779b97f4a7c15L) ^ (a * 0x632be59bd9b4e019L)) + b * 0x9e3779b97f4a7c15L);
    }

    public static long hash(long seed, long a, long b, long c) { return hash(hash(seed, a, b), c, 0x51ed27L); }

    /** Valor fijo en [0,1) para una posición. */
    public static double at(long seed, int x, int z) { return (hash(seed, x, z) >>> 11) * 0x1.0p-53; }

    public static double at(long seed, int x, int y, int z) { return (hash(seed, x, z, y) >>> 11) * 0x1.0p-53; }

    public long next() { s += 0x9e3779b97f4a7c15L; return mix(s); }

    public double d() { return (next() >>> 11) * 0x1.0p-53; }

    public boolean chance(double p) { return d() < p; }

    /** Entero en [0, n). */
    public int i(int n) { return n <= 1 ? 0 : (int) ((next() >>> 1) % n); }

    /** Entero en [a, b]. */
    public int i(int a, int b) { return b <= a ? a : a + i(b - a + 1); }

    public double d(double a, double b) { return a + d() * (b - a); }

    @SafeVarargs
    public final <T> T pick(T... o) { return o[i(o.length)]; }

    public <T> T pick(java.util.List<T> o) { return o.get(i(o.size())); }

    public Rand fork(long salt) { return new Rand(hash(s, salt, 7)); }
}
