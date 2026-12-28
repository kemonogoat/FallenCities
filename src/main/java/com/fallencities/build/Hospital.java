package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/**
 * Hospital grande (de 48x48 a 64x48), con el frente al norte: entrada de ambulancias, urgencias, farmacia, salas,
 * quirófanos, dos cajas de escalera hasta la azotea y helipuerto. Pasillo central en todas las plantas.
 */
final class Hospital {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    private static final int H = 5, FLOORS = 4, Z0 = 12, HN = 26, HS = 30;

    private final Vox v;
    private final Rand r;
    private final Arch a;
    private final int w, d, x1, z1;

    private Hospital(Rand r, int w, int d, double decay) {
        this.r = r; this.w = w; this.d = d;
        v = new Vox(w, 1 + FLOORS * H + 16, d, 1);
        a = new Arch(v, r);
        a.broken = .25 + decay * .3;
        a.style(Arch.CONCRETE[1], Arch.F_CONCRETE[0]);
        a.rooms.color = "white";
        x1 = w - 3; z1 = d - 4;
    }

    static Vox make(Rand r, int w, int d, double decay) { return new Hospital(r, w, d, decay).build(decay); }

    private Vox build(double decay) {
        int g = v.g, top = g + FLOORS * H, mid = w / 2;
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix(Civic.PAVE), a.seed);
        v.fill(0, g, 0, w - 1, g, 10, B.mix(Civic.ASPHALT), a.seed);

        // cajas de escalera: en la mitad norte, pegadas a los extremos
        int[] sx = {4, w - 6};
        for (int f = 0; f < FLOORS; f++) {
            int y = g + f * H;
            a.slab(2, Z0, x1, z1, y);
            a.air(3, y + 1, Z0 + 1, x1 - 1, y + H - 1, z1 - 1);
            a.facade(2, Z0, x1, z1, y, H);
            wall(3, y, HN, x1 - 1, HN);
            wall(3, y, HS, x1 - 1, HS);
            // escaleras (se rehace la de abajo: el forjado la ha tapado)
            for (int k = 0; k < 2; k++) {
                if (f > 0) a.stairs(sx[k], 20, y - H, H);
                a.stairs(sx[k], 20, y, H);
                int wx = k == 0 ? 8 : w - 9;
                wall(wx, y, Z0 + 1, wx, HN - 1);
                wall(k == 0 ? 3 : w - 8, y, 18, k == 0 ? 7 : x1 - 1, 18);
                door(k == 0 ? 3 : x1 - 1, y, HN, N);
                door(wx, y, 15, k == 0 ? E : W);
                a.rooms.furnish(f % 2 == 0 ? "storage" : "bath", k == 0 ? 3 : w - 8, Z0 + 1, k == 0 ? 7 : x1 - 1, 17, y + 1, H - 1);
            }
            floor(f, y);
            corridor(y, f);
            // nada tapa las puertas de las cajas de escalera
            a.air(7, y + 1, 15, 9, y + 2, 15); a.air(w - 10, y + 1, 15, w - 8, y + 2, 15);
            v.door(8, y + 1, 15, a.rooms.wood + "_door", E, true, false); v.door(w - 9, y + 1, 15, a.rooms.wood + "_door", W, true, false);
        }
        a.slab(2, Z0, x1, z1, top);
        a.parapet(2, Z0, x1, z1, top + 1);
        for (int x : sx) { a.stairs(x, 20, top - H, H); a.stairHut(x, 20, top, H); }
        a.roof(10, Z0 + 1, w - 11, 23, top + 1);

        helipad(mid, top, Math.min(z1 - 9, 35));
        front(g, top, mid);
        ruin(decay, g, top);
        // el derrumbe se lleva lo que no tiene apoyo, peldaños incluidos: las escaleras se rehacen
        for (int x : sx) for (int f = 0; f < FLOORS; f++) a.stairs(x, 20, g + f * H, H);
        return v;
    }

    /* ---------- plantas ---------- */

    private void floor(int f, int y) {
        int xa = 9, xb = w - 10, span = xb - xa + 1;
        int c1 = xa + span * 3 / 10, c2 = xa + span * 7 / 10;
        boolean wide = w >= 60;
        int s1 = w * 9 / 32, s2 = w / 2, s3 = w * 23 / 32;
        switch (f) {
            case 0 -> {
                north(y, xa, c1 - 1); north(y, c1 + 1, c2 - 1); north(y, c2 + 1, xb);
                south(y, 3, s1 - 1); south(y, s1 + 1, s2 - 1); south(y, s2 + 1, s3 - 1); south(y, s3 + 1, x1 - 1);
                wall(c1, y, Z0 + 1, c1, HN - 1); wall(c2, y, Z0 + 1, c2, HN - 1);
                for (int x : new int[]{s1, s2, s3}) wall(x, y, HS + 1, x, z1 - 1);
                lobby(y, xa, c1 - 1);
                emergency(y, c1 + 1, c2 - 1);
                pharmacy(y, c2 + 1, xb);
                waiting(y, 3, s1 - 1);
                a.rooms.furnish("office", s1 + 1, HS + 1, s2 - 1, z1 - 1, y + 1, H - 1);
                a.rooms.furnish("lab", s2 + 1, HS + 1, s3 - 1, z1 - 1, y + 1, H - 1);
                a.rooms.furnish("storage", s3 + 1, HS + 1, x1 - 1, z1 - 1, y + 1, H - 1);
            }
            case 1 -> {
                int m = (xa + xb) / 2;
                north(y, xa, m - 1); north(y, m + 1, xb);
                south(y, 3, s2 - 1); south(y, s2 + 1, x1 - 1);
                wall(m, y, Z0 + 1, m, HN - 1); wall(s2, y, HS + 1, s2, z1 - 1);
                ward(y, xa, Z0 + 1, m - 1, HN - 1, false); ward(y, m + 1, Z0 + 1, xb, HN - 1, false);
                ward(y, 3, HS + 1, s2 - 1, z1 - 1, true); ward(y, s2 + 1, HS + 1, x1 - 1, z1 - 1, true);
            }
            case 2 -> {
                int n = wide ? 4 : 3, step = (span + 1) / n;
                for (int k = 0; k < n; k++) {
                    int p = xa + k * step, q = k == n - 1 ? xb : p + step - 2;
                    north(y, p, q);
                    if (k < n - 1) wall(q + 1, y, Z0 + 1, q + 1, HN - 1);
                    theatre(y, p, Z0 + 1, q, HN - 1);
                }
                south(y, 3, s1 - 1); south(y, s1 + 1, s3 - 1); south(y, s3 + 1, x1 - 1);
                wall(s1, y, HS + 1, s1, z1 - 1); wall(s3, y, HS + 1, s3, z1 - 1);
                a.rooms.furnish("storage", 3, HS + 1, s1 - 1, z1 - 1, y + 1, H - 1);
                ward(y, s1 + 1, HS + 1, s3 - 1, z1 - 1, true); // cuidados intensivos
                a.rooms.furnish("surgery", s3 + 1, HS + 1, x1 - 1, z1 - 1, y + 1, H - 1);
            }
            default -> {
                north(y, xa, c1 - 1); north(y, c1 + 1, c2 - 1); north(y, c2 + 1, xb);
                wall(c1, y, Z0 + 1, c1, HN - 1); wall(c2, y, Z0 + 1, c2, HN - 1);
                a.rooms.furnish("office", xa, Z0 + 1, c1 - 1, HN - 1, y + 1, H - 1);
                a.rooms.furnish("lab", c1 + 1, Z0 + 1, c2 - 1, HN - 1, y + 1, H - 1);
                a.rooms.furnish("meeting", c2 + 1, Z0 + 1, xb, HN - 1, y + 1, H - 1);
                south(y, 3, s2 - 1); south(y, s2 + 1, x1 - 1);
                wall(s2, y, HS + 1, s2, z1 - 1);
                ward(y, 3, HS + 1, s2 - 1, z1 - 1, true); ward(y, s2 + 1, HS + 1, x1 - 1, z1 - 1, true);
            }
        }
    }

    private void wall(int x0, int y, int z0, int x2, int z2) { v.fill(x0, y + 1, z0, x2, y + H - 1, z2, a.inner, a.seed); }

    private void door(int x, int y, int z, Direction f) { a.innerDoor(x, y + 1, z, f); }

    /** Puerta doble de la sala [x0, x1] al pasillo, desde el lado norte o el sur. */
    private void north(int y, int x0, int x2) { int m = (x0 + x2) / 2; door(m, y, HN, N); door(m + 1, y, HN, N); }

    private void south(int y, int x0, int x2) { int m = (x0 + x2) / 2; door(m, y, HS, S); door(m + 1, y, HS, S); }

    /** Pasillo: camillas y sillas pegadas a la pared norte, sin cerrar nunca el paso ni las puertas. */
    private void corridor(int y, int f) {
        for (int x = 10; x < w - 10; x += r.i(5, 9)) {
            if (v.empty(x, y + 1, HN) || v.empty(x + 1, y + 1, HN)) continue;
            switch (r.i(4)) {
                case 0 -> { v.set(x, y + 1, HN + 1, "smooth_quartz_slab[type=top]"); v.set(x + 1, y + 1, HN + 1, "smooth_quartz_slab[type=top]"); v.set(x, y + 2, HN + 1, "white_carpet"); }
                case 1 -> a.rooms.chair(x, y + 1, HN + 1, S);
                case 2 -> v.set(x, y + 1, HN + 1, r.pick("cobweb", "red_carpet", "light_gray_carpet", "cobblestone_slab"));
                default -> a.rooms.loot(x, y + 1, HN + 1, "trash", Direction.UP);
            }
        }
        for (int x = 6; x < w - 6; x += 8) v.set(x, y + H - 1, HN + 2, "lantern[hanging=true]");
        if (f > 0 && r.chance(.7)) a.rooms.spawner(r.i(12, w - 13), y + 1, HS - 1, f == 2 ? Mobs.Kind.INFECTED_LAB : Mobs.Kind.WALKERS);
    }

    /* ---------- salas ---------- */

    private void lobby(int y, int x0, int x2) {
        a.rooms.furnish("lobby", x0, Z0 + 1, x2, HN - 4, y + 1, H - 1);
        for (int x = x0 + 1; x <= x2 - 2; x++) v.set(x, y + 1, HN - 3, "polished_andesite");
        v.set(x0 + 2, y + 2, HN - 3, "another_furniture:service_bell|bell");
        a.rooms.loot(x0 + 1, y + 1, HN - 2, "office", N);
        a.sign((x0 + x2) / 2, y + 3, HN - 1, N, "black", false, "", "ADMISIÓN");
    }

    /** Urgencias: boxes con camas separadas por cortinas y un triaje. */
    private void emergency(int y, int x0, int x2) {
        for (int x = x0 + 1; x <= x2 - 1; x += 4) {
            a.rooms.bed(x, y + 1, HN - 2, S);
            for (int z = HN - 3; z <= HN - 1; z++) if (x + 2 <= x2) v.fill(x + 2, y + 1, z, x + 2, y + 2, z, "white_stained_glass_pane");
            v.set(x + 1, y + 1, HN - 1, "brewing_stand");
        }
        // las cortinas no llegan a las puertas
        int m = (x0 + x2) / 2;
        a.air(m, y + 1, HN - 3, m + 1, y + 2, HN - 1);
        for (int x = x0 + 2; x <= x0 + 5; x++) v.set(x, y + 1, Z0 + 5, "smooth_quartz");
        a.rooms.loot(x0, y + 1, Z0 + 3, "hospital", E);
        a.rooms.loot(x2, y + 1, Z0 + 3, "hospital", W);
        a.rooms.loot(x2, y + 1, Z0 + 7, "medicine", W);
        for (int k = 0; k < 8; k++) { int x = r.i(x0 + 1, x2 - 1), z = r.i(Z0 + 6, HN - 5); if (v.empty(x, y + 1, z)) v.set(x, y + 1, z, r.pick("red_carpet", "white_carpet", "cobweb", "stone_button[face=floor]")); }
        if (r.chance(.8)) a.rooms.spawner(x2 - 2, y + 1, Z0 + 2, Mobs.Kind.INFECTED_LAB);
    }

    private void pharmacy(int y, int x0, int x2) {
        for (int x = x0 + 1; x <= x2; x += 3)
            for (int z = Z0 + 2; z <= HN - 5; z++) {
                if (r.chance(.22)) a.rooms.loot(x, y + 1, z, "pharmacy", r.pick(E, W));
                else v.set(x, y + 1, z, r.pick("chiseled_bookshelf[facing=east]", "smooth_quartz", "barrel[facing=west]", "create:cardboard_block|composter"));
                if (r.chance(.8)) v.set(x, y + 2, z, r.pick("chiseled_bookshelf[facing=west]", "brewing_stand", "potted_red_mushroom", "smooth_quartz_slab"));
            }
        for (int x = x0 + 1; x <= x2 - 2; x++) v.set(x, y + 1, HN - 3, "smooth_quartz");
        a.rooms.loot(x2, y + 1, HN - 1, "pharmacy", W);
        a.sign((x0 + x2) / 2, y + 3, HN - 1, N, "green", true, "", "FARMACIA");
    }

    private void waiting(int y, int x0, int x2) {
        for (int z = HS + 4; z <= z1 - 3; z += 3)
            for (int x = x0 + 1; x <= x2 - 1; x++) if ((x - x0) % 6 != 0 && r.chance(.85)) a.rooms.chair(x, y + 1, z, S);
        a.rooms.loot(x0, y + 1, z1 - 1, "trash", N);
        v.set(x2, y + 1, z1 - 1, "water_cauldron[level=1]");
        a.sign((x0 + x2) / 2, y + 3, HS + 1, S, "black", false, "", "SALA DE", "ESPERA");
    }

    /** Sala de hospitalización: dos filas de camas con la cabecera a la pared y biombos entre ellas. */
    private void ward(int y, int x0, int z0, int x2, int z2, boolean south) {
        int mid = (x0 + x2) / 2;
        for (int x = x0 + 1; x <= x2; x += 3) {
            boolean aisle = x >= mid - 1 && x <= mid + 2; // frente a la puerta
            if (!(aisle && !south)) { a.rooms.bed(x, y + 1, z2 - 1, S); screen(x + 1, y, z2 - 1, z2); }
            if (!(aisle && south)) { a.rooms.bed(x, y + 1, z0 + 1, N); screen(x + 1, y, z0, z0 + 1); }
        }
        a.rooms.loot(x0, y + 1, (z0 + z2) / 2, "hospital", E);
        a.rooms.loot(x2, y + 1, (z0 + z2) / 2, "hospital", W);
        v.set(x0, y + 1, (z0 + z2) / 2 + 2, "brewing_stand");
        v.set(x2, y + 1, (z0 + z2) / 2 - 2, "water_cauldron[level=2]");
        v.set(mid, y + H - 1, (z0 + z2) / 2, "lantern[hanging=true]");
        if (r.chance(.35)) a.rooms.spawner(x0 + 2, y + 1, (z0 + z2) / 2, Mobs.Kind.WALKERS);
    }

    private void screen(int x, int y, int z0, int z2) {
        if (x >= x1 - 1 || r.chance(.25)) return;
        for (int z = z0; z <= z2; z++) if (v.empty(x, y + 1, z)) v.fill(x, y + 1, z, x, y + 2, z, "white_stained_glass_pane");
    }

    /** Quirófano: mesa bajo la lámpara, carros, anestesia y lavamanos. */
    private void theatre(int y, int x0, int z0, int x2, int z2) {
        int cx = (x0 + x2) / 2, cz = (z0 + z2) / 2 - 1;
        v.fill(x0, y, z0, x2, y, z2, "light_blue_terracotta");
        v.set(cx, y + 1, cz, "smooth_quartz_slab[type=top]");
        v.set(cx, y + 1, cz + 1, "smooth_quartz_slab[type=top]");
        v.set(cx, y + 2, cz, "white_carpet");
        v.set(cx, y + H - 1, cz, "sea_lantern");
        v.set(cx, y + H - 1, cz + 1, "iron_trapdoor[half=top]");
        v.set(cx - 2, y + 1, cz, "iron_block"); v.set(cx - 2, y + 2, cz, "brewing_stand");
        v.set(cx + 2, y + 1, cz + 1, "smooth_stone_slab[type=top]"); v.set(cx + 2, y + 2, cz + 1, "iron_trapdoor");
        v.set(cx + 1, y + 1, cz + 2, "red_carpet");
        for (int x = x0 + 1; x <= x0 + 3; x++) v.set(x, y + 1, z0, "water_cauldron[level=" + r.i(1, 3) + "]");
        a.rooms.loot(x2, y + 1, z0, "hospital", W);
        a.rooms.loot(x2, y + 1, z0 + 2, "hospital", W);
        a.rooms.loot(x2 - 2, y + 1, z0, "medicine", S);
        a.sign(cx, y + 3, z2, N, "red", false, "", "QUIRÓFANO");
    }

    /* ---------- exterior ---------- */

    private void helipad(int cx, int y, int cz) {
        for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) {
            double q = Math.hypot(x, z);
            if (q > 7.4 || cz + z >= z1 || cz + z <= HS - 2) continue;
            boolean h = Math.abs(x) == 2 && Math.abs(z) <= 3 || z == 0 && Math.abs(x) <= 2;
            v.set(cx + x, y, cz + z, q > 6.3 ? "yellow_concrete" : h ? "white_concrete" : "gray_concrete");
        }
        Wrecks.helipad(v, r.fork(7), cx, y, cz, 6);
    }

    private void front(int g, int top, int mid) {
        int xa = 9, xb = w - 10, span = xb - xa + 1, c1 = xa + span * 3 / 10, c2 = xa + span * 7 / 10;
        // puertas: urgencias (ancha) y entrada principal
        int u = (c1 + c2) / 2, p = (xa + c1) / 2;
        a.air(u - 2, g + 1, Z0, u + 2, g + 3, Z0);
        v.fill(u - 3, g + 1, Z0, u - 3, g + 3, Z0, "smooth_quartz");
        v.fill(u + 3, g + 1, Z0, u + 3, g + 3, Z0, "smooth_quartz");
        a.air(p, g + 1, Z0, p + 1, g + 3, Z0);
        // marquesina
        for (int x = c1 - 2; x <= c2 + 2; x++) for (int z = 5; z < Z0; z++)
            if (r.chance(.93)) v.set(x, g + 5, z, x == c1 - 2 || x == c2 + 2 || z == 5 ? "red_concrete" : "smooth_quartz_slab[type=top]");
        for (int x : new int[]{c1 - 2, u - 4, u + 4, c2 + 2}) v.fill(x, g + 1, 5, x, g + 4, 5, "andesite_wall");
        a.sign(u, g + 4, Z0 - 1, N, "red", true, "", "URGENCIAS");
        // cruz roja y nombre
        int cy = top - 4;
        for (int k = -3; k <= 3; k++) { v.fill(mid + k, cy - 1, Z0 - 1, mid + k, cy + 1, Z0 - 1, "red_concrete"); v.fill(mid - 1, cy + k, Z0 - 1, mid + 1, cy + k, Z0 - 1, "red_concrete"); }
        v.fill(p - 3, g + 6, Z0 - 1, p + 4, g + 6, Z0 - 1, "white_concrete");
        a.sign(p, g + 6, Z0 - 2, N, "red", true, "", "HOSPITAL", "GENERAL");
        // ambulancias bajo la marquesina, de culo a la puerta, y una volcada en la explanada
        v.paste(ambulance(r.fork(1), false), u - 8, g, 1);
        v.paste(ambulance(r.fork(2), r.chance(.6)), u + 6, g, 1);
        v.paste(ambulance(r.fork(3), true).facing(E), 3, g, 2);
        Wrecks.park(v, r, Wrecks.car(r, 0), w - 9, 1, W);
        Wrecks.park(v, r, Wrecks.car(r, 4), w - 16, 1, E);
        for (int k = 0; k < 7; k++) { int x = r.i(2, w - 3), z = r.i(2, 10); if (v.empty(x, g + 1, z)) v.set(x, g + 1, z, r.pick("white_carpet", "red_carpet", "cobblestone_slab", "iron_trapdoor", "iron_bars")); }
    }

    /** Ambulancia de 3x7 con la cabina al norte y las puertas traseras abiertas. */
    private static Vox ambulance(Rand r, boolean broken) {
        Vox v = new Vox(3, 6, 8, 0);
        v.fill(0, 1, 0, 2, 1, 6, "light_gray_concrete");
        for (int x = 0; x < 3; x += 2) { v.set(x, 1, 1, "black_concrete"); v.set(x, 1, 5, broken && x == 0 ? "cobblestone_slab" : "black_concrete"); }
        v.fill(0, 2, 0, 2, 2, 1, "white_concrete");
        v.set(0, 3, 1, "gray_stained_glass"); v.set(2, 3, 1, "gray_stained_glass"); v.set(1, 3, 0, "gray_stained_glass"); v.set(0, 3, 0, "gray_stained_glass"); v.set(2, 3, 0, broken ? "air" : "gray_stained_glass");
        v.set(1, 2, 1, "create:white_seat|air");
        v.fill(0, 4, 0, 2, 4, 1, "white_concrete");
        v.set(0, 5, 1, "red_stained_glass"); v.set(2, 5, 1, "blue_stained_glass");
        v.fill(0, 2, 2, 2, 4, 6, "white_concrete");
        v.fill(1, 2, 3, 1, 3, 6, B.AIR); // caja abierta por detrás
        for (int x = 0; x < 3; x += 2) { v.fill(x, 2, 2, x, 2, 6, "red_concrete"); v.set(x, 3, 4, "red_concrete"); v.set(x, 3, 3, "white_concrete"); }
        v.set(1, 2, 3, "white_carpet");
        v.set(0, 2, 7, "iron_trapdoor[open=true,facing=west]"); v.set(2, 2, 7, "iron_trapdoor[open=true,facing=east]");
        new Rooms(v, r).loot(1, 2, 5, "medicine", S);
        return v;
    }

    /** Un ala hundida (la sureste, lejos de las escaleras) y, a veces, un mordisco más en la otra esquina. */
    private void ruin(double decay, int g, int top) {
        Finish.blast(v, r, w - 9, top - 2, z1, 5 + decay * 4);
        if (r.chance(decay)) Finish.blast(v, r, 12, g + 2 * H, z1, r.d(3, 5));
        Finish.settle(v, r, .5);
        Finish.rubble(v, r, w - 10, d - 2, 6, 3, B.mix("white_concrete*2,cobblestone*2,gravel,stone"));
        Finish.rubble(v, r, w - 12, z1 - 5, 3, 2, B.mix("white_concrete*2,cobblestone,gravel"));
    }
}
