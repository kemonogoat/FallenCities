package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Vehículos abandonados y aeronaves estrelladas. Capa g = suelo (sin definir); el vehículo empieza en g+1. */
public final class Wrecks {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;

    private Wrecks() {}

    /** bloque, escalera, losa, alfombra del techo. */
    private static final String[][] PAINT = {
            {"red_concrete", "red_nether_brick", "red_carpet"}, {"white_concrete", "smooth_quartz", "white_carpet"}, {"light_gray_concrete", "polished_andesite", "light_gray_carpet"},
            {"gray_concrete", "polished_deepslate", "gray_carpet"}, {"black_concrete", "polished_blackstone", "black_carpet"}, {"cyan_terracotta", "warped", "cyan_carpet"},
            {"yellow_concrete", "smooth_sandstone", "yellow_carpet"}, {"blue_concrete", "dark_prismarine", "blue_carpet"}, {"green_concrete", "waxed_oxidized_cut_copper", "green_carpet"},
            {"waxed_exposed_copper", "waxed_exposed_cut_copper", "brown_carpet"}, {"orange_terracotta", "waxed_cut_copper", "orange_carpet"}, {"waxed_weathered_copper", "waxed_weathered_cut_copper", "brown_carpet"}};

    /** Coche de 3x6 mirando al norte. kind: 0 normal, 1 policía, 2 ambulancia, 3 taxi, 4 quemado. */
    public static Vox car(Rand r, int kind) {
        Vox v = new Vox(3, 5, 6, 0);
        String[] p = switch (kind) {
            case 1 -> new String[]{"black_concrete", "polished_blackstone", "white_carpet"};
            case 2 -> PAINT[1];
            case 3 -> PAINT[6];
            case 4 -> new String[]{"cobbled_deepslate", "cobbled_deepslate", "black_carpet"};
            default -> PAINT[r.i(PAINT.length)];
        };
        String glass = kind == 4 ? "air" : "gray_stained_glass";
        v.fill(0, 1, 1, 2, 1, 4, p[0]);
        for (int x = 0; x < 3; x++) {
            v.set(x, 1, 0, p[1] + "_stairs[facing=south]");
            v.set(x, 1, 5, p[1] + "_stairs[facing=north]");
            v.set(x, 2, 1, p[1] + "_slab");
        }
        for (int x = 0; x <= 2; x += 2) {
            v.set(x, 1, 1, r.chance(.8) ? "black_wool" : "air");
            v.set(x, 1, 4, r.chance(.8) ? "black_wool" : "air");
        }
        for (int z = 2; z <= 4; z++) for (int x = 0; x < 3; x++) {
            if (x == 1 && z == 3) { v.set(x, 2, z, "create:black_seat|air"); continue; }
            v.set(x, 2, z, r.chance(.22) ? B.AIR : z == 2 || x != 1 ? B.s(glass) : B.s(p[0]));
        }
        for (int z = 2; z <= 4; z++) for (int x = 0; x < 3; x++) if (!v.empty(x, 2, z) || x == 1) if (r.chance(.93)) v.set(x, 3, z, kind == 4 ? "black_carpet" : p[2]);
        for (int z = 2; z <= 4; z++) if (v.empty(0, 3, z) && v.empty(2, 3, z) && !v.solid(1, 2, z)) v.set(1, 3, z, B.AIR); // sin ventanillas a los lados no hay techo
        if (kind == 1 || kind == 2) { v.set(0, 3, 3, "redstone_lamp"); v.set(2, 3, 3, kind == 1 ? "lapis_block" : "redstone_block"); }
        if (kind == 3) v.set(1, 3, 3, "yellow_wool");
        if (r.chance(.45)) new Rooms(v, r).loot(1, 1, 4, kind == 1 ? "police" : kind == 2 ? "medicine" : "vehicle", Direction.SOUTH);
        return v;
    }

    public static Vox bus(Rand r) {
        Vox v = new Vox(3, 6, 11, 0);
        String c = r.pick("yellow_concrete", "red_concrete", "blue_concrete", "white_concrete", "orange_terracotta");
        v.fill(0, 1, 0, 2, 4, 10, c);
        v.fill(1, 2, 1, 1, 3, 9, B.AIR);
        for (int z = 1; z <= 9; z++) {
            for (int x = 0; x <= 2; x += 2) v.set(x, 3, z, z % 4 == 0 ? B.s(c) : r.chance(.4) ? B.AIR : B.s("gray_stained_glass_pane"));
            if (z > 2 && r.chance(.6)) v.set(1, 2, z, "create:" + r.pick("blue", "gray") + "_seat|spruce_slab");
        }
        v.fill(0, 2, 2, 0, 3, 2, B.AIR);
        for (int x = 0; x < 3; x++) { v.set(x, 3, 0, r.chance(.4) ? "air" : "gray_stained_glass"); v.set(x, 3, 10, "gray_stained_glass"); v.set(x, 5, 3 + r.i(5), r.pick("moss_carpet", "air", "light_gray_carpet")); }
        for (int x = 0; x <= 2; x += 2) for (int z : new int[]{2, 8}) v.set(x, 1, z, "black_wool");
        v.set(0, 1, 0, "redstone_lamp"); v.set(2, 1, 0, "redstone_lamp");
        new Rooms(v, r).loot(1, 2, 9, "vehicle", N);
        if (r.chance(.35)) new Rooms(v, r).spawner(1, 2, 6, Mobs.Kind.WALKERS);
        return v;
    }

    /** Camión: cisterna, caja o militar. */
    public static Vox truck(Rand r, int kind) {
        Vox v = new Vox(3, 6, 12, 0);
        String c = kind == 2 ? "green_terracotta" : r.pick("red_concrete", "blue_concrete", "white_concrete", "waxed_exposed_copper");
        v.fill(0, 1, 0, 2, 3, 2, c);
        v.set(1, 2, 1, "create:black_seat|air"); v.set(1, 3, 1, B.AIR);
        for (int x = 0; x < 3; x++) v.set(x, 3, 0, "gray_stained_glass");
        v.set(0, 3, 1, "gray_stained_glass_pane"); v.set(2, 3, 1, r.chance(.5) ? "air" : "gray_stained_glass_pane");
        v.fill(0, 4, 1, 2, 4, 2, kind == 2 ? "moss_carpet" : "white_carpet");
        v.fill(0, 1, 3, 2, 1, 11, "polished_blackstone_slab[type=top]");
        for (int x = 0; x <= 2; x += 2) for (int z : new int[]{1, 6, 9, 10}) v.set(x, 1, z, "black_wool");
        Rooms rm = new Rooms(v, r);
        if (kind == 1) { // cisterna
            for (int z = 4; z <= 11; z++) for (int x = 0; x < 3; x++) for (int y = 2; y <= 4; y++) v.set(x, y, z, (x == 1 || y == 3) ? "createdeco:industrial_iron_sheet_metal|iron_block" : "polished_andesite_stairs[half=" + (y == 2 ? "top" : "bottom") + ",facing=" + (x == 0 ? "east" : "west") + "]");
            v.set(1, 3, 6, "create:fluid_tank|iron_block");
        } else {
            String box = kind == 2 ? "green_wool" : r.pick("white_concrete", "light_gray_concrete", "createdeco:industrial_iron_sheet_metal|iron_block");
            v.fill(0, 2, 4, 2, 4, 11, box);
            v.fill(1, 2, 5, 1, 3, 11, B.AIR);
            for (int z = 5; z < 11; z++) if (r.chance(.5)) rm.loot(1, 2, z, kind == 2 ? "military" : r.pick("storage", "shop_mix"), r.pick(N, S, Direction.UP)); 
        }
        return v;
    }

    public static Vox tank(Rand r) {
        Vox v = new Vox(5, 6, 9, 0);
        String c = "green_terracotta";
        v.fill(0, 1, 1, 0, 1, 8, "polished_blackstone_bricks"); v.fill(4, 1, 1, 4, 1, 8, "polished_blackstone_bricks");
        v.fill(1, 1, 1, 3, 1, 8, c);
        v.fill(0, 2, 2, 4, 2, 8, B.mix(c + "*4,moss_block,brown_terracotta"), r.next());
        v.fill(1, 3, 4, 3, 3, 7, c);
        v.set(2, 4, 5, "iron_trapdoor"); v.set(2, 3, 5, B.AIR); v.set(2, 2, 5, B.AIR);
        for (int z = 0; z < 4; z++) v.set(2, 3, z, "polished_blackstone_wall");
        new Rooms(v, r).loot(2, 2, 5, "military");
        return v;
    }

    /** Pega un vehículo girado sobre otro volumen. */
    static void park(Vox v, Rand r, Vox car, int x, int z, Direction f) { parkAt(v, r, car, x, v.g, z, f); }

    static void parkAt(Vox v, Rand r, Vox car, int x, int y, int z, Direction f) {
        Vox c = car.facing(f);
        for (int a = 0; a < c.sx; a++) for (int b = 0; b < c.sz; b++) for (int k = 1; k < 4; k++) if (!v.empty(x + a, y + k, z + b) || !v.in(x + a, y, z + b)) return;
        v.paste(c, x, y, z);
    }

    static Vox anyCar(Rand r) {
        double k = r.d();
        return k < .72 ? car(r, 0) : k < .8 ? car(r, 4) : k < .86 ? car(r, 3) : k < .91 ? car(r, 1) : k < .95 ? car(r, 2) : car(r, 0);
    }

    /** Avión de pasajeros partido en dos con su zanja. Parcela mínima 30x40. */
    static Vox plane(Rand r, int w, int d) {
        Vox v = new Vox(w, 18, d, 5);
        int g = v.g, cx = w / 2, len = Math.min(d - 4, 42), brk = len / 2 + r.i(-3, 3);
        long s = r.next();
        // zanja quemada
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            double dd = Math.abs(x - cx) / 5.0 + (z < 3 ? .5 : 0) + Noise.fbm(s, x * .2, z * .2) * .9;
            if (dd < 1.25) {
                int dep = dd < .75 ? 2 : 1;
                for (int k = 0; k < dep; k++) v.set(x, g - k, z, B.AIR);
                v.set(x, g - dep, z, B.mix("coarse_dirt*3,gravel*2,tuff,cobbled_deepslate,magma_block").at(s, x, 0, z));
            } else if (dd < 1.6) v.set(x, g, z, "coarse_dirt");
        }
        String skin = "white_concrete", band = r.pick("blue_concrete", "red_concrete", "orange_concrete", "cyan_concrete");
        int R = 3;
        Rooms rm = new Rooms(v, r);
        for (int z = 0; z < len; z++) {
            boolean back = z > brk + 2;
            if (z >= brk && z <= brk + 2) continue;
            int ox = cx + (back ? 2 : 0), oy = g + R - 1 - (back ? 0 : (brk - z > 14 ? 1 : 0));
            double rad = z < 4 ? 1.2 + z * .55 : z > len - 9 ? 3.3 - (z - (len - 9)) * .22 : 3.3;
            for (int x = -4; x <= 4; x++) for (int y = -4; y <= 4; y++) {
                double q = Math.hypot(x, y);
                if (q > rad + .2) continue;
                if (Noise.n3(s, (ox + x) * .4, y * .4, z * .4) > .8) { v.set(ox + x, oy + y, z + 1, B.AIR); continue; }
                BlockState st;
                if (q > rad - 1) st = y == 0 ? z % 3 != 0 && r.chance(.75) ? B.s("light_blue_stained_glass") : B.s(band) : y == -1 ? B.s(band) : r.chance(.08) ? B.s("light_gray_concrete") : B.s(skin);
                else st = y == -2 ? B.s("light_gray_wool") : B.AIR;
                v.set(ox + x, oy + y, z + 1, st);
            }
            if (rad > 3 && z > 4 && z < len - 9) {
                if (z % 2 == 0) for (int x : new int[]{-2, -1, 1, 2}) if (v.empty(ox + x, oy - 1, z + 1) && r.chance(.75)) v.set(ox + x, oy - 1, z + 1, "create:" + (band.startsWith("red") ? "red" : "blue") + "_seat|spruce_slab");
                if (r.chance(.16)) rm.loot(ox + r.pick(-2, 2), oy - 1, z + 1, "plane");
            }
        }
        // alas y motores
        int wz = brk - 6;
        for (int side = -1; side <= 1; side += 2) {
            int span = Math.min(cx - 5, side < 0 ? 14 : 9);
            for (int k = 0; k < span; k++) for (int q = 0; q < 6 - k / 4; q++) {
                int x = cx + side * (3 + k), z = wz + k / 2 + q;
                if (r.chance(.93)) v.set(x, g + 1, z, q == 0 ? B.s("light_gray_concrete") : B.s("smooth_quartz_slab[type=top]"));
            }
            int ex = cx + side * 7;
            for (int q = 0; q < 4; q++) { v.set(ex, g + 1, wz + q, "gray_concrete"); v.set(ex + side, g + 1, wz + q, "gray_concrete"); }
            v.set(ex, g + 1, wz - 1, B.f("create:encased_fan|iron_trapdoor", N));
        }
        // cola
        int tz = len - 5, tx = cx + 2;
        for (int k = 0; k < 7; k++) for (int q = k / 2; q < 5; q++) v.set(tx, g + 5 + k, tz + q, band);
        for (int side = -1; side <= 1; side += 2) for (int k = 2; k < 6; k++) for (int q = 0; q < 3; q++) v.set(tx + side * k, g + 3, tz + 1 + q, "smooth_quartz_slab");
        // equipaje y fuego
        for (int k = 0; k < 14; k++) {
            int x = cx + r.i(-9, 9), z = brk + r.i(-5, 7);
            if (!v.in(x, g + 1, z) || !v.empty(x, g + 1, z)) continue;
            int y = v.empty(x, g, z) && v.get(x, g, z) != null ? v.get(x, g - 1, z) != null && v.empty(x, g - 1, z) ? g - 1 : g : g + 1;
            if (!v.empty(x, y, z)) continue;
            if (k < 5) rm.loot(x, y, z, "plane"); else v.set(x, y, z, r.pick("campfire[lit=true]", "iron_bars", "white_concrete", "light_gray_wool", "cobweb", "gray_concrete", "skeleton_skull"));
        }
        rm.spawner(cx, g - 1, brk + 1, Mobs.Kind.WALKERS);
        return v;
    }

    static Vox heli(Rand r, int w, int d) {
        Vox v = new Vox(w, 12, d, 3);
        int g = v.g, cx = w / 2, z0 = d / 2 - 6;
        long s = r.next();
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) if (Math.hypot(x - cx, z - d / 2.0) + Noise.n2(s, x * .4, z * .4) * 4 < 9) v.set(x, g, z, B.mix("coarse_dirt*3,gravel*2,cobbled_deepslate,tuff").at(s, x, 0, z));
        String c = r.pick("green_terracotta", "white_concrete", "gray_concrete");
        v.fill(cx - 1, g + 1, z0, cx + 1, g + 3, z0 + 5, c);
        v.fill(cx, g + 2, z0 + 1, cx, g + 3, z0 + 4, B.AIR);
        v.fill(cx - 1, g + 2, z0, cx + 1, g + 3, z0, "light_blue_stained_glass");
        v.set(cx - 1, g + 2, z0 + 3, B.AIR); v.set(cx - 1, g + 3, z0 + 3, B.AIR);
        v.set(cx, g + 2, z0 + 1, "create:black_seat|air");
        for (int k = 0; k < 7; k++) v.set(cx, g + 3 - (k > 4 ? 1 : 0), z0 + 6 + k, c);
        v.set(cx, g + 4, z0 + 12, c); v.set(cx + 1, g + 3, z0 + 12, "iron_trapdoor[open=true,facing=east]");
        v.set(cx, g + 4, z0 + 3, "polished_blackstone_wall");
        for (int k = 1; k < 7; k++) { v.set(cx + k, g + 5, z0 + 3, "polished_blackstone_slab"); if (k < 4) v.set(cx - k, g + 5, z0 + 3, "polished_blackstone_slab"); v.set(cx, g + 5, z0 + 3 + (k < 5 ? k : 0), "polished_blackstone_slab"); }
        Rooms rm = new Rooms(v, r);
        rm.loot(cx, g + 2, z0 + 4, "military");
        rm.loot(cx + 3, g + 1, z0 + 7, "medicine");
        v.set(cx - 3, g + 1, z0 + 2, "campfire[lit=true]");
        return v;
    }
}
