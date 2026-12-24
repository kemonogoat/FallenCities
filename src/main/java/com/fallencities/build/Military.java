package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Edificios de la base militar: seis sectores del mismo tamaño que se reparten por el recinto, la puerta y las torres del muro. */
public final class Military {
    public enum Sector { BARRACKS, MOTOR, HELI, COMMAND, ARMORY, RANGE }

    /** Medidas de un sector y capas bajo el suelo. */
    public static final int SW = 62, SD = 38, G = 14, GATE_W = 40, GATE_D = 16, TOWER = 9;
    public static final String WALL = "light_gray_concrete*5,gray_concrete*2,smooth_stone*2,polished_andesite", ASPHALT = "gray_concrete*10,gray_concrete_powder*3,cyan_terracotta*2", PAD = "smooth_stone*4,light_gray_concrete*3,polished_andesite*2";
    private static final Direction N = Direction.NORTH, SO = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    private static final String PAINT = "green_terracotta*5,green_concrete,brown_terracotta", ROOF = "gray_concrete*5,cyan_terracotta*2", IRON = "create:industrial_iron_block|iron_block", LADDER = "create:andesite_ladder[facing=%s]|ladder[facing=%s]",
            STAIR = "polished_andesite_stairs", BAG = "sandstone*3,smooth_sandstone,cut_sandstone", BAG_SLAB = "smooth_sandstone_slab", GLASS = "gray_stained_glass_pane", BUNKER = "gray_concrete*4,light_gray_concrete*2,polished_deepslate";

    private final Vox v;
    private final Rand r;
    private final Rooms m;
    private final long s;

    private Military(int w, int h, int d, long seed) { v = new Vox(w, G + h, d, G); r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(1)); m.wood = "spruce"; m.color = "green"; m.mess = .6; }

    /** Un sector con el frente al norte. hurt = bombardeado. */
    public static Vox sector(Sector k, boolean hurt, long seed, Theme th) {
        Military a = new Military(SW, k == Sector.COMMAND ? 44 : 26, SD, seed);
        switch (k) {
            case BARRACKS -> a.barracks();
            case MOTOR -> a.motor();
            case HELI -> a.heli();
            case COMMAND -> a.command();
            case ARMORY -> a.armory();
            case RANGE -> a.range();
        }
        return a.finish(hurt && k != Sector.COMMAND, th); // bajo el mando está el búnker
    }

    private Vox finish(boolean hurt, Theme th) {
        double ruin = FCConfig.RUIN.get();
        if (hurt) for (int k = 0; k < 4; k++) crater(r.i(8, v.sx - 9), r.i(6, v.sz - 7), r.d(4, 7.5));
        else if (r.chance(.6 * ruin)) Finish.blast(v, r, r.i(6, v.sx - 7), G + r.i(3, 9), r.i(4, v.sz - 5), r.d(2.5, 4));
        Finish.settle(v, r, .4);
        Finish.last(v, r, .3 * ruin, th, false, .4, .35 * FCConfig.GREEN.get());
        return v;
    }

    /* ---------- piezas ---------- */

    /** Impacto de bomba: hoyo con borde levantado y lo de alrededor reventado y negro. */
    private void crater(int cx, int cz, double rad) {
        B.Mix dirt = B.mix("coarse_dirt*3,gravel*2,tuff,blackstone,cobbled_deepslate"), burnt = B.mix("blackstone*2,basalt,gravel,coal_block,coarse_dirt");
        Finish.blast(v, r, cx, G + 3, cz, rad);
        Works.scorch(v, s ^ cx, cx, G, cz, rad * 1.5);
        int R = (int) (rad * 1.5);
        for (int x = cx - R; x <= cx + R; x++) for (int z = cz - R; z <= cz + R; z++) {
            double d = Math.hypot(x - cx, z - cz) / rad + (Noise.n2(s, x * .4, z * .4) - .5) * .35;
            if (d < 1) {
                int deep = (int) Math.round(rad * .62 * (1 - d * d));
                for (int y = G + 2; y > G - deep; y--) v.set(x, y, z, B.AIR);
                v.set(x, G - deep, z, burnt.at(s, x, 0, z)); v.set(x, G - deep - 1, z, dirt.at(s, x, 1, z));
            } else if (d < 1.4 && Rand.at(s, x, z) < .75 && v.empty(x, G + 1, z)) { v.set(x, G, z, dirt.at(s, x, 0, z)); if (d < 1.2) v.set(x, G + 1, z, dirt.at(s, x, 1, z)); }
        }
    }

    private void ladder(int x, int y0, int y1, int z, Direction f) { v.fill(x, y0, z, x, y1, z, LADDER.replace("%s", f.getName())); }

    private void climb(int x, int z, int y, int levels, int rise, boolean along) {
        Works.flights(v, x, z, y, levels, rise, along, STAIR, "polished_andesite");
        for (int k = 0; k < levels; k++) for (int q = 1; q < rise; q++) for (int i = 0; i < 2; i++) {
            int a = k % 2 == 0 ? i : i + 2, b = k % 2 == 0 ? 2 + q : rise + 1 - q;
            v.set(along ? x + b : x + a, y + k * rise + q, along ? z + a : z + b, "polished_andesite");
        }
    }

    private void rails(int x0, int z0, int x1, int z1, int y) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            if (!v.solid(x, y - 1, z) || !v.empty(x, y, z)) continue;
            BlockState q = B.s(Works.RAIL);
            boolean edge = false;
            for (Direction d : Direction.Plane.HORIZONTAL) if (v.empty(x + d.getStepX(), y - 1, z + d.getStepZ()) && v.empty(x + d.getStepX(), y, z + d.getStepZ())) { edge = true; q = B.set(q, d.getName(), "true"); }
            if (edge) v.set(x, y, z, q);
        }
    }

    private void gate(int x, int y, int z, Direction f) { v.door(x, y, z, "createdeco:industrial_iron_door|spruce_door", f, r.chance(.6), false); m.keepOpen(x, z); }

    private void open(int x0, int y0, int z0, int x1, int y1, int z1) { v.fill(x0, y0, z0, x1, y1, z1, B.AIR); for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) m.keepOpen(x, z); }

    /** Despeja el paso junto a una puerta; de una cama se lleva las dos mitades. */
    private void clear(int x, int y, int z) {
        BlockState q = v.get(x, y, z);
        if (q != null && q.getBlock() instanceof net.minecraft.world.level.block.BedBlock) for (Direction d : Direction.Plane.HORIZONTAL) { BlockState o = v.get(x + d.getStepX(), y, z + d.getStepZ()); if (o != null && o.getBlock() == q.getBlock()) v.set(x + d.getStepX(), y, z + d.getStepZ(), B.AIR); }
        v.set(x, y, z, B.AIR); v.set(x, y + 1, z, B.AIR);
    }

    /** Parapeto de sacos terreros con un hueco. */
    private void bags(int x0, int z0, int x1, int z1, int gap) {
        B.Mix b = B.mix(BAG);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            if (x != x0 && x != x1 && z != z0 && z != z1 || !v.empty(x, G + 1, z) || z == z0 && Math.abs(x - gap) < 2) continue;
            v.set(x, G + 1, z, b.at(s, x, 0, z)); if (r.chance(.7)) v.set(x, G + 2, z, BAG_SLAB);
        }
    }

    private void crates(int x0, int z0, int x1, int z1, int n, String... loot) {
        for (int k = 0; k < n; k++) {
            int x = r.i(x0, x1), z = r.i(z0, z1);
            if (!Works.room(v, x, G + 1, z) && !(v.get(x, G, z) == null && v.empty(x, G + 1, z))) continue;
            if (r.chance(.4)) m.loot(x, G + 1, z, r.pick(loot)); else { String c = r.pick("green_terracotta", "stripped_spruce_wood", "create:cardboard_block|composter"); v.set(x, G + 1, z, c); if (r.chance(.4)) v.set(x, G + 2, z, c); }
        }
    }

    /**
     * Bloque de 15 de fondo con pasillo a lo largo, salas a los dos lados y la escalera al oeste. rooms = por planta, primero las del norte.
     * roof = la escalera llega a la azotea.
     */
    private void block(int x0, int z0, int w, int floors, boolean roof, String... rooms) {
        int H = 5, x1 = x0 + w - 1, z1 = z0 + 14, top = G + floors * H, bays = (w - 2) / 8, n = 0;
        B.Mix skin = B.mix(WALL), paint = B.mix(PAINT), in = B.mix("white_terracotta*2,light_gray_concrete");
        for (int f = 0; f < floors; f++) {
            int y = G + f * H;
            v.fill(x0, y + 1, z0, x1, y + H - 1, z1, B.AIR);
            v.walls(x0, y, z0, x1, y + 1, z1, paint, s); v.walls(x0, y + 2, z0, x1, y + H - 1, z1, skin, s);
            v.fill(x0 + 1, y, z0 + 1, x1 - 1, y, z1 - 1, f == 0 ? "smooth_stone" : "light_gray_concrete");
            v.fill(x0 + 1, y + 1, z0 + 6, x1 - 1, y + 4, z0 + 6, in, s); v.fill(x0 + 10, y + 1, z0 + 9, x1 - 1, y + 4, z0 + 9, in, s); v.fill(x0 + 10, y + 1, z0 + 10, x0 + 10, y + 4, z1 - 1, in, s);
        }
        v.fill(x0, top, z0, x1, top, z1, B.mix(ROOF), s); v.walls(x0, top + 1, z0, x1, top + 1, z1, skin, s);
        climb(x0 + 1, z0 + 10, G, floors - (roof ? 0 : 1), H, true);
        for (int f = 0; f < floors; f++) {
            int y = G + f * H + 1;
            if (f == 0) { open(x1, y, z0 + 7, x1, y + 2, z0 + 8); int c = x0 + 4; gate(c, y, z0, N); open(c, y, z0 + 6, c, y + 1, z0 + 6); open(x0, y, z0 + 7, x0, y + 2, z0 + 8); }
            for (int side = 0; side < 2; side++) for (int b = 0; b < bays; b++) {
                int a = x0 + 1 + b * 8 + (side == 1 ? 10 : 0), e = b == bays - 1 || a + 14 > x1 ? x1 - 1 : a + 6, d0 = side == 0 ? z0 + 1 : z0 + 10, d1 = side == 0 ? z0 + 5 : z1 - 1;
                if (a + 3 > x1 - 1) break;
                if (e < x1 - 1) v.fill(e + 1, y, d0, e + 1, y + 3, d1, in, s);
                int door = a + 3, dz = side == 0 ? z0 + 6 : z0 + 9, wall = side == 0 ? z0 : z1;
                if (f == 0 && side == 0 && b == 0) { v.fill(a, y, d0, e, y + 3, d1, B.AIR); m.furnish("lobby", a, d0, e, d1, y, 4); clear(x0 + 4, y, d0); clear(x0 + 4, y, d1); for (int z = d0; z <= d1; z++) clear(x0 + 4, y, z); continue; }
                gate(door, y, dz, side == 0 ? SO : N);
                for (int x = a + 1; x < e; x += 3) v.fill(x, y + 1, wall, x + (x + 1 < e ? 1 : 0), y + 1, wall, r.chance(.35) ? "air" : GLASS);
                m.furnish(rooms[n++ % rooms.length], a, d0, e, d1, y, 4);
                clear(door, y, side == 0 ? d1 : d0);
            }
            m.lampCeil(x0 + w / 2, y, z0 + 7, 4);
            if (r.chance(.8)) m.spawner(x1 - 3, y, z0 + 7 + r.i(2), r.chance(.25) ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS);
        }
        rails(x0 + 1, z0 + 9, x0 + 10, z1 - 1, top + 1);
    }

    /* ---------- sectores ---------- */

    private void barracks() {
        for (int k = 0; k < 4; k++) block(k % 2 == 0 ? 2 : 33, k < 2 ? 2 : 21, 27, 2, k == 3, "bedroom", "bedroom", "bath", "bedroom", k < 2 ? "armory" : "storage", "bedroom", "living");
        v.fill(29, G, 0, 32, G, SD - 1, B.mix(PAD), s); v.fill(0, G, 17, SW - 1, G, 20, B.mix(PAD), s);
        Works.lamp(v, 30, G + 1, 3, 4, r.chance(.5)); Works.lamp(v, 31, G + 1, 34, 4, r.chance(.5));
        crates(3, 18, 58, 19, 9, "military", "camp", "clothes");
        v.set(31, G + 1, 18, "water_cauldron[level=3]");
    }

    /** Hangar de blindados y patio de camiones. */
    private void motor() {
        v.fill(0, G, 0, SW - 1, G, SD - 1, B.mix(PAD), s);
        int x0 = 2, x1 = 41, z0 = 7, z1 = 34, H = 11;
        B.Mix skin = B.mix(Works.STEEL + "*5,light_gray_terracotta,gray_concrete"), paint = B.mix(PAINT);
        v.walls(x0, G + 1, z0, x1, G + H, z1, skin, s); v.walls(x0, G + 1, z0, x1, G + 2, z1, paint, s);
        for (int x = x0; x <= x1; x++) { int up = (int) Math.round(3.5 * Math.sin(Math.PI * (x - x0) / (x1 - x0))); for (int h = 0; h <= up; h++) for (int z : new int[]{z0, z1}) v.set(x, G + H + h, z, skin.at(s, x, h, z)); v.fill(x, G + H + up + 1, z0, x, G + H + up + 1, z1, B.mix(ROOF), s); if (up > 0 && x > x0 && x < x1) v.fill(x, G + H + up, z0 + 1, x, G + H + up, z1 - 1, B.mix(ROOF), s); }
        for (int z = z0 + 5; z < z1; z += 6) { v.fill(x0 + 1, G + 1, z, x0 + 1, G + H, z, IRON); v.fill(x1 - 1, G + 1, z, x1 - 1, G + H, z, IRON); for (int x = x0 + 1; x < x1; x++) if (v.empty(x, G + H, z)) v.set(x, G + H, z, IRON); if (z % 12 == 0) for (int x : new int[]{12, 31}) v.set(x, G + H - 1, z, "createdeco:yellow_industrial_iron_lamp[facing=down,lit=" + r.chance(.5) + "]|lantern[hanging=true]"); }
        v.fill(8, G + 1, z0, 19, G + 10, z0, B.AIR); v.fill(24, G + 1, z0, 35, G + 10, z0, B.AIR); // portones: uno abierto y otro a medio bajar
        v.fill(24, G + 4, z0, 35, G + 10, z0, "createdeco:industrial_iron_bars|iron_bars");
        for (int x = 7; x <= 36; x++) if (x < 8 || x > 35 || x > 19 && x < 24) v.fill(x, G + 1, z0, x, G + 10, z0, (x & 1) == 0 ? "yellow_concrete" : "black_concrete");
        gate(x1, G + 1, 20, E);
        Wrecks.parkAt(v, r, Wrecks.tank(r), 5, G, 12, N); Wrecks.parkAt(v, r, Wrecks.tank(r), 13, G, 14, N); Wrecks.parkAt(v, r, Wrecks.tank(r), 21, G, 12, r.pick(N, SO)); Wrecks.parkAt(v, r, Wrecks.truck(r, 2), 29, G, 13, N);
        v.fill(32, G + 1, 27, 32, G + 4, z1 - 1, B.mix(WALL), s); v.fill(33, G + 1, 27, x1 - 1, G + 4, 27, B.mix(WALL), s); v.fill(32, G + 5, 27, x1 - 1, G + 5, z1 - 1, B.mix(ROOF), s); gate(36, G + 1, 27, N);
        m.furnish("workshop", 33, 28, x1 - 2, z1 - 1, G + 1, 4); clear(36, G + 1, 28);
        for (int x = 5; x < 29; x += 4) { v.set(x, G + 1, z1 - 1, r.pick("create:andesite_casing|smooth_stone", "create:brown_toolbox|anvil", "barrel", "create:mechanical_press|piston")); if (r.chance(.5)) m.loot(x + 1, G + 1, z1 - 1, r.pick("tools", "vehicle", "industrial")); }
        // foso de engrase, bidones y repuestos
        v.fill(14, G - 2, 27, 17, G, 32, B.AIR); v.walls(13, G - 2, 26, 18, G, 33, B.mix(BUNKER), s); v.fill(14, G - 3, 27, 17, G - 3, 32, "black_concrete"); v.fill(14, G - 2, 32, 15, G - 2, 32, "polished_andesite"); v.set(16, G - 2, 32, "polished_andesite_slab"); v.fill(14, G - 1, 32, 14, G - 1, 32, "polished_andesite_slab");
        ladder(17, G - 2, G, 32, N); m.loot(17, G - 2, 27, "tools");
        m.spawner(25, G + 1, 26, Mobs.Kind.WALKERS); m.spawner(9, G + 1, 28, Mobs.Kind.SPECIAL);
        // patio con surtidor
        for (int k = 0; k < 3; k++) { int z = 3 + k * 11; if (r.chance(.85)) Wrecks.parkAt(v, r, k == 1 ? Wrecks.tank(r) : Wrecks.truck(r, r.chance(.7) ? 2 : 1), 46, G, z + 1, r.pick(N, SO)); for (int z2 = z; z2 < z + 10; z2++) { v.set(44, G, z2, "white_concrete"); v.set(52, G, z2, "white_concrete"); } }
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) if (a * a + b * b < 12) v.fill(57 + a, G + 1, 8 + b, 57 + a, G + 6, 8 + b, B.mix("green_terracotta*3,light_gray_concrete"), s);
        bags(52, 2, 61, 13, 57);
        for (int z : new int[]{18, 23}) { v.fill(57, G + 1, z, 57, G + 2, z, "red_concrete"); v.set(57, G + 3, z, "black_concrete"); v.set(56, G + 2, z, "lever[face=wall,facing=west]"); }
        v.fill(54, G + 6, 16, 60, G + 6, 25, B.mix(PAINT), s); for (int z : new int[]{16, 25}) for (int x : new int[]{54, 60}) v.fill(x, G + 1, z, x, G + 5, z, IRON);
        crates(54, 27, 60, 36, 10, "vehicle", "military", "industrial");
    }

    /** Dos helipuertos, torre de vuelo y combustible. */
    private void heli() {
        v.fill(0, G, 0, SW - 1, G, SD - 1, B.mix(PAD), s);
        for (int[] c : new int[][]{{13, 22}, {37, 24}}) {
            for (int x = c[0] - 11; x <= c[0] + 11; x++) for (int z = c[1] - 11; z <= c[1] + 11; z++) { double d = Math.hypot(x - c[0], z - c[1]); if (d < 11.4) v.set(x, G, z, d > 10.3 ? "yellow_concrete" : d > 7.6 && d < 8.6 ? "white_concrete" : "gray_concrete"); }
            for (int k = -3; k <= 3; k++) { v.set(c[0] - 3, G, c[1] + k, "white_concrete"); v.set(c[0] + 3, G, c[1] + k, "white_concrete"); v.set(c[0] + k, G, c[1], "white_concrete"); }
            Vox h = Wrecks.heli(r.fork(c[0]), 15, 15);
            for (int x = 0; x < 15; x++) for (int z = 0; z < 15; z++) for (int y = h.g + 1; y < h.sy; y++) if (!h.empty(x, y, z)) { int a = c[0] - 7 + x, b = c[1] - 7 + z, q = G + y - h.g; v.set(a, q, b, h.get(x, y, z)); if (h.tagAt(x, y, z) != null) v.tag(a, q, b, h.tagAt(x, y, z)); }
            for (int k = 0; k < 8; k++) { int x = c[0] + (int) Math.round(10.8 * Math.cos(k * Math.PI / 4)), z = c[1] + (int) Math.round(10.8 * Math.sin(k * Math.PI / 4)); if (v.empty(x, G + 1, z)) v.set(x, G + 1, z, "createdeco:yellow_iron_lamp[facing=up,lit=" + r.chance(.6) + "]|lantern"); }
        }
        // torre de vuelo: dos salas, escala y cabina acristalada
        int x0 = 52, z0 = 4, top = G + 15;
        B.Mix skin = B.mix(WALL);
        v.walls(x0, G + 1, z0, x0 + 7, top, z0 + 7, skin, s); v.fill(x0 + 1, G + 6, z0 + 1, x0 + 6, G + 6, z0 + 6, "smooth_stone");
        v.fill(x0 - 1, top, z0 - 1, x0 + 8, top, z0 + 8, B.mix(PAD), s); v.walls(x0 - 1, top + 1, z0 - 1, x0 + 8, top + 1, z0 + 8, B.mix(PAINT), s); v.walls(x0 - 1, top + 2, z0 - 1, x0 + 8, top + 4, z0 + 8, B.mix("gray_stained_glass_pane*5,air"), s);
        for (int x : new int[]{x0 - 1, x0 + 8}) for (int z : new int[]{z0 - 1, z0 + 8}) v.fill(x, top + 1, z, x, top + 4, z, IRON);
        v.fill(x0 - 1, top + 5, z0 - 1, x0 + 8, top + 5, z0 + 8, B.mix(ROOF), s);
        v.fill(x0 + 6, G + 1, z0 + 6, x0 + 6, top, z0 + 6, IRON); ladder(x0 + 6, G + 1, top, z0 + 5, N);
        gate(x0 + 3, G + 1, z0 + 7, SO); m.furnish("office", x0 + 1, z0 + 1, x0 + 5, z0 + 5, G + 1, 5); clear(x0 + 3, G + 1, z0 + 6); m.furnish("bedroom", x0 + 1, z0 + 1, x0 + 4, z0 + 5, G + 7, 5);
        for (int x = x0 + 1; x < x0 + 6; x++) { v.set(x, top + 1, z0, "gray_concrete"); v.set(x, top + 2, z0, B.f(x % 2 == 0 ? "lever[face=floor]" : "stone_button[face=floor]", SO)); }
        m.chair(x0 + 3, top + 1, z0 + 1, N); m.loot(x0, top + 1, z0 + 7, "airport"); m.loot(x0 + 5, G + 7, z0 + 1, "military");
        for (int k = 0; k < 7; k++) v.set(x0 + 1, top + 6 + k, z0 + 1, "polished_deepslate_wall"); v.set(x0 + 1, top + 13, z0 + 1, "lightning_rod");
        // depósito de queroseno y carros de armamento
        for (int x = 51; x <= 60; x++) for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) if (a * a + b * b < 6) v.set(x, G + 3 + a, 30 + b, x % 4 == 0 ? B.s(IRON) : B.mix("white_concrete*3,light_gray_concrete").at(s, x, a, b));
        bags(50, 25, 61, 35, 55); crates(3, 2, 48, 8, 14, "military", "airport", "guns"); crates(51, 14, 60, 23, 8, "military", "vehicle");
        m.spawner(25, G + 1, 12, Mobs.Kind.WALKERS); m.spawner(x0 + 2, G + 7, z0 + 3, Mobs.Kind.WALKERS); m.spawner(47, G + 1, 35, Mobs.Kind.SPECIAL);
        Works.lamp(v, 25, G + 1, 35, 4, true); Works.lamp(v, 49, G + 1, 14, 4, r.chance(.5));
    }

    /** Cuartel general con el búnker de mando debajo y la antena. */
    private void command() {
        v.fill(0, G, 0, SW - 1, G, 19, B.mix(PAD), s);
        block(3, 3, 36, 3, true, "office", "meeting", "server", "office", "ward", "office", "armory", "library", "bedroom", "office", "server", "meeting");
        m.loot(37, G + 11, 11, "guns");
        int roof = G + 15;
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) { int q = a * a + b * b; if (q < 12) v.set(30 + a, roof + 4 + (q > 7 ? 2 : q > 2 ? 1 : 0), 9 + b, "smooth_quartz_slab"); }
        v.fill(30, roof + 1, 9, 30, roof + 3, 9, "polished_andesite"); v.fill(30, roof + 4, 9, 30, roof + 7, 9, "iron_bars");
        // caseta blindada con la escalera al búnker
        int y = G - 10, kx = 45, kz = 4;
        B.Mix wall = B.mix(BUNKER);
        v.fill(kx, G - 11, kz, kx + 6, G + 5, kz + 12, wall, s); v.fill(kx + 1, y + 1, kz + 1, kx + 5, G + 4, kz + 11, B.AIR);
        climb(kx + 1, kz + 1, y, 2, 5, false); v.fill(kx + 5, y + 1, kz + 1, kx + 5, G, kz + 11, wall, s);
        open(kx + 2, G + 1, kz, kx + 3, G + 2, kz); // la escalera acaba junto a la entrada
        v.fill(kx + 1, G, kz + 1, kx + 5, G, kz + 2, "polished_andesite"); v.fill(kx + 5, G, kz + 3, kx + 5, G, kz + 11, "polished_andesite");
        Nuclear.decal(v, kx + 1, G + 3, kz - 1, "warning", N); Nuclear.decal(v, kx + 4, G + 3, kz - 1, "no_entry", N);
        // búnker: pasillo central y cuatro salas
        int bx0 = 3, bx1 = 57, bz0 = 17, bz1 = 35, mid = 25;
        v.fill(bx0, y - 1, bz0, bx1, y + 6, bz1, wall, s); v.fill(bx0 + 1, y + 1, bz0 + 1, bx1 - 1, y + 5, bz1 - 1, B.AIR); v.fill(bx0 + 1, y, bz0 + 1, bx1 - 1, y, bz1 - 1, "polished_deepslate");
        v.fill(bx0 + 1, y + 1, mid - 1, bx1 - 1, y + 5, mid - 1, wall, s); v.fill(bx0 + 1, y + 1, mid + 3, bx1 - 1, y + 5, mid + 3, wall, s);
        for (int x : new int[]{20, 41}) v.fill(x, y + 1, bz0 + 1, x, y + 5, mid - 2, wall, s);
        for (int x : new int[]{28, 43}) v.fill(x, y + 1, mid + 4, x, y + 5, bz1 - 1, wall, s);
        open(kx + 1, y + 1, kz + 12, kx + 4, y + 3, bz0); // del pie de la escalera a la sala de guardia
        for (int x : new int[]{12, 30, 48}) open(x, y + 1, mid - 1, x + 1, y + 3, mid - 1);
        for (int x : new int[]{15, 50}) gate(x, y + 1, mid + 3, N);
        // sala de mando: mesa del mapa y pantallas
        int cz = mid + 7;
        open(35, y + 1, mid + 3, 36, y + 3, mid + 3);
        for (int x = 31; x <= 40; x++) for (int h = 2; h <= 4; h++) v.set(x, y + h, bz1, (x * 3 + h) % 5 == 0 ? "redstone_lamp" : (x + h) % 3 == 0 ? "blue_concrete" : "black_concrete");
        v.fill(33, y + 1, cz - 1, 38, y + 1, cz, "dark_oak_slab[type=top]"); v.fill(34, y + 2, cz - 1, 37, y + 2, cz, "green_carpet"); v.set(33, y + 2, cz, "candle[candles=3,lit=false]");
        for (int x = 33; x <= 38; x += 2) m.chair(x, y + 1, cz - 2, SO);
        m.loot(29, y + 1, bz1 - 1, "bunker"); m.loot(42, y + 1, bz1 - 1, "electronics");
        m.furnish("ward", 4, mid + 4, 14, bz1 - 1, y + 1, 5); m.furnish("bedroom", 16, mid + 4, 27, bz1 - 1, y + 1, 5); clear(15, y + 1, mid + 4); clear(16, y + 1, mid + 4);
        m.furnish("server", 44, mid + 4, bx1 - 1, bz1 - 1, y + 1, 5); clear(50, y + 1, mid + 4);
        m.furnish("office", 21, bz0 + 1, 40, mid - 2, y + 1, 5); for (int x : new int[]{12, 13, 30, 31, 48, 49}) clear(x, y + 1, mid - 2);
        // armería del mando
        for (int x = 5; x <= 18; x += 3) m.loot(x, y + 1, bz0 + 1, x % 2 == 0 ? "hold_armory" : "bunker_armory", SO);
        m.loot(4, y + 1, mid - 3, "guns"); m.loot(19, y + 1, mid - 3, "medicine"); v.set(10, y + 1, 21, "smithing_table"); v.set(11, y + 1, 21, "anvil");
        for (int x = 8; x <= 54; x += 9) v.set(x, y + 5, mid + 1, "createdeco:red_industrial_iron_lamp[facing=down,lit=" + r.chance(.6) + "]|lantern[hanging=true]");
        m.spawner(8, y + 1, mid + 1, Mobs.Kind.SPECIAL); m.spawner(24, y + 1, mid + 1, Mobs.Kind.WALKERS); m.spawner(40, y + 1, mid + 1, Mobs.Kind.WALKERS); m.spawner(54, y + 1, 20, Mobs.Kind.SPECIAL);
        // antena de celosía con vientos
        int ax = 50, az = 28, H = 38;
        v.fill(ax - 3, G, az - 3, ax + 4, G, az + 4, B.mix(PAD), s);
        for (int k = 1; k <= H; k++) {
            String c = k / 5 % 2 == 0 ? "red_concrete" : "white_concrete";
            for (int a : new int[]{0, 2}) for (int b : new int[]{0, 2}) v.set(ax + a, G + k, az + b, k % 4 == 0 ? c : c.replace("concrete", "terracotta"));
            if (k % 4 == 0) { v.fill(ax, G + k, az + 1, ax + 2, G + k, az + 1, "iron_bars"); v.fill(ax + 1, G + k, az, ax + 1, G + k, az + 2, "iron_bars"); }
        }
        v.fill(ax + 1, G + H + 1, az + 1, ax + 1, G + H + 1, az + 1, "redstone_torch"); v.fill(ax, G + H, az, ax + 2, G + H, az + 2, IRON);
        for (int y2 : new int[]{16, 26}) for (int[] d : new int[][]{{-1, 1}, {3, 1}}) { v.fill(ax + d[0], G + y2, az, ax + d[0], G + y2 + 2, az + 2, "smooth_quartz"); }
        v.walls(ax - 5, G + 1, az - 5, ax + 7, G + 3, az + 7, B.mix(Works.MESH), s); v.fill(ax, G + 1, az - 5, ax + 1, G + 3, az - 5, B.AIR);
        m.loot(ax + 5, G + 1, az + 5, "electronics"); m.loot(ax - 3, G + 1, az + 5, "tools");
        // plaza con mástil y morteros
        v.fill(20, G, 26, 20, G, 26, "polished_andesite"); v.fill(20, G + 1, 26, 20, G + 11, 26, "polished_deepslate_wall"); v.fill(21, G + 9, 26, 24, G + 11, 26, B.mix("green_wool*4,air,gray_wool"), s);
        bags(5, 23, 13, 32, 9); v.set(9, G + 1, 28, "cauldron"); v.set(9, G + 2, 28, "polished_blackstone_wall"); m.loot(7, G + 1, 30, "military"); m.loot(11, G + 1, 30, "guns");
        Wrecks.parkAt(v, r, Wrecks.truck(r, 2), 32, G, 24, W);
    }

    /** Armería blindada, comedor y patio de contenedores. */
    private void armory() {
        v.fill(0, G, 0, SW - 1, G, SD - 1, B.mix(PAD), s);
        int x0 = 3, x1 = 26, z0 = 4, z1 = 21, H = 6;
        B.Mix hard = B.mix("polished_deepslate*3,deepslate_bricks*3,cracked_deepslate_bricks"), skin = B.mix(WALL);
        v.fill(x0, G + 1, z0, x1, G + H + 2, z1, hard, s); v.fill(x0 + 2, G + 1, z0 + 2, x1 - 2, G + H, z1 - 2, B.AIR); v.fill(x0 + 2, G, z0 + 2, x1 - 2, G, z1 - 2, "smooth_stone");
        for (int x = x0; x <= x1; x++) for (int z : new int[]{z0, z1}) v.set(x, G + H + 1, z, (x & 2) == 0 ? "yellow_concrete" : "black_concrete");
        // esclusa: dos puertas blindadas abiertas en su día a la fuerza
        open(14, G + 1, z0, 15, G + 3, z0 + 1); v.fill(13, G + 1, z0 - 1, 13, G + 4, z0 - 1, IRON); v.fill(16, G + 1, z0 - 1, 16, G + 4, z0 - 1, IRON); v.fill(13, G + 4, z0 - 1, 16, G + 4, z0 - 1, IRON);
        v.fill(x0 + 2, G + 1, z0 + 7, x1 - 2, G + H, z0 + 7, hard, s); open(9, G + 1, z0 + 7, 10, G + 2, z0 + 7); v.fill(20, G + 1, z0 + 7, 20, G + 2, z0 + 7, "iron_bars");
        for (int x = x0 + 3; x <= x1 - 3; x += 4) { // estantes con lo mejor de la base
            v.fill(x, G + 1, z1 - 5, x, G + 3, z1 - 3, "stripped_spruce_wood");
            m.loot(x, G + 1, z1 - 6, x % 3 == 0 ? "bunker_armory" : x % 3 == 1 ? "hold_armory" : "guns", N); if (x + 1 < x1 - 2) m.loot(x + 1, G + 1, z1 - 2, r.pick("guns", "military", "hold_armory"), N);
        }
        m.loot(x0 + 2, G + 1, z0 + 2, "military"); m.loot(x1 - 2, G + 1, z0 + 2, "police"); v.fill(18, G + 1, z0 + 4, 23, G + 1, z0 + 4, "polished_deepslate"); m.chair(20, G + 1, z0 + 5, N);
        for (int x : new int[]{9, 20}) for (int z : new int[]{z0 + 4, z0 + 12}) v.set(x, G + H, z, "createdeco:red_industrial_iron_lamp[facing=down,lit=" + r.chance(.6) + "]|lantern[hanging=true]");
        m.spawner(7, G + 1, z0 + 4, Mobs.Kind.SPECIAL); m.spawner(17, G + 1, z0 + 9, Mobs.Kind.WALKERS);
        bags(10, 0, 19, 3, 14);
        // comedor
        int a0 = 31, a1 = 59, b0 = 4, b1 = 19;
        v.fill(a0, G + 1, b0, a1, G + 5, b1, B.AIR); v.walls(a0, G + 1, b0, a1, G + 5, b1, skin, s); v.walls(a0, G + 1, b0, a1, G + 1, b1, B.mix(PAINT), s); v.fill(a0, G + 6, b0, a1, G + 6, b1, B.mix(ROOF), s); v.fill(a0 + 1, G, b0 + 1, a1 - 1, G, b1 - 1, B.mix("white_terracotta,light_gray_terracotta"), s);
        for (int x = a0 + 3; x < a1 - 2; x += 5) for (int z : new int[]{b0, b1}) v.fill(x, G + 2, z, x + 1, G + 3, z, r.chance(.4) ? "air" : GLASS);
        v.fill(50, G + 1, b0 + 1, 50, G + 5, b1 - 1, skin, s); open(50, G + 1, 11, 50, G + 3, 12); open(40, G + 1, b0, 41, G + 3, b0); gate(55, G + 1, b1, SO);
        m.furnish("kitchen", 51, b0 + 1, a1 - 1, b1 - 1, G + 1, 5); clear(51, G + 1, 11); clear(51, G + 1, 12); clear(55, G + 1, b1 - 1); m.loot(a1 - 1, G + 1, b0 + 1, "kitchen");
        for (int z = b0 + 4; z < b1 - 1; z += 4) for (int x = a0 + 3; x < 48; x++) if (x < 39 || x > 42) { m.table(x, G + 1, z); if (x % 2 == 0) { m.chair(x, G + 1, z - 1, SO); m.chair(x, G + 1, z + 1, N); } if (r.chance(.2)) m.onTable(x, G + 2, z); }
        m.spawner(40, G + 1, 14, Mobs.Kind.WALKERS); m.lampCeil(40, G + 1, 8, 5);
        Works.stack(v, m, 4, G + 1, 24, 2, 3, 11, true, 2, .75, "military", "hold", "food", "storage");
        Wrecks.parkAt(v, r, Wrecks.truck(r, 2), 34, G, 24, E);
        crates(32, 29, 59, 36, 18, "military", "guns", "storage"); Works.lamp(v, 29, G + 1, 22, 4, r.chance(.5)); m.spawner(48, G + 1, 27, Mobs.Kind.WALKERS);
    }

    /** Campo de tiro con el espaldón de tierra al fondo. */
    private void range() {
        B.Mix dirt = B.mix("coarse_dirt*4,dirt*2,gravel,rooted_dirt"), grass = B.mix("coarse_dirt*3,grass_block*4,gravel");
        for (int x = 1; x < SW - 1; x++) for (int z = 7; z < 30; z++) v.set(x, G, z, grass.at(s, x, 0, z));
        for (int x = 0; x < SW; x++) for (int z = 28; z < SD; z++) { int h = (int) Math.round(Math.min(6, (z - 28) * .9) - Math.max(0, z - 34) * 1.4 + Noise.n2(s, x * .2, z * .2) * 1.4); for (int k = 0; k <= h; k++) v.set(x, G + k, z, dirt.at(s, x, k, z)); }
        v.fill(1, G, 0, SW - 2, G, 7, B.mix(PAD), s); v.fill(1, G + 5, 1, SW - 2, G + 5, 7, B.mix(ROOF), s);
        for (int x = 1; x <= SW - 2; x += 6) { v.fill(x, G + 1, 1, x, G + 4, 1, IRON); v.fill(x, G + 1, 5, x, G + 4, 7, B.mix(PAINT), s); if (x + 6 > SW - 2) continue;
            v.fill(x + 1, G + 1, 7, x + 2, G + 1, 7, "spruce_planks"); v.fill(x + 4, G + 1, 7, x + 5, G + 1, 7, "spruce_planks"); if (r.chance(.4)) m.loot(x + 1, G + 1, 6, r.pick("guns", "military", "police"));
            int z = r.i(13, 27); v.fill(x + 3, G + 1, z, x + 3, G + 1, z, "spruce_fence"); v.set(x + 3, G + 2, z, "target"); if (r.chance(.7)) v.fill(x + 2, G + 1, z + 1, x + 4, G + r.i(1, 2), z + 1, "hay_block");
            if (r.chance(.5)) { z = r.i(18, 26); if (v.empty(x + 5, G + 1, z)) { v.set(x + 5, G + 1, z, "spruce_fence"); v.set(x + 5, G + 2, z, r.pick("target", "carved_pumpkin")); } }
            v.set(x + 3, G + 4, 4, "createdeco:yellow_iron_lamp[facing=down,lit=" + r.chance(.4) + "]|lantern[hanging=true]");
        }
        for (int d : new int[]{12, 20}) for (int x = 2; x < SW - 2; x += 3) if (v.empty(x, G + 1, d)) v.set(x, G, d, "white_concrete");
        // caseta de munición
        v.walls(50, G + 1, 1, 60, G + 4, 5, B.mix(WALL), s); v.fill(51, G + 1, 2, 59, G + 4, 4, B.AIR); gate(50, G + 1, 3, W);
        m.loot(59, G + 1, 2, "guns"); m.loot(59, G + 1, 4, "military"); m.loot(56, G + 1, 2, "hold_armory"); m.spawner(54, G + 1, 3, Mobs.Kind.WALKERS); m.spawner(20, G + 1, 3, Mobs.Kind.WALKERS); m.spawner(40, G + 1, 22, Mobs.Kind.SPECIAL);
    }

    /* ---------- puerta y torres ---------- */

    /** Puerta del recinto: marquesina, barreras y dos cuerpos de guardia. El camino pasa por las columnas 15 a 24. */
    public static Vox gate(long seed, Theme th) { Military a = new Military(GATE_W, 16, GATE_D, seed); a.entry(); Finish.settle(a.v, a.r, .3); Finish.last(a.v, a.r, .2, th, false, .4, .3 * FCConfig.GREEN.get()); return a.v; }

    private void entry() {
        B.Mix skin = B.mix(WALL), paint = B.mix(PAINT);
        v.fill(0, G + 1, 0, GATE_W - 1, G + 15, GATE_D - 1, B.AIR);
        v.fill(0, G, 0, GATE_W - 1, G, GATE_D - 1, B.mix(PAD), s); v.fill(15, G, 0, 24, G, GATE_D - 1, B.mix(ASPHALT), s);
        for (int z = 0; z < GATE_D; z += 4) v.fill(19, G, z, 20, G, z + 1, "yellow_concrete");
        for (int side = 0; side < 2; side++) {
            int x0 = side == 0 ? 2 : 26, x1 = x0 + 11;
            v.walls(x0, G + 1, 1, x1, G + 5, 12, skin, s); v.walls(x0, G + 1, 1, x1, G + 1, 12, paint, s); v.fill(x0, G + 6, 1, x1, G + 6, 12, B.mix(ROOF), s); v.walls(x0, G + 7, 1, x1, G + 7, 12, B.mix(BAG), s);
            v.fill(x0 + 1, G, 2, x1 - 1, G, 11, "smooth_stone");
            for (int x = x0 + 2; x < x1 - 1; x += 4) v.fill(x, G + 2, 1, x + 1, G + 3, 1, GLASS);
            int in = side == 0 ? x1 : x0; for (int z : new int[]{3, 4, 9, 10}) v.fill(in, G + 2, z, in, G + 3, z, r.chance(.4) ? "air" : GLASS); gate(in, G + 1, 6, side == 0 ? E : W);
            v.fill(x0 + 5, G + 1, 12, x0 + 5, G + 2, 12, B.AIR); m.keepOpen(x0 + 5, 12);
            m.furnish(side == 0 ? "office" : "armory", x0 + 1, 2, x1 - 1, 11, G + 1, 5); clear(side == 0 ? in - 1 : in + 1, G + 1, 6); clear(x0 + 5, G + 1, 11);
            m.loot(side == 0 ? x0 + 1 : x1 - 1, G + 1, 11, "military"); m.spawner(x0 + 6, G + 1, 8, Mobs.Kind.WALKERS);
            int lx = side == 0 ? x0 - 1 : x1 + 1; ladder(lx, G + 1, G + 7, 7, side == 0 ? W : E); v.set(side == 0 ? x0 : x1, G + 7, 7, B.AIR);
            v.fill(x0 + 5, G + 7, 5, x0 + 5, G + 7, 5, "polished_blackstone"); v.fill(x0 + 5, G + 8, 3, x0 + 5, G + 8, 5, "polished_blackstone_wall"); m.loot(x0 + 7, G + 7, 6, "guns");
            // barrera: una bajada y otra partida
            int px = side == 0 ? 15 : 24, dir = side == 0 ? 1 : -1;
            v.fill(px, G + 1, 7, px, G + 2, 7, "yellow_concrete"); for (int k = 1; k <= (side == 0 ? 4 : 1); k++) v.set(px + dir * k, G + 2, 7, (k & 1) == 0 ? "red_concrete" : "white_concrete");
        }
        v.fill(14, G + 8, 3, 25, G + 8, 10, B.mix(PAINT), s); for (int x : new int[]{14, 25}) for (int z : new int[]{3, 10}) v.fill(x, G + 1, z, x, G + 7, z, IRON);
        for (int x = 14; x <= 25; x++) v.set(x, G + 9, 3, (x & 1) == 0 ? "yellow_concrete" : "black_concrete");
        for (int z : new int[]{2, 13}) { v.fill(16, G + 1, z, 17, G + 1, z, B.mix(BAG), s); v.fill(22, G + 1, z + 1, 23, G + 1, z + 1, B.mix(BAG), s); }
    }

    /** Torre de vigilancia de 9x9 con escala por dentro. */
    public static Vox tower(long seed, Theme th) { Military a = new Military(TOWER, 22, TOWER, seed); a.watch(); Finish.last(a.v, a.r, .2, th, false, .4, .3 * FCConfig.GREEN.get()); return a.v; }

    private void watch() {
        int top = G + 12;
        B.Mix skin = B.mix(WALL);
        v.fill(1, G + 1, 1, 7, top, 7, skin, s); v.fill(2, G + 1, 2, 6, top - 1, 6, B.AIR); v.fill(2, G, 2, 6, G, 6, "smooth_stone"); v.fill(2, G + 6, 2, 6, G + 6, 6, "smooth_stone");
        for (int h : new int[]{4, 9}) for (int k : new int[]{1, 7}) { v.set(4, G + h, k, B.AIR); v.set(k, G + h, 4, B.AIR); }
        v.fill(0, top, 0, 8, top, 8, B.mix(PAD), s); v.walls(0, top + 1, 0, 8, top + 1, 8, B.mix(BAG), s);
        for (int x : new int[]{0, 8}) for (int z : new int[]{0, 8}) v.fill(x, top + 2, z, x, top + 4, z, "stripped_spruce_log");
        v.fill(0, top + 5, 0, 8, top + 5, 8, B.mix(PAINT), s);
        ladder(6, G + 1, top, 5, N); v.fill(6, G + 1, 6, 6, top, 6, IRON); // se apoya en un montante propio
        gate(4, G + 1, 7, SO); gate(4, G + 1, 1, N);
        m.loot(2, G + 7, 2, "military"); m.loot(1, top + 1, 1, r.pick("guns", "military")); m.spawner(3, G + 7, 4, Mobs.Kind.WALKERS); if (r.chance(.5)) m.loot(2, G + 1, 6, "camp");
        v.set(4, top + 1, 2, "polished_blackstone"); v.set(4, top + 2, 1, "polished_blackstone_wall"); v.set(4, top + 2, 2, "create:brass_casing|iron_block");
        v.set(7, top + 4, 4, "createdeco:yellow_industrial_iron_lamp[facing=down,lit=" + r.chance(.4) + "]|lantern[hanging=true]");
    }
}
