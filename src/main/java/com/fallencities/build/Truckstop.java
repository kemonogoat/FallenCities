package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/**
 * Área de servicio de carretera: marquesina de coches y otra más alta de camiones, tienda con restaurante y habitaciones encima, aparcamiento de camiones,
 * taller, merendero y tótem de precios. Ocupa todo su recinto; la capa G es el suelo y se entra por el centro del norte.
 */
public final class Truckstop {
    public static final int W = 72, D = 56, G = 1, H = 32;
    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, WE = Direction.WEST;
    /** Edificio principal, retranqueo de su planta alta y taller. */
    private static final int X0 = 3, X1 = 33, Z0 = 27, Z1 = 44, ZU = 34, F = 5, TX0 = 45, TX1 = 68, TZ0 = 41, TZ1 = 54, TH = 7;

    private final Vox v;
    private final Rand r;
    private final long s;
    private final Arch a;
    private final Rooms m;
    private final String c;

    private Truckstop(long seed) {
        v = new Vox(W, G + H, D, G); r = new Rand(seed); s = r.next(); a = new Arch(v, r.fork(1)); m = a.rooms;
        c = r.pick("red", "blue", "orange", "green");
        a.style(new Arch.Pal("white_concrete*6,light_gray_concrete", c + "_concrete", "glass_pane", "polished_diorite*4,polished_andesite", "white_concrete", "smooth_stone_slab"), Arch.F_CONCRETE[0]);
    }

    public static Vox make(long seed, Theme th) { return new Truckstop(seed).build(th); }

    private Vox build(Theme th) {
        ground(th);
        canopy(6, 6, 27, 15, 6, false);
        canopy(46, 6, 67, 15, 8, true);
        house();
        workshop();
        yard(th);
        totem();
        vehicles();
        double ruin = FCConfig.RUIN.get();
        if (r.chance(.6 * ruin)) Finish.blast(v, r, r.i(8, 26), G + 6, r.pick(7, 14), r.d(2.5, 4)); // la marquesina, mordida
        if (r.chance(.5 * ruin)) Finish.blast(v, r, X1, G + 8, Z1 - 1, r.d(3, 4.5));
        if (r.chance(.4 * ruin)) { Works.scorch(v, s, 58, G + 1, 11, 6); }
        Finish.settle(v, r, .4);
        Finish.last(v, r, .2 * ruin, th, true, .3, .3 * FCConfig.GREEN.get());
        for (int x = 31; x <= 41; x++) for (int z = 0; z < 24; z++) for (int y = 1; y < 4; y++) if (!v.empty(x, G + y, z) && v.get(x, G + y, z).is(net.minecraft.tags.BlockTags.LEAVES)) v.set(x, G + y, z, B.AIR); // la entrada, sin matas
        return v;
    }

    private void ground(Theme th) {
        B.Mix asphalt = B.mix(LaunchControl.ASPHALT), bare = B.mix("coarse_dirt*3,gravel*2"), pave = B.mix("smooth_stone*6,andesite,stone");
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            double n = Noise.fbm(s, x * .1, z * .1), k = Rand.at(s, x, z);
            boolean gate = x >= 30 && x <= 42, green = x < 2 || x > 69 || z < 4 && !gate || z > 45 && x < 35 || z > 54;
            boolean path = z == Z0 - 1 && x >= X0 - 1 && x <= X1 + 1 || z > 44 && z < 47 && x < 36 || x == X1 + 1 && z > Z0 && z < 46;
            if (path) { v.set(x, G, z, pave.at(s, x, 0, z)); continue; }
            if (green) {
                if (th != Theme.DRY) { v.set(x, G, z, n > .68 ? "coarse_dirt" : "grass_block"); if (k < .12 + n * .2) v.set(x, G + 1, z, k < .03 ? "fern" : "short_grass"); }
                continue;
            }
            boolean car = z >= 20 && z <= 25 && x >= 4 && x <= 32 && x % 4 == 0, truck = z >= 23 && z <= 36 && x >= 46 && x <= 66 && (x - 46) % 5 == 0;
            boolean mid = x == 36 && z < 19 && z % 4 < 2, arrow = z == 18 && x > 43 && x % 6 < 3;
            v.set(x, G, z, (car || truck || mid || arrow) && k < .82 ? B.s(truck ? "yellow_concrete" : "white_concrete") : (n > .74 ? bare : asphalt).at(s, x, 0, z));
        }
        for (int x = 0; x < W; x++) if ((x < 29 || x > 43) && x > 1 && x < 70) v.set(x, G, 4, "smooth_stone"); // bordillo
    }

    /** Marquesina con surtidores. h = alto libre; la de camiones lleva surtidores a los dos lados del pasillo. */
    private void canopy(int x0, int z0, int x1, int z1, int h, boolean trucks) {
        int y = G + h + 1;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            boolean e = x == x0 || x == x1 || z == z0 || z == z1;
            v.set(x, y, z, r.chance(.03) && !e ? "air" : "white_concrete");
            if (e) { v.set(x, y + 1, z, c + "_concrete"); if (x % 2 == 0) v.set(x, y, z, c + "_concrete"); }
            else if ((x - x0) % 5 == 2 && (z == z0 + 2 || z == z1 - 2)) v.set(x, y - 1, z, "createdeco:yellow_iron_lamp[facing=down,lit=" + r.chance(.15) + "]|lantern[hanging=true]");
        }
        int mz = (z0 + z1) / 2, n = 3, step = (x1 - x0) / n;
        for (int k = 0; k < n; k++) {
            int cx = x0 + step / 2 + k * step;
            // isleta a lo largo de z: poste, dos surtidores y papelera
            v.fill(cx, G + 1, mz - 2, cx, G + 1, mz + 3, "smooth_stone_slab");
            for (int z : new int[]{mz - 2, mz + 3}) { v.set(cx, G + 1, z, "yellow_concrete"); }
            v.fill(cx, G + 1, mz, cx, y - 1, mz + 1, "polished_andesite");
            for (int z : new int[]{mz - 1, mz + 2}) {
                if (r.chance(.12)) continue; // arrancado
                v.set(cx, G + 1, z, c + "_concrete"); v.set(cx, G + 2, z, B.f("observer", r.pick(E, WE)));
                if (trucks) v.set(cx, G + 3, z, "smooth_stone_slab");
            }
            a.sign(cx, G + 3, mz - 1 + (trucks ? 4 : 0), trucks ? SO : N, "red", false, "SIN", trucks ? "DIESEL" : "GASOLINA");
        }
    }

    /** Tienda y restaurante abajo, con cocina, aseo y oficina detrás; arriba, cuatro habitaciones que dan a una terraza. */
    private void house() {
        int up = G + F, top = G + 2 * F, y = G + 1;
        a.slab(X0, Z0, X1, Z1, G);
        a.air(X0 + 1, y, Z0 + 1, X1 - 1, up - 1, Z1 - 1);
        Urban.ground(a, X0, Z0, X1, Z1, G, F);
        a.slab(X0, Z0, X1, Z1, up);
        a.slab(X0, ZU, X1, Z1, up);
        a.air(X0 + 1, up + 1, ZU + 1, X1 - 1, top - 1, Z1 - 1);
        a.facade(X0, ZU, X1, Z1, up, F);
        a.slab(X0, ZU, X1, Z1, top);
        // tabiques de abajo
        v.fill(X0 + 1, y, 37, X1 - 1, up - 1, 37, a.inner, s); v.fill(21, y, Z0 + 1, 21, up - 1, Z1 - 1, a.inner, s);
        for (int x : new int[]{10, 17, 20}) v.fill(x, y, 38, x, up - 1, Z1 - 1, a.inner, s);
        a.air(21, y, 30, 21, y + 2, 32); for (int z = 30; z < 33; z++) m.keepOpen(21, z);
        a.air(18, y, 37, 19, y + 2, 37); m.keepOpen(18, 37); m.keepOpen(19, 37);
        a.innerDoor(7, y, 37, N); a.innerDoor(14, y, 37, N); a.innerDoor(25, y, 37, N);
        v.door(30, y, Z1, "createdeco:industrial_iron_door|spruce_door", SO, r.chance(.5), false); m.keepOpen(30, Z1);
        a.stairs(18, 38, G, F);
        m.furnish("shop_food", 4, Z0 + 1, 20, 36, y, F - 1);
        m.furnish("diner", 22, Z0 + 1, X1 - 1, 36, y, F - 1);
        m.furnish("office", 4, 38, 9, Z1 - 1, y, F - 1); m.furnish("bath", 11, 38, 16, Z1 - 1, y, F - 1); m.furnish("kitchen", 22, 38, X1 - 1, Z1 - 1, y, F - 1);
        v.fill(18, y, Z0 + 1, 19, y + 1, Z0 + 2, B.AIR);
        free("truckstop", 5, y, 35); free("truckstop", 15, y, 29); free("truckstop", 31, y, 35); free("food", 31, y, 42);
        m.spawner(9, y, 36, Mobs.Kind.WALKERS); m.spawner(27, y, 35, Mobs.Kind.WALKERS);
        // habitaciones
        int q = up + 1;
        v.fill(X0 + 1, q, 37, X1 - 1, top - 1, 37, a.inner, s);
        for (int x : new int[]{10, 17, 20, 26}) v.fill(x, q, 38, x, top - 1, Z1 - 1, a.inner, s);
        a.air(18, q, 37, 19, q + 2, 37);
        int[][] bed = {{4, 9}, {11, 16}, {21, 25}, {27, X1 - 1}};
        for (int[] b : bed) { a.innerDoor((b[0] + b[1]) / 2, q, 37, N); m.wood = r.pick(Rooms.WOODS); m.furnish("bedroom", b[0], 38, b[1], Z1 - 1, q, F - 1); }
        v.door(18, q, ZU, "createdeco:industrial_iron_door|spruce_door", N, r.chance(.6), false);
        v.set(18, q, ZU + 1, B.AIR); v.set(18, q + 1, ZU + 1, B.AIR);
        free("truckstop", X1 - 1, q, 35);
        m.spawner(5, q, 36, Mobs.Kind.WALKERS);
        // terraza con el rótulo grande y sombrillas
        a.parapet(X0, Z0, X1, ZU - 1, q);
        a.parapet(X0, ZU, X1, Z1, top + 1);
        v.fill(4, q, Z0, X1 - 1, q + 6, Z0, "gray_concrete");
        for (int x = 5; x < X1; x += 7) for (int k = 0; k < 4; k++) v.set(x, q + 3 - k, Z0 + 1 + k, k == 0 ? Works.STEEL : "iron_bars");
        Glyphs.put(v, r, 31, q + 1, Z0 - 1, N, "AREA 24", c.equals("orange") ? "orange_concrete" : c + "_concrete", .03);
        for (int x : new int[]{8, 26}) { m.table(x, q, 31); m.chair(x - 1, q, 31, E); m.chair(x + 1, q, 31, WE); }
        free("truckstop", 31, q, 32);
        a.roof(X0 + 1, ZU + 1, X1 - 1, Z1 - 1, top + 1);
        a.sign(17, G + 4, Z0 - 2, N, c, true, "", "AREA 24", "RESTAURANTE", "24 HORAS");
        for (int k = 0; k < 3; k++) { int x = 6 + k * 2; v.set(x, y, Z0 - 1, k == 0 ? B.f("create:item_vault|barrel", E) : B.s(k == 1 ? "red_concrete" : "blue_concrete")); } // hielo y máquinas
        v.set(8, y + 1, Z0 - 1, "red_concrete"); v.set(10, y + 1, Z0 - 1, "blue_concrete");
    }

    /** Deja un barril en el hueco libre más próximo, sin estorbar. */
    private void free(String table, int x, int y, int z) {
        for (int k = 0; k < 3; k++) for (int dx = -k; dx <= k; dx++) for (int dz = -k; dz <= k; dz++) if (v.empty(x + dx, y, z + dz) && v.solid(x + dx, y - 1, z + dz)) { m.loot(x + dx, y, z + dz, table); return; }
    }

    /** Taller de camiones: dos puertas altas, foso, un coche en el elevador y cuarto de repuestos. */
    private void workshop() {
        B.Mix wall = B.mix("light_gray_concrete*5,andesite,createdeco:industrial_iron_sheet_metal|light_gray_concrete");
        int y = G + 1, top = G + TH + 1;
        v.fill(TX0, G, TZ0, TX1, G, TZ1, B.mix("smooth_stone*4,stone,polished_andesite"), s);
        v.walls(TX0, y, TZ0, TX1, top, TZ1, wall, s);
        a.air(TX0 + 1, y, TZ0 + 1, TX1 - 1, top - 1, TZ1 - 1);
        for (int x = TX0; x <= TX1; x++) for (int z = TZ0; z <= TZ1; z++) v.set(x, top, z, (x - TX0) % 6 == 3 && z > TZ0 + 2 && z < TZ1 - 2 ? r.chance(.6) ? "glass" : "air" : "gray_concrete");
        for (int x = TX0; x <= TX1; x++) for (int z : new int[]{TZ0, TZ1}) v.set(x, top - 1, z, c + "_concrete");
        for (int b = 0; b < 2; b++) { // puertas
            int x = TX0 + 2 + b * 8;
            v.fill(x, y, TZ0, x + 5, y + 4, TZ0, B.AIR);
            int shut = r.i(0, 2); if (shut > 0) v.fill(x, y + 5 - shut, TZ0, x + 5, y + 4, TZ0, Works.STEEL);
            v.fill(x - 1, G, TZ0 - 1, x - 1, G + 1, TZ0 - 1, "yellow_concrete");
        }
        v.fill(62, y, TZ0 + 1, 62, top - 1, TZ1 - 1, wall, s);
        a.innerDoor(62, y, 50, WE); a.innerDoor(62, y, 45, WE);
        v.fill(63, y, 48, TX1 - 1, top - 1, 48, wall, s);
        m.furnish("storage", 63, 49, TX1 - 1, TZ1 - 1, y, 6); m.furnish("office", 63, TZ0 + 1, TX1 - 1, 47, y, 6);
        for (int z = TZ0 + 3; z < TZ1 - 2; z++) if (z % 4 != 0) { v.set(TX1, y + 2, z, "glass_pane"); v.set(TX0, y + 3, z, "glass_pane"); v.set(TX0, y + 4, z, "glass_pane"); }
        // elevador con un coche en alto
        for (int x : new int[]{47, 51}) for (int z : new int[]{46, 49}) v.fill(x, y, z, x, y + 3, z, "yellow_terracotta");
        for (int z : new int[]{46, 49}) v.fill(47, y + 2, z, 51, y + 2, z, Works.STEEL);
        Wrecks.parkAt(v, r, Wrecks.car(r, 0), 48, y + 2, 45, N);
        // banco de trabajo y herramientas al fondo
        for (int x = 46; x < 62; x++) if (v.empty(x, y, TZ1 - 1) && x % 5 != 0) {
            int k = r.i(7);
            if (k == 0) m.loot(x, y, TZ1 - 1, "truckstop"); else v.set(x, y, TZ1 - 1, new String[]{"", "smithing_table", "create:andesite_casing|iron_block", "anvil", "crafting_table", "spruce_slab[type=top]", "spruce_slab[type=top]"}[k]);
        }
        free("truckstop", 60, y, 52); free("garage", 47, y, 52); free("workshop", 65, y, 45);
        for (int k = 0; k < 4; k++) tyres(r.i(54, 61), TZ0 + 2 + k * 3, r.i(1, 3));
        Works.lamp(v, 60, y, 43, 0, r.chance(.4));
        m.spawner(56, y, 51, Mobs.Kind.SPECIAL);
        a.sign(53, G + TH - 1, TZ0 - 1, N, "yellow", true, "TALLER", "CAMIONES", "NEUMATICOS");
        for (int k = 0; k < 5; k++) tyres(TX0 - 2 - k % 2, 44 + k * 2, r.i(1, 4));
    }

    private void tyres(int x, int z, int n) { for (int k = 1; k <= n; k++) if (v.empty(x, G + k, z)) v.set(x, G + k, z, k % 2 == 0 ? "black_wool" : "black_concrete"); }

    /** Merendero detrás, contenedores de basura, farolas y arbolado. */
    private void yard(Theme th) {
        int y = G + 1;
        for (int k = 0; k < 3; k++) { // mesas de merendero
            int x = 7 + k * 9, z = 50;
            if (r.chance(.15)) continue;
            v.fill(x, y, z, x + 2, y, z, "spruce_slab[type=top]"); v.set(x + 1, y, z, "spruce_fence");
            v.fill(x, y, z - 1, x + 2, y, z - 1, "spruce_stairs[facing=south]"); v.fill(x, y, z + 1, x + 2, y, z + 1, "spruce_stairs[facing=north]");
            v.set(x + 1, y + 1, z, r.chance(.5) ? "lantern" : "white_carpet");
        }
        m.loot(4, y, 53, "truckstop"); m.loot(24, y, 48, "trash");
        for (int[] t : new int[][]{{3, 48}, {12, 53}, {22, 53}, {31, 50}, {0, 20}, {70, 20}, {70, 38}, {24, 2}, {8, 2}, {67, 2}}) if (r.chance(.75)) Homes.tree(v, r.fork(t[0] * 91 + t[1]), t[0], y, t[1], th);
        for (int k = 0; k < 2; k++) { int x = 37 + k * 3; v.fill(x, y, 52, x + 1, y + 1, 53, k == 0 ? "green_concrete" : "blue_concrete"); v.fill(x, y + 2, 52, x + 1, y + 2, 53, r.chance(.5) ? "polished_deepslate_slab" : "air"); }
        for (int[] p : new int[][]{{29, 17}, {43, 20}, {43, 38}, {35, 40}, {69, 22}}) { v.fill(p[0], y, p[1], p[0], y + 7, p[1], "polished_deepslate_wall"); v.set(p[0], y + 8, p[1], "polished_deepslate"); for (Direction d : new Direction[]{E, WE}) if (v.in(p[0] + d.getStepX(), y + 8, p[1])) v.set(p[0] + d.getStepX(), y + 8, p[1], "createdeco:yellow_iron_lamp[facing=" + d.getName() + ",lit=" + r.chance(.3) + "]|glowstone"); }
        // bombonas y aire junto a la tienda
        v.walls(1, y, 38, 1, y + 1, 42, B.mix("iron_bars"), s);
        for (int z = 38; z < 43; z++) if (r.chance(.6)) v.set(2, y, z, "orange_concrete");
    }

    /** Tótem de precios, visible desde lejos por los dos lados. */
    private void totem() {
        int x0 = 45, x1 = 61, z = 2, y = G + 9;
        for (int x : new int[]{x0 + 4, x1 - 4}) v.fill(x, G, z, x + (x == x0 + 4 ? 1 : -1), y, z, "gray_concrete");
        v.fill(x0, y, z, x1, y + 20, z, "white_concrete");
        v.fill(x0, y + 14, z, x1, y + 20, z, c + "_concrete");
        v.fill(x0, y + 7, z, x1, y + 7, z, "gray_concrete"); v.fill(x0, y, z, x1, y, z, "gray_concrete");
        String[] p = {r.pick("1-79", "2-19", "3-46"), r.pick("1-62", "2-03", "3-29")};
        for (Direction f : new Direction[]{N, SO}) {
            int x = f == N ? x1 - 1 : x0 + 1, q = z + f.getStepZ();
            Glyphs.put(v, r, x, y + 15, q, f, "AREA", "white_concrete", .03);
            Glyphs.put(v, r, x, y + 8, q, f, p[0], "red_concrete", .08); Glyphs.put(v, r, x, y + 1, q, f, p[1], "black_concrete", .08);
        }
    }

    private void vehicles() {
        for (int k = 0; k < 7; k++) if (r.chance(.62)) Wrecks.park(v, r, Wrecks.anyCar(r), 5 + k * 4, 20, r.pick(N, SO));
        for (int k = 0; k < 4; k++) if (r.chance(.85)) Wrecks.park(v, r, Wrecks.truck(r, r.chance(.3) ? 1 : 0), 47 + k * 5 + (k > 0 ? 1 : 0), 24, r.pick(N, SO));
        if (r.chance(.8)) Wrecks.park(v, r, Wrecks.truck(r, 1), 58, 16, r.pick(E, WE));
        if (r.chance(.8)) Wrecks.park(v, r, Wrecks.bus(r), 37, 28, r.pick(N, SO));
        Wrecks.park(v, r, Wrecks.anyCar(r), 11, 8, r.pick(N, SO));
        if (r.chance(.6)) Wrecks.park(v, r, Wrecks.anyCar(r), 18, 8, r.pick(N, SO));
        Wrecks.park(v, r, Wrecks.car(r, 4), 32, 15, E);
        Wrecks.park(v, r, Wrecks.truck(r, 0), 54, 42, r.pick(N, SO)); // en el foso del taller
        m.spawner(42, G + 1, 24, Mobs.Kind.WALKERS);
    }
}
