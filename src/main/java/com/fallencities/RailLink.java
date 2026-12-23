package com.fallencities;

import com.fallencities.build.B;
import com.fallencities.plan.Terminal;
import com.fallencities.plan.Rail;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackShape;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

/**
 * Une la vía que sale de una estación con la que otro mod haya puesto cerca de su final. Solo mira bloques de vía: no usa
 * clases de esos mods, así que da igual cuál sea o que cambie de versión. Se intenta con los chunks ya cargados.
 */
final class RailLink extends SavedData {
    /** Hasta dónde se busca vía ajena, contado desde el final de la nuestra, y a los lados. */
    private static final int REACH = 260, SIDE = 190;
    /** Radio de las curvas de 90 grados. */
    private static final int BEND = 11;

    private final CompoundTag done;
    private static final Map<BlockPos, Plan> LAST = new HashMap<>();
    private static final Map<BlockPos, Job> JOBS = new HashMap<>();

    private RailLink(CompoundTag t) { done = t; }

    private static RailLink get(ServerLevel l) {
        return l.getDataStorage().computeIfAbsent(new Factory<>(() -> new RailLink(new CompoundTag()), (t, p) -> new RailLink(t.getCompound("done")), DataFixTypes.LEVEL), "fallencities_links");
    }

    @Override public CompoundTag save(CompoundTag t, HolderLookup.Provider p) { t.put("done", done); return t; }

    static void clear() { LAST.clear(); JOBS.clear(); }

    /** Cada 100 ticks. */
    static void tick(ServerLevel l, WorldPlan plan) {
        Set<Rail> near = new HashSet<>();
        for (ServerPlayer p : l.players()) {
            Rail r = plan.railReady(p.getBlockX(), p.getBlockZ(), REACH);
            if (r != null && Math.hypot(r.stub().getX() - p.getX(), r.stub().getZ() - p.getZ()) < REACH) near.add(r);
        }
        for (Rail r : near) {
            BlockPos k = r.stub();
            if (JOBS.containsKey(k) || get(l).done.contains(key(k))) continue;
            Plan now = search(l, r), old = LAST.put(k, now);
            // dos veces seguidas lo mismo: la vía ajena ya no está a medio poner
            if (now != null && old != null && now.to.equals(old.to)) JOBS.put(k, new Job(r, now));
        }
    }

    /** Cada tick: obras en marcha, a trozos. */
    static void work(ServerLevel l) {
        if (JOBS.isEmpty()) return;
        JOBS.entrySet().removeIf(e -> {
            try { if (!e.getValue().step(l)) return false; } catch (Throwable x) { FallenCities.LOG.warn("[FallenCities] no se pudo unir la vía de {}", e.getValue().r.city.name, x); }
            RailLink d = get(l);
            d.done.putString(key(e.getKey()), e.getValue().plan.to.toShortString());
            d.setDirty();
            return true;
        });
    }

    private static String key(BlockPos p) { return p.getX() + "," + p.getZ(); }

    /* ---------- trazado ---------- */

    /** Enlace pensado: tramos rectos {f0, q0, f1, q1, y}, curvas y puntos del eje {x, y, z}. */
    private static final class Plan {
        final Terminal h;
        final List<int[]> straight = new ArrayList<>();
        final List<BezierConnection> curves = new ArrayList<>();
        BlockPos to;
        /** Posición y sentido actuales mientras se traza: df, dq en {-1, 0, 1}. */
        int f, q, y, df = 1, dq, len;

        Plan(Terminal h, int f, int q, int y) { this.h = h; this.f = f; this.q = q; this.y = y; }

        BlockPos pos(int f, int q, int y) { return new BlockPos(h.x(f, q), y, h.z(f, q)); }

        Vec3 way(int f, int q, int s) { return new Vec3(s * (f * h.dx() - q * h.dz()), 0, s * (f * h.dz() + q * h.dx())); }

        /** Avanza n bloques en recto subiendo dy, con cuestas de 1:7 o más suaves. False si no cabe. */
        boolean ahead(int n, int dy) {
            if (n < 0) return false;
            int k = (Math.abs(dy) + 3) / 4, need = 0;
            int[] d = new int[k];
            for (int i = 0, left = dy; i < k; i++) { d[i] = Math.max(-4, Math.min(4, left)); left -= d[i]; need += ramp(d[i]) + 2; }
            if (need > n) return false;
            for (int e : d) { turn(ramp(e), 0, e, df, dq); go(2); }
            go(n - need);
            return true;
        }

        private static int ramp(int d) { return Math.max(12, Math.abs(d) * 7); }

        private void go(int n) { straight.add(new int[]{f, q, f + df * n, q + dq * n, y}); f += df * n; q += dq * n; len += n; }

        /** Curva: a hacia delante y b hacia la derecha, saliendo en el sentido (ef, eq). */
        void turn(int a, int b, int dy, int ef, int eq) {
            int nf = f + df * a - dq * b, nq = q + dq * a + df * b;
            BezierConnection c = Rail.bend(pos(f, q, y), pos(nf, nq, y + dy), way(df, dq, 1), way(ef, eq, -1));
            curves.add(c);
            f = nf; q = nq; y += dy; df = ef; dq = eq; len += (int) c.getLength();
        }

        void quarter(int side) { turn(BEND, BEND * side, 0, -dq * side, df * side); }

        /** Cambio de vía de u bloques hacia side. */
        void shift(int u, int side) { turn(Math.max(10, (int) Math.ceil(u * 2.3)), u * side, 0, df, dq); }

        List<double[]> axis() {
            List<double[]> l = new ArrayList<>();
            for (int[] s : straight) { int n = Math.max(Math.abs(s[2] - s[0]), Math.abs(s[3] - s[1])); for (int i = 0; i <= n; i++) { int a = s[0] + Integer.signum(s[2] - s[0]) * i, b = s[1] + Integer.signum(s[3] - s[1]) * i; l.add(new double[]{h.x(a, b), s[4], h.z(a, b)}); } }
            for (BezierConnection c : curves) { int m = (int) (c.getLength() * 1.4) + 1; for (int i = 0; i <= m; i++) { Vec3 v = c.getPosition(i / (double) m); l.add(new double[]{v.x - .5, v.y, v.z - .5}); } }
            return l;
        }
    }

    private static Plan search(ServerLevel l, Rail r) {
        Terminal h = r.h;
        BlockPos stub = r.stub();
        int f0 = h.f(stub.getX(), stub.getZ()), q0 = h.q(stub.getX(), stub.getZ());
        // vías rectas ajenas: posición -> si va en nuestro sentido
        Map<BlockPos, Boolean> found = new HashMap<>();
        int ax = h.x(f0 - 60, q0 - SIDE), az = h.z(f0 - 60, q0 - SIDE), bx = h.x(f0 + REACH, q0 + SIDE), bz = h.z(f0 + REACH, q0 + SIDE);
        for (int cx = Math.min(ax, bx) >> 4; cx <= Math.max(ax, bx) >> 4; cx++) for (int cz = Math.min(az, bz) >> 4; cz <= Math.max(az, bz) >> 4; cz++) {
            LevelChunk c = l.getChunkSource().getChunkNow(cx, cz);
            if (c == null) continue;
            LevelChunkSection[] ss = c.getSections();
            for (int i = 0; i < ss.length; i++) {
                if (ss[i].hasOnlyAir() || !ss[i].maybeHas(s -> s.getBlock() instanceof ITrackBlock)) continue;
                int y0 = c.getSectionYFromSectionIndex(i) << 4;
                for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                    BlockState s = ss[i].getBlockState(x, y, z);
                    if (!(s.getBlock() instanceof ITrackBlock) || !s.hasProperty(TrackBlock.SHAPE) || !s.hasProperty(TrackBlock.HAS_BE)) continue;
                    TrackShape t = s.getValue(TrackBlock.SHAPE);
                    BlockPos p = new BlockPos((cx << 4) + x, y0 + y, (cz << 4) + z);
                    if ((t == TrackShape.XO || t == TrackShape.ZO) && !r.owns(p)) found.put(p, t == TrackShape.XO == (h.dx() != 0));
                }
            }
        }
        if (found.isEmpty()) return null;
        Set<Integer> heights = new HashSet<>();
        found.keySet().forEach(p -> heights.add(p.getY()));
        Plan best = null;
        double top = 1e9;
        for (int y : heights) for (int d = 0; d <= REACH - 30; d += 2) for (int kind = 0; kind < 3; kind++) for (int s = -1; s <= 1; s += 2) {
            if (d > top) break;
            for (Plan p : routes(h, f0, q0, stub.getY(), y, d, kind, s, found)) {
                if (p.len >= top) continue;
                double v = p.len + cost(l, r, p, found.keySet());
                if (v < top) { top = v; best = p; }
            }
        }
        return best;
    }

    /**
     * Enlaces que empiezan con d bloques rectos. kind 0 = media vuelta de 90 grados a una vía que cruza; 1 = cambio de vía a una
     * paralela cercana; 2 = dos curvas de 90 hasta una paralela lejana.
     */
    private static List<Plan> routes(Terminal h, int f, int q, int y0, int y, int d, int kind, int s, Map<BlockPos, Boolean> found) {
        List<Plan> out = new ArrayList<>();
        if (kind == 0) {
            Plan p = new Plan(h, f, q, y0);
            if (!p.ahead(d, y - y0)) return out;
            p.quarter(s);
            for (int i = 0; i <= 60; i++) if (Boolean.FALSE.equals(found.get(p.pos(p.f, p.q + s * i, y)))) { if (i > 0) p.go(i - 1); return end(out, p, p.pos(p.f, i > 0 ? p.q + s : p.q, y)); }
        } else if (kind == 1) for (int u = 0; u <= 12; u++) {
            if (u == 1 || u == 0 && s > 0) continue;
            Plan p = new Plan(h, f, q, y0);
            if (!p.ahead(d, y - y0)) return out;
            if (u > 0) p.shift(u, s);
            BlockPos k = p.pos(u > 0 ? p.f : p.f + 1, p.q, y);
            if (Boolean.TRUE.equals(found.get(k))) end(out, p, k);
        } else for (int far = 2 * BEND; far <= SIDE; far++) {
            int e = f + d + 2 * BEND; // donde se posa la segunda curva
            if (!Boolean.TRUE.equals(found.get(new BlockPos(h.x(e, q + s * far), y, h.z(e, q + s * far))))) continue;
            Plan p = new Plan(h, f, q, y0);
            if (p.ahead(d, y - y0)) p.quarter(s);
            else { // la cuesta, en el tramo de lado
                p = new Plan(h, f, q, y0);
                p.ahead(d, 0);
                p.quarter(s);
                if (!p.ahead(far - 2 * BEND, y - y0)) continue;
            }
            int left = far - Math.abs(p.q - q) - BEND;
            if (left > 0) p.go(left);
            p.quarter(-s);
            end(out, p, p.pos(p.f, p.q, y));
        }
        return out;
    }

    private static List<Plan> end(List<Plan> l, Plan p, BlockPos to) { p.to = to; l.add(p); return l; }

    /** Cuánto estorba lo que hay en el camino; infinito si corta otras vías o pisa chunks sin cargar. */
    private static double cost(ServerLevel l, Rail r, Plan p, Set<BlockPos> foreign) {
        double v = p.curves.size() * 6;
        for (double[] a : p.axis()) {
            int x = (int) Math.round(a[0]), y = (int) Math.floor(a[1] + .01), z = (int) Math.round(a[2]);
            LevelChunk c = l.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (c == null) return 1e9;
            boolean near = Math.max(Math.abs(x - p.to.getX()), Math.abs(z - p.to.getZ())) < 14;
            for (int i = -1; i <= 3; i++) {
                BlockState s = c.getBlockState(new BlockPos(x, y + i, z));
                if (s.getBlock() instanceof ITrackBlock) { if (!near && !r.owns(new BlockPos(x, y + i, z))) return 1e9; }
                else if (i >= 0 && !free(s)) v += s.hasBlockEntity() ? 30 : natural(s) ? .15 : 4;
            }
            BlockState g = c.getBlockState(new BlockPos(x, y - 6, z));
            if (free(g)) v += .5;
        }
        return v;
    }

    private static boolean free(BlockState s) { return s.isAir() || s.canBeReplaced() || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS); }

    private static boolean natural(BlockState s) { return s.is(BlockTags.DIRT) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.SAND) || s.is(BlockTags.TERRACOTTA) || s.is(BlockTags.SNOW) || s.is(net.minecraft.world.level.block.Blocks.GRAVEL) || s.is(net.minecraft.world.level.block.Blocks.SANDSTONE); }

    /* ---------- obra ---------- */

    private static final class Job {
        final Rail r;
        final Plan plan;
        final List<double[]> axis;
        final Set<ChunkPos> chunks = new LinkedHashSet<>();
        /** Columnas pendientes: x, z, altura de la vía y distancia al eje. */
        final List<double[]> cols = new ArrayList<>();
        int at, wait;

        Job(Rail r, Plan p) {
            this.r = r; plan = p; axis = p.axis();
            Map<Long, double[]> m = new java.util.LinkedHashMap<>();
            for (double[] a : axis) {
                int x = (int) Math.round(a[0]), z = (int) Math.round(a[2]);
                for (int i = -8; i <= 8; i += 8) for (int j = -8; j <= 8; j += 8) chunks.add(new ChunkPos(x + i >> 4, z + j >> 4));
                for (int i = -7; i <= 7; i++) for (int j = -7; j <= 7; j++) {
                    double d = Math.hypot(x + i - a[0], z + j - a[2]);
                    double[] o = m.get(com.fallencities.util.Memo.key(x + i, z + j));
                    if (d <= 7 && (o == null || d < o[3])) m.put(com.fallencities.util.Memo.key(x + i, z + j), new double[]{x + i, z + j, a[1], d});
                }
            }
            cols.addAll(m.values());
        }

        /** Devuelve true al acabar. */
        boolean step(ServerLevel l) {
            if (at == 0 || at >= cols.size()) {
                // primero, nuestra línea apuntada en la red: así Create no la recorre al unirla
                chunks.forEach(p -> l.getChunkSource().addRegionTicket(Trains.RAILS, p, 0, p));
                for (ChunkPos p : chunks) if (l.getChunkSource().getChunkNow(p.x, p.z) == null) return ++wait > 1200;
                if (!Trains.rails(l, r.chunks(), at == 0 ? List.of(r.first()) : List.of())) return ++wait > 1200;
            }
            for (int n = 0; n < 120 && at < cols.size(); n++, at++) column(l, cols.get(at));
            if (at < cols.size()) return false;
            tracks(l);
            FallenCities.LOG.info("[FallenCities] la vía de {} queda unida a la red en {} ({} bloques)", r.city.name, plan.to.toShortString(), plan.len);
            return true;
        }

        private void column(ServerLevel l, double[] c) {
            int x = (int) c[0], z = (int) c[1], h2 = (int) Math.floor(2 * (c[2] - 1) + .01), y = Math.floorDiv(h2, 2);
            double d = c[3];
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            if (l.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) return;
            boolean core = d <= Rail.HW;
            // junto a la vía ajena no se toca nada suyo
            boolean theirs = Math.max(Math.abs(x - plan.to.getX()), Math.abs(z - plan.to.getZ())) < 16;
            int up = core ? 5 : (int) (d - Rail.HW) + 1;
            for (int i = core ? 1 : up; i <= (core ? 5 : up + 5); i++) {
                BlockState s = l.getBlockState(p.set(x, y + i, z));
                if (s.isAir() || s.getBlock() instanceof ITrackBlock || theirs && !free(s) && !natural(s) || !core && !natural(s) && !free(s)) continue;
                if (!core && i > up + 3 && natural(s)) break;
                l.setBlock(p, B.AIR, Block.UPDATE_CLIENTS);
            }
            int top = core ? y : y - (int) Math.ceil(d - Rail.HW);
            BlockState own = l.getBlockState(p.set(x, top, z));
            if (core) {
                if (own.getBlock() instanceof ITrackBlock || theirs && !free(own) && !natural(own)) return;
                l.setBlock(p, d < 2.4 ? B.mix("andesite*4,cobblestone*2,tuff*2,stone").at(r.seed, x, y, z) : B.s("coarse_dirt"), Block.UPDATE_CLIENTS);
                if ((h2 & 1) != 0 && l.getBlockState(p.set(x, y + 1, z)).isAir()) l.setBlock(p, B.s("andesite_slab"), Block.UPDATE_CLIENTS);
            } else if (free(own)) l.setBlock(p, B.s("grass_block"), Block.UPDATE_CLIENTS);
            else return;
            // terraplén hasta el suelo, o pilas si queda muy alto
            int deep = 0;
            while (deep < 40 && free(l.getBlockState(p.set(x, top - 1 - deep, z)))) deep++;
            boolean pier = d < 1.5 && Math.floorMod(x + z, 9) < 2;
            for (int i = 1; i <= deep; i++) if (deep <= 9 || i == 1 && core || pier) l.setBlock(p.set(x, top - i, z), deep > 9 ? B.s(Rand.at(r.seed, x, top - i, z) < .7 ? "bricks" : "stone_bricks") : B.s("dirt"), Block.UPDATE_CLIENTS);
            else if (!core) { l.setBlock(p.set(x, top, z), B.AIR, Block.UPDATE_CLIENTS); break; }
        }

        private void tracks(ServerLevel l) {
            for (int[] s : plan.straight) {
                int n = Math.max(Math.abs(s[2] - s[0]), Math.abs(s[3] - s[1])), a = Integer.signum(s[2] - s[0]), b = Integer.signum(s[3] - s[1]);
                for (int i = 0; n > 0 && i <= n; i++) put(l, plan.pos(s[0] + a * i, s[1] + b * i, s[4]), (a != 0) == (plan.h.dx() != 0));
            }
            for (BezierConnection c : plan.curves) {
                BlockPos p = c.bePositions.getFirst(), q = c.bePositions.getSecond();
                TrackBlockEntity a = end(l, p, c.axes.getFirst()), b = end(l, q, c.axes.getSecond());
                if (a == null || b == null) continue;
                a.addConnection(c);
                b.addConnection(c.secondary());
            }
        }

        private static void put(ServerLevel l, BlockPos p, boolean x) {
            if (l.getBlockState(p).getBlock() instanceof ITrackBlock) return;
            l.setBlock(p, B.s("create:track[shape=" + (x ? "xo" : "zo") + "]"), Block.UPDATE_ALL);
        }

        private static TrackBlockEntity end(ServerLevel l, BlockPos p, Vec3 axis) {
            put(l, p, Math.abs(axis.x) > .5);
            BlockState s = l.getBlockState(p);
            if (!s.getValue(TrackBlock.HAS_BE)) l.setBlock(p, s.setValue(TrackBlock.HAS_BE, true), Block.UPDATE_ALL);
            return l.getBlockEntity(p) instanceof TrackBlockEntity t ? t : null;
        }
    }
}
