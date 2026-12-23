package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.build.B;
import com.fallencities.build.Mobs;
import com.fallencities.plan.Bend;
import com.fallencities.plan.City;
import com.fallencities.plan.Metro;
import com.fallencities.plan.Stand;
import com.fallencities.util.Rand;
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
    private final String line;
    private final long seed;

    private MetroGen(W w, Metro m) {
        this.w = w; this.m = m; seed = m.seed;
        du = m.alongX ? Direction.EAST : Direction.SOUTH; dv = m.alongX ? Direction.SOUTH : Direction.EAST;
        line = COLORS[Math.floorMod(m.number + (int) (m.city.seed & 7), COLORS.length)];
    }

    /** Dibuja lo que cae en el chunk: tramos rectos, curvas y estaciones. */
    static void run(W w, City c) {
        List<Object> l = c.metroIn(w.x0 >> 4, w.z0 >> 4);
        for (Object o : l) {
            if (o instanceof Metro m) new MetroGen(w, m).leg();
            else if (o instanceof Bend b) MetroTunnel.bend(w, b);
        }
        for (Object o : l) if (o instanceof Stand s) new MetroGen(w, s.m()).stand(s);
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
        train(s.s());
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
        int u = s.u() + STOP;
        if (!m.intact(u)) return;
        CompoundTag t = new CompoundTag();
        t.putString("id", "create:track_station");
        t.putUUID("Id", new java.util.UUID(Rand.hash(seed, s.u(), 1), Rand.hash(seed, s.u(), 2)));
        BlockPos at = new BlockPos(x(u, 7), m.y + 3, z(u, 7)), tr = new BlockPos(x(u, 3), m.y, z(u, 3)).subtract(at);
        t.put("TargetTrack", new IntArrayTag(new int[]{tr.getX(), tr.getY(), tr.getZ()}));
        t.putBoolean("TargetDirection", true);
        t.putBoolean("Ortho", false);
        set(u, 7, m.y + 3, B.s("create:track_station|polished_andesite"), t);
    }

    /* ---------- trenes ---------- */

    /** Largo útil para un tren desde el punto de parada hasta el final del andén. */
    public static final int ROOM = Metro.HALF - 2 - STOP;

    private void train(Metro.Station s) {
        Rand r = new Rand(Rand.hash(seed, s.u(), 77));
        boolean works = s.works();
        int side = works ? 1 : m.intact(s.u()) ? -1 : r.pick(-1, 1); // nunca en la vía del tren que funciona
        TrainGen.train(w, com.fallencities.Models.train(r, ROOM, works, com.fallencities.Models.own(line, works)), m.alongX, x(s.u() + STOP + 1, 3 * side), m.y, z(s.u() + STOP + 1, 3 * side), 1, Rand.hash(seed, s.u(), 78), works ? 0 : 1, "metro");
    }
}
