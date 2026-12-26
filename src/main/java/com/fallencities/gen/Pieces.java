package com.fallencities.gen;

import com.fallencities.build.Vox;
import com.fallencities.plan.Landmarks;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.Direction;

/** Volúmenes de una estructura grande, repartidos en su plano. Cada uno se construye cuando un chunk lo toca y se olvida si falta memoria. */
public final class Pieces {
    public static final class Piece {
        public final int x0, z0, x1, z1, y;
        private final Supplier<Vox> make;
        private SoftReference<Vox> vox;

        private Piece(int x0, int z0, int x1, int z1, int y, Supplier<Vox> make) { this.x0 = x0; this.z0 = z0; this.x1 = x1; this.z1 = z1; this.y = y; this.make = make; }

        public synchronized Vox vox() {
            Vox v = vox == null ? null : vox.get();
            if (v == null) vox = new SoftReference<>(v = make.get());
            return v;
        }
    }

    public final List<Piece> all = new ArrayList<>();
    /** Plazas para vehículos utilizables. */
    final List<Bays.Bay> bays = new ArrayList<>();
    private final Landmarks.Spot s;

    /** Lo que el dibujo quiera guardar junto a sus piezas. */
    Object extra;

    Pieces(Landmarks.Spot s) { this.s = s; }

    static Pieces of(Landmarks.Spot s, Consumer<Pieces> f) {
        synchronized (s) {
            if (!(s.cache instanceof Pieces)) { Pieces p = new Pieces(s); f.accept(p); s.cache = p; }
            return (Pieces) s.cache;
        }
    }

    /** (u,v) = esquina en el plano; w, d = medidas ya girado hacia turn; y = altura de su capa g sobre la cota del sitio. */
    void add(int u, int v, int w, int d, int y, Direction turn, Supplier<Vox> make) {
        int[] a = s.world(u, v), b = s.world(u + w - 1, v + d - 1);
        all.add(new Piece(Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[0], b[0]), Math.max(a[1], b[1]), s.g + y, () -> make.get().facing(turn).facing(s.front)));
    }

    /** Como add, con el volumen ya girado hacia el mundo: los copycats de un esquema también giran por dentro. */
    void turned(int u, int v, int w, int d, int y, Supplier<Vox> make) {
        int[] a = s.world(u, v), b = s.world(u + w - 1, v + d - 1);
        all.add(new Piece(Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[0], b[0]), Math.max(a[1], b[1]), s.g + y, make));
    }

    void draw(W w) {
        for (Piece p : all) if (p.x0 < w.x0 + 16 && p.x1 >= w.x0 && p.z0 < w.z0 + 16 && p.z1 >= w.z0) LandmarkGen.blit(w, p.vox(), p.x0, p.y, p.z0);
        Bays.draw(w, s, bays);
    }
}
