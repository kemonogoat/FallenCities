package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Edificios públicos de una gran sala: estación de autobuses, juzgado, invernadero y mercado cubierto. El frente queda al norte (z = 0) y la capa g es el suelo. */
final class Halls {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    private static final String RAIL = "createdeco:industrial_iron_bars|iron_bars";

    private Halls() {}

    /** Golpe en la cubierta o en un muro, con sus escombros. */
    private static void hit(Vox v, Rand r, double decay, int x0, int z0, int x1, int z1, int y, String rubble) {
        if (!r.chance(decay * .8)) return;
        for (int k = r.i(1, 2); k > 0; k--) {
            int x = r.i(x0 + 2, x1 - 2), z = r.i(z0 + 3, z1 - 2);
            Finish.blast(v, r, x, y, z, r.d(2.5, 4.5));
            Finish.rubble(v, r, x, z, r.i(2, 3), 2, B.mix(rubble));
        }
        Finish.settle(v, r, .4);
    }

    /* ---------- estación de autobuses ---------- */

    static Vox busStation(Rand r, int w, int d, double decay) {
        int g = 1, H = 5, top = g + 2 * H, x0 = 9, x1 = w - 2, xw = w - 14, z0 = 4, z1 = 24;
        Vox v = new Vox(w, 30, d, g);
        Arch a = new Arch(v, r);
        a.style(r.pick(Arch.CONCRETE[1], Arch.CONCRETE[2], Arch.CONCRETE[3], Arch.BRICK[0]), Arch.F_CONCRETE[0]);
        Rooms m = a.rooms;
        String c = r.pick("red", "blue", "orange", "green");
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix(LaunchControl.ASPHALT), a.seed);
        v.fill(x0 - 1, g, 0, w - 1, g, z1 + 5, B.mix(Civic.PAVE), a.seed);
        for (int z = 2; z < d - 1; z++) if (z % 4 < 2) v.set(4, g, z, "white_concrete");
        // vestíbulo de doble altura, y ala de dos plantas a su derecha
        a.slab(x0, z0, x1, z1, g);
        v.walls(x0, g + 1, z0, x1, top, z1, a.wall, a.seed);
        a.air(x0 + 1, g + 1, z0 + 1, x1 - 1, top, z1 - 1);
        for (int f = 0; f < 2; f++) {
            int y = g + f * H;
            a.facade(xw, z0, x1, z1, y, H);
            a.slab(xw, z0, x1, z1, y);
            v.fill(xw, y + 1, z0 + 1, xw, y + H, z1 - 1, a.inner, a.seed);
            a.air(xw + 1, y + 1, z0 + 1, x1 - 1, y + H - 1, z1 - 1);
            for (int z : new int[]{12, 19}) v.fill(xw + 1, y + 1, z, x1 - 1, y + H - 1, z, a.inner, a.seed);
        }
        a.slab(x0, z0, x1, z1, top);
        for (int f = 0; f < 2; f++) {
            int y = g + f * H;
            a.stairs(x1 - 2, 13, y, H);
            for (int z : new int[]{12, 19}) a.innerDoor(xw + 4, y + 1, z, N);
            m.furnish(f == 0 ? "diner" : "office", xw + 1, z0 + 1, x1 - 1, 11, y + 1, H - 1);
            if (f == 1) m.furnish("meeting", xw + 1, 20, x1 - 1, z1 - 1, y + 1, H - 1);
            else { // consigna
                for (int x = xw + 1; x < x1; x += 2) for (int k = 1; k < 3; k++) v.set(x, g + k, z1 - 1, r.chance(.3) ? B.s("iron_block") : B.f("iron_trapdoor[open=true]", N));
                for (int k = 0; k < 3; k++) m.loot(xw + 2 + k * 4, g + 1, z1 - 1, k == 1 ? "clothes" : "storage", N);
            }
        }
        a.stairHut(x1 - 2, 13, top, H);
        for (int k = 0; k < 2; k++) { v.set(xw, g + 1 + k, 15, B.AIR); v.set(xw, g + 1 + k, 16, B.AIR); }
        m.keepOpen(xw, 15); m.keepOpen(xw, 16);
        for (int z = 13; z < 19; z++) for (int k = 2; k < 4; k++) v.set(xw, g + H + k, z, r.chance(a.broken) ? "air" : "glass_pane"); // oficinas sobre el vestíbulo
        // vidrieras del vestíbulo, a la calle y a los andenes
        int mid = (x0 + xw) / 2;
        for (int x = x0 + 6; x < xw; x++) for (int z : new int[]{z0, z1}) if ((x - x0) % 4 != 1) for (int k = 2; k < 9; k++) v.set(x, g + k, z, k == 5 ? B.s(c + "_concrete") : r.chance(a.broken) ? B.AIR : B.s(a.p.glass()));
        for (int z : new int[]{z0, z1}) {
            v.fill(mid - 3, g + 1, z, mid + 3, g + 4, z, a.trim, a.seed);
            for (int q : new int[]{-2, 1}) for (int k = 0; k < 2; k++) { v.fill(mid + q + k, g + 1, z, mid + q + k, g + 3, z, B.AIR); m.keepOpen(mid + q + k, z); if (r.chance(.6)) v.door(mid + q + k, g + 1, z, "create:framed_glass_door|spruce_door", N, r.chance(.6), k == 1); }
        }
        // taquillas contra la torre, con su cuarto detrás
        v.fill(x0 + 5, g + 1, z0 + 6, x0 + 5, g + 4, z1 - 1, a.inner, a.seed);
        v.fill(x0 + 1, g + 5, z0 + 6, x0 + 5, g + 5, z1 - 1, a.trim, a.seed);
        v.fill(x0 + 1, g + 1, z0 + 6, x0 + 5, g + 4, z0 + 6, a.inner, a.seed);
        a.innerDoor(x0 + 3, g + 1, z0 + 6, N);
        for (int z = z0 + 8; z < z1 - 1; z += 3) { v.set(x0 + 5, g + 1, z, "smooth_quartz"); v.fill(x0 + 5, g + 2, z, x0 + 5, g + 3, z, RAIL); a.sign(x0 + 6, g + 4, z, E, "white", true, "", "TAQUILLA", "" + (z - z0 - 5) / 3); m.chair(x0 + 4, g + 1, z, E); }
        m.loot(x0 + 1, g + 1, z1 - 1, "office", N); m.loot(x0 + 1, g + 1, z1 - 4, "bank", E);
        // sala de espera: bancos, quiosco y panel de salidas
        for (int z = z0 + 4; z < z1 - 3; z += 4) for (int x = x0 + 9; x < xw - 2; x++) if (Math.abs(x - mid) > 1 && r.chance(.85)) { v.set(x, g + 1, z, B.f(m.wood + "_stairs", S)); if (r.chance(.8)) v.set(x, g + 1, z + 1, B.f(m.wood + "_stairs", N)); }
        v.fill(mid - 5, g + 6, z1 - 2, mid + 5, g + 8, z1 - 2, "black_concrete");
        for (int k = 0; k < 11; k += 10) v.fill(mid - 5 + k, g + 9, z1 - 2, mid - 5 + k, top - 1, z1 - 2, "chain|iron_bars");
        String[] to = r.pick(new String[][]{{"COSTA", "PUERTO", "NORTE"}, {"SIERRA", "PRESA", "VALLE"}, {"CENTRO", "MINAS", "FARO"}});
        for (int k = 0; k < 3; k++) for (int y = 0; y < 2; y++) a.sign(mid + 4 - k * 4, g + 6 + y * 2, z1 - 3, N, "orange", true, "", to[(k + y) % 3], String.format("%02d:%02d", 6 + k * 4 + y, r.i(12) * 5), y == 0 ? "CANCELADO" : "ANDEN " + (k + 1));
        for (int x = xw - 5; x < xw; x++) { v.set(x, g + 1, z0 + 4, "smooth_quartz"); } // quiosco
        v.set(xw - 1, g + 1, z0 + 4, B.AIR); m.keepOpen(xw - 1, z0 + 4);
        m.loot(xw - 5, g + 1, z0 + 1, "food", S); m.loot(xw - 3, g + 1, z0 + 1, "shop_mix", S); v.fill(xw - 4, g + 1, z0 + 1, xw - 4, g + 2, z0 + 1, "bookshelf");
        for (int x = x0 + 8; x < xw; x += 6) for (int z = z0 + 6; z < z1; z += 8) if (v.empty(x, top - 1, z)) { v.set(x, top - 1, z, "chain|iron_bars"); v.set(x, top - 2, z, "lantern[hanging=true]"); }
        m.spawner(mid, g + 1, z0 + 11, Mobs.Kind.WALKERS);
        // cubierta: antepecho, rótulo y torre del reloj
        a.parapet(x0, z0, x1, z1, top + 1);
        String t = "ESTACION";
        int tx = x0 + 6 + (x1 - x0 - 6 + Glyphs.width(t)) / 2;
        v.fill(tx - Glyphs.width(t), top + 1, z0, tx + 1, top + 1, z0, c + "_concrete");
        Glyphs.put(v, r, tx, top + 2, z0, N, t, c + "_concrete", decay * .1);
        int th = top + 11;
        v.walls(x0, g + 1, z0, x0 + 5, th, z0 + 5, a.wall, a.seed);
        a.air(x0 + 1, g + 1, z0 + 1, x0 + 4, th - 1, z0 + 4);
        v.fill(x0, th, z0, x0 + 5, th, z0 + 5, a.trim, a.seed);
        v.fill(x0 + 1, th - 7, z0 + 1, x0 + 4, th - 7, z0 + 4, a.floor, a.seed);
        for (int y = g + 1; y < th - 6; y++) v.set(x0 + 1, y, z0 + 1, "ladder[facing=east]");
        v.fill(x0 + 5, g + 1, z0 + 2, x0 + 5, g + 2, z0 + 2, B.AIR);
        m.loot(x0 + 4, th - 6, z0 + 4, "lookout");
        for (Direction f : new Direction[]{N, W, E}) for (int p = 0; p < 4; p++) for (int q = 0; q < 4; q++) {
            boolean rim = (p == 0 || p == 3) && (q == 0 || q == 3), hand = p == 1 && q > 0 && q < 3 || p == 2 && q == 1;
            v.set(f == N ? x0 + 1 + p : f == W ? x0 : x0 + 5, th - 5 + q, f == N ? z0 : z0 + 1 + p, rim ? "smooth_stone" : hand ? "black_concrete" : "white_concrete");
        }
        // andenes: isletas bajo la marquesina y coches en batería
        int a0 = z1 + 2, b0 = z1 + 7, b1 = b0 + 11;
        for (int x = x0 - 2; x <= w - 2; x++) for (int z = a0; z <= b1; z++) if (z % 6 != 0 || r.chance(.96)) v.set(x, g + 6, z, (x + 1) % 6 == 0 ? c + "_concrete" : "smooth_stone_slab[type=top]");
        for (int k = 0, x = x0 + 2; x + 4 < w; k++, x += 6) {
            v.fill(x + 3, g, b0, x + 5, g, b1 - 1, B.mix(Civic.PAVE), a.seed);
            v.fill(x - 1, g, b0, x - 1, g, b1 - 1, "yellow_concrete");
            for (int z : new int[]{b0, b1 - 1}) v.fill(x + 4, g + 1, z, x + 4, g + 5, z, "polished_andesite");
            for (int z = b0 + 3; z < b0 + 7; z++) if (r.chance(.8)) v.set(x + 4, g + 1, z, B.f(m.wood + "_stairs", E));
            if (x + 5 < w && r.chance(.4)) m.loot(x + 4, g + 1, b0 + 8, r.pick("trash", "vehicle", "clothes"));
            v.set(x + 4, g + 4, b0 - 1, c + "_concrete"); a.sign(x + 4, g + 4, b0 - 2, N, "white", true, "", "ANDEN", "" + (k + 1));
            if (r.chance(.72)) Wrecks.park(v, r, Wrecks.bus(r), x, b0, N);
        }
        Wrecks.park(v, r, Wrecks.bus(r), 1, r.i(14, 30), S);
        Wrecks.park(v, r, Wrecks.anyCar(r), x0 + 2, 0, E); Wrecks.park(v, r, Wrecks.anyCar(r), w - 12, 0, W);
        hit(v, r, decay, x0 + 6, z0, xw, z1, top, "smooth_stone*3,cobblestone,gravel");
        return v;
    }

    /* ---------- juzgado ---------- */

    static Vox courthouse(Rand r, int w, int d, double decay) {
        int g = 4, p = g + 3, h = 10, top = p + h, x0 = 2, x1 = w - 3, z0 = 9, z1 = d - 2, zb = 23, ha = w / 2 - 6, hb = w / 2 + 5, H = 5;
        Vox v = new Vox(w, 36, d, g);
        Arch a = new Arch(v, r);
        a.style(r.pick(Arch.DECO[0], Arch.DECO[1], Arch.DECO[2]), Arch.F_DECO[0]);
        Rooms m = a.rooms;
        String st = Arch.stairId(a.p.slab()), col = "quartz_pillar";
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix(Civic.PAVE), a.seed);
        // sótano con celdas y archivo, bajo el vestíbulo; zócalo macizo en el resto
        v.fill(x0, g + 1, 5, x1, p - 1, z1, a.wall, a.seed);
        v.fill(x0, p, 5, x1, p, z1, a.trim, a.seed);
        a.slab(x0 + 1, z0 + 1, x1 - 1, z1 - 1, p);
        int ux0 = ha - 6, ux1 = hb + 6;
        v.fill(ux0, 0, 11, ux1, 0, z1, B.mix("smooth_stone*3,andesite"), a.seed);
        v.walls(ux0, 0, 11, ux1, p - 1, z1, B.mix("stone_bricks*4,cracked_stone_bricks"), a.seed);
        a.air(ux0 + 1, 1, 12, ux1 - 1, p - 1, z1 - 1);
        for (int x = ux0 + 1; x + 4 <= ux1; x += 5) {
            v.fill(x + 4, 1, 24, x + 4, p - 1, z1 - 1, "stone_bricks");
            v.fill(x, 1, 24, Math.min(ux1 - 1, x + 3), p - 1, 24, "iron_bars");
            v.door(x + 1, 1, 24, "iron_door", N, r.chance(.6), false); m.keepOpen(x + 1, 24);
            m.furnish("cell", x, 25, x + 3, z1 - 1, 1, 6);
        }
        m.furnish("library", ux0 + 1, 12, ha + 3, 18, 1, 6);
        m.furnish("storage", hb - 3, 12, ux1 - 1, 18, 1, 6);
        m.loot(ux0 + 1, 1, 21, "police", E); m.loot(ux1 - 1, 1, 21, "police", W);
        m.spawner(w / 2 + 2, 1, 21, Mobs.Kind.WALKERS);
        // muros, vestíbulo con salas a los lados y despachos detrás en dos plantas
        v.walls(x0, p + 1, z0, x1, top, z1, a.wall, a.seed);
        a.air(x0 + 1, p + 1, z0 + 1, x1 - 1, top - 1, z1 - 1);
        for (int x : new int[]{ha, hb}) v.fill(x, p + 1, z0 + 1, x, top - 1, zb, a.inner, a.seed);
        a.slab(x0 + 1, zb, x1 - 1, z1 - 1, p + H);
        a.row(x0 + 1, zb + 1, x1 - 1, z1 - 1, zb, p, H, N, new String[]{"office", "office", "library", "meeting", "bath"});
        v.fill(x0 + 1, p + H + 1, zb, x1 - 1, top - 1, zb, a.inner, a.seed);
        Urban.split(a, r, x0 + 1, zb + 1, x1 - 1, z1 - 1, p + H, H, new String[]{"office", "library", "meeting", "storage"});
        a.slab(ha + 1, 16, hb - 1, zb - 1, p + H);
        v.fill(ha + 1, p + H + 1, 16, hb - 1, p + H + 1, 16, RAIL);
        int sx = hb - 2;
        a.stairs(sx, 17, p, H);
        v.fill(sx - 1, p + H + 1, 18, sx - 1, p + H + 1, 21, RAIL);
        a.innerDoor(w / 2 - 2, p + H + 1, zb, N);
        // bajada al sótano, enfrente de la escalera
        v.fill(ha + 1, 1, zb, ha + 1, p, zb, "stone_bricks");
        for (int y = 1; y <= p; y++) v.set(ha + 1, y, zb - 1, "ladder[facing=north]");
        v.set(ha + 1, p + 1, zb - 1, B.AIR); m.keepOpen(ha + 1, zb - 1);
        // ventanales altos
        for (int x = x0 + 3; x < x1 - 1; x += 4) if (x < ha - 1 || x > hb) for (int q = 0; q < 2; q++) for (int k = 2; k < 8; k++) if (x + q != ha && x + q != hb) v.set(x + q, p + k, z0, r.chance(a.broken) ? B.AIR : B.s(a.p.glass()));
        for (int z = z0 + 3; z < z1 - 1; z += 4) for (int x : new int[]{x0, x1}) for (int k = 2; k < 9; k++) if (k != 5 && z != zb) v.set(x, p + k, z, r.chance(a.broken) ? B.AIR : B.s(a.p.glass()));
        for (int x = x0 + 3; x < x1 - 1; x += 5) for (int f = 0; f < 2; f++) for (int k = 2; k < 4; k++) v.set(x, p + f * H + k, z1, r.chance(a.broken) ? B.AIR : B.s(a.p.glass()));
        // puertas: la de la calle y las de las salas
        v.fill(w / 2 - 3, p + 1, z0, w / 2 + 2, p + 6, z0, a.trim, a.seed);
        for (int k = 0; k < 4; k++) { int x = w / 2 - 2 + k; v.fill(x, p + 1, z0, x, p + 4, z0, B.AIR); m.keepOpen(x, z0); if (k > 0 && k < 3) v.door(x, p + 1, z0, "dark_oak_door", N, r.chance(.7), k == 2); }
        for (int x : new int[]{ha, hb}) { v.fill(x, p + 1, 12, x, p + 3, 13, B.AIR); m.keepOpen(x, 12); m.keepOpen(x, 13); }
        a.sign(ha + 1, p + 4, 13, E, "yellow", true, "", "SALA 1"); a.sign(hb - 1, p + 4, 13, W, "yellow", true, "", "SALA 2");
        for (int z = z0 + 1; z < 16; z++) for (int x = w / 2 - 1; x <= w / 2; x++) if (r.chance(.85)) v.set(x, p + 1, z, "red_carpet");
        for (int x : new int[]{ha + 2, hb - 2}) { v.set(x, p + 1, z0 + 1, "chiseled_quartz_block"); v.set(x, p + 2, z0 + 1, "potted_fern"); }
        m.table(ha + 3, p + 1, 19); m.chair(ha + 3, p + 1, 20, N); m.loot(ha + 4, p + 1, 19, "police");
        for (int side = 0; side < 2; side++) court(a, r, side == 0, side == 0 ? x0 + 1 : x1 - 1, p + 1, z0 + 1, zb - 1);
        // pórtico: escalinata, seis columnas, friso y frontón
        int c0 = w / 2 - 14, c1 = w / 2 + 13;
        for (int k = 0; k < 3; k++) { v.fill(c0, g + 1, 2 + k, c1, g + 1 + k, 4, a.trim, a.seed); v.fill(c0, g + 1 + k, 2 + k, c1, g + 1 + k, 2 + k, B.f(st, S)); }
        v.fill(c0, p, 5, c1, p, z0 - 1, B.mix("polished_andesite*3,smooth_stone"), a.seed);
        for (int x : new int[]{c0 - 1, c1 + 1}) { v.fill(x, g + 1, 2, x, p, 5, a.trim, a.seed); v.set(x, p + 1, 3, "lantern"); }
        for (int i = 0; i < 6; i++) {
            int x = c0 + 1 + i * 5;
            v.set(x, p + 1, 5, "chiseled_quartz_block"); v.fill(x, p + 2, 5, x, top - 1, 5, col); v.set(x, top, 5, "chiseled_quartz_block");
            if (r.chance(decay * .3)) { v.fill(x, p + r.i(4, 7), 5, x, top - 2, 5, B.AIR); for (int k = 1; k < 4; k++) if (v.empty(x + k, p + 1, 7)) v.set(x + k, p + 1, 7, "quartz_pillar[axis=x]"); }
        }
        v.fill(x0, top, z0, x1, top, z1, a.trim, a.seed);
        v.fill(c0, top + 1, 4, c1, top + 1, z0, a.trim, a.seed);
        v.fill(c0, top, 6, c1, top, z0 - 1, a.trim, a.seed);
        a.parapet(x0, z0, x1, z1, top + 1);
        v.fill(c0, top + 2, z0, c1, top + 2, z0, a.trim, a.seed);
        for (int k = 0; k < 7; k++) {
            v.fill(c0 + k * 2, top + 2 + k, 5, c1 - k * 2, top + 2 + k, z0, a.wall, a.seed);
            for (int q = 0; q < 2; q++) { String s = a.p.slab() + (q == 0 ? "[type=bottom]" : "[type=top]"); for (int z = 4; z <= z0; z++) { v.set(c0 + k * 2 + q, top + 2 + k, z, s); v.set(c1 - k * 2 - q, top + 2 + k, z, s); } }
        }
        int cx = w / 2;
        v.fill(cx - 1, top + 3, 4, cx, top + 6, 4, "gold_block|yellow_concrete"); v.fill(cx - 5, top + 6, 4, cx + 4, top + 6, 4, "gold_block|yellow_concrete"); // balanza
        for (int q : new int[]{-6, 2}) v.fill(cx + q, top + 4, 4, cx + q + 3, top + 4, 4, "gold_block|yellow_concrete");
        for (int q : new int[]{-5, 4}) v.set(cx + q, top + 5, 4, "chain|iron_bars");
        a.sign(cx - 3, p + 5, z0 - 1, N, "black", false, "", "PALACIO", "DE JUSTICIA"); a.sign(cx + 2, p + 5, z0 - 1, N, "black", false, "", "ABIERTO", "8 - 14 H");
        // cúpula sobre el vestíbulo, con linterna
        double cz = 16.5, mx = w / 2 - .5;
        int R = 5;
        for (int x = (int) mx - R; x <= mx + R + 1; x++) for (int z = 11; z <= 22; z++) {
            double q = Math.hypot(x - mx, z - cz);
            if (q > R + .4) continue;
            v.set(x, top, z, B.AIR);
            boolean rim = q > R - .75;
            if (rim) for (int k = 0; k < 4; k++) v.set(x, top + k, z, k > 0 && k < 3 && (x + z) % 3 != 0 ? r.chance(a.broken) ? B.AIR : B.s(a.p.glass()) : a.trim.first());
            for (int k = 0; k <= R; k++) { double o = Math.sqrt(q * q + k * k); if (o <= R + .4 && o > R - .75) v.set(x, top + 4 + k, z, "waxed_oxidized_cut_copper"); }
        }
        v.fill((int) mx, top + 4 + R, 16, (int) mx + 1, top + 5 + R, 17, "waxed_oxidized_copper"); v.set((int) mx, top + 6 + R, 16, "lightning_rod");
        for (int x : new int[]{1, w - 2}) for (int z = 1; z < 4; z += 3) { v.set(x, g, z, "grass_block"); v.set(x, g + 1, z, "azalea"); }
        hit(v, r, decay, r.chance(.5) ? x0 : hb, z0, r.chance(.5) ? ha : x1, zb, top, "smooth_stone*2,stone_bricks*2,gravel");
        return v;
    }

    /** Sala de vistas: estrado al fondo, jurado a un lado, mesas, barandilla y bancos. x = pared del fondo. */
    private static void court(Arch a, Rand r, boolean west, int x, int y, int z0, int z1) {
        Vox v = a.v;
        Rooms m = a.rooms;
        int o = west ? 1 : -1, mz = (z0 + z1) / 2;
        Direction in = west ? E : W, out = west ? W : E;
        String wd = "dark_oak";
        for (int q = 0; q < 3; q++) v.fill(x + o * q, y, mz - 4, x + o * q, y, mz + 4, wd + "_planks");
        v.fill(x + 3 * o, y, mz - 4, x + 3 * o, y, mz - 4, B.f(wd + "_stairs", out)); v.set(x + 3 * o, y, mz + 4, B.f(wd + "_stairs", out));
        for (int z = mz - 3; z <= mz + 3; z++) v.set(x + 2 * o, y + 1, z, wd + "_planks");
        for (int z = mz - 2; z <= mz + 2; z += 2) v.set(x + o, y + 1, z, B.f(wd + "_stairs", out));
        v.set(x + 2 * o, y + 2, mz, "lectern[facing=" + in.getName() + "]");
        for (int z : new int[]{mz - 4, mz + 4}) { v.fill(x, y + 1, z, x, y + 3, z, wd + "_fence"); v.set(x, y + 4, z, r.pick("red_wool", "blue_wool", "yellow_wool")); }
        v.fill(x, y + 4, mz - 1, x, y + 5, mz + 1, wd + "_planks");
        for (int k = 5; k < 9; k++) if (k != 8 || r.chance(.5)) v.set(x + o * k, y, z0, B.f(wd + "_stairs", N)); // jurado
        v.fill(x + 5 * o, y, z0 + 1, x + 8 * o, y, z0 + 1, wd + "_fence");
        for (int z : new int[]{mz - 2, mz + 2}) { m.table(x + 6 * o, y, z); m.table(x + 6 * o, y, z + 1); m.chair(x + 7 * o, y, z, out); if (r.chance(.6)) m.onTable(x + 6 * o, y + 1, z); }
        for (int z = z0 + 2; z <= z1; z++) if (Math.abs(z - mz) > 0) v.set(x + 9 * o, y, z, wd + "_fence");
        for (int q = 10; q < 14; q += 2) for (int z = z0 + 3; z <= z1; z++) if (z != mz && r.chance(.88)) v.set(x + o * q, y, z, B.f(wd + "_stairs", in));
        m.loot(x, y + 1, mz + 3, "office", in);
        m.loot(x + 5 * o, y, z1, "library", N);
        for (int z : new int[]{mz - 3, mz + 3}) { v.fill(x + 7 * o, y + 7, z, x + 7 * o, y + 8, z, "chain|iron_bars"); v.set(x + 7 * o, y + 6, z, "lantern[hanging=true]"); }
        if (r.chance(.5)) m.spawner(x + 8 * o, y, z1 - 1, Mobs.Kind.WALKERS);
    }

    /* ---------- invernadero ---------- */

    static Vox greenhouse(Rand r, int w, int d, double decay, Theme th) {
        int g = 1, cz = 15, R = 11, base = 6;
        double cx = w / 2 - .5;
        Vox v = new Vox(w, 30, d, g);
        Arch a = new Arch(v, r);
        a.style(Arch.BRICK[0], Arch.F_BRICK[0]);
        Rooms m = a.rooms;
        String rib = r.pick("white_concrete", "waxed_oxidized_cut_copper", "create:industrial_iron_block|light_gray_concrete"), dirt = th == Theme.DRY ? "coarse_dirt" : "grass_block";
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) v.set(x, g, z, Math.abs(x - cx) < 3 && z < 6 || z > 26 ? B.mix(Civic.PAVE).at(a.seed, x, 0, z) : B.s(dirt));
        // alto del vidrio en cada columna: cúpula en el centro y dos naves de cañón
        int[][] top = new int[w][d];
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            double q = Math.hypot(x - cx, z - cz), k = Math.abs(z - cz);
            int t = 0;
            if (x > 1 && x < w - 2 && k <= 7) t = 4 + (int) Math.round(Math.sqrt(Math.max(0, 56 - k * k)) * .8);
            if (q <= R + .4) t = Math.max(t, base + (int) Math.round(Math.sqrt(Math.max(0, (R + .5) * (R + .5) - q * q))));
            top[x][z] = t;
        }
        for (int x = 1; x < w - 1; x++) for (int z = 1; z < d - 1; z++) {
            int t = top[x][z];
            if (t == 0) continue;
            int low = Math.min(Math.min(top[x - 1][z], top[x + 1][z]), Math.min(top[x][z - 1], top[x][z + 1]));
            boolean edge = low == 0;
            v.set(x, g, z, edge ? "stone_bricks" : dirt);
            for (int k = 1; k <= t; k++) {
                if (k < t && k <= low) { v.set(x, g + k, z, B.AIR); continue; }
                boolean dome = Math.hypot(x - cx, z - cz) <= R + .4;
                boolean bar = edge && k == 1 || k == base && edge || (dome ? Math.abs(x - cx) < 1 || Math.abs(z - cz) < .6 || k % 5 == 0 && k > base : (x + 2) % 5 == 0 || z == cz);
                v.set(x, g + k, z, edge && k == 1 ? B.s("bricks") : bar ? B.s(rib) : r.chance(.04 + decay * .2) ? B.AIR : B.s(r.chance(.07) ? "lime_stained_glass" : r.chance(.05) ? "moss_block" : "glass"));
            }
        }
        // linterna de la cúpula
        int apex = g + base + R;
        for (int x = (int) cx - 1; x <= cx + 2; x++) for (int z = cz - 1; z <= cz + 1; z++) v.set(x, apex + 1, z, rib);
        v.fill((int) cx, apex + 2, cz, (int) cx + 1, apex + 3, cz, rib); v.set((int) cx, apex + 4, cz, "lightning_rod");
        // puertas: la principal, y una al final de cada nave
        int cxi = (int) cx, z0 = cz - R;
        v.fill(cxi - 2, g + 1, z0 - 1, cxi + 3, g + 5, z0 + 1, rib); v.fill(cxi - 1, g + 1, z0 - 1, cxi + 2, g + 4, z0 + 2, B.AIR); v.fill(cxi - 1, g, z0 - 1, cxi + 2, g, z0 + 2, "stone_bricks");
        v.door(cxi, g + 1, z0, "create:framed_glass_door|birch_door", N, true, false); v.door(cxi + 1, g + 1, z0, "create:framed_glass_door|birch_door", N, r.chance(.5), true);
        a.sign(cxi + 3, g + 3, z0 - 2, N, "green", true, "", "JARDIN", "BOTANICO");
        for (int x : new int[]{2, w - 3}) { v.fill(x, g + 1, cz - 1, x, g + 3, cz + 1, rib); v.fill(x, g + 1, cz, x, g + 2, cz, B.AIR); v.set(x, g, cz, "stone_bricks"); }
        // caminos, estanque y bancales
        for (int x = 3; x < w - 3; x++) for (int z = 3; z < d - 3; z++) {
            if (top[x][z] == 0 || !v.empty(x, g + 1, z)) continue;
            double q = Math.hypot(x - cx, z - cz);
            boolean dome = q <= R + .4;
            if (dome && q < 3.6) { if (q < 2.8) { v.set(x, g - 1, z, "clay"); v.set(x, g, z, "water"); if (r.chance(.3)) v.set(x, g + 1, z, "lily_pad"); } else v.set(x, g, z, "chiseled_stone_bricks"); continue; }
            boolean path = dome ? q < 5.6 || Math.abs(x - cx) < 1.5 || Math.abs(z - cz) < 1.5 : Math.abs(z - cz) < 1.5;
            if (path) { v.set(x, g, z, r.chance(.12) ? "mossy_stone_bricks" : r.chance(.1) ? "gravel" : "stone_bricks"); continue; }
            v.set(x, g, z, r.chance(.6) ? "podzol" : "rooted_dirt");
            double k = r.d();
            String s = k < .22 ? "fern" : k < .32 ? "azalea" : k < .4 ? "flowering_azalea" : k < .5 ? r.pick("blue_orchid", "allium", "orange_tulip", "oxeye_daisy") : k < .56 ? "jungle_leaves[persistent=true]" : k < .6 ? "potted_cactus" : null;
            if (s != null && !(s.equals("potted_cactus") && th == Theme.DRY)) v.set(x, g + 1, z, s);
        }
        for (int[] t : new int[][]{{cxi - 6, cz - 5}, {cxi + 7, cz - 5}, {cxi - 6, cz + 5}, {cxi + 7, cz + 5}}) { // palmeras bajo la cúpula
            int n = r.i(6, 9);
            v.fill(t[0], g + 1, t[1], t[0], g + n, t[1], "jungle_log"); v.set(t[0], g, t[1], "rooted_dirt");
            for (int k = -3; k <= 3; k++) for (int q = 0; q < 2; q++) { int x = t[0] + (q == 0 ? k : 0), z = t[1] + (q == 0 ? 0 : k), y = g + n + (Math.abs(k) > 2 ? 0 : 1); if (v.empty(x, y, z)) v.set(x, y, z, "jungle_leaves[persistent=true]"); }
        }
        for (int x = 7; x < w - 6; x += 5) if (Math.abs(x - cx) > R + 2) for (int z : new int[]{cz - 4, cz + 4}) { // arbolitos y mesas de cultivo de las naves
            if (r.chance(.5)) { v.fill(x, g + 1, z, x, g + r.i(3, 4), z, "oak_log"); for (int p = -1; p <= 1; p++) for (int q = -1; q <= 1; q++) for (int k = 4; k < 6; k++) if (v.empty(x + p, g + k, z + q)) v.set(x + p, g + k, z + q, r.pick("oak_leaves[persistent=true]", "azalea_leaves[persistent=true]")); }
            else for (int p = -1; p <= 1; p++) { v.set(x + p, g + 1, z, "composter"); v.set(x + p, g + 2, z, r.pick("potted_fern", "potted_blue_orchid", "potted_azalea_bush", "potted_red_mushroom")); }
        }
        // pasarela alta de la cúpula
        int y = g + base + 1;
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            double q = Math.hypot(x - cx, z - cz);
            if (q > R - 1.2 || q < R - 4.2) continue;
            if (q > R - 3.2) v.set(x, y, z, "createdeco:industrial_iron_catwalk[bottom=true]|smooth_stone_slab"); else if (v.empty(x, y + 1, z)) { v.set(x, y, z, rib); v.set(x, y + 1, z, RAIL); }
        }
        int lx = cxi - 3, lz = cz + R - 2;
        while (Math.hypot(lx - cx, lz - cz) > R - 1.6) lz--;
        v.fill(lx, g + 1, lz + 1, lx, y, lz + 1, rib);
        for (int k = g + 1; k <= y; k++) v.set(lx, k, lz, "ladder[facing=north]");
        v.set(lx, y + 1, lz, B.AIR); v.set(lx, g + 1, lz - 1, B.AIR);
        m.loot(cxi + 4, y + 1, cz + 7, "lookout");
        // caseta de jardineros detrás
        int hx0 = cxi - 6, hx1 = cxi + 7, hz0 = 26, hz1 = d - 1;
        v.fill(hx0, g, hz0, hx1, g, hz1, "polished_andesite");
        v.walls(hx0, g + 1, hz0, hx1, g + 4, hz1, a.wall, a.seed); a.air(hx0 + 1, g + 1, hz0 + 1, hx1 - 1, g + 4, hz1 - 1);
        v.fill(cxi, g + 1, 25, cxi + 1, g + 3, hz0, B.AIR); v.fill(cxi, g, 25, cxi + 1, g, hz0, "stone_bricks"); m.keepOpen(cxi, hz0); m.keepOpen(cxi + 1, hz0);
        v.fill(hx0, g + 5, hz0, hx1, g + 5, hz1, a.p.slab());
        for (int x = hx0 + 2; x < hx1; x += 4) v.set(x, g + 2, hz1, "glass_pane");
        for (int k = 0; k < 2; k++) v.set(hx1, g + 1 + k, hz0 + 2, B.AIR);
        m.keepOpen(hx1, hz0 + 2);
        m.loot(hx0 + 1, g + 1, hz1 - 1, "farm", N); m.loot(hx0 + 3, g + 1, hz1 - 1, "tools", N); m.loot(hx1 - 1, g + 1, hz1 - 1, "farm", N); m.loot(hx0 + 1, g + 1, hz0 + 1, "camp", S);
        m.furnish("workshop", hx0 + 1, hz0 + 1, hx1 - 1, hz1 - 1, g + 1, 4);
        m.spawner(cxi - 5, g + 1, cz, Mobs.Kind.WALKERS); if (r.chance(.6)) m.spawner(w - 8, g + 1, cz + 1, Mobs.Kind.SPECIAL);
        for (int x : new int[]{4, w - 5}) for (int z : new int[]{3, d - 4}) Homes.tree(v, r, x, g + 1, z, th);
        for (int k : new int[]{-5, 6}) v.set(cxi + k, g + 1, 1, B.f("spruce_stairs", S));
        if (r.chance(decay)) { Finish.blast(v, r, r.pick(9, w - 10), g + 9, cz, r.d(2.5, 4)); Finish.settle(v, r, .2); } // un tramo de nave, hundido
        return v;
    }

    /* ---------- mercado cubierto ---------- */

    static Vox market(Rand r, int w, int d, double decay) {
        int g = 1, H = 5, x0 = 1, x1 = w - 2, z0 = 4, z1 = d - 3, n0 = 8, n1 = w - 9, zr = z1 - 8, wall = 7, eave = 11;
        double mx = w / 2 - .5, half = (n1 - n0) / 2.0;
        Vox v = new Vox(w, 28, d, g);
        Arch a = new Arch(v, r);
        a.style(r.pick(Arch.BRICK[0], Arch.BRICK[2], Arch.BRICK[3], Arch.BRICK[5]), Arch.F_BRICK[1]);
        Rooms m = a.rooms;
        String iron = r.pick("green_terracotta", "waxed_oxidized_cut_copper", "create:industrial_iron_block|gray_concrete"), awn = r.pick("red", "green", "blue");
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix(Civic.PAVE), a.seed);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) v.set(x, g, z, (x + z) % 2 == 0 ? "polished_andesite" : r.chance(.1) ? "cracked_stone_bricks" : "polished_diorite");
        v.walls(x0, g + 1, z0, x1, g + wall, z1, a.wall, a.seed);
        a.air(x0 + 1, g + 1, z0 + 1, x1 - 1, g + wall, z1 - 1);
        // naves bajas, de chapa; la central, alta, con ventanas corridas y bóveda
        for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) if (x < n0 || x > n1) v.set(x, g + wall + 1, z, z == z0 || z == z1 || x == x0 || x == x1 ? B.s(a.p.trim()) : z % 6 == 0 && x != n0 - 1 && x != n1 + 1 ? r.chance(.3) ? B.AIR : B.s("glass") : B.s("smooth_stone"));
        for (int z = z0; z <= z1; z++) for (int x : new int[]{n0, n1}) for (int k = wall; k <= eave; k++) v.set(x, g + k, z, k < wall + 2 || k == eave || (z - z0) % 5 == 0 ? B.s(iron) : r.chance(a.broken) ? B.AIR : B.s("glass_pane"));
        for (int x = n0; x <= n1; x++) {
            int t = eave + 1 + (int) Math.round(Math.sqrt(Math.max(0, 1 - Math.pow((x - mx) / (half + .5), 2))) * 5), lo = t;
            for (int q : new int[]{x - 1, x + 1}) if (q >= n0 && q <= n1) lo = Math.min(lo, eave + 1 + (int) Math.round(Math.sqrt(Math.max(0, 1 - Math.pow((q - mx) / (half + .5), 2))) * 5));
            for (int z = z0; z <= z1; z++) for (int k = Math.min(lo + 1, t); k <= t; k++) v.set(x, g + k, z, (z - z0) % 5 == 0 ? B.s(iron) : Math.abs(x - mx) < 4 ? r.chance(.15 + decay * .3) ? B.AIR : B.s("glass") : B.s("waxed_weathered_cut_copper"));
            for (int z : new int[]{z0, z1}) for (int k = 1; k < t; k++) { // hastiales con su abanico de vidrio
                double q = Math.hypot(x - mx, (k - 6) * 1.0);
                boolean fan = k > 6 && q < half - .8, rib = Math.abs(x - mx) < 1 || Math.abs(Math.abs(x - mx) - (k - 6)) < .8 || q < 2;
                v.set(x, g + k, z, fan ? rib ? B.s(iron) : r.chance(a.broken) ? B.AIR : B.s("glass_pane") : a.wall.at(a.seed, x, k, z));
            }
        }
        for (int z = z0 + 5; z < zr; z += 5) for (int x : new int[]{n0, n1}) { v.set(x, g + 1, z, "polished_andesite"); v.fill(x, g + 2, z, x, g + wall, z, iron); }
        for (int z = z0 + 5; z < z1; z += 5) { v.fill(n0 + 1, g + eave, z, n1 - 1, g + eave, z, RAIL); if (r.chance(.7)) { v.set((int) mx, g + eave - 1, z, "chain|iron_bars"); v.set((int) mx, g + eave - 2, z, "lantern[hanging=true]"); } }
        // puertas: tres arcos al frente, uno atrás y uno a cada lado
        for (int c : new int[]{w / 2 - 6, w / 2 - 2, w / 2 + 2}) { v.fill(c, g + 1, z0, c + 3, g + 4, z0, a.trim, a.seed); v.fill(c + 1, g + 1, z0, c + 2, g + 3, z0, B.AIR); m.keepOpen(c + 1, z0); m.keepOpen(c + 2, z0); }
        v.fill(w / 2 - 6, g + 4, z0, w / 2 + 5, g + 5, z0, a.trim, a.seed);
        String t = "MERCADO";
        int gw = Glyphs.width(t), tx = w / 2 + gw / 2;
        v.fill(tx - gw - 1, g + 5, z0 - 1, tx + 1, g + 5, z0 - 1, iron); v.fill(tx - gw - 1, g + 11, z0 - 1, tx + 1, g + 11, z0 - 1, iron);
        v.fill(tx - gw - 1, g + 6, z0 - 1, tx + 1, g + 10, z0 - 1, "white_concrete"); Glyphs.put(v, r, tx, g + 6, z0 - 1, N, t, awn + "_concrete", decay * .08);
        for (int x = x0 + 1; x < x1; x += 1) if (x < tx - gw - 1 || x > tx + 1) v.set(x, g + 4, z0 - 1, x % 2 == 0 ? awn + "_wool" : "white_wool");
        // tiendas de las naves bajas, abiertas a la central con su mostrador
        String[] kinds = {"fish", "meat", "fruit", "bread", "flower", "cheese", "spice", "fish", "meat", "fruit"};
        for (int side = 0; side < 2; side++) for (int z = z0 + 1; z + 4 < zr; z += 5) {
            int in = side == 0 ? n0 - 1 : n1 + 1, back = side == 0 ? x0 + 1 : x1 - 1;
            boolean gate = z == z0 + 16;
            v.fill(Math.min(in, back), g + 1, z + 4, Math.max(in, back), g + wall, z + 4, a.inner, a.seed);
            if (gate) { v.fill(side == 0 ? x0 : x1, g + 1, z + 1, side == 0 ? x0 : x1, g + 3, z + 2, B.AIR); m.keepOpen(side == 0 ? x0 : x1, z + 1); continue; }
            stall(a, r, r.pick(kinds), side == 0, in, back, z, z + 3, g + 1);
        }
        // puestos sueltos en el centro
        for (int z = z0 + 5; z + 3 < zr; z += 6) for (int x : new int[]{n0 + 3, n1 - 5}) {
            if (r.chance(.12)) { Finish.rubble(v, r, x + 1, z + 1, 2, 1, B.mix("spruce_planks*2,cobblestone,gravel")); continue; }
            String c = r.pick("red", "green", "blue", "yellow", "orange");
            for (int p = 0; p < 3; p++) for (int q = 0; q < 3; q++) {
                if (p != 1 || q != 1) { if (p != 1 || q != 2) v.set(x + p, g + 1, z + q, (p + q) % 2 == 0 ? "spruce_planks" : r.pick("composter", "hay_block", "spruce_slab[type=top]", "melon", "carved_pumpkin")); }
                if (r.chance(.88)) v.set(x + p, g + 4, z + q, p % 2 == 0 ? c + "_wool" : "white_wool");
            }
            for (int p = 0; p < 3; p += 2) for (int q = 0; q < 3; q += 2) v.fill(x + p, g + 2, z + q, x + p, g + 3, z + q, "spruce_fence");
            if (r.chance(.55)) m.loot(x + 1, g + 1, z, r.pick("food", "farm", "kitchen", "shop_mix"), N);
        }
        // cuerpo del fondo: bar y almacenes abajo, oficinas arriba con vistas a la nave
        a.slab(x0 + 1, zr, x1 - 1, z1 - 1, g + H);
        v.fill(x0 + 1, g + 1, zr, x1 - 1, g + H, zr, a.inner, a.seed);
        int pas = w / 2 - 2;
        for (int x : new int[]{pas - 1, pas + 4}) v.fill(x, g + 1, zr + 1, x, g + H - 1, z1 - 1, a.inner, a.seed);
        v.fill(pas, g + 1, zr, pas + 3, g + 3, zr, B.AIR);
        v.fill(pas + 1, g + 1, z1, pas + 2, g + 3, z1, B.AIR); m.keepOpen(pas + 1, z1); m.keepOpen(pas + 2, z1);
        a.innerDoor(pas - 1, g + 1, zr + 1, W); a.innerDoor(pas + 4, g + 1, zr + 1, E);
        m.furnish("diner", x0 + 1, zr + 1, pas - 2, z1 - 1, g + 1, H - 1);
        m.furnish("storage", pas + 5, zr + 1, x1 - 1, z1 - 1, g + 1, H - 1);
        a.stairs(pas, zr + 2, g, H);
        v.fill(x0 + 1, g + H + 1, zr, x1 - 1, g + H + 1, zr, a.trim, a.seed);
        for (int x = x0 + 1; x < x1; x++) for (int k = 2; k < 4; k++) if (x < n0 || x > n1) v.set(x, g + H + k, zr, k == 2 ? r.chance(a.broken) ? "air" : "glass_pane" : "air"); else v.set(x, g + H + k, zr, x % 4 == 0 ? iron : r.chance(a.broken) ? "air" : "glass_pane");
        for (int x : new int[]{n0 + 1, n1 - 1}) v.fill(x, g + H + 1, zr + 1, x, g + eave, z1 - 1, a.inner, a.seed);
        a.innerDoor(n0 + 1, g + H + 1, zr + 2, W); a.innerDoor(n1 - 1, g + H + 1, zr + 2, E);
        m.furnish("storage", x0 + 1, zr + 1, n0, z1 - 1, g + H + 1, 3);
        m.furnish("office", n1, zr + 1, x1 - 1, z1 - 1, g + H + 1, 3);
        m.furnish("office", pas + 3, zr + 1, n1 - 2, z1 - 1, g + H + 1, 4);
        m.spawner(w / 2, g + 1, z0 + 14, Mobs.Kind.WALKERS); if (r.chance(.6)) m.spawner(w / 2 - 1, g + 1, zr - 4, Mobs.Kind.SPECIAL);
        for (int k = 0; k < 4; k++) { int x = r.i(1, w - 4), z = r.i(0, 1); if (v.empty(x, g + 1, z)) v.set(x, g + 1, z, r.pick("composter", "hay_block", "spruce_slab")); }
        Wrecks.park(v, r, Wrecks.truck(r, 1), r.i(1, 8), 0, r.pick(E, W));
        hit(v, r, decay, n0, z0, n1, zr, g + eave + 4, "waxed_weathered_cut_copper,cobblestone*2,gravel");
        return v;
    }

    /** Una tienda del mercado: mostrador con género y toldo hacia la nave, cámara y barriles detrás. */
    private static void stall(Arch a, Rand r, String kind, boolean west, int in, int back, int z0, int z1, int y) {
        Vox v = a.v;
        Rooms m = a.rooms;
        int o = west ? -1 : 1;
        String[] goods = switch (kind) {
            case "fish" -> new String[]{"packed_ice", "blue_ice", "snow_block", "light_blue_concrete"};
            case "meat" -> new String[]{"red_terracotta", "smooth_quartz", "pink_terracotta", "smooth_quartz"};
            case "fruit" -> new String[]{"melon", "pumpkin", "hay_block", "composter"};
            case "bread" -> new String[]{"hay_block", "stripped_oak_wood", "smoker[facing=" + (west ? "east" : "west") + "]", "bookshelf"};
            case "flower" -> new String[]{"moss_block", "flowering_azalea_leaves[persistent=true]", "azalea_leaves[persistent=true]", "composter"};
            case "cheese" -> new String[]{"yellow_terracotta", "honeycomb_block", "smooth_quartz", "stripped_birch_wood"};
            default -> new String[]{"orange_terracotta", "brown_terracotta", "red_terracotta", "composter"};
        };
        String c = switch (kind) { case "fish" -> "light_blue"; case "meat" -> "red"; case "fruit" -> "lime"; case "bread" -> "orange"; case "flower" -> "pink"; case "cheese" -> "yellow"; default -> "purple"; };
        String name = switch (kind) { case "fish" -> "PESCADERIA"; case "meat" -> "CARNICERIA"; case "fruit" -> "FRUTERIA"; case "bread" -> "PANADERIA"; case "flower" -> "FLORES"; case "cheese" -> "QUESOS"; default -> "ESPECIAS"; };
        for (int z = z0; z <= z1; z++) {
            if (z < z1) v.set(in, y, z, r.pick(goods)); else m.keepOpen(in, z);
            v.set(in, y + 3, z, z % 2 == 0 ? c + "_wool" : "white_wool");
            v.set(in, y + 4, z, c + "_concrete");
        }
        a.sign(in - o, y + 4, (z0 + z1) / 2, west ? E : W, "black", true, "", name);
        for (int z = z0; z < z1; z++) if (r.chance(.7)) v.set(back, y, z, r.pick(goods));
        if (kind.equals("meat")) for (int z = z0; z <= z1; z += 2) { v.fill(back - 2 * o, y + 5, z, back - 2 * o, y + 6, z, "chain|iron_bars"); v.set(back - 2 * o, y + 4, z, "red_terracotta"); }
        m.loot(back, y, z1, kind.equals("fruit") || kind.equals("flower") ? "farm" : r.pick("food", "kitchen"), west ? E : W);
        if (r.chance(.4)) m.loot(back, y, z0, "storage", west ? E : W);
    }
}
