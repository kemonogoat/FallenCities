package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Rand;

/** Los edificios de parcela de Prípiat ({@code pri_*}). Nadie los bombardeó: se dejan enteros, desconchados y comidos por la maleza. */
final class PripyatBuild {
    private PripyatBuild() {}

    static Vox make(String type, int w, int d, int height, long seed, double decay, Theme th) {
        Rand r = new Rand(seed);
        Vox v = switch (type) {
            case "pri_16" -> PripyatHomes.tower(r, w, d, Math.max(3, height));
            case "pri_school" -> PripyatHalls.school(r, w, d);
            case "pri_hospital" -> PripyatHalls.hospital(r, w, d, Math.max(3, height));
            case "pri_garden" -> PripyatHalls.nursery(r, w, d);
            case "pri_police" -> PripyatHalls.police(r, w, d);
            case "pri_pool" -> PripyatPublic.pool(r, w, d);
            case "pri_cinema" -> PripyatPublic.cinema(r, w, d);
            case "pri_sign" -> PripyatPublic.sign(r, w, d);
            default -> PripyatHomes.slab(r, w, d, Math.max(2, height));
        };
        if (!type.equals("pri_sign")) Mobs.fill(v, r, Mobs.Kind.WALKERS);
        finish(v, r, decay, th);
        int top = v.g + height * PripyatHomes.H;
        switch (type) { // rótulos y escudos, a salvo de la hiedra
            case "pri_16" -> PripyatHomes.crest(v, w, d, v.g + Math.max(3, height) * PripyatHomes.H);
            case "pri_hospital" -> PripyatHalls.letters(v, r, w / 2, top, 6, "126", "red_concrete");
            case "pri_cinema" -> PripyatHalls.letters(v, r, w / 2, v.g + 11, 6, "ПРОМЕТЕЙ", "red_terracotta");
            case "pri_sign" -> PripyatPublic.signText(v, r);
            case "pri_9" -> { if (w >= 64 && Rand.at(seed, 7, 7) < .3) PripyatHalls.letters(v, r, w / 2, top, 6, "МИРНИЙ АТОМ", "red_terracotta"); }
            default -> {}
        }
        return v;
    }

    /** Sin derrumbes ni impactos: pintura desconchada, musgo y hiedra. */
    static void finish(Vox v, Rand r, double decay, Theme th) {
        Finish.last(v, r, decay, th, false, .55 + decay * .5, (.55 + decay * .5) * FCConfig.GREEN.get());
        sweep(v);
    }

    /** Quita los cristales y la hiedra que el desgaste deja en el aire. Lo demás se respeta: los peldaños solo se tocan en diagonal. */
    private static void sweep(Vox v) {
        int n = v.sx * v.sy * v.sz, layer = v.sx * v.sz, top = 0;
        boolean[] seen = new boolean[n]; int[] todo = new int[n];
        for (int k = 0; k < layer * (v.g + 1); k++) { seen[k] = true; todo[top++] = k; } // el terreno
        while (top > 0) {
            int k = todo[--top], x = k % v.sx, y = k / layer, z = k % layer / v.sx;
            for (int q = 0; q < 6; q++) {
                int a = x + (q == 0 ? 1 : q == 1 ? -1 : 0), b = y + (q == 2 ? 1 : q == 3 ? -1 : 0), c = z + (q == 4 ? 1 : q == 5 ? -1 : 0);
                if (!v.in(a, b, c)) continue;
                int o = v.i(a, b, c);
                if (!seen[o] && !air(v, a, b, c)) { seen[o] = true; todo[top++] = o; }
            }
        }
        boolean cut = false;
        for (int y = v.g + 1; y < v.sy; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) if (!seen[v.i(x, y, z)] && light(v.get(x, y, z))) { v.set(x, y, z, B.AIR); cut = true; }
        if (cut) Finish.connect(v);
    }

    private static boolean light(net.minecraft.world.level.block.state.BlockState s) { return s != null && (s.getBlock() instanceof net.minecraft.world.level.block.IronBarsBlock || s.getBlock() instanceof net.minecraft.world.level.block.VineBlock); }

    private static boolean air(Vox v, int x, int y, int z) { var s = v.get(x, y, z); return s == null || s.isAir(); }
}
