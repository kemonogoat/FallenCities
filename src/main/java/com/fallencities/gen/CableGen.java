package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.plan.Cable;
import com.fallencities.plan.Terrain;
import com.fallencities.util.Rand;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.levelgen.Heightmap;

/** Teleférico: pilares con transportadores de cadena de Create. Se viaja colgándose con una llave inglesa. */
final class CableGen {
    static void run(W w, Cable c, Terrain t) {
        for (int i = 0; i < c.p.length; i++) {
            int[] p = c.p[i];
            if (p[0] + 6 < w.x0 || p[0] - 6 > w.x0 + 15 || p[1] + 6 < w.z0 || p[1] - 6 > w.z0 + 15) continue;
            boolean end = i == 0 || i == c.p.length - 1;
            int x = p[0], z = p[1], g = p[2], top = p[3];
            if (end) CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.NATURE | CityGen.WATER);
            if (end) pad(w, c, x, z, g, i == 0);
            for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
                boolean core = a == 0 && b == 0, leg = !end && Math.abs(a) + Math.abs(b) == 1;
                if (core || leg) for (int y = top - (core ? 2 : 4); y > g - 12; y--) {
                    if (y <= g && W.ground(w.get(x + a, y, z + b)) && y < g - 1) break;
                    if (leg && y < top - 4 && y > g + 3) continue;
                    w.set(x + a, y, z + b, core ? "createdeco:industrial_iron_sheet_metal|iron_block" : "polished_deepslate");
                }
                for (int y = top; y <= top + 1; y++) if (!core && Math.abs(a) < 2 && Math.abs(b) < 2) w.set(x + a, y, z + b, B.AIR);
            }
            // el motor va en la base; los demás giran arrastrados por la cadena
            w.set(x, top - 1, z, i == 0 ? "fallencities:old_motor[axis=y]" : "create:shaft[axis=y]|iron_bars");
            CompoundTag n = new CompoundTag();
            n.putString("id", "create:chain_conveyor");
            ListTag l = new ListTag();
            for (int k = i - 1; k <= i + 1; k += 2) if (k >= 0 && k < c.p.length) l.add(new IntArrayTag(new int[]{c.p[k][0] - x, c.p[k][3] - top, c.p[k][1] - z}));
            n.put("Connections", l);
            w.set(x, top, z, B.s("create:chain_conveyor|iron_block"), n);
        }
    }

    /** Borra con la goma el pilar i y lo que tenga encima su andén. */
    static void pillars(RailFell.Rubber e, Cable c, int i) {
        int[] p = c.p[i];
        boolean end = i == 0 || i == c.p.length - 1;
        String[] all = {"createdeco:industrial_iron_sheet_metal|iron_block", "polished_deepslate", "create:shaft|iron_bars", "fallencities:old_motor", "create:chain_conveyor|iron_block"},
                hut = {"stone_brick_wall", "spruce_slab", "spruce_planks", "spruce_log", "glass", "campfire", "barrel"};
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) for (int y = p[3] + 1; y > p[2] - 12; y--) for (String s : all) e.set(p[0] + a, y, p[1] + b, B.s(s));
        if (end) for (int a = -5; a <= 5; a++) for (int b = -5; b <= 5; b++) for (int y = p[2] + 6; y > p[2]; y--) for (String s : hut) e.set(p[0] + a, y, p[1] + b, B.s(s));
    }

    /** Andén de salida o mirador de llegada. */
    private static void pad(W w, Cable c, int x, int z, int g, boolean base) {
        for (int a = -5; a <= 5; a++) for (int b = -5; b <= 5; b++) {
            if (Math.abs(a) == 5 && Math.abs(b) == 5) continue;
            int px = x + a, pz = z + b;
            if (!w.in(px, pz)) continue;
            int t = Math.max(g, w.chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, px, pz));
            for (int y = g + 1; y <= Math.max(t, g + 9); y++) w.set(px, y, pz, B.AIR);
            for (int y = g - 1; y > g - 14 && !W.ground(w.get(px, y, pz)); y--) w.set(px, y, pz, Math.abs(a) == 5 || Math.abs(b) == 5 || y == g - 1 ? "stone_bricks" : "stone");
            w.set(px, g, pz, B.mix("polished_andesite*4,andesite*2,cobblestone,moss_block").at(c.seed, px, g, pz));
            boolean rim = Math.max(Math.abs(a), Math.abs(b)) == 5;
            if (rim && Rand.at(c.seed, px, pz) < .8 && !(a == 0 || a == 1)) w.set(px, g + 1, pz, "stone_brick_wall");
        }
        // caseta
        for (int a = -4; a <= -2; a++) for (int b = 2; b <= 4; b++) for (int h = 1; h <= 4; h++) {
            boolean wall = a != -3 || b != 3;
            w.set(x + a, g + h, z + b, h == 4 ? "spruce_slab" : !wall ? "air" : a == -3 && b == 2 && h < 3 ? "air" : a != -3 && b != 3 ? "spruce_log" : h == 2 ? "glass" : "spruce_planks");
        }
        SewerGen.barrel(w, x - 3, g + 1, z + 3, base ? "cable" : "lookout", c.seed);
        if (!base) { SewerGen.barrel(w, x + 3, g + 1, z + 3, "military", c.seed); SewerGen.barrel(w, x + 3, g + 1, z + 2, "food", c.seed); w.set(x + 3, g + 1, z - 3, "campfire[lit=false]"); w.set(x + 2, g + 1, z - 3, "spruce_stairs[facing=west]"); }
    }
}
