package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.plan.Dams.Kind;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Represa con su central. Coordenadas propias: u = a lo largo de la coronación (0 = centro del cauce), y = altura del mundo,
 * v = aguas abajo (0 = eje de la coronación en los estribos). En el volumen, el embalse queda al norte.
 */
public final class Dam {
    /** Capa del volumen en la que está v = 0. */
    public static final int ZC = 21;
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    /** Centro de la torre de escaleras y fondo de la nave de turbinas. */
    private static final int TU = 7, DEEP = 13;

    /**
     * Medidas. left y right = largo hacia cada lado, dentro ya de la ladera; crown = calzada de la coronación; floor = fondo del foso;
     * apron = medio ancho del foso; la, ra = hasta dónde llega la calzada.
     */
    public record Shape(int left, int right, int la, int ra, int crown, int sea, int floor, int apron, boolean arch, Kind kind) {
        /** Lo que el arco se adelanta hacia el embalse (negativo). */
        public int curve(int u) {
            if (!arch) return 0;
            double t = 2.0 * (u + la) / (la + ra) - 1, b = Math.min(11, (la + ra) / 9.0);
            return -(int) Math.round(b * Math.max(0, 1 - t * t));
        }

        /** Último v de hormigón a la altura y. */
        public int face(int u, int y) { return curve(u) + 3 + (int) (Math.max(0, crown - 4 - y) * (arch ? .2 : .6)); }

        /** Suelo de la central: el del foso, o por encima del agua si la presa está rota. */
        public int power() { return kind != Kind.BROKEN ? floor : crown - 1 - (crown - 2 - sea) / 4 * 4; }

        /** Primera fila de la nave de turbinas. */
        public int hall() { int m = -99; for (int u = -apron; u <= 4; u++) m = Math.max(m, face(u, power()) + 1); return m; }

        /** Dique de pie: donde acaba el foso. */
        public int weir() { return hall() + DEEP + 18; }

        /** Medio ancho del foso en lo alto de sus taludes, que es hasta donde hay que cerrar el paso al agua. */
        public int pit() { return apron + (int) Math.ceil((sea + 3 - floor) / 1.05); }

        public int depth() { return ZC + weir() + 6; }

        public int base() { return floor - 4; }
    }

    /** Cable k (0 a 2) del pórtico de la subestación. */
    public static int[] gantry(Shape s, int k) { return new int[]{-s.apron + 11 + (k - 1) * 5, s.power() + 9, s.hall() + DEEP + 8}; }

    /** El mismo cable en lo alto de la torre de escaleras. */
    public static int[] mast(Shape s, int k) { return new int[]{TU + (k - 1) * 4, s.crown + 9, s.curve(TU) + 6}; }

    private static final B.Mix CORE = B.mix("stone*3,andesite"), LIFT = B.mix("light_gray_concrete*26,andesite,light_gray_terracotta"), JOINT = B.mix("andesite*4,stone*2,polished_andesite"),
            DAMP = B.mix("stone*3,mossy_cobblestone*2,andesite*2,tuff*2,mossy_stone_bricks"), RING = B.mix("calcite*9,diorite*2,smooth_stone"), STAIN = B.mix("tuff*8,andesite*2,cobbled_deepslate"),
            MOSS = B.mix("mossy_cobblestone*3,mossy_stone_bricks*2,moss_block"), BROKEN = B.mix("cobblestone*4,cracked_stone_bricks*3,gravel,andesite*2,stone*2"), FLOOR = B.mix("light_gray_concrete*9,andesite*3,stone*2,cobblestone,mossy_cobblestone"),
            ROAD = B.mix("gray_concrete*9,cyan_terracotta*2,cobbled_deepslate,tuff"), HALL = B.mix("light_gray_concrete*22,light_gray_terracotta"), PIPE = B.mix("waxed_weathered_copper*4,waxed_oxidized_copper*2,waxed_exposed_copper");
    private static final String SHEET = "createdeco:industrial_iron_sheet_metal|iron_block", HULL = "createdeco:industrial_iron_hull|iron_block", RAIL = "createdeco:industrial_iron_catwalk_railing|iron_bars",
            BAR = "createdeco:industrial_iron_bars|iron_bars", MESH = "createdeco:industrial_iron_mesh_fence|iron_bars", BEAM = "create:metal_girder", PANE = "brown_stained_glass_pane";

    private final Shape s;
    private final Vox v;
    private final Rand r;
    private final Arch a;
    private final long seed;
    private final Theme theme;
    private final int A, C, F, P, base, units;

    public static Vox make(Shape s, long seed, Theme t) { return new Dam(s, seed, t).build(); }

    private Dam(Shape s, long seed, Theme t) {
        this.s = s; this.seed = seed; theme = t;
        A = s.apron; C = s.crown; F = s.floor; P = s.power(); base = s.base();
        v = new Vox(s.left + s.right + 1, C - base + 15, s.depth(), F - base);
        r = new Rand(seed);
        a = new Arch(v, r);
        a.style(Arch.CONCRETE[0], Arch.F_CONCRETE[0]);
        a.rooms.mess = .6;
        units = Math.min(4, (A - 8) / 7);
    }

    private int X(int u) { return u + s.left; }
    private int Y(int y) { return y - base; }
    private int Z(int w) { return w + ZC; }

    private void set(int u, int y, int w, BlockState b) { v.set(X(u), Y(y), Z(w), b); }
    private void set(int u, int y, int w, String b) { v.set(X(u), Y(y), Z(w), B.s(b)); }
    private void set(int u, int y, int w, B.Mix m) { v.set(X(u), Y(y), Z(w), m.at(seed, u, y, w)); }
    private void fill(int u0, int y0, int w0, int u1, int y1, int w1, String b) { v.fill(X(u0), Y(y0), Z(w0), X(u1), Y(y1), Z(w1), B.s(b)); }
    private void fill(int u0, int y0, int w0, int u1, int y1, int w1, B.Mix m) { v.fill(X(u0), Y(y0), Z(w0), X(u1), Y(y1), Z(w1), m, seed); }
    private boolean empty(int u, int y, int w) { return v.empty(X(u), Y(y), Z(w)); }
    private boolean solid(int u, int y, int w) { return v.solid(X(u), Y(y), Z(w)); }
    private int unit(int k) { return -A + 1 + 15 + 7 * k; }
    private boolean open(int u) { return u >= -s.la && u <= s.ra; }

    private Vox build() {
        body();
        apron();
        if (s.kind != Kind.BROKEN) spill();
        ribs();
        pipes();
        hall();
        yard();
        galleries();
        tower();
        for (int k = 0; k < units; k += Math.max(1, units - 1)) intake(unit(k));
        road();
        if (s.kind == Kind.BROKEN) breach();
        if (s.kind == Kind.CRACKED) { crack(-s.la / 2 - r.i(4), 3); crack(13 + r.i(5), 2); crack(s.ra * 3 / 4, 2); } else crack(-s.la * 2 / 3, 1);
        Finish.weather(v, r, .4);
        Finish.overgrow(v, r, .9 * FCConfig.GREEN.get(), theme);
        vines();
        doors();
        Finish.connect(v);
        return v;
    }

    /* ---------- muro ---------- */

    private void body() {
        for (int u = -s.left; u <= s.right; u++) {
            int c = s.curve(u);
            for (int y = base; y <= (open(u) ? C : C - 2); y++) {
                int f = s.face(u, y);
                for (int w = c - 3; w <= f; w++) set(u, y, w, w == c - 3 ? back(u, y) : w >= f - 1 ? front(u, y) : CORE.at(seed, u, y, w));
            }
        }
    }

    /** Cara del embalse: oscura bajo el agua, y con la marca pálida de cuando estuvo lleno. */
    private BlockState back(int u, int y) {
        if (y < s.sea) return DAMP.at(seed, u, y, 0);
        double full = C - 6 + Noise.n2(seed ^ 1, u * .08, 1) * 1.5;
        return y < full ? (y % 6 == 0 ? JOINT : RING).at(seed, u, y, 0) : front(u, y);
    }

    private BlockState front(int u, int y) {
        double drip = Noise.n2(seed ^ 2, u * .5, y * .05), blot = Noise.fbm(seed ^ 3, u * .09, y * .11);
        if (y < C - 2 && drip > .8) return (blot > .5 && theme != Theme.DRY ? MOSS : STAIN).at(seed, u, y, 1);
        if (blot > .72) return STAIN.at(seed, u, y, 2);
        if (blot < .2) return BROKEN.at(seed, u, y, 3);
        return ((y - C) % 5 == 0 ? JOINT : LIFT).at(seed, u, y, 4);
    }

    /** Suelo del foso, o la plataforma de la central si está rota. */
    private void apron() {
        int v1 = s.weir() - 1, u1 = s.kind == Kind.BROKEN ? 11 : A;
        for (int u = -A; u <= u1; u++) for (int w = s.face(u, P) + 1; w <= (P == F ? v1 : s.hall() + DEEP + 14); w++) for (int y = base; y <= P; y++) set(u, y, w, y == P ? FLOOR : y > P - 3 || w > v1 - 3 ? LIFT : CORE);
        // el hueco entre el muro y la nave es macizo
        for (int u = -A; u <= 4; u++) for (int y = P + 1; y <= P + 9; y++) for (int w = s.face(u, y) + 1; w < s.hall(); w++) set(u, y, w, LIFT);
    }

    /** Aliviadero: vanos con compuerta bajo la calzada y rampa por la cara. */
    private void spill() {
        int n = Math.max(1, (A - 13) / 6), sill = C - 6;
        for (int b = 0; b <= n; b++) {
            int p = 13 + 6 * b;
            for (int u = p; u < p + 2; u++) {
                int c = s.curve(u);
                for (int y = F + 1; y <= C - 1; y++) for (int w = s.face(u, y); w <= s.face(u, y) + 2; w++) set(u, y, w, y % 5 == 0 ? JOINT : LIFT);
                for (int y = sill; y <= C + 2; y++) for (int w = c - 5; w <= c - 3; w++) if (y > sill + 1 || w > c - 5) set(u, y, w, LIFT);
            }
            set(p, C + 3, s.curve(p) - 4, HULL); set(p + 1, C + 3, s.curve(p + 1) - 4, B.f("create:encased_fan|iron_block", Direction.UP));
            if (b == n) break;
            int state = r.i(4); // cerrada, a medias, abierta o arrancada
            for (int u = p + 2; u < p + 6; u++) {
                int c = s.curve(u);
                for (int w = c - 3; w <= c + 3; w++) for (int y = sill + 1; y < C; y++) set(u, y, w, B.AIR);
                for (int y = F + 1; y <= sill; y++) for (int w = s.face(u, y) - 1; w <= s.face(u, y); w++) if (w > c + 1) set(u, y, w, Noise.n2(seed ^ 7, u * .8, y * .08) > .6 && theme != Theme.DRY ? MOSS : JOINT);
                for (int y = sill + 1; y < C - 1; y++) if (state == 0 || state == 1 && y > sill + 2 || state == 2 && y > sill + 3 || state == 3 && u < p + 4 && y < sill + 3) set(u, y, c - 2, SHEET);
                if (state != 3) set(u, C - 1, c - 2, BEAM + "[axis=x,x=true,z=false]|iron_block");
                // cuenco al pie, con el agua que quedó
                for (int w = s.face(u, F) + 1; w <= s.face(u, F) + 6; w++) set(u, F, w, "water");
            }
        }
    }

    /** Contrafuertes en la cara de aguas abajo. */
    private void ribs() {
        if (s.arch) return;
        for (int u = -s.la; u <= s.ra; u++) {
            if (Math.floorMod(u, 11) > 1 || u >= 3 && u <= A + 3) continue;
            for (int y = base; y <= C - 4; y++) for (int w = s.face(u, y) + 1; w <= s.face(u, y) + 2; w++) if (empty(u, y, w)) set(u, y, w, y % 5 == 0 ? JOINT : LIFT);
        }
    }

    /** Tuberías forzadas que bajan por la cara hasta la central. */
    private void pipes() {
        for (int k = 0; k < units; k++) for (int u = unit(k) - 1; u <= unit(k) + 1; u++) for (int y = P + 10; y <= C - 6; y++) {
            int f = s.face(u, y);
            for (int w = f + 1; w <= f + 3; w++) if (y < C - 6 || w == f + 1) set(u, y, w, (y - P) % 6 == 0 ? B.s(HULL) : PIPE.at(seed, u, y, w));
        }
    }

    /* ---------- central ---------- */

    private void hall() {
        int u0 = -A + 1, u1 = 4, w0 = s.hall(), w1 = w0 + DEEP, top = P + 10, part = u0 + 9;
        a.air(X(u0), Y(P + 1), Z(w0), X(u1), Y(top), Z(w1));
        v.walls(X(u0), Y(P + 1), Z(w0), X(u1), Y(top), Z(w1), HALL, seed);
        fill(u0, P, w0, u1, P, w1, B.mix("polished_andesite*8,andesite,smooth_stone"));
        // pilares y ventanales
        for (int u = u0; u <= u1; u++) {
            int m = Math.floorMod(u - u0, 5);
            if (m == 0) { for (int y = P + 1; y <= top; y++) set(u, y, w1 + 1, JOINT); continue; }
            for (int y = P + 4; y <= P + 8; y++) if (u < u1) set(u, y, w1, Rand.at(seed ^ 9, u, y) < .38 ? B.AIR : B.s("create:industrial_iron_window|glass"));
        }
        for (int w = w0 + 2; w < w1 - 1; w++) if ((w - w0) % 4 != 1) for (int y = P + 5; y <= P + 8; y++) { if (Rand.at(seed ^ 9, w, y) > .4) set(u1, y, w, "create:industrial_iron_window|glass"); else set(u1, y, w, B.AIR); set(u0, y, w, Rand.at(seed ^ 9, w, y + 40) > .4 ? B.s("create:industrial_iron_window|glass") : B.AIR); }
        // cubierta con claraboyas y peto
        for (int u = u0 - 1; u <= u1; u++) for (int w = w0; w <= w1 + 1; w++) {
            boolean rim = u == u0 - 1 || u == u1 || w == w1 + 1, sky = u > part + 1 && u < u1 - 1 && Math.abs(w - w0 - 7) < 2 && Math.floorMod(u - u0, 5) != 0;
            set(u, top + 1, w, sky ? Rand.at(seed ^ 10, u, w) < .4 ? B.AIR : B.s("create:framed_glass|glass") : JOINT.at(seed, u, top, w));
            if (rim) set(u, top + 2, w, "smooth_stone_slab");
            else if (!sky) set(u, top, w, "smooth_stone");
        }
        // entradas: portón al patio y puerta junto a la torre
        int g = part + 4;
        for (int u = g; u < g + 4; u++) for (int y = P + 1; y <= P + 4; y++) { set(u, y, w1, B.AIR); set(u, y, w1 + 1, B.AIR); }
        for (int u = g; u < g + 4; u++) if (r.chance(.6)) set(u, P + 4, w1, "createdeco:industrial_iron_sheet_slab[type=top]|smooth_stone_slab[type=top]");
        for (int w = w0 + 4; w < w0 + 7; w++) for (int y = P + 1; y <= P + 3; y++) set(u1, y, w, B.AIR);
        a.rooms.wood = "spruce";
        a.sign(X(g - 1), Y(P + 3), Z(w1 + 2), S, "black", false, "CENTRAL", "HIDROELECTRICA", "SALA DE", "TURBINAS");
        a.sign(X(g + 4), Y(P + 3), Z(w1 + 2), S, "red", false, "PELIGRO", "ALTA TENSION", "NO PASAR");
        // ala de control: taller abajo, sala con vistas a la nave arriba
        v.fill(X(part), Y(P + 1), Z(w0 + 1), X(part), Y(top - 1), Z(w1 - 1), HALL, seed);
        fill(u0 + 1, P + 5, w0 + 1, part - 1, P + 5, w1 - 1, "polished_andesite");
        for (int w = w0 + 5; w <= w1 - 2; w++) for (int y = P + 7; y <= P + 8; y++) set(part, y, w, Rand.at(seed ^ 11, w, y) < .3 ? "air" : "create:framed_glass|glass");
        for (int y = P + 1; y <= P + 3; y++) for (int w = w0 + 7; w <= w0 + 8; w++) { set(part, y, w, B.AIR); a.rooms.keepOpen(X(part), Z(w)); }
        for (int y = P + 6; y <= P + 7; y++) for (int w = w0 + 1; w <= w0 + 2; w++) { set(part, y, w, B.AIR); a.rooms.keepOpen(X(part), Z(w)); }
        a.rooms.furnish("workshop", X(u0 + 1), Z(w0 + 1), X(part - 1), Z(w1 - 1), Y(P + 1), 4);
        for (int w = w0 + 5; w <= w1 - 2; w++) {
            set(part - 1, P + 6, w, "polished_deepslate_stairs[facing=east,half=bottom]");
            if (w % 2 == 0 && r.chance(.7)) set(part - 1, P + 7, w, "lever[face=floor,facing=west]");
            if (w % 3 == 0) set(part - 3, P + 6, w, "create:black_seat|spruce_stairs[facing=west]");
        }
        a.rooms.furnish("server", X(u0 + 1), Z(w0 + 5), X(part - 5), Z(w1 - 1), Y(P + 6), 4);
        a.rooms.loot(X(u0 + 1), Y(P + 6), Z(w0 + 1), "dam_control", Direction.UP);
        a.rooms.loot(X(part - 1), Y(P + 6), Z(w1 - 1), "dam_control", Direction.UP);
        if (r.chance(.6)) a.rooms.spawner(X(part - 4), Y(P + 6), Z(w0 + 3), Mobs.Kind.WALKERS);
        // escalera de la nave al control, pegada al muro
        for (int k = 0; k < 4; k++) for (int w = w0 + 1; w <= w0 + 2; w++) {
            int u = part + 6 - k;
            for (int y = P + 1; y <= P + k; y++) set(u, y, w, "smooth_stone");
            set(u, P + 1 + k, w, "stone_brick_stairs[facing=west]");
        }
        for (int u = part + 1; u <= part + 2; u++) for (int w = w0 + 1; w <= w0 + 2; w++) { set(u, P + 5, w, "smooth_stone"); set(u, P + 4, w, "smooth_stone"); }
        for (int u = part + 1; u <= part + 2; u++) set(u, P + 6, w0 + 3, RAIL);
        for (int k = 0; k < units; k++) turbine(unit(k), w0 + 7, k == units - 1);
        // puente grúa
        for (int u = part + 1; u < u1; u++) { set(u, P + 8, w0 + 1, BEAM + "[axis=x,x=true,z=false]|iron_bars"); set(u, P + 8, w1 - 1, BEAM + "[axis=x,x=true,z=false]|iron_bars"); }
        int cr = unit(units - 1) - 3;
        for (int w = w0 + 1; w < w1; w++) { set(cr, P + 9, w, SHEET); if (w == w0 + 7) { for (int y = P + 7; y <= P + 8; y++) set(cr, y, w, "chain"); set(cr, P + 6, w, "iron_trapdoor[half=top]"); } }
        for (int u = part + 3; u < u1; u += 6) if (empty(u, P + 9, w0 + 4)) set(u, P + 9, w0 + 4, "createdeco:yellow_iron_lamp[facing=down,lit=" + r.chance(.15) + "]|lantern[hanging=true]");
        a.rooms.loot(X(u1 - 1), Y(P + 1), Z(w0 + 1), "dam", Direction.UP);
        a.rooms.loot(X(u1 - 1), Y(P + 1), Z(w0 + 2), "industrial", Direction.UP);
        a.rooms.loot(X(u1 - 1), Y(P + 1), Z(w1 - 1), "dam", Direction.UP);
        a.rooms.spawner(X(part + 2), Y(P + 1), Z(w1 - 1), Mobs.Kind.WALKERS);
        for (int k = 0; k < 14; k++) { int u = r.i(part + 1, u1 - 1), w = r.i(w0 + 3, w1 - 1); if (empty(u, P + 1, w) && empty(u, P + 2, w)) set(u, P + 1, w, r.pick("cobblestone_slab", "gravel", "light_gray_carpet", "moss_carpet", "cobweb", "stone_button[face=floor]")); }
    }

    /** Generador sobre su turbina. Uno queda desmontado, con la rueda a la vista. */
    private void turbine(int u, int w, boolean bare) {
        for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) {
            double d = Math.hypot(i, j);
            if (d > 3.2) continue;
            if (d > 2.3) { set(u + i, P, w + j, "yellow_concrete"); continue; }
            if (bare) {
                set(u + i, P, w + j, d < 1.5 ? "polished_deepslate" : "smooth_stone");
                if (d > 1.5 && r.chance(.8)) set(u + i, P + 1, w + j, "createdeco:industrial_iron_sheet_slab|smooth_stone_slab");
                continue;
            }
            for (int y = P + 1; y <= P + 3; y++) set(u + i, y, w + j, y == P + 2 && d > 1.9 ? B.s("waxed_oxidized_cut_copper") : B.s(d > 1.9 ? HULL : SHEET));
            if (d > .5) set(u + i, P + 4, w + j, "createdeco:industrial_iron_sheet_slab|smooth_stone_slab");
        }
        if (bare) set(u, P + 1, w, "create:water_wheel[facing=up]|spruce_fence");
        else { set(u, P + 4, w, "create:shaft[axis=y]|iron_bars"); set(u, P + 5, w, "create:flywheel[axis=y]|iron_bars"); }
        for (int j = s.hall() + 1; j < w - 2; j++) if (empty(u, P + 1, j)) { set(u, P + 1, j, PIPE); if (j == s.hall() + 1) for (int y = P + 2; y <= P + 4; y++) set(u, y, j, PIPE); }
    }

    /** Subestación: transformadores bajo un pórtico, con su valla. */
    private void yard() {
        int u0 = -A + 1, u1 = 3, w0 = s.hall() + DEEP + 4, w1 = s.hall() + DEEP + 13;
        for (int u = u0; u <= u1; u++) for (int w = w0; w <= w1; w++) {
            if (u > u0 && u < u1 && w > w0 && w < w1) { set(u, P, w, B.mix("gravel*5,andesite*2,coarse_dirt")); continue; }
            double n = Noise.n2(seed ^ 12, (u + w) * .25, u > w ? 1 : 5);
            if (n > .74 || w == w0 && u >= -A + 14 && u <= -A + 17) continue;
            boolean post = (u + w) % 5 == 0;
            for (int y = P + 1; y <= P + (n < .6 ? 3 : 2); y++) set(u, y, w, post ? "polished_deepslate_wall" : MESH);
        }
        int[] g = gantry(s, 1);
        gear(v, X(g[0]), Y(P), Z(g[2]));
        a.rooms.loot(X(u1 - 1), Y(P + 1), Z(w1 - 1), "industrial", Direction.UP);
        if (r.chance(.5)) a.rooms.spawner(X(u1 - 2), Y(P + 1), Z(w0 + 2), Mobs.Kind.WALKERS);
    }

    /** Tres transformadores bajo su pórtico. (x,y,z) = suelo en el centro. Los cables salen a y + 9. */
    private static void gear(Vox v, int x, int y, int z) {
        for (int k = -1; k <= 1; k++) {
            int u = x + 5 * k;
            v.fill(u - 1, y, z - 2, u + 1, y, z + 2, "smooth_stone");
            v.fill(u - 1, y + 1, z - 1, u + 1, y + 2, z + 1, HULL);
            v.fill(u - 1, y + 3, z - 1, u + 1, y + 3, z + 1, "smooth_stone_slab");
            for (int j = -2; j <= 2; j += 4) for (int i = -1; i <= 1; i++) for (int h = 1; h <= 2; h++) v.set(u + i, y + h, z + j, BAR);
            v.set(u, y + 3, z, HULL); v.set(u, y + 4, z, PANE); v.set(u, y + 5, z, "lightning_rod");
            for (int h = 6; h <= 9; h++) if (k != 0 || h > 7) v.set(u, y + h, z, "chain");
            v.set(u, y + 10, z, PANE);
        }
        for (int f = -1; f <= 1; f += 2) for (int h = 1; h <= 11; h++) v.set(x + 8 * f, y + h, z, h == 1 ? "smooth_stone" : BEAM + "[axis=y,x=" + (h == 11) + ",z=false,top=true,bottom=true]|iron_bars");
        for (int i = -7; i <= 7; i++) v.set(x + i, y + 11, z, BEAM + "[axis=x,x=true,z=false]|iron_bars");
    }

    /* ---------- subestación junto a la ciudad ---------- */

    public static final int SW = 25, SD = 18;

    /** Enganche k de la subestación, desde su esquina; la altura, sobre el suelo. */
    public static int[] port(int k) { return new int[]{12 + (k - 1) * 5, 9, 9}; }

    /** Recinto vallado con el pórtico y una caseta de mandos. */
    public static Vox substation(Rand r, Theme th) {
        Vox v = new Vox(SW, 14, SD, 1);
        Arch a = new Arch(v, r);
        a.style(Arch.CONCRETE[2], Arch.F_CONCRETE[0]);
        long s = a.seed;
        for (int x = 0; x < SW; x++) for (int z = 0; z < SD; z++) {
            boolean rim = x == 0 || z == 0 || x == SW - 1 || z == SD - 1;
            v.set(x, 1, z, Noise.fbm(s, x * .17, z * .17) > .62 ? B.s(th == Theme.DRY ? "coarse_dirt" : "grass_block") : B.mix("gravel*6,andesite*2,coarse_dirt*2,smooth_stone").at(s, x, 1, z));
            double n = Noise.n2(s ^ 5, (x + z) * .22, x > z ? 1 : 7);
            if (!rim || n > .78 || z == 0 && x > 1 && x < 6) continue;
            for (int y = 2; y <= (n < .6 ? 4 : 3); y++) v.set(x, y, z, (x + z) % 6 == 0 ? "polished_deepslate_wall" : MESH);
        }
        gear(v, 12, 1, 9);
        v.walls(16, 1, 2, 22, 5, 6, a.wall, s); a.air(17, 2, 3, 21, 4, 5); v.fill(17, 1, 3, 21, 1, 5, "smooth_stone"); v.fill(16, 5, 2, 22, 5, 6, a.trim, s);
        v.door(16, 2, 4, "iron_door", W, true, false); a.rooms.keepOpen(16, 4);
        a.rooms.furnish("server", 17, 3, 21, 5, 2, 3);
        if (v.empty(21, 2, 5)) a.rooms.loot(21, 2, 5, "electronics");
        a.rooms.loot(22, 2, 15, "industrial", Direction.UP);
        a.sign(15, 3, 3, W, "red", false, "SUBESTACION", "ALTA TENSION", "NO PASAR");
        if (r.chance(.6)) a.rooms.spawner(19, 2, 13, Mobs.Kind.WALKERS);
        Finish.weather(v, r, .6);
        Finish.overgrow(v, r, FCConfig.GREEN.get(), th);
        Finish.connect(v);
        return v;
    }

    /* ---------- dentro del muro ---------- */

    private void galleries() {
        // la baja va hacia los dos lados de la torre; la alta recorre casi toda la presa
        tunnel(-A - 8, A + 8, F, 0);
        if (C - F >= 23) tunnel(-s.la + 14, s.ra - 14, C - 12, 1);
    }

    private void tunnel(int u0, int u1, int y, int salt) {
        for (int u = u0; u <= u1; u++) {
            int c = s.curve(u);
            for (int w = c; w <= c + 2; w++) {
                boolean end = u == u0 || u == u1;
                if (!end) { set(u, y, w, B.mix("smooth_stone*4,stone*3,andesite,cobblestone,mossy_cobblestone")); for (int k = 1; k <= 3; k++) set(u, y + k, w, B.AIR); }
            }
            // lo que envuelve la galería, por si la cara queda muy cerca
            for (int w = c + 3; w <= c + 4; w++) for (int k = 0; k <= 4; k++) if (empty(u, y + k, w) && w <= Math.max(s.face(u, y + k), c + 3)) set(u, y + k, w, LIFT);
            if (u == u0 || u == u1) continue;
            double q = Rand.at(seed ^ 20 + salt, u, y);
            if (Math.floorMod(u, 8) == 0) set(u, y + 3, c + 1, "createdeco:yellow_iron_lamp[facing=down,lit=" + (q < .25) + "]|lantern[hanging=true]");
            else if (q < .1) set(u, y + 3, c + (q < .05 ? 0 : 2), "cobweb");
            else if (q < .17) set(u, y + 1, c + 2, "cobblestone_slab");
            if (Math.floorMod(u, 8) != 0 && s.curve(u + 1) == c && s.curve(u - 1) == c) set(u, y + 3, c, "create:shaft[axis=x]|iron_bars");
        }
        for (int f = -1; f <= 1; f += 2) {
            int u = f < 0 ? u0 + 1 : u1 - 1;
            a.rooms.loot(X(u), Y(y + 1), Z(s.curve(u) + 1), salt == 0 ? "dam" : f < 0 ? "military" : "tools", Direction.UP);
            if (salt == 0 || f > 0) a.rooms.loot(X(u), Y(y + 1), Z(s.curve(u)), "storage", Direction.UP);
        }
        int m = salt == 0 ? u1 - 7 : u0 + 9;
        a.rooms.spawner(X(m), Y(y + 1), Z(s.curve(m) + 2), salt == 0 ? Mobs.Kind.SEWER : Mobs.Kind.WALKERS);
        if (salt == 1) { a.rooms.bed(X(u0 + 4), Y(y + 1), Z(s.curve(u0 + 4)), E); set(u0 + 6, y + 1, s.curve(u0 + 6), "campfire[lit=false]"); a.rooms.loot(X(u0 + 7), Y(y + 1), Z(s.curve(u0 + 7)), "camp", Direction.UP); }
    }

    /** Vueltas de la escalera: norte, este, sur y oeste en los índices pares. */
    private static final int[][] TURN = {{0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}};

    /** Torre de escaleras de la coronación al foso, con salida a las galerías y a la central. */
    private void tower() {
        int c = s.curve(TU), w = c + 6;
        for (int y = F - 1; y <= C + 5; y++) for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) {
            boolean wall = Math.abs(i) == 2 || Math.abs(j) == 2;
            if (y == C + 5 || y < F + 1) set(TU + i, y, w + j, y == C + 5 ? JOINT : FLOOR); else if (wall) set(TU + i, y, w + j, Math.abs(i) == 2 && Math.abs(j) == 2 ? JOINT : LIFT); else set(TU + i, y, w + j, i == 0 && j == 0 ? B.s("polished_andesite") : B.AIR);
        }
        for (int i = 0; i <= 2 * (C - F); i++) { // baja medio bloque por paso
            int[] o = TURN[i % 8];
            int h = 2 * C - i, y = Math.floorDiv(h + 1, 2);
            if (y <= F) break;
            set(TU + o[0], y, w + o[1], h % 2 == 0 ? "smooth_stone" : "smooth_stone_slab");
        }
        for (int y = C + 1; y <= C + 4; y++) set(TU, y, w, B.AIR);
        set(TU, C, w, "smooth_stone"); set(TU - 1, C, w - 1, "smooth_stone"); set(TU - 1, C, w, B.AIR);
        // puertas al norte: calzada y galerías
        for (int j = 3; j <= 4; j++) for (int k = 1; k <= 2; k++) { set(TU, C + k, c + j, B.AIR); set(TU, F + k, c + j, B.AIR); if (C - F >= 23) set(TU, C - 12 + k, c + j, B.AIR); }
        // al este, a la altura de la central; dentro del muro sigue en un pasillo hasta la cara
        for (int k = 1; k <= 3; k++) if (k < 3 || P != F) set(TU + 2, P + k, w, B.AIR);
        for (int u = TU + 3; u <= TU + 4; u++) for (int z = w - 1; z <= s.face(u, P) + 3; z++) for (int k = 1; k <= 3; k++) { if (k == 1 && empty(u, P, z)) set(u, P, z, FLOOR); set(u, P + k, z, B.AIR); }
        // ventanas y luz
        for (int y = P + 7; y < C + 4; y += 5) if (s.face(TU, y) < w + 2) { set(TU, y, w + 2, BAR); set(TU, y + 1, w + 2, BAR); }
        for (int k = 2; k <= 3; k++) { set(TU, C + k, w + 2, BAR); set(TU + 2, C + k, w, BAR); set(TU - 2, C + k, w, BAR); }
        a.rooms.wood = "spruce";
        a.sign(X(TU + 1), Y(C + 2), Z(c + 3), N, "black", false, "GALERIAS", "Y CENTRAL", "SOLO PERSONAL");
        // castillete del tendido
        for (int f = -1; f <= 1; f += 2) for (int y = C + 6; y <= C + 11; y++) set(TU + 5 * f, y, w, y == C + 6 ? "smooth_stone" : BEAM + "[axis=y,x=" + (y == C + 11) + ",z=false,top=true,bottom=true]|iron_bars");
        for (int i = -5; i <= 5; i++) { set(TU + i, C + 5, w, JOINT); if (Math.abs(i) < 5) set(TU + i, C + 11, w, BEAM + "[axis=x,x=true,z=false]|iron_bars"); }
        for (int k = 0; k < 3; k++) { int[] q = mast(s, k); set(q[0], C + 10, w, PANE); }
    }

    /** La maleza no puede cerrar los pasos. */
    private void doors() {
        int c = s.curve(TU);
        for (int[] o : TURN) for (int y = F + 1; y <= C + 4; y++) {
            BlockState b = v.get(X(TU + o[0]), Y(y), Z(c + 6 + o[1]));
            if (b != null && (b.is(net.minecraft.tags.BlockTags.LEAVES) || b.is(net.minecraft.world.level.block.Blocks.VINE))) set(TU + o[0], y, c + 6 + o[1], B.AIR);
        }
        for (int k = 1; k <= 2; k++) {
            for (int j = 1; j <= 5; j++) { set(TU, C + k, c + j, B.AIR); if (j == 3 || j == 4) { set(TU, F + k, c + j, B.AIR); if (C - F >= 23) set(TU, C - 12 + k, c + j, B.AIR); } }
            for (int u = TU + 2; u <= TU + 5; u++) set(u, P + k, c + 6, B.AIR);
            for (int u = 3; u <= 5; u++) set(u, P + k, s.hall() + 5, B.AIR);
        }
    }

    /** Torre de toma en el embalse, con la caseta de sus compuertas. */
    private void intake(int u) {
        int c = s.curve(u), w = c - 6;
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) {
            boolean wall = Math.abs(i) == 2 || Math.abs(j) == 2, corner = Math.abs(i) == 2 && Math.abs(j) == 2;
            for (int y = base; y <= C + 5; y++) {
                if (y > C && y < C + 5 && !wall) { set(u + i, y, w + j, B.AIR); continue; }
                boolean grate = j == -2 && Math.abs(i) < 2 && y > s.sea && y < C - 3 && y % 5 != 0;
                set(u + i, y, w + j, grate ? B.s(BAR) : y < s.sea ? DAMP.at(seed, u + i, y, j) : corner ? JOINT.at(seed, u + i, y, j) : back(u + i + j, y));
            }
        }
        for (int j = -2; j <= 3; j++) for (int i = -3; i <= 3; i++) if (Math.abs(i) == 3 || j == -2 || j == 3) { int z = w + (j == -2 ? -3 : j); if (z < c - 3) set(u + i, C + 5, z, "smooth_stone_slab[type=top]"); }
        for (int y = C + 1; y <= C + 2; y++) for (int z = c - 4; z <= c - 3; z++) set(u, y, z, B.AIR);
        for (int f = -1; f <= 1; f += 2) for (int y = C + 2; y <= C + 3; y++) set(u + 2 * f, y, w, r.chance(.4) ? "air" : "create:industrial_iron_window|glass");
        set(u - 1, C + 1, w - 1, HULL); set(u - 1, C + 2, w - 1, "create:hand_crank[facing=up]|lever[face=floor]"); set(u, C + 1, w - 1, "create:andesite_casing|smooth_stone"); set(u, C + 2, w - 1, "redstone_lamp");
        a.rooms.loot(X(u + 1), Y(C + 1), Z(w - 1), "dam", Direction.UP);
    }

    /* ---------- coronación ---------- */

    private void road() {
        for (int u = -s.la; u <= s.ra; u++) {
            int c = s.curve(u);
            boolean tower = u >= TU - 1 && u <= TU + 1, end = u < -s.la + 5 || u > s.ra - 5;
            for (int w = c - 3; w <= c + 3; w++) {
                boolean rim = Math.abs(w - c) == 3;
                double worn = Noise.fbm(seed ^ 30, u * .14, w * .2);
                set(u, C, w, rim ? JOINT.at(seed, u, C, w) : worn > .7 ? B.mix("gravel*2,coarse_dirt,cobblestone").at(seed, u, C, w) : ROAD.at(seed, u, C, w));
                if (w == c && Math.floorMod(u, 6) < 3 && worn < .6) set(u, C, w, "yellow_terracotta");
                for (int k = 1; k <= 5; k++) if (!rim || k > 2 || empty(u, C + k, w)) if (!solid(u, C + k, w) || !rim) set(u, C + k, w, B.AIR);
            }
            if (end) continue;
            for (int f = -1; f <= 1; f += 2) {
                int w = c + 3 * f;
                boolean door = f > 0 && u == TU || f < 0 && intakeAt(u);
                double n = Noise.n2(seed ^ 31, u * .2, f);
                if (door || n > .82 || !empty(u, C + 1, w)) continue;
                set(u, C + 1, w, Math.floorMod(u, 7) == 0 ? B.s("smooth_stone") : B.s("stone_brick_wall"));
                if (Math.floorMod(u, 14) == 0 && !tower) { for (int k = 2; k <= 4; k++) set(u, C + k, w, "polished_deepslate_wall"); set(u, C + 5, w, "createdeco:yellow_iron_lamp[facing=up,lit=" + r.chance(.08) + "]|lantern"); }
            }
        }
        // restos de un control
        int b = -s.la + 9, c = s.curve(b);
        for (int w = c - 2; w <= c + 1; w++) set(b, C + 1, w, r.chance(.5) ? "stone_brick_wall" : "orange_concrete");
    }

    private boolean intakeAt(int u) { for (int k = 0; k < units; k += Math.max(1, units - 1)) if (unit(k) == u) return true; return false; }

    /* ---------- daños ---------- */

    /** Grieta que baja por la cara y se come la calzada donde empieza. */
    private void crack(int u, int deep) {
        double x = u;
        for (int y = C + 1; y > P + 11 || y > F && x > A; y--) {
            x += (Rand.at(seed ^ 40, u, y) - .5) * 2.4;
            int half = deep > 1 && Noise.n2(seed ^ 41, u, y * .3) > .5 ? 1 : 0;
            for (int i = -half - 1; i <= half + 1; i++) {
                int q = (int) Math.round(x) + i;
                if (q <= -s.la || q >= s.ra || q > 2 && q < 12) continue;
                int f = s.face(q, y);
                if (Math.abs(i) > half) { if (solid(q, y, f)) set(q, y, f, BROKEN); continue; }
                for (int w = f; w > f - deep; w--) if (y > C - 4 || w > s.curve(q) + 2) { if (empty(q, y, w)) continue; set(q, y, w, w == f - deep + 1 && y < C ? BROKEN.at(seed, q, y, w) : B.AIR); }
            }
        }
        int at = (int) Math.round(x);
        for (int i = -5; i <= 5; i++) for (int w = 1; w < 7; w++) { // cascotes al pie
            int q = at + i, z = s.face(q, F) + w;
            double h = 3 * deep / 2.0 - Math.hypot(i, w - 1) * .7 + Rand.at(seed ^ 42, q, w);
            if (Math.abs(q) <= A && q > 10) for (int y = F + 1; y <= F + h; y++) if (empty(q, y, z)) set(q, y, z, BROKEN);
        }
    }

    /** Tramo que se llevó el agua: por ahí pasa ahora el río. */
    private void breach() {
        int at = A - 6;
        for (int u = at - 14; u <= at + 14; u++) {
            double cut = s.sea - 3 + Math.max(0, Math.abs(u - at) - 4) * (C - s.sea) / 6.0 + (Rand.at(seed ^ 50, u, 0) - .5) * 3;
            for (int w = s.curve(u) - 5; w <= s.face(u, base) + 4; w++) for (int y = base; y < C + 15; y++) {
                double c = cut + (Rand.at(seed ^ 51, u, y, w) - .5) * 2 + Math.max(0, w - s.curve(u)) * .15;
                if (y > c) { if (v.get(X(u), Y(y), Z(w)) != null) v.set(X(u), Y(y), Z(w), (BlockState) null); }
                else if (y > c - 2 && solid(u, y, w)) set(u, y, w, BROKEN);
            }
            // armaduras al aire y escombro aguas abajo
            if (cut > s.sea + 2 && cut < C && Rand.at(seed ^ 52, u, 1) < .5) for (int k = 1; k <= 3; k++) set(u, (int) cut + k, s.curve(u) + (u & 1), "iron_bars");
        }
        for (int k = 0; k < 9; k++) {
            int cu = at + r.i(-9, 10), cw = s.face(at, F) + r.i(3, 18), q = r.i(1, 3), h = s.sea + r.i(-3, 2);
            if (cu < 14) continue;
            for (int i = -q; i <= q; i++) for (int j = -q; j <= q; j++) if (Math.hypot(i, j) < q + .4) for (int y = base; y <= h - Math.hypot(i, j) + Rand.at(seed, i, k, j); y++) set(cu + i, y, cw + j, y > h - 3 ? BROKEN : CORE);
        }
    }

    /** Enredaderas y matas por las dos caras. */
    private void vines() {
        if (theme == Theme.DRY) return;
        double g = Math.min(1.5, theme.green * FCConfig.GREEN.get());
        BlockState down = B.s("vine[north=true]"), up = B.s("vine[south=true]");
        BlockState[] leaf = {B.s("oak_leaves[persistent=true]"), B.s("azalea_leaves[persistent=true]")};
        int low = s.kind == Kind.BROKEN ? s.sea + 1 : F + 1;
        for (int u = -s.la; u <= s.ra; u++) {
            double n = Noise.n2(seed ^ 60, u * .33, 1) + Noise.n2(seed ^ 61, u * .09, 2) * .6;
            int from = C - (int) (Rand.at(seed ^ 62, u, 0) * 8), len = (int) ((n - .75 + g * .25) * 40);
            for (int y = from; y > from - len && y >= low; y--) hang(u, y, s.face(u, y) + 1, -1, down, leaf);
            for (int y = from; y > from - len / 2 && y > s.sea; y--) hang(u, y, s.curve(u) - 4, 1, up, leaf);
            // matas en las juntas
            for (int y = low; y < C - 1; y++) if (Rand.at(seed ^ 63, u, y) < .012 * g) for (int i = 0; i < 2; i++) for (int k = 0; k < 2; k++) hang(u + i, y - k, s.face(u + i, y - k) + 1, -1, leaf[1], leaf);
        }
    }

    private void hang(int u, int y, int w, int to, BlockState vine, BlockState[] leaf) {
        if (!empty(u, y, w) || !solid(u, y, w + to)) return;
        set(u, y, w, Rand.at(seed ^ 64, u, y, w) < .1 ? leaf[Math.floorMod(u, 2)] : vine);
    }
}
