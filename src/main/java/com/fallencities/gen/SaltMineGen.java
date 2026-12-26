package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.SaltMine;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** {@link com.fallencities.Struct#SALT_MINE}: la mina en una sola pieza muy abajo, el resto del pozo y el castillete. */
final class SaltMineGen {
    /** Del suelo de la capilla al terreno más bajo de encima: 28 de sala y 18 o más de roca. */
    private static final int ROOF = 47;

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        if (s.x0 > w.x0 + 15 || s.x0 + s.sizeX() <= w.x0 || s.z0 > w.z0 + 15 || s.z0 + s.sizeZ() <= w.z0) return;
        CityGen.SKIP.set(CityGen.SKIP.get() | BunkerGen.DEEP);
        Pieces q = Pieces.of(s, a -> {
            int low = s.g;
            for (int x = s.x0 - 16; x <= s.x0 + s.sizeX() + 16; x += 16) for (int z = s.z0 - 16; z <= s.z0 + s.sizeZ() + 16; z += 16) low = Math.min(low, p.t.near(x, z));
            int rise = Math.min(s.g - low + ROOF, s.g + 64 - SaltMine.G - 6), at = (SaltMine.SIDE - SaltMine.SHAFT) / 2 + 1, top = SaltMine.SY - SaltMine.G, hut = (SaltMine.SIDE - SaltMine.HEAD) / 2 + 1;
            a.add(0, 0, SaltMine.SIDE, SaltMine.SIDE, -rise, Direction.NORTH, () -> SaltMine.below(s.seed, rise));
            if (rise >= top) a.add(at, at, SaltMine.SHAFT, SaltMine.SHAFT, top - rise, Direction.NORTH, () -> SaltMine.shaft(s.seed, rise));
            a.add(hut, hut, SaltMine.HEAD, SaltMine.HEAD, 0, Direction.NORTH, () -> SaltMine.head(s.seed, rise));
        });
        if (Math.abs(w.x0 + 8 - s.x) < 30 && Math.abs(w.z0 + 8 - s.z) < 30) for (int x = w.x0; x < w.x0 + 16; x++) for (int z = w.z0; z < w.z0 + 16; z++) land(w, s, l, x, z);
        q.draw(w);
    }

    /** Allana el patio del castillete y la casa del torno, y lo une con el terreno en pocos bloques. */
    private static void land(W w, Landmarks.Spot s, Outskirts.Land l, int x, int z) {
        int[] a = s.local(x, z);
        int u = a[0] - 60, v = a[1] - 60;
        double yard = Math.hypot(Math.max(0, Math.abs(u) - 7), Math.max(0, Math.abs(v) - 7)), hut = Math.hypot(Math.max(0, Math.abs(u) - 6), Math.max(0, v > 0 ? v - 13 : -v)), d = Math.min(yard, hut);
        if (d > 7) return;
        int t = l.top(x, z), y = d < 1.5 ? s.g : (int) Math.round(Math.max(s.g - (d - 1) * 1.3, Math.min(s.g + (d - 1) * 1.3, t)));
        if (d < 1.5 || y < t) l.clear(x, z, y + 1);
        if (y == t) return;
        BlockState skin = w.get(x, t, z);
        if (!skin.getFluidState().isEmpty()) skin = B.s("grass_block");
        boolean soil = skin.is(net.minecraft.tags.BlockTags.DIRT);
        for (int k = t; k < y; k++) w.set(x, k, z, soil && y - k <= 3 ? "dirt" : "stone");
        w.set(x, y, z, skin);
        l.top[(z & 15) << 4 | x & 15] = y;
    }

    private SaltMineGen() {}
}
