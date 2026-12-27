package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/**
 * El cuartel general del fondo del geofrente: una ciudadela octogonal escalonada, con un anillo flotante arriba.
 * Sótano con la cámara acorazada, vestíbulo, planta de laboratorios y sala de mando de doble altura. El frente mira al norte.
 */
public final class TokyoGeoCitadel {
    /** Lado del volumen, eje, capa del suelo de la planta baja y alto total. */
    public static final int SIZE = 89, MID = SIZE / 2, G = 10, TALL = G + 58;
    /** Lo que ocupa a cada lado del eje. */
    public static final int HALF = 42;

    /** Capas del suelo de cada planta: sótano, baja, laboratorios, mando y tejado. */
    private static final int CELLAR = G - 9, L1 = G + 9, L2 = G + 18, ROOF = G + 34;
    /** Eje de la escalera, al sur del centro, y sus radios. */
    private static final int CORE = 16, WELL = 6, WALL = 7;
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;

    private final Vox v = new Vox(SIZE, TALL, SIZE, G);
    private final Rooms rooms;
    private final Rand r;

    private TokyoGeoCitadel(long seed) { r = new Rand(seed); rooms = new Rooms(v, r.fork(1)); }

    public static Vox make(long seed) {
        TokyoGeoCitadel c = new TokyoGeoCitadel(seed);
        c.cellar();
        c.tier(36, G, L1);
        c.tier(29, L1, L2);
        c.tier(24, L2, ROOF);
        c.plinth();
        c.entrance();
        c.lobby();
        c.labs();
        c.command();
        c.stair();
        c.crown();
        return c.v;
    }

    /* ---------- útiles: coordenadas respecto al eje ---------- */

    private void set(int dx, int y, int dz, String s) { v.set(MID + dx, y, MID + dz, s); }

    private void air(int dx, int y, int dz) { v.set(MID + dx, y, MID + dz, B.AIR); }

    private void box(int x0, int y0, int z0, int x1, int y1, int z1, String s) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = y0; y <= y1; y++) set(x, y, z, s);
    }

    /** Radio octogonal. */
    private static double oct(int dx, int dz) { return Math.max(Math.max(Math.abs(dx), Math.abs(dz)), (Math.abs(dx) + Math.abs(dz)) * .71); }

    /** Luces empotradas: el suelo de cada planta es también el techo de la de abajo. */
    private static boolean lamp(int dx, int dz) { return Math.floorMod(dx, 6) == 0 && Math.floorMod(dz, 6) == 0; }

    private static boolean corner(int dx, int dz) { int a = Math.abs(dx), b = Math.abs(dz); return Math.abs(Math.max(a, b) - (a + b) * .71) < 1.2; }

    /* ---------- volumen ---------- */

    /** Un piso del escalonado: suelo, muros con franjas de cristal, techo y cornisa de luz. */
    private void tier(int rad, int y0, int y1) {
        for (int dx = -rad; dx <= rad; dx++) for (int dz = -rad; dz <= rad; dz++) {
            double d = oct(dx, dz);
            if (d > rad + .2) continue;
            boolean wall = d > rad - 1.1;
            set(dx, y0, dz, wall ? "white_concrete" : lamp(dx, dz) ? "sea_lantern" : "light_gray_concrete");
            for (int y = y0 + 1; y < y1; y++) {
                if (!wall) { air(dx, y, dz); continue; }
                int f = (y - y0) % 8, along = Math.abs(dx) > Math.abs(dz) ? dz : dx;
                boolean rib = corner(dx, dz) || Math.floorMod(along, 7) == 0;
                set(dx, y, dz, rib ? "smooth_quartz" : f >= 3 && f <= 6 ? "cyan_stained_glass" : "white_concrete");
            }
            set(dx, y1, dz, wall ? (Math.floorMod(dx + dz, 3) == 0 ? "sea_lantern" : "smooth_quartz") : lamp(dx, dz) ? "sea_lantern" : "white_concrete");
            // peto de la terraza
            if (wall) set(dx, y1 + 1, dz, "smooth_quartz_slab");
        }
    }

    /** El zócalo de alrededor, al ras de la planta baja. */
    private void plinth() {
        for (int dx = -HALF; dx <= HALF; dx++) for (int dz = -HALF; dz <= HALF; dz++) {
            double d = oct(dx, dz);
            if (d <= 36.2 || d > HALF + .2) continue;
            set(dx, G, dz, d > HALF - 1.2 ? (Math.floorMod(dx + dz, 6) == 0 ? "sea_lantern" : "smooth_quartz") : d > 38.5 && d < 39.8 ? "light_gray_concrete" : "white_concrete");
            for (int y = G + 1; y <= G + 4; y++) air(dx, y, dz);
        }
    }

    private void entrance() {
        for (int dx = -4; dx <= 4; dx++) for (int dz = -36; dz <= -34; dz++) for (int y = G + 1; y <= G + 5; y++) air(dx, y, dz);
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -40; dz <= -36; dz++) set(dx, G + 7, dz, Math.abs(dx) == 6 || dz == -40 ? "smooth_quartz" : dx % 3 == 0 ? "sea_lantern" : "white_concrete");
            if (Math.abs(dx) == 6) for (int y = G + 1; y <= G + 6; y++) set(dx, y, -40, "quartz_pillar");
            if (Math.abs(dx) == 5) for (int y = G + 1; y <= G + 6; y++) set(dx, y, -36, "quartz_pillar");
        }
    }

    /* ---------- plantas ---------- */

    private void lobby() {
        // columnas y alfombra de luz desde la puerta
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 8 + i * Math.PI / 4;
            int x = (int) Math.round(Math.cos(a) * 23), z = (int) Math.round(Math.sin(a) * 23);
            box(x - 1, G + 1, z - 1, x, L1 - 1, z, "quartz_block");
            box(x - 1, G + 3, z - 1, x, G + 3, z, "sea_lantern");
        }
        for (int dz = -33; dz <= 6; dz++) for (int dx : new int[]{-4, 4}) set(dx, G, dz, Math.floorMod(dz, 4) == 0 ? "sea_lantern" : "smooth_quartz");
        // mostrador redondo y vacío
        for (int dx = -6; dx <= 6; dx++) for (int dz = -20; dz <= -14; dz++) {
            double d = Math.hypot(dx, dz + 14);
            if (d > 4.6 && d < 5.8 && dz < -14) set(dx, G + 1, dz, "smooth_quartz_slab[type=top]");
        }
        // bancos y jardineras a los lados
        for (int side : new int[]{-1, 1}) for (int dz = -14; dz <= 14; dz += 7) {
            box(side * 28, G + 1, dz - 1, side * 28, G + 1, dz + 1, "quartz_stairs[facing=" + (side < 0 ? "west" : "east") + "]");
            if (dz < 14) { set(side * 28, G + 1, dz + 3, "moss_block"); set(side * 28, G + 2, dz + 3, "flowering_azalea"); }
        }
        rooms.loot(MID - 2, G + 1, MID - 17, "tokyo3", N);
        rooms.loot(MID + 2, G + 1, MID - 17, "tokyo3", N);
    }

    private void labs() {
        int y = L1;
        // pasillo en cruz y mamparas de cristal
        for (int dx = -27; dx <= 27; dx++) for (int dz = -27; dz <= 27; dz++) {
            if (oct(dx, dz) > 27.6 || Math.hypot(dx, dz - CORE) <= WALL + 2) continue;
            boolean partition = Math.abs(dx) == 4 || Math.abs(dz) == 4 && Math.abs(dx) > 4;
            if (!partition) continue;
            boolean door = Math.abs(dx) == 4 ? Math.abs(Math.abs(dz) - 13) <= 1 : false;
            for (int k = 1; k <= 4; k++) if (!(door && k <= 3)) set(dx, y + k, dz, k == 4 ? "smooth_quartz" : "light_gray_stained_glass"); // mamparas bajas: la sala se ve entera
        }
        // servidores (noroeste): armarios negros con puntos de luz
        for (int dx = -23; dx <= -8; dx += 4) for (int dz = -20; dz <= -8; dz++) {
            if (oct(dx, dz) > 26) continue;
            for (int k = 1; k <= 3; k++) set(dx, y + k, dz, r.chance(.18) ? "verdant_froglight" : r.chance(.3) ? "gray_concrete" : "black_concrete");
            set(dx, y + 4, dz, "polished_blackstone_slab");
        }
        // laboratorio (noreste): mesas con instrumental y tanques
        for (int dx = 8; dx <= 22; dx += 5) for (int dz = -19; dz <= -9; dz += 5) {
            if (oct(dx + 2, dz) > 26) continue;
            box(dx, y + 1, dz, dx + 2, y + 1, dz, "smooth_quartz_slab[type=top]");
            set(dx, y + 2, dz, r.chance(.5) ? "brewing_stand" : "glass_pane");
            set(dx + 2, y + 2, dz, r.chance(.5) ? "end_rod" : "cauldron");
        }
        for (int dz : new int[]{-22, -15, -8}) if (oct(23, dz) < 26) { box(23, y + 1, dz, 23, y + 1, dz, "sea_lantern"); box(23, y + 2, dz, 23, y + 4, dz, "light_blue_stained_glass"); set(23, y + 5, dz, "smooth_quartz_slab"); }
        // despachos (suroeste) y descanso (sureste): todo vacío y ordenado
        for (int dx = -23; dx <= -9; dx += 5) for (int dz = 8; dz <= 18; dz += 5) {
            if (oct(dx - 1, dz + 1) > 26) continue;
            box(dx, y + 1, dz, dx + 1, y + 1, dz, "birch_trapdoor[half=top]");
            set(dx, y + 1, dz + 1, "birch_stairs[facing=south]");
            set(dx + 1, y + 2, dz, "gray_carpet");
        }
        for (int dz = 8; dz <= 18; dz += 4) if (oct(22, dz) < 26) {
            box(18, y + 1, dz, 22, y + 1, dz, "white_wool");
            box(18, y + 2, dz, 18, y + 2, dz, "white_carpet");
            set(23, y + 1, dz, "barrel[facing=up]");
        }
        rooms.loot(MID - 25, y + 1, MID - 6, "tokyo3", E);
        rooms.loot(MID + 25, y + 1, MID - 6, "tokyo3", W);
    }

    private void command() {
        int y = L2;
        // suelo oscuro y anillo de luz
        for (int dx = -22; dx <= 22; dx++) for (int dz = -22; dz <= 22; dz++) {
            if (oct(dx, dz) > 22.6) continue;
            double d = Math.hypot(dx, dz);
            set(dx, y, dz, d > 19 && d < 20 || lamp(dx, dz) ? "sea_lantern" : "gray_concrete");
        }
        // mesa de proyección en el centro
        for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > 5.2) continue;
            set(dx, y, dz, "sea_lantern");
            set(dx, y + 1, dz, d > 4.2 ? "smooth_quartz_slab" : "light_blue_stained_glass");
        }
        for (int k = 3; k <= 6; k++) set(0, y + k, 0, "end_rod[facing=up]");
        // dos arcos de consolas mirando a la pantalla
        for (int dx = -18; dx <= 18; dx++) for (int dz = -16; dz <= 4; dz++) {
            double d = Math.hypot(dx, dz);
            boolean a = d > 8.6 && d < 9.8, b = d > 13.6 && d < 14.8;
            if (!(a || b) || Math.abs(dx) < 2 || dz > 2 || oct(dx, dz) > 21) continue;
            set(dx, y + 1, dz, "smooth_quartz_stairs[facing=north,half=top]");
            if (Math.floorMod(dx, 2) == 0) set(dx, y + 2, dz, "black_carpet");
            if (Math.floorMod(dx, 3) == 0) set(dx, y + 1, dz + 1, "dark_oak_stairs[facing=south]");
        }
        // estrado del mando, detrás
        box(-5, y + 1, 5, 5, y + 1, 7, "smooth_quartz");
        box(-5, y + 1, 4, 5, y + 1, 4, "smooth_quartz_slab");
        box(-2, y + 2, 6, 2, y + 2, 6, "smooth_quartz_slab[type=top]");
        set(0, y + 2, 7, "quartz_stairs[facing=south]");
        rooms.loot(MID - 4, y + 2, MID + 7, "tokyo3", N);
        rooms.loot(MID + 4, y + 2, MID + 7, "tokyo3", N);
        // pared de pantallas: círculos de alcance y barras, sin letreros
        for (int dx = -11; dx <= 11; dx++) for (int k = 3; k <= 13; k++) {
            double d = Math.hypot(dx + 6, k - 8);
            String s = "black_concrete";
            if (Math.abs(d - 4.5) < .55 || Math.abs(d - 2) < .55) s = "verdant_froglight";
            else if (d < .8) s = "pearlescent_froglight";
            else if (dx >= 3 && dx % 2 == 1 && k <= 4 + Math.floorMod((int) Rand.hash(7, dx, 3), 8)) s = "sea_lantern";
            if (k == 3 || k == 13 || Math.abs(dx) == 11) s = "smooth_quartz";
            set(dx, y + k, -21, s);
        }
    }

    /* ---------- sótano ---------- */

    private void cellar() {
        int y = CELLAR;
        for (int dx = -26; dx <= 26; dx++) for (int dz = -26; dz <= 26; dz++) {
            double d = oct(dx, dz);
            if (d > 26.2) continue;
            boolean wall = d > 24.8;
            set(dx, y, dz, lamp(dx, dz) && !wall ? "sea_lantern" : "polished_andesite");
            for (int k = 1; k <= 8; k++) if (wall) set(dx, y + k, dz, k == 5 ? "smooth_quartz" : "light_gray_concrete"); else air(dx, y + k, dz);
        }
        // pilares con luz
        for (int x : new int[]{-17, 17}) for (int z : new int[]{-12, 0, 12}) box(x, y + 1, z, x, y + 8, z, "sea_lantern");
        // cámara acorazada: doble muro, reja dentro y una sola puerta de hierro
        for (int dx = -11; dx <= 11; dx++) for (int dz = -21; dz <= -7; dz++) for (int k = 1; k <= 8; k++) {
            boolean shell = Math.abs(dx) >= 10 || dz <= -20 || dz >= -8 || k >= 7;
            if (shell) set(dx, y + k, dz, k == 3 && (dx & 1) == 0 && Math.abs(dx) < 10 ? "polished_blackstone_bricks" : "polished_blackstone");
        }
        for (int dx = -8; dx <= 8; dx++) for (int dz = -18; dz <= -10; dz++) set(dx, y, dz, Math.abs(dx) % 4 == 0 && dz % 4 == 0 ? "sea_lantern" : "polished_deepslate");
        for (int k = 1; k <= 3; k++) for (int dx = -1; dx <= 0; dx++) for (int dz = -8; dz <= -7; dz++) air(dx, y + k, dz);
        // las dos hojas y un botón a cada lado
        for (int dx = -1; dx <= 0; dx++) {
            String hinge = dx < 0 ? "left" : "right";
            set(dx, y + 1, -7, "iron_door[facing=north,half=lower,hinge=" + hinge + "]");
            set(dx, y + 2, -7, "iron_door[facing=north,half=upper,hinge=" + hinge + "]");
            set(dx, y + 3, -7, "polished_blackstone");
        }
        set(1, y + 2, -6, "polished_blackstone_button[face=wall,facing=south]");
        set(-2, y + 2, -6, "polished_blackstone_button[face=wall,facing=south]");
        set(1, y + 2, -9, "polished_blackstone_button[face=wall,facing=north]");
        set(-2, y + 2, -9, "polished_blackstone_button[face=wall,facing=north]");
        // reja interior con paso
        for (int dx = -9; dx <= 9; dx++) if (Math.abs(dx) > 1) for (int k = 1; k <= 6; k++) set(dx, y + k, -13, "iron_bars[east=true,west=true]");
        // poco y bien guardado
        for (int dx : new int[]{-6, -3, 3, 6}) {
            set(dx, y + 1, -19, "gold_block");
            rooms.loot(MID + dx, y + 2, MID - 19, "tokyo3_vault", S);
            set(dx, y + 4, -19, "sea_lantern");
        }
        rooms.loot(MID - 8, y + 1, MID - 17, "tokyo3_vault", E);
        rooms.loot(MID + 8, y + 1, MID - 17, "tokyo3_vault", W);
        // almacén ordenado a los lados
        for (int side : new int[]{-1, 1}) for (int dz = -8; dz <= 8; dz += 4) {
            box(side * 22, y + 1, dz, side * 22, y + 2, dz + 1, "barrel[facing=up]");
            box(side * 21, y + 1, dz, side * 21, y + 1, dz + 1, "light_gray_concrete");
        }
        rooms.loot(MID - 22, y + 3, MID, "tokyo3", E);
        rooms.loot(MID + 22, y + 3, MID, "tokyo3", W);
    }

    /* ---------- escalera y corona ---------- */

    /** Caracol de losas del sótano a la sala de mando: nueve bloques por vuelta, así cada planta sale por el este. */
    private void stair() {
        int low = CELLAR + 1, turn = 9, top = L2 + 1, h = top - low;
        for (int dx = -WALL; dx <= WALL; dx++) for (int dz = -WALL; dz <= WALL; dz++) {
            double d = Math.hypot(dx, dz), a = Math.atan2(dz, dx) / (Math.PI * 2);
            if (a < 0) a += 1;
            if (d > WALL + .4) continue;
            set(dx, CELLAR, CORE + dz, "smooth_stone");
            for (int y = low; y <= L2 + 5; y++) {
                if (d > WELL + .4) {
                    boolean door = dx > 0 && Math.abs(dz) <= 1 && (y - low) % turn <= 2 && y <= L2 + 3;
                    if (door) air(dx, y, CORE + dz);
                    else set(dx, y, CORE + dz, (y - low) % turn == 5 ? "cyan_stained_glass" : "white_concrete");
                } else if (d <= 2.6) set(dx, y, CORE + dz, (y - low) % turn == 2 && d > 1.6 ? "sea_lantern" : "quartz_block");
                else air(dx, y, CORE + dz);
            }
            set(dx, L2 + 6, CORE + dz, d < 4 ? "sea_lantern" : "white_concrete");
            if (d <= 2.6 || d > WELL + .4) continue;
            for (int k = 0; ; k++) {
                int half = 2 * h - (int) Math.round(2 * turn * (a + k));
                if (half < 1) break;
                set(dx, low + (half - 1) / 2, CORE + dz, (half & 1) != 0 ? "smooth_quartz_slab" : "smooth_quartz_slab[type=top]");
            }
        }
        // el hueco de las puertas no lleva nada delante
        for (int y : new int[]{CELLAR + 1, G + 1, L1 + 1, L2 + 1}) for (int dx = WALL + 1; dx <= WALL + 2; dx++) for (int dz = -1; dz <= 1; dz++) for (int k = 0; k < 3; k++) air(dx, y + k, CORE + dz);
    }

    /** Pilonos, anillo flotante y aguja. */
    private void crown() {
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) box(sx * 11 - 1, ROOF + 1, sz * 11 - 1, sx * 11, ROOF + 10, sz * 11, "quartz_pillar");
        for (int dx = -19; dx <= 19; dx++) for (int dz = -19; dz <= 19; dz++) {
            double d = Math.hypot(dx, dz);
            if (d < 13.5 || d > 18.5) continue;
            set(dx, ROOF + 10, dz, d < 14.6 || d > 17.4 ? "smooth_quartz_slab[type=top]" : "white_concrete");
            set(dx, ROOF + 11, dz, d > 17.4 || d < 14.6 ? "sea_lantern" : "white_concrete");
            if (d >= 14.6 && d <= 17.4) set(dx, ROOF + 12, dz, "smooth_quartz_slab");
        }
        for (int k = 1; k <= 20; k++) {
            int w = k < 6 ? 2 : k < 12 ? 1 : 0;
            for (int dx = -w; dx <= w; dx++) for (int dz = -w; dz <= w; dz++) set(dx, ROOF + k, dz, k % 5 == 0 ? "sea_lantern" : "quartz_block");
        }
        for (int k = 21; k <= 23; k++) set(0, ROOF + k, 0, "end_rod[facing=up]");
    }
}
