package com.fallencities;

import com.fallencities.build.Mobs;
import com.fallencities.plan.City;
import com.fallencities.plan.Mast;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import java.util.concurrent.CompletableFuture;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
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
    static void stopped(ServerStoppedEvent e) { WorldPlan.clear(); Trains.clear(); Vehicles.clear(); Survivors.clear(); Models.clear(); }

    /** Otro mod va a preguntar por las estaciones en cuanto entre alguien: que ya estén situadas. */
    @SubscribeEvent
    static void started(net.neoforged.neoforge.event.server.ServerStartedEvent e) {
        ServerLevel l = e.getServer().overworld();
        WorldPlan plan = com.fallencities.plan.Rail.LIVE ? WorldPlan.of(l) : null;
        if (plan != null) plan.warm(l.getSharedSpawnPos().getX(), l.getSharedSpawnPos().getZ(), 5);
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post e) {
        ServerLevel l = e.getServer().overworld();
        if (++n % 10 == 5) Vehicles.tick(l);
        if (n % 10 == 0) Survivors.tick(l);
        if (n % 20 == 7) Rotors.tick(l);
        if (n % 20 != 0 || l.players().isEmpty()) return;
        WorldPlan plan = WorldPlan.of(l);
        if (plan == null) return;
        if (n % 40 == 0) Trains.tick(l, plan);
        for (ServerPlayer p : l.players()) {
            if (p.isSpectator()) continue;
            City c = plan.cityReady(p.getBlockX(), p.getBlockZ(), 0);
            if (c == null && !plan.known(p.getBlockX(), p.getBlockZ(), 0)) continue; // aún planeándose: no es lo mismo que estar fuera
            double d = c == null ? 9 : c.dist(p.getX(), p.getZ());
            welcome(p, c, d);
            if (c != null && d < 1.05) { roam(l, c, p, d); Fauna.tick(l, c, p); }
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

    /** Caminantes por las calles, también de día y en grupos pequeños. El tope es por jugador, y con el servidor apurado no sale ninguno. */
    private static void roam(ServerLevel l, City c, ServerPlayer p, double d) {
        int max = FCConfig.ROAMERS.get();
        if (max == 0 || l.getDifficulty() == Difficulty.PEACEFUL || !l.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING) || l.random.nextInt(2) != 0 || l.getServer().getAverageTickTimeNanos() > 42_000_000L) return;
        int want = (int) Math.ceil(max * (d < .3 ? 1 : d < .7 ? .85 : .5) * (l.isNight() ? 1.4 : 1)), left = want - l.getEntitiesOfClass(Monster.class, p.getBoundingBox().inflate(56, 40, 56)).size();
        if (left <= 0) return;
        left = Math.min(left, 1 + l.random.nextInt(3));
        for (int k = 0; k < 6; k++) {
            double a = l.random.nextDouble() * Math.PI * 2, r = 26 + l.random.nextDouble() * 22;
            int x = (int) (p.getX() + Math.cos(a) * r), z = (int) (p.getZ() + Math.sin(a) * r), n = 0;
            for (int q = 0; q < left * 2 && n < left; q++) if (walker(l, c, x + (q == 0 ? 0 : l.random.nextInt(7) - 3), z + (q == 0 ? 0 : l.random.nextInt(7) - 3))) n++; else if (q == 0) break;
            if (n > 0) return;
        }
    }

    private static boolean walker(ServerLevel l, City c, int x, int z) {
        if (l.getChunkSource().getChunkNow(x >> 4, z >> 4) == null || c.dist(x, z) > 1.05 || com.fallencities.plan.Hold.guards(c, x, z)) return false;
        int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (Math.abs(y - c.surf(x, z)) > 5) return false; // azoteas no
        com.fallencities.plan.Rift g = com.fallencities.plan.Rift.of(WorldPlan.of(l), c);
        if (g != null && g.at(x, z) < 3) return false; // ni en el filo de una grieta
        BlockPos at = new BlockPos(x, y, z);
        if (!l.getBlockState(at).getCollisionShape(l, at).isEmpty() || !l.getFluidState(at).isEmpty() || l.getNearestPlayer(x, y, z, 22, false) != null) return false;
        Rand q = new Rand(l.random.nextLong());
        String id = Mobs.pick(c.mega ? Struct.METROPOLIS : Struct.TOWN, q.chance(.1) ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS, q);
        EntityType<?> t = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(id));
        Entity e = t.create(l);
        if (!(e instanceof Mob m)) return false;
        m.moveTo(x + .5, y, z + .5, l.random.nextFloat() * 360, 0);
        if (!l.noCollision(m)) { m.discard(); return false; }
        EventHooks.finalizeMobSpawn(m, l, l.getCurrentDifficultyAt(at), MobSpawnType.NATURAL, null);
        // de día solo aguantan los que llevan algo en la cabeza
        if (id.startsWith("minecraft:zombie") && m.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
            m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
            m.setDropChance(EquipmentSlot.HEAD, .02f);
        }
        l.addFreshEntity(m);
        return true;
    }

    /* ---------- órdenes ---------- */

    /** Se suman al /locate de Minecraft, con sus mismos permisos y su misma respuesta. */
    @SubscribeEvent
    static void commands(RegisterCommandsEvent e) {
        var root = Commands.literal("locate").requires(s -> s.hasPermission(2))
                .then(Commands.literal(FallenCities.ID + ":towns").executes(c -> locate(c.getSource(), WorldPlan.Kind.TOWN)))
                .then(Commands.literal(FallenCities.ID + ":metropolis").executes(c -> locate(c.getSource(), WorldPlan.Kind.METROPOLIS)))
                .then(Commands.literal(FallenCities.ID + ":farms").executes(c -> farms(c.getSource())))
                .then(Commands.literal(FallenCities.ID + ":towers").executes(c -> towers(c.getSource())))
                .then(Commands.literal(FallenCities.ID + ":mineshaft").executes(c -> search(c.getSource(), "_place", (p, at) -> { var o = p.mineshafts.nearest(at.getX(), at.getZ(), 6); return o == null ? null : new Found(Component.translatable("fallencities.mineshaft"), o.arrival(), (int) o.f.toYRot()); })))
                .then(Commands.literal(FallenCities.ID + ":bunkers").executes(c -> search(c.getSource(), "_bunker", (p, at) -> { var b = p.bunkers.nearest(at.getX(), at.getZ(), 6); return b == null ? null : new Found(Component.translatable("fallencities.bunker"), b.arrival(), (int) b.front.getOpposite().toYRot()); })))
                .then(Commands.literal(FallenCities.ID + ":mines").executes(c -> search(c.getSource(), "_mine", (p, at) -> { var q = p.quarries.nearest(at.getX(), at.getZ(), 7); return q == null ? null : new Found(Component.translatable("fallencities.mine"), q.arrival(), q.yaw()); })))
                .then(Commands.literal(FallenCities.ID + ":nuclear").executes(c -> nuclear(c.getSource(), false, "_nuclear")))
                .then(Commands.literal(FallenCities.ID + ":chernobyl").executes(c -> nuclear(c.getSource(), true, "_place")))
                .then(Commands.literal(FallenCities.ID + ":pripyat").executes(c -> search(c.getSource(), "_place", (p, at) -> { City k = com.fallencities.plan.Pripyat.nearest(p, at.getX(), at.getZ(), 14); return k == null ? null : new Found(Component.literal(k.name), k.arrival(), -90); })));
        root.then(Commands.literal(FallenCities.ID + ":survivor_base").executes(c -> search(c.getSource(), "_place", (p, at) -> { var h = com.fallencities.plan.Hold.nearest(p, at.getX(), at.getZ(), 5); return h == null ? null : new Found(Component.translatable("fallencities.survivor_base"), h.arrival(), (int) h.lot.front.getOpposite().toYRot()); })));
        root.then(Commands.literal(FallenCities.ID + ":crater").executes(c -> search(c.getSource(), "_place", (p, at) -> { var k = com.fallencities.plan.Crater.nearest(p, at.getX(), at.getZ(), 14); return k == null ? null : new Found(Component.translatable("fallencities.crater"), k.arrival(), k.yaw()); })));
        root.then(Commands.literal(FallenCities.ID + ":rift").executes(c -> search(c.getSource(), "_place", (p, at) -> { City k = com.fallencities.plan.Fate.nearest(p, com.fallencities.plan.Fate::rift, at.getX(), at.getZ(), 14); var q = com.fallencities.plan.Rift.of(p, k); return q == null ? null : new Found(Component.translatable("fallencities.rift"), q.arrival(), q.yaw()); })));
        root.then(Commands.literal(FallenCities.ID + ":overgrown").executes(c -> search(c.getSource(), "_place", (p, at) -> { City k = com.fallencities.plan.Overgrowth.nearest(p, at.getX(), at.getZ(), 14); var o = com.fallencities.plan.Overgrowth.of(p, k); return o == null ? null : new Found(Component.translatableWithFallback("fallencities.overgrown", "Ciudad invadida por el bosque"), o.arrival(), -90); })));
        root.then(Commands.literal(FallenCities.ID + ":unknown_city").executes(c -> search(c.getSource(), "_place", (p, at) -> { City k = com.fallencities.plan.Fate.nearest(p, com.fallencities.plan.Fate::unknown, at.getX(), at.getZ(), 14); return k == null ? null : new Found(Component.translatable("fallencities.unknown_city"), k.arrival(), -90); })));
        root.then(Commands.literal(FallenCities.ID + ":infected_city").executes(c -> search(c.getSource(), "_place", (p, at) -> { City k = com.fallencities.plan.Infection.nearest(p, at.getX(), at.getZ(), 20); return k == null ? null : new Found(Component.translatableWithFallback("fallencities.infected_city", "Ciudad infectada de sculk"), k.arrival(), -90); })));
        root.then(Commands.literal(FallenCities.ID + ":stadium").executes(c -> search(c.getSource(), "_place", (p, at) -> { var q = com.fallencities.plan.Big.nearest(p, Struct.STADIUM, at.getX(), at.getZ(), 6); return q == null ? null : new Found(Component.translatable("fallencities.stadium"), q.arrival(), q.yaw()); })));
        root.then(Commands.literal(FallenCities.ID + ":mall").executes(c -> search(c.getSource(), "_place", (p, at) -> { var q = com.fallencities.plan.Big.nearest(p, Struct.MALL, at.getX(), at.getZ(), 6); return q == null ? null : new Found(Component.translatable("fallencities.mall"), q.arrival(), q.yaw()); })));
        root.then(Commands.literal(FallenCities.ID + ":eiffel").executes(c -> search(c.getSource(), "_place", (p, at) -> { var q = com.fallencities.plan.Big.nearest(p, Struct.EIFFEL, at.getX(), at.getZ(), 6); return q == null ? null : new Found(Component.translatable("fallencities.eiffel"), q.arrival(), q.yaw()); })));
        root.then(Commands.literal(FallenCities.ID + ":tokyo3").executes(c -> search(c.getSource(), "_place", (p, at) -> { var q = p.tokyo(); if (q == null) return null; int[] g = q.gate(net.minecraft.core.Direction.SOUTH); return new Found(Component.translatable("fallencities.tokyo3"), new net.minecraft.core.BlockPos(g[0], q.ground + 2, g[1]), 180); })));
        for (Struct t : Struct.values()) if (t.place != null && t != Struct.CRYSTAL_CAVE) root.then(Commands.literal(FallenCities.ID + ":" + t.key).executes(c -> search(c.getSource(), "_place", (p, at) -> { var q = p.landmarks.nearest(t, at.getX(), at.getZ(), 5); return q == null ? null : new Found(Component.translatable("fallencities." + t.key), q.arrival(), q.yaw()); })));
        // con las cavernas de cristal, lleva a la bajada de la más cercana
        root.then(Commands.literal(FallenCities.ID + ":crystal_cave").executes(c -> search(c.getSource(), "_place", (p, at) -> {
            Component name = Component.translatable("fallencities.crystal_cave");
            if (FCConfig.caverns()) {
                var m = com.fallencities.plan.Cavern.nearestMouth(p, at.getX(), at.getZ(), 2);
                return m == null ? null : new Found(name, m.arrival(), 0);
            }
            var q = p.landmarks.nearest(Struct.CRYSTAL_CAVE, at.getX(), at.getZ(), 5);
            return q == null ? null : new Found(name, q.arrival(), q.yaw());
        })));
        e.getDispatcher().register(root);
    }

    /** Lo encontrado: nombre, dónde aparece quien viaja y hacia dónde mira. */
    private record Found(Component name, BlockPos to, int yaw) {}

    private static int locate(CommandSourceStack s, WorldPlan.Kind kind) {
        return search(s, "", (p, at) -> { City k = p.cityAt(p.nearest(at.getX(), at.getZ(), 7, kind)); return k == null ? null : new Found(Component.literal(k.name), k.arrival(), -90); }); // mirando a la ciudad
    }

    private static int towers(CommandSourceStack s) {
        return search(s, "_tower", (p, at) -> { Mast m = p.nearestMast(at.getX(), at.getZ(), 7); return m == null ? null : new Found(Component.translatable("fallencities.tower"), m.arrival(), (int) m.front.getOpposite().toYRot()); });
    }

    private static int farms(CommandSourceStack s) {
        return search(s, "_farm", (p, at) -> { var f = p.farms.nearest(at.getX(), at.getZ(), 7, null); return f == null ? null : new Found(Component.translatable("fallencities.farm"), f.arrival(), (int) f.front.getOpposite().toYRot()); });
    }

    private static int nuclear(CommandSourceStack s, boolean giant, String key) {
        return search(s, key, (p, at) -> { var m = p.plants.nearest(giant, at.getX(), at.getZ(), giant ? 12 : 7); return m == null ? null : new Found(Component.translatable(giant ? "fallencities.chernobyl" : "fallencities.nuclear"), m.arrival(), (int) m.front.getOpposite().toYRot()); });
    }

    /** Buscar puede llevar segundos: se hace aparte y se contesta desde el hilo del servidor. key = final de los textos de búsqueda. */
    private static int search(CommandSourceStack s, String key, java.util.function.BiFunction<WorldPlan, BlockPos, Found> find) {
        ServerLevel l = s.getServer().overworld();
        WorldPlan p = s.getLevel() == l ? WorldPlan.of(l) : null;
        if (p == null) { s.sendFailure(Component.translatable("fallencities.none" + key)); return 0; }
        BlockPos at = BlockPos.containing(s.getPosition());
        s.sendSuccess(() -> Component.translatable("fallencities.searching" + key).withStyle(ChatFormatting.GRAY), false);
        CompletableFuture.supplyAsync(() -> find.apply(p, at), Util.backgroundExecutor()).whenCompleteAsync((k, x) -> {
            if (x != null) FallenCities.LOG.warn("[FallenCities] falló la búsqueda", x);
            if (k == null) { s.sendFailure(Component.translatable("fallencities.none" + key)); return; }
            BlockPos to = k.to;
            // adelanta el destino por si se acepta el viaje; caduca solo
            l.getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(to), 3, to);
            Component where = ComponentUtils.wrapInSquareBrackets(Component.translatable("chat.coordinates", to.getX(), to.getY(), to.getZ())).withStyle(st -> st.withColor(ChatFormatting.GREEN)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/tp @s " + to.getX() + " " + to.getY() + " " + to.getZ() + " " + k.yaw + " 0"))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("chat.coordinates.tooltip"))));
            s.sendSuccess(() -> Component.translatable("fallencities.found", k.name, where, (int) Math.hypot(to.getX() - at.getX(), to.getZ() - at.getZ())), false);
        }, s.getServer());
        return 1;
    }

    private Events() {}
}
