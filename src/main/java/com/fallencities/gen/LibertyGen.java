package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.Liberty;
import com.fallencities.build.Ship;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import net.minecraft.core.Direction;

/** Isla de la Estatua de la Libertad: la isla baja hasta el fondo, con escollera alrededor. */
final class LibertyGen {
    private static void plan(Pieces q, Landmarks.Spot s) {
        q.add(0, 0, Liberty.S, Liberty.S, Liberty.GROUND, Direction.NORTH, () -> Liberty.island(s.seed, s.theme));
        int c = Liberty.C - Liberty.FC_;
        q.add(c, c, Liberty.FS, Liberty.FS, Liberty.TERRACE, Direction.NORTH, () -> Liberty.statue(s.seed, s.theme));
    }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        B.Mix rock = B.mix("stone*4,andesite*2,cobblestone*2,mossy_cobblestone,gravel");
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int[] a = s.local(x, z);
            double e = Liberty.shore(s.seed, a[0] - Liberty.C, a[1] - Liberty.C);
            int t = l.top(x, z), y = e <= 0 ? s.g : (int) Math.round(s.g - 1 - e * 1.5 + Noise.n2(s.seed, x / 3., z / 3.) * 4);
            for (int k = y; k > t; k--) if (e <= 0 || k < s.g) w.set(x, k, z, rock.at(s.seed, x, k, z));
        }
        Pieces.of(s, q -> plan(q, s)).draw(w);
    }
}
