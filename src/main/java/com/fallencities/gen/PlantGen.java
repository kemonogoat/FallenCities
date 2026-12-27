package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.Vox;
import com.fallencities.plan.Plants;
import com.fallencities.plan.Road;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;

/** Central nuclear: allana el recinto con taludes tendidos, coloca los edificios que tocan el chunk y traza el camino. */
final class PlantGen {
    /** Tiempos; los leen las pruebas de src/dev. */
    static final java.util.concurrent.atomic.LongAdder NANOS = new java.util.concurrent.atomic.LongAdder(), CHUNKS = new java.util.concurrent.atomic.LongAdder();
    static final java.util.concurrent.atomic.LongAccumulator WORST = new java.util.concurrent.atomic.LongAccumulator(Math::max, 0);

    /** way = su carretera de acceso; null si no la hay, y entonces queda la vereda de siempre. */
    static void run(W w, Plants.Plant p, Road way, int sea) {
        long t0 = System.nanoTime();
        build(w, p, way, sea);
        long t = System.nanoTime() - t0;
        NANOS.add(t); CHUNKS.increment(); WORST.accumulate(t);
    }

    private static void build(W w, Plants.Plant p, Road way, int sea) {
        Outskirts.Land l = new Outskirts.Land(w);
        int in = 0;
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            double d = p.dist(x, z), e = p.flat(x, z);
            if (d > 0 && way != null && way.covers(x, z)) continue; // su carretera ya tiene la cota buena
            if (e <= p.apron()) {
                if (d == 0) in++;
                // llano junto a la valla, tendido después y libre a lo lejos, donde manda el monte
                double f = Math.max(0, e - 4), s = f * .3 + f * f * .017, wob = (Noise.n2(p.seed, x / 9., z / 9.) - .5) * 3 * Math.min(1, f / 6);
                int t = l.top(x, z), y = f == 0 ? p.g : (int) Math.round(Math.max(p.g - s + wob, Math.min(p.g + s + wob, t)));
                if (t < sea - 6 && y < sea) continue; // agua honda: se queda
                MastGen.level(w, l, x, z, y, d < 3, sea);
            }
            if (d > 1) { if (p.giant) road(w, l, p, x, z, sea); else if (way == null) lane(w, l, p, x, z, sea); }
        }
        if (in == 0) return;
        CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER | (in > 60 ? CityGen.NATURE : 0));
        for (Plants.Part q : p.parts) if (q.x0 < w.x0 + 16 && q.x1 >= w.x0 && q.z0 < w.z0 + 16 && q.z1 >= w.z0) blit(w, q.vox(), q.x0, p.g, q.z0);
    }

    /** La carretera de Prípiat a la central: asfalto roto con arcén, en desmonte o terraplén según el terreno. */
    private static void road(W w, Outskirts.Land l, Plants.Plant p, int x, int z, int sea) {
        double d = p.lane(x, z);
        if (d > 16) return;
        double h = p.road(x, z);
        int t = l.top(x, z), y = t;
        if (!soil(w.get(x, t, z))) return; // ya hay otra cosa: calle, vía o edificio
        if (!Double.isNaN(h)) {
            double s = Math.max(0, d - 5.4) * .8;
            y = (int) Math.round(Math.max(h - s, Math.min(h + s, t)));
        } else if (t < sea || !w.get(x, t + 1, z).getFluidState().isEmpty()) return;
        if (y != t) MastGen.level(w, l, x, z, y, d <= 5.4, sea);
        if (d > 5.4) return;
        double k = Rand.at(p.seed ^ 3, x, z), n = Noise.n2(p.seed ^ 4, x / 6., z / 6.);
        l.clear(x, z, y + 1);
        if (d > 4.4 || n > .82) { w.set(x, y, z, B.mix("gravel*4,coarse_dirt*3,cobbled_deepslate").at(p.seed, x, 0, z)); return; }
        w.set(x, y, z, d < .5 && Math.floorMod(x + z, 9) < 4 && k < .8 ? B.s("yellow_concrete") : B.mix("gray_concrete*10,gray_concrete_powder*3,cyan_terracotta*2,gravel").at(p.seed, x, 0, z));
    }

    private static boolean soil(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.SNOW) || s.is(BlockTags.TERRACOTTA)
            || s.is(net.minecraft.world.level.block.Blocks.GRAVEL) || s.is(net.minecraft.world.level.block.Blocks.CLAY) || s.is(net.minecraft.world.level.block.Blocks.SANDSTONE);
    }

    private static void lane(W w, Outskirts.Land l, Plants.Plant p, int x, int z, int sea) {
        double d = p.lane(x, z);
        if (d > 3.4) return;
        int y = l.top(x, z);
        BlockState s = w.get(x, y, z);
        if (y < sea || !w.get(x, y + 1, z).getFluidState().isEmpty() || !(s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.SNOW) || s.is(net.minecraft.world.level.block.Blocks.GRAVEL))) return;
        double k = Rand.at(p.seed ^ 3, x, z);
        if (k < (d - 1.5) * .45 || Noise.n2(p.seed ^ 4, x / 6., z / 6.) > .8) return;
        l.clear(x, z, y + 1);
        w.set(x, y, z, B.mix("gravel*4,coarse_dirt*3,cobbled_deepslate,gray_concrete_powder*2,dirt_path*2").at(p.seed, x, 0, z));
    }

    /** Como W.blit, pero sin reescribir el aire que ya lo es: casi todo el volumen está vacío. */
    private static void blit(W w, Vox v, int ox, int g, int oz) {
        for (int x = Math.max(w.x0, ox); x < Math.min(w.x0 + 16, ox + v.sx); x++) for (int z = Math.max(w.z0, oz); z < Math.min(w.z0 + 16, oz + v.sz); z++) for (int y = 0; y < v.sy; y++) {
            BlockState s = v.get(x - ox, y, z - oz);
            if (s == null || s.isAir() && w.get(x, g - v.g + y, z).isAir()) continue;
            w.set(x, g - v.g + y, z, s, v.tagAt(x - ox, y, z - oz));
        }
    }
}
