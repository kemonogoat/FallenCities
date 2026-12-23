package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.Theme;
import com.fallencities.plan.Halt;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/**
 * Boca de metro en una plazoleta junto a la acera. La escalera baja alejándose de la avenida, gira en un descansillo y vuelve
 * hasta el vestíbulo, así que todo cabe bajo la plazoleta. El suelo queda a la altura exacta de la acera y el primer peldaño, a ras.
 * a = distancia al bordillo de la parcela contada desde 9: 6 a 8 es la acera, 9 lo primero de la plazoleta y 24 lo último.
 */
final class MetroMouth {
    /** Lo que hay que sumar a a para tener la distancia al eje de la avenida, y a de la pared del vestíbulo, que no se mueve con la calle. */
    private static final int A = com.fallencities.plan.City.AVE / 2 - 8, HALL = 14 - A;
    private final MetroStation t;
    private final Halt.Mouth m;
    private final Rand r;
    private final int sd, c0, c1, f1, f2, w, w2, n, F, land;
    /** Primer y último bloque del hueco abierto, y primera fila libre del pavimento. */
    private final int top, back, deck;
    private final Direction out, in;

    MetroMouth(MetroStation t, Halt.Mouth m) {
        this.t = t; this.m = m; r = new Rand(m.seed());
        sd = m.side(); c0 = m.u0() - t.s.u(); c1 = c0 + m.w() - 1; f1 = m.f1() - t.s.u(); f2 = m.f2() - t.s.u(); w = m.fw(); w2 = m.fw2(); n = m.n(); F = t.F;
        back = 9 + Math.min(10, m.n2()); top = back + 1 - m.n1(); land = F + m.n2(); deck = n + (m.half() ? 2 : 1);
        out = t.out(sd); in = t.out(-sd);
    }

    private void set(int r, int a, int y, String s) { t.set(r, (a + A) * sd, y, s); }

    private void mix(int r, int a, int y, String s) { t.mix(r, (a + A) * sd, y, s); }

    void build() {
        plaza();
        shaft();
        rim();
        switch (m.style()) { case 0 -> glass(); case 1 -> hut(); case 2 -> gable(); default -> half(); }
        loose();
        post();
        garden();
    }

    /** Quita de la marquesina lo que se queda en el aire al faltar cristales. */
    private void loose() {
        int h = 10, d = 17, W = c1 - c0 + 1;
        boolean[] on = new boolean[W * d * h];
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        for (int c = c0; c <= c1; c++) for (int a = 8; a <= 24; a++) if (!t.empty(c, (a + A) * sd, n)) { on[((c - c0) * d + a - 8) * h] = true; q.add(new int[]{c, a, n}); }
        while (!q.isEmpty()) {
            int[] p = q.poll();
            for (Direction e : Direction.values()) {
                int c = p[0] + e.getStepX(), a = p[1] + e.getStepZ(), y = p[2] + e.getStepY();
                if (c < c0 || c > c1 || a < 8 || a > 24 || y < n || y >= n + h || on[((c - c0) * d + a - 8) * h + y - n] || t.empty(c, (a + A) * sd, y)) continue;
                on[((c - c0) * d + a - 8) * h + y - n] = true; q.add(new int[]{c, a, y});
            }
        }
        for (int c = c0; c <= c1; c++) for (int a = 8; a <= 24; a++) for (int y = n + 1; y < n + h; y++) if (!on[((c - c0) * d + a - 8) * h + y - n] && !t.empty(c, (a + A) * sd, y)) t.set(c, (a + A) * sd, y, B.AIR);
    }

    /** Mismo pavimento y misma altura que la acera. */
    private void plaza() {
        for (int c = c0; c <= c1; c++) for (int a = 9; a <= 24; a++) {
            boolean band = c == c0 || c == c1 || a == 24;
            mix(c, a, n, band ? "polished_andesite*4,andesite" : "smooth_stone");
            if (m.half()) mix(c, a, n + 1, band ? "polished_andesite_slab*4,andesite_slab" : CityGen.PAVE_SLAB);
            for (int y = deck; y <= n + 9; y++) t.set(c, (a + A) * sd, y, B.AIR);
        }
        // la acera de delante, entera y despejada
        for (int c = f1 - 1; c <= f1 + w; c++) for (int a = 6; a <= 8; a++) {
            mix(c, a, n, a == 6 ? "polished_andesite" : CityGen.PAVE);
            if (m.half()) mix(c, a, n + 1, a == 6 ? "polished_andesite_slab" : CityGen.PAVE_SLAB);
            for (int y = deck; y <= n + 6; y++) t.set(c, (a + A) * sd, y, B.AIR);
        }
    }

    private String wall() { return t.k.wall(); }

    /** Los dos tramos y el descansillo, forrados y sin huecos hacia la tierra. */
    private void shaft() {
        int lo = Math.min(f1, f2) - 1, hi = Math.max(f1 + w, f2 + w2), mid = Math.max(f1, f2) - 1;
        // tramo que baja desde la calle; el pasamanos va empotrado en la pared para no quitar ancho
        for (int q = 0; q < m.n1(); q++) {
            int a = top + q, y = n - q;
            for (int c = f1 - 1; c <= f1 + w; c++) {
                boolean side = c < f1 || c == f1 + w;
                if (side) { for (int h = y - 2; h <= n; h++) mix(c, a, h, h == n ? "polished_andesite" : h == y + 2 ? t.k.rib() : wall()); continue; }
                set(c, a, y - 2, "stone_bricks"); set(c, a, y - 1, "stone_bricks");
                t.set(c, (a + A) * sd, y, B.f("stone_brick_stairs", in));
                for (int h = y + 1; h <= n + 4; h++) t.set(c, (a + A) * sd, h, B.AIR);
            }
        }
        // pared del fondo del hueco, desde el techo del descansillo hasta la calle
        for (int c = f1 - 1; c <= f1 + w; c++) for (int h = land + 5; h < n; h++) mix(c, back + 1, h, wall());
        // descansillo
        for (int a = back + 1; a <= 24; a++) for (int c = lo; c <= hi; c++) {
            boolean edge = a == 24 || c == lo || c == hi;
            for (int h = land - 1; h <= land + 6; h++) if (h < n) { if (edge || h == land + 5 || h == land + 6 || h < land) mix(c, a, h, h < land ? "stone_bricks" : h >= land + 5 && !edge ? t.k.ceil() : wall()); else if (h == land) mix(c, a, h, t.k.floor()); else t.set(c, (a + A) * sd, h, B.AIR); }
        }
        // tramo que llega al vestíbulo
        for (int q = 0; q < m.n2(); q++) {
            int a = back - q, y = land - q;
            for (int c = f2 - 1; c <= f2 + w2; c++) {
                boolean side = c < f2 || c == f2 + w2;
                if (side) { if (a >= HALL) for (int h = y - 2; h <= y + 6; h++) { if (h < n) mix(c, a, h, h == y + 2 ? t.k.rib() : wall()); } else { for (int h = F + 1; h <= y; h++) set(c, a, h, t.k.rib()); if (y < F + 5) set(c, a, y + 1, t.k.fence()); else mix(c, a, y + 1, wall()); for (int h = F + 6; h <= y + 6; h++) mix(c, a, h, wall()); } continue; }
                for (int h = y - 1; h >= Math.max(F + 1, y - 2); h--) set(c, a, h, "stone_bricks");
                if (a < HALL) for (int h = F + 1; h < y; h++) set(c, a, h, "stone_bricks");
                t.set(c, (a + A) * sd, y, B.f("stone_brick_stairs", out));
                for (int h = y + 1; h <= y + 4; h++) t.set(c, (a + A) * sd, h, B.AIR);
                for (int h = y + 5; h <= y + 6; h++) if (h < n && h > F + 5) mix(c, a, h, t.k.ceil()); // el techo baja con la escalera
            }
        }
        // muro entre los dos tramos, hasta el techo del descansillo
        for (int a = HALL; a <= back; a++) for (int h = land - 1; h < n; h++) if (t.empty(mid, (a + A) * sd, h) && t.get(mid, (a + A) * sd, h) != null) mix(mid, a, h, wall());
        // luces
        boolean on = t.s.works();
        for (int c = f1 + 1; c < f1 + w; c += 3) set(c, back + 2, land + 5, on || r.chance(.12) ? t.k.lamp() : t.k.dark());
        set(f2 + w2 / 2, 17, land - (back - 17) + 5, on || r.chance(.12) ? t.k.lamp() : t.k.dark());
        t.sign(f1 + w / 2, (23 + A) * sd, land + 3, in, "", "METRO", t.s.name(), "");
    }

    /** Murete alrededor del hueco, con barandilla. */
    private void rim() {
        for (int a = top; a <= back + 1; a++) for (int c = f1 - 1; c <= f1 + w; c++) {
            boolean side = c < f1 || c == f1 + w;
            if (!side && a <= back) continue;
            set(c, a, n + 1, m.style() == 3 ? "polished_deepslate" : "polished_andesite");
            set(c, a, n + 2, m.style() == 1 ? "polished_andesite" : m.style() == 3 ? "polished_deepslate_wall" : t.k.fence().endsWith("_wall") ? "createdeco:industrial_iron_bars|iron_bars" : t.k.fence());
        }
    }

    private void posts(String s, int y1) { for (int a : new int[]{top, (top + back + 1) / 2, back + 1}) for (int c : new int[]{f1 - 1, f1 + w}) for (int y = n + 2; y <= y1; y++) set(c, a, y, s); }

    private void title(int a, int y) { t.sign(f1 + w / 2, (a + A) * sd, y, in, "", "METRO", t.s.name(), ""); if (w > 5) { t.sign(f1 + 1, (a + A) * sd, y, in, "", "Linea " + (t.m.number + 1), "", ""); t.sign(f1 + w - 2, (a + A) * sd, y, in, "", t.s.works() ? "Abierta" : "Cerrada", "", ""); } }

    private boolean broken() { return r.chance(t.s.works() ? .06 : .24); }

    /** Marquesina abovedada de cristal sobre pórticos de metal. */
    private void glass() {
        int y = n + 5;
        posts("create:industrial_iron_block|polished_deepslate", y - 1);
        for (int a = top - 1; a <= back + 1; a++) {
            boolean rib = (a - top) % 4 == 0 || a == back + 1 || a == top - 1;
            for (int c = f1 - 1; c <= f1 + w; c++) {
                int d = Math.min(c - f1 + 1, f1 + w - c);
                if (d == 0) { set(c, a, y, "create:industrial_iron_block|polished_deepslate"); continue; }
                int h = d == 1 ? y : y + 1;
                if (rib) { set(c, a, h, "polished_deepslate"); if (d == 1) set(c, a, y + 1, "polished_deepslate_slab"); }
                else if (!broken()) { set(c, a, h, "gray_stained_glass"); if (d == 1) set(c, a, y + 1, "gray_stained_glass"); }
            }
        }
        for (int c = f1; c < f1 + w; c++) { set(c, top - 1, y, t.line + "_concrete"); if (c > f1 && c < f1 + w - 1) set(c, back + 1, y, "gray_stained_glass"); }
        title(top - 2, y);
    }

    /** Caseta de hormigón con ventanas y cornisa. */
    private void hut() {
        int y = n + 6;
        for (int a = top; a <= back + 1; a++) for (int c = f1 - 1; c <= f1 + w; c++) {
            boolean side = c < f1 || c == f1 + w, end = a == back + 1;
            if (side || end) for (int h = n + 2; h < y; h++) {
                boolean win = (h == n + 3 || h == n + 4) && (side ? (a - top) % 3 != 0 && !end : c >= f1 && c < f1 + w && (c - f1) % 3 != 0);
                if (!win) mix(c, a, h, "light_gray_concrete*6,andesite"); else set(c, a, h, broken() ? "air" : "gray_stained_glass_pane");
            }
        }
        for (int a = top - 1; a <= back + 2; a++) for (int c = f1 - 2; c <= f1 + w + 1; c++) {
            if (a > 24 || c < c0 || c > c1) continue;
            boolean edge = a == top - 1 || a == back + 2 || c == f1 - 2 || c == f1 + w + 1;
            if (edge) set(c, a, y, "smooth_stone_slab[type=top]"); else { set(c, a, y, "smooth_stone"); set(c, a, y + 1, "smooth_stone_slab"); }
        }
        for (int c = f1 - 1; c <= f1 + w; c++) set(c, top, y - 1, t.line + "_concrete");
        title(top - 1, y - 1);
        if (t.s.works()) set(f1 + w / 2, top + 3, y - 1, "lantern[hanging=true]");
    }

    /** Tejado a dos aguas de cobre viejo sobre pilares. */
    private void gable() {
        String cu = r.pick("oxidized", "weathered") + "_cut_copper";
        int y = n + 5;
        posts("stripped_dark_oak_log", y - 1);
        for (int a = top - 1; a <= back + 1; a++) for (int c = f1 - 2; c <= f1 + w + 1; c++) {
            if (c < c0 || c > c1) continue;
            int d = Math.min(c - f1 + 2, f1 + w + 1 - c), h = y + d - 1;
            boolean ridge = 2 * (c - f1 + 2) == w + 3;
            if (h < y + 4) t.set(c, (a + A) * sd, h, ridge ? B.s(cu + "_slab") : B.f(cu + "_stairs", c - f1 + 2 < (w + 3) / 2.0 ? t.du : t.du.getOpposite()));
            else set(c, a, y + 3, cu);
            if ((a == top || a == back + 1) && d > 0) for (int q = y; q < Math.min(h, y + 3); q++) set(c, a, q, q == y ? "dark_oak_planks" : "gray_stained_glass");
        }
        for (int c = f1; c < f1 + w; c++) set(c, top, y, t.line + "_concrete");
        title(top - 1, y);
    }

    /** Murete alto de piedra, muro de fondo con el plano y cubierta sobre la mitad más honda. */
    private void half() {
        int y = n + 5, from = (top + back) / 2 - 1;
        for (int c = f1 - 1; c <= f1 + w; c++) for (int h = n + 2; h < y; h++) set(c, back + 1, h, h == n + 4 && c >= f1 && c < f1 + w ? t.line + "_concrete" : "polished_deepslate");
        for (int c : new int[]{f1 - 1, f1 + w}) for (int h = n + 2; h < y; h++) { set(c, from, h, "polished_deepslate"); set(c, top, h, h == n + 2 ? "polished_deepslate" : "air"); }
        for (int a = from - 1; a <= back + 1; a++) for (int c = f1 - 1; c <= f1 + w; c++) {
            boolean edge = a == from - 1 || a == back + 1 || c < f1 || c == f1 + w;
            set(c, a, y, edge ? "polished_deepslate" : (a - from) % 3 == 1 && !broken() ? "gray_stained_glass" : "smooth_stone");
        }
        for (int c = f1; c < f1 + w; c++) set(c, from - 1, y, t.line + "_concrete");
        title(from - 2, y);
    }

    /** Poste con el cubo de la línea junto a la entrada. */
    private void post() {
        int c = c1 - f1 - w >= f1 - 1 - c0 ? Math.min(c1 - 1, f1 + w + 3) : Math.max(c0 + 1, f1 - 4), a = 9; // apartado, para no tapar la entrada
        set(c, a, n + 1, "polished_deepslate");
        for (int y = n + 2; y <= n + 4; y++) set(c, a, y, "polished_deepslate_wall");
        set(c, a, n + 5, t.line + "_concrete"); set(c, a, n + 6, t.s.works() ? "sea_lantern" : "white_concrete"); set(c, a, n + 7, t.line + "_concrete");
        t.sign(c, (a - 1 + A) * sd, n + 6, in, "", "METRO", "", "");
        for (int e = -1; e <= 1; e += 2) if (c + e >= c0 && c + e <= c1) t.sign(c + e, (a + A) * sd, n + 6, e > 0 ? t.du : t.du.getOpposite(), "", "METRO", "", "");
    }

    /** Lo que queda de plazoleta a cada lado de la escalera: jardineras con árbol y bancos entre ellas. */
    private void garden() {
        int[][] free = {{c0 + 1, f1 - 4}, {f1 + w + 2, c1 - 1}};
        for (int[] g : free) {
            int len = g[1] - g[0] + 1, k = (len + 1) / 6, from = g[0] + (len - k * 6 + 3) / 2 + 1;
            for (int j = 0; j < k; j++) for (int a = 13; a <= 21; a += 7) {
                int c = from + j * 6;
                planter(c, a);
                if (a != 13) continue;
                for (int e = -1; e <= 1; e++) set(c + e, 17, n + 1, "another_furniture:spruce_bench|spruce_stairs");
                set(c + 2, 17, n + 1, "cauldron");
            }
            if (len >= 3) for (int j = 0; j < len / 2; j++) { // hojarasca, cajas y cascotes
                int c = r.i(g[0], g[1]), a = r.i(10, 23);
                if (t.empty(c, (a + A) * sd, n + 1)) mix(c, a, n + 1, "cobblestone_slab*3,moss_carpet*4,brown_carpet");
            }
        }
        if (back < 17) for (int c = f1; c < f1 + w - 1; c += 6) planter(c + 1, 21);
    }

    private void planter(int c, int a) {
        boolean dry = t.theme == Theme.DRY;
        for (int p = -1; p <= 1; p++) for (int q = -1; q <= 1; q++) {
            boolean mid = p == 0 && q == 0;
            set(c + p, a + q, n + 1, mid ? dry ? "coarse_dirt" : "grass_block" : "mossy_stone_bricks");
            if (!mid && !dry && Rand.at(m.seed(), a + q, c + p) < .3) set(c + p, a + q, n + 2, "moss_carpet");
        }
        String log = dry ? "acacia" : t.theme == Theme.COLD ? "spruce" : "oak";
        if (Rand.at(m.seed(), c, a) > (dry ? .4 : .75)) { set(c, a, n + 2, dry ? "dead_bush" : "azalea_leaves[persistent=true]"); return; }
        for (int y = n + 2; y <= n + 5; y++) set(c, a, y, log + "_log");
        for (int y = n + 4; y <= n + 7; y++) for (int p = -2; p <= 2; p++) for (int q = -2; q <= 2; q++) {
            double d = Math.hypot(Math.hypot(p, q), (y - n - 5.3) * 1.2);
            if (d < 2.35 && c + p >= c0 && c + p <= c1 && a + q >= 9 && a + q <= 24 && t.empty(c + p, (a + q + A) * sd, y) && Rand.at(m.seed() ^ y, c + p, a + q) < .88) set(c + p, a + q, y, log + "_leaves[persistent=true]");
        }
    }
}
