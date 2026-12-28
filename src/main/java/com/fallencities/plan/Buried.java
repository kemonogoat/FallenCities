package com.fallencities.plan;

import com.fallencities.Struct;
import java.util.ArrayList;
import java.util.List;

/**
 * Lo enterrado que las cuevas y cavernas propias deben respetar: a su alrededor se deja roca. Todo se mide columna a columna, nunca por chunk: dos
 * chunks vecinos ven lo mismo y no queda ningún corte entre ellos.
 */
public final class Buried {
    /** Recuadro protegido entre dos cotas; en los ramp bloques de alrededor el hueco se va cerrando. */
    public record Box(int x0, int z0, int x1, int z1, int y0, int y1, int ramp) {
        /** Distancia horizontal al recuadro; 0 dentro. */
        public double dist(int x, int z) { return Math.hypot(Math.max(0, Math.max(x0 - x, x - x1)), Math.max(0, Math.max(z0 - z, z - z1))); }

        /* ---------- para los demás ---------- */

    /** Algo enterrado y el recinto que ocupa, con los dos extremos dentro. */
    public record Place(String what, int x0, int y0, int z0, int x1, int y1, int z1) {
        public boolean has(int x, int y, int z) { return x >= x0 && x <= x1 && z >= z0 && z <= z1 && y >= y0 && y <= y1; }
    }

    /**
     * Las cavernas de cristal, ciudades subterráneas y demás construcciones enterradas con el centro en ese cuadrado: cada una sale en uno solo.
     * Función pura de la semilla, el terreno y la configuración. Puede situar estructuras: nunca en el hilo del servidor, ni desde una estructura con
     * preferencia sobre las de {@link Landmarks} (para esas basta {@link Cavern#contains}, que no pregunta por ninguna).
     */
    public static List<Place> in(WorldPlan w, int x0, int z0, int size) {
        List<Place> l = new ArrayList<>();
        for (Cavern c : Cavern.in(w, x0, z0, size)) l.add(new Place("CRYSTAL_CAVERN", c.x - c.r, -60, c.z - c.r, c.x + c.r, Cavern.TOP, c.z + c.r));
        for (Struct t : Struct.values()) {
            if (t.place != Struct.Place.UNDER || t.odds() <= 0) continue;
            int s = t.gap();
            for (int j = Math.floorDiv(z0, s) - 1; j <= Math.floorDiv(z0 + size, s) + 1; j++) for (int i = Math.floorDiv(x0, s) - 1; i <= Math.floorDiv(x0 + size, s) + 1; i++) {
                Landmarks.Spot p = w.landmarks.at(t, i, j);
                if (p != null && p.x >= x0 && p.x < x0 + size && p.z >= z0 && p.z < z0 + size)
                    l.add(new Place(t.name(), p.x0, -64, p.z0, p.x0 + p.sizeX() - 1, t == Struct.UNDERCITY ? 40 : p.g - 8, p.z0 + p.sizeZ() - 1));
            }
        }
        return l;
    }

    public boolean holds(int x, int y, int z) { return x >= x0 && x <= x1 && z >= z0 && z <= z1 && y >= y0 && y <= y1; }

        private static Box deep(int x, int z, int r, int ramp) { return new Box(x - r, z - r, x + r, z + r, -64, 320, ramp); }
    }

    /** Hasta dónde se busca desde el centro del chunk: lo que ocupa medio chunk, más el margen y la rampa del más ancho. */
    private static final int FAR = 80;
    /** Roca que se deja a los lados de una grieta y bloques en que el hueco se va cerrando hacia ella. */
    private static final int RIFT = 44, CLOSE = 20;

    private final WorldPlan w;
    /** Lo que ni las galerías ni las cavernas pueden tocar. */
    public final List<Box> boxes = new ArrayList<>();
    /** Salas y galerías de las minas gigantes: solo las esquivan las cavernas; que una galería estrecha corte una mina es lo natural. */
    public final List<Box> mines = new ArrayList<>();
    private final List<Site> cities;
    private final Rift rift;

    /** Lo que puede afectar al chunk. No planea nada que la generación del propio chunk no vaya a planear. */
    public Buried(WorldPlan w, int cx, int cz, boolean caverns) {
        this.w = w;
        int x = cx * 16 + 8, z = cz * 16 + 8;
        for (Landmarks.Spot s : w.landmarks.sites(x, z, FAR)) {
            boolean deep = s.type.place == Struct.Place.UNDER || s.type == Struct.ABYSS;
            int m = s.type == Struct.ABYSS ? 40 : 10;
            // de las de superficie solo importa lo que tengan de sótano
            boxes.add(new Box(s.x0 - m, s.z0 - m, s.x0 + s.sizeX() + m, s.z0 + s.sizeZ() + m, deep ? -64 : s.g - 32, 320, 16));
        }
        Bunkers.Bunker b = w.bunkers.near(x, z, 24);
        if (b != null) boxes.add(Box.deep(b.x, b.z, 64, 16));
        for (Quarry q : w.quarries.near(x, z, 48)) boxes.add(Box.deep(q.x, q.z, q.reach() + 8, 16));
        Tokyo t = w.tokyo();
        if (t != null && t.near(x, z, 60)) boxes.add(Box.deep(t.x, t.z, Tokyo.R + Tokyo.SKIRT + 12, 24));
        if (caverns) for (Mineshafts.Mine m : w.mineshafts.near(x, z, 32)) mine(m.layout(), x, z);
        cities = w.sitesNear(x, z, 60);
        rift = Rift.of(w, w.cityNear(x, z, 40));
    }

    private void mine(Mineshafts.Layout l, int x, int z) {
        for (Mineshafts.Room o : l.rooms) mine(o.box(), x, z);
        for (Mineshafts.Gallery o : l.galleries) mine(o.box(), x, z);
        for (Mineshafts.Shaft o : l.shafts) mine(o.box(), x, z);
        for (Mineshafts.Step o : l.cave) if (Math.abs(o.x() - x) < 40 && Math.abs(o.z() - z) < 40) mines.add(new Box(o.x() - 6, o.z() - 6, o.x() + 6, o.z() + 6, o.y() - 5, o.y() + 9, 8));
    }

    private void mine(Mineshafts.Box b, int x, int z) {
        if (b.touches(x - 40, z - 40, x + 40, z + 40)) mines.add(new Box(b.x0() - 4, b.z0() - 4, b.x1() + 4, b.z1() + 4, b.y0() - 6, b.y1() + 5, 8));
    }

    /** Por encima de esta cota no se excava: sótanos, metro y cimientos de las ciudades. Altísima fuera de ellas. */
    public double lid(int x, int z) {
        double out = 1e9;
        for (Site s : cities) out = Math.min(out, Math.hypot(x - s.cx(), z - s.cz()) - s.R() * 1.12 - 16);
        return out > 40 ? 1e9 : w.t.at(x, z) - 46 + Math.max(0, out);
    }

    /** Cuánto se puede abrir un hueco junto a una grieta: 0 nada, 1 todo. */
    public double free(int x, int z) { return rift == null ? 1 : Math.max(0, Math.min(1, (rift.at(x, z) - RIFT) / CLOSE)); }

    /* ---------- para los demás ---------- */

    /** Algo enterrado y el recinto que ocupa, con los dos extremos dentro. */
    public record Place(String what, int x0, int y0, int z0, int x1, int y1, int z1) {
        public boolean has(int x, int y, int z) { return x >= x0 && x <= x1 && z >= z0 && z <= z1 && y >= y0 && y <= y1; }
    }

    /**
     * Las cavernas de cristal, ciudades subterráneas y demás construcciones enterradas con el centro en ese cuadrado: cada una sale en uno solo.
     * Función pura de la semilla, el terreno y la configuración. Puede situar estructuras: nunca en el hilo del servidor, ni desde una estructura con
     * preferencia sobre las de {@link Landmarks} (para esas basta {@link Cavern#contains}, que no pregunta por ninguna).
     */
    public static List<Place> in(WorldPlan w, int x0, int z0, int size) {
        List<Place> l = new ArrayList<>();
        for (Cavern c : Cavern.in(w, x0, z0, size)) l.add(new Place("CRYSTAL_CAVERN", c.x - c.r, -60, c.z - c.r, c.x + c.r, Cavern.TOP, c.z + c.r));
        for (Struct t : Struct.values()) {
            if (t.place != Struct.Place.UNDER || t.odds() <= 0) continue;
            int s = t.gap();
            for (int j = Math.floorDiv(z0, s) - 1; j <= Math.floorDiv(z0 + size, s) + 1; j++) for (int i = Math.floorDiv(x0, s) - 1; i <= Math.floorDiv(x0 + size, s) + 1; i++) {
                Landmarks.Spot p = w.landmarks.at(t, i, j);
                if (p != null && p.x >= x0 && p.x < x0 + size && p.z >= z0 && p.z < z0 + size)
                    l.add(new Place(t.name(), p.x0, -64, p.z0, p.x0 + p.sizeX() - 1, t == Struct.UNDERCITY ? 40 : p.g - 8, p.z0 + p.sizeZ() - 1));
            }
        }
        return l;
    }

    public boolean holds(int x, int y, int z) {
        for (Box b : boxes) if (b.holds(x, y, z)) return true;
        return y > lid(x, z) || free(x, z) <= 0;
    }
}
