package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;

/** Qué sale de cada spawner. Los zombies de mods solo entran si el mod está instalado. */
public final class Mobs {
    public enum Kind { WALKERS, SPECIAL, SEWER, INFECTED_LAB }

    private record W(String id, int w) {}

    private static final ConcurrentHashMap<Kind, List<W>> CACHE = new ConcurrentHashMap<>();

    private Mobs() {}

    private static List<W> table(Kind k) {
        return CACHE.computeIfAbsent(k, kk -> {
            List<W> l = new ArrayList<>();
            for (String e : switch (kk) {
                case WALKERS -> FCConfig.WALKERS.get();
                case SPECIAL -> FCConfig.SPECIALS.get();
                case SEWER -> FCConfig.SEWER.get();
                case INFECTED_LAB -> FCConfig.LAB.get();
            }) {
                String[] p = e.split("\\*");
                ResourceLocation id = ResourceLocation.tryParse(p[0].trim());
                if (id != null && BuiltInRegistries.ENTITY_TYPE.containsKey(id)) l.add(new W(id.toString(), weight(p)));
            }
            if (l.isEmpty()) l.add(new W("minecraft:zombie", 1));
            return l;
        });
    }

    private static int weight(String[] p) {
        try { return p.length > 1 ? Math.max(1, (int) Math.round(Double.parseDouble(p[1].trim()))) : 1; } catch (NumberFormatException e) { return 1; }
    }

    public static String pick(Kind k, Rand r) {
        List<W> t = table(k);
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

    public static CompoundTag spawner(Kind k, Rand r) {
        CompoundTag t = new CompoundTag();
        t.putString("id", "minecraft:mob_spawner");
        t.putShort("Delay", (short) r.i(20, 200));
        t.putShort("MinSpawnDelay", (short) 300);
        t.putShort("MaxSpawnDelay", (short) 900);
        t.putShort("SpawnCount", (short) 2);
        t.putShort("MaxNearbyEntities", (short) 4);
        t.putShort("RequiredPlayerRange", (short) 18);
        t.putShort("SpawnRange", (short) 4);
        ListTag pot = new ListTag();
        CompoundTag first = null;
        for (int i = 0; i < 4; i++) {
            CompoundTag data = new CompoundTag();
            data.put("entity", entity(pick(k, r), r));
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
