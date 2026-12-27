package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.Vehicles;
import com.fallencities.build.B;
import com.fallencities.build.Vox;
import com.fallencities.plan.Landmarks;
import com.fallencities.util.Rand;
import java.util.ArrayDeque;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Barco de un esquema, atracado en el puerto. Se dibuja con el terreno, chunk a chunk, y no se ensambla: son miles de bloques que
 * la física tendría que mover en un solo tick y seguir calculando después.
 */
record Berth(Vehicles.Spec ship, int u, int v, boolean quay) {
    /** Sitio libre de un amarre, y calado que admite la dársena con margen hasta el fondo. */
    private static final int LONG = 86, WIDE = 27, DEEP = 10, QUAY = 70;

    /** Junto al muelle, en lugar del carguero, o fondeado delante, en lugar del hundido. Uno como mucho; null si no toca o no cabe. */
    static Berth of(Landmarks.Spot s) {
        for (int k = 0; k < 2; k++) {
            Rand r = new Rand(Rand.hash(s.seed ^ 0xBA2L, k, 0));
            if (!r.chance(FCConfig.VEHICLE_RATE.get())) continue;
            Vehicles.Spec c = Vehicles.fit(r, Vehicles.SHIP, LONG, WIDE, 99);
            if (c != null && c.lift() <= DEEP) return new Berth(c, k == 0 ? 9 : 20, k == 0 ? QUAY - c.d() : -170, k == 0);
        }
        return null;
    }

    void add(Pieces q, Landmarks.Spot s) {
        q.turned(u, v, ship.w(), ship.d(), -1, () -> com.fallencities.Models.turn(vox(ship, !quay, s.seed), switch (s.front) { case EAST -> Rotation.CLOCKWISE_90; case SOUTH -> Rotation.CLOCKWISE_180; case WEST -> Rotation.COUNTERCLOCKWISE_90; default -> Rotation.NONE; }));
        int[] p = ship.tag().getIntArray(Vehicles.PLANK);
        if (quay && p.length == 2) { int far = QUAY - v - 1 - edge(ship, p); q.add(u + p[0], QUAY - far, 2 + p[1] - ship.lift() - 1, far + 1, 0, Direction.NORTH, () -> stairs(p[1] - ship.lift() - 1, far)); }
    }

    /** Fila del costado que da al muelle, a la altura de la cubierta de la pasarela. */
    private static int edge(Vehicles.Spec s, int[] p) {
        int e = 0;
        ListTag pal = s.tag().getList("palette", Tag.TAG_COMPOUND);
        for (Tag b : s.tag().getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) b;
            ListTag at = c.getList("pos", Tag.TAG_INT);
            if (at.getInt(0) == p[0] && at.getInt(1) == p[1] && !pal.getCompound(c.getInt("state")).getString("Name").equals("minecraft:air")) e = Math.max(e, at.getInt(2));
        }
        return e;
    }

    /** Rampa de escalones pegada al borde del muelle y paso hasta la borda. up = alto de la cubierta sobre el muelle; far = agua que se salva. */
    private static Vox stairs(int up, int far) {
        Vox v = new Vox(2 + up, up + 4, far + 1, 0);
        for (int x = 0; x < 2; x++) for (int z = 0; z <= far; z++) v.set(x, up, z, "spruce_planks");
        for (int x = 0; x < 2; x++) for (int y = 1; y < up; y++) v.set(x, y, far, "polished_deepslate");
        for (int k = 0; k < up; k++) { v.set(2 + k, up - k, far, "polished_deepslate_stairs[facing=west]"); for (int y = 1; y < up - k; y++) v.set(2 + k, y, far, "polished_deepslate"); }
        return v;
    }

    /** El esquema como bloques sueltos, con su paso y su escala en la borda. Lo que va bajo el agua queda seco por dentro. */
    private static Vox vox(Vehicles.Spec s, boolean ladder, long seed) {
        int D = s.d(), sea = s.lift();
        Vox v = model(s, seed, "harbor", "military", "storage");
        int[] p = s.tag().getIntArray(Vehicles.PLANK);
        if (p.length == 2) {
            int e = edge(s, p);
            for (int z = e; z < D; z++) for (int y = p[1] + 1; y <= p[1] + 2; y++) if (!v.empty(p[0], y, z)) v.set(p[0], y, z, B.AIR); // paso en la borda
            if (ladder) for (int y = sea - 1; y <= p[1]; y++) v.set(p[0], y, e + 1, "ladder[facing=south,waterlogged=" + (y < sea) + "]");
        }
        dry(v, sea);
        return v;
    }

    /** Un esquema que no se ensambla: solo los copycats conservan sus datos, y los baúles llevan botín de esas tablas. */
    static Vox model(Vehicles.Spec s, long seed, String... loot) {
        Vox v = new Vox(s.w(), s.h(), s.d(), s.lift());
        ListTag pal = s.tag().getList("palette", Tag.TAG_COMPOUND);
        BlockState[] st = new BlockState[pal.size()];
        for (int k = 0; k < st.length; k++) {
            st[k] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), pal.getCompound(k));
            if (st[k].is(net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK)) st[k] = B.s("red_concrete"); // daba corriente a los cañones
            if (st[k].hasProperty(BlockStateProperties.WATERLOGGED)) st[k] = st[k].setValue(BlockStateProperties.WATERLOGGED, false);
            if (st[k].isAir() || st[k].getBlock() instanceof net.minecraft.world.level.block.LiquidBlock || st[k].is(net.minecraft.world.level.block.Blocks.STRUCTURE_VOID)) st[k] = null;
        }
        Rand r = new Rand(seed ^ 0xBA3L);
        for (Tag b : s.tag().getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) b;
            BlockState q = st[c.getInt("state")];
            if (q == null) continue;
            ListTag p = c.getList("pos", Tag.TAG_INT);
            int x = p.getInt(0), y = p.getInt(1), z = p.getInt(2);
            v.set(x, y, z, q);
            if (q.is(net.minecraft.world.level.block.Blocks.BARREL)) {
                CompoundTag t = new CompoundTag();
                t.putString("id", "minecraft:barrel"); t.putString("LootTable", "fallencities:chests/" + r.pick(loot)); t.putLong("LootTableSeed", r.next());
                v.tag(x, y, z, t);
            } else if (c.contains("nbt") && BuiltInRegistries.BLOCK.getKey(q.getBlock()).getPath().contains("copycat")) v.tag(x, y, z, c.getCompound("nbt"));
        }
        return v;
    }

    /** Por debajo del agua, lo que el mar alcanza desde fuera se deja como está; lo demás es el interior y se vacía. */
    private static void dry(Vox v, int sea) {
        boolean[] wet = new boolean[v.sx * sea * v.sz];
        ArrayDeque<int[]> q = new ArrayDeque<>();
        for (int y = 0; y < sea; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) if (x == 0 || z == 0 || y == 0 || x == v.sx - 1 || z == v.sz - 1) reach(v, wet, q, x, y, z, sea);
        while (!q.isEmpty()) { int[] p = q.poll(); for (Direction d : Direction.values()) reach(v, wet, q, p[0] + d.getStepX(), p[1] + d.getStepY(), p[2] + d.getStepZ(), sea); }
        for (int y = 0; y < sea; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) if (v.empty(x, y, z) && !wet[(y * v.sz + z) * v.sx + x]) v.set(x, y, z, B.AIR);
        // las piezas parciales del casco que tocan el mar, y no el interior, van inundadas: sin aire a la vista
        for (int y = 0; y < sea; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
            BlockState b = v.get(x, y, z);
            if (b == null || !b.hasProperty(BlockStateProperties.WATERLOGGED)) continue;
            boolean out = x == 0 || z == 0 || y == 0 || x == v.sx - 1 || z == v.sz - 1, in = false;
            for (Direction d : Direction.values()) {
                int a = x + d.getStepX(), c = y + d.getStepY(), e = z + d.getStepZ();
                if (!v.in(a, c, e)) continue;
                if (v.empty(a, c, e)) { if (c < sea && wet[(c * v.sz + e) * v.sx + a]) out = true; else in = true; }
            }
            if (!out || in) continue;
            CompoundTag t = v.tagAt(x, y, z);
            v.set(x, y, z, b.setValue(BlockStateProperties.WATERLOGGED, true));
            if (t != null) v.tag(x, y, z, t);
        }
    }

    private static void reach(Vox v, boolean[] wet, ArrayDeque<int[]> q, int x, int y, int z, int sea) {
        if (y >= sea || !v.in(x, y, z) || !v.empty(x, y, z)) return;
        int k = (y * v.sz + z) * v.sx + x;
        if (!wet[k]) { wet[k] = true; q.add(new int[]{x, y, z}); }
    }
}
