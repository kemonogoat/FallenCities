package com.fallencities.build;

import com.fallencities.plan.Isles;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/**
 * Molino de viento de las islas: torre encalada, tejado cónico pardo y aspas de vela.
 * Las aspas van aparte, en {@link #blades}, para poder cambiarlas por unas que giren: su centro está {@link #HUB_Y} bloques sobre el suelo del solar,
 * en la columna del medio de la fachada y a {@link #HUB_Z} de ella ({@link GreekTown#hub}).
 */
public final class GreekMill {
    /** Lado del solar, altura del eje, fila del eje (la fachada es la 0) y radio de las aspas. */
    public static final int SIZE = 11, HUB_Y = 13, HUB_Z = -1, REACH = 7;
    private static final int X = GreekHouse.SIDE, Z = GreekHouse.FRONT;
    private static final B.Mix ROOF = B.mix("dark_oak_planks*4,brown_terracotta*3,spruce_planks,brown_concrete");

    static Vox body(Isles.Plot p) {
        long s = p.seed(); Rand r = new Rand(s);
        Vox v = new Vox(SIZE + 2 * X, 22, SIZE + X + Z, 0); Rooms o = new Rooms(v, r); o.wood = "spruce";
        int cx = 5 + X, cz = 5 + Z;
        for (int y = 0; y < 13; y++) for (int z = -5; z <= 5; z++) for (int x = -5; x <= 5; x++) {
            double e = Math.hypot(x, z), q = 5.3 - y * .09;
            if (e > q) continue;
            v.set(cx + x, y, cz + z, e > q - 1 ? GreekGround.white(s, x, y, z) : y == 0 ? B.s("smooth_stone") : y == 6 ? B.s("spruce_planks") : B.AIR);
        }
        boolean broken = r.chance(.4); double bx = r.d(-3, 3), bz = r.d(0, 3);
        for (int k = 0; k < 7; k++) for (int z = -6; z <= 6; z++) for (int x = -6; x <= 6; x++) {
            double e = Math.hypot(x, z), q = 5.75 - k * .9;
            if (e > q) continue;
            boolean hole = e < q - 1.55 && k < 6 || broken && k < 5 && Math.hypot(x - bx, z - bz) + (Rand.at(s, x, k, z) - .5) < 1.9;
            v.set(cx + x, 13 + k, cz + z, hole ? B.AIR : ROOF.at(s, x, k, z));
        }
        // eje, rueda y piedras
        for (int z = HUB_Z + 1; z <= 6; z++) v.set(cx, HUB_Y, z + Z, "stripped_spruce_log[axis=z]");
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (a != 0 || b != 0) v.set(cx + a, HUB_Y + b, cz, "spruce_planks");
        for (int y = 9; y < 12; y++) v.set(cx, y, cz, "stripped_spruce_log");
        v.set(cx, 8, cz, "smooth_stone"); v.set(cx, 7, cz, "smooth_stone_slab[type=top]");
        for (int y = 1; y <= 6; y++) { v.set(cx, y, cz + 3, "ladder[facing=north]"); v.set(cx, y, cz + 4, GreekGround.white(s, 0, y, 5)); }
        for (int y = 1; y < 3; y++) v.set(cx, y, Z + 1, B.AIR);
        v.door(cx, 1, Z, "warped_door", Direction.NORTH, r.chance(.5), false); v.set(cx, 3, Z, "blue_concrete");
        for (int y : new int[]{3, 9}) for (int e = -1; e <= 1; e += 2) v.set(cx + e * (y == 3 ? 5 : 4), y, cz, "glass_pane");
        o.loot(cx - 3, 1, cz + 1, "greek_isles", Direction.UP); o.loot(cx + 3, 7, cz + 1, "greek_isles", Direction.UP);
        v.set(cx + 3, 1, cz, "hay_block"); v.set(cx + 3, 1, cz + 1, "composter[level=6]"); v.set(cx + 3, 2, cz, "white_carpet"); v.set(cx - 3, 1, cz, "white_wool"); v.set(cx - 3, 7, cz - 1, "white_wool");
        if (r.chance(.7)) o.spawner(cx + 2, 1, cz - 2, Mobs.Kind.WALKERS);
        Finish.connect(v);
        return v;
    }

    /** Aspas paradas, en un plano que mira al norte con el eje en el centro: ocho palos con vela de Create, alguna perdida. */
    static Vox blades(Isles.Plot p) {
        int n = 2 * REACH + 1; Vox v = new Vox(n, n, 1, 0); Rand r = new Rand(p.seed()).fork(7);
        boolean[] torn = new boolean[8]; for (int k = 0; k < 8; k++) torn[k] = r.chance(.22);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            double a = x - REACH, b = y - REACH, e = Math.hypot(a, b);
            if (e > REACH + .45) continue;
            for (int k = 0; k < 8; k++) {
                double c = Math.cos(k * Math.PI / 4), s = Math.sin(k * Math.PI / 4), l = a * c + b * s, q = -a * s + b * c;
                if (l < .4) continue;
                if (Math.abs(q) < .5) v.set(x, y, 0, k % 4 == 0 ? "stripped_spruce_log[axis=x]" : k % 4 == 2 ? "stripped_spruce_log" : "spruce_planks");
                else if (q > 0 && q < .5 + l * .3 && l > 1.8 && !torn[k] && r.chance(.93)) v.set(x, y, 0, "create:white_sail[facing=north]|white_wool");
            }
        }
        v.set(REACH, REACH, 0, "stripped_spruce_wood");
        return v;
    }

    private GreekMill() {}
}
