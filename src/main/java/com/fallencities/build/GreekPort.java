package com.fallencities.build;

import com.fallencities.plan.Isles;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Faro, barcas, árboles, fuentes y faroles de las islas griegas. */
final class GreekPort {
    private static final int X = GreekHouse.SIDE, Z = GreekHouse.FRONT;

    /** 11 x 11: torre blanca con franjas azules, galería y linterna. Se sube por dentro. */
    static Vox lighthouse(Isles.Plot p) {
        long s = p.seed(); Rand r = new Rand(s);
        Vox v = new Vox(11 + 2 * X, 34, 11 + X + Z, 0); Rooms o = new Rooms(v, r);
        int cx = 5 + X, cz = 5 + Z;
        for (int y = 0; y <= 20; y++) for (int z = -5; z <= 5; z++) for (int x = -5; x <= 5; x++) {
            double e = Math.hypot(x, z), q = y < 2 ? 4.6 : 4.3 - y * .045;
            boolean in = e <= q - 1;
            if (e > (y == 20 ? 5.3 : q)) continue;
            v.set(cx + x, y, cz + z, y == 20 ? B.s("smooth_quartz") : in ? y % 7 == 0 ? B.s(y == 0 ? "polished_andesite" : "spruce_planks") : B.AIR : skin(s, x, y, z));
        }
        for (int y = 1; y <= 20; y++) { v.set(cx, y, cz + 2, "ladder[facing=north]"); v.set(cx, y, cz + 3, skin(s, 0, y, 3)); }
        for (int z = -5; z <= 5; z++) for (int x = -5; x <= 5; x++) { // galería y linterna
            double e = Math.hypot(x, z);
            if (e <= 5.3 && e > 4.3) v.set(cx + x, 21, cz + z, "createdeco:industrial_iron_bars|iron_bars");
            if (e <= 3.7 && e > 2.7) for (int y = 21; y < 25; y++) v.set(cx + x, y, cz + z, y == 24 ? B.s("smooth_quartz") : x == 0 && z < 0 && y < 23 || r.chance(.1) ? B.AIR : B.s("glass_pane"));
        }
        v.set(cx, 21, cz, "cut_copper"); v.set(cx, 22, cz, "redstone_lamp"); v.set(cx, 23, cz, "redstone_lamp");
        GreekChurch.dome(v, s, cx, cz, 3.9, 25, 3.4, B.s("blue_concrete")); v.set(cx, 28, cz, "smooth_quartz"); v.set(cx, 29, cz, "lightning_rod");
        for (int y = 1; y < 3; y++) for (int z = -5; z < -2; z++) v.set(cx, y, cz + z, B.AIR);
        v.door(cx, 1, cz - 4, "warped_door", Direction.NORTH, true, false); v.set(cx, 3, cz - 4, "blue_concrete");
        for (int e = -1; e <= 1; e += 2) { v.set(cx + e * 4, 5, cz, "glass_pane"); v.set(cx + e * 4, 12, cz, "glass_pane"); }
        o.loot(cx - 2, 1, cz + 1, "harbor", Direction.UP); o.loot(cx + 2, 15, cz, "greek_isles", Direction.UP); o.loot(cx + 2, 8, cz + 1, "greek_isles", Direction.UP);
        o.spawner(cx - 2, 8, cz - 1, Mobs.Kind.WALKERS);
        Finish.connect(v);
        return v;
    }

    private static net.minecraft.world.level.block.state.BlockState skin(long s, int x, int y, int z) { return y >= 8 && y < 11 || y >= 15 && y < 18 ? B.s("blue_concrete") : GreekGround.white(s, x, y, z); }

    /** Barca de pesca de 5 x 11, proa al norte. La capa g es la cota: el agua llega a la de abajo. */
    static Vox boat(long s) {
        Rand r = new Rand(s); Vox v = new Vox(5, 9, 11, 1);
        String c = r.pick("blue", "light_blue", "red", "orange", "blue"), wood = r.pick("spruce", "oak");
        int[] half = {0, 1, 1, 2, 2, 2, 2, 2, 2, 1, 1};
        for (int z = 0; z < 11; z++) for (int x = -2; x <= 2; x++) {
            int a = Math.abs(x);
            if (a > half[z]) continue;
            boolean rim = a == half[z] || z == 0 || z == 10 || a > half[Math.max(0, z - 1)];
            v.set(x + 2, 0, z, rim ? c + "_concrete" : wood + "_planks");
            if (rim) { v.set(x + 2, 1, z, "white_concrete"); if (z < 3) v.set(x + 2, 2, z, z == 0 ? c + "_concrete" : "smooth_quartz_slab"); } else v.set(x + 2, 1, z, z == 4 || z == 7 && r.chance(.7) ? wood + "_slab[type=top]" : "air");
        }
        if (r.chance(.5)) { for (int y = 1; y < 7; y++) v.set(2, y, 5, wood + "_fence"); for (int z = 6; z < 9; z++) v.set(2, 5, z, "create:white_sail[facing=up]|white_carpet"); }
        else if (r.chance(.6)) for (int z = 5; z < 8; z++) for (int x = 1; x < 4; x++) { v.set(x, 1, z, z == 5 ? "white_concrete" : "air"); if (z == 5 || x != 2) v.set(x, 2, z, z == 6 ? "glass_pane" : "white_concrete"); v.set(x, 3, z, c + "_concrete"); }
        if (r.chance(.45)) new Rooms(v, r).loot(2, 1, 9, "harbor", Direction.UP); else v.set(2, 1, 9, "cobweb");
        Finish.connect(v);
        return v;
    }

    static Vox thing(Isles.Thing t) {
        Rand r = new Rand(t.seed());
        return switch (t.what()) {
            case "tree" -> crown(r, r.i(3, 4), r.d(2.3, 3.1), .85, "oak_log", r.chance(.75) ? "oak_leaves" : "cherry_leaves");
            case "olive" -> crown(r, r.i(2, 3), r.d(2, 2.6), .65, "stripped_oak_wood", r.chance(.7) ? "azalea_leaves" : "flowering_azalea_leaves");
            case "cypress" -> cypress(r);
            case "fountain" -> fountain();
            case "lamp" -> lamp();
            case "cargo" -> cargo(r);
            default -> bollard();
        };
    }

    private static Vox crown(Rand r, int trunk, double q, double squash, String log, String leaf) {
        Vox v = new Vox(9, 12, 9, 0); long s = r.next();
        for (int y = 3; y < 12; y++) for (int z = 0; z < 9; z++) for (int x = 0; x < 9; x++) if (Math.sqrt((x - 4) * (x - 4) + (z - 4) * (z - 4) + Math.pow((y - trunk - q * squash) / squash, 2)) + (Rand.at(s, x, y, z) - .5) * .9 < q) v.set(x, y, z, leaf + "[persistent=true]");
        for (int y = 1; y <= trunk + 1; y++) v.set(4, y, 4, log);
        v.set(4, 0, 4, "rooted_dirt");
        return v;
    }

    private static Vox cypress(Rand r) {
        int h = r.i(7, 11); Vox v = new Vox(3, h + 2, 3, 0);
        for (int y = 2; y <= h; y++) for (int z = 0; z < 3; z++) for (int x = 0; x < 3; x++) if (Math.abs(x - 1) + Math.abs(z - 1) < (y < h - 2 && y > 2 ? 2 : 1)) v.set(x, y, z, "spruce_leaves[persistent=true]");
        for (int y = 1; y < h - 1; y++) v.set(1, y, 1, "spruce_log");
        v.set(1, 0, 1, "rooted_dirt");
        return v;
    }

    private static Vox fountain() {
        Vox v = new Vox(3, 5, 3, 0);
        for (int z = 0; z < 3; z++) for (int x = 0; x < 3; x++) { v.set(x, 0, z, "polished_diorite"); v.set(x, 1, z, x == 1 && z == 1 ? "quartz_pillar" : x == 1 || z == 1 ? "water_cauldron[level=" + (x + z > 2 ? 2 : 1) + "]" : "smooth_quartz_slab"); }
        v.set(1, 2, 1, "quartz_pillar"); v.set(1, 3, 1, "blue_glazed_terracotta"); v.set(1, 4, 1, "smooth_quartz_slab");
        return v;
    }

    private static Vox lamp() {
        Vox v = new Vox(1, 6, 1, 0);
        v.set(0, 1, 0, "polished_andesite"); v.set(0, 2, 0, "dark_oak_fence"); v.set(0, 3, 0, "dark_oak_fence");
        v.set(0, 4, 0, "createdeco:yellow_iron_lamp[facing=up,lit=false]|lantern");
        return v;
    }

    private static Vox cargo(Rand r) {
        Vox v = new Vox(3, 4, 3, 0);
        for (int z = 0; z < 3; z++) for (int x = 0; x < 3; x++) if (r.chance(.6)) { v.set(x, 1, z, r.pick("spruce_planks", "composter", "barrel[facing=up]", "create:cardboard_block|hay_block", "stripped_spruce_wood", "cobweb")); if (r.chance(.25)) v.set(x, 2, z, r.pick("spruce_slab", "composter", "white_carpet")); }
        v.set(1, 2, 1, B.AIR); new Rooms(v, r).loot(1, 1, 1, r.chance(.5) ? "greek_isles" : "harbor", Direction.UP);
        return v;
    }

    private static Vox bollard() { Vox v = new Vox(1, 3, 1, 0); v.set(0, 1, 0, "polished_blackstone_wall"); return v; }

    private GreekPort() {}
}
