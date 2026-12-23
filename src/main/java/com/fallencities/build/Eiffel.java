package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.plan.Big;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Torre de hierro sobre un recinto de 100 x 100. Cuatro patas inclinadas con una escalera de tres de ancho cada una, plataformas a 40 y
 * 78, y desde ahí un fuste con escalera de caracol hasta la tercera y el mirador. Se dibuja por rebanadas: todas ejecutan el mismo dibujo
 * y cada volumen se queda con lo suyo, así que nada puede depender del azar de una sola pieza salvo el desgaste.
 */
public final class Eiffel {
    /** Mitad del lado y alturas de las dos primeras plataformas. */
    private static final int M = 50, P1 = 40, P2 = 78;
    private static final B.Mix IRON = B.mix("brown_terracotta*8,waxed_exposed_copper*2,waxed_exposed_cut_copper*2,terracotta"), DECK = B.mix("waxed_exposed_cut_copper*6,brown_terracotta*2,spruce_planks,waxed_weathered_cut_copper");
    private static final String STEP = "waxed_exposed_cut_copper_stairs", GRATE = "waxed_exposed_copper_grate|iron_bars", RAIL = "createdeco:industrial_iron_bars|iron_bars";
    private static final Direction[] DIR = {Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.NORTH};

    /** Losa pisable de la escalera: celda, capa y hacia dónde sube (-1 = rellano). */
    private record Tread(int x, int z, int y, int dir) {}

    /** Escalera entera ya calculada: lo que se pisa, lo que se vacía encima y las barandillas. */
    private record Climb(List<Tread> treads, Set<Long> air, List<int[]> rails) {}

    private static Climb legs;
    private static final Map<Integer, Climb> SHAFT = new java.util.concurrent.ConcurrentHashMap<>();

    /** max = capas que quedan hasta el techo del mundo. Con poco sitio, el fuste sale más corto. */
    public static List<Big.Piece> pieces(int max) {
        int k = Math.max(2, Math.min(14, (max - 100) / 6)), p3 = P2 + 6 * k, top = Math.min(p3 + 50, max);
        List<Big.Piece> l = new ArrayList<>();
        int[][] cut = {{-1, 20, 50}, {21, 38, 44}, {39, 54, 39}, {55, 76, 31}, {77, 94, 26}, {95, p3 - 3, 19}, {p3 - 2, top, 14}};
        for (int[] c : cut) if (c[1] >= c[0]) l.add(new Big.Piece(M - c[2], M - c[2], 2 * c[2], 2 * c[2], Math.max(0, c[0]), (r, decay, t) -> new Eiffel(r, c[2], c[0], c[1], p3, top).make(decay, t)));
        l.add(new Big.Piece(M - Catacombs.SIZE / 2, M - Catacombs.SIZE / 2, Catacombs.SIZE, Catacombs.SIZE, 0, Catacombs::make));
        return l;
    }

    private final Vox v;
    private final Rand r;
    private final Arch a;
    /** Esquina de esta rebanada; y0 = capa más baja. */
    private final int off, y0, y1, p3, top;

    private Eiffel(Rand r, int half, int y0, int y1, int p3, int top) {
        this.r = r; this.y0 = y0; this.y1 = y1; this.p3 = p3; this.top = top;
        off = M - half; v = new Vox(2 * half, y1 - y0 + 1, 2 * half, Math.max(0, -y0)); a = new Arch(v, r);
    }

    /* ---------- perfil ---------- */

    /** Media anchura por fuera a esa altura. */
    private double out(double y) {
        if (y <= P1) return 49.5 - 16.5 * y / P1;
        if (y <= P2) return 33 - 13 * (y - P1) / (P2 - P1);
        double t = Math.min(1, (y - P2) / (p3 - P2));
        return 8 + 12 * Math.pow(1 - t, 1.7);
    }

    /** Media anchura del hueco entre las patas. */
    private static double in(double y) { return y <= P1 ? 28 - 13 * y / P1 : y <= P2 ? 15 - 9 * (y - P1) / (P2 - P1) : Math.max(0, 6 - (y - P2) / 5); }

    /* ---------- dibujo en coordenadas centradas ---------- */

    private void set(int x, int y, int z, BlockState s) { v.set(x + M - off, y - y0, z + M - off, s); }

    private void set(int x, int y, int z, String s) { set(x, y, z, B.s(s)); }

    private void iron(int x, int y, int z) { set(x, y, z, IRON.at(77, x, y, z)); }

    private void box(int x0, int b, int z0, int x1, int t, int z1, String s) { v.fill(x0 + M - off, b - y0, z0 + M - off, x1 + M - off, t - y0, z1 + M - off, s); }

    private void box(int x0, int b, int z0, int x1, int t, int z1, B.Mix s) { v.fill(x0 + M - off, b - y0, z0 + M - off, x1 + M - off, t - y0, z1 + M - off, s, 77); }

    /** Los ayudantes de Rooms trabajan en el volumen: aquí se pasa de unas coordenadas a otras. */
    private int c(int x) { return x + M - off; }

    private int h(int y) { return y - y0; }

    private boolean here(int b, int t) { return b >= y0 && t <= y1; }

    private void loot(int x, int y, int z, String t) { if (here(y, y) && v.empty(c(x), h(y), c(z))) a.rooms.loot(c(x), h(y), c(z), t); }

    private void mob(int x, int y, int z, Mobs.Kind k) { if (here(y, y) && v.empty(c(x), h(y), c(z))) a.rooms.spawner(c(x), h(y), c(z), k); }

    private Vox make(double decay, Theme th) {
        a.rooms.wood = "spruce";
        lattice();
        arches();
        decks();
        climb(legs(), 4);
        climb(shaft(p3), 1);
        crown();
        if (y0 < 0) ground(th);
        rooms();
        Finish.last(v, r, decay, th, false, .25 + decay * .3, (.2 + decay * .45) * FCConfig.GREEN.get());
        clear();
        return v;
    }

    /** Las hojas y lianas no cierran nunca la subida. */
    private void clear() {
        for (int k = 0; k < 2; k++) {
            Climb q = k == 0 ? legs() : shaft(p3);
            for (int s = 0; s < (k == 0 ? 4 : 1); s++) for (long o : q.air) {
                int x = c(turn(x(o), s % 2)), y = h(y(o)), z = c(turn(z(o), s / 2));
                if (v.in(x, y, z) && v.a[v.i(x, y, z)] != 0 && !v.empty(x, y, z)) v.set(x, y, z, B.AIR);
            }
        }
    }

    /** Un punto del perímetro de un cuadrado de medio lado c (celda c por el lado positivo, -1 - c por el negativo). */
    private static int turn(int c, int s) { return s == 0 ? c : -1 - c; }

    private void lattice() {
        for (int y = Math.max(0, y0); y <= Math.min(y1, p3 - 1); y++) {
            int o = (int) Math.round(out(y)) - 1, i = (int) Math.round(in(y)), o2 = (int) Math.round(out(y + 1)) - 1, i2 = (int) Math.round(in(y + 1));
            boolean open = y > 0 && y < 6 || y > P1 && y < P1 + 6 || y > P2 && y < P2 + 6;
            if (y > P2) { // fuste: cuatro caras, con los montantes de cada pata hasta que se juntan
                int g = p3 - y < 12 ? 6 : 12, f = (y - P2) % g;
                for (int sx = 0; sx < 2; sx++) for (int sz = 0; sz < 2; sz++) for (int q = 0; q < 2; q++) for (int w = 0; w < 2; w++) iron(turn(o - q, sx), y, turn(o - w, sz));
                for (int s = 0; s < 4; s++) {
                    if (i > 1) for (int e = 0; e < 2; e++) face(s, turn(i, e), y, o);
                    if (open && y > P2) continue;
                    for (int e = 0; e < 2; e++) {
                        double w0 = i > 1 ? i : -o, w1 = o;
                        brace(s, e, y, o, w0, w1, f / (double) g, (f + 1) / (double) g);
                    }
                    if (f == 0) for (int u = -o - 1; u <= o; u++) if (i < 2 || Math.abs(u + .5) > i) face(s, u, y, o);
                }
                continue;
            }
            int g = y < P1 ? 10 : 9, f = y < P1 ? y % 10 : (y - P1) % 9;
            for (int sx = 0; sx < 2; sx++) for (int sz = 0; sz < 2; sz++) {
                for (int p : new int[]{i, o - 1}) for (int q : new int[]{i, o - 1}) for (int e = 0; e < 2; e++) for (int w = 0; w < 2; w++) iron(turn(p + e, sx), y, turn(q + w, sz));
                if (open) continue;
                double u0 = i + (o - i) * (double) f / g, u1 = i2 + (o2 - i2) * (f + 1.0) / g;
                for (int k : new int[]{i, o}) {
                    int lo = (int) Math.floor(Math.min(u0, u1)), hi = (int) Math.ceil(Math.max(u0, u1));
                    for (int u = lo; u <= hi; u++) for (int m : new int[]{u, i + o - u}) if (m >= i && m <= o) { grate(turn(m, sx), y, turn(k, sz)); grate(turn(k, sx), y, turn(m, sz)); }
                    if (f == 0 && y > 0) for (int u = i; u <= o; u++) { iron(turn(u, sx), y, turn(k, sz)); iron(turn(k, sx), y, turn(u, sz)); }
                }
            }
        }
    }

    private void grate(int x, int y, int z) { if (y >= y0 && y <= y1 && v.empty(c(x), h(y), c(z))) set(x, y, z, GRATE); }

    /** Pieza de una cara del fuste: s = lado, u = a lo largo. */
    private void face(int s, int u, int y, int o) { if (s < 2) iron(u, y, turn(o, s)); else iron(turn(o, s - 2), y, u); }

    private void brace(int s, int e, int y, int o, double w0, double w1, double f0, double f1) {
        double p = w0 + (w1 - w0) * f0, q = w0 + (w1 - w0) * f1;
        for (int u = (int) Math.floor(Math.min(p, q)); u <= Math.ceil(Math.max(p, q)); u++) for (int m : new int[]{u, (int) Math.round(w0 + w1) - u}) {
            if (m < -o - 1 || m > o) continue;
            int b = turn(m, e);
            if (s < 2) grate(b, y, turn(o, s)); else grate(turn(o, s - 2), y, b);
        }
    }

    /** Arcos entre las patas, con su celosía hasta la primera plataforma. */
    private void arches() {
        for (int y = Math.max(1, y0); y <= Math.min(y1, P1 - 1); y++) {
            int o = (int) Math.round(out(y)) - 1;
            for (int u = 0; u <= 28; u++) {
                double t = 6 + 29 * Math.sqrt(Math.max(0, 1 - (u / 28.5) * (u / 28.5)));
                if (u > in(y) + 1) continue;
                boolean rib = y >= t - (u > 22 ? 5 : 1.5) && y < t + 1.5, net = y > t + 1 && y > 29 && (y == P1 - 1 || (u + y) % 5 == 0 || Math.floorMod(u - y, 5) == 0);
                if (rib || net) for (int s = 0; s < 4; s++) for (int e = 0; e < 2; e++) { if (rib) { face(s, turn(u, e), y, o); face(s, turn(u, e), y, o - 1); } else if (s < 2) grate(turn(u, e), y, turn(o, s)); else grate(turn(o, s - 2), y, turn(u, e)); }
            }
        }
    }

    /** Las tres plataformas con su barandilla, y el friso de debajo. */
    private void decks() {
        int[][] at = {{P1, 37, 9}, {P2, 24, 0}, {p3, 12, 0}};
        for (int[] d : at) {
            int y = d[0], o = d[1] - 1, i = d[2];
            if (y + 2 < y0 || y - 2 > y1) continue;
            for (int x = -o - 1; x <= o; x++) for (int z = -o - 1; z <= o; z++) {
                int m = Math.max(x < 0 ? -1 - x : x, z < 0 ? -1 - z : z);
                if (m < i) continue;
                set(x, y, z, DECK.at(77, x, y, z));
                if (m == o || i > 0 && m == i) { if (!r.chance(.05)) set(x, y + 1, z, RAIL); iron(x, y - 1, z); if ((x + z & 3) == 0) iron(x, y - 2, z); }
                else if (m == o - 1) iron(x, y - 1, z);
            }
        }
    }

    /* ---------- escaleras ---------- */

    private static long key(int x, int y, int z) { return (long) (x + 512) << 40 | (long) (y + 512) << 20 | z + 512; }

    private static int x(long k) { return (int) (k >> 40) - 512; }

    private static int y(long k) { return (int) (k >> 20 & 0xFFFFF) - 512; }

    private static int z(long k) { return (int) (k & 0xFFFFF) - 512; }

    private static Climb pack(List<Tread> t) {
        Set<Long> air = new HashSet<>(), solid = new HashSet<>();
        for (Tread q : t) { for (int k = 1; k <= 4; k++) air.add(key(q.x, q.y + k, q.z)); solid.add(key(q.x, q.y, q.z)); solid.add(key(q.x, q.y - 1, q.z)); }
        air.removeAll(solid);
        List<int[]> rails = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (Tread q : t) if (q.y > 0) for (Direction d : DIR) {
            int x = q.x + d.getStepX(), z = q.z + d.getStepZ();
            boolean free = seen.add(key(x, q.y, z));
            for (int k = -2; k <= 4 && free; k++) free = !solid.contains(key(x, q.y + k, z)) && !air.contains(key(x, q.y + k, z));
            if (free) rails.add(new int[]{x, q.y, z});
        }
        return new Climb(t, air, rails);
    }

    /** La de una pata, en el cuadrante positivo: la busca una vez y vale para las cuatro. */
    private static synchronized Climb legs() {
        if (legs != null) return legs;
        List<Tread> t = new ArrayList<>();
        land(t, 38, 38, 0);
        if (!seek(t, new HashMap<>(), 38, 38, 0, -1, new int[1])) throw new IllegalStateException("la escalera de la torre no cabe en la pata");
        return legs = pack(t);
    }

    private static void land(List<Tread> t, int x, int z, int y) { for (int p = -1; p < 2; p++) for (int q = -1; q < 2; q++) t.add(new Tread(x + p, z + q, y, -1)); }

    /** Tramos rectos de tres de ancho con giros en ángulo recto, siempre dentro de la pata, que pasan justo por las dos plataformas. */
    private static boolean seek(List<Tread> t, Map<Long, List<Integer>> used, int x, int z, int y, int dir, int[] n) {
        if (y == P2) return true;
        if (n[0]++ > 200000) return false;
        int goal = y < P1 ? P1 : P2;
        record Go(int d, int n, double s) {}
        List<Go> l = new ArrayList<>();
        for (int d = 0; d < 4; d++) {
            if (dir >= 0 && (d == dir || d == (dir + 2) % 4)) continue;
            for (int k = 4; k <= 8; k++) {
                int left = goal - y - k;
                if (left < 0 || left > 0 && left < 4) continue;
                int nx = x + DIR[d].getStepX() * (k + 3), nz = z + DIR[d].getStepZ() * (k + 3);
                double m = (in(y + k) + (y + k <= P1 ? 49.5 - 16.5 * (y + k) / P1 : 33 - 13. * (y + k - P1) / (P2 - P1))) / 2;
                l.add(new Go(d, k, Math.abs(nx + .5 - m) + Math.abs(nz + .5 - m) - k * .4));
            }
        }
        l.sort(java.util.Comparator.comparingDouble(Go::s));
        for (Go g : l) {
            List<Tread> add = new ArrayList<>();
            int dx = DIR[g.d].getStepX(), dz = DIR[g.d].getStepZ();
            for (int k = 1; k <= g.n; k++) for (int w = -1; w < 2; w++) add.add(new Tread(x + dx * (k + 1) + dz * w, z + dz * (k + 1) + dx * w, y + k, g.d));
            land(add, x + dx * (g.n + 3), z + dz * (g.n + 3), y + g.n);
            boolean ok = true;
            for (Tread q : add) {
                double o = q.y + 3 <= P1 ? 49.5 - 16.5 * (q.y + 3) / P1 : 33 - 13. * (Math.min(P2, q.y + 3) - P1) / (P2 - P1);
                int hi = (int) Math.round(o) - 2, lo = (int) Math.round(in(q.y));
                if (q.x < lo || q.z < lo || q.x > hi || q.z > hi) { ok = false; break; }
                for (int e : used.getOrDefault(key(q.x, 0, q.z), List.of())) if (Math.abs(e - q.y) < 6) { ok = false; break; }
                if (!ok) break;
            }
            if (!ok) continue;
            int size = t.size();
            t.addAll(add);
            // el rellano del que se sale se da por ocupado a partir de ahora
            for (Tread q : add) used.computeIfAbsent(key(q.x, 0, q.z), k -> new ArrayList<>()).add(q.y);
            if (seek(t, used, x + dx * (g.n + 3), z + dz * (g.n + 3), y + g.n, g.d, n)) return true;
            for (Tread q : add) used.get(key(q.x, 0, q.z)).remove((Integer) q.y);
            while (t.size() > size) t.remove(t.size() - 1);
        }
        return false;
    }

    /** Caracol cuadrado del fuste, de 12 de lado: tramos de seis, del suelo de la segunda plataforma al mirador. */
    private static Climb shaft(int p3) {
        return SHAFT.computeIfAbsent(p3, k -> {
            List<Tread> t = new ArrayList<>();
            int x = -5, z = -5, d = 0;
            land(t, x, z, P2);
            for (int y = P2; y < p3 + 6; y += 6, d = (d + 1) % 4) {
                int dx = DIR[d].getStepX(), dz = DIR[d].getStepZ();
                for (int q = 1; q <= 6; q++) for (int w = -1; w < 2; w++) t.add(new Tread(x + dx * (q + 1) + dz * w, z + dz * (q + 1) + dx * w, y + q, d));
                x += dx * 9; z += dz * 9;
                land(t, x, z, y + 6);
            }
            return pack(t);
        });
    }

    private void climb(Climb q, int sides) {
        for (int s = 0; s < sides; s++) {
            int sx = s % 2, sz = s / 2;
            for (long o : q.air) if (y(o) >= y0 && y(o) <= y1) set(turn(x(o), sx), y(o), turn(z(o), sz), B.AIR);
            for (Tread t : q.treads) {
                if (t.y < y0 || t.y - 1 > y1) continue;
                Direction d = t.dir < 0 ? null : DIR[t.dir];
                if (d != null && (d.getAxis() == Direction.Axis.X ? sx : sz) == 1) d = d.getOpposite();
                int x = turn(t.x, sx), z = turn(t.z, sz);
                if (d == null) { if (t.y > 0) set(x, t.y, z, DECK.at(77, x, t.y, z)); }
                else { set(x, t.y, z, B.f(STEP, d)); set(x, t.y - 1, z, t.y == 1 ? "stone_bricks" : GRATE); }
            }
            for (int[] o : q.rails) {
                int x = turn(o[0], sx), z = turn(o[2], sz);
                if (o[1] < y0 || o[1] > y1) continue;
                boolean deck = o[1] == P1 || o[1] == P2 || o[1] == p3 || o[1] == p3 + 6;
                if (deck) continue;
                if (v.empty(c(x), h(o[1]), c(z))) set(x, o[1], z, GRATE);
                if (o[1] + 1 <= y1 && v.empty(c(x), h(o[1] + 1), c(z)) && !r.chance(.07)) set(x, o[1] + 1, z, RAIL);
            }
            // bordes de los huecos que la escalera abre en las plataformas
            for (int p : new int[]{P1, P2, p3, p3 + 6}) for (long o : q.air) if (y(o) == p && p + 1 >= y0 && p + 1 <= y1) for (Direction d : DIR) {
                int x = x(o) + d.getStepX(), z = z(o) + d.getStepZ();
                boolean step = q.air.contains(key(x, p, z));
                for (Tread t : q.treads) step |= t.x == x && t.z == z && t.y == p;
                if (!step && v.empty(c(turn(x, sx)), h(p + 1), c(turn(z, sz))) && !v.empty(c(turn(x, sx)), h(p), c(turn(z, sz)))) set(turn(x, sx), p + 1, turn(z, sz), RAIL);
            }
        }
    }

    /* ---------- lo que hay en cada altura ---------- */

    /** Pabellón entre dos patas de una plataforma: su frente da hacia dentro. Se construye aparte y se gira. */
    private void pavilion(int y, int side, int w, int d, int near, String type, String color) {
        if (!here(y, y + 6)) return;
        Vox u = new Vox(w, 7, d, 0);
        Rooms m = new Rooms(u, r);
        m.wood = "spruce";
        u.fill(0, 0, 0, w - 1, 0, d - 1, DECK, 77);
        u.fill(0, 1, 0, w - 1, 5, d - 1, B.AIR);
        u.walls(0, 1, 0, w - 1, 5, d - 1, B.mix("spruce_planks*4,stripped_spruce_log,brown_terracotta"), 77);
        u.fill(0, 6, 0, w - 1, 6, d - 1, B.mix("waxed_weathered_cut_copper*5,waxed_exposed_cut_copper*2,spruce_planks"), 77);
        for (int x = 1; x < w - 1; x++) if (x % 4 != 0) { u.fill(x, 2, 0, x, 3, 0, "light_gray_stained_glass"); u.fill(x, 2, d - 1, x, 4, d - 1, "light_gray_stained_glass"); }
        u.fill(1, 5, 0, w - 2, 5, 0, color);
        int g = w / 2;
        u.fill(g - 1, 1, 0, g, 3, 0, B.AIR); u.fill(0, 1, d / 2, 0, 3, d / 2, B.AIR); u.fill(w - 1, 1, d / 2, w - 1, 3, d / 2, B.AIR);
        m.keepOpen(g - 1, 0); m.keepOpen(g, 0); m.keepOpen(0, d / 2); m.keepOpen(w - 1, d / 2);
        m.furnish(type, 1, 1, w - 2, d - 2, 1, 5);
        if (type.equals("lobby")) { m.loot(1, 1, 1, "survivor"); m.loot(w - 2, 1, d - 2, "guns"); m.bed(1, 1, d - 2, Direction.WEST); m.bed(w - 3, 1, 2, Direction.EAST); }
        m.spawner(2, 1, d - 3, Mobs.Kind.WALKERS);
        // el frente (norte) mira al centro de la torre
        Direction f = side == 0 ? Direction.SOUTH : side == 1 ? Direction.WEST : side == 2 ? Direction.NORTH : Direction.EAST;
        Vox o = u.facing(f);
        int x = side == 1 ? near : side == 3 ? -near - d : -w / 2, z = side == 0 ? -near - d : side == 2 ? near : -w / 2;
        v.paste(o, c(x), h(y), c(z));
    }

    private void rooms() {
        pavilion(P1, 0, 26, 17, 15, "restaurant", "red_wool");
        pavilion(P1, 1, 26, 17, 15, "bookshop", "blue_wool");
        pavilion(P1, 2, 26, 17, 15, "library", "yellow_wool");
        pavilion(P1, 3, 26, 17, 15, "lobby", "green_wool");
        pavilion(P2, 0, 12, 10, 11, "diner", "red_wool");
        pavilion(P2, 1, 12, 10, 11, "gunshop", "gray_wool");
        pavilion(P2, 2, 12, 10, 11, "shop_electronics", "yellow_wool");
        pavilion(P2, 3, 12, 10, 11, "ward", "white_wool");
        // catalejos y bancos junto a la barandilla
        for (int[] q : new int[][]{{P1, 35}, {P2, 22}}) if (here(q[0] + 1, q[0] + 2)) for (int s = 0; s < 4; s++) for (int u = -24; u <= 24; u += 8) {
            int x = s < 2 ? u : turn(q[1], s - 2), z = s < 2 ? turn(q[1], s) : u;
            if (Math.abs(u) > q[1] || !v.empty(c(x), h(q[0] + 1), c(z)) || v.empty(c(x), h(q[0]), c(z))) continue;
            if (u % 16 == 0) { set(x, q[0] + 1, z, "andesite_wall"); set(x, q[0] + 2, z, B.f("lightning_rod", s == 0 ? Direction.SOUTH : s == 1 ? Direction.NORTH : s == 2 ? Direction.EAST : Direction.WEST)); }
            else if (r.chance(.3)) loot(x, q[0] + 1, z, r.pick("trash", "food", "survivor", "camp"));
            else set(x, q[0] + 1, z, B.f("another_furniture:spruce_bench|spruce_stairs", Direction.SOUTH));
        }
        for (int s = 0; s < 4; s++) { loot(turn(31, s % 2), P1 + 1, turn(31, s / 2), s == 0 ? "police" : "lookout"); loot(turn(20, s % 2), P2 + 1, turn(20, s / 2), s == 3 ? "military" : "lookout"); mob(turn(12, s % 2), P1 + 1, turn(12, s / 2), Mobs.Kind.WALKERS); }
        mob(9, P2 + 1, 9, Mobs.Kind.SPECIAL); mob(-10, P2 + 1, -10, Mobs.Kind.WALKERS);
    }

    /** Ascensor parado, tercera plataforma cerrada, mirador abierto y antena. */
    private void crown() {
        // hueco del ascensor, dentro del caracol, con la cabina a media altura
        for (int y = Math.max(P2 + 1, y0); y <= Math.min(y1, p3 + 5); y++) for (int x = -3; x <= 2; x++) for (int z = -3; z <= 2; z++) {
            boolean ex = x == -3 || x == 2, ez = z == -3 || z == 2;
            if (ex && ez || (ex || ez) && y % 6 == 0) iron(x, y, z); else if (ex || ez) set(x, y, z, RAIL);
        }
        int car = P2 + (p3 - P2) / 2;
        box(-2, car, -2, 1, car + 4, 1, "yellow_terracotta"); box(-1, car + 1, -1, 0, car + 3, 0, "air");
        int y = p3;
        if (y + 6 < y0) return;
        box(-10, y + 6, -10, 9, y + 6, 9, DECK);
        for (int u = -10; u <= 9; u++) for (int s = 0; s < 4; s++) {
            int x = s < 2 ? u : turn(9, s - 2), z = s < 2 ? turn(9, s) : u;
            boolean post = u % 5 == 0 || u == 9, door = Math.abs(u + .5) < 2;
            if (door) { box(x, y + 1, z, x, y + 3, z, "air"); box(x, y + 4, z, x, y + 5, z, "brown_terracotta"); }
            else { box(x, y + 1, z, x, y + 5, z, post ? "brown_terracotta" : "spruce_planks"); if (!post) box(x, y + 2, z, x, y + 4, z, r.chance(.6) ? "light_gray_stained_glass" : "air"); }
            if (!r.chance(.04)) set(x, y + 7, z, RAIL);
        }
        // la barandilla y los huecos se rehacen aquí: la escalera va después de las plataformas pero antes del mirador
        climb(shaft(p3), 1);
        int[][] at = {{-9, -9}, {8, -9}, {-9, 8}, {8, 8}};
        String[] low = {"lab", "office", "survivor", "electronics"}, high = {"bunker_vault", "military", "guns", "lookout"};
        for (int k = 0; k < 4; k++) { loot(at[k][0], y + 1, at[k][1], low[k]); loot(at[k][0], y + 7, at[k][1], high[k]); }
        loot(-9, y + 1, 5, "medicine"); loot(8, y + 1, -5, "food"); loot(-9, y + 7, -3, "bunker_armory"); loot(8, y + 7, 3, "bunker_vault");
        if (here(y + 1, y + 6)) { a.rooms.bed(c(8), h(y + 1), c(4), Direction.EAST); a.rooms.bed(c(-9), h(y + 1), c(-5), Direction.WEST); set(-8, y + 1, 0, "crafting_table"); set(7, y + 1, 7, "campfire[lit=false]"); }
        mob(-8, y + 1, 7, Mobs.Kind.SPECIAL);
        // cúpula y antena
        for (int q = 0; q < 6; q++) { int w = q < 3 ? 2 : q == 5 ? 0 : 1; box(-1 - w, y + 7 + q, -1 - w, w, y + 7 + q, w, q == 2 ? B.mix("yellow_stained_glass") : IRON); }
        box(-1, y + 9, -1, 0, y + 9, 0, "sea_lantern");
        for (int q = y + 13; q <= top; q++) {
            double t = (q - y - 13.0) / Math.max(1, top - y - 13);
            if (t < .55) for (int x = -1; x <= 0; x++) for (int z = -1; z <= 0; z++) { if ((q + x + z) % 4 != 0) iron(x, q, z); else set(x, q, z, RAIL); }
            else set(-1, q, -1, t > .97 ? "lightning_rod" : q % 7 == 0 ? "red_concrete" : "andesite_wall");
            if (t < .5 && q % 6 == 0) for (Direction d : DIR) set(d.getStepX() * 2 - (d.getStepX() > 0 ? 1 : 0), q, d.getStepZ() * 2 - (d.getStepZ() > 0 ? 1 : 0), "createdeco:industrial_iron_hull|iron_block");
        }
    }

    /** Pie de la torre: basas de piedra, taquillas, un control militar abandonado y restos. */
    private void ground(Theme th) {
        int i = 28, o = 48;
        for (int s = 0; s < 4; s++) for (int p : new int[]{i, o - 1}) for (int q : new int[]{i, o - 1}) {
            for (int x = p - 1; x <= p + 2; x++) for (int z = q - 1; z <= q + 2; z++) if (x < M && z < M) { int X = turn(x, s % 2), Z = turn(z, s / 2); box(X, -1, Z, X, 4, Z, B.mix("stone_bricks*6,cracked_stone_bricks*2,mossy_stone_bricks*2,andesite")); }
        }
        for (int s = 0; s < 4; s++) { // taquillas de cada pata
            int x = turn(26, s % 2), z = turn(38, s / 2), x0 = Math.min(x, turn(23, s % 2)), z0 = Math.min(z, turn(34, s / 2));
            box(x0, 1, z0, x0 + 3, 4, z0 + 4, "spruce_planks"); box(x0 + 1, 1, z0 + 1, x0 + 2, 3, z0 + 3, "air"); box(x0 + 1, 2, z0, x0 + 2, 3, z0, "iron_bars"); box(x0 + 1, 1, z0 + 4, x0 + 1, 2, z0 + 4, "air"); box(x0 - 1, 5, z0 - 1, x0 + 4, 5, z0 + 5, "waxed_weathered_cut_copper");
            loot(x0 + 2, 1, z0 + 1, s % 2 == 0 ? "bank" : "office");
        }
        for (int k = -12; k <= 12; k++) { if (Math.abs(k) < 3) continue; set(k, 1, 44, k % 3 == 0 ? "sandstone" : "smooth_stone"); if (r.chance(.6)) set(k, 2, 44, "iron_bars"); set(k, 1, -45, k % 3 == 0 ? "sandstone" : "smooth_stone"); }
        Wrecks.parkAt(v, r, Wrecks.tank(r), c(-20), h(0), c(-6), Direction.EAST);
        Wrecks.parkAt(v, r, Wrecks.truck(r, 1), c(14), h(0), c(8), Direction.SOUTH);
        for (int k = 0; k < 14; k++) { int x = r.i(-24, 24), z = r.i(-24, 24); if (Math.abs(x) < 8 && Math.abs(z) > 14 || !v.empty(c(x), h(1), c(z))) continue; if (k < 4) loot(x, 1, z, r.pick("military", "camp", "medicine", "guns")); else set(x, 1, z, r.pick("sandstone", "createdeco:green_shipping_container|smooth_stone", "cobblestone", "campfire[lit=false]", "waxed_exposed_copper")); }
        mob(4, 1, 5, Mobs.Kind.WALKERS); mob(-8, 1, 9, Mobs.Kind.WALKERS);
    }
}
