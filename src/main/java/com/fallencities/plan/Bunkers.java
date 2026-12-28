package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.build.Theme;
import com.fallencities.build.Vox;
import com.fallencities.util.Memo;
import com.fallencities.util.Rand;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongFunction;
import java.util.function.LongToDoubleFunction;
import java.util.function.ToDoubleFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Refugios subterráneos: uno por celda como mucho, excavado en una ladera lejos de ciudades y carreteras. */
public final class Bunkers {
    /** Hasta dónde llega lo que se dibuja, taludes incluidos. */
    public static final int REACH = 84;
    private final WorldPlan w;
    private final Memo<Bunker> spots = new Memo<>(k -> spot(Memo.a(k), Memo.b(k))), all = new Memo<>(k -> { Bunker b = this.spots.get(k); return b != null && clear(b) ? b : null; });

    Bunkers(WorldPlan w) { this.w = w; }

    /** (x,z) = centro de la explanada de entrada, g = su suelo, front = hacia dónde mira la puerta. */
    public static final class Bunker {
        public final int x, z, g, x0, z0;
        public final Direction front;
        public final long seed;
        public final Theme theme;
        private SoftReference<Vox> vox;

        public Bunker(int x, int z, int g, Direction front, long seed, Theme theme) {
            this.x = x; this.z = z; this.g = g; this.front = front; this.seed = seed; this.theme = theme;
            int sx = com.fallencities.build.Bunker.SX, sz = com.fallencities.build.Bunker.SZ, cx = com.fallencities.build.Bunker.CX, cz = com.fallencities.build.Bunker.CZ;
            int[] c = switch (front) { case EAST -> new int[]{sz - 1 - cz, cx}; case SOUTH -> new int[]{sx - 1 - cx, sz - 1 - cz}; case WEST -> new int[]{cz, sx - 1 - cx}; default -> new int[]{cx, cz}; };
            x0 = x - c[0]; z0 = z - c[1];
        }

        /** Columna del mundo que corresponde a (lx,lz) del plano. */
        public int wx(int lx, int lz) { return x + front.getClockWise().getStepX() * (lx - com.fallencities.build.Bunker.CX) - front.getStepX() * (lz - com.fallencities.build.Bunker.CZ); }

        public int wz(int lx, int lz) { return z + front.getClockWise().getStepZ() * (lx - com.fallencities.build.Bunker.CX) - front.getStepZ() * (lz - com.fallencities.build.Bunker.CZ); }

        /** Y al revés: posición en el plano de una columna del mundo. */
        public int lx(int wx, int wz) { return (wx - x) * front.getClockWise().getStepX() + (wz - z) * front.getClockWise().getStepZ() + com.fallencities.build.Bunker.CX; }

        public int lz(int wx, int wz) { return -(wx - x) * front.getStepX() - (wz - z) * front.getStepZ() + com.fallencities.build.Bunker.CZ; }

        /** Respiradero en el plano: siempre dentro de un solo chunk, porque sube hasta la ladera. */
        public int[] vent() {
            for (int a = 6; a < 10; a++) for (int b = 25; b < 29; b++) { int p = wx(a, b) & 15, q = wz(a, b) & 15; if (p > 0 && p < 15 && q > 0 && q < 15) return new int[]{a, b}; }
            return new int[]{6, 25};
        }

        /** Interior ya girado. Lo piden varios chunks seguidos. */
        public synchronized Vox vox() {
            Vox v = vox == null ? null : vox.get();
            if (v == null) vox = new SoftReference<>(v = com.fallencities.build.Bunker.make(new Rand(seed), vent()).facing(front));
            return v;
        }

        /** Dónde aparece quien viaja hasta aquí: fuera del alcance de las torretas, mirando a la puerta. */
        public BlockPos arrival() { return new BlockPos(x + front.getStepX() * 34, Math.max(g, w().t.near(x + front.getStepX() * 34, z + front.getStepZ() * 34)) + 2, z + front.getStepZ() * 34); }

        private static WorldPlan w() { return WorldPlan.current(); }
    }

    private Bunker spot(int gx, int gz) {
        Rand r = new Rand(Rand.hash(w.seed ^ 0xB0C4, gx, gz));
        if (!com.fallencities.Struct.BUNKER.on() || !r.chance(FCConfig.BUNKER_CHANCE.get())) return null;
        int s = FCConfig.BUNKER_SPACING.get(), bx = 0, bz = 0, bg = 0;
        Direction bf = null;
        double best = 0;
        Terrain t = w.t;
        for (int c = 0; c < 110; c++) {
            int x = gx * s + r.i(100, s - 100), z = gz * s + r.i(100, s - 100), h = t.near(x, z);
            if (h < t.sea + 8) continue;
            Direction f = null;
            double rise = 9;
            for (Direction d : Direction.Plane.HORIZONTAL) { double q = t.at(x - d.getStepX() * 20, z - d.getStepZ() * 20) - h; if (q > rise) { rise = q; f = d; } }
            if (f == null) continue;
            int g = (int) Math.round(t.at(x, z));
            double v = fits(x, z, g, f);
            if (v > best && !w.inCity(x, z, 550) && !w.railBlocks(x, z, 90) && !w.plants.near(x, z, 260) && !w.landmarks.near(x, z, 130)) { best = v; bx = x; bz = z; bg = g; bf = f; }
        }
        return bf == null ? null : new Bunker(bx, bz, bg, bf, r.next(), Terrain.theme(t.biome(bx, bg, bz)));
    }

    /** Nota de la ladera; 0 si el refugio asomaría por algún lado o no hay explanada delante. */
    private double fits(int x, int z, int g, Direction f) {
        Terrain t = w.t;
        int px = f.getClockWise().getStepX(), pz = f.getClockWise().getStepZ();
        double back = 0;
        for (int d = -16; d <= 56; d += 8) for (int o = -20; o <= 20; o += 10) {
            double y = t.at(x + px * o - f.getStepX() * d, z + pz * o - f.getStepZ() * d) - g;
            if (d < 0) { if (Math.abs(o) <= 10 && (y > 3 || y < -10)) return 0; }
            else if (d >= 14 && y < (Math.abs(o) <= 10 && d < 28 ? 7 : 3)) return 0;
            if (d == 48) back += y / 5;
        }
        return back < 14 ? 0 : 10 + Math.min(back, 45) + Math.min(40, g - t.sea) * .3; // de verdad es un monte, no un ribazo
    }

    private boolean clear(Bunker b) {
        if (!w.quarries.near(b.x, b.z, 110).isEmpty()) return false;
        for (Road o : w.wayRoads(b.x, b.z, 200)) for (int i = 0; i < o.n; i += 8) if (Math.hypot(o.x[i] - b.x, o.z[i] - b.z) < 180) return false;
        return true;
    }

    /** El de esa celda, o null. Puede planear: fuera del hilo del servidor. */
    Bunker at(int gx, int gz) { return all.get(Memo.key(gx, gz)); }

    public Bunker near(int x, int z) { return near(x, z, REACH, all); }

    /** El que llega a menos de m. */
    public Bunker near(int x, int z, int m) { return near(x, z, REACH + m, all); }

    /** ¿Hay que impedir aquí estructuras ajenas? También las que crecen bajo tierra desde lejos. */
    boolean keepsOut(int x, int z) { return near(x, z, REACH + 100, spots) != null; }

    /** ¿Puede haber uno a menos de m? Sin mirar carreteras. */
    boolean spotNear(int x, int z, int m) { return near(x, z, REACH + m, spots) != null; }

    private Bunker near(int x, int z, int q, Memo<Bunker> from) {
        int s = FCConfig.BUNKER_SPACING.get();
        for (int j = Math.floorDiv(z - q, s); j <= Math.floorDiv(z + q, s); j++) for (int i = Math.floorDiv(x - q, s); i <= Math.floorDiv(x + q, s); i++) {
            Bunker b = spots.get(Memo.key(i, j));
            if (b != null && Math.abs(x - b.x) <= q && Math.abs(z - b.z) <= q && (b = from.get(Memo.key(i, j))) != null) return b;
        }
        return null;
    }

    /** El más cercano. Puntúa el terreno de cada celda nueva: fuera del hilo del servidor. */
    public Bunker nearest(int x, int z, int rings) { return nearest(x, z, rings, FCConfig.BUNKER_SPACING.get(), k -> { Bunker b = spots.get(k); return b == null ? Double.NaN : Math.hypot(x - b.x, z - b.z); }, all::get, b -> Math.hypot(x - b.x, z - b.z)); }

    /** Busca por anillos de celdas de lado s. guess es barato y dice a qué distancia estaría (NaN = ahí no hay); sure lo calcula de verdad. */
    static <T> T nearest(int x, int z, int rings, int s, LongToDoubleFunction guess, LongFunction<T> sure, ToDoubleFunction<T> dist) {
        int gx = Math.floorDiv(x, s), gz = Math.floorDiv(z, s), edge = Math.min(Math.min(x - gx * s, s - x + gx * s), Math.min(z - gz * s, s - z + gz * s));
        T best = null;
        for (int q = 0; q <= rings; q++) {
            List<double[]> ring = new ArrayList<>();
            for (int j = -q; j <= q; j++) for (int i = -q; i <= q; i++) if (Math.max(Math.abs(i), Math.abs(j)) == q) { double d = guess.applyAsDouble(Memo.key(gx + i, gz + j)); if (d == d) ring.add(new double[]{d, gx + i, gz + j}); }
            ring.sort(java.util.Comparator.comparingDouble(k -> k[0]));
            for (double[] k : ring) {
                if (best != null && dist.applyAsDouble(best) <= k[0]) break;
                T o = sure.apply(Memo.key((int) k[1], (int) k[2]));
                if (o != null && (best == null || dist.applyAsDouble(o) < dist.applyAsDouble(best))) best = o;
            }
            if (best != null && dist.applyAsDouble(best) <= (double) q * s + edge) break;
        }
        return best;
    }
}
