package com.fallencities.build;

import com.fallencities.Vehicles;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;

/**
 * Barcas propias del muelle, hechas aquí y no leídas de un archivo: dos motores portátiles, cada uno con su embrague y su hélice de Aeronautics.
 * La palanca de cada embrague arranca echada (parada); al soltarla, esa hélice empuja. Con una sola se gira.
 */
public final class CoastBoats {
    /** Categoría de las plazas de barca. */
    public static final String KIND = "lancha";

    private CoastBoats() {}

    public static List<Vehicles.Spec> specs() {
        if (!ModList.get().isLoaded("aeronautics")) return List.of();
        return List.of(spec("fc_lancha", boat(11, "spruce", "red", false), 10), spec("fc_bote", boat(9, "oak", "blue", false), 8), spec("fc_pesquera", boat(11, "dark_oak", "green", true), 6));
    }

    /** Proa a +x. La capa 0 va metida en el agua. */
    private static Vox boat(int len, String wood, String paint, boolean cabin) {
        Vox v = new Vox(len, cabin ? 6 : 3, 5, 0);
        String planks = wood + "_planks", slab = wood + "_slab[type=bottom]";
        for (int x = 1; x < len; x++) {
            int h = x >= len - 2 ? (x == len - 1 ? 0 : 1) : 2; // medio ancho: la proa se afila
            for (int z = 2 - h; z <= 2 + h; z++) {
                v.set(x, 0, z, planks);
                boolean side = z == 2 - h || z == 2 + h || x == 1 || x >= len - 2;
                if (side) v.set(x, 1, z, paint + "_wool");
            }
        }
        for (int z = 1; z <= 3; z += 2) { // cada banda: hélice, embrague con su palanca y motor
            v.set(0, 1, z, "aeronautics:wooden_propeller[facing=west]");
            v.set(1, 1, z, "create:clutch[axis=x,powered=true]");
            v.set(1, 2, z, "lever[face=floor,facing=east,powered=true]");
            v.set(2, 1, z, "simulated:red_portable_engine[facing=west]");
        }
        v.set(1, 1, 2, planks);
        v.set(len - 4, 1, 2, "create:" + paint + "_seat|" + wood + "_stairs[facing=west]");
        v.set(4, 1, 1, "barrel[facing=up]");
        v.set(len - 1, 1, 2, slab);
        if (cabin) {
            for (int y = 1; y <= 3; y++) for (int z = 1; z <= 3; z += 2) v.set(len - 3, y, z, wood + "_fence");
            v.fill(len - 5, 4, 1, len - 3, 4, 3, slab);
            for (int y = 1; y <= 3; y++) for (int z = 1; z <= 3; z += 2) v.set(len - 5, y, z, wood + "_fence");
            v.set(len - 4, 5, 2, "lantern");
        }
        Finish.connect(v);
        return v;
    }

    private static Vehicles.Spec spec(String name, Vox v, double weight) {
        ListTag palette = new ListTag(), blocks = new ListTag();
        List<BlockState> seen = new ArrayList<>();
        for (int x = 0; x < v.sx; x++) for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) {
            BlockState s = v.get(x, y, z);
            if (s == null || s.isAir()) continue;
            int k = seen.indexOf(s);
            if (k < 0) { k = seen.size(); seen.add(s); palette.add(NbtUtils.writeBlockState(s)); }
            CompoundTag b = new CompoundTag();
            b.put("pos", ints(x, y, z));
            b.putInt("state", k);
            // el motor y el barril llevan datos para que Vehicles les ponga carbón y botín
            String id = s.getBlock() == Blocks.BARREL ? "minecraft:barrel" : B.key(s).equals("simulated:red_portable_engine") ? "simulated:portable_engine" : null;
            if (id != null) { CompoundTag n = new CompoundTag(); n.putString("id", id); b.put("nbt", n); }
            blocks.add(b);
        }
        CompoundTag t = new CompoundTag();
        t.put("size", ints(v.sx, v.sy, v.sz));
        t.put("palette", palette);
        t.put("blocks", blocks);
        t.put("entities", new ListTag());
        NbtUtils.addCurrentDataVersion(t);
        return new Vehicles.Spec(name, v.sx, v.sy, v.sz, weight, false, 1, Set.of(KIND), Direction.EAST, false, t);
    }

    private static ListTag ints(int... a) {
        ListTag l = new ListTag();
        for (int n : a) l.add(IntTag.valueOf(n));
        return l;
    }
}
