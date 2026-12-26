package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.Struct;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

/** Qué sale de cada spawner. Los zombies de mods solo entran si el mod está instalado. */
public final class Mobs {
    public enum Kind { WALKERS, SPECIAL, SEWER, INFECTED_LAB, STRANGE }

    private record W(String id, int w) {}

    private static final ConcurrentHashMap<Kind, List<W>> CACHE = new ConcurrentHashMap<>();

    private static final ConcurrentHashMap<Struct, List<W>> OWN = new ConcurrentHashMap<>();

    private Mobs() {}

    /** Al parar el servidor: el siguiente mundo puede arrancar con otra configuración. */
    public static void clear() { CACHE.clear(); OWN.clear(); }

    private static List<W> parse(List<? extends String> t) {
        List<W> l = new ArrayList<>();
        for (String e : t) {
            String[] p = e.split("\\*");
            ResourceLocation id = ResourceLocation.tryParse(p[0].trim());
            if (id != null && BuiltInRegistries.ENTITY_TYPE.containsKey(id)) l.add(new W(id.toString(), weight(p)));
        }
        return l;
    }

    /** Los mobs puestos en el apartado de esa estructura; vacía si manda la lista general. */
    private static List<W> own(Struct s) { return s == null ? List.of() : OWN.computeIfAbsent(s, k -> parse(k.mobs())); }

    /** ¿Tiene esa estructura mobs propios? */
    public static boolean custom(Struct s) { return !own(s).isEmpty(); }

    /** Uno de los de la estructura o, si no tiene lista propia, de la general. */
    public static String pick(Struct s, Kind k, Rand r) { List<W> l = own(s); return l.isEmpty() ? pick(k, r) : pick(l, r); }

    private static List<W> table(Kind k) {
        return CACHE.computeIfAbsent(k, kk -> {
            List<W> l = parse(switch (kk) {
                case WALKERS -> FCConfig.WALKERS.get();
                case SPECIAL -> FCConfig.SPECIALS.get();
                case SEWER -> FCConfig.SEWER.get();
                case INFECTED_LAB -> FCConfig.LAB.get();
                case STRANGE -> List.of("minecraft:enderman*4", "minecraft:phantom*3", "minecraft:endermite*2", "minecraft:silverfish*2", "minecraft:zombie*2"); // la ciudad desconocida; se cambian en su apartado de la configuración
            });
            if (l.isEmpty()) l.add(new W("minecraft:zombie", 1));
            return l;
        });
    }

    private static int weight(String[] p) {
        try { return p.length > 1 ? Math.max(1, (int) Math.round(Double.parseDouble(p[1].trim()))) : 1; } catch (NumberFormatException e) { return 1; }
    }

    public static String pick(Kind k, Rand r) {
        return pick(table(k), r);
    }

    private static String pick(List<W> t, Rand r) {
        int n = 0;
        for (W w : t) n += w.w;
        int q = r.i(n);
        for (W w : t) if ((q -= w.w) < 0) return w.id;
        return t.get(0).id;
    }

    /** Equipo de superviviente caído para los zombies normales. */
    static CompoundTag entity(String id, Rand r) {
        CompoundTag e = new CompoundTag();
        e.putString("id", id);
        if (id.startsWith("minecraft:zombie")) {
            ListTag armor = new ListTag();
            String[][] kit = {{"leather_boots", "leather_leggings", "leather_chestplate", "leather_helmet"}, {"iron_boots", "chainmail_leggings", "iron_chestplate", "iron_helmet"}};
            String[] k = kit[r.chance(.12) ? 1 : 0];
            for (int i = 0; i < 4; i++) {
                CompoundTag it = new CompoundTag();
                if (r.chance(i == 3 ? .5 : .3)) { it.putString("id", "minecraft:" + k[i]); it.putInt("count", 1); }
                armor.add(it);
            }
            e.put("ArmorItems", armor);
        }
        ListTag tags = new ListTag();
        tags.add(StringTag.valueOf("fallencities"));
        e.put("Tags", tags);
        return e;
    }

    /** Completa los spawners de un edificio según su tamaño, contando los que ya tiene: en suelos bajo techo y despejados. */
    static void fill(Vox v, Rand r, Kind kind) {
        int had = 0, want = (int) Math.round(v.sx * v.sz * v.sy / 7000.0 * r.d(.6, 1.3));
        BlockState sp = B.s("spawner");
        for (int i : v.tags.keySet()) if (v.get(i % v.sx, i / (v.sx * v.sz), i % (v.sx * v.sz) / v.sx) == sp) had++;
        for (int k = 0, n = had; k < want * 25 && n < want; k++) {
            int x = r.i(2, v.sx - 3), z = r.i(2, v.sz - 3), y = r.i(1, v.sy - 8);
            if (!v.solid(x, y - 1, z) || !v.empty(x, y, z) || !v.empty(x, y + 1, z)) continue;
            boolean roof = false;
            for (int q = 2; q < 7 && !roof; q++) roof = v.solid(x, y + q, z);
            for (int q = 0; q < 9; q++) roof &= v.empty(x - 1 + q % 3, y, z - 1 + q / 3); // nunca en un pasillo estrecho ni en una escalera
            if (!roof) continue;
            n++;
            if (!r.chance(FCConfig.SPAWNERS.get())) continue;
            v.set(x, y, z, "spawner");
            v.tag(x, y, z, spawner(r.chance(.2) ? Kind.SPECIAL : kind, r));
        }
    }

    public static CompoundTag spawner(Kind k, Rand r) { return spawner(null, k, r); }

    /** El de una estructura concreta. Normalmente no hace falta: gen/W cambia los mobs al escribir el spawner si la estructura tiene lista propia. */
    public static CompoundTag spawner(Struct own, Kind k, Rand r) {
        CompoundTag t = new CompoundTag();
        t.putString("id", "minecraft:mob_spawner");
        t.putShort("Delay", (short) r.i(20, 200));
        t.putShort("MinSpawnDelay", (short) 240);
        t.putShort("MaxSpawnDelay", (short) 700);
        t.putShort("SpawnCount", (short) 3);
        t.putShort("MaxNearbyEntities", (short) 5);
        t.putShort("RequiredPlayerRange", (short) 20);
        t.putShort("SpawnRange", (short) 4);
        ListTag pot = new ListTag();
        CompoundTag first = null;
        for (int i = 0; i < 4; i++) {
            CompoundTag data = new CompoundTag();
            data.put("entity", entity(pick(own, k, r), r));
            CompoundTag rules = new CompoundTag();
            CompoundTag light = new CompoundTag();
            light.putString("type", "minecraft:uniform");
            light.putInt("min_inclusive", 0);
            light.putInt("max_inclusive", 15);
            rules.put("sky_light_limit", light);
            rules.put("block_light_limit", light.copy());
            data.put("custom_spawn_rules", rules);
            CompoundTag w = new CompoundTag();
            w.put("data", data);
            w.putInt("weight", 1);
            pot.add(w);
            if (first == null) first = data;
        }
        t.put("SpawnPotentials", pot);
        t.put("SpawnData", first.copy());
        return t;
    }
}
