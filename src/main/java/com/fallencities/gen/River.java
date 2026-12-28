package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.plan.*;
import com.fallencities.util.Rand;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Ríos que el plano no puede prever. Dynamic Waters excava los suyos al generar cada chunk, sin tocar las fórmulas del terreno, así que las ciudades y carreteras se
 * planean como si no estuvieran. Aquí se les hace sitio: siguen por debajo de calles y vías, que pasan a ser puentes, y al aire por jardines y solares, como un canal.
 * Cada columna se decide con las alturas de antes de construir, que son las mismas se genere primero el chunk que se genere.
 */
final class River {
    private static final boolean ON = net.neoforged.fml.ModList.get().isLoaded("dynamicwaters");
    private static final int NO = Integer.MIN_VALUE;

    private final W w;
    private final WorldPlan p;
    private final City city;
    private final Cols c;
    private final ChunkAccess[] near = new ChunkAccess[9];
    /** ¿Hay alguno en este chunk o pegado a él? Si no, no se vuelve a mirar nada. */
    final boolean any;

    River(W w, WorldPlan p, City city, Cols c) {
        this.w = w; this.p = p; this.city = city; this.c = c;
        boolean on = false;
        if (ON) for (int z = -1; z <= 16 && !on; z++) for (int x = -1; x <= 16 && !on; x++) on = level(w.x0 + x, w.z0 + z) != NO;
        any = on;
    }

    private ChunkAccess chunk(int x, int z) {
        int i = (x >> 4) - (w.x0 >> 4) + 1, j = (z >> 4) - (w.z0 >> 4) + 1;
        if (i < 0 || j < 0 || i > 2 || j > 2) return null;
        if (i == 1 && j == 1) return w.chunk;
        int k = j * 3 + i;
        return near[k] != null ? near[k] : (near[k] = w.level.getChunk(x >> 4, z >> 4));
    }

    /** Altura del agua de un río que el plano no esperaba, o NO. */
    private int level(int x, int z) {
        ChunkAccess q = chunk(x, z);
        if (q == null) return NO;
        int s = q.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z), f = q.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
        if (s <= f) return NO;
        double t = p.t.at(x, z);
        return t < s || t - f < 3 ? NO : s;
    }

    /** Altura del agua si el río se queda ahí al aire: en el campo, en un jardín o en un solar. */
    int open(int x, int z) {
        if (!any || x < c.x0 || z < c.z0 || x >= c.x0 + Cols.N || z >= c.z0 + Cols.N) return NO;
        int k = c.i(x, z);
        byte q = c.kind[k];
        if (q != Cols.NONE && q != Cols.GREEN && !(q == Cols.LOT && ((Lot) c.ref[k]).empty() && ((Lot) c.ref[k]).big == null)) return NO;
        return level(x, z);
    }

    boolean dry(int x, int z) { return open(x, z) == NO; }

    private static boolean deck(byte q) { return q == Cols.LANE || q == Cols.MEDIAN || q == Cols.WALK || q == Cols.ROAD || q == Cols.LAWN || q == Cols.PLAZA; }

    /** Bajo una calle: deja el agua y pone el tablero y, cada tanto, un pilar. y = cota de la calzada. Devuelve falso si ahí no hay río o no queda hueco. */
    boolean span(int x, int z, int y, byte kind, int along, int aux) {
        if (!any || !deck(kind)) return false;
        int s = level(x, z);
        if (s == NO) return false;
        int f = w.chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
        if (f > y - 4) return false;
        for (int q = y + 1; q <= Math.max(s, y + 1); q++) if (!w.get(x, q, z).isAir()) w.set(x, q, z, B.AIR);
        B.Mix m = B.mix(STONE);
        for (int q = y - 1; q > y - 3 && q > s; q--) w.set(x, q, z, m.at(p.seed, x, q, z));
        w.set(x, y - 1, z, m.at(p.seed, x, y - 1, z));
        if (y - 2 > s && !girder(x, z)) w.set(x, y - 2, z, B.AIR); // canto del tablero solo en los bordes
        int u = kind == Cols.ROAD ? along : aux < 0 ? 99 : along >> 1;
        if (kind != Cols.WALK && kind != Cols.LAWN && kind != Cols.PLAZA && aux >= 0 && Math.floorMod(u, 18) < 2 && Math.abs((aux & 255) - 64) != 3) for (int q = y - 2; q >= f; q--) w.set(x, q, z, m.at(p.seed, x, q, z));
        return true;
    }

    /** ¿Pasa un río por debajo de esta vía, con hueco? */
    boolean under(int x, int z, int y) { int s = any ? level(x, z) : NO; return s != NO && s < y - 1; }

    private static final String STONE = "stone_bricks*5,cracked_stone_bricks*2,mossy_stone_bricks*2";

    /** ¿Toca una columna por la que el río va al aire? */
    boolean girder(int x, int z) { return any && (!dry(x + 1, z) || !dry(x - 1, z) || !dry(x, z + 1) || !dry(x, z - 1)); }

    /** Orillas: muro de contención donde el agua quedaría más alta que lo que tiene al lado, y pretil en los puentes. */
    void banks(int[] top) {
        if (!any) return;
        B.Mix m = B.mix(STONE);
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            if (!dry(x, z)) continue;
            int s = Math.max(Math.max(open(x + 1, z), open(x - 1, z)), Math.max(open(x, z + 1), open(x, z - 1)));
            if (s == NO) continue;
            int k = c.i(x, z), y = Math.floorDiv(c.h2[k], 2), o = (z - w.z0) * 16 + x - w.x0;
            byte q = c.kind[k];
            if (q == Cols.NONE) {
                if (top[o] >= s) continue;
                BlockState skin = w.get(x, top[o], z);
                for (int h = top[o]; h < s; h++) w.set(x, h, z, "dirt");
                w.set(x, s, z, skin);
                top[o] = s;
            } else if (q != Cols.TUNNEL && q != Cols.BRIDGE && q != Cols.TRESTLE && q != Cols.TUBE) {
                int at = y + 1;
                if (w.get(x, at, z).getBlock() instanceof net.minecraft.world.level.block.SlabBlock) at++;
                for (int h = y + 1; h <= s; h++) w.set(x, h, z, m.at(p.seed, x, h, z));
                if (deck(q) && s < at) {
                    if (at > y + 1) w.set(x, y + 1, z, "polished_andesite"); // el pretil se apoya en bloque entero
                    if (Math.floorMod(x + z, 9) == 0) { w.set(x, at, z, "stone_bricks"); w.set(x, at + 1, z, "stone_brick_slab"); }
                    else if (Rand.at(p.seed ^ 0xB7, Math.floorDiv(x + z, 9), Math.floorDiv(x - z, 40)) > .12) w.set(x, at, z, "stone_brick_wall");
                }
            }
        }
    }
}
