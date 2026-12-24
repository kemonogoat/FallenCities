package com.fallencities;

import com.fallencities.build.Mobs;
import com.fallencities.build.Traps;
import com.fallencities.plan.Quarry;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Lo que pasa en una mina con jugadores cerca: infectados sueltos por las bancadas y trampas de TNT que solo saltan con alguien al lado. */
@EventBusSubscriber(modid = FallenCities.ID)
public final class Miners {
    /** Mecha de las trampas en ticks: la normal da tiempo a irse andando. */
    private static final int FUSE = 12;
    /** Distancia a la que un jugador deja que salten. */
    private static final double NEAR = 9;

    private record Reset(BlockPos at, long when, boolean filled) {}

    /** Cargas que disparó un mob sin nadie cerca: vuelven a su sitio al rato. */
    private static final List<Reset> RESET = new ArrayList<>();
    private static final Set<Long> ASKED = ConcurrentHashMap.newKeySet();
    private static long n;

    @SubscribeEvent
    static void stopped(ServerStoppedEvent e) { RESET.clear(); ASKED.clear(); }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post e) {
        ServerLevel l = e.getServer().overworld();
        if (!RESET.isEmpty()) reset(l);
        if (++n % 40 != 7 || l.players().isEmpty()) return;
        WorldPlan plan = WorldPlan.of(l);
        if (plan == null) return;
        for (ServerPlayer p : l.players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            int x = p.getBlockX(), z = p.getBlockZ();
            // en un mundo ya generado, tras reiniciar, la mina no está calculada: se encarga en segundo plano, una vez por zona
            if (ASKED.add(ChunkPos.asLong(x >> 7, z >> 7))) Util.backgroundExecutor().execute(() -> {
                try { for (Quarry q : plan.quarries.near(x, z, 160)) q.traps(); } catch (Throwable t) { FallenCities.LOG.warn("[FallenCities] no se pudo situar una mina", t); }
            });
            for (Quarry q : plan.quarries.known(x, z, 0)) if (q.rim(x, z) < q.R + 8 && p.getY() < q.g + 12) roam(l, q, p);
        }
    }

    /** Como los vagabundos de la ciudad, con la misma opción, pero más cuanto más abajo. */
    private static void roam(ServerLevel l, Quarry q, ServerPlayer p) {
        int max = FCConfig.ROAMERS.get();
        if (max == 0 || l.getDifficulty() == Difficulty.PEACEFUL || !l.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING) || l.random.nextInt(3) == 0 || l.getServer().getAverageTickTimeNanos() > 42_000_000L) return;
        double deep = Math.max(0, Math.min(1, (q.g - p.getY()) / q.depth()));
        int want = (int) Math.ceil(max * (.6 + .5 * deep) * (l.isNight() ? 1.3 : 1)), left = Math.min(want - l.getEntitiesOfClass(Monster.class, p.getBoundingBox().inflate(48, 20, 48)).size(), 2 + l.random.nextInt(3));
        for (int k = 0, n = 0; k < 8 && n == 0 && left > 0; k++) {
            double a = l.random.nextDouble() * Math.PI * 2, r = 22 + l.random.nextDouble() * 20;
            int x = (int) (p.getX() + Math.cos(a) * r), z = (int) (p.getZ() + Math.sin(a) * r);
            for (int i = 0; i < left * 2 && n < left; i++) if (spawn(l, q, p, x + (i == 0 ? 0 : l.random.nextInt(7) - 3), z + (i == 0 ? 0 : l.random.nextInt(7) - 3))) n++; else if (i == 0) break;
        }
    }

    private static boolean spawn(ServerLevel l, Quarry q, ServerPlayer p, int x, int z) {
        if (l.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) return false;
        double r = q.rim(x, z);
        if (r > q.R + 6) return false;
        int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (Math.abs(y - p.getY()) > 14 || Math.abs(2 * (y - 1) - q.ground2(x, z, r, r >= q.R ? -1 : q.down(r, q.turn(x, z)))) > 3) return false; // ni en otra bancada lejana ni sobre una grúa
        BlockPos at = new BlockPos(x, y, z);
        if (!l.getBlockState(at).getCollisionShape(l, at).isEmpty() || !l.getFluidState(at).isEmpty() || l.getNearestPlayer(x, y, z, 18, false) != null) return false;
        Rand o = new Rand(l.random.nextLong());
        String id = Mobs.pick(Struct.MINE, o.chance(.15) ? Mobs.Kind.SPECIAL : o.chance(.3) ? Mobs.Kind.SEWER : Mobs.Kind.WALKERS, o);
        if (!(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(id)).create(l) instanceof Mob m)) return false;
        m.moveTo(x + .5, y, z + .5, l.random.nextFloat() * 360, 0);
        if (!l.noCollision(m)) { m.discard(); return false; }
        EventHooks.finalizeMobSpawn(m, l, l.getCurrentDifficultyAt(at), MobSpawnType.NATURAL, null);
        if (id.startsWith("minecraft:zombie") && m.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) { // casco de minero contra el sol
            ItemStack h = new ItemStack(Items.LEATHER_HELMET);
            h.set(DataComponents.DYED_COLOR, new DyedItemColor(0xF2B619, true));
            m.setItemSlot(EquipmentSlot.HEAD, h);
            m.setDropChance(EquipmentSlot.HEAD, .02f);
        }
        l.addFreshEntity(m);
        return true;
    }

    /* ---------- trampas ---------- */

    /** La TNT de una trampa explota casi al momento si hay un jugador; si la pisó un mob, no llega a encenderse. */
    @SubscribeEvent
    static void lit(EntityJoinLevelEvent e) {
        Entity t = e.getEntity();
        if (!(t instanceof PrimedTnt tnt) || e.loadedFromDisk() || !(e.getLevel() instanceof ServerLevel l) || l != l.getServer().overworld()) return;
        BlockPos at = BlockPos.containing(t.getX(), t.getY() + .1, t.getZ());
        WorldPlan plan = WorldPlan.of(l);
        if (plan == null || !trap(plan, at)) return;
        if (tnt.getFuse() < 80) { tnt.setFuse(Math.min(tnt.getFuse(), 3 + l.random.nextInt(4))); return; } // prendida por otra carga
        if (l.getNearestPlayer(t.getX(), t.getY(), t.getZ(), NEAR, false) != null) { tnt.setFuse(FUSE); return; }
        e.setCanceled(true);
        RESET.add(new Reset(at, 0, false));
    }

    private static boolean trap(WorldPlan plan, BlockPos at) {
        for (Quarry q : plan.quarries.known(at.getX(), at.getZ(), 0)) for (Traps.Trap t : q.trapsKnown()) if (t.holds(at)) return true;
        return false;
    }

    /** Primero roca en el hueco, en el mismo tick, para que la grava de encima no caiga; la TNT vuelve a los tres segundos. */
    private static void reset(ServerLevel l) {
        List<Reset> now = List.copyOf(RESET);
        RESET.clear();
        for (Reset r : now) {
            if (r.when > l.getGameTime() || !l.isLoaded(r.at)) { RESET.add(r); continue; }
            BlockState rock = (r.at.getY() > 0 ? Blocks.STONE : Blocks.DEEPSLATE).defaultBlockState(), s = l.getBlockState(r.at);
            if (!r.filled) { if (s.isAir()) { l.setBlock(r.at, rock, 2 | 16); RESET.add(new Reset(r.at, l.getGameTime() + 60, true)); } }
            else if (s == rock) l.setBlock(r.at, Blocks.TNT.defaultBlockState(), 2 | 16); // si la placa sigue pisada, se cancela otra vez y vuelta a empezar
        }
    }

    private Miners() {}
}
