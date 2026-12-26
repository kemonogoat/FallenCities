package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Atracciones del parque de diversiones, cada una en su volumen con el frente al norte. La capa g es el suelo.
 * El carrusel gira con Create; la noria tiene el eje en {@link #WHEEL_HUB} y todo lo que giraría queda entre las z de {@link #WHEEL_Z}.
 */
public final class ParkRides {
    /** Lado o ancho y fondo de cada una. */
    public static final int WHEEL_W = 51, WHEEL_D = 19, SWING = 29, DROP = 15, CARO = 23, CARS_W = 32, CARS_D = 24, SHIP_W = 31, SHIP_D = 15, CUPS = 21;
    /** Noria: eje (x, alto sobre el suelo, z), radio, y primera y última z de la rueda. El eje va a lo largo de z. */
    public static final int[] WHEEL_HUB = {25, 26, 9}, WHEEL_Z = {6, 12};
    public static final int WHEEL_R = 21;
    /** Carrusel: centro, profundidad del foso y alto y radio de lo que gira, que empieza un bloque sobre el suelo. */
    public static final int CARO_C = 11, CARO_PIT = 7, CARO_H = 13, CARO_R = 8;

    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    private static final String[] GAY = {"red", "yellow", "light_blue", "lime", "orange", "magenta", "blue", "pink"};
    private static final String LAMP = "createdeco:yellow_iron_lamp[facing=%s,lit=%s]|lantern";

    private ParkRides() {}

    /** Para mirarlas sueltas: la última cifra de la semilla elige cuál. */
    public static Vox make(long seed, Theme th) {
        return switch ((int) Math.floorMod(seed, 10L)) { case 0 -> wheel(seed, th); case 1 -> swing(seed, th); case 2 -> drop(seed, th, false); case 3 -> drop(seed, th, true); case 4 -> carousel(seed, th); case 5 -> cars(seed, th); case 6 -> ship(seed, th); default -> cups(seed, th); };
    }

    static B.Mix paint(String c) { return B.mix(c + "_concrete*12," + c + "_terracotta"); }

    private static Vox done(Vox v, Rand r, Theme th, double weather, double green) { Finish.last(v, r, .2 * FCConfig.RUIN.get(), th, false, weather, green * FCConfig.GREEN.get()); return v; }

    private static void bar(Vox v, double x0, double y0, double z0, double x1, double y1, double z1, B.Mix b) {
        int n = (int) Math.ceil(Math.max(Math.abs(y1 - y0), Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0)))) * 2;
        for (int k = 0; k <= n; k++) { int x = (int) Math.round(x0 + (x1 - x0) * k / n), y = (int) Math.round(y0 + (y1 - y0) * k / n), z = (int) Math.round(z0 + (z1 - z0) * k / n); if (v.empty(x, y, z)) v.set(x, y, z, b.at(7, x, y, z)); }
    }

    private static void disc(Vox v, int cx, int y, int cz, double rad, B.Mix b) { for (int x = (int) -rad - 1; x <= rad + 1; x++) for (int z = (int) -rad - 1; z <= rad + 1; z++) if (Math.hypot(x, z) <= rad) v.set(cx + x, y, cz + z, b.at(11, x, y, z)); }

    /** Radiales de dos colores, como una sombrilla. */
    private static void fan(Vox v, int cx, int y, int cz, double in, double rad, int n, B.Mix a, B.Mix b) {
        for (int x = (int) -rad - 1; x <= rad + 1; x++) for (int z = (int) -rad - 1; z <= rad + 1; z++) { double d = Math.hypot(x, z); if (d <= rad && d >= in) v.set(cx + x, y, cz + z, (Math.floorMod((int) Math.floor(Math.atan2(z, x) / Math.PI * n), 2) == 0 ? a : b).at(11, x, y, z)); }
    }

    /** Hacia dónde queda (x, z) visto desde el centro. */
    private static Direction out(double x, double z) { return Math.abs(x) > Math.abs(z) ? x > 0 ? E : W : z > 0 ? S : N; }

    /** Cuadro de mandos con su barril. */
    private static void desk(Rooms m, int x, int y, int z) { m.v.set(x, y, z, "iron_block"); m.v.set(x, y + 1, z, "lever[face=floor,facing=north]"); m.loot(x + 1, y, z, "theme_park", Direction.UP); }

    /* ---------- noria ---------- */

    /** Noria de catorce cabinas de colores: dos aros con radios, patas en A y andén. Falta alguna cabina, y una está en el suelo. */
    public static Vox wheel(long seed, Theme th) {
        Rand r = new Rand(seed); int g = 1, cx = WHEEL_HUB[0], hy = g + WHEEL_HUB[1], cz = WHEEL_HUB[2], R = WHEEL_R;
        Vox v = new Vox(WHEEL_W, hy + R + 4, WHEEL_D, g); Rooms m = new Rooms(v, r.fork(3));
        B.Mix rim = B.mix("white_concrete*20,light_gray_concrete,white_terracotta"), spoke = B.mix("light_blue_concrete*12,light_blue_terracotta,cyan_terracotta"), leg = B.mix("white_concrete*16,light_gray_concrete*2");
        v.fill(cx - 17, g, 1, cx + 17, g, WHEEL_D - 2, B.mix("smooth_stone*5,andesite*2,stone"), 7);
        for (int k = -1; k <= 1; k += 2) {
            int z = cz + 2 * k;
            for (int q = 0; q < 900; q++) { double a = q * Math.PI / 450; for (int t : new int[]{R, R - 5}) { int x = (int) Math.round(cx + Math.cos(a) * t), y = (int) Math.round(hy + Math.sin(a) * t); if (v.empty(x, y, z)) v.set(x, y, z, t == R ? rim.at(3, x, y, z) : spoke.at(3, x, y, z)); } }
            for (int q = 0; q < 14; q++) { double a = (q + .5) * Math.PI / 7; bar(v, cx, hy, z, cx + Math.cos(a) * (R - 1), hy + Math.sin(a) * (R - 1), z, spoke); }
            for (int x = -2; x <= 2; x++) for (int y = -2; y <= 2; y++) if (Math.abs(x) + Math.abs(y) < 4) v.set(cx + x, hy + y, z, "blue_concrete");
            for (int d = -1; d <= 1; d += 2) for (int w = 0; w < 2; w++) bar(v, cx + w * d, hy, cz + 6 * k, cx + (14 + w) * d, g, cz + 6 * k, leg);
            v.fill(cx - 7, g + 12, cz + 6 * k, cx + 7, g + 12, cz + 6 * k, leg, 5);
        }
        v.fill(cx, hy, cz - 7, cx, hy, cz + 7, "polished_blackstone");
        for (int k = -7; k <= 7; k += 14) v.fill(cx - 1, hy - 1, cz + k, cx + 1, hy + 1, cz + k, "blue_concrete");
        int gone = r.i(3, 11);
        for (int k = 0; k < 14; k++) { double a = Math.toRadians(-90 + k * 360. / 14); int x = (int) Math.round(cx + Math.cos(a) * R), y = (int) Math.round(hy + Math.sin(a) * R); v.fill(x, y, cz - 2, x, y, cz + 2, rim, 3); if (k != gone && k != gone + 1) cabin(v, x, y, cz, GAY[k % 7], false); }
        cabin(v, cx + (gone < 7 ? 12 : -12), g + 3, cz + 1, GAY[gone % 7], true);
        // andén a media altura de la cabina de abajo, con escalones por delante y por detrás
        for (int x = cx - 4; x <= cx + 4; x++) for (int k = -1; k <= 1; k += 2) { v.set(x, g + 1, cz + 3 * k, "smooth_stone"); v.set(x, g + 1, cz + 4 * k, B.f("stone_brick_stairs", k < 0 ? S : N)); }
        desk(m, cx + 6, g + 1, cz - 3); m.spawner(cx - 7, g + 1, cz, Mobs.Kind.WALKERS); m.loot(cx - 10, g + 1, cz + 3, "theme_park");
        return done(v, r, th, .06, .1);
    }

    /** Cabina de 3 x 3 colgada del punto (x, y); broken = estrellada en el suelo. */
    private static void cabin(Vox v, int x, int y, int z, String c, boolean broken) {
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
            boolean corner = a != 0 && b != 0;
            if (!broken || a + b < 1) v.set(x + a, y - 1, z + b, corner ? "white_concrete" : c + "_concrete");
            if (corner && (!broken || a < 0)) v.set(x + a, y - 2, z + b, "iron_bars"); else v.set(x + a, y - 2, z + b, B.AIR);
            if (y - 3 > 0) v.set(x + a, y - 3, z + b, a == 0 && b == 0 ? B.s("smooth_stone_slab") : a == 0 ? broken ? B.s("gravel") : B.s(c + "_concrete") : corner ? B.s(c + "_concrete") : B.f("birch_stairs", a > 0 ? E : W));
        }
    }

    /* ---------- torres ---------- */

    /** Columna de celosía de 5 x 5 con escala por dentro, de la capa y0 a la y1. */
    private static void mast(Vox v, int c, int y0, int y1, B.Mix b) {
        for (int y = y0; y <= y1; y++) for (int k = 0; k < 5; k++) { // diagonales en zigzag por las cuatro caras
            int f = Math.floorMod(y - y0, 8), q = f < 4 ? f : 8 - f;
            if (k != 0 && k != 4 && k != q && f != 0) continue;
            if (y < y0 + 4 && k > 0 && k < 4) continue; // paso a la escala
            for (int[] p : new int[][]{{c - 2 + k, c - 2}, {c + 2 - k, c + 2}, {c - 2, c + 2 - k}, {c + 2, c - 2 + k}}) v.set(p[0], y, p[1], b.at(5, p[0], y, p[1]));
        }
        v.fill(c, y0, c, c, y1, c, Works.STEEL);
        for (int y = y0; y <= y1; y++) v.set(c, y, c - 1, B.f("ladder", N));
    }

    /** Boca de la escala en lo alto: plataforma con barandilla y barril. */
    private static void deck(Vox v, Rooms m, int c, int y, int rad) {
        for (int x = -rad; x <= rad; x++) for (int z = -rad; z <= rad; z++) if (Math.hypot(x, z) <= rad + .3) { if (x != 0 || z != -1) v.set(c + x, y, c + z, Works.STEEL); }
        v.set(c, y, c - 1, B.f("ladder", N));
        for (int h = 1; h < 4; h++) for (int x = -rad; x <= rad; x++) for (int z = -rad; z <= rad; z++) if ((x != 0 || z != 0) && Math.hypot(x, z) <= rad + .3) v.set(c + x, y + h, c + z, B.AIR);
        v.fill(c, y + 1, c, c, y + 3, c, Works.STEEL);
        Works.edge(v, c - rad, c - rad, c + rad, c + rad, y + 1);
        m.loot(c + 1, y + 1, c + 1, "theme_park", Direction.UP);
    }

    /** Torre de sillas voladoras: mástil rojo de celosía, corona de sillas a media altura y los dos platos azules arriba. */
    public static Vox swing(long seed, Theme th) {
        Rand r = new Rand(seed); int g = 1, c = SWING / 2, ring = g + 52, top = g + 76;
        Vox v = new Vox(SWING, top + 16, SWING, g); Rooms m = new Rooms(v, r.fork(3)); B.Mix red = B.mix("red_concrete*14,red_terracotta"), blue = B.mix("blue_concrete*8,blue_terracotta");
        disc(v, c, g, c, 9.4, B.mix("smooth_stone*6,andesite,stone")); fan(v, c, g, c, 7, 9.4, 12, B.mix("red_terracotta"), B.mix("white_terracotta"));
        mast(v, c, g + 1, top, red);
        for (int k = 0; k < 40; k++) { double a = k * Math.PI / 20; int x = (int) Math.round(c + Math.cos(a) * 9), z = (int) Math.round(c + Math.sin(a) * 9); if (Math.abs(x - c) > 2 || z > c) v.set(x, g + 1, z, "iron_bars"); }
        // corona: aro, brazos y las sillas que quedan, colgando de sus cadenas
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) { double d = Math.hypot(x, z); if (d <= 5.2 && Math.max(Math.abs(x), Math.abs(z)) > 2) { v.set(c + x, ring, c + z, d > 4.2 ? "white_concrete" : "red_concrete"); if (d > 4.2) v.set(c + x, ring + 1, c + z, "blue_concrete"); } }
        for (int k = 0; k < 16; k++) {
            double a = (k + .5) * Math.PI / 8, x1 = c + Math.cos(a) * 13, z1 = c + Math.sin(a) * 13; int x = (int) Math.round(x1), z = (int) Math.round(z1);
            bar(v, c + Math.cos(a) * 5, ring + 1, c + Math.sin(a) * 5, x1, ring, z1, B.mix("white_concrete"));
            bar(v, c + Math.cos(a) * 3, ring + 7, c + Math.sin(a) * 3, c + Math.cos(a) * 11, ring + 1, c + Math.sin(a) * 11, B.mix("chain"));
            int n = r.i(4, 6); if (r.chance(.18)) n = r.i(1, 3); else { v.set(x, ring - n - 1, z, B.f("birch_stairs", out(x - c, z - c).getOpposite())); }
            v.fill(x, ring - n, z, x, ring - 1, z, "chain");
        }
        for (int[] d : new int[][]{{0, 7}, {1, 5}, {5, 11}, {6, 7}, {9, 4}}) disc(v, c, top + 1 + d[0], c, d[1] / 1.0, blue);
        deck(v, m, c, top - 2, 4); v.set(c, top - 1, c - 1, B.AIR);
        v.fill(c, top + 2, c, c, top + 11, c, "blue_concrete"); v.fill(c, top + 12, c, c, top + 14, c, "lightning_rod");
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (x != 0 || z != 0) v.fill(c + x, top + 2, c + z, c + x, top + 5, c + z, red, 3);
        desk(m, c - 6, g + 1, c + 2);
        for (int k = 0; k < 3; k++) v.set(c + r.i(-7, 7), g + 1, c + r.i(4, 7), B.f("birch_stairs", r.pick(N, S, E, W))); // sillas que cayeron
        return done(v, r, th, .06, .06);
    }

    /** Torre de caída libre: mástil oscuro con remate de estrella naranja. crashed = la góndola se soltó y está al pie. */
    public static Vox drop(long seed, Theme th, boolean crashed) {
        Rand r = new Rand(seed); int g = 1, c = DROP / 2, top = g + 60;
        Vox v = new Vox(DROP, top + 14, DROP, g); Rooms m = new Rooms(v, r.fork(3)); B.Mix dark = B.mix("gray_concrete*8,black_concrete*2,brown_terracotta"), star = B.mix("orange_concrete*10,orange_terracotta*2");
        disc(v, c, g, c, 7.2, B.mix("smooth_stone*6,andesite,stone")); disc(v, c, g, c, 5.2, B.mix("yellow_concrete*3,yellow_terracotta")); disc(v, c, g, c, 4.2, B.mix("smooth_stone*6,andesite"));
        mast(v, c, g + 1, top, dark);
        deck(v, m, c, top - 3, 4); v.set(c, top - 2, c - 1, B.AIR);
        for (int h = 0; h < 4; h++) for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) { // estrella de seis puntas, más ancha arriba
            double d = Math.hypot(x, z), a = Math.atan2(z, x), p = Math.abs(Math.floorMod((int) Math.round(Math.toDegrees(a)), 60) - 30) / 30., R = (2.4 + 4.8 * p * p) * (.62 + h * .13);
            if (d <= R) v.set(c + x, top + 1 + h, c + z, star.at(3, x, h, z));
        }
        v.fill(c, top + 5, c, c, top + 9, c, "orange_concrete"); v.fill(c, top + 10, c, c, top + 12, c, "lightning_rod");
        int y = crashed ? g + 1 : g + 26;
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
            double d = Math.hypot(x, z); int q = Math.max(Math.abs(x), Math.abs(z)), h = y + (crashed ? Math.max(0, (x + 5) / 3) : 0); // la caída quedó de lado
            if (q < 3 || d > 5.4 || crashed && r.chance(.15)) continue;
            boolean seat = d > 4.4;
            v.set(c + x, h, c + z, seat ? B.f("polished_blackstone_stairs", out(x, z).getOpposite()) : B.s("red_concrete"));
            if (!seat) { v.set(c + x, h + 1, c + z, "yellow_concrete"); v.set(c + x, h + 2, c + z, "red_concrete"); }
            if (crashed) for (int k = g + 1; k < h; k++) v.set(c + x, k, c + z, B.mix("gravel,cobblestone,red_terracotta").at(9, x, k, z));
        }
        if (crashed) v.fill(c - 1, g + 1, c - 5, c + 1, g + 3, c - 2, B.AIR); // paso a la escala
        desk(m, c + 4, g + 1, crashed ? c - 6 : c - 5);
        return done(v, r, th, .06, .06);
    }

    /* ---------- carrusel ---------- */

    /**
     * Carrusel con sus caballos y techo de sombrilla. En el foso, un motor viejo baja sus 96 vueltas a 6 con cuatro parejas de engranajes y mueve el cojinete
     * mecánico; el pegamento abarca justo lo que gira, así que Create lo monta en cuanto le llega el movimiento. Al foso se baja por una trampilla.
     */
    public static Vox carousel(long seed, Theme th) {
        Rand r = new Rand(seed); int g = CARO_PIT, c = CARO_C, f = g + 1, roof = g + 8;
        Vox v = new Vox(CARO, g + CARO_H + 4, CARO, g); Rooms m = new Rooms(v, r.fork(3));
        // foso y paso hasta la trampilla
        v.fill(c - 4, 0, c - 4, c + 5, g, c + 8, B.mix("stone_bricks*4,cracked_stone_bricks,mossy_stone_bricks"), 5); v.fill(c - 3, 1, c - 3, c + 4, g - 1, c + 7, B.AIR);
        v.fill(c - 2, 0, c + 7, c + 2, g, c + 11, B.mix("stone_bricks*4,cracked_stone_bricks"), 5); v.fill(c - 1, 1, c + 7, c + 1, g - 1, c + 10, B.AIR);
        disc(v, c, g, c, 10.4, B.mix("smooth_stone*6,polished_andesite*2"));
        for (int y = 1; y <= g; y++) v.set(c, y, c + 10, B.f("ladder", N));
        v.set(c, g, c + 10, "spruce_trapdoor[facing=north,half=top,open=false]"); v.fill(c - 1, g, c + 11, c + 1, g, c + 11, "smooth_stone");
        // de 96 a 6 vueltas: cada eje lleva un engranaje grande y, encima, el pequeño que mueve al siguiente
        int[][] at = {{0, 4}, {1, 3}, {0, 2}, {1, 1}, {0, 0}};
        v.set(c, g - 5, c + 4, "fallencities:old_motor[axis=y]"); v.set(c, g - 6, c + 4, "create:andesite_casing|smooth_stone");
        for (int k = 0; k < 5; k++) { int x = c + at[k][0], z = c + at[k][1]; if (k > 0) v.set(x, g - 5 + k, z, "create:large_cogwheel[axis=y]|iron_block"); if (k < 4) v.set(x, g - 4 + k, z, "create:cogwheel[axis=y]|iron_block"); }
        v.set(c, g, c, "create:mechanical_bearing[facing=up]|iron_block");
        m.loot(c - 3, 1, c + 6, "theme_park", Direction.UP); m.loot(c + 4, 1, c - 3, "industrial"); m.spawner(c - 2, 1, c - 2, Mobs.Kind.WALKERS); v.set(c + 4, 1, c + 6, "create:cogwheel[axis=y]|iron_block");
        // lo que gira
        B.Mix a = B.mix("red_concrete*12,red_terracotta"), b = B.mix("white_concrete*12,white_terracotta"), gold = B.mix("yellow_concrete*8,yellow_terracotta");
        fan(v, c, f, c, 0, CARO_R + .3, 8, B.mix("spruce_planks"), B.mix("stripped_oak_log[axis=y]")); 
        fan(v, c, roof, c, 0, CARO_R + .3, 8, a, b); fan(v, c, roof + 1, c, 0, 5.6, 8, a, b); fan(v, c, roof + 2, c, 0, 3.4, 8, a, b); disc(v, c, roof + 3, c, 1.2, gold); v.set(c, roof + 4, c, "gold_block"); v.set(c, roof + 5, c, "lightning_rod");
        for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) { double d = Math.hypot(x, z); if (d > 7.3 && d <= CARO_R + .3) v.set(c + x, roof - 1, c + z, (x + z) % 2 == 0 ? "yellow_concrete" : "red_concrete"); if (d < 2.3) v.fill(c + x, f + 1, c + z, c + x, roof - 1, c + z, d > 1.5 ? "white_concrete" : "yellow_terracotta"); }
        for (int k = 0; k < 4; k++) { int x = k == 0 ? 2 : k == 1 ? -2 : 0, z = k == 2 ? 2 : k == 3 ? -2 : 0; v.fill(c + x, f + 2, c + z, c + x, f + 4, c + z, "light_blue_stained_glass"); }
        String[] coat = {"white", "brown", "black", "light_gray", "white", "orange", "white", "brown"};
        for (int k = 0; k < 8; k++) {
            double t = (k + .5) * Math.PI / 4; int x = (int) Math.round(c + Math.cos(t) * 5.6), z = (int) Math.round(c + Math.sin(t) * 5.6); Direction d = out(-Math.sin(t), Math.cos(t));
            v.fill(x, f + 1, z, x, roof - 1, z, "birch_fence");
            if (r.chance(.14)) continue; // el caballo se lo llevaron
            int y = f + 1 + k % 2; String w = coat[k] + "_concrete";
            v.set(x, y, z, w); v.set(x + d.getStepX(), y, z + d.getStepZ(), w); v.set(x + d.getStepX(), y + 1, z + d.getStepZ(), B.f(coat[k].equals("white") || coat[k].equals("light_gray") ? "smooth_quartz_stairs" : coat[k].equals("black") ? "polished_blackstone_stairs" : "spruce_stairs", d.getOpposite()));
            v.set(x - d.getStepX(), y, z - d.getStepZ(), B.f(coat[k].equals("white") || coat[k].equals("light_gray") ? "smooth_quartz_stairs" : coat[k].equals("black") ? "polished_blackstone_stairs" : "spruce_stairs", d));
        }
        done(v, r, th, .1, 0);
        // pegamento: su caja va de esquina a esquina respecto al centro, así que vale girada
        CompoundTag t = new CompoundTag(); t.putString("id", "create:super_glue"); double q = CARO_R + .5;
        t.put("From", vec(-q, 0, -q)); t.put("To", vec(q, CARO_H, q));
        v.ents.add(new Vox.Ent(c + .5, f, c + .5, t));
        return v;
    }

    private static ListTag vec(double... d) { ListTag l = new ListTag(); for (double q : d) l.add(DoubleTag.valueOf(q)); return l; }

    /* ---------- coches de choque, barco y tazas ---------- */

    /** Coches de choque: pista de chapa techada, con los coches donde los dejaron. */
    public static Vox cars(long seed, Theme th) {
        Rand r = new Rand(seed); int g = 1, w = CARS_W, d = CARS_D, top = g + 7;
        Vox v = new Vox(w, 17, d, g); Rooms m = new Rooms(v, r.fork(3)); long s = r.next();
        v.fill(1, g, 1, w - 2, g + 1, d - 2, "light_gray_concrete"); v.fill(4, g + 1, 4, w - 5, g + 1, d - 5, B.mix("polished_andesite*6,gray_concrete*2,iron_block"), s);
        for (int x = 0; x < w; x++) for (int z : new int[]{0, d - 1}) v.set(x, g + 1, z, B.f("stone_brick_stairs", z == 0 ? S : N));
        for (int x = 3; x <= w - 4; x++) for (int z = 3; z <= d - 4; z++) if ((x == 3 || z == 3 || x == w - 4 || z == d - 4) && !(z == 3 && (x == 8 || x == 9 || x == w - 10 || x == w - 9))) v.set(x, g + 2, z, (x + z) % 4 < 2 ? "yellow_concrete" : "black_concrete");
        for (int x = 1; x < w; x += 10) for (int z : new int[]{1, d - 2}) v.fill(x, g + 2, z, x, top, z, GAY[x / 10] + "_concrete");
        for (int z : new int[]{8, 15}) for (int x : new int[]{1, w - 2}) v.fill(x, g + 2, z, x, top, z, "blue_concrete");
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            boolean rim = x < 2 || z < 2 || x > w - 3 || z > d - 3; double q = com.fallencities.util.Noise.n2(s, x / 5., z / 5.);
            if (rim) { v.set(x, top + 1, z, (x + z) % 3 == 0 ? "redstone_lamp" : "blue_concrete"); if (x == 0 || z == 0 || x == w - 1 || z == d - 1) v.set(x, top + 2, z, (x + z) / 2 % 2 == 0 ? "yellow_concrete" : "magenta_concrete"); }
            else if (q < .74) v.set(x, top + 1, z, (x + z) % 7 == 0 ? "redstone_lamp" : "gray_concrete"); else if (x % 5 == 0) v.set(x, top + 1, z, "iron_bars");
        }
        v.fill(3, top + 2, 0, w - 4, top + 8, 0, "blue_concrete"); v.fill(4, top + 2, 0, w - 5, top + 2, 0, "yellow_concrete"); Glyphs.put(v, r, w - 7, top + 3, 0, N, "TUR\u0412O", "yellow_concrete", .06);
        int[][] at = {{6, 6}, {11, 5}, {17, 7}, {23, 5}, {7, 12}, {14, 11}, {20, 13}, {24, 11}, {10, 15}, {17, 15}};
        for (int k = 0; k < at.length; k++) {
            if (r.chance(.12)) continue;
            String c = GAY[k % GAY.length]; Vox q = new Vox(3, 5, 3, 0);
            for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) q.set(x, 0, z, x == 1 && z == 1 ? B.s("create:black_seat|spruce_slab") : (x == 1 || z == 1) && z < 2 ? B.s(c + "_concrete") : z == 0 ? B.f("polished_blackstone_stairs", S) : B.s(c + "_concrete"));
            q.fill(1, 1, 2, 1, 4, 2, "iron_bars");
            v.paste(q.facing(r.pick(N, S, E, W)), at[k][0] + r.i(0, 1), g + 2, at[k][1] + r.i(0, 1));
        }
        desk(m, 5, g + 2, 1); m.spawner(w / 2, g + 2, d - 3, Mobs.Kind.WALKERS); m.loot(w - 4, g + 2, d - 2, "theme_park"); m.loot(2, g + 2, d - 6, "theme_park");
        return done(v, r, th, .12, .25);
    }

    /** Barco pirata, parado a medio vaivén: el casco cuelga de un eje entre dos caballetes. */
    public static Vox ship(long seed, Theme th) {
        Rand r = new Rand(seed); int g = 1, cx = SHIP_W / 2, cz = SHIP_D / 2, py = g + 19; double t = Math.toRadians(r.chance(.5) ? 26 : -26), co = Math.cos(t), si = Math.sin(t);
        Vox v = new Vox(SHIP_W, py + 5, SHIP_D, g); Rooms m = new Rooms(v, r.fork(3)); B.Mix wood = B.mix("spruce_planks*6,dark_oak_planks*2,stripped_spruce_log[axis=x]"), post = B.mix("red_concrete*10,red_terracotta");
        v.fill(1, g, 1, SHIP_W - 2, g, SHIP_D - 2, B.mix("smooth_stone*4,andesite,stone"), 3);
        for (int y = g + 1; y < v.sy; y++) for (int x = 0; x < SHIP_W; x++) for (int z = 0; z < SHIP_D; z++) {
            double dx = x - cx, dy = py - y, a = dx * co - dy * si, b = dx * si + dy * co, e = Math.abs(a) / 11.5; if (e > 1) continue;
            double bot = 16.2 - 7 * e * e * e, rim = 12.6 - 5.5 * e * e, half = 3.4 * (1 - e * e * e) + .4, off = Math.abs(z - cz);
            if (off > half || b > bot || b < rim) continue;
            boolean skin = off > half - 1 || b > bot - 1.4 || e > .86;
            if (skin) v.set(x, y, z, b < rim + 1 ? B.s("yellow_terracotta") : wood.at(5, x, y, z)); else if (b > rim + 1.2 && Math.floorMod((int) Math.round(a), 3) == 0) v.set(x, y, z, B.f("spruce_stairs", a > 0 ? E : W));
        }
        for (int k = -1; k <= 1; k += 2) {
            for (int d = -1; d <= 1; d += 2) { bar(v, cx, py, cz + 6 * k, cx + 11 * d, g, cz + 6 * k, post); bar(v, cx, py, cz + 6 * k, cx + 10 * d, g, cz + 6 * k, post); }
            bar(v, cx - 5, g + 9, cz + 6 * k, cx + 5, g + 9, cz + 6 * k, post);
            for (int d = -1; d <= 1; d += 2) { double a = 5.5 * d, b = 11.6; bar(v, cx, py, cz + 4 * k, cx + a * co + b * si, py - (b * co - a * si), cz + 3.4 * k, B.mix("light_gray_concrete")); }
        }
        v.fill(cx, py, cz - 6, cx, py, cz + 6, "polished_blackstone"); for (int k = -6; k <= 6; k += 12) v.set(cx, py + 1, cz + k, "yellow_concrete");
        // palo mayor con su bandera negra, por encima del eje
        bar(v, cx, py, cz, cx - 4 * si, py + 4, cz, B.mix("dark_oak_log")); v.fill(cx + 1, py + 2, cz, cx + 4, py + 3, cz, "black_wool");
        for (int x = 2; x < SHIP_W - 2; x++) if (Math.abs(x - cx) > 2) v.set(x, g + 1, 1, "iron_bars");
        desk(m, 3, g + 1, 3); m.loot(SHIP_W - 4, g + 1, SHIP_D - 3, "theme_park"); m.spawner(cx, g + 1, SHIP_D - 4, Mobs.Kind.WALKERS);
        return done(v, r, th, .08, .15);
    }

    /** Tiovivo de tazas alrededor de una tetera; una taza ha volcado. */
    public static Vox cups(long seed, Theme th) {
        Rand r = new Rand(seed); int g = 1, c = CUPS / 2; Vox v = new Vox(CUPS, 13, CUPS, g); Rooms m = new Rooms(v, r.fork(3));
        disc(v, c, g, c, 10.3, B.mix("smooth_stone*6,andesite")); fan(v, c, g + 1, c, 0, 9.3, 6, B.mix("pink_concrete*8,pink_terracotta"), B.mix("white_concrete*8,white_terracotta"));
        for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) { double d = Math.hypot(x, z); if (d > 9.3 && d <= 10.3) v.set(c + x, g + 1, c + z, "smooth_stone_slab"); }
        for (int y = 0; y < 6; y++) disc(v, c, g + 2 + y, c, y == 0 ? 1.5 : y < 4 ? 2.5 : y == 4 ? 1.5 : 0, B.mix(y == 4 ? "light_blue_concrete" : "white_concrete*8,light_blue_concrete")); // tetera
        v.set(c + 3, g + 4, c, "white_concrete"); v.set(c + 4, g + 5, c, "white_concrete"); v.set(c + 4, g + 6, c, "smooth_quartz_slab"); v.set(c + 3, g + 5, c, "smooth_quartz_slab"); v.fill(c - 4, g + 3, c, c - 4, g + 5, c, "light_blue_concrete"); v.set(c - 3, g + 5, c, "light_blue_concrete"); v.set(c - 3, g + 3, c, "light_blue_concrete");
        int bad = r.i(6);
        for (int k = 0; k < 6; k++) {
            double t = (k + .5) * Math.PI / 3; int x = (int) Math.round(c + Math.cos(t) * 6.4), z = (int) Math.round(c + Math.sin(t) * 6.4); String w = GAY[k];
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
                if (k == bad) { v.set(x + a, g + 3 + b, z, a == 0 && b == 0 ? "white_concrete" : w + "_concrete"); if (a != 0 || b != 0) v.set(x + a, g + 3 + b, z + 1, w + "_concrete"); continue; } // de canto
                if (a == 0 && b == 0) { v.set(x, g + 2, z, "birch_fence"); v.set(x, g + 3, z, "birch_pressure_plate"); }
                else v.set(x + a, g + 2, z + b, a != 0 && b != 0 ? B.s(w + "_concrete") : B.f(w.equals("red") ? "mangrove_stairs" : "birch_stairs", out(a, b)));
                if (a != 0 && b != 0) v.set(x + a, g + 3, z + b, "smooth_quartz_slab");
            }
        }
        desk(m, c - 1, g + 2, 2); m.loot(c + 3, g + 2, c + 3, "theme_park", Direction.UP);
        return done(v, r, th, .1, .1);
    }
}
