package com.fallencities;

import com.fallencities.build.B;
import com.fallencities.build.Vox;
import com.simibubi.create.content.contraptions.bearing.BearingBlock;
import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import com.simibubi.create.content.contraptions.bearing.WindmillBearingBlockEntity;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Molinos de Create que giran solos. El generador dibuja un eje de molino con sus aspas delante, como bloques corrientes, y lo deja marcado;
 * cuando se acerca un jugador se monta una sola vez y se borra la marca. Desde ahí es un molino de Create como otro cualquiera: él lo guarda
 * con el mundo y sigue girando al volver, y si alguien lo para o lo rompe se queda así.
 * <p>
 * Para poner uno: {@link #put} en un volumen, o {@link #tag} como datos del bloque si se escribe directamente en el chunk.
 */
@EventBusSubscriber(modid = FallenCities.ID)
public final class Rotors {
    public static final String BEARING = "create:windmill_bearing";
    private static final String MARK = "fc_rotor";
    /** Bloques hasta las aspas a los que se monta, y tamaño de cada trozo de pegamento (Create no busca más lejos). */
    private static final int NEAR = 160, TILE = 15;

    /** Los que esperan a un jugador, solo en chunks cargados: {radio, fondo, sentido}. */
    private static final Map<BlockPos, int[]> WAIT = new ConcurrentHashMap<>();
    private static final Map<BlockPos, Integer> TRIES = new HashMap<>();
    /** Montados, y lo que ha tardado todo y el peor montaje, para las pruebas. */
    static long made, nanos, worst;

    /* ---------- para dibujar ---------- */

    /**
     * Datos de un eje marcado. Gira todo lo que esté unido por alguna cara al bloque de delante del eje, dentro de un cilindro de ese radio
     * y ese fondo (en bloques, desde el eje hacia fuera). Ahí no puede haber nada que no sea del rotor. Hacen falta ocho velas
     * (create:*_sail, create:sail_frame o lana); da una vuelta por minuto por cada ocho, 16 como mucho.
     * turn: 1 = en el sentido del reloj visto de frente, -1 = al revés, 0 = como diga Create.
     */
    public static CompoundTag tag(int radius, int depth, int turn) {
        CompoundTag t = new CompoundTag(), n = new CompoundTag();
        n.putIntArray(MARK, new int[]{radius, depth, turn});
        t.putString("id", BEARING);
        t.put("NeoForgeData", n);
        return t;
    }

    /** Los datos de un eje que ya venía en un modelo, con la marca puesta. No toca los originales. */
    public static CompoundTag tag(CompoundTag old, int radius, int depth, int turn) { return old == null ? tag(radius, depth, turn) : old.copy().merge(tag(radius, depth, turn)); }

    /** Una vela que ha perdido la tela: queda el bastidor, que cuenta igual y no deja suelto lo de al lado. */
    public static BlockState torn(BlockState sail) { return B.s("create:sail_frame[facing=" + sail.getValue(BearingBlock.FACING).getName() + "]"); }

    /** Eje marcado en un volumen, mirando hacia f; las aspas las dibuja quien llama, desde el bloque de delante. Ver {@link #tag}. */
    public static void put(Vox v, int x, int y, int z, Direction f, int radius, int depth, int turn) {
        v.set(x, y, z, BEARING + "[facing=" + f.getName() + "]");
        v.tag(x, y, z, tag(radius, depth, turn));
    }

    /**
     * Rotor completo de molino antiguo: eje en (x, y, z) mirando a un lado, y delante tantas varas como arms, de len bloques, cada una con
     * una vela que se ensancha hasta wide bloques hacia la punta. spar = bloque de las varas; cloth = el de las velas, o null para dejarlas desnudas.
     * turn = giro inicial en grados. Con pocas varas y sin velas puede no llegar a las ocho que pide Create.
     */
    public static void sails(Vox v, int x, int y, int z, Direction f, int len, int arms, int wide, double turn, String spar, String cloth) {
        put(v, x, y, z, f, len, 1, 1);
        Direction side = f.getClockWise(); // a la izquierda de quien mira el molino de frente
        for (int a = -len; a <= len; a++) for (int b = -len; b <= len; b++) {
            if (Math.hypot(a, b) > len + .3) continue;
            String s = a == 0 && b == 0 ? spar : null;
            for (int k = 0; k < arms && s != spar; k++) {
                double t = Math.toRadians(turn + k * 360. / arms), u = -a * Math.sin(t) + b * Math.cos(t), c = a * Math.cos(t) + b * Math.sin(t);
                if (u < 0) continue;
                if (Math.abs(c) <= .72) s = spar; else if (cloth != null && c > 0 && u > len * .25 && c <= .72 + wide * (u / len)) s = cloth;
            }
            if (s != null) v.set(x + f.getStepX() + side.getStepX() * a, y + b, z + f.getStepZ() + side.getStepZ() * a, s);
        }
    }

    /* ---------- en marcha ---------- */

    @SubscribeEvent
    static void loaded(ChunkEvent.Load e) {
        if (!(e.getLevel() instanceof ServerLevel l) || l.dimension() != ServerLevel.OVERWORLD || !(e.getChunk() instanceof LevelChunk c)) return;
        for (BlockPos p : c.getBlockEntitiesPos()) {
            if (!(c.getBlockState(p).getBlock() instanceof BearingBlock)) continue;
            CompoundTag t = c.getBlockEntityNbtForSaving(p, l.registryAccess());
            int[] k = t == null ? new int[0] : t.getCompound("NeoForgeData").getIntArray(MARK);
            if (k.length == 3) WAIT.put(p.immutable(), k);
        }
    }

    @SubscribeEvent
    static void unloaded(ChunkEvent.Unload e) {
        if (WAIT.isEmpty() || !(e.getLevel() instanceof ServerLevel l) || l.dimension() != ServerLevel.OVERWORLD) return;
        long at = e.getChunk().getPos().toLong();
        WAIT.keySet().removeIf(p -> net.minecraft.world.level.ChunkPos.asLong(p) == at);
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent e) { WAIT.clear(); TRIES.clear(); }

    static int waiting() { return WAIT.size(); }

    /** Monta como mucho uno por pasada, el primero que tenga a alguien cerca y todos sus chunks cargados. */
    static void tick(ServerLevel l) {
        if (WAIT.isEmpty() || l.players().isEmpty() || !FCConfig.ROTORS.get()) return;
        long t = System.nanoTime();
        for (var e : WAIT.entrySet()) {
            BlockPos p = e.getKey();
            if (!near(l, p, NEAR + e.getValue()[0]) || !l.isPositionEntityTicking(p) || !whole(l, p, e.getValue()[0] + 2)) continue;
            if (attempt(l, p, e.getValue())) break;
        }
        t = System.nanoTime() - t;
        nanos += t;
        worst = Math.max(worst, t);
    }

    private static boolean near(ServerLevel l, BlockPos p, int r) {
        for (ServerPlayer o : l.players()) if (!o.isSpectator() && Math.abs(o.getX() - p.getX()) < r && Math.abs(o.getZ() - p.getZ()) < r) return true;
        return false;
    }

    /** Todo lo que ocupa, y un bloque más: quitar uno junto a un chunk que falta lo cargaría en el acto. */
    private static boolean whole(ServerLevel l, BlockPos p, int r) {
        for (int x = p.getX() - r >> 4; x <= p.getX() + r >> 4; x++) for (int z = p.getZ() - r >> 4; z <= p.getZ() + r >> 4; z++) if (l.getChunkSource().getChunkNow(x, z) == null) return false;
        return true;
    }

    /** Devuelve si ha llegado a montar algo. */
    private static boolean attempt(ServerLevel l, BlockPos p, int[] k) {
        if (!(l.getBlockEntity(p) instanceof WindmillBearingBlockEntity b)) { done(p, null); return false; }
        if (b.isRunning()) { done(p, b); return false; } // alguien se ha adelantado
        int n = TRIES.merge(p, 1, Integer::sum);
        if (n < 2) return false; // que el eje lleve al menos un tick puesto
        Set<BlockPos> all = null;
        long t = System.nanoTime();
        try {
            Direction f = l.getBlockState(p).getValue(BearingBlock.FACING);
            all = blocks(l, p, f, k[0], k[1]);
            List<SuperGlueEntity> glue = glue(l, all, f);
            if (k[2] != 0 && b.getBehaviour(ScrollValueBehaviour.TYPE) instanceof ScrollValueBehaviour v) v.setValue(f.getAxisDirection() == Direction.AxisDirection.NEGATIVE == k[2] > 0 ? 0 : 1);
            b.assemble();
            for (SuperGlueEntity g : glue) if (!g.isRemoved()) g.discard(); // lo que no haya hecho falta
        } catch (Throwable x) { FallenCities.LOG.warn("[FallenCities] no se pudo montar el molino de {}", p.toShortString(), x); n = 99; }
        boolean ok = b.isRunning() && b.getMovedContraption() != null;
        if (!ok && n < 4) return true;
        done(p, b);
        if (!ok) { FallenCities.LOG.warn("[FallenCities] el molino de {} se queda parado: {}", p.toShortString(), b.getLastAssemblyException() == null ? "sin aspas" : b.getLastAssemblyException().component.getString()); return true; }
        Keep.gone(all);
        made++;
        var c = (BearingContraption) b.getMovedContraption().getContraption();
        FallenCities.LOG.debug("[FallenCities] molino de {} en marcha: {} bloques de {}, {} velas, {} ms", p.toShortString(), c.getBlocks().size(), all.size(), c.getSailBlocks(), (System.nanoTime() - t) / 1000000);
        return true;
    }

    private static void done(BlockPos p, WindmillBearingBlockEntity b) {
        WAIT.remove(p); TRIES.remove(p);
        if (b != null) { b.getPersistentData().remove(MARK); b.setChanged(); }
    }

    /** Lo unido por las caras al bloque de delante, dentro del cilindro. */
    private static Set<BlockPos> blocks(ServerLevel l, BlockPos p, Direction f, int r, int depth) {
        Set<BlockPos> o = new LinkedHashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(p.relative(f));
        while (!q.isEmpty()) {
            BlockPos a = q.poll();
            int x = a.getX() - p.getX(), y = a.getY() - p.getY(), z = a.getZ() - p.getZ(), u = x * f.getStepX() + y * f.getStepY() + z * f.getStepZ();
            if (u < 1 || u > depth || x * x + y * y + z * z - u * u > (r + .9) * (r + .9) || o.contains(a) || !part(l.getBlockState(a))) continue;
            o.add(a);
            for (Direction d : Direction.values()) q.add(a.relative(d));
        }
        return o;
    }

    /** Lo que pudo caerle encima o crecer al lado no es del rotor. */
    private static boolean part(BlockState s) {
        return !s.isAir() && !s.canBeReplaced() && !s.is(BlockTags.LEAVES) && !s.is(BlockTags.SNOW) && !s.is(BlockTags.DIRT) && !s.is(BlockTags.BASE_STONE_OVERWORLD) && !s.is(BlockTags.CAVE_VINES);
    }

    /** Pegamento de Create para las piezas que no se unen solas, en trozos que comparten una fila con el de al lado. Al montarlo pasa a ser del rotor. */
    private static List<SuperGlueEntity> glue(ServerLevel l, Set<BlockPos> all, Direction f) {
        Direction.Axis n = f.getAxis(), a = n == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X, b = n == Direction.Axis.Y ? Direction.Axis.Z : Direction.Axis.Y;
        Map<Long, AABB> box = new HashMap<>();
        for (BlockPos p : all) {
            int i = p.get(a), j = p.get(b);
            for (int u = Math.floorDiv(i - 1, TILE); u <= Math.floorDiv(i, TILE); u++) for (int v = Math.floorDiv(j - 1, TILE); v <= Math.floorDiv(j, TILE); v++) box.merge(net.minecraft.world.level.ChunkPos.asLong(u, v), new AABB(p), AABB::minmax);
        }
        List<SuperGlueEntity> o = new ArrayList<>();
        for (AABB k : box.values()) {
            if (k.getSize() * 3 < 3.1 && k.getXsize() * k.getYsize() * k.getZsize() < 1.5) continue; // un bloque solo
            SuperGlueEntity g = new SuperGlueEntity(l, k);
            if (l.addFreshEntity(g)) o.add(g);
        }
        return o;
    }

    private Rotors() {}
}
