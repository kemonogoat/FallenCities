package com.fallencities.build;

import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Plataforma petrolífera de 176x176. La capa G es la superficie del mar. De abajo arriba: embarcadero (+2), cubierta de pozos (+18), cubierta de máquinas (+30),
 * cubierta principal (+42) con los alojamientos de siete plantas, el control, la torre de perforación, el proceso, dos grúas y el puente del quemador; el helipuerto, a +88.
 * Todas las cubiertas se unen con torres de escaleras ({@link Works#tower}); en la pata sureste se baja hasta la sala de lastre, bajo el agua.
 */
public final class OilRig {
    public static final int S = 176, G = 10;
    private static final int QUAY = G + 2, A = G + 18, D = G + 30, C = G + 42, DRILL = C + 8, X0 = 28, X1 = 147, Z0 = 30, Z1 = 149, CX = 88, CZ = 92;
    /** Esquinas de las patas, de LEG de lado, de los pilotes del embarcadero y de los tubos de los pozos: siguen hasta el fondo del mar. */
    public static final int[][] LEGS = {{36, 38}, {128, 38}, {36, 130}, {128, 130}}, PILES = {{9, 77}, {9, 101}, {21, 77}, {21, 101}, {9, 89}}, WELLS = {{CX, CZ}, {80, 84}, {96, 84}, {80, 100}, {96, 100}};
    public static final int LEG = 12;
    public static final String LEG_MIX = "yellow_concrete*5,yellow_terracotta*3,orange_terracotta", RUST = "exposed_cut_copper*2,brown_terracotta*2,orange_terracotta", WELL_MIX = "polished_deepslate*3,deepslate_tiles";
    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    private static final String DECK = "smooth_stone*7,polished_andesite*2,andesite", WHITE = "white_concrete*6,light_gray_concrete,smooth_quartz*2", PIPE = "waxed_weathered_cut_copper*4,waxed_exposed_cut_copper*2,waxed_oxidized_cut_copper",
            IRON = "create:industrial_iron_block|iron_block", LADDER = "create:andesite_ladder[facing=%s]|ladder[facing=%s]", GLASS = "gray_stained_glass_pane", TANK = "white_concrete*4,light_gray_concrete*2,smooth_quartz";

    private final Vox v = new Vox(S, G + 132, S, G);
    private final Rand r;
    private final Rooms m;
    private final long s;
    private final B.Mix deck = B.mix(DECK), iron = B.mix(IRON), pipe = B.mix(PIPE), steel = B.mix(Works.STEEL + "*5,gray_concrete,light_gray_terracotta");
    /** Suelos que llevan barandilla: x0, z0, x1, z1, y. Se ponen al final, cuando ya está todo. */
    private final List<int[]> edges = new ArrayList<>();

    public static Vox make(long seed, Theme th) { return new OilRig(seed).build(); }

    private OilRig(long seed) { r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); m.mess = .8; }

    private Vox build() {
        frame();
        landing();
        wells();
        machines();
        block(32, 33, C, 7, HOMES, "orange_concrete*4,orange_terracotta");
        block(100, 33, C, 2, OFFICES, "cyan_terracotta*4,blue_terracotta");
        helipad();
        offices();
        derrick();
        racks();
        process();
        crane(34, 112, 14, 88, E, 24);
        crane(139, 62, 166, 38, W, 40);
        boats(X0 - 8, 1); boats(X1 + 4, -1);
        flare();
        ballast();
        // incendio en el proceso: un boquete hasta la cubierta de máquinas
        int fx = r.i(124, 128), fz = r.i(126, 132);
        Works.scorch(v, s ^ 5, fx, C + 1, fz, 22);
        Finish.blast(v, r, fx, C + 1, fz, 8);
        Finish.settle(v, r, 0);
        for (int[] q : edges) Works.edge(v, q[0], q[1], q[2], q[3], q[4]);
        // alrededor del boquete la explosión se llevó las barandillas
        for (int x = fx - 12; x <= fx + 12 && x < X1; x++) for (int z = fz - 12; z <= fz + 12 && z < Z1; z++) for (int y : new int[]{C + 1, C + 9, C + 17}) { BlockState q = v.get(x, y, z); if (q != null && x < 134 && z < 146 && B.key(q).endsWith("catwalk_railing")) v.set(x, y, z, B.AIR); }
        Finish.weather(v, r, .45);
        Finish.connect(v);
        return v;
    }

    /* ---------- piezas ---------- */

    private void edge(int x0, int z0, int x1, int z1, int floor) { edges.add(new int[]{x0, z0, x1, z1, floor + 1}); }

    /** Torre de escaleras con sus barandillas. */
    private void tower(int x, int z, int y, int rise, int n, Direction d, String post) {
        Works.tower(v, x, z, y, rise, n, d, Works.GRATE, post);
        Direction l = d.getClockWise();
        int len = Works.depth(rise) - 1, a = x + l.getStepX() * 4 + d.getStepX() * len, c = z + l.getStepZ() * 4 + d.getStepZ() * len, x0 = Math.min(x, a), x1 = Math.max(x, a), z0 = Math.min(z, c), z1 = Math.max(z, c);
        for (int k = 0; k < n; k++) { edge(x0, z0, x1, z1, y + k * rise + rise / 2); edge(x0 - 1, z0 - 1, x1 + 1, z1 + 1, y + k * rise + rise); }
    }

    private void walkway(int x0, int z0, int x1, int z1, int y) { Works.walkway(v, x0, z0, x1, z1, y, IRON); edge(x0, z0, x1, z1, y); }

    /** Como Works.line, pero cada bloque toca al anterior por una cara: así aguanta la pasada que quita lo que flota. */
    private void line(int x0, int y0, int z0, int x1, int y1, int z1, B.Mix q) {
        int n = Math.max(Math.abs(x1 - x0), Math.max(Math.abs(y1 - y0), Math.abs(z1 - z0))), a = x0, b = y0, c = z0;
        v.set(a, b, c, q.at(s, a, b, c));
        for (int k = 1; k <= n; k++) {
            int x = (int) Math.round(x0 + (double) (x1 - x0) * k / n), y = (int) Math.round(y0 + (double) (y1 - y0) * k / n), z = (int) Math.round(z0 + (double) (z1 - z0) * k / n);
            if (x != a) v.set(a = x, b, c, q.at(s, a, b, c));
            if (z != c) v.set(a, b, c = z, q.at(s, a, b, c));
            if (y != b) v.set(a, b = y, c, q.at(s, a, b, c));
        }
    }

    private void ladder(int x, int y0, int y1, int z, Direction f) { v.fill(x, y0, z, x, y1, z, LADDER.replace("%s", f.getName())); }

    private void gate(int x, int y, int z, Direction f) { v.door(x, y, z, "createdeco:industrial_iron_door|spruce_door", f, r.chance(.6), false); m.keepOpen(x, z); }

    /** Vano de dos de ancho y tres de alto en una pared. */
    private void gap(int x, int y, int z, boolean along) { for (int k = 0; k < 2; k++) { int a = along ? x + k : x, c = along ? z : z + k; v.fill(a, y + 1, c, a, y + 3, c, B.AIR); m.keepOpen(a, c); } }

    /** Nave cerrada bajo una cubierta, con ventanas altas y luces en el techo. Los vanos los abre quien la usa. */
    private void hall(int x0, int z0, int x1, int z1, int y, int top) {
        v.walls(x0, y + 1, z0, x1, top, z1, steel, s);
        for (int x = x0 + 3; x < x1 - 2; x++) if ((x - x0) % 6 > 2) for (int z : new int[]{z0, z1}) v.fill(x, y + 6, z, x, y + 7, z, r.chance(.2) ? "air" : GLASS);
        for (int z = z0 + 3; z < z1 - 2; z++) if ((z - z0) % 6 > 2) for (int x : new int[]{x0, x1}) v.fill(x, y + 6, z, x, y + 7, z, r.chance(.2) ? "air" : GLASS);
        for (int x : new int[]{x0, x1}) for (int z : new int[]{z0, z1}) v.fill(x, y + 1, z, x, top, z, IRON);
        for (int x = x0 + 5; x < x1; x += 9) for (int z = z0 + 5; z < z1; z += 9) lampUnder(x, top, z);
    }

    private void lampUnder(int x, int y, int z) { if (v.empty(x, y, z) && !v.empty(x, y + 1, z)) v.set(x, y, z, "createdeco:yellow_industrial_iron_lamp[facing=down,lit=" + r.chance(.4) + "]|lantern[hanging=true]"); }

    /** Recipiente tumbado de radio q sobre dos cunas, con sus aros y, si up > 0, la tubería que sube desde el centro hasta esa altura. */
    private void vessel(int x, int y, int z, int len, int q, int up) {
        B.Mix t = B.mix(TANK);
        for (int k = 0; k < len; k++) for (int a = -q; a <= q; a++) for (int b = -q; b <= q; b++) {
            int lim = k == 0 || k == len - 1 ? (q - 1) * (q - 1) + 1 : q * q + 1, py = y + q + 2 + a;
            if (a * a + b * b <= lim) v.set(x + b, py, z + k, k % 6 == 3 ? B.s(IRON) : t.at(s, x + b, py, z + k));
        }
        for (int k : new int[]{3, len - 4}) for (int b = -q + 1; b < q; b++) for (int h = y + 1; h < y + q + 2; h++) if (v.empty(x + b, h, z + k)) v.set(x + b, h, z + k, IRON);
        if (up > 0) v.fill(x, y + 2 * q + 3, z + len / 2, x, up, z + len / 2, pipe, s);
    }

    /** Depósito o torre de pie, con franjas de color y tapa. */
    private void drum(int x, int z, int y, double q, int h, String band) {
        B.Mix t = B.mix(TANK), c = B.mix(band); int n = (int) Math.ceil(q);
        for (int a = -n; a <= n; a++) for (int b = -n; b <= n; b++) {
            double d = a * a + b * b;
            if (d > q * q) continue;
            boolean in = d < (q - 1.2) * (q - 1.2);
            for (int k = 1; k <= h; k++) v.set(x + a, y + k, z + b, in && k < h ? B.s("black_concrete") : k % 8 == 5 ? c.at(s, a, k, b) : t.at(s, x + a, y + k, z + b));
        }
    }

    /** Bomba con su motor: ocupa 9 de largo por 3 de ancho desde (x,z), hacia el este. */
    private void pump(int x, int y, int z) {
        v.fill(x, y + 1, z, x + 2, y + 3, z + 2, IRON); v.set(x + 1, y + 4, z + 1, "create:flywheel[axis=y]|iron_bars");
        v.set(x + 3, y + 1, z + 1, IRON); v.set(x + 3, y + 2, z + 1, "create:shaft[axis=x]|iron_bars");
        v.fill(x + 4, y + 1, z, x + 5, y + 1, z + 2, "gray_concrete"); v.fill(x + 4, y + 2, z + 1, x + 5, y + 2, z + 1, "create:mechanical_pump[facing=east]|iron_block");
        v.fill(x + 6, y + 2, z + 1, x + 8, y + 2, z + 1, pipe, s); v.fill(x + 8, y + 1, z + 1, x + 8, y + 1, z + 1, pipe, s); v.set(x + 6, y + 1, z + 1, "gray_concrete");
    }

    /** Grupo electrógeno de 4x9 con su escape hasta top. */
    private void generator(int x, int y, int z, int top) {
        v.fill(x, y + 1, z, x + 3, y + 1, z + 8, "gray_concrete"); v.fill(x, y + 2, z + 1, x + 3, y + 4, z + 6, B.mix("yellow_concrete*3,yellow_terracotta"), s);
        for (int o : new int[]{0, 3}) v.fill(x + o, y + 3, z + 2, x + o, y + 3, z + 5, IRON);
        v.fill(x + 1, y + 2, z + 7, x + 2, y + 3, z + 8, IRON); v.fill(x + 1, y + 5, z + 2, x + 2, y + 5, z + 5, IRON);
        v.fill(x + 1, y + 6, z + 3, x + 1, top, z + 3, "polished_basalt"); v.set(x + 2, y + 6, z + 5, "create:flywheel[axis=y]|iron_bars");
    }

    /** Cosas sueltas por el suelo; nunca sobre la rejilla de una escalera. */
    private void clutter(int x0, int z0, int x1, int z1, int y, int n) {
        for (int k = 0; k < n; k++) { int x = r.i(x0, x1), z = r.i(z0, z1); if (Works.room(v, x, y + 1, z)) v.set(x, y + 1, z, r.pick("barrel", "create:fluid_tank|cauldron", "red_concrete", "blue_concrete", "scaffolding", "create:cardboard_block|composter", "cobweb")); }
    }

    private boolean room(int x, int y, int z) { return v.empty(x, y, z) && v.empty(x, y + 1, z) && !v.empty(x, y - 1, z); }

    /** Un barril con botín en el primer hueco libre cerca del punto. y = suelo. */
    private void loot(int x, int y, int z, String t) { for (int k = 0; k < 30; k++) { int a = x + (k == 0 ? 0 : r.i(-2, 2)), c = z + (k == 0 ? 0 : r.i(-2, 2)); if (room(a, y + 1, c)) { m.loot(a, y + 1, c, t); return; } } }

    private void mob(int x, int y, int z, Mobs.Kind q) { for (int k = 0; k < 30; k++) { int a = x + (k == 0 ? 0 : r.i(-3, 3)), c = z + (k == 0 ? 0 : r.i(-3, 3)); if (room(a, y + 1, c)) { m.spawner(a, y + 1, c, q); return; } } }

    /* ---------- estructura ---------- */

    private void frame() {
        B.Mix leg = B.mix(LEG_MIX), rust = B.mix(RUST), beam = B.mix(IRON + "*3,polished_deepslate");
        for (int[] q : LEGS) {
            for (int y = 0; y < C; y++) v.fill(q[0], y, q[1], q[0] + LEG - 1, y, q[1] + LEG - 1, y < G + 5 ? rust : leg, s);
            for (int y : new int[]{G + 7, A - 2, D - 2}) v.fill(q[0] - 1, y, q[1] - 1, q[0] + LEG, y, q[1] + LEG, beam, s); // aros
        }
        // tubos entre patas, de 2x2: uno tumbado sobre las olas y un aspa hasta la primera cubierta
        for (int o = 0; o < 2; o++) for (int h = 0; h < 2; h++) {
            for (int k : new int[]{43, 135}) { v.fill(48, G + 4 + h, k + o, 127, G + 4 + h, k + o, leg, s); line(48, G + 6 + h, k + o, 127, A - 4 + h, k + o, leg); line(127, G + 6 + h, k + o, 48, A - 4 + h, k + o, leg); }
            for (int k : new int[]{41, 133}) { v.fill(k + o, G + 4 + h, 50, k + o, G + 4 + h, 129, leg, s); line(k + o, G + 6 + h, 50, k + o, A - 4 + h, 129, leg); line(k + o, G + 6 + h, 129, k + o, A - 4 + h, 50, leg); }
        }
        for (int y : new int[]{A, D, C}) {
            v.fill(X0, y, Z0, X1, y, Z1, deck, s);
            for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) {
                int e = Math.min(Math.min(x - X0, X1 - x), Math.min(z - Z0, Z1 - z));
                if (e == 0) v.set(x, y, z, "yellow_concrete"); else if (e == 1) v.set(x, y, z, "gray_concrete");
                if ((e == 0 || x % 12 == 5 || z % 12 == 7) && v.empty(x, y - 1, z)) v.set(x, y - 1, z, beam.at(s, x, y, z));
                if ((e == 0 || x == 41 || x == 134 || z == 43 || z == 136) && v.empty(x, y - 2, z)) { v.set(x, y - 2, z, beam.at(s, x, y, z)); v.set(x, y - 1, z, beam.at(s, x, y + 1, z)); }
            }
            edge(X0, Z0, X1, Z1, y);
        }
        // de la cubierta de pozos a la principal, por dos lados
        tower(36, 84, A, 12, 2, SO, IRON);
        tower(143, 84, A, 12, 2, SO, IRON);
    }

    /** Pilares entre dos cubiertas donde no estorban a nada, y luces. */
    private void pillars(int y, int top) {
        for (int x = 29; x <= 146; x += 13) for (int z = 31; z <= 148; z += 13) {
            boolean free = true;
            for (int h = y + 1; h < top - 2 && free; h++) free = v.empty(x, h, z);
            if (free) v.fill(x, y + 1, z, x, top - 1, z, IRON);
        }
        for (int x = 34; x < X1; x += 13) for (int z = 36; z < Z1; z += 13) if (r.chance(.8)) lampUnder(x, top - 1, z);
    }

    /** Embarcadero a ras del agua: defensas, escalas, la torre de escaleras hasta la cubierta de pozos y dos tirantes a las patas. */
    private void landing() {
        int y = QUAY; B.Mix leg = B.mix(LEG_MIX);
        for (int[] q : PILES) v.fill(q[0], 0, q[1], q[0] + 1, y - 1, q[1] + 1, leg, s);
        v.fill(8, y, 76, 27, y, 103, deck, s);
        for (int x = 8; x <= 27; x++) for (int z = 76; z <= 103; z++) if (x == 8 || x == 27 || z == 76 || z == 103) { v.set(x, y, z, "yellow_concrete"); v.set(x, y - 1, z, IRON); }
        for (int o = 0; o < 2; o++) { line(27, y - 1, 77 + o, 40, y - 1, 49 + o, leg); line(27, y - 1, 101 + o, 40, y - 1, 129 + o, leg); }
        for (int z = 77; z <= 102; z++) if (z % 3 == 0) v.fill(7, G - 1, z, 7, y, z, "black_wool");
        for (int z : new int[]{82, 92, 97}) { v.fill(8, G - 4, z, 8, y, z, IRON); for (int k = G - 4; k <= y; k++) v.set(7, k, z, B.set(B.s(LADDER.replace("%s", "west")), "waterlogged", k < G ? "true" : "false")); }
        tower(27, 82, y, 8, 2, SO, IRON);
        edge(9, 76, 27, 103, y);
        for (int z : new int[]{79, 100}) Works.lamp(v, 11, y + 1, z, 4, true);
        m.loot(12, y + 1, 77, "harbor", SO); m.loot(13, y + 1, 77, "survivor", SO); v.set(14, y + 1, 77, "barrel");
        Works.container(v, m, 11, y + 1, 90, 9, false, r.pick(Works.PAINT), true, "harbor");
        mob(18, y, 94, Mobs.Kind.WALKERS);
    }

    /* ---------- cubierta de pozos ---------- */

    private void wells() {
        int y = A, top = D - 1;
        // cabezas de pozo tras una valla, con el piso de rejilla sobre el mar
        v.fill(76, y, 80, 101, y, 105, Works.GRATE);
        B.Mix tube = B.mix(WELL_MIX);
        for (int[] q : WELLS) {
            boolean main = q[0] == CX, west = q[0] < CX;
            v.fill(q[0], 0, q[1], q[0] + 1, main ? DRILL - 1 : top, q[1] + 1, tube, s);
            for (int h : new int[]{y + 2, y + 5}) v.fill(q[0] - 1, h, q[1] - 1, q[0] + 2, h, q[1] + 2, iron, s);
            v.set(q[0] - 2, y + 2, q[1], "create:fluid_valve[axis=x]|lever[face=wall,facing=west]"); v.set(q[0] + 3, y + 5, q[1], "create:fluid_valve[axis=x]|lever[face=wall,facing=east]");
            if (!main) v.fill(west ? 72 : q[0] + 2, y + 7, q[1], west ? q[0] - 1 : 106, y + 7, q[1], pipe, s);
        }
        for (int x : new int[]{72, 106}) { v.fill(x, y + 7, 80, x, y + 7, 105, pipe, s); for (int z : new int[]{80, 92, 105}) v.fill(x, y + 1, z, x, y + 6, z, IRON); }
        for (int x = 75; x <= 102; x++) for (int z = 79; z <= 106; z++) if ((x == 75 || x == 102 || z == 79 || z == 106) && Math.abs(x - 88) > 2 && Math.abs(z - 92) > 2) v.set(x, y + 1, z, Works.MESH);
        mob(90, y, 88, Mobs.Kind.SPECIAL); mob(85, y, 98, Mobs.Kind.WALKERS);
        // separadores
        vessel(56, y, 38, 24, 3, top); vessel(66, y, 38, 24, 3, top); loot(61, y, 50, "industrial"); mob(61, y, 40, Mobs.Kind.WALKERS);
        // bombas de inyección de agua
        hall(76, 36, 102, 62, y, top); gap(88, y, 62, true); gap(76, y, 48, false); gap(102, y, 48, false);
        for (int z : new int[]{39, 44, 53}) { pump(79, y, z); pump(91, y, z); }
        v.fill(89, y + 2, 40, 89, y + 2, 45, pipe, s); v.fill(89, y + 3, 40, 89, top, 40, pipe, s);
        m.loot(77, y + 1, 37, "industrial"); m.loot(101, y + 1, 61, "tools"); mob(86, y, 58, Mobs.Kind.WALKERS); mob(96, y, 50, Mobs.Kind.WALKERS);
        // productos químicos: almacén y laboratorio
        hall(107, 34, 124, 62, y, top); v.fill(108, y + 1, 48, 123, top, 48, steel, s); gap(107, y, 40, false); gap(107, y, 55, false); gate(115, y + 1, 48, SO);
        m.furnish("storage", 108, 35, 123, 47, y + 1, 6); m.furnish("lab", 108, 49, 123, 61, y + 1, 6); m.loot(123, y + 1, 35, "lab"); mob(116, y, 42, Mobs.Kind.INFECTED_LAB);
        // depósitos de gasóleo y de agua
        drum(58, 78, y, 7.4, 8, "blue_concrete"); drum(58, 98, y, 7.4, 8, "red_concrete");
        for (int z : new int[]{78, 98}) v.fill(58, y + 9, z, 58, top, z, pipe, s);
        v.fill(58, y + 1, 86, 58, y + 1, 90, pipe, s); loot(62, y, 88, "industrial"); mob(52, y, 88, Mobs.Kind.WALKERS);
        // balsas de lodo con sus agitadores
        for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) { int x = 110 + a * 12, z = 70 + b * 11; v.walls(x, y + 1, z, x + 9, y + 3, z + 7, steel, s); v.fill(x + 1, y + 1, z + 1, x + 8, y + 2, z + 6, B.mix("brown_concrete*3,packed_mud*3,mud*2"), s); v.fill(x + 4, y + 3, z + 3, x + 5, y + 5, z + 4, IRON); }
        loot(121, y, 79, "industrial"); mob(121, y, 74, Mobs.Kind.SPECIAL);
        // taller y repuestos
        hall(74, 112, 102, 143, y, top); v.fill(88, y + 1, 113, 88, top, 142, steel, s); gap(80, y, 112, true); gap(94, y, 112, true); gate(88, y + 1, 128, W); gap(74, y, 126, false); gap(102, y, 126, false);
        m.furnish("workshop", 75, 113, 87, 142, y + 1, 6); m.furnish("garage", 89, 113, 101, 142, y + 1, 6); m.loot(87, y + 1, 142, "tools"); m.loot(89, y + 1, 142, "industrial"); mob(81, y, 128, Mobs.Kind.WALKERS); mob(95, y, 130, Mobs.Kind.WALKERS);
        // colector: cuatro líneas a dos alturas, bajadas por los extremos, con dos pasos por debajo
        for (int k = 0; k < 4; k++) { int x = 53 + k * 4, h = y + (k % 2 == 0 ? 4 : 6); v.fill(x, h, 112, x + 1, h, 146, pipe, s); for (int z : new int[]{114, 125, 131, 142}) v.fill(x, y + 1, z, x + 1, h - 1, z, IRON); v.fill(x, h + 1, 112, x + 1, top, 112, pipe, s); v.set(x, h + 1, 128, "create:fluid_valve[axis=x]|lever[face=floor]"); }
        loot(70, y, 130, "industrial"); mob(60, y, 120, Mobs.Kind.WALKERS);
        // contenedores
        Works.stack(v, m, 108, y + 1, 98, 2, 4, 9, true, 2, .85, "industrial", "storage", "harbor", "hold"); Works.stack(v, m, 107, y + 1, 120, 4, 2, 9, false, 2, .8, "storage", "tools", "harbor");
        for (int z : new int[]{104, 116}) { v.fill(30, y + 1, z, 34, y + 2, z + 1, r.pick("red_concrete", "blue_concrete")); loot(33, y, z + 3, "industrial"); }
        clutter(X0 + 5, Z0 + 5, X1 - 5, Z1 - 5, y, 60);
        pillars(y, D);
    }

    /* ---------- cubierta de máquinas ---------- */

    private void machines() {
        int y = D, top = C - 1;
        hall(50, 35, 84, 62, y, top); gap(66, y, 62, true); gap(84, y, 48, false); gap(50, y, 48, false);
        for (int x = 53; x <= 77; x += 8) { generator(x, y, 37, top); if (x != 61) generator(x, y, 52, top); }
        m.loot(51, y + 1, 36, "industrial"); m.loot(83, y + 1, 61, "tools"); m.loot(51, y + 1, 61, "industrial"); mob(66, y, 48, Mobs.Kind.WALKERS); mob(75, y, 49, Mobs.Kind.SPECIAL);
        // cuadros eléctricos, oficina del jefe de máquinas y almacén
        hall(90, 35, 124, 62, y, top); v.fill(107, y + 1, 36, 107, top, 61, steel, s); v.fill(108, y + 1, 49, 123, top, 49, steel, s);
        gap(98, y, 62, true); gap(90, y, 48, false); gate(107, y + 1, 42, W); gate(107, y + 1, 55, W); gate(115, y + 1, 49, SO); gap(115, y, 62, true);
        for (int x = 93; x <= 104; x += 3) for (int z0 : new int[]{38, 52}) for (int z = z0; z < z0 + 7; z++) { v.fill(x, y + 1, z, x, y + 3, z, z % 2 == 0 ? "gray_concrete" : IRON); if (z % 3 == 0) v.set(x + 1, y + 2, z, "lever[face=wall,facing=east]"); }
        m.furnish("office", 108, 36, 123, 48, y + 1, 6); m.furnish("storage", 108, 50, 123, 61, y + 1, 6); m.loot(91, y + 1, 36, "electronics"); m.loot(91, y + 1, 61, "electronics"); mob(100, y, 48, Mobs.Kind.WALKERS); mob(115, y, 56, Mobs.Kind.WALKERS);
        // bombas de crudo con su colector
        hall(44, 70, 70, 104, y, top); gap(70, y, 86, false); gap(44, y, 86, false); gap(56, y, 104, true); gap(56, y, 70, true);
        for (int z : new int[]{73, 79, 92, 98}) { pump(47, y, z); v.fill(56, y + 1, z + 1, 64, y + 1, z + 1, pipe, s); }
        v.fill(65, y + 1, 74, 66, y + 2, 99, pipe, s); v.fill(65, y + 3, 80, 66, top, 80, pipe, s); v.fill(65, y + 1, 85, 66, y + 2, 88, B.AIR);
        m.loot(45, y + 1, 71, "industrial"); m.loot(69, y + 1, 103, "tools"); mob(56, y, 87, Mobs.Kind.WALKERS); mob(52, y, 88, Mobs.Kind.SPECIAL);
        // preventor del pozo, con plataforma a media altura
        for (int h : new int[]{2, 3, 7, 8}) v.fill(CX - 2, y + h, CZ - 2, CX + 3, y + h, CZ + 3, B.mix("red_concrete*4,red_terracotta"), s);
        for (int a = -5; a <= 6; a++) for (int b = -5; b <= 6; b++) if (Math.max(Math.abs(a - .5), Math.abs(b - .5)) > 1) v.set(CX + a, y + 5, CZ + b, Works.GRATE);
        for (int a : new int[]{-5, 6}) for (int b : new int[]{-5, 6}) v.fill(CX + a, y + 1, CZ + b, CX + a, y + 4, CZ + b, IRON);
        edge(CX - 5, CZ - 5, CX + 6, CZ + 6, y + 5); Works.flight(v, CX + 11, CZ, y, 5, 2, W);
        loot(CX, y + 5, CZ - 4, "tools"); mob(CX - 9, y, CZ + 2, Mobs.Kind.SPECIAL);
        // tanques de crudo
        for (int z : new int[]{74, 93, 112}) { drum(118, z, y, 7.4, top - y, "yellow_concrete"); if (z < 112) v.fill(118, y + 1, z + 8, 118, y + 1, z + 11, pipe, s); }
        loot(128, y, 84, "industrial"); mob(108, y, 82, Mobs.Kind.WALKERS); mob(108, y, 104, Mobs.Kind.WALKERS);
        // pañoles: tres salas y un pasillo
        hall(52, 110, 74, 146, y, top); v.fill(60, y + 1, 111, 60, top, 145, steel, s); for (int z : new int[]{122, 134}) v.fill(61, y + 1, z, 73, top, z, steel, s);
        gap(55, y, 110, true); gap(55, y, 146, true); for (int z : new int[]{116, 128, 140}) gate(60, y + 1, z, W);
        m.furnish("armory", 61, 111, 73, 121, y + 1, 6); m.furnish("storage", 61, 123, 73, 133, y + 1, 6); m.furnish("shop_tools", 61, 135, 73, 145, y + 1, 6); m.loot(73, y + 1, 111, "hold_armory"); mob(56, y, 130, Mobs.Kind.WALKERS); mob(67, y, 128, Mobs.Kind.SPECIAL);
        // taller mecánico y vestuario
        hall(80, 112, 106, 144, y, top); v.fill(81, y + 1, 128, 105, top, 128, steel, s); gap(92, y, 112, true); gate(92, y + 1, 128, N); gap(92, y, 144, true); gap(80, y, 120, false); gap(80, y, 136, false);
        m.furnish("workshop", 81, 113, 105, 127, y + 1, 6); m.furnish("shop_clothes", 81, 129, 105, 143, y + 1, 6); m.loot(105, y + 1, 113, "tools"); mob(90, y, 120, Mobs.Kind.WALKERS); mob(94, y, 136, Mobs.Kind.WALKERS);
        Works.stack(v, m, 110, y + 1, 124, 1, 3, 11, true, 2, .9, "industrial", "storage", "hold");
        v.fill(46, top - 2, 65, 130, top - 2, 66, pipe, s); for (int x = 46; x <= 130; x += 12) v.fill(x, top - 1, 65, x, top, 66, IRON);
        clutter(X0 + 5, Z0 + 5, X1 - 5, Z1 - 5, y, 50);
        pillars(y, C);
    }

    /* ---------- edificios de la cubierta principal ---------- */

    /** Siete salas por planta: cuatro al norte del pasillo y tres al sur, donde la primera es la escalera. */
    private static final String[][] HOMES = {{"kitchen", "diner", "diner", "storage", "living", "bath", "shop_food"}, {"bedroom", "bedroom", "bedroom", "bath", "bedroom", "bedroom", "living"}, {"ward", "surgery", "pharmacy", "office", "ward", "bath", "living"},
            {"bedroom", "bedroom", "bedroom", "bath", "bedroom", "bedroom", "living"}, {"library", "living", "class", "bath", "bedroom", "bedroom", "storage"}, {"bedroom", "bedroom", "bedroom", "bath", "bedroom", "bedroom", "living"}, {"office", "meeting", "office", "server", "bedroom", "armory", "bedroom"}},
            OFFICES = {{"server", "office", "lab", "meeting", "server", "storage", "office"}, {"office", "meeting", "server", "library", "armory", "office", "bath"}};
    private static final int H = 6;

    /** Bloque de 44x28 con un pasillo central, siete salas por planta y la escalera al suroeste, que sale a la azotea. */
    private void block(int x0, int z0, int y, int n, String[][] type, String color) {
        int x1 = x0 + 43, z1 = z0 + 27, a = z0 + 11, b = z0 + 16;
        B.Mix skin = B.mix(WHITE), band = B.mix(color), in = B.mix("white_terracotta*2,white_concrete");
        for (int f = 0; f < n; f++) {
            int k = y + f * H;
            v.walls(x0, k + 1, z0, x1, k + H - 1, z1, skin, s); v.walls(x0, k + H, z0, x1, k + H, z1, band, s);
            v.fill(x0 + 1, k + 1, z0 + 1, x1 - 1, k + H - 1, z1 - 1, B.AIR);
            v.fill(x0 + 1, k + H, z0 + 1, x1 - 1, k + H, z1 - 1, f == n - 1 ? B.mix("gray_concrete*6,cyan_terracotta") : skin, s);
            v.fill(x0 + 1, k, z0 + 1, x1 - 1, k, z1 - 1, r.pick("light_gray_concrete", "birch_planks", "cyan_terracotta", "smooth_stone"));
            v.fill(x0 + 1, k, a + 1, x1 - 1, k, b - 1, f == 0 ? "gray_concrete" : "gray_wool");
            v.fill(x0 + 1, k + 1, a, x1 - 1, k + H - 1, a, in, s); v.fill(x0 + 11, k + 1, b, x1 - 1, k + H - 1, b, in, s);
            for (int x = x0 + 11; x < x1; x += 11) { v.fill(x, k + 1, z0 + 1, x, k + H - 1, a, in, s); v.fill(x, k + 1, b, x, k + H - 1, z1 - 1, in, s); }
            for (int c = 0; c < 4; c++) { gate(x0 + 5 + 11 * c, k + 1, a, SO); if (c > 0) gate(x0 + 5 + 11 * c, k + 1, b, N); }
            for (int x = x0 + 2; x < x1 - 1; x++) { int o = (x - x0) % 11; if (o > 1 && o < 5 || o > 6 && o < 10) for (int z : new int[]{z0, z1}) v.fill(x, k + 2, z, x, k + 3, z, r.chance(.22) ? "air" : GLASS); }
            for (int o : new int[]{3, 4, 6, 7, 19, 20, 22, 23}) for (int x : new int[]{x0, x1}) v.fill(x, k + 2, z0 + o, x, k + 3, z0 + o, r.chance(.22) ? "air" : GLASS);
            for (int x : new int[]{x0, x1}) if (f == 0) gap(x, k, a + 2, false); else v.fill(x, k + 2, a + 2, x, k + 3, a + 3, GLASS);
        }
        tower(x0 + 1, b + 2, y, H, n, E, null); // antes de amueblar, para que nada la tape
        for (int f = 0; f < n; f++) {
            int k = y + f * H; String[] t = type[f];
            for (int c = 0; c < 4; c++) m.furnish(t[c], x0 + 1 + 11 * c, z0 + 1, x0 + 10 + 11 * c - (c == 3 ? 1 : 0), a - 1, k + 1, H - 1);
            for (int c = 1; c < 4; c++) m.furnish(t[3 + c], x0 + 1 + 11 * c, b + 1, x0 + 10 + 11 * c - (c == 3 ? 1 : 0), z1 - 1, k + 1, H - 1);
            for (int c = 0; c < 4; c++) { clear(x0 + 5 + 11 * c, k + 1, a - 1); if (c > 0) clear(x0 + 5 + 11 * c, k + 1, b + 1); m.lampCeil(x0 + 8 + 11 * c, k + 1, a + 2, H - 1); }
            mob(x0 + r.i(14, 40), k, a + 2, f % 3 == 2 ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS);
            if (f % 2 == 0) mob(x0 + 5 + 11 * r.i(1, 3), k, z1 - 5, Mobs.Kind.WALKERS);
            for (int x = x0 + 12; x < x1 - 2; x += r.i(5, 9)) if (r.chance(.5) && room(x, k + 1, b - 1) && (x - x0) % 11 != 5) v.set(x, k + 1, b - 1, r.pick("barrel", "cobweb", "create:cardboard_block|composter", "potted_dead_bush"));
        }
        edge(x0, z0, x1, z1, y + n * H);
    }

    /** Despeja el paso junto a una puerta; de una cama se lleva las dos mitades. */
    private void clear(int x, int y, int z) {
        BlockState q = v.get(x, y, z);
        if (q != null && q.getBlock() instanceof net.minecraft.world.level.block.BedBlock) for (Direction d : Direction.Plane.HORIZONTAL) { BlockState o = v.get(x + d.getStepX(), y, z + d.getStepZ()); if (o != null && o.getBlock() == q.getBlock()) v.set(x + d.getStepX(), y, z + d.getStepZ(), B.AIR); }
        v.set(x, y, z, B.AIR); v.set(x, y + 1, z, B.AIR);
    }

    /** Azotea de los alojamientos: el helipuerto en voladizo sobre el mar, cuatro bloques más arriba, con su escalera, su red y los tirantes a la fachada. */
    private void helipad() {
        int roof = C + 7 * H, y = roof + 4, cx = 54, cz = 32;
        for (int x = cx - 20; x <= cx + 20; x++) for (int z = cz - 20; z <= cz + 20; z++) {
            double d = Math.hypot(x - cx, z - cz);
            if (d < 17.4) { v.set(x, y, z, d > 16.4 ? "yellow_concrete" : d > 10.6 && d < 11.8 ? "white_concrete" : "green_concrete"); if (d > 16.4 || (x - cx) % 6 == 0 || z == 24) v.set(x, y - 1, z, IRON); }
            else if (d < 19.4 && z < 33) v.set(x, y - 1, z, Works.GRATE); // red de seguridad
        }
        for (int k = -4; k <= 4; k++) for (int o = 0; o < 2; o++) { v.set(cx - 4 + o, y, cz + k, "white_concrete"); v.set(cx + 3 + o, y, cz + k, "white_concrete"); if (Math.abs(k) < 4) v.set(cx + k, y, cz + o, "white_concrete"); }
        for (int x : new int[]{42, 48, 54, 60, 66}) {
            for (int z : new int[]{34, 40, 46}) if (!v.empty(x, y, z)) v.fill(x, roof + 1, z, x, y - 1, z, IRON);
            line(x, roof - 16, Z0 + 2, x, y - 2, (int) Math.round(cz - Math.sqrt(256 - (x - cx) * (x - cx))) + 1, iron);
        }
        Vox h = Wrecks.heli(r.fork(7), 15, 15);
        for (int x = 0; x < 15; x++) for (int z = 0; z < 15; z++) for (int k = h.g + 1; k < h.sy; k++) if (!h.empty(x, k, z)) { v.set(cx - 7 + x, y + k - h.g, cz - 7 + z, h.get(x, k, z)); if (h.tagAt(x, k, z) != null) v.tag(cx - 7 + x, y + k - h.g, cz - 7 + z, h.tagAt(x, k, z)); }
        for (int k = 0; k < 12; k++) { int x = cx + (int) Math.round(16.8 * Math.cos(k * Math.PI / 6)), z = cz + (int) Math.round(16.8 * Math.sin(k * Math.PI / 6)); if (k != 3 && v.solid(x, y, z) && v.empty(x, y + 1, z)) v.set(x, y + 1, z, "createdeco:yellow_iron_lamp[facing=up,lit=true]|lantern"); }
        // escalera de la azotea al helipuerto
        v.fill(cx - 1, y, cz + 16, cx + 1, y, 50, "yellow_concrete");
        for (int x : new int[]{cx - 1, cx + 1}) v.fill(x, roof + 1, 50, x, y - 1, 50, IRON);
        Works.flight(v, cx - 1, 54, roof, 4, 3, N);
        edge(cx - 1, cz + 16, cx + 1, 50, y);
        // máquinas de aire, agua y antena
        for (int x : new int[]{62, 68}) { v.fill(x, roof + 1, 53, x + 3, roof + 3, 57, B.mix("light_gray_concrete*3,white_concrete"), s); v.fill(x + 1, roof + 4, 54, x + 2, roof + 4, 56, "iron_trapdoor"); }
        drum(44, 56, roof, 2.4, 6, "blue_concrete");
        v.fill(73, roof + 1, 58, 73, roof + 14, 58, "polished_deepslate_wall"); v.set(73, roof + 15, 58, "lightning_rod"); for (int o : new int[]{-1, 1}) v.set(73 + o, roof + 11, 58, "iron_bars");
        loot(66, roof, 50, "airport"); loot(cx + 9, y, cz + 9, "airport"); mob(58, roof, 52, Mobs.Kind.WALKERS); mob(cx + 11, y, cz - 4, Mobs.Kind.SPECIAL);
    }

    /** Azotea del control: radar y mástiles. */
    private void offices() {
        int y = C + 2 * H;
        for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) for (int h = 0; h <= 7; h++) { double d = Math.sqrt(a * a + b * b + (h - 3) * (h - 3)); if (d < 4.4 && d > 3.2) v.set(134 + a, y + 1 + h, 42 + b, "smooth_quartz"); }
        for (int[] q : new int[][]{{112, 22}, {122, 14}}) { v.fill(q[0], y + 1, 38, q[0], y + q[1], 38, "polished_deepslate_wall"); v.set(q[0], y + 1 + q[1], 38, "lightning_rod"); for (int h = 5; h < q[1]; h += 6) for (int o : new int[]{-1, 1}) v.set(q[0] + o, y + h, 38, "iron_bars"); }
        for (int x : new int[]{118, 126}) v.fill(x, y + 1, 52, x + 4, y + 3, 56, B.mix("light_gray_concrete*3,white_concrete"), s);
        loot(140, y, 58, "electronics"); mob(114, y, 48, Mobs.Kind.WALKERS);
    }

    /* ---------- torre de perforación ---------- */

    private void derrick() {
        int f = DRILL, high = 72, top = f + high, x0 = 74, x1 = 103, z0 = 70, z1 = 107, o = CZ - CX;
        B.Mix leg = B.mix("red_concrete*4,red_terracotta*2"), alt = B.mix("white_concrete*3,light_gray_concrete");
        // zócalo abierto con la cabeza del pozo debajo
        v.fill(x0, f, z0, x1, f, z1, deck, s);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) { boolean rim = x == x0 || x == x1 || z == z0 || z == z1; if (rim) v.set(x, f, z, "yellow_concrete"); if ((rim || x == 84 || x == 93 || z == 79 || z == 88 || z == 97) && v.empty(x, f - 1, z)) v.set(x, f - 1, z, IRON); }
        for (int x : new int[]{x0, 84, 93, x1}) for (int z : new int[]{z0, 79, 88, 97, z1}) if (x == x0 || x == x1 || z == z0 || z == z1) v.fill(x, C + 1, z, x, f - 1, z, IRON);
        for (int h : new int[]{2, 3, 5}) v.fill(CX - 1, C + h, CZ - 1, CX + 2, C + h, CZ + 2, iron, s);
        // zarandas y tolvas bajo el piso
        for (int z : new int[]{82, 100}) { v.fill(78, C + 1, z, 82, C + 2, z + 3, "gray_concrete"); v.fill(78, C + 3, z, 82, C + 3, z + 3, Works.GRATE); v.fill(95, C + 1, z, 99, C + 3, z + 3, B.mix("brown_terracotta*3,packed_mud"), s); }
        mob(88, C, 86, Mobs.Kind.WALKERS); mob(80, C, 94, Mobs.Kind.SPECIAL); loot(97, C, 92, "industrial");
        tower(73, 98, C, 8, 1, SO, IRON); // por el oeste
        tower(104, 87, C, 8, 1, N, IRON); // por el este
        edge(x0 - 6, z0, x1 + 6, z1, f);
        // torre: cuatro montantes de dos en dos que se cierran hacia arriba, con un anillo cada 12
        int[] lo = new int[high + 1], hi = new int[high + 1];
        for (int k = 0; k <= high; k++) { double h = 12 - 7. * k / high; lo[k] = (int) Math.round(CX + .5 - h); hi[k] = 2 * CX + 1 - lo[k]; }
        for (int k = 1; k <= high; k++) {
            B.Mix q = k / 8 % 2 == 0 ? leg : alt;
            for (int[] x : new int[][]{{lo[k - 1], lo[k] + 1}, {hi[k] - 1, hi[k - 1]}}) for (int[] z : new int[][]{{lo[k - 1], lo[k] + 1}, {hi[k] - 1, hi[k - 1]}}) v.fill(x[0], f + k, z[0] + o, x[1], f + k, z[1] + o, q, s);
            if (k % 12 == 0 && k < high) for (int t = lo[k]; t <= hi[k]; t++) for (int e : new int[]{lo[k], hi[k]}) { v.set(t, f + k, e + o, IRON); v.set(e, f + k, t + o, IRON); }
        }
        for (int k = 12; k < high; k += 12) { // un aspa por cara entre dos anillos; abajo se deja libre para entrar
            int a = lo[k], b = hi[k], c = lo[k + 12], d = hi[k + 12];
            line(a, f + k, a + o, d, f + k + 12, c + o, iron); line(b, f + k, b + o, c, f + k + 12, d + o, iron); line(a, f + k, b + o, c, f + k + 12, c + o, iron); line(b, f + k, a + o, d, f + k + 12, d + o, iron);
        }
        // mesa rotatoria, sarta, polea y gancho
        v.fill(CX - 2, f, CZ - 2, CX + 3, f, CZ + 3, "polished_deepslate"); v.fill(CX, f + 1, CZ, CX, f + 16, CZ, "polished_deepslate_wall");
        v.fill(CX - 1, f + 17, CZ - 1, CX + 2, f + 21, CZ + 1, "yellow_concrete"); v.fill(CX, f + 22, CZ, CX + 1, top, CZ, "chain[axis=y]");
        // escala por dentro hasta la corona, con un piso cada 24
        int lx = CX - 1, lz = CZ + 4;
        v.fill(lx, f + 1, lz + 1, lx, top, lz + 1, IRON); ladder(lx, f + 1, top, lz, N);
        for (int k = 24; k < high; k += 24) {
            for (int x = lo[k]; x <= hi[k]; x++) for (int z = CZ + 3; z <= hi[k] + o; z++) if (v.empty(x, f + k, z)) v.set(x, f + k, z, Works.GRATE);
            edge(lo[k], CZ + 3, hi[k], hi[k] + o, f + k); loot(hi[k] - 3, f + k, hi[k] + o - 3, k == 24 ? "tools" : "guns");
        }
        v.fill(CX - 6, top + 1, CZ - 6, CX + 7, top + 1, CZ + 7, deck, s); for (int x = CX - 6; x <= CX + 7; x++) for (int z = CZ - 6; z <= CZ + 7; z++) if (x == CX - 6 || x == CX + 7 || z == CZ - 6 || z == CZ + 7) v.set(x, top + 1, z, "yellow_concrete");
        ladder(lx, top + 1, top + 1, lz, N); v.set(lx, top + 1, lz + 1, IRON);
        edge(CX - 6, CZ - 6, CX + 7, CZ + 7, top + 1);
        v.fill(CX - 1, top + 2, CZ - 1, CX + 2, top + 4, CZ + 2, "yellow_concrete"); v.set(CX, top + 5, CZ, "redstone_torch"); m.loot(CX + 5, top + 2, CZ + 5, "hold_armory"); m.spawner(CX + 5, top + 2, CZ - 4, Mobs.Kind.SPECIAL);
        // caseta del perforador al norte, guinche y tubos de pie
        v.walls(79, f + 1, 72, 97, f + 4, 77, B.mix(WHITE), s); v.fill(79, f + 5, 72, 97, f + 5, 77, deck, s); for (int z : new int[]{72, 77}) for (int x = 81; x < 96; x++) if (x < 87 || x > 90) v.fill(x, f + 2, z, x, f + 3, z, GLASS); gate(88, f + 1, 77, SO);
        for (int x = 81; x <= 85; x++) { v.set(x, f + 1, 76, (x & 1) == 0 ? "gray_concrete" : IRON); v.set(x, f + 2, 76, (x & 1) == 0 ? "stone_button[face=floor]" : "lever[face=floor]"); } m.chair(83, f + 1, 75, SO); m.loot(96, f + 1, 73, "industrial"); m.loot(80, f + 1, 73, "tools"); m.table(93, f + 1, 73);
        v.fill(92, f + 1, 99, 98, f + 3, 103, IRON); v.fill(93, f + 2, 98, 97, f + 2, 98, "create:shaft[axis=x]|iron_block"); v.fill(93, f + 4, 100, 97, f + 4, 102, "gray_concrete");
        for (int x = 80; x < 86; x++) for (int z : new int[]{84, 86}) v.fill(x, f + 1, z, x, f + r.i(14, 24), z, "polished_deepslate_wall");
        mob(80, f, 98, Mobs.Kind.WALKERS); mob(97, f, 92, Mobs.Kind.WALKERS); loot(82, f, 101, "industrial");
    }

    /** Tubería de perforación apilada al oeste de la torre, con su rampa, y contenedores al sur. */
    private void racks() {
        int y = C;
        for (int z0 : new int[]{72, 81, 100}) {
            for (int x : new int[]{47, 57, 66}) v.fill(x, y + 1, z0, x, y + 1, z0 + 5, "spruce_planks");
            for (int h = 0; h < 3; h++) for (int z = z0 + (h + 1) / 2; z <= z0 + 5 - h / 2; z++) if (h < 2 || r.chance(.7)) v.fill(46, y + 2 + h, z, 67, y + 2 + h, z, (z + h) % 2 == 0 ? "polished_deepslate" : "brown_terracotta");
        }
        for (int k = 0; k < 8; k++) { // rampa de los tubos: peldaños macizos con zanca a los lados
            v.fill(66 + k, y + 1 + k, 90, 66 + k, y + 1 + k, 95, B.f("polished_andesite_stairs", E));
            if (k == 0) continue;
            v.fill(66 + k, y + k, 90, 66 + k, y + k, 95, B.set(B.f("polished_andesite_stairs", W), "half", "top"));
            for (int z : new int[]{90, 95}) v.fill(66 + k, y + 1, z, 66 + k, y + k, z, IRON);
        }
        loot(56, y, 92, "industrial"); mob(54, y, 93, Mobs.Kind.WALKERS); mob(42, y, 90, Mobs.Kind.WALKERS);
        Works.stack(v, m, 52, y + 1, 114, 2, 4, 11, true, 3, .85, "hold", "storage", "industrial", "food"); Works.stack(v, m, 52, y + 1, 133, 5, 1, 12, false, 2, .8, "hold", "storage", "harbor", "tools");
        for (int[] q : new int[][]{{34, 104}, {80, 112}, {80, 144}, {104, 66}, {140, 112}, {34, 66}}) if (Works.room(v, q[0], y + 1, q[1])) Works.lamp(v, q[0], y + 1, q[1], 6, r.chance(.5));
        mob(80, y, 128, Mobs.Kind.WALKERS); mob(60, y, 131, Mobs.Kind.SPECIAL);
    }

    /* ---------- proceso ---------- */

    /** Bastidor de tres pisos con torres de destilación, separadores e intercambiadores, y la nave de compresores. */
    private void process() {
        int y = C, x0 = 108, x1 = 134, z0 = 98, z1 = 146;
        for (int h : new int[]{y + 8, y + 16}) {
            v.fill(x0, h, z0, x1, h, z1, Works.GRATE);
            for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (x == x0 || x == x1 || z == z0 || z == z1 || x == 121 || (z - z0) % 12 == 0) v.set(x, h, z, IRON);
            edge(x0, z0, x1, z1, h);
        }
        for (int x : new int[]{x0, 121, x1}) for (int z = z0; z <= z1; z += 12) v.fill(x, y + 1, z, x, y + 16, z, IRON);
        // torres que atraviesan los pisos
        for (int[] q : new int[][]{{114, 122, 34}, {128, 104, 28}, {128, 140, 24}}) { drum(q[0], q[1], y, 3.4, q[2], "orange_concrete"); v.fill(q[0], y + q[2] + 1, q[1], q[0], y + q[2] + 3, q[1], pipe, s); }
        vessel(112, y, 103, 13, 2, y + 7); vessel(127, y, 114, 14, 3, 0); vessel(114, y, 130, 13, 2, y + 7);
        vessel(112, y + 8, 101, 13, 2, y + 15); vessel(113, y + 8, 131, 12, 2, y + 15); vessel(118, y + 16, 104, 14, 2, 0);
        // tuberías entre las torres y hacia los pozos
        v.fill(114, y + 36, 104, 114, y + 37, 122, pipe, s); v.fill(114, y + 36, 104, 128, y + 37, 104, pipe, s); v.fill(128, y + 28, 104, 128, y + 37, 104, pipe, s);
        v.fill(76, y + 6, 109, 107, y + 6, 110, pipe, s); v.fill(76, y + 1, 109, 77, y + 5, 110, pipe, s); for (int x : new int[]{86, 96, 106}) v.fill(x, y + 1, 109, x, y + 5, 110, IRON);
        tower(107, 114, y, 8, 2, SO, IRON);
        loot(118, y, 112, "industrial"); loot(124, y + 8, 112, "tools"); loot(118, y + 8, 138, "industrial"); loot(130, y + 16, 118, "lab"); mob(118, y, 126, Mobs.Kind.WALKERS); mob(121, y + 8, 108, Mobs.Kind.WALKERS); mob(124, y + 16, 134, Mobs.Kind.SPECIAL);
        // compresores
        hall(110, 66, 134, 92, y, y + 9); v.fill(110, y + 10, 66, 134, y + 10, 92, deck, s); gap(121, y, 66, true); gap(121, y, 92, true); gap(110, y, 78, false); gap(134, y, 78, false);
        ladder(135, y + 1, y + 10, 86, E); edge(110, 66, 134, 92, y + 10); loot(120, y + 10, 72, "electronics"); mob(122, y + 10, 80, Mobs.Kind.WALKERS);
        for (int x : new int[]{112, 129}) for (int z : new int[]{68, 82}) generator(x, y, z, y + 13);
        for (int z : new int[]{69, 84}) pump(118, y, z);
        m.loot(111, y + 1, 67, "industrial"); m.loot(133, y + 1, 91, "electronics"); mob(122, y, 79, Mobs.Kind.SPECIAL); mob(114, y, 79, Mobs.Kind.WALKERS);
        clutter(X0 + 6, 64, X1 - 6, Z1 - 5, y, 45);
    }

    /* ---------- grúas, botes y quemador ---------- */

    /** Grúa de pedestal de 5x5 en (px,pz); la pluma acaba en (tx,tz) y la escala sube por el lado d. drop = cable. */
    private void crane(int px, int pz, int tx, int tz, Direction d, int drop) {
        int y = C, h = y + 18, cx = px + 2, cz = pz + 2;
        B.Mix paint = B.mix("yellow_concrete*5,yellow_terracotta*2");
        v.fill(px, y + 1, pz, px + 4, h, pz + 4, paint, s); v.fill(px, y + 1, pz, px + 4, y + 2, pz + 4, IRON);
        v.fill(px - 3, h, pz - 3, px + 7, h, pz + 7, deck, s); for (int k = -3; k <= 7; k++) { v.set(px + k, h, pz - 3, "yellow_concrete"); v.set(px + k, h, pz + 7, "yellow_concrete"); v.set(px - 3, h, pz + k, "yellow_concrete"); v.set(px + 7, h, pz + k, "yellow_concrete"); }
        ladder(cx + d.getStepX() * 3, y + 1, h, cz, d); edge(px - 3, pz - 3, px + 7, pz + 7, h);
        // cabina con cristales a los lados
        v.fill(px, h + 1, pz, px + 4, h + 6, pz + 4, paint, s); v.fill(px + 1, h + 1, pz + 1, px + 3, h + 4, pz + 3, B.AIR); for (int z : new int[]{pz, pz + 4}) v.fill(px + 1, h + 2, z, px + 3, h + 3, z, GLASS);
        gate(d == E ? px + 4 : px, h + 1, cz + 1, d); m.chair(cx, h + 1, cz, d.getOpposite()); m.loot(d == E ? px + 1 : px + 3, h + 1, pz + 1, "tools");
        // pluma de celosía: cuatro cordones, y travesaños
        int ty = h + 26, sz = tz < cz ? -1 : 1, n = Math.max(Math.max(Math.abs(tx - cx), Math.abs(tz - cz)), ty - h - 7);
        for (int o = 0; o < 2; o++) for (int k = 0; k < 2; k++) line(cx - 1 + o * 2, h + 7 + k * 2, cz, tx + o, ty + k, tz, paint);
        for (int k = 3; k < n; k += 3) { double t = (double) k / n; int x = (int) Math.round(cx + (tx - cx) * t), a = (int) Math.round(h + 7 + (ty - h - 7) * t), z = (int) Math.round(cz + (tz - cz) * t); v.fill(x - 1, a, z, x + 1, a, z, IRON); }
v.fill(cx, h + 7, cz - sz * 2, cx, h + 10, cz - sz * 2, paint, s);
        v.fill(tx, ty - drop, tz, tx, ty - 1, tz, "chain[axis=y]");
        if (drop < 30) Works.container(v, m, tx - 1, ty - drop - 4, tz - 4, 9, false, r.pick(Works.PAINT), false, "storage"); else v.fill(tx, ty - drop - 2, tz, tx + 1, ty - drop - 1, tz, "yellow_concrete");
    }

    /** Dos botes salvavidas cerrados en un costado de la cubierta de máquinas, con su pasarela y sus pescantes. x = lado oeste del bote; side = +1 si la cubierta queda al este. */
    private void boats(int x, int side) {
        int y = D, in = side > 0 ? x + 4 : x, rim = side > 0 ? X0 : X1;
        for (int z : new int[]{52, 68}) {
            boolean gone = z == (side > 0 ? 68 : 52) && r.chance(.6);
            if (side > 0) walkway(x + 5, z + 3, X0 - 1, z + 7, y); else walkway(X1 + 1, z + 3, x - 1, z + 7, y);
            for (int k : new int[]{1, 9}) { v.fill(rim, y + 1, z + k, rim, y + 7, z + k, IRON); v.fill(Math.min(rim, x + 2), y + 8, z + k, Math.max(rim, x + 2), y + 8, z + k, IRON); v.fill(x + 2, y + (gone ? 3 : 5), z + k, x + 2, y + 7, z + k, "chain[axis=y]"); }
            if (gone) continue;
            B.Mix hull = B.mix("orange_concrete*5,orange_terracotta");
            v.fill(x, y, z, x + 4, y + 3, z + 10, hull, s); v.fill(x + 1, y + 4, z + 1, x + 3, y + 4, z + 9, hull, s); v.fill(x + 1, y - 1, z + 1, x + 3, y - 1, z + 9, "white_concrete"); v.fill(x + 1, y + 1, z + 1, x + 3, y + 3, z + 9, B.AIR);
            for (int k = 2; k < 10; k += 3) for (int q : new int[]{x, x + 4}) if (k != 5 || q != in) v.set(q, y + 2, z + k, GLASS);
            v.fill(in, y + 1, z + 5, in, y + 2, z + 5, B.AIR);
            for (int k = 2; k < 9; k += 2) if (k != 4) m.chair(side > 0 ? x + 1 : x + 3, y + 1, z + k, side > 0 ? E : W);
            m.loot(x + 2, y + 1, z + 9, "survivor"); m.loot(x + 2, y + 1, z + 1, "food");
        }
    }

    /** Puente al quemador, al sur: pasarela de celosía, plataforma y chimenea apagada y negra de hollín. */
    private void flare() {
        int y = C, x0 = 84, x1 = 90, cx = 87, cz = 171;
        v.fill(x0, y, Z1 + 1, x1, y, 165, Works.GRATE);
        for (int x : new int[]{x0, x1}) {
            v.fill(x, y - 1, Z1 + 1, x, y - 1, 165, IRON); v.fill(x, y + 5, Z1 + 1, x, y + 5, 165, IRON);
            for (int z = Z1 + 1; z <= 165; z += 5) v.fill(x, y, z, x, y + 4, z, IRON);
            line(x, D - 1, Z1, x, y - 2, 164, iron);
        }
        for (int z = Z1 + 1; z <= 165; z += 5) v.fill(x0, y + 5, z, x1, y + 5, z, IRON);
        v.fill(82, y, 166, 92, y, 175, deck, s); for (int x = 82; x <= 92; x++) for (int z = 166; z <= 175; z++) if (x == 82 || x == 92 || z == 166 || z == 175) { v.set(x, y, z, "yellow_concrete"); v.set(x, y - 1, z, IRON); }
        v.fill(x1 - 1, y + 1, Z1 - 6, x1 - 1, y + 1, cz, pipe, s);
        edge(x0, Z1, x1, 165, y); edge(82, 166, 92, 175, y);
        v.fill(cx - 1, y + 1, cz - 1, cx + 1, y + 2, cz + 1, iron, s);
        for (int k = 3; k <= 36; k++) { v.set(cx, y + k, cz, pipe.at(s, cx, k, cz)); if (k % 6 == 0) for (Direction d : Direction.Plane.HORIZONTAL) v.set(cx + d.getStepX(), y + k, cz + d.getStepZ(), IRON); }
        v.fill(cx - 1, y + 35, cz - 1, cx + 1, y + 37, cz + 1, B.mix("blackstone*2,coal_block"), s); v.set(cx, y + 38, cz, "campfire[lit=false]");
        Works.scorch(v, s ^ 9, cx, y + 36, cz, 9);
        loot(84, y, 173, "industrial"); mob(85, y, 169, Mobs.Kind.SPECIAL);
    }

    /* ---------- sala de lastre ---------- */

    /** La pata sureste está hueca: de la cubierta de pozos se baja por dentro hasta una sala bajo el agua. */
    private void ballast() {
        int x0 = LEGS[3][0] + 2, z0 = LEGS[3][1] + 2, y = A - 24;
        v.fill(x0, y + 1, z0, x0 + 7, A + 8, z0 + 7, B.AIR); v.fill(x0, y, z0, x0 + 7, y, z0 + 7, deck, s); v.fill(x0, A, z0, x0 + 7, A, z0 + 7, deck, s);
        tower(x0 + 4, z0, y, 8, 3, SO, null);
        v.fill(x0 - 3, A + 1, z0, x0 - 1, A + 3, z0 + 1, B.AIR);
        for (int h = y + 5; h < A; h += 8) v.set(x0 + 7, h, z0 + 7, "createdeco:yellow_industrial_iron_lamp[facing=west,lit=true]|soul_lantern");
        v.fill(x0 + 6, y + 1, z0 + 3, x0 + 7, y + 3, z0 + 5, pipe, s); v.set(x0 + 5, y + 1, z0 + 4, "create:mechanical_pump[facing=east]|iron_block");
        m.loot(x0 + 7, y + 1, z0 + 1, "hold_armory", W); m.loot(x0 + 7, y + 1, z0 + 2, "bunker", W); m.loot(x0 + 7, y + 1, z0 + 7, "hold", W); m.spawner(x0 + 6, y + 1, z0 + 7, Mobs.Kind.SPECIAL);
        v.fill(x0 + 5, A + 1, z0, x0 + 7, A + 7, z0 + 7, steel, s); m.loot(x0 + 4, A + 1, z0 + 7, "industrial"); m.spawner(x0 + 3, A + 1, z0 + 7, Mobs.Kind.WALKERS);
    }
}
