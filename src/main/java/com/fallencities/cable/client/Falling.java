package com.fallencities.cable.client;

import com.fallencities.cable.Link;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Cable recién cortado: las mitades se balancean colgadas, se sueltan, caen al suelo y desaparecen. Unos segundos y solo en el cliente. */
final class Falling {
    static final int N = 24;
    private static final int LIFE = 110, HANG = 26;
    private static final Vector3f[] P = new Vector3f[N + 1];
    static { for (int i = 0; i <= N; i++) P[i] = new Vector3f(); }

    private final Vec3[] p, o;
    private final double[] rest = new double[N];
    /** Tramo por el que está cortado; -1 = se soltó de un extremo. */
    private final int cut;
    private boolean pinA, pinB;
    private int age;
    private final int[] light = new int[N + 1];

    /** shape = forma que tenía, desde el conector que manda el aviso; t = por dónde se cortó. */
    Falling(Level l, Vec3[] shape, Link k, double t, boolean free) {
        p = shape; o = shape.clone();
        for (int i = 0; i < N; i++) rest[i] = p[i].distanceTo(p[i + 1]);
        cut = free ? -1 : Math.max(0, Math.min(N - 1, (int) (t * N)));
        pinA = !free; pinB = k.kind() == Link.WHOLE;
        light(l);
    }

    private void light(Level l) { for (int i = 0; i <= N; i++) { BlockPos b = BlockPos.containing(p[i].x, p[i].y + .1, p[i].z); if (l.hasChunk(b.getX() >> 4, b.getZ() >> 4)) light[i] = LevelRenderer.getLightColor(l, b); } }

    /** Falso cuando ya ha desaparecido. */
    boolean tick(Level l) {
        if (++age > LIFE) return false;
        if (age == HANG) pinA = pinB = false;
        for (int i = 0; i <= N; i++) {
            Vec3 q = p[i];
            if (i == 0 && pinA || i == N && pinB) { o[i] = q; continue; }
            Vec3 d = q.subtract(o[i]).scale(.98);
            o[i] = q; p[i] = q.add(d.x, d.y - .045, d.z);
        }
        for (int r = 0; r < 8; r++) for (int i = 0; i < N; i++) {
            if (i == cut) continue;
            Vec3 d = p[i + 1].subtract(p[i]);
            double n = d.length();
            if (n <= rest[i] || n < 1e-6) continue; // solo tira, no empuja
            boolean a = i == 0 && pinA, b = i + 1 == N && pinB;
            if (a && b) continue;
            Vec3 e = d.scale((n - rest[i]) / n * (a || b ? 1 : .5));
            if (!a) p[i] = p[i].add(e);
            if (!b) p[i + 1] = p[i + 1].subtract(e);
        }
        for (int i = 0; i <= N; i++) {
            BlockPos b = BlockPos.containing(p[i]);
            if (!l.hasChunk(b.getX() >> 4, b.getZ() >> 4)) continue;
            var s = l.getBlockState(b).getCollisionShape(l, b);
            if (s.isEmpty()) continue;
            double top = b.getY() + s.max(Direction.Axis.Y) + Strand.HALF;
            if (p[i].y < top) { p[i] = new Vec3(p[i].x + (o[i].x - p[i].x) * .6, Math.min(top, p[i].y + .7), p[i].z + (o[i].z - p[i].z) * .6); o[i] = p[i]; }
        }
        if (age % 5 == 0) light(l);
        return true;
    }

    void draw(Vec3 cam, PoseStack.Pose m, VertexConsumer c, float partial) {
        float thick = Math.min(1, (LIFE - age - partial) / 14f);
        if (thick <= 0) return;
        for (int i = 0; i <= N; i++) { Vec3 a = o[i], b = p[i]; P[i].set(a.x + (b.x - a.x) * partial - cam.x, a.y + (b.y - a.y) * partial - cam.y, a.z + (b.z - a.z) * partial - cam.z); }
        boolean near = P[N / 2].length() < 40;
        if (cut < 0) { Strand.rope(P, light, 0, N, 0, 0, 0, near, m, c, thick, 1); return; }
        if (cut > 0) Strand.rope(P, light, 0, cut, 0, 0, 0, near, m, c, thick, 1);
        if (cut + 1 < N) Strand.rope(P, light, cut + 1, N, 0, 0, 0, near, m, c, thick, 1);
    }
}
