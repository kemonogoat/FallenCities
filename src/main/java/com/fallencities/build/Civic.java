package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Edificios singulares: servicios, industria, ocio y espacios abiertos. */
final class Civic {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    static final String ASPHALT = "gray_concrete*5,cyan_terracotta*2,cobbled_deepslate,tuff,gravel";
    static final String PAVE = "smooth_stone*4,andesite*2,stone,cobblestone";

    private Civic() {}

    /** Bloque genérico de varias plantas con núcleo central; devuelve la altura de la cubierta. */
    private static int block(Arch a, Rand r, int x0, int z0, int x1, int z1, int floors, int H, String ground, String[] types) {
        Vox v = a.v;
        int g = v.g, L = Arch.stairLen(H), cx = (x0 + x1) / 2 - 1, cz = (z0 + z1) / 2 - L / 2, kx0 = cx - 1, kz0 = cz - 1, kx1 = cx + 2, kz1 = cz + L;
        for (int f = 0; f < floors; f++) {
            int y = g + f * H;
            a.slab(x0, z0, x1, z1, y);
            a.air(x0 + 1, y + 1, z0 + 1, x1 - 1, y + H - 1, z1 - 1);
            if (f == 0) Urban.ground(a, x0, z0, x1, z1, y, H); else a.facade(x0, z0, x1, z1, y, H);
            v.walls(kx0, y + 1, kz0, kx1, y + H - 1, kz1, a.inner, a.seed);
            a.air(cx, y + 1, cz, cx + 1, y + H - 1, kz1 - 1);
            if (f > 0) a.stairs(cx, cz, y - H, H);
            a.stairs(cx, cz, y, H);
            a.innerDoor(cx, y + 1, kz0, N);
            if (f == 0) {
                a.rooms.furnish(ground, x0 + 1, z0 + 1, x1 - 1, kz0 - 3, y + 1, H - 1);
                a.rooms.hall(x0 + 2, z0 + 3, kx0 - 2, kz1 + 2, y + 1, H - 1);
                a.rooms.hall(kx1 + 2, z0 + 3, x1 - 2, kz1 + 2, y + 1, H - 1);
                int sz = kz1 + 3;
                if (z1 - sz >= 3) a.row(x0 + 1, sz + 1, x1 - 1, z1 - 1, sz, y, H, N, types);
            } else a.plan(x0 + 1, z0 + 1, x1 - 1, z1 - 1, kx0, kz0, kx1, kz1, y, H, types);
            if (f > 0 && r.chance(.3)) a.rooms.spawner(x0 + 2, y + 1, kz0 - 1, Mobs.Kind.WALKERS);
        }
        int top = g + floors * H;
        a.slab(x0, z0, x1, z1, top);
        a.parapet(x0, z0, x1, z1, top + 1);
        a.air(cx, top, cz + 1, cx + 1, top, kz1 - 1);
        a.stairs(cx, cz, top - H, H);
        a.stairHut(cx, cz, top, H);
        return top;
    }

    private static void damage(Vox v, Rand r, double decay, int x0, int z0, int x1, int z1, int top, String rubble) {
        if (!r.chance(decay * .7)) return;
        int h = top - v.g;
        if (r.chance(.35)) Finish.shear(v, r, v.g + h * r.d(.8, 1.1), h * r.d(.4, .75), r.d(-1, 1), r.d(-1, 1) + .01, x0 - 1, z0 - 1, x1 + 1, z1 + 1);
        else for (int k = 0; k < 1 + r.i(3); k++) Finish.blast(v, r, r.i(x0, x1), v.g + h * r.d(.4, 1), r.chance(.5) ? z0 : z1, r.d(3, 6));
        Finish.settle(v, r, .5);
        for (int k = 0; k < 2; k++) Finish.rubble(v, r, r.i(x0, x1), r.chance(.6) ? Math.max(1, z0 - 1) : r.i(z0, z1), r.i(3, 5), r.i(2, 4), B.mix(rubble + "*2,cobblestone*2,gravel,stone"));
    }

    static Vox hospital(Rand r, int w, int d, double decay) {
        int floors = r.i(4, 6), H = 5;
        Vox v = new Vox(w, 1 + floors * H + 14, d, 1);
        Arch a = new Arch(v, r);
        a.broken = .3 + decay * .3;
        a.style(Arch.CONCRETE[1], Arch.F_CONCRETE[0]);
        a.rooms.color = "white";
        v.fill(0, 1, 0, w - 1, 1, d - 1, B.mix(PAVE), a.seed);
        int x0 = 2, x1 = w - 3, z0 = 9, z1 = d - 3;
        v.fill(0, 1, 1, w - 1, 1, 7, B.mix(ASPHALT), a.seed);
        int top = block(a, r, x0, z0, x1, z1, floors, H, "lobby", Urban.HOSPITAL);
        // cruz roja
        int m = (x0 + x1) / 2, cy = top - 4;
        for (int k = -3; k <= 3; k++) { v.fill(m + k, cy - 1, z0 - 1, m + k, cy + 1, z0 - 1, "red_concrete"); v.fill(m - 1, cy + k, z0 - 1, m + 1, cy + k, z0 - 1, "red_concrete"); }
        a.sign(m, 5, z0 - 2, N, "red", true, "", "HOSPITAL", "URGENCIAS");
        // helipuerto
        int hx = x0 + 6, hz = z1 - 6;
        if (hx + 5 < m - 2) for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) { double q = Math.hypot(x, z); if (q < 4.6) v.set(hx + x, top + 1, hz + z, q > 3.6 ? "yellow_carpet" : (Math.abs(x) == 2 && Math.abs(z) < 3 || z == 0 && Math.abs(x) < 3) ? "white_carpet" : "gray_carpet"); }
        a.roof(m + 4, z0 + 1, x1 - 1, z1 - 1, top + 1);
        Wrecks.park(v, r, Wrecks.car(r, 2), 3, 1, r.pick(E, W));
        Wrecks.park(v, r, Wrecks.car(r, 2), w - 10, 3, r.pick(E, W));
        for (int k = 0; k < 5; k++) { int x = r.i(2, w - 3), z = 8; if (v.empty(x, 2, z)) { a.rooms.color = "white"; v.set(x, 2, z, r.pick("white_wool", "white_carpet", "iron_bars", "barrel")); } }
        if (r.chance(.8)) a.rooms.spawner(m - 3, 2, z0 + 3, Mobs.Kind.INFECTED_LAB);
        damage(v, r, decay, x0, z0, x1, z1, top, "white_concrete");
        return v;
    }

    static Vox school(Rand r, int w, int d, double decay, Theme th) {
        int floors = r.i(2, 3), H = 5;
        Vox v = new Vox(w, 1 + floors * H + 10, d, 1);
        Arch a = new Arch(v, r);
        a.style(r.pick(Arch.BRICK[0], Arch.BRICK[5], Arch.CONCRETE[6]), Arch.F_BRICK[2]);
        int x0 = 2, x1 = w - 3, z1 = d - 2, z0 = Math.max(6, d - 26);
        v.fill(0, 1, 0, w - 1, 1, z0 - 1, B.mix(PAVE), a.seed);
        int top = block(a, r, x0, z0, x1, z1, floors, H, "lobby", new String[]{"class", "class", "class", "library", "bath", "office", "lab"});
        a.sign((x0 + x1) / 2, 5, z0 - 2, N, "white", true, "", "ESCUELA", "N. " + r.i(1, 80));
        if (z0 > 14) { court(v, a, r, 2, 2, Math.min(w - 4, 20), z0 - 5); Wrecks.park(v, r, Wrecks.bus(r), w - 5, 1, N); }
        a.roof(x0 + 1, z0 + 1, x1 - 1, z1 - 1, top + 1);
        if (r.chance(.8)) a.rooms.spawner(x0 + 3, 2, z0 + 3, Mobs.Kind.WALKERS);
        damage(v, r, decay, x0, z0, x1, z1, top, "bricks");
        return v;
    }

    /** Pista de baloncesto. */
    private static void court(Vox v, Arch a, Rand r, int x0, int z0, int w, int d) {
        int x1 = x0 + w - 1, z1 = z0 + d - 1, g = v.g;
        v.fill(x0, g, z0, x1, g, z1, B.mix("green_terracotta*4,green_concrete,moss_block"), a.seed);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if ((x == x0 || x == x1 || z == z0 || z == z1 || x == (x0 + x1) / 2) && r.chance(.85)) v.set(x, g, z, "white_concrete");
        for (int x : new int[]{x0, x1}) { int z = (z0 + z1) / 2; v.fill(x, g + 1, z, x, g + 3, z, "polished_blackstone_wall"); v.fill(x, g + 4, z - 1, x, g + 5, z + 1, "white_concrete"); v.set(x + (x == x0 ? 1 : -1), g + 4, z, "hopper"); }
    }

    static Vox police(Rand r, int w, int d, double decay) {
        int H = 5, floors = 3;
        Vox v = new Vox(w, 6 + floors * H + 10, d, 6);
        Arch a = new Arch(v, r);
        a.style(new Arch.Pal("light_gray_concrete", "blue_concrete", "gray_stained_glass_pane", "polished_andesite", "white_concrete", "polished_andesite_slab"), Arch.F_CONCRETE[0]);
        int g = v.g, x0 = 1, x1 = w - 2, z0 = 6, z1 = d - 2;
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix(PAVE), a.seed);
        v.fill(0, g, 1, w - 1, g, 4, B.mix(ASPHALT), a.seed);
        int top = block(a, r, x0, z0, x1, z1, floors, H, "lobby", new String[]{"office", "office", "armory", "meeting", "storage", "bath"});
        a.sign((x0 + x1) / 2, g + 4, z0 - 2, N, "blue", true, "", "POLICIA");
        // calabozos en el sótano
        v.fill(x0, 0, z0, x1, 0, z1, "smooth_stone");
        v.walls(x0, 0, z0, x1, g - 1, z1, B.mix("stone_bricks*3,cracked_stone_bricks"), a.seed);
        a.air(x0 + 1, 1, z0 + 1, x1 - 1, g - 1, z1 - 1);
        for (int k = 1; k <= g; k++) { v.set(x1 - 1, k, z1 - 1, "ladder[facing=north]"); }
        a.rooms.keepOpen(x1 - 1, z1 - 1);
        a.air(x1 - 2, g + 1, z1 - 2, x1 - 1, g + 2, z1 - 1);
        for (int x = x0 + 1; x + 3 < x1; x += 5) for (int side = 0; side < 2; side++) {
            int za = side == 0 ? z0 + 1 : z1 - 4, zb = za + 3, zf = side == 0 ? zb : za;
            if (side == 1 && x + 5 >= x1) continue;
            v.fill(x + 4, 1, za, x + 4, g - 1, zb, "stone_bricks");
            v.fill(x, 1, zf, x + 3, g - 1, zf, "iron_bars");
            v.door(x + 1, 1, zf, "iron_door", side == 0 ? N : S, r.chance(.5), false);
            a.rooms.keepOpen(x + 1, zf);
            a.rooms.furnish("cell", x, side == 0 ? za : za + 1, x + 3, side == 0 ? zb - 1 : zb, 1, g - 1);
        }
        a.rooms.spawner((x0 + x1) / 2, 1, (z0 + z1) / 2, Mobs.Kind.WALKERS);
        a.rooms.loot(x0 + 2, 1, (z0 + z1) / 2, "police");
        a.roof(x0 + 1, z0 + 1, x1 - 1, z1 - 1, top + 1);
        Wrecks.park(v, r, Wrecks.car(r, 1), 2, 1, E);
        if (w > 18) Wrecks.park(v, r, Wrecks.car(r, 1), w - 9, 1, W);
        damage(v, r, decay, x0, z0, x1, z1, top, "light_gray_concrete");
        return v;
    }

    static Vox fire(Rand r, int w, int d, double decay) {
        Vox v = new Vox(w, 24, d, 1);
        Arch a = new Arch(v, r);
        a.style(new Arch.Pal("createdeco:scarlet_bricks|bricks", "white_concrete", "glass_pane", "smooth_stone", "white_terracotta", "smooth_quartz_slab"), Arch.F_BRICK[0]);
        int g = 1, x0 = 1, x1 = w - 2, z0 = 4, z1 = d - 2, H = 6;
        v.fill(0, g, 0, w - 1, g, z0 - 1, B.mix(ASPHALT), a.seed);
        a.slab(x0, z0, x1, z1, g);
        v.walls(x0, g, z0, x1, g + H - 1, z1, a.wall, a.seed);
        a.air(x0 + 1, g + 1, z0 + 1, x1 - 1, g + H - 1, z1 - 1);
        for (int x = x0 + 2; x + 4 < x1 - 5; x += 7) {
            a.air(x, g + 1, z0, x + 4, g + 4, z0);
            if (r.chance(.5)) v.fill(x, g + 3, z0, x + 4, g + 4, z0, "red_concrete");
            Vox t = Wrecks.truck(r, r.i(2));
            if (z1 - z0 > 14 && r.chance(.8)) { t.fill(0, 1, 0, 2, 3, 0, "red_concrete"); Wrecks.park(v, r, t, x + 1, z0 + 2, N); }
        }
        int kx = x1 - 4, L = Arch.stairLen(H);
        v.fill(kx - 1, g + 1, z0 + 1, kx - 1, g + H - 1, z1 - 1, a.inner, a.seed);
        a.innerDoor(kx - 1, g + 1, z0 + 3, W);
        a.innerDoor(kx + 1, g + 1, z0, N);
        a.stairs(x1 - 2, z1 - L - 1, g, H);
        a.rooms.furnish("armory", kx, z0 + 1, x1 - 1, z1 - L - 3, g + 1, 4);
        int y = g + H;
        a.slab(x0, z0, x1, z1, y);
        a.air(x0 + 1, y + 1, z0 + 1, x1 - 1, y + 3, z1 - 1);
        a.facade(x0, z0, x1, z1, y, 4);
        a.stairs(x1 - 2, z1 - L - 1, g, H);
        Urban.split(a, r, x0 + 1, z0 + 1, x1 - 4, z1 - 1, y, 4, new String[]{"bedroom", "bedroom", "kitchen", "living", "bath"});
        a.slab(x0, z0, x1, z1, y + 4);
        a.parapet(x0, z0, x1, z1, y + 5);
        a.roof(x0 + 1, z0 + 1, x1 - 1, z1 - 1, y + 5);
        a.sign((x0 + x1) / 2, g + 5, z0 - 1, N, "red", true, "", "BOMBEROS");
        // torre de mangueras
        v.walls(x0, y + 5, z1 - 3, x0 + 3, v.sy - 3, z1, a.wall, a.seed);
        v.fill(x0, v.sy - 2, z1 - 3, x0 + 3, v.sy - 2, z1, "white_concrete");
        damage(v, r, decay, x0, z0, x1, z1, y + 4, "bricks");
        return v;
    }

    /** Iglesia: gran portada con doble puerta y arco, rosetón, torre campanario, nave con columnas y ábside. */
    static Vox church(Rand r, int w, int d, double decay) {
        Vox v = new Vox(w, 46, d, 1);
        Arch a = new Arch(v, r);
        String m = r.pick("stone_bricks*6,cracked_stone_bricks,mossy_stone_bricks", "createdeco:pearl_bricks|stone_bricks", "smooth_sandstone*4,sandstone", "bricks*6,granite"), roof = r.pick("dark_oak", "spruce");
        String tr = m.startsWith("bricks") ? "smooth_stone" : m.startsWith("smooth_sand") ? "cut_sandstone" : "polished_andesite";
        a.style(new Arch.Pal(m, tr, "purple_stained_glass_pane", "polished_andesite", "white_terracotta", roof + "_slab"), Arch.F_DECO[2]);
        int g = 1, nw = Math.min(19, w - 8) | 1, x0 = (w - nw) / 2, x1 = x0 + nw - 1, z0 = 6, z1 = d - 4, c = (x0 + x1) / 2, h = 10;
        v.fill(c - 4, g, 0, c + 4, g, z0, B.mix("polished_andesite*4,andesite,stone_bricks*2"), a.seed);
        a.slab(x0, z0, x1, z1, g);
        v.walls(x0, g, z0, x1, g + h, z1, a.wall, a.seed);
        a.air(x0 + 1, g + 1, z0 + 1, x1 - 1, g + h, z1 - 1);
        String[] gl = {"red", "blue", "yellow", "purple", "lime", "orange"};
        // contrafuertes y ventanales apuntados
        for (int z = z0 + 4; z < z1 - 3; z += 5) for (int x : new int[]{x0, x1}) {
            int o = x == x0 ? -1 : 1;
            for (int k = 3; k < 9; k++) for (int q = 0; q < 2; q++) v.set(x, g + k, z + q, r.chance(.3) ? "air" : r.pick(gl) + "_stained_glass_pane");
            v.fill(x + o, g, z - 2, x + o, g + 7, z - 2, a.wall, a.seed);
            v.fill(x + 2 * o, g, z - 2, x + 2 * o, g + 3, z - 2, a.wall, a.seed);
            v.set(x + 2 * o, g + 4, z - 2, B.f(Arch.stairId(m.startsWith("bricks") ? "brick_slab" : "stone_brick_slab"), o < 0 ? E : W));
        }
        Homes.gable(a, r, x0, z0, x1, z1, g + h, roof, false);
        a.air(x0 + 1, g + h, z0 + 1, x1 - 1, g + h, z1 - 1);
        // columnas de la nave con arcos de madera
        for (int z = z0 + 5; z < z1 - 5; z += 5) for (int x : new int[]{x0 + 4, x1 - 4}) {
            v.set(x, g + 1, z, tr); v.fill(x, g + 2, z, x, g + h, z, "quartz_pillar|smooth_quartz"); v.set(x, g + h + 1, z, tr);
            v.fill(x == x0 + 4 ? x0 + 1 : x1 - 3, g + h, z, x == x0 + 4 ? x0 + 3 : x1 - 1, g + h, z, "stripped_" + roof + "_log[axis=x]");
        }
        for (int z = z0 + 6; z < z1 - 7; z += 2) for (int x = x0 + 2; x < x1 - 1; x++) if (Math.abs(x - c) > 1 && v.empty(x, g + 1, z) && r.chance(.88)) v.set(x, g + 1, z, B.f(roof + "_stairs", S));
        for (int z = z0 + 1; z < z1 - 4; z++) if (r.chance(.85)) v.set(c, g + 1, z, "red_carpet");
        // presbiterio
        v.fill(x0 + 2, g + 1, z1 - 4, x1 - 2, g + 1, z1 - 1, "polished_andesite");
        v.fill(c - 1, g + 2, z1 - 3, c + 1, g + 2, z1 - 3, "smooth_quartz");
        v.set(c, g + 3, z1 - 3, "white_candle[candles=4,lit=" + r.chance(.4) + "]");
        v.set(c - 4, g + 2, z1 - 4, "lectern[facing=north]");
        for (int k = 3; k < 9; k++) v.set(c, g + k, z1 - 1, roof + "_log");
        for (int k = -2; k <= 2; k++) v.set(c + k, g + 7, z1 - 1, roof + "_log[axis=x]");
        for (int x = c - 3; x <= c + 3; x++) for (int k = 4; k < 10; k++) if (Math.abs(x - c) > 1 && Math.abs(x - c) < 4) v.set(x, g + k, z1, r.chance(.3) ? "air" : r.pick(gl) + "_stained_glass_pane");
        a.rooms.loot(x0 + 2, g + 2, z1 - 1, "church"); a.rooms.loot(x1 - 2, g + 2, z1 - 1, "church"); a.rooms.loot(c + 4, g + 2, z1 - 1, "church");
        // portada: arco de 5 x 6 con doble puerta y rosetón encima
        v.fill(c - 4, g + 1, z0 - 1, c + 4, g + 8, z0 - 1, a.wall, a.seed);
        v.fill(c - 3, g + 1, z0 - 1, c + 3, g + 6, z0 - 1, a.trim, a.seed);
        for (int k = 1; k <= 6; k++) for (int x = -2; x <= 2; x++) if (k < 5 || k == 5 && Math.abs(x) < 2 || k == 6 && x == 0) { v.set(c + x, g + k, z0 - 1, B.AIR); v.set(c + x, g + k, z0, k <= 3 && Math.abs(x) < 2 ? B.AIR : B.s(tr)); }
        v.set(c, g + 4, z0, r.pick(gl) + "_stained_glass_pane");
        v.door(c - 1, g + 1, z0, roof + "_door", N, true, false); v.door(c + 1, g + 1, z0, roof + "_door", N, r.chance(.7), true);
        v.fill(c - 4, g + 9, z0 - 1, c + 4, g + 9, z0 - 1, roof + "_slab");
        for (int x = -2; x <= 2; x++) for (int k = -2; k <= 2; k++) if (x * x + k * k < 6) v.set(c + x, g + 13 + k, z0, x == 0 && k == 0 ? B.s(tr) : B.s(r.pick(gl) + "_stained_glass"));
        // campanario a un lado, con escalera de mano hasta las campanas
        int side = r.pick(-1, 1), tx0 = side < 0 ? Math.max(0, x0 - 3) : Math.min(w - 7, x1 - 3), tx1 = tx0 + 6, tz0 = z0 - 3, tz1 = tz0 + 6, th = 24, mx = tx0 + 3, mz = tz0 + 3;
        v.walls(tx0, g, tz0, tx1, g + th, tz1, a.wall, a.seed);
        a.air(tx0 + 1, g + 1, tz0 + 1, tx1 - 1, g + th, tz1 - 1);
        v.fill(tx0, g, tz0, tx1, g, tz1, "polished_andesite");
        for (int x : new int[]{tx0, tx1}) for (int z : new int[]{tz0, tz1}) v.fill(x, g + 1, z, x, g + th + 1, z, a.trim, a.seed);
        for (int y = 6; y < th - 5; y += 6) { v.fill(tx0, g + y, tz0, tx1, g + y, tz0, a.trim, a.seed); v.fill(tx0, g + y, tz1, tx1, g + y, tz1, a.trim, a.seed); v.fill(tx0, g + y, tz0, tx0, g + y, tz1, a.trim, a.seed); v.fill(tx1, g + y, tz0, tx1, g + y, tz1, a.trim, a.seed); v.fill(tx0 + 1, g + y, tz0 + 1, tx1 - 1, g + y, tz1 - 1, roof + "_planks"); v.set(mx, g + y + 2, tz0, "iron_bars"); v.set(mx, g + y + 3, tz0, "iron_bars"); }
        for (int k = th - 5; k < th; k++) { v.fill(mx - 1, g + k, tz0, mx + 1, g + k, tz0, B.AIR); v.fill(mx - 1, g + k, tz1, mx + 1, g + k, tz1, B.AIR); v.fill(tx0, g + k, mz - 1, tx0, g + k, mz + 1, B.AIR); v.fill(tx1, g + k, mz - 1, tx1, g + k, mz + 1, B.AIR); }
        v.fill(tx0 + 1, g + th - 6, tz0 + 1, tx1 - 1, g + th - 6, tz1 - 1, roof + "_planks");
        v.fill(tx0 + 1, g + th, tz0 + 1, tx1 - 1, g + th, tz1 - 1, roof + "_planks");
        v.set(mx, g + th - 1, mz, "bell[attachment=ceiling]");
        for (int k = 0; k <= 4; k++) { v.fill(tx0 - 1 + k, g + th + 1 + k * 2, tz0 - 1 + k, tx1 + 1 - k, g + th + 1 + k * 2, tz1 + 1 - k, roof + "_planks"); if (k < 4) v.fill(tx0 + k, g + th + 2 + k * 2, tz0 + k, tx1 - k, g + th + 2 + k * 2, tz1 - k, roof + "_planks"); }
        v.fill(mx, g + th + 10, mz, mx, g + th + 14, mz, "createdeco:industrial_iron_bars|iron_bars");
        // paso de la torre a la nave
        int px = side < 0 ? tx1 : tx0;
        for (int z = z0 + 1; z < tz1; z++) v.fill(Math.min(px, side < 0 ? x0 : x1), g + 1, z0 + 1, Math.max(px, side < 0 ? x0 : x1), g + 3, z0 + 1, B.AIR);
        for (int k = 1; k < th - 5; k++) v.set(tx1 - 1, g + k, tz1 - 2, "ladder[facing=west]");
        v.set(tx1 - 1, g, tz0 + 1, "polished_andesite");
        for (int k = 0; k < 7; k++) { int x = r.chance(.5) ? r.i(0, Math.max(0, x0 - 4)) : r.i(Math.min(w - 1, x1 + 4), w - 1), z = r.i(z0 + 6, d - 2); grave(v, r, x, z); }
        damage(v, r, decay * .7, x0, z0 + 6, x1, z1, g + 16, "stone_bricks");
        return v;
    }

    private static void grave(Vox v, Rand r, int x, int z) {
        if (!v.in(x, v.g, z + 1) || !v.empty(x, v.g + 1, z)) return;
        v.set(x, v.g + 1, z, r.pick("cobblestone_wall", "stone_brick_wall", "mossy_stone_brick_wall", "chiseled_stone_bricks"));
        v.set(x, v.g, z + 1, r.pick("coarse_dirt", "podzol", "rooted_dirt"));
        if (r.chance(.3) && v.empty(x, v.g + 1, z + 1)) v.set(x, v.g + 1, z + 1, r.pick("poppy", "wither_rose", "dead_bush", "oxeye_daisy"));
    }

    static Vox cemetery(Rand r, int w, int d, Theme th) {
        Vox v = new Vox(w, 14, d, 4);
        Arch a = new Arch(v, r);
        int g = 4;
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) if (Math.abs(x - w / 2) < 2 && r.chance(.8)) v.set(x, g, z, r.pick("gravel", "cobblestone", "andesite"));
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) if ((x == 0 || z == 0 || x == w - 1 || z == d - 1) && Math.abs(x - w / 2) > 1 && r.chance(.9)) { v.set(x, g + 1, z, "stone_bricks"); v.set(x, g + 2, z, (x + z) % 5 == 0 ? "stone_brick_wall" : "iron_bars"); }
        for (int z = 3; z < d - 9; z += 4) for (int x = 3; x < w - 2; x += 3) if (Math.abs(x - w / 2) > 2 && r.chance(.85)) grave(v, r, x, z);
        // cripta
        int cx = w / 2, z0 = d - 8;
        v.walls(cx - 3, g + 1, z0, cx + 3, g + 4, z0 + 6, B.mix("stone_bricks*2,mossy_stone_bricks*2,cracked_stone_bricks"), a.seed);
        a.air(cx - 2, g + 1, z0 + 1, cx + 2, g + 4, z0 + 5);
        v.fill(cx - 3, g + 5, z0, cx + 3, g + 5, z0 + 6, "stone_brick_slab");
        a.air(cx, g + 1, z0, cx, g + 2, z0);
        v.fill(cx - 3, 0, z0, cx + 3, g, z0 + 6, B.mix("stone_bricks,mossy_stone_bricks"), a.seed);
        a.air(cx - 2, 1, z0 + 1, cx + 2, g - 1, z0 + 5);
        for (int k = 1; k <= g; k++) v.set(cx, k, z0 + 5, "ladder[facing=north]");
        a.rooms.loot(cx - 2, 1, z0 + 1, "church"); a.rooms.loot(cx + 2, 1, z0 + 2, "church");
        a.rooms.spawner(cx - 1, 1, z0 + 3, Mobs.Kind.SPECIAL);
        for (int k = 0; k < 3; k++) Homes.tree(v, r, r.i(2, w - 3), g + 1, r.i(2, d - 10), th);
        return v;
    }

    static Vox gas(Rand r, int w, int d, double decay) {
        Vox v = new Vox(w, 14, d, 3);
        Arch a = new Arch(v, r);
        String c = r.pick("red", "blue", "green", "orange", "yellow");
        a.style(new Arch.Pal("white_concrete", c + "_concrete", "glass_pane", "polished_diorite", "white_concrete", "smooth_quartz_slab"), Arch.F_CONCRETE[0]);
        int g = 3;
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix(ASPHALT), a.seed);
        // marquesina y surtidores
        int cx0 = 3, cx1 = w - 4, cz0 = 3, cz1 = 10;
        for (int x = cx0; x <= cx1; x++) for (int z = cz0; z <= cz1; z++) { boolean e = x == cx0 || x == cx1 || z == cz0 || z == cz1; v.set(x, g + 6, z, e ? c + "_concrete" : r.chance(.04) ? "air" : "white_concrete"); if (!e && (x + z) % 5 == 0) v.set(x, g + 5, z, "createdeco:yellow_iron_lamp[facing=down,lit=false]|lantern[hanging=true]"); }
        for (int x = cx0 + 2; x <= cx1 - 1; x += 6) {
            v.fill(x, g + 1, cz0 + 3, x, g + 5, cz0 + 3, "polished_andesite");
            for (int q : new int[]{x + 1, x + 2}) {
                v.set(q, g, cz0 + 3, "smooth_stone");
                v.set(q, g + 1, cz0 + 3, c + "_concrete");
                v.set(q, g + 2, cz0 + 3, q == x + 1 ? "create:fluid_tank[bottom=true,top=true,shape=window]|iron_block" : "create:hose_pulley[facing=north]|iron_block");
            }
        }
        // depósitos enterrados
        v.fill(cx0, 0, cz0, cx0 + 8, g - 1, cz0 + 4, "smooth_stone");
        for (int x = cx0 + 1; x < cx0 + 7; x += 3) for (int k = 0; k < 2; k++) v.fill(x, k, cz0 + 1, x + 1, k, cz0 + 2, "create:fluid_tank[bottom=" + (k == 0) + ",top=" + (k == 1) + ",shape=plain]|cauldron");
        // tienda
        int z0 = 13, z1 = d - 2, x0 = 2, x1 = w - 3;
        if (z1 - z0 > 5) {
            a.slab(x0, z0, x1, z1, g);
            a.air(x0 + 1, g + 1, z0 + 1, x1 - 1, g + 4, z1 - 1);
            Urban.ground(a, x0, z0, x1, z1, g, 5);
            v.fill(x0 + 4 + (x1 - x0) / 2, g + 1, z0 + 1, x0 + 4 + (x1 - x0) / 2, g + 4, z1 - 1, a.inner, a.seed);
            int mx = x0 + 4 + (x1 - x0) / 2;
            a.innerDoor(mx, g + 1, z1 - 2, W);
            a.rooms.furnish("shop_food", x0 + 1, z0 + 1, mx - 1, z1 - 1, g + 1, 4);
            a.rooms.furnish("garage", mx + 1, z0 + 1, x1 - 1, z1 - 1, g + 1, 4);
            v.fill(x0, g + 5, z0, x1, g + 5, z1, "smooth_quartz_slab");
        }
        // tótem de precios
        v.fill(1, g + 1, 1, 1, g + 7, 1, "gray_concrete");
        v.fill(1, g + 8, 0, 1, g + 10, 2, c + "_concrete");
        a.sign(0, g + 9, 1, W, "white", true, "GASOLINA", "9.99", "SIN STOCK");
        for (int k = 0; k < 2; k++) Wrecks.park(v, r, Wrecks.anyCar(r), r.i(1, w - 8), k == 0 ? 0 : 8, r.pick(E, W));
        if (r.chance(.35)) Wrecks.park(v, r, Wrecks.truck(r, 1), w - 4, 0, N);
        if (r.chance(.5)) a.rooms.spawner(x0 + 2, g + 1, z1 - 2, Mobs.Kind.WALKERS);
        damage(v, r, decay * .7, cx0, cz0, cx1, z1, g + 6, "white_concrete");
        return v;
    }

    /** Nave con cadena de montaje de Create y chimeneas. */
    static Vox factory(Rand r, int w, int d, double decay) {
        Vox v = new Vox(w, 34, d, 1);
        Arch a = new Arch(v, r);
        a.style(r.pick(Arch.BRICK[0], Arch.BRICK[1], Arch.BRICK[3], Arch.CONCRETE[4]), Arch.F_BRICK[2]);
        int g = 1, x0 = 1, x1 = w - 2, z0 = 4, z1 = d - 7, h = 9;
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix(ASPHALT), a.seed);
        v.fill(x0, g, z0, x1, g, z1, B.mix("smooth_stone*3,polished_andesite,stone,createdeco:industrial_iron_sheet_metal|stone"), a.seed);
        v.walls(x0, g, z0, x1, g + h, z1, a.wall, a.seed);
        a.air(x0 + 1, g + 1, z0 + 1, x1 - 1, g + h, z1 - 1);
        for (int x = x0; x <= x1; x += 5) { v.fill(x, g, z0 - 1, x, g + h, z0 - 1, a.trim, a.seed); v.fill(x, g, z1 + 1, x, g + h, z1 + 1, a.trim, a.seed); }
        for (int x = x0 + 1; x < x1; x++) if ((x - x0) % 5 != 0) for (int k = 4; k < 8; k++) { v.set(x, g + k, z0, r.chance(.45) ? "air" : "createdeco:industrial_iron_window_pane|create:industrial_iron_window_pane|glass_pane"); v.set(x, g + k, z1, r.chance(.45) ? "air" : "create:industrial_iron_window_pane|glass_pane"); }
        // cubierta en diente de sierra
        for (int z = z0; z <= z1; z++) { int t = (z - z0) % 6; for (int x = x0; x <= x1; x++) { v.set(x, g + h + 1 + t / 2, z, t == 0 ? "create:industrial_iron_window|glass" : t % 2 == 1 ? "createdeco:industrial_iron_sheet_metal|deepslate_tiles" : "deepslate_tile_slab[type=" + (t % 4 == 0 ? "bottom" : "top") + "]"); if (t == 0) { v.set(x, g + h + 2, z, "glass"); v.set(x, g + h + 3, z, "deepslate_tiles"); } if (t == 5) v.set(x, g + h + 1, z, x == x0 || x == x1 ? a.wall.first() : B.AIR); } }
        for (int x = x0 + 5; x < x1; x += 6) for (int z = z0 + 5; z < z1 - 1; z += 8) v.fill(x, g + 1, z, x, g + h, z, "create:metal_girder[x=false,z=false]|iron_block");
        // entrada de camiones
        int m = (x0 + x1) / 2;
        a.air(m - 2, g + 1, z0, m + 2, g + 4, z0);
        v.fill(m - 2, g + 4, z0, m + 2, g + 4, z0, "yellow_concrete");
        // líneas de producción
        for (int line = 0; line < Math.max(1, (z1 - z0) / 8); line++) {
            int z = z0 + 3 + line * 8;
            if (z + 3 > z1 - 1) break;
            line(v, a, r, x0 + 3, x1 - 3, g + 1, z, m);
        }
        // pasarela
        int cy = g + 6;
        for (int x = x0 + 1; x < x1; x++) for (int q = 1; q <= 2; q++) if (r.chance(.93)) { v.set(x, cy, z1 - q, "createdeco:industrial_iron_catwalk[bottom=true]|iron_trapdoor"); if (q == 2) v.set(x, cy + 1, z1 - q, "createdeco:industrial_iron_catwalk_railing[north=true]|iron_bars"); }
        for (int k = g + 1; k <= cy; k++) v.set(x0 + 1, k, z1 - 1, "ladder[facing=north]");
        v.set(x0 + 1, cy + 1, z1 - 2, B.AIR);
        a.rooms.loot(x1 - 1, cy + 1, z1 - 1, "industrial"); a.rooms.loot(x1 - 3, cy + 1, z1 - 1, "workshop");
        // caldera y chimenea
        Urban.boiler(v, r, x1 - 4, g + 1, z0 + 2);
        for (int c = 0; c < 2; c++) {
            int sx = x0 + 4 + c * 8, sz = d - 3, sh = r.i(20, 28);
            if (sx + 2 > x1) break;
            for (int y = g + 1; y < g + sh; y++) for (int p = -1; p <= 1; p++) for (int q = -1; q <= 1; q++) if (p != 0 || q != 0) v.set(sx + p, y, sz + q, y > g + sh - 4 ? "smooth_stone" : y % 9 == 0 ? "polished_andesite" : "bricks"); else v.set(sx, y, sz, B.AIR);
            if (r.chance(.3)) Finish.blast(v, r, sx, g + sh, sz, 5);
        }
        for (int k = 0; k < 4; k++) { int x = r.i(x0 + 1, x1 - 1), z = r.i(z0 + 1, z1 - 1); if (v.empty(x, g + 1, z)) a.rooms.loot(x, g + 1, z, r.pick("industrial", "workshop")); }
        a.rooms.spawner(x0 + 2, g + 1, z1 - 3, Mobs.Kind.WALKERS);
        if (r.chance(.6)) a.rooms.spawner(x1 - 2, g + 1, z1 - 4, Mobs.Kind.SPECIAL);
        a.sign(m, g + 5, z0 - 1, N, "yellow", true, "", r.pick("ACEROS CALVO", "TEXTIL SUR", "MOTORES ALBA", "CONSERVAS MAR"));
        damage(v, r, decay, x0, z0, x1, z1, g + h + 3, "bricks");
        return v;
    }

    /** Línea de máquinas: cinta simulada con depósitos, prensas, mezcladoras y ejes. */
    private static void line(Vox v, Arch a, Rand r, int x0, int x1, int y, int z, int gap) {
        for (int x = x0; x <= x1; x++) {
            if (Math.abs(x - gap) < 3 || !v.empty(x, y, z)) continue;
            int t = (x - x0) % 6;
            if (r.chance(.1)) continue;
            switch (t) {
                case 0 -> { v.set(x, y, z, "create:depot|smooth_stone_slab"); v.set(x, y + 2, z, "create:mechanical_press[facing=north]|piston"); v.set(x, y + 2, z + 1, "create:shaft[axis=z]|iron_bars"); v.set(x, y + 3, z, "create:andesite_casing|iron_block"); }
                case 1 -> { v.set(x, y, z, "create:andesite_casing|iron_block"); v.set(x, y + 1, z, "create:andesite_funnel[facing=up,extracting=false]|hopper"); }
                case 2 -> { v.set(x, y, z, "create:basin|cauldron"); v.set(x, y + 2, z, "create:mechanical_mixer|iron_block"); v.set(x + 1, y + 2, z, "create:cogwheel[axis=y]|iron_bars"); }
                case 3 -> v.set(x, y, z, "create:mechanical_saw[facing=up]|stonecutter");
                case 4 -> { v.set(x, y, z, "create:andesite_casing|iron_block"); v.set(x, y + 1, z, r.chance(.5) ? "create:mechanical_arm[ceiling=false]|lightning_rod" : "create:millstone|grindstone[face=floor]"); }
                default -> { if (r.chance(.5)) a.rooms.loot(x, y, z, "workshop"); else v.set(x, y, z, "create:item_vault[axis=x]|barrel"); }
            }
        }
        for (int x = x0; x <= x1; x++) if (Math.abs(x - gap) > 2 && v.empty(x, y, z + 2) && r.chance(.8)) v.set(x, y + (x % 7 == 0 ? 0 : 0), z + 2, x % 7 == 0 ? "create:large_cogwheel[axis=x]|iron_bars" : "create:shaft[axis=x]|iron_bars");
    }

    /** Central eléctrica con turbinas de vapor. */
    static Vox power(Rand r, int w, int d, double decay) {
        Vox v = new Vox(w, 44, d, 1);
        Arch a = new Arch(v, r);
        a.style(Arch.CONCRETE[2], Arch.F_CONCRETE[1]);
        int g = 1;
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix(ASPHALT), a.seed);
        // torre de refrigeración
        int R = Math.min(11, Math.min(w / 4 + 1, d / 2 - 2)), cx = R + 1, cz = d - R - 2, th = 34;
        for (int y = 0; y < th; y++) {
            double q = R * (.68 + .32 * Math.pow((y - th * .72) / (th * .72), 2));
            for (int x = -R - 1; x <= R + 1; x++) for (int z = -R - 1; z <= R + 1; z++) {
                double t = Math.hypot(x, z);
                if (t <= q + .4 && t > q - 1.1) { if (y < 4 && (x + z & 3) != 0) v.set(cx + x, g + 1 + y, cz + z, B.AIR); else v.set(cx + x, g + 1 + y, cz + z, y % 8 == 7 ? B.s("light_gray_concrete") : B.mix("white_concrete*5,light_gray_concrete,calcite").at(a.seed, x, y, z)); }
                else if (t <= q - 1.1 && y == 0) v.set(cx + x, g, cz + z, "water");
            }
        }
        // sala de calderas
        int x0 = 2 * R + 5, x1 = w - 2, z0 = 5, z1 = d - 4, h = 10;
        if (x1 - x0 > 8) {
            v.fill(x0, g, z0, x1, g, z1, "polished_andesite");
            v.walls(x0, g, z0, x1, g + h, z1, a.wall, a.seed);
            a.air(x0 + 1, g + 1, z0 + 1, x1 - 1, g + h, z1 - 1);
            v.fill(x0, g + h + 1, z0, x1, g + h + 1, z1, B.mix("smooth_stone*3,stone"), a.seed);
            for (int x = x0 + 2; x < x1 - 1; x += 3) v.fill(x, g + 4, z0, x + 1, g + 8, z0, r.chance(.4) ? B.AIR : B.s("create:industrial_iron_window|glass"));
            a.air(x0 + 3, g + 1, z0, x0 + 6, g + 4, z0);
            for (int z = z0 + 5; z + 5 < z1; z += 7) {
                int bx = x1 - 5;
                for (int y = 0; y < 5; y++) for (int p = 0; p < 3; p++) for (int q = 0; q < 3; q++) v.set(bx + p, g + 2 + y, z + q, "create:fluid_tank[bottom=" + (y == 0) + ",top=" + (y == 4) + ",shape=" + (p == 1 || q == 1 ? "window" : "plain") + "]|iron_block");
                for (int p = 0; p < 3; p++) for (int q = 0; q < 3; q++) v.set(bx + p, g + 1, z + q, "create:blaze_burner[blaze=none]|magma_block");
                for (int y = 1; y < 5; y += 2) { v.set(bx - 1, g + 2 + y, z + 1, "create:steam_engine[face=wall,facing=west]|iron_bars"); for (int q = -1; q < 4; q++) v.set(bx - 3, g + 2 + y, z + q, q == 0 || q == 3 ? "create:flywheel[axis=z]|iron_bars" : "create:shaft[axis=z]|iron_bars"); }
                v.set(bx + 1, g + 7, z + 1, "create:steam_whistle[size=large,facing=north,wall=false]|iron_bars");
                a.rooms.loot(bx - 5, g + 1, z + 1, "industrial");
            }
            a.rooms.workshop(x0 + 1, z0 + 2, x0 + 3, z1 - 1, g + 1);
            a.rooms.spawner(x0 + 5, g + 1, z1 - 2, Mobs.Kind.SPECIAL);
        }
        for (int k = 0; k < 5; k++) { int x = r.i(2 * R + 5, w - 2); v.fill(x, g + 1, 2, x, g + 3, 2, "iron_block"); v.set(x, g + 4, 2, "lightning_rod"); }
        if (r.chance(decay)) { Finish.blast(v, r, cx + R - 1, g + th - 3, cz, 9); Finish.blast(v, r, x1 - 2, g + h, z0 + 4, 5); Finish.settle(v, r, .4); Finish.rubble(v, r, cx + R, cz - 5, 5, 4, B.mix("white_concrete*2,light_gray_concrete,gravel")); }
        return v;
    }

    static Vox warehouse(Rand r, int w, int d, double decay) {
        Vox v = new Vox(w, 20, d, 1);
        Arch a = new Arch(v, r);
        String m = r.pick("createdeco:industrial_iron_sheet_metal|light_gray_concrete", "light_blue_terracotta", "light_gray_concrete*4,waxed_exposed_copper", "waxed_weathered_copper*3,waxed_exposed_copper");
        a.style(new Arch.Pal(m, "polished_andesite", "glass_pane", "smooth_stone*3,stone", "light_gray_concrete", "polished_andesite_slab"), Arch.F_CONCRETE[0]);
        int g = 1, x0 = 1, x1 = w - 2, z0 = 6, z1 = d - 2, h = 8;
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix(ASPHALT), a.seed);
        a.slab(x0, z0, x1, z1, g);
        v.walls(x0, g, z0, x1, g + h, z1, a.wall, a.seed);
        a.air(x0 + 1, g + 1, z0 + 1, x1 - 1, g + h, z1 - 1);
        Homes.gable(a, r, x0, z0, x1, z1, g + h, "polished_andesite".equals(m) ? "brick" : "cobbled_deepslate", w < d);
        // aligera el tejado: solo dos aguas bajas
        for (int y = g + h + 5; y < v.sy; y++) v.fill(0, y, 0, w - 1, y, d - 1, (net.minecraft.world.level.block.state.BlockState) null);
        v.fill(x0, g + h + 4, z0, x1, g + h + 4, z1, "cobbled_deepslate_slab");
        a.air(x0 + 1, g + h, z0 + 1, x1 - 1, g + h, z1 - 1);
        for (int x = x0 + 3; x + 4 < x1; x += 8) { a.air(x, g + 1, z0, x + 3, g + 4, z0); if (r.chance(.4)) v.fill(x, g + 1 + r.i(3), z0, x + 3, g + 4, z0, "createdeco:industrial_iron_sheet_metal|iron_block"); }
        // estanterías
        for (int x = x0 + 3; x < x1 - 2; x += 5) for (int z = z0 + 4; z < z1 - 1; z++) for (int k = 0; k < 3; k++) {
            int y = g + 1 + k * 2;
            if (z % 4 == 0) { v.fill(x, y, z, x, y + 1, z, "createdeco:industrial_iron_mesh_fence|iron_bars"); continue; }
            if (k > 0) v.set(x, y - 1, z, "spruce_slab[type=top]");
            double q = r.d();
            if (q < .09) a.rooms.loot(x, y, z, r.pick("storage", "shop_mix", "industrial")); else if (q < .5) v.set(x, y, z, r.pick("barrel", "create:cardboard_block|barrel", "create:cardboard_block|barrel", "hay_block", "create:item_vault[axis=z]|barrel"));
        }
        a.rooms.spawner(x0 + 2, g + 1, z1 - 2, Mobs.Kind.WALKERS);
        Wrecks.park(v, r, Wrecks.truck(r, 0), Math.max(1, w / 2 - 2), 0, E);
        damage(v, r, decay, x0, z0, x1, z1, g + h + 4, "cobblestone");
        return v;
    }

    static Vox containers(Rand r, int w, int d) {
        Vox v = new Vox(w, 24, d, 1);
        Arch a = new Arch(v, r);
        int g = 1;
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix(ASPHALT), a.seed);
        for (int z = 2; z + 8 < d; z += 11) for (int x = 1; x + 3 < w; x += 5) {
            int n = r.i(0, 3);
            for (int k = 0; k < n; k++) {
                String c = r.pick("red", "blue", "orange", "green", "cyan", "yellow", "brown", "light_gray") + (r.chance(.7) ? "_concrete" : "_terracotta");
                int y = g + 1 + k * 3;
                v.fill(x, y, z, x + 2, y + 2, z + 7, c);
                a.air(x + 1, y, z + 1, x + 1, y + 1, z + 6);
                for (int q = z; q < z + 8; q += 2) if (r.chance(.5)) { v.set(x, y + 1, q, c.replace("_concrete", "_terracotta")); v.set(x + 2, y + 1, q, c.replace("_concrete", "_terracotta")); }
                if (r.chance(.6)) { a.air(x + 1, y, z, x + 1, y + 1, z); for (int q = 0; q < 2; q++) if (r.chance(.6)) a.rooms.loot(x + 1, y, z + 6 - q * 2, r.pick("storage", "industrial", "shop_mix")); }
                if (k == 0 && r.chance(.12)) a.rooms.spawner(x + 1, y, z + 4, Mobs.Kind.WALKERS);
            }
        }
        // grúa pórtico
        if (d > 20 && w > 16) { int z = d / 2 - 1; for (int x : new int[]{0, w - 1}) v.fill(x, g + 1, z, x, g + 14, z, "yellow_concrete"); v.fill(0, g + 15, z, w - 1, g + 15, z, B.mix("yellow_concrete*3,yellow_terracotta"), a.seed); int x = r.i(4, w - 5); v.fill(x, g + 9, z, x, g + 14, z, "chain"); v.set(x, g + 15, z, "create:rope_pulley[axis=x]|iron_block"); v.set(x, g + 8, z, "create:pulley_magnet|anvil"); }
        return v;
    }

    /** Campamento de supervivientes amurallado. */
    static Vox camp(Rand r, int w, int d, Theme th) {
        Vox v = new Vox(w, 14, d, 1);
        Arch a = new Arch(v, r);
        int g = 1;
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) if (r.chance(.5)) v.set(x, g, z, r.pick("coarse_dirt", "gravel", "dirt_path", "podzol"));
        int gate = w / 2;
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) if (x == 0 || z == 0 || x == w - 1 || z == d - 1) {
            if (z == 0 && Math.abs(x - gate) < 2) continue;
            int h = 3 + (int) (Noise.n2(a.seed, x * .4, z * .4) * 3);
            for (int k = 1; k < h; k++) v.set(x, g + k, z, r.pick("spruce_planks", "createdeco:industrial_iron_sheet_metal|iron_block", "waxed_weathered_copper", "stripped_spruce_log", "cobblestone", "spruce_planks", "oak_planks"));
            if (r.chance(.5)) v.set(x, g + h, z, "iron_bars");
        }
        for (int x : new int[]{1, w - 5}) { // torres de vigilancia
            for (int p = 0; p < 4; p += 3) for (int q = 1; q < 5; q += 3) v.fill(x + p, g + 1, q, x + p, g + 8, q, "spruce_log");
            v.fill(x, g + 6, 1, x + 3, g + 6, 4, "spruce_planks"); v.walls(x, g + 7, 1, x + 3, g + 7, 4, B.mix("spruce_fence"), 1); v.fill(x, g + 9, 1, x + 3, g + 9, 4, "spruce_slab");
            for (int k = 1; k < 8; k++) v.set(x + 1, g + k, 4, k == 7 ? "air" : "ladder[facing=south]");
            for (int k = 1; k < 7; k++) v.set(x + 1, g + k, 3, k == 6 ? "spruce_planks" : "spruce_log");
            v.set(x + 1, g + 6, 4, "ladder[facing=south]"); v.set(x + 1, g + 7, 3, B.AIR);
            a.rooms.loot(x + 2, g + 7, 2, "camp");
        }
        for (int k = 0; k < Math.max(2, w * d / 180); k++) { // tiendas
            int x = r.i(2, w - 8), z = r.i(7, d - 8);
            boolean ok = true;
            for (int p = 0; p < 6; p++) for (int q = 0; q < 6; q++) ok &= v.empty(x + p, g + 1, z + q);
            if (!ok) continue;
            String c = r.pick("green", "brown", "white", "orange", "blue") + "_wool";
            for (int q = 0; q < 5; q++) for (int k2 = 0; k2 < 3; k2++) { v.set(x + k2, g + 1 + k2, z + q, c); v.set(x + 4 - k2, g + 1 + k2, z + q, c); }
            a.rooms.color = r.pick(Rooms.COLORS);
            v.set(x + 2, g + 1, z + 3, a.rooms.color + "_bed[facing=south,part=foot]"); v.set(x + 2, g + 1, z + 4, a.rooms.color + "_bed[facing=south,part=head]");
            a.rooms.loot(x + 3, g + 1, z + 3, "camp");
        }
        int cx = w / 2, cz = d / 2 + 1;
        if (v.empty(cx, g + 1, cz)) { v.set(cx, g + 1, cz, "campfire[lit=" + r.chance(.5) + "]"); for (Direction q : new Direction[]{N, S, E, W}) { int x = cx + q.getStepX() * 2, z = cz + q.getStepZ() * 2; if (v.empty(x, g + 1, z)) v.set(x, g + 1, z, "stripped_oak_log[axis=" + q.getClockWise().getAxis().getName() + "]"); } }
        a.rooms.loot(2, g + 1, d - 3, "medicine"); a.rooms.loot(w - 3, g + 1, d - 3, "guns"); a.rooms.loot(3, g + 1, d - 3, "camp");
        a.graffiti(gate - 2, g + 2, 1, S);
        return v;
    }

    /** Control militar. */
    static Vox checkpoint(Rand r, int w, int d) {
        Vox v = new Vox(w, 14, d, 1);
        Arch a = new Arch(v, r);
        int g = 1;
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix(ASPHALT + ",coarse_dirt*2"), a.seed);
        for (int k = 0; k < 7; k++) { int x = r.i(0, w - 5), z = r.i(0, d - 3); for (int q = 0; q < 4; q++) if (v.empty(x + q, g + 1, z)) { v.set(x + q, g + 1, z, r.chance(.6) ? "smooth_stone" : "sandstone"); if (r.chance(.5)) v.set(x + q, g + 2, z, "immersiveengineering:razor_wire[facing=north]|iron_bars"); } }
        Wrecks.park(v, r, Wrecks.tank(r), 2, 3, r.pick(N, E));
        Wrecks.park(v, r, Wrecks.truck(r, 2), w - 5, 2, N);
        // carpas
        for (int k = 0; k < 2; k++) {
            int x = 2 + k * 12, z = d - 9;
            if (x + 8 >= w || z < 6) break;
            for (int q = 0; q < 7; q++) for (int c = 0; c < 4; c++) { v.set(x + c, g + 1 + c, z + q, "green_wool"); v.set(x + 7 - c, g + 1 + c, z + q, "green_wool"); }
            for (int q = 1; q < 6; q += 2) { a.rooms.color = "green"; if (r.chance(.6)) a.rooms.loot(x + 2, g + 1, z + q, k == 0 ? "military" : "medicine"); if (v.empty(x + 5, g + 1, z + q)) v.set(x + 5, g + 1, z + q, k == 0 ? "barrel" : "white_carpet"); }
        }
        for (int k = 1; k < 9; k++) v.set(w / 2, g + k, 1, k == 8 ? "redstone_lamp" : "createdeco:industrial_iron_mesh_fence|iron_bars");
        a.rooms.spawner(w / 2, g + 1, d / 2, Mobs.Kind.SPECIAL);
        for (int k = 0; k < 10; k++) { int x = r.i(w), z = r.i(d); if (v.empty(x, g + 1, z)) v.set(x, g + 1, z, r.pick("skeleton_skull", "cobweb", "gravel", "stone_slab", "iron_bars")); }
        return v;
    }

    static Vox park(Rand r, int w, int d, Theme th) {
        Vox v = new Vox(w, 16, d, 3);
        Arch a = new Arch(v, r);
        int g = 3, cx = w / 2, cz = d / 2;
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            double q = Math.hypot(x - cx, z - cz);
            boolean path = Math.abs(x - cx) < 2 || Math.abs(z - cz) < 2 || q > 6 && q < 8.5;
            if (path && r.chance(.8)) v.set(x, g, z, r.pick("cobblestone", "gravel", "andesite", "mossy_cobblestone", "stone_bricks"));
        }
        if (r.chance(.6)) { // estanque
            for (int z = -5; z <= 5; z++) for (int x = -5; x <= 5; x++) { double q = Math.hypot(x, z) + Noise.n2(a.seed, x * .5, z * .5); if (q < 5) { v.set(cx + x, g, cz + z, "water"); v.set(cx + x, g - 1, cz + z, q < 3.5 ? "water" : "clay"); if (q < 3.5) v.set(cx + x, g - 2, cz + z, "clay"); v.set(cx + x, g + 1, cz + z, r.chance(.15) ? "lily_pad" : "air"); } else if (q < 6) v.set(cx + x, g, cz + z, "mossy_stone_bricks"); }
        } else { // fuente o estatua rota
            v.fill(cx - 3, g, cz - 3, cx + 3, g, cz + 3, "polished_andesite"); v.walls(cx - 3, g + 1, cz - 3, cx + 3, g + 1, cz + 3, B.mix("stone_bricks,mossy_stone_bricks"), 3); v.fill(cx - 2, g + 1, cz - 2, cx + 2, g + 1, cz + 2, "water[level=0]");
            v.fill(cx, g + 1, cz, cx, g + 3, cz, "chiseled_stone_bricks"); v.fill(cx, g + 4, cz, cx, g + 5, cz, "polished_andesite"); if (r.chance(.5)) v.set(cx - 1, g + 5, cz, "andesite_wall"); if (r.chance(.4)) v.set(cx, g + 6, cz, "carved_pumpkin");
        }
        for (int k = 0; k < w * d / 55; k++) { int x = r.i(1, w - 2), z = r.i(1, d - 2); if (v.get(x, g, z) == null && Math.hypot(x - cx, z - cz) > 9) Homes.tree(v, r, x, g + 1, z, th); }
        for (int k = 0; k < 8; k++) { boolean q = r.chance(.5); int x = q ? cx + r.pick(-2, 2) : r.i(2, w - 3), z = q ? r.i(2, d - 3) : cz + r.pick(-2, 2); if (v.empty(x, g + 1, z) && Math.hypot(x - cx, z - cz) > 9) v.set(x, g + 1, z, B.f("another_furniture:oak_bench|oak_stairs", q ? x < cx ? E : W : z < cz ? S : N)); }
        // zona infantil
        if (w > 22 && d > 22) {
            int x = 2, z = 2;
            v.fill(x, g, z, x + 7, g, z + 6, "sand");
            v.fill(x + 1, g + 1, z + 1, x + 1, g + 3, z + 1, "red_concrete"); v.fill(x + 1, g + 3, z + 2, x + 1, g + 3, z + 2, "yellow_concrete");
            v.set(x + 1, g + 3, z + 3, "yellow_terracotta"); v.set(x + 1, g + 2, z + 4, "smooth_sandstone_stairs[facing=north]"); v.set(x + 1, g + 1, z + 5, "smooth_sandstone_stairs[facing=north]"); v.fill(x + 1, g + 1, z + 3, x + 1, g + 2, z + 3, "red_concrete"); v.set(x + 1, g + 1, z + 4, "yellow_concrete");
            v.set(x + 2, g + 1, z + 1, "ladder[facing=east]"); v.set(x + 2, g + 2, z + 1, "ladder[facing=east]"); v.set(x + 2, g + 3, z + 1, "ladder[facing=east]");
            for (int q : new int[]{4, 7}) v.fill(x + q, g + 1, z + 3, x + q, g + 3, z + 3, "blue_concrete"); v.fill(x + 4, g + 4, z + 3, x + 7, g + 4, z + 3, "blue_concrete"); for (int q : new int[]{5, 6}) { v.set(x + q, g + 3, z + 3, "chain"); v.set(x + q, g + 2, z + 3, "spruce_slab[type=top]"); }
        }
        a.rooms.loot(cx + 9, g + 1, cz + 3, "camp");
        if (r.chance(.5)) a.rooms.spawner(w - 4, g + 1, d - 4, Mobs.Kind.WALKERS);
        // helechos medicinales
        for (int k = 0; k < 4; k++) { int x = r.i(1, w - 2), z = r.i(1, d - 2); if (v.empty(x, g + 1, z) && v.get(x, g, z) == null) { v.set(x, g, z, "grass_block"); v.set(x, g + 1, z, r.pick("legendarysurvivaloverhaul:sun_fern|fern", "legendarysurvivaloverhaul:ice_fern|large_fern", "sweet_berry_bush[age=3]", "azalea")); } }
        return v;
    }

    static Vox parking(Rand r, int w, int d, int floors, double decay) {
        int H = 4;
        Vox v = new Vox(w, 2 + floors * H + 6, d, 1);
        Arch a = new Arch(v, r);
        a.style(Arch.CONCRETE[2], Arch.F_CONCRETE[0]);
        int g = 1, x0 = 1, x1 = w - 2, z0 = 2, z1 = d - 2, rx = x1 - 5;
        for (int f = 0; f <= floors; f++) {
            int y = g + f * H;
            v.fill(x0, y, z0, x1, y, z1, B.mix("smooth_stone*4,light_gray_concrete*2,andesite,gray_concrete"), a.seed + f);
            if (f > 0) { v.walls(x0, y + 1, z0, x1, y + 1, z1, B.mix("smooth_stone*3,stone"), a.seed); }
            if (f < floors) {
                for (int x = x0; x <= x1; x += 6) for (int z = z0; z <= z1; z += 7) v.fill(x, y + 1, z, x, y + H - 1, z, "smooth_stone");
                v.fill(x0, y + H - 1, z0, x1, y + H - 1, z0, "light_gray_concrete");
            }
            for (int x = x0 + 2; x + 3 < rx - 1; x += 4) {
                for (int k = 0; k < 6; k++) if (r.chance(.7)) v.set(x - 1, y, z0 + 2 + k, "yellow_concrete");
                if (r.chance(.4)) Wrecks.parkAt(v, r, Wrecks.anyCar(r), x, y, z0 + 2, N);
                if (z1 - z0 > 20 && r.chance(.4)) Wrecks.parkAt(v, r, Wrecks.anyCar(r), x, y, z1 - 7, S);
            }
        }
        // rampas alternas
        for (int f = 0; f < floors; f++) {
            int y = g + f * H, L = 2 * H, from = z0 + 3 + (f % 2) * Math.max(0, z1 - z0 - L - 8);
            for (int k = 0; k < L; k++) for (int x = rx; x <= x1 - 1; x++) {
                int z = from + k;
                v.fill(x, y + 1, z, x, y + H + (k < L ? 0 : 0), z, B.AIR);
                int yy = y + 1 + k / 2;
                v.set(x, yy, z, k % 2 == 0 ? "smooth_stone_slab" : "smooth_stone");
                if (yy > y + 1) v.set(x, yy - 1, z, "smooth_stone");
            }
        }
        for (int k = 0; k < 4; k++) { v.fill(rx - 2 - k, g + 1, z0, rx - 2 - k, g + 2, z0, B.AIR); }
        a.sign(rx - 6 > 1 ? rx - 6 : 2, g + 3, z0 - 1, N, "white", true, "", "PARKING", "LIBRE");
        a.rooms.spawner(x0 + 2, g + 1, z1 - 2, Mobs.Kind.WALKERS);
        damage(v, r, decay, x0, z0, x1, z1, g + floors * H, "smooth_stone");
        return v;
    }

    /** Centro comercial con atrio y claraboya. */
    static Vox mall(Rand r, int w, int d, double decay) {
        int H = 6;
        Vox v = new Vox(w, 24, d, 1);
        Arch a = new Arch(v, r);
        a.style(r.pick(Arch.CONCRETE[1], Arch.CONCRETE[3], Arch.GLASS[2]), Arch.F_CONCRETE[1]);
        int g = 1, x0 = 1, x1 = w - 2, z0 = 7, z1 = d - 2, cx = w / 2, cz = (z0 + z1) / 2;
        v.fill(0, g, 0, w - 1, g, z0 - 1, B.mix(ASPHALT), a.seed);
        for (int x = 2; x + 3 < w; x += 4) { if (r.chance(.8)) v.fill(x, g, 0, x, g, 5, "white_concrete"); if (r.chance(.35)) Wrecks.park(v, r, Wrecks.anyCar(r), x + 1, 0, r.pick(N, S)); }
        int ax0 = cx - 5, ax1 = cx + 5, az0 = z0 + 6, az1 = z1 - 6;
        String[] ty = {"shop_clothes", "shop_food", "shop_electronics", "shop_tools", "restaurant", "diner", "bookshop", "pharmacy", "shop_clothes", "gunshop"};
        for (int f = 0; f < 2; f++) {
            int y = g + f * H;
            v.fill(x0, y, z0, x1, y, z1, B.mix("polished_diorite*4,polished_andesite,calcite"), a.seed);
            v.walls(x0, y, z0, x1, y + H - 1, z1, a.wall, a.seed);
            a.air(x0 + 1, y + 1, z0 + 1, x1 - 1, y + H - 1, z1 - 1);
            if (f == 1) { a.air(ax0, y, az0, ax1, y, az1); v.walls(ax0 - 1, y + 1, az0 - 1, ax1 + 1, y + 1, az1 + 1, B.mix("glass_pane*3,air"), a.seed); }
            // tiendas a los lados
            for (int side = 0; side < 2; side++) {
                int wx = side == 0 ? cx - 9 : cx + 9;
                if (wx - x0 < 5) continue;
                for (int z = z0 + 1; z < z1 - 4; ) {
                    int e = Math.min(z1 - 1, z + r.i(7, 10));
                    if (z1 - 1 - e < 6) e = z1 - 1;
                    String c = r.pick("red", "blue", "lime", "orange", "purple", "yellow");
                    for (int q = z; q <= e; q++) { for (int k = 1; k <= 3; k++) v.set(wx, y + k, q, r.chance(a.broken) ? "air" : "glass_pane"); v.set(wx, y + 4, q, c + "_concrete"); v.set(wx, y + 5, q, "white_concrete"); }
                    int m = (z + e) / 2;
                    v.fill(wx, y + 1, m, wx, y + 3, m + 1, B.AIR); a.rooms.keepOpen(wx, m); a.rooms.keepOpen(wx, m + 1);
                    if (e < z1 - 1) v.fill(side == 0 ? x0 + 1 : wx + 1, y + 1, e, side == 0 ? wx - 1 : x1 - 1, y + H - 1, e, a.inner, a.seed);
                    a.rooms.wood = r.pick(Rooms.WOODS);
                    a.rooms.furnish(r.pick(ty), side == 0 ? x0 + 1 : wx + 1, z, side == 0 ? wx - 1 : x1 - 1, e - (e < z1 - 1 ? 1 : 0), y + 1, H - 1);
                    z = e + 1;
                }
            }
        }
        // escaleras mecánicas
        for (int k = 0; k < H; k++) for (int x = cx - 1; x <= cx + 1; x++) { v.set(x, g + 1 + k, az0 + 3 + k, x == cx ? "polished_blackstone" : "polished_deepslate_stairs[facing=south]"); if (x != cx) for (int q = g + 1; q < g + 1 + k; q++) v.set(x, q, az0 + 3 + k, "polished_deepslate"); else v.set(x, g + 2 + k, az0 + 3 + k, "glass_pane"); }
        v.fill(cx - 1, g + H, az0 + 3 + H, cx + 1, g + H, az1 + 1, "polished_diorite");
        v.fill(cx - 1, g + H + 1, az1 + 1, cx + 1, g + H + 1, az1 + 1, B.AIR);
        int top = g + 2 * H;
        v.fill(x0, top, z0, x1, top, z1, "smooth_stone");
        for (int x = ax0; x <= ax1; x++) for (int z = az0; z <= az1; z++) v.set(x, top, z, r.chance(.3) ? "air" : (x + z) % 4 == 0 ? "create:industrial_iron_window|white_concrete" : "light_blue_stained_glass");
        a.parapet(x0, z0, x1, z1, top + 1);
        v.fill(cx - 3, g + 1, z0, cx + 3, g + 4, z0, B.AIR); a.rooms.keepOpen(cx, z0);
        v.fill(cx - 6, g + 5, z0 - 1, cx + 6, g + 8, z0 - 1, "red_concrete");
        a.sign(cx, g + 6, z0 - 2, N, "white", true, "", "GALERIAS", "DON PEPE");
        v.set(cx, g + 1, az0 + 1, "composter"); v.set(cx, g + 2, az0 + 1, "flowering_azalea");
        for (int k = 0; k < 2; k++) a.rooms.spawner(cx - 4 + k * 8, g + 1, az1 - 1, k == 0 ? Mobs.Kind.WALKERS : Mobs.Kind.SPECIAL);
        damage(v, r, decay, x0, z0, x1, z1, top, "white_concrete");
        return v;
    }

    static Vox library(Rand r, int w, int d, double decay) {
        Vox v = new Vox(w, 26, d, 1);
        Arch a = new Arch(v, r);
        a.style(r.pick(Arch.DECO[0], Arch.DECO[1], Arch.DECO[2]), Arch.F_DECO[0]);
        int g = 1, x0 = 2, x1 = w - 3, z0 = 7, z1 = d - 2, H = 5;
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix("polished_andesite*3,andesite,stone"), a.seed);
        int top = block(a, r, x0, z0, x1, z1, 2, H, "library", new String[]{"library", "library", "office", "meeting"});
        for (int x = x0 + 1; x < x1; x += 4) { v.fill(x, g + 1, z0 - 4, x, top - 1, z0 - 4, "quartz_pillar"); v.set(x, g + 1, z0 - 4, "chiseled_quartz_block"); v.set(x, top - 1, z0 - 4, "chiseled_quartz_block"); }
        v.fill(x0, top, z0 - 5, x1, top, z0 - 1, a.wall, a.seed);
        for (int k = 0; k < 5; k++) v.fill(x0 + k * 3, top + 1 + k, z0 - 5, x1 - k * 3, top + 1 + k, z0 - 4, a.wall, a.seed);
        a.sign((x0 + x1) / 2, g + 4, z0 - 2, N, "black", false, "", r.pick("BIBLIOTECA", "AYUNTAMIENTO", "MUSEO"));
        damage(v, r, decay, x0, z0 - 5, x1, z1, top, "smooth_quartz");
        return v;
    }

    static Vox motel(Rand r, int w, int d, double decay) {
        Vox v = new Vox(w, 16, d, 1);
        Arch a = new Arch(v, r);
        a.style(new Arch.Pal(r.pick("white_terracotta", "pink_terracotta", "light_blue_terracotta"), "red_concrete", "glass_pane", "spruce_planks", "white_terracotta", "brick_slab"), Arch.F_BRICK[0]);
        int g = 1, z0 = d - 9, z1 = d - 2, H = 4;
        v.fill(0, g, 0, w - 1, g, z0 - 1, B.mix(ASPHALT), a.seed);
        for (int f = 0; f < 2; f++) {
            int y = g + f * H;
            v.fill(0, y, z0 - 2, w - 1, y, z1, a.floor, a.seed);
            v.walls(0, y + 1, z0, w - 1, y + H - 1, z1, a.wall, a.seed);
            a.air(1, y + 1, z0 + 1, w - 2, y + H - 1, z1 - 1);
            for (int x = 0; x + 5 < w; x += 6) {
                int e = x + 11 >= w ? w - 1 : x + 6;
                v.fill(e, y + 1, z0, e, y + H - 1, z1, a.inner, a.seed);
                a.rooms.keepOpen(x + 2, z0);
                v.door(x + 2, y + 1, z0, "spruce_door", N, r.chance(.5), false);
                v.set(x + 4, y + 2, z0, r.chance(.5) ? "air" : "glass_pane");
                a.rooms.color = r.pick(Rooms.COLORS);
                a.rooms.furnish("bedroom", x + 1, z0 + 1, e - 1, z1 - 1, y + 1, H - 1);
                if (r.chance(.12)) a.rooms.spawner(e - 1, y + 1, z1 - 1, Mobs.Kind.WALKERS);
            }
            if (f == 1) for (int x = 0; x < w; x++) v.set(x, y + 1, z0 - 2, "iron_bars");
        }
        v.fill(0, g + 2 * H, z0 - 2, w - 1, g + 2 * H, z1, "brick_slab");
        for (int x = 0; x < w; x += 6) v.fill(x, g + 1, z0 - 2, x, g + 2 * H - 1, z0 - 2, "red_concrete");
        for (int k = 0; k < H; k++) { v.set(w - 2, g + 1 + k, z0 - 3 - (H - 1 - k), B.AIR); v.set(w - 2, g + 1 + k, z0 - 2 - H + k + 0, "spruce_stairs[facing=south]"); for (int q = 1; q <= k; q++) v.set(w - 2, g + q, z0 - 2 - H + k, "spruce_planks"); }
        v.set(w - 2, g + H + 1, z0 - 2, B.AIR);
        v.fill(1, g + 1, 1, 1, g + 9, 1, "polished_andesite"); v.fill(1, g + 7, 1, 1, g + 10, 5, "red_concrete"); a.sign(0, g + 9, 3, W, "yellow", true, "", "MOTEL", "HAY SITIO");
        for (int x = 4; x + 4 < w; x += 7) if (r.chance(.5)) Wrecks.park(v, r, Wrecks.anyCar(r), x, Math.max(1, z0 - 12), r.pick(N, S));
        damage(v, r, decay * .8, 0, z0, w - 1, z1, g + 2 * H, "white_terracotta");
        return v;
    }

    static Vox waterTower(Rand r, int w, int d, Theme th) {
        Vox v = new Vox(w, 34, d, 1);
        Arch a = new Arch(v, r);
        int g = 1, cx = w / 2, cz = d / 2, h = 18;
        for (int p = -4; p <= 4; p += 8) for (int q = -4; q <= 4; q += 8) { v.set(cx + p, g, cz + q, "smooth_stone"); for (int k = 1; k <= h; k++) v.set(cx + p - (k > 9 ? Integer.signum(p) : 0), g + k, cz + q - (k > 9 ? Integer.signum(q) : 0), "createdeco:industrial_iron_mesh_fence|iron_bars"); }
        for (int y = 0; y < 9; y++) for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
            double q = Math.sqrt(x * x + z * z + Math.pow((y - 4) * 1.25, 2));
            if (q < 5.7) v.set(cx + x, g + h + 1 + y, cz + z, q > 4.6 ? y == 4 ? B.s("red_concrete") : B.mix("white_concrete*4,light_gray_concrete,waxed_exposed_copper").at(a.seed, x, y, z) : y < 5 ? B.s("water") : B.AIR);
        }
        for (int k = 1; k < h + 1; k++) { v.set(cx, g + k, cz, "createdeco:industrial_iron_sheet_metal|iron_block"); v.set(cx, g + k, cz - 1, "ladder[facing=north]"); }
        v.fill(cx - 3, g + h - 1, cz - 3, cx + 3, g + h - 1, cz + 3, "createdeco:industrial_iron_catwalk[bottom=true]|iron_trapdoor"); v.set(cx, g + h - 1, cz - 1, "ladder[facing=north]");
        v.set(cx, g + h - 1, cz, "iron_block");
        a.rooms.loot(cx + 2, g + h, cz + 2, "camp");
        for (int k = 0; k < 3; k++) Homes.tree(v, r, r.i(1, w - 2), g + 1, r.i(1, 3), th);
        return v;
    }

    static Vox radio(Rand r, int w, int d) {
        Vox v = new Vox(w, 60, d, 1);
        Arch a = new Arch(v, r);
        a.style(Arch.CONCRETE[0], Arch.F_CONCRETE[0]);
        int g = 1, cx = w / 2, cz = d / 2 + 2, h = r.i(38, 54);
        for (int k = 1; k <= h; k++) {
            int q = k < h / 3 ? 2 : k < 2 * h / 3 ? 1 : 0;
            String m = k / 6 % 2 == 0 ? "red_concrete" : "white_concrete";
            if (q == 0) v.set(cx, g + k, cz, k > h - 5 ? "lightning_rod" : "createdeco:industrial_iron_mesh_fence|iron_bars");
            else for (int p = -q; p <= q; p++) for (int t = -q; t <= q; t++) if (Math.abs(p) == q && Math.abs(t) == q) v.set(cx + p, g + k, cz + t, m); else if ((Math.abs(p) == q || Math.abs(t) == q) && k % 4 == 0) v.set(cx + p, g + k, cz + t, "iron_bars");
            if (q > 0) { v.set(cx, g + k, cz, "createdeco:industrial_iron_sheet_metal|iron_block"); v.set(cx, g + k, cz - 1, "ladder[facing=north]"); }
        }
        v.set(cx, g + h, cz, "lightning_rod");
        v.walls(1, g, 1, 7, g + 4, 6, a.wall, a.seed); a.air(2, g + 1, 2, 6, g + 3, 5); v.fill(1, g, 1, 7, g, 6, "smooth_stone"); a.innerDoor(3, g + 1, 1, N);
        a.rooms.furnish("server", 2, 2, 6, 5, g + 1, 3); a.rooms.loot(6, g + 1, 5, "electronics");
        return v;
    }

    /** Cráter de bombardeo. */
    static Vox crater(Rand r, int w, int d) {
        Vox v = new Vox(w, 14, d, 8);
        Arch a = new Arch(v, r);
        double cx = w / 2.0, cz = d / 2.0, R = Math.min(w, d) / 2.0 - 1;
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            double q = Math.hypot(x - cx, z - cz) / R + (Noise.fbm(a.seed, x * .2, z * .2) - .5) * .35;
            if (q < .85) {
                int dep = (int) Math.min(7, (1 - q / .85) * 9);
                for (int k = 0; k <= dep; k++) v.set(x, v.g - k, z, k == dep ? B.mix("coarse_dirt*3,gravel*2,tuff,cobbled_deepslate,magma_block").at(a.seed, x, 0, z) : B.AIR);
                if (dep >= 6) v.set(x, v.g - dep + 1, z, "water");
            } else if (q < 1.05) { v.set(x, v.g, z, "coarse_dirt"); if (r.chance(.6)) v.set(x, v.g + 1, z, r.pick("coarse_dirt", "gravel", "cobblestone", "coarse_dirt")); }
        }
        a.rooms.spawner((int) cx + 3, v.g - 4, (int) cz, Mobs.Kind.SPECIAL);
        return v;
    }

    /** Solar en ruinas: solo quedan muros y montones. */
    static Vox ruin(Rand r, int w, int d, Theme th) {
        Vox v = new Vox(w, 18, d, 1);
        Arch a = new Arch(v, r);
        a.randomStyle(0, .3);
        a.broken = .85;
        int x0 = 1, x1 = w - 2, z0 = 2, z1 = d - 2;
        v.fill(x0, 1, z0, x1, 1, z1, B.mix("cobblestone,gravel*2,andesite,coarse_dirt*2," + a.p.wall()), a.seed);
        for (int f = 0; f < 3; f++) { int y = 1 + f * 4; if (f > 0) a.slab(x0, z0, x1, z1, y); a.air(x0 + 1, y + 1, z0 + 1, x1 - 1, y + 3, z1 - 1); a.facade(x0, z0, x1, z1, y, 4); }
        v.fill((x0 + x1) / 2, 2, z0, (x0 + x1) / 2 + 1, 4, z0, B.AIR);
        Finish.shear(v, r, 13, 13, r.d(-1, 1), r.d(-1, 1) + .01, 0, 0, w - 1, d - 1);
        Finish.blast(v, r, w / 2.0, 7, d / 2.0, Math.min(w, d) * .42);
        Finish.settle(v, r, .6);
        for (int k = 0; k < 3 + w * d / 120; k++) Finish.rubble(v, r, r.i(x0, x1), r.i(z0, z1), r.i(3, 5), r.i(2, 4), B.mix(a.p.wall() + "*2,cobblestone*2,gravel*2,stone"));
        for (int k = 0; k < 2; k++) { int x = r.i(2, w - 3), z = r.i(3, d - 3); if (v.empty(x, 2, z)) a.rooms.loot(x, 2, z, r.pick("home", "storage", "trash")); }
        Homes.tree(v, r, r.i(3, w - 4), 2, r.i(4, d - 4), th);
        if (r.chance(.4)) a.rooms.spawner(w / 2, 2, d / 2, Mobs.Kind.WALKERS);
        return v;
    }

    /** Taller de Create con noria de agua: se puede poner en marcha. */
    static Vox mill(Rand r, int w, int d, double decay) {
        Vox v = new Vox(w, 18, d, 3);
        Arch a = new Arch(v, r);
        a.style(Arch.BRICK[r.i(4)], Arch.F_BRICK[0]);
        int g = 3, x0 = 1, x1 = w - 7, z0 = 3, z1 = d - 3, H = 6;
        v.fill(x0, g, z0, x1, g, z1, a.floor, a.seed);
        v.walls(x0, g, z0, x1, g + H, z1, a.wall, a.seed);
        a.air(x0 + 1, g + 1, z0 + 1, x1 - 1, g + H, z1 - 1);
        Homes.gable(a, r, x0, z0, x1, z1, g + H, "spruce", false);
        for (int z = z0 + 2; z < z1 - 1; z += 3) { v.set(x0, g + 3, z, "glass_pane"); v.set(x0, g + 2, z, "glass_pane"); }
        a.innerDoor((x0 + x1) / 2, g + 1, z0, N);
        a.rooms.workshop(x0 + 1, z0 + 2, x1 - 1, z1 - 1, g + 1);
        // canal y noria
        int cz = (z0 + z1) / 2, wx = x1 + 3;
        for (int z = 1; z < d - 1; z++) { v.fill(wx - 2, 0, z, wx + 2, g, z, B.mix("stone_bricks,mossy_stone_bricks,cobblestone"), a.seed); v.fill(wx - 1, 1, z, wx + 1, g, z, B.AIR); v.fill(wx - 1, 1, z, wx + 1, 1, z, "water"); }
        v.set(wx, g, cz, "create:water_wheel[facing=east]|spruce_fence");
        v.fill(x1 + 1, g, cz, wx - 1, g, cz, "create:shaft[axis=x]|iron_bars");
        v.set(x1, g, cz, "create:andesite_encased_shaft[axis=x]|iron_block");
        v.set(x1 - 1, g, cz, "create:gearbox[axis=z]|iron_block"); v.set(x1 - 1, g + 1, cz, "create:shaft[axis=y]|iron_bars"); v.set(x1 - 1, g + 2, cz, "create:cogwheel[axis=y]|iron_bars");
        v.fill(wx, g + 3, cz + 1, wx, g + 3, d - 2, "spruce_slab[type=top]"); v.set(wx, g + 3, cz - 1, B.AIR);
        v.set(wx, g + 1, cz + 1, "water"); 
        a.rooms.loot(x1 - 1, g + 1, z1 - 1, "workshop"); a.rooms.loot(x0 + 1, g + 1, z1 - 1, "workshop");
        a.sign((x0 + x1) / 2 + 1, g + 3, z0 - 1, N, "orange", true, "", "TALLER", "ENGRANAJES");
        return v;
    }

    static Vox cinema(Rand r, int w, int d, double decay) {
        Vox v = new Vox(w, 22, d, 1);
        Arch a = new Arch(v, r);
        a.style(r.pick(Arch.DECO[3], Arch.DECO[0], Arch.BRICK[2]), Arch.F_DECO[2]);
        int g = 1, x0 = 1, x1 = w - 2, z0 = 3, z1 = d - 2, h = 12, hall = z0 + 7;
        v.fill(0, g, 0, w - 1, g, z0 - 1, B.mix(PAVE), a.seed);
        v.fill(x0, g, z0, x1, g, z1, "red_terracotta");
        v.walls(x0, g, z0, x1, g + h, z1, a.wall, a.seed);
        a.air(x0 + 1, g + 1, z0 + 1, x1 - 1, g + h, z1 - 1);
        v.fill(x0, g + h + 1, z0, x1, g + h + 1, z1, "deepslate_tiles");
        v.fill(x0 + 1, g + 1, hall, x1 - 1, g + h, hall, B.mix("red_terracotta*3,brown_terracotta"), a.seed);
        for (int x : new int[]{x0 + 3, x1 - 4}) { v.fill(x, g + 1, hall, x + 1, g + 3, hall, B.AIR); a.rooms.keepOpen(x, hall); a.rooms.keepOpen(x + 1, hall); }
        v.fill(w / 2 - 2, g + 1, z0, w / 2 + 2, g + 3, z0, B.AIR);
        a.rooms.furnish("lobby", x0 + 1, z0 + 1, x1 - 1, hall - 1, g + 1, 5);
        for (int z = hall + 6; z < z1 - 1; z += 2) { int up = Math.min(5, (z - hall - 6) / 3); for (int x = x0 + 1; x < x1; x++) { for (int k = 0; k <= up; k++) if (k > 0) v.fill(x, g + k, z, x, g + k, z + 1, "gray_wool"); if (Math.abs(x - w / 2) > 1 && r.chance(.85)) v.set(x, g + 1 + up, z, "create:red_seat|crimson_stairs[facing=south]"); } }
        v.fill(x0 + 3, g + 3, hall + 1, x1 - 3, g + 9, hall + 1, B.mix("white_concrete*9,air"), a.seed);
        // marquesina luminosa
        v.fill(x0, g + 5, 0, x1, g + 7, z0 - 1, "red_concrete"); v.fill(x0 + 1, g + 6, 0, x1 - 1, g + 6, 0, "white_concrete");
        for (int k = 0; k < 3; k++) if (v.in(w / 2, g + 8 + k * 2, 1)) v.fill(w / 2, g + 8 + k * 2, 1, w / 2, g + 9 + k * 2, 1, k % 2 == 0 ? "yellow_concrete" : "red_concrete");
        a.sign(w / 2 - 1, g + 4, z0 - 1, N, "yellow", true, "HOY", "LA NOCHE", "DE LOS", "VIVOS");
        a.rooms.spawner(w / 2, g + 1, hall + 4, Mobs.Kind.WALKERS); a.rooms.loot(x1 - 1, g + 1, hall + 3, "camp");
        damage(v, r, decay, x0, z0, x1, z1, g + h, "bricks");
        return v;
    }
}
