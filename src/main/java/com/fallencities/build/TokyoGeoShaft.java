package com.fallencities.build;

/**
 * El pozo central de la ciudad de la meseta: baja de la plaza al suelo del geofrente. Torre de cristal con escalera de caracol
 * de losas y, en el hueco del centro, dos tubos: uno de burbujas para subir y otro para dejarse caer a un estanque.
 */
public final class TokyoGeoShaft {
    /** Radio de fuera, lado del volumen y eje. */
    public static final int RAD = 9, SIZE = 2 * RAD + 3, MID = RAD + 1;
    /** Capas bajo el suelo que se pisa abajo, y lo que baja la escalera en cada vuelta. */
    public static final int BASE = 6;
    private static final int TURN = 12;

    /** walk = altura de los pies abajo y arriba; la capa 0 del volumen es walk de abajo - BASE. */
    public static Vox make(int low, int high) {
        int h = high - low; // lo que se sube
        Vox v = new Vox(SIZE, BASE + h + 7, SIZE, BASE - 1);
        int top = BASE + h; // capa de los pies arriba
        // el lado del puente de abajo es aquel donde la escalera pasa más alta: el otro quedaría cortado por los peldaños
        int east = lowest(h, 0), west = lowest(h, .5);
        int lowSide = east > west ? 1 : -1;
        for (int x = 0; x < SIZE; x++) for (int z = 0; z < SIZE; z++) {
            int dx = x - MID, dz = z - MID;
            double r = Math.hypot(dx, dz), a = turn(dx, dz);
            if (r > RAD + .5) continue;
            boolean wall = r > RAD - .5, door = wall && (Math.abs(dx) <= 1 || Math.abs(dz) <= 1);
            // cimiento
            for (int y = 0; y < BASE - 1; y++) v.set(x, y, z, "smooth_stone");
            v.set(x, BASE - 1, z, r < 3.5 ? "light_gray_concrete" : "white_concrete");
            for (int y = BASE; y < top + 6; y++) v.set(x, y, z, B.AIR);
            if (wall) {
                boolean rib = Math.floorMod((int) Math.round(a * 64), 8) == 0;
                for (int y = BASE; y < top + 5; y++) {
                    int f = y - BASE;
                    v.set(x, y, z, rib ? (f % 6 == 3 ? "sea_lantern" : "white_concrete") : f % (2 * TURN) == 0 && f > 0 ? "sea_lantern" : f % TURN == 0 ? "smooth_quartz" : "light_blue_stained_glass");
                }
                if (door) for (int y = BASE; y < BASE + 3; y++) v.set(x, y, z, B.AIR);
                if (door) for (int y = top; y < top + 3; y++) v.set(x, y, z, B.AIR);
            } else if (r > 3.6) {
                // escalera: a la vuelta a le toca estar TURN·a por debajo de la plaza
                for (int k = 0; ; k++) {
                    int half = 2 * h - (int) Math.round(2 * TURN * (a + k)); // altura en medios bloques sobre el suelo de abajo
                    if (half < 1) break;
                    int y = BASE + (half - 1) / 2;
                    v.set(x, y, z, (half & 1) != 0 ? "smooth_quartz_slab" : "smooth_quartz_slab[type=top]");
                    if (r < 4.6) v.set(x, y + 1, z, "iron_bars"); // barandilla hacia el hueco
                }
            }
            // techo de la garita y de la escalera
            v.set(x, top + 5, z, r < 3.5 ? "sea_lantern" : wall ? "smooth_quartz" : "white_concrete");
            v.set(x, top + 6, z, "smooth_quartz_slab");
        }
        // puentes al ascensor: al nivel de arriba por el oeste y abajo por donde no estorba la escalera
        bridge(v, top, -1);
        bridge(v, BASE, lowSide);
        // tubos: paredes de cristal y agua
        for (int y = BASE; y < top + 4; y++) for (int z : new int[]{MID - 2, MID + 2}) {
            for (int[] q : new int[][]{{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) v.set(MID + q[0], y, z + q[1], (y - BASE) % 8 == 5 ? "sea_lantern" : "glass");
            v.set(MID, y, z, B.AIR);
        }
        // subida: burbujas desde la arena de almas
        v.set(MID, BASE - 2, MID - 2, "soul_sand");
        for (int y = BASE - 1; y <= top; y++) v.set(MID, y, MID - 2, "bubble_column[drag=false]");
        gates(v, BASE, MID - 2, lowSide);
        gates(v, top, MID - 2, -1);
        // bajada: caída libre a un estanque hondo
        for (int y = BASE - 4; y <= BASE - 1; y++) v.set(MID, y, MID + 2, "water");
        v.set(MID, BASE - 5, MID + 2, "sea_lantern");
        gates(v, BASE, MID + 2, lowSide);
        gates(v, top, MID + 2, -1);
        v.set(MID, top + 4, MID - 2, "sea_lantern");
        v.set(MID, top + 4, MID + 2, "sea_lantern");
        return v;
    }

    /** Vuelta (0 a 1) del punto visto desde el eje; 0 hacia el este. */
    private static double turn(int dx, int dz) { double a = Math.atan2(dz, dx) / (Math.PI * 2); return a < 0 ? a + 1 : a; }

    /** Altura, sobre el suelo de abajo, del peldaño más bajo en la vuelta a. */
    private static int lowest(int h, double a) { return Math.floorMod(h - (int) Math.round(TURN * a), TURN); }

    /** Pasarela de 3 de ancho desde el borde hasta los dos tubos, con los pies en la capa y; side = hacia qué lado sale. */
    private static void bridge(Vox v, int y, int side) {
        for (int i = 1; i <= RAD - 1; i++) for (int dz = -3; dz <= 3; dz++) {
            int x = MID + side * i, z = MID + dz;
            // cerca de los tubos, ancho; hacia la pared, solo el pasillo del medio
            if (i > 2 && Math.abs(dz) > 1) continue;
            v.set(x, y - 1, z, "white_concrete");
            for (int k = 0; k < 3; k++) v.set(x, y + k, z, B.AIR);
        }
    }

    /** La boca de un tubo: dos puertas de valla abiertas, que sujetan el agua y dejan pasar. */
    private static void gates(Vox v, int y, int z, int side) {
        for (int k = 0; k < 2; k++) v.set(MID + side, y + k, z, "birch_fence_gate[facing=east,open=true]");
    }

    private TokyoGeoShaft() {}
}
