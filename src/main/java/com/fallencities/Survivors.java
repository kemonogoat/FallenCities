package com.fallencities;

import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Supervivientes de campamentos y bases. El bando y el grupo van en los datos guardados de cada mob y se hacen cumplir con eventos,
 * así que sirve cualquier mob: los de TaCZ NPCs si está y, si no, los de Minecraft. No usa ninguna clase de otros mods.
 */
@EventBusSubscriber(modid = FallenCities.ID)
public final class Survivors {
    public enum Side {
        /** Nunca ataca a un jugador: huye, y se defiende de los zombies si puede. */
        PASSIVE("green", 0x4E7A3A, ChatFormatting.GREEN),
        /** Responde todo el grupo si atacan a uno. */
        NEUTRAL("yellow", 0xC9A13B, ChatFormatting.YELLOW),
        /** Ataca a los jugadores en cuanto los ve. */
        HOSTILE("red", 0x8C2A22, ChatFormatting.RED);

        /** Tinte de sus estandartes y mantas. */
        public final String color;
        private final int cloth;
        private final ChatFormatting text;

        Side(String color, int cloth, ChatFormatting text) { this.color = color; this.cloth = cloth; this.text = text; }

        public static Side pick(Rand r) {
            double p = FCConfig.PASSIVE.get(), n = FCConfig.NEUTRAL.get(), h = FCConfig.HOSTILE.get(), q = r.d() * (p + n + h);
            return q < p || p + n + h == 0 ? PASSIVE : q < p + n ? NEUTRAL : HOSTILE;
        }
    }

    private static final String MARK = "fc_survivor", SIDE = "fc_side", GROUP = "fc_group", HOME = "fc_home", ROAM = "fc_roam";
    /** Bloques a los que aparecen y a los que se avisa al resto del grupo; tiempo que les dura el enfado, en ticks. */
    private static final int NEAR = 80, ALERT = 64, ANGER = 6000;
    private static final Map<Long, Map<UUID, Long>> ANGRY = new HashMap<>();

    private Survivors() {}

    static void clear() { ANGRY.clear(); com.fallencities.plan.Hold.clear(); }

    /* ---------- aparición ---------- */

    /** Marcador que se guarda con el chunk donde estará uno: aparece una sola vez, cuando alguien se acerca. roam = cuánto se aleja de su puesto. */
    public static CompoundTag marker(Side side, long group, long seed, int roam) {
        CompoundTag t = new CompoundTag();
        t.putString("id", "minecraft:marker");
        ListTag tags = new ListTag();
        for (String k : new String[]{MARK, SIDE + ":" + side.name(), GROUP + ":" + group, "fc_seed:" + seed, ROAM + ":" + roam}) tags.add(StringTag.valueOf(k));
        t.put("Tags", tags);
        return t;
    }

    /** Hasta tres por pasada, del más cercano al más lejano. */
    static void tick(ServerLevel l) {
        if (l.players().isEmpty()) return;
        Set<Marker> near = new HashSet<>();
        for (ServerPlayer p : l.players()) if (!p.isSpectator()) near.addAll(l.getEntitiesOfClass(Marker.class, p.getBoundingBox().inflate(NEAR), e -> e.getTags().contains(MARK)));
        if (near.isEmpty()) return;
        List<Marker> all = new ArrayList<>(near);
        all.sort(Comparator.comparingDouble(e -> { Player p = l.getNearestPlayer(e, -1); return p == null ? 1e9 : e.distanceToSqr(p); }));
        int n = 0;
        for (Marker e : all) {
            if (!l.isPositionEntityTicking(e.blockPosition())) continue;
            if (spawn(l, e) && ++n == 3) return;
        }
    }

    private static String tag(Entity e, String key) { for (String k : e.getTags()) if (k.startsWith(key + ":")) return k.substring(key.length() + 1); return ""; }

    private static long number(Entity e, String key) { try { return Long.parseLong(tag(e, key)); } catch (NumberFormatException x) { return 0; } }

    private static boolean spawn(ServerLevel l, Marker at) {
        Side side;
        try { side = Side.valueOf(tag(at, SIDE)); } catch (IllegalArgumentException x) { at.discard(); return false; }
        Rand r = new Rand(number(at, "fc_seed"));
        String id = mob(side, r);
        if (id == null) { at.discard(); return false; }
        boolean peace = l.getDifficulty() == Difficulty.PEACEFUL;
        CompoundTag t = new CompoundTag(), own = new CompoundTag();
        own.putString(SIDE, side.name()); own.putLong(GROUP, number(at, GROUP)); own.putLong(HOME, at.blockPosition().asLong()); own.putInt(ROAM, (int) number(at, ROAM));
        t.putString("id", id);
        t.putString("DeathLootTable", FallenCities.ID + ":entities/survivor");
        t.putBoolean("PersistenceRequired", true);
        t.put("NeoForgeData", own);
        boolean npc = id.startsWith("tacznpcs:");
        if (npc) {
            CompoundTag skin = new CompoundTag();
            skin.putString("texture", "tacznpcs:entity/" + (side == Side.PASSIVE ? r.pick("villager1", "villager2", "default") : side == Side.HOSTILE ? r.pick("illager1", "illager2") : r.pick("default", "villager1", "illager2")) + ".png");
            skin.putBoolean("slim", false);
            t.put("skin", skin);
        }
        Entity e = EntityType.loadEntityRecursive(t, l, x -> x);
        if (!(e instanceof Mob m)) { at.discard(); FallenCities.LOG.warn("[FallenCities] {} no sirve como superviviente", id); return false; }
        if (peace && m instanceof Enemy) { m.discard(); return false; } // en pacífico desaparecería: espera
        if (!room(l, m, at)) { m.discard(); at.discard(); return false; }
        m.setYRot(r.i(360)); m.setYHeadRot(m.getYRot());
        at.discard(); // pase lo que pase no se repite
        EventHooks.finalizeMobSpawn(m, l, l.getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.STRUCTURE, null);
        m.setPersistenceRequired();
        if (m instanceof Raider q) q.setCanJoinRaid(false);
        m.setCustomName(Component.literal(r.pick(NAMES)).withStyle(side.text));
        dress(m, side, r);
        if (npc) arm(m, side, r);
        return l.addFreshEntity(m);
    }

    /** Su sitio o uno de al lado donde quepa. */
    private static boolean room(ServerLevel l, Mob m, Marker at) {
        int[] near = {0, 1, -1};
        for (int dy = 0; dy < 3; dy++) for (int dx : near) for (int dz : near) {
            m.moveTo(at.getX() + dx, at.getY() + dy, at.getZ() + dz, 0, 0);
            if (l.noCollision(m)) return true;
        }
        return false;
    }

    /** Uno de la lista de armas de fuego si su mod está; si no, el de Minecraft que toque. null = listas vacías. */
    private static String mob(Side side, Rand r) {
        String s = pick(FCConfig.GUNNERS.get(), r);
        return s != null ? s : pick((side == Side.PASSIVE ? FCConfig.UNARMED : FCConfig.ARMED).get(), r);
    }

    private static String pick(List<? extends String> list, Rand r) {
        Map<String, Double> w = new java.util.LinkedHashMap<>();
        double sum = 0;
        for (String s : list) {
            String[] p = s.split("\\*");
            ResourceLocation id = ResourceLocation.tryParse(p[0].trim());
            if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id)) continue;
            double k = 1;
            try { if (p.length > 1) k = Math.max(0, Double.parseDouble(p[1].trim())); } catch (NumberFormatException x) { k = 1; }
            w.merge(id.toString(), k, Double::sum); sum += k;
        }
        double q = r.d() * sum;
        for (var e : w.entrySet()) if ((q -= e.getValue()) < 0) return e.getKey();
        return null;
    }

    private static final String[] NAMES = {"Marta", "Rubén", "Inés", "Tomás", "Lola", "Bruno", "Nadia", "Víctor", "Elsa", "Darío", "Carmen", "Iván", "Rosa", "Hugo", "Alba", "Simón", "Vera", "Mateo", "Julia", "Óscar", "Noa", "Pablo", "Irene",
            "Gael", "Sara", "Félix", "Clara", "Joel", "Aurora", "Nico", "Berta", "Lucas", "Olga", "Saúl", "Diana", "Raúl", "Emma", "Leo", "Paula", "Adrián"};

    /** Ropa del color del bando: es lo que los distingue de lejos. */
    private static void dress(Mob m, Side side, Rand r) {
        wear(m, EquipmentSlot.CHEST, dyed(Items.LEATHER_CHESTPLATE, side));
        if (r.chance(.6)) wear(m, EquipmentSlot.LEGS, dyed(Items.LEATHER_LEGGINGS, side));
        if (r.chance(.7)) wear(m, EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
        if (r.chance(side == Side.PASSIVE ? .15 : .45)) wear(m, EquipmentSlot.HEAD, r.chance(.4) ? new ItemStack(Items.IRON_HELMET) : dyed(Items.LEATHER_HELMET, side));
    }

    private static ItemStack dyed(Item i, Side side) { ItemStack s = new ItemStack(i); s.set(DataComponents.DYED_COLOR, new DyedItemColor(side.cloth, false)); return s; }

    private static void wear(Mob m, EquipmentSlot at, ItemStack s) { m.setItemSlot(at, s); m.setDropChance(at, .03f); }

    /** Sus armas casi nunca caen: lo que sueltan es munición. */
    private static void arm(Mob m, Side side, Rand r) {
        Item gun = BuiltInRegistries.ITEM.get(ResourceLocation.parse("tacz:modern_kinetic_gun"));
        if (gun == Items.AIR) return;
        String[] g = (side == Side.PASSIVE ? r.pick("glock_17 SEMI 17", "m1911 SEMI 7", "taurus943 SEMI 9", "rhino357 SEMI 6")
                : r.pick("glock_17 SEMI 17", "cz75 AUTO 16", "m870 SEMI 5", "kar98 SEMI 5", "ak47 SEMI 30", "m16a1 SEMI 20", "ump45 AUTO 25")).split(" ");
        CompoundTag t = new CompoundTag();
        t.putString("GunId", "tacz:" + g[0]); t.putString("GunFireMode", g[1]); t.putInt("GunCurrentAmmoCount", Integer.parseInt(g[2])); t.putBoolean("HasBulletInBarrel", true);
        ItemStack s = new ItemStack(gun);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        m.setItemSlot(EquipmentSlot.MAINHAND, s);
        m.setDropChance(EquipmentSlot.MAINHAND, .06f);
    }

    /* ---------- bandos ---------- */

    /** Bando de una entidad, o null si no es un superviviente de los nuestros. */
    public static Side side(Entity e) {
        if (!(e instanceof Mob) || !e.getPersistentData().contains(SIDE)) return null;
        try { return Side.valueOf(e.getPersistentData().getString(SIDE)); } catch (IllegalArgumentException x) { return null; }
    }

    public static long group(Entity e) { return e.getPersistentData().getLong(GROUP); }

    private static boolean angry(Entity e, Player p) {
        Map<UUID, Long> m = ANGRY.get(group(e));
        Long t = m == null ? null : m.get(p.getUUID());
        return t != null && t > e.level().getGameTime();
    }

    /** ¿Puede ese superviviente atacar a ese objetivo? */
    private static boolean may(Mob m, Side s, LivingEntity to) {
        if (to instanceof Player p) return s == Side.HOSTILE || s == Side.NEUTRAL && angry(m, p);
        Side o = side(to);
        return o == null || o != s && (o == Side.HOSTILE || s == Side.HOSTILE);
    }

    @SubscribeEvent
    static void target(LivingChangeTargetEvent e) {
        LivingEntity to = e.getNewAboutToBeSetTarget();
        if (to == null || e.getEntity().level().isClientSide || !(e.getEntity() instanceof Mob m)) return;
        Side s = side(m);
        if (s != null && !may(m, s, to)) e.setCanceled(true);
    }

    @SubscribeEvent
    static void hurt(LivingIncomingDamageEvent e) {
        LivingEntity v = e.getEntity();
        if (!(v.level() instanceof ServerLevel l) || !(e.getSource().getEntity() instanceof LivingEntity by) || by == v) return;
        Side from = side(by), s = side(v);
        if (from != null && (s != null || v instanceof Player) && !may((Mob) by, from, v)) { e.setCanceled(true); return; } // bala perdida
        if (s == null || s == Side.PASSIVE || !(by instanceof ServerPlayer p) || p.isCreative() || p.isSpectator()) return;
        ANGRY.computeIfAbsent(group(v), k -> new HashMap<>()).put(p.getUUID(), l.getGameTime() + ANGER);
        for (Mob m : l.getEntitiesOfClass(Mob.class, v.getBoundingBox().inflate(ALERT), m -> side(m) != null && group(m) == group(v))) if (m.getTarget() == null || m == v) m.setTarget(p);
    }

    /** Al aparecer y cada vez que se carga su chunk: las metas no se guardan con el mob. */
    @SubscribeEvent
    static void joined(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide || !(e.getEntity() instanceof Mob m)) return;
        Side s = side(m);
        if (s == null) return;
        CompoundTag t = m.getPersistentData();
        m.restrictTo(BlockPos.of(t.getLong(HOME)), Math.max(4, t.getInt(ROAM)));
        if (!(m instanceof PathfinderMob q) || !m.getBrain().getMemories().isEmpty()) return; // los aldeanos piensan de otra forma y ya huyen solos
        q.goalSelector.addGoal(5, new MoveTowardsRestrictionGoal(q, 1));
        if (s == Side.PASSIVE) q.goalSelector.addGoal(1, new PanicGoal(q, 1.2));
        if (m instanceof AbstractIllager) q.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(q, Monster.class, 5, true, false, x -> !(x instanceof AbstractIllager)));
        else if (s == Side.HOSTILE) q.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(q, Player.class, true));
    }
}
