package com.fallencities.gen;

import com.fallencities.build.Pit;
import com.fallencities.plan.Quarry;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * La vía de otro mod que cruza una mina. Esos mods la trazan sobre el terreno de antes del cráter: al llegar se encuentran el hueco
 * y lo rellenan con un muro macizo hasta el fondo. Aquí se quita ese relleno y la vía se queda sobre caballetes de hierro. Cada
 * chunk hace solo lo suyo: lo que decide depende de la mina y de la vía cercana, así que lo de al lado siempre encaja.
 */
public final class RailPit {
    /** Hasta dónde puede llegar el relleno a los lados de la vía, medio ancho del tablero con su pretil, y cuánto baja el tablero desde la vía. */
    private static final int REACH = 16, DECK = 5, THICK = 2;
    /** Bloques entre caballetes, alto de cada tramo entre travesaños y cuánto se baja por cada bloque que se abren las patas. */
    private static final int STEP = 10, TIER = 7, SPLAY = 9;

    private static final int NONE = Integer.MIN_VALUE;

    /** Patas a un lado y a otro de la vía. ax = la vía va en X; at = coordenada a lo largo; lo y hi = primera y última vía, a lo ancho. */
    private record Bent(boolean ax, int at, int lo, int hi, int y) {}

    private final W w;
    private final Quarry q;
    private final List<int[]> rails;

    private RailPit(W w, Quarry q, List<int[]> rails) { this.w = w; this.q = q; this.rails = rails; }

    /** ¿Puede tocar el cráter ese chunk? */
    public static boolean touches(Quarry q, int cx, int cz) { return Math.hypot((cx << 4) + 8 - q.x, (cz << 4) + 8 - q.z) <= q.reach() + 12; }

    /**
     * rails = {x, y, z} de la vía ajena a dos chunks a la redonda. Quita como mucho room bloques, para no parar el servidor.
     * Devuelve cuántos ha cambiado, o -1 si queda más por quitar: entonces hay que volver a llamar.
     */
    public static int run(ServerLevel l, LevelChunk ch, Quarry q, List<int[]> rails, int room) {
        RailPit p = new RailPit(new W(l, ch), q, rails);
        TrapGen.disarm(p.w, q, rails); // antes de tocar nada: ninguna trampa bajo una vía
        int n = p.clear(room);
        return n < 0 ? -1 : n + p.bents();
    }

    /** Suelo del cráter en esa columna, o NONE fuera de él. */
    private int floor(int x, int z) {
        double r = q.rim(x, z);
        if (r >= q.R) return NONE;
        double n = q.down(r, q.turn(x, z));
        return n < 0 ? NONE : q.ground2(x, z, r, n) >> 1;
    }

    /** Lo más alto que ocupa en esa columna una caseta o una máquina de la mina, o NONE. */
    private int item(int x, int z) {
        int top = NONE;
        for (Pit.Item o : q.items()) {
            int i = x - o.x0(), k = z - o.z0();
            if (i < 0 || k < 0 || i >= o.v().sx || k >= o.v().sz) continue;
            for (int y = o.v().sy - 1; y >= 0; y--) { BlockState s = o.v().get(i, y, k); if (s != null && !s.isAir()) { top = Math.max(top, o.y0() + y); break; } }
        }
        return top;
    }

    /** Vacía lo que rellena el cráter alrededor de la vía. El tablero, de THICK bloques bajo ella, se queda. */
    private int clear(int room) {
        int n = 0;
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int f = floor(x, z);
            if (f == NONE) continue;
            double best = REACH + .01;
            int t = 0;
            for (int[] r : rails) {
                if (r[1] <= f) continue; // va por un túnel, bajo la mina
                double d = Math.hypot(r[0] - x, r[2] - z);
                if (d < best - .01 || d < best + .01 && r[1] < t) { best = d; t = r[1]; }
            }
            if (best > REACH) continue;
            // sobre el suelo hay como mucho una losa, una piedra o una mata nuestras: solo se quitan si tienen relleno encima
            int low = Math.max(f + 1, item(x, z)), top = best <= DECK ? t - THICK - 1 : t + 8; // fuera del tablero, también pretiles y postes
            boolean fill = false;
            for (int y = top; y > low; y--) if (take(x, y, z)) { fill = true; if (++n >= room) return -1; }
            if (fill && low == f + 1 && take(x, low, z)) n++;
            if (best <= 2.3 && t - THICK > low && !W.ground(w.get(x, t - THICK, z)) && !RailCross.rail(w.get(x, t - THICK, z))) w.set(x, t - THICK, z, "stone_bricks");
        }
        return n;
    }

    private boolean take(int x, int y, int z) {
        BlockState s = w.get(x, y, z);
        if (s.isAir() || s.hasBlockEntity() || RailCross.rail(s) || s.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) return false;
        w.set(x, y, z, com.fallencities.build.B.AIR);
        return true;
    }

    /* ---------- caballetes ---------- */

    private int bents() {
        Set<Bent> all = new HashSet<>();
        for (int[] r : rails) if (Math.max(Math.max(w.x0 - r[0], r[0] - w.x0 - 15), Math.max(w.z0 - r[2], r[2] - w.z0 - 15)) <= REACH + 8) {
            int f = floor(r[0], r[2]);
            if (f == NONE || r[1] - THICK - 1 <= f) continue;
            Bent b = bent(r);
            if (b != null) all.add(b);
        }
        int n = 0;
        for (Bent b : all) n += draw(b);
        return n;
    }

    /** El caballete que le toca a ese bloque de vía, o null si no cae en uno. Con varias vías juntas, uno para todas. */
    private Bent bent(int[] r) {
        double xx = 0, zz = 0;
        for (int[] o : rails) if (Math.abs(o[0] - r[0]) <= 7 && Math.abs(o[2] - r[2]) <= 7 && Math.abs(o[1] - r[1]) <= 3) { xx += (o[0] - r[0]) * (o[0] - r[0]); zz += (o[2] - r[2]) * (o[2] - r[2]); }
        boolean ax = xx >= zz;
        int u = ax ? 0 : 2, v = 2 - u, lo = r[v], hi = r[v], y = r[1];
        if (Math.floorMod(r[u], STEP) != 0) return null;
        for (boolean more = true; more; ) {
            more = false;
            for (int[] o : rails) if (o[u] == r[u] && Math.abs(o[1] - r[1]) <= 2 && (o[v] < lo && o[v] >= lo - 6 || o[v] > hi && o[v] <= hi + 6)) { lo = Math.min(lo, o[v]); hi = Math.max(hi, o[v]); y = Math.min(y, o[1]); more = true; }
            if (hi - lo > 12) return null; // no es una línea sino un haz de vías
        }
        return new Bent(ax, r[u], lo, hi, y);
    }

    private int floor(Bent b, int v) { int f = b.ax ? floor(b.at, v) : floor(v, b.at); return f == NONE ? q.g : f; }

    /** Dos patas que se abren hacia abajo, un dintel bajo el tablero y travesaños entre ellas mientras las dos sigan en el aire. */
    private int draw(Bent b) {
        int top = b.y - THICK - 1, n = 0;
        String beam = b.ax ? "create:metal_girder[axis=z,x=false,z=true]" : "create:metal_girder[axis=x,x=true,z=false]";
        boolean left = true, right = true;
        for (int k = 0; left || right; k++) {
            int y = top - k, a = b.lo - 2 - k / SPLAY, c = b.hi + 2 + k / SPLAY;
            left = left && y > floor(b, a);
            right = right && y > floor(b, c);
            if (left) n += put(b, a, y, "create:industrial_iron_block");
            if (right) n += put(b, c, y, "create:industrial_iron_block");
            if (left && right && k % TIER == 0) for (int v = a + 1; v < c; v++) if (y > floor(b, v)) n += put(b, v, y, k == 0 ? "create:industrial_iron_block" : beam);
        }
        return n;
    }

    private int put(Bent b, int v, int y, String s) {
        int x = b.ax ? b.at : v, z = b.ax ? v : b.at;
        if (!w.in(x, z) || W.ground(w.get(x, y, z)) || w.get(x, y, z).hasBlockEntity() || RailCross.rail(w.get(x, y, z))) return 0;
        w.set(x, y, z, s);
        return 1;
    }
}
