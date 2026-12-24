package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.cable.Link;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Campo de antenas: radiotelescopio gigante sobre su torre, parabólicas medianas, mástil atirantado y centro de control. La capa G es el suelo del recinto. */
public final class Antennas {
    /** Radiotelescopio, parabólica, mástil y centro de control: ancho y fondo. */
    public static final int BIG_W = 67, BIG_D = 63, BIG_X = 33, BIG_Z = 37, DISH = 29, MAST = 45, CTRL_W = 30, CTRL_D = 19;
    private static final int G = 1;
    private static final String STEEL = Works.STEEL, WALL = "light_gray_concrete*5,andesite,white_concrete*2", FLOOR = "smooth_stone*4,polished_andesite";
    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, WE = Direction.WEST;

    private final Vox v;
    private final Rand r;
    private final long s;
    private final Rooms m;
    /** Lo que se dibuja después del desgaste. */
    private Runnable late = () -> {};

    private Antennas(long seed, int w, int h, int d) { v = new Vox(w, G + h, d, G); r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); m.mess = .5; }

    /** Pieza suelta, para mirarla sin mundo. */
    public static Vox make(long seed, Theme th) { return giant(seed, th); }

    /** Barra inclinada sin saltos en diagonal: así no se toma por algo suelto. */
    private void rod(double x0, double y0, double z0, double x1, double y1, double z1, String b) {
        int n = (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.max(Math.abs(y1 - y0), Math.abs(z1 - z0)))), px = 0, pz = 0;
        for (int k = 0; k <= n; k++) {
            double t = n == 0 ? 0 : (double) k / n;
            int x = (int) Math.round(x0 + (x1 - x0) * t), y = (int) Math.round(y0 + (y1 - y0) * t), z = (int) Math.round(z0 + (z1 - z0) * t);
            if (k > 0) { v.set(px, y, pz, b); v.set(x, y, pz, b); }
            v.set(x, y, z, b); px = x; pz = z;
        }
    }

    /** Plato: vértice, dirección, radio y foco. holes = cuánto falta. ribs = grosor del armazón de detrás en el centro. */
    private void plate(double cx, double cy, double cz, double nx, double ny, double nz, double rad, double holes, double ribs, boolean feed) {
        double f = rad * .72, ul = Math.max(1e-6, Math.hypot(nx, nz)), ux = -nz / ul, uz = nx / ul, wx = -uz * ny, wy = uz * nx - ux * nz, wz = ux * ny;
        int q = (int) rad + 3;
        for (int a = -q; a <= q; a++) for (int h = -q; h <= q; h++) for (int b = -q; b <= q; b++) {
            double t = a * nx + h * ny + b * nz, p = Math.sqrt(Math.max(0, a * a + h * h + b * b - t * t));
            if (p > rad + .3) continue;
            double o = (t - p * p / (4 * f)) / Math.sqrt(1 + p * p / (4 * f * f)), g = Math.atan2(a * wx + h * wy + b * wz, a * ux + b * uz) + Math.PI, deep = ribs * (1 - p / rad * .8);
            if (o > .72 || o < -.72 - deep) continue;
            int x = (int) Math.round(cx + a), y = (int) Math.round(cy + h), z = (int) Math.round(cz + b);
            if (y <= G) continue;
            boolean gone = Noise.n3(s ^ 21, a * .21, h * .21, b * .21) > 1 - holes;
            double sector = g / (Math.PI / 12) % 1, arc = Math.min(sector, 1 - sector) * Math.PI / 12 * p, ring = p % (rad / 4);
            if (o >= -.72) { if (!gone) v.set(x, y, z, p > rad - .8 ? STEEL : arc < .45 && p > 3 || ring < .7 && p > 2 ? "light_gray_concrete" : p > rad * .75 ? "calcite" : "white_concrete"); }
            else if ((arc < .6 && Math.round(g / (Math.PI / 12)) % 2 == 0 || Math.abs(p - rad * .45) < .6 || Math.abs(p - rad * .75) < .6) && v.empty(x, y, z)) v.set(x, y, z, o < -deep ? "gray_concrete" : "light_gray_concrete");
        }
        if (feed) late = () -> feed(cx, cy, cz, nx, ny, nz, rad);
    }

    /** Foco sobre sus patas. Se pone al final: solo queda en pie si le aguantan dos. */
    private void feed(double cx, double cy, double cz, double nx, double ny, double nz, double rad) {
        double f = rad * .72, ul = Math.max(1e-6, Math.hypot(nx, nz)), ux = -nz / ul, uz = nx / ul, wx = -uz * ny, wy = uz * nx - ux * nz, wz = ux * ny;
        double fx = cx + nx * f, fy = cy + ny * f, fz = cz + nz * f, up = rad * rad * .5 / (4 * f), e = rad * .7;
        int legs = 0;
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 1 && legs < 2) return;
            for (int k = 0; k < 4; k++) {
                double g = Math.PI / 4 + k * Math.PI / 2, c = Math.cos(g) * e, d = Math.sin(g) * e, x = cx + nx * up + ux * c + wx * d, y = cy + ny * up + wy * d, z = cz + nz * up + uz * c + wz * d;
                int n = 0;
                for (int a = -1; a <= 1; a++) for (int h = -1; h <= 1; h++) for (int b = -1; b <= 1; b++) if (v.solid((int) Math.round(x) + a, (int) Math.round(y) + h, (int) Math.round(z) + b)) n++;
                if (n < 6) continue;
                if (pass == 0) legs++; else rod(x, y, z, fx, fy, fz, "light_gray_concrete");
            }
        }
        int w = rad > 20 ? 2 : 1, ix = (int) Math.round(fx), iy = (int) Math.round(fy), iz = (int) Math.round(fz);
        for (int a = -w; a <= w; a++) for (int h = -w; h <= w; h++) for (int b = -w; b <= w; b++) if (Math.abs(a) + Math.abs(h) + Math.abs(b) <= w * 2) v.set(ix + a, iy + h, iz + b, h == 0 && w > 1 ? "red_concrete" : "gray_concrete");
    }

    /* ---------- radiotelescopio ---------- */

    /** Plato de 60 bloques de boca sobre una torre redonda de tres plantas. Mira al norte, inclinado. */
    public static Vox giant(long seed, Theme th) { return new Antennas(seed, BIG_W, 66, BIG_D).giant(th); }

    private Vox giant(Theme th) {
        int cx = BIG_X, cz = BIG_Z, R = 6, top = G + 3 * R;
        B.Mix wall = B.mix(WALL), floor = B.mix(FLOOR);
        for (int a = -13; a <= 13; a++) for (int b = -13; b <= 13; b++) {
            double l = Math.hypot(a, b), g = Math.toDegrees(Math.atan2(b, a)) + 360, off = Math.abs((g + 15) % 30 - 15) * Math.PI / 180 * l;
            if (l > 13) continue;
            v.set(cx + a, G, cz + b, l > 12 ? B.s("light_gray_concrete") : floor.at(s, a, 0, b));
            if (l > 9.6) continue;
            for (int y = G + 1; y <= top + 1; y++) {
                int h = (y - G) % R;
                if (l > 8.6) v.set(cx + a, y, cz + b, h == 0 || y == top + 1 ? B.s("gray_concrete") : off < 1 && (h == 2 || h == 3) && y < top ? B.s("light_blue_stained_glass") : wall.at(s, a, y, b));
                else v.set(cx + a, y, cz + b, h == 0 ? floor.at(s, a, y, b) : B.AIR);
            }
        }
        Works.tower(v, cx + 7, cz - 3, G, R, 3, SO, "polished_andesite", null);
        v.fill(cx - 1, G + 1, cz - 10, cx + 1, G + 3, cz - 8, B.AIR);
        // pilar giratorio, tornapuntas y cubo del plato
        double e = Math.toRadians(r.d(50, 60)), ny = Math.sin(e), nz = -Math.cos(e);
        int py = top + 12;
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) if (Math.hypot(a, b) < 2.9) v.fill(cx + a, top + 1, cz + b, cx + a, py, cz + b, "gray_concrete");
        for (int k = 0; k < 12; k++) { double g = k * Math.PI / 6 + .26; if (Math.cos(g) > .55) continue; rod(cx + Math.cos(g) * 9, top + 1, cz + Math.sin(g) * 9, cx + Math.cos(g) * 4, py - 2, cz + Math.sin(g) * 4, "light_gray_concrete"); }
        for (int a = -5; a <= 5; a++) for (int h = -4; h <= 2; h++) for (int b = -4; b <= 4; b++) if (Math.hypot(h, b) < 4.4) v.set(cx + a, py + h, cz + b, Math.abs(a) == 5 ? "gray_concrete" : STEEL);
        plate(cx, py + ny * 7, cz + nz * 7, 0, ny, nz, 30, r.d(.12, .24), 6, true);
        // tres plantas: generadores, sala de control y receptores
        for (int f = 0; f < 3; f++) {
            int y = G + f * R + 1;
            for (int k = 0; k < 9; k++) {
                double g = Math.PI * .62 + k * Math.PI * .095;
                int x = (int) Math.round(cx + Math.cos(g) * 7.2), z = (int) Math.round(cz + Math.sin(g) * 7.2);
                if (!Works.room(v, x, y, z)) continue;
                if (k == 2 || k == 6) { m.loot(x, y, z, f == 0 ? "industrial" : f == 1 ? "electronics" : "observatory"); continue; }
                v.set(x, y, z, f == 0 ? r.pick("create:andesite_casing|smooth_stone", "iron_block", "create:fluid_tank|iron_block") : f == 1 ? "gray_concrete" : "black_concrete");
                v.set(x, y + 1, z, f == 0 ? B.AIR : k % 2 == 0 ? B.f("observer", E) : B.s(f == 1 ? "air" : "create:brass_casing|note_block"));
            }
            for (int[] c : new int[][]{{-3, 1}, {-3, -2}}) if (f == 1) m.chair(cx + c[0], y, cz + c[1], WE);
            v.set(cx, y + R - 2, cz, "createdeco:yellow_iron_lamp[facing=down,lit=" + r.chance(.4) + "]|lantern[hanging=true]");
            if (f != 1) m.spawner(cx - 2, y, cz + 4, f == 0 ? Mobs.Kind.WALKERS : Mobs.Kind.SPECIAL);
        }
        finish(th, .12);
        // escala por dentro del pilar, de la azotea al plato
        int e1 = py + 16;
        while (e1 > py && v.empty(cx, e1, cz)) e1--;
        for (int y = top + 1; y <= e1; y++) { v.set(cx, y, cz - 1, "gray_concrete"); v.set(cx, y, cz, B.f("ladder", SO)); if (y > top + 2) v.set(cx, y, cz + 1, y >= e1 ? B.AIR : B.s("gray_concrete")); }
        v.fill(cx, top + 1, cz + 1, cx, top + 2, cz + 4, B.AIR); v.fill(cx, e1 + 1, cz - 1, cx, e1 + 3, cz + 1, B.AIR);
        m.loot(cx + 2, e1 + 1, cz, "observatory"); v.set(cx + 2, e1, cz, "white_concrete");
        return v;
    }

    private Vox finish(Theme th, double decay) {
        Finish.settle(v, r, .3);
        Finish.last(v, r, decay * FCConfig.RUIN.get(), th, true, .2, .16 * FCConfig.GREEN.get());
        late.run();
        return v;
    }

    /* ---------- parabólicas ---------- */

    /** Parabólica sobre raíles. state: 0 entera, 1 a medio desmontar, 2 caída. turn y tilt = hacia dónde mira todo el conjunto, en grados. */
    public static Vox dish(long seed, Theme th, int state, double turn, double tilt) { return new Antennas(seed, DISH, 36, DISH).dish(th, state, Math.toRadians(turn), Math.toRadians(tilt)); }

    private Vox dish(Theme th, int state, double turn, double tilt) {
        int c = DISH / 2, py = G + 14;
        for (int a = -5; a <= 5; a++) for (int b = -5; b <= 5; b++) if (Math.hypot(a, b) < 5.6) v.set(c + a, G, c + b, Math.hypot(a, b) > 4.6 ? "gray_concrete" : "smooth_stone");
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) { // caseta de equipos: base del pilar
            boolean in = Math.abs(a) < 3 && Math.abs(b) < 3;
            for (int y = 1; y <= 4; y++) v.set(c + a, G + y, c + b, in && y < 4 ? B.AIR : B.mix(WALL).at(s, a, y, b));
        }
        v.fill(c, G + 1, c + 3, c, G + 2, c + 3, B.AIR); v.door(c, G + 1, c + 3, "createdeco:industrial_iron_door|spruce_door", SO, true, false);
        m.loot(c - 2, G + 1, c - 1, r.chance(.5) ? "electronics" : "observatory"); v.fill(c + 2, G + 1, c - 2, c + 2, G + 2, c, "create:andesite_casing|iron_block");
        if (r.chance(.4)) m.spawner(c - 1, G + 1, c - 2, Mobs.Kind.WALKERS);
        int cut = state == 2 ? 4 : 9;
        for (int y = 5; y <= 4 + cut; y++) for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) if (Math.hypot(a, b) < 3.3 - y * .1 && (state != 2 || Rand.at(s, a, b) * 5 > y - 5)) v.set(c + a, G + y, c + b, y % 4 == 0 ? "gray_concrete" : "white_concrete");
        if (state == 2) {
            plate(c + 2, G + 4, c - 3, .25, .93, -.27, 10, .3, 2, false);
            for (int k = 0; k < 16; k++) Finish.drop(v, r.i(2, DISH - 3), G + 9, r.i(2, DISH - 3), B.s(r.pick("white_concrete", "light_gray_concrete", "calcite")));
        } else {
            double nx = Math.sin(turn) * Math.cos(tilt), ny = Math.sin(tilt), nz = -Math.cos(turn) * Math.cos(tilt);
            for (int a = -2; a <= 2; a++) for (int h = -2; h <= 1; h++) for (int b = -2; b <= 2; b++) if (Math.abs(a) + Math.abs(b) < 4) v.set(c + a, py + h, c + b, STEEL);
            plate(c + nx * 3, py + ny * 3, c + nz * 3, nx, ny, nz, 11, state == 1 ? .42 : .12, 3, state == 0 || r.chance(.5));
        }
        return finish(th, .06);
    }

    /* ---------- mástil ---------- */

    /** Mástil de celosía rojo y blanco, sujeto por tres alturas de tirantes. */
    public static Vox mast(long seed) { return new Antennas(seed, MAST, 104, MAST).mast(); }

    private void hook(int x, int y, int z, Direction d, Link k) { v.set(x, y, z, B.f("fallencities:cable_connector", d)); v.tag(x, y, z, Link.tag(java.util.List.of(k))); }

    private Vox mast() {
        int c = MAST / 2, top = 96;
        v.fill(c - 3, G, c - 3, c + 3, G, c + 3, "smooth_stone"); v.fill(c - 2, G + 1, c - 2, c + 2, G + 1, c + 2, "light_gray_concrete");
        for (int h : new int[]{32, 62, 92}) for (int[] d : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) {
            if (h == 62 && d[0] + d[1] == 2) continue; // un tirante suelto
            // de un conector en la esquina a otro en su dado de hormigón
            int e = h == 32 ? 13 : h == 62 ? 17 : 21, a = c + d[0] * e, b = c + d[1] * e, q = e - 2;
            v.fill(a - 1, G, b - 1, a + 1, G + 1, b + 1, "light_gray_concrete");
            Link k = new Link(d[0] * q, 2 - h, d[1] * q, (int) (Math.hypot(q * 1.4, h) * 2), Link.WHOLE);
            hook(c + d[0] * 2, G + h, c + d[1] * 2, d[0] < 0 ? WE : E, k); hook(a, G + 2, b, Direction.UP, k.back());
            v.set(c + d[0] * 2, G + h, c + d[1], "light_gray_concrete"); v.set(c + d[0], G + h, c + d[1] * 2, "light_gray_concrete");
        }
        for (int y = 2; y <= top; y++) {
            String p = y / 12 % 2 == 0 ? "red_concrete" : "white_concrete";
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) v.set(c + a, G + y, c + b, a != 0 && b != 0 ? B.s(p) : a == 0 && b == 0 ? y % 12 == 0 ? B.AIR : B.f("ladder", SO) : y % 4 == 0 ? B.s(p) : b == -1 || y % 4 == 2 ? B.s("iron_bars") : B.AIR);
            v.set(c, G + y, c - 1, p); // la escala se apoya en esta cara
            v.set(c, G + y, c, B.f("ladder", SO));
        }
        for (int h : new int[]{40, 70, 86}) for (Direction d : Direction.Plane.HORIZONTAL) { // tambores de microondas
            if (r.chance(.35)) continue;
            int x = c + d.getStepX() * 2, z = c + d.getStepZ() * 2;
            for (int a = -1; a <= 1; a++) for (int y = -1; y <= 1; y++) v.set(x + d.getStepZ() * a, G + h + y, z + d.getStepX() * a, a == 0 && y == 0 ? "light_gray_concrete" : "white_concrete");
        }
        v.fill(c - 2, G + top, c - 2, c + 2, G + top, c + 2, Works.GRATE); v.set(c, G + top, c, B.f("ladder", SO)); v.set(c, G + top, c - 1, "white_concrete");
        Works.rails(v, c - 2, c - 2, c + 2, c + 2, G + top + 1, "iron_bars");
        v.fill(c - 1, G + top + 1, c - 1, c - 1, G + top + 5, c - 1, "red_concrete"); v.set(c - 1, G + top + 6, c - 1, "lightning_rod");
        m.loot(c + 1, G + top + 1, c - 1, "lookout"); v.set(c + 1, G + top + 1, c + 1, "redstone_lamp[lit=true]");
        // el hueco de abajo, para llegar a la escala
        v.fill(c, G + 2, c + 1, c, G + 4, c + 2, B.AIR); v.set(c, G + 1, c + 2, "light_gray_concrete"); v.set(c, G + 1, c + 3, B.f("polished_andesite_stairs", N));
        Finish.connect(v);
        return v;
    }

    /* ---------- centro de control ---------- */

    /** Edificio de una planta con sala de receptores; el rótulo mira al norte. */
    public static Vox control(long seed, Theme th) { return new Antennas(seed, CTRL_W, 16, CTRL_D).control(th); }

    private Vox control(Theme th) {
        int x0 = 1, x1 = CTRL_W - 2, z0 = 2, z1 = CTRL_D - 2, y = G + 1, top = G + 6;
        B.Mix wall = B.mix(WALL), floor = B.mix(FLOOR);
        v.fill(0, G, 0, CTRL_W - 1, G, CTRL_D - 1, floor, s);
        v.fill(x0, y, z0, x1, top + 1, z1, B.AIR);
        v.walls(x0, y, z0, x1, top - 1, z1, wall, s); v.fill(x0, top, z0, x1, top, z1, B.mix("gray_concrete*5,cyan_terracotta"), s); v.walls(x0, top + 1, z0, x1, top + 1, z1, B.mix("light_gray_concrete"), s);
        int hall = 9;
        for (int z : new int[]{hall - 1, hall + 2}) v.fill(x0 + 1, y, z, x1 - 1, top - 1, z, "white_concrete");
        for (int x : new int[]{10, 19}) { v.fill(x, y, z0 + 1, x, top - 1, hall - 2, "white_concrete"); v.fill(x, y, hall + 3, x, top - 1, z1 - 1, "white_concrete"); }
        String[] kind = {"office", "lobby", "meeting", "bedroom", "server", "kitchen"};
        for (int k = 0; k < 6; k++) {
            int i = k % 3, a = i == 0 ? x0 + 1 : i == 1 ? 11 : 20, b = i == 0 ? 9 : i == 1 ? 18 : x1 - 1, x = (a + b) / 2, z = k > 2 ? hall + 2 : hall - 1;
            boolean back = k > 2;
            for (int q = a + 1; q < b; q++) v.fill(q, y + 1, back ? z1 : z0, q, y + 2, back ? z1 : z0, "light_blue_stained_glass");
            v.door(x, y, z, "spruce_door", back ? N : SO, r.chance(.7), false); m.keepOpen(x, z);
            if (k == 1) { v.fill(14, y, z0, 15, y + 2, z0, B.AIR); m.keepOpen(14, z0); m.keepOpen(15, z0); v.fill(14, y, z, 15, y + 2, z, B.AIR); }
            m.furnish(kind[k], a, back ? z + 1 : z0 + 1, b, back ? z1 - 1 : z - 1, y, top - y);
            for (int q = 1; q < 3; q++) v.fill(x, y, z + (back ? q : -q), x, y + 1, z + (back ? q : -q), B.AIR);
        }
        v.fill(14, y, z0 + 1, 15, y + 1, hall - 1, B.AIR);
        v.fill(x1, y, hall, x1, y + 2, hall + 1, B.AIR);
        m.loot(x0 + 1, y, hall, "electronics"); m.loot(18, y, z1 - 1, "electronics"); m.spawner(x0 + 3, y, hall, Mobs.Kind.WALKERS);
        // tejado: rótulo, máquinas y parabólica pequeña
        v.fill(3, top + 1, z0, 25, top + 7, z0, "blue_concrete"); Glyphs.put(v, r, 14 + Glyphs.width("RADIO") / 2, top + 2, z0, N, "RADIO", "white_concrete", 0);
        for (int x = 4; x <= 24; x += 5) v.fill(x, top + 1, z0 + 1, x, top + 6, z0 + 1, "iron_bars");
        plate(23, top + 5, 13, .3, .8, -.5, 4, 0, 1, false); v.fill(23, top + 1, 13, 23, top + 4, 13, "gray_concrete");
        v.fill(6, top + 1, 10, 9, top + 2, 13, STEEL); v.set(7, top + 3, 11, B.f("create:encased_fan|iron_trapdoor", Direction.UP));
        return finish(th, .15);
    }
}
