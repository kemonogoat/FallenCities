package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Edificios públicos de Prípiat que no son de pasillo: la piscina Azur, el cine Prometeo y el cartel de entrada. */
final class PripyatPublic {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    private static final String CONCRETE = "white_concrete*5,calcite,light_gray_concrete";

    private PripyatPublic() {}

    /* ---------- piscina ---------- */

    /** Piscina Azur: vestuarios delante y, detrás, la nave alta con el vaso vacío, la torre de saltos y el ventanal al sur. */
    static Vox pool(Rand r, int w, int d) {
        int g = 7, x0 = 2, x1 = w - 3, z0 = 4, z1 = d - 3, m = z0 + 8, top = g + 14, h = 4;
        var k = new PripyatHomes.Look(CONCRETE, "light_gray_concrete", null, "iron_trapdoor", "smooth_quartz");
        Vox v = new Vox(w, top + 6, d, g);
        Arch a = PripyatHomes.arch(v, r, k);
        a.broken = .55;
        B.Mix tile = B.mix("white_concrete*7,smooth_quartz*2,calcite,light_gray_concrete");
        PripyatHomes.shell(a, k, x0, z0, x1, m, g, 2, h, false);
        // nave
        v.fill(x0, 0, m, x1, g, z1, "stone_bricks");
        PripyatHomes.panels(a, k, x0, m, x1, z1, g, top - g + 1, false);
        a.air(x0 + 1, g + 1, m + 1, x1 - 1, top - 1, z1 - 1);
        v.fill(x0 + 1, g, m + 1, x1 - 1, g, z1 - 1, tile, a.seed);
        v.fill(x0, top, m, x1, top, z1, "smooth_stone");
        for (int x = x0 + 1; x < x1; x++) if ((x - x0) % 6 != 0) for (int y = g + 2; y < top - 1; y++) PripyatHomes.glass(a, x, y, z1);
        for (int z = m + 3; z < z1 - 1; z++) if ((z - m) % 6 != 0) for (int y = g + 6; y < top - 1; y++) { PripyatHomes.glass(a, x0, y, z); PripyatHomes.glass(a, x1, y, z); }
        for (int x = x0; x <= x1; x += 6) { v.fill(x, g + 1, z1, x, top - 1, z1, "smooth_quartz"); v.fill(x, top - 1, m + 1, x, top - 1, z1 - 1, "light_gray_concrete"); }
        for (int x = x0 + 3; x < x1 - 2; x += 6) for (int z = m + 4; z < z1 - 4; z += 5) v.fill(x, top, z, x + 1, top, z + 1, "light_gray_stained_glass");
        // vaso: de dos a seis bloques de hondo, con escalones en la parte baja y las calles marcadas
        int bx0 = x0 + 7, bx1 = x1 - 6, bz0 = m + 5, bz1 = z1 - 5;
        for (int x = bx0; x <= bx1; x++) {
            int deep = x < bx0 + 11 ? 2 : Math.min(6, 2 + (x - bx0 - 10) / 2);
            for (int z = bz0; z <= bz1; z++) {
                boolean lane = (z - bz0) % 3 == 1;
                a.air(x, g - deep + 1, z, x, g, z);
                v.set(x, g - deep, z, lane ? B.s("blue_concrete") : Rand.at(a.seed, x * 7 + z, 3) < .2 ? B.s("light_blue_concrete") : tile.at(a.seed, x, 1, z));
            }
        }
        for (int y = 1; y <= g; y++) for (int z = bz0 - 1; z <= bz1 + 1; z++) for (int x = bx0 - 1; x <= bx1 + 1; x++) if (x == bx0 - 1 || x == bx1 + 1 || z == bz0 - 1 || z == bz1 + 1)
            v.set(x, y, z, y == g ? B.s("smooth_quartz") : y == g - 1 ? B.s("blue_concrete") : tile.at(a.seed, x, y, z));
        for (int z = bz0 + 1; z <= bz0 + 3; z++) { v.set(bx0, g - 1, z, "quartz_stairs[facing=west]"); }
        for (int s = 0; s < 2; s++) { int z = s == 0 ? bz0 : bz1; v.fill(bx1 - 1, g - 5, z, bx1 - 1, g, z, B.f("ladder", s == 0 ? S : N)); }
        // torre de saltos en el lado hondo
        int tz = (bz0 + bz1) / 2, tx = bx1 + 3;
        v.fill(tx, g + 1, tz - 1, tx, g + 7, tz + 1, "light_gray_concrete");
        for (int q = 0; q < 2; q++) {
            int y = g + 4 + q * 4, z = q == 0 ? tz - 3 : tz;
            v.fill(tx - 1, y, Math.min(z, tz) - 1, tx, y, tz + 1, "smooth_stone");
            v.fill(tx - 6, y, z - 1, tx - 1, y, z + 1, "white_concrete");
            v.fill(tx - 5, y + 1, z - 1, tx, y + 1, z - 1, "iron_bars");
            if (q == 1) v.fill(tx - 5, y + 1, z + 1, tx, y + 1, z + 1, "iron_bars");
        }
        v.fill(tx + 1, g + 1, tz, tx + 1, g + 8, tz, B.f("ladder", E));
        v.set(tx + 1, g + 4, tz + 1, "smooth_stone");
        a.air(tx, g + 5, tz + 1, tx, g + 6, tz + 1);
        v.fill(bx1 - 1, g + 1, bz1 - 1, bx1 + 2, g + 1, bz1 - 1, "smooth_quartz_slab[type=top]"); // trampolín bajo
        v.set(bx1 + 2, g + 1, bz1 - 1, "smooth_quartz");
        // poyetes de salida, bancos y reloj parado
        for (int z = bz0 + 1; z <= bz1 - 1; z += 3) v.set(bx0 - 2, g + 1, z, "smooth_quartz");
        for (int x = bx0; x < bx1; x += 5) a.v.set(x, g + 1, z1 - 1, r.chance(.7) ? "birch_stairs[facing=south]" : "air");
        v.fill(x0 + 21, top - 5, m + 1, x0 + 23, top - 3, m + 1, "white_concrete"); v.set(x0 + 22, top - 4, m + 1, "black_concrete"); v.set(x0 + 22, top - 3, m + 1, "black_concrete");
        // vestuarios y vestíbulo; arriba, sala de máquinas y gimnasio
        int[] cut = {x0, x0 + 14, x1 - 14, x1};
        for (int f = 0; f < 2; f++) {
            int y = g + f * h;
            for (int c = 1; c <= 2; c++) v.fill(cut[c], y + 1, z0 + 1, cut[c], y + h - 1, m - 1, a.inner, a.seed);
            for (int x = x0 + 2; x < x1 - 1; x++) if ((x - x0) % 4 != 0 && (f > 0 || x < x0 + 17 || x > x1 - 17)) PripyatHomes.glass(a, x, y + 3, z0);
        }
        int s = x0 + 16;
        a.stairs(s, z0 + 2, g, h);
        for (int f = 0; f < 2; f++) { int y = g + f * h + 1; a.innerDoor(cut[1], y, m - 1, W); a.innerDoor(cut[2], y, m - 1, E); }
        for (int x : new int[]{x0 + 7, w / 2, x1 - 7}) { a.rooms.keepOpen(x, m); a.air(x, g + 1, m, x + 1, g + 3, m); if (x != w / 2) v.door(x, g + 1, m, "birch_door", S, true, false); }
        for (int x = x0 + 18; x < x1 - 15; x++) PripyatHomes.glass(a, x, g + h + 2, m); // mirador sobre el vaso
        PripyatHomes.porch(a, k, w / 2 - 1, z0, g, 3);
        for (int x = w / 2 - 1; x <= w / 2; x++) for (int z = z0; z <= m; z++) a.rooms.keepOpen(x, z);
        a.rooms.furnish("bath", x0 + 1, z0 + 1, cut[1] - 1, m - 1, g + 1, h - 1);
        a.rooms.furnish("bath", cut[2] + 1, z0 + 1, x1 - 1, m - 1, g + 1, h - 1);
        a.rooms.furnish("office", x0 + 1, z0 + 1, cut[1] - 1, m - 1, g + h + 1, h - 1);
        a.rooms.furnish("storage", cut[2] + 1, z0 + 1, x1 - 1, m - 1, g + h + 1, h - 1);
        a.rooms.loot(cut[2] - 1, g + 1, z0 + 1, "office", W); a.rooms.loot(bx1, g - 5, bz0 + 2, "medicine", Direction.UP); a.rooms.loot(x1 - 1, g + 1, z1 - 1, "storage", N);
        a.rooms.spawner(bx0 + 20, g - 5, tz, Mobs.Kind.WALKERS);
        a.parapet(x0, m, x1, z1, top + 1);
        PripyatHalls.papers(a, bx0 + 1, bz0, bx0 + 10, bz1, g - 1, .06, .01);
        return v;
    }

    /* ---------- cine ---------- */

    /** Cine Prometeo: fachada ciega con mosaico, vestíbulo bajo y sala en pendiente con la pantalla rasgada. */
    static Vox cinema(Rand r, int w, int d) {
        int g = 1, x0 = 2, x1 = w - 3, z0 = 5, z1 = d - 3, m = z0 + 8, top = g + 11;
        var k = new PripyatHomes.Look("smooth_sandstone*4,sandstone", "white_concrete", null, "iron_trapdoor", "smooth_quartz");
        Vox v = new Vox(w, top + 10, d, g);
        Arch a = PripyatHomes.arch(v, r, k);
        v.fill(x0, 0, z0, x1, g, z1, "stone_bricks");
        PripyatHomes.panels(a, k, x0, z0, x1, z1, g, top - g + 1, false);
        a.air(x0 + 1, g + 1, z0 + 1, x1 - 1, top - 1, z1 - 1);
        v.fill(x0, top, z0, x1, top, z1, "smooth_stone");
        v.fill(x0 + 1, g, z0 + 1, x1 - 1, g, m - 1, B.mix("polished_andesite*4,polished_diorite*3,andesite"), a.seed);
        v.fill(x0 + 1, g, m, x1 - 1, g, z1 - 1, "spruce_planks");
        v.fill(x0 + 1, g + 1, m, x1 - 1, top - 1, m, a.inner, a.seed);
        v.fill(x0 + 1, g + 6, z0 + 1, x1 - 1, g + 6, m - 1, "smooth_stone"); // cabina de proyección encima
        for (int x = x0 + 1; x < x1; x++) if ((x - x0) % 5 != 0) for (int y = g + 1; y <= g + 4; y++) PripyatHomes.glass(a, x, y, z0);
        PripyatHalls.mosaic(v, x0 + 8, g + 6, z0, x1 - x0 - 15, 6, true);
        for (int x : new int[]{x0 + 10, x1 - 11}) { a.innerDoor(x, g + 1, m, S); a.innerDoor(x + 1, g + 1, m, S); }
        for (int x = x0 + 4; x <= x1 - 4; x++) for (int z = m + 3; z <= z1 - 7; z += 2) if (Math.abs(x - w / 2) > 1 && r.chance(.85)) v.set(x, g + 1, z, "mangrove_stairs[facing=north]");
        v.fill(x0 + 1, g + 1, z1 - 3, x1 - 1, g + 1, z1 - 1, "dark_oak_planks");
        for (int x : new int[]{x0 + 2, x0 + 3, x1 - 3, x1 - 2}) v.set(x, g + 1, z1 - 4, "dark_oak_stairs[facing=south]");
        for (int x = x0 + 6; x <= x1 - 6; x++) for (int y = g + 3; y < top - 1; y++) if (Math.abs(x - (w / 2 + 5) - (y - g) / 2) > 0 || y > g + 7) v.set(x, y, z1 - 1, "white_wool");
        v.fill(x0 + 1, g + 2, z1 - 1, x0 + 4, top - 1, z1 - 1, "red_wool"); v.fill(x1 - 4, g + 2, z1 - 1, x1 - 1, top - 1, z1 - 1, "red_wool");
        // escalera a la cabina
        a.stairs(x0 + 2, z0 + 1, g, 6);
        for (int x = w / 2 - 6; x <= w / 2 + 6; x += 6) { a.air(x, g + 8, m, x, g + 8, m); }
        a.rooms.furnish("workshop", x0 + 14, z0 + 1, x1 - 1, m - 1, g + 7, 4);
        a.rooms.furnish("lobby", x0 + 5, z0 + 1, x1 - 1, m - 1, g + 1, 5);
        a.rooms.loot(x1 - 2, g + 2, z1 - 2, "storage", N); a.rooms.loot(x0 + 5, g + 2, z1 - 2, "food", N);
        a.rooms.spawner(w / 2, g + 1, m + 8, Mobs.Kind.WALKERS);
        PripyatHalls.papers(a, x0 + 1, m + 1, x1 - 1, z1 - 5, g + 1, .05, 0);
        a.parapet(x0, z0, x1, z1, top + 1);
        PripyatHomes.porch(a, k, w / 2 - 1, z0, g, 3);
        return v;
    }

    /* ---------- cartel de entrada ---------- */

    /** «ПРИПЯТЬ 1970»: letras de hormigón de cuerpo entero sobre un muro con el año en relieve. Mira al norte de la parcela. */
    static Vox sign(Rand r, int w, int d) {
        int g = 1, c = w / 2, z = d / 2;
        Vox v = new Vox(w, g + 16, d, g);
        v.fill(1, g, z - 2, w - 2, g, z + 3, B.mix("smooth_stone*4,andesite,mossy_cobblestone"), 3);
        v.fill(1, g + 1, z - 1, w - 2, g + 1, z + 2, "stone_bricks");
        v.fill(2, g + 2, z, w - 3, g + 7, z + 1, B.mix("light_gray_concrete*5,andesite,stone"), 5);
        v.fill(1, g + 8, z, w - 2, g + 8, z + 1, "smooth_stone");
        for (int q = 0; q < 6; q++) v.set(r.i(1, w - 2), g + 1, r.pick(0, d - 1), r.pick("azalea", "short_grass", "fern"));
        for (int x = 0; x < w; x++) for (int q : new int[]{0, d - 1}) { v.set(x, g, q, "grass_block"); if (v.empty(x, g + 1, q) && r.chance(.6)) v.set(x, g + 1, q, r.pick("short_grass", "fern", "short_grass", "poppy")); }
        return v;
    }

    /** Las letras van después del desgaste para que se lean siempre. */
    static void signText(Vox v, Rand r) {
        int g = v.g, c = v.sx / 2, z = v.sz / 2;
        v.fill(2, g + 2, z - 1, v.sx - 3, g + 7, z - 1, B.AIR);
        int n = Glyphs.width("1970"), t = Glyphs.width("ПРИПЯТЬ");
        Glyphs.put(v, r, c + n / 2, g + 3, z - 1, N, "1970", "smooth_quartz", 0);
        v.fill(c - t / 2 - 2, g + 9, z, c + t / 2 + 2, g + 14, z + 1, B.AIR);
        for (int q = 0; q < 2; q++) Glyphs.put(v, r, c + t / 2, g + 9, z + q, N, "ПРИПЯТЬ", "smooth_quartz", 0);
        Finish.connect(v);
    }
}
