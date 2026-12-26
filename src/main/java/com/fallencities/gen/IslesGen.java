package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.GreekGround;
import com.fallencities.build.GreekTown;
import com.fallencities.plan.Isles;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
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
            GreekGround.column(m, c[0], c[1], Math.min(-1, l.top(x, z) - s.g), (u, y, v, b) -> w.set(wx, s.g + y, wz, r == Rotation.NONE ? b : B.turn(b, r)));
        }
        Pieces.of(s, q -> { for (GreekTown.Part o : GreekTown.parts(m)) q.add(o.u(), o.v(), o.w(), o.d(), o.y(), o.turn(), o.make()); }).draw(w);
    }

    private IslesGen() {}
}
