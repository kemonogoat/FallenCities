package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Bajada a lo que está enterrado: caseta en la superficie y escalera cuadrada alrededor de un pilar, cerrada por los cuatro lados.
 * La capa g es la calle. La escalera baja 16 bloques por vuelta; si la hondura es 16n acaba en la esquina de la entrada y, si es 16n+8, en la opuesta.
 */
public final class Descent {
    public static final int W = 16, D = 18;
    /** Esquina del cuadro de 10x10 que baja, dentro del volumen. */
    public static final int OX = 3, OZ = 4, BOX = 10;

    /** La menor hondura válida que llega a h. */
    public static int depth(int h, boolean opposite) { int o = opposite ? 8 : 0; return Math.max(1, (h - o + 15) / 16) * 16 + o; }

    public static Vox make(long seed, Theme th) { return make(seed, 32, (seed & 1) == 1, th); }

    public static Vox make(long seed, int h, boolean mine, Theme th) {
        int g = h + 1;
        Vox v = new Vox(W, g + 16, D, g);
        Rand r = new Rand(seed ^ 0xDE5C);
        long s = r.next();
        B.Mix wall = B.mix(mine ? "stone*3,cobblestone*3,andesite*2,tuff" : "bricks*5,stone_bricks*2,mud_bricks*2,granite"), floor = B.mix(mine ? "spruce_planks*4,stripped_spruce_wood,oak_planks" : "stone_bricks*4,cracked_stone_bricks*2,polished_andesite");
        String step = mine ? "spruce_stairs" : "stone_brick_stairs", post = mine ? "stripped_spruce_log" : "chiseled_stone_bricks";
        for (int y = 0; y <= g; y++) for (int i = 0; i < BOX; i++) for (int j = 0; j < BOX; j++) {
            int x = OX + i, z = OZ + j, a = i - 1, b = j - 1, rel = g - y;
            BlockState q;
            if (y == 0 || i == 0 || j == 0 || i == BOX - 1 || j == BOX - 1) q = wall.at(s, x, y, z);
            else if (a >= 2 && a <= 5 && b >= 2 && b <= 5) q = (a == 2 || a == 5) && (b == 2 || b == 5) ? B.s(post) : wall.at(s, x, y, z);
            else if (rel == h) q = floor.at(s, x, y, z);
            else q = ring(a, b, rel, h, step, floor, s, x, y, z);
            v.set(x, y, z, q);
        }
        // una luz en cada descansillo, encajada en la pared
        for (int c = 0; c * 4 <= h; c++) {
            int k = c & 3, x = OX + (k == 0 || k == 3 ? 0 : BOX - 1), z = OZ + (k < 2 ? 1 : BOX - 2), y = g - c * 4 + 3;
            if (y < g && r.chance(.6)) v.set(x, y, z, mine ? "ochre_froglight" : "shroomlight");
            else if (r.chance(.4)) v.set(x + (k == 0 || k == 3 ? 1 : -1), g - c * 4 + 1, z, r.pick("cobweb", "candle[candles=2]", "skeleton_skull"));
        }
        boolean far = h % 16 == 8; // salida de abajo
        int dz = far ? OZ + BOX - 1 : OZ, dx = far ? OX + BOX - 3 : OX + 1;
        v.fill(dx, 2, dz, dx + 1, 4, dz, B.AIR);
        if (mine) shed(v, r, s, g); else kiosk(v, r, s, g);
        v.fill(OX + 1, g + 1, OZ, OX + 2, g + 3, OZ, B.AIR);
        for (int a = 0; a < 2; a++) v.set(OX + 1 + a, g + 1, OZ + 3, mine ? "spruce_fence" : "iron_bars"); // el hueco que queda junto al primer descansillo
        for (int y = g + 1; y <= g + 3; y++) for (int a = 3; a < 7; a++) for (int b = 3; b < 7; b++) v.set(OX + a, y, OZ + b, (a == 3 || a == 6) && (b == 3 || b == 6) ? B.s(post) : wall.at(s, a, y, b)); // el pilar sigue: que no se pueda pisar encima
        Finish.connect(v);
        return v;
    }

    /** Un peldaño por bloque y un descansillo en cada esquina. */
    private static BlockState ring(int a, int b, int rel, int h, String step, B.Mix floor, long s, int x, int y, int z) {
        int side = b < 2 && a >= 2 && a <= 5 ? 0 : a >= 6 && b >= 2 && b <= 5 ? 1 : b >= 6 && a >= 2 && a <= 5 ? 2 : a < 2 && b >= 2 && b <= 5 ? 3 : -1;
        if (side < 0) {
            int c = b < 2 ? a < 2 ? 0 : 1 : a < 2 ? 3 : 2;
            return rel % 16 == c * 4 ? floor.at(s, x, y, z) : B.AIR;
        }
        int k = side == 0 ? a - 2 : side == 1 ? b - 2 : side == 2 ? 5 - a : 5 - b, at = side * 4 + k;
        Direction up = side == 0 ? Direction.WEST : side == 1 ? Direction.NORTH : side == 2 ? Direction.EAST : Direction.SOUTH;
        if (rel % 16 == at) return B.f(step, up);
        return rel > at && (rel - 1) % 16 == at ? floor.at(s, x, y, z) : B.AIR;
    }

    private static void base(Vox v, B.Mix floor, B.Mix wall, long s, int g) {
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            if (x >= OX && x < OX + BOX && z >= OZ && z < OZ + BOX) continue;
            for (int y = g - 3; y < g; y++) v.set(x, y, z, wall.at(s, x, y, z));
            v.set(x, g, z, floor.at(s, x, g, z));
        }
        v.fill(0, g + 1, 0, W - 1, g + 15, D - 1, B.AIR);
    }

    /** Edificio bajo de ladrillo con una cúpula sobre la escalera. */
    private static void kiosk(Vox v, Rand r, long s, int g) {
        B.Mix wall = B.mix("bricks*5,granite,mud_bricks,cut_sandstone*2"), trim = B.mix("smooth_sandstone*4,cut_sandstone*2,chiseled_sandstone");
        base(v, B.mix("smooth_stone*3,polished_andesite*2,stone_bricks"), B.mix("stone_bricks*3,cobblestone"), s, g);
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            boolean rim = x == 0 || z == 0 || x == W - 1 || z == D - 1, corner = (x < 2 || x > W - 3) && (z < 2 || z > D - 3), box = x >= OX && x < OX + BOX && z >= OZ && z < OZ + BOX && (x == OX || z == OZ || x == OX + BOX - 1 || z == OZ + BOX - 1);
            for (int y = 1; y <= 5; y++) if (rim) v.set(x, g + y, z, corner || y % 3 == 0 ? trim.at(s, x, y, z) : wall.at(s, x, y, z)); else if (box) v.set(x, g + y, z, wall.at(s, x, y, z));
            double d = Math.hypot(x - 7.5, z - 8.5);
            if (d > 5) v.set(x, g + 6, z, rim ? trim.at(s, x, 6, z) : B.s("smooth_sandstone_slab"));
            if (rim && (x + z) % 2 == 0) v.set(x, g + 7, z, "smooth_sandstone_slab");
            for (int y = 6; y < 13; y++) { double e = Math.sqrt(d * d + (y - 6.) * (y - 6.) * .8); if (e <= 5.9 && e > 4.7) v.set(x, g + y, z, y == 6 ? trim.at(s, x, y, z) : B.mix("weathered_cut_copper*8,oxidized_cut_copper,weathered_copper*2").at(s, x, y, z)); }
        }
        v.set(7, g + 12, 8, "lightning_rod"); v.set(8, g + 12, 8, "weathered_cut_copper");
        for (int x = 6; x <= 9; x++) for (int y = 1; y <= 4; y++) v.set(x, g + y, 0, x > 6 && x < 9 && y < 4 ? B.AIR : trim.at(s, x, y, 0));
        for (int z = 6; z <= 12; z += 3) for (int x : new int[]{0, W - 1}) v.fill(x, g + 2, z, x, g + 3, z, "iron_bars");
        v.set(12, g + 1, 2, "barrel[facing=up]"); v.set(4, g + 5, 2, "lantern[hanging=true]"); v.set(13, g + 1, 2, "spruce_stairs[facing=east]");
        Finish.blast(v, r, r.pick(1, 14), g + 5, r.d(3, 14), r.d(1.5, 2.6));
    }

    /** Caseta de mina con su castillete. */
    private static void shed(Vox v, Rand r, long s, int g) {
        B.Mix plank = B.mix("spruce_planks*4,dark_oak_planks,stripped_spruce_wood"), tin = B.mix("weathered_cut_copper*2,exposed_cut_copper*2,oxidized_cut_copper");
        base(v, B.mix("gravel*2,coarse_dirt*2,cobblestone"), B.mix("cobblestone*3,stone"), s, g);
        for (int x = 1; x < W - 1; x++) for (int z = 1; z < D - 1; z++) {
            boolean rim = x == 1 || z == 1 || x == W - 2 || z == D - 2, corner = (x == 1 || x == W - 2) && (z == 1 || z == D - 2 || z == OZ + 4), box = x >= OX && x < OX + BOX && z >= OZ && z < OZ + BOX && (x == OX || z == OZ || x == OX + BOX - 1 || z == OZ + BOX - 1);
            for (int y = 1; y <= 4; y++) if (corner) v.set(x, g + y, z, "spruce_log"); else if (rim) v.set(x, g + y, z, y == 1 ? B.s("cobblestone") : plank.at(s, x, y, z)); else if (box) v.set(x, g + y, z, B.s(y < 2 ? "cobblestone" : "spruce_planks"));
            if (!(x > 5 && x < 10 && z > 6 && z < 11) && Rand.at(s, x, 9, z) > .06) v.set(x, g + 5, z, tin.at(s, x, 5, z));
        }
        // castillete: cuatro patas, travesaños y la polea
        for (int y = 1; y <= 13; y++) for (int x : new int[]{5, 10}) for (int z : new int[]{6, 11}) if (y >= 5) v.set(x, g + y, z, "stripped_dark_oak_log");
        for (int y = 9; y <= 13; y += 4) { v.fill(6, g + y, 6, 9, g + y, 6, "stripped_dark_oak_log[axis=x]"); v.fill(6, g + y, 11, 9, g + y, 11, "stripped_dark_oak_log[axis=x]"); v.fill(5, g + y, 7, 5, g + y, 10, "stripped_dark_oak_log[axis=z]"); v.fill(10, g + y, 7, 10, g + y, 10, "stripped_dark_oak_log[axis=z]"); }
        v.fill(6, g + 13, 8, 9, g + 13, 9, "stripped_dark_oak_log[axis=x]");
        v.set(7, g + 14, 8, "create:large_cogwheel[axis=x]|iron_block"); v.set(8, g + 14, 8, "create:shaft[axis=x]|chain[axis=x]");
        for (int y = 6; y < 13; y++) v.set(7, g + y, 8, "chain");
        for (int x = 6; x <= 9; x++) for (int y = 1; y <= 4; y++) v.set(x, g + y, 1, x > 6 && x < 9 && y < 4 ? B.AIR : B.s("stripped_dark_oak_log"));
        v.fill(7, g + 1, 0, 8, g + 1, 0, B.AIR);
        for (int z = 0; z <= 3; z++) v.set(9, g + 1, z == 1 ? 2 : z, z == 1 ? "air" : "rail");
        v.set(9, g + 1, 1, "stripped_dark_oak_log");
        v.set(12, g + 1, 2, "barrel[facing=up]"); v.set(12, g + 2, 2, "lantern"); v.set(3, g + 1, 2, "crafting_table");
        if (r.chance(.6)) Finish.blast(v, r, r.pick(2, 13), g + 4, r.d(4, 14), r.d(1.5, 2.4));
    }

    private Descent() {}
}
