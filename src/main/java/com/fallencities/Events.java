package com.fallencities;

import com.fallencities.build.Mobs;
import com.fallencities.gen.CityGen;
import com.fallencities.plan.City;
import com.fallencities.plan.Lot;
import com.fallencities.plan.Site;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import com.mojang.brigadier.context.CommandContext;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Vida de la ciudad: errantes, cartel al llegar, trenes y órdenes. */
@EventBusSubscriber(modid = FallenCities.ID)
public final class Events {
    private static final String IN = "fallencities_city";
    private static long n;

    @SubscribeEvent
    static void stopped(ServerStoppedEvent e) { WorldPlan.clear(); TRAVEL.clear(); Trains.clear(); }

    /** Viaje pedido con /fallencities tp: primero se genera el destino, sin parar el servidor, y luego se salta. */
    private record Trip(net.minecraft.world.level.ChunkPos to, int x, int z, float yaw, long until) {}

    private static final java.util.Map<java.util.UUID, Trip> TRAVEL = new java.util.HashMap<>();

    private static void travel(ServerLevel l) {
        TRAVEL.entrySet().removeIf(t -> {
            ServerPlayer p = l.getServer().getPlayerList().getPlayer(t.getKey());
            Trip g = t.getValue();
            if (p == null || n > g.until) return true;
            l.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.PORTAL, g.to, 3, new BlockPos(g.x, 0, g.z));
            for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) if (!l.hasChunk(g.to.x + i, g.to.z + j)) return false;
            p.teleportTo(l, g.x + .5, l.getHeight(Heightmap.Types.MOTION_BLOCKING, g.x, g.z) + 1, g.z + .5, g.yaw, 0);
            return true;
        });
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post e) {
        if (!TRAVEL.isEmpty() && n % 10 == 0) travel(e.getServer().overworld());
        if (++n % 20 != 0) return;
        ServerLevel l = e.getServer().overworld();
        if (l.players().isEmpty()) return;
        WorldPlan plan = WorldPlan.of(l);
        if (plan == null) return;
        if (n % 40 == 0) Trains.tick(l, plan);
        if (n % 40 == 20) Vehicles.tick(l);
        for (ServerPlayer p : l.players()) {
            if (p.isSpectator()) continue;
            City c = plan.cityReady(p.getBlockX(), p.getBlockZ(), 0);
            if (c == null && !plan.known(p.getBlockX(), p.getBlockZ(), 0)) continue; // aún planeándose: no es lo mismo que estar fuera
            double d = c == null ? 9 : c.dist(p.getX(), p.getZ());
            welcome(p, c, d);
            if (c != null && d < 1.05) roam(l, c, p, d);
        }
    }

    /** Nombre de la ciudad al entrar, como en un mapa de aventuras. */
    private static void welcome(ServerPlayer p, City c, double d) {
        String now = p.getPersistentData().getString(IN);
        if (c != null && d < .95 && !c.name.equals(now)) {
            p.getPersistentData().putString(IN, c.name);
            p.connection.send(new ClientboundSetTitlesAnimationPacket(20, 70, 30));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("fallencities.population", String.format("%,d", c.population)).withStyle(ChatFormatting.GRAY)));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(c.name).withStyle(ChatFormatting.WHITE)));
        } else if (!now.isEmpty() && (c == null || d > 1.35)) p.getPersistentData().remove(IN);
    }

    /** Unos pocos caminantes por las calles, también de día. */
    private static void roam(ServerLevel l, City c, ServerPlayer p, double d) {
        int max = FCConfig.ROAMERS.get();
        if (max == 0 || l.getDifficulty() == Difficulty.PEACEFUL || !l.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING) || l.random.nextInt(3) != 0) return;
        int have = l.getEntitiesOfClass(Monster.class, p.getBoundingBox().inflate(56, 40, 56)).size(), want = (int) Math.ceil(max * (d < .3 ? 1 : d < .7 ? .8 : .45) * (l.isNight() ? 1.4 : 1));
        if (have >= want) return;
        for (int k = 0; k < 6; k++) {
            double a = l.random.nextDouble() * Math.PI * 2, r = 26 + l.random.nextDouble() * 22;
            int x = (int) (p.getX() + Math.cos(a) * r), z = (int) (p.getZ() + Math.sin(a) * r);
            if (!l.hasChunk(x >> 4, z >> 4) || c.dist(x, z) > 1.05) continue;
            int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(y - c.surf(x, z)) > 5) continue; // azoteas no
            BlockPos at = new BlockPos(x, y, z);
            if (!l.getBlockState(at).getCollisionShape(l, at).isEmpty() || !l.getFluidState(at).isEmpty() || l.getNearestPlayer(x, y, z, 22, false) != null) continue;
            Rand q = new Rand(l.random.nextLong());
            String id = Mobs.pick(q.chance(.1) ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS, q);
            EntityType<?> t = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(id));
            Entity e = t.create(l);
            if (!(e instanceof Mob m)) continue;
            m.moveTo(x + .5, y, z + .5, l.random.nextFloat() * 360, 0);
            if (!l.noCollision(m)) { m.discard(); continue; }
            EventHooks.finalizeMobSpawn(m, l, l.getCurrentDifficultyAt(at), MobSpawnType.NATURAL, null);
            // de día solo aguantan los que llevan algo en la cabeza
            if (id.startsWith("minecraft:zombie") && m.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
                m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                m.setDropChance(EquipmentSlot.HEAD, .02f);
            }
            l.addFreshEntity(m);
            return;
        }
    }

    /* ---------- órdenes ---------- */

    @SubscribeEvent
    static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("fallencities").requires(s -> s.hasPermission(2))
                .then(Commands.literal("locate").executes(c -> locate(c, false, false)).then(Commands.literal("metropolis").executes(c -> locate(c, false, true))))
                .then(Commands.literal("tp").executes(c -> locate(c, true, false)).then(Commands.literal("metropolis").executes(c -> locate(c, true, true))))
                .then(Commands.literal("info").executes(Events::info)));
    }

    private static int locate(CommandContext<CommandSourceStack> c, boolean go, boolean mega) {
        CommandSourceStack s = c.getSource();
        ServerLevel l = s.getServer().overworld();
        WorldPlan p = WorldPlan.of(l);
        BlockPos at = BlockPos.containing(s.getPosition());
        Site t = p == null ? null : p.nearest(at.getX(), at.getZ(), mega ? 7 : 4, mega);
        if (t == null) { s.sendFailure(Component.translatable("fallencities.none")); return 0; }
        City k = p.cityAt(t);
        if (go && s.getEntity() instanceof ServerPlayer pl) {
            // borde de la ciudad por el lado de la avenida principal
            int[] g = k.gates().get(0);
            TRAVEL.put(pl.getUUID(), new Trip(new net.minecraft.world.level.ChunkPos(g[0] >> 4, g[1] >> 4), g[0], g[1], (float) Math.toDegrees(Math.atan2(-(k.cx - g[0]), k.cz - g[1])), n + 1200));
        }
        String cmd = "/tp @s " + k.cx + " " + ((int) k.surf(k.cx, k.cz) + 3) + " " + k.cz;
        s.sendSuccess(() -> Component.translatable("fallencities.found", k.name, k.cx, k.cz, (int) Math.hypot(k.cx - at.getX(), k.cz - at.getZ())).withStyle(st -> st.withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, cmd)).withColor(ChatFormatting.GREEN)), false);
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> c) {
        CommandSourceStack s = c.getSource();
        WorldPlan p = WorldPlan.of(s.getServer().overworld());
        BlockPos at = BlockPos.containing(s.getPosition());
        City k = p == null ? null : p.cityNear(at.getX(), at.getZ(), 0);
        if (k == null) { s.sendFailure(Component.translatable("fallencities.outside")); return 0; }
        Map<String, Integer> m = new TreeMap<>();
        for (Lot o : k.lots) m.merge(o.type, 1, Integer::sum);
        s.sendSuccess(() -> Component.literal(k.name + " (" + k.R + ")\n" + m + "\nmetro: " + k.metro.stream().flatMap(q -> q.stations.stream().map(o -> o.name() + (q.alongX ? " " + o.u() + "," + q.line : " " + q.line + "," + o.u()))).toList()), false);
        long q = Math.max(1, CityGen.CHUNKS.sum());
        s.sendSuccess(() -> Component.literal(String.format("%d chunks, %.1f ms", q, CityGen.NANOS.sum() / 1e6 / q)), false);
        for (Lot o : k.lots) if (o.has(at.getX(), at.getZ())) s.sendSuccess(() -> Component.literal("> " + o.type + " " + o.seed), false);
        return 1;
    }

    private Events() {}
}
