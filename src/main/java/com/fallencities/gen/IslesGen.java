package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.GreekGround;
import com.fallencities.build.GreekTown;
import com.fallencities.plan.Isles;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;

/** {@link com.fallencities.Struct#GREEK_ISLES}: el suelo de {@link Isles} columna a columna y encima las casas. */
final class IslesGen {
    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        Isles m = Isles.of(s.seed);
        Rotation r = switch (s.front) { case EAST -> Rotation.CLOCKWISE_90; case SOUTH -> Rotation.CLOCKWISE_180; case WEST -> Rotation.COUNTERCLOCKWISE_90; default -> Rotation.NONE; };
        for (int x = w.x0; x < w.x0 + 16; x++) for (int z = w.z0; z < w.z0 + 16; z++) {
            int[] c = s.local(x, z);
            if (!Isles.in(c[0], c[1])) continue;
            int wx = x, wz = z;
            int bed = Math.min(-1, l.top(x, z) - s.g);
            GreekGround.column(m, c[0], c[1], bed, (u, y, v, b) -> w.set(wx, s.g + y, wz, r == Rotation.NONE ? b : B.turn(b, r)));
            weeds(w, m.seed, x, s.g + Math.max(bed, m.y(c[0], c[1])) + 1, z, s.g - 1);
        }
        Pieces.of(s, q -> { for (GreekTown.Part o : GreekTown.parts(m)) q.add(o.u(), o.v(), o.w(), o.d(), o.y(), o.turn(), o.make()); }).draw(w);
    }

    /** Algas a manchas sobre el fondo: en un sitio construido no sale la vegetación natural y se vería un cuadrado pelado. */
    private static void weeds(W w, long seed, int x, int y, int z, int sea) {
        int deep = sea - y + 1;
        double n = Noise.fbm(seed ^ 0x81, x / 26., z / 26.), q = Rand.at(seed ^ 0x82, x, z);
        if (deep < 2 || n < .5 || !w.get(x, y - 1, z).isSolid() || !w.get(x, y, z).is(Blocks.WATER) || !w.get(x, y + 1, z).is(Blocks.WATER)) return;
        if (deep > 6 && n > .6 && q < .1) {
            int h = 2 + (int) (Rand.at(seed ^ 0x83, x, z) * (deep - 4));
            for (int k = 0; k <= h; k++) { if (!w.get(x, y + k, z).is(Blocks.WATER)) return; }
            for (int k = 0; k < h; k++) w.set(x, y + k, z, B.s("kelp_plant"));
            w.set(x, y + h, z, B.s("kelp[age=25]"));
        } else if (q > .6) w.set(x, y, z, B.s("seagrass"));
    }

    private IslesGen() {}
}
