package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/**
 * Torre de una central termosolar: fuste blanco con escalera de caracol, receptor negro cerca de la cabeza, galería y mirador arriba. La grande lleva al pie su edificio de turbinas
 * de dos plantas, los dos tanques de sal y el aerocondensador; la pequeña, una sala de bombas. Se entra por el oeste. La capa G es el suelo.
 */
public final class SolarTower {
    /** Medidas de la grande y de la pequeña, y dónde cae el eje de la torre. */
    public static final int BW = 53, BD = 45, BX = 24, BZ = 22, SW = 25, SD = 25, SX = 12, SZ = 12;
    private static final int G = 1, FLOOR = 6;
    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, WE = Direction.WEST;
    private static final String SKIN = "white_concrete*14,light_gray_concrete,smooth_quartz", RIB = "light_gray_concrete", BLACK = "black_concrete*7,polished_blackstone,gray_concrete", CORE = "light_gray_concrete", STEP = "polished_andesite_stairs";

    private final Vox v;
    private final Rand r;
    private final long s;
    private final Arch a;
    private final Rooms m;
    private final boolean big;
    /** Eje, medio lado del edificio y altura del mirador. */
    private final int cx, cz, hb, sides, top;

    private SolarTower(long seed, boolean big) {
        this.big = big; sides = big ? 28 : 16; top = G + sides * 3; cx = big ? BX : SX; cz = big ? BZ : SZ; hb = big ? 14 : 10;
        v = new Vox(big ? BW : SW, top + 18, big ? BD : SD, G); r = new Rand(seed); s = r.next(); a = new Arch(v, r.fork(1)); m = a.rooms; m.mess = .5;
        a.style(new Arch.Pal("white_concrete", "light_gray_concrete", "light_blue_stained_glass_pane", "polished_andesite", "white_concrete", "smooth_quartz_slab"), Arch.F_CONCRETE[big ? 0 : 1]); a.broken = .25;
    }

    /** Para mirarla suelta: la semilla par da la grande. */
    public static Vox make(long seed, Theme th) { return make(seed, seed % 2 == 0, th); }

    public static Vox make(long seed, boolean big, Theme th) { return new SolarTower(seed, big).build(th); }

    private Vox build(Theme th) {
        house();
        shaft();
        receiver();
        head();
        doors();
        if (big) { tanks(); cooler(); }
        if (r.chance(.6 * FCConfig.RUIN.get())) Works.scorch(v, s ^ 7, cx + 6, top - 11, cz + r.i(-4, 4), 5);
        loot();
        Finish.settle(v, r, .2);
        Finish.last(v, r, .08 * FCConfig.RUIN.get(), th, true, .15, .15 * FCConfig.GREEN.get());
        return v;
    }

    /** Edificio del pie, alrededor del fuste: dos plantas en la grande y una en la pequeña. */
    private void house() {
        int x0 = cx - hb, x1 = cx + hb, z0 = cz - hb, z1 = cz + hb, n = big ? 2 : 1;
        v.fill(x0 - 1, G, z0 - 1, x1 + 1, G, z1 + 1, "smooth_stone");
        for (int f = 0; f < n; f++) {
            int y = G + f * FLOOR;
            a.slab(x0, z0, x1, z1, y); a.air(x0 + 1, y + 1, z0 + 1, x1 - 1, y + FLOOR - 1, z1 - 1); a.facade(x0, z0, x1, z1, y, FLOOR);
            for (int x = x0 + 5; x < x1; x += 6) for (int z : new int[]{cz - 7, cz + 7}) v.set(x, y + FLOOR - 1, z, "redstone_lamp");
        }
        int roof = G + n * FLOOR;
        a.slab(x0, z0, x1, z1, roof); a.parapet(x0, z0, x1, z1, roof + 1);
        if (big) {
            a.row(x0 + 1, cz + 9, x1 - 1, z1 - 1, cz + 8, G, FLOOR, N, new String[]{"workshop", "storage", "server", "kitchen"});
            a.row(x0 + 1, z0 + 1, x1 - 1, cz - 9, cz - 8, G + FLOOR, FLOOR, SO, new String[]{"office", "meeting", "server", "office"});
            a.row(x0 + 1, cz + 9, x1 - 1, z1 - 1, cz + 8, G + FLOOR, FLOOR, N, new String[]{"office", "lab", "kitchen", "server"});
            turbine(x0 + 3, cz - 11);
        } else {
            for (int k = 0; k < 2; k++) pump(cx - 6 + k * 9, cz + 7);
            m.furnish("workshop", cx + 7, cz - 8, cx + 9, cz + 4, G + 1, FLOOR - 1);
        }
        // entrada, con su marquesina
        v.fill(x0, G + 1, cz - 1, x0, G + 3, cz + 1, B.AIR); v.fill(x0 - 1, G + 1, cz - 2, x0 - 1, G + 3, cz + 2, B.AIR);
        v.fill(x0 - 2, G + 4, cz - 2, x0 - 1, G + 4, cz + 2, "smooth_quartz_slab"); v.fill(x0 + 1, G + 1, cz - 1, cx - 7, G + 3, cz + 1, B.AIR);
        for (int z = cz - 1; z < cz + 2; z++) m.keepOpen(x0, z);
        a.sign(x0 - 1, G + 3, cz + 3, WE, "blue", true, "TORRE", "SOLAR", big ? "1" : "2");
    }

    /** Grupo de turbina y generador sobre su bancada, a lo largo de x. */
    private void turbine(int x, int z) {
        v.fill(x, G + 1, z - 1, x + 21, G + 1, z + 1, "smooth_stone");
        for (int i = 1; i < 20; i++) {
            int q = i < 9 ? 1 + (i > 4 ? 1 : 0) : i < 11 ? 0 : 1; String k = i < 9 ? "light_gray_concrete" : i < 11 ? "create:shaft[axis=x]|iron_bars" : Energy.COPPER;
            for (int j = -q; j <= q; j++) for (int h = 0; h <= q * 2; h++) if (q < 2 || Math.abs(j) + Math.abs(h - 2) < 4) v.set(x + i, G + 2 + h, z + j, i % 4 == 0 && q > 0 ? i > 10 ? Energy.CASING : Works.HULL : k);
        }
        v.set(x + 20, G + 3, z, B.f("create:encased_fan|iron_block", E));
        for (int i = 3; i < 8; i += 3) v.fill(x + i, G + (i > 4 ? 7 : 5), z, x + i, G + FLOOR - 1, z, "waxed_copper_block");
    }

    private void pump(int x, int z) {
        v.fill(x, G + 1, z, x + 3, G + 1, z + 1, "smooth_stone"); v.fill(x, G + 2, z, x + 1, G + 3, z + 1, "blue_concrete"); v.set(x + 2, G + 2, z, "create:shaft[axis=x]|iron_bars"); v.fill(x + 3, G + 2, z, x + 3, G + 2, z + 1, "green_concrete");
        v.fill(x, G + 4, z, x, G + FLOOR - 1, z, "create:fluid_pipe[up=true,down=true]|waxed_copper_block");
    }

    private void shaft() {
        B.Mix skin = B.mix(SKIN);
        for (int i = -7; i <= 7; i++) for (int j = -7; j <= 7; j++) {
            double l = Math.hypot(i, j);
            boolean in = Math.max(Math.abs(i), Math.abs(j)) <= 3;
            for (int y = G; y <= top; y++) {
                if (l > (y < G + 3 ? 7.3 : 6.4)) continue;
                v.set(cx + i, y, cz + j, in ? y == top ? B.s("smooth_stone") : B.AIR : y == G || y == top ? B.s("smooth_stone") : (y - G) % 12 == 11 ? B.s(RIB) : skin.at(s, i, y, j));
            }
        }
        v.fill(cx - 3, G, cz - 3, cx + 3, G, cz + 3, "smooth_stone");
        v.fill(cx - 3, top, cz - 1, cx - 2, top, cz + 3, B.AIR); // hueco del último tramo en el suelo del mirador
        Yard.spiral(v, cx - 3, G, cz - 3, sides, STEP, CORE);
        for (int z = 0; z <= 3; z++) v.set(cx - 1, top + 1, cz + z, B.set(B.s(Works.RAIL), "west", "true"));
        for (int k = 1; k < sides; k++) { // una tronera en cada tramo, y luces en el machón
            Direction d = new Direction[]{N, E, SO, WE}[k % 4]; int y = G + k * 3 + 3;
            for (int q = 4; q < 8; q++) for (int h = 0; h < 2; h++) if (!v.empty(cx + d.getStepX() * q, y + h, cz + d.getStepZ() * q)) v.set(cx + d.getStepX() * q, y + h, cz + d.getStepZ() * q, q == 6 && r.chance(.6) ? B.s("light_gray_stained_glass") : B.AIR);
            if (r.chance(.5)) v.set(cx + d.getStepX(), y, cz + d.getStepZ(), "redstone_lamp");
        }
    }

    /** Vano en el fuste desde el rellano k de la escalera; hacia el este o el oeste según su esquina. */
    private void door(int k) {
        int c = k % 4, y = G + k * 3; boolean east = c == 1 || c == 2; int z = cz + (c > 1 ? 2 : -3);
        v.fill(east ? cx + 4 : cx - 7, y + 1, z, east ? cx + 7 : cx - 4, y + 3, z + 1, B.AIR);
        for (int x = 4; x <= 7; x++) for (int q = 0; q < 2; q++) if (v.empty(cx + (east ? x : -x), y, z + q)) v.set(cx + (east ? x : -x), y, z + q, Works.GRATE);
    }

    private void doors() { door(0); door(2); if (big) door(4); door(sides - 7); }

    /** Receptor: cilindro de tubos negros entre dos escudos blancos, y la galería que lo rodea por debajo. */
    private void receiver() {
        int y0 = top - 17, y1 = top - 5, gal = top - 21; B.Mix black = B.mix(BLACK);
        for (int i = -10; i <= 10; i++) for (int j = -10; j <= 10; j++) {
            double l = Math.hypot(i, j), an = (Math.toDegrees(Math.atan2(j, i)) + 360) % 30, rib = Math.min(an, 30 - an) * Math.PI / 180 * l;
            if (l > 6.4 && l <= 9.4) v.set(cx + i, gal, cz + j, Works.GRATE);
            if (l > 6.4 && l <= 8.4) { v.set(cx + i, y0 - 1, cz + j, "white_concrete"); v.set(cx + i, y1 + 1, cz + j, "white_concrete"); }
            if (l > 6.4 && l <= 7.5) { for (int y = y0; y <= y1; y++) v.set(cx + i, y, cz + j, rib < .5 ? B.s("polished_blackstone") : black.at(s, i, y, j)); }
            if (l > 6.4 && l <= 7.5 && rib < .5) v.set(cx + i, gal - 1, cz + j, Works.HULL); // ménsulas
        }
        for (int k = 0; k < 4; k++) if (r.chance(.6)) { // paneles arrancados: se ven los tubos
            double an = r.d(0, Math.PI * 2); int y = r.i(y0 + 1, y1 - 3), i = (int) Math.round(Math.cos(an) * 7), j = (int) Math.round(Math.sin(an) * 7);
            for (int h = 0; h < 4; h++) for (int p = -1; p < 2; p++) for (int q = -1; q < 2; q++) if (Math.hypot(i + p, j + q) > 6.4 && Rand.at(s, i + p, y + h, j + q) < .7 && !v.empty(cx + i + p, y + h, cz + j + q)) v.set(cx + i + p, y + h, cz + j + q, "waxed_exposed_copper");
        }
        Works.edge(v, cx - 10, cz - 10, cx + 10, cz + 10, gal + 1);
    }

    /** Mirador, cabina con sus ventanas y la grúa de mantenimiento encima. */
    private void head() {
        int y = top;
        for (int i = -9; i <= 9; i++) for (int j = -9; j <= 9; j++) {
            double l = Math.hypot(i, j);
            if (l > 6.4 && l <= 8.6) v.set(cx + i, y, cz + j, l > 7.6 ? "white_concrete" : "smooth_stone");
            if (l > 5.2 && l <= 6.4) for (int h = 1; h < 5; h++) v.set(cx + i, y + h, cz + j, h > 1 && h < 4 && Math.floorMod(i + j, 3) != 0 ? r.chance(.7) ? B.s("light_blue_stained_glass") : B.AIR : B.s("white_concrete"));
            if (l <= 6.8) v.set(cx + i, y + 5, cz + j, l > 5.2 ? "light_gray_concrete" : "smooth_stone");
        }
        for (Direction d : new Direction[]{E, WE}) for (int q = -1; q < 2; q++) for (int h = 1; h < 4; h++) for (int o = 5; o < 7; o++) v.set(cx + d.getStepX() * o, y + h, cz + q, B.AIR);
        Works.edge(v, cx - 9, cz - 9, cx + 9, cz + 9, y + 1);
        for (int k = 4; k < 6; k++) v.set(cx + k - 1, y + 1, cz - 4, k == 4 ? "create:andesite_casing|iron_block" : "observer");
        int b = y + 6; // grúa
        v.fill(cx - 1, b, cz - 1, cx + 1, b, cz + 1, Works.HULL); v.fill(cx, b + 1, cz, cx, b + 7, cz, Works.HULL);
        for (int x = -4; x <= 9; x++) v.set(cx + x, b + 6, cz, x < -2 ? "yellow_concrete" : Works.STEEL);
        v.fill(cx + 9, b + 3, cz, cx + 9, b + 5, cz, "chain"); v.set(cx, b + 8, cz, "lightning_rod");
        for (int[] c : new int[][]{{-4, -4}, {4, -4}, {-4, 4}, {4, 4}}) { v.set(cx + c[0], b, cz + c[1], "red_concrete"); v.set(cx + c[0], b + 1, cz + c[1], "lightning_rod"); }
    }

    /** Tanques de sales fundidas, frío y caliente, unidos al edificio. */
    private void tanks() {
        B.Mix skin = B.mix("white_concrete*8,light_gray_concrete,waxed_exposed_copper");
        for (int k = 0; k < 2; k++) {
            int x = 46, z = k == 0 ? 11 : 33;
            for (int i = -6; i <= 6; i++) for (int j = -6; j <= 6; j++) {
                double l = Math.hypot(i, j);
                if (l <= 6.4) v.set(x + i, G, z + j, "smooth_stone");
                if (l > 5.4) continue;
                for (int h = 1; h <= 9; h++) v.set(x + i, G + h, z + j, l > 4.4 ? h == 4 ? B.s(k == 0 ? "blue_concrete" : "red_concrete") : skin.at(s, i, h, j + k * 50) : h < 3 ? B.s("smooth_quartz") : B.AIR);
                v.set(x + i, G + 10, z + j, l > 4.4 ? "smooth_quartz_slab" : "light_gray_concrete");
            }
            for (int h = 1; h <= 10; h++) v.set(x - 6, G + h, z, B.f("ladder", WE));
            v.fill(40, G + 3, z + 3, 42, G + 3, z + 4, "waxed_copper_block"); v.fill(39, G + 3, z + 3, 39, G + 3, z + 4, "waxed_copper_block");
            m.loot(x, G + 11, z, "solar");
        }
    }

    /** Aerocondensador: cajón sobre patas, con sus ventiladores. */
    private void cooler() {
        for (int x = 12; x <= 36; x += 6) for (int z : new int[]{1, 5}) v.fill(x, G + 1, z, x, G + 5, z, Works.HULL);
        v.fill(12, G + 6, 1, 36, G + 6, 5, Works.STEEL); v.fill(12, G + 7, 1, 36, G + 7, 5, Works.BAR);
        for (int x = 15; x < 36; x += 6) { v.fill(x - 1, G + 6, 2, x + 1, G + 6, 4, "iron_bars"); v.set(x, G + 6, 3, B.f("create:encased_fan|iron_block", Direction.DOWN)); }
        v.fill(24, G + 7, 5, 24, G + 7, 7, "waxed_copper_block");
    }

    private void loot() {
        m.loot(cx + 7, G + 1, cz - 1, "solar"); m.loot(cx - 7, G + 1, cz + 5, "industrial");
        m.spawner(cx + 8, G + 1, cz + 2, Mobs.Kind.WALKERS);
        if (big) { m.loot(cx + 7, G + FLOOR + 1, cz + 5, "solar"); m.spawner(cx - 9, G + FLOOR + 1, cz + 3, Mobs.Kind.WALKERS); }
        m.loot(cx + 3, top + 1, cz + 4, "solar"); m.loot(cx + 4, top + 1, cz + 3, "military"); m.loot(cx - 1, top - 20, cz + 8, "solar"); // premio por subir
    }
}
