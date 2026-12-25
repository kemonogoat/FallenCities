package com.fallencities.gen;

import com.fallencities.Vehicles;
import com.fallencities.build.B;
import com.fallencities.build.Buildings;
import com.fallencities.build.Port;
import com.fallencities.build.Ship;
import com.fallencities.build.Wrecks;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/**
 * Puerto. El frente (v = 0) mira al agua: dársena dragada, muelle sobre pilotes con el carguero amarrado, dos espigones y,
 * de v = LAND hacia atrás, la explanada a ras de g con taludes solo por el lado de tierra.
 */
final class HarborGen {
    private static final int LAND = 100, QUAY = 70, QU = 119, W = 220, D = 200, DEEP = 13, SLOPE = 32;

    private static void plan(Pieces q, Landmarks.Spot s) {
        Rand r = new Rand(s.seed ^ 0x9A12L);
        long a = r.next(), b = r.next(), c = r.next(), d = r.next(), e = r.next(), f = r.next(), g = r.next(), h = r.next(), i = r.next(), j = r.next(), k = r.next(), m = r.next(), n = r.next();
        Direction N = Direction.NORTH;
        Berth own = Berth.of(s); // el barco del esquema ocupa el sitio del carguero o el del hundido
        boolean quay = own != null && own.quay();
        if (own == null || quay) q.add(20, 4, Ship.WLEN, Ship.BEAM, -1, N, () -> Ship.wreck(a, s.theme));
        if (!quay) q.add(8, 48, Ship.LEN, Ship.BEAM, -1, N, () -> Ship.cargo(b, s.theme));
        q.add(139, 40, Ship.SBEAM, Ship.TLEN, -1, Direction.WEST, () -> Ship.trawler(c, s.theme));
        q.add(168, 46, Ship.SBEAM, Ship.GLEN, -1, Direction.WEST, () -> Ship.tug(d, s.theme));
        if (!quay) q.add(42, 44, Port.CW, Port.CD, 0, N, () -> Port.crane(e, s.theme, true));
        q.add(quay ? 89 : 80, 44, Port.CW, Port.CD, 0, N, () -> Port.crane(f, s.theme, false));
        q.add(122, 78, Port.CH, Port.CD, 1, N, () -> Port.fallen(g, s.theme));
        q.add(8, 105, Port.YW, Port.YD, 0, N, () -> Port.yard(h, s.theme));
        q.add(8, 152, 42, 34, 0, N, () -> Buildings.make("warehouse", 42, 34, 12, i, .45, s.theme));
        q.add(58, 152, 42, 34, 0, N, () -> Buildings.make("warehouse", 42, 34, 12, j, .7, s.theme));
        q.add(126, 156, 28, 24, 0, N, () -> Buildings.make("office", 28, 24, 5, k, .45, s.theme));
        q.add(166, 134, Port.TOWER, Port.TOWER, 0, N, () -> Port.control(m, s.theme));
        q.add(179, 3, Port.LIGHT, Port.LIGHT, 0, Direction.SOUTH, () -> Port.lighthouse(n, s.theme));
        q.add(196, 132, Port.TANK, Port.TANK, 0, N, () -> Port.tank(m, s.theme, false));
        q.add(196, 156, Port.TANK, Port.TANK, 0, N, () -> Port.tank(n, s.theme, true));
        // 60 = media eslora; los barcos pequeños se abordan por el costado
        if (!quay) q.add(63, 68, 9, 5, 0, N, Port::gangway);
        if (own != null) own.add(q, s);
        q.add(137, 57, 3, 2, 0, N, Port::plank);
        q.add(178, 58, 3, 2, 0, Direction.SOUTH, Port::plank);
        int[][] at = {{108, 146}, {113, 172}, {160, 186}, {104, 88}};
        for (int[] t : at) { long z = r.next(); com.fallencities.build.Vox v = Wrecks.truck(new Rand(z), (int) (z & 1)); q.add(t[0], t[1], v.sx, v.sz, 1, N, () -> Wrecks.truck(new Rand(z), (int) (z & 1))); }
        // en la calle de acceso y detrás de la oficina
        Bays.add(q.bays, s, Vehicles.STREET, 107, 144, 119, 163, 10);
        Bays.add(q.bays, s, Vehicles.STREET, 107, 168, 119, 186, 10);
        Bays.add(q.bays, s, Vehicles.STREET, 155, 186, 174, 197, 10);
        // camión grúa entre las naves y los contenedores, grúa torre sobre el muelle con la pluma hacia el agua, e hidroavión fondeado entre los espigones
        Bays.add(q.bays, s, Vehicles.CRANE, 62, 143, 92, 150, 24, Direction.EAST, 8);
        Bays.add(q.bays, s, Vehicles.CRANE, 20, 62, 33, 98, 44, Direction.NORTH, 12, true, s.g + 1);
        Bays.add(q.bays, s, Vehicles.SEA, 141, 3, 173, 35, 14, Direction.NORTH, 6, false, s.sea - 1);
    }

    static java.util.List<Bays.Bay> bays(Landmarks.Spot s) { return Pieces.of(s, q -> plan(q, s)).bays; }

    /** ¿Hay muelle sobre pilotes en (u,v)? */
    private static boolean deck(int u, int v) {
        if (v >= LAND || v < 0 || u < 0 || u >= W) return false;
        return v >= QUAY && u <= QU || u >= 126 && u <= 137 && v >= 20 || u >= 181 && u <= 191 && v >= 4 || u >= 178 && u <= 194 && v >= 2 && v <= 18;
    }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        int sea = p.t.sea;
        long sd = s.seed;
        Berth own = Berth.of(s);
        boolean bank = own == null || own.quay();
        B.Mix rock = B.mix("stone*4,andesite*2,cobblestone*2,mossy_cobblestone,gravel"), wall = B.mix("light_gray_concrete*5,stone*2,andesite,gray_concrete"), slab = B.mix("light_gray_concrete*14,light_gray_concrete_powder*2,andesite*2,stone,gravel"), road = B.mix("gray_concrete*6,cyan_terracotta*2,gray_concrete_powder,gravel");
        com.fallencities.plan.Road way = p.access.road(s);
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int[] a = s.local(x, z);
            int u = a[0], v = a[1], t = l.top(x, z);
            double e = Math.hypot(Math.max(0, Math.max(-u, u - W + 1)), Math.max(0, Math.max(LAND - v, v - D + 1))); // hasta la explanada
            boolean pier = deck(u, v);
            if (e == 0) {
                l.clear(x, z, s.g + 1);
                boolean lane = u >= 106 && u <= 120 || v >= 143 && v <= 150 || v >= 187 && v <= 194, green = !lane && Noise.fbm(sd ^ 5, x / 14., z / 14.) > .62;
                for (int y = Math.min(t, s.g - 1); y < s.g; y++) if (v < LAND + 2 || u < 2 || u >= W - 2 || y > t) w.set(x, y, z, (v < LAND + 2 || u < 2 || u >= W - 2 ? wall : rock).at(sd, x, y, z));
                boolean mark = u == 113 && v % 6 < 3;
                w.set(x, s.g, z, green ? B.s(Noise.n2(sd, x, z) < .7 ? "grass_block" : "coarse_dirt") : mark ? B.s("white_concrete") : (lane ? road : slab).at(sd, x, s.g, z));
                double n = Noise.n2(sd ^ 8, x * 1.7, z * 1.7);
                if (green && n > .5) w.set(x, s.g + 1, z, n > .75 ? "fern" : "short_grass");
                l.top[(z & 15) << 4 | x & 15] = s.g;
                continue;
            }
            if (v >= LAND && e <= SLOPE) {
                if (way != null && way.covers(x, z)) continue; // su carretera ya tiene la cota buena
                // tierra: talud tendido; agua: escollera
                if (t < sea - 2) { int y = (int) Math.round(s.g - e * 1.2 + Noise.n2(sd, x / 3., z / 3.) * 3 - 1); for (int k = t + 1; k <= y; k++) w.set(x, k, z, rock.at(sd, x, k, z)); }
                else { double f = Math.max(0, e - 3), q = f * .3 + f * f * .017; int y = (int) Math.round(Math.max(s.g - q, Math.min(s.g + q, t))); MastGen.level(w, l, x, z, y, e < 3, sea); }
                continue;
            }
            if (v >= LAND) continue;
            // dársena: honda delante del muelle y con las orillas en rampa; alrededor del recinto se va perdiendo
            double o = Math.hypot(Math.max(0, Math.max(-u, u - W + 1)), Math.max(0, -v));
            if (o <= SLOPE) {
                int y = (int) Math.round(sea - DEEP + o * .75 + o * o * .02 + (Noise.n2(sd ^ 3, x / 7., z / 7.) - .5) * 3 + (u >= 0 && u < W ? Math.max(0, 6 - (LAND - v)) : 0));
                if (t > y) {
                    l.clear(x, z, Math.max(sea, y + 1));
                    for (int k = y + 1; k < Math.min(sea, t + 1); k++) w.set(x, k, z, "water");
                    w.set(x, y, z, y >= sea - 1 ? "grass_block" : "gravel");
                    l.top[(z & 15) << 4 | x & 15] = t = y;
                }
            }
            // banco de arena bajo el barco hundido
            if (bank && u >= 20 && u < 98 && v >= 4 && v < 25) for (int k = t + 1; k <= sea - 19 + (u - 20) / 6; k++) w.set(x, k, z, "gravel");
            if (!pier) continue;
            l.clear(x, z, s.g + 1);
            w.set(x, s.g, z, slab.at(sd, x, s.g, z)); w.set(x, s.g - 1, z, wall.at(sd, x, 0, z));
            boolean rail = v == 74 || v == 89;
            if (rail && u <= QU) w.set(x, s.g, z, "polished_deepslate");
            if (Math.floorMod(u, 7) < 2 && Math.floorMod(v, 7) < 2) for (int k = t; k < s.g - 1; k++) w.set(x, k, z, wall.at(sd, x, k, z));
            boolean edge = !deck(u - 1, v) && v < LAND || !deck(u + 1, v) || !deck(u, v - 1);
            if (edge && (u + v) % 9 == 0) w.set(x, s.g + 1, z, "polished_blackstone_wall");
            else if (edge && (u + v) % 9 == 4) for (int k = s.g - 2; k > sea - 2; k--) w.set(x, k, z, "black_wool");
        }
        Pieces.of(s, q -> plan(q, s)).draw(w);
        // valla del recinto por tierra, con la puerta en la calle central
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int[] a = s.local(x, z); int u = a[0], v = a[1];
            if (u < 0 || v < LAND || u >= W || v >= D || u > 0 && u < W - 1 && v < D - 1) continue;
            if (v == D - 1 && u >= 106 && u <= 120) { if (u == 106 || u == 120) w.fill(x, s.g + 1, s.g + 4, z, B.s("light_gray_concrete")); continue; }
            if (Noise.n2(sd ^ 11, (u + v) / 6., 1) > .7) continue;
            boolean post = (u + v) % 6 == 0;
            w.fill(x, s.g + 1, s.g + 3, z, B.s(post ? "polished_deepslate_wall" : "createdeco:industrial_iron_mesh_fence|iron_bars"));
        }
    }

    private HarborGen() {}
}
