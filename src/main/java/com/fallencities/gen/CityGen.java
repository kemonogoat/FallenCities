package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.build.B;
import com.fallencities.build.Homes;
import com.fallencities.build.PripyatProps;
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
    public static final int WATER = 1, NATURE = 2, UNDER = 4,
            /** El suelo ya no está a su altura natural. */ MOVED = 16;

    /** Tiempo acumulado; lo leen las pruebas de src/dev. */
    public static final java.util.concurrent.atomic.LongAdder NANOS = new java.util.concurrent.atomic.LongAdder(), CHUNKS = new java.util.concurrent.atomic.LongAdder();

    /** Lo mismo por pasos: plan, calles y edificios, metro, afueras, teleférico, vías. */
    public static final java.util.concurrent.atomic.AtomicLongArray STEP = new java.util.concurrent.atomic.AtomicLongArray(6);

    private static long step(int k, long t) { long n = System.nanoTime(); STEP.addAndGet(k, n - t); return n; }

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
    /** Los ríos de Dynamic Waters que cruzan lo planeado. */
    private River river;

    private CityGen(WorldGenLevel l, ChunkAccess ch, WorldPlan p, Cols cols) { w = new W(l, ch); plan = p; c = cols; x0 = w.x0; z0 = w.z0; seed = p.seed; }

    public static void run(WorldGenLevel l, ChunkAccess ch, ChunkGenerator g) {
        SKIP.set(0);
        ClimateGen.reset();
        WorldPlan p = WorldPlan.of(g);
        if (p == null) return;
        long t0 = System.nanoTime();
        int cx = ch.getPos().x, cz = ch.getPos().z;
        Cols cols = p.cols(cx, cz);
        int[] was = floor(ch);
        CityGen q = new CityGen(l, ch, p, cols);
        q.city = p.cityNear(q.x0 + 8, q.z0 + 8, City.BLEND + 8);
        com.fallencities.Struct kind = q.city == null ? null : q.city.mega ? com.fallencities.Struct.METROPOLIS : com.fallencities.Struct.TOWN;
        q.w.struct = kind;
        long t = step(0, t0);
        if (cols.any || q.city != null && q.moved()) q.surface();
        if (q.city != null && cols.any) ClimateGen.run(q.w, p, q.city, cols);
        if (q.city != null && cols.any) { HoldGen.run(q.w, q.city); HoldGen.roofs(q.w, q.city); }
        t = step(1, t);
        if (q.city != null) { q.w.struct = com.fallencities.Struct.METRO; q.under(); }
        CraterGen.run(q.w, p, q.city);
        RiftGen.run(q.w, p, q.city);
        FloatGen.run(q.w, p, q.city);
        if (q.city != null) MetroGen.relay(q.w, q.city);
        q.w.struct = kind;
        t = step(2, t);
        Outskirts.run(q.w, p);
        t = step(3, t);
        Cable cable = p.cableNear(q.x0 + 8, q.z0 + 8);
        if (cable != null) CableGen.run(q.w, cable, p.t);
        t = step(4, t);
        for (Rail r : p.railsNear(q.x0 + 8, q.z0 + 8, 24)) RailGen.run(q.w, r, q.c);
        step(5, t);
        if (q.city != null) SculkGen.run(q.w, p, q.city);
        TokyoGen.run(q.w, p); // lo último: su meseta tapa lo que hubiera
        IVProps.run(q.w, p, q.city, cols); // señales y objetos de Immersive Vehicles
        IVGen.run(q.w, p, q.city, cols); // sus vehículos, sobre lo ya dibujado
        if (DeepGen.dry(p, ch)) SKIP.set(SKIP.get() | WATER);
        if (q.city != null && cols.any) FaunaGen.run(q.w, p, q.city, cols); // ya con todo puesto
        int[] now = floor(ch);
        int n = 0;
        for (int k = 0; k < 256; k++) if (now[k] != was[k]) n++;
        if (n > 7) SKIP.set(SKIP.get() | MOVED);
        if (cols.any) { NANOS.add(System.nanoTime() - t0); CHUNKS.increment(); }
    }

    /** Alturas del suelo. Las terminadas en _WG no valen: se quedan como estaban antes de construir. */
    private static int[] floor(ChunkAccess ch) {
        int[] h = new int[256];
        for (int k = 0; k < 256; k++) h[k] = ch.getHeight(Heightmap.Types.OCEAN_FLOOR, k & 15, k >> 4);
        return h;
    }

    private int i(int x, int z) { return c.i(x, z); }

    /** ¿Hay que retocar el terreno de este chunk aunque no tenga nada construido? */
    private boolean moved() { for (int k = 0; k < 9; k++) if (Math.abs(city.shift(x0 + k % 3 * 7, z0 + k / 3 * 7)) >= .5) return true; return false; }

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
            if (k != Cols.NONE) { own++; if (k != Cols.ROAD && k != Cols.TUNNEL && k != Cols.BRIDGE && k != Cols.RAIL && k != Cols.TRESTLE && k != Cols.TUBE) near++; }
        }
        theme = themeAt(x0 + 8, top[136], z0 + 8);
        int dune = 0;
        for (int k = 0; k < 256; k += 5) { BlockState b = w.get(x0 + k % 16, top[k], z0 + k / 16); if (b.is(net.minecraft.tags.BlockTags.SAND) || b.is(net.minecraft.tags.BlockTags.TERRACOTTA)) dune++; }
        sandy = dune > 18;
        boolean below = false;
        for (int k = 0; k < 256 && !below; k += 3) below = c.kind[i(x0 + k % 16, z0 + k / 16)] == Cols.TUNNEL;
        below |= city != null && city.metroNear(x0 >> 4, z0 >> 4);
        SKIP.set((own > 0 ? WATER : 0) | (near > 70 ? NATURE : 0) | (below ? UNDER : 0));
        river = new River(w, plan, city, c);
        apron();
        for (int z = z0; z < z0 + 16; z++) for (int x = x0; x < x0 + 16; x++) if (river.dry(x, z)) column(x, z);
        river.banks(top);
        lots();
        details();
        props();
        rootless();
        if (city != null && city.viaduct != null) viaduct(city.viaduct);
        if (city != null) OvergrowthGen.run(w, plan, city, c);
        Bays.clear(w, city, plan); // lo último: nada invade el hueco de un vehículo
    }

    /** Lo de fuera se une a lo planeado con taludes, nunca con muros verticales. */
    private void apron() {
        int N = Cols.N;
        float[] no = new float[N * N], lt = new float[N * N], dist = new float[N * N];
        int[] src = new int[N * N];
        for (int k = 0; k < N * N; k++) {
            byte q = c.kind[k];
            boolean on = q != Cols.NONE && q != Cols.BRIDGE && q != Cols.TUNNEL && q != Cols.TRESTLE && q != Cols.TUBE;
            dist[k] = on ? 0 : 999; src[k] = c.h2[k] >> 1;
            no[k] = 999; lt[k] = -999;
            if (q == Cols.TUNNEL) { // la ladera arropa la boca, sin caja de piedra al aire; solo un poco por encima del monte que ya hay
                int X = c.x0 + k % N, Z = c.z0 + k / N;
                lt[k] = (float) Math.min(c.h2[k] / 2 + 8, 5 + plan.t.at(X, Z) + (city == null ? 0 : city.shift(X, Z)));
            }
        }
        for (int z = 0; z < N; z++) for (int x = 0; x < N; x++) {
            int k = z * N + x;
            if (x > 0) { near(dist, src, k, k - 1, 1); relax(no, lt, k, k - 1, 1.4f); }
            if (z > 0) { near(dist, src, k, k - N, 1); relax(no, lt, k, k - N, 1.4f); if (x > 0) { near(dist, src, k, k - N - 1, 1.41f); relax(no, lt, k, k - N - 1, 1.98f); } if (x < N - 1) { near(dist, src, k, k - N + 1, 1.41f); relax(no, lt, k, k - N + 1, 1.98f); } }
        }
        for (int z = N - 1; z >= 0; z--) for (int x = N - 1; x >= 0; x--) {
            int k = z * N + x;
            if (x < N - 1) { near(dist, src, k, k + 1, 1); relax(no, lt, k, k + 1, 1.4f); }
            if (z < N - 1) { near(dist, src, k, k + N, 1); relax(no, lt, k, k + N, 1.4f); if (x < N - 1) { near(dist, src, k, k + N + 1, 1.41f); relax(no, lt, k, k + N + 1, 1.98f); } if (x > 0) { near(dist, src, k, k + N - 1, 1.41f); relax(no, lt, k, k + N - 1, 1.98f); } }
        }
        for (int z = z0; z < z0 + 16; z++) for (int x = x0; x < x0 + 16; x++) {
            int k = i(x, z);
            if (!river.dry(x, z)) continue;
            if (city != null && (c.kind[k] == Cols.NONE || c.kind[k] == Cols.TUNNEL || c.kind[k] == Cols.BRIDGE || c.kind[k] == Cols.TRESTLE || c.kind[k] == Cols.TUBE)) shift(x, z); // también sobre los túneles: si no, queda un lomo
            if (c.kind[k] == Cols.TUNNEL) { // el monte de encima baja con el mismo talud que la carretera de la boca
                int o = (z - z0) * 16 + x - x0, m = Math.max((int) (src[k] + rise(dist[k])), c.h2[k] / 2 + 10);
                if (top[o] > m) { BlockState skin = soil(w.get(x, top[o], z)); clear(x, z, m + 1, top[o]); w.set(x, m, z, skin); w.set(x, m - 1, z, "dirt"); top[o] = m; }
                continue;
            }
            if (c.kind[k] != Cols.NONE) continue;
            int t = top[(z - z0) * 16 + x - x0];
            // cuesta tendida con ondulación propia: las curvas de nivel no salen paralelas a la calle
            double up = rise(dist[k]), wob = (Noise.fbm(seed ^ 5, x / 11.0, z / 11.0) - .5) * 4 * Math.min(1, Math.max(0, dist[k] - 2) / 5);
            int l = (int) Math.round(Math.max(dist[k] > 900 ? -999 : src[k] - up + wob, lt[k])), h = Math.max(l, dist[k] > 900 ? 999 : (int) Math.round(src[k] + up + wob));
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

    /** Cuánto puede apartarse el terreno a d bloques de lo construido: llano al principio, tendido después y libre a lo lejos, donde manda el monte. */
    private static double rise(double d) { return d <= 2 ? 0 : (d - 2) * .36 + (d > 10 ? (d - 10) * (d - 10) * .16 : 0); }

    /** Distancia a lo construido más cercano, y su altura. */
    private static void near(float[] dist, int[] src, int k, int o, float s) { if (dist[o] + s < dist[k]) { dist[k] = dist[o] + s; src[k] = src[o]; } }

    /** El campo de alrededor sube o baja poco a poco hasta la altura de la ciudad. */
    private void shift(int x, int z) {
        int o = (z - z0) * 16 + x - x0, t = top[o], sea = plan.t.sea;
        // donde la pendiente la pone el retoque, el ruido rompe las terrazas rectas; en llano no añade nada
        double g = Math.abs(city.shift(x + 3, z) - city.shift(x - 3, z)) + Math.abs(city.shift(x, z + 3) - city.shift(x, z - 3));
        int n = t + (int) Math.round(city.shift(x, z) + (Noise.n2(seed ^ 0x51, x / 7.0, z / 7.0) - .5) * 1.8 * Math.min(1, g * 1.2));
        if (n == t) return;
        BlockState skin = w.get(x, t, z), under = w.get(x, t - 1, z);
        if (n < t) {
            clear(x, z, n + 1, t);
            for (int k = n - 1; k > n - 5; k--) { BlockState s = w.get(x, k, z); if (s.isAir() || !s.getFluidState().isEmpty()) w.set(x, k, z, "stone"); }
            w.set(x, n, z, n >= sea - 1 ? soil(skin) : skin);
            w.set(x, n - 1, z, under); w.set(x, n - 2, z, under);
        } else {
            for (int k = t; k < n; k++) w.set(x, k, z, n - k > 3 ? B.s("stone") : B.s("dirt"));
            w.set(x, n, z, n >= sea - 1 ? soil(skin) : B.s(Rand.at(seed ^ 3, x, z) < .5 ? "gravel" : "dirt"));
        }
        top[o] = n;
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
        int t = top[(z - z0) * 16 + x - x0], q = i(x, z);
        if (river.span(x, z, y, c.kind[q], c.along[q], c.aux[q])) return;
        clear(x, z, y + 1, t);
        for (int k = y - 1; k > t; k--) w.set(x, k, z, y - k < 4 ? B.s(sandy ? "sandstone" : "dirt") : B.s("stone"));
        for (int k = Math.min(y - 1, t); k > y - 7; k--) { BlockState s = w.get(x, k, z); if (s.isAir() || !s.getFluidState().isEmpty()) w.set(x, k, z, B.s("stone")); }
    }

    static final String[] ASPHALT = {"gray_concrete*14,gray_concrete_powder*4,cyan_terracotta", "gray_concrete*7,gray_concrete_powder*5,cyan_terracotta*2,cobbled_deepslate*2,tuff,gravel",
            "gravel*4,coarse_dirt*2,gray_concrete_powder,cobbled_deepslate,tuff,cobblestone", "dirt_path*6,coarse_dirt*3,gravel*2,rooted_dirt"};
    static final String PAVE = "smooth_stone*14,andesite*2,stone*2,cobblestone", PAVE_SLAB = "smooth_stone_slab*14,andesite_slab*2,stone_slab*2,cobblestone_slab",
            OLD_SLAB = "smooth_stone_slab*8,andesite_slab*3,cobblestone_slab*3,mossy_cobblestone_slab*4,mossy_stone_brick_slab*2";

    private void column(int x, int z) {
        int k = i(x, z), kind = c.kind[k];
        if (kind == Cols.NONE) return;
        int h2 = c.h2[k], y = Math.floorDiv(h2, 2), aux = c.aux[k], off = aux < 0 ? 99 : (aux & 255) - 64, hw = aux >> 8 & 255;
        boolean half = (h2 & 1) != 0;
        double wear = Noise.fbm(seed ^ 0xA5, x * .06, z * .06), fine = Rand.at(seed ^ 0xB6, x, z);
        boolean wild = city != null && city.pripyat; // Prípiat: el bosque se ha comido calles y aceras
        if (wild && (kind == Cols.WALK || kind == Cols.LANE)) wear += .14;
        switch (kind) {
            case Cols.LOT -> {
                level(x, z, y);
                int low = y;
                for (int d = 0; d < 4; d++) { int q = i(x + (d == 0 ? 1 : d == 1 ? -1 : 0), z + (d == 2 ? 1 : d == 3 ? -1 : 0)); if (c.kind[q] != Cols.LOT || c.h2[q] < h2 - 2) if (c.kind[q] != Cols.NONE) low = Math.min(low, c.h2[q] / 2); }
                for (int q = low; q < y; q++) w.set(x, q, z, B.mix("stone_bricks*4,cracked_stone_bricks,mossy_stone_bricks*2,cobblestone").at(seed, x, q, z));
                w.set(x, y, z, low < y ? B.s("stone_bricks") : ground(x, y, z, w.get(x, Math.min(y, top[(z - z0) * 16 + x - x0]), z), ((Lot) c.ref[k]).empty()));
                if (low == y)
                    weeds(x, y + 1, z, urban(x, z) && !((Lot) c.ref[k]).empty() ? .08 : .3);
            }
            case Cols.GREEN -> { level(x, z, y); w.set(x, y, z, fine < .12 ? B.s("coarse_dirt") : ground(x, y, z, B.s("grass_block"), true)); weeds(x, y + 1, z, wild ? 1 : .55); }
            case Cols.LAWN -> { // isleta: césped cuidado con alguna flor
                level(x, z, y);
                w.set(x, y, z, "grass_block");
                if (half) w.set(x, y + 1, z, "mossy_stone_brick_slab");
                else if (fine < .16) w.set(x, y + 1, z, fine < .06 ? "short_grass" : new String[]{"dandelion", "poppy", "oxeye_daisy", "cornflower"}[(int) (Rand.at(seed ^ 0xF1, x >> 4, z >> 4) * 4)]);
            }
            case Cols.PLAZA -> {
                level(x, z, y);
                if (c.ref[k] instanceof Rail r) { RailGen.plaza(w, r, x, y, z, wear, fine); return; }
                boolean bed = Math.floorMod(x, 13) < 4 && Math.floorMod(z, 13) < 4, gone = wear > .66;
                w.set(x, y, z, bed || gone && fine < .6 ? ground(x, y, z, B.s("grass_block"), true) : B.mix("smooth_stone*9,polished_andesite*4,andesite*2,stone").at(seed, x, y, z));
                if (rises(k, y)) w.set(x, y + 1, z, "andesite_slab"); // escalón suave hasta la terraza de al lado
                else if (bed || gone) weeds(x, y + 1, z, bed ? 1.4 : .8);
            }
            case Cols.WALK -> {
                level(x, z, y);
                // la hierba asoma en baldosas sueltas; el resto de la acera sigue llano
                boolean gone = wear > .7 && fine < (wild ? .4 : .22), old = wear > .62, curb = curb(k);
                w.set(x, y, z, half ? "stone" : "smooth_stone");
                if (half) w.set(x, y + 1, z, curb ? B.s("polished_andesite") : B.mix(PAVE).at(seed, x, y, z));
                else if (gone && !curb) { w.set(x, y, z, ground(x, y, z, B.s("grass_block"), true)); weeds(x, y + 1, z, 1.6); }
                else w.set(x, y + 1, z, curb ? B.s("polished_andesite_slab") : B.mix(old ? OLD_SLAB : PAVE_SLAB).at(seed, x, y, z));
            }
            case Cols.LANE, Cols.MEDIAN -> { level(x, z, y); lane(x, z, y, half, kind == Cols.MEDIAN, off, hw, c.along[k], wear, fine, aux < 0); }
            case Cols.ROAD -> { level(x, z, y); road(x, z, y, half, off, aux, c.along[k], wear, fine); }
            case Cols.BRIDGE -> bridge(x, z, y, half, off, hw, aux, c.along[k], wear, fine);
            case Cols.TUBE -> TubeGen.column(w, c, plan.t.sea, x, z, top[(z - z0) * 16 + x - x0]);
            case Cols.RAIL -> {
                if (river.under(x, z, y)) { RailGen.trestle(w, (Rail) c.ref[k], x, y, z, half, aux, c.along[k], top[(z - z0) * 16 + x - x0]); return; }
                BlockState nat = w.get(x, top[(z - z0) * 16 + x - x0], z); level(x, z, y); RailGen.bed(w, (Rail) c.ref[k], x, y, z, half, aux, c.along[k], soil(nat)); }
            case Cols.TRESTLE -> RailGen.trestle(w, (Rail) c.ref[k], x, y, z, half, aux, c.along[k], top[(z - z0) * 16 + x - x0]);
            case Cols.TUNNEL -> { if (c.ref[k] instanceof Rail r) RailGen.tunnel(w, r, x, y, z, half, aux, c.along[k], top[(z - z0) * 16 + x - x0]); else tunnel(x, z, y, half, off, hw, aux, c.along[k], wear, fine); }
            default -> {}
        }
    }

    private static final int[] AROUND = {1, -1, Cols.N, -Cols.N, Cols.N + 1, Cols.N - 1, 1 - Cols.N, -1 - Cols.N};

    /** Fila de la acera que toca la calzada: el bordillo sigue las curvas sin cortes. */
    private boolean curb(int k) { for (int o : AROUND) if (c.kind[k + o] == Cols.LANE || c.kind[k + o] == Cols.ROAD) return true; return false; }

    /** ¿Hay al lado otra terraza un bloque más alta? */
    private boolean rises(int k, int y) { for (int q = 0; q < 4; q++) { int o = k + AROUND[q]; if (c.kind[o] == Cols.PLAZA && c.h2[o] == 2 * y + 2) return true; } return false; }

    /** Centro de una metrópolis: entre los edificios hay pavimento, no campo. */
    private boolean urban(int x, int z) { return city != null && city.mega && !city.pripyat && city.dist(x, z) < .62 + (Noise.fbm(seed ^ 0x5A, x * .04, z * .04) - .5) * .16; }

    /** Suelo de una parcela. nat = lo que habría en el campo. */
    private BlockState ground(int x, int y, int z, BlockState nat, boolean park) {
        if (!park && urban(x, z)) return B.mix("smooth_stone*5,polished_andesite*3,stone_bricks*2,cracked_stone_bricks*2,andesite*2,coarse_dirt").at(seed, x, 0, z);
        if (sandy && city != null) return B.mix("coarse_dirt*6,rooted_dirt*2,packed_mud*2,sand*3").at(seed, x, 0, z);
        return soil(nat);
    }

    private void weeds(int x, int y, int z, double p) {
        BlockState soil = w.get(x, y - 1, z);
        if (!soil.is(net.minecraft.tags.BlockTags.DIRT) && !(sandy && soil.is(net.minecraft.tags.BlockTags.SAND))) return; // en piedra o asfalto no arraiga nada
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
            w.set(x, y + 1, z, bed ? "mossy_stone_bricks" : "stone_brick_slab");
            if (bed) { if (theme == Theme.DRY ? fine < .15 : fine < .55) w.set(x, y + 2, z, fine < .1 ? "azalea_leaves[persistent=true]" : "oak_leaves[persistent=true]"); }
            return;
        }
        if (q < 2 && !cross && fine > .18) {
            int o = Math.abs(off);
            if (e == 2 || e == 3) { if ((off & 1) != 0) s = B.s("white_concrete"); } // paso de cebra
            else if (o == 0 && e % 8 < 4) s = B.s("yellow_terracotta");
            else if (hw == 10 && o == 4 && e % 8 < 4) s = B.s("white_concrete");
        }
        if (q == 2 && fine < .45 && theme != Theme.DRY) s = B.s(fine < .2 ? "grass_block" : "moss_block");
        w.set(x, y, z, s);
        if (half) w.set(x, y + 1, z, q == 2 && fine < .3 ? B.s("cobblestone_slab") : B.mix(HALF).at(seed, x, y, z));
        else if (q == 2 && fine < .3) weeds(x, y + 1, z, 1.2);
        else if (sandy && !urban(x, z) && wear + (fine - .5) * .06 > .8) w.set(x, y, z, "sand");
    }

    /** Medios bloques del mismo tono que el asfalto: las rampas no hacen franjas. */
    static final String HALF = "polished_deepslate_slab*5,deepslate_tile_slab*3,cobbled_deepslate_slab*2";

    private void road(int x, int z, int y, boolean half, int off, int aux, int along, double wear, double fine) {
        int o = Math.abs(off), q = aux >> 20, hw = aux >> 8 & 255;
        if (q == 4) { // el camino se pierde
            w.set(x, y, z, o <= 2 && fine < .5 ? B.s("packed_mud") : soil(w.get(x, y - 1, z)));
            if (half && o < hw) w.set(x, y + 1, z, fine < .6 ? "mud_brick_slab" : "mossy_cobblestone_slab");
            else if (o > 1) weeds(x, y + 1, z, .5);
            return;
        }
        if (q >= 2) {
            if (o == hw) { w.set(x, y, z, soil(w.get(x, y - 1, z))); weeds(x, y + 1, z, .5); return; }
            w.set(x, y, z, B.mix(DIRT[q - 2]).at(seed, x, y, z));
            if (half) w.set(x, y + 1, z, q == 3 ? "mud_brick_slab" : fine < .5 ? "cobblestone_slab" : "cobbled_deepslate_slab");
            else if (q == 3 && sandy && fine < .4) w.set(x, y, z, "sand");
            else if (o == hw - 1 && fine < .3) weeds(x, y + 1, z, .8);
            return;
        }
        if (o == hw) { // arcén
            w.set(x, y, z, fine < .72 ? "gravel" : fine < .86 ? "coarse_dirt" : "andesite");
            if (half) w.set(x, y + 1, z, "cobblestone_slab");
            else if (fine > .72 && fine < .86) weeds(x, y + 1, z, 1.5);
            return;
        }
        BlockState s = B.mix(ASPHALT[q]).at(seed, x, y, z);
        boolean broken = q == 1 && wear > .56;
        if (broken && fine < .5) s = sandy ? B.s("sand") : B.s(fine < .25 ? "grass_block" : "coarse_dirt");
        else if ((aux & Road.CENTER) != 0 && along % 8 < 4 && fine > (q == 0 ? .08 : .3)) s = B.s("yellow_terracotta");
        else if ((aux & Road.EDGE) != 0 && fine > (q == 0 ? .1 : .45)) s = B.s("white_concrete"); // línea del borde, gastada
        w.set(x, y, z, s);
        if (half) w.set(x, y + 1, z, B.mix(HALF).at(seed, x, y, z));
        else if (broken && fine < .25) weeds(x, y + 1, z, 1);
    }

    /** Firme de tierra; sin tierra vegetal en el centro, para que no crezcan árboles en mitad del camino. */
    static final String[] DIRT = {"gravel*5,packed_mud*2,gray_concrete_powder,cobbled_deepslate*2,tuff*2,cobblestone", "dirt_path*6,packed_mud*3,gravel*3"};

    private void bridge(int x, int z, int y, boolean half, int off, int hw, int aux, int along, double wear, double fine) {
        int o = Math.abs(off), u = along < 0 ? 0 : c.ref[i(x, z)] instanceof Road ? along : along >> 1, t = top[(z - z0) * 16 + x - x0];
        boolean lost = aux >> 20 == 5, pier = u % 18 < 2 && o <= hw - 1, gap = Noise.n2(seed ^ 0xB1, x / 7.0, z / 7.0) > .86 && o > 1 && o < hw - 1 && !rim(x, z);
        if (lost && (!pier || u % 36 >= 18 || o > 1)) return;
        if (lost) y -= 2 + (int) (Rand.at(seed, u / 36, 5) * 6);
        clear(x, z, y + 1, Math.min(t, y + 40));
        if (t >= y) for (int k = y + 1; k <= t; k++) w.set(x, k, z, B.AIR);
        if (pier) for (int k = y - 2; k > Math.min(t, y - 2) - 2; k--) w.set(x, k, z, B.mix("stone_bricks*5,cracked_stone_bricks*2,mossy_stone_bricks*2").at(seed, x, k, z));
        if (o >= hw - 1 || pier) w.set(x, y - 1, z, B.mix("stone_bricks*4,cracked_stone_bricks,mossy_stone_bricks").at(seed, x, y - 1, z));
        if (gap || lost) return;
        boolean rim = rim(x, z);
        w.set(x, y, z, o == hw || rim ? B.s("polished_andesite") : B.mix(ASPHALT[wear > .55 ? 1 : 0]).at(seed ^ 1, x, y, z).is(Blocks.GRAVEL) ? B.s("cobbled_deepslate") : solidMix(x, y, z));
        if (line(x, z, aux, o) && u % 8 < 4) w.set(x, y, z, "yellow_terracotta");
        if (half) w.set(x, y + 1, z, o == hw || rim ? "polished_andesite" : "cobbled_deepslate_slab"); // el pretil se apoya en bloque entero
        if (!rim || merged(x, z)) return;
        // pretil continuo entre pilares; cuando falta, falta el tramo entero
        int at = y + (half ? 2 : 1);
        long id = c.ref[i(x, z)] instanceof Road r ? r.seed : seed;
        if (Math.floorMod(u, 12) == 0) { w.set(x, at, z, "stone_bricks"); w.set(x, at + 1, z, "stone_brick_slab"); }
        else if (Rand.at(id ^ 0xB7, Math.floorDiv(u, 12), off < 0 ? 0 : 1) > .16) w.set(x, at, z, "stone_brick_wall");
    }

    /** Borde del tablero: la columna toca el vacío, también en diagonal, así que el pretil no deja huecos en las curvas. */
    private boolean rim(int x, int z) { int k = i(x, z); for (int o : AROUND) { byte q = c.kind[k + o]; if (q == Cols.NONE || q == Cols.LOT || q == Cols.GREEN || q == Cols.PLAZA) return true; } return false; }

    /** ¿Pasa por aquí la línea central? */
    private boolean line(int x, int z, int aux, int o) { return c.ref[i(x, z)] instanceof Road ? (aux & Road.CENTER) != 0 : o == 0; }

    /** ¿Toca otra calzada distinta? Ahí no hay pretil. */
    private boolean merged(int x, int z) {
        Object me = c.ref[i(x, z)];
        for (int d = 0; d < 4; d++) { int q = i(x + (d == 0 ? 1 : d == 1 ? -1 : 0), z + (d == 2 ? 1 : d == 3 ? -1 : 0)); if ((c.kind[q] == Cols.BRIDGE || c.kind[q] == Cols.ROAD) && c.ref[q] != me) return true; }
        return false;
    }

    /** Sin bloques con gravedad: debajo no hay nada. */
    private BlockState solidMix(int x, int y, int z) { return B.mix("gray_concrete*7,cyan_terracotta*2,cobbled_deepslate*2,tuff").at(seed, x, y, z); }

    private static final String LINING = "stone_bricks*5,cracked_stone_bricks*2,mossy_stone_bricks,andesite*2";

    /** Una columna de túnel. La caja (suelo, paredes y dos bloques de techo) sale entera del plano de la calle y no del monte: por eso no se corta donde la ladera baja. */
    private void tunnel(int x, int z, int y, boolean half, int off, int hw, int aux, int along, double wear, double fine) {
        final int H = 7;
        int o = Math.abs(off), t = top[(z - z0) * 16 + x - x0];
        Road r = c.ref[i(x, z)] instanceof Road q ? q : null;
        int u = r != null ? along : along >> 1, deep = r != null ? r.mouth(along, 8) : 8;
        boolean face = deep < 2;
        if (r == null) for (int d = 0; d < 4; d++) { byte n = c.kind[i(x + (d == 0 ? 1 : d == 1 ? -1 : 0), z + (d == 2 ? 1 : d == 3 ? -1 : 0))]; face |= n == Cols.ROAD || n == Cols.LANE || n == Cols.MEDIAN || n == Cols.WALK || n == Cols.BRIDGE; }
        B.Mix lining = B.mix(LINING);
        int roof = y + H + 1;
        if (face) { // portada: un muro recto de lado a lado, con un bloque de pretil sobre la tierra
            roof = (r != null ? r.h2[along] >> 1 : y) + H + 3;
            clear(x, z, roof + 1, t);
        } else if (t <= roof) w.set(x, roof + 1, z, soil(w.get(x, t, z))); // donde el monte no llega, tierra sobre la bóveda
        boolean wall = o >= hw;
        for (int k = t + 1; k < y; k++) w.set(x, k, z, "stone"); // si la ladera cae por un lado, la caja se apoya en ella
        for (int k = wall ? y : y + H; k <= roof; k++) w.set(x, k, z, lining.at(seed, x, k, z));
        if (wall) return;
        w.set(x, y - 1, z, "stone");
        w.set(x, y, z, line(x, z, aux, o) && u % 8 < 4 ? B.s("yellow_terracotta") : solidMix(x, y, z));
        boolean edge = o == hw - 1; // esquina de la bóveda
        for (int k = y + 1; k < y + H; k++) w.set(x, k, z, edge && k == y + H - 1 ? lining.at(seed, x, k, z) : B.AIR);
        if (half) w.set(x, y + 1, z, "cobbled_deepslate_slab");
        if (o == 2 && u % 12 == 0 && !face) w.set(x, y + H - 1, z, fine < .3 ? "lantern[hanging=true]" : "redstone_lamp");
        // derrumbe parcial contra una de las paredes: el otro lado queda siempre libre, y las bocas también
        double heap = Noise.n2(seed ^ 0x7E, x / 6.0, z / 6.0);
        if (heap > .84 && deep == 8 && off * (Rand.at(seed ^ 0x7F, u / 48, 0) < .5 ? -1 : 1) > 1) {
            int q = 1 + (int) ((heap - .84) * 20 * o / hw + fine * .8);
            for (int k = 1; k <= q; k++) w.set(x, y + k, z, fine < .5 ? "cobblestone" : "gravel");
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
            if (!seen.add(prev)) continue;
            if (prev.big != null) BigGen.run(w, prev.big);
            if (prev.empty() || Floating.torn(plan, city, prev)) continue;
            Vox v = prev.vox();
            w.blit(v, prev.x0, prev.level - v.g, prev.z0, prev.type.equals("mill"));
        }
        if (city != null) Spill.run(w, c, city);
    }

    /** Quita la hierba que se quedó sin tierra al colocar encima edificios, restos u objetos. */
    private void rootless() {
        for (int z = z0; z < z0 + 16; z++) for (int x = x0; x < x0 + 16; x++) {
            int k = i(x, z), y = Math.floorDiv(c.h2[k], 2) + 1;
            byte q = c.kind[k];
            if (q == Cols.NONE || q == Cols.TUNNEL || q == Cols.BRIDGE || q == Cols.RAIL || q == Cols.TRESTLE || q == Cols.TUBE) continue;
            for (int h = y; h < y + 2; h++) {
                net.minecraft.world.level.block.Block p = w.get(x, h, z).getBlock();
                if (!(p instanceof net.minecraft.world.level.block.TallGrassBlock || p instanceof net.minecraft.world.level.block.FlowerBlock || p instanceof net.minecraft.world.level.block.DoublePlantBlock)) continue;
                BlockState u = w.get(x, h - 1, z);
                if (u.is(net.minecraft.tags.BlockTags.DIRT) || u.is(Blocks.FARMLAND) || u.getBlock() == p) continue;
                w.set(x, h, z, B.AIR);
                if (w.get(x, h + 1, z).getBlock() instanceof net.minecraft.world.level.block.DoublePlantBlock) w.set(x, h + 1, z, B.AIR);
            }
        }
    }

    /** Árboles en solares y patios, en una rejilla fija para que no dependan del chunk. */
    private void details() {
        if (city != null && city.pripyat) { forest(); return; }
        int S = 8;
        for (int gz = Math.floorDiv(z0 - 6, S); gz * S <= z0 + 21; gz++) for (int gx = Math.floorDiv(x0 - 6, S); gx * S <= x0 + 21; gx++) {
            Rand r = new Rand(Rand.hash(seed ^ 0x7EE, gx, gz));
            int x = gx * S + r.i(1, S - 2), z = gz * S + r.i(1, S - 2);
            if (x < c.x0 || z < c.z0 || x >= c.x0 + Cols.N || z >= c.z0 + Cols.N) continue;
            int k = i(x, z);
            boolean green = river.dry(x, z) && (c.kind[k] == Cols.GREEN || c.kind[k] == Cols.LOT && ((Lot) c.ref[k]).type.equals("green"));
            if (!green || !r.chance(Math.min(.85, .5 * theme.green + .12) * Math.min(1.3, FCConfig.GREEN.get()))) continue;
            Vox t = Homes.streetTree(r, theme);
            soft(t, x - 5, c.h2[k] / 2, z - 5);
        }
    }

    /** Bosque de Prípiat: patios y solares llenos de chopos, abedules y pinos, y brotes en las calzadas más rotas. */
    private void forest() {
        int S = 5, P = 2;
        for (int gz = Math.floorDiv(z0 - P, S); gz * S <= z0 + 15 + P; gz++) for (int gx = Math.floorDiv(x0 - P, S); gx * S <= x0 + 15 + P; gx++) {
            Rand r = new Rand(Rand.hash(seed ^ 0x7EF, gx, gz));
            int x = gx * S + r.i(S), z = gz * S + r.i(S);
            if (x < c.x0 || z < c.z0 || x >= c.x0 + Cols.N || z >= c.z0 + Cols.N) continue;
            int k = i(x, z), kind = c.kind[k];
            boolean green = kind == Cols.GREEN || kind == Cols.LOT && ((Lot) c.ref[k]).type.equals("green");
            double p = green ? .25 + .75 * Noise.fbm(seed ^ 0x3D, x * .03, z * .03) : kind == Cols.LANE && Noise.fbm(seed ^ 0xA5, x * .06, z * .06) > .66 ? .16 : 0;
            if (p == 0 || !river.dry(x, z) || !r.chance(Math.min(.8, p * FCConfig.GREEN.get()))) continue;
            soft(PripyatProps.tree(r), x - P, c.h2[k] / 2, z - P);
        }
    }

    /** Pega sin pisar nada construido, salvo el pie: el tronco o la basa sustituyen a la losa y llegan al suelo macizo. */
    private void soft(Vox v, int ox, int oy, int oz) {
        for (int x = Math.max(x0, ox); x < Math.min(x0 + 16, ox + v.sx); x++) for (int z = Math.max(z0, oz); z < Math.min(z0 + 16, oz + v.sz); z++) for (int y = 0; y < v.sy; y++) {
            BlockState s = v.get(x - ox, y, z - oz);
            if (s == null || s.isAir()) continue;
            BlockState b = w.get(x, oy + y, z);
            if (y <= 1 || b.isAir() || b.canBeReplaced()) w.set(x, oy + y, z, s);
        }
    }

    private void props() {
        if (city != null) props(city.propsAt(x0 >> 4, z0 >> 4));
        for (Road r : plan.roadsNear(x0 + 8, z0 + 8, 32)) if (r.near(x0 >> 4, z0 >> 4, 0)) props(r.props);
    }

    private void props(List<Prop> l) {
        if (l.isEmpty()) return;
        List<Rail> rails = plan.railsNear(x0 + 8, z0 + 8, 40);
        for (Prop p : l) {
            if (rails.stream().anyMatch(r -> r.on(p.x(), p.z(), p.w(), p.d()))) continue; // nada parado en un paso a nivel
            if (p.type().startsWith(com.fallencities.Vehicles.PREFIX)) { w.entity(p.x() + .5, p.y() + 1, p.z() + .5, com.fallencities.Vehicles.marker(p)); continue; }
            if (!river.dry(p.x(), p.z())) continue;
            int pad = PropArt.pad(p.type());
            if (p.x() - pad > x0 + 15 || p.x() + p.w() + pad <= x0 || p.z() - pad > z0 + 15 || p.z() + p.d() + pad <= z0) continue;
            Vox v = PropArt.make(p, theme);
            int ox = p.x() - (v.sx - p.w()) / 2, oz = p.z() - (v.sz - p.d()) / 2;
            if (p.type().equals("tree") || p.type().equals("pri_tree") || p.type().equals("lamp")) soft(v, ox, p.y(), oz);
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
            if (half) w.set(x, y + 1, z, a == Viaduct.W ? "polished_andesite" : "cobbled_deepslate_slab");
            if (a == Viaduct.W && y - g > 1) w.set(x, y + (half ? 2 : 1), z, "stone_brick_wall");
            if (a == 2 && Rand.at(seed ^ 9, x, z) < .02) w.set(x, y + 1, z, half ? "cobblestone" : "cobblestone_slab");
            else if (a < Viaduct.W && theme.green > .3 && !half && Noise.fbm(seed ^ 0x99, x * .1, z * .1) > .62) { w.set(x, y, z, "moss_block"); weeds(x, y + 1, z, 1.2); }
        }
    }

    /* ---------- subsuelo ---------- */

    private void under() {
        if (theme == null) theme = city.theme;
        SewerGen.run(w, city, seed);
        MetroGen.run(w, city);
    }
}
