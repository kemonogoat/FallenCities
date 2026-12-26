package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Cisterna de columnas: diez naves por ocho con bóvedas de arista de ladrillo sobre el agua, pasarelas, y dos columnas apoyadas en cabezas de piedra.
 * En el centro queda el pilar por el que baja {@link Descent}. La capa g es la de las pasarelas.
 */
public final class Cistern {
    public static final int W = 86, D = 70, G = 5, H = 26;
    /** Columnas cada BAY bloques, arranque de los arcos y esquina del pilar de la escalera. */
    private static final int BAY = 8, SPRING = 15, PX = 38, PZ = 30;
    private static final B.Mix VAULT = B.mix("bricks*9,granite*2,orange_terracotta*2,mud_bricks*2,cut_sandstone"), WALL = B.mix("bricks*5,mud_bricks*3,granite*2,cut_sandstone"), BED = B.mix("stone_bricks*4,cracked_stone_bricks*2,mossy_stone_bricks*2,prismarine_bricks"),
            DECK = B.mix("polished_deepslate*3,deepslate_tiles*3,gray_concrete"), SHAFT = B.mix("calcite*7,polished_diorite*2,smooth_quartz"), FOOT = B.mix("dripstone_block*3,mossy_cobblestone,mud_bricks,smooth_sandstone");

    private final Vox v = new Vox(W, H, D, G);
    private final Rand r;
    private final long s;

    private Cistern(long seed) { r = new Rand(seed); s = r.next(); }

    public static Vox make(long seed, Theme th) { return new Cistern(seed).build(); }

    private Vox build() {
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            boolean in = x > 2 && z > 2 && x < W - 3 && z < D - 3;
            int top = in ? ceiling(x, z) : 0;
            for (int y = 0; y < H; y++) v.set(x, y, z, !in ? WALL.at(s, x, y, z) : y < 2 ? B.s("stone") : y == 2 ? BED.at(s, x, y, z) : y < G ? B.s("water") : y < top ? B.AIR : y > top + 2 ? B.s("stone") : VAULT.at(s, x, y, z));
        }
        for (int i = 0; i <= 10; i++) for (int k = 0; k <= 8; k++) column(3 + i * BAY, 3 + k * BAY, i, k);
        walks();
        lights();
        details();
        Finish.connect(v);
        return v;
    }

    /** Altura de la bóveda: la mayor de los dos cañones que se cruzan; en las líneas de columnas, un nervio. */
    private int ceiling(int x, int z) {
        double a = Math.abs(Math.floorMod(x - 3, BAY) - 3.5), b = Math.abs(Math.floorMod(z - 3, BAY) - 3.5);
        double q = Math.max(arc(a), arc(b));
        return SPRING + (int) Math.round(q) - (Math.max(a, b) > 3 ? 1 : 0) + 1;
    }

    private static double arc(double t) { return Math.sqrt(Math.max(0, 16 - t * t)) * 1.35; }

    private boolean pier(int x, int z, int m) { return x >= PX - m && x < PX + Descent.BOX + m && z >= PZ - m && z < PZ + Descent.BOX + m; }

    /** Fuste de 2x2 con basa y capitel; (cx,cz) es la casilla alta de las cuatro. Las de los muros son medias columnas. */
    private void column(int cx, int cz, int i, int k) {
        if (pier(cx, cz, 0) || pier(cx - 1, cz - 1, 0)) return;
        boolean edge = i == 0 || i == 10 || k == 0 || k == 8;
        boolean head = !edge && k == 7 && (i == 2 || i == 7), carved = r.chance(.12);
        for (int x = cx - 2; x <= cx + 1; x++) for (int z = cz - 2; z <= cz + 1; z++) {
            if (x < 3 || z < 3 || x >= W - 3 || z >= D - 3) continue;
            boolean core = x >= cx - 1 && x <= cx && z >= cz - 1 && z <= cz, corner = (x == cx - 2 || x == cx + 1) && (z == cz - 2 || z == cz + 1);
            Direction in = x == cx - 2 ? Direction.EAST : x == cx + 1 ? Direction.WEST : z == cz - 2 ? Direction.SOUTH : Direction.NORTH;
            if (core) for (int y = 3; y <= SPRING + 3; y++) v.set(x, y, z, y < 7 ? FOOT.at(s, x, y, z) : y == 10 ? B.s("cut_sandstone") : carved && y < 13 ? B.s("chiseled_quartz_block") : SHAFT.at(s, x, y, z));
            else {
                if (!head) { v.set(x, 3, z, FOOT.at(s, x, 3, z)); if (!corner) v.set(x, 4, z, B.set(B.f("sandstone_stairs", in), "waterlogged", "true")); }
                if (!corner) v.set(x, SPRING - 1, z, B.set(B.f("quartz_stairs", in), "half", "top"));
                v.set(x, SPRING, z, corner ? "chiseled_sandstone" : "chiseled_quartz_block");
                v.set(x, SPRING + 1, z, VAULT.at(s, x, SPRING + 1, z));
            }
        }
        if (head) medusa(cx, cz, i == 2);
    }

    /** Cabeza de piedra bajo la columna, una boca abajo y la otra de lado, con la melena de serpientes alrededor. */
    private void medusa(int cx, int cz, boolean over) {
        B.Mix skin = B.mix("calcite*3,polished_diorite,smooth_quartz"), snake = B.mix("mossy_cobblestone*2,prismarine,cobblestone");
        for (int x = cx - 3; x <= cx + 2; x++) for (int y = 3; y <= 8; y++) for (int z = cz - 3; z <= cz + 1; z++) {
            boolean face = x >= cx - 2 && x <= cx + 1 && y >= 3 && y <= 7 && z >= cz - 3;
            if (face) v.set(x, y, z, skin.at(s, x, y, z)); else if (Rand.at(s ^ 5, x, y, z) < .62) v.set(x, y, z, snake.at(s, x, y, z));
        }
        int z = cz - 3, eye = over ? 5 : 6;
        for (int x : new int[]{cx - 2, cx + 1}) v.set(x, eye, z, "chiseled_deepslate");
        v.set(cx - 1, over ? 6 : 5, z - 1, B.f("quartz_stairs", Direction.SOUTH)); v.set(cx, over ? 6 : 5, z - 1, B.f("quartz_stairs", Direction.SOUTH)); // nariz
        v.fill(cx - 1, over ? 7 : 4, z, cx, over ? 7 : 4, z, "deepslate_tiles"); // boca
    }

    private boolean deck(int x, int z) {
        if (x < 3 || z < 3 || x >= W - 3 || z >= D - 3 || pier(x, z, 0)) return false;
        if (pier(x, z, 2)) return true;
        boolean along = x >= 13 && x <= 72;
        if (along && (z >= 21 && z <= 23 || z >= 46 && z <= 48)) return true; // las dos pasarelas largas
        if (z >= 21 && z <= 48 && (x >= 13 && x <= 15 || x >= 70 && x <= 72)) return true;
        if (x >= 38 && x <= 40 && z >= 23 && z < PZ || x >= 45 && x <= 47 && z >= PZ && z <= 46) return true; // del pilar a cada una
        if (x >= 29 && x <= 32 && z >= 46 && z <= 61 || x >= 53 && x <= 56 && z >= 46 && z <= 61) return true; // hasta las cabezas
        if (z >= 58 && z <= 60 && x >= 15 && x <= 66) return true;
        return x >= 5 && x <= 10 && z >= 29 && z <= 40 || x >= 75 && x <= 81 && z >= 29 && z <= 40 || z >= 33 && z <= 35 && (x > 9 && x < 14 || x > 71 && x < 76); // plataformas
    }

    private boolean gone(int x, int z) { return !pier(x, z, 2) && Noise.fbm(s ^ 77, x / 4.5, z / 4.5) > .76; }

    private void walks() {
        for (int x = 3; x < W - 3; x++) for (int z = 3; z < D - 3; z++) {
            if (!deck(x, z)) continue;
            boolean core = v.solid(x, 6, z);
            if (core) continue;
            if (gone(x, z)) { if (r.chance(.4)) v.set(x, 3, z, "polished_deepslate"); continue; }
            v.set(x, G, z, DECK.at(s, x, G, z));
            if ((x + z) % 7 == 0) v.set(x, G - 1, z, "deepslate_tile_wall[waterlogged=true]");
            boolean rim = false;
            for (Direction d : Direction.Plane.HORIZONTAL) { int a = x + d.getStepX(), b = z + d.getStepZ(); if (!deck(a, b) && !pier(a, b, 0) && !v.solid(a, 6, b)) rim = true; }
            if (rim && Noise.fbm(s ^ 78, x / 5., z / 5.) < .6) v.set(x, G + 1, z, "iron_bars");
        }
        // peldaños para salir del agua
        for (int[] p : new int[][]{{24, 20, 0}, {60, 20, 0}, {24, 49, 1}, {60, 49, 1}, {12, 27, 2}, {73, 43, 3}}) {
            Direction in = p[2] == 0 ? Direction.SOUTH : p[2] == 1 ? Direction.NORTH : p[2] == 2 ? Direction.EAST : Direction.WEST;
            for (int k = 0; k < 2; k++) {
                int x = p[0] + (p[2] < 2 ? k : 0), z = p[1] + (p[2] < 2 ? 0 : k);
                v.set(x, 4, z, B.set(B.f("stone_brick_stairs", in), "waterlogged", "true")); v.set(x, 3, z, "stone_bricks");
                v.set(x + in.getStepX(), G, z + in.getStepZ(), "polished_deepslate"); v.set(x + in.getStepX(), G + 1, z + in.getStepZ(), B.AIR);
            }
        }
    }

    /** Focos hundidos y al pie de algunas columnas; muchos ya no funcionan. */
    private void lights() {
        for (int i = 0; i < 10; i++) for (int k = 0; k < 8; k++) {
            int x = 6 + i * BAY, z = 6 + k * BAY;
            if (pier(x, z, 1)) continue;
            if (r.chance(.62)) v.set(x + r.i(0, 1), 2, z + r.i(0, 1), "sea_lantern");
            if (i > 0 && k > 0 && r.chance(.5)) { int cx = 3 + i * BAY, cz = 3 + k * BAY; if (!pier(cx, cz, 1) && !pier(cx - 1, cz - 1, 1)) v.set(cx + (r.chance(.5) ? 1 : -2), SPRING, cz + (r.chance(.5) ? 1 : -2), r.chance(.5) ? "shroomlight" : "ochre_froglight"); }
        }
    }

    private void details() {
        Rooms m = new Rooms(v, r.fork(3));
        // barca varada, sacos y cajas en las plataformas
        m.loot(6, G + 1, 31, "cistern"); m.loot(7, G + 1, 31, "cistern"); m.loot(80, G + 1, 38, "cistern"); m.loot(79, G + 1, 31, "cistern");
        m.loot(31, G + 1, 61, "cistern"); m.loot(55, G + 1, 61, "cistern"); m.loot(16, 3, 64, "cistern"); m.loot(67, 3, 6, "cistern"); // las dos últimas, en el fondo
        for (int[] p : new int[][]{{7, 37}, {78, 34}, {30, 57}}) if (v.empty(p[0], G + 1, p[1])) m.spawner(p[0], G + 1, p[1], Mobs.Kind.SEWER);
        for (int k = 0; k < 26; k++) { // colgajos, estalactitas y nenúfares
            int x = r.i(5, W - 6), z = r.i(5, D - 6), y = G;
            if (pier(x, z, 1)) continue;
            while (y < H && !v.solid(x, y, z)) y++;
            if (y > G + 6 && y < H) v.set(x, y - 1, z, r.pick("pointed_dripstone[vertical_direction=down,thickness=tip]", "hanging_roots", "cobweb"));
            if (v.get(x, 4, z) == B.s("water") && v.empty(x, G, z)) v.set(x, G, z, "lily_pad");
        }
        for (int k = 0; k < 3; k++) { // derrumbes de bóveda
            int x = r.i(8, W - 9), z = r.i(6, 18);
            for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) {
                double d = Math.hypot(a, b) + Rand.at(s, x + a, z + b);
                if (d > 4 || x + a < 3 || z + b < 3) continue;
                int top = ceiling(x + a, z + b);
                if (d < 3.2) for (int y = top; y < Math.min(H - 2, top + 2); y++) if (!v.empty(x + a, y, z + b)) v.set(x + a, y, z + b, B.AIR);
                for (int y = 3; y < 7 - d * 1.1 + Rand.at(s ^ 9, x + a, z + b) * 1.5; y++) if (!v.solid(x + a, y, z + b)) v.set(x + a, y, z + b, VAULT.at(s, x + a, y, z + b));
            }
        }
    }
}
