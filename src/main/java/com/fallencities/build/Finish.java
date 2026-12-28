package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.block.state.properties.WallSide;

/** Pasadas finales sobre un edificio: derrumbe, desgaste, vegetación y conexiones de rejas y escaleras. */
public final class Finish {
    private static final Direction[] H = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final Map<BlockState, BlockState[]> WORN = new ConcurrentHashMap<>();
    private static final BlockState[] NONE = {};

    private Finish() {}

    /* ---------- derrumbe ---------- */

    /** Bocado esférico con borde irregular. */
    public static void blast(Vox v, Rand r, double cx, double cy, double cz, double rad) {
        long seed = r.next();
        int R = (int) Math.ceil(rad * 1.4);
        for (int y = (int) Math.max(v.g + 1, cy - R); y <= cy + R; y++)
            for (int z = (int) cz - R; z <= cz + R; z++)
                for (int x = (int) cx - R; x <= cx + R; x++) {
                    if (!v.in(x, y, z)) continue;
                    double d = Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy) + (z - cz) * (z - cz));
                    if (d < rad * (0.65 + 0.75 * Noise.n3(seed, x * .35, y * .35, z * .35)) && v.get(x, y, z) != null) v.set(x, y, z, B.AIR);
                }
    }

    /**
     * Corta el edificio por un plano inclinado irregular: lo que queda por encima desaparece.
     * h = altura donde queda en el lado sano; drop = cuánto baja hacia (dx,dz).
     */
    public static void shear(Vox v, Rand r, double h, double drop, double dx, double dz, int x0, int z0, int x1, int z1) {
        long seed = r.next();
        double len = Math.hypot(dx, dz);
        dx /= len; dz /= len;
        double half = (Math.abs(dx) * (x1 - x0) + Math.abs(dz) * (z1 - z0)) / 2 + .01;
        double mx = (x0 + x1) / 2.0, mz = (z0 + z1) / 2.0;
        for (int z = z0; z <= z1; z++)
            for (int x = x0; x <= x1; x++) {
                double t = (((x - mx) * dx + (z - mz) * dz) / half + 1) / 2;
                t = t * t * (3 - 2 * t);
                double lim = h - drop * t + (Noise.fbm(seed, x * .22, z * .22) - .5) * 9;
                for (int y = Math.max(v.g + 1, (int) lim); y < v.sy; y++) {
                    if (Rand.at(seed, x, y, z) < (y - lim) * .5 && v.get(x, y, z) != null) v.set(x, y, z, B.AIR);
                }
            }
    }

    /** Pila de enteros: recorrer un edificio grande no crea millones de objetos. */
    private static final class Stack {
        int[] a = new int[4096];
        int n;

        void add(int i) { if (n == a.length) a = java.util.Arrays.copyOf(a, n * 2); a[n++] = i; }
    }

    /** Quita lo que quedó flotando y convierte parte en escombros que caen hasta apoyarse. */
    public static void settle(Vox v, Rand r, double keep) { settle(v, r, keep, null, null); }

    /** near = columnas donde se permite quitar (null = todas); guard = columnas que deben quedar libres de escombros. */
    private static void settle(Vox v, Rand r, double keep, boolean[] near, boolean[] guard) {
        boolean[] ok = new boolean[v.a.length];
        Stack q = new Stack();
        int row = v.sx, lay = v.sx * v.sz;
        for (int i = 0; i < Math.min(ok.length, (v.g + 1) * lay); i++) { ok[i] = true; if (i >= v.g * lay) q.add(i); }
        while (q.n > 0) {
            int i = q.a[--q.n], y = i / lay, z = (i % lay) / row, x = i % row;
            for (int d = 0; d < 6; d++) {
                int j;
                switch (d) {
                    case 0 -> { if (x == 0) continue; j = i - 1; }
                    case 1 -> { if (x == row - 1) continue; j = i + 1; }
                    case 2 -> { if (z == 0) continue; j = i - row; }
                    case 3 -> { if (z == v.sz - 1) continue; j = i + row; }
                    case 4 -> { if (y == 0) continue; j = i - lay; }
                    default -> { if (y == v.sy - 1) continue; j = i + lay; }
                }
                if (ok[j] || (v.trait(j) & Vox.EMPTY) != 0) continue;
                ok[j] = true;
                q.add(j);
            }
        }
        for (int i = (v.g + 1) * lay; i < ok.length; i++) {
            if (ok[i] || (v.trait(i) & Vox.EMPTY) != 0 || near != null && !near[i % lay]) continue;
            int y = i / lay, z = (i % lay) / row, x = i % row;
            BlockState s = v.get(x, y, z);
            boolean full = v.solid(x, y, z);
            v.set(x, y, z, B.AIR);
            if (full && r.chance(keep)) drop(v, x + r.i(-1, 1), y, z + r.i(-1, 1), s, guard);
        }
    }

    private static void drop(Vox v, int x, int y, int z, BlockState s, boolean[] guard) { if (guard == null || v.in(x, y, z) && !guard[z * v.sx + x]) drop(v, x, y, z, s); }

    /** Deja caer un bloque hasta que encuentre apoyo. */
    public static void drop(Vox v, int x, int y, int z, BlockState s) {
        if (!v.in(x, y, z) || !v.empty(x, y, z)) return;
        while (y > v.g + 1 && v.empty(x, y - 1, z)) y--;
        BlockState b = v.get(x, y - 1, z);
        if (y > v.g && (y == v.g + 1 || v.solid(x, y - 1, z)) && !(b != null && b.getBlock() instanceof SpawnerBlock)) v.set(x, y, z, s);
    }

    /** Montón de escombros con forma de cono. */
    public static void rubble(Vox v, Rand r, int cx, int cz, int rad, int h, B.Mix m) {
        long seed = r.next();
        for (int z = cz - rad; z <= cz + rad; z++)
            for (int x = cx - rad; x <= cx + rad; x++) {
                double d = Math.hypot(x - cx, z - cz) / rad;
                int n = (int) Math.round((1 - d) * h * (.5 + Noise.n2(seed, x * .5, z * .5)));
                for (int k = 0; k < n; k++) drop(v, x, v.g + 1 + k, z, m.at(seed, x, k, z));
                if (n > 0 && r.chance(.3) && v.in(x, v.g + 1 + n, z) && v.empty(x, v.g + 1 + n, z) && v.solid(x, v.g + n, z))
                    v.set(x, v.g + 1 + n, z, r.pick("cobblestone_slab", "stone_slab", "cobbled_deepslate_slab", "iron_bars"));
            }
    }

    /** Pilares donde un techo quedaría sin apoyo: rejilla fija, solo en espacios sin muros cerca. */
    public static void pillars(Vox v, Rand r) { pillars(v, r.pick("quartz_pillar", "polished_andesite", "stripped_spruce_log", "light_gray_concrete", "stone_bricks", "create:andesite_pillar|andesite")); }

    public static void pillars(Vox v, String shaft) {
        String cap = shaft.equals("quartz_pillar") ? "chiseled_quartz_block" : shaft.startsWith("stripped") ? "spruce_planks" : "smooth_stone";
        int ox = (v.sx % 6) / 2 + 2, oz = (v.sz % 6) / 2 + 2;
        for (int x = ox; x < v.sx - 2; x += 6) for (int z = oz; z < v.sz - 2; z += 6)
            for (int y = 1; y < v.sy - 3; y++) {
                if (!v.solid(x, y - 1, z) || !v.empty(x, y, z)) continue;
                int t = y;
                while (t < v.sy && t - y < 10 && v.empty(x, t, z)) t++;
                if (t - y < 3 || t - y > 9 || !v.solid(x, t, z)) continue;
                // ¿hay ya un muro o pilar de suelo a techo a menos de 4 bloques? ¿y techo de verdad alrededor?
                boolean near = false;
                int roof = 0, clear = 0;
                for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) {
                    if (Math.abs(a) <= 2 && Math.abs(b) <= 2 && v.solid(x + a, t, z + b)) roof++;
                    if (Math.abs(a) <= 1 && Math.abs(b) <= 1 && v.empty(x + a, y, z + b)) clear++;
                    if (near || a == 0 && b == 0) continue;
                    boolean wall = true;
                    for (int k = y; k < t && wall; k++) wall = v.solid(x + a, k, z + b);
                    near = wall;
                }
                if (near || roof < 23 || clear < 8) continue;
                for (int k = y; k < t; k++) v.set(x, k, z, k == y || k == t - 1 ? cap : shaft);
                y = t;
            }
    }

    /* ---------- desgaste ---------- */

    private static BlockState[] worn(BlockState s) {
        return WORN.computeIfAbsent(s, st -> {
            var id = BuiltInRegistries.BLOCK.getKey(st.getBlock());
            String p = id.getPath(), ns = id.getNamespace();
            String[] o = switch (p) {
                case "stone_bricks" -> new String[]{"cracked_stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks"};
                case "deepslate_tiles" -> new String[]{"cracked_deepslate_tiles"};
                case "deepslate_bricks" -> new String[]{"cracked_deepslate_bricks"};
                case "polished_deepslate" -> new String[]{"cobbled_deepslate", "deepslate_tiles"};
                case "white_concrete" -> new String[]{"calcite", "diorite", "white_terracotta"};
                case "light_gray_concrete" -> new String[]{"andesite", "stone", "light_gray_terracotta"};
                case "gray_concrete" -> new String[]{"cobbled_deepslate", "tuff", "cyan_terracotta"};
                case "smooth_stone" -> new String[]{"stone", "andesite", "cobblestone"};
                case "polished_andesite" -> new String[]{"andesite", "stone"};
                case "smooth_quartz", "quartz_block", "quartz_bricks" -> new String[]{"calcite", "quartz_bricks", "calcite", "diorite"};
                case "bricks" -> new String[]{"granite", "terracotta", "createdeco:cracked_red_bricks|bricks"};
                case "cobblestone" -> new String[]{"mossy_cobblestone"};
                case "smooth_sandstone", "cut_sandstone" -> new String[]{"sandstone"};
                case "polished_tuff", "tuff_bricks" -> new String[]{"tuff"};
                default -> ns.equals("createdeco") && p.endsWith("_bricks") && !p.startsWith("mossy") && !p.startsWith("cracked")
                        ? new String[]{"createdeco:cracked_" + color(p) + "_bricks|cobblestone", "createdeco:mossy_" + color(p) + "_bricks|mossy_cobblestone"} : null;
            };
            if (o == null) return NONE;
            BlockState[] t = new BlockState[o.length];
            for (int i = 0; i < t.length; i++) t[i] = B.s(o[i]);
            return t;
        });
    }

    private static String color(String p) {
        for (String k : new String[]{"long_", "short_", "tiled_", "corner_"}) if (p.startsWith(k)) p = p.substring(k.length());
        return p.substring(0, p.length() - 7);
    }

    /** Manchas de bloques agrietados o con musgo. */
    public static void weather(Vox v, Rand r, double amount) {
        long seed = r.next();
        double cap = amount * amount * 1.21;
        for (int y = v.g; y < v.sy; y++)
            for (int z = 0; z < v.sz; z++)
                for (int x = 0; x < v.sx; x++) {
                    if ((v.trait(x, y, z) & Vox.SOLID) == 0 || Rand.at(seed, x, y, z) >= cap) continue;
                    BlockState s = v.get(x, y, z);
                    if (s == null || s.isAir()) continue;
                    BlockState[] w = worn(s);
                    if (w.length == 0) continue;
                    double n = Noise.n3(seed, x * .16, y * .16, z * .16) * amount * 1.1;
                    if (Rand.at(seed, x, y, z) < n * n) v.set(x, y, z, w[(int) (Rand.at(seed + 1, x, y, z) * w.length)]);
                }
    }

    /* ---------- vegetación ---------- */

    /** Marca el aire que toca el exterior. */
    public static boolean[] outside(Vox v) {
        boolean[] o = new boolean[v.a.length];
        Stack q = new Stack();
        int row = v.sx, lay = v.sx * v.sz, low = (v.g + 1) * lay;
        for (int i = low; i < o.length; i++) {
            int y = i / lay, z = (i % lay) / row, x = i % row;
            if ((x == 0 || z == 0 || x == v.sx - 1 || z == v.sz - 1 || y == v.sy - 1) && (v.trait(i) & Vox.EMPTY) != 0) { o[i] = true; q.add(i); }
        }
        while (q.n > 0) {
            int i = q.a[--q.n], z = (i % lay) / row, x = i % row;
            for (int d = 0; d < 6; d++) {
                int j = i + switch (d) { case 0 -> -1; case 1 -> 1; case 2 -> -row; case 3 -> row; case 4 -> -lay; default -> lay; };
                if (d == 0 && x == 0 || d == 1 && x == row - 1 || d == 2 && z == 0 || d == 3 && z == v.sz - 1 || j < low || j >= o.length) continue;
                if (!o[j] && (v.trait(j) & Vox.EMPTY) != 0) { o[j] = true; q.add(j); }
            }
        }
        return o;
    }

    /** ¿Cabe aquí un bloque de hojas sin estorbar el paso? Hacen falta tres de aire debajo. */
    private static boolean roomy(Vox v, int x, int y, int z) { return y > v.g + 3 && v.empty(x, y, z) && v.empty(x, y - 1, z) && v.empty(x, y - 2, z) && v.empty(x, y - 3, z); }

    /** Largo de la cortina verde que nace en este borde; 0 si no hay. */
    private static int fall(long s, double g, int u, int y) {
        double n = .62 * Noise.n2(s, u * .23, y * .11) + .38 * Noise.n2(s ^ 77, u * .83, y >> 2), th = .81 - .2 * g;
        return n <= th ? 0 : 2 + (int) ((n - th) / (1 - th) * (5 + 9 * g) + Rand.at(s, u, y) * 3);
    }

    /**
     * Naturaleza: cortinas de hojas y vides desde cornisas, balcones y ventanas, lianas y raíces bajo los voladizos y plantas en las azoteas.
     * Todo cuelga de algo. Las hojas son persistentes y las lianas de cueva llevan la edad máxima: ninguna crece ni gasta ticks.
     */
    public static void overgrow(Vox v, Rand r, double amount, Theme t) {
        double g = Math.min(2.2, amount * Math.max(.4, t.green));
        if (g <= 0) return;
        boolean dry = t == Theme.DRY;
        long s1 = r.next(), s2 = r.next(), s3 = r.next(), s4 = r.next();
        boolean[] out = outside(v);
        BlockState[] leaf = switch (t) {
            case LUSH -> new BlockState[]{B.s("jungle_leaves[persistent=true]"), B.s("azalea_leaves[persistent=true]"), B.s("flowering_azalea_leaves[persistent=true]")};
            case COLD -> new BlockState[]{B.s("spruce_leaves[persistent=true]"), B.s("oak_leaves[persistent=true]"), B.s("spruce_leaves[persistent=true]")};
            default -> new BlockState[]{B.s("oak_leaves[persistent=true]"), B.s("azalea_leaves[persistent=true]"), B.s("oak_leaves[persistent=true]")};
        };
        BlockState[] vine = new BlockState[4];
        for (int d = 0; d < 4; d++) vine[d] = B.s("vine[" + H[d].getName() + "=true]");
        BlockState moss = B.s("moss_block"), body = B.s("cave_vines_plant"), tip = B.s("cave_vines[age=25]"), roots = B.s("hanging_roots");
        for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
            // cortinas por fuera de cada pared
            for (int d = 0; d < 4; d++) {
                int nx = x + H[d].getStepX(), nz = z + H[d].getStepZ(), left = 0, n = 0;
                if (!v.in(nx, 0, nz)) continue;
                boolean chain = false;
                for (int y = v.sy - 2; y > v.g; y--) {
                    int i = v.i(x, y, z);
                    if ((v.trait(i) & Vox.EMPTY) == 0 || !out[i]) { left = 0; chain = false; continue; }
                    boolean wall = v.solid(nx, y, nz);
                    if (wall && left == 0 && v.empty(nx, y + 1, nz)) { left = fall(s1 + d, g, nx + nz, y); n = 0; }
                    if (left > 0) {
                        if (!dry && Rand.at(s2, x, y, z) < .6 - .09 * n && roomy(v, x, y, z)) { v.set(x, y, z, leaf[(int) (Rand.at(s3, x >> 1, y >> 1, z >> 1) * 3)]); chain = false; }
                        else if (wall || chain) { v.set(x, y, z, vine[d]); chain = true; }
                        else { left = 0; continue; }
                        n++; left--;
                    } else {
                        // manchas a media pared
                        chain = false;
                        if (wall && Noise.n2(s1 + d, (x + z) * .19, y * .05) + Noise.n2(s1 ^ 77, (x + z) * .7, 1) * .25 > 1.13 - g * .34) { v.set(x, y, z, vine[d]); chain = true; }
                    }
                }
            }
            // fachadas pegadas al borde de la parcela: por fuera no hay sitio, así que la hiedra se come el muro
            if (!dry && (x == 0 || z == 0 || x == v.sx - 1 || z == v.sz - 1)) {
                int left = 0;
                for (int y = v.sy - 2; y > v.g + 1; y--) {
                    boolean wall = v.solid(x, y, z);
                    if (wall && left == 0 && v.empty(x, y + 1, z)) left = fall(s4, g, x + z, y);
                    if (left <= 0) continue;
                    left--;
                    double k = Rand.at(s2, x, y, z);
                    if (wall) {
                        boolean held = y <= v.g + 3; // detrás puede haber algo colgado de la pared
                        for (Direction d : H) held |= (v.trait(x + d.getStepX(), y, z + d.getStepZ()) & (Vox.EMPTY | Vox.SOLID | Vox.GLASS)) == 0;
                        if (k < .62 && !held) v.set(x, y, z, leaf[(int) (Rand.at(s3, x >> 1, y >> 1, z >> 1) * 3)]); else if (k < .85) v.set(x, y, z, moss);
                    } else if (k < .5 && roomy(v, x, y, z)) v.set(x, y, z, leaf[(int) (Rand.at(s3, x >> 1, y >> 1, z >> 1) * 3)]);
                }
            }
            boolean sky = true;
            for (int y = v.sy - 1; y > v.g; y--) {
                int i = v.i(x, y, z);
                if ((v.trait(i) & Vox.EMPTY) == 0) { sky = false; continue; }
                boolean roof = v.solid(x, y + 1, z), floor = v.solid(x, y - 1, z);
                if (!out[i]) {
                    if (roof && Rand.at(s4, x, y, z) < .005) v.set(x, y, z, "cobweb");
                    continue;
                }
                if ((v.trait(x, y + 1, z) & Vox.HANG) != 0 && y > v.g + 2 && v.empty(x, y - 1, z) && v.empty(x, y - 2, z)) {
                    double k = Rand.at(s4, x, y, z);
                    if (k < .5 && Noise.fbm(s4, x * .21 + y * 5, z * .21) > .72 - g * .12) {
                        int room = 2;
                        while (room < 8 && y - room > v.g && v.empty(x, y - room, z)) room++;
                        int n = dry || k < .12 ? 0 : Math.min(room - 2, 1 + (int) (k * 12));
                        if (n == 0) v.set(x, y, z, roots);
                        for (int q = 0; q < n; q++) v.set(x, y - q, z, q == n - 1 ? tip : body);
                    }
                    continue;
                }
                if (!floor) { // tejados de escaleras y losas
                    if (sky && !dry && y > v.g + 3 && !v.empty(x, y - 1, z) && (v.trait(x, y - 1, z) & (Vox.HANG | Vox.DOOR)) == Vox.HANG && Noise.fbm(s2, x * .2, z * .2) > .8 - g * .16 && Rand.at(s3, x, y, z) < .6) v.set(x, y, z, leaf[(int) (Rand.at(s3, x >> 1, y >> 1, z >> 1) * 3)]);
                    sky = false;
                    continue;
                }
                double n = Noise.fbm(s2, x * .17, z * .17 + y), k = Rand.at(s3, x, y, z);
                if (sky) {
                    if (dry) {
                        if (n > .66) v.set(x, y, z, k < .1 ? "dead_bush" : k < .55 ? "sandstone_slab" : "air");
                    } else if (n > .8 - g * .25) {
                        v.set(x, y - 1, z, k < .5 ? "moss_block" : k < .8 ? "grass_block" : "rooted_dirt");
                        if (k < .22) v.set(x, y, z, "short_grass");
                        else if (k < .30) v.set(x, y, z, "fern");
                        else if (k < .5) v.set(x, y, z, "moss_carpet");
                        else if (k < .56 + g * .05) v.set(x, y, z, leaf[(int) (n * 97) % 3]);
                        else if (k < .64) v.set(x, y, z, r.pick("dandelion", "oxeye_daisy", "azure_bluet", "cornflower"));
                        else if (k > .985 && y > v.g + 3) bush(v, r, x, y, z, leaf);
                    } else if (n > .7 - g * .2 && k < .35) v.set(x, y, z, "moss_carpet");
                } else if (n > .74 - g * .16 && !dry) {
                    if (k < .3) v.set(x, y, z, "moss_carpet");
                    else if (k < .4) v.set(x, y - 1, z, "moss_block");
                }
                sky = false;
            }
        }
    }

    /** Arbolillo de azotea, lejos de puertas y trampillas. */
    private static void bush(Vox v, Rand r, int x, int y, int z, BlockState[] leaf) {
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) for (int k = 0; k < 3; k++) if ((v.trait(x + a, y + k, z + b) & Vox.KEEP) != 0) return;
        int h = r.i(1, 3);
        for (int k = 0; k < h; k++) v.set(x, y + k, z, "oak_log");
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) for (int k = -1; k <= 2; k++)
            if (a * a + b * b + k * k * 1.4 < 2.2 + r.d() * 2.4 && y + h - 1 + k >= y && v.empty(x + a, y + h - 1 + k, z + b)) v.set(x + a, y + h - 1 + k, z + b, leaf[r.i(3)]);
    }

    /* ---------- cicatrices ---------- */

    /** Cristales rotos con restos en los marcos y trozos de fachada y de esquina que faltan, con sus escombros al pie. */
    private static void scars(Vox v, Rand r, double amount) {
        int lay = v.sx * v.sz, top = v.a.length - 1;
        while (top > 0 && (v.trait(top) & Vox.EMPTY) != 0) top--;
        int h = (top /= lay) - v.g;
        if (h < 4 || amount <= 0) return;
        long s = r.next();
        double p = Math.min(.85, .18 + amount * .6);
        boolean[] guard = new boolean[lay], near = new boolean[lay];
        for (int i = v.g * lay; i < (top + 1) * lay; i++) {
            int q = v.trait(i);
            if ((q & (Vox.GLASS | Vox.DOOR)) == 0) continue;
            int x = i % v.sx, y = i / lay, z = i % lay / v.sx;
            if ((q & Vox.DOOR) != 0) { for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) if (v.in(x + a, y, z + b)) guard[(z + b) * v.sx + x + a] = true; continue; }
            boolean frame = v.solid(x, y - 1, z) || v.solid(x, y + 1, z) || v.solid(x - 1, y, z) || v.solid(x + 1, y, z) || v.solid(x, y, z - 1) || v.solid(x, y, z + 1);
            if (Rand.at(s, x + z >> 2, y >> 2, x - z >> 3) < p ? Rand.at(s + 1, x, y, z) < (frame ? .55 : .95) : Rand.at(s + 1, x, y, z) < .07) v.set(x, y, z, B.AIR);
        }
        double want = Math.min(15, 2.0 * (v.sx + v.sz) * h / 420 * amount * 1.8);
        int n = Math.max(amount > .2 ? 1 : 0, (int) (want + r.d()));
        for (int k = 0, tries = 0; k < n && tries < n * 5; tries++) {
            boolean ns = r.chance(.5), lo = r.chance(.5), corner = r.chance(.35);
            int len = ns ? v.sx : v.sz, dep = ns ? v.sz : v.sx, u = corner ? r.chance(.5) ? r.i(0, 4) : len - 1 - r.i(0, 4) : r.i(1, len - 2), y = v.g + 2 + (int) ((h - 1) * Math.pow(r.d(), .7));
            int x = 0, z = 0, q = 0;
            for (; q < dep / 3 + 1; q++) {
                int w = lo ? q : dep - 1 - q;
                x = ns ? u : w; z = ns ? w : u;
                if ((v.trait(x, y, z) & (Vox.SOLID | Vox.GLASS)) != 0) break;
            }
            if (q > dep / 3 || y < v.g + 6 && guard[z * v.sx + x]) continue;
            k++;
            double rad = r.d(1.5, 2.4) + Math.min(2.4, h / 26.0) * r.d() + (corner ? .7 : 0);
            if (y < v.g + 5) rad = Math.min(rad, 2.2);
            BlockState m = v.solid(x, y, z) ? v.get(x, y, z) : B.s("cobblestone");
            bite(v, r.next(), x, y, z, rad);
            int R = (int) (rad * 2) + 3;
            for (int a = Math.max(0, x - R); a <= Math.min(v.sx - 1, x + R); a++) for (int b = Math.max(0, z - R); b <= Math.min(v.sz - 1, z + R); b++) near[b * v.sx + a] = true;
            BlockState[] w = worn(m);
            for (int e = 0; e < 3 + rad * 3; e++) {
                int o = (lo ? -1 : 1) * r.i(-1, 3), t = r.i(-2, 2);
                drop(v, x + (ns ? t : o), Math.max(v.g + 1, y - 1), z + (ns ? o : t), r.chance(.5) ? m : w.length > 0 ? w[r.i(w.length)] : B.s("cobblestone"), guard);
            }
        }
        if (n > 0) settle(v, r, .45, near, guard);
    }

    /** Como blast, pero respeta escaleras, puertas y lo que lleva datos. */
    private static void bite(Vox v, long seed, int cx, int cy, int cz, double rad) {
        int R = (int) Math.ceil(rad * 1.4);
        for (int y = Math.max(v.g + 1, cy - R); y <= cy + R; y++) for (int z = cz - R; z <= cz + R; z++) for (int x = cx - R; x <= cx + R; x++) {
            if ((v.trait(x, y, z) & (Vox.EMPTY | Vox.KEEP)) != 0) continue;
            double d = Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy) + (z - cz) * (z - cz));
            if (d < rad * (.65 + .75 * Noise.n3(seed, x * .35, y * .35, z * .35))) v.set(x, y, z, B.AIR);
        }
    }

    /**
     * Último paso de todo edificio, propio o importado. Cada uno sale más o menos castigado y más o menos verde que el vecino.
     * weather y green = cantidades de partida; 0 = sin esa pasada.
     */
    public static void last(Vox v, Rand r, double decay, Theme t, boolean hurt, double weather, double green) {
        if (hurt) scars(v, r, decay * r.d(.5, 1.6));
        weather(v, r, weather);
        if (green > 0) overgrow(v, r, green * r.d(.75, 1.5), t);
        Wrecks.mend(v);
        connect(v);
    }

    /* ---------- conexiones ---------- */

    private static boolean joins(Vox v, int x, int y, int z, BlockState me) {
        BlockState n = v.get(x, y, z);
        if (n == null || n.isAir()) return false;
        Block a = me.getBlock(), b = n.getBlock();
        if (a instanceof IronBarsBlock && (b instanceof IronBarsBlock || b instanceof WallBlock)) return true;
        if (a instanceof FenceBlock && (b instanceof FenceBlock || b instanceof FenceGateBlock)) return true;
        if (a instanceof WallBlock && (b instanceof WallBlock || b instanceof IronBarsBlock || b instanceof FenceGateBlock)) return true;
        if (a.getClass() == b.getClass()) return true;
        return v.solid(x, y, z) && !(b instanceof LeavesBlock);
    }

    /** Versión maciza de lo que se cae si no tiene nada debajo; lo demás, igual. */
    public static BlockState firm(BlockState s) {
        if (!(s.getBlock() instanceof FallingBlock) || s.getBlock() instanceof AnvilBlock) return s;
        String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return B.s(n.endsWith("_concrete_powder") ? n.substring(0, n.length() - 7) : n.equals("red_sand") ? "red_sandstone" : n.contains("sand") ? "sandstone" : "tuff");
    }

    /** Une rejas, paneles, vallas y muros con sus vecinos, da forma a las esquinas de escalera y afirma la grava y la arena sin apoyo. */
    public static void connect(Vox v) {
        for (int y = 0; y < v.sy; y++)
            for (int z = 0; z < v.sz; z++)
                for (int x = 0; x < v.sx; x++) {
                    BlockState s = v.get(x, y, z);
                    if (s == null || s.isAir()) continue;
                    Block b = s.getBlock();
                    if (b instanceof CrossCollisionBlock) {
                        for (Direction d : H) s = B.set(s, d.getName(), String.valueOf(joins(v, x + d.getStepX(), y, z + d.getStepZ(), s)));
                        v.put(x, y, z, s);
                    } else if (b instanceof WallBlock) {
                        boolean up = !v.empty(x, y + 1, z);
                        int n = 0;
                        for (Direction d : H) {
                            boolean j = joins(v, x + d.getStepX(), y, z + d.getStepZ(), s);
                            if (j) n |= 1 << d.get2DDataValue();
                            s = B.set(s, d.getName(), j ? up && v.solid(x, y + 1, z) ? WallSide.TALL.getSerializedName() : WallSide.LOW.getSerializedName() : WallSide.NONE.getSerializedName());
                        }
                        v.put(x, y, z, B.set(s, "up", String.valueOf(up || n != 5 && n != 10)));
                    } else if (b instanceof FallingBlock) {
                        BlockState o = y == 0 ? null : v.get(x, y - 1, z);
                        if (y > v.g ? o == null || o.isAir() : o != null && o.isAir()) v.put(x, y, z, firm(s));
                    } else if (b instanceof StairBlock) v.put(x, y, z, s.setValue(StairBlock.SHAPE, shape(v, x, y, z, s)));
                }
    }

    private static StairsShape shape(Vox v, int x, int y, int z, BlockState s) {
        Direction f = s.getValue(StairBlock.FACING);
        Half h = s.getValue(StairBlock.HALF);
        BlockState a = v.get(x + f.getStepX(), y, z + f.getStepZ());
        if (st(a, h)) {
            Direction d = a.getValue(StairBlock.FACING);
            if (d.getAxis() != f.getAxis() && free(v, x, y, z, d.getOpposite(), s)) return d == f.getCounterClockWise() ? StairsShape.OUTER_LEFT : StairsShape.OUTER_RIGHT;
        }
        BlockState c = v.get(x - f.getStepX(), y, z - f.getStepZ());
        if (st(c, h)) {
            Direction d = c.getValue(StairBlock.FACING);
            if (d.getAxis() != f.getAxis() && free(v, x, y, z, d, s)) return d == f.getCounterClockWise() ? StairsShape.INNER_LEFT : StairsShape.INNER_RIGHT;
        }
        return StairsShape.STRAIGHT;
    }

    private static boolean st(BlockState s, Half h) { return s != null && s.getBlock() instanceof StairBlock && s.getValue(StairBlock.HALF) == h; }

    private static boolean free(Vox v, int x, int y, int z, Direction d, BlockState s) {
        BlockState n = v.get(x + d.getStepX(), y, z + d.getStepZ());
        return !st(n, s.getValue(StairBlock.HALF)) || n.getValue(StairBlock.FACING) != s.getValue(StairBlock.FACING);
    }
}
