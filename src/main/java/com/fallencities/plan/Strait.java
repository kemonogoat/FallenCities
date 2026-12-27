package com.fallencities.plan;

import com.fallencities.Struct;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * Busca dónde tender un puente gigante (tierra en los dos extremos y agua, un valle o un desierto en medio) y decide sus cotas y su estado.
 * El eje va de frente (v = 0) a fondo; pasado el arco, el acceso de atrás se curva hacia las u altas.
 */
public final class Strait {
    /** Medidas del plano: ancho, largo y u del eje. Sobre el eje: anclaje del frente, las dos torres, los dos pilones del arco, radio de la curva y final de la calzada. */
    public static final int W = 92, D = 580, C = W / 2, A1 = 88, T1 = 160, T2 = 386, A2 = 458, P2 = 508, R = 100, END = 586;
    /** Alto de las torres sobre el tablero; sus plantas miden 8 desde ahí hacia abajo. */
    public static final int TALL = 64;
    /** Valor de {@link Shape#fort} cuando el fuerte no cabe sin excavar. */
    public static final int NO_FORT = Integer.MIN_VALUE;
    /** Paso de la malla con que se busca. */
    private static final int STEP = 48;

    /** Estado del puente. DRY es el derrumbado sin agua debajo, con el barco varado. */
    public enum State { WHOLE, BROKEN, DRY }

    /**
     * Cotas y estado de un puente. Las alturas son de superficie: el primer bloque libre. e0 y e1, los extremos; deck, el tablero en las torres; base, lo alto de
     * los pilares de cada torre; fort, la explanada del fuerte o {@link #NO_FORT}; bed, el fondo bajo el vano. bad es la torre inclinada, 0 o 1.
     */
    public record Shape(long seed, int sea, int e0, int e1, int deck, int[] base, int fort, int bed, State state, int bad) {}

    /** Las cotas de un sitio ya elegido. */
    public static Shape shape(Terrain t, Landmarks.Spot s) {
        Shape q = shape(t, s, s.seed);
        if (q != null) return q;
        throw new IllegalStateException("puente sin sitio en " + s.x + " " + s.z); // no puede ser: el sitio salió de aquí
    }

    private static int ground(Terrain t, Landmarks.Spot s, int u, int v) { int[] a = s.world(u, v); return t.near(a[0], a[1]); }

    /** Null si no cabe. Mira primero lo que más descarta. */
    private static Shape shape(Terrain t, Landmarks.Spot s, long seed) {
        int sea = t.sea, mid = (T1 + T2) / 2, m = ground(t, s, C, mid), e0 = ground(t, s, C, 0) + 1, e1 = ground(t, s, C + 29, D - 4) + 1;
        if (e0 <= sea + 1 || e1 <= sea + 1 || m > Math.min(e0, e1) + 1) return null;
        int deck = Math.min(Math.max(sea + 31, Math.max(e0, e1) + 4), Math.min(e0 + 28, e1 + 30)), bed = m, wet = 0;
        if (deck < Math.max(e0, e1) - 8 || deck + TALL + 12 > t.roof) return null;
        for (int k = 0; k < 7; k++) { // de torre a torre
            int y = ground(t, s, C, T1 + 16 + (T2 - T1 - 32) * k / 6);
            if (y > deck - 14) return null;
            bed = Math.min(bed, y);
            if (y < sea - 3) wet++;
        }
        int[] base = new int[2];
        for (int k = 0; k < 2; k++) {
            int top = sea + 2;
            for (int o = -1; o <= 1; o++) { int y = ground(t, s, C + o * 14, k == 0 ? T1 : T2); if (y < sea - 34) return null; top = Math.max(top, y + 1); }
            if (top > deck - 14) return null;
            base[k] = deck - (deck - top) / 8 * 8;
        }
        int low = 0;
        for (int k = 0; k < 4; k++) { // la orilla llega a los anclajes y la calzada no se entierra
            int a = ground(t, s, C, A1 * k / 4), b = k == 3 ? ground(t, s, C, A2) : ground(t, s, k == 0 ? C + 22 : k == 1 ? C + 9 : C, D - 20 - k * 28);
            if (a > e0 + (deck - 6 - e0) * k / 4. + 9 || b > deck + 6) return null;
            if (a < sea - 10 || b < sea - 10) return null;
            if (a < sea) low++;
            if (b < sea) low++;
        }
        if (low > 4) return null;
        int f = ground(t, s, C - 14, (A2 + P2) / 2), fort = Math.max(sea + 2, Math.min(deck - 27, f + 1));
        dig: for (int u = C - 44; u <= C + 16; u += 15) for (int v = A2 + 5; v <= A2 + 45; v += 20) if (ground(t, s, u, v) > fort + 4) { fort = NO_FORT; break dig; } // en ladera habría que hacerle un foso
        Rand r = new Rand(seed ^ 0x6A7EL);
        boolean dry = wet < 2 && desert(t, s.x, s.z), hurt = r.chance(.45);
        return new Shape(seed, sea, e0, e1, deck, base, fort, bed, dry ? State.DRY : hurt ? State.BROKEN : State.WHOLE, r.i(2));
    }

    private static boolean desert(Terrain t, int x, int z) { return t.scan(x, t.sea + 8, z).is(net.neoforged.neoforge.common.Tags.Biomes.IS_DESERT); }

    /**
     * Sitios de la celda, del mejor al peor: {nota, cota, x, z, frente}. Una malla da las alturas de toda la celda, que salen baratas; con ellas se ve qué puntos
     * tienen tierra a los dos lados, y solo esos se miden a fondo. Una de cada tres celdas prefiere el desierto, que es muy raro.
     */
    static List<double[]> find(Terrain t, Struct type, int gx, int gz, int gap, long seed) {
        List<double[]> look = new ArrayList<>(), good = new ArrayList<>();
        Rand r = new Rand(seed);
        boolean arid = r.chance(.34);
        int m = Math.min(gap / 2 - 1, type.hd), n = (gap - 2 * m) / STEP, sea = t.sea;
        for (int k = 0; k <= n; k++) for (int j = 0; j <= n; j++) {
            int x = gx * gap + m + j * STEP, z = gz * gap + m + k * STEP, y = t.near(x, z);
            boolean wet = y < sea - 3, sand = false;
            for (int ax = 0; ax < 2; ax++) {
                int dx = ax == 0 ? 1 : 0, dz = 1 - dx, a = t.near(x - dx * 288, z - dz * 288), b = a <= sea ? 0 : t.near(x + dx * 288, z + dz * 288);
                if (a <= sea || b <= sea || Math.abs(a - b) > 26 || y > Math.min(a, b) + 1) continue;
                double note = Math.abs(a - b) * .3 + Rand.at(seed ^ ax, x, z) * 12;
                if (wet) { if (t.near(x - dx * 64, z - dz * 64) >= sea - 1 || t.near(x + dx * 64, z + dz * 64) >= sea - 1) note += 12; }
                else if (!(sand = sand || desert(t, x, z))) { if (y > Math.min(a, b) - 14) continue; note += 40; } // un valle, si no hay nada mejor
                else note += Math.max(0, y - Math.min(a, b) + 8) * .8;
                if (sand != arid) note += 30;
                look.add(new double[]{note, x, z, ax});
            }
        }
        look.sort(Comparator.comparingDouble(q -> q[0]));
        for (double[] q : look) {
            int x = (int) q[1], z = (int) q[2];
            if (good.stream().anyMatch(o -> Math.hypot(o[2] - x, o[3] - z) < 260)) continue;
            Direction f = q[3] == 0 ? r.chance(.5) ? Direction.EAST : Direction.WEST : r.chance(.5) ? Direction.SOUTH : Direction.NORTH;
            for (int k = 0; k < 2; k++, f = f.getOpposite()) {
                Shape s = shape(t, new Landmarks.Spot(type, gx, gz, x, z, 0, f, 0, null), 0);
                if (s == null) continue;
                good.add(new double[]{q[0], s.e0 - 1, x, z, f.get2DDataValue()});
                break;
            }
            if (good.size() == 24) break;
        }
        return good;
    }

    private Strait() {}
}
