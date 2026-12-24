package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Objetos sueltos de las calles de Prípiat. La capa 0 es la del suelo. */
public final class PripyatProps {
    private PripyatProps() {}

    public static Vox make(Rand r, String type) {
        return switch (type) {
            case "pri_tree" -> tree(r);
            case "pri_car" -> car(r);
            case "pri_truck" -> truck(r);
            case "pri_bus" -> bus(r);
            case "pri_radiation" -> radiation();
            default -> new Vox(1, 1, 1, 0);
        };
    }

    /** Chopo, abedul o pino. De copa estrecha, para que quepan muchos y cuesten poco: 5×5 y el tronco en el centro. */
    public static Vox tree(Rand r) {
        double q = r.d();
        String kind = q < .4 ? "poplar" : q < .75 ? "birch" : "pine", log = kind.equals("poplar") ? "oak_log" : kind.equals("birch") ? "birch_log" : "spruce_log";
        int h = switch (kind) { case "poplar" -> r.i(9, 14); case "birch" -> r.i(6, 9); default -> r.i(8, 12); };
        Vox v = new Vox(5, h + 3, 5, 0);
        String leaf = (kind.equals("poplar") ? "oak_leaves" : kind.equals("birch") ? "birch_leaves" : "spruce_leaves") + "[persistent=true]";
        int low = switch (kind) { case "poplar" -> 3; case "birch" -> h - 4; default -> 4; };
        for (int y = low; y <= h + 1; y++) {
            double at = switch (kind) {
                case "poplar" -> y >= h ? .8 : y == low ? 1 : 1.5; // columna
                case "birch" -> y > h ? .8 : y == h ? 1.4 : 2.3;
                default -> y > h ? .5 : (h - y) % 3 == 0 ? .8 : Math.min(2.4, .9 + (h - y) * .28); // en pisos
            };
            for (int z = 0; z < 5; z++) for (int x = 0; x < 5; x++) {
                double d = Math.hypot(x - 2, z - 2);
                if (d <= at - .45 || d <= at + .05 && r.chance(.72)) v.set(x, y, z, leaf);
            }
        }
        v.set(2, 0, 2, "rooted_dirt");
        v.fill(2, 1, 2, 2, h, 2, log);
        return v;
    }

    /** Berlina cuadrada de los setenta, en los pocos colores que había. */
    private static Vox car(Rand r) {
        String[] p = r.pick(new String[][]{{"white_concrete", "quartz", "white_carpet"}, {"red_terracotta", "red_nether_brick", "red_carpet"}, {"yellow_terracotta", "smooth_sandstone", "yellow_carpet"},
                {"light_blue_terracotta", "stone", "light_gray_carpet"}, {"green_terracotta", "mossy_cobblestone", "green_carpet"}, {"smooth_sandstone", "smooth_sandstone", "white_carpet"}});
        Vox v = new Vox(3, 4, 6, 0);
        v.fill(0, 1, 0, 2, 1, 5, p[0]);
        for (int x = 0; x < 3; x++) { v.set(x, 1, 0, p[1] + "_stairs[facing=south,half=top]"); v.set(x, 1, 5, p[1] + "_stairs[facing=north,half=top]"); }
        for (int x = 0; x <= 2; x += 2) for (int z : new int[]{1, 4}) if (r.chance(.85)) v.set(x, 1, z, "black_wool");
        for (int x = 0; x < 3; x++) for (int z = 2; z <= 4; z++) v.set(x, 2, z, x == 1 && z == 3 || r.chance(.2) ? "air" : "gray_stained_glass");
        for (int x = 0; x < 3; x++) for (int z = 2; z <= 4; z++) if (!v.empty(x, 2, z) || x == 1 && z == 3 && !v.empty(0, 2, 3) && !v.empty(2, 2, 3)) v.set(x, 3, z, p[2]);
        if (r.chance(.4)) new Rooms(v, r).loot(1, 1, 4, "vehicle", Direction.SOUTH);
        if (r.chance(.5)) v.set(r.i(3), 2, 1, "moss_carpet");
        return v;
    }

    /** Camión de caja abierta, verde o azul, con la cabina cuadrada. */
    private static Vox truck(Rand r) {
        Vox v = new Vox(3, 5, 8, 0);
        v.fill(0, 1, 0, 2, 3, 2, r.pick("green_terracotta", "light_blue_terracotta", "green_terracotta"));
        v.set(1, 2, 1, B.AIR); v.set(1, 3, 1, B.AIR);
        v.fill(0, 3, 0, 2, 3, 0, "gray_stained_glass");
        for (int x = 0; x <= 2; x += 2) v.set(x, 3, 1, r.chance(.5) ? "air" : "gray_stained_glass");
        v.fill(0, 4, 2, 2, 4, 2, "moss_carpet");
        v.fill(0, 1, 3, 2, 1, 7, "spruce_slab[type=top]");
        for (int x = 0; x <= 2; x += 2) {
            for (int z : new int[]{1, 4, 6}) v.set(x, 1, z, "black_wool");
            for (int z = 3; z < 8; z++) v.set(x, 2, z, B.f("spruce_trapdoor[open=true,half=bottom]", x == 0 ? Direction.EAST : Direction.WEST));
        }
        v.set(1, 1, 5, "spruce_planks");
        if (r.chance(.6)) new Rooms(v, r).loot(1, 2, 5, "storage", Direction.UP);
        return v;
    }

    /** Autobús de la evacuación: amarillo o blanco, con franja roja. */
    private static Vox bus(Rand r) {
        Vox v = new Vox(3, 6, 11, 0);
        String c = r.pick("yellow_concrete", "yellow_terracotta", "white_concrete");
        v.fill(0, 1, 0, 2, 4, 10, c);
        v.fill(0, 2, 0, 2, 2, 10, r.pick("red_terracotta", "orange_terracotta"));
        v.fill(1, 2, 1, 1, 3, 9, B.AIR);
        for (int z = 1; z <= 9; z++) for (int x = 0; x <= 2; x += 2) v.set(x, 3, z, z % 3 == 0 ? B.s(c) : r.chance(.35) ? B.AIR : B.s("gray_stained_glass_pane"));
        for (int z = 3; z <= 8; z++) if (z != 7 && r.chance(.7)) v.set(1, 2, z, "create:brown_seat|spruce_slab");
        for (int z : new int[]{1, 7}) v.fill(2, 2, z, 2, 3, z, B.AIR); // puertas, al lado de la acera
        v.fill(0, 3, 0, 2, 3, 0, "gray_stained_glass");
        v.fill(0, 3, 10, 2, 3, 10, "gray_stained_glass");
        for (int k = 0; k < 9; k++) v.set(r.i(3), 5, r.i(11), "moss_carpet");
        for (int x = 0; x <= 2; x += 2) for (int z : new int[]{2, 8}) v.set(x, 1, z, "black_wool");
        new Rooms(v, r).loot(1, 2, 9, "vehicle", Direction.NORTH);
        return v;
    }

    /** Aviso de radiación: un cartel amarillo en su poste. */
    private static Vox radiation() {
        Vox v = new Vox(1, 5, 1, 0);
        v.set(0, 0, 0, "smooth_stone");
        v.fill(0, 1, 0, 0, 2, 0, "polished_deepslate_wall");
        v.set(0, 3, 0, "yellow_concrete");
        v.set(0, 4, 0, "red_carpet");
        return v;
    }
}
