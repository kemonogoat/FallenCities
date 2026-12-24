package com.fallencities.gen;

import com.fallencities.Struct;
import com.fallencities.build.B;
import com.fallencities.build.Mobs;
import com.fallencities.build.Rooms;
import com.fallencities.build.Vox;
import com.fallencities.plan.Bend;
import com.fallencities.plan.City;
import com.fallencities.plan.Crater;
import com.fallencities.plan.Metro;
import com.fallencities.plan.Stand;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.EnumSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Direction;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** Lo que hizo la bomba en un chunk de ciudad ya dibujado: vacía el cráter, lo vitrifica, derriba lo de alrededor y esparce los restos. */
public final class CraterGen {
    /** Tiempo y chunks; los leen las pruebas de src/dev. */
    public static final java.util.concurrent.atomic.LongAdder NANOS = new java.util.concurrent.atomic.LongAdder(), CHUNKS = new java.util.concurrent.atomic.LongAdder();

    private static final B.Mix
            GLAZE = B.mix("green_stained_glass*3,lime_stained_glass,tinted_glass*2,black_stained_glass*2"),
            CORE = B.mix("tuff*4,blackstone*4,basalt*2,smooth_basalt*4,magma_block,cobbled_deepslate*2"),
            BURNT = B.mix("blackstone*4,basalt*3,smooth_basalt*2,tuff*3,gravel*2,coarse_dirt*2"),
            LIP = B.mix("coarse_dirt*5,gravel*4,tuff*3,cobblestone*2,packed_mud*2,blackstone"),
            RUBBLE = B.mix("gravel*4,cobblestone*4,light_gray_concrete*3,gray_concrete*3,andesite*2,coarse_dirt*2,cracked_stone_bricks*2,bricks,tuff*2"),
            SOOT = B.mix("blackstone*3,black_concrete*2,black_terracotta*3,gray_concrete*2,basalt,coal_block"),
            FRAME = B.mix("gray_concrete*3,light_gray_concrete*3,polished_andesite,cracked_stone_bricks"),
            STEEL = B.mix("create:industrial_iron_block|iron_block*4,createdeco:industrial_iron_sheet_metal|iron_block");

    private final W w;
    private final Crater c;
    private final long seed;
    private final double[] at = new double[256];
    /** Suelo final y última altura en la que puede quedar algo de edificio. */
    private final int[] floor = new int[256], limit = new int[256], street = new int[256];
    /** Alturas entre las que pasa el metro por este chunk: ahí las paredes del cráter quedan abiertas. */
    private int tube0 = 1, tube1 = 0;
    private int high;

    private CraterGen(W w, Crater c) { this.w = w; this.c = c; seed = c.seed; }

    static void run(W w, com.fallencities.plan.WorldPlan plan, City city) {
        Crater c = Crater.of(plan, city);
        if (c == null) return;
        double dx = Math.max(0, Math.max(w.x0 - c.x, c.x - w.x0 - 15)), dz = Math.max(0, Math.max(w.z0 - c.z, c.z - w.z0 - 15)), d = Math.hypot(dx, dz) / c.R;
        if (d * .9 > Crater.FAR) return;
        long t = System.nanoTime();
        Struct old = w.struct;
        w.struct = Struct.CRATER;
        new CraterGen(w, c).all(city, d);
        w.struct = old;
        NANOS.add(System.nanoTime() - t); CHUNKS.increment();
    }

    private void all(City city, double near) {
        for (int k = w.chunk.getSectionsCount() - 1; k >= 0 && high == 0; k--) if (!w.chunk.getSection(k).hasOnlyAir()) high = w.chunk.getMinBuildHeight() + k * 16 + 15;
        double min = 99;
        for (int k = 0; k < 256; k++) {
            int x = w.x0 + (k & 15), z = w.z0 + (k >> 4);
            double t = at[k] = c.at(x, z);
            min = Math.min(min, t);
            floor[k] = (int) Math.floor(c.floor(x, z, t));
            street[k] = (int) Math.round(city.surf(x, z));
            limit[k] = t < 1 ? floor[k] : t < Crater.CUT ? Math.max(floor[k], street[k] + (int) c.left(x, z, t)) : 9999;
        }
        if (min > Crater.FAR) return;
        if (min < Crater.RAZED) CityGen.SKIP.set(CityGen.WATER | CityGen.NATURE | CityGen.UNDER | BunkerGen.DEEP);
        for (Object o : city.metroIn(w.x0 >> 4, w.z0 >> 4)) { int y = o instanceof Metro m ? m.y : o instanceof Bend b ? b.y : o instanceof Stand s ? s.m().y : 0; if (y == 0) continue; tube0 = tube1 < tube0 ? y - 1 : Math.min(tube0, y - 1); tube1 = Math.max(tube1, y + 7); }
        if (min < Crater.CUT) {
            for (int k = 0; k < 256; k++) if (limit[k] < high) clear(k);
            heights();
            drop();
            burn();
            loose();
            heights();
        }
        for (int k = 0; k < 256; k++) if (at[k] < 1.35) crust(k);
        for (int k = 0; k < 256; k++) if (at[k] >= 1) debris(k);
        if (min >= Crater.CUT) burn();
        if (near < Crater.CUT) {
            for (Crater.Frame f : c.frames()) if (Math.abs(f.x() - w.x0 - 8) < 44 && Math.abs(f.z() - w.z0 - 8) < 44) frame(f);
            litter();
        }
    }

    private static int i(int x, int z) { return (z & 15) << 4 | x & 15; }

    /* ---------- derribo ---------- */

    /** Vacía la columna por encima de su límite. Las alturas del chunk se rehacen luego de una vez. */
    private void clear(int k) {
        int x = w.x0 + (k & 15), z = w.z0 + (k >> 4), last = Integer.MIN_VALUE;
        LevelChunkSection s = null;
        for (int y = limit[k] + 1; y <= high; y++) {
            int n = w.chunk.getSectionIndex(y);
            if (n != last) { s = w.chunk.getSection(last = n); if (s.hasOnlyAir()) { y |= 15; last = Integer.MIN_VALUE; continue; } }
            BlockState b = s.getBlockState(k & 15, y & 15, k >> 4);
            if (b.isAir()) continue;
            if (w.chunk instanceof LevelChunk || b.hasBlockEntity()) w.set(x, y, z, B.AIR); else s.setBlockState(k & 15, y & 15, k >> 4, B.AIR, false);
        }
    }

    private void heights() {
        if (w.chunk instanceof LevelChunk) return;
        EnumSet<Heightmap.Types> l = EnumSet.noneOf(Heightmap.Types.class);
        for (var e : w.chunk.getHeightmaps()) l.add(e.getKey());
        if (!l.isEmpty()) Heightmap.primeHeightmaps(w.chunk, l);
    }

    /** Lo que se iba a mover o estaba colgado (vagonetas, coches por montar, cuadros) en el hueco vaciado. */
    private void drop() {
        if (!(w.chunk instanceof ProtoChunk p)) return;
        p.getEntities().removeIf(e -> {
            ListTag l = e.getList("Pos", Tag.TAG_DOUBLE);
            int x = (int) Math.floor(l.getDouble(0)), z = (int) Math.floor(l.getDouble(2));
            return l.size() == 3 && w.in(x, z) && (at[i(x, z)] < Crater.RAZED ? l.getDouble(1) > floor[i(x, z)] - 3 : l.getDouble(1) > limit[i(x, z)] - 1);
        });
    }

    /** Quita los trozos que se han quedado en el aire: todo lo que no llega al suelo ni sigue en el chunk de al lado. */
    private void loose() {
        int lo = 9999, hi = -9999;
        for (int k = 0; k < 256; k++) if (at[k] < Crater.CUT) { lo = Math.min(lo, Math.min(street[k], floor[k])); hi = Math.max(hi, Math.min(limit[k], high)); } else hi = Math.max(hi, Math.min(high, street[k] + 90));
        lo = Math.max(w.min + 1, lo - 1); hi = Math.min(w.max - 2, hi + 1);
        int n = hi - lo + 1;
        if (n < 3) return;
        java.util.BitSet solid = new java.util.BitSet(n * 256), held = new java.util.BitSet(n * 256);
        for (int y = 0; y < n; y++) {
            LevelChunkSection s = w.chunk.getSection(w.chunk.getSectionIndex(lo + y));
            if (!s.hasOnlyAir()) for (int k = 0; k < 256; k++) if (!s.getBlockState(k & 15, lo + y & 15, k >> 4).isAir()) solid.set(y << 8 | k);
        }
        int[] q = new int[Math.max(16, solid.cardinality())];
        int a = 0, b = 0;
        for (int v = solid.nextSetBit(0); v >= 0; v = solid.nextSetBit(v + 1)) {
            int k = v & 255, y = v >> 8, x = k & 15, z = k >> 4;
            // el borde del chunk solo sujeta lo que tiene pared debajo: así no quedan migas ni cornisas colgando entre dos chunks
            boolean side = (x == 0 || z == 0 || x == 15 || z == 15) && y > 0;
            for (int j = 1; j <= Math.min(y, 5) && side; j++) side = solid.get(v - j * 256);
            if (y == 0 || side) { held.set(v); q[b++] = v; }
        }
        while (a < b) {
            int v = q[a++], x = v & 15, z = v >> 4 & 15, y = v >> 8;
            for (int d = 0; d < 6; d++) {
                int m = switch (d) { case 0 -> x > 0 ? v - 1 : -1; case 1 -> x < 15 ? v + 1 : -1; case 2 -> z > 0 ? v - 16 : -1; case 3 -> z < 15 ? v + 16 : -1; case 4 -> y > 0 ? v - 256 : -1; default -> y < n - 1 ? v + 256 : -1; };
                if (m >= 0 && solid.get(m) && !held.get(m)) { held.set(m); q[b++] = m; }
            }
        }
        for (int v = solid.nextSetBit(0); v >= 0; v = solid.nextSetBit(v + 1)) if (!held.get(v) && at[v & 255] < Crater.CUT) w.set(w.x0 + (v & 15), lo + (v >> 8), w.z0 + (v >> 4 & 15), B.AIR);
    }

    /* ---------- cráter ---------- */

    private static boolean hollow(BlockState s) { return s.isAir() || !s.getFluidState().isEmpty() || !s.blocksMotion(); }

    /** Suelo y paredes: roca quemada y cristal, sin agua ni cuevas detrás; el metro cortado sí queda a la vista. */
    private void crust(int k) {
        int x = w.x0 + (k & 15), z = w.z0 + (k >> 4), y = floor[k], pool = c.pool();
        double t = at[k];
        if (t >= 1) { // borde levantado: tierra y roca expulsadas encima de lo que hubiera
            int top = ground(x, z, y);
            if (top < y && w.get(x, top, z).getBlock() instanceof SlabBlock) top--; // que no quede media altura de aire debajo
            for (int j = top + 1; j <= y; j++) w.set(x, j, z, LIP.at(seed, x, j, z));
            return;
        }
        double glass = Noise.fbm(seed ^ 1, x / 6., z / 6.), hot = Noise.fbm(seed ^ 2, x / 5., z / 5.);
        boolean wet = y <= pool;
        for (int j = y; j > y - 5 && j > w.min + 1; j--) {
            BlockState b = w.get(x, j, z);
            boolean open = hollow(b), tube = j >= tube0 && j <= tube1;
            if (tube && b.isAir() && !wet) continue; // túnel cortado
            if (j < y - 1 && !open && !(b.getBlock() instanceof FallingBlock)) continue;
            w.set(x, j, z, j < y - 1 ? B.s("tuff") : (t < .72 ? CORE : BURNT).at(seed, x, j, z));
        }
        // cristal de arena y hormigón fundidos, y brasas que no se apagan
        if (!hollow(w.get(x, y, z))) {
            if (hot > .74 && t < .8) w.set(x, y, z, "magma_block");
            else if (glass > .6 - .12 * (1 - t) && Rand.at(seed ^ 3, x, z) < .8) { w.set(x, y, z, GLAZE.at(seed, x, y, z)); if (glass > .74 && !wet && Rand.at(seed ^ 4, x, z) < .3) w.set(x, y + 1, z, GLAZE.at(seed ^ 4, x, y, z)); }
        }
        if (!wet) return;
        for (int j = y + 1; j <= pool; j++) w.set(x, j, z, "water");
        double a = Rand.at(seed ^ 5, x, z);
        w.set(x, y, z, a < .5 ? "mud" : a < .75 ? "clay" : a < .8 ? "verdant_froglight" : "green_stained_glass");
    }

    /** Lo más alto firme en esa columna, mirando desde poco por encima de y hasta la calle. */
    private int ground(int x, int z, int y) { int j = Math.max(y, limit[i(x, z)]), end = Math.min(street[i(x, z)], floor[i(x, z)]) - 6; while (j > end && hollow(w.get(x, j, z))) j--; return j; }

    /** Escombro sobre la calle y al pie de lo que sigue en pie. */
    private void debris(int k) {
        double t = at[k];
        if (t > 2.6) return;
        int x = w.x0 + (k & 15), z = w.z0 + (k >> 4), s = street[k];
        double n = Noise.fbm(seed ^ 6, x / 5.5, z / 5.5) + (Rand.at(seed ^ 7, x, z) - .5) * .06, less = (t - 1) / 1.6;
        int heap = (int) ((n - .46 - less * .22) * 12);
        int y = ground(x, z, Math.max(floor[k], s + 1));
        if (y > s + 9 || y < s - 3 || limit[k] - s > 14 && y != s && y != s + 1) return;
        BlockState b = w.get(x, y, z);
        if (heap > 0 && b.getBlock() instanceof SlabBlock) w.set(x, y, z, RUBBLE.at(seed, x, y, z)); // que no quede media altura de aire debajo
        for (int j = 1; j <= heap; j++) { BlockState o = w.get(x, y + j, z); if (!o.isAir() && !o.canBeReplaced()) break; w.set(x, y + j, z, RUBBLE.at(seed, x, y + j, z)); }
        if (heap > 0) { if (heap > 2 && Rand.at(seed ^ 8, x, z) < .08 && w.get(x, y + heap + 1, z).isAir()) w.set(x, y + heap + 1, z, "createdeco:industrial_iron_support|iron_bars"); return; }
        if (b.is(BlockTags.DIRT) || b.is(BlockTags.SAND)) { w.set(x, y, z, Rand.at(seed ^ 9, x, z) < .7 ? "coarse_dirt" : "gravel"); if (w.get(x, y + 1, z).canBeReplaced()) w.set(x, y + 1, z, B.AIR); }
        else if (Noise.fbm(seed ^ 10, x / 8., z / 8.) > .4 + less * .3 && !b.hasBlockEntity() && Block.isFull(b)) w.set(x, y, z, SOOT.at(seed, x, y, z));
    }

    /* ---------- quemado ---------- */

    /** Clase de bloque para el fuego: 0 ni caso, 1 cristal, 2 hojas, 3 bloque entero que se tizna. */
    private static final Map<BlockState, Byte> KIND = new ConcurrentHashMap<>();

    private static byte kind(BlockState s) {
        return KIND.computeIfAbsent(s, b -> {
            String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
            if (b.is(BlockTags.LEAVES) || id.contains("vine")) return (byte) 2;
            if (id.contains("glass") || id.contains("window")) return (byte) 1;
            return (byte) (!b.hasBlockEntity() && Block.isFull(b) && !b.is(BlockTags.DIRT) ? 3 : 0);
        });
    }

    /** Ventanas reventadas, árboles sin hojas y fachadas negras por el lado que mira a la bomba. */
    private void burn() {
        int dx = c.x - w.x0 - 8, dz = c.z - w.z0 - 8, sx = Integer.signum(dx), sz = Integer.signum(dz);
        boolean ax = Math.abs(dx) > Math.abs(dz) * .4, az = Math.abs(dz) > Math.abs(dx) * .4;
        for (int k = 0; k < 256; k++) {
            double t = at[k];
            if (t < 1.02 || t > Crater.FAR) continue;
            int x = w.x0 + (k & 15), z = w.z0 + (k >> 4), top = Math.min(high, limit[k]), last = Integer.MIN_VALUE;
            double glass = 1.25 - Math.max(0, t - 2) / 1.7 * 1.25, soot = .75 - (t - 1) / 2.1;
            LevelChunkSection s = null;
            for (int y = street[k]; y <= top; y++) {
                int n = w.chunk.getSectionIndex(y);
                if (n != last) { s = w.chunk.getSection(last = n); if (s.hasOnlyAir()) { y |= 15; last = Integer.MIN_VALUE; continue; } }
                BlockState b = s.getBlockState(k & 15, y & 15, k >> 4);
                if (b.isAir()) continue;
                byte q = kind(b);
                if (q == 1) { if (Rand.at(seed ^ 11, x >> 1, y >> 1, z >> 1) * .6 + Rand.at(seed ^ 12, x, y, z) * .4 < glass) w.set(x, y, z, B.AIR); }
                else if (q == 2) { if (t < 2.9 || Rand.at(seed ^ 12, x, y, z) < (Crater.FAR - t) * 1.2) w.set(x, y, z, B.AIR); }
                else if (q == 3 && soot > 0 && (ax && open(x + sx, y, z) || az && open(x, y, z + sz)) && Noise.n3(seed ^ 13, x / 4., y / 6., z / 4.) * .7 + Rand.at(seed ^ 14, x, y, z) * .3 < soot) w.set(x, y, z, SOOT.at(seed, x, y, z));
            }
        }
    }

    private boolean open(int x, int y, int z) { return w.in(x, z) && w.get(x, y, z).isAir(); }

    /* ---------- restos ---------- */

    /** Pilares y forjados de un edificio pelado por la onda, torcido en dirección contraria al centro. */
    private void frame(Crater.Frame f) {
        double d = Math.hypot(f.x() - c.x, f.z() - c.z), ux = (f.x() - c.x) / d, uz = (f.z() - c.z) / d;
        int half = f.w() / 2, y0 = (int) Math.floor(c.floor(f.x(), f.z(), c.at(f.x(), f.z()))) - 2, h = f.floors() * 5 + 2;
        for (int y = 0, lx = 0, lz = 0; y <= h; y++) {
            // se vence más cuanto más arriba
            double bend = f.lean() * Math.max(0, y - 2) * (.6 + .4 * y / h);
            int ox = f.x() + (int) Math.round(ux * bend), oz = f.z() + (int) Math.round(uz * bend);
            boolean slab = y > 2 && (y - 2) % 5 == 0;
            for (int i = -half; i <= half; i++) for (int j = -half; j <= half; j++) {
                int x = ox + i, z = oz + j;
                if (!w.in(x, z)) continue;
                boolean post = (i + half) % 4 == 0 && (j + half) % 4 == 0, beam = (i + half) % 4 == 0 || (j + half) % 4 == 0;
                // el pilar más cercano manda: donde se partió no queda nada encima
                double gone = Noise.n2(f.seed() + y, i / 2.5 + 40, j / 2.5 + 40) + (double) y / h * .3, own = Noise.n2(f.seed(), (i + half + 2) / 4 * 3.7, (j + half + 2) / 4 * 3.7);
                if (y > h * (.45 + own * .8)) continue;
                if (post) {
                    w.set(x, y0 + y, z, STEEL.at(seed, x, y, z));
                    // donde se tuerce, el pilar se apoya en su tramo de abajo
                    int px = x - ox + lx, pz = z - oz + lz;
                    if (y > 0 && w.in(px, pz)) w.set(px, y0 + y, pz, STEEL.at(seed, px, y, pz));
                    if (y > 0 && w.in(px, z)) w.set(px, y0 + y, z, STEEL.at(seed, px, y, z));
                }
                else if (slab && beam) w.set(x, y0 + y, z, STEEL.at(seed, x, y, z));
                else if (slab && gone < .56) w.set(x, y0 + y, z, FRAME.at(seed, x, y, z));
            }
            lx = ox; lz = oz;
        }
    }

    /** Vigas tiradas a lo largo de la onda, hogueras apagadas, nidos de infectados y algún barril. */
    private void litter() {
        Rand r = new Rand(seed ^ 0x117);
        for (int n = 0; n < 46; n++) {
            double a = r.d(0, Math.PI * 2), d = c.R * r.d(1.08, 2.3), ux = Math.cos(a), uz = Math.sin(a);
            int len = r.i(6, 15);
            for (int k = 0; k < len; k++) { int x = (int) Math.round(c.x + ux * (d + k)), z = (int) Math.round(c.z + uz * (d + k)); if (w.in(x, z)) put(x, z, STEEL.at(seed, x, 0, z), k < len / 3 ? 0 : 1); }
        }
        for (int n = 0; n < 70; n++) {
            double a = r.d(0, Math.PI * 2), d = c.R * r.d(.35, 2.4);
            int x = (int) (c.x + Math.cos(a) * d), z = (int) (c.z + Math.sin(a) * d);
            if (w.in(x, z)) put(x, z, B.s(n % 3 == 0 ? "campfire[lit=false]" : n % 3 == 1 ? "coal_block" : "soul_campfire[lit=false]"), 1);
        }
        for (int n = 0; n < 16; n++) {
            double a = r.d(0, Math.PI * 2), d = c.R * (n < 7 ? r.d(.3, .8) : r.d(1.1, 2.2));
            int x = (int) (c.x + Math.cos(a) * d), z = (int) (c.z + Math.sin(a) * d);
            Rand own = r.fork(n);
            if (!w.in(x, z) || !w.in(x + 1, z)) continue; // el barril va en el mismo chunk
            Vox v = new Vox(2, 2, 1, 0);
            Rooms m = new Rooms(v, own);
            m.spawner(0, 1, 0, own.chance(.6) ? Mobs.Kind.INFECTED_LAB : Mobs.Kind.WALKERS);
            m.loot(1, 1, 0, own.pick("nuclear", "military", "survivor"), Direction.UP);
            for (int i = 0; i < 2; i++) { int y = ground(x + i, z, floor[i(x + i, z)] + 6); if (w.get(x + i, y + 1, z).getFluidState().isEmpty()) w.set(x + i, y + 1, z, v.get(i, 1, 0), v.tagAt(i, 1, 0)); }
        }
    }

    /** Deja algo sobre el suelo, si hay sitio. */
    private void put(int x, int z, BlockState s, int up) {
        int k = i(x, z), y = ground(x, z, Math.max(floor[k], street[k] + 1) + (at[k] > 1 ? 6 : 1));
        if (at[k] > Crater.RAZED && y > street[k] + 4 || !w.get(x, y + 1, z).isAir()) return;
        w.set(x, y + up, z, s);
    }

    private static final class Block {
        static boolean isFull(BlockState b) { return b.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO); }
    }
}
