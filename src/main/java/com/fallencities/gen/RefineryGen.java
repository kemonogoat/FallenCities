package com.fallencities.gen;

import com.fallencities.Blueprints;
import com.fallencities.FCConfig;
import com.fallencities.build.*;
import com.fallencities.plan.Landmarks;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Refinería de cada puerto: el modelo refinery_v3 con su lado sur hacia el agua, oxidado y con destrozos. Va detrás de la terminal de {@link Terminal},
 * en el propio plano del puerto, y allí le entra la tubería que viene del petrolero.
 */
final class RefineryGen {
    static final String MODEL = "refinery_v3";
    /** Filas del frente del modelo que se quitan: son piezas sueltas de demostración. */
    private static final int CUT = 3;
    /** Por dónde entra la tubería del puerto, desde la esquina del modelo: columna, altura y fila de la primera celda de su tubo. */
    static final int PIPE_U = 85, PIPE_Y = 7, PIPE_V = 31;
    /**
     * El tanque en que entra la tubería larga: columna de la cara de su pared que mira a poniente y fila de su centro (la de
     * {@link Landmarks#PLANT_V}), y columna del centro.
     */
    static final int INLET_U = 2, INLET_V = Landmarks.PLANT_V - Terminal.RV, INLET_C = 10;

    /** (mu, mv) = esquina del modelo en el plano del puerto. Sin el modelo instalado no hay refinería. */
    static void run(W w, Landmarks.Spot s, int mu, int mv) {
        Blueprints.Print m = Blueprints.get(MODEL);
        if (m == null) return;
        int[] a = s.world(mu, mv), b = s.world(mu + m.sx - 1, mv + m.sz - 1);
        if (Math.max(a[0], b[0]) < w.x0 || Math.min(a[0], b[0]) > w.x0 + 15 || Math.max(a[1], b[1]) < w.z0 || Math.min(a[1], b[1]) > w.z0 + 15) return;
        model(w, s, m, mu, mv);
        litter(w, s, m, mu, mv);
    }

    /** Destrozos: explosiones que han abierto depósitos y tuberías. {u, altura, v, radio}. Ninguna corta la entrada del puerto ni abre el tanque de la tubería larga. */
    private static double[][] blasts(Landmarks.Spot s, int mu, int mv) {
        Rand r = new Rand(s.seed ^ 0xB1A57L);
        double[][] o = new double[r.i(4, 7)][];
        for (int i = 0; i < o.length; i++) {
            o[i] = new double[]{mu + r.d(15, 125), r.d(1, 26), mv + r.d(25, 125), r.d(4, 7.5)};
            if (Math.hypot(o[i][0] - mu - PIPE_U, o[i][2] - mv - PIPE_V - 8) < o[i][3] + 12) o[i][3] = 0;
            if (Math.hypot(o[i][0] - mu - INLET_C, o[i][2] - mv - INLET_V) < o[i][3] + 12) o[i][3] = 0;
        }
        return o;
    }

    private static void model(W w, Landmarks.Spot s, Blueprints.Print m, int mu, int mv) {
        Blueprints.View v = m.view(s.front.getOpposite());
        int[] a = s.world(mu, mv), b = s.world(mu + m.sx - 1, mv + m.sz - 1);
        double[][] hit = blasts(s, mu, mv);
        Prints.each(w, v, Math.min(a[0], b[0]), s.g, Math.min(a[1], b[1]), (x, y, z, b0, t) -> {
            int[] q = s.local(x, z);
            int h = y - s.g;
            if (q[1] < mv + CUT) return;
            BlockState k = b0;
            if (h > 0) {
                double near = 9;
                for (double[] e : hit) if (e[3] > 0) near = Math.min(near, Math.hypot(Math.hypot(q[0] - e[0], q[1] - e[2]), h - e[1]) / e[3]);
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

    /** Barriles con botín y algún nido sobre la losa del modelo. */
    private static void litter(W w, Landmarks.Spot s, Blueprints.Print m, int mu, int mv) {
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int[] q = s.local(x, z);
            if (q[0] < mu || q[0] >= mu + m.sx || q[1] < mv + CUT || q[1] >= mv + m.sz || !w.get(x, s.g + 1, z).isAir()) continue;
            BlockState f = w.get(x, s.g, z);
            if (!f.is(Blocks.WHITE_CONCRETE) && !f.is(Blocks.SMOOTH_STONE)) continue;
            double k = Rand.at(s.seed ^ 13, x, z);
            // grupos electrógenos sueltos por la losa: motor, cuadro y aislador, apagados
            if (k > .002 && k < .0032) {
                w.set(x, s.g + 1, z, B.s(k < .0026 ? Energy.WINDING : Energy.CASING));
                if (k < .0023 && w.get(x, s.g + 2, z).isAir()) w.set(x, s.g + 2, z, B.s("powergrid:heavy_wire_connector[facing=down]|lightning_rod[facing=up]"));
            }
            if (k < .0011) w.set(x, s.g + 1, z, B.s("barrel[facing=up]"), Blueprints.loot(k < .0008 ? "industrial" : "workshop", Rand.hash(s.seed, x, z)));
            else if (k < .0016 && Rand.at(s.seed ^ 14, x, z) < FCConfig.SPAWNERS.get()) w.set(x, s.g + 1, z, B.s("spawner"), Mobs.spawner(Mobs.Kind.WALKERS, new Rand(Rand.hash(s.seed ^ 15, x, z))));
        }
    }

    private RefineryGen() {}
}
