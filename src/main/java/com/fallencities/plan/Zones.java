package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.Struct;
import java.util.ArrayList;
import java.util.List;

/**
 * Lo que la vía de otro mod no puede atravesar: una caja por estructura. Todo sale de {@link #in}, una línea por familia: una estructura nueva
 * añade ahí la suya. Las de {@link Struct} con sitio propio en {@link Landmarks} entran solas. Puede planear carreteras, minas y fincas: nunca en
 * el hilo del servidor.
 */
public final class Zones {
    /** Recinto en bloques, con los dos extremos dentro. round: solo cuenta el círculo inscrito. */
    public record Box(String what, int x0, int y0, int z0, int x1, int y1, int z1, boolean round) {
        public int x() { return x0 + x1 >> 1; }
        public int z() { return z0 + z1 >> 1; }
        public boolean has(double x, double y, double z) {
            if (x < x0 || x > x1 + 1 || z < z0 || z > z1 + 1 || y < y0 || y > y1 + 1) return false;
            return !round || Math.hypot(x - x(), z - z()) <= (x1 - x0) / 2.;
        }
    }

    /** Alturas que abarcan cualquier mundo. */
    private static final int LOW = -2032, HIGH = 2031;

    private final WorldPlan w;
    private final int x0, z0, size;
    private final List<Box> out = new ArrayList<>();

    private Zones(WorldPlan w, int x0, int z0, int size) { this.w = w; this.x0 = x0; this.z0 = z0; this.size = size; }

    /** Las estructuras con el centro en ese cuadrado: cada una sale en uno solo. */
    public static List<Box> in(WorldPlan w, int x0, int z0, int size) {
        Zones q = new Zones(w, x0, z0, size);
        int x = x0 + size / 2, z = z0 + size / 2, r = size / 2;
        // --- una línea por familia de estructuras ---
        for (Site s : w.sitesNear(x, z, r)) q.round(s.pripyat() ? "PRIPIAT" : s.mega() ? "METROPOLIS" : "PUEBLO", s.cx(), s.cz(), (int) (s.R() * 1.12));
        Tokyo t = w.tokyo();
        if (t != null) q.round("TOKYO3", t.x, t.z, Tokyo.R + 24);
        for (Struct s : Landmarks.TYPES) if (s != Struct.REFINERY && s.odds() > 0) q.cells(s.gap(), Math.max(s.hw, s.hd), (i, j) -> q.landmark(w.landmarks.at(s, i, j)));
        q.cells(w.spacing, 2600, (i, j) -> { Plants.Plant p = w.plants.at(i, j); if (p != null) q.square("NUCLEAR", p.x0, p.z0, p.x0 + p.size - 1, p.z0 + p.size - 1); });
        for (Quarry o : w.quarries.near(x, z, r)) q.round("MINE", o.x, o.z, o.reach());
        q.cells(FCConfig.BUNKER_SPACING.get(), 0, (i, j) -> q.bunker(w.bunkers.at(i, j)));
        for (Mineshafts.Mine m : w.mineshafts.near(x, z, r)) q.mine(m);
        for (Cavern c : Cavern.in(w, x0, z0, size)) q.cavern(c);
        for (Caves.Net n : Caves.in(w, x0, z0, size)) q.square("CUEVA (boca)", n.x - 24, n.z - 24, n.x + 24, n.z + 24);
        q.cells(FCConfig.FARM_SPACING.get(), 0, (i, j) -> q.farm(w.farms.at(i, j)));
        q.cells(FCConfig.MAST_SPACING.get(), 0, (i, j) -> { Mast m = w.mastAt(i, j); if (m != null) q.square("TOWER", m.x0, m.z0, m.x1, m.z1); });
        q.cells(FCConfig.CONVOY_SPACING.get(), 0, (i, j) -> q.convoy(w.convoyAt(i, j)));
        return q.out;
    }

    private interface Cell { void take(int i, int j); }

    /** Las celdas de lado s que tocan el cuadrado, ensanchado en lo que una estructura puede salirse de la suya. */
    private void cells(int s, int extra, Cell f) {
        for (int j = Math.floorDiv(z0 - extra, s); j <= Math.floorDiv(z0 + size + extra, s); j++) for (int i = Math.floorDiv(x0 - extra, s); i <= Math.floorDiv(x0 + size + extra, s); i++) f.take(i, j);
    }

    private void add(Box b) { if (b.x() >= x0 && b.x() < x0 + size && b.z() >= z0 && b.z() < z0 + size) out.add(b); }

    /** Todo el alto del mundo en ese rectángulo. */
    private void square(String what, int x0, int z0, int x1, int z1) { add(new Box(what, x0, LOW, z0, x1, HIGH, z1, false)); }

    /** Todo el alto del mundo en ese círculo. */
    private void round(String what, int x, int z, int r) { add(new Box(what, x - r, LOW, z - r, x + r, HIGH, z + r, true)); }

    /** Bajo tierra, de top hacia abajo. */
    private void under(String what, int x0, int z0, int x1, int z1, int top) { add(new Box(what, x0, LOW, z0, x1, top, z1, false)); }

    private void landmark(Landmarks.Spot s) {
        if (s == null) return;
        int x1 = s.x0 + s.sizeX() - 1, z1 = s.z0 + s.sizeZ() - 1;
        if (s.type.place != Struct.Place.UNDER) { square(s.type.name(), s.x0, s.z0, x1, z1); return; }
        if (s.type == Struct.BACKROOMS) { int[] b = s.box(LOW); add(new Box(s.type.name(), b[0], b[1], b[2], b[3], b[4], b[5], false)); return; } // sin entrada: se puede pasar por encima y por debajo
        int m = Under.MOUTH + 4;
        square(s.type.name() + " (boca)", s.x - m, s.z - m, s.x + m, s.z + m);
        under(s.type.name(), s.x0, s.z0, x1, z1, s.type == Struct.UNDERCITY ? 40 : s.g - 8);
    }

    private void mine(Mineshafts.Mine m) {
        int[] b = m.box(); // el pueblo, su calle y la boca, con el camino y los taludes
        square("MINESHAFT (pueblo)", b[0] - 32, b[1] - 32, b[2] + 32, b[3] + 32);
        under("MINESHAFT", m.cx() - 100, m.cz() - 100, m.cx() + 100, m.cz() + 100, m.deep + 15);
    }

    /** La caverna, bajo tierra, y la caseta con su escalera, que puede quedar en el cuadrado de al lado. */
    private void cavern(Cavern c) {
        under("CRYSTAL_CAVERN", c.x - c.r, c.z - c.r, c.x + c.r, c.z + c.r, Cavern.TOP);
        Cavern.Mouth m = c.mouth();
        if (m != null) out.add(new Box("CRYSTAL_CAVERN (bajada)", m.x() - 18, LOW, m.z() - 18, m.x() + 18, HIGH, m.z() + 18, false));
    }

    /** De la puerta hacia dentro del monte, con la explanada de delante. */
    private void bunker(Bunkers.Bunker b) {
        if (b == null) return;
        int fx = b.front.getStepX(), fz = b.front.getStepZ(), ax = b.x + fx * 12, az = b.z + fz * 12, bx = b.x - fx * 60, bz = b.z - fz * 60, sx = Math.abs(fz) * 26, sz = Math.abs(fx) * 26;
        square("BUNKER", Math.min(ax, bx) - sx, Math.min(az, bz) - sz, Math.max(ax, bx) + sx, Math.max(az, bz) + sz);
    }

    private void farm(Farms.Farm f) {
        if (f == null) return;
        int[] a = f.at(0, 0), b = f.at(f.kind.w - 1, f.kind.d - 1);
        square("FARM", Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[0], b[0]), Math.max(a[1], b[1]));
    }

    private void convoy(Convoy c) {
        if (c == null) return;
        int a = c.from - 4, b = c.to + 4;
        if (c.alongX) square("LOST_TRAIN", c.x + a, c.z - 8, c.x + b, c.z + 8); else square("LOST_TRAIN", c.x - 8, c.z + a, c.x + 8, c.z + b);
    }
}
