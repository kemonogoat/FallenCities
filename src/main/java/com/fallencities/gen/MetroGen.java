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
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Metro: reparte cada chunk entre {@link MetroTunnel} (túneles, curvas y vías) y {@link MetroStation} (estaciones y bocas), y
 * coloca los trenes. Una estación por línea conserva un tren entero que {@link com.fallencities.Trains} pone en marcha; los
 * demás convoyes son restos.
 */
public final class MetroGen {
    /** Desde el centro de la estación hasta el punto donde para la cabeza del tren. */
    public static final int STOP = -14;
    /** Largo de vagón y separación entre comienzos. */
    static final int CAR = 10, PITCH = 11;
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

    private void train(Metro.Station s) {
        int head = s.u() + STOP;
        if (s.works()) {
            for (int c = 0; c < 2; c++) {
                int u0 = head + c * PITCH;
                car(u0, 3, 1, true, c == 0, c == 1);
                // pegamento: une todo el vagón y nada más
                CompoundTag g = new CompoundTag();
                g.putString("id", "create:super_glue");
                double ax = Math.min(x(u0, 1), x(u0 + CAR - 1, 5)), az = Math.min(z(u0, 1), z(u0 + CAR - 1, 5));
                g.put("From", vec(0, 0, 0));
                g.put("To", vec(m.alongX ? CAR : 5, 6, m.alongX ? 5 : CAR));
                w.entity(ax, m.y + 1, az, g);
            }
        } else {
            Rand r = new Rand(Rand.hash(seed, s.u(), 77));
            int cars = r.i(1, 3), side = m.intact(s.u()) ? -1 : r.pick(-1, 1); // nunca en la vía del tren que funciona
            for (int c = 0; c < cars; c++) car(head + c * PITCH, 3 * side, side, false, c == 0, false);
        }
    }

    private static ListTag vec(double x, double y, double z) { ListTag l = new ListTag(); l.add(DoubleTag.valueOf(x)); l.add(DoubleTag.valueOf(y)); l.add(DoubleTag.valueOf(z)); return l; }

    /** Vagón de 10x5. door = lado del andén (+1/-1). */
    private void car(int u0, int c, int door, boolean whole, boolean front, boolean back) {
        int y = m.y;
        String axis = m.alongX ? "x" : "z";
        for (int k = 0; k < CAR; k++) for (int q = -2; q <= 2; q++) {
            int u = u0 + k, o = c + q, a = Math.abs(q);
            if (!whole && Rand.at(seed ^ 0x55, u, o) < .1) continue;
            boolean end = k == 0 || k == CAR - 1;
            set(u, o, y + 2, a == 2 ? "create:railway_casing|polished_deepslate" : "create:andesite_casing|polished_andesite");
            boolean open = q == 2 * door && (k == 4 || k == 5), pass = q == 0 && end;
            for (int h = 3; h <= 5; h++) {
                BlockState s = B.AIR;
                if (a == 2 || end) {
                    if (open && h < 5) s = B.AIR;
                    else if (h == 4 && !(a == 2 && end)) s = whole || Rand.at(seed ^ h, u, o) < .5 ? B.s("create:framed_glass|glass") : B.AIR;
                    else s = B.s(h == 5 || a == 2 && end ? "light_gray_concrete" : line + "_concrete");
                }
                if (pass && !(k == 0 && front) && !(k == CAR - 1 && back)) s = h < 5 ? B.AIR : B.s("light_gray_concrete");
                if (!whole && Rand.at(seed ^ h * 31L, u, o) < .12) s = B.AIR;
                set(u, o, y + h, s);
            }
            if (whole || Rand.at(seed ^ 0x91, u, o) > .15) set(u, o, y + 6, "smooth_stone_slab");
            if (!end && a == 1 && !(q == door && (k == 4 || k == 5)) && k % 2 == 1) set(u, o, y + 3, "create:" + line + "_seat|" + line + "_carpet");
            if (!whole && a == 1 && !end && Rand.at(seed ^ 0x61, u, o) < .12) SewerGen.barrel(w, x(u, o), y + 3, z(u, o), "metro", seed);
        }
        for (int k = 1; k < CAR; k += 7) set(u0 + k, c, y + 1, "create:small_bogey[axis=" + axis + "]|polished_deepslate");
        if (whole) {
            if (front) set(u0 + 1, c, y + 3, B.f("create:controls|lever", du));
            if (back) set(u0 + CAR - 2, c, y + 3, B.f("create:controls|lever", du.getOpposite()));
        } else if (Rand.at(seed, u0, c) < .6 * FCConfig.SPAWNERS.get()) set(u0 + 4, c, y + 3, B.s("spawner"), Mobs.spawner(Mobs.Kind.WALKERS, new Rand(Rand.hash(seed, u0, c))));
    }
}
