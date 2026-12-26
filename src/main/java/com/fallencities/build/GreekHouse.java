package com.fallencities.build;

import com.fallencities.plan.Isles;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Casas encaladas de las islas griegas: cubos, bóvedas, cúpulas, torres redondas, patios, tabernas, tiendas y casas de pescadores.
 * El volumen lleva un margen de {@link #SIDE} bloques a los lados y atrás y de {@link #FRONT} delante para postigos, toldos, macetas y enredaderas.
 */
final class GreekHouse {
    static final int SIDE = 1, FRONT = 2;
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;

    /** Lo que rodea la casa, en sus medidas: altura del suelo sobre el de la casa; 50 si hay otra. */
    interface Near { int at(int x, int z); }

    private final Vox v;
    private final Rand r;
    private final Rooms o;
    private final int w, d, door;
    private final Near n;
    private final long s;
    /** Colores de la casa: cúpula, toldo y puerta. */
    private final BlockState dome;
    private final String cloth, leaf;
    /** Suelo de la planta más alta: por encima se puede hundir. */
    private int last;
    private boolean low;

    private GreekHouse(Isles.Plot p, Near n) {
        w = p.w(); d = p.d(); door = p.door(); this.n = n; s = p.seed(); r = new Rand(s);
        v = new Vox(w + 2 * SIDE, 20, d + SIDE + FRONT, 0);
        o = new Rooms(v, r); o.wood = r.pick("birch", "oak", "spruce", "birch"); o.color = r.pick("blue", "white", "light_blue", "white", "orange");
        dome = B.s(r.pick("blue_concrete", "blue_concrete", "light_blue_concrete"));
        cloth = r.pick("orange", "orange", "red", "white", "blue", "yellow"); leaf = r.chance(.8) ? "warped" : r.pick("birch", "spruce", "mangrove");
    }

    /** Volumen de la casa, mirando al norte. low = sin segunda planta, por las aspas de un molino. */
    static Vox make(Isles.Plot p, Near n, boolean low) {
        GreekHouse h = new GreekHouse(p, n); h.low = low;
        switch (low && p.lot() != Isles.Lot.SHOP && p.lot() != Isles.Lot.VAULT ? Isles.Lot.CUBE : p.lot()) {
            case TWO -> h.two();
            case TRIPLE -> h.triple();
            case VAULT -> h.vaulted();
            case DOME -> h.domed();
            case ROUND -> h.round();
            case PATIO -> h.patio();
            case TAVERN -> h.tavern();
            case SHOP -> h.shop();
            case FISHER -> h.fisher();
            default -> h.cube();
        }
        h.age();
        Finish.connect(h.v);
        return h.v;
    }

    /* ---------- piezas ---------- */

    private void set(int x, int y, int z, BlockState b) { v.set(x + SIDE, y, z + FRONT, b); }

    private void set(int x, int y, int z, String b) { set(x, y, z, B.s(b)); }

    private BlockState get(int x, int y, int z) { return v.get(x + SIDE, y, z + FRONT); }

    private void lime(int x, int y, int z) { set(x, y, z, GreekGround.white(s, x, y, z)); }

    private boolean own(int x, int z) { return x >= 0 && z >= 0 && x < w && z < d; }

    /** ¿Está al aire esa celda de fuera? */
    private boolean free(int x, int y, int z) {
        if (x < -1 || z < -1 || x > w || z > d) return false;
        if (!own(x, z) && n.at(x, z) >= y) return false;
        BlockState b = get(x, y, z);
        return b == null || b.isAir();
    }

    /** ¿Se puede dejar algo en el suelo delante de la fachada sin estorbar el paso? */
    private boolean porch(int x) { return n.at(x, -1) == 0 && n.at(x, -3) == 0 && Math.abs(x - door) > 0; }

    /** Caja hueca: suelo en y, paredes de h y techo encima. */
    private void box(int x0, int z0, int x1, int z1, int y, int h) {
        for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) {
            boolean e = x == x0 || x == x1 || z == z0 || z == z1;
            set(x, y, z, e ? GreekGround.white(s, x, y, z) : FLOOR.at(s, x, y, z));
            for (int q = 1; q <= h; q++) if (e) lime(x, y + q, z); else set(x, y + q, z, B.AIR);
            lime(x, y + h + 1, z);
        }
    }

    private static final B.Mix FLOOR = B.mix("smooth_stone*3,polished_diorite*3,polished_andesite,birch_planks");

    /** Remate de una azotea: pretil bajo de losas con las esquinas algo más altas. */
    private void flat(int x0, int z0, int x1, int z1, int y) {
        boolean high = r.chance(.35);
        for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) if (x == x0 || x == x1 || z == z0 || z == z1) { if (high) { lime(x, y, z); if ((x + z) % 3 == 0) set(x, y + 1, z, "smooth_quartz_slab"); } else set(x, y, z, "smooth_quartz_slab"); }
        double k = low ? 1 : r.d();
        int a = r.i(x0 + 1, x1 - 1), b = r.i(z0 + 1, z1 - 1);
        if (k < .3) { lime(a, y, b); lime(a, y + 1, b); set(a, y + 2, b, r.pick("diorite_wall", "smooth_quartz_slab", "brick_wall")); } // chimenea
        else if (k < .42 && x1 - x0 > 4) for (int x = x0 + 1; x < x1; x++) { boolean post = x == x0 + 1 || x == x1 - 1; for (int q = 0; q < 2; q++) if (post) set(x, y + q, b, "birch_fence"); if (!post) { set(x, y + 1, b, "chain[axis=x]"); if (r.chance(.6)) set(x, y, b, r.pick("white", "light_blue", "orange", "blue") + "_wall_banner[facing=north]"); } } // ropa tendida
        else if (k < .6) set(a, y, b, r.pick("potted_azalea_bush", "potted_flowering_azalea_bush", "decorated_pot", "potted_red_tulip"));
        else if (k < .68) { set(a, y, b, "cauldron"); } else if (k < .76) set(a, y, b, "flowering_azalea_leaves[persistent=true]");
    }

    /** Tapa curva de altura f(t) sobre el rectángulo. along: 0 = bóveda a lo largo de z, 1 = a lo largo de x, 2 = cúpula. Hueca por debajo. */
    private void curve(double x0, double z0, double x1, double z1, int y, double h, int along, BlockState m) {
        double cx = (x0 + x1) / 2, cz = (z0 + z1) / 2, rx = (x1 - x0 + 1) / 2, rz = (z1 - z0 + 1) / 2;
        for (int z = (int) z0; z <= z1; z++) for (int x = (int) x0; x <= x1; x++) {
            double a = height(x, z, cx, cz, rx, rz, h, along);
            if (a < .2) continue;
            double low = a;
            for (int q = 0; q < 4; q++) low = Math.min(low, Math.max(0, height(x + Isles.DX[q], z + Isles.DZ[q], cx, cz, rx, rz, h, along)));
            boolean wall = along == 0 && (z == z0 || z == z1) || along == 1 && (x == x0 || x == x1);
            int full = (int) Math.floor(a + .25);
            boolean half = a - full >= .25 && m == null;
            int from = wall ? 0 : Math.max(0, Math.min(full - 1, (int) Math.floor(low)));
            for (int q = 0; q < full; q++) if (q >= from || full == 1) { if (m == null) lime(x, y + q, z); else set(x, y + q, z, m); } else set(x, y + q, z, B.AIR);
            if (half || full == 0) set(x, y + full, z, "smooth_quartz_slab");
        }
    }

    private static double height(double x, double z, double cx, double cz, double rx, double rz, double h, int along) {
        double a = (x - cx) / rx, b = (z - cz) / rz, t = along == 0 ? a * a : along == 1 ? b * b : a * a + b * b;
        return t >= 1 ? -1 : h * Math.sqrt(1 - t);
    }

    /** Quita el techo plano bajo una cúpula o bóveda para que se vea por dentro. */
    private void open(int x0, int z0, int x1, int z1, int y) { for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) set(x, y, z, B.AIR); }

    private void entrance(int x, int y, int z) {
        for (int q = 1; q <= 2; q++) set(x, y + q, z, B.AIR);
        boolean gone = r.chance(.15);
        if (!gone) v.door(x + SIDE, y + 1, z + FRONT, leaf + "_door", N, r.chance(.45), r.chance(.5));
        if (r.chance(.3)) for (int k = -1; k <= 1; k++) if (get(x + k, y + 3, z) != null && !get(x + k, y + 3, z).isAir()) set(x + k, y + 3, z, "blue_concrete");
        o.keepOpen(x + SIDE, z + FRONT);
    }

    /** Ventanas con postigos en las paredes al aire de una caja, a dos bloques del suelo. */
    private void windows(int x0, int z0, int x1, int z1, int y) {
        int gap = r.i(2, 3), off = r.i(2);
        for (int x = x0 + 1; x < x1; x++) { if ((x - x0 + off) % gap == 0) { window(x, y + 2, z0, N); window(x, y + 2, z1, S); } }
        for (int z = z0 + 1; z < z1; z++) if ((z - z0 + off) % gap == 0) { window(x0, y + 2, z, W); window(x1, y + 2, z, E); }
    }

    private void window(int x, int y, int z, Direction f) {
        int ox = x + f.getStepX(), oz = z + f.getStepZ(), tx = Math.abs(f.getStepZ()), tz = Math.abs(f.getStepX());
        if (!free(ox, y, oz) || !lime(get(x, y, z)) || !lime(get(x + tx, y, z + tz)) || !lime(get(x - tx, y, z - tz)) || !v.empty(x - f.getStepX() + SIDE, y, z - f.getStepZ() + FRONT)) return;
        double k = r.d();
        set(x, y, z, k < .12 ? "air" : k < .6 ? "light_blue_stained_glass_pane" : "glass_pane");
        for (int e = -1; e <= 1; e += 2) if (free(ox + tx * e, y, oz + tz * e) && r.chance(.75)) set(ox + tx * e, y, oz + tz * e, leaf + "_trapdoor[open=true,half=bottom,facing=" + f.getName() + "]");
        if (r.chance(.35) && free(ox, y - 1, oz) && f != N) set(ox, y - 1, oz, "another_furniture:" + leaf + "_flower_box[facing=" + f.getName() + "]|" + leaf + "_trapdoor[open=true,half=top,facing=" + f.getName() + "]");
    }

    private static boolean lime(BlockState b) { return b != null && !b.isAir() && !(b.getBlock() instanceof net.minecraft.world.level.block.TrapDoorBlock) && !(b.getBlock() instanceof net.minecraft.world.level.block.DoorBlock) && !(b.getBlock() instanceof net.minecraft.world.level.block.IronBarsBlock); }

    /** Sube del piso y al y + 4 junto a la pared del fondo: escalera si caben cinco pasos y, si no, de mano. */
    private void climb(int x0, int z0, int x1, int z1, int y) {
        int z = z1 - 1;
        if (x1 - x0 >= 6) {
            boolean left = door - x0 > (x1 - x0) / 2;
            int a = left ? x0 + 1 : x1 - 1, e = left ? 1 : -1;
            for (int k = 0; k < 4; k++) {
                for (int q = y + 1; q < y + 8; q++) if (q != y + 4 || k < 3) if (q < y + 7) set(a + e * k, q, z, B.AIR);
                for (int q = 1; q <= k; q++) if (q < k || k < 3) lime(a + e * k, y + q, z);
                set(a + e * k, y + 1 + k, z, B.f("birch_stairs", left ? E : W));
            }
            o.keepOpen(a + SIDE, z + FRONT); o.keepOpen(a + SIDE, z - 1 + FRONT); o.keepOpen(a + e * 3 + SIDE, z - 1 + FRONT);
        } else {
            int x = door - x0 > (x1 - x0) / 2 ? x0 + 1 : x1 - 1;
            for (int q = 1; q <= 4; q++) set(x, y + q, z, "ladder[facing=north]");
            o.keepOpen(x + SIDE, z + FRONT); o.keepOpen(x + SIDE, z - 1 + FRONT);
        }
    }

    private void furnish(String type, int x0, int z0, int x1, int z1, int y) {
        o.furnish(type, x0 + 1 + SIDE, z0 + 1 + FRONT, x1 - 1 + SIDE, z1 - 1 + FRONT, y + 1, 3);
        if (r.chance(.16)) { int x = r.i(x0 + 1, x1 - 1), z = r.i(z0 + 1, z1 - 1); if (rest(x, y + 1, z)) o.loot(x + SIDE, y + 1, z + FRONT, "greek_isles"); }
        if (r.chance(.13)) { int x = r.i(x0 + 1, x1 - 1), z = r.i(z0 + 1, z1 - 1); if (rest(x, y + 1, z)) o.spawner(x + SIDE, y + 1, z + FRONT, Mobs.Kind.WALKERS); }
    }

    /** Hueco libre que no corta el paso: lejos de la puerta y con pared al lado. */
    private boolean rest(int x, int y, int z) {
        BlockState b = get(x, y, z);
        if (b == null || !b.isAir() || !v.solid(x + SIDE, y - 1, z + FRONT) || Math.abs(x - door) < 2 && z < 3) return false;
        for (int q = 0; q < 4; q++) { BlockState c = get(x + Isles.DX[q], y, z + Isles.DZ[q]); if (c != null && (c.is(net.minecraft.tags.BlockTags.STAIRS) || c.is(net.minecraft.tags.BlockTags.CLIMBABLE) || c.is(net.minecraft.tags.BlockTags.DOORS))) return false; }
        return v.solid(x - 1 + SIDE, y, z + FRONT) || v.solid(x + 1 + SIDE, y, z + FRONT);
    }

    /** Toldo sobre la fachada, con caída hacia la calle. */
    private void awning(int x0, int x1, int y, String c) {
        for (int x = x0; x <= x1; x++) {
            if (!free(x, y, -1) || r.chance(.06)) continue;
            set(x, y, -1, wool(c, x) + "_wool");
            if (n.at(x, -2) < y - 1 && r.chance(.93)) set(x, y - 1, -2, "create:" + wool(c, x) + "_sail[facing=up]|" + wool(c, x) + "_carpet");
        }
    }

    private static String wool(String c, int x) { return c.equals("white") || (x & 1) == 0 ? c : "white"; }

    /* ---------- tipos ---------- */

    private String room() { return r.pick("living", "bedroom", "kitchen", "bedroom", "living"); }

    private void cube() {
        int h = r.chance(.3) ? 4 : 3;
        box(0, 0, w - 1, d - 1, 0, h); entrance(door, 0, 0); windows(0, 0, w - 1, d - 1, 0); furnish(room(), 0, 0, w - 1, d - 1, 0); flat(0, 0, w - 1, d - 1, h + 2);
        if (r.chance(.35)) awning(door - 1, door + 1, 4, cloth);
    }

    private void two() {
        int x0 = 0, x1 = w - 1, z0 = 0, z1 = d - 1;
        boolean whole = w < 7 || r.chance(.3);
        box(0, 0, w - 1, d - 1, 0, 3);
        if (!whole) { if (d >= 7 && r.chance(.5)) z0 = 3; else if (door > w / 2) x1 = w - 3; else x0 = 2; }
        box(x0, z0, x1, z1, 4, 3); last = 4;
        climb(0, 0, w - 1, d - 1, 0);
        entrance(door, 0, 0);
        if (!whole) { // la azotea de la planta baja, con salida desde arriba
            for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) if ((x < x0 || x > x1 || z < z0) && (x == 0 || z == 0 || x == w - 1 || z == d - 1)) { if (z == 0) lime(x, 5, z); else set(x, 5, z, "smooth_quartz_slab"); }
            int x = z0 > 0 ? r.i(x0 + 2, x1 - 2) : x0 > 0 ? x0 : x1, z = z0 > 0 ? z0 : 2;
            v.door(x + SIDE, 5, z + FRONT, leaf + "_door", z0 > 0 ? N : x0 > 0 ? W : E, r.chance(.5), false); o.keepOpen(x + SIDE, z + FRONT);
            if (z0 > 0 && r.chance(.6)) set(w - 2, 5, 1, r.pick("potted_azalea_bush", "decorated_pot", "potted_flowering_azalea_bush"));
        }
        windows(0, 0, w - 1, d - 1, 0); windows(x0, z0, x1, z1, 4);
        furnish(r.pick("living", "kitchen"), 0, 0, w - 1, d - 1, 0); furnish("bedroom", x0, z0, x1, z1, 4);
        double k = r.d();
        if (k < .55) flat(x0, z0, x1, z1, 9);
        else if (k < .8) { open(x0 + 1, z0 + 1, x1 - 1, z1 - 1, 8); curve(x0, z0, x1, z1, 8, 2.4, r.i(2), null); }
        else { flat(x0, z0, x1, z1, 9); cupola((x0 + x1) / 2., (z0 + z1) / 2., Math.min(x1 - x0, z1 - z0) / 2. - .5, 9); }
        if (whole && n.at(door, -1) < 4 && r.chance(.6)) balcony(door - 1, door + 1, 4);
        else if (r.chance(.3)) awning(door - 1, door + 1, 4, cloth);
    }

    /** Balcón volado de un bloque con su puerta. */
    private void balcony(int a, int b, int y) {
        for (int x = Math.max(0, a); x <= Math.min(w - 1, b); x++) { set(x, y, -1, "smooth_quartz_slab[type=top]"); set(x, y + 1, -1, r.pick(leaf + "_fence", leaf + "_fence", "birch_fence")); }
        v.door(door + SIDE, y + 1, FRONT, leaf + "_door", N, r.chance(.5), false); o.keepOpen(door + SIDE, FRONT);
    }

    /** Cúpula suelta sobre una azotea. */
    private void cupola(double cx, double cz, double q, int y) { curve(Math.round(cx - q), Math.round(cz - q), Math.round(cx + q), Math.round(cz + q), y, q + .6, 2, r.chance(.6) ? dome : null); }

    private void vaulted() {
        boolean along = d >= w || r.chance(.4);
        double q = along ? w / 2. : d / 2.;
        box(0, 0, w - 1, d - 1, 0, 3); open(1, 1, w - 2, d - 2, 4);
        curve(0, 0, w - 1, d - 1, 4, Math.min(3.4, q * .95), along ? 0 : 1, null);
        if (along) { int c = (w - 1) / 2; if (get(c, 5, 0) != null) { set(c, 5, 0, "blue_stained_glass_pane"); if (w % 2 == 0) set(c + 1, 5, 0, "blue_stained_glass_pane"); } }
        entrance(door, 0, 0); windows(0, 0, w - 1, d - 1, 0); furnish(room(), 0, 0, w - 1, d - 1, 0);
        if (r.chance(.25)) awning(door - 1, door + 1, 4, cloth);
    }

    private void domed() {
        int q = Math.min(w, d), x0 = (w - q) / 2 + (w > q ? r.i(-1, 1) * ((w - q) / 2) : 0);
        box(0, 0, w - 1, d - 1, 0, 3); flat(0, 0, w - 1, d - 1, 5);
        double a = x0 + .5, b = (d - q) / 2 + .5; int e = q - 2;
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) if (Math.hypot(x - (x0 + (q - 1) / 2.), z - (d - 1) / 2.) < e / 2. + .45) { for (int y = 5; y < 7; y++) set(x, y, z, B.AIR); if (Math.hypot(x - (x0 + (q - 1) / 2.), z - (d - 1) / 2.) < e / 2. - .6) set(x, 4, z, B.AIR); lime(x, 5, z); if (Math.hypot(x - (x0 + (q - 1) / 2.), z - (d - 1) / 2.) < e / 2. - .6) set(x, 5, z, B.AIR); }
        curve(x0 + 1, (d - q) / 2. + 1, x0 + q - 2, (d - q) / 2. + q - 2, 6, e / 2. + .2, 2, r.chance(.5) ? dome : null);
        entrance(door, 0, 0); windows(0, 0, w - 1, d - 1, 0); furnish(room(), 0, 0, w - 1, d - 1, 0);
        if (r.chance(.25)) awning(door - 1, door + 1, 4, cloth);
    }

    /** Torre redonda con cúpula; si el solar es más ancho, sobre una base cuadrada. */
    private void round() {
        int q = Math.min(w, d), x0 = w == q ? 0 : door > w / 2 ? 0 : w - q, h = r.i(3, 4); double cx = x0 + (q - 1) / 2., cz = d - 1 - (q - 1) / 2., m = q / 2.;
        box(0, 0, w - 1, d - 1, 0, 3); last = 4;
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            double a = Math.hypot(x - cx, z - cz);
            if (a < m + .1) for (int y = 4; y <= 4 + h; y++) if (a > m - 1 || y == 4) lime(x, y, z); else set(x, y, z, B.AIR);
            else if (x == 0 || z == 0 || x == w - 1 || z == d - 1) set(x, 5, z, "smooth_quartz_slab");
        }
        curve(x0, d - q, x0 + q - 1, d - 1, 5 + h, m + .3, 2, r.chance(.3) ? dome : null);
        int lx = (int) Math.round(cx), lz = d - 2;
        for (int y = 1; y <= 4; y++) set(lx, y, lz, "ladder[facing=north]");
        o.keepOpen(lx + SIDE, lz + FRONT); o.keepOpen(lx + SIDE, lz - 1 + FRONT);
        entrance(door, 0, 0); windows(0, 0, w - 1, d - 1, 0);
        window(lx, 7, d - q, N); window(x0, 7, (int) Math.round(cz), W); window(x0 + q - 1, 7, (int) Math.round(cz), E); window(lx, 7, d - 1, S);
        furnish(room(), 0, 0, w - 1, d - 1, 0);
        int in = (int) Math.floor(m * .7 - .6); furnish("bedroom", lx - in - 1, (int) cz - in - 1, lx + in + 1, (int) cz + in + 1, 4);
    }

    private void triple() {
        int a = Math.min(5, w - 5), k = r.i(3); boolean flip = door <= a; // la puerta, siempre en el cuerpo alto o en el bajo según caiga
        box(0, 0, a, d - 1, 0, 3); box(a, 0, w - 1, d - 1, 0, 3); box(a, 1, w - 1, d - 1, 4, 3); last = 4;
        for (int x = a; x < w; x++) { set(x, 5, 0, B.AIR); set(x, 5, 0, "smooth_quartz_slab"); }
        climb(a, 0, w - 1, d - 1, 0);
        int z = d / 2 - 1; for (int y = 1; y <= 2; y++) set(a, y, z, B.AIR); o.keepOpen(a + SIDE, z + FRONT);
        if (k == 0) { open(1, 1, a - 1, d - 2, 4); curve(0, 0, a - 1, d - 1, 4, 2.6, 0, null); } else if (k == 1) { flat(0, 0, a - 1, d - 1, 5); cupola((a - 1) / 2., d / 2., 1.5, 5); }
        else { // azotea de paso desde el dormitorio
            for (int x = 0; x < a; x++) for (int q = 0; q < d; q++) if (x == 0 || q == 0 || q == d - 1) set(x, 5, q, "smooth_quartz_slab");
            v.door(a + SIDE, 5, 3 + FRONT, leaf + "_door", W, r.chance(.5), false); o.keepOpen(a + SIDE, 3 + FRONT);
            set(1, 5, d - 2, "potted_azalea_bush");
        }
        entrance(door == a ? a + 1 : door, 0, 0);
        windows(0, 0, a, d - 1, 0); windows(a, 0, w - 1, d - 1, 0); windows(a, 1, w - 1, d - 1, 4);
        furnish(flip ? "living" : "kitchen", 0, 0, a, d - 1, 0); furnish(flip ? "kitchen" : "living", a, 0, w - 1, d - 1, 0); furnish("bedroom", a, 1, w - 1, d - 1, 4);
        if (r.chance(.5)) flat(a, 1, w - 1, d - 1, 9); else { open(a + 1, 2, w - 2, d - 2, 8); curve(a, 1, w - 1, d - 1, 8, 2.4, 0, null); }
        if (r.chance(.4)) awning(door - 1, door + 1, 4, cloth);
    }

    private void patio() {
        int k = d - 3 >= 5 ? 3 : 2;
        for (int z = 0; z < k; z++) for (int x = 0; x < w; x++) { set(x, 0, z, (x + z) % 3 == 0 ? "polished_diorite" : "calcite"); for (int y = 1; y < 5; y++) set(x, y, z, B.AIR); if (z == 0 || x == 0 || x == w - 1) { lime(x, 1, z); lime(x, 2, z); if ((x + z) % 4 < 2) set(x, 3, z, "smooth_quartz_slab"); } }
        for (int x = door - 1; x <= door + 1; x++) if (x >= 0 && x < w) for (int y = 1; y < 5; y++) if (x == door && y < 3) set(x, y, 0, B.AIR); else if (y < 4 || x == door) lime(x, y, 0); // arco de entrada
        box(0, k, w - 1, d - 1, 0, 3);
        int c = Math.max(1, Math.min(w - 2, door)); entrance(c, 0, k); windows(0, k, w - 1, d - 1, 0); furnish(r.pick("living", "bedroom"), 0, k, w - 1, d - 1, 0);
        if (r.chance(.5) && d - k >= 5) { open(1, k + 1, w - 2, d - 2, 4); curve(0, k, w - 1, d - 1, 4, 2.4, 1, null); } else { flat(0, k, w - 1, d - 1, 5); if (r.chance(.6)) cupola(w / 2., (d + k) / 2., 2, 5); }
        for (int x = 1; x < w - 1; x++) for (int z = 1; z < k; z++) { // emparrado
            if (Math.abs(x - door) > 1 && r.chance(.35)) set(x, 1, z, r.pick("potted_azalea_bush", "potted_flowering_azalea_bush", "decorated_pot", "potted_red_tulip", "flowering_azalea"));
            if (r.chance(.6)) set(x, 3, z, r.pick("oak_leaves[persistent=true]", "flowering_azalea_leaves[persistent=true]", "cherry_leaves[persistent=true]", "birch_fence"));
        }
    }

    private void tavern() {
        box(0, 0, w - 1, d - 1, 0, 3); box(w / 2, 1, w - 1, d - 1, 4, 3); last = 4;
        for (int x = 0; x < w / 2; x++) for (int z = 0; z < d; z++) if (x == 0 || z == 0 || z == d - 1) set(x, 5, z, z == 0 ? "birch_fence" : "smooth_quartz_slab");
        for (int x = w / 2; x < w; x++) set(x, 5, 0, "smooth_quartz_slab");
        for (int x = 1; x < w - 1; x++) if (x % 3 != 2 && x != door) { set(x, 2, 0, B.AIR); set(x, 3, 0, "smooth_quartz_slab[type=top]"); set(x, 1, 0, "smooth_quartz_slab[type=top]"); }
        climb(w / 2, 0, w - 1, d - 1, 0); entrance(door, 0, 0); windows(0, 0, w - 1, d - 1, 0); windows(w / 2, 1, w - 1, d - 1, 4);
        v.door(w / 2 + SIDE, 5, 4 + FRONT, leaf + "_door", W, true, false); o.keepOpen(w / 2 + SIDE, 4 + FRONT);
        o.furnish("diner", 1 + SIDE, 1 + FRONT, w - 2 + SIDE, d - 2 + FRONT, 1, 3);
        furnish("kitchen", w / 2, 1, w - 1, d - 1, 4); flat(w / 2, 1, w - 1, d - 1, 9);
        chest(1, 1, d - 2); o.spawner(2 + SIDE, 5, d - 2 + FRONT, Mobs.Kind.WALKERS);
        // la terraza, a la sombra de un toldo
        for (int z = 1; z < d - 1; z++) for (int x = 1; x < w / 2; x++) { if (r.chance(.9)) set(x, 8, z, "create:" + wool(cloth, x) + "_sail[facing=up]|" + wool(cloth, x) + "_carpet"); if ((x == 1 || x == w / 2 - 1) && (z == 1 || z == d - 2) && !(x == w / 2 - 1 && z == 4)) for (int y = 5; y < 8; y++) set(x, y, z, "birch_fence"); }
        o.table(2 + SIDE, 5, 3 + FRONT); o.chair(2 + SIDE, 5, 2 + FRONT, S); o.chair(2 + SIDE, 5, 4 + FRONT, N);
        awning(0, w - 1, 4, r.pick("orange", "red"));
        for (int x = 0; x < w; x++) if (porch(x) && x % 3 == 0) o.chair(x + SIDE, 1, -1 + FRONT, r.pick(E, W, S));
    }

    /** Barril propio de las islas en una esquina, se haya puesto lo que se haya puesto antes. */
    private void chest(int x, int y, int z) { set(x, y + 1, z, B.AIR); o.loot(x + SIDE, y, z + FRONT, "greek_isles"); }

    private void shop() {
        box(0, 0, w - 1, d - 1, 0, 3); entrance(door, 0, 0);
        for (int x = 1; x < w - 1; x++) if (Math.abs(x - door) > 1) { set(x, 2, 0, "glass_pane"); set(x, 1, 0, "smooth_quartz_slab[type=top]"); if (r.chance(.4)) set(x, 2, 0, B.AIR); }
        windows(0, 0, w - 1, d - 1, 0);
        o.furnish(r.pick("shop_food", "shop_food", "shop_clothes", "shop_tools"), 1 + SIDE, 1 + FRONT, w - 2 + SIDE, d - 2 + FRONT, 1, 3);
        chest(w - 2, 1, d - 2); flat(0, 0, w - 1, d - 1, 5); if (r.chance(.4)) cupola(w / 2. - .5, d / 2., 2, 5);
        awning(0, w - 1, 4, r.pick("orange", "red", "blue", "orange"));
        for (int x = 0; x < w; x++) if (porch(x) && r.chance(.5)) set(x, 1, -1, r.pick("melon", "composter[level=5]", "pumpkin", "decorated_pot", "hay_block"));
    }

    /** Abajo la barca y las redes, tras un portón de color; arriba, la casa. */
    private void fisher() {
        String c = r.pick("warped", "mangrove", "cherry", "bamboo", "warped");
        box(0, 0, w - 1, d - 1, 0, 3); box(0, 0, w - 1, d - 1, 4, 3); last = 4;
        climb(0, 0, w - 1, d - 1, 0);
        for (int x = 0; x < w; x++) { set(x, 4, 0, c + "_planks"); }
        for (int k = -1; k <= 1; k++) { int x = door + k; if (x < 1 || x > w - 2) continue; set(x, 3, 0, c + "_planks"); if (k == 0) v.door(x + SIDE, 1, FRONT, c + "_door", N, true, false); else for (int y = 1; y < 3; y++) set(x, y, 0, c + "_planks"); }
        o.keepOpen(door + SIDE, FRONT); windows(0, 0, w - 1, d - 1, 0); windows(0, 0, w - 1, d - 1, 4);
        furnish("storage", 0, 0, w - 1, d - 1, 0); furnish(r.pick("bedroom", "living"), 0, 0, w - 1, d - 1, 4);
        String was = leaf; if (n.at(door, -1) < 4) balcony(door - 1, door + 1, 4);
        if (r.chance(.5)) flat(0, 0, w - 1, d - 1, 9); else { open(1, 1, w - 2, d - 2, 8); curve(0, 0, w - 1, d - 1, 8, 2.6, r.i(2), null); }
        for (int x = 0; x < w; x++) if (porch(x) && r.chance(.4)) set(x, 1, -1, r.pick("barrel[facing=up]", "cobweb", "composter", "spruce_slab"));
    }

    /* ---------- los años ---------- */

    private void age() {
        if (r.chance(.2)) ruin();
        // farol junto a la puerta y macetas
        if (r.chance(.5) && free(door + 1, 3, -1)) set(door + 1, 3, -1, "createdeco:yellow_iron_lamp[facing=north,lit=false]|lantern");
        for (int x = 0; x < w; x++) if (porch(x) && free(x, 1, -1) && v.empty(x + SIDE, 1, -1 + FRONT) && r.chance(.28)) set(x, 1, -1, r.pick("potted_azalea_bush", "potted_red_tulip", "decorated_pot", "potted_flowering_azalea_bush", "flowering_azalea", "potted_dead_bush"));
        // buganvilla colgando de una esquina de la fachada
        if (r.chance(.4)) {
            int c = r.i(w); String b = r.pick("cherry_leaves[persistent=true]", "cherry_leaves[persistent=true]", "flowering_azalea_leaves[persistent=true]");
            for (int x = c - 2; x <= c + 2; x++) for (int y = 2; y <= 6; y++) if (free(x, y, -1) && x >= 0 && x < w && get(x, y, 0) != null && lime(get(x, y, 0)) && (y > 2 || porch(x)) && r.d() < 1.1 - Math.abs(x - c) * .28 - Math.abs(y - 4) * .22) set(x, y, -1, b);
        }
        for (int k = 0; k < 4; k++) { // enredaderas por las paredes al aire
            Direction f = r.pick(N, S, E, W);
            int x = f == E ? w : f == W ? -1 : r.i(w), z = f == S ? d : f == N ? -1 : r.i(d), top = r.i(3, 8);
            for (int y = top; y > top - r.i(2, 6) && y > 1; y--) if (free(x, y, z) && v.solid(x - f.getStepX() + SIDE, y, z - f.getStepZ() + FRONT)) set(x, y, z, "vine[" + f.getOpposite().getName() + "=true]");
        }
    }

    /** Techo hundido por una esquina, con los cascotes debajo. */
    private void ruin() {
        double x = r.d(1, w - 2), z = r.d(2, d - 2), q = r.d(1.6, 2.8); int y = last + 4;
        for (int b = 0; b < d; b++) for (int a = 0; a < w; a++) for (int c = last + 3; c < v.sy; c++) if (Math.hypot(a - x, b - z) + (Rand.at(s, a, c, b) - .5) * 1.4 + Math.max(0, y - c) * .8 < q && get(a, c, b) != null) set(a, c, b, B.AIR);
        for (int b = 1; b < d - 1; b++) for (int a = 1; a < w - 1; a++) if (Math.hypot(a - x, b - z) < q && r.chance(.5) && v.empty(a + SIDE, last + 1, b + FRONT) && v.solid(a + SIDE, last, b + FRONT)) set(a, last + 1, b, r.pick("diorite_slab", "smooth_quartz_slab", "cobblestone_slab"));
    }
}
