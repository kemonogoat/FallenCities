package com.fallencities.build;

import com.fallencities.Rotors;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayDeque;
import net.minecraft.core.Direction;

/**
 * Aerogenerador moderno, con el rotor hacia el norte: torre blanca que arranca en verde, góndola ovalada y tres palas anchas en la raíz.
 * Los enteros giran: detrás del buje hay un eje de molino de Create y las palas llevan un refuerzo de velas ({@link com.fallencities.Rotors}).
 * Los dañados están quietos. Se entra por la puerta del pie y una escala sube por dentro hasta la góndola.
 */
public final class Turbine {
    /** Medidas del volumen, columna del eje de la torre y capa del suelo. */
    public static final int W = 59, D = 23, X = 29, Z = 12, G = 2;
    /** Estado: entero, con una pala rota, sin rotor y quemado, o partido por la torre. */
    public enum State { WHOLE, TORN, BURNT, STUMP }

    private static final String WHITE = "white_concrete*14,calcite";
    private final Vox v;
    private final long s;
    private final Rand r;
    private final State st;
    private final int h;

    private Turbine(long seed, State st, int h, int len) { s = seed; this.st = st; this.h = h; r = new Rand(seed); v = new Vox(W, G + h + len + 6, D, G); }

    /** h = altura de la torre (45 a 60); len = largo de las palas (20 a 26); turn = giro del rotor en grados. */
    public static Vox make(long seed, State st, int h, int len, double turn, Theme th) {
        Turbine t = new Turbine(seed, st, h, len);
        int top = st == State.STUMP ? t.r.i(11, 19) : h;
        t.foot();
        t.tower(top);
        if (st != State.STUMP) { t.nacelle(len); t.rotor(len, turn); }
        Rooms m = new Rooms(t.v, t.r);
        m.loot(X - 1, G + 1, Z - 1, "industrial");
        if (st != State.STUMP) m.loot(X + 1, G + h + 1, Z + 5, "electronics");
        return t.v;
    }

    /** Radio de la torre a esa altura: se afina hacia arriba. */
    public static double radius(int y, int h) { return 3.3 - 1.3 * Math.min(1, y / (double) h); }

    /** Color de la torre: verde al pie, que se va aclarando. */
    public static String paint(long seed, int x, int y, int z) {
        double k = y + (Rand.at(seed ^ 1, x, y, z) - .5) * 1.6;
        return k < 2.6 ? "green_concrete" : k < 4.6 ? "green_terracotta" : k < 6.4 ? "lime_terracotta" : k < 8 ? "lime_concrete*2,white_concrete" : k < 9.5 ? "lime_concrete,white_concrete*4" : WHITE;
    }

    private void skin(int x, int y, int z, String m) {
        double n = Noise.n3(s ^ 2, x * .4, y * .06, z * .4);
        if (n > .77 && y > G + 10) m = "light_gray_concrete*4,calcite,diorite,granite";
        v.set(x, y, z, B.mix(m).at(s, x, y, z));
    }

    private void foot() {
        for (int x = X - 7; x <= X + 7; x++) for (int z = Z - 7; z <= Z + 7; z++) {
            double d = Math.hypot(x - X, z - Z);
            if (d <= 5.4) { v.set(x, G, z, B.mix("light_gray_concrete*3,smooth_stone*3,andesite").at(s, x, 0, z)); v.set(x, G - 1, z, "smooth_stone"); }
            else if (d <= 7.4) v.set(x, G, z, B.mix("gravel*4,coarse_dirt,andesite").at(s, x, 0, z));
            if (Math.abs(d - 4.8) < .5 && (x + z) % 2 == 0) v.set(x, G + 1, z, "stone_button[face=floor]"); // pernos de anclaje
        }
    }

    private void tower(int top) {
        for (int y = G; y <= G + top; y++) {
            double q = radius(y - G, h), in = q - 1.15;
            for (int x = X - 4; x <= X + 4; x++) for (int z = Z - 4; z <= Z + 4; z++) {
                double d = Math.hypot(x - X, z - Z);
                if (d > q) continue;
                if (st == State.STUMP && y > G + top - 5 && Noise.n2(s ^ 3, (x + z) * .5, (x - z) * .5) * 6 < y - G - top + 5) continue; // borde rasgado
                if (d > in) skin(x, y, z, y == G ? "smooth_stone" : paint(s, x, y - G, z));
                else if (y > G) v.set(x, y, z, B.AIR);
                else v.set(x, y, z, "smooth_stone");
            }
            if (y == G) continue;
            int k = y - G;
            if (k % 14 == 0 && k < top - 3) for (int x = X - 2; x <= X + 2; x++) for (int z = Z - 2; z <= Z + 2; z++) if (Math.hypot(x - X, z - Z) <= in) v.set(x, y, z, "createdeco:industrial_iron_catwalk|iron_trapdoor[half=top]");
            v.set(X, y, Z + 1, k < 2 ? "smooth_stone" : "light_gray_concrete"); // espina a la que se agarra la escala
            v.set(X, y, Z, r.chance(.02) ? "air" : "ladder[facing=north]");
        }
        for (int z = Z - 4; z <= Z - 2; z++) for (int y = G + 1; y <= G + 2; y++) v.set(X, y, z, B.AIR);
        if (r.chance(.6)) { v.set(X, G + 1, Z - 3, "iron_door[half=lower,facing=south,open=true]"); v.set(X, G + 2, Z - 3, "iron_door[half=upper,facing=south,open=true]"); }
        v.set(X + 1, G + 4, Z - 4, "createdeco:yellow_iron_lamp[facing=north]|wall_torch[facing=north]");
    }

    /** Huevo tendido a lo largo de Z, con el buje delante. */
    private void nacelle(int len) {
        double cy = G + h + 2.2;
        for (int x = X - 4; x <= X + 4; x++) for (int y = G + h - 1; y <= G + h + 6; y++) for (int z = Z - 6; z <= Z + 9; z++) {
            double b = (z - Z - 1) / 7.6, a = Math.hypot((x - X) / 3.3, (y - cy) / 3.1), d = a * a + b * b;
            if (d > 1) continue;
            boolean in = Math.pow(Math.hypot((x - X) / 2.2, (y - cy) / 2.1), 2) + Math.pow((z - Z - 1) / 6.3, 2) < 1;
            if (in && y > G + h) { v.set(x, y, z, B.AIR); continue; }
            if (x == X && z == Z && y <= G + h) continue; // boca de la escala
            if (st == State.BURNT && Noise.n3(s ^ 5, x * .4, y * .4, z * .4) > .56) { if (y > G + h) v.set(x, y, z, B.AIR); continue; }
            v.set(x, y, z, B.mix(st == State.BURNT ? "black_concrete*2,blackstone*2,gray_concrete,cobbled_deepslate" : WHITE).at(s, x, y, z));
        }
        int y = G + h + 2;
        for (int z = Z - 5; z <= Z + 5; z++) if (z != Z) v.set(X, y, z, z == Z + 2 ? Energy.WINDING : z == Z + 3 ? Energy.CASING : z == Z + 4 ? "create:gearbox[axis=x]" : "create:shaft[axis=z]");
        if (st == State.WHOLE) Rotors.put(v, X, y, Z - 5, Direction.NORTH, len + 1, 4, 1); else if (st == State.TORN) v.set(X, y, Z - 5, Rotors.BEARING + "[facing=north]");
        v.set(X, G + h + 6, Z + 5, "lightning_rod"); v.set(X, G + h + 5, Z + 5, B.mix(WHITE).at(s, X, 5, 5));
    }

    /** El buje y las palas, en el plano z = Z - 7 y el de detrás. */
    private void rotor(int len, double turn) {
        int cy = G + h + 2, cz = Z - 7;
        for (int x = X - 2; x <= X + 2; x++) for (int y = cy - 2; y <= cy + 2; y++) for (int z = cz - 2; z <= cz + 1; z++)
            if (Math.hypot(Math.hypot(x - X, y - cy), z < cz ? (z - cz) * 1.1 : 0) <= 2.35) v.set(x, y, z, B.mix(st == State.BURNT ? "blackstone,gray_concrete" : WHITE).at(s, x, y, z));
        int torn = r.i(3), worse = r.i(3);
        for (int k = 0; k < 3; k++) {
            double full = st == State.BURNT ? len * (k == worse ? 0 : r.d(.2, .7)) : st == State.TORN && k == torn ? len * r.d(.25, .55) : len;
            double a = Math.toRadians(turn + k * 120), ax = Math.sin(a), ay = Math.cos(a);
            for (int x = X - len - 2; x <= X + len + 2; x++) for (int y = cy - len - 2; y <= cy + len + 2; y++) {
                double u = (x - X) * ax + (y - cy) * ay, c = (x - X) * ay - (y - cy) * ax;
                if (u < 1.5 || u > full - Noise.n2(s ^ 7, c * .9, k * 9) * (full < len ? 3 : 0)) continue;
                double[] e = edge(u / len);
                if (c < e[0] || c > e[1]) continue;
                boolean burnt = st == State.BURNT && u > full - 5;
                for (int z = cz; z <= cz + (u < len * .3 && c > -1.2 && c < 1.2 ? 1 : 0); z++) v.set(x, y, z, B.mix(burnt ? "black_concrete,gray_concrete,blackstone" : WHITE).at(s, x, y, z));
                if (st != State.BURNT && u > len * .1 && u < len * .62 && c > e[0] + .4 && c < e[1] - .4 && v.empty(x, y, cz + 1)) v.set(x, y, cz + 1, "create:white_sail[facing=south]");
            }
        }
        if (st == State.WHOLE) tidy(len, cy, cz);
    }

    /** Quita de las puntas lo que solo se toca en diagonal: no giraría con el resto. */
    private void tidy(int len, int cy, int cz) {
        boolean[] ok = new boolean[v.sx * v.sy];
        ArrayDeque<int[]> q = new ArrayDeque<>();
        q.add(new int[]{X, cy});
        while (!q.isEmpty()) {
            int[] a = q.poll();
            if (v.empty(a[0], a[1], cz) || ok[a[1] * v.sx + a[0]]) continue;
            ok[a[1] * v.sx + a[0]] = true;
            for (int k = 0; k < 4; k++) q.add(new int[]{a[0] + (k == 0 ? 1 : k == 1 ? -1 : 0), a[1] + (k == 2 ? 1 : k == 3 ? -1 : 0)});
        }
        for (int x = 0; x < v.sx; x++) for (int y = cy - len - 2; y < v.sy; y++) if (!ok[y * v.sx + x] && !v.empty(x, y, cz)) v.set(x, y, cz, (net.minecraft.world.level.block.state.BlockState) null);
    }

    /** Bordes de la pala a esa fracción de su largo: cilíndrica en la raíz, muy ancha enseguida y en punta al final. */
    public static double[] edge(double f) {
        double lead = f < .1 ? 1.1 : 1.1 - f * .55, trail = f < .1 ? 1.1 : f < .22 ? 1.1 + (f - .1) / .12 * 2.3 : 3.4 * Math.pow(1 - (f - .22) / .78, 1.15) + .15;
        return new double[]{-lead, trail};
    }
}
