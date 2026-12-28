package com.fallencities.gen;

import com.fallencities.Blueprints;
import com.fallencities.Struct;
import com.fallencities.build.B;
import com.fallencities.build.Port;
import com.fallencities.build.Ship;
import com.fallencities.plan.Landmarks;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;
import java.util.HashSet;
import java.util.Set;

/**
 * Terminal de petróleo del puerto, en las u negativas de su plano: el superpetrolero amarrado al muelle, los brazos de descarga, el parque de tanques y,
 * detrás, la refinería. La tubería va toda a la misma altura, desde la cubierta del barco hasta el tubo de entrada del modelo, y se dibuja columna a
 * columna a partir de su trazado: cada chunk calcula sus uniones sin mirar a los vecinos, así que no se corta.
 */
final class Terminal {
    static final int OIL = Landmarks.OIL;
    /** Esquina del modelo de la refinería. */
    static final int RU = -166, RV = 138;
    /** Altura de la tubería sobre la cota del puerto: la de la cubierta del petrolero y la del tubo del modelo. */
    static final int H = RefineryGen.PIPE_Y;
    /** Barco: esquina en el plano (la proa mira a levante) y columna de sus tomas. */
    static final int SHIP_U = -172, SHIP_V = 40, TAKE = SHIP_U + Ship.SULEN / 2 + 3;
    /** Tanques: columna del centro de cada uno, fila común y radio. */
    static final int[] TANKS = {-156, -124, -58, -26};
    static final int TV = 119, TR = Port.OT / 2;
    /** Colector delante de los tanques; fila en que el ramal de la refinería dobla y columna por la que entra. */
    private static final int HEADER = 100, BEND = 136, IN = RU + RefineryGen.PIPE_U, END = RV + RefineryGen.PIPE_V - 1;
    /** Columnas de las dos tuberías que salen del barco, y de la gorda de cobre que las acompaña. */
    private static final int A = TAKE, B2 = TAKE + 2, BIG = TAKE - 2;

    /** Celdas {u, v} de tubería de Create, y lo que además las une (barco, tanques y modelo) sin ser suyo. */
    private static final Set<Long> PIPE = new HashSet<>(), ENDS = new HashSet<>();

    static {
        line(PIPE, A, SHIP_V + Ship.SUBEAM, A, BEND); line(PIPE, A, BEND, IN, BEND); line(PIPE, IN, BEND, IN, END);
        line(PIPE, B2, SHIP_V + Ship.SUBEAM, B2, HEADER);
        line(PIPE, TANKS[0], HEADER, TANKS[TANKS.length - 1], HEADER);
        for (int u : TANKS) { line(PIPE, u, HEADER, u, TV - TR - 1); ENDS.add(key(u, TV - TR)); }
        ENDS.add(key(A, SHIP_V + Ship.SUBEAM - 1)); ENDS.add(key(B2, SHIP_V + Ship.SUBEAM - 1)); ENDS.add(key(IN, END + 1));
    }

    private static long key(int u, int v) { return (long) u << 32 | v & 0xFFFFFFFFL; }

    private static void line(Set<Long> s, int u0, int v0, int u1, int v1) {
        for (int u = Math.min(u0, u1); u <= Math.max(u0, u1); u++) for (int v = Math.min(v0, v1); v <= Math.max(v0, v1); v++) s.add(key(u, v));
    }

    /** ¿Pasa la tubería a menos de m de la columna? Para no poner muros encima. */
    static boolean near(int u, int v, int m) {
        for (int a = -m; a <= m; a++) for (int b = -m; b <= m; b++) if (PIPE.contains(key(u + a, v + b))) return true;
        return false;
    }

    /** El barco, los brazos del muelle y los tanques. */
    static void pieces(Pieces q, Landmarks.Spot s) {
        Rand r = new Rand(s.seed ^ 0x9A15L);
        Direction N = Direction.NORTH;
        long ship = r.next();
        q.add(SHIP_U, SHIP_V, Ship.SULEN, Ship.SUBEAM, -1, N, () -> Ship.supertanker(ship, s.theme));
        // los brazos, con el poste en el muelle y la manguera sobre la cubierta
        for (int u : new int[]{TAKE - 8, TAKE + 6}) { long z = r.next(); q.add(u, SHIP_V + Ship.SUBEAM - 7, Port.AW, Port.AD, 0, N, () -> Port.arm(z, s.theme)); }
        for (int u : TANKS) { long z = r.next(); boolean burst = r.chance(.2); q.add(u - TR, TV - TR, Port.OT, Port.OT, 0, N, () -> Port.oiltank(z, s.theme, burst)); }
    }

    /** La refinería, si está activa. */
    static void refinery(W w, Landmarks.Spot s) {
        if (Struct.REFINERY.on()) RefineryGen.run(w, s, RU, RV);
    }

    /** Las tuberías con sus apoyos, en la parte del chunk que las tenga. */
    static void pipes(W w, Landmarks.Spot s) {
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int[] a = s.local(x, z);
            int u = a[0], v = a[1];
            if (u >= 0) continue;
            // el último tramo de la tubería larga: recto, de frente al centro de la pared del tanque, y allí su brida
            if (u <= WALL_U && u >= -OIL && Math.abs(v - Landmarks.PLANT_V) <= 2 && longPipe()) { // fuera del recinto la dibuja la propia tubería
                inlet(w, s, x, z, u, v - Landmarks.PLANT_V);
                continue;
            }
            boolean pipe = PIPE.contains(key(u, v)), big = !pipe && u == BIG && v >= 72 && v <= TV + TR; // donde se cruzan manda la de Create
            if (!pipe && !big) continue;
            if (big) {
                w.set(x, s.g + H, z, v % 8 == 0 ? "create:copper_casing|cut_copper" : "waxed_weathered_copper");
                if (v % 8 == 0) for (int y = s.g + 1; y < s.g + H; y++) w.set(x, y, z, "polished_deepslate_wall");
                continue;
            }
            boolean n = joins(u, v - 1), so = joins(u, v + 1), e = joins(u + 1, v), o = joins(u - 1, v);
            w.set(x, s.g + H, z, pipe(s, n, so, e, o));
            // apoyos cada ocho, hasta la calle de la refinería
            if (v <= BEND && ((u == A || u == B2) ? v % 8 == 0 : v == HEADER && Math.floorMod(u, 8) == 0 || v == BEND && Math.floorMod(u, 6) == 0))
                for (int y = s.g + 1; y < s.g + H; y++) w.set(x, y, z, "polished_deepslate_wall");
        }
    }

    /** Columna del plano en que acaba la tubería larga, pegada a la pared del tanque. */
    private static final int WALL_U = RU + RefineryGen.INLET_U - 1;

    /** Una columna de ese tramo, a dv del eje. El eje va a tres bloques del suelo, como el final de la tubería (ver {@code plan.Pipeline}). */
    private static void inlet(W w, Landmarks.Spot s, int x, int z, int u, int dv) {
        String band = "create:industrial_iron_block|polished_deepslate";
        if (u == WALL_U) { // brida contra la pared: un disco de cinco con el hueco del tubo
            for (int h = -2; h <= 2; h++) {
                if (Math.abs(h) == 2 && Math.abs(dv) == 2) continue;
                w.set(x, s.g + 3 + h, z, h == 0 && dv == 0 ? "air" : Math.abs(h) == 2 || Math.abs(dv) == 2 ? "waxed_weathered_cut_copper" : band);
            }
            return;
        }
        if (Math.abs(dv) > 1) return;
        boolean flange = Math.floorMod(u, 8) == 0;
        for (int h = -1; h <= 1; h++) {
            String t = flange ? band : "waxed_weathered_cut_copper";
            if (h == 0 && dv == 0) t = "air";
            else if (!flange && h != 0 && dv != 0) { // las esquinas, redondeadas como en el resto de la tubería
                int[] a = s.world(u, Landmarks.PLANT_V + dv), b = s.world(u, Landmarks.PLANT_V);
                Direction in = Direction.fromDelta(Integer.signum(b[0] - a[0]), 0, Integer.signum(b[1] - a[1]));
                t = "waxed_weathered_cut_copper_stairs[facing=" + in.getName() + ",half=" + (h > 0 ? "bottom" : "top") + "]";
            }
            w.set(x, s.g + 3 + h, z, t);
        }
        if (dv == 0 && Math.floorMod(u, 4) == 0 && u < WALL_U - 1) w.set(x, s.g + 1, z, "polished_deepslate_wall");
    }

    private static boolean longPipe() { return Struct.REFINERY.on() && Struct.PIPELINE.on() && Blueprints.has(RefineryGen.MODEL); }

    private static boolean joins(int u, int v) { return PIPE.contains(key(u, v)) || ENDS.contains(key(u, v)); }

    /** Estado del tubo con sus uniones, dadas en el plano. */
    private static String pipe(Landmarks.Spot s, boolean n, boolean so, boolean e, boolean o) {
        Rotation r = switch (s.front) { case EAST -> Rotation.CLOCKWISE_90; case SOUTH -> Rotation.CLOCKWISE_180; case WEST -> Rotation.COUNTERCLOCKWISE_90; default -> Rotation.NONE; };
        var on = new java.util.EnumMap<Direction, Boolean>(Direction.class);
        on.put(r.rotate(Direction.NORTH), n); on.put(r.rotate(Direction.SOUTH), so); on.put(r.rotate(Direction.EAST), e); on.put(r.rotate(Direction.WEST), o);
        return "create:fluid_pipe[north=" + on.get(Direction.NORTH) + ",south=" + on.get(Direction.SOUTH) + ",east=" + on.get(Direction.EAST) + ",west=" + on.get(Direction.WEST) + ",up=false,down=false]|waxed_copper_block";
    }

    private Terminal() {}
}
