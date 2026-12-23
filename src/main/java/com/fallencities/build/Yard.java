package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.plan.Landmarks;
import com.fallencities.util.Rand;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Piezas comunes de los recintos grandes y el reparto de sus edificios. */
public final class Yard {
    static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    static final String STEEL = "createdeco:industrial_iron_sheet_metal|light_gray_concrete",
            HULL = "createdeco:industrial_iron_hull|iron_block", BARS = "createdeco:industrial_iron_bars|iron_bars", CATWALK = "createdeco:industrial_iron_catwalk[bottom=true]|iron_trapdoor",
            RUBBLE = "light_gray_concrete*3,gravel*3,cobblestone*2,andesite*2,iron_bars";

    private Yard() {}

    interface Maker { Vox make(Rand r, Theme t); }

    /** Edificio en el plano del recinto (frente al norte). w y d, ya girado; turn = hacia dónde mira su frente. */
    record Piece(String name, int u, int v, int w, int d, Direction turn, Maker make) {}

    /** Edificio en su sitio. Se construye la primera vez que un chunk lo toca y se suelta si falta memoria. */
    public static final class Part {
        public final int x0, z0, x1, z1;
        private final Piece p;
        private final Landmarks.Spot s;
        private SoftReference<Vox> vox;

        private Part(Landmarks.Spot s, Piece p) {
            this.s = s; this.p = p;
            int[] a = s.world(p.u, p.v), b = s.world(p.u + p.w - 1, p.v + p.d - 1);
            x0 = Math.min(a[0], b[0]); z0 = Math.min(a[1], b[1]); x1 = Math.max(a[0], b[0]); z1 = Math.max(a[1], b[1]);
        }

        public synchronized Vox vox() {
            Vox v = vox == null ? null : vox.get();
            if (v == null) vox = new SoftReference<>(v = p.make.make(new Rand(Rand.hash(s.seed, p.u, p.v)), s.theme).facing(p.turn).facing(s.front));
            return v;
        }
    }

    /** Los edificios del recinto, repartidos una sola vez. */
    @SuppressWarnings("unchecked")
    public static List<Part> airport(Landmarks.Spot s) {
        synchronized (s) {
            if (s.cache == null) { List<Part> l = new ArrayList<>(); for (Piece p : Airport.pieces(new Rand(s.seed))) l.add(new Part(s, p)); s.cache = l; }
            return (List<Part>) s.cache;
        }
    }

    /** Para las pruebas: una pieza suelta por su nombre, sin girar. */
    public static Vox piece(String name, long seed, Theme t) {
        for (Piece p : Airport.pieces(new Rand(seed))) if (p.name.equals(name)) return p.make.make(new Rand(seed), t);
        throw new IllegalArgumentException(name);
    }

    /** Para las pruebas: piezas que se pisan, se salen o no miden lo que dicen. */
    public static List<String> clashes(long seed) {
        List<String> out = new ArrayList<>();
        List<Piece> l = Airport.pieces(new Rand(seed));
        for (int i = 0; i < l.size(); i++) {
            Piece a = l.get(i);
            Vox v = a.make.make(new Rand(seed), Theme.TEMPERATE).facing(a.turn);
            if (v.sx != a.w || v.sz != a.d) out.add(a.name + " mide " + v.sx + "x" + v.sz + " y no " + a.w + "x" + a.d);
            if (a.u < 2 || a.v < 2 || a.u + a.w > Airport.W - 2 || a.v + a.d > Airport.D - 2) out.add(a.name + " se sale");
            for (int j = 0; j < i; j++) { Piece b = l.get(j); if (a.u < b.u + b.w && b.u < a.u + a.w && a.v < b.v + b.d && b.v < a.v + a.d) out.add(a.name + " pisa " + b.name); }
        }
        return out;
    }

    /* ---------- piezas de obra ---------- */

    /** Tramo recto de n peldaños que sube hacia f desde el suelo y, con el paso despejado por encima. (x,z) = primer peldaño, el de menor coordenada a lo ancho. */
    static void stairs(Vox v, int x, int y, int z, Direction f, int n, int wide, String stair, String body) {
        boolean ns = f.getAxis() == Direction.Axis.Z;
        for (int k = 0; k < n; k++) for (int q = 0; q < wide; q++) {
            int a = x + f.getStepX() * k + (ns ? q : 0), b = z + f.getStepZ() * k + (ns ? 0 : q);
            for (int h = y + 1; h <= y + k; h++) v.set(a, h, b, body);
            v.set(a, y + 1 + k, b, B.f(stair, f));
            for (int h = 2; h <= 5; h++) v.set(a, y + k + h, b, B.AIR);
        }
    }

    /** Barandilla alrededor del hueco de un tramo, en la planta de arriba; abierta por donde se llega. */
    static void rails(Vox v, int x, int y, int z, Direction f, int n, int wide) {
        boolean ns = f.getAxis() == Direction.Axis.Z;
        for (int k = 0; k < n; k++) for (int q : new int[]{-1, wide}) put(v, x + f.getStepX() * k + (ns ? q : 0), y, z + f.getStepZ() * k + (ns ? 0 : q), BARS);
        for (int q = -1; q <= wide; q++) put(v, x - f.getStepX() + (ns ? q : 0), y, z - f.getStepZ() + (ns ? 0 : q), BARS);
    }

    static void put(Vox v, int x, int y, int z, BlockState s) { if (v.empty(x, y, z)) v.set(x, y, z, s); }

    static void put(Vox v, int x, int y, int z, String s) { if (v.empty(x, y, z)) v.set(x, y, z, s); }

    /**
     * Escalera de caracol cuadrada en un hueco de 7x7 con esquina (x,z), de dos de ancho y con el centro macizo: cada lado sube 3 y acaba en un rellano.
     * Empieza en la esquina noroeste a la altura del suelo y; tras cada lado se está en NE, SE, SO, NO… sides*3 = lo que sube.
     */
    static void spiral(Vox v, int x, int y, int z, int sides, String stair, String body) {
        int top = y + sides * 3;
        v.fill(x + 2, y + 1, z + 2, x + 4, top - 1, z + 4, body);
        for (int k = 0; k <= sides; k++) { // rellanos
            int c = k % 4, a = x + (c == 1 || c == 2 ? 5 : 0), b = z + (c > 1 ? 5 : 0);
            v.fill(a, y + k * 3, b, a + 1, y + k * 3, b + 1, body);
            if (k == sides) break;
            for (int i = 0; i < 3; i++) for (int q = 0; q < 2; q++) {
                int h = y + k * 3 + 1 + i, sx = x + (c == 0 ? 2 + i : c == 1 ? 5 + q : c == 2 ? 4 - i : q), sz = z + (c == 0 ? q : c == 1 ? 2 + i : c == 2 ? 5 + q : 4 - i);
                v.set(sx, h, sz, B.f(stair, c == 0 ? E : c == 1 ? S : c == 2 ? W : N));
                if (i > 0 || k > 0) v.set(sx, h - 1, sz, body);
                for (int u = 1; u < 4; u++) if (h + u <= top + 3) v.set(sx, h + u, sz, B.AIR);
            }
        }
    }

    /** Cinta de Create de hasta 18 bloques, de (x,z) hacia f. */
    static void belt(Vox v, int x, int y, int z, Direction f, int n) {
        for (int k = 0; k < n; k++) v.set(x + f.getStepX() * k, y, z + f.getStepZ() * k, "create:belt[casing=false,facing=" + f.getName() + ",slope=horizontal,part=" + (k == 0 ? "start" : k == n - 1 ? "end" : "middle") + "]|smooth_stone_slab");
    }

    /** Maleta o bulto; de vez en cuando, uno que se puede registrar. */
    static void bag(Vox v, Rooms m, Rand r, int x, int y, int z, String table) {
        if (!v.empty(x, y, z)) return;
        if (r.chance(.12)) m.loot(x, y, z, table); else v.set(x, y, z, r.pick("brown_wool", "gray_wool", "blue_wool", "red_wool", "black_wool", "create:cardboard_block|composter", "brown_carpet", "spruce_trapdoor"));
    }

    /** Sala con tabiques y vano de dos bloques. Las medidas incluyen las paredes; las que ya estén se respetan. y = suelo, h = altura libre. */
    static void room(Vox v, Rooms m, String type, int x0, int z0, int x1, int z1, int y, int h, Direction door, String wall) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (x == x0 || x == x1 || z == z0 || z == z1) for (int k = 1; k <= h; k++) put(v, x, y + k, z, wall);
        int cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
        for (int q = 0; q < 2; q++) {
            int x = door == W ? x0 : door == E ? x1 : cx + q, z = door == N ? z0 : door == S ? z1 : cz + q;
            for (int k = 1; k <= 3; k++) v.set(x, y + k, z, B.AIR);
            m.keepOpen(x, z);
        }
        m.furnish(type, x0 + 1, z0 + 1, x1 - 1, z1 - 1, y + 1, h);
    }

    static void sign(Vox v, int x, int y, int z, Direction f, String color, String... lines) {
        if (!v.empty(x, y, z)) return;
        v.set(x, y, z, B.f("spruce_wall_sign", f));
        v.tag(x, y, z, Arch.signTag(color, true, lines));
    }

    static BlockState girder(boolean x) { return B.s("create:metal_girder[x=" + x + ",z=" + !x + "]|iron_block"); }

    static BlockState girderUp() { return B.s("create:metal_girder[x=false,z=false]|andesite_wall"); }

    /** Parapeto de sacos terreros en U abierto hacia el sur, con su caja. */
    static void sandbags(Vox v, Rooms m, int x, int z, String table) {
        int y = v.g + 1;
        for (int a = 0; a < 5; a++) for (int b = 0; b < 3; b++) if (a == 0 || a == 4 || b == 0) { put(v, x + a, y, z + b, "smooth_sandstone"); if (a % 2 == 0) put(v, x + a, y + 1, z + b, "smooth_sandstone_slab"); }
        if (v.empty(x + 1, y, z + 1)) m.loot(x + 1, y, z + 1, table);
    }

    /** Torre de focos. */
    static void flood(Vox v, Rand r, int x, int z, int h) {
        for (int k = 1; k <= h; k++) v.set(x, v.g + k, z, k == 1 ? "polished_andesite" : "andesite_wall");
        for (int a = -1; a <= 1; a++) v.set(x + a, v.g + h + 1, z, r.chance(.25) ? "sea_lantern" : "redstone_lamp");
    }

    /** Tienda de campaña grande a dos aguas, abierta por los dos extremos, de w x d con (x,z) en la esquina. */
    static void tent(Vox v, int x, int z, int w, int d, String cloth, long seed) {
        int g = v.g, mid = (w - 1) / 2;
        B.Mix c = B.mix(cloth);
        for (int b = 0; b < d; b++) for (int a = 0; a < w; a++) {
            int q = Math.min(a, w - 1 - a), y = g + 2 + Math.min(q, 3);
            v.set(x + a, g, z + b, B.mix("coarse_dirt*2,light_gray_wool*3,gravel").at(seed, a, 0, b));
            if (Rand.at(seed, a, 1, b) < .93) v.set(x + a, y, z + b, c.at(seed, a, y, b));
            if (q == 0) v.set(x + a, g + 1, z + b, c.at(seed, a, 1, b));
            if ((b == 0 || b == d - 1) && Math.abs(a - mid) > 1) for (int k = g + 1; k < y; k++) v.set(x + a, k, z + b, c.at(seed, a, k, b));
        }
    }

    /** Letras de 5 de alto pegadas a una cara norte. Devuelve la x siguiente. */
    static int text(Vox v, int x, int y, int z, String t, String block) {
        for (char ch : t.toCharArray()) {
            String[] g = glyph(ch);
            for (int row = 0; row < 5; row++) for (int c = 0; c < g[row].length(); c++) if (g[row].charAt(c) == '#') v.set(x - c, y + 4 - row, z, block);
            x -= g[0].length() + 1;
        }
        return x;
    }

    public static String[] glyph(char c) {
        return (switch (c) {
            case 'A' -> ".##. #..# #### #..# #..#"; case 'E' -> "#### #... ###. #... ####"; case 'R' -> "###. #..# ###. #.#. #..#"; case 'O' -> ".##. #..# #..# #..# .##.";
            case 'P' -> "###. #..# ###. #... #..."; case 'U' -> "#..# #..# #..# #..# .##."; case 'T' -> "##### ..#.. ..#.. ..#.. ..#.."; case 'H' -> "#..# #..# #### #..# #..#";
            case '0' -> "### #.# #.# #.# ###"; case '2' -> "### ..# ### #.. ###"; case '7' -> "### ..# .#. .#. .#."; case '9' -> "### #.# ### ..# ###";
            default -> ". . . . .";
        }).split(" ");
    }

    /** Desgaste, verde y uniones, según la configuración. scars = además cristales rotos y mordiscos en la fachada. */
    static Vox done(Vox v, Rand r, Theme t, boolean scars, double decay) {
        Finish.last(v, r, decay * FCConfig.RUIN.get(), t, scars, .35 + decay * .7, (.15 + decay * .6) * FCConfig.GREEN.get());
        return v;
    }
}
