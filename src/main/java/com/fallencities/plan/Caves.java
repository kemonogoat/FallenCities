package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.util.Memo;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Galerías estrechas: las pocas cuevas de la opción {@code cuevas.pocas_cuevas} (una boca, un pasadizo largo que baja mucho y uno o dos ramales)
 * y los pasos que unen algunas minas con las cavernas de cristal. Son función pura de la semilla, el terreno, la configuración y las minas.
 */
public final class Caves {
    public static final int CELL = 512;
    private static final long SALT = 0xCA7E5L;
    private static final double STEP = 1.5;
    /** El último valor de un punto: puede romper la superficie, o hay que volver a abrirlo después de dibujar las minas. */
    public static final int MOUTH = 1, AFTER = 2, BRIDGE = 4;

    /** Una red de galerías como puntos seguidos {x, y, z, radio, marcas}, repartidos por chunk. */
    public static final class Net {
        private final Map<Long, List<float[]>> chunks = new HashMap<>();
        /** La boca. */
        public final int x, y, z;
        /** Puntos en total: la longitud es esto por 1,5. */
        public int size;
        /** Donde se asoma a una caverna, {x, y, z}: allí se cuelga una escala hasta el suelo. Null si no llega a ninguna. */
        public int[] drop;

        private Net(int x, int y, int z) { this.x = x; this.y = y; this.z = z; }

        private void add(double px, double py, double pz, double r, int flags) {
            float[] p = {(float) px, (float) py, (float) pz, (float) r, flags};
            int q = (int) Math.ceil(r) + 1;
            for (int cz = (int) Math.floor(pz - q) >> 4; cz <= (int) Math.floor(pz + q) >> 4; cz++) for (int cx = (int) Math.floor(px - q) >> 4; cx <= (int) Math.floor(px + q) >> 4; cx++)
                chunks.computeIfAbsent(Memo.key(cx, cz), k -> new ArrayList<>()).add(p);
            size++;
        }

        /** Todos los puntos, sin orden. */
        public java.util.Set<float[]> points() {
            java.util.Set<float[]> all = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            chunks.values().forEach(all::addAll);
            return all;
        }

        /** Los puntos cuya bola toca ese chunk. */
        public List<float[]> at(int cx, int cz) { return chunks.getOrDefault(Memo.key(cx, cz), List.of()); }
    }

    private final WorldPlan w;
    private final Memo<Net> cells;
    private final Memo<Net> links;

    private Caves(WorldPlan w) {
        this.w = w;
        cells = new Memo<>(k -> dig(Memo.a(k), Memo.b(k)));
        links = new Memo<>(k -> link(Memo.a(k), Memo.b(k)));
    }

    private static volatile Caves cur;

    private static Caves of(WorldPlan w) {
        Caves c = cur;
        if (c == null || c.w != w) synchronized (Caves.class) {
            c = cur;
            if (c == null || c.w != w) cur = c = new Caves(w);
        }
        return c;
    }

    /** Las cuevas cuyas galerías pueden pasar por el chunk. Vacío con la opción apagada. */
    public static List<Net> near(WorldPlan w, int cx, int cz) {
        if (!FCConfig.fewCaves()) return List.of();
        Caves c = of(w);
        int gx = Math.floorDiv(cx * 16 + 8, CELL), gz = Math.floorDiv(cz * 16 + 8, CELL);
        List<Net> l = new ArrayList<>(4);
        for (int j = gz - 2; j <= gz + 2; j++) for (int i = gx - 2; i <= gx + 2; i++) {
            Net n = c.cells.get(Memo.key(i, j));
            if (n != null && !n.at(cx, cz).isEmpty()) l.add(n);
        }
        return l;
    }

    /** La boca más cercana, mirando hasta esos anillos de celdas. */
    public static Net nearest(WorldPlan w, int x, int z, int rings) {
        if (!FCConfig.fewCaves()) return null;
        Caves c = of(w);
        Net best = null;
        double d = 1e18;
        for (int j = -rings; j <= rings; j++) for (int i = -rings; i <= rings; i++) {
            Net n = c.cells.get(Memo.key(Math.floorDiv(x, CELL) + i, Math.floorDiv(z, CELL) + j));
            if (n != null && Math.hypot(x - n.x, z - n.z) < d) { d = Math.hypot(x - n.x, z - n.z); best = n; }
        }
        return best;
    }

    /** Los pasos de las minas cercanas a su caverna que tocan el chunk: se abren después de dibujar la mina. Vacío sin cavernas. */
    public static List<Net> links(WorldPlan w, int cx, int cz) {
        if (!FCConfig.caverns() || !com.fallencities.Struct.MINESHAFT.on() || Cavern.at(w, cx * 16 + 8, cz * 16 + 8, 200) == null) return List.of();
        Caves c = of(w);
        List<Net> l = new ArrayList<>(1);
        for (Mineshafts.Mine m : w.mineshafts.near(cx * 16 + 8, cz * 16 + 8, 80)) {
            Net n = c.links.get(Memo.key(m.x, m.z));
            if (n != null && !n.at(cx, cz).isEmpty()) l.add(n);
        }
        return l;
    }

    /** Las que tienen la boca en ese cuadrado. */
    public static List<Net> in(WorldPlan w, int x0, int z0, int size) {
        List<Net> l = new ArrayList<>();
        if (!FCConfig.fewCaves()) return l;
        for (int j = Math.floorDiv(z0, CELL); j <= Math.floorDiv(z0 + size - 1, CELL); j++) for (int i = Math.floorDiv(x0, CELL); i <= Math.floorDiv(x0 + size - 1, CELL); i++) {
            Net n = of(w).cells.get(Memo.key(i, j));
            if (n != null && n.x >= x0 && n.x < x0 + size && n.z >= z0 && n.z < z0 + size) l.add(n);
        }
        return l;
    }

    /** El paso de esa mina a su caverna, o null. */
    public static Net link(WorldPlan w, Mineshafts.Mine m) { return FCConfig.caverns() ? of(w).links.get(Memo.key(m.x, m.z)) : null; }

    /* ---------- excavar ---------- */

    /** Lo más alto que puede ir una galería ahí sin asomar, ni bajo el agua ni bajo una ciudad. */
    private double top(double x, double z) {
        double s = w.t.at(x, z);
        return w.inCity((int) x, (int) z, 30) ? s - 52 : s < w.t.sea + 1 ? s - 14 : s - 12;
    }

    private static double turn(double from, double to) {
        double d = (to - from) % (Math.PI * 2);
        return d > Math.PI ? d - Math.PI * 2 : d < -Math.PI ? d + Math.PI * 2 : d;
    }

    private Net dig(int gx, int gz) {
        Rand r = new Rand(Rand.hash(w.seed ^ SALT, gx, gz));
        if (!r.chance(.6)) return null;
        for (int k = 0; k < 24; k++) {
            int x = gx * CELL + r.i(48, CELL - 48), z = gz * CELL + r.i(48, CELL - 48);
            double yaw = r.d(0, Math.PI * 2);
            if (w.t.near(x, z) < w.t.sea + 4) continue;
            yaw = uphill(x, z, yaw);
            if (w.inCity(x, z, 90) || w.tokyoNear(x, z, 90) || w.railBlocks(x, z, 30) || w.plants.near(x, z, 60)) continue;
            boolean bad = false;
            for (int d = 12; d <= 48; d += 12) if (w.t.near((int) (x + Math.cos(yaw) * d), (int) (z + Math.sin(yaw) * d)) < w.t.sea + 3) bad = true;
            // si el terreno cae más deprisa que la galería, esta volvería a salir
            for (int d = 24; d <= 72; d += 12) if (w.t.near((int) (x + Math.cos(yaw) * d), (int) (z + Math.sin(yaw) * d)) < w.t.near(x, z) - d * .45 + 8) bad = true;
            for (Landmarks.Spot s : w.landmarks.sites(x, z, 48)) if (s.dist(x, z) < 32) bad = true;
            if (bad || w.bunkers.near(x, z) != null || !w.quarries.near(x, z, 24).isEmpty() || w.mineshafts.mouth(x, z)) continue;
            return net(r.fork(1), x, w.t.exact(x, z) + 1, z, yaw);
        }
        return null;
    }

    /** El rumbo, de ocho, por el que más sube el terreno: la boca queda en una ladera y se entra hacia dentro. */
    private double uphill(int x, int z, double yaw) {
        double best = -1e9, to = yaw;
        for (int k = 0; k < 8; k++) {
            double a = yaw + k * Math.PI / 4, up = w.t.near((int) (x + Math.cos(a) * 16), (int) (z + Math.sin(a) * 16)) + w.t.near((int) (x + Math.cos(a) * 40), (int) (z + Math.sin(a) * 40));
            if (up > best) { best = up; to = a; }
        }
        return to;
    }

    private Net net(Rand r, int ex, int ey, int ez, double yaw) {
        Net n = new Net(ex, ey, ez);
        long noise = r.next();
        List<double[]> main = new ArrayList<>(); // {x, y, z, rumbo}
        double x = ex + .5, y = ey, z = ez + .5, pitch = -.6, spin = 0, goal = r.i(-46, -20);
        int steps = (int) (r.i(520, 900) / STEP);
        for (int i = 0; i < steps; i++) {
            double arc = i * STEP;
            spin = spin * .92 + (r.d() - .5) * (arc < 40 ? .02 : .06);
            yaw += spin;
            if (Math.hypot(x - ex, z - ez) > 260) yaw += turn(yaw, Math.atan2(ez - z, ex - x)) * .06;
            double want = arc < 40 ? -.6 : Math.max(-.45, Math.min(.16, (goal - y) / 200)) + (Noise.n2(noise, arc / 30, 7) - .5) * .5;
            pitch += (want - pitch) * .12;
            x += Math.cos(yaw) * Math.cos(pitch) * STEP;
            z += Math.sin(yaw) * Math.cos(pitch) * STEP;
            y += Math.sin(pitch) * STEP;
            if (arc > 40) y = Math.min(y, Math.max(top(x, z), y - 1.3));
            y = Math.max(-50, y);
            double rad = 1.7 + Noise.n2(noise, arc / 22, 1) * .9 + (Noise.n2(noise, arc / 60, 3) > .74 ? .6 : 0);
            n.add(x, y, z, arc < 10 ? 2.8 : rad, arc < 40 ? MOUTH : 0);
            main.add(new double[]{x, y, z, yaw});
        }
        for (int k = r.i(1, 2); k > 0; k--) {
            double[] p = main.get(main.size() * r.i(30, 85) / 100);
            wander(n, r.fork(10 + k), p[0], p[1], p[2], p[3] + (r.chance(.5) ? 1 : -1) * r.d(1, 2), r.i(90, 200), p[1] - r.i(0, 24));
        }
        double[] p = main.get(main.size() * r.i(65, 99) / 100);
        Cavern c = Cavern.at(w, (int) p[0], (int) p[2], 420);
        if (c != null && r.chance(.5)) {
            double[] t = into(c, p[0], p[2], 440);
            if (t != null) seek(n, r.fork(20), p, t, c, 0);
        }
        p = main.get(main.size() * r.i(30, 75) / 100);
        if (r.chance(.45)) {
            double[] t = mineRoom(p[0], p[2], 80);
            if (t != null && Math.hypot(t[0] - p[0], t[2] - p[2]) < 320 && Math.abs(t[1] - p[1]) < 150) seek(n, r.fork(21), p, t, null, AFTER);
        }
        return n;
    }

    /** Un ramal sin rumbo. */
    private void wander(Net n, Rand r, double x, double y, double z, double yaw, double length, double goal) {
        double pitch = 0, spin = 0;
        for (double arc = 0; arc < length; arc += STEP) {
            spin = spin * .9 + (r.d() - .5) * .08;
            yaw += spin;
            pitch += (Math.max(-.4, Math.min(.2, (goal - y) / 80)) + (r.d() - .5) * .3 - pitch) * .1;
            x += Math.cos(yaw) * Math.cos(pitch) * STEP;
            z += Math.sin(yaw) * Math.cos(pitch) * STEP;
            y = Math.max(-50, Math.min(y + Math.sin(pitch) * STEP, Math.max(top(x, z), y - 1.3)));
            double left = length - arc;
            n.add(x, y, z, Math.min(1.5 + r.d() * .5, 1 + left * .1), 0);
        }
    }

    /** Un paso que va hacia {x, y, z} hasta llegar, o hasta asomarse a la caverna si se busca una. Los últimos puntos llevan la marca. */
    private void seek(Net n, Rand r, double[] from, double[] to, Cavern into, int mark) {
        double x = from[0], y = from[1], z = from[2], yaw = Math.atan2(to[2] - z, to[0] - x) + r.d(-.8, .8), pitch = 0;
        for (double arc = 0; arc < 620; arc += STEP) {
            double h = Math.hypot(to[0] - x, to[2] - z), d = Math.hypot(h, to[1] - y);
            if (d < 2.5) return;
            double step = STEP;
            if (h < 40 && Math.abs(to[1] - y) > Math.max(3, h * .7)) { // casi encima o casi debajo: en caracol, para que se pueda andar
                yaw += STEP / 12;
                pitch += ((to[1] > y ? .5 : -.5) - pitch) * .2;
            } else {
                yaw += turn(yaw, Math.atan2(to[2] - z, to[0] - x)) * (h < 40 ? .25 : .05) + (r.d() - .5) * (h < 20 ? 0 : .18);
                pitch += (Math.max(-.55, Math.min(.55, Math.atan2(to[1] - y, Math.max(3, h)))) - pitch) * .2;
                step = Math.min(STEP, Math.max(h, .3));
            }
            x += Math.cos(yaw) * step;
            z += Math.sin(yaw) * step;
            y = Math.max(-52, y + Math.max(-1, Math.min(1, Math.tan(pitch) * STEP)));
            if (into != null) y = Math.min(y, Math.max(top(x, z), y - 1.3));
            long s = into == null ? Cavern.NONE : into.natural((int) Math.floor(x), (int) Math.floor(z));
            boolean open = s != Cavern.NONE && y > Cavern.floor(s) + 1 && y < Cavern.ceil(s) + 2;
            n.add(x, y, z, 1.6 + r.d() * .5, (mark != 0 && d < 40 ? mark : 0) | (open ? BRIDGE : 0));
            if (open) { // sobre la lava sigue por una pasarela hasta que haya suelo debajo
                if (Cavern.floor(s) >= Cavern.LAVA && y < Cavern.ceil(s) - 1) {
                    n.drop = new int[]{(int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)};
                    return;
                }
            }
        }
    }

    /** Un punto del suelo de la caverna yendo desde (x, z) hacia su centro, a menos de max bloques. */
    private static double[] into(Cavern c, double x, double z, int max) {
        double a = Math.atan2(c.z - z, c.x - x), far = Math.min(max, Math.hypot(c.x - x, c.z - z));
        for (double d = 0; d <= far; d += 12) {
            double px = x + Math.cos(a) * d, pz = z + Math.sin(a) * d;
            long s = c.natural((int) px, (int) pz);
            if (s != Cavern.NONE && Cavern.floor(s) >= Cavern.LAVA && Cavern.ceil(s) - Cavern.floor(s) >= 10) return new double[]{px, Math.max(-50, Cavern.floor(s) + 3), pz};
        }
        return null;
    }

    /** {x, y, z} del suelo de la sala seca más honda de la mina más cercana, o null. */
    private double[] mineRoom(double x, double z, int m) {
        Mineshafts.Mine best = null;
        for (Mineshafts.Mine o : w.mineshafts.near((int) x, (int) z, m)) if (best == null || Math.hypot(o.x - x, o.z - z) < Math.hypot(best.x - x, best.z - z)) best = o;
        return best == null ? null : deepest(best);
    }

    private static double[] deepest(Mineshafts.Mine m) {
        Mineshafts.Room low = null;
        for (Mineshafts.Room o : m.layout().rooms) if (o.zone() != Mineshafts.Zone.FLOODED && (low == null || o.y() < low.y())) low = o; // en la inundada no se abre el suelo
        return low == null ? null : new double[]{low.x() + .5, low.y() + 2.5, low.z() + .5};
    }

    /** La mitad de las minas que quedan sobre una caverna bajan hasta ella. */
    private Net link(int mx, int mz) {
        Rand r = new Rand(Rand.hash(w.seed ^ SALT ^ 5, mx, mz));
        if (!r.chance(.5)) return null;
        for (Mineshafts.Mine m : w.mineshafts.near(mx, mz, 0)) {
            if (m.x != mx || m.z != mz) continue;
            double[] room = deepest(m);
            if (room == null) return null;
            Cavern c = Cavern.at(w, (int) room[0], (int) room[2], 120);
            double[] t = c == null ? null : into(c, room[0], room[2], 160);
            if (t == null) return null;
            Net n = new Net(mx, (int) room[1], mz);
            seek(n, r, room, t, c, 0);
            return n;
        }
        return null;
    }
}
