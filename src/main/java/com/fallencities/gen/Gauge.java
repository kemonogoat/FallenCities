package com.fallencities.gen;

import com.fallencities.build.B;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/**
 * Hueco que necesita un tren: 5 de ancho y 6 de alto a lo largo de toda la vía, sea recta, diagonal o curva. Lo que caiga dentro
 * (árboles, muros, arcos mal puestos, postes) se quita; el balasto, las señales y los andenes de una estación se quedan.
 */
public final class Gauge {
    public static final int HIGH = 6;
    private static final double HALF = 2.45, STEP = .85;

    /** Punto del eje de una vía. (x,z) en bloques, y = bloque de vía, top = altura a la que llega el carril, (dx,dz) = hacia dónde va. */
    public record Point(double x, int y, double z, int top, double dx, double dz) {}

    /** Algo que hacer en un bloque del gálibo. low = la capa de la propia vía, donde el balasto no estorba. */
    public interface Cell { void at(int x, int y, int z, boolean low); }

    /** Puntos de la vía de un chunk, con los de las curvas que nacen en él aunque se salgan. Solo los que cumplan keep. */
    public static List<Point> axis(ServerLevel l, LevelChunk c, java.util.function.Predicate<BlockPos> keep) {
        List<Point> o = new ArrayList<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        var ss = c.getSections();
        for (int i = 0; i < ss.length; i++) {
            if (ss[i].hasOnlyAir() || !ss[i].maybeHas(s -> s.getBlock() instanceof ITrackBlock)) continue;
            int y0 = c.getSectionYFromSectionIndex(i) << 4;
            for (int k = 0; k < 4096; k++) {
                BlockState s = ss[i].getBlockState(k & 15, k >> 8, k >> 4 & 15);
                if (!(s.getBlock() instanceof ITrackBlock t)) continue;
                p.set(c.getPos().getMinBlockX() + (k & 15), y0 + (k >> 8), c.getPos().getMinBlockZ() + (k >> 4 & 15));
                if (!keep.test(p)) continue;
                for (Vec3 a : t.getTrackAxes(l, p, s)) {
                    double h = Math.hypot(a.x, a.z);
                    if (h > .01) o.add(new Point(p.getX(), p.getY(), p.getZ(), p.getY() + (Math.abs(a.y) > .1 ? 1 : 0), a.x / h, a.z / h));
                }
            }
        }
        for (var e : c.getBlockEntities().entrySet()) if (e.getValue() instanceof TrackBlockEntity t && keep.test(e.getKey())) for (BezierConnection b : t.getConnections().values()) {
            int m = Math.max(2, (int) (b.getLength() * 2));
            Vec3 last = b.getPosition(0);
            for (int i = 1; i <= m; i++) {
                Vec3 v = b.getPosition(i / (double) m);
                double h = Math.hypot(v.x - last.x, v.z - last.z);
                if (h > .01) o.add(new Point(v.x - .5, (int) Math.floor(v.y + .05), v.z - .5, (int) Math.floor(v.y + .7), (v.x - last.x) / h, (v.z - last.z) / h));
                last = v;
            }
        }
        return o;
    }

    /** ¿Entra esa columna en el hueco del tren? */
    static boolean in(Point p, int x, int z) {
        double ex = x - p.x, ez = z - p.z;
        return Math.abs(ex * p.dz - ez * p.dx) <= HALF && Math.abs(ex * p.dx + ez * p.dz) <= STEP;
    }

    /** Recorre, dentro de un chunk, los bloques del hueco. */
    public static void each(LevelChunk c, List<Point> pts, Cell f) {
        int x0 = c.getPos().getMinBlockX(), z0 = c.getPos().getMinBlockZ();
        java.util.Map<Integer, int[]> by = new java.util.HashMap<>(); // columna y altura -> {primera, última}: dos vías pueden ir una sobre otra
        for (Point p : pts) {
            if (p.x < x0 - 4 || p.z < z0 - 4 || p.x > x0 + 19 || p.z > z0 + 19) continue;
            for (int x = Math.max(x0, (int) Math.floor(p.x) - 3); x <= Math.min(x0 + 15, (int) Math.ceil(p.x) + 3); x++) for (int z = Math.max(z0, (int) Math.floor(p.z) - 3); z <= Math.min(z0 + 15, (int) Math.ceil(p.z) + 3); z++) {
                if (!in(p, x, z)) continue;
                int k = (z - z0) * 16 + x - x0;
                int[] r = by.computeIfAbsent(k | Math.floorDiv(p.y, 12) + 64 << 8, q -> new int[]{p.y, p.top + HIGH - 1});
                r[0] = Math.min(r[0], p.y); r[1] = Math.max(r[1], p.top + HIGH - 1);
            }
        }
        by.forEach((k, r) -> { for (int y = r[0]; y <= r[1]; y++) f.at(x0 + (k & 15), y, z0 + (k >> 4 & 15), y == r[0]); });
    }

    /** ¿Estorba ahí ese bloque? */
    public static boolean blocks(BlockState s, boolean low) {
        if (s.isAir() || RailCross.rail(s) || !s.getFluidState().isEmpty() && !s.blocksMotion()) return false;
        var id = BuiltInRegistries.BLOCK.getKey(s.getBlock());
        if (id.getNamespace().equals("create") && id.getPath().startsWith("track_") || id.getPath().contains("semaphore") || id.getPath().contains("station")) return false;
        if (!low) return !s.is(BlockTags.SNOW);
        var shape = s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        return !shape.isEmpty() && shape.max(Direction.Axis.Y) > .55;
    }

    /** Junto a una estación ajena puede haber andén pegado a la vía. */
    public static boolean near(List<BlockPos> stops, int x, int z) { for (BlockPos s : stops) if (Math.abs(s.getX() - x) + Math.abs(s.getZ() - z) < 48) return true; return false; }

    public static List<BlockPos> stops(LevelChunk c) {
        List<BlockPos> o = new ArrayList<>();
        for (var e : c.getBlockEntities().values()) if (e instanceof StationBlockEntity) o.add(e.getBlockPos());
        return o;
    }

    /** ¿Es terreno o vegetación? Junto a una estación ajena solo se quita eso, para no romper sus andenes. */
    private static boolean wild(BlockState s) { return s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.canBeReplaced() || RailCross.natural(s); }

    public static boolean clean(BlockState s, boolean low, List<BlockPos> stops, int x, int z) { return !blocks(s, low) || !wild(s) && near(stops, x, z); }

    /**
     * Vacía el hueco del tren dentro de un chunk ya activo. No mueve a los vecinos: ni agua, ni arena, ni la red de vías.
     * Con stops null hay un tren esperando ahí y solo se quita la vegetación. Devuelve cuántos bloques quitó.
     */
    public static int clear(ServerLevel l, LevelChunk c, List<Point> pts, List<BlockPos> stops) {
        W w = new W(l, c);
        int[] n = {0};
        List<BlockPos> logs = new ArrayList<>();
        java.util.Set<Long> gone = new java.util.HashSet<>();
        each(c, pts, (x, y, z, low) -> {
            BlockState s = w.get(x, y, z);
            if (stops == null ? !(s.is(BlockTags.LEAVES) || s.is(BlockTags.REPLACEABLE_BY_TREES)) || !blocks(s, low) : clean(s, low, stops, x, z)) return;
            if (s.is(BlockTags.LOGS)) logs.add(new BlockPos(x, y, z));
            if (s.hasBlockEntity()) c.removeBlockEntity(new BlockPos(x, y, z)); // sin esto un barril soltaría su botín
            w.set(x, y, z, B.AIR);
            gone.add(BlockPos.asLong(x, y, z));
            n[0]++;
        });
        for (BlockPos p : logs) fell(l, p);
        // lo que queda alrededor no debe caerse ni inundar el hueco cuando algo lo despierte
        for (long k : gone) for (Direction d : Direction.values()) if (d != Direction.DOWN) {
            BlockPos q = BlockPos.of(k).relative(d);
            BlockState s = w.get(q.getX(), q.getY(), q.getZ());
            if (d == Direction.UP && s.getBlock() instanceof FallingBlock) w.set(q.getX(), q.getY(), q.getZ(), B.s(s.is(BlockTags.SAND) ? "sandstone" : "stone"));
            else if (s.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) w.set(q.getX(), q.getY(), q.getZ(), "stone_bricks");
        }
        return n[0];
    }

    /** Un árbol sin medio tronco no se tiene: se va entero, copa incluida. Una cabaña, sin hojas, se queda. */
    static void fell(ServerLevel l, BlockPos from) {
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(from); seen.add(from);
        java.util.Set<BlockPos> leaves = new java.util.HashSet<>();
        while (!q.isEmpty() && seen.size() < 300) {
            BlockPos p = q.poll();
            for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
                BlockPos o = p.offset(x, y, z);
                if (seen.contains(o) || Math.abs(o.getX() - from.getX()) > 9 || Math.abs(o.getZ() - from.getZ()) > 9) continue;
                BlockState s = at(l, o);
                if (s.is(BlockTags.LOGS)) { seen.add(o); q.add(o); } else if (s.is(BlockTags.LEAVES)) leaves.add(o);
            }
        }
        if (leaves.size() < 4) return;
        // las hojas que no toque otro tronco
        java.util.Set<BlockPos> out = new java.util.HashSet<>(leaves);
        ArrayDeque<BlockPos> r = new ArrayDeque<>(leaves);
        while (!r.isEmpty() && out.size() < 900) { BlockPos p = r.poll(); for (Direction d : Direction.values()) { BlockPos o = p.relative(d); if (!out.contains(o) && o.distManhattan(from) < 26 && seen.stream().anyMatch(k -> k.distManhattan(o) <= 4) && at(l, o).is(BlockTags.LEAVES)) { out.add(o); r.add(o); } } }
        for (BlockPos o : out) { boolean other = false; for (int k = 0; k < 27 && !other; k++) { BlockPos t = o.offset(k % 3 - 1, k / 3 % 3 - 1, k / 9 - 1); other = !seen.contains(t) && at(l, t).is(BlockTags.LOGS); } if (!other) air(l, o); }
        for (BlockPos o : seen) air(l, o);
        for (BlockPos o : seen) if (at(l, o.above()).is(BlockTags.SNOW)) air(l, o.above());
    }

    private static BlockState at(ServerLevel l, BlockPos p) { LevelChunk c = l.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4); return c == null ? B.AIR : c.getBlockState(p); }

    private static void air(ServerLevel l, BlockPos p) { if (l.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) != null) l.setBlock(p, B.AIR, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); }

    private Gauge() {}
}
