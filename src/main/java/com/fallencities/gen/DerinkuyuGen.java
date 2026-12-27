package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.Derinkuyu;
import com.fallencities.build.Vox;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.Terrain;
import com.fallencities.plan.Under;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * {@link com.fallencities.Struct#DERINKUYU}: copia la ciudad, que es un bloque macizo tallado, y abre su boca a ras del suelo.
 * Arriba no se levanta ni se allana nada: una zanja con la escalera, la reja del pozo y un poco de tierra pisada.
 */
public final class DerinkuyuGen {
    /** Hasta dónde, desde el centro, se respeta el terreno columna a columna. */
    private static final int NEAR = 12;

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        if (!keep(w, s)) return;
        int g = Under.entry(p.t, s);
        Vox v;
        synchronized (s) {
            if (s.cache == null) { int[] q = room(s, p.t, w.min); s.cache = Derinkuyu.make(s.seed, s.theme, q[0], q[1]).facing(s.front); }
            v = (Vox) s.cache;
        }
        approach(w, s, l, g, p.t.sea);
        for (int x = Math.max(w.x0, s.x0); x < Math.min(w.x0 + 16, s.x0 + v.sx); x++) for (int z = Math.max(w.z0, s.z0); z < Math.min(w.z0 + 16, s.z0 + v.sz); z++) column(w, v, s, l, x, z, g);
    }

    /** Desde el rellano de la escalera el suelo sube o baja como mucho un bloque por paso, para entrar andando. */
    private static void approach(W w, Landmarks.Spot s, Outskirts.Land l, int g, int sea) {
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int[] q = s.local(x, z);
            int u = q[0] - s.W / 2, v = q[1] - s.D / 2, d = Math.max(Math.max(-6 - u, u + 5), Math.max(-6 - v, v + 5));
            if (d < 1 || d > 7 || floor(u, v, g) != Integer.MIN_VALUE) continue;
            int t = l.top(x, z), y = Math.max(g - d, Math.min(g + d, t));
            if (y != t) MastGen.level(w, l, x, z, y, false, sea);
        }
    }

    /** Suelo del rellano y del primer tramo de bajada en esa columna (u,v desde el centro); MIN_VALUE fuera de ellos. */
    private static int floor(int u, int v, int g) { return v < -6 || v > -5 || u < -6 || u > 4 ? Integer.MIN_VALUE : g - Math.max(0, u + 4); }

    private static void column(W w, Vox m, Landmarks.Spot s, Outskirts.Land l, int x, int z, int g) {
        int[] q = s.local(x, z);
        int u = q[0] - s.W / 2, v = q[1] - s.D / 2, ox = x - s.x0, oz = z - s.z0, base = g - m.g;
        boolean near = Math.max(Math.abs(u), Math.abs(v)) <= NEAR;
        int t = near ? l.top(x, z) : Integer.MAX_VALUE, fy = floor(u, v, g), stair = fy;
        if (near) for (int y = 0; y < m.sy; y++) { BlockState b = m.get(ox, y, oz); if (b != null && b.getBlock() instanceof StairBlock) stair = Math.max(stair, base + y); }
        for (int y = 0; y < m.sy; y++) {
            BlockState b = m.get(ox, y, oz);
            if (b == null) continue;
            int wy = base + y;
            // de tres bloques para arriba se queda el terreno como está, salvo los huecos y la escalera con su apoyo
            if (!b.isAir() && wy > t - 3 && wy > stair) continue;
            if (b.isAir() && w.get(x, wy, z).isAir()) continue;
            w.set(x, wy, z, b, m.tagAt(ox, y, oz));
        }
        if (!near) return;
        if (fy != Integer.MIN_VALUE && t - fy <= 6) { // zanja a cielo abierto; más abajo queda tapada
            for (int k = t + 1; k < fy; k++) w.set(x, k, z, "sandstone");
            if (t < fy && u < -4) w.set(x, fy, z, "smooth_sandstone");
            l.clear(x, z, fy + 1);
        } else if (Math.abs(u) <= 1 && Math.abs(v) <= 1) { // el pozo: reja a ras
            l.clear(x, z, t + 1);
            for (int k = g; k < t; k++) w.set(x, k, z, B.AIR);
            w.set(x, t, z, B.s("iron_trapdoor[half=top]"));
        } else if (Math.abs(u) <= 2 && Math.abs(v) <= 2) {
            l.clear(x, z, t + 1);
            w.set(x, t, z, "cut_sandstone");
        } else trodden(w, s, x, z, u, v, t);
    }

    /** Tierra pisada ante la boca y, tumbada en el suelo, la rueda de piedra que la cerraba. Nada sobresale. */
    private static void trodden(W w, Landmarks.Spot s, int x, int z, int u, int v, int t) {
        BlockState top = w.get(x, t, z);
        if (top.isAir() || !top.getFluidState().isEmpty()) return;
        double disc = Math.hypot(u + 9, v + 9), worn = Math.hypot(u + 5.5, v + 5.5);
        if (disc <= 2.3) w.set(x, t, z, B.s(disc < .5 ? "chiseled_stone_bricks" : disc > 1.6 ? "andesite" : "polished_andesite"));
        else if (worn < 9 && Noise.n2(s.seed ^ 0x9d, x / 3., z / 3.) > .35 + worn * .05) {
            w.set(x, t, z, Noise.n2(s.seed ^ 0x9e, x / 2., z / 2.) > .5 ? "coarse_dirt" : worn < 4 ? "sandstone" : "dirt_path");
            BlockState over = w.get(x, t + 1, z);
            if (!over.isAir() && over.canBeReplaced() && over.getFluidState().isEmpty()) { w.set(x, t + 1, z, B.AIR); if (w.get(x, t + 2, z).is(over.getBlock())) w.set(x, t + 2, z, B.AIR); }
        }
    }

    /** Tierra que hay que dejar encima del primer nivel y bloques que quedan hasta el fondo del mundo, desde la boca. */
    public static int[] room(Landmarks.Spot s, Terrain t, int min) { int g = Under.entry(t, s); return new int[]{g - low(s, t) + 10, g - min - 6}; }

    /** ¿Toca el recinto? Junto a él tampoco se dejan geodas, fósiles, lagos ni menas, que se meterían desde el chunk vecino. */
    static boolean keep(W w, Landmarks.Spot s) {
        if (s.dist(w.x0 + 8, w.z0 + 8) > 34) return false;
        CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER | CityGen.UNDER | BunkerGen.DEEP);
        return s.x0 < w.x0 + 16 && s.x0 + s.sizeX() > w.x0 && s.z0 < w.z0 + 16 && s.z0 + s.sizeZ() > w.z0;
    }

    /** Terreno más bajo que hay encima del recinto. */
    static int low(Landmarks.Spot s, Terrain t) {
        int lo = s.g;
        for (int x = s.x0 - 8; x <= s.x0 + s.sizeX() + 8; x += 8) for (int z = s.z0 - 8; z <= s.z0 + s.sizeZ() + 8; z += 8) lo = Math.min(lo, t.near(x, z));
        return lo;
    }

    private DerinkuyuGen() {}
}
