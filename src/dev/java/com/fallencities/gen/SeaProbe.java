package com.fallencities.gen;

import com.fallencities.Struct;
import com.fallencities.build.*;
import com.fallencities.plan.Landmarks;
import com.fallencities.util.Noise;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.Heightmap;

/** La base submarina entera sin servidor: comprueba el plano y dibuja SeaBaseGen, chunk a chunk, sobre un fondo de mar inventado. */
public class SeaProbe {
    public static final int M = 6, SEA = 63;

    /** Repasa n semillas: nada se pisa, nada se sale, a todo se llega y ningún túnel pasa por dentro de un módulo. */
    public static String plans(int n) {
        int bad = 0, broken = 0, few = 99; int[] state = new int[3]; int[] pods = new int[9], ways = new int[16]; var why = new ArrayList<String>(); var kinds = new TreeMap<String, Integer>();
        for (long s = 0; s < n; s++) {
            var p = new SeaBaseGen.Plan(s * 7919 + 13);
            var box = new ArrayList<int[]>(); box.add(new int[]{40, 48, 119, 111});
            for (var o : p.pods) { box.add(new int[]{o.u(), o.v(), o.u() + 29, o.v() + 29}); kinds.merge(o.kind().name(), 1, Integer::sum); }
            var k0 = p.quay; box.add(new int[]{k0.u(), k0.v(), k0.u() + 41, k0.v() + 34});
            String e = "";
            for (int i = 0; i < box.size(); i++) { int[] a = box.get(i); if (a[0] < 0 || a[1] < 0 || a[2] >= 160 || a[3] >= 160) e += " fuera " + i; for (int j = 0; j < i; j++) { int[] b = box.get(j); if (a[0] - 5 <= b[2] && b[0] - 5 <= a[2] && a[1] - 5 <= b[3] && b[1] - 5 <= a[3]) e += " choque " + i + "-" + j; } }
            for (int v = 0; v < 160; v++) for (int u = 0; u < 160; u++) if (p.cell[v * 160 + u] != 0) for (int i = 0; i < box.size(); i++) { int[] a = box.get(i); if (u >= a[0] && u <= a[2] && v >= a[1] && v <= a[3]) { e += " tunel dentro de " + i + " en " + u + "," + v; v = 999; break; } }
            // el aire de los túneles forma un camino: desde cada boca de la principal, por las celdas interiores y los módulos
            boolean[] seen = new boolean[25600]; var q = new ArrayDeque<int[]>(); boolean[] got = new boolean[box.size()]; got[0] = true;
            for (int[] a : new int[][]{{80, 47}, {120, 80}, {80, 112}, {39, 80}}) { if ((p.cell[a[1] * 160 + a[0]] & SeaBaseGen.IN) == 0) e += " boca sin tunel " + a[0] + "," + a[1]; q.add(a); }
            while (!q.isEmpty()) {
                int[] c = q.poll(); if (c[0] < 0 || c[1] < 0 || c[0] > 159 || c[1] > 159) continue;
                int i = c[1] * 160 + c[0];
                for (int b = 1; b < box.size(); b++) { int[] a = box.get(b); if (c[0] < a[0] || c[0] > a[2] || c[1] < a[1] || c[1] > a[3] || got[b]) continue;
                    if (b > p.pods.size()) { got[b] = c[1] == k0.door(); continue; }
                    var o = p.pods.get(b - 1); int[][] at = {{a[0] + 15, a[1]}, {a[2], a[1] + 15}, {a[0] + 15, a[3]}, {a[0], a[1] + 15}}; int[] to = {0, -1, 1, 0, 0, 1, -1, 0}; boolean in = false;
                    for (int k = 0; k < 4; k++) in |= o.ports()[k] && at[k][0] == c[0] && at[k][1] == c[1];
                    if (!in) continue; got[b] = true;
                    if (p.wreck[b - 1]) continue;
                    for (int k = 0; k < 4; k++) if (o.ports()[k]) q.add(new int[]{at[k][0] + to[k * 2], at[k][1] + to[k * 2 + 1]});
                }
                int m = p.cell[i]; boolean box0 = false; for (int[] a : box) box0 |= c[0] >= a[0] && c[0] <= a[2] && c[1] >= a[1] && c[1] <= a[3];
                if (box0 || seen[i] || (m & SeaBaseGen.IN) == 0 || (m & SeaBaseGen.GATE) != 0) continue;
                seen[i] = true; for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) q.add(new int[]{c[0] + d[0], c[1] + d[1]});
            }
            for (int i = 0; i < got.length; i++) if (!got[i] && (i == 0 || i > p.pods.size() || !p.wreck[i - 1])) e += " sin llegar a " + i;
            // cada boca abierta da a un túnel
            for (var o : p.pods) for (int k = 0; k < 4; k++) if (o.ports()[k]) { int u = o.u() + new int[]{15, 30, 15, -1}[k], v = o.v() + new int[]{-1, 15, 30, 15}[k]; if (u < 0 || v < 0 || u > 159 || v > 159 || (p.cell[v * 160 + u] & SeaBaseGen.IN) == 0) e += " boca al agua " + o.kind(); }
            state[p.state]++; int dry = 0; for (boolean b : p.wreck) if (!b) dry++; few = Math.min(few, dry);
            pods[p.pods.size()]++; ways[p.ways.size()]++; if (p.broken != null) broken++;
            if (!e.isEmpty()) { bad++; if (why.size() < 5) why.add(s + ":" + e); }
        }
        return n + " semillas, " + bad + " mal " + why + "; modulos " + Arrays.toString(pods) + ", tuneles " + Arrays.toString(ways) + ", estados (entera, danada, ruina) " + Arrays.toString(state) + ", minimo de modulos secos " + few + ", con uno roto " + broken + ", tipos " + kinds;
    }

    private static MappedRegistry<Biome> biomes;

    private static ProtoChunk chunk(int cx, int cz) {
        if (biomes == null) {
            biomes = new MappedRegistry<>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
            Registry.register(biomes, Biomes.PLAINS, new Biome.BiomeBuilder().hasPrecipitation(false).temperature(.8f).downfall(.4f).specialEffects(new BiomeSpecialEffects.Builder().waterColor(1).waterFogColor(1).fogColor(1).skyColor(1).build()).mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build());
        }
        return new ProtoChunk(new ChunkPos(cx, cz), UpgradeData.EMPTY, LevelHeightAccessor.create(-64, 384), biomes, null);
    }

    static int ground(long seed, int g, int x, int z) { return (int) Math.round(g - 9 + (Noise.n2(seed, x / 34., z / 34.) - .5) * 22 + (Noise.n2(seed + 1, x / 9., z / 9.) - .5) * 4); }

    /** Dibuja el recinto con 6 bloques de margen y lo devuelve en un volumen con el suelo de los túneles en su capa g. */
    public static Vox world(long seed, int g, Direction front) throws Exception {
        var k = Landmarks.Spot.class.getDeclaredConstructors()[0]; k.setAccessible(true);
        var s = (Landmarks.Spot) k.newInstance(Struct.SEABASE, 0, 0, 80 + M, 80 + M, g, front, seed, Theme.TEMPERATE);
        s.sea = SEA;
        int n = 160 + 2 * M, lo = g - 40, h = SEA + 24 - lo;
        Vox v = new Vox(n, h, n, 40);
        long nanos = 0, worst = 0; int chunks = 0;
        BlockState stone = Blocks.STONE.defaultBlockState(), sand = Blocks.SAND.defaultBlockState(), water = Blocks.WATER.defaultBlockState();
        for (int cx = -4; cx <= n + 64 >> 4; cx++) for (int cz = -4; cz <= n + 64 >> 4; cz++) {
            var c = chunk(cx, cz); var p = new BlockPos.MutableBlockPos();
            for (int x = cx << 4; x < (cx << 4) + 16; x++) for (int z = cz << 4; z < (cz << 4) + 16; z++) { int t = ground(seed, g, x, z); for (int y = lo - 8; y < SEA; y++) c.setBlockState(p.set(x, y, z), y > t ? water : y > t - 3 ? sand : stone, false); }
            Heightmap.primeHeightmaps(c, EnumSet.of(Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG));
            var w = new W(null, c); w.struct = Struct.SEABASE;
            long t0 = System.nanoTime(); SeaBaseGen.run(w, s, new Outskirts.Land(w), null); t0 = System.nanoTime() - t0; nanos += t0; worst = Math.max(worst, t0); chunks++;
            for (int x = Math.max(0, cx << 4); x < Math.min(n, (cx << 4) + 16); x++) for (int z = Math.max(0, cz << 4); z < Math.min(n, (cz << 4) + 16); z++) for (int y = 0; y < h; y++) {
                BlockState b = c.getBlockState(p.set(x, lo + y, z)); if (!b.isAir() || lo + y < SEA) v.set(x, y, z, b);
            }
        }
        var y0 = SeaBaseGen.plan(s).quay; int busy = 0;
        for (int du = 0; du < SeaPodsBerth.ROOM; du++) for (int dv = 0; dv < SeaPodsBerth.ROOM; dv++) for (int dy = 0; dy < SeaPodsBerth.TALL; dy++) { int[] c = s.world(y0.bayU() + du, y0.bayV() + dv); var b0 = v.get(c[0], v.g + SeaPodsBerth.LOW + dy, c[1]); if (b0 == null || !b0.is(Blocks.WATER)) busy++; }
        System.out.println("DEV darsena: hueco de " + SeaPodsBerth.ROOM + "x" + SeaPodsBerth.ROOM + "x" + SeaPodsBerth.TALL + ", ocupadas " + busy);
        var q = SeaBaseGen.plan(s); var b = new StringBuilder().append(" DARSENA@").append(q.quay.u()).append(',').append(q.quay.v()).append(" boca ").append(q.quay.door());
        for (var o : q.pods) b.append(q.wreck[q.pods.indexOf(o)] ? " ROTO:" : " ").append(o.kind()).append('@').append(o.u()).append(',').append(o.v()).append(o.ports()[0] ? "N" : "").append(o.ports()[1] ? "E" : "").append(o.ports()[2] ? "S" : "").append(o.ports()[3] ? "O" : "");
        for (var o : q.ways) { b.append(o == q.broken || q.cuts.contains(o) ? " ROTO" : " tunel"); for (int[] a : o.p()) b.append(' ').append(a[0]).append(',').append(a[1]); }
        System.out.println("DEV modulos semilla " + seed + " g " + g + " estado " + q.state + " frente " + front + ": " + chunks + " chunks, " + nanos / 1000000 + " ms, peor " + worst / 1000000 + ";" + b);
        return v;
    }
}
