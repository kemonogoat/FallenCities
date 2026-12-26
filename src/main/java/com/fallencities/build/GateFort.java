package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Fuerte de ladrillo al pie del puente: dos pisos de casamatas alrededor de un patio y una azotea con parapeto. La capa 0 es el suelo. */
final class GateFort {
    static final int SX = 60, SZ = 40, H = 5, TOP = 10;
    private static final B.Mix BRICK = B.mix("bricks*9,granite*2,terracotta,mossy_cobblestone"), SILL = B.mix("smooth_stone*3,stone_bricks*3,cracked_stone_bricks,mossy_stone_bricks"), FLOOR = B.mix("stone_bricks*4,cracked_stone_bricks*2,mossy_stone_bricks,andesite");
    private static final int DEEP = 8;

    static Vox make(long seed) {
        Rand r = new Rand(seed);
        long s = r.next();
        Vox v = new Vox(SX, TOP + 6, SZ, 0);
        for (int z = 0; z < SZ; z++) for (int x = 0; x < SX; x++) {
            int e = Math.min(Math.min(x, SX - 1 - x), Math.min(z, SZ - 1 - z));
            if (Math.min(x, SX - 1 - x) + Math.min(z, SZ - 1 - z) < 5) continue; // esquinas achaflanadas
            boolean diag = Math.min(x, SX - 1 - x) + Math.min(z, SZ - 1 - z) < 7;
            int along = e == Math.min(z, SZ - 1 - z) ? x : z, bay = Math.floorMod(along - 4, 7);
            for (int y = 0; y <= TOP + 5; y++) v.set(x, y, z, B.AIR);
            v.set(x, 0, z, FLOOR.at(s, x, 0, z));
            if (e > DEEP) { if (Rand.at(s ^ 3, x, z) < .16) { v.set(x, 0, z, "moss_block"); if (Rand.at(s ^ 4, x, z) < .4) v.set(x, 1, z, "short_grass"); } continue; }
            v.set(x, H, z, FLOOR.at(s, x, 5, z)); v.set(x, TOP, z, FLOOR.at(s, x, 10, z));
            for (int f = 0; f < 2; f++) for (int y = 1; y < 5; y++) {
                int l = f * H + y;
                boolean wall = e < 2 || diag, pier = bay == 0 && (e < 4 || e == DEEP), arch = e == DEEP && y == 4 && (bay == 1 || bay == 6);
                if (e < 2 && bay >= 3 && bay <= 4 && (y == 2 || y == 3) && !diag) { if (e == 0) v.set(x, l, z, "iron_bars"); continue; } // troneras
                if (wall || pier || arch) v.set(x, l, z, e == 0 && y == 4 ? SILL.at(s, x, l, z) : BRICK.at(s, x, l, z));
            }
            if (e == DEEP && bay != 0) v.set(x, H + 1, z, "iron_bars");
            if (e == 0 || diag && e < 3) { v.set(x, TOP, z, SILL.at(s, x, TOP, z)); v.set(x, TOP + 1, z, BRICK.at(s, x, TOP + 1, z)); if (Math.floorMod(along, 5) < 3) v.set(x, TOP + 2, z, SILL.at(s, x, TOP + 2, z)); }
            else if (e == DEEP) v.set(x, TOP + 1, z, "stone_brick_wall");
            else if (e > 1 && Rand.at(s ^ 5, x, z) < .05) v.set(x, TOP + 1, z, "moss_carpet");
        }
        // portón en los dos costados largos y dos escaleras rectas en esquinas opuestas del patio
        for (int k = 0; k < 2; k++) for (int x = SX / 2 - 2; x <= SX / 2 + 1; x++) for (int e = 0; e <= DEEP; e++) { int z = k == 0 ? e : SZ - 1 - e; for (int y = 1; y < 5; y++) v.set(x, y, z, y == 4 && (x == SX / 2 - 2 || x == SX / 2 + 1) ? BRICK.at(s, x, y, z) : B.AIR); }
        for (int k = 0; k < 2; k++) for (int f = 0; f < 2; f++) for (int i = 0; i < H; i++) for (int o = 0; o < 2; o++) {
            int x = k == 0 ? 11 + f * 8 + i : SX - 12 - f * 8 - i, z = k == 0 ? 4 + o : SZ - 5 - o, y = f * H + 1 + i;
            v.set(x, y, z, B.f("stone_brick_stairs", k == 0 ? Direction.EAST : Direction.WEST));
            for (int c = f * H + 1; c < y; c++) v.set(x, c, z, BRICK.at(s, x, c, z));
            for (int c = y + 1; c <= y + 3; c++) v.set(x, c, z, B.AIR);
        }
        Rooms m = new Rooms(v, r.fork(1));
        for (int k = 0; k < 4; k++) m.loot(k < 2 ? 5 : SX - 6, k % 2 == 0 ? 1 : H + 1, k % 2 == 0 ? 14 : 24, r.pick("military", "survivor", "guns", "food"));
        m.spawner(6, 1, SZ / 2 + 1, Mobs.Kind.WALKERS); m.spawner(SX - 7, H + 1, SZ / 2 - 1, Mobs.Kind.WALKERS);
        for (int k = 0; k < 6; k++) { int x = r.i(12, SX - 13), z = r.i(11, SZ - 12); v.set(x, 1, z, "barrel"); } // toneles vacíos del patio
        for (int k = 0; k < 3; k++) { int x = 18 + k * 11; v.set(x, TOP + 1, 3, "polished_blackstone_slab"); v.set(x, TOP + 1, 2, "polished_blackstone"); v.set(x, TOP + 1, 4, "stripped_dark_oak_log[axis=x]"); } // cañones
        Finish.connect(v);
        return v;
    }

    private GateFort() {}
}
