package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayDeque;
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

    /** Quita lo que quedó flotando y convierte parte en escombros que caen hasta apoyarse. */
    public static void settle(Vox v, Rand r, double keep) {
        boolean[] ok = new boolean[v.a.length];
        ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int z = 0; z < v.sz; z++)
            for (int x = 0; x < v.sx; x++)
                for (int y = 0; y <= v.g; y++) {
                    int i = v.i(x, y, z);
                    ok[i] = true;
                    if (y == v.g) q.add(i);
                }
        int row = v.sx, lay = v.sx * v.sz;
        while (!q.isEmpty()) {
            int i = q.poll(), y = i / lay, z = (i % lay) / row, x = i % row;
            for (Direction d : Direction.values()) {
                int nx = x + d.getStepX(), ny = y + d.getStepY(), nz = z + d.getStepZ();
                if (!v.in(nx, ny, nz)) continue;
                int j = v.i(nx, ny, nz);
                if (ok[j]) continue;
                BlockState s = v.get(nx, ny, nz);
                if (s == null || s.isAir()) continue;
                ok[j] = true;
                q.add(j);
            }
        }
        for (int y = v.g + 1; y < v.sy; y++)
            for (int z = 0; z < v.sz; z++)
                for (int x = 0; x < v.sx; x++) {
                    int i = v.i(x, y, z);
                    if (ok[i]) continue;
                    BlockState s = v.get(x, y, z);
                    if (s == null || s.isAir()) continue;
                    boolean full = v.solid(x, y, z);
                    v.set(x, y, z, B.AIR);
                    if (full && r.chance(keep)) drop(v, x + r.i(-1, 1), y, z + r.i(-1, 1), s);
                }
    }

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
    public static void pillars(Vox v, Rand r) {
        String shaft = r.pick("quartz_pillar", "polished_andesite", "stripped_spruce_log", "light_gray_concrete", "stone_bricks", "create:andesite_pillar|andesite"), cap = shaft.equals("quartz_pillar") ? "chiseled_quartz_block" : shaft.startsWith("stripped") ? "spruce_planks" : "smooth_stone";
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
        for (int y = v.g; y < v.sy; y++)
            for (int z = 0; z < v.sz; z++)
                for (int x = 0; x < v.sx; x++) {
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
        ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int y = v.g + 1; y < v.sy; y++)
            for (int z = 0; z < v.sz; z++)
                for (int x = 0; x < v.sx; x++)
                    if ((x == 0 || z == 0 || x == v.sx - 1 || z == v.sz - 1 || y == v.sy - 1) && v.empty(x, y, z)) {
                        int i = v.i(x, y, z);
                        o[i] = true;
                        q.add(i);
                    }
        int row = v.sx, lay = v.sx * v.sz;
        while (!q.isEmpty()) {
            int i = q.poll(), y = i / lay, z = (i % lay) / row, x = i % row;
            for (Direction d : Direction.values()) {
                int nx = x + d.getStepX(), ny = y + d.getStepY(), nz = z + d.getStepZ();
                if (ny <= v.g || !v.in(nx, ny, nz)) continue;
                int j = v.i(nx, ny, nz);
                if (!o[j] && v.empty(nx, ny, nz)) { o[j] = true; q.add(j); }
            }
        }
        return o;
    }

    public static void overgrow(Vox v, Rand r, double amount, Theme t) {
        double g = amount * t.green;
        long s1 = r.next(), s2 = r.next(), s3 = r.next();
        boolean[] out = outside(v);
        BlockState[] leaf = t == Theme.LUSH
                ? new BlockState[]{B.s("jungle_leaves[persistent=true]"), B.s("azalea_leaves[persistent=true]"), B.s("flowering_azalea_leaves[persistent=true]")}
                : new BlockState[]{B.s("oak_leaves[persistent=true]"), B.s("azalea_leaves[persistent=true]"), B.s("oak_leaves[persistent=true]")};
        for (int z = 0; z < v.sz; z++)
            for (int x = 0; x < v.sx; x++) {
                boolean sky = true;
                for (int y = v.sy - 1; y > v.g; y--) {
                    BlockState here = v.get(x, y, z);
                    if (here != null && !here.isAir()) { sky = false; continue; }
                    if (!out[v.i(x, y, z)] || here == null && !v.solid(x, y - 1, z)) {
                        if (here != null && !out[v.i(x, y, z)] && v.solid(x, y + 1, z) && r.chance(.004)) v.set(x, y, z, "cobweb");
                        continue;
                    }
                    boolean floor = v.solid(x, y - 1, z);
                    // enredaderas que cuelgan por la fachada
                    if (t != Theme.DRY && here != null && !floor)
                        for (Direction d : H) {
                            if (!v.solid(x + d.getStepX(), y, z + d.getStepZ())) continue;
                            double n = Noise.n2(s1 + d.ordinal(), (x + z) * .19, y * .05) + Noise.n2(s1 ^ 77, (x + z) * .7, 1) * .25;
                            if (n > 1.16 - g * .36) {
                                if (n > 1.24 - g * .3 && Rand.at(s2, x, y, z) < .3) v.set(x, y, z, leaf[(int) (Rand.at(s3, x >> 1, y >> 1, z >> 1) * 3)]);
                                else v.set(x, y, z, "vine[" + d.getName() + "=true]");
                                break;
                            }
                        }
                    if (!floor || !v.empty(x, y, z)) continue;
                    double n = Noise.fbm(s2, x * .17, z * .17 + y);
                    double k = Rand.at(s3, x, y, z);
                    if (sky) {
                        if (t == Theme.DRY) {
                            if (n > .66) v.set(x, y, z, k < .1 ? "dead_bush" : k < .55 ? "sandstone_slab" : "air");
                        } else if (n > .84 - g * .24) {
                            v.set(x, y - 1, z, k < .5 ? "moss_block" : k < .8 ? "grass_block" : "rooted_dirt");
                            if (k < .22) v.set(x, y, z, "short_grass");
                            else if (k < .30) v.set(x, y, z, "fern");
                            else if (k < .5) v.set(x, y, z, "moss_carpet");
                            else if (k < .56 + g * .05) v.set(x, y, z, leaf[(int) (n * 97) % 3]);
                            else if (k < .64) v.set(x, y, z, r.pick("dandelion", "oxeye_daisy", "azure_bluet", "cornflower"));
                        } else if (n > .72 - g * .2 && k < .35) v.set(x, y, z, "moss_carpet");
                    } else if (n > .76 - g * .16 && t != Theme.DRY) {
                        if (k < .3) v.set(x, y, z, "moss_carpet");
                        else if (k < .4) v.set(x, y - 1, z, "moss_block");
                    }
                    sky = false;
                }
            }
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

    /** Une rejas, paneles, vallas y muros con sus vecinos y da forma a las esquinas de escalera. */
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
