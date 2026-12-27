package com.fallencities;

import com.fallencities.gen.Gauge;
import com.fallencities.gen.RailCross;
import com.fallencities.gen.RailFell;
import com.fallencities.gen.RailPit;
import com.fallencities.plan.City;
import com.fallencities.plan.Cols;
import com.fallencities.plan.Convoy;
import com.fallencities.plan.Crossing;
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
 * Lo que hacemos con la vía que ponen otros mods: pasos a nivel en nuestras carreteras, el hueco del tren despejado, caballetes
 * donde cruza una mina, trenes muertos en apartaderos y trenes que circulan. También repasa el hueco de nuestra propia línea. Solo mira bloques. Cada chunk se trabaja una vez, recién generado, así que nunca toca lo que construya un jugador.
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
    /** Chunks ya trabajados a los que después les ha llegado una rampa o el hueco de una vía vecina. */
    private final LongOpenHashSet again = new LongOpenHashSet();
    /** Chunks de nuestra línea que aún no se han podido despejar porque faltaban vecinos. */
    private final LongOpenHashSet late = new LongOpenHashSet();
    /** Cruces con nuestras carreteras, por carretera: una vez decididos no cambian, para que todos los chunks hagan la misma rampa. */
    private final Map<Long, List<Crossing>> cross = new HashMap<>();
    /** Chunks con un tren abandonado sobre la propia línea, de versiones anteriores: los que circulan se dan la vuelta antes. */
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
    /** Un chunk donde alguien ha vivido más que esto, en ticks, ya no se rehace. */
    private static final int LIVED = 36000;
    /** Vía de los chunks mirados hace poco. */
    private static final Map<Long, Seen> SEEN = new HashMap<>();

    /** Vía ajena de un chunk: bloques, puntos del eje (también los de las curvas que nacen en él) y estaciones. */
    private record Seen(List<int[]> rails, List<Gauge.Point> axis, List<BlockPos> stops, long until) {}

    private static Lines get(ServerLevel l) { return l.getDataStorage().computeIfAbsent(new Factory<>(Lines::new, (t, p) -> new Lines(t), DataFixTypes.LEVEL), "fallencities_lines"); }

    private Lines() {}

    private Lines(CompoundTag t) {
        for (long k : t.getLongArray("todo")) todo.add(k);
        for (long k : t.getLongArray("rails")) rails.add(k);
        for (long k : t.getLongArray("used")) used.add(k);
        for (long k : t.getLongArray("fell")) fell.add(k);
        for (long k : t.getLongArray("shut")) shut.add(k);
        for (long k : t.getLongArray("again")) again.add(k);
        for (long k : t.getLongArray("late")) late.add(k);
        for (Tag c : t.getList("cross", Tag.TAG_COMPOUND)) { Crossing q = Crossing.load((CompoundTag) c); cross.computeIfAbsent(q.road(), k -> new ArrayList<>()).add(q); }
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
        t.putLongArray("again", again.toLongArray());
        t.putLongArray("late", late.toLongArray());
        net.minecraft.nbt.ListTag x = new net.minecraft.nbt.ListTag();
        for (List<Crossing> q : cross.values()) for (Crossing c : q) x.add(c.save());
        t.put("cross", x);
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
            if (plan == null || c == null) continue;
            d.clear(l, plan, c, tracks(c, plan));
            cleared += Gauge.clear(l, c, Gauge.axis(l, c, foreign(plan, p)), Gauge.stops(c));
        }
        d.setDirty();
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent e) { FRESH.clear(); READY.clear(); TRIES.clear(); SEEN.clear(); yard = null; }

    @SubscribeEvent
    static void loaded(ChunkEvent.Load e) {
        if (!(e.getLevel() instanceof ServerLevel l) || l.dimension() != ServerLevel.OVERWORLD || !(e.getChunk() instanceof LevelChunk c)) return;
        long k = c.getPos().toLong();
        if (e.isNewChunk()) FRESH.put(k, tick + SETTLE);
        else if (Rail.LIVE) ready(c.getPos());
    }

    /** Al llegar un chunk puede completarse la vecindad de otros que esperaban. */
    private static void ready(ChunkPos p) { for (int i = -WIDE; i <= WIDE; i++) for (int j = -WIDE; j <= WIDE; j++) READY.enqueue(ChunkPos.asLong(p.x + i, p.z + j)); }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post e) {
        if (!Rail.LIVE && FRESH.isEmpty() && tick % 20 != 0) { tick++; return; }
        ServerLevel l = e.getServer().overworld();
        tick++;
        WorldPlan plan = WorldPlan.of(l);
        if (plan == null) return;
        Lines d = get(l);
        if (Rail.LIVE) LineTrains.drive(d.runs, tick, d::open);
        long t0 = System.nanoTime();
        try { if (tick % 20 == 0) d.late(l, plan); d.work(l, plan); } catch (Throwable x) { FallenCities.LOG.warn("[FallenCities] fallo junto a una vía ajena", x); }
        worst = Math.max(worst, System.nanoTime() - t0);
        if (!Rail.LIVE) return;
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
            int was = trimmed;
            if (c != null) arrive(l, plan, c);
            if (trimmed != was) break; // talar cuesta: un chunk por tick
        }
        if (Rail.LIVE) for (int n = 0; n < 60 && !READY.isEmpty(); n++) if (visit(l, plan, READY.dequeueLong())) break; // uno por tick
    }

    /** Un chunk recién generado, ya con toda la vía puesta: se apunta lo que haya que hacer. */
    private void arrive(ServerLevel l, WorldPlan plan, LevelChunk c) {
        ChunkPos p = c.getPos();
        if (around(l, p)) line(l, plan, c);
        else if (!plan.railsNear(p.getMiddleBlockX(), p.getMiddleBlockZ(), 16).isEmpty() && late.add(p.toLong())) setDirty();
        if (!Rail.LIVE) return;
        Seen own = Keep.holds(p.toLong()) ? new Seen(List.of(), List.of(), List.of(), 0) : seen(l, plan, c); // la de un recinto la quita Keep
        if (!own.rails.isEmpty()) {
            note(c, own.rails);
            // el hueco del tren y las curvas se salen del chunk: a los vecinos también les toca
            LongOpenHashSet out = new LongOpenHashSet();
            for (Gauge.Point q : own.axis) for (int i = -3; i <= 3; i += 6) for (int j = -3; j <= 3; j += 6) out.add(ChunkPos.asLong((int) Math.floor(q.x() + i) >> 4, (int) Math.floor(q.z() + j) >> 4));
            for (long o : out) if (o != p.toLong() && !todo.contains(o)) again.add(o);
        }
        List<Quarry> pits = pits(plan, p);
        if (!own.rails.isEmpty() || RailCross.any(plan.cols(p.x, p.z)) || pits == null || !pits.isEmpty()) { todo.add(p.toLong()); setDirty(); }
        ready(p);
    }

    /**
     * Quitar un árbol en el borde de lo cargado haría que otros mods, al avisarles del cambio, generasen el vecino en el acto y
     * parasen el servidor: se espera a que estén los ocho de alrededor.
     */
    private static boolean around(ServerLevel l, ChunkPos p) {
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) if (l.getChunkSource().getChunkNow(p.x + i, p.z + j) == null) return false;
        return true;
    }

    private void late(ServerLevel l, WorldPlan plan) {
        int n = 0;
        for (var i = late.iterator(); i.hasNext() && n < 8; ) {
            ChunkPos p = new ChunkPos(i.nextLong());
            if (!around(l, p)) continue;
            i.remove();
            line(l, plan, l.getChunkSource().getChunkNow(p.x, p.z));
            setDirty();
            n++;
        }
    }

    /** Trabaja un chunk si ya están los de alrededor. Devuelve si ha costado algo. */
    private boolean visit(ServerLevel l, WorldPlan plan, long k) {
        boolean first = todo.contains(k);
        if (!first && !again.contains(k)) return false;
        ChunkPos p = new ChunkPos(k);
        List<int[]> near = new ArrayList<>();
        List<Gauge.Point> axis = new ArrayList<>();
        List<BlockPos> stops = new ArrayList<>();
        boolean all = true;
        for (int i = -WIDE; i <= WIDE && all; i++) for (int j = -WIDE; j <= WIDE && all; j++) {
            LevelChunk c = l.getChunkSource().getChunkNow(p.x + i, p.z + j);
            if (c == null || FRESH.containsKey(c.getPos().toLong())) all = false;
            else if (rails.contains(c.getPos().toLong())) { Seen o = seen(l, plan, c); near.addAll(o.rails); axis.addAll(o.axis); stops.addAll(o.stops); }
        }
        if (!all) return false;
        List<Quarry> pits = near.isEmpty() || !first ? List.of() : pits(plan, p);
        if (pits == null) { FRESH.put(k, tick + SETTLE); return false; } // tras reiniciar, la mina aún se está planeando
        if (dig(l, plan, p, pits, near) < 0) { READY.enqueue(k); return true; } // el resto, en el tick siguiente
        todo.remove(k);
        again.remove(k);
        setDirty();
        LevelChunk c = l.getChunk(p.x, p.z);
        if (!fell.isEmpty()) RailFell.erase(l, c, plan, fell::contains);
        if (!first && c.getInhabitedTime() > LIVED) return false;
        if (rails.contains(k)) clear(l, plan, c, near.stream().filter(r -> r[0] >> 4 == p.x && r[2] >> 4 == p.z).toList());
        Cols cols = plan.cols(p.x, p.z);
        for (Gauge.Point q : axis) near.add(new int[]{(int) Math.round(q.x()), q.y(), (int) Math.round(q.z()), 0}); // las curvas no son bloques
        if (!near.isEmpty() && RailCross.any(cols)) for (Crossing q : RailCross.find(l, plan, p.getMiddleBlockX(), p.getMiddleBlockZ(), near)) meet(plan, k, q);
        int m = cross.isEmpty() ? 0 : RailCross.run(l, c, plan, cols, near, cross);
        if (m > 0 && LOG.size() < 400) LOG.add("columnas " + p.getMiddleBlockX() + " 0 " + p.getMiddleBlockZ() + " (" + m + ")");
        if (near.isEmpty() && m == 0) return false;
        cleared += Gauge.clear(l, c, axis, stops);
        if (first && rails.contains(k)) siding(l, plan, c, near.stream().filter(r -> r[3] != 0 || RailCross.rail(l.getBlockState(new BlockPos(r[0], r[1], r[2])))).toList());
        return true;
    }

    /** Para las pruebas: trabaja ya esos chunks, como si otro mod acabara de poner la vía. */
    static void force(ServerLevel l, List<ChunkPos> chunks) {
        Lines d = get(l);
        WorldPlan plan = WorldPlan.of(l);
        SEEN.clear();
        List<LevelChunk> all = new ArrayList<>();
        for (ChunkPos p : chunks) { FRESH.remove(p.toLong()); all.add(l.getChunk(p.x, p.z)); }
        for (LevelChunk c : all) d.arrive(l, plan, c);
        for (int n = 0; n < 4; n++) for (ChunkPos p : chunks) d.visit(l, plan, p.toLong());
    }

    /** Bloques quitados del hueco de la vía, para las pruebas. */
    static int cleared, trimmed;

    /** Un cruce nuevo: se apunta, y los chunks a los que llega la rampa y ya se habían hecho se repasan. */
    private void meet(WorldPlan plan, long here, Crossing q) {
        List<Crossing> l = cross.computeIfAbsent(q.road(), k -> new ArrayList<>());
        for (Crossing o : l) if (q.i0() <= o.i1() + 24 && q.i1() >= o.i0() - 24) return; // el mismo, visto desde otro chunk
        l.add(q);
        com.fallencities.plan.Road r = null;
        for (com.fallencities.plan.Road o : plan.roadsNear(ChunkPos.getX(here) * 16 + 8, ChunkPos.getZ(here) * 16 + 8, 40)) if (Crossing.key(o) == q.road()) r = o;
        if (r == null) return;
        for (long k : RailCross.chunks(plan, r, q)) if (k != here && !todo.contains(k)) { again.add(k); READY.enqueue(k); }
        int m = (q.i0() + q.i1()) / 2;
        if (LOG.size() < 400) LOG.add("cruce " + (int) r.x[m] + " " + q.t0() + " " + (int) r.z[m] + " " + q.mode() + " calzada " + r.h2[m] / 2 + " rampa 1:" + 2 * q.ramp() + " puntos " + q.i0() + ".." + q.i1() + " señales " + q.mast().length / 4);
    }

    /** Nuestra propia línea: los árboles de los chunks vecinos llegan después de dibujarla. */
    private static void line(ServerLevel l, WorldPlan plan, LevelChunk c) {
        int x = c.getPos().getMiddleBlockX(), z = c.getPos().getMiddleBlockZ();
        for (Rail r : plan.railsNear(x, z, 16)) {
            List<Gauge.Point> o = new ArrayList<>(), wait = new ArrayList<>();
            r.line(c.getPos().x, c.getPos().z, (a, y, b, dx, dz) -> (r.parked(a, b) ? wait : o).add(new Gauge.Point(a, (int) Math.floor(y + .05), b, (int) Math.floor(y + .7), dx, dz)));
            if (!o.isEmpty()) trimmed += Gauge.clear(l, c, o, List.of());
            if (!wait.isEmpty()) trimmed += Gauge.clear(l, c, wait, null);
        }
    }

    private static Seen seen(ServerLevel l, WorldPlan plan, LevelChunk c) {
        Seen s = SEEN.get(c.getPos().toLong());
        if (s != null && s.until > tick) return s;
        if (SEEN.size() > 600) SEEN.clear();
        List<int[]> t = tracks(c, plan);
        s = t.isEmpty() ? new Seen(t, List.of(), List.of(), tick + 100) : new Seen(t, Gauge.axis(l, c, foreign(plan, c.getPos())), Gauge.stops(c), tick + 100);
        SEEN.put(c.getPos().toLong(), s);
        return s;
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
        var out = foreign(plan, c.getPos());
        o.removeIf(r -> !out.test(new BlockPos(r[0], r[1], r[2])));
        return o;
    }

    /** ¿Es de otro mod la vía que hay en ese bloque del chunk? Ni del metro, ni de la estación, ni de un tren perdido. */
    static java.util.function.Predicate<BlockPos> foreign(WorldPlan plan, ChunkPos c) {
        int bx = c.getMinBlockX(), bz = c.getMinBlockZ();
        Convoy v = plan.convoyNear(bx + 8, bz + 8);
        List<Rail> own = plan.railsNear(bx + 8, bz + 8, 16);
        City city = plan.cityNear(bx + 8, bz + 8, 0);
        return q -> {
            if (v != null && Math.abs(v.v(q.getX(), q.getZ())) < 2 && v.u(q.getX(), q.getZ()) >= v.from && v.u(q.getX(), q.getZ()) <= v.to) return false;
            for (Rail k : own) if (k.owns(q)) return false;
            return city == null || city.metro.isEmpty() || q.getY() >= city.surf(q.getX(), q.getZ()) - 12;
        };
    }

    static java.util.Collection<Long> railed(ServerLevel l) { return List.copyOf(get(l).rails); }

    private void note(LevelChunk c, List<int[]> own) {
        rails.add(c.getPos().toLong());
        long cell = Memo.key(c.getPos().x << 4 >> CELL, c.getPos().z << 4 >> CELL);
        if (!anchors.containsKey(cell) && !used.contains(cell)) for (int[] r : own) if (r[3] != 0) { anchors.put(cell, new BlockPos(r[0], r[1], r[2])); break; }
        setDirty();
    }

    /** De vez en cuando, un tren abandonado en una vía muerta paralela, del lado llano. */
    private void siding(ServerLevel l, WorldPlan plan, LevelChunk c, List<int[]> near) {
        int cx = c.getPos().x, cz = c.getPos().z;
        long seed = Rand.hash(plan.seed ^ 0x51D1, cx, cz);
        if (!FCConfig.TRAINS.get() || new Rand(seed).d() >= .045 * FCConfig.CONVOY_CHANCE.get()) return;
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
        return "chunks con vía " + d.rails.size() + ", por hacer " + d.todo.size() + "+" + d.again.size() + ", cruces " + d.cross.values().stream().mapToInt(List::size).sum() + ", quitados del hueco " + cleared + " y " + trimmed + ", nuevos " + FRESH.size() + ", anclas " + d.anchors.size() + ", trenes " + d.runs.size() + String.format(java.util.Locale.ROOT, "; peor tick: arreglos %.1f ms, montaje %.1f ms, conducción %.2f ms", worst / 1e6, LineTrains.worstBuild / 1e6, LineTrains.worstDrive / 1e6);
    }
}
