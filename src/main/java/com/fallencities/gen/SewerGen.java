package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.Mobs;
import com.fallencities.FCConfig;
import com.fallencities.plan.City;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/** Alcantarillas bajo las calles, comunicadas en cada cruce y con bocas a la superficie. */
final class SewerGen {
    static final int DEPTH = 10;
    private static final String WALL = "stone_bricks*4,mossy_stone_bricks*3,cracked_stone_bricks*2,mud_bricks*2";

    static void run(W w, City c, long seed) {
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            short a = c.ix(x), b = c.iz(z);
            if (a == Short.MIN_VALUE || b == Short.MIN_VALUE || a < 0 && b < 0) continue;
            if (a >= 0 && b >= 0) {
                if (!c.sewerNode(a, b)) continue;
                int dx = Math.abs(x - c.centerX(a)), dz = Math.abs(z - c.centerZ(b)), f = c.nodeY(a, b) - DEPTH;
                // brazos en cruz dentro del cruce, con una sala en el centro
                boolean arm = false, wall = false;
                if (dx <= 3 && (z < c.centerZ(b) ? b > 0 && c.sewer(true, a, b - 1) : z == c.centerZ(b) || b < c.streetsZ() - 1 && c.sewer(true, a, b))) { arm = dx <= 2; wall = dx == 3; }
                if (dz <= 3 && (x < c.centerX(a) ? a > 0 && c.sewer(false, a - 1, b) : x == c.centerX(a) || a < c.streetsX() - 1 && c.sewer(false, a, b))) { arm |= dz <= 2; wall |= dz == 3; }
                boolean room = dx <= 3 && dz <= 3, ring = dx <= 4 && dz <= 4;
                if (room || arm) cell(w, x, z, f, dx <= 1 && (dz <= 1 || arm) || dz <= 1 && arm, seed, room);
                else if (ring || wall) shell(w, x, z, f, seed);
                continue;
            }
            boolean vert = a >= 0;
            int i = vert ? a : ~a, j = vert ? ~b : b;
            if (!c.sewer(vert, i, j)) continue;
            int off = vert ? x - c.centerX(i) : z - c.centerZ(j), o = Math.abs(off), u = vert ? z : x;
            if (o > 3) continue;
            int s = c.streetY(vert, i, j, u), f = s - DEPTH;
            if (o == 3) shell(w, x, z, f, seed); else cell(w, x, z, f, o <= 1, seed, false);
            // boca de alcantarilla: escalera pegada al muro
            if (off == 2 || off == 3) {
                int from = vert ? c.streetFromZ(j) : c.streetFromX(i);
                if (u == from + 9) {
                    if (off == 3) w.fill(x, f + 1, s - 1, z, B.s("stone_bricks"));
                    else { for (int y = f + 1; y < s; y++) w.set(x, y, z, vert ? "ladder[facing=west]" : "ladder[facing=north]"); w.set(x, s, z, "iron_trapdoor[half=top,facing=" + (vert ? "west" : "north") + "]"); w.set(x, s + 1, z, B.AIR); }
                } else if (Math.abs(u - from - 9) == 1 && off == 2) w.fill(x, f + 6, s - 2, z, B.s("stone_bricks"));
            }
        }
    }

    private static void shell(W w, int x, int z, int f, long seed) { for (int y = f - 1; y <= f + 5; y++) w.set(x, y, z, B.mix(WALL).at(seed, x, y, z)); }

    private static void cell(W w, int x, int z, int f, boolean channel, long seed, boolean room) {
        w.set(x, f - 2, z, "stone_bricks");
        w.set(x, f - 1, z, channel ? B.s("mud") : B.mix(WALL).at(seed, x, f - 1, z));
        w.set(x, f, z, channel ? B.s("water") : B.mix(WALL).at(seed, x, f, z));
        for (int y = f + 1; y <= f + 4; y++) w.set(x, y, z, B.AIR);
        w.set(x, f + 5, z, B.mix(WALL).at(seed, x, f + 5, z));
        double k = Rand.at(seed ^ 0x5E, x, z);
        if (channel) { if (k < .012) w.set(x, f, z, "mossy_cobblestone"); else if (k > .985) w.set(x, f + 4, z, "cobweb"); return; }
        if (k < .035) w.set(x, f + 1, z, k < .02 ? "brown_mushroom" : "moss_carpet");
        else if (k < .043) barrel(w, x, f + 1, z, "sewer", seed);
        else if (k < .047 && Rand.at(seed, z, x) < FCConfig.SPAWNERS.get()) w.set(x, f + 1, z, B.s("spawner"), Mobs.spawner(Mobs.Kind.SEWER, new Rand(Rand.hash(seed, x, z))));
        else if (k > .97) w.set(x, f + 4, z, k > .99 ? "lantern[hanging=true]" : "cobweb");
        else if (Noise.n2(seed ^ 0x3E, x / 5.0, z / 5.0) > .86) w.set(x, f + 1, z, "cobblestone_slab");
    }

    static void barrel(W w, int x, int y, int z, String table, long seed) {
        if (Rand.at(seed ^ 9, x, z) >= com.fallencities.FCConfig.LOOT.get()) return;
        CompoundTag t = new CompoundTag();
        t.putString("id", "minecraft:barrel");
        t.putString("LootTable", "fallencities:chests/" + table);
        t.putLong("LootTableSeed", Rand.hash(seed, x, z, y));
        w.set(x, y, z, B.s(Rand.at(seed ^ 1, x, z) < .5 ? "barrel[facing=up]" : "barrel[facing=north]"), t);
    }
}
