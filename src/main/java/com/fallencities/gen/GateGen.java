package com.fallencities.gen;

import com.fallencities.Vehicles;
import com.fallencities.build.B;
import com.fallencities.build.Gate;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.Strait;
import com.fallencities.plan.WorldPlan;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/** Lleva al mundo los puentes gigantes de build/Gate: cada columna del chunk se pasa al plano y se dibuja allí. */
final class GateGen {
    private record Built(Gate gate, List<Bays.Bay> bays) {}

    static Built built(Landmarks.Spot s, com.fallencities.plan.Terrain t) {
        synchronized (s) {
            if (s.cache instanceof Built b) return b;
            Gate g = new Gate(Strait.shape(t, s), (u, v) -> { int[] a = s.world(u, v); return (int) Math.round(t.at(a[0], a[1])); });
            List<Bays.Bay> l = new ArrayList<>();
            for (int[] b : Gate.BAYS) { int y = g.rest(b); if (y > 0) Bays.add(l, s, Vehicles.STREET, Strait.C + b[1], b[0], Strait.C + b[3], b[2], 5, Direction.NORTH, 1.6, false, y); }
            Built o = new Built(g, l);
            s.cache = o;
            return o;
        }
    }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        if (s.dist(w.x0 + 8, w.z0 + 8) > 40) return;
        Built b = built(s, p.t);
        Rotation r = switch (s.front) { case EAST -> Rotation.CLOCKWISE_90; case SOUTH -> Rotation.CLOCKWISE_180; case WEST -> Rotation.COUNTERCLOCKWISE_90; default -> Rotation.NONE; };
        Column c = new Column(w, l, r, p.t.sea);
        var roads = p.roadsNear(w.x0 + 8, w.z0 + 8, 8); // las de sus dos ciudades mandan fuera del recinto
        int own = 0;
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int[] q = s.local(x, z);
            if ((s.dist(x, z) > 0 || Gate.beyond(q[0], q[1])) && covered(roads, x, z)) continue; // su carretera ya tiene la cota buena; la de atrás llega en diagonal y pisa la esquina del recinto
            c.x = x; c.z = z;
            if (b.gate.column(q[0], q[1], c)) own++;
        }
        if (own > 0) CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER | CityGen.NATURE);
        Bays.draw(w, s, b.bays);
    }

    private static boolean covered(List<com.fallencities.plan.Road> roads, int x, int z) {
        for (com.fallencities.plan.Road o : roads) if (o.covers(x, z)) return true;
        return false;
    }

    private static final class Column implements Gate.Pen {
        private final W w;
        private final Outskirts.Land l;
        private final Rotation r;
        private final int sea;
        private final Map<BlockState, BlockState> turned = new IdentityHashMap<>();
        int x, z;

        Column(W w, Outskirts.Land l, Rotation r, int sea) { this.w = w; this.l = l; this.r = r; this.sea = sea; }

        @Override public int top() { return l.top(x, z); }

        @Override public void set(int y, BlockState s, CompoundTag t) {
            if (r != Rotation.NONE) { BlockState o = turned.get(s); if (o == null) turned.put(s, o = B.turn(s, r)); s = o; if (t != null) t = com.fallencities.cable.Link.turn(t, r); }
            if (s.isAir() && w.get(x, y, z).isAir()) return;
            w.set(x, y, z, s, t);
        }

        @Override public boolean air(int y) { return w.get(x, y, z).isAir(); }

        @Override public void level(int y) { MastGen.level(w, l, x, z, y, true, sea); }
    }

    private GateGen() {}
}
