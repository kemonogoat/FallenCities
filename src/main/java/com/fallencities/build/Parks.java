package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Zonas verdes que alguien sigue cuidando, plazas y la biblioteca. Los descuidados siguen en {@link Civic#park}. */
final class Parks {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;

    private Parks() {}

    /** Parque limpio: césped, caminos, setos, bancos y farolas, en tres trazados. */
    static Vox garden(Rand r, int w, int d, Theme th) {
        Vox v = new Vox(w, 34, d, 3);
        int g = 3, cx = w / 2, cz = d / 2, kind = r.i(3);
        long seed = r.next();
        String way = r.pick("smooth_sandstone", "polished_andesite", "packed_mud", "gravel");
        v.fill(0, g, 0, w - 1, g, d - 1, th == Theme.DRY ? "coarse_dirt" : "grass_block");
        v.fill(0, g - 1, 0, w - 1, g - 1, d - 1, "dirt");
        // seto y verja, con entradas en el eje
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) if ((x == 0 || z == 0 || x == w - 1 || z == d - 1) && Math.abs(x - cx) > 2 && Math.abs(z - cz) > 2)
            v.set(x, g + 1, z, (x + z) % 6 == 0 ? "stone_brick_wall" : th == Theme.DRY ? "iron_bars" : "oak_leaves[persistent=true]");
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            double q = Math.hypot(x - cx, z - cz);
            boolean path = switch (kind) {
                case 0 -> Math.abs(x - cx) < 2 || Math.abs(z - cz) < 2 || Math.abs(q - Math.min(w, d) * .36) < 1.2; // francés
                case 1 -> Math.abs(x - cx - Math.sin(z * .22) * w * .16) < 1.6 || Math.abs(z - cz - Math.sin(x * .2 + 1) * d * .13) < 1.6; // inglés
                default -> Math.abs(Math.abs(x - cx) - Math.abs(z - cz)) < 2 || Math.max(Math.abs(x - cx), Math.abs(z - cz)) == Math.min(w, d) / 2 - 4; // en aspa
            };
            if (path) { v.set(x, g, z, way); if (x > 0 && z > 0 && x < w - 1 && z < d - 1) v.set(x, g + 1, z, B.AIR); }
        }
        if (kind == 1) pond(v, seed, cx + w / 6, cz + d / 6, g, Math.min(w, d) / 5 + 1);
        else {
            int n = Math.min(17, Math.min(w, d) / 2 | 1);
            Vox m = Statues.make(r, n);
            for (int z = 0; z < n; z++) for (int x = 0; x < n; x++) if (Math.hypot(x - n / 2, z - n / 2) < n / 2.0 + 1.5) v.set(cx - n / 2 + x, g, cz - n / 2 + z, way);
            v.paste(m, cx - n / 2, g - m.g, cz - n / 2);
            if (kind == 0) for (int i : new int[]{-1, 1}) for (int j : new int[]{-1, 1}) bed(v, r, cx + i * w * 3 / 10, cz + j * d * 3 / 10, g, w > 40 ? 4 : 2);
        }
        for (int k = 0, m = w * d / 110; k < m; k++) {
            int x = r.i(3, w - 4), z = r.i(3, d - 4);
            boolean ok = true;
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) ok &= lawn(v, x + i, g, z + j);
            for (int i = -4; i <= 4 && ok; i++) for (int j = -4; j <= 4; j++) ok &= v.empty(x + i, g + 6, z + j) || !v.solid(x + i, g + 1, z + j);
            if (ok) Homes.tree(v, r, x, g + 1, z, th == Theme.DRY ? Theme.TEMPERATE : th);
        }
        furniture(v, r, g, way);
        for (int z = 1; z < d - 1; z++) for (int x = 1; x < w - 1; x++) if (lawn(v, x, g, z) && th != Theme.DRY && Noise.n2(seed + 4, x * .3, z * .3) > .72 && r.chance(.45)) v.set(x, g + 1, z, r.pick("dandelion", "poppy", "oxeye_daisy", "azure_bluet", "short_grass"));
        return v;
    }

    private static boolean lawn(Vox v, int x, int g, int z) { var s = v.get(x, g, z); return s != null && (s.is(B.s("grass_block").getBlock()) || s.is(B.s("coarse_dirt").getBlock())) && v.empty(x, g + 1, z); }

    /** Bancos, papeleras y farolas al borde de los caminos, mirando hacia ellos. */
    private static void furniture(Vox v, Rand r, int g, String way) {
        var p = B.s(way).getBlock();
        int n = 0;
        for (int k = 0; k < v.sx * v.sz / 12 && n < v.sx * v.sz / 90; k++) {
            int x = r.i(2, v.sx - 3), z = r.i(2, v.sz - 3);
            if (!lawn(v, x, g, z)) continue;
            for (Direction f : new Direction[]{N, S, E, W}) {
                var s = v.get(x + f.getStepX(), g, z + f.getStepZ());
                if (s == null || !s.is(p)) continue;
                if (n++ % 2 == 0) { // farola
                    v.fill(x, g + 1, z, x, g + 4, z, "createdeco:industrial_iron_mesh_fence|cobblestone_wall");
                    v.set(x, g + 5, z, "lantern");
                } else {
                    Direction q = f.getClockWise();
                    for (int i = 0; i < 2; i++) if (lawn(v, x + q.getStepX() * i, g, z + q.getStepZ() * i)) v.set(x + q.getStepX() * i, g + 1, z + q.getStepZ() * i, B.f("spruce_stairs", f.getOpposite()));
                }
                break;
            }
        }
    }

    private static void bed(Vox v, Rand r, int cx, int cz, int g, int q) {
        String a = r.pick("red_tulip", "orange_tulip", "pink_tulip"), b = r.pick("white_tulip", "cornflower", "allium");
        for (int z = -q; z <= q; z++) for (int x = -q; x <= q; x++) {
            int m = Math.max(Math.abs(x), Math.abs(z));
            if (!lawn(v, cx + x, g, cz + z)) continue;
            v.set(cx + x, g + 1, cz + z, m == q ? "azalea" : m % 2 == 0 ? a : b);
        }
    }

    private static void pond(Vox v, long seed, int cx, int cz, int g, int q) {
        for (int z = -q - 3; z <= q + 3; z++) for (int x = -q - 3; x <= q + 3; x++) {
            double k = Math.hypot(x, z * 1.25) + Noise.n2(seed, x * .3 + 40, z * .3 + 40) * 2.4 - 1.2;
            int X = cx + x, Z = cz + z;
            if (X < 2 || Z < 2 || X > v.sx - 3 || Z > v.sz - 3 || k > q + 1) continue;
            if (k > q) { v.set(X, g, Z, "mossy_cobblestone"); v.set(X, g + 1, Z, Rand.at(seed, X, Z) < .25 ? B.s("mossy_cobblestone_slab") : B.AIR); continue; }
            v.set(X, g, Z, "water"); v.set(X, g + 1, Z, Rand.at(seed, X, Z) < .12 ? B.s("lily_pad") : B.AIR);
            v.set(X, g - 1, Z, k < q - 2 ? "water" : "clay"); v.set(X, g - 2, Z, "clay");
        }
        for (int x = -q - 3; x <= q + 3; x++) for (int z = -1; z <= 1; z++) { // puente
            int X = cx + x, Z = cz + z;
            if (X < 1 || X > v.sx - 2) continue;
            v.set(X, g + 1, Z, z == 0 || Math.abs(x) < q + 3 ? B.s("spruce_slab") : B.AIR);
            if (z != 0 && Math.abs(x) <= q + 2) { v.set(X, g + 1, Z, "spruce_planks"); v.set(X, g + 2, Z, "spruce_fence"); }
        }
    }

    /** Plaza dura con monumento, soportales de árboles en alcorque y quioscos. */
    static Vox plaza(Rand r, int w, int d, Theme th) {
        Vox v = new Vox(w, 34, d, 3);
        Arch a = new Arch(v, r);
        int g = 3, cx = w / 2, cz = d / 2, n = Math.min(19, Math.min(w, d) / 2 | 1);
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            double q = Math.hypot(x - cx, z - cz);
            boolean ray = (int) (q / 4) % 2 == 0;
            v.set(x, g, z, (x % 8 == 0 || z % 8 == 0) && q > n / 2.0 + 3 ? "polished_andesite" : ray ? "smooth_stone" : r.chance(.1) ? "cracked_stone_bricks" : "stone_bricks");
            v.set(x, g - 1, z, "stone");
        }
        Vox m = Statues.make(r, n);
        v.paste(m, cx - n / 2, g - m.g, cz - n / 2);
        for (int x = 4; x < w - 3; x += 8) for (int z : new int[]{4, d - 5}) { v.set(x, g, z, "grass_block"); Homes.tree(v, r, x, g + 1, z, th == Theme.DRY ? Theme.TEMPERATE : th); }
        for (int k : new int[]{2, w - 7}) { // quioscos
            int z = cz - 2;
            v.walls(k, g + 1, z, k + 4, g + 3, z + 3, B.mix("createdeco:verdant_bricks|green_terracotta"), a.seed);
            a.air(k + 1, g + 1, z + 1, k + 3, g + 3, z + 2);
            v.fill(k - 1, g + 4, z - 1, k + 5, g + 4, z + 4, "waxed_oxidized_cut_copper_slab");
            v.fill(k + 1, g + 2, z, k + 3, g + 3, z, B.AIR); v.fill(k + 1, g + 1, z, k + 3, g + 1, z, "spruce_slab[type=top]");
            v.fill(k + 2, g + 1, z + 3, k + 2, g + 2, z + 3, B.AIR);
            a.rooms.loot(k + 1, g + 1, z + 2, "food");
        }
        for (int k = 0; k < w * d / 160; k++) { int x = r.i(3, w - 4), z = r.i(3, d - 4); if (v.empty(x, g + 1, z) && Math.hypot(x - cx, z - cz) > n / 2.0 + 2 && v.empty(x, g + 2, z)) v.set(x, g + 1, z, B.f("spruce_stairs", r.pick(N, S, E, W))); }
        return v;
    }

    /** Biblioteca con sala de lectura de doble altura, galería y cúpula. */
    static Vox library(Rand r, int w, int d, double decay) {
        Vox v = new Vox(w, 34, d, 1);
        Arch a = new Arch(v, r);
        a.style(r.pick(Arch.DECO[0], Arch.DECO[1], Arch.DECO[2]), Arch.F_DECO[0]);
        a.rooms.wood = r.pick("dark_oak", "spruce");
        a.broken = .2 + decay * .3;
        int g = 1, x0 = 2, x1 = w - 3, z0 = 7, z1 = d - 3, H = 5, top = g + 2 * H, cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix("polished_andesite*3,andesite,stone"), a.seed);
        v.fill(x0, g, z0, x1, g, z1, a.rooms.wood + "_planks");
        for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) if ((x + z) % 2 == 0 && Math.abs(x - cx) < 6 && Math.abs(z - cz) < 6) v.set(x, g, z, "polished_diorite");
        for (int f = 0; f < 2; f++) a.facade(x0, z0, x1, z1, g + f * H, H);
        a.air(x0 + 1, g + 1, z0 + 1, x1 - 1, top - 1, z1 - 1);
        int q = Math.min(x1 - x0, z1 - z0) / 2 - 5; // radio del hueco central
        for (int z = z0 + 1; z < z1; z++) for (int x = x0 + 1; x < x1; x++) {
            boolean well = Math.abs(x - cx) <= q && Math.abs(z - cz) <= q;
            if (!well) v.set(x, g + H, z, a.rooms.wood + "_planks");
            else if (Math.abs(x - cx) == q || Math.abs(z - cz) == q) { v.set(x, g + H, z, a.rooms.wood + "_planks"); v.set(x, g + H + 1, z, a.rooms.wood + "_fence"); }
        }
        for (int f = 0; f < 2; f++) { // estantes en peines contra los muros
            int y = g + f * H + 1;
            for (int z = z0 + 2; z < z1 - 1; z += 3) for (int s = 0; s < 2; s++) for (int k = 0; k < 3; k++) {
                int x = s == 0 ? x0 + 1 + k : x1 - 1 - k;
                if (f == 0 && s == 1 && z < z0 + 10) continue; // sitio de la escalera
                for (int h = 0; h < 3; h++) v.set(x, y + h, z, r.chance(.12 + decay * .2) ? "air" : r.chance(.15) ? "chiseled_bookshelf[facing=north]" : "bookshelf");
            }
        }
        for (int k = 0; k < H; k++) { // escalera a la galería
            for (int i = 0; i < 2; i++) {
                int x = x1 - 2 + i, z = z0 + 3 + k;
                v.fill(x, g + 1 + k, z, x, g + H + 3, z, B.AIR);
                v.set(x, g + 1 + k, z, B.f(a.rooms.wood + "_stairs", S));
                if (k > 0) v.set(x, g + k, z, a.rooms.wood + "_planks");
            }
        }
        for (int x = cx - q + 2; x <= cx + q - 2; x += 4) for (int z = cz - q + 2; z <= cz + q - 3; z += 4) { // mesas de lectura
            a.rooms.table(x, g + 1, z); a.rooms.table(x + 1, g + 1, z);
            if (r.chance(.7)) a.rooms.chair(x, g + 1, z + 1, N);
            if (r.chance(.7)) a.rooms.chair(x + 1, g + 1, z - 1, S);
            if (r.chance(.3)) v.set(x, g + 2, z, r.pick("candle", "lantern"));
        }
        a.slab(x0, z0, x1, z1, top);
        a.parapet(x0, z0, x1, z1, top + 1);
        int R = Math.max(4, q);
        for (int y = 0; y <= R; y++) for (int z = -R; z <= R; z++) for (int x = -R; x <= R; x++) { // cúpula acristalada
            double k = Math.sqrt(x * x + z * z + y * y * 1.2);
            if (y == 0 && Math.hypot(x, z) < R - .6) v.set(cx + x, top, cz + z, B.AIR);
            if (k <= R + .4 && k > R - .7) v.set(cx + x, top + 1 + y, cz + z, x == 0 || z == 0 || Math.abs(x) == Math.abs(z) ? B.s("waxed_oxidized_copper") : r.chance(a.broken * .6) ? B.AIR : B.s("light_gray_stained_glass"));
        }
        for (int x = x0 + 1; x <= x1 - 1; x += 4) { v.fill(x, g + 1, z0 - 4, x, top - 1, z0 - 4, "quartz_pillar"); v.set(x, g + 1, z0 - 4, "chiseled_quartz_block"); v.set(x, top - 1, z0 - 4, "chiseled_quartz_block"); }
        v.fill(x0, top, z0 - 5, x1, top, z0 - 1, a.wall, a.seed);
        for (int k = 0; x0 + k * 2 < x1 - k * 2 && k < 6; k++) v.fill(x0 + k * 2, top + 1 + k, z0 - 5, x1 - k * 2, top + 1 + k, z0 - 4, a.wall, a.seed);
        for (int k = 0; k < 2; k++) { a.rooms.keepOpen(cx + k, z0); v.fill(cx + k, g + 1, z0, cx + k, g + 3, z0, a.trim, a.seed); v.door(cx + k, g + 1, z0, a.rooms.wood + "_door", N, true, k == 1); }
        a.sign(cx, g + 4, z0 - 1, N, "black", false, "", "BIBLIOTECA", "MUNICIPAL");
        a.rooms.loot(x0 + 1, g + H + 1, z0 + 1, "camp"); a.rooms.loot(cx, g + 1, z1 - 1, "office");
        a.rooms.spawner(x0 + 5, g + H + 1, z1 - 2, Mobs.Kind.WALKERS);
        if (r.chance(.3 + decay * .5)) { Finish.blast(v, r, r.pick(x0, x1), top, r.i(z0, z1), r.d(4, 6)); Finish.settle(v, r, .5); }
        return v;
    }
}
