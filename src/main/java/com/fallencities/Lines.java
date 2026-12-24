package com.fallencities;

import com.fallencities.gen.RailCross;
import com.fallencities.gen.RailFell;
import com.fallencities.gen.RailPit;
import com.fallencities.plan.City;
import com.fallencities.plan.Cols;
import com.fallencities.plan.Convoy;
import com.fallencities.plan.Quarry;
import com.fallencities.plan.Rail;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Memo;
import com.fallencities.util.Rand;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackShape;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Lo que hacemos con la vía que ponen otros mods: pasos para nuestras carreteras, caballetes donde cruza una mina, trenes muertos
 * en apartaderos y trenes que circulan. Solo mira bloques. Cada chunk se trabaja una vez, recién generado, así que nunca toca lo que construya un jugador.
 */
@EventBusSubscriber(modid = FallenCities.ID)
final class Lines extends SavedData {
    /** Ticks que se dejan pasar tras generarse un chunk, para que la vía ajena esté puesta. */
    private static final int SETTLE = 60;
    /** Trenes en marcha a la vez en todo el mundo, y lado de la casilla que da como mucho uno. */
    private static final int TRAINS = 6, CELL = 10;
    /** Chunks a la redonda que hacen falta para saber qué vía hay cerca. */
    private static final int WIDE = 2;
    /** Bloques de relleno que se quitan por tick de una mina. */
    private static final int DIG = 2500;

    /** Chunks por trabajar; los que tienen vía ajena; casillas que ya dieron tren; torres retiradas. */
    private final LongOpenHashSet todo = new LongOpenHashSet(), rails = new LongOpenHashSet(), used = new LongOpenHashSet(), fell = new LongOpenHashSet();
    /** Chunks con un tren abandonado sobre la propia línea: los que circulan se dan la vuelta antes. */
    private final LongOpenHashSet shut = new LongOpenHashSet();
    private final Map<UUID, LineTrains.Run> runs = new LinkedHashMap<>();
    /** Un tramo recto por casilla, desde donde buscar sitio al tren. */
    private final Map<Long, BlockPos> anchors = new HashMap<>();

    /** Recién generados y a partir de qué tick se miran. */
    private static final Map<Long, Long> FRESH = new LinkedHashMap<>();
    private static final LongArrayFIFOQueue READY = new LongArrayFIFOQueue();
    private static final Map<Long, Integer> TRIES = new HashMap<>();
    private static LineTrains.Yard yard;
    private static long yardCell, tick;
    /** Peor tick de los arreglos, en nanosegundos, y lo que se ha hecho, para las pruebas. */
    static long worst;
    static final List<String> LOG = new ArrayList<>();
    /** Con qué frecuencia un chunk con vía recta deja un tren abandonado sobre ella. */
    static double stray = .03;

    private static Lines get(ServerLevel l) { return l.getDataStorage().computeIfAbsent(new Factory<>(Lines::new, (t, p) -> new Lines(t), DataFixTypes.LEVEL), "fallencities_lines"); }

    private Lines() {}

    private Lines(CompoundTag t) {
        for (long k : t.getLongArray("todo")) todo.add(k);
        for (long k : t.getLongArray("rails")) rails.add(k);
        for (long k : t.getLongArray("used")) used.add(k);
        for (long k : t.getLongArray("fell")) fell.add(k);
        for (long k : t.getLongArray("shut")) shut.add(k);
        CompoundTag r = t.getCompound("runs"), a = t.getCompound("anchors");
        for (String k : r.getAllKeys()) runs.put(UUID.fromString(k), new LineTrains.Run(r.getInt(k)));
        for (String k : a.getAllKeys()) anchors.put(Long.parseLong(k), BlockPos.of(a.getLong(k)));
    }

    @Override public CompoundTag save(CompoundTag t, HolderLookup.Provider p) {
        t.putLongArray("todo", todo.toLongArray());
        t.putLongArray("rails", rails.toLongArray());
        t.putLongArray("used", used.toLongArray());
        t.putLongArray("fell", fell.toLongArray());
        t.putLongArray("shut", shut.toLongArray());
        CompoundTag r = new CompoundTag(), a = new CompoundTag();
        runs.forEach((k, v) -> r.putInt(k.toString(), v.dir));
        anchors.forEach((k, v) -> a.putLong(k.toString(), v.asLong()));
        t.put("runs", r); t.put("anchors", a);
        return t;
    }

    /** ¿Pueden pasar por aquí los trenes que circulan? */
    private boolean open(double x, double z) { long k = ChunkPos.asLong((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4); return rails.contains(k) && !shut.contains(k); }

    /** Los trenes también pueden pasar por aquí: lo usa el enlace con la estación de la ciudad. */
    static void allow(ServerLevel l, Iterable<ChunkPos> chunks) {
        Lines d = get(l);
        WorldPlan plan = WorldPlan.of(l);
        for (ChunkPos p : chunks) {
            d.rails.add(p.toLong());
            LevelChunk c = l.getChunkSource().getChunkNow(p.x, p.z);
            if (plan != null && c != null) d.clear(l, plan, c, tracks(c, plan));
        }
        d.setDirty();
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent e) { FRESH.clear(); READY.clear(); TRIES.clear(); yard = null; }

    @SubscribeEvent
    static void loaded(ChunkEvent.Load e) {
        if (!Rail.LIVE || !(e.getLevel() instanceof ServerLevel l) || l.dimension() != ServerLevel.OVERWORLD || !(e.getChunk() instanceof LevelChunk c)) return;
        long k = c.getPos().toLong();
        if (e.isNewChunk()) FRESH.put(k, tick + SETTLE);
        else ready(c.getPos());
    }

    /** Al llegar un chunk puede completarse la vecindad de otros que esperaban. */
    private static void ready(ChunkPos p) { for (int i = -WIDE; i <= WIDE; i++) for (int j = -WIDE; j <= WIDE; j++) READY.enqueue(ChunkPos.asLong(p.x + i, p.z + j)); }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post e) {
        if (!Rail.LIVE) return;
        ServerLevel l = e.getServer().overworld();
        tick++;
        WorldPlan plan = WorldPlan.of(l);
        if (plan == null) return;
        Lines d = get(l);
        LineTrains.drive(d.runs, tick, d::open);
        long t0 = System.nanoTime();
        try { d.work(l, plan); } catch (Throwable x) { FallenCities.LOG.warn("[FallenCities] fallo junto a una vía ajena", x); }
        worst = Math.max(worst, System.nanoTime() - t0);
        t0 = System.nanoTime();
        try { d.trains(l); } catch (Throwable x) { FallenCities.LOG.warn("[FallenCities] no se pudo poner un tren en la línea", x); yard = null; }
        LineTrains.worstBuild = Math.max(LineTrains.worstBuild, System.nanoTime() - t0);
    }

    /* ---------- chunks ---------- */

    private void work(ServerLevel l, WorldPlan plan) {
        for (int n = 0; n < 6 && !FRESH.isEmpty(); n++) {
            var f = FRESH.entrySet().iterator().next();
            if (f.getValue() > tick) break;
            FRESH.remove(f.getKey());
            ChunkPos p = new ChunkPos(f.getKey());
            LevelChunk c = l.getChunkSource().getChunkNow(p.x, p.z);
            if (c == null) continue;
            List<int[]> own = Keep.holds(p.toLong()) ? List.of() : tracks(c, plan); // la de un recinto la quita Keep
            if (!own.isEmpty()) note(c, own);
            List<Quarry> pits = pits(plan, p);
            if (!own.isEmpty() || RailCross.any(plan.cols(p.x, p.z)) || pits == null || !pits.isEmpty()) { todo.add(p.toLong()); setDirty(); }
            ready(p);
        }
        for (int n = 0; n < 60 && !READY.isEmpty(); n++) {
            long k = READY.dequeueLong();
            if (!todo.contains(k)) continue;
            ChunkPos p = new ChunkPos(k);
            List<int[]> near = new ArrayList<>();
            boolean all = true;
            for (int i = -WIDE; i <= WIDE && all; i++) for (int j = -WIDE; j <= WIDE && all; j++) {
                LevelChunk c = l.getChunkSource().getChunkNow(p.x + i, p.z + j);
                if (c == null || FRESH.containsKey(c.getPos().toLong())) all = false;
                else if (rails.contains(c.getPos().toLong())) near.addAll(tracks(c, plan));
            }
            if (!all) continue;
            List<Quarry> pits = near.isEmpty() ? List.of() : pits(plan, p);
            if (pits == null) { FRESH.put(k, tick + SETTLE); continue; } // tras reiniciar, la mina aún se está planeando
            if (dig(l, plan, p, pits, near) < 0) { READY.enqueue(k); break; } // el resto, en el tick siguiente
            todo.remove(k);
            setDirty();
            LevelChunk c = l.getChunk(p.x, p.z);
            if (!fell.isEmpty()) RailFell.erase(l, c, plan, fell::contains);
            if (near.isEmpty()) continue;
            if (rails.contains(k)) clear(l, plan, c, near.stream().filter(r -> r[0] >> 4 == p.x && r[2] >> 4 == p.z).toList());
            Cols cols = plan.cols(p.x, p.z);
            int m = RailCross.any(cols) ? RailCross.run(l, c, plan, cols, near) : 0;
            if (m > 0 && LOG.size() < 200) LOG.add("cruce " + p.getMiddleBlockX() + " " + near.get(0)[1] + " " + p.getMiddleBlockZ() + " (" + m + ")");
            if (rails.contains(k) && !stranded(l, plan, c, near)) siding(l, plan, c, near);
            break; // uno por tick
        }
    }

    /** Minas cuyo cráter puede tocar ese chunk; null si aún no se sabe. */
    private static List<Quarry> pits(WorldPlan plan, ChunkPos p) {
        List<Quarry> l = plan.quarries.known(p.getMiddleBlockX(), p.getMiddleBlockZ(), 8);
        return l == null || l.isEmpty() ? l : l.stream().filter(q -> RailPit.touches(q, p.x, p.z)).toList();
    }

    /** Deja sobre caballetes la vía que cruza una mina. Negativo si queda relleno por quitar. */
    private static int dig(ServerLevel l, WorldPlan plan, ChunkPos p, List<Quarry> pits, List<int[]> near) {
        int n = 0;
        for (Quarry q : pits) {
            int m = RailPit.run(l, l.getChunk(p.x, p.z), q, near, DIG);
            if (m < 0) return -1;
            n += m;
        }
        if (n > 0 && LOG.size() < 200) LOG.add("mina " + p.getMiddleBlockX() + " " + near.get(0)[1] + " " + p.getMiddleBlockZ() + " (" + n + ")");
        return n;
    }

    /** Retira las torres, postes y pilares que han quedado sobre la vía de este chunk. Lo que caiga en chunks sin cargar se quita cuando lleguen. */
    private void clear(ServerLevel l, WorldPlan plan, LevelChunk c, List<int[]> own) {
        if (own.isEmpty()) return;
        for (RailFell.Thing o : RailFell.hits(l, c, plan, own)) {
            if (!fell.add(o.id())) continue;
            if (LOG.size() < 200) LOG.add(o.kind() + " " + o.x() + " " + o.y() + " " + o.z() + " retirado");
            for (int i = o.x0() >> 4; i <= o.x1() >> 4; i++) for (int j = o.z0() >> 4; j <= o.z1() >> 4; j++) {
                LevelChunk q = l.getChunkSource().getChunkNow(i, j);
                if (q == null || FRESH.containsKey(q.getPos().toLong())) todo.add(ChunkPos.asLong(i, j));
                else RailFell.erase(l, q, plan, k -> k == o.id());
            }
            setDirty();
        }
    }

    /** Bloques de vía ajena del chunk: ni del metro, ni de la estación, ni de un tren perdido. */
    static List<int[]> tracks(LevelChunk c, WorldPlan plan) {
        List<int[]> o = new ArrayList<>();
        LevelChunkSection[] ss = c.getSections();
        int bx = c.getPos().getMinBlockX(), bz = c.getPos().getMinBlockZ();
        for (int i = 0; i < ss.length; i++) {
            if (ss[i].hasOnlyAir() || !ss[i].maybeHas(RailCross::rail)) continue;
            int y0 = c.getSectionYFromSectionIndex(i) << 4;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                BlockState s = ss[i].getBlockState(x, y, z);
                if (RailCross.rail(s)) o.add(new int[]{bx + x, y0 + y, bz + z, !s.hasProperty(TrackBlock.SHAPE) ? 0 : s.getValue(TrackBlock.SHAPE) == TrackShape.XO ? 1 : s.getValue(TrackBlock.SHAPE) == TrackShape.ZO ? 2 : 0});
            }
        }
        if (o.isEmpty()) return o;
        Convoy v = plan.convoyNear(bx + 8, bz + 8);
        List<Rail> own = plan.railsNear(bx + 8, bz + 8, 16);
        City city = plan.cityNear(bx + 8, bz + 8, 0);
        o.removeIf(r -> {
            if (v != null && Math.abs(v.v(r[0], r[2])) < 2 && v.u(r[0], r[2]) >= v.from && v.u(r[0], r[2]) <= v.to) return true;
            BlockPos q = new BlockPos(r[0], r[1], r[2]);
            for (Rail k : own) if (k.owns(q)) return true;
            return city != null && !city.metro.isEmpty() && r[1] < city.surf(r[0], r[2]) - 12;
        });
        return o;
    }

    private void note(LevelChunk c, List<int[]> own) {
        rails.add(c.getPos().toLong());
        long cell = Memo.key(c.getPos().x << 4 >> CELL, c.getPos().z << 4 >> CELL);
        if (!anchors.containsKey(cell) && !used.contains(cell)) for (int[] r : own) if (r[3] != 0) { anchors.put(cell, new BlockPos(r[0], r[1], r[2])); break; }
        setDirty();
    }

    /** Alguna vez, un tren abandonado sobre la propia línea, donde es recta, llana y está despejada. Lejos de otros, de estaciones y de nuestras ciudades. */
    private boolean stranded(ServerLevel l, WorldPlan plan, LevelChunk c, List<int[]> near) {
        int cx = c.getPos().x, cz = c.getPos().z;
        long seed = Rand.hash(plan.seed ^ 0x51D3, cx, cz);
        Rand r = new Rand(seed);
        if (!FCConfig.TRAINS.get() || r.d() >= stray * FCConfig.CONVOY_CHANCE.get()) return false;
        int[] mid = near.stream().filter(o -> o[3] != 0 && o[0] >> 4 == cx && o[2] >> 4 == cz).findFirst().orElse(null);
        if (mid == null) return false;
        boolean ax = mid[3] == 1;
        List<Models.Part> parts = Models.train(r, r.i(20, 72), false);
        if (parts.isEmpty()) return false;
        int len = Models.length(parts), y = mid[1], a = ((ax ? cx : cz) << 4) + 8 - len / 2, v = ax ? mid[2] : mid[0];
        var on = new java.util.HashSet<Integer>();
        for (int[] o : near) if (o[1] == y && o[3] == mid[3] && (ax ? o[2] : o[0]) == v) on.add(ax ? o[0] : o[2]);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int u = a - 2; u <= a + len + 1; u++) {
            if (!on.contains(u)) return false; // curva, cuesta o cruce
            for (int q = -2; q <= 2; q++) for (int h = 1; h <= 5; h++) {
                BlockState s = l.getBlockState(p.set(ax ? u : v + q, y + h, ax ? v + q : u));
                if (!s.isAir() && !(s.canBeReplaced() && s.getFluidState().isEmpty())) return false;
            }
        }
        for (int i = -24; i <= 24; i++) for (int j = -24; j <= 24; j++) if (shut.contains(ChunkPos.asLong(cx + i, cz + j))) return false;
        for (int i = -WIDE; i <= WIDE; i++) for (int j = -WIDE; j <= WIDE; j++) for (var e : l.getChunk(cx + i, cz + j).getBlockEntities().values()) if (e instanceof com.simibubi.create.content.trains.station.StationBlockEntity) return false;
        int x = ax ? a : v, z = ax ? v : a;
        if (yard != null || LineTrains.anyNear(new net.minecraft.world.phys.Vec3(x, y, z), 260) || !Convoy.apart(plan, x, z)) return false;
        for (int i = -WIDE; i <= WIDE; i++) for (int j = -WIDE; j <= WIDE; j++) com.fallencities.gen.RailGen.stranded(l, l.getChunk(cx + i, cz + j), parts, ax, x, y, z, seed);
        for (int u = a - 4; u <= a + len + 4; u++) shut.add(ChunkPos.asLong((ax ? u : v) >> 4, (ax ? v : u) >> 4));
        anchors.values().removeIf(o -> !open(o.getX(), o.getZ()));
        setDirty();
        if (LOG.size() < 200) LOG.add("varado " + (ax ? a + len / 2 : v) + " " + y + " " + (ax ? v : a + len / 2) + " x=" + ax + " " + parts.size());
        return true;
    }

    /** De vez en cuando, un tren abandonado en una vía muerta paralela, del lado llano. */
    private void siding(ServerLevel l, WorldPlan plan, LevelChunk c, List<int[]> near) {
        int cx = c.getPos().x, cz = c.getPos().z;
        long seed = Rand.hash(plan.seed ^ 0x51D1, cx, cz);
        if (!FCConfig.TRAINS.get() || new Rand(seed).d() >= .03 * FCConfig.CONVOY_CHANCE.get()) return;
        int[] mid = near.stream().filter(r -> r[3] != 0 && r[0] >> 4 == cx && r[2] >> 4 == cz).findFirst().orElse(null);
        if (mid == null) return;
        boolean ax = mid[3] == 1;
        int lo = 999999, hi = -999999;
        for (int[] r : near) {
            if (r[1] != mid[1] || r[3] != mid[3]) return; // curva, cuesta o cruce
            int v = ax ? r[2] : r[0];
            lo = Math.min(lo, v); hi = Math.max(hi, v);
        }
        if (hi - lo > 12) return;
        for (int s = 0; s < 2; s++) {
            int side = (seed >> 9 & 1) == s ? 1 : -1, v = side > 0 ? hi + 9 : lo - 9;
            Convoy k = Convoy.beside(plan, ax ? (cx << 4) + 8 : v, ax ? v : (cz << 4) + 8, mid[1] - 1, ax, ax ? side : -side, 16 * WIDE + 7, seed);
            if (k == null || !free(l, plan, k, side)) continue;
            for (int i = -WIDE; i <= WIDE; i++) for (int j = -WIDE; j <= WIDE; j++) RailCross.siding(l, l.getChunk(cx + i, cz + j), k, plan.t.sea);
            if (LOG.size() < 200) LOG.add("apartadero " + k.x + " " + k.g + " " + k.z + " x=" + k.alongX + " " + k.cars.size());
            return;
        }
    }

    /** ¿Terreno natural y casi llano donde irá, sin carreteras, agua ni nada puesto? */
    private static boolean free(ServerLevel l, WorldPlan plan, Convoy k, int side) {
        for (int u = k.from; u <= k.to; u += 3) for (int v = -5; v <= 11; v += 4) {
            int x = k.bx(u, 0) + (k.alongX ? 0 : v * side), z = k.bz(u, 0) + (k.alongX ? v * side : 0), y = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, x, z) - 1;
            if (RailFell.stands(plan, x, z, 3)) return false;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y, z);
            while (y > k.g - 6 && (l.getBlockState(p).is(net.minecraft.tags.BlockTags.LOGS) || l.getBlockState(p).is(net.minecraft.tags.BlockTags.LEAVES) || l.getBlockState(p).isAir())) p.setY(--y);
            if (Math.abs(y - k.g) > 3 || !l.getFluidState(p.above()).isEmpty()) return false;
        }
        return true;
    }

    /* ---------- trenes ---------- */

    private void trains(ServerLevel l) {
        if (yard != null) {
            int r = yard.step(l);
            if (r == 0) return;
            if (r > 0) {
                LineTrains.Run run = new LineTrains.Run(1);
                var t = yard.launch(l, "Línea " + (1 + Math.floorMod(yardCell, 97)));
                runs.put(t.id, run);
                used.add(yardCell); anchors.remove(yardCell);
                setDirty();
                var v = t.carriages.get(0).getLeadingPoint().getPosition(t.graph);
                FallenCities.LOG.info("[FallenCities] tren de {} vagones en la línea, en {} {} {}", t.carriages.size(), (int) v.x, (int) v.y, (int) v.z);
            }
            yard = null;
            return;
        }
        if (tick % 40 != 7 || !FCConfig.TRAINS.get() || runs.size() >= TRAINS || anchors.isEmpty()) return;
        for (ServerPlayer p : l.players()) for (var e : anchors.entrySet()) {
            BlockPos at = e.getValue();
            long cell = e.getKey();
            if (Math.hypot(at.getX() - p.getX(), at.getZ() - p.getZ()) > 600 || !l.isLoaded(at)) continue;
            int n = TRIES.merge(cell, 1, Integer::sum);
            if (n % 8 != 1) continue; // cada 16 s
            Rand r = new Rand(Rand.hash(l.getSeed() ^ 0x11E, Memo.a(cell), Memo.b(cell)));
            if (!r.chance(.6)) { used.add(cell); anchors.remove(cell); setDirty(); return; }
            List<Models.Part> parts = Models.train(r, Models.LONGEST, true, 1, 6);
            if (parts.isEmpty()) return;
            Models.Part last = parts.get(parts.size() - 1);
            BlockState s = l.getBlockState(at);
            if (!s.hasProperty(TrackBlock.SHAPE)) { anchors.remove(cell); return; }
            TrackGraph[] g = new TrackGraph[1];
            var head = LineTrains.place(l, at, s.getValue(TrackBlock.SHAPE) == TrackShape.XO ? Direction.EAST : Direction.SOUTH, last.at() + last.car().len(), p.position(), this::open, g);
            if (head == null) return;
            yard = new LineTrains.Yard(parts, new BlockPos(p.blockPosition().getX(), l.getMaxBuildHeight() - 14, p.blockPosition().getZ()), g[0], head);
            yardCell = cell;
            return;
        }
    }

    /** Resumen para las pruebas. */
    static String state(ServerLevel l) {
        Lines d = get(l);
        return "chunks con vía " + d.rails.size() + ", por hacer " + d.todo.size() + ", nuevos " + FRESH.size() + ", anclas " + d.anchors.size() + ", trenes " + d.runs.size() + String.format(java.util.Locale.ROOT, "; peor tick: arreglos %.1f ms, montaje %.1f ms, conducción %.2f ms", worst / 1e6, LineTrains.worstBuild / 1e6, LineTrains.worstDrive / 1e6);
    }
}
