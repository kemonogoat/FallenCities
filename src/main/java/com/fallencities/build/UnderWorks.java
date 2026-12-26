package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Obras de las ciudades subterráneas (plan/Undercity): lo que se cayó, lo que cuelga entre edificios, el viaducto, la plaza y la boca. El frente mira al norte. */
public final class UnderWorks {
    private static final String RUBBLE = "cobblestone*3,gravel*2,stone,andesite,cobbled_deepslate*2,bricks", CONC = "smooth_stone*4,andesite*3,polished_andesite*2,stone,cobblestone";
    /** Primera fila de fachada y fondo de una torre, como en {@link Toppled}. */
    private static final int Z0 = 3, DEEP = 21;

    private UnderWorks() {}

    public static Vox make(String kind, int w, int d, int size, long seed) {
        Rand r = new Rand(seed);
        Vox v = switch (kind) {
            case "lie" -> lie(r, w, d);
            case "lean" -> lean(r, w, d, size);
            case "pancake" -> pancake(r, w, d, size);
            case "span", "drop", "train" -> span(r, w, d, size, kind);
            case "plaza" -> plaza(r, w);
            case "mouth" -> mouth(r, w);
            case "shrine" -> shrine(r, w);
            default -> new Vox(w, 1, d, 0);
        };
        Finish.last(v, r, .8, Theme.DRY, false, kind.equals("mouth") ? .3 : .8, 0);
        return v;
    }

    /** Torre tumbada que cruza la calle y aplasta lo de enfrente. Las 44 filas del fondo son su parcela. */
    private static Vox lie(Rand r, int w, int d) {
        Vox v = Toppled.make(r, w, d - 12, "toppled", .85);
        int out = d - 44;
        for (int z = 0; z < out; z++) for (int x = 0; x < w; x++) {
            for (int y = 0; y <= v.g; y++) v.set(x, y, z, (BlockState) null);
            if (x > 3 && x < w - 4 && z > 1) for (int y = v.g + 1; y < v.g + 15; y++) if (v.get(x, y, z) == null) v.set(x, y, z, B.AIR);
        }
        return v;
    }

    /** Torre que cayó contra la de enfrente y quedó apoyada en su azotea. Fondo: 22 de su parcela, la calle y la otra. size = alto de la otra. */
    private static Vox lean(Rand r, int w, int d, int size) {
        int pz = d - 22 + Z0, wall = d - 22 - 9 - 2;
        double q = Math.atan2(pz - wall, size), len = Math.min(56, Math.hypot(pz - wall, size) * r.d(1.35, 1.6));
        String use = r.pick("flat", "flat", "hotel", "office");
        int H = use.equals("office") ? 5 : 4, floors = Math.max(5, (int) (len / H));
        Vox t = Urban.tower(r, w, DEEP, floors, use, 0, .8), v = new Vox(w, 8 + (int) (floors * H * Math.cos(q) + DEEP * Math.sin(q)) + 4, d, 4);
        v.fill(0, v.g, d - 22, w - 1, v.g, d - 1, B.mix("andesite*3,gravel*3,smooth_stone*3,cobbled_deepslate*2,coarse_dirt*2"), r.next());
        tilt(t, v, t.g, t.g + floors * H + 1, 0, pz, v.g - 1, q, r);
        for (int k = 0; k < 4; k++) Finish.blast(v, r, r.chance(.5) ? 2 : w - 3, v.g + r.d(6, floors * H * .7), r.i(wall, d - 6), r.d(2.4, 4.4));
        for (int k = 0; k < 6; k++) Finish.rubble(v, r, r.i(2, w - 3), r.i(d - 20, d - 3), r.i(4, 6), r.i(3, 6), B.mix(RUBBLE));
        loot(v, r, 3, d - 20, w - 4, d - 4, 2);
        return v;
    }

    /** Como en {@link Toppled}, pero además deja hueco dentro: así se abre paso por el edificio contra el que cae. */
    private static void tilt(Vox t, Vox v, int y0, int y1, int ox, double pz, double py, double q, Rand r) {
        double c = Math.cos(q), s = Math.sin(q);
        long seed = r.next();
        for (int y = v.g + 1; y < v.sy; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < t.sx; x++) {
            BlockState b = null;
            boolean in = false;
            for (int k = 0; k < 2 && b == null; k++) {
                double dz = z - pz, dy = y + k * .5 - py;
                int sy = (int) Math.round(-dz * s + dy * c) + y0, sz = (int) Math.round(dz * c + dy * s) + Z0;
                if (sy < y0 || sy > y1) continue;
                in |= sz >= Z0 && sz <= t.sz - 4 && x > 1 && x < t.sx - 2;
                int m = t.trait(x, sy, sz);
                if ((m & Vox.GLASS) != 0 ? Rand.at(seed, x, sy, sz) < .4 : (m & Vox.SOLID) != 0) b = t.get(x, sy, sz);
            }
            if (b != null && !b.hasBlockEntity()) v.set(ox + x, y, z, b); else if (in && v.get(ox + x, y, z) == null) v.set(ox + x, y, z, B.AIR);
        }
    }

    /** Plantas apiladas como tortitas: cada forjado, corrido y algo ladeado, sobre los escombros del de abajo. */
    private static Vox pancake(Rand r, int w, int d, int floors) {
        Vox v = new Vox(w, 5 + floors * 3 + 14, d, 4);
        long s = r.next();
        B.Mix m = B.mix(RUBBLE), slab = B.mix(CONC), wall = B.mix(r.pick("light_gray_concrete*3,smooth_stone*2,andesite", "bricks*4,smooth_stone", "white_terracotta*4,light_gray_terracotta", "white_concrete*4,smooth_quartz"));
        v.fill(0, v.g, 0, w - 1, v.g, d - 1, B.mix("andesite*3,gravel*3,smooth_stone*3,cobbled_deepslate*2"), s);
        double y = v.g + 1.5, tx = 0, tz = 0;
        for (int f = 0; f < floors; f++) {
            tx += r.d(-.05, .05); tz += r.d(-.05, .05); tx = Math.max(-.14, Math.min(.14, tx)); tz = Math.max(-.14, Math.min(.14, tz));
            int ox = r.i(-2, 2), oz = r.i(-2, 2), x0 = Math.max(0, 2 + ox), x1 = Math.min(w - 1, w - 3 + ox), z0 = Math.max(0, 2 + oz), z1 = Math.min(d - 1, d - 3 + oz);
            for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) {
                double n = Noise.fbm(s + f, x * .2, z * .2);
                boolean edge = x == x0 || x == x1 || z == z0 || z == z1;
                if (n > (edge ? .66 : .8)) continue;
                int h = (int) Math.round(y + (x - w / 2.) * tx + (z - d / 2.) * tz);
                v.set(x, h, z, slab.at(s, x, h, z));
                if (n < .5 && !edge) v.set(x, h - 1, z, m.at(s, x, h - 1, z));
                if (edge && n < .5) { v.set(x, h + 1, z, wall.at(s, x, h, z)); if (n < .36) v.set(x, h + 2, z, wall.at(s, x, h + 1, z)); }
            }
            y += r.pick(1.6, 2., 2., 2.6, 4.);
        }
        Finish.settle(v, r, .3);
        for (int k = 0; k < 7; k++) Finish.rubble(v, r, r.i(1, w - 2), r.chance(.5) ? r.i(0, 3) : d - 1 - r.i(0, 3), r.i(3, 6), r.i(2, 5), m);
        for (int k = 0; k < 14; k++) { int x = r.i(2, w - 3), z = r.i(2, d - 3), n = r.i(1, 3); for (int h = v.sy - 5; h > v.g; h--) if (v.solid(x, h, z)) { for (int q = 1; q <= n; q++) v.set(x, h + q, z, "iron_bars"); break; } } // ferralla
        loot(v, r, 2, 2, w - 3, d - 3, 2);
        return v;
    }

    /** Barriles y un spawner a cubierto, donde haya suelo. */
    private static void loot(Vox v, Rand r, int x0, int z0, int x1, int z1, int n) {
        Rooms rooms = new Rooms(v, r);
        for (int k = 0, c = 0; k < 500 && c <= n; k++) {
            int x = r.i(x0, x1), y = v.g + r.i(1, 9), z = r.i(z0, z1);
            if (!v.solid(x, y - 1, z) || !v.empty(x, y, z) || !v.empty(x, y + 1, z)) continue;
            if (c++ < n) rooms.loot(x, y, z, "undercity", Direction.UP); else rooms.spawner(x, y, z, r.chance(.4) ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS);
        }
    }

    /** Pasarela a lo largo de x entre dos fachadas, rota por el medio. */
    public static Vox bridge(int len, long seed) {
        Rand r = new Rand(seed);
        Vox v = new Vox(len, 7, 5, 1);
        int cut = r.i(len / 3, len * 2 / 3), gap = r.i(1, 3);
        long s = r.next();
        B.Mix deck = B.mix("polished_andesite*3,smooth_stone*3,andesite"), glass = B.mix("light_blue_stained_glass_pane*2,iron_bars*2,air*4");
        for (int x = 0; x < len; x++) for (int z = 0; z < 5; z++) {
            double off = Math.abs(x - cut) - gap - (Rand.at(s, x, z) - .5) * 3;
            if (off < 0) continue;
            boolean side = z == 0 || z == 4;
            v.set(x, 1, z, deck.at(s, x, 1, z));
            if (side) { v.set(x, 0, z, "polished_deepslate"); for (int y = 2; y < 5; y++) v.set(x, y, z, x % 4 == 0 ? B.s("light_gray_concrete") : y == 2 ? B.s("smooth_stone") : glass.at(s, x, y, z)); }
            else for (int y = 2; y < 5; y++) v.set(x, y, z, B.AIR);
            if (off > 2) v.set(x, 5, z, side || Rand.at(s + 1, x, z) < .7 ? B.s("smooth_stone") : B.AIR);
        }
        Finish.connect(v);
        return v;
    }

    /** Un tramo de 12 del viaducto: pilar, tablero con vía y, si toca, un vagón. drop = el tablero cayó y hace rampa hasta el suelo. */
    private static Vox span(Rand r, int w, int d, int high, String kind) {
        int g = high + 7, m = w / 2;
        Vox v = new Vox(w, g + 9, d, g);
        long s = r.next();
        B.Mix con = B.mix(CONC), bed = B.mix("gravel*3,andesite,cobblestone");
        v.fill(m - 1, 0, 0, m + 1, g - 2, 2, con, s);
        v.fill(0, g - 1, 0, w - 1, g - 1, 2, con, s);
        v.fill(1, g - 2, 0, w - 2, g - 2, 2, con, s);
        boolean drop = kind.equals("drop");
        for (int z = 0; z < d; z++) {
            int y = !drop || z < 3 ? g : g - (int) Math.round((z - 2) * (high - 1) / (double) (d - 2));
            if (drop && z >= 3 && z <= 4) continue; // por aquí se partió
            for (int x = 0; x < w; x++) {
                if (drop && Rand.at(s, x, z) < .12) continue;
                v.set(x, y, z, x == 0 || x == w - 1 || drop ? con.at(s, x, y, z) : bed.at(s, x, y, z));
                v.set(x, y - 1, z, con.at(s, x, y - 1, z));
                if (x == 0 || x == w - 1) { if (Rand.at(s + 1, x, z) < (drop ? .3 : .85)) v.set(x, y + 1, z, z % 4 == 0 ? "polished_deepslate" : "createdeco:industrial_iron_bars|iron_bars"); }
                else if (x == m && !drop && Rand.at(s + 2, z, 0) < .9) v.set(x, y + 1, z, "rail[shape=north_south]");
            }
        }
        if (kind.equals("train")) wagon(v, r, m - 1, g + 1, 0, d);
        return v;
    }

    /** Vagón de metro abandonado, de 3 de ancho por dentro de sus chapas. */
    private static void wagon(Vox v, Rand r, int x0, int y, int z0, int len) {
        String c = r.pick("red", "blue", "orange", "cyan", "yellow");
        long s = r.next();
        int x1 = x0 + 3;
        x0--;
        for (int z = z0; z < z0 + len - 1; z++) for (int x = x0; x <= x1; x++) {
            boolean side = x == x0 || x == x1, end = z == z0 || z == z0 + len - 2, door = side && (z - z0) % 5 == 3;
            v.set(x, y, z, side || end ? "polished_blackstone" : "smooth_stone");
            for (int k = 1; k < 4; k++) v.set(x, y + k, z, !side && !end || door && k < 3 && Rand.at(s, z, x) < .6 ? B.AIR : k == 2 ? Rand.at(s, x, y + k, z) < .45 ? B.AIR : B.s("gray_stained_glass_pane") : B.s(k == 1 ? c + "_terracotta" : "light_gray_concrete"));
            v.set(x, y + 4, z, "light_gray_concrete");
        }
        new Rooms(v, r).loot(x0 + 1, y + 1, z0 + 2, "metro", Direction.UP);
    }

    /** Plaza central: pavimento en anillos, un estanque seco con el monumento derribado y el último campamento de los de abajo. */
    private static Vox plaza(Rand r, int w) {
        Vox v = new Vox(w, 26, w, 2);
        long s = r.next();
        int g = v.g, c = w / 2;
        B.Mix a = B.mix("smooth_stone*4,polished_andesite*2,andesite"), b = B.mix("polished_deepslate*3,deepslate_tiles*2,cracked_deepslate_tiles"), hole = B.mix("cobbled_deepslate*3,tuff*2,andesite");
        for (int z = 0; z < w; z++) for (int x = 0; x < w; x++) {
            double q = Math.hypot(x - c, z - c);
            boolean ray = Math.abs(x - c) == Math.abs(z - c) || x == c || z == c;
            v.set(x, 0, z, "deepslate"); v.set(x, 1, z, "deepslate");
            v.set(x, g, z, Noise.fbm(s, x * .13, z * .13) > .72 ? hole.at(s, x, g, z) : (int) q % 7 == 0 || ray && q > 11 ? b.at(s, x, g, z) : a.at(s, x, g, z));
            if (q <= 10.5) { v.set(x, g - 1, z, b.at(s, x, 1, z)); v.set(x, g, z, B.AIR); }
            if (q > 9.3 && q <= 10.5) { v.set(x, g, z, "polished_deepslate"); if (Rand.at(s, x, z) < .85) v.set(x, g + 1, z, "polished_deepslate_slab"); }
        }
        // pedestal con los pies de la estatua y el cuerpo caído al lado
        v.fill(c - 3, g, c - 3, c + 3, g + 1, c + 3, b, s);
        v.fill(c - 2, g + 2, c - 2, c + 2, g + 4, c + 2, B.mix("polished_andesite*3,andesite,chiseled_deepslate"), s);
        B.Mix copper = B.mix("waxed_oxidized_cut_copper*4,waxed_weathered_cut_copper");
        v.fill(c - 1, g + 5, c - 1, c - 1, g + 8, c, copper, s); v.fill(c + 1, g + 5, c - 1, c + 1, g + 6, c, copper, s);
        for (int k = 0; k < 13; k++) { int x = c + 5 + k, t = k == 7 || k == 8 || k == 12 ? 0 : 1; for (int z = c - 4 - t; z <= c - 4 + t; z++) for (int y = 0; y <= t + 1; y++) v.set(x, g + (x < c + 10 ? 0 : 1) + y, z, copper.at(s, x, y, z)); }
        v.fill(c + 9, g + 1, c - 9, c + 10, g + 2, c - 6, copper, s); // el brazo
        for (int k = 0; k < 8; k++) {
            int x = c + (int) Math.round(Math.cos(k * Math.PI / 4 + .39) * 16), z = c + (int) Math.round(Math.sin(k * Math.PI / 4 + .39) * 16);
            v.set(x, g + 1, z, "polished_deepslate"); for (int y = 2; y < 6; y++) v.set(x, g + y, z, "polished_deepslate_wall");
            v.set(x, g + 6, z, k % 3 == 0 ? "soul_lantern" : "lantern");
        }
        Rooms rooms = new Rooms(v, r);
        for (int k = 0; k < 3; k++) { // tiendas de campaña
            int x = 4 + k * 7, z = w - 9, h = g + 1;
            for (int q = 0; q < 5; q++) { String wool = r.pick("green_terracotta", "brown_terracotta", "light_gray_terracotta"); v.set(x, h, z + q, wool); v.set(x + 4, h, z + q, wool); v.set(x + 1, h + 1, z + q, wool); v.set(x + 3, h + 1, z + q, wool); v.set(x + 2, h + 2, z + q, wool); }
            rooms.loot(x + 2, h, z + 4, k == 0 ? "undercity" : r.pick("survivor", "undercity"), Direction.UP);
        }
        v.set(13, g + 1, w - 13, "soul_campfire[lit=true]");
        rooms.loot(c, g + 2, c - 3, "undercity", Direction.UP); rooms.loot(c + 6, g, c + 5, "undercity", Direction.UP);
        rooms.spawner(c - 7, g, c - 4, Mobs.Kind.SPECIAL); rooms.spawner(6, g + 1, 8, Mobs.Kind.WALKERS); rooms.spawner(w - 7, g + 1, w - 14, Mobs.Kind.WALKERS);
        for (int k = 0; k < 6; k++) Finish.rubble(v, r, r.chance(.5) ? r.i(2, 9) : w - 1 - r.i(2, 9), r.i(3, 14), r.i(2, 4), r.i(2, 3), B.mix(RUBBLE));
        return v;
    }

    /** Ciudad de pizarra profunda con el marco en medio, para cuando no se puede montar la del juego. */
    private static Vox shrine(Rand r, int w) {
        Vox v = new Vox(w, 34, w, 2);
        int g = v.g, c = w / 2;
        long s = r.next();
        B.Mix brick = B.mix("deepslate_bricks*4,cracked_deepslate_bricks*2,deepslate_tiles*2,cracked_deepslate_tiles,polished_deepslate"), pave = B.mix("deepslate_tiles*4,cracked_deepslate_tiles*2,polished_deepslate*2,cobbled_deepslate"), rug = B.mix("gray_wool*4,light_gray_wool");
        for (int z = 0; z < w; z++) for (int x = 0; x < w; x++) {
            int a = Math.abs(x - c), b = Math.abs(z - c);
            v.set(x, 0, z, "deepslate"); v.set(x, 1, z, "deepslate");
            boolean walk = a <= 1 || b <= 1 || a == 30 || b == 30;
            v.set(x, g, z, walk && Noise.fbm(s, x * .2, z * .2) < .66 ? rug.at(s, x, g, z) : pave.at(s, x, g, z));
        }
        // estrado con el marco
        for (int k = 0; k < 4; k++) v.fill(c - 16 + k, g + 1 + k, c - 7 + k, c + 16 - k, g + 1 + k, c + 7 - k, brick, s);
        int f = g + 5;
        for (int x = c - 11; x <= c + 11; x++) for (int y = f; y < f + 15; y++) for (int z = c - 1; z <= c + 1; z++) {
            int e = Math.min(Math.min(x - c + 11, c + 11 - x), Math.min(y - f, f + 14 - y));
            if (e < 2) v.set(x, y, z, "reinforced_deepslate");
        }
        for (int k = -1; k <= 1; k += 2) for (int q = -1; q <= 1; q += 2) { int x = c + k * 14, z = c + q * 5; for (int y = g + 1; y < g + 14; y++) v.set(x, y, z, brick.at(s, x, y, z)); v.set(x, g + 14, z, "soul_lantern"); }
        Rooms rooms = new Rooms(v, r);
        // casas largas y muros a los lados de los pasillos, con el techo a medias
        for (int k = -1; k <= 1; k += 2) for (int q = -1; q <= 1; q += 2) for (int n = 0; n < 4; n++) {
            int x = c + k * (n % 2 == 0 ? 13 : 41), z = c + q * (n < 2 ? 21 : 42), a = r.i(6, 9), b = n < 2 ? 6 : r.i(6, 8), h = r.i(6, 9);
            for (int dz = -b; dz <= b; dz++) for (int dx = -a; dx <= a; dx++) {
                boolean wall = Math.abs(dx) == a || Math.abs(dz) == b;
                int top = h - (int) (7 * Math.max(0, Noise.fbm(s + 5, (x + dx) * .12, (z + dz) * .12) - .45) * 2);
                for (int y = 1; y <= h; y++) if (wall && y <= top && !(Math.abs(dx) <= 1 && y < 4 && dz * q == -b)) v.set(x + dx, g + y, z + dz, (y - 1) % 4 == 3 ? B.s("polished_deepslate") : brick.at(s, x + dx, y, z + dz));
                if (!wall && top >= h && Noise.fbm(s + 6, (x + dx) * .2, (z + dz) * .2) < .56) v.set(x + dx, g + h, z + dz, dx % 4 == 0 ? B.s("dark_oak_log[axis=z]") : B.s("dark_oak_planks"));
            }
            v.set(x - a + 1, g + 1, z, "soul_lantern");
            rooms.loot(x + a - 1, g + 1, z + q * (b - 1), "undercity", Direction.UP);
            if (n == 3) rooms.spawner(x, g + 1, z, Mobs.Kind.SPECIAL);
        }
        for (int k = 0; k < 24; k++) { int x = r.i(3, w - 4), z = r.i(3, w - 4); if (v.empty(x, g + 1, z)) v.set(x, g + 1, z, r.pick("candle[candles=3,lit=true]", "skeleton_skull", "soul_lantern", "cobbled_deepslate_wall")); }
        return v;
    }

    /** Boca en la superficie: templete de metro medio hundido. El hueco de la escalera lo pone gen/UndercityGen, dentro del cuadro central de 11. */
    private static Vox mouth(Rand r, int w) {
        Vox v = new Vox(w, 14, w, 1);
        int g = v.g, c = w / 2, a = c - 7, b = c + 7;
        long s = r.next();
        B.Mix pave = B.mix("smooth_stone*4,andesite*2,polished_andesite*2,cobblestone,gravel"), wall = B.mix("light_gray_concrete*4,smooth_stone*2,stone,andesite"), roof = B.mix("gray_concrete*4,polished_deepslate*2,cobbled_deepslate");
        for (int z = 0; z < w; z++) for (int x = 0; x < w; x++) {
            int q = Math.max(Math.abs(x - c), Math.abs(z - c));
            if (q > 9 && Noise.n2(s, x * .4, z * .4) > .5) continue;
            v.set(x, 0, z, "stone"); v.set(x, g, z, pave.at(s, x, g, z));
        }
        for (int z = a; z <= b; z++) for (int x = a; x <= b; x++) {
            boolean ex = x == a || x == b, ez = z == a || z == b;
            double n = Noise.fbm(s + 1, x * .16, z * .16);
            for (int y = 1; y < 6; y++) v.set(x, g + y, z, B.AIR);
            int t = ex ? z - c : x - c;
            if (ex || ez) {
                if (ex && ez || Math.abs(t) == 3) for (int y = 1; y < 6; y++) v.set(x, g + y, z, wall.at(s, x, y, z));
                else if (Math.abs(t) > 3) { v.set(x, g + 1, z, wall.at(s, x, 1, z)); for (int y = 2; y < 5; y++) if (Rand.at(s, x, y, z) < .5) v.set(x, g + y, z, "gray_stained_glass_pane"); }
                v.set(x, g + 5, z, roof.at(s, x, 5, z));
            }
            if (n < .62) { v.set(x, g + 6, z, roof.at(s, x, 6, z)); if (ex || ez) v.set(x, g + 7, z, "polished_deepslate_slab"); }
        }
        for (int k = -2; k <= 2; k++) { v.set(c + k, g + 7, a, "polished_deepslate"); for (int y = 8; y < 11; y++) v.set(c + k, g + y, a, y == 9 && Math.abs(k) < 2 ? "white_concrete" : "red_concrete"); }
        for (int k = 0; k < 4; k++) Finish.rubble(v, r, r.chance(.5) ? 2 : w - 3, r.chance(.5) ? 3 : w - 4, 2, 2, B.mix(RUBBLE));
        return v;
    }
}
