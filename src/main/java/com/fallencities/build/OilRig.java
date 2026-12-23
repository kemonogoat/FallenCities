package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Plataforma petrolífera de 88x88. La capa G es la superficie del mar: cubierta de máquinas a +14, cubierta principal a +22,
 * alojamientos con el helipuerto en la azotea, torre de perforación, grúa y quemador. Se sube desde el embarcadero del lado oeste.
 */
public final class OilRig {
    public static final int S = 88, G = 6;
    private static final int LOW = G + 14, TOP = G + 22, X0 = 16, X1 = 71, Z0 = 14, Z1 = 73;
    /** Esquinas de las patas, de LEG de lado, y de los pilotes del embarcadero: siguen hasta el fondo del mar. */
    public static final int[][] LEGS = {{18, 16}, {64, 16}, {18, 66}, {64, 66}}, PILES = {{6, 33}, {6, 48}, {12, 33}, {12, 48}};
    public static final int LEG = 6, WELL = 47;
    public static final String LEG_MIX = "yellow_concrete*5,yellow_terracotta*3,orange_terracotta", RUST = "exposed_cut_copper*2,brown_terracotta*2,orange_terracotta", WELL_MIX = "polished_deepslate*3,deepslate_tiles";
    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    private static final String DECK = "smooth_stone*4,light_gray_concrete*3,polished_andesite*3", WHITE = "white_concrete*6,light_gray_concrete,smooth_quartz*2", PIPE = "waxed_weathered_cut_copper*4,waxed_exposed_cut_copper*2,waxed_oxidized_cut_copper",
            STAIR = "polished_andesite_stairs", IRON = "create:industrial_iron_block|iron_block", LADDER = "create:andesite_ladder[facing=%s]|ladder[facing=%s]", GLASS = "gray_stained_glass_pane";

    private final Vox v = new Vox(S, G + 74, S, G);
    private final Rand r;
    private final Rooms m;
    private final long s;

    public static Vox make(long seed, Theme th) { return new OilRig(seed).build(th); }

    private OilRig(long seed) { r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(1)); m.mess = .6; }

    private Vox build(Theme th) {
        frame();
        landing();
        machines();
        quarters();
        control();
        derrick();
        process();
        crane();
        boats();
        flare();
        // incendio en la zona de proceso: un boquete hasta la cubierta de abajo
        double bx = r.i(52, 60), bz = r.i(61, 66);
        Works.scorch(v, s ^ 5, bx, TOP + 1, bz, 13);
        Finish.blast(v, r, bx, TOP + 1, bz, 5.5);
        Finish.blast(v, r, r.i(42, 56), TOP + 4, 28, 2.6);
        Finish.settle(v, r, 0);
        rails(X0, Z0, X1, Z1, LOW + 1);
        rails(X0, Z0, X1, Z1, TOP + 1);
        Finish.weather(v, r, .45);
        Finish.connect(v);
        return v;
    }

    /* ---------- estructura ---------- */

    /** Como Works.line, pero cada bloque toca al anterior por una cara: así aguanta la pasada que quita lo que flota. */
    private void line(int x0, int y0, int z0, int x1, int y1, int z1, B.Mix q, long seed) {
        int n = Math.max(Math.abs(x1 - x0), Math.max(Math.abs(y1 - y0), Math.abs(z1 - z0))), a = x0, b = y0, c = z0;
        v.set(a, b, c, q.at(seed, a, b, c));
        for (int k = 1; k <= n; k++) {
            int x = (int) Math.round(x0 + (double) (x1 - x0) * k / n), y = (int) Math.round(y0 + (double) (y1 - y0) * k / n), z = (int) Math.round(z0 + (double) (z1 - z0) * k / n);
            if (x != a) v.set(a = x, b, c, q.at(seed, a, b, c));
            if (z != c) v.set(a, b, c = z, q.at(seed, a, b, c));
            if (y != b) v.set(a, b = y, c, q.at(seed, a, b, c));
        }
    }

    /** Escalera de Works con zancas macizas bajo los peldaños. */
    private void climb(int x, int z, int y, int levels, int rise, boolean along) {
        Works.flights(v, x, z, y, levels, rise, along, STAIR, "polished_andesite");
        for (int k = 0; k < levels; k++) for (int q = 1; q < rise; q++) for (int i = 0; i < 2; i++) {
            int a = k % 2 == 0 ? i : i + 2, b = k % 2 == 0 ? 2 + q : rise + 1 - q, h = y + k * rise + q;
            v.set(along ? x + b : x + a, h, along ? z + a : z + b, "polished_andesite");
        }
    }

    /** Barandilla donde la losa acaba en el vacío, nunca sobre un peldaño. */
    private void rails(int x0, int z0, int x1, int z1, int y) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            if (!v.solid(x, y - 1, z) || !v.empty(x, y, z)) continue;
            BlockState q = B.s(Works.RAIL);
            boolean edge = false;
            for (Direction d : Direction.Plane.HORIZONTAL) if (v.empty(x + d.getStepX(), y - 1, z + d.getStepZ()) && v.empty(x + d.getStepX(), y, z + d.getStepZ())) { edge = true; q = B.set(q, d.getName(), "true"); }
            if (edge) v.set(x, y, z, q);
        }
    }

    private void ladder(int x, int y0, int y1, int z, Direction f) { v.fill(x, y0, z, x, y1, z, LADDER.replace("%s", f.getName())); }

    private void frame() {
        B.Mix leg = B.mix(LEG_MIX), rust = B.mix(RUST), deck = B.mix(DECK), beam = B.mix(IRON + "*3,polished_deepslate");
        for (int[] q : LEGS) for (int y = 0; y < TOP; y++) v.fill(q[0], y, q[1], q[0] + LEG - 1, y, q[1] + LEG - 1, y < G + 3 ? rust : leg, s);
        // arriostrado en aspa entre patas, a media altura para dejar pasar los barcos
        for (int k : new int[]{18, 66}) {
            line(24, G + 3, k + 2, 63, LOW - 1, k + 2, leg, s); line(63, G + 3, k + 3, 24, LOW - 1, k + 3, leg, s);
            v.fill(24, G + 2, k + 2, 63, G + 2, k + 3, leg, s);
        }
        for (int k : new int[]{18, 64}) { line(k + 2, G + 3, 22, k + 2, LOW - 1, 65, leg, s); line(k + 3, G + 3, 65, k + 3, LOW - 1, 22, leg, s); }
        for (int y : new int[]{LOW, TOP}) {
            v.fill(X0, y, Z0, X1, y, Z1, deck, s);
            for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) {
                boolean rim = x == X0 || x == X1 || z == Z0 || z == Z1;
                if (rim) v.set(x, y, z, "yellow_concrete");
                if (rim || x % 11 == 5 || z % 12 == 2) if (v.empty(x, y - 1, z)) v.set(x, y - 1, z, beam.at(s, x, y, z));
            }
        }
        // pilares entre cubiertas
        for (int x = 27; x <= 60; x += 11) for (int z : new int[]{Z0 + 1, Z1 - 1}) v.fill(x, LOW + 1, z, x, TOP - 1, z, IRON);
        for (int z = 26; z <= 62; z += 12) for (int x : new int[]{X0 + 1, X1 - 1}) v.fill(x, LOW + 1, z, x, TOP - 1, z, IRON);
        // pasarela rayada alrededor de la cubierta principal
        for (int x = X0 + 1; x < X1; x++) for (int z : new int[]{Z0 + 1, Z1 - 1}) v.set(x, TOP, z, "gray_concrete");
        for (int z = Z0 + 1; z < Z1; z++) for (int x : new int[]{X0 + 1, X1 - 1}) v.set(x, TOP, z, "gray_concrete");
        // de la cubierta de máquinas a la principal, por dos lados
        climb(42, 60, LOW, 2, 4, false);
        climb(56, 40, LOW, 2, 4, false);
        for (int k = 0; k < 9; k++) { int x = r.i(X0 + 3, X1 - 3), z = r.i(Z0 + 3, Z1 - 3); if (v.empty(x, TOP - 1, z)) v.set(x, TOP - 1, z, "createdeco:yellow_industrial_iron_lamp[facing=down,lit=" + r.chance(.4) + "]|lantern[hanging=true]"); }
    }

    /** Embarcadero a ras del agua, con escalas y la escalera hasta la cubierta de máquinas. */
    private void landing() {
        int y = G + 2;
        for (int[] q : PILES) v.fill(q[0], 0, q[1], q[0] + 1, y - 1, q[1] + 1, B.mix(LEG_MIX), s);
        v.fill(5, y, 32, 14, y, 50, B.mix(DECK), s);
        for (int z = 32; z <= 50; z++) { v.set(5, y, z, "yellow_concrete"); if (z % 3 == 0) v.fill(4, G - 1, z, 4, y, z, "black_wool"); }
        climb(10, 37, y, 2, 6, false);
        v.fill(14, LOW, 37, 15, LOW, 38, B.mix(DECK), s);
        for (int z : new int[]{35, 41, 47}) { v.fill(5, G - 3, z, 5, y, z, IRON); for (int k = G - 3; k <= y; k++) v.set(4, k, z, B.set(B.s(LADDER.replace("%s", "west")), "waterlogged", k < G ? "true" : "false")); }
        for (int z = 38; z < 47; z++) for (int x : new int[]{10, 13}) if (v.empty(x, y + 7, z)) v.set(x, y + 7, z, Works.RAIL + ""); // barandas del tramo alto
        rails(6, 32, 15, 50, y + 1);
        rails(10, 37, 15, 46, LOW + 1);
        Works.lamp(v, 8, y + 1, 49, 4, true);
        m.loot(8, y + 1, 33, "harbor", SO);
        v.set(7, y + 1, 33, "barrel"); v.set(7, y + 2, 33, "create:cardboard_block|composter");
    }

    /** Caja cerrada con ventanas; y = suelo, h = altura libre. */
    private void box(int x0, int y, int z0, int x1, int z1, int h, B.Mix wall, String floor, int step) {
        v.walls(x0, y + 1, z0, x1, y + h, z1, wall, s);
        v.fill(x0, y + h + 1, z0, x1, y + h + 1, z1, B.mix(DECK), s);
        v.fill(x0 + 1, y, z0 + 1, x1 - 1, y, z1 - 1, floor);
        if (step == 0) return;
        for (int x = x0 + 2; x < x1 - 1; x++) if ((x - x0) % step < 2) for (int z : new int[]{z0, z1}) v.fill(x, y + 2, z, x, y + 3, z, r.chance(.35) ? "air" : GLASS);
        for (int z = z0 + 2; z < z1 - 1; z++) if ((z - z0) % step < 2) for (int x : new int[]{x0, x1}) v.fill(x, y + 2, z, x, y + 3, z, r.chance(.35) ? "air" : GLASS);
    }

    /** Despeja el paso junto a una puerta; de una cama se lleva las dos mitades. */
    private void clear(int x, int y, int z) {
        BlockState q = v.get(x, y, z);
        if (q != null && q.getBlock() instanceof net.minecraft.world.level.block.BedBlock) for (Direction d : Direction.Plane.HORIZONTAL) { BlockState o = v.get(x + d.getStepX(), y, z + d.getStepZ()); if (o != null && o.getBlock() == q.getBlock()) v.set(x + d.getStepX(), y, z + d.getStepZ(), B.AIR); }
        v.set(x, y, z, B.AIR); v.set(x, y + 1, z, B.AIR);
    }

    private void gate(int x, int y, int z, Direction f) { v.door(x, y, z, "createdeco:industrial_iron_door|spruce_door", f, r.chance(.6), false); m.keepOpen(x, z); }

    /* ---------- cubierta de máquinas ---------- */

    private void machines() {
        int y = LOW;
        B.Mix wall = B.mix(Works.STEEL + "*5,gray_concrete,light_gray_terracotta"), pipe = B.mix(PIPE);
        // sala de bombas: tres trenes de bombeo de Create con sus tuberías al colector
        v.walls(22, y + 1, 36, 41, TOP - 1, 52, wall, s);
        for (int z : new int[]{40, 44, 48}) {
            v.fill(24, y + 1, z, 26, y + 3, z + 1, IRON);
            v.set(27, y + 1, z, "create:shaft[axis=x]|iron_bars"); v.set(28, y + 1, z, "create:mechanical_pump[facing=east]|iron_block");
            v.fill(29, y + 1, z, 34, y + 1, z, "create:fluid_pipe[north=false,south=false,up=false,down=false,east=true,west=true]|waxed_cut_copper");
            v.set(35, y + 1, z, "create:mechanical_pump[facing=east]|iron_block");
            v.fill(24, y + 4, z, 24, TOP - 1, z, pipe, s);
            v.set(25, y + 4, z, "create:flywheel[axis=y]|iron_bars");
        }
        v.fill(37, y + 1, 39, 37, y + 2, 50, pipe, s); v.fill(37, y + 3, 45, 37, TOP - 1, 45, pipe, s);
        for (int z : new int[]{42, 46}) v.set(31, y + 1, z, "create:fluid_valve[axis=x]|lever[face=floor]");
        for (int x : new int[]{31, 32}) { v.fill(x, y + 1, 36, x, y + 3, 36, B.AIR); v.fill(x, y + 1, 52, x, y + 3, 52, B.AIR); m.keepOpen(x, 36); m.keepOpen(x, 52); }
        v.fill(41, y + 1, 38, 41, y + 2, 38, B.AIR); m.keepOpen(41, 38);
        m.loot(23, y + 1, 37, "industrial"); m.loot(40, y + 1, 51, "tools"); m.loot(40, y + 1, 37, "industrial");
        m.spawner(33, y + 1, 43, Mobs.Kind.WALKERS); m.spawner(28, y + 1, 50, Mobs.Kind.SPECIAL);
        // generadores
        v.walls(44, y + 1, 18, 60, TOP - 1, 31, wall, s);
        for (int x = 46; x <= 56; x += 5) {
            v.fill(x, y + 1, 21, x + 2, y + 2, 25, IRON); v.fill(x, y + 3, 21, x + 2, y + 3, 24, "gray_concrete"); v.set(x + 1, y + 3, 25, "create:flywheel[axis=z]|iron_bars");
            v.fill(x + 1, y + 4, 22, x + 1, TOP - 1, 22, "polished_basalt"); v.set(x + 1, y + 2, 26, "create:shaft[axis=z]|iron_bars"); v.set(x + 1, y + 1, 26, IRON);
        }
        v.fill(51, y + 1, 31, 52, y + 3, 31, B.AIR); m.keepOpen(51, 31); m.keepOpen(52, 31); v.fill(44, y + 1, 28, 44, y + 2, 28, B.AIR); m.keepOpen(44, 28);
        m.loot(45, y + 1, 19, "industrial"); m.loot(59, y + 1, 30, "tools"); m.spawner(55, y + 1, 28, Mobs.Kind.WALKERS);
        // taller y almacén de repuestos
        v.walls(26, y + 1, 18, 41, TOP - 1, 31, wall, s); v.fill(33, y + 1, 19, 33, TOP - 1, 30, wall, s);
        v.fill(29, y + 1, 31, 30, y + 3, 31, B.AIR); m.keepOpen(29, 31); m.keepOpen(30, 31); v.fill(37, y + 1, 31, 38, y + 3, 31, B.AIR); m.keepOpen(37, 31); m.keepOpen(38, 31); gate(33, y + 1, 27, W);
        m.furnish("workshop", 27, 19, 32, 30, y + 1, 6); m.furnish("storage", 34, 19, 40, 30, y + 1, 6);
        // depósitos de crudo
        for (int z : new int[]{43, 56}) for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) if (a * a + b * b < 19) for (int h = 1; h < TOP - LOW; h++) {
            boolean in = a * a + b * b < 11;
            v.set(65 + a, y + h, z + b, in ? h == 1 ? B.s("black_concrete") : B.AIR : B.mix(h == 4 ? "yellow_concrete" : "white_concrete*4,light_gray_concrete*2,brown_terracotta").at(s, a, h, b));
        }
        v.fill(61, y + 1, 49, 61, y + 1, 50, pipe, s);
        // contenedores y bidones
        Works.stack(v, m, 26, y + 1, 56, 1, 3, 9, true, 1, .9, "industrial", "storage", "harbor");
        for (int k = 0; k < 14; k++) { int x = r.i(24, 60), z = r.i(54, 71); if (Works.room(v, x, y + 1, z) && !(x > 40 && x < 47)) v.set(x, y + 1, z, r.pick("barrel", "create:fluid_tank|cauldron", "red_concrete", "blue_concrete", "scaffolding")); }
        for (int x = 24; x <= 60; x += 6) v.fill(x, TOP - 2, 33, x, TOP - 2, 35, IRON);
        v.fill(22, TOP - 3, 33, 62, TOP - 3, 34, pipe, s); v.fill(22, TOP - 3, 35, 62, TOP - 3, 35, "gray_concrete");
        m.spawner(50, y + 1, 66, Mobs.Kind.WALKERS);
        m.loot(68, y + 1, 36, "industrial");
    }

    /* ---------- alojamientos y helipuerto ---------- */

    private void quarters() {
        int x0 = 18, x1 = 39, z0 = 16, z1 = 31, H = 5, roof = TOP + 4 * H;
        B.Mix skin = B.mix(WHITE), band = B.mix("orange_concrete*4,orange_terracotta"), in = B.mix("white_terracotta*2,white_concrete");
        String[][] rooms = {{"kitchen", "meeting", "storage", "living"}, {"bedroom", "bedroom", "bath", "living"}, {"ward", "bedroom", "bedroom", "office"}, {"office", "server", "meeting", "bedroom"}};
        for (int f = 0; f < 4; f++) {
            int y = TOP + f * H;
            v.fill(x0, y + 1, z0, x1, y + H - 1, z1, B.AIR);
            v.walls(x0, y + 1, z0, x1, y + H - 1, z1, skin, s);
            v.fill(x0, y + H, z0, x1, y + H, z1, f == 3 ? B.mix("gray_concrete*6,cyan_terracotta") : skin, s);
            v.walls(x0, y + H, z0, x1, y + H, z1, band, s);
            v.fill(x0 + 1, y, z0 + 1, x1 - 1, y, z1 - 1, r.pick("light_gray_concrete", "birch_planks", "cyan_terracotta", "smooth_stone"));
            v.fill(19, y + 1, 23, 38, y + 4, 23, in, s);
            v.fill(25, y + 1, 17, 25, y + 4, 22, in, s); v.fill(32, y + 1, 17, 32, y + 4, 22, in, s);
            v.fill(28, y + 1, 26, 28, y + 4, 30, in, s); v.fill(29, y + 1, 26, 38, y + 4, 26, in, s);
            int[] at = {20, 29, 35, 33};
            for (int k = 0; k < 4; k++) gate(at[k], y + 1, k == 3 ? 26 : 23, k == 3 ? N : SO);
            for (int x = 20; x <= 37; x++) if (x % 3 != 1 && x != 25 && x != 32) { v.set(x, y + 2, z0, r.chance(.3) ? "air" : GLASS); if (x > 29) v.set(x, y + 2, z1, r.chance(.3) ? "air" : GLASS); }
            for (int z : new int[]{19, 20, 28, 29}) { v.set(x0, y + 2, z, r.chance(.3) ? "air" : GLASS); v.set(x1, y + 2, z, r.chance(.3) ? "air" : GLASS); }
            if (f == 0) for (int x : new int[]{x0, x1}) { gate(x, y + 1, 24, x == x0 ? W : E); m.keepOpen(x, 24); }
        }
        climb(19, 27, TOP, 4, H, true);
        for (int f = 0; f < 4; f++) {
            int y = TOP + f * H + 1;
            String[] q = rooms[f];
            m.furnish(q[0], 19, 17, 24, 22, y, 4); m.furnish(q[1], 26, 17, 31, 22, y, 4); m.furnish(q[2], 33, 17, 38, 22, y, 4); m.furnish(q[3], 29, 27, 38, 30, y, 4);
            clear(20, y, 22); clear(29, y, 22); clear(35, y, 22); clear(33, y, 27);
            m.lampCeil(29, y, 24, 4); m.lampCeil(22, y, 25, 4);
        }
        m.spawner(36, TOP + 1, 28, Mobs.Kind.WALKERS); m.spawner(24, TOP + H + 1, 24, Mobs.Kind.WALKERS); m.spawner(34, TOP + 2 * H + 1, 28, Mobs.Kind.SPECIAL); m.spawner(33, TOP + 3 * H + 1, 24, Mobs.Kind.WALKERS);
        m.loot(38, TOP + 3 * H + 1, 27, "hold_armory"); m.loot(38, TOP + 1, 25, "kitchen"); m.loot(38, TOP + 2 * H + 1, 25, "medicine"); m.loot(38, TOP + H + 1, 25, "survivor");
        // helipuerto: la azotea, ampliada en voladizo hacia el mar
        int cx = 29, cz = 15;
        for (int x = cx - 13; x <= cx + 13; x++) for (int z = cz - 13; z <= cz + 13; z++) {
            double d = Math.hypot(x - cx, z - cz);
            if (d > 13.2 || z >= 27 && x >= 19 && x <= 27) continue;
            v.set(x, roof, z, d > 12.2 ? "yellow_concrete" : d > 8.4 && d < 9.5 ? "white_concrete" : "green_concrete");
        }
        for (int k = -3; k <= 3; k++) { v.set(cx - 3, roof, cz + k, "white_concrete"); v.set(cx + 3, roof, cz + k, "white_concrete"); v.set(cx + k, roof, cz, "white_concrete"); }
        for (int x : new int[]{20, 26, 32, 38}) { line(x, roof - 10, z0 - 1, x, roof - 1, x == 20 || x == 38 ? 7 : 4, B.mix(IRON), s); }
        Vox h = Wrecks.heli(r.fork(7), 15, 15);
        for (int x = 0; x < 15; x++) for (int z = 0; z < 15; z++) for (int y = h.g + 1; y < h.sy; y++) if (!h.empty(x, y, z)) { v.set(cx - 7 + x, roof + y - h.g, cz - 7 + z, h.get(x, y, z)); if (h.tagAt(x, y, z) != null) v.tag(cx - 7 + x, roof + y - h.g, cz - 7 + z, h.tagAt(x, y, z)); }
        for (int k = 0; k < 8; k++) { int x = cx + (int) Math.round(12.6 * Math.cos(k * Math.PI / 4)), z = cz + (int) Math.round(12.6 * Math.sin(k * Math.PI / 4)); if (v.solid(x, roof, z) && v.empty(x, roof + 1, z)) v.set(x, roof + 1, z, "createdeco:yellow_iron_lamp[facing=up,lit=true]|lantern"); }
        rails(18, 26, 28, 31, roof + 1); // el hueco de la escalera y el borde de atrás
        for (int x = 29; x <= 39; x++) if (v.empty(x, roof + 1, 31)) v.set(x, roof + 1, 31, "createdeco:industrial_iron_catwalk_railing[south=true]|iron_bars");
        m.loot(37, roof + 1, 29, "airport");
    }

    /* ---------- control ---------- */

    private void control() {
        int x0 = 44, x1 = 60, z0 = 17, z1 = 30, y = TOP;
        box(x0, y, z0, x1, z1, 5, B.mix(WHITE), "light_gray_concrete", 3);
        gate(x0, y + 1, 24, W); gate(52, y + 1, z1, SO); m.keepOpen(x0, 24); m.keepOpen(52, z1);
        for (int x = 47; x <= 57; x++) if (x != 52) { v.set(x, y + 1, 20, "gray_concrete"); v.set(x, y + 2, 20, (x & 1) == 0 ? B.f("stone_button[face=floor]", SO) : B.f("lever[face=floor]", SO)); if (x % 3 == 0) m.chair(x, y + 1, 21, N); }
        for (int x = 47; x <= 57; x++) for (int h = 3; h <= 5; h++) v.set(x, y + h, z0, (x + h) % 4 == 0 ? "redstone_lamp" : "black_concrete");
        m.furnish("server", 45, 25, 50, 29, y + 1, 5); m.furnish("office", 54, 25, 59, 29, y + 1, 5);
        m.spawner(52, y + 1, 24, Mobs.Kind.SPECIAL); m.loot(59, y + 1, 18, "electronics"); m.loot(45, y + 1, 18, "office");
        // antenas en la azotea
        ladder(61, y + 1, y + 6, 24, E); v.set(60, y + 7, 24, B.AIR);
        for (int[] q : new int[][]{{48, 14}, {56, 9}}) { v.fill(q[0], y + 7, 27, q[0], y + 7 + q[1], 27, "polished_deepslate_wall"); v.set(q[0], y + 8 + q[1], 27, "lightning_rod"); for (int k : new int[]{-1, 1}) v.set(q[0] + k, y + 4 + q[1], 27, "iron_bars"); }
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) if (a * a + b * b < 6) v.set(52 + a, y + 8 + (a * a + b * b > 2 ? 1 : 0), 22 + b, "smooth_quartz_slab"); v.set(52, y + 7, 22, "andesite_wall");
        rails(x0, z0, x1, z1, y + 7);
        v.set(60, y + 7, 24, B.AIR);
    }

    /* ---------- torre de perforación ---------- */

    private void derrick() {
        int c = WELL, f = TOP + 5, top = f + 38;
        B.Mix leg = B.mix("red_concrete*4,red_terracotta*2"), alt = B.mix("white_concrete*3,light_gray_concrete"), iron = B.mix(IRON);
        // zócalo hueco con la cabeza del pozo
        v.fill(40, f, 40, 55, f, 55, B.mix(DECK), s);
        for (int x : new int[]{40, 45, 50, 55}) for (int z : new int[]{40, 45, 50, 55}) if (x == 40 || x == 55 || z == 40 || z == 55) v.fill(x, TOP + 1, z, x, f - 1, z, IRON);
        v.fill(56, LOW + 1, 40, 59, f, 49, B.AIR); // sobre la escalera de abajo no se apoya nada
        climb(56, 40, LOW, 2, 4, false);
        for (int y = 0; y < f; y++) { boolean valve = y == TOP + 2 || y == TOP + 4; v.fill(c - (valve ? 1 : 0), y, c - (valve ? 1 : 0), c + 1 + (valve ? 1 : 0), y, c + 1 + (valve ? 1 : 0), valve ? iron : B.mix(WELL_MIX), s); }
        v.set(c - 2, TOP + 2, c, "create:fluid_valve[axis=x]|lever[face=wall,facing=west]");
        climb(36, 44, TOP, 1, 5, false);
        // torre: cuatro montantes que se cierran hacia arriba, con aspas por cara
        double[] half = new double[40];
        for (int k = 0; k <= 38; k++) half[k] = 6.5 - 4 * k / 38.;
        for (int k = 1; k <= 38; k++) {
            int a = (int) Math.round(c + .5 - half[k]), b = (int) Math.round(c + .5 + half[k]);
            B.Mix q = k / 5 % 2 == 0 ? leg : alt;
            int was = (int) Math.round(c + .5 - half[k - 1]), far = (int) Math.round(c + .5 + half[k - 1]);
            for (int[] x : new int[][]{{Math.min(a, was), Math.max(a, was)}, {Math.min(b, far), Math.max(b, far)}}) for (int[] z : new int[][]{{Math.min(a, was), Math.max(a, was)}, {Math.min(b, far), Math.max(b, far)}}) v.fill(x[0], f + k, z[0], x[1], f + k, z[1], q, s);
            if (k % 6 == 0) for (int t = a; t <= b; t++) for (int o : new int[]{a, b}) { v.set(t, f + k, o, Nuclear.girder(true)); v.set(o, f + k, t, Nuclear.girder(false)); }
            else { double p = (k % 6) / 6.; int t = (int) Math.round(a + (b - a) * (k / 6 % 2 == 0 ? p : 1 - p)); if (k > 6) for (int o : new int[]{a, b}) { v.set(t, f + k, o, "iron_bars"); v.set(o, f + k, t, "iron_bars"); } }
        }
        // sarta, polea y gancho
        v.fill(c, f + 1, c, c, f + 9, c, "polished_deepslate_wall"); v.fill(c - 1, f + 10, c, c + 1, f + 12, c, "yellow_concrete"); v.fill(c, f + 13, c, c, top - 1, c, "chain[axis=y]");
        v.fill(c - 1, f, c - 1, c + 2, f, c + 2, "polished_deepslate"); v.set(c, f, c, WELL_MIX.split("\\*")[0]);
        // escala por dentro, con descansos, hasta la corona
        v.fill(c - 1, f + 1, c + 3, c - 1, top, c + 3, IRON); ladder(c - 1, f + 1, top + 1, c + 2, N);
        for (int k : new int[]{18, 30}) { int a = (int) Math.round(c + .5 - half[k]), b = (int) Math.round(c + .5 + half[k]); for (int x = a; x <= b; x++) for (int z = c + 1; z <= b; z++) if (v.empty(x, f + k, z)) v.set(x, f + k, z, "smooth_stone"); }
        v.fill(c - 3, top + 1, c - 3, c + 4, top + 1, c + 4, B.mix(DECK), s); ladder(c - 1, top + 1, top + 1, c + 2, N); v.set(c - 1, top + 1, c + 3, IRON);
        rails(c - 3, c - 3, c + 4, c + 4, top + 2);
        v.set(c - 1, top + 2, c + 2, B.AIR);
        m.loot(c + 3, top + 2, c + 3, "guns"); v.fill(c, top + 2, c, c + 1, top + 3, c + 1, "yellow_concrete"); v.set(c, top + 4, c, "redstone_torch");
        int b = (int) Math.round(c + .5 + half[18]); m.loot(b - 1, f + 19, b - 1, "tools");
        // caseta del perforador, tubos apilados y guinche
        v.walls(50, f + 1, 41, 54, f + 3, 44, B.mix(WHITE), s); v.fill(50, f + 4, 41, 54, f + 4, 44, B.mix(DECK), s); v.fill(51, f + 2, 44, 53, f + 2, 44, GLASS); gate(50, f + 1, 43, W);
        m.loot(53, f + 1, 42, "industrial"); v.set(52, f + 1, 42, "lever[face=floor]");
        for (int x = 41; x < 45; x++) v.fill(x, f + 1, 53, x, f + r.i(6, 13), 53, "polished_deepslate_wall");
        v.fill(51, f + 1, 50, 53, f + 2, 51, "create:shaft[axis=x]|iron_block"); for (int x : new int[]{50, 54}) v.fill(x, f + 1, 50, x, f + 2, 51, IRON);
        rails(40, 40, 55, 55, f + 1); rails(36, 51, 39, 52, f + 1);
        m.spawner(43, f + 1, 42, Mobs.Kind.WALKERS); m.spawner(52, TOP + 1, 52, Mobs.Kind.WALKERS);
    }

    /* ---------- proceso ---------- */

    /** Separadores tumbados, torres de destilación y el bastidor de tuberías. */
    private void process() {
        int y = TOP;
        B.Mix tank = B.mix("white_concrete*4,light_gray_concrete*2,smooth_quartz"), pipe = B.mix(PIPE);
        for (int z : new int[]{59, 65}) for (int x = 22; x <= 37; x++) for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
            if (a * a + b * b > 5) continue;
            boolean end = x == 22 || x == 37;
            if (end && a * a + b * b > 2) continue;
            v.set(x, y + 4 + a, z + b, x % 5 == 0 ? B.s(IRON) : tank.at(s, x, a, z + b));
        }
        for (int z : new int[]{59, 65}) for (int x : new int[]{25, 34}) v.fill(x, y + 1, z - 1, x, y + 1, z + 1, IRON);
        for (int[] q : new int[][]{{64, 58, 15}, {64, 64, 11}, {58, 69, 8}}) for (int h = 1; h <= q[2]; h++) for (int a = -1; a <= 2; a++) for (int b = -1; b <= 2; b++) if (!((a == -1 || a == 2) && (b == -1 || b == 2))) v.set(q[0] + a, y + h, q[1] + b, h % 5 == 0 ? B.s(IRON) : tank.at(s, q[0] + a, h, b));
        for (int x : new int[]{21, 30, 40}) v.fill(x, y + 1, 55, x, y + 6, 55, IRON);
        v.fill(18, y + 7, 55, 63, y + 7, 56, pipe, s);
        for (int[] q : new int[][]{{30, 59}, {30, 65}}) { v.fill(q[0], y + 7, q[1], q[0], y + 8, q[1], pipe, s); v.fill(q[0], y + 8, 56, q[0], y + 8, q[1], pipe, s); }
        v.fill(64, y + 7, 56, 64, y + 7, 57, pipe, s); v.fill(18, y + 1, 55, 18, y + 6, 55, pipe, s);
        for (int z = 40; z <= 54; z += 2) v.fill(20, y + 1, z, 33, y + 1, z, z % 4 == 0 ? "polished_deepslate" : "brown_terracotta"); // tubería de perforación apilada
        v.fill(20, y + 1, 47, 33, y + 1, 47, B.AIR);
        Works.stack(v, m, 19, y + 1, 34, 1, 1, 10, true, 2, 1, "hold", "storage");
        m.loot(39, y + 1, 70, "industrial"); m.loot(40, y + 1, 58, "tools"); m.spawner(38, y + 1, 62, Mobs.Kind.WALKERS);
        for (int[] q : new int[][]{{41, 34}, {62, 50}, {20, 71}, {48, 71}}) if (Works.room(v, q[0], y + 1, q[1])) Works.lamp(v, q[0], y + 1, q[1], 4, r.chance(.5));
    }

    /* ---------- grúa, botes y quemador ---------- */

    private void crane() {
        int y = TOP, h = y + 15;
        B.Mix paint = B.mix("yellow_concrete*5,yellow_terracotta*2");
        v.fill(65, y + 1, 32, 68, h, 35, paint, s);
        ladder(64, y + 1, h, 33, W);
        v.fill(62, h, 30, 70, h, 37, B.mix(DECK), s); ladder(64, h, h, 33, W); v.set(65, h, 33, B.mix(IRON).at(s, 0, 0, 0));
        v.fill(65, h + 1, 32, 69, h + 4, 36, paint, s); v.fill(66, h + 1, 33, 68, h + 3, 35, B.AIR); v.fill(66, h + 2, 32, 68, h + 3, 32, GLASS); gate(65, h + 1, 34, W);
        m.loot(68, h + 1, 35, "tools"); m.chair(67, h + 1, 34, N);
        // pluma de celosía hacia el noreste, con la carga colgando sobre el mar
        for (int o = 0; o < 2; o++) { line(67 + o * 2, h + 5, 31, 82 + o, h + 21, 8, paint, s); line(67 + o * 2, h + 7, 32, 82 + o, h + 22, 8, paint, s); }
        for (int k = 2; k < 23; k += 3) { double t = k / 23.; int x = (int) Math.round(68 + 14.5 * t), a = (int) Math.round(h + 6 + 15.5 * t), z = (int) Math.round(31 - 23 * t); v.fill(x - 1, a, z, x + 1, a, z, "iron_bars"); }
        line(68, h + 5, 36, 68, h + 13, 36, paint, s); line(68, h + 13, 36, 82, h + 22, 9, B.mix("iron_bars"), s);
        v.fill(82, y + 6, 8, 82, h + 20, 8, "chain[axis=y]");
        Works.container(v, m, 81, y + 2, 4, 9, false, r.pick(Works.PAINT), false, "storage");
        rails(62, 30, 70, 37, h + 1); v.set(64, h + 1, 33, B.AIR);
    }

    /** Botes salvavidas cerrados, colgados de sus pescantes en el costado este. */
    private void boats() {
        int y = TOP;
        for (int z : new int[]{40, 50}) {
            boolean gone = z == 50 && r.chance(.5);
            for (int k : new int[]{0, 6}) { v.fill(71, y + 1, z + k, 71, y + 5, z + k, IRON); v.fill(71, y + 6, z + k, 75, y + 6, z + k, IRON); v.fill(74, y + (gone ? 1 : 4), z + k, 74, y + 5, z + k, "chain[axis=y]"); }
            if (gone) continue;
            v.fill(73, y, z - 1, 75, y + 3, z + 7, B.mix("orange_concrete*5,orange_terracotta"), s); v.fill(74, y + 1, z, 74, y + 2, z + 6, B.AIR); v.fill(73, y - 1, z + 1, 75, y - 1, z + 5, "white_concrete");
            v.fill(73, y + 1, z + 3, 73, y + 2, z + 3, B.AIR); v.set(72, y, z + 3, "smooth_stone"); v.set(75, y + 2, z + 1, GLASS); v.set(75, y + 2, z + 5, GLASS);
            m.loot(74, y + 1, z + 6, "survivor"); m.loot(74, y + 1, z, "food");
        }
    }

    /** Brazo del quemador, apagado y negro de hollín en la punta. */
    private void flare() {
        int y = TOP;
        B.Mix iron = B.mix(IRON + "*3,polished_deepslate"), pipe = B.mix(PIPE);
        line(69, y + 1, 72, 84, y + 20, 85, iron, s); line(71, y + 1, 70, 86, y + 20, 83, iron, s); line(71, y - 1, 72, 86, y + 18, 85, iron, s);
        line(70, y + 2, 71, 85, y + 21, 84, pipe, s);
        for (int k = 2; k < 18; k += 3) { int x = 70 + k * 15 / 19, z = 71 + k * 13 / 19; v.fill(x - 1, y + k + 1, z, x + 1, y + k + 1, z, "iron_bars"); v.fill(x, y + k + 1, z - 1, x, y + k + 1, z + 1, "iron_bars"); }
        v.fill(84, y + 21, 83, 86, y + 22, 85, "blackstone"); v.set(85, y + 23, 84, "campfire[lit=false]"); v.fill(85, y + 21, 84, 85, y + 22, 84, "coal_block");
    }
}
