package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Módulos pequeños de la base submarina y su acceso desde la superficie. La capa G es el suelo de los túneles; lo de fuera queda sin definir, que es agua.
 * Cada módulo declara primero su casco macizo; el interior es lo que tiene casco por los seis lados, así que el aire nunca toca el mar. Las medidas de las ayudas
 * (x, z) se cuentan desde el centro, y la altura desde el suelo. Reactor, almacén y camarotes están en {@link SeaPodsTech}; hangar y mirador, en {@link SeaPodsDock}.
 */
public class SeaPods {
    /** Lado, capas bajo el suelo y sobre él. Las bocas de los túneles van en el centro de cada lado. */
    public static final int S = 30, G = 10, H = 19;
    /** Pilares, {x, z, lado}: van en el volumen desde la capa 0 y siguen por debajo hasta el fondo. BELLY = capa más baja del casco respecto a G. */
    public static final int[][] LEGS = {{6, 6, 4}, {21, 6, 4}, {6, 21, 4}, {21, 21, 4}};
    public static final int BELLY = -4;
    public static final String LEG_MIX = "smooth_stone*14,andesite";
    /** Lado del volumen del acceso: el tubo mide 5x5 y la boya, todo. */
    public static final int SHAFT = 13;
    static final int C = 15;
    static final String WALL = "light_gray_concrete*24,andesite", ROOF = "smooth_stone*14,polished_diorite*2,light_gray_concrete", TRIM = "gray_concrete", FLOOR = "smooth_stone*9,polished_andesite",
            METAL = "create:industrial_iron_block|iron_block", GLASS = "light_blue_stained_glass*4,cyan_stained_glass", IRON = "iron_block", FRAME = "polished_deepslate", JOINT = "polished_andesite", GREEN = "mossy_cobblestone*2,moss_block*2,mossy_stone_bricks,tuff";
    private static final String[] TONE = {WALL, "light_gray_concrete*18,tuff*2", "light_gray_concrete*9,polished_andesite*6,andesite", "polished_andesite*16,light_gray_concrete*2,andesite", "light_gray_concrete*20,polished_andesite*2"};

    public enum Kind { GREENHOUSE, LAB, QUARTERS, DOCK, REACTOR, STORE, OBSERVATORY }

    final Vox v = new Vox(S, G + H, S, G);
    final Rand r;
    final long s;
    final Rooms m;
    final boolean[] ports;
    /** Celdas del casco, y las que las bocas de túnel han abierto en él. */
    final boolean[] hull = new boolean[S * S * (G + H)], open = new boolean[S * S * (G + H)];
    /** Piscina de inmersión, abierta al mar por abajo: {medio largo, medio ancho}, o null. */
    int[] pool;

    /** Estado: 0 = como salga, -1 = seco seguro, 1 = roto e inundado, 2 = reventado. */
    int bust;

    /** ports: norte, este, sur y oeste; con boca de túnel o cerrado. */
    public static Vox make(Kind k, boolean[] ports, long seed, Theme th) { return make(k, ports, seed, th, 0); }

    public static Vox make(Kind k, boolean[] ports, long seed, Theme th, int bust) {
        SeaPods p = switch (k) { case REACTOR, STORE, QUARTERS -> new SeaPodsTech(ports, seed); case DOCK, OBSERVATORY -> new SeaPodsDock(ports, seed); default -> new SeaPods(ports, seed); };
        p.bust = bust;
        Vox v = p.build(k);
        flat(v);
        return v;
    }

    SeaPods(boolean[] ports, long seed) { this.ports = ports; r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); m.mess = .6; }

    Vox build(Kind k) {
        switch (k) {
            case GREENHOUSE -> greenhouse();
            default -> lab();
        }
        return finish(k != Kind.DOCK || bust > 0);
    }

    /** Cambia por bloques planos los que se salen de su cubo: pegados entre sí, sus texturas se pelean por estar delante. Son el casco de tren de Create Deco y los engranajes que tocan un bloque entero. */
    static void flat(Vox v) {
        for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
            BlockState b = v.get(x, y, z);
            if (b == null || b.isAir()) continue;
            String k = B.key(b);
            boolean wheel = false;
            if (k.endsWith("cogwheel")) for (Direction d : Direction.values()) wheel |= full(v.get(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ()));
            if (wheel || k.endsWith("_hull")) v.set(x, y, z, wheel ? "create:andesite_casing|smooth_stone" : METAL);
        }
    }

    /** Último paso de todos: pilares, repaso del casco y, si puede hundirse, quizá inundado. */
    Vox finish(boolean sinks) {
        legs();
        seal();
        return sinks ? sink() : v;
    }

    /** Algunos de los que tienen una sola boca están inundados: por ellos no pasa ningún camino. */
    Vox sink() {
        int n = 0;
        for (boolean b : ports) if (b) n++;
        if (bust > 0 || bust == 0 && n == 1 && r.fork(9).chance(.3)) flood();
        return v;
    }

    /* ---------- casco ---------- */

    /** Forma del casco: x, z desde el centro; y desde G. */
    interface Shape { boolean in(double dx, int y, double dz); }

    static double oct(double x, double z) { x = Math.abs(x); z = Math.abs(z); return Math.max(Math.max(x, z), (x + z) * .72); }

    /** Rectángulo de medio largo a y medio ancho c con las esquinas en bisel de b: dentro si es <= 0. */
    static double box(double x, double z, double a, double c, double b) { x = Math.abs(x) - a; z = Math.abs(z) - c; return Math.max(Math.max(x, z), x + z + b); }

    static int i(int x, int y, int z) { return (y * S + z) * S + x; }

    boolean at(int x, int y, int z) { return v.in(x, y, z) && hull[i(x, y, z)]; }

    void hull(Shape f) { for (int y = 0; y < G + H; y++) for (int z = 0; z < S; z++) for (int x = 0; x < S; x++) if (f.in(x - C, y - G, z - C)) hull[i(x, y, z)] = true; }

    /** ¿Interior del casco? Con sus seis vecinas dentro, así el aire nunca queda junto al agua. */
    boolean inner(int x, int y, int z) { return y > G && at(x, y, z) && at(x - 1, y, z) && at(x + 1, y, z) && at(x, y, z - 1) && at(x, y, z + 1) && at(x, y + 1, z) && at(x, y - 1, z); }

    /** Pone el casco y vacía el interior; de roof (respecto a G) hacia arriba, lo que mira al cielo lleva el tono claro de las cubiertas. */
    void shell(int roof) {
        for (int y = 0; y < G + H; y++) for (int z = 0; z < S; z++) for (int x = 0; x < S; x++) if (at(x, y, z))
            v.set(x, y, z, inner(x, y, z) ? B.AIR : y == G && inner(x, y + 1, z) ? B.mix(FLOOR).at(s, x, y, z) : skin(x, y, z, y >= G + roof && !at(x, y + 1, z)));
    }

    /** Hormigón por paños de encofrado con la junta marcada, y verdín por zonas hacia abajo, como en la principal. */
    BlockState skin(int x, int y, int z, boolean roof) {
        if (roof) return B.mix(ROOF).at(s, x, y, z);
        int h = y - G + 40;
        double wet = Noise.n3(s ^ 11, x * .16, y * .22, z * .16) - .03 * (y - G);
        if (wet > .84 && Rand.at(s ^ 12, x, y, z) < .55) return B.mix(GREEN).at(s, x, y, z);
        if (h % 4 == 0 && Rand.at(s ^ 13, x, y, z) < .8) return B.s(JOINT);
        return B.mix(TONE[(int) (Rand.at(s ^ 14, h / 4, x / 6 + z / 6 * 37, 0) * TONE.length)]).at(s, x, y, z);
    }

    /** Une por caras los escalones de cúpulas y cubiertas, que solo se tocan en diagonal: rellena por dentro el rincón bajo cada uno con lo mismo que lleva al lado. */
    void join() {
        java.util.Map<Integer, BlockState> add = new java.util.HashMap<>();
        for (int y = G + 2; y < G + H; y++) for (int z = 1; z < S - 1; z++) for (int x = 1; x < S - 1; x++) {
            if (!at(x, y, z) || inner(x, y, z) || !inner(x, y - 1, z)) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int a = x + d.getStepX(), c = z + d.getStepZ();
                if (!at(a, y, c) && at(a, y - 1, c) && !inner(a, y - 1, c)) { add.put(i(x, y - 1, z), v.get(a, y - 1, c)); break; }
            }
        }
        add.forEach((k, b) -> v.set(k % S, k / S / S, k / S % S, b));
    }

    /** Bocas de túnel: vestíbulo de 5x5 del casco al borde de la caja, con marco. */
    void doors() { for (int k = 0; k < 4; k++) if (ports[k]) mouth(k); }

    static Direction side(int k) { return Direction.from2DDataValue(k + 2 & 3); }

    /** Celdas del centro al borde por ese lado. */
    static int reach(int k) { return k == 0 || k == 3 ? C : S - 1 - C; }

    private void mouth(int k) {
        Direction d = side(k), l = d.getClockWise();
        for (int n = reach(k), t = n; t >= 0; t--) {
            int x = C + d.getStepX() * t, z = C + d.getStepZ() * t;
            boolean in = true;
            for (int i = -1; i <= 1; i++) for (int h = 1; h < 4; h++) in &= inner(x + l.getStepX() * i, G + h, z + l.getStepZ() * i);
            if (in) return;
            int wide = t > n - 2 ? 3 : 2;
            for (int i = -wide; i <= wide; i++) for (int h = -1; h <= wide + 2; h++) {
                int a = x + l.getStepX() * i, c = z + l.getStepZ() * i;
                if (Math.abs(i) < 2 && h > 0 && h < 4) { v.set(a, G + h, c, B.AIR); open[i(a, G + h, c)] = true; m.keepOpen(a, c); continue; }
                if (Math.abs(i) == wide && (h == wide + 2 || h == -1) || inner(a, G + h, c)) continue; // sin esquinas, y sin tapar el interior
                v.set(a, G + h, c, h == 0 && Math.abs(i) < 2 ? B.mix(FLOOR).at(s, a, h, c) : wide == 3 ? B.s(METAL) : i == 0 && h == 4 && (n - t) % 4 == 3 ? B.s("sea_lantern") : skin(a, G + h, c, false));
            }
        }
    }

    /** Pilares lisos y rectos, prolongados hasta topar con el casco, con capitel en las tres últimas capas. */
    void legs() {
        for (int[] l : LEGS) for (int x = l[0] - 1; x <= l[0] + l[2]; x++) for (int z = l[1] - 1; z <= l[1] + l[2]; z++) {
            boolean in = x >= l[0] && z >= l[1] && x < l[0] + l[2] && z < l[1] + l[2];
            int up = 0; while (up < G && !at(x, up, z)) up++;
            for (int y = in ? 0 : G + BELLY - 1; y < up; y++) if (v.get(x, y, z) == null) v.set(x, y, z, B.mix(LEG_MIX).at(s, x, y, z));
        }
    }

    public static boolean full(BlockState b) { return b != null && !b.isAir() && b.getFluidState().isEmpty() && b.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO); }

    /** Repaso del casco: lo que una escalera o un mueble haya abierto en él vuelve a ser macizo. */
    void seal() {
        for (int y = 0; y < G + H; y++) for (int z = 0; z < S; z++) for (int x = 0; x < S; x++)
            if (at(x, y, z) && !inner(x, y, z) && !open[i(x, y, z)] && !full(v.get(x, y, z)) && !(pool != null && y <= G && Math.abs(x - C) <= pool[0] && Math.abs(z - C) <= pool[1])) v.set(x, y, z, skin(x, y, z, false));
    }

    /** Inundado: el mar entró por uno o varios boquetes y una compuerta cerrada, con ojo de buey, aísla cada boca. */
    private void flood() {
        BlockState water = Blocks.WATER.defaultBlockState();
        for (int k = 0; k < 4; k++) if (ports[k]) {
            Direction d = side(k), l = d.getClockWise();
            for (int i = -1; i <= 1; i++) for (int h = 1; h < 4; h++) for (int t = reach(k) - 2, e = t; e >= 0; e--) {
                int x = C + d.getStepX() * e + l.getStepX() * i, z = C + d.getStepZ() * e + l.getStepZ() * i;
                if (e == t) v.set(x, G + h, z, i == 0 && h == 2 ? "light_blue_stained_glass" : h == 2 ? "yellow_concrete" : IRON);
                else if (open[i(x, G + h, z)]) v.set(x, G + h, z, water);
            }
        }
        for (int y = 0; y < G + H; y++) for (int z = 0; z < S; z++) for (int x = 0; x < S; x++) {
            BlockState b = v.get(x, y, z);
            if (!at(x, y, z) || open[i(x, y, z)] || b == null) continue;
            if (b.hasProperty(BlockStateProperties.WATERLOGGED)) v.set(x, y, z, b.setValue(BlockStateProperties.WATERLOGGED, true));
            else if (!full(b) && !b.is(Blocks.SPAWNER) && b.getFluidState().isEmpty()) v.set(x, y, z, water);
        }
        int side = r.fork(10).i(4);
        for (int k = 0; k < (bust < 2 ? Math.max(1, bust * 2) : 3); k++) breach(Math.toRadians(45 + 90 * (side + k * (bust == 1 ? 2 : 1))), bust > 0 ? 7 : 4.4);
        if (bust > 0) crown();
        loose(v, LEGS[0][0], LEGS[0][1], null);
    }

    /** Boquete en una esquina, lejos de las bocas. */
    private void breach(double a, double size) {
        BlockState water = Blocks.WATER.defaultBlockState();
        for (int y = 1; y < (bust > 0 ? 11 : 8); y++) for (int z = -C; z < C; z++) for (int x = -C; x < C; x++) if (at(C + x, G + y, C + z) && !inner(C + x, G + y, C + z)) {
            double b = Math.atan2(z, x) - a, e = Math.abs(Math.atan2(Math.sin(b), Math.cos(b))) * 11;
            if (Math.hypot(e, y - 3) + Noise.n3(s ^ 31, x * .5, y * .5, z * .5) * 2 < size) put(x, y, z, water);
        }
    }

    /** La cubierta, desfondada: en los reventados, casi entera. Las luces de dentro se apagan. */
    private void crown() {
        BlockState water = Blocks.WATER.defaultBlockState();
        Rand q = r.fork(12);
        double cx = q.d(-4, 4), cz = q.d(-4, 4), size = bust > 1 ? 11 : 6;
        for (int y = 0; y < G + H; y++) for (int z = 0; z < S; z++) for (int x = 0; x < S; x++) {
            BlockState b = v.get(x, y, z);
            if (b == null || !at(x, y, z)) continue;
            if (y > G + 6 && !inner(x, y, z) && Math.hypot(x - C - cx, z - C - cz) + Noise.n3(s ^ 33, x * .4, y * .4, z * .4) * 5 < size) v.set(x, y, z, water);
            else if (b.is(Blocks.SEA_LANTERN) && Rand.at(s ^ 34, x, y, z) < .8) v.set(x, y, z, "dark_prismarine");
        }
    }

    /** Dice si en esa celda hay que dejar las cosas como están. */
    interface Keep { boolean at(int x, int y, int z); }

    /** Quita lo que ha quedado sin tocar el resto; se cuenta desde el pilar que pasa por (x0, z0) en la capa 0. */
    static void loose(Vox v, int x0, int z0, Keep keep) {
        int w = v.sx, layer = v.sx * v.sz, all = layer * v.sy, n = 0;
        boolean[] ok = new boolean[all];
        int[] todo = new int[all];
        todo[n++] = z0 * w + x0; ok[todo[0]] = true;
        while (n > 0) {
            int q = todo[--n], y = q / layer, z = q % layer / w, x = q % w;
            for (Direction d : Direction.values()) {
                int a = x + d.getStepX(), b = y + d.getStepY(), c = z + d.getStepZ(), k = b * layer + c * w + a;
                if (!v.in(a, b, c) || ok[k] || !thing(v.get(a, b, c))) continue;
                ok[k] = true; todo[n++] = k;
            }
        }
        for (int k = 0; k < all; k++) {
            int y = k / layer, z = k % layer / w, x = k % w;
            if (!ok[k] && thing(v.get(x, y, z)) && (keep == null || !keep.at(x, y, z))) v.set(x, y, z, Blocks.WATER.defaultBlockState());
        }
    }

    private static boolean thing(BlockState b) { return b != null && !b.isAir() && !b.is(Blocks.WATER); }

    /* ---------- ayudas para el interior: x, z desde el centro; y desde el suelo ---------- */

    boolean room(int x, int y, int z) { return inner(C + x, G + y, C + z); }

    void put(int x, int y, int z, String b) { v.set(C + x, G + y, C + z, b); }

    void put(int x, int y, int z, BlockState b) { v.set(C + x, G + y, C + z, b); }

    boolean empty(int x, int y, int z) { return v.empty(C + x, G + y, C + z); }

    /** ¿Cae en el paso que va de una boca al centro? w = medio ancho. */
    boolean lane(int x, int z, int w) { return Math.abs(x) <= w && (z < 0 ? ports[0] : ports[2]) || Math.abs(z) <= w && (x > 0 ? ports[1] : ports[3]); }

    /** Qué va en una celda: 0 = nada, 1 = cristal o suelo, 2 = montante. */
    interface Pane { int at(int x, int z); }

    /** Ventanas en la pared exterior, de y0 a y1. */
    void windows(int y0, int y1, Pane p) {
        for (int z = 1; z < S - 1; z++) for (int x = 1; x < S - 1; x++) {
            int k = p.at(x - C, z - C);
            if (k == 0) continue;
            boolean dead = Rand.at(s ^ 21, x / 5, y0, z / 5) < .1;
            for (int y = G + y0; y <= G + y1; y++) {
                if (!at(x, y, z) || inner(x, y, z) || open[i(x, y, z)]) continue;
                boolean wall = false;
                for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) wall |= inner(x + a, y, z + b);
                if (wall) v.set(x, y, z, k == 2 ? B.s(FRAME) : dead ? B.s("gray_stained_glass") : B.mix(GLASS).at(s ^ 22, x, y, z));
            }
        }
    }

    /** Focos encastrados en el techo que haya sobre la capa y, cada step bloques; alguno, fundido. */
    void lights(int y, int step, double lit) {
        for (int z = 1 - C; z < C; z++) for (int x = 1 - C; x < C; x++) {
            if (Math.floorMod(x + step / 2, step) != 0 || Math.floorMod(z + step / 2, step) != 0 || !room(x, y, z) || !empty(x, y, z)) continue;
            int h = y; while (h < H - 1 && empty(x, h, z)) h++;
            if (v.solid(C + x, G + h, C + z)) put(x, h, z, Rand.at(s ^ 23, x, h, z) < lit ? "sea_lantern" : "dark_prismarine");
        }
    }

    /** Forjado de una planta alta donde p no da 0. */
    void deck(int y, Pane p) { for (int z = -C; z < C; z++) for (int x = -C; x < C; x++) if (room(x, y, z) && p.at(x, z) != 0) put(x, y, z, B.mix(FLOOR).at(s, x, y, z)); }

    /** Barandilla en los bordes de la planta que pisa la capa y. */
    void rail(int y) { Works.edge(v, 1, 1, S - 2, S - 2, G + y + 1); }

    /** Tabique de y0 a y1 entre dos puntos, solo en el interior; door = primera celda de un hueco de 2x3, o 99. */
    void wall(int x0, int z0, int x1, int z1, int y0, int y1, String mix, int door) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = y0; y <= y1; y++) {
            int k = x0 == x1 ? z : x;
            if (!room(x, y, z)) continue;
            if (k >= door && k < door + 2 && y < y0 + 3) { put(x, y, z, B.AIR); m.keepOpen(C + x, C + z); } else put(x, y, z, B.mix(mix).at(s, x, y, z));
        }
    }

    void furnish(String t, int x0, int z0, int x1, int z1, int y, int h) { m.furnish(t, C + x0, C + z0, C + x1, C + z1, G + y, h); }

    /** Primera celda libre y con suelo cerca de ese punto, fuera de los pasos; null si no hay. */
    int[] spot(int x, int y, int z) {
        for (int d = 0; d < 4; d++) for (int a = -d; a <= d; a++) for (int b = -d; b <= d; b++)
            if (Math.max(Math.abs(a), Math.abs(b)) == d && room(x + a, y, z + b) && empty(x + a, y, z + b) && v.solid(C + x + a, G + y - 1, C + z + b) && !lane(x + a, z + b, 1)) return new int[]{x + a, z + b};
        return null;
    }

    void loot(int x, int y, int z, String table) { int[] q = spot(x, y, z); if (q != null) m.loot(C + q[0], G + y, C + q[1], table); }

    void mobs(int x, int y, int z, Mobs.Kind k) { int[] q = spot(x, y, z); if (q != null) m.spawner(C + q[0], G + y, C + q[1], k); }

    void near(int x, int y, int z, String b) { int[] q = spot(x, y, z); if (q != null) put(q[0], y, q[1], b); }

    /* ---------- módulos ---------- */

    /** Invernadero: tambor bajo de hormigón con una cúpula entera de cristal sobre nervios. Bancales, huerto y un árbol que ya toca el techo. */
    private void greenhouse() {
        hull((x, y, z) -> {
            double d = Math.hypot(x, z);
            return y >= BELLY && (y < 0 ? d <= 13.4 + y * .7 : y < 3 ? d <= 13.4 : y <= 15 && d <= Math.sqrt(Math.max(0, 13.4 * 13.4 - (y - 2.) * (y - 2.) * 1.02)));
        });
        shell(99);
        doors();
        for (int y = 2; y <= 15; y++) for (int z = -C; z < C; z++) for (int x = -C; x < C; x++) {
            if (!at(C + x, G + y, C + z) || room(x, y, z) || open[i(C + x, G + y, C + z)] || lane(x, z, 2) && y < 5 && Math.hypot(x, z) > 11) continue;
            double d = Math.hypot(x, z), a = Math.toDegrees(Math.atan2(z, x)) + 367.5;
            int n = y < 11 ? 30 : 60; // doce nervios que arriba se quedan en seis, un anillo y la clave
            boolean rib = Math.min(a % n, n - a % n) * Math.PI / 180 * d < .62 || y == 8 && !at(C + x, G + 9, C + z) || y > 13 && d < 4;
            put(x, y, z, y == 2 ? B.s(JOINT) : rib ? B.s("smooth_stone") : B.s(Rand.at(s ^ 22, (int) (a / 30), y / 8, 0) < .3 ? "glass" : "light_blue_stained_glass"));
        }
        join();
        Rand q = r.fork(41);
        // bancales entre los pasillos en cruz: dos de cultivo, uno de huerto y uno que se ha asilvestrado
        int turn = q.i(4);
        for (int k = 0; k < 4; k++) {
            int sx = k % 2 == 0 ? -1 : 1, sz = k < 2 ? -1 : 1, type = k + turn & 3;
            String crop = type == 0 ? q.pick("wheat[age=7]*4,wheat[age=4]*2,air", "beetroots[age=3]*4,beetroots[age=1]*2,air") : q.pick("carrots[age=7]*4,carrots[age=3]*2,air", "potatoes[age=7]*4,potatoes[age=5]*2,air"), fruit = q.pick("pumpkin,pumpkin_stem[age=7]*3,air*2", "melon,melon_stem[age=7]*3,air*2");
            for (int a = 3; a < 13; a++) for (int b = 3; b < 13; b++) {
                int x = a * sx, z = b * sz;
                if (!bed(a, b) || !room(x, 1, z)) continue;
                if (!bed(a - 1, b) || !bed(a, b - 1) || !bed(a + 1, b) || !bed(a, b + 1)) { put(x, 1, z, "stripped_spruce_log[axis=y]"); continue; }
                boolean field = type < 2;
                if (field && a == 6 && b % 3 == 0) { put(x, 1, z, "water"); continue; } // riego
                put(x, 1, z, field ? "farmland[moisture=7]" : type == 2 ? "grass_block" : q.chance(.5) ? "moss_block" : "podzol");
                put(x, 2, z, field ? B.mix(a > 6 && type == 1 ? fruit : crop).get(q) : B.s(type == 2 ? q.pick("short_grass", "fern", "poppy", "dandelion", "sweet_berry_bush[age=3]", "air") : q.pick("fern", "azalea", "flowering_azalea", "moss_carpet", "short_grass", "air")));
            }
            if (type > 1) tree(q, 7 * sx, 2, 6 * sz, 3 + q.i(2), 2.4, type == 2 ? "oak" : "azalea");
            // farola de cultivo: sin ella, a esta hondura no crecería nada
            int px = (type > 1 ? 4 : 7) * sx, pz = (type > 1 ? 8 : 5) * sz;
            for (int y = 1; y <= 5; y++) put(px, y, pz, y == 1 ? "stripped_spruce_log[axis=y]" : FRAME + "_wall");
            put(px, 6, pz, IRON);
            for (Direction d : Direction.Plane.HORIZONTAL) put(px + d.getStepX(), 6, pz + d.getStepZ(), "sea_lantern");
        }
        // el árbol del centro, en su alcorque
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if (Math.abs(x) + Math.abs(z) < 4) put(x, 1, z, Math.max(Math.abs(x), Math.abs(z)) == 2 ? "stripped_spruce_log[axis=y]" : "rooted_dirt");
        tree(q, 0, 2, 0, 7, 4.3, "oak");
        for (int k = 0; k < 40; k++) { int x = q.i(-11, 11), z = q.i(-11, 11); if (room(x, 1, z) && empty(x, 1, z)) put(x, 1, z, "moss_carpet"); }
        loot(-8, 1, -8, "farm"); loot(8, 1, 8, "food"); loot(11, 1, -4, "seabase"); loot(-11, 1, 4, "food");
        near(4, 1, -11, "composter[level=5]"); near(-4, 1, 11, "crafting_table"); near(-11, 1, -4, "water_cauldron[level=3]"); near(11, 1, 4, "composter[level=8]");
        mobs(-4, 1, -11, Mobs.Kind.WALKERS);
    }

    /** Bancal del invernadero, en un cuadrante. */
    private static boolean bed(int a, int b) { double d = Math.hypot(a, b); return a > 2 && b > 2 && d <= 10.4 && d >= 5; }

    /** Árbol de h de tronco y copa de radio c, recortada por el casco. */
    private void tree(Rand q, int x, int y, int z, int h, double c, String kind) {
        boolean az = kind.equals("azalea");
        for (int a = -5; a <= 5; a++) for (int b = -5; b <= 5; b++) for (int e = -3; e <= 4; e++)
            if (Math.sqrt(a * a + b * b + e * e * 1.9) < c - q.d() * .9 && room(x + a, y + h + e, z + b) && empty(x + a, y + h + e, z + b)) put(x + a, y + h + e, z + b, (az && q.chance(.3) ? "flowering_azalea" : kind) + "_leaves[persistent=true]");
        put(x, y - 1, z, "rooted_dirt");
        for (int k = 0; k <= h; k++) put(x, y + k, z, "oak_log[axis=y]");
    }

    /** Laboratorio: bloque ochavado con una torreta en tronco de pirámide, como las de la principal, que es el lucernario del patio central. */
    private void lab() {
        hull((x, y, z) -> y >= BELLY && y <= 16 && (y < 0 ? box(x, z, 13 + (y + 1) / 2, 13 + (y + 1) / 2, 6) <= 0 : y <= 5 ? box(x, z, 13, 13, 6) <= 0 : y == 6 ? box(x, z, 12, 12, 6) <= 0 : y == 7 ? box(x, z, 10, 10, 5) <= 0 : box(x, z, 8 - (y - 8) / 3, 8 - (y - 8) / 3, 1) <= 0));
        shell(5);
        doors();
        windows(2, 4, (x, z) -> { int k = Math.abs(x) > Math.abs(z) ? z : x; return lane(x, z, 3) || Math.abs(k) > 9 ? 0 : Math.floorMod(k, 4) == 3 ? 2 : 1; });
        windows(10, 11, (x, z) -> Math.min(Math.abs(x), Math.abs(z)) < 5 ? Math.floorMod(Math.min(Math.abs(x), Math.abs(z)), 3) == 2 ? 2 : 1 : 0);
        join();
        // patio y cuatro salas en las esquinas, con mampara de cristal al patio
        String quartz = "smooth_quartz*9,white_concrete*3";
        for (int k = 0; k < 4; k++) {
            int sx = k % 2 == 0 ? -1 : 1, sz = k < 2 ? -1 : 1;
            int x0 = sx < 0 ? -12 : 4, x1 = sx < 0 ? -4 : 12, z0 = sz < 0 ? -12 : 4, z1 = sz < 0 ? -4 : 12, wx = 4 * sx, wz = 4 * sz;
            wall(wx, z0, wx, z1, 1, 6, quartz, sz < 0 ? -8 : 7); wall(x0, wz, x1, wz, 1, 6, quartz, 99);
            for (int e = 6; e <= 10; e++) for (int y = 2; y <= 3; y++) if (room(e * sx, y, wz)) put(e * sx, y, wz, e % 4 == 2 ? "smooth_quartz" : "light_gray_stained_glass");
        }
        String[] use = {"lab", "surgery", "server", "lab"};
        int turn = r.fork(43).i(4);
        for (int k = 0; k < 4; k++) {
            int sx = k % 2 == 0 ? -1 : 1, sz = k < 2 ? -1 : 1, t = k + turn & 3;
            furnish(use[t], sx < 0 ? -11 : 5, sz < 0 ? -11 : 5, sx < 0 ? -5 : 11, sz < 0 ? -5 : 11, 1, 5);
            if (t == 3) { // sala de cuarentena: tanques de muestras rotos
                for (int e = 0; e < 2; e++) tank((6 + e * 3) * sx, 9 * sz, e == 0 ? "lime" : "green", e == 0);
                mobs(7 * sx, 1, 6 * sz, Mobs.Kind.INFECTED_LAB);
            } else loot(9 * sx, 1, 6 * sz, t == 1 ? "medicine" : t == 2 ? "seabase" : "lab");
        }
        // gran acuario de muestras bajo el lucernario
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if (Math.abs(x) + Math.abs(z) < 4) for (int y = 1; y <= 9; y++) {
            boolean in = Math.max(Math.abs(x), Math.abs(z)) < 2;
            put(x, y, z, y == 1 || y == 9 ? in && y == 9 ? "sea_lantern" : FRAME : !in ? Math.abs(x) + Math.abs(z) == 3 && y % 4 == 1 ? METAL : "light_blue_stained_glass" : y == 2 ? "sand" : "water");
        }
        for (int[] c : new int[][]{{-1, -1, 4}, {1, 0, 5}, {0, 1, 3}}) for (int y = 3; y < 3 + c[2]; y++) put(c[0], y, c[1], y == 2 + c[2] ? "kelp" : "kelp_plant");
        put(0, 3, 0, "brain_coral_block"); put(1, 3, -1, "sea_pickle[pickles=4,waterlogged=true]"); put(-1, 3, 1, "tube_coral_block");
        lights(1, 4, .85);
        loot(0, 1, -11, "lab"); loot(11, 1, 0, "seabase"); mobs(3, 1, 3, Mobs.Kind.WALKERS);
    }

    /** Tanque de muestras de un bloque de ancho, entero o reventado. */
    private void tank(int x, int z, String color, boolean whole) {
        if (!room(x, 1, z) || !room(x, 4, z)) return;
        put(x, 1, z, IRON);
        for (int y = 2; y <= 3; y++) put(x, y, z, whole || y == 2 ? color + "_stained_glass" : "air");
        put(x, 4, z, whole ? IRON : "air");
    }

    /* ---------- acceso desde la superficie ---------- */

    /** Tubo de cristal con escala de mano y descansillos, del suelo de la sala central a la boya. depth = capas de agua sobre la capa G. */
    public static Vox shaft(int depth, long seed) {
        int n = SHAFT, c = n / 2, deck = depth + 1;
        Vox v = new Vox(n, deck + 18, n, 0);
        Rand r = new Rand(seed).fork(21);
        long s = r.next();
        Rooms m = new Rooms(v, r.fork(1));
        B.Mix glass = B.mix(GLASS), white = B.mix("white_concrete*7,light_gray_concrete,calcite"), yellow = B.mix("yellow_concrete*8,yellow_terracotta");
        BlockState metal = B.s(METAL);
        // tubo
        for (int y = 0; y <= deck; y++) for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
            boolean in = Math.abs(a) < 2 && Math.abs(b) < 2, corner = Math.abs(a) == 2 && Math.abs(b) == 2, land = y == 0 || y == deck || y % 8 == 0 && deck - y > 4;
            BlockState q = in ? land ? a == 0 && b == 0 ? B.s("sea_lantern") : metal : B.AIR : corner || land || y % 8 == 4 || a == 0 && b == 2 ? metal : glass.at(s, a, y, b);
            v.set(c + a, y, c + b, q);
        }
        // salida a la sala central por tres lados
        for (int a = -1; a <= 1; a++) for (int y = 1; y <= 3; y++) { v.set(c + a, y, c - 2, B.AIR); v.set(c - 2, y, c + a, B.AIR); v.set(c + 2, y, c + a, B.AIR); }
        // casco de la boya, a franjas, y cubierta
        for (int y = depth - 3; y <= deck; y++) for (int a = -c; a <= c; a++) for (int b = -c; b <= c; b++) {
            double d = oct(a, b), R = y == depth - 3 ? 4 : y == depth - 2 ? 5 : 6;
            if (d > R || Math.abs(a) < 3 && Math.abs(b) < 3) continue;
            v.set(c + a, y, c + b, y == deck ? (d > 5 ? yellow : white).at(s, a, y, b) : (y == depth ? white : yellow).at(s, a, y, b));
        }
        // barandilla y escalas al agua a los dos lados
        for (int a = -c; a <= c; a++) for (int b = -c; b <= c; b++) if (oct(a, b) <= 6 && !(Math.abs(a) == 6 && Math.abs(b) < 2)) {
            BlockState q = B.s(Works.RAIL); boolean any = false;
            for (Direction d : Direction.Plane.HORIZONTAL) if (oct(a + d.getStepX(), b + d.getStepZ()) > 6) { any = true; q = B.set(q, d.getName(), "true"); }
            if (any) v.set(c + a, deck + 1, c + b, q);
        }
        for (int e = -1; e <= 1; e += 2) for (int y = depth - 2; y <= deck; y++) { // en un entrante del casco
            v.set(c + e * 5, y, c, yellow.at(s, e, y, 0));
            v.set(c + e * 6, y, c, "ladder[facing=" + (e < 0 ? "west" : "east") + ",waterlogged=" + (y < depth) + "]");
        }
        // caseta: 7x7 con puerta al norte
        for (int y = deck + 1; y <= deck + 5; y++) for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) {
            boolean in = Math.abs(a) < 3 && Math.abs(b) < 3, corner = Math.abs(a) == 3 && Math.abs(b) == 3;
            if (y == deck + 5) { v.set(c + a, y, c + b, in ? white.at(s, a, y, b) : yellow.at(s, a, y, b)); continue; }
            v.set(c + a, y, c + b, in ? B.AIR : corner ? metal : y == deck + 1 ? yellow.at(s, a, y, b) : y < deck + 4 && Math.abs(a) < 2 | Math.abs(b) < 2 && Math.abs(a) == 3 ? B.s("light_blue_stained_glass") : white.at(s, a, y, b));
        }
        for (int a = -1; a <= 1; a++) for (int y = deck + 1; y <= deck + 3; y++) v.set(c + a, y, c - 3, y == deck + 3 || a != 0 ? metal : B.AIR);
        v.set(c, deck + 4, c, "sea_lantern");
        m.loot(c - 2, deck + 1, c + 2, "seabase"); m.loot(c + 2, deck + 1, c + 2, "camp");
        // la escala, con su espinazo hasta por encima de la cubierta
        for (int y = 1; y <= deck + 2; y++) { v.set(c, y, c + 2, metal); v.set(c, y, c + 1, "ladder[facing=north]"); }
        // baliza
        for (int y = deck + 6; y <= deck + 14; y++) v.set(c, y, c, y % 4 < 2 ? "red_concrete" : "white_concrete");
        for (Direction d : Direction.Plane.HORIZONTAL) { v.set(c + d.getStepX(), deck + 12, c + d.getStepZ(), "sea_lantern"); v.set(c + d.getStepX(), deck + 13, c + d.getStepZ(), B.s("yellow_concrete")); v.set(c + d.getStepX(), deck + 6, c + d.getStepZ(), "yellow_concrete"); }
        v.set(c, deck + 15, c, "sea_lantern"); v.set(c, deck + 16, c, "lightning_rod");
        return v;
    }
}
