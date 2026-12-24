package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.Pit;
import com.fallencities.plan.Quarry;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.neoforge.common.Tags;

/** Mina a cielo abierto: funde el borde con el monte, vacía el cráter, sella y pinta las paredes con vetas y coloca lo abandonado. */
public final class QuarryGen {
    /** Tiempo y chunks; los leen las pruebas de src/dev. */
    public static final java.util.concurrent.atomic.LongAdder NANOS = new java.util.concurrent.atomic.LongAdder(), CHUNKS = new java.util.concurrent.atomic.LongAdder();
    private static final int M = 2, N = 16 + 2 * M;
    private static final String ROAD = "gravel*5,coarse_dirt*3,packed_mud*2,cobblestone,andesite", SLABS = "cobblestone_slab*3,andesite_slab*2,stone_slab", YARD = "gravel*4,coarse_dirt*4,packed_mud,andesite";

    private final W w;
    private final Quarry q;
    private final Outskirts.Land land;
    private final long seed;
    /** Suelo en medios bloques y bajada en vueltas de cada columna del chunk y dos más alrededor. */
    private final int[] f2 = new int[N * N];
    private final double[] rim = new double[N * N], down = new double[N * N];

    private QuarryGen(W w, Quarry q) { this.w = w; this.q = q; seed = q.seed; land = new Outskirts.Land(w); }

    static void run(W w, Quarry q, int sea) {
        double dx = Math.max(0, Math.max(w.x0 - q.x, q.x - w.x0 - 15)), dz = Math.max(0, Math.max(w.z0 - q.z, q.z - w.z0 - 15));
        if (Math.hypot(dx, dz) * .9 > q.R + Quarry.APRON) return;
        long t = System.nanoTime();
        new QuarryGen(w, q).all();
        NANOS.add(System.nanoTime() - t); CHUNKS.increment();
    }

    private static int i(int x, int z) { return (z + M) * N + x + M; }

    private void all() {
        int in = 0;
        for (int z = -M; z < 16 + M; z++) for (int x = -M; x < 16 + M; x++) {
            int k = i(x, z), X = w.x0 + x, Z = w.z0 + z;
            double r = rim[k] = q.rim(X, Z);
            f2[k] = 2 * q.g; down[k] = -1;
            if (r >= q.R) continue;
            double n = down[k] = q.down(r, q.turn(X, Z));
            if (n < 0) continue;
            f2[k] = floor2(q, X, Z, r, n);
            if (x >= 0 && z >= 0 && x < 16 && z < 16) in++;
        }
        int near = 0;
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) { edge(x, z); if (rim[i(x, z)] < q.yard(w.x0 + x, w.z0 + z) + 4) near++; }
        if (near > 0) CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER | (near > 50 ? CityGen.NATURE : 0) | (in > 0 ? CityGen.UNDER : 0));
        if (in > 0) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) if (down[i(x, z)] >= 0) dig(x, z);
        if (near > 0) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) { walls(x, z); top(x, z); }
        for (Pit.Item o : q.items()) if (o.x0() < w.x0 + 16 && o.x0() + o.v().sx > w.x0 && o.z0() < w.z0 + 16 && o.z0() + o.v().sz > w.z0) w.blit(o.v(), o.x0(), o.y0(), o.z0(), false);
    }

    /** Suelo de esa columna del cráter en medios bloques, con derrubios y montones. r = distancia al centro; n = vueltas bajadas, 0 o más. */
    static int floor2(Quarry q, int X, int Z, double r, double n) {
        int f = q.floor2(n);
        if (n < q.turns) { // pie de talud: la pared no cae a plomo hasta la rampa
            double u = q.R - r - n * q.lane, wide = talus(q, X, Z);
            if (u < 1) f += q.bench + (int) (Rand.at(q.seed ^ 1, X, Z) * 3); else if (u < wide) f += Math.max(2, (int) (q.bench * .9 * (wide - u) / wide) + (int) (Rand.at(q.seed ^ 1, X, Z) * 2)); else if (u < wide + .8 && Rand.at(q.seed ^ 1, X, Z) < .4) f += 2;
            return Math.min(f, 2 * q.g);
        }
        if (q.size > 0 && r < q.R - q.turns * q.lane - 4) { // montones de estéril en el fondo
            double v = q.bed(X, Z);
            if (v < .33) f += (int) ((.33 - v) * 44 * Math.min(1, (q.R - q.turns * q.lane - 4 - r) / 6));
        }
        return f;
    }

    private double talus(int x, int z) { return talus(q, x, z); }

    /** Ancho del derrubio al pie de cada pared; en las rampas estrechas, el mínimo. */
    private static double talus(Quarry q, int x, int z) { return q.lane < 11 ? 1 : 1 + 2.4 * Math.max(0, Noise.n2(q.seed ^ 14, x / 8.0, z / 8.0) * 1.6 - .6); }

    /** Bloques desde la pared de fuera de la rampa. */
    private double into(double rim, double down) { return q.R - rim - down * q.lane; }

    /* ---------- borde ---------- */

    /** Llano junto al cráter; más allá, el terreno vuelve al suyo con una cuesta tendida. */
    private void edge(int x, int z) {
        int k = i(x, z), X = w.x0 + x, Z = w.z0 + z, t = land.top(X, Z), wet = t;
        if (down[k] >= 0 && t >= q.g) return;
        while (!w.get(X, wet + 1, Z).getFluidState().isEmpty() && wet < t + 40) wet++; // charcas del borde: rellenas, para que no se vacíen dentro
        double d = Math.max(0, rim[k] - q.yard(X, Z)), wob = (Noise.fbm(seed ^ 2, X / 13.0, Z / 13.0) - .5) * Math.min(5, d * .4);
        int up = (int) Math.round(d * .42 + d * d * .012 + wob), y = d <= 0 ? q.g : Math.max(q.g - up, Math.min(q.g + up, wet));
        if (rim[k] > q.R + Quarry.APRON - 6) return;
        BlockState skin = w.get(X, t, Z);
        if (d < 3 || y < t || wet > t) land.clear(X, Z, y + 1);
        if (y == t) return;
        if (w.get(X, t, Z).is(BlockTags.BASE_STONE_OVERWORLD) && y > t) skin = B.s("grass_block");
        for (int j = t; j < y; j++) w.set(X, j, Z, y - j > 3 ? "stone" : "dirt");
        w.set(X, y, Z, skin);
        for (int j = y - 1; j > y - 4; j--) if (hollow(w.get(X, j, Z))) w.set(X, j, Z, "stone");
        land.top[z << 4 | x] = y;
    }

    /* ---------- cráter ---------- */

    /** Vacía la columna escribiendo en la sección: solo el último bloque pasa por el chunk, que así repasa sus alturas una vez. */
    private void dig(int x, int z) {
        int X = w.x0 + x, Z = w.z0 + z, y = f2[i(x, z)] >> 1, t = land.top(X, Z);
        if (t <= y) return;
        LevelChunkSection s = null;
        int at = Integer.MIN_VALUE;
        for (int j = y + 1; j < t; j++) {
            int c = w.chunk.getSectionIndex(j);
            if (c != at) s = w.chunk.getSection(at = c);
            BlockState b = s.getBlockState(x, j & 15, z);
            if (b.isAir()) continue;
            if (b.hasBlockEntity()) w.set(X, j, Z, B.AIR); else s.setBlockState(x, j & 15, z, B.AIR, false);
        }
        land.clear(X, Z, t);
        land.top[z << 4 | x] = y;
    }

    private static boolean hollow(BlockState s) { return s.isAir() || !s.getFluidState().isEmpty() || !s.blocksMotion(); }

    /** Todo lo que asoma: macizo (ni cuevas ni agua ni lava detrás), con estratos y vetas. */
    private void walls(int x, int z) {
        int k = i(x, z), y = f2[k] >> 1, low = y;
        if (rim[k] > q.R + 3) return;
        for (int d = 1; d <= M; d++) low = Math.min(low, Math.min(Math.min(f2[k - d], f2[k + d]), Math.min(f2[k - d * N], f2[k + d * N])) >> 1);
        int X = w.x0 + x, Z = w.z0 + z, t = Math.min(y, land.top(X, Z));
        for (int j = Math.max(w.min + 1, low - 3); j <= t; j++) {
            BlockState b = w.get(X, j, Z);
            boolean soil = b.is(BlockTags.DIRT) || b.is(BlockTags.SAND) || b.is(BlockTags.TERRACOTTA) || b.getBlock() instanceof FallingBlock;
            if (soil && q.g - j < 7) { if (j < t || down[k] >= 0) w.set(X, j, Z, b.is(BlockTags.SAND) ? B.s("sandstone") : B.mix("coarse_dirt*3,packed_mud*2,dirt*2,rooted_dirt").at(seed, X, j, Z)); }
            else if (hollow(b) || soil || b.is(BlockTags.BASE_STONE_OVERWORLD) || b.is(Tags.Blocks.ORES) || b.is(Tags.Blocks.SANDSTONE_BLOCKS)) w.set(X, j, Z, rock(X, j, Z));
        }
    }

    private static final String[] BANDS = {"stone", "stone", "andesite", "stone", "diorite", "granite", "stone", "calcite", "andesite", "stone", "granite", "stone"}, DEEP = {"tuff", "deepslate", "deepslate", "smooth_basalt", "tuff", "deepslate", "polished_deepslate"};
    private static final String ZINC = "create:zinc_ore|iron_ore";
    /** De arriba abajo. */
    private static final String[][] ORES = {
            {"coal_ore", "coal_ore", "coal_ore", "iron_ore", "iron_ore", "copper_ore", "copper_ore"},
            {"iron_ore", "iron_ore", "iron_ore", "copper_ore", "copper_ore", "coal_ore", "lapis_ore", "gold_ore", ZINC},
            {"gold_ore", "gold_ore", "redstone_ore", "redstone_ore", "lapis_ore", "lapis_ore", "iron_ore", ZINC},
            {"diamond_ore", "gold_ore", "gold_ore", "redstone_ore", "lapis_ore", "emerald_ore", "iron_ore", ZINC, ZINC},
            {"diamond_ore", "diamond_ore", "emerald_ore", "redstone_ore", "redstone_ore", "gold_ore", "lapis_ore", ZINC, ZINC}};

    /** Mineral de esa posición, o null: vetas grandes y pintas sueltas, más juntas cuanto más abajo. */
    private BlockState ore(int x, int y, int z, double deep, boolean dark) {
        if (deep < .03) return null;
        double big = Noise.n3(seed ^ 5, x / 5.4, y / 3.3, z / 5.4), small = big > .5 ? 0 : Noise.n3(seed ^ 15, x / 2.6, y / 2.1, z / 2.6);
        if (big < .7 - .055 * deep && small < .77 - .03 * deep) return null;
        int far = 13; // cada mineral ocupa su zona, con el borde ondulado
        double wx = x + Noise.n2(seed ^ 16, z / 6.0, y / 6.0) * 7, wz = z + Noise.n2(seed ^ 17, x / 6.0, y / 6.0) * 7;
        int cx = (int) Math.floor(wx / far), cy = Math.floorDiv(y, 8), cz = (int) Math.floor(wz / far);
        String[] o = ORES[Math.max(0, Math.min(4, (int) (deep * 5 + (Rand.at(seed ^ 6, cx, cy, cz) - .5) * .9)))];
        String id = o[(int) (Rand.at(seed ^ 7, cx, cy, cz) * o.length)];
        if (big > .9 && (id.equals("iron_ore") || id.equals("copper_ore") || id.equals("gold_ore"))) return B.s("raw_" + id.replace("_ore", "_block"));
        return B.s(!dark ? id : id == ZINC ? "create:deepslate_zinc_ore|deepslate_iron_ore" : "deepslate_" + id);
    }

    private double deep(int y) { return (q.g - y) / (double) q.depth(); }

    /** ¿Roca oscura? Al fondo, o por debajo de donde empieza la pizarra del mundo. */
    private boolean dark(int x, int y, int z, double deep) { double n = Noise.n3(seed ^ 4, x / 5.0, y / 3.0, z / 5.0) - .5; return deep + n * .14 > .7 || y + n * 12 < 2; }

    /** Estratos ondulados, más oscuros al fondo, con vetas mejores cuanto más abajo. */
    private BlockState rock(int x, int y, int z) {
        double deep = deep(y), wave = Noise.n2(seed ^ 3, x / 21.0, z / 21.0) * 7;
        boolean dark = dark(x, y, z, deep);
        BlockState o = ore(x, y, z, deep, dark);
        if (o != null) return o;
        String[] b = dark ? DEEP : BANDS;
        return B.s(b[Math.floorMod((int) Math.floor((y + wave) / (dark ? 3 : 2.4)), b.length)]);
    }

    /** Suelo de rampas, fondo y borde. */
    private void top(int x, int z) {
        int k = i(x, z), X = w.x0 + x, Z = w.z0 + z, y = f2[k] >> 1;
        double n = down[k], r = rim[k], a = Rand.at(seed ^ 8, X, Z);
        if (land.top(X, Z) != y) return;
        if (n < 0) { // borde
            double d = r - q.yard(X, Z);
            if (d > 4 || r > q.R + 1 && w.get(X, y, Z).is(BlockTags.TERRACOTTA) || Noise.fbm(seed ^ 9, X / 8.0, Z / 8.0) + Math.max(0, d) * .09 > .72) return;
            w.set(X, y, Z, B.mix(YARD).at(seed, X, y, Z));
            double way = Math.abs(across(X, Z));
            if (r > q.R + 1.2 && r < q.R + 2.6 && (way > 6 || way < 0) && Noise.n2(seed ^ 10, X / 6.0, Z / 6.0) < .74) {
                w.set(X, y, Z, "cobblestone");
                w.set(X, y + 1, Z, "createdeco:industrial_iron_mesh_fence|iron_bars");
                if (a < .75) w.set(X, y + 2, Z, "createdeco:industrial_iron_mesh_fence|iron_bars");
            }
            return;
        }
        BlockState here = w.get(X, y, Z);
        boolean vein = here.is(Tags.Blocks.ORES) || here.is(Tags.Blocks.STORAGE_BLOCKS);
        if (n >= q.turns) { // fondo: charcos quietos, siempre un bloque por debajo de lo que los rodea
            boolean pool = pool(x, z);
            if (pool && pool(x - 1, z) && pool(x + 1, z) && pool(x, z - 1) && pool(x, z + 1)) { w.set(X, y, Z, "water"); w.set(X, y - 1, Z, a < .5 ? "gravel" : "clay"); }
            else if (pool) w.set(X, y, Z, a < .6 ? "mud" : "gravel");
            else if (!vein && f2[k] >> 1 == q.g - q.depth() && a < .55) w.set(X, y, Z, B.mix("gravel*3,cobbled_deepslate*3,tuff*2,coarse_dirt").at(seed, X, y, Z));
            return;
        }
        double u = into(r, n), end = q.lane - u;
        if (u < talus(X, Z)) return; // pie de talud: se ve la roca
        if (vein && (end < 2 || Noise.n2(seed ^ 18, X / 9.0, Z / 9.0) > .3)) { if ((f2[k] & 1) != 0) w.set(X, y + 1, Z, B.mix(SLABS).at(seed, X, y, Z)); return; } // la veta sigue por el suelo
        if (end > .9) w.set(X, y, Z, B.mix(ROAD).at(seed, X, y, Z));
        if ((f2[k] & 1) != 0) { w.set(X, y + 1, Z, B.mix(SLABS).at(seed, X, y, Z)); return; }
        if (u < talus(X, Z) + 1 && a < .1) w.set(X, y + 1, Z, a < .03 ? "cobblestone" : "cobblestone_slab");
        else if (end < 1 && Noise.n2(seed ^ 11, X / 5.0, Z / 5.0) < .62) w.set(X, y + 1, Z, a < .5 ? "coarse_dirt" : a < .8 ? "cobblestone" : "cobblestone_slab"); // cordón de seguridad
        else if (u < 2.4 && a > .95 && q.theme.green > .3) w.set(X, y + 1, Z, a > .975 ? "dead_bush" : "short_grass");
    }

    private boolean pool(int x, int z) { int k = i(x, z); return down[k] >= q.turns && q.R - rim[k] > q.turns * q.lane + 2.5 && q.bed(w.x0 + x, w.z0 + z) > (q.size == 0 ? .52 : .6); }

    /** Distancia al eje del camino de entrada; negativa en el lado contrario del cráter. */
    private double across(int x, int z) {
        int f = (x - q.x) * q.gate.getStepX() + (z - q.z) * q.gate.getStepZ();
        return f < 0 ? -1e3 : Math.abs((x - q.x) * q.gate.getStepZ() + (z - q.z) * q.gate.getStepX());
    }
}
