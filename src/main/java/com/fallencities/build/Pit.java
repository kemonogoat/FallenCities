package com.fallencities.build;

import com.fallencities.plan.Quarry;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

/** Lo que se quedó en una mina a cielo abierto: oficina, trituradora, grúa, excavadora, camiones y una galería. */
public final class Pit {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;

    /** Volumen ya girado y la esquina del mundo donde va su capa 0. */
    public record Item(Vox v, int x0, int y0, int z0) {}

    private Pit() {}

    public static List<Item> items(Quarry q) {
        List<Item> l = new ArrayList<>();
        Rand r = new Rand(q.seed ^ 0x9177);
        int gx = q.gate.getStepX(), gz = q.gate.getStepZ(), sx = q.gate.getClockWise().getStepX(), sz = q.gate.getClockWise().getStepZ(), low = q.g - q.depth();
        put(l, q, shed(r), q.gate.getOpposite(), gx * (q.R + 11) + sx * 17, gz * (q.R + 11) + sz * 17, q.g);
        put(l, q, plant(r), q.gate.getOpposite(), gx * (q.R + 11) - sx * 17, gz * (q.R + 11) - sz * 17, q.g);
        put(l, q, Wrecks.truck(r, 2), q.gate, gx * (q.R + 10) + sx * 8, gz * (q.R + 10) + sz * 8, q.g);
        for (int s = -1; s <= 1; s += 2) put(l, q, post(r, s < 0), q.gate, gx * (q.R + 18) + sx * 7 * s, gz * (q.R + 18) + sz * 7 * s, q.g);
        // galería: donde la pared del fondo ya tiene altura para taparla
        Direction a = Direction.getNearest(-gz * q.spin, 0, gx * q.spin);
        int d = 1;
        while (d < q.R && low(q, a, d)) d++;
        put(l, q, adit(r), a.getOpposite(), a.getStepX() * (d + 7), a.getStepZ() * (d + 7), low);
        put(l, q, digger(r), r.pick(N, S, E, W), -a.getStepX() * 3, -a.getStepZ() * 3, low);
        // grúa al otro lado, con la pluma sobre el cráter
        Direction c = a.getOpposite();
        d = q.R * 4 / 5;
        while (d < q.R * 5 / 4 && q.rim(q.x + c.getStepX() * d, q.z + c.getStepZ() * d) < q.R + 2) d++;
        Vox crane = crane(r);
        put(l, q, crane, a, c.getStepX() * (d + 2 - crane.sz / 2 + 2), c.getStepZ() * (d + 2 - crane.sz / 2 + 2), q.g);
        for (int k = 0, n = 5 + r.i(3); k < n; k++) stash(l, q, r, r.i(1, q.turns - 1) + r.d(.05, .95));
        return l;
    }

    /** Una pieza suelta, para verla con las órdenes de prueba. */
    public static Vox piece(int k, Rand r) { Vox v = switch (k) { case 0 -> shed(r); case 1 -> plant(r); case 2 -> post(r, true); case 3 -> crane(r); case 4 -> digger(r); default -> adit(r); }; Finish.connect(v); return v; }

    private static boolean low(Quarry q, Direction a, int d) { int x = q.x + a.getStepX() * d, z = q.z + a.getStepZ() * d; return q.down(q.rim(x, z), q.turn(x, z)) >= q.turns; }

    /** Centra el volumen, ya girado, a (dx,dz) del centro del cráter. */
    private static void put(List<Item> l, Quarry q, Vox v, Direction f, int dx, int dz, int g) {
        Finish.connect(v);
        Vox o = v.facing(f);
        l.add(new Item(o, q.x + dx - o.sx / 2, g - o.g, q.z + dz - o.sz / 2));
    }

    /** Barril de los mineros arrimado a la pared de la rampa, tras down vueltas de bajada. */
    private static void stash(List<Item> l, Quarry q, Rand r, double down) {
        double t = (down - Math.floor(down)) * q.spin * 2 * Math.PI + Math.atan2(q.gate.getStepZ(), q.gate.getStepX());
        for (int d = q.R * 5 / 4; d > 4; d--) {
            int x = q.x + (int) Math.round(Math.cos(t) * d), z = q.z + (int) Math.round(Math.sin(t) * d);
            double rim = q.rim(x, z), n = q.down(rim, q.turn(x, z));
            if (Math.abs(n - down) > .2 || q.R - rim - n * q.lane < 1.2) continue;
            Vox v = new Vox(1, 3, 1, 0);
            new Rooms(v, r).loot(0, 1, 0, down > q.turns * .6 ? "mine_deep" : "mine", Direction.UP);
            if (r.chance(.6)) v.set(0, 2, 0, r.pick("lantern", "stone_pressure_plate", "candle[candles=2]"));
            l.add(new Item(v, x, q.floor2(n) >> 1, z));
            return;
        }
    }

    /* ---------- borde ---------- */

    private static Vox shed(Rand r) {
        Vox v = new Vox(11, 8, 9, 1);
        Rooms m = new Rooms(v, r);
        m.wood = "spruce"; m.color = "orange";
        v.fill(0, 0, 0, 10, 1, 8, B.mix("smooth_stone*3,andesite,cobblestone"), r.next());
        v.walls(0, 2, 1, 10, 5, 8, B.mix("createdeco:industrial_iron_sheet_metal|light_gray_terracotta*5,light_gray_terracotta,waxed_weathered_cut_copper"), r.next());
        for (int x = 0; x <= 10; x += 10) for (int z = 1; z <= 8; z += 7) v.fill(x, 2, z, x, 5, z, "stripped_spruce_log");
        v.fill(1, 2, 2, 9, 5, 7, B.AIR);
        v.fill(0, 6, 0, 10, 6, 8, B.mix("waxed_weathered_cut_copper_slab*4,waxed_oxidized_cut_copper_slab,waxed_exposed_cut_copper_slab"), r.next());
        v.set(5, 2, 1, B.AIR); v.set(5, 3, 1, B.AIR);
        if (r.chance(.6)) v.door(5, 2, 1, "spruce_door", N, true, false);
        for (int x : new int[]{2, 3, 7, 8}) v.set(x, 3, 1, r.chance(.6) ? "glass_pane" : "air");
        v.set(0, 3, 4, "glass_pane"); v.set(10, 3, 5, r.chance(.5) ? "glass_pane" : "air");
        m.keepOpen(5, 1);
        m.loot(1, 2, 7, "mine"); m.loot(9, 2, 7, "workshop"); m.bed(1, 2, 4, S);
        m.furnish("office", 1, 2, 9, 7, 2, 4);
        if (v.empty(8, 2, 6)) m.spawner(8, 2, 6, Mobs.Kind.WALKERS);
        v.set(4, 4, 0, "spruce_wall_sign[facing=north]");
        v.tag(4, 4, 0, Arch.signTag("black", false, "OFICINA", "Casco obligatorio", "", "turno 3: nadie"));
        v.set(5, 7, 5, "createdeco:industrial_iron_support|iron_bars");
        return v;
    }

    /** Machacadora sobre un bastidor, con su cinta y los montones de mineral que nadie recogió. */
    private static Vox plant(Rand r) {
        Vox v = new Vox(13, 12, 10, 1);
        v.fill(0, 0, 0, 12, 1, 9, B.mix("smooth_stone*4,gray_concrete*2,cobblestone"), r.next());
        String leg = "create:industrial_iron_block|iron_block", bar = "createdeco:industrial_iron_bars|iron_bars";
        for (int x : new int[]{1, 7}) for (int z : new int[]{3, 7}) v.fill(x, 2, z, x, 9, z, leg);
        for (int z = 3; z <= 7; z += 4) { v.fill(2, 5, z, 6, 5, z, bar); v.fill(2, 9, z, 6, 9, z, leg); }
        for (int x = 1; x <= 7; x += 6) v.fill(x, 5, 4, x, 5, 6, bar);
        for (int z = 4; z <= 6; z++) { v.set(3, 6, z, z == 5 ? "create:crushing_wheel[axis=z]|grindstone" : "create:shaft[axis=z]|iron_bars"); v.set(5, 6, z, z == 5 ? "create:crushing_wheel[axis=z]|grindstone" : "create:shaft[axis=z]|iron_bars"); }
        v.fill(2, 9, 4, 6, 9, 6, "createdeco:industrial_iron_sheet_metal|iron_block"); v.fill(3, 9, 4, 5, 9, 6, B.AIR); // tolva
        for (int x = 2; x <= 6; x++) for (int z = 4; z <= 6; z += 2) v.set(x, 10, z, "createdeco:industrial_iron_sheet_metal|iron_block");
        for (int z = 4; z <= 6; z++) { v.set(2, 10, z, "createdeco:industrial_iron_sheet_metal|iron_block"); v.set(6, 10, z, "createdeco:industrial_iron_sheet_metal|iron_block"); }
        // cinta parada bajo las ruedas
        for (int x = 3; x <= 9; x++) v.set(x, 3, 5, "create:belt[casing=false,facing=east,slope=horizontal,part=" + (x == 3 ? "start" : x == 9 ? "end" : "middle") + "]|smooth_stone_slab");
        for (int x : new int[]{3, 9}) v.set(x, 2, 5, "create:andesite_casing|iron_block");
        for (int x = 4; x < 9; x++) v.set(x, 2, 5, bar);
        new Rooms(v, r).loot(10, 2, 5, "mine", Direction.UP);
        new Rooms(v, r).loot(2, 2, 2, "workshop", Direction.UP);
        heap(v, r, 10, 2, "raw_iron_block", "gravel", "cobblestone"); heap(v, r, 10, 8, "raw_copper_block", "granite", "gravel"); heap(v, r, 4, 1, "create:raw_zinc_block|raw_iron_block", "andesite", "gravel");
        v.set(8, 2, 1, "create:mechanical_drill[facing=up]|stonecutter");
        for (int y = 2; y < 9; y++) v.set(0, y, 7, "ladder[facing=west]");
        return v;
    }

    private static void heap(Vox v, Rand r, int cx, int cz, String core, String... m) {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = 0; y < 3; y++) if (Math.hypot(x, z) + y * .9 + r.d(-.3, .3) < 2.1 && v.empty(cx + x, 2 + y, cz + z)) v.set(cx + x, 2 + y, cz + z, y < 2 && r.chance(.2) ? core : r.pick(m));
    }

    private static Vox post(Rand r, boolean left) {
        Vox v = new Vox(3, 7, 1, 0);
        v.fill(1, 1, 0, 1, 5, 0, "polished_deepslate_wall");
        v.set(1, 6, 0, r.chance(.4) ? "createdeco:yellow_industrial_iron_lamp[facing=up,lit=true]|lantern" : "createdeco:yellow_industrial_iron_lamp[facing=up,lit=false]|redstone_lamp");
        v.fill(0, 3, 0, 2, 4, 0, "yellow_concrete");
        v.set(1, 3, 0, "black_concrete");
        if (left) { v.set(0, 1, 0, "spruce_sign[rotation=8]"); v.tag(0, 1, 0, Arch.signTag("red", true, "PELIGRO", "VOLADURAS", "12:00 y 18:00", "")); }
        else { v.set(0, 1, 0, "spruce_sign[rotation=8]"); v.tag(0, 1, 0, Arch.signTag("black", false, "EXPLOTACION N." + r.i(2, 9), "Dias sin", "accidentes:", "0")); }
        return v;
    }

    /** Grúa torre con la pluma hacia el norte y una carga que se quedó colgada. */
    private static Vox crane(Rand r) {
        Vox v = new Vox(5, 40, 30, 14);
        int g = 14, cz = 25, h = 15, tip = 1;
        v.fill(0, g - 1, cz - 2, 4, g, cz + 2, B.mix("smooth_stone*3,gray_concrete"), r.next());
        String c = "yellow_concrete", old = "yellow_terracotta", bar = "createdeco:industrial_iron_bars|iron_bars";
        for (int y = 1; y <= h; y++) for (int x = 1; x <= 3; x++) for (int z = -1; z <= 1; z++) {
            boolean corner = x != 2 && z != 0;
            if (corner) v.set(x, g + y, cz + z, r.chance(.2) ? old : c); else if (x == 2 && z == 0) v.set(x, g + y, cz, "ladder[facing=north]"); else if (y % 3 == 0 || z == 1 && x == 2) v.set(x, g + y, cz + z, x == 2 && z == 1 ? c : bar);
        }
        v.fill(1, g + h + 1, cz - 1, 3, g + h + 1, cz + 1, "createdeco:industrial_iron_sheet_metal|iron_block"); v.set(2, g + h + 1, cz, "ladder[facing=north]");
        // cabina
        v.fill(1, g + h + 2, cz - 1, 3, g + h + 4, cz + 1, "glass_pane"); v.fill(2, g + h + 2, cz, 2, g + h + 4, cz, B.AIR); v.fill(1, g + h + 5, cz - 1, 3, g + h + 5, cz + 1, c);
        v.set(2, g + h + 2, cz + 1, "create:black_seat|spruce_stairs"); v.set(2, g + h + 3, cz + 1, B.AIR); v.set(2, g + h + 2, cz, "ladder[facing=north]"); v.fill(2, g + h + 2, cz + 1, 2, g + h + 2, cz + 1, "create:black_seat|spruce_stairs");
        // pluma y contrapeso
        for (int z = tip; z <= cz + 4; z++) { int y = g + h + 6; if (z < cz - 1 || z > cz + 1) v.set(2, y + 1, z, bar); v.set(1, y, z, r.chance(.2) ? old : c); v.set(3, y, z, r.chance(.2) ? old : c); if (z % 3 == 0) v.set(2, y, z, c); }
        v.fill(1, g + h + 4, cz + 3, 3, g + h + 5, cz + 4, "smooth_stone");
        for (int y = 1; y <= 4; y++) v.set(2, g + h + 6 + y, cz, c);
        int hook = r.i(6, 10), y0 = g + h + 6;
        v.set(2, y0, tip + 3, "create:rope_pulley[axis=x]|iron_block");
        for (int k = 1; k <= hook + 8; k++) v.set(2, y0 - k, tip + 3, "chain[axis=y]");
        v.fill(1, y0 - hook - 10, tip + 2, 3, y0 - hook - 9, tip + 4, B.mix("raw_iron_block,cobblestone*3,create:andesite_casing|smooth_stone*3"), r.next());
        return v;
    }

    /* ---------- fondo ---------- */

    private static Vox digger(Rand r) {
        Vox v = new Vox(5, 10, 14, 1);
        String c = "yellow_concrete", old = "yellow_terracotta", iron = "create:industrial_iron_block|iron_block";
        for (int x = 0; x < 5; x++) for (int z = 6; z < 14; z++) if (x != 2) v.set(x, 1, z, "gravel");
        for (int x = 0; x < 5; x += 4) { v.fill(x, 2, 6, x, 2, 13, "polished_blackstone_bricks"); v.set(x, 2, 6, "polished_blackstone_brick_stairs[facing=south]"); v.set(x, 2, 13, "polished_blackstone_brick_stairs[facing=north]"); }
        v.fill(1, 2, 7, 3, 2, 12, iron);
        v.fill(0, 3, 7, 4, 3, 13, B.mix("yellow_concrete*4,yellow_terracotta"), r.next());
        v.fill(3, 4, 7, 4, 5, 9, "gray_stained_glass"); v.set(3, 4, 8, "create:black_seat|air"); v.set(3, 5, 8, B.AIR); v.set(4, 4, 9, B.AIR); v.fill(3, 6, 7, 4, 6, 9, c);
        v.fill(0, 4, 10, 4, 5, 13, B.mix("yellow_concrete*3,create:andesite_casing|smooth_stone,yellow_terracotta"), r.next());
        v.set(1, 6, 12, "create:andesite_encased_shaft[axis=y]|iron_bars"); v.set(1, 7, 12, "createdeco:industrial_iron_support|iron_bars");
        // brazo: sube, dobla y baja hasta el cazo
        int[][] arm = {{4, 8}, {5, 7}, {6, 6}, {7, 5}, {8, 4}, {8, 3}, {7, 2}, {6, 2}, {5, 1}, {4, 1}};
        for (int[] a : arm) { v.set(1, a[0], a[1], r.chance(.25) ? old : c); }
        for (int[] a : new int[][]{{5, 8}, {6, 7}, {7, 6}, {7, 4}, {7, 3}}) v.set(1, a[0], a[1], iron);
        v.fill(0, 2, 0, 2, 3, 1, iron); v.fill(0, 3, 0, 2, 3, 0, B.AIR); v.set(1, 2, 0, "raw_copper_block");
        new Rooms(v, r).loot(2, 4, 9, "mine_deep", Direction.UP);
        return v;
    }

    /** Galería entibada con vía y vagonetas; la boca mira al norte. */
    private static Vox adit(Rand r) {
        Vox v = new Vox(7, 7, 16, 1);
        B.Mix rock = B.mix("tuff*3,deepslate*5,cobbled_deepslate*2,smooth_basalt"), rich = B.mix("deepslate*7,tuff*3,deepslate_diamond_ore*2,deepslate_gold_ore*2,deepslate_redstone_ore*2,create:deepslate_zinc_ore|deepslate_iron_ore,deepslate_lapis_ore");
        v.fill(0, 0, 2, 6, 6, 9, rock, r.next()); v.fill(0, 0, 10, 6, 6, 15, rich, r.next());
        v.fill(1, 2, 0, 5, 4, 14, B.AIR);
        v.fill(2, 5, 3, 4, 5, 12, B.AIR);
        v.fill(1, 1, 0, 5, 1, 14, B.mix("gravel*4,cobbled_deepslate*2,coarse_dirt*2"), r.next());
        for (int z = 2; z < 14; z += 4) { v.fill(1, 2, z, 1, 4, z, "stripped_spruce_log"); v.fill(5, 2, z, 5, 4, z, "stripped_spruce_log"); v.fill(1, 5, z, 5, 5, z, "stripped_spruce_log[axis=x]"); if (r.chance(.7)) v.set(4, 4, z, "createdeco:yellow_andesite_lamp[facing=down,lit=false]|lantern[hanging=true]"); if (r.chance(.4)) v.set(2, 4, z, "cobweb"); }
        v.set(3, 4, 6, "lantern[hanging=true]");
        for (int z = 0; z < 12; z++) if (z != 7) v.set(3, 2, z, "rail[shape=north_south]");
        for (int z : new int[]{3, 9}) { CompoundTag t = new CompoundTag(); t.putString("id", "minecraft:minecart"); v.ents.add(new Vox.Ent(3.5, 2.1, z + .5, t)); }
        Rooms m = new Rooms(v, r);
        m.loot(1, 2, 13, "mine_deep"); m.loot(5, 2, 14, "mine_deep"); m.loot(1, 2, 4, "mine");
        m.spawner(4, 2, 13, Mobs.Kind.SEWER);
        v.set(5, 2, 8, "tnt"); v.set(5, 3, 8, "spruce_wall_sign[facing=west]");
        v.tag(5, 3, 8, Arch.signTag("red", false, "NO ENCENDER", "hay alguien", "al otro lado", ""));
        return v;
    }
}
