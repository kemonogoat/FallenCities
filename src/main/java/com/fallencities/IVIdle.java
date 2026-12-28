package com.fallencities;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Los vehículos abandonados de Immersive Vehicles duermen mientras no hay nadie cerca. Una vez montados, IV los mueve en cada tick aunque su
 * chunk ya no esté activo, y al mirar el suelo lo vuelve a cargar: no se descargarían nunca y se irían sumando los de cada ciudad visitada.
 * Aquí no se montan hasta que se acerca un jugador, y cuando se queda lejos y quieto se cambia por la misma entidad recién leída de sus
 * datos, que es lo que pasa al recargar el chunk. Solo los que puso el generador, que llevan su marca.
 */
@EventBusSubscriber(modid = FallenCities.ID)
public final class IVIdle {
    private IVIdle() {}

    private static final String MARK = "fallencities_abandonado";
    /** Bloques en horizontal a los que se monta y a los que se vuelve a dormir. */
    private static final int WAKE = 128, SLEEP = 160;

    /** Para las pruebas, que no tienen jugadores: todos despiertos. Y cuántos se han dormido. */
    public static volatile boolean awake;
    public static int slept;

    /** Los marcados que están en el mundo, con su posición en la última vuelta. */
    private static final Map<Entity, Vec3> SEEN = new WeakHashMap<>();
    private static EntityType<?> type;
    private static Field body;
    private static boolean broken;

    /** Marca los datos de una entidad que se va a generar. */
    public static void mark(CompoundTag tag) { CompoundTag t = new CompoundTag(); t.putBoolean(MARK, true); tag.put("NeoForgeData", t); }

    private static boolean ours(Entity e) {
        if (type == null) type = BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.fromNamespaceAndPath("mts", "builder_existing")).orElse(EntityType.MARKER);
        return e.getType() == type && type != EntityType.MARKER && e.getPersistentData().getBoolean(MARK);
    }

    /** ¿Lo tiene ya IV en marcha? */
    private static boolean mounted(Entity e) {
        try {
            if (body == null) { Field f = e.getClass().getDeclaredField("entity"); f.setAccessible(true); body = f; }
            return body.get(e) != null;
        } catch (ReflectiveOperationException x) {
            if (!broken) FallenCities.LOG.error("[FallenCities] esta versión de Immersive Vehicles no deja dormir a los vehículos lejanos", x);
            broken = true;
            return false;
        }
    }

    private static boolean near(ServerLevel l, Entity e, int far) {
        if (awake) return true;
        for (var p : l.players()) { double x = p.getX() - e.getX(), z = p.getZ() - e.getZ(); if (x * x + z * z < (double) far * far) return true; }
        return false;
    }

    @SubscribeEvent
    static void join(EntityJoinLevelEvent e) { if (e.getLevel() instanceof ServerLevel && ours(e.getEntity())) SEEN.put(e.getEntity(), Vec3.ZERO); }

    @SubscribeEvent
    static void tick(EntityTickEvent.Pre e) {
        if (!broken && e.getEntity().getType() == type && e.getEntity().level() instanceof ServerLevel l && ours(e.getEntity()) && !mounted(e.getEntity()) && !broken && !near(l, e.getEntity(), WAKE)) e.setCanceled(true);
    }

    @SubscribeEvent
    static void level(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel l) || l.getGameTime() % 40 != 0 || SEEN.isEmpty() || broken) return;
        List<Entity> far = new ArrayList<>();
        for (var it = SEEN.entrySet().iterator(); it.hasNext(); ) {
            var q = it.next();
            Entity v = q.getKey();
            if (v.isRemoved()) { it.remove(); continue; }
            if (v.level() != l || !mounted(v) || v.isVehicle() || near(l, v, SLEEP)) continue;
            Vec3 was = q.setValue(v.position());
            if (was.distanceToSqr(v.position()) < .01 && l.areEntitiesLoaded(ChunkPos.asLong(v.blockPosition()))) far.add(v); // quieto desde la vuelta anterior
        }
        for (Entity v : far) sleep(l, v);
    }

    private static void sleep(ServerLevel l, Entity v) {
        CompoundTag t = new CompoundTag();
        v.saveWithoutId(t);
        t.putString("id", "mts:builder_existing");
        Entity n = EntityType.create(t, l).orElse(null);
        if (n == null) return;
        v.discard();
        if (l.addFreshEntity(n)) slept++;
        else FallenCities.LOG.error("[FallenCities] no se pudo dormir un vehículo en {}", v.blockPosition());
    }
}
