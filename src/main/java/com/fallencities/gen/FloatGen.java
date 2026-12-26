package com.fallencities.gen;

import com.fallencities.Struct;
import com.fallencities.build.*;
import com.fallencities.plan.City;
import com.fallencities.plan.Floating;
import com.fallencities.plan.Lot;
import com.fallencities.plan.Prop;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Dibuja la ciudad desconocida ({@link Floating}): los hoyos de lo que se arrancó y lo que flota encima. */
public final class FloatGen {
    /** city puede ser null. */
    static void run(W w, WorldPlan p, City city) {
        Floating f = Floating.of(p, city);
        if (f == null) return;
        w.struct = Struct.UNKNOWN_CITY;
        for (Floating.Isle i : f.isles) {
            if (i.lot != null && i.lot.x0 <= w.x0 + 15 && i.lot.x1 >= w.x0 && i.lot.z0 <= w.z0 + 15 && i.lot.z1 >= w.z0) hole(w, i, Floating.dig(city, i.lot));
            if (i.near(w.x0, w.z0, w.x0 + 15, w.z0 + 15)) blit(w, i);
        }
    }

    private static void blit(W w, Floating.Isle i) {
        Adrift a = i.art();
        Vox v = a.v;
        int ox = i.x + a.ox, oy = i.y + a.oy, oz = i.z + a.oz;
        for (int x = Math.max(w.x0, ox); x < Math.min(w.x0 + 16, ox + v.sx); x++) for (int z = Math.max(w.z0, oz); z < Math.min(w.z0 + 16, oz + v.sz); z++) for (int y = 0; y < v.sy; y++)
            if (!v.empty(x - ox, y, z - oz)) w.set(x, oy + y, z, v.get(x - ox, y, z - oz), v.tagAt(x - ox, y, z - oz));
        for (Vox.Ent e : v.ents) w.entity(ox + e.x(), oy + e.y(), oz + e.z(), e.tag());
    }

    private static final B.Mix WALL = B.mix("dirt*3,coarse_dirt*3,stone*3,rooted_dirt,cobblestone,tuff"), BED = B.mix("gravel*2,cobblestone*3,coarse_dirt*3,cobbled_deepslate*2,stone_bricks,tuff"), PILE = B.mix("light_gray_concrete*4,stone_bricks*2,cracked_stone_bricks*2,andesite");

    /** El hoyo que quedó en la parcela: un cuenco al que se baja andando, con los tocones de los pilotes que se quedaron abajo. */
    private static void hole(W w, Floating.Isle i, int most) {
        Lot l = i.lot;
        for (int x = Math.max(w.x0, l.x0); x <= Math.min(w.x0 + 15, l.x1); x++) for (int z = Math.max(w.z0, l.z0); z <= Math.min(w.z0 + 15, l.z1); z++) {
            double d = Math.min(Math.min(x - l.x0, l.x1 - x), Math.min(z - l.z0, l.z1 - z)), n = Noise.fbm(i.seed ^ 0x31, x / 7., z / 7.);
            int h = (int) Math.round(Math.max(0, Math.min(most - (1 - n) * 3, (d - 1.5) * .85 + (n - .5) * 5 * Math.min(1, d / 5))));
            double fine = Rand.at(i.seed ^ 0x32, x, z);
            for (int y = l.level + 3; y > l.level - h; y--) if (!w.get(x, y, z).isAir()) w.set(x, y, z, B.AIR);
            int y = l.level - h;
            if (h > 0) {
                w.set(x, y, z, h > most * .7 ? BED.at(i.seed, x, y, z) : WALL.at(i.seed, x, y, z));
                for (int k = 1; k < 4; k++) w.set(x, y - k, z, "stone"); // fondo macizo: ni agua ni cuevas
                if (n > .66 && fine < .1) w.set(x, y, z, fine < .06 ? "crying_obsidian" : "obsidian");
            } else if (d < 1.5 && fine < .4) w.set(x, y + 1, z, fine < .2 ? "cobblestone_slab" : "stone_brick_slab");
            int px = x - l.x0, pz = z - l.z0;
            for (int q = 0; q < 4 && h > 2; q++) if (Adrift.pile(i.seed, px - q % 2, pz - q / 2)) {
                int t = y + 1 + (int) (Rand.at(i.seed ^ 9, px - q % 2, pz - q / 2) * Math.min(5, h));
                for (int k = y; k <= t; k++) if (k < t || fine < .6) w.set(x, k, z, PILE.at(i.seed, x, k, z));
                if (q == 0) w.set(x, t + 1, z, "createdeco:industrial_iron_bars|iron_bars");
            }
        }
    }

    /** Trozo de calle con sus farolas y un coche, para plan/Floating. */
    public static Vox street(Rand r, Theme th) {
        int w = 17, l = r.i(22, 32);
        Vox s = Adrift.street(r, w, l), v = new Vox(w, 16, l, 1);
        v.paste(s, 0, 0, 0);
        for (int k = 0; k < 3; k++) {
            boolean west = k % 2 == 0;
            int z = 6 + k * (l - 12) / 2, x = west ? 1 : w - 2;
            if (v.empty(x, 1, z)) continue;
            boolean tree = r.chance(.3);
            Vox o = PropArt.make(new Prop(tree ? "tree" : "lamp", 0, 0, 1, 1, west ? Direction.EAST : Direction.WEST, 0, r.next()), th);
            for (int y = 0; y < o.sy; y++) for (int c = 0; c < o.sz; c++) for (int b = 0; b < o.sx; b++) { BlockState q = o.get(b, y, c); if (q != null && !q.isAir() && (y > 0 || b == o.sx / 2 && c == o.sz / 2)) v.set(x + b - o.sx / 2, 1 + y, z + c - o.sz / 2, q); }
        }
        v.paste(PropArt.make(new Prop(r.pick("car", "burnt", "car", "police"), 0, 0, 3, 7, Direction.SOUTH, 0, r.next()), th), w / 2 + r.pick(-5, 2), 1, l / 2 - 4);
        return v;
    }

    private FloatGen() {}
}
