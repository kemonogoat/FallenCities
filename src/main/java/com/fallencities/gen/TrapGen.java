package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.Traps;
import com.fallencities.plan.Quarry;
import com.fallencities.util.Rand;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Escribe las trampas de TNT de una mina: placas, cables de lado a lado de la rampa, barriles que estallan al abrirlos y vetas. En el suelo, placas de presión de Copycats+ vestidas con el bloque que tienen debajo; sin ese
 * mod, mena de redstone, que se enciende al pisarla, con un observador debajo. En las paredes, una veta con un observador detrás.
 * Nada de esto recibe avisos al generarse, así que ninguna salta sola. Lo que pasa al dispararse está en com.fallencities.Miners.
 */
public final class TrapGen {
    private static final String PLATE = "copycats:copycat_stone_pressure_plate";

    static void run(W w, Quarry q, QuarryGen g) { for (Traps.Trap t : q.traps()) if (w.in(t.x(), t.z())) switch (t.kind()) { case VEIN -> vein(w, q, g, t); case WIRE -> wire(w, q, t); case BARREL -> barrel(w, q, t); default -> floor(w, g, t); } }

    /** Roca o suelo del montón, entero y sin datos: lo único que se sustituye. */
    private static boolean plain(BlockState s) { return s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && s.isRedstoneConductor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && !s.hasBlockEntity() && !s.is(Blocks.BEDROCK); }

    private static void floor(W w, QuarryGen g, Traps.Trap t) {
        String id = plate();
        for (int k : new int[]{0, -1, 1}) {
            int x = t.x() + k * t.d().getStepX(), y = t.y(), z = t.z() + k * t.d().getStepZ();
            BlockState s = w.get(x, y, z);
            if (!plain(s) || !w.get(x, y + 1, z).isAir() || !plain(w.get(x, y - 1, z)) || !plain(w.get(x, y - 2, z)) || !plain(w.get(x, y - 3, z))) { if (k == 0) return; continue; }
            if (id != null) {
                CompoundTag n = new CompoundTag(), item = new CompoundTag();
                item.putString("id", BuiltInRegistries.ITEM.getKey(s.getBlock().asItem()).toString()); item.putInt("count", 1);
                n.putString("id", id); n.put("Material", NbtUtils.writeBlockState(s)); n.put("Item", item); n.putBoolean("EnableCT", true);
                w.set(x, y + 1, z, B.s(PLATE), n);
                w.set(x, y - 1, z, "tnt");
            } else {
                w.set(x, y, z, g.dark(x, y, z) ? "deepslate_redstone_ore" : "redstone_ore");
                w.set(x, y - 1, z, "observer[facing=up]");
                w.set(x, y - 2, z, "tnt");
            }
        }
    }

    /** ¿Suelo macizo tres bloques y aire encima? */
    private static boolean fits(W w, int x, int y, int z) { return plain(w.get(x, y, z)) && plain(w.get(x, y - 1, z)) && plain(w.get(x, y - 2, z)) && w.get(x, y + 1, z).isAir() && w.get(x, y + 2, z).isAir(); }

    /** Cable entre dos postes, con la carga enterrada bajo cada uno: el gancho da corriente al poste y el poste a la TNT. */
    private static void wire(W w, Quarry q, Traps.Trap t) {
        int sx = t.d().getStepX(), sz = t.d().getStepZ(), y = t.y();
        for (int a = -3; a <= 3; a++) if (!fits(w, t.x() + a * sx, y, t.z() + a * sz)) return;
        String post = new Rand(Rand.hash(q.seed ^ 0x7249, t.x(), t.z(), y)).pick(new String[]{"stripped_spruce_log", "spruce_log", "oak_log", "cobblestone"}), run = sx != 0 ? "east=true,west=true" : "north=true,south=true";
        for (int a = -3; a <= 3; a++) {
            int x = t.x() + a * sx, z = t.z() + a * sz;
            if (Math.abs(a) == 3) { w.set(x, y + 1, z, post); w.set(x, y, z, "tnt"); w.set(x, y - 1, z, "tnt"); }
            else if (Math.abs(a) == 2) w.set(x, y + 1, z, "tripwire_hook[attached=true,facing=" + (a < 0 ? t.d() : t.d().getOpposite()).getName() + "]");
            else w.set(x, y + 1, z, "tripwire[attached=true," + run + "]");
        }
    }

    /** Barril con botín y un observador debajo, que ve cómo se abre la tapa o cómo desaparece el barril. */
    private static void barrel(W w, Quarry q, Traps.Trap t) {
        int x = t.x(), y = t.y(), z = t.z(), sx = t.d().getStepX(), sz = t.d().getStepZ();
        if (!fits(w, x, y, z) || !plain(w.get(x, y - 3, z))) return;
        CompoundTag n = new CompoundTag();
        n.putString("id", "minecraft:barrel"); n.putString("LootTable", "fallencities:chests/mine"); n.putLong("LootTableSeed", Rand.hash(q.seed, x, z, y));
        w.set(x, y + 1, z, B.s("barrel[facing=up]"), n);
        w.set(x, y, z, "observer[facing=up]");
        w.set(x, y - 1, z, "tnt");
        w.set(x, y - 2, z, "tnt");
        for (int a = -1; a <= 1; a += 2) if (plain(w.get(x + a * sx, y - 1, z + a * sz)) && plain(w.get(x + a * sx, y, z + a * sz))) w.set(x + a * sx, y - 1, z + a * sz, "tnt");
    }

    /** Quita las trampas de ese chunk que tengan una vía a menos de diez bloques en planta: volarían los caballetes. Sin avisar a los vecinos, así que no saltan. */
    static void disarm(W w, Quarry q, List<int[]> rails) {
        for (Traps.Trap t : q.traps()) {
            if (!w.in(t.x(), t.z()) || rails.stream().noneMatch(r -> r[1] > t.y() - 12 && Math.hypot(r[0] - t.x(), r[2] - t.z()) < 10)) continue;
            BlockState rock = B.s(t.y() > 0 ? "stone" : "deepslate");
            for (int pass = 0; pass < 2; pass++) for (int a = -3; a <= 3; a++) for (int b = -2; b <= 1; b++) { // primero las cargas y luego lo que las dispara
                int x = t.x() + a * t.d().getStepX(), y = t.y() + b, z = t.z() + a * t.d().getStepZ();
                BlockState s = w.get(x, y, z);
                if (pass == 0) { if (s.is(Blocks.TNT) && t.holds(new BlockPos(x, y, z))) w.set(x, y, z, rock); }
                else if (b < 1 && s.is(Blocks.OBSERVER)) w.set(x, y, z, rock);
                else if (b == 1 && (s.is(Blocks.TRIPWIRE) || s.is(Blocks.TRIPWIRE_HOOK))) w.set(x, y, z, B.AIR);
                else if (b == 1 && !t.vein() && B.exists(PLATE) && s.is(B.s(PLATE).getBlock())) w.set(x, y, z, B.AIR);
            }
        }
    }

    private static final String[][] BAIT = {{"iron_ore", "gold_ore"}, {"gold_ore", "lapis_ore"}, {"diamond_ore", "gold_ore", "emerald_ore"}, {"diamond_ore", "diamond_ore", "emerald_ore"}};

    private static void vein(W w, Quarry q, QuarryGen g, Traps.Trap t) {
        int x = t.x(), y = t.y(), z = t.z(), sx = t.d().getStepX(), sz = t.d().getStepZ();
        if (!w.get(x + sx, y, z + sz).isAir()) return;
        for (int k = 0; k < 3; k++) if (!plain(w.get(x - k * sx, y, z - k * sz)) || !plain(w.get(x - k * sx, y - 1, z - k * sz))) return;
        Rand r = new Rand(Rand.hash(q.seed ^ 0x7248, x, z, y));
        boolean charge = r.chance(.25); // una de cada cuatro es un barreno sin estallar, a la vista: quitarlo dispara el resto
        String id = charge ? "tnt" : r.pick(BAIT[Math.max(0, Math.min(3, (q.g - y) * 4 / q.depth()))]);
        ore(w, g, x, y, z, id);
        // otra casilla de la misma cara, para que parezca una veta
        int side = r.chance(.5) ? 1 : -1, up = r.i(-1, 1);
        if (w.get(x + side * sz + sx, y + up, z + side * sx + sz).isAir() && plain(w.get(x + side * sz, y + up, z + side * sx))) ore(w, g, x + side * sz, y + up, z + side * sx, id);
        w.set(x - sx, y, z - sz, B.f("observer", t.d()));
        w.set(x - 2 * sx, y, z - 2 * sz, "tnt");
        w.set(x - 2 * sx, y - 1, z - 2 * sz, "tnt");
    }

    private static void ore(W w, QuarryGen g, int x, int y, int z, String id) { if (id.equals("tnt")) w.set(x, y, z, id); else w.set(x, y, z, (g.dark(x, y, z) ? "deepslate_" : "") + id); }

    private static String type;

    /** Con qué nombre guarda sus datos la placa; null si Copycats+ no está. Se le pregunta al propio bloque para no depender de su versión. */
    private static synchronized String plate() {
        if (type != null) return type.isEmpty() ? null : type;
        type = "";
        if (B.exists(PLATE)) {
            BlockState s = B.s(PLATE);
            var e = s.getBlock() instanceof EntityBlock b && s.hasProperty(BlockStateProperties.POWERED) ? b.newBlockEntity(BlockPos.ZERO, s) : null;
            if (e != null) type = String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(e.getType()));
        }
        return type.isEmpty() ? null : type;
    }

    private TrapGen() {}
}
