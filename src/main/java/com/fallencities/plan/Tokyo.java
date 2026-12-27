package com.fallencities.plan;

import com.fallencities.Struct;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * Tokio-3: una sola por mundo. Ciudad blanca sobre una meseta y, debajo, un geofrente. Aquí solo está la geometría que comparten el terreno
 * ({@code gen/TokyoGround}) y la ciudad ({@code gen/TokyoCity}). Depende de la semilla y del terreno, de nada más: todo lo demás se aparta de ella.
 */
public final class Tokyo {
    /** Radio de lo llano de arriba, donde va la ciudad; ancho de las laderas; radio del geofrente. */
    public static final int R = 240, SKIRT = 110, G = 200;
    /** Suelo del geofrente y roca mínima entre su cúpula y la calle. */
    public static final int FLOOR = -46, CRUST = 34;
    /** Radio libre en el centro de la ciudad: ahí baja el pozo de acceso. */
    public static final int PLAZA = 26;
    /** Cuánto queda al sur del centro el cuartel general del geofrente. */
    public static final int HQZ = 96;

    /** Centro, cota del terreno natural y cota de las calles de arriba. */
    public final int x, z, ground, top;
    public final long seed;
    private final List<Hang> hanging;

    /** Edificio retráctil: cuelga de la cúpula y arriba tiene su compuerta. half = medio lado; drop = cuánto baja desde el techo. */
    public record Hang(int x, int z, int half, int drop) {}

    private Tokyo(int x, int z, int ground, long seed, int roof) {
        this.x = x; this.z = z; this.ground = ground; this.seed = seed;
        top = Math.min(roof - 170, Math.max(118, Math.min(140, ground + 48)));
        List<Hang> l = new ArrayList<>();
        Rand r = new Rand(Rand.hash(seed, 7, 7));
        for (int k = 0; k < 400 && l.size() < 34; k++) {
            double a = r.d(0, Math.PI * 2), d = Math.sqrt(r.d()) * G * .7;
            int hx = x + (int) (Math.cos(a) * d), hz = z + (int) (Math.sin(a) * d), half = r.i(4, 9), drop = r.i(14, 38);
            if (Math.hypot(hx - x, hz - z) < PLAZA + half + 6) continue;
            if (l.stream().anyMatch(o -> Math.max(Math.abs(o.x - hx), Math.abs(o.z - hz)) < o.half + half + 5)) continue;
            l.add(new Hang(hx, hz, half, drop));
        }
        hanging = List.copyOf(l);
    }

    public List<Hang> hanging() { return hanging; }

    public double dist(int px, int pz) { return Math.hypot(px - x, pz - z); }

    /** ¿Algo de radio m en (px,pz) la pisaría? */
    public boolean near(int px, int pz, int m) { return dist(px, pz) < R + SKIRT + m; }

    public boolean touches(int x0, int z0) { return near(x0 + 8, z0 + 8, 40); }

    /** ¿Dentro del geofrente o de su lecho? */
    public boolean inside(int px, int py, int pz) { return py >= FLOOR - 12 && dist(px, pz) < G && py < ceil(px, pz); }

    /** Primer bloque de roca sobre el hueco del geofrente a esa distancia del centro; fuera de él, FLOOR. */
    public int ceil(int px, int pz) {
        double q = dist(px, pz) / G;
        return q >= 1 ? FLOOR : FLOOR + (int) Math.round((top - CRUST - FLOOR) * Math.sqrt(1 - q * q));
    }

    /** Pie de la rampa de subida por ese lado, a la cota {@link #ground}: hasta ahí llegan las carreteras. */
    public int[] gate(Direction d) { return new int[]{x + d.getStepX() * (R + SKIRT), z + d.getStepZ() * (R + SKIRT)}; }

    /** El mejor llano seco entre 1800 y 3400 bloques del origen. Si no hay ninguno bueno, el menos malo. */
    static Tokyo find(WorldPlan w) {
        if (!Struct.TOKYO3.on()) return null;
        Rand r = new Rand(Rand.hash(w.seed, 0x70C703, 3));
        double best = 1e18;
        int bx = 0, bz = 0, bg = 0;
        for (int k = 0; k < 96; k++) {
            double a = r.d(0, Math.PI * 2), d = r.d(1800, 3400);
            int x = (int) (Math.cos(a) * d), z = (int) (Math.sin(a) * d), wet = 0, n = 0;
            int[] h = new int[25];
            double sum = 0;
            for (int j = -2; j <= 2; j++) for (int i = -2; i <= 2; i++) { int y = w.t.near(x + i * R / 2, z + j * R / 2); h[n++] = y; if (y < w.t.sea) wet++; sum += Math.max(y, w.t.sea); }
            double mean = sum / n, s = 0;
            for (int y : h) s += Math.abs(Math.max(y, w.t.sea) - mean);
            s = s / n + wet * 4 + Math.max(0, mean - 100);
            if (s < best) { best = s; bx = x; bz = z; bg = (int) Math.round(mean); }
            if (best < 5) break;
        }
        return new Tokyo(bx, bz, bg, Rand.hash(w.seed, bx, bz), w.roof);
    }
}
