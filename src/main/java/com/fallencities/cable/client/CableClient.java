package com.fallencities.cable.client;

import com.fallencities.cable.Cables;
import com.fallencities.cable.ConnectorEntity;
import com.fallencities.cable.Link;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/** Cables que conoce el cliente: quién dibuja cada uno, qué los mueve y los que están cayendo. */
public final class CableClient {
    private record Key(BlockPos at, Link link) {}

    private static final Map<Key, Strand> ALL = new HashMap<>();
    private static final List<Falling> FALLS = new ArrayList<>();
    private static List<Strand> near = List.of();
    private static Level level;
    private static int t;

    private CableClient() {}

    public static void init(IEventBus bus) {
        bus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerBlockEntityRenderer(Cables.CONNECTOR_BE.get(), c -> new CableRenderer()));
        // con su propio búfer, todos los cables salen en una sola orden de dibujo
        bus.addListener((RegisterRenderBuffersEvent e) -> e.registerRenderBuffer(CableRenderer.TYPE, new ByteBufferBuilder(1 << 16)));
        NeoForge.EVENT_BUS.addListener(CableClient::tick);
        NeoForge.EVENT_BUS.addListener(CableClient::stage);
        NeoForge.EVENT_BUS.addListener(CableClient::click);
    }

    /* ---------- quién hay ---------- */

    private static final class Ends { List<Strand> strands = List.of(); AABB box; }

    private static Ends ends(ConnectorEntity e) {
        if (e.client instanceof Ends d) return d;
        Ends d = new Ends();
        e.client = d;
        return d;
    }

    static List<Strand> of(ConnectorEntity e) { return ends(e).strands; }

    static AABB box(ConnectorEntity e) {
        Ends d = ends(e);
        if (d.box == null) { AABB b = new AABB(e.getBlockPos()); for (Strand s : d.strands) b = b.minmax(s.box); d.box = b; }
        return d.box;
    }

    /** Los dos extremos dan la misma clave: la del conector de menor posición. */
    private static Key key(BlockPos p, Link k) {
        if (k.kind() != Link.WHOLE) return new Key(p.immutable(), k);
        BlockPos q = k.end(p);
        return p.compareTo(q) <= 0 ? new Key(p.immutable(), k) : new Key(q, k.back());
    }

    private static void enter(Level l) { if (l != level) { ALL.clear(); FALLS.clear(); near = List.of(); level = l; } }

    public static void changed(ConnectorEntity e) {
        if (e.isRemoved()) return;
        enter(e.getLevel());
        Ends d = ends(e);
        List<Strand> was = d.strands, now = new ArrayList<>(e.links.size());
        for (Link k : e.links) { Strand s = ALL.computeIfAbsent(key(e.getBlockPos(), k), q -> new Strand(q.at, q.link)); s.attach(e); now.add(s); }
        for (Strand s : was) if (!now.contains(s)) leave(s, e);
        d.strands = now; d.box = null;
    }

    public static void removed(ConnectorEntity e) {
        Ends d = ends(e);
        for (Strand s : d.strands) leave(s, e);
        d.strands = List.of(); d.box = null;
    }

    private static void leave(Strand s, ConnectorEntity e) { if (s.detach(e)) ALL.remove(new Key(s.at, s.link), s); }

    /* ---------- lo que los mueve ---------- */

    private static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { if (level != null) enter(null); return; }
        if (mc.level != level || mc.isPaused() || mc.player == null) return;
        FALLS.removeIf(f -> !f.tick(level));
        if (ALL.isEmpty()) return;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        if (t++ % 10 == 0) { near = new ArrayList<>(); for (Strand s : ALL.values()) if (s.box.distanceToSqr(cam) < 40 * 40) near.add(s); }
        if (!near.isEmpty()) for (Entity o : mc.level.entitiesForRendering()) if (o.distanceToSqr(cam) < 48 * 48) touch(o);
        for (Strand s : ALL.values()) if (s.awake) s.tick();
    }

    /** Quien cruza un cable lo arrastra un poco; el cable nunca le frena. */
    private static void touch(Entity o) {
        double x = o.getX() - o.xOld, y = o.getY() - o.yOld, z = o.getZ() - o.zOld, q = x * x + y * y + z * z;
        if (q < 1e-4 || q > 100 || o.isSpectator()) return;
        AABB b = o.getBoundingBox().expandTowards(-x, -y, -z).inflate(.12);
        for (Strand s : near) {
            if (!s.box.intersects(b)) continue;
            Vec3[] p = s.shape(level, 16, 1);
            for (int i = 0; i < 16; i++) {
                if (!b.contains(p[i]) && b.clip(p[i], p[i + 1]).isEmpty()) continue;
                double w = 20 * Math.min(1, .25 + o.getBbWidth() * o.getBbHeight());
                Vec3 d = p[i + 1].subtract(p[i]);
                double f = Math.max(0, Math.min(1, b.getCenter().subtract(p[i]).dot(d) / Math.max(1e-6, d.lengthSqr())));
                s.push((i + f) / 16, new Vec3(x * w, y * w, z * w), false);
                break;
            }
        }
    }

    public static void blast(Vec3 at, float power) {
        double far = power * 6;
        for (Strand s : ALL.values()) {
            if (s.box.distanceToSqr(at) > far * far) continue;
            Vec3 q = at.subtract(Vec3.atCenterOf(s.at));
            double t = s.link.nearest(q);
            Vec3 d = s.link.at(t).subtract(q);
            double n = d.length();
            if (n < far) s.push(t, d.scale((1 - n / far) * power * 2.2 / Math.max(.5, n)), true);
        }
    }

    public static void snap(Cables.Snap m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        enter(mc.level);
        if (FALLS.size() >= 48) return;
        Link k = m.cable();
        Key q = key(m.at(), k);
        // cae desde donde se le veía
        Strand s = ALL.get(q);
        if (s == null) s = new Strand(q.at, q.link);
        Vec3[] p = s.shape(mc.level, Falling.N, 1);
        if (!q.at.equals(m.at())) java.util.Collections.reverse(java.util.Arrays.asList(p));
        FALLS.add(new Falling(mc.level, p, k, m.t(), m.free()));
    }

    /* ---------- mano ---------- */

    private record Hit(Strand s, double t, double d) {}

    /** Cable al que se mira, si no hay nada delante. */
    private static Hit look(Minecraft mc) {
        Vec3 a = mc.player.getEyePosition(), v = mc.player.getViewVector(1);
        double reach = mc.player.blockInteractionRange();
        if (mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS) reach = Math.min(reach, mc.hitResult.getLocation().distanceTo(a));
        Hit best = null;
        AABB b = new AABB(a, a.add(v.scale(reach))).inflate(.3);
        for (Strand s : near) {
            if (!s.box.intersects(b)) continue;
            Vec3[] p = s.shape(level, 32, 1);
            for (int i = 0; i < 32; i++) for (int j = 0; j < 16; j++) {
                Vec3 q = p[i].lerp(p[i + 1], j / 16.0);
                double d = q.subtract(a).dot(v);
                if (d < 0 || d > reach || a.add(v.scale(d)).distanceToSqr(q) > .2 * .2 || best != null && best.d <= d) continue;
                best = new Hit(s, (i + j / 16.0) / 32, d);
            }
        }
        return best;
    }

    private static void click(InputEvent.InteractionKeyMappingTriggered e) {
        Minecraft mc = Minecraft.getInstance();
        if (near.isEmpty() || mc.player == null || mc.level != level || !e.isAttack() && !e.isUseItem()) return;
        Hit h = look(mc);
        if (h == null) return;
        ConnectorEntity p = h.s.painter;
        if (e.isUseItem() && p != null && Cables.shears(mc.player.getItemInHand(e.getHand()))) {
            boolean own = p.getBlockPos().equals(h.s.at);
            PacketDistributor.sendToServer(new Cables.Snip(p.getBlockPos(), Cables.pack(own ? h.s.link : h.s.link.back()), (float) (own ? h.t : 1 - h.t)));
            e.setCanceled(true); e.setSwingHand(true);
            return;
        }
        h.s.push(h.t, mc.player.getViewVector(1).scale(e.isAttack() ? 7 : 3.5), true);
    }

    /* ---------- los que caen y el que se está tendiendo ---------- */

    private static void stage(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        var buf = mc.renderBuffers().bufferSource();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = e.getCamera().getPosition();
        PoseStack.Pose m = e.getPoseStack().last();
        if (!FALLS.isEmpty() && mc.level == level) { VertexConsumer c = buf.getBuffer(CableRenderer.TYPE); for (Falling f : FALLS) f.draw(cam, m, c, partial); }
        ItemStack i = mc.player.getMainHandItem().has(Cables.FROM.get()) ? mc.player.getMainHandItem() : mc.player.getOffhandItem();
        GlobalPos g = i.get(Cables.FROM.get());
        if (g != null && g.dimension() == mc.level.dimension() && g.pos().closerToCenterThan(cam, 160)) {
            Vec3 hand = mc.player.getPosition(partial).add(0, mc.player.getBbHeight() * .55, 0).add(mc.player.getViewVector(partial).multiply(.6, 0, .6));
            Strand.lead(mc.level, Vec3.atCenterOf(g.pos()), hand, cam, m, buf.getBuffer(CableRenderer.TYPE));
        }
        buf.endBatch(CableRenderer.TYPE);
    }
}
