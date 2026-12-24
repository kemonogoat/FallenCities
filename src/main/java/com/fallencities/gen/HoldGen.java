package com.fallencities.gen;

import com.fallencities.Struct;
import com.fallencities.Survivors;
import com.fallencities.build.B;
import com.fallencities.build.Rooms;
import com.fallencities.build.Vox;
import com.fallencities.plan.City;
import com.fallencities.plan.Hold;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Fortifica el edificio que ocupan los supervivientes: se dibuja encima del ya construido, sin rehacerlo. */
public final class HoldGen {
    private static final int[][] DIR = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}}, RING = {{0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}};
    private static final Direction[] FACE = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    /** Bloque suelto en coordenadas del mundo; solo se pone si ahí hay aire. */
    private record Extra(int x, int y, int z, BlockState s) {}

    /** low = capa del edificio en la que empieza el volumen. */
    private record Plan(Vox v, List<Extra> extra, int low) {}

    static void run(W w, City c) {
        Hold h = Hold.of(c);
        if (h == null || h.lot.x1 < w.x0 - 8 || h.lot.x0 > w.x0 + 23 || h.lot.z1 < w.z0 - 8 || h.lot.z0 > w.z0 + 23) return;
        Struct old = w.struct;
        w.struct = Struct.SURVIVOR_BASE;
        Plan p = plan(h);
        LandmarkGen.blit(w, p.v, h.lot.x0, h.lot.level, h.lot.z0);
        for (Extra e : p.extra) if (w.get(e.x, e.y, e.z).isAir()) w.set(e.x, e.y, e.z, e.s);
        front(w, h);
        w.struct = old;
    }

    /** Campamentos de las azoteas. */
    static void roofs(W w, City c) {
        for (Hold h : Hold.roofs(c)) {
            if (h.lot.x1 < w.x0 || h.lot.x0 > w.x0 + 15 || h.lot.z1 < w.z0 || h.lot.z0 > w.z0 + 15) continue;
            Plan p = camp(h);
            LandmarkGen.blit(w, p.v, h.lot.x0, h.lot.level + p.low, h.lot.z0);
        }
    }

    private static Plan camp(Hold h) {
        synchronized (h) {
            if (h.cache == null) h.cache = new HoldGen(h).top();
            return (Plan) h.cache;
        }
    }

    /** Lo que hay en esa azotea, para las pruebas: {altura sobre la calle, gente}, o null si no cabía nada. */
    public static int[] height(Hold h) { Plan p = camp(h); return p.v.ents.isEmpty() ? null : new int[]{p.low + BELOW, p.v.ents.size()}; }

    /** Lo que se dibuja encima del edificio, en sus mismas coordenadas; lo miran también las pruebas. */
    public static Vox overlay(Hold h) { return plan(h).v; }

    private static Plan plan(Hold h) {
        synchronized (h) {
            if (h.cache == null) h.cache = new HoldGen(h).make();
            return (Plan) h.cache;
        }
    }

    /** Parapeto de sacos en la acera, a tres bloques de la fachada, con dos pasos. Sigue la altura de la calle. */
    private static void front(W w, Hold h) {
        var q = h.lot;
        Direction f = q.front, s = f.getClockWise();
        boolean ax = f.getAxis() == Direction.Axis.X;
        int len = ax ? q.z1 - q.z0 + 1 : q.x1 - q.x0 + 1, ox = f == Direction.EAST ? q.x1 : q.x0, oz = f == Direction.SOUTH ? q.z1 : q.z0;
        for (int k = 1; k < len - 1; k++) {
            if (Math.abs(k - len / 3) < 2 || Math.abs(k - len * 2 / 3) < 2) continue;
            int d = (k / 5 & 1) == 0 ? 3 : 2, x = ox + f.getStepX() * d + (ax ? 0 : k), z = oz + f.getStepZ() * d + (ax ? k : 0);
            if (!w.in(x, z)) continue;
            double t = Rand.at(h.seed, x, z);
            if (t < .12) continue;
            for (int y = q.level + 4; y > q.level - 5; y--) {
                BlockState b = w.get(x, y, z);
                if (b.isAir()) continue;
                if (!W.ground(b) || b.hasBlockEntity() || !w.get(x, y + 1, z).isAir()) break;
                w.set(x, y + 1, z, "packed_mud");
                if (t < .8) w.set(x, y + 2, z, k % 9 == 4 ? "spruce_fence" : "mud_brick_slab");
                if (k % 9 == 4) { w.set(x, y + 2, z, "spruce_fence"); w.set(x, y + 3, z, h.side.color + "_banner[rotation=" + f.get2DDataValue() * 4 + "]"); }
                break;
            }
        }
    }

    /* ---------- por dentro ---------- */

    private final Hold h;
    private final Vox v, o;
    private final Hold.Walk w;
    private final Rand r;
    private final Rooms rooms;
    private final List<int[]> posts = new ArrayList<>();
    private final List<Extra> extra = new ArrayList<>();
    private int arms;

    private HoldGen(Hold h) {
        this.h = h;
        v = h.lot.vox();
        o = new Vox(v.sx, v.sy + 8, v.sz, v.g);
        w = new Hold.Walk(v);
        r = new Rand(h.seed);
        rooms = new Rooms(o, r.fork(1));
        rooms.wood = "spruce"; rooms.color = h.side.color;
    }

    private Plan make() {
        calm();
        shutters(r.fork(2));
        Map<Integer, List<int[]>> f = w.floors();
        rooms(f, r.fork(3));
        roof(r.fork(4));
        banners();
        guards(f, r.fork(5));
        return new Plan(o, extra, 0);
    }

    /** Capas que se guardan por debajo de la azotea, para la escala, y por encima. */
    private static final int BELOW = 10, ABOVE = 8;

    /** Solo el campamento de la azotea. Se guarda la rodaja que ocupa: los edificios son los más grandes de la ciudad. */
    private Plan top() {
        int y = roof(r.fork(4), true);
        if (y == 0) return new Plan(new Vox(1, 1, 1, 0), extra, 0);
        for (int[] p : posts) o.ents.add(new Vox.Ent(p[0] + .5, p[1], p[2] + .5, Survivors.marker(h.side, h.seed, r.next(), 5)));
        int low = Math.max(0, y - BELOW), high = Math.min(o.sy, y + ABOVE);
        Vox c = new Vox(o.sx, high - low, o.sz, 0);
        c.paste(o, 0, -low, 0);
        return new Plan(c, extra, low - v.g);
    }

    /** Tiendas, hoguera, cajas y gente alrededor, donde quede sitio llano. */
    private void tents(List<int[]> flat, int y, Rand r) {
        java.util.Set<Long> free = new java.util.HashSet<>();
        for (int[] p : flat) if (o.empty(p[0], y, p[2])) free.add(com.fallencities.util.Memo.key(p[0], p[2]));
        for (int[] p : posts) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) free.remove(com.fallencities.util.Memo.key(p[0] + a, p[2] + b));
        List<int[]> at = new ArrayList<>(flat);
        for (int k = at.size() - 1; k > 0; k--) java.util.Collections.swap(at, k, r.i(k + 1));
        int[] f = spot(at, free, 3, 3);
        if (f != null) {
            int x = f[0] + 1, z = f[2] + 1;
            o.set(x, y, z, "campfire[lit=true]");
            for (int k = 0; k < 4; k++) if (r.chance(.7)) o.set(x + DIR[k][0], y, z + DIR[k][1], k % 2 == 0 ? "stripped_spruce_log[axis=x]" : "stripped_spruce_log[axis=z]");
        }
        for (int k = 0, n = flat.size() > 260 ? 4 : flat.size() > 130 ? 3 : 2; k < n; k++) {
            boolean ax = r.chance(.5);
            int[] p = spot(at, free, ax ? 6 : 5, ax ? 5 : 6);
            if (p == null) p = spot(at, free, (ax = !ax) ? 6 : 5, ax ? 5 : 6);
            if (p == null) break;
            tent(p[0], y, p[2], ax, r.pick("green", "gray", "brown", "black"), k == 0 ? "hold_armory" : k == 1 ? "guns" : "hold", r);
        }
        for (int k = 0; k < 4; k++) {
            int[] p = spot(at, free, 2, 2);
            if (p == null) break;
            for (int q = 0; q < 4; q++) if (r.chance(.75)) { o.set(p[0] + q % 2, y, p[2] + q / 2, r.pick("spruce_planks", "create:cardboard_block|composter", "hay_block", "stripped_spruce_log")); if (r.chance(.3)) o.set(p[0] + q % 2, y + 1, p[2] + q / 2, "spruce_planks"); }
            if (k < 2) rooms.loot(p[0], y, p[2], k == 0 ? "hold" : "camp", Direction.UP);
        }
        int most = posts.size() + (flat.size() > 200 ? 5 : 3);
        for (int[] p : at) { if (posts.size() >= most) break; if (free.contains(com.fallencities.util.Memo.key(p[0], p[2])) && posts.stream().allMatch(q -> Math.abs(q[0] - p[0]) + Math.abs(q[2] - p[2]) > 3)) posts.add(p); }
    }

    /** Esquina de un rectángulo libre de w x d, que deja ocupado con un pasillo alrededor. */
    private static int[] spot(List<int[]> at, java.util.Set<Long> free, int w, int d) {
        next:
        for (int[] p : at) {
            for (int a = 0; a < w; a++) for (int b = 0; b < d; b++) if (!free.contains(com.fallencities.util.Memo.key(p[0] + a, p[2] + b))) continue next;
            for (int a = -1; a <= w; a++) for (int b = -1; b <= d; b++) free.remove(com.fallencities.util.Memo.key(p[0] + a, p[2] + b));
            return p;
        }
        return null;
    }

    /** Tienda de lona a dos aguas de cinco de ancho y seis de fondo, con el fondo cerrado, dos jergones y una caja. */
    private void tent(int x, int y, int z, boolean ax, String c, String loot, Rand r) {
        for (int d = 0; d < 6; d++) for (int a = 0; a < 5; a++) {
            int q = Math.min(a, 4 - a), px = ax ? x + d : x + a, pz = ax ? z + a : z + d;
            o.set(px, y + q, pz, c + "_wool");
            if (d == 5) for (int k = 0; k < q; k++) o.set(px, y + k, pz, c + "_wool");
            else if (q > 0) for (int k = 0; k < q; k++) if (o.get(px, y + k, pz) == null) o.set(px, y + k, pz, k == 0 && d > 0 ? h.side.color + "_carpet" : "air");
        }
        int mx = ax ? x + 4 : x + 2, mz = ax ? z + 2 : z + 4;
        rooms.loot(mx, y, mz, loot, Direction.UP);
        o.set(ax ? x + 3 : x + 1, y, ax ? z + 1 : z + 3, "hay_block");
    }

    /** Fuera los spawners del edificio. */
    private void calm() {
        BlockState sp = B.s("spawner");
        for (int i : v.tags.keySet()) { int x = i % v.sx, y = i / (v.sx * v.sz), z = i % (v.sx * v.sz) / v.sx; if (v.get(x, y, z) == sp) o.set(x, y, z, B.AIR); }
    }

    /** Ventanas de abajo cegadas con tablas, y las de arriba solo a medias, como troneras. */
    private void shutters(Rand r) {
        Map<BlockState, Boolean> glass = new java.util.IdentityHashMap<>();
        for (int y = v.g; y < Math.min(v.sy, v.g + 14); y++) for (int k = 0; k < 4; k++) {
            Direction in = FACE[k].getOpposite();
            boolean ax = in.getAxis() == Direction.Axis.X;
            for (int q = 0; q < (ax ? v.sz : v.sx); q++) {
                int x = ax ? in == Direction.EAST ? 0 : v.sx - 1 : q, z = ax ? q : in == Direction.SOUTH ? 0 : v.sz - 1, t = 0;
                for (; t < 14 && v.empty(x, y, z); t++) { x += in.getStepX(); z += in.getStepZ(); }
                BlockState b = v.get(x, y, z);
                if (t == 14 || b == null || o.get(x, y, z) != null || !glass.computeIfAbsent(b, i -> net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(i.getBlock()).getPath().contains("glass"))) continue;
                double d = r.d();
                if (y <= v.g + 4) o.set(x, y, z, d < .7 ? "spruce_planks" : d < .85 ? "stripped_spruce_log" : "iron_bars");
                else if (d < .4) o.set(x, y, z, d < .3 ? "spruce_planks" : "iron_bars");
            }
        }
    }

    /** Cocina y taller abajo, camas y despensa en medio y la armería en la planta más alta. */
    private void rooms(Map<Integer, List<int[]>> floors, Rand r) {
        int most = floors.values().stream().mapToInt(List::size).max().orElse(0), n = 0, beds = 0;
        List<Integer> ys = new ArrayList<>(floors.keySet());
        ys.removeIf(y -> floors.get(y).size() * 3 < most); // rellanos y altillos no
        for (int k = ys.size() - 1; k >= 0 && arms < 2; k--) cluster(floors.get(ys.get(k)), r, 7, "hold_armory", "gun", "hold_armory", "target", "hold_armory", "crate", "grind");
        for (int y : ys) {
            List<int[]> l = floors.get(y);
            boolean first = n == 0;
            if (first) cluster(l, r, 6, "smoker", "crafting", "hold", "cauldron", "hold", "hay");
            if (first || n == 1) cluster(l, r, 5, "anvil", "smithing", "crate", "hold", "crate");
            if (beds < 16) { int q = Math.min(8, l.size() / 14 + 2); beds += cluster(l, r, q + 1, "bed", "bed", "hold", "bed", "bed", "bed", "bed", "bed", "bed"); }
            if (!first || ys.size() == 1) cluster(l, r, 4, "crate", "hold", "hay", "crate");
            // farolillos: donde hay gente hay luz
            int lamps = Math.min(9, 2 + l.size() / 60);
            for (int k = 0; k < lamps * 8 && lamps > 0; k++) { int[] p = r.pick(l); if (wall(p[0], p[1], p[2]) != null && can(p[0], p[1], p[2])) { put(p, "lantern", false); lamps--; } }
            n++;
        }
    }

    private void put(int[] p, String s, boolean tall) { o.set(p[0], p[1], p[2], s); close(p, tall); }

    private void close(int[] p, boolean tall) { w.open[w.i(p[0], p[1], p[2])] = false; if (tall) w.open[w.i(p[0], p[1] + 1, p[2])] = false; }

    /** Varias piezas juntas contra las paredes de una misma planta, donde más sitio haya de unos cuantos al azar. Devuelve cuántas camas puso. */
    private int cluster(List<int[]> l, Rand r, int n, String... what) {
        int beds = 0;
        List<int[]> near = List.of();
        int[] c = null;
        for (int t = 0; t < 14 && near.size() < n * 3; t++) {
            int[] q = r.pick(l);
            List<int[]> o = new ArrayList<>();
            for (int[] p : l) if (Math.abs(p[0] - q[0]) < 7 && Math.abs(p[2] - q[2]) < 7 && wall(p[0], p[1], p[2]) != null && can(p[0], p[1], p[2])) o.add(p);
            if (o.size() > near.size()) { near = o; c = q; }
        }
        if (c != null) {
            int cx = c[0], cz = c[2];
            near.sort(Comparator.comparingInt(p -> Math.abs(p[0] - cx) + Math.abs(p[2] - cz)));
            int k = 0;
            for (int[] p : near) {
                if (k >= Math.min(n, what.length)) break;
                Direction f = wall(p[0], p[1], p[2]);
                if (f == null || !can(p[0], p[1], p[2])) continue;
                String s = what[k];
                if (s.equals("bed")) {
                    int[] q = {p[0] + f.getStepX(), p[1], p[2] + f.getStepZ()};
                    if (!w.stand(q[0], q[1], q[2]) || !v.empty(q[0], q[1], q[2]) || !v.in(q[0], q[1], q[2])) continue;
                    close(p, false);
                    if (!can(q[0], q[1], q[2])) { w.open[w.i(p[0], p[1], p[2])] = true; continue; }
                    close(q, false);
                    String b = h.side.color + "_bed[facing=" + f.getOpposite().getName() + ",part=";
                    o.set(p[0], p[1], p[2], b + "head]"); o.set(q[0], q[1], q[2], b + "foot]");
                    beds++;
                } else piece(s, p, f, r);
                k++;
            }
        }
        return beds;
    }

    private void piece(String s, int[] p, Direction f, Rand r) {
        int x = p[0], y = p[1], z = p[2];
        switch (s) {
            case "hold", "hold_armory" -> { if (s.equals("hold_armory")) arms++; rooms.loot(x, y, z, s); close(p, false); }
            case "smoker" -> { o.set(x, y, z, B.f("smoker[lit=true]", f)); close(p, false); }
            case "crafting" -> put(p, "crafting_table", false);
            case "cauldron" -> put(p, "water_cauldron[level=3]", false);
            case "hay" -> put(p, "hay_block", false);
            case "anvil" -> { o.set(x, y, z, B.f("chipped_anvil", f.getClockWise())); close(p, false); }
            case "smithing" -> put(p, "smithing_table", false);
            case "gun" -> put(p, "smithing_table", false);
            case "target" -> put(p, "target", false);
            case "grind" -> { o.set(x, y, z, B.f("grindstone[face=floor]", f)); close(p, false); }
            default -> {
                String c = r.pick("create:cardboard_block|composter", "spruce_planks", "stripped_spruce_log");
                boolean two = r.chance(.5) && w.open(x, y + 1, z);
                put(p, c, two);
                if (two) o.set(x, y + 1, z, c);
            }
        }
    }

    /** Hacia dónde mira quien tiene la pared detrás; null si no hay pared. */
    private Direction wall(int x, int y, int z) {
        for (int k = 0; k < 4; k++) if (v.solid(x + DIR[k][0], y, z + DIR[k][1]) && v.solid(x + DIR[k][0], y + 1, z + DIR[k][1])) return FACE[k].getOpposite();
        return null;
    }

    /** ¿Se puede ocupar sin cortar el paso? No junto a puertas, escaleras ni desniveles, y solo si lo de alrededor sigue unido sin pasar por aquí. */
    private boolean can(int x, int y, int z) {
        if (!w.stand(x, y, z) || !o.empty(x, y, z) || w.climb(x, y, z)) return false;
        boolean[] a = new boolean[8];
        for (int k = 0; k < 8; k++) {
            int nx = x + RING[k][0], nz = z + RING[k][1];
            BlockState b = v.get(nx, y, nz), u = v.get(nx, y - 1, nz);
            if (w.climb(nx, y, nz) || w.climb(nx, y - 1, nz) || special(b) || special(u)) return false;
            a[k] = w.stand(nx, y, nz);
            if ((k & 1) == 0 && !a[k] && w.open(nx, y, nz) && w.open(nx, y + 1, nz)) return false; // hueco o escalón hacia abajo
        }
        int n = 0;
        for (int k = 0; k < 8; k += 2) if (a[k] && !(a[k + 1] && a[(k + 2) % 8])) n++;
        return n <= 1;
    }

    private static boolean special(BlockState b) {
        return b != null && (b.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || b.getBlock() instanceof StairBlock || b.getBlock() instanceof net.minecraft.world.level.block.SlabBlock || b.getBlock() instanceof net.minecraft.world.level.block.FenceGateBlock);
    }

    /* ---------- azotea ---------- */

    /** La azotea más amplia: parapetos en las esquinas, focos, estandartes y una escala si no se podía subir. */
    private void roof(Rand r) { roof(r, false); }

    /** Con high, la más alta en la que quepa un campamento, que también se monta. Devuelve la capa pisable, o 0 si no hay azotea. */
    private int roof(Rand r, boolean high) {
        int[] top = new int[v.sx * v.sz], many = new int[v.sy + 1];
        for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
            int y = v.sy - 1;
            while (y > 0 && v.empty(x, y, z)) y--;
            top[z * v.sx + x] = v.solid(x, y, z) && y > v.g + 3 ? y : -1;
            if (top[z * v.sx + x] > 0) many[y]++;
        }
        int Y = 0;
        for (int y = 0; y < many.length; y++) if (many[y] > many[Y]) Y = y;
        if (high) { Y = level(top); if (Y == 0) return 0; } else if (many[Y] < 60) return 0;
        int y = Y + 1;
        boolean[] ok = w.reach();
        boolean up = false;
        List<int[]> flat = new ArrayList<>();
        for (int z = 1; z < v.sz - 1; z++) for (int x = 1; x < v.sx - 1; x++) {
            boolean all = true;
            for (int k = 0; k < 9 && all; k++) all = top[(z - 1 + k / 3) * v.sx + x - 1 + k % 3] == Y;
            if (all) { flat.add(new int[]{x, y, z}); up |= y < v.sy - 1 && ok[w.i(x, y, z)]; }
        }
        if (flat.size() < (high ? 60 : 9)) return 0;
        if (!up) ladder(ok, top, Y);
        int done = 0;
        for (int k = 0; k < 4; k++) {
            int dx = k % 2 == 0 ? -1 : 1, dz = k < 2 ? -1 : 1;
            int[] p = flat.stream().max(Comparator.comparingInt(q -> q[0] * dx + q[2] * dz)).get();
            if (posts.stream().anyMatch(q -> Math.abs(q[0] - p[0]) + Math.abs(q[2] - p[2]) < 7)) continue;
            for (int q = -1; q <= 1; q++) { bag(p[0] + dx, y, p[2] + q, r); if (q != dz) bag(p[0] + q, y, p[2] + dz, r); }
            int mx = p[0] + dx, mz = p[2] + dz;
            o.set(mx, y, mz, "spruce_log"); o.set(mx, y + 1, mz, "spruce_fence"); o.set(mx, y + 2, mz, done % 2 == 0 ? "spruce_fence" : "ochre_froglight");
            if (done % 2 == 0) o.set(mx, y + 3, mz, h.side.color + "_banner[rotation=" + r.i(16) + "]"); else o.set(mx, y + 3, mz, "iron_trapdoor[half=bottom,open=false]");
            posts.add(p); done++;
        }
        int[] c = r.pick(flat); // un barril para los de guardia
        if (o.empty(c[0], y, c[2]) && posts.stream().noneMatch(q -> q[0] == c[0] && q[2] == c[2])) rooms.loot(c[0], y, c[2], "hold", Direction.UP);
        if (high) tents(flat, y, r.fork(6));
        return y;
    }

    /** La azotea más alta con sitio. Allí tapa con tablas los agujeros, quita la maleza y deja apuntado en top lo que ya es suelo. 0 si no la hay. */
    private int level(int[] top) {
        int W = v.sx, D = v.sz;
        int[] roof = new int[W * D], many = new int[v.sy];
        for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
            int y = v.sy - 1;
            while (y > 0 && !v.solid(x, y, z)) y--;
            roof[z * W + x] = y;
            if (y > v.g + 12) many[y]++;
        }
        for (int y = many.length - 2; y > 0; y--) {
            if (many[y] < 90) continue;
            boolean[] fit = new boolean[W * D];
            int n = 0;
            for (int z = 1; z < D - 1; z++) for (int x = 1; x < W - 1; x++) {
                int k = 0; boolean over = false;
                for (int q = 0; q < 9; q++) { int t = roof[(z - 1 + q / 3) * W + x - 1 + q % 3]; if (t == y) k++; else if (t > y && q == 4) over = true; }
                if (fit[z * W + x] = k >= 5 && !over) n++;
            }
            if (n < 90) continue;
            java.util.Arrays.fill(top, -1);
            for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
                int i = z * W + x;
                if (!fit[i] && roof[i] != y) continue;
                top[i] = y;
                if (roof[i] != y) o.set(x, y, z, "spruce_planks");
                for (int q = y + 1; q < v.sy; q++) if (!v.empty(x, q, z)) o.set(x, q, z, B.AIR);
            }
            return y;
        }
        return 0;
    }

    /** ¿Libre, contando la maleza que se quita? */
    private boolean bare(int x, int y, int z) { return v.empty(x, y, z) || B.AIR.equals(o.get(x, y, z)); }

    private void bag(int x, int y, int z, Rand r) { if (!bare(x, y, z)) return; o.set(x, y, z, "packed_mud"); if (r.chance(.6)) o.set(x, y + 1, z, "mud_brick_slab"); }

    /** Escala por dentro, contra una pared, desde la última planta a la que se llega. */
    private void ladder(boolean[] ok, int[] top, int Y) {
        for (int d = 3; d < 9; d++) for (int z = 1; z < v.sz - 1; z++) for (int x = 1; x < v.sx - 1; x++) {
            int y = Y + 1 - d;
            if (y < 1 || top[z * v.sx + x] != Y || !ok[w.i(x, y, z)] || !w.stand(x, y, z) || !o.empty(x, y, z)) continue;
            Direction f = wall(x, y, z);
            if (f == null || !can(x, y, z)) continue;
            int bx = x - f.getStepX(), bz = z - f.getStepZ();
            boolean fits = top[bz * v.sx + bx] == Y; // que arriba no salga contra un muro ni al vacío
            for (int q = y; q <= Y && fits; q++) fits = v.solid(bx, q, bz) && (q == Y || v.empty(x, q, z)) && o.empty(x, q, z);
            if (!fits) continue;
            for (int q = y; q <= Y; q++) { o.set(x, q, z, B.f("ladder", f)); w.open[w.i(x, q, z)] = true; }
            return;
        }
    }

    /* ---------- gente y banderas ---------- */

    /** Primer bloque de la fachada visto desde la calle, a k bloques del lado izquierdo; null si por ahí no hay pared. */
    private int[] face(int k, int y) {
        Direction f = h.lot.front;
        boolean ax = f.getAxis() == Direction.Axis.X;
        for (int t = 0; t < (ax ? v.sx : v.sz) / 2; t++) {
            int x = ax ? f == Direction.EAST ? v.sx - 1 - t : t : k, z = ax ? k : f == Direction.SOUTH ? v.sz - 1 - t : t;
            if (!v.empty(x, y, z)) return v.solid(x, y, z) ? new int[]{x, y, z, t} : null;
        }
        return null;
    }

    /** Tres telas grandes del color del bando colgadas en la fachada: es lo que se ve desde lejos. */
    private void banners() {
        Direction f = h.lot.front;
        boolean ax = f.getAxis() == Direction.Axis.X;
        int len = ax ? v.sz : v.sx;
        String[] c = {h.side.color + "_wool", "white_wool"};
        for (int n = 0; n < 3; n++) seek:
            for (int e = 0; e < 9; e++) for (int y = Math.min(v.sy - 2, v.g + 13); y > v.g + 6; y--) {
                int k = len * (2 * n + 1) / 6 + (e % 2 == 0 ? e / 2 : -e / 2 - 1);
                int[] a = face(k - 1, y), b = face(k, y), d = face(k + 1, y);
                if (a == null || b == null || d == null || a[3] != b[3] || d[3] != b[3]) continue;
                int long_ = Math.min(6, y - v.g - 4);
                for (int q = 0; q < long_; q++) for (int s = -1; s <= 1; s++) {
                    if (q == long_ - 1 && s == 0) continue;
                    boolean mark = q == 1;
                    extra.add(new Extra(h.lot.x0 + b[0] + f.getStepX() + (ax ? 0 : s), h.lot.level - v.g + y - q, h.lot.z0 + b[2] + f.getStepZ() + (ax ? s : 0), B.s(c[mark ? 1 : 0])));
                }
                break seek;
            }
    }

    /** De 12 a 20, repartidos entre la azotea y todas las plantas. */
    private void guards(Map<Integer, List<int[]>> floors, Rand r) {
        int n = r.i(12, 20);
        List<int[]> at = new ArrayList<>(posts);
        List<Integer> ys = new ArrayList<>(floors.keySet());
        for (int k = 0, t = 0; at.size() < n && t < 600; t++) {
            int[] p = r.pick(floors.get(ys.get(k % ys.size())));
            if (!w.stand(p[0], p[1], p[2]) || !o.empty(p[0], p[1], p[2]) || at.stream().anyMatch(q -> q[1] == p[1] && Math.abs(q[0] - p[0]) + Math.abs(q[2] - p[2]) < (t0(at.size()) ? 5 : 3))) continue;
            at.add(p); k++;
        }
        for (int[] p : at) o.ents.add(new Vox.Ent(p[0] + .5, p[1], p[2] + .5, Survivors.marker(h.side, h.seed, r.next(), posts.contains(p) ? 4 : 10)));
    }

    private static boolean t0(int n) { return n < 12; }
}
