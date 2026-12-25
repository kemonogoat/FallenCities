package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Plano del parque de diversiones, de 220 x 180 y con la puerta en v = 0: aparcamiento, puerta, avenida de tiendas hasta la plaza del carrusel, lago con el faro y la
 * montaña rusa verde al oeste, las demás atracciones al este y la montaña rusa grande al fondo. El suelo es igual en todos los parques.
 */
public final class Park {
    public static final int W = 220, D = 180;
    /** Esquinas de lo que gira o puede girar, para quien ponga los rotores: noria y carrusel (ver {@link ParkRides}). */
    public static final int[] WHEEL = {166, 60}, CARO = {99, 85};
    private static final int[] LAKE = {50, 66, 35, 24}, FALLS = {88, 104}, STAND = {118, 104}, SWING = {134, 93}, SMALL = {14, 77}, BIG = {10, 121}, ROCK = {7, 44};
    /** Plazas para vehículos utilizables: u0, v0, u1, v1. */
    public static final int[][] BAYS = {{36, 13, 56, 22}, {150, 13, 170, 22}};
    private static final int GRASS = 0, PATH = 1, BARE = 2, ROAD = 3, WHITE = 4, WATER = 5, SHORE = 6, PLAZA = 7;
    private static final byte[] MAP = map();

    /** Una pieza: esquina en el plano, medidas ya girada, alto de su capa g sobre la cota y hacia dónde mira. */
    public record Item(int u, int v, int w, int d, int y, Direction turn, Supplier<Vox> make) {}

    /** Un bloque a h del suelo en la columna que se dibuja. */
    public interface Put { void set(int h, BlockState b); }

    private Park() {}

    private static void rect(byte[] m, int u0, int v0, int u1, int v1, int t) { for (int v = v0; v <= v1; v++) for (int u = u0; u <= u1; u++) m[v * W + u] = (byte) t; }

    private static byte[] map() {
        byte[] m = new byte[W * D];
        for (int v = 0; v < D; v++) for (int u = 0; u < W; u++) { // lago de orilla irregular
            double a = Math.atan2(v - LAKE[1], u - LAKE[0]), q = Math.hypot((u - LAKE[0]) / (double) LAKE[2], (v - LAKE[1]) / (double) LAKE[3]) + .05 * Math.sin(a * 3 + 1) + .035 * Math.sin(a * 7);
            m[v * W + u] = (byte) (q < 1 ? WATER : q < 1.09 ? SHORE : GRASS);
        }
        rect(m, 12, 6, 98, 28, ROAD); rect(m, 122, 6, 208, 28, ROAD); rect(m, 99, 13, 121, 22, ROAD);
        for (int v = 7; v <= 28; v++) if (v < 13 || v > 22) for (int u = 14; u < 208; u += 5) if (u < 98 || u > 122) m[v * W + u] = WHITE;
        rect(m, 104, 0, 116, 34, PATH); rect(m, 102, 30, 118, 84, PATH); rect(m, 87, 42, 133, 44, PATH); rect(m, 87, 42, 89, 117, PATH); rect(m, 131, 42, 133, 117, PATH);
        rect(m, 5, 117, 214, 121, PATH); rect(m, 3 + 1, 56, 7, 121, PATH); rect(m, 104, 96, 116, 117, PATH);
        rect(m, 131, 48, 182, 51, PATH); rect(m, 166, 55, 214, 58, PATH); rect(m, 131, 76, 167, 78, PATH); rect(m, 124, 94, 133, 98, PATH); rect(m, 162, 106, 214, 109, PATH); rect(m, 186, 79, 189, 121, PATH); rect(m, 164, 52, 167, 117, PATH);
        for (int v = 78; v < 116; v++) for (int u = 92; u < 129; u++) { double d = Math.hypot(u - 110, v - 96); if (d < 16.5) m[v * W + u] = PLAZA; }
        for (Item i : items(0, Theme.LUSH)) if (i.w < 60 && i.y == 0 && !(i.u == ROCK[0] && i.v == ROCK[1])) for (int v = i.v; v < i.v + i.d; v++) for (int u = i.u; u < i.u + i.w; u++) if (m[v * W + u] != PLAZA) m[v * W + u] = BARE;
        return m;
    }

    private static int at(int u, int v) { return u < 0 || v < 0 || u >= W || v >= D ? GRASS : MAP[v * W + u]; }

    private static void put(List<Item> l, int[] at, int w, int d, Direction t, Supplier<Vox> f) { boolean side = t.getAxis() == Direction.Axis.X; l.add(new Item(at[0], at[1], side ? d : w, side ? w : d, 0, t, f)); }

    private static void put(List<Item> l, int u, int v, int w, int d, Direction t, Supplier<Vox> f) { put(l, new int[]{u, v}, w, d, t, f); }

    /** Edificios y atracciones: su sitio no depende de la semilla. */
    private static List<Item> items(long s, Theme th) {
        List<Item> l = new ArrayList<>(); Direction n = Direction.NORTH, e = Direction.EAST, w = Direction.WEST;
        put(l, 88, 31, ParkShops.GATE_W, ParkShops.GATE_D, n, () -> ParkShops.gate(s ^ 1, th));
        for (int k = 0; k < 6; k++) { int q = k; long seed = s ^ (0x100L * (k * 5 + 1 + Math.floorMod(s, 7L)) + k); put(l, k < 3 ? 90 : 119, 45 + k % 3 * 13, ParkShops.SHOP_W, ParkShops.SHOP_D, k < 3 ? e : w, () -> ParkShops.shop(seed, th, (q + (q > 2 ? 1 : 0)) % 3)); }
        put(l, CARO, ParkRides.CARO, ParkRides.CARO, n, () -> ParkRides.carousel(s ^ 2, th));
        put(l, FALLS, ParkRides.DROP, ParkRides.DROP, n, () -> ParkRides.drop(s ^ 3, th, true)); put(l, STAND, ParkRides.DROP, ParkRides.DROP, n, () -> ParkRides.drop(s ^ 4, th, false));
        put(l, SWING, ParkRides.SWING, ParkRides.SWING, n, () -> ParkRides.swing(s ^ 5, th));
        put(l, 134, 30, ParkShops.FOOD_W, ParkShops.FOOD_D, Direction.SOUTH, () -> ParkShops.food(s ^ 6, th));
        put(l, 184, 32, ParkShops.HOUSE_W, ParkShops.HOUSE_D, Direction.SOUTH, () -> ParkShops.house(s ^ 7, th));
        put(l, 134, 52, ParkRides.CARS_W, ParkRides.CARS_D, n, () -> ParkRides.cars(s ^ 8, th));
        put(l, WHEEL, ParkRides.WHEEL_W, ParkRides.WHEEL_D, n, () -> ParkRides.wheel(s ^ 9, th));
        put(l, 134, 79, ParkRides.SHIP_W, ParkRides.SHIP_D, n, () -> ParkRides.ship(s ^ 10, th));
        put(l, 165, 83, ParkRides.CUPS, ParkRides.CUPS, n, () -> ParkRides.cups(s ^ 11, th));
        put(l, 188, 87, ParkShops.STAGE_W, ParkShops.STAGE_D, n, () -> ParkShops.stage(s ^ 12, th));
        put(l, ROCK, ParkShops.ROCK, ParkShops.ROCK, w, () -> ParkShops.lighthouse(s ^ 13, th));
        int[][] stalls = {{97, 82, 2}, {118, 82, 2}, {118, 104, 0}, {92, 95, 1}, {166, 110, 2}, {178, 110, 2}, {200, 110, 2}, {162, 47, 2}, {171, 52, 0}, {66, 112, 0}, {78, 112, 0}};
        for (int k = 0; k < stalls.length; k++) { int q = k; int[] a = stalls[k]; if (k != 2) put(l, a[0], a[1], ParkShops.STALL, ParkShops.STALL, a[2] == 0 ? n : a[2] == 1 ? e : Direction.SOUTH, () -> ParkShops.stall(s ^ 0x55 + q, th)); }
        return l;
    }

    /** Todas las piezas, con las montañas rusas, los coches, los árboles y los banderines, que cambian con la semilla. */
    public static List<Item> plan(long seed, Theme th) {
        Rand r = new Rand(seed ^ 0x9A12C4L); List<Item> l = items(seed, th);
        l.add(new Item(BIG[0], BIG[1], ParkCoaster.BIG_W, ParkCoaster.BIG_D, 0, Direction.NORTH, () -> ParkCoaster.big(seed ^ 20, th)));
        l.add(new Item(SMALL[0], SMALL[1], ParkCoaster.SMALL_W, ParkCoaster.SMALL_D, 0, Direction.NORTH, () -> piles(ParkCoaster.small(seed ^ 21, th))));
        for (int v : new int[]{51, 64, 77}) { long q = r.next(); l.add(new Item(102, v, 17, 1, 0, Direction.NORTH, () -> bunting(q))); }
        for (int u = 15; u < 205; u += 5) for (int v : new int[]{7, 23}) { // aparcamiento: medio lleno
            if (u > 93 && u < 123 || !r.chance(.36)) continue;
            long q = r.next(); l.add(new Item(u, v, 3, 6, 0, r.chance(.5) ? Direction.NORTH : Direction.SOUTH, () -> { Rand k = new Rand(q); return Wrecks.car(k, k.i(3)); }));
        }
        for (int u : new int[]{78, 180}) { long q = r.next(); l.add(new Item(u, 16, 11, 3, 0, Direction.EAST, () -> Wrecks.bus(new Rand(q)))); }
        for (int a = 0; a < 20; a++) for (int b = 0; b < 16; b++) { // árboles donde solo hay césped
            int u = 9 + a * 10 + r.i(8), v = 9 + b * 10 + r.i(8); long q = r.next(); boolean ok = r.chance(.8) && u < W - 9 && v < D - 9 && (v < BIG[1] || v > 172);
            for (int i = -4; i <= 4 && ok; i++) for (int j = -4; j <= 4 && ok; j++) { int t = at(u + i, v + j); ok = Math.max(Math.abs(i), Math.abs(j)) < 2 ? t == GRASS : t != BARE; }
            if (ok && u >= SMALL[0] - 4 && u < SMALL[0] + ParkCoaster.SMALL_W + 4 && v >= SMALL[1] - 4 && v < 121) ok = false;
            if (ok) l.add(new Item(u - 5, v - 5, 11, 11, 0, Direction.NORTH, () -> Homes.streetTree(new Rand(q), th)));
        }
        return l;
    }

    /** Las patas de la montaña rusa verde que caen en el lago siguen hasta el fondo. */
    private static Vox piles(Vox a) {
        Vox v = new Vox(a.sx, a.sy + 3, a.sz, a.g + 3); v.paste(a, 0, 3, 0);
        for (int x = 0; x < a.sx; x++) for (int z = 0; z < a.sz; z++) if (at(SMALL[0] + x, SMALL[1] + z) == WATER) {
            if (a.solid(x, a.g + 1, z)) v.fill(x, 0, z, x, a.g + 3, z, "white_concrete"); else for (int y = 0; y <= a.g + 3; y++) v.set(x, y, z, (BlockState) null);
        }
        return v;
    }

    /** Banderines de lado a lado de la avenida. */
    private static Vox bunting(long seed) {
        Rand r = new Rand(seed); Vox v = new Vox(17, 9, 1, 0); int cut = r.chance(.4) ? r.i(5, 11) : 99; String[] c = {"red", "yellow", "light_blue", "lime", "orange"};
        for (int x = 0; x < 17; x++) { if (x == cut || x == cut + 1) continue; int y = 7 - (int) Math.round(1.6 * Math.sin((x + .5) / 17 * Math.PI)); v.set(x, y, 0, "chain[axis=x]"); if (x % 2 == 1 && !r.chance(.2)) v.set(x, y - 1, 0, c[x / 2 % 5] + "_carpet".replace("carpet", "stained_glass_pane")); }
        return v;
    }

    private static boolean line(int u, int v) {
        if (Math.min(Math.min(u, v), Math.min(W - 1 - u, D - 1 - v)) == 3) return !(v == 3 && u > 102 && u < 118);
        if (u < 3 || u > W - 4 || at(u, v) == BARE) return false;
        return v == 36 || v == 122 && u > 9 && u < 210 && (u < 40 || u > 76); // cierre del aparcamiento y de la montaña rusa
    }

    private static int tall(long s, int u, int v) { double n = Noise.n2(s ^ 91, (u + v) / 7., (u - v) / 7.); boolean edge = v != 36 && v != 122 || u == 3 || u == W - 4; return n > .85 ? 0 : n > .78 ? 1 : edge ? 3 : 1; }

    private static boolean lamp(int u, int v) {
        return (u == 103 || u == 117) && v % 13 == 5 && v > 42 && v < 84 || v == 118 && u % 15 == 9 || v == 14 && u % 24 == 0 && Math.abs(u - 110) > 14 || (u == 132 || u == 88) && v % 16 == 6 && v > 44 || v == 57 && u % 14 == 8 && u > 168;
    }

    /** Suelo de una columna. to = casilla del plano que queda a cada lado según se mira en el mundo. */
    public static void column(Put w, long seed, Theme th, int u, int v, int x, int z, java.util.function.Function<Direction, int[]> to) {
        double n = Noise.fbm(seed, x * .07, z * .07), k = Rand.at(seed, x, z), c = Noise.fbm(seed ^ 5, x * .23, z * .23); boolean dry = th == Theme.DRY; int t = at(u, v);
        if (line(u, v)) {
            int h = tall(seed, u, v); w.set(0, B.mix("light_gray_concrete*3,smooth_stone*2,andesite").at(seed, x, 0, z));
            for (int y = 1; y <= h; y++) { BlockState b = B.s((u + v) % 6 == 0 ? "polished_andesite_wall|andesite_wall" : "iron_bars"); boolean post = (u + v) % 6 == 0; for (Direction d : Direction.Plane.HORIZONTAL) { int[] o = to.apply(d); if (line(o[0], o[1]) && tall(seed, o[0], o[1]) >= y) b = B.set(b, d.getName(), post ? "low" : "true"); } w.set(y, b); }
            return;
        }
        switch (t) {
            case ROAD, WHITE -> { boolean torn = c > .74; w.set(0, t == WHITE && !torn && k < .88 ? B.s("white_concrete") : B.mix(torn ? "gravel*3,coarse_dirt*2,cobbled_deepslate,gray_concrete_powder" : LaunchControl.ASPHALT).at(seed, x, 0, z)); if (!dry && torn && k < .3) w.set(1, B.s("moss_carpet")); }
            case PATH, BARE, PLAZA -> {
                double d = Math.hypot(u - 110, v - 96);
                w.set(0, c > .77 ? B.mix("coarse_dirt*2,gravel*2,cobblestone").at(seed, x, 0, z) : t == PLAZA && (Math.floorMod((int) Math.floor(Math.atan2(v - 96, u - 110) / Math.PI * 12), 2) == 0) ? B.mix("red_terracotta*4,terracotta").at(seed, x, 0, z) : u % 6 == 0 && v % 6 == 0 && t == PATH ? B.s("yellow_terracotta") : B.mix("smooth_stone*8,polished_andesite*2,andesite,smooth_sandstone*2").at(seed, x, 0, z));
                if (!dry && t != BARE && !(t == PLAZA && d < 12) && c > .7 && k < .3) w.set(1, B.s(k < .06 ? "short_grass" : "moss_carpet"));
            }
            case WATER -> { w.set(-3, B.mix("clay*2,gravel*2,sand,mud").at(seed, x, 0, z)); for (int y = -2; y <= 0; y++) w.set(y, B.s("water")); if (!dry && c > .6 && k < .2) w.set(1, B.s("lily_pad")); }
            case SHORE -> { for (int y = -3; y < 0; y++) w.set(y, B.s("dirt")); w.set(0, B.mix("granite*3,sand*3,gravel*2,terracotta,coarse_dirt").at(seed, x, 0, z)); if (k > .86) { w.set(1, B.mix("granite*3,andesite,terracotta").at(seed, x, 1, z)); } }
            default -> {
                if (n > .69) w.set(0, B.mix("coarse_dirt*3,rooted_dirt,gravel").at(seed, x, 0, z));
                else if (dry) { if (k < .02) { w.set(0, B.s("coarse_dirt")); w.set(1, B.s("dead_bush")); } }
                else { w.set(0, B.s("grass_block")); if (c > .79 && k > .5) w.set(1, B.s(k > .8 ? "azalea_leaves[persistent=true]" : "oak_leaves[persistent=true]")); else if (k < .22 + (c - .5) * .5) w.set(1, B.s(k < .02 ? "dandelion" : k < .05 ? "fern" : k < .06 ? "oxeye_daisy" : "short_grass")); }
            }
        }
        if (lamp(u, v) && t != BARE) { boolean broken = Rand.at(seed ^ 77, u, v) < .15; w.set(0, B.s("smooth_stone")); for (int y = 1; y <= (broken ? 2 : 5); y++) w.set(y, B.s(LaunchControl.POST)); if (!broken) w.set(6, B.s("createdeco:yellow_iron_lamp[facing=up,lit=" + (Rand.at(seed ^ 78, u, v) < .4) + "]|lantern")); }
        else if (t == PATH && (v == 119 && u % 15 == 1 && u > 8 || (u == 103 || u == 117) && v % 13 == 11 && v > 42 && v < 80)) w.set(1, B.f("spruce_stairs", v == 119 ? Direction.SOUTH : u == 103 ? Direction.WEST : Direction.EAST)); // bancos
    }

    /** El parque entero en un volumen, solo para mirarlo suelto. */
    public static Vox make(long seed, Theme th) {
        Vox v = new Vox(W, 100, D, 7);
        for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) { int a = x, b = z; column((h, s) -> v.set(a, 7 + h, b, s), seed, th, x, z, x, z, d -> new int[]{a + d.getStepX(), b + d.getStepZ()}); }
        for (Item i : plan(seed, th)) { Vox o = i.make.get().facing(i.turn); v.paste(o, i.u, 7 + i.y - o.g, i.v); }
        return v;
    }
}
