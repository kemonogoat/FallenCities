package com.fallencities.plan;

import com.fallencities.Struct;
import java.util.ArrayList;
import java.util.List;

/** Lo enterrado que las cuevas y cavernas propias deben respetar: a su alrededor se deja roca. */
public final class Buried {
    /** Recuadro protegido entre dos cotas; en los ramp bloques de alrededor el hueco se va cerrando. */
    public record Box(int x0, int z0, int x1, int z1, int y0, int y1, int ramp) {
        /** Distancia horizontal al recuadro; 0 dentro. */
        public double dist(int x, int z) { return Math.hypot(Math.max(0, Math.max(x0 - x, x - x1)), Math.max(0, Math.max(z0 - z, z - z1))); }

        public boolean holds(int x, int y, int z) { return x >= x0 && x <= x1 && z >= z0 && z <= z1 && y >= y0 && y <= y1; }

        private static Box deep(int x, int z, int r, int ramp) { return new Box(x - r, z - r, x + r, z + r, -64, 320, ramp); }
    }

    /** Lo que puede afectar al chunk. No planea nada que la generación del propio chunk no vaya a planear. */
    public static List<Box> near(WorldPlan w, int cx, int cz) {
        int x = cx * 16 + 8, z = cz * 16 + 8;
        List<Box> l = new ArrayList<>();
        for (Landmarks.Spot s : w.landmarks.sites(x, z, 80)) {
            boolean deep = s.type.place == Struct.Place.UNDER || s.type == Struct.ABYSS;
            int m = s.type == Struct.ABYSS ? 40 : 10;
            // de las de superficie solo importa lo que tengan de sótano
            l.add(new Box(s.x0 - m, s.z0 - m, s.x0 + s.sizeX() + m, s.z0 + s.sizeZ() + m, deep ? -64 : s.g - 32, 320, deep ? 16 : 0));
        }
        Bunkers.Bunker b = w.bunkers.near(x, z);
        if (b != null) l.add(Box.deep(b.x, b.z, 64, 16));
        for (Quarry q : w.quarries.near(x, z, 40)) l.add(Box.deep(q.x, q.z, q.reach() + 8, 16));
        Tokyo t = w.tokyo();
        if (t != null && t.near(x, z, 60)) l.add(Box.deep(t.x, t.z, Tokyo.R + Tokyo.SKIRT + 12, 24));
        if (Rift.keepsOut(w, x, z)) l.add(Box.deep(x, z, 8, 12));
        if (w.inCity(x, z, 24)) l.add(new Box(x - 8, z - 8, x + 7, z + 7, (int) w.t.at(x, z) - 46, 320, 0));
        return l;
    }

    private Buried() {}
}
