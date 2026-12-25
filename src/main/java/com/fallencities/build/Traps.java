package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.plan.Quarry;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Dónde van las trampas de TNT de una mina: en las rampas, junto a lo que apetece coger, y en las paredes. Solo geometría; las escribe gen/TrapGen. */
public final class Traps {
    /** Placas en el suelo, veta señuelo en la pared, cable de lado a lado de la rampa y barril con sorpresa. */
    public enum Kind { FLOOR, VEIN, WIRE, BARREL }

    /**
     * VEIN: (x,y,z) es el mineral que se pica y d mira hacia el cráter; detrás van el observador y la TNT.
     * Las demás: (x,y,z) es el suelo del centro y d la dirección de la tira de placas o del cable. Cada trampa cabe entera en un chunk.
     */
    public record Trap(Kind kind, int x, int y, int z, Direction d) {
        public boolean vein() { return kind == Kind.VEIN; }
        /** Casillas que ocupa a cada lado del centro. */
        public int half() { return kind == Kind.WIRE ? 3 : 1; }
        /** ¿Es una de sus cargas? */
        public boolean holds(BlockPos p) {
            int a = p.getX() - x, b = p.getY() - y, c = p.getZ() - z, sx = d.getStepX(), sz = d.getStepZ();
            if (kind == Kind.VEIN) return a == -2 * sx && c == -2 * sz && (b == 0 || b == -1);
            if (a * sz != 0 || c * sx != 0) return false;
            int far = Math.abs(a) + Math.abs(c);
            return switch (kind) {
                case WIRE -> far == 3 && (b == 0 || b == -1);
                case BARREL -> far <= 1 && b == -1 || far == 0 && b == -2;
                default -> far <= 1 && (b == -1 || b == -2);
            };
        }
    }

    /** Por tamaño de mina. */
    private static final int[] FLOOR = {10, 24, 52}, WIRE = {4, 10, 22}, BARREL = {3, 6, 12}, VEIN = {8, 18, 36};

    private Traps() {}

    public static List<Trap> of(Quarry q) {
        List<Trap> l = new ArrayList<>();
        List<Pit.Item> items = q.items(), good = new ArrayList<>(), nests = new ArrayList<>();
        for (Pit.Item o : items) {
            if (o.v().sx == o.v().sz && (o.v().sx == 1 || o.v().sx == 5)) good.add(o); // barriles y acopios de las rampas
            for (var t : o.v().tags.values()) if (t.getString("id").equals("minecraft:mob_spawner")) { nests.add(o); break; }
        }
        Rand r = new Rand(q.seed ^ 0x7247);
        double m = FCConfig.MINE_TRAPS.get();
        ramps(q, l, Kind.BARREL, many(BARREL, q, m), r, items, good, nests);
        ramps(q, l, Kind.WIRE, many(WIRE, q, m), r, items, good, nests);
        ramps(q, l, Kind.FLOOR, many(FLOOR, q, m), r, items, good, nests);
        for (int k = 0, n0 = many(VEIN, q, m); k < n0; k++) for (int t = 0; t < 900; t++) {
            double a = r.d(0, Math.PI * 2), d = q.R - q.turns * q.lane * Math.sqrt(r.d(.05, 1)) + 1.5; // más cuanto más hondo
            Trap n = vein(q, q.x + (int) (Math.cos(a) * d), q.z + (int) (Math.sin(a) * d), r.i(1, 2));
            if (n == null || !apart(l, n) || busy(items, n)) continue;
            l.add(n);
            break;
        }
        return l;
    }

    private static int many(int[] by, Quarry q, double m) { return (int) Math.round(by[q.size] * m); }

    private static void ramps(Quarry q, List<Trap> l, Kind kind, int count, Rand r, List<Pit.Item> items, List<Pit.Item> good, List<Pit.Item> nests) {
        for (int k = 0; k < count; k++) for (int t = 0; t < (kind == Kind.WIRE ? 500 : 160); t++) {
            int x, z;
            if (kind == Kind.FLOOR && k % 2 == 0 && !good.isEmpty() && t < 100) { // a un paso del botín, por el lado por el que se llega
                Pit.Item o = r.pick(good);
                double cx = o.x0() + o.v().sx / 2, cz = o.z0() + o.v().sz / 2, d = Math.max(1, Math.hypot(cx - q.x, cz - q.z)), in = o.v().sx / 2 + r.d(1.6, 3.6);
                x = (int) Math.round(cx - (cx - q.x) / d * in + r.d(-1.5, 1.5)); z = (int) Math.round(cz - (cz - q.z) / d * in + r.d(-1.5, 1.5));
            } else { double a = r.d(0, Math.PI * 2), d = r.d(q.R - q.turns * q.lane, q.R); x = q.x + (int) (Math.cos(a) * d); z = q.z + (int) (Math.sin(a) * d); }
            Trap n = floor(q, x, z, kind);
            if (n == null || !apart(l, n) || busy(items, n) || close(nests, n)) continue;
            l.add(n);
            break;
        }
    }

    private static int ground2(Quarry q, int x, int z) { double r = q.rim(x, z); return q.ground2(x, z, r, r >= q.R ? -1 : q.down(r, q.turn(x, z))); }

    /** Tira de casillas a lo ancho de la rampa, en un tramo llano y lejos del talud y del borde. El cable admite que sus postes rocen el talud. */
    private static Trap floor(Quarry q, int x, int z, Kind kind) {
        int cx = x & 15, cz = z & 15;
        int h = kind == Kind.WIRE ? 3 : 1;
        if (cx < h || cx > 15 - h || cz < h || cz > 15 - h) return null;
        double r = q.rim(x, z), n = r >= q.R ? -1 : q.down(r, q.turn(x, z)), u = q.R - r - n * q.lane;
        if (n < .3 || n >= q.turns || u < q.talus(x, z) + .9 || q.lane - u < h + 1.6) return null;
        int f = q.ground2(x, z, r, n);
        if ((f & 1) != 0) return null;
        Direction d = Math.abs(x - q.x) > Math.abs(z - q.z) ? Direction.EAST : Direction.SOUTH;
        int sx = d.getStepX(), sz = d.getStepZ();
        for (int a = -h - 1; a <= h + 1; a++) for (int b = -1; b <= 1; b++) {
            int g = ground2(q, x + a * sx + b * sz, z + a * sz + b * sx);
            if (b == 0 && Math.abs(a) <= h ? g != f : g < f - 1) return null;
        }
        return new Trap(kind, x, f >> 1, z, d);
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
        return new Trap(Kind.VEIN, x, y, z, d);
    }

    private static boolean apart(List<Trap> l, Trap n) { for (Trap o : l) if (Math.abs(o.x - n.x) < 11 && Math.abs(o.z - n.z) < 11) return false; return true; }

    /** ¿Cae sobre una pieza o debajo de ella? */
    private static boolean busy(List<Pit.Item> items, Trap t) {
        int sx = t.d.getStepX(), sz = t.d.getStepZ(), a = t.vein() ? -3 : -t.half(), b = t.half();
        return Pit.hits(items, t.x + Math.min(a * sx, b * sx), t.y - 3, t.z + Math.min(a * sz, b * sz), t.x + Math.max(a * sx, b * sx), t.y + 2, t.z + Math.max(a * sz, b * sz));
    }

    /** Junto a un nido la pisarían los propios infectados. */
    private static boolean close(List<Pit.Item> nests, Trap t) {
        for (Pit.Item o : nests) if (Math.abs(o.y0() - t.y) < 6 && Math.hypot(o.x0() + o.v().sx / 2 - t.x, o.z0() + o.v().sz / 2 - t.z) < 8) return true;
        return false;
    }
}
