package com.fallencities.gen;

import com.fallencities.Struct;
import com.fallencities.build.B;
import com.fallencities.build.Mobs;
import com.fallencities.build.Rooms;
import com.fallencities.build.Vox;
import com.fallencities.plan.City;
import com.fallencities.plan.Lot;
import com.fallencities.plan.Prop;
import com.fallencities.plan.Rift;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.Arrays;
import java.util.BitSet;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** La grieta de {@link Rift} en un chunk de ciudad ya dibujado: hunde los bordes, corta calles, edificios y subsuelo, sella la roca y pone los pasos, la lava y los restos. */
public final class RiftGen {
    /** Tiempo y chunks; los leen las pruebas de src/dev. */
    public static final java.util.concurrent.atomic.LongAdder NANOS = new java.util.concurrent.atomic.LongAdder(), CHUNKS = new java.util.concurrent.atomic.LongAdder();

    private static final B.Mix
            SOIL = B.mix("coarse_dirt*4,packed_mud*2,rooted_dirt,cobblestone,tuff"),
            HOT = B.mix("basalt*3,smooth_basalt*4,blackstone*4,magma_block*2"),
            WARM = B.mix("smooth_basalt*3,blackstone*3,basalt*2,tuff*2,cobbled_deepslate"),
            DARK = B.mix("blackstone*4,black_terracotta,basalt*2,smooth_basalt*2,cobbled_deepslate"),
            BLACK = B.mix("blackstone*4,obsidian*2,black_concrete*3,gilded_blackstone|blackstone"),
            BED = B.mix("tuff*3,cobbled_deepslate*3,cobblestone*3,packed_mud,andesite*2"),
            RUBBLE = B.mix("cobblestone*4,light_gray_concrete*3,gray_concrete*3,andesite*2,coarse_dirt*2,cracked_stone_bricks*2,bricks,tuff*2"),
            CONCRETE = B.mix("light_gray_concrete*5,gray_concrete*3,smooth_stone*2,andesite*2,cracked_stone_bricks"),
            STEEL = B.mix("create:industrial_iron_block|iron_block*4,createdeco:industrial_iron_sheet_metal|iron_block");
    /** Capas de roca, de la calle hacia abajo. */
    private static final String[] HIGH = {"stone*5,andesite", "andesite*5,stone", "tuff*5,stone", "stone*4,cobblestone", "tuff*3,granite,stone*2", "stone*5,tuff", "andesite*3,diorite,stone*2", "dripstone_block*4,packed_mud", "stone*4,andesite*2", "brown_terracotta*4,granite"},
            LOW = {"deepslate*5,cobbled_deepslate", "tuff*4,deepslate*2", "deepslate*4,smooth_basalt", "cobbled_deepslate*4,deepslate", "smooth_basalt*4,deepslate", "deepslate*5,tuff", "blackstone*3,deepslate*2"};
    private static final BlockState LAVA = Blocks.LAVA.defaultBlockState(), FALL = LAVA.setValue(LiquidBlock.LEVEL, 8);
    private static final int NEVER = Integer.MAX_VALUE;

    private final W w;
    private final Rift c;
    private final City city;
    private final long seed;
    private final List<Rift.Seg> segs;
    private final Rift.Col[] col = new Rift.Col[256];
    /** Cota de la calle, la misma ya hundida, fondo de la grieta y capa más baja del puente de roca (NEVER si no lo hay). */
    private final int[] street = new int[256], ground = new int[256], floor = new int[256], arch = new int[256];
    private int high;

    private RiftGen(W w, Rift c, List<Rift.Seg> l) { this.w = w; this.c = c; city = c.city; seed = c.seed; segs = l; }

    /** city puede ser null. */
    static void run(W w, WorldPlan p, City city) {
        Rift c = Rift.of(p, city);
        if (c == null) return;
        List<Rift.Seg> l = c.near(w.x0 + 7.5, w.z0 + 7.5, 12 + Rift.FAR + 8);
        boolean lean = c.leans.stream().anyMatch(o -> near(o.lot(), w));
        if (l.isEmpty() && !lean) return;
        long t = System.nanoTime();
        Struct old = w.struct;
        w.struct = Struct.RIFT;
        new RiftGen(w, c, l).all();
        w.struct = old;
        NANOS.add(System.nanoTime() - t); CHUNKS.increment();
    }

    /** Lo que puede ocupar un edificio vencido. */
    private static boolean near(Lot o, W w) { return o.x0 - 30 < w.x0 + 16 && o.x1 + 30 > w.x0 && o.z0 - 30 < w.z0 + 16 && o.z1 + 30 > w.z0; }

    private void all() {
        for (int k = w.chunk.getSectionsCount() - 1; k >= 0 && high == 0; k--) if (!w.chunk.getSection(k).hasOnlyAir()) high = w.chunk.getMinBuildHeight() + k * 16 + 15;
        double min = 999;
        for (int k = 0; k < 256; k++) {
            int x = x(k), z = z(k);
            Rift.Col q = col[k] = new Rift.Col();
            c.col(segs, x, z, q);
            min = Math.min(min, q.e);
            street[k] = (int) Math.round(city.surf(x, z)); arch[k] = NEVER;
        }
        if (min < Rift.FAR) CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER | CityGen.NATURE | CityGen.UNDER | BunkerGen.DEEP);
        for (Rift.Lean o : c.leans) if (near(o.lot(), w)) strip(o.lot());
        for (int k = 0; k < 256; k++) { int d = own(x(k), z(k)) ? 0 : c.drop(col[k], x(k), z(k)); ground[k] = street[k] - d; }
        if (min < Rift.RIM) {
            drop();
            for (int k = 0; k < 256; k++) if (street[k] > ground[k]) sink(k);
            for (Rift.Pass p : c.passes) if (p.way() == Rift.Way.STREET) neck(p);
            for (int k = 0; k < 256; k++) if (col[k].e < 8) carve(k);
            sweep();
            loose();
            for (int k = 0; k < 256; k++) if (col[k].e < Rift.RIM + 2) tidy(k);
            for (int k = 0; k < 256; k++) rim(k);
            if (c.lava) for (int k = 0; k < 256; k++) if (col[k].e < 0 && floor[k] < c.level) pillar(k);
            broken();
        }
        for (Rift.Lean o : c.leans) if (near(o.lot(), w)) lean(o);
        for (Rift.Pass p : c.passes) if (Math.abs(p.x() - w.x0 - 8) < 80 && Math.abs(p.z() - w.z0 - 8) < 80) pass(p);
        heights();
    }

    private int x(int k) { return w.x0 + (k & 15); }

    private int z(int k) { return w.z0 + (k >> 4); }

    private static int i(int x, int z) { return (z & 15) << 4 | x & 15; }

    /** ¿Es de un edificio vencido? Su parcela no se hunde. */
    private boolean own(int x, int z) { for (Rift.Lean o : c.leans) if (x >= o.lot().x0 - 1 && x <= o.lot().x1 + 1 && z >= o.lot().z0 - 1 && z <= o.lot().z1 + 1) return true; return false; }

    /** Escribe en la propia sección, sin repasar las alturas del chunk: eso se hace al final, de una vez. */
    private void put(int x, int y, int z, BlockState s) {
        if (y < w.min || y >= w.max) return;
        LevelChunkSection q = w.chunk.getSection(w.chunk.getSectionIndex(y));
        if (y > w.min && (w.chunk instanceof LevelChunk || q.getBlockState(x & 15, y & 15, z & 15).hasBlockEntity())) w.set(x, y, z, s);
        else if (y == w.min && s.isAir()) w.pierce(x, z);
        else q.setBlockState(x & 15, y & 15, z & 15, s, false);
    }

    private void heights() {
        if (w.chunk instanceof LevelChunk) return;
        EnumSet<Heightmap.Types> l = EnumSet.noneOf(Heightmap.Types.class);
        for (var e : w.chunk.getHeightmaps()) l.add(e.getKey());
        if (!l.isEmpty()) Heightmap.primeHeightmaps(w.chunk, l);
    }

    /* ---------- calle hundida ---------- */

    /** Vagonetas, cuadros, pegamento y coches por montar de lo que se corta o se hunde. */
    private void drop() {
        if (!(w.chunk instanceof ProtoChunk p)) return;
        List<Prop> cars = city.propsAt(w.x0 >> 4, w.z0 >> 4).stream().filter(q -> q.type().startsWith(com.fallencities.Vehicles.PREFIX) && w.in(q.x(), q.z()) && c.hits(q.x(), q.z(), q.x() + q.w(), q.z() + q.d(), Rift.RIM)).toList();
        p.getEntities().removeIf(e -> {
            ListTag l = e.getList("Pos", Tag.TAG_DOUBLE);
            if (l.size() != 3) return false;
            int x = (int) Math.floor(l.getDouble(0)), z = (int) Math.floor(l.getDouble(2));
            if (!w.in(x, z)) return false;
            for (Prop q : cars) if (q.x() == x && q.z() == z && e.getString("id").equals("minecraft:marker")) return true;
            int k = i(x, z);
            return col[k].e < 4 || street[k] > ground[k] && l.getDouble(1) > ground[k] - 6;
        });
    }

    /** Baja la columna entera, con lo que tenga encima. Donde la losa se inclina, cada peldaño se une al de arriba. */
    private void sink(int k) {
        int x = x(k), z = z(k), d = street[k] - ground[k], less = d;
        for (int q = 0; q < 4; q++) { int a = (k & 15) + (q == 0 ? 1 : q == 1 ? -1 : 0), b = (k >> 4) + (q == 2 ? 1 : q == 3 ? -1 : 0); if (a >= 0 && b >= 0 && a < 16 && b < 16) less = Math.min(less, street[b << 4 | a] - ground[b << 4 | a]); }
        boolean step = less == d - 1;
        for (int y = ground[k] - 5; y <= high; y++) {
            BlockState s = w.get(x, y + d, z), was = w.get(x, y, z);
            if (step && s.isAir()) { BlockState u = w.get(x, y + d - 1, z); if (full(u) && !u.is(BlockTags.LEAVES)) s = u; }
            if (s == was && !s.hasBlockEntity() || s.isAir() && was.isAir()) continue;
            if (!s.hasBlockEntity()) { put(x, y, z, s); continue; }
            BlockPos at = new BlockPos(x, y + d, z);
            CompoundTag t = w.chunk.getBlockEntityNbt(at);
            if (t == null && w.chunk.getBlockEntity(at) != null) t = w.chunk.getBlockEntity(at).saveWithFullMetadata(w.level.registryAccess());
            w.set(x, y, z, s, t);
        }
    }

    /* ---------- corte ---------- */

    /** Tramo de calle que sigue en pie sobre un arco de roca. */
    private void neck(Rift.Pass p) {
        for (int k = 0; k < 256; k++) {
            int u = p.u(x(k), z(k)), v = Math.abs(p.v(x(k), z(k)));
            double half = 3.4 + (Noise.n2(seed ^ 30, x(k) / 4., z(k) / 4.) - .3) * 3;
            if (v > half + 5 || u < -p.a() - 3 || u > p.b() + 3) continue;
            double t = u < 0 ? u / (double) p.a() : u / (double) p.b(), under = 7 + 11 * t * t + (Noise.n2(seed ^ 31, x(k) / 3., z(k) / 3.) - .5) * 4;
            // por debajo se ensancha un poco: así no queda una losa recortada
            if (v <= half) arch[k] = (int) (ground[k] - under); 
        }
    }

    private static boolean hollow(BlockState s) { return s.isAir() || !s.getFluidState().isEmpty() || !s.blocksMotion(); }

    private static final Map<BlockState, Byte> KIND = new ConcurrentHashMap<>();

    /** 1 terreno natural, 2 bloque entero de obra, 0 lo demás. */
    private static byte kind(BlockState s) {
        return KIND.computeIfAbsent(s, b -> {
            String id = B.key(b);
            if (b.is(BlockTags.BASE_STONE_OVERWORLD) || b.is(BlockTags.DIRT) || b.is(BlockTags.SAND) || b.is(BlockTags.TERRACOTTA) || id.endsWith("_ore") || id.startsWith("raw_") || id.startsWith("infested") || List.of("gravel", "clay", "sandstone", "red_sandstone", "calcite", "dripstone_block", "smooth_basalt", "amethyst_block", "moss_block", "cobbled_deepslate", "snow_block", "ice", "packed_ice").contains(id)) return (byte) 1;
            return (byte) (b.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? 2 : 0);
        });
    }

    private static boolean full(BlockState s) { return !s.hasBlockEntity() && s.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO); }

    /** Vacía la columna y deja a la vista roca firme: detrás no hay agua, lava ajena ni nada que se caiga. */
    private void carve(int k) {
        Rift.Col q = col[k];
        int x = x(k), z = z(k), g = ground[k], top = g - 3;
        double depth = c.depth(q), tilt = c.strata(x, z), size = Math.min(1, q.half / 10);
        boolean open = depth > 1e5;
        double rough = (Noise.n2(seed ^ 12, x / 5., z / 5.) - .5) * 4;
        int bed = open ? w.min - 9 : c.lava && depth >= c.g - c.level + 4 ? c.level - 4 + (int) Math.round(rough * .7) : (int) Math.round(Math.max(g - depth, c.lava ? c.level - 4 : w.min + 8) + rough);
        floor[k] = bed;
        double over = Math.max(0, Math.min(4, (Noise.n2(seed ^ 13, x / 9., z / 9.) - .42) * 11)) * size, shelf = 0;
        int last = NEVER;
        for (int y = high; y >= Math.max(w.min, bed - 3); y--) {
            double f;
            if (y > g + 1) { // edificios: cada planta se rompe por un sitio
                int b = Math.floorDiv(y - g, 4) + 5000;
                if (b != last) { last = b; shelf = storey(q, b, x, z); }
                f = q.e + shelf;
            } else if (y >= top) f = q.e + over; // la calzada vuela sobre el hueco
            else {
                int b = (int) Math.floor((y + tilt) / 6);
                if (b != last) { last = b; shelf = c.shelf(q, b, x, z); }
                f = q.e + c.narrow(q, depth, g - y) + shelf;
                if (!open) f = Math.max(f, bed - y + .5);
            }
            boolean bridge = y <= g + 1 && y >= arch[k];
            if (f >= 4 && q.e > 5 && !bridge) continue;
            BlockState s = w.get(x, y, z);
            if (f >= 4 && !bridge && (y > g - 2 || s.getFluidState().isEmpty() && !(s.isAir() && c.lava && y <= c.level + 2))) continue; // donde se juntan dos ramas la pared salta más de lo que se sella
            if (f < 0 && !bridge) {
                boolean lake = c.lava && y <= c.level;
                if (lake || !s.isAir()) put(x, y, z, lake ? LAVA : B.AIR);
                continue;
            }
            boolean wet = !s.getFluidState().isEmpty();
            if (y > g - 2) { if (wet) put(x, y, z, s.getBlock() instanceof LiquidBlock || !s.hasProperty(BlockStateProperties.WATERLOGGED) ? B.AIR : s.setValue(BlockStateProperties.WATERLOGGED, false)); continue; }
            if (s.isAir() ? bridge || c.lava && y <= c.level + 2 || y <= bed : wet || kind(s) == 1 || s.getBlock() instanceof FallingBlock) put(x, y, z, rock(x, y, z, g, y > bed ? NEVER : bed, tilt));
        }
        // bajo el fondo de una rama puede pasar la pared de la grieta grande: que tampoco suelte agua
        if (q.e < 6) for (int y = Math.max(w.min, bed - 3) - 1, lo = c.lava ? c.level - 6 : w.min; y > lo; y--) if (!w.get(x, y, z).getFluidState().isEmpty()) put(x, y, z, rock(x, y, z, g, NEVER, tilt));
    }

    /** Lo que se aparta del borde el corte de esa planta: cuanto más arriba, más abierto. */
    private double storey(Rift.Col q, int b, int x, int z) { return ((Noise.n2(seed ^ 14 + b * 17L, x / 6., z / 6.) - .4) * 5 - Math.min(4, (b - 5000) * .2)) * Math.min(1, q.half / 10); }

    /** Lo que queda en el aire de un edificio cortado, mirado entero: un chunk solo no puede saberlo. */
    private BitSet scraps(Lot l) {
        Vox v = l.vox();
        int sx = v.sx, sz = v.sz, n = sx * sz, h = v.sy - v.g - 1, a = 0, b = 0;
        if (h < 1) return new BitSet();
        BitSet solid = new BitSet(n * h);
        List<Rift.Seg> near = c.near(l.x0 + sx / 2., l.z0 + sz / 2., Math.hypot(sx, sz) / 2 + 20);
        Rift.Col q = new Rift.Col();
        for (int z = 0; z < sz; z++) for (int x = 0; x < sx; x++) {
            int wx = l.x0 + x, wz = l.z0 + z, street = (int) Math.round(city.surf(wx, wz)), last = NEVER;
            c.col(near, wx, wz, q);
            double shelf = 0;
            for (int y = 0; y < h; y++) {
                int up = l.level + 1 + y - street, k = Math.floorDiv(up, 4) + 5000;
                if (up > 1 && k != last) { last = k; shelf = storey(q, k, wx, wz); }
                if (q.e + (up > 1 ? shelf : 0) < 0) continue;
                BlockState s = v.get(x, v.g + 1 + y, z);
                if (s != null && !s.isAir() && !(s.getBlock() instanceof LiquidBlock)) solid.set(y * n + z * sx + x);
            }
        }
        BitSet loose = (BitSet) solid.clone();
        int[] list = new int[Math.max(1, solid.cardinality())];
        for (int i = loose.nextSetBit(0); i >= 0 && i < n; i = loose.nextSetBit(i + 1)) list[b++] = i;
        loose.clear(0, n);
        while (a < b) {
            int i = list[a++], x = i % n % sx, z = i % n / sx;
            for (int d = 0; d < 6; d++) {
                int m = switch (d) { case 0 -> x > 0 ? i - 1 : -1; case 1 -> x < sx - 1 ? i + 1 : -1; case 2 -> z > 0 ? i - sx : -1; case 3 -> z < sz - 1 ? i + sx : -1; case 4 -> i - n; default -> i + n; };
                if (m >= 0 && loose.get(m)) { loose.clear(m); list[b++] = m; }
            }
        }
        return loose;
    }

    private void sweep() {
        for (Lot l : city.lots) {
            if (l.empty() || l.x1 < w.x0 || l.x0 > w.x0 + 15 || l.z1 < w.z0 || l.z0 > w.z0 + 15 || own(l.x0, l.z0) || !c.hits(l.x0, l.z0, l.x1, l.z1, 5)) continue;
            BitSet s = c.scraps.computeIfAbsent(l, this::scraps);
            if (s.isEmpty()) continue;
            Vox v = l.vox();
            int n = v.sx * v.sz;
            for (int i = s.nextSetBit(0); i >= 0; i = s.nextSetBit(i + 1)) {
                int x = l.x0 + i % n % v.sx, z = l.z0 + i % n / v.sx;
                if (w.in(x, z)) put(x, l.level + 1 + i / n - street[i(x, z)] + ground[i(x, z)], z, B.AIR);
            }
        }
    }

    /** Roca de la pared a esa altura: estratos inclinados, más oscuros hacia el fondo o quemados junto a la lava. */
    private BlockState rock(int x, int y, int z, int g, int bed, double tilt) {
        double n = Rand.at(seed ^ 15, x, y, z);
        if (c.lava && y < c.level + 7 + n * 9) return (y < c.level + 3 + n * 3 ? HOT : WARM).at(seed, x, y, z);
        if (bed != NEVER) return BED.at(seed, x, y, z);
        if (y > g - 5 - n * 3) return SOIL.at(seed, x, y, z);
        if (!c.lava) { double t = (g - y) / (double) (g - w.min) + (n - .5) * .16; if (t > .84) return BLACK.at(seed, x, y, z); if (t > .62) return DARK.at(seed, x, y, z); }
        int b = (int) Math.floor((y + tilt) / 2.6);
        String[] l = y + (n - .5) * 8 < 6 ? LOW : HIGH;
        return B.mix(l[(int) (Rand.at(seed ^ 16, b, 0) * l.length)]).at(seed, x, y, z);
    }

    /** Quita lo que se ha quedado en el aire: todo lo que no llega al suelo ni sigue en el chunk de al lado. */
    private void loose() {
        int lo = NEVER, hi = high;
        for (int k = 0; k < 256; k++) lo = Math.min(lo, col[k].e < 8 ? Math.max(w.min, floor[k] - 2) : ground[k] - 6);
        int n = hi - lo + 1;
        if (n < 3) return;
        BitSet solid = new BitSet(n * 256), held = new BitSet(n * 256);
        for (int y = 0; y < n; y++) {
            LevelChunkSection s = w.chunk.getSection(w.chunk.getSectionIndex(lo + y));
            if (s.hasOnlyAir()) continue;
            for (int k = 0; k < 256; k++) { BlockState b = s.getBlockState(k & 15, lo + y & 15, k >> 4); if (!b.isAir() && !(b.getBlock() instanceof LiquidBlock)) solid.set(y << 8 | k); }
        }
        int[] q = new int[Math.max(16, solid.cardinality())];
        int a = 0, b = 0;
        Rift.Col[] beside = new Rift.Col[256];
        for (int v = solid.nextSetBit(0); v >= 0; v = solid.nextSetBit(v + 1)) {
            int k = v & 255, y = v >> 8, x = k & 15, z = k >> 4;
            // el borde del chunk solo sujeta lo que tiene pared debajo: así no quedan migas ni cornisas colgando entre dos chunks
            boolean side = (x == 0 || z == 0 || x == 15 || z == 15) && y > 0;
            for (int j = 1; j <= Math.min(y, 5) && side; j++) side = solid.get(v - j * 256);
            if (side && lo + y < ground[k] - 3 && col[k].e < 8) { // bajo la calle se sabe si la pared sigue al otro lado
                int nx = x(k) + (x == 0 ? -1 : x == 15 ? 1 : 0), nz = z(k) + (x == 0 || x == 15 ? 0 : z == 0 ? -1 : 1);
                if (beside[k] == null) c.col(segs, nx, nz, beside[k] = new Rift.Col());
                side = wall(beside[k], nx, lo + y, nz) > 1;
            }
            if (y == 0 || side) { held.set(v); q[b++] = v; }
        }
        while (a < b) {
            int v = q[a++], x = v & 15, z = v >> 4 & 15, y = v >> 8;
            for (int d = 0; d < 6; d++) {
                int m = switch (d) { case 0 -> x > 0 ? v - 1 : -1; case 1 -> x < 15 ? v + 1 : -1; case 2 -> z > 0 ? v - 16 : -1; case 3 -> z < 15 ? v + 16 : -1; case 4 -> y > 0 ? v - 256 : -1; default -> y < n - 1 ? v + 256 : -1; };
                if (m >= 0 && solid.get(m) && !held.get(m)) { held.set(m); q[b++] = m; }
            }
        }
        for (int v = solid.nextSetBit(0); v >= 0; v = solid.nextSetBit(v + 1)) if (!held.get(v) && col[v & 255].e < Rift.RIM + 2 && !(c.lava && lo + (v >> 8) <= c.level + 2)) put(x(v & 255), lo + (v >> 8), z(v & 255), B.AIR); // junto a la lava es lo que la contiene
    }

    /** Lo que se caería al tocarlo: arena sin suelo, plantas, nieve, puertas a medias, vías y lo que colgaba de una pared que ya no está. */
    private void tidy(int k) {
        int x = x(k), z = z(k);
        boolean inner = (x & 15) > 0 && (x & 15) < 15 && (z & 15) > 0 && (z & 15) < 15; // ahí se ve todo lo que sujeta al bloque
        int hang = 0;
        for (int y = c.lava ? Math.max(w.min + 1, floor[k]) : w.min + 1; y <= high; y++) {
            BlockState s = w.get(x, y, z);
            if (!c.lava && s.getBlock() instanceof LiquidBlock || s.getBlock() == Blocks.WATER) { // no puede empezar a caer
                boolean run = w.get(x, y - 1, z).isAir();
                for (Direction d : Direction.Plane.HORIZONTAL) run |= w.in(x + d.getStepX(), z + d.getStepZ()) && w.get(x + d.getStepX(), y, z + d.getStepZ()).isAir();
                if (run) put(x, y, z, B.s("packed_mud"));
                continue;
            }
            if (s.isAir() || s.getBlock() instanceof LiquidBlock || full(s) && !(s.getBlock() instanceof FallingBlock)) continue;
            Block b = s.getBlock();
            BlockState u = w.get(x, y - 1, z);
            if (b instanceof FallingBlock) { if (hollow(u)) put(x, y, z, B.s(s.is(BlockTags.SAND) ? "sandstone" : B.key(s).contains("concrete") ? "gray_concrete" : "coarse_dirt")); continue; }
            boolean gone = false;
            if (b instanceof VineBlock || b instanceof CaveVinesBlock || b instanceof CaveVinesPlantBlock || b instanceof HangingRootsBlock || b instanceof PointedDripstoneBlock) { hang = y; continue; } // cuelgan: se miran de arriba abajo
            if (b instanceof DoorBlock || b instanceof DoublePlantBlock) { boolean up = s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER; gone = up ? u.getBlock() != b : u.isAir() || w.get(x, y + 1, z).getBlock() != b; }
            else if (b instanceof LanternBlock && s.getValue(LanternBlock.HANGING)) gone = w.get(x, y + 1, z).isAir();
            else if (b instanceof BushBlock || b instanceof SnowLayerBlock || b instanceof CarpetBlock || b instanceof LanternBlock || b instanceof BaseRailBlock || b instanceof FlowerPotBlock || b instanceof CandleBlock || b instanceof BasePressurePlateBlock || b instanceof TorchBlock && !(b instanceof WallTorchBlock) || B.key(s).endsWith("track")) gone = u.isAir() || !u.getFluidState().isEmpty();
            else if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING) && (b instanceof LadderBlock || b instanceof WallTorchBlock || b instanceof WallSignBlock || b instanceof ButtonBlock && s.getValue(ButtonBlock.FACE) == net.minecraft.world.level.block.state.properties.AttachFace.WALL)) {
                Direction d = s.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
                gone = w.in(x + d.getStepX(), z + d.getStepZ()) && w.get(x + d.getStepX(), y, z + d.getStepZ()).isAir();
            } else if (b instanceof BedBlock) { Direction d = BedBlock.getConnectedDirection(s); gone = u.isAir() || w.in(x + d.getStepX(), z + d.getStepZ()) && w.get(x + d.getStepX(), y, z + d.getStepZ()).getBlock() != b; }
            else if (inner && !s.hasBlockEntity()) gone = !s.canSurvive(w.level, new BlockPos(x, y, z));
            if (gone) put(x, y, z, B.AIR);
        }
        for (int y = hang; hang != 0 && y > Math.max(w.min, floor[k] - 1); y--) {
            BlockState s = w.get(x, y, z);
            if (s.isAir() || full(s)) continue;
            if (s.getBlock() instanceof VineBlock) {
                BlockState u = w.get(x, y + 1, z), n = s;
                boolean any = false;
                for (var e : VineBlock.PROPERTY_BY_DIRECTION.entrySet()) {
                    if (!s.getValue(e.getValue())) continue;
                    int a = x + e.getKey().getStepX(), b = z + e.getKey().getStepZ();
                    boolean on = !w.in(a, b) || full(w.get(a, y + e.getKey().getStepY(), b)) || e.getKey() != Direction.UP && u.getBlock() instanceof VineBlock && u.getValue(e.getValue());
                    any |= on;
                    if (!on) n = n.setValue(e.getValue(), false);
                }
                if (n != s) put(x, y, z, any ? n : B.AIR);
            } else if (s.getBlock() instanceof CaveVinesBlock || s.getBlock() instanceof CaveVinesPlantBlock || s.getBlock() instanceof HangingRootsBlock || s.getBlock() instanceof PointedDripstoneBlock) {
                if (w.get(x, y + 1, z).isAir() && (!(s.getBlock() instanceof PointedDripstoneBlock) || w.get(x, y - 1, z).isAir())) put(x, y, z, B.AIR);
            }
        }
    }

    /* ---------- borde ---------- */

    /** Lo más alto firme de esa columna cerca de la calle, o NEVER si lo que hay es un edificio o un hueco. */
    private int top(int k) {
        int x = x(k), z = z(k), y = ground[k] + 4;
        if (!hollow(w.get(x, y, z))) return NEVER;
        while (y > ground[k] - 4 && hollow(w.get(x, y, z))) y--;
        return y > ground[k] - 4 ? y : NEVER;
    }

    /** Cascotes, fisuras en el asfalto y hierros a la vista. */
    private void rim(int k) {
        double e = col[k].e;
        if (e < .5 && arch[k] == NEVER || e > Rift.RIM + 7 || col[k].half < 2) return;
        int x = x(k), z = z(k);
        if (e < 5) for (int y = ground[k] + 3; y < Math.min(high, ground[k] + 60); y++) { // vigas y varillas donde se partió cada forjado
            if (Rand.at(seed ^ 17, x, y, z) > .07 || !full(w.get(x, y, z)) || !w.get(x, y - 1, z).isAir()) continue;
            boolean chain = Rand.at(seed ^ 18, x, y, z) < .5;
            for (int j = 1, m = 1 + (int) (Rand.at(seed ^ 19, x, y, z) * 3); j <= m && w.get(x, y - j, z).isAir() && w.get(x, y - j - 1, z).isAir(); j++) put(x, y - j, z, B.s(chain ? "chain" : "createdeco:industrial_iron_bars|iron_bars"));
        }
        int y = top(k);
        if (y == NEVER || !w.get(x, y + 1, z).isAir() && !w.get(x, y + 1, z).canBeReplaced() || !w.get(x, y + 2, z).isAir()) return;
        BlockState b = w.get(x, y, z);
        if (b.hasBlockEntity()) return;
        double n = Noise.fbm(seed ^ 20, x / 5., z / 5.) + (Rand.at(seed ^ 21, x, z) - .5) * .06, crack = Math.abs(Noise.n2(seed ^ 22, x / 8., z / 8.) - .5) + e * .0016;
        int heap = own(x, z) || path(x, z) ? 0 : (int) ((n - .56 - e * .006) * 13);
        if (heap > 0) {
            if (!full(b)) w.set(x, y, z, RUBBLE.at(seed, x, y, z)); // que no quede media altura de aire debajo
            for (int j = 1; j <= heap; j++) w.set(x, y + j, z, RUBBLE.at(seed, x, y + j, z));
            if (Rand.at(seed ^ 23, x, z) < .06) w.set(x, y + heap + 1, z, "createdeco:industrial_iron_bars|iron_bars");
        } else if (crack < .035 && e > 1 && y - ground[k] < 2 && full(w.get(x, y - 2, z))) {
            w.set(x, y + 1, z, B.AIR); w.set(x, y, z, B.AIR);
            if (crack < .018 && full(w.get(x, y - 3, z))) { w.set(x, y - 1, z, B.AIR); w.set(x, y - 2, z, SOIL.at(seed, x, y - 2, z)); } else w.set(x, y - 1, z, SOIL.at(seed, x, y - 1, z));
        }
    }

    /** ¿Es la entrada de un paso? Se deja libre. */
    private boolean path(int x, int z) { for (Rift.Pass p : c.passes) if (Math.abs(p.v(x, z)) < 7 && p.u(x, z) > -p.a() - 16 && p.u(x, z) < p.b() + 16) return true; return false; }

    /** Columnas de basalto y trozos de edificio que asoman de la lava. */
    private void pillar(int k) {
        int x = x(k), z = z(k), S = 13;
        double top = -99;
        boolean ruin = false;
        for (int a = Math.floorDiv(x - 5, S); a <= Math.floorDiv(x + 5, S); a++) for (int b = Math.floorDiv(z - 5, S); b <= Math.floorDiv(z + 5, S); b++) {
            double p = Rand.at(seed ^ 24, a, b), r = 1.6 + Rand.at(seed ^ 25, a, b) * 3, dx = x - (a + .2 + .6 * Rand.at(seed ^ 26, a, b)) * S, dz = z - (b + .2 + .6 * Rand.at(seed ^ 27, a, b)) * S;
            if (p > .34) continue;
            if (p < .1) { if (Math.abs(dx) < r + 1.5 && Math.abs(dz) < r + 1) { top = Math.max(top, 2 + r + dx * .8 + dz * .3); ruin = true; } } // losa inclinada
            else if (Math.hypot(dx, dz) < r) { double h = 1 + p * 26 - Math.hypot(dx, dz) * (1 + r * .3) + Rand.at(seed ^ 28, x, z) * 2; if (h > top) { top = h; ruin = false; } }
        }
        double crust = Noise.fbm(seed ^ 29, x / 6., z / 6.) + Math.max(0, 3 + col[k].e) * .02;
        if (top < 0 && crust > .7) top = 0;
        for (int y = floor[k]; y <= c.level + top; y++) if (hollow(w.get(x, y, z))) put(x, y, z, ruin ? CONCRETE.at(seed, x, y, z) : top == 0 ? B.s("magma_block") : HOT.at(seed, x, y, z));
    }

    /* ---------- lo que sale de las paredes ---------- */

    /** Distancia con signo a la pared en un punto cualquiera, también de otro chunk. */
    private double wall(Rift.Col q, List<Rift.Seg> l, int x, int y, int z) { c.col(l, x, z, q); return wall(q, x, y, z); }

    private double wall(Rift.Col q, int x, int y, int z) { return q.e + c.narrow(q, c.depth(q), Math.round(city.surf(x, z)) - y) + c.shelf(q, (int) Math.floor((y + c.strata(x, z)) / 6), x, z); }

    /** Tuberías y vigas partidas, y las caídas de lava. */
    private void broken() { for (int k = 0; k < c.arms(); k++) broken(k); }

    private void broken(int arm) {
        Rift.Col q = new Rift.Col();
        List<Rift.Seg> l = null;
        List<double[]> axis = c.axis(arm);
        for (int n = 1; n + 1 < axis.size(); n++) {
            double[] a = axis.get(n), b = axis.get(n + 1);
            if (Math.abs(a[0] - w.x0 - 8) > 48 || Math.abs(a[1] - w.z0 - 8) > 48) continue;
            if (l == null) l = c.near(w.x0 + 8, w.z0 + 8, 80);
            double d = Math.hypot(b[0] - a[0], b[1] - a[1]), nx = -(b[1] - a[1]) / d, nz = (b[0] - a[0]) / d;
            for (int side = -1; side <= 1; side += 2) {
                Rand r = new Rand(Rand.hash(seed ^ 32, arm * 100000 + n, side));
                boolean fall = c.lava && r.chance(.3);
                if (!fall && !r.chance(.5)) continue;
                int g = (int) Math.round(city.surf(a[0], a[1])), y = g - (fall ? r.i(9, 24) : r.i(5, 12)), x = 0, z = 0, t = 1;
                for (; t < 45; t++) { x = (int) Math.floor(a[0] + nx * side * t); z = (int) Math.floor(a[1] + nz * side * t); if (wall(q, l, x, y, z) >= 0) break; }
                if (t == 45 || t < 5) continue;
                if (fall) lava(x, y, z, r); else pipe(x, y, z, Math.abs(nx) > Math.abs(nz) ? Direction.fromDelta((int) -Math.signum(nx * side), 0, 0) : Direction.fromDelta(0, 0, (int) -Math.signum(nz * side)), r);
            }
        }
    }

    /** Un manantial encerrado en la roca, abierto solo por abajo, y su chorro hasta el río. La lava ya está en su sitio: no se mueve ni programa nada. */
    private void lava(int x0, int y, int z0, Rand r) {
        int wide = r.i(1, 3);
        for (int x = x0 - 2; x <= x0 + wide + 1; x++) for (int z = z0 - 2; z <= z0 + 2; z++) {
            if (!w.in(x, z) || floor[i(x, z)] >= c.level && col[i(x, z)].e < 0) continue;
            boolean in = x >= x0 && x < x0 + wide && z == z0, ring = x >= x0 - 1 && x <= x0 + wide && Math.abs(z - z0) <= 1;
            if (in) { put(x, y, z, LAVA); for (int j = y - 1; j > c.level; j--) put(x, j, z, FALL); if (hollow(w.get(x, c.level, z))) put(x, c.level, z, LAVA); }
            for (int j = in ? y + 1 : y; j <= y + (ring ? 2 : 1); j++) if ((ring || Rand.at(seed, x, z) < .4) && hollow(w.get(x, j, z))) put(x, j, z, HOT.at(seed, x, j, z));
        }
    }

    private void pipe(int x, int y, int z, Direction d, Rand r) {
        int len = r.i(2, 7), kind = r.i(4), thick = kind == 0 ? 1 : 0;
        String s = switch (kind) { case 0 -> "stone_bricks"; case 1 -> "waxed_oxidized_cut_copper"; case 2 -> "waxed_weathered_copper"; default -> "create:industrial_iron_block|iron_block"; };
        for (int u = -4; u <= len; u++) for (int v = -thick; v <= thick; v++) for (int h = -thick; h <= thick; h++) {
            int a = x + d.getStepX() * u + d.getStepZ() * v, b = z + d.getStepZ() * u + d.getStepX() * v;
            if (!w.in(a, b) || u > len - 2 && thick > 0 && Rand.at(seed ^ 33, a, y + h, b) < .4) continue;
            if (thick > 0 && v == 0 && h == 0) { if (u > -3) put(a, y, b, B.AIR); } else if (u <= 0 || w.get(a, y + h, b).isAir()) put(a, y + h, b, B.s(s));
        }
    }

    /* ---------- edificios vencidos ---------- */

    /** Retira el edificio en pie; queda su suelo. */
    private void strip(Lot o) {
        for (int x = Math.max(o.x0, w.x0); x <= Math.min(o.x1, w.x0 + 15); x++) for (int z = Math.max(o.z0, w.z0); z <= Math.min(o.z1, w.z0 + 15); z++) for (int y = o.level + 1; y <= high; y++) if (!w.get(x, y, z).isAir()) put(x, y, z, B.AIR);
    }

    /** Lo vuelve a poner torcido, capa a capa. Donde una capa se corre, también ocupa el sitio de la de abajo: los muros no se parten. */
    private void lean(Rift.Lean o) {
        Lot l = o.lot();
        Vox v = l.vox();
        int ox = l.x0, oz = l.z0;
        for (int y = v.g + 1, px = 0, pz = 0; y < v.sy; y++) {
            int h = y - v.g, dx = (int) Math.round(o.dx() * h), dz = (int) Math.round(o.dz() * h);
            for (int pass = dx == px && dz == pz ? 2 : 0; pass < 3; pass++) {
                if (pass == 1 && (dx == px || dz == pz)) continue;
                int ax = pass == 0 ? px : dx, az = pass == 2 ? dz : pz;
                for (int x = Math.max(w.x0, ox + ax); x < Math.min(w.x0 + 16, ox + ax + v.sx); x++) for (int z = Math.max(w.z0, oz + az); z < Math.min(w.z0 + 16, oz + az + v.sz); z++) {
                    BlockState s = v.get(x - ox - ax, y, z - oz - az);
                    if (s == null || s.isAir() || pass < 2 && (s.hasBlockEntity() || !s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) || s.getBlock() instanceof CaveVinesBlock || s.getBlock() instanceof CaveVinesPlantBlock || !s.getFluidState().isEmpty()) continue;
                    if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && (dx != px || dz != pz || (int) Math.round(o.dx() * (h + 1)) != dx || (int) Math.round(o.dz() * (h + 1)) != dz)) continue;
                    BlockState was = w.get(x, l.level + h, z);
                    if (!l.has(x, z) && !was.isAir() && !was.canBeReplaced()) continue;
                    if (s.getBlock() instanceof FallingBlock) s = B.s("coarse_dirt");
                    w.set(x, l.level + h, z, s, v.tagAt(x - ox - ax, y, z - oz - az));
                }
            }
            px = dx; pz = dz;
        }
    }

    /* ---------- pasos ---------- */

    private void pass(Rift.Pass p) {
        for (int k = 0; k < 256; k++) {
            int x = x(k), z = z(k), u = p.u(x, z), v = p.v(x, z);
            if (u < -p.a() - 7 || u > p.b() + 7 || Math.abs(v) > 6) continue;
            boolean land = u < -p.a() || u > p.b();
            int y = p.y(u), next = p.y(u + 1);
            if (Math.abs(v) <= 2) for (int j = y + (land ? 2 : 1); j <= y + 4; j++) { BlockState s = w.get(x, j, z); if (!s.isAir()) w.set(x, j, z, B.AIR); }
            int out = Math.max(-p.a() - u, u - p.b()); // bloques desde la punta, ya en tierra
            if (land && Math.abs(v) <= 2 && out < 6) for (int j = y - Math.max(0, out - 3), n = 0; n < 6 && hollow(w.get(x, j, z)); j--, n++) w.set(x, j, z, RUBBLE.at(seed, x, j, z)); // rampa si la calle queda más baja
            switch (p.way()) { case TOWER -> tower(p, x, z, u, v, y, next, land); case PLANKS -> { if (!land) planks(p, x, z, u, v, y, next); } case CRANE -> crane(p, x, z, u, v, y, next, land); default -> {} }
        }
        if (p.way() != Rift.Way.TOWER) return;
        // dentro del edificio caído queda botín y quien lo guarda
        Rand r = new Rand(p.seed());
        Vox v = new Vox(3, 2, 1, 0);
        Rooms m = new Rooms(v, r);
        m.loot(0, 1, 0, r.pick("office", "storage", "survivor"), Direction.UP); m.loot(1, 1, 0, "home", Direction.UP); m.spawner(2, 1, 0, Mobs.Kind.WALKERS);
        for (int i = 0; i < 3; i++) {
            int u = i == 0 ? -p.a() / 2 : i == 1 ? p.b() / 2 : 2, side = i == 1 ? -3 : 3, x = p.x() + p.out().getStepX() * u - p.out().getStepZ() * side, z = p.z() + p.out().getStepZ() * u + p.out().getStepX() * side;
            if (w.in(x, z) && w.get(x, p.y(u) + 1, z).isAir() && v.get(i, 1, 0) != null && !v.get(i, 1, 0).isAir()) { w.set(x, p.y(u), z, "smooth_stone"); w.set(x, p.y(u) + 1, z, v.get(i, 1, 0), v.tagAt(i, 1, 0)); }
        }
    }

    private boolean odd(int x, int y, int z, double p) { return Rand.at(seed ^ 34, x, y, z) < p; }

    /** Bloque de vivienda tumbado de orilla a orilla: se cruza por dentro, con los forjados de pie como tabiques rotos. */
    private void tower(Rift.Pass p, int x, int z, int u, int v, int y, int next, boolean land) {
        int a = Math.abs(v), end = Math.min(u + p.a() + 7, p.b() + 7 - u);
        if (a > 5) return;
        int cut = end < 5 ? (int) (end * 1.7 + Noise.n2(p.seed() ^ 1, x / 2., z / 2.) * 3) : 8; // las puntas, rotas en cuesta: nada queda suelto
        boolean slab = Math.floorMod(u, 5) == 0;
        for (int h = 0; h <= cut; h++) {
            int j = y + h;
            boolean side = a == 5, lid = h == 8, base = h == 0;
            BlockState s = null;
            if (base) { if (!land && (a <= 2 || !odd(x, j, z, .07))) s = CONCRETE.at(seed, x, j, z); }
            else if (side) s = Math.floorMod(u, 5) > 1 && Math.floorMod(u, 5) < 4 && h % 4 > 1 ? odd(x, j, z, .4) ? B.s("gray_stained_glass") : B.AIR : odd(x, j, z, .05) ? B.AIR : CONCRETE.at(seed, x, j, z);
            else if (lid) s = Math.floorMod(u, 5) > 1 && Math.floorMod(u, 5) < 4 && Math.floorMod(v, 4) > 1 || Noise.n2(p.seed(), x / 3., z / 3.) > .72 ? B.AIR : CONCRETE.at(seed, x, j, z);
            else if (slab) s = a <= 1 && h <= 3 || Noise.n3(p.seed(), x / 2.5, j / 2.5, z / 2.5) > .66 ? B.AIR : h % 4 == 3 || a == 3 ? CONCRETE.at(seed, x, j, z) : B.s("smooth_stone");
            else s = B.AIR;
            if (s != null && !(land && base)) w.set(x, j, z, s);
        }
        if (land && a == 5 && cut > 0) for (int j = y; j > y - 6 && w.get(x, j, z).isAir(); j--) w.set(x, j, z, CONCRETE.at(seed, x, j, z)); // hasta el suelo
        if (next != y && !land) { int hi = Math.max(y, next); w.set(x, a == 5 ? hi + 8 : hi, z, CONCRETE.at(seed, x, hi, z)); if (a < 5 && w.get(x, y + 8, z).blocksMotion()) w.set(x, hi + 8, z, CONCRETE.at(seed, x, hi + 8, z)); }
    }

    /** Dos vigas, tablas y cadenas: lo que montaron los que se quedaron. */
    private void planks(Rift.Pass p, int x, int z, int u, int v, int y, int next) {
        int a = Math.abs(v);
        if (a > 2) return;
        boolean ax = p.out().getAxis() == Direction.Axis.X, step = next != y;
        if (a == 2) {
            w.set(x, y - 1, z, STEEL.at(seed, x, y, z));
            if (step) w.set(x, Math.max(y, next) - 1, z, STEEL.at(seed, x, y, z));
            boolean post = Math.floorMod(u, 5) == 0 || step;
            int foot = step ? Math.max(y, next) : y;
            w.set(x, foot, z, post ? B.s("spruce_fence") : B.AIR);
            w.set(x, foot + 1, z, post ? B.s("spruce_fence") : B.s(ax ? "chain[axis=x]" : "chain[axis=z]"));
            if (post && Math.floorMod(u, 15) == 0) w.set(x, foot + 2, z, "lantern");
            return;
        }
        if (Math.floorMod(u, 3) == 0) w.set(x, y - 1, z, "stripped_spruce_log[axis=" + (ax ? "z" : "x") + "]");
        if (step) w.set(x, Math.max(y, next), z, "spruce_planks");
        else if (a == 0 || !odd(x, 1, z, .14)) w.set(x, y, z, B.mix("spruce_planks*5,oak_planks*3,dark_oak_planks*2").at(seed, x, y, z));
        if (!w.get(x, y - 1, z).blocksMotion() && a == 1) w.set(x, y - 1, z, STEEL.at(seed, x, y, z));
    }

    /** Pluma de una grúa caída: celosía con pasarela por dentro. */
    private void crane(Rift.Pass p, int x, int z, int u, int v, int y, int next, boolean land) {
        int a = Math.abs(v);
        if (a > 2) return;
        BlockState paint = B.mix("yellow_concrete*5,yellow_terracotta*3,orange_terracotta").at(seed, x, y, z);
        int hi = Math.max(y, next), m = Math.floorMod(u, 4);
        if (a == 2) {
            for (int j = land ? y + 1 : y; j <= hi; j++) w.set(x, j, z, paint);
            for (int j = y + 4; j <= hi + 4; j++) w.set(x, j, z, paint);
            for (int j = hi + 1; j < y + 4; j++) w.set(x, j, z, m == 0 ? paint : m == 2 && j == y + 2 ? B.s("createdeco:industrial_iron_bars|iron_bars") : B.AIR);
        } else {
            if (!land) for (int j = y; j <= hi; j++) w.set(x, j, z, STEEL.at(seed, x, j, z));
            if (m == 0) w.set(x, y + 4, z, paint);
        }
    }
}
