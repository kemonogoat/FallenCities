package com.fallencities.gen;

import com.fallencities.Blueprints;
import com.fallencities.FCConfig;
import com.fallencities.build.*;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Refinería: el modelo refinery_v3 con su lado sur hacia la entrada, oxidado y con destrozos, y alrededor oficinas, aparcamiento y subestación. */
final class RefineryGen {
    static final String MODEL = "refinery_v3";
    /** Esquina del modelo en el plano, y filas de su frente que se quitan: son piezas sueltas de demostración. */
    private static final int MU = 4, MV = 12, CUT = 3;
    /** Calle de entrada, que desemboca en la que trae el modelo (v = 20 a 29), y calle lateral del modelo. */
    private static final int GATE = 86, WIDE = 13, FRONT = MV + 8, SIDE = MU + 131;

    private static void plan(Pieces q, Landmarks.Spot s) {
        Rand r = new Rand(s.seed ^ 0x8EF1L);
        q.add(10, 5, SolarField.CTRL_W, SolarField.CTRL_D, 0, Direction.SOUTH, () -> SolarField.control(s.seed ^ 1, s.theme));
        q.add(s.W - 5 - SolarField.SUB_D, 118, SolarField.SUB_D, SolarField.SUB_W, 0, Direction.WEST, () -> SolarField.substation(s.seed ^ 2, s.theme));
        q.add(GATE + WIDE + 2, 5, SolarField.INV_W, SolarField.INV_D, 0, Direction.NORTH, () -> SolarField.cabin(s.seed ^ 3, false));
        for (int[] c : new int[][]{{44, 9, 10}, {48, 9, 11}, {56, 9, 14}, {60, 10, 10}, {GATE + 2, 7, 0}, {112, FRONT + 5, 0}, {70, FRONT + 1, 1}, {SIDE + 1, 60, 0}, {SIDE + 5, 104, 12}}) {
            long seed = r.next();
            if (r.chance(.25)) continue;
            boolean truck = c[2] < 10, along = truck && c[0] != GATE + 2 && c[0] != SIDE + 1;
            int len = truck ? 12 : 6;
            q.add(c[0], c[1], along ? len : 3, along ? 3 : len, 0, along ? Direction.EAST : r.chance(.5) ? Direction.NORTH : Direction.SOUTH, () -> truck ? Wrecks.truck(new Rand(seed), c[2]) : Wrecks.car(new Rand(seed), c[2] - 10));
        }
    }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        Blueprints.Print m = Blueprints.get(MODEL);
        if (m == null) return;
        Grounds y = new Grounds(w, s, GATE - 1, GATE + WIDE);
        y.each(() -> {
            if (y.fence()) return;
            int u = y.u, v = y.v;
            if (u >= GATE && u < GATE + WIDE && v <= FRONT) y.road(u - GATE, v, WIDE);
            else if (u >= 38 && u < 66 && v >= 7 && v < FRONT + 10 || u >= 8 && u < 66 && v >= FRONT + 2 && v < FRONT + 10) y.mix(0, u % 4 == 3 && v < 16 && y.c < .7 ? "white_concrete" : LaunchControl.ASPHALT);
            else if (u >= SIDE + 9 && u < s.W - 28 && v >= 132 && v < 138) y.mix(0, LaunchControl.ASPHALT);
            else y.wild(.4);
        });
        model(w, s, m);
        y.each(() -> litter(y));
        Pieces.of(s, q -> plan(q, s)).draw(w);
    }

    /** Destrozos: explosiones que han abierto depósitos y tuberías. {u, altura, v, radio}. */
    private static double[][] blasts(Landmarks.Spot s) {
        Rand r = new Rand(s.seed ^ 0xB1A57L);
        double[][] o = new double[r.i(4, 7)][];
        for (int i = 0; i < o.length; i++) o[i] = new double[]{MU + r.d(15, 125), r.d(1, 26), MV + r.d(25, 125), r.d(4, 7.5)};
        return o;
    }

    private static void model(W w, Landmarks.Spot s, Blueprints.Print m) {
        Blueprints.View v = m.view(s.front.getOpposite());
        int[] a = s.world(MU, MV), b = s.world(MU + m.sx - 1, MV + m.sz - 1);
        double[][] hit = blasts(s);
        Prints.each(w, v, Math.min(a[0], b[0]), s.g, Math.min(a[1], b[1]), (x, y, z, b0, t) -> {
            int[] q = s.local(x, z);
            int h = y - s.g;
            if (q[1] < MV + CUT) return;
            BlockState k = b0;
            if (h > 0) {
                double near = 9;
                for (double[] e : hit) near = Math.min(near, Math.hypot(Math.hypot(q[0] - e[0], q[1] - e[2]), h - e[1]) / e[3]);
                double wob = near < 2 ? near + (Noise.n3(s.seed ^ 7, x * .5, y * .5, z * .5) - .5) * .7 : near;
                if (wob < 1 || wob < 1.25 && Rand.at(s.seed ^ 8, x, y, z) < .35) return;
                if (wob < 1.6 && t == null && k.isSolidRender(w.level, net.minecraft.core.BlockPos.ZERO) && Rand.at(s.seed ^ 9, x, y, z) < .7) { w.set(x, y, z, B.mix("blackstone*2,black_concrete_powder,gray_concrete,cobbled_deepslate").at(s.seed, x, y, z)); return; }
            }
            if (k.is(Blocks.BARREL)) { w.set(x, y, z, k, Blueprints.loot("industrial", Rand.hash(s.seed, x, z, y))); return; }
            if ((k.is(Blocks.TORCH) || k.is(Blocks.WALL_TORCH)) && Rand.at(s.seed ^ 10, x, y, z) < .8) return;
            if (h == 0 && k.is(Blocks.WHITE_CONCRETE)) {
                double c = Noise.fbm(s.seed ^ 11, x * .11, z * .11);
                w.set(x, y, z, B.mix(c > .7 ? "coarse_dirt*3,gravel*2,grass_block*3" : c > .58 ? "smooth_stone*3,light_gray_concrete*2,gravel" : "white_concrete*5,smooth_stone,light_gray_concrete").at(s.seed, x, y, z));
                return;
            }
            if (h == 0 && k.is(Blocks.BLACK_CONCRETE)) { // calle del modelo
                w.set(x, y, z, B.mix(Noise.fbm(s.seed ^ 16, x * .13, z * .13) > .68 ? "gravel*3,coarse_dirt*2,cobbled_deepslate" : LaunchControl.ASPHALT).at(s.seed, x, y, z));
                return;
            }
            if (k.is(Blocks.SMOOTH_QUARTZ)) { // chorretones en la chapa blanca
                double c = Noise.n3(s.seed ^ 12, x * .55, y * .07, z * .55);
                if (c > .7) k = B.mix(c > .8 ? "granite,brown_terracotta,white_terracotta" : "white_terracotta*2,calcite").at(s.seed, x, y, z);
            }
            Rust.put(w, x, y, z, k, t, s.seed);
        });
    }

    /** Hierbas, barriles con botín y algún nido sobre la losa del modelo. */
    private static void litter(Grounds y) {
        Landmarks.Spot s = y.s;
        if (y.u < MU || y.u >= MU + 145 || y.v < MV + CUT || y.v >= MV + 134 || !y.w.get(y.x, s.g + 1, y.z).isAir()) return;
        BlockState f = y.w.get(y.x, s.g, y.z);
        if (f.is(Blocks.GRASS_BLOCK)) { if (y.k < .5) y.set(1, y.k < .03 ? "fern" : "short_grass"); return; }
        if (!f.is(Blocks.WHITE_CONCRETE) && !f.is(Blocks.SMOOTH_STONE)) return;
        double k = Rand.at(s.seed ^ 13, y.x, y.z);
        if (k < .0011) y.w.set(y.x, s.g + 1, y.z, B.s("barrel[facing=up]"), Blueprints.loot(k < .0008 ? "industrial" : "workshop", Rand.hash(s.seed, y.x, y.z)));
        else if (k < .0016 && Rand.at(s.seed ^ 14, y.x, y.z) < FCConfig.SPAWNERS.get()) y.w.set(y.x, s.g + 1, y.z, B.s("spawner"), Mobs.spawner(Mobs.Kind.WALKERS, new Rand(Rand.hash(s.seed ^ 15, y.x, y.z))));
        else if (!y.dry && y.c > .72 && k < .3) y.set(1, "moss_carpet");
    }

    private RefineryGen() {}
}
