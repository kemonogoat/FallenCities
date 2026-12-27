package com.fallencities.compat;

import com.fallencities.FallenCities;
import com.mojang.logging.LogUtils;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;

/**
 * Hace que TaCZ NPCs 2.1.0, escrito para una adaptación no oficial de TaCZ, funcione con el TaCZ oficial (1.2.0 o posterior).
 * Lo aplican los mixins de {@code mixin.tacz}. Con la adaptación no oficial no cambia el disparo. Las clases de TaCZ se buscan por nombre.
 */
@EventBusSubscriber(modid = FallenCities.ID)
public final class TaczNpcs {
    private static final String LATE = "fallencities_late_spawn";
    /** Reloj propio de TaCZ: solo lo tiene el oficial. */
    private static final MethodHandle CLOCK = find("com.tacz.guns.util.time.GunTime", "nowMillis", true);
    private static final MethodHandle HEAT = CLOCK == null ? null : find("com.tacz.guns.api.item.gun.AbstractGunItem", "tickHeat", false);
    private static final MethodHandle HOLDER = CLOCK == null ? null : find("com.tacz.guns.api.entity.IGunOperator", "getDataHolder", false);
    private static MethodHandle spawn;

    private TaczNpcs() {}

    private static MethodHandle find(String type, String name, boolean isStatic) {
        if (!ModList.get().isLoaded("tacz")) return null;
        try {
            for (var m : Class.forName(type, true, TaczNpcs.class.getClassLoader()).getMethods())
                if (m.getName().equals(name) && java.lang.reflect.Modifier.isStatic(m.getModifiers()) == isStatic) {
                    var h = MethodHandles.publicLookup().unreflect(m); var t = h.type();
                    for (int i = 0; i < t.parameterCount(); i++) if (!t.parameterType(i).isPrimitive()) t = t.changeParameterType(i, Object.class);
                    return h.asType(t.returnType().isPrimitive() ? t : t.changeReturnType(Object.class));
                }
        } catch (ReflectiveOperationException | LinkageError e) { /* la adaptación no oficial no la tiene */ }
        return null;
    }

    /** Hora con la que TaCZ compara cada disparo; con otro reloj los rechaza todos. */
    public static long now() {
        if (CLOCK != null) try { return (long) CLOCK.invokeExact(); } catch (Throwable e) { throw new IllegalStateException("Reloj de TaCZ", e); }
        return System.currentTimeMillis();
    }

    /** TaCZ NPCs lanza una excepción con las clases de arma que no conoce, como los «dmr» del oficial. */
    public static String gunType(String type) {
        return switch (type) {
            case "pistol", "rifle", "sniper", "smg", "rpg", "shotgun", "mg" -> type;
            case "dmr" -> "sniper";
            default -> "rifle";
        };
    }

    /** El arma que lleva en la mano, o vacío. */
    public static String gun(ItemStack s) { return s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getString("GunId"); }

    /** Enfría el arma: el oficial solo lo hace con quien empuña a través de su propio registro, y sin esto se bloquea para siempre. */
    public static void cool(LivingEntity e) {
        if (HEAT == null || HOLDER == null) return;
        ItemStack s = e.getMainHandItem();
        try { HEAT.invoke((Object) s.getItem(), HOLDER.invoke((Object) e), (Object) s, (Object) e); } catch (Throwable x) { throw new IllegalStateException("Calor del arma de TaCZ", x); }
    }

    /**
     * TaCZ NPCs cambia mobs de estructuras por los suyos mientras se genera el terreno, fuera del hilo del servidor.
     * Aquí se apunta y se repite cuando el mob entra al mundo. Devuelve si hay que saltarse el original.
     */
    public static boolean delay(FinalizeSpawnEvent e) {
        ServerLevel l = e.getLevel().getLevel();
        if (l.getServer().isSameThread()) return false;
        if (e.getSpawnType() == MobSpawnType.STRUCTURE || e.getSpawnType() == MobSpawnType.NATURAL) e.getEntity().getPersistentData().putString(LATE, e.getSpawnType().name());
        return true;
    }

    @SubscribeEvent
    static void join(EntityJoinLevelEvent e) {
        if (!(e.getLevel() instanceof ServerLevel l) || !(e.getEntity() instanceof Mob m) || !m.getPersistentData().contains(LATE)) return;
        var kind = MobSpawnType.valueOf(m.getPersistentData().getString(LATE));
        m.getPersistentData().remove(LATE);
        // en el tick siguiente: el chunk todavía se está cargando
        l.getServer().tell(new net.minecraft.server.TickTask(l.getServer().getTickCount() + 1, () -> {
            if (!m.isRemoved()) replace(new Late(m, l, kind));
        }));
    }

    /** La aparición repetida: el mob ya está en el mundo y cancelarla como se hace al nacer lanza una excepción, así que se quita. */
    private static final class Late extends FinalizeSpawnEvent {
        Late(Mob m, ServerLevel l, MobSpawnType kind) { super(m, l, m.getX(), m.getY(), m.getZ(), l.getCurrentDifficultyAt(m.blockPosition()), kind, null, null); }

        @Override public void setSpawnCancelled(boolean cancel) { if (cancel) getEntity().discard(); }
    }

    private static void replace(FinalizeSpawnEvent e) {
        try {
            if (spawn == null) spawn = MethodHandles.publicLookup().findStatic(Class.forName("mod.cdv.tnpc.TNPC$StructureSpawnHandler"), "onFinalizeSpawn", MethodType.methodType(void.class, FinalizeSpawnEvent.class));
            spawn.invoke(e);
        } catch (Throwable x) { LogUtils.getLogger().warn("TaCZ NPCs no pudo cambiar {}", e.getEntity(), x); }
    }
}
