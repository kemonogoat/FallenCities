package com.fallencities.cable;

import com.fallencities.FCConfig;
import com.fallencities.FallenCities;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Cables colgantes de adorno: registro y lo que decide el servidor (tender, cortar, explosiones). Todo ocurre por sucesos, nada por tick. */
public final class Cables {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(FallenCities.ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(FallenCities.ID);
    private static final DeferredRegister<BlockEntityType<?>> BES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, FallenCities.ID);
    private static final DeferredRegister.DataComponents PARTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, FallenCities.ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, FallenCities.ID);

    public static final DeferredBlock<ConnectorBlock> CONNECTOR = BLOCKS.register("cable_connector", () -> new ConnectorBlock(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN).strength(.8f, 3).sound(SoundType.CHAIN).noOcclusion().noCollission().pushReaction(PushReaction.DESTROY)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ConnectorEntity>> CONNECTOR_BE = BES.register("cable_connector", () -> BlockEntityType.Builder.of(ConnectorEntity::new, CONNECTOR.get()).build(null));
    public static final DeferredItem<?> CONNECTOR_ITEM = ITEMS.registerSimpleBlockItem(CONNECTOR);
    public static final DeferredItem<CableItem> CABLE = ITEMS.register("cable", () -> new CableItem(new Item.Properties()));
    /** Primer conector ya elegido. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GlobalPos>> FROM = PARTS.registerComponentType("cable_from", b -> b.persistent(GlobalPos.CODEC).networkSynchronized(GlobalPos.STREAM_CODEC));
    private static final int PER_CONNECTOR = 16;

    private Cables() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus); ITEMS.register(bus); BES.register(bus); PARTS.register(bus); TABS.register(bus);
        TABS.register("tab", () -> CreativeModeTab.builder().title(Component.literal("Fallen Cities")).icon(() -> new ItemStack(CABLE.get())).displayItems((p, o) -> { o.accept(CABLE.get()); o.accept(CONNECTOR_ITEM.get()); }).build());
        bus.addListener(Cables::payloads);
        NeoForge.EVENT_BUS.addListener(Cables::explosion);
        if (FMLEnvironment.dist.isClient()) com.fallencities.cable.client.CableClient.init(bus);
    }

    /* ---------- red ---------- */

    /** Se ha cortado: el cliente lo deja caer. free = ese extremo ya no sujeta nada. */
    public record Snap(BlockPos at, int[] link, float t, boolean free) implements CustomPacketPayload {
        public static final Type<Snap> TYPE = named("cable_snap");
        static final StreamCodec<RegistryFriendlyByteBuf, Snap> CODEC = StreamCodec.of((b, s) -> { b.writeBlockPos(s.at); b.writeVarIntArray(s.link); b.writeFloat(s.t); b.writeBoolean(s.free); }, b -> new Snap(b.readBlockPos(), b.readVarIntArray(5), b.readFloat(), b.readBoolean()));

        @Override public Type<Snap> type() { return TYPE; }

        public Link cable() { return unpack(link); }
    }

    /** Onda de una explosión. */
    public record Blast(Vec3 at, float power) implements CustomPacketPayload {
        public static final Type<Blast> TYPE = named("cable_blast");
        static final StreamCodec<RegistryFriendlyByteBuf, Blast> CODEC = StreamCodec.of((b, s) -> { b.writeVec3(s.at); b.writeFloat(s.power); }, b -> new Blast(b.readVec3(), b.readFloat()));

        @Override public Type<Blast> type() { return TYPE; }
    }

    /** El jugador corta con tijeras el cable al que mira. */
    public record Snip(BlockPos at, int[] link, float t) implements CustomPacketPayload {
        public static final Type<Snip> TYPE = named("cable_snip");
        static final StreamCodec<RegistryFriendlyByteBuf, Snip> CODEC = StreamCodec.of((b, s) -> { b.writeBlockPos(s.at); b.writeVarIntArray(s.link); b.writeFloat(s.t); }, b -> new Snip(b.readBlockPos(), b.readVarIntArray(5), b.readFloat()));

        @Override public Type<Snip> type() { return TYPE; }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> named(String n) { return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(FallenCities.ID, n)); }

    public static int[] pack(Link k) { return new int[]{k.dx(), k.dy(), k.dz(), k.sag(), k.kind()}; }

    static Link unpack(int[] a) { return a.length == 5 ? new Link(a[0], a[1], a[2], a[3], a[4]) : new Link(0, -1, 0, 0, Link.PLUMB); }

    private static void payloads(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1");
        r.playToClient(Snap.TYPE, Snap.CODEC, (s, c) -> com.fallencities.cable.client.CableClient.snap(s));
        r.playToClient(Blast.TYPE, Blast.CODEC, (s, c) -> com.fallencities.cable.client.CableClient.blast(s.at(), s.power()));
        r.playToServer(Snip.TYPE, Snip.CODEC, (s, c) -> snip((ServerPlayer) c.player(), s));
    }

    private static void snip(ServerPlayer p, Snip s) {
        ServerLevel l = p.serverLevel();
        InteractionHand h = shears(p.getMainHandItem()) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        ItemStack i = p.getItemInHand(h);
        if (!shears(i) || !(s.t >= 0 && s.t <= 1) || p.isSpectator() || !l.isLoaded(s.at) || !(l.getBlockEntity(s.at) instanceof ConnectorEntity c)) return;
        Link k = c.find(unpack(s.link));
        if (k == null) return;
        Vec3 v = Vec3.atCenterOf(s.at).add(k.at(s.t));
        // el vaivén y el suelo separan un poco lo que se ve de lo que sabe el servidor
        if (v.distanceTo(p.getEyePosition()) > p.blockInteractionRange() + 4 || !p.mayBuild() || !l.mayInteract(p, BlockPos.containing(v)) || !l.mayInteract(p, s.at)) return;
        cut(l, c, k, s.t, false);
        i.hurtAndBreak(1, p, LivingEntity.getSlotForHand(h));
    }

    public static boolean shears(ItemStack i) { return i.canPerformAction(ItemAbilities.SHEARS_CARVE); }

    /* ---------- tender y cortar ---------- */

    /** Une dos conectores. Devuelve por qué no se puede, o null. */
    static String tie(ServerLevel l, ConnectorEntity a, ConnectorEntity b) {
        BlockPos d = b.getBlockPos().subtract(a.getBlockPos());
        double n = Math.sqrt(d.distSqr(BlockPos.ZERO));
        if (n > FCConfig.CABLE_MAX.get()) return "far";
        Link k = new Link(d.getX(), d.getY(), d.getZ(), Link.sag(n), Link.WHOLE);
        if (a.find(k) != null && b.find(k.back()) != null) return "already";
        if (a.links.size() >= PER_CONNECTOR || b.links.size() >= PER_CONNECTOR) return "full";
        a.links.removeIf(k::same); b.links.removeIf(k.back()::same); // restos de un lado
        a.links.add(k); b.links.add(k.back());
        a.sync(); b.sync();
        l.playSound(null, b.getBlockPos(), SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, .8f, .9f);
        return null;
    }

    private static ConnectorEntity other(Level l, ConnectorEntity c, Link k) {
        BlockPos p = k.end(c.getBlockPos());
        return k.kind() == Link.WHOLE && l.isLoaded(p) && l.getBlockEntity(p) instanceof ConnectorEntity o ? o : null;
    }

    /** Corta un cable por t, contado desde c. free = c deja de sujetarlo. */
    static void cut(ServerLevel l, ConnectorEntity c, Link k, double t, boolean free) {
        if (!c.links.remove(k)) return;
        c.sync();
        ConnectorEntity o = other(l, c, k);
        if (o != null) {
            if (!o.links.removeIf(k.back()::same)) return; // el otro lado ya no lo tenía: era un resto
            o.sync();
        } else if (k.kind() == Link.WHOLE && l.isLoaded(k.end(c.getBlockPos()))) return;
        Vec3 v = Vec3.atCenterOf(c.getBlockPos()).add(k.at(t));
        ItemEntity e = new ItemEntity(l, v.x, v.y, v.z, new ItemStack(CABLE.get()));
        e.setDefaultPickUpDelay();
        l.addFreshEntity(e);
        l.playSound(null, v.x, v.y, v.z, SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 1, .8f);
        PacketDistributor.sendToPlayersNear(l, null, v.x, v.y, v.z, 192, new Snap(c.getBlockPos(), pack(k), (float) t, free));
    }

    /** Quita los cables de un conector sin soltar nada, porque se va a retirar con su torre. */
    public static void forget(ServerLevel l, BlockPos p) {
        if (!(l.getBlockEntity(p) instanceof ConnectorEntity c)) return;
        for (Link k : List.copyOf(c.links)) { ConnectorEntity o = other(l, c, k); if (o != null && o.links.removeIf(k.back()::same)) o.sync(); }
        c.links.clear();
    }

    /* ---------- conectores cargados ---------- */

    private static final Map<Level, Set<ConnectorEntity>> LIVE = new WeakHashMap<>();

    /** No se borra aquí un cable sin pareja: con /clone o un esquema, el otro extremo llega después. Mientras tanto el cliente no lo dibuja. */
    static void loaded(ServerLevel l, ConnectorEntity c) { LIVE.computeIfAbsent(l, k -> Collections.newSetFromMap(new IdentityHashMap<>())).add(c); }

    static void unloaded(Level l, ConnectorEntity c) { Set<ConnectorEntity> s = LIVE.get(l); if (s != null) s.remove(c); }

    /** Muy cerca corta; más lejos solo mueve, y eso lo calcula cada cliente. */
    private static void explosion(ExplosionEvent.Detonate e) {
        if (!(e.getLevel() instanceof ServerLevel l)) return;
        Set<ConnectorEntity> s = LIVE.get(l);
        if (s == null || s.isEmpty()) return;
        Vec3 at = e.getExplosion().center();
        float r = e.getExplosion().radius();
        double snap = Math.min(6, r * .75);
        boolean near = false;
        for (ConnectorEntity c : List.copyOf(s)) {
            Vec3 q = at.subtract(Vec3.atCenterOf(c.getBlockPos()));
            for (Link k : List.copyOf(c.links)) {
                double reach = k.length() + r * 6;
                if (q.lengthSqr() > reach * reach) continue;
                near = true;
                double t = k.nearest(q);
                if (k.at(t).distanceTo(q) < snap) cut(l, c, k, t, false);
            }
        }
        if (near) PacketDistributor.sendToPlayersNear(l, null, at.x, at.y, at.z, 128, new Blast(at, r));
    }
}
