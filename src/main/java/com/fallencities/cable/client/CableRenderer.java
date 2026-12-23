package com.fallencities.cable.client;

import com.fallencities.cable.ConnectorEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Dibuja los cables con el tipo y el formato de vértices de las entidades, los que Sodium e Iris ya saben tratar. */
public final class CableRenderer implements BlockEntityRenderer<ConnectorEntity> {
    static final RenderType TYPE = RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath("fallencities", "textures/entity/cable.png"));
    /** Más allá no se ven. */
    private static final int FAR = 176;

    @Override public void render(ConnectorEntity e, float partial, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        VertexConsumer c = null;
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (Strand s : CableClient.of(e)) {
            if (s.painter != e) continue;
            if (c == null) c = buf.getBuffer(TYPE);
            s.draw(e.getLevel(), cam, e.getBlockPos(), pose.last(), c, partial);
        }
    }

    /** El cable sale de su sección: hay que dibujarlo aunque el conector no se vea. El recorte lo hace la caja. */
    @Override public boolean shouldRenderOffScreen(ConnectorEntity e) { return true; }

    @Override public int getViewDistance() { return FAR; }

    @Override public boolean shouldRender(ConnectorEntity e, Vec3 cam) { return CableClient.box(e).distanceToSqr(cam) < (double) FAR * FAR; }

    @Override public AABB getRenderBoundingBox(ConnectorEntity e) { return CableClient.box(e); }
}
