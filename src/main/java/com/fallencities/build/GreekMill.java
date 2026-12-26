package com.fallencities.build;

import com.fallencities.Rotors;
import com.fallencities.plan.Isles;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Molino de viento de las islas: torre encalada, tejado cónico pardo y aspas de vela.
 * Las aspas van aparte, en {@link #blades}: su centro está {@link #HUB_Y} bloques sobre el suelo del solar,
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
        boolean broken = !whole(p); double bx = r.d(-3, 3), bz = r.d(0, 3);
        for (int k = 0; k < 7; k++) for (int z = -6; z <= 6; z++) for (int x = -6; x <= 6; x++) {
            double e = Math.hypot(x, z), q = 5.75 - k * .9;
            if (e > q) continue;
            boolean hole = e < q - 1.55 && k < 6 || broken && k < 5 && Math.hypot(x - bx, z - bz) + (Rand.at(s, x, k, z) - .5) < 1.9;
            v.set(cx + x, 13 + k, cz + z, hole ? B.AIR : ROOF.at(s, x, k, z));
        }
        // eje, rueda y piedras
        for (int z = HUB_Z + 2; z <= 6; z++) v.set(cx, HUB_Y, z + Z, "stripped_spruce_log[axis=z]");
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

    /** ¿Conserva el tejado? Los rotos no giran. */
    static boolean whole(Isles.Plot p) { return !new Rand(p.seed()).fork(3).chance(.3); }

    /**
     * Aspas de seis varas, en un plano que mira al norte (z = 0), con su eje de Create detrás (z = 1). Con turning giran solas al acercarse un jugador
     * ({@link Rotors}) y su disco queda despejado; si no, están quietas y rotas.
     */
    static Vox blades(Isles.Plot p, boolean turning) {
        int n = 2 * REACH + 1; Vox v = new Vox(n, n, 2, 0); Rand r = new Rand(p.seed()).fork(7);
        double turn = r.d(0, 60);
        Rotors.sails(v, REACH, REACH, 1, Direction.NORTH, REACH, 6, 2, turn, "stripped_spruce_log", "white_wool");
        if (!turning) {
            v.tags.clear();
            double lost = Math.toRadians(turn + 60 * r.i(6));
            for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
                double a = x - REACH, b = y - REACH, l = Math.hypot(a, b); BlockState c = v.get(x, y, 0);
                if (c == null || l < 1.5) continue;
                boolean cloth = c.is(net.minecraft.world.level.block.Blocks.WHITE_WOOL);
                if (cloth && r.chance(.4) || l > 2.5 && Math.abs(Math.IEEEremainder(Math.atan2(b, a) - lost, 2 * Math.PI)) < .5) v.set(x, y, 0, (BlockState) null);
            }
        } else for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) if (v.get(x, y, 0) == null && Math.hypot(x - REACH, y - REACH) < REACH + 1) v.set(x, y, 0, B.AIR);
        return v;
    }

    private GreekMill() {}
}
