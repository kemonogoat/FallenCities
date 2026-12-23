package com.fallencities;

import com.fallencities.build.Mobs;
import com.fallencities.plan.Crater;
import com.fallencities.plan.Plants;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3f;

/** Centrales nucleares y cráteres de bomba: radiación cerca del núcleo, que en las gigantes empieza ya de camino, y más zombies. Solo mira a los jugadores, cada dos segundos. */
@EventBusSubscriber(modid = FallenCities.ID)
public final class Fallout {
    private static final String MILK = "fallencities_milk";
    private static final DustParticleOptions DUST = new DustParticleOptions(new Vector3f(.45f, .95f, .25f), 1.1f);
    /** Desde dónde avisa el contador, fuera ya de la zona. */
    private static final int WARN = 9;
    /** En las gigantes: a cuántos bloques del recinto deja de ser un aviso y empieza a debilitar. */
    private static final int WEAK = 60;
    private static int n;

    @SubscribeEvent
    static void tick(ServerTickEvent.Post e) {
        if (++n % 40 != 17) return;
        ServerLevel l = e.getServer().overworld();
        if (l.players().isEmpty()) return;
        WorldPlan w = WorldPlan.of(l);
        if (w == null) return;
        for (ServerPlayer p : l.players()) {
            if (p.isSpectator()) continue;
            Crater k = FCConfig.RADIATION.get() ? Crater.ready(w, p.getBlockX(), p.getBlockZ()) : null;
            if (k != null) dose(l, p, k.inside(p.getX(), p.getY(), p.getZ()), k.hot(p.getX(), p.getY(), p.getZ()));
            Plants.Plant q = FCConfig.NUCLEAR.get() == 0 ? null : w.plants.ready(p.getBlockX(), p.getBlockZ(), Plants.REACH);
            if (q == null || !q.giant && q.dist(p.getX(), p.getZ()) > 24) continue;
            if (FCConfig.RADIATION.get()) dose(l, q, p);
            roam(l, q, p);
        }
    }

    /** La leche limpia los efectos, como siempre, y protege minuto y medio. */
    @SubscribeEvent
    static void drink(LivingEntityUseItemEvent.Finish e) {
        if (e.getEntity() instanceof ServerPlayer p && e.getItem().is(Items.MILK_BUCKET)) p.getPersistentData().putLong(MILK, p.level().getGameTime() + 1800);
    }

    /** 0 nada, 1 cualquier casco, 2 escafandra de buzo de Create o leche: sin efecto. */
    private static int shield(ServerPlayer p) {
        if (p.isCreative() || p.getPersistentData().getLong(MILK) > p.level().getGameTime()) return 2;
        ItemStack h = p.getItemBySlot(EquipmentSlot.HEAD);
        return h.isEmpty() ? 0 : BuiltInRegistries.ITEM.getKey(h.getItem()).getPath().endsWith("diving_helmet") ? 2 : 1;
    }

    private static void dose(ServerLevel l, Plants.Plant q, ServerPlayer p) {
        double in = -1e9, hot = -1e9, core = -1e9;
        for (Plants.Zone z : q.zones) {
            double d = Math.sqrt(p.distanceToSqr(z.x(), z.y(), z.z()));
            in = Math.max(in, z.r() - d); hot = Math.max(hot, z.hot() - d); if (z.core() > 0) core = Math.max(core, z.core() - d);
        }
        // por el aire o bajo tierra llega menos
        if (q.giant) in = Math.max(in, WEAK - q.dist(p.getX(), p.getZ()) - Math.max(0, Math.abs(p.getY() - q.g) - 40));
        dose(l, p, in, hot, core, q.giant ? Plants.REACH - WEAK : WARN);
    }

    /** Lo de siempre: avisa a nueve bloques, debilita dentro y envenena en lo peligroso. Hay que llamarla cada dos segundos. */
    public static void dose(ServerLevel l, ServerPlayer p, double in, double hot) { dose(l, p, in, hot, -1, WARN); }

    /**
     * Radiación sobre un jugador. in, hot y core = cuántos bloques se ha metido en la zona contaminada (debilita), en la peligrosa
     * (envenena) y en la mortal (marchita); negativo, lo que falta para entrar. warn = desde cuántos bloques antes avisa el contador.
     * No mira {@link FCConfig#RADIATION}: eso, quien llama.
     */
    public static void dose(ServerLevel l, ServerPlayer p, double in, double hot, double core, int warn) {
        if (in < -warn) return;
        // motas verdes y chasquidos ya antes de entrar, cada vez más
        double near = Math.min(1, 1 + in / warn);
        l.sendParticles(p, DUST, false, p.getX(), p.getY() + 1.2, p.getZ(), hot > 0 ? 26 : in > 0 ? 14 : warn > WARN ? 2 + (int) (near * 8) : 5, 4, 1.6, 4, 0);
        l.playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.AMBIENT, hot > 0 ? .5f : .25f, hot > 0 ? 2 : in > 0 ? 1.7f : 1.3f);
        if (in <= 0) {
            if (warn > WARN) p.displayClientMessage(Component.translatable("fallencities.radiation").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        int s = shield(p);
        p.displayClientMessage(Component.translatable(hot > 0 && s < 2 ? "fallencities.radiation_hot" : "fallencities.radiation").withStyle(hot > 0 && s < 2 ? ChatFormatting.RED : ChatFormatting.GREEN), true);
        if (s == 2) return;
        if (s == 0 || hot > 0) p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0, true, false, true));
        if (hot <= 0 || s == 1 && l.random.nextInt(3) != 0) return; // con casco, un tercio del daño
        p.addEffect(new MobEffectInstance(MobEffects.POISON, 45, 0, true, false, true)); // medio corazón cada dos segundos; nunca mata
        if (s == 0 && !p.hasEffect(MobEffects.CONFUSION) && l.random.nextInt(3) == 0) p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 160, 0, true, false, true));
        if (core > 0) p.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0, true, false, true)); // medio corazón cada dos segundos, y este sí mata
    }

    /** Caminantes por el recinto, también de día: en el campo no habría ninguno. */
    private static void roam(ServerLevel l, Plants.Plant q, ServerPlayer p) {
        int max = FCConfig.ROAMERS.get();
        if (max == 0 || l.getDifficulty() == Difficulty.PEACEFUL || !l.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
        if (l.getEntitiesOfClass(Monster.class, p.getBoundingBox().inflate(48, 30, 48)).size() >= max * (l.isNight() ? 1.4 : 1)) return;
        for (int k = 0; k < 6; k++) {
            double a = l.random.nextDouble() * Math.PI * 2, r = 24 + l.random.nextDouble() * 20;
            int x = (int) (p.getX() + Math.cos(a) * r), z = (int) (p.getZ() + Math.sin(a) * r);
            if (q.dist(x, z) > 0 || l.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) continue;
            int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos at = new BlockPos(x, y, z);
            if (Math.abs(y - q.g - 1) > 2 || !l.getFluidState(at).isEmpty() || l.getNearestPlayer(x, y, z, 20, false) != null) continue;
            Rand rnd = new Rand(l.random.nextLong());
            String id = Mobs.pick(rnd.chance(.3) ? Mobs.Kind.INFECTED_LAB : Mobs.Kind.WALKERS, rnd);
            Entity t = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(id)).create(l);
            if (!(t instanceof Mob m)) continue;
            m.moveTo(x + .5, y, z + .5, l.random.nextFloat() * 360, 0);
            if (!l.noCollision(m)) { m.discard(); continue; }
            EventHooks.finalizeMobSpawn(m, l, l.getCurrentDifficultyAt(at), MobSpawnType.NATURAL, null);
            if (id.startsWith("minecraft:zombie") && m.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) { m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET)); m.setDropChance(EquipmentSlot.HEAD, .02f); }
            l.addFreshEntity(m);
            return;
        }
    }

    private Fallout() {}
}
