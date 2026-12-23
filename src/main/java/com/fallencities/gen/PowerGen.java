package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.plan.PowerLine;
import com.fallencities.plan.PowerLine.Model;
import com.fallencities.plan.PowerLine.State;
import com.fallencities.plan.PowerLine.Support;
import com.fallencities.plan.PowerLine.Trail;
import com.fallencities.plan.PowerLine.Wire;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.List;
import net.minecraft.world.level.block.state.BlockState;

/** Dibuja la parte de un tendido eléctrico que cae en un chunk: apoyos de vigas de Create y cables de cadena. */
final class PowerGen {
    /** Ejes de una viga; se pueden sumar. A = a lo largo de la cruceta, K = vertical, L = a lo largo de la línea. */
    private static final int A = 1, K = 2, L = 4;
    private static final String GIRDER = "create:metal_girder", BARS = "createdeco:industrial_iron_bars|iron_bars",
            POST_RUST = "granite_wall*4,brick_wall*2,red_sandstone_wall*2,brown_terracotta", BEAM_RUST = "waxed_exposed_cut_copper_slab[type=top]*3,waxed_weathered_cut_copper_slab[type=top],granite_slab[type=top]*2",
            FOOT = "smooth_stone*4,andesite*2,stone_bricks,cobblestone";
    /** Vigas ya resueltas, por ejes del mundo: X = 1, Y = 2, Z = 4. */
    private static final BlockState[] BEAM = new BlockState[8];

    private static BlockState beam(int axes) {
        BlockState s = BEAM[axes];
        if (s == null) {
            boolean x = (axes & 1) != 0, y = (axes & 2) != 0, z = (axes & 4) != 0;
            // la valla se une sola a sus vecinos
            s = B.s(GIRDER + "[axis=" + (x ? "x" : z ? "z" : "y") + ",x=" + x + ",z=" + z + ",top=" + y + ",bottom=" + y + "]|iron_bars");
            BEAM[axes] = s;
        }
        return s;
    }

    static void run(W w, PowerLine l) {
        List<Support> s = l.supportsAt(w.x0 >> 4, w.z0 >> 4);
        List<Wire> c = l.wiresAt(w.x0 >> 4, w.z0 >> 4);
        List<Trail> f = l.trailsAt(w.x0 >> 4, w.z0 >> 4);
        if (s.isEmpty() && c.isEmpty() && f.isEmpty()) return;
        Outskirts.Land p = new Outskirts.Land(w);
        for (Support o : s) new Art(p, o).draw();
        for (Wire o : c) wire(p, w, o);
        for (Trail o : f) trail(p, o);
    }

    /* ---------- cables ---------- */

    /**
     * Cada columna depende solo del cable y une su altura con la de la anterior, con codos: el cable sale entero del enganche y,
     * se corte donde se corte entre chunks, nunca quedan trozos en el aire. Lo que queda bajo tierra no se dibuja.
     */
    private static void wire(Outskirts.Land p, W w, Wire c) {
        BlockState down = B.s("chain[axis=y]");
        int x0 = (int) Math.round(c.x0()), z0 = (int) Math.round(c.z0()), y0 = (int) Math.round(c.y0());
        double dx = c.x1() - c.x0(), dz = c.z1() - c.z0();
        if (Math.abs(dx) + Math.abs(dz) < 1) { // cuelga a plomo
            for (int y = y0; y > c.y1() && y > p.top(x0, z0); y--) p.soft(x0, y, z0, down);
            return;
        }
        boolean ax = Math.abs(dx) >= Math.abs(dz);
        int u0 = ax ? x0 : z0, v0 = ax ? z0 : x0, n = (int) Math.round(Math.abs(ax ? dx : dz)), d = (ax ? dx : dz) > 0 ? 1 : -1, b = ax ? w.x0 : w.z0;
        double dv = ax ? dz : dx;
        BlockState flat = B.s(ax ? "chain[axis=x]" : "chain[axis=z]"), side = B.s(ax ? "chain[axis=z]" : "chain[axis=x]");
        int i0 = Math.max(0, d > 0 ? b - u0 : u0 - b - 15), i1 = Math.min(n, d > 0 ? b + 15 - u0 : u0 - b);
        for (int i = i0; i <= i1; i++) {
            int u = u0 + d * i, v = v0 + (int) Math.round(dv * i / n), y = (int) Math.round(c.y(i / (double) n));
            int pv = i == 0 ? v : v0 + (int) Math.round(dv * (i - 1) / n), py = i == 0 ? y0 : (int) Math.round(c.y((i - 1) / (double) n));
            if (pv != v) cell(p, ax ? u : pv, py, ax ? pv : u, side);
            for (int k = Math.min(y, py); k <= Math.max(y, py); k++) cell(p, ax ? u : v, k, ax ? v : u, k == y ? flat : down);
        }
    }

    private static void cell(Outskirts.Land p, int x, int y, int z, BlockState s) { if (p.in(x, z) && y > p.top(x, z)) p.soft(x, y, z, s); }

    /** Por el suelo: cada eslabón descansa en su columna y sube el escalón que tenga al lado. */
    private static void trail(Outskirts.Land p, Trail o) {
        int[] x = o.x(), z = o.z();
        for (int i = 0; i < x.length; i++) {
            if (!p.in(x[i], z[i])) continue;
            int t = p.top(x[i], z[i]), hi = t, j = i + 1 < x.length ? i + 1 : i - 1;
            for (int k = i - 1; k <= i + 1; k += 2) if (k >= 0 && k < x.length && p.in(x[k], z[k])) hi = Math.max(hi, p.top(x[k], z[k]));
            if (hi - t > 3) hi = t;
            p.soft(x[i], t + 1, z[i], B.s(x[j] != x[i] ? "chain[axis=x]" : "chain[axis=z]"));
            for (int y = t + 2; y <= hi + 1; y++) p.soft(x[i], y, z[i], B.s("chain[axis=y]"));
        }
    }

    /* ---------- apoyos ---------- */

    private static final class Art {
        final Outskirts.Land p;
        final Support s;
        final Rand r;
        final int[] q;
        /** Se está dibujando la parte tendida en el suelo. */
        boolean lying;
        /** Altura de la pieza que sujeta a la que se dibuja: si el apoyo está inclinado, se desplazan juntas. */
        int hold;

        Art(Outskirts.Land p, Support s) { this.p = p; this.s = s; r = new Rand(s.seed()); q = new int[s.h() + 8]; }

        void draw() {
            shape();
            if (s.stands()) { if (s.ivy()) ivy(); return; }
            lying = true;
            shape();
        }

        private void shape() { switch (s.model()) { case LATTICE -> lattice(); case H -> frame(); case POLE -> pole(); } }

        /** a = lateral, k = altura, l = a lo largo de la línea. */
        void put(int a, int k, int l, int axes, BlockState st) {
            boolean ax = s.alongX();
            if (!s.stands()) {
                double c = s.state() == State.FALLEN ? 2 : s.cut() + (Rand.at(s.seed() ^ 3, a, l) - .5) * 4;
                if (lying ? k <= c : k > c) return;
            }
            int x, y, z, world;
            if (!lying) {
                int e = s.lean(hold > 0 ? hold : k);
                x = s.x() + (ax ? l : a * s.sign()) + s.fx() * e; z = s.z() + (ax ? a * s.sign() : l) + s.fz() * e; y = s.g() + k;
                if (!p.in(x, z)) return;
                world = (axes & K) != 0 ? 2 : 0;
                if ((axes & A) != 0) world |= ax ? 4 : 1;
                if ((axes & L) != 0) world |= ax ? 1 : 4;
                if (y <= p.top(x, z)) return;
            } else {
                int f = ax ? s.fx() : s.fz(), d = k + (s.state() == State.SNAPPED ? 3 - s.cut() + 2 : 0);
                x = s.x() + (ax ? f * d : a * s.sign()); z = s.z() + (ax ? a * s.sign() : f * d);
                if (!p.in(x, z) || k % 13 == 0 && Rand.at(s.seed() ^ 4, a, k, l) < .5) return;
                y = p.top(x, z) + l + q[Math.min(k, q.length - 1)] + (s.model() == Model.LATTICE ? 0 : 1);
                if (y < p.top(x, z)) return;
                world = (axes & L) != 0 ? 2 : 0;
                if ((axes & A) != 0) world |= ax ? 4 : 1;
                if ((axes & K) != 0) world |= ax ? 1 : 4;
            }
            if (st == null) {
                double n = Noise.n3(s.seed() ^ 5, a * .3, k * .22, l * .3) * .6 + Rand.at(s.seed() ^ 6, a, k, l) * .4;
                st = n < s.rust() * .72 ? B.mix((world & 2) != 0 && world == 2 ? POST_RUST : BEAM_RUST).at(s.seed(), a, k, l) : beam(world);
            }
            if (st.is(net.minecraft.world.level.block.Blocks.CHAIN)) st = B.s("chain[axis=" + ((world & 1) != 0 ? "x" : (world & 4) != 0 ? "z" : "y") + "]");
            p.set(x, y, z, st);
        }

        void post(int a, int k, int l) { put(a, k, l, K, null); }

        void bars(int a, int k, int l) { if (Rand.at(s.seed() ^ 7, a, k, l) > .12) put(a, k, l, K, B.s(BARS)); }

        /** Aislador que cuelga de la cruceta a la altura by, o de pie sobre ella. */
        void insulator(int a, int k, int n, int by) { hold = by; for (int i = 0; i < n; i++) put(a, k + i, 0, K, B.s("brown_stained_glass_pane")); hold = 0; }

        /** Cimiento de hormigón: baja hasta encontrar el terreno. */
        void foot(int a, int l) {
            if (lying) return;
            boolean ax = s.alongX();
            int x = s.x() + (ax ? l : a * s.sign()), z = s.z() + (ax ? a * s.sign() : l);
            if (!p.in(x, z)) return;
            int t = p.top(x, z);
            for (int y = Math.max(s.g(), t); y >= Math.min(t, s.g()); y--) p.set(x, y, z, B.mix(FOOT).at(s.seed(), x, y, z));
            if (t >= s.g()) p.set(x, t + 1, z, B.s("smooth_stone_slab"));
        }

        /** Torre de alta tensión: patas abiertas que se estrechan, tres crucetas y cuerno para el cable de tierra. */
        void lattice() {
            int h = s.h(), k3 = h * 3 / 10, k2 = h / 2;
            for (int k = 0; k < q.length; k++) q[k] = k <= k3 ? 3 : k <= k2 ? 2 : 1;
            for (int c = 0; c < 4; c++) {
                int a = c % 2 == 0 ? -1 : 1, l = c < 2 ? -1 : 1;
                foot(a * 3, l * 3);
                for (int k = 1; k <= k3; k++) post(a * 3, k, l * 3);
                for (int k = k3; k <= k2; k++) post(a * 2, k, l * 2);
                for (int k = k2; k < h; k++) post(a, k, l);
            }
            hoop(3, k3); hoop(2, k3); hoop(2, k2);
            cross(3, 0, k3); cross(2, k3, k2);
            for (int k = k2; k < h - 1; k += 4) hoop(1, k);
            for (int k = k2 + 1; k < h - 1; k++) if ((k - k2) % 4 != 0) { int f = k % 2 == 0 ? 1 : -1; bars(0, k, f); bars(f, k, 0); }
            arm(h - 15, 7); arm(h - 10, 6); arm(h - 5, 5);
            hoop(1, h - 1);
            for (int k = h; k <= h + 1; k++) post(0, k, 0);
        }

        /** Aspas en las cuatro caras, sin escalones sueltos. */
        private void cross(int i, int from, int to) {
            for (int k = from + 1; k < to; k++) {
                int o0 = (int) Math.round(-i + 2.0 * i * (k - from) / (to - from)), o1 = (int) Math.round(-i + 2.0 * i * (k + 1 - from) / (to - from));
                for (int o = Math.max(o0, 1 - i); o <= Math.min(o1, i - 1); o++) for (int m = -1; m <= 1; m += 2) { bars(o * m, k, i); bars(o * m, k, -i); bars(i, k, o * m); bars(-i, k, o * m); }
            }
        }

        private void hoop(int i, int k) {
            for (int o = -i; o <= i; o++) for (int f = -1; f <= 1; f += 2) {
                boolean corner = Math.abs(o) == i;
                put(o, k, f * i, corner ? A | K : A, null);
                if (!corner) put(f * i, k, o, L, null);
            }
        }

        /** Cruceta de w bloques a cada lado, más gruesa junto al cuerpo y con aisladores en las puntas. */
        private void arm(int k, int w) {
            for (int a = -w; a <= w; a++) put(a, k, 0, A, Math.abs(a) == w ? beam(s.alongX() ? 4 : 1) : null);
            for (int f = -1; f <= 1; f += 2) {
                for (int a = 2; a < w - 1; a++) put(f * a, k + 1, 0, A, null);
                insulator(f * w, k - 2, 2, k);
            }
        }

        /** Dos postes con travesaño y cruz de San Andrés. */
        void frame() {
            int h = s.h(), k = h - 1;
            foot(-3, 0); foot(3, 0);
            for (int i = 1; i <= h; i++) { boolean c = i == k; put(-3, i, 0, c ? A | K : K, null); put(3, i, 0, c ? A | K : K, null); }
            for (int a = -5; a <= 5; a++) if (Math.abs(a) != 3) put(a, k, 0, A, null);
            for (int i = 0; i <= 4; i++) { bars(-2 + i, k - 6 + i, 0); if (i != 2) bars(2 - i, k - 6 + i, 0); }
            for (int a = -4; a <= 4; a += 4) insulator(a, k - 2, 2, k);
        }

        /** Poste simple; uno de cada cuatro lleva transformador. */
        void pole() {
            int h = s.h();
            foot(0, 0);
            for (int k = 1; k <= h; k++) put(0, k, 0, k == h - 1 ? A | K : K, null);
            for (int a = -2; a <= 2; a++) if (a != 0) put(a, h - 1, 0, A, null);
            insulator(-2, h, 1, h - 1); insulator(2, h, 1, h - 1); insulator(0, h + 1, 1, h);
            if (r.fork(2).chance(.25)) { put(1, h - 4, 0, K, B.s("create:fluid_tank|cauldron")); put(1, h - 3, 0, K, B.s("createdeco:industrial_iron_hull|iron_block")); put(1, h - 2, 0, K, B.s("lightning_rod")); }
        }

        /** Matas que trepan por las patas. */
        void ivy() {
            int w = s.model() == Model.LATTICE ? 2 : s.model() == Model.H ? 3 : 0, up = s.h() * 2 / 5;
            for (int c = 0; c < 4; c++) for (int k = 1; k <= up; k++) for (int i = 0; i < 4; i++) {
                int a = (c % 2 == 0 ? -w : w) + (i == 0 ? 1 : i == 1 ? -1 : 0), l = (s.model() == Model.LATTICE ? c < 2 ? -w : w : 0) + (i == 2 ? 1 : i == 3 ? -1 : 0), e = s.lean(k);
                if (Noise.n3(s.seed() ^ 9, a * .5, k * .3, l * .5) < .42 + .3 * k / up) continue;
                boolean ax = s.alongX();
                p.soft(s.x() + (ax ? l : a * s.sign()) + s.fx() * e, s.g() + k, s.z() + (ax ? a * s.sign() : l) + s.fz() * e, B.s(Rand.at(s.seed(), a, k, l) < .3 ? "azalea_leaves[persistent=true]" : "oak_leaves[persistent=true]"));
            }
        }
    }
}
