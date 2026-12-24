package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Observatorio astronómico: gran cúpula con su telescopio sobre un tambor con sala de exposición, ala de dos plantas para los astrónomos, dos cúpulas pequeñas,
 * plaza con esfera armilar y mirador. Ocupa todo su recinto; la capa G es el suelo.
 */
public final class Observatory {
    public static final int W = 84, D = 84, G = 1, H = 34;
    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, WE = Direction.WEST;
    /** Cúpula grande (centro y radio), planta, ala y plaza. */
    private static final int CX = 56, CZ = 54, RAD = 15, R = 6, X0 = 6, X1 = 42, Z0 = 46, Z1 = 62, PX = 56, PZ = 20;
    private static final String SHELL = "white_concrete*7,smooth_quartz*2,calcite", WALL = "white_concrete*5,calcite*2,smooth_quartz*2", TRIM = "light_gray_concrete", PAVE = "smooth_stone*8,polished_andesite*2,andesite",
            FLOOR = "polished_andesite*5,smooth_stone*2", GLASS = "light_blue_stained_glass", DOOR = "createdeco:industrial_iron_door|spruce_door";

    private final Vox v;
    private final Rand r;
    private final long s;
    private final Rooms m;

    private Observatory(long seed) { v = new Vox(W, G + H, D, G); r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); m.mess = .5; }

    public static Vox make(long seed, Theme th) { return new Observatory(seed).build(th); }

    private Vox build(Theme th) {
        ground(th);
        wing();
        drum();
        small(17, 26, 7, r.chance(.7));
        small(74, 24, 5, r.chance(.5));
        outside(th);
        double ruin = FCConfig.RUIN.get();
        if (r.chance(.8 * ruin)) Finish.blast(v, r, CX + r.pick(-8, 9), G + 21, CZ + 8, r.d(3, 5)); // un boquete en la cúpula, por detrás
        if (r.chance(.6 * ruin)) Finish.blast(v, r, X0 + 1, G + 2 * R, Z1 - 1, r.d(3, 4.5));
        Finish.settle(v, r, .4);
        Finish.last(v, r, .22 * ruin, th, true, .25, .3 * FCConfig.GREEN.get());
        for (int f = 0; f < 2; f++) for (int x = X1 - 1; x <= CX - RAD + 2; x++) for (int z = CZ - 1; z <= CZ + 1; z++) v.fill(x, G + f * R + 1, z, x, G + f * R + 2, z, B.AIR); // paso del ala al tambor
        for (int z = CZ - RAD - 1; z <= CZ - RAD + 2; z++) v.fill(CX - 1, G + 1, z, CX + 1, G + 3, z, B.AIR);
        armillary();
        return v;
    }

    private void ground(Theme th) {
        B.Mix pave = B.mix(PAVE), asphalt = B.mix(LaunchControl.ASPHALT), bare = B.mix("coarse_dirt*3,gravel");
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            double n = Noise.fbm(s, x * .11, z * .11), k = Rand.at(s, x, z), rk = Math.hypot(x - PX, z - PZ);
            boolean park = x >= 3 && x <= 36 && z >= 2 && z <= 13, road = x >= 38 && x <= 44 && z <= 16 || park;
            boolean walk = rk < 9 || x >= PX - 2 && x <= PX + 2 && z > PZ && z < CZ - RAD || x >= 38 && x <= 47 && z >= 17 && z <= 21 || x >= 15 && x <= 19 && z > 32 && z < Z0 || z >= 34 && z <= 37 && x >= 15 && x < PX
                    || x >= 62 && x < 70 && z >= 22 && z <= 25 || z >= 73 && z <= 80 && x >= 12 && x <= 72 || x >= 22 && x <= 25 && z > Z1 && z < 73;
            if (road) {
                boolean line = park && (z <= 7) && (x - 3) % 4 == 0;
                v.set(x, G, z, line && k < .85 ? B.s("white_concrete") : (n > .72 ? bare : asphalt).at(s, x, 0, z));
            } else if (walk) v.set(x, G, z, (n > .75 ? bare : pave).at(s, x, 0, z));
            else if (th != Theme.DRY && k < .12 + n * .25) v.set(x, G + 1, z, k < .02 ? "oxeye_daisy" : k < .05 ? "fern" : "short_grass");
            if (th != Theme.DRY && !road && !walk) v.set(x, G, z, n > .7 ? "coarse_dirt" : "grass_block");
        }
    }

    /* ---------- cúpulas ---------- */

    /** Media esfera con costillas y abertura hacia d. wide = medio ancho de la abertura; cerrada deja ver las compuertas. */
    private void dome(int cx, int y, int cz, int rad, Direction d, int wide, boolean open) {
        B.Mix skin = B.mix(SHELL);
        for (int a = -rad - 1; a <= rad + 1; a++) for (int b = -rad - 1; b <= rad + 1; b++) for (int h = 0; h <= rad + 1; h++) {
            double l = Math.sqrt(a * a + b * b + h * h), q = Math.toDegrees(Math.atan2(b, a)) + 360;
            int go = a * d.getStepX() + b * d.getStepZ(), side = Math.abs(a * d.getStepZ() - b * d.getStepX());
            boolean slit = side <= wide && go >= -wide && h > 1;
            if (l < rad + 1.4 && l >= rad + .4 && side == wide + 1 && go >= -wide && h > 0) v.set(cx + a, y + h, cz + b, TRIM); // guías de las compuertas
            if (l >= rad + .4 || l < rad - .75) continue;
            boolean rib = Math.abs((q + 7.5) % 30 - 7.5) * Math.PI / 180 * Math.hypot(a, b) < .5 && h < rad * .93;
            v.set(cx + a, y + h, cz + b, slit ? open ? B.AIR : B.s(h % 3 == 0 ? "gray_concrete" : TRIM) : h == 0 ? B.s("gray_concrete") : rib ? B.s(TRIM) : skin.at(s, a, h, b));
        }
    }

    /** Telescopio sobre su pilar: el tubo apunta por la abertura. */
    private void scope(int cx, int base, int y, int cz, Direction d, double rad, int back, int out, double e) {
        double nx = d.getStepX() * Math.cos(e), ny = Math.sin(e), nz = d.getStepZ() * Math.cos(e);
        int q = out + 2;
        for (int k = base; k < y - 1; k++) for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) if (Math.hypot(a, b) <= rad * .6 + (k == base ? 1.2 : .6)) v.set(cx + a, k, cz + b, k == base ? "polished_andesite" : TRIM);
        Direction o = d.getClockWise();
        for (int i : new int[]{-1, 1}) { // horquilla
            int w = (int) Math.ceil(rad) + 1, a = cx + o.getStepX() * w * i, b = cz + o.getStepZ() * w * i;
            v.fill(a, y - 2, b, a, y + 1, b, "yellow_terracotta");
            for (int k = 0; k < w; k++) v.set(cx + o.getStepX() * k * i, y - 2 - (rad > 1.5 ? 1 : 0), cz + o.getStepZ() * k * i, "yellow_terracotta");
            if (rad > 1.5) v.set(a, y - 3, b, "yellow_terracotta");
        }
        for (int a = -q; a <= q; a++) for (int h = -q; h <= q; h++) for (int b = -q; b <= q; b++) {
            double t = a * nx + h * ny + b * nz, p = Math.sqrt(Math.max(0, a * a + h * h + b * b - t * t));
            if (t < -back || t > out) continue;
            if (p <= rad + .2) v.set(cx + a, y + h, cz + b, t > out - 1 && p < rad - .4 ? GLASS : t < -back + 1.2 ? "black_concrete" : Math.abs(t - out * .45) < .7 || t > out - 1.2 ? "gray_concrete" : "white_concrete");
            else if (rad > 1.5 && Math.abs(p - rad - 1) < .5 && t > -1 && t < out * .7 && Math.abs(a * o.getStepX() + b * o.getStepZ()) < .5 && h * Math.cos(e) - (a * d.getStepX() + b * d.getStepZ()) * Math.sin(e) > 0) v.set(cx + a, y + h, cz + b, "waxed_weathered_cut_copper"); // buscador
        }
    }

    /** Tambor de dos plantas: exposición abajo y la sala del telescopio bajo la cúpula. */
    private void drum() {
        B.Mix wall = B.mix(WALL), floor = B.mix(FLOOR);
        int up = G + R, base = G + 10;
        Direction d = r.pick(N, N, N, E);
        for (int a = -RAD - 1; a <= RAD + 1; a++) for (int b = -RAD - 1; b <= RAD + 1; b++) {
            double l = Math.hypot(a, b), q = Math.toDegrees(Math.atan2(b, a)) + 360, off = Math.abs((q + 11.25) % 22.5 - 11.25) * Math.PI / 180 * l;
            int x = CX + a, z = CZ + b;
            if (l >= RAD + 1.4) continue;
            if (l > RAD + .4) { for (int y : new int[]{up, base}) v.set(x, y, z, TRIM); v.set(x, G + 1, z, B.AIR); if (off > 2.3) v.fill(x, G + 1, z, x, base - 1, z, TRIM); continue; }
            v.set(x, G, z, l < RAD - 1 && ((int) l % 4 == 3) ? B.s("polished_deepslate") : floor.at(s, x, 0, z));
            for (int y = G + 1; y <= base; y++) v.set(x, y, z, l > RAD - .7 ? off < 1.1 && y >= G + 2 && y <= G + 4 ? B.s(GLASS) : wall.at(s, x, y, z) : y == up ? floor.at(s, x, y, z) : B.AIR);
            if (l <= RAD - .7 && l > RAD - 1.7 && y(b)) v.set(x, base, z, "iron_block"); // carril de la cúpula
        }
        dome(CX, base, CZ, RAD, d, 2, true);
        scope(CX, G + 1, base + 3, CZ, d, 2, 6, 15, Math.toRadians(r.d(42, 62)));
        Works.tower(v, CX + 11, CZ - 3, G, R, 1, SO, "polished_andesite", null);
        Works.edge(v, CX - 13, CZ - 13, CX + 13, CZ + 13, up + 1);
        // puerta principal con marquesina
        v.fill(CX - 1, G + 1, CZ - RAD - 1, CX + 1, G + 3, CZ - RAD + 1, B.AIR);
        for (int x : new int[]{CX - 2, CX + 2}) v.fill(x, G + 1, CZ - RAD - 1, x, G + 4, CZ - RAD, TRIM);
        v.fill(CX - 3, G + 4, CZ - RAD - 4, CX + 3, G + 4, CZ - RAD - 1, "gray_concrete");
        for (int x : new int[]{CX - 3, CX + 3}) v.fill(x, G + 1, CZ - RAD - 4, x, G + 3, CZ - RAD - 4, "polished_deepslate_wall");
        // exposición: planetas colgados, vitrinas y mostrador
        String[][] planet = {{"orange_terracotta", "white_terracotta"}, {"blue_concrete", "green_concrete"}, {"red_terracotta", "terracotta"}, {"yellow_concrete", "orange_concrete"}, {"light_blue_concrete", "cyan_concrete"}};
        int[][] spot = {{-9, -6, 2}, {-9, 5, 1}, {-2, 10, 1}, {5, 9, 1}, {5, -9, 1}};
        for (int k = 0; k < 5; k++) {
            int x = CX + spot[k][0], z = CZ + spot[k][1], q = spot[k][2], y = up - 2;
            if (r.chance(.25)) { y = G + 1; } else v.set(x, up - 1, z, "chain");
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int h = -1; h <= 0; h++) if (Math.abs(a) + Math.abs(b) < q && (y > G + 1 || h == 0)) v.set(x + a, y + h, z + b, planet[k][Rand.at(s, x + a, y + h, z + b) < .6 ? 0 : 1]);
        }
        for (int[] c : new int[][]{{-11, 0}, {-6, -10}, {-6, 10}, {3, 12}, {0, -8}}) { int x = CX + c[0], z = CZ + c[1]; v.set(x, G + 1, z, "polished_deepslate"); v.set(x, G + 2, z, r.chance(.6) ? r.pick("amethyst_cluster", "decorated_pot", "lightning_rod", "sea_lantern", "magma_block", "raw_iron_block") : "air"); }
        v.fill(CX - 5, G + 1, CZ - 9, CX - 3, G + 1, CZ - 9, "smooth_quartz"); m.loot(CX - 4, G + 1, CZ - 11, "observatory");
        m.loot(CX + 2, G + 1, CZ + 12, "observatory"); m.loot(CX - 10, G + 1, CZ + 7, "trash");
        m.spawner(CX - 5, G + 1, CZ + 4, Mobs.Kind.WALKERS);
        // sala del telescopio: consola, escalera de mano y lo que dejaron
        Direction bk = d.getOpposite(), o = d.getClockWise();
        for (int i = -3; i <= 3; i++) { int x = CX + bk.getStepX() * 10 + o.getStepX() * i, z = CZ + bk.getStepZ() * 10 + o.getStepZ() * i; if (!v.empty(x, up + 1, z) || v.empty(x, up, z)) continue; v.set(x, up + 1, z, i % 2 == 0 ? "gray_concrete" : "create:andesite_casing|smooth_stone"); v.set(x, up + 2, z, i % 3 == 0 ? B.f("observer", d) : B.s("air")); if (i % 3 == 0 && v.empty(x + d.getStepX(), up + 1, z + d.getStepZ())) m.chair(x + d.getStepX(), up + 1, z + d.getStepZ(), bk); }
        for (int[] c : new int[][]{{-10, -4}, {-6, 9}, {4, -11}}) { m.loot(CX + c[0], up + 1, CZ + c[1], "observatory"); v.set(CX + c[0] - 1, up + 1, CZ + c[1], r.pick("bookshelf", "cartography_table", "lectern")); }
        m.spawner(CX - 9, up + 1, CZ + 3, Mobs.Kind.SPECIAL);
    }

    private static boolean y(int b) { return b % 2 == 0; }

    /** Cúpula suelta sobre un cuarto redondo, con un telescopio menor. */
    private void small(int cx, int cz, int rad, boolean open) {
        B.Mix wall = B.mix(WALL), floor = B.mix(FLOOR);
        int base = G + 4;
        Direction d = r.pick(N, E, WE);
        for (int a = -rad - 1; a <= rad + 1; a++) for (int b = -rad - 1; b <= rad + 1; b++) {
            double l = Math.hypot(a, b);
            if (l > rad + 1.4) continue;
            v.set(cx + a, G, cz + b, l > rad + .4 ? B.s("smooth_stone") : floor.at(s, a, 0, b));
            v.set(cx + a, G + 1, cz + b, B.AIR);
            if (l <= rad + .4) for (int y = 1; y <= 4; y++) v.set(cx + a, G + y, cz + b, l > rad - .7 ? y == 1 ? B.s(TRIM) : wall.at(s, a, y, b) : B.AIR);
        }
        dome(cx, base, cz, rad, d, 1, open);
        scope(cx, G + 1, base + 1, cz, d, rad > 5 ? 1 : .5, 2, rad - 2, Math.toRadians(48));
        for (int q = -1; q <= 1; q++) { v.set(cx, G + 1, cz + rad + q, B.AIR); v.set(cx, G + 2, cz + rad + q, B.AIR); }
        v.door(cx, G + 1, cz + rad, DOOR, SO, r.chance(.7), false);
        m.loot(cx - rad + 2, G + 1, cz + 1, "observatory");
        if (rad > 5) { m.loot(cx + 3, G + 1, cz + 4, "electronics"); m.table(cx + 4, G + 1, cz + 2); m.chair(cx + 4, G + 1, cz + 3, N); m.spawner(cx - 4, G + 1, cz - 3, Mobs.Kind.WALKERS); }
    }

    /* ---------- ala de los astrónomos ---------- */

    private void wing() {
        B.Mix wall = B.mix(WALL), floor = B.mix(FLOOR);
        int top = G + 2 * R;
        v.fill(X0, G + 1, Z0, X1, top + 2, Z1, B.AIR);
        for (int f = 0; f <= 2; f++) v.fill(X0, G + f * R, Z0, X1, G + f * R, Z1, f == 2 ? B.mix("gray_concrete*5,cyan_terracotta") : floor, s);
        v.walls(X0, G + 1, Z0, X1, top - 1, Z1, wall, s);
        v.walls(X0, top + 1, Z0, X1, top + 1, Z1, B.mix(TRIM), s);
        v.walls(X0, G + R, Z0, X1, G + R, Z1, B.mix(TRIM), s);
        int[] cut = {18, 30};
        for (int f = 0; f < 2; f++) {
            int y = G + f * R;
            for (int z : new int[]{52, 56}) v.fill(X0 + 1, y + 1, z, X1 - 1, y + R - 1, z, B.mix("white_concrete*4,calcite"), s);
            for (int x : cut) { v.fill(x, y + 1, Z0 + 1, x, y + R - 1, 51, "white_concrete"); v.fill(x, y + 1, 57, x, y + R - 1, Z1 - 1, "white_concrete"); }
            for (int x = X0 + 2; x < X1 - 2; x++) if (x % 6 != 0 && x % 6 != 1 && x != 18 && x != 30 && x != 31) for (int z : new int[]{Z0, Z1}) v.fill(x, y + 2, z, x, y + 3, z, GLASS);
            if (f == 1) v.fill(X0, y + 2, 53, X0, y + 3, 55, GLASS);
        }
        Works.tower(v, 32, Z0 + 1, G, R, 1, E, "polished_andesite", null);
        for (int f = 0; f < 2; f++) v.fill(32, G + f * R + 1, 52, 33, G + f * R + 3, 52, B.AIR);
        m.keepOpen(32, 52); m.keepOpen(33, 52);
        String[][] kind = {{"lobby", "office", "", "kitchen", "meeting", "storage"}, {"library", "server", "", "bedroom", "bedroom", "office"}};
        for (int f = 0; f < 2; f++) for (int k = 0; k < 6; k++) {
            int i = k % 3, a = i == 0 ? X0 + 1 : cut[i - 1] + 1, b = i == 2 ? X1 - 1 : cut[i] - 1, y = G + f * R + 1; boolean back = k > 2;
            if (kind[f][k].isEmpty()) continue;
            int x = (a + b) / 2, z = back ? 56 : 52;
            v.door(x, y, z, "spruce_door", back ? N : SO, r.chance(.7), false); m.keepOpen(x, z);
            m.furnish(kind[f][k], a, back ? 57 : Z0 + 1, b, back ? Z1 - 1 : 51, y, R - 1);
            for (int q = 1; q < 3; q++) v.fill(x, y, z + (back ? q : -q), x, y + 1, z + (back ? q : -q), B.AIR);
        }
        // entrada al aparcamiento y unión con el tambor, en las dos plantas
        v.fill(X0, G + 1, 53, X0, G + 3, 55, B.AIR); v.fill(X0 - 2, G + 4, 52, X0, G + 4, 56, "gray_concrete"); v.fill(X0 - 3, G, 52, X0 - 1, G, 56, "smooth_stone"); v.fill(X0 - 3, G, 34, X0 - 1, G, 52, "smooth_stone"); v.fill(X0 - 3, G, 34, 15, G, 37, "smooth_stone");
        for (int f = 0; f < 2; f++) {
            int y = G + f * R;
            v.fill(X1, y, 52, CX - RAD + 1, y, 56, floor, s); v.fill(X1, y + 4, 52, CX - RAD, y + 4, 56, TRIM);
            for (int z : new int[]{52, 56}) v.fill(X1, y + 1, z, CX - RAD, y + 3, z, GLASS);
            v.fill(X1 - 1, y + 1, 53, CX - RAD + 2, y + 3, 55, B.AIR);
        }
        for (int x = X0 + 4; x < X1; x += 9) for (int f = 0; f < 2; f++) v.set(x, G + f * R + R - 1, 54, "createdeco:yellow_iron_lamp[facing=down,lit=" + r.chance(.35) + "]|lantern[hanging=true]");
        m.loot(X1 - 2, G + 1, 58, "observatory"); m.loot(29, G + R + 1, 51, "observatory");
        // azotea: antenas, máquinas y placas
        v.fill(12, top + 1, 50, 15, top + 2, 53, Works.STEEL); v.set(13, top + 3, 51, B.f("create:encased_fan|iron_trapdoor", Direction.UP));
        v.fill(34, top + 1, 57, 34, top + 8, 57, "iron_bars"); v.set(34, top + 9, 57, "lightning_rod");
        for (int x = 18; x < 30; x += 4) for (int a = 0; a < 3; a++) for (int b = 0; b < 3; b++) v.set(x + a, top + 1 + (b + 1) / 2, 48 + b, SolarField.panel(b % 2 == 0 ? "top" : "bottom"));
    }

    /** Esfera armilar: tres aros de cobre. Va después del desgaste, que se la llevaría por ser tan fina. */
    private void armillary() {
        for (int a = -4; a <= 4; a++) for (int h = -4; h <= 4; h++) for (int b = -4; b <= 4; b++) {
            double l = Math.sqrt(a * a + b * b + h * h);
            if (l < 3.5 || l > 4.5) continue;
            if (a == 0 || h == 0 || b == h) v.set(PX + a, G + 8 + h, PZ + b, a == 0 ? "waxed_weathered_cut_copper" : h == 0 ? "waxed_exposed_cut_copper" : "waxed_oxidized_cut_copper");
        }
        v.set(PX, G + 8, PZ, "gold_block"); v.fill(PX, G + 5, PZ, PX, G + 7, PZ, "lightning_rod"); v.fill(PX, G + 9, PZ, PX, G + 11, PZ, "lightning_rod");
    }

    private void outside(Theme th) {
        // pedestal de la esfera
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) { double l = Math.hypot(a, b); if (l < 3.4) v.set(PX + a, G + 1, PZ + b, l > 2.4 ? "smooth_stone_slab" : "polished_andesite"); }
        v.fill(PX, G + 2, PZ, PX, G + 3, PZ, "andesite_wall");
        for (int[] c : new int[][]{{-7, 0}, {7, 0}, {-5, -5}, {5, -5}}) v.set(PX + c[0], G + 1, PZ + c[1], B.f("another_furniture:oak_bench|oak_stairs", c[0] < 0 ? E : WE));
        // mirador con prismáticos
        for (int x = 12; x <= 72; x++) v.set(x, G + 1, 80, x % 6 == 0 ? "stone_brick_wall" : "iron_bars");
        for (int x = 18; x <= 66; x += 12) { v.set(x, G + 1, 78, "polished_deepslate_wall"); v.set(x, G + 2, 78, B.f("observer", SO)); v.set(x + 4, G + 1, 76, B.f("another_furniture:oak_bench|oak_stairs", SO)); }
        for (int x = 4; x <= 32; x += 4) if (r.chance(.5)) Wrecks.park(v, r, Wrecks.anyCar(r), x, 2, r.pick(N, SO));
        for (int[] c : new int[][]{{37, 15}, {46, 10}, {50, 32}, {14, 40}, {62, 32}, {30, 72}, {52, 72}}) { v.fill(c[0], G + 1, c[1], c[0], G + 5, c[1], LaunchControl.POST); v.set(c[0], G, c[1], "smooth_stone"); v.set(c[0], G + 6, c[1], "createdeco:yellow_iron_lamp[facing=up,lit=" + r.chance(.3) + "]|lantern"); }
        for (int[] t : new int[][]{{6, 20}, {30, 26}, {34, 42}, {72, 8}, {78, 40}, {76, 66}, {8, 70}, {64, 6}}) if (r.chance(.75)) Homes.tree(v, r, t[0], G + 1, t[1], th);
    }
}
