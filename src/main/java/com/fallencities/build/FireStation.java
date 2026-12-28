package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/**
 * Parque de bomberos grande (48x40), con el frente al norte: explanada, cocheras de cuatro portones, ala de guardia,
 * planta de dormitorios con barra de descenso, y detrás el patio con la torre de prácticas.
 */
final class FireStation {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    private static final int H = 7, TOWER = 5;

    private FireStation() {}

    static Vox make(Rand r, int w, int d, double decay) {
        Vox v = new Vox(w, 30, d, 1);
        Arch a = new Arch(v, r);
        a.broken = .2 + decay * .3;
        a.style(new Arch.Pal("createdeco:scarlet_bricks|bricks", "smooth_stone", "glass_pane", "polished_andesite", "white_terracotta", "smooth_stone_slab"), Arch.F_BRICK[0]);
        a.rooms.color = "red";
        int g = v.g, up = g + H, top = up + 5;
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix(Civic.PAVE), a.seed);
        v.fill(0, g, 0, w - 1, g, 8, B.mix(Civic.ASPHALT), a.seed);
        v.fill(1, g, 27, 35, g, d - 1, B.mix(Civic.ASPHALT), a.seed);

        // obra: planta baja, forjado y dormitorios
        a.slab(1, 9, 46, 25, g);
        v.walls(1, g + 1, 9, 46, up - 1, 25, a.wall, a.seed);
        a.air(2, g + 1, 10, 45, up - 1, 24);
        for (int x = 36; x <= 44; x += 2) for (int y = g + 2; y <= g + 3; y++) if (x != 38) v.set(x, y, 25, r.chance(a.broken) ? "air" : "glass_pane");
        a.slab(1, 9, 46, 25, up);
        a.air(2, up + 1, 10, 45, top - 1, 24);
        a.facade(1, 9, 46, 25, up, 5);
        a.slab(1, 9, 46, 25, top);
        a.parapet(1, 9, 46, 25, top + 1);

        // cocheras: pilares y portones enrollables, cada uno a una altura
        v.fill(33, g + 1, 9, 33, up - 1, 25, a.wall, a.seed);
        for (int b = 0; b < 4; b++) {
            int x0 = 2 + b * 8, x1 = x0 + 6;
            a.air(x0, g + 1, 9, x1, g + 5, 9);
            v.fill(x0, g + 6, 9, x1, g + 6, 9, "smooth_stone");
            int low = b == 1 ? 6 : b == 3 ? 3 : r.i(4, 6); // primera fila que queda bajada; 6 = subido del todo
            for (int y = low; y <= 5; y++) for (int x = x0; x <= x1; x++) if (r.chance(.96)) v.set(x, g + y, 9, y % 2 == 0 ? "red_terracotta" : "red_concrete");
            v.set(x0 - 1, g + 4, 8, "polished_blackstone_button[face=wall,facing=north]");
            // carril amarillo de salida
            for (int z = 1; z <= 8; z++) { v.set(x0, g, z, "yellow_concrete"); v.set(x1, g, z, "yellow_concrete"); }
            for (int z = 10; z <= 21; z++) { v.set(x0, g, z, "yellow_concrete"); v.set(x1, g, z, "yellow_concrete"); }
            v.set(x0 + 3, up - 1, 15, "lantern[hanging=true]");
        }
        // dos camiones dentro y uno averiado en la explanada
        v.paste(truck(r.fork(1), false), 3, g, 10);
        v.paste(truck(r.fork(2), r.chance(.5)), 19, g, 10);
        Vox wreck = truck(r.fork(3), true).facing(E);
        v.paste(wreck, 19, g, 1);
        for (int k = 0; k < 6; k++) { int x = r.i(17, 32), z = r.i(1, 7); if (v.empty(x, g + 1, z)) v.set(x, g + 1, z, r.pick("iron_trapdoor", "polished_blackstone_button[face=floor]", "cobblestone_slab", "red_carpet", "black_carpet")); }
        // equipo de intervención al fondo
        for (int x = 3; x <= 27; x += 2) {
            if (x % 6 == 3) a.rooms.loot(x, g + 1, 24, "fire", N);
            else if (r.chance(.8)) { v.set(x, g + 1, 24, "iron_bars"); v.set(x, g + 2, 24, r.pick("yellow_carpet", "red_carpet", "black_carpet")); }
        }
        // taller en el tercer hueco
        v.set(11, g + 1, 23, "smithing_table"); v.set(12, g + 1, 23, "grindstone[face=floor,facing=north]"); v.set(13, g + 1, 23, "anvil[facing=east]"); v.set(14, g + 1, 23, "water_cauldron[level=3]");
        a.rooms.loot(15, g + 1, 23, "garage", N);

        // ala de guardia: vestíbulo delante, vestuario detrás
        v.fill(34, g + 1, 17, 45, up - 1, 17, a.inner, a.seed);
        a.innerDoor(37, g + 1, 9, N);
        a.air(37, g + 1, 9, 37, g + 2, 9);
        v.door(37, g + 1, 9, "iron_door", N, true, false);
        a.innerDoor(33, g + 1, 13, W);
        a.innerDoor(33, g + 1, 22, W);
        a.innerDoor(39, g + 1, 17, N);
        a.rooms.furnish("lobby", 34, 10, 41, 16, g + 1, H - 1);
        a.rooms.furnish("armory", 34, 18, 45, 24, g + 1, H - 1);
        for (int z = 19; z <= 23; z += 2) a.rooms.loot(45, g + 1, z, "fire", W);
        a.air(43, g + 1, 10, 44, g + 2, 16);
        a.stairs(43, 10, g, H);

        // dormitorios: pasillo central y salas a los lados
        int y = up + 1, h = 4;
        v.fill(2, y, 16, 41, top - 1, 16, a.inner, a.seed);
        v.fill(2, y, 19, 45, top - 1, 19, a.inner, a.seed);
        for (int x : new int[]{16, 29}) v.fill(x, y, 10, x, top - 1, 15, a.inner, a.seed);
        for (int x : new int[]{10, 20, 28}) v.fill(x, y, 20, x, top - 1, 24, a.inner, a.seed);
        for (int x : new int[]{9, 22, 35}) a.innerDoor(x, y, 16, N);
        for (int x : new int[]{6, 15, 24, 34}) a.innerDoor(x, y, 19, S);
        for (int room : new int[]{2, 17}) {
            for (int x = room + 1; x <= room + 11; x += 3) { a.rooms.bed(x, y, 11, N); a.rooms.bed(x, y, 14, S); v.set(x + 1, y, 10, "barrel[facing=south]"); }
            a.rooms.loot(room, y, 10, "fire", S);
            a.rooms.loot(room + (room == 2 ? 13 : 11), y, 10, "home", S);
        }
        a.rooms.furnish("kitchen", 30, 10, 40, 15, y, h);
        a.rooms.furnish("bath", 2, 20, 9, 24, y, h);
        a.rooms.furnish("storage", 11, 20, 19, 24, y, h);
        a.rooms.furnish("office", 21, 20, 27, 24, y, h);
        a.rooms.furnish("living", 34, 20, 45, 24, y, h);
        if (r.chance(.8)) a.rooms.spawner(12, y, 13, Mobs.Kind.WALKERS);
        a.stairs(43, 10, g, H);
        a.stairs(43, 10, up, 5);
        a.stairHut(43, 10, top, 5);
        a.roof(3, 11, 38, 23, top + 1);

        // barra: hueco en el forjado, barandilla abierta por un lado y paja debajo
        a.air(30, up, 21, 32, up, 23);
        for (int x = 29; x <= 33; x++) for (int z = 20; z <= 24; z++) {
            boolean rim = x == 29 || x == 33 || z == 20 || z == 24;
            if (rim && !(x == 29 && z == 22)) v.set(x, y, z, "iron_bars");
            else if (!rim) { a.air(x, y, z, x, y + 1, z); a.air(x, g + 1, z, x, g + 2, z); v.set(x, g, z, "hay_block[axis=y]"); }
        }
        v.fill(31, g + 1, 22, 31, top - 1, 22, "iron_bars");

        // rótulo, bandera y farol
        a.sign(17, up, 8, N, "red", true, "", "PARQUE DE", "BOMBEROS");
        v.fill(9, up + 1, 8, 25, up + 2, 8, "white_concrete");
        a.sign(17, up + 1, 7, N, "red", true, "", "BOMBEROS", "112");
        v.fill(45, g + 1, 3, 45, g + 9, 3, "iron_bars");
        v.fill(42, g + 8, 3, 44, g + 9, 3, "red_wool");

        tower(v, a, r, 37, 28);

        // patio: valla, coche para practicar, contenedor e hidrante
        for (int x = 0; x <= 35; x++) if (x < 14 || x > 20) v.set(x, g + 1, d - 1, "iron_bars");
        for (int z = 26; z < d; z++) { v.set(0, g + 1, z, "iron_bars"); if (z < 29 || z > 33) v.set(w - 1, g + 1, z, "iron_bars"); }
        v.paste(Wrecks.car(r, 4).facing(W), 6, g, 31);
        v.fill(24, g + 1, 33, 30, g + 3, 35, "createdeco:red_shipping_container|red_terracotta");
        a.air(25, g + 1, 34, 30, g + 2, 34);
        a.rooms.loot(25, g + 1, 34, "fire", E);
        v.set(3, g + 1, 28, "red_nether_brick_wall"); v.set(3, g + 2, 28, "red_carpet");

        if (r.chance(decay)) {
            Finish.blast(v, r, r.i(4, 14), top, 25, r.d(3, 5));
            Finish.settle(v, r, .5);
            Finish.rubble(v, r, r.i(3, 14), 27, 4, 2, B.mix("bricks*2,cobblestone*2,gravel,stone"));
            // el derrumbe se lleva lo que no tiene apoyo, peldaños incluidos: las escaleras se rehacen
            a.stairs(43, 10, g, H);
            a.stairs(43, 10, up, 5);
            for (int f = 0; f < TOWER; f++) a.stairs(44 - 1, 29, g + f * 4, 4);
        }
        return v;
    }

    /** Torre de prácticas: vanos sin vidrio, escalera hasta la azotea y algo que ganar arriba. */
    private static void tower(Vox v, Arch a, Rand r, int x0, int z0) {
        int g = v.g, x1 = x0 + 8, z1 = z0 + 9, x = x1 - 2, z = z0 + 1;
        for (int f = 0; f < TOWER; f++) {
            int y = g + f * 4;
            a.slab(x0, z0, x1, z1, y);
            v.walls(x0, y + 1, z0, x1, y + 3, z1, a.wall, a.seed);
            a.air(x0 + 1, y + 1, z0 + 1, x1 - 1, y + 3, z1 - 1);
            for (int k = x0 + 2; k < x1 - 1; k += 3) { a.air(k, y + 2, z0, k + 1, y + 3, z0); a.air(k, y + 2, z1, k + 1, y + 3, z1); }
            a.air(x0, y + 2, z0 + 3, x0, y + 3, z0 + 5);
            if (f > 0) a.stairs(x, z, y - 4, 4);
            a.stairs(x, z, y, 4);
            if (f == 1) a.rooms.loot(x0 + 1, y + 1, z1 - 1, "trash");
            if (f == 3) a.rooms.loot(x0 + 1, y + 1, z1 - 1, "fire");
            if (f > 0 && r.chance(.6)) v.set(x0 + 2, y + 1, z0 + 6, r.pick("hay_block[axis=y]", "cobweb", "red_carpet"));
        }
        int top = g + TOWER * 4;
        a.slab(x0, z0, x1, z1, top);
        a.parapet(x0, z0, x1, z1, top + 1);
        a.stairs(x, z, top - 4, 4);
        a.rooms.loot(x0 + 1, top + 1, z1 - 1, "lookout");
        a.air(x0 + 3, g + 1, z0, x0 + 4, g + 2, z0);
        for (int y = g + 8; y <= top; y++) v.set(x0 - 1, y, z0 + 4, "iron_bars"); // manguera colgada a secar
    }

    /** Camión escalera de 5x11 mirando al norte. Averiado: sin una rueda, lunas rotas y piezas sueltas. */
    static Vox truck(Rand r, boolean broken) {
        Vox v = new Vox(5, 7, 11, 0);
        String red = "red_concrete";
        v.fill(1, 1, 0, 3, 1, 10, "gray_concrete");
        v.fill(0, 1, 0, 4, 1, 0, "light_gray_concrete");
        for (int z : new int[]{1, 2, 7, 8}) for (int x = 0; x < 5; x += 4) v.set(x, 1, z, "black_concrete");
        for (int x = 0; x < 5; x += 4) for (int z : new int[]{3, 4, 5, 6, 9, 10}) v.set(x, 1, z, "polished_blackstone_slab[type=top]");
        // cabina
        v.fill(0, 2, 0, 4, 2, 2, red);
        v.walls(0, 3, 0, 4, 3, 2, B.mix("gray_stained_glass"), 0);
        for (int x = 0; x < 5; x += 4) v.set(x, 3, 2, red);
        v.set(1, 2, 1, "create:red_seat|air"); v.set(2, 2, 1, B.AIR); v.set(3, 2, 1, "create:red_seat|air");
        v.fill(1, 3, 1, 3, 3, 1, B.AIR);
        v.fill(0, 4, 0, 4, 4, 2, red);
        v.set(1, 5, 1, "red_stained_glass"); v.set(2, 5, 1, "polished_blackstone_slab"); v.set(3, 5, 1, "blue_stained_glass");
        v.set(1, 2, 0, "sea_lantern"); v.set(3, 2, 0, "sea_lantern");
        // caja con compartimentos y franja
        v.fill(0, 2, 3, 4, 2, 10, "white_concrete");
        v.fill(0, 3, 3, 4, 3, 10, red);
        for (int z : new int[]{4, 5, 8}) for (int x = 0; x < 5; x += 4) v.set(x, 3, z, "iron_trapdoor[open=true,facing=" + (x == 0 ? "west" : "east") + "]");
        v.set(2, 3, 10, "black_concrete");
        new Rooms(v, r).loot(0, 2, 6, "fire", W);
        // escalera tumbada sobre el techo
        for (int z = 2; z <= 10; z++) {
            v.set(1, 4, z, "iron_bars");
            v.set(3, 4, z, "iron_bars");
            if (z % 2 == 0) v.set(2, 4, z, "iron_trapdoor[half=bottom]");
        }
        v.fill(1, 4, 0, 3, 4, 1, red);
        if (broken) {
            int x = r.chance(.5) ? 0 : 4, z = r.chance(.5) ? 1 : 7;
            v.set(x, 1, z, B.AIR); v.set(x, 1, z + 1, "cobblestone_slab");
            for (int k = 0; k < 5; k++) v.set(r.i(5), 3, r.i(3), B.AIR);
            for (int k = 3; k <= 10; k++) if (r.chance(.25)) v.set(r.pick(0, 4), 3, k, B.AIR);
            v.set(2, 4, 4, B.AIR); v.set(3, 4, 7, B.AIR); v.set(3, 4, 8, B.AIR);
        }
        return v;
    }
}
