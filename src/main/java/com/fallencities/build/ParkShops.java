package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Edificios del parque de diversiones, con el frente al norte: puerta con taquillas, tiendas, puestos, casa del terror, escenario, restaurante y faro. */
public final class ParkShops {
    public static final int GATE_W = 45, GATE_D = 11, SHOP_W = 13, SHOP_D = 12, STALL = 5, HOUSE_W = 29, HOUSE_D = 23, STAGE_W = 28, STAGE_D = 18, FOOD_W = 26, FOOD_D = 18, ROCK = 29;

    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    private static final String[] GAY = {"red", "light_blue", "yellow", "lime", "magenta", "orange", "blue", "pink"};
    private static final String FLOOR = "polished_andesite*5,smooth_stone*2,andesite";

    private ParkShops() {}

    /** Para mirarlos sueltos: la última cifra de la semilla elige cuál. */
    public static Vox make(long seed, Theme th) {
        return switch ((int) Math.floorMod(seed, 10L)) { case 0 -> gate(seed, th); case 1 -> shop(seed, th, 0); case 2 -> shop(seed, th, 1); case 3 -> shop(seed, th, 2); case 4 -> stall(seed, th); case 5 -> house(seed, th); case 6 -> stage(seed, th); case 7 -> food(seed, th); default -> lighthouse(seed, th); };
    }

    private static Vox done(Vox v, Rand r, Theme th, double weather, double green) { Finish.last(v, r, .3 * FCConfig.RUIN.get(), th, false, weather, green * FCConfig.GREEN.get()); return v; }

    /** Toldo a rayas de dos de fondo, con su caída delante. */
    private static void awning(Vox v, Rand r, int x0, int x1, int y, int z, String c) {
        for (int x = x0; x <= x1; x++) { if (r.chance(.07)) continue; String w = ((x - x0) / 2 % 2 == 0 ? c : "white") + "_wool"; v.set(x, y, z, w); if (x % 2 == 0) v.set(x, y - 1, z, B.f("white_wall_banner".replace("white", (x - x0) / 2 % 2 == 0 ? c : "white"), N)); }
    }

    /** Puerta: dos torreones con cucurucho, arco con el rótulo, tornos y una taquilla a cada lado. El paso es de 15 y queda en el centro. */
    public static Vox gate(long seed, Theme th) {
        Rand r = new Rand(seed); int g = 1, c = GATE_W / 2, y1 = g + 9; Vox v = new Vox(GATE_W, 31, GATE_D, g); Rooms m = new Rooms(v, r.fork(3)); long s = r.next();
        v.fill(0, g, 0, GATE_W - 1, g, GATE_D - 1, B.mix(FLOOR), s);
        B.Mix blue = B.mix("blue_concrete*14,blue_terracotta"), red = B.mix("red_concrete*12,red_terracotta"), wall = B.mix("white_concrete*10,white_terracotta*2,light_gray_concrete"), gold = B.mix("yellow_concrete*8,yellow_terracotta");
        for (int k = -1; k <= 1; k += 2) {
            int t = c + 11 * k; // torreón de 7 de lado, hueco por dentro
            for (int y = g + 1; y <= g + 19; y++) for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                double d = Math.hypot(x, z); if (d > 3.6) continue;
                boolean win = y > g + 12 && y < g + 17 && (x == 0 || z == 0);
                v.set(t + x, y, 5 + z, d > 2.6 ? win ? B.s("yellow_stained_glass") : (y % 5 == 0 ? gold : y / 5 % 2 == 0 ? red : wall).at(s, x, y, z) : B.AIR);
            }
            for (int y = 0; y < 9; y++) { double q = 4.6 - y * .52; for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) if (Math.hypot(x, z) <= q && (k < 0 || y < 7)) v.set(t + x, g + 20 + y, 5 + z, blue.at(s, x, y, z)); }
            if (k < 0) v.set(t, g + 29, 5, "lightning_rod");
            // taquilla: mostrador al norte con dos ventanillas y puerta por dentro
            int a = k < 0 ? 0 : c + 15, b = a + 7;
            v.fill(a, g + 1, 2, b, g + 5, 8, wall, s); v.fill(a + 1, g + 1, 3, b - 1, g + 4, 7, B.AIR); v.fill(a, g + 6, 1, b, g + 6, 9, red, s); v.fill(a, g + 7, 2, b, g + 7, 8, wall, s);
            for (int x : new int[]{a + 1, a + 5}) { v.fill(x, g + 2, 2, x + 1, g + 3, 2, B.AIR); for (int q = 0; q < 2; q++) { v.set(x + q, g + 2, 2, "iron_bars"); v.set(x + q, g + 1, 3, "smooth_stone"); } }
            v.door(a + 3, g + 1, 8, "spruce_door", S, r.chance(.6), false); m.keepOpen(a + 3, 7);
            awning(v, r, a, b, g + 5, 1, k < 0 ? "red" : "blue"); m.loot(a + 1, g + 1, 7, "theme_park"); m.loot(b - 1, g + 1, 7, "office"); m.chair(a + 4, g + 1, 5, N);
        }
        v.fill(c - 8, y1, 4, c + 8, y1, 6, gold, s); // arco: lo de abajo une los torreones y encima va el cartel, de lado a lado
        v.fill(1, y1 + 1, 1, GATE_W - 2, y1 + 1, 1, gold, s); v.fill(1, y1 + 2, 1, GATE_W - 2, y1 + 8, 1, blue, s); v.fill(1, y1 + 9, 1, GATE_W - 2, y1 + 9, 1, gold, s);
        String text = "LUNA PAR\u041A"; int w = -1; for (int k = 0; k < text.length(); k++) w += Glyphs.wide(text.charAt(k)) + 1;
        Glyphs.put(v, r, c + w / 2, y1 + 3, 0, N, text, "yellow_concrete", .05);
        for (int x : new int[]{c - 14, c - 8, c + 8, c + 14}) v.fill(x, y1 + 2, 2, x, y1 + 2, 3, "polished_blackstone");
        for (int x = c - 7; x <= c + 7; x += 3) { if (r.chance(.15)) continue; v.fill(x, g + 1, 4, x, g + 1, 6, "smooth_stone"); v.set(x, g + 2, 5, "iron_bars"); } // tornos: quedan pasos de dos
        return done(v, r, th, .08, .25);
    }

    /** Tienda de una planta con fachada de colores, toldo y remate. kind = qué vende. */
    public static Vox shop(long seed, Theme th, int kind) {
        Rand r = new Rand(seed); int g = 1, w = SHOP_W - 1, d = SHOP_D - 1; Vox v = new Vox(SHOP_W, 17, SHOP_D, g); Rooms m = new Rooms(v, r.fork(3)); long s = r.next();
        String c = GAY[Math.floorMod((int) (seed >> 8), 8)], c2 = GAY[Math.floorMod((int) (seed >> 8) + 3, 8)];
        B.Mix a = B.mix(c + "_concrete*14," + c + "_terracotta"), b = B.mix(c2 + "_concrete*12," + c2 + "_terracotta");
        v.fill(0, 0, 0, w, g, d, B.mix("smooth_stone*4,andesite"), s); v.fill(1, g, 2, w - 1, g, d - 1, B.mix("spruce_planks*4,oak_planks"), s);
        v.fill(0, g + 1, 1, w, g + 6, d, B.mix("white_concrete*10,white_terracotta"), s); v.fill(1, g + 1, 2, w - 1, g + 5, d - 1, B.AIR);
        v.fill(0, g + 1, 1, w, g + 7, 1, a, s); v.fill(0, g + 6, 1, w, g + 6, 1, b, s);
        for (int x = 0; x <= w; x++) { // remate: cuadrado, escalonado o redondo
            int q = Math.abs(x - w / 2), h = switch (kind % 3) { case 0 -> q < 3 ? 5 : q < 5 ? 3 : 1; case 1 -> (int) (5.5 - q * .8); default -> (int) Math.round(Math.sqrt(Math.max(0, 40 - q * q)) - 1.5); };
            for (int y = 1; y <= h; y++) v.set(x, g + 7 + y, 1, y == h ? b.at(s, x, y, 0) : a.at(s, x, y, 0));
        }
        for (int x = 1; x < w; x += 2) v.set(x, g + 7, 0, r.chance(.8) ? "redstone_lamp" : "air");
        for (int x : new int[]{1, 2, 3, w - 3, w - 2, w - 1}) for (int y = 2; y <= 3; y++) v.set(x, g + y, 1, r.chance(.5) ? "glass_pane" : "air");
        v.fill(5, g + 1, 1, 7, g + 3, 1, B.AIR); m.keepOpen(5, 1); m.keepOpen(6, 1); m.keepOpen(7, 1);
        awning(v, r, 0, w, g + 5, 0, c);
        m.keepOpen(6, 2); int y = g + 1;
        if (kind == 2) { // recreativos
            for (int x = 2; x <= w - 2; x += 2) for (int z : new int[]{5, 8}) if (r.chance(.75)) { v.set(x, y, z, "black_concrete"); v.set(x, y + 1, z, r.chance(.2) ? "redstone_lamp" : GAY[r.i(8)] + "_glazed_terracotta"); v.set(x, y + 2, z, "black_concrete"); v.set(x, y, z - 1, B.f("polished_blackstone_stairs", S)); }
            m.loot(1, y, d - 1, "theme_park"); m.loot(w - 1, y, d - 1, "theme_park");
        } else if (kind == 1) { // tiro al blanco: mostrador, premios de peluche y dianas al fondo
            for (int x = 1; x < w; x++) if (x < 6 || x > 7) v.set(x, y, 5, "spruce_planks");
            for (int x = 2; x < w - 1; x += 2) { v.set(x, y + 1 + x / 2 % 2, d - 1, "target"); v.set(x, y, d - 1, "hay_block"); if (r.chance(.6)) v.set(x + 1, y + 3, d - 1, GAY[r.i(8)] + "_wool"); }
            m.loot(1, y, 6, "theme_park"); m.loot(w - 1, y, 6, "guns");
        } else { m.furnish(r.pick("shop_food", "shop_clothes", "shop_electronics"), 1, 2, w - 1, d - 1, y, 5); m.loot(1, y, d - 1, "theme_park"); }
        if (r.chance(.4)) m.spawner(w / 2 + 2, y, d - 1, Mobs.Kind.WALKERS);
        if (r.chance(.3)) Finish.blast(v, r, r.i(2, 10), g + 7, 7, 2.6);
        return done(v, r, th, .12, .4);
    }

    /** Puesto de 5 x 5 con techo de carpa. */
    public static Vox stall(long seed, Theme th) {
        Rand r = new Rand(seed); int g = 1; Vox v = new Vox(STALL, 9, STALL, g); Rooms m = new Rooms(v, r.fork(3)); String c = GAY[r.i(8)];
        v.fill(0, g, 0, 4, g, 4, "smooth_stone");
        for (int x = 0; x < 5; x += 4) for (int z = 0; z < 5; z += 4) v.fill(x, g + 1, z, x, g + 3, z, "birch_fence");
        for (int x = 1; x < 4; x++) { v.set(x, g + 1, 0, c + "_concrete"); v.set(x, g + 2, 0, "birch_pressure_plate"); if (x != 2) v.set(x, g + 1, 4, c + "_terracotta"); }
        for (int z = 1; z < 4; z++) for (int x = 0; x < 5; x += 4) v.set(x, g + 1, z, "white_concrete");
        for (int y = 0; y < 3; y++) for (int x = y; x < 5 - y; x++) for (int z = y; z < 5 - y; z++) if (y > 0 || x == 0 || z == 0 || x == 4 || z == 4) { if (!r.chance(.06)) v.set(x, g + 4 + y, z, ((x + (z == 0 || z == 4 ? 0 : z)) % 2 == 0 ? c : "white") + "_wool"); }
        m.loot(1, g + 1, 3, "theme_park"); if (r.chance(.5)) v.set(3, g + 1, 3, r.pick("cauldron", "smoker", "composter"));
        return done(v, r, th, .08, .2);
    }

    private static final String[] SKULL = {
            "...#########...", "..###########..", ".#############.", ".#############.", ".##...###...##.", ".##....#....##.", ".##...###...##.", "..#####.#####..", "...###...###...", "...#########...", "...#.#.#.#.#..."};

    /** Casa del terror: laberinto oscuro de dos plantas con jaulas, ataúdes y dos escaleras; se entra por la boca de la calavera. */
    public static Vox house(long seed, Theme th) {
        Rand r = new Rand(seed); int g = 1, w = HOUSE_W - 1, z0 = 2, d = z0 + 20, up = g + 6; Vox v = new Vox(HOUSE_W, 25, HOUSE_D, g); Rooms m = new Rooms(v, r.fork(3)); long s = r.next();
        B.Mix out = B.mix("deepslate_bricks*8,cracked_deepslate_bricks*2,purple_terracotta"), in = B.mix("black_concrete*4,gray_concrete*2,dark_oak_planks*3"), fl = B.mix("dark_oak_planks*6,spruce_planks,gray_concrete");
        v.fill(0, 0, 0, w, 0, d, "stone"); v.fill(0, g, 0, w, g, d, fl, s); v.fill(0, g + 1, z0, w, up + 6, d, out, s); v.fill(1, g + 1, z0 + 1, w - 1, up - 1, d - 1, B.AIR); v.fill(1, up, z0 + 1, w - 1, up, d - 1, fl, s); v.fill(1, up + 1, z0 + 1, w - 1, up + 5, d - 1, B.AIR);
        maze(v, m, r, s, in, g + 1, 4, true); maze(v, m, r, s, in, up + 1, 3, false);
        for (int x : new int[]{1, w - 2}) { v.fill(x, up, z0 + 12, x + 1, up, z0 + 15, B.AIR); Works.flight(v, x + (S.getClockWise() == W ? 1 : 0), z0 + 12, g, 5, 2, S); }
        // tejado a dos aguas quebrado, con almenas de madera
        for (int y = 0; y < 5; y++) for (int x = 0; x <= w; x++) for (int z = z0 + y * 2; z <= d - y * 2; z++) if (z < z0 + y * 2 + 2 || z > d - y * 2 - 2 || y == 4 || x == 0 || x == w) if (!(r.chance(.03))) v.set(x, up + 7 + y, z, B.mix("dark_oak_planks*4,purple_terracotta*2,black_terracotta").at(s, x, y, z));
        // fachada: calavera de hueso, con la puerta en la boca
        v.fill(3, g + 1, 1, w - 3, g + 19, 1, B.mix("purple_concrete*6,purple_terracotta,black_concrete*2"), s);
        for (int y = 0; y < SKULL.length; y++) for (int x = 0; x < 15; x++) { char k = SKULL[SKULL.length - 1 - y].charAt(x); if (k == '#') v.set(w / 2 - 7 + x, g + 5 + y, 0, B.mix("bone_block*6,white_terracotta,calcite").at(s, x, y, 0)); else if (y > 2 && y < 8 && x > 2 && x < 12) v.set(w / 2 - 7 + x, g + 5 + y, 1, y == 5 && (x == 4 || x == 10) ? "shroomlight" : "black_concrete"); }
        v.fill(w / 2 - 1, g + 1, 0, w / 2 + 1, g + 3, z0, B.AIR); v.fill(w / 2 - 1, g + 4, 0, w / 2 + 1, g + 4, 0, "red_concrete");
        for (int x : new int[]{4, w - 4}) { v.fill(x, g + 1, 0, x, g + 2, 0, "polished_blackstone_wall"); v.set(x, g + 3, 0, B.f("jack_o_lantern", N)); }
        v.fill(3, g + 20, 1, w - 3, g + 20, 1, "dark_oak_fence");
        return done(v, r, th, .06, .25);
    }

    /** Laberinto de 7 x 5 casillas de tres bloques. Las dos escaleras ocupan las casillas de las esquinas del fondo. */
    private static void maze(Vox v, Rooms m, Rand r, long s, B.Mix wall, int y, int h, boolean low) {
        int nx = 7, nz = 5; boolean[][] east = new boolean[nx][nz], south = new boolean[nx][nz], seen = new boolean[nx][nz];
        int hole = low ? 4 : 3; seen[0][hole] = seen[nx - 1][hole] = true; // abajo, el hueco bajo la escalera; arriba, el ojo
        java.util.ArrayDeque<int[]> st = new java.util.ArrayDeque<>(); st.push(new int[]{3, 0}); seen[3][0] = true;
        while (!st.isEmpty()) {
            int[] a = st.peek(); int o = r.i(4); boolean go = false;
            for (int q = 0; q < 4 && !go; q++) {
                Direction t = Direction.from2DDataValue((o + q) % 4); int x = a[0] + t.getStepX(), z = a[1] + t.getStepZ();
                if (x < 0 || z < 0 || x >= nx || z >= nz || seen[x][z]) continue;
                seen[x][z] = go = true; if (t == E) east[a[0]][a[1]] = true; if (t == W) east[x][z] = true; if (t == S) south[a[0]][a[1]] = true; if (t == N) south[x][z] = true;
                st.push(new int[]{x, z});
            }
            if (!go) st.pop();
        }
        for (int q = 0; q < 4; q++) { int x = r.i(1, 4), z = r.i(0, 3); if (r.chance(.5)) east[x][z] = true; else south[x][z] = true; } // algún atajo
        for (int x = 0; x < nx; x++) for (int z = 0; z < nz; z++) {
            int px = 1 + x * 4, pz = 3 + z * 4;
            boolean stair = (x == 0 || x == nx - 1) && z >= 3;
            if (x < nx - 1 && !east[x][z]) v.fill(px + 3, y, pz, px + 3, y + h, pz + 2, wall, s);
            if (z < nz - 1 && !south[x][z] && !(stair && z == 3)) v.fill(px, y, pz + 3, px + 2, y + h, pz + 3, wall, s);
            if (x < nx - 1 && z < nz - 1) v.fill(px + 3, y, pz + 3, px + 3, y + h, pz + 3, "black_concrete");
            if (stair || x == 3 && z == 0 && low) continue;
            int walls = (x > 0 && !east[x - 1][z] || x == 0 ? 1 : 0) + (!east[x][z] ? 1 : 0) + (z > 0 && !south[x][z - 1] || z == 0 ? 1 : 0) + (!south[x][z] ? 1 : 0), k = r.i(9);
            if (walls >= 3) { m.loot(px + 1, y, pz + 1, r.chance(.7) ? "theme_park" : "storage", Direction.UP); v.set(px, y, pz, "skeleton_skull"); if (r.chance(.7)) m.spawner(px + 2, y, pz, Mobs.Kind.WALKERS); }
            else if (k == 0) { v.set(px + 2, y, pz, "bone_block"); v.set(px + 2, y + 1, pz, "wither_skeleton_skull"); }
            else if (k == 1) v.fill(px, y, pz, px, y + h - 1, pz, "iron_bars");
            else if (k == 2) v.set(px + 2, y, pz + 2, B.f("jack_o_lantern", r.pick(N, S, E, W)));
            else if (k == 3) { v.set(px, y, pz, B.f("dark_oak_trapdoor", N)); v.set(px, y, pz + 2, "red_candle[lit=true]"); }
            else if (k == 4) v.set(px, y, pz + 2, "soul_lantern");
            for (int q = 0; q < 2; q++) if (r.chance(.4)) v.set(px + r.i(3), y + h - 1, pz + r.i(3), "cobweb");
        }
    }

    /** Escenario con concha de costillas de colores y bancos delante. */
    public static Vox stage(long seed, Theme th) {
        Rand r = new Rand(seed); int g = 1, w = STAGE_W - 1, c = STAGE_W / 2; Vox v = new Vox(STAGE_W, 17, STAGE_D, g); Rooms m = new Rooms(v, r.fork(3)); long s = r.next();
        v.fill(0, g, 0, w, g, STAGE_D - 1, B.mix(FLOOR), s); v.fill(3, g + 1, 9, w - 3, g + 1, 17, B.mix("spruce_planks*5,dark_oak_planks,stripped_spruce_log[axis=x]"), s);
        for (int x = 3; x <= w - 3; x++) v.set(x, g + 1, 9, x == c || x == c + 1 || x == c - 1 ? B.f("spruce_stairs", S) : B.s("red_concrete"));
        for (int z = 10; z <= 17; z++) for (int x = 0; x <= w; x++) for (int y = g + 1; y < 17; y++) { double q = Math.hypot((x - c + .5) / 13.2, (y - g - 1) / (14.2 - (z - 10) * .7)); if (q <= 1 && (q > .9 || z == 17) && !(z < 17 && z > 11 && Noise.n2(s, x / 4., z / 3.) > .8)) v.set(x, y, z, (z == 17 ? B.mix("blue_concrete*8,blue_terracotta") : z % 2 == 0 ? B.mix("orange_concrete*8,orange_terracotta") : B.mix("white_concrete*8,white_terracotta")).at(s, x, y, z)); }
        for (int x = 4; x < w - 3; x += 6) { v.set(x, g + 2, 15, "note_block"); if (r.chance(.6)) v.set(x, g + 3, 15, "jukebox"); }
        for (int x : new int[]{5, w - 5}) v.fill(x, g + 2, 11, x, g + 4, 11, "black_concrete"); // altavoces
        for (int z = 1; z < 8; z += 2) for (int x = 3; x <= w - 3; x++) if (Math.abs(x - c + .5) > 1.6 && !r.chance(.16)) v.set(x, g + 1, z, B.f("spruce_stairs", N)); // respaldo al norte: se mira al sur
        m.loot(c + 5, g + 2, 16, "theme_park"); m.loot(c - 6, g + 2, 16, "theme_park"); m.spawner(c, g + 2, 15, Mobs.Kind.WALKERS);
        return done(v, r, th, .1, .3);
    }

    /** Restaurante: comedor con cristalera, cocina detrás y rótulo en la cubierta. */
    public static Vox food(long seed, Theme th) {
        Rand r = new Rand(seed); int g = 1, w = FOOD_W - 1, d = FOOD_D - 1; Vox v = new Vox(FOOD_W, 16, FOOD_D, g); Rooms m = new Rooms(v, r.fork(3)); long s = r.next();
        v.fill(0, 0, 0, w, g, d, B.mix("smooth_stone*5,andesite"), s); v.fill(0, g + 1, 1, w, g + 6, d, B.mix("white_concrete*12,white_terracotta,light_gray_concrete"), s); v.fill(1, g + 1, 2, w - 1, g + 5, d - 1, B.AIR);
        for (int x = 1; x < w; x++) for (int z = 2; z < d; z++) v.set(x, g, z, (x + z) % 2 == 0 ? "white_concrete" : "red_terracotta");
        for (int x = 0; x <= w; x++) { if (x % 4 != 0) v.fill(x, g + 2, 1, x, g + 4, 1, r.chance(.55) ? "glass_pane" : "air"); v.set(x, g + 6, 1, x / 2 % 2 == 0 ? "red_concrete" : "white_concrete"); v.set(x, g + 7, 1, "red_concrete"); v.set(x, g + 7, d, "red_concrete"); }
        for (int z = 1; z <= d; z++) { v.set(0, g + 7, z, "red_concrete"); v.set(w, g + 7, z, "red_concrete"); if (z % 4 != 1 && z < 11) for (int x : new int[]{0, w}) v.fill(x, g + 2, z, x, g + 4, z, "glass_pane"); }
        v.fill(1, g + 1, 12, w - 1, g + 5, 12, "red_terracotta"); v.fill(4, g + 2, 12, 9, g + 3, 12, B.AIR); v.fill(14, g + 1, 12, 15, g + 3, 12, B.AIR); m.keepOpen(14, 12); m.keepOpen(15, 12);
        v.fill(12, g + 1, 1, 14, g + 3, 1, B.AIR); for (int x = 12; x < 15; x++) m.keepOpen(x, 1);
        v.door(w - 3, g + 1, d, "iron_door", S, true, false); m.keepOpen(w - 3, d);
        awning(v, r, 0, w, g + 5, 0, "red");
        m.loot(1, g + 1, 11, "theme_park"); m.loot(w - 1, g + 1, d - 1, "kitchen"); m.furnish("diner", 1, 2, w - 1, 11, g + 1, 5); m.furnish("kitchen", 1, 13, w - 1, d - 1, g + 1, 5); m.spawner(18, g + 1, 14, Mobs.Kind.WALKERS);
        int n = -1; for (char q : "DINER".toCharArray()) n += Glyphs.wide(q) + 1;
        Glyphs.put(v, r, w / 2 + n / 2, g + 8, 1, N, "DINER", "yellow_concrete", .06);
        Finish.blast(v, r, 20, g + 7, 9, 3);
        return done(v, r, th, .1, .4);
    }

    /** Faro de roca rojiza sobre su peñón, con escalera de caracol y linterna azul. Se sube al peñón desde el frente. */
    public static Vox lighthouse(long seed, Theme th) {
        Rand r = new Rand(seed); int g = 4, c = ROCK / 2, base = g + 5, top = g + 37; Vox v = new Vox(ROCK, top + 14, ROCK, g); Rooms m = new Rooms(v, r.fork(3)); long s = r.next();
        B.Mix rock = B.mix("granite*7,terracotta*2,brown_terracotta,stone,andesite,tuff"), wall = B.mix("granite*6,polished_granite*3,terracotta*2,brown_terracotta,bricks"), roof = B.mix("light_blue_terracotta*3,cyan_terracotta*2,blue_terracotta");
        for (int x = 0; x < ROCK; x++) for (int z = 0; z < ROCK; z++) { // peñón, más alto junto al faro
            double d = Math.hypot(x - c, z - c), n = Noise.fbm(s, x * .16, z * .16), h = Math.min(5, (14.6 - d) * 1.05 + (n - .5) * 7); if (d > 14.4 || h < -3) continue;
            if (d < 6.6) h = 5; else if (n > .62 && d > 7.5) h += 2.5;
            for (int y = 0; y <= g + Math.round(h); y++) v.set(x, y, z, rock.at(s, x, y, z));
        }
        for (int z = 0; z < 9; z++) for (int x = c - 1; x <= c + 1; x++) { // subida labrada en la roca
            int y = g + Math.max(0, Math.min(5, z - 2)); v.fill(x, 0, z, x, y - 1, z, rock, s); v.set(x, y, z, z > 2 && z < 8 ? B.f("polished_granite_stairs", S) : B.s("polished_granite")); v.fill(x, y + 1, z, x, y + 7, z, B.AIR);
        }
        for (int y = base + 1; y <= top; y++) { double R = 5.4 - (y - base) * .03; for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) { double d = Math.hypot(x, z); if (d <= R) v.set(c + x, y, c + z, d > 3.4 ? wall.at(s, c + x, y, c + z) : B.AIR); } }
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) if (Math.hypot(x, z) <= 3.4) v.set(c + x, base, c + z, "polished_andesite");
        for (int y = base + 6; y < top - 4; y += 8) for (int q = 0; q < 2; q++) { int t = y / 8 % 2 == 0 ? 1 : -1; for (int k = 3; k < 7; k++) { v.set(c + t * k, y + q, c, k == 5 ? "glass_pane" : "air"); v.set(c, y + 4 + q, c + t * k, k == 5 ? "glass_pane" : "air"); } }
        v.fill(c - 1, base + 1, c - 6, c + 1, base + 3, c - 3, B.AIR); v.set(c - 1, base + 3, c - 5, wall.at(s, 1, 1, 1)); v.set(c + 1, base + 3, c - 5, wall.at(s, 2, 1, 1));
        v.fill(c - 1, base + 1, c - 1, c + 1, top, c + 1, wall, s); // alma de la escalera: medio bloque por casilla alrededor
        int[][] ring = new int[16][]; for (int k = 0; k < 4; k++) { ring[k] = new int[]{-2 + k, -2}; ring[4 + k] = new int[]{2, -2 + k}; ring[8 + k] = new int[]{2 - k, 2}; ring[12 + k] = new int[]{-2, 2 - k}; }
        int steps = 2 * (top - base); 
        for (int k = 0; k < steps; k++) { int[] q = ring[(k + 4) % 16]; int y = base + 1 + k / 2; v.set(c + q[0], y, c + q[1], "polished_granite_slab[type=" + (k % 2 == 0 ? "bottom" : "top") + "]"); if (Math.abs(q[0]) == 2 && Math.abs(q[1]) < 2) { int e = q[0] > 0 ? 3 : -3; if (v.empty(c + e, y, c + q[1])) v.set(c + e, y, c + q[1], wall.at(s, k, y, 0)); } else if (Math.abs(q[1]) == 2 && Math.abs(q[0]) < 2 && y > base + 3) { int e = q[1] > 0 ? 3 : -3; if (v.empty(c + q[0], y, c + e)) v.set(c + q[0], y, c + e, wall.at(s, k, y, 0)); } }
        // galería con barandilla, linterna y cúpula
        int[] last = ring[(steps + 3) % 16];
        for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) { double d = Math.hypot(x, z); boolean eye = false; for (int k = 0; k < 5; k++) { int[] q = ring[(steps + 3 - k + 16) % 16]; eye |= q[0] == x && q[1] == z; }
            if (d <= 7 && !eye) v.set(c + x, top, c + z, d > 5.6 ? "polished_andesite" : "smooth_stone"); if (d > 6 && d <= 7) v.set(c + x, top + 1, c + z, "iron_bars");
            if (d <= 4.6 && d > 3.6) for (int y = 1; y < 6; y++) v.set(c + x, top + y, c + z, y == 1 || x == 0 || z == 0 || Math.abs(x) == Math.abs(z) ? "cyan_terracotta" : r.chance(.75) ? "light_blue_stained_glass" : "air");
            for (int y = 0; y < 6; y++) if (d <= 5.4 - y * y * .17 && (d > 4.2 - y * y * .17 || y == 5)) v.set(c + x, top + 6 + y, c + z, roof.at(s, x, y, z)); }
        v.fill(c - 1, top + 1, c - 1, c + 1, top + 6, c + 1, B.AIR); v.set(c, top + 1, c, "iron_block"); v.set(c, top + 2, c, "sea_lantern"); v.set(c, top + 3, c, "sea_lantern"); v.set(c, top + 12, c, "lightning_rod");
        v.fill(c - 1, top + 1, c + 4, c, top + 2, c + 5, B.AIR); // salida a la galería
        m.loot(c + 1, top + 1, c, "theme_park", Direction.UP); m.spawner(c - 1, top + 1, c, Mobs.Kind.WALKERS);
        return done(v, r, th, .05, .15);
    }
}
