package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.build.Masts;
import com.fallencities.build.Theme;
import com.fallencities.build.Vox;
import com.fallencities.util.Rand;
import java.lang.ref.SoftReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Torre de comunicación en un sitio remoto. (x,z) = centro de la torre, g = suelo del recinto, h = alto,
 * front = lado de la entrada del recinto y (fx,fz) = hacia dónde cae si está rota.
 */
public final class Mast {
    /** Hasta dónde puede llegar lo que se dibuja, caída incluida. */
    public static final int REACH = 118;
    /** Lo que se allana alrededor del recinto. */
    public static final int APRON = 12;
    private final int gx, gz, x, z, g, h;
    public final Masts.Kind kind;
    public final Direction front;
    public final int fx, fz, x0, z0, x1, z1;
    public final long seed;
    public final Theme theme;
    private SoftReference<Vox> yard;

    private Mast(int gx, int gz, int x, int z, int g, int h, Masts.Kind kind, Direction front, long seed, Theme theme) {
        this.gx = gx; this.gz = gz; this.x = x; this.z = z; this.g = g; this.h = h; this.kind = kind; this.front = front; this.seed = seed; this.theme = theme;
        Direction f = front.getClockWise(); // con la entrada al norte, la torre cae al este
        fx = f.getStepX(); fz = f.getStepZ();
        int w = Masts.CW, d = Masts.CD, cx = Masts.CX, cz = Masts.CZ;
        int[] c = switch (front) { case EAST -> new int[]{d - 1 - cz, cx}; case SOUTH -> new int[]{w - 1 - cx, d - 1 - cz}; case WEST -> new int[]{cz, w - 1 - cx}; default -> new int[]{cx, cz}; };
        boolean swap = front.getAxis() == Direction.Axis.X;
        x0 = x - c[0]; z0 = z - c[1]; x1 = x0 + (swap ? d : w) - 1; z1 = z0 + (swap ? w : d) - 1;
    }

    public int gx() { return gx; }
    public int gz() { return gz; }
    public int x() { return x; }
    public int z() { return z; }
    public int g() { return g; }
    public int h() { return h; }

    /** La mejor loma de la celda, lejos de toda ciudad; null si no hay sitio. Solo mira el terreno: no planea nada. */
    static Mast spot(WorldPlan w, int gx, int gz) {
        Rand r = new Rand(Rand.hash(w.seed ^ 0x3A57, gx, gz));
        if (!com.fallencities.Struct.TOWER.on() || !r.chance(FCConfig.MAST_CHANCE.get())) return null;
        int s = FCConfig.MAST_SPACING.get(), bx = 0, bz = 0;
        double best = 0;
        Terrain t = w.t;
        for (int c = 0; c < 30; c++) {
            int x = gx * s + r.i(60, s - 60), z = gz * s + r.i(60, s - 60), h = t.near(x, z);
            if (h < t.sea + 1) continue;
            int lo = h, hi = h;
            for (int k = 0; k < 8; k++) { int v = t.near(x + (k % 3 - 1) * 16, z + (k / 3 - 1) * 16); lo = Math.min(lo, v); hi = Math.max(hi, v); }
            if (hi - lo > 13 || lo < t.sea) continue;
            double around = 0;
            for (int k = 0; k < 8; k++) around += t.near(x + (int) (Math.cos(k * Math.PI / 4) * 96), z + (int) (Math.sin(k * Math.PI / 4) * 96));
            // destaca sobre lo que tiene alrededor, sin ser un pico donde no cabe el recinto
            double v = 40 + Math.max(-12, Math.min(34, h - around / 8)) + Math.min(60, h - t.sea) * .1 - Math.max(0, hi - lo - 4) * 2.2;
            if (v > best && !w.inCity(x, z, 260) && !w.railBlocks(x, z, 34)) { best = v; bx = x; bz = z; }
        }
        if (best == 0) return null;
        double sum = 0;
        for (int k = 0; k < 9; k++) sum += t.at(bx + (k % 3 - 1) * 9, bz + (k / 3 - 1) * 9);
        int g = (int) Math.round(sum / 9), room = w.roof - g - 6;
        double u = r.d();
        Masts.Kind kind = u < .36 ? Masts.Kind.LATTICE : u < .56 ? Masts.Kind.GUYED : u < .7 ? Masts.Kind.POLE : u < .87 ? Masts.Kind.SNAPPED : Masts.Kind.FALLEN;
        int h = switch (kind) { case LATTICE -> r.i(62, 92); case GUYED -> r.i(60, 92); case POLE -> r.i(44, 60); case SNAPPED -> r.i(64, 90); case FALLEN -> r.i(56, 78); };
        Direction front = Direction.from2DDataValue(r.i(4));
        if (kind == Masts.Kind.FALLEN || kind == Masts.Kind.SNAPPED) { // cae por donde el terreno acompaña
            double flat = 1e9;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                Direction f = d.getClockWise();
                double e = 0, p = g;
                for (int k = 16; k <= h + 6; k += 12) { double y = t.at(bx + f.getStepX() * k, bz + f.getStepZ() * k); e = Math.max(e, Math.abs(y - p)); p = y; if (y < t.sea) e += 20; }
                if (e < flat) { flat = e; front = d; }
            }
            if (flat > 9) kind = Masts.Kind.LATTICE;
        }
        h = Math.min(h, room);
        if (h < 38) return null;
        return new Mast(gx, gz, bx, bz, g, h, kind, front, r.next(), Terrain.theme(t.biome(bx, g, bz)));
    }

    /** ¿Ninguna carretera pasa por el recinto ni por donde está caída? */
    boolean clear(WorldPlan w) {
        boolean down = kind == Masts.Kind.FALLEN || kind == Masts.Kind.SNAPPED;
        for (int k = 30; down && k <= h + 16; k += 20) if (w.railBlocks(x + fx * k, z + fz * k, 14)) return false;
        for (Road o : w.roadsNear(x, z, REACH)) {
            for (int i = 0; i < o.n; i += 4) {
                double a = o.x[i] - x, b = o.z[i] - z;
                if (Math.hypot(a, b) < 46) return false;
                double s = a * fx + b * fz;
                if (down && s > 0 && s < h + 20 && Math.abs(-a * fz + b * fx) < 20) return false;
            }
            for (Lot l : o.lots) if (Math.abs((l.x0 + l.x1) / 2 - x) < 70 && Math.abs((l.z0 + l.z1) / 2 - z) < 70) return false;
        }
        return true;
    }

    /** Recinto ya girado. Lo piden varios chunks seguidos. */
    public synchronized Vox yard() {
        Vox v = yard == null ? null : yard.get();
        if (v == null) yard = new SoftReference<>(v = Masts.compound(new Rand(seed ^ 1), theme, .5).facing(front));
        return v;
    }

    private final java.util.Map<Long, Integer> stays = new java.util.concurrent.ConcurrentHashMap<>();

    /** Suelo previsto de un anclaje, con el talud del recinto. Lo piden todos los chunks que tocan la torre y debe salirles lo mismo. */
    public int stay(Terrain t, int x, int z) {
        return stays.computeIfAbsent(com.fallencities.util.Memo.key(x, z), k -> {
            int y = (int) Math.round(t.at(x, z));
            double d = Math.hypot(Math.max(0, Math.max(x0 - x, x - x1)), Math.max(0, Math.max(z0 - z, z - z1)));
            return d > APRON ? y : (int) Math.round(Math.max(g - d * .75, Math.min(g + d * .75, y)));
        });
    }

    /** Dónde aparece quien viaja hasta aquí: delante de la entrada, mirando a la torre. */
    public BlockPos arrival() {
        boolean ns = front.getAxis() == Direction.Axis.Z;
        // hueco de la valla, en el centro del lado de la entrada según el plano del recinto
        int u = 10, px = switch (front) { case EAST -> x1 + 2; case SOUTH -> x1 - u; case WEST -> x0 - 2; default -> x0 + u; }, pz = switch (front) { case EAST -> z0 + u; case SOUTH -> z1 + 2; case WEST -> z1 - u; default -> z0 - 2; };
        return new BlockPos(px, g + 1, pz);
    }
}
