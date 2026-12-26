package com.fallencities.gen;

import com.fallencities.Blueprints;
import com.fallencities.Rotors;
import com.fallencities.build.*;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.Terrain;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.block.Blocks;

/** Parque eólico: aerogeneradores sobre el terreno tal como es, cada uno en su zapata, con caminos entre ellos y una subestación al fondo. */
final class WindfarmGen {
    static final String OLD = "windmill_vanilla";
    /** Altura del eje de sus velas en el modelo. */
    private static final int HUB = 55;
    /** Radio llano de cada zapata y ancho del camino. */
    private static final int PAD = 8;

    /** Aerogenerador: sitio en el plano y en el mundo, cota y medidas. old = el molino antiguo del modelo. */
    private record Mill(int u, int v, int x, int z, int g, int h, int len, double turn, Turbine.State st, boolean old, long seed) {}

    /** Resto tendido en el suelo, de un punto a otro del plano: torre o pala. */
    private record Down(double ax, double az, double bx, double bz, double ay, double by, boolean tower, int len, long seed) {}

    private static final class Farm {
        final List<Mill> mills = new ArrayList<>();
        final List<Down> down = new ArrayList<>();
        /** Tramos de camino {u0, v0, u1, v1}. */
        final List<int[]> ways = new ArrayList<>();
        int su, sv, sg;
        Vox station, cabin;
        final java.util.Map<Mill, java.lang.ref.SoftReference<Vox>> vox = new java.util.HashMap<>();

        synchronized Vox vox(Mill m, Landmarks.Spot s) {
            var r = vox.get(m);
            Vox v = r == null ? null : r.get();
            if (v == null) vox.put(m, new java.lang.ref.SoftReference<>(v = Turbine.make(m.seed, m.st, m.h, m.len, m.turn, s.theme).facing(s.front)));
            return v;
        }
    }

    private static int ground(Landmarks.Spot s, Terrain t, int u, int v) { int[] a = s.world(u, v); return Math.max(t.sea + 1, (int) Math.round(t.at(a[0], a[1]))); }

    private static Farm plan(Landmarks.Spot s, Terrain t) {
        Farm f = new Farm();
        Rand r = new Rand(s.seed ^ 0x817DL);
        int mid = s.W / 2, end = 0;
        f.su = s.W - SolarField.SUB_W - 4; f.sv = s.D - SolarField.SUB_D - 4; f.sg = ground(s, t, f.su + 17, f.sv + 12);
        // tres columnas y tres filas al tresbolillo; dentro de cada hueco, a su aire
        int[][] at = {{32, 32}, {188, 34}, {148, 62}, {68, 74}, {188, 98}, {30, 112}, {140, 122}, {78, 146}, {30, 160}};
        int gone = r.i(-1, 9), odd = Blueprints.has(OLD) ? r.pick(0, 1, 5) : -1, stump = r.i(2, 9);
        double wind = r.d(0, 120);
        for (int k = 0; k < at.length; k++) {
            int u = at[k][0] + r.i(-8, 8), v = at[k][1] + r.i(-7, 7);
            long seed = r.next();
            int h = r.i(46, 60), len = r.i(20, 26);
            double q = r.d(), turn = wind + r.d(0, 120);
            if (k == gone && k != odd) continue;
            Turbine.State st = k == stump ? Turbine.State.STUMP : q < .8 ? Turbine.State.WHOLE : q < .93 ? Turbine.State.TORN : Turbine.State.BURNT;
            int[] a = s.world(u, v);
            Mill m = new Mill(u, v, a[0], a[1], ground(s, t, u, v), h, len, turn, st, k == odd, seed);
            f.mills.add(m);
            f.ways.add(new int[]{mid, v, u, v}); // ramal hasta la zapata
            end = Math.max(end, v);
            if (m.old || st == Turbine.State.WHOLE) continue;
            // la torre partida cae hacia el centro del parque; las palas, a los pies
            double dir = r.d(0, Math.PI * 2);
            for (int n = 0; n < (st == Turbine.State.TORN ? 1 : 2); n++) { double b = dir + n * 2.2, d = r.d(11, 16); f.down.add(down(t, m, b + .9, d, b + r.d(-.4, .4), len - 2, false, r.next())); }
            if (st == Turbine.State.STUMP) f.down.add(down(t, m, dir + 4, 7, dir + 4, 34, true, r.next()));
        }
        f.ways.add(new int[]{mid, -1, mid, Math.max(end, f.sv - 7)});
        f.ways.add(new int[]{mid, f.sv - 7, f.su + 17, f.sv - 7});
        f.ways.add(new int[]{f.su + 17, f.sv - 7, f.su + 17, f.sv});
        f.station = SolarField.substation(s.seed ^ 2, s.theme).facing(s.front);
        f.cabin = SolarField.cabin(s.seed ^ 3, true).facing(s.front);
        return f;
    }

    /** from = ángulo y distancia al pie de la torre; to = hacia dónde se tiende. */
    private static Down down(Terrain t, Mill m, double from, double dist, double to, int len, boolean tower, long seed) {
        double ax = m.x + Math.cos(from) * dist, az = m.z + Math.sin(from) * dist, bx = ax + Math.cos(to) * len, bz = az + Math.sin(to) * len;
        return new Down(ax, az, bx, bz, t.at(ax, az), t.at(bx, bz), tower, len, seed);
    }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        if (s.dist(w.x0 + 8, w.z0 + 8) > 44) return;
        Farm f;
        synchronized (s) { if (!(s.cache instanceof Farm)) s.cache = plan(s, p.t); f = (Farm) s.cache; }
        int sea = p.t.sea;
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int[] a = s.local(x, z);
            way(w, s, l, f, p.t, x, z, a[0], a[1]);
        }
        int[] c = s.world(f.su, f.sv), d = s.world(f.su + SolarField.SUB_W - 1, f.sv + SolarField.SUB_D - 1);
        pad(w, l, s, Math.min(c[0], d[0]), Math.min(c[1], d[1]), Math.max(c[0], d[0]), Math.max(c[1], d[1]), f.sg, sea);
        LandmarkGen.blit(w, f.station, Math.min(c[0], d[0]), f.sg, Math.min(c[1], d[1]));
        for (Mill m : f.mills) {
            int reach = m.old ? 17 : m.len + 4;
            if (m.x + reach < w.x0 || m.x - reach > w.x0 + 15 || m.z + reach < w.z0 || m.z - reach > w.z0 + 15) continue;
            pad(w, l, s, m.x - PAD, m.z - PAD, m.x + PAD, m.z + PAD, m.g, sea);
            if (m.old) { old(w, s, m); continue; }
            Vox v = f.vox(m, s);
            int[] o = corner(s, m, v);
            LandmarkGen.blit(w, v, o[0], m.g, o[1]);
        }
        for (Down q : f.down) lying(w, l, q);
        int[] e = s.world(s.W / 2 + 6, 6), g = s.world(s.W / 2 + 6 + SolarField.INV_W - 1, 6 + SolarField.INV_D - 1);
        int cg = ground(s, p.t, s.W / 2 + 10, 8);
        pad(w, l, s, Math.min(e[0], g[0]), Math.min(e[1], g[1]), Math.max(e[0], g[0]), Math.max(e[1], g[1]), cg, sea);
        LandmarkGen.blit(w, f.cabin, Math.min(e[0], g[0]), cg, Math.min(e[1], g[1]));
    }

    /** Esquina noroeste del volumen ya girado para que el eje de la torre caiga en su sitio. */
    private static int[] corner(Landmarks.Spot s, Mill m, Vox v) {
        int a = Turbine.X, b = Turbine.Z;
        return switch (s.front) { case EAST -> new int[]{m.x - (v.sx - 1 - b), m.z - a}; case SOUTH -> new int[]{m.x - (v.sx - 1 - a), m.z - (v.sz - 1 - b)}; case WEST -> new int[]{m.x - b, m.z - (v.sz - 1 - a)}; default -> new int[]{m.x - a, m.z - b}; };
    }

    /** El molino de velas, con la puerta hacia el camino. */
    private static void old(W w, Landmarks.Spot s, Mill m) {
        Blueprints.Print p = Blueprints.get(OLD);
        if (p == null) return;
        Blueprints.View v = p.view(s.front.getOpposite());
        int ox = m.x - v.sx / 2, oz = m.z - v.sz / 2;
        for (int x = Math.max(w.x0, m.x - PAD); x <= Math.min(w.x0 + 15, m.x + PAD); x++) for (int z = Math.max(w.z0, m.z - PAD); z <= Math.min(w.z0 + 15, m.z + PAD); z++) if (Math.hypot(x - m.x, z - m.z) < PAD) w.set(x, m.g, z, B.mix("cobblestone*3,gravel*2,andesite,mossy_cobblestone").at(s.seed, x, 0, z));
        Prints.each(w, v, ox, m.g + 1, oz, (x, y, z, b, t) -> {
            if (B.key(b).endsWith("sail")) { // cada vela, rota por la punta
                int c = v.sx > v.sz ? x - m.x : z - m.z, h = y - m.g - 1 - HUB, arm = Math.abs(c) > Math.abs(h) ? c > 0 ? 0 : 1 : h > 0 ? 2 : 3;
                double cut = 5 + 14 * Rand.at(m.seed ^ 2, arm, 0);
                if (Math.max(Math.abs(c), Math.abs(h)) > cut) return;
                if (Rand.at(m.seed ^ 3, x, y, z) < .06) b = Rotors.torn(b); // el bastidor sigue, y une lo que queda
            } else if (B.key(b).equals("windmill_bearing")) t = Rotors.tag(t, 21, 2, 1);
            if (b.is(Blocks.SMOOTH_QUARTZ) && Noise.n3(m.seed ^ 1, x * .5, y * .1, z * .5) > .7) b = B.mix("calcite*2,diorite,white_concrete").at(m.seed, x, y, z);
            w.set(x, y, z, b, t);
        });
    }

    /** Explanada con taludes, sin quitar nada más. */
    private static void pad(W w, Outskirts.Land l, Landmarks.Spot s, int x0, int z0, int x1, int z1, int g, int sea) {
        for (int z = Math.max(w.z0, z0 - 12); z < Math.min(w.z0 + 16, z1 + 13); z++) for (int x = Math.max(w.x0, x0 - 12); x < Math.min(w.x0 + 16, x1 + 13); x++) {
            double d = Math.hypot(Math.max(0, Math.max(x0 - x, x - x1)), Math.max(0, Math.max(z0 - z, z - z1)));
            if (d > 12) continue;
            int e = (int) (d * .8 + Rand.at(s.seed, x, z) * .8), t = l.top(x, z);
            MastGen.level(w, l, x, z, d == 0 ? g : Math.max(g - e, Math.min(g + e, t)), d < 1, sea);
        }
    }

    /** Camino de grava que sube y baja con el terreno. */
    private static void way(W w, Landmarks.Spot s, Outskirts.Land l, Farm f, Terrain t, int x, int z, int u, int v) {
        double best = 9;
        for (int[] q : f.ways) {
            double dx = q[2] - q[0], dz = q[3] - q[1], n = dx * dx + dz * dz, k = n == 0 ? 0 : Math.max(0, Math.min(1, ((u - q[0]) * dx + (v - q[1]) * dz) / n));
            best = Math.min(best, Math.hypot(u - q[0] - k * dx, v - q[1] - k * dz));
        }
        if (best > 7 || v < -1) return;
        double go = Math.max(0, Math.min(1, (v - 4) / 24.)), want = s.g + (Math.max(t.sea + 1, t.at(x, z)) - s.g) * go;
        int top = l.top(x, z), y = (int) Math.round(want), e = (int) Math.max(0, (best - 2.6) * 1.1);
        if (best > 2.6) { int q = Math.max(y - e, Math.min(y + e, top)); if (q != top) MastGen.level(w, l, x, z, q, false, t.sea); return; }
        MastGen.level(w, l, x, z, y, true, t.sea);
        double c = Noise.fbm(s.seed ^ 5, x * .2, z * .2);
        if (c < .7) w.set(x, y, z, B.mix("gravel*5,coarse_dirt*2,andesite").at(s.seed, x, 0, z));
    }

    /** Torre o pala tendida entre dos puntos, medio hundida. */
    private static void lying(W w, Outskirts.Land l, Down q) {
        double dx = q.bx - q.ax, dz = q.bz - q.az, n = Math.hypot(dx, dz);
        if (Math.max(q.ax, q.bx) + 5 < w.x0 || Math.min(q.ax, q.bx) - 5 > w.x0 + 16 || Math.max(q.az, q.bz) + 5 < w.z0 || Math.min(q.az, q.bz) - 5 > w.z0 + 16) return;
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            double u = ((x - q.ax) * dx + (z - q.az) * dz) / n, c = ((x - q.ax) * dz - (z - q.az) * dx) / n;
            if (u < 0 || u > q.len) continue;
            if (!q.tower) {
                double[] e = Turbine.edge(u / q.len);
                if (c < e[0] || c > e[1] || Noise.n2(q.seed, u * .35, c * .2) > .8) continue;
                w.set(x, l.top(x, z) + 1, z, B.mix("white_concrete*7,calcite,light_gray_concrete").at(q.seed, x, 0, z));
                continue;
            }
            double rad = 2.7 - u / q.len * .5, mid = q.ay + (q.by - q.ay) * u / n + 1.6;
            if (Math.abs(c) > rad || Noise.n2(q.seed, u * .22, c * .22) > .78) continue;
            for (int y = (int) (mid - rad); y <= mid + rad; y++) {
                double d = Math.hypot(c, y - mid);
                if (d > rad || y <= l.top(x, z)) continue;
                w.set(x, y, z, d > rad - 1.15 ? B.mix("white_concrete*8,calcite,light_gray_concrete,granite").at(q.seed, x, y, z) : B.AIR);
            }
        }
    }

    private WindfarmGen() {}
}
