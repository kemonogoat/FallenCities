package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.plan.City;
import com.fallencities.plan.Cols;
import com.fallencities.plan.Lot;
import com.fallencities.plan.Overgrowth;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;

/** Lo de {@link Overgrowth} que cae en un chunk de ciudad ya dibujado: troncos, raíces y copas. */
public final class OvergrowthGen {
    /** Tiempo y chunks; los leen las pruebas de src/dev. */
    public static final java.util.concurrent.atomic.LongAdder NANOS = new java.util.concurrent.atomic.LongAdder(), CHUNKS = new java.util.concurrent.atomic.LongAdder();
    /** Las pruebas lo apagan para comparar. */
    public static volatile boolean on = true;

    private final W w;
    private final City city;
    private final Cols c;
    private final long seed;
    private final B.Mix bark, leaves;
    private final List<Lot> mouths = new ArrayList<>();
    /** Huecos de paso delante de las puertas: {x0, y0, z0, x1, y1, z1}. */
    private final List<int[]> ways = new ArrayList<>();

    private OvergrowthGen(W w, City city, Cols c, Overgrowth o) {
        this.w = w; this.city = city; this.c = c; seed = city.seed ^ 0x6A1B;
        bark = B.mix(switch (city.theme) {
            case LUSH -> "jungle_wood*5,mangrove_wood";
            case DRY -> "dark_oak_wood*3,spruce_wood";
            case COLD -> "spruce_wood*5,dark_oak_wood";
            default -> "dark_oak_wood*4,spruce_wood";
        });
        leaves = B.mix(switch (city.theme) {
            case LUSH -> "jungle_leaves[persistent=true]*4,mangrove_leaves[persistent=true]*2,azalea_leaves[persistent=true]";
            case DRY -> "acacia_leaves[persistent=true]";
            case COLD -> "spruce_leaves[persistent=true]";
            default -> "oak_leaves[persistent=true]*4,dark_oak_leaves[persistent=true]*2,azalea_leaves[persistent=true]";
        });
        for (Lot l : city.lots) if (l.type.equals("metro") && l.x1 >= w.x0 && l.x0 < w.x0 + 16 && l.z1 >= w.z0 && l.z0 < w.z0 + 16) mouths.add(l);
        net.minecraft.core.BlockPos at = o.arrival(); // donde deja /locate
        ways.add(new int[]{at.getX() - 1, at.getY() - 1, at.getZ() - 1, at.getX() + 1, at.getY() + 2, at.getZ() + 1});
        for (Lot l : city.lots) {
            if (l.empty() || l.x1 + 4 < w.x0 || l.x0 - 4 > w.x0 + 15 || l.z1 + 4 < w.z0 || l.z0 - 4 > w.z0 + 15) continue;
            for (int[] d : o.doors(l)) {
                int ex = d[0] + d[3] * d[5], ez = d[2] + d[4] * d[5], sx = d[4] != 0 ? 1 : 0, sz = 1 - sx;
                ways.add(new int[]{Math.min(d[0], ex) - sx, d[1], Math.min(d[2], ez) - sz, Math.max(d[0], ex) + sx, d[1] + 2, Math.max(d[2], ez) + sz});
            }
        }
    }

    static void run(W w, WorldPlan p, City city, Cols c) {
        if (!on) return;
        Overgrowth o = Overgrowth.of(p, city);
        if (o == null) return;
        long t = System.nanoTime();
        List<Overgrowth.Growth> l = new ArrayList<>();
        for (Overgrowth.Plot s : o.near(w.x0, w.z0)) l.add(s.growth());
        for (Overgrowth.Mother m : o.mothers(w.x0, w.z0)) l.add(m.growth());
        if (!l.isEmpty()) {
            OvergrowthGen g = new OvergrowthGen(w, city, c, o);
            // primero los troncos, que se abren paso; las hojas al final, en lo que quede libre
            for (Overgrowth.Growth q : l) for (Overgrowth.Cap a : q.trunk()) g.cap(a, true);
            for (Overgrowth.Growth q : l) for (Overgrowth.Cap a : q.wood()) g.cap(a, false);
            for (Overgrowth.Growth q : l) for (Overgrowth.Leaf a : q.leaves()) g.leaf(a);
        }
        NANOS.add(System.nanoTime() - t); CHUNKS.increment();
    }

    /** Ni las vías, ni las bocas de metro, ni las puertas se tapan. */
    private boolean keep(int x, int y, int z) {
        int k = c.i(x, z), kind = c.kind[k];
        if ((kind == Cols.RAIL || kind == Cols.TRESTLE || kind == Cols.TUNNEL || kind == Cols.BRIDGE) && y < c.h2[k] / 2 + 9) return true;
        for (int[] q : ways) if (x >= q[0] && x <= q[3] && y >= q[1] && y <= q[4] && z >= q[2] && z <= q[5]) return true;
        for (Lot l : mouths) if (l.has(x, z) && y < l.level + 7) return true;
        return false;
    }

    private void cap(Overgrowth.Cap a, boolean trunk) {
        double edge = trunk ? 2.2 : .6;
        int x0 = Math.max(w.x0, (int) Math.floor(a.x0() - edge)), x1 = Math.min(w.x0 + 15, (int) Math.floor(a.x1() + edge));
        int z0 = Math.max(w.z0, (int) Math.floor(a.z0() - edge)), z1 = Math.min(w.z0 + 15, (int) Math.floor(a.z1() + edge));
        if (x0 > x1 || z0 > z1) return;
        int y0 = Math.max(w.min + 1, (int) Math.floor(Math.min(a.ay() - a.ra(), a.by() - a.rb()) - .6)), y1 = Math.min(w.max - 1, (int) Math.ceil(Math.max(a.ay() + a.ra(), a.by() + a.rb()) + .6));
        double dx = a.bx() - a.ax(), dy = a.by() - a.ay(), dz = a.bz() - a.az(), n = Math.max(1e-6, dx * dx + dy * dy + dz * dz);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            int street = (int) Math.round(city.surf(x, z));
            for (int y = y0; y <= y1; y++) {
                double px = x + .5 - a.ax(), py = y + .5 - a.ay(), pz = z + .5 - a.az();
                double t = Math.max(0, Math.min(1, (px * dx + py * dy + pz * dz) / n));
                double ex = px - dx * t, ey = py - dy * t, ez = pz - dz * t, far = Math.sqrt(ex * ex + ey * ey + ez * ez) - a.ra() - (a.rb() - a.ra()) * t;
                if (far > edge) continue;
                // corteza acanalada: surcos a lo largo
                double skin = far + (Noise.n3(seed, x / 2.3, y / 6., z / 2.3) - .5) * Math.min(1.6, (a.ra() + a.rb()) * .45);
                if (skin <= .15) wood(x, y, z, trunk, street);
                else if (trunk && y > street + 2 && Rand.at(seed ^ 3, x, y, z) < .55) { // el piso reventado alrededor
                    BlockState s = w.get(x, y, z);
                    if (!s.isAir() && s.getFluidState().isEmpty() && !s.hasBlockEntity() && !s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES) && !keep(x, y, z)) w.set(x, y, z, B.AIR);
                }
            }
        }
    }

    private void wood(int x, int y, int z, boolean trunk, int street) {
        BlockState s = w.get(x, y, z);
        if (s.is(BlockTags.LOGS)) return;
        boolean free = s.isAir() || s.canBeReplaced() && s.getFluidState().isEmpty() || s.is(BlockTags.LEAVES) || s.is(BlockTags.DIRT) && y >= street - 1;
        if (!free && (!trunk || s.hasBlockEntity() || !s.getFluidState().isEmpty())) return;
        if (keep(x, y, z)) return;
        w.set(x, y, z, bark.at(seed, x, y, z));
        if (y > street && y + 1 < w.max && Rand.at(seed ^ 4, x, y, z) < .14 && w.get(x, y + 1, z).isAir()) w.set(x, y + 1, z, "moss_carpet");
    }

    private void leaf(Overgrowth.Leaf a) {
        int x0 = Math.max(w.x0, (int) Math.floor(a.x() - a.rx() - 1)), x1 = Math.min(w.x0 + 15, (int) Math.ceil(a.x() + a.rx() + 1));
        int z0 = Math.max(w.z0, (int) Math.floor(a.z() - a.rx() - 1)), z1 = Math.min(w.z0 + 15, (int) Math.ceil(a.z() + a.rx() + 1));
        int y0 = Math.max(w.min + 1, (int) Math.floor(a.y() - a.ry() - 1)), y1 = Math.min(w.max - 1, (int) Math.ceil(a.y() + a.ry() + 1));
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = y0; y <= y1; y++) {
            double dx = (x + .5 - a.x()) / a.rx(), dy = (y + .5 - a.y()) / a.ry(), dz = (z + .5 - a.z()) / a.rx(), d = dx * dx + dy * dy + dz * dz;
            if (dy < 0) d += dy * dy * .8; // más plana por debajo
            if (d > 1.5 || d + (Noise.n3(seed ^ 5, x / 3.1, y / 2.4, z / 3.1) - .5) * 1.3 > 1 || Rand.at(seed ^ 6, x, y, z) < .08 + d * .12) continue;
            BlockState s = w.get(x, y, z);
            if ((s.isAir() || s.canBeReplaced() && s.getFluidState().isEmpty()) && !keep(x, y, z)) w.set(x, y, z, leaves.at(seed, x, y, z));
        }
    }
}
