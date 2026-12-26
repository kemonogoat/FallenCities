package com.fallencities.gen;

import com.fallencities.build.*;
import com.fallencities.plan.Prop;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Dibuja los objetos sueltos. La capa 0 es la del suelo; lo demás se apoya encima. */
final class PropArt {
    /** Cuánto sobresale el dibujo de su base. */
    static int pad(String t) { return switch (t) { case "tree" -> 5; case "pri_tree" -> 2; case "lamp" -> 3; case "busstop", "kiosk" -> 1; default -> 0; }; }

    static Vox make(Prop p, Theme th) {
        Rand r = new Rand(p.seed());
        Vox v = switch (p.type()) {
            case "car" -> Wrecks.car(r, r.chance(.12) ? 3 : 0);
            case "burnt" -> Wrecks.car(r, r.fork(5).chance(.45) ? 4 : 0); // el plano reparte más de los que deben verse quemados
            case "police" -> Wrecks.car(r, 1);
            case "ambulance" -> Wrecks.car(r, 2);
            case "bus" -> Wrecks.bus(r);
            case "truck" -> Wrecks.truck(r, r.i(3));
            case "tank" -> Wrecks.tank(r);
            case "tree" -> Homes.streetTree(r, th);
            case "lamp" -> lamp(r);
            case "barricade" -> barricade(r, Math.max(p.w(), p.d()));
            case "collapse" -> collapse(r, p.w());
            case "busstop" -> busstop(r);
            case "kiosk" -> kiosk(r);
            case "roadsign" -> roadsign(r);
            case "statue" -> Buildings.ALL.contains("statue") ? Buildings.make("statue", p.w(), p.d(), 1, p.seed(), 0, th) : new Vox(p.w(), 1, p.d(), 0);
            default -> p.type().startsWith("pri_") ? PripyatProps.make(r, p.type()) : small(r, p.type());
        };
        boolean car = v.sx == 3 && v.sz >= 6;
        if (car && th.green > .3 && r.chance(.35)) for (int k = 0; k < 5; k++) { int x = r.i(3), z = r.i(v.sz); for (int y = 4; y > 0; y--) if (v.empty(x, y, z) && v.solid(x, y - 1, z)) { v.set(x, y, z, r.pick("moss_carpet", "moss_carpet", "short_grass")); break; } }
        Finish.connect(v);
        return v.facing(p.dir());
    }

    /** Farola: basa maciza metida en el suelo, poste de muro y brazo hacia la calzada. */
    private static Vox lamp(Rand r) {
        Vox v = new Vox(7, 10, 7, 0);
        String wall = "polished_deepslate_wall";
        int h = r.chance(.2) ? r.i(2, 3) : 7;
        v.set(3, 0, 3, "polished_deepslate"); v.set(3, 1, 3, h < 7 ? "cobbled_deepslate" : "polished_deepslate");
        for (int y = 2; y <= h; y++) v.set(3, y, 3, wall);
        if (h == 7) {
            v.set(3, 7, 2, "andesite_wall"); v.set(3, 7, 1, "andesite_wall");
            boolean on = r.chance(.14);
            v.set(3, 6, 1, on ? "lantern[hanging=true]" : r.chance(.6) ? "redstone_lamp" : "air");
            if (r.chance(.12)) v.set(3, 6, 2, "chain");
        } else for (int z = 2; z >= 0; z--) v.set(3, 1, z, z == 0 ? "andesite_wall" : wall); // caída sobre la calzada
        return v;
    }

    private static Vox barricade(Rand r, int w) {
        Vox v = new Vox(w, 5, 2, 0);
        int k = r.i(3);
        for (int x = 0; x < w; x++) {
            if (r.chance(.16)) continue;
            if (k == 0) { v.set(x, 1, 0, "smooth_sandstone_stairs[facing=north]"); if (r.chance(.6)) v.set(x, 1, 1, "sandstone_wall"); if (r.chance(.35)) v.set(x, 2, 0, "createdeco:industrial_iron_bars|iron_bars"); }
            else if (k == 1) { v.set(x, 1, 0, r.pick("spruce_planks", "barrel[facing=up]", "oak_fence", "hay_block")); if (r.chance(.5)) v.set(x, 2, 0, r.pick("spruce_slab", "oak_fence", "spruce_trapdoor[open=true]")); }
            else { v.set(x, 1, x % 2, r.pick("red_concrete", "white_concrete", "orange_concrete")); if (r.chance(.4)) v.set(x, 2, x % 2, r.pick("red_carpet", "white_carpet", "redstone_torch")); }
        }
        return v;
    }

    /** Socavón en la calzada con agua y escombros. */
    private static Vox collapse(Rand r, int n) {
        Vox v = new Vox(n, 11, n, 6);
        int m = n / 2;
        for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) {
            double d = Math.hypot(x - m, z - m) + r.d(-.6, .6);
            if (d > m + .3) continue;
            int dep = (int) Math.round((m + .4 - d) * 1.3);
            for (int y = 9; y > 6 - dep; y--) v.set(x, y, z, B.AIR); // también la mediana que hubiera encima
            v.set(x, 6 - dep, z, r.pick("gravel", "coarse_dirt", "cobblestone", "cobbled_deepslate", "rooted_dirt", "mud"));
            if (dep >= 4) v.set(x, 7 - dep, z, "water");
        }
        if (r.chance(.5)) new Rooms(v, r).loot(m - 1, 4, m - 1, "trash");
        return v;
    }

    /** Marquesina sobre una plataforma de bloque entero. */
    private static Vox busstop(Rand r) {
        Vox v = new Vox(4, 6, 1, 0);
        for (int x = 0; x < 4; x++) { v.set(x, 1, 0, "polished_andesite"); v.set(x, 5, 0, "createdeco:industrial_iron_sheet_slab|smooth_stone_slab"); if (x > 0) v.set(x, 3, 0, r.chance(.6) ? "glass_pane" : "air"); }
        for (int y = 2; y < 5; y++) { v.set(0, y, 0, "polished_deepslate_wall"); v.set(3, y, 0, "polished_deepslate_wall"); }
        v.set(1, 2, 0, "another_furniture:spruce_bench|spruce_stairs[facing=south]");
        v.set(2, 2, 0, r.chance(.3) ? "cobweb" : "another_furniture:spruce_bench|spruce_stairs[facing=south]");
        return v;
    }

    private static Vox kiosk(Rand r) {
        Vox v = new Vox(3, 5, 3, 0);
        String c = r.pick("red", "green", "blue", "yellow");
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) { v.set(x, 4, z, (x + z) % 2 == 0 ? c + "_wool" : "white_wool"); if (z != 1 || x != 1) { v.set(x, 1, z, "spruce_planks"); if (x != 1 && z != 1) { v.set(x, 2, z, "spruce_fence"); v.set(x, 3, z, "spruce_fence"); } } }
        v.set(1, 1, 2, "air"); v.set(1, 2, 2, "air");
        new Rooms(v, r).loot(1, 1, 1, r.pick("food", "shop_mix", "trash"));
        return v;
    }

    private static Vox roadsign(Rand r) {
        Vox v = new Vox(1, 5, 1, 0);
        v.set(0, 1, 0, "polished_deepslate_wall"); v.set(0, 2, 0, "polished_deepslate_wall");
        v.set(0, 3, 0, r.pick("green_concrete", "yellow_concrete", "blue_concrete", "white_concrete"));
        return v;
    }

    private static Vox small(Rand r, String t) {
        Vox v = new Vox(1, 4, 1, 0);
        switch (t) {
            case "bench" -> v.set(0, 1, 0, B.f("another_furniture:oak_bench|oak_stairs", Direction.NORTH));
            case "trash" -> { if (r.chance(.45)) new Rooms(v, r).loot(0, 1, 0, "trash", Direction.UP); else v.set(0, 1, 0, r.pick("composter[level=6]", "cauldron", "create:item_vault|cauldron")); }
            case "hydrant" -> { v.set(0, 1, 0, "red_nether_brick_wall"); if (r.chance(.4)) v.set(0, 2, 0, "red_carpet"); }
            case "post" -> { v.set(0, 1, 0, "polished_deepslate_wall"); v.set(0, 2, 0, "polished_deepslate_wall"); v.set(0, 3, 0, r.pick("red_concrete", "yellow_concrete", "redstone_lamp", "blue_concrete")); }
            default -> { String m = r.pick("cobblestone", "cobblestone_slab", "stone_brick_stairs", "gravel", "andesite_slab", "bricks"); v.set(0, 1, 0, m); }
        }
        return v;
    }
}
