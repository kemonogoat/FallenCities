package com.fallencities.build;

import net.minecraft.core.Direction;

/** Dos módulos de la base submarina: el hangar con piscina de inmersión y la cúpula mirador. */
class SeaPodsDock extends SeaPods {
    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    /** Medio ancho y medio largo de la piscina. */
    private static final int PX = 4, PZ = 6;

    SeaPodsDock(boolean[] ports, long seed) { super(ports, seed); }

    @Override Vox build(Kind k) {
        if (k == Kind.DOCK) dock(); else observatory();
        finish(k != Kind.DOCK || bust > 0);
        // si se ha inundado, las lámparas que estaban en la pared del boquete se fueron con ella
        for (int z = 1; z < S - 1; z++) for (int x = 1; x < S - 1; x++) for (int y = G + 3; y <= G + 4; y++) {
            if (!inner(x, y, z) || !B.key(v.get(x, y, z)).endsWith("sea_lantern")) continue;
            boolean held = false;
            for (Direction d : Direction.values()) { int a = x + d.getStepX(), b = y + d.getStepY(), c = z + d.getStepZ(); held |= full(v.get(a, b, c)) && !B.key(v.get(a, b, c)).endsWith("sea_lantern"); }
            if (!held) v.set(x, y, z, "water");
        }
        return v;
    }

    /* ---------- piezas ---------- */

    /** Interior de verdad: sin las celdas que rellenan los escalones del techo, para que cada capa del casco toque a la siguiente por una cara. */
    private boolean open(int x, int y, int z) {
        if (!inner(x, y, z)) return false;
        for (Direction d : Direction.Plane.HORIZONTAL) if (!at(x + d.getStepX(), y + 1, z + d.getStepZ())) return false;
        return true;
    }

    private boolean free(int dx, int y, int dz) { return open(C + dx, G + y, C + dz) && v.empty(C + dx, G + y, C + dz); }

    /** Acabado común del casco, también en los escalones que open() deja macizos. */
    private void paint(int roof) {
        for (int y = G + BELLY; y < G + H; y++) for (int z = 0; z < S; z++) for (int x = 0; x < S; x++) {
            if (!at(x, y, z) || open(x, y, z) || y == G && at(x, y + 1, z) && inner(x, y + 1, z)) continue;
            v.set(x, y, z, skin(x, y, z, y >= G + roof && !at(x, y + 1, z)));
        }
    }

    /**
     * Ventana corrida de dos bloques de alto desde la capa y: cristal abajo, y arriba cristal con una lámpara detrás. Deja libres las bocas de túnel.
     * Solo cambia la pared que tiene el interior justo detrás.
     */
    private void windows(int y, int step) {
        for (int z = 0; z < S; z++) for (int x = 0; x < S; x++) for (Direction d : Direction.Plane.HORIZONTAL) {
            int a = x - d.getStepX(), c = z - d.getStepZ(), u = d.getAxis() == Direction.Axis.X ? z - C : x - C;
            if (Math.abs(u) < 4 || !at(x, G + y, z) || inner(x, G + y, z) || at(x + d.getStepX(), G + y, z + d.getStepZ()) || !inner(a, G + y, c) || !inner(a, G + y + 1, c)) continue;
            boolean post = Math.floorMod(u, step) == 0;
            for (int h = 0; h < 2; h++) v.set(x, G + y + h, z, post ? TRIM : "light_blue_stained_glass");
            if (!post) v.set(a, G + y + 1, c, "sea_lantern");
        }
    }

    /** Mandos: mueble gris con pantalla o palanca encima. */
    private void console(int dx, int dz, boolean screen) { if (!free(dx, 1, dz)) return; put(dx, 1, dz, "gray_concrete"); if (free(dx, 2, dz)) put(dx, 2, dz, screen ? "black_concrete" : "lever[face=floor]"); }

    private void stash(int dx, int y, int dz, String t) { if (free(dx, y, dz)) m.loot(C + dx, G + y, C + dz, t); }

    private void mob(int dx, int y, int dz, Mobs.Kind k) { if (free(dx, y, dz)) m.spawner(C + dx, G + y, C + dz, k); }

    /** Lámparas en el techo, en lo más alto de cada columna. */
    private void lights(int[][] at) {
        for (int[] q : at) { int y = 1; while (open(C + q[0], G + y + 1, C + q[1])) y++; if (free(q[0], y, q[1])) put(q[0], y, q[1], "sea_lantern"); }
    }

    /* ---------- hangar ---------- */

    private void dock() {
        hull((x, y, z) -> {
            double in = y < BELLY ? 99 : y < 0 ? -y * .9 : y <= 8 ? 0 : (y - 8) * 1.6, a = Math.abs(x), b = Math.abs(z);
            boolean body = y <= 11 && a <= 10.5 - in && b <= 13.5 - in && a + b <= 19 - in;
            double t = 5.5 - Math.max(0, y - 11) * .6; // torreta en tronco de pirámide
            return body || y > 8 && y <= 15 && a <= t && b <= t;
        });
        shell(9);
        paint(9);
        windows(3, 4);
        doors();
        pool = new int[]{PX, PZ};
        // piscina: agua a ras del suelo y el casco abierto por debajo
        v.fill(C - PX, G + BELLY, C - PZ, C + PX, G, C + PZ, "water");
        for (int a = -PX - 1; a <= PX + 1; a++) for (int b = -PZ - 1; b <= PZ + 1; b++) if (Math.abs(a) == PX + 1 || Math.abs(b) == PZ + 1) {
            put(a, 0, b, Math.floorMod(a + b, 4) < 2 ? "yellow_concrete" : "black_concrete");
            for (int y = BELLY; y < 0; y++) put(a, y, b, y == -2 && Math.floorMod(a + b, 5) == 0 ? "sea_lantern" : "light_gray_concrete");
        }
        for (int y = -2; y <= 0; y++) { put(-PX, y, 3, "ladder[facing=east,waterlogged=true]"); put(PX, y, -3, "ladder[facing=west,waterlogged=true]"); }
        submarine();
        // puente grúa: dos carriles, viga con carro y cadena hasta el submarino
        for (int e : new int[]{-7, 7}) { for (int b = -9; b <= 9; b++) if (free(e, 7, b)) put(e, 7, b, METAL); for (int b : new int[]{-8, 8}) for (int y = 1; y < 7; y++) if (free(e, y, b)) put(e, y, b, METAL); }
        for (int a = -6; a <= 6; a++) put(a, 7, 1, "yellow_concrete");
        put(0, 6, 1, METAL); put(0, 5, 1, "chain[axis=y]"); put(0, 4, 1, "chain[axis=y]");
        // taquillas con trajes de buzo, al oeste
        for (int b = -7; b <= -3; b++) {
            if (Math.floorMod(b, 2) != 0) { for (int y = 1; y < 4; y++) if (free(-9, y, b)) put(-9, y, b, "light_gray_concrete"); continue; }
            put(-9, 1, b, "orange_terracotta"); put(-9, 2, b, "orange_concrete"); if (free(-9, 3, b)) put(-9, 3, b, "light_blue_stained_glass");
        }
        for (int b = 4; b <= 7; b++) if (b % 2 == 0) stash(-9, 1, b, "seabase"); else if (free(-9, 1, b)) { put(-9, 1, b, "light_gray_concrete"); put(-9, 2, b, "light_gray_concrete"); }
        // taller, al este por el norte, y mandos por el sur
        m.furnish("workshop", C + 7, C - 10, C + 9, C - 3, G + 1, 3);
        for (int a = 5; a <= 10; a++) for (int b = -11; b <= -2; b++) if (inner(C + a, G + 3, C + b) && B.key(v.get(C + a, G + 3, C + b)).endsWith("lamp")) put(a, 3, b, "air"); // colgaría en el aire: el techo está más alto
        for (int b = 3; b <= 8; b++) console(9, b, b % 3 != 0);
        for (int b : new int[]{4, 7}) if (free(8, 1, b)) m.chair(C + 8, G + 1, C + b, E);
        stash(6, 1, 10, "industrial"); stash(-6, 1, -10, "industrial"); stash(-5, 1, 11, "seabase");
        for (int[] q : new int[][]{{5, -11}, {6, -10}, {-6, 10}}) if (free(q[0], 1, q[1])) put(q[0], 1, q[1], r.pick("barrel", "yellow_concrete", "create:cardboard_block|composter"));
        lights(new int[][]{{-8, -10}, {8, -10}, {-8, 10}, {8, 10}, {0, -11}, {0, 11}});
        mob(-7, 1, 0, Mobs.Kind.SEWER); mob(6, 1, 9, Mobs.Kind.WALKERS);
    }

    /** Minisubmarino amarillo a flote, con morro de cristal, torreta, hélice y patines. Macizo: no guarda aire bajo el agua. */
    private void submarine() {
        for (int b = -4; b <= 4; b++) for (int a = -2; a <= 2; a++) for (int y = -2; y <= 2; y++) {
            double q = b == -4 || b == 4 ? 1 : b == -3 || b == 3 ? 1.5 : 2.3;
            if (Math.hypot(a, y) > q) continue;
            boolean side = Math.abs(a) == 2 && y == 0 && Math.floorMod(b, 2) == 0;
            put(a, y, b, b <= -3 ? "light_blue_stained_glass" : side ? "black_stained_glass" : b == 2 ? "black_concrete" : "yellow_concrete");
        }
        put(0, 0, -3, "sea_lantern");
        for (int b = 0; b <= 2; b++) for (int a = -1; a <= 1; a++) put(a, 3, b, a == 0 && b == 1 ? "gray_concrete" : "yellow_concrete");
        put(0, 0, 5, "gray_concrete"); put(-1, 0, 5, "iron_bars[waterlogged=true]"); put(1, 0, 5, "iron_bars[waterlogged=true]"); put(0, -1, 5, "iron_bars[waterlogged=true]");
        for (int e : new int[]{-2, 2}) for (int b = -2; b <= 2; b++) { put(e, -3, b, Math.abs(b) == 2 ? "gray_concrete" : "polished_deepslate"); if (Math.abs(b) == 2) { put(e, -2, b, "gray_concrete"); put(e, -1, b, "gray_concrete"); } }
    }

    /* ---------- mirador ---------- */

    private void observatory() {
        hull((x, y, z) -> {
            double d = Math.hypot(x, z);
            if (y < BELLY || y > 15) return false;
            if (y < 0) return d <= 12.5 + y * .9;
            if (y <= 5) return d <= 12.5;
            double h = (y - 5) / 10.6;
            return d <= 11.4 * Math.sqrt(Math.max(0, 1 - h * h));
        });
        shell(5);
        paint(5);
        // cúpula: cristal con ocho costillas y tres aros
        for (int y = G + 6; y <= G + 15; y++) for (int z = 0; z < S; z++) for (int x = 0; x < S; x++) {
            if (!at(x, y, z) || open(x, y, z)) continue;
            int a = x - C, b = z - C;
            boolean rib = a == 0 || b == 0 || Math.abs(a) == Math.abs(b) || y == G + 6 || y == G + 11 || y == G + 15;
            v.set(x, y, z, rib ? METAL : "light_blue_stained_glass");
        }
        windows(2, 3);
        doors();
        gallery();
        // telescopio en el centro, apuntando a la cúpula
        v.fill(C - 1, G + 1, C - 1, C + 1, G + 1, C + 1, "gray_concrete"); v.fill(C, G + 2, C, C, G + 3, C, METAL);
        for (int k = 0; k < 6; k++) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int h = 0; h < 2; h++) {
            int o = k * 2 / 3; // tubo de tres de grueso, sin esquinas
            if ((a == 0 || b == 0) && free(a + o, 4 + k + h, b - o)) put(a + o, 4 + k + h, b - o, k == 5 && h == 1 ? "black_stained_glass" : k == 0 || k == 4 ? "gray_concrete" : "white_concrete");
        }
        // asientos en anillo, mirando al centro
        for (int a : new int[]{-1, 1}) for (int b : new int[]{-1, 1}) {
            m.chair(C + 4 * a, G + 1, C + 2 * b, a < 0 ? E : W); m.chair(C + 2 * a, G + 1, C + 4 * b, b < 0 ? SO : N);
            if (r.chance(.8)) m.chair(C + 3 * a, G + 1, C + 3 * b, b < 0 ? SO : N);
        }
        // mesa de mapas, consolas y sonar
        for (int b = 5; b <= 6; b++) for (int a = 5; a <= 7; a++) put(a, 1, b, a == 6 ? "cartography_table" : "polished_andesite");
        put(5, 2, 5, "white_carpet"); put(7, 2, 6, "lantern");
        for (int a = 4; a <= 11; a++) for (int b = -11; b <= -4; b++) { double d = Math.hypot(a, b); if (d > 10 && d < 11.2) console(a, b, (a + b & 1) == 0); }
        put(6, 1, -5, "gray_concrete"); put(6, 2, -5, "lime_stained_glass"); // pantalla del sonar
        stash(-8, 1, 7, "seabase"); stash(-7, 1, 8, "lab"); stash(8, 1, 7, "lab"); stash(9, 7, 0, "seabase"); stash(0, 7, 9, "lab");
        mob(-8, 1, -5, Mobs.Kind.WALKERS); mob(3, 1, 8, Mobs.Kind.SEWER);
    }

    /** Anillo a +6, con barandilla, y la escalera recta que sube por el oeste. */
    private void gallery() {
        for (int a = -11; a <= 11; a++) for (int b = -11; b <= 11; b++) {
            double d = Math.hypot(a, b);
            boolean pad = a >= -6 && a <= -5 && b <= -4 && b >= -6;
            if ((d >= 7.5 || pad) && open(C + a, G + 6, C + b)) put(a, 6, b, d < 8.3 ? "gray_concrete" : (a * a + b * b) % 11 == 0 && d > 8.6 ? "sea_lantern" : "smooth_stone");
        }
        Works.flight(v, C - 6, C + 2, G, 6, 2, N);
        Works.edge(v, C - 11, C - 11, C + 11, C + 11, G + 7);
    }
}
