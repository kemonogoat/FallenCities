package com.fallencities.gen;

import com.fallencities.Vehicles;
import com.fallencities.build.Vox;
import com.fallencities.plan.City;
import com.fallencities.plan.Cols;
import com.fallencities.plan.Lot;
import com.fallencities.plan.Prop;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Parte de un edificio volcado que cae sobre la acera y la calzada. Nunca pasa del eje de la calle: siempre queda media libre. */
final class Spill {
    static void run(W w, Cols c, City city) {
        Lot prev = null;
        java.util.Set<Lot> seen = null;
        for (int k = 0; k < Cols.N * Cols.N; k += k % Cols.N + 4 < Cols.N ? 4 : Cols.N * 4 - k % Cols.N) {
            if (c.kind[k] != Cols.LOT || c.ref[k] == prev) continue;
            prev = (Lot) c.ref[k];
            if (!prev.type.equals("toppled")) continue;
            if (seen == null) seen = new java.util.HashSet<>();
            if (seen.add(prev)) one(w, c, city, prev);
        }
    }

    private static void one(W w, Cols c, City city, Lot l) {
        Direction f = l.front;
        int F = 12, x0 = f == Direction.WEST ? l.x0 - F : f == Direction.EAST ? l.x1 + 1 : l.x0, z0 = f == Direction.NORTH ? l.z0 - F : f == Direction.SOUTH ? l.z1 + 1 : l.z0;
        int x1 = f.getAxis() == Direction.Axis.X ? x0 + F - 1 : l.x1, z1 = f.getAxis() == Direction.Axis.Z ? z0 + F - 1 : l.z1;
        if (x0 > w.x0 + 15 || x1 < w.x0 || z0 > w.z0 + 15 || z1 < w.z0) return;
        // los vehículos utilizables se colocan más tarde: donde hay uno, no cae nada
        for (int i = x0 - 8 >> 4; i <= x1 + 8 >> 4; i++) for (int j = z0 - 8 >> 4; j <= z1 + 8 >> 4; j++)
            for (Prop p : city.propsAt(i, j)) if (p.type().startsWith(Vehicles.PREFIX) && p.x() <= x1 + 4 && p.x() + p.w() >= x0 - 4 && p.z() <= z1 + 4 && p.z() + p.d() >= z0 - 4) return;
        Vox v = l.vox().over;
        if (v == null) return;
        for (int x = Math.max(x0, w.x0); x <= Math.min(x1, w.x0 + 15); x++) for (int z = Math.max(z0, w.z0); z <= Math.min(z1, w.z0 + 15); z++) {
            int far = f == Direction.WEST ? l.x0 - x : f == Direction.EAST ? x - l.x1 : f == Direction.NORTH ? l.z0 - z : z - l.z1, lanes = 0;
            boolean ok = true;
            for (int q = 1; q <= far && ok; q++) {
                int k = c.i(x - f.getStepX() * (far - q), z - f.getStepZ() * (far - q)), hw = c.aux[k] >> 8 & 255;
                ok = c.kind[k] == Cols.WALK || c.kind[k] == Cols.LANE && c.aux[k] >= 0 && ++lanes <= hw;
            }
            if (!ok) continue;
            int y = Math.floorDiv(c.h2[c.i(x, z)], 2);
            for (int k = v.g + 1; k < v.sy; k++) {
                BlockState s = v.get(x - x0, k, z - z0);
                if (s != null && !s.isAir()) w.set(x, y + k - v.g, z, s, v.tagAt(x - x0, k, z - z0));
            }
        }
    }
}
