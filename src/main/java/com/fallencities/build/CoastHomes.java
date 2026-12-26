package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Casas de la ciudad costera: estrechas, adosadas y de colores, con tejas, contraventanas, balcones y soportales. La fachada de la calle está en la fila
 * {@link #M} y por detrás pueden bajar varias plantas más, que asoman a la calle de abajo. La capa 0 es el suelo de la planta más baja.
 */
public final class CoastHomes {
    /** Filas libres por delante y por detrás de la casa: balcones, toldos y aleros. */
    public static final int M = 2, H = 4;
    public static final int HOME = 0, SHOP = 1, BAR = 2, PORCH = 3, PALACE = 4, TOWER = 5, TERRACE = 6, RUIN = 7;

    /** door = columna de la puerta; down, plantas bajo la de la calle; left y right, si ese costado queda a la vista; aft, si detrás hay por dónde salir. */
    public record Plan(int kind, int w, int d, int down, int up, int door, boolean left, boolean right, boolean aft) {}

    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    /** Muro, molduras, zócalo, contraventanas y losa. */
    private static final String[][] LOOK = {
            {"yellow_terracotta*7,orange_terracotta", "smooth_sandstone", "warped", "smooth_sandstone_slab"},
            {"smooth_sandstone*6,cut_sandstone", "white_terracotta", "waxed_oxidized_copper", "smooth_quartz_slab"},
            {"white_concrete*6,calcite*2", "smooth_sandstone", "warped", "smooth_sandstone_slab"},
            {"white_terracotta*7,calcite", "terracotta", "spruce", "brick_slab"},
            {"terracotta*6,orange_terracotta", "smooth_sandstone", "warped", "smooth_sandstone_slab"},
            {"prismarine_bricks", "smooth_quartz", "spruce", "smooth_quartz_slab"},
            {"red_terracotta*7,terracotta", "smooth_sandstone", "warped", "smooth_sandstone_slab"},
            {"end_stone_bricks*6,sandstone", "polished_diorite", "mangrove", "polished_diorite_slab"},
            {"pink_terracotta*6,terracotta", "white_concrete", "warped", "smooth_quartz_slab"},
            {"orange_terracotta*6,yellow_terracotta", "white_terracotta", "dark_oak", "smooth_sandstone_slab"},
            {"cobblestone*3,stone*2,andesite*2,stone_bricks", "stone_bricks", "spruce", "stone_brick_slab"}};
    private static final String[][] TILES = {{"brick", "brick", "brick", "granite"}, {"brick", "brick", "mangrove", "brick"}, {"acacia", "acacia", "granite", "acacia"}, {"brick", "mud_brick", "brick", "granite"}};
    private static final String BASE = "stone_bricks*4,cobblestone*3,andesite*2,mossy_stone_bricks";
    private static final String[][] CLOTH = {{"red", "white"}, {"blue", "white"}, {"green", "white"}, {"orange", "white"}, {"cyan", "white"}, {"yellow", "white"}};
    private static final String[] BARS = {"BAR EL PUERTO", "TABERNA", "LA GAVIOTA", "CASA PEPA", "EL ANCLA", "BAR MARINA", "LA LONJA", "HELADOS"}, SHOPS = {"PAN", "ULTRAMARINOS", "REDES", "PESCADERIA", "RECUERDOS", "BAZAR", "VINOS"};

    private final Vox v;
    private final Rand r;
    private final Arch a;
    private final Plan p;
    private final int w, d, n, z1, st, top;
    private final String[] look, tile;
    private final B.Mix wall, base;
    private final int style;

    private CoastHomes(long seed, Plan p) {
        this.p = p; r = new Rand(seed);
        w = p.w; d = p.d; n = p.down + p.up; z1 = M + d - 1; st = z1 - 4; top = n * H;
        v = new Vox(w, top + 14, d + 2 * M, 0);
        a = new Arch(v, r);
        look = r.pick(LOOK); tile = r.pick(TILES); style = r.i(4);
        wall = B.mix(look[0]); base = B.mix(BASE);
        a.style(new Arch.Pal(look[0], look[1], "glass_pane", r.pick("spruce_planks", "oak_planks", "terracotta", "dark_oak_planks", "polished_granite"), "white_terracotta", look[3]), Arch.F_BRICK[0]);
        a.rooms.mess = .55;
        a.rooms.wood = r.pick("oak", "spruce", "birch", "acacia", "dark_oak");
    }

    public static Vox house(long seed, Theme th, Plan p) {
        CoastHomes c = new CoastHomes(seed, p);
        c.build();
        c.age(th);
        return c.v;
    }

    /** Muestrario: dos hileras adosadas, la de abajo vista por delante y la de arriba por detrás. */
    public static Vox make(long seed, Theme th) {
        Rand r = new Rand(seed);
        Vox o = new Vox(92, 48, 40, 1);
        o.fill(0, 0, 0, 91, 1, 39, "stone_bricks");
        for (int row = 0; row < 2; row++) for (int x = 0, k = 0; x < 80; k++) {
            int kind = (k + row * 3) % 8, w = width(kind, r), up = floors(kind, r), down = row == 0 ? 0 : 1 + r.i(2);
            Vox h = house(r.next(), th, new Plan(kind, w, 9 + r.i(3), down, up, 2 + r.i(w - 4), x == 0, x + w >= 80, true));
            o.paste(row == 0 ? h : h.facing(S), x, 1, row == 0 ? 2 : 22);
            x += w;
        }
        Finish.connect(o);
        return o;
    }

    public static int width(int kind, Rand r) { return switch (kind) { case PALACE -> r.i(11, 13); case TOWER -> 7; case SHOP, BAR, PORCH -> r.i(9, 12); default -> r.i(7, 10); }; }

    public static int floors(int kind, Rand r) { return switch (kind) { case PALACE -> r.i(3, 4); case TOWER -> 5; case TERRACE, RUIN -> r.i(2, 3); default -> r.i(2, 4); }; }

    /* ---------- obra ---------- */

    private void build() {
        int s0 = p.down * H;
        for (int i = 0; i < n; i++) {
            int y = i * H;
            v.fill(0, y, M, w - 1, y, z1, a.floor, a.seed);
            v.walls(0, y, M, w - 1, y + H - 1, z1, wall, a.seed);
            a.air(1, y + 1, M + 1, w - 2, y + H - 1, z1 - 1);
        }
        // zócalo de piedra en la calle y en la planta más baja
        for (int x = 0; x < w; x++) { v.set(x, s0, M, base.at(a.seed, x, 0, 1)); v.set(x, s0 + 1, M, base.at(a.seed, x, 1, 1)); v.set(x, 0, z1, base.at(a.seed, x, 0, 2)); v.set(x, 1, z1, base.at(a.seed, x, 1, 2)); }
        boolean band = r.chance(.55), quoin = r.chance(.4);
        for (int i = 1; i <= n; i++) if (band && i > p.down && i < n) for (int x = 0; x < w; x++) v.set(x, i * H, M, a.trim.first());
        if (band) for (int i = 1; i < n; i++) for (int x = 0; x < w; x++) v.set(x, i * H, z1, a.trim.first());
        if (quoin) for (int y = 2; y < top; y++) if (y % 4 < 2) { if (y > s0 + 1) { v.set(0, y, M, a.trim.first()); v.set(w - 1, y, M, a.trim.first()); } v.set(0, y, z1, a.trim.first()); v.set(w - 1, y, z1, a.trim.first()); }
        // fachadas
        boolean loggia = p.kind == PALACE || p.kind == HOME && w >= 9 && r.chance(.25);
        for (int i = 0; i < n; i++) {
            int y = i * H;
            if (i > p.down) { if (loggia && i == n - 1) gallery(y, M, N); else storey(y, M, N, p.kind == PALACE || style == 1); }
            if (loggia && i == n - 1 && p.down > 0) gallery(y, z1, S); else storey(y, z1, S, i > 0 && (p.kind == PALACE || style == 1));
            if (p.left) flank(y, 0, i); if (p.right) flank(y, w - 1, i);
        }
        street(s0);
        if (p.aft) { int x = r.i(2, Math.max(2, w - 6)); v.door(x, 1, z1, a.rooms.wood + "_door", S, r.chance(.4), false); a.rooms.keepOpen(x, z1); }
        inside();
        for (int i = 0; i < n - (p.kind == TERRACE ? 0 : 1); i++) a.stairs(w - 3, st, i * H, H);
        roof();
    }

    private int[] bays() {
        int k = w <= 10 ? 2 : 3;
        int[] o = new int[k];
        for (int i = 0; i < k; i++) o[i] = 2 + (int) Math.round(i * (w - 5.) / (k - 1));
        return o;
    }

    private static boolean has(int[] t, int x) { for (int k : t) if (k == x) return true; return false; }

    /** Una planta de ventanas, con sus contraventanas y algún balcón. */
    private void storey(int y, int z, Direction out, boolean arch) {
        int[] t = bays();
        int o = z + out.getStepZ();
        boolean balcony = y > 0 && r.chance(.45);
        for (int x : t) {
            if (y == 0 && z == z1 && r.chance(.5)) { v.set(x, y + 2, z, "iron_bars"); continue; }
            boolean step = balcony && r.chance(.7);
            for (int k = step ? 1 : 2; k <= 3; k++) v.set(x, y + k, z, step && k < 3 ? B.AIR : B.s("glass_pane"));
            if (step && v.empty(x, y, o)) {
                for (int q = -1; q <= 1; q++) if (x + q >= 0 && x + q < w && v.empty(x + q, y + 1, o)) { v.set(x + q, y, o, B.set(B.s(a.p.slab()), "type", "top")); v.set(x + q, y + 1, o, q == 0 || r.chance(.9) ? B.s("iron_bars") : B.AIR); }
            } else if (r.chance(.4) && v.empty(x, y + 1, o)) v.set(x, y + 1, o, B.f("another_furniture:spruce_flower_box|spruce_trapdoor[open=true]", out));
            if (arch) { v.set(x, y + 3, z, "glass_pane"); if (x > 0) for (int q = -1; q <= 1; q += 2) if (!has(t, x + q)) v.set(x + q, y + 3, z, a.trim.first()); if (y + 4 < top) v.set(x, y + 4, z, a.trim.first()); continue; }
            for (int q = -1; q <= 1; q += 2) if (!has(t, x + q) && x + q >= 0 && x + q < w) for (int k = 2; k <= 3; k++) if (v.empty(x + q, y + k, o) && r.chance(.9)) v.set(x + q, y + k, o, B.f(look[2] + "_trapdoor[open=true]", out));
        }
    }

    /** Galería de arcos en la última planta. */
    private void gallery(int y, int z, Direction out) {
        for (int x = 1; x < w - 1; x++) {
            boolean post = (x & 1) == 1 - (w & 1) || x == w - 2 && (w & 1) == 0;
            v.set(x, y + 1, z, post ? a.trim.first() : B.s("stone_brick_wall"));
            v.set(x, y + 2, z, post ? a.trim.first() : B.AIR);
            v.set(x, y + 3, z, post ? a.trim.first() : B.set(B.s(a.p.slab()), "type", "top"));
        }
    }

    /** Costado que da a un callejón: pocas ventanas y pequeñas. */
    private void flank(int y, int x, int i) { for (int z = M + 2; z < st; z += 3) if (r.chance(.7)) { v.set(x, y + 2, z, "glass_pane"); if (r.chance(.5)) v.set(x, y + 3, z, "glass_pane"); } }

    /** La planta de la calle. */
    private void street(int y) {
        Direction f = N;
        int c = Math.max(1, Math.min(w - 2, p.door));
        switch (p.kind) {
            case SHOP, BAR -> {
                String[] cloth = r.pick(CLOTH);
                for (int x = 1; x < w - 1; x++) {
                    boolean post = x == w / 2 && w > 8 && x != c;
                    if (post) continue;
                    for (int k = 1; k <= 3; k++) v.set(x, y + k, M, k == 3 ? B.set(B.s(a.p.slab()), "type", "top") : k == 1 && Math.abs(x - c) > 1 ? base.at(a.seed, x, 1, 1) : B.AIR);
                    a.rooms.keepOpen(x, M);
                }
                // toldo a rayas, con algún jirón
                for (int x = 0; x < w; x++) for (int z = 0; z < M; z++) if (r.chance(.93)) v.set(x, y + 4 - (1 - z), z, B.s((((x >> 1) & 1) == 0 ? AWN(cloth[0]) : "smooth_quartz_slab") + (z == 0 ? "[type=top]" : "[type=bottom]")));
                a.sign(Math.max(1, c == w / 2 ? c + 1 : w / 2), y + 5, M - 1, f, "black", false, "", r.pick(p.kind == BAR ? BARS : SHOPS));
                if (p.kind == BAR) for (int x = 1; x < w - 1; x += 3) if (Math.abs(x - c) > 1) { a.rooms.table(x, y + 1, 1); if (r.chance(.6)) a.rooms.chair(x + 1, y + 1, 1, W); }
            }
            case PORCH -> {
                for (int x = 1; x < w - 1; x++) for (int k = 1; k <= 3; k++) v.set(x, y + k, M, B.AIR);
                int m = w / 2;
                for (int x : new int[]{0, m, w - 1}) v.fill(x, y + 1, M, x, y + 3, M, a.trim, a.seed);
                if (c == m) v.fill(m, y + 1, M, m, y + 2, M, B.AIR);
                for (int x = 1; x < w - 1; x++) if (x != m) { boolean side = x == 1 || x == w - 2 || x == m - 1 || x == m + 1; if (side) v.set(x, y + 3, M, B.set(B.f(Arch.stairId(a.p.slab()), x == 1 || x == m + 1 ? W : E), "half", "top")); }
                v.fill(1, y + 1, M + 2, w - 2, y + 3, M + 2, wall, a.seed);
                a.innerDoor(c, y + 1, M + 2, N);
                for (int x : bays()) if (Math.abs(x - c) > 1) v.set(x, y + 2, M + 2, "glass_pane");
                v.fill(1, y, M, w - 2, y, M + 1, B.mix("polished_andesite*2,stone_bricks*2,andesite"), a.seed);
            }
            default -> {
                for (int k = 1; k <= 3; k++) for (int q = -1; q <= 1; q++) if (k == 3 || q != 0) if (c + q >= 0 && c + q < w) v.set(c + q, y + k, M, a.trim.first());
                v.door(c, y + 1, M, r.pick(a.rooms.wood, "spruce", "dark_oak") + "_door", N, r.chance(.35), r.chance(.5));
                a.rooms.keepOpen(c, M);
                for (int x : bays()) if (Math.abs(x - c) > 1) { v.set(x, y + 2, M, "glass_pane"); v.set(x, y + 3, M, "glass_pane"); for (int q = -1; q <= 1; q += 2) if (Math.abs(x + q - c) > 1 && r.chance(.8)) for (int k = 2; k <= 3; k++) v.set(x + q, y + k, M - 1, B.f(look[2] + "_trapdoor[open=true]", N)); }
                if (c > 1 && r.chance(.5)) v.set(c - 1, y + 1, M - 1, r.pick("potted_azalea_bush", "potted_fern", "flower_pot", "potted_red_tulip"));
                if (r.chance(.4)) v.set(c, y + 4, M - 1, B.set(B.s(a.p.slab()), "type", "bottom"));
            }
        }
    }

    /** Losa del color del toldo. */
    private static String AWN(String c) {
        return switch (c) { case "red" -> "mangrove_slab"; case "blue" -> "dark_prismarine_slab"; case "green" -> "waxed_oxidized_cut_copper_slab"; case "orange" -> "acacia_slab"; case "cyan" -> "warped_slab"; default -> "bamboo_slab"; };
    }

    private void inside() {
        Rooms m = a.rooms;
        int split = st - 1, bx = w >= 9 ? w - 5 : w - 4;
        for (int i = 0; i < n; i++) {
            int y = i * H + 1, z0 = M + 1;
            if (i < n - 1 || p.kind == TERRACE) { m.keepOpen(w - 3, st); m.keepOpen(w - 2, st); }
            if (w >= 9 && (i < n - 1 || i > 0)) v.fill(w - 4, y, st, w - 4, y + H - 2, z1 - 1, a.inner, a.seed);
            String front = r.pick("living", "bedroom", "bedroom", "kitchen"), rear = r.pick("bath", "storage", "bedroom", "bath");
            if (i == p.down) {
                if (p.kind == PORCH) z0 = M + 3;
                front = switch (p.kind) { case SHOP -> r.pick("shop_food", "storage", "storage"); case BAR -> "diner"; case PORCH -> r.pick("workshop", "living", "storage"); default -> "living"; };
                rear = r.pick("kitchen", "storage");
            } else if (i < p.down) { front = r.pick("storage", "workshop", "living", "storage"); rear = "storage"; }
            if (front.equals("diner")) { bar(y, z0, split); front = ""; }
            if (!front.isEmpty() && split - z0 >= 1) m.furnish(front, 1, z0, w - 2, split, y, H - 1);
            m.furnish(rear, 1, st, bx, z1 - 1, y, H - 1);
        }
        if (r.chance(.2)) m.spawner(1, r.i(n) * H + 1, z1 - 1, r.chance(.8) ? Mobs.Kind.WALKERS : Mobs.Kind.SPECIAL);
        if (r.chance(.3)) m.loot(1, p.down * H + 1, z1 - 2, r.pick("kitchen", "food", "tools", "harbor", "home"));
        if (r.chance(.12)) a.graffiti(Math.max(1, Math.min(w - 2, p.door > 2 ? p.door - 2 : p.door + 2)), p.down * H + 2, M - 1, N);
    }

    /** Taberna: barra junto a la pared de la izquierda si la puerta la deja libre, y mesas en el resto. */
    private void bar(int y, int z0, int z9) {
        Rooms m = a.rooms;
        int c = Math.max(1, Math.min(w - 2, p.door)), x0 = 1;
        if (c >= 4) {
            for (int z = z0; z <= z9; z++) {
                if (z < z9) v.set(2, y, z, r.chance(.8) ? "smooth_quartz" : "stripped_spruce_wood");
                if ((z & 1) == 0) m.loot(1, y, z, r.chance(.5) ? "kitchen" : "food"); else v.set(1, y, z, B.f("smoker", E));
                v.set(1, y + 1, z, r.pick("decorated_pot", "flower_pot", "candle[candles=3]", "air", "air"));
            }
            x0 = 4;
        }
        for (int x = x0; x <= w - 4; x += 3) for (int z = z0 + 1; z <= z9; z += 3) if (Math.abs(x - c) > 1) { m.table(x, y, z); if (Math.abs(x + 1 - c) > 0 && x + 1 < w - 3) m.chair(x + 1, y, z, W); }
    }

    /* ---------- cubiertas ---------- */

    private BlockState tile(int x, int y, int z, String suffix) { return B.s(tile[(int) (Rand.at(a.seed ^ 0x7E, x, y, z) * tile.length)] + suffix); }

    private void roof() {
        v.fill(0, top, M, w - 1, top, z1, a.floor, a.seed);
        if (p.kind == RUIN) { a.parapet(0, M, w - 1, z1, top + 1); return; }
        if (p.kind == TERRACE) { terrace(); return; }
        int z0 = M - 1, e = z1 + 1;
        boolean hip = p.kind == TOWER || p.kind == PALACE && p.left && p.right, low = !hip && r.chance(.6);
        for (int z = z0; z <= e; z++) for (int x = 0; x < w; x++) {
            int q = Math.min(z - z0, e - z), k = hip ? Math.min(q, Math.min(x, w - 1 - x) + 1) : q;
            boolean end = !hip && (x == 0 || x == w - 1);
            if (low) {
                int y = top + (k + 1) / 2;
                if (k > 0) for (int h = top + 1; h < y; h++) v.set(x, h, z, end ? wall.at(a.seed, x, h, z) : B.AIR);
                v.set(x, y, z, tile(x, y, z, "_slab[type=" + ((k & 1) == 0 ? "top" : "bottom") + "]"));
                if ((k & 1) == 1 && end) v.set(x, y, z, tile(x, y, z, "_slab[type=double]"));
                continue;
            }
            int y = top + k;
            boolean ridge = !hip && (z0 + e) % 2 == 0 && z == (z0 + e) / 2 || hip && x > 0 && x < w - 1 && Math.min(x, w - 1 - x) + 1 == k && w % 2 == 1 && x == w / 2;
            Direction f = hip && k < q ? x < w / 2. ? E : W : z < (z0 + e) / 2. ? S : N;
            if (k > 0) for (int h = top + 1; h < y; h++) v.set(x, h, z, end ? wall.at(a.seed, x, h, z) : B.AIR);
            v.set(x, y, z, ridge ? tile(x, y, z, "_slab") : B.set(tile(x, y, z, "_stairs"), "facing", f.getName()));
            if (ridge && k > 0) v.set(x, y - 1, z, B.s("bricks"));
        }
        // chimenea
        if (!hip && r.chance(.6)) { int x = r.chance(.5) ? 1 : w - 2, z = z1 - 2; v.fill(x, top + 1, z, x, top + 6, z, wall, a.seed); v.set(x, top + 7, z, "brick_slab"); }
        if (!hip && !low && d >= 10) { a.rooms.loot(w / 2, top + 1, (z0 + e) / 2, "home"); }
        if (hip && p.kind == TOWER) v.set(w / 2, top + 6, (z0 + e) / 2, "lightning_rod");
    }

    /** Azotea con pérgola. */
    private void terrace() {
        a.parapet(0, M, w - 1, z1, top + 1);
        for (int x = 1; x <= w - 5; x += Math.max(2, w - 6)) for (int z = M + 1; z <= st - 1; z += Math.max(2, st - M - 2)) v.fill(x, top + 1, z, x, top + 3, z, a.rooms.wood + "_fence");
        for (int x = 1; x <= w - 5 + 1; x++) for (int z = M + 1; z < st; z++) if (r.chance(.75)) v.set(x, top + 4, z, (x & 1) == 0 ? "azalea_leaves[persistent=true]" : a.rooms.wood + "_slab");
        a.rooms.table(2, top + 1, M + 2); a.rooms.chair(3, top + 1, M + 2, W);
        a.rooms.loot(1, top + 1, z1 - 1, r.pick("camp", "home", "lookout"));
        for (int x = 1; x < w - 4; x += 2) v.set(x, top + 1, z1 - 2, r.pick("potted_azalea_bush", "decorated_pot", "potted_cactus"));
    }

    /* ---------- abandono ---------- */

    private void age(Theme th) {
        if (p.kind == RUIN) {
            Finish.shear(v, r, top + 1, r.i(5, 9), r.d(-1, 1), r.d(-1, 1) + .01, 0, M, w - 1, z1);
            Finish.settle(v, r, .6);
        } else if (r.chance(.24)) {
            for (int k = 0; k <= r.i(2); k++) Finish.blast(v, r, r.i(1, w - 2), top + r.i(-1, 3), r.i(M + 1, z1 - 1), r.d(2.2, 3.8));
            Finish.settle(v, r, .6);
        }
        Finish.last(v, r, .4, th, true, .55, 1);
    }
}
