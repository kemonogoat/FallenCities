package com.fallencities.build;

import com.fallencities.Survivors;
import com.fallencities.plan.Quarry;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Lo que se quedó en una mina a cielo abierto: oficina, trituradora, grúas, excavadoras, camiones, casetas, galerías con botín y nidos de infectados. */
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
        if (q.size > 0) for (int k = -1; k <= 1; k += 2) put(l, q, shed(r), q.gate.getOpposite(), gx * (q.R + 12) + sx * 34 * k, gz * (q.R + 12) + sz * 34 * k, q.g);
        // galerías repartidas por las cuatro paredes, casi siempre hacia el fondo; la primera, en el fondo mismo
        List<Direction> side = new ArrayList<>(List.of(N, E, S, W));
        for (int k = 3; k > 0; k--) { Direction o = side.get(k); int j = r.i(k + 1); side.set(k, side.get(j)); side.set(j, o); }
        java.util.Set<Integer> used = new java.util.HashSet<>();
        for (int k = 0, n = new int[]{4, 7, 13}[q.size]; k < n; k++) for (int t = 0; t < 12; t++) {
            Direction a = side.get(k % 4);
            int turn = k == 0 ? q.turns : deep(q, r), slot = turn * 4 + a.get2DDataValue();
            if (used.contains(slot) || !adit(l, q, r, a, turn, k == 0 ? 0 : (int) (q.R * r.d(-.2, .2)), q.size > 0 && k % 3 == 1)) continue;
            used.add(slot);
            break;
        }
        for (int k = 0, n = new int[]{0, 4, 8}[q.size]; k < n; k++) for (int t = 0; t < 12; t++) {
            Direction a = side.get((k + 2) % 4);
            int turn = Math.min(q.turns - 1, deep(q, r)), slot = turn * 4 + a.get2DDataValue();
            if (used.contains(slot) || !hut(l, q, r, a, turn, (int) (q.R * r.d(-.2, .2)))) continue;
            used.add(slot);
            break;
        }
        // grúas en el borde, con la pluma sobre el cráter
        for (int k = 0; k <= q.size; k++) {
            Direction c = new Direction[]{q.gate.getOpposite(), q.gate.getClockWise(), q.gate.getCounterClockWise()}[k];
            int d = q.R * 4 / 5;
            while (d < q.R * 5 / 4 && q.rim(q.x + c.getStepX() * d, q.z + c.getStepZ() * d) < q.R + 2) d++;
            Vox crane = crane(r);
            put(l, q, crane, c.getOpposite(), c.getStepX() * (d + 2 - crane.sz / 2 + 2), c.getStepZ() * (d + 2 - crane.sz / 2 + 2), q.g);
        }
        // máquinas y acopios en el fondo, donde no hay charcos ni montones
        for (int k = 0, n = new int[]{1, 4, 9}[q.size]; k < n; k++) floor(l, q, k % 3 == 0 ? digger(r) : k % 3 == 1 ? Wrecks.truck(r, 2) : pile(r, true), r.pick(N, S, E, W), r, k);
        for (int k = 0, n = new int[]{2, 5, 12}[q.size]; k < n; k++) wall(l, q, r, r.i(1, q.turns - 1) + r.d(.05, .95), 2);
        for (int k = 0, n = new int[]{5, 6, 10}[q.size]; k < n; k++) wall(l, q, r, Math.min(q.turns - .05, deep(q, r) - r.d(.05, .95)), 1);
        for (int k = 0, n = new int[]{6, 11, 20}[q.size] + r.i(3); k < n; k++) wall(l, q, r, r.i(1, q.turns - 1) + r.d(.05, .95), 0);
        Rand m = new Rand(q.seed ^ 0x2DE2);
        for (int k = 0, n = new int[]{2, 4, 9}[q.size]; k < n; k++) floor(l, q, nest(m), m.pick(N, S, E, W), m, k + 1);
        for (int k = 0, n = new int[]{2, 6, 12}[q.size]; k < n; k++) wall(l, q, m, m.i(1, q.turns - 1) + m.d(.05, .95), 1);
        // socavones a los lados de las galerías, en todas las paredes
        for (int k = 0, n = new int[]{6, 11, 20}[q.size]; k < n; k++) for (int t = 0; t < 40; t++) if (den(l, q, m, side.get(k % 4), deep(q, m), (int) (q.R * m.d(.22, .45)) * (m.chance(.5) ? 1 : -1))) break;
        if (q.bandits()) { bandits(l, q); return l; }
        for (Item o : l) for (CompoundTag t : o.v.tags.values()) if (t.getString("id").equals("minecraft:mob_spawner")) shift(t);
        return l;
    }

    /** Mina ocupada por gente armada: donde habría un generador, un candil y alguien de guardia; en los nidos, cajas en vez de huesos. */
    private static void bandits(List<Item> l, Quarry q) {
        Rand r = new Rand(q.seed ^ 0xBA4D17L);
        int n = 0;
        for (Item o : l) for (CompoundTag t : o.v.tags.values()) if (t.getString("id").equals("minecraft:mob_spawner")) n++;
        double some = Math.min(.9, 30. / Math.max(1, n));
        for (Item o : l) {
            Vox v = o.v;
            for (int i : new java.util.TreeSet<>(v.tags.keySet())) {
                if (!v.tags.get(i).getString("id").equals("minecraft:mob_spawner")) continue;
                int x = i % v.sx, y = i / (v.sx * v.sz), z = i % (v.sx * v.sz) / v.sx;
                v.tags.remove(i);
                v.set(x, y, z, r.pick("lantern", "lantern", "crafting_table", "create:cardboard_block|composter"));
                for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) for (int h = 0; h < 3; h++) {
                    BlockState s = v.get(x + a, y + h, z + b);
                    if (s != null && s.is(Blocks.COBWEB)) v.set(x + a, y + h, z + b, B.AIR); else if (s != null && s.is(Blocks.BONE_BLOCK)) v.set(x + a, y + h, z + b, "spruce_planks");
                }
                if (!r.chance(some)) continue;
                Direction f = r.pick(N, E, S, W);
                for (int k = 0; k < 4; k++, f = f.getClockWise()) {
                    int a = x + f.getStepX(), b = z + f.getStepZ();
                    if (v.in(a, y, b) && (!v.empty(a, y, b) || !v.empty(a, y + 1, b))) continue;
                    v.ents.add(new Vox.Ent(a + .5, y, b + .5, Survivors.marker(Survivors.Side.HOSTILE, q.seed, r.next(), 8)));
                    break;
                }
            }
        }
        for (int k = -1; k <= 1; k += 2) { // aviso en la entrada
            Vox v = new Vox(1, 6, 1, 0);
            v.fill(0, 1, 0, 0, 4, 0, "spruce_fence"); v.set(0, 5, 0, Survivors.Side.HOSTILE.color + "_banner[rotation=" + q.gate.get2DDataValue() * 4 + "]");
            put(l, q, v, N, q.gate.getStepX() * (q.R + 21) + q.gate.getClockWise().getStepX() * 5 * k, q.gate.getStepZ() * (q.R + 21) + q.gate.getClockWise().getStepZ() * 5 * k, q.g);
        }
    }

    /** Los generadores de la mina trabajan más que los de la ciudad, y sus zombies llevan casco: aguantan el sol del cráter. */
    private static void shift(CompoundTag t) {
        t.putShort("MinSpawnDelay", (short) 160); t.putShort("MaxSpawnDelay", (short) 480);
        t.putShort("MaxNearbyEntities", (short) 7); t.putShort("RequiredPlayerRange", (short) 24);
        helmet(t.getCompound("SpawnData").getCompound("entity"));
        ListTag l = t.getList("SpawnPotentials", 10);
        for (int k = 0; k < l.size(); k++) helmet(l.getCompound(k).getCompound("data").getCompound("entity"));
    }

    private static void helmet(CompoundTag e) {
        if (!e.getString("id").startsWith("minecraft:zombie")) return;
        ListTag a = e.getList("ArmorItems", 10);
        if (a.size() == 4 && a.getCompound(3).contains("id")) return;
        while (a.size() < 4) a.add(new CompoundTag());
        CompoundTag h = new CompoundTag(), c = new CompoundTag(), rgb = new CompoundTag();
        rgb.putInt("rgb", 0xF2B619); c.put("minecraft:dyed_color", rgb);
        h.putString("id", "minecraft:leather_helmet"); h.putInt("count", 1); h.put("components", c);
        a.set(3, h);
        e.put("ArmorItems", a);
        ListTag d = new ListTag();
        for (int k = 0; k < 4; k++) d.add(FloatTag.valueOf(k < 3 ? .085f : .02f));
        e.put("ArmorDropChances", d);
    }

    /** Socavón de unos pocos bloques en la pared, medio cegado, con un nido dentro. */
    private static boolean den(List<Item> l, Quarry q, Rand r, Direction a, int turn, int o) {
        int d = face(q, a, turn, o), lo = d, hi = d;
        for (int k = -3; k <= 3; k++) { int e = face(q, a, turn, o + k); lo = Math.min(lo, e); hi = Math.max(hi, e); }
        if (hi - lo > 4 || hi >= q.reach() || a == q.gate && turn < 2) return false;
        int y = foot(q, a, lo - 5, o);
        for (int k = -3; k <= 3; k += 3) if (Math.abs(foot(q, a, lo - 5, o + k) - y) > 1) return false;
        for (int e = hi; e < hi + 7; e++) for (int k = -3; k <= 3; k++) { // que quede entero dentro de la roca
            int x = q.x + a.getStepX() * e - a.getStepZ() * (o + k), z = q.z + a.getStepZ() * e + a.getStepX() * (o + k);
            double m = q.rim(x, z);
            if (q.ground2(x, z, m, m >= q.R ? -1 : q.down(m, q.turn(x, z))) >> 1 < y + 4) return false;
        }
        Vox v = den(r, hi - lo + 4, turn > q.turns * .7);
        Finish.connect(v);
        Vox w = v.facing(a.getOpposite());
        int b = lo - 4 + v.sz / 2;
        Item n = new Item(w, q.x + a.getStepX() * b - a.getStepZ() * o - w.sx / 2, y - w.g, q.z + a.getStepZ() * b + a.getStepX() * o - w.sz / 2);
        if (hits(l, n.x0 - 1, n.y0 - 1, n.z0 - 1, n.x0 + w.sx, n.y0 + w.sy, n.z0 + w.sz)) return false;
        l.add(n);
        return true;
    }

    /** ¿Toca esa caja alguna de las piezas? */
    static boolean hits(List<Item> l, int x0, int y0, int z0, int x1, int y1, int z1) {
        for (Item o : l) if (x0 < o.x0 + o.v.sx && o.x0 <= x1 && y0 < o.y0 + o.v.sy && o.y0 <= y1 && z0 < o.z0 + o.v.sz && o.z0 <= z1) return true;
        return false;
    }

    /** La boca mira al norte; las pre primeras filas solo despejan el derrubio. */
    private static Vox den(Rand r, int pre, boolean dark) {
        Vox v = new Vox(7, 6, pre + 6, 1);
        String rock = dark ? MIXED : "stone*5,andesite*2,cobblestone,granite";
        v.fill(0, 0, pre, 6, 5, pre + 5, B.mix(rock), r.next());
        v.fill(1, 2, 0, 5, 4, pre + 4, B.AIR);
        v.fill(1, 1, 0, 5, 1, pre + 4, B.mix("gravel*4,cobbled_deepslate*2,coarse_dirt*2"), r.next());
        for (int x : new int[]{1, 5}) for (int z = pre; z < pre + 2; z++) for (int y = 2, h = r.i(2, 4); y <= h; y++) v.set(x, y, z, r.pick("cobblestone", dark ? "cobbled_deepslate" : "andesite", "gravel"));
        if (r.chance(.5)) v.set(3, 4, pre, "cobweb");
        for (int x : new int[]{1, 5}) if (r.chance(.6)) v.set(x, 2, pre + 4, r.pick("cobweb", "cobblestone"));
        new Rooms(v, r).spawner(3, 2, pre + 3, r.chance(.2) ? Mobs.Kind.SPECIAL : r.chance(.5) ? Mobs.Kind.SEWER : Mobs.Kind.WALKERS);
        return v;
    }

    /** Vuelta al azar, de 1 al fondo, más probable cuanto más abajo. */
    private static int deep(Quarry q, Rand r) { return 1 + (int) (q.turns * Math.sqrt(r.d(.04, .999))); }

    /** Distancia a la que está la pared de fuera de esa vuelta, saliendo del centro hacia a con o bloques de desvío. */
    private static int face(Quarry q, Direction a, int turn, int o) {
        for (int d = 4; d < q.reach(); d++) {
            int x = q.x + a.getStepX() * d - a.getStepZ() * o, z = q.z + a.getStepZ() * d + a.getStepX() * o;
            if (Math.floor((q.R - q.rim(x, z)) / q.lane - q.turn(x, z)) < turn) return d;
        }
        return q.reach();
    }

    /** Nivel del suelo delante de una pared. */
    private static int foot(Quarry q, Direction a, int d, int o) { int x = q.x + a.getStepX() * d - a.getStepZ() * o, z = q.z + a.getStepZ() * d + a.getStepX() * o; return q.floor2(q.down(q.rim(x, z), q.turn(x, z))) >> 1; }

    /** Galería excavada en la pared de esa vuelta. */
    private static boolean adit(List<Item> l, Quarry q, Rand r, Direction a, int turn, int o, boolean big) {
        int half = 3, d = face(q, a, turn, o), lo = d, hi = d;
        for (int k = -half; k <= half; k++) { int e = face(q, a, turn, o + k); lo = Math.min(lo, e); hi = Math.max(hi, e); }
        if (hi - lo > 3 || a == q.gate && turn < 2) return false;
        int y = foot(q, a, lo - 5, o);
        for (int k = -half; k <= half; k += half) if (Math.abs(foot(q, a, lo - 5, o + k) - y) > 1) return false;
        Vox v = big ? works(r, hi - lo + 4) : adit(r, hi - lo + 4);
        put(l, q, v, a.getOpposite(), a.getStepX() * (lo - 4 + v.sz / 2) - a.getStepZ() * o, a.getStepZ() * (lo - 4 + v.sz / 2) + a.getStepX() * o, y);
        return true;
    }

    /** Caseta de obra al pie de la pared de una vuelta. */
    private static boolean hut(List<Item> l, Quarry q, Rand r, Direction a, int turn, int o) {
        int d = face(q, a, turn, o);
        for (int k = -3; k <= 3; k += 3) if (Math.abs(face(q, a, turn, o + k) - d) > 3 || Math.abs(foot(q, a, d - 6, o + k) - foot(q, a, d - 6, o)) > 1) return false;
        put(l, q, cabin(r), a.getOpposite(), a.getStepX() * (d - 5) - a.getStepZ() * o, a.getStepZ() * (d - 5) + a.getStepX() * o, foot(q, a, d - 6, o));
        return true;
    }

    /** Algo suelto en el fondo. */
    private static void floor(List<Item> l, Quarry q, Vox v, Direction f, Rand r, int k) {
        double max = q.R - q.turns * q.lane - 12;
        for (int t = 0; t < 40; t++) {
            double a = r.d(0, Math.PI * 2), d = max * Math.sqrt(r.d()) * (k == 0 ? .3 : 1);
            int dx = (int) (Math.cos(a) * d), dz = (int) (Math.sin(a) * d), bad = 0;
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) { double b = q.bed(q.x + dx + i * 6, q.z + dz + j * 6); if (b < .33 || b > (q.size == 0 ? .52 : .6)) bad++; }
            for (Item o : l) if (Math.abs(o.x0 + o.v.sx / 2 - q.x - dx) < 14 && Math.abs(o.z0 + o.v.sz / 2 - q.z - dz) < 14) bad = 9;
            if (bad > t / 8) continue;
            put(l, q, v, f, dx, dz, q.g - q.depth());
            return;
        }
    }

    /** Una pieza suelta, para verla con las órdenes de prueba. */
    public static Vox piece(int k, Rand r) { Vox v = switch (k) { case 0 -> shed(r); case 1 -> plant(r); case 2 -> post(r, true); case 3 -> crane(r); case 4 -> digger(r); case 5 -> adit(r, 2); case 6 -> works(r, 2); case 7 -> cabin(r); case 8 -> nest(r); case 10 -> den(r, 2, false); default -> pile(r, true); }; Finish.connect(v); return v; }

    /** Centra el volumen, ya girado, a (dx,dz) del centro del cráter. */
    private static void put(List<Item> l, Quarry q, Vox v, Direction f, int dx, int dz, int g) {
        Finish.connect(v);
        Vox o = v.facing(f);
        l.add(new Item(o, q.x + dx - o.sx / 2, g - o.g, q.z + dz - o.sz / 2));
    }

    /** Arrimado a la pared de la rampa, tras down vueltas de bajada: 0, barril de los mineros; 1, nido de infectados; 2, acopio de mineral. */
    private static void wall(List<Item> l, Quarry q, Rand r, double down, int what) {
        double t = (down - Math.floor(down)) * q.spin * 2 * Math.PI + Math.atan2(q.gate.getStepZ(), q.gate.getStepX()), in = (q.lane < 11 ? 1.2 : 3.8) + (what == 2 ? 1.5 : what);
        for (int d = q.reach(); d > 4; d--) {
            int x = q.x + (int) Math.round(Math.cos(t) * d), z = q.z + (int) Math.round(Math.sin(t) * d);
            double rim = q.rim(x, z), n = q.down(rim, q.turn(x, z));
            if (Math.abs(n - down) > .2 || q.R - rim - n * q.lane < in) continue;
            Vox v = what == 1 ? nest(r) : what == 2 ? pile(r, false) : new Vox(1, 3, 1, 0);
            int x0 = x - v.sx / 2, z0 = z - v.sz / 2;
            for (Item o : l) if (x0 < o.x0 + o.v.sx + 1 && o.x0 < x0 + v.sx + 1 && z0 < o.z0 + o.v.sz + 1 && o.z0 < z0 + v.sz + 1) return;
            if (what == 0) {
                new Rooms(v, r).loot(0, 1, 0, down > q.turns * .6 ? "mine_deep" : "mine", Direction.UP);
                if (r.chance(.6)) v.set(0, 2, 0, r.pick("lantern", "stone_pressure_plate", "candle[candles=2]"));
            }
            l.add(new Item(v, x0, (q.floor2(n) >> 1) - v.g, z0));
            return;
        }
    }

    /** Spawner entre restos, bajo un cobertizo medio caído. */
    private static Vox nest(Rand r) {
        Vox v = new Vox(3, 4, 3, 0);
        v.fill(0, 0, 0, 2, 0, 2, B.mix("coarse_dirt*3,gravel*2,cobblestone,rooted_dirt"), r.next());
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) if (x != 1 && z != 1) v.set(x, 1, z, r.pick("cobblestone", "cobbled_deepslate", "bone_block", "cobblestone_slab", "air", "cobweb"));
        new Rooms(v, r).spawner(1, 1, 1, Mobs.Kind.WALKERS);
        if (r.chance(.4)) new Rooms(v, r).loot(1, 1, r.pick(0, 2), "mine", Direction.UP);
        r = r.fork(7);
        boolean flip = r.chance(.5);
        for (int k = 0; k <= 2; k += 2) v.fill(k, 1, flip ? 2 - k : k, k, 2, flip ? 2 - k : k, "spruce_fence");
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) if (x == 1 || (z == (flip ? 2 - x : x)) || r.chance(.7)) v.set(x, 3, z, r.pick("waxed_weathered_cut_copper_slab", "waxed_weathered_cut_copper_slab", "waxed_oxidized_cut_copper_slab", "spruce_slab"));
        return v;
    }

    /** Acopio de mineral que nadie recogió. */
    private static Vox pile(Rand r, boolean big) {
        int s = big ? 9 : 5;
        Vox v = new Vox(s, big ? 6 : 4, s, 0);
        String core = r.pick("raw_iron_block", "raw_copper_block", "raw_gold_block", "create:raw_zinc_block|raw_iron_block", "coal_block");
        for (int x = 0; x < s; x++) for (int z = 0; z < s; z++) for (int y = 0; y < v.sy - 1; y++) if (Math.hypot(x - s / 2, z - s / 2) + y * (big ? 1.1 : 1) + r.d(-.4, .4) < s / 2. - .1) v.set(x, y + 1, z, r.chance(core.startsWith("raw_gold") ? .09 : .225) ? core : r.pick("cobblestone", "andesite", "cobbled_deepslate", "tuff"));
        // nada en el aire
        for (int x = 0; x < s; x++) for (int z = 0; z < s; z++) for (int y = 2; y < v.sy; y++) if (v.empty(x, y - 1, z)) v.set(x, y, z, (net.minecraft.world.level.block.state.BlockState) null);
        return v;
    }

    /** Caseta de obra de chapa, con quien se quedó dentro. */
    private static Vox cabin(Rand r) {
        Vox v = new Vox(7, 7, 6, 1);
        v.fill(0, 0, 0, 6, 1, 5, B.mix("cobblestone*3,andesite,gravel"), r.next());
        v.walls(0, 2, 0, 6, 4, 5, B.mix(r.pick("yellow_terracotta*4,createdeco:industrial_iron_sheet_metal|light_gray_terracotta", "createdeco:industrial_iron_sheet_metal|light_gray_terracotta*5,light_gray_terracotta", "spruce_planks*5,stripped_spruce_wood")), r.next());
        v.fill(1, 2, 1, 5, 4, 4, B.AIR);
        v.fill(0, 5, 0, 6, 5, 5, B.mix("waxed_weathered_cut_copper_slab*4,waxed_oxidized_cut_copper_slab,waxed_exposed_cut_copper_slab"), r.next());
        v.fill(0, 6, 0, 6, 6, 5, B.AIR);
        v.fill(3, 2, 0, 3, 3, 0, B.AIR);
        if (r.chance(.5)) v.door(3, 2, 0, "iron_door", N, true, false);
        v.set(1, 3, 0, r.chance(.6) ? "glass_pane" : "air"); v.set(5, 3, 0, r.chance(.6) ? "glass_pane" : "air");
        Rooms m = new Rooms(v, r);
        m.wood = "spruce";
        m.loot(1, 2, 4, "mine"); m.loot(5, 2, 4, r.pick("workshop", "mine_deep"));
        m.table(1, 2, 2); m.chair(2, 2, 2, W);
        if (r.chance(.5)) v.set(3, 4, 2, "lantern[hanging=true]");
        m.spawner(4, 2, 3, r.chance(.25) ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS);
        return v;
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
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = 0; y < 3; y++) if (Math.hypot(x, z) + y * .9 + r.d(-.3, .3) < 2.1 && v.empty(cx + x, 2 + y, cz + z)) v.set(cx + x, 2 + y, cz + z, y < 2 && r.chance(.15) ? core : r.pick(m));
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
    static Vox crane(Rand r) {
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

    private static final String MIXED = "tuff*3,deepslate*5,cobbled_deepslate*2,smooth_basalt", RICH = "deepslate*10,tuff*5,deepslate_diamond_ore*2,deepslate_gold_ore*2,deepslate_redstone_ore*2,create:deepslate_zinc_ore|deepslate_iron_ore*2,deepslate_lapis_ore,deepslate_emerald_ore";

    /** Galería entibada con vía y vagonetas; la boca mira al norte y las pre primeras filas solo despejan el derrubio. */
    private static Vox adit(Rand r, int pre) {
        int p = pre - 2;
        Vox v = new Vox(7, 7, 16 + p, 1);
        v.fill(0, 0, pre, 6, 6, 9 + p, B.mix(MIXED), r.next()); v.fill(0, 0, 10 + p, 6, 6, 15 + p, B.mix(RICH), r.next());
        v.fill(1, 2, 0, 5, 4, 14 + p, B.AIR);
        v.fill(2, 5, 3 + p, 4, 5, 12 + p, B.AIR);
        v.fill(1, 1, 0, 5, 1, 14 + p, B.mix("gravel*4,cobbled_deepslate*2,coarse_dirt*2"), r.next());
        for (int z = pre; z < 14 + p; z += 4) frame(v, r, z);
        v.set(3, 4, 6 + p, "lantern[hanging=true]");
        for (int z = 0; z < 12 + p; z++) if (z != 7 + p) v.set(3, 2, z, "rail[shape=north_south]");
        for (int z : new int[]{3 + p, 9 + p}) cart(v, 3.5, z + .5);
        Rooms m = new Rooms(v, r);
        m.loot(1, 2, 13 + p, "mine_deep"); m.loot(5, 2, 14 + p, "mine_deep"); m.loot(1, 2, 4 + p, "mine");
        m.spawner(4, 2, 13 + p, Mobs.Kind.SEWER);
        v.set(5, 2, 8 + p, "tnt"); v.set(5, 3, 8 + p, "spruce_wall_sign[facing=west]");
        v.tag(5, 3, 8 + p, Arch.signTag("red", false, "NO ENCENDER", "hay alguien", "al otro lado", ""));
        return v;
    }

    private static void frame(Vox v, Rand r, int z) {
        int c = v.sx / 2;
        v.fill(c - 2, 2, z, c - 2, 4, z, "stripped_spruce_log"); v.fill(c + 2, 2, z, c + 2, 4, z, "stripped_spruce_log"); v.fill(c - 2, 5, z, c + 2, 5, z, "stripped_spruce_log[axis=x]");
        if (r.chance(.7)) v.set(c + 1, 4, z, "createdeco:yellow_andesite_lamp[facing=down,lit=false]|lantern[hanging=true]");
        if (r.chance(.4)) v.set(c - 1, 4, z, "cobweb");
    }

    private static void cart(Vox v, double x, double z) { CompoundTag t = new CompoundTag(); t.putString("id", "minecraft:minecart"); v.ents.add(new Vox.Ent(x, 2.1, z, t)); }

    /** Labor grande: túnel, cruce con dos ramales y una sala al fondo con lo mejor y quien lo guarda. */
    private static Vox works(Rand r, int pre) {
        int W = 19, c = W / 2, D = pre + 30, x1 = pre + 11, s0 = pre + 19;
        Vox v = new Vox(W, 8, D, 1);
        B.Mix rock = B.mix(MIXED), rich = B.mix(RICH), floor = B.mix("gravel*4,cobbled_deepslate*2,coarse_dirt*2");
        v.fill(c - 3, 0, pre, c + 3, 6, s0, rock, r.next());
        v.fill(0, 0, x1 - 3, W - 1, 6, x1 + 3, rock, r.next());
        v.fill(1, 0, s0, W - 2, 7, D - 1, rich, r.next());
        v.fill(c - 2, 2, 0, c + 2, 4, s0, B.AIR); v.fill(c - 1, 5, pre + 1, c + 1, 5, s0, B.AIR); v.fill(c - 2, 1, 0, c + 2, 1, s0, floor, r.next());
        v.fill(1, 2, x1 - 2, W - 2, 4, x1 + 2, B.AIR); v.fill(1, 1, x1 - 2, W - 2, 1, x1 + 2, floor, r.next());
        v.fill(2, 2, s0 + 1, W - 3, 5, D - 2, B.AIR); v.fill(2, 1, s0 + 1, W - 3, 1, D - 2, floor, r.next());
        for (int x : new int[]{c - 4, c + 4}) for (int z : new int[]{s0 + 3, s0 + 7}) { v.fill(x, 2, z, x, 5, z, "stripped_spruce_log"); if (r.chance(.6)) v.set(x + 1, 5, z, "cobweb"); }
        for (int z = pre; z < s0; z += 4) if (Math.abs(z - x1) > 2) frame(v, r, z);
        v.set(c, 4, pre + 4, "lantern[hanging=true]"); v.set(c, 5, s0 + 5, "lantern[hanging=true]");
        for (int z = 0; z < s0 + 6; z++) if (r.chance(.9)) v.set(c, 2, z, "rail[shape=north_south]");
        v.set(c, 2, pre + 5, "rail[shape=north_south]"); cart(v, c + .5, pre + 5.5);
        Rooms m = new Rooms(v, r);
        m.loot(1, 2, x1 - 1, "mine"); m.loot(W - 2, 2, x1 + 1, "workshop");
        m.spawner(2, 2, x1 + 1, Mobs.Kind.SEWER);
        m.loot(2, 2, D - 2, "mine_deep"); m.loot(W - 3, 2, D - 2, "mine_deep"); m.loot(c + 2, 2, D - 2, "mine_deep"); m.loot(c - 2, 2, D - 2, "workshop");
        m.spawner(W - 5, 2, s0 + 5, Mobs.Kind.SEWER); m.spawner(4, 2, s0 + 5, Mobs.Kind.SPECIAL);
        v.set(W - 3, 2, x1 - 2, "tnt"); v.set(W - 3, 2, x1 - 1, "tnt");
        return v;
    }
}
