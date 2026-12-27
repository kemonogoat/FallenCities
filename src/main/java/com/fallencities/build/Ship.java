package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Barcos. La proa mira al este (x máxima) y el casco va cerrado: lo de dentro queda seco aunque esté bajo el agua.
 * {@link Vox#g} es la capa de aire justo encima del agua, así la vegetación no baja de ahí.
 */
public final class Ship {
    /** Carguero: eslora, manga y capas del casco sumergidas (el agua llega a la capa DRAFT - 1). */
    public static final int LEN = 100, BEAM = 21, DRAFT = 9;
    /** Carguero hundido: eslora y altura de la última capa de agua. */
    public static final int WLEN = 78, WSINK = 20;
    /** Pesquero y remolcador. */
    public static final int TLEN = 34, GLEN = 27, SBEAM = 11, SDRAFT = 5;
    /** Petrolero, ferri y velero: eslora, manga y capas sumergidas. */
    public static final int OLEN = 112, OBEAM = 23, FLEN = 62, FBEAM = 17, FDRAFT = 5, VLEN = 42, VBEAM = 11, VDRAFT = 4;
    /** Superpetrolero. */
    public static final int SULEN = 150, SUBEAM = 29;
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    private static final String WHITE = "white_concrete*7,light_gray_concrete,calcite,white_terracotta", DECK = "gray_concrete*3,cyan_terracotta*2,createdeco:industrial_iron_sheet_metal|gray_concrete,brown_terracotta",
            LADDER = "createdeco:industrial_iron_ladder|ladder", GLASS = "light_blue_stained_glass_pane";

    private final Vox v;
    private final Rand r;
    private final Rooms m;
    private final long s;
    /** Eslora, centro de la manga y cubierta principal. */
    private final int L, c, D;
    private final double half, bow;
    private final int fore;

    private Ship(Rand r, int len, int beam, int deck, int height, int draft, double bow, int fore) {
        this.r = r; L = len; c = beam / 2; D = deck; half = beam / 2 + .4; this.bow = bow; this.fore = fore;
        v = new Vox(len, height, beam, draft);
        m = new Rooms(v, r);
        m.mess = .6;
        s = r.next();
    }

    /** Medio ancho del casco. La proa se abre hacia arriba y la popa se recoge por debajo. */
    private double beam(int x, int y) {
        double up = Math.min(1, (double) y / D), t = Math.max(0, (x - (L - bow)) / bow) * (1.12 - .14 * up), q = Math.max(0, (bow * .4 - x) / (bow * .4));
        if (t >= 1) return -1;
        return half * Math.pow(1 - t * t, .75) * (1 - q * q * (.18 + .55 * (1 - up))) - Math.max(0, 3 - y) * .8;
    }

    private int top(int x) { return x >= L - fore ? D + 3 : D; }

    private boolean in(int x, int y, int z) { return x >= 0 && x < L && y >= 0 && y <= top(x) && Math.abs(z - c) <= beam(x, y); }

    private void hull(String paint, int water, int floor) {
        B.Mix low = B.mix("red_terracotta*5,brown_terracotta*2,red_concrete"), side = B.mix(paint + "_concrete*7," + paint + "_terracotta*2"), rust = B.mix("brown_terracotta*2,orange_terracotta*2,granite,waxed_exposed_copper"), deck = B.mix(DECK);
        for (int x = 0; x < L; x++) for (int z = 0; z < v.sz; z++) {
            int t = top(x);
            for (int y = 0; y <= t; y++) {
                if (!in(x, y, z)) continue;
                boolean shell = y == 0 || !in(x - 1, y, z) || !in(x + 1, y, z) || !in(x, y, z - 1) || !in(x, y, z + 1) || !in(x, y - 1, z);
                if (shell) {
                    boolean stain = Noise.n2(s, (x + z) * .22, y * .06) + .25 * Noise.n2(s ^ 3, (x + z) * .7, 2) > .82;
                    v.set(x, y, z, stain ? rust.at(s, x, y, z) : y < water - 1 ? low.at(s, x, y, z) : y == t || y == D ? B.s("white_concrete") : side.at(s, x, y, z));
                } else v.set(x, y, z, y == t ? deck.at(s, x, y, z) : y <= floor ? B.s(Works.STEEL) : B.AIR);
            }
            if (in(x, t, z)) for (int y = t + 1; y < v.sy; y++) v.set(x, y, z, B.AIR);
        }
        // regala: maciza a proa, barandilla en lo demás
        for (int x = 0; x < L; x++) for (int z = 0; z < v.sz; z++) {
            int t = top(x);
            if (!in(x, t, z) || in(x - 1, t, z) && in(x + 1, t, z) && in(x, t, z - 1) && in(x, t, z + 1)) continue;
            if (x > L - bow || x < 3) v.set(x, t + 1, z, side.at(s, x, t + 1, z)); else if (Noise.n2(s ^ 9, x * .3, z) < .8) v.set(x, t + 1, z, B.set(B.s(Works.RAIL), z < c ? "north" : "south", "true"));
        }
    }

    /** Mamparo de lado a lado, de y0 a y1, con paso de dos de ancho abajo. */
    private void bulkhead(int x, int y0, int y1, int gate) {
        for (int z = 0; z < v.sz; z++) for (int y = y0; y <= y1; y++) if (v.get(x, y, z) != null && v.empty(x, y, z)) v.set(x, y, z, Works.STEEL);
        if (gate >= 0) v.fill(x, y0, gate, x, y0 + 2, gate + 1, B.AIR);
    }

    private void floor(int x0, int x1, int y, String mix) { B.Mix k = B.mix(mix); for (int x = x0; x <= x1; x++) for (int z = 0; z < v.sz; z++) if (v.get(x, y, z) != null && v.empty(x, y, z)) v.set(x, y, z, k.at(s, x, y, z)); }

    private void pane(int x, int y, int z) { if (!v.empty(x, y, z)) v.set(x, y, z, r.chance(.35) ? B.AIR : B.s(GLASS)); }

    private Vox done(Theme th, double green) {
        Finish.weather(v, r, .6);
        Finish.overgrow(v, r, green * FCConfig.GREEN.get(), th);
        Finish.connect(v);
        return v;
    }

    /* ---------- carguero ---------- */

    public static Vox cargo(long seed, Theme th) { Rand r = new Rand(seed); Ship q = new Ship(r, LEN, BEAM, 15, 60, DRAFT, 24, 17).freighter(r.pick("blue", "black", "green"), true); q.screw(2); q.screw(-2); return q.done(th, .45); }

    private Ship freighter(String paint, boolean load) {
        int f = 3, back = 6, front = 25, first = front + 2, holds = (L - 21 - first) / 13;
        hull(paint, DRAFT, f);
        // bodegas
        for (int k = 0; k <= holds; k++) bulkhead(first + k * 13, f + 1, D - 1, k == holds ? -1 : c + (k % 2 == 0 ? 4 : -5));
        if (first + holds * 13 < L - 20) bulkhead(L - 20, f + 1, D - 1, -1);
        for (int k = 0; k < holds; k++) hold(k, first + k * 13 + 1, f, load);
        castle(back, front, f);
        engine(back - 2, f);
        // castillo de proa: escalera, molinete y trinquete
        int fx = L - 17;
        for (int k = 0; k < 3; k++) for (int z = c - 1; z <= c + 1; z++) { v.set(fx - 3 + k, D + 1 + k, z, "polished_deepslate_stairs[facing=east]"); for (int y = D + 1; y <= D + k; y++) v.set(fx - 3 + k, y, z, Works.STEEL); }
        for (int z = c - 1; z <= c + 1; z++) v.set(fx, D + 4, z, B.AIR);
        for (int z = c - 3; z <= c + 3; z += 6) { v.fill(L - 11, D + 4, z, L - 10, D + 4, z, "polished_blackstone"); v.set(L - 9, D + 4, z, "chain[axis=x]"); v.set(L - 8, D + 4, z, "chain[axis=x]"); }
        v.fill(L - 13, D + 4, c, L - 13, D + 12, c, Works.HULL); v.set(L - 13, D + 13, c, "lightning_rod"); v.fill(L - 13, D + 10, c - 2, L - 13, D + 10, c + 2, "polished_deepslate_wall");
        // pañol bajo la proa, con escala desde cubierta
        int lx = L - 18;
        for (int y = f + 1; y <= D; y++) { v.set(lx, y, c + 4, B.f(LADDER, E)); if (v.empty(lx - 1, y, c + 4)) v.set(lx - 1, y, c + 4, Works.STEEL); }
        for (int z = c - 4; z <= c + 4; z += 4) if (v.empty(L - 14, f + 1, z)) m.loot(L - 14, f + 1, z, "harbor");
        return this;
    }

    /** Bodega de 12 de largo con su escotilla. */
    private void hold(int k, int x, int f, boolean load) {
        boolean lid = load && k % 2 == 1;
        for (int a = x + 1; a <= x + 10; a++) for (int z = c - 6; z <= c + 6; z++) {
            boolean rim = a == x + 1 || a == x + 10 || z == c - 6 || z == c + 6;
            if (rim) { v.set(a, D + 1, z, Works.STEEL); continue; }
            boolean cover = lid && Noise.n2(s ^ k, a * .3, z * .3) < .74;
            v.set(a, D, z, B.AIR);
            v.set(a, D + 1, z, cover ? B.s(a % 3 == 0 ? Works.HULL : Works.STEEL) : B.AIR);
        }
        // escala de cubierta a la bodega, pegada al mamparo de popa
        for (int y = f + 1; y <= D; y++) v.set(x, y, c - 8, B.f(LADDER, E));
        for (int y = D; y > f; y--) if (v.empty(x - 1, y, c - 8)) v.set(x - 1, y, c - 8, Works.STEEL);
        String[] t = {"harbor", "harbor", "industrial", "storage"};
        if (!load) { for (int q = 0; q < 6; q++) { int a = x + r.i(1, 10), z = c + r.i(-5, 5); if (v.empty(a, f + 1, z)) { if (q < 2) m.loot(a, f + 1, z, "harbor"); else v.set(a, f + 1, z, "create:cardboard_block|composter"); } } return; }
        switch (k % 4) {
            case 0, 3 -> { Works.stack(v, m, x + 2, f + 1, c - 3, 1, 2, 8, true, 2, .95, t); m.spawner(x + 10, f + 1, c - 6, Mobs.Kind.WALKERS); }
            case 1 -> { // carga a granel y cajas
                for (int a = x + 1; a < x + 11; a++) for (int z = c - 6; z <= c + 2; z++) { int h = (int) (4.4 - Math.hypot(a - x - 6, z - c + 3) * .8 + Noise.n2(s, a, z)); for (int y = 1; y <= h; y++) v.set(a, f + y, z, B.mix("gravel*3,coal_block,coarse_dirt,cobbled_deepslate").at(s, a, y, z)); }
                for (int q = 0; q < 4; q++) m.loot(x + 2 + q * 2, f + 1, c + 7, r.pick(t));
            }
            default -> {
                for (int a = x + 2; a < x + 10; a += 3) for (int z = c - 5; z <= c + 5; z += 4) if (r.chance(.8)) for (int q = 0; q < 8; q++) { int px = a + (q & 1), py = f + 1 + (q >> 2), pz = z + (q >> 1 & 1); if (py > f + 1 && v.empty(px, py - 1, pz)) continue; if (r.chance(.14)) m.loot(px, py, pz, r.pick(t)); else if (r.chance(.85)) v.set(px, py, pz, r.pick("create:cardboard_block|composter", "spruce_planks", "create:item_vault[axis=x]|barrel")); }
                m.spawner(x + 10, f + 1, c + 7, Mobs.Kind.WALKERS);
            }
        }
        if (lid || k == 0) Works.stack(v, m, x + 2, lid ? D + 2 : D + 2, c - 6, 1, 3, 9, true, lid ? 3 : 0, .85, t);
    }

    /** Castillo de popa: cuatro plantas de camarotes, puente con alerones, chimenea y la escalera que baja a máquinas. */
    private void castle(int x0, int x1, int f) {
        int z0 = c - 8, z1 = c + 8, y3 = D + 16, sx = 14, sz = c - 2;
        B.Mix wall = B.mix(WHITE);
        // entrepuentes de máquinas alrededor de la escalera
        for (int y = f + 4; y < D; y += 4) floor(12, x1, y, "createdeco:industrial_iron_sheet_metal|smooth_stone*3,gray_concrete");
        for (int k = 0; k < 4; k++) {
            int y = D + k * 4, a = x0 + (k > 1 ? 2 : 0);
            v.walls(a, y + 1, z0, x1, y + 3, z1, wall, s);
            v.fill(a, y + 4, z0 - (k == 3 ? 2 : 0), x1, y + 4, z1 + (k == 3 ? 2 : 0), wall, s);
            for (int x = a + 3; x < x1 - 1; x += 3) { pane(x, y + 2, z0); pane(x, y + 2, z1); }
            for (int z = z0 + 2; z < z1 - 1; z += 3) pane(x1, y + 2, z);
            // pasillo alrededor de la escalera y camarotes a los lados
            for (int side = 0; side < 2; side++) {
                int w = side == 0 ? c - 4 : c + 4, in0 = side == 0 ? z0 + 1 : w + 1, in1 = side == 0 ? w - 1 : z1 - 1;
                v.fill(a + 1, y + 1, w, x1 - 1, y + 3, w, wall, s);
                int mid = (a + x1) / 2;
                v.fill(mid, y + 1, in0, mid, y + 3, in1, wall, s);
                String[] left = {"kitchen", "bedroom", "bedroom", "office"}, right = {"diner", "bath", "bedroom", "meeting"};
                for (int q = 0; q < 2; q++) {
                    int rx0 = q == 0 ? a + 1 : mid + 1, rx1 = q == 0 ? mid - 1 : x1 - 1, dx = q == 0 ? mid - 2 : mid + 3;
                    v.fill(dx, y + 1, w, dx, y + 2, w, B.AIR); m.keepOpen(dx, w);
                    if (r.chance(.4)) v.door(dx, y + 1, w, "spruce_door", side == 0 ? S : N, r.chance(.6), r.chance(.5));
                    m.furnish(side == 0 ? left[k] : q == 0 ? right[k] : "storage", rx0, in0, rx1, in1, y + 1, 3);
                }
            }
            if (k == 0) for (int z : new int[]{z0, z1}) { int dx = a + 3; v.fill(dx, y + 1, z, dx + 1, y + 2, z, B.AIR); for (int w = Math.min(z, z < c ? c - 4 : c + 4); w <= Math.max(z, z < c ? c - 4 : c + 4); w++) for (int h = 1; h <= 2; h++) { v.set(dx, y + h, w, B.AIR); v.set(dx + 1, y + h, w, B.AIR); } }
            if (k == 0) v.fill(x1, y + 1, c, x1, y + 2, c + 1, B.AIR);
            if (k > 0 && r.chance(.8)) m.spawner(x1 - 2, y + 1, c + 3, Mobs.Kind.WALKERS);
            v.set(a + 2, y + 1, c, k == 0 ? B.s("cauldron") : B.AIR);
            m.loot(a + 1, y + 1, c + 1, k == 3 ? "guns" : k == 2 ? "medicine" : "food");
        }
        // puente
        int bx = x1 - 13;
        v.fill(bx, y3 + 1, z0, x1, y3 + 4, z1, B.AIR);
        v.walls(bx, y3 + 1, z0, x1, y3 + 4, z1, wall, s);
        v.fill(bx - 1, y3 + 5, z0 - 1, x1 + 1, y3 + 5, z1 + 1, wall, s);
        for (int z = z0; z <= z1; z++) if (z != z0 && z != z1) for (int h = 2; h <= 3; h++) pane(x1, y3 + h, z);
        for (int x = bx + 3; x < x1; x++) for (int h = 2; h <= 3; h++) { pane(x, y3 + h, z0); pane(x, y3 + h, z1); }
        for (int z : new int[]{z0, z1}) { v.fill(x1 - 5, y3 + 1, z, x1 - 4, y3 + 2, z, B.AIR); v.fill(x1 - 5, y3 + 3, z, x1 - 4, y3 + 3, z, wall, s); } // a los alerones
        v.fill(bx, y3 + 1, c + 4, bx, y3 + 2, c + 5, B.AIR);
        for (int z = z0 + 2; z <= z1 - 2; z++) { v.set(x1 - 2, y3 + 1, z, z == c ? "create:controls[facing=east]|lectern[facing=west]" : "polished_deepslate_stairs[facing=west]"); if (z % 3 == 0 && z != c) v.set(x1 - 2, y3 + 2, z, "lever[face=floor,facing=west]"); }
        v.set(x1 - 4, y3 + 1, c, "create:black_seat|spruce_stairs[facing=west]");
        m.loot(x1 - 1, y3 + 1, z0 + 1, "harbor", Direction.UP); m.loot(x1 - 1, y3 + 1, z1 - 1, "lookout", Direction.UP); m.loot(bx + 1, y3 + 1, z1 - 1, "survivor", Direction.UP);
        Works.flights(v, sx, sz, f, 1 + (y3 - f) / 4 - 1, 4, true, "polished_deepslate_stairs", "createdeco:industrial_iron_sheet_metal|smooth_stone");
        for (int x = sx + 2; x <= sx + 5; x++) for (int q = 0; q < 2; q++) if (v.empty(x, y3, sz + ((y3 - f) / 4 % 2 == 1 ? 2 : 0) + q)) v.set(x, y3, sz + ((y3 - f) / 4 % 2 == 1 ? 2 : 0) + q, Works.STEEL);
        Works.rails(v, x0 + 2, z0 - 2, bx - 1, z1 + 2, y3 + 1, Works.RAIL); Works.rails(v, bx, z0 - 2, x1, z0 - 1, y3 + 1, Works.RAIL); Works.rails(v, bx, z1 + 1, x1, z1 + 2, y3 + 1, Works.RAIL);
        // chimenea, mástil con radar y botes
        for (int y = y3 + 1; y <= y3 + 9; y++) for (int x = 0; x < 4; x++) for (int z = -2; z <= 2; z++) if (x == 0 || x == 3 || Math.abs(z) == 2) v.set(x0 + 2 + x - (y > y3 + 5 ? 1 : 0), y, c + z, y == y3 + 9 || y == y3 + 8 ? "black_concrete" : y == y3 + 6 || y == y3 + 5 ? "red_concrete" : "white_concrete");
        v.fill(x1 - 6, y3 + 6, c, x1 - 6, y3 + 12, c, Works.HULL); v.fill(x1 - 6, y3 + 9, c - 3, x1 - 6, y3 + 9, c + 3, "polished_deepslate_wall"); v.set(x1 - 6, y3 + 13, c, "lightning_rod"); v.fill(x1 - 5, y3 + 11, c - 1, x1 - 5, y3 + 11, c + 1, "smooth_quartz_slab");
        for (int z : new int[]{z0 - 1, z1 + 1}) for (int x = x0 + 5; x < x0 + 11; x++) if (z < c || r.chance(.5)) v.set(x, D + 5, z, "orange_concrete");
    }

    private void engine(int x, int f) {
        int y = f + 1;
        // motor principal
        for (int a = x + 3; a <= x + 8; a++) for (int z = c - 1; z <= c + 1; z++) for (int h = 0; h < 5; h++) v.set(a, y + h, z, h == 4 ? a % 2 == 0 ? Works.HULL : "createdeco:industrial_iron_sheet_slab|smooth_stone_slab" : h == 0 ? "polished_deepslate" : (a + h) % 3 == 0 ? "waxed_weathered_cut_copper" : "create:industrial_iron_block|iron_block");
        for (int a = x; a < x + 3; a++) if (v.empty(a, y + 1, c)) v.set(a, y + 1, c, "create:shaft[axis=x]|iron_bars");
        if (v.empty(x + 9, y + 2, c)) v.set(x + 9, y + 2, c, "create:flywheel[axis=x]|iron_bars");
        for (int a = x + 3; a <= x + 8; a += 2) for (int k = -1; k <= 1; k += 2) { int z = c + k * 3; if (!v.empty(a, y, z)) continue; v.fill(a, y, z, a, y + 1, z, "create:fluid_tank|iron_block"); for (int h = 2; h < 8; h++) if (v.empty(a, y + h, z)) v.set(a, y + h, z, "create:glass_fluid_pipe[axis=y]|iron_bars"); }
        for (int k = -1; k <= 1; k += 2) { int z = c + 6 * k; if (v.empty(x + 14, y, z)) v.set(x + 14, y, z, "create:mechanical_pump[facing=east]|cauldron"); if (v.empty(x + 16, y, z)) m.loot(x + 16, y, z, "industrial"); }
        m.spawner(x + 19, y, c - 4, Mobs.Kind.WALKERS);
        m.loot(x + 18, y + 4, c + 5, "workshop"); m.loot(x + 17, y + 8, c - 5, "tools");
        m.loot(x + 20, y, c + 2, "harbor");
    }

    /* ---------- carguero hundido ---------- */

    /** Encallado de popa y escorado: cada columna sube según se acerca a la proa. Lo que queda bajo el agua está inundado. */
    public static Vox wreck(long seed, Theme th) {
        Rand r = new Rand(seed);
        Ship q = new Ship(r, WLEN, BEAM, 15, 60, DRAFT, 24, 17).freighter(r.pick("red", "gray", "black"), false);
        Vox a = q.v;
        Finish.blast(a, r, WLEN * .56, 15, BEAM - 2, 6.5);
        Finish.blast(a, r, WLEN * .7, 8, 1, 5);
        Finish.connect(a);
        Vox o = tilt(a, WSINK, (x, z) -> x / 6 + (int) Math.round((z - BEAM / 2) * .28) + 3);
        Finish.weather(o, r, .8);
        Finish.overgrow(o, r, .9 * FCConfig.GREEN.get(), th);
        return o;
    }

    /** Hunde y escora un barco: cada columna sube lo que diga up, y lo que quede hasta la capa sink se inunda. */
    private static Vox tilt(Vox a, int sink, java.util.function.IntBinaryOperator up) {
        Vox o = new Vox(a.sx, a.sy + 20, a.sz, sink + 1);
        BlockState wet = B.s("water");
        for (int x = 0; x < a.sx; x++) for (int z = 0; z < a.sz; z++) {
            int rise = up.applyAsInt(x, z);
            for (int y = 0; y < a.sy; y++) {
                BlockState b = a.get(x, y, z);
                if (b == null) continue;
                int t = y + rise;
                if (t < 0) continue;
                if (t <= sink) b = b.isAir() ? wet : B.set(b, "waterlogged", "true");
                o.set(x, t, z, b);
                if (a.tagAt(x, y, z) != null) o.tag(x, t, z, a.tagAt(x, y, z));
            }
        }
        return o;
    }

    /** Pesquero encallado y escorado sobre una banda; se le ve media cubierta. */
    public static Vox aground(long seed, Theme th) {
        Vox a = trawler(seed, th);
        return tilt(a, SDRAFT + 1, (x, z) -> (int) Math.round((z - SBEAM / 2) * .55) + x / 12);
    }

    /* ---------- petrolero ---------- */

    public static Vox tanker(long seed, Theme th) {
        Rand r = new Rand(seed);
        Ship q = new Ship(r, OLEN, OBEAM, 15, 58, DRAFT, 24, 15);
        Vox v = q.v; int c = q.c, D = q.D;
        q.hull(r.pick("black", "red", "gray"), DRAFT, 3);
        q.castle(6, 25, 3);
        q.engine(4, 3);
        for (int x = 30; x <= OLEN - 20; x += 12) q.bulkhead(x, 4, D - 1, -1);
        // tanques: cúpulas de cobre a las dos bandas de la tubería central
        for (int x = 34; x <= OLEN - 28; x += 12) for (int k = -1; k <= 1; k += 2) {
            int z = c + k * 6;
            v.fill(x - 1, D + 1, z - 1, x + 1, D + 2, z + 1, "create:fluid_tank|copper_block");
            v.set(x, D + 3, z, "waxed_weathered_cut_copper_slab");
            v.set(x + 2, D + 1, z, "create:fluid_valve[facing=up]|iron_trapdoor");
            for (int t = 2; t < 5; t++) v.set(x, D + 1, c + k * t, "create:fluid_pipe|iron_bars");
        }
        for (int x = 28; x <= OLEN - 16; x++) {
            for (int z = c - 1; z <= c + 1; z += 2) v.set(x, D + 1, z, "create:fluid_pipe|iron_bars");
            v.set(x, D + 3, c, "createdeco:industrial_iron_sheet_slab|smooth_stone_slab");
            if (x % 6 == 0) v.fill(x, D + 1, c, x, D + 2, c, Works.HULL);
        }
        // pasarela elevada con barandilla, mangueras a media eslora y mástil de proa
        for (int x = 28; x <= OLEN - 16; x++) { v.set(x, D + 4, c - 1, Works.RAIL.replace("|", "[west=true,east=true]|")); v.set(x, D + 3, c - 1, "createdeco:industrial_iron_sheet_slab[type=top]|smooth_stone_slab[type=top]"); }
        int mid = OLEN / 2 + 3;
        v.fill(mid, D + 1, c + 9, mid, D + 9, c + 9, Works.HULL); v.fill(mid, D + 9, c - 2, mid, D + 9, c + 8, "create:metal_girder|iron_bars"); v.fill(mid, D + 5, c - 2, mid, D + 8, c - 2, "chain");
        v.set(mid, D + 10, c + 9, "create:large_cogwheel[axis=x]|polished_deepslate");
        v.fill(OLEN - 9, D + 4, c, OLEN - 9, D + 14, c, Works.HULL); v.set(OLEN - 9, D + 15, c, "lightning_rod");
        for (int k = 0; k < 3; k++) q.m.loot(40 + k * 24, 4, c + 7, r.pick("industrial", "harbor", "storage"));
        q.screw(3); q.screw(-3);
        return q.done(th, .35);
    }

    /* ---------- superpetrolero ---------- */

    /**
     * El que descarga en la terminal del puerto. Las tomas cruzan la cubierta a la altura D + 1 por las columnas {@code SULEN / 2 + 3} y
     * {@code SULEN / 2 + 5}, y salen por la banda de estribor (z máxima), que es por donde sigue la tubería del muelle.
     */
    public static Vox supertanker(long seed, Theme th) {
        Rand r = new Rand(seed);
        Ship q = new Ship(r, SULEN, SUBEAM, 16, 58, DRAFT, 28, 18);
        Vox v = q.v; int c = q.c, D = q.D, mid = SULEN / 2 + 3;
        q.hull(r.pick("black", "red", "gray"), DRAFT, 3);
        q.castle(6, 25, 3);
        q.engine(4, 3);
        for (int x = 30; x <= SULEN - 24; x += 12) q.bulkhead(x, 4, D - 1, -1);
        // cuatro filas de cúpulas de tanque, a los lados de las tuberías centrales
        for (int x = 34; x <= SULEN - 32; x += 10) for (int k : new int[]{-10, -5, 5, 10}) {
            if (x > mid - 7 && x < mid + 9 && k > 0) continue; // ahí van las tomas
            int z = c + k;
            v.fill(x - 1, D + 1, z - 1, x + 1, D + 2, z + 1, "create:fluid_tank|copper_block");
            v.set(x, D + 3, z, "waxed_weathered_cut_copper_slab");
            v.set(x + 2, D + 1, z, "create:fluid_valve[facing=up]|iron_trapdoor");
        }
        for (int x = 28; x <= SULEN - 20; x++) {
            v.set(x, D + 3, c, "createdeco:industrial_iron_sheet_slab|smooth_stone_slab");
            if (x % 6 == 0) v.fill(x, D + 1, c, x, D + 2, c, Works.HULL);
            v.set(x, D + 4, c - 1, Works.RAIL.replace("|", "[west=true,east=true]|")); v.set(x, D + 3, c - 1, "createdeco:industrial_iron_sheet_slab[type=top]|smooth_stone_slab[type=top]");
        }
        // grúa de mangueras y mástil de proa
        v.fill(mid - 4, D + 1, c + 9, mid - 4, D + 10, c + 9, Works.HULL); v.fill(mid - 4, D + 10, c + 2, mid - 4, D + 10, c + 8, "create:metal_girder|iron_bars"); v.fill(mid - 4, D + 6, c + 2, mid - 4, D + 9, c + 2, "chain");
        v.set(mid - 4, D + 11, c + 9, "create:large_cogwheel[axis=x]|polished_deepslate");
        v.fill(SULEN - 9, D + 4, c, SULEN - 9, D + 14, c, Works.HULL); v.set(SULEN - 9, D + 15, c, "lightning_rod");
        for (int k = 0; k < 4; k++) q.m.loot(40 + k * 24, 4, c + 9, r.pick("industrial", "harbor", "storage"));
        q.screw(4); q.screw(-4);
        q.done(th, .3);
        // tuberías, después del desgaste para que no se corten: dos centrales a lo largo y dos tomas de través
        for (int x = 28; x <= SULEN - 20; x++) for (int z = c - 1; z <= c + 1; z += 2) v.set(x, D + 1, z, pipe(z > c && (x == mid || x == mid + 2), false, x < SULEN - 20, x > 28));
        for (int x : new int[]{mid, mid + 2}) for (int z = c + 1; z < SUBEAM; z++) v.set(x, D + 1, z, pipe(true, z > c + 1, z == c + 1, z == c + 1));
        return v;
    }

    private static String pipe(boolean south, boolean north, boolean east, boolean west) {
        return "create:fluid_pipe[north=" + north + ",south=" + south + ",east=" + east + ",west=" + west + ",up=false,down=false]|waxed_copper_block";
    }

    /* ---------- ferri ---------- */

    public static Vox ferry(long seed, Theme th) {
        Rand r = new Rand(seed);
        Ship q = new Ship(r, FLEN, FBEAM, 8, 36, FDRAFT, 16, 8);
        Vox v = q.v; int c = q.c, D = q.D, z0 = c - 6, z1 = c + 6;
        String stripe = r.pick("blue", "red", "cyan");
        q.hull("white", FDRAFT, 1);
        for (int x = 0; x < FLEN; x++) for (int z = 0; z < v.sz; z++) if (q.in(x, 6, z) && (!q.in(x, 6, z - 1) || !q.in(x, 6, z + 1) || !q.in(x - 1, 6, z))) v.set(x, 6, z, stripe + "_concrete");
        B.Mix wall = B.mix(WHITE);
        for (int k = 0; k < 2; k++) { // dos salones corridos de pasaje
            int y = D + k * 4, a = 8 + k * 4, b = FLEN - 14 - k * 5;
            v.walls(a, y + 1, z0, b, y + 3, z1, wall, q.s);
            v.fill(a - 1, y + 4, z0 - 1, b + 1, y + 4, z1 + 1, wall, q.s);
            for (int x = a + 1; x < b; x++) if (x % 4 != 0) { q.pane(x, y + 2, z0); q.pane(x, y + 2, z1); }
            for (int z = z0 + 1; z < z1; z++) q.pane(b, y + 2, z);
            v.fill(a, y + 1, c - 1, a, y + 2, c, B.AIR); v.fill(b, y + 1, c - 1, b, y + 2, c, B.AIR);
            for (int x = a + 3; x < b - 4; x += 3) for (int z = z0 + 2; z <= z1 - 2; z++) if (Math.abs(z - c) > 1 && r.chance(.75)) v.set(x, y + 1, z, "create:" + r.pick("blue", "red", "light_gray") + "_seat|spruce_stairs");
            v.set(b - 2, y + 1, z0 + 1, "create:cardboard_block|composter");
            q.m.loot(a + 1, y + 1, z0 + 1, r.pick("food", "harbor", "survivor")); q.m.loot(a + 1, y + 1, z1 - 1, "food");
            if (k == 0) q.m.spawner(b - 3, y + 1, z1 - 1, Mobs.Kind.WALKERS);
            Works.rails(v, a - 1, z0 - 1, b + 1, z1 + 1, y + 5, Works.RAIL);
        }
        for (int h = 1; h <= 8; h++) v.set(9, D + h, c + 4, B.f(LADDER, W));
        v.fill(9, D + 4, c + 4, 9, D + 4, c + 4, B.f(LADDER, W)); v.set(9, D + 9, c + 4, B.AIR);
        // puente arriba, dos chimeneas y botes
        int bx = FLEN - 22, y = D + 8;
        v.walls(bx, y + 1, c - 4, bx + 6, y + 3, c + 4, wall, q.s);
        v.fill(bx - 1, y + 4, c - 5, bx + 7, y + 4, c + 5, wall, q.s);
        for (int z = c - 3; z <= c + 3; z++) q.pane(bx + 6, y + 2, z);
        v.fill(bx, y + 1, c, bx, y + 2, c, B.AIR);
        v.set(bx + 4, y + 1, c, "create:controls[facing=east]|lectern[facing=west]"); q.m.loot(bx + 1, y + 1, c - 3, "lookout");
        for (int z : new int[]{c - 3, c + 2}) for (int h = 1; h <= 7; h++) for (int x = 18; x <= 19; x++) for (int a = 0; a < 2; a++) v.set(x, y + h, z + a, h == 7 ? "black_concrete" : h == 5 ? stripe + "_concrete" : "white_concrete");
        for (int z : new int[]{z0 - 1, z1 + 1}) for (int x = 24; x < 40; x += 9) { v.fill(x, D + 6, z, x + 4, D + 6, z, "orange_concrete"); v.fill(x, D + 7, z, x + 4, D + 7, z, "white_concrete"); }
        v.fill(bx + 3, y + 5, c, bx + 3, y + 10, c, "iron_bars"); v.set(bx + 3, y + 11, c, "lightning_rod");
        q.screw(2); q.screw(-2);
        return q.done(th, .3);
    }

    /* ---------- velero ---------- */

    public static Vox sailer(long seed, Theme th) {
        Rand r = new Rand(seed);
        Ship q = new Ship(r, VLEN, VBEAM, 7, 34, VDRAFT, 12, 8);
        Vox v = q.v; int c = q.c, D = q.D;
        q.hull("brown", VDRAFT, 1);
        for (int x = 0; x < VLEN; x++) for (int z = 0; z < v.sz; z++) if (q.in(x, q.top(x), z) && v.solid(x, q.top(x), z)) v.set(x, q.top(x), z, "spruce_planks");
        // camareta de popa
        v.walls(3, D + 1, c - 3, 10, D + 3, c + 3, B.mix("stripped_spruce_wood*3,spruce_planks"), q.s);
        v.fill(3, D + 4, c - 3, 10, D + 4, c + 3, "dark_oak_slab");
        v.fill(10, D + 1, c, 10, D + 2, c, B.AIR); q.pane(10, D + 2, c - 2); q.pane(10, D + 2, c + 2); q.pane(3, D + 2, c);
        q.m.loot(4, D + 1, c - 2, "harbor"); q.m.loot(4, D + 1, c + 2, "lookout");
        v.set(6, D + 5, c, "create:controls[facing=east]|lectern[facing=west]");
        boolean torn = r.chance(.6);
        String cloth = r.pick("white_wool", "white_wool", "red_wool", "light_gray_wool");
        int k = 0;
        for (int x : new int[]{14, 23, 31}) {
            int h = k == 1 ? 22 : 18;
            v.fill(x, 2, c, x, D + h, c, "stripped_spruce_log");
            for (int yard = 0; yard < 2; yard++) {
                int top = D + h - 2 - yard * 9, w = 3 + yard;
                v.fill(x + 1, top, c - w, x + 1, top, c + w, "stripped_spruce_wood[axis=z]");
                for (int y = top - 7; y < top; y++) for (int z = c - w; z <= c + w; z++) {
                    double n = Noise.n2(q.s ^ x + yard, z * .45, y * .45);
                    if (y >= D + 3 && !(torn && n > .66)) v.set(x + 1, y, z, cloth);
                }
            }
            v.set(x, D + h + 1, c, "lightning_rod");
            k++;
        }
        for (int x = VLEN - 4; x < VLEN; x++) v.set(x, D + 4, c, "spruce_fence");
        Works.line(v, VLEN - 2, D + 4, c, 31, D + 18, c, B.mix("chain"), q.s);
        v.set(24, D + 1, c + 2, "create:rope_pulley[axis=x]|composter"); v.set(18, D + 1, c - 2, "create:large_cogwheel[axis=y]|polished_deepslate");
        q.m.loot(18, D + 1, c + 2, "food");
        return q.done(th, .5);
    }

    /** Hélice y timón a popa, z bloques a un lado del centro. */
    private void screw(int z) {
        for (int x = 0; x < 8; x++) if (!v.empty(x, 2, c + z)) {
            if (x == 0) return;
            v.set(x - 1, 2, c + z, "aeronautics:andesite_propeller[facing=west]|create:large_cogwheel[axis=x]|iron_bars");
            return;
        }
    }

    /* ---------- pesquero y remolcador ---------- */

    public static Vox trawler(long seed, Theme th) {
        Rand r = new Rand(seed);
        Ship q = new Ship(r, TLEN, SBEAM, 8, 30, SDRAFT, 13, 9);
        q.small(r.pick("blue", "green", "cyan"), 5, 12, false);
        Vox v = q.v; int c = q.c, D = q.D;
        // bodega de pescado con escotilla y escala
        for (int x = 15; x <= 19; x++) for (int z = c - 2; z <= c + 2; z++) { boolean rim = x == 15 || x == 19 || Math.abs(z - c) == 2; v.set(x, D + 1, z, rim ? B.s("spruce_slab") : B.AIR); if (!rim) v.set(x, D, z, B.AIR); }
        for (int y = 2; y <= D; y++) { v.set(16, y, c - 1, B.f(LADDER, E)); v.set(15, y, c - 1, Works.STEEL); }
        for (int x = 18; x <= 22; x += 2) q.m.loot(x, 2, c + 2, r.pick("food", "harbor", "harbor"));
        // pórtico de popa con la red, pluma y cabos
        for (int z : new int[]{c - 4, c + 4}) v.fill(2, D + 1, z, 2, D + 8, z, "orange_concrete");
        v.fill(2, D + 8, c - 4, 2, D + 8, c + 4, "orange_concrete");
        for (int z = c - 3; z <= c + 3; z++) for (int y = D + 2; y < D + 8; y++) if (Noise.n2(q.s, z * .5, y * .4) < .62) v.set(2, y, z, y > D + 5 ? "chain" : "cobweb");
        v.fill(22, D + 1, c, 22, D + 11, c, "stripped_spruce_log"); Works.line(v, 21, D + 5, c, 14, D + 10, c, B.mix("spruce_fence"), q.s); v.fill(14, D + 7, c, 14, D + 9, c, "chain");
        for (int k = 0; k < 7; k++) { int x = r.i(4, 24), z = c + r.i(-3, 3); if (Works.room(v, x, D + 1, z)) v.set(x, D + 1, z, r.pick("barrel", "cobweb", "composter", "scaffolding", "brown_carpet")); }
        q.screw(0);
        return q.done(th, .5);
    }

    public static Vox tug(long seed, Theme th) {
        Rand r = new Rand(seed);
        Ship q = new Ship(r, GLEN, SBEAM, 8, 28, SDRAFT, 9, 5);
        q.small(r.pick("red", "black", "orange"), 9, 17, true);
        Vox v = q.v; int c = q.c, D = q.D;
        v.fill(4, D + 1, c - 1, 4, D + 2, c - 1, "polished_blackstone"); v.fill(4, D + 1, c + 1, 4, D + 2, c + 1, "polished_blackstone"); v.fill(4, D + 2, c, 4, D + 2, c, "polished_blackstone");
        for (int x = 3; x < GLEN - 3; x += 3) for (int z = 0; z < SBEAM; z += SBEAM - 1) if (!v.empty(x, D - 1, z)) v.set(x, D - 1, z, "black_wool");
        q.screw(2); q.screw(-2);
        return q.done(th, .5);
    }

    /** Casco pequeño, máquinas bajo cubierta y caseta de dos alturas entre x0 y x1. */
    private void small(String paint, int x0, int x1, boolean funnel) {
        hull(paint, SDRAFT, 1);
        int z0 = c - 3, z1 = c + 3, y = D + 1;
        B.Mix wall = B.mix(WHITE);
        v.walls(x0, y, z0, x1, y + 2, z1, wall, s);
        v.fill(x0, y + 3, z0, x1, y + 3, z1, wall, s);
        v.walls(x0 + 2, y + 4, z0, x1, y + 6, z1, wall, s);
        v.fill(x0 + 1, y + 7, z0 - 1, x1 + 1, y + 7, z1 + 1, wall, s);
        for (int z = z0 + 1; z < z1; z++) { pane(x1, y + 5, z); pane(x0 + 2, y + 5, z); }
        for (int x = x0 + 3; x < x1; x++) { pane(x, y + 5, z0); pane(x, y + 5, z1); if (x % 2 == 0) { pane(x, y + 1, z0); pane(x, y + 1, z1); } }
        // entrada por popa; una escala une máquinas, camareta y timonera
        v.fill(x0, y, c, x0, y + 1, c, B.AIR);
        for (int h = 2; h <= y + 3; h++) { v.set(x1 - 1, h, z0 + 1, B.f(LADDER, S)); if (h <= D) v.set(x1 - 1, h, z0, Works.STEEL); }
        m.bed(x0 + 1, y, z1 - 1, W); m.loot(x1 - 1, y, z1 - 1, "food"); m.loot(x1 - 2, y, z1 - 1, "harbor");
        v.set(x1 - 1, y + 4, c, "create:controls[facing=east]|lectern[facing=west]"); v.set(x1 - 1, y + 4, c + 1, "polished_deepslate_stairs[facing=west]"); v.set(x1 - 1, y + 4, c + 2, "polished_deepslate_stairs[facing=west]");
        m.loot(x0 + 3, y + 4, z1 - 1, "lookout");
        v.fill(x0 + 1, 2, c, x0 + 4, 3, c, "create:industrial_iron_block|iron_block"); v.set(x0, 2, c, "create:shaft[axis=x]|iron_bars");
        m.loot(x0 + 2, 2, c + 2, "workshop"); m.spawner(x1 + 2, 2, c, Mobs.Kind.WALKERS);
        v.fill(x1 - 3, y + 8, c, x1 - 3, y + 12, c, "iron_bars"); v.set(x1 - 3, y + 13, c, "lightning_rod");
        if (funnel) for (int h = 1; h < 9; h++) for (int z = c - 1; z <= c + 1; z += 2) v.set(x0 - 1, D + h, z, h > 6 ? "black_concrete" : "red_concrete");
        else v.fill(x0 + 1, y + 4, c, x0 + 1, y + 8, c, "black_concrete");
    }
}
