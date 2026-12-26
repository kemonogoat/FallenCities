package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Cueva de cristales gigantes: vigas de selenita que la cruzan de lado a lado entre bosques de puntas, con una poza y un campamento de mineros.
 * Se entra por el centro del lado norte (z = 0), a la altura de la capa g. La roca de alrededor es maciza.
 */
public final class Crystals {
    public static final int W = 98, D = 52, G = 8, H = 46;
    /** Centro de la entrada: dos casillas, DOOR y DOOR + 1. */
    public static final int DOOR = 48;
    private static final double CX = 48.5, CY = G + 9, CZ = 28;
    private static final B.Mix ROCK = B.mix("smooth_basalt*4,deepslate*3,tuff*2"), ROOF = B.mix("granite*4,terracotta*3,brown_terracotta,smooth_basalt*2"),
            PALE = B.mix("smooth_quartz"), VIOLET = B.mix("amethyst_block"), BLUE = B.mix("packed_ice");

    private final Vox v = new Vox(W, H, D, G);
    private final Rand r;
    private final long s;

    private Crystals(long seed) { r = new Rand(seed); s = r.next(); }

    public static Vox make(long seed, Theme th) { return new Crystals(seed).build(); }

    /** Menos de 1 dentro de la cueva. */
    private double in(int x, int y, int z) {
        double a = (x + .5 - CX) / 45, b = (y + .5 - CY) / (y > CY ? 26 : 13), c = (z + .5 - CZ) / 21.5;
        double w = Noise.n3(s, x / 9., y / 8., z / 9.) * .3 + Noise.n3(s ^ 3, x / 4., y / 4., z / 4.) * .1 - .2;
        return Math.pow(Math.abs(a), 2.4) + Math.pow(Math.abs(b), 2.2) + Math.pow(Math.abs(c), 2.4) + w;
    }

    private int floor(int x, int z) {
        double t = trail(x, z);
        double n = Noise.fbm(s ^ 11, x / 11., z / 11.) * 9 - 3.2, e = Math.hypot((x - CX) / 45, (z - CZ) / 21.5);
        double y = G + (n + Math.max(0, e - .6) * 16) * Math.min(1, Math.max(0, t - 2) / 5);
        double pool = Math.hypot((x - 74) / 11., (z - 30) / 8.);
        if (pool < 1.3) y = Math.min(y, G - 5 + Math.pow(pool, 2) * 5);
        return (int) Math.max(2, Math.round(y));
    }

    /** Distancia al camino: de la entrada al campamento y de punta a punta de la cueva. */
    private static double trail(double x, double z) {
        double a = z < 26 ? Math.abs(x - DOOR - .5) : 99, b = x > 14 && x < 84 ? Math.abs(z - 25 - 3 * Math.sin(x / 9)) : 99, c = Math.max(0, Math.hypot(x - 46, z - 27) - 3);
        return Math.min(a, Math.min(b, c));
    }

    private Vox build() {
        boolean[] air = new boolean[W * H * D];
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            int f = floor(x, z);
            boolean hall = z < 14 && Math.abs(x - DOOR - .5) < 2;
            for (int y = 0; y < H; y++) {
                boolean rim = x < 2 || z < (hall ? 0 : 2) || x > W - 3 || z > D - 3 || y < 2 || y > H - 3;
                air[(y * D + z) * W + x] = !rim && y > f && (in(x, y, z) < 1 || hall && y > G && y <= G + 4);
            }
        }
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) for (int y = 0; y < H; y++) {
            if (air[(y * D + z) * W + x]) { v.set(x, y, z, y <= G - 2 && Math.hypot((x - 74) / 13., (z - 30) / 10.) < 1.2 ? B.s("water") : B.AIR); continue; }
            boolean near = false; // solo una cáscara de cuatro bloques: detrás sigue la roca que haya
            for (int a = -4; a <= 4 && !near; a += 2) for (int b = -4; b <= 4 && !near; b += 2) for (int c = -4; c <= 4 && !near; c += 2) { int X = x + a, Y = y + b, Z = z + c; near = X >= 0 && Y >= 0 && Z >= 0 && X < W && Y < H && Z < D && air[(Y * D + Z) * W + X]; }
            if (near) v.set(x, y, z, (y > CY + 8 ? ROOF : ROCK).at(s ^ (long) (Noise.n3(s ^ 21, x / 3., y / 3., z / 3.) * 4), x >> 1, y >> 1, z >> 1));
        }
        for (int k = 0; k < 21; k++) giant(k);
        for (int k = 0; k < 150; k++) shard();
        skin();
        fall();
        camp();
        for (int z = 0; z < 14; z++) for (int x = DOOR; x < DOOR + 2; x++) for (int y = G; y <= G + 3; y++) if (y == G) v.set(x, y, z, "spruce_planks"); else v.set(x, y, z, B.AIR);
        for (int z = 1; z < 13; z += 4) { v.fill(DOOR - 1, G + 1, z, DOOR - 1, G + 3, z, "stripped_spruce_log"); v.fill(DOOR + 2, G + 1, z, DOOR + 2, G + 3, z, "stripped_spruce_log"); v.fill(DOOR - 1, G + 4, z, DOOR + 2, G + 4, z, "stripped_spruce_log[axis=x]"); }
        Finish.connect(v);
        return v;
    }

    /** Punto donde la roca se acaba en esa dirección desde el interior; null si no la encuentra. */
    private double[] wall(double x, double y, double z, double dx, double dy, double dz) {
        for (int k = 0; k < 90; k++) { x += dx * .7; y += dy * .7; z += dz * .7; if (!v.in((int) x, (int) y, (int) z)) return null; BlockState q = v.get((int) x, (int) y, (int) z); if (q == null || !q.isAir() && q.getFluidState().isEmpty()) return new double[]{x, y, z}; }
        return null;
    }

    /** Viga que nace en una pared, el suelo o el techo; unas llegan al otro lado y otras acaban en punta. */
    private void giant(int k) {
        for (int t = 0; t < 40; t++) {
            double x = r.d(8, W - 8), y = r.d(G + 3, G + 24), z = r.d(10, D - 8);
            if (!v.in((int) x, (int) y, (int) z) || v.get((int) x, (int) y, (int) z) != B.AIR) continue;
            double a = r.d(0, Math.PI * 2), e = r.d(.25, 1.25) * (r.chance(.5) ? 1 : -1), dx = Math.cos(a) * Math.cos(e), dy = Math.sin(e), dz = Math.sin(a) * Math.cos(e);
            double[] p = wall(x, y, z, dx, dy, dz), q = wall(x, y, z, -dx, -dy, -dz);
            if (p == null || q == null) continue;
            double len = Math.sqrt(Math.pow(p[0] - q[0], 2) + Math.pow(p[1] - q[1], 2) + Math.pow(p[2] - q[2], 2));
            if (len < 13) continue;
            boolean tip = r.chance(.4);
            double w = k < 6 ? r.d(1.8, 2.5) : r.d(.8, 1.6);
            beam(q, new double[]{-(-dx), dy, dz}, tip ? len * r.d(.55, .85) : len + 3, w, tip, k % 7 == 1 ? VIOLET : k % 7 == 4 ? BLUE : PALE, k % 3 != 2);
            return;
        }
    }

    /** Prisma de seis caras desde p hacia d. */
    private void beam(double[] p, double[] d, double len, double w, boolean tip, B.Mix m, boolean lit) {
        double ax = Math.abs(d[1]) > .9 ? 1 : 0, ay = Math.abs(d[1]) > .9 ? 0 : 1; // dos ejes perpendiculares
        double ux = ay * d[2], uy = -ax * d[2], uz = ax * d[1] - ay * d[0], l = Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= l; uy /= l; uz /= l;
        double vx = d[1] * uz - d[2] * uy, vy = d[2] * ux - d[0] * uz, vz = d[0] * uy - d[1] * ux;
        int n = (int) Math.ceil(w) + 1;
        String core = m == VIOLET ? "pearlescent_froglight" : m == BLUE ? "sea_lantern" : r.chance(.5) ? "pearlescent_froglight" : "sea_lantern";
        double x1 = p[0] + d[0] * len, y1 = p[1] + d[1] * len, z1 = p[2] + d[2] * len;
        for (int x = (int) Math.floor(Math.min(p[0], x1)) - n; x <= Math.max(p[0], x1) + n; x++) for (int y = (int) Math.floor(Math.min(p[1], y1)) - n; y <= Math.max(p[1], y1) + n; y++) for (int z = (int) Math.floor(Math.min(p[2], z1)) - n; z <= Math.max(p[2], z1) + n; z++) {
            if (x < 2 || y < 2 || z < 2 || x > W - 3 || y > H - 3 || z > D - 3) continue;
            double a = x + .5 - p[0], b = y + .5 - p[1], c = z + .5 - p[2], t = a * d[0] + b * d[1] + c * d[2];
            if (t < -2 || t > len) continue;
            double i = a * ux + b * uy + c * uz, j = a * vx + b * vy + c * vz, q = Math.max(Math.abs(j), Math.abs(i) * .866 + Math.abs(j) * .5), at = tip ? w * Math.min(1, (len - t) / (w * 2.2)) : w;
            if (q > at || trail(x, z) < 3.2 && y > G && y < G + 7) continue;
            boolean edge = Math.abs(i) * .866 + Math.abs(j) * .5 > at - .55 && Math.abs(j) < at * .5; // una arista más mate, para que se lean las caras
            v.set(x, y, z, lit && q < .75 && w > 1.2 && Rand.at(s, (int) (t / 2), 3) < .55 ? B.s(core) : m == PALE && edge ? B.s("calcite") : m.first());
        }
    }

    /** Racimo de puntas pequeñas que sale del suelo o del techo. */
    private void shard() {
        int x = r.i(4, W - 5), z = r.i(4, D - 5), y = G + 6;
        boolean up = r.chance(.7);
        if (trail(x, z) < 4 && up) return;
        while (y > 2 && y < H - 2 && !v.solid(x, y, z)) y += up ? -1 : 1;
        if (y <= 2 || y >= H - 2 || v.get(x, y, z) == null) return;
        for (int k = r.i(1, 3); k > 0; k--) {
            double a = r.d(0, Math.PI * 2), e = r.d(.5, 1.4), c = Math.cos(e);
            beam(new double[]{x + .5, y + .5, z + .5}, new double[]{Math.cos(a) * c, up ? Math.sin(e) : -Math.sin(e), Math.sin(a) * c}, r.d(3, up ? 7 : 5), r.d(.55, .95), true, r.chance(.75) ? PALE : r.chance(.6) ? VIOLET : BLUE, false);
        }
    }

    /** Drusas en las caras que dan al aire. */
    private void skin() {
        for (int x = 2; x < W - 2; x++) for (int z = 2; z < D - 2; z++) for (int y = 2; y < H - 2; y++) {
            if (v.get(x, y, z) != B.AIR || trail(x, z) < 2 && y < G + 6 || Rand.at(s ^ 31, x, y, z) > (Noise.n3(s ^ 33, x / 7., y / 7., z / 7.) > .66 ? .2 : .008)) continue;
            for (Direction d : Direction.values()) {
                if (!v.solid(x - d.getStepX(), y - d.getStepY(), z - d.getStepZ()) || v.get(x - d.getStepX(), y - d.getStepY(), z - d.getStepZ()).getLightEmission() > 0) continue;
                v.set(x, y, z, r.pick("amethyst_cluster", "amethyst_cluster", "large_amethyst_bud", "medium_amethyst_bud") + "[facing=" + d.getName() + "]");
                break;
            }
        }
    }

    /** Chorro de agua sobre la poza. */
    private void fall() {
        int x = 80, z = 24, y = G - 1;
        while (y < H - 3 && !v.solid(x, y, z)) y++;
        for (int b = G - 1; b < y; b++) v.set(x, b, z, b == y - 1 ? "water" : "water[level=8]");
    }

    private void camp() {
        Rooms m = new Rooms(v, r.fork(4));
        int y = G + 1;
        for (int x = 42; x <= 50; x++) for (int z = 24; z <= 31; z++) { v.set(x, G, z, B.mix("spruce_planks*4,calcite,gravel").at(s, x, 0, z)); v.set(x, G - 1, z, "calcite"); for (int h = y; h < y + 4; h++) v.set(x, h, z, B.AIR); }
        for (int z = 28; z <= 30; z++) { v.set(43, y, z, "orange_wool"); v.set(44, y + 1, z, "orange_wool"); v.set(45, y, z, "orange_wool"); } // tienda
        m.loot(47, y, 31, "crystal_cave"); m.loot(48, y, 31, "crystal_cave"); m.loot(50, y, 24, "crystal_cave");
        v.set(49, y, 31, "crafting_table"); v.set(42, y, 25, "lantern"); v.set(50, y, 31, "lantern"); v.set(46, y, 26, "campfire[lit=false]");
        m.spawner(50, y, 28, Mobs.Kind.WALKERS);
        for (int[] p : new int[][]{{18, 1}, {80, 0}}) { // más botín al final del camino
            int x = p[0], z = (int) Math.round(25 + 3 * Math.sin(x / 9.)), b = G + 8;
            while (b > 2 && !v.solid(x, b, z)) b--;
            m.loot(x, b + 1, z, "crystal_cave"); if (p[1] == 1) m.spawner(x + 3, b + 1, z, Mobs.Kind.WALKERS);
        }
    }
}
