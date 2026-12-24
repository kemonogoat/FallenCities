package com.fallencities.dev;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import net.minecraft.world.level.block.state.BlockState;

/** Trazador de rayos sobre una rejilla de bloques. */
final class Shot {
    interface Grid { BlockState at(int x, int y, int z); default Tex.Box[] boxes(BlockState s, int x, int y, int z) { return Tex.boxes(s); } }

    static void render(Grid g, int[] min, int[] max, double[] eye, double yaw, double pitch, double fov, int W, int H, File out) throws Exception {
        int[] px = new int[W * H];
        double cy = Math.cos(Math.toRadians(yaw)), sy = Math.sin(Math.toRadians(yaw)), cp = Math.cos(Math.toRadians(pitch)), sp = Math.sin(Math.toRadians(pitch));
        // yaw 0 = sur (+z), 90 = oeste, como en Minecraft
        double[] f = {-sy * cp, -sp, cy * cp}, r = {-cy, 0, -sy}, u = {-sy * sp, cp, cy * sp};
        double t = Math.tan(Math.toRadians(fov / 2)), as = W / (double) H;
        IntStream.range(0, H).parallel().forEach(j -> {
            double[] d = new double[3];
            for (int i = 0; i < W; i++) {
                double a = (2 * (i + .5) / W - 1) * t * as, b = (1 - 2 * (j + .5) / H) * t;
                for (int k = 0; k < 3; k++) d[k] = f[k] + r[k] * a + u[k] * b;
                double n = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
                for (int k = 0; k < 3; k++) d[k] /= n;
                px[j * W + i] = trace(g, min, max, eye, d);
            }
        });
        BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        im.setRGB(0, 0, W, H, px, 0, W);
        ImageIO.write(im, "png", out);
    }

    private static final double[] SUN = {.45, .78, -.43};

    private static int trace(Grid g, int[] min, int[] max, double[] o, double[] d) {
        double[] col = {0, 0, 0};
        double left = 1;
        double[] hit = new double[8];
        double from = 0;
        for (int pass = 0; pass < 6 && left > .04; pass++) {
            if (!march(g, min, max, o, d, from, 700, hit)) break;
            double al = hit[4], sh = hit[5];
            double[] p = {o[0] + d[0] * (hit[0] - 1e-3), o[1] + d[1] * (hit[0] - 1e-3), o[2] + d[2] * (hit[0] - 1e-3)};
            double[] s2 = new double[8];
            if (sh > .55 && al > .5 && march(g, min, max, p, SUN, 1e-3, 90, s2)) sh *= .58 + .3 * (1 - s2[4]);
            double fog = Math.min(1, hit[0] / 900);
            for (int k = 0; k < 3; k++) col[k] += left * al * (hit[1 + k] * sh * (1 - fog) + (k == 2 ? 215 : k == 1 ? 195 : 175) * fog);
            left *= 1 - al;
            from = hit[0] + 1e-3;
        }
        double sky = Math.max(0, d[1]);
        double[] sc = {170 - 60 * sky, 195 - 40 * sky, 220};
        int v = 0;
        for (int k = 0; k < 3; k++) v = v << 8 | (int) Math.max(0, Math.min(255, col[k] + left * sc[k]));
        return v;
    }

    /** hit: t, r, g, b, alfa, sombra. */
    private static boolean march(Grid g, int[] min, int[] max, double[] o, double[] d, double t0, double lim, double[] hit) {
        double tn = t0, tf = lim;
        for (int k = 0; k < 3; k++) {
            if (Math.abs(d[k]) < 1e-9) { if (o[k] < min[k] || o[k] > max[k]) return false; continue; }
            double a = (min[k] - o[k]) / d[k], b = (max[k] - o[k]) / d[k];
            tn = Math.max(tn, Math.min(a, b)); tf = Math.min(tf, Math.max(a, b));
        }
        if (tn >= tf) return false;
        double t = tn + 1e-6;
        int[] c = new int[3], st = new int[3];
        double[] nx = new double[3], dt = new double[3];
        for (int k = 0; k < 3; k++) {
            double p = o[k] + d[k] * t;
            c[k] = (int) Math.floor(p);
            st[k] = d[k] > 0 ? 1 : -1;
            dt[k] = Math.abs(d[k]) < 1e-9 ? 1e18 : Math.abs(1 / d[k]);
            nx[k] = Math.abs(d[k]) < 1e-9 ? 1e18 : ((d[k] > 0 ? c[k] + 1 : c[k]) - o[k]) / d[k];
        }
        while (t < tf) {
            BlockState s = g.at(c[0], c[1], c[2]);
            if (s != null && !s.isAir() && cell(g.boxes(s, c[0], c[1], c[2]), c, o, d, t0, hit)) return true;
            if ((s == null || s.isAir()) && (s = g.at(c[0], c[1] - 1, c[2])) != null && !s.isAir() && s.getBlock().getDescriptionId().endsWith("catwalk_stairs")) { // su pasamanos sube a la celda de encima
                c[1]--; boolean rail = cell(g.boxes(s, c[0], c[1], c[2]), c, o, d, t0, hit); c[1]++;
                if (rail) return true;
            }
            int k = nx[0] < nx[1] ? nx[0] < nx[2] ? 0 : 2 : nx[1] < nx[2] ? 1 : 2;
            t = nx[k]; nx[k] += dt[k]; c[k] += st[k];
        }
        return false;
    }

    private static boolean cell(Tex.Box[] bs, int[] c, double[] o, double[] d, double t0, double[] hit) {
        double best = 1e18;
        for (Tex.Box b : bs) {
            if (b.cross) {
                for (int q = 0; q < 2; q++) { // x=z y x=1-z
                    double den = q == 0 ? d[0] - d[2] : d[0] + d[2];
                    if (Math.abs(den) < 1e-9) continue;
                    double lx = c[0] - o[0], lz = c[2] - o[2], t = (q == 0 ? lx - lz : lx + lz + 1) / den;
                    if (t <= t0 || t >= best) continue;
                    double x = o[0] + d[0] * t - c[0], y = o[1] + d[1] * t - c[1];
                    if (x < .05 || x > .95 || y < 0 || y > 1) continue;
                    if (put(b, b.t[2] != null ? 2 : b.t[4] != null ? 4 : 3, x, 1 - y, t, .95, hit)) best = t;
                }
                continue;
            }
            double n = -1e18, f = 1e18; int ax = 0, bx = 0;
            boolean ok = true;
            for (int k = 0; k < 3; k++) {
                double lo = c[k] + b.a[k], hi = c[k] + b.b[k];
                if (Math.abs(d[k]) < 1e-9) { if (o[k] < lo || o[k] > hi) { ok = false; break; } continue; }
                double p = (lo - o[k]) / d[k], q = (hi - o[k]) / d[k];
                if (p > q) { double z = p; p = q; q = z; }
                if (p > n) { n = p; ax = k; }
                if (q < f) { f = q; bx = k; }
            }
            if (!ok || n > f) continue;
            for (int side = 0; side < 2; side++) {
                double t = side == 0 ? n : f; int k = side == 0 ? ax : bx;
                if (t <= t0 || t >= best) continue;
                boolean pos = side == 0 ? d[k] < 0 : d[k] > 0;
                int face = k == 1 ? pos ? 1 : 0 : k == 2 ? pos ? 3 : 2 : pos ? 5 : 4;
                if (b.t[face] == null) continue;
                double x = o[0] + d[0] * t - c[0], y = o[1] + d[1] * t - c[1], z = o[2] + d[2] * t - c[2];
                double uu = k == 0 ? pos ? 1 - z : z : k == 2 ? pos ? x : 1 - x : x, vv = k == 1 ? z : 1 - y;
                if (put(b, face, uu, vv, t, k == 1 ? pos ? 1 : .5 : k == 2 ? .82 : .66, hit)) { best = t; break; }
            }
        }
        return best < 1e17;
    }

    private static boolean put(Tex.Box b, int face, double u, double v, double t, double sh, double[] hit) {
        Tex.Img im = b.t[face];
        if (im == null) return false;
        int x = Math.floorMod((int) (u * im.w), im.w), y = Math.floorMod((int) (v * im.h), im.h), p = im.p[y * im.w + x], al = p >>> 24;
        if (al < 20) return false;
        int tn = b.tint[face];
        for (int k = 0; k < 3; k++) { double q = p >> (16 - 8 * k) & 255; if (tn >= 0) q = q * (tn >> (16 - 8 * k) & 255) / 255; hit[1 + k] = q; }
        hit[0] = t; hit[4] = al > 240 ? 1 : al / 255.0; hit[5] = sh;
        return true;
    }
}
