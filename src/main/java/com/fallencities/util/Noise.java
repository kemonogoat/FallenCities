package com.fallencities.util;

/** Ruido de valor suave en 2D y 3D; suficiente para desgaste, bosques y bordes. */
public final class Noise {
    private Noise() {}

    private static double f(double t) { return t * t * (3 - 2 * t); }

    private static int fl(double v) { int i = (int) v; return v < i ? i - 1 : i; }

    /** Devuelve [0,1]. */
    public static double n2(long seed, double x, double z) {
        int xi = fl(x), zi = fl(z);
        double fx = f(x - xi), fz = f(z - zi);
        double a = Rand.at(seed, xi, zi), b = Rand.at(seed, xi + 1, zi);
        double c = Rand.at(seed, xi, zi + 1), d = Rand.at(seed, xi + 1, zi + 1);
        double p = a + (b - a) * fx, q = c + (d - c) * fx;
        return p + (q - p) * fz;
    }

    public static double n3(long seed, double x, double y, double z) {
        int yi = fl(y);
        double fy = f(y - yi);
        double a = n2(seed + yi * 7919L, x, z), b = n2(seed + (yi + 1) * 7919L, x, z);
        return a + (b - a) * fy;
    }

    /** Dos octavas. */
    public static double fbm(long seed, double x, double z) {
        return n2(seed, x, z) * 0.67 + n2(seed ^ 0x5bd1e995L, x * 2.03, z * 2.03) * 0.33;
    }
}
