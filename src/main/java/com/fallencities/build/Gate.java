package com.fallencities.build;

import static com.fallencities.plan.Strait.*;

import com.fallencities.plan.Strait;
import com.fallencities.plan.Strait.State;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Puente colgante rojo, columna a columna sobre su plano: s es la distancia a lo largo del eje y a la que hay hasta él, a lo ancho.
 * Entero o derrumbado cambia solo la cota de la calzada en cada s ({@link #road}), qué tramos faltan y por dónde van los cables.
 */
public final class Gate {
    /** Una columna del mundo en la que se dibuja. */
    public interface Pen {
        /** Primer bloque de terreno, sin contar el agua. */
        int top();
        void set(int y, BlockState s, CompoundTag t);
        default void set(int y, BlockState s) { set(y, s, null); }
        default void set(int y, String s) { set(y, B.s(s), null); }
        boolean air(int y);
        /** Deja el terreno a esa altura, con su misma piel. */
        void level(int y);
    }

    static final String PAVE = "smooth_stone*7,stone*2,andesite*2,light_gray_concrete*4,mossy_cobblestone", RAIL = "mangrove_fence";
    private static final B.Mix NEW = B.mix("red_terracotta*5,red_concrete*4,waxed_cut_copper"), OLD = B.mix("red_terracotta*4,orange_terracotta*2,red_concrete"), RUST = B.mix("orange_terracotta*3,terracotta*3,brown_terracotta*2,red_terracotta*2,waxed_exposed_cut_copper"),
            ROAD = B.mix("gray_concrete*16,cyan_terracotta*3,deepslate_tiles"), WORN = B.mix("gray_concrete*3,cyan_terracotta*3,cobbled_deepslate*2,andesite,tuff"), HALF = B.mix("polished_deepslate_slab*5,deepslate_tile_slab*3,cobbled_deepslate_slab*2"),
            SHOULDER = B.mix("gravel*2,coarse_dirt,andesite"), WALK = B.mix(PAVE), CONCRETE = B.mix("light_gray_concrete*6,smooth_stone*3,stone*2,andesite*2,white_terracotta"), STAINED = B.mix("andesite*3,stone*2,mossy_cobblestone*2,light_gray_concrete*2,cobblestone"),
            ROCK = B.mix("stone*6,andesite*3,cobblestone*2,tuff"), SANDROCK = B.mix("sandstone*4,smooth_sandstone*2,red_sandstone,terracotta*2"), PILLAR = B.mix("white_terracotta*3,smooth_sandstone*4,cut_sandstone*2,light_gray_concrete");
    /** Hueco que deja cada torre en el tablero y ancho de la calzada con sus aceras. */
    private static final int TOWER = 9, EDGE = 14;
    /**
     * Embudos de las dos puntas. El puente empieza con el ancho de la carretera ({@link com.fallencities.plan.Road#HW}) y se abre poco a poco; a FUNNEL
     * bloques ya va a lo ancho, antes de los macizos de anclaje.
     */
    private static final int FUNNEL = 68, JOIN = 4;

    /** Cuánto se ha abierto el puente en s: 0 en las puntas, 1 a todo su ancho. */
    private static double open(int s) {
        double t = Math.max(0, Math.min(1, (Math.min(s, END - s) - JOIN) / (double) FUNNEL));
        return t * t * (3 - 2 * t);
    }

    /** Último bloque de calzada a cada lado del eje: de 6, como en la carretera, a 9. */
    private static int lane(int s) { return 6 + (int) Math.round(3 * open(s)); }

    /** Borde del puente: el arcén en las puntas; con sitio para acera, el canto de esta. */
    private static int rim(int s) {
        int r = 7 + (int) Math.round((EDGE - 7) * open(s));
        return r < lane(s) + 3 ? lane(s) + 1 : r;
    }

    /** ¿Está b sobre esa raya, que se ensancha con el embudo? Donde da un salto se rellena el codo, para que no quede cortada en diagonal. */
    private static boolean on(int b, int s, java.util.function.IntUnaryOperator line) {
        int here = line.applyAsInt(s), before = line.applyAsInt(s < END / 2 ? Math.max(0, s - 1) : Math.min(END, s + 1));
        return b == here || b >= before && b < here;
    }

    private final Shape q;
    private final long seed;
    private final boolean dry, whole;
    /** Altura de la calzada en cada s, en medios bloques; NaN donde se cayó. land es el terreno en el eje. */
    private final double[] road = new double[END + 1], land = new double[END + 1];
    private final double[] roll = new double[END + 1];
    /** Altura del cable de cada lado (0 = a negativa) y si ahí sigue tensando tirantes; NaN = no hay. */
    private final double[][] cable = new double[2][END + 1];
    private final Vox[] tower = new Vox[2];
    /** Cuánto se tumba cada torre por bloque de altura, a lo largo y a lo ancho, y capa por la que está partida. */
    private final double[] lean = new double[2], side = new double[2];
    private final int[] snap = {999, 999};
    private final Vox fort, ship;
    private final int shipS, shipY;
    private final List<Thing> things = new ArrayList<>();
    private final List<int[]> rocks = new ArrayList<>();

    /** Algo apoyado en la calzada, ya girado: esquina en a y s, y altura. */
    private record Thing(Vox v, int a, int s, int y) {}

    private record Shape(int e0, int e1, int deck, int sea, int bed, int fort, int[] base) {}

    /** ground da la altura del terreno en un punto (u, v) del plano. */
    public Gate(Strait.Shape p, IntBinaryOperator ground) {
        q = new Shape(p.e0(), p.e1(), p.deck(), p.sea(), p.bed(), p.fort(), p.base());
        seed = p.seed(); whole = p.state() == State.WHOLE; dry = p.state() == State.DRY;
        Rand r = new Rand(seed ^ 0x6A7E1L);
        for (int s = 0; s <= END; s += 8) { double[] c = plan(s, 0); land[s] = ground.applyAsInt((int) Math.round(c[0]), (int) Math.round(c[1])); }
        for (int s = 0; s <= END; s++) { int k = s / 8 * 8, n = Math.min(k + 8, END / 8 * 8); land[s] = k == n ? land[k] : land[k] + (land[n] - land[k]) * (s - k) / 8.; }
        for (int k = 0; k < 2; k++) tower[k] = GateTower.make(Rand.hash(seed, k, 3), q.deck - q.base[k]);
        profile();
        if (whole) cables(); else wreck(p.bad(), r.fork(2));
        fort = q.fort == NO_FORT ? null : GateFort.make(Rand.hash(seed, 5, 5));
        ship = dry ? Ship.cargo(Rand.hash(seed, 6, 6), Theme.DRY) : null;
        shipS = p.bad() == 0 ? T1 + 148 : T2 - 148;
        shipY = q.bed - 6;
        for (int s = 0; s <= END; s++) if (!Double.isNaN(road[s])) road[s] = Math.round(road[s] * 2) / 2.;
        traffic(r.fork(3));
    }

    /** Del eje al plano: {u, v}. */
    public static double[] plan(double s, double a) {
        if (s <= P2) return new double[]{C + a, s};
        double t = (s - P2) / R;
        return new double[]{C + R - (R - a) * Math.cos(t), P2 + (R - a) * Math.sin(t)};
    }

    /** ¿Queda (u, v) más allá de las puntas del puente? Ahí manda la carretera que llega. */
    public static boolean beyond(int u, int v) { return v < 0 || v > P2 && C + R - u > 0 && P2 + Math.round(R * Math.atan2(v - P2, C + R - u)) > END; }

    /** Cota de la calzada, primer bloque libre, o NaN si ahí se cayó. */
    public double road(int s) { return road[Math.max(0, Math.min(END, s))]; }

    /** El acero pintado, con más óxido por rachas. */
    static BlockState red(long seed, int a, int y, int s) {
        double n = Noise.n3(seed, a * .13, y * .09, s * .13);
        return (n > .74 ? RUST : n > .52 ? OLD : NEW).at(seed, a, y, s);
    }

    private static double mix(double a, double b, double t) { return a + (b - a) * Math.max(0, Math.min(1, t)); }

    private void profile() {
        double h1 = Math.max(q.deck - 6, mix(q.e0, q.deck, .55)), h2 = Math.max(q.deck - 5, mix(q.e1, q.deck, .7)), h3 = Math.max(q.deck - 9, mix(q.e1, q.deck, .5));
        double[] raw = new double[END + 1];
        for (int s = 0; s <= END; s++) {
            raw[s] = s < 4 ? q.e0 : s < A1 ? mix(q.e0, h1, (s - 4.) / (A1 - 4)) : s < T1 - 14 ? mix(h1, q.deck, (s - A1) / (T1 - 14. - A1)) : s <= T1 + 14 ? q.deck : s < T2 - 14 ? q.deck + 3 * (1 - Math.pow((s - (T1 + T2) / 2.) / ((T2 - T1) / 2. - 14), 2))
                    : s <= T2 + 14 ? q.deck : s < A2 ? mix(q.deck, h2, (s - T2 - 14.) / (A2 - T2 - 14)) : s < P2 ? mix(h2, h3, (s - A2) / (double) (P2 - A2)) : mix(h3, q.e1, (s - P2) / (END - 5. - P2));
        }
        for (int s = 0; s <= END; s++) { double t = 0; for (int k = -4; k <= 4; k++) t += raw[Math.max(0, Math.min(END, s + k))]; road[s] = t / 9; }
    }

    /** Un tramo de cable entre dos puntos, con esa flecha por debajo de la recta. */
    private void span(int f, double s0, double y0, double s1, double y1, double sag) {
        if (s0 > s1) { span(f, s1, y1, s0, y0, sag); return; }
        for (int s = (int) Math.ceil(s0); s <= s1; s++) if (s >= 0 && s <= END) { double t = (s - s0) / (s1 - s0); cable[f][s] = y0 + (y1 - y0) * t - sag * 4 * t * (1 - t); }
    }

    private void cables() {
        double top = q.deck + TALL - 2;
        for (int f = 0; f < 2; f++) { java.util.Arrays.fill(cable[f], Double.NaN); span(f, A1 - 2, road[A1 - 2] - 2, T1, top, 5); span(f, T1, top, T2, top, TALL - 9); span(f, T2, top, A2 + 2, road[A2 + 2] - 2, 5); }
    }

    /** Derrumbado. bad es la torre inclinada: por su lado el tablero cae como una rampa; por el otro cuelga de los cables. */
    private void wreck(int bad, Rand r) {
        int g = bad == 0 ? 1 : -1, tb = bad == 0 ? T1 : T2, tg = bad == 0 ? T2 : T1, ab = bad == 0 ? A1 : A2, ag = bad == 0 ? A2 : A1;
        int up = q.deck - q.base[bad];
        lean[bad] = -g * r.d(.17, .24); side[bad] = r.d(-.05, .05);
        boolean cut = r.chance(.5);
        int good = 1 - bad;
        if (cut) snap[good] = q.deck - q.base[good] + r.i(28, 44);
        else lean[good] = g * r.d(.02, .05);
        double low = q.bed + 11, slope = Math.min(.5, Math.max(.2, (q.deck - low) / 104.));
        int end = r.i(108, 118), hang = r.i(40, 50);
        double tilt = r.d(.1, .2) * (r.chance(.5) ? 1 : -1);
        for (int x = 0; x <= T2 - T1; x++) {
            int s = tb + g * x, y = T2 - T1 - x;
            if (x < end) { road[s] = Math.min(road[s], q.deck - Math.max(0, x - 7) * slope); roll[s] = tilt * Math.min(1, Math.max(0, x - 12) / 50.); }
            else if (y > hang) road[s] = Double.NaN;
            else { road[s] -= Math.pow(Math.max(0, y - 16), 2) * .034; roll[s] = -tilt * .8 * Math.max(0, y - 20) / 30.; }
        }
        int hole = 30 + r.i(12), wide = r.i(7, 13); // el vano de tierra de la torre mala, hundido y con un hueco
        for (int x = 1; x < Math.abs(tb - ab); x++) { int s = tb - g * x; double t = x / (double) Math.abs(tb - ab); road[s] -= Math.sin(t * Math.PI) * 5; if (x > hole && x < hole + wide) road[s] = Double.NaN; }
        for (int k = 0; k < 3; k++) { int x = 38 + k * 33 + r.i(-4, 4); rocks.add(new int[]{tb + g * x, r.i(-5, 5), (int) (q.deck - (x - 7) * slope) - 11}); }
        double tall = up + TALL - 2, sb = tb + lean[bad] * tall, yb = q.deck + TALL - 2, yg = cut ? q.base[good] + snap[good] - 2 : yb, sg = cut ? tg : tg + lean[good] * (yg - q.base[good]);
        for (int f = 0; f < 2; f++) java.util.Arrays.fill(cable[f], Double.NaN);
        int keep = r.i(2), gone = 1 - keep;
        span(keep, sb, yb, sg, yg, TALL + 4 + r.i(12));
        for (int f = 0; f < 2; f++) { span(f, ab - g * 2, clean(ab - g * 2) - 2, sb, yb, 12); span(f, ag + g * 2, clean(ag + g * 2) - 2, sg, yg, f == keep ? 6 : 14); }
        // el otro cable se partió: cada punta cae desde su torre
        for (int x = 0; x < 46; x++) {
            int s = (int) Math.round(sg) - g * x;
            cable[gone][s] = Math.max(land[s] + 1, yg - x * 1.1 - x * x * .07);
            int o = (int) Math.round(sb) + g * x;
            if (x < 22) cable[gone][o] = yb - x * 2.2 - x * x * .12;
        }
    }

    private double clean(int s) { return Double.isNaN(road[s]) ? q.deck - 6 : road[s]; }

    /** Coches, autobuses y camiones parados por los carriles. */
    private void traffic(Rand r) {
        for (int s = 10; s < P2 - 14; s += r.i(5, whole ? 17 : 13)) {
            int lane = r.i(6), n = r.chance(.12) ? 11 : r.chance(.1) ? 12 : 6, a = lane < 3 ? -9 + lane * 3 : 1 + (lane - 3) * 3;
            if (Math.abs(s + n / 2 - T1) < 3 || bay(s - 1, s + n, a, a + 2) || Math.max(Math.abs(a), Math.abs(a + 2)) > Math.min(lane(s), lane(s + n))) continue;
            double lo = 999, hi = -999, roll = 0;
            for (int k = s; k < s + n; k++) { lo = Math.min(lo, road[k]); hi = Math.max(hi, road[k]); roll = Math.max(roll, Math.abs(this.roll[k])); }
            if (Double.isNaN(lo + hi) || hi - lo > 1 || roll > .06) continue;
            Vox v = n == 11 ? Wrecks.bus(r.fork(s)) : n == 12 ? Wrecks.truck(r.fork(s), r.i(3)) : Wrecks.car(r.fork(s), r.i(5));
            if (r.chance(.5)) v = v.facing(Direction.SOUTH);
            things.add(new Thing(v, a, s, (int) Math.ceil(hi)));
        }
    }

    /** Plazas de los vehículos que se montan, en el eje: {s0, a0, s1, a1}. */
    public static final int[][] BAYS = {{36, 1, 46, 4}, {126, -9, 138, -6}, {T1 + 20, 2, T1 + 32, 5}, {(T1 + T2) / 2 - 8, -5, (T1 + T2) / 2 + 6, -1}, {(T1 + T2) / 2 + 24, 5, (T1 + T2) / 2 + 36, 9}, {T2 - 36, -8, T2 - 24, -4}, {T2 + 18, 1, T2 + 30, 4}};

    private static boolean bay(int s0, int s1, int a0, int a1) { for (int[] b : BAYS) if (s0 <= b[2] && s1 >= b[0] && a0 <= b[3] && a1 >= b[1]) return true; return false; }

    /** Altura a la que se posa el vehículo de esa plaza, o -1 si la calzada no está o no es llana. */
    public int rest(int[] b) {
        double lo = 999, hi = -999, t = 0;
        for (int s = b[0]; s <= b[2]; s++) { lo = Math.min(lo, road[s]); hi = Math.max(hi, road[s]); t = Math.max(t, Math.abs(roll[s])); }
        return Double.isNaN(lo + hi) || hi - lo > 1.5 || t > .02 ? -1 : (int) Math.ceil(hi);
    }

    /* ---------- columna ---------- */

    /** Hasta dónde llega lo que se dibuja a los lados del eje. */
    public static final int REACH = 60;

    /** Dibuja la columna (u, v) del plano. Devuelve si ha tocado algo. */
    public boolean column(int u, int v, Pen p) {
        double sr = v, ar = u - C;
        if (v > P2) {
            double x = C + R - u, z = v - P2;
            if (x < 20) return false;
            sr = P2 + R * Math.atan2(z, x); ar = R - Math.hypot(x, z);
        }
        int s = (int) Math.round(sr), a = (int) Math.round(ar), b = Math.abs(a);
        if (s < -24 || s > END + 24 || b > REACH) return false;
        boolean any = grade(s, a, sr, ar, p);
        any |= rocks(s, a, p) | piers(s, a, p) | fort(u, v, p);
        if (ship != null) any |= ship(s, a, p);
        if (s >= 0 && s <= END) { any |= anchors(s, a, p); any |= deck(s, a, p); any |= cable(s, a, p); }
        for (int k = 0; k < 2; k++) any |= tower(k, s, a, p);
        if (s >= 0 && s <= END && b <= 9 && !Double.isNaN(road[s])) for (Thing t : things) if (a >= t.a && a < t.a + t.v.sx && s >= t.s && s < t.s + t.v.sz)
            for (int y = 0; y < t.v.sy; y++) { BlockState o = t.v.get(a - t.a, y, s - t.s); if (o != null && !o.isAir()) p.set(t.y - 1 - t.v.g + y, o, t.v.tagAt(a - t.a, y, s - t.s)); }
        return any;
    }

    /** Suelo junto a la calzada: desmonte donde el monte la tapa y terraplén donde casi la toca. */
    private boolean grade(int s, int a, double sr, double ar, Pen p) {
        int k = Math.max(0, Math.min(END, s)), t = p.top();
        double d = Math.max(0, Math.abs(ar) - rim(k)), e = Math.max(0, Math.max(-sr, sr - END)), r = Math.hypot(d, e), h = clean(k);
        if (r > 32) return false;
        if (!Double.isNaN(road[k]) && roll[k] != 0) return false;
        boolean truss = k > A1 && k < A2;
        // bajo la celosía el desmonte se hace hondo poco a poco: de golpe quedaba un foso con paredes rectas
        double deep = truss ? 1 + 10 * Math.min(1, Math.max(0, Math.min(k - A1, A2 - k) / 48.)) : 1;
        double run = Math.max(0, r - 1 + (Noise.fbm(seed ^ 71, sr * .07, ar * .07) - .5) * Math.min(14, r * 2)), fill = h - 1 - Math.max(0, r - 1) * (e > d ? .35 : .7);
        double cut = h - deep + run * (e > d ? .45 : .7) + Math.max(0, run - 14) * .9;
        boolean bank = !truss && (k < A1 - 12 || k > P2 + 8) && h - land[k] <= 4.5;
        int y = t > cut ? (int) Math.floor(cut) : bank && t < fill ? (int) Math.floor(fill) : t;
        if (y == t) return false;
        if (y > t && y - t > 9) return false;
        p.level(y);
        if (y < t && r > 2) dress(y, (int) Math.round(sr), (int) Math.round(ar), p);
        return true;
    }

    /** Cota del talud a esa distancia del llano, con el borde irregular. */
    private int slope(int y, double r, int u, int v) {
        return y + (int) Math.floor(Math.max(0, r + (Noise.fbm(seed ^ 72, u * .08, v * .08) - .5) * Math.min(12, r * 2)) * .8);
    }

    /** Piedras, matas y tierra suelta en un desmonte, para que no parezca recién cortado. */
    private void dress(int y, int s, int a, Pen p) {
        double n = Noise.fbm(seed ^ 73, s * .13, a * .13), r = Rand.at(seed ^ 74, s, a);
        if (n > .63) p.set(y, r < .5 ? "stone" : r < .8 ? "andesite" : "cobblestone");
        else if (dry) { if (r < .02) p.set(y + 1, "dead_bush"); }
        else if (r < .12) p.set(y + 1, "short_grass");
        else if (r < .14) p.set(y + 1, B.s("oak_leaves[persistent=true]"));
    }

    /** Agujas de roca en las que descansa el tramo caído. */
    private boolean rocks(int s, int a, Pen p) {
        boolean any = false;
        for (int[] o : rocks) {
            double d = Math.hypot(s - o[0], a - o[1]) * (1 + .5 * (Noise.n2(seed ^ o[0], s * .3, a * .3) - .5));
            int t = p.top(), y = (int) (o[2] - Math.max(0, d - 4) / .2);
            if (d > 22 || y <= t) continue;
            for (int k = t - 1; k <= y; k++) p.set(k, (dry ? SANDROCK : ROCK).at(seed, a, dry ? k / 2 : k, dry ? 0 : s));
            any = true;
        }
        return any;
    }

    /** Pilares de las dos torres, con su escollera, y los de los viaductos. */
    private boolean piers(int s, int a, Pen p) {
        for (int k = 0; k < 2; k++) {
            int ds = s - (k == 0 ? T1 : T2), base = q.base[k], t = p.top();
            double e = Math.pow(Math.abs(a) / 22.5, 3) + Math.pow(Math.abs(ds) / 10.5, 3), ring = Math.hypot(a / 30., ds / 18.);
            if (e <= 1) {
                double in = Math.pow(Math.abs(a) / 21.5, 3) + Math.pow(Math.abs(ds) / 9.5, 3);
                for (int y = Math.min(t, base - 1) - 2; y < base; y++) p.set(y, (y < q.sea + 3 ? STAINED : CONCRETE).at(seed, a, y, s));
                if (in > 1 && base > q.sea + 6) p.set(base - 3, "smooth_stone");
                return true;
            }
            if (ds == 0 && Math.abs(a) == 23) { for (int y = t + 1; y < base; y++) p.set(y, B.set(B.f("ladder", a > 0 ? Direction.EAST : Direction.WEST), "waterlogged", String.valueOf(y < q.sea && t < q.sea))); return true; }
            if (t < q.sea - 3 && ring <= 1.04 && ring > .93) { for (int y = t; y <= q.sea + (Noise.n2(seed ^ 77, a * .2, s * .2) > .68 && !whole ? -2 : 1); y++) p.set(y, STAINED.at(seed, a, y, s)); return true; }
        }
        if (s < 0 || s > END || s >= A1 - 10 && s <= P2 + 6) return false;
        int d = s < A1 ? s % 20 - 14 : (s - P2) % 20 - 12, b = Math.abs(a), w = rim(s);
        double h = road[s];
        if (Math.min(s, END - s) < 12) { // estribo: la cabeza del puente se asienta entera en el terreno, sin aire debajo
            if (b > w || Double.isNaN(h) || p.top() >= (int) Math.floor(h) - 2) return false;
            for (int y = p.top() - 1, m = (int) Math.floor(h) - 2; y <= m; y++) p.set(y, (b == w ? STAINED : CONCRETE).at(seed, a, y, s));
            return true;
        }
        if (d < 0 || d > 2 || b > Math.min(12, w) || h - land[s] <= 4.5) return false;
        int top = (int) Math.floor(h) - 5;
        for (int y = b >= Math.min(6, w - 3) && b <= 9 ? p.top() - 1 : top - 1; y <= top; y++) p.set(y, CONCRETE.at(seed, a, y, s));
        return true;
    }

    /** Macizos de anclaje, los dos pilones del arco y el arco. */
    private boolean anchors(int s, int a, Pen p) {
        int b = Math.abs(a), t = p.top();
        for (int c : new int[]{A1, A2, P2}) {
            int d = Math.abs(s - c);
            double h = clean(c);
            if (d <= 5 && b >= 15 && b <= 20) { // pilones
                boolean core = d <= 4 && b >= 16 && b <= 19;
                int top = (int) h + (core ? 12 : 9) + (core && d <= 2 && b >= 17 && b <= 18 ? 2 : 0);
                if (d == 5 && (b == 15 || b == 20)) return false;
                for (int y = Math.min(t, (int) h - 1) - 1; y <= top; y++) if (d != 5 && b != 15 && b != 20 || s != c && b != 17 && b != 18 || y < h + 2 || y > h + 7) p.set(y, y == (int) h + 9 || y == top ? B.s("smooth_stone") : PILLAR.at(seed, a, y, s));
                if (t < h - 14 && Noise.n2(seed ^ 41, s * .3, a * .3) > .62 && !dry) for (int y = t + 1; y < t + 9; y++) p.set(y, "mossy_cobblestone");
                return true;
            }
            if (d <= (c == A1 ? 7 : 4) && b <= 14) { // macizo hasta el terreno
                int top = (int) Math.floor(road(s)) - (c == A1 ? 3 : 4);
                for (int y = Math.min(t, top) - 2; y <= top; y++) p.set(y, CONCRETE.at(seed, a, y, s));
                return true;
            }
        }
        if (s > A2 + 4 && s < P2 - 4 && (b == 8 || b == 9 || b == 12 || b <= 8)) {
            double half = (P2 - A2) / 2. - 4, x = (s - (A2 + P2) / 2.) / half, y = clean(s) - 5 - 14 * x * x;
            int lo = (int) Math.floor(y), n = (int) Math.ceil(28 * Math.abs(x) / half), hi = (int) Math.floor(clean(s)) - 4;
            boolean rib = b == 8 || b == 9 || b == 12;
            if (rib) for (int k = lo - 1 - n; k <= lo; k++) p.set(k, red(seed, a, k, s));
            else if (Math.floorMod(s - A2, 7) == 4) p.set(lo - 1, red(seed, a, lo - 1, s));
            if (rib && b != 9 && Math.floorMod(s - A2, 7) == 4) for (int k = lo + 1; k <= hi; k++) p.set(k, red(seed, a, k, s));
        }
        return false;
    }

    /** Tablero: firme, aceras, barandas y celosía con su pasarela. */
    private boolean deck(int s, int a, Pen p) {
        double h = road[s];
        int b = Math.abs(a), c = lane(s), w = rim(s), end = Math.min(s, END - s);
        if (b > w + 1 || Double.isNaN(h)) return false;
        // bordillo entre calzada y acera, con su baranda; en las mismas puntas todavía es el arcén de grava de la carretera
        boolean kerb = b > c && b <= w && on(b, s, o -> lane(o) + 1), edge = b <= w && b > c + 1 && on(b, s, Gate::rim), gravel = kerb && end < JOIN + 2;
        boolean tip = false; // bordes rotos
        if (!whole) for (int k = 1; k <= 5; k++) for (int f = -1; f <= 1; f += 2) { int n = s + f * k; if (n >= 0 && n <= END && Double.isNaN(road[n])) { tip = true; if (Rand.at(seed ^ f, a / 2, 7) * 5 >= k) return false; } }
        int drop = (int) Math.round(a * roll[s]), f = (int) Math.floor(h) + drop, i = s > 0 && !Double.isNaN(road[s - 1]) ? Math.min(6, Math.max(0, (int) Math.abs(Math.floor(h) - Math.floor(road[s - 1])) - 1)) : 0;
        boolean half = h - Math.floor(h) > .4, truss = s > A1 + 7 && s < A2 - 4, sand = dry && Noise.fbm(seed ^ 21, s * .06, a * .09) > .56;
        int top = half ? f : f - 1; // el último bloque de bordillos y cantos
        double moss = Noise.fbm(seed ^ 22, s * .07, a * .13) + b * .012;
        if (b == w + 1) { vines(s, a, f, p); return true; }
        for (int k = f; k < f + 5; k++) if (!p.air(k)) p.set(k, B.AIR);
        for (int k = f - 1 - i; k < f; k++) p.set(k, b <= c ? asphalt(s, a, half) : gravel ? SHOULDER.at(seed, a, 0, s) : kerb || edge ? red(seed, a, k, s) : WALK.at(seed, a, 0, s));
        int paint = half && b <= c ? paint(s, a) : 0; // la pintura sigue en los medios escalones, para que las rayas del embudo no queden cortadas
        if (half) p.set(f, b <= c ? paint == 0 ? HALF.at(seed, a, 0, s) : B.s(paint == 1 ? "bamboo_mosaic_slab" : "smooth_quartz_slab") : gravel ? B.s("cobblestone_slab") : kerb || edge ? red(seed, a, f, s) : B.s(moss > .66 ? "mossy_cobblestone_slab" : "smooth_stone_slab"));
        else if (!kerb && !edge) litter(s, a, f, moss, sand, p);
        p.set(f - 2 - i, b == w || b == c + 1 || s % 6 == 0 ? red(seed, a, f - 2, s) : B.s("light_gray_concrete"));
        boolean porch = Math.abs(s - T1) <= TOWER || Math.abs(s - T2) <= TOWER;
        if (kerb && !gravel && !porch) {
            int m = Math.floorMod(s, 24);
            if (m > 2) p.set(top + 1, m % 6 == 0 || m == 3 || m == 23 ? red(seed, a, top + 1, s) : B.s(RAIL));
            if (m == 13 && b == c + 1 && (s / 24 & 1) == (a > 0 ? 0 : 1) && road[s] > land[s] - 1) { for (int k = 2; k <= 6; k++) p.set(top + k, RAIL); p.set(top + 7, red(seed, a, top + 7, s)); }
        }
        if (b == c && Math.floorMod(s, 24) == 13 && (s / 24 & 1) == (a > 0 ? 0 : 1) && !porch) p.set(top + 7, "createdeco:yellow_industrial_iron_lamp[facing=down,lit=false]|redstone_lamp");
        if (edge && !porch && !(tip && Rand.at(seed, s, a) < .5)) { p.set(top + 1, s % 8 == 0 ? red(seed, a, top + 1, s) : B.s(RAIL)); if (s % 8 == 0) p.set(top + 2, "red_sandstone_slab"); }
        if (!truss) { if (b == 4 || b == Math.min(12, w - 2)) for (int k = f - 4 - i; k < f - 2; k++) p.set(k, red(seed, a, k, s)); else if (s % 6 == 0) p.set(f - 3, red(seed, a, f - 3, s)); return true; }
        truss(s, a, b, f, half, i, tip, p);
        return true;
    }

    private void truss(int s, int a, int b, int f, boolean half, int i, boolean tip, Pen p) {
        int m = Math.floorMod(s, 12), z = m <= 6 ? m : 12 - m, bot = f - 10;
        if (b == 11 || b == 12 && m % 6 == 0) {
            for (int k = f - 3 - i; k <= f - 3; k++) p.set(k, red(seed, a, k, s));
            for (int k = bot - i; k <= bot; k++) p.set(k, red(seed, a, k, s));
            if (m % 6 == 0) for (int k = bot; k <= f - 3; k++) p.set(k, red(seed, a, k, s));
            else for (int k = bot + z; k <= Math.min(f - 3, bot + z + 1 + i); k++) p.set(k, red(seed, a, k, s));
        }
        if (b <= 11 && m % 6 == 0) { p.set(bot, red(seed, a, bot, s)); if (b != 0 && b != 1) p.set(f - 3, red(seed, a, f - 3, s)); }
        if (b >= 3 && b < 11 && m % 6 != 0 && Math.abs(b - 3 - z * 7 / 6) < 1) p.set(bot, red(seed, a, bot, s));
        if (b <= 2 && !(tip && Rand.at(seed ^ 5, s, a) < .6) && (whole || Noise.n2(seed ^ 6, s * .12, 3) > .28)) {
            for (int k = bot - i; k <= bot; k++) p.set(k, b == 2 || m % 6 == 0 ? red(seed, a, k, s) : B.s("smooth_stone"));
            if (half) p.set(bot + 1, b == 2 ? red(seed, a, bot + 1, s) : B.s("smooth_stone_slab"));
            if (b == 2 && Math.abs(s - T1) > 4 && Math.abs(s - T2) > 4) p.set(bot + (half ? 2 : 1), RAIL);
            if (b == 0 && m == 3) p.set(f - 3, "createdeco:yellow_industrial_iron_lamp[facing=down,lit=false]|lantern[hanging=true]");
        }
    }

    private BlockState asphalt(int s, int a, boolean half) {
        int paint = half ? 0 : paint(s, a);
        if (paint != 0) return B.s(paint == 1 ? "yellow_terracotta" : "white_concrete");
        return (Noise.fbm(seed ^ 20, s * .09, a * .16) > .58 ? WORN : ROAD).at(seed, a, 0, s);
    }

    /** Raya en (s, a): 0 ninguna, 1 la amarilla del eje, 2 blanca. La del arcén sigue al embudo; el segundo carril de cada lado solo se pinta donde cabe. */
    private int paint(int s, int a) {
        int b = Math.abs(a);
        if (Noise.fbm(seed ^ 20, s * .09, a * .16) >= .6 || Rand.at(seed ^ 9, s, a) <= .2) return 0; // gastada
        if (a == 0) return 1;
        return on(b, s, Gate::lane) || (b == 3 || b == 6 && lane(s) >= 8) && Math.floorMod(s, 9) < 4 ? 2 : 0;
    }

    /** Lo que ha crecido o ha traído el viento. */
    private void litter(int s, int a, int f, double moss, boolean sand, Pen p) {
        double r = Rand.at(seed ^ 30, s, a);
        if (dry) {
            if (sand && r < .8) { p.set(f - 1, "sand"); p.set(f - 2, "sandstone"); if (r < .03) p.set(f, "dead_bush"); }
            return;
        }
        if (moss > .74) { p.set(f - 1, r < .75 ? "moss_block" : "grass_block"); if (r > .82) p.set(f, r > .97 ? "fern" : "short_grass"); else if (r < .2) p.set(f, "moss_carpet"); else if (r > .8) p.set(f, "azalea"); }
        else if (moss > .67 && r < .4) p.set(f, "moss_carpet");
        else if (r < .008) p.set(f, B.s("oak_leaves[persistent=true]"));
    }

    private void vines(int s, int a, int f, Pen p) {
        if (dry || Noise.fbm(seed ^ 23, s * .08, a) < .54) return;
        int n = 2 + (int) (Rand.at(seed ^ 24, s, a) * 9);
        BlockState v = B.s(s % 11 == 0 ? "air" : a > 0 ? "vine[west=true]" : "vine[east=true]");
        for (int k = 0; k < n; k++) if (p.air(f - 1 - k)) p.set(f - 1 - k, v); else break;
    }

    /** Cables principales y tirantes. */
    private boolean cable(int s, int a, Pen p) {
        int b = Math.abs(a), f = a < 0 ? 0 : 1;
        if (b != 10 && b != 11) return false;
        double y = cable[f][s];
        if (Double.isNaN(y)) return false;
        double l = s > 0 ? cable[f][s - 1] : Double.NaN, n = s < END ? cable[f][s + 1] : Double.NaN;
        int c = (int) Math.round(y), lo = c, hi = c;
        for (double o : new double[]{l, n}) if (!Double.isNaN(o)) { lo = Math.min(lo, (int) Math.round((y + o) / 2)); hi = Math.max(hi, (int) Math.round((y + o) / 2)); }
        for (int k = lo - 1; k <= hi; k++) p.set(k, red(seed ^ 1, a / 4, k / 2, s / 2));
        if (b != 10 || s % 6 != 0) return true;
        double h = road[s];
        boolean loose = Double.isNaN(h) || h + a * roll[s] > y;
        double r = Rand.at(seed ^ 12, s, a);
        if (!whole && r < .25 || whole && r < .03) return true;
        int end = loose ? lo - 4 - (int) (r * 22) : (int) Math.ceil(h) + (int) Math.round(a * roll[s]) + 1;
        if (!whole && !loose && r > .72) end = Math.max(end, lo - 3 - (int) ((r - .72) * 60)); // cortado
        for (int k = lo - 2; k >= end && k > p.top(); k--) p.set(k, RAIL);
        return true;
    }

    private boolean tower(int k, int s, int a, Pen p) {
        Vox v = tower[k];
        int ds = s - (k == 0 ? T1 : T2);
        if (Math.abs(ds) > 9 + Math.abs(lean[k]) * v.sy + 2 || Math.abs(a) > 20 + Math.abs(side[k]) * v.sy + 2) { return snap[k] < 999 && fallen(k, s, a, p); }
        boolean any = false;
        for (int y = 0; y < v.sy; y++) {
            int o = ds - (int) Math.round(lean[k] * y), c = a - (int) Math.round(side[k] * y);
            BlockState b = v.get(GateTower.X + c, y, GateTower.Z + o);
            if (b == null) continue;
            if (y > snap[k] + (Noise.n2(seed ^ 50, c * .35, o * .35) - .5) * 9) continue;
            p.set(q.base[k] - 1 + y, b, v.tagAt(GateTower.X + c, y, GateTower.Z + o));
            any = true;
        }
        return any | (snap[k] < 999 && fallen(k, s, a, p));
    }

    /** Lo alto de la torre partida, tumbado a lo largo junto a su pilar. */
    private boolean fallen(int k, int s, int a, Pen p) {
        Vox v = tower[k];
        int g = k == 0 ? 1 : -1, j = snap[k] + 6 + g * (s - (k == 0 ? T1 : T2)) - 18, c = a - 34;
        if (j < snap[k] + 6 || j >= v.sy || Math.abs(c) > 20) return false;
        int t = Math.max(p.top(), q.bed) - 3;
        boolean any = false;
        for (int o = 0; o < v.sz; o++) {
            BlockState b = v.get(GateTower.X + c, j, o);
            if (b == null || b.isAir()) continue;
            p.set(t + o - 5 + (j - snap[k]) / 9, b.is(net.minecraft.world.level.block.Blocks.LADDER) ? B.AIR : b); any = true;
        }
        return any;
    }

    /** Barco varado, tumbado de costado y con la arena por media borda. */
    private boolean ship(int s, int a, Pen p) {
        int x = a + ship.sx / 2 - 6, z = s - shipS + ship.sz / 2;
        double far = Math.hypot(Math.max(0, Math.max(-x, x - ship.sx + 1)), Math.max(0, Math.max(-z, z - ship.sz + 1)));
        if (far < 18) { // duna que lo va tapando, más alta por un costado
            int n = (int) ((z < ship.sz / 2 ? 12 : 7) * Math.pow(1 - far / 18, 1.3) * Math.min(1, Noise.fbm(seed ^ 61, s * .05, a * .05) * 1.7));
            for (int y = p.top() + 1, m = y + n; y < m; y++) p.set(y, y < m - 3 ? "sandstone" : "sand");
        }
        if (x < 0 || x >= ship.sx || z < -12 || z >= ship.sz + 12) return false;
        double pitch = .05, list = .3;
        boolean any = false;
        int t = p.top(), up = -1;
        for (int y = 0; y < ship.sy; y++) {
            int o = z + (int) Math.round((y - 6) * list * .9);
            BlockState b = ship.get(x, y, o);
            if (b == null || b.liquid()) continue;
            int h = shipY + y + (int) Math.round((o - ship.sz / 2.) * list + (x - ship.sx / 2.) * pitch);
            if (b.isAir() && p.air(h)) continue;
            p.set(h, b, ship.tagAt(x, y, o)); any = true;
            if (up < 0 && !b.isAir()) up = h;
        }
        double drift = (Noise.fbm(seed ^ 60, s * .07, a * .07) - .3) * 22;
        if (up > t && up < t + drift) for (int y = t + 1; y < up; y++) p.set(y, y == t + 1 ? "sandstone" : "sand");
        return any;
    }

    private boolean fort(int u, int v, Pen p) {
        if (fort == null) return false;
        int x = u - (C - 44), z = v - (A2 + 5), t = p.top();
        double out = Math.hypot(Math.max(0, Math.max(-x, x - fort.sx + 1)), Math.max(0, Math.max(-z, z - fort.sz + 1))), d = Math.ceil(out);
        if (d > 14 || u < 0) return false;
        boolean any = false;
        if (d <= 2) {
            if (t > q.fort - 1) p.level(q.fort - 1);
            for (int y = Math.min(t, q.fort - 1); y < q.fort; y++) p.set(y, y == q.fort - 1 ? WALK.at(seed, u, 1, v) : STAINED.at(seed, u, y, v));
            if (d == 2 && t < q.fort - 2) p.set(q.fort, "stone_brick_wall");
            any = true;
        } else {
            int y = slope(q.fort - 1, out - 2, u, v);
            if (t > y) { p.level(y); return true; }
        }
        if (d > 0) return any;
        for (int y = 0; y < fort.sy; y++) { BlockState b = fort.get(x, y, z); if (b != null && !(b.isAir() && p.air(q.fort - 1 + y))) p.set(q.fort - 1 + y, b, fort.tagAt(x, y, z)); }
        return true;
    }

    /* ---------- para las pruebas ---------- */

    /** El puente entero sobre una ría inventada; el estado sale de la semilla: 0 entero, 1 derrumbado, 2 derrumbado en seco. */
    public static Vox make(long seed, Theme th) {
        int n = (int) Math.floorMod(seed, 3), sea = 40, low = 6;
        IntBinaryOperator g = (u, v) -> {
            double d = v < 290 ? v : 580 - v, k = (Math.max(0, Math.min(1, (d - 60) / 90.)));
            return (int) Math.round(sea + 7 - (n == 2 ? 10 : 34) * k * k * (3 - 2 * k) + Noise.fbm(seed, u * .03, v * .03) * 5);
        };
        int e0 = g.applyAsInt(C, 0) + 1, e1 = g.applyAsInt(C + 29, D - 4) + 1, deck = Math.max(sea + 31, Math.max(e0, e1) + 4);
        int[] base = new int[2];
        for (int k = 0; k < 2; k++) { int t = Math.max(sea + 2, g.applyAsInt(C, k == 0 ? T1 : T2) + 1); base[k] = deck - (deck - t) / 8 * 8; }
        Gate q = new Gate(new Strait.Shape(seed, n == 2 ? 0 : sea, e0, e1, deck, base, sea + 3, g.applyAsInt(C, 273), State.values()[n], (int) Math.floorMod(seed / 3, 2)), g);
        Vox v = new Vox(W + 16, deck + TALL + 12 - low, D, sea - low);
        for (int z = 0; z < D; z++) for (int x = 0; x < v.sx; x++) {
            int fx = x, fz = z;
            int[] top = {g.applyAsInt(x, z)};
            for (int y = 0; y < v.sy; y++) v.set(x, y, z, y + low > top[0] ? y + low < sea && n != 2 ? B.s("water") : B.AIR : B.s(n == 2 ? "sand" : y + low == top[0] && top[0] >= sea ? "grass_block" : "stone"));
            q.column(x, z, new Pen() {
                @Override public int top() { return top[0]; }
                @Override public void set(int y, BlockState s, CompoundTag t) { v.set(fx, y - low, fz, s); if (t != null) v.tag(fx, y - low, fz, t); }
                @Override public boolean air(int y) { BlockState s = v.get(fx, y - low, fz); return s == null || s.isAir(); }
                @Override public void level(int y) { for (int k = Math.min(y, top[0]); k <= Math.max(y, top[0]); k++) set(k, k > y ? B.AIR : B.s(k == y ? n == 2 ? "sand" : "grass_block" : "dirt")); top[0] = y; }
            });
        }
        Finish.connect(v);
        return v;
    }
}
