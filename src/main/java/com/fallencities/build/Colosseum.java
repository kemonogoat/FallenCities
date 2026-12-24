package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Anfiteatro romano en ruinas. Todo sale de dos medidas por columna: a qué profundidad está del muro exterior ({@link #DEP}, en bloques) y en qué arco
 * ({@link #POS}, de -36 a 36 con el 0 al norte). Tres pisos de arcos y un ático, dos galerías en anillo, bóvedas bajo las gradas, arena y foso con pasillos.
 * El anillo exterior solo sigue en pie al norte, como en Roma.
 */
public final class Colosseum {
    public static final int W = 171, D = 143, G = 8, H = 42;
    /** Arco conmemorativo de la entrada. */
    public static final int ARCH_W = 27, ARCH_D = 11;
    private static final int CX = 85, CZ = 71, BAYS = 72, F = 9, PIT = 7;
    private static final double A = 82, B0 = 68;
    /** Profundidades: muro, galería, muro, galería, muro y graderío; pasillos entre gradas y arena. */
    private static final double RING = 2.2, IN0 = 7, IN1 = 9.2, WALL0 = 13, WALL1 = 14.4, WALK2 = 16, TIER2 = 18, WALK1 = 28, TIER1 = 30, SAND = 42.5, HOLE = 46;
    private static final float[] DEP = new float[W * D], POS = new float[W * D], OFF = new float[W * D], PAS = new float[W * D];
    private static final double[] ARC = new double[2049];

    private static final String LIME = "create:cut_limestone|smooth_sandstone", POLISH = "create:polished_cut_limestone|cut_sandstone", BRICKS = "create:cut_limestone_bricks|sandstone", RAW = "create:limestone|sandstone",
            FACE = LIME + "*6," + POLISH + "*3," + BRICKS + "*3," + RAW + "*2,smooth_sandstone", CORE = "mud_bricks*6,packed_mud*2,terracotta,bricks*2," + RAW, SEAT = POLISH + "*4," + LIME + "*4," + RAW + "*2,smooth_sandstone",
            PILLAR = "create:limestone_pillar[axis=y]|sandstone", SLAB = "create:cut_limestone_slab|smooth_sandstone_slab", RAIL = "create:cut_limestone_wall|sandstone_wall", FLOOR = "create:cut_limestone_bricks|sandstone*5," + LIME + "*3,packed_mud,smooth_sandstone";

    static {
        for (int k = 1; k < ARC.length; k++) { double p = (k - .5) * Math.PI * 2 / 2048; ARC[k] = ARC[k - 1] + Math.hypot(A * Math.sin(p), B0 * Math.cos(p)) * Math.PI * 2 / 2048; }
        double bay = ARC[2048] / BAYS;
        for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
            double a = x - CX, b = z - CZ, lo = -30, hi = B0 - .5;
            for (int k = 0; k < 22; k++) { double m = (lo + hi) / 2, q = a * a / ((A - m) * (A - m)) + b * b / ((B0 - m) * (B0 - m)); if (q < 1) lo = m; else hi = m; }
            double d = lo, p = Math.atan2(b / (B0 - d), a / (A - d)), s = arc(p), pos = s / bay + BAYS / 4., width = bay * Math.hypot((A - d) * Math.sin(p), (B0 - d) * Math.cos(p)) / Math.hypot(A * Math.sin(p), B0 * Math.cos(p));
            if (pos > BAYS / 2.) pos -= BAYS;
            if (pos <= -BAYS / 2.) pos += BAYS;
            int i = z * W + x;
            DEP[i] = (float) d; POS[i] = (float) pos; OFF[i] = (float) ((pos - Math.round(pos)) * width); PAS[i] = (float) width;
        }
    }

    /** Largo de arco del muro exterior hasta ese ángulo, de -media vuelta a media vuelta. */
    private static double arc(double p) { double t = (p + Math.PI * 4) % (Math.PI * 2) / (Math.PI * 2) * 2048; int k = Math.min(2047, (int) t); double s = ARC[k] + (ARC[k + 1] - ARC[k]) * (t - k); return s > ARC[2048] / 2 ? s - ARC[2048] : s; }

    /** Columna que está en ese arco y a esa profundidad. */
    private static int[] at(double pos, double d) {
        double s = (((pos - BAYS / 4.) % BAYS + BAYS) % BAYS) * ARC[2048] / BAYS;
        int k = 0;
        while (k < 2047 && ARC[k + 1] < s) k++;
        double p = k * Math.PI * 2 / 2048;
        return new int[]{(int) Math.round(CX + Math.cos(p) * (A - d)), (int) Math.round(CZ + Math.sin(p) * (B0 - d))};
    }

    private final Vox v;
    private final Rand r;
    private final long s;
    private final Rooms m;
    /** Hacia dónde se corre el trozo que sigue en pie y medio ancho, en arcos. */
    private final double shift, half;

    private Colosseum(long seed, int w, int h, int d, int g) { v = new Vox(w, g + h, d, g); r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); shift = r.d(-5, 5); half = r.d(14, 18); }

    public static Vox make(long seed, Theme th) { return new Colosseum(seed, W, H, D, G).build(); }

    private Vox build() {
        B.Mix face = B.mix(FACE), core = B.mix(CORE), seat = B.mix(SEAT), floor = B.mix(FLOOR);
        for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
            int i = z * W + x;
            double d = DEP[i];
            if (d < -1.3 || d >= SAND) continue;
            int bay = Math.round(POS[i]), bays = Math.floorMod(bay, BAYS);
            double off = Math.abs(OFF[i]), wide = PAS[i], q = Math.abs(POS[i] - shift), jag = (Rand.at(s, x, z) - .5) * 1.6;
            double n = Noise.n2(s, x / 8., z / 8.), n2 = Noise.fbm(s ^ 9, x / 13., z / 13.);
            double outer = q < half ? 37 : q < half + 5 ? 37 - (q - half) * 7.4 + (n - .5) * 7 : n > .74 ? (n - .74) * 34 + 1 : 0;
            double inner = q < half + 2 ? 37 : Math.max(outer, 13 + n2 * 16 - (n2 < .36 ? (.36 - n2) * 60 : 0));
            double cap = (d < IN0 ? outer : inner) + jag;
            boolean ns = Math.floorMod(bay, BAYS / 2) == 0, ew = Math.floorMod(bay, BAYS / 2) == BAYS / 4, axis = ns || ew;
            double lat = ns ? Math.abs(x - CX) : ew ? Math.abs(z - CZ) : 99;
            boolean lost = d > IN1 && n2 > .585 && q > 3; // graderío hundido: se ven las bóvedas
            int st = seat(d), top = Math.min((int) cap, d < 0 ? 37 : d < RING ? 37 : d < IN0 ? 27 : d < IN1 ? 28 : st);
            v.set(x, G, z, d < 0 ? face.at(s, x, 0, z) : floor.at(s, x, 0, z));
            for (int y = 1; y <= top; y++) {
                int h = y % F, k = y / F;
                BlockState b = null;
                boolean slab = h == 0;
                if (d < 0) { // medias columnas y cornisas
                    if (y > 1 && slab || y == 37 || y == 36) b = B.s(POLISH);
                    else if (off > wide / 2 - (y == 1 || h == 8 ? 1.5 : .95) && !(lat <= 5 && y < 9)) b = B.s(h == 1 || h == 8 ? POLISH : k < 3 ? PILLAR : LIME);
                    else if (y == 33 && off < .6) b = B.s(POLISH); // ménsulas del toldo
                    if (d < -.75 && y != 37 && !(slab && y < 28)) b = null;
                } else if (d < RING) {
                    b = y > 27 ? y >= 30 && y <= 32 && Math.floorMod(bay, 2) == 0 && off < 1.1 ? null : face.at(s, x, y, z) : slab ? B.s(POLISH) : arch(off, h, 2.1, 5) ? h == 1 && k > 0 && d < 1.1 ? B.s(RAIL) : null : ring(off, h, 2.1, 5) ? B.s(BRICKS) : face.at(s, x, y, z);
                } else if (d < IN0) b = slab ? floor.at(s, x, y, z) : h == 8 && (d < 3.2 || d > 6) ? face.at(s, x, y, z) : null;
                else if (d < IN1) b = y == 28 ? off > 1 ? B.s(POLISH) : null : slab ? B.s(POLISH) : arch(off, h, 2.1, 5) ? null : ring(off, h, 2.1, 5) ? B.s("bricks") : (n > .5 && y > 9 ? core : face).at(s, x, y, z);
                else {
                    boolean shell = y == st || y == st - 1 && d < WALK2 || d >= SAND - 1.4, riser = d >= WALK1 - 1 && d < WALK1 && y > 9 && y < 13 || d >= WALK2 - 1 && d < WALK2 && y > 18 && y < 22;
                    if (slab && y <= 9 && d < TIER1 || slab && y == 18 && d < TIER2) b = floor.at(s, x, y, z);
                    else if (shell) b = lost && d < SAND - 1.4 ? null : seat.at(s, x, y, z);
                    else if (riser) b = off < 1.2 && Math.floorMod(bay, 3) == (y < 18 ? 1 : 2) ? null : face.at(s, x, y, z);
                    else if (d < WALL0) b = h == 8 && d < 9.9 ? core.at(s, x, y, z) : null;
                    else if (d < WALL1) b = arch(off, h, 1.7, y > 18 ? 1 : 5) ? null : core.at(s, x, y, z);
                    else b = off > wide / 2 - .75 ? core.at(s, x, y, z) : null;
                    if (lost && y == st - 2 && Rand.at(s ^ 3, x, z) < .16 && b == null && d > WALL1) b = core.at(s, x, y, z);
                }
                if (axis && lat <= 4.4 && d < SAND + 1) { // los cuatro pasos hasta la arena
                    boolean in = lat <= 3.4 && (y <= 4 || (y - 4) * (y - 4) + lat * lat <= 12);
                    if (d >= TIER1 ? lat <= 3.4 : in) b = null; else if (y < 9 && lat > 3.4 && d >= RING && !(d > RING && d < IN0 - .5 && y < 6) && !(d > IN1 && d < WALL0 && y < 5)) b = face.at(s, x, y, z);
                }
                if (b != null) v.set(x, G + y, z, b);
            }
            if (d > TIER1 && lat > 3.4 && d < SAND - 1.4 && off > wide / 2 - .5 && Math.floorMod(bay, 3) == 0 && !lost && v.empty(x, G + st + 1, z) && !v.empty(x, G + st, z) && seat(d - 1) > st) v.set(x, G + st + 1, z, SLAB); // escalerillas
            if (d > TIER2 && d < WALK1 && off > wide / 2 - .5 && Math.floorMod(bay, 3) == 0 && !lost && v.empty(x, G + st + 1, z) && !v.empty(x, G + st, z) && seat(d - 1) > st) v.set(x, G + st + 1, z, SLAB);
        }
        stairs();
        arena();
        Finish.settle(v, r, .35);
        dunes();
        remains();
        Finish.connect(v);
        return v;
    }

    /** Alto del graderío a esa profundidad. */
    private static int seat(double d) {
        return d < 8 ? 27 : d < WALK2 ? 22 + (int) ((WALK2 - d) / 2) : d < TIER2 ? 18 : d < WALK1 ? 13 + (int) ((WALK1 - d) / 2) : d < TIER1 ? 9 : d < SAND - 1.4 ? 3 + (int) ((SAND - 1.4 - d) / 2) : 4;
    }

    private static boolean arch(double off, int h, double w, int spring) { return off <= w && h > 0 && (h <= spring || (h - spring) * (h - spring) + off * off <= w * w + .3); }

    private static boolean ring(double off, int h, double w, int spring) { return h > spring && (h - spring) * (h - spring) + off * off <= (w + 1.1) * (w + 1.1); }

    /** Rampas de medios peldaños por la galería interior, una sobre otra, en ocho sitios. */
    private void stairs() {
        double unit = ARC[2048] / BAYS;
        for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
            int i = z * W + x;
            double d = DEP[i];
            if (d < IN1 || d >= 11.4) continue;
            double t = (((POS[i] - 3) % 9 + 9) % 9) * unit * .87;
            if (t >= 18.5) continue;
            for (int k = 0; k < 3; k++) {
                int y = G + k * F, n = (int) Math.min(18, t + 1), full = n / 2; // medios bloques sobre el piso de abajo
                if (v.empty(x, y, z) || k == 2 && v.empty(x, y + F, z) && t > 6) break;
                if (t > 11 && t < 17.5) for (int q = Math.max(full + 1, 5); q <= F; q++) v.set(x, y + q, z, B.AIR);
                for (int q = 1; q <= full && (q < F || t >= 17); q++) v.set(x, y + q, z, q == full ? LIME : "mud_bricks");
                if (n % 2 == 1) v.set(x, y + full + 1, z, SLAB);
                for (int q = full + (n % 2) + 1; q <= Math.min(F - 1, full + 3); q++) v.set(x, y + q, z, B.AIR);
            }
        }
    }

    /** Suelo de la arena, casi todo perdido, y el foso de pasillos que había debajo. */
    private void arena() {
        B.Mix brick = B.mix(CORE), face = B.mix(FACE), dirt = B.mix("sand*5,packed_mud*2,coarse_dirt,sandstone");
        for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
            double d = DEP[z * W + x], n = Noise.fbm(s ^ 31, x * .13, z * .13);
            if (d < SAND) continue;
            if (d < HOLE) { v.set(x, G, z, B.mix("sand*4,sandstone,packed_mud").at(s, x, 0, z)); v.set(x, G - 1, z, "sandstone"); continue; }
            int dx = x - CX, dz = Math.abs(z - CZ), lane = dz % 5;
            boolean deck = dx > 9 + (n - .5) * 9;
            for (int y = 1; y < PIT; y++) v.set(x, G - y, z, B.AIR);
            v.set(x, G, z, deck && Rand.at(s ^ 5, x, z) > .03 ? B.mix("spruce_planks*4,sand*3,stripped_spruce_log[axis=x],packed_mud").at(s, x, 0, z) : B.AIR);
            v.set(x, G - PIT, z, dirt.at(s, x, 0, z)); v.set(x, G - PIT - 1, z, "sandstone");
            boolean wall = d < HOLE + 1.2, run = lane == 3 && dz < 21, cross = Math.floorMod(dx, 13) == 6 && dz > 3;
            if (!wall && !run && !cross) continue;
            int h = wall ? PIT - 1 : deck ? PIT - 1 : (int) (PIT - 1 - Math.max(0, n - .5) * 13 + Rand.at(s ^ 6, x, z) * .8);
            boolean gap = run && Math.floorMod(dx, 13) > 10 || cross && !run && lane != 4 && lane != 2;
            for (int y = 1; y <= h; y++) if (wall || !(gap && y < 4)) v.set(x, G - PIT + y, z, (wall ? face : brick).at(s, x, y, z));
        }
        // dos escaleras: una entre las tablas y otra al descubierto
        for (int[] c : new int[][]{{30, -1}, {-36, 1}}) for (int k = 0; k < PIT; k++) for (int b = -1; b <= 1; b++) {
            int x = CX + c[0] + c[1] * k, z = CZ + b;
            for (int y = 0; y < 4 && y <= k + 1; y++) v.set(x, G - k + y, z, B.AIR);
            v.set(x, G - k, z, B.f("create:cut_limestone_stairs|sandstone_stairs", c[1] < 0 ? Direction.EAST : Direction.WEST));
            for (int y = k + 1; y < PIT; y++) v.set(x, G - y, z, "mud_bricks");
        }
        for (int k = 0; k < 2; k++) for (int b = -1; b <= 1; b++) v.set(CX + 31 + k, G, CZ + b, "spruce_planks");
        // jaulas y montacargas bajo las tablas
        for (int x = CX - 24; x <= CX + 26; x += 13) for (int q : new int[]{-1, 1}) {
            int z = CZ + q * 11;
            if (DEP[z * W + x] < HOLE + 3) continue;
            for (int a = 1; a < 4; a++) if (v.empty(x + a, G - PIT + 1, z)) for (int y = 1; y < 4; y++) v.set(x + a, G - PIT + y, z, "iron_bars");
            if (r.chance(.6)) m.loot(x + 2, G - PIT + 1, z + q, "coliseum");
            if (r.chance(.5)) v.set(x + 4, G - PIT + 1, z + q, "bone_block"); else v.set(x + 4, G - PIT + 1, z + q, "hay_block");
        }
        for (int[] c : new int[][]{{14, 6}, {-20, -6}, {24, -6}, {-8, 6}}) if (v.empty(CX + c[0], G - PIT + 1, CZ + c[1])) m.spawner(CX + c[0], G - PIT + 1, CZ + c[1], c[0] > 20 ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS);
    }

    /** Arena y cascotes: contra los muros, en las bóvedas de abajo y donde falta el anillo exterior. */
    private void dunes() {
        B.Mix rub = B.mix(RAW + "*4," + LIME + "*4," + BRICKS + "*2,mud_bricks,sandstone");
        for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
            int i = z * W + x;
            double d = DEP[i], q = Math.abs(POS[i] - shift), n = Noise.fbm(s ^ 51, x / 9., z / 9.), e = Noise.n2(s ^ 52, x / 4., z / 4.);
            if (d < -14 || d > SAND + 3) continue;
            boolean way = Math.abs(x - CX) < 5 || Math.abs(z - CZ) < 5;
            double sand = (n - .56) * 13 * Math.min(1, (d + 14) / 10), stone = q > half + 1 && d < 11 ? Math.max(0, (e - .35) * 7) * Math.min(1, (d + 12) / 9) : 0;
            if (d > SAND - 1) sand = (n - .5) * 10 * (SAND + 3 - d) / 4; else if (d > IN1) sand = (n - .6) * 16;
            if (way) { sand -= 2.2; stone -= 2.5; }
            for (int y = 1; y <= Math.max(stone, sand); y++) {
                if (!v.empty(x, G + y, z)) break;
                v.set(x, G + y, z, y <= stone ? rub.at(s, x, y, z) : B.s(y < sand - 1 ? "sandstone" : "sand"));
            }
            if (v.get(x, G, z) == null && d < 0 && Rand.at(s ^ 53, x, z) < .4 - (-d) * .03) v.set(x, G, z, B.mix(FLOOR).at(s, x, 0, z));
        }
    }

    /** Ánforas, barriles, esqueletos, generadores, andamio y restos de turistas y de la excavación. */
    private void remains() {
        int left = 13;
        for (int k = 0; k < 90 && left > 0; k++) {
            int f = r.i(3), bay = r.i(BAYS);
            int[] c = at(bay, f == 0 ? r.d(16, 27) : f == 1 ? r.d(15, 24) : r.d(3.5, 12));
            int y = G + f * F + 1;
            while (y < G + f * F + 4 && !v.empty(c[0], y, c[1])) y++;
            if (!Works.room(v, c[0], y, c[1]) || Math.abs(c[0] - CX) < 5 || Math.abs(c[1] - CZ) < 5) continue;
            m.loot(c[0], y, c[1], "coliseum"); left--;
            for (int[] o : new int[][]{{1, 0}, {0, 1}, {-1, 0}}) if (r.chance(.6) && Works.room(v, c[0] + o[0], y, c[1] + o[1])) v.set(c[0] + o[0], y, c[1] + o[1], r.pick("decorated_pot", "decorated_pot", "bone_block", "hay_block", "skeleton_skull[rotation=" + r.i(16) + "]", "candle[candles=3]"));
        }
        int n = 8;
        for (int k = 0; k < 60 && n > 0; k++) {
            int f = r.i(2);
            int[] c = at(r.i(BAYS), r.d(17, 24));
            if (!Works.room(v, c[0], G + f * F + 1, c[1])) continue;
            m.spawner(c[0], G + f * F + 1, c[1], k % 4 == 0 ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS); n--;
        }
        for (int k = 0; k < 26; k++) { // tambores de columna, huesos y astas en la arena y las gradas
            int[] c = at(r.d(0, BAYS), r.d(20, 45));
            int y = G + 28;
            while (y > G && v.empty(c[0], y - 1, c[1])) y--;
            if (y <= G || !v.solid(c[0], y - 1, c[1])) continue;
            v.set(c[0], y, c[1], r.pick("create:limestone_pillar[axis=x]|sandstone", "create:limestone_pillar[axis=z]|sandstone", "bone_block[axis=x]", "skeleton_skull[rotation=" + r.i(16) + "]", "decorated_pot", "dead_bush"));
            if (v.get(c[0], y, c[1]).is(net.minecraft.world.level.block.Blocks.DEAD_BUSH) && !v.get(c[0], y - 1, c[1]).is(net.minecraft.tags.BlockTags.DEAD_BUSH_MAY_PLACE_ON)) v.set(c[0], y, c[1], B.AIR);
        }
        // andamio de la restauración, junto a la fachada
        int q = r.chance(.5) ? 5 : -9, tall = r.i(16, 26);
        for (int z = 0; z < CZ; z++) for (int x = 0; x < W; x++) {
            int i = z * W + x;
            if (DEP[i] < -4.2 || DEP[i] >= -1.6 || POS[i] < shift * .3 + q || POS[i] > shift * .3 + q + 4) continue;
            v.set(x, G, z, "smooth_stone");
            for (int y = 1; y <= tall; y++) v.set(x, G + y, z, y % 5 == 0 && DEP[i] < -2.2 && r.chance(.8) ? B.s("spruce_planks") : B.s("scaffolding[distance=0,bottom=false]"));
        }
        // mástiles del toldo: solo donde sigue el ático
        for (int k = -18; k <= 18; k++) {
            int[] c = at(k + shift, 1);
            if (r.chance(.5) && v.solid(c[0], G + 37, c[1])) for (int y = 38; y < 38 + r.i(1, 4); y++) v.set(c[0], G + y, c[1], "spruce_fence");
        }
        // campamento de arqueólogos en la arena
        int x = CX + 14, z = CZ + 15;
        for (int a = 0; a < 6; a++) for (int b = 0; b < 5; b++) { v.set(x + a, G, z + b, "packed_mud"); v.set(x + a, G + 1, z + b, B.AIR); v.set(x + a, G + 2, z + b, B.AIR); v.set(x + a, G + 3, z + b, (a == 3 && b == 1) ? "air" : b % 2 == 0 ? "white_wool" : "light_gray_wool"); }
        for (int[] c : new int[][]{{0, 0}, {5, 0}, {0, 4}, {5, 4}}) v.fill(x + c[0], G + 1, z + c[1], x + c[0], G + 2, z + c[1], "spruce_fence");
        m.table(x + 2, G + 1, z + 3); m.loot(x + 4, G + 1, z + 3, "tools"); m.loot(x + 1, G + 1, z + 1, "camp"); v.set(x + 3, G + 1, z + 3, "decorated_pot"); v.set(x + 3, G + 1, z + 1, "campfire[lit=false]");
    }

    /* ---------- arco de la entrada ---------- */

    /** Arco de triunfo de tres vanos, con medias columnas, inscripción y ático mellado. */
    public static Vox arch(long seed) { return new Colosseum(seed, ARCH_W, 24, ARCH_D, 1).arch(); }

    private Vox arch() {
        B.Mix face = B.mix(FACE);
        int c = ARCH_W / 2, z0 = 2, z1 = ARCH_D - 3;
        double tilt = r.d(-3, 3);
        for (int x = 0; x < ARCH_W; x++) for (int z = 0; z < ARCH_D; z++) {
            int a = Math.abs(x - c);
            v.set(x, 0, z, "sandstone"); v.set(x, 1, z, face.at(s, x, 0, z));
            double cap = 21 - Math.max(0, (x - c) * (r.chance(.5) ? tilt : tilt * .9) / 3 - 4) * 1.4 + (Noise.n2(s, x / 3., z / 3.) - .6) * 3;
            boolean body = z >= z0 && z <= z1 && a <= 12, col = (a == 5 || a == 12) && (z == z0 - 1 || z == z1 + 1), ledge = (z == z0 - 1 || z == z1 + 1) && a <= 12;
            for (int y = 1; y <= Math.min(21, cap); y++) {
                boolean mid = a <= 3 && (y <= 8 || (y - 8) * (y - 8) + a * a <= 12), side = Math.abs(a - 8.5) <= 1.6 && (y <= 5 || y == 6 && Math.abs(a - 8.5) < 1);
                if (body && !mid && !side) v.set(x, 1 + y, z, y == 13 || y == 15 || y == 21 ? B.s(POLISH) : y > 15 && a < 9 && (z == z0 || z == z1) && y > 16 && y < 20 ? B.s((x + y * 3 + z) % 5 < 3 ? "create:small_limestone_bricks|chiseled_sandstone" : BRICKS) : face.at(s, x, y, z));
                else if (col && y <= 12) v.set(x, 1 + y, z, y == 1 || y == 12 ? POLISH : PILLAR);
                else if (ledge && (y == 13 || y == 21)) v.set(x, 1 + y, z, POLISH);
                else if (col && y > 13 && y <= 16) v.set(x, 1 + y, z, y == 14 ? POLISH : RAIL); // estatuas sin cabeza
            }
        }
        Finish.settle(v, r, .3);
        for (int k = 0; k < 14; k++) { int x = r.i(ARCH_W), z = r.i(2) * (ARCH_D - 1); if (Math.abs(x - c) > 3 && v.empty(x, 2, z)) v.set(x, 2, z, r.pick(RAW, LIME, "sand", SLAB)); }
        Finish.connect(v);
        return v;
    }
}
