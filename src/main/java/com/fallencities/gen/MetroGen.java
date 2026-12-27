package com.fallencities.gen;

import com.fallencities.Models;
import com.fallencities.build.B;
import com.fallencities.plan.Bend;
import com.fallencities.plan.City;
import com.fallencities.plan.Metro;
import com.fallencities.plan.Stand;
import com.fallencities.util.Rand;
import com.simibubi.create.content.trains.track.ITrackBlock;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Metro: reparte cada chunk entre {@link MetroTunnel} (túneles, curvas y vías) y {@link MetroStation} (estaciones y bocas), y
 * coloca los trenes. Una estación por línea conserva un tren entero que {@link com.fallencities.Trains} pone en marcha; los
 * demás convoyes son restos.
 */
public final class MetroGen {
    /** Desde el centro de la estación hasta el punto donde para la cabeza del tren. */
    public static final int STOP = 8 - Metro.HALF;
    static final String[] COLORS = {"red", "blue", "green", "orange", "purple", "cyan"};

    private final W w;
    private final Metro m;
    private final Direction du, dv;
    private final long seed;

    private MetroGen(W w, Metro m) {
        this.w = w; this.m = m; seed = m.seed;
        du = m.alongX ? Direction.EAST : Direction.SOUTH; dv = m.alongX ? Direction.SOUTH : Direction.EAST;
    }

    /** Dibuja lo que cae en el chunk: tramos rectos, curvas y estaciones. */
    static void run(W w, City c) {
        List<Object> l = c.metroIn(w.x0 >> 4, w.z0 >> 4);
        for (Object o : l) {
            if (o instanceof Metro m) new MetroGen(w, m).leg();
            else if (o instanceof Bend b) MetroTunnel.bend(w, b);
        }
        for (Object o : l) if (o instanceof Stand s) new MetroGen(w, s.m()).stand(s);
        for (Object o : l) if (o instanceof Metro m) new MetroGen(w, m).trains(); // asoman por los túneles: no caben en el andén
    }

    /**
     * Vuelve a tender la vía que une las estaciones donde un cráter, una grieta o una isla flotante se la hayan llevado: queda
     * colgando sobre una viga.
     */
    static void relay(W w, City c) {
        for (Object o : c.metroIn(w.x0 >> 4, w.z0 >> 4)) {
            if (o instanceof Bend b && b.joined) MetroTunnel.relay(w, b);
            if (!(o instanceof Metro m)) continue;
            for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
                int u = m.alongX ? x : z, side = (m.alongX ? z : x) - m.line;
                if (side != 3 * m.clear || u < m.u0 || u > m.u1 || !m.joined(u) || w.get(x, m.y, z).getBlock() instanceof ITrackBlock) continue;
                support(w, x, m.y - 1, z, m.alongX);
                w.set(x, m.y, z, B.s("create:track[shape=" + (m.alongX ? "xo" : "zo") + "]|rail"));
            }
        }
    }

    /** Viga bajo una vía que ha quedado en el aire. */
    static void support(W w, int x, int y, int z, boolean alongX) {
        BlockState s = w.get(x, y, z);
        if (s.isAir() || !s.getFluidState().isEmpty()) w.set(x, y, z, B.s("create:metal_girder[" + (alongX ? "x" : "z") + "=true]|polished_deepslate_slab[type=top]"));
    }

    private void leg() {
        MetroTunnel t = new MetroTunnel(w, m);
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int u = m.alongX ? x : z, o = (m.alongX ? z : x) - m.line;
            if (Math.abs(o) <= 7 && u >= m.u0 && u <= m.u1) t.column(u, o);
        }
    }

    private void stand(Stand s) {
        com.fallencities.build.Vox v = MetroStation.of(s, m.city.theme);
        int a = s.s().u() + s.lo(), b = m.line - MetroStation.W;
        w.blit(v, m.alongX ? a : b, MetroStation.base(s), m.alongX ? b : a, false);
        int from = Math.max(s.s().u() - Metro.HALF - 1, m.alongX ? w.x0 : w.z0), to = Math.min(s.s().u() + Metro.HALF + 1, (m.alongX ? w.x0 : w.z0) + 15);
        for (int u = from; u <= to; u++) { rail(u, -3); rail(u, 3); }
        signs(s.s());
    }

    private int x(int u, int o) { return m.alongX ? u : m.line + o; }

    private int z(int u, int o) { return m.alongX ? m.line + o : u; }

    private void set(int u, int o, int y, BlockState s) { w.set(x(u, o), y, z(u, o), s); }

    private void set(int u, int o, int y, String s) { w.set(x(u, o), y, z(u, o), B.s(s)); }

    private void set(int u, int o, int y, BlockState s, CompoundTag t) { w.set(x(u, o), y, z(u, o), s, t); }

    private void rail(int u, int o) { if (MetroTunnel.railed(m, u, o)) set(u, o, m.y, B.s("create:track[shape=" + (m.alongX ? "xo" : "zo") + "]|rail")); }

    /** Bloque de estación de Create, junto a la cabeza del tren, en las dos estaciones del tramo que funciona. */
    private void signs(Metro.Station s) {
        // en la misma recta el tren llega a la segunda estación hacia u creciente: para con la cola en la otra punta del andén
        boolean ahead = !s.works() && m.stations.get(0).works();
        int u = ahead ? s.u() - STOP : s.u() + STOP;
        if (!m.intact(u)) return;
        CompoundTag t = new CompoundTag();
        t.putString("id", "create:track_station");
        t.putUUID("Id", new java.util.UUID(Rand.hash(seed, s.u(), 1), Rand.hash(seed, s.u(), 2)));
        BlockPos at = new BlockPos(x(u, 7), m.y + 3, z(u, 7)), tr = new BlockPos(x(u, 3), m.y, z(u, 3)).subtract(at);
        t.put("TargetTrack", new IntArrayTag(new int[]{tr.getX(), tr.getY(), tr.getZ()}));
        t.putBoolean("TargetDirection", !ahead);
        t.putBoolean("Ortho", false);
        set(u, 7, m.y + 3, B.s("create:track_station|polished_andesite"), t);
    }

    /* ---------- trenes ---------- */

    /**
     * Tren de una estación. El que funciona llega como mucho hasta el final de la vía intacta; los demás, hasta donde siga recto
     * el túnel. Siempre da lo mismo: Trains lo repite para saber cuánto mide.
     */
    public static List<Models.Part> parts(Metro m, Metro.Station s) {
        Rand r = new Rand(Rand.hash(m.seed, s.u(), 77));
        int from = s.u() + STOP + 1;
        return s.works() ? Models.train(r, m.last() - from - 2, true) : Models.train(r, Math.min(108, m.u1 - 3 - from), false);
    }

    /** Un convoy por estación y, en los túneles sin servicio, alguno que se quedó a medio camino. */
    private void trains() {
        int lo = m.alongX ? w.x0 : w.z0, hi = lo + 15;
        for (Metro.Station s : m.stations) {
            int from = s.u() + STOP + 1;
            if (from - 4 > hi || from + Models.LONGEST < lo) continue;
            boolean works = s.works();
            int side = works ? 1 : m.joined(s.u()) ? -m.clear : new Rand(Rand.hash(seed, s.u(), 79)).pick(-1, 1); // nunca en la vía que queda libre
            TrainGen.train(w, parts(m, s), m.alongX, x(from, 3 * side), m.y, z(from, 3 * side), 1, Rand.hash(seed, s.u(), 78), works ? 0 : 1, "metro", !works, 0);
        }
        for (int k = Math.floorDiv(lo - Models.LONGEST, SLOT); k <= Math.floorDiv(hi, SLOT); k++) lost(k);
    }

    /** Cada cuánto puede haber un tren abandonado en el túnel. */
    private static final int SLOT = 130;

    /** Tren parado en mitad del túnel. off = hacia dónde se salen sus últimos vagones: solo un bloque, para no cerrar la otra vía. */
    record Lost(int from, int side, List<Models.Part> parts, int off, double ruin, long seed) {}

    /** El del hueco k, o null: no toca estaciones ni la vía en servicio. */
    static Lost lost(Metro m, int k) {
        Rand r = new Rand(Rand.hash(m.seed ^ 0x7A, k, 3));
        if (!r.chance(.7)) return null;
        int from = k * SLOT + r.i(4, 40), side = r.pick(-1, 1);
        List<Models.Part> l = Models.train(r, r.i(30, 118), false);
        if (l.isEmpty()) return null;
        int end = from + Models.length(l);
        if (from - 6 < m.u0 || end + 4 > m.u1 || m.first() <= end + 4 && m.last() >= from - 6) return null;
        for (Metro.Station s : m.stations) if (end > s.u() - Metro.HALF - 4 && from - 4 < s.u() + STOP + (m.intact(s.u()) ? Metro.HALF * 2 : 112)) return null;
        double q = r.d();
        if (m.joined(from - 6, end + 4)) side = -m.clear;
        return new Lost(from, side, l, q < .4 ? -side : 0, r.d(.8, 1.5), r.next());
    }

    private void lost(int k) {
        Lost t = lost(m, k);
        if (t == null) return;
        TrainGen.train(w, t.parts, m.alongX, x(t.from, 3 * t.side), m.y, z(t.from, 3 * t.side), 1, t.seed, t.ruin, "metro", true, t.off);
    }
}
