package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/**
 * Subestaciones: el recinto con pórtico donde acaba una línea junto a la ciudad, en tres variantes, y las que hay sueltas por los
 * polígonos y junto a las carreteras, del tamaño de su solar.
 */
public final class Substation {
    private Substation() {}

    private static final Direction N = Direction.NORTH, W = Direction.WEST;
    private static final Direction.Axis X = Direction.Axis.X, Z = Direction.Axis.Z;
    private static final String BAR = "createdeco:industrial_iron_bars|iron_bars", MESH = "createdeco:industrial_iron_mesh_fence|iron_bars",
            BEAM = "create:metal_girder", PANE = "brown_stained_glass_pane";

    public static final int SW = 25, SD = 18;

    /** Enganche k de la subestación, desde su esquina; la altura, sobre el suelo. Es igual en todas las variantes. */
    public static int[] port(int k) { return new int[]{12 + (k - 1) * 5, 9, 9}; }

    /** Recinto vallado con el pórtico y una caseta de mandos. */
    public static Vox make(Rand r, Theme th) {
        Vox v = new Vox(SW, 14, SD, 1);
        Arch a = new Arch(v, r);
        a.style(Arch.CONCRETE[2], Arch.F_CONCRETE[0]);
        long s = a.seed;
        int kind = (int) (Rand.at(s ^ 0x5E, 1, 2) * 3);
        yard(v, s, th, SW, SD);
        gantry(v, 12, 1, 9, 9);
        for (int k = -1; k <= 1; k++) {
            int u = 12 + 5 * k;
            if (kind == 0 || kind == 2 && k != 0) bay(v, u, 1, 9);
            else if (kind == 1) { // transformadores de Power Grid con sus aisladores
                v.fill(u - 1, 1, 7, u + 1, 1, 11, "smooth_stone");
                Energy.transformer(v, u, 2, 8, Z, 2);
                for (int z = 7; z <= 11; z += 4) { v.set(u, 2, z, "polished_deepslate_wall"); Energy.insulator(v, u, 3, z); }
                drop(v, u, 4, 9, 9);
            }
        }
        if (kind == 2) power(v, 10, 1, 7); // uno grande en el centro
        // fila de seccionadores y, a veces, un transformador de reserva
        for (int x = 4; x <= 12; x += 4) if (kind != 1) breaker(v, x, 1, 14);
        if (kind != 1) Energy.transformer(v, 17, 2, 14, X, 2);
        hut(v, a, r, 16, 2, s);
        a.rooms.loot(22, 2, 15, "industrial", Direction.UP);
        a.sign(15, 3, 3, W, "red", false, "SUBESTACION", "ALTA TENSION", "NO PASAR");
        if (r.chance(.6)) a.rooms.spawner(14, 2, 13, Mobs.Kind.WALKERS);
        Finish.weather(v, r, .6);
        Finish.overgrow(v, r, FCConfig.GREEN.get(), th);
        Finish.connect(v);
        Energy.sweep(v);
        return v;
    }

    /** Subestación suelta de una ciudad o de una carretera: la compacta solo tiene transformadores; la grande, pórticos y caseta. */
    static Vox building(Rand r, int w, int d, Theme th) {
        Vox v = new Vox(w, 16, d, 1);
        Arch a = new Arch(v, r);
        a.style(Arch.CONCRETE[2], Arch.F_CONCRETE[0]);
        long s = a.seed;
        yard(v, s, th, w, d);
        boolean big = w >= 24 && d >= 24;
        int back = big ? d - 9 : d - 4, step = big ? 7 : 6;
        for (int u = 4; u <= w - 5; u += step) {
            int kind = (int) (Rand.at(s ^ 0x5F, u, w) * 3);
            breaker(v, u, 1, 3);
            if (kind == 0 && d >= 20) bay(v, u, 1, big ? 10 : 8);
            else {
                v.fill(u - 1, 1, 6, u + 1, 1, 10, "smooth_stone");
                Energy.transformer(v, u, 2, 7, Z, 1 + (kind & 1));
                for (int z = 6; z <= 10; z += 4) { v.set(u, 2, z, "polished_deepslate_wall"); Energy.insulator(v, u, 3, z); }
            }
            if (big) { breaker(v, u, 1, 15); v.fill(u, 6, 3, u, 6, 15, BEAM + "[axis=z,x=false,z=true]|iron_bars"); for (int y = 2; y <= 5; y++) v.set(u, y, 12, "polished_deepslate_wall"); }
        }
        if (big) {
            for (int x : new int[]{2, w - 3}) for (int y = 2; y <= 10; y++) v.set(x, y, 12, y == 2 ? "smooth_stone" : BEAM + "[axis=y,x=" + (y == 10) + ",z=false,top=true,bottom=true]|iron_bars");
            v.fill(3, 10, 12, w - 4, 10, 12, BEAM + "[axis=x,x=true,z=false]|iron_bars");
            for (int x = 4; x <= w - 5; x += step) { v.set(x, 9, 12, "chain"); v.set(x, 8, 12, PANE); }
            hut(v, a, r, w - 9, back, s);
            power(v, 3, 1, back);
        } else if (d >= 14) {
            v.fill(2, 2, back, 3, 3, back, Energy.CASING);
            Energy.device(v, 2, 3, back - 1, "powergrid:voltage_gauge", N, "observer");
        }
        a.rooms.loot(w - 3, 2, d - 3, big ? "electronics" : "industrial", Direction.UP);
        a.sign(2, 3, 0, N, "red", false, "SUBESTACION", "ALTA TENSION", "NO PASAR");
        v.fill(2, 2, 1, 2, 3, 1, "polished_deepslate");
        if (r.chance(.5)) a.rooms.spawner(w / 2, 2, d / 2, Mobs.Kind.WALKERS);
        return v;
    }

    /** Suelo de grava y valla rota, con la puerta delante. */
    private static void yard(Vox v, long s, Theme th, int w, int d) {
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            boolean rim = x == 0 || z == 0 || x == w - 1 || z == d - 1;
            v.set(x, 1, z, Noise.fbm(s, x * .17, z * .17) > .62 ? B.s(th == Theme.DRY ? "coarse_dirt" : "grass_block") : B.mix("gravel*6,andesite*2,coarse_dirt*2,smooth_stone").at(s, x, 1, z));
            double n = Noise.n2(s ^ 5, (x + z) * .22, x > z ? 1 : 7);
            if (!rim || n > .78 || z == 0 && x > 1 && x < 6) continue;
            for (int y = 2; y <= (n < .6 ? 4 : 3); y++) v.set(x, y, z, (x + z) % 6 == 0 ? "polished_deepslate_wall" : MESH);
        }
    }

    private static void hut(Vox v, Arch a, Rand r, int x, int z, long s) {
        v.walls(x, 1, z, x + 6, 5, z + 4, a.wall, s);
        a.air(x + 1, 2, z + 1, x + 5, 4, z + 3);
        v.fill(x + 1, 1, z + 1, x + 5, 1, z + 3, "smooth_stone");
        v.fill(x, 5, z, x + 6, 5, z + 4, a.trim, s);
        v.door(x, 2, z + 2, "iron_door", W, true, false);
        a.rooms.keepOpen(x, z + 2);
        a.rooms.furnish("server", x + 1, z + 1, x + 5, z + 3, 2, 3);
        // cuadro de mandos, sin corriente
        for (int q = x + 2; q <= x + 4; q++) {
            v.set(q, 2, z + 3, Energy.CASING);
            Energy.device(v, q, 3, z + 3, q == x + 3 ? "powergrid:andesite_encased_crt" : q == x + 2 ? "powergrid:voltage_gauge" : "powergrid:current_gauge", N, "observer");
        }
        if (v.empty(x + 5, 2, z + 3)) a.rooms.loot(x + 5, 2, z + 3, "electronics");
    }

    /** Pórtico con sus cadenas de aisladores, donde acaban los cables. */
    private static void gantry(Vox v, int x, int y, int z, int top) {
        for (int k = -1; k <= 1; k++) {
            int u = x + 5 * k;
            for (int h = k == 0 ? 8 : 6; h <= top; h++) v.set(u, y + h, z, "chain");
            v.set(u, y + top + 1, z, PANE);
        }
        for (int f = -1; f <= 1; f += 2) for (int h = 1; h <= top + 2; h++) v.set(x + 8 * f, y + h, z, h == 1 ? "smooth_stone" : BEAM + "[axis=y,x=" + (h == top + 2) + ",z=false,top=true,bottom=true]|iron_bars");
        for (int i = -7; i <= 7; i++) v.set(x + i, y + top + 2, z, BEAM + "[axis=x,x=true,z=false]|iron_bars");
    }

    /** Cadena desde el pórtico hasta un aparato. */
    private static void drop(Vox v, int x, int from, int z, int to) { for (int y = from; y <= to; y++) if (v.empty(x, y, z)) v.set(x, y, z, "chain"); }

    /** Transformador hecho de bloques, con radiadores y pasatapas. u, z = su centro. */
    private static void bay(Vox v, int u, int y, int z) {
        v.fill(u - 1, y, z - 2, u + 1, y, z + 2, "smooth_stone");
        v.fill(u - 1, y + 1, z - 1, u + 1, y + 2, z + 1, Energy.WINDING);
        v.fill(u, y + 1, z - 1, u, y + 2, z + 1, Energy.CASING);
        v.fill(u - 1, y + 3, z - 1, u + 1, y + 3, z + 1, B.mix(Energy.OLD_COPPER_SLAB), 77 + u);
        for (int j = -2; j <= 2; j += 4) for (int i = -1; i <= 1; i++) for (int h = 1; h <= 2; h++) v.set(u + i, y + h, z + j, BAR);
        v.set(u, y + 3, z, Energy.CASING); v.set(u, y + 4, z, PANE);
        Energy.insulator(v, u, y + 5, z);
    }

    /** Transformador de gran potencia, de 5 x 5. x, z = su esquina. */
    private static void power(Vox v, int x, int y, int z) {
        v.fill(x, y, z, x + 4, y, z + 4, "smooth_stone");
        v.fill(x, y + 1, z + 1, x + 4, y + 3, z + 3, Energy.WINDING);
        for (int q = x; q <= x + 4; q += 2) { v.fill(q, y + 1, z + 1, q, y + 3, z + 3, Energy.CASING); v.fill(q, y + 1, z, q, y + 3, z, BAR); v.fill(q, y + 1, z + 4, q, y + 3, z + 4, BAR); }
        v.fill(x, y + 4, z + 1, x + 4, y + 4, z + 3, B.mix(Energy.OLD_COPPER), 78 + x);
        for (int q = x; q <= x + 4; q += 2) { v.set(q, y + 5, z + 2, PANE); Energy.insulator(v, q, y + 6, z + 2); }
    }

    private static void breaker(Vox v, int x, int y, int z) {
        v.set(x, y + 1, z, "polished_andesite");
        v.set(x, y + 2, z, "quartz_pillar");
        v.set(x, y + 3, z, Energy.WINDING);
        v.set(x, y + 4, z, "lightning_rod");
    }
}
