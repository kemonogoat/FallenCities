package com.fallencities;

import com.fallencities.gen.RailCross;
import com.fallencities.plan.Rail;
import com.fallencities.plan.WorldPlan;
import com.simibubi.create.Create;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Ninguna vía de otros mods atraviesa nuestras estructuras. Esos mods la ponen después de generarse el chunk, con su terraplén y sus túneles, y solo rodean
 * lo que les anunciamos si les sale a cuenta. Aquí se guarda cómo queda recién generado cada chunk de un recinto; si luego aparece vía ajena, se deja
 * como estaba. La copia caduca, y se tira en cuanto un jugador usa vías por allí: lo suyo no se toca nunca.
 */
@EventBusSubscriber(modid = FallenCities.ID)
final class Keep {
    /** Ticks que dura la copia, chunks guardados como mucho y chunks que se repasan por tick. */
    static final int LIFE = 6000, MOST = 3000, SCAN = 24;
    /** Capas que se guardan por debajo del suelo, chunks alrededor de la vía que se devuelven (un terraplén en el agua es muy ancho), y cada cuánto y hasta cuándo se repasan. */
    private static final int DEEP = 24, NEAR = 2, AGAIN = 200, HOT = 1200;
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    /** Altura mínima del mundo; secciones desde la primera guardada, null las vacías, y los datos de sus bloques. */
    private record Copy(int min, int from, PalettedContainer<BlockState>[] s, Map<BlockPos, CompoundTag> data, long till) {
        BlockState at(int i, int x, int y, int z) { return s[i - from] == null ? Blocks.AIR.defaultBlockState() : s[i - from].get(x, y, z); }
    }

    private static final Map<Long, Copy> KEPT = new LinkedHashMap<>();
    /** Chunks con vía retirada cerca: cuándo toca devolverlos otra vez y hasta cuándo. Esos mods trabajan por tandas y el terraplén puede llegar después. */
    private static final Map<Long, long[]> HOTS = new LinkedHashMap<>();
    private static long tick;
    /** Bloques devueltos y peor tick, para las pruebas. */
    static long back, worst;

    /** Bloques que ya no están como en la copia, por tipo: para las pruebas. */
    static Map<String, Integer> changed(ServerLevel l) {
        Map<String, Integer> o = new java.util.TreeMap<>(), at = new java.util.TreeMap<>();
        for (var e : KEPT.entrySet()) {
            LevelChunk c = l.getChunkSource().getChunkNow(ChunkPos.getX(e.getKey()), ChunkPos.getZ(e.getKey()));
            if (c != null) for (int i = e.getValue().from; i < c.getSections().length; i++) for (int k = 0; k < 4096; k++) {
                BlockState a = e.getValue().at(i, k & 15, k >> 8, k >> 4 & 15), b = c.getSection(i).getBlockState(k & 15, k >> 8, k >> 4 & 15);
                if (a != b && a.getBlock() != b.getBlock()) o.merge(a.getBlock().getDescriptionId().replaceAll(".*\\.", "") + ">" + b.getBlock().getDescriptionId().replaceAll(".*\\.", ""), 1, Integer::sum);
                if (a != b && a.getBlock() != b.getBlock()) at.merge("en " + c.getPos().getMiddleBlockX() + " " + c.getPos().getMiddleBlockZ() + " y " + (c.getSectionYFromSectionIndex(i) << 4), 1, Integer::sum);
            }
        }
        o.values().removeIf(n -> n < 40);
        at.values().removeIf(n -> n < 40);
        o.putAll(at);
        return o;
    }

    /** ¿Se vigila ese chunk? */
    static boolean holds(long chunk) { return KEPT.containsKey(chunk); }

    static int size() { return KEPT.size(); }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent e) { KEPT.clear(); HOTS.clear(); WorldPlan.players = new int[0]; }

    @SubscribeEvent(priority = EventPriority.HIGHEST) // antes que quien ponga la vía
    static void loaded(ChunkEvent.Load e) {
        if (!Rail.LIVE || !e.isNewChunk() || !(e.getLevel() instanceof ServerLevel l) || l.dimension() != ServerLevel.OVERWORLD || !(e.getChunk() instanceof LevelChunk c)) return;
        WorldPlan p = WorldPlan.of(l);
        if (p == null || !p.enclosed(c.getPos().getMiddleBlockX(), c.getPos().getMiddleBlockZ())) return;
        KEPT.put(c.getPos().toLong(), copy(l, c));
        if (KEPT.size() > MOST) { var i = KEPT.entrySet().iterator(); i.next(); i.remove(); }
    }

    @SuppressWarnings("unchecked")
    private static Copy copy(ServerLevel l, LevelChunk c) {
        int low = l.getMaxBuildHeight();
        for (int k = 0; k < 256; k++) low = Math.min(low, c.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, k & 15, k >> 4));
        int from = c.getSectionIndex(Math.max(l.getMinBuildHeight(), low - DEEP));
        LevelChunkSection[] q = c.getSections();
        PalettedContainer<BlockState>[] s = new PalettedContainer[q.length - from];
        for (int i = from; i < q.length; i++) if (!q[i].hasOnlyAir()) s[i - from] = q[i].getStates().copy();
        Map<BlockPos, CompoundTag> data = new HashMap<>();
        for (BlockPos at : c.getBlockEntitiesPos()) { CompoundTag t = at.getY() < low - DEEP ? null : c.getBlockEntityNbtForSaving(at, l.registryAccess()); if (t != null) data.put(at.immutable(), t); }
        return new Copy(l.getMinBuildHeight(), from, s, data, tick + LIFE);
    }

    /** Un jugador poniendo vías: a partir de ahí, allí manda él. */
    @SubscribeEvent
    static void used(PlayerInteractEvent.RightClickBlock e) {
        if (KEPT.isEmpty() || !(e.getLevel() instanceof ServerLevel) || !track(e.getItemStack().getItem())) return;
        forget(e.getPos(), 4);
    }

    /** Donde un jugador pone o quita bloques, manda él. */
    @SubscribeEvent
    static void placed(BlockEvent.EntityPlaceEvent e) { if (e.getEntity() instanceof ServerPlayer o && !(o instanceof FakePlayer)) forget(e.getPos(), 0); }

    @SubscribeEvent
    static void broken(BlockEvent.BreakEvent e) { if (e.getPlayer() instanceof ServerPlayer o && !(o instanceof FakePlayer)) forget(e.getPos(), 0); }

    /** Tira las copias a r chunks o menos: la vía que se ponga ahí se queda. */
    static void forget(BlockPos at, int r) {
        if (KEPT.isEmpty()) return;
        ChunkPos p = new ChunkPos(at);
        for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) KEPT.remove(ChunkPos.asLong(p.x + i, p.z + j));
    }

    /** Esos bloques los hemos quitado nosotros: la copia deja de tenerlos y no los devuelve. */
    static void gone(Iterable<BlockPos> l) {
        for (BlockPos p : l) {
            Copy k = KEPT.get(ChunkPos.asLong(p));
            int i = k == null ? -1 : (p.getY() - k.min >> 4) - k.from;
            if (i >= 0 && i < k.s.length && k.s[i] != null) k.s[i].set(p.getX() & 15, p.getY() & 15, p.getZ() & 15, Blocks.AIR.defaultBlockState());
        }
    }

    private static boolean track(net.minecraft.world.item.Item i) { return i instanceof BlockItem b && RailCross.rail(b.getBlock().defaultBlockState()); }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post e) {
        tick++;
        if (Rail.LIVE && tick % 40 == 1) WorldPlan.players = e.getServer().overworld().players().stream().flatMapToInt(o -> java.util.stream.IntStream.of(o.getBlockX(), o.getBlockZ())).toArray();
        if (KEPT.isEmpty()) return;
        ServerLevel l = e.getServer().overworld();
        long t = System.nanoTime();
        try { scan(l); } catch (Throwable x) { FallenCities.LOG.warn("[FallenCities] no se pudo quitar una vía ajena de una estructura", x); }
        worst = Math.max(worst, System.nanoTime() - t);
    }

    /** Repasa unos cuantos, los que llevan más sin mirarse, y arregla como mucho uno. */
    private static void scan(ServerLevel l) {
        List<Map.Entry<Long, Copy>> done = new ArrayList<>();
        ChunkPos hit = null;
        var i = KEPT.entrySet().iterator();
        while (i.hasNext() && done.size() < SCAN && hit == null) {
            var k = i.next();
            i.remove();
            if (k.getValue().till < tick) continue;
            done.add(Map.entry(k.getKey(), k.getValue()));
            ChunkPos q = new ChunkPos(k.getKey());
            LevelChunk c = l.getChunkSource().getChunkNow(q.x, q.z);
            if (c != null && !foreign(c, k.getValue()).isEmpty()) hit = q;
        }
        for (var k : done) KEPT.put(k.getKey(), k.getValue()); // al final de la cola
        if (hit != null) cut(l, hit); else again(l);
    }

    /** Vía del chunk que no estaba en la copia, a la altura guardada: un túnel muy por debajo no molesta. No pregunta nada al plano, que podría hacer esperar. */
    private static List<int[]> foreign(LevelChunk c, Copy k) {
        LevelChunkSection[] q = c.getSections();
        List<int[]> t = new ArrayList<>();
        for (int i = k.from; i < q.length; i++) {
            if (q[i].hasOnlyAir() || !q[i].maybeHas(RailCross::rail)) continue;
            int x0 = c.getPos().getMinBlockX(), y0 = c.getSectionYFromSectionIndex(i) << 4, z0 = c.getPos().getMinBlockZ();
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                BlockState b = q[i].getBlockState(x, y, z);
                if (RailCross.rail(b) && !RailCross.rail(k.at(i, x, y, z))) t.add(new int[]{x0 + x, y0 + y, z0 + z});
            }
        }
        return t;
    }

    /** Quita la vía de ese chunk y de los vecinos, y apunta los de alrededor para devolverlos. */
    private static void cut(ServerLevel l, ChunkPos at) {
        List<int[]> rails = new ArrayList<>();
        for (int i = -NEAR; i <= NEAR; i++) for (int j = -NEAR; j <= NEAR; j++) {
            long q = ChunkPos.asLong(at.x + i, at.z + j);
            Copy k = KEPT.get(q);
            if (k == null) continue;
            HOTS.put(q, new long[]{0, tick + HOT});
            LevelChunk c = Math.max(Math.abs(i), Math.abs(j)) > 1 ? null : l.getChunkSource().getChunkNow(at.x + i, at.z + j);
            if (c != null) rails.addAll(foreign(c, k));
        }
        trains(l, rails);
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (int[] o : rails) { q.set(o[0], o[1], o[2]); if (RailCross.rail(l.getBlockState(q))) l.setBlock(q, Blocks.AIR.defaultBlockState(), QUIET); } // Create corta aquí su red y sus curvas
        FallenCities.LOG.info("[FallenCities] vía de otro mod retirada de una estructura en {} {} ({} vías)", at.getMiddleBlockX(), at.getMiddleBlockZ(), rails.size());
    }

    /** Devuelve como mucho un chunk por tick. */
    private static void again(ServerLevel l) {
        for (var i = HOTS.entrySet().iterator(); i.hasNext(); ) {
            var e = i.next();
            Copy k = KEPT.get(e.getKey());
            if (k == null || tick > e.getValue()[1]) { i.remove(); continue; }
            LevelChunk c = tick < e.getValue()[0] ? null : l.getChunkSource().getChunkNow(ChunkPos.getX(e.getKey()), ChunkPos.getZ(e.getKey()));
            if (c == null) continue;
            e.getValue()[0] = tick + AGAIN;
            restore(l, c, k);
            return;
        }
    }

    /** Deja el chunk como en la copia. Lo que solo ha cambiado de estado se respeta: una puerta abierta, unas hojas. */
    private static void restore(ServerLevel l, LevelChunk c, Copy k) {
        int n = 0, x0 = c.getPos().getMinBlockX(), z0 = c.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        LevelChunkSection[] s = c.getSections();
        for (int i = k.from; i < s.length; i++) {
            if (s[i].hasOnlyAir() && k.s[i - k.from] == null) continue;
            int y0 = c.getSectionYFromSectionIndex(i) << 4;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                BlockState was = k.at(i, x, y, z), now = s[i].getBlockState(x, y, z);
                if (was.getBlock() == now.getBlock() || now.is(Blocks.BUBBLE_COLUMN)) continue;
                q.set(x0 + x, y0 + y, z0 + z);
                if (now.hasBlockEntity()) Clearable.tryClear(l.getBlockEntity(q));
                l.setBlock(q, was, QUIET);
                CompoundTag t = k.data.get(q);
                BlockEntity be = t == null ? null : l.getBlockEntity(q);
                if (be != null) be.loadWithComponents(t, l.registryAccess());
                n++;
            }
        }
        if (n == 0) return;
        back += n;
        AABB box = new AABB(x0 - 2, l.getMinBuildHeight(), z0 - 2, x0 + 18, l.getMaxBuildHeight(), z0 + 18);
        for (ItemEntity o : l.getEntitiesOfClass(ItemEntity.class, box, o -> o.tickCount < 200 && o.getOwner() == null)) o.discard(); // lo que soltaron los bloques rotos, que ya están otra vez en su sitio
    }

    /** Los trenes que esos mods dejan sobre la vía que se quita, si no va nadie dentro. */
    private static void trains(ServerLevel l, List<int[]> rails) {
        for (var t : List.copyOf(Create.RAILWAYS.trains.values())) {
            if (t.graph == null) continue;
            boolean on = false, used = false;
            for (var c : t.carriages) {
                Vec3 v = c.getLeadingPoint() == null || c.getLeadingPoint().edge == null ? null : c.getLeadingPoint().getPosition(t.graph);
                if (v != null) on |= rails.stream().anyMatch(o -> Math.abs(o[0] - v.x) < 6 && Math.abs(o[2] - v.z) < 6 && Math.abs(o[1] - v.y) < 6);
                boolean[] man = {false};
                c.forEachPresentEntity(o -> man[0] |= o.getPassengers().stream().anyMatch(q -> q instanceof Player));
                used |= man[0];
            }
            if (!on || used) continue;
            for (var c : t.carriages) c.forEachPresentEntity(Entity::discard);
            Create.RAILWAYS.removeTrain(t.id);
        }
    }

    private Keep() {}
}
