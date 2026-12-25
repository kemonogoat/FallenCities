package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.cable.Link;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Radar Duga: muros de mástiles con sus dipolos en jaula, torres sueltas y los edificios soviéticos de al lado. El frente mira al norte y la capa G es el suelo.
 * Arriba solo hay vigas, cadenas y bloques normales: nada con entidad, salvo unos pocos conectores de cable.
 */
public final class Duga {
    /** Fondo de un muro, v de sus mástiles, alto por planta de los edificios, su fondo y el ancho de cada tramo de habitaciones. */
    public static final int DEPTH = 18, MAST = 9, HOUSE_D = 17, SLOT = 8, POST_W = 27, POST_D = 9, PYR = 13;
    private static final int G = 1, R = 6;
    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, WE = Direction.WEST;
    private static final String GX = "create:metal_girder[x=true,z=false,top=false,bottom=false]|iron_bars", GZ = "create:metal_girder[x=false,z=true,top=false,bottom=false]|iron_bars", GY = "create:metal_girder[x=false,z=false,top=true,bottom=true]|iron_bars",
            CX = "chain[axis=x]", CY = "chain[axis=y]", STEEL = Works.STEEL, RUST = "light_gray_concrete*3,light_gray_terracotta*2,brown_terracotta,gray_concrete";

    private final Vox v;
    private final Rand r;
    private final long s;
    private final Rooms m;

    private Duga(long seed, int w, int h, int d) { v = new Vox(w, G + h, d, G); r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); m.mess = .55; m.wood = "spruce"; }

    /** Pieza suelta, para mirarla sin mundo. */
    public static Vox make(long seed, Theme th) { return wall(seed, th, 15, 16, 90); }

    /** Barra inclinada sin saltos en diagonal: así no se toma por algo suelto. */
    static void rod(Vox v, double x0, double y0, double z0, double x1, double y1, double z1, String b) {
        int n = (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.max(Math.abs(y1 - y0), Math.abs(z1 - z0)))), px = 0, pz = 0;
        for (int k = 0; k <= n; k++) {
            double t = n == 0 ? 0 : (double) k / n;
            int x = (int) Math.round(x0 + (x1 - x0) * t), y = (int) Math.round(y0 + (y1 - y0) * t), z = (int) Math.round(z0 + (z1 - z0) * t);
            if (k > 0) { v.set(px, y, pz, b); v.set(x, y, pz, b); }
            v.set(x, y, z, b); px = x; pz = z;
        }
    }

    /* ---------- muro de antenas ---------- */

    public static int width(int masts, int step) { return (masts - 1) * step + 17; }

    /** masts mástiles cada step bloques y de tall de alto. */
    public static Vox wall(long seed, Theme th, int masts, int step, int tall) { return new Duga(seed, width(masts, step), tall + 8, DEPTH).wall(masts, step, tall); }

    /** Altura a la que se parte cada mástil y lo que se dobla por arriba. */
    private int[] cut;
    private double[] bend;

    private int lean(int k, int h) { double q = Math.max(0, h - 18) / 60.; return (int) Math.round(bend[k] * q * q); }

    private int x(int k, int step) { return 8 + k * step; }

    private Vox wall(int n, int step, int tall) {
        cut = new int[n]; bend = new double[n];
        java.util.Arrays.fill(cut, 999);
        int bad = r.chance(.75) ? r.i(1, n - 2) : -1;
        if (bad > 0) { cut[bad] = r.i(tall / 4, tall * 3 / 5); if (bad + 2 < n && r.chance(.5)) cut[bad + 1] = r.i(tall / 3, tall * 4 / 5); if (bad > 1) bend[bad - 1] = r.d(4, 7); }
        else if (n > 8) bend[r.chance(.5) ? 0 : n - 1] = r.d(-5, 5);
        int c = MAST;
        for (int k = 0; k < n; k++) mast(k, x(k, step), step, tall, k % 4 == 1 || k == n - 1);
        for (int k = 0; k + 1 < n; k++) span(k, step, tall);
        // malla del reflector: cables a lo largo, por detrás
        for (int h = 5; h < tall; h += 3) for (int x = 3; x < v.sx - 3; x++) {
            int k = Math.min(n - 2, Math.max(0, (x - 8) / step)); double f = Math.min(1, Math.max(0, (x - 8 - k * step) / (double) step));
            if (h > Math.min(cut[k], cut[k + 1]) || Math.abs(bend[k]) + Math.abs(bend[k + 1]) > 1 && h > tall / 2 || Noise.n2(s ^ 41, x / 13., h / 7.) > .73) continue;
            v.set(x, G + h, c + 5, CX);
        }
        for (int x = 3; x < v.sx - 3; x++) if ((x - 8) % step != 0 && x % 4 == 0) for (int h = 5; h < tall - 1; h++) if (v.empty(x, G + h, c + 5) && !v.empty(x, G + h - h % 3 - 1, c + 5) && Noise.n2(s ^ 42, x / 5., h / 9.) < .62) v.set(x, G + h, c + 5, CY);
        Finish.settle(v, r, .1);
        cables(n, step);
        Finish.connect(v);
        return v;
    }

    /** Bloque de un mástil: se desplaza con él y desaparece por encima de la rotura. */
    private void put(int k, int x, int h, int z, String b) {
        if (h > cut[k] + (int) (Rand.at(s ^ 43, x, z) * 5) - 2) return;
        v.set(x + lean(k, h), G + h, z, b);
    }

    private void mast(int k, int x, int step, int tall, boolean climb) {
        int c = MAST;
        B.Mix rust = B.mix(RUST);
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) for (int h = 0; h < 3; h++) if (Math.abs(a) + h < 4 && Math.abs(b) + h < 4) v.set(x + a, G + h, c + b, h == 0 ? "smooth_stone" : "light_gray_concrete");
        for (int h = 3; h <= tall; h++) {
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
                boolean corner = a != 0 && b != 0;
                String q = corner ? h % 9 == 0 ? STEEL : GY : a == 0 && b == 0 ? null : h % 3 == 0 ? a == 0 ? GX : GZ : (h + (a + b) * 2 & 3) == 0 ? "iron_bars" : null;
                if (q != null) put(k, x + a, h, c + b, q);
            }
            if (climb) { put(k, x, h, c + 1, "light_gray_concrete"); if (h <= cut[k] - 3) v.set(x + lean(k, h), G + h, c, B.f("ladder", N)); }
        }
        if (climb) { v.fill(x, G + 1, c - 3, x, G + 2, c - 1, B.AIR); for (int h = 1; h < 3; h++) { v.set(x, G + h, c, B.f("ladder", N)); v.set(x, G + h, c + 1, "light_gray_concrete"); } v.fill(x, G + 3, c - 1, x, G + 4, c - 1, B.AIR); }
        // cada seis bloques, dos dipolos en jaula al final de un brazo
        for (int h = 8; h <= tall - 2; h += 6) {
            if (h > cut[k] - 2 || Rand.at(s ^ 44, k, h) < .05) continue;
            for (int z = c - 2; z >= 3; z--) { put(k, x, h, z, GZ); if (z > 4) put(k, x, h + 1, z, z == c - 2 ? GZ : "chain[axis=z]"); }
            for (int z = c + 2; z <= c + 5; z++) put(k, x, h, z, GZ);
            for (int side : new int[]{-1, 1}) {
                int len = Rand.at(s ^ 45, k * 2 + side, h) < .08 ? 2 : 6;
                for (int a = 1; a <= len; a++) {
                    int q = x + a * side;
                    put(k, q, h, 3, GX);
                    if (a < 2 || a > 5) continue;
                    boolean ring = a == 2 || a == 5;
                    for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) put(k, q, h + d[0], 3 + d[1], ring ? d[0] == 0 ? GX : "iron_bars" : CX);
                }
            }
            put(k, x, h, 3, "light_gray_concrete");
        }
        if (cut[k] > tall) { // remate: ménsula en voladizo y pararrayos
            for (int z = 2; z <= c + 5; z++) put(k, x, tall + 1, z, Math.abs(z - c) < 2 ? STEEL : GZ);
            for (int h = tall + 2; h < tall + 5; h++) put(k, x, h, c, "iron_bars");
        }
    }

    /** Traviesas entre dos mástiles: cordones, montantes y, a media altura y arriba, pasarela con barandilla. */
    private void span(int k, int step, int tall) {
        int x0 = x(k, step) + 2, x1 = x(k + 1, step) - 2, c = MAST, lim = Math.min(cut[k], cut[k + 1]) - 3;
        boolean loose = Math.abs(bend[k]) + Math.abs(bend[k + 1]) > 1;
        for (int h = 12; h <= tall; h += 26) {
            boolean walk = h == 38 && tall > 60 || h + 26 > tall, broken = h > lim || loose && h > 45;
            for (int x = x0; x <= x1; x++) {
                if (broken) { int q = Math.min(x - x0, x1 - x), side = x - x0 < x1 - x ? k : k + 1; if (h > cut[side] - 3 || lean(side, h) != 0 || q > 1 + Rand.at(s ^ 46, k, h, side) * 5) continue; }
                v.set(x, G + h, c - 1, GX); v.set(x, G + h, c + 1, GX);
                if (!walk) { v.set(x, G + h - 2, c, GX); if ((x - x0) % 3 == 0) v.fill(x, G + h - 1, c, x, G + h, c, GY); continue; }
                v.set(x, G + h, c, GX);
                for (int b = -1; b <= 1; b++) v.set(x, G + h + 1, c + b, Works.GRATE);
                for (int b = -1; b <= 1; b += 2) v.set(x, G + h + 2, c + b, B.set(B.s(Works.RAIL), b < 0 ? "north" : "south", "true"));
            }
            if (!walk) continue;
            for (int j = k; j < k + 2; j++) { // paso a través del mástil
                if (broken || h > cut[j] - 4) continue;
                int x = x(j, step) + lean(j, h);
                boolean climb = v.get(x, G + h, c) != null && v.get(x, G + h, c).getBlock() instanceof net.minecraft.world.level.block.LadderBlock;
                for (int a = -1; a <= 1; a++) { v.set(x + a, G + h + 1, c - 1, Works.GRATE); v.fill(x + a, G + h + 2, c - 1, x + a, G + h + 3, c - 1, B.AIR); v.set(x + a, G + h + 2, c - 1, B.set(B.s(Works.RAIL), "north", "true")); }
                if (!climb) continue;
                if (h + 26 > tall) { // la escala sigue hasta la pasarela de arriba
                    v.fill(x, G + h + 1, c + 1, x, G + h + 5, c + 1, "light_gray_concrete"); v.fill(x, G + h + 3, c, x, G + h + 5, c, B.AIR);
                    for (int q = 1; q < 3; q++) v.set(x, G + h + q, c, B.f("ladder", N));
                }
                v.fill(x - 1, G + h + 2, c - 1, x + 1, G + h + 3, c - 1, B.AIR); v.set(x, G + h + 2, c - 1, B.set(B.s(Works.RAIL), "north", "true")); // de la escala se sale por delante
            }
        }
    }

    private void hook(int x, int y, int z, Direction d, List<Link> k) { v.set(x, y, z, B.f("fallencities:cable_connector", d)); v.tag(x, y, z, Link.tag(k)); }

    /** Cables de alimentación entre mástiles, a la altura del segundo brazo, y alguno cortado que cuelga. */
    private void cables(int n, int step) {
        int h = 14, z = MAST - 2;
        boolean[] ok = new boolean[n]; // solo donde sigue el brazo del que cuelga
        for (int k = 0; k < n; k++) ok[k] = cut[k] >= 30 && !v.empty(x(k, step), G + h, z) && v.empty(x(k, step), G + h - 1, z);
        for (int k = 0; k < n; k++) {
            if (!ok[k]) continue;
            List<Link> l = new ArrayList<>();
            if (k > 0 && ok[k - 1] && Rand.at(s ^ 47, k - 1, 0) > .15) l.add(new Link(-step, 0, 0, 230, Link.WHOLE));
            if (k + 1 < n && ok[k + 1]) l.add(Rand.at(s ^ 47, k, 0) > .15 ? new Link(step, 0, 0, 230, Link.WHOLE) : new Link(0, -9, 0, 0, Link.PLUMB));
            if (!l.isEmpty()) hook(x(k, step), G + h - 1, z, Direction.DOWN, l);
        }
    }

    /** Trozo de mástil caído, a lo largo de z, con algún dipolo todavía sujeto. */
    public static Vox fallen(long seed) { return new Duga(seed, 17, 6, 20).fallen(); }

    private Vox fallen() {
        int c = 8;
        for (int z = 0; z < 20; z++) {
            for (int a = -1; a <= 1; a += 2) for (int h = 1; h <= 3; h += 2) if (r.chance(.9)) v.set(c + a, G + h, z, GZ);
            if (z % 3 == 0) { v.set(c, G + 1, z, GX); v.set(c, G + 3, z, GX); v.set(c - 1, G + 2, z, GY); v.set(c + 1, G + 2, z, GY); }
        }
        for (int z = 3; z < 20; z += 6) for (int side : new int[]{-1, 1}) { int len = r.i(1, 6); for (int a = 2; a <= len; a++) v.set(c + a * side, G + 1, z, GX); }
        for (int k = 0; k < 14; k++) Finish.drop(v, r.i(1, 15), G + 5, r.i(19), B.s(r.pick(CX, "chain[axis=z]", GX, "smooth_stone_slab", "iron_bars")));
        Finish.settle(v, r, 0); Finish.connect(v);
        return v;
    }

    /** Torre suelta de celosía, ancha abajo y estrecha arriba, como las dos que hay entre los muros. */
    public static Vox pylon(long seed, int tall) { return new Duga(seed, PYR, tall + 6, PYR).pylon(tall); }

    private Vox pylon(int tall) {
        int c = PYR / 2;
        for (int h = 0; h <= tall; h++) {
            int w = (int) Math.round(1 + 4.4 * Math.pow(1 - h / (double) tall, 1.15)), down = h == 0 ? w : (int) Math.round(1 + 4.4 * Math.pow(1 - (h - 1) / (double) tall, 1.15));
            String p = h / 12 % 2 == 0 ? "red_terracotta" : "white_concrete";
            for (int a : new int[]{-1, 1}) for (int b : new int[]{-1, 1}) { v.set(c + a * w, G + h, c + b * w, h < 2 ? "smooth_stone" : p); if (down != w) { v.set(c + a * down, G + h, c + b * down, p); v.set(c + a * w, G + h, c + b * down, p); } }
            if (h < 2) continue;
            int q = h % 8;
            for (int a = -w + 1; a < w; a++) {
                boolean on = q == 0 || w > 1 && Math.abs(Math.abs(a) - Math.abs(q - 4) * w / 4.) < .6;
                if (on) { String x = q == 0 ? GX : "iron_bars", z = q == 0 ? GZ : "iron_bars"; v.set(c + a, G + h, c - w, x); v.set(c + a, G + h, c + w, x); v.set(c - w, G + h, c + a, z); v.set(c + w, G + h, c + a, z); }
            }
        }
        v.set(c, G + tall, c, STEEL); for (int k = 1; k < 5; k++) v.set(c, G + tall + k, c, "iron_bars");
        Finish.settle(v, r, 0); Finish.connect(v);
        return v;
    }

    /* ---------- edificios ---------- */

    /** Bloque soviético de pasillo central. slots = tramos de 8; brick = sin enlucir; kinds = salas, planta a planta: primero las de delante y luego las de detrás. */
    public static Vox house(long seed, Theme th, int slots, int floors, boolean brick, int pass, String... kinds) { return new Duga(seed, slots * SLOT + 3, floors * R + 11, HOUSE_D).house(th, slots, floors, brick, pass, kinds); }

    /** Ancho de {@link #house}. */
    public static int wide(int slots) { return slots * SLOT + 3; }

    /** pass = tramo de atrás que es un pasillo hacia el ala, o -1; pass = -2: esta es el ala, y su pasillo se abre por un extremo. */
    private Vox house(Theme th, int slots, int floors, boolean brick, int pass, String[] kinds) {
        int x0 = 1, x1 = slots * SLOT + 1, z0 = 1, z1 = HOUSE_D - 2, top = G + floors * R, st = slots / 2;
        B.Mix wall = B.mix(brick ? "bricks*6,granite*2,light_gray_terracotta,white_terracotta" : "smooth_sandstone*9,white_terracotta"), floor = B.mix("smooth_stone*4,polished_andesite,light_gray_concrete");
        v.fill(0, G, 0, v.sx - 1, G, HOUSE_D - 1, B.mix("smooth_stone*4,andesite,cracked_stone_bricks"), s);
        for (int y = G + 1; y <= top; y++) for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) {
            boolean ex = x == x0 || x == x1, ez = z == z0 || z == z1; int h = (y - G) % R;
            if (ex || ez) {
                boolean win = ez && h > 1 && h < 5 && (x - x0) % 4 > 1 && !(ex);
                double worn = Noise.fbm(s ^ 51, (x + z) * .13, y * .16);
                v.set(x, y, z, win ? B.s(Rand.at(s ^ 52, x / 2, y / R, z) < .45 ? "air" : "gray_stained_glass_pane") : h == 0 && !brick ? B.s("smooth_sandstone") : !brick && worn > .7 ? B.mix("bricks*4,granite,light_gray_terracotta").at(s, x, y, z) : wall.at(s, x, y, z));
                if (win && h == 2) v.set(x, y - 1, z == z0 ? z - 1 : z + 1, "smooth_stone_slab[type=top]"); // alféizar
            } else v.set(x, y, z, h == 0 ? floor.at(s, x, y, z) : z == 7 || z == 10 || (z < 7 || z > 10) && (x - x0) % SLOT == 0 ? B.s(h == 1 ? "green_terracotta" : "white_terracotta") : B.AIR);
        }
        Works.tower(v, x0 + st * SLOT + 6, 8, G, R, floors, SO, "polished_andesite", null);
        int sx = x0 + st * SLOT;
        for (int f = 0; f < floors; f++) {
            int y = G + f * R + 1;
            v.fill(sx + 1, y, 11, sx + 1, y + R - 2, z1 - 1, "white_terracotta"); v.fill(sx + 7, y, 11, sx + 7, y + R - 2, z1 - 1, "white_terracotta");
            for (int k = 0; k < slots; k++) for (int back = 0; back < 2; back++) {
                if (back == 1 && k == st) continue;
                int a = x0 + k * SLOT + 1, b = a + SLOT - 2, x = a + 3, z = back == 0 ? 7 : 10; boolean entry = f == 0 && back == 0 && k == st;
                if (back == 1 && k == pass) { v.fill(x, y, 10, x + 1, y + 2, HOUSE_D - 1, B.AIR); v.fill(x, y - 1, HOUSE_D - 1, x + 1, y - 1, HOUSE_D - 1, "smooth_stone"); v.fill(x - 1, y, 11, x - 1, y + 4, z1 - 1, "white_terracotta"); v.fill(x + 2, y, 11, x + 2, y + 4, z1 - 1, "white_terracotta"); continue; }
                String kind = entry ? "lobby" : kinds[(f * slots * 2 + back * slots + k) % kinds.length];
                if (entry) { v.fill(x, y, 0, x + 1, y + 2, 7, B.AIR); for (int q = 0; q < 2; q++) { m.keepOpen(x + q, z0); m.keepOpen(x + q, 7); } }
                else { v.fill(x, y, z, x, y + 1, z, B.AIR); m.keepOpen(x, z); if (r.chance(.6)) v.door(x, y, z, "spruce_door", back == 0 ? SO : N, r.chance(.7), false); }
                if (kind.equals("control")) console(a, 2, b, y);
                else m.furnish(kind.equals("military") ? "storage" : kind, a, back == 0 ? 2 : 11, b, back == 0 ? 6 : z1 - 1, y, R - 1);
                if (kind.equals("military")) for (int q = 0; q < 2; q++) { int bx = r.i(a, b), bz = back == 0 ? r.i(2, 5) : r.i(12, z1 - 1); if (v.empty(bx, y, bz)) m.loot(bx, y, bz, "military"); }
                if (entry) v.fill(x, y, 0, x + 1, y + 2, 7, B.AIR); else v.fill(x, y, back == 0 ? 6 : 11, x, y + 1, back == 0 ? 6 : 11, B.AIR);
            }
            for (int x = x0 + 4; x < x1; x += 12) v.set(x, y + R - 2, 8, "createdeco:yellow_iron_lamp[facing=down,lit=" + r.chance(.12) + "]|lantern[hanging=true]");
            if (pass == -2) v.fill(x0, y, 8, x0, y + 2, 9, B.AIR);
            int gx = x0 + r.i(3, x1 - 5); if (v.empty(gx, y, 9) && Math.abs(gx - sx - 4) > 4) m.spawner(gx, y, 9, f == floors - 1 && !brick ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS);
        }
        // azotea: peto, caseta de ladrillo de la escalera, chapa ondulada y respiraderos
        for (int x = x0 - 1; x <= x1 + 1; x++) for (int z = z0 - 1; z <= z1 + 1; z++) if (x < x0 || x > x1 || z < z0 || z > z1) v.set(x, top, z, "smooth_stone_slab[type=top]");
        v.walls(x0, top + 1, z0, x1, top + 1, z1, B.mix(brick ? "bricks" : "smooth_sandstone"), s);
        B.Mix red = B.mix("bricks*5,granite*2,white_terracotta");
        for (int x = sx + 1; x <= sx + 7; x++) for (int z = 7; z <= z1; z++) for (int y = top + 1; y <= top + 5; y++) {
            boolean e = x == sx + 1 || x == sx + 7 || z == 7 || z == z1;
            if (y == top + 5) v.set(x, y, z, "smooth_stone_slab"); else if (e) v.set(x, y, z, red.at(s, x, y, z)); else if (v.get(x, y, z) == null) v.set(x, y, z, B.AIR);
        }
        v.fill(sx + 3, top + 1, 7, sx + 4, top + 3, 7, B.AIR);
        for (int k = 0; k < slots; k++) if (k != st && r.chance(.5)) { int x = x0 + k * SLOT + r.i(2, 4), z = r.i(4, 11); v.fill(x, top + 1, z, x + 1, top + 2, z + 1, "light_gray_concrete"); v.set(x, top + 3, z, "iron_trapdoor"); }
        if (!brick && slots > 5) for (int x = x0 + 3; x < sx - 2; x++) for (int y = 1; y < 5; y++) v.set(x, top + y, 5, y == 4 ? "smooth_stone_slab" : (x & 1) == 0 ? "white_concrete" : "light_gray_concrete"); // antepecho de chapa
        m.loot(sx - 3, top + 1, 9, "lookout");
        // la escalera se guarda y se repone tras el deterioro: siempre se puede subir a la azotea
        int ex = sx + 2, ez = 8, ew = 5, ed = Works.depth(R), eh = top + 4 - G;
        BlockState[] keep = new BlockState[ew * ed * eh];
        for (int k = 0; k < keep.length; k++) keep[k] = v.get(ex + k % ew, G + 1 + k / (ew * ed), ez + k / ew % ed);
        Finish.settle(v, r, .3);
        Finish.last(v, r, .22 * FCConfig.RUIN.get(), th, true, .25, .3 * FCConfig.GREEN.get());
        for (int k = 0; k < keep.length; k++) { int x = ex + k % ew, y = G + 1 + k / (ew * ed), z = ez + k / ew % ed; if (keep[k] != null) v.set(x, y, z, keep[k]); else if (!v.empty(x, y, z)) v.set(x, y, z, B.AIR); }
        v.fill(sx + 3, top + 1, 7, sx + 4, top + 3, 7, B.AIR);
        Finish.connect(v);
        return v;
    }

    /** Sala de operadores: pantallas en la pared del pasillo y pupitres. */
    private void console(int a, int z, int b, int y) {
        for (int x = a; x <= b; x++) {
            if (x - a != 3 && x - a != 2 && x - a != 4) v.fill(x, y + 1, z + 5, x, y + 3, z + 5, r.chance(.2) ? "lime_stained_glass" : "black_stained_glass");
            if (x == a + 3) continue;
            v.set(x, y, z + 1, "gray_concrete"); v.set(x, y + 1, z + 1, x % 2 == 0 ? B.f("observer", SO) : B.s("create:brass_casing|note_block"));
            if (r.chance(.6)) m.chair(x, y, z + 2, N);
        }
        m.loot(a, y, z + 3, "lab"); m.loot(b, y, z + 3, r.chance(.5) ? "electronics" : "launch");
    }

    /** Puesto de guardia junto a la entrada: garita, barrera levantada y un muro con un mosaico. Mide POST_W x POST_D; el camino queda a su derecha. */
    public static Vox post(long seed, Theme th) { return new Duga(seed, POST_W, 14, POST_D).post(th); }

    private Vox post(Theme th) {
        int y = G + 1;
        // mosaico: cielo, estrella, rayos y los dos muros del radar
        for (int x = 0; x <= 16; x++) for (int h = 0; h < 9; h++) {
            int a = x - 8, b = h - 5; double l = Math.hypot(a, b), g = Math.toDegrees(Math.atan2(b, a)) + 360;
            boolean rim = x == 0 || x == 16 || h == 0 || h == 8, star = Math.abs(a) + Math.abs(b) < 3 || a == 0 && b == 3 || Math.abs(a) == 3 && b == 1 || Math.abs(a) == 2 && b == -2, wall = Math.abs(a) > 3 && h < 5 - (8 - Math.abs(a)) / 3 && h > 0;
            String q = rim ? "light_gray_concrete" : star ? "red_concrete" : wall ? (a & 1) == 0 || h % 2 == 0 ? "gray_concrete" : "light_blue_terracotta" : l < 7.5 && g % 45 < 20 ? "yellow_concrete" : h < 2 ? "green_terracotta" : "light_blue_concrete";
            if (!rim && r.chance(.08)) q = r.pick("bricks", "light_gray_terracotta");
            v.set(x, y + 2 + h, 7, q); v.set(x, y + 2 + h, 8, "bricks");
        }
        v.fill(0, y, 7, 16, y + 1, 8, "bricks"); // zócalo: así asoma por encima de la valla
        v.fill(0, G, 6, 16, G, 8, "smooth_stone");
        // garita
        v.fill(17, G, 0, 25, G, 8, B.mix("smooth_stone*3,andesite"), s);
        v.fill(18, y, 1, 24, y + 4, 7, B.AIR); v.walls(18, y, 1, 24, y + 3, 7, B.mix("white_terracotta*4,bricks,smooth_sandstone"), s);
        v.fill(17, y + 4, 0, 25, y + 4, 8, "gray_concrete");
        v.fill(20, y + 1, 1, 22, y + 2, 1, "gray_stained_glass_pane"); v.fill(24, y + 1, 3, 24, y + 2, 5, "gray_stained_glass_pane"); v.fill(24, y, 6, 24, y + 1, 6, B.AIR); m.keepOpen(24, 6);
        m.furnish("office", 19, 2, 23, 6, y, 4); v.fill(23, y, 6, 23, y + 1, 6, B.AIR);
        m.loot(19, y, 2, "military"); m.spawner(19, y, 6, Mobs.Kind.WALKERS);
        // barrera
        v.fill(26, G, 3, 26, y, 3, "yellow_concrete"); for (int h = 1; h < 8; h++) v.set(26, y + h, 3, h % 2 == 0 ? "red_concrete" : "white_concrete");
        Finish.settle(v, r, .3);
        Finish.last(v, r, .06 * FCConfig.RUIN.get(), th, true, .2, .25 * FCConfig.GREEN.get());
        return v;
    }

    /* ---------- árboles que han crecido dentro ---------- */

    public static final int TREE = 9;

    /** Abeto alto, abedul o tronco seco. */
    public static Vox tree(long seed, Theme th) { return new Duga(seed, TREE, 20, TREE).tree(th); }

    private Vox tree(Theme th) {
        int c = TREE / 2; boolean dry = th == Theme.DRY, pine = !dry && r.chance(th == Theme.COLD ? .9 : .6), dead = r.chance(dry ? .85 : .15);
        String wood = dry ? "acacia" : pine ? "spruce" : th == Theme.LUSH ? "jungle" : "birch";
        int h = dry ? r.i(4, 6) : pine ? r.i(10, 16) : r.i(7, 11);
        v.set(c, G, c, "rooted_dirt"); v.fill(c, G + 1, c, c, G + h, c, wood + "_log");
        if (dead) { for (int k = 0; k < 5; k++) { Direction d = r.pick(N, SO, E, WE); int y = G + r.i(h / 2, h); for (int q = 1; q <= r.i(1, 3); q++) { if (!v.empty(c + d.getStepX() * q, y, c + d.getStepZ() * q)) break; v.set(c + d.getStepX() * q, y, c + d.getStepZ() * q, wood + "_log[axis=" + d.getAxis().getName() + "]"); } } return v; }
        BlockState leaf = B.s(wood + "_leaves[persistent=true]");
        for (int y = pine ? 3 : h / 2; y <= h + 2; y++) {
            double k = (h + 2 - y) / (double) (h - 1), w = pine ? .6 + k * 3 * (y % 3 == 0 ? .55 : y % 3 == 1 ? 1.15 : .85) : 2.7 * Math.sqrt(Math.max(0, 1 - Math.pow((y - h * .85) / (h * .4), 2)));
            for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) if (Math.hypot(a, b) < w + (r.d() - .5) * .5 && v.empty(c + a, G + y, c + b)) v.set(c + a, G + y, c + b, leaf);
        }
        Finish.settle(v, r, 0);
        return v;
    }
}
