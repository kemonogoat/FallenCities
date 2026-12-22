package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.build.B;
import com.fallencities.build.Homes;
import com.fallencities.build.Theme;
import com.fallencities.build.Vox;
import com.fallencities.plan.*;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;

/** Convierte el plano en bloques, un chunk cada vez. */
public final class CityGen {
    /** Lo que hay que saltarse de la decoración natural en el chunk que se está decorando en este hilo. */
    public static final ThreadLocal<Integer> SKIP = ThreadLocal.withInitial(() -> 0);
    public static final int WATER = 1, NATURE = 2;

    /** Tiempo acumulado, para /fallencities info. */
    public static final java.util.concurrent.atomic.LongAdder NANOS = new java.util.concurrent.atomic.LongAdder(), CHUNKS = new java.util.concurrent.atomic.LongAdder();

    private final W w;
    private final WorldPlan plan;
    private final Cols c;
    private final int x0, z0;
    private final int[] top = new int[256];
    private final long seed;
    private Theme theme;
    /** El suelo natural del chunk es arena o terracota. */
    private boolean sandy;
    private City city;

    private CityGen(WorldGenLevel l, ChunkAccess ch, WorldPlan p, Cols cols) { w = new W(l, ch); plan = p; c = cols; x0 = w.x0; z0 = w.z0; seed = p.seed; }

    public static void run(WorldGenLevel l, ChunkAccess ch, ChunkGenerator g) {
        SKIP.set(0);
        WorldPlan p = WorldPlan.of(g);
        if (p == null) return;
        long t0 = System.nanoTime();
        int cx = ch.getPos().x, cz = ch.getPos().z;
        Cols cols = p.cols(cx, cz);
        CityGen q = new CityGen(l, ch, p, cols);
        q.city = p.cityNear(q.x0 + 8, q.z0 + 8, 24);
        if (cols.any) q.surface();
        if (q.city != null) q.under();
        Cable cable = p.cableNear(q.x0 + 8, q.z0 + 8);
        if (cable != null) CableGen.run(q.w, cable, p.t);
        if (cols.any) { NANOS.add(System.nanoTime() - t0); CHUNKS.increment(); }
    }

    private int i(int x, int z) { return c.i(x, z); }

    private Theme themeAt(int x, int y, int z) {
        Holder<Biome> b = w.level.getBiome(new BlockPos(x, y, z));
        return Terrain.theme(b);
    }

    /* ---------- superficie ---------- */

    private void surface() {
        int near = 0, own = 0;
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int y = Math.min(w.max - 1, w.chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x0 + x, z0 + z));
            while (y > w.min + 1 && !W.ground(w.get(x0 + x, y, z0 + z))) y--;
            top[z * 16 + x] = y;
            byte k = c.kind[i(x0 + x, z0 + z)];
            if (k != Cols.NONE) { own++; if (k != Cols.ROAD && k != Cols.TUNNEL && k != Cols.BRIDGE) near++; }
        }
        theme = themeAt(x0 + 8, top[136], z0 + 8);
        int dune = 0;
        for (int k = 0; k < 256; k += 5) { BlockState b = w.get(x0 + k % 16, top[k], z0 + k / 16); if (b.is(net.minecraft.tags.BlockTags.SAND) || b.is(net.minecraft.tags.BlockTags.TERRACOTTA)) dune++; }
        sandy = dune > 18;
        SKIP.set((own > 0 ? WATER : 0) | (near > 70 ? NATURE : 0));
        apron();
        for (int z = z0; z < z0 + 16; z++) for (int x = x0; x < x0 + 16; x++) column(x, z);
        lots();
        details();
        props();
        if (city != null && city.viaduct != null) viaduct(city.viaduct);
    }

    /** Lo de fuera se une a lo planeado con taludes, nunca con muros verticales. */
    private void apron() {
        int N = Cols.N;
        float[] hi = new float[N * N], lo = new float[N * N];
        for (int k = 0; k < N * N; k++) {
            byte q = c.kind[k];
            boolean src = q != Cols.NONE && q != Cols.BRIDGE && q != Cols.TUNNEL;
            hi[k] = src ? c.h2[k] / 2 : 999; lo[k] = src ? c.h2[k] / 2 : -999;
        }
        float s = .8f, d = 1.13f;
        for (int z = 0; z < N; z++) for (int x = 0; x < N; x++) {
            int k = z * N + x;
            if (x > 0) relax(hi, lo, k, k - 1, s);
            if (z > 0) { relax(hi, lo, k, k - N, s); if (x > 0) relax(hi, lo, k, k - N - 1, d); if (x < N - 1) relax(hi, lo, k, k - N + 1, d); }
        }
        for (int z = N - 1; z >= 0; z--) for (int x = N - 1; x >= 0; x--) {
            int k = z * N + x;
            if (x < N - 1) relax(hi, lo, k, k + 1, s);
            if (z < N - 1) { relax(hi, lo, k, k + N, s); if (x < N - 1) relax(hi, lo, k, k + N + 1, d); if (x > 0) relax(hi, lo, k, k + N - 1, d); }
        }
        for (int z = z0; z < z0 + 16; z++) for (int x = x0; x < x0 + 16; x++) {
            int k = i(x, z);
            if (c.kind[k] != Cols.NONE) continue;
            int t = top[(z - z0) * 16 + x - x0];
            double wob = Rand.at(seed ^ 5, x, z) * .9;
            int h = (int) Math.floor(hi[k] + wob), l = (int) Math.ceil(lo[k] - wob);
            if (t > h) { BlockState skin = w.get(x, t, z), under = w.get(x, t - 1, z); clear(x, z, h + 1, t); w.set(x, h, z, h - 1 > plan.t.sea - 2 ? soil(skin) : skin); if (t - h < 6) w.set(x, h - 1, z, under); top[(z - z0) * 16 + x - x0] = h; }
            else if (t < l) {
                if (l < plan.t.sea - 1 && t < plan.t.sea - 1 && plan.t.sea - t > 10) continue; // mar abierto
                BlockState skin = w.get(x, t, z);
                for (int y = t; y < l; y++) w.set(x, y, z, l - y > 3 ? B.s("stone") : B.s("dirt"));
                w.set(x, l, z, l < plan.t.sea ? B.s("gravel") : soil(skin));
                top[(z - z0) * 16 + x - x0] = l;
            }
        }
    }

    private static void relax(float[] hi, float[] lo, int k, int o, float s) { if (hi[o] + s < hi[k]) hi[k] = hi[o] + s; if (lo[o] - s > lo[k]) lo[k] = lo[o] - s; }

    /** Piel natural: conserva arena, terracota, etc. de la zona; la roca pelada recibe hierba. */
    private BlockState soil(BlockState s) {
        if (s.is(net.minecraft.tags.BlockTags.SAND) || s.is(net.minecraft.tags.BlockTags.TERRACOTTA) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.MUD)) return s;
        return sandy ? B.s("sand") : B.s("grass_block");
    }

    private void clear(int x, int z, int a, int b) {
        int t = Math.max(b, w.chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z));
        for (int y = Math.max(a, w.min + 1); y <= t; y++) if (!w.get(x, y, z).isAir()) w.set(x, y, z, B.AIR);
        // restos de árboles vecinos ya plantados
        for (int y = t + 1, n = 0; n < 24 && y < w.max; y++, n++) if (!w.get(x, y, z).isAir()) w.set(x, y, z, B.AIR);
    }

    /** Deja el suelo macizo hasta y (sin pisarlo) y despejado por encima. */
    private void level(int x, int z, int y) {
        int t = top[(z - z0) * 16 + x - x0];
        clear(x, z, y + 1, t);
        for (int k = y - 1; k > t; k--) w.set(x, k, z, y - k < 4 ? B.s("dirt") : B.s("stone"));
        for (int k = Math.min(y - 1, t); k > y - 7; k--) { BlockState s = w.get(x, k, z); if (s.isAir() || !s.getFluidState().isEmpty()) w.set(x, k, z, B.s("stone")); }
    }

    static final String[] ASPHALT = {"gray_concrete*6,gray_concrete_powder*3,cyan_terracotta,cobbled_deepslate", "gray_concrete*3,gray_concrete_powder*3,cobbled_deepslate*2,tuff*2,gravel*2,coarse_dirt",
            "gravel*4,coarse_dirt*2,gray_concrete_powder,cobbled_deepslate,tuff,cobblestone", "dirt_path*6,coarse_dirt*3,gravel*2,rooted_dirt"};
    static final String PAVE = "smooth_stone*5,andesite*2,stone,cobblestone", PAVE_SLAB = "smooth_stone_slab*5,andesite_slab*2,stone_slab,cobblestone_slab";

    private void column(int x, int z) {
        int k = i(x, z), kind = c.kind[k];
        if (kind == Cols.NONE) return;
        int h2 = c.h2[k], y = Math.floorDiv(h2, 2), aux = c.aux[k], off = aux < 0 ? 99 : (aux & 255) - 64, hw = aux >> 8 & 255;
        boolean half = (h2 & 1) != 0;
        double wear = Noise.fbm(seed ^ 0xA5, x * .06, z * .06), fine = Rand.at(seed ^ 0xB6, x, z);
        switch (kind) {
            case Cols.LOT -> {
                level(x, z, y);
                int low = y;
                for (int d = 0; d < 4; d++) { int q = i(x + (d == 0 ? 1 : d == 1 ? -1 : 0), z + (d == 2 ? 1 : d == 3 ? -1 : 0)); if (c.kind[q] != Cols.LOT || c.h2[q] < h2 - 2) if (c.kind[q] != Cols.NONE) low = Math.min(low, c.h2[q] / 2); }
                for (int q = low; q < y; q++) w.set(x, q, z, B.mix("stone_bricks*4,cracked_stone_bricks,mossy_stone_bricks*2,cobblestone").at(seed, x, q, z));
                w.set(x, y, z, soil(w.get(x, Math.min(y, top[(z - z0) * 16 + x - x0]), z)));
                weeds(x, y + 1, z, .3);
            }
            case Cols.GREEN -> { level(x, z, y); w.set(x, y, z, fine < .12 ? B.s("coarse_dirt") : sandy ? B.s("sand") : B.s("grass_block")); weeds(x, y + 1, z, .55); }
            case Cols.WALK -> {
                level(x, z, y);
                boolean gone = wear > .74;
                if (half) w.set(x, y, z, "stone");
                else w.set(x, y, z, "smooth_stone");
                if (gone) { w.set(x, y, z, sandy ? B.s("sand") : B.s(fine < .6 ? "grass_block" : "rooted_dirt")); if (half) w.set(x, y + 1, z, fine < .5 ? "cobblestone_slab" : "andesite_slab"); else weeds(x, y + 1, z, .7); }
                else w.set(x, y + 1, z, half ? B.mix(PAVE).at(seed, x, y, z) : B.mix(PAVE_SLAB).at(seed, x, y, z));
            }
            case Cols.LANE, Cols.MEDIAN -> { level(x, z, y); lane(x, z, y, half, kind == Cols.MEDIAN, off, hw, c.along[k], wear, fine, aux < 0); }
            case Cols.ROAD -> { level(x, z, y); road(x, z, y, half, off, aux >> 20, c.along[k], wear, fine); }
            case Cols.BRIDGE -> bridge(x, z, y, half, off, hw, aux, c.along[k], wear, fine);
            case Cols.TUNNEL -> tunnel(x, z, y, half, off, hw, aux, c.along[k], wear, fine);
            default -> {}
        }
    }

    private void weeds(int x, int y, int z, double p) {
        double n = Noise.fbm(seed ^ 0xC7, x * .09, z * .09), k = Rand.at(seed ^ 0xD8, x, z);
        if (sandy) { if (k < .02 * p) w.set(x, y, z, "dead_bush"); return; }
        p *= Math.max(.5, theme.green) * FCConfig.GREEN.get();
        if (k > p * (n + .35)) return;
        k = Rand.at(seed ^ 0xE9, x, z);
        if (k < .62) w.set(x, y, z, "short_grass");
        else if (k < .76) { w.set(x, y, z, "tall_grass[half=lower]"); w.set(x, y + 1, z, "tall_grass[half=upper]"); }
        else if (k < .84) w.set(x, y, z, "fern");
        else if (k < .9 && theme != Theme.COLD) w.set(x, y, z, "azalea_leaves[persistent=true]");
        else if (k < .96) w.set(x, y, z, new String[]{"dandelion", "poppy", "oxeye_daisy", "azure_bluet", "cornflower"}[(int) (n * 50) % 5]);
        else w.set(x, y, z, "moss_carpet");
    }

    private void lane(int x, int z, int y, boolean half, boolean median, int off, int hw, int along, double wear, double fine, boolean cross) {
        int e = along >> 1;
        boolean suburb = (along & 1) != 0;
        int q = wear < .5 ? 0 : wear < .72 || !suburb && wear < .8 ? 1 : 2;
        BlockState s = B.mix(ASPHALT[q]).at(seed, x, y, z);
        if (median && !cross) {
            // mediana con jardinera descuidada
            boolean bed = e % 9 < 6;
            w.set(x, y, z, "stone_bricks");
            if (half) { w.set(x, y + 1, z, bed ? "moss_block" : "stone_brick_slab"); return; }
            w.set(x, y + 1, z, bed ? theme == Theme.DRY ? "coarse_dirt" : "grass_block" : "stone_brick_slab");
            if (bed) { if (fine < .3 && theme != Theme.DRY) w.set(x, y + 2, z, fine < .1 ? "azalea" : "oak_leaves[persistent=true]"); else weeds(x, y + 2, z, 1); }
            return;
        }
        if (q < 2 && !cross && fine > .18) {
            int o = Math.abs(off);
            if (e == 1 || e == 2) { if ((off & 1) != 0) s = B.s("white_concrete"); } // paso de cebra
            else if (hw == 5 && o == 0 && e % 7 < 3) s = B.s("yellow_terracotta");
            else if (hw == 8 && o == 3 && e % 7 < 3) s = B.s("white_concrete_powder");
        }
        if (q == 2 && fine < .45 && theme != Theme.DRY) s = B.s(fine < .2 ? "grass_block" : "moss_block");
        w.set(x, y, z, s);
        if (half) w.set(x, y + 1, z, q == 2 && fine < .3 ? "cobblestone_slab" : "cobbled_deepslate_slab");
        else if (q == 2 && fine < .3) weeds(x, y + 1, z, 1.2);
        else if (sandy && wear > .6 && fine < .5) w.set(x, y, z, "sand");
    }

    private void road(int x, int z, int y, boolean half, int off, int q, int along, double wear, double fine) {
        int o = Math.abs(off);
        if (q == 4) { // el camino se pierde
            w.set(x, y, z, o <= 2 && fine < .5 ? B.s("coarse_dirt") : soil(w.get(x, y - 1, z)));
            if (o > 1) weeds(x, y + 1, z, .5);
            return;
        }
        if (q >= 2) {
            if (o == 5 || o == 4 && fine < .5) { w.set(x, y, z, soil(w.get(x, y - 1, z))); weeds(x, y + 1, z, .5); return; }
            w.set(x, y, z, B.mix(ASPHALT[q]).at(seed, x, y, z));
            if (q == 3 && sandy && fine < .4) w.set(x, y, z, "sand");
            return;
        }
        if (o == 5) { w.set(x, y, z, fine < .5 ? B.s("gravel") : soil(w.get(x, y - 1, z))); if (fine > .6) weeds(x, y + 1, z, .6); return; }
        BlockState s = B.mix(ASPHALT[q]).at(seed, x, y, z);
        boolean broken = q == 1 && wear > .56;
        if (broken && fine < .5) s = sandy ? B.s("sand") : B.s(fine < .25 ? "grass_block" : "coarse_dirt");
        else if (o == 0 && along % 9 < 5 && fine > .2) s = B.s("yellow_terracotta");
        w.set(x, y, z, s);
        if (half) w.set(x, y + 1, z, o == 0 && along % 9 < 5 ? "cut_sandstone_slab" : "cobbled_deepslate_slab");
        else if (broken && fine < .25) weeds(x, y + 1, z, 1);
    }

    private void bridge(int x, int z, int y, boolean half, int off, int hw, int aux, int along, double wear, double fine) {
        int o = Math.abs(off), u = along < 0 ? 0 : (aux >> 20) >= 0 && hw == 5 && c.ref[i(x, z)] instanceof Road ? along : along >> 1, t = top[(z - z0) * 16 + x - x0];
        boolean lost = aux >> 20 == 5, pier = u % 18 < 2 && o <= hw - 1, gap = Noise.n2(seed ^ 0xB1, x / 7.0, z / 7.0) > .86 && o > 1;
        if (lost && (!pier || u % 36 >= 18 || o > 1)) return;
        if (lost) y -= 2 + (int) (Rand.at(seed, u / 36, 5) * 6);
        clear(x, z, y + 1, Math.min(t, y + 40));
        if (t >= y) for (int k = y + 1; k <= t; k++) w.set(x, k, z, B.AIR);
        if (pier) for (int k = y - 2; k > Math.min(t, y - 2) - 2; k--) w.set(x, k, z, B.mix("stone_bricks*5,cracked_stone_bricks*2,mossy_stone_bricks*2").at(seed, x, k, z));
        if (o >= hw - 1 || pier) w.set(x, y - 1, z, B.mix("stone_bricks*4,cracked_stone_bricks,mossy_stone_bricks").at(seed, x, y - 1, z));
        if (gap || lost) return;
        w.set(x, y, z, o == hw ? B.s("polished_andesite") : B.mix(ASPHALT[wear > .55 ? 1 : 0]).at(seed ^ 1, x, y, z).is(Blocks.GRAVEL) ? B.s("cobbled_deepslate") : solidMix(x, y, z));
        if (o == 0 && u % 9 < 5) w.set(x, y, z, "yellow_terracotta");
        if (half) w.set(x, y + 1, z, o == hw ? "andesite_slab" : "cobbled_deepslate_slab");
        if (o == hw && fine > .15) w.set(x, y + (half ? 2 : 1), z, u % 6 == 0 ? "stone_brick_wall" : "stone_brick_slab");
    }

    /** Sin bloques con gravedad: debajo no hay nada. */
    private BlockState solidMix(int x, int y, int z) { return B.mix("gray_concrete*7,cyan_terracotta*2,cobbled_deepslate*2,tuff").at(seed, x, y, z); }

    private void tunnel(int x, int z, int y, boolean half, int off, int hw, int aux, int along, double wear, double fine) {
        int o = Math.abs(off), t = top[(z - z0) * 16 + x - x0], u = c.ref[i(x, z)] instanceof Road ? along : along >> 1, H = 7;
        boolean covered = t >= y + H + 2;
        if (!covered) { level(x, z, y); }
        BlockState wall = B.mix("stone_bricks*5,cracked_stone_bricks*2,mossy_stone_bricks,andesite*2").at(seed, x, y + 3, z);
        if (o == hw) {
            if (covered) for (int k = y; k <= y + H; k++) w.set(x, k, z, B.mix("stone_bricks*5,cracked_stone_bricks*2,mossy_stone_bricks,andesite*2").at(seed, x, k, z));
            else { for (int k = y; k <= Math.max(y + 1, Math.min(t, y + H)); k++) w.set(x, k, z, wall); }
            return;
        }
        w.set(x, y - 1, z, "stone");
        w.set(x, y, z, o == 0 && u % 9 < 5 ? B.s("yellow_terracotta") : solidMix(x, y, z));
        for (int k = y + 1; k < y + H - (o == hw - 1 ? 1 : 0); k++) w.set(x, k, z, B.AIR);
        if (half) w.set(x, y + 1, z, "cobbled_deepslate_slab");
        if (covered) {
            for (int k = y + H - (o == hw - 1 ? 1 : 0); k <= y + H; k++) w.set(x, k, z, B.mix("stone_bricks*5,cracked_stone_bricks*2,mossy_stone_bricks,andesite*2").at(seed, x, k, z));
            if (o == 2 && u % 12 == 0) w.set(x, y + H - 1, z, fine < .3 ? "lantern[hanging=true]" : "redstone_lamp");
            // derrumbe parcial
            if (Noise.n2(seed ^ 0x7E, x / 6.0, z / 6.0) > .84) { int q = 1 + (int) (fine * 3); for (int k = 1; k <= q; k++) w.set(x, y + k, z, fine < .5 ? "cobblestone" : "gravel"); }
        }
    }

    /* ---------- edificios y objetos ---------- */

    private void lots() {
        Lot prev = null;
        java.util.Set<Lot> seen = new java.util.HashSet<>();
        for (int z = z0; z < z0 + 16; z++) for (int x = x0; x < x0 + 16; x++) {
            int k = i(x, z);
            if (c.kind[k] != Cols.LOT || c.ref[k] == prev) continue;
            prev = (Lot) c.ref[k];
            if (!seen.add(prev) || prev.empty()) continue;
            Vox v = prev.vox();
            w.blit(v, prev.x0, prev.level - v.g, prev.z0, prev.type.equals("mill"));
        }
    }

    /** Árboles en solares y patios, en una rejilla fija para que no dependan del chunk. */
    private void details() {
        int S = 8;
        for (int gz = Math.floorDiv(z0 - 6, S); gz * S <= z0 + 21; gz++) for (int gx = Math.floorDiv(x0 - 6, S); gx * S <= x0 + 21; gx++) {
            Rand r = new Rand(Rand.hash(seed ^ 0x7EE, gx, gz));
            int x = gx * S + r.i(1, S - 2), z = gz * S + r.i(1, S - 2);
            if (x < c.x0 || z < c.z0 || x >= c.x0 + Cols.N || z >= c.z0 + Cols.N) continue;
            int k = i(x, z);
            boolean green = c.kind[k] == Cols.GREEN || c.kind[k] == Cols.LOT && ((Lot) c.ref[k]).empty();
            if (!green || !r.chance(Math.min(.85, .5 * theme.green + .12) * Math.min(1.3, FCConfig.GREEN.get()))) continue;
            Vox t = Homes.streetTree(r, theme);
            soft(t, x - 5, c.h2[k] / 2, z - 5);
        }
    }

    /** Pega sin pisar nada construido. */
    private void soft(Vox v, int ox, int oy, int oz) {
        for (int x = Math.max(x0, ox); x < Math.min(x0 + 16, ox + v.sx); x++) for (int z = Math.max(z0, oz); z < Math.min(z0 + 16, oz + v.sz); z++) for (int y = 0; y < v.sy; y++) {
            BlockState s = v.get(x - ox, y, z - oz);
            if (s == null || s.isAir()) continue;
            BlockState b = w.get(x, oy + y, z);
            if (y == 0 || b.isAir() || b.canBeReplaced()) w.set(x, oy + y, z, s);
        }
    }

    private void props() {
        if (city != null) props(city.props);
        for (Road r : plan.roadsNear(x0 + 8, z0 + 8, 32)) if (r.near(x0 >> 4, z0 >> 4, 0)) props(r.props);
    }

    private void props(List<Prop> l) {
        for (Prop p : l) {
            int pad = PropArt.pad(p.type());
            if (p.x() - pad > x0 + 15 || p.x() + p.w() + pad <= x0 || p.z() - pad > z0 + 15 || p.z() + p.d() + pad <= z0) continue;
            Vox v = PropArt.make(p, theme);
            int ox = p.x() - (v.sx - p.w()) / 2, oz = p.z() - (v.sz - p.d()) / 2;
            if (p.type().equals("tree") || p.type().equals("lamp")) soft(v, ox, p.y(), oz);
            else w.blit(v, ox, p.y() - v.g, oz, false);
        }
    }

    /* ---------- autopista elevada ---------- */

    private void viaduct(Viaduct v) {
        for (int z = z0; z < z0 + 16; z++) for (int x = x0; x < x0 + 16; x++) {
            int u = v.alongX ? x : z, o = (v.alongX ? z : x) - v.line, a = Math.abs(o);
            if (a > Viaduct.W || u < v.u0 || u > v.u1) continue;
            int d2 = v.deck2(u), y = Math.floorDiv(d2, 2), g = v.city.axisY(v.alongX, v.line, u);
            boolean half = (d2 & 1) != 0, down = v.fallen(u);
            BlockState con = B.mix("light_gray_concrete*4,stone*2,andesite*2,cobblestone,white_concrete_powder").at(seed, x, y, z);
            if (con.is(Blocks.WHITE_CONCRETE_POWDER)) con = B.s("smooth_stone");
            if (y - g < 5) { for (int k = g; k < y; k++) w.set(x, k, z, con); }
            else {
                int m = Math.floorMod(u - v.u0, 14);
                if (m < 2 && a <= 1) for (int k = g; k < y; k++) w.set(x, k, z, B.mix("light_gray_concrete*4,stone*2,andesite*2,cobblestone").at(seed, x, k, z));
                if (m < 2 && !down) w.set(x, y - 1, z, con);
            }
            if (down) { // tramo caído: losas sobre la avenida
                double n = Noise.n2(seed ^ 0xFA, x / 3.0, z / 3.0);
                int h = (int) (n * 4.5);
                for (int k = 1; k <= h; k++) w.set(x, g + k, z, k == h ? B.mix(ASPHALT[0]).at(seed, x, k, z) : con);
                if (n > .8) w.set(x, g + h + 1, z, "createdeco:industrial_iron_bars|iron_bars");
                continue;
            }
            boolean torn = v.fallen(u + 2) || v.fallen(u - 2);
            if (torn && Rand.at(seed, x, z) < .5) { if (Rand.at(seed, z, x) < .5) w.set(x, y, z, "createdeco:industrial_iron_bars|iron_bars"); continue; }
            w.set(x, y, z, a == Viaduct.W ? con : a == 0 && u % 8 < 4 ? B.s("yellow_terracotta") : solidMix(x, y, z));
            for (int k = y + 1; k < y + 5; k++) if (k > g + 1) w.set(x, k, z, B.AIR);
            if (half) w.set(x, y + 1, z, a == Viaduct.W ? "andesite_slab" : "cobbled_deepslate_slab");
            if (a == Viaduct.W && y - g > 1) w.set(x, y + (half ? 2 : 1), z, "stone_brick_wall");
            if (a == 2 && Rand.at(seed ^ 9, x, z) < .02) w.set(x, y + 1, z, half ? "cobblestone" : "cobblestone_slab");
            else if (a < Viaduct.W && theme.green > .3 && !half && Noise.fbm(seed ^ 0x99, x * .1, z * .1) > .62) { w.set(x, y, z, "moss_block"); weeds(x, y + 1, z, 1.2); }
        }
    }

    /* ---------- subsuelo ---------- */

    private void under() {
        if (theme == null) theme = city.theme;
        SewerGen.run(w, city, seed);
        for (Metro m : city.metro) MetroGen.run(w, m);
    }
}
