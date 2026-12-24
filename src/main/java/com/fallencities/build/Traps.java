package com.fallencities.build;

import com.fallencities.plan.Quarry;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Dónde van las trampas de TNT de una mina: bajo el suelo de las rampas, junto a lo que apetece coger, y detrás de vetas señuelo. Solo geometría; las escribe gen/TrapGen. */
public final class Traps {
    /**
     * vein: (x,y,z) es el mineral que se pica y d mira hacia el cráter; detrás van el observador y la TNT.
     * Si no, (x,y,z) es el suelo que se pisa y d la dirección de la tira de tres. Cada trampa cabe entera en un chunk.
     */
    public record Trap(boolean vein, int x, int y, int z, Direction d) {
        /** ¿Es una de sus cargas? */
        public boolean holds(BlockPos p) {
            int a = p.getX() - x, b = p.getY() - y, c = p.getZ() - z, sx = d.getStepX(), sz = d.getStepZ();
            if (vein) return a == -2 * sx && c == -2 * sz && (b == 0 || b == -1);
            return a * sz == 0 && c * sx == 0 && Math.abs(a) + Math.abs(c) <= 1 && (b == -1 || b == -2);
        }
    }

    private static final int[] FLOOR = {5, 10, 20}, VEIN = {4, 8, 14};

    private Traps() {}

    public static List<Trap> of(Quarry q) {
        List<Trap> l = new ArrayList<>();
        List<Pit.Item> items = q.items(), good = new ArrayList<>(), nests = new ArrayList<>();
        for (Pit.Item o : items) {
            if (o.v().sx == o.v().sz && (o.v().sx == 1 || o.v().sx == 5)) good.add(o); // barriles y acopios de las rampas
            for (var t : o.v().tags.values()) if (t.getString("id").equals("minecraft:mob_spawner")) { nests.add(o); break; }
        }
        Rand r = new Rand(q.seed ^ 0x7247);
        for (int k = 0; k < FLOOR[q.size]; k++) for (int t = 0; t < 160; t++) {
            int x, z;
            if (k % 2 == 0 && !good.isEmpty() && t < 100) { // a un paso del botín, por el lado por el que se llega
                Pit.Item o = r.pick(good);
                double cx = o.x0() + o.v().sx / 2, cz = o.z0() + o.v().sz / 2, d = Math.max(1, Math.hypot(cx - q.x, cz - q.z)), in = o.v().sx / 2 + r.d(1.6, 3.6);
                x = (int) Math.round(cx - (cx - q.x) / d * in + r.d(-1.5, 1.5)); z = (int) Math.round(cz - (cz - q.z) / d * in + r.d(-1.5, 1.5));
            } else { double a = r.d(0, Math.PI * 2), d = r.d(q.R - q.turns * q.lane, q.R); x = q.x + (int) (Math.cos(a) * d); z = q.z + (int) (Math.sin(a) * d); }
            Trap n = floor(q, x, z);
            if (n == null || !apart(l, n) || busy(items, n) || close(nests, n)) continue;
            l.add(n);
            break;
        }
        for (int k = 0; k < VEIN[q.size]; k++) for (int t = 0; t < 900; t++) {
            double a = r.d(0, Math.PI * 2), d = q.R - q.turns * q.lane * Math.sqrt(r.d(.05, 1)) + 1.5; // más cuanto más hondo
            Trap n = vein(q, q.x + (int) (Math.cos(a) * d), q.z + (int) (Math.sin(a) * d), r.i(1, 2));
            if (n == null || !apart(l, n) || busy(items, n)) continue;
            l.add(n);
            break;
        }
        return l;
    }

    private static int ground2(Quarry q, int x, int z) { double r = q.rim(x, z); return q.ground2(x, z, r, r >= q.R ? -1 : q.down(r, q.turn(x, z))); }

    /** Tira de tres casillas a lo ancho de la rampa, en un tramo llano y lejos del talud y del borde. */
    private static Trap floor(Quarry q, int x, int z) {
        int cx = x & 15, cz = z & 15;
        if (cx < 1 || cx > 14 || cz < 1 || cz > 14) return null;
        double r = q.rim(x, z), n = r >= q.R ? -1 : q.down(r, q.turn(x, z)), u = q.R - r - n * q.lane;
        if (n < .3 || n >= q.turns || u < q.talus(x, z) + .9 || q.lane - u < 2.6) return null;
        int f = q.ground2(x, z, r, n);
        if ((f & 1) != 0) return null;
        Direction d = Math.abs(x - q.x) > Math.abs(z - q.z) ? Direction.EAST : Direction.SOUTH;
        int sx = d.getStepX(), sz = d.getStepZ();
        for (int a = -2; a <= 2; a++) for (int b = -1; b <= 1; b++) {
            int g = ground2(q, x + a * sx + b * sz, z + a * sz + b * sx);
            if (b == 0 && Math.abs(a) < 2 ? g != f : g < f - 1) return null;
        }
        return new Trap(false, x, f >> 1, z, d);
    }

    /** Bloque de la cara de una pared, a la altura de las manos, con roca de sobra detrás para esconder el resto. */
    private static Trap vein(Quarry q, int x, int z, int up) {
        int dx = q.x - x, dz = q.z - z;
        Direction d = Math.abs(dx) > Math.abs(dz) ? dx > 0 ? Direction.EAST : Direction.WEST : dz > 0 ? Direction.SOUTH : Direction.NORTH;
        int sx = d.getStepX(), sz = d.getStepZ();
        if ((x - 2 * sx) >> 4 != x >> 4 || (z - 2 * sz) >> 4 != z >> 4 || (x + sx) >> 4 != x >> 4 || (z + sz) >> 4 != z >> 4) return null;
        double r = q.rim(x + sx, z + sz), n = r >= q.R ? -1 : q.down(r, q.turn(x + sx, z + sz));
        if (n < .3) return null;
        int foot = q.ground2(x + sx, z + sz, r, n) + 1 >> 1, y = foot + up;
        if (q.g - y < 7 || Math.abs(ground2(q, x + 2 * sx, z + 2 * sz) - 2 * foot) > 2) return null; // arriba del todo la pared es tierra; y hay que poder llegar
        for (int a = 0; a <= 3; a++) for (int b = -1; b <= 1; b++) if (ground2(q, x - a * sx + b * sz, z - a * sz + b * sx) >> 1 < (a == 0 && b != 0 ? foot : y + 1)) return null;
        return new Trap(true, x, y, z, d);
    }

    private static boolean apart(List<Trap> l, Trap n) { for (Trap o : l) if (Math.abs(o.x - n.x) < 13 && Math.abs(o.z - n.z) < 13) return false; return true; }

    /** ¿Cae sobre una pieza o debajo de ella? */
    private static boolean busy(List<Pit.Item> items, Trap t) {
        int sx = t.d.getStepX(), sz = t.d.getStepZ(), a = t.vein ? -3 : -1, b = 1;
        return Pit.hits(items, t.x + Math.min(a * sx, b * sx), t.y - 3, t.z + Math.min(a * sz, b * sz), t.x + Math.max(a * sx, b * sx), t.y + 2, t.z + Math.max(a * sz, b * sz));
    }

    /** Junto a un nido la pisarían los propios infectados. */
    private static boolean close(List<Pit.Item> nests, Trap t) {
        for (Pit.Item o : nests) if (Math.abs(o.y0() - t.y) < 6 && Math.hypot(o.x0() + o.v().sx / 2 - t.x, o.z0() + o.v().sz / 2 - t.z) < 8) return true;
        return false;
    }
}
