package com.fallencities.dev;

import com.fallencities.plan.Cols;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Memo;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Comprueba lo que hay sobre calles, aceras y carreteras en los chunks ya generados con "gen":
 * nada apoyado en una losa baja, nada en el aire, muros y rejas bien unidos y calzada sin escalones de bloque entero.
 */
final class Apoyo {
    private static final int LOW = -4, HIGH = 26;
    private static final Map<BlockState, float[]> SHAPE = new HashMap<>();

    private final ServerLevel l;
    private final WorldPlan p;
    private final int x0, z0, w, d;
    /** Altura del suelo planeado por columna y tipo de columna. */
    private final int[] base;
    private final byte[] kind;
    private final Map<String, Integer> slab = new TreeMap<>(), air = new TreeMap<>(), join = new TreeMap<>(), step = new TreeMap<>(), lots = new TreeMap<>(), own = new TreeMap<>(), plant = new TreeMap<>();
    private final Map<String, List<String>> where = new TreeMap<>();
    private final BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();

    static void run(ServerLevel l, WorldPlan p, Collection<LevelChunk> all, boolean detail) { if (!all.isEmpty()) new Apoyo(l, p, all).report(detail); }

    private Apoyo(ServerLevel l, WorldPlan p, Collection<LevelChunk> all) {
        this.l = l; this.p = p;
        int a = 1 << 30, b = 1 << 30, c = -1 << 30, e = -1 << 30;
        for (LevelChunk q : all) { a = Math.min(a, q.getPos().x); b = Math.min(b, q.getPos().z); c = Math.max(c, q.getPos().x); e = Math.max(e, q.getPos().z); }
        x0 = a * 16; z0 = b * 16; w = (c - a + 1) * 16; d = (e - b + 1) * 16;
        base = new int[w * d]; kind = new byte[w * d];
        Map<Long, LevelChunk> in = new HashMap<>();
        for (LevelChunk q : all) in.put(Memo.key(q.getPos().x, q.getPos().z), q);
        for (int cz = b; cz <= e; cz++) for (int cx = a; cx <= c; cx++) {
            if (!in.containsKey(Memo.key(cx, cz))) continue;
            Cols k = p.cols(cx, cz);
            for (int z = cz * 16; z < cz * 16 + 16; z++) for (int x = cx * 16; x < cx * 16 + 16; x++) { int i = k.i(x, z), o = (z - z0) * w + x - x0; kind[o] = k.kind[i]; base[o] = Math.floorDiv(k.h2[i], 2); }
        }
        floating();
        for (int z = z0 + 1; z < z0 + d - 1; z++) for (int x = x0 + 1; x < x0 + w - 1; x++) {
            int o = (z - z0) * w + x - x0;
            if (kind[o] == 0) continue;
            rests(x, z, o); steps(x, z, o);
        }
    }

    private BlockState at(int x, int y, int z) { return l.getBlockState(m.set(x, y, z)); }

    private static boolean street(byte k) { return k != 0 && k != Cols.LOT && k != Cols.GREEN && k != Cols.PLAZA && k != Cols.LAWN; }

    private static boolean drive(byte k) { return k == Cols.LANE || k == Cols.ROAD || k == Cols.BRIDGE || k == Cols.TUNNEL; }

    private static String name(BlockState s) { return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath(); }

    /** Parte baja y alta de lo que se ve del bloque. */
    private static float[] shape(BlockState s) {
        return SHAPE.computeIfAbsent(s, k -> { var v = k.getShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO); return v.isEmpty() ? new float[]{0, 1} : new float[]{(float) v.min(Direction.Axis.Y), (float) v.max(Direction.Axis.Y)}; });
    }

    private static boolean low(BlockState s) { return s.getBlock() instanceof SlabBlock && s.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.BOTTOM; }

    /** Cuelga del techo o de una pared: no necesita suelo. */
    private static boolean hangs(BlockState s) {
        Block b = s.getBlock();
        return b instanceof LanternBlock && s.getValue(LanternBlock.HANGING) || b instanceof VineBlock || b instanceof WebBlock || b instanceof ChainBlock || b instanceof WallSignBlock || b instanceof WallTorchBlock || s.is(BlockTags.LEAVES) || shape(s)[0] > .4;
    }

    private void add(Map<String, Integer> n, String tag, String k, int x, int y, int z) {
        n.merge(k, 1, Integer::sum);
        List<String> q = where.computeIfAbsent(tag, o -> new ArrayList<>());
        if (q.size() < 400) q.add(k + "@" + x + "," + y + "," + z);
    }

    /** En las parcelas se separan los solares y patios de los edificios propios y de los de paquetes locales. */
    private void lot(String tag, int x, int y, int z, BlockState s) {
        plan2(x, z);
        String t = last.ref[last.i(x, z)] instanceof com.fallencities.plan.Lot o ? o.type.startsWith("pack:") ? "paquete" : o.type : "patio";
        lots.merge(tag, 1, Integer::sum);
        if (!t.equals("paquete")) add(own, tag + " parcela", t + ":" + name(s), x, y, z); else lots.merge(tag + " de paquete", 1, Integer::sum);
    }

    private static final String[] KIND = {"campo", "calzada", "acera", "parcela", "verde", "puente", "tunel", "carretera", "mediana", "plaza", "via", "viaducto", "cesped", "tubo"};

    /** Bloques sobre una losa baja y uniones de muros y rejas. */
    private void rests(int x, int z, int o) {
        for (int y = base[o] + 1; y < base[o] + HIGH; y++) {
            BlockState s = at(x, y, z);
            if (s.isAir()) continue;
            if (s.getBlock() instanceof WallBlock || s.getBlock() instanceof CrossCollisionBlock) {
                BlockState q = Block.updateFromNeighbourShapes(s, l, new BlockPos(x, y, z));
                if (q != s && street(kind[o])) add(join, "uniones", KIND[kind[o]] + ":" + name(s), x, y, z);
            }
            if (s.getBlock() instanceof BushBlock && !s.canSurvive(l, new BlockPos(x, y, z))) { if (street(kind[o])) add(plant, "sin tierra", KIND[kind[o]] + ":" + name(s), x, y, z); else lot("sin tierra", x, y, z, s); }
            if (!low(at(x, y - 1, z)) || hangs(s)) continue;
            if (street(kind[o])) add(slab, "losa", KIND[kind[o]] + ":" + name(s), x, y, z); else lot("losa", x, y, z, s);
        }
    }

    /** Altura de lo que se pisa, en medios bloques. */
    private int top(int x, int z, int o) {
        for (int y = base[o] + 2; y >= base[o] - 1; y--) {
            BlockState s = at(x, y, z);
            var c = s.getCollisionShape(l, new BlockPos(x, y, z));
            if (!c.isEmpty()) return y * 2 + (int) Math.round(c.max(Direction.Axis.Y) * 2);
        }
        return Integer.MIN_VALUE;
    }

    /** Escalones de bloque entero entre dos columnas vecinas de calzada, o entre calzada y acera. Según el plano, sin contar objetos ni escombros. */
    private void steps(int x, int z, int o) {
        if (!drive(kind[o]) && kind[o] != Cols.WALK) return;
        for (int k = 0; k < 2; k++) {
            int q = k == 0 ? o + 1 : o + w;
            if (!drive(kind[q]) && kind[q] != Cols.WALK) continue;
            int a = plan2(x, z), b = plan2(x + 1 - k, z + k), e = Math.abs(a - b);
            if (e < 2) continue;
            int ta = top(x, z, o), tb = top(x + 1 - k, z + k, q);
            if (Math.abs(ta - tb) >= 2) add(step, "escalones", KIND[kind[o]] + "-" + KIND[kind[q]] + ":" + e, x, base[o], z);
        }
    }

    private Cols last; // columnas del último chunk mirado
    private long lastKey = Long.MIN_VALUE;

    private int plan2(int x, int z) {
        long k = Memo.key(x >> 4, z >> 4);
        if (k != lastKey) { last = p.cols(x >> 4, z >> 4); lastKey = k; }
        int i = last.i(x, z);
        return last.h2[i] + (last.kind[i] == Cols.WALK ? 1 : 0);
    }

    /** Rellena desde el suelo por contacto real de caras; lo que no se alcanza está en el aire. */
    private void floating() {
        int H = HIGH - LOW, n = w * d * H;
        BlockState[] g = new BlockState[n];
        BitSet ok = new BitSet(n);
        ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            int o = z * w + x;
            if (kind[o] == 0) continue;
            for (int h = 0; h < H; h++) {
                BlockState s = at(x0 + x, base[o] + LOW + h, z0 + z);
                if (s.isAir() || !s.getFluidState().isEmpty() && s.getBlock() instanceof LiquidBlock) continue;
                int i = o * H + h;
                g[i] = s;
                boolean rim = x == 0 || z == 0 || x == w - 1 || z == d - 1;
                for (int k = 0; k < 4 && !rim; k++) rim = kind[(z + (k == 2 ? 1 : k == 3 ? -1 : 0)) * w + x + (k == 0 ? 1 : k == 1 ? -1 : 0)] == 0;
                if (h == 0 || h == H - 1 || rim) { ok.set(i); q.add(i); }
            }
        }
        while (!q.isEmpty()) {
            int i = q.poll(), o = i / H, h = i % H, x = o % w, z = o / w;
            BlockState s = g[i];
            boolean leaf = s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS);
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int c = -1; c <= 1; c++) {
                int sum = Math.abs(a) + Math.abs(b) + Math.abs(c);
                if (sum == 0 || sum > 1 && !leaf) continue;
                int nx = x + a, nz = z + b;
                if (nx < 0 || nz < 0 || nx >= w || nz >= d || kind[nz * w + nx] == 0) continue;
                int r = nz * w + nx, y = base[o] + h + c - base[r];
                if (y < 0 || y >= H) continue;
                int j = r * H + y;
                BlockState t = g[j];
                if (t == null || ok.get(j) || sum > 1 && !t.is(BlockTags.LEAVES) && !t.is(BlockTags.LOGS)) continue;
                if (a == 0 && b == 0) { // en vertical las caras tienen que tocarse; una alfombra o una planta no sostienen nada
                    float[] lo = shape(c > 0 ? s : t), hi = shape(c > 0 ? t : s);
                    boolean hung = c < 0 && hangs(t); // colgado de lo de arriba
                    if (!hung && (lo[1] < .9f || hi[0] > .1f)) continue;
                }
                ok.set(j); q.add(j);
            }
        }
        for (int i = 0; i < n; i++) if (g[i] != null && !ok.get(i)) {
            int o = i / H, x = x0 + o % w, z = z0 + o / w, y = base[o] + LOW + i % H;
            if (street(kind[o])) add(air, "aire", KIND[kind[o]] + ":" + name(g[i]), x, y, z); else lot("aire", x, y, z, g[i]);
        }
    }

    /** Relieve del campo a menos de 16 bloques de lo construido: pares de columnas vecinas, y cuántos con escalón de 1, de 2 o más. */
    private String slopes() {
        int[] far = new int[w * d], h = new int[w * d];
        Arrays.fill(far, 99);
        ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int o = 0; o < far.length; o++) if (kind[o] != 0) { far[o] = 0; q.add(o); }
        while (!q.isEmpty()) { int o = q.poll(); if (far[o] >= 16) continue; for (int k = 0; k < 4; k++) { int x = o % w + (k == 0 ? 1 : k == 1 ? -1 : 0), z = o / w + (k == 2 ? 1 : k == 3 ? -1 : 0); if (x >= 0 && z >= 0 && x < w && z < d && far[z * w + x] == 99) { far[z * w + x] = far[o] + 1; q.add(z * w + x); } } }
        for (int o = 0; o < far.length; o++) {
            h[o] = Integer.MIN_VALUE;
            if (kind[o] != 0 || far[o] > 16) continue;
            int x = x0 + o % w, z = z0 + o / w, y = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z);
            for (int n = 0; n < 60; n++, y--) { BlockState s = at(x, y, z); if (!s.getFluidState().isEmpty()) break; if (s.blocksMotion() && !s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES)) { h[o] = y; break; } }
        }
        int all = 0, one = 0, big = 0;
        for (int o = 0; o < far.length; o++) for (int k = 0; k < 2; k++) {
            int r = k == 0 ? o + 1 : o + w;
            if (r >= far.length || k == 0 && r % w == 0 || h[o] == Integer.MIN_VALUE || h[r] == Integer.MIN_VALUE) continue;
            int e = Math.abs(h[o] - h[r]); all++; if (e == 1) one++; if (e > 1) big++;
        }
        return all == 0 ? "sin campo" : String.format("%d pares, escalón de 1: %.1f %%, de 2 o más: %.2f %%", all, one * 100.0 / all, big * 100.0 / all);
    }

    private static int sum(Map<String, Integer> n) { return n.values().stream().mapToInt(i -> i).sum(); }

    private void report(boolean detail) {
        int st = 0, lt = 0;
        for (byte k : kind) if (street(k)) st++; else if (k != 0) lt++;
        System.out.println("DEV apoyo: " + st + " columnas de calle | sobre losa " + sum(slab) + ", en el aire " + sum(air) + ", plantas sin tierra " + sum(plant) + ", mal unidos " + sum(join) + ", escalones " + sum(step) + " | en " + lt + " de parcela " + lots + " | terreno " + slopes());
        System.out.println("DEV   losa " + slab + "\nDEV   aire " + air + "\nDEV   plantas " + plant + "\nDEV   uniones " + join + "\nDEV   escalones " + step + "\nDEV   parcelas propias " + own);
        if (detail) where.forEach((k, v) -> { Collections.shuffle(v, new Random(1)); System.out.println("DEV   donde " + k + " " + v.subList(0, Math.min(14, v.size()))); });
    }
}
