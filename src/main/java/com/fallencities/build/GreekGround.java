package com.fallencities.build;

import com.fallencities.plan.Isles;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Suelo de las islas griegas, columna a columna: roca, prados, playas, terrazas encaladas, calles, muros ondulados y puentes. Alturas y direcciones, las del plano. */
public final class GreekGround {
    public interface Put { void set(int u, int y, int v, BlockState s); }

    private static final String[] SIDE = {"east", "south", "west", "north"};
    private static final B.Mix ROCK = B.mix("stone*5,andesite*4,tuff"), PALE = B.mix("diorite*3,calcite*3,stone*2,andesite"), DARK = B.mix("andesite*3,cobblestone*3,stone*2,tuff"),
        WET = B.mix("cobblestone*3,mossy_cobblestone*2,andesite*2,gravel"), BED = B.mix("stone*2,gravel*3,sand*2,andesite"), SAND = B.mix("sand*7,gravel,sandstone"),
        TURF = B.mix("grass_block*9,coarse_dirt,moss_block"), DRY = B.mix("coarse_dirt*3,grass_block*3,gravel,stone,rooted_dirt"),
        WHITE = B.mix("white_concrete*15,calcite"), WORN = B.mix("calcite*4,white_concrete*5,light_gray_concrete,diorite"),
        FLAG = B.mix("polished_diorite*7,calcite*5,smooth_stone,white_concrete*2"), ROAD = B.mix("polished_andesite*5,andesite*4,smooth_stone*3,cobblestone"),
        QUAY = B.mix("stone_bricks*5,polished_andesite*4,cracked_stone_bricks,andesite*2"), WALL = B.mix("stone_bricks*5,cobblestone*2,mossy_stone_bricks*2,cracked_stone_bricks"),
        FLOWER = B.mix("short_grass*8,fern,oxeye_daisy,poppy,azure_bluet,cornflower,dandelion"), SCRUB = B.mix("short_grass*5,dead_bush*2,fern");

    /** Cal, con desconchones por manchas. */
    public static BlockState white(long s, int x, int y, int z) { return (Noise.n3(s ^ 0x3A, x * .23, y * .3, z * .23) > .71 ? WORN : WHITE).at(s, x, y, z); }

    private static BlockState rock(long s, int x, int y, int z) {
        double n = Noise.n3(s ^ 0x4B, x * .16, y * .055, z * .16) * .7 + Noise.n2(s ^ 0x4C, (x + z) * .04, y * .28) * .3; // vetas de pie y algo de estrato
        return (y < -2 ? BED : y < 2 ? WET : n > .6 ? PALE : n < .4 ? DARK : ROCK).at(s, x, y, z);
    }

    /** Dibuja la columna (u, v). bed = último bloque del fondo que ya hay. */
    public static void column(Isles p, int u, int v, int bed, Put o) {
        int y = p.y(u, v), k = p.kind(u, v);
        long s = p.seed;
        boolean town = k != Isles.WILD && k != Isles.MOLE;
        if (y > bed) {
            int low = 999, high = -999;
            for (int d = 0; d < 4; d++) { int a = p.y(u + Isles.DX[d], v + Isles.DZ[d]); low = Math.min(low, a); high = Math.max(high, a); }
            int land = Math.min(p.land(u, v), y);
            for (int q = bed + 1; q < y; q++) o.set(u, q, v, q > land && town && (y < p.ky || q > y - 6) ? k == Isles.QUAY || y == 1 && q < 0 ? WALL.at(s, u, q, v) : white(s, u, q, v) : q <= low - 1 && q < y - 3 ? STONE : town && q > low && q > y - 7 ? white(s, u, q, v) : rock(s, u, q, v));
            surface(p, u, v, y, k, low, high, o);
        }
        for (Isles.Bridge b : p.bridges) { int[] c = b.at(u, v); if (c != null) bridge(p, b, c[0], c[1], u, v, Math.max(y, bed), o); }
        for (Isles.Pier b : p.piers) if (Math.abs(u - b.u()) <= 1 && v <= b.v() && v > b.v() - b.n()) pier(p, b, u, v, bed, o);
    }

    private static final BlockState STONE = B.s("stone");

    private static void surface(Isles p, int u, int v, int y, int k, int low, int high, Put o) {
        long s = p.seed;
        double n = Noise.fbm(s ^ 0x5C, u / 9., v / 9.), q = Rand.at(s ^ 0x5D, u, v);
        switch (k) {
            case Isles.WILD -> {
                int fall = y - low;
                if (y < 0) { o.set(u, y, v, fall > 2 ? rock(s, u, y, v) : p.shore(u, v) > -9 && n > .3 ? SAND.at(s, u, y, v) : BED.at(s, u, y, v)); return; }
                boolean beach = y <= 1 && fall < 2;
                if (beach) { o.set(u, y, v, SAND.at(s, u, y, v)); return; }
                if (fall > 2 || high - low > 3 || n > .68) { o.set(u, y, v, rock(s, u, y, v)); if (fall < 5 && q < .06) o.set(u, y + 1, v, B.s("mossy_cobblestone_slab")); return; }
                BlockState t = (fall == 2 || n > .56 ? DRY : TURF).at(s, u, y, v);
                o.set(u, y, v, t);
                if (t.is(net.minecraft.tags.BlockTags.DIRT)) {
                    if (q < .34) o.set(u, y + 1, v, (n > .5 ? SCRUB : FLOWER).at(s, u, y + 1, v));
                    else if (q > .985) o.set(u, y + 1, v, B.s(q > .993 ? "flowering_azalea_leaves[persistent=true]" : "oak_leaves[persistent=true]"));
                }
            }
            case Isles.MOLE -> o.set(u, y, v, QUAY.at(s, u, y, v));
            case Isles.STAIR -> o.set(u, y, v, B.s((q < .82 ? "quartz_stairs" : q < .92 ? "diorite_stairs" : "polished_diorite_stairs") + "[facing=" + SIDE[p.turn(u, v)] + "]"));
            case Isles.FLANK -> { o.set(u, y, v, white(s, u, y, v)); o.set(u, y + 1, v, B.s("smooth_quartz_slab")); }
            case Isles.GARDEN -> {
                BlockState t = TURF.at(s, u, y, v);
                o.set(u, y, v, t);
                if (!p.kept(u, v) && !wall(p, u, v, y, k, o) && q < .45) o.set(u, y + 1, v, FLOWER.at(s, u, y + 1, v));
            }
            case Isles.HOUSE -> o.set(u, y, v, white(s, u, y, v));
            default -> {
                boolean rim = false;
                if (k == Isles.STREET) for (int d = 0; d < 4; d++) { int e = p.kind(u + Isles.DX[d], v + Isles.DZ[d]); rim |= e != Isles.STREET && e != Isles.STAIR && e != Isles.PLAZA && e != Isles.QUAY; }
                o.set(u, y, v, k == Isles.QUAY || y == 1 && k == Isles.STREET && !rim ? QUAY.at(s, u, y, v) : rim ? white(s, u, y, v) : k == Isles.STREET ? ROAD.at(s, u, y, v) : FLAG.at(s, u, y, v));
                if (k != Isles.QUAY && !p.kept(u, v)) wall(p, u, v, y, k, o);
            }
        }
    }

    /** Muro ondulado en los bordes con caída: sube y baja medio bloque cada vez. */
    private static boolean wall(Isles p, int u, int v, int y, int k, Put o) {
        for (Isles.Bridge b : p.bridges) { int[] c = b.at(u, v); if (c != null && Math.abs(c[1]) < 2) return false; } // la boca de un puente queda abierta
        boolean drop = false, out = false;
        for (int d = 0; d < 4; d++) {
            int a = u + Isles.DX[d], b = v + Isles.DZ[d], e = p.kind(a, b), t = p.y(a, b);
            if (e == Isles.STAIR || e == Isles.FLANK) { if (Math.abs(t - y) <= 1 && e == Isles.STAIR) return false; }
            if (e == Isles.HOUSE) t += 4;
            if (k == Isles.TOP && e == Isles.WILD) t = y - 2;
            if (y - t >= 2) { drop = true; out |= e == Isles.WILD; }
        }
        if (!drop) return false;
        if (p.kept(u, v)) return true;
        double w = (Math.sin((u + v) * .42) + Math.sin((u - v) * .42)) * .5; // la onda corre a lo largo del muro sea cual sea su rumbo
        int half = 2 + (out ? (int) Math.round((w + 1) * 1.3) : w > .55 ? 1 : 0);
        if (Noise.n2(p.seed ^ 0x6E, u / 5., v / 5.) > .83) half = Rand.at(p.seed ^ 0x6F, u, v) < .5 ? 1 : 0; // trozos caídos
        for (int q = 0; q < half / 2; q++) o.set(u, y + 1 + q, v, white(p.seed, u, y + 1 + q, v));
        if (half % 2 == 1) o.set(u, y + 1 + half / 2, v, B.s("smooth_quartz_slab"));
        return true;
    }

    private static void bridge(Isles p, Isles.Bridge b, int i, int j, int u, int v, int ground, Put o) {
        long s = p.seed;
        boolean land = i < b.i0() || i > b.i1();
        int y = b.deck(i);
        if (land) return;
        double len = b.i1() - b.i0() + 1, span = len / b.arches(), t = (i - b.i0() + .5) % span - span / 2, half = span / 2 - 1.3;
        double rise = Math.min(8, half * .95);
        int under = Math.abs(t) >= half ? ground : (int) Math.round(y - 2 - rise * (1 - Math.sqrt(1 - t * t / half / half)) - .3);
        for (int q = Math.max(ground, Math.min(under, y - 1)) + 1; q < y; q++) o.set(u, q, v, q < 1 ? WALL.at(s, u, q, v) : white(s, u, q, v));
        if (Math.abs(j) == 2) {
            o.set(u, y, v, white(s, u, y, v));
            boolean gone = Noise.n2(s ^ 0x71, i / 4., j) > .86;
            if (!gone) { o.set(u, y + 1, v, white(s, u, y + 1, v)); if (Math.abs(t) > half) o.set(u, y + 2, v, B.s("smooth_quartz_slab")); }
            return;
        }
        int a = b.deck(i - 1), c = b.deck(i + 1), d = b.dir();
        if (a < y) o.set(u, y, v, B.s("quartz_stairs[facing=" + SIDE[d] + "]")); else if (c < y) o.set(u, y, v, B.s("quartz_stairs[facing=" + SIDE[d + 2 & 3] + "]")); else o.set(u, y, v, ROAD.at(s, u, y, v));
        for (int q = 1; q < 4; q++) if (ground >= y + q) o.set(u, y + q, v, B.AIR);
    }

    private static void pier(Isles p, Isles.Pier b, int u, int v, int bed, Put o) {
        int n = b.v() - v, j = Math.abs(u - b.u());
        long s = p.seed;
        if (n > 4 && Rand.at(s ^ 0x72, u, v) < .05 && j == 1) return; // tablas que faltan
        o.set(u, 1, v, B.s(Rand.at(s ^ 0x73, u, v) < .75 ? "spruce_planks" : "stripped_spruce_wood[axis=x]"));
        if (j == 1 && (n % 5 == 2 || n == b.n() - 1)) for (int q = bed + 1; q < 3; q++) if (q != 1) o.set(u, q, v, B.s("stripped_spruce_log" + (q < 0 ? "|spruce_log" : "")));
    }

    static Direction dir(int d) { return Direction.byName(SIDE[d]); }

    private GreekGround() {}
}
