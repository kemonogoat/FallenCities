package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.build.Homestead;
import com.fallencities.build.Theme;
import com.fallencities.build.Vox;
import com.fallencities.util.Memo;
import com.fallencities.util.Rand;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Casas de campo aisladas: como mucho una por celda, lejos de ciudades y carreteras. Función pura de la semilla y el terreno. */
public final class Farms {
    /** Hasta dónde llega lo que se dibuja desde el centro, camino de entrada incluido. */
    public static final int REACH = 72;
    private static final int CITY = 320, ROAD = 130, MAST = 170, PLANT = 160;
    private final WorldPlan w;
    private final Memo<Farm> spots = new Memo<>(k -> spot(Memo.a(k), Memo.b(k))), farms = new Memo<>(k -> { Farm f = this.spots.get(k); return f != null && clear(f) ? f : null; });

    Farms(WorldPlan w) { this.w = w; }

    /** Pieza de la finca, ya en coordenadas del mundo, con su propia altura: la finca sigue el terreno. */
    public static final class Part {
        public final int x0, z0, x1, z1, y;
        private final Homestead.Piece piece;
        private final Farm f;
        private SoftReference<Vox> vox;

        private Part(Farm f, Homestead.Piece p, int[] r, int y) { this.f = f; piece = p; x0 = r[0]; z0 = r[1]; x1 = r[2]; z1 = r[3]; this.y = y; }

        public synchronized Vox vox() {
            Vox v = vox == null ? null : vox.get();
            if (v == null) vox = new SoftReference<>(v = Homestead.make(f.kind, piece, f.theme, Rand.hash(f.seed, piece.u(), piece.v())).facing(f.front));
            return v;
        }
    }

    public final class Farm {
        public final int gx, gz, x, z;
        public final Homestead.Kind kind;
        public final Direction front;
        public final long seed;
        public final Theme theme;
        public final List<Part> parts = new ArrayList<>();
        private final int x0, z0;

        private Farm(int gx, int gz, int x, int z, Homestead.Kind kind, Direction front, long seed, Theme theme) {
            this.gx = gx; this.gz = gz; this.x = x; this.z = z; this.kind = kind; this.front = front; this.seed = seed; this.theme = theme;
            boolean swap = front.getAxis() == Direction.Axis.X;
            x0 = x - (swap ? kind.d : kind.w) / 2; z0 = z - (swap ? kind.w : kind.d) / 2;
            for (Homestead.Piece p : kind.pieces) {
                int[] a = at(p.u(), p.v()), b = at(p.u() + p.w() - 1, p.v() + p.d() - 1), r = {Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[0], b[0]), Math.max(a[1], b[1])};
                double lo = 999, hi = -999, sum = 0;
                for (int k = 0; k < 9; k++) { double q = w.t.at(r[0] + (r[2] - r[0]) * (k % 3) / 2.0, r[1] + (r[3] - r[1]) * (k / 3) / 2.0); lo = Math.min(lo, q); hi = Math.max(hi, q); sum += q; }
                if (hi - lo > (p.must() ? 6 : 4)) { if (p.must()) { parts.clear(); return; } continue; }
                parts.add(new Part(this, p, r, (int) Math.round(sum / 9)));
            }
        }

        /** De la planta de la finca (entrada al norte) al mundo. */
        public int[] at(int u, int v) {
            return switch (front) {
                case EAST -> new int[]{x0 + kind.d - 1 - v, z0 + u};
                case SOUTH -> new int[]{x0 + kind.w - 1 - u, z0 + kind.d - 1 - v};
                case WEST -> new int[]{x0 + v, z0 + kind.w - 1 - u};
                default -> new int[]{x0 + u, z0 + v};
            };
        }

        /** Al revés: del mundo a la planta. */
        public int[] in(int x, int z) {
            int a = x - x0, b = z - z0;
            return switch (front) {
                case EAST -> new int[]{b, kind.d - 1 - a};
                case SOUTH -> new int[]{kind.w - 1 - a, kind.d - 1 - b};
                case WEST -> new int[]{kind.w - 1 - b, a};
                default -> new int[]{a, b};
            };
        }

        /** Delante de la entrada, mirando a la casa. */
        public BlockPos arrival() { int[] p = at(kind.gate, -9); return new BlockPos(p[0], (int) Math.round(w.t.at(p[0], p[1])) + 2, p[1]); }
    }

    /** El sitio más llano y seco de la celda, lejos de toda ciudad. Solo mira el terreno. */
    private Farm spot(int gx, int gz) {
        Rand r = new Rand(Rand.hash(w.seed ^ 0xFA23, gx, gz));
        if (!com.fallencities.Struct.FARM.on() || !r.chance(FCConfig.FARM_CHANCE.get())) return null;
        int s = FCConfig.FARM_SPACING.get(), bx = 0, bz = 0;
        double best = 1e9;
        Terrain t = w.t;
        for (int c = 0; c < 24; c++) {
            int x = gx * s + r.i(90, s - 90), z = gz * s + r.i(90, s - 90), lo = 999, hi = -999;
            if (t.near(x, z) < t.sea + 1) continue;
            for (int k = 0; k < 25; k++) { int v = t.near(x + (k % 5 - 2) * 16, z + (k / 5 - 2) * 16); lo = Math.min(lo, v); hi = Math.max(hi, v); }
            if (hi - lo > 10 || lo < t.sea || hi - lo >= best) continue;
            if (!w.inCity(x, z, CITY) && !w.railBlocks(x, z, 90)) { best = hi - lo; bx = x; bz = z; }
        }
        if (best > 100) return null;
        double u = r.d();
        Homestead.Kind kind = u < .36 ? Homestead.Kind.FARM : u < .6 ? Homestead.Kind.CABIN : u < .8 ? Homestead.Kind.BURNT : Homestead.Kind.FORT;
        Farm f = new Farm(gx, gz, bx, bz, kind, Direction.from2DDataValue(r.i(4)), r.next(), Terrain.theme(t.biome(bx, t.near(bx, bz), bz)));
        return f.parts.isEmpty() ? null : f;
    }

    /** ¿Lejos de carreteras, torres, centrales y trenes perdidos? Puede planear las carreteras de alrededor. */
    private boolean clear(Farm f) {
        if (w.plants.near(f.x, f.z, PLANT) || w.secret(f.x, f.z, 110)) return false;
        for (int k = 0; k < 5; k++) if (w.convoyNear(f.x + (k == 4 ? 0 : (k & 1) * 120 - 60), f.z + (k == 4 ? 0 : (k >> 1) * 120 - 60)) != null) return false;
        int s = FCConfig.MAST_SPACING.get();
        for (int i = Math.floorDiv(f.x - MAST, s); i <= Math.floorDiv(f.x + MAST, s); i++) for (int j = Math.floorDiv(f.z - MAST, s); j <= Math.floorDiv(f.z + MAST, s); j++) {
            Mast m = w.spotAt(i, j);
            if (m != null && Math.hypot(m.x() - f.x, m.z() - f.z) < MAST) return false;
        }
        for (Road o : w.roadsNear(f.x, f.z, ROAD)) for (int i = 0; i < o.n; i += 8) if (Math.hypot(o.x[i] - f.x, o.z[i] - f.z) < ROAD) return false;
        return true;
    }

    /** La de esa celda, o null. Puede planear las carreteras: fuera del hilo del servidor. */
    Farm at(int gx, int gz) { return farms.get(Memo.key(gx, gz)); }

    /** Finca cuyo dibujo puede llegar a este punto; casi siempre se resuelve comparando distancias. */
    public Farm near(int x, int z, int q) {
        int s = FCConfig.FARM_SPACING.get();
        for (int j = Math.floorDiv(z - q, s); j <= Math.floorDiv(z + q, s); j++) for (int i = Math.floorDiv(x - q, s); i <= Math.floorDiv(x + q, s); i++) {
            Farm f = spots.get(Memo.key(i, j));
            if (f != null && Math.abs(x - f.x) <= q && Math.abs(z - f.z) <= q) { f = farms.get(Memo.key(i, j)); if (f != null) return f; }
        }
        return null;
    }

    /** La más cercana, por anillos de celdas; kind null = cualquiera. Puede planear carreteras: fuera del hilo del servidor. */
    public Farm nearest(int x, int z, int rings, Homestead.Kind kind) {
        int s = FCConfig.FARM_SPACING.get(), gx = Math.floorDiv(x, s), gz = Math.floorDiv(z, s), edge = Math.min(Math.min(x - gx * s, s - x + gx * s), Math.min(z - gz * s, s - z + gz * s));
        Farm best = null;
        for (int q = 0; q <= rings; q++) {
            List<Farm> ring = new ArrayList<>();
            for (int j = -q; j <= q; j++) for (int i = -q; i <= q; i++) if (Math.max(Math.abs(i), Math.abs(j)) == q) { Farm f = spots.get(Memo.key(gx + i, gz + j)); if (f != null && (kind == null || f.kind == kind)) ring.add(f); }
            ring.sort(Comparator.comparingDouble(f -> Math.hypot(x - f.x, z - f.z)));
            for (Farm f : ring) {
                if (best != null && Math.hypot(x - best.x, z - best.z) <= Math.hypot(x - f.x, z - f.z)) break;
                f = farms.get(Memo.key(f.gx, f.gz));
                if (f != null) { best = f; break; }
            }
            if (best != null && Math.hypot(x - best.x, z - best.z) <= (double) q * s + edge) break;
        }
        return best;
    }
}
