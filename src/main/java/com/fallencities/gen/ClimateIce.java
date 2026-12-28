package com.fallencities.gen;

import com.fallencities.plan.Cols;
import com.fallencities.plan.Lot;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

/** El hielo de las ciudades frías: agua helada, edificios envueltos, carámbanos y picos que brotan del suelo. */
final class ClimateIce {
    private static final BlockState PACKED = Blocks.PACKED_ICE.defaultBlockState(), BLUE = Blocks.BLUE_ICE.defaultBlockState(), ICE = Blocks.ICE.defaultBlockState(), SNOW = Blocks.SNOW_BLOCK.defaultBlockState(),
            TIP = Blocks.WHITE_STAINED_GLASS_PANE.defaultBlockState();
    private static final int N = Cols.N;
    private static final int[] SIDE = {1, -1, N, -N};

    private final ClimateGen g;
    private final W w;
    private final Cols c;
    private final ClimateField f;
    private final long seed;
    private final Set<Lot> camps;

    ClimateIce(ClimateGen g, Set<Lot> camps) { this.g = g; this.camps = camps; w = g.w; c = g.c; f = g.f; seed = g.seed; }

    void run() {
        boolean water = false;
        for (var s : w.chunk.getSections()) water |= !s.hasOnlyAir() && s.maybeHas(b -> b.is(Blocks.WATER));
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int k = c.i(x, z);
            if (f.weight[k] < .35 || c.kind[k] == Cols.NONE || c.kind[k] == Cols.TUNNEL || c.kind[k] == Cols.TUBE) continue;
            if (water) freeze(x, z, k);
            if (f.state[k] == ClimateField.OUT) { shell(x, z, k); eaves(x, z, k); }
            hang(x, z, k);
        }
        spikes();
    }

    /** Altura libre que se respeta sobre puertas, vehículos y bocas de metro. */
    private int clear(int k) { return Math.floorDiv(c.h2[k], 2) + (f.cap[k] < 1.4 ? 5 : 1); }

    /** Fuentes y estanques. Lo que caía se queda en el aire hecho hielo. */
    private void freeze(int x, int z, int k) {
        int y0 = Math.floorDiv(c.h2[k], 2);
        for (int y = y0 + 9; y > y0 - 3; y--) {
            BlockState b = w.get(x, y, z);
            if (b.getBlock() instanceof LiquidBlock && b.is(Blocks.WATER)) w.set(x, y, z, b.getFluidState().isSource() ? ICE : PACKED);
        }
    }

    /** Alguno de los edificios queda dentro de una costra de hielo. */
    private boolean frozen(Lot q) {
        LotShape s = f.shape(q);
        return s.high >= 6 && s.sx * s.sz >= 150 && !camps.contains(q) && !f.kept(q) && Rand.at(q.seed ^ 0x1CE, 5, 5) < .1;
    }

    private void shell(int x, int z, int k) {
        for (int r = 1; r <= 2; r++) for (int d : SIDE) {
            int o = k + d * r;
            Lot q = f.lot(o);
            if (q == null || f.state[o] != ClimateField.WALL && f.top[o] < q.level + 4 || !frozen(q)) continue;
            int from = clear(k), to = Math.min(f.top[o], q.level + 60);
            for (int y = Math.max(from, q.level); y <= to; y++) {
                // más gruesa abajo, con chorros verticales. El aire se mira antes: es mucho más barato que el ruido
                if (!w.get(x, y, z).isAir()) continue;
                double n = crust(x, y, z), need = (r == 1 ? .3 : .5) + .16 * (y - q.level) / Math.max(12, to - q.level);
                if (r == 2 && crust(x + Integer.signum(d % N), y, z + d / N) < need - .2) continue; // sin capa debajo, flotaría
                if (n < need) continue;
                w.set(x, y, z, n > need + .26 ? BLUE : n > need + .1 ? PACKED : ICE);
            }
            return;
        }
    }

    private double crust(int x, int y, int z) { return Noise.n2(seed ^ 0x51, x / 2.6 + z / 2.6, y / 22.) * .55 + Noise.n3(seed ^ 0x52, x / 6., y / 7., z / 6.) * .45; }

    /** Carámbanos del alero, pegados a la fachada. */
    private void eaves(int x, int z, int k) {
        for (int d : SIDE) {
            int o = k + d;
            Lot q = f.lot(o);
            if (q == null || !f.firm[o] || f.top[o] < q.level + 5 || f.top[k] > f.top[o] - 3) continue;
            boolean ice = frozen(q);
            double much = ice ? 1 : Noise.n2(seed ^ 0x61, x / 9., z / 9.), p = Rand.at(seed ^ 0x62, x, z);
            if (p > much * .75) return;
            drop(x, f.top[o], z, k, 2 + (int) (Math.pow(Rand.at(seed ^ 0x63, x, z), 2) * (ice ? 13 : 9) * (.4 + much)));
            return;
        }
    }

    /** Los que cuelgan de lo que vuela: puentes, brazos de farola, marquesinas y autopistas. */
    private void hang(int x, int z, int k) {
        double p = Rand.at(seed ^ 0x64, x, z);
        boolean deck = c.kind[k] == Cols.BRIDGE;
        if (p > (deck ? .22 : .32) || f.state[k] != ClimateField.OUT) return;
        int y0 = Math.floorDiv(c.h2[k], 2), y = deck ? y0 - 1 : y0 + 32;
        for (int low = deck ? y0 - 4 : y0 + 5; y >= low; y--) {
            if (!w.get(x, y, z).isAir()) continue;
            BlockState up = w.get(x, y + 1, z);
            if (up.isAir() || up.is(net.minecraft.tags.BlockTags.ICE) || up.is(net.minecraft.tags.BlockTags.LEAVES) || LotShape.height(up) == 0 || !up.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.DOWN, net.minecraft.world.level.block.SupportType.CENTER)) continue;
            drop(x, y, z, k, 1 + (int) (Rand.at(seed ^ 0x65, x, z) * (deck ? 6 : 3.5)));
            return;
        }
    }

    /** Un carámbano de n bloques hacia abajo desde y, sin llegar a la cabeza de quien pasa. */
    private void drop(int x, int y, int z, int k, int n) {
        int low = c.kind[k] == Cols.BRIDGE && y < Math.floorDiv(c.h2[k], 2) ? w.min : Math.floorDiv(c.h2[k], 2) + 5, free = 0;
        while (free <= n && y - free >= low && w.get(x, y - free, z).isAir()) free++;
        n = Math.min(n, free - 1);
        for (int q = 0; q < n; q++) w.set(x, y - q, z, q == n - 1 ? TIP : q < n / 2 ? PACKED : ICE);
    }

    /* ---------- picos ---------- */

    /** Racimos de picos en una rejilla fija. Cada chunk dibuja lo que le toca de los que nacen cerca. */
    private void spikes() {
        int G = 11, M = 15;
        for (int j = Math.floorDiv(w.z0 - M, G); j * G <= w.z0 + 15 + M; j++) for (int i = Math.floorDiv(w.x0 - M, G); i * G <= w.x0 + 15 + M; i++) {
            Rand r = new Rand(Rand.hash(seed ^ 0x71, i, j));
            int x = i * G + r.i(G), z = j * G + r.i(G);
            double p = r.d(), big = r.d();
            if (x < w.x0 - M || z < w.z0 - M || x > w.x0 + 15 + M || z > w.z0 + 15 + M) continue;
            int k = c.i(x, z);
            if (f.weight[k] < .6 || p > .08 + .75 * Math.max(0, Noise.n2(seed ^ 0x72, x / 46., z / 46.) - .3)) continue;
            Lot q = f.lot(k);
            byte kind = c.kind[k];
            int y;
            double L;
            if (f.state[k] == ClimateField.VOID || kind == Cols.BRIDGE || kind == Cols.NONE) continue;
            if (q != null && f.top[k] > q.level + 2) {
                if (camps.contains(q) || f.buried(q)) continue;
                int h = f.top[k] - q.level;
                if (h < 14 && big < .55 && f.cap[k] > 4) { y = q.level; L = Math.min(25, h + r.d(6, 13)); } // atraviesa la casa
                else if (f.firm[k]) { y = f.top[k]; L = r.d(4, 10); }
                else continue;
            } else {
                if (f.cap[k] < 3) continue;
                y = Math.floorDiv(c.h2[k], 2);
                int aux = c.aux[k], off = aux < 0 ? 0 : Math.abs((aux & 255) - 64);
                boolean lane = kind == Cols.LANE || kind == Cols.ROAD || kind == Cols.MEDIAN;
                if (lane && aux >= 0 && off < 4) continue; // el centro de la calle, libre
                L = lane ? r.d(4, 11) : big < .3 ? r.d(15, 25) : r.d(6, 15);
            }
            double turn = r.d(0, 2 * Math.PI), lean = r.d(.12, .5);
            spike(x, y, z, L, turn, Math.min(lean, 10 / L), r);
            for (int n = r.i(1, 4); n > 0; n--) spike(x + r.i(-2, 2), y, z + r.i(-2, 2), Math.max(3.5, L * r.d(.25, .6)), turn + r.d(1.2, 5), r.d(.25, .48), r);
        }
    }

    /** Un pico: cono inclinado de hielo con vetas azules, que atraviesa lo que encuentra salvo botín, puertas y camas. */
    private void spike(int x, int y, int z, double L, double turn, double lean, Rand r) {
        double R = Math.min(3.1, .75 + L / 9.5), dx = Math.cos(turn) * lean, dz = Math.sin(turn) * lean, vein = r.d(0, 9);
        for (int h = -1; h < L; h++) {
            double a = Math.max(.72, R * Math.pow(1 - Math.max(0, h) / L, .85)), cx = x + dx * h, cz = z + dz * h;
            for (int px = Math.max(w.x0, (int) Math.floor(cx - a)); px <= Math.min(w.x0 + 15, (int) Math.ceil(cx + a)); px++) for (int pz = Math.max(w.z0, (int) Math.floor(cz - a)); pz <= Math.min(w.z0 + 15, (int) Math.ceil(cz + a)); pz++) {
                double e = Math.hypot(px - cx, pz - cz);
                if (e > a) continue;
                int k = c.i(px, pz);
                if (f.state[k] == ClimateField.VOID || y + h < clear(k) && f.cap[k] < 1.4) continue;
                BlockState b = w.get(px, y + h, pz);
                if (b.hasBlockEntity() || b.getBlock() instanceof DoorBlock || b.getBlock() instanceof BedBlock) continue;
                double v = Math.sin(vein + (px - cx) * 1.9 + (pz - cz) * 1.3 + h * .22);
                w.set(px, y + h, pz, h < 1 && e > a - 1 ? SNOW : v > .62 || h > L - 2 ? BLUE : PACKED);
            }
        }
    }
}
