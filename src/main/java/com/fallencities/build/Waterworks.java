package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/**
 * Depuradora: dos decantadores circulares con su puente giratorio, balsas de aireación, dos digestores en huevo unidos por una pasarela, gasómetro, eras de secado,
 * sala de bombas, laboratorio de dos plantas y transformador. Unas balsas siguen llenas de agua verdosa y otras están secas.
 * Ocupa todo su recinto; la capa G es el suelo, con las balsas excavadas, y se entra por el centro del norte.
 */
public final class Waterworks {
    public static final int W = 96, D = 80, G = 6, H = 32;
    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, WE = Direction.WEST;
    private static final String WALL = "light_gray_concrete*6,smooth_stone*2,andesite", BED = "green_terracotta*4,moss_block*3,green_concrete*2,lime_terracotta", SLUDGE = "mud*4,packed_mud*3,brown_terracotta*2,coarse_dirt*2", PIPE = "waxed_weathered_copper*4,waxed_exposed_copper*2,waxed_oxidized_copper";
    /** Decantadores, balsas y digestores. */
    private static final int CX = 17, RAD = 11, AX0 = 57, AX1 = 91, AZ0 = 24, EY = 18, EZ = 60;

    private final Vox v;
    private final Rand r;
    private final long s;
    private final Arch a;
    private final Rooms m;

    private Waterworks(long seed) {
        v = new Vox(W, G + H, D, G); r = new Rand(seed); s = r.next(); a = new Arch(v, r.fork(1)); m = a.rooms;
        a.style(r.pick(Arch.BRICK[0], Arch.BRICK[1], Arch.CONCRETE[1]), Arch.F_CONCRETE[0]);
    }

    public static Vox make(long seed, Theme th) { return new Waterworks(seed).build(th); }

    private Vox build(Theme th) {
        ground(th);
        boolean first = r.chance(.5);
        clarifier(CX, 35, first, r.pick(N, E, SO));
        clarifier(CX, 63, !first, r.pick(N, E));
        basins(r.i(3));
        lab();
        pumps();
        eggs();
        gasholder(36, 66);
        beds();
        pipes();
        substation();
        yard(th);
        double ruin = FCConfig.RUIN.get();
        if (r.chance(.6 * ruin)) Finish.blast(v, r, 7, G + 9, 14, r.d(3, 4.5));
        if (r.chance(.5 * ruin)) Finish.blast(v, r, 86, G + 7, 13, r.d(3, 4));
        Finish.settle(v, r, .3);
        Finish.last(v, r, .15 * ruin, th, true, .3, .3 * FCConfig.GREEN.get());
        for (int x = 43; x <= 53; x++) for (int z = 0; z < 22; z++) for (int y = 1; y < 4; y++) if (!v.empty(x, G + y, z) && v.get(x, G + y, z).is(net.minecraft.tags.BlockTags.LEAVES)) v.set(x, G + y, z, B.AIR);
        return v;
    }

    private void ground(Theme th) {
        B.Mix asphalt = B.mix(LaunchControl.ASPHALT), bare = B.mix("coarse_dirt*3,gravel*2"), pave = B.mix("smooth_stone*6,andesite,stone");
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            double n = Noise.fbm(s, x * .1, z * .1), k = Rand.at(s, x, z);
            boolean road = x >= 42 && x <= 54 && z <= 21 || z >= 17 && z <= 21 && x >= 3 && x <= 92 || x >= 44 && x <= 51 && z > 21 && z <= 75 || z >= 70 && z <= 75 && x > 43 && x < 75;
            boolean walk = z >= 48 && z <= 50 && x > 3 && x < 44 || x >= 29 && x <= 30 && z > 21 && z < 74 || z >= 47 && z <= 49 && x > 51 && x < 92 || x >= 53 && x <= 55 && z > 21 && z < 70 || z == 16 && (x > 3 && x < 40 || x > 56 && x < 92);
            if (road) v.set(x, G, z, x == 48 && z < 70 && z % 5 < 2 && k < .8 ? B.s("white_concrete") : (n > .74 ? bare : asphalt).at(s, x, 0, z));
            else if (walk) v.set(x, G, z, (n > .76 ? bare : pave).at(s, x, 0, z));
            else if (th != Theme.DRY) { v.set(x, G, z, n > .68 ? "coarse_dirt" : "grass_block"); if (k < .12 + n * .22) v.set(x, G + 1, z, k < .02 ? "oxeye_daisy" : k < .06 ? "fern" : "short_grass"); }
        }
        for (int x = 1; x < W - 1; x++) for (int z = 1; z < D - 1; z++) { // valla
            if (x > 1 && x < W - 2 && z > 1 && z < D - 2 || z == 1 && x >= 42 && x <= 54) continue;
            boolean post = (x + z) % 5 == 0 || z == 1 && (x == 41 || x == 55);
            if (!post && r.chance(.05)) continue;
            v.fill(x, G + 1, z, x, G + 3, z, post ? "polished_deepslate_wall" : LaunchControl.FENCE);
        }
    }

    /* ---------- balsas ---------- */

    /** Agua con algas: el fondo verde y poca profundidad le dan el color. */
    private void pool(int x, int z, int bed) {
        v.set(x, bed, z, B.mix(BED).at(s, x, bed, z));
        for (int y = bed + 1; y < G; y++) v.set(x, y, z, "water");
        v.set(x, G, z, B.AIR);
        double k = Rand.at(s ^ 5, x, z), n = Noise.n2(s ^ 9, x * .2, z * .2);
        if (n > .62 && k < .55) { if (k < .4) v.set(x, G, z, "lily_pad"); } else if (k < .1 && bed < G - 2) v.set(x, bed + 1, z, "seagrass");
    }

    private void dry(int x, int z, int bed) {
        double k = Rand.at(s ^ 6, x, z);
        v.set(x, bed, z, B.mix(SLUDGE).at(s, x, bed, z));
        for (int y = bed + 1; y <= G + 1; y++) v.set(x, y, z, B.AIR);
        if (k < .05) v.set(x, bed + 1, z, k < .02 ? "dead_bush" : "brown_carpet");
    }

    /** Decantador: canal perimetral con su vertedero, columna central y puente que llega del centro al borde hacia d. */
    private void clarifier(int cx, int cz, boolean wet, Direction d) {
        B.Mix wall = B.mix(WALL);
        for (int i = -RAD - 1; i <= RAD + 1; i++) for (int j = -RAD - 1; j <= RAD + 1; j++) {
            double l = Math.hypot(i, j); int x = cx + i, z = cz + j;
            if (l > RAD + .5) continue;
            v.set(x, G + 1, z, B.AIR);
            for (int y = 1; y <= G; y++) v.set(x, y, z, "stone");
            if (l > RAD - .5) { for (int y = G - 3; y <= G + 1; y++) v.set(x, y, z, wall.at(s, x, y, z)); continue; }
            if (l > RAD - 1.6) { if (wet) pool(x, z, G - 2); else dry(x, z, G - 2); continue; }
            if (l > RAD - 2.6) { for (int y = 1; y < G; y++) v.set(x, y, z, wall.at(s, x, y, z)); v.set(x, G, z, "smooth_stone"); continue; }
            int bed = l < 4 ? 1 : 2;
            if (wet) pool(x, z, bed); else dry(x, z, bed);
        }
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) if (i == 0 || j == 0) v.fill(cx + i, 1, cz + j, cx + i, G, cz + j, wall, s);
        Direction o = d.getClockWise();
        // rasquetas: cuelgan del puente hasta el fondo
        for (int k = 2; k <= RAD - 3; k++) { int x = cx + d.getStepX() * k, z = cz + d.getStepZ() * k; v.set(x, G, z, Works.HULL); if (k % 3 == 0) v.fill(x, k < 4 ? 2 : 3, z, x, G - 1, z, "polished_deepslate_wall"); if (!wet) v.set(x, k < 4 ? 2 : 3, z, "iron_bars"); }
        for (int k = -1; k <= RAD; k++) for (int q = -1; q <= 1; q++) v.set(cx + d.getStepX() * k + o.getStepX() * q, G + 1, cz + d.getStepZ() * k + o.getStepZ() * q, k < 2 ? Works.STEEL : Works.GRATE);
        for (int k = 0; k <= RAD - 1; k++) for (int q : new int[]{-1, 1}) v.set(cx + d.getStepX() * k + o.getStepX() * q, G + 2, cz + d.getStepZ() * k + o.getStepZ() * q, B.set(B.s(Works.RAIL), (q < 0 ? o.getOpposite() : o).getName(), "true"));
        v.set(cx, G + 2, cz, "create:andesite_casing|iron_block"); v.set(cx, G + 3, cz, B.s("create:cogwheel[axis=y]|smooth_stone_slab"));
        v.set(cx - d.getStepX(), G + 2, cz - d.getStepZ(), B.set(B.s(Works.RAIL), d.getOpposite().getName(), "true"));
        // subida desde fuera, a cada lado del puente y por el lado contrario
        for (int k : new int[]{1, -1}) for (int q = -1; q <= 1; q++) v.set(cx + d.getStepX() * (RAD + 1) * k + o.getStepX() * q, G + 1, cz + d.getStepZ() * (RAD + 1) * k + o.getStepZ() * q, B.f("polished_andesite_stairs", k > 0 ? d.getOpposite() : d));
        for (int k = 1; k < 3; k++) v.set(cx + o.getStepX() * (RAD - k), G, cz + o.getStepZ() * (RAD - k), "smooth_stone"); // plancha del borde al vertedero: también es la salida para quien caiga al agua
        if (!wet) { // bajada al fondo
            int e = RAD - 3; // primera celda por dentro del vertedero
            for (int y = 3; y <= G; y++) v.set(cx + o.getStepX() * e, y, cz + o.getStepZ() * e, B.f("ladder", o.getOpposite()));
            m.loot(cx - o.getStepX() * 5, 3, cz - o.getStepZ() * 5, "waterworks"); m.spawner(cx - d.getStepX() * 5, 3, cz - d.getStepZ() * 5, Mobs.Kind.SEWER);
        }
        if (r.chance(.8)) m.loot(cx + o.getStepX(), G + 2, cz + o.getStepZ(), "waterworks");
    }

    /** Tres canales de aireación con muros por los que se anda, puentes con su turbina y difusores en el fondo del que está seco. */
    private void basins(int dry) {
        B.Mix wall = B.mix(WALL);
        int z1 = AZ0 + 20;
        v.fill(AX0, 1, AZ0, AX1, G + 1, z1, wall, s);
        for (int k = 0; k < 3; k++) {
            int a0 = AZ0 + 1 + k * 7, a1 = a0 + 4;
            for (int x = AX0 + 1; x < AX1; x++) for (int z = a0; z <= a1; z++) for (int y = 3; y <= G + 1; y++) v.set(x, y, z, B.AIR);
        }
        // puentes con el motor de la turbina en medio
        for (int k = 0; k < 3; k++) for (int x : new int[]{AX0 + 8, AX0 + 17, AX0 + 26}) {
            int a0 = AZ0 + 1 + k * 7;
            v.fill(x - 1, G + 1, a0, x + 1, G + 1, a0 + 4, Works.GRATE);
            v.set(x, G + 1, a0 + 2, "create:andesite_casing|iron_block"); v.set(x + 1, G + 2, a0 + 2, B.f("create:encased_fan|iron_block", Direction.UP)); v.set(x + 1, G + 1, a0 + 2, Works.STEEL);
            for (int y = 4; y <= G; y++) v.set(x, y, a0 + 2, "create:shaft[axis=y]|iron_bars");
            for (int q = -1; q <= 1; q++) { v.set(x + q, 4, a0 + 2, "iron_bars"); v.set(x, 4, a0 + 2 + q, "iron_bars"); }
        }
        Works.edge(v, AX0, AZ0, AX1, z1, G + 2);
        for (int k = 0; k < 3; k++) for (int x = AX0 + 1; x < AX1; x++) for (int z = AZ0 + 1 + k * 7; z < AZ0 + 6 + k * 7; z++) {
            if (k == dry) { v.set(x, 2, z, B.mix(SLUDGE).at(s, x, 2, z)); if (z % 2 == 0 && x % 9 != 0 && v.empty(x, 3, z)) v.set(x, 3, z, "create:fluid_pipe[east=true,west=true]|iron_bars"); }
            else { v.set(x, 2, z, B.mix(BED).at(s, x, 2, z)); for (int y = 3; y < G; y++) if (v.empty(x, y, z)) v.set(x, y, z, "water"); double q = Rand.at(s ^ 5, x, z); if (q < .12 && v.empty(x, G, z)) v.set(x, G, z, "lily_pad"); }
        }
        int zd = AZ0 + 1 + dry * 7;
        for (int y = 3; y <= G + 1; y++) v.set(AX0 + 1, y, zd + 1, B.f("ladder", E));
        for (int y = 2; y < 4; y++) v.set(AX0 + 1, G + y, zd + 1, B.AIR);
        v.set(AX0, G + 2, zd + 1, B.AIR);
        m.loot(AX1 - 2, 3, zd + 1, "waterworks"); m.loot(AX0 + 12, 3, zd + 3, "sewer"); m.spawner(AX1 - 6, 3, zd + 3, Mobs.Kind.SEWER);
        for (int k = 0; k < 4; k++) { int z = AZ0 + new int[]{0, 6, 13, 20}[k] ; for (int q = 0; q < 2; q++) { if (z + q > z1) continue; v.set(AX0 - 1, G + 1, z + q, B.f("polished_andesite_stairs", E)); v.set(AX0, G + 2, z + q, B.AIR); } }
        m.loot(AX1 - 1, G + 2, AZ0 + 6, "waterworks");
    }

    /* ---------- digestores ---------- */

    /** Radio del huevo a la altura h de su suelo. */
    private static double egg(int h) { double t = h < 7 ? (h - 7) / 9.5 : (h - 7) / 11.8; return 7.6 * Math.sqrt(Math.max(0, 1 - t * t)); }

    private void eggs() {
        int[] at = {63, 85};
        int broken = r.i(2);
        B.Mix skin = B.mix("light_gray_concrete*6,white_concrete*2,andesite");
        for (int k = 0; k < 2; k++) {
            int cx = at[k];
            for (int i = -9; i <= 9; i++) for (int j = -9; j <= 9; j++) for (int h = 0; h <= EY; h++) {
                double l = Math.hypot(i, j), q = egg(h), up = h == EY ? 0 : egg(h + 1), dn = h == 0 ? 0 : egg(h - 1);
                if (l > q) continue;
                boolean shell = l > q - 1.1 || l > up || h == 0;
                double an = (Math.toDegrees(Math.atan2(j, i)) + 360) % 45;
                boolean rib = Math.min(an, 45 - an) * Math.PI / 180 * l < .55;
                v.set(cx + i, G + h, EZ + j, h == 0 ? B.s("smooth_stone") : !shell ? h < 3 && k != broken ? B.s("packed_mud") : B.AIR : h % 6 == 1 ? B.s("green_concrete") : rib ? B.s("smooth_stone") : skin.at(s, cx + i, h, j));
            }
            for (int i = -8; i <= 8; i++) for (int j = -8; j <= 8; j++) { double l = Math.hypot(i, j); if (l > 6.4 && l < 8.6 && v.get(cx + i, G + 1, EZ + j) != null && v.empty(cx + i, G + 1, EZ + j)) v.set(cx + i, G + 1, EZ + j, "smooth_stone_slab"); }
            // plataforma de la cabeza
            v.fill(cx - 3, G + EY, EZ - 3, cx + 3, G + EY, EZ + 3, Works.GRATE);
            v.fill(cx, G + EY + 1, EZ, cx, G + EY + 2, EZ, "create:fluid_tank|iron_block"); v.set(cx, G + EY + 3, EZ, "lightning_rod");
            v.set(cx + (k == 0 ? -2 : 2), G + EY + 1, EZ + 2, "create:andesite_casing|iron_block");
        }
        // pasarela y torre de escaleras entre los dos
        Works.walkway(v, at[0] + 4, EZ - 1, at[1] - 4, EZ + 1, G + EY, Works.HULL);
        Works.tower(v, 76, 68, G, 6, 3, N, Works.GRATE, Works.HULL);
        v.fill(72, G + EY, EZ + 2, 76, G + EY, 68, Works.GRATE);
        Works.tower(v, 76, 68, G, 6, 3, N, Works.GRATE, Works.HULL);
        Works.edge(v, at[0] - 3, EZ - 3, at[1] + 3, 69, G + EY + 1);
        for (int k = 1; k < 3; k++) Works.edge(v, 71, 60, 77, 69, G + 6 * k + 1);
        for (int k = 0; k < 3; k++) Works.edge(v, 71, 60, 77, 69, G + 6 * k + 4);
        for (int x : new int[]{70, 78}) for (int z : new int[]{EZ - 1, EZ + 1}) v.fill(x, G + 1, z, x, G + EY - 1, z, Works.HULL);
        // el roto tiene un boquete por el que se entra
        int cx = at[broken];
        for (int i = 4; i < 9; i++) for (int h = 1; h < 7; h++) for (int j = -3; j <= 3; j++) if (Math.hypot(j, h - 2) < 3.2 + Rand.at(s, j, h) * .8) v.set(cx + j, G + h, EZ - i, B.AIR);
        for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) if (Math.hypot(i, j) < 4.4 && Rand.at(s, i, j) < .5) v.set(cx + i, G + 1, EZ + j, Rand.at(s, j, i) < .5 ? "brown_carpet" : "mud");
        Finish.rubble(v, r, cx, EZ - 9, 3, 2, B.mix("light_gray_concrete*3,smooth_stone,gravel"));
        for (int i = -1; i <= 1; i++) v.fill(cx + i, G + 1, EZ - 11, cx + i, G + 3, EZ - 4, B.AIR);
        m.loot(cx - 3, G + 1, EZ + 2, "waterworks"); m.loot(cx + 3, G + 1, EZ + 2, "sewer"); m.spawner(cx, G + 1, EZ + 3, Mobs.Kind.SEWER);
        m.loot(at[0] - 1, G + EY + 1, EZ + 2, "waterworks"); m.loot(at[1] + 1, G + EY + 1, EZ - 2, "waterworks");
    }

    /** Gasómetro esférico sobre patas. */
    private void gasholder(int cx, int cz) {
        int cy = G + 8, q = 5; B.Mix skin = B.mix("white_concrete*5,light_gray_concrete*2,waxed_exposed_copper");
        v.fill(cx - 5, G, cz - 5, cx + 5, G, cz + 5, "smooth_stone");
        for (int i = -q; i <= q; i++) for (int j = -q; j <= q; j++) for (int h = -q; h <= q; h++) { double l = Math.sqrt(i * i + j * j + h * h); if (l < q + .4) v.set(cx + i, cy + h, cz + j, l < q - .7 ? B.AIR : h == 0 ? B.s("yellow_concrete") : skin.at(s, i, h, j)); }
        for (int i : new int[]{-3, 3}) for (int j : new int[]{-3, 3}) v.fill(cx + i, G + 1, cz + j, cx + i, cy - 2, cz + j, Works.HULL);
        v.fill(cx, G + 1, cz, cx, cy - q - 1, cz, "create:fluid_pipe[up=true,down=true]|iron_bars");
        for (int y = G + 1; y <= cy; y++) v.set(cx + q + 1, y, cz, B.f("ladder", E)); v.fill(cx + q, G + 1, cz, cx + q, cy, cz, Works.HULL);
        m.loot(cx - 1, G + 1, cz + 3, "industrial");
    }

    /** Eras de secado de fangos. */
    private void beds() {
        for (int k = 0; k < 4; k++) {
            int x0 = 32, x1 = 41, z0 = 24 + k * 6, z1 = z0 + 4;
            v.walls(x0, G, z0, x1, G, z1, B.mix("smooth_stone"), s);
            B.Mix f = B.mix(k % 2 == 0 ? SLUDGE : "packed_mud*3,soul_soil*2,coarse_dirt,podzol");
            for (int x = x0 + 1; x < x1; x++) for (int z = z0 + 1; z < z1; z++) { v.set(x, G, z, f.at(s, x, k, z)); v.set(x, G + 1, z, Rand.at(s ^ 3, x, z) < .08 ? B.s("dead_bush") : B.AIR); if (Noise.n2(s ^ k, x * .5, z * .5) > .75) v.set(x, G + 1, z, "packed_mud"); }
        }
        if (r.chance(.8)) Wrecks.parkAt(v, r, Wrecks.truck(r, 2), 45, G, 32, r.pick(N, SO));
    }

    /* ---------- tuberías ---------- */

    /** Tubo de 2 x 2 en línea recta, con bridas cada seis bloques. */
    private void duct(int x0, int y, int z0, int x1, int z1) {
        boolean along = x1 != x0; int n = along ? x1 - x0 : z1 - z0; B.Mix k = B.mix(PIPE);
        for (int i = 0; i <= n; i++) for (int q = 0; q < 2; q++) for (int h = 0; h < 2; h++) { int x = along ? x0 + i : x0 + q, z = along ? z0 + q : z0 + i; v.set(x, y + h, z, i % 6 == 3 ? B.s("polished_deepslate") : k.at(s, x, h, z)); }
    }

    private void pipes() {
        int y = G + 7;
        duct(26, y, 46, 62, 46); // del decantador a los digestores, por encima del camino
        for (int x : new int[]{30, 42, 53}) { v.fill(x, G + 1, 46, x, y - 1, 47, Works.HULL); }
        duct(26, G + 1, 46, 26, 47); v.fill(26, G + 1, 46, 27, y, 47, B.mix(PIPE), s);
        duct(61, y, 46, 61, 54); v.fill(61, y, 53, 62, y + 1, 55, B.mix(PIPE), s);
        // de la sala de bombas a las balsas, y colector del laboratorio al primer decantador
        duct(70, G + 1, 13, 70, 16); v.fill(70, G + 5, 16, 71, G + 6, 22, B.mix(PIPE), s); v.fill(70, G + 1, 15, 71, G + 6, 16, B.mix(PIPE), s); v.fill(70, G + 1, 22, 71, G + 6, 23, B.mix(PIPE), s);
        duct(82, G + 1, 13, 82, 16); v.fill(82, G + 5, 16, 83, G + 6, 22, B.mix(PIPE), s); v.fill(82, G + 1, 15, 83, G + 6, 16, B.mix(PIPE), s); v.fill(82, G + 1, 22, 83, G + 6, 23, B.mix(PIPE), s);
        for (int[] p : new int[][]{{28, 47}, {69, 16}, {84, 23}}) if (v.empty(p[0], G + 1, p[1])) v.set(p[0], G + 1, p[1], "create:fluid_valve|iron_bars");
    }

    /* ---------- edificios ---------- */

    /** Laboratorio y oficinas, de dos plantas. */
    private void lab() {
        int x0 = 6, x1 = 36, z0 = 4, z1 = 15, h = 5, y = G;
        v.fill(x0 - 1, G, z0 - 1, x1 + 1, G, z1 + 1, "smooth_stone");
        Arch b = new Arch(v, r.fork(8)); b.style(Arch.CONCRETE[1], Arch.F_CONCRETE[1]); b.rooms.color = "white";
        String[][] kind = {{"lab", "lobby", "storage", "lab"}, {"office", "meeting", "server", "office"}};
        int[] wall = {13, 20, 27}, from = {7, 14, 23, 28}, to = {12, 19, 26, 35};
        for (int f = 0; f < 2; f++) {
            int q = y + f * h;
            b.slab(x0, z0, x1, z1, q); b.air(x0 + 1, q + 1, z0 + 1, x1 - 1, q + h - 1, z1 - 1); b.facade(x0, z0, x1, z1, q, h);
        }
        b.slab(x0, z0, x1, z1, y + 2 * h);
        for (int f = 0; f < 2; f++) { // salas al norte, pasillo al sur
            int q = y + f * h;
            v.fill(x0 + 1, q + 1, 12, x1 - 1, q + h - 1, 12, b.inner, s);
            for (int w : wall) v.fill(w, q + 1, z0 + 1, w, q + h - 1, 11, b.inner, s);
        }
        v.fill(22, y + 1, z0 + 1, 22, y + 2 * h - 1, 11, b.inner, s); // caja de la escalera: x 20-21... entre muros
        v.fill(20, y + 1, z0 + 1, 20, y + 2 * h - 1, 11, B.AIR); v.fill(20, y + h, z0 + 1, 21, y + h, 11, b.floor, s); v.fill(19, y + 1, z0 + 1, 19, y + 2 * h - 1, 11, b.inner, s);
        for (int f = 0; f < 2; f++) for (int k = 0; k < 4; k++) {
            int q = y + f * h, a0 = from[k], a1 = k == 1 ? 18 : to[k];
            b.innerDoor((a0 + a1) / 2, q + 1, 12, SO); b.rooms.furnish(kind[f][k], a0, z0 + 1, a1, 11, q + 1, h - 1);
        }
        b.air(20, y + 1, 12, 21, y + 3, 12); b.air(20, y + h + 1, 12, 21, y + h + 3, 12);
        stairs(b, 20, 11, y, h);
        v.door(16, y + 1, z1, "create:framed_glass_door|spruce_door", SO, true, false); v.fill(16, y + 1, 13, 16, y + 2, 14, B.AIR);
        v.door(16, y + 1, z0, "create:framed_glass_door|spruce_door", N, r.chance(.5), false); v.fill(16, y + 1, z0 + 1, 16, y + 2, z0 + 1, B.AIR);
        b.rooms.loot(35, y + 1, 14, "waterworks"); b.rooms.loot(7, y + h + 1, 14, "waterworks"); b.rooms.spawner(30, y + 1, 13, Mobs.Kind.INFECTED_LAB); b.rooms.spawner(9, y + h + 1, 13, Mobs.Kind.WALKERS);
        b.rooms.loot(24, y + 1, 6, "lab");
        b.parapet(x0, z0, x1, z1, y + 2 * h + 1); b.roof(x0 + 1, z0 + 1, x1 - 1, z1 - 1, y + 2 * h + 1);
        b.sign(18, y + 3, z1 + 1, SO, "blue", true, "", "LABORATORIO", "Y OFICINAS");
        for (int k = 0; k < 2; k++) if (r.chance(.8)) Wrecks.parkAt(v, r, Wrecks.anyCar(r), 24 + k * 8, G, 18, r.pick(E, WE));
    }

    /** Escalera de un tramo hacia el norte, de dos de ancho, entre el pasillo de abajo y el de arriba: sube y vuelve por un descansillo. */
    private void stairs(Arch b, int x, int z, int y, int h) {
        v.fill(x, y + 1, z - 5, x + 1, y + h, z, B.AIR);
        v.fill(x, y + h, z, x + 1, y + h, z, b.floor, s);
        String st = "polished_andesite_stairs";
        for (int k = 0; k < 3; k++) { v.set(x, y + 1 + k, z - 1 - k, B.f(st, N)); if (k > 0) v.set(x, y + k, z - 1 - k, "smooth_stone"); }
        v.fill(x, y + 3, z - 4, x + 1, y + 3, z - 4, "smooth_stone");
        for (int k = 0; k < 2; k++) { v.set(x + 1, y + 4 + k, z - 3 + k, B.f(st, SO)); v.set(x + 1, y + 3 + k, z - 3 + k, "smooth_stone"); }
        v.set(x + 1, y + h, z - 1, b.floor.first());
    }

    /** Sala de bombas: cuatro grupos en fila, tuberías bajo el techo y cuarto de mando. */
    private void pumps() {
        int x0 = 60, x1 = 91, z0 = 4, z1 = 14, h = 7, y = G + 1;
        v.fill(x0 - 1, G, z0 - 1, x1 + 1, G, z1 + 1, "smooth_stone");
        a.facade(x0, z0, x1, z1, G, h);
        v.fill(x0, G, z0, x1, G, z1, B.mix("polished_andesite*3,smooth_stone*3,stone"), s);
        a.air(x0 + 1, y, z0 + 1, x1 - 1, G + h - 1, z1 - 1);
        a.slab(x0, z0, x1, z1, G + h); a.parapet(x0, z0, x1, z1, G + h + 1); a.roof(x0 + 1, z0 + 1, x1 - 1, z1 - 1, G + h + 1);
        v.fill(x0, y, 8, x0, y + 3, 11, B.AIR); if (r.chance(.5)) v.fill(x0, y + 2, 8, x0, y + 3, 11, Works.STEEL); // portón
        v.fill(x0 - 4, G, 7, x0 - 1, G, 12, B.mix("smooth_stone*3,andesite"), s);
        v.fill(83, y, z0 + 1, 83, G + h - 1, z1 - 1, a.inner, s); a.innerDoor(83, y, 9, WE);
        m.furnish("server", 84, z0 + 1, x1 - 1, z1 - 1, y, h - 1);
        for (int k = 0; k < 4; k++) {
            int x = 65 + k * 4; boolean gone = r.chance(.2);
            v.fill(x, y, 6, x + 1, y, 10, "smooth_stone");
            if (!gone) { v.fill(x, y + 1, 6, x + 1, y + 2, 7, k % 2 == 0 ? "blue_concrete" : "cyan_terracotta"); v.fill(x, y + 1, 9, x + 1, y + 1, 10, "green_concrete"); v.set(x, y + 1, 8, "create:shaft[axis=z]|iron_bars"); v.set(x + 1, y + 1, 8, B.f("create:cogwheel|iron_bars", N)); }
            v.fill(x, y + (gone ? 1 : 3), 6, x, G + h - 1, 6, "create:fluid_pipe[up=true,down=true]|waxed_copper_block");
        }
        v.fill(64, G + h - 1, 6, 82, G + h - 1, 6, B.mix(PIPE), s);
        m.loot(62, y, 5, "waterworks"); m.loot(81, y, 13, "waterworks"); m.loot(72, y, 13, "workshop"); m.loot(90, y, 13, "waterworks");
        for (int x = 74; x < 80; x++) if (v.empty(x, y, 13)) v.set(x, y, 13, r.pick("spruce_slab[type=top]", "create:andesite_casing|iron_block", "smithing_table", "barrel"));
        m.spawner(63, y, 12, Mobs.Kind.WALKERS); m.spawner(87, y, 9, Mobs.Kind.WALKERS);
        a.sign(x0 - 1, y + 2, 12, WE, "white", true, "SALA DE", "BOMBAS");
    }

    /** Transformador, junto a donde llega la línea. */
    private void substation() {
        int x0 = 77, x1 = 91, z0 = 70, z1 = 76, y = G + 1;
        v.fill(x0, G, z0, x1, G, z1, B.mix("gravel*5,andesite,light_gray_concrete_powder"), s);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if ((x == x0 || x == x1 || z == z0 || z == z1) && !(x == x0 && z > 71 && z < 75) && r.chance(.94)) v.fill(x, y, z, x, y + 1, z, LaunchControl.FENCE);
        v.fill(81, G, 72, 88, G, 74, "smooth_stone");
        v.fill(82, y, 72, 86, y + 3, 74, B.mix("light_gray_concrete*4,andesite"), s);
        for (int x = 82; x <= 86; x += 2) { v.fill(x, y + 1, 71, x, y + 3, 71, "gray_concrete"); v.set(x, y + 4, 73, "brown_terracotta"); v.set(x, y + 5, 73, "terracotta"); v.set(x, y + 6, 73, "lightning_rod"); }
        v.fill(87, y, 73, 87, y + 1, 74, "create:andesite_casing|iron_block");
        for (int x : new int[]{79, 90}) v.fill(x, y, 75, x, y + 8, 75, Works.STEEL);
        v.fill(79, y + 9, 75, 90, y + 9, 75, Works.STEEL);
        for (int x = 82; x <= 87; x += 2) { v.set(x, y + 8, 75, "chain"); v.set(x, y + 7, 75, "terracotta"); }
        m.loot(89, y, 71, "industrial");
    }

    private void yard(Theme th) {
        int y = G + 1;
        for (int[] p : new int[][]{{40, 23}, {56, 23}, {40, 52}, {56, 68}, {40, 15}, {57, 15}}) if (v.empty(p[0], y, p[1])) Works.lamp(v, p[0], y, p[1], 5, r.chance(.3));
        for (int[] t : new int[][]{{3, 23}, {3, 49}, {4, 76}, {31, 76}, {92, 20}, {57, 4}, {39, 5}, {57, 76}}) if (r.chance(.7)) Homes.tree(v, r.fork(t[0] * 97 + t[1]), t[0], y, t[1], th);
        // garita y barrera
        v.walls(37, y, 4, 40, y + 3, 7, B.mix("white_concrete*4,light_gray_concrete"), s); v.fill(38, y, 5, 39, y + 2, 6, B.AIR); v.fill(37, y + 3, 4, 40, y + 3, 7, "blue_concrete");
        v.fill(40, y + 1, 5, 40, y + 2, 6, "glass_pane"); v.door(38, y, 7, "spruce_door", SO, true, false); m.loot(39, y, 5, "waterworks");
        v.set(41, y, 4, "yellow_concrete"); for (int x = 41; x < 47; x++) v.set(x, y + 1, 4, x % 2 == 0 ? "red_concrete" : "white_concrete");
        a.sign(39, y + 2, 3, N, "blue", true, "ESTACION", "DEPURADORA");
        if (r.chance(.8)) Wrecks.parkAt(v, r, Wrecks.truck(r, 1), 62, G, 18, r.pick(E, WE));
        if (r.chance(.6)) Wrecks.parkAt(v, r, Wrecks.anyCar(r), 53, G, 71, r.pick(E, WE));
        m.spawner(47, y, 46, Mobs.Kind.WALKERS); m.loot(43, y, 60, "waterworks");
    }
}
