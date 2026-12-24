package com.fallencities;

import com.fallencities.build.Mobs;
import com.fallencities.plan.Big;
import com.fallencities.plan.City;
import com.fallencities.plan.Crater;
import com.fallencities.plan.Lot;
import com.fallencities.plan.Plants;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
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

/** Centrales nucleares, Prípiat entera y cráteres de bomba: radiación, que en la de Chernóbil y su ciudad empieza ya de camino, y más zombies. Solo mira a los jugadores, cada dos segundos, y no planea nada: usa lo que ya esté calculado. */
@EventBusSubscriber(modid = FallenCities.ID)
public final class Fallout {
    private static final String MILK = "fallencities_milk";
    private static final DustParticleOptions DUST = new DustParticleOptions(new Vector3f(.45f, .95f, .25f), 1.1f);
    /** Desde dónde avisa el contador, fuera ya de la zona. */
    private static final int WARN = 9;
    /** En la de Chernóbil: a cuántos bloques del recinto deja de ser un aviso y empieza a debilitar. También, desde dónde avisa Prípiat. */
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
            if (FCConfig.RADIATION.get()) {
                Dose d = measure(w, p.getX(), p.getY(), p.getZ());
                if (d != null) dose(l, p, d.in, d.hot, d.core, d.warn, d.soft);
            }
            Plants.Plant q = plant(w, p.getX(), p.getZ());
            if (q != null) roam(l, q, p);
        }
    }

    private static Plants.Plant plant(WorldPlan w, double x, double z) {
        Plants.Plant q = w.plants.ready((int) Math.floor(x), (int) Math.floor(z), Plants.REACH);
        return q != null && !q.giant && q.dist(x, z) > 24 ? null : q;
    }

    /**
     * Lo que se recibe en un punto: cuántos bloques se ha entrado en cada zona (negativo, lo que falta) y desde cuántos avisa el contador.
     * soft = solo el fondo de la ciudad: contador más callado y sin cartel fijo.
     */
    public record Dose(double in, double hot, double core, int warn, boolean soft) {
        /** Lo peor de las dos; null si no hay ninguna. */
        private static Dose max(Dose a, Dose b) {
            if (a == null || b == null) return a == null ? b : a;
            return new Dose(Math.max(a.in, b.in), Math.max(a.hot, b.hot), Math.max(a.core, b.core), Math.max(a.warn, b.warn), (a.soft || a.in <= 0) && (b.soft || b.in <= 0));
        }

        private Dose near() { return in < -warn ? null : this; }
    }

    /** Lo peor de cráter, central y ciudad en una sola dosis, sin sumarlas. No calcula nada que no lo esté ya: lo que falta lo encarga. */
    public static Dose measure(WorldPlan w, double x, double y, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        Crater k = Crater.ready(w, bx, bz);
        Dose d = k == null ? null : new Dose(k.inside(x, y, z), k.hot(x, y, z), -1, WARN, false).near();
        Plants.Plant q = plant(w, x, z), way = w.plants.way(bx, bz);
        if (q != null) d = Dose.max(d, dose(q, x, y, z));
        if (way != null && way != q) d = Dose.max(d, dose(way, x, y, z));
        City c = w.cityReady(bx, bz, WEAK);
        return c != null && c.pripyat ? Dose.max(d, dose(c, x, y, z)) : d;
    }

    /* ---------- Prípiat ---------- */

    /** Punto caliente de la ciudad: debilita a r bloques y envenena a hot. */
    public record Spot(String what, double x, double y, double z, double r, double hot) {}

    private static final Map<City, List<Spot>> SPOTS = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * Los puntos calientes de Prípiat: el parque de atracciones, el sótano de cada hospital (donde quedó la ropa de los bomberos) y un par de
     * calles sorteadas. Salen del plano ya hecho; si le falta el parque o el hospital, se sortea un sitio por la semilla.
     */
    public static List<Spot> spots(City c) {
        return SPOTS.computeIfAbsent(c, o -> {
            List<Spot> l = new ArrayList<>();
            Rand r = new Rand(Rand.hash(o.seed, 0x1986, 426));
            for (Big b : o.bigs) if (b.type == Struct.PRIPYAT && b.park) l.add(new Spot("parque", (b.x0 + b.x1) / 2., b.level + 1, (b.z0 + b.z1) / 2., 44, 15));
            for (Lot t : o.lots) if (t.type.contains("hospital")) l.add(new Spot("hospital", (t.x0 + t.x1) / 2., t.level - 6, (t.z0 + t.z1) / 2., 26, 10));
            for (int k = 0; k < 4; k++) {
                String what = k == 0 ? "parque" : k == 1 ? "hospital" : "calle";
                double a = r.d(0, Math.PI * 2), q = o.R * r.d(k == 0 ? .12 : .3, k == 0 ? .2 : .75), x = o.cx + Math.cos(a) * q, z = o.cz + Math.sin(a) * q;
                if (k < 2 && l.stream().anyMatch(s -> s.what.equals(what))) continue;
                l.add(new Spot(what, x, o.surf(x, z) + 1, z, 30, k < 2 ? 12 : 8));
            }
            return l;
        });
    }

    /** Fondo flojo en toda la ciudad, desde el borde de su contorno; a más de treinta de alto o veinte de hondo va llegando menos: el metro y los áticos son un respiro. */
    private static Dose dose(City c, double x, double y, double z) {
        double dy = y - c.surf(x, z), away = Math.max(0, dy > 0 ? dy - 30 : -dy - 20), in = Math.min(WEAK, (1 - c.dist(x, z)) * c.R) - away * 3, near = -1e9, hot = -1e9;
        for (Spot s : spots(c)) { double d = Math.sqrt((s.x - x) * (s.x - x) + (s.y - y) * (s.y - y) + (s.z - z) * (s.z - z)); near = Math.max(near, s.r - d); hot = Math.max(hot, s.hot - d); }
        return new Dose(Math.max(in, near), hot, -1, WEAK, near <= 0).near();
    }

    /* ---------- efectos ---------- */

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

    private static Dose dose(Plants.Plant q, double x, double y, double z) {
        double in = -1e9, hot = -1e9, core = -1e9;
        for (Plants.Zone o : q.zones) {
            double d = Math.sqrt((o.x() - x) * (o.x() - x) + (o.y() - y) * (o.y() - y) + (o.z() - z) * (o.z() - z));
            in = Math.max(in, o.r() - d); hot = Math.max(hot, o.hot() - d); if (o.core() > 0) core = Math.max(core, o.core() - d);
        }
        // por el aire o bajo tierra llega menos
        if (q.giant) in = Math.max(in, WEAK - q.dist(x, z) - Math.max(0, Math.abs(y - q.g) - 40));
        return new Dose(in, hot, core, q.giant ? Plants.REACH - WEAK : WARN, false).near();
    }

    /** Lo de siempre: avisa a nueve bloques, debilita dentro y envenena en lo peligroso. Hay que llamarla cada dos segundos. */
    public static void dose(ServerLevel l, ServerPlayer p, double in, double hot) { dose(l, p, in, hot, -1, WARN, false); }

    /**
     * Radiación sobre un jugador. in, hot y core = cuántos bloques se ha metido en la zona contaminada (debilita), en la peligrosa
     * (envenena) y en la mortal (marchita); negativo, lo que falta para entrar. warn = desde cuántos bloques antes avisa el contador.
     * soft = el fondo de Prípiat: menos motas, el chasquido bajo y el cartel solo al entrar y cada veinte segundos.
     * No mira {@link FCConfig#RADIATION}: eso, quien llama.
     */
    public static void dose(ServerLevel l, ServerPlayer p, double in, double hot, double core, int warn, boolean soft) {
        if (in < -warn) return;
        soft &= in > 0 && hot <= 0;
        // motas verdes y chasquidos ya antes de entrar, cada vez más
        double near = Math.min(1, 1 + in / warn);
        l.sendParticles(p, DUST, false, p.getX(), p.getY() + 1.2, p.getZ(), hot > 0 ? 26 : soft ? 4 : in > 0 ? 14 : warn > WARN ? 2 + (int) (near * 8) : 5, 4, 1.6, 4, 0);
        l.playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.AMBIENT, hot > 0 ? .5f : soft ? .1f : .25f, hot > 0 ? 2 : in > 0 ? 1.7f : 1.3f);
        if (in <= 0) {
            if (warn > WARN) p.displayClientMessage(Component.translatable("fallencities.radiation").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        int s = shield(p);
        if (!soft || in < 16 || n / 40 % 10 == 0) p.displayClientMessage(Component.translatable(hot > 0 && s < 2 ? "fallencities.radiation_hot" : "fallencities.radiation").withStyle(hot > 0 && s < 2 ? ChatFormatting.RED : ChatFormatting.GREEN), true);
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
