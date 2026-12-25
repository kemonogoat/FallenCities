package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.SeaBase;
import com.fallencities.build.SeaPods;
import com.fallencities.plan.Landmarks;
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
            dig.add(new int[]{MAIN[0], MAIN[1], MAIN[0] + SeaBase.W - 1, MAIN[1] + SeaBase.D - 1, -9});
            dig.add(new int[]{MAIN[0] + 24, MAIN[1] + 10, MAIN[0] + 50, MAIN[1] + 32, -11}); // bajo el módulo colgado, para salir buceando por su piscina
            for (Pod p : pods) dig.add(new int[]{p.u, p.v, p.u + S - 1, p.v + S - 1, SeaPods.BELLY - 6});
        }

        private static int row(int k) { return k < 6 ? 0 : 2; }

        private static int col(int k) { return k == 4 || k == 7 ? 3 : 1; }

        private static boolean must(SeaPods.Kind k) { return k == SeaPods.Kind.GREENHOUSE || k == SeaPods.Kind.DOCK; }

        private static int shift(Rand r) { int n = r.i(9, 17); return r.pick(0, 0, n, -n); }

        /** Toda boca de la principal necesita un módulo delante o en una de sus esquinas. */
        private static boolean fits(int m) {
            int[][] near = {{4, 5}, {5, 6}, {6, 7}, {7, 4}};
            for (int k = 0; k < 4; k++) if ((m >> k & 1) == 0 && (m >> near[k][0] & 1) == 0 && (m >> near[k][1] & 1) == 0) return false;
            return true;
        }

        /** Primera celda fuera de la boca de un módulo. */
        private static int[] door(int u, int v, int side) { int S = SeaPods.S; return side == 0 ? new int[]{u + 15, v - 1} : side == 1 ? new int[]{u + S, v + 15} : side == 2 ? new int[]{u + 15, v + S} : new int[]{u - 1, v + 15}; }

        private void way(int a, int b, int[]... p) { ways.add(new Way(a, b, p)); }

        /** ¿Se llega a todos los módulos sin pasar por ese túnel? */
        boolean linked(Way cut) {
            boolean[] ok = new boolean[pods.size() + 1];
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
        int n = SeaPods.SHAFT;
        q.add(80 - n / 2, 80 - n / 2, n, n, 0, Direction.NORTH, () -> SeaPods.shaft(s.sea - s.g, s.seed)); // la última: atraviesa la principal
    }

    /* ---------- dibujo ---------- */

    private static final String FLOOR = "smooth_stone*5,light_gray_concrete*3,andesite", METAL = "create:industrial_iron_block|iron_block";
    private static final String GLASS = "light_blue_stained_glass*3,cyan_stained_glass,glass*2";

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        if (s.dist(w.x0 + 8, w.z0 + 8) > REACH + 12) return;
        Plan q = plan(s);
        int[] bed = dredge(w, s, l, q);
        for (int[] o : SeaBase.LEGS) pillar(w, s, bed, MAIN[0] + o[0], MAIN[1] + o[1], o[2], 1, 1, s.g - SeaBase.G - 1, SeaBase.LEG_MIX);
        for (Pod o : q.pods) for (int[] a : SeaPods.LEGS) pillar(w, s, bed, o.u + a[0], o.v + a[1], a[2], 1, 3, s.g + SeaPods.BELLY - 1, SeaPods.LEG_MIX);
        for (int[] o : q.props) { pillar(w, s, bed, o[0] - 1, o[1] - 1, 3, 1, 2, s.g - 2, SeaPods.LEG_MIX); slab(w, s, o[0] - 2, o[1] - 2, 5, s.g - 2, SeaPods.LEG_MIX); }
        tunnels(w, s, q);
        if (q.state != WHOLE) debris(w, s, bed, q);
        Pieces.of(s, a -> pieces(a, s, q)).draw(w);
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
            if (y == t && e > 2) continue;
            if (y < t) { 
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
        return top;
    }

    /** Pilar cuadrado de n de lado, desde 6 bajo el fondo hasta top, con zapata que sobresale wide y sube tall. */
    private static void pillar(W w, Landmarks.Spot s, int[] bed, int u, int v, int n, int wide, int tall, int top, String mix) {
        B.Mix m = B.mix(mix);
        for (int a = -wide; a < n + wide; a++) for (int b = -wide; b < n + wide; b++) {
            int[] q = s.world(u + a, v + b);
            if (!w.in(q[0], q[1])) continue;
            boolean in = a >= 0 && b >= 0 && a < n && b < n, corner = (a == -wide || a == n + wide - 1) && (b == -wide || b == n + wide - 1);
            int t = bed[(q[1] & 15) << 4 | q[0] & 15];
            for (int y = t - 6; y <= (in ? top : Math.min(top - 1, t + tall - (corner ? 1 : 0))); y++) w.set(q[0], y, q[1], m.at(s.seed, q[0], y, q[1]));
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
