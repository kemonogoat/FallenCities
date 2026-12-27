package com.fallencities.gen;

import com.fallencities.Struct;
import com.fallencities.Vehicles;
import com.fallencities.build.B;
import com.fallencities.build.Buildings;
import com.fallencities.build.CoastHomes;
import com.fallencities.build.CoastParts;
import com.fallencities.build.Port;
import com.fallencities.build.Ship;
import com.fallencities.build.Wrecks;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.Road;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ciudad costera con su puerto. El frente (v = 0) mira al agua. En las u negativas, la {@link Terminal} de petróleo con su refinería. Después el puerto:
 * dársena dragada, muelle sobre pilotes con el carguero amarrado, un espigón y la explanada a ras de g. A su lado y por detrás, la ciudad que traza
 * {@link CoastPlan}: playa, paseo sobre arcos, promontorio con el faro al otro lado de un viaducto y calles que suben despacio. Aquí se pone el suelo de cada
 * columna y se colocan los volúmenes.
 */
final class HarborGen {
    private static final int LAND = CoastPlan.LAND, QUAY = 70, QU = 119, W = CoastPlan.W, D = CoastPlan.D, PU = CoastPlan.PU, PV = CoastPlan.PV, SLOPE = 32, OIL = CoastPlan.OIL, EAST = CoastPlan.EAST;

    /* ---------- puerto ---------- */

    private static void plan(Pieces q, Landmarks.Spot s) {
        Rand r = new Rand(s.seed ^ 0x9A12L);
        long a = r.next(), b = r.next(), c = r.next(), d = r.next(), e = r.next(), f = r.next(), g = r.next(), h = r.next(), i = r.next(), j = r.next(), k = r.next(), m = r.next();
        Direction N = Direction.NORTH;
        Berth own = Berth.of(s); // el barco del esquema ocupa el sitio del carguero o el del hundido
        boolean quay = own != null && own.quay();
        if (!quay) q.add(8, 48, Ship.LEN, Ship.BEAM, -1, N, () -> Ship.cargo(b, s.theme));
        q.add(139, 28, Ship.SBEAM, Ship.TLEN, -1, Direction.WEST, () -> Ship.trawler(c, s.theme));
        q.add(139, 65, Ship.SBEAM, Ship.GLEN, -1, Direction.WEST, () -> Ship.tug(d, s.theme));
        if (!quay) q.add(42, 44, Port.CW, Port.CD, 0, N, () -> Port.crane(e, s.theme, true));
        q.add(quay ? 89 : 80, 44, Port.CW, Port.CD, 0, N, () -> Port.crane(f, s.theme, false));
        q.add(122, 78, Port.CH, Port.CD, 1, N, () -> Port.fallen(g, s.theme));
        q.add(8, 105, Port.YW, Port.YD, 0, N, () -> Port.yard(h, s.theme));
        q.add(8, 152, 42, 34, 0, N, () -> Buildings.make("warehouse", 42, 34, 12, i, .45, s.theme));
        q.add(58, 152, 42, 34, 0, N, () -> Buildings.make("warehouse", 42, 34, 12, j, .7, s.theme));
        q.add(125, 158, 28, 24, 0, N, () -> Buildings.make("office", 28, 24, 5, k, .45, s.theme));
        q.add(136, 136, Port.TOWER, Port.TOWER, 0, N, () -> Port.control(m, s.theme));
        q.add(130, 106, Port.TANK, Port.TANK, 0, N, () -> Port.tank(m, s.theme, false));
        // 60 = media eslora; los barcos pequeños se abordan por el costado
        if (!quay) q.add(63, 68, 9, 5, 0, N, Port::gangway);
        if (quay) own.add(q, s);
        // contenedores al pie del pantalán de levante, donde se ensancha
        long box = r.next();
        q.add(120, 46, 4, 12, 0, N, () -> Port.boxes(box, s.theme));
        q.add(120, 59, 4, 12, 0, N, () -> Port.boxes(box + 1, s.theme));
        q.add(137, 45, 3, 2, 0, N, Port::plank);
        q.add(137, 77, 3, 2, 0, N, Port::plank);
        int[][] at = {{108, 146}, {113, 172}, {104, 88}};
        for (int[] t : at) { long z = r.next(); com.fallencities.build.Vox v = Wrecks.truck(new Rand(z), (int) (z & 1)); q.add(t[0], t[1], v.sx, v.sz, 0, N, () -> Wrecks.truck(new Rand(z), (int) (z & 1))); }
        Terminal.pieces(q, s);
        // en la calle de acceso y detrás de la oficina
        Bays.add(q.bays, s, Vehicles.STREET, 107, 144, 119, 163, 10);
        Bays.add(q.bays, s, Vehicles.STREET, 107, 168, 119, 186, 10);
        Bays.add(q.bays, s, Vehicles.STREET, 130, 184, 149, 194, 10);
        // camión grúa entre las naves y los contenedores, grúa torre sobre el muelle con la pluma hacia el agua, e hidroavión fondeado al abrigo del espigón
        Bays.add(q.bays, s, Vehicles.CRANE, 62, 143, 92, 150, 24, Direction.EAST, 8);
        Bays.add(q.bays, s, Vehicles.CRANE, 20, 62, 33, 98, 44, Direction.NORTH, 12, true, s.g + 1);
        Bays.add(q.bays, s, Vehicles.SEA, 153, 20, 185, 52, 14, Direction.NORTH, 6, false, s.sea - 1);
    }

    static java.util.List<Bays.Bay> bays(Landmarks.Spot s) { return Pieces.of(s, q -> plan(q, s)).bays; }

    /** ¿Hay muelle sobre pilotes en (u,v)? El muelle corrido, el pantalán de levante con sus atraques, el espigón y la pasarela; v negativa es mar adentro. */
    private static boolean pier(int u, int v) {
        if (v >= LAND || u < -OIL) return false;
        if (v >= QUAY) return u <= QU || u >= 126 && u <= 137;
        if (u >= 112 && u <= 118 && v >= -44 || u >= 112 && u <= 124 && v >= 44) return true; // pantalán de levante
        if (u >= 112 ? false : u >= 90 && in(v, 38) || u >= 70 && u <= 111 && (in(v, 8) || in(v, -24))) return true;
        return u >= 126 && u <= 137 || u > 118 && u < 126 && in(v, -20); // espigón y pasarela
    }

    private static boolean in(int v, int v0) { return v >= v0 && v <= v0 + 2; }

    /** Cuánto se sale (u,v) del rompeolas de escollera: 0 dentro. Sigue al espigón mar adentro y dobla a poniente hasta el faro. */
    private static double mole(int u, int v) {
        double arm = Math.hypot(Math.max(0, Math.max(TIP_U - u, u - 137)), Math.max(0, Math.max(TIP_V - 5 - v, v - TIP_V - 5)));
        double leg = Math.hypot(Math.max(0, Math.max(126 - u, u - 137)), Math.max(0, Math.max(TIP_V - v, v - 19)));
        return Math.min(Math.min(arm, leg), Math.max(0, Math.hypot(u - TIP_U, v - TIP_V) - 9));
    }

    /* ---------- mar ---------- */

    /** Centro de la punta del rompeolas, donde está el faro. */
    private static final int TIP_U = 74, TIP_V = -65;

    /** Lo que queda delante del recinto: dársena, pantalanes, rompeolas y los barcos fondeados. Va aparte porque llega más lejos que el margen de las estructuras. */
    static void offshore(W w, WorldPlan p) {
        int gap = Struct.HARBOR.gap();
        for (int j = Math.floorDiv(w.z0 - 600, gap); j <= Math.floorDiv(w.z0 + 616, gap); j++) for (int i = Math.floorDiv(w.x0 - 600, gap); i <= Math.floorDiv(w.x0 + 616, gap); i++) {
            Landmarks.Spot s = p.landmarks.at(Struct.HARBOR, i, j);
            if (s == null) continue;
            int[] a = s.local(w.x0 + 8, w.z0 + 8);
            if (a[1] > 12 || a[1] < -270 || a[0] < -OIL - 130 || a[0] > W + 30) continue;
            Struct old = w.struct;
            w.struct = Struct.HARBOR;
            sea(w, s, p);
            w.struct = old;
        }
    }

    private static void sea(W w, Landmarks.Spot s, WorldPlan p) {
        Town town = town(s, p);
        Outskirts.Land l = new Outskirts.Land(w);
        int sea = p.t.sea, floor = sea - CoastPlan.DEEP;
        long sd = s.seed;
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int[] a = s.local(x, z);
            int u = a[0], v = a[1];
            if (v >= 0 || v < -110) continue;
            // dársena dragada delante de los pantalanes, con el fondo subiendo hacia fuera
            double e = Math.hypot(Math.max(0, Math.max(-OIL - 4 - u, u - 168)), Math.max(0, -76 - v));
            if (e <= SLOPE) {
                int y = floor + (int) Math.round(e * .75 + e * e * .02), t = l.top(x, z);
                if (t > y) {
                    l.clear(x, z, Math.max(sea, y + 1));
                    for (int k = y + 1; k < sea; k++) w.set(x, k, z, "water");
                    w.set(x, y, z, y >= sea - 1 ? "sand" : "gravel");
                    l.top[(z & 15) << 4 | x & 15] = y;
                }
            }
            double m = mole(u, v);
            if (m <= 7) { // escollera: corona llana a la cota del muelle y roca suelta en talud
                int t = Math.min(l.top[(z & 15) << 4 | x & 15], l.top(x, z)), y = m == 0 ? s.g : sea - 1 + (int) Math.round(2 - m * 1.6 + Rand.at(sd ^ 0x81, x, z) * 2.2);
                l.clear(x, z, y + 1);
                for (int k = Math.min(t, y); k <= y; k++) w.set(x, k, z, cliff(sd, x, k, z));
                for (int k = y + 1; k < sea; k++) w.set(x, k, z, "water"); // el pie del talud queda bajo el agua: sin esto quedaba aire
                if (m == 0) {
                    w.set(x, s.g, z, SLAB.at(sd, x, s.g, z));
                    if ((mole(u - 1, v) > 0 || mole(u + 1, v) > 0 || mole(u, v - 1) > 0) && u < 138) w.set(x, s.g + 1, z, Math.floorMod(u + v, 13) == 0 ? "polished_blackstone" : "cobblestone_wall");
                }
            } else if (pier(u, v)) quay(w, l, s, x, z, u, v, l.top(x, z), sea);
        }
        town.sea.draw(w);
    }

    /** Volúmenes del mar: el faro, lo que carga el pantalán, las barcas amarradas y la flota. */
    private static void fleet(Pieces o, Landmarks.Spot s, WorldPlan p) {
        Rand r = new Rand(s.seed ^ 0x9A14L);
        Direction N = Direction.NORTH, O = Direction.WEST, E = Direction.EAST;
        long li = r.next(), j2 = r.next(), sa = r.next(), tr = r.next(), tg = r.next();
        o.add(TIP_U - 7, TIP_V - 7, Port.LIGHT, Port.LIGHT, 0, E, () -> Port.lighthouse(li, s.theme));
        o.add(113, -50, Port.JW, Port.JD, 0, N, () -> Port.jib(j2, s.theme));
        // amarrados al abrigo
        o.add(68, -44, Ship.VLEN, Ship.VBEAM, -1, N, () -> Ship.sailer(sa, s.theme));
        o.add(74, -15, Ship.TLEN, Ship.SBEAM, -1, N, () -> Ship.trawler(tr, s.theme));
        o.add(80, 17, Ship.GLEN, Ship.SBEAM, -1, N, () -> Ship.tug(tg, s.theme));
        // barcas que se pueden soltar, entre atraques
        for (int v : new int[]{-36, -6, 14, 30}) Bays.add(o.bays, s, "lancha", 98, v, 109, v + 5, 8, O, 9, false, s.sea - 1);
        // mar adentro
        long[] z = new long[9];
        java.util.List<int[]> taken = new java.util.ArrayList<>();
        for (int k = 0; k < z.length; k++) z[k] = r.next();
        far(o, s, p, taken, -40, -205, Ship.OLEN, Ship.OBEAM, () -> Ship.tanker(z[0], s.theme));
        far(o, s, p, taken, 110, -225, Ship.LEN, Ship.BEAM, () -> Ship.cargo(z[1], s.theme));
        far(o, s, p, taken, -50, -135, Ship.FLEN, Ship.FBEAM, () -> Ship.ferry(z[2], s.theme));
        far(o, s, p, taken, 190, -140, Ship.VLEN, Ship.VBEAM, () -> Ship.sailer(z[3], s.theme));
        far(o, s, p, taken, -60, -90, Ship.TLEN, Ship.SBEAM, () -> Ship.trawler(z[4], s.theme));
        far(o, s, p, taken, 135, -160, Ship.GLEN, Ship.SBEAM, () -> Ship.tug(z[5], s.theme));
        far(o, s, p, taken, 150, -108, Ship.TLEN, Ship.SBEAM, () -> Ship.aground(z[6], s.theme));
        far(o, s, p, taken, 176, -86, Ship.WLEN, Ship.BEAM, () -> Ship.wreck(z[7], s.theme));
        Berth own = Berth.of(s);
        if (own != null && !own.quay() && afloat(p, s, own.u(), own.v(), own.ship().w(), own.ship().d())) own.add(o, s);
    }

    /** Fondea un barco donde toca o, si ahí hay tierra, un puente u otro barco, cerca de allí; si tampoco, no está. */
    private static void far(Pieces o, Landmarks.Spot s, WorldPlan p, java.util.List<int[]> taken, int u, int v, int w, int d, java.util.function.Supplier<com.fallencities.build.Vox> make) {
        int[][] near = {{0, 0}, {0, -25}, {-70, 0}, {70, 0}, {0, -50}, {-70, -45}, {90, -45}, {180, -20}};
        for (int[] k : near) {
            int a = u + k[0], b = v + k[1];
            if (b < -250 || a < -OIL - 110 || a + w > W + 10 || taken.stream().anyMatch(t -> a < t[0] + t[2] + 6 && a + w + 6 > t[0] && b < t[1] + t[3] + 6 && b + d + 6 > t[1]) || !afloat(p, s, a, b, w, d)) continue;
            taken.add(new int[]{a, b, w, d});
            o.add(a, b, w, d, -1, Direction.NORTH, make);
            return;
        }
    }

    private static boolean afloat(WorldPlan p, Landmarks.Spot s, int u, int v, int w, int d) {
        for (int i = 0; i <= 4; i++) for (int j = 0; j <= 2; j++) {
            int[] c = s.world(u + (w - 1) * i / 4, v + (d - 1) * j / 2);
            if (p.t.at(c[0], c[1]) > p.t.sea - 3) return false;
            for (Road way : p.roadsNear(c[0], c[1], 8)) if (way.covers(c[0], c[1])) return false;
        }
        return true;
    }

    /* ---------- ciudad ---------- */

    /** El trazado y los volúmenes de la ciudad: se calculan con el primer chunk que la toca. */
    private record Town(CoastPlan plan, Pieces pieces, Pieces sea) {}

    private static Town town(Landmarks.Spot s, WorldPlan p) {
        Pieces q = Pieces.of(s, o -> plan(o, s));
        synchronized (q) {
            if (q.extra == null) {
                CoastPlan c = new CoastPlan(s, p.t);
                Pieces o = new Pieces(s);
                for (CoastPlan.Lot l : c.lots) o.add(l.u(), l.v(), l.w(), l.d(), l.y() - s.g, l.turn(), () -> CoastHomes.house(l.seed(), s.theme, l.plan()));
                props(o, c, s);
                Pieces f = new Pieces(s);
                fleet(f, s, p);
                q.extra = new Town(c, o, f);
            }
            return (Town) q.extra;
        }
    }

    private static void props(Pieces o, CoastPlan c, Landmarks.Spot s) {
        Rand r = new Rand(s.seed ^ 0x9A13L);
        Direction N = Direction.NORTH, S = Direction.SOUTH;
        int v3 = c.way[3].mid[CoastPlan.CH + 9] + 3, y3 = c.way[3].lev[CoastPlan.CH] - s.g;
        long ch = r.next(), li = r.next(), mk = r.next(), fo = r.next();
        o.add(CoastPlan.CH, v3 + 1, CoastParts.CW, CoastParts.CD, y3, N, () -> CoastParts.church(ch, s.theme));
        o.add(221, v3 + 6, 9, 9, y3, N, () -> CoastParts.fountain(fo, s.theme));
        o.add(293 + EAST, 16, Port.LIGHT, Port.LIGHT, 6, S, () -> Port.lighthouse(li, s.theme));
        o.add(160, 101, CoastParts.MW, CoastParts.MD, 0, S, () -> CoastParts.market(mk, s.theme));
        // puestos de la plaza
        for (int u : new int[]{216, 224, 231}) { long z = r.next(); if (r.chance(.8)) o.add(u, v3 + 15 - (u & 1), 5, 4, y3, N, () -> CoastParts.stall(z)); }
        // almacenes bajo el paseo
        for (int b = 0; b < CoastPlan.BAYS; b++) {
            int u = CoastPlan.ARCH + b * CoastPlan.BAY, v = c.way[0].mid[u + 4] - 4;
            long z = r.next();
            if (c.way[0].lev[u + 4] - s.g >= 5 && !stair(b)) o.add(u + 1, v + 1, 7, 4, 0, N, () -> CoastParts.vault(z));
        }
        // playa: sombrillas en dos filas y casetas
        for (int v = 104; v <= 109; v += 5) for (int u = 186; u < 236 + EAST; u += 6) {
            if (u > 208 && u < 219 || u > 208 + EAST && u < 219 + EAST || !r.chance(.72)) continue;
            long z = r.next(); int x = u + r.i(2), y = c.g[CoastPlan.i(x + 2, v + 1)] - s.g;
            if (c.k[CoastPlan.i(x, v)] == CoastPlan.SAND && c.k[CoastPlan.i(x + 4, v + 3)] == CoastPlan.SAND) o.add(x, v, 5, 4, y, N, () -> CoastParts.parasol(z));
        }
        for (int n = 0; n < 8; n++) { long z = r.next(); o.add(183 + n * 5 + (n < 4 ? 0 : EAST - 20), 114, 4, 5, 0, N, () -> CoastParts.hut(z, s.theme)); }
        // barcas: junto al muelle de madera, sueltas en la cala y varadas en la arena
        int[][] at = {{209, 70}, {218, 73}, {209, 84}, {218, 88}, {199, 60}, {228, 57}, {240, 76}, {190, 78}, {236, 92}, {209 + EAST, 72}, {218 + EAST, 86}, {255, 66}, {268, 88}, {232 + EAST, 70}};
        for (int[] a : at) { long z = r.next(); if (r.chance(.85)) o.add(a[0], a[1], 5, 11, c.sea - 1 - s.g, r.chance(.5) ? N : S, () -> CoastParts.boat(z, true)); }
        for (int n = 0; n < 7; n++) { long z = r.next(); int u = 187 + n * 17 + r.i(5), v = 97 + r.i(2); if (Math.abs(u - 213) > 7 && Math.abs(u - 213 - EAST) > 7) o.add(u, v, 5, 11, c.g[CoastPlan.i(u + 2, v + 5)] + 1 - s.g, N, () -> CoastParts.boat(z, false)); }
        for (int[] t : c.trees) { long z = r.next(); int y = c.g[CoastPlan.i(t[0], t[1])] - s.g; if (t[0] > 3 && t[1] > 3 && t[0] < W - 4 && t[1] < D - 4) o.add(t[0] - 3, t[1] - 3, 7, 7, y, N, () -> CoastParts.tree(z, s.theme)); }
    }

    /* ---------- suelo ---------- */

    private static final B.Mix ROCK = B.mix("stone*4,andesite*2,cobblestone*2,mossy_cobblestone,gravel"), WALL = B.mix("light_gray_concrete*5,stone*2,andesite,gray_concrete"), SLAB = B.mix("light_gray_concrete*14,light_gray_concrete_powder*2,andesite*2,stone,gravel"),
            ROAD = B.mix("gray_concrete*6,cyan_terracotta*2,gray_concrete_powder,gravel"), MASON = B.mix("cobblestone*4,stone_bricks*4,andesite*2,mossy_cobblestone,mossy_stone_bricks"),
            PAVE = B.mix("cobblestone*5,stone_bricks*3,andesite*3,mossy_cobblestone,cracked_stone_bricks"), STEP = B.mix("stone_brick_stairs*3,cobblestone_stairs*2,andesite_stairs,mossy_cobblestone_stairs"), PROM = B.mix("smooth_sandstone*6,cut_sandstone*2,sandstone"),
            SQUARE = B.mix("polished_andesite*3,stone_bricks*2,andesite,cracked_stone_bricks"), SAND = B.mix("sand*24,sandstone"), WOOD = B.mix("spruce_planks*5,stripped_spruce_wood,oak_planks"), VINE = B.mix("cherry_leaves[persistent=true]*3,flowering_azalea_leaves[persistent=true]*2,oak_leaves[persistent=true]");

    /** Roca del acantilado, en vetas tumbadas. */
    private static BlockState cliff(long sd, int x, int y, int z) {
        double n = Noise.n2(sd ^ 0x21, (x + z) / 7., y / 2.2 + (x - z) / 19.), h = Rand.at(sd ^ 0x22, x, y, z);
        return B.s(h < .05 ? "mossy_cobblestone" : h < .1 ? "cobblestone" : n < .36 ? "andesite" : n > .7 ? "tuff" : "stone");
    }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        if (s.dist(w.x0 + 8, w.z0 + 8) > s.apron() + 12) return;
        Town town = town(s, p);
        CoastPlan c = town.plan;
        int sea = p.t.sea;
        long sd = s.seed;
        Road way = p.access.road(s);
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int[] a = s.local(x, z);
            int u = a[0], v = a[1], t = l.top(x, z);
            if (!CoastPlan.in(u, v)) { if (way == null || !way.covers(x, z)) around(w, l, s, c, x, z, u, v, t, sea); continue; }
            int i = CoastPlan.i(u, v), g = c.g[i];
            byte k = c.k[i];
            if (k == CoastPlan.PORT) { yard(w, l, s, x, z, u, v, t); continue; }
            boolean wet = g < sea - 1;
            // el fondo de lejos se deja como esté si ya es más hondo
            if (k == CoastPlan.WATER && t < g && !(u > 178 && v > 70)) g = t;
            l.clear(x, z, Math.max(g + 1, wet ? sea : 0));
            if (wet) for (int y = g + 1; y < sea; y++) if (y <= t || u > 178) w.set(x, y, z, "water");
            for (int y = Math.min(t, g - 1) + 1; y < g; y++) w.set(x, y, z, k == CoastPlan.ROCK ? cliff(sd, x, y, z) : (k <= CoastPlan.SAND ? B.mix("sandstone*3,stone") : MASON).at(sd, x, y, z));
            // cara vista de los desniveles
            int low = Math.min(c.near(u - 1, v), Math.min(c.near(u + 1, v), Math.min(c.near(u, v - 1), c.near(u, v + 1))));
            if (k != CoastPlan.WATER) for (int y = Math.max(low, g - 40); y < g; y++) w.set(x, y, z, k == CoastPlan.ROCK ? cliff(sd, x, y, z) : (k == CoastPlan.SAND ? B.mix("sand") : MASON).at(sd, x, y, z));
            l.top[(z & 15) << 4 | x & 15] = g;
            top(w, c, s, x, z, u, v, g, k, low, sd);
            if (pier(u, v)) quay(w, l, s, x, z, u, v, g, sea);
            if (c.deck[i] > 0) deck(w, c, s, x, z, u, v, g, sd);
        }
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) { int[] a = s.local(x, z); vault(w, c, s, x, z, a[0], a[1]); }
        town.pieces.draw(w);
        Pieces.of(s, q -> plan(q, s)).draw(w);
        fence(w, s, c);
        Terminal.refinery(w, s);
        Terminal.pipes(w, s);
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) { int[] a = s.local(x, z); hang(w, c, s, x, z, a[0], a[1]); }
    }

    /** Fuera del recinto: cada columna parte de la cota de la celda del borde más cercana. */
    private static void around(W w, Outskirts.Land l, Landmarks.Spot s, CoastPlan c, int x, int z, int u, int v, int t, int sea) {
        int bu = Math.max(-OIL, Math.min(W - 1, u)), bv = Math.max(0, Math.min(D - 1, v)), i = CoastPlan.i(bu, bv), g = c.g[i];
        double e = Math.hypot(u - bu, v - bv);
        if (c.k[i] == CoastPlan.WATER) { // la dársena se va perdiendo
            if (e > SLOPE) return;
            int y = (int) Math.round(g + e * .75 + e * e * .02);
            if (t <= y) return;
            l.clear(x, z, Math.max(sea, y + 1));
            for (int k = y + 1; k < Math.min(sea, t + 1); k++) w.set(x, k, z, "water");
            w.set(x, y, z, y >= sea - 1 ? "grass_block" : "gravel");
            l.top[(z & 15) << 4 | x & 15] = y;
            return;
        }
        if (e > s.apron()) return;
        if (t < sea - 2) { // al agua, roca
            int y = (int) Math.round(g - e * 1.3 + Noise.n2(s.seed, x / 3., z / 3.) * 3 - 1);
            for (int k = t + 1; k <= y; k++) w.set(x, k, z, cliff(s.seed, x, k, z));
            return;
        }
        double f = s.fall(e), wob = (Noise.n2(s.seed, x / 9., z / 9.) - .5) * 3 * Math.min(1, e / 8);
        int y = (int) Math.round(Math.max(g - f + wob, Math.min(g + f + wob, t)));
        MastGen.level(w, l, x, z, Math.max(y, Math.min(t, sea)), e < 3, sea);
    }

    /** Explanada del puerto. */
    private static void yard(W w, Outskirts.Land l, Landmarks.Spot s, int x, int z, int u, int v, int t) {
        long sd = s.seed;
        l.clear(x, z, s.g + 1);
        boolean rim = v < LAND + 2 || u < 2 - OIL || u > PU - 2;
        boolean lane = u < 0 ? v >= 133 && v <= 137 || u >= -14 && u <= -7 : u >= 106 && u <= 120 || v >= 143 && v <= 150 || v >= 187 && v <= 194 || v >= 126 && v <= 133 && u > 106;
        boolean green = u >= 0 && !lane && Noise.fbm(sd ^ 5, x / 14., z / 14.) > .62;
        for (int y = Math.min(t, s.g - 1); y < s.g; y++) if (rim || y > t) w.set(x, y, z, (rim ? WALL : ROCK).at(sd, x, y, z));
        // murete del cubeto alrededor de los tanques, abierto donde pasan las tuberías
        if (u >= 4 - OIL && u <= -11 && v >= 102 && v <= 134 && (v == 102 || v == 134 || u == 4 - OIL || u == -11) && !Terminal.near(u, v, 2)) w.set(x, s.g + 1, z, "polished_deepslate_wall");
        w.set(x, s.g, z, green ? B.s(Noise.n2(sd, x, z) < .7 ? "grass_block" : "coarse_dirt") : u == 113 && v % 6 < 3 ? B.s("white_concrete") : (lane ? ROAD : SLAB).at(sd, x, s.g, z));
        double n = Noise.n2(sd ^ 8, x * 1.7, z * 1.7);
        if (green && n > .5) w.set(x, s.g + 1, z, n > .75 ? "fern" : "short_grass");
        l.top[(z & 15) << 4 | x & 15] = s.g;
    }

    /** Muelle de hormigón sobre pilotes. */
    private static void quay(W w, Outskirts.Land l, Landmarks.Spot s, int x, int z, int u, int v, int t, int sea) {
        long sd = s.seed;
        w.set(x, s.g, z, (v == 74 || v == 89) && u <= QU ? B.s("polished_deepslate") : SLAB.at(sd, x, s.g, z)); w.set(x, s.g - 1, z, WALL.at(sd, x, 0, z));
        if (Math.floorMod(u, 7) < 2 && Math.floorMod(v, 7) < 2) for (int k = t; k < s.g - 1; k++) w.set(x, k, z, WALL.at(sd, x, k, z));
        boolean edge = !pier(u - 1, v) || !pier(u + 1, v) || !pier(u, v - 1);
        if (edge && v < QUAY - 2 && Math.floorMod(u + v, 16) == 2) { for (int k = 1; k <= 3; k++) w.set(x, s.g + k, z, "polished_blackstone_wall"); w.set(x, s.g + 4, z, "lantern"); return; }
        if (edge && v < LAND - 1 && (u + v) % 9 == 0) w.set(x, s.g + 1, z, "polished_blackstone_wall");
        else if (edge && v < LAND - 1 && (u + v) % 9 == 4) for (int k = s.g - 2; k > sea - 2; k--) w.set(x, k, z, "black_wool");
    }

    private static boolean paved(byte k) { return k == CoastPlan.STREET || k == CoastPlan.PLAZA || k == CoastPlan.WALK || k == CoastPlan.QUAY; }

    /** Superficie de una columna de la ciudad. */
    private static void top(W w, CoastPlan c, Landmarks.Spot s, int x, int z, int u, int v, int g, byte k, int low, long sd) {
        double h = Rand.at(sd ^ 0x51, x, z), n = Noise.fbm(sd ^ 0x52, x / 9., z / 9.);
        switch (k) {
            case CoastPlan.WATER -> w.set(x, g, z, u > 178 ? h < .8 ? "sand" : "gravel" : "gravel");
            case CoastPlan.SAND -> w.set(x, g, z, SAND.at(sd, x, 0, z));
            case CoastPlan.ROCK -> {
                boolean soil = g > c.sea + 2 && g - low < 2;
                w.set(x, g, z, soil ? B.s(h < .75 ? "grass_block" : "coarse_dirt") : cliff(sd, x, g, z));
                if (soil && h < .3) w.set(x, g + 1, z, h < .2 ? "short_grass" : h < .25 ? "fern" : "azure_bluet");
            }
            case CoastPlan.YARD -> {
                w.set(x, g, z, h < .1 ? B.s("coarse_dirt") : n > .62 ? PAVE.at(sd, x, 0, z) : B.s("grass_block"));
                if (n <= .62 && h > .55) w.set(x, g + 1, z, h < .85 ? "short_grass" : h < .91 ? "fern" : h < .94 ? "poppy" : h < .97 ? "azalea" : "oxeye_daisy");
            }
            case CoastPlan.HOUSE -> w.set(x, g, z, MASON.at(sd, x, g, z));
            default -> {
                boolean weed = n > .66 && h > .5;
                BlockState b = k == CoastPlan.WALK ? (Math.floorMod(u, 8) == 0 ? B.s("bricks") : PROM.at(sd, x, 0, z)) : k == CoastPlan.PLAZA ? (Math.floorMod(u, 6) == 0 || Math.floorMod(v, 6) == 0 ? B.s("smooth_sandstone") : SQUARE.at(sd, x, 0, z)) : k == CoastPlan.QUAY ? SQUARE.at(sd, x, 0, z) : PAVE.at(sd, x, 0, z);
                w.set(x, g, z, weed ? B.s(h < .8 ? "moss_block" : "grass_block") : b);
                int d = c.up[CoastPlan.i(u, v)];
                if (d > 0) { w.set(x, g + 1, z, B.set(STEP.at(sd, x, g, z), "facing", turn(s, d).getName())); return; }
                if (weed && h > .8 && k != CoastPlan.ALLEY) w.set(x, g + 1, z, h > .93 ? "fern" : "short_grass");
                // pretil donde la calle da al vacío
                if (paved(k) && (drop(c, u - 1, v, g) || drop(c, u + 1, v, g) || drop(c, u, v - 1, g) || drop(c, u, v + 1, g))) {
                    if (k == CoastPlan.QUAY) { if ((u + v) % 7 == 0) w.set(x, g + 1, z, "polished_blackstone_wall"); return; }
                    if (h < .94) w.set(x, g + 1, z, k == CoastPlan.STREET ? "cobblestone_wall" : "stone_brick_wall");
                    if (Math.floorMod(u + v, 14) == 0) { w.set(x, g + 1, z, "stone_bricks"); w.set(x, g + 2, z, "stone_brick_wall"); w.set(x, g + 3, z, "stone_brick_wall"); w.set(x, g + 4, z, "lantern"); }
                }
            }
        }
    }

    /** ¿Cae a plomo hacia esa celda? Contra una casa no hace falta pretil. */
    private static boolean drop(CoastPlan c, int u, int v, int g) { if (!CoastPlan.in(u, v)) return false; int i = CoastPlan.i(u, v); return c.k[i] != CoastPlan.HOUSE && c.k[i] != CoastPlan.ALLEY && c.deck[i] == 0 && c.g[i] <= g - 3; }

    /** Hacia dónde sube un peldaño, en el mundo. */
    private static Direction turn(Landmarks.Spot s, int d) {
        Direction q = d == 1 ? Direction.SOUTH : d == 2 ? Direction.EAST : d == 3 ? Direction.NORTH : Direction.WEST;
        return (switch (s.front) { case EAST -> Rotation.CLOCKWISE_90; case SOUTH -> Rotation.CLOCKWISE_180; case WEST -> Rotation.COUNTERCLOCKWISE_90; default -> Rotation.NONE; }).rotate(q);
    }

    /** Muelle de madera de las barcas o viaducto del faro. */
    private static void deck(W w, CoastPlan c, Landmarks.Spot s, int x, int z, int u, int v, int g, long sd) {
        int i = CoastPlan.i(u, v), y = c.deck[i];
        if (u < CoastPlan.LN0 - 8) {
            int p = u > 250 ? u - EAST : u; // los dos muelles de madera son iguales
            if (g >= y || p != 215 && v != 67 && Rand.at(sd ^ 0x61, x, z) < .08) return; // faltan tablas, nunca las del medio
            w.set(x, y, z, WOOD.at(sd, x, 0, z));
            boolean post = (p == 214 || p == 216 || v == 66 && (p == 205 || p == 225 || p == 210 || p == 220)) && (v % 6 == 0);
            if (post) for (int k = g + 1; k <= y + (v % 12 == 6 ? 2 : 0); k++) w.set(x, k, z, k > y ? "spruce_fence" : "stripped_spruce_log");
            return;
        }
        int q = Math.floorMod(v - CoastPlan.VIA0, 8), arch = q == 0 ? 99 : Math.min(q, 8 - q); // machón de uno y vano de siete
        for (int k = g + 1; k < y; k++) if (arch == 99 || k >= y - (arch == 1 ? 4 : arch == 2 ? 2 : 1)) w.set(x, k, z, MASON.at(sd, x, k, z));
        w.set(x, y, z, PAVE.at(sd, x, 0, z));
        if (c.up[i] > 0) w.set(x, y + 1, z, B.set(STEP.at(sd, x, y, z), "facing", turn(s, c.up[i]).getName()));
        if (u == CoastPlan.LN0 || u == CoastPlan.LN1) { w.set(x, y + 1, z, q == 0 ? "stone_bricks" : "stone_brick_wall"); if (q == 0) { w.set(x, y + 2, z, "stone_brick_wall"); w.set(x, y + 3, z, "lantern"); } }
    }

    private static boolean stair(int b) { return b == CoastPlan.STAIRS[0] || b == CoastPlan.STAIRS[1]; }

    /** Vanos bajo el paseo, que dan a la playa. */
    private static void vault(W w, CoastPlan c, Landmarks.Spot s, int x, int z, int u, int v) {
        int b = Math.floorDiv(u - CoastPlan.ARCH, CoastPlan.BAY), q = Math.floorMod(u - CoastPlan.ARCH, CoastPlan.BAY);
        if (b < 0 || b >= CoastPlan.BAYS || v < 100 || v > 140) return;
        int c0 = CoastPlan.ARCH + b * CoastPlan.BAY + 4, edge = c.way[0].mid[u] - 4, h = c.way[0].lev[c0] - s.g - 2;
        if (v < edge || v > edge + 4 || h < 3) return;
        if (v == edge) for (int y = s.g + 1; y < c.way[0].lev[u]; y++) if (q == 0 || y >= c.way[0].lev[u] - 1) w.set(x, y, z, "smooth_sandstone");
        if (stair(b) || q == 0) return; // en los vanos de escalera no se vacía
        if (q == 8) return;
        int m = q == 1 || q == 7 ? h - 2 : q == 2 || q == 6 ? h - 1 : h;
        for (int y = s.g + 1; y <= s.g + m; y++) w.set(x, y, z, B.AIR);
        if (v == edge && s.g + m + 1 < c.way[0].lev[u]) w.set(x, s.g + m + 1, z, "cut_sandstone");
        w.set(x, s.g, z, "stone_bricks");
    }

    /** Buganvillas que cuelgan del pretil del paseo y de los muros altos. */
    private static void hang(W w, CoastPlan c, Landmarks.Spot s, int x, int z, int u, int v) {
        if (!CoastPlan.in(u, v)) return;
        byte k = c.k[CoastPlan.i(u, v)];
        if (k == CoastPlan.HOUSE || k == CoastPlan.PORT || k == CoastPlan.ALLEY) return;
        int g = Math.max(c.g[CoastPlan.i(u, v)], c.sea), best = g;
        for (int d = 0; d < 4; d++) { int a = u + (d == 0 ? 1 : d == 1 ? -1 : 0), b = v + (d == 2 ? 1 : d == 3 ? -1 : 0); if (CoastPlan.in(a, b) && c.k[CoastPlan.i(a, b)] != CoastPlan.HOUSE && (c.k[CoastPlan.i(a, b)] != CoastPlan.ROCK || u > 184 && v < 110)) best = Math.max(best, c.near(a, b)); }
        if (best < g + 5 || Noise.fbm(s.seed ^ 0x71, (u + v) / 5., (u - v) / 30.) < .56) return;
        int n = 1 + (int) (Rand.at(s.seed ^ 0x72, x, z) * Math.min(5, best - g - 3));
        for (int y = best + 1; y > best + 1 - n; y--) if (w.get(x, y, z).isAir()) w.set(x, y, z, VINE.at(s.seed ^ 0x73, x >> 2, 0, z >> 2)); else break;
    }

    /** Valla del puerto y de la terminal, con paso a la ciudad por el paseo y por la calle ancha de atrás. */
    private static void fence(W w, Landmarks.Spot s, CoastPlan c) {
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int[] a = s.local(x, z); int u = a[0], v = a[1];
            boolean terminal = v >= LAND && (u == -OIL || v == D - 1 && u > -OIL && u <= 0 || u == 0 && v >= PV);
            if (!terminal && (u <= 0 || v < LAND || u > PU || v > PV || u < PU && v < PV)) continue;
            if (v == PV && u >= 106 && u <= 120) { if (u == 106 || u == 120) w.fill(x, s.g + 1, s.g + 4, z, B.s("light_gray_concrete")); continue; }
            if (u == PU && v >= 125 && v <= 135) { if (v == 125 || v == 135) w.fill(x, s.g + 1, s.g + 4, z, B.s("light_gray_concrete")); continue; }
            if (Noise.n2(s.seed ^ 11, (u + v) / 6., 1) > .7) continue;
            w.fill(x, s.g + 1, s.g + 3, z, B.s((u + v) % 6 == 0 ? "polished_deepslate_wall" : "createdeco:industrial_iron_mesh_fence|iron_bars"));
        }
    }

    private HarborGen() {}
}
