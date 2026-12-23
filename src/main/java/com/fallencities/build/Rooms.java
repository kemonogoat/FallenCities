package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/** Muebles e interiores. Todas las medidas son interiores (sin paredes); y = primera capa de aire. */
public final class Rooms {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    public static final String[] WOODS = {"oak", "spruce", "birch", "dark_oak", "acacia", "mangrove", "cherry"};
    public static final String[] COLORS = {"white", "light_gray", "gray", "red", "brown", "blue", "cyan", "green", "yellow", "orange", "black", "light_blue"};

    final Vox v;
    final Rand r;
    /** Madera y color de este interior (coherentes por edificio). */
    public String wood, color;
    /** 0 = intacto, 1 = saqueado y roto. */
    public double mess = .35;

    public Rooms(Vox v, Rand r) {
        this.v = v; this.r = r;
        wood = r.pick(WOODS);
        color = r.pick(COLORS);
    }

    private record Slot(int x, int z, Direction f) {}

    /* ---------- piezas sueltas ---------- */

    public void loot(int x, int y, int z, String table) { loot(x, y, z, table, r.chance(.5) ? Direction.UP : r.pick(N, S, E, W)); }

    public void loot(int x, int y, int z, String table, Direction f) {
        v.set(x, y, z, B.s("barrel[facing=" + f.getName() + "]"));
        double m = FCConfig.LOOT.get();
        if (m < 1 && !r.chance(m)) return;
        CompoundTag t = new CompoundTag();
        t.putString("id", "minecraft:barrel");
        t.putString("LootTable", "fallencities:chests/" + table);
        t.putLong("LootTableSeed", r.next());
        v.tag(x, y, z, t);
    }

    public void spawner(int x, int y, int z, Mobs.Kind k) {
        if (!r.chance(FCConfig.SPAWNERS.get())) return;
        v.set(x, y, z, "spawner");
        v.tag(x, y, z, Mobs.spawner(k, r));
    }

    private String w(String piece) { return "another_furniture:" + wood + "_" + piece; }

    public void chair(int x, int y, int z, Direction look) { v.set(x, y, z, B.f(w("chair") + "|" + wood + "_stairs", look)); }

    public void table(int x, int y, int z) { v.set(x, y, z, w("table") + "|" + wood + "_fence"); }

    void onTable(int x, int y, int z) {
        double k = r.d();
        if (k < .22) v.set(x, y, z, r.pick("potted_dead_bush", "potted_fern", "flower_pot", "potted_cactus"));
        else if (k < .32) v.set(x, y, z, r.pick("candle", "white_candle[candles=2]", "skeleton_skull"));
        else if (k < .42) v.set(x, y, z, "another_furniture:" + color + "_lamp[facing=up,lit=false,base=true]|lantern");
    }

    public void bed(int x, int y, int z, Direction head) {
        int fx = x - head.getStepX(), fz = z - head.getStepZ();
        if (!v.empty(fx, y, fz)) return;
        String c = color + "_bed[facing=" + head.getName() + ",part=";
        v.set(x, y, z, c + "head]");
        v.set(fx, y, fz, c + "foot]");
    }

    void lampCeil(int x, int y, int z, int h) {
        if (!v.empty(x, y + h - 1, z)) return;
        v.set(x, y + h - 1, z, "createdeco:yellow_" + r.pick("andesite", "iron", "industrial_iron") + "_lamp[facing=down,lit=" + r.chance(.05) + "]|lantern[hanging=true]");
    }

    private boolean free(int x, int y, int z) { return v.empty(x, y, z) && !v.empty(x, y - 1, z); }

    /** Huecos pegados a una pared, barajados. Se saltan los que tapan una puerta. */
    private List<Slot> slots(int x0, int z0, int x1, int z1, int y, boolean tall) {
        List<Slot> l = new ArrayList<>();
        for (int x = x0; x <= x1; x++) { slot(l, x, y, z0, S, tall); slot(l, x, y, z1, N, tall); }
        for (int z = z0; z <= z1; z++) { slot(l, x0, y, z, E, tall); slot(l, x1, y, z, W, tall); }
        for (int i = l.size() - 1; i > 0; i--) Collections.swap(l, i, r.i(i + 1));
        return l;
    }

    private void slot(List<Slot> l, int x, int y, int z, Direction f, boolean tall) {
        if (!free(x, y, z) || tall && !v.empty(x, y + 1, z)) return;
        int bx = x - f.getStepX(), bz = z - f.getStepZ();
        if (v.empty(bx, y, bz) || tall && v.empty(bx, y + 1, bz)) return;
        for (Direction d : new Direction[]{N, S, E, W}) if (doorAt(x + d.getStepX(), y, z + d.getStepZ())) return;
        l.add(new Slot(x, z, f));
    }

    private boolean doorAt(int x, int y, int z) {
        BlockState s = v.get(x, y, z);
        return s != null && s.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || opening.contains(key(x, z));
    }

    /** Vanos sin puerta que hay que dejar libres. */
    private final java.util.Set<Integer> opening = new java.util.HashSet<>();

    private static int key(int x, int z) { return x * 1024 + z; }

    public void keepOpen(int x, int z) { opening.add(key(x, z)); }

    interface Piece { void put(int x, int y, int z, Direction f); }

    private int along(int x0, int z0, int x1, int z1, int y, boolean tall, int n, Piece p) {
        int done = 0;
        for (Slot s : slots(x0, z0, x1, z1, y, tall)) {
            if (done >= n) break;
            if (!free(s.x, y, s.z) || tall && !v.empty(s.x, y + 1, s.z)) continue;
            p.put(s.x, y, s.z, s.f);
            done++;
        }
        return done;
    }

    private int area(int x0, int z0, int x1, int z1) { return (x1 - x0 + 1) * (z1 - z0 + 1); }

    private void mess(int x0, int z0, int x1, int z1, int y) {
        int n = (int) Math.round(area(x0, z0, x1, z1) * .06 * mess * 2);
        for (int i = 0; i < n; i++) {
            int x = r.i(x0, x1), z = r.i(z0, z1);
            if (!free(x, y, z) || doorAt(x, y, z)) continue;
            v.set(x, y, z, r.pick("cobblestone_slab", "stone_button[face=floor]", "light_gray_carpet", "cobweb", "white_carpet", "brown_carpet", "gray_carpet", "gravel",
                    wood + "_trapdoor[half=bottom]", "red_carpet", wood + "_pressure_plate"));
        }
    }

    /* ---------- salas ---------- */

    /** Amuebla según el tipo. h = altura libre. */
    public void furnish(String type, int x0, int z0, int x1, int z1, int y, int h) {
        if (x1 < x0 || z1 < z0) return;
        int A = area(x0, z0, x1, z1), cx = (x0 + x1) / 2, cz = (z0 + z1) / 2, wx = x1 - x0 + 1, wz = z1 - z0 + 1;
        lampCeil(cx, y, cz, h);
        if (wx > 9) { lampCeil(x0 + 2, y, cz, h); lampCeil(x1 - 2, y, cz, h); }
        switch (type) {
            case "bedroom" -> {
                along(x0, z0, x1, z1, y, false, A > 24 ? 2 : 1, (x, yy, z, f) -> bed(x, yy, z, f.getOpposite()));
                along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> loot(x, yy, z, "home"));
                along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> { v.set(x, yy, z, B.f(w("drawer") + "|crafting_table", f)); onTable(x, yy + 1, z); });
                along(x0, z0, x1, z1, y, true, 1, (x, yy, z, f) -> { v.set(x, yy, z, B.f(wood + "_trapdoor[open=true]", f)); v.set(x, yy + 1, z, B.f(wood + "_trapdoor[open=true]", f)); });
                carpet(cx, cz, y);
            }
            case "living" -> {
                along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> sofa(x, yy, z, f));
                along(x0, z0, x1, z1, y, true, 1, (x, yy, z, f) -> { v.set(x, yy, z, B.f(w("drawer") + "|crafting_table", f)); v.set(x, yy + 1, z, "black_stained_glass_pane"); });
                along(x0, z0, x1, z1, y, true, A > 30 ? 2 : 1, (x, yy, z, f) -> { v.set(x, yy, z, "bookshelf"); v.set(x, yy + 1, z, B.f(w("shelf") + "|bookshelf", f)); });
                along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> loot(x, yy, z, "home"));
                carpet(cx, cz, y);
                if (free(cx, y, cz) && A > 20) { table(cx, y, cz); onTable(cx, y + 1, cz); }
            }
            case "kitchen" -> {
                int[] k = {0};
                along(x0, z0, x1, z1, y, false, Math.min(7, 2 + A / 6), (x, yy, z, f) -> {
                    switch (k[0]++) {
                        case 0 -> loot(x, yy, z, "kitchen", f);
                        case 1 -> v.set(x, yy, z, B.f("smoker", f));
                        case 2 -> v.set(x, yy, z, "water_cauldron[level=1]");
                        case 3 -> { v.set(x, yy, z, "quartz_block"); if (v.empty(x, yy + 1, z)) v.set(x, yy + 1, z, B.f("iron_trapdoor[open=true]", f)); }
                        default -> { v.set(x, yy, z, B.f(w("drawer") + "|smooth_stone", f)); if (v.empty(x, yy + 1, z) && !v.empty(x - f.getStepX(), yy + 1, z - f.getStepZ()) && r.chance(.5)) v.set(x, yy + 1, z, B.f(w("shelf") + "|flower_pot", f)); }
                    }
                });
                if (free(cx, y, cz) && A >= 16) { table(cx, y, cz); if (free(cx + 1, y, cz)) chair(cx + 1, y, cz, W); if (free(cx - 1, y, cz)) chair(cx - 1, y, cz, E); }
            }
            case "bath" -> {
                along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> v.set(x, yy, z, B.f("quartz_stairs", f.getOpposite())));
                along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> v.set(x, yy, z, "water_cauldron[level=" + r.i(1, 3) + "]"));
                along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> { v.set(x, yy, z, "smooth_quartz_slab"); if (v.empty(x, yy + 1, z)) v.set(x, yy + 1, z, "iron_bars"); });
                if (r.chance(.4)) along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> loot(x, yy, z, "medicine", f));
            }
            case "office" -> {
                for (int z = z0 + 1; z <= z1 - 1; z += 3)
                    for (int x = x0 + 1; x <= x1 - 1; x += 3) {
                        if (r.chance(.15) || !free(x, y, z) || nearDoor(x, y, z)) continue;
                        table(x, y, z);
                        if (r.chance(.6)) v.set(x, y + 1, z, "black_stained_glass_pane"); else onTable(x, y + 1, z);
                        if (free(x, y, z + 1) && z + 1 <= z1 && r.chance(.8)) chair(x, y, z + 1, r.chance(.8) ? N : r.pick(E, W));
                        if (x + 1 <= x1 && free(x + 1, y, z) && r.chance(.45)) v.set(x + 1, y, z, B.f(w("drawer") + "|crafting_table", S));
                    }
                along(x0, z0, x1, z1, y, false, 1 + A / 60, (x, yy, z, f) -> loot(x, yy, z, "office"));
                along(x0, z0, x1, z1, y, true, 1 + A / 40, (x, yy, z, f) -> { v.set(x, yy, z, "bookshelf"); v.set(x, yy + 1, z, r.chance(.5) ? "bookshelf" : "flower_pot"); });
            }
            case "meeting" -> {
                boolean lx = wx >= wz;
                for (int k = lx ? x0 + 1 : z0 + 1; k <= (lx ? x1 : z1) - 1; k++) {
                    int x = lx ? k : cx, z = lx ? cz : k;
                    if (!free(x, y, z)) continue;
                    table(x, y, z);
                    if (r.chance(.25)) onTable(x, y + 1, z);
                    if (lx) { if (z - 1 >= z0 && r.chance(.7) && free(x, y, z - 1)) chair(x, y, z - 1, S); if (z + 1 <= z1 && r.chance(.7) && free(x, y, z + 1)) chair(x, y, z + 1, N); }
                    else { if (x - 1 >= x0 && r.chance(.7) && free(x - 1, y, z)) chair(x - 1, y, z, E); if (x + 1 <= x1 && r.chance(.7) && free(x + 1, y, z)) chair(x + 1, y, z, W); }
                }
            }
            case "server" -> {
                for (int x = x0 + 1; x <= x1; x += 2)
                    for (int z = z0 + 1; z <= z1 - 1; z++)
                        if (free(x, y, z) && !nearDoor(x, y, z)) {
                            v.set(x, y, z, r.pick("create:andesite_casing|iron_block", "create:brass_casing|iron_block", "createdeco:industrial_iron_hull|iron_block", "observer"));
                            if (h > 2) v.set(x, y + 1, z, r.pick("create:andesite_casing|iron_block", "create:railway_casing|iron_block", "redstone_lamp", "observer"));
                        }
                along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> loot(x, yy, z, "electronics"));
            }
            case "ward" -> {
                along(x0, z0, x1, z1, y, false, Math.max(1, A / 12), (x, yy, z, f) -> { String c = color; color = "white"; bed(x, yy, z, f.getOpposite()); color = c; });
                along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> loot(x, yy, z, "hospital"));
                along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> v.set(x, yy, z, "brewing_stand"));
            }
            case "surgery" -> {
                if (free(cx, y, cz) && free(cx, y, cz + 1)) { v.set(cx, y, cz, "smooth_quartz_slab[type=top]"); v.set(cx, y, cz + 1, "smooth_quartz_slab[type=top]"); v.set(cx, y + h - 1, cz, "sea_lantern"); }
                along(x0, z0, x1, z1, y, false, 2, (x, yy, z, f) -> loot(x, yy, z, "hospital"));
                along(x0, z0, x1, z1, y, false, 2, (x, yy, z, f) -> { v.set(x, yy, z, "iron_block"); if (v.empty(x, yy + 1, z)) v.set(x, yy + 1, z, "brewing_stand"); });
                along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> v.set(x, yy, z, "water_cauldron[level=2]"));
            }
            case "class" -> {
                for (int z = z0 + 3; z <= z1 - 1; z += 2)
                    for (int x = x0 + 1; x <= x1 - 1; x += 2)
                        if (free(x, y, z) && !nearDoor(x, y, z) && r.chance(.85)) { chair(x, y, z, N); if (free(x, y, z - 1)) table(x, y, z - 1); }
                for (int x = x0 + 1; x <= x1 - 1; x++) if (!v.empty(x, y + 1, z0 - 1) && v.empty(x, y + 1, z0)) v.set(x, y + 1, z0, B.f("green_wall_banner|oak_wall_sign", S));
                if (free(cx, y, z0 + 1)) v.set(cx, y, z0 + 1, B.f("lectern", S));
                along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> loot(x, yy, z, "school"));
            }
            case "library" -> {
                for (int x = x0 + 1; x <= x1 - 1; x += 3)
                    for (int z = z0 + 2; z <= z1 - 2; z++)
                        for (int k = 0; k < Math.min(3, h - 1); k++) if (v.empty(x, y + k, z) && r.chance(.88)) v.set(x, y + k, z, r.chance(.85) ? "bookshelf" : "chiseled_bookshelf[facing=" + r.pick("east", "west") + "]");
                along(x0, z0, x1, z1, y, false, 1 + A / 50, (x, yy, z, f) -> loot(x, yy, z, "library"));
            }
            case "cell" -> {
                along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> { String c = color; color = "gray"; bed(x, yy, z, f.getOpposite()); color = c; });
                along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> v.set(x, yy, z, "cauldron"));
            }
            case "armory" -> {
                along(x0, z0, x1, z1, y, false, 2 + A / 15, (x, yy, z, f) -> loot(x, yy, z, "police", f));
                along(x0, z0, x1, z1, y, false, 2, (x, yy, z, f) -> v.set(x, yy, z, B.f("grindstone[face=floor]", f)));
                along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> v.set(x, yy, z, "smithing_table"));
            }
            case "storage" -> {
                along(x0, z0, x1, z1, y, false, 2 + A / 12, (x, yy, z, f) -> {
                    if (r.chance(.35)) loot(x, yy, z, "storage"); else v.set(x, yy, z, r.pick("createdeco:brown_shipping_container|smooth_stone", "hay_block", "create:cardboard_block|composter", "cauldron", "scaffolding"));
                    if (r.chance(.35) && v.empty(x, yy + 1, z)) v.set(x, yy + 1, z, r.pick("hay_block", "create:cardboard_block|composter"));
                });
                // palés en el centro de los almacenes grandes
                if (A > 110) for (int z = z0 + 3; z + 1 <= z1 - 2; z += 5) for (int x = x0 + 3; x + 1 <= x1 - 2; x += 5) {
                    if (r.chance(.3)) continue;
                    String m = r.pick("create:cardboard_block|composter", "hay_block", "createdeco:brown_shipping_container|smooth_stone", "spruce_planks");
                    for (int a = 0; a < 2; a++) for (int c = 0; c < 2; c++) if (free(x + a, y, z + c) && !nearDoor(x + a, y, z + c)) {
                        if (r.chance(.12)) { loot(x + a, y, z + c, "storage"); continue; }
                        if (r.chance(.15)) continue;
                        v.set(x + a, y, z + c, m);
                        if (h > 2 && r.chance(.45) && v.empty(x + a, y + 1, z + c)) v.set(x + a, y + 1, z + c, m);
                    }
                }
            }
            case "workshop" -> workshop(x0, z0, x1, z1, y);
            case "shop_food" -> { gondolas(x0, z0, x1, z1, y, "food"); counter(x0, z0, x1, y); }
            case "shop_clothes" -> { gondolas(x0, z0, x1, z1, y, "clothes"); counter(x0, z0, x1, y); }
            case "shop_tools" -> { gondolas(x0, z0, x1, z1, y, "tools"); counter(x0, z0, x1, y); }
            case "shop_electronics" -> { gondolas(x0, z0, x1, z1, y, "electronics"); counter(x0, z0, x1, y); }
            case "pharmacy" -> {
                gondolas(x0, z0, x1, z1, y, "medicine"); counter(x0, z0, x1, y);
                along(x0, z0, x1, z1, y, false, 2, (x, yy, z, f) -> { v.set(x, yy, z, "smooth_quartz"); if (v.empty(x, yy + 1, z)) v.set(x, yy + 1, z, "brewing_stand"); });
            }
            case "gunshop" -> {
                counter(x0, z0, x1, y);
                along(x0, z0, x1, z1, y, false, 3 + A / 25, (x, yy, z, f) -> loot(x, yy, z, "guns", f));
                along(x0, z0, x1, z1, y, false, 2, (x, yy, z, f) -> v.set(x, yy, z, B.f("anvil", f.getClockWise())));
                along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> v.set(x, yy, z, "tacz:gun_smith_table|smithing_table"));
                along(x0, z0, x1, z1, y, false, 2, (x, yy, z, f) -> v.set(x, yy, z, "target"));
            }
            case "bookshop" -> { furnish("library", x0, z0 + 2, x1, z1, y, h); counter(x0, z0, x1, y); }
            case "diner", "restaurant" -> {
                boolean fast = type.equals("diner");
                int kz = z1 - Math.max(3, wz / 4);
                for (int x = x0 + 1; x <= x1; x++) if (free(x, y, kz) && x != x1 - 1) { v.set(x, y, kz, fast ? "smooth_quartz" : wood + "_planks"); if (free(x, y, kz - 1) && (x & 1) == 0) v.set(x, y, kz - 1, w("tall_stool") + "|" + wood + "_fence"); }
                for (int x = x0 + 1; x <= x1; x++) if (free(x, y, z1)) { if (r.chance(.3)) loot(x, y, z1, "kitchen", N); else v.set(x, y, z1, B.f(r.pick("smoker", "farmersdelight:stove|furnace", "furnace", "quartz_block"), N)); }
                for (int z = z0 + 1; z < kz - 2; z += 3)
                    for (int x = x0 + 1; x <= x1 - 1; x += 4) {
                        if (nearDoor(x, y, z) || !free(x, y, z)) continue;
                        table(x, y, z); onTable(x, y + 1, z);
                        if (x > x0 && free(x - 1, y, z)) chair(x - 1, y, z, E);
                        if (x < x1 && free(x + 1, y, z) && r.chance(.8)) chair(x + 1, y, z, W);
                    }
            }
            case "bank" -> {
                for (int x = x0 + 1; x <= x1 - 1; x++) if (free(x, y, cz)) { v.set(x, y, cz, "polished_andesite"); v.set(x, y + 1, cz, "createdeco:brass_bars|iron_bars"); }
                along(x0, cz + 1, x1, z1, y, false, 2, (x, yy, z, f) -> loot(x, yy, z, "bank"));
                along(x0, z0, x1, cz - 1, y, false, 3, (x, yy, z, f) -> v.set(x, yy, z, B.f(w("bench") + "|" + wood + "_stairs", f)));
            }
            case "lobby" -> {
                if (free(cx, y, cz + 1)) for (int x = cx - 2; x <= cx + 2; x++) if (free(x, y, cz + 1)) { v.set(x, y, cz + 1, r.pick("polished_andesite", "smooth_quartz")); if (x == cx) v.set(x, y + 1, cz + 1, "another_furniture:service_bell|bell"); }
                along(x0, z0, x1, z1, y, false, 3, (x, yy, z, f) -> sofa(x, yy, z, f));
                along(x0, z0, x1, z1, y, false, 3, (x, yy, z, f) -> { v.set(x, yy, z, "composter"); if (v.empty(x, yy + 1, z)) v.set(x, yy + 1, z, r.pick("azalea_leaves[persistent=true]", "flowering_azalea_leaves[persistent=true]", "oak_leaves[persistent=true]")); });
                along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> loot(x, yy, z, "office"));
                if (A > 90) hall(x0 + 2, z0 + 3, x1 - 2, z1 - 2, y, h);
            }
            case "garage" -> {
                along(x0, z0, x1, z1, y, false, 2, (x, yy, z, f) -> loot(x, yy, z, "garage"));
                along(x0, z0, x1, z1, y, false, 2, (x, yy, z, f) -> v.set(x, yy, z, r.pick("crafting_table", "smithing_table", B.exists("create:white_toolbox") ? "create:red_toolbox" : "anvil", "cauldron")));
            }
            case "lab" -> {
                along(x0, z0, x1, z1, y, false, 3 + A / 20, (x, yy, z, f) -> { v.set(x, yy, z, "smooth_quartz"); if (v.empty(x, yy + 1, z)) v.set(x, yy + 1, z, r.pick("brewing_stand", "flower_pot", "potted_warped_fungus", "potted_crimson_fungus", "air")); });
                along(x0, z0, x1, z1, y, false, 2, (x, yy, z, f) -> loot(x, yy, z, "lab"));
                if (free(cx, y, cz) && h > 2) { for (int k = 0; k < 2; k++) v.set(cx, y + k, cz, "lime_stained_glass"); }
            }
            default -> {}
        }
        mess(x0, z0, x1, z1, y);
    }

    /** Vestíbulos grandes: islas de asientos, jardineras, columnas y techo caído repartidas en una cuadrícula. */
    void hall(int x0, int z0, int x1, int z1, int y, int h) {
        for (int z = z0; z + 3 <= z1; z += 6) for (int x = x0; x + 4 <= x1; x += 7) {
            int ox = x + r.i(0, 1), oz = z + r.i(0, 1);
            boolean clear = true;
            for (int a = -1; a <= 5 && clear; a++) for (int b = -1; b <= 4 && clear; b++) clear = !(a >= 0 && a <= 4 && b >= 0 && b <= 3) || free(ox + a, y, oz + b) && v.empty(ox + a, y + 1, oz + b) && !nearDoor(ox + a, y, oz + b);
            if (!clear || r.chance(.1)) continue;
            switch (r.i(0, 6)) {
                case 0 -> { // sala de espera alrededor de una mesa
                    carpet(ox + 2, oz + 1, y);
                    table(ox + 2, y, oz + 1); onTable(ox + 2, y + 1, oz + 1);
                    sofa(ox, y, oz + 1, E); sofa(ox + 4, y, oz + 1, W);
                    if (r.chance(.6)) sofa(ox + 2, y, oz + 3, N);
                }
                case 1, 2 -> { // bancos enfrentados
                    for (int a = 0; a < 5; a++) { if (r.chance(.85)) v.set(ox + a, y, oz, B.f(w("bench") + "|" + wood + "_stairs", S)); if (r.chance(.8)) v.set(ox + a, y, oz + 3, B.f(w("bench") + "|" + wood + "_stairs", N)); }
                }
                case 3 -> { // jardinera desbordada
                    for (int a = 0; a < 5; a++) for (int b = 0; b < 3; b++) {
                        boolean rim = a == 0 || a == 4 || b == 0 || b == 2;
                        v.set(ox + a, y, oz + b, rim ? r.pick("stone_brick_slab[type=top]", "polished_andesite_slab[type=top]", "moss_block") : "rooted_dirt");
                        if (!rim) v.set(ox + a, y + 1, oz + b, r.pick("azalea", "flowering_azalea", "fern", "oak_leaves[persistent=true]", "oak_leaves[persistent=true]"));
                        else if (r.chance(.25)) v.set(ox + a, y + 1, oz + b, "moss_carpet");
                    }
                    if (h > 3) v.set(ox + 2, y + 2, oz + 1, "oak_leaves[persistent=true]");
                }
                case 4 -> { // columnas con papelera
                    for (int q = 0; q < h; q++) { v.set(ox, y + q, oz + 1, q == 0 || q == h - 1 ? "chiseled_stone_bricks" : "polished_andesite"); v.set(ox + 4, y + q, oz + 1, q == 0 || q == h - 1 ? "chiseled_stone_bricks" : "polished_andesite"); }
                    loot(ox + 1, y, oz + 1, "trash");
                    v.set(ox + 3, y, oz + 1, "composter");
                }
                case 5 -> { // techo desplomado
                    for (int a = 0; a < 5; a++) for (int b = 0; b < 4; b++) if (r.chance(.7 - .2 * (Math.abs(a - 2) + Math.abs(b - 1.5)) / 2)) {
                        v.set(ox + a, y, oz + b, r.pick("cobblestone", "andesite", "gravel", "cobblestone_slab", "stone_slab"));
                        if (r.chance(.25)) v.set(ox + a, y + 1, oz + b, r.pick("cobblestone_slab", "iron_bars", "gravel"));
                    }
                }
                default -> { // puesto improvisado de supervivientes
                    v.set(ox + 1, y, oz + 1, "campfire[lit=false]");
                    loot(ox + 3, y, oz, "camp");
                    bed(ox, y, oz + 3, E); bed(ox + 3, y, oz + 3, E);
                    v.set(ox + 4, y, oz + 1, "crafting_table");
                }
            }
        }
    }

    private boolean nearDoor(int x, int y, int z) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (doorAt(x + dx, y, z + dz)) return true;
        return false;
    }

    private void carpet(int cx, int cz, int y) {
        for (int x = cx - 1; x <= cx + 1; x++) for (int z = cz - 1; z <= cz + 1; z++) if (free(x, y, z) && r.chance(.85)) v.set(x, y, z, color + "_carpet");
    }

    public void sofa(int x, int y, int z, Direction f) {
        String base = "another_furniture:" + color + "_sofa";
        Direction left = f.getClockWise();
        int lx = x + left.getStepX(), lz = z + left.getStepZ();
        boolean two = free(lx, y, lz) && !v.empty(lx - f.getStepX(), y, lz - f.getStepZ());
        v.set(x, y, z, B.set(B.f(base + "|quartz_stairs", f), "type", two ? "right" : "single"));
        if (two) v.set(lx, y, lz, B.set(B.f(base + "|quartz_stairs", f), "type", "left"));
    }

    private void counter(int x0, int z0, int x1, int y) {
        int z = z0 + 2, a = r.chance(.5) ? x0 : Math.max(x0, x1 - 3);
        for (int x = a; x <= Math.min(x1, a + 3); x++)
            if (free(x, y, z) && !nearDoor(x, y, z)) {
                v.set(x, y, z, "smooth_stone");
                if (x == a + 1) v.set(x, y + 1, z, "another_furniture:service_bell|heavy_weighted_pressure_plate");
            }
    }

    /** Género de una estantería: siempre bloques enteros, así nada queda flotando. */
    private String[] stock(String table) {
        return switch (table) {
            case "food" -> new String[]{"barrel", "barrel", "create:cardboard_block|composter", "hay_block", "melon", "dried_kelp_block"};
            case "clothes" -> new String[]{"white_wool", "blue_wool", "gray_wool", "red_wool", "create:cardboard_block|composter", "light_gray_wool"};
            case "tools" -> new String[]{"barrel", "create:andesite_casing|smooth_stone", "create:industrial_iron_block|iron_block", "stripped_spruce_log", "create:cardboard_block|composter"};
            case "electronics" -> new String[]{"create:brass_casing|smooth_stone", "note_block", "black_concrete", "create:cardboard_block|composter", "redstone_lamp"};
            default -> new String[]{"smooth_quartz", "white_concrete", "create:cardboard_block|composter", "barrel", "chiseled_bookshelf[facing=east]"};
        };
    }

    /** Pasillos de estanterías: líneas seguidas de dos bloques de alto con pasos entre ellas. */
    private void gondolas(int x0, int z0, int x1, int z1, int y, String table) {
        String[] st = stock(table);
        String end = r.pick("smooth_stone", "stripped_" + wood + "_wood", "light_gray_concrete"), cap = r.pick("smooth_stone_slab", wood + "_slab");
        int a = z0 + 4, b = z1 - 1, cut = b - a > 9 ? (a + b) / 2 : -9;
        for (int x = x0 + 2; x <= x1 - 2; x += 3) {
            boolean low = r.chance(.4);
            for (int z = a; z <= b; z++) {
                if (z == cut || z == cut + 1 || !free(x, y, z) || nearDoor(x, y, z)) continue;
                boolean tip = z == a || z == b || z == cut - 1 || z == cut + 2;
                String side = "[facing=" + r.pick("east", "west") + "]";
                if (tip) v.set(x, y, z, end);
                else if (r.chance(.16)) loot(x, y, z, table, r.pick(E, W));
                else { String m = r.pick(st); v.set(x, y, z, m.equals("barrel") ? m + side : m); }
                if (!v.empty(x, y + 1, z) || r.chance(.12)) continue;
                if (low || tip) v.set(x, y + 1, z, cap);
                else { String m = r.pick(st); v.set(x, y + 1, z, m.equals("barrel") ? m + side : m); }
            }
        }
        along(x0, z0 + 3, x1, z1, y, true, (z1 - z0) / 2, (x, yy, z, f) -> {
            if (r.chance(.25)) loot(x, yy, z, table, f); else v.set(x, yy, z, "barrel[facing=" + f.getName() + "]");
            v.set(x, yy + 1, z, r.chance(.5) ? cap : "barrel[facing=" + f.getName() + "]");
        });
    }

    /** Mini taller de Create: máquinas sueltas que el jugador puede arreglar y reutilizar. */
    public void workshop(int x0, int z0, int x1, int z1, int y) {
        int n = Math.max(3, area(x0, z0, x1, z1) / 14);
        int[] k = {r.i(6)};
        along(x0, z0, x1, z1, y, false, n, (x, yy, z, f) -> {
            boolean up = v.empty(x, yy + 1, z) && v.empty(x, yy + 2, z);
            switch (k[0]++ % 7) {
                case 0 -> { v.set(x, yy, z, "create:depot|smooth_stone_slab"); if (up) v.set(x, yy + 2, z, B.f("create:mechanical_press|piston", f)); }
                case 1 -> { v.set(x, yy, z, "create:basin|cauldron"); if (up) v.set(x, yy + 2, z, "create:mechanical_mixer|iron_block"); }
                case 2 -> loot(x, yy, z, "workshop");
                case 3 -> { v.set(x, yy, z, "create:millstone|grindstone[face=floor]"); if (v.empty(x, yy + 1, z)) v.set(x, yy + 1, z, "create:hand_crank[facing=up]|lever[face=floor]"); }
                case 4 -> v.set(x, yy, z, B.f("create:mechanical_saw[facing=up]|stonecutter", Direction.UP));
                case 5 -> { v.set(x, yy, z, "create:andesite_casing|iron_block"); if (v.empty(x, yy + 1, z)) v.set(x, yy + 1, z, B.set(B.s("create:cogwheel|iron_bars"), "axis", "y")); }
                default -> { v.set(x, yy, z, r.pick("crafting_table", "smithing_table", "create:brown_toolbox|anvil", "create:item_vault|barrel")); }
            }
        });
        along(x0, z0, x1, z1, y, false, 1, (x, yy, z, f) -> loot(x, yy, z, "workshop"));
    }
}
