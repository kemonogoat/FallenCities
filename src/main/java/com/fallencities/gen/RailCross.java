package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.plan.Cols;
import com.fallencities.plan.Convoy;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import com.simibubi.create.content.trains.track.ITrackBlock;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Donde una carretera nuestra se topa con la vía de otro mod. Esos mods la ponen después de generarse el chunk, así que se
 * arregla luego, chunk a chunk y con el mismo criterio en todos: paso a nivel si están a la misma altura, arco por debajo
 * si la vía va alta, y puente si va hundida. Solo toca columnas de la carretera y las que la flanquean.
 */
public final class RailCross {
    /** Hasta dónde llega la obra, medido desde la vía: lo que tarda en bajar la rampa más larga. */
    public static final int REACH = 24;
    /** Medio ancho del tablero que sostiene la vía. */
    private static final int DECK = 3;
    /** De la calzada al bloque de vía en un paso inferior: 5 libres, bóveda y balasto. */
    private static final int UNDER = 7, OVER = 8;

    public static boolean rail(BlockState s) { return s.getBlock() instanceof ITrackBlock || BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().equals("fake_track"); }

    private static boolean road(byte k) { return k == Cols.ROAD || k == Cols.LANE || k == Cols.WALK || k == Cols.MEDIAN; }

    /** ¿Hay calzada en este chunk? */
    public static boolean any(Cols c) { for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) if (road(c.kind[(z + Cols.M) * Cols.N + x + Cols.M])) return true; return false; }

    /** rails = {x, y, z} de la vía ajena cercana. Devuelve cuántas columnas cambió. */
    public static int run(ServerLevel l, LevelChunk ch, WorldPlan plan, Cols c, List<int[]> rails) {
        W w = new W(l, ch);
        int n = 0;
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int k = c.i(x, z);
            if (road(c.kind[k])) { if (column(w, c, k, x, z, rails, plan.seed)) n++; }
            else if (c.kind[k] == Cols.NONE) {
                int side = -1;
                for (int d = 0; d < 9 && side < 0; d++) { int o = k + d % 3 - 1 + (d / 3 - 1) * Cols.N; if (road(c.kind[o])) side = o; }
                if (side >= 0 && wall(w, c, side, x, z, rails, plan.seed)) n++;
            }
        }
        return n;
    }

    /** {distancia a la vía más cercana, su altura}, o null si no llega. A igual distancia manda la más baja. */
    private static double[] near(int x, int z, List<int[]> rails) {
        double best = REACH + .01;
        int y = 0;
        for (int[] r : rails) { double d = Math.hypot(r[0] - x, r[2] - z); if (d < best - .01 || d < best + .01 && r[1] < y) { best = d; y = r[1]; } }
        return best > REACH ? null : new double[]{best, y};
    }

    /** Altura nueva de la calzada en medios bloques. h2 = la que tenía; d = distancia a la vía, que va en t. */
    private static int grade(int h2, double d, int t) {
        int diff = t - 1 - Math.floorDiv(h2, 2), ramp = (int) Math.max(0, (d - 5) / 2);
        if (Math.abs(diff) <= 3) { int flat = 2 * (t - 1); return h2 < flat ? Math.max(h2, flat - ramp) : Math.min(h2, flat + ramp); }
        return diff > 0 ? Math.min(h2, 2 * (t - UNDER) + ramp) : Math.max(h2, 2 * (t + OVER) - ramp);
    }

    private static int lateral(Cols c, int k) { return c.kind[k] == Cols.ROAD || c.kind[k] == Cols.LANE ? Math.abs((c.aux[k] & 255) - 64) : 8; }

    /** Altura libre de la bóveda sobre la calzada según lo lejos que se esté del centro. */
    private static int crown(int lat, int y, int t) { return Math.min(t - 3, y + 7) - (lat <= 3 ? 0 : lat <= 6 ? 1 : 2); }

    private static boolean column(W w, Cols c, int k, int x, int z, List<int[]> rails, long seed) {
        double[] r = near(x, z, rails);
        if (r == null) return false;
        int h0 = c.h2[k], t = (int) r[1], h2 = grade(h0, r[0], t), y = Math.floorDiv(h2, 2), was = Math.floorDiv(h0, 2), diff = t - 1 - was;
        boolean deck = r[0] <= DECK + .3, flat = Math.abs(diff) <= 3, under = diff > 3;
        if (diff > 40 || diff < -14) return false; // un viaducto altísimo o un túnel hondo no estorban
        BlockState skin = w.get(x, was, z), top = skin.isAir() || rail(skin) || !W.ground(skin) || natural(skin) ? surface(c, k, x, was, z, seed) : skin;
        int roof = under ? crown(lateral(c, k), y, t) : flat ? t + 4 : y + 6;
        boolean open = true;
        for (int q = y + 1; q <= roof; q++) { BlockState s = w.get(x, q, z); if (rail(s)) open = false; }
        if (flat && deck) { // paso a nivel: asfalto a ras de los raíles
            if (rail(w.get(x, t, z))) return false;
            w.set(x, t - 1, z, surface(c, k, x, t, z, seed));
            for (int q = t; q <= t + 4; q++) if (!w.get(x, q, z).isAir()) w.set(x, q, z, B.AIR);
            return true;
        }
        if (!open) return false;
        boolean dug = false;
        for (int q = y + 1; q <= roof; q++) { BlockState s = w.get(x, q, z); if (!s.isAir() && !s.hasBlockEntity()) { w.set(x, q, z, B.AIR); dug = true; } }
        if (h2 != h0 || !W.ground(skin) || natural(skin)) {
            w.set(x, y, z, top);
            if ((h2 & 1) != 0) w.set(x, y + 1, z, c.kind[k] == Cols.WALK ? B.s("smooth_stone_slab") : c.kind[k] == Cols.ROAD && (c.aux[k] >>> 20) < 2 ? B.s("mud_brick_slab") : B.mix(CityGen.HALF).at(seed, x, y, z));
            dug = true;
        }
        if (under) { // la bóveda: siempre bajo la vía, y en el resto solo donde había terraplén
            BlockState s = w.get(x, roof + 1, z);
            if (deck) for (int q = roof + 1; q < t - 1; q++) w.set(x, q, z, stone(seed, x, q, z));
            else if (W.ground(s) && !rail(s)) w.set(x, roof + 1, z, stone(seed, x, roof + 1, z));
            if (deck && !W.ground(w.get(x, t - 1, z))) w.set(x, t - 1, z, "stone_bricks");
            face(w, x, roof + 1, z, lateral(c, k), seed);
        }
        for (int q = y - 1; q > y - (diff < -3 ? 2 : 4); q--) if (!W.ground(w.get(x, q, z)) && !rail(w.get(x, q, z))) w.set(x, q, z, "stone_bricks");
        return dug || under;
    }

    /** Las dovelas de la boca: donde la bóveda da al aire por delante. */
    private static void face(W w, int x, int y, int z, int lat, long seed) {
        if (!W.ground(w.get(x, y, z))) return;
        for (int d = 0; d < 4; d++) {
            int a = x + (d == 0 ? 1 : d == 1 ? -1 : 0), b = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
            if (w.in(a, b) && w.get(a, y, b).isAir() && w.get(a, y + 1, b).isAir()) { w.set(x, y, z, lat == 0 ? "chiseled_stone_bricks" : (lat & 1) == 0 ? "polished_andesite" : "stone_bricks"); return; }
        }
    }

    /** Estribos: la columna pegada a la calzada, de abajo hasta el arranque de la bóveda. */
    private static boolean wall(W w, Cols c, int side, int x, int z, List<int[]> rails, long seed) {
        double[] r = near(x, z, rails);
        if (r == null) return false;
        int t = (int) r[1], h2 = grade(c.h2[side], r[0], t), y = Math.floorDiv(h2, 2), was = Math.floorDiv(c.h2[side], 2), diff = t - 1 - was;
        if (diff > 40 || diff < -14 || Math.abs(diff) <= 3) return false;
        boolean deck = r[0] <= DECK + .3, any = false;
        int up = diff > 0 ? deck ? t - 2 : crown(8, y, t) + 2 : y + 1;
        for (int q = y - 2; q <= up; q++) {
            BlockState s = w.get(x, q, z);
            if (rail(s) || s.hasBlockEntity()) continue;
            if (W.ground(s) || deck && diff > 0 || diff < 0 && r[0] < 12 && q > y - 2) { w.set(x, q, z, diff < 0 && q == y + 1 ? B.s("stone_brick_wall") : stone(seed, x, q, z)); any = true; }
        }
        if (deck && diff > 0) for (int q = y - 3; q > y - 12 && !W.ground(w.get(x, q, z)); q--) w.set(x, q, z, stone(seed, x, q, z));
        return any;
    }

    private static boolean natural(BlockState s) { return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD); }

    private static BlockState stone(long seed, int x, int y, int z) { return B.mix("stone_bricks*6,cracked_stone_bricks*2,mossy_stone_bricks*2,andesite").at(seed, x, y, z); }

    private static BlockState surface(Cols c, int k, int x, int y, int z, long seed) {
        if (c.kind[k] == Cols.WALK) return B.s("smooth_stone");
        return c.kind[k] == Cols.ROAD && (c.aux[k] >>> 20) < 2 ? B.mix("coarse_dirt*3,gravel*2,dirt_path").at(seed, x, y, z) : B.mix(CityGen.ASPHALT[1]).at(seed, x, y, z);
    }

    /* ---------- apartaderos con un tren muerto ---------- */

    /** Dibuja en este chunk la parte que le toca de un tren abandonado junto a la vía. */
    public static void siding(ServerLevel l, LevelChunk ch, Convoy v, int sea) { ConvoyGen.run(new W(l, ch), v, sea); }

    private RailCross() {}
}
