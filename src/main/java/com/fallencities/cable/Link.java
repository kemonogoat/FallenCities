package com.fallencities.cable;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;

/**
 * Un cable visto desde uno de sus conectores: (dx,dy,dz) = dónde acaba respecto a él y sag = flecha en centésimas de bloque.
 * Entero, el otro conector guarda el mismo cable con el signo cambiado. Suelto o a plomo solo lo guarda este.
 */
public record Link(int dx, int dy, int dz, int sag, int kind) {
    /** Entre dos conectores; roto, que baja en curva hasta el suelo; roto, que cuelga dy bloques a plomo. */
    public static final int WHOLE = 0, LOOSE = 1, PLUMB = 2;

    /** Flecha de un cable tendido a mano. */
    public static int sag(double len) { return (int) (100 * Math.min(len * .085, .15 + len * .07)); }

    public BlockPos end(BlockPos p) { return p.offset(dx, dy, dz); }

    public Link back() { return new Link(-dx, -dy, -dz, sag, kind); }

    public boolean same(Link o) { return dx == o.dx && dy == o.dy && dz == o.dz && kind == o.kind; }

    public double length() { return Math.sqrt((double) dx * dx + (double) dy * dy + (double) dz * dz); }

    /** Caída de la catenaria en t: 0 en los extremos y 1 en el punto más bajo. */
    public static double drop(double t, double sagByLen) {
        double k = Math.max(.05, Math.min(2.5, 4 * sagByLen)), c = Math.cosh(k);
        return (c - Math.cosh(k * (2 * t - 1))) / (c - 1);
    }

    /** Punto en reposo, desde el centro del conector. */
    public Vec3 at(double t) {
        return switch (kind) {
            case LOOSE -> new Vec3(dx * t, dy * (1 - (1 - t) * (1 - t)), dz * t);
            case PLUMB -> new Vec3(0, dy * t, 0);
            default -> new Vec3(dx * t, dy * t - sag / 100.0 * drop(t, sag / 100.0 / length()), dz * t);
        };
    }

    /** t del punto en reposo más cercano a p (relativo al conector). */
    public double nearest(Vec3 p) {
        double best = 1e18, r = 0;
        int n = Math.max(8, Math.min(48, (int) length()));
        for (int i = 0; i <= n; i++) { double d = at(i / (double) n).distanceToSqr(p); if (d < best) { best = d; r = i / (double) n; } }
        return r;
    }

    static ListTag save(List<Link> l) {
        ListTag t = new ListTag();
        for (Link k : l) t.add(new IntArrayTag(new int[]{k.dx, k.dy, k.dz, k.sag, k.kind}));
        return t;
    }

    static void load(CompoundTag t, List<Link> to) {
        to.clear();
        ListTag l = t.getList("Links", 11);
        for (int i = 0; i < l.size(); i++) {
            int[] a = l.getIntArray(i);
            if (a.length == 5 && a[4] >= 0 && a[4] <= 2 && (a[0] | a[1] | a[2]) != 0 && Math.abs(a[0]) <= 256 && Math.abs(a[1]) <= 256 && Math.abs(a[2]) <= 256) to.add(new Link(a[0], a[1], a[2], a[3], a[4]));
        }
    }

    /** Los mismos datos con sus cables girados; los de otros bloques se devuelven tal cual. */
    public static CompoundTag turn(CompoundTag t, Rotation r) {
        if (!t.contains("Links", 9) || !t.getString("id").equals("fallencities:cable_connector")) return t;
        List<Link> l = new java.util.ArrayList<>();
        load(t, l);
        l.replaceAll(k -> { BlockPos p = new BlockPos(k.dx, k.dy, k.dz).rotate(r); return new Link(p.getX(), p.getY(), p.getZ(), k.sag, k.kind); });
        CompoundTag o = t.copy();
        o.put("Links", save(l));
        return o;
    }

    /** Datos de un conector recién generado. */
    public static CompoundTag tag(List<Link> l) {
        CompoundTag t = new CompoundTag();
        t.putString("id", "fallencities:cable_connector");
        t.put("Links", save(l));
        return t;
    }
}
