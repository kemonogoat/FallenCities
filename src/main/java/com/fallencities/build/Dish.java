package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Antena gigante orientable, como la RT-70: plato de 68 bloques casi de canto, celosía trasera, contrapesos y dos ruedas dentadas sobre una horquilla,
 * y debajo un pedestal de hormigón de tres plantas. Mira al norte. La capa G es el suelo del recinto.
 */
public final class Dish {
    /** Ancho, fondo y eje del pedestal. */
    public static final int W = 75, D = 74, CX = 37, CZ = 44, GAR_W = 24, GAR_D = 16;
    /** Alto por planta, radio del plato, distancia focal y separación entre el eje y el vértice. */
    private static final int G = 1, R = 6, RAD = 34, F = 25, T0 = 12;
    private static final int DECK = G + 3 * R, AXIS = DECK + 3 * R;
    private static final String WALL = "light_gray_concrete", FLOOR = "smooth_stone*4,polished_andesite", STEEL = "light_gray_concrete", PALE = "white_concrete", DARK = "gray_concrete";
    /** Chapas caídas. */
    private static final String[] SKIN = {"white_concrete", "white_concrete", "smooth_quartz", "light_gray_concrete"};
    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST;

    private final Vox v;
    private final Rand r;
    private final long s;
    private final Rooms m;
    /** Inclinación del plato sobre el horizonte. */
    private double sin, cos;

    private Dish(long seed, int w, int h, int d) { v = new Vox(w, G + h, d, G); r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); m.mess = .5; }

    /** 0 entera, 1 con chapas caídas, 2 vencida. */
    public static int state(long seed) { double k = Rand.at(seed, 7, 70); return k < .6 ? 0 : k < .82 ? 1 : 2; }

    public static Vox make(long seed, Theme th) { return make(seed, th, state(seed)); }

    public static Vox make(long seed, Theme th, int state) { return new Dish(seed, W, 88, D).build(th, state); }

    /* ---------- ejes del plato: a = lateral, w = hacia su borde alto, t = hacia donde mira ---------- */

    private double y(double w, double t) { return AXIS + t * sin + w * cos; }

    private double z(double w, double t) { return CZ - t * cos + w * sin; }

    private static double surf(double p) { return T0 + p * p / (4 * F); }

    private void rod(double a0, double w0, double t0, double a1, double w1, double t1, String b) { Duga.rod(v, CX + a0, y(w0, t0), z(w0, t0), CX + a1, y(w1, t1), z(w1, t1), b); }

    private interface Skin { String at(double a, double w, double t, double p); }

    /** Recorre las celdas de una caja en ejes del plato. null = no tocar; "" = vaciar. */
    private void solid(double ra, double w0, double w1, double t0, double t1, Skin f) {
        double[] ys = {y(w0, t0), y(w0, t1), y(w1, t0), y(w1, t1)}, zs = {z(w0, t0), z(w0, t1), z(w1, t0), z(w1, t1)};
        java.util.Arrays.sort(ys); java.util.Arrays.sort(zs);
        for (int y = Math.max(G + 1, (int) ys[0] - 1); y <= Math.min(v.sy - 1, ys[3] + 1); y++) for (int z = Math.max(0, (int) zs[0] - 1); z <= Math.min(v.sz - 1, zs[3] + 1); z++) {
            double h = y - AXIS, b = z - CZ, t = h * sin - b * cos, w = h * cos + b * sin;
            if (t < t0 - .5 || t > t1 + .5 || w < w0 - .5 || w > w1 + .5) continue;
            for (int a = (int) -ra; a <= ra; a++) { String q = f.at(a, w, t, Math.hypot(a, w)); if (q != null) v.set(CX + a, y, z, q.isEmpty() ? B.AIR : B.s(q)); }
        }
    }

    private Vox build(Theme th, int state) {
        double e = Math.toRadians(state == 2 ? 3 : r.d(13, 24));
        sin = Math.sin(e); cos = Math.cos(e);
        breach(state);
        truss();
        plate();
        wheels();
        fork();
        pedestal();
        cabin(state);
        horn(state);
        balcony(state);
        shaft();
        Works.edge(v, CX - 20, CZ - 13, CX + 20, CZ + 13, DECK + 1);
        Finish.settle(v, r, 0);
        if (state > 0) debris(state);
        Finish.connect(v);
        return v;
    }

    /* ---------- plato ---------- */

    /** Huecos de las dañadas: pocos y grandes, {lateral, alto, radio}. */
    private double[][] holes = {};

    private void breach(int state) {
        if (state == 0) return;
        holes = new double[state == 2 ? 4 : 3][];
        for (int k = 0; k < holes.length; k++) { double g = r.d(0, 2 * Math.PI), l = r.d(15, 28); holes[k] = new double[]{Math.cos(g) * l, Math.sin(g) * l, r.d(3.5, 6.5)}; }
        if (state == 2) holes[0] = new double[]{r.d(-12, 12), -31, 11}; // el borde que ha dado en el suelo
    }

    /** ¿Falta la chapa? Cada hueco se recorta por las juntas: se cae la pieza entera. */
    private boolean gone(double a, double w, double p) {
        if (holes.length == 0) return false;
        int ring = (int) (p / BAND), n = seams(ring);
        double l = (ring + .5) * BAND, g = ((int) ((Math.atan2(w, a) + Math.PI) / (2 * Math.PI) * n) + .5) / n * 2 * Math.PI - Math.PI, x = Math.cos(g) * l, y = Math.sin(g) * l;
        for (double[] h : holes) if (Math.hypot(x - h[0], y - h[1]) < h[2]) return true;
        return false;
    }

    /** Ancho de cada corona de chapas. */
    private static final double BAND = 8.6;

    /** Juntas radiales de cada corona: se doblan hacia fuera para que las chapas midan parecido. */
    private static int seams(int ring) { return ring < 1 ? 8 : ring < 2 ? 12 : 24; }

    private void plate() {
        solid(RAD + 1, -RAD - 1, RAD + 1, T0 - 3, surf(RAD) + 2, (a, w, t, p) -> {
            if (p > RAD + .3) return null;
            double o = (t - surf(p)) / Math.sqrt(1 + p * p / (4. * F * F));
            if (o > .72 || o < -2.4) return null;
            double g = Math.atan2(w, a) + Math.PI, sector = g / (Math.PI / 12) % 1, arc = Math.min(sector, 1 - sector) * Math.PI / 12 * p;
            if (o >= -.72) {
                if (p > RAD - .9) return PALE;
                if (gone(a, w, p)) return null;
                int ring = (int) (p / BAND), n = seams(ring); double q = g / (2 * Math.PI) * n % 1, joint = Math.min(q, 1 - q) * 2 * Math.PI * p / n;
                // óxido: regueros estrechos que bajan desde algunas juntas y desde el borde alto
                double run = Noise.n2(s ^ 35, a * .8, w / 26);
                if (run > .86 && Noise.n2(s ^ 36, a / 6, w / 12) > .55) return w < -10 && p > RAD - 7 ? "light_gray_terracotta" : "smooth_sandstone";
                return ring > 0 && p % BAND < .8 || joint < .45 && p > 5 ? "light_gray_concrete" : PALE;
            }
            return arc < .55 || Math.abs(p - 9) < .6 || Math.abs(p - 18) < .6 || Math.abs(p - 26) < .6 || p > RAD - 1.4 ? STEEL : null; // armazón, a la vista por los huecos
        });
    }

    /** Celosía entre el aro central y el borde del plato. */
    private void truss() {
        int n = 24;
        double[][] rim = new double[n][], mid = new double[n][], base = new double[n][];
        for (int k = 0; k < n; k++) {
            double g = k * 2 * Math.PI / n + .001, c = Math.cos(g), d = Math.sin(g);
            base[k] = new double[]{c * 14, d * 14, 2}; rim[k] = new double[]{c * 32.5, d * 32.5, surf(32.5) - 2}; mid[k] = new double[]{c * 23.5, d * 23.5, 11};
            rod(base[k][0], base[k][1], 2, rim[k][0], rim[k][1], rim[k][2], STEEL);
            if (k % 2 == 0) rod(base[k][0], base[k][1], 2, c * 21, d * 21, surf(21) - 2, STEEL);
        }
        for (int k = 0; k < n; k++) {
            double[] a = mid[k], b = mid[(k + 1) % n], c = rim[(k + 1) % n], d = base[(k + 1) % n];
            rod(a[0], a[1], a[2], b[0], b[1], b[2], STEEL);
            if (k % 2 == 0) { rod(a[0], a[1], a[2], c[0], c[1], c[2], "smooth_stone"); rod(a[0], a[1], a[2], d[0], d[1], d[2], "smooth_stone"); }
        }
        solid(15, -15, 15, -1, 4, (a, w, t, p) -> p > 12.4 && p < 15 ? t > 3.2 || t < -.2 ? STEEL : PALE : null);
        for (int k = 0; k < 8; k++) { double g = k * Math.PI / 4 + .39; rod(Math.cos(g) * 4, Math.sin(g) * 4, 2, Math.cos(g) * 13, Math.sin(g) * 13, 2, STEEL); }
    }

    /** Dos ruedas dentadas de elevación y los contrapesos entre ellas. */
    private void wheels() {
        solid(7, -15, 15, -15, 6, (a, w, t, p) -> {
            double q = Math.hypot(w, t);
            if (Math.abs(a) < 6 || q > 15 || t > q * .45) return null;
            if (q > 14.2) return (int) Math.floor((Math.atan2(w, t) + 7) * 15) % 2 == 0 ? DARK : null;
            return q > 11.8 ? q < 12.6 || q > 13.5 ? STEEL : PALE : Math.abs(w) < .8 || Math.abs(Math.abs(w) + t * .6) < .8 && t < 0 ? STEEL : null;
        });
        solid(8, -4, 4, -20, -14, (a, w, t, p) -> Math.abs(w) > 3.4 || Math.abs(a) > 7 ? DARK : t < -19 ? "yellow_terracotta" : "light_gray_terracotta");
    }

    /** Bocina: el cilindro blanco que sale del centro del plato, y el reflector menor sobre sus cuatro patas. */
    private void horn(int state) {
        double end = state == 2 ? 20 : 23;
        solid(5, -5, 5, T0 - 2, end, (a, w, t, p) -> {
            double q = 4.6 - Math.max(0, t - T0) * .06;
            return p > q ? null : t > end - .8 && p > 3.2 ? DARK : p > q - 1.1 ? Math.abs(t - T0 - 5) < .6 ? STEEL : PALE : "";
        });
        double sub = T0 + 20;
        for (int k = 0; k < 4; k++) {
            double g = Math.PI / 4 + k * Math.PI / 2, c = Math.cos(g), d = Math.sin(g);
            if (state == 2 && k == 3) { rod(c * 23, d * 23, surf(23), c * 16, d * 16, surf(23) + 4, STEEL); continue; } // pata partida
            rod(c * 23, d * 23, surf(23), c * 4, d * 4, sub, STEEL);
            if (k < 2 || state == 0) rod(c * 23, d * 23, surf(23) + 1, c * 4, d * 4, sub + 3, "smooth_stone");
        }
        solid(5, -5, 5, sub - 1, sub + 4, (a, w, t, p) -> p > 5 ? null : t < sub - .2 ? "calcite" : t < sub + .8 ? STEEL : p > 3.9 ? (t > sub + 3.2 ? STEEL : "iron_bars") : p < 1.5 ? DARK : null);
    }

    /* ---------- horquilla y pedestal ---------- */

    private void fork() {
        // plataforma giratoria con sus tornapuntas
        for (int a = -20; a <= 20; a++) for (int b = -13; b <= 13; b++) {
            if (Math.abs(a) + Math.abs(b) > 27) continue;
            v.set(CX + a, DECK, CZ + b, "smooth_stone");
            boolean rim = Math.abs(a) == 20 || Math.abs(b) == 13 || Math.abs(a) + Math.abs(b) == 27;
            if (rim || a % 5 == 0 || b % 6 == 0) v.set(CX + a, DECK - 1, CZ + b, rim ? PALE : STEEL);
        }
        for (int q : new int[]{-1, 1}) for (int b = -8; b <= 8; b += 8) Duga.rod(v, CX + q * 12, DECK - 8, CZ + b * .8, CX + q * 19, DECK - 1, CZ + b, STEEL);
        // dos costados en forma de A, con el cojinete arriba
        int top = AXIS + 4;
        for (int q : new int[]{-1, 1}) for (int a = 16; a <= 18; a++) for (int y = DECK + 1; y <= top; y++) for (int b = -12; b <= 12; b++) {
            double k = (y - DECK) / (double) (top - DECK), half = 11 - 7 * k, l = Math.abs(b), x = Math.abs((y - DECK) % 11 - 5.5) / 5.5 * half;
            if (l > half) continue;
            boolean leg = l > half - 2, tie = (y - DECK) % 11 == 0 || y == top, brace = a == 17 && Math.abs(l - x) < .8;
            if (leg || tie || brace) v.set(CX + q * a, y, CZ + b, leg && l > half - 1 ? STEEL : PALE);
        }
        for (int a = -20; a <= 20; a++) for (int h = -4; h <= 4; h++) for (int b = -4; b <= 4; b++) {
            double l = Math.hypot(h, b);
            if (Math.abs(a) >= 15 ? l < 4.3 : Math.abs(a) > 4 && l < 2.3) v.set(CX + a, AXIS + h, CZ + b, Math.abs(a) < 15 ? DARK : l > 3.3 || Math.abs(a) < 20 ? PALE : DARK);
        }
    }

    private void pedestal() {
        B.Mix wall = B.mix(WALL), floor = B.mix(FLOOR);
        for (int a = -18; a <= 18; a++) for (int b = -18; b <= 18; b++) {
            double l = Math.hypot(a, b), g = Math.toDegrees(Math.atan2(b, a)) + 360, off = Math.abs((g + 15) % 30 - 15) * Math.PI / 180 * l;
            if (l > 17.5) continue;
            if (l > 13.4) { v.set(CX + a, G, CZ + b, l > 16.6 ? B.s(STEEL) : floor.at(s, a, 0, b)); continue; }
            boolean in = Math.abs(a) <= 9 && Math.abs(b) <= 7;
            for (int y = G; y < DECK; y++) {
                int h = (y - G) % R;
                if (in) v.set(CX + a, y, CZ + b, h == 0 ? floor.at(s, a, y, b) : B.AIR);
                else if (l <= 12.5 || y > DECK - 4 || off < 1.4) v.set(CX + a, y, CZ + b, y > DECK - 3 && l > 12.5 ? B.s(DARK) : h == 0 && l > 11.5 ? B.s(DARK) : l > 11.4 && l <= 12.5 && off > 4 && (h == 3 || h == 4) ? B.s("black_stained_glass") : wall.at(s, a, y, b));
            }
        }
        int x = CX, z = CZ, y = G + 1;
        for (int f = 0; f < 3; f++) { // tabique de la escalera, con dos pasos
            int q = G + f * R;
            v.fill(x + 2, q + 1, z - 7, x + 2, q + R - 1, z + 7, PALE);
            for (int b : new int[]{-5, 5}) { v.fill(x + 2, q + 1, z + b, x + 2, q + 3, z + b, B.AIR); m.keepOpen(x + 2, z + b); }
        }
        Works.tower(v, x + 7, z - 3, G, R, 3, SO, "polished_andesite", null);
        for (int side : new int[]{-1, 1}) { // entradas por delante y por detrás
            v.fill(x + 4, y, side < 0 ? z - 13 : z + 8, x + 6, y + 2, side < 0 ? z - 8 : z + 13, B.AIR); v.fill(x + 4, G, side < 0 ? z - 13 : z + 8, x + 6, G, side < 0 ? z - 8 : z + 13, "polished_andesite");
            v.fill(x + 3, y + 3, side < 0 ? z - 15 : z + 13, x + 7, y + 3, side < 0 ? z - 13 : z + 15, DARK);
        }
        // planta baja: grupos electrógenos y taller
        v.fill(x - 9, y, z, x + 1, y + 4, z, PALE); v.fill(x - 1, y, z, x, y + 2, z, B.AIR); m.keepOpen(x - 1, z); m.keepOpen(x, z);
        for (int k = 0; k < 2; k++) {
            int a = x - 8 + k * 5;
            v.fill(a, y, z + 3, a + 2, y + 1, z + 5, "create:andesite_casing|smooth_stone"); v.fill(a, y + 2, z + 3, a + 2, y + 2, z + 4, "iron_block"); v.set(a + 1, y + 1, z + 2, B.f("create:encased_fan|iron_block", N)); v.fill(a + 1, y + 3, z + 4, a + 1, y + 4, z + 4, "polished_blackstone_wall");
        }
        m.loot(x - 9, y, z + 1, "industrial"); m.furnish("workshop", x - 9, z - 7, x + 1, z - 1, y, 5); m.spawner(x - 4, y, z - 4, Mobs.Kind.WALKERS);
        // primera: sala de control, con las mesas frente a la pared de pantallas
        y += R;
        for (int b = -6; b <= 6; b++) for (int h = 1; h < 4; h++) v.set(x - 10, y + h, z + b, Math.abs(b) == 6 || Math.abs(b) == 2 ? DARK : r.chance(.12) ? "lime_stained_glass" : r.chance(.2) ? "gray_stained_glass" : "black_stained_glass");
        for (int row = 0; row < 3; row++) for (int b = -5; b <= 5; b++) {
            int a = x - 7 + row * 3;
            if (b == 0) continue;
            v.set(a, y, z + b, "polished_andesite"); v.set(a, y + 1, z + b, b % 2 == 0 ? B.f("observer", E) : b % 3 == 0 ? B.s("create:brass_casing|note_block") : r.chance(.3) ? B.s("black_carpet") : B.AIR);
            if (b % 2 != 0 && r.chance(.8)) m.chair(a + 1, y, z + b, Direction.WEST);
        }
        m.loot(x - 9, y, z - 7, "lab"); m.loot(x - 9, y, z + 7, "electronics"); m.loot(x + 9, y, z - 7, "office"); m.spawner(x - 3, y, z + 7, Mobs.Kind.WALKERS);
        // segunda: laboratorio y ordenadores
        y += R;
        v.fill(x - 9, y, z, x + 1, y + 4, z, PALE); v.fill(x - 1, y, z, x, y + 2, z, B.AIR);
        m.furnish("lab", x - 9, z - 7, x + 1, z - 1, y, 5); m.furnish("server", x - 9, z + 1, x + 1, z + 7, y, 5); m.spawner(x - 7, y, z - 4, Mobs.Kind.SPECIAL);
        for (int f = 0; f < 3; f++) v.set(x + 8, G + f * R + R - 1, z + 5, "createdeco:yellow_iron_lamp[facing=down,lit=" + r.chance(.4) + "]|lantern[hanging=true]");
    }

    /* ---------- lo que se recorre arriba ---------- */

    /** De la plataforma al eje: escalera metálica, pasarelas y la cabina de receptores que atraviesa el eje. */
    private void cabin(int state) {
        int y = AXIS;
        Works.tower(v, CX + 13, CZ + 4, DECK, R, 3, SO, Works.GRATE, "polished_deepslate");
        for (int f = 0; f < 3; f++) Works.edge(v, CX + 9, CZ + 4, CX + 13, CZ + 10, DECK + f * R + 4);
        for (int a = -4; a <= 4; a++) for (int b = -8; b <= 8; b++) for (int h = 0; h <= 5; h++) {
            boolean wall = Math.abs(a) == 4 || Math.abs(b) == 8;
            v.set(CX + a, y + h, CZ + b, h == 0 ? B.s("smooth_stone") : h == 5 ? B.s(STEEL) : wall ? B.s(h == 3 && Math.abs(b) < 7 && b % 3 != 0 && Math.abs(b) > 3 ? "light_gray_stained_glass" : PALE) : B.AIR);
        }
        for (int q : new int[]{-1, 1}) { // pasarelas a la escalera y a la torre del montacargas
            int a = q < 0 ? CX - 19 : CX + 5, b = q < 0 ? CX - 5 : CX + 8;
            v.fill(a, y + 1, CZ + 4, b, y + 3, CZ + 5, B.AIR); Works.walkway(v, a, CZ + 4, b, CZ + 5, y, DARK);
            v.fill(CX + q * 4, y + 1, CZ + 4, CX + q * 4, y + 3, CZ + 5, B.AIR); m.keepOpen(CX + q * 4, CZ + 4); m.keepOpen(CX + q * 4, CZ + 5);
        }
        v.fill(CX + 9, y, CZ + 4, CX + 13, y, CZ + 5, Works.GRATE);
        for (int b : new int[]{-6, -4, -2, 7}) for (int q : new int[]{-3, 3}) if (r.chance(.8)) { v.set(CX + q, y + 1, CZ + b, r.pick("create:brass_casing|iron_block", "create:andesite_casing|iron_block", "observer")); if (r.chance(.6)) v.set(CX + q, y + 2, CZ + b, r.pick("redstone_lamp", "observer", "create:railway_casing|iron_block")); }
        m.loot(CX - 3, y + 1, CZ + 1, "observatory"); m.loot(CX + 3, y + 1, CZ - 5, "lab"); m.spawner(CX - 3, y + 1, CZ - 3, Mobs.Kind.SPECIAL);
        v.set(CX, y + 4, CZ, "createdeco:yellow_iron_lamp[facing=down,lit=" + r.chance(.5) + "]|lantern[hanging=true]");
        Works.edge(v, CX - 19, CZ + 4, CX + 13, CZ + 5, y + 1);
    }

    /** Pasillo de la cabina a través del plato y balcón delante: desde ahí se ve entero. */
    private void balcony(int state) {
        int y = AXIS, out = state == 2 ? 19 : (int) (T0 / cos) + 7;
        for (int b = 9; b <= out; b++) for (int a = -2; a <= 2; a++) {
            double p = Math.hypot(a, b * -sin * 1.), t = b * cos;
            boolean front = t > surf(p) + .5;
            if (state == 2 && (front || b > T0)) { if (Math.abs(a) < 2) { v.set(CX + a, y - 1, CZ - b, "smooth_stone"); v.fill(CX + a, y, CZ - b, CX + a, y + 2, CZ - b, B.AIR); } continue; } // vencida: se sale por dentro de la bocina
            v.set(CX + a, y, CZ - b, front ? Works.GRATE : "smooth_stone");
            for (int h = 1; h <= 4; h++) if (front ? h < 4 : true) v.set(CX + a, y + h, CZ - b, !front && (Math.abs(a) == 2 || h == 4) ? B.s(PALE) : B.AIR);
        }
        v.fill(CX - 1, y + 1, CZ - 8, CX + 1, y + 3, CZ - 8, B.AIR);
        if (state == 2) return;
        Works.edge(v, CX - 2, CZ - out, CX + 2, CZ - T0, y + 1);
        m.loot(CX + 2, y + 1, CZ - out + 1, "lookout");
    }

    /** Torre redonda del montacargas, con una escala por dentro: del suelo a la plataforma y al eje. */
    private void shaft() {
        int x = CX - 23, z = CZ + 5, top = AXIS + 9;
        for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) {
            double l = Math.hypot(a, b);
            for (int y = G; y <= top + 2; y++) {
                if (y > top ? l > 4.4 : l > 3.5) continue;
                boolean floor = y == G || y == DECK || y == AXIS || y >= top;
                v.set(x + a, y, z + b, l > 2.5 || floor ? y > top ? DARK : (y - G) % 18 == 0 ? STEEL : PALE : "air");
            }
        }
        v.fill(x - 3, G + 1, z, x - 3, AXIS + 2, z, STEEL);
        for (int y = G + 1; y <= AXIS + 1; y++) v.set(x - 2, y, z, B.f("ladder", E));
        v.fill(x, G + 1, z - 4, x, G + 3, z - 2, B.AIR);
        for (int y : new int[]{DECK, AXIS}) { v.fill(x + 2, y + 1, z - 1, x + 4, y + 3, z, B.AIR); v.fill(x + 2, y, z - 1, x + 4, y, z, Works.GRATE); }
        v.fill(x, G + 1, z + 1, x + 1, G + 2, z + 2, "create:andesite_casing|iron_block"); m.loot(x + 2, G + 1, z + 1, "industrial"); m.loot(x, AXIS + 1, z + 2, "lookout");
    }

    /** Chapas y tubos caídos delante. */
    private void debris(int state) {
        int n = state == 2 ? 120 : 60;
        for (int k = 0; k < n; k++) {
            int x = CX + (int) (r.d(-1, 1) * 30), z = r.i(1, 26), w = r.i(1, 3), d = r.i(1, 3);
            String b = r.pick(SKIN);
            for (int a = 0; a < w; a++) for (int c = 0; c < d; c++) if (r.chance(.85) && v.in(x + a, G + 1, z + c) && v.empty(x + a, G + 1, z + c)) v.set(x + a, G + 1, z + c, k % 3 == 0 ? "smooth_stone_slab" : b);
        }
        if (state == 2) for (int k = 0; k < 9; k++) { double x = r.d(8, W - 8), z = r.d(2, 12), g = r.d(0, 6.28); Duga.rod(v, x, G + 1, z, x + Math.cos(g) * 7, G + 1 + r.d(0, 3), z + Math.sin(g) * 5, STEEL); }
    }

    /** Dos depósitos de gasóleo tumbados sobre cunas, con su escala. */
    public static Vox tanks(long seed) { return new Dish(seed, 12, 7, 12).tanks(); }

    private Vox tanks() {
        v.fill(0, G, 0, 11, G, 11, B.mix("gravel*3,smooth_stone*2,coarse_dirt"), s);
        for (int k = 0; k < 2; k++) for (int z = 1; z < 11; z++) for (int a = -2; a <= 2; a++) for (int h = -2; h <= 2; h++) if (Math.abs(a) + Math.abs(h) < 4) v.set(3 + k * 6 + a, G + 3 + h, z, z == 3 || z == 8 ? DARK : k == 0 ? "light_gray_concrete" : "light_gray_terracotta");
        v.fill(6, G + 1, 5, 6, G + 3, 5, "polished_blackstone_wall"); m.loot(6, G + 1, 0, "industrial");
        Finish.connect(v);
        return v;
    }

    /* ---------- garaje ---------- */

    /** Garaje de tres portones, uno atascado a medias, con foso y un vehículo dentro. */
    public static Vox garage(long seed, Theme th) { return new Dish(seed, GAR_W, 12, GAR_D).garage(th); }

    private Vox garage(Theme th) {
        int x1 = GAR_W - 2, z1 = GAR_D - 2, y = G + 1;
        v.fill(0, G, 0, GAR_W - 1, G, GAR_D - 1, B.mix(FLOOR), s);
        v.fill(1, y, 1, x1, G + 6, z1, B.AIR); v.walls(1, y, 1, x1, G + 6, z1, B.mix("bricks*5,light_gray_concrete,granite"), s);
        v.fill(0, G + 6, 0, GAR_W - 1, G + 6, GAR_D - 1, "gray_concrete"); v.fill(2, G + 6, 2, x1 - 1, G + 6, z1 - 1, "smooth_stone");
        int jam = r.i(3);
        for (int k = 0; k < 3; k++) {
            int a = 3 + k * 7;
            v.fill(a, y, 1, a + 4, y + 3, 1, B.AIR);
            if (k == jam) v.fill(a, y + 2, 1, a + 4, y + 3, 1, Works.STEEL);
            for (int q = a; q < a + 5; q++) m.keepOpen(q, 1);
            v.fill(a + 1, y + 2, z1, a + 3, y + 3, z1, "light_gray_stained_glass");
            long c = r.next();
            if (k != jam && r.chance(.7)) { Vox t = k == 0 ? Wrecks.truck(new Rand(c), 2) : Wrecks.car(new Rand(c), 3); v.paste(t, a + 1, G - t.g, 2); }
        }
        m.furnish("garage", 2, z1 - 2, x1 - 1, z1 - 1, y, 5); m.loot(x1 - 1, y, z1 - 1, "garage"); m.spawner(2, y, z1 - 4, Mobs.Kind.WALKERS);
        Finish.settle(v, r, .3);
        Finish.last(v, r, .12 * FCConfig.RUIN.get(), th, true, .25, .2 * FCConfig.GREEN.get());
        return v;
    }
}
