package com.fallencities.build;

import java.util.List;

/**
 * Maquinaria de Create de la ciudad blanca. Cada cadena tiene su propio motor viejo y no toca a las demás (dos motores en la misma
 * red se romperían). Las cintas van solo como bloques: Create las arma al cargarlas.
 */
final class TokyoCityTech {
    private static final String WHITE = TokyoCityBuild.WHITE, TRIM = TokyoCityBuild.TRIM, GRAY = TokyoCityBuild.GRAY,
            GLASS = TokyoCityBuild.GLASS, LIGHT = TokyoCityBuild.LIGHT;

    static final String MOTOR = "fallencities:old_motor", SHAFT = "create:shaft", COG = "create:cogwheel", BIG = "create:large_cogwheel";

    /** Nave de 21 x 15 acristalada: dos cintas, una hilera de prensas, un tren de engranajes, ventiladores y depósitos. */
    static Vox hall(int variant, List<int[]> bar) {
        Vox v = new Vox(21, 13, 15, 0);
        v.fill(0, 0, 0, 20, 0, 14, GRAY);
        for (int x = 1; x < 20; x++) { v.set(x, 0, 6, "smooth_quartz"); v.set(x, 0, 8, "smooth_quartz"); }
        v.fill(0, 1, 0, 20, 7, 14, B.AIR);
        for (int y = 1; y <= 7; y++) for (int z = 0; z < 15; z++) for (int x = 0; x < 21; x++) {
            if (x != 0 && z != 0 && x != 20 && z != 14) continue;
            boolean pillar = (x == 0 || x == 20) && (z % 7 == 0) || (z == 0 || z == 14) && x % 5 == 0;
            v.set(x, y, z, B.s(pillar || y == 7 ? WHITE : GLASS));
        }
        v.fill(0, 8, 0, 20, 8, 14, TRIM);
        for (int x = 3; x < 20; x += 4) for (int z = 2; z < 14; z += 5) v.set(x, 8, z, LIGHT);
        for (int x = 3; x < 20; x += 4) v.set(x, 0, 7, LIGHT);
        v.fill(1, 9, 1, 19, 9, 13, "smooth_quartz_slab[type=bottom]");
        v.fill(2, 9, 2, 18, 9, 12, B.AIR);
        for (int x = 3; x < 19; x += 4) for (int z = 2; z < 14; z += 5) v.set(x, 9, z, TokyoCityBuild.SNOWPROOF);
        for (int k = -1; k <= 1; k++) for (int y = 1; y <= 3; y++) { v.set(10 + k, y, 0, B.AIR); v.set(10 + k, y, 14, B.AIR); }

        // dos cintas, de oeste a este, cada una con su motor junto a la primera polea
        for (int z : new int[]{4, 10}) {
            for (int x = 4; x <= 16; x++) v.set(x, 1, z, "create:belt[casing=false,facing=east,slope=horizontal,part=" + (x == 4 ? "start" : x == 16 ? "end" : "middle") + "]|smooth_stone_slab");
            v.set(4, 1, z == 4 ? 3 : 11, MOTOR + "[axis=z]|iron_block");
            v.set(3, 1, z, "create:andesite_casing|iron_block"); v.set(17, 1, z, "create:andesite_casing|iron_block");
        }
        // prensas sobre la primera cinta, unidas por un eje
        v.set(4, 3, 4, MOTOR + "[axis=x]|iron_block");
        for (int x = 5; x <= 15; x++) v.set(x, 3, 4, (x - 6) % 3 == 0 ? "create:mechanical_press[facing=east]|piston[facing=down]" : SHAFT + "[axis=x]|iron_bars");
        v.fill(3, 1, 4, 3, 3, 4, "create:andesite_casing|iron_block");
        // sobre la segunda, ventiladores colgados en fila, movidos por engranajes desde arriba
        v.set(4, 4, 10, MOTOR + "[axis=x]|iron_block");
        for (int x = 5; x <= 15; x++) v.set(x, 4, 10, COG + "[axis=x]|iron_bars");
        // tren de engranajes en la pared del fondo
        v.set(5, 4, 13, MOTOR + "[axis=z]|iron_block");
        for (int x = 5; x <= 13; x++) v.set(x, 4, 12, COG + "[axis=z]|iron_bars");
        v.set(14, 5, 12, BIG + "[axis=z]|iron_bars");
        // dos ventiladores hacia arriba con el motor bajo el suelo
        for (int x : new int[]{2, 18}) { v.set(x, 0, 7, MOTOR + "[axis=y]|iron_block"); v.set(x, 1, 7, "create:encased_fan[facing=up]|iron_trapdoor"); }
        // depósitos y tubos en las esquinas
        for (int x : new int[]{2, 18}) for (int z : new int[]{2, 12}) {
            for (int y = 1; y <= 3; y++) v.set(x, y, z, "create:fluid_tank[bottom=" + (y == 1) + ",top=" + (y == 3) + ",shape=window]|iron_block");
            v.fill(x, 4, z, x, 7, z, "create:glass_fluid_pipe[axis=y]|iron_bars");
        }
        if (variant == 0) TokyoCityBuild.barrel(v, bar, 19, 1, 1, false);
        if (variant == 1) { for (int x = 7; x <= 13; x += 3) v.set(x, 1, 7, "another_furniture:white_stool|quartz_slab"); }
        return v;
    }

    /** Mástil de lanzamiento: un diapasón blanco de dos púas sobre una plataforma hexagonal, con una columna de engranajes entre ellas. */
    static Vox mast(int variant, List<int[]> bar) {
        int h = 62 + variant * 8;
        Vox v = new Vox(15, h + 6, 15, 0);
        for (int z = 0; z < 15; z++) for (int x = 0; x < 15; x++) {
            double q = TokyoCityPlan.hex(x - 7, z - 7);
            if (q > 7) continue;
            v.set(x, 0, z, GRAY);
            v.set(x, 1, z, q > 6 ? "smooth_quartz_slab[type=bottom]" : q > 5 ? LIGHT : "smooth_stone_slab[type=bottom]");
        }
        for (int sx : new int[]{2, 11}) {
            for (int y = 1; y <= h; y++) for (int x = sx; x <= sx + 1; x++) for (int z = 6; z <= 8; z++) {
                boolean inner = x == (sx == 2 ? 3 : 11) && z == 7;
                v.set(x, y, z, inner && y % 4 < 2 ? LIGHT : WHITE);
            }
            // zarpas en la punta, hacia dentro
            int tip = sx == 2 ? 4 : 10;
            v.fill(tip, h - 1, 6, tip, h, 8, TRIM);
            v.set(sx, h + 1, 7, "lightning_rod"); v.set(sx + 1, h + 1, 7, "lightning_rod");
            // pies abocinados
            for (int k = 1; k <= 3; k++) v.fill(sx == 2 ? sx - (k < 2 ? 1 : 0) : sx + 1, 2, 6 - (3 - k) / 2, sx == 2 ? sx : sx + (k < 2 ? 2 : 1), 5 - k, 8 + (3 - k) / 2, WHITE);
        }
        // columna que gira: motor abajo y engranajes cada cinco
        v.set(7, 1, 7, MOTOR + "[axis=y]|iron_block");
        for (int y = 2; y <= h - 12; y++) v.set(7, y, 7, (y % 5 == 3 ? COG : SHAFT) + "[axis=y]|iron_bars");
        v.set(8, 3, 8, BIG + "[axis=y]|iron_bars");
        v.set(6, 8, 6, BIG + "[axis=y]|iron_bars");
        // travesaños entre las púas
        for (int y = 16; y < h - 6; y += 16) { v.fill(4, y, 6, 10, y, 6, "smooth_quartz_slab[type=top]"); v.fill(4, y, 8, 10, y, 8, "smooth_quartz_slab[type=top]"); }
        if (variant == 0) TokyoCityBuild.barrel(v, bar, 7, 2, 3, false);
        return v;
    }

    private TokyoCityTech() {}
}
