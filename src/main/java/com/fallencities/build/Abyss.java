package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/**
 * Pozo sin fondo: un tubo de 20 bloques de radio que atraviesa el lecho del mundo. Una rampa tallada en la pared baja dando vueltas, con cuartos
 * excavados a los lados, y arriba queda la obra abandonada. El tubo lo vacía gen/AbyssGen; aquí está lo que se pone alrededor.
 */
public final class Abyss {
    /** Lado del recinto, radio del tubo, borde de fuera de la rampa y bloques que baja por vuelta. */
    public static final int S = 68, R = 20, OUT = 24;
    private static final double DROP = 34;
    /** Capa, contando desde el fondo del mundo, en la que acaba la rampa. */
    private static final int LAST = 8;
    private static final String[] BARS = {"iron_bars", "iron_bars", "createdeco:industrial_iron_bars|iron_bars"};

    private final Vox v;
    private final Rand r;
    private final Rooms m;
    private final int g;
    private final long seed;
    private final double end;
    private final boolean[] open = new boolean[S * S];

    private Abyss(long seed, int g) {
        this.seed = seed; this.g = g;
        v = new Vox(S, g + 46, S, g);
        r = new Rand(seed); m = new Rooms(v, r.fork(1));
        end = (g - LAST) / DROP;
    }

    /** Distancia al eje del tubo de una columna del plano. */
    public static double radius(int u, int w) { return Math.hypot(u - S / 2 + .5, w - S / 2 + .5); }

    /** Todo menos el hueco, con la capa 0 en el fondo del mundo y el suelo en la capa g. El frente mira al norte. */
    public static Vox make(long seed, int g) {
        Abyss a = new Abyss(seed, g);
        a.ground();
        a.ramp();
        a.rooms(a.r.fork(2));
        a.rails();
        a.site(a.r.fork(3));
        Finish.connect(a.v);
        return a.v;
    }

    /** Vueltas desde la entrada, en el sentido del reloj: de 0 a 1. */
    private static double turn(int u, int w) { double t = Math.atan2(u - S / 2 + .5, S / 2 - .5 - w) / (2 * Math.PI); return t < 0 ? t + 1 : t; }

    /** Altura de la rampa en medios bloques. */
    private int high(double t) { return (int) Math.round(2 * (g - Math.min(t, end) * DROP)); }

    private void ground() {
        B.Mix yard = B.mix("gravel*4,coarse_dirt*3,andesite,packed_mud"), slab = B.mix("smooth_stone*3,gray_concrete*2,andesite,cracked_stone_bricks");
        for (int w = 0; w < S; w++) for (int u = 0; u < S; u++) {
            double d = radius(u, w);
            if (d < R) continue;
            if (d < R + 1) v.set(u, g, w, (int) (turn(u, w) * 72) % 2 == 0 ? "yellow_concrete" : "black_concrete");
            else if (d < OUT + 2 || u >= 30 && u <= 37 && w < 12) v.set(u, g, w, slab.at(seed, u, 0, w));
            else v.set(u, g, w, yard.at(seed, u, 0, w));
        }
    }

    private void ramp() {
        B.Mix floor = B.mix("smooth_stone*3,polished_andesite*2,andesite*2,gravel,cobblestone"), deep = B.mix("polished_deepslate*2,deepslate_tiles*2,cobbled_deepslate*2,smooth_basalt,cracked_deepslate_tiles");
        for (int w = 0; w < S; w++) for (int u = 0; u < S; u++) {
            double d = radius(u, w);
            if (d < R || d >= OUT) continue;
            for (double t = turn(u, w); t < end + .06; t++) {
                int h = high(t), y = h >> 1, roof = y + 5;
                boolean half = (h & 1) != 0, low = y < g * .45, edge = d < R + 1;
                String lip = (int) (t * 72) % 2 == 0 ? "yellow_concrete" : "black_concrete";
                if (roof >= g - 1) { roof = g + 1; open[w * S + u] = y < g; }
                v.set(u, y - 1, w, low ? "deepslate" : "stone");
                v.set(u, y, w, edge ? B.s(lip) : (low ? deep : floor).at(seed, u, y, w));
                v.fill(u, y + 1, w, u, roof - 1, w, B.AIR);
                if (edge) { if (half) v.set(u, ++y, w, lip); if (t > .03 && Rand.at(seed, u, y, w) > .16) v.set(u, y + 1, w, BARS[(int) (t * 9) % 3]); }
                else if (half) v.set(u, y + 1, w, low ? "polished_deepslate_slab" : "smooth_stone_slab");
                double k = t * 20;
                if (d >= OUT - 1 && roof <= g && Math.abs(k - Math.floor(k) - .5) < .07 && Rand.at(seed ^ 1, (int) k, 0, 0) < .7) v.set(u, roof - 1, w, low ? "soul_lantern[hanging=true]" : "lantern[hanging=true]");
            }
        }
        // cables de la obra, sueltos por el hueco
        Rand q = r.fork(4);
        for (int k = 0; k < 7; k++) {
            double a = q.d(0, Math.PI * 2);
            int u = (int) Math.round(S / 2 - .5 + Math.cos(a) * (R - .8)), w = (int) Math.round(S / 2 - .5 + Math.sin(a) * (R - .8)), top = q.i(g / 3, g - 6);
            if (radius(u, w) < R) for (int y = top, n = q.i(8, 26); n > 0 && y > LAST; n--, y--) v.set(u, y, w, "chain[axis=y]");
        }
    }

    /** Barandillas a ras de suelo: hacia el tubo donde hay suelo y hacia el corte de la rampa donde no lo hay. */
    private void rails() {
        for (int w = 1; w < S - 1; w++) for (int u = 1; u < S - 1; u++) {
            double d = radius(u, w), t = turn(u, w);
            if (d < R || d >= OUT + 1 || open[w * S + u] || !v.empty(u, g + 1, w)) continue;
            boolean cut = d >= OUT && t > .03 && (open[w * S + u - 1] || open[w * S + u + 1] || open[(w - 1) * S + u] || open[(w + 1) * S + u]);
            if ((d < R + 1 && t > .03 || cut) && Rand.at(seed ^ 3, u, 0, w) > .13) v.set(u, g + 1, w, BARS[0]);
        }
    }

    /* ---------- cuartos ---------- */

    private static final Direction[] SIDE = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    /** Lado del cuarto que se está excavando: k cuartos de vuelta. */
    private int side;

    private int u(int o, int d) { return switch (side) { case 0 -> 33 + o; case 1 -> 34 + d; case 2 -> 34 - o; default -> 33 - d; }; }

    private int w(int o, int d) { return switch (side) { case 0 -> 33 - d; case 1 -> 33 + o; case 2 -> 34 + d; default -> 34 - o; }; }

    private void put(int o, int d, int y, String s) { v.set(u(o, d), y, w(o, d), s); }

    private void loot(int o, int d, int y, String t) { m.loot(u(o, d), y, w(o, d), t, Direction.UP); }

    private void rooms(Rand r) {
        for (int k = 1; ; k++) {
            double t = k / 4.;
            if (t > end - .03) return;
            side = k % 4;
            Rand q = r.fork(k);
            if (q.chance(.66)) room(q, (high(t) + 1) / 2, t / end);
        }
    }

    /** Cuarto de 7 x 7 x 4 con la puerta a la rampa. y = capa del suelo; deep = de 0 arriba a 1 abajo. */
    private void room(Rand r, int y, double deep) {
        B.Mix rock = B.mix(deep > .55 ? "deepslate*4,cobbled_deepslate*2,tuff*2" : "stone*4,cobblestone*2,andesite*2"), tile = B.mix(deep > .55 ? "deepslate_tiles*3,cracked_deepslate_tiles,polished_deepslate" : "stone_bricks*3,cracked_stone_bricks,smooth_stone");
        for (int o = -4; o <= 4; o++) for (int d = 24; d <= 32; d++) for (int h = -1; h <= 5; h++) {
            boolean in = Math.abs(o) < 4 && d > 24 && d < 32 && h > 0 && h < 5, door = d == 24 && Math.abs(o) < 2 && h > 0 && h < 4;
            if (in || door) put(o, d, y + h, "air"); else if (h == 0) v.set(u(o, d), y, w(o, d), tile.at(seed, o + side * 9, y, d)); else if (radius(u(o, d), w(o, d)) >= OUT) v.set(u(o, d), y + h, w(o, d), rock.at(seed, o + side * 9, y + h, d));
        }
        for (int h = 1; h < 4; h++) for (int o = -2; o <= 2; o += 4) put(o, 24, y + h, "stripped_dark_oak_log");
        for (int o = -2; o <= 2; o++) put(o, 24, y + 4, "stripped_dark_oak_log");
        String light = deep > .45 ? "soul_lantern[hanging=true]" : "lantern[hanging=true]";
        int kind = r.i(5);
        switch (kind) {
            case 0 -> { // almacén
                for (int d = 26; d <= 31; d++) for (int o = -3; o <= 3; o += 6) if (r.chance(.75)) { put(o, d, y + 1, r.pick("spruce_planks", "create:andesite_casing|smooth_stone", "barrel", "create:cardboard_block|composter")); if (r.chance(.4)) put(o, d, y + 2, "spruce_planks"); }
                loot(-1, 31, y + 1, deep > .5 ? "mine_deep" : "workshop"); loot(1, 31, y + 1, "industrial");
                put(0, 28, y + 4, light);
            }
            case 1 -> { // dormitorio de la cuadrilla
                for (int o = -3; o <= 3; o += 6) for (int d = 26; d < 31; d += 3) m.bed(u(o, d), y + 1, w(o, d), SIDE[side].getOpposite());
                put(0, 31, y + 1, "crafting_table"); loot(1, 31, y + 1, "survivor"); loot(-1, 31, y + 1, deep > .5 ? "medicine" : "food");
                put(0, 28, y + 4, light);
            }
            case 2 -> { // garita del ejército
                for (int o = -2; o <= 2; o++) if (o != 0) put(o, 27, y + 1, "smooth_sandstone");
                put(-3, 31, y + 1, "smithing_table"); loot(-2, 31, y + 1, "military"); loot(2, 31, y + 1, deep > .6 ? "guns" : "military"); put(3, 31, y + 1, "green_concrete"); put(3, 31, y + 2, "spruce_planks");
                put(0, 29, y + 4, light);
            }
            case 3 -> { // nido
                for (int o = -3; o <= 3; o++) for (int d = 25; d <= 31; d++) { double p = Rand.at(seed ^ 7, o, y, d); if (p < .1) put(o, d, y + 1, "bone_block"); else if (p < .2) put(o, d, y + 4, "cobweb"); else if (p < .27 && d > 26) put(o, d, y + 1, "cobweb"); }
                loot(3, 31, y + 1, "mine_deep"); loot(-3, 31, y + 1, "survivor");
            }
            default -> { // bombas de achique
                for (int o = -2; o <= 2; o += 4) { put(o, 29, y + 1, "create:industrial_iron_block|iron_block"); put(o, 30, y + 1, "create:fluid_tank|copper_block"); put(o, 30, y + 2, "create:fluid_tank|copper_block"); put(o, 31, y + 1, "waxed_weathered_copper"); }
                loot(0, 31, y + 1, "tools"); put(0, 28, y + 4, light);
            }
        }
        if (kind == 3 || r.chance(.55)) m.spawner(u(0, 30), y + 1, w(0, 30), kind == 3 || r.chance(.4) ? Mobs.Kind.SEWER : deep > .6 && r.chance(.5) ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS);
    }

    /* ---------- obra ---------- */

    private void site(Rand r) {
        for (int k = 1; k < S - 1; k++) for (int q = 0; q < 4; q++) { // valla
            int u = q == 0 ? k : q == 1 ? S - 2 : q == 2 ? k : 1, w = q == 0 ? 1 : q == 1 ? k : q == 2 ? S - 2 : k;
            if (q == 0 && k >= 30 && k <= 37 || Rand.at(seed ^ 5, u, 0, w) < .07) continue;
            boolean post = k % 6 == 1;
            v.set(u, g + 1, w, post ? "andesite_wall" : "iron_bars"); v.set(u, g + 2, w, post ? "andesite_wall" : "iron_bars");
        }
        for (int u : new int[]{29, 38}) { v.fill(u, g + 1, 1, u, g + 3, 1, "yellow_concrete"); v.set(u, g + 2, 1, "black_concrete"); v.set(u, g + 4, 1, "redstone_lamp"); }
        Vox c = Pit.crane(r); // la pluma cae sobre el hueco
        v.paste(c, 31, g - c.g, 38);
        Vox s = Pit.piece(0, r); // caseta de obra
        v.paste(s, 3, g - s.g, 3);
        Wrecks.park(v, r, Wrecks.truck(r, 2), 58, 4, Direction.SOUTH);
        Yard.tent(v, 3, 53, 9, 11, "green_wool*3,green_terracotta*2", r.next());
        for (int d = 55; d < 62; d += 3) m.bed(4, g + 1, d, Direction.WEST);
        m.loot(9, g + 1, 55, "military"); m.loot(9, g + 1, 60, "camp"); m.spawner(7, g + 1, 58, Mobs.Kind.WALKERS);
        Yard.sandbags(v, m, 14, 58, "guns");
        // generador y bidones
        v.fill(56, g + 1, 58, 60, g + 2, 60, "create:industrial_iron_block|iron_block"); v.fill(57, g + 1, 58, 58, g + 2, 60, Energy.WINDING); v.fill(59, g + 2, 58, 59, g + 2, 60, Energy.CASING); v.fill(57, g + 3, 59, 57, g + 5, 59, "andesite_wall"); v.set(60, g + 2, 58, "redstone_lamp");
        for (int k = 0; k < 7; k++) { int u = r.i(53, 63), w = r.i(54, 64); if (v.empty(u, g + 1, w)) v.set(u, g + 1, w, r.pick("yellow_terracotta", "create:fluid_tank|copper_block", "spruce_planks", "waxed_weathered_copper")); }
        m.loot(55, g + 1, 59, "workshop"); m.loot(61, g + 1, 60, "industrial");
        for (int[] q : new int[][]{{17, 9}, {50, 9}, {17, 58}, {50, 58}}) Yard.flood(v, r, q[0], q[1], 9);
    }
}
