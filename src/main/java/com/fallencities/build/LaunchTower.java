package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Plataforma de la torre de celosía con brazos: el cohete plateado sobre su mesa, la torre y los depósitos en fila. La capa G es el suelo del recinto.
 * De norte a sur: depósitos, cohete y torre, para que desde la calle del oeste se vean uno al lado del otro. Alturas sobre G: mesa a +10, brazo de conexión a +50,
 * brazos grandes a +70 y cima de la torre a +100; por dentro, el cohete se recorre de +50 a +82.
 */
public final class LaunchTower {
    public static final int W = 100, D = 108, G = 8, H = 116;
    /** Eje del cohete (y de la torre en x), eje de la torre en z, y alturas. */
    private static final int CX = 50, CZ = 57, TZ = 78, BASE = G + 11, TIP = G + 95, NOSE = G + 81, TABLE = G + 10, LINK = G + 50, ARM = G + 70, TOP = G + 100;
    private static final int X0 = CX - 6, X1 = CX + 6, Z0 = TZ - 6, Z1 = TZ + 6;
    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, WE = Direction.WEST;
    private static final String IRON = "create:industrial_iron_block|iron_block", LADDER = "ladder[facing=%s]", GLASS = "gray_stained_glass_pane",
            DARK = "polished_deepslate*36,deepslate_tiles*5,brown_terracotta", BRACE = "createdeco:industrial_iron_bars|iron_bars", SILO = "white_concrete", PIPE = "light_gray_concrete*8,exposed_cut_copper";

    private final Vox v = new Vox(W, G + H, D, G);
    private final Rand r;
    private final long s;
    private final Rooms m;
    private final Theme th;
    private final B.Mix dark = B.mix(DARK), brace = B.mix(BRACE), silo = B.mix(SILO), pipe = B.mix(PIPE);
    /** Suelos que llevan barandilla: x0, z0, x1, z1, y. Se ponen al final. */
    private final List<int[]> edges = new ArrayList<>();
    /** Lado del brazo vencido: -1 oeste, 1 este, 0 ninguno. Y depósitos reventado y helado. */
    private final int bent, burst, frozen;

    public static Vox make(long seed, Theme th) { return new LaunchTower(seed, th).build(); }

    private LaunchTower(long seed, Theme th) {
        this.th = th; r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); m.mess = .7;
        Rand q = r.fork(5);
        bent = q.chance(.75) ? q.chance(.5) ? 1 : -1 : 0; burst = q.i(8); frozen = (burst + q.i(2, 6)) % 8;
    }

    private Vox build() {
        ground();
        hut(6, 34);
        yard();
        Finish.weather(v, r.fork(7), .3); // solo hasta aquí: el metal y los depósitos van lisos
        table();
        rocket();
        tower();
        arms();
        link();
        farm();
        legged(18, 96);
        bullets();
        rack();
        soot(s ^ 7, CX, G + 3, CZ, 17);
        wear();
        Finish.settle(v, r.fork(6), 0);
        for (int[] q : edges) Works.edge(v, q[0], q[1], q[2], q[3], q[4]);
        v.set(CX - 10, TABLE + 1, CZ, B.AIR); // por aquí sale la escala de la mesa
        weeds();
        Finish.connect(v);
        return v;
    }

    /* ---------- ayudas ---------- */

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

    private void lamp(int x, int y, int z, String face) { v.set(x, y, z, "createdeco:yellow_industrial_iron_lamp[facing=" + face + ",lit=" + r.chance(.5) + "]|lantern" + (face.equals("down") ? "[hanging=true]" : "")); }

    private boolean room(int x, int y, int z) { return v.empty(x, y, z) && v.empty(x, y + 1, z) && !v.empty(x, y - 1, z); }

    /** Un barril con botín en el primer hueco libre cerca del punto. y = suelo. */
    private void loot(int x, int y, int z, String t) { for (int k = 0; k < 40; k++) { int a = x + (k == 0 ? 0 : r.i(-2, 2)), c = z + (k == 0 ? 0 : r.i(-2, 2)); if (room(a, y + 1, c)) { m.loot(a, y + 1, c, t); return; } } }

    private void mob(int x, int y, int z) { for (int k = 0; k < 40; k++) { int a = x + (k == 0 ? 0 : r.i(-3, 3)), c = z + (k == 0 ? 0 : r.i(-3, 3)); if (room(a, y + 1, c)) { m.spawner(a, y + 1, c, Mobs.Kind.WALKERS); return; } } }

    /** Hollín: negro liso cerca del centro y gris alrededor, con el borde ondulado. No pasa a las chapas ni a la franja amarilla. */
    private void soot(long q, int cx, int cy, int cz, int rad) {
        for (int y = cy - rad; y <= cy + rad; y++) for (int z = cz - rad; z <= cz + rad; z++) for (int x = cx - rad; x <= cx + rad; x++) {
            if (!v.solid(x, y, z) || (v.trait(x, y, z) & Vox.KEEP) != 0) continue;
            String k = B.key(v.get(x, y, z));
            double d = Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy) * 1.4 + (z - cz) * (z - cz)) / rad + .35 * Noise.n3(q, x * .15, y * .15, z * .15);
            if (d > 1.05 || k.contains("iron") || k.equals("yellow_concrete") || k.contains("snow") || k.contains("ice")) continue;
            v.set(x, y, z, d < .62 ? "black_concrete" : "gray_concrete");
        }
    }

    /* ---------- suelo ---------- */

    private static boolean road(int x, int z) { return z >= 53 && z <= 60 && x < 34 || x >= 24 && x <= 31 && z < 92; }

    private void ground() {
        B.Mix asphalt = B.mix("gray_concrete*6,cyan_terracotta*2,gray_concrete_powder,cobbled_deepslate"), slab = B.mix("smooth_stone*7,polished_andesite*2,stone*2,andesite"), grass = B.mix("grass_block*9,coarse_dirt,rooted_dirt");
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            double n = Noise.n3(s, x * .13, 0, z * .13);
            boolean pad = x >= 34 + 3 * n && x <= 97 - 4 * n && z >= 1 + 2 * n && z <= 93 - 4 * n || Math.hypot(x - 18, z - 96) < 9.5;
            BlockState q;
            if (road(x, z)) q = (x == 27 && z < 50 && z % 6 < 3 || z == 56 && x < 23 && x % 6 < 3) && Rand.at(s + 2, x, 0, z) < .7 ? B.s("white_concrete") : asphalt.at(s, x, 0, z);
            else if (pad) q = x % 9 == 7 || z % 9 == 3 ? B.s("andesite") : slab.at(s, x, 0, z);
            else q = grass.at(s, x, 0, z);
            v.set(x, G, z, q);
        }
    }

    /** Hierba en los bordes y en las grietas, y algún arbusto; va al final, cuando ya se sabe qué está libre. */
    private void weeds() {
        Rand q = r.fork(8);
        boolean dry = th == Theme.DRY;
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
            if (!v.empty(x, G + 1, z)) continue;
            BlockState f = v.get(x, G, z);
            if (f == null) continue;
            String k = B.key(f);
            double far = Math.hypot(x - CX, z - CZ), n = Noise.n3(s + 9, x * .11, 3, z * .11);
            if (k.equals("grass_block") || k.endsWith("dirt")) {
                if (q.chance(dry ? .1 : .22)) v.set(x, G + 1, z, dry ? "dead_bush" : q.pick("short_grass", "short_grass", "short_grass", "short_grass", "fern", "oxeye_daisy", "dandelion"));
                else if (!road(x, z) && x > 1 && z > 1 && x < W - 2 && z < D - 2 && q.chance(.012)) v.set(x, G + 1, z, dry ? "dead_bush" : "oak_leaves[persistent=true]");
            } else if (far > 17 && n > .5 && v.solid(x, G, z) && !k.contains("terracotta") && v.empty(x, G + 2, z) && q.chance(x % 9 == 7 || z % 9 == 3 ? .4 : .05)) {
                v.set(x, G, z, q.chance(.7) ? "grass_block" : "moss_block");
                if (q.chance(.6)) v.set(x, G + 1, z, dry ? "dead_bush" : "short_grass");
            }
        }
    }

    /* ---------- mesa de lanzamiento ---------- */

    private void table() {
        B.Mix steel = B.mix("gray_concrete"), plate = B.mix(IRON + "*4,polished_deepslate*2,exposed_cut_copper");
        // foso de llamas con la placa de agua: chapa con agujeros por los que rebosa
        for (int a = -13; a <= 13; a++) for (int b = -13; b <= 13; b++) {
            double d = Math.hypot(a, b);
            if (d > 9.3) continue;
            boolean pit = d < 7.6;
            v.set(CX + a, G - 4, CZ + b, "smooth_stone");
            for (int y = G - 3; y <= G; y++) v.set(CX + a, y, CZ + b, y > G - 3 && pit ? B.AIR : pit && d < 6.5 && Math.floorMod(a, 3) == 1 && Math.floorMod(b, 3) == 1 && (Math.abs(a) > 2 || Math.abs(b) < 5) ? B.s("water") : pit ? plate.at(s, a, y, b) : B.s("polished_blackstone"));
        }
        for (int o : new int[]{-1, 1}) for (int a = -2; a <= 2; a++) for (int k = 0; k < 3; k++) { // rampas al norte y al sur
            int z = CZ + o * (6 + k);
            v.fill(CX + a, G - 3, z, CX + a, G - 3 + k, z, "polished_blackstone");
            v.set(CX + a, G - 2 + k, z, B.f("polished_blackstone_stairs", o < 0 ? N : SO));
            v.fill(CX + a, G - 1 + k, z, CX + a, G, z, B.AIR);
        }
        // seis patas con zapata y puntales
        for (int k = 0; k < 6; k++) {
            int x = CX + (int) Math.round(8.8 * Math.cos(k * Math.PI / 3)), z = CZ + (int) Math.round(8.8 * Math.sin(k * Math.PI / 3));
            v.fill(x - 1, G + 1, z - 1, x + 1, TABLE - 4, z + 1, steel, s);
            v.fill(x - 2, G, z - 2, x + 2, G, z + 2, "polished_blackstone"); v.fill(x - 1, G - 3, z - 1, x + 1, G, z + 1, "polished_blackstone");
        }
        // anillo: faldón, cubierta y franja amarilla
        for (int a = -11; a <= 11; a++) for (int b = -11; b <= 11; b++) {
            double d = Math.hypot(a, b);
            if (d > 10.4 || d < 4.8) continue;
            for (int y = TABLE - 4; y <= TABLE; y++) if (y == TABLE || d > 6.3 && (y > TABLE - 4 || d < 9.6)) v.set(CX + a, y, CZ + b, y == TABLE && d > 9.5 ? B.s("yellow_concrete") : steel.at(s, a, y, b));
        }
        // garras que sujetan el cohete
        for (int[] q : new int[][]{{5, 0}, {-5, 0}, {0, 5}, {0, -5}, {4, 4}, {-4, 4}, {4, -4}, {-4, -4}}) { v.set(CX + q[0], TABLE + 1, CZ + q[1], IRON); v.set(CX + q[0], TABLE + 2, CZ + q[1], "polished_deepslate_slab"); }
        for (int y = G + 1; y <= TABLE; y++) v.set(CX - 11, y, CZ, LADDER.replace("%s", "west"));
        v.fill(CX - 10, G + 1, CZ, CX - 10, TABLE, CZ, steel, s);
        edge(CX - 10, CZ - 10, CX + 10, CZ + 10, TABLE);
        loot(CX + 7, TABLE, CZ - 3, "launch");
        lamp(CX - 7, TABLE + 1, CZ + 3, "up"); lamp(CX + 7, TABLE + 1, CZ + 3, "up");
    }

    /* ---------- cohete ---------- */

    /** Radio del casco a esa altura: cilindro y ojiva. */
    private static double radius(int y) {
        if (y < BASE || y > TIP) return 0;
        if (y <= NOSE) return 4.6;
        double len = TIP - NOSE + .7, x = y - NOSE, rho = (4.6 * 4.6 + len * len) / 9.2;
        return Math.sqrt(rho * rho - x * x) + 4.6 - rho;
    }

    private static boolean hull(int a, int y, int b) { double q = radius(y); return q > 0 && a * a + b * b <= Math.max(q * q, .1); }

    private void rocket() {
        B.Mix body = B.mix("createdeco:iron_sheet_metal|iron_block"), tile = B.mix("black_concrete*24,coal_block,gray_concrete"), core = B.mix("black_concrete");
        for (int y = BASE; y <= TIP; y++) for (int a = -5; a <= 5; a++) for (int b = -5; b <= 5; b++) {
            if (!hull(a, y, b)) continue;
            int h = y - G;
            boolean skin = !hull(a + 1, y, b) || !hull(a - 1, y, b) || !hull(a, y, b + 1) || !hull(a, y, b - 1) || !hull(a, y + 1, b);
            if (!skin) { v.set(CX + a, y, CZ + b, h > 50 && h < 87 && h != 58 && h != 57 && h != 64 && h != 70 && h != 76 && h != 82 ? B.AIR : h >= 50 && h < 87 ? B.s("smooth_stone") : core.first()); continue; }
            BlockState q = body.first();
            if (h >= 49 && h <= 54) q = B.s(h == 49 || h == 54 ? "polished_deepslate" : "gray_concrete");
            else if (h >= 36 && h <= 44) q = B.s("white_concrete");
            else if (h > 55 && a - .55 * b > 1.2) q = tile.at(s, a, y, b);
            else if (h > 93) q = B.s("light_gray_concrete");
            else if (h < 13 || h == 25) q = B.s("light_gray_concrete");
            v.set(CX + a, y, CZ + b, q);
        }
        // nueve toberas bajo la mesa
        for (int a = -3; a <= 3; a += 3) for (int b = -3; b <= 3; b += 3) {
            v.fill(CX + a, BASE - 2, CZ + b, CX + a, BASE - 1, CZ + b, "gray_concrete");
            for (Direction d : Direction.Plane.HORIZONTAL) v.set(CX + a + d.getStepX(), BASE - 3, CZ + b + d.getStepZ(), "polished_blackstone");
            v.set(CX + a, BASE - 3, CZ + b, "black_concrete"); 
        }
        // aletas: dos grandes atrás y dos pequeñas delante, en el plano de las losetas; rejillas al final de la primera etapa y quillas en la base
        for (int o : new int[]{-1, 1}) {
            B.Mix fin = o < 0 ? tile : body;
            for (int k = 0; k < 4; k++) for (int y = 56; y <= 65 - k; y++) if (y >= 56 + k / 2) v.set(CX, G + y, CZ + o * (5 + k), y == 65 - k || k == 3 ? B.s("gray_concrete") : fin.at(s, k, y, o));
            for (int k = 0; k < 3; k++) for (int y = 79 + k / 2; y <= 86 - k * 2; y++) if (!hull(0, G + y, o * (4 + k))) v.set(CX, G + y, CZ + o * (4 + k), y == 86 - k * 2 ? B.s("gray_concrete") : fin.at(s, k, y, o));
            for (int k = 0; k < 3; k++) for (int a = -1; a <= 1; a++) v.set(CX + o * (5 + k), G + 46, CZ + a, "polished_deepslate");
            v.fill(CX + o * 5, G + 13, CZ, CX + o * 5, G + 21, CZ, "light_gray_concrete"); v.fill(CX, G + 13, CZ + o * 5, CX, G + 21, CZ + o * 5, "light_gray_concrete");
        }
        for (int k = 0; k < 3; k++) for (int a = -1; a <= 1; a++) v.set(CX + a, G + 46, CZ - 5 - k, "polished_deepslate");
        hold();
    }

    /** Bodega: cinco cubiertas y la sala del anillo, unidas por una escala. */
    private void hold() {
        for (int y = 51; y <= 82; y++) v.set(CX, G + y, CZ - 3, LADDER.replace("%s", "south"));
        for (int y : new int[]{50, 58, 64, 70, 76}) for (int[] q : new int[][]{{-2, 2}, {2, 2}}) if (r.chance(.8)) lamp(CX + q[0], G + (y == 50 ? 56 : y == 58 ? 63 : y + 5), CZ + q[1], "down");
        for (int y : new int[]{66, 78}) for (int a : new int[]{-4, 4}) v.set(CX + a, G + y, CZ, "black_stained_glass");
        for (int a = -1; a <= 1; a++) v.set(CX - 4, G + 84, CZ + a, "black_stained_glass");
        int[][] at = {{-3, 1}, {3, 1}, {-2, 2}, {2, 2}, {-3, 0}, {3, 0}, {-2, -2}, {2, -2}, {0, 3}};
        int[] deck = {50, 58, 64, 70, 76, 82}, n = {2, 3, 4, 2, 3, 2};
        for (int k = 0; k < deck.length; k++) {
            int from = r.i(at.length);
            for (int i = 0, c = 0; c < n[k] && i < at.length; i++) {
                int[] q = at[(from + i * 2) % at.length]; int x = CX + q[0], z = CZ + q[1], y = G + deck[k];
                if (deck[k] == 70 && Math.abs(q[1]) < 2 || deck[k] == 50 && q[1] == 3 || !room(x, y + 1, z)) continue; // libres las bocas
                m.loot(x, y + 1, z, "launch"); c++;
                if (r.chance(.4) && v.empty(x, y + 2, z)) v.set(x, y + 2, z, r.pick("create:cardboard_block|composter", "white_wool", "barrel"));
            }
        }
        // satélite a medio sacar y puestos de mando arriba
        v.fill(CX, G + 65, CZ, CX, G + 66, CZ, "create:brass_casing|gold_block"); v.set(CX, G + 67, CZ, "lightning_rod"); for (int o : new int[]{-1, 1}) v.set(CX + o, G + 66, CZ, "blue_glazed_terracotta");
        m.chair(CX - 1, G + 77, CZ + 1, SO); m.chair(CX + 1, G + 77, CZ + 1, SO);
        for (int o : new int[]{-1, 1}) { v.set(CX + o, G + 83, CZ + 2, "gray_concrete"); v.set(CX + o, G + 84, CZ + 2, "lever[face=floor]"); m.chair(CX + o, G + 83, CZ + 1, SO); }
        m.spawner(CX, G + 59, CZ, Mobs.Kind.WALKERS);
    }

    /* ---------- torre ---------- */

    private void tower() {
        Rand q = r.fork(11);
        v.fill(X0 - 2, G, Z0 - 2, X1 + 2, G, Z1 + 2, "polished_deepslate");
        for (int k = 0; k < 10; k++) {
            int a = G + k * 10, b = a + 10;
            v.fill(X0, b, Z0, X1, b, k == 9 ? Z1 : Z0 + 3, Works.GRATE);
            for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) if (x == X0 || x == X1 || z == Z0 || z == Z1) v.set(x, b, z, dark.at(s, x, b, z));
            for (int o : new int[]{0, 12}) {
                if (k < 5 ? (k & 1) == 0 == (o == 0) : !q.chance(.06)) cross(a, Z0 + o, true); // abajo, un aspa por cada dos caras enfrentadas: deja ver a través
                if (k < 5 ? (k & 1) == 0 == (o == 0) : !q.chance(.06)) cross(a, X0 + o, false);
            }
        }
        for (int x : new int[]{X0, X1 - 1}) for (int z : new int[]{Z0, Z1 - 1}) v.fill(x, G + 1, z, x + 1, TOP, z + 1, dark, s);
        // montacargas parado entre dos plantas cualesquiera, y tuberías de subida
        int cab = q.i(2, 8);
        for (int k = 1; k <= 10; k++) if (k == cab) v.fill(X0 + 1, G + k * 10, Z0 + 4, X0 + 3, G + k * 10, TZ + 2, Works.GRATE);
        v.fill(X0 + 2, G + cab * 10 + 5, TZ + 1, X0 + 2, TOP - 1, TZ + 1, "chain[axis=y]");
        v.fill(X0 + 1, G + cab * 10 + 4, TZ, X0 + 3, G + cab * 10 + 4, TZ + 2, IRON); for (int x : new int[]{1, 3}) for (int z : new int[]{0, 2}) v.fill(X0 + x, G + cab * 10 + 1, TZ + z, X0 + x, G + cab * 10 + 3, TZ + z, "createdeco:industrial_iron_bars|iron_bars");
        loot(X0 + 2, G + cab * 10, TZ + 1, "launch");
        edge(X0 + 1, TZ, X0 + 3, TZ + 2, G + cab * 10 + 4);
        for (int x = CX - 2; x <= CX - 1; x++) v.fill(x, G + 1, Z1 - 1, x, LINK + 5, Z1 - 1, pipe, s);
        Works.tower(v, CX + 5, Z0 + 1, G, 10, 10, SO, Works.GRATE, null);
        for (int k = 0; k < 10; k++) { edge(CX + 1, Z0 + 1, CX + 5, Z0 + 9, G + k * 10 + 5); edge(X0, Z0, X1, Z1, G + k * 10 + 10); }
        // entradas a ras de suelo, por el norte, el oeste y el sur
        v.fill(CX - 1, G + 1, Z0, CX + 1, G + 3, Z0, B.AIR); v.fill(X0, G + 1, TZ - 2, X0, G + 3, TZ, B.AIR); v.fill(CX - 1, G + 1, Z1, CX + 1, G + 3, Z1, B.AIR);
        for (int k = 1; k < 10; k++) {
            int y = G + k * 10;
            if (r.chance(.8)) lamp(CX - 1, y - 1, Z0 + 2, "down");
            if (k % 2 == 1) loot(CX - 2, y, Z0 + 2, k == 7 ? "launch" : r.pick("industrial", "tools", "launch"));
            if (r.chance(.6) && room(X0 + 1, y + 1, Z0 + 2)) v.set(X0 + 1, y + 1, Z0 + 2, r.pick("barrel", "create:fluid_tank|cauldron", "scaffolding", "cobweb"));
        }
        mob(CX - 3, G + 30, Z0 + 2); mob(CX - 3, G + 80, Z0 + 2);
        // pasarela de la mesa
        walk(CX - 1, CZ + 10, CX + 1, Z0 - 1, TABLE); v.fill(CX - 1, TABLE + 1, Z0, CX + 1, TABLE + 3, Z0, B.AIR);
        crown();
    }

    /** Un aspa simétrica en una cara, de montante a montante; los codos son de reja para que se vea a través. at = plano de la cara. */
    private void cross(int a, int at, boolean along) {
        for (int pass = 0; pass < 2; pass++) for (int h = 1; h < 10; h++) for (int i : pass == 0 ? new int[]{h + 2, 10 - h} : new int[]{h + 1, 11 - h}) {
            if (i < 2 || i > 10) continue;
            int x = along ? X0 + i : at, z = along ? at : Z0 + i;
            v.set(x, a + h, z, (pass == 0 ? brace : dark).at(s, x, a + h, z));
        }
    }

    private void walk(int x0, int z0, int x1, int z1, int y) { Works.walkway(v, x0, z0, x1, z1, y, IRON); edge(x0, z0, x1, z1, y); }

    /** Cima: caseta del cabrestante, pluma hacia el cohete, poleas y balizas. */
    private void crown() {
        for (int x : new int[]{X0, X1 - 1}) for (int z : new int[]{Z0, Z1 - 1}) v.fill(x, TOP + 1, z, x + 1, TOP + 6, z + 1, dark, s);
        for (int o : new int[]{0, 12}) { v.fill(X0, TOP + 6, Z0 + o, X1, TOP + 6, Z0 + o, dark, s); v.fill(X0 + o, TOP + 6, Z0, X0 + o, TOP + 6, Z1, dark, s); }
        // pluma: dos vigas que asoman por delante y por detrás
        for (int x : new int[]{CX - 1, CX + 1}) { v.fill(x, TOP + 6, Z0 - 9, x, TOP + 6, Z1 + 3, dark, s); line(x, TOP + 6, Z0 - 8, x, TOP + 10, TZ, dark); line(x, TOP + 10, TZ, x, TOP + 6, Z1 + 2, dark); v.fill(x, TOP + 6, TZ, x, TOP + 10, TZ, dark, s); }
        for (int z = Z0 - 9; z <= Z1 + 3; z += 4) v.set(CX, TOP + 6, z, IRON);
        v.set(CX, TOP + 10, TZ, IRON); v.set(CX, TOP + 11, TZ, "redstone_torch");
        v.fill(CX, TOP - 4, Z0 - 9, CX, TOP + 5, Z0 - 9, "chain[axis=y]"); v.fill(CX, TOP - 6, Z0 - 9, CX, TOP - 5, Z0 - 9, "yellow_concrete");
        // cabrestante: tambor con cable entre dos soportes, y motor
        v.fill(X0 + 2, TOP + 1, TZ + 1, X0 + 2, TOP + 3, TZ + 3, IRON); v.fill(CX, TOP + 1, TZ + 1, CX, TOP + 3, TZ + 3, IRON);
        v.fill(X0 + 3, TOP + 2, TZ + 1, CX - 1, TOP + 3, TZ + 3, "polished_basalt[axis=x]"); v.fill(CX - 2, TOP + 4, TZ + 2, CX - 2, TOP + 5, TZ + 2, "chain[axis=y]"); v.set(CX - 2, TOP + 6, TZ + 2, IRON); v.set(CX - 1, TOP + 6, TZ + 2, IRON);
        v.set(X1, TOP + 7, Z1, "lightning_rod"); v.set(X0, TOP + 7, Z0, "redstone_torch");
        loot(X0 + 3, TOP, Z0 + 3, "launch"); loot(CX - 1, TOP, Z0 + 2, "launch");
        // cables de los brazos: de las poleas de la cima al carro
        for (int x : new int[]{X0 - 1, X1 + 1}) { v.fill(Math.min(x, x < CX ? X0 : X1), TOP, Z0 - 1, Math.max(x, x < CX ? X0 : X1), TOP, Z0 - 1, dark, s); v.set(x < CX ? X0 : X1, TOP, Z0 - 1, IRON); v.fill(x, ARM + 7, Z0 - 1, x, TOP - 1, Z0 - 1, "chain[axis=y]"); }
    }

    /* ---------- brazos ---------- */

    /** Los dos brazos que abrazan el cohete, con el carro que los sube por la torre. Suelo a ARM; el cordón de abajo se cierra hacia la punta. */
    private void arms() {
        // carro: dos anillos alrededor de la torre y montantes
        for (int y : new int[]{ARM - 6, ARM + 6}) for (int o : new int[]{-1, 13}) { v.fill(X0 - 1, y, Z0 + o, X1 + 1, y, Z0 + o, dark, s); v.fill(X0 + o, y, Z0 - 1, X0 + o, y, Z1 + 1, dark, s); }
        for (int x : new int[]{X0 - 1, X1 + 1}) for (int z : new int[]{Z0 - 1, Z1 + 1}) v.fill(x, ARM - 6, z, x, ARM + 6, z, dark, s);
        for (int y : new int[]{ARM - 6, ARM + 6}) edge(X0 - 1, Z0 - 1, X1 + 1, Z1 + 1, y);
        v.fill(X0 - 1, ARM, Z0 - 3, X1 + 1, ARM, Z0 - 1, Works.GRATE); v.fill(X0 - 1, ARM - 1, Z0 - 1, X1 + 1, ARM - 1, Z0 - 1, IRON); v.fill(X0 - 1, ARM - 1, Z0 - 3, X1 + 1, ARM - 1, Z0 - 3, IRON);
        edge(X0 - 1, Z0 - 3, X1 + 1, Z0 - 1, ARM);
        v.fill(CX - 1, ARM + 1, Z0, CX + 1, ARM + 3, Z0, B.AIR);
        int end = CZ - 8, near = Z0 - 1;
        for (int o : new int[]{-1, 1}) {
            int in = CX + o * 5, out = CX + o * 7, cut = bent == o ? CZ - 3 : end;
            for (int z = cut; z <= near; z++) for (int k = 5; k <= 7; k++) v.set(CX + o * k, ARM, z, k == 6 ? B.s(Works.GRATE) : dark.at(s, k, ARM, z));
            edge(Math.min(in, out), cut, Math.max(in, out), near, ARM);
            for (int x : new int[]{in, out}) {
                // cordón inferior, diagonales y montantes
                int pz = near;
                for (int z = near; z >= cut; z--) { int y = low(z); v.set(x, y, z, dark.at(s, x, y, z)); if (z < near && low(z + 1) != y) v.set(x, y, z + 1, dark.at(s, x, y, z + 1)); if ((near - z) % 5 == 0) { v.fill(x, y, z, x, ARM, z, dark, s); if (z < near) line(x, low(pz) + 1, pz - 1, x, ARM - 1, z + 1, brace); pz = z; } }
            }
            for (int z = cut; z <= near; z += 4) v.set(CX + o * 6, low(z), z, IRON);
            // tirante de arriba, por el lado de fuera
            line(out, ARM + 6, near, out, ARM + 1, CZ + 5, dark);
            // almohadillas contra el casco
            for (int z : new int[]{CZ - 2, CZ + 2}) v.fill(in, ARM - 1, z, in, ARM, z, "yellow_concrete");
            if (bent == o) for (int x : new int[]{in, out}) { line(x, ARM - 1, cut - 1, x, ARM - 8, cut - 7, dark); line(x, low(cut), cut, x, ARM - 1, cut - 1, dark); line(x, ARM - 3, cut - 1, x, ARM - 9, cut - 6, dark); v.set(CX + o * 6, ARM - 8, cut - 7, dark.first()); v.set(CX + o * 6, ARM - 4, cut - 4, IRON); }
            // boca de la bodega
            v.fill(CX + o * 4, ARM + 1, CZ - 1, CX + o * 4, ARM + 3, CZ + 1, B.AIR);
            loot(CX + o * 6, ARM, near - 1, "launch");
        }
        if (bent != 0) { int x = CX + bent * 13, z = CZ - 12; line(x, G + 1, z, x + bent * 7, G + 1, z + 5, dark); line(x + bent * 2, G + 1, z + 4, x + bent * 6, G + 3, z + 1, dark); } // lo que cayó
    }

    private static int low(int z) { return ARM - Math.max(2, Math.min(5, (int) Math.round(1.5 + (z - CZ + 8) / 5.5))); }

    /** Brazo de conexión: pasarela con mangueras hasta la puerta del anillo entre las dos etapas. */
    private void link() {
        int z0 = CZ + 5, z1 = Z0 - 1;
        for (int z = z0; z <= z1; z++) for (int a = -2; a <= 2; a++) v.set(CX + a, LINK, z, Math.abs(a) == 2 ? dark.at(s, a, LINK, z) : B.s(Works.GRATE));
        for (int a : new int[]{-2, 2}) { v.fill(CX + a, LINK - 4, z0 + 2, CX + a, LINK - 4, z1, dark, s); for (int z = z1; z >= z0 + 3; z -= 3) { v.fill(CX + a, LINK - 4, z, CX + a, LINK, z, dark, s); line(CX + a, LINK - 3, z - 1, CX + a, LINK - 1, Math.max(z0, z - 2), brace); } line(CX + a, LINK + 5, z1, CX + a, LINK + 1, z0 + 2, dark); v.set(CX + a, LINK + 5, Z0, dark.first()); }
        edge(CX - 2, z0, CX + 2, z1, LINK);
        v.fill(CX - 1, LINK + 1, Z0, CX + 1, LINK + 3, Z0, B.AIR); v.fill(CX - 1, LINK + 1, CZ + 4, CX + 1, LINK + 3, CZ + 4, B.AIR);
        v.fill(CX, LINK - 1, z0, CX, LINK - 1, Z0, pipe, s);
    }

    /* ---------- depósitos ---------- */

    private static final int TANK = G + 24;

    /** Ocho depósitos de pie en dos filas pegadas, con pasarela por arriba, colector en el pasillo y muro de contención. */
    private void farm() {
        v.fill(37, G, 0, 68, G, 45, B.mix("stone*3,gravel*2,andesite*2,smooth_stone"), s);
        v.walls(37, G + 1, 0, 68, G + 2, 45, B.mix("light_gray_concrete*4,smooth_stone*2,andesite"), s);
        for (int z : new int[]{0, 45}) v.fill(49, G + 1, z, 51, G + 2, z, B.AIR);
        v.fill(37, G + 1, 21, 37, G + 2, 23, B.AIR); v.fill(68, G + 1, 28, 68, G + 2, 30, B.AIR);
        for (int k = 0; k < 8; k++) silo(k < 4 ? 44 : 56, 6 + k % 4 * 11, k);
        // colector en el pasillo, a tres de alto, con una bajada y una válvula por depósito
        for (int o : new int[]{-1, 1}) v.fill(CX + o, G + 4, 5, CX + o, G + 4, 40, pipe, s);
        for (int k = 0; k < 4; k++) { int z = 6 + k * 11; v.fill(CX - 1, G + 4, z, CX + 1, G + 4, z, pipe, s); v.set(CX, G + 5, z, "create:fluid_valve[axis=x]|lever[face=floor]"); v.set(CX, G + 6, z, B.AIR); }
        for (int z : new int[]{5, 40}) for (int o : new int[]{-1, 1}) v.fill(CX + o, G + 1, z, CX + o, G + 3, z, IRON);
        // pasarela de arriba y su torre de escaleras
        v.fill(CX - 1, TANK, 4, CX + 1, TANK, 41, Works.GRATE); edge(40, 2, 61, 43, TANK);
        Works.tower(v, 66, 18, G, 8, 3, SO, Works.GRATE, IRON);
        v.fill(61, TANK, 18, 61, TANK, 19, Works.GRATE);
        for (int k = 0; k < 3; k++) { edge(62, 18, 66, 25, G + k * 8 + 4); edge(61, 17, 66, 25, G + k * 8 + 8); }
        for (int x : new int[]{62, 66}) v.fill(x, G + 1, 17, x, TANK, 17, IRON);
        for (int y = G + 8; y < TANK; y += 8) v.fill(62, y, 17, 66, y, 17, IRON);
        loot(44, TANK, 8, "launch"); loot(56, TANK, 37, "industrial"); loot(64, G, 34, "industrial"); mob(63, G, 9);
    }

    private void silo(int x, int z, int k) {
        boolean broken = k == burst, ice = k == frozen;
        for (int a = -5; a <= 5; a++) for (int b = -5; b <= 5; b++) {
            double d = Math.hypot(a, b);
            if (d > 4.6) continue;
            boolean skin = a * a + b * b > 12 || Math.hypot(Math.abs(a) + 1, b) > 4.6 || Math.hypot(a, Math.abs(b) + 1) > 4.6;
            for (int y = G + 1; y <= TANK; y++) {
                int h = y - G;
                v.set(x + a, y, z + b, !skin && y < TANK ? broken ? B.AIR : B.s("black_concrete") : h == 8 || h == 16 || Math.abs(b) == 4 && Math.abs(a) == 2 ? B.s("light_gray_concrete") : silo.at(s, x + a, y, z + b));
                if (ice && skin && h < 20 && Noise.n3(s + 4, (x + a) * .25, y * .2, (z + b) * .25) > .36 + h * .014) v.set(x + a, y, z + b, h < 4 ? "blue_ice" : r.chance(.5) ? "packed_ice" : "snow_block");
            }
        }
        // tapa: boca y respiradero
        v.set(x, TANK + 1, z, IRON); v.set(x, TANK + 2, z, "create:fluid_valve[axis=x]|lever[face=floor]");
        if (ice) for (int a = -6; a <= 6; a++) for (int b = -6; b <= 6; b++) if (v.empty(x + a, G + 1, z + b) && Math.hypot(a, b) < 6.4 && r.chance(.6)) v.set(x + a, G + 1, z + b, "snow[layers=" + r.i(1, 4) + "]");
        if (!broken) return;
        int o = x < CX ? -1 : 1; long q = s ^ 77;
        for (int y = G + 1; y < G + 15; y++) for (int b = -5; b <= 5; b++) for (int a = 1; a <= 5; a++) { // boquete hacia fuera, a pie llano
            double d = Math.hypot(b, (y - G - 5) * .62);
            if (d < 2.4 + 2.6 * Noise.n3(q, a * .4, y * .4, b * .4) || Math.abs(b) < 2 && y < G + 5) v.set(x + o * a, y, z + b, B.AIR);
        }
        for (int i = 0; i < 9; i++) { int a = x + o * r.i(5, 7), c = z + r.i(-4, 4); if (v.empty(a, G + 1, c) && Math.abs(c - z) > 1 && a > 38 && a < 61) v.set(a, G + 1, c, r.pick("white_concrete", "light_gray_concrete", "smooth_quartz_slab")); }
        soot(s ^ 21, x + o * 4, G + 6, z, 7);
        v.fill(x + o, G + 1, z - 2, x + o * 3, G + 3, z - 2, B.AIR);
        m.loot(x - o * 2, G + 1, z - 1, "launch"); m.loot(x - o * 2, G + 1, z + 1, "industrial");
    }

    /** Depósito pequeño sobre patas que se abren hacia abajo. */
    private void legged(int x, int z) {
        for (int k = 0; k < 8; k++) {
            double t = k * Math.PI / 4;
            line(x + (int) Math.round(6.6 * Math.cos(t)), G + 1, z + (int) Math.round(6.6 * Math.sin(t)), x + (int) Math.round(3.4 * Math.cos(t)), G + 9, z + (int) Math.round(3.4 * Math.sin(t)), dark);
        }
        for (int a = -5; a <= 5; a++) for (int b = -5; b <= 5; b++) {
            double d = Math.hypot(a, b);
            if (d <= 4.6) v.set(x + a, G + 9, z + b, IRON);
            if (d <= 3.7) { for (int y = G + 10; y <= G + 18; y++) v.set(x + a, y, z + b, y == G + 14 ? B.s("light_gray_concrete") : silo.at(s, x + a, y, z + b)); if (d <= 2.4) v.set(x + a, G + 19, z + b, silo.at(s, a, 0, b)); }
            if (d > 4.1 && d < 5.2 && Math.abs(b) > 0) v.set(x + a, G + 5, z + b, v.empty(x + a, G + 5, z + b) ? B.s(IRON) : v.get(x + a, G + 5, z + b));
        }
        v.fill(x, G + 1, z, x, G + 8, z, pipe, s); v.fill(x, G + 20, z, x, G + 21, z, IRON);
        edge(x - 5, z - 5, x + 5, z + 5, G + 9);
        for (int y = G + 1; y <= G + 9; y++) { v.set(x + 5, y, z, IRON); v.set(x + 6, y, z, LADDER.replace("%s", "east")); }
        loot(x + 1, G, z + 2, "industrial");
    }

    /** Tanques blancos tumbados, en fila, sobre cunas. */
    private void bullets() {
        for (int i = 0; i < 5; i++) {
            int z = 54 + i * 7, y = G + 4;
            for (int k = 0; k < 13; k++) for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) if (a * a + b * b <= (k == 0 || k == 12 ? 2 : 5)) v.set(77 + k, y + a, z + b, k % 6 == 3 ? B.s("light_gray_concrete") : silo.at(s, k, a, z + b));
            for (int k : new int[]{3, 9}) v.fill(77 + k, G + 1, z - 1, 77 + k, G + 2, z + 1, "gray_concrete");
            v.set(76, y, z, IRON); v.fill(75, G + 1, z, 75, y, z, pipe, s); v.set(83, y + 3, z, "create:fluid_valve[axis=x]|lever[face=floor]");
        }
        v.fill(75, G + 1, 54, 75, G + 1, 82, pipe, s);
        for (int z : new int[]{57, 71}) v.fill(75, G + 1, z, 75, G + 1, z + 1, B.AIR);
        loot(83, G, 64, "industrial");
    }

    /** Tuberías sobre pórticos, de los depósitos a la torre. */
    private void rack() {
        int y = G + 6;
        for (int o = 0; o < 2; o++) {
            v.fill(CX + 1, y + o, 40 - o, CX + 1, y + o, 44 + o, pipe, s); v.fill(CX + 1, y + o, 44 + o, 71 - o * 2, y + o, 44 + o, pipe, s);
            v.fill(71 - o * 2, y + o, 44 + o, 71 - o * 2, y + o, 79 + o, pipe, s); v.fill(X1 + 1, y + o, 79 + o, 71 - o * 2, y + o, 79 + o, pipe, s);
            v.fill(X1 + 1, y + o, 79 + o, X1 + 1, LINK - 2, 79 + o, pipe, s);
        }
        v.fill(CX + 1, G + 5, 40, CX + 1, y, 40, pipe, s);
        for (int z = 46; z <= 78; z += 8) for (int x : new int[]{68, 72}) { v.fill(x, G + 1, z, x, y - 1, z, IRON); v.fill(68, y - 1, z, 72, y - 1, z, IRON); }
        for (int x : new int[]{55, 63}) { v.fill(x, G + 1, 44, x, y - 1, 44, IRON); v.set(x, y - 1, 45, IRON); v.set(x, y, 45, IRON); }
        for (int k = 0; k < 4; k++) v.set(X1 + 1, G + 15 + k * 10, 79, IRON);
    }

    /* ---------- caseta y patio ---------- */

    /** Caseta de control de 17x15: sala de mandos con ventanal hacia el cohete, servidores y oficina. */
    private void hut(int x, int z) {
        int x1 = x + 16, z1 = z + 14, y = G;
        v.fill(x, y, z, x1, y, z1, "gray_concrete"); v.fill(x + 1, y + 1, z + 1, x1 - 1, y + 5, z1 - 1, B.AIR);
        v.walls(x, y + 1, z, x1, y + 5, z1, B.mix("white_concrete*5,light_gray_concrete*2,white_terracotta"), s); v.fill(x, y + 6, z, x1, y + 6, z1, B.mix("gray_concrete*5,light_gray_concrete"), s);
        v.walls(x, y + 5, z, x1, y + 5, z1, B.mix("cyan_concrete*3,cyan_terracotta"), s);
        v.fill(x + 1, y + 1, z + 7, x1 - 1, y + 5, z + 7, "light_gray_concrete"); v.fill(x + 8, y + 1, z + 1, x + 8, y + 5, z + 6, "light_gray_concrete");
        for (int a = x + 6; a < x1 - 1; a++) v.fill(a, y + 2, z1, a, y + 3, z1, r.chance(.25) ? "air" : GLASS);
        for (int c = z + 9; c < z1 - 1; c++) v.fill(x1, y + 2, c, x1, y + 3, c, r.chance(.25) ? "air" : GLASS);
        for (int a : new int[]{x + 3, x + 4, x + 11, x + 12}) v.fill(a, y + 2, z, a, y + 3, z, GLASS);
        v.door(x + 3, y + 1, z1, "createdeco:industrial_iron_door|spruce_door", SO, true, false); m.keepOpen(x + 3, z1);
        for (int a : new int[]{x + 4, x + 12}) { v.door(a, y + 1, z + 7, "createdeco:industrial_iron_door|spruce_door", SO, true, false); m.keepOpen(a, z + 7); }
        for (int a = x + 7; a < x1 - 1; a++) { v.set(a, y + 1, z1 - 2, a % 3 == 0 ? IRON : "gray_concrete"); v.set(a, y + 2, z1 - 2, a % 3 == 0 ? "lever[face=floor]" : a % 3 == 1 ? "stone_button[face=floor]" : "daylight_detector"); if (a % 3 == 1) m.chair(a, y + 1, z1 - 3, SO); }
        m.furnish("server", x + 1, z + 1, x + 7, z + 6, y + 1, 5); m.furnish("office", x + 9, z + 1, x1 - 1, z + 6, y + 1, 5);
        v.fill(x + 4, y + 1, z + 6, x + 4, y + 2, z + 6, B.AIR); v.fill(x + 12, y + 1, z + 6, x + 12, y + 2, z + 6, B.AIR);
        m.loot(x1 - 1, y + 1, z + 8, "launch"); m.loot(x + 1, y + 1, z + 8, "electronics"); mob(x + 6, y, z + 9);
        for (int a : new int[]{x + 4, x + 12}) lamp(a, y + 5, z + 10, "down");
        // azotea: aire, parabólica y mástil
        v.fill(x + 2, y + 7, z + 2, x + 5, y + 8, z + 5, B.mix("light_gray_concrete*3,white_concrete"), s);
        v.fill(x + 12, y + 7, z + 4, x + 12, y + 9, z + 4, IRON); for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) if (a * a + b * b < 6) v.set(x + 13 + (a * a + b * b < 3 ? 0 : 1), y + 10 + a, z + 4 + b, "smooth_quartz");
        v.fill(x + 13, y + 9, z + 4, x + 13, y + 10, z + 4, "smooth_quartz");
        v.fill(x + 2, y + 7, z + 12, x + 2, y + 15, z + 12, "polished_deepslate_wall"); v.set(x + 2, y + 16, z + 12, "lightning_rod");
        for (int h = y + 1; h <= y + 6; h++) v.set(x - 1, h, z + 5, LADDER.replace("%s", "west"));
        edge(x, z, x1, z1, y + 6);
    }

    private void yard() {
        stack(74, 6, 2, 3, .9, "industrial", "storage", "launch", "tools");
        stack(74, 24, 3, 2, .85, "storage", "launch", "industrial", "food");
        stack(40, 98, 1, 2, .7, "industrial", "tools", "storage");
        mob(84, G, 19);
        for (int[] q : new int[][]{{35, 48}, {36, 88}, {68, 90}, {73, 48}, {34, 4}}) mast(q[0], q[1]);
        for (int[] q : new int[][]{{22, 30}, {22, 64}, {33, 66}, {33, 20}, {22, 84}}) Works.lamp(v, q[0], G + 1, q[1], 6, r.chance(.4));
        for (int k = 0; k < 16; k++) { int x = r.i(34, 94), z = r.i(44, 92); if (Math.hypot(x - CX, z - CZ) > 13 && (Math.abs(x - CX) > 9 || Math.abs(z - TZ) > 9) && Works.room(v, x, G + 1, z)) v.set(x, G + 1, z, r.pick("barrel", "create:fluid_tank|cauldron", "red_concrete", "scaffolding", "create:cardboard_block|composter", "orange_concrete")); }
    }

    /** Contenedores apilados en dos columnas; solo se abren los de abajo, que son los que se alcanzan. */
    private void stack(int x, int z, int nz, int top, double fill, String... tables) {
        for (int a = 0; a < 2; a++) for (int b = 0; b < nz; b++) for (int k = 0; k < top && r.chance(k == 0 ? fill : fill * .7); k++)
            Works.container(v, m, x + a * 11, G + 1 + k * 4, z + b * 4, 9, true, r.pick(Works.PAINT), k == 0 && r.chance(.65), r.pick(tables));
    }

    /** Poste de focos que miran al cohete. */
    private void mast(int x, int z) {
        v.fill(x, G + 1, z, x, G + 2, z, "gray_concrete"); v.fill(x, G + 3, z, x, G + 17, z, "polished_deepslate_wall");
        boolean lit = r.chance(.5); int d = z < CZ ? 1 : -1;
        for (int h : new int[]{15, 17}) for (int a = -2; a <= 2; a++) { v.set(x + a, G + h, z, IRON); if (a != 0) v.set(x + a, G + h, z + d, "createdeco:yellow_industrial_iron_lamp[facing=" + (d > 0 ? "south" : "north") + ",lit=" + lit + "]|redstone_lamp"); }
    }

    /* ---------- desgaste ---------- */

    /** Chorretones de óxido y paneles caídos del casco y de los depósitos; las chapas quedan al pie. */
    private void wear() {
        Rand q = r.fork(12);
        for (int k = 0; k < 2; k++) { // dos franjas de óxido, cada una de un color y sin cortes
            double t = q.d() * 2 * Math.PI; int y = G + (k == 0 ? q.i(30, 35) : q.i(70, 78)), n = q.i(7, 12), a = (int) Math.round(4 * Math.cos(t)), b = (int) Math.round(4 * Math.sin(t));
            for (int i = 0; i < n; i++) if (v.solid(CX + a, y - i, CZ + b) && B.key(v.get(CX + a, y - i, CZ + b)).contains("iron")) v.set(CX + a, y - i, CZ + b, i < n - 3 ? "light_gray_terracotta" : "light_gray_concrete");
        }
        for (int k = 0; k < 1; k++) { // un panel que falta en la primera etapa: se ve la estructura
            double t = q.d() * 2 * Math.PI; int y = G + q.i(15, 45);
            for (int i = 0; i < 4; i++) for (int j = 0; j < 3; j++) { int a = (int) Math.round(4.2 * Math.cos(t + j * .24)), b = (int) Math.round(4.2 * Math.sin(t + j * .24)); if (hull(a, y + i, b) && q.chance(.85)) v.set(CX + a, y + i, CZ + b, (i & 1) == 0 ? "polished_deepslate" : "black_concrete"); }
        }
        for (int k = 0; k < 22; k++) { double t = q.d() * 2 * Math.PI, d = 11.5 + 7 * q.d(); int x = CX + (int) (d * Math.cos(t)), z = CZ + (int) (d * Math.sin(t)); if (Works.room(v, x, G + 1, z)) v.set(x, G + 1, z, q.pick("light_gray_concrete", "iron_trapdoor", "createdeco:iron_sheet_metal|iron_block", "smooth_stone_slab", "iron_trapdoor")); }
        for (int i = 0; i < 8; i++) for (int o : new int[]{-1, 1}) for (int k = q.i(1, 2); k > 0; k--) { // chorretones desde la tapa de los depósitos
            int x = (i < 4 ? 44 : 56) + 4 * o, z = 6 + i % 4 * 11 + q.i(-2, 2), n = q.i(5, 15); String c = q.pick("light_gray_concrete", "light_gray_concrete", "light_gray_terracotta");
            for (int y = TANK - 1; y > TANK - 1 - n; y--) if (v.solid(x, y, z) && B.key(v.get(x, y, z)).equals("white_concrete")) v.set(x, y, z, c);
        }
    }
}
