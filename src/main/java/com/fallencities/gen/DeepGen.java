package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.build.B;
import com.fallencities.build.Descent;
import com.fallencities.build.Mobs;
import com.fallencities.build.Rooms;
import com.fallencities.build.Vox;
import com.fallencities.plan.Buried;
import com.fallencities.plan.Cavern;
import com.fallencities.plan.Caves;
import com.fallencities.plan.Terrain;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * Lo que las opciones de {@code [cuevas]} excavan. Las galerías y las cavernas, en la fase de las cuevas de Minecraft (antes que las menas y la
 * naturaleza); la bajada a las cavernas y los pasos desde las minas, al final de la decoración, encima de lo demás.
 */
public final class DeepGen {
    /** Tiempo gastado excavando y chunks vistos, para las órdenes de prueba. */
    public static final LongAdder NANOS = new LongAdder(), CHUNKS = new LongAdder();

    private final ChunkAccess chunk;
    private final W w;
    private final WorldPlan plan;
    private final Buried keep;
    private final int x0, z0;

    private DeepGen(WorldGenLevel level, ChunkAccess chunk, WorldPlan plan, boolean caverns) {
        this.chunk = chunk; this.plan = plan;
        w = new W(level, chunk);
        x0 = w.x0; z0 = w.z0;
        keep = new Buried(plan, chunk.getPos().x, chunk.getPos().z, caverns);
        pieces(level);
    }

    /** Las piezas de estructuras de Minecraft y de otros mods que asoman por aquí: minas, fortalezas, ciudades antiguas, cámaras... */
    private void pieces(WorldGenLevel level) {
        ChunkPos at = chunk.getPos();
        for (int j = -8; j <= 8; j++) for (int i = -8; i <= 8; i++) {
            ChunkAccess o = level.getChunk(at.x + i, at.z + j);
            for (StructureStart s : o.getAllStarts().values()) {
                if (!s.isValid() || !near(s.getBoundingBox())) continue;
                for (StructurePiece p : s.getPieces()) {
                    BoundingBox b = p.getBoundingBox();
                    if (near(b)) keep.pieces.add(new Buried.Box(b.minX() - 5, b.minZ() - 5, b.maxX() + 5, b.maxZ() + 5, b.minY() - 5, b.maxY() + 5, 8));
                }
            }
        }
    }

    private boolean near(BoundingBox b) { return b.maxX() >= x0 - 28 && b.minX() <= x0 + 43 && b.maxZ() >= z0 - 28 && b.minZ() <= z0 + 43; }

    /* ---------- fase de las cuevas ---------- */

    /** Excava lo propio en el chunk. Devuelve si hay que saltarse las cuevas y barrancos de Minecraft. */
    public static boolean carve(WorldGenLevel level, ChunkAccess chunk, ChunkGenerator gen) {
        boolean few = FCConfig.fewCaves(), big = FCConfig.caverns();
        if (!few && !big) return false;
        WorldPlan plan = WorldPlan.of(gen);
        if (plan == null) return false;
        long t = System.nanoTime();
        try {
            ChunkPos at = chunk.getPos();
            List<Caves.Net> nets = Caves.near(plan, at.x, at.z);
            Cavern cavern = Cavern.at(plan, at.getMinBlockX() + 8, at.getMinBlockZ() + 8, 12);
            if (!nets.isEmpty() || cavern != null) {
                DeepGen d = new DeepGen(level, chunk, plan, cavern != null);
                for (Caves.Net n : nets) d.tubes(n, 0, false);
                if (cavern != null) d.cavern(cavern);
            }
        } catch (Throwable e) {
            com.fallencities.FallenCities.LOG.error("[FallenCities] fallo al excavar el chunk {}", chunk.getPos(), e);
        }
        NANOS.add(System.nanoTime() - t);
        CHUNKS.increment();
        return few;
    }

    /** Vacía las bolas de una red que tocan el chunk; con only, solo las que lleven esa marca. Con drawn, las estructuras ya están puestas y no se tocan. */
    private void tubes(Caves.Net net, int only, boolean drawn) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(), q = new BlockPos.MutableBlockPos();
        for (float[] c : net.at(chunk.getPos().x, chunk.getPos().z)) {
            int flags = (int) c[4];
            if (only != 0 && (flags & only) == 0) continue;
            double r = c[3];
            for (int x = Math.max(x0, (int) Math.floor(c[0] - r)); x <= Math.min(x0 + 15, (int) Math.floor(c[0] + r)); x++)
                for (int z = Math.max(z0, (int) Math.floor(c[2] - r)); z <= Math.min(z0 + 15, (int) Math.floor(c[2] + r)); z++) {
                    double dx = x + .5 - c[0], dz = z + .5 - c[2], h = dx * dx + dz * dz;
                    if (h > r * r) continue;
                    // fuera de la boca no se acerca a la superficie, y menos bajo el agua
                    int lid = 320;
                    if ((flags & Caves.MOUTH) == 0) { double s = plan.t.at(x, z); lid = (int) s - (s < plan.t.sea + 1 ? 10 : 7); }
                    // suelo algo plano, para poder andar
                    for (int y = Math.max(-59, (int) Math.floor(c[1] - r * .6)); y <= Math.min(lid, (int) Math.floor(c[1] + r)); y++) {
                        double dy = y + .5 - c[1];
                        if (h + dy * dy > r * r || y >= w.max - 1 || keep.holds(x, y, z) || drawn && keep.pieces(x, y, z)) continue;
                        BlockState s = chunk.getBlockState(p.set(x, y, z));
                        if (s.isAir() || s.is(Blocks.BEDROCK) || !s.getFluidState().isEmpty() || s.hasBlockEntity() || wet(q, x, y, z)) continue;
                        chunk.setBlockState(p, Blocks.CAVE_AIR.defaultBlockState(), false);
                    }
                }
        }
    }

    private boolean wet(BlockPos.MutableBlockPos q, int x, int y, int z) {
        if (!chunk.getBlockState(q.set(x, y + 1, z)).getFluidState().isEmpty()) return true;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int a = x + d.getStepX(), b = z + d.getStepZ();
            if (w.in(a, b) && !chunk.getBlockState(q.set(a, y, b)).getFluidState().isEmpty()) return true;
        }
        return false;
    }

    /* ---------- cavernas ---------- */

    private static final int RIM = 3, SIDE = 16 + 2 * RIM;

    private BlockState at(int x, int y, int z) { return section(y).getBlockState(x & 15, y & 15, z & 15); }

    private void put(int x, int y, int z, BlockState s) { section(y).setBlockState(x & 15, y & 15, z & 15, s, false); }

    private LevelChunkSection section(int y) { return chunk.getSection(chunk.getSectionIndex(y)); }

    /** La columna con la roca que hay que dejar junto a lo enterrado. */
    private long trim(long s, int x, int z) {
        if (s == Cavern.NONE) return s;
        int f = Cavern.floor(s), c = (int) Math.min(Cavern.ceil(s), keep.lid(x, z));
        s = squeeze(f, c, keep.free(x, z));
        for (Buried.Box b : keep.boxes) if (s != Cavern.NONE) s = trim(s, b, x, z, 0);
        if (!keep.pieces.isEmpty()) { // con el borde irregular, para que no quede un cajón de roca
            double more = com.fallencities.util.Noise.fbm(plan.seed ^ 77, x / 9., z / 9.) * 8;
            for (Buried.Box b : keep.pieces) if (s != Cavern.NONE) s = trim(s, b, x, z, more);
        }
        for (Buried.Box b : keep.mines) if (s != Cavern.NONE) s = trim(s, b, x, z, 0);
        return s;
    }

    private static long trim(long s, Buried.Box b, int x, int z, double more) {
        double d = Math.max(0, b.dist(x, z) - more);
        if (d > 0 && d >= b.ramp()) return s;
        int f = Cavern.floor(s), c = Cavern.ceil(s);
        if (b.y1() < f || b.y0() > c) return s;
        double k = b.ramp() == 0 ? 0 : d / b.ramp(), mid = (f + c) / 2.;
        if (b.y0() > mid) return pack(f, (int) (b.y0() + (c - b.y0()) * k)); // solo estorba por arriba
        if (b.y1() < mid) return pack((int) Math.ceil(b.y1() - (b.y1() - f) * k), c);
        return squeeze(f, c, k);
    }

    /** El hueco cerrándose hacia el medio: k = 1 entero, 0 nada. */
    private static long squeeze(int f, int c, double k) {
        if (k >= 1) return pack(f, c);
        double mid = (f + c) / 2., open = Math.sqrt(Math.max(0, k));
        return pack((int) Math.round(mid - (mid - f) * open), (int) Math.round(mid + (c - mid) * open));
    }

    private static long pack(int f, int c) { return c - f < 3 ? Cavern.NONE : Cavern.pack(f, c); }

    private long[] spans;

    /** Hueco de la columna, con RIM columnas de sobra alrededor. */
    private long span(int x, int z) { return spans[(z - z0 + RIM) * SIDE + x - x0 + RIM]; }

    private boolean open(int x, int y, int z) {
        long s = span(x, z);
        return s != Cavern.NONE && y > Cavern.floor(s) && y < Cavern.ceil(s);
    }

    private void cavern(Cavern c) {
        spans = new long[SIDE * SIDE];
        boolean any = false;
        for (int z = 0; z < SIDE; z++) for (int x = 0; x < SIDE; x++) {
            int a = x0 + x - RIM, b = z0 + z - RIM;
            long s = trim(c.span(a, b), a, b);
            spans[z * SIDE + x] = s;
            any |= s != Cavern.NONE;
        }
        if (!any) return;
        BlockState air = Blocks.CAVE_AIR.defaultBlockState(), lava = Blocks.LAVA.defaultBlockState();
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
            long s = span(x, z);
            if (s != Cavern.NONE) for (int y = Cavern.floor(s) + 1; y < Cavern.ceil(s); y++) {
                BlockState q = at(x, y, z);
                if (!q.is(Blocks.BEDROCK)) put(x, y, z, y <= Cavern.LAVA ? lava : air);
            }
        }
        line(c);
        veins(c);
        crystals(c);
        camps(c);
    }

    private static boolean stone(BlockState s) { return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.SMOOTH_BASALT) || s.is(Blocks.CALCITE); }

    private static final BlockState[] ROCK = {Blocks.SMOOTH_BASALT.defaultBlockState(), Blocks.SMOOTH_BASALT.defaultBlockState(), Blocks.DEEPSLATE.defaultBlockState(), Blocks.TUFF.defaultBlockState()};

    /** Roca propia en la cara de la caverna y ni una gota de agua o lava ajenas en sus paredes. */
    private void line(Cavern c) {
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
            int lo = 999, hi = -999;
            for (int a = -RIM; a <= RIM; a++) for (int b = -RIM; b <= RIM; b++) {
                long s = span(x + a, z + b);
                if (s != Cavern.NONE) { lo = Math.min(lo, Cavern.floor(s) + 1); hi = Math.max(hi, Cavern.ceil(s) - 1); }
            }
            for (int y = Math.max(-59, lo - RIM); y <= hi + RIM && y < w.max; y++) {
                if (open(x, y, z)) continue;
                BlockState s = at(x, y, z);
                if (s.is(Blocks.BEDROCK)) continue;
                if (!s.getFluidState().isEmpty() || s.isAir() && y <= Cavern.LAVA && (open(x, y + 1, z) || open(x + 1, y, z) || open(x - 1, y, z) || open(x, y, z + 1) || open(x, y, z - 1)))
                    put(x, y, z, Blocks.DEEPSLATE.defaultBlockState()); // tampoco se escapa la lava propia por una cueva de Minecraft
                else if (stone(s) && (open(x, y + 1, z) || open(x, y + 2, z) || open(x, y - 1, z) || open(x, y - 2, z) || open(x + 2, y, z) || open(x - 2, y, z) || open(x, y, z + 2) || open(x, y, z - 2)))
                    put(x, y, z, Noise.n2(c.seed ^ 12, (x + y * .4) / 7., (z - y * .4) / 7.) > .74 ? Blocks.CALCITE.defaultBlockState() : ROCK[(int) (Rand.hash(c.seed, x >> 1, y >> 1, z >> 1) & 3)]);
            }
        }
    }

    private static final String[] ORES = {"coal", "iron", "copper", "gold", "redstone", "lapis", "diamond", "emerald"};
    private static final int[] WEIGHT = {18, 24, 16, 14, 12, 8, 6, 2};

    /** Vetas gordas que asoman en el suelo y en el techo. */
    private void veins(Cavern c) {
        int grid = 13;
        for (int side = 0; side < 2; side++) for (int j = Math.floorDiv(z0 - 6, grid); j <= Math.floorDiv(z0 + 21, grid); j++) for (int i = Math.floorDiv(x0 - 6, grid); i <= Math.floorDiv(x0 + 21, grid); i++) {
            Rand r = new Rand(Rand.hash(c.seed ^ 13 + side, i, j));
            if (!r.chance(.6)) continue;
            int x = i * grid + r.i(grid), z = j * grid + r.i(grid), pick = r.i(100), k = 0;
            while (pick >= WEIGHT[k]) pick -= WEIGHT[k++];
            double radius = r.d(1.8, 3.8);
            if (x + radius < x0 || x - radius > x0 + 15 || z + radius < z0 || z - radius > z0 + 15) continue;
            long s = c.natural(x, z);
            if (s == Cavern.NONE) continue;
            int y = side == 0 ? Cavern.floor(s) - r.i(2) : Cavern.ceil(s) + r.i(2), q = (int) Math.ceil(radius);
            BlockState deep = B.s("deepslate_" + ORES[k] + "_ore"), high = B.s(ORES[k] + "_ore");
            for (int a = -q; a <= q; a++) for (int b = -q; b <= q; b++) for (int d = -q; d <= q; d++) {
                int X = x + a, Y = y + d, Z = z + b;
                if (!w.in(X, Z) || Y < -59 || Y >= w.max || a * a + b * b + d * d > radius * radius || Rand.at(c.seed ^ 14, X, Y, Z) > .72) continue;
                if (stone(at(X, Y, Z))) put(X, Y, Z, Y < 0 ? deep : high);
            }
        }
    }

    /** Cristales gigantes de amatista y de cuarzo que salen del suelo y cuelgan del techo. */
    private void crystals(Cavern c) {
        List<int[]> violet = new ArrayList<>();
        int grid = 28, far = 58;
        for (int j = Math.floorDiv(z0 - far, grid); j <= Math.floorDiv(z0 + 15 + far, grid); j++) for (int i = Math.floorDiv(x0 - far, grid); i <= Math.floorDiv(x0 + 15 + far, grid); i++) {
            Rand r = new Rand(Rand.hash(c.seed ^ 15, i, j));
            if (!r.chance(.55)) continue;
            int x = i * grid + r.i(grid), z = j * grid + r.i(grid);
            boolean huge = r.chance(.07), hang = r.chance(.4), amethyst = Noise.n2(c.seed ^ 16, x / 200., z / 200.) > .5 != r.chance(.2);
            double len = huge ? r.d(38, 58) : r.d(10, 34), wide = huge ? r.d(4.5, 6.5) : r.d(1.4, 3.8), turn = r.d(0, Math.PI * 2), tilt = r.d(0, .85);
            // una piña: el grande y unas puntas menores alrededor
            for (int k = r.i(0, 3); k >= 0; k--) {
                double l = k == 0 ? len : len * r.d(.3, .55), h = k == 0 ? wide : Math.max(1.1, wide * r.d(.4, .65)), a = k == 0 ? turn : r.d(0, Math.PI * 2), e = k == 0 ? tilt : r.d(.5, 1.05);
                double[] d = {Math.sin(e) * Math.cos(a), hang ? -Math.cos(e) : Math.cos(e), Math.sin(e) * Math.sin(a)};
                double px = x + .5 + (k == 0 ? 0 : Math.cos(a) * wide), pz = z + .5 + (k == 0 ? 0 : Math.sin(a) * wide);
                if (Math.max(px, px + d[0] * l) + h < x0 || Math.min(px, px + d[0] * l) - h > x0 + 16 || Math.max(pz, pz + d[2] * l) + h < z0 || Math.min(pz, pz + d[2] * l) - h > z0 + 16) continue;
                long s = c.natural((int) Math.floor(px), (int) Math.floor(pz));
                if (s == Cavern.NONE || Cavern.ceil(s) - Cavern.floor(s) < 12) continue;
                prism(c.seed, new double[]{px, hang ? Cavern.ceil(s) + 2 : Cavern.floor(s) - 1, pz}, d, l, h, amethyst, violet);
            }
        }
        // puntas pequeñas de amatista en las caras que dan al aire
        for (int[] p : violet) {
            if (Rand.at(c.seed ^ 17, p[0], p[1], p[2]) > .09) continue;
            for (Direction d : Direction.values()) {
                int x = p[0] + d.getStepX(), y = p[1] + d.getStepY(), z = p[2] + d.getStepZ();
                if (!w.in(x, z) || !at(x, y, z).isAir()) continue;
                put(x, y, z, B.s("amethyst_cluster[facing=" + d.getName() + "]"));
                break;
            }
        }
    }

    /** Prisma de seis caras con punta, desde p hacia d. Solo ocupa el hueco y la primera capa de roca. */
    private void prism(long seed, double[] p, double[] d, double len, double wide, boolean amethyst, List<int[]> violet) {
        double ax = Math.abs(d[1]) > .9 ? 1 : 0, ay = Math.abs(d[1]) > .9 ? 0 : 1; // dos ejes perpendiculares
        double ux = ay * d[2], uy = -ax * d[2], uz = ax * d[1] - ay * d[0], n = Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= n; uy /= n; uz /= n;
        double vx = d[1] * uz - d[2] * uy, vy = d[2] * ux - d[0] * uz, vz = d[0] * uy - d[1] * ux;
        int q = (int) Math.ceil(wide) + 1;
        double x1 = p[0] + d[0] * len, y1 = p[1] + d[1] * len, z1 = p[2] + d[2] * len;
        BlockState body = B.s(amethyst ? "amethyst_block" : "quartz_block"), alt = B.s(amethyst ? "budding_amethyst" : "smooth_quartz"), edge = B.s(amethyst ? "amethyst_block" : "calcite"), light = B.s(amethyst ? "pearlescent_froglight" : "sea_lantern");
        for (int x = Math.max(x0, (int) Math.floor(Math.min(p[0], x1)) - q); x <= Math.min(x0 + 15, Math.max(p[0], x1) + q); x++)
            for (int z = Math.max(z0, (int) Math.floor(Math.min(p[2], z1)) - q); z <= Math.min(z0 + 15, Math.max(p[2], z1) + q); z++) {
                long s = span(x, z);
                if (s == Cavern.NONE) continue;
                for (int y = Math.max(Math.max(-59, Cavern.floor(s) - 2), (int) Math.floor(Math.min(p[1], y1)) - q); y <= Math.min(Cavern.ceil(s) + 2, Math.max(p[1], y1) + q); y++) {
                    double a = x + .5 - p[0], b = y + .5 - p[1], e = z + .5 - p[2], t = a * d[0] + b * d[1] + e * d[2];
                    if (t < -3 || t > len) continue;
                    double i = a * ux + b * uy + e * uz, j = a * vx + b * vy + e * vz, side = Math.abs(i) * .866 + Math.abs(j) * .5, m = Math.max(Math.abs(j), side), r = wide * Math.min(1, (len - t) / (wide * 2.4));
                    if (m > r || at(x, y, z).is(Blocks.BEDROCK)) continue;
                    double roll = Rand.at(seed ^ 18, x, y, z);
                    BlockState set = m > r - .9 && roll < .02 ? light : side > r - .55 && Math.abs(j) < r * .5 ? edge : roll > .93 ? alt : body;
                    put(x, y, z, set);
                    if (amethyst && set == body) violet.add(new int[]{x, y, z});
                }
            }
    }

    /** Campamentos de mineros sobre el suelo seco: dos barriles y lo que ronde por allí. */
    private void camps(Cavern c) {
        int grid = 190;
        for (int j = Math.floorDiv(z0 - 4, grid); j <= Math.floorDiv(z0 + 19, grid); j++) for (int i = Math.floorDiv(x0 - 4, grid); i <= Math.floorDiv(x0 + 19, grid); i++) {
            Rand r = new Rand(Rand.hash(c.seed ^ 19, i, j));
            int x = i * grid + 8 + r.i(grid - 16), z = j * grid + 8 + r.i(grid - 16), ox = x - 3, oz = z - 3;
            if (ox + 6 < x0 || ox > x0 + 15 || oz + 6 < z0 || oz > z0 + 15) continue;
            long s = c.natural(x, z);
            if (s == Cavern.NONE || Cavern.floor(s) <= Cavern.LAVA || Cavern.ceil(s) - Cavern.floor(s) < 9 || keep.holds(x, Cavern.floor(s) + 1, z) || keep.pieces(x, Cavern.floor(s) + 1, z)) continue;
            int y = Cavern.floor(s);
            Vox v = new Vox(7, 6, 7, 1);
            Rooms m = new Rooms(v, r.fork(1));
            for (int a = 0; a < 7; a++) for (int b = 0; b < 7; b++) {
                v.set(a, 0, b, "cobbled_deepslate");
                v.set(a, 1, b, B.mix("spruce_planks*4,dark_oak_planks,cobbled_deepslate").at(c.seed, a, 1, b));
                for (int h = 2; h < 6; h++) v.set(a, h, b, B.AIR);
            }
            for (int[] p : new int[][]{{0, 0}, {6, 0}, {0, 6}, {6, 6}}) { v.fill(p[0], 2, p[1], p[0], 3, p[1], "spruce_fence"); v.set(p[0], 4, p[1], "lantern"); }
            m.loot(1, 2, 3, "crystal_cave"); m.loot(1, 2, 2, "crystal_cave");
            v.set(1, 2, 4, "crafting_table"); v.set(3, 2, 3, "campfire[lit=false]"); v.set(5, 2, 1, "cobweb");
            m.spawner(5, 2, 4, Mobs.Kind.WALKERS);
            LandmarkGen.blit(w, v, ox, y, oz);
        }
    }

    /* ---------- al final de la decoración ---------- */

    /** ¿Pasa por el chunk algo de lo excavado? Ahí no se ponen manantiales ni lagos: caerían en chorro por las paredes. */
    static boolean dry(WorldPlan plan, ChunkAccess chunk) {
        ChunkPos at = chunk.getPos();
        if (!Caves.near(plan, at.x, at.z).isEmpty()) return true;
        Cavern c = Cavern.at(plan, at.getMinBlockX() + 8, at.getMinBlockZ() + 8, 12);
        if (c != null) for (int k = 0; k < 9; k++) if (c.natural(at.getMinBlockX() + k % 3 * 8, at.getMinBlockZ() + k / 3 * 8) != Cavern.NONE) return true;
        return false;
    }

    private static final ConcurrentHashMap<Cavern.Mouth, Vox> STAIRS = new ConcurrentHashMap<>();

    /** Los pasos desde las minas y la bajada a la caverna, encima de todo lo demás. */
    public static void finish(WorldGenLevel level, ChunkAccess chunk, ChunkGenerator gen) {
        if (!(chunk instanceof ProtoChunk) || !FCConfig.fewCaves() && !FCConfig.caverns()) return;
        WorldPlan plan = WorldPlan.of(gen);
        if (plan == null) return;
        ChunkPos at = chunk.getPos();
        int x0 = at.getMinBlockX(), z0 = at.getMinBlockZ();
        List<Caves.Net> links = Caves.links(plan, at.x, at.z), all = Caves.near(plan, at.x, at.z), nets = com.fallencities.Struct.MINESHAFT.on() ? all : List.of();
        List<Caves.Net> drops = java.util.stream.Stream.concat(links.stream(), all.stream()).filter(n -> n.drop != null && n.drop[0] + 2 >= x0 && n.drop[0] - 2 <= x0 + 15 && n.drop[2] + 2 >= z0 && n.drop[2] - 2 <= z0 + 15).toList();
        nets = nets.stream().filter(n -> n.at(at.x, at.z).stream().anyMatch(p -> ((int) p[4] & Caves.AFTER) != 0)).toList();
        Cavern cavern = Cavern.at(plan, x0 + 8, z0 + 8, 0);
        Cavern.Mouth m = cavern == null ? null : cavern.mouth();
        if (m != null && (m.x() + 16 < x0 || m.x() - 16 > x0 + 15 || m.z() + 17 < z0 || m.z() - 17 > z0 + 15)) m = null;
        if (links.isEmpty() && nets.isEmpty() && drops.isEmpty() && m == null) return;
        DeepGen d = new DeepGen(level, chunk, plan, false);
        for (Caves.Net n : links) d.tubes(n, 0, true);
        for (Caves.Net n : nets) d.tubes(n, Caves.AFTER, true);
        for (Caves.Net n : links) d.bridge(n);
        for (Caves.Net n : nets) d.bridge(n);
        for (Caves.Net n : drops) d.ladder(n.drop);
        if (m != null) d.stairs(m);
    }

    private boolean drip(int x, int y, int z) { BlockState s = at(x, y, z); return s.is(Blocks.POINTED_DRIPSTONE) || s.is(Blocks.AMETHYST_CLUSTER); }

    /** Sitio para estar de pie: quita la roca y las estalactitas de encima. */
    private void headroom(int x, int y, int z) {
        for (int h = y + 1; h <= y + 3; h++) if (stone(at(x, h, z)) || at(x, h, z).is(Blocks.DRIPSTONE_BLOCK) || drip(x, h, z)) put(x, h, z, Blocks.CAVE_AIR.defaultBlockState());
        for (int h = y + 4; drip(x, h, z); h++) put(x, h, z, Blocks.CAVE_AIR.defaultBlockState()); // ninguna a medias
    }

    /** Pasarela de tablas donde el paso va por el aire de la caverna. Cada columna sigue al punto más cercano, para que no haya saltos. */
    private void bridge(Caves.Net net) {
        for (int x = x0; x <= x0 + 15; x++) for (int z = z0; z <= z0 + 15; z++) {
            double best = 1.7 * 1.7;
            int y = Integer.MIN_VALUE;
            for (float[] c : net.at(chunk.getPos().x, chunk.getPos().z)) {
                double dx = x + .5 - c[0], dz = z + .5 - c[2], h = dx * dx + dz * dz;
                if (((int) c[4] & Caves.BRIDGE) != 0 && h < best) { best = h; y = (int) Math.floor(c[1]) - 2; }
            }
            if (y <= Cavern.LAVA || keep.holds(x, y, z) || keep.pieces(x, y, z)) continue;
            if (!at(x, y, z).isAir() && !drip(x, y, z)) continue;
            put(x, y, z, B.s("spruce_planks"));
            headroom(x, y, z);
        }
    }

    /** Donde una galería se asoma a la caverna: un tablado con su hueco y una escala de mano, arrimada a un poste, hasta el suelo. */
    private void ladder(int[] p) {
        int y = p[1] - 2;
        BlockState deck = B.s("spruce_planks"), post = B.s("stripped_spruce_log"), rung = B.f("ladder", Direction.SOUTH);
        for (int x = Math.max(x0, p[0] - 2); x <= Math.min(x0 + 15, p[0] + 2); x++) for (int z = Math.max(z0, p[2] - 2); z <= Math.min(z0 + 15, p[2] + 2); z++) {
            if (keep.holds(x, y, z) || keep.pieces(x, y, z)) continue;
            boolean pole = x == p[0] && z == p[2], hole = x == p[0] && z == p[2] + 1;
            headroom(x, y, z);
            put(x, y, z, pole ? post : hole ? rung : deck);
            if (pole || hole) for (int h = y - 1; h > -60 && (at(x, h, z).isAir() || at(x, h, z).canBeReplaced() && at(x, h, z).getFluidState().isEmpty() || at(x, h, z).is(Blocks.AMETHYST_CLUSTER)); h--) put(x, h, z, pole ? post : rung);
            if (x == p[0] - 2 && z == p[2] - 2) put(x, y + 1, z, B.s("lantern"));
        }
    }

    /** La caseta con su escalera, y el terreno de alrededor allanado. */
    private void stairs(Cavern.Mouth m) {
        int ox = m.x() - Descent.W / 2, oz = m.z() - Descent.D / 2;
        Outskirts.Land l = new Outskirts.Land(w);
        for (int z = Math.max(z0, oz - 9); z <= Math.min(z0 + 15, oz + Descent.D + 8); z++) for (int x = Math.max(x0, ox - 9); x <= Math.min(x0 + 15, ox + Descent.W + 8); x++) {
            double e = Math.hypot(Math.max(0, Math.max(ox - x, x - ox - Descent.W + 1)), Math.max(0, Math.max(oz - z, z - oz - Descent.D + 1))), f = Math.max(0, e - 1) * .8;
            int t = l.top(x, z), y = (int) Math.round(Math.max(m.g() - f, Math.min(m.g() + f, t)));
            if (e <= 9 && y != t) MastGen.level(w, l, x, z, y, e < 2, plan.t.sea);
        }
        Vox v = STAIRS.computeIfAbsent(m, k -> Descent.make(k.seed(), k.h(), true, Terrain.theme(plan.t.biome(k.x(), k.g(), k.z()))));
        LandmarkGen.blit(w, v, ox, m.g(), oz);
    }
}
