package com.fallencities.plan;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;

/**
 * Plano de unas backrooms: un único piso de salas y pasillos sin pauta, enterrado y sin ninguna salida.
 * Depende solo de la semilla del sitio. Se guarda en {@link Landmarks.Spot#cache}; lo dibuja gen/BackroomsGen.
 */
public final class Backrooms {
    /** Lado de la planta (con sus muros de fuera) y alto libre. */
    public static final int SIZE = 176, HEIGHT = 3;
    /** Roca maciza que la envuelve, para que ninguna cueva ni bolsa de agua la abra. */
    public static final int SHELL = 2;
    public static final byte FLOOR = 0, WALL = 1, LINTEL = 2;

    /** Esquina en el mundo y cota de la moqueta. */
    public final int x0, z0, y;
    public final long seed;
    private final byte[] map = new byte[SIZE * SIZE];
    private final int ax, az;

    public static Backrooms of(Landmarks.Spot s) {
        synchronized (s) {
            if (!(s.cache instanceof Backrooms)) s.cache = new Backrooms(s.x, s.z, s.seed);
            return (Backrooms) s.cache;
        }
    }

    private Backrooms(int cx, int cz, long seed) {
        this.seed = seed;
        x0 = cx - SIZE / 2; z0 = cz - SIZE / 2;
        Rand r = new Rand(seed ^ 0xBAC4L);
        y = r.i(-28, -6);
        for (int k = 0; k < SIZE; k++) map[k] = map[(SIZE - 1) * SIZE + k] = map[k * SIZE] = map[k * SIZE + SIZE - 1] = WALL;
        List<int[]> walls = new ArrayList<>(), rooms = new ArrayList<>();
        split(r, 1, 1, SIZE - 1, SIZE - 1, walls, rooms);
        // los huecos se abren al final, donde a ningún lado del tabique le haya caído otro encima
        for (int[] w : walls) openings(r, w);
        // columnas y machones sueltos, a dos pasos de las paredes para no tapar ninguna puerta
        for (int[] q : rooms) {
            int w = q[2] - q[0], d = q[3] - q[1];
            if (w < 6 || d < 6 || !r.chance(.35)) continue;
            int a = r.i(1, Math.min(4, w - 4)), b = a > 1 ? 1 : r.i(1, Math.min(4, d - 4)), px = q[0] + 2 + r.i(w - a - 3), pz = q[1] + 2 + r.i(d - b - 3);
            for (int z = pz; z < pz + b; z++) for (int x = px; x < px + a; x++) map[z * SIZE + x] = WALL;
        }
        for (int k = 0; k < 3; k++) hall(r);
        int c = SIZE / 2, fx = c, fz = c;
        search:
        for (int d = 0; d < 20; d++) for (int b = -d; b <= d; b++) for (int a = -d; a <= d; a++) if (map[(c + b) * SIZE + c + a] == FLOOR) { fx = c + a; fz = c + b; break search; }
        ax = x0 + fx; az = z0 + fz;
    }

    /**
     * Parte el rectángulo [x0, x1) x [z0, z1) con tabiques hasta que quedan cuartos: de ahí salen salas y pasillos de
     * todos los tamaños, sin cuadrícula. Apunta los tabiques {a lo largo de x, línea, desde, hasta} y los cuartos.
     */
    private void split(Rand r, int ax, int az, int bx, int bz, List<int[]> walls, List<int[]> rooms) {
        int w = bx - ax, d = bz - az;
        // zonas despejadas y zonas de cuartos apretados
        double open = Noise.n2(seed, (ax + bx) / 90., (az + bz) / 90.);
        int most = (open > .6 ? 11 : 6) + r.i(8);
        if (w <= most && d <= most || w < 8 && d < 8) { rooms.add(new int[]{ax, az, bx, bz}); return; }
        boolean alongX = d > w * 1.3 || w <= d * 1.3 && r.chance(.5); // el tabique corre a lo largo de x: parte el fondo
        int from = alongX ? az : ax, to = alongX ? bz : bx;
        if (to - from < 8) { alongX = !alongX; from = alongX ? az : ax; to = alongX ? bz : bx; }
        int line = from + 3 + r.i(to - from - 6);
        wall(walls, alongX, line, alongX ? ax : az, alongX ? bx : bz);
        // a veces el tabique es doble y deja un pasillo estrecho en medio
        int far = line;
        if (to - line > 9 && to - from > 24 && r.chance(.35)) { far = line + r.i(3, 4); wall(walls, alongX, far, alongX ? ax : az, alongX ? bx : bz); rooms.add(alongX ? new int[]{ax, line + 1, bx, far} : new int[]{line + 1, az, far, bz}); }
        split(r, ax, az, alongX ? bx : line, alongX ? line : bz, walls, rooms);
        split(r, alongX ? ax : far + 1, alongX ? far + 1 : az, bx, bz, walls, rooms);
    }

    private void wall(List<int[]> walls, boolean alongX, int line, int from, int to) {
        walls.add(new int[]{alongX ? 1 : 0, line, from, to});
        for (int k = from; k < to; k++) map[alongX ? line * SIZE + k : k * SIZE + line] = WALL;
    }

    /** Abre ese tabique: siempre una vez, y más veces cuanto más largo; puertas con dintel o tramos enteros. */
    private void openings(Rand r, int[] w) {
        boolean alongX = w[0] == 1;
        int step = alongX ? SIZE : 1;
        List<int[]> runs = new ArrayList<>();
        for (int k = w[2], start = -1; k <= w[3]; k++) {
            int i = alongX ? w[1] * SIZE + k : k * SIZE + w[1];
            boolean both = k < w[3] && map[i - step] == FLOOR && map[i + step] == FLOOR;
            if (both && start < 0) start = k;
            if (!both && start >= 0) { runs.add(new int[]{start, k}); start = -1; }
        }
        if (runs.isEmpty()) return;
        boolean open = Noise.n2(seed, w[1] / 45., (w[2] + w[3]) / 90.) > .55;
        for (int q = 0, n = 1 + (w[3] - w[2]) / (open ? 10 : 22); q < n; q++) {
            int[] run = runs.get(r.i(runs.size()));
            int len = run[1] - run[0], gap = r.chance(open ? .45 : .14) ? len : Math.min(len, r.i(2, 3)), a = run[0] + r.i(len - gap + 1);
            byte kind = gap <= 3 && gap < len ? LINTEL : FLOOR;
            for (int k = a; k < a + gap; k++) map[alongX ? w[1] * SIZE + k : k * SIZE + w[1]] = kind;
        }
    }

    /** Una nave diáfana, con pilares en fila. */
    private void hall(Rand r) {
        int w = r.i(14, 30), d = r.i(14, 30), ax = r.i(2, SIZE - 3 - w), az = r.i(2, SIZE - 3 - d), gap = r.i(4, 6);
        for (int z = az; z < az + d; z++) for (int x = ax; x < ax + w; x++) map[z * SIZE + x] = FLOOR;
        for (int z = az + 3; z < az + d - 2; z += gap) for (int x = ax + 3; x < ax + w - 2; x += gap) map[z * SIZE + x] = WALL;
    }

    /** Qué hay en esa columna, en bloques desde la esquina. */
    public byte at(int x, int z) { return map[z * SIZE + x]; }

    /** Un sitio libre cerca del centro, sobre la moqueta. */
    public BlockPos arrival() { return new BlockPos(ax, y + 1, az); }
}
