package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.SeaBase;
import com.fallencities.FCConfig;
import com.fallencities.Vehicles;
import com.fallencities.build.SeaPods;
import com.fallencities.build.SeaPodsBerth;
import com.fallencities.build.SeaPodsPit;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.Prop;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Base submarina: la principal en el centro, los módulos alrededor, los túneles de cristal, los pilares hasta el fondo y el acceso desde la superficie. */
final class SeaBaseGen {
    /** Lado del plano y esquina de la base principal en él: su centro cae en (80, 80). */
    static final int SIZE = 160;
    static final int[] MAIN = {40, 48};
    /** Hasta dónde se rebaja el fondo alrededor del recinto. */
    private static final int REACH = 46;

    /* ---------- plano ---------- */

    record Pod(SeaPods.Kind kind, int u, int v, boolean[] ports, long seed) {}

    /** Estado de la base: 0 = entera, 1 = dañada, 2 = en ruinas. */
    static final int WHOLE = 0, HURT = 1, RUIN = 2;

    /** Túnel entre dos módulos (-1 = la principal): vértices de su eje, desde la primera celda fuera de uno hasta la última antes del otro. */
    record Way(int a, int b, int[][] p) {
        boolean straight() { return p.length == 2; }

        /** Largo del último tramo, el único que ningún otro túnel comparte. */
        int span() { int[] a = p[p.length - 2], b = p[p.length - 1]; return Math.abs(b[0] - a[0]) + Math.abs(b[1] - a[1]); }

        int len() { return Math.abs(p[1][0] - p[0][0]) + Math.abs(p[1][1] - p[0][1]) + 1; }
    }

    /** Dársena: esquina, si mira al este en vez de al oeste, y fila de su boca. */
    record Quay(int u, int v, boolean east, int door) {
        /** Esquina del hueco para el submarino. */
        int bayU() { return east ? u + SeaPodsBerth.W - SeaPodsBerth.BAY - SeaPodsBerth.ROOM : u + SeaPodsBerth.BAY; }

        int bayV() { return v + SeaPodsBerth.BAY; }
    }

    record Gear(SeaPodsPit.Kind kind, int u, int v, int y, long seed) {}

    static final short NONE = 999;

    /** Marcas de cada celda del plano por la que pasa un túnel. */
    static final int IN = 1, WALL = 2, RIB = 4, LAMP = 8, WET = 16, GATE = 32, GONE = 64;

    static final class Plan {
        final List<Pod> pods = new ArrayList<>();
        final List<Way> ways = new ArrayList<>();
        /** Túnel roto e inundado entre dos compuertas, o null; siempre hay otro camino. */
        Way broken;
        final int state;
        /** Módulos reventados, y túneles partidos en dos. */
        boolean[] wreck;
        final java.util.Set<Way> cuts = new java.util.HashSet<>();
        /** Pilares de los túneles: centro. */
        final List<int[]> props = new ArrayList<>();
        /** Lo que necesita agua debajo: {u0, v0, u1, v1, cota máxima del fondo respecto a g}. */
        final List<int[]> dig = new ArrayList<>();
        final byte[] cell = new byte[SIZE * SIZE];
        /** Foso de la excavación: cota del fondo respecto a g en cada celda; NONE = fuera de él. */
        final short[] pit = new short[SIZE * SIZE];
        /** En una esquina siempre queda sitio para ella. En los túneles cuenta como un módulo más, el último. */
        final Quay quay;
        /** Restos de la obra, posados en el foso. */
        final List<Gear> gear = new ArrayList<>();

        /**
         * Ocho sitios: 0 a 3, un módulo delante de cada boca (norte, este, sur y oeste); 4 a 7, las esquinas (noroeste, noreste, sureste y suroeste).
         * Donde falta el de delante, el túnel de esa boca gira hacia las esquinas de ese lado, así que nunca queda una boca al aire.
         */
        Plan(long seed) {
            Rand r = new Rand(seed).fork(11);
            state = SeaBase.state(seed);
            boolean[] on = new boolean[8];
            List<Integer> ok = new ArrayList<>();
            int many = r.pick(5, 6, 6, 7);
            for (int m = 0; m < 256; m++) if (Integer.bitCount(m) == many && fits(m)) ok.add(m);
            int mask = r.pick(ok), S = SeaPods.S, far = SIZE - S;
            int[] u = new int[8], v = new int[8], id = new int[8];
            for (int k = 0, n = 0; k < 8; k++) { on[k] = (mask >> k & 1) != 0; id[k] = on[k] ? n++ : -1; }
            u[0] = 65 + shift(r); v[0] = r.i(0, 6); u[1] = far - r.i(0, 3); v[1] = 65; u[2] = 65 + shift(r); v[2] = far - r.i(0, 6); u[3] = r.i(0, 3); v[3] = 65;
            for (int k = 4; k < 8; k++) { // las esquinas se alinean con sus vecinos: los túneles entre ellos salen rectos
                int row = row(k), col = col(k), a = r.i(0, 7), b = r.i(0, 6);
                v[k] = on[row] ? v[row] : row == 0 ? a : far - a;
                u[k] = on[col] ? u[col] : col == 3 ? b : far - b;
            }
            boolean[][] port = new boolean[8][4];
            int[][] mouth = {{80, MAIN[1] - 1}, {MAIN[0] + SeaBase.W, 80}, {80, MAIN[1] + SeaBase.D}, {MAIN[0] - 1, 80}};
            for (int k = 0; k < 4; k++) if (on[k]) {
                int back = k + 2 & 3; int[] e = door(u[k], v[k], back), m = mouth[k];
                port[k][back] = true;
                if (k % 2 == 1 || e[0] == m[0]) way(-1, id[k], m, e);
                else { int c = (m[1] + e[1]) / 2; way(-1, id[k], m, new int[]{m[0], c}, new int[]{e[0], c}, e); }
            }
            for (int k = 4; k < 8; k++) if (on[k]) {
                int row = row(k), col = col(k);
                boolean both = on[row] && on[col], first = r.chance(.5), more = r.chance(.55);
                for (int q = 0; q < 2; q++) { // hacia el vecino de su fila y hacia el de su columna: con uno basta, el segundo cierra un anillo
                    int o = q == 0 ? row : col, mine = q == 0 ? (col == 3 ? 1 : 3) : row == 0 ? 2 : 0;
                    if (on[o] && !more && !(both && (q == 0) == first)) continue;
                    port[k][mine] = true;
                    int[] e = door(u[k], v[k], mine), m = mouth[o];
                    if (on[o]) { int his = mine + 2 & 3; port[o][his] = true; way(id[o], id[k], door(u[o], v[o], his), e); }
                    else way(-1, id[k], m, q == 0 ? new int[]{m[0], e[1]} : new int[]{e[0], m[1]}, e);
                }
            }
            List<Integer> spare = new ArrayList<>();
            for (int k = 4; k < 8; k++) if (!on[k]) spare.add(k);
            Rand t0 = new Rand(seed).fork(27);
            int q0 = t0.pick(spare), ro = row(q0); boolean east = col(q0) == 1;
            int dv = 15 + (on[ro] ? v[ro] : ro == 0 ? t0.i(0, 7) : far - t0.i(0, 7));
            quay = new Quay(east ? SIZE - SeaPodsBerth.W : 0, ro == 0 ? 0 : SIZE - SeaPodsBerth.D, east, dv);
            int[] qe = {east ? quay.u - 1 : SeaPodsBerth.W, dv};
            if (on[ro]) { port[ro][east ? 1 : 3] = true; way(id[ro], many, door(u[ro], v[ro], east ? 1 : 3), qe); } else way(-1, many, mouth[ro], new int[]{80, dv}, qe);
            SeaPods.Kind[] all = SeaPods.Kind.values(); // sin repetir; el invernadero y el hangar, siempre
            for (int i = all.length - 1; i > 0; i--) { int j = r.i(i + 1); var t = all[i]; all[i] = all[j]; all[j] = t; }
            int n = many;
            for (int i = n; i < all.length; i++) if (must(all[i])) for (int j = 0; j < n; j++) if (!must(all[j])) { var t = all[i]; all[i] = all[j]; all[j] = t; break; }
            for (int k = 0, i = 0; k < 8; k++) if (on[k]) pods.add(new Pod(all[i++], u[k], v[k], port[k], r.next()));
            List<Way> can = new ArrayList<>();
            for (Way w : ways) if (w.a >= 0 && w.straight() && w.len() >= 18 && linked(w)) can.add(w);
            if (!can.isEmpty() && r.chance(.7)) broken = r.pick(can);
            wreck = new boolean[pods.size()];
            if (state != WHOLE) ruin(new Rand(seed).fork(25));
            for (Way w : ways) paint(w);
            excavate(seed);
            dig.add(new int[]{MAIN[0], MAIN[1], MAIN[0] + SeaBase.W - 1, MAIN[1] + SeaBase.D - 1, -9});
            dig.add(new int[]{MAIN[0] + 24, MAIN[1] + 10, MAIN[0] + 50, MAIN[1] + 32, -11}); // bajo el módulo colgado, para salir buceando por su piscina
            dig.add(new int[]{quay.u, quay.v, quay.u + SeaPodsBerth.W - 1, quay.v + SeaPodsBerth.D - 1, -11});
            for (Pod p : pods) dig.add(new int[]{p.u, p.v, p.u + S - 1, p.v + S - 1, SeaPods.BELLY - 6});
        }

        /** Foso irregular bajo la principal: paredes en bancales de unos 4 de alto y fondo de 12 a 20 bajo el lecho. Bajo cada pilar y cada máquina queda llano. */
        private void excavate(long seed) {
            long q = new Rand(seed).fork(26).next();
            for (int v = 0; v < SIZE; v++) for (int u = 0; u < SIZE; u++) {
                double far = Math.sqrt((u - 80) * (u - 80) + (v - 80) * (v - 80));
                if (far > 73) { pit[v * SIZE + u] = NONE; continue; }
                double d = 53 + (Noise.fbm(q, u / 21., v / 21.) - .5) * 34 + (Noise.n2(q + 1, u / 4., v / 4.) - .5) * 5 - far;
                if (d <= 0) { pit[v * SIZE + u] = NONE; continue; }
                int deep = 13 + (int) (Noise.n2(q + 2, u / 17., v / 17.) * 7), step = 3 + (int) (Noise.n2(q + 3, u / 11., v / 11.) * 3);
                pit[v * SIZE + u] = (short) (-9 - Math.min(deep, step * (1 + (int) (d / 3.6))) + (Noise.n2(q + 4, u / 2.6, v / 2.6) > .72 ? 1 : 0));
            }
            for (int[] a : SeaBase.LEGS) level(MAIN[0] + a[0], MAIN[1] + a[1], a[2], a[2], 1);
            for (Pod p : pods) for (int[] a : SeaPods.LEGS) level(p.u + a[0], p.v + a[1], a[2], a[2], 2);
            for (int[] a : props) level(a[0] - 1, a[1] - 1, 3, 3, 2);
            Rand r = new Rand(q);
            // el pasillo central, sin pilares, y los costados
            int[][] at = {{74, 84 + r.i(0, 4)}, {72, 62 + r.i(0, 4)}, {74 + r.i(0, 4), 74}, {73 + r.i(0, 4), 103 + r.i(0, 3)}, {53, 70}, {94, 97}};
            SeaPodsPit.Kind[] k = {SeaPodsPit.Kind.DRILL, SeaPodsPit.Kind.CRANE, SeaPodsPit.Kind.SCAFFOLD, SeaPodsPit.Kind.BEAMS, SeaPodsPit.Kind.BEAMS, SeaPodsPit.Kind.SCAFFOLD};
            for (int i = 0; i < k.length; i++) if (clear(at[i][0], at[i][1], k[i].w, k[i].d)) gear.add(new Gear(k[i], at[i][0], at[i][1], level(at[i][0], at[i][1], k[i].w, k[i].d, 0) + 1, r.next()));
        }

        private boolean clear(int u, int v, int w, int d) {
            for (int[] a : SeaBase.LEGS) if (u <= MAIN[0] + a[0] + a[2] && MAIN[0] + a[0] <= u + w && v <= MAIN[1] + a[1] + a[2] && MAIN[1] + a[1] <= v + d) return false;
            for (Gear g : gear) if (u < g.u + g.kind.w && g.u < u + w && v < g.v + g.kind.d && g.v < v + d) return false;
            for (int b = v; b < v + d; b++) for (int a = u; a < u + w; a++) if (pit(a, b) == NONE) return false;
            return true;
        }

        /** Deja llano un rectángulo y el borde que se pida, a la cota de su centro, y la devuelve. */
        private int level(int u, int v, int w, int d, int rim) {
            short y = pit(u + w / 2, v + d / 2);
            for (int b = v - rim; b < v + d + rim; b++) for (int a = u - rim; a < u + w + rim; a++) if (a >= 0 && b >= 0 && a < SIZE && b < SIZE) pit[b * SIZE + a] = y;
            return y;
        }

        short pit(int u, int v) { return u < 0 || v < 0 || u >= SIZE || v >= SIZE ? NONE : pit[v * SIZE + u]; }

        /** La más baja de las cuatro celdas de al lado: hasta ahí queda a la vista la pared del foso. */
        int low(int u, int v) { return Math.min(Math.min(pit(u - 1, v), pit(u + 1, v)), Math.min(pit(u, v - 1), pit(u, v + 1))); }

        private static int row(int k) { return k < 6 ? 0 : 2; }

        private static int col(int k) { return k == 4 || k == 7 ? 3 : 1; }

        private static boolean must(SeaPods.Kind k) { return k == SeaPods.Kind.GREENHOUSE || k == SeaPods.Kind.DOCK; }

        private static int shift(Rand r) { int n = r.i(9, 17); return r.pick(0, 0, n, -n); }

        /** Una esquina se queda libre para la dársena, y toda boca de la principal necesita un módulo delante o en una de sus esquinas. */
        private static boolean fits(int m) {
            if (m >> 4 == 15) return false;
            int[][] near = {{4, 5}, {5, 6}, {6, 7}, {7, 4}};
            for (int k = 0; k < 4; k++) if ((m >> k & 1) == 0 && (m >> near[k][0] & 1) == 0 && (m >> near[k][1] & 1) == 0) return false;
            return true;
        }

        /** Primera celda fuera de la boca de un módulo. */
        private static int[] door(int u, int v, int side) { int S = SeaPods.S; return side == 0 ? new int[]{u + 15, v - 1} : side == 1 ? new int[]{u + S, v + 15} : side == 2 ? new int[]{u + 15, v + S} : new int[]{u - 1, v + 15}; }

        private void way(int a, int b, int[]... p) { ways.add(new Way(a, b, p)); }

        /** ¿Se llega a todos los módulos sin pasar por ese túnel? */
        boolean linked(Way cut) {
            boolean[] ok = new boolean[pods.size() + 2];
            ok[0] = true;
            for (int k = 0; k <= ok.length; k++) for (Way w : ways) if (w != cut && ok[w.a + 1] != ok[w.b + 1]) ok[w.a + 1] = ok[w.b + 1] = true;
            for (boolean b : ok) if (!b) return false;
            return true;
        }

        /** Rompe módulos y túneles sin dejar aislado nada de lo que sigue seco: dos módulos en la dañada; en ruinas, todos menos dos. */
        private void ruin(Rand r) {
            broken = null;
            int left = state == HURT ? pods.size() - 2 : 2;
            List<Integer> l = new ArrayList<>(); for (int i = 0; i < pods.size(); i++) l.add(i);
            for (int pass = 0, alive = pods.size(); pass < 6 && alive > left; pass++) for (int k = l.size() - 1; k >= 0 && alive > left; k--) {
                int i = l.remove(r.i(l.size()));
                wreck[i] = true;
                if (whole()) alive--; else { wreck[i] = false; l.add(0, i); }
            }
            List<Way> c = new ArrayList<>(ways);
            for (int n = state == HURT ? r.i(1, 2) : 4; n > 0 && !c.isEmpty(); ) {
                Way w = c.remove(r.i(c.size()));
                if (w.span() < 16) continue;
                cuts.add(w);
                if (whole()) n--; else cuts.remove(w);
            }
        }

        /** ¿Se llega por lo seco a todo lo que no está roto? */
        boolean whole() {
            boolean[] ok = new boolean[pods.size() + 2];
            ok[0] = true;
            for (int k = 0; k < ok.length; k++) for (Way w : ways) if (!cuts.contains(w) && ok[w.a + 1] != ok[w.b + 1] && !bad(w.a) && !bad(w.b)) ok[w.a + 1] = ok[w.b + 1] = true;
            for (Way w : ways) if (!bad(w.a) && !ok[w.a + 1] || !bad(w.b) && !ok[w.b + 1]) return false;
            return true;
        }

        private boolean bad(int i) { return i >= 0 && i < wreck.length && wreck[i]; }

        private void mark(int u, int v, int m) {
            if (u < 0 || v < 0 || u >= SIZE || v >= SIZE) return;
            int i = v * SIZE + u, c = cell[i] | m;
            cell[i] = (byte) ((c & IN) != 0 ? c & ~WALL : c);
        }

        private void paint(Way w) {
            for (int k = 0; k + 1 < w.p.length; k++) {
                int[] a = w.p[k], b = w.p[k + 1];
                int du = Integer.signum(b[0] - a[0]), dv = Integer.signum(b[1] - a[1]), n = Math.abs(b[0] - a[0]) + Math.abs(b[1] - a[1]);
                int from = k > 0 ? 3 : 0, to = k + 2 < w.p.length ? n - 3 : n; // los codos llevan su propio marco
                int g0 = -1, g1 = -1;
                if (w == broken) { int half = Math.min(9, n / 2 - 4); g0 = n / 2 - half; g1 = n / 2 + half; }
                boolean cut = cuts.contains(w) && k + 2 == w.p.length;
                if (cut) { g0 = Math.max(k > 0 ? 6 : 2, n / 2 - 13); g1 = Math.min(n - 2, n / 2 + 13); }
                for (int t = 0; t <= n; t++) {
                    boolean gate = t == g0 || t == g1, wet = t > g0 && t < g1, rib = t == to || gate || t >= from && t < to - 2 && (t - from) % 6 == 0;
                    for (int i = -2; i <= 2; i++) mark(a[0] + du * t + dv * i, a[1] + dv * t + du * i, (cut && t > g0 + 2 + (i & 1) && t < g1 - 2 - (i >> 1 & 1) ? GONE : 0) | (Math.abs(i) == 2 ? WALL : IN) | (rib ? RIB : 0) | (gate ? GATE : 0) | (wet ? WET : 0) | (i == 0 && (t - from) % 6 == 3 ? LAMP : 0));
                }
                if (k > 0) {
                    for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) mark(a[0] + i, a[1] + j, Math.max(Math.abs(i), Math.abs(j)) == 2 ? WALL | (Math.abs(i) == Math.abs(j) ? RIB : 0) : i == 0 && j == 0 ? IN | LAMP : IN);
                    prop(a[0], a[1]);
                }
                int m = Math.round(n / 14f);
                for (int i = 0; i < m; i++) { int t = (int) ((i + .5) * n / m); prop(a[0] + du * t, a[1] + dv * t); }
                dig.add(new int[]{Math.min(a[0], b[0]) - 2, Math.min(a[1], b[1]) - 2, Math.max(a[0], b[0]) + 2, Math.max(a[1], b[1]) + 2, -6});
            }
        }

        /** Pilar de túnel, salvo que ya haya otro al lado (los tramos compartidos se recorren dos veces). */
        private void prop(int u, int v) { for (int[] q : props) if (Math.abs(q[0] - u) + Math.abs(q[1] - v) < 9) return; props.add(new int[]{u, v}); }

        /** Cuántos restos caen ahí, de 0 a 1: junto a los módulos reventados, bajo los túneles partidos y, en ruinas, por todas partes. */
        double litter(int u, int v) {
            double best = 99;
            for (int i = 0; i < pods.size(); i++) if (wreck[i]) best = Math.min(best, Math.max(0, Math.hypot(u - pods.get(i).u - 15, v - pods.get(i).v - 15) - 10));
            for (Way w : cuts) { int[] a = w.p[w.p.length - 2], b = w.p[w.p.length - 1]; best = Math.min(best, 3 + Math.hypot(Math.max(0, Math.max(Math.min(a[0], b[0]) - u, u - Math.max(a[0], b[0]))), Math.max(0, Math.max(Math.min(a[1], b[1]) - v, v - Math.max(a[1], b[1]))))); }
            if (state == RUIN) best = Math.min(best, 5 + Math.max(0, Math.hypot(u - 80, v - 80) - 48));
            return 1 - best / 12;
        }

        /** Lo más alto que puede quedar el fondo en esa columna, respecto a g, y lo lejos que cae de la pieza más próxima: a ras bajo cada una y en pendiente alrededor. bend = cuánto se tuerce el talud. */
        double[] floor(int u, int v, double bend) {
            double best = 999, near = 999;
            for (int[] q : dig) {
                double d = Math.max(0, Math.hypot(Math.max(0, Math.max(q[0] - u, u - q[2])), Math.max(0, Math.max(q[1] - v, v - q[3]))) - 2);
                near = Math.min(near, d);
                d = Math.max(0, d + bend * Math.min(1, d / 5));
                best = Math.min(best, q[4] + d * .4 + d * d * .013);
            }
            return new double[]{best, near};
        }
    }

    private static final java.util.Map<Landmarks.Spot, Plan> PLANS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    static Plan plan(Landmarks.Spot s) { return PLANS.computeIfAbsent(s, k -> new Plan(k.seed)); }

    private static void pieces(Pieces q, Landmarks.Spot s, Plan p) {
        q.add(MAIN[0], MAIN[1], SeaBase.W, SeaBase.D, 0, Direction.NORTH, () -> SeaBase.make(s.seed, s.theme));
        for (Pod o : p.pods) q.add(o.u, o.v, SeaPods.S, SeaPods.S, 0, Direction.NORTH, () -> SeaPods.make(o.kind, o.ports, o.seed, s.theme, p.state == WHOLE ? 0 : p.wreck[p.pods.indexOf(o)] ? p.state : -1));
        Quay k = p.quay;
        q.add(k.u, k.v, SeaPodsBerth.W, SeaPodsBerth.D, 0, k.east ? Direction.SOUTH : Direction.NORTH, () -> SeaPodsBerth.make(k.east ? SeaPodsBerth.D - 1 - (k.door - k.v) : k.door - k.v, p.state, s.seed));
        for (Gear o : p.gear) q.add(o.u, o.v, o.kind.w, o.kind.d, o.y, Direction.NORTH, () -> SeaPodsPit.make(o.kind, o.seed));
        int n = SeaPods.SHAFT;
        q.add(80 - n / 2, 80 - n / 2, n, n, 0, Direction.NORTH, () -> SeaPods.shaft(s.sea - s.g, s.seed)); // la última: atraviesa la principal
    }

    /* ---------- dibujo ---------- */

    private static final String FLOOR = "smooth_stone*5,light_gray_concrete*3,andesite", METAL = "create:industrial_iron_block|iron_block";
    private static final String GLASS = "light_blue_stained_glass*3,cyan_stained_glass,glass*2";

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        if (s.dist(w.x0 + 8, w.z0 + 8) > REACH + 12) return;
        if (s.dist(w.x0 + 8, w.z0 + 8) < 28) CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER | CityGen.UNDER | BunkerGen.DEEP); // las vetas de grava, granito y menas cambiarían la piedra del casco y de los pilares; tampoco geodas ni magma sueltos
        Plan q = plan(s);
        int[] bed = dredge(w, s, l, q);
        for (int[] o : SeaBase.LEGS) pillar(w, s, bed, MAIN[0] + o[0] + 2, MAIN[1] + o[1] + 2, o[2] - 4, 2, 4, s.g - SeaBase.G - 1, SeaBase.LEG_MIX);
        for (Pod o : q.pods) for (int[] a : SeaPods.LEGS) pillar(w, s, bed, o.u + a[0], o.v + a[1], a[2], 1, 3, s.g + SeaPods.BELLY - 1, SeaPods.LEG_MIX);
        Quay k = q.quay;
        for (int a : new int[]{0, 32}) for (int b = 0; b < 33; b += 16) pillar(w, s, bed, k.u + (k.east ? SeaPodsBerth.W - 3 - a : a), k.v + b, 3, 1, 2, s.g - SeaPodsBerth.G - 1, SeaPods.LEG_MIX);
        for (int b = -4; b < 5; b += 7) pillar(w, s, bed, k.u + (k.east ? 1 : SeaPodsBerth.W - 3), k.door + (k.east ? -b - 1 : b), 2, 1, 2, s.g - 3, SeaPods.LEG_MIX);
        for (int[] o : q.props) { pillar(w, s, bed, o[0] - 1, o[1] - 1, 3, 1, 2, s.g - 2, SeaPods.LEG_MIX); slab(w, s, o[0] - 2, o[1] - 2, 5, s.g - 2, SeaPods.LEG_MIX); }
        tunnels(w, s, q);
        if (q.state != WHOLE) debris(w, s, bed, q);
        Pieces.of(s, a -> pieces(a, s, q)).draw(w);
        Prop car = car(s, q);
        if (car != null) w.entity(car.x() + .5, s.g + SeaPodsBerth.LOW, car.z() + .5, Vehicles.marker(car));
    }

    /** El submarino de la dársena, o null si no hay ninguno que quepa: entonces se queda vacía. */
    static Prop car(Landmarks.Spot s, Plan p) {
        if (p.state == RUIN) return null;
        Rand r = new Rand(s.seed).fork(28);
        int n = SeaPodsBerth.ROOM - 1;
        Vehicles.Spec c = r.chance(Math.min(1, FCConfig.VEHICLE_RATE.get() * 12)) ? Vehicles.fit(r, Vehicles.SEA, n + 1, n + 1, SeaPodsBerth.TALL, Bays.toward(s, p.quay.east() ? Direction.EAST : Direction.WEST), false) : null; // con el morro hacia la salida
        if (c == null) return null;
        int[] a = s.world(p.quay.bayU(), p.quay.bayV()), b = s.world(p.quay.bayU() + n, p.quay.bayV() + n);
        return new Prop(c.type(), Math.min(a[0], b[0]) + (n + 1 - c.w()) / 2, Math.min(a[1], b[1]) + (n + 1 - c.d()) / 2, c.w(), c.d(), Direction.NORTH, s.g + SeaPodsBerth.LOW - 1, r.next());
    }

    /** Fondo del mar de esa columna, sin contar el hielo ni los icebergs. */
    private static int bed(W w, Outskirts.Land l, int x, int z) {
        int y = l.top(x, z);
        for (; y > w.min + 1; y--) { BlockState b = w.get(x, y, z); if (W.ground(b) && !b.is(net.minecraft.tags.BlockTags.ICE)) break; }
        return y;
    }

    /** Rebaja el fondo donde estorba, con un talud irregular de arena, grava y rocas, y deja agua: en el recinto tampoco quedan icebergs. Devuelve la cota de cada columna. */
    private static int[] dredge(W w, Landmarks.Spot s, Outskirts.Land l, Plan p) {
        int[] top = new int[256];
        BlockState water = Blocks.WATER.defaultBlockState(); B.Mix stone = B.mix("stone*4,andesite*3,tuff,mossy_cobblestone");
        for (int k = 0; k < 256; k++) {
            int x = w.x0 + (k & 15), z = w.z0 + (k >> 4), t = top[k] = bed(w, l, x, z);
            int[] c = s.local(x, z);
            double e = s.dist(x, z);
            int y = t; boolean rock = false;
            if (e <= REACH) {
                double[] f = p.floor(c[0], c[1], (Noise.fbm(s.seed ^ 61, x / 13., z / 13.) - .5) * 14);
                double rough = Noise.n2(s.seed ^ 62, x / 6., z / 6.) * 2.6 + Noise.n2(s.seed ^ 63, x / 2.3, z / 2.3) * .9, lump = Noise.n2(s.seed ^ 64, x / 4.5, z / 4.5);
                double far = Math.min(1, f[1] / 6); // junto a las piezas, el relieve solo va hacia abajo
                rock = f[1] > 2 && lump > .8;
                y = Math.min(t, s.g + (int) Math.floor(f[0] + .5 - rough * (1 - far) + (rough - 1.7) * 1.5 * far + (rock ? (lump - .8) * 14 : 0)));
            }
            int pit = p.pit(c[0], c[1]), low = p.low(c[0], c[1]);
            boolean hole = pit != NONE && s.g + pit <= y;
            if (hole) y = s.g + pit; // hacia arriba, solo rellena donde el fondo natural ya era más hondo
            else if (pit != NONE && t < s.g + pit) y = s.g + pit;
            boolean cut = pit != NONE || low != NONE && s.g + low < y;
            if (cut) {
                top[k] = y;
                for (int i = y; i >= Math.min(y, s.g + Math.min(pit, low)) - 4; i--) w.set(x, i, z, i == y && pit == NONE ? stone.at(s.seed, x, i, z) : rock(s.seed, x, i, z, i == y));
            }
            if (cut || y < t || e <= 2) for (int i = y, end = Math.max(w.min + 1, s.g - 36); i >= end; i--) { // cuevas, también las inundadas, y lava y magma naturales: al rebajar el fondo quedarían abiertos al mar, y la arena caería dentro
                BlockState b = w.get(x, i, z);
                if (b.isAir() || !b.getFluidState().isEmpty() || !cut && b.is(Blocks.MAGMA_BLOCK) || i == end && b.getBlock() instanceof net.minecraft.world.level.block.FallingBlock) w.set(x, i, z, i > 0 ? Blocks.STONE.defaultBlockState() : Blocks.DEEPSLATE.defaultBlockState());
            }
            if (y == t && e > 2) continue;
            if (y < t && !cut) {
                double soil = Noise.fbm(s.seed ^ 65, x / 9., z / 9.) + (Rand.at(s.seed ^ 66, x, z) - .5) * .12;
                BlockState own = w.get(x, t, z); top[k] = y;
                for (int i = 0; i < 3; i++) w.set(x, y - i, z, rock || soil > .68 ? stone.at(s.seed, x, y - i, z) : soil < .4 ? B.s("gravel") : soil < .54 ? B.s("sand") : own);
            }
            int hi = w.chunk.getHeight(w.chunk instanceof net.minecraft.world.level.chunk.LevelChunk ? Heightmap.Types.WORLD_SURFACE : Heightmap.Types.WORLD_SURFACE_WG, x, z);
            for (int i = y + 1; i <= Math.max(hi, s.sea - 1); i++) {
                BlockState b = w.get(x, i, z);
                if (i < s.sea ? !b.is(Blocks.WATER) || !b.getFluidState().isSource() : !b.isAir()) w.set(x, i, z, i < s.sea ? water : B.AIR);
            }
        }
        lava(w, s, p, top);
        return top;
    }

    /** Roca volcánica del foso: magma por vetas en paredes y fondo. top = cara de arriba, donde el magma necesita algo encima. */
    private static BlockState rock(long seed, int x, int y, int z, boolean top) {
        double n = Noise.n3(seed ^ 91, x / 5., y / 3.5, z / 5.), c = Rand.at(seed ^ 92, x, y, z);
        if (n > .66 && c < .75) return MAGMA;
        return B.mix(top ? "blackstone*5,basalt*3,smooth_basalt*4,deepslate*3,cobbled_deepslate*2,obsidian" : "basalt*4,blackstone*4,deepslate*4,smooth_basalt*2,cobbled_deepslate*2,obsidian*2").at(seed ^ 93, x, y, z);
    }

    private static final BlockState MAGMA = Blocks.MAGMA_BLOCK.defaultBlockState(), LAVA = Blocks.LAVA.defaultBlockState();
    private static final String HOT = "orange_stained_glass*6,red_stained_glass*2,yellow_stained_glass*2";

    /**
     * La lava va siempre detrás de cristal teñido y con roca por los demás lados: nunca toca el agua, así que ni se apaga ni corre. Solo se pone donde las seis
     * vecinas caen en este chunk y ya están escritas. El magma del fondo lleva encima algo inundado que no es agua sola, para que no nazcan columnas de burbujas.
     */
    private static void lava(W w, Landmarks.Spot s, Plan p, int[] top) {
        if (s.dist(w.x0 + 8, w.z0 + 8) > 12) return;
        B.Mix hot = B.mix(HOT), cap = B.mix("glow_lichen[down=true,waterlogged=true]*5,dead_fire_coral_fan[waterlogged=true]*2,dead_horn_coral_fan[waterlogged=true]*2,blackstone_slab[type=bottom,waterlogged=true]*2");
        for (int k = 0; k < 256; k++) {
            int x = w.x0 + (k & 15), z = w.z0 + (k >> 4), y = top[k], i = k & 15, j = k >> 4;
            int[] c = s.local(x, z);
            int pit = p.pit(c[0], c[1]), low = p.low(c[0], c[1]);
            if (pit == NONE && low == NONE) continue;
            boolean mid = i > 0 && j > 0 && i < 15 && j < 15;
            // charcos del fondo, a ras de suelo
            if (pit != NONE && low >= pit && y == s.g + pit && pit < -18 && Noise.fbm(s.seed ^ 94, x / 7., z / 7.) > .56) {
                w.set(x, y, z, hot.at(s.seed, x, y, z));
                boolean in = mid;
                for (int n : new int[]{1, -1, 16, -16}) in = in && top[k + n] >= y;
                for (int h = 1; h <= 2; h++) w.set(x, y - h, z, in ? LAVA : MAGMA);
                continue;
            }
            if (mid) for (int h = Math.max(s.g + Math.min(pit, low) - 1, y - 24); h <= y - 2; h++) { // filones de la pared
                if (Noise.n3(s.seed ^ 95, x / 4., h / 3., z / 4.) < .6) continue;
                boolean seen = false, shut = true;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    int a = c(x + d.getStepX()), b = c(z + d.getStepZ());
                    shut &= top[b << 4 | a] > h;
                    int[] o = s.local(x + d.getStepX(), z + d.getStepZ());
                    seen |= shut && open(s, p, o, h);
                }
                if (!shut || !seen) continue;
                w.set(x, h, z, LAVA);
                for (Direction d : Direction.values()) {
                    int a = x + d.getStepX(), b = h + d.getStepY(), e = z + d.getStepZ();
                    if (w.get(a, b, e).is(Blocks.LAVA)) continue;
                    if (d.getAxis().isHorizontal() && open(s, p, s.local(a, e), h)) w.set(a, b, e, hot.at(s.seed, a, b, e));
                    else if (!w.get(a, b, e).is(Blocks.MAGMA_BLOCK)) w.set(a, b, e, B.s("obsidian"));
                }
            }
            if (w.get(x, y, z).is(Blocks.MAGMA_BLOCK) && w.get(x, y + 1, z).is(Blocks.WATER)) w.set(x, y + 1, z, cap.at(s.seed, x, y, z));
        }
    }

    private static int c(int x) { return x & 15; }

    /** ¿Da al agua del foso esa celda de la pared, a esa altura? */
    private static boolean open(Landmarks.Spot s, Plan p, int[] c, int h) { int l = p.low(c[0], c[1]); return l != NONE && s.g + l < h; }

    /** Pilar cuadrado de n de lado, desde 6 bajo el fondo hasta top, con zapata que sobresale wide y sube tall. */
    private static void pillar(W w, Landmarks.Spot s, int[] bed, int u, int v, int n, int wide, int tall, int top, String mix) {
        B.Mix m = B.mix(mix);
        for (int a = -wide; a < n + wide; a++) for (int b = -wide; b < n + wide; b++) {
            int[] q = s.world(u + a, v + b);
            if (!w.in(q[0], q[1])) continue;
            boolean in = a >= 0 && b >= 0 && a < n && b < n, corner = (a == -wide || a == n + wide - 1) && (b == -wide || b == n + wide - 1);
            int t = bed[(q[1] & 15) << 4 | q[0] & 15];
            for (int y = t - 6; y <= (in ? top : Math.min(s.g - 6, t + tall - (corner ? 1 : 0))); y++) w.set(q[0], y, q[1], m.at(s.seed, q[0], y, q[1]));
        }
    }

    /** Restos por el fondo: trozos de casco, vigas y cristales alrededor de lo que se ha roto. */
    private static void debris(W w, Landmarks.Spot s, int[] bed, Plan p) {
        B.Mix hull = B.mix("light_gray_concrete*4,smooth_stone*3,cobblestone*2,create:industrial_iron_block|iron_block*2,polished_deepslate,light_blue_stained_glass,mossy_cobblestone");
        for (int k = 0; k < 256; k++) {
            int x = w.x0 + (k & 15), z = w.z0 + (k >> 4);
            int[] c = s.local(x, z);
            double much = p.litter(c[0], c[1]);
            if (much <= 0) continue;
            int beam = Math.floorMod(c[0] * 3 + c[1], 41), t = bed[k];
            double lump = Noise.n2(s.seed ^ 81, x / 3.4, z / 3.4), n = Rand.at(s.seed ^ 82, x, z);
            int tall = lump > 1 - much * .3 ? 1 + (int) ((lump - 1 + much * .3) * 9 + n) : n < much * .07 || beam == 0 && Noise.n2(s.seed ^ 83, x / 5., z / 5.) > 1 - much * .45 ? 1 : 0;
            for (int y = t + 1; y <= t + Math.min(4, tall) && w.get(x, y, z).is(Blocks.WATER); y++) w.set(x, y, z, beam == 0 ? B.s("iron_block") : hull.at(s.seed, x, y, z));
        }
    }

    private static void slab(W w, Landmarks.Spot s, int u, int v, int n, int y, String mix) {
        B.Mix m = B.mix(mix);
        for (int a = 0; a < n; a++) for (int b = 0; b < n; b++) { int[] q = s.world(u + a, v + b); w.set(q[0], y, q[1], m.at(s.seed, q[0], y, q[1])); }
    }

    /** Túneles: suelo macizo con luces, cristal entero en paredes y techo, costillas metálicas y sin arista superior. Todo son bloques enteros: el aire de dentro nunca toca el agua. */
    private static void tunnels(W w, Landmarks.Spot s, Plan p) {
        B.Mix floor = B.mix(FLOOR), under = B.mix(SeaPods.LEG_MIX), glass = B.mix(GLASS);
        BlockState metal = B.s(METAL), water = Blocks.WATER.defaultBlockState();
        int g = s.g;
        for (int k = 0; k < 256; k++) {
            int x = w.x0 + (k & 15), z = w.z0 + (k >> 4);
            int[] c = s.local(x, z);
            if (c[0] < 0 || c[1] < 0 || c[0] >= SIZE || c[1] >= SIZE) continue;
            int m = p.cell[c[1] * SIZE + c[0]];
            if (m == 0) continue;
            if ((m & GONE) != 0) continue;
            boolean in = (m & IN) != 0, rib = (m & RIB) != 0, wet = (m & WET) != 0, gate = (m & GATE) != 0;
            double hole = wet ? Noise.n2(s.seed ^ 77, x / 3., z / 3.) : 0; // por donde reventó
            w.set(x, g, z, (m & LAMP) != 0 ? B.s(!wet && Rand.at(s.seed, x, z) < .85 ? "sea_lantern" : "dark_prismarine") : rib ? B.s("polished_deepslate") : floor.at(s.seed, x, g, z));
            if (in) w.set(x, g - 1, z, under.at(s.seed, x, g - 1, z));
            for (int h = 1; h <= 4; h++) {
                BlockState b;
                if (h == 4 && !in && !rib) continue; // arista achaflanada
                if (gate && in && h < 4) b = h == 2 ? B.s("yellow_concrete") : B.s("create:industrial_iron_block|iron_block");
                else if (in && h < 4) b = wet ? water : B.AIR;
                else if (rib) b = metal;
                else b = wet && Rand.at(s.seed ^ 5, x, h, z) < hole * 1.3 - (h == 4 ? .1 : .3) ? water : glass.at(s.seed, x, h, z);
                w.set(x, g + h, z, b);
            }
        }
    }

    private SeaBaseGen() {}
}
