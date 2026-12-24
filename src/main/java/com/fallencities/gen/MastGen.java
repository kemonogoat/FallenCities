package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.Masts;
import com.fallencities.build.Vox;
import com.fallencities.plan.Mast;
import com.fallencities.util.Rand;
import net.minecraft.world.level.block.state.BlockState;

/** Torre de comunicación: allana el recinto con taludes, lo coloca y dibuja la torre encima. */
final class MastGen {
    static void run(W w, Mast m, com.fallencities.plan.Terrain ter) {
        int sea = ter.sea;
        // cada torre ocupa mucho menos que el cuadrado de su alcance: primero lo que toca a este chunk
        boolean down = m.kind == Masts.Kind.FALLEN || m.kind == Masts.Kind.SNAPPED;
        int r = m.kind == Masts.Kind.GUYED ? 34 : 14, l = down ? m.h() + 16 : 0;
        int ax = Math.min(Math.min(m.x0 - Mast.APRON, m.x() - r), m.x() + Math.min(0, m.fx * l) - r), bx = Math.max(Math.max(m.x1 + Mast.APRON, m.x() + r), m.x() + Math.max(0, m.fx * l) + r);
        int az = Math.min(Math.min(m.z0 - Mast.APRON, m.z() - r), m.z() + Math.min(0, m.fz * l) - r), bz = Math.max(Math.max(m.z1 + Mast.APRON, m.z() + r), m.z() + Math.max(0, m.fz * l) + r);
        if (w.x0 > bx || w.x0 + 15 < ax || w.z0 > bz || w.z0 + 15 < az) return;
        Outskirts.Land p = new Outskirts.Land(w);
        int in = 0, g = m.g();
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            double d = Math.hypot(Math.max(0, Math.max(m.x0 - x, x - m.x1)), Math.max(0, Math.max(m.z0 - z, z - m.z1)));
            if (d > Mast.APRON) continue;
            if (d == 0) in++;
            level(w, p, x, z, d == 0 ? g : Math.max(g - (int) (d * .75 + Rand.at(m.seed, x, z) * .8), Math.min(g + (int) (d * .75 + Rand.at(m.seed, x, z) * .8), p.top(x, z))), d < 2, sea);
        }
        if (in > 0) {
            CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER | (in > 60 ? CityGen.NATURE : 0));
            Vox v = m.yard();
            w.blit(v, m.x0, g - v.g, m.z0, false);
        }
        Masts.draw(p, m.kind, m.x(), g, m.z(), m.h(), m.fx, m.fz, m.seed, (x, z) -> m.stay(ter, x, z));
    }

    /** Recinto llano con taludes alrededor y su volumen encima. */
    static void yard(W w, Vox v, int x0, int z0, int x1, int z1, int g, int sea, long seed) {
        Outskirts.Land p = new Outskirts.Land(w);
        int in = 0;
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            double d = Math.hypot(Math.max(0, Math.max(x0 - x, x - x1)), Math.max(0, Math.max(z0 - z, z - z1)));
            if (d > Mast.APRON) continue;
            if (d == 0) in++;
            int e = (int) (d * .75 + Rand.at(seed, x, z) * .8);
            level(w, p, x, z, d == 0 ? g : Math.max(g - e, Math.min(g + e, p.top(x, z))), d < 2, sea);
        }
        if (in == 0) return;
        CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER | (in > 60 ? CityGen.NATURE : 0));
        w.blit(v, x0, g - v.g, z0, false);
    }

    /** Deja el suelo de la columna en y conservando su piel. bare = además sin árboles encima. */
    static void level(W w, Outskirts.Land p, int x, int z, int y, boolean bare, int sea) {
        int t = p.top(x, z);
        BlockState skin = w.get(x, t, z);
        if (bare || y < t) p.clear(x, z, y + 1);
        if (y == t) return;
        if (skin.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD) && y > t) skin = B.s("grass_block");
        if (skin.is(net.minecraft.tags.BlockTags.ICE)) skin = B.s("grass_block"); // un talud de hielo quedaría en escalones
        for (int k = t; k < y; k++) w.set(x, k, z, y - k > 3 ? "stone" : "dirt");
        w.set(x, y, z, y < sea ? B.s("gravel") : skin);
        for (int k = y - 1; k > y - 4; k--) { BlockState s = w.get(x, k, z); if (s.isAir() || !s.getFluidState().isEmpty()) w.set(x, k, z, "stone"); }
        p.top[(z & 15) << 4 | x & 15] = y;
    }
}
