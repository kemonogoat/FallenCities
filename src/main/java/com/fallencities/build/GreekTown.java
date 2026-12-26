package com.fallencities.build;

import com.fallencities.plan.Isles;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.Direction;

/** Reparte los volúmenes del archipiélago griego: casas, iglesia, molinos, árboles y barcas, cada uno en su sitio del plano. */
public final class GreekTown {
    /** Esquina, cota, medidas en el plano, hacia dónde mira y volumen mirando al norte. */
    public record Part(int u, int v, int y, int w, int d, Direction turn, Supplier<Vox> make) {}

    public static List<Part> parts(Isles p) {
        List<Part> l = new ArrayList<>();
        for (Isles.Thing t : p.things) { // antes que las casas, que mandan donde se tocan
            if (mill(p, t.u(), t.v()) && !t.what().equals("lamp") && !t.what().equals("bollard") && !t.what().equals("cargo") && !t.what().equals("fountain")) continue;
            int q = switch (t.what()) { case "tree", "olive" -> 4; case "cypress", "fountain", "cargo" -> 1; default -> 0; };
            l.add(new Part(t.u() - q, t.v() - q, t.y(), 2 * q + 1, 2 * q + 1, Direction.NORTH, () -> GreekPort.thing(t)));
        }
        Rand r = new Rand(p.seed).fork(21);
        for (Isles.Pier o : p.piers) for (int e = -1; e <= 1; e += 2) for (int k = 0; k < 2; k++) { // barcas amarradas, y alguna hundida
            long s = r.next(); int u = o.u() + e * 4 - 2, v = o.v() - 13 - k * 12; boolean sunk = r.chance(.22);
            if (r.chance(.25) || o.v() - o.n() > v + 4 || !deep(p, u - 1, v, 7, 11, sunk ? -5 : -2)) continue;
            l.add(new Part(u, v, sunk ? -4 : 0, 5, 11, r.chance(.5) ? Direction.NORTH : Direction.SOUTH, () -> GreekPort.boat(s)));
        }
        for (Isles.Plot o : p.plots) {
            switch (o.lot()) {
                case CHURCH -> l.add(part(o, () -> GreekChurch.church(o)));
                case CHAPEL -> l.add(part(o, () -> GreekChurch.chapel(o)));
                case BELL -> l.add(part(o, () -> GreekChurch.bell(o, o.y() == p.ky ? 27 : 17)));
                case LIGHTHOUSE -> l.add(part(o, () -> GreekPort.lighthouse(o)));
                case MILL -> l.add(part(o, () -> GreekMill.body(o)));
                default -> {
                    boolean low = mill(p, o.u() + o.w() / 2, o.v() + o.w() / 2);
                    l.add(part(o, () -> GreekHouse.make(o, (x, z) -> { int[] c = at(o, x, z); return p.kind(c[0], c[1]) == Isles.HOUSE ? 50 : p.y(c[0], c[1]) - o.y(); }, low)));
                }
            }
        }
        for (Isles.Plot o : p.plots) if (o.lot() == Isles.Lot.MILL) l.add(blades(p, o));
        return l;
    }

    private static boolean deep(Isles p, int u, int v, int w, int d, int y) { for (int b = v; b < v + d; b++) for (int a = u; a < u + w; a++) if (p.y(a, b) > y) return false; return true; }

    /** Centro de las aspas de un molino en el plano: u, altura sobre la cota del sitio, v. El eje sigue la dirección {@link Isles.Plot#dir}. */
    public static int[] hub(Isles.Plot o) { int[] c = at(o, GreekMill.SIZE / 2, GreekMill.HUB_Z); return new int[]{c[0], o.y() + GreekMill.HUB_Y, c[1]}; }

    /** Las aspas y, detrás, su eje. Giran si el molino está entero y nada se mete en el disco. */
    private static Part blades(Isles p, Isles.Plot o) {
        int c = GreekMill.SIZE / 2, q = GreekMill.REACH; int[] a = at(o, c - q, GreekMill.HUB_Z), b = at(o, c + q, GreekMill.HUB_Z + 1);
        boolean turn = spins(p, o);
        return new Part(Math.min(a[0], b[0]), Math.min(a[1], b[1]), o.y() + GreekMill.HUB_Y - q, Math.abs(a[0] - b[0]) + 1, Math.abs(a[1] - b[1]) + 1, GreekGround.dir(o.dir()), () -> GreekMill.blades(o, turn));
    }

    public static boolean spins(Isles p, Isles.Plot o) { return GreekMill.whole(o) && clear(p, o); }

    private static boolean clear(Isles p, Isles.Plot o) {
        int m = GreekHouse.FRONT;
        for (int k = -GreekMill.REACH; k <= GreekMill.REACH; k++) {
            int[] c = at(o, GreekMill.SIZE / 2 + k, GreekMill.HUB_Z);
            double low = o.y() + GreekMill.HUB_Y - Math.sqrt(Math.max(0, GreekMill.REACH * GreekMill.REACH - k * k));
            if (p.y(c[0], c[1]) + 1 >= low) return false;
            for (Isles.Plot e : p.plots) {
                boolean x = (e.dir() & 1) == 0; int w = x ? e.d() : e.w(), d = x ? e.w() : e.d();
                if (e != o && c[0] >= e.u() - m && c[1] >= e.v() - m && c[0] < e.u() + w + m && c[1] < e.v() + d + m && e.y() + (tall(e) ? 40 : 6) >= low) return false;
            }
        }
        return true;
    }

    private static boolean tall(Isles.Plot e) { return switch (e.lot()) { case CHURCH, CHAPEL, BELL, MILL, LIGHTHOUSE -> true; default -> false; }; }

    /** ¿Tiene tan cerca un molino que sus aspas podrían dar con un tejado alto o un árbol? */
    private static boolean mill(Isles p, int u, int v) { return p.plots.stream().anyMatch(m -> m.lot() == Isles.Lot.MILL && Math.hypot(m.u() + 5 - u, m.v() + 5 - v) < 20); }

    /** Columna del plano que ocupa (x, z), en las medidas de la casa: x desde la izquierda de la fachada y z hacia el fondo. */
    public static int[] at(Isles.Plot o, int x, int z) {
        return switch (o.dir()) {
            case 0 -> new int[]{o.u() + o.d() - 1 - z, o.v() + x};
            case 1 -> new int[]{o.u() + o.w() - 1 - x, o.v() + o.d() - 1 - z};
            case 2 -> new int[]{o.u() + z, o.v() + o.w() - 1 - x};
            default -> new int[]{o.u() + x, o.v() + z};
        };
    }

    /** Volumen de un solar, con el margen de las casas. */
    private static Part part(Isles.Plot o, Supplier<Vox> make) {
        int side = GreekHouse.SIDE, front = GreekHouse.FRONT;
        int[] a = at(o, -side, -front), b = at(o, o.w() - 1 + side, o.d() - 1 + side);
        return new Part(Math.min(a[0], b[0]), Math.min(a[1], b[1]), o.y(), Math.abs(a[0] - b[0]) + 1, Math.abs(a[1] - b[1]) + 1, GreekGround.dir(o.dir()), make);
    }

    private GreekTown() {}
}
