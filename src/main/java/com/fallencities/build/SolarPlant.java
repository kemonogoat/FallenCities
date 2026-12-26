package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Plano de una central solar: un mar de paneles casi negros en bloques separados por caminos de arena, alguno en diagonal, y dos campos redondos de helióstatos,
 * cada uno alrededor de su torre. El suelo, los paneles y los espejos se dibujan columna a columna; los edificios son piezas. Frente al norte (v = 0).
 */
public final class SolarPlant extends Plant {
    public static final int W = 300, D = 260;
    /** Campos de helióstatos: centro, radio del último anillo y del claro de la torre. */
    private static final int[][] FIELD = {{204, 136, 76, 31}, {62, 178, 50, 17}};
    /** Camino que rodea cada campo. */
    private static final int BELT = 4;
    /** Mesa: ancho con su hueco, y separación entre filas; el panel ocupa cuatro. Cada bloque lleva 5 x 10 mesas y un camino. */
    private static final int TW = 13, PITCH = 5, BLOCK = TW * 5 + 3, BAND = PITCH * 10 + 2, EDGE = 7;
    /** Diagonales: {u0, v0, u1, v1}. */
    private static final int[][] CUT = {{150, 46, 8, 122}, {100, 212, 206, 258}, {292, 92, 246, 6}};
    private static final String ROAD = "sand*22,smooth_sandstone,packed_mud,coarse_dirt", BARE = "coarse_dirt*4,gravel*2,sand*2,rooted_dirt";

    private final long s;
    private final boolean dry;
    private final Theme th;
    /** Claros sin paneles: {u0, v0, u1, v1}. */
    private final List<int[]> clear = new ArrayList<>();

    public SolarPlant(long seed, Theme th) {
        s = seed ^ 0x501A2L; this.th = th; dry = th == Theme.DRY;
        Rand r = new Rand(s);
        room(124, 3, 211, 41); // entrada y edificios de servicio
        room(W - 58, D - 38, W - 4, D - 4);
        add(160, 9, SolarField.CTRL_W, SolarField.CTRL_D, Direction.NORTH, () -> SolarField.control(seed ^ 1, th));
        add(W - 56, D - 34, SolarField.SUB_W, SolarField.SUB_D, Direction.NORTH, () -> SolarField.substation(seed ^ 2, th));
        add(W - 20, D - 21, SolarField.YARD, SolarField.YARD, Direction.NORTH, () -> SolarField.yard(seed ^ 3, th));
        add(FIELD[0][0] - SolarTower.BX, FIELD[0][1] - SolarTower.BZ, SolarTower.BW, SolarTower.BD, Direction.NORTH, () -> SolarTower.make(seed ^ 4, true, th));
        add(FIELD[1][0] - SolarTower.SX, FIELD[1][1] - SolarTower.SZ, SolarTower.SW, SolarTower.SD, Direction.EAST, () -> SolarTower.make(seed ^ 5, false, th));
        for (int k = 0; k < 5; k++) { long q = r.next(); add(160 + k * 10, 32, SolarField.INV_W, SolarField.INV_D, Direction.NORTH, () -> SolarField.cabin(q, true)); }
        for (int j = 1, n = 0; j < 6; j++) for (int k = 0; k < 5; k++) { // casetas de inversores, en un ensanche de los caminos
            int u = r.i(12, W - 24), v = EDGE + 1 + j * BAND - 5; long q = r.next();
            if (n > 9 || v > D - 16 || Math.abs(u - 146) < 22 && v < 90 || !free(u - 2, v - 2, u + 11, v + 7, 4)) continue;
            n++; room(u - 2, v - 1, u + 11, v + 6); add(u, v, SolarField.INV_W, SolarField.INV_D, Direction.NORTH, () -> SolarField.cabin(q, false));
        }
        for (int[] c : new int[][]{{148, 60, 14, 0}, {116, 30, 10, 1}, {126, 30, 14, 1}, {113, 158, 13, 0}, {206, 34, 1, 1}}) { // vehículos
            long q = r.next(); if (r.chance(.25)) continue;
            int len = c[2] < 10 ? 12 : 6;
            add(c[0], c[1], 3, len, r.chance(.5) ? Direction.NORTH : Direction.SOUTH, () -> c[2] < 10 ? Wrecks.truck(new Rand(q), c[2]) : Wrecks.car(new Rand(q), c[2] - 10));
        }
    }

    private void room(int u0, int v0, int u1, int v1) { clear.add(new int[]{u0, v0, u1, v1}); }

    /** ¿Cabe algo ahí sin pisar campos redondos, claros, diagonales ni la vaguada? m = lo que se deja alrededor de los campos. */
    private boolean free(int u0, int v0, int u1, int v1, int m) {
        for (int[] f : FIELD) if (Math.hypot(Math.max(0, Math.max(u0 - f[0], f[0] - u1)), Math.max(0, Math.max(v0 - f[1], f[1] - v1))) < f[2] + BELT + m) return false;
        for (int[] c : clear) if (u0 <= c[2] && u1 >= c[0] && v0 <= c[3] && v1 >= c[1]) return false;
        for (int[] c : CUT) if (line(c, (u0 + u1) / 2., (v0 + v1) / 2.) < 1.6 + Math.hypot(u1 - u0, v1 - v0) / 2) return false;
        return u0 >= EDGE && v0 >= EDGE && u1 < W - EDGE && v1 < D - EDGE && !(u1 > 145 && u0 < 155 && v0 < 80) && gully((u0 + u1) / 2, (v0 + v1) / 2) > 1.4;
    }

    /** Distancia al segmento. */
    private static double line(int[] c, double u, double v) {
        double a = c[2] - c[0], b = c[3] - c[1], t = Math.max(0, Math.min(1, ((u - c[0]) * a + (v - c[1]) * b) / (a * a + b * b)));
        return Math.hypot(u - c[0] - a * t, v - c[1] - b * t);
    }

    /** Vaguada natural que cruza el lado izquierdo, sin allanar para paneles. 0 en su eje, 1 en su orilla. */
    private double gully(int u, int v) { return u > 130 ? 9 : Math.abs(v - 34 - 14 * Math.sin(u / 21. + (s & 7)) - u * .12) / (1.5 + 4 * Noise.n2(s ^ 31, u / 19., 0)); }

    /** Una columna del recinto, sin la valla. Todo lo que pone es igual girado. */
    @Override public void column(int u, int v, Put p) {
        double k = Rand.at(s, u, v), n = Noise.fbm(s ^ 1, u * .045, v * .045), c = Noise.fbm(s ^ 2, u * .21, v * .21);
        if (u < 3 || v < 3 || u >= W - 3 || v >= D - 3) { if (v < 3 && Math.abs(u - 150) <= 4) asphalt(u, v, c, p); else wild(k, n, c, .4, p); return; }
        if (Math.abs(u - 150) <= 4 && v < 42) { asphalt(u, v, c, p); return; }
        for (int i = 0; i < 2; i++) {
            double du = u - FIELD[i][0], dv = v - FIELD[i][1], l = Math.hypot(du, dv);
            if (l < FIELD[i][2] + BELT) { round(i, du, dv, l, k, n, c, u, v, p); return; }
        }
        if (Math.abs(u - 150) <= 3 && v < 84 || v > 134 && v < 141 && u > 96 && u < 130) { sand(u, v, k, c, p); return; }
        for (int[] q : clear) if (u >= q[0] && v >= q[1] && u <= q[2] && v <= q[3]) {
            if (q[2] - q[0] > 40) { if (c > .66) wild(k, n, c, .4, p); else p.set(0, B.mix("gravel*5,andesite*2,coarse_dirt,light_gray_concrete_powder").at(s, u, 0, v)); } else sand(u, v, k, c, p);
            return;
        }
        for (int[] q : CUT) if (line(q, u, v) < 2.4) { sand(u, v, k, c, p); return; }
        int j = Math.floorDiv(v - EDGE - 1, BAND), b = Math.floorMod(v - EDGE - 1, BAND), off = (int) (Rand.at(s ^ 11, j, 0) * BLOCK), a = Math.floorMod(u + off, BLOCK);
        if (b >= PITCH * 10 || a >= TW * 5) { sand(u, v, k, c, p); return; }
        int x = a % TW, z = b % PITCH, u0 = u - x, v0 = v - z, q0 = u - x % 3; // los bordes se recortan de tres en tres placas
        if (!free(q0, v0, q0 + (x > 11 ? 0 : 2), v0 + 3, 0)) { if (gully(u, v) < 1.2) wild(k, n, c, .8, p); else if (c > .62) wild(k, n, c, .5, p); else sand(u, v, k, c, p); return; }
        table(u, v, x, z, Rand.hash(s ^ 13, u0, v0), k, n, c, p);
    }

    private static void asphalt(int u, int v, double c, Put p) {
        boolean torn = c > .7;
        p.set(0, u == 150 && v % 8 < 4 && !torn ? B.s("yellow_concrete") : B.mix(torn ? "gravel*3,coarse_dirt*2,sand*2" : LaunchControl.ASPHALT).at(5, u, 0, v));
    }

    private void sand(int u, int v, double k, double c, Put p) {
        if (!dry && c > .7 && k < .6) { p.set(0, B.s("grass_block")); if (k < .3) p.set(1, B.s("short_grass")); return; }
        p.set(0, B.mix(ROAD).at(s, u, 0, v));
        if (k > .994) p.set(1, B.s("dead_bush"));
    }

    private void wild(double k, double n, double c, double thick, Put p) {
        if (dry || n > .6) { p.set(0, B.mix(dry ? "sand*6,coarse_dirt,sandstone" : BARE).get(new Rand((long) (k * 1e9)))); if (k < .02) p.set(1, B.s("dead_bush")); return; }
        p.set(0, B.s("grass_block"));
        if (c > .78 && k > .6) p.set(1, B.s("oak_leaves[persistent=true]")); else if (k < thick * .5) p.set(1, B.s(k < .02 ? "fern" : "short_grass"));
    }

    /** Una mesa de paneles: dos peldaños de placas oscuras sobre sus pies, más altas hacia atrás. x de 0 a 11 y z de 0 a 3; lo demás es pasillo. */
    private void table(int u, int v, int x, int z, long id, double k, double n, double c, Put p) {
        double state = Rand.at(id, 1, 1), tile = Rand.at(id ^ 2, x / 3, z / 2), drift = Noise.fbm(s ^ 3, u * .035, v * .035);
        boolean lane = x >= TW - 1 || z >= 4;
        boolean sandy = drift > .7 || dry && drift > .58, green = !dry && drift < .36;
        // suelo a la sombra: de tierra oscura, con arena o hierba por zonas
        p.set(0, B.mix(sandy ? "sand*6,coarse_dirt,smooth_sandstone" : green ? "grass_block*5,coarse_dirt,podzol" : "coarse_dirt*5,rooted_dirt,gravel").at(s, u, 0, v));
        if (green && k < (lane ? .5 : .22)) p.set(1, B.s(k < .04 ? "fern" : "short_grass"));
        if (lane) return;
        int h = 1 + z / 2; // capa del bastidor; la placa va encima
        boolean post = x % 5 == 1 && z % 2 == 1;
        if (state > .985) { if (post) p.set(1, B.s("polished_deepslate_wall")); else if (k < .1) p.set(1, B.s("black_carpet")); return; } // desmontada
        if (state > .965) { if (tile > .25) { p.set(1, B.s("deepslate_tile_slab[type=bottom]")); } return; } // vencida en el suelo
        boolean gone = tile < (state > .93 ? .3 : .025);
        if (sandy && z < 2 && drift + c * .25 > (dry ? .76 : .86)) { p.set(1, B.s("sand")); if (k < .6) p.set(2, B.s("smooth_sandstone_slab")); return; } // duna que tapa el pie
        if (post) for (int q = 1; q < h; q++) p.set(q, B.s("polished_deepslate_wall"));
        if (gone) { if (post) p.set(h, B.s("polished_deepslate_wall")); else if (x % 5 == 1) p.set(h, B.s("smooth_stone_slab[type=top]")); if (h > 1 && k < .3) p.set(1, B.s("black_carpet")); if (green && k > .75) { p.set(1, B.s("oak_leaves[persistent=true]")); if (k > .9) p.set(2, B.s("oak_leaves[persistent=true]")); } return; }
        p.set(h, B.s("deepslate_tile_slab[type=top]"));
        p.set(h + 1, B.s(x % 3 == 1 && z % 2 == 0 && tile < .55 ? "blue_carpet" : "black_carpet")); // casi negra, con reflejos azules
    }

    /** Campo redondo: anillos de helióstatos inclinados hacia la torre, dos sendas en círculo, dos caminos hasta el centro y otro alrededor. */
    private void round(int i, double du, double dv, double l, double k, double n, double c, int u, int v, Put p) {
        int[] f = FIELD[i];
        double tilt = i == 0 ? .75 : 2.3, side = Math.abs(-du * Math.sin(tilt) + dv * Math.cos(tilt)), ahead = du * Math.cos(tilt) + dv * Math.sin(tilt);
        if (l < f[3]) { // explanada de la torre
            if (c > .69) wild(k, n, c, .5, p); else p.set(0, B.mix(l > f[3] - 1.5 ? "smooth_stone*4,andesite" : "light_gray_concrete*4,smooth_stone*3,andesite,gravel").at(s, u, 0, v));
            return;
        }
        boolean way = i == 0 ? du < 0 && dv >= 0 && dv <= 4 || ahead > 0 && side < 1.7 : du > 0 && Math.abs(dv) <= 2 || ahead > 0 && side < 1.5;
        double ring = l - f[3] - 1;
        if (l >= f[2] || way || i == 0 && (Math.abs(l - 45.5) < 1.6 || Math.abs(l - 61) < 1.6) || i == 1 && Math.abs(l - 34) < 1.5) { sand(u, v, k, c, p); return; }
        double zone = Noise.fbm(s ^ 4, u * .04, v * .04);
        boolean green = !dry && zone < .45;
        p.set(0, B.mix(green ? "grass_block*5,coarse_dirt" : dry ? "sand*4,coarse_dirt,sandstone" : "coarse_dirt*4,gravel*2,sand,grass_block").at(s, u, 0, v));
        int j = (int) Math.floor(ring / 4), o = (int) Math.floor(ring - j * 4);
        double mid = f[3] + 1 + j * 4 + 1.5;
        int many = (int) Math.round(mid * 2 * Math.PI / 5.4);
        double an = (Math.atan2(dv, du) / (2 * Math.PI) + 1 + (j % 2) * .5 / many) % 1 * many; int m = (int) an;
        double t = (an - m) * 2 * Math.PI * mid / many - 2.2; // a lo largo del anillo, desde el centro del espejo
        if (o > 2 || Math.abs(t) > 2.2 || ring < 0) { if (green && k < .3) p.set(1, B.s("short_grass")); return; }
        long id = Rand.hash(s ^ 17, i * 100 + j, m); double state = Rand.at(id, 1, 1), tone = Rand.at(id, 2, 2), part = Rand.at(id, (int) Math.floor(t / 1.5) + 4, 5);
        String tile = tone < .42 ? "create:polished_cut_diorite_slab|polished_diorite_slab" : tone < .93 ? "createdeco:tiled_blue_brick_slab|polished_diorite_slab" : "smooth_quartz_slab";
        boolean post = o == 1 && Math.abs(t) < .72;
        if (state > .97) { if (post) p.set(1, B.s("polished_deepslate_wall")); return; }
        if (state > .93) { if (part > .3) p.set(1, B.s(tile + "[type=bottom]")); return; } // caído
        if (post) p.set(1, B.s("light_gray_concrete"));
        if (part < .05 && !post) return;
        boolean flat = state > .85; // en reposo, mirando al cielo
        if (!flat && o == 2) p.set(3, B.s(slab(tile, "bottom")));
        else p.set(2, B.s(slab(tile, flat || o == 0 ? "bottom" : "top")));
    }

    private static String slab(String t, String type) { return t.replace("|", "[type=" + type + "]|") + "[type=" + type + "]"; }

    /** La central entera, para mirarla sin mundo. */
    public static Vox make(long seed, Theme th) {
        return new SolarPlant(seed, th).whole(W, D, 1, 105);
    }
}
