package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Tres módulos de la base submarina: el reactor, el almacén y los camarotes. Las medidas van respecto al centro (C) y al suelo de los túneles (G). */
final class SeaPodsTech extends SeaPods {
    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, WE = Direction.WEST;

    SeaPodsTech(boolean[] ports, long seed) { super(ports, seed); m.mess = .6; }

    @Override Vox build(Kind k) {
        for (int[] l : LEGS) {
            v.fill(l[0], 0, l[1], l[0] + l[2] - 1, G + BELLY, l[1] + l[2] - 1, "smooth_stone"); // fuste
            v.fill(l[0] - 1, G + BELLY, l[1] - 1, l[0] + l[2], G - 2, l[1] + l[2], "smooth_stone"); // capitel, metido en el casco
        }
        switch (k) {
            case REACTOR -> hull((x, y, z) -> Math.hypot(x, z) <= (y < BELLY || y > 13 ? -1 : y < 0 ? 12.5 + y * .9 : y < 6 ? 12.5 : 12.5 * Math.sqrt(1 - (y - 5) * (y - 5) / 80.)));
            case STORE -> hull((x, y, z) -> { double in = y < 0 ? -y * .9 : 0, a = Math.abs(x), b = Math.abs(z); return y >= BELLY && y <= 11 && a <= 12.5 - in && b <= 9.5 - in - Math.max(0, y - 7) * 1.7 && a + b <= 19 - in; });
            default -> hull((x, y, z) -> oct(x, z) <= (y < BELLY || y > 12 ? -1 : y < 0 ? 12.5 + y * .9 : y <= 5 ? 12.5 : y == 6 ? 11.5 : y < 12 ? 8.5 : 7.5));
        }
        shell(k == Kind.STORE ? 8 : 6);
        if (k == Kind.REACTOR) thicken();
        paint(k == Kind.STORE ? 8 : 6);
        switch (k) { case REACTOR -> reactorSkin(); case STORE -> storeSkin(); default -> quartersSkin(); }
        doors();
        boolean[] sea = new boolean[hull.length]; // los muebles no salen al agua
        for (int y = 0; y < G + H; y++) for (int z = 0; z < S; z++) for (int x = 0; x < S; x++) sea[i(x, y, z)] = v.get(x, y, z) == null;
        switch (k) { case REACTOR -> reactor(); case STORE -> store(); default -> quarters(); }
        for (int y = 0; y < G + H; y++) for (int z = 0; z < S; z++) for (int x = 0; x < S; x++) if (sea[i(x, y, z)]) v.set(x, y, z, (BlockState) null);
        Finish.connect(v);
        return v;
    }

    /* ---------- casco ---------- */

    /** Hormigón liso con manchas grandes; las cubiertas, más claras, y musgo solo por debajo del suelo. */
    private void paint(int roof) {
        for (int y = 0; y < G + H; y++) for (int z = 0; z < S; z++) for (int x = 0; x < S; x++) {
            boolean leg = y < G - 1 && v.get(x, y, z) != null;
            if (!leg && (!at(x, y, z) || inner(x, y, z) || y == G && at(x, y + 1, z) && inner(x, y + 1, z))) continue;
            double n = Noise.n3(s, x * .13, y * .13, z * .13), g = Noise.n3(s + 3, x * .22, y * .22, z * .22);
            boolean top = y >= G + roof || y > G && !at(x, y + 1, z);
            v.set(x, y, z, y < G - 1 && g > .66 + (y - 4) * .025 ? "mossy_cobblestone" : top ? "smooth_quartz" : n > .62 ? "andesite" : "smooth_stone");
        }
    }

    /** Une por caras los escalones de la cúpula, que solo se tocan en diagonal: rellena por dentro el rincón bajo cada uno. */
    private void thicken() {
        java.util.List<int[]> add = new java.util.ArrayList<>();
        for (int y = G + 6; y < G + H; y++) for (int z = 1; z < S - 1; z++) for (int x = 1; x < S - 1; x++) {
            if (!at(x, y, z) || inner(x, y, z) || !inner(x, y - 1, z)) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) { int a = x + d.getStepX(), c = z + d.getStepZ(); if (!at(a, y, c) && at(a, y - 1, c) && !inner(a, y - 1, c)) { add.add(new int[]{x, y - 1, z}); break; } }
        }
        for (int[] q : add) v.set(q[0], q[1], q[2], "smooth_quartz");
    }

    /** ¿Queda delante de una boca abierta? */
    private boolean mouth(int a, int b) { return Math.abs(a) < 5 && (b < -6 && ports[0] || b > 6 && ports[2]) || Math.abs(b) < 5 && (a > 6 && ports[1] || a < -6 && ports[3]); }

    private interface Spot { boolean in(int a, int b); }

    /** Franja de ventanas entre dos alturas, con marco oscuro arriba y abajo, un parteluz cada cuatro y focos detrás de la fila alta. */
    private void windows(int y0, int y1, Spot where) {
        for (int z = 1; z < S - 1; z++) for (int x = 1; x < S - 1; x++) {
            int a = x - C, b = z - C;
            if (mouth(a, b) || !where.in(a, b) || !at(x, G + y0, z) || inner(x, G + y0, z)) continue;
            boolean post = Math.floorMod(Math.abs(a) > Math.abs(b) ? b : a, 4) == 2;
            for (int y = y0 - 1; y <= y1 + 1; y++) if (!inner(x, G + y, z)) v.set(x, G + y, z, y < y0 || y > y1 ? TRIM : post ? METAL : "light_blue_stained_glass");
        }
        for (int z = 1; z < S - 1; z++) for (int x = 1; x < S - 1; x++) {
            if (!inner(x, G + y1, z) || (x + z) % 2 != 0) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) { BlockState q = v.get(x + d.getStepX(), G + y1, z + d.getStepZ()); if (q != null && B.key(q).endsWith("glass")) v.set(x, G + y1, z, "sea_lantern"); }
        }
    }

    /* ---------- ayudas de interior ---------- */

    private void put(int a, int y, int b, String q) { v.set(C + a, G + y, C + b, q); }

    private boolean room(int x, int y, int z) { return v.get(x, y, z) != null && v.empty(x, y, z) && v.empty(x, y + 1, z) && v.get(x, y - 1, z) != null && !v.empty(x, y - 1, z); }

    /** Barril en el primer hueco libre cerca. y = suelo. */
    private void loot(int a, int y, int b, String t) { for (int k = 0; k < 40; k++) { int x = C + a + (k == 0 ? 0 : r.i(-2, 2)), z = C + b + (k == 0 ? 0 : r.i(-2, 2)); if (room(x, G + y + 1, z) && (k > 30 || Math.abs(x - C) > 1 && Math.abs(z - C) > 1)) { m.loot(x, G + y + 1, z, t); return; } } }

    private void mob(int a, int y, int b, Mobs.Kind q) { for (int k = 0; k < 40; k++) { int x = C + a + (k == 0 ? 0 : r.i(-2, 2)), z = C + b + (k == 0 ? 0 : r.i(-2, 2)); if (room(x, G + y + 1, z)) { m.spawner(x, G + y + 1, z, q); return; } } }

    private void door(int a, int y, int b, Direction f) { v.door(C + a, G + y, C + b, "createdeco:industrial_iron_door|spruce_door", f, r.chance(.6), false); m.keepOpen(C + a, C + b); }

    private void rails(int y) { Works.edge(v, 1, 1, S - 2, S - 2, G + y + 1); }

    /* ---------- reactor ---------- */

    private void reactorSkin() {
        // nervios de la cúpula: ocho, un aro en el arranque y otro arriba
        for (int y = 6; y <= 13; y++) for (int a = -13; a <= 13; a++) for (int b = -13; b <= 13; b++) {
            if (!at(C + a, G + y, C + b) || inner(C + a, G + y, C + b)) continue;
            boolean rib = Math.abs(a) < 1 || Math.abs(b) < 1 || Math.abs(Math.abs(a) - Math.abs(b)) < 1;
            if (rib || y == 6 || Math.hypot(a, b) < 3) v.set(C + a, G + y, C + b, TRIM);
        }
        windows(2, 4, (a, b) -> Math.min(Math.abs(a), Math.abs(b)) > 2 || Math.min(Math.abs(a), Math.abs(b)) < 3);
        // chimeneas cortas
        for (int[] q : new int[][]{{-8, 4}, {-4, 8}, {8, -4}}) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int y = 6; y <= (a == 0 && b == 0 ? 13 : 14); y++)
            if (!at(C + q[0] + a, G + y, C + q[1] + b)) put(q[0] + a, y, q[1] + b, y == 14 ? TRIM : y == 12 ? METAL : "smooth_stone");
    }

    private void reactor() {
        // foso con agua y brocal; el núcleo sube hasta la cúpula
        for (int a = -5; a <= 5; a++) for (int b = -5; b <= 5; b++) {
            double d = Math.hypot(a, b);
            if (d <= 4.4) { put(a, -2, b, "polished_deepslate"); put(a, -1, b, "water"); v.set(C + a, G, C + b, B.AIR); }
            else if (d <= 5.5) put(a, 0, b, (a + b & 1) == 0 ? "yellow_concrete" : "black_concrete");
        }
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
            double d = Math.hypot(a, b);
            if (d > 2.3) continue;
            for (int y = -1; y <= 12; y++) {
                if (!inner(C + a, G + y, C + b) && y > 0) continue;
                boolean cap = y < 1 || y == 4 || y > 7;
                if (cap ? y > 8 && d > 1.1 : false) continue; // por arriba, solo la tubería
                put(a, y, b, cap ? METAL : d < 1.5 ? "sea_lantern" : "cyan_stained_glass");
            }
        }
        // pasarela en anillo pegada a la pared, con su escalera
        for (int a = -12; a <= 12; a++) for (int b = -12; b <= 12; b++) if (Math.hypot(a, b) > 8.2 && inner(C + a, G + 5, C + b)) put(a, 5, b, Works.GRATE);
        Works.flight(v, C - 2, C - 5, G, 5, 2, WE);
        for (int a : new int[]{-6, 6}) for (int b : new int[]{-6, 6}) if (a > 0 || b > 0) for (int y = 1; y < 5; y++) put(a, y, b, METAL);
        // maquinaria bajo el anillo: turbina, bombas y depósitos
        for (int o = 0; o < 2; o++) { int a = 6 + o * 2; for (int y = 1; y <= 3; y++) put(a, y, -7, "create:fluid_tank|iron_block"); }
        for (int a = -9; a <= -6; a++) { put(a, 1, 6, METAL); put(a, 2, 6, a == -9 ? METAL : "create:shaft[axis=x]|iron_bars"); }
        put(-7, 2, 6, "create:flywheel[axis=x]|iron_block"); put(-5, 1, 6, "create:andesite_casing|iron_block"); put(-5, 2, 6, "create:brass_casing|iron_block");
        put(-6, 1, 8, "create:mechanical_pump[facing=east]|iron_block"); put(-5, 1, 8, "create:fluid_tank|iron_block"); put(-5, 2, 8, "create:fluid_tank|iron_block"); put(-7, 1, 8, "create:fluid_tank|iron_block");
        for (int b = -6; b <= -4; b++) { put(8, 1, b, "create:andesite_casing|iron_block"); put(8, 2, b, b == -5 ? "redstone_lamp" : "create:industrial_iron_block|iron_block"); }
        // panel de mandos, de cara al núcleo
        for (int a = 3; a <= 7; a++) { put(a, 1, 7, "gray_concrete"); put(a, 2, 7, r.pick("lever[face=floor]", "stone_button[face=floor]", "daylight_detector", "lever[face=floor,powered=true]")); if (a % 2 == 0) m.chair(C + a, G + 1, C + 8, N); }
        rails(5);
        rails(0);
        loot(8, 0, 6, "seabase"); loot(7, 0, -5, "industrial"); loot(-7, 0, 4, "industrial"); loot(-3, 0, 9, "seabase"); loot(7, 5, 7, "seabase"); loot(-7, 5, 7, "industrial"); loot(7, 5, -7, "seabase");
        mob(4, 0, -7, Mobs.Kind.SEWER); mob(-6, 5, 8, Mobs.Kind.WALKERS);
        for (int o : new int[]{-1, 1}) for (int q : new int[]{-1, 1}) { int y = 7; while (v.empty(C + o * 5, G + y + 1, C + q * 5)) y++; put(o * 5, y, q * 5, "sea_lantern"); }
    }

    /* ---------- almacén ---------- */

    private void storeSkin() {
        windows(3, 5, (a, b) -> Math.abs(b) < 6 && Math.abs(a) > 9);
        windows(3, 5, (a, b) -> b < -6 && Math.abs(a) < 9);
        windows(3, 5, (a, b) -> b > 6 && a < 3 && a > -9);
        // puerta de carga cerrada al sur, con marco amarillo, umbral en voladizo y raíles
        for (int a = 4; a <= 10; a++) for (int y = 0; y <= 6; y++) {
            boolean rim = a == 4 || a == 10 || y == 6;
            if (a < 10 || y > 0) if (at(C + a, G + y, C + 9)) put(a, y, 9, y == 0 ? "yellow_concrete" : rim ? "yellow_concrete" : y % 2 == 0 ? "gray_concrete" : METAL);
        }
        for (int a = 4; a <= 9; a++) for (int b = 10; b <= 12; b++) put(a, 0, b, b == 12 ? "yellow_concrete" : "smooth_stone");
        for (int a : new int[]{4, 9}) for (int b = 10; b <= 11; b++) put(a, -1, b, "smooth_stone");
        // cumbrera y costillas de la cubierta
        for (int a = -12; a <= 12; a++) for (int b = -9; b <= 9; b++) for (int y = 8; y <= 11; y++) if (at(C + a, G + y, C + b) && !inner(C + a, G + y, C + b) && (Math.floorMod(a, 6) == 0)) put(a, y, b, "gray_concrete");
        for (int a : new int[]{-6, 5}) for (int x = 0; x < 2; x++) for (int b = -1; b <= 0; b++) { put(a + x, 12, b, "smooth_stone"); put(a + x, 13, b, TRIM); }
    }

    private void store() {
        // estanterías de seis de alto en tres cuadrantes; al nordeste, el altillo
        for (int qa : new int[]{-1, 1}) for (int qb : new int[]{-1, 1}) {
            if (qa > 0 && qb < 0) continue;
            for (int row : new int[]{3, 6}) for (int k = 3; k <= 9; k++) for (int y = 1; y <= 6; y++) {
                int a = qa * k, b = qb * row;
                if (!inner(C + a, G + y, C + b)) continue;
                if (k % 3 == 0) put(a, y, b, "create:industrial_iron_block|iron_block");
                else if (y == 3 || y == 5) put(a, y, b, "spruce_planks");
                else if (y < 3 && r.chance(.12)) m.loot(C + a, G + y, C + b, r.pick("industrial", "food", "seabase"));
                else if (r.chance(y == 2 ? .5 : .75)) put(a, y, b, r.pick("create:andesite_casing|iron_block", "create:cardboard_block|composter", "create:cardboard_block|composter", "createdeco:brown_shipping_container|smooth_stone", "hay_block", "white_wool"));
            }
        }
        // altillo a +4 con su escalera y despacho encima
        for (int a = 2; a <= 6; a++) for (int b = -8; b <= -2; b++) if (inner(C + a, G + 4, C + b)) put(a, 4, b, a == 2 || a == 6 || b == -2 ? METAL : Works.GRATE);
        for (int a : new int[]{2, 6}) for (int b : new int[]{-8, -2}) for (int y = 1; y < 4; y++) if (inner(C + a, G + y, C + b)) put(a, y, b, METAL);
        Works.flight(v, C + 10, C - 2, G, 4, 2, WE);
        m.table(C + 3, G + 5, C - 5); m.chair(C + 4, G + 5, C - 5, WE); put(3, 6, -5, "lantern");
        loot(3, 4, -7, "seabase"); loot(5, 4, -6, "industrial"); loot(4, 0, -6, "food"); loot(9, 0, -7, "industrial"); loot(-10, 0, 4, "seabase");
        for (int k = 0; k < 7; k++) { int a = r.i(7, 11), b = r.i(-8, -5); if (room(C + a, G + 1, C + b)) { put(a, 1, b, r.pick("create:cardboard_block|composter", "hay_block")); if (r.chance(.4)) put(a, 2, b, "create:cardboard_block|composter"); } }
        // puente grúa: viga de punta a punta, carro y una caja colgando
        int t = r.pick(-6, -5, 5, 6);
        for (int a = -11; a <= 11; a++) if (inner(C + a, G + 9, C)) put(a, 9, 0, "yellow_concrete");
        for (int b = -3; b <= 3; b++) if (inner(C + t, G + 9, C + b)) put(t, 9, b, METAL);
        for (int y = 6; y <= 8; y++) put(t, y, 0, "chain[axis=y]");
        put(t, 5, 0, "createdeco:brown_shipping_container|barrel"); put(t, 4, 0, "createdeco:brown_shipping_container|barrel");
        for (int a : new int[]{-9, -3, 3, 9}) for (int b : new int[]{-3, 3}) if (inner(C + a, G + 9, C + b)) put(a, 9, b, "sea_lantern");
        rails(4);
        mob(-6, 0, 4, Mobs.Kind.WALKERS); mob(9, 0, 5, Mobs.Kind.SEWER);
    }

    /* ---------- camarotes ---------- */

    private void quartersSkin() {
        windows(2, 4, (a, b) -> !(a < 0 && b < 0 && Math.min(-a, -b) > 5));
        windows(2, 5, (a, b) -> a < 0 && b < 0 && Math.min(-a, -b) > 5); // ventanal de la sala común
        boolean[] keep = ports.clone(); java.util.Arrays.fill(ports, false); // arriba no hay bocas que respetar
        windows(8, 10, (a, b) -> true);
        System.arraycopy(keep, 0, ports, 0, 4);
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) { put(a, 13, b, "smooth_stone"); if (Math.max(Math.abs(a), Math.abs(b)) < 2) put(a, 14, b, TRIM); }
    }

    private void quarters() {
        B.Mix wall = B.mix("white_concrete"), wood = B.mix("birch_planks");
        // forjado
        for (int a = -12; a <= 12; a++) for (int b = -12; b <= 12; b++) { if (inner(C + a, G + 6, C + b)) v.set(C + a, G + 6, C + b, wood.first()); if (inner(C + a, G + 1, C + b) && a > 2 && Math.abs(b) > 2) put(a, 0, b, b < 0 ? "smooth_quartz" : "birch_planks"); if (inner(C + a, G + 1, C + b) && a < -2 && b < -2) put(a, 0, b, "cyan_wool"); }
        // abajo: cocina al nordeste, dos camarotes al sudeste, sala común al noroeste y escalera al sudoeste
        for (int k = 2; k <= 12; k++) for (int y = 1; y <= 5; y++) {
            for (int b : new int[]{-2, 2}) wall(k, y, b, wall);
            for (int o : new int[]{-1, 1}) wall(2, y, o * k, wall);
            if (k > 2) wall(7, y, k, wall);
        }
        door(5, 1, -2, SO); door(4, 1, 2, N); door(9, 1, 2, N);
        Works.flight(v, C - 8, C + 3, G, 6, 2, E);
        for (int b = 3; b <= 4; b++) v.set(C - 6, G + 6, C + b, B.AIR);
        m.furnish("kitchen", C + 3, C - 8, C + 9, C - 3, G + 1, 5); m.loot(C + 3, G + 1, C - 8, "food");
        cabin(3, 3, 6, 9, 1); cabin(8, 3, 11, 6, 1);
        // sala común: sofás hacia el ventanal, mesa larga y estantería
        for (int k = -6; k <= -4; k++) { m.sofa(C + k, G + 1, C - 4, N); if (k > -6) m.table(C + k - 2, G + 1, C - 7); }
        m.chair(C - 9, G + 1, C - 7, E); for (int y = 1; y <= 2; y++) { put(-3, y, -9, "bookshelf"); put(-3, y, -8, "bookshelf"); }
        loot(-9, 0, -4, "seabase"); loot(-4, 0, 7, "food"); loot(-9, 0, 6, "seabase");
        // arriba: tres camarotes al norte, baño al sudeste y rellano
        for (int k = -8; k <= 8; k++) for (int y = 7; y <= 11; y++) { wall(k, y, -2, wall); if (k >= 2) { wall(k, y, 2, wall); wall(2, y, k, wall); } if (k <= -2) { wall(-3, y, k, wall); wall(3, y, k, wall); } }
        door(-5, 7, -2, SO); door(0, 7, -2, SO); door(5, 7, -2, SO); door(4, 7, 2, N);
        cabin(-6, -5, -4, -3, 7); cabin(-2, -7, 2, -3, 7); cabin(4, -5, 6, -3, 7);
        m.furnish("bath", C + 3, C + 3, C + 5, C + 5, G + 7, 5); loot(3, 6, 4, "medicine");
        loot(-1, 6, 6, "seabase");
        rails(6);
        for (int[] q : new int[][]{{0, 5, 0}, {-6, 5, -6}, {-7, 5, 7}, {0, 11, 0}, {0, 11, 4}}) put(q[0], q[1], q[2], "sea_lantern");
        mob(-5, 0, 8, Mobs.Kind.WALKERS); mob(5, 6, 0, Mobs.Kind.WALKERS); mob(-9, 0, -2, Mobs.Kind.SEWER);
    }

    private void wall(int a, int y, int b, B.Mix q) { if (inner(C + a, G + y, C + b)) v.set(C + a, G + y, C + b, q.first()); }

    private void cabin(int a0, int b0, int a1, int b1, int y) { m.furnish("bedroom", C + a0, C + b0, C + a1, C + b1, G + y, 5); }
}
