package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Plataforma del cohete pesado, de 108x108. La capa G es el suelo del recinto. De abajo arriba: loma de hormigón (+8) con el foso de llamas de oeste a este,
 * plataforma móvil sobre pedestales (salas a +14, cubierta a +20), torre umbilical con nueve plantas y el cohete, y tres pararrayos en las esquinas.
 * Se sube por la rampa del norte (x = 42 a 65), dos escaleras al oeste de la mesa y la torre; el brazo más alto lleva a la cápsula.
 */
public final class LaunchHeavy {
    public static final int W = 108, D = 108, G = 8, H = 124;
    /** Lo alto de la loma, suelo de las salas de la mesa y cubierta. */
    private static final int M = G + 8, B0 = M + 6, T = M + 12;
    /** Loma por arriba, foso, mesa, torre y eje del cohete. */
    private static final int MX0 = 24, MX1 = 83, MZ0 = 32, MZ1 = 78, FZ0 = 46, FZ1 = 64, X0 = 35, X1 = 70, Z0 = 41, Z1 = 69, UX0 = 38, UX1 = 50, UZ0 = 49, UZ1 = 61, CX = 61, CZ = 55;
    private static final int RISE = 8, FLOORS = 9, CREW = T + 56, TANK = T + 32;
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, O = Direction.WEST;
    /** Losas del hormigón: bloque entero y media losa del mismo tono. */
    private static final String[][] SLAB = {{"diorite", "diorite_slab"}, {"stone", "stone_slab"}, {"andesite", "andesite_slab"}, {"cobblestone", "cobblestone_slab"}, {"mossy_cobblestone", "mossy_cobblestone_slab"}};
    private static final String DARK = "gray_concrete*5,polished_deepslate*3,deepslate_tiles", LIGHT = "smooth_stone*9,polished_andesite", IRON = "create:industrial_iron_block|iron_block",
            WHITE = "white_concrete", PIPE = "waxed_weathered_cut_copper*2,waxed_exposed_cut_copper*3,waxed_cut_copper";

    private final Vox v = new Vox(W, G + H, D, G);
    private final Rand r;
    private final long s;
    private final Rooms m;
    private final B.Mix dark = B.mix(DARK), light = B.mix(LIGHT), white = B.mix(WHITE), pipe = B.mix(PIPE);
    /** Suelos que llevan barandilla: x0, z0, x1, z1, primera capa de aire. */
    private final List<int[]> edges = new ArrayList<>();

    public static Vox make(long seed, Theme th) { return new LaunchHeavy(seed).build(); }

    private LaunchHeavy(long seed) { r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); m.mess = .7; }

    private Vox build() {
        ground();
        trench();
        table();
        rocket();
        umbilical();
        int top = 110;
        pylon(94, 14); pylon(94, 94); pylon(13, 94);
        cable(94, 14, 94, 94, G + top - 2); cable(13, 94, 94, 94, G + top - 2);
        around();
        damage();
        Finish.settle(v, r, 0);
        for (int[] q : edges) Works.edge(v, q[0], q[1], q[2], q[3], q[4]);
        plants();
        Finish.connect(v);
        return v;
    }

    /* ---------- piezas ---------- */

    private void edge(int x0, int z0, int x1, int z1, int floor) { edges.add(new int[]{x0, z0, x1, z1, floor + 1}); }

    /** Línea en la que cada bloque toca al anterior por una cara. */
    private void line(int x0, int y0, int z0, int x1, int y1, int z1, B.Mix q) {
        int n = Math.max(Math.abs(x1 - x0), Math.max(Math.abs(y1 - y0), Math.abs(z1 - z0))), a = x0, b = y0, c = z0;
        v.set(a, b, c, q.at(s, a, b, c));
        for (int k = 1; k <= n; k++) {
            int x = (int) Math.round(x0 + (double) (x1 - x0) * k / n), y = (int) Math.round(y0 + (double) (y1 - y0) * k / n), z = (int) Math.round(z0 + (double) (z1 - z0) * k / n);
            if (x != a) v.set(a = x, b, c, q.at(s, a, b, c));
            if (z != c) v.set(a, b, c = z, q.at(s, a, b, c));
            if (y != b) v.set(a, b = y, c, q.at(s, a, b, c));
        }
    }

    /** Disco o, si wall > 0, anillo de ese grosor. */
    private void disk(int cx, int y, int cz, double q, double wall, B.Mix t) {
        int n = (int) Math.ceil(q);
        for (int a = -n; a <= n; a++) for (int b = -n; b <= n; b++) {
            double d = Math.sqrt(a * a + b * b);
            if (d <= q && (wall <= 0 || d > q - wall)) v.set(cx + a, y, cz + b, t.at(s, cx + a, y, cz + b));
        }
    }

    private void lampUnder(int x, int y, int z) { if (v.empty(x, y, z) && !v.empty(x, y + 1, z)) v.set(x, y, z, "createdeco:yellow_industrial_iron_lamp[facing=down,lit=" + r.chance(.45) + "]|lantern[hanging=true]"); }

    private void loot(int x, int y, int z, String t) { for (int k = 0; k < 30; k++) { int a = x + (k == 0 ? 0 : r.i(-2, 2)), c = z + (k == 0 ? 0 : r.i(-2, 2)); if (Works.room(v, a, y + 1, c)) { m.loot(a, y + 1, c, t); return; } } }

    private void mob(int x, int y, int z) { for (int k = 0; k < 30; k++) { int a = x + (k == 0 ? 0 : r.i(-3, 3)), c = z + (k == 0 ? 0 : r.i(-3, 3)); if (Works.room(v, a, y + 1, c)) { m.spawner(a, y + 1, c, Mobs.Kind.WALKERS); return; } } }

    /** Sala amueblada sin nada de granero: las balas de heno pasan a cajas y los andamios de bambú, a estanterías. */
    private void furnish(String type, int x0, int z0, int x1, int z1, int y, int h) {
        m.furnish(type, x0, z0, x1, z1, y, h);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int k = y; k < y + h; k++) {
            String b = v.empty(x, k, z) ? "" : B.key(v.get(x, k, z));
            if (b.equals("hay_block")) v.set(x, k, z, (x + z) % 3 == 0 ? "light_gray_concrete" : IRON); else if (b.equals("scaffolding")) v.set(x, k, z, "bookshelf");
        }
    }

    /* ---------- suelo, loma y foso ---------- */

    /** Altura del terreno sobre G, en medios bloques. */
    private static int rise(int x, int z) {
        double dx = Math.max(0, Math.max(MX0 - x, x - MX1)), dz = Math.max(0, Math.max(MZ0 - z, z - MZ1));
        int hill = 16 - (int) Math.round(Math.sqrt(dx * dx + dz * dz)), ramp = z < MZ0 ? z / 2 - Math.max(0, Math.max(42 - x, x - 65)) : 0;
        return Math.max(0, Math.max(hill, ramp));
    }

    private static boolean ramp(int x, int z) { return x >= 42 && x <= 65 && z < Z0; }

    private static boolean road(int x, int z) { return z >= 4 && z <= 8 && (x > 65 || x < 42 && x > 14) || x >= 15 && x <= 19 && z < 9 || z >= 98 && z <= 102 && x > 20 && x < 88 || x >= 84 && x <= 88 && z > 98; }

    private void ground() {
        BlockState grass = B.s("grass_block"), dirt = B.s("coarse_dirt");
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            int h = rise(x, z), y = G + h / 2;
            double n = Noise.n2(s, x * .11, z * .11) + .35 * Noise.n2(s ^ 9, x * .5, z * .5);
            boolean ramp = ramp(x, z), lawn = !ramp && !road(x, z) && h < 1 + 5 * (n - .3);
            if (h > 0) v.fill(x, G, z, x, y - (lawn ? 1 : 0), z, "stone");
            if (lawn) { v.set(x, y, z, n > 1.05 && Rand.at(s, x, 1, z) < .5 ? dirt : grass); continue; }
            String[] t = SLAB[tone(x, z, ramp)];
            v.set(x, y, z, t[0]);
            if (h % 2 == 1) v.set(x, y + 1, z, t[1]);
        }
    }

    /** Tono del hormigón: casi uniforme, con juntas largas, manchas por zonas y alguna grieta con musgo. */
    private int tone(int x, int z, boolean ramp) {
        if (Math.abs(Noise.n2(s ^ 21, x * .07, z * .07) - .5) < .006) return Noise.n2(s ^ 22, x * .2, z * .2) > .5 ? 4 : 3;
        if (ramp && (x >= 45 && x <= 50 || x >= 57 && x <= 62)) return 2; // rodadas de la oruga
        if (x % 18 == 5 || z % 18 == 14) return 2;
        return Noise.n2(s ^ 33, x * .07, z * .07) > .83 ? 2 : 0;
    }

    private void trench() {
        B.Mix wall = B.mix("polished_diorite*6,smooth_stone*4,diorite"), burnt = B.mix("bricks*3,polished_granite*2,brown_terracotta*2,gray_concrete"), floor = B.mix("smooth_stone*30,polished_andesite*2,andesite");
        for (int x = 0; x < W; x++) {
            for (int z = FZ0; z <= FZ1; z++) { v.fill(x, G + 1, z, x, M + 1, z, B.AIR); v.set(x, G, z, (Math.abs(x - CX) < 22 ? burnt : floor).at(s, x, G, z)); }
            for (int z : new int[]{FZ0 - 1, FZ1 + 1}) {
                int top = G + (rise(x, z) + 1) / 2;
                boolean hot = Math.abs(x - CX) < 14 + 5 * Noise.n2(s, x * .4, z);
                for (int y = G; y <= top; y++) v.set(x, y, z, (hot && y < top ? burnt : wall).at(s, x, y, z));
                v.set(x, top + 1, z, B.AIR);
                if (x % 8 == 3 && top > G + 2) v.fill(x, G + 1, z, x, top - 1, z, "polished_andesite");
            }
        }
        for (int y = G + 1; y <= M; y++) edge(0, FZ0 - 1, W - 1, FZ1 + 1, y);
        // deflector: dos caras inclinadas que se juntan bajo el cohete
        B.Mix plate = B.mix("polished_deepslate*4,gray_concrete*3,polished_basalt,exposed_cut_copper");
        for (int k = 0; k < 7; k++) v.fill(CX - 8 + k, G + 1 + k, FZ0, CX + 8 - k, G + 1 + k, FZ1, plate, s);
        for (int z = FZ0; z <= FZ1; z++) for (int k = 0; k < 7; k++) { v.set(CX - 9 + k, G + 1 + k, z, "polished_deepslate_stairs[facing=east]"); v.set(CX + 9 - k, G + 1 + k, z, "polished_deepslate_stairs[facing=west]"); }
    }

    /* ---------- plataforma móvil ---------- */

    private void table() {
        for (int x : new int[]{37, 46, 56, 66}) for (int z : new int[]{42, 66}) { v.fill(x, M, z, x + 2, B0 - 1, z + 2, light, s); v.fill(x - 1, M + 1, z == 42 ? z - 1 : z, x + 3, M + 1, z == 42 ? z + 2 : z + 3, "polished_andesite"); }
        v.fill(X0, B0, Z0, X1, B0, Z1, dark, s);
        v.walls(X0, B0, Z0, X1, T, Z1, dark, s);
        v.fill(X0, T, Z0, X1, T, Z1, B.mix("gray_concrete*4,polished_deepslate*2,polished_andesite,cobbled_deepslate"), s);
        v.fill(X0 + 1, B0 + 1, Z0 + 1, X1 - 1, T - 1, Z1 - 1, B.AIR);
        // vigas por debajo y costillas por fuera
        for (int x = X0; x <= X1; x += 7) v.fill(x, B0 - 1, Z0, x, B0 - 1, Z1, IRON);
        for (int z : new int[]{Z0, FZ0 - 1, FZ1 + 1, Z1}) v.fill(X0, B0 - 1, z, X1, B0 - 1, z, IRON);
        for (int x = X0; x <= X1; x += 5) for (int z : new int[]{Z0 - 1, Z1 + 1}) v.fill(x, B0, z, x, T, z, "polished_andesite");
        for (int z : new int[]{Z0 - 1, Z1 + 1}) for (int y : new int[]{B0, T}) v.fill(X0, y, z, X1 + 1, y, z, light, s);
        for (int z = Z0; z <= Z1; z += 4) v.fill(X1 + 1, B0, z, X1 + 1, T, z, "polished_andesite");
        for (int y : new int[]{B0, T}) v.fill(X1 + 1, y, Z0 - 1, X1 + 1, y, Z1 + 1, light, s);
        for (int x = X0 + 2; x < X1; x += 5) for (int z : new int[]{Z0, Z1}) v.fill(x, B0 + 3, z, x + 1, B0 + 3, z, r.chance(.7) ? "gray_stained_glass" : "polished_deepslate");
        // hueco de escape bajo el cohete, con sus paredes
        B.Mix hot = B.mix("polished_basalt*2,gray_concrete*3,brown_terracotta");
        v.walls(CX - 5, B0, FZ0 - 1, CX + 5, T, FZ1 + 1, hot, s);
        v.fill(CX - 4, B0 - 1, FZ0, CX + 4, T - 1, FZ1, B.AIR);
        v.fill(CX - 4, T, CZ - 4, CX + 4, T, CZ + 4, B.AIR);
        for (int c : new int[]{CZ - 7, CZ + 7}) v.fill(CX - 1, T, c - 1, CX + 1, T, c + 1, B.AIR);
        for (int x = CX - 6; x <= CX + 6; x++) for (int z = FZ0 - 2; z <= FZ1 + 2; z++) if (Math.abs(x - CX) == 6 || z == FZ0 - 2 || z == FZ1 + 2) v.set(x, T, z, (x + z) % 4 < 2 ? "yellow_concrete" : "black_concrete");
        edge(X0, Z0, X1 + 1, Z1 + 1, T); edge(X0, Z0 - 1, X1 + 1, Z1 + 1, T); edge(X0, Z0 - 1, X1 + 1, Z1 + 1, B0);
        // salas: taller, control y almacén, con un pasillo de servicio alrededor del hueco
        for (int z : new int[]{51, 59}) { v.fill(X0 + 1, B0 + 1, z, CX - 6, T - 1, z, light, s); v.fill(47, B0 + 1, z, 48, B0 + 3, z, B.AIR); m.keepOpen(47, z); m.keepOpen(48, z); }
        for (int z : new int[]{42, 60}) v.fill(CX - 6, B0 + 1, z, CX - 6, T - 1, z + 8, light, s);
        for (int z : new int[]{43, 67}) { v.fill(CX - 6, B0 + 1, z, CX - 6, B0 + 3, z, B.AIR); m.keepOpen(CX - 6, z); }
        for (int z : new int[]{43, 66}) { v.fill(X0, B0 + 1, z, X0, B0 + 3, z + 1, B.AIR); m.keepOpen(X0, z); m.keepOpen(X0, z + 1); }
        furnish("workshop", X0 + 1, 42, CX - 7, 50, B0 + 1, 5);
        furnish("server", X0 + 1, 52, 45, 58, B0 + 1, 5);
        // consolas grises con sus pantallas en las dos paredes de la sala de equipos
        for (int z : new int[]{52, 58}) for (int x = 50; x < CX - 6; x++) {
            v.set(x, B0 + 1, z, "gray_concrete"); v.set(x, B0 + 2, z, x % 2 == 0 ? "lever[face=floor]" : "stone_button[face=floor]");
            v.fill(x, B0 + 2, z == 52 ? 51 : 59, x, B0 + 3, z == 52 ? 51 : 59, r.chance(.2) ? "gray_concrete" : "black_concrete");
        }
        for (int x : new int[]{50, 53}) { m.chair(x, B0 + 1, 53, N); m.chair(x, B0 + 1, 57, S); }
        furnish("storage", X0 + 1, 60, CX - 7, 68, B0 + 1, 5);
        loot(38, B0, 47, "launch"); loot(52, B0, 55, "launch"); loot(40, B0, 64, "launch"); loot(68, B0, 55, "launch"); mob(45, B0, 63); mob(68, B0, 50);
        for (int x : new int[]{40, 47, 52, 68}) for (int z : new int[]{46, 55, 64}) lampUnder(x, T - 1, z);
        // escaleras: de la loma a las salas y a la cubierta
        stairs(X0 - 5, 44, N); stairs(X0 - 1, 66, S);
        // conductos en la cubierta y mástiles de servicio junto a la base del cohete
        for (int z : new int[]{CZ - 4, CZ + 4}) { for (int k = 1; k <= 9; k++) disk(CX + 8, T + k, z, k > 7 ? 1 : 1.5, 0, B.mix(k == 7 ? "gray_concrete" : "light_gray_concrete")); }
        v.fill(X0 + 3, T + 1, Z0 + 1, CX - 8, T + 1, Z0 + 2, pipe, s); v.fill(X0 + 3, T + 1, Z1 - 1, CX - 8, T + 1, Z1 - 1, pipe, s);
        for (int[] q : new int[][]{{CX + 1, Z0 + 1}, {CX - 3, Z1 - 1}}) v.fill(q[0], T + 1, q[1], q[0] + 3, T + 2, q[1], "gray_concrete");
    }

    private void stairs(int x, int z, Direction d) {
        Works.tower(v, x, z, M, 6, 2, d, Works.GRATE, IRON);
        int z0 = d == N ? z - 6 : z, x0 = X0 - 5;
        for (int y : new int[]{M + 3, B0, B0 + 3, T}) edge(x0, z0, x0 + 4, z0 + 6, y);
    }

    /* ---------- cohete ---------- */

    private void rocket() {
        boolean fresh = r.chance(.5);
        B.Mix tank = B.mix(fresh ? "orange_concrete*14,orange_terracotta" : "orange_concrete*4,orange_terracotta"), old = B.mix("orange_terracotta*5,orange_concrete"), rib = B.mix("orange_terracotta*3,terracotta"), iron = B.mix(IRON), grey = B.mix("light_gray_concrete*4,gray_concrete");
        // toberas y sección de motores
        for (int a : new int[]{-2, 2}) for (int b : new int[]{-2, 2}) { disk(CX + a, T + 1, CZ + b, 1.5, 0, B.mix("polished_basalt*2,gray_concrete")); disk(CX + a, T + 2, CZ + b, 1, 0, B.mix("polished_deepslate*3,polished_basalt")); disk(CX + a, T + 3, CZ + b, 1, 0, B.mix("gray_concrete")); }
        disk(CX, T + 4, CZ, 4.5, 0, grey);
        for (int y = T + 5; y <= T + 44; y++) {
            boolean ring = y == TANK - 3 || y == TANK + 6, mid = y > TANK - 3 && y < TANK + 6;
            for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) {
                double d = Math.sqrt(a * a + b * b);
                if (d > 4.5 || d <= 3.45) continue;
                v.set(CX + a, y, CZ + b, (ring || mid && (a + b & 1) == 0 ? rib : Noise.n3(s, a * .22, y * .13, b * .22) > .6 ? old : tank).at(s, a, y, b));
            }
            if (y == T + 5 || (y - T) % 9 == 0) disk(CX, y, CZ, 3.45, 1, iron);
        }
        disk(CX, TANK, CZ, 3.45, 0, iron); disk(CX, TANK + 6, CZ, 3.45, 0, B.mix("orange_terracotta")); // entre los dos depósitos
        v.fill(CX - 4, TANK + 1, CZ, CX - 4, TANK + 2, CZ, B.AIR);
        loot(CX, TANK, CZ, "launch"); v.set(CX + 2, TANK + 1, CZ + 2, "cobweb"); lampUnder(CX, TANK + 5, CZ);
        // conducto de alimentación por fuera
        v.fill(CX + 5, T + 6, CZ, CX + 5, TANK + 8, CZ, white, s); v.set(CX + 5, TANK + 9, CZ, "smooth_quartz_stairs[facing=west]");
        // etapa superior
        disk(CX, T + 45, CZ, 4.5, 0, white); disk(CX, T + 46, CZ, 4.2, 0, white);
        for (int y = T + 47; y <= T + 55; y++) disk(CX, y, CZ, 3.3, y == T + 47 ? 0 : 1, y == T + 50 ? B.mix("gray_concrete") : white);
        // cápsula
        disk(CX, CREW, CZ, 3.3, 0, B.mix("light_gray_concrete"));
        for (int y = CREW + 1; y <= CREW + 4; y++) { disk(CX, y, CZ, 2.4, 0, B.mix("air")); disk(CX, y, CZ, 3.3, 1, white); }
        for (int b : new int[]{-3, 3}) v.set(CX, CREW + 3, CZ + b, "black_stained_glass");
        disk(CX, CREW + 5, CZ, 2.9, 0, white); disk(CX, CREW + 6, CZ, 2.3, 0, white); disk(CX, CREW + 7, CZ, 1.5, 0, white); disk(CX, CREW + 8, CZ, 1, 0, white); disk(CX, CREW + 9, CZ, 1, 0, B.mix("light_gray_concrete"));
        v.fill(CX, CREW + 10, CZ, CX, CREW + 13, CZ, "white_concrete"); v.fill(CX, CREW + 14, CZ, CX, CREW + 15, CZ, "diorite_wall"); v.set(CX, CREW + 16, CZ, "lightning_rod");
        v.fill(CX - 3, CREW + 1, CZ, CX - 3, CREW + 2, CZ, B.AIR);
        for (int b : new int[]{-1, 1}) m.chair(CX + 1, CREW + 1, CZ + b, E);
        m.loot(CX, CREW + 1, CZ - 2, "launch"); m.loot(CX, CREW + 1, CZ + 2, "launch"); m.loot(CX + 2, CREW + 1, CZ, "launch"); v.set(CX, CREW + 4, CZ, "createdeco:yellow_industrial_iron_lamp[facing=down,lit=true]|lantern[hanging=true]");
        // aceleradores
        for (int c : new int[]{CZ - 7, CZ + 7}) {
            disk(CX, T + 1, c, 2.9, 1, B.mix("gray_concrete*2,polished_deepslate")); disk(CX, T + 2, c, 2.9, 1, grey);
            for (int y = T + 3; y <= T + 35; y++) disk(CX, y, c, 2.4, 0, y == T + 12 || y == T + 23 ? B.mix("light_gray_concrete") : y == T + 33 ? B.mix("black_concrete") : white);
            for (int y = T + 4; y < T + 35; y++) disk(CX, y, c, 1.5, 0, B.mix("brown_terracotta*3,gray_terracotta*2"));
            disk(CX, T + 36, c, 2.3, 0, white); disk(CX, T + 37, c, 1.5, 0, white); disk(CX, T + 38, c, 1.5, 0, white); disk(CX, T + 39, c, 1, 0, white); v.set(CX, T + 40, c, "white_concrete"); v.set(CX, T + 41, c, "diorite_wall");
        }
    }

    /* ---------- torre umbilical ---------- */

    private void umbilical() {
        int top = T + 80;
        B.Mix brace = B.mix("diorite_wall*8,andesite_wall");
        for (int k = 0; k < 10; k++) {
            int y = T + k * RISE, n = y + RISE;
            // aspas de cara a cara y un larguero a media altura
            for (int x : new int[]{UX0, UX1}) { line(x, y, UZ0, x, n, UZ1, brace); line(x, y, UZ1, x, n, UZ0, brace); }
            for (int z : new int[]{UZ0, UZ1}) { line(UX0, y, z, UX1, n, z, brace); line(UX1, y, z, UX0, n, z, brace); }
            for (int h : new int[]{y + 4, n}) v.walls(UX0, h, UZ0, UX1, h, UZ1, light, s);
            if (k < FLOORS) v.fill(UX0 + 1, n, UZ0 + 1, UX1 - 1, n, UZ1 - 1, Works.GRATE);
        }
        for (int x = UX0; x <= UX1; x += 4) for (int z = UZ0; z <= UZ1; z += 4) if (x == UX0 || x == UX1 || z == UZ0 || z == UZ1) v.fill(x, T + 1, z, x, top, z, light, s);
        for (int x : new int[]{UX0, UX1}) for (int z : new int[]{UZ0, UZ1}) v.fill(x, T + 1, z, x, top + 1, z, IRON);
        Works.tower(v, UX0 + 5, UZ0 + 1, T, RISE, FLOORS, S, Works.GRATE, null);
        // hueco del ascensor
        v.walls(46, T + 1, 57, 49, T + 76, 60, B.mix("light_gray_concrete*9,gray_concrete"), s);
        v.fill(47, T + 1, 58, 48, T + 75, 59, B.AIR); v.fill(46, T + 76, 57, 49, T + 77, 60, IRON);
        for (int k = 0; k <= FLOORS; k++) {
            int y = T + k * RISE;
            v.fill(47, y + 1, 57, 48, y + 2, 57, k == 0 ? "air" : IRON);
            edge(UX0, UZ0, UX1, UZ1, y); if (k < FLOORS) edge(UX0, UZ0, UX1, UZ1, y + RISE / 2);
            if (k > 0) lampUnder(47, y - 1, 53);
            if (k > 0 && k % 2 == 0) { loot(48, y, 51, k == 6 || k == 8 ? "launch" : "tools"); }
            if (k == 3 || k == 7) mob(45, y, 59);
            if (k % 3 == 1) v.fill(48, y + 1, 50, 49, y + 2, 50, "gray_concrete");
        }
        // entradas desde la cubierta
        v.fill(47, T + 1, UZ0, 49, T + 3, UZ0, B.AIR); v.fill(UX1, T + 1, CZ - 1, UX1, T + 3, CZ + 1, B.AIR);
        // tuberías por la cara norte y la sur
        for (int x : new int[]{40, 41, 44}) v.fill(x, T + 1, UZ0 - 1, x, T + (x == 44 ? 58 : 74), UZ0 - 1, x == 44 ? white : pipe, s);
        for (int x : new int[]{43, 45}) v.fill(x, T + 1, UZ1 + 1, x, T + 66, UZ1 + 1, x == 43 ? white : pipe, s);
        // brazos
        int broken = r.i(2);
        arm(T + 16, CX - 5, broken == 0, false); arm(TANK, CX - 5, false, false); arm(T + 48, CX - 4, broken == 1, false); arm(CREW, CX - 4, false, true);
        // grúa de lo alto
        v.fill(43, top + 1, CZ - 1, 45, top + 2, CZ + 1, "gray_concrete"); v.fill(UX0, top, CZ, UX1 + 9, top, CZ, IRON); v.fill(UX1 + 9, top - 5, CZ, UX1 + 9, top - 1, CZ, "chain");
    }

    /** Brazo hacia el cohete: suelo de tres, vigas y techo de celosía; el de la tripulación va cerrado. */
    private void arm(int y, int x1, boolean broken, boolean crew) {
        int x0 = UX1, end = broken ? x0 + 3 : x1, a = CZ - 2, b = CZ + 2;
        v.fill(x0, y + 1, CZ - 1, x0, y + 3, CZ + 1, B.AIR);
        v.fill(x0, y, CZ - 1, end, y, CZ + 1, Works.GRATE);
        for (int z : new int[]{a, b}) {
            for (int h : new int[]{y, y + 4}) v.fill(x0 + 1, h, z, end, h, z, light, s);
            for (int x = x0 + 1; x <= end; x++) { boolean post = (x - x0) % 3 == 0 || x == end; v.fill(x, y + 1, z, x, y + 3, z, crew ? post ? white : B.mix("white_concrete*4,light_gray_concrete,white_stained_glass") : post ? light : B.mix(Works.BAR), s); }
            line(x0 + 1, y - 4, z, x0 + 4, y - 1, z, light);
        }
        for (int x = x0 + 1; x <= end; x++) if (crew || (x - x0) % 3 == 0) v.fill(x, y + 4, a, x, y + 4, b, crew ? white : light, s);
        if (!crew && !broken) v.fill(x0 + 1, y - 1, CZ, x1, y - 1, CZ, pipe, s);
        if (broken) edge(x0, a, end, b, y);
    }

    /* ---------- pararrayos ---------- */

    private void pylon(int cx, int cz) {
        B.Mix leg = white, bar = B.mix("light_gray_concrete"), thin = B.mix("iron_bars");
        v.fill(cx - 6, G, cz - 6, cx + 6, G, cz + 6, "smooth_stone");
        int y = G + 1;
        for (int a : new int[]{-4, 4}) for (int b : new int[]{-4, 4}) v.fill(cx + a - 1, y, cz + b - 1, cx + a + 1, y, cz + b + 1, "smooth_stone");
        int[] at = {4, 4, 3, 3, 3, 2, 2, 2, 2, 1, 1, 1}, tall = {12, 11, 9, 9, 9, 7, 7, 6, 6, 6, 6, 5};
        for (int k = 0; k < at.length; k++) {
            int w = at[k], n = y + tall[k];
            for (int o : new int[]{-w, w}) if (w > 0) {
                line(cx - w, y, cz + o, cx + w, n, cz + o, thin); line(cx + o, y, cz + w, cx + o, n, cz - w, thin);
                if (w > 1) { line(cx + w, y, cz + o, cx - w, n, cz + o, thin); line(cx + o, y, cz - w, cx + o, n, cz + w, thin); }
            }
            v.walls(cx - w, n, cz - w, cx + w, n, cz + w, bar, s);
            for (int a : new int[]{-w, w}) for (int b : new int[]{-w, w}) v.fill(cx + a, y, cz + b, cx + a, n, cz + b, leg, s);
            if (k + 1 < at.length && at[k + 1] < w) for (int a : new int[]{-1, 1}) for (int b : new int[]{-1, 1}) v.set(cx + a * (w - 1), n, cz + b * (w - 1), "white_concrete");
            y = n;
        }
        for (int k = 0; y + k <= G + 104; k++) disk(cx, y + k, cz, k < 1 ? 1.5 : 1, 0, white);
        v.fill(cx, G + 105, cz, cx, G + 109, cz, "white_concrete"); v.set(cx, G + 110, cz, "lightning_rod");
    }

    /** Cable tenso entre dos puntas alineadas: con comba se veía a escalones. */
    private void cable(int x0, int z0, int x1, int z1, int y) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (v.empty(x, y, z)) v.set(x, y, z, z0 == z1 ? "chain[axis=x]" : "chain[axis=z]");
    }

    /* ---------- alrededor ---------- */

    private void around() {
        // depósito esférico
        int cx = 17, cz = 19, cy = G + 11;
        v.fill(cx - 8, G, cz - 8, cx + 8, G, cz + 8, "smooth_stone");
        for (int a = -7; a <= 7; a++) for (int b = -7; b <= 7; b++) for (int c = -7; c <= 7; c++) { double d = Math.sqrt(a * a + b * b + c * c); if (d <= 7.4 && d > 6.2) v.set(cx + a, cy + b, cz + c, b == 0 ? B.s("light_gray_concrete") : white.at(s, a, b, c)); }
        for (int a : new int[]{-5, 5}) for (int c : new int[]{-5, 5}) v.fill(cx + a, G + 1, cz + c, cx + a, cy + 1, cz + c, "light_gray_concrete");
        for (int a : new int[]{-7, 7}) { v.fill(cx + a, G + 1, cz, cx + a, cy, cz, "light_gray_concrete"); v.fill(cx, G + 1, cz + a, cx, cy, cz + a, "light_gray_concrete"); }
        // tubería hasta la mesa, sobre postes
        int py = M + 8;
        v.fill(cx, G + 2, cz, cx, cy - 7, cz, pipe, s); v.fill(cx, G + 2, cz, cx, G + 2, 30, pipe, s); v.fill(cx, G + 2, 30, cx, py, 30, pipe, s); v.fill(cx, py, 30, cx, py, 35, pipe, s); v.fill(cx, py, 35, 38, py, 35, pipe, s); v.fill(38, py, 35, 38, py, Z0, pipe, s);
        for (int x : new int[]{17, 24, 31, 38}) { int b = py - 1; while (v.empty(x, b, 35)) v.set(x, b--, 35, IRON); }
        // casetas
        hut(72, 68, 81, 76, M, N); hut(44, 74, 54, 79, M, N);
        hut(46, 103, 60, 107, G, N);
        // focos en la loma y junto al foso
        for (int[] q : new int[][]{{26, 34}, {81, 34}, {82, 66}, {25, 66}}) flood(q[0], q[1]);
    }

    private void hut(int x0, int z0, int x1, int z1, int y, Direction f) {
        v.fill(x0, y, z0, x1, y, z1, "smooth_stone"); v.fill(x0, y + 1, z0, x1, y + 5, z1, B.AIR);
        v.walls(x0, y + 1, z0, x1, y + 4, z1, B.mix("white_concrete*9,light_gray_concrete"), s); v.fill(x0, y + 5, z0, x1, y + 5, z1, "smooth_stone");
        int dx = f == E ? x1 : (x0 + x1) / 2, dz = f == E ? (z0 + z1) / 2 : z0;
        v.door(dx, y + 1, dz, "createdeco:industrial_iron_door|spruce_door", f, r.chance(.6), false); m.keepOpen(dx, dz);
        for (int k : new int[]{-3, 3}) v.set(f == E ? x1 : dx + k, y + 2, f == E ? dz + k : z0, "gray_stained_glass");
        furnish(r.pick("workshop", "storage", "server"), x0 + 1, z0 + 1, x1 - 1, z1 - 1, y + 1, 4);
        v.fill(x0 + 2, y + 6, z0 + 2, x0 + 4, y + 6, z0 + 3, IRON);
        loot((x0 + x1) / 2, y, (z0 + z1) / 2, "launch");
        edge(x0, z0, x1, z1, y + 5);
    }

    private void flood(int x, int z) {
        v.fill(x, M + 1, z, x, M + 12, z, "light_gray_concrete"); for (int h = 13; h <= 15; h++) for (int k = -2; k <= 2; k++) v.set(x + k, M + h, z, h == 14 || k == 0 ? "smooth_stone" : "waxed_copper_bulb[lit=" + r.chance(.35) + "]");
    }

    /* ---------- desgaste ---------- */

    private void damage() {
        // manchas de óxido y suciedad en lo blanco, por zonas y no bloque a bloque
        BlockState clean = B.s("white_concrete"), dirty = B.s("light_gray_concrete"), rust = B.s("white_terracotta");
        for (int y = G + 1; y < G + H; y++) for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
            if (v.get(x, y, z) != clean) continue;
            double n = Noise.n3(s ^ 61, x * .28, y * .09, z * .28);
            if (n > .76) v.set(x, y, z, n > .82 ? rust : dirty);
        }
        // un acelerador reventado por fuera, un paño arrancado del depósito y un mordisco en la torre
        int side = r.chance(.5) ? -1 : 1, by = T + r.i(20, 30);
        Finish.blast(v, r, CX + r.i(-1, 1), by, CZ + side * 10, 3.2);
        int py = T + r.i(12, 24), pz = CZ + r.i(-1, 0);
        for (int h = 0; h < 5; h++) for (int k = 0; k < 3; k++) if (h % 4 != 0 || k == 1) v.set(CX - 4, py + h, pz + k - 1, h == 2 ? "brown_terracotta" : "air");
        boolean north = side < 0;
        Finish.blast(v, r, UX0 + r.i(4, 8), T + 8 * r.i(4, 8) + 4, north ? UZ1 + 1 : UZ0 - 1, 3);
        // paneles caídos en la cubierta y la loma
        for (int k = 0; k < 40; k++) { int x = r.i(30, 78), z = r.i(36, 71); for (int h : new int[]{T + 1, M + 1}) if (Works.room(v, x, h, z) && r.chance(.6) && (h > M + 1 ? x > X0 + 1 && x < X1 && z > Z0 + 1 && z < Z1 - 1 : z < FZ0 - 2 || z > FZ1 + 2)) v.set(x, h, z, r.pick("white_concrete", "iron_trapdoor", "smooth_stone_slab", "smooth_quartz_slab", "orange_terracotta", "light_gray_carpet")); }
    }

    /** Hierba en el suelo y las juntas, y enredaderas en las paredes del foso, la mesa y lo bajo de la torre. */
    private void plants() {
        Direction[] sides = {N, S, E, O};
        for (int x = 1; x < W - 1; x++) for (int z = 1; z < D - 1; z++) {
            for (int y = G + 1; y <= M + 1; y++) {
                if (!v.empty(x, y, z)) continue;
                String b = v.get(x, y - 1, z) == null ? "" : B.key(v.get(x, y - 1, z));
                double k = Rand.at(s ^ 71, x, y, z), n = Noise.n2(s ^ 72, x * .12, z * .12);
                if (b.equals("grass_block") && k < .35 * n) v.set(x, y, z, k < .02 ? "dandelion" : k < .05 ? "fern" : "short_grass");
                else if (b.equals("grass_block") && k > .994 && !road(x, z)) v.set(x, y, z, "oak_leaves[persistent=true]");
                else if (b.startsWith("mossy") && k < .3 && v.solid(x, y - 1, z)) v.set(x, y, z, "moss_carpet");
            }
            for (Direction d : sides) {
                int a = x + d.getStepX(), c = z + d.getStepZ(), left = 0;
                for (int y = T + 40; y > G; y--) {
                    if (!v.empty(x, y, z)) { left = 0; continue; }
                    boolean room = x >= X0 && x <= X1 && z >= Z0 && z <= Z1 && y >= B0 && y <= T; // dentro de las salas y las casetas no crece nada
                    for (int h = 1; h < 5 && !room && y <= M + 5 && z > FZ1 + 1; h++) room = v.solid(x, y + h, z);
                    if (room) { left = 0; continue; }
                    boolean wall = v.solid(a, y, c) && (Math.hypot(a - CX, c - CZ) > 11 || y < T);
                    if (wall && left == 0 && Rand.at(s ^ 73, x, y, z) < .12 && Noise.n3(s ^ 74, x * .1, y * .1, z * .1) > (y > T ? .66 : .56)) left = 3 + (int) (Rand.at(s ^ 75, x, y, z) * 6);
                    if (left <= 0) continue;
                    left--;
                    if (wall) v.set(x, y, z, "vine[" + d.getName() + "=true]"); else left = 0;
                }
            }
        }
    }
}
