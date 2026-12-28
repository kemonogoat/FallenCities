package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.plan.City;
import com.fallencities.plan.Infection;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** El sculk de {@link Infection}: pasa lo último y cubre lo que haya quedado a la vista alrededor de cada foco, del metro a lo que flota. */
final class SculkGen {
    /** Por debajo de la calle: metro y sótanos. */
    private static final int BELOW = 24;

    static void run(W w, WorldPlan p, City city) {
        if (!Infection.of(p, city)) return;
        java.util.List<int[]> near = new java.util.ArrayList<>();
        for (int[] f : Infection.foci(p, city)) if (Math.hypot(f[0] - w.x0 - 8, f[1] - w.z0 - 8) < f[2] + 24) near.add(f);
        if (near.isEmpty()) return;
        long seed = city.seed ^ 0x5C01L;
        // cuánto llega a cada columna: 1 en el foco, 0 en su borde, con el contorno mordido
        float[] power = new float[256];
        boolean any = false;
        for (int k = 0; k < 256; k++) {
            int x = w.x0 + (k & 15), z = w.z0 + (k >> 4);
            double wob = (Noise.fbm(seed, x * .06, z * .06) - .5) * .7, best = 0;
            for (int[] f : near) best = Math.max(best, 1 - Math.hypot(x - f[0], z - f[1]) / f[2] + wob);
            power[k] = (float) Math.min(1, best);
            any |= best > 0;
        }
        if (!any) return;
        long t0 = System.nanoTime();
        int y0 = Math.max(w.min + 2, (int) city.surf(w.x0 + 8, w.z0 + 8) - BELOW), top = y0;
        for (int y = y0; y < w.max - 2; y += 16) if (!w.chunk.getSection(w.chunk.getSectionIndex(y)).hasOnlyAir()) top = Math.min(w.max - 2, (y | 15) + 1);
        int n = top + 2 - y0;
        boolean[] solid = new boolean[256 * n], air = new boolean[256 * n];
        for (int y = 0; y < n; y++) {
            LevelChunkSection q = w.chunk.getSection(w.chunk.getSectionIndex(y0 + y));
            boolean empty = q.hasOnlyAir();
            for (int k = 0; k < 256; k++) {
                BlockState b = empty ? B.AIR : q.getBlockState(k & 15, y0 + y & 15, k >> 4);
                if (b.isAir()) air[y << 8 | k] = true; else solid[y << 8 | k] = b.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && !b.hasBlockEntity() && !b.is(Blocks.BEDROCK) && !b.is(Blocks.REINFORCED_DEEPSLATE);
            }
        }
        BlockState sculk = Blocks.SCULK.defaultBlockState();
        for (int y = 1; y < n - 1; y++) for (int k = 0; k < 256; k++) {
            double f = power[k];
            if (f <= 0) continue;
            int i = y << 8 | k;
            if (!solid[i] && !air[i]) continue;
            int x = w.x0 + (k & 15), wy = y0 + y, z = w.z0 + (k >> 4);
            boolean wx = (k & 15) > 0, ex = (k & 15) < 15, nz = k > 15, sz = k < 240;
            if (solid[i]) { // solo lo que se ve desde algún hueco
                // lo que da a otro chunk no se puede mirar: sobre la calle se da por visto, o quedaría una raya limpia en cada borde
                if (!(air[i + 256] || air[i - 256] || wx && air[i - 1] || ex && air[i + 1] || nz && air[i - 16] || sz && air[i + 16] || y > BELOW && !(wx && ex && nz && sz))) continue;
                if (spread(seed, x, wy, z) * .55 + f * .75 > (air[i + 256] ? .62 : .7)) w.set(x, wy, z, sculk);
                continue;
            }
            int m = 0;
            if (solid[i - 256]) m |= 1 << Direction.DOWN.ordinal();
            if (solid[i + 256]) m |= 1 << Direction.UP.ordinal();
            if (wx && solid[i - 1]) m |= 1 << Direction.WEST.ordinal();
            if (ex && solid[i + 1]) m |= 1 << Direction.EAST.ordinal();
            if (nz && solid[i - 16]) m |= 1 << Direction.NORTH.ordinal();
            if (sz && solid[i + 16]) m |= 1 << Direction.SOUTH.ordinal();
            if (m == 0) continue;
            double v = spread(seed, x, wy, z) * .55 + f * .75;
            if (v > .48 && v < .82 && Rand.at(seed + 1, x, wy, z) > .5) w.set(x, wy, z, UndercityGen.cling("sculk_vein", m));
        }
        growths(w, seed, near, power, solid, air, y0, n);
        Infection.NANOS.add(System.nanoTime() - t0); Infection.CHUNKS.increment();
    }

    private static double spread(long seed, int x, int y, int z) { return Noise.n3(seed + 2, x * .11, y * .11, z * .11); }

    /** Catalizadores en los focos; sensores muy sueltos (cada uno escucha) y algún chillador que no llama a nadie. */
    private static void growths(W w, long seed, java.util.List<int[]> near, float[] power, boolean[] solid, boolean[] air, int y0, int n) {
        for (int[] f : near) {
            Rand r = new Rand(Rand.hash(seed + 3, f[0], f[1]));
            for (int q = 0; q < 14; q++) {
                int x = f[0] + r.i(-f[2] / 3, f[2] / 3), z = f[1] + r.i(-f[2] / 3, f[2] / 3);
                if (!w.in(x, z)) continue;
                int y = bed((z - w.z0) << 4 | x - w.x0, solid, air, n);
                if (y < 0) continue;
                if (q < 4) w.set(x, y0 + y - 1, z, "sculk_catalyst");
                else if (q == 4) w.set(x, y0 + y, z, "sculk_shrieker[can_summon=false]");
                else if (q < 7) w.set(x, y0 + y, z, "sculk_sensor");
            }
        }
        Rand r = new Rand(Rand.hash(seed + 4, w.x0, w.z0));
        int k = r.i(256);
        if (power[k] > .25 && r.chance(.2)) { int y = bed(k, solid, air, n); if (y >= 0) w.set(w.x0 + (k & 15), y0 + y, w.z0 + (k >> 4), "sculk_sensor"); }
    }

    /** La capa de aire más baja de la columna con suelo macizo debajo, de la calle hacia arriba; -1 si no la hay. */
    private static int bed(int k, boolean[] solid, boolean[] air, int n) {
        for (int y = BELOW - 4; y < n - 1; y++) if (air[y << 8 | k] && solid[y - 1 << 8 | k]) return y;
        return -1;
    }

    private SculkGen() {}
}
