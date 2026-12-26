package com.fallencities.gen;

import com.fallencities.plan.City;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Memo;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.common.Tags;

/** Cuánto hay de desierto y de nieve en cada punto de una ciudad, de 0 a 1 y sin cortes. Sale del bioma del plano, mirado en una malla. */
final class ClimateMap {
    static final int SAND = 0, RED = 1, SNOW = 2;
    private static final int S = 12;
    private static final Map<City, ClimateMap> ALL = Collections.synchronizedMap(new WeakHashMap<>());

    private final Memo<float[]> node;

    static ClimateMap of(WorldPlan p, City c) {
        ClimateMap m = ALL.get(c);
        if (m == null) synchronized (ALL) { m = ALL.computeIfAbsent(c, k -> new ClimateMap(p, k)); }
        return m;
    }

    private ClimateMap(WorldPlan p, City city) {
        // city solo se usa a través de una referencia débil: la clave del mapa no debe quedar retenida por su propio valor
        var ref = new java.lang.ref.WeakReference<>(city);
        Memo<Integer> raw = new Memo<>(k -> { City c = ref.get(); return c == null ? -1 : kind(p, c, Memo.a(k) * S, Memo.b(k) * S); });
        node = new Memo<>(k -> {
            float[] f = new float[3];
            for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) { int q = raw.get(Memo.key(Memo.a(k) + i, Memo.b(k) + j)); if (q >= 0) f[q] += (i == 0 ? 2 : 1) * (j == 0 ? 2 : 1) / 16f; }
            return f;
        });
    }

    private static int kind(WorldPlan p, City c, int x, int z) {
        int y = (int) Math.round(c.surf(x, z));
        Holder<Biome> b = p.t.biome(x, y, z);
        if (b.value().hasPrecipitation() && b.value().coldEnoughToSnow(new BlockPos(x, y + 1, z))) return SNOW;
        if (b.is(BiomeTags.IS_BADLANDS) || b.is(Tags.Biomes.IS_BADLANDS)) return RED;
        return b.is(Tags.Biomes.IS_DESERT) || b.is(Tags.Biomes.IS_SANDY) && !b.is(BiomeTags.IS_BEACH) ? SAND : -1;
    }

    /** ¿Hay algo de eso a menos de unos veinte bloques de ese chunk? */
    boolean any(int x0, int z0, int what) {
        for (int j = Math.floorDiv(z0 - 18, S); j <= Math.floorDiv(z0 + 33, S) + 1; j++) for (int i = Math.floorDiv(x0 - 18, S); i <= Math.floorDiv(x0 + 33, S) + 1; i++) {
            float[] f = node.get(Memo.key(i, j));
            if (what == SNOW ? f[SNOW] > 0 : f[SAND] + f[RED] > 0) return true;
        }
        return false;
    }

    double at(int x, int z, int what) {
        int i = Math.floorDiv(x, S), j = Math.floorDiv(z, S);
        double u = (x - i * S) / (double) S, v = (z - j * S) / (double) S;
        double a = node.get(Memo.key(i, j))[what], b = node.get(Memo.key(i + 1, j))[what], c = node.get(Memo.key(i, j + 1))[what], d = node.get(Memo.key(i + 1, j + 1))[what];
        return (a + (b - a) * u) * (1 - v) + (c + (d - c) * u) * v;
    }
}
