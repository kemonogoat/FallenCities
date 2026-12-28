package com.fallencities.gen;

import com.fallencities.build.Abyss;
import com.fallencities.plan.Landmarks;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;

/**
 * Tentáculos de bedrock que salen de algunos pozos sin fondo: suben desde la oscuridad, pasan por encima del brocal y se retuercen por el suelo hacia fuera,
 * gordos en la base y con la punta enroscada. Dejan libre el lado de la entrada. Todo sale de la semilla del pozo: cada chunk dibuja su trozo.
 */
public final class AbyssTentacles {
    /** Parte de los pozos que los tienen. */
    private static final double SHARE = .5;
    /** Lo más lejos del eje a lo que llega uno, contando su grosor: dentro de lo que mira gen/AbyssGen. */
    private static final double REACH = 55;

    /** ¿Los tiene ese pozo? */
    public static boolean grows(long seed) { return new Rand(seed ^ 0x7E57AC1EL).chance(SHARE); }

    /** Bolas seguidas: {x, y, z, radio}. */
    private static List<double[]> shape(Landmarks.Spot s, int min) {
        if (!grows(s.seed)) return List.of();
        Rand r = new Rand(s.seed ^ 0x7E57AC1DL);
        double cx = s.x0 + Abyss.S / 2., cz = s.z0 + Abyss.S / 2.;
        Direction f = s.front;
        double door = Math.atan2(f.getStepZ(), f.getStepX()), gap = Math.toRadians(38);
        int n = r.i(5, 8);
        List<double[]> l = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            Rand q = r.fork(k);
            // repartidos por todo menos por delante de la entrada
            double a = door + gap + (Math.PI * 2 - 2 * gap) * (k + q.d(.25, .75)) / n, turn = q.pick(-1, 1);
            double big = q.d(.75, 1), deep = Math.max(min + 6, s.g - q.d(48, 70));
            double[][] p = { // {radio desde el eje, giro, altura, grosor}
                    {q.d(5, 11), -turn * q.d(.5, .9), deep, 5.2 * big},
                    {q.d(9, 14), -turn * q.d(.25, .55), (deep + s.g) / 2 + q.d(-4, 4), 4.9 * big},
                    {q.d(11, 14), -turn * q.d(0, .25), s.g - q.d(6, 12), 4.5 * big},
                    {17, 0, s.g + q.d(6, 9), 4 * big},
                    {q.d(25, 28), turn * q.d(.02, .14), s.g + q.d(6, 10), 3.5 * big},
                    {q.d(31, 35), turn * q.d(.1, .26), s.g + 1.6, 3 * big},
                    {q.d(38, 42), turn * q.d(.02, .16), s.g + q.d(4, 9), 2.4 * big},
                    {q.d(44, 49), turn * q.d(.16, .34), s.g + 1.2, 1.8 * big},
                    {q.d(47, 51), turn * q.d(.32, .46), s.g + q.d(3, 6), 1.3},
                    {q.d(42, 46), turn * q.d(.4, .52), s.g + q.d(7, 10), .9},
            };
            for (int i = 0; i + 1 < p.length; i++) {
                double[] p0 = at(cx, cz, a, p[Math.max(0, i - 1)]), p1 = at(cx, cz, a, p[i]), p2 = at(cx, cz, a, p[i + 1]), p3 = at(cx, cz, a, p[Math.min(p.length - 1, i + 2)]);
                int steps = (int) Math.ceil(Math.sqrt((p2[0] - p1[0]) * (p2[0] - p1[0]) + (p2[1] - p1[1]) * (p2[1] - p1[1]) + (p2[2] - p1[2]) * (p2[2] - p1[2])) / .8) + 1;
                for (int j = 0; j < steps; j++) {
                    double t = j / (double) steps;
                    double[] o = new double[4];
                    for (int c = 0; c < 3; c++) o[c] = .5 * (2 * p1[c] + (p2[c] - p0[c]) * t + (2 * p0[c] - 5 * p1[c] + 4 * p2[c] - p3[c]) * t * t + (3 * p1[c] - p0[c] - 3 * p2[c] + p3[c]) * t * t * t);
                    o[3] = p1[3] + (p2[3] - p1[3]) * t;
                    // que no se meta en la rampa: bajo el brocal, siempre dentro del tubo
                    double far = Math.hypot(o[0] - cx, o[2] - cz), lim = o[1] < s.g + 3 && far < Abyss.OUT + 1 ? Abyss.R - o[3] - .3 : REACH - o[3];
                    if (far > lim) { o[0] = cx + (o[0] - cx) * lim / far; o[2] = cz + (o[2] - cz) * lim / far; }
                    l.add(o);
                }
            }
        }
        return l;
    }

    private static double[] at(double cx, double cz, double a, double[] p) { return new double[]{cx + Math.cos(a + p[1]) * p[0], p[2], cz + Math.sin(a + p[1]) * p[0], p[3]}; }

    static void run(W w, Landmarks.Spot s) {
        long seed = s.seed ^ 0x7E57AC1FL;
        for (double[] o : shape(s, w.min)) {
            double m = o[3] + 1;
            int x0 = Math.max(w.x0, (int) Math.floor(o[0] - m)), x1 = Math.min(w.x0 + 15, (int) Math.floor(o[0] + m));
            int z0 = Math.max(w.z0, (int) Math.floor(o[2] - m)), z1 = Math.min(w.z0 + 15, (int) Math.floor(o[2] + m));
            if (x0 > x1 || z0 > z1) continue;
            for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = Math.max(w.min + 1, (int) Math.floor(o[1] - m)); y <= Math.min(w.max - 1, (int) Math.floor(o[1] + m)); y++) {
                double dx = x + .5 - o[0], dy = y + .5 - o[1], dz = z + .5 - o[2], d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (d > m) continue;
                // piel rugosa, con anillos
                if (d + (Noise.n3(seed, x / 2.2, y / 2.2, z / 2.2) - .5) * Math.min(1.6, o[3] * .5) <= o[3]) w.set(x, y, z, Blocks.BEDROCK.defaultBlockState());
            }
        }
    }

    private AbyssTentacles() {}
}
