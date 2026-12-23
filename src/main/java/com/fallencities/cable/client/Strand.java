package com.fallencities.cable.client;

import com.fallencities.cable.ConnectorEntity;
import com.fallencities.cable.Link;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Un cable en el cliente: forma, vaivén y dibujo. Solo se usa en el hilo del juego. */
final class Strand {
    static final double HALF = .045;
    private static final int MAX = 32;

    final Link link;
    final BlockPos at;
    /** Extremos cargados. Dibuja uno solo: el de menor posición si está. */
    final List<ConnectorEntity> ends = new ArrayList<>(2);
    ConnectorEntity painter;
    final AABB box;
    final double len, sag, reach, freq;
    /** Lateral horizontal del cable. */
    final double sx, sz;
    private final double phase;

    /** Impulsos: lateral, vertical y sus segundos modos, en bloques, con sus velocidades por segundo. */
    private final double[] s = new double[4], v = new double[4], old = new double[4], now = new double[4];
    boolean awake;

    private int n;
    private double[] drop, m1, m2, floor;
    private int[] light;
    private final int[] probe = new int[5];
    private long next = Long.MIN_VALUE;
    private boolean hidden;

    /** Visto desde su conector de menor posición. */
    Strand(BlockPos at, Link link) {
        this.at = at; this.link = link;
        len = link.length(); sag = link.sag() / 100.0;
        double h = Math.hypot(link.dx(), link.dz());
        phase = Math.floorMod(at.asLong() * 31 + link.hashCode(), 1000) / 1000.0 * Math.PI * 2;
        if (h < .5) { sx = Math.cos(phase); sz = Math.sin(phase); } else { sx = -link.dz() / h; sz = link.dx() / h; }
        reach = switch (link.kind()) { case Link.PLUMB -> len; case Link.LOOSE -> len * .06; default -> Math.max(sag, len * .015); };
        // péndulo de esa flecha, sin llegar a vibrar ni a pararse
        freq = Math.max(.9, Math.min(3.4, Math.sqrt(9.8 / Math.max(.3, reach * .8))));
        Vec3 c = Vec3.atCenterOf(at);
        double m = .4 + Math.min(4, reach);
        box = new AABB(c, c.add(link.dx(), link.dy(), link.dz())).inflate(m, .5 + Math.min(2, reach * .4), m).expandTowards(0, link.kind() == Link.WHOLE ? -sag : link.kind() == Link.LOOSE ? 6 : 0, 0);
    }

    void attach(ConnectorEntity e) { if (!ends.contains(e)) ends.add(e); pick(); }

    boolean detach(ConnectorEntity e) { ends.remove(e); pick(); return ends.isEmpty(); }

    private void pick() { painter = null; for (ConnectorEntity e : ends) if (painter == null || e.getBlockPos().equals(at)) painter = e; next = Long.MIN_VALUE; }

    /* ---------- movimiento ---------- */

    /** Empuje w (bloques por segundo) en el punto t. add = se suma; si no, el cable toma como mucho esa velocidad. */
    void push(double t, Vec3 w, boolean add) {
        boolean plumb = link.kind() == Link.PLUMB;
        double a = w.x * sx + w.z * sz, b = plumb ? w.x * -sz + w.z * sx : w.y;
        double p = plumb ? t : Math.sin(Math.PI * t), q = plumb ? 0 : Math.sin(2 * Math.PI * t);
        // cerca de los extremos no hay de dónde tirar
        nudge(0, a * p, add); nudge(1, b * p * (plumb ? 1 : .6), add); nudge(2, a * q * .5, add); nudge(3, b * q * .4, add);
        awake = true;
    }

    private void nudge(int i, double w, boolean add) {
        if (add) v[i] += w; else if (w * v[i] < 0 || Math.abs(w) > Math.abs(v[i])) v[i] += (w - v[i]) * .5;
        double lim = 4 + reach * 3;
        v[i] = Math.max(-lim, Math.min(lim, v[i]));
    }

    /** Un tick de muelles amortiguados. Solo mientras queda movimiento. */
    void tick() {
        double e = 0;
        boolean plumb = link.kind() == Link.PLUMB;
        for (int i = 0; i < 4; i++) {
            old[i] = s[i];
            double w = freq * (i == 0 || plumb ? 1 : i == 1 ? 2.2 : 2), lim = i == 0 || plumb ? reach * .95 + .15 : reach * .45 + .12;
            v[i] += (-w * w * s[i] - (i == 0 ? .55 : 1.1) * v[i]) * .05;
            s[i] += v[i] * .05;
            if (Math.abs(s[i]) > lim) { s[i] = Math.signum(s[i]) * lim; v[i] *= -.25; }
            e += s[i] * s[i] + v[i] * v[i] * .1;
        }
        if (e < 1e-5) { awake = false; for (int i = 0; i < 4; i++) s[i] = old[i] = v[i] = 0; }
    }

    /** Desplazamientos {lateral, alzado, lateral 2, alzado 2} con viento e impulsos. */
    private void pose(Level l, float partial) {
        double time = (l.getGameTime() % 1728000L + partial) / 20.0, wind = .055 + .07 * l.getRainLevel(partial) + .1 * l.getThunderLevel(partial);
        double gust = .75 + .45 * Math.sin(time * .23 + phase * 3) + .2 * Math.sin(time * .61 + at.getX() * .02);
        double a = wind * gust * (Math.sin(time * freq + phase) + .4 * Math.sin(time * freq * 1.63 + phase * 2.1) + .35);
        for (int i = 0; i < 4; i++) now[i] = awake ? old[i] + (s[i] - old[i]) * partial : 0;
        now[0] += a * reach;
        if (link.kind() == Link.PLUMB) now[1] += wind * gust * .5 * Math.sin(time * freq * .87 + phase * 1.7) * reach;
        else {
            now[2] += wind * .3 * reach * Math.sin(time * freq * 1.9 + phase);
            now[3] += wind * .12 * reach * Math.sin(time * freq * 2.1 + phase * 2);
        }
    }

    /** Punto i de la forma actual, desde el centro de {@link #at}. */
    private void point(int i, Vector3f o) {
        double t = i / (double) n;
        switch (link.kind()) {
            case Link.PLUMB -> {
                double a = now[0] * m1[i], b = now[1] * m1[i], y = len * t, d = a * a + b * b;
                o.set(a * sx - b * sz, -Math.sqrt(Math.max(y * y * .2, y * y - d)), a * sz + b * sx);
            }
            case Link.LOOSE -> {
                double y = link.dy() * drop[i] + now[1] * m1[i] + now[3] * m2[i], a = now[0] * m1[i] + now[2] * m2[i];
                if (y < floor[i]) { y = floor[i]; a = 0; }
                o.set(link.dx() * t + a * sx, y, link.dz() * t + a * sz);
            }
            default -> {
                // gira alrededor de la recta que une los conectores, como un columpio
                double r = Math.max(-1, Math.min(1, now[0] / reach)), a = now[0] * drop[i] + now[2] * m2[i];
                o.set(link.dx() * t + a * sx, link.dy() * t - sag * drop[i] * Math.sqrt(1 - r * r * .8) + now[1] * m1[i] + now[3] * m2[i], link.dz() * t + a * sz);
            }
        }
    }

    /** Forma actual en k+1 puntos del mundo. */
    Vec3[] shape(Level l, int k, float partial) {
        prepare(l, k); pose(l, partial);
        Vec3[] r = new Vec3[k + 1];
        Vec3 c = Vec3.atCenterOf(at);
        for (int i = 0; i <= k; i++) { point(i, A); r[i] = c.add(A.x, A.y, A.z); }
        return r;
    }

    /* ---------- dibujo ---------- */

    private void prepare(Level l, int k) {
        long g = l.getGameTime();
        if (n != k) {
            n = k;
            drop = new double[k + 1]; m1 = new double[k + 1]; m2 = new double[k + 1]; light = new int[k + 1]; floor = new double[k + 1];
            for (int i = 0; i <= k; i++) {
                double t = i / (double) k;
                drop[i] = link.kind() == Link.LOOSE ? 1 - (1 - t) * (1 - t) : Link.drop(t, sag / len);
                m1[i] = link.kind() == Link.PLUMB ? Math.pow(t, 1.4) : Math.sin(Math.PI * t); m2[i] = Math.sin(2 * Math.PI * t);
            }
        } else if (g < next && next - g < 100) return;
        next = g + 24 + (at.hashCode() & 15);
        look(l);
    }

    /** De vez en cuando: luz a lo largo, suelo bajo un cable caído y si el otro extremo sigue ahí. Nunca pide chunks. */
    private void look(Level l) {
        hidden = false;
        if (link.kind() == Link.WHOLE && ends.size() == 1) {
            BlockPos q = painter.getBlockPos().equals(at) ? link.end(at) : at;
            hidden = l.hasChunk(q.getX() >> 4, q.getZ() >> 4);
        }
        Vec3 c = Vec3.atCenterOf(at);
        int had = LightTexture.FULL_SKY;
        for (int i = 0; i < 5; i++) {
            BlockPos b = BlockPos.containing(c.add(link.at(i / 4.0)));
            if (l.hasChunk(b.getX() >> 4, b.getZ() >> 4)) {
                if (link.kind() == Link.LOOSE) { int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING, b.getX(), b.getZ()); if (b.getY() < y) b = b.atY(y); }
                had = LevelRenderer.getLightColor(l, b);
            }
            probe[i] = had;
        }
        for (int i = 0; i <= n; i++) {
            double t = i * 4.0 / n;
            int a = Math.min(3, (int) t);
            double f = t - a;
            light[i] = (int) Math.round((probe[a] & 0xFFFF) * (1 - f) + (probe[a + 1] & 0xFFFF) * f) | (int) Math.round((probe[a] >>> 16) * (1 - f) + (probe[a + 1] >>> 16) * f) << 16;
            if (link.kind() != Link.LOOSE) continue;
            int x = (int) Math.floor(c.x + link.dx() * i / (double) n), z = (int) Math.floor(c.z + link.dz() * i / (double) n);
            floor[i] = l.hasChunk(x >> 4, z >> 4) ? l.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - c.y + HALF : -1e9;
        }
    }

    private static final Vector3f A = new Vector3f(), T = new Vector3f(), V = new Vector3f(), Q = new Vector3f();
    private static final Vector3f[] P = new Vector3f[MAX + 1];
    static { for (int i = 0; i <= MAX; i++) P[i] = new Vector3f(); }

    /** cam = cámara y o = origen del dibujo, los dos en el mundo. */
    void draw(Level l, Vec3 cam, BlockPos o, PoseStack.Pose m, VertexConsumer c, float partial) {
        double d = Math.sqrt(box.distanceToSqr(cam));
        int k = link.kind() == Link.PLUMB ? d < 32 ? Math.max(3, Math.min(10, (int) (len / 1.2))) : 3 : (int) Math.max(d < 96 ? 7 : 5, Math.min(d < 24 ? MAX : d < 56 ? 16 : 9, len / (d < 24 ? 1.3 : 2.6)));
        prepare(l, k);
        if (hidden) return;
        pose(l, partial);
        float x = at.getX() - o.getX() + .5f, y = at.getY() - o.getY() + .5f, z = at.getZ() - o.getZ() + .5f;
        for (int i = 0; i <= k; i++) { point(i, P[i]); P[i].add(x, y, z); }
        rope(P, light, 0, k, (float) (cam.x - o.getX()), (float) (cam.y - o.getY()), (float) (cam.z - o.getZ()), d < 14, m, c, 1, (float) (len / k));
    }

    /** El que se está tendiendo: del conector a la mano, relativo a la cámara. */
    static void lead(Level l, Vec3 from, Vec3 hand, Vec3 cam, PoseStack.Pose m, VertexConsumer c) {
        Vec3 d = hand.subtract(from);
        double n = Math.max(.1, d.length()), sag = Link.sag(n) / 100.0;
        int[] li = new int[17];
        for (int i = 0; i <= 16; i++) {
            double t = i / 16.0;
            Vec3 q = from.add(d.scale(t)).add(0, -sag * Link.drop(t, sag / n), 0);
            li[i] = LevelRenderer.getLightColor(l, BlockPos.containing(q));
            P[i].set(q.x - cam.x, q.y - cam.y, q.z - cam.z);
        }
        rope(P, li, 0, 16, 0, 0, 0, true, m, c, 1, (float) (n / 16));
    }

    private static final float[] R1 = new float[12], R2 = new float[12];

    /**
     * Cuerda por los puntos de from a to. De cerca es un prisma de cuatro caras; de lejos, una cinta que mira a la cámara y que nunca
     * es más fina que un píxel. Un cuadrilátero por tramo y cara, con normal y luz como cualquier entidad.
     */
    static void rope(Vector3f[] p, int[] light, int from, int to, float ex, float ey, float ez, boolean round, PoseStack.Pose pose, VertexConsumer c, float thick, float step) {
        Matrix4f m = pose.pose();
        Matrix3f mn = pose.normal();
        float u = 0;
        float[] a = R1, b = R2;
        for (int i = from; i <= to; i++) {
            p[Math.min(to, i + 1)].sub(p[Math.max(from, i - 1)], T);
            if (T.lengthSquared() < 1e-9f) T.set(1, 0, 0);
            V.set(ex, ey, ez).sub(p[i]);
            float w = Math.max((float) HALF, V.length() * .0008f) * thick;
            if (round) { if (Math.abs(T.y) > .98f * T.length()) V.set(1, 0, 0); else V.set(0, 1, 0); }
            T.cross(V, Q);
            if (Q.lengthSquared() < 1e-9f) Q.set(1, 0, 0);
            Q.normalize(w);
            if (round) {
                Q.cross(T, V).normalize(w); // hacia arriba
                put(b, 0, m, p[i], Q.x, Q.y, Q.z); put(b, 1, m, p[i], V.x, V.y, V.z); put(b, 2, m, p[i], -Q.x, -Q.y, -Q.z); put(b, 3, m, p[i], -V.x, -V.y, -V.z);
                if (i > from) for (int f = 0; f < 4; f++) {
                    float q = f == 0 || f == 3 ? 1 : -1, r = f < 2 ? 1 : -1;
                    A.set(Q.x * q + V.x * r, Q.y * q + V.y * r, Q.z * q + V.z * r).mul(mn).normalize();
                    quad(c, a, b, f, f + 1 & 3, u, u + step, f * .25f, f * .25f + .25f, light[i - 1], light[i], A.x, A.y, A.z);
                }
            } else {
                put(b, 0, m, p[i], Q.x, Q.y, Q.z); put(b, 1, m, p[i], -Q.x, -Q.y, -Q.z);
                if (i > from) {
                    V.normalize(); A.set(V.x, V.y + .8f, V.z).mul(mn).normalize();
                    quad(c, a, b, 0, 1, 0, .06f, 0, .25f, light[i - 1], light[i], A.x, A.y, A.z);
                }
            }
            if (i > from) u += step;
            float[] q = a; a = b; b = q;
        }
    }

    private static void put(float[] b, int i, Matrix4f m, Vector3f p, float x, float y, float z) {
        m.transformPosition(p.x + x, p.y + y, p.z + z, A);
        b[i * 3] = A.x; b[i * 3 + 1] = A.y; b[i * 3 + 2] = A.z;
    }

    private static void quad(VertexConsumer c, float[] a, float[] b, int i, int j, float u0, float u1, float v0, float v1, int la, int lb, float nx, float ny, float nz) {
        i *= 3; j *= 3;
        c.addVertex(a[i], a[i + 1], a[i + 2], -1, u0, v0, OverlayTexture.NO_OVERLAY, la, nx, ny, nz);
        c.addVertex(a[j], a[j + 1], a[j + 2], -1, u0, v1, OverlayTexture.NO_OVERLAY, la, nx, ny, nz);
        c.addVertex(b[j], b[j + 1], b[j + 2], -1, u1, v1, OverlayTexture.NO_OVERLAY, lb, nx, ny, nz);
        c.addVertex(b[i], b[i + 1], b[i + 2], -1, u1, v0, OverlayTexture.NO_OVERLAY, lb, nx, ny, nz);
    }
}
